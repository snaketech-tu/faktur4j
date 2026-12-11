package eu.snaketech.faktur4j.core.rules;

import static org.assertj.core.api.Assertions.assertThat;

import eu.snaketech.faktur4j.core.model.AdditionalDocument;
import eu.snaketech.faktur4j.core.model.Attachment;
import eu.snaketech.faktur4j.core.model.Buyer;
import eu.snaketech.faktur4j.core.model.DeliveryInformation;
import eu.snaketech.faktur4j.core.model.DocumentAllowanceCharge;
import eu.snaketech.faktur4j.core.model.ElectronicAddress;
import eu.snaketech.faktur4j.core.model.Identifier;
import eu.snaketech.faktur4j.core.model.Invoice;
import eu.snaketech.faktur4j.core.model.InvoiceLine;
import eu.snaketech.faktur4j.core.model.InvoiceNote;
import eu.snaketech.faktur4j.core.model.ItemClassification;
import eu.snaketech.faktur4j.core.model.ItemInformation;
import eu.snaketech.faktur4j.core.model.LineAllowanceCharge;
import eu.snaketech.faktur4j.core.model.LineVatInformation;
import eu.snaketech.faktur4j.core.model.LogisticsServiceCharge;
import eu.snaketech.faktur4j.core.model.MimeCode;
import eu.snaketech.faktur4j.core.model.Payee;
import eu.snaketech.faktur4j.core.model.PaymentInstructions;
import eu.snaketech.faktur4j.core.model.PostalAddress;
import eu.snaketech.faktur4j.core.model.PriceDetails;
import eu.snaketech.faktur4j.core.model.Seller;
import eu.snaketech.faktur4j.core.model.SellerTaxRepresentative;
import eu.snaketech.faktur4j.core.model.VatBreakdown;
import eu.snaketech.faktur4j.core.model.VatCategory;
import eu.snaketech.faktur4j.core.samples.SampleInvoices;
import eu.snaketech.faktur4j.core.types.Amount;
import eu.snaketech.faktur4j.core.types.CurrencyCode;
import eu.snaketech.faktur4j.core.types.Percentage;
import eu.snaketech.faktur4j.core.types.Quantity;
import eu.snaketech.faktur4j.core.types.UnitPrice;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

class CodeListRulesTest {

    private static List<String> codeListIssues(Invoice invoice) {
        return codeListIssues(invoice, false);
    }

    private static List<String> codeListIssues(Invoice invoice, boolean extended) {
        Findings findings = new Findings();
        CodeListRules.check(invoice, findings, true, extended);
        List<String> result = new ArrayList<>();
        for (Issue issue : findings.result().issues()) {
            result.add(issue.ruleId() + " " + issue.path());
        }
        return result;
    }

    @Test
    void theSamplesUseOnlyListedCodes() {
        for (Map.Entry<String, Invoice> sample : SampleInvoices.valid().entrySet()) {
            assertThat(codeListIssues(sample.getValue())).as(sample.getKey()).isEmpty();
        }
        assertThat(codeListIssues(SampleInvoices.everything())).isEmpty();
        assertThat(codeListIssues(SampleInvoices.everything(), true)).isEmpty();
        assertThat(codeListIssues(SampleInvoices.extendedSubLines(), true)).isEmpty();
        assertThat(codeListIssues(Invoice.builder().build())).isEmpty();
    }

    @Test
    void extendedChecksTheCodesOfItsOwnTerms() {
        Invoice invoice = Invoice.builder()
                .addLine(InvoiceLine.builder().vat(LineVatInformation.of(VatCategory.EXEMPT, Percentage.of("0"))
                        .withExemption("Exempt", "VATEX-QQ")).build())
                .addLine(InvoiceLine.builder().vat(LineVatInformation.of(VatCategory.EXEMPT, Percentage.of("0")))
                        .build())
                .addLine(InvoiceLine.builder().build())
                .addAllowance(DocumentAllowanceCharge.builder().vatExemptionReasonCode("VATEX-QQ").build())
                .addCharge(DocumentAllowanceCharge.builder().vatExemptionReasonCode("VATEX-EU-79-C").build())
                .addCharge(DocumentAllowanceCharge.builder().vatExemptionReasonCode("VATEX-QQ").build())
                .addLogisticsServiceCharge(LogisticsServiceCharge.of("Fracht", Amount.of("5.00"),
                        VatCategory.of("XX"), null).withVatExemption("Exempt", "VATEX-QQ"))
                .addLogisticsServiceCharge(LogisticsServiceCharge.of("Verpackung", Amount.of("1.00"),
                        VatCategory.EXEMPT, Percentage.of("0")).withVatExemption("Exempt", "VATEX-EU-79-C"))
                .build();

        assertThat(codeListIssues(invoice, true)).containsExactly(
                "BR-CL-22 BG-25[1]/BG-30/BT-X-97",
                "BR-CL-22 BG-20[1]/BT-174",
                "BR-CL-22 BG-21[2]/BT-176",
                "BR-CL-17 BG-X-42[1]/BT-X-273",
                "BR-CL-22 BG-X-42[1]/BT-X-592");
        // The other profiles have none of these terms; the writers leave them out.
        assertThat(codeListIssues(invoice, false)).isEmpty();
    }

    @Test
    void everyCodeIsCheckedAgainstItsList() {
        PostalAddress nowhere = PostalAddress.builder().countryCode("XX").build();
        DocumentAllowanceCharge documentLevel = DocumentAllowanceCharge.builder()
                .vatCategory(VatCategory.of("?")).reasonCode("nope").build();
        LineAllowanceCharge lineLevel = LineAllowanceCharge.builder().reasonCode("nope").build();
        Invoice invoice = Invoice.builder()
                .typeCode("999")
                .currency(CurrencyCode.of("XXA"))
                .vatAccountingCurrency(CurrencyCode.of("QQQ"))
                .invoicedObjectIdentifier(Identifier.of("1", "???"))
                .addNote(InvoiceNote.of("text", "???"))
                .addNote(InvoiceNote.of("text"))
                .seller(Seller.builder()
                        .addIdentifier(Identifier.of("1"))
                        .addIdentifier(Identifier.of("1", "9999"))
                        .addIdentifier(Identifier.of("DE98ZZZ09999999999", "SEPA"))
                        .legalRegistrationIdentifier(Identifier.of("1", "9999"))
                        .electronicAddress(ElectronicAddress.of("x", "nope"))
                        .postalAddress(nowhere)
                        .build())
                .buyer(Buyer.builder()
                        .identifier(Identifier.of("1", "9999"))
                        .legalRegistrationIdentifier(Identifier.of("1", "9999"))
                        .electronicAddress(ElectronicAddress.of("x", "nope"))
                        .postalAddress(nowhere)
                        .build())
                .payee(Payee.builder()
                        .identifier(Identifier.of("1", "9999"))
                        .legalRegistrationIdentifier(Identifier.of("1", "9999"))
                        .build())
                .sellerTaxRepresentative(SellerTaxRepresentative.builder().postalAddress(nowhere).build())
                .delivery(DeliveryInformation.builder()
                        .deliverToLocationIdentifier(Identifier.of("1", "9999"))
                        .deliverToAddress(nowhere)
                        .build())
                .paymentInstructions(PaymentInstructions.builder().paymentMeansTypeCode("XYZ").build())
                .addAllowance(documentLevel)
                .addCharge(documentLevel)
                .addVatBreakdown(VatBreakdown.builder().category(VatCategory.of("?"))
                        .exemptionReasonCode("VATEX-NOPE").build())
                .addAdditionalDocument(AdditionalDocument.builder()
                        .attachment(Attachment.of(new byte[1], MimeCode.of("text/html"), "a.html")).build())
                .addAdditionalDocument(AdditionalDocument.builder()
                        .attachment(Attachment.of(new byte[1], null, "b")).build())
                .addAdditionalDocument(AdditionalDocument.builder().reference("no attachment").build())
                .addLine(InvoiceLine.builder()
                        .objectIdentifier(Identifier.of("1", "???"))
                        .quantity(Quantity.ONE)
                        .unitCode("nope")
                        .price(PriceDetails.builder().netPrice(UnitPrice.of("1")).baseQuantityUnitCode("nope")
                                .build())
                        .vat(LineVatInformation.of(VatCategory.of("?")))
                        .addAllowance(lineLevel)
                        .addCharge(lineLevel)
                        .item(ItemInformation.builder()
                                .standardIdentifier(Identifier.of("1", "9999"))
                                .addClassification(ItemClassification.of("1", "???"))
                                .addClassification(ItemClassification.of("1"))
                                .originCountry("XX")
                                .build())
                        .build())
                .addLine(InvoiceLine.builder().netAmount(Amount.ZERO).build())
                .build();

        assertThat(codeListIssues(invoice)).containsExactlyInAnyOrder(
                "BR-CL-01 BT-3",
                "BR-CL-04 BT-5",
                "BR-CL-05 BT-6",
                "BR-CL-07 BT-18-1",
                "BR-CL-08 BG-1[1]/BT-21",
                "BR-CL-10 BG-4/BT-29[2]-1",
                "BR-CL-11 BG-4/BT-30-1",
                "BR-CL-25 BG-4/BT-34-1",
                "BR-CL-14 BG-4/BG-5/BT-40",
                "BR-CL-10 BG-7/BT-46-1",
                "BR-CL-11 BG-7/BT-47-1",
                "BR-CL-25 BG-7/BT-49-1",
                "BR-CL-14 BG-7/BG-8/BT-55",
                "BR-CL-10 BG-10/BT-60-1",
                "BR-CL-11 BG-10/BT-61-1",
                "BR-CL-14 BG-11/BG-12/BT-69",
                "BR-CL-26 BG-13/BT-71-1",
                "BR-CL-14 BG-13/BG-15/BT-80",
                "BR-CL-16 BG-16/BT-81",
                "BR-CL-17 BG-20[1]/BT-95",
                "BR-CL-19 BG-20[1]/BT-98",
                "BR-CL-17 BG-21[1]/BT-102",
                "BR-CL-20 BG-21[1]/BT-105",
                "BR-CL-18 BG-23[1]/BT-118",
                "BR-CL-22 BG-23[1]/BT-121",
                "BR-CL-24 BG-24[1]/BT-125-1",
                "BR-CL-07 BG-25[1]/BT-128-1",
                "BR-CL-23 BG-25[1]/BT-130",
                "BR-CL-23 BG-25[1]/BG-29/BT-150",
                "BR-CL-18 BG-25[1]/BG-30/BT-151",
                "BR-CL-19 BG-25[1]/BG-27[1]/BT-140",
                "BR-CL-20 BG-25[1]/BG-28[1]/BT-145",
                "BR-CL-21 BG-25[1]/BG-31/BT-157-1",
                "BR-CL-13 BG-25[1]/BG-31/BT-158[1]-1",
                "BR-CL-15 BG-25[1]/BG-31/BT-159");
    }

    @Test
    void unitsMayComeFromRecommendation21AndCodesMayHaveWhiteSpaceAround() {
        Invoice invoice = Invoice.builder()
                .typeCode(" 380 ")
                .addLine(InvoiceLine.builder().unitCode("XBX").build())
                .addLine(InvoiceLine.builder().unitCode(" C62 ").build())
                .build();

        assertThat(codeListIssues(invoice)).isEmpty();
    }

    @Test
    void theMessageNamesTheCodeAndTheList() {
        ValidationResult result = BusinessRules.en16931().check(SampleInvoices.standard().toBuilder()
                .typeCode("999").build());

        assertThat(result.issuesOf("BR-CL-01")).hasSize(1);
        assertThat(result.issuesOf("BR-CL-01").get(0).message())
                .isEqualTo("The invoice type code '999' is not in the code list UNTDID 1001 as EN16931 allows it.");
    }
}
