package eu.snaketech.faktur4j.cli;

import static org.assertj.core.api.Assertions.assertThat;

import eu.snaketech.faktur4j.core.samples.SampleInvoices;
import eu.snaketech.faktur4j.json.InvoiceJsonWriter;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.io.PrintStream;
import java.net.HttpURLConnection;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.Socket;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/** The limits of the REST server that work per server: token, workers, queue and processing time. */
class ServerLimitsTest {

    private static final String TOKEN = "a-token-for-the-tests-0123456789";
    private static final byte[] JSON = InvoiceJsonWriter.create().toBytes(SampleInvoices.valid().get("standard"));
    private static final byte[] SMALL = "x".getBytes(StandardCharsets.UTF_8);

    private final ByteArrayOutputStream log = new ByteArrayOutputStream();
    private final ExecutorService clients = Executors.newCachedThreadPool();
    private final CountDownLatch blocked = new CountDownLatch(1);
    private final CountDownLatch release = new CountDownLatch(1);
    private Server server;

    @BeforeAll
    static void keepTheDefaultTimeoutsOfTheJdkServer() {
        // The JDK reads them once per process; a test with short timeouts must not set them for all.
        Server.configureJdkServer(ServerLimits.defaults());
    }

    @AfterEach
    void stop() {
        release.countDown();
        clients.shutdownNow();
        if (server != null) {
            server.stop();
            server.awaitStop();
        }
    }

    private void start(ServerLimits limits) throws IOException {
        server = new Server(new InetSocketAddress(InetAddress.getLoopbackAddress(), 0), limits,
                new PrintStream(log, true, "UTF-8"));
        // Holds its worker until the test releases it.
        server.addEndpoint("/test/block", body -> {
            blocked.countDown();
            try {
                release.await();
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
            return body;
        });
        server.addEndpoint("/test/echo", body -> body);
        server.start();
    }

    /** A response: its status, one header and its body. */
    private static final class Response {
        int status;
        String retryAfter;
        String authenticate;
        String body;
    }

    private Response call(String method, String path, byte[] body, String authorization) throws IOException {
        HttpURLConnection connection = (HttpURLConnection) new URL("http://127.0.0.1:" + server.address().getPort()
                + path).openConnection();
        connection.setRequestMethod(method);
        connection.setReadTimeout(30000);
        if (authorization != null) {
            connection.setRequestProperty("Authorization", authorization);
        }
        if (body != null) {
            connection.setRequestProperty("Content-Type", ServerTest.typeOf(body));
            connection.setDoOutput(true);
            try (OutputStream out = connection.getOutputStream()) {
                out.write(body);
            }
        }
        Response response = new Response();
        response.status = connection.getResponseCode();
        response.retryAfter = connection.getHeaderField("Retry-After");
        response.authenticate = connection.getHeaderField("WWW-Authenticate");
        InputStream in = response.status >= 400 ? connection.getErrorStream() : connection.getInputStream();
        response.body = new String(readAll(in), StandardCharsets.UTF_8);
        return response;
    }

    private Response post(String path, byte[] body) throws IOException {
        return call("POST", path, body, null);
    }

    private Future<Response> postLater(final String path, final byte[] body) {
        return clients.submit(() -> post(path, body));
    }

    private static byte[] readAll(InputStream in) throws IOException {
        ByteArrayOutputStream buffer = new ByteArrayOutputStream();
        byte[] chunk = new byte[8192];
        try (InputStream stream = in) {
            for (int n = stream.read(chunk); n >= 0; n = stream.read(chunk)) {
                buffer.write(chunk, 0, n);
            }
        }
        return buffer.toByteArray();
    }

    @Test
    void theTokenIsAskedForExceptByTheHealthCheck() throws Exception {
        start(ServerLimits.defaults().withToken(TOKEN));

        assertThat(call("GET", "/health", null, null).status).isEqualTo(200);

        Response missing = call("GET", "/v1/schema", null, null);
        assertThat(missing.status).isEqualTo(401);
        assertThat(missing.authenticate).isEqualTo("Bearer");
        assertThat(missing.body).contains("\"unauthorized\"");
        assertThat(call("GET", "/v1/schema", null, "Bearer " + TOKEN + "x").status).isEqualTo(401);
        assertThat(call("GET", "/v1/schema", null, "Basic " + TOKEN).status).isEqualTo(401);
        assertThat(call("POST", "/v1/invoice/validate", JSON, "Bearer wrong").status).isEqualTo(401);

        assertThat(call("GET", "/v1/schema", null, "Bearer " + TOKEN).status).isEqualTo(200);
        assertThat(call("POST", "/v1/invoice/validate", JSON, "bearer " + TOKEN).status).isEqualTo(200);
    }

    @Test
    void aServerThatMayConvertHandsThePdfToGhostscript() throws Exception {
        start(ServerLimits.defaults().withConvert(true));
        java.util.Map<String, Object> request = new java.util.LinkedHashMap<String, Object>();
        request.put("pdf", java.util.Base64.getEncoder().encodeToString(
                eu.snaketech.faktur4j.pdf.samples.SamplePdfs.plain()));
        request.put("invoice", InvoiceJsonWriter.create().toMap(SampleInvoices.valid().get("standard")));
        request.put("convert", true);

        Response converted = post("/v1/invoice/pdf",
                eu.snaketech.faktur4j.json.Json.write(request, false).getBytes(StandardCharsets.UTF_8));

        // Without Ghostscript the conversion is tried and fails; it is not refused.
        assertThat(converted.body).doesNotContain("convert-not-allowed");
        assertThat(converted.status).as(converted.body).isIn(200, 400);
        if (converted.status == 400) {
            assertThat(converted.body).contains("Ghostscript is needed");
        }
    }

    @Test
    void aFullServerAnswersBusyButStillHealthy() throws Exception {
        start(ServerLimits.defaults().withWorkers(1, 0));
        Future<Response> first = postLater("/test/block", SMALL);
        assertThat(blocked.await(20, TimeUnit.SECONDS)).isTrue();

        Response busy = post("/v1/invoice/validate", JSON);
        assertThat(busy.status).isEqualTo(503);
        assertThat(busy.retryAfter).isEqualTo("1");
        assertThat(busy.body).contains("\"busy\"");
        assertThat(call("GET", "/health", null, null).status).isEqualTo(200);
        assertThat(rawRequest("Content-Length: 100000000")).startsWith("HTTP/1.1 413");

        release.countDown();
        assertThat(first.get(20, TimeUnit.SECONDS).status).isEqualTo(200);
        assertThat(post("/v1/invoice/validate", JSON).status).isEqualTo(200);
    }

    @Test
    void aRequestWaitsInTheQueueForAWorker() throws Exception {
        start(ServerLimits.defaults().withWorkers(1, 1));
        Future<Response> first = postLater("/test/block", SMALL);
        assertThat(blocked.await(20, TimeUnit.SECONDS)).isTrue();
        Future<Response> waiting = postLater("/test/echo", SMALL);
        Thread.sleep(300);

        release.countDown();

        assertThat(first.get(20, TimeUnit.SECONDS).status).isEqualTo(200);
        Response second = waiting.get(20, TimeUnit.SECONDS);
        assertThat(second.status).isEqualTo(200);
        assertThat(second.body).isEqualTo("x");
    }

    @Test
    void aRequestThatFindsNoWorkerInTimeIsAnsweredBusy() throws Exception {
        start(ServerLimits.defaults().withWorkers(1, 1).withTimeouts(1, 180));
        postLater("/test/block", SMALL);
        assertThat(blocked.await(20, TimeUnit.SECONDS)).isTrue();

        long started = System.nanoTime();
        Response busy = post("/test/echo", SMALL);

        assertThat(busy.status).isEqualTo(503);
        assertThat(busy.body).contains("\"busy\"");
        assertThat(TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - started)).isGreaterThanOrEqualTo(900);
    }

    @Test
    void workThatTakesTooLongIsAnsweredWithTimeoutAndInterrupted() throws Exception {
        start(ServerLimits.defaults().withWorkers(1, 0).withTimeouts(30, 1));
        final CountDownLatch interrupted = new CountDownLatch(1);
        server.addEndpoint("/test/sleep", body -> {
            try {
                Thread.sleep(60000);
            } catch (InterruptedException e) {
                interrupted.countDown();
            }
            return body;
        });

        Response timeout = post("/test/sleep", SMALL);

        assertThat(timeout.status).isEqualTo(503);
        assertThat(timeout.body).contains("\"timeout\"").contains("processing timeout of 1 seconds");
        assertThat(interrupted.await(20, TimeUnit.SECONDS)).isTrue();
        assertThat(new String(log.toByteArray(), StandardCharsets.UTF_8)).contains("processing timeout of 1 seconds");
        // The worker is free again.
        assertThat(post("/test/echo", SMALL).status).isEqualTo(200);
    }

    @Test
    void anErrorInsideTheWorkIsAnInternalError() throws Exception {
        start(ServerLimits.defaults());
        server.addEndpoint("/test/overflow", body -> {
            throw new StackOverflowError("deep");
        });

        Response failed = post("/test/overflow", SMALL);

        assertThat(failed.status).isEqualTo(500);
        assertThat(failed.body).contains("\"internal-error\"");
        assertThat(new String(log.toByteArray(), StandardCharsets.UTF_8)).contains("StackOverflowError");
        assertThat(post("/test/echo", SMALL).status).isEqualTo(200);
    }

    @Test
    void runningOutOfMemoryIsAnsweredAndStopsTheServer() throws Exception {
        start(ServerLimits.defaults());
        final OutOfMemoryError error = new OutOfMemoryError("Java heap space (thrown by the test)");
        server.addEndpoint("/test/oom", body -> {
            throw error;
        });

        Response failed = post("/test/oom", SMALL);

        assertThat(failed.status).isEqualTo(500);
        assertThat(failed.body).contains("\"internal-error\"");
        Future<?> stopped = clients.submit(() -> server.awaitStop());
        stopped.get(20, TimeUnit.SECONDS);
        assertThat(server.failure()).isSameAs(error);
        assertThat(new String(log.toByteArray(), StandardCharsets.UTF_8))
                .contains("The server stops after java.lang.OutOfMemoryError");
    }

    @Test
    void aRequestCannotAddLinesToTheLog() throws Exception {
        start(ServerLimits.defaults());
        server.addEndpoint("/test/a\r\nforged", body -> {
            throw new IllegalStateException("broken\nUnexpected failure in GET /forged");
        });

        assertThat(post("/test/a%0D%0Aforged", SMALL).status).isEqualTo(500);

        String written = new String(log.toByteArray(), StandardCharsets.UTF_8);
        assertThat(written).contains("Unexpected failure in POST /test/a\\u000d\\u000aforged: "
                + "java.lang.IllegalStateException: broken\\u000aUnexpected failure in GET /forged");
        assertThat(written.trim().split("\n")).hasSize(1);
        assertThat(Server.printable("plain")).isEqualTo("plain");
        assertThat(Server.printable("a\u2028b\u0085c\u007f")).isEqualTo("a\\u2028b\\u0085c\\u007f");
    }

    @Test
    void onlyErrorsThatMayBreakTheJvmAreFatal() {
        assertThat(Server.isFatal(new OutOfMemoryError())).isTrue();
        assertThat(Server.isFatal(new InternalError())).isTrue();
        assertThat(Server.isFatal(new StackOverflowError())).isFalse();
        assertThat(Server.isFatal(new AssertionError())).isFalse();
        assertThat(Server.isFatal(new IllegalStateException())).isFalse();
    }

    @Test
    void aDeclaredLengthAboveTheLimitIsRefusedBeforeReading() throws Exception {
        start(ServerLimits.defaults().withMaxBody(1024 * 1024));

        assertThat(rawRequest("Content-Length: 100000000")).startsWith("HTTP/1.1 413");
        assertThat(rawRequest("Content-Length: lots")).startsWith("HTTP/1.1 400");
    }

    @Test
    void slowClientsDoNotStarveTheOthers() throws Exception {
        start(ServerLimits.defaults().withWorkers(1, 1));
        // More clients than workers and queue places that send the start of a request and then nothing:
        // the JDK server reads the head on a thread of its own, which each of them holds.
        java.util.List<Socket> slow = new java.util.ArrayList<>();
        try {
            for (int i = 0; i < 40; i++) {
                Socket socket = new Socket(InetAddress.getLoopbackAddress(), server.address().getPort());
                socket.getOutputStream().write("POST /v1/invoice/validate HTTP/1.1\r\nHost: local"
                        .getBytes(StandardCharsets.US_ASCII));
                socket.getOutputStream().flush();
                slow.add(socket);
            }
            Future<Response> health = clients.submit(() -> call("GET", "/health", null, null));
            assertThat(health.get(10, TimeUnit.SECONDS).status).isEqualTo(200);
            Future<Response> work = clients.submit(() -> post("/v1/invoice/validate", JSON));
            assertThat(work.get(20, TimeUnit.SECONDS).status).isEqualTo(200);
        } finally {
            for (Socket socket : slow) {
                socket.close();
            }
        }
    }

    @Test
    void slowBodiesDoNotTakeThePlacesOfOthers() throws Exception {
        start(ServerLimits.defaults().withWorkers(1, 1));
        // More clients than workers and queue places that send a complete head, then a byte of the body and
        // then nothing: they hold their connections, but no place among the workers.
        java.util.List<Socket> slow = new java.util.ArrayList<>();
        try {
            for (int i = 0; i < 24; i++) {
                slow.add(slowBody(1000, 1));
            }
            Thread.sleep(300);
            assertThat(post("/v1/invoice/validate", JSON).status).isEqualTo(200);
            assertThat(post("/test/echo", SMALL).status).isEqualTo(200);
        } finally {
            for (Socket socket : slow) {
                socket.close();
            }
        }
    }

    @Test
    void theBodiesTogetherTakeNoMoreMemoryThanTheLimitsAllow() throws Exception {
        int maxBody = 1024 * 1024;
        start(ServerLimits.defaults().withMaxBody(maxBody).withWorkers(1, 0));
        // One worker and no queue: the bodies may take 1 MB together. This client takes nearly all of it.
        Socket large = slowBody(maxBody - 1000, 700 * 1024);
        try {
            // Wait until the server holds the memory for all of the large body. A request sent earlier
            // takes its share first, and then the large body is the one that finds no room.
            long end = System.nanoTime() + TimeUnit.SECONDS.toNanos(20);
            while (server.bodyBytes() < maxBody - 1000 && System.nanoTime() < end) {
                Thread.sleep(20);
            }
            assertThat(server.bodyBytes()).isEqualTo(maxBody - 1000);
            Response busy = post("/v1/invoice/validate", JSON);
            assertThat(busy.status).isEqualTo(503);
            assertThat(busy.retryAfter).isEqualTo("1");
            assertThat(busy.body).contains("\"busy\"");
            assertThat(call("GET", "/health", null, null).status).isEqualTo(200);
        } finally {
            large.close();
        }
        // When the large body is given up, its memory is free again.
        long end = System.nanoTime() + TimeUnit.SECONDS.toNanos(20);
        while (server.bodyBytes() > 0 && System.nanoTime() < end) {
            Thread.sleep(20);
        }
        assertThat(server.bodyBytes()).isZero();
        assertThat(post("/v1/invoice/validate", JSON).status).isEqualTo(200);
    }

    @Test
    void everyRequestGivesTheMemoryOfItsBodyBack() throws Exception {
        start(ServerLimits.defaults().withMaxBody(1024 * 1024).withWorkers(1, 0).withTimeouts(30, 1));
        final CountDownLatch ended = new CountDownLatch(1);
        server.addEndpoint("/test/stubborn", body -> {
            // Work that ignores the interrupt and ends a while after its timeout.
            long end = System.nanoTime() + TimeUnit.SECONDS.toNanos(3);
            while (System.nanoTime() < end) {
                try {
                    Thread.sleep(50);
                } catch (InterruptedException e) {
                    // Ignored, as by a parser that does not look at interrupts.
                }
            }
            ended.countDown();
            return body;
        });

        assertThat(post("/test/echo", SMALL).status).isEqualTo(200);
        assertThat(post("/v1/invoice/validate", "{".getBytes(StandardCharsets.UTF_8)).status).isEqualTo(400);
        assertThat(post("/test/stubborn", SMALL).status).isEqualTo(503);
        // The work that timed out still holds its worker and its body.
        assertThat(server.bodyBytes()).isEqualTo(1);
        assertThat(ended.await(20, TimeUnit.SECONDS)).isTrue();

        long end = System.nanoTime() + TimeUnit.SECONDS.toNanos(20);
        while (server.bodyBytes() > 0 && System.nanoTime() < end) {
            Thread.sleep(20);
        }
        assertThat(server.bodyBytes()).isZero();
        assertThat(post("/test/echo", SMALL).status).isEqualTo(200);
        assertThat(server.bodyBytes()).isZero();
    }

    /** Opens a connection that sends the head of a POST and the start of its body, then waits. */
    private Socket slowBody(int length, int sent) throws IOException {
        Socket socket = new Socket(InetAddress.getLoopbackAddress(), server.address().getPort());
        socket.getOutputStream().write(("POST /v1/invoice/validate HTTP/1.1\r\nHost: localhost\r\n"
                + "Content-Type: application/json\r\nContent-Length: " + length + "\r\n\r\n")
                .getBytes(StandardCharsets.US_ASCII));
        socket.getOutputStream().write(new byte[sent]);
        socket.getOutputStream().flush();
        return socket;
    }

    @Test
    void theConnectionPoolGrowsOnlyWhileEveryThreadIsBusy() throws Exception {
        java.util.concurrent.ThreadPoolExecutor pool = Server.growingPool("test-", 2, 5);
        try {
            // One task after the other does not make the pool grow past its core threads. A task counts
            // until its thread has finished with it, a moment after its result is there; on a slow machine
            // several such moments can overlap and start extra threads. So each task is waited for until
            // its thread has finished with it (the completed count is raised after that).
            for (int i = 0; i < 50; i++) {
                pool.submit(() -> { }).get(10, TimeUnit.SECONDS);
                long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(10);
                while (pool.getCompletedTaskCount() < i + 1 && System.nanoTime() < deadline) {
                    Thread.sleep(1);
                }
            }
            assertThat(pool.getPoolSize()).isEqualTo(2);

            CountDownLatch go = new CountDownLatch(1);
            CountDownLatch started = new CountDownLatch(5);
            java.util.List<Future<?>> tasks = new java.util.ArrayList<>();
            for (int i = 0; i < 7; i++) {
                tasks.add(pool.submit(() -> {
                    started.countDown();
                    go.await();
                    return null;
                }));
            }
            // Five run at once on five threads, the other two wait in the queue.
            assertThat(started.await(10, TimeUnit.SECONDS)).isTrue();
            assertThat(pool.getPoolSize()).isEqualTo(5);
            assertThat(pool.getActiveCount()).isEqualTo(5);
            assertThat(pool.getQueue()).hasSize(2);
            go.countDown();
            for (Future<?> task : tasks) {
                task.get(10, TimeUnit.SECONDS);
            }
        } finally {
            pool.shutdownNow();
        }
        assertThat(pool.awaitTermination(10, TimeUnit.SECONDS)).isTrue();
        org.assertj.core.api.Assertions.assertThatThrownBy(() -> pool.execute(() -> { }))
                .isInstanceOf(java.util.concurrent.RejectedExecutionException.class);
    }

    /** Sends the head of a POST with the given header and no body, and returns the status line of the answer. */
    private String rawRequest(String header) throws IOException {
        try (Socket socket = new Socket(InetAddress.getLoopbackAddress(), server.address().getPort())) {
            socket.setSoTimeout(20000);
            socket.getOutputStream().write(("POST /v1/invoice/validate HTTP/1.1\r\nHost: localhost\r\n"
                    + "Content-Type: application/json\r\n" + header + "\r\n\r\n").getBytes(StandardCharsets.US_ASCII));
            socket.getOutputStream().flush();
            // Only the status line: the server keeps the connection open for a body that never comes.
            StringBuilder line = new StringBuilder();
            InputStream in = socket.getInputStream();
            for (int c = in.read(); c >= 0 && c != '\n'; c = in.read()) {
                line.append((char) c);
            }
            return line.toString();
        }
    }
}
