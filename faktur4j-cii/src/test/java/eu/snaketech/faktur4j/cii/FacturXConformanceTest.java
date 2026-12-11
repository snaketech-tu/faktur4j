package eu.snaketech.faktur4j.cii;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import eu.snaketech.faktur4j.core.io.InvoiceFormatException;
import eu.snaketech.faktur4j.core.model.DocumentTotals;
import eu.snaketech.faktur4j.core.model.Invoice;
import eu.snaketech.faktur4j.core.model.InvoiceLine;
import eu.snaketech.faktur4j.core.model.LineAllowanceCharge;
import eu.snaketech.faktur4j.core.model.LogisticsServiceCharge;
import eu.snaketech.faktur4j.core.model.PrecedingInvoiceReference;
import eu.snaketech.faktur4j.core.model.Profile;
import eu.snaketech.faktur4j.core.model.VatCategory;
import eu.snaketech.faktur4j.core.rules.BusinessRules;
import eu.snaketech.faktur4j.core.samples.RuleCase;
import eu.snaketech.faktur4j.core.samples.RuleCases;
import eu.snaketech.faktur4j.core.samples.SampleInvoices;
import eu.snaketech.faktur4j.core.types.Amount;
import eu.snaketech.faktur4j.core.types.CurrencyCode;
import eu.snaketech.faktur4j.core.types.Percentage;
import java.io.ByteArrayInputStream;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import javax.xml.parsers.DocumentBuilderFactory;
import javax.xml.xpath.XPath;
import javax.xml.xpath.XPathConstants;
import javax.xml.xpath.XPathFactory;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.w3c.dom.Document;
import org.w3c.dom.Element;
import org.w3c.dom.NodeList;

/**
 * Writes every valid sample invoice in each Factur-X profile and checks the XML with the official
 * schema and Schematron of the profile (Factur-X 1.09.2), and reads it back.
 */
class FacturXConformanceTest {

    @ParameterizedTest
    @EnumSource(value = Profile.class, names = {"MINIMUM", "BASIC_WL", "BASIC", "EN16931", "EXTENDED"})
    void everySampleWrittenInAProfileMeetsItsSchemaAndSchematron(Profile profile) {
        CiiWriter writer = CiiWriter.create().profile(profile);
        for (Map.Entry<String, Invoice> sample : SampleInvoices.valid().entrySet()) {
            Invoice invoice = fitted(sample.getValue(), profile);
            assertThat(BusinessRules.forProfile(profile).check(invoice).errors()).as(sample.getKey()).isEmpty();

            byte[] xml = writer.toBytes(invoice);

            assertThat(FacturXValidator.errors(xml, profile)).as(sample.getKey()).isEmpty();
            Invoice read = CiiReader.create().read(xml);
            assertThat(Profile.of(read)).isEqualTo(profile);
            assertThat(BusinessRules.matching(read).check(read).errors()).as(sample.getKey()).isEmpty();
            if (profile == Profile.EN16931 || profile == Profile.EXTENDED) {
                assertThat(read.lines()).isEqualTo(invoice.lines());
                assertThat(read.toBuilder().processControl(invoice.processControl()).build()).isEqualTo(invoice);
            } else {
                assertThat(read.lines()).hasSize(profile == Profile.BASIC ? invoice.lines().size() : 0);
                assertThat(read.totals().totalWithVat()).isEqualTo(invoice.totals().totalWithVat());
            }
        }
    }

    /** What a sample needs to meet the rules of a profile that EN16931 does not have. */
    private static Invoice fitted(Invoice invoice, Profile profile) {
        Invoice.Builder builder = invoice.toBuilder();
        if (profile == Profile.EXTENDED && invoice.paymentDueDate() == null && invoice.paymentTerms() == null) {
            // BR-CO-25
            builder.paymentDueDate(invoice.issueDate().plusDays(30));
        }
        if ((profile == Profile.BASIC || profile == Profile.BASIC_WL) && invoice.totals().roundingAmount() != null) {
            // No rounding amount (BT-114) in these profiles.
            DocumentTotals totals = invoice.totals();
            builder.totals(totals.toBuilder().roundingAmount(null)
                    .amountDueForPayment(totals.amountDueForPayment().minus(totals.roundingAmount())).build());
        }
        return builder.build();
    }

    @ParameterizedTest
    @EnumSource(value = Profile.class, names = {"BASIC_WL", "BASIC", "EXTENDED"})
    void theFacturXProfilesHoldSeveralPrecedingInvoices(Profile profile) {
        Invoice invoice = fitted(SampleInvoices.correctedPrepaid(), profile);
        Invoice twice = invoice.toBuilder().precedingInvoices(Arrays.asList(invoice.precedingInvoices().get(0),
                PrecedingInvoiceReference.of("2026-0998"))).build();

        byte[] xml = CiiWriter.create().profile(profile).toBytes(twice);

        assertThat(FacturXValidator.errors(xml, profile)).isEmpty();
        assertThat(CiiReader.create().read(xml).precedingInvoices()).hasSize(2);
    }

    @Test
    void subLinesAndLogisticsChargesMeetTheExtendedSchemaAndSchematron() {
        Invoice invoice = SampleInvoices.extendedSubLines();
        assertThat(invoice.totals().sumOfLineNetAmounts()).isEqualTo(Amount.of("180.00"));
        assertThat(invoice.totals().sumOfCharges()).isEqualTo(Amount.of("12.50"));
        assertThat(BusinessRules.forProfile(Profile.EXTENDED).check(invoice).errors()).isEmpty();

        byte[] xml = CiiWriter.create().toBytes(invoice);

        assertThat(FacturXValidator.errors(xml, Profile.EXTENDED)).isEmpty();
        Invoice read = CiiReader.create().read(xml);
        assertThat(read).isEqualTo(invoice);
        assertThat(BusinessRules.matching(read).check(read).errors()).isEmpty();
    }

    @ParameterizedTest
    @EnumSource(value = Profile.class, names = {"BASIC_WL", "BASIC", "EN16931", "XRECHNUNG"})
    void subLinesAndLogisticsChargesNeedTheProfileExtended(Profile profile) {
        CiiWriter writer = CiiWriter.create().profile(profile);
        Invoice invoice = SampleInvoices.extendedSubLines();

        assertThatThrownBy(() -> writer.toBytes(invoice)).isInstanceOf(InvoiceFormatException.class)
                .hasMessageContaining("EXTENDED");
    }

    @Test
    void minimumAndBasicWlLeaveSubLinesOut() {
        Invoice withoutCharges = SampleInvoices.extendedSubLines().toBuilder()
                .logisticsServiceCharges(Collections.<LogisticsServiceCharge>emptyList()).build();

        for (Invoice invoice : Arrays.asList(SampleInvoices.extendedSubLines(), withoutCharges)) {
            byte[] xml = CiiWriter.create().profile(Profile.MINIMUM).toBytes(invoice);
            assertThat(FacturXValidator.errors(xml, Profile.MINIMUM)).isEmpty();
        }
        byte[] xml = CiiWriter.create().profile(Profile.BASIC_WL).toBytes(withoutCharges);
        assertThat(CiiReader.create().read(xml).lines()).isEmpty();
    }

    @Test
    void anElementWhoseContentTheProfileDoesNotAllowIsLeftOut() {
        Invoice standard = SampleInvoices.standard();
        Invoice invoice = standard.toBuilder()
                .seller(standard.seller().toBuilder().tradingName("Trading name").legalRegistrationIdentifier(null)
                        .build())
                .build();

        String xml = new String(CiiWriter.create().profile(Profile.MINIMUM).toBytes(invoice),
                java.nio.charset.StandardCharsets.UTF_8);

        // The trading name (BT-28) is not part of MINIMUM, and the seller has no legal registration.
        assertThat(xml).doesNotContain("SpecifiedLegalOrganization").contains("ApplicableHeaderTradeDelivery");
        assertThat(FacturXValidator.errors(xml.getBytes(java.nio.charset.StandardCharsets.UTF_8), Profile.MINIMUM))
                .isEmpty();
    }

    /**
     * The schemas of the small profiles share their types, so they allow elements that the
     * Schematron then reports as not used in the given context: the address and VAT identifier of
     * the buyer and the VAT total in the accounting currency in MINIMUM, the trading name of the
     * buyer in BASIC WL, the base amount and percentage of a line allowance or charge in BASIC.
     */
    @ParameterizedTest
    @EnumSource(value = Profile.class, names = {"MINIMUM", "BASIC_WL", "BASIC"})
    void whatTheSchematronMarksAsNotUsedIsLeftOut(Profile profile) {
        Invoice.Builder builder = SampleInvoices.header("2026-1201");
        Invoice standard = builder.build();
        InvoiceLine line = SampleInvoices.line("1", "2", "50.00", "H87", VatCategory.STANDARD_RATE, "19").toBuilder()
                .addAllowance(LineAllowanceCharge.builder().amount(Amount.of("10.00")).baseAmount(Amount.of("100.00"))
                        .percentage(Percentage.of("10")).reason("Rabatt").build())
                .addCharge(LineAllowanceCharge.builder().amount(Amount.of("5.00")).baseAmount(Amount.of("100.00"))
                        .percentage(Percentage.of("5")).reason("Verpackung").build())
                .build();
        Invoice calculated = SampleInvoices.calculated(builder
                .buyer(standard.buyer().toBuilder().tradingName("Beispielstadt").build())
                .vatAccountingCurrency(CurrencyCode.of("SEK"))
                .addLine(line));
        Invoice invoice = calculated.toBuilder().totals(calculated.totals().toBuilder()
                .totalVatInAccountingCurrency(Amount.of("199.50")).build()).build();
        assertThat(BusinessRules.forProfile(profile).check(invoice).errors()).isEmpty();

        byte[] xml = CiiWriter.create().profile(profile).toBytes(invoice);

        assertThat(FacturXValidator.errors(xml, profile)).isEmpty();
        Invoice read = CiiReader.create().read(xml);
        assertThat(read.totals().totalVat()).isEqualTo(invoice.totals().totalVat());
        assertThat(read.totals().totalWithVat()).isEqualTo(invoice.totals().totalWithVat());
        if (profile == Profile.MINIMUM) {
            assertThat(read.totals().totalVatInAccountingCurrency()).isNull();
            assertThat(read.buyer().postalAddress()).isNull();
            assertThat(read.buyer().vatIdentifier()).isNull();
        } else {
            assertThat(read.buyer().tradingName()).isNull();
            assertThat(read.totals().totalVatInAccountingCurrency())
                    .isEqualTo(invoice.totals().totalVatInAccountingCurrency());
        }
        if (profile == Profile.BASIC) {
            assertThat(read.lines()).allSatisfy(written -> {
                assertThat(written.allowances()).allSatisfy(allowance -> {
                    assertThat(allowance.baseAmount()).isNull();
                    assertThat(allowance.percentage()).isNull();
                });
                assertThat(written.charges()).allSatisfy(charge -> assertThat(charge.baseAmount()).isNull());
            });
        }
    }

    /**
     * BR-FXEXT-03: outside the seller, EXTENDED allows only VAT registrations (schemeID VA). The
     * parties it names besides the buyer, the tax representative and the payee are not part of the
     * model, and the writer gives every other party only its VAT identifier, so no invoice can break
     * the rule. This checks every invoice of the rule cases and every sample.
     */
    @Test
    void outsideTheSellerOnlyVatRegistrationsAreWritten() throws Exception {
        List<Invoice> invoices = new ArrayList<>(SampleInvoices.valid().values());
        invoices.add(SampleInvoices.everything());
        for (RuleCase rule : RuleCases.all()) {
            invoices.add(rule.passing());
            invoices.add(rule.violating());
        }
        XPath xpath = XPathFactory.newInstance().newXPath();
        int registrations = 0;
        for (Invoice invoice : invoices) {
            byte[] xml;
            try {
                xml = CiiWriter.create().profile(Profile.EXTENDED).toBytes(invoice);
            } catch (InvoiceFormatException e) {
                continue;
            }
            DocumentBuilderFactory factory = DocumentBuilderFactory.newInstance();
            Document document = factory.newDocumentBuilder().parse(new ByteArrayInputStream(xml));
            NodeList ids = (NodeList) xpath.evaluate("//*[local-name()='SpecifiedTaxRegistration']"
                    + "[not(ancestor::*[local-name()='SellerTradeParty'])]/*[local-name()='ID']", document,
                    XPathConstants.NODESET);
            for (int i = 0; i < ids.getLength(); i++) {
                assertThat(((Element) ids.item(i)).getAttribute("schemeID")).isEqualTo("VA");
                registrations++;
            }
        }
        assertThat(registrations).isPositive();
    }
}
