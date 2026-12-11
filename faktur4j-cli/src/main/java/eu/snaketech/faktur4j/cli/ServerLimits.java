package eu.snaketech.faktur4j.cli;

/**
 * The limits of the REST server: how much it takes, how many requests it works on and waits for, how
 * long it waits, who may call it and whether it runs Ghostscript for them.
 */
final class ServerLimits {

    /** The default largest request body: 32 MB. */
    static final int DEFAULT_MAX_BODY = 32 * 1024 * 1024;
    /** The default number of requests worked on at once. */
    static final int DEFAULT_THREADS = 8;
    /** The default number of requests that may wait for a free worker. */
    static final int DEFAULT_QUEUE = 16;
    /** The default time for a request to arrive, and again for a free worker and for the answer to leave. */
    static final int DEFAULT_REQUEST_TIMEOUT = 30;
    /** The default time for the work on one request. Ghostscript gets up to 120 seconds of its own. */
    static final int DEFAULT_PROCESSING_TIMEOUT = 180;
    /** The default largest number of open connections. */
    static final int DEFAULT_MAX_CONNECTIONS = 256;

    final int maxBody;
    final int threads;
    final int queue;
    final int requestTimeoutSeconds;
    final int processingTimeoutSeconds;
    final int maxConnections;
    /** The token callers have to send as {@code Authorization: Bearer <token>}, or {@code null} for none. */
    final String token;
    /** Whether {@code POST /v1/invoice/pdf} may convert a PDF to PDF/A with Ghostscript. */
    final boolean convert;

    ServerLimits(int maxBody, int threads, int queue, int requestTimeoutSeconds, int processingTimeoutSeconds,
            int maxConnections, String token, boolean convert) {
        this.maxBody = maxBody;
        this.threads = threads;
        this.queue = queue;
        this.requestTimeoutSeconds = requestTimeoutSeconds;
        this.processingTimeoutSeconds = processingTimeoutSeconds;
        this.maxConnections = maxConnections;
        this.token = token;
        this.convert = convert;
    }

    /** The limits the server has when no option is given. */
    static ServerLimits defaults() {
        return new ServerLimits(DEFAULT_MAX_BODY, DEFAULT_THREADS, DEFAULT_QUEUE, DEFAULT_REQUEST_TIMEOUT,
                DEFAULT_PROCESSING_TIMEOUT, DEFAULT_MAX_CONNECTIONS, null, false);
    }

    ServerLimits withMaxBody(int bytes) {
        return new ServerLimits(bytes, threads, queue, requestTimeoutSeconds, processingTimeoutSeconds,
                maxConnections, token, convert);
    }

    ServerLimits withWorkers(int threads, int queue) {
        return new ServerLimits(maxBody, threads, queue, requestTimeoutSeconds, processingTimeoutSeconds,
                maxConnections, token, convert);
    }

    ServerLimits withTimeouts(int requestSeconds, int processingSeconds) {
        return new ServerLimits(maxBody, threads, queue, requestSeconds, processingSeconds, maxConnections, token,
                convert);
    }

    ServerLimits withMaxConnections(int connections) {
        return new ServerLimits(maxBody, threads, queue, requestTimeoutSeconds, processingTimeoutSeconds,
                connections, token, convert);
    }

    ServerLimits withToken(String token) {
        return new ServerLimits(maxBody, threads, queue, requestTimeoutSeconds, processingTimeoutSeconds,
                maxConnections, token, convert);
    }

    /** Lets callers have a PDF converted to PDF/A with Ghostscript, or not. */
    ServerLimits withConvert(boolean allowed) {
        return new ServerLimits(maxBody, threads, queue, requestTimeoutSeconds, processingTimeoutSeconds,
                maxConnections, token, allowed);
    }

    /**
     * The longest time from the end of a request to the end of its answer: waiting for a worker, the
     * work itself and sending the answer.
     */
    int responseTimeoutSeconds() {
        return requestTimeoutSeconds + processingTimeoutSeconds + requestTimeoutSeconds;
    }
}
