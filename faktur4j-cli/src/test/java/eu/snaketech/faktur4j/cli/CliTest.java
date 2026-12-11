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
import eu.snaketech.faktur4j.pdf.samples.SamplePdfs;
import eu.snaketech.faktur4j.ubl.UblWriter;
import eu.snaketech.faktur4j.verapdf.PdfAValidator;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.PrintStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Collections;
import java.util.Map;
import javax.imageio.ImageIO;
import org.apache.pdfbox.Loader;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.text.PDFTextStripper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class CliTest {

    private static final Invoice INVOICE = SampleInvoices.valid().get("standard");

    @TempDir
    Path directory;

    private final ByteArrayOutputStream out = new ByteArrayOutputStream();
    private final ByteArrayOutputStream err = new ByteArrayOutputStream();
    private byte[] stdin = new byte[0];
    private String json;
    private String cii;
    private String pdfA;

    @BeforeEach
    void writeInputs() throws IOException {
        json = file("invoice.json", InvoiceJsonWriter.create().toBytes(INVOICE));
        cii = file("invoice.xml", CiiWriter.create().toBytes(INVOICE));
        pdfA = file("visual.pdf", SamplePdfs.pdfA(2));
    }

    private String file(String name, byte[] content) throws IOException {
        Path path = directory.resolve(name);
        Files.write(path, content);
        return path.toString();
    }

    private String target(String name) {
        return directory.resolve(name).toString();
    }

    private byte[] written(String name) throws IOException {
        return Files.readAllBytes(directory.resolve(name));
    }

    private int run(String... args) throws IOException {
        out.reset();
        err.reset();
        return new Cli(new ByteArrayInputStream(stdin), new PrintStream(out, true, "UTF-8"),
                new PrintStream(err, true, "UTF-8")).run(args);
    }

    private String output() {
        return new String(out.toByteArray(), StandardCharsets.UTF_8);
    }

    private String errors() {
        return new String(err.toByteArray(), StandardCharsets.UTF_8);
    }

    // ---- create ----

    @Test
    void createWritesCiiByDefault() throws IOException {
        assertThat(run("create", json, "-o", target("out.xml"))).as(errors()).isEqualTo(Cli.OK);

        assertThat(written("out.xml")).isEqualTo(CiiWriter.create().toBytes(INVOICE));
        assertThat(output()).isEmpty();
    }

    @Test
    void createWritesUblToStandardOutput() throws IOException {
        assertThat(run("create", json, "--syntax=ubl")).isEqualTo(Cli.OK);

        assertThat(output()).contains("<Invoice xmlns=").contains("<cbc:ID>" + INVOICE.number() + "</cbc:ID>");
    }

    @Test
    void createReadsStandardInput() throws IOException {
        stdin = InvoiceJsonWriter.create().toBytes(INVOICE);

        assertThat(run("create", "-")).isEqualTo(Cli.OK);

        assertThat(CiiReader.create().read(out.toByteArray())).isEqualTo(INVOICE);
    }

    @Test
    void createRefusesAnInvoiceThatBreaksRulesUnlessToldNotToValidate() throws IOException {
        String broken = file("broken.json",
                InvoiceJsonWriter.create().toBytes(INVOICE.toBuilder().number(null).build()));

        assertThat(run("create", broken, "-o", target("out.xml"))).isEqualTo(Cli.INVALID);
        assertThat(errors()).contains("The invoice breaks 1 business rule(s).").contains("error   BR-02");
        assertThat(directory.resolve("out.xml")).doesNotExist();

        assertThat(run("create", broken, "--no-validate", "-o", target("out.xml"))).isEqualTo(Cli.OK);
        assertThat(directory.resolve("out.xml")).exists();
    }

    @Test
    void createCalculatesWhenAsked() throws IOException {
        Invoice withoutTotals = INVOICE.toBuilder().totals(null).vatBreakdowns(java.util.Collections.emptyList()).build();
        String incomplete = file("incomplete.json", InvoiceJsonWriter.create().toBytes(withoutTotals));

        assertThat(run("create", incomplete)).isEqualTo(Cli.INVALID);
        assertThat(run("create", incomplete, "--calculate")).as(errors()).isEqualTo(Cli.OK);

        assertThat(CiiReader.create().read(out.toByteArray())).isEqualTo(INVOICE);
    }

    @Test
    void amountsTooLargeToCalculateAreAnErrorOfTheInput() throws IOException {
        String huge = "99999999999999999999999999999999999999";
        Invoice overflowing = INVOICE.toBuilder().totals(null)
                .vatBreakdowns(java.util.Collections.emptyList())
                .lines(java.util.Collections.singletonList(SampleInvoices.line("1", huge, huge, "H87",
                        eu.snaketech.faktur4j.core.model.VatCategory.STANDARD_RATE, "19")))
                .build();
        String json = file("huge.json", InvoiceJsonWriter.create().toBytes(overflowing));

        assertThat(run("create", json, "--calculate")).isEqualTo(Cli.FAILED);
        assertThat(errors()).contains("The invoice cannot be calculated").doesNotContain("unexpected");
    }

    @Test
    void createChecksTheRulesThatAreAskedFor() throws IOException {
        Invoice withoutBuyerReference = INVOICE.toBuilder().buyerReference(null).build();
        String file = file("no-reference.json", InvoiceJsonWriter.create().toBytes(withoutBuyerReference));

        assertThat(run("create", file)).isEqualTo(Cli.INVALID);
        assertThat(errors()).contains("BR-DE-15");
        assertThat(run("create", file, "--rules", "en16931")).isEqualTo(Cli.OK);
        assertThat(run("create", file, "--rules", "strict")).isEqualTo(Cli.USAGE);
        assertThat(errors()).contains("Unknown rules 'strict'");
    }

    @Test
    void createWritesAHybridPdf() throws IOException {
        assertThat(run("create", json, "--pdf", pdfA, "--verify-pdf", "-o", target("hybrid.pdf")))
                .as(errors()).isEqualTo(Cli.OK);

        assertThat(HybridPdfReader.create().extract(written("hybrid.pdf")).xml())
                .isEqualTo(CiiWriter.create().toBytes(INVOICE));
    }

    @Test
    void createExplainsWrongCombinations() throws IOException {
        assertThat(run("create", json, "--pdf", pdfA, "--syntax", "ubl")).isEqualTo(Cli.USAGE);
        assertThat(errors()).contains("A hybrid PDF always carries CII");
        assertThat(run("create", json, "--verify-pdf")).isEqualTo(Cli.USAGE);
        assertThat(errors()).contains("--verify-pdf needs --pdf or --render.");
        assertThat(run("create", json, "--convert-pdf", "--render")).isEqualTo(Cli.USAGE);
        assertThat(errors()).contains("--convert-pdf needs --pdf.");
        assertThat(run("create", json, "--pdf", pdfA, "--render")).isEqualTo(Cli.USAGE);
        assertThat(errors()).contains("not both");
        assertThat(run("create", json, "--render", "--syntax", "ubl")).isEqualTo(Cli.USAGE);
        assertThat(errors()).contains("A hybrid PDF always carries CII");
        assertThat(run("create", json, "--language", "de")).isEqualTo(Cli.USAGE);
        assertThat(errors()).contains("--language and --logo need --render.");
        assertThat(run("create", json, "--pdf", pdfA, "--logo", pdfA)).isEqualTo(Cli.USAGE);
        assertThat(run("create", cii)).isEqualTo(Cli.USAGE);
        assertThat(errors()).contains("create takes an invoice in the faktur4j JSON format");
        assertThat(run("create", json, "--syntax", "edifact")).isEqualTo(Cli.USAGE);
        assertThat(errors()).contains("Unknown syntax 'edifact'");
        assertThat(run("create", json, "--pdf", pdfA, "--profile", "premium")).isEqualTo(Cli.USAGE);
        assertThat(errors()).contains("Unknown profile 'premium'");
    }

    @Test
    void createDrawsTheHybridPdfItself() throws IOException {
        assertThat(run("create", json, "--render", "--language", "en", "--logo", logo(), "--verify-pdf", "-o",
                target("hybrid.pdf"))).as(errors()).isEqualTo(Cli.OK);

        byte[] hybrid = written("hybrid.pdf");
        assertThat(HybridPdfReader.create().extract(hybrid).xml()).isEqualTo(CiiWriter.create().toBytes(INVOICE));
        assertThat(text(hybrid)).contains("Invoice " + INVOICE.number());
    }

    // ---- render ----

    @Test
    void renderDrawsEveryInputFormat() throws IOException {
        String ubl = file("ubl.xml", UblWriter.create().toBytes(INVOICE));
        run("embed", pdfA, cii, "-o", target("hybrid.pdf"));

        for (String input : new String[] {json, cii, ubl, target("hybrid.pdf")}) {
            assertThat(run("render", input, "--language", "DE", "-o", target("rendered.pdf")))
                    .as(errors()).isEqualTo(Cli.OK);
            byte[] rendered = written("rendered.pdf");
            assertThat(PdfAValidator.create().validate(rendered).isCompliant()).isTrue();
            assertThat(text(rendered)).contains("Rechnung " + INVOICE.number());
        }
    }

    @Test
    void renderCalculatesFirstWhenAsked() throws IOException {
        String incomplete = file("incomplete.json", InvoiceJsonWriter.create()
                .toBytes(INVOICE.toBuilder().totals(null).vatBreakdowns(java.util.Collections.emptyList()).build()));

        assertThat(run("render", incomplete, "--language", "en", "-o", target("plain.pdf"))).isEqualTo(Cli.OK);
        assertThat(text(written("plain.pdf"))).doesNotContain("Amount due");
        assertThat(run("render", incomplete, "--language", "en", "--calculate", "-o", target("calculated.pdf")))
                .isEqualTo(Cli.OK);
        assertThat(text(written("calculated.pdf"))).contains("Amount due");
        assertThat(run("render", json, "--language", "FR", "-o", target("french.pdf"))).isEqualTo(Cli.OK);
        assertThat(text(written("french.pdf"))).contains("Facture");
    }

    @Test
    void renderExplainsWhatItCannotUse() throws IOException {
        assertThat(run("render", json, "--language", "it")).isEqualTo(Cli.USAGE);
        assertThat(errors()).contains("Unknown language 'it': use de, en or fr.");
        assertThat(run("render", json, "--logo", json)).isEqualTo(Cli.FAILED);
        assertThat(errors()).contains("The logo");
        assertThat(run("render", json, "--logo", target("missing.png"))).isEqualTo(Cli.FAILED);
        assertThat(errors()).contains("does not exist");
    }

    private String logo() throws IOException {
        ByteArrayOutputStream png = new ByteArrayOutputStream();
        ImageIO.write(new BufferedImage(8, 4, BufferedImage.TYPE_INT_RGB), "png", png);
        return file("logo.png", png.toByteArray());
    }

    private static String text(byte[] pdf) throws IOException {
        try (PDDocument document = Loader.loadPDF(pdf)) {
            return new PDFTextStripper().getText(document);
        }
    }

    // ---- embed and extract ----

    @Test
    void embedAndExtractRoundTrip() throws IOException {
        assertThat(run("embed", pdfA, cii, "--profile", "en16931", "-o", target("hybrid.pdf")))
                .as(errors()).isEqualTo(Cli.OK);
        assertThat(HybridPdfReader.create().extract(written("hybrid.pdf")).fileName()).isEqualTo("factur-x.xml");

        assertThat(run("extract", target("hybrid.pdf"), "--output", target("extracted.xml"))).isEqualTo(Cli.OK);
        assertThat(written("extracted.xml")).isEqualTo(written("invoice.xml"));
    }

    @Test
    void embedRefusesAnOrdinaryPdfWithAdvice() throws IOException {
        String plain = file("plain.pdf", SamplePdfs.plain());

        assertThat(run("embed", plain, cii, "-o", target("hybrid.pdf"))).isEqualTo(Cli.FAILED);

        assertThat(errors()).contains("The PDF is not PDF/A").contains("Convert it to PDF/A first")
                .contains("With --convert-pdf the tool converts the PDF with Ghostscript first.");
        assertThat(directory.resolve("hybrid.pdf")).doesNotExist();
    }

    @Test
    void extractReportsAPdfWithoutInvoice() throws IOException {
        assertThat(run("extract", pdfA)).isEqualTo(Cli.FAILED);
        assertThat(errors()).contains("The PDF has no embedded invoice");
    }

    // ---- validate ----

    @Test
    void validateAcceptsEveryInputFormat() throws IOException {
        assertThat(run("validate", json)).isEqualTo(Cli.OK);
        assertThat(output()).isEqualTo("The invoice is valid." + System.lineSeparator());
        assertThat(run("validate", cii)).isEqualTo(Cli.OK);
        assertThat(run("validate", file("ubl.xml", UblWriter.create().toBytes(INVOICE)))).isEqualTo(Cli.OK);
        for (String language : new String[] {"de", "en"}) {
            run("create", json, "--render", "--language", language, "-o", target("hybrid.pdf"));
            assertThat(run("validate", target("hybrid.pdf"))).as(output()).isEqualTo(Cli.OK);
        }
    }

    @Test
    void validateComparesTheVisiblePdfWithTheXml() throws IOException {
        // The PDF/A file shows nothing of the invoice that is embedded in it.
        run("embed", pdfA, cii, "-o", target("hybrid.pdf"));

        assertThat(run("validate", target("hybrid.pdf"))).isEqualTo(Cli.INVALID);
        assertThat(output()).contains("error   VIS-01 (BT-1): The invoice number " + INVOICE.number()
                + " is not shown in the visible document.")
                .contains("error   VIS-08 (BG-22/BT-112): ");
        assertThat(run("validate", target("hybrid.pdf"), "--calculate")).as(output()).isEqualTo(Cli.OK);
    }

    @Test
    void validateChecksHowTheInvoiceIsEmbedded() throws IOException {
        assertThat(run("validate", pdfA)).isEqualTo(Cli.INVALID);
        assertThat(output()).contains("error   HYB-01 (PDF): The PDF has no embedded invoice");
        assertThat(run("validate", pdfA, "--rules", "nonsense")).isEqualTo(Cli.USAGE);
    }

    @Test
    void validateListsWhatIsBroken() throws IOException {
        String broken = file("broken.json",
                InvoiceJsonWriter.create().toBytes(INVOICE.toBuilder().number(null).build()));

        assertThat(run("validate", broken)).isEqualTo(Cli.INVALID);
        assertThat(output()).contains("error   BR-02 (BT-1): ")
                .contains("The invoice is not valid: 1 error(s), 0 warning(s).");

        assertThat(run("validate", broken, "--json", "-o", target("result.json"))).isEqualTo(Cli.INVALID);
        Map<?, ?> result = (Map<?, ?>) Json.parse(new String(written("result.json"), StandardCharsets.UTF_8));
        assertThat(result.get("valid")).isEqualTo(false);
    }

    @Test
    void validateCalculatesFirstWhenAsked() throws IOException {
        String incomplete = file("incomplete.json", InvoiceJsonWriter.create()
                .toBytes(INVOICE.toBuilder().totals(null).vatBreakdowns(java.util.Collections.emptyList()).build()));

        assertThat(run("validate", incomplete)).isEqualTo(Cli.INVALID);
        assertThat(run("validate", incomplete, "--calculate")).isEqualTo(Cli.OK);
    }

    // ---- convert ----

    @Test
    void convertGoesBetweenTheFormats() throws IOException {
        assertThat(run("convert", cii, "--to", "json", "-o", target("out.json"))).isEqualTo(Cli.OK);
        assertThat(InvoiceJsonReader.create().read(written("out.json"))).isEqualTo(INVOICE);

        assertThat(run("convert", json, "--to", "UBL")).isEqualTo(Cli.OK);
        assertThat(output()).contains("<Invoice xmlns=");

        assertThat(run("convert", json, "--to", "cii")).isEqualTo(Cli.OK);
        assertThat(out.toByteArray()).isEqualTo(written("invoice.xml"));

        String ubl = file("ubl.xml", UblWriter.create().toBytes(INVOICE));
        assertThat(run("convert", ubl, "--to", "cii")).isEqualTo(Cli.OK);
        assertThat(out.toByteArray()).isEqualTo(written("invoice.xml"));
        assertThat(run("convert", ubl, "--to", "json", "-o", target("from-ubl.json"))).isEqualTo(Cli.OK);
        assertThat(InvoiceJsonReader.create().read(written("from-ubl.json"))).isEqualTo(INVOICE);
    }

    @Test
    void convertNeedsAKnownTargetAndReadableInput() throws IOException {
        assertThat(run("convert", json)).isEqualTo(Cli.USAGE);
        assertThat(run("convert", json, "--to", "pdf")).isEqualTo(Cli.USAGE);
        assertThat(errors()).contains("Unknown target 'pdf'");

        String ubl = file("ubl.xml", "<Invoice xmlns=\"urn:x\"/>".getBytes(StandardCharsets.UTF_8));
        assertThat(run("convert", ubl, "--to", "json")).isEqualTo(Cli.FAILED);
        assertThat(errors()).contains("the root element is Invoice, not a Cross Industry Invoice and not a UBL");
        String other = file("other.xml", "<Order/>".getBytes(StandardCharsets.UTF_8));
        assertThat(run("convert", other, "--to", "json")).isEqualTo(Cli.FAILED);
        assertThat(errors()).contains("the root element is Order");
        String text = file("text.txt", "hello".getBytes(StandardCharsets.UTF_8));
        assertThat(run("convert", text, "--to", "json")).isEqualTo(Cli.FAILED);
        assertThat(errors()).contains("neither JSON nor XML nor a PDF");
    }

    // ---- the rest ----

    @Test
    void verifyPdfTellsValidFromInvalid() throws IOException {
        assertThat(run("verify-pdf", pdfA)).isEqualTo(Cli.OK);
        assertThat(output()).contains("The PDF is valid PDF/A-2b.");

        assertThat(run("verify-pdf", file("plain.pdf", SamplePdfs.plain()))).isEqualTo(Cli.INVALID);
        assertThat(errors()).contains("The PDF is not valid PDF/A-3b").contains("  Clause ");
    }

    @Test
    void schemaVersionAndHelpPrint() throws IOException {
        assertThat(run("schema")).isEqualTo(Cli.OK);
        assertThat(((Map<?, ?>) Json.parse(output())).get("$id")).isEqualTo("urn:faktur4j:schema:invoice:1.2");

        assertThat(run("version")).isEqualTo(Cli.OK);
        assertThat(output()).startsWith("faktur4j ");

        assertThat(run("help")).isEqualTo(Cli.OK);
        assertThat(output()).contains("Usage: faktur4j <command> [options]").contains("Exit codes:");
        assertThat(run("--help")).isEqualTo(Cli.OK);
    }

    @Test
    void wrongUsageIsExplained() throws IOException {
        assertThat(run()).isEqualTo(Cli.USAGE);
        assertThat(errors()).contains("Usage: faktur4j");
        assertThat(run("frobnicate")).isEqualTo(Cli.USAGE);
        assertThat(errors()).contains("Unknown command 'frobnicate'.").contains("faktur4j help");
        assertThat(run("create")).isEqualTo(Cli.USAGE);
        assertThat(errors()).contains("needs 1 file(s), but got 0");
        assertThat(run("schema", "extra")).isEqualTo(Cli.USAGE);
        assertThat(errors()).contains("takes no file");
        assertThat(run("create", json, "--colour")).isEqualTo(Cli.USAGE);
        assertThat(errors()).contains("Unknown option --colour.");
        assertThat(run("create", json, "--output")).isEqualTo(Cli.USAGE);
        assertThat(errors()).contains("The option --output needs a value.");
        assertThat(run("create", json, "--calculate=yes")).isEqualTo(Cli.USAGE);
        assertThat(errors()).contains("The option --calculate takes no value.");
        assertThat(run("create", json, "-o", "a", "-o", "b")).isEqualTo(Cli.USAGE);
        assertThat(errors()).contains("The option --output is given twice.");
        assertThat(run("serve", "--port", "http")).isEqualTo(Cli.USAGE);
        assertThat(errors()).contains("The option --port needs a number from 0 to 65535.");
        assertThat(run("serve", "--threads", "0")).isEqualTo(Cli.USAGE);
    }

    @Test
    void aWeakTokenStopsTheServerFromStarting() throws IOException {
        assertThat(run("serve", "--token-file", file("token.txt", "short".getBytes(StandardCharsets.UTF_8))))
                .isEqualTo(Cli.USAGE);
        assertThat(errors()).contains("The token needs at least 16 characters and no spaces (in ");
        // Spaces on any line, and more than one line, are found.
        assertThat(run("serve", "--token-file", file("lines.txt",
                "0123456789abcdef\nsecond line\nthird".getBytes(StandardCharsets.UTF_8)))).isEqualTo(Cli.USAGE);
        assertThat(run("serve", "--token-file", file("lines2.txt",
                "0123456789abcdef\r\n0123\r\n4567".getBytes(StandardCharsets.UTF_8)))).isEqualTo(Cli.USAGE);
        assertThat(Cli.hasSpace("0123456789abcdef")).isFalse();
        assertThat(Cli.hasSpace("0123456789\u00a0abcdef")).isTrue();
        assertThat(Cli.hasSpace("0123456789\u0000abcdef")).isTrue();

        assertThat(run("serve", "--token-file", target("missing-token.txt"))).isEqualTo(Cli.FAILED);
        assertThat(run("serve", "--queue", "-1")).isEqualTo(Cli.USAGE);
        assertThat(run("serve", "--request-timeout", "0")).isEqualTo(Cli.USAGE);

        err.reset();
        int code = new Cli(new ByteArrayInputStream(stdin), new PrintStream(out, true, "UTF-8"),
                new PrintStream(err, true, "UTF-8"),
                Collections.singletonMap(Cli.TOKEN_VARIABLE, "a long token with spaces")).run("serve");
        assertThat(code).isEqualTo(Cli.USAGE);
        assertThat(errors()).contains("(in FAKTUR4J_TOKEN)");
    }

    @Test
    void theServerConvertsPdfsOnlyWhenAllowed() throws IOException {
        Cli cli = new Cli(new ByteArrayInputStream(stdin), new PrintStream(out, true, "UTF-8"),
                new PrintStream(err, true, "UTF-8"), Collections.<String, String>emptyMap());
        assertThat(cli.limits(Collections.<String>emptyList()).convert).isFalse();
        assertThat(cli.limits(Collections.singletonList("--allow-convert")).convert).isTrue();

        for (String value : new String[] {"true", " TRUE "}) {
            assertThat(withEnvironment(Cli.ALLOW_CONVERT_VARIABLE, value).limits(Collections.<String>emptyList())
                    .convert).isTrue();
        }
        for (String value : new String[] {"false", ""}) {
            assertThat(withEnvironment(Cli.ALLOW_CONVERT_VARIABLE, value).limits(Collections.<String>emptyList())
                    .convert).isFalse();
        }
        err.reset();
        assertThat(withEnvironment(Cli.ALLOW_CONVERT_VARIABLE, "yes").run("serve")).isEqualTo(Cli.USAGE);
        assertThat(errors()).contains("FAKTUR4J_ALLOW_CONVERT has to be true or false.");
    }

    private Cli withEnvironment(String name, String value) throws IOException {
        return new Cli(new ByteArrayInputStream(stdin), new PrintStream(out, true, "UTF-8"),
                new PrintStream(err, true, "UTF-8"), Collections.singletonMap(name, value));
    }

    @Test
    void missingAndUnwritableFilesAreReported() throws IOException {
        assertThat(run("validate", target("missing.json"))).isEqualTo(Cli.FAILED);
        assertThat(errors()).contains("missing.json does not exist.");
        assertThat(run("validate", directory.toString())).isEqualTo(Cli.FAILED);
        assertThat(errors()).contains("cannot be read");
        assertThat(run("create", json, "-o", target("no-such-directory/out.xml"))).isEqualTo(Cli.FAILED);
        assertThat(errors()).contains("cannot be written");
        assertThat(run("validate", file("broken.json", "{".getBytes(StandardCharsets.UTF_8)))).isEqualTo(Cli.FAILED);
    }
}
