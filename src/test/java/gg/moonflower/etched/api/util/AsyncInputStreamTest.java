package gg.moonflower.etched.api.util;

import org.junit.jupiter.api.Test;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.time.Duration;
import java.util.Random;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

import static org.junit.jupiter.api.Assertions.*;

class AsyncInputStreamTest {

    private static final Duration TIMEOUT = Duration.ofSeconds(10);
    private static final ExecutorService EXECUTOR = Executors.newCachedThreadPool(r -> {
        Thread thread = new Thread(r, "AsyncInputStreamTest");
        thread.setDaemon(true);
        return thread;
    });

    private static byte[] randomBytes(int size) {
        byte[] data = new byte[size];
        new Random(size).nextBytes(data);
        return data;
    }

    private static byte[] readAll(InputStream stream, int chunkSize) throws IOException {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        byte[] buffer = new byte[chunkSize];
        int read;
        while ((read = stream.read(buffer, 0, buffer.length)) != -1) {
            out.write(buffer, 0, read);
        }
        return out.toByteArray();
    }

    @Test
    void shortStreamReachesEofInsteadOfHanging() {
        byte[] data = randomBytes(100); // Far fewer bytes than the initial buffer target
        byte[] result = assertTimeoutPreemptively(TIMEOUT, () -> {
            try (AsyncInputStream stream = new AsyncInputStream(() -> new ByteArrayInputStream(data), 8192, 8, EXECUTOR)) {
                return readAll(stream, 4096);
            }
        });
        assertArrayEquals(data, result);
    }

    @Test
    void emptyStreamReturnsEof() {
        assertTimeoutPreemptively(TIMEOUT, () -> {
            try (AsyncInputStream stream = new AsyncInputStream(() -> new ByteArrayInputStream(new byte[0]), 8192, 8, EXECUTOR)) {
                assertEquals(-1, stream.read());
                assertEquals(-1, stream.read(new byte[16], 0, 16));
            }
        });
    }

    @Test
    void readsSpanningSeveralBuffersKeepByteOrder() {
        byte[] data = randomBytes(200_000); // More than the in-memory cap, so the producer must wait for the reader
        byte[] result = assertTimeoutPreemptively(TIMEOUT, () -> {
            try (AsyncInputStream stream = new AsyncInputStream(() -> new ByteArrayInputStream(data), 1000, 4, EXECUTOR)) {
                return readAll(stream, 2500); // Each read crosses buffer boundaries
            }
        });
        assertArrayEquals(data, result);
    }

    @Test
    void slowSourceDoesNotEndEarly() {
        byte[] data = randomBytes(5000);
        byte[] result = assertTimeoutPreemptively(TIMEOUT, () -> {
            try (AsyncInputStream stream = new AsyncInputStream(() -> new TricklingInputStream(data, 500, 20), 500, 1, EXECUTOR)) {
                return readAll(stream, 4096); // The reader outpaces the source and must wait instead of seeing EOF
            }
        });
        assertArrayEquals(data, result);
    }

    @Test
    void sourceFailureIsReportedAfterBufferedData() {
        byte[] data = randomBytes(300);
        assertTimeoutPreemptively(TIMEOUT, () -> {
            try (AsyncInputStream stream = new AsyncInputStream(() -> new FailingInputStream(data), 100, 1, EXECUTOR)) {
                ByteArrayOutputStream received = new ByteArrayOutputStream();
                IOException failure = assertThrows(IOException.class, () -> {
                    byte[] buffer = new byte[64];
                    int read;
                    while ((read = stream.read(buffer, 0, buffer.length)) != -1) {
                        received.write(buffer, 0, read);
                    }
                });
                assertEquals("boom", failure.getMessage());
                assertArrayEquals(data, received.toByteArray(), "Data read before the failure was lost");
            }
        });
    }

    @Test
    void failureBeforeInitialBufferingIsThrownFromConstructor() {
        IOException e = assertThrows(IOException.class, () -> new AsyncInputStream(() -> {
            throw new IOException("cannot open");
        }, 8192, 8, EXECUTOR));
        assertEquals("cannot open", e.getMessage());
    }

    @Test
    void closeReleasesBlockedProducer() {
        assertTimeoutPreemptively(TIMEOUT, () -> {
            AsyncInputStream stream = new AsyncInputStream(() -> new ByteArrayInputStream(randomBytes(1_000_000)), 1000, 2, EXECUTOR);
            stream.read();
            stream.close();
            assertThrows(IOException.class, stream::read);
        });
    }

    /**
     * Delivers data in small chunks with a delay, like a slow network.
     */
    private static class TricklingInputStream extends InputStream {

        private final byte[] data;
        private final int chunk;
        private final long delayMs;
        private int position;

        TricklingInputStream(byte[] data, int chunk, long delayMs) {
            this.data = data;
            this.chunk = chunk;
            this.delayMs = delayMs;
        }

        @Override
        public int read() throws IOException {
            byte[] one = new byte[1];
            return this.read(one, 0, 1) == -1 ? -1 : one[0] & 0xFF;
        }

        @Override
        public int read(byte[] b, int off, int len) throws IOException {
            if (this.position >= this.data.length) {
                return -1;
            }
            try {
                Thread.sleep(this.delayMs);
            } catch (InterruptedException e) {
                throw new IOException(e);
            }
            int count = Math.min(Math.min(len, this.chunk), this.data.length - this.position);
            System.arraycopy(this.data, this.position, b, off, count);
            this.position += count;
            return count;
        }
    }

    /**
     * Returns its data, then fails instead of reaching EOF.
     */
    private static class FailingInputStream extends InputStream {

        private final ByteArrayInputStream delegate;

        FailingInputStream(byte[] data) {
            this.delegate = new ByteArrayInputStream(data);
        }

        @Override
        public int read() throws IOException {
            int read = this.delegate.read();
            if (read == -1) {
                throw new IOException("boom");
            }
            return read;
        }

        @Override
        public int read(byte[] b, int off, int len) throws IOException {
            int read = this.delegate.read(b, off, len);
            if (read == -1) {
                throw new IOException("boom");
            }
            return read;
        }
    }
}
