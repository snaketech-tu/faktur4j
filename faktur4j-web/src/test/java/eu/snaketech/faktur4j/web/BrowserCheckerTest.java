package eu.snaketech.faktur4j.web;

import static org.assertj.core.api.Assertions.assertThat;

import eu.snaketech.faktur4j.cii.CiiWriter;
import eu.snaketech.faktur4j.core.model.Invoice;
import eu.snaketech.faktur4j.core.samples.SampleInvoices;
import eu.snaketech.faktur4j.pdf.HybridPdfInspector;
import eu.snaketech.faktur4j.pdf.HybridPdfWriter;
import eu.snaketech.faktur4j.pdf.check.HybridPdfFacts;
import eu.snaketech.faktur4j.pdf.render.InvoiceRenderer;
import java.nio.charset.StandardCharsets;
import java.util.Base64;
import java.util.Locale;
import org.junit.jupiter.api.Test;

/** The checks of the page, run on the JVM with facts that PDFBox collected. */
class BrowserCheckerTest {

    private static final Invoice INVOICE = SampleInvoices.standard();

    private static HybridPdfFacts hybrid() {
        byte[] drawn = InvoiceRenderer.create().locale(Locale.GERMANY).render(INVOICE);
        return HybridPdfInspector.create().inspect(HybridPdfWriter.create().embed(drawn,
                CiiWriter.create().toBytes(INVOICE)));
    }

    private static String base64(byte[] bytes) {
        return bytes == null ? "" : Base64.getEncoder().encodeToString(bytes);
    }

    /**
     * The page cannot see the relationship and the MIME type of the embedded file, so a valid
     * invoice is valid as far as it was checked, never plainly valid.
     */
    @Test
    void aValidInvoiceIsValidButNotCompletelyChecked() {
        HybridPdfFacts facts = hybrid();
        HybridPdfFacts.EmbeddedFile file = facts.files().get(0);

        String json = BrowserChecker.check(new String[] {file.name()}, new String[] {base64(file.content())},
                base64(facts.xmp()), facts.visibleText());

        assertThat(json).startsWith("{\"valid\":true,\"complete\":false,\"fileName\":\"xrechnung.xml\"");
        assertThat(json).contains("{\"rule\":\"HYB-13\",\"severity\":\"warning\",\"path\":\"xrechnung.xml\"");
        assertThat(json).contains("{\"id\":\"rules\",\"issues\":[]}", "{\"id\":\"visible\",\"issues\":[]}");
    }

    /** A file name cannot end the name and start the next file, whatever characters it holds. */
    @Test
    void fileNamesCanHoldAnyCharacter() {
        HybridPdfFacts facts = hybrid();
        HybridPdfFacts.EmbeddedFile file = facts.files().get(0);
        String content = base64(file.content());

        String json = BrowserChecker.check(new String[] {"logo.png\u0000" + content + "\u0000" + file.name()},
                new String[] {""}, base64(facts.xmp()), facts.visibleText());

        assertThat(json).startsWith("{\"valid\":false,\"complete\":true,\"fileName\":null");
        assertThat(json).contains("\"rule\":\"HYB-01\"", "logo.png\\u0000");
    }

    @Test
    void contentThatWasNotReadIsEmpty() {
        String json = BrowserChecker.check(new String[] {"factur-x.xml", "logo.png"}, new String[] {"", null}, "",
                "");

        assertThat(json).contains("\"rule\":\"HYB-02\"", "The embedded invoice file is empty.", "\"rule\":\"HYB-03\"");
        assertThat(json).startsWith("{\"valid\":false,\"complete\":false");
    }

    @Test
    void argumentsThatDoNotFitAreAFailure() {
        assertThat(BrowserChecker.check(new String[] {"a.xml"}, new String[0], "", ""))
                .isEqualTo("{\"failure\":\"The page passed 1 file names but 0 contents.\"}");
        assertThat(BrowserChecker.check(null, new String[0], "", ""))
                .isEqualTo("{\"failure\":\"The page passed no files, metadata or text.\"}");
        assertThat(BrowserChecker.check(new String[0], new String[0], "not base64!", ""))
                .startsWith("{\"failure\":");
        assertThat(BrowserChecker.check(new String[] {null}, new String[] {""},
                base64("<x/>".getBytes(StandardCharsets.UTF_8)), "")).contains("\"rule\":\"HYB-01\"");
        BrowserChecker.main(new String[0]);
    }
}
