package eu.snaketech.faktur4j.cli;

import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import eu.snaketech.faktur4j.core.io.InvoiceFormatException;
import eu.snaketech.faktur4j.core.model.Invoice;
import eu.snaketech.faktur4j.pdf.HybridProfile;
import eu.snaketech.faktur4j.json.InvoiceJsonReader;
import eu.snaketech.faktur4j.json.InvoiceJsonSchema;
import eu.snaketech.faktur4j.json.InvoiceJsonWriter;
import eu.snaketech.faktur4j.json.Json;
import eu.snaketech.faktur4j.json.ValidationResultJson;
import eu.snaketech.faktur4j.pdf.NotPdfAException;
import eu.snaketech.faktur4j.verapdf.PdfAReport;
import eu.snaketech.faktur4j.verapdf.PdfAValidator;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.io.PrintStream;
import java.io.UnsupportedEncodingException;
import java.net.InetSocketAddress;
import java.net.URLDecoder;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Base64;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.Semaphore;
import java.util.concurrent.ThreadFactory;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicLong;
import java.util.concurrent.atomic.AtomicReference;

/**
 * The REST server: the commands of the tool over HTTP, for programs in any language.
 *
 * <p>It keeps no state and no data. It limits what requests can take: they have to arrive within a
 * time limit and below a size limit, their bodies together have a memory limit, only a fixed number
 * of requests are worked on at once and only a fixed number wait for a worker, the work on one
 * request has a time limit, the number of open connections is limited, and callers can be asked for
 * a token. It has no TLS and no limits per caller, and work that ignores interrupts runs on past its
 * time limit; {@code docs/rest-api.md} says what needs a proxy, and lists the endpoints.
 *
 * <p>The timeouts for receiving and sending and the connection limit are settings of the HTTP server
 * of the JDK. The JDK reads them once per process, when the first server is created; they are only
 * set here if they are not given as system properties already.
 */
final class Server {

    private static final String JSON = "application/json; charset=utf-8";
    private static final String XML = "application/xml; charset=utf-8";
    private static final String PDF = "application/pdf";
    /** The media types of a body that is JSON. */
    private static final Set<String> JSON_BODY = Collections.singleton("application/json");
    /** The media types of a body that is an invoice as JSON, XML or PDF; the server reads which from the body. */
    private static final Set<String> INVOICE_BODY = Collections.unmodifiableSet(new LinkedHashSet<String>(
            Arrays.asList("application/json", "application/xml", "text/xml", "application/pdf",
                    "application/octet-stream")));
    /** The media types of a body that is a PDF. */
    private static final Set<String> PDF_BODY = Collections.unmodifiableSet(new LinkedHashSet<String>(
            Arrays.asList("application/pdf", "application/octet-stream")));
    private static final Set<String> QUERY_PARAMETERS = new HashSet<String>(Arrays.asList(
            "syntax", "rules", "calculate", "validate", "language"));
    private static final Set<String> HYBRID_PROPERTIES = new HashSet<String>(Arrays.asList(
            "pdf", "invoice", "xml", "profile", "rules", "calculate", "validate", "convert", "verify", "render",
            "language", "logo"));
    /**
     * Threads beyond the connection limit that read requests, so that a full server can still
     * answer "busy" and "health" at once.
     */
    private static final int SPARE_CONNECTION_THREADS = 4;
    /** The size of the buffer a body is read into first; it grows with what arrives. */
    private static final int FIRST_BODY_BUFFER = 64 * 1024;
    /** How long a thread that reads requests stays when there is nothing to read. */
    private static final int IDLE_CONNECTION_THREAD_SECONDS = 60;

    private final HttpServer http;
    private final ThreadPoolExecutor connections;
    private final ThreadPoolExecutor workers;
    /** A place for each request that is worked on or waits for a worker. */
    private final Semaphore admitted;
    /** A place for each request that is worked on; held until its work really ends. */
    private final Semaphore working;
    /** The most memory that the bodies of all requests take at once: (threads + queue) x largest body. */
    private final long bodyBudget;
    /** The memory that the bodies of requests take now, from the start of reading until their work ends. */
    private final AtomicLong bodyBytes = new AtomicLong();
    private final ServerLimits limits;
    private final byte[] tokenDigest;
    private final PrintStream log;
    private final CountDownLatch stopped = new CountDownLatch(1);
    private final AtomicBoolean stopping = new AtomicBoolean();
    /** The error that made the server stop, or {@code null}. */
    private final AtomicReference<Throwable> failure = new AtomicReference<Throwable>();
    private final Map<String, Work> extraEndpoints = new ConcurrentHashMap<String, Work>();

    /**
     * Creates the server without starting it.
     *
     * @param address where to listen; port 0 picks a free port
     * @param limits the limits of the server
     * @param log where unexpected failures are reported
     */
    Server(InetSocketAddress address, ServerLimits limits, PrintStream log) throws IOException {
        this.limits = limits;
        this.log = log;
        this.tokenDigest = limits.token == null ? null : sha256(limits.token);
        this.admitted = new Semaphore(limits.threads + limits.queue);
        this.working = new Semaphore(limits.threads);
        this.bodyBudget = (long) (limits.threads + limits.queue) * limits.maxBody;
        configureJdkServer(limits);
        // The HTTP server of the JDK reads the request line and the headers on these threads, so a slow
        // client holds one until --request-timeout. The pool grows up to one thread for every connection
        // the server lets in, so slow clients cannot starve the others, and shrinks again when idle.
        this.connections = growingPool("faktur4j-http-", limits.threads + limits.queue + SPARE_CONNECTION_THREADS,
                Math.max(limits.threads + limits.queue, connectionLimit(limits)) + SPARE_CONNECTION_THREADS);
        this.workers = pool("faktur4j-work-", limits.threads);
        this.http = HttpServer.create(address, 0);
        http.setExecutor(connections);
        http.createContext("/", this::handle);
    }

    /**
     * Sets the timeouts and the connection limit of the HTTP server of the JDK, where they are not
     * given as system properties. They are in seconds; Java versions that do not know a setting
     * ignore it, as Java 8 does with {@code jdk.httpserver.maxConnections}.
     */
    static void configureJdkServer(ServerLimits limits) {
        setIfAbsent("sun.net.httpserver.maxReqTime", limits.requestTimeoutSeconds);
        setIfAbsent("sun.net.httpserver.maxRspTime", limits.responseTimeoutSeconds());
        setIfAbsent("jdk.httpserver.maxConnections", limits.maxConnections);
    }

    private static void setIfAbsent(String name, int value) {
        if (System.getProperty(name) == null) {
            System.setProperty(name, Integer.toString(value));
        }
    }

    /**
     * The connection limit the HTTP server of the JDK applies: the system property, which wins over
     * the option. Java versions before 21 may not apply it; the pool is sized by it all the same.
     */
    private static int connectionLimit(ServerLimits limits) {
        Integer property = Integer.getInteger("jdk.httpserver.maxConnections");
        return property != null && property > 0 ? property : limits.maxConnections;
    }

    private static ThreadFactory threads(final String prefix) {
        final AtomicInteger number = new AtomicInteger();
        return runnable -> {
            Thread thread = new Thread(runnable, prefix + number.incrementAndGet());
            thread.setDaemon(true);
            return thread;
        };
    }

    private static ThreadPoolExecutor pool(String prefix, int size) {
        return new ThreadPoolExecutor(size, size, 0, TimeUnit.MILLISECONDS, new LinkedBlockingQueue<Runnable>(),
                threads(prefix));
    }

    /**
     * A pool that keeps {@code core} threads, starts more up to {@code max} while there are more
     * tasks than threads, ends the extra ones after a minute without work, and queues tasks only when
     * all {@code max} threads are busy. A plain ThreadPoolExecutor with an unbounded queue never
     * grows past its core threads.
     */
    static ThreadPoolExecutor growingPool(String prefix, int core, int max) {
        return new GrowingPool(prefix, core, Math.max(core, max));
    }

    /** See {@link #growingPool}; the technique is the one of many servlet containers. */
    private static final class GrowingPool extends ThreadPoolExecutor {

        /** Tasks handed to the pool that have not ended yet, running or waiting. */
        private final AtomicInteger unfinished = new AtomicInteger();

        GrowingPool(String prefix, int core, int max) {
            super(core, max, IDLE_CONNECTION_THREAD_SECONDS, TimeUnit.SECONDS, new GrowingQueue(), threads(prefix),
                    (task, executor) -> {
                        if (executor.isShutdown() || !((GrowingQueue) executor.getQueue()).queue(task)) {
                            throw new RejectedExecutionException("The server is stopped.");
                        }
                    });
            ((GrowingQueue) getQueue()).pool = this;
        }

        @Override
        public void execute(Runnable task) {
            unfinished.incrementAndGet();
            try {
                super.execute(task);
            } catch (RejectedExecutionException e) {
                unfinished.decrementAndGet();
                throw e;
            }
        }

        @Override
        protected void afterExecute(Runnable task, Throwable failure) {
            unfinished.decrementAndGet();
        }

        /** Whether a new thread should take the task instead of the queue. */
        boolean shouldGrow() {
            int threads = getPoolSize();
            return unfinished.get() > threads && threads < getMaximumPoolSize();
        }
    }

    /** Refuses a task while the pool should start a thread for it, so that the pool grows first. */
    private static final class GrowingQueue extends LinkedBlockingQueue<Runnable> {

        private static final long serialVersionUID = 1L;

        private transient volatile GrowingPool pool;

        @Override
        public boolean offer(Runnable task) {
            GrowingPool executor = pool;
            return executor != null && executor.shouldGrow() ? false : super.offer(task);
        }

        /** Queues a task the pool had no thread for. */
        boolean queue(Runnable task) {
            return super.offer(task);
        }
    }

    void start() {
        http.start();
    }

    /** Stops the server; requests in progress get up to two seconds to finish. Later calls do nothing. */
    void stop() {
        if (!stopping.compareAndSet(false, true)) {
            return;
        }
        http.stop(2);
        connections.shutdownNow();
        workers.shutdownNow();
        stopped.countDown();
    }

    /** Waits until the server is stopped. */
    void awaitStop() {
        try {
            stopped.await();
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }

    InetSocketAddress address() {
        return http.getAddress();
    }

    /**
     * The error that made the server stop, or {@code null} if it did not stop on its own. The JVM
     * may not work reliably after it, so the process should end and be started again.
     */
    Throwable failure() {
        return failure.get();
    }

    /**
     * Stops the server after an error that may have left the JVM broken: it ran out of memory, or
     * reports a flaw of its own. A deep recursion ({@link StackOverflowError}) is not among them: it
     * ends with the stack of its thread, and leaves the rest as it was.
     */
    private void failed(Throwable error) {
        if (failure.compareAndSet(null, error)) {
            log.println(printable("The server stops after " + error + ": the JVM may not work reliably any more. "
                    + "Start the server again."));
            Thread stopper = new Thread(this::stop, "faktur4j-stop");
            stopper.setDaemon(true);
            stopper.start();
        }
    }

    static boolean isFatal(Throwable error) {
        return error instanceof VirtualMachineError && !(error instanceof StackOverflowError);
    }

    /** The memory that the bodies of requests take now; for tests. */
    long bodyBytes() {
        return bodyBytes.get();
    }

    // ---- requests ----

    private void handle(HttpExchange exchange) throws IOException {
        try {
            try {
                route(exchange);
            } catch (HttpError e) {
                if (e.retryAfterSeconds > 0) {
                    exchange.getResponseHeaders().set("Retry-After", Integer.toString(e.retryAfterSeconds));
                }
                error(exchange, e.status, e.code, e.getMessage(), null);
            } catch (RulesBrokenException e) {
                Map<String, Object> details = new LinkedHashMap<String, Object>();
                if (e.validation() != null) {
                    details.put("validation", ValidationResultJson.toMap(e.validation()));
                } else {
                    details.put("failures", new ArrayList<Object>(e.pdfFailures()));
                }
                error(exchange, 422, e.validation() != null ? "invalid-invoice" : "invalid-pdf", e.getMessage(),
                        details);
            } catch (NotPdfAException e) {
                error(exchange, 422, "not-pdfa", e.getMessage(), null);
            } catch (UsageException e) {
                error(exchange, 400, "bad-request", e.getMessage(), null);
            } catch (InvoiceFormatException e) {
                error(exchange, 400, "unreadable", e.getMessage(), null);
            } catch (RuntimeException e) {
                log.println(printable("Unexpected failure in " + exchange.getRequestMethod() + " "
                        + exchange.getRequestURI().getPath() + ": " + e));
                error(exchange, 500, "internal-error", "The request failed unexpectedly.", null);
            }
        } finally {
            exchange.close();
        }
    }

    private void route(HttpExchange exchange) throws IOException {
        String path = exchange.getRequestURI().getPath();
        if ("/health".equals(path)) {
            // Without a token and without a place, so that health checks work on a busy server.
            method(exchange, "GET");
            Map<String, Object> health = new LinkedHashMap<String, Object>();
            health.put("status", "ok");
            health.put("version", Cli.version());
            respond(exchange, 200, JSON, json(health));
            return;
        }
        authorize(exchange);
        final Map<String, String> query = query(exchange.getRequestURI().getRawQuery());
        switch (path) {
            case "/v1/schema":
                method(exchange, "GET");
                respond(exchange, 200, JSON, InvoiceJsonSchema.toJson().getBytes(StandardCharsets.UTF_8));
                return;
            case "/v1/invoice/xml":
                post(exchange, JSON_BODY);
                process(exchange, XML, body -> Documents.xml(prepared(body, query), query.get("syntax")));
                return;
            case "/v1/invoice/json":
                post(exchange, INVOICE_BODY);
                process(exchange, JSON, body -> InvoiceJsonWriter.create()
                        .toBytes(Documents.prepare(Documents.read(body), flag(query, "calculate", false), false,
                                null)));
                return;
            case "/v1/invoice/render":
                post(exchange, INVOICE_BODY);
                process(exchange, PDF, body -> Documents.render(Documents.prepare(Documents.read(body),
                        flag(query, "calculate", false), false, null), query.get("language"), null));
                return;
            case "/v1/invoice/validate":
                post(exchange, INVOICE_BODY);
                process(exchange, JSON, body -> ValidationResultJson.toJson(Documents.validate(body,
                        flag(query, "calculate", false), query.get("rules"))).getBytes(StandardCharsets.UTF_8));
                return;
            case "/v1/invoice/pdf":
                post(exchange, JSON_BODY);
                process(exchange, PDF, this::hybrid);
                return;
            case "/v1/pdf/verify":
                post(exchange, PDF_BODY);
                process(exchange, JSON, body -> {
                    PdfAReport report = PdfAValidator.create().validate(body);
                    Map<String, Object> result = new LinkedHashMap<String, Object>();
                    result.put("compliant", report.isCompliant());
                    result.put("flavour", report.flavour());
                    result.put("failures", new ArrayList<Object>(report.failures()));
                    return json(result);
                });
                return;
            default:
                Work extra = extraEndpoints.get(path);
                if (extra == null) {
                    throw new HttpError(404, "not-found", "There is no " + path + ".");
                }
                post(exchange, INVOICE_BODY);
                process(exchange, "application/octet-stream", extra);
        }
    }

    /** Adds an endpoint that takes a POST and answers with what the work returns; for tests of the limits. */
    void addEndpoint(String path, Work work) {
        extraEndpoints.put(path, work);
    }

    // ---- limits ----

    /** The work on the body of one request. */
    interface Work {
        byte[] run(byte[] body);
    }

    /**
     * Reads the body and has a worker do the work, within the limits: a body that the memory for
     * bodies has no room for, a request that finds the queue full, or no worker within the request
     * timeout, is answered "busy"; work that takes longer than the processing timeout is answered
     * "timeout".
     *
     * <p>The body is read before the request takes a place among the workers and in the queue, so
     * that clients that send their bodies slowly hold a connection and the memory of what they have
     * sent, not a place. The JDK cuts off a request that has not arrived within the request timeout.
     */
    private void process(HttpExchange exchange, String type, Work work) throws IOException {
        // A body that is too large is refused before anything else, as it can never succeed.
        long declared = declaredLength(exchange);
        Reservation reservation = new Reservation();
        boolean handedOver = false;
        byte[] answer;
        try {
            byte[] body = body(exchange, declared, reservation);
            if (!admitted.tryAcquire()) {
                throw busy();
            }
            try {
                if (!working.tryAcquire(limits.requestTimeoutSeconds, TimeUnit.SECONDS)) {
                    throw busy();
                }
                Job job = new Job(work, body, reservation);
                body = null;
                try {
                    workers.execute(job);
                    handedOver = true;
                } catch (RejectedExecutionException e) {
                    working.release();
                    throw new HttpError(503, "busy", "The server is stopping.");
                }
                answer = job.await(limits.processingTimeoutSeconds);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                throw new HttpError(503, "busy", "The server is stopping.");
            } finally {
                // Given back before the answer is sent: a client that sends its next request as soon as it
                // has the answer must find the place free again, not get "busy".
                admitted.release();
            }
        } finally {
            // A job gives the memory of its body back when it ends.
            if (!handedOver) {
                reservation.release();
            }
        }
        respond(exchange, 200, type, answer);
    }

    private static HttpError busy() {
        HttpError error = new HttpError(503, "busy", "The server is busy. Try again shortly.");
        error.retryAfterSeconds = 1;
        return error;
    }

    /** The share of the memory for bodies that one request holds, until it is given back. */
    private final class Reservation {

        private final AtomicLong bytes = new AtomicLong();

        /** Takes more of the memory for bodies, or answers "busy" when there is not enough left. */
        void grow(long more) {
            for (long used = bodyBytes.get(); ; used = bodyBytes.get()) {
                if (used + more > bodyBudget) {
                    throw busy();
                }
                if (bodyBytes.compareAndSet(used, used + more)) {
                    bytes.addAndGet(more);
                    return;
                }
            }
        }

        /** Gives back part of the memory. */
        void shrink(long fewer) {
            bytes.addAndGet(-fewer);
            bodyBytes.addAndGet(-fewer);
        }

        /** Gives back all of the memory; later calls do nothing. */
        void release() {
            bodyBytes.addAndGet(-bytes.getAndSet(0));
        }
    }

    /**
     * The work on one request, run by a worker. Its place among the workers and the memory of its
     * body are given back when the work really ends, even if nobody waits for the answer any more,
     * so that work that runs too long keeps counting against the limits.
     */
    private final class Job implements Runnable {

        private final Work work;
        private final Reservation reservation;
        private final CompletableFuture<byte[]> result = new CompletableFuture<byte[]>();
        private byte[] body;
        private Thread thread;
        private boolean abandoned;

        Job(Work work, byte[] body, Reservation reservation) {
            this.work = work;
            this.body = body;
            this.reservation = reservation;
        }

        @Override
        public void run() {
            synchronized (this) {
                if (abandoned) {
                    body = null;
                    end();
                    return;
                }
                thread = Thread.currentThread();
            }
            try {
                // Handed over, not kept here, so that the work can let go of the body once it has read it.
                result.complete(work.run(take()));
            } catch (Throwable e) {
                // The request is answered with 500 in any case. An error that may have broken the JVM
                // stops the server too, and goes on to the thread, which ends.
                result.completeExceptionally(e);
                if (isFatal(e)) {
                    failed(e);
                    throw (VirtualMachineError) e;
                }
            } finally {
                synchronized (this) {
                    thread = null;
                    // An interrupt meant for this work must not reach the next one.
                    Thread.interrupted();
                }
                end();
            }
        }

        private synchronized byte[] take() {
            byte[] taken = body;
            body = null;
            return taken;
        }

        private void end() {
            reservation.release();
            working.release();
        }

        byte[] await(int seconds) throws InterruptedException {
            try {
                return result.get(seconds, TimeUnit.SECONDS);
            } catch (TimeoutException e) {
                abandon();
                log.println("A request took longer than the processing timeout of " + seconds + " seconds and was "
                        + "answered with 503; its worker stays busy until the work ends.");
                throw new HttpError(503, "timeout", "The request took longer than the processing timeout of " + seconds
                        + " seconds.");
            } catch (ExecutionException e) {
                Throwable cause = e.getCause();
                if (cause instanceof RuntimeException) {
                    throw (RuntimeException) cause;
                }
                throw new IllegalStateException(cause);
            } catch (InterruptedException e) {
                abandon();
                throw e;
            }
        }

        private synchronized void abandon() {
            abandoned = true;
            if (thread != null) {
                thread.interrupt();
            }
        }
    }

    /** Refuses the request unless it carries the token, if the server has one. */
    private void authorize(HttpExchange exchange) {
        if (tokenDigest == null) {
            return;
        }
        String header = exchange.getRequestHeaders().getFirst("Authorization");
        String prefix = "Bearer ";
        boolean valid = header != null && header.regionMatches(true, 0, prefix, 0, prefix.length())
                // Comparing digests takes the same time for every token, whatever its length.
                && MessageDigest.isEqual(tokenDigest, sha256(header.substring(prefix.length()).trim()));
        if (!valid) {
            exchange.getResponseHeaders().set("WWW-Authenticate", "Bearer");
            throw new HttpError(401, "unauthorized", "Send the token of the server as 'Authorization: Bearer "
                    + "<token>'.");
        }
    }

    private static byte[] sha256(String text) {
        try {
            return MessageDigest.getInstance("SHA-256").digest(text.getBytes(StandardCharsets.UTF_8));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("Every Java has SHA-256.", e);
        }
    }

    /** Reads the invoice of a request, calculates it if asked to and checks it unless told not to. */
    private static Invoice prepared(byte[] body, Map<String, String> query) {
        if (Documents.kind(body) != Documents.Kind.JSON) {
            throw new InvoiceFormatException("The body has to be an invoice in the faktur4j JSON format.");
        }
        return Documents.prepare(InvoiceJsonReader.create().read(body), flag(query, "calculate", false),
                flag(query, "validate", true), query.get("rules"));
    }

    /**
     * Builds a hybrid PDF from a JSON object with the PDF in Base64 as {@code pdf}, or
     * {@code render} to have it drawn, and either the invoice as {@code invoice} or finished CII XML
     * in Base64 as {@code xml}. Converting the PDF with Ghostscript has to be allowed.
     */
    private byte[] hybrid(byte[] body) {
        Object parsed = Json.parse(body);
        // The body is not needed any more; the PDF in it, decoded, can be as large.
        body = null;
        if (!(parsed instanceof Map)) {
            throw new InvoiceFormatException("The body has to be a JSON object.");
        }
        Map<?, ?> request = (Map<?, ?>) parsed;
        for (Object key : request.keySet()) {
            if (!HYBRID_PROPERTIES.contains(String.valueOf(key))) {
                throw new InvoiceFormatException("Unknown property '" + key + "'.");
            }
        }
        boolean convert = flag(request, "convert", false);
        if (convert && !limits.convert) {
            // Ghostscript is large and has had flaws that let a crafted file escape -dSAFER.
            throw new HttpError(403, "convert-not-allowed", "This server does not convert PDFs to PDF/A. Send a "
                    + "PDF/A file, or have the server started with --allow-convert.");
        }
        byte[] pdf = base64(request, "pdf");
        boolean render = flag(request, "render", false);
        if ((pdf == null) != render) {
            throw new InvoiceFormatException("Give either 'pdf' with the PDF in Base64, or 'render': true to have "
                    + "the invoice drawn.");
        }
        String language = string(request, "language");
        byte[] logo = base64(request, "logo");
        if (!render && (language != null || logo != null)) {
            throw new InvoiceFormatException("'language' and 'logo' need 'render': true.");
        }
        Object invoice = request.get("invoice");
        byte[] xml = base64(request, "xml");
        if ((invoice == null) == (xml == null)) {
            throw new InvoiceFormatException("Give either 'invoice' with the invoice or 'xml' with CII XML in Base64.");
        }
        Invoice read = null;
        HybridProfile profile = Documents.profile(string(request, "profile"));
        if (invoice != null) {
            String rules = string(request, "rules") == null ? string(request, "profile") : string(request, "rules");
            read = Documents.prepare(InvoiceJsonReader.create().fromValue(invoice),
                    flag(request, "calculate", false), flag(request, "validate", true), rules);
            xml = Documents.xml(read, "cii", profile == null ? null : profile.profile());
        } else if (render) {
            read = Documents.read(xml);
        }
        if (render) {
            pdf = Documents.render(read, language, logo);
        }
        return Documents.hybrid(pdf, xml, profile, convert, flag(request, "verify", false));
    }

    // ---- small helpers ----

    private static void method(HttpExchange exchange, String expected) {
        if (!expected.equals(exchange.getRequestMethod())) {
            exchange.getResponseHeaders().set("Allow", expected);
            throw new HttpError(405, "method-not-allowed", "Use " + expected + " for "
                    + exchange.getRequestURI().getPath() + ".");
        }
    }

    /**
     * Refuses the request unless it is a POST with a body of one of the given media types. A web page
     * can send any site a POST with {@code text/plain}, {@code multipart/form-data} or
     * {@code application/x-www-form-urlencoded}, or with no type, without asking it first; a server on
     * the same machine without a token would otherwise do what such a page asks.
     */
    private static void post(HttpExchange exchange, Set<String> types) {
        method(exchange, "POST");
        String header = exchange.getRequestHeaders().getFirst("Content-Type");
        int parameters = header == null ? -1 : header.indexOf(';');
        String type = header == null ? null
                : (parameters < 0 ? header : header.substring(0, parameters)).trim().toLowerCase(Locale.ROOT);
        if (type == null || !types.contains(type)) {
            throw new HttpError(415, "unsupported-media-type", (type == null ? "The request has no Content-Type"
                    : "The Content-Type " + type + " is not taken here") + "; send the body as "
                    + String.join(", ", types) + ".");
        }
    }

    /** The length the head announces, or -1 for none; a length above the limit is refused. */
    private long declaredLength(HttpExchange exchange) {
        String length = exchange.getRequestHeaders().getFirst("Content-Length");
        if (length == null) {
            return -1;
        }
        long declared;
        try {
            declared = Long.parseLong(length.trim());
        } catch (NumberFormatException e) {
            throw new HttpError(400, "bad-request", "The Content-Length is not a number.");
        }
        if (declared > limits.maxBody) {
            throw tooLarge();
        }
        return declared;
    }

    /**
     * Reads the body into a buffer that grows with what arrives, up to the announced length: a client
     * that announces a large body and sends little holds little memory. With a length, the buffer ends
     * up exactly as large as the body and is not copied again.
     */
    private byte[] body(HttpExchange exchange, long declared, Reservation reservation) throws IOException {
        int maxBody = limits.maxBody;
        int end = declared >= 0 ? (int) declared : maxBody;
        byte[] buffer = new byte[Math.min(end, FIRST_BODY_BUFFER)];
        reservation.grow(buffer.length);
        int length = 0;
        byte[] chunk = new byte[8192];
        try (InputStream in = exchange.getRequestBody()) {
            for (int n = in.read(chunk); n >= 0; n = in.read(chunk)) {
                if (length + n > maxBody) {
                    throw tooLarge();
                }
                if (length + n > buffer.length) {
                    int size = (int) Math.min(Math.max(2L * buffer.length, length + n), Math.max(end, length + n));
                    reservation.grow(size - buffer.length);
                    buffer = Arrays.copyOf(buffer, size);
                }
                System.arraycopy(chunk, 0, buffer, length, n);
                length += n;
            }
        }
        if (length == 0) {
            throw new HttpError(400, "bad-request", "The request has no body.");
        }
        if (length == buffer.length) {
            return buffer;
        }
        reservation.shrink(buffer.length - length);
        return Arrays.copyOf(buffer, length);
    }

    private HttpError tooLarge() {
        return new HttpError(413, "too-large", "The body is larger than " + limits.maxBody / (1024 * 1024)
                + " MB.");
    }

    private static Map<String, String> query(String raw) {
        Map<String, String> query = new HashMap<String, String>();
        if (raw != null) {
            for (String pair : raw.split("&")) {
                if (pair.isEmpty()) {
                    continue;
                }
                int equals = pair.indexOf('=');
                String name = decode(equals < 0 ? pair : pair.substring(0, equals));
                if (!QUERY_PARAMETERS.contains(name)) {
                    throw new HttpError(400, "bad-request", "Unknown query parameter '" + name + "'.");
                }
                query.put(name, equals < 0 ? "true" : decode(pair.substring(equals + 1)));
            }
        }
        return query;
    }

    private static String decode(String text) {
        try {
            return URLDecoder.decode(text, "UTF-8");
        } catch (UnsupportedEncodingException | IllegalArgumentException e) {
            throw new HttpError(400, "bad-request", "The query cannot be decoded.");
        }
    }

    private static boolean flag(Map<?, ?> values, String name, boolean fallback) {
        Object value = values.get(name);
        if (value == null) {
            return fallback;
        }
        if (value instanceof Boolean) {
            return (Boolean) value;
        }
        if ("true".equals(value) || "false".equals(value)) {
            return "true".equals(value);
        }
        throw new HttpError(400, "bad-request", "'" + name + "' has to be true or false.");
    }

    private static String string(Map<?, ?> values, String name) {
        Object value = values.get(name);
        if (value == null || value instanceof String) {
            return (String) value;
        }
        throw new HttpError(400, "bad-request", "'" + name + "' has to be a string.");
    }

    private static byte[] base64(Map<?, ?> values, String name) {
        String text = string(values, name);
        try {
            return text == null ? null : decodeBase64(text);
        } catch (IllegalArgumentException e) {
            throw new HttpError(400, "bad-request", "'" + name + "' is not valid Base64.");
        }
    }

    /**
     * Decodes Base64 that may contain white space, as many encoders break the lines, without a copy
     * of the text: the decoded bytes are written block by block into an array of their exact size.
     * The padding at the end may be left out.
     *
     * @throws IllegalArgumentException if the text is not Base64
     */
    static byte[] decodeBase64(String text) {
        int data = 0;
        int padding = 0;
        for (int i = 0; i < text.length(); i++) {
            char c = text.charAt(i);
            if (c == '=') {
                padding++;
            } else if (!isSpace(c)) {
                if (padding > 0) {
                    throw new IllegalArgumentException("Base64 continues after its padding.");
                }
                data++;
            }
        }
        if (data % 4 == 1 || padding > 2 || (padding > 0 && (data + padding) % 4 != 0)) {
            throw new IllegalArgumentException("Base64 ends wrongly.");
        }
        byte[] decoded = new byte[(int) ((long) data * 3 / 4)];
        Base64.Decoder decoder = Base64.getDecoder();
        // A multiple of four characters, so that every block but the last decodes on its own.
        byte[] block = new byte[4096];
        int filled = 0;
        int written = 0;
        for (int i = 0; i < text.length(); i++) {
            char c = text.charAt(i);
            if (c == '=' || isSpace(c)) {
                continue;
            }
            if (c > 0x7f) {
                throw new IllegalArgumentException("Base64 has no character " + c + ".");
            }
            block[filled++] = (byte) c;
            if (filled == block.length) {
                written += decodeBlock(decoder, block, filled, decoded, written);
                filled = 0;
            }
        }
        decodeBlock(decoder, block, filled, decoded, written);
        return decoded;
    }

    private static int decodeBlock(Base64.Decoder decoder, byte[] block, int length, byte[] target, int offset) {
        if (length == 0) {
            return 0;
        }
        ByteBuffer bytes = decoder.decode(ByteBuffer.wrap(block, 0, length));
        int decoded = bytes.remaining();
        bytes.get(target, offset, decoded);
        return decoded;
    }

    /** The white space that {@code \s} of a regular expression matches. */
    private static boolean isSpace(char c) {
        return c == ' ' || c == '\t' || c == '\n' || c == 0x0B || c == '\f' || c == '\r';
    }

    /**
     * A text for the log with its control characters and line separators written as Unicode escapes:
     * the decoded path of a request may contain line breaks, and must not add lines of its own to the
     * log.
     */
    static String printable(String text) {
        StringBuilder result = null;
        for (int i = 0; i < text.length(); i++) {
            char c = text.charAt(i);
            boolean control = Character.isISOControl(c) || c == '\u2028' || c == '\u2029';
            if (control && result == null) {
                result = new StringBuilder(text.length() + 16).append(text, 0, i);
            }
            if (control) {
                result.append(String.format(Locale.ROOT, "\\u%04x", (int) c));
            } else if (result != null) {
                result.append(c);
            }
        }
        return result == null ? text : result.toString();
    }

    private static byte[] json(Map<String, Object> value) {
        return Json.write(value, true).getBytes(StandardCharsets.UTF_8);
    }

    private static void error(HttpExchange exchange, int status, String code, String message,
            Map<String, Object> details) throws IOException {
        Map<String, Object> error = new LinkedHashMap<String, Object>();
        error.put("code", code);
        error.put("message", message);
        Map<String, Object> body = new LinkedHashMap<String, Object>();
        body.put("error", error);
        if (details != null) {
            body.putAll(details);
        }
        respond(exchange, status, JSON, json(body));
    }

    private static void respond(HttpExchange exchange, int status, String type, byte[] body) throws IOException {
        exchange.getResponseHeaders().set("Content-Type", type);
        exchange.getResponseHeaders().set("Cache-Control", "no-store");
        exchange.getResponseHeaders().set("X-Content-Type-Options", "nosniff");
        exchange.sendResponseHeaders(status, body.length);
        try (OutputStream out = exchange.getResponseBody()) {
            out.write(body);
        }
    }

    /** An error that maps to one HTTP status. */
    private static final class HttpError extends RuntimeException {

        private static final long serialVersionUID = 1L;

        private final int status;
        private final String code;
        private int retryAfterSeconds;

        HttpError(int status, String code, String message) {
            super(message);
            this.status = status;
            this.code = code;
        }
    }
}
