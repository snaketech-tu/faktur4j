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
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Base64;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

/**
 * The REST server: the commands of the tool over HTTP, for programs in any language.
 *
 * <p>It keeps no state and no data. It has no authentication of its own and is meant to run next
 * to the program that uses it, or behind a gateway. See {@code docs/rest-api.md} for the endpoints.
 */
final class Server {

    private static final String JSON = "application/json; charset=utf-8";
    private static final String XML = "application/xml; charset=utf-8";
    private static final String PDF = "application/pdf";
    private static final Set<String> QUERY_PARAMETERS = new HashSet<String>(Arrays.asList(
            "syntax", "rules", "calculate", "validate", "language"));
    private static final Set<String> HYBRID_PROPERTIES = new HashSet<String>(Arrays.asList(
            "pdf", "invoice", "xml", "profile", "rules", "calculate", "validate", "convert", "verify", "render",
            "language", "logo"));

    private final HttpServer http;
    private final ExecutorService executor;
    private final int maxBody;
    private final PrintStream log;
    private final CountDownLatch stopped = new CountDownLatch(1);

    /**
     * Creates the server without starting it.
     *
     * @param address where to listen; port 0 picks a free port
     * @param maxBody the largest request body in bytes
     * @param threads the number of requests handled at once
     * @param log where unexpected failures are reported
     */
    Server(InetSocketAddress address, int maxBody, int threads, PrintStream log) throws IOException {
        this.maxBody = maxBody;
        this.log = log;
        this.http = HttpServer.create(address, 0);
        this.executor = Executors.newFixedThreadPool(threads);
        http.setExecutor(executor);
        http.createContext("/", this::handle);
    }

    void start() {
        http.start();
    }

    /** Stops the server; requests in progress get up to two seconds to finish. */
    void stop() {
        http.stop(2);
        executor.shutdownNow();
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

    // ---- requests ----

    private void handle(HttpExchange exchange) throws IOException {
        try {
            try {
                route(exchange);
            } catch (HttpError e) {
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
                log.println("Unexpected failure in " + exchange.getRequestMethod() + " "
                        + exchange.getRequestURI().getPath() + ": " + e);
                error(exchange, 500, "internal-error", "The request failed unexpectedly.", null);
            }
        } finally {
            exchange.close();
        }
    }

    private void route(HttpExchange exchange) throws IOException {
        String path = exchange.getRequestURI().getPath();
        Map<String, String> query = query(exchange.getRequestURI().getRawQuery());
        switch (path) {
            case "/health":
                method(exchange, "GET");
                Map<String, Object> health = new LinkedHashMap<String, Object>();
                health.put("status", "ok");
                health.put("version", Cli.version());
                respond(exchange, 200, JSON, json(health));
                return;
            case "/v1/schema":
                method(exchange, "GET");
                respond(exchange, 200, JSON, InvoiceJsonSchema.toJson().getBytes(StandardCharsets.UTF_8));
                return;
            case "/v1/invoice/xml":
                method(exchange, "POST");
                respond(exchange, 200, XML, Documents.xml(prepared(body(exchange), query), query.get("syntax")));
                return;
            case "/v1/invoice/json":
                method(exchange, "POST");
                respond(exchange, 200, JSON, InvoiceJsonWriter.create()
                        .toBytes(Documents.prepare(Documents.read(body(exchange)), flag(query, "calculate", false),
                                false, null)));
                return;
            case "/v1/invoice/render":
                method(exchange, "POST");
                respond(exchange, 200, PDF, Documents.render(Documents.prepare(Documents.read(body(exchange)),
                        flag(query, "calculate", false), false, null), query.get("language"), null));
                return;
            case "/v1/invoice/validate":
                method(exchange, "POST");
                Invoice invoice = Documents.prepare(Documents.read(body(exchange)), flag(query, "calculate", false),
                        false, null);
                respond(exchange, 200, JSON, ValidationResultJson.toJson(Documents.check(invoice, query.get("rules")))
                        .getBytes(StandardCharsets.UTF_8));
                return;
            case "/v1/invoice/pdf":
                method(exchange, "POST");
                respond(exchange, 200, PDF, hybrid(body(exchange)));
                return;
            case "/v1/pdf/verify":
                method(exchange, "POST");
                PdfAReport report = PdfAValidator.create().validate(body(exchange));
                Map<String, Object> result = new LinkedHashMap<String, Object>();
                result.put("compliant", report.isCompliant());
                result.put("flavour", report.flavour());
                result.put("failures", new ArrayList<Object>(report.failures()));
                respond(exchange, 200, JSON, json(result));
                return;
            default:
                throw new HttpError(404, "not-found", "There is no " + path + ".");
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
     * in Base64 as {@code xml}.
     */
    private static byte[] hybrid(byte[] body) {
        Object parsed = Json.parse(body);
        if (!(parsed instanceof Map)) {
            throw new InvoiceFormatException("The body has to be a JSON object.");
        }
        Map<?, ?> request = (Map<?, ?>) parsed;
        for (Object key : request.keySet()) {
            if (!HYBRID_PROPERTIES.contains(String.valueOf(key))) {
                throw new InvoiceFormatException("Unknown property '" + key + "'.");
            }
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
        return Documents.hybrid(pdf, xml, profile,
                flag(request, "convert", false), flag(request, "verify", false));
    }

    // ---- small helpers ----

    private static void method(HttpExchange exchange, String expected) {
        if (!expected.equals(exchange.getRequestMethod())) {
            exchange.getResponseHeaders().set("Allow", expected);
            throw new HttpError(405, "method-not-allowed", "Use " + expected + " for "
                    + exchange.getRequestURI().getPath() + ".");
        }
    }

    private byte[] body(HttpExchange exchange) throws IOException {
        ByteArrayOutputStream buffer = new ByteArrayOutputStream();
        byte[] chunk = new byte[8192];
        try (InputStream in = exchange.getRequestBody()) {
            for (int n = in.read(chunk); n >= 0; n = in.read(chunk)) {
                if (buffer.size() + n > maxBody) {
                    throw new HttpError(413, "too-large", "The body is larger than " + maxBody / (1024 * 1024)
                            + " MB.");
                }
                buffer.write(chunk, 0, n);
            }
        }
        if (buffer.size() == 0) {
            throw new HttpError(400, "bad-request", "The request has no body.");
        }
        return buffer.toByteArray();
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
            // Line breaks are allowed, as many Base64 encoders add them.
            return text == null ? null : Base64.getDecoder().decode(text.replaceAll("\\s", ""));
        } catch (IllegalArgumentException e) {
            throw new HttpError(400, "bad-request", "'" + name + "' is not valid Base64.");
        }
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

        HttpError(int status, String code, String message) {
            super(message);
            this.status = status;
            this.code = code;
        }
    }
}
