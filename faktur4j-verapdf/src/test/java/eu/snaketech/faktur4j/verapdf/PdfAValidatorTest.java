package eu.snaketech.faktur4j.verapdf;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import eu.snaketech.faktur4j.core.io.InvoiceFormatException;
import eu.snaketech.faktur4j.pdf.samples.SamplePdfs;
import java.nio.charset.StandardCharsets;
import org.junit.jupiter.api.Test;

class PdfAValidatorTest {

    private final PdfAValidator validator = PdfAValidator.create();

    @Test
    void validPdfAIsCompliantWithTheFlavourItClaims() {
        PdfAReport report = validator.validate(SamplePdfs.pdfA(2));

        assertThat(report.isCompliant()).isTrue();
        assertThat(report.flavour()).isEqualTo("2b");
        assertThat(report.failures()).isEmpty();
        assertThat(report).hasToString("PDF/A-2b: compliant");
    }

    @Test
    void anOrdinaryPdfIsCheckedAgainstPdfA3bAndFails() {
        PdfAReport report = validator.validate(SamplePdfs.plain());

        assertThat(report.isCompliant()).isFalse();
        assertThat(report.flavour()).isEqualTo("3b");
        assertThat(report.failures()).isNotEmpty().allMatch(failure -> failure.startsWith("Clause "));
        assertThat(report.toString()).startsWith("PDF/A-3b: ").endsWith(" broken rules");
        assertThatThrownBy(() -> report.failures().add("x")).isInstanceOf(UnsupportedOperationException.class);
    }

    @Test
    void bytesThatAreNoPdfAreRefused() {
        assertThatThrownBy(() -> validator.validate("no pdf".getBytes(StandardCharsets.UTF_8)))
                .isInstanceOf(InvoiceFormatException.class)
                .hasMessageStartingWith("The PDF cannot be checked against PDF/A");
        assertThatThrownBy(() -> validator.validate(null)).isInstanceOf(IllegalArgumentException.class);
    }
}
