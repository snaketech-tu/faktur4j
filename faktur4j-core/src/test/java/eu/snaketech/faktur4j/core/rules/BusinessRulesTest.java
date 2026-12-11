package eu.snaketech.faktur4j.core.rules;

import static eu.snaketech.faktur4j.core.TestInvoices.calculated;
import static eu.snaketech.faktur4j.core.TestInvoices.documentLevel;
import static eu.snaketech.faktur4j.core.TestInvoices.header;
import static eu.snaketech.faktur4j.core.TestInvoices.line;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import eu.snaketech.faktur4j.core.TestInvoices;
import eu.snaketech.faktur4j.core.calc.CalculationMode;
import eu.snaketech.faktur4j.core.model.AdditionalDocument;
import eu.snaketech.faktur4j.core.model.Buyer;
import eu.snaketech.faktur4j.core.model.CreditTransfer;
import eu.snaketech.faktur4j.core.model.DeliveryInformation;
import eu.snaketech.faktur4j.core.model.DocumentAllowanceCharge;
import eu.snaketech.faktur4j.core.model.DocumentTotals;
import eu.snaketech.faktur4j.core.model.ElectronicAddress;
import eu.snaketech.faktur4j.core.model.Identifier;
import eu.snaketech.faktur4j.core.model.Invoice;
import eu.snaketech.faktur4j.core.model.InvoiceLine;
import eu.snaketech.faktur4j.core.model.ItemAttribute;
import eu.snaketech.faktur4j.core.model.ItemClassification;
import eu.snaketech.faktur4j.core.model.ItemInformation;
import eu.snaketech.faktur4j.core.model.LineAllowanceCharge;
import eu.snaketech.faktur4j.core.model.Payee;
import eu.snaketech.faktur4j.core.model.PaymentCard;
import eu.snaketech.faktur4j.core.model.PaymentInstructions;
import eu.snaketech.faktur4j.core.model.Period;
import eu.snaketech.faktur4j.core.model.PostalAddress;
import eu.snaketech.faktur4j.core.model.PrecedingInvoiceReference;
import eu.snaketech.faktur4j.core.model.PriceDetails;
import eu.snaketech.faktur4j.core.model.ProcessControl;
import eu.snaketech.faktur4j.core.model.Profile;
import eu.snaketech.faktur4j.core.model.Seller;
import eu.snaketech.faktur4j.core.model.SellerTaxRepresentative;
import eu.snaketech.faktur4j.core.model.Syntax;
import eu.snaketech.faktur4j.core.model.VatBreakdown;
import eu.snaketech.faktur4j.core.model.VatCategory;
import eu.snaketech.faktur4j.core.model.VatPointDateCode;
import eu.snaketech.faktur4j.core.types.Amount;
import eu.snaketech.faktur4j.core.types.CurrencyCode;
import eu.snaketech.faktur4j.core.types.Percentage;
import java.time.LocalDate;
import java.util.Collections;
import java.util.Set;
import java.util.TreeSet;
import org.junit.jupiter.api.Test;

class BusinessRulesTest {

    private static final BusinessRules RULES = BusinessRules.en16931();

    private static Set<String> ruleIds(Invoice invoice) {
        Set<String> ids = new TreeSet<>();
        for (Issue issue : RULES.check(invoice).issues()) {
            ids.add(issue.ruleId());
        }
        return ids;
    }

    private static void assertRules(Invoice invoice, String... expected) {
        assertThat(ruleIds(invoice)).as(RULES.check(invoice).toString()).containsExactlyInAnyOrder(expected);
    }

    private static Invoice.Builder validBuilder() {
        return TestInvoices.valid().toBuilder();
    }

    @Test
    void aCalculatedInvoiceIsValid() {
        ValidationResult result = RULES.check(TestInvoices.valid());

        assertThat(result.isValid()).isTrue();
        assertThat(result.issues()).isEmpty();
        assertThat(result).hasToString("valid");
    }

    @Test
    void anEmptyInvoiceBreaksEveryRuleOnRequiredTerms() {
        assertRules(Invoice.builder().build(), "BR-01", "BR-02", "BR-03", "BR-04", "BR-05", "BR-06", "BR-07",
                "BR-08", "BR-10", "BR-12", "BR-13", "BR-14", "BR-15", "BR-16", "BR-CO-18");
    }

    @Test
    void blankTextCountsAsMissing() {
        Invoice invoice = validBuilder()
                .number(" ")
                .typeCode("")
                .processControl(ProcessControl.of(" "))
                .seller(Seller.builder().name(" ").vatIdentifier("DE1")
                        .postalAddress(PostalAddress.builder().countryCode(" ").build()).build())
                .buyer(Buyer.builder().name("\t").postalAddress(PostalAddress.builder().build()).build())
                .build();

        assertRules(invoice, "BR-01", "BR-02", "BR-04", "BR-06", "BR-07", "BR-09", "BR-11");
    }

    @Test
    void sellerAndBuyerDetails() {
        Invoice invoice = validBuilder()
                .seller(TestInvoices.valid().seller().toBuilder()
                        .electronicAddress(ElectronicAddress.of("billing@seller.example")).build())
                .buyer(TestInvoices.valid().buyer().toBuilder()
                        .electronicAddress(ElectronicAddress.of("billing@buyer.example")).build())
                .build();

        assertRules(invoice, "BR-62", "BR-63");
    }

    @Test
    void theSellerMustBeIdentified() {
        Seller anonymous = Seller.builder().name("Seller").taxRegistrationIdentifier("12/345/67890")
                .addIdentifier(Identifier.of("DE98ZZZ09999999999", "SEPA"))
                .postalAddress(PostalAddress.builder().countryCode("DE").build()).build();

        assertRules(validBuilder().seller(anonymous).build(), "BR-CO-26");
        assertRules(validBuilder().seller(anonymous.toBuilder().addIdentifier(Identifier.of("4000001123452", "0088"))
                .build()).build());
        assertRules(validBuilder().seller(anonymous.toBuilder()
                .legalRegistrationIdentifier(Identifier.of("HRB 1")).build()).build());
        // An empty identifier is not written, and one of white space only counts as missing.
        for (String blank : new String[] {"", " "}) {
            assertRules(validBuilder().seller(anonymous.toBuilder().addIdentifier(Identifier.of(blank, "0088"))
                    .legalRegistrationIdentifier(Identifier.of(blank)).build()).build(), "BR-CO-26");
        }
    }

    @Test
    void vatIdentifiersStartWithACountryCode() {
        Invoice invoice = validBuilder()
                .seller(TestInvoices.valid().seller().toBuilder().vatIdentifier("123456789").build())
                .buyer(TestInvoices.valid().buyer().toBuilder().vatIdentifier("Q").build())
                .build();

        ValidationResult result = RULES.check(invoice);

        assertThat(result.issuesOf("BR-CO-09")).extracting(Issue::path).containsExactly("BG-4/BT-31", "BG-7/BT-48");
        assertThat(result.issuesOf("BR-CO-09").get(1).message()).contains("not 'Q'");
        for (String valid : new String[] {"EL123456789", "XI123456789", "1A123456789", " FR12345678901"}) {
            assertRules(validBuilder().buyer(TestInvoices.valid().buyer().toBuilder().vatIdentifier(valid).build())
                    .build());
        }
    }

    @Test
    void payeeAndSellerTaxRepresentative() {
        Invoice incomplete = validBuilder()
                .payee(Payee.builder().identifier(Identifier.of("P1")).build())
                .sellerTaxRepresentative(SellerTaxRepresentative.builder().build())
                .build();
        Invoice noCountry = validBuilder()
                .sellerTaxRepresentative(SellerTaxRepresentative.builder().name("Rep").vatIdentifier("XY1")
                        .postalAddress(PostalAddress.builder().city("Amsterdam").build()).build())
                .build();
        Invoice complete = validBuilder()
                .payee(Payee.builder().name("Factor").build())
                .sellerTaxRepresentative(SellerTaxRepresentative.builder().name("Rep").vatIdentifier("NL123456789B01")
                        .postalAddress(PostalAddress.builder().countryCode("NL").build()).build())
                .build();

        assertRules(incomplete, "BR-17", "BR-18", "BR-19", "BR-56");
        assertThat(RULES.check(incomplete).issuesOf("BR-19").get(0).path()).isEqualTo("BG-11/BG-12");
        assertRules(noCountry, "BR-20", "BR-CO-09");
        assertRules(complete);
    }

    @Test
    void aPayeeMustNotBeTheSeller() {
        Seller seller = TestInvoices.valid().seller().toBuilder()
                .addIdentifier(Identifier.of("4000001123452", "0088"))
                .legalRegistrationIdentifier(Identifier.of("HRB 12345")).build();
        Invoice.Builder builder = validBuilder().seller(seller);

        assertRules(builder.payee(Payee.builder().name("Seller GmbH").build()).build(), "BR-17");
        assertRules(builder.payee(Payee.builder().name("Factor")
                .identifier(Identifier.of("4000001123452", "0088")).build()).build(), "BR-17");
        assertRules(builder.payee(Payee.builder().name("Factor")
                .legalRegistrationIdentifier(Identifier.of("HRB 12345")).build()).build(), "BR-17");
        assertRules(builder.payee(Payee.builder().name("Factor").identifier(Identifier.of("P-1"))
                .legalRegistrationIdentifier(Identifier.of("HRB 999")).build()).build());
        assertRules(validBuilder().payee(Payee.builder().name("Factor").identifier(Identifier.of("P-1"))
                .legalRegistrationIdentifier(Identifier.of("HRB 999")).build()).build());
        assertRules(validBuilder().seller(null).payee(Payee.builder().name("Factor").build()).build(),
                "BR-06", "BR-08", "BR-S-02");
    }

    @Test
    void precedingInvoicesNotesAndDocuments() {
        Invoice invoice = validBuilder()
                .addPrecedingInvoice(PrecedingInvoiceReference.of(" "))
                .addPrecedingInvoice(PrecedingInvoiceReference.of("INV-1"))
                .addAdditionalDocument(AdditionalDocument.builder().reference("A").build())
                .addAdditionalDocument(AdditionalDocument.builder().description("No reference").build())
                .build();

        ValidationResult result = RULES.check(invoice);

        assertRules(invoice, "BR-55", "BR-52");
        assertThat(result.issuesOf("BR-55").get(0).path()).isEqualTo("BG-3[1]/BT-25");
        assertThat(result.issuesOf("BR-52").get(0).path()).isEqualTo("BG-24[2]/BT-122");
    }

    @Test
    void vatPointDateAndCodeExcludeEachOther() {
        Invoice both = validBuilder().vatPointDate(LocalDate.of(2026, 12, 1))
                .vatPointDateCode(VatPointDateCode.DELIVERY_DATE).build();

        assertRules(both, "BR-CO-03");
        assertRules(validBuilder().vatPointDate(LocalDate.of(2026, 12, 1)).build());
    }

    @Test
    void periodsAndDelivery() {
        LocalDate first = LocalDate.of(2026, 11, 1);
        LocalDate last = LocalDate.of(2026, 11, 30);
        Invoice reversed = validBuilder().delivery(DeliveryInformation.builder()
                .invoicingPeriod(Period.of(last, first))
                .deliverToAddress(PostalAddress.builder().city("Hamburg").build())
                .build()).build();
        Invoice empty = validBuilder().delivery(DeliveryInformation.builder()
                .invoicingPeriod(Period.of(null, null)).build()).build();
        Invoice openEnded = validBuilder().delivery(DeliveryInformation.builder()
                .invoicingPeriod(Period.of(first, null)).actualDeliveryDate(first).build()).build();

        assertRules(reversed, "BR-29", "BR-57");
        assertRules(empty, "BR-CO-19");
        assertRules(openEnded);
        assertRules(validBuilder().delivery(DeliveryInformation.builder()
                .invoicingPeriod(Period.of(first, first)).build()).build());
    }

    @Test
    void paymentInstructions() {
        Invoice noTypeCode = validBuilder().paymentInstructions(PaymentInstructions.builder()
                .addCreditTransfer(CreditTransfer.builder().build())
                .paymentCard(PaymentCard.of("4111 1111 1111 1111"))
                .build()).build();
        Invoice creditTransferWithoutAccount = validBuilder().paymentInstructions(PaymentInstructions.builder()
                .paymentMeansTypeCode(" 58 ").build()).build();
        Invoice creditTransfer = validBuilder().paymentInstructions(PaymentInstructions.builder()
                .paymentMeansTypeCode("30")
                .addCreditTransfer(CreditTransfer.builder().accountIdentifier("DE02120300000000202051").build())
                .build()).build();
        Invoice shownDigits = validBuilder().paymentInstructions(PaymentInstructions.builder()
                .paymentMeansTypeCode("48").paymentCard(PaymentCard.of(" 4111  1111 ")).build()).build();
        Invoice maskedCard = validBuilder().paymentInstructions(PaymentInstructions.builder()
                .paymentMeansTypeCode("48").paymentCard(PaymentCard.of("411111******1111")).build()).build();

        assertRules(noTypeCode, "BR-49", "BR-50", "BR-51");
        assertRules(creditTransferWithoutAccount, "BR-61");
        assertRules(creditTransfer);
        assertRules(shownDigits);
        // As in the official artefacts, the rule counts characters, so a masked full-length number fails.
        assertRules(maskedCard, "BR-51");
        assertThat(RULES.check(maskedCard).issuesOf("BR-51").get(0).path()).isEqualTo("BG-16/BG-18/BT-87");
    }

    @Test
    void documentLevelAllowancesAndCharges() {
        DocumentAllowanceCharge empty = DocumentAllowanceCharge.builder().build();
        Invoice invoice = calculated(header()
                .addLine(line("1", "1", "100", VatCategory.STANDARD_RATE, "19"))
                .addAllowance(empty)
                .addCharge(empty));

        ValidationResult result = RULES.check(invoice);

        assertRules(invoice, "BR-31", "BR-32", "BR-33", "BR-CO-21", "BR-36", "BR-37", "BR-38", "BR-CO-22");
        assertThat(result.issuesOf("BR-37").get(0).path()).isEqualTo("BG-21[1]/BT-102");
        DocumentAllowanceCharge withCode = DocumentAllowanceCharge.builder().amount(Amount.of("1"))
                .vatCategory(VatCategory.STANDARD_RATE).vatRate(Percentage.of("19")).reasonCode("95").build();
        assertRules(calculated(header().addLine(line("1", "1", "100", VatCategory.STANDARD_RATE, "19"))
                .addAllowance(withCode)));
    }

    @Test
    void invoiceLines() {
        InvoiceLine empty = InvoiceLine.builder().build();
        Invoice invoice = validBuilder().addLine(empty).build();

        ValidationResult result = RULES.check(invoice);

        assertThat(result.issuesOf("BR-21")).extracting(Issue::path).containsExactly("BG-25[2]/BT-126");
        assertThat(ruleIds(invoice)).contains("BR-21", "BR-22", "BR-23", "BR-24", "BR-25", "BR-26", "BR-CO-04");
    }

    @Test
    void itemDetails() {
        InvoiceLine line = TestInvoices.valid().lines().get(0).toBuilder()
                .item(ItemInformation.builder().name("Widget")
                        .standardIdentifier(Identifier.of("4012345678901"))
                        .addClassification(ItemClassification.of("43211500", "STI"))
                        .addClassification(ItemClassification.of("43211500"))
                        .addAttribute(ItemAttribute.of("Colour", "Blue"))
                        .addAttribute(ItemAttribute.of("Size"))
                        .build())
                .build();

        ValidationResult result = RULES.check(validBuilder().lines(Collections.singletonList(line)).build());

        assertThat(result.issues()).extracting(Issue::ruleId).containsExactly("BR-64", "BR-65", "BR-54");
        assertThat(result.issuesOf("BR-65").get(0).path()).isEqualTo("BG-25[1]/BG-31/BT-158[2]-1");
        assertThat(result.issuesOf("BR-54").get(0).path()).isEqualTo("BG-25[1]/BG-31/BG-32[2]");
    }

    @Test
    void lineAllowancesChargesAndPeriod() {
        InvoiceLine line = line("1", "1", "100", VatCategory.STANDARD_RATE, "19").toBuilder()
                .addAllowance(LineAllowanceCharge.builder().amount(Amount.of("1")).build())
                .addCharge(LineAllowanceCharge.builder().reason("Packing").build())
                .addCharge(LineAllowanceCharge.builder().amount(Amount.of("1")).reasonCode("ABL").build())
                .period(Period.of(LocalDate.of(2026, 12, 2), LocalDate.of(2026, 12, 1)))
                .build();
        Invoice invoice = calculated(header().addLine(line));

        ValidationResult result = RULES.check(invoice);

        assertRules(invoice, "BR-42", "BR-CO-23", "BR-43", "BR-30");
        assertThat(result.issuesOf("BR-43").get(0).path()).isEqualTo("BG-25[1]/BG-28[1]/BT-141");
        InvoiceLine emptyPeriod = line.toBuilder().allowances(Collections.<LineAllowanceCharge>emptyList())
                .charges(Collections.<LineAllowanceCharge>emptyList()).period(Period.of(null, null)).build();
        assertRules(calculated(header().addLine(emptyPeriod)), "BR-CO-20");
        InvoiceLine noChargeReason = line.toBuilder().allowances(Collections.<LineAllowanceCharge>emptyList())
                .charges(Collections.singletonList(LineAllowanceCharge.builder().amount(Amount.of("1"))
                        .build())).period(null).build();
        assertRules(calculated(header().addLine(noChargeReason)), "BR-44", "BR-CO-24");
    }

    @Test
    void vatBreakdownTerms() {
        Invoice invoice = validBuilder().addVatBreakdown(VatBreakdown.builder().build()).build();

        assertRules(invoice, "BR-45", "BR-46", "BR-47", "BR-48");
    }

    @Test
    void accountingCurrencyNeedsTheVatTotalInThatCurrency() {
        Invoice missing = validBuilder().vatAccountingCurrency(CurrencyCode.of("SEK")).build();
        Invoice given = missing.toBuilder().totals(missing.totals().toBuilder()
                .totalVatInAccountingCurrency(Amount.of("210.50")).build()).build();

        assertRules(missing, "BR-53");
        assertRules(given);
        assertRules(validBuilder().vatAccountingCurrency(CurrencyCode.of("SEK")).totals(null).build(),
                "BR-12", "BR-13", "BR-14", "BR-15", "BR-53");
    }

    @Test
    void documentTotalsMustAddUp() {
        Invoice valid = calculated(header()
                .addLine(line("1", "1", "100", VatCategory.STANDARD_RATE, "19"))
                .addAllowance(documentLevel("10", VatCategory.STANDARD_RATE, "19"))
                .addCharge(documentLevel("5", VatCategory.STANDARD_RATE, "19")));
        DocumentTotals totals = valid.totals();
        assertRules(valid);

        DocumentTotals wrong = totals.toBuilder()
                .sumOfLineNetAmounts(Amount.of("101"))
                .sumOfAllowances(Amount.of("11"))
                .sumOfCharges(Amount.of("6"))
                .totalWithoutVat(Amount.of("1"))
                .totalVat(Amount.of("1"))
                .totalWithVat(Amount.of("1"))
                .amountDueForPayment(Amount.of("2"))
                .build();
        ValidationResult result = RULES.check(valid.toBuilder().totals(wrong).build());
        assertThat(ruleIds(valid.toBuilder().totals(wrong).build())).containsExactlyInAnyOrder("BR-CO-10",
                "BR-CO-11", "BR-CO-12", "BR-CO-13", "BR-CO-14", "BR-CO-15", "BR-CO-16");
        assertThat(result.issuesOf("BR-CO-10").get(0).message())
                .isEqualTo("The amount 101.00 must equal the sum of the line net amounts (BT-131), which is 100.00.");

        Invoice missingSums = valid.toBuilder().totals(totals.toBuilder().sumOfAllowances(null).sumOfCharges(null)
                .build()).build();
        assertRules(missingSums, "BR-CO-11", "BR-CO-12", "BR-CO-13");
        assertThat(RULES.check(missingSums).issuesOf("BR-CO-11").get(0).message()).isEqualTo(
                "The invoice has document level allowances (BT-92), so their sum 10.00 must be given.");

        Invoice paidAndRounded = valid.toBuilder().totals(totals.toBuilder().paidAmount(Amount.of("100"))
                .roundingAmount(Amount.of("0.05")).amountDueForPayment(Amount.of("13.10")).build()).build();
        assertRules(paidAndRounded);
    }

    @Test
    void missingTotalsAreNotCheckedTwice() {
        Invoice valid = TestInvoices.valid();
        Invoice noTotals = valid.toBuilder().totals(DocumentTotals.builder().build()).build();

        // BR-CO-15 requires BT-110; the other calculation rules skip the missing totals.
        assertRules(noTotals, "BR-12", "BR-13", "BR-14", "BR-15", "BR-CO-15");
        assertThat(RULES.check(noTotals).issuesOf("BR-CO-15").get(0).path()).isEqualTo("BG-22/BT-110");
        Invoice onlyWithVat = valid.toBuilder().totals(DocumentTotals.builder().totalWithVat(Amount.of("119"))
                .totalVat(Amount.of("19")).build()).build();
        assertRules(onlyWithVat, "BR-12", "BR-13", "BR-15");
    }

    @Test
    void aMissingVatTotalIsAcceptedWhenTheTotalsWithAndWithoutVatAreEqual() {
        Invoice zero = calculated(header().addLine(line("1", "1", "100", VatCategory.ZERO_RATED, "0")));
        Invoice withoutVatTotal = zero.toBuilder().totals(zero.totals().toBuilder().totalVat(null).build()).build();
        Invoice withVatDiffering = withoutVatTotal.toBuilder().totals(withoutVatTotal.totals().toBuilder()
                .totalWithVat(Amount.of("119")).amountDueForPayment(Amount.of("119")).build()).build();

        assertRules(withoutVatTotal);
        assertRules(withVatDiffering, "BR-CO-15");
    }

    @Test
    void ublAlwaysNeedsTheVatTotal() {
        Invoice valid = TestInvoices.valid();
        DocumentTotals totals = valid.totals();
        // The CII artefacts accept this: no BT-110, and BT-112 = BT-109, although the breakdown has VAT.
        Invoice withoutVatTotal = valid.toBuilder().totals(totals.toBuilder().totalVat(null)
                .totalWithVat(totals.totalWithoutVat()).amountDueForPayment(totals.totalWithoutVat()).build()).build();

        assertThat(RULES.check(withoutVatTotal).issues()).isEmpty();
        assertThat(RULES.check(withoutVatTotal, Syntax.CII).issues()).isEmpty();
        ValidationResult ubl = RULES.check(withoutVatTotal, Syntax.UBL);
        assertThat(ubl.issues()).extracting(Issue::ruleId).containsExactly("BR-CO-15");
        assertThat(ubl.issues().get(0).message()).contains("UBL always needs it");
        assertThat(RULES.check(valid, Syntax.UBL).issues()).isEmpty();
        assertThat(BusinessRules.xrechnung().check(withoutVatTotal, Syntax.UBL).issuesOf("BR-CO-15")).hasSize(1);
        // The Factur-X profiles exist in CII only.
        assertThat(BusinessRules.forProfile(Profile.BASIC).check(withoutVatTotal, Syntax.UBL).issuesOf("BR-CO-15"))
                .isEmpty();
    }

    @Test
    void taxAmountOfABreakdownAllowsARoundingDifferenceBelowOne() {
        Invoice valid = TestInvoices.valid();
        VatBreakdown breakdown = valid.vatBreakdowns().get(0);

        assertThat(ruleIds(withBreakdownTax(valid, breakdown, "19.99"))).doesNotContain("BR-CO-17", "BR-S-09");
        assertThat(ruleIds(withBreakdownTax(valid, breakdown, "20.00"))).contains("BR-CO-17", "BR-S-09");
        assertThat(ruleIds(withBreakdownTax(valid, breakdown, "18.01"))).doesNotContain("BR-CO-17");
        assertThat(ruleIds(withBreakdownTax(valid, breakdown, "18.00"))).contains("BR-CO-17");
    }

    @Test
    void ciiAcceptsATaxAmountThatIsOffByExactlyOne() {
        Invoice valid = TestInvoices.valid();
        VatBreakdown breakdown = valid.vatBreakdowns().get(0);
        Invoice offByOne = withBreakdownTax(valid, breakdown, "20.00");
        Invoice offByMore = withBreakdownTax(valid, breakdown, "20.01");

        assertThat(RULES.check(offByOne, Syntax.UBL).issuesOf("BR-CO-17")).hasSize(1);
        assertThat(RULES.check(offByOne).issuesOf("BR-CO-17")).hasSize(1);
        assertThat(RULES.check(offByOne, Syntax.CII).issuesOf("BR-CO-17")).isEmpty();
        assertThat(RULES.check(offByMore, Syntax.CII).issuesOf("BR-CO-17")).hasSize(1);
        assertThat(BusinessRules.forProfile(Profile.BASIC).check(offByOne).issuesOf("BR-CO-17")).isEmpty();
    }

    @Test
    void zeroRateMeansZeroTax() {
        Invoice invoice = calculated(header().addLine(line("1", "1", "100", VatCategory.ZERO_RATED, "0")));
        VatBreakdown breakdown = invoice.vatBreakdowns().get(0);

        assertRules(withBreakdownTax(invoice, breakdown, "0.49"), "BR-CO-14", "BR-Z-09");
        assertThat(ruleIds(withBreakdownTax(invoice, breakdown, "0.50"))).contains("BR-CO-17");
        // XPath rounds halves towards positive infinity, so -0.50 rounds to 0.
        assertThat(ruleIds(withBreakdownTax(invoice, breakdown, "-0.50"))).doesNotContain("BR-CO-17");
        assertThat(ruleIds(withBreakdownTax(invoice, breakdown, "-0.51"))).contains("BR-CO-17");
        Invoice noRate = invoice.toBuilder().vatBreakdowns(Collections.singletonList(
                breakdown.toBuilder().rate(null).taxAmount(Amount.of("1")).build())).build();
        assertThat(ruleIds(noRate)).contains("BR-CO-17", "BR-48");
    }

    private static Invoice withBreakdownTax(Invoice invoice, VatBreakdown breakdown, String tax) {
        return invoice.toBuilder().vatBreakdowns(Collections.singletonList(
                breakdown.toBuilder().taxAmount(Amount.of(tax)).build())).build();
    }

    @Test
    void trustSkipsOnlyTheCalculationRules() {
        Invoice wrongTotals = TestInvoices.valid().toBuilder().totals(TestInvoices.valid().totals().toBuilder()
                .totalWithVat(Amount.of("1")).build()).number(null).build();

        assertRules(wrongTotals, "BR-02", "BR-CO-15", "BR-CO-16");
        BusinessRules trusting = BusinessRules.forMode(CalculationMode.TRUST);
        assertThat(trusting.check(wrongTotals).issues()).extracting(Issue::ruleId).containsExactly("BR-02");
        assertThat(trusting).isSameAs(RULES.withoutCalculationRules());
        assertThat(trusting.checksCalculation()).isFalse();
        assertThat(BusinessRules.forMode(CalculationMode.VERIFY)).isSameAs(RULES);
        assertThat(RULES.checksCalculation()).isTrue();
        assertThat(RULES).hasToString("BusinessRules[EN16931]");
        assertThat(trusting).hasToString("BusinessRules[EN16931 without calculation rules]");
    }

    @Test
    void rejectsNull() {
        assertThatThrownBy(() -> RULES.check(null)).isInstanceOf(NullPointerException.class);
        assertThatThrownBy(() -> BusinessRules.forMode(null)).isInstanceOf(NullPointerException.class);
    }

    @Test
    void unknownPriceIsReportedOnce() {
        InvoiceLine line = TestInvoices.valid().lines().get(0).toBuilder()
                .price(PriceDetails.builder().build()).build();

        assertThat(RULES.check(validBuilder().lines(Collections.singletonList(line)).build())
                .issuesOf("BR-26")).hasSize(1);
    }
}
