package eu.snaketech.faktur4j.core.rules;

import static eu.snaketech.faktur4j.core.TestInvoices.calculated;
import static eu.snaketech.faktur4j.core.TestInvoices.documentLevel;
import static eu.snaketech.faktur4j.core.TestInvoices.header;
import static eu.snaketech.faktur4j.core.TestInvoices.line;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import eu.snaketech.faktur4j.core.TestInvoices;
import eu.snaketech.faktur4j.core.model.DocumentTotals;
import eu.snaketech.faktur4j.core.model.Invoice;
import eu.snaketech.faktur4j.core.model.InvoiceLine;
import eu.snaketech.faktur4j.core.model.ItemAttribute;
import eu.snaketech.faktur4j.core.model.ItemInformation;
import eu.snaketech.faktur4j.core.model.LineSubtype;
import eu.snaketech.faktur4j.core.model.LineVatInformation;
import eu.snaketech.faktur4j.core.model.LogisticsServiceCharge;
import eu.snaketech.faktur4j.core.model.ProcessControl;
import eu.snaketech.faktur4j.core.model.Profile;
import eu.snaketech.faktur4j.core.model.Specification;
import eu.snaketech.faktur4j.core.model.Syntax;
import eu.snaketech.faktur4j.core.model.VatBreakdown;
import eu.snaketech.faktur4j.core.model.VatCategory;
import eu.snaketech.faktur4j.core.types.Amount;
import eu.snaketech.faktur4j.core.types.Percentage;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Set;
import java.util.TreeSet;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

/** The profiles of Factur-X and ZUGFeRD and the business rules of each. */
class ProfileRulesTest {

    private static final BusinessRules EXTENDED = BusinessRules.forProfile(Profile.EXTENDED);

    private static Set<String> ruleIds(BusinessRules rules, Invoice invoice) {
        Set<String> ids = new TreeSet<>();
        for (Issue issue : rules.check(invoice).issues()) {
            ids.add(issue.ruleId());
        }
        return ids;
    }

    private static Invoice.Builder extendedHeader() {
        return header().processControl(ProcessControl.of(Specification.FACTUR_X_EXTENDED))
                .paymentDueDate(LocalDate.of(2027, 1, 3));
    }

    @Test
    void profilesAreFoundByTheirIdentifiersAndTheAliasesOfZugferd20() {
        for (Profile profile : Profile.values()) {
            assertThat(Profile.forSpecification(profile.specificationIdentifier())).isEqualTo(profile);
            assertThat(Profile.forSpecification(" " + profile.specificationIdentifier() + " ")).isEqualTo(profile);
        }
        assertThat(Profile.forSpecification("urn:zugferd.de:2p0:minimum")).isEqualTo(Profile.MINIMUM);
        assertThat(Profile.forSpecification("urn:zugferd.de:2p0:basicwl")).isEqualTo(Profile.BASIC_WL);
        assertThat(Profile.forSpecification("urn:cen.eu:en16931:2017#compliant#urn:zugferd.de:2p0:basic"))
                .isEqualTo(Profile.BASIC);
        assertThat(Profile.forSpecification("urn:cen.eu:en16931:2017#conformant#urn:zugferd.de:2p0:extended"))
                .isEqualTo(Profile.EXTENDED);
        assertThat(Profile.forSpecification(Specification.XRECHNUNG_3_0 + "#conformant#urn:xeinkauf.de:kosit:"
                + "extension:xrechnung_3.0")).isEqualTo(Profile.XRECHNUNG);
        assertThat(Profile.forSpecification("urn:example:other")).isNull();
        assertThat(Profile.forSpecification(null)).isNull();
        assertThat(Profile.of(TestInvoices.valid())).isEqualTo(Profile.EN16931);
        assertThat(Profile.of(TestInvoices.valid().toBuilder().processControl(null).build())).isNull();
        assertThat(Profile.MINIMUM.isCompleteInvoice()).isFalse();
        assertThat(Profile.BASIC_WL.isCompleteInvoice()).isFalse();
        assertThat(Profile.BASIC.isCompleteInvoice()).isTrue();
    }

    @ParameterizedTest
    @EnumSource(Profile.class)
    void eachProfileHasItsRules(Profile profile) {
        BusinessRules rules = BusinessRules.forProfile(profile);

        assertThat(rules.profile()).isEqualTo(profile);
        assertThat(rules.checksCalculation()).isTrue();
        assertThat(rules.checksXRechnung()).isEqualTo(profile == Profile.XRECHNUNG);
        assertThat(BusinessRules.forProfile(profile)).isSameAs(rules);
        BusinessRules without = rules.withoutCalculationRules();
        assertThat(without.profile()).isEqualTo(profile);
        assertThat(without.checksCalculation()).isFalse();
        assertThat(without.toString()).endsWith(" without calculation rules]");
        Invoice invoice = TestInvoices.valid().toBuilder()
                .processControl(ProcessControl.of(profile.specificationIdentifier())).build();
        assertThat(BusinessRules.matching(invoice).profile()).isEqualTo(profile);
    }

    @Test
    void namesAndDefaults() {
        assertThat(BusinessRules.forProfile(Profile.BASIC_WL)).hasToString("BusinessRules[BASIC WL]");
        assertThat(BusinessRules.forProfile(Profile.EXTENDED)).hasToString("BusinessRules[EXTENDED]");
        assertThat(BusinessRules.en16931()).isSameAs(BusinessRules.forProfile(Profile.EN16931));
        assertThat(BusinessRules.xrechnung()).isSameAs(BusinessRules.forProfile(Profile.XRECHNUNG));
        Invoice unknown = TestInvoices.valid().toBuilder().processControl(ProcessControl.of("urn:x")).build();
        assertThat(BusinessRules.matching(unknown)).isSameAs(BusinessRules.en16931());
        assertThatThrownBy(() -> BusinessRules.forProfile(null)).isInstanceOf(NullPointerException.class);
    }

    @Test
    void minimumAndBasicWlDoNotNeedLines() {
        Invoice noLines = TestInvoices.valid().toBuilder().lines(new ArrayList<InvoiceLine>()).build();

        assertThat(ruleIds(BusinessRules.en16931(), noLines)).contains("BR-16");
        assertThat(ruleIds(BusinessRules.forProfile(Profile.MINIMUM), noLines)).doesNotContain("BR-16");
        assertThat(ruleIds(BusinessRules.forProfile(Profile.BASIC_WL), noLines)).doesNotContain("BR-16");
        assertThat(ruleIds(BusinessRules.forProfile(Profile.BASIC), noLines)).contains("BR-16");
    }

    @Test
    void extendedAcceptsACentPerAmountAndNamesItsOwnRules() {
        Invoice invoice = calculated(extendedHeader()
                .addLine(line("1", "1", "10", VatCategory.STANDARD_RATE, "19"))
                .addLine(line("2", "1", "10", VatCategory.STANDARD_RATE, "19")));
        DocumentTotals totals = invoice.totals();
        Invoice offByTwoCents = invoice.toBuilder().totals(totals.toBuilder()
                .sumOfLineNetAmounts(totals.sumOfLineNetAmounts().plus(Amount.of("0.02"))).build()).build();
        Invoice offByThreeCents = invoice.toBuilder().totals(totals.toBuilder()
                .sumOfLineNetAmounts(totals.sumOfLineNetAmounts().plus(Amount.of("0.03"))).build()).build();

        assertThat(ruleIds(EXTENDED, invoice)).isEmpty();
        assertThat(ruleIds(EXTENDED, offByTwoCents)).isEmpty();
        assertThat(ruleIds(BusinessRules.en16931(), offByTwoCents)).contains("BR-CO-10");
        assertThat(ruleIds(EXTENDED, offByThreeCents)).containsExactly("BR-FXEXT-CO-10");
        assertThat(EXTENDED.check(offByThreeCents).issues().get(0).message()).contains("give or take 0.02");
    }

    @Test
    void extendedNeedsADueDateOrPaymentTermsForAnAmountDue() {
        Invoice invoice = calculated(extendedHeader().paymentDueDate(null)
                .addLine(line("1", "1", "10", VatCategory.STANDARD_RATE, "19")));

        assertThat(ruleIds(EXTENDED, invoice)).containsExactly("BR-CO-25");
        assertThat(ruleIds(EXTENDED, invoice.toBuilder().paymentTerms("30 days").build())).isEmpty();
        assertThat(ruleIds(BusinessRules.en16931(), invoice)).isEmpty();
    }

    @Test
    void extendedCountsOnlyDetailLinesAndAddsLogisticsCharges() {
        Invoice invoice = calculated(extendedHeader()
                .addLine(InvoiceLine.builder().identifier("1").subtype(LineSubtype.GROUP)
                        .netAmount(Amount.of("100.00"))
                        .item(ItemInformation.builder().name("Group").build()).build())
                .addLine(line("1.1", "2", "50", VatCategory.STANDARD_RATE, "19").toBuilder()
                        .parentIdentifier("1").subtype(LineSubtype.DETAIL).build())
                .addLine(InvoiceLine.builder().identifier("1.2").parentIdentifier("1")
                        .subtype(LineSubtype.INFORMATION).netAmount(Amount.of("99.00"))
                        .item(ItemInformation.builder().name("Note").build()).build())
                .addLogisticsServiceCharge(LogisticsServiceCharge.of("Freight", Amount.of("10.00"),
                        VatCategory.STANDARD_RATE, Percentage.of("19"))));

        assertThat(invoice.totals().sumOfLineNetAmounts()).isEqualTo(Amount.of("100.00"));
        assertThat(invoice.totals().sumOfCharges()).isEqualTo(Amount.of("10.00"));
        assertThat(invoice.totals().totalWithoutVat()).isEqualTo(Amount.of("110.00"));
        assertThat(invoice.vatBreakdowns()).hasSize(1);
        assertThat(invoice.vatBreakdowns().get(0).taxableAmount()).isEqualTo(Amount.of("110.00"));
        assertThat(invoice.vatBreakdowns().get(0).taxAmount()).isEqualTo(Amount.of("20.90"));
        // Group and information lines need no quantity, price or VAT category in EXTENDED.
        assertThat(ruleIds(EXTENDED, invoice)).isEmpty();
        // EN16931 knows neither: the group line breaks the line rules and the totals no longer add up.
        assertThat(ruleIds(BusinessRules.en16931(), invoice)).contains("BR-22", "BR-CO-10", "BR-CO-12", "PROFILE-01");
    }

    @Test
    void otherProfilesReportTheTermsOfExtended() {
        LogisticsServiceCharge freight = LogisticsServiceCharge.of("Freight", Amount.of("10.00"),
                VatCategory.STANDARD_RATE, Percentage.of("19"));
        Invoice subLine = calculated(header()
                .addLine(line("1", "2", "50", VatCategory.STANDARD_RATE, "19").toBuilder()
                        .subtype(LineSubtype.DETAIL).build()));
        Invoice logistics = calculated(header()
                .addLine(line("1", "2", "50", VatCategory.STANDARD_RATE, "19"))
                .addLogisticsServiceCharge(freight));

        for (Profile profile : new Profile[] {Profile.BASIC, Profile.EN16931, Profile.XRECHNUNG}) {
            assertThat(ruleIds(BusinessRules.forProfile(profile), subLine)).as(profile.name()).contains("PROFILE-01");
            assertThat(ruleIds(BusinessRules.forProfile(profile), logistics)).as(profile.name())
                    .contains("PROFILE-01");
        }
        Issue issue = BusinessRules.forProfile(Profile.BASIC).check(subLine).errors().stream()
                .filter(found -> found.ruleId().equals("PROFILE-01")).findFirst().get();
        assertThat(issue.path()).isEqualTo("BT-24");
        assertThat(issue.message()).isEqualTo("The invoice uses sub-lines (BT-X-8, BT-X-304) or logistics "
                + "service charges (BT-X-271 to BT-X-274), which only the profile EXTENDED has, but it is checked "
                + "as BASIC. Give it the specification identifier of EXTENDED (BT-24).");
        // BASIC WL has no lines but charges; MINIMUM has neither.
        assertThat(ruleIds(BusinessRules.forProfile(Profile.BASIC_WL), subLine)).doesNotContain("PROFILE-01");
        assertThat(ruleIds(BusinessRules.forProfile(Profile.BASIC_WL), logistics)).contains("PROFILE-01");
        assertThat(ruleIds(BusinessRules.forProfile(Profile.MINIMUM), logistics)).doesNotContain("PROFILE-01");
        assertThat(ruleIds(EXTENDED, subLine)).doesNotContain("PROFILE-01");
        // The official XRechnung artefacts only warn about sub-lines (BR-DEX-15).
        assertThat(BusinessRules.xrechnung().check(subLine).warnings()).extracting(Issue::ruleId)
                .contains("PROFILE-01");
        assertThat(BusinessRules.xrechnung().check(subLine).errors()).extracting(Issue::ruleId)
                .doesNotContain("PROFILE-01");
    }

    @Test
    void extendedChecksTheTaxableAmountWithTheLogisticsCharges() {
        Invoice invoice = calculated(extendedHeader()
                .addLine(line("1", "1", "100", VatCategory.STANDARD_RATE, "19"))
                .addLogisticsServiceCharge(LogisticsServiceCharge.of("Freight", Amount.of("10.00"),
                        VatCategory.STANDARD_RATE, Percentage.of("19"))));
        VatBreakdown breakdown = invoice.vatBreakdowns().get(0);
        List<VatBreakdown> wrong = new ArrayList<>();
        wrong.add(breakdown.toBuilder().taxableAmount(Amount.of("100.00")).build());

        assertThat(ruleIds(EXTENDED, invoice.toBuilder().vatBreakdowns(wrong).build()))
                .contains("BR-FXEXT-S08b");
    }

    @Test
    void aLogisticsChargeAloneNeedsTheBreakdownOfItsCategory() {
        Invoice invoice = calculated(extendedHeader()
                .addLine(line("1", "1", "100", VatCategory.STANDARD_RATE, "19"))
                .addLogisticsServiceCharge(LogisticsServiceCharge.of("Freight", Amount.of("10.00"),
                        VatCategory.STANDARD_RATE, Percentage.of("7"))));
        List<VatBreakdown> nineteenOnly = new ArrayList<>();
        nineteenOnly.add(invoice.vatBreakdowns().get(0));
        Invoice withoutSeven = invoice.toBuilder().vatBreakdowns(nineteenOnly).build();

        assertThat(invoice.vatBreakdowns()).hasSize(2);
        assertThat(ruleIds(EXTENDED, invoice)).isEmpty();
        assertThat(ruleIds(EXTENDED, withoutSeven)).isNotEmpty();
    }

    @Test
    void aChargeTotalIsNotNeededForLogisticsChargesAlone() {
        Invoice invoice = calculated(extendedHeader()
                .addLine(line("1", "1", "100", VatCategory.STANDARD_RATE, "19"))
                .addLogisticsServiceCharge(LogisticsServiceCharge.of("Freight", Amount.of("10.00"),
                        VatCategory.STANDARD_RATE, Percentage.of("19"))));
        Invoice withoutSum = invoice.toBuilder().totals(invoice.totals().toBuilder().sumOfCharges(null).build())
                .build();
        Invoice withCharge = calculated(invoice.toBuilder().addCharge(documentLevel("5.00", VatCategory.STANDARD_RATE,
                "19")));
        Invoice withChargeWithoutSum = withCharge.toBuilder()
                .totals(withCharge.totals().toBuilder().sumOfCharges(null).build()).build();

        assertThat(ruleIds(EXTENDED, withoutSum)).isEmpty();
        assertThat(withCharge.totals().sumOfCharges()).isEqualTo(Amount.of("15.00"));
        assertThat(ruleIds(EXTENDED, withCharge)).isEmpty();
        assertThat(ruleIds(EXTENDED, withChargeWithoutSum)).contains("BR-FXEXT-CO-12");
    }

    @Test
    void subLinesNeedASubtypeAndAnExistingParent() {
        Invoice invoice = calculated(extendedHeader()
                .addLine(line("1", "1", "100", VatCategory.STANDARD_RATE, "19"))
                .addLine(line("2", "1", "100", VatCategory.STANDARD_RATE, "19").toBuilder()
                        .parentIdentifier("1").build())
                .addLine(line("3", "1", "100", VatCategory.STANDARD_RATE, "19").toBuilder()
                        .parentIdentifier("9").subtype(LineSubtype.DETAIL).build()));

        assertThat(ruleIds(EXTENDED, invoice)).containsExactly("BR-FXEXT-06", "BR-FXEXT-11");
        // EN16931 has no sub-lines: it only reports that they need EXTENDED.
        assertThat(ruleIds(BusinessRules.en16931(), invoice)).containsExactly("PROFILE-01");
    }

    @Test
    void aGroupLineSumsUpItsDetailAndGroupSubLines() {
        Invoice invoice = calculated(extendedHeader()
                .addLine(InvoiceLine.builder().identifier("1").subtype(LineSubtype.GROUP)
                        .netAmount(Amount.of("130.00")).item(ItemInformation.builder().name("Set").build()).build())
                .addLine(line("1.1", "1", "100", VatCategory.STANDARD_RATE, "19").toBuilder()
                        .parentIdentifier("1").subtype(LineSubtype.DETAIL).build())
                .addLine(InvoiceLine.builder().identifier("1.2").parentIdentifier("1").subtype(LineSubtype.GROUP)
                        .netAmount(Amount.of("30.00")).item(ItemInformation.builder().name("Part").build()).build())
                .addLine(line("1.2.1", "1", "30", VatCategory.STANDARD_RATE, "19").toBuilder()
                        .parentIdentifier("1.2").subtype(LineSubtype.DETAIL).build()));
        List<InvoiceLine> wrongSum = new ArrayList<>(invoice.lines());
        wrongSum.set(0, wrongSum.get(0).toBuilder().netAmount(Amount.of("131.00")).build());
        List<InvoiceLine> groupWithoutAmount = new ArrayList<>(invoice.lines());
        groupWithoutAmount.set(2, groupWithoutAmount.get(2).toBuilder().netAmount(null).build());

        assertThat(ruleIds(EXTENDED, invoice)).isEmpty();
        assertThat(ruleIds(EXTENDED, invoice.toBuilder().lines(wrongSum).build())).containsExactly("BR-FXEXT-08");
        assertThat(ruleIds(EXTENDED, invoice.toBuilder().lines(groupWithoutAmount).build()))
                .containsExactly("BR-FXEXT-08", "BR-FXEXT-12");
    }

    @Test
    void extendedNeedsTheVatTotalAndTheQuantityForTheUnit() {
        Invoice invoice = calculated(extendedHeader().addLine(line("1", "1", "10", VatCategory.STANDARD_RATE, "19")));
        Invoice noVatTotal = invoice.toBuilder().totals(invoice.totals().toBuilder().totalVat(null)
                .totalWithVat(invoice.totals().totalWithoutVat()).amountDueForPayment(invoice.totals()
                        .totalWithoutVat()).build()).build();
        Invoice noQuantity = invoice.toBuilder().lines(Collections.singletonList(
                invoice.lines().get(0).toBuilder().quantity(null).build())).build();

        assertThat(ruleIds(EXTENDED, noVatTotal)).contains("BR-FXEXT-CO-15");
        assertThat(ruleIds(BusinessRules.en16931(), noVatTotal)).doesNotContain("BR-CO-15");
        assertThat(ruleIds(EXTENDED, noQuantity)).containsExactly("BR-FXEXT-BR-22", "BR-FXEXT-BR-23");
        assertThat(ruleIds(BusinessRules.en16931(), noQuantity)).containsExactly("BR-22");
    }

    @Test
    void extendedChecksTheNameAndTheValueOfAnItemAttributeApart() {
        Invoice invoice = calculated(extendedHeader().addLine(line("1", "1", "10", VatCategory.STANDARD_RATE, "19")));
        InvoiceLine line = invoice.lines().get(0);
        Invoice noValue = invoice.toBuilder().lines(Collections.singletonList(line.toBuilder().item(line.item()
                .toBuilder().addAttribute(ItemAttribute.of("Farbe")).build()).build())).build();
        Invoice noName = invoice.toBuilder().lines(Collections.singletonList(line.toBuilder().item(line.item()
                .toBuilder().addAttribute(ItemAttribute.of(" ", "Blau")).build()).build())).build();

        assertThat(ruleIds(EXTENDED, noValue)).containsExactly("BR-FXEXT-BR-54-2");
        assertThat(ruleIds(EXTENDED, noName)).containsExactly("BR-FXEXT-BR-54-1");
        assertThat(ruleIds(BusinessRules.en16931(), noValue)).containsExactly("BR-54");
        assertThat(ruleIds(BusinessRules.en16931(), noName)).containsExactly("BR-54");
    }

    @Test
    void extendedMatchesBreakdownsByRateAndNeedsTheirRate() {
        Invoice invoice = calculated(extendedHeader()
                .addLine(line("1", "1", "100", VatCategory.EXEMPT, "0"))
                .addVatBreakdown(VatBreakdown.builder().category(VatCategory.EXEMPT).exemptionReason("Exempt").build()));
        List<VatBreakdown> withReason = new ArrayList<>();
        withReason.add(invoice.vatBreakdowns().get(0).toBuilder().exemptionReason("Exempt").build());
        // The line repeats the exemption reason of the breakdown, or the warning BR-FXEXT-E-08rev fires.
        List<InvoiceLine> lineWithReason = new ArrayList<>();
        lineWithReason.add(invoice.lines().get(0).toBuilder()
                .vat(invoice.lines().get(0).vat().withExemption("Exempt", null)).build());
        Invoice valid = invoice.toBuilder().vatBreakdowns(withReason).lines(lineWithReason).build();
        List<VatBreakdown> noRate = new ArrayList<>();
        noRate.add(withReason.get(0).toBuilder().rate(null).build());
        List<InvoiceLine> lineWithoutRate = new ArrayList<>();
        lineWithoutRate.add(invoice.lines().get(0).toBuilder()
                .vat(LineVatInformation.of(VatCategory.EXEMPT)).build());

        assertThat(ruleIds(EXTENDED, valid)).isEmpty();
        assertThat(ruleIds(EXTENDED, valid.toBuilder().vatBreakdowns(noRate).build())).contains("BR-FXEXT-E-08b");
        assertThat(ruleIds(EXTENDED, valid.toBuilder().lines(lineWithoutRate).build())).contains("BR-FXEXT-E-08b");
        assertThat(ruleIds(EXTENDED, valid.toBuilder().lines(invoice.lines()).build()))
                .containsExactly("BR-FXEXT-E-08rev");
    }

    @Test
    void theFacturXProfilesFollowTheCiiArtefactsInTheCategoryRules() {
        BusinessRules basic = BusinessRules.forProfile(Profile.BASIC);
        Invoice standard = calculated(header().processControl(ProcessControl.of(Specification.FACTUR_X_BASIC))
                .addLine(line("1", "1", "100", VatCategory.STANDARD_RATE, "19")));
        Invoice standardOffByCent = standard.toBuilder().vatBreakdowns(Collections.singletonList(
                standard.vatBreakdowns().get(0).toBuilder().taxableAmount(Amount.of("100.01"))
                        .taxAmount(Amount.of("19.00")).build())).build();
        Invoice exempt = calculated(header().processControl(ProcessControl.of(Specification.FACTUR_X_BASIC))
                .addLine(line("1", "1", "100", VatCategory.EXEMPT, "0")));
        exempt = exempt.toBuilder().vatBreakdowns(Collections.singletonList(exempt.vatBreakdowns().get(0)
                .toBuilder().exemptionReason("Exempt").build())).build();
        Invoice exemptOffByHalf = exempt.toBuilder().vatBreakdowns(Collections.singletonList(
                exempt.vatBreakdowns().get(0).toBuilder().taxableAmount(Amount.of("100.50")).build())).build();
        Invoice exemptOffByOneAndAHalf = exempt.toBuilder().vatBreakdowns(Collections.singletonList(
                exempt.vatBreakdowns().get(0).toBuilder().taxableAmount(Amount.of("101.50")).build())).build();
        List<VatBreakdown> unused = new ArrayList<>(standard.vatBreakdowns());
        unused.add(exempt.vatBreakdowns().get(0).toBuilder().taxableAmount(Amount.ZERO).build());

        assertThat(ruleIds(basic, standardOffByCent)).containsExactly("BR-S-08");
        assertThat(ruleIds(BusinessRules.en16931(), standardOffByCent)).isEmpty();
        assertThat(ruleIds(basic, exempt)).isEmpty();
        assertThat(ruleIds(basic, exemptOffByHalf)).doesNotContain("BR-E-08");
        assertThat(ruleIds(BusinessRules.en16931(), exemptOffByHalf)).contains("BR-E-08");
        assertThat(ruleIds(basic, exemptOffByOneAndAHalf)).contains("BR-E-08");
        assertThat(ruleIds(basic, standard.toBuilder().vatBreakdowns(unused).build())).contains("BR-E-01");
        assertThat(ruleIds(BusinessRules.en16931(), standard.toBuilder().vatBreakdowns(unused).build()))
                .doesNotContain("BR-E-01");
    }

    @Test
    void en16931AndXRechnungFollowTheCiiArtefactsForACiiInvoice() {
        Invoice standard = calculated(header().addLine(line("1", "1", "100", VatCategory.STANDARD_RATE, "19")));
        Invoice standardOffByCent = standard.toBuilder().vatBreakdowns(Collections.singletonList(
                standard.vatBreakdowns().get(0).toBuilder().taxableAmount(Amount.of("100.01"))
                        .taxAmount(Amount.of("19.00")).build())).build();
        Invoice exempt = calculated(header().addLine(line("1", "1", "100", VatCategory.EXEMPT, "0")));
        exempt = exempt.toBuilder().vatBreakdowns(Collections.singletonList(exempt.vatBreakdowns().get(0)
                .toBuilder().exemptionReason("Exempt").build())).build();
        Invoice exemptOffByHalf = exempt.toBuilder().vatBreakdowns(Collections.singletonList(
                exempt.vatBreakdowns().get(0).toBuilder().taxableAmount(Amount.of("100.50")).build())).build();
        List<VatBreakdown> unused = new ArrayList<>(standard.vatBreakdowns());
        unused.add(exempt.vatBreakdowns().get(0).toBuilder().taxableAmount(Amount.ZERO).build());
        Invoice withUnused = standard.toBuilder().vatBreakdowns(unused).build();

        for (BusinessRules rules : new BusinessRules[] {BusinessRules.en16931(), BusinessRules.xrechnung()}) {
            assertThat(rules.check(standardOffByCent, Syntax.CII).issuesOf("BR-S-08")).hasSize(1);
            assertThat(rules.check(standardOffByCent, Syntax.UBL).issuesOf("BR-S-08")).isEmpty();
            assertThat(rules.check(exemptOffByHalf, Syntax.CII).issuesOf("BR-E-08")).isEmpty();
            assertThat(rules.check(exemptOffByHalf, Syntax.UBL).issuesOf("BR-E-08")).hasSize(1);
            assertThat(rules.check(withUnused, Syntax.CII).issuesOf("BR-E-01")).hasSize(1);
            assertThat(rules.check(withUnused, Syntax.UBL).issuesOf("BR-E-01")).isEmpty();
            assertThat(rules.check(withUnused).issuesOf("BR-E-01")).isEmpty();
        }
    }
}
