package eu.snaketech.faktur4j.core.calc;

import static eu.snaketech.faktur4j.core.TestInvoices.documentLevel;
import static eu.snaketech.faktur4j.core.TestInvoices.header;
import static eu.snaketech.faktur4j.core.TestInvoices.line;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import eu.snaketech.faktur4j.core.TestInvoices;
import eu.snaketech.faktur4j.core.model.DocumentAllowanceCharge;
import eu.snaketech.faktur4j.core.model.DocumentTotals;
import eu.snaketech.faktur4j.core.model.Invoice;
import eu.snaketech.faktur4j.core.model.InvoiceLine;
import eu.snaketech.faktur4j.core.model.LineAllowanceCharge;
import eu.snaketech.faktur4j.core.model.LineVatInformation;
import eu.snaketech.faktur4j.core.model.PriceDetails;
import eu.snaketech.faktur4j.core.model.ProcessControl;
import eu.snaketech.faktur4j.core.model.Specification;
import eu.snaketech.faktur4j.core.model.VatBreakdown;
import eu.snaketech.faktur4j.core.model.VatCategory;
import eu.snaketech.faktur4j.core.types.Amount;
import eu.snaketech.faktur4j.core.types.Percentage;
import eu.snaketech.faktur4j.core.types.Quantity;
import eu.snaketech.faktur4j.core.types.UnitPrice;
import java.util.List;
import org.junit.jupiter.api.Test;

class En16931CalculatorTest {

    private static final InvoiceCalculator CALCULATOR = InvoiceCalculator.en16931();

    @Test
    void calculatesLinesBreakdownAndTotals() {
        Invoice invoice = CALCULATOR.calculate(header()
                .addLine(line("1", "3", "19.99", VatCategory.STANDARD_RATE, "19"))
                .addLine(line("2", "1.5", "10.333", VatCategory.STANDARD_RATE, "7"))
                .addLine(line("3", "2", "4.10", VatCategory.STANDARD_RATE, "19"))
                .addAllowance(documentLevel("5", VatCategory.STANDARD_RATE, "19"))
                .addCharge(documentLevel("2.50", VatCategory.STANDARD_RATE, "7"))
                .build());

        assertThat(invoice.lines()).extracting(InvoiceLine::netAmount)
                .containsExactly(Amount.of("59.97"), Amount.of("15.50"), Amount.of("8.20"));
        List<VatBreakdown> breakdowns = invoice.vatBreakdowns();
        assertThat(breakdowns).hasSize(2);
        // 59.97 + 8.20 - 5.00 = 63.17; 63.17 * 19 % = 12.0023
        assertThat(breakdowns.get(0)).isEqualTo(VatBreakdown.builder()
                .category(VatCategory.STANDARD_RATE).rate(Percentage.of("19"))
                .taxableAmount(Amount.of("63.17")).taxAmount(Amount.of("12.00")).build());
        // 15.50 + 2.50 = 18.00; 18.00 * 7 % = 1.26
        assertThat(breakdowns.get(1)).isEqualTo(VatBreakdown.builder()
                .category(VatCategory.STANDARD_RATE).rate(Percentage.of("7"))
                .taxableAmount(Amount.of("18.00")).taxAmount(Amount.of("1.26")).build());
        assertThat(invoice.totals()).isEqualTo(DocumentTotals.builder()
                .sumOfLineNetAmounts(Amount.of("83.67"))
                .sumOfAllowances(Amount.of("5"))
                .sumOfCharges(Amount.of("2.5"))
                .totalWithoutVat(Amount.of("81.17"))
                .totalVat(Amount.of("13.26"))
                .totalWithVat(Amount.of("94.43"))
                .amountDueForPayment(Amount.of("94.43"))
                .build());
    }

    @Test
    void roundsTheTaxOfEachBreakdownHalfUp() {
        // 0.50 * 19 % = 0.095, which rounds up to 0.10
        Invoice invoice = CALCULATOR.calculate(
                header().addLine(line("1", "1", "0.50", VatCategory.STANDARD_RATE, "19")).build());

        assertThat(invoice.vatBreakdowns().get(0).taxAmount()).isEqualTo(Amount.of("0.10"));
    }

    @Test
    void lineNetAmountUsesBaseQuantityAndLineAllowancesAndCharges() {
        InvoiceLine line = line("1", "250", "12.50", VatCategory.STANDARD_RATE, "19").toBuilder()
                .price(PriceDetails.builder().netPrice(UnitPrice.of("12.50")).baseQuantity(Quantity.of("100")).build())
                .addAllowance(LineAllowanceCharge.builder()
                        .baseAmount(Amount.of("31.25")).percentage(Percentage.of("10")).reason("Discount").build())
                .addCharge(LineAllowanceCharge.builder().amount(Amount.of("1")).reason("Packing").build())
                .build();

        InvoiceLine calculated = CALCULATOR.calculate(header().addLine(line).build()).lines().get(0);

        // 250 * 12.50 / 100 = 31.25; allowance 10 % of 31.25 = 3.13 (3.125 rounded half-up)
        assertThat(calculated.allowances().get(0).amount()).isEqualTo(Amount.of("3.13"));
        assertThat(calculated.netAmount()).isEqualTo(Amount.of("29.12"));
    }

    @Test
    void keepsALineNetAmountThatIsGiven() {
        InvoiceLine line = line("1", "3", "1", VatCategory.STANDARD_RATE, "19").toBuilder()
                .netAmount(Amount.of("2.99")).build();

        Invoice invoice = CALCULATOR.calculate(header().addLine(line).build());

        assertThat(invoice.lines().get(0).netAmount()).isEqualTo(Amount.of("2.99"));
        assertThat(invoice.totals().sumOfLineNetAmounts()).isEqualTo(Amount.of("2.99"));
    }

    @Test
    void leavesLineNetAmountMissingWhenItCannotBeCalculated() {
        InvoiceLine noPrice = line("1", "1", "1", VatCategory.STANDARD_RATE, "19").toBuilder().price(null).build();
        InvoiceLine noNetPrice = noPrice.toBuilder().identifier("2").price(PriceDetails.builder().build()).build();
        InvoiceLine noQuantity = line("3", "1", "1", VatCategory.STANDARD_RATE, "19").toBuilder()
                .quantity(null).build();
        InvoiceLine zeroBase = line("4", "1", "1", VatCategory.STANDARD_RATE, "19").toBuilder()
                .price(PriceDetails.builder().netPrice(UnitPrice.of("1")).baseQuantity(Quantity.of("0")).build())
                .build();
        InvoiceLine noVat = line("5", "1", "7", VatCategory.STANDARD_RATE, "19").toBuilder().vat(null).build();

        Invoice invoice = CALCULATOR.calculate(
                header().addLine(noPrice).addLine(noNetPrice).addLine(noQuantity).addLine(zeroBase).addLine(noVat)
                        .build());

        assertThat(invoice.lines()).extracting(InvoiceLine::netAmount)
                .containsExactly(null, null, null, null, Amount.of("7"));
        assertThat(invoice.vatBreakdowns()).singleElement().satisfies(breakdown ->
                assertThat(breakdown.taxableAmount()).isEqualTo(Amount.ZERO));
        assertThat(invoice.totals().sumOfLineNetAmounts()).isEqualTo(Amount.of("7"));
    }

    @Test
    void documentLevelAmountsComeFromBaseAndPercentage() {
        DocumentAllowanceCharge allowance = DocumentAllowanceCharge.builder()
                .baseAmount(Amount.of("200")).percentage(Percentage.of("2.5"))
                .vatCategory(VatCategory.STANDARD_RATE).vatRate(Percentage.of("19")).reason("Skonto").build();
        DocumentAllowanceCharge incomplete = DocumentAllowanceCharge.builder()
                .baseAmount(Amount.of("200")).vatCategory(VatCategory.STANDARD_RATE).vatRate(Percentage.of("19"))
                .reason("No percentage").build();
        DocumentAllowanceCharge noCategory = DocumentAllowanceCharge.builder().amount(Amount.of("1"))
                .reason("No category").build();

        Invoice invoice = CALCULATOR.calculate(header()
                .addLine(line("1", "2", "100", VatCategory.STANDARD_RATE, "19"))
                .addAllowance(allowance).addAllowance(incomplete).addAllowance(noCategory).build());

        assertThat(invoice.allowances()).extracting(DocumentAllowanceCharge::amount)
                .containsExactly(Amount.of("5"), null, Amount.of("1"));
        assertThat(invoice.allowances().get(2)).isSameAs(noCategory);
        assertThat(invoice.totals().sumOfAllowances()).isEqualTo(Amount.of("6"));
        assertThat(invoice.vatBreakdowns().get(0).taxableAmount()).isEqualTo(Amount.of("195"));
        assertThat(invoice.totals().totalWithoutVat()).isEqualTo(Amount.of("194"));
    }

    @Test
    void zeroTaxCategoriesHaveNoTaxAndKeepTheirExemptionReasons() {
        Invoice given = header()
                .addLine(line("1", "1", "100", VatCategory.EXEMPT, "0"))
                .addLine(line("2", "1", "50", VatCategory.REVERSE_CHARGE, "0"))
                .addLine(line("3", "1", "10", VatCategory.ZERO_RATED, "0"))
                .addLine(line("4", "1", "10", VatCategory.INTRA_COMMUNITY_SUPPLY, "0"))
                .addLine(line("5", "1", "10", VatCategory.EXPORT, "0"))
                .addLine(line("6", "1", "10", VatCategory.CANARY_ISLANDS, "7"))
                .addLine(line("7", "1", "10", VatCategory.of("XX"), "5"))
                .addVatBreakdown(VatBreakdown.builder().category(VatCategory.EXEMPT).rate(Percentage.of("0"))
                        .exemptionReason("Exempt under article 132").exemptionReasonCode("VATEX-EU-132").build())
                .addVatBreakdown(VatBreakdown.builder().category(VatCategory.REVERSE_CHARGE).rate(Percentage.of("5"))
                        .exemptionReason("Not this one").build())
                .addVatBreakdown(VatBreakdown.builder().category(VatCategory.REVERSE_CHARGE)
                        .exemptionReasonCode("VATEX-EU-AE").build())
                .build();

        List<VatBreakdown> breakdowns = CALCULATOR.calculate(given).vatBreakdowns();

        assertThat(breakdowns).extracting(VatBreakdown::taxAmount).containsExactly(Amount.ZERO, Amount.ZERO,
                Amount.ZERO, Amount.ZERO, Amount.ZERO, Amount.of("0.70"), Amount.of("0.50"));
        assertThat(breakdowns.get(0).exemptionReasonCode()).isEqualTo("VATEX-EU-132");
        assertThat(breakdowns.get(0).exemptionReason()).isEqualTo("Exempt under article 132");
        // No reverse charge breakdown with rate 0 was given, so the first one of the category is used.
        assertThat(breakdowns.get(1).exemptionReason()).isEqualTo("Not this one");
        assertThat(breakdowns.get(2).exemptionReason()).isNull();
    }

    @Test
    void categoriesThatMustNotHaveAnExemptionReasonGetNone() {
        Invoice given = header()
                .addLine(line("1", "1", "100", VatCategory.STANDARD_RATE, "19"))
                .addVatBreakdown(VatBreakdown.builder().category(VatCategory.STANDARD_RATE).rate(Percentage.of("19"))
                        .exemptionReason("Wrong").exemptionReasonCode("VATEX-EU-79-C").build())
                .build();

        VatBreakdown breakdown = CALCULATOR.calculate(given).vatBreakdowns().get(0);

        assertThat(breakdown.exemptionReason()).isNull();
        assertThat(breakdown.exemptionReasonCode()).isNull();
    }

    @Test
    void notSubjectToVatGetsTheRateZeroInTheBreakdown() {
        Invoice invoice = CALCULATOR.calculate(header()
                .addLine(line("1", "1", "100", VatCategory.NOT_SUBJECT_TO_VAT, null))
                .addCharge(documentLevel("10", VatCategory.NOT_SUBJECT_TO_VAT, null))
                .build());

        VatBreakdown breakdown = invoice.vatBreakdowns().get(0);
        assertThat(breakdown.rate()).isEqualTo(Percentage.ZERO);
        assertThat(breakdown.taxableAmount()).isEqualTo(Amount.of("110"));
        assertThat(breakdown.taxAmount()).isEqualTo(Amount.ZERO);
        assertThat(invoice.totals().sumOfCharges()).isEqualTo(Amount.of("10"));
        assertThat(invoice.totals().sumOfAllowances()).isNull();
    }

    @Test
    void keepsPaidRoundingAndAccountingCurrencyAmounts() {
        Invoice given = header()
                .addLine(line("1", "1", "100", VatCategory.STANDARD_RATE, "19"))
                .totals(DocumentTotals.builder()
                        .paidAmount(Amount.of("50"))
                        .roundingAmount(Amount.of("0.01"))
                        .totalVatInAccountingCurrency(Amount.of("200"))
                        .sumOfLineNetAmounts(Amount.of("999"))
                        .build())
                .build();

        DocumentTotals totals = CALCULATOR.calculate(given).totals();

        assertThat(totals.sumOfLineNetAmounts()).isEqualTo(Amount.of("100"));
        assertThat(totals.totalWithVat()).isEqualTo(Amount.of("119"));
        assertThat(totals.paidAmount()).isEqualTo(Amount.of("50"));
        assertThat(totals.roundingAmount()).isEqualTo(Amount.of("0.01"));
        assertThat(totals.totalVatInAccountingCurrency()).isEqualTo(Amount.of("200"));
        assertThat(totals.amountDueForPayment()).isEqualTo(Amount.of("69.01"));
    }

    @Test
    void negativeAmountsOnCreditNotes() {
        Invoice invoice = CALCULATOR.calculate(header()
                .typeCode("381")
                .addLine(line("1", "-2", "10.05", VatCategory.STANDARD_RATE, "19"))
                .build());

        assertThat(invoice.lines().get(0).netAmount()).isEqualTo(Amount.of("-20.10"));
        // -20.10 * 19 % = -3.819
        assertThat(invoice.vatBreakdowns().get(0).taxAmount()).isEqualTo(Amount.of("-3.82"));
        assertThat(invoice.totals().amountDueForPayment()).isEqualTo(Amount.of("-23.92"));
    }

    @Test
    void anEmptyInvoiceGetsZeroTotals() {
        Invoice invoice = CALCULATOR.calculate(Invoice.builder().build());

        assertThat(invoice.vatBreakdowns()).isEmpty();
        assertThat(invoice.totals().totalWithVat()).isEqualTo(Amount.ZERO);
        assertThat(invoice.totals().amountDueForPayment()).isEqualTo(Amount.ZERO);
    }

    @Test
    void calculatingTwiceChangesNothing() {
        Invoice once = TestInvoices.valid();

        assertThat(CALCULATOR.calculate(once)).isEqualTo(once);
    }

    @Test
    void lineVatInformationWithoutRateGroupsSeparately() {
        Invoice invoice = CALCULATOR.calculate(header()
                .addLine(line("1", "1", "10", VatCategory.STANDARD_RATE, "19"))
                .addLine(line("2", "1", "10", VatCategory.STANDARD_RATE, "19").toBuilder()
                        .vat(LineVatInformation.of(VatCategory.STANDARD_RATE)).build())
                .build());

        assertThat(invoice.vatBreakdowns()).extracting(VatBreakdown::rate).containsExactly(Percentage.of("19"), null);
        assertThat(invoice.vatBreakdowns().get(1).taxAmount()).isEqualTo(Amount.ZERO);
    }

    @Test
    void rejectsNull() {
        assertThatThrownBy(() -> CALCULATOR.calculate(null)).isInstanceOf(NullPointerException.class);
        assertThat(CALCULATOR).hasToString("En16931Calculator");
    }

    @Test
    void keepsOneBreakdownForNotSubjectToVatWhenARateOfZeroIsGiven() {
        Invoice invoice = CALCULATOR.calculate(header()
                .addLine(line("1", "1", "100.00", VatCategory.NOT_SUBJECT_TO_VAT, null))
                .addAllowance(documentLevel("10.00", VatCategory.NOT_SUBJECT_TO_VAT, "0"))
                .build());

        assertThat(invoice.vatBreakdowns()).hasSize(1);
        assertThat(invoice.vatBreakdowns().get(0).taxableAmount()).isEqualTo(Amount.of("90.00"));
    }

    @Test
    void keepsTheTotalsOfProfilesWithoutLines() {
        for (String specification : new String[] {Specification.FACTUR_X_MINIMUM, Specification.FACTUR_X_BASIC_WL}) {
            DocumentTotals totals = DocumentTotals.builder()
                    .totalWithoutVat(Amount.of("100.00"))
                    .totalVat(Amount.of("19.00"))
                    .totalWithVat(Amount.of("119.00"))
                    .amountDueForPayment(Amount.of("119.00"))
                    .build();
            Invoice given = header()
                    .processControl(ProcessControl.of(specification))
                    .addVatBreakdown(breakdown("100.00", "19.00"))
                    .addCharge(tenPercentOf50())
                    .totals(totals)
                    .build();

            Invoice calculated = CALCULATOR.calculate(given);

            // Without BT-106 nothing can be derived, as in MINIMUM.
            assertThat(calculated.totals()).as(specification).isEqualTo(totals);
            assertThat(calculated.vatBreakdowns()).as(specification).containsExactly(breakdown("100.00", "19.00"));
            assertThat(calculated.charges().get(0).amount()).as(specification).isEqualTo(Amount.of("5.00"));
        }
    }

    @Test
    void derivesTheTotalsOfAnInvoiceWithoutLinesFromBt106AndTheBreakdown() {
        DocumentTotals given = DocumentTotals.builder()
                .sumOfLineNetAmounts(Amount.of("100.00"))
                .paidAmount(Amount.of("10.00"))
                .build();
        for (Invoice.Builder header : new Invoice.Builder[] {
            header().processControl(ProcessControl.of(Specification.FACTUR_X_BASIC_WL)),
            // No specification identifier, but no lines and totals: written as BASIC WL later.
            header().processControl(null),
        }) {
            Invoice calculated = CALCULATOR.calculate(header
                    .addVatBreakdown(breakdown("105.00", "19.95"))
                    .addCharge(tenPercentOf50())
                    .totals(given)
                    .build());

            DocumentTotals totals = calculated.totals();
            assertThat(totals.sumOfLineNetAmounts()).isEqualTo(Amount.of("100.00"));
            assertThat(totals.sumOfCharges()).isEqualTo(Amount.of("5.00"));
            assertThat(totals.sumOfAllowances()).isNull();
            assertThat(totals.totalWithoutVat()).isEqualTo(Amount.of("105.00"));
            assertThat(totals.totalVat()).isEqualTo(Amount.of("19.95"));
            assertThat(totals.totalWithVat()).isEqualTo(Amount.of("124.95"));
            assertThat(totals.amountDueForPayment()).isEqualTo(Amount.of("114.95"));
            assertThat(calculated.vatBreakdowns()).containsExactly(breakdown("105.00", "19.95"));
        }
    }

    private static VatBreakdown breakdown(String taxable, String tax) {
        return VatBreakdown.builder()
                .taxableAmount(Amount.of(taxable))
                .taxAmount(Amount.of(tax))
                .category(VatCategory.STANDARD_RATE)
                .rate(Percentage.of("19"))
                .build();
    }

    private static DocumentAllowanceCharge tenPercentOf50() {
        return DocumentAllowanceCharge.builder()
                .baseAmount(Amount.of("50.00"))
                .percentage(Percentage.of("10"))
                .vatCategory(VatCategory.STANDARD_RATE)
                .vatRate(Percentage.of("19"))
                .reason("Freight")
                .build();
    }
}
