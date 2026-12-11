package eu.snaketech.faktur4j.core.rules;

import static eu.snaketech.faktur4j.core.TestInvoices.calculated;
import static eu.snaketech.faktur4j.core.TestInvoices.documentLevel;
import static eu.snaketech.faktur4j.core.TestInvoices.header;
import static eu.snaketech.faktur4j.core.TestInvoices.line;
import static org.assertj.core.api.Assertions.assertThat;

import eu.snaketech.faktur4j.core.model.Buyer;
import eu.snaketech.faktur4j.core.model.DeliveryInformation;
import eu.snaketech.faktur4j.core.model.Identifier;
import eu.snaketech.faktur4j.core.model.Invoice;
import eu.snaketech.faktur4j.core.model.Period;
import eu.snaketech.faktur4j.core.model.PostalAddress;
import eu.snaketech.faktur4j.core.model.Seller;
import eu.snaketech.faktur4j.core.model.SellerTaxRepresentative;
import eu.snaketech.faktur4j.core.model.VatBreakdown;
import eu.snaketech.faktur4j.core.model.VatCategory;
import eu.snaketech.faktur4j.core.types.Amount;
import eu.snaketech.faktur4j.core.types.Percentage;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Random;
import java.util.Set;
import java.util.TreeSet;
import org.junit.jupiter.api.Test;

class VatCategoryRulesTest {

    private static final BusinessRules RULES = BusinessRules.en16931();

    private static final Seller SELLER_WITHOUT_VAT = Seller.builder().name("Seller")
            .legalRegistrationIdentifier(Identifier.of("HRB 1"))
            .postalAddress(PostalAddress.builder().countryCode("DE").build()).build();

    private static final Buyer BUYER_WITHOUT_IDS = Buyer.builder().name("Buyer")
            .postalAddress(PostalAddress.builder().countryCode("FR").build()).build();

    private static final DeliveryInformation DELIVERY = DeliveryInformation.builder()
            .actualDeliveryDate(LocalDate.of(2026, 12, 1))
            .deliverToAddress(PostalAddress.builder().countryCode("FR").build())
            .build();

    private static Set<String> ruleIds(Invoice invoice) {
        Set<String> ids = new TreeSet<>();
        for (Issue issue : RULES.check(invoice).issues()) {
            ids.add(issue.ruleId());
        }
        return ids;
    }

    /** A valid, calculated invoice with a line, an allowance and a charge of the category. */
    private static Invoice.Builder of(VatCategory category, String rate) {
        Invoice.Builder builder = header()
                .addLine(line("1", "4", "25", category, rate))
                .addAllowance(documentLevel("10", category, rate))
                .addCharge(documentLevel("5", category, rate))
                .delivery(DELIVERY);
        if (category.equals(VatCategory.NOT_SUBJECT_TO_VAT)) {
            builder.seller(SELLER_WITHOUT_VAT).buyer(BUYER_WITHOUT_IDS);
        }
        if (isExempt(category)) {
            builder.addVatBreakdown(VatBreakdown.builder().category(category).exemptionReason("Reason").build());
        }
        return calculated(builder).toBuilder();
    }

    private static boolean isExempt(VatCategory category) {
        return category.equals(VatCategory.EXEMPT) || category.equals(VatCategory.REVERSE_CHARGE)
                || category.equals(VatCategory.INTRA_COMMUNITY_SUPPLY) || category.equals(VatCategory.EXPORT)
                || category.equals(VatCategory.NOT_SUBJECT_TO_VAT);
    }

    @Test
    void everyCategoryCanBeValid() {
        String[][] cases = {
            {"S", "19"}, {"Z", "0"}, {"E", "0"}, {"AE", "0"}, {"K", "0"}, {"G", "0"}, {"O", null},
            {"L", "7"}, {"M", "4"}, {"M", "0"},
        };
        for (String[] c : cases) {
            Invoice invoice = of(VatCategory.of(c[0]), c[1]).build();
            assertThat(RULES.check(invoice).issues()).as(c[0]).isEmpty();
        }
    }

    @Test
    void aUsedCategoryNeedsItsBreakdown() {
        Invoice standard = of(VatCategory.STANDARD_RATE, "19").build();
        Invoice withoutBreakdown = standard.toBuilder().vatBreakdowns(Collections.<VatBreakdown>emptyList()).build();
        assertThat(ruleIds(withoutBreakdown)).contains("BR-S-01", "BR-CO-18");

        Invoice unusedBreakdown = standard.toBuilder().addVatBreakdown(VatBreakdown.builder()
                .category(VatCategory.CANARY_ISLANDS).rate(Percentage.of("7"))
                .taxableAmount(Amount.ZERO).taxAmount(Amount.ZERO).build()).build();
        assertThat(ruleIds(unusedBreakdown)).containsExactly("BR-IP-01");

        Invoice zero = of(VatCategory.ZERO_RATED, "0").build();
        Invoice twice = zero.toBuilder().addVatBreakdown(zero.vatBreakdowns().get(0)).build();
        assertThat(ruleIds(twice)).contains("BR-Z-01");
        assertThat(RULES.check(twice).issuesOf("BR-Z-01").get(0).message()).contains("not 2 times");
    }

    @Test
    void sellerMustBeRegisteredForVat() {
        Invoice standard = of(VatCategory.STANDARD_RATE, "19").seller(SELLER_WITHOUT_VAT).build();
        assertThat(ruleIds(standard)).containsExactly("BR-S-02", "BR-S-03", "BR-S-04");
        assertThat(RULES.check(standard).issuesOf("BR-S-02").get(0).path()).isEqualTo("BG-4/BT-31");

        Invoice taxRegistration = of(VatCategory.EXEMPT, "0").seller(SELLER_WITHOUT_VAT.toBuilder()
                .taxRegistrationIdentifier("12/345/67890").build()).build();
        assertThat(ruleIds(taxRegistration)).isEmpty();

        Invoice representative = of(VatCategory.ZERO_RATED, "0").seller(SELLER_WITHOUT_VAT)
                .sellerTaxRepresentative(SellerTaxRepresentative.builder().name("Rep").vatIdentifier("DE999999999")
                        .postalAddress(PostalAddress.builder().countryCode("DE").build()).build()).build();
        assertThat(ruleIds(representative)).isEmpty();
    }

    @Test
    void reverseChargeAndIntraCommunitySupplyNeedTheBuyer() {
        assertThat(ruleIds(of(VatCategory.REVERSE_CHARGE, "0").buyer(BUYER_WITHOUT_IDS).build()))
                .containsExactly("BR-AE-02", "BR-AE-03", "BR-AE-04");
        assertThat(ruleIds(of(VatCategory.REVERSE_CHARGE, "0").buyer(BUYER_WITHOUT_IDS.toBuilder()
                .legalRegistrationIdentifier(Identifier.of("RCS 1")).build()).build())).isEmpty();
        // An empty identifier is not written, and one of white space only counts as missing.
        for (String blank : new String[] {"", " "}) {
            assertThat(ruleIds(of(VatCategory.REVERSE_CHARGE, "0").buyer(BUYER_WITHOUT_IDS.toBuilder()
                    .legalRegistrationIdentifier(Identifier.of(blank, "0002")).build()).build()))
                    .containsExactly("BR-AE-02", "BR-AE-03", "BR-AE-04");
        }
        assertThat(ruleIds(of(VatCategory.INTRA_COMMUNITY_SUPPLY, "0").buyer(BUYER_WITHOUT_IDS.toBuilder()
                .legalRegistrationIdentifier(Identifier.of("RCS 1")).build()).build()))
                .containsExactly("BR-IC-02", "BR-IC-03", "BR-IC-04");
        Seller taxRegistrationOnly = SELLER_WITHOUT_VAT.toBuilder().taxRegistrationIdentifier("12/345/67890").build();
        assertThat(ruleIds(of(VatCategory.EXPORT, "0").seller(taxRegistrationOnly).build()))
                .containsExactly("BR-G-02", "BR-G-03", "BR-G-04");
    }

    @Test
    void notSubjectToVatForbidsVatIdentifiers() {
        Invoice invoice = of(VatCategory.NOT_SUBJECT_TO_VAT, null).buyer(header().build().buyer()).build();

        assertThat(ruleIds(invoice)).containsExactly("BR-O-02", "BR-O-03", "BR-O-04");
        assertThat(RULES.check(invoice).issuesOf("BR-O-02").get(0).message()).contains("must not give");
    }

    @Test
    void ratesOfLinesAllowancesAndCharges() {
        Invoice standardAtZero = of(VatCategory.STANDARD_RATE, "0").build();
        assertThat(ruleIds(standardAtZero)).contains("BR-S-05", "BR-S-06", "BR-S-07");
        assertThat(RULES.check(standardAtZero).issuesOf("BR-S-06").get(0).path()).isEqualTo("BG-20[1]/BT-96");

        assertThat(ruleIds(of(VatCategory.EXEMPT, "5").build())).contains("BR-E-05", "BR-E-06", "BR-E-07");
        assertThat(ruleIds(of(VatCategory.ZERO_RATED, null).build())).contains("BR-Z-05", "BR-Z-06", "BR-Z-07");
        assertThat(ruleIds(of(VatCategory.NOT_SUBJECT_TO_VAT, "0").build()))
                .contains("BR-O-05", "BR-O-06", "BR-O-07");
        assertThat(ruleIds(of(VatCategory.CEUTA_MELILLA, null).build())).contains("BR-IG-05", "BR-IG-06", "BR-IG-07");
        Invoice igicAtZero = of(VatCategory.CANARY_ISLANDS, "0").build();
        assertThat(ruleIds(igicAtZero)).containsExactly("BR-IP-05");
        assertThat(ruleIds(of(VatCategory.STANDARD_RATE, null).build())).contains("BR-S-05", "BR-48");
    }

    @Test
    void taxableAmountOfEachBreakdown() {
        Invoice standard = of(VatCategory.STANDARD_RATE, "19").build();
        VatBreakdown breakdown = standard.vatBreakdowns().get(0);
        assertThat(ruleIds(replace(standard, breakdown.toBuilder().taxableAmount(Amount.of("95.99")).build())))
                .doesNotContain("BR-S-08");
        assertThat(ruleIds(replace(standard, breakdown.toBuilder().taxableAmount(Amount.of("96")).build())))
                .contains("BR-S-08");
        Invoice otherRate = replace(standard, breakdown.toBuilder().rate(Percentage.of("7")).build());
        assertThat(ruleIds(otherRate)).contains("BR-S-08");

        Invoice exempt = of(VatCategory.EXEMPT, "0").build();
        VatBreakdown exemptBreakdown = exempt.vatBreakdowns().get(0);
        Invoice off = replace(exempt, exemptBreakdown.toBuilder().taxableAmount(Amount.of("95.01")).build());
        assertThat(ruleIds(off)).contains("BR-E-08");
        assertThat(RULES.check(off).issuesOf("BR-E-08").get(0).message())
                .isEqualTo("The taxable amount 95.01 of the category 'exempt from VAT' must equal the line net "
                        + "amounts plus charges minus allowances of this category, which is 95.00.");
    }

    @Test
    void taxAmountOfEachBreakdown() {
        Invoice export = of(VatCategory.EXPORT, "0").build();
        VatBreakdown breakdown = export.vatBreakdowns().get(0);

        assertThat(ruleIds(replace(export, breakdown.toBuilder().taxAmount(Amount.of("0.01")).build())))
                .contains("BR-G-09");
        Invoice standard = of(VatCategory.STANDARD_RATE, "19").build();
        VatBreakdown noTaxable = standard.vatBreakdowns().get(0).toBuilder().taxableAmount(null).build();
        assertThat(ruleIds(replace(standard, noTaxable))).containsExactly("BR-45");
        VatBreakdown noTax = standard.vatBreakdowns().get(0).toBuilder().taxAmount(null).build();
        assertThat(ruleIds(replace(standard, noTax))).containsExactly("BR-46", "BR-CO-14");
    }

    @Test
    void exemptionReasons() {
        Invoice standard = of(VatCategory.STANDARD_RATE, "19").build();
        VatBreakdown withReason = standard.vatBreakdowns().get(0).toBuilder().exemptionReasonCode("VATEX-EU-79-C")
                .build();
        assertThat(ruleIds(replace(standard, withReason))).containsExactly("BR-S-10");

        Invoice exempt = of(VatCategory.EXEMPT, "0").build();
        VatBreakdown withoutReason = exempt.vatBreakdowns().get(0).toBuilder().exemptionReason(" ").build();
        assertThat(ruleIds(replace(exempt, withoutReason))).containsExactly("BR-E-10");
        VatBreakdown codeOnly = withoutReason.toBuilder().exemptionReasonCode("VATEX-EU-132").build();
        assertThat(ruleIds(replace(exempt, codeOnly))).isEmpty();
    }

    @Test
    void intraCommunitySupplyNeedsDeliveryDetails() {
        Invoice invoice = of(VatCategory.INTRA_COMMUNITY_SUPPLY, "0").delivery(null).build();
        assertThat(ruleIds(invoice)).containsExactly("BR-IC-11", "BR-IC-12");

        Invoice withPeriod = invoice.toBuilder().delivery(DeliveryInformation.builder()
                .invoicingPeriod(Period.of(null, LocalDate.of(2026, 11, 30)))
                .deliverToAddress(PostalAddress.builder().city("Lyon").build()).build()).build();
        assertThat(ruleIds(withPeriod)).containsExactly("BR-57", "BR-IC-12");
        Invoice emptyPeriod = invoice.toBuilder().delivery(DeliveryInformation.builder()
                .invoicingPeriod(Period.of(null, null)).build()).build();
        assertThat(ruleIds(emptyPeriod)).containsExactly("BR-CO-19", "BR-IC-11", "BR-IC-12");
    }

    @Test
    void notSubjectToVatExcludesOtherCategories() {
        Invoice.Builder builder = header()
                .seller(SELLER_WITHOUT_VAT.toBuilder().taxRegistrationIdentifier("12/345/67890").build())
                .buyer(BUYER_WITHOUT_IDS)
                .addLine(line("1", "1", "100", VatCategory.NOT_SUBJECT_TO_VAT, null))
                .addLine(line("2", "1", "100", VatCategory.ZERO_RATED, "0"))
                .addAllowance(documentLevel("1", VatCategory.ZERO_RATED, "0"))
                .addCharge(documentLevel("1", VatCategory.ZERO_RATED, "0"))
                .addVatBreakdown(VatBreakdown.builder().category(VatCategory.NOT_SUBJECT_TO_VAT).exemptionReason("Not "
                        + "subject to VAT").build());
        Invoice invoice = calculated(builder);

        ValidationResult result = RULES.check(invoice);

        assertThat(ruleIds(invoice)).containsExactly("BR-O-11", "BR-O-12", "BR-O-13", "BR-O-14");
        assertThat(result.issuesOf("BR-O-11").get(0).path()).isEqualTo("BG-23[2]/BT-118");
        assertThat(result.issuesOf("BR-O-12").get(0).path()).isEqualTo("BG-25[2]/BG-30/BT-151");
        assertThat(result.issuesOf("BR-O-14").get(0).path()).isEqualTo("BG-21[1]/BT-102");
    }

    @Test
    void theSplitPaymentCategoryHasOnlyItsOwnRules() {
        // Category B has no rules on breakdowns or exemption reasons, only BR-B-01 and BR-B-02; the
        // sample seller and buyer are German, so the invoice is not domestic Italian (BR-B-01).
        Invoice invoice = calculated(header().addLine(line("1", "1", "100", VatCategory.of("B"), "22")));

        assertThat(RULES.check(invoice).issues()).extracting(Issue::ruleId).containsExactly("BR-B-01");
    }

    /** Random invoices made by the calculator must pass every rule. */
    @Test
    void calculatedInvoicesPassEveryRule() {
        Random random = new Random(20261204L);
        String[][] categories = {
            {"S", "19"}, {"S", "7"}, {"S", "5.5"}, {"Z", "0"}, {"E", "0"}, {"AE", "0"}, {"K", "0"}, {"G", "0"},
            {"L", "7"}, {"L", "15"}, {"M", "4"}, {"M", "0"},
        };
        for (int run = 0; run < 300; run++) {
            Invoice.Builder builder = header().delivery(DELIVERY);
            List<VatCategory> used = new ArrayList<>();
            int lines = 1 + random.nextInt(8);
            for (int i = 0; i < lines; i++) {
                String[] category = categories[random.nextInt(categories.length)];
                String quantity = (random.nextInt(5) == 0 ? "-" : "") + (1 + random.nextInt(500)) + "."
                        + random.nextInt(1000);
                String price = random.nextInt(10_000) + "." + random.nextInt(10_000);
                builder.addLine(line(Integer.toString(i + 1), quantity, price, VatCategory.of(category[0]), category[1]));
                used.add(VatCategory.of(category[0]));
                if (random.nextInt(4) == 0) {
                    builder.addAllowance(documentLevel(random.nextInt(100) + "." + random.nextInt(100),
                            VatCategory.of(category[0]), category[1]));
                }
                if (random.nextInt(4) == 0) {
                    builder.addCharge(documentLevel(random.nextInt(100) + ".5", VatCategory.of(category[0]),
                            category[1]));
                }
            }
            for (VatCategory category : used) {
                if (isExempt(category)) {
                    builder.addVatBreakdown(VatBreakdown.builder().category(category).exemptionReason("Reason")
                            .build());
                }
            }
            Invoice invoice = calculated(builder);
            assertThat(RULES.check(invoice).issues()).as("run %d: %s", run, invoice).isEmpty();
        }
    }

    private static Invoice replace(Invoice invoice, VatBreakdown breakdown) {
        return invoice.toBuilder().vatBreakdowns(Collections.singletonList(breakdown)).build();
    }
}
