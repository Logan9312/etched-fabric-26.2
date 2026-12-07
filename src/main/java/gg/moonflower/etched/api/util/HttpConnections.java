package gg.moonflower.etched.api.util;

import java.io.IOException;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.Proxy;
import java.net.URL;
import java.net.URLConnection;

/**
 * Opens URL connections with bounded connect and read timeouts. {@link URLConnection} defaults to waiting forever,
 * which can permanently tie up the shared IO pool when a remote host stalls.
 */
public final class HttpConnections {

    public static final int CONNECT_TIMEOUT_MS = 15_000;
    public static final int READ_TIMEOUT_MS = 30_000;

    private HttpConnections() {
    }

    public static HttpURLConnection open(URL url) throws IOException {
        return withTimeouts((HttpURLConnection) url.openConnection());
    }

    public static HttpURLConnection open(URL url, Proxy proxy) throws IOException {
        return withTimeouts((HttpURLConnection) url.openConnection(proxy));
    }

    /**
     * Replacement for {@link URL#openStream()} that applies timeouts. Works for any protocol.
     */
    public static InputStream openStream(URL url) throws IOException {
        return withTimeouts(url.openConnection()).getInputStream();
    }

    private static <T extends URLConnection> T withTimeouts(T connection) {
        connection.setConnectTimeout(CONNECT_TIMEOUT_MS);
        connection.setReadTimeout(READ_TIMEOUT_MS);
        return connection;
    }
}
