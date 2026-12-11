package eu.snaketech.faktur4j.cli;

import static org.assertj.core.api.Assertions.assertThat;

import eu.snaketech.faktur4j.cii.CiiReader;
import eu.snaketech.faktur4j.cii.CiiWriter;
import eu.snaketech.faktur4j.core.model.Invoice;
import eu.snaketech.faktur4j.core.samples.SampleInvoices;
import eu.snaketech.faktur4j.json.InvoiceJsonReader;
import eu.snaketech.faktur4j.json.InvoiceJsonWriter;
import eu.snaketech.faktur4j.json.Json;
import eu.snaketech.faktur4j.pdf.HybridPdfReader;
import eu.snaketech.faktur4j.pdf.HybridPdfWriter;
import eu.snaketech.faktur4j.pdf.samples.SamplePdfs;
import eu.snaketech.faktur4j.ubl.UblWriter;
import eu.snaketech.faktur4j.verapdf.PdfAValidator;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.PrintStream;
import java.net.HttpURLConnection;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.Base64;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import javax.imageio.ImageIO;
import org.apache.pdfbox.Loader;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.text.PDFTextStripper;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

class ServerTest {

    private static final Invoice INVOICE = SampleInvoices.valid().get("standard");
    private static final byte[] JSON = InvoiceJsonWriter.create().toBytes(INVOICE);
    private static final byte[] CII = CiiWriter.create().toBytes(INVOICE);
    private static final ByteArrayOutputStream LOG = new ByteArrayOutputStream();

    private static Server server;

    @BeforeAll
    static void start() throws IOException {
        server = new Server(new InetSocketAddress(InetAddress.getLoopbackAddress(), 0),
                ServerLimits.defaults().withMaxBody(1024 * 1024).withWorkers(2, 2),
                new PrintStream(LOG, true, "UTF-8"));
        server.start();
    }

    @AfterAll
    static void stop() {
        server.stop();
        server.awaitStop();
    }

    /** A response: its status, content type and body. */
    private static final class Response {
        int status;
        String type;
        byte[] body;

        String text() {
            return new String(body, StandardCharsets.UTF_8);
        }

        Map<?, ?> json() {
            return (Map<?, ?>) Json.parse(text());
        }

        String errorCode() {
            return (String) ((Map<?, ?>) json().get("error")).get("code");
        }

        String errorMessage() {
            return (String) ((Map<?, ?>) json().get("error")).get("message");
        }
    }

    private static Response call(String method, String path, byte[] body) throws IOException {
        return call(method, path, body, false);
    }

    private static Response call(String method, String path, byte[] body, boolean chunked) throws IOException {
        return call(method, path, body, chunked, body == null ? null : typeOf(body));
    }

    /** The media type of a body as a client would name it: JSON, XML or PDF. */
    static String typeOf(byte[] body) {
        if (body.length > 0 && (body[0] == '{' || body[0] == '[')) {
            return "application/json";
        }
        if (body.length > 0 && body[0] == '<') {
            return "application/xml";
        }
        return body.length > 0 && body[0] == '%' ? "application/pdf" : "application/octet-stream";
    }

    private static Response call(String method, String path, byte[] body, boolean chunked, String type)
            throws IOException {
        HttpURLConnection connection = (HttpURLConnection) new URL("http://127.0.0.1:" + server.address().getPort()
                + path).openConnection();
        connection.setRequestMethod(method);
        if (chunked) {
            connection.setChunkedStreamingMode(8192);
        }
        if (type != null) {
            connection.setRequestProperty("Content-Type", type);
        }
        if (body != null) {
            connection.setDoOutput(true);
            connection.getOutputStream().write(body);
        }
        Response response = new Response();
        response.status = connection.getResponseCode();
        response.type = connection.getContentType();
        InputStream in = response.status >= 400 ? connection.getErrorStream() : connection.getInputStream();
        ByteArrayOutputStream buffer = new ByteArrayOutputStream();
        byte[] chunk = new byte[8192];
        for (int n = in.read(chunk); n >= 0; n = in.read(chunk)) {
            buffer.write(chunk, 0, n);
        }
        in.close();
        response.body = buffer.toByteArray();
        return response;
    }

    private static byte[] envelope(Map<String, Object> properties) {
        return Json.write(properties, false).getBytes(StandardCharsets.UTF_8);
    }

    private static Map<String, Object> pdfRequest(byte[] pdf) {
        Map<String, Object> request = new LinkedHashMap<String, Object>();
        request.put("pdf", Base64.getEncoder().encodeToString(pdf));
        return request;
    }

    @Test
    void healthAndSchemaAnswer() throws IOException {
        Response health = call("GET", "/health", null);
        assertThat(health.status).isEqualTo(200);
        assertThat(health.type).isEqualTo("application/json; charset=utf-8");
        assertThat(health.json().get("status")).isEqualTo("ok");
        assertThat(health.json().get("version")).isEqualTo(Cli.version());

        Response schema = call("GET", "/v1/schema", null);
        assertThat(schema.status).isEqualTo(200);
        assertThat(schema.json().get("$id")).isEqualTo("urn:faktur4j:schema:invoice:1.2");
    }

    @Test
    void anInvoiceBecomesXml() throws IOException {
        Response cii = call("POST", "/v1/invoice/xml", JSON);
        assertThat(cii.status).as(cii.text()).isEqualTo(200);
        assertThat(cii.type).isEqualTo("application/xml; charset=utf-8");
        assertThat(cii.body).isEqualTo(CII);

        Response ubl = call("POST", "/v1/invoice/xml?syntax=ubl", JSON);
        assertThat(ubl.status).isEqualTo(200);
        assertThat(ubl.text()).contains("<Invoice xmlns=");
    }

    @Test
    void anInvoiceThatBreaksRulesIsRefusedWithTheResult() throws IOException {
        byte[] broken = InvoiceJsonWriter.create().toBytes(INVOICE.toBuilder().number(null).build());

        Response refused = call("POST", "/v1/invoice/xml", broken);
        assertThat(refused.status).isEqualTo(422);
        assertThat(refused.errorCode()).isEqualTo("invalid-invoice");
        Map<?, ?> validation = (Map<?, ?>) refused.json().get("validation");
        assertThat(validation.get("valid")).isEqualTo(false);
        assertThat((List<?>) validation.get("issues")).hasSize(1);

        assertThat(call("POST", "/v1/invoice/xml?validate=false", broken).status).isEqualTo(200);
    }

    @Test
    void calculationCanBeAskedFor() throws IOException {
        byte[] incomplete = InvoiceJsonWriter.create()
                .toBytes(INVOICE.toBuilder().totals(null).vatBreakdowns(java.util.Collections.emptyList()).build());

        assertThat(call("POST", "/v1/invoice/xml", incomplete).status).isEqualTo(422);
        Response calculated = call("POST", "/v1/invoice/xml?calculate=true", incomplete);
        assertThat(calculated.status).isEqualTo(200);
        assertThat(CiiReader.create().read(calculated.body)).isEqualTo(INVOICE);
        Response flag = call("POST", "/v1/invoice/xml?calculate", incomplete);
        assertThat(flag.status).isEqualTo(200);
    }

    @Test
    void invoicesAreValidated() throws IOException {
        Response valid = call("POST", "/v1/invoice/validate", CII);
        assertThat(valid.status).isEqualTo(200);
        assertThat(valid.json().get("valid")).isEqualTo(true);

        byte[] broken = InvoiceJsonWriter.create().toBytes(INVOICE.toBuilder().buyerReference(null).build());
        Response invalid = call("POST", "/v1/invoice/validate", broken);
        assertThat(invalid.status).isEqualTo(200);
        assertThat(invalid.json().get("valid")).isEqualTo(false);
        assertThat(call("POST", "/v1/invoice/validate?rules=en16931", broken).json().get("valid")).isEqualTo(true);
        assertThat(call("POST", "/v1/invoice/validate?rules=other", broken).status).isEqualTo(400);
    }

    @Test
    void aHybridPdfIsComparedWithItsVisibleContent() throws IOException {
        byte[] blank = HybridPdfWriter.create().embed(SamplePdfs.pdfA(3), CII);
        Response mismatch = call("POST", "/v1/invoice/validate", blank);
        assertThat(mismatch.status).isEqualTo(200);
        assertThat(mismatch.json().get("valid")).isEqualTo(false);
        assertThat(mismatch.text()).contains("\"VIS-01\"");

        Map<String, Object> drawn = new LinkedHashMap<>();
        drawn.put("invoice", InvoiceJsonWriter.create().toMap(INVOICE));
        drawn.put("render", true);
        Response hybrid = call("POST", "/v1/invoice/pdf", envelope(drawn));
        assertThat(hybrid.status).as(hybrid.text()).isEqualTo(200);
        Response match = call("POST", "/v1/invoice/validate", hybrid.body);
        assertThat(match.json().get("valid")).as(match.text()).isEqualTo(true);
    }

    @Test
    void xmlAndHybridPdfsBecomeJson() throws IOException {
        Response fromXml = call("POST", "/v1/invoice/json", CII);
        assertThat(fromXml.status).isEqualTo(200);
        assertThat(InvoiceJsonReader.create().read(fromXml.body)).isEqualTo(INVOICE);

        byte[] hybrid = HybridPdfWriter.create().embed(SamplePdfs.pdfA(3), CII);
        Response fromPdf = call("POST", "/v1/invoice/json", hybrid);
        assertThat(fromPdf.status).isEqualTo(200);
        assertThat(InvoiceJsonReader.create().read(fromPdf.body)).isEqualTo(INVOICE);
    }

    @Test
    void aHybridPdfIsBuiltFromAnInvoiceOrFromXml() throws IOException {
        Map<String, Object> fromInvoice = pdfRequest(SamplePdfs.pdfA(2));
        fromInvoice.put("invoice", InvoiceJsonWriter.create().toMap(INVOICE));
        fromInvoice.put("verify", true);
        Response first = call("POST", "/v1/invoice/pdf", envelope(fromInvoice));
        assertThat(first.status).as(first.text()).isEqualTo(200);
        assertThat(first.type).isEqualTo("application/pdf");
        assertThat(HybridPdfReader.create().extract(first.body).xml()).isEqualTo(CII);

        Map<String, Object> fromXml = pdfRequest(SamplePdfs.pdfA(2));
        fromXml.put("xml", Base64.getEncoder().encodeToString(CII));
        fromXml.put("profile", "EN 16931");
        Response second = call("POST", "/v1/invoice/pdf", envelope(fromXml));
        assertThat(second.status).isEqualTo(200);
        assertThat(HybridPdfReader.create().extract(second.body).fileName()).isEqualTo("factur-x.xml");
    }

    @Test
    void anInvoiceIsDrawn() throws IOException {
        byte[] ubl = UblWriter.create().toBytes(INVOICE);
        for (byte[] body : new byte[][] {JSON, CII, ubl}) {
            Response drawn = call("POST", "/v1/invoice/render?language=de", body);
            assertThat(drawn.status).as(drawn.text()).isEqualTo(200);
            assertThat(drawn.type).isEqualTo("application/pdf");
            assertThat(PdfAValidator.create().validate(drawn.body).isCompliant()).isTrue();
            assertThat(text(drawn.body)).contains("Rechnung " + INVOICE.number());
        }
        assertThat(text(call("POST", "/v1/invoice/render?language=en&calculate=true", JSON).body))
                .contains("Invoice " + INVOICE.number());

        Response unknown = call("POST", "/v1/invoice/render?language=it", JSON);
        assertThat(unknown.status).isEqualTo(400);
        assertThat(unknown.errorMessage()).isEqualTo("Unknown language 'it': use de, en or fr.");
    }

    @Test
    void ublBecomesJson() throws IOException {
        Response fromUbl = call("POST", "/v1/invoice/json", UblWriter.create().toBytes(INVOICE));
        assertThat(fromUbl.status).as(fromUbl.text()).isEqualTo(200);
        assertThat(InvoiceJsonReader.create().read(fromUbl.body)).isEqualTo(INVOICE);
        assertThat(call("POST", "/v1/invoice/validate", UblWriter.create().toBytes(INVOICE)).json().get("valid"))
                .isEqualTo(true);
    }

    @Test
    void aHybridPdfIsDrawnFromAnInvoiceOrFromXml() throws IOException {
        ByteArrayOutputStream png = new ByteArrayOutputStream();
        ImageIO.write(new BufferedImage(8, 4, BufferedImage.TYPE_INT_RGB), "png", png);
        Map<String, Object> fromInvoice = new LinkedHashMap<String, Object>();
        fromInvoice.put("render", true);
        fromInvoice.put("language", "en");
        fromInvoice.put("logo", Base64.getEncoder().encodeToString(png.toByteArray()));
        fromInvoice.put("invoice", InvoiceJsonWriter.create().toMap(INVOICE));
        fromInvoice.put("verify", true);
        Response first = call("POST", "/v1/invoice/pdf", envelope(fromInvoice));
        assertThat(first.status).as(first.text()).isEqualTo(200);
        assertThat(HybridPdfReader.create().extract(first.body).xml()).isEqualTo(CII);
        assertThat(text(first.body)).contains("Invoice " + INVOICE.number());

        Map<String, Object> fromXml = new LinkedHashMap<String, Object>();
        fromXml.put("render", true);
        fromXml.put("xml", Base64.getEncoder().encodeToString(CII));
        Response second = call("POST", "/v1/invoice/pdf", envelope(fromXml));
        assertThat(second.status).as(second.text()).isEqualTo(200);
        assertThat(HybridPdfReader.create().extract(second.body).xml()).isEqualTo(CII);
        assertThat(text(second.body)).contains("Rechnung " + INVOICE.number());

        fromXml.put("pdf", Base64.getEncoder().encodeToString(SamplePdfs.pdfA(2)));
        assertThat(call("POST", "/v1/invoice/pdf", envelope(fromXml)).errorMessage()).startsWith("Give either 'pdf'");
        fromXml.put("render", false);
        fromXml.put("language", "de");
        assertThat(call("POST", "/v1/invoice/pdf", envelope(fromXml)).errorMessage())
                .isEqualTo("'language' and 'logo' need 'render': true.");
        fromInvoice.put("logo", Base64.getEncoder().encodeToString(JSON));
        Response badLogo = call("POST", "/v1/invoice/pdf", envelope(fromInvoice));
        assertThat(badLogo.status).isEqualTo(400);
        assertThat(badLogo.errorCode()).isEqualTo("unreadable");
    }

    private static String text(byte[] pdf) throws IOException {
        try (PDDocument document = Loader.loadPDF(pdf)) {
            return new PDFTextStripper().getText(document);
        }
    }

    @Test
    void hybridRequestsAreChecked() throws IOException {
        Map<String, Object> plain = pdfRequest(SamplePdfs.plain());
        plain.put("xml", Base64.getEncoder().encodeToString(CII));
        Response notPdfA = call("POST", "/v1/invoice/pdf", envelope(plain));
        assertThat(notPdfA.status).isEqualTo(422);
        assertThat(notPdfA.errorCode()).isEqualTo("not-pdfa");
        plain.put("convert", true);
        Response notAllowed = call("POST", "/v1/invoice/pdf", envelope(plain));
        assertThat(notAllowed.status).isEqualTo(403);
        assertThat(notAllowed.errorCode()).isEqualTo("convert-not-allowed");
        assertThat(notAllowed.errorMessage()).contains("--allow-convert");

        Map<String, Object> both = pdfRequest(SamplePdfs.pdfA(2));
        assertThat(call("POST", "/v1/invoice/pdf", envelope(both)).errorMessage()).startsWith("Give either");
        both.put("xml", "!!!");
        assertThat(call("POST", "/v1/invoice/pdf", envelope(both)).errorMessage())
                .isEqualTo("'xml' is not valid Base64.");
        both.put("xml", 5);
        assertThat(call("POST", "/v1/invoice/pdf", envelope(both)).errorMessage())
                .isEqualTo("'xml' has to be a string.");
        both.put("xml", Base64.getEncoder().encodeToString(CII));
        both.put("verify", "yes");
        assertThat(call("POST", "/v1/invoice/pdf", envelope(both)).errorMessage())
                .isEqualTo("'verify' has to be true or false.");
        both.put("verify", false);
        both.put("colour", "red");
        assertThat(call("POST", "/v1/invoice/pdf", envelope(both)).errorMessage())
                .isEqualTo("Unknown property 'colour'.");

        Map<String, Object> noPdf = new LinkedHashMap<String, Object>();
        noPdf.put("xml", Base64.getEncoder().encodeToString(CII));
        assertThat(call("POST", "/v1/invoice/pdf", envelope(noPdf)).errorMessage()).contains("'pdf'");
        assertThat(call("POST", "/v1/invoice/pdf", "[]".getBytes(StandardCharsets.UTF_8)).errorMessage())
                .isEqualTo("The body has to be a JSON object.");

        Map<String, Object> invalid = pdfRequest(SamplePdfs.pdfA(2));
        invalid.put("invoice", InvoiceJsonWriter.create().toMap(INVOICE.toBuilder().number(null).build()));
        assertThat(call("POST", "/v1/invoice/pdf", envelope(invalid)).errorCode()).isEqualTo("invalid-invoice");
    }

    @Test
    void pdfsAreVerified() throws IOException {
        Response valid = call("POST", "/v1/pdf/verify", SamplePdfs.pdfA(3));
        assertThat(valid.status).isEqualTo(200);
        assertThat(valid.json().get("compliant")).isEqualTo(true);
        assertThat(valid.json().get("flavour")).isEqualTo("3b");

        Response invalid = call("POST", "/v1/pdf/verify", SamplePdfs.plain());
        assertThat(invalid.json().get("compliant")).isEqualTo(false);
        assertThat((List<?>) invalid.json().get("failures")).isNotEmpty();
    }

    @Test
    void wrongRequestsGetClearErrors() throws IOException {
        Response notFound = call("GET", "/v2/nothing", null);
        assertThat(notFound.status).isEqualTo(404);
        assertThat(notFound.errorCode()).isEqualTo("not-found");

        assertThat(call("GET", "/v1/invoice/xml", null).status).isEqualTo(405);
        assertThat(call("POST", "/health", JSON).status).isEqualTo(405);

        Response unreadable = call("POST", "/v1/invoice/xml", "{".getBytes(StandardCharsets.UTF_8));
        assertThat(unreadable.status).isEqualTo(400);
        assertThat(unreadable.errorCode()).isEqualTo("unreadable");
        assertThat(call("POST", "/v1/invoice/xml", CII, false, "application/json").errorMessage())
                .isEqualTo("The body has to be an invoice in the faktur4j JSON format.");

        assertThat(call("POST", "/v1/invoice/xml?syntax=edifact", JSON).status).isEqualTo(400);
        assertThat(call("POST", "/v1/invoice/xml?colour=red", JSON).errorMessage())
                .isEqualTo("Unknown query parameter 'colour'.");
        assertThat(call("POST", "/v1/invoice/xml?calculate=maybe", JSON).errorMessage())
                .isEqualTo("'calculate' has to be true or false.");
        assertThat(call("POST", "/v1/invoice/xml?syntax=%zz", JSON).status).isEqualTo(400);
        assertThat(call("POST", "/v1/invoice/xml", new byte[0], false, "application/json").errorMessage())
                .isEqualTo("The request has no body.");
    }

    @Test
    void aBodyHasToComeWithItsMediaType() throws IOException {
        // The types a web page can send without asking first are refused everywhere. (Without a type of
        // its own, HttpURLConnection sends application/x-www-form-urlencoded.)
        for (String type : new String[] {"text/plain", "text/plain; charset=utf-8", "multipart/form-data; boundary=x",
                "application/x-www-form-urlencoded", null}) {
            for (String path : new String[] {"/v1/invoice/xml", "/v1/invoice/pdf", "/v1/invoice/render",
                    "/v1/invoice/validate", "/v1/invoice/json", "/v1/pdf/verify"}) {
                Response refused = call("POST", path, JSON, false, type);
                assertThat(refused.status).as(path + " " + type).isEqualTo(415);
                assertThat(refused.errorCode()).isEqualTo("unsupported-media-type");
            }
        }
        Response xmlForJson = call("POST", "/v1/invoice/xml", CII, false, "application/xml");
        assertThat(xmlForJson.status).isEqualTo(415);
        assertThat(xmlForJson.errorMessage()).isEqualTo("The Content-Type application/xml is not taken here; send "
                + "the body as application/json.");
        assertThat(withoutType("/v1/invoice/validate", JSON))
                .startsWith("HTTP/1.1 415")
                .contains("The request has no Content-Type; send the body as application/json, application/xml");
        assertThat(call("POST", "/v1/pdf/verify", CII, false, "application/xml").status).isEqualTo(415);

        // Parameters and case do not matter, and the endpoints that read any invoice take each kind.
        assertThat(call("POST", "/v1/invoice/xml", JSON, false, "Application/JSON; charset=UTF-8").status)
                .isEqualTo(200);
        for (String type : new String[] {"application/json", "application/xml", "text/xml", "application/pdf",
                "application/octet-stream"}) {
            assertThat(call("POST", "/v1/invoice/validate", CII, false, type).status).as(type).isEqualTo(200);
        }
        assertThat(call("POST", "/v1/pdf/verify", SamplePdfs.pdfA(3), false, "application/octet-stream").status)
                .isEqualTo(200);
    }

    /** Sends a POST without a Content-Type, which HttpURLConnection cannot, and returns the whole answer. */
    private static String withoutType(String path, byte[] body) throws IOException {
        try (java.net.Socket socket = new java.net.Socket(InetAddress.getLoopbackAddress(),
                server.address().getPort())) {
            socket.setSoTimeout(20000);
            socket.getOutputStream().write(("POST " + path + " HTTP/1.1\r\nHost: localhost\r\nConnection: close\r\n"
                    + "Content-Length: " + body.length + "\r\n\r\n").getBytes(StandardCharsets.US_ASCII));
            socket.getOutputStream().write(body);
            socket.getOutputStream().flush();
            ByteArrayOutputStream answer = new ByteArrayOutputStream();
            InputStream in = socket.getInputStream();
            byte[] chunk = new byte[8192];
            for (int n = in.read(chunk); n >= 0; n = in.read(chunk)) {
                answer.write(chunk, 0, n);
            }
            return new String(answer.toByteArray(), StandardCharsets.UTF_8);
        }
    }

    @Test
    void base64IsDecodedWithLineBreaksAndWithoutPadding() {
        java.util.Random random = new java.util.Random(7);
        for (int length : new int[] {0, 1, 2, 3, 4, 3071, 3072, 3073, 10000}) {
            byte[] data = new byte[length];
            random.nextBytes(data);
            String plain = Base64.getEncoder().encodeToString(data);
            assertThat(Server.decodeBase64(plain)).isEqualTo(data);
            assertThat(Server.decodeBase64(Base64.getMimeEncoder().encodeToString(data))).isEqualTo(data);
            assertThat(Server.decodeBase64(" \t" + plain.replace("=", "") + "\r\n")).isEqualTo(data);
        }
        for (String broken : new String[] {"!!!!", "AA==AA", "A", "AAAAA", "AAA==", "AB=", "AA===", "AAé=",
                "AAAA\u00e9AAA"}) {
            org.assertj.core.api.Assertions.assertThatThrownBy(() -> Server.decodeBase64(broken)).as(broken)
                    .isInstanceOf(IllegalArgumentException.class);
        }
    }

    @Test
    void aBodyThatIsTooLargeIsRefused() throws IOException {
        // Chunked, so that the server finds out while reading; a declared length is checked in ServerLimitsTest.
        Response tooLarge = call("POST", "/v1/invoice/validate", new byte[1024 * 1024 + 1], true);

        assertThat(tooLarge.status).isEqualTo(413);
        assertThat(tooLarge.errorCode()).isEqualTo("too-large");
    }
}
