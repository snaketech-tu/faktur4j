package eu.snaketech.faktur4j.core.rules;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import eu.snaketech.faktur4j.core.calc.CalculationMode;
import eu.snaketech.faktur4j.core.model.AdditionalDocument;
import eu.snaketech.faktur4j.core.model.Attachment;
import eu.snaketech.faktur4j.core.model.Contact;
import eu.snaketech.faktur4j.core.model.CreditTransfer;
import eu.snaketech.faktur4j.core.model.DeliveryInformation;
import eu.snaketech.faktur4j.core.model.DirectDebit;
import eu.snaketech.faktur4j.core.model.DocumentAllowanceCharge;
import eu.snaketech.faktur4j.core.model.Invoice;
import eu.snaketech.faktur4j.core.model.InvoiceLine;
import eu.snaketech.faktur4j.core.model.MimeCode;
import eu.snaketech.faktur4j.core.model.PaymentCard;
import eu.snaketech.faktur4j.core.model.PaymentInstructions;
import eu.snaketech.faktur4j.core.model.Period;
import eu.snaketech.faktur4j.core.model.PostalAddress;
import eu.snaketech.faktur4j.core.model.Profile;
import eu.snaketech.faktur4j.core.model.ProcessControl;
import eu.snaketech.faktur4j.core.model.Seller;
import eu.snaketech.faktur4j.core.model.SellerTaxRepresentative;
import eu.snaketech.faktur4j.core.model.Specification;
import eu.snaketech.faktur4j.core.model.VatBreakdown;
import eu.snaketech.faktur4j.core.model.VatCategory;
import eu.snaketech.faktur4j.core.samples.SampleInvoices;
import eu.snaketech.faktur4j.core.types.Amount;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

class XRechnungRulesTest {

    private static final Invoice VALID = SampleInvoices.standard();

    /** The identifiers of the XRechnung rules that an invoice breaks; warnings end with "?". */
    private static List<String> broken(Invoice invoice) {
        Findings findings = new Findings();
        XRechnungRules.check(invoice, findings);
        List<String> result = new ArrayList<>();
        for (Issue issue : findings.result().issues()) {
            result.add(issue.ruleId() + (issue.severity() == Severity.WARNING ? "?" : ""));
        }
        return result;
    }

    private static PaymentInstructions.Builder payment(String code) {
        return PaymentInstructions.builder().paymentMeansTypeCode(code);
    }

    private static CreditTransfer transfer(String account) {
        return CreditTransfer.builder().accountIdentifier(account).build();
    }

    @Test
    void theSamplesAreValid() {
        for (Map.Entry<String, Invoice> sample : SampleInvoices.valid().entrySet()) {
            assertThat(BusinessRules.xrechnung().check(sample.getValue()).issues()).as(sample.getKey()).isEmpty();
        }
    }

    @Test
    void theDeliveryDateShouldBeTold() {
        InvoiceLine line = VALID.lines().get(0);
        Period november = Period.of(LocalDate.of(2026, 11, 1), LocalDate.of(2026, 11, 30));
        Invoice silent = VALID.toBuilder().delivery(null).build();
        assertThat(broken(silent)).containsExactly("BR-DE-TMP-32?");
        assertThat(BusinessRules.xrechnung().check(silent).isValid()).isTrue();
        assertThat(broken(VALID.toBuilder().delivery(DeliveryInformation.builder().deliverToPartyName("Lager")
                .build()).build())).containsExactly("BR-DE-TMP-32?");
        assertThat(broken(VALID.toBuilder().delivery(DeliveryInformation.builder().invoicingPeriod(november)
                .build()).build())).isEmpty();
        assertThat(broken(silent.toBuilder().lines(Arrays.asList(line.toBuilder().period(november).build()))
                .build())).isEmpty();
        assertThat(broken(silent.toBuilder().lines(Arrays.asList(line.toBuilder().period(november).build(), line))
                .build())).containsExactly("BR-DE-TMP-32?");
        assertThat(broken(silent.toBuilder().lines(Collections.<InvoiceLine>emptyList()).build()))
                .containsExactly("BR-DE-TMP-32?");
    }

    @Test
    void anyBuyerReferenceIsEnoughAndOnlyAnXRechnungNeedsOne() {
        Invoice xrechnung = VALID.toBuilder().processControl(ProcessControl.of(Specification.XRECHNUNG_3_0,
                Specification.PEPPOL_BILLING_PROCESS)).build();
        // BR-DE-15 asks for BT-10 only; it need not be a Leitweg-ID.
        assertThat(broken(xrechnung.toBuilder().buyerReference("PO 4711").build())).isEmpty();
        Invoice missing = xrechnung.toBuilder().buyerReference(null).build();
        List<Issue> issues = BusinessRules.matching(missing).check(missing).issues();
        assertThat(issues).extracting(Issue::ruleId).containsExactly("BR-DE-15");
        assertThat(issues.get(0).message()).contains("Any reference the buyer gave works");
        // A Factur-X or ZUGFeRD invoice of any other profile does not need one.
        for (Profile profile : Profile.values()) {
            if (profile == Profile.XRECHNUNG) {
                continue;
            }
            Invoice invoice = VALID.toBuilder().buyerReference(null)
                    .processControl(ProcessControl.of(profile.specificationIdentifier())).build();
            assertThat(BusinessRules.matching(invoice).checksXRechnung()).as(profile.name()).isFalse();
            assertThat(BusinessRules.matching(invoice).check(invoice).issues()).as(profile.name())
                    .extracting(Issue::ruleId).doesNotContain("BR-DE-15");
        }
        Invoice plain = VALID.toBuilder().buyerReference(null).processControl(null).build();
        assertThat(BusinessRules.matching(plain).check(plain).issues()).extracting(Issue::ruleId)
                .doesNotContain("BR-DE-15");
    }

    @Test
    void typeCodesAreComparedAfterNormalizeSpace() {
        assertThat(broken(VALID.toBuilder().typeCode(" 380 ").build())).isEmpty();
        assertThat(broken(VALID.toBuilder().typeCode(" 384\n").build())).containsExactly("BR-DE-26?");
    }

    @Test
    void theHeaderMustFollowXRechnung() {
        assertThat(broken(VALID.toBuilder().processControl(ProcessControl.of(Specification.EN16931,
                Specification.PEPPOL_BILLING_PROCESS)).build())).containsExactly("BR-DE-21?");
        assertThat(broken(VALID.toBuilder().processControl(null).build()))
                .containsExactly("BR-DE-21?", "PEPPOL-EN16931-R001");
        assertThat(broken(VALID.toBuilder().processControl(ProcessControl.of(Specification.XRECHNUNG_3_0_EXTENSION,
                Specification.PEPPOL_BILLING_PROCESS)).build())).isEmpty();
        assertThat(broken(VALID.toBuilder().buyerReference(" ").build())).containsExactly("BR-DE-15");
        assertThat(broken(VALID.toBuilder().typeCode("386").build())).containsExactly("BR-DE-17?");
        assertThat(broken(VALID.toBuilder().typeCode(null).build())).isEmpty();
        assertThat(broken(VALID.toBuilder().typeCode("384").build())).containsExactly("BR-DE-26?");
    }

    @Test
    void cashDiscountLinesMustHaveTheirForm() {
        String[] valid = {
            "30 Tage netto",
            "#SKONTO#TAGE=14#PROZENT=2.00#\n",
            "#SKONTO#TAGE=14#PROZENT=2.00#\r\n",
            "#SKONTO#TAGE=7#PROZENT=3.00#\n#SKONTO#TAGE=14#PROZENT=2.25#BASISBETRAG=-1000.00#\n30 Tage netto",
            "Zahlbar in 30 Tagen\n  #SKONTO#TAGE=14#PROZENT=2.00#  \nDanke",
            "#SKONTO#TAGE=14#PROZENT=2.00# \t\n",
            "Rabatt #1 gilt nicht",
            // XPath . matches no carriage return, so #a\rb# is no structured part after the cash discount.
            "#SKONTO#TAGE=14#PROZENT=2.00#\nfoo #a\rb# bar\n",
            "",
        };
        String[] broken = {
            "#SKONTO#TAGE=14#PROZENT=2.00#",
            "#SKONTO#TAGE=14#PROZENT=2.00# netto 30 Tage\n",
            "#SKONTO#TAGE=14#PROZENT=2#\n",
            "#SKONTO#TAGE=14#PROZENT=2,00#\n",
            "#SKONTO#TAGE=14#PROZENT=+2.00#\n",
            "#skonto#TAGE=14#PROZENT=2.00#\n",
            "#SKONTO#TAGE=14 #PROZENT=2.00#\n",
            "#SKONTO#PROZENT=2.00#TAGE=14#\n",
            "#SKONTO#TAGE=14#PROZENT=2.00#BASISBETRAG=100#\n",
            "#VERZUG#TAGE=14#PROZENT=2.00#\n",
            "#SKONTO#TAGE=14#PROZENT=2.00#\n#SKONTO#TAGE=30#PROZENT=1.00#",
            "#SKONTO#TAGE=14#PROZENT=2.00#\nSiehe #AGB# Abschnitt 3",
            "#\n",
        };
        for (String terms : valid) {
            assertThat(broken(VALID.toBuilder().paymentTerms(terms).build())).as(terms).isEmpty();
        }
        for (String terms : broken) {
            assertThat(broken(VALID.toBuilder().paymentTerms(terms).build())).as(terms).containsExactly("BR-DE-18");
        }
        assertThat(broken(VALID.toBuilder().paymentTerms(null).build())).isEmpty();
    }

    @Test
    void theSellerContactShouldHaveAUsableTelephoneNumberAndEmailAddress() {
        Seller seller = VALID.seller();
        for (String telephone : new String[] {"+49 30 1234567", "110", "a1b2c3", "(0) 1-2"}) {
            assertThat(XRechnungRules.hasTelephoneForm(telephone)).as(telephone).isTrue();
        }
        for (String telephone : new String[] {"12", "call me", "1 2 x", "\u0661\u0662\u0663"}) {
            assertThat(XRechnungRules.hasTelephoneForm(telephone)).as(telephone).isFalse();
        }
        for (String email : new String[] {"a@b.de", " billing@seller.example ", "first.last@mail.seller.example",
            "a+b@c-d.org", ".a.@b.de"}) {
            assertThat(XRechnungRules.hasEmailForm(email)).as(email).isTrue();
        }
        for (String email : new String[] {"seller.example", "a@b", "a@b@c.de", "a@.de", "a@b.", "a@b..de", "a b@c.de",
            "@b.de", "a@b.de c", "a@b .de"}) {
            assertThat(XRechnungRules.hasEmailForm(email)).as(email).isFalse();
        }
        assertThat(broken(VALID.toBuilder().seller(seller.toBuilder().contact(seller.contact().toBuilder()
                .telephone("12").email("nobody").build()).build()).build()))
                .containsExactly("BR-DE-27?", "BR-DE-28?");
        assertThat(broken(VALID.toBuilder().seller(seller.toBuilder().contact(seller.contact().toBuilder()
                .telephone(" ").email(null).build()).build()).build())).containsExactly("BR-DE-6", "BR-DE-7");
    }

    @Test
    void theSellerNeedsContactAndAddress() {
        Seller seller = VALID.seller();

        assertThat(broken(VALID.toBuilder().seller(seller.toBuilder().contact(null).build()).build()))
                .containsExactly("BR-DE-2");
        assertThat(broken(VALID.toBuilder().seller(seller.toBuilder().contact(Contact.builder().build()).build())
                .build())).containsExactly("BR-DE-5", "BR-DE-6", "BR-DE-7");
        assertThat(broken(VALID.toBuilder().seller(seller.toBuilder()
                .postalAddress(PostalAddress.builder().countryCode("DE").build()).build()).build()))
                .containsExactly("BR-DE-3", "BR-DE-4");
        assertThat(broken(VALID.toBuilder().seller(seller.toBuilder().postalAddress(null).build()).build()))
                .isEmpty();
        assertThat(broken(VALID.toBuilder().seller(null).build())).containsExactly("BR-DE-2", "BR-DE-16");
    }

    @Test
    void theSellerMustBeIdentifiedForTax() {
        Seller anonymous = VALID.seller().toBuilder().vatIdentifier(null).build();

        assertThat(broken(VALID.toBuilder().seller(anonymous).build())).containsExactly("BR-DE-16");
        assertThat(broken(VALID.toBuilder().seller(anonymous.toBuilder().taxRegistrationIdentifier("12/345").build())
                .build())).isEmpty();
        assertThat(broken(VALID.toBuilder().seller(anonymous)
                .sellerTaxRepresentative(SellerTaxRepresentative.builder().name("Rep").build()).build())).isEmpty();
        // Each place that can carry a VAT category counts.
        Invoice.Builder bare = VALID.toBuilder().seller(anonymous)
                .lines(java.util.Collections.<eu.snaketech.faktur4j.core.model.InvoiceLine>emptyList())
                .vatBreakdowns(java.util.Collections.<VatBreakdown>emptyList());
        DocumentAllowanceCharge taxed = DocumentAllowanceCharge.builder().amount(Amount.of("1"))
                .vatCategory(VatCategory.EXEMPT).build();
        DocumentAllowanceCharge untaxed = DocumentAllowanceCharge.builder().amount(Amount.of("1"))
                .vatCategory(VatCategory.NOT_SUBJECT_TO_VAT).build();
        assertThat(broken(bare.build())).isEmpty();
        assertThat(broken(bare.build().toBuilder().addAllowance(untaxed).addAllowance(taxed).build()))
                .containsExactly("BR-DE-16");
        assertThat(broken(bare.build().toBuilder().addCharge(untaxed).addCharge(taxed).build()))
                .containsExactly("BR-DE-16");
        assertThat(broken(bare.build().toBuilder().addLine(VALID.lines().get(0)).build()))
                .containsExactly("BR-DE-16");
        assertThat(broken(bare.build().toBuilder().addLine(VALID.lines().get(0).toBuilder().vat(null).build())
                .addAllowance(DocumentAllowanceCharge.builder().build()).build())).isEmpty();
        assertThat(broken(SampleInvoices.notSubjectToVat())).isEmpty();
    }

    @Test
    void buyerAndDeliveryAddressesNeedCityAndPostCode() {
        PostalAddress bare = PostalAddress.builder().countryCode("DE").build();

        assertThat(broken(VALID.toBuilder().buyer(VALID.buyer().toBuilder().postalAddress(bare).build()).build()))
                .containsExactly("BR-DE-8", "BR-DE-9");
        assertThat(broken(VALID.toBuilder().buyer(null).build())).isEmpty();
        assertThat(broken(VALID.toBuilder().buyer(VALID.buyer().toBuilder().postalAddress(null).build()).build()))
                .isEmpty();
        assertThat(broken(VALID.toBuilder().delivery(VALID.delivery().toBuilder().deliverToAddress(bare).build())
                .build())).containsExactly("BR-DE-10", "BR-DE-11");
        assertThat(broken(VALID.toBuilder().delivery(VALID.delivery().toBuilder().deliverToAddress(null).build())
                .build())).isEmpty();
    }

    @Test
    void thePaymentGroupMustMatchThePaymentMeansCode() {
        DirectDebit debit = DirectDebit.builder().mandateReference("M").creditorIdentifier("DE98ZZZ09999999999")
                .debitedAccountIdentifier("DE75512108001245126199").build();
        PaymentCard card = PaymentCard.of("5299004242");

        assertThat(broken(VALID.toBuilder().paymentInstructions(null).build())).containsExactly("BR-DE-1");
        assertThat(broken(VALID.toBuilder().paymentInstructions(payment("30").build()).build()))
                .containsExactly("BR-DE-23-a");
        assertThat(broken(VALID.toBuilder().paymentInstructions(payment("58")
                .addCreditTransfer(transfer("DE02120300000000202051")).paymentCard(card).build()).build()))
                .containsExactly("BR-DE-23-b");
        assertThat(broken(VALID.toBuilder().paymentInstructions(payment("30")
                .addCreditTransfer(transfer("12345")).directDebit(debit).build()).build()))
                .containsExactly("BR-DE-23-b");
        assertThat(broken(VALID.toBuilder().paymentInstructions(payment("48").build()).build()))
                .containsExactly("BR-DE-24-a");
        assertThat(broken(VALID.toBuilder().paymentInstructions(payment("54").paymentCard(card)
                .addCreditTransfer(transfer("12345")).build()).build())).containsExactly("BR-DE-24-b");
        assertThat(broken(VALID.toBuilder().paymentInstructions(payment("55").paymentCard(card)
                .directDebit(debit).build()).build())).containsExactly("BR-DE-24-b");
        assertThat(broken(VALID.toBuilder().paymentInstructions(payment("59").build()).build()))
                .containsExactly("BR-DE-25-a", "PEPPOL-EN16931-R061");
        assertThat(broken(VALID.toBuilder().paymentInstructions(payment("59").directDebit(debit)
                .addCreditTransfer(transfer("12345")).build()).build())).containsExactly("BR-DE-25-b");
        assertThat(broken(VALID.toBuilder().paymentInstructions(payment("59").directDebit(debit).paymentCard(card)
                .build()).build())).containsExactly("BR-DE-25-b");
        assertThat(broken(VALID.toBuilder().paymentInstructions(payment("10").build()).build())).isEmpty();
        assertThat(broken(VALID.toBuilder().paymentInstructions(payment(null).build()).build())).isEmpty();
        // The official rules compare the code after normalize-space.
        assertThat(broken(VALID.toBuilder().paymentInstructions(payment(" 30 ").build()).build()))
                .containsExactly("BR-DE-23-a");
        assertThat(broken(VALID.toBuilder().paymentInstructions(payment("58\n")
                .addCreditTransfer(transfer("DE02120300000000202052")).build()).build())).containsExactly("BR-DE-19?");
        assertThat(broken(VALID.toBuilder().paymentInstructions(payment(" 59").build()).build()))
                .containsExactly("BR-DE-25-a", "PEPPOL-EN16931-R061");
    }

    @Test
    void directDebitNeedsCreditorAndAccount() {
        assertThat(broken(VALID.toBuilder().paymentInstructions(payment("59")
                .directDebit(DirectDebit.builder().mandateReference("M").build()).build()).build()))
                .containsExactly("BR-DE-30", "BR-DE-31");
        assertThat(broken(VALID.toBuilder().paymentInstructions(payment("59")
                .directDebit(DirectDebit.builder().mandateReference("M").creditorIdentifier("C")
                        .debitedAccountIdentifier("12345").build())
                .build()).build())).containsExactly("BR-DE-20?");
        assertThat(broken(VALID.toBuilder().paymentInstructions(payment("49")
                .directDebit(DirectDebit.builder().mandateReference("M").creditorIdentifier("C")
                        .debitedAccountIdentifier("12345").build())
                .build()).build())).isEmpty();
    }

    @Test
    void sepaCreditTransfersShouldUseAnIban() {
        assertThat(broken(VALID.toBuilder().paymentInstructions(payment("58")
                .addCreditTransfer(transfer("DE02 1203 0000 0000 2020 51"))
                .addCreditTransfer(transfer("DE02120300000000202052"))
                .addCreditTransfer(CreditTransfer.builder().accountName("no account").build())
                .build()).build())).containsExactly("BR-DE-19?");
        assertThat(broken(VALID.toBuilder().paymentInstructions(payment("30")
                .addCreditTransfer(transfer("12345")).build()).build())).isEmpty();
    }

    @Test
    void recognisesIbans() {
        assertThat(XRechnungRules.isIban("DE02120300000000202051")).isTrue();
        assertThat(XRechnungRules.isIban("DE02 1203\t0000 0000\n2020 51")).isTrue();
        assertThat(XRechnungRules.isIban("GB82WEST12345698765432")).isTrue();
        // As in the official function xr:checkIBAN: the country code must be in capitals, and a small
        // letter counts differently from the capital one in the check digits.
        assertThat(XRechnungRules.isIban("de02 1203 0000 0000 2020 51")).isFalse();
        assertThat(XRechnungRules.isIban("GB82west12345698765432")).isFalse();
        // The length of each country is not checked; the check digits of this short one hold.
        assertThat(XRechnungRules.isIban("DE861234")).isTrue();
        assertThat(XRechnungRules.isIban("DE02120300000000202052")).isFalse();
        assertThat(XRechnungRules.isIban("DE0212030000")).isFalse();
        assertThat(XRechnungRules.isIban("1234567890123456")).isFalse();
        assertThat(XRechnungRules.isIban("DE02-1203-0000-0000-2020-51")).isFalse();
    }

    @Test
    void breakdownsNeedARateAndAttachmentsTheirOwnNames() {
        assertThat(broken(VALID.toBuilder().addVatBreakdown(VatBreakdown.builder()
                .category(VatCategory.NOT_SUBJECT_TO_VAT).build()).build())).containsExactly("BR-DE-14");
        Attachment first = Attachment.of(new byte[1], MimeCode.PDF, "Anlage.pdf");
        Attachment second = Attachment.of(new byte[2], MimeCode.PDF, "Anlage.pdf");
        Attachment otherCase = Attachment.of(new byte[2], MimeCode.PDF, "anlage.PDF");
        Attachment unnamed = Attachment.of(new byte[3], MimeCode.PDF, null);
        Invoice.Builder documents = VALID.toBuilder()
                .addAdditionalDocument(AdditionalDocument.builder().reference("1").attachment(first).build())
                .addAdditionalDocument(AdditionalDocument.builder().reference("2").build())
                .addAdditionalDocument(AdditionalDocument.builder().reference("3").attachment(unnamed).build())
                .addAdditionalDocument(AdditionalDocument.builder().reference("4").attachment(unnamed).build())
                .addAdditionalDocument(AdditionalDocument.builder().reference("5").attachment(otherCase).build());
        // The official rule compares the names as they are: another case is another name.
        assertThat(broken(documents.build())).isEmpty();
        assertThat(broken(documents.addAdditionalDocument(AdditionalDocument.builder().reference("6")
                .attachment(second).build()).build())).containsExactly("BR-DE-22");
    }

    @Test
    void theRuleSetsDifferAsDocumented() {
        Invoice en16931 = VALID.toBuilder().processControl(ProcessControl.of(Specification.EN16931,
                Specification.PEPPOL_BILLING_PROCESS)).build();

        assertThat(BusinessRules.xrechnung().checksXRechnung()).isTrue();
        assertThat(BusinessRules.en16931().checksXRechnung()).isFalse();
        assertThat(BusinessRules.matching(VALID)).isSameAs(BusinessRules.xrechnung());
        assertThat(BusinessRules.matching(en16931)).isSameAs(BusinessRules.en16931());
        assertThat(BusinessRules.matching(Invoice.builder().build())).isSameAs(BusinessRules.en16931());
        assertThatThrownBy(() -> BusinessRules.matching(null)).isInstanceOf(NullPointerException.class);
        assertThat(BusinessRules.en16931().check(en16931).issues()).isEmpty();
        assertThat(BusinessRules.xrechnung().check(en16931).issuesOf("BR-DE-21")).hasSize(1);
        assertThat(BusinessRules.xrechnung().check(en16931).warnings()).hasSize(1);
        assertThat(BusinessRules.xrechnung().check(en16931).isValid()).isTrue();

        BusinessRules trusting = BusinessRules.xrechnung().withoutCalculationRules();
        assertThat(trusting.checksXRechnung()).isTrue();
        assertThat(trusting.checksCalculation()).isFalse();
        assertThat(trusting.withoutCalculationRules()).isSameAs(trusting);
        assertThat(BusinessRules.en16931().withoutCalculationRules())
                .isSameAs(BusinessRules.forMode(CalculationMode.TRUST));
        assertThat(BusinessRules.xrechnung()).hasToString("BusinessRules[XRechnung]");
        assertThat(trusting).hasToString("BusinessRules[XRechnung without calculation rules]");
        assertThat(BusinessRules.en16931()).hasToString("BusinessRules[EN16931]");
    }

    @Test
    void recognisesXRechnungSpecifications() {
        assertThat(Specification.isXRechnung(Specification.XRECHNUNG_3_0)).isTrue();
        assertThat(Specification.isXRechnung(Specification.XRECHNUNG_3_0_EXTENSION)).isTrue();
        assertThat(Specification.isXRechnung("urn:cen.eu:en16931:2017#compliant#urn:xeinkauf.de:kosit:xrechnung_4.0"))
                .isTrue();
        assertThat(Specification.isXRechnung(Specification.EN16931)).isFalse();
        assertThat(Specification.isXRechnung(Specification.PEPPOL_BIS_BILLING_3)).isFalse();
        assertThat(Specification.isXRechnung(null)).isFalse();
    }
}
