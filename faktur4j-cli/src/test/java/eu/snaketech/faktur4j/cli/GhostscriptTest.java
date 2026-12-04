package eu.snaketech.faktur4j.cli;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

import eu.snaketech.faktur4j.cii.CiiWriter;
import eu.snaketech.faktur4j.core.io.InvoiceFormatException;
import eu.snaketech.faktur4j.core.samples.SampleInvoices;
import eu.snaketech.faktur4j.pdf.HybridPdfReader;
import eu.snaketech.faktur4j.pdf.NotPdfAException;
import eu.snaketech.faktur4j.pdf.samples.SamplePdfs;
import eu.snaketech.faktur4j.verapdf.PdfAValidator;
import java.nio.charset.StandardCharsets;
import org.junit.jupiter.api.Test;

class GhostscriptTest {

    private static final byte[] XML = CiiWriter.create().toBytes(SampleInvoices.valid().get("standard"));

    private static boolean installed() {
        try {
            return new ProcessBuilder("gs", "--version").redirectErrorStream(true).start().waitFor() == 0;
        } catch (Exception e) {
            return false;
        }
    }

    @Test
    void anOrdinaryPdfIsConvertedAndBecomesAValidHybridInvoice() {
        assumeTrue(installed(), "Ghostscript is not installed");

        byte[] hybrid = Documents.hybrid(SamplePdfs.plain(), XML, null, true, false);

        assertThat(PdfAValidator.create().validate(hybrid).failures()).isEmpty();
        assertThat(HybridPdfReader.create().extract(hybrid).xml()).isEqualTo(XML);
    }

    @Test
    void withoutConversionAnOrdinaryPdfIsRefused() {
        assertThatThrownBy(() -> Documents.hybrid(SamplePdfs.plain(), XML, null, false, false))
                .isInstanceOf(NotPdfAException.class);
    }

    @Test
    void aFileGhostscriptCannotReadIsReported() {
        assumeTrue(installed(), "Ghostscript is not installed");

        assertThatThrownBy(() -> new Ghostscript("gs").toPdfA("no pdf".getBytes(StandardCharsets.UTF_8)))
                .isInstanceOf(InvoiceFormatException.class)
                .hasMessageStartingWith("Ghostscript could not convert the PDF to PDF/A");
    }

    @Test
    void aMissingGhostscriptIsExplained() {
        assertThatThrownBy(() -> new Ghostscript("no-such-ghostscript").toPdfA(SamplePdfs.plain()))
                .isInstanceOf(InvoiceFormatException.class)
                .hasMessageContaining("'no-such-ghostscript' cannot be started")
                .hasMessageContaining("FAKTUR4J_GS");
    }
}
