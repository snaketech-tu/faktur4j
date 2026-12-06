package eu.snaketech.faktur4j.core.rules;

import static org.assertj.core.api.Assertions.assertThat;

import eu.snaketech.faktur4j.core.model.Invoice;
import eu.snaketech.faktur4j.core.model.InvoiceLine;
import eu.snaketech.faktur4j.core.model.SubInvoiceLines;
import eu.snaketech.faktur4j.core.model.Syntax;
import eu.snaketech.faktur4j.core.samples.SampleInvoices;
import eu.snaketech.faktur4j.core.types.Amount;
import java.util.ArrayList;
import java.util.List;
import java.util.function.UnaryOperator;
import org.junit.jupiter.api.Test;

/** The sub invoice lines and third party payments of the XRechnung extension. */
class XRechnungExtensionTest {

    private static final Invoice EXTENSION = SampleInvoices.xrechnungExtension();

    private static Invoice line(int index, UnaryOperator<InvoiceLine.Builder> change) {
        List<InvoiceLine> lines = new ArrayList<>(EXTENSION.lines());
        lines.set(index, change.apply(lines.get(index).toBuilder()).build());
        return EXTENSION.toBuilder().lines(lines).build();
    }

    @Test
    void onlyTheTopLevelLinesCountAndTheThirdPartyPaymentRaisesTheAmountDue() {
        assertThat(SubInvoiceLines.used(EXTENSION)).isTrue();
        assertThat(SubInvoiceLines.topLevel(EXTENSION)).extracting(InvoiceLine::identifier)
                .containsExactly("1", "2", "3");
        assertThat(EXTENSION.totals().sumOfLineNetAmounts()).isEqualTo(Amount.of("528.21"));
        assertThat(EXTENSION.totals().amountDueForPayment())
                .isEqualTo(EXTENSION.totals().totalWithVat().plus(Amount.of("50.00")));

        assertThat(BusinessRules.xrechnung().check(EXTENSION, Syntax.UBL).issues()).isEmpty();
        assertThat(BusinessRules.xrechnung().check(EXTENSION).issues()).isEmpty();
    }

    @Test
    void theRulesOnLinesSeeOnlyTheTopLevelLinesInUbl() {
        // A sub invoice line without a quantity breaks BR-22 only if it counts as a line of its own.
        Invoice invoice = line(2, l -> l.quantity(null));

        assertThat(BusinessRules.xrechnung().check(invoice, Syntax.UBL).issues()).isEmpty();
        ValidationResult cii = BusinessRules.xrechnung().check(invoice, Syntax.CII);
        assertThat(cii.issuesOf("BR-22")).extracting(Issue::path).containsExactly("BG-25[3]/BT-129");
        assertThat(cii.issuesOf("BR-DEX-15")).hasSize(1);
        assertThat(cii.issuesOf("PROFILE-01")).isEmpty();
    }

    @Test
    void aTopLevelLineAfterSubInvoiceLinesIsReportedAtItsOwnPosition() {
        ValidationResult result = BusinessRules.xrechnung().check(line(5, l -> l.quantity(null)), Syntax.UBL);

        assertThat(result.issuesOf("BR-22")).extracting(Issue::path).containsExactly("BG-25[6]/BT-129");
    }

    @Test
    void codeListsAndItemAttributesApplyToSubInvoiceLinesToo() {
        Invoice invoice = line(3, l -> l.unitCode("Q9Z").item(EXTENSION.lines().get(3).item().toBuilder()
                .originCountry("XX").build()));

        ValidationResult result = BusinessRules.xrechnung().check(invoice, Syntax.UBL);

        assertThat(result.issuesOf("BR-CL-15")).extracting(Issue::path).allMatch(path -> path.startsWith("BG-25[4]"));
        assertThat(result.issuesOf("BR-CL-23")).as(result.toString()).isNotEmpty();
    }

    @Test
    void withoutTheExtensionParentLinesAreTermsOfExtended() {
        Invoice plain = EXTENSION.toBuilder().processControl(SampleInvoices.mixedRates().processControl())
                .thirdPartyPayments(new ArrayList<>()).build();

        assertThat(SubInvoiceLines.used(plain)).isFalse();
        assertThat(BusinessRules.xrechnung().check(plain, Syntax.UBL).issuesOf("PROFILE-01")).hasSize(1);
    }
}
