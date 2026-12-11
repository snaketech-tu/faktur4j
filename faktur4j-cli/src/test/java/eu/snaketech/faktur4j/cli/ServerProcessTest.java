package eu.snaketech.faktur4j.cli;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.BufferedReader;
import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.net.HttpURLConnection;
import java.net.InetAddress;
import java.net.Socket;
import java.net.SocketException;
import java.net.SocketTimeoutException;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/**
 * The REST server as {@code faktur4j serve} in a process of its own: the timeouts of the HTTP server
 * of the JDK are read once per process, so they cannot be tested next to the other servers of the
 * tests, and the token comes from the environment.
 */
class ServerProcessTest {

    private static final String TOKEN = "a-token-for-the-tests-0123456789";

    private static Process process;
    private static int port;
    private static final List<String> OUTPUT = new ArrayList<String>();

    @BeforeAll
    static void start() throws Exception {
        String java = System.getProperty("java.home") + File.separator + "bin" + File.separator + "java";
        ProcessBuilder builder = new ProcessBuilder(Arrays.asList(java, "-cp", System.getProperty("java.class.path"),
                Main.class.getName(), "serve", "--port", "0", "--request-timeout", "1"));
        builder.environment().put(Cli.TOKEN_VARIABLE, TOKEN);
        builder.redirectErrorStream(true);
        process = builder.start();
        final BlockingQueue<String> lines = new LinkedBlockingQueue<String>();
        final InputStream output = process.getInputStream();
        Thread reader = new Thread(() -> {
            try (BufferedReader in = new BufferedReader(new InputStreamReader(output, StandardCharsets.UTF_8))) {
                for (String line = in.readLine(); line != null; line = in.readLine()) {
                    lines.add(line);
                }
            } catch (IOException e) {
                // The process ended.
            }
        }, "server-output");
        reader.setDaemon(true);
        reader.start();
        for (long end = System.nanoTime() + TimeUnit.SECONDS.toNanos(60); System.nanoTime() < end; ) {
            String line = lines.poll(1, TimeUnit.SECONDS);
            if (line == null) {
                continue;
            }
            OUTPUT.add(line);
            if (line.contains(" is listening on ")) {
                port = Integer.parseInt(line.substring(line.lastIndexOf(':') + 1, line.length() - 1));
                return;
            }
        }
        throw new AssertionError("The server did not start: " + OUTPUT);
    }

    @AfterAll
    static void stop() throws InterruptedException {
        if (process == null) {
            return;
        }
        process.destroy();
        process.waitFor(20, TimeUnit.SECONDS);
    }

    private static int status(String path, String authorization) throws IOException {
        HttpURLConnection connection = (HttpURLConnection) new URL("http://127.0.0.1:" + port + path)
                .openConnection();
        connection.setReadTimeout(20000);
        if (authorization != null) {
            connection.setRequestProperty("Authorization", authorization);
        }
        return connection.getResponseCode();
    }

    @Test
    void theTokenComesFromTheEnvironment() throws IOException {
        assertThat(status("/health", null)).isEqualTo(200);
        assertThat(status("/v1/schema", null)).isEqualTo(401);
        assertThat(status("/v1/schema", "Bearer " + TOKEN)).isEqualTo(200);
    }

    @Test
    void aRequestThatArrivesTooSlowlyIsCutOff() throws IOException {
        try (Socket socket = new Socket(InetAddress.getLoopbackAddress(), port)) {
            socket.setSoTimeout(20000);
            // The head, and then only part of the body it announces.
            socket.getOutputStream().write(("POST /v1/invoice/validate HTTP/1.1\r\nHost: localhost\r\n"
                    + "Authorization: Bearer " + TOKEN + "\r\nContent-Type: application/json\r\nContent-Length: 1000\r\n\r\n"
                    + "{\"invoice\":")
                    .getBytes(StandardCharsets.US_ASCII));
            socket.getOutputStream().flush();
            long started = System.nanoTime();
            boolean closed;
            try {
                closed = socket.getInputStream().read() < 0;
            } catch (SocketTimeoutException e) {
                closed = false;
            } catch (SocketException e) {
                // Reset by the server.
                closed = true;
            }
            long seconds = TimeUnit.NANOSECONDS.toSeconds(System.nanoTime() - started);
            assertThat(closed).as("closed by the server").isTrue();
            assertThat(seconds).isLessThan(15);
        }
    }
}
