package eu.snaketech.faktur4j.verapdf;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import eu.snaketech.faktur4j.core.io.InvoiceFormatException;
import eu.snaketech.faktur4j.pdf.samples.SamplePdfs;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.Test;
import org.verapdf.pdfa.flavours.PDFAFlavour;

class PdfAValidatorTest {

    private final PdfAValidator validator = PdfAValidator.create();

    @Test
    void validPdfAIsCompliantWithTheFlavourItClaims() {
        PdfAReport report = validator.validate(SamplePdfs.pdfA(2));

        assertThat(report.isCompliant()).isTrue();
        assertThat(report.flavour()).isEqualTo("2b");
        assertThat(report.failures()).isEmpty();
        assertThat(report.stoppedEarly()).isFalse();
        assertThat(report).hasToString("PDF/A-2b: compliant");
    }

    @Test
    void anOrdinaryPdfIsCheckedAgainstPdfA3bAndFails() {
        PdfAReport report = validator.validate(SamplePdfs.plain());

        assertThat(report.isCompliant()).isFalse();
        assertThat(report.flavour()).isEqualTo("3b");
        assertThat(report.failures()).isNotEmpty().allMatch(failure -> failure.startsWith("Clause "));
        assertThat(report.stoppedEarly()).isFalse();
        assertThat(report.toString()).startsWith("PDF/A-3b: ").endsWith(" broken rules");
        assertThatThrownBy(() -> report.failures().add("x")).isInstanceOf(UnsupportedOperationException.class);
    }

    @Test
    void eachBrokenRuleIsReportedOnce() {
        List<String> failures = validator.validate(SamplePdfs.plain()).failures();
        List<String> rules = new ArrayList<>();
        for (String failure : failures) {
            rules.add(failure.substring(0, failure.indexOf(':')));
        }
        assertThat(rules).doesNotHaveDuplicates();
    }

    @Test
    void theCheckStopsAfterTheLargestNumberOfFailures() {
        PdfAReport report = validator.maxFailures(1).validate(SamplePdfs.plain());

        assertThat(report.isCompliant()).isFalse();
        assertThat(report.failures()).hasSize(1);
        assertThat(report.stoppedEarly()).isTrue();
        assertThat(report).hasToString("PDF/A-3b: 1 broken rules (the check stopped early)");

        assertThat(validator.maxFailures(1).validate(SamplePdfs.pdfA(3)).isCompliant()).isTrue();
        assertThatThrownBy(() -> validator.maxFailures(0)).isInstanceOf(IllegalArgumentException.class)
                .hasMessage("The number of failures must be at least 1, not 0.");
    }

    @Test
    void aPartCanBeDemanded() {
        PdfAValidator pdfA3 = validator.requirePart(3);

        assertThat(pdfA3.validate(SamplePdfs.pdfA(3)).isCompliant()).isTrue();
        assertThat(pdfA3.validate(SamplePdfs.pdfAWithElementMetadata()).isCompliant()).isTrue();

        PdfAReport pdfA2 = pdfA3.validate(SamplePdfs.pdfA(2));
        assertThat(pdfA2.isCompliant()).isFalse();
        assertThat(pdfA2.flavour()).isEqualTo("3b");
        assertThat(pdfA2.failures().get(0)).isEqualTo("The file claims PDF/A-2b, but PDF/A-3 is required.");

        PdfAReport pdfA1 = pdfA3.validate(SamplePdfs.pdfA(1));
        assertThat(pdfA1.isCompliant()).isFalse();
        assertThat(pdfA1.failures().get(0)).isEqualTo("The file claims PDF/A-1b, but PDF/A-3 is required.");

        PdfAReport plain = pdfA3.validate(SamplePdfs.plain());
        assertThat(plain.failures().get(0)).isEqualTo("The file does not claim PDF/A, but PDF/A-3 is required.");
        assertThat(plain.failures()).hasSizeGreaterThan(1);

        PdfAReport claimed = validator.requirePart(1).validate(SamplePdfs.pdfA(1));
        assertThat(claimed.isCompliant()).isTrue();
        assertThat(claimed.flavour()).isEqualTo("1b");
        assertThat(validator.requirePart(2).validate(SamplePdfs.pdfA(3)).flavour()).isEqualTo("2b");
        assertThat(validator.requirePart(4).validate(SamplePdfs.pdfA(3)).flavour()).isEqualTo("4");
        assertThat(validator.requirePart(3).maxFailures(5).validate(SamplePdfs.pdfA(2)).isCompliant()).isFalse();
    }

    @Test
    void onlyTheFourPartsCanBeDemanded() {
        for (int part : new int[] {0, 5, -1}) {
            assertThatThrownBy(() -> validator.requirePart(part)).isInstanceOf(IllegalArgumentException.class)
                    .hasMessage("PDF/A has the parts 1 to 4, not " + part + ".");
        }
        assertThat(PdfAValidator.partOf(PDFAFlavour.PDFA_4_F)).isEqualTo(4);
        assertThat(PdfAValidator.partOf(PDFAFlavour.PDFA_2_U)).isEqualTo(2);
    }

    @Test
    void bytesThatAreNoPdfAreRefused() {
        assertThatThrownBy(() -> validator.validate("no pdf".getBytes(StandardCharsets.UTF_8)))
                .isInstanceOf(InvoiceFormatException.class)
                .hasMessageStartingWith("The PDF cannot be checked against PDF/A");
        assertThatThrownBy(() -> validator.validate(null)).isInstanceOf(IllegalArgumentException.class);
    }

    /** One validator, used by several threads at once, gives each the report it gives a single thread. */
    @Test
    void threadsCanShareAValidator() throws Exception {
        List<byte[]> pdfs = Arrays.asList(SamplePdfs.pdfA(1), SamplePdfs.pdfA(2), SamplePdfs.pdfA(3),
                SamplePdfs.plain(), SamplePdfs.withMetadataButNotPdfA(), SamplePdfs.pdfAWithElementMetadata());
        PdfAValidator shared = validator.requirePart(3);
        List<String> expected = new ArrayList<>();
        for (byte[] pdf : pdfs) {
            expected.add(describe(shared.validate(pdf)));
        }

        int threads = 8;
        int rounds = 3;
        ExecutorService pool = Executors.newFixedThreadPool(threads);
        try {
            CountDownLatch start = new CountDownLatch(1);
            List<Future<List<String>>> results = new ArrayList<>();
            for (int t = 0; t < threads; t++) {
                int offset = t;
                Callable<List<String>> task = () -> {
                    start.await();
                    List<String> found = new ArrayList<>();
                    for (int i = 0; i < pdfs.size() * rounds; i++) {
                        int index = (i + offset) % pdfs.size();
                        found.add(index + " " + describe(shared.validate(pdfs.get(index))));
                    }
                    return found;
                };
                results.add(pool.submit(task));
            }
            start.countDown();
            for (int t = 0; t < threads; t++) {
                List<String> found = results.get(t).get(5, TimeUnit.MINUTES);
                for (int i = 0; i < found.size(); i++) {
                    int index = (i + t) % pdfs.size();
                    assertThat(found.get(i)).as("thread " + t + ", check " + i)
                            .isEqualTo(index + " " + expected.get(index));
                }
            }
        } finally {
            pool.shutdownNow();
        }
    }

    private static String describe(PdfAReport report) {
        return report + " " + report.failures();
    }
}
