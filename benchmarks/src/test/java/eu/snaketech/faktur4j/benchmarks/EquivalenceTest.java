package eu.snaketech.faktur4j.benchmarks;

import static org.assertj.core.api.Assertions.assertThat;

import eu.snaketech.faktur4j.cii.CiiReader;
import eu.snaketech.faktur4j.core.model.Invoice;
import eu.snaketech.faktur4j.core.rules.BusinessRules;
import eu.snaketech.faktur4j.pdf.HybridPdfReader;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import org.apache.pdfbox.Loader;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.junit.jupiter.api.Test;

/**
 * Proves that the benchmarks compare like with like: for every measured task, both libraries
 * are given the same invoice and produce a result that says the same.
 */
class EquivalenceTest {

    private static final int LINES = 10;

    @Test
    void bothWriteTheSameInvoiceAsCii() throws Exception {
        byte[] byFaktur4j = Faktur4jOperations.writeCii(Faktur4jInvoices.draft(LINES));
        byte[] byMustang = MustangOperations.writeCii(MustangInvoices.invoice(LINES));

        Invoice first = CiiReader.create().read(byFaktur4j);
        Invoice second = CiiReader.create().read(byMustang);

        assertThat(second.number()).isEqualTo(first.number()).isEqualTo(Scenario.NUMBER);
        assertThat(second.issueDate()).isEqualTo(first.issueDate());
        assertThat(second.paymentDueDate()).isEqualTo(first.paymentDueDate());
        assertThat(second.seller().name()).isEqualTo(first.seller().name());
        assertThat(second.buyer().name()).isEqualTo(first.buyer().name());
        assertThat(second.processControl().specificationIdentifier())
                .isEqualTo(first.processControl().specificationIdentifier());
        assertThat(second.lines()).hasSameSizeAs(first.lines()).hasSize(LINES);
        assertThat(second.vatBreakdowns()).hasSameSizeAs(first.vatBreakdowns()).hasSize(2);
        assertThat(second.totals().totalWithoutVat()).isEqualTo(first.totals().totalWithoutVat());
        assertThat(second.totals().totalVat()).isEqualTo(first.totals().totalVat());
        assertThat(second.totals().amountDueForPayment()).isEqualTo(first.totals().amountDueForPayment());

        // Each library's output passes the other library's checks.
        assertThat(BusinessRules.matching(second).check(second).issues()).isEmpty();
        assertThat(MustangOperations.validateCii(byFaktur4j).valid).isTrue();
        assertThat(MustangOperations.validateCii(byMustang).valid).isTrue();
    }

    @Test
    void bothReadTheSameInvoiceFromCii() throws Exception {
        byte[] xml = Inputs.cii(LINES);

        Invoice byFaktur4j = Faktur4jOperations.readCii(xml);
        org.mustangproject.Invoice byMustang = MustangOperations.readCii(xml);

        assertSameInvoice(byFaktur4j, byMustang);
    }

    @Test
    void bothAcceptTheValidInvoiceAndRefuseTheBrokenOne() {
        byte[] valid = Inputs.cii(LINES);
        String text = new String(valid, StandardCharsets.UTF_8);
        String brokenText = text.replaceFirst("(<ram:GrandTotalAmount[^>]*>)[^<]+", "$11.00");
        assertThat(brokenText).isNotEqualTo(text);
        byte[] broken = brokenText.getBytes(StandardCharsets.UTF_8);

        assertThat(Faktur4jOperations.validateCii(valid).isValid()).isTrue();
        assertThat(MustangOperations.validateCii(valid).valid).isTrue();
        assertThat(Faktur4jOperations.validateCii(broken).isValid()).isFalse();
        assertThat(MustangOperations.validateCii(broken).valid).isFalse();
    }

    @Test
    void bothWriteAHybridPdfThatBothRead() throws Exception {
        byte[] pdfA = Inputs.pdfA(LINES);

        byte[] byFaktur4j = Faktur4jOperations.writeHybridPdf(pdfA, Faktur4jInvoices.draft(LINES));
        byte[] byMustang = MustangOperations.writeHybridPdf(pdfA, MustangInvoices.invoice(LINES));

        assertThat(HybridPdfReader.create().extract(byFaktur4j).fileName()).isEqualTo("factur-x.xml");
        assertThat(HybridPdfReader.create().extract(byMustang).fileName()).isEqualTo("factur-x.xml");
        assertSameInvoice(Faktur4jOperations.readHybridPdf(byMustang), MustangOperations.readHybridPdf(byFaktur4j));
    }

    @Test
    void bothReadTheSameInvoiceFromAHybridPdf() throws Exception {
        byte[] hybridPdf = Inputs.hybridPdf(LINES);

        assertSameInvoice(Faktur4jOperations.readHybridPdf(hybridPdf), MustangOperations.readHybridPdf(hybridPdf));
    }

    @Test
    void bothRenderTheInvoiceAsPdf() throws Exception {
        byte[] xml = Inputs.cii(LINES);

        assertThat(pages(Faktur4jOperations.renderPdf(xml))).isPositive();
        assertThat(pages(MustangOperations.renderPdf(xml))).isPositive();
    }

    @Test
    void everyTaskOfTheMemoryMeasurementRunsWithBothLibraries() throws Exception {
        for (Task task : Task.values()) {
            for (Task.Library library : Task.Library.values()) {
                assertThat(task.prepare(library, task.lineCounts[0]).run())
                        .as("%s with %s", task, library).isNotNull();
            }
        }
    }

    @Test
    void theInputsAreTheSameEveryTime() {
        assertThat(Inputs.cii(LINES)).isEqualTo(Inputs.cii(LINES));
        assertThat(Inputs.hybridPdf(LINES)).isEqualTo(Inputs.hybridPdf(LINES));
    }

    private static void assertSameInvoice(Invoice byFaktur4j, org.mustangproject.Invoice byMustang) {
        assertThat(byMustang.getNumber()).isEqualTo(byFaktur4j.number()).isEqualTo(Scenario.NUMBER);
        assertThat(byMustang.getSender().getName()).isEqualTo(byFaktur4j.seller().name());
        assertThat(byMustang.getRecipient().getName()).isEqualTo(byFaktur4j.buyer().name());
        assertThat(byMustang.getZFItems()).hasSize(byFaktur4j.lines().size()).hasSize(LINES);
        for (int i = 0; i < LINES; i++) {
            assertThat(byMustang.getZFItems()[i].getProduct().getName())
                    .isEqualTo(byFaktur4j.lines().get(i).item().name())
                    .isEqualTo(Scenario.lineName(i));
            assertThat(byMustang.getZFItems()[i].getPrice())
                    .isEqualByComparingTo(new BigDecimal(byFaktur4j.lines().get(i).price().netPrice().toString()))
                    .isEqualByComparingTo(Scenario.linePrice(i));
            assertThat(byMustang.getZFItems()[i].getQuantity()).isEqualByComparingTo(Scenario.lineQuantity(i));
        }
    }

    private static int pages(byte[] pdf) throws Exception {
        try (PDDocument document = Loader.loadPDF(pdf)) {
            return document.getNumberOfPages();
        }
    }
}
