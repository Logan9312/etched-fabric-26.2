package gg.moonflower.etched.api.util;

import java.io.IOException;
import java.io.InputStream;
import java.io.InterruptedIOException;
import java.util.ArrayDeque;
import java.util.Arrays;
import java.util.Deque;
import java.util.Objects;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.Executor;
import java.util.concurrent.locks.Condition;
import java.util.concurrent.locks.ReentrantLock;

/**
 * Asynchronously reads data from one stream into a bounded buffer for another thread to read from.
 * <p>
 * The reader blocks until data is available, the source reaches EOF, or the source fails. A source failure is
 * rethrown to the reader after all data read before the failure has been consumed.
 *
 * @author Ocelot
 * @since 1.2.0
 */
public class AsyncInputStream extends InputStream {

    private static final int MAX_DATA = 32768; // A maximum of 32KB can be loaded into memory

    private final Deque<byte[]> readBytes;
    private final ReentrantLock lock;
    private final Condition dataAvailable;
    private final Condition spaceAvailable;
    private final int maxBuffers;
    private byte[] currentData;
    private int pointer;
    private boolean finished;
    private IOException error;
    private volatile boolean closed;

    public AsyncInputStream(InputStreamSupplier source, int bufferSize, int buffers, Executor readExecutor) throws IOException {
        this.readBytes = new ArrayDeque<>();
        this.lock = new ReentrantLock();
        this.dataAvailable = this.lock.newCondition();
        this.spaceAvailable = this.lock.newCondition();
        this.maxBuffers = Math.max(buffers, MAX_DATA / bufferSize); // At least X buffers, even if it exceeds the data limit

        CompletableFuture.runAsync(() -> this.readSource(source, bufferSize), readExecutor);

        // Wait for initial buffers to fill before continuing
        this.lock.lock();
        try {
            while (this.readBytes.size() < buffers && !this.finished) {
                this.dataAvailable.await();
            }
            if (this.error != null) {
                throw this.error;
            }
        } catch (InterruptedException e) {
            this.close();
            Thread.currentThread().interrupt();
            throw new InterruptedIOException("Interrupted while buffering stream");
        } finally {
            this.lock.unlock();
        }
    }

    private void readSource(InputStreamSupplier source, int bufferSize) {
        IOException failure = null;
        try (InputStream stream = source.open()) { // Create stream off-thread to prevent threaded stream issues
            boolean eof = false;
            while (!eof && !this.closed) {
                byte[] buffer = new byte[bufferSize];
                int byteCount = 0;
                while (byteCount < buffer.length && !this.closed) {
                    int read = stream.read(buffer, byteCount, buffer.length - byteCount);
                    if (read == -1) {
                        eof = true;
                        break;
                    }
                    byteCount += read;
                }

                if (byteCount > 0) {
                    this.appendBuffer(byteCount < buffer.length ? Arrays.copyOf(buffer, byteCount) : buffer);
                }
            }
        } catch (IOException e) {
            failure = e;
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        } catch (Throwable t) {
            failure = new IOException(t);
        }

        this.lock.lock();
        try {
            this.error = failure;
            this.finished = true;
            this.dataAvailable.signalAll();
        } finally {
            this.lock.unlock();
        }
    }

    private void appendBuffer(byte[] data) throws InterruptedException {
        this.lock.lock();
        try {
            while (this.readBytes.size() >= this.maxBuffers && !this.closed) {
                this.spaceAvailable.await();
            }
            if (!this.closed) {
                this.readBytes.addLast(data);
                this.dataAvailable.signalAll();
            }
        } finally {
            this.lock.unlock();
        }
    }

    /**
     * Ensures {@link #currentData} has unread bytes, blocking until the producer delivers more.
     *
     * @return <code>false</code> if EOF has been reached
     */
    private boolean fillCurrent() throws IOException {
        if (this.currentData != null && this.pointer < this.currentData.length) {
            return true;
        }

        this.lock.lock();
        try {
            while (this.readBytes.isEmpty() && !this.finished && !this.closed) {
                this.dataAvailable.await();
            }
            if (this.closed) {
                throw new IOException("Stream closed");
            }
            this.currentData = this.readBytes.pollFirst();
            this.pointer = 0;
            if (this.currentData != null) {
                this.spaceAvailable.signalAll();
                return true;
            }
            if (this.error != null) {
                throw this.error;
            }
            return false;
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new InterruptedIOException("Interrupted while waiting for stream data");
        } finally {
            this.lock.unlock();
        }
    }

    @Override
    public int read() throws IOException {
        if (!this.fillCurrent()) {
            return -1;
        }
        return this.currentData[this.pointer++] & 0xFF;
    }

    @Override
    public int read(byte[] b, int off, int len) throws IOException {
        Objects.checkFromIndexSize(off, len, b.length);
        if (len == 0) {
            return 0;
        }
        if (!this.fillCurrent()) {
            return -1;
        }

        int readCount = 0;
        do {
            int readSize = Math.min(this.currentData.length - this.pointer, len - readCount);
            System.arraycopy(this.currentData, this.pointer, b, off + readCount, readSize);
            readCount += readSize;
            this.pointer += readSize;
            // Only continue while data is already buffered, so a partial read returns instead of blocking
        } while (readCount < len && this.hasBufferedData() && this.fillCurrent());

        return readCount;
    }

    private boolean hasBufferedData() {
        if (this.currentData != null && this.pointer < this.currentData.length) {
            return true;
        }
        this.lock.lock();
        try {
            return !this.readBytes.isEmpty();
        } finally {
            this.lock.unlock();
        }
    }

    @Override
    public long skip(long n) throws IOException {
        long result = 0;
        while (result < n && this.fillCurrent()) {
            int skipSize = (int) Math.min(this.currentData.length - this.pointer, n - result);
            result += skipSize;
            this.pointer += skipSize;
        }
        return result;
    }

    @Override
    public int available() {
        return this.currentData != null ? this.currentData.length - this.pointer : 0;
    }

    @Override
    public void close() throws IOException {
        this.lock.lock();
        try {
            this.closed = true;
            this.readBytes.clear();
            this.currentData = null;
            this.dataAvailable.signalAll();
            this.spaceAvailable.signalAll(); // Release the read thread; it stops at its next check
        } finally {
            this.lock.unlock();
        }
    }

    /**
     * Provides an {@link AsyncInputStream} with a new stream on the correct thread.
     *
     * @author Ocelot
     * @since 1.2.0
     */
    @FunctionalInterface
    public interface InputStreamSupplier {

        /**
         * @return A newly opened stream
         * @throws IOException If any error occurs
         */
        InputStream open() throws IOException;
    }
}
