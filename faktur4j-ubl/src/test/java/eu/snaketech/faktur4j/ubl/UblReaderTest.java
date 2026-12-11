package eu.snaketech.faktur4j.ubl;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import eu.snaketech.faktur4j.core.io.InvoiceFormatException;
import eu.snaketech.faktur4j.core.io.XmlElement;
import eu.snaketech.faktur4j.core.io.XmlIo;
import eu.snaketech.faktur4j.core.model.CreditTransfer;
import eu.snaketech.faktur4j.core.model.Identifier;
import eu.snaketech.faktur4j.core.model.Invoice;
import eu.snaketech.faktur4j.core.model.InvoiceLine;
import eu.snaketech.faktur4j.core.model.InvoiceNote;
import eu.snaketech.faktur4j.core.model.PaymentCard;
import eu.snaketech.faktur4j.core.model.PaymentInstructions;
import eu.snaketech.faktur4j.core.model.Period;
import eu.snaketech.faktur4j.core.model.VatCategory;
import eu.snaketech.faktur4j.core.model.VatPointDateCode;
import eu.snaketech.faktur4j.core.types.Amount;
import eu.snaketech.faktur4j.core.types.CurrencyCode;
import eu.snaketech.faktur4j.core.types.UnitPrice;
import java.io.ByteArrayInputStream;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import org.junit.jupiter.api.Test;

class UblReaderTest {

    private static final String NAMESPACES = " xmlns:cac=\"" + UblNames.CAC + "\" xmlns:cbc=\"" + UblNames.CBC + "\">";

    private static Invoice invoice(String body) {
        return UblReader.create().read(("<Invoice xmlns=\"" + UblNames.INVOICE + "\"" + NAMESPACES + body
                + "</Invoice>").getBytes(StandardCharsets.UTF_8));
    }

    private static Invoice creditNote(String body) {
        return UblReader.create().read(("<CreditNote xmlns=\"" + UblNames.CREDIT_NOTE + "\"" + NAMESPACES + body
                + "</CreditNote>").getBytes(StandardCharsets.UTF_8));
    }

    @Test
    void readsAnEmptyInvoice() {
        assertThat(invoice("")).isEqualTo(Invoice.builder().build());
        assertThat(creditNote("")).isEqualTo(Invoice.builder().build());
        assertThat(invoice("<cbc:Note/><cac:InvoicePeriod/><cac:OrderReference/><cac:BillingReference/>"
                + "<cac:PaymentTerms/><cac:TaxTotal/><cac:TaxTotal><cbc:TaxAmount/></cac:TaxTotal>"))
                .isEqualTo(Invoice.builder().build());
        assertThat(invoice("<cac:InvoiceLine/>").lines()).containsExactly(InvoiceLine.builder().build());
    }

    @Test
    void refusesOtherDocuments() {
        byte[] cii = "<rsm:CrossIndustryInvoice xmlns:rsm=\"urn:un:unece:uncefact:data:standard:CrossIndustryInvoice:100\"/>"
                .getBytes(StandardCharsets.UTF_8);
        byte[] noNamespace = "<Invoice/>".getBytes(StandardCharsets.UTF_8);
        byte[] wrongNamespace = ("<Invoice xmlns=\"" + UblNames.CREDIT_NOTE + "\"/>").getBytes(StandardCharsets.UTF_8);

        assertThatThrownBy(() -> UblReader.create().read(cii)).isInstanceOf(InvoiceFormatException.class)
                .hasMessageContaining("not a UBL invoice or credit note").hasMessageContaining("CrossIndustryInvoice:100");
        assertThatThrownBy(() -> UblReader.create().read(noNamespace)).isInstanceOf(InvoiceFormatException.class);
        assertThatThrownBy(() -> UblReader.create().read(wrongNamespace)).isInstanceOf(InvoiceFormatException.class);
        assertThatThrownBy(() -> UblReader.create().read("<a".getBytes(StandardCharsets.UTF_8)))
                .isInstanceOf(InvoiceFormatException.class);
        assertThat(UblReader.isUbl(XmlElement.of("ubl:Invoice", UblNames.INVOICE))).isTrue();
        assertThat(UblReader.isUbl(XmlElement.of("CreditNote", UblNames.CREDIT_NOTE))).isTrue();
        assertThat(UblReader.isUbl(XmlElement.of("CreditNote", UblNames.INVOICE))).isFalse();
        assertThat(UblReader.isUbl(XmlElement.of("Order", UblNames.INVOICE))).isFalse();
    }

    @Test
    void refusesNull() {
        assertThatThrownBy(() -> UblReader.create().read((byte[]) null)).isInstanceOf(NullPointerException.class);
        assertThatThrownBy(() -> UblReader.create().read((ByteArrayInputStream) null))
                .isInstanceOf(NullPointerException.class);
        assertThatThrownBy(() -> UblReader.create().read((XmlElement) null))
                .isInstanceOf(NullPointerException.class);
    }

    @Test
    void namesTheElementOfAValueThatCannotBeRead() {
        assertThatThrownBy(() -> invoice("<cac:LegalMonetaryTotal><cbc:PayableAmount>12,50</cbc:PayableAmount>"
                + "</cac:LegalMonetaryTotal>"))
                .isInstanceOf(InvoiceFormatException.class).hasMessageContaining("<cbc:PayableAmount>");
        assertThatThrownBy(() -> invoice("<cbc:DocumentCurrencyCode>Euro</cbc:DocumentCurrencyCode>"))
                .isInstanceOf(InvoiceFormatException.class).hasMessageContaining("<cbc:DocumentCurrencyCode>");
        assertThatThrownBy(() -> invoice("<cbc:IssueDate>04.12.2026</cbc:IssueDate>"))
                .isInstanceOf(InvoiceFormatException.class).hasMessageContaining("'04.12.2026'")
                .hasMessageContaining("<cbc:IssueDate>");
        assertThatThrownBy(() -> invoice("<cac:InvoicePeriod><cbc:DescriptionCode>1</cbc:DescriptionCode>"
                + "</cac:InvoicePeriod>"))
                .isInstanceOf(InvoiceFormatException.class).hasMessageContaining("'1'");
        assertThatThrownBy(() -> invoice("<cac:AdditionalDocumentReference><cac:Attachment>"
                + "<cbc:EmbeddedDocumentBinaryObject mimeCode=\"\">QUJD</cbc:EmbeddedDocumentBinaryObject>"
                + "</cac:Attachment></cac:AdditionalDocumentReference>"))
                .isInstanceOf(InvoiceFormatException.class).hasMessageContaining("<cbc:EmbeddedDocumentBinaryObject>");
        assertThatThrownBy(() -> invoice("<cac:AdditionalDocumentReference><cac:Attachment>"
                + "<cbc:EmbeddedDocumentBinaryObject>A</cbc:EmbeddedDocumentBinaryObject>"
                + "</cac:Attachment></cac:AdditionalDocumentReference>"))
                .isInstanceOf(InvoiceFormatException.class).hasMessageContaining("Base64");
    }

    @Test
    void readsTheHeader() {
        Invoice invoice = invoice("<cbc:CustomizationID>urn:cen.eu:en16931:2017</cbc:CustomizationID>"
                + "<cbc:ProfileID>process</cbc:ProfileID><cbc:ID> R-1 </cbc:ID>"
                + "<cbc:IssueDate>2026-12-04+01:00</cbc:IssueDate><cbc:DueDate>2026-12-31Z</cbc:DueDate>"
                + "<cbc:InvoiceTypeCode>380</cbc:InvoiceTypeCode>"
                + "<cbc:Note>#AAI#Coded</cbc:Note><cbc:Note>Plain # text</cbc:Note><cbc:Note>#12# no code</cbc:Note>"
                + "<cbc:Note>#REG#</cbc:Note>"
                + "<cbc:TaxPointDate>2026-12-02</cbc:TaxPointDate>"
                + "<cbc:AccountingCost>4711</cbc:AccountingCost><cbc:BuyerReference>REF</cbc:BuyerReference>"
                + "<cac:InvoicePeriod><cbc:StartDate>2026-11-01</cbc:StartDate>"
                + "<cbc:DescriptionCode>432</cbc:DescriptionCode></cac:InvoicePeriod>");

        assertThat(invoice.processControl().specificationIdentifier()).isEqualTo("urn:cen.eu:en16931:2017");
        assertThat(invoice.processControl().businessProcessType()).isEqualTo("process");
        assertThat(invoice.number()).isEqualTo("R-1");
        assertThat(invoice.issueDate()).isEqualTo(LocalDate.of(2026, 12, 4));
        assertThat(invoice.paymentDueDate()).isEqualTo(LocalDate.of(2026, 12, 31));
        assertThat(invoice.typeCode()).isEqualTo("380");
        assertThat(invoice.notes()).containsExactly(InvoiceNote.of("Coded", "AAI"), InvoiceNote.of("Plain # text"),
                InvoiceNote.of("#12# no code"), InvoiceNote.of("", "REG"));
        assertThat(invoice.vatPointDate()).isEqualTo(LocalDate.of(2026, 12, 2));
        assertThat(invoice.vatPointDateCode()).isEqualTo(VatPointDateCode.PAYMENT_DATE);
        assertThat(invoice.buyerAccountingReference()).isEqualTo("4711");
        assertThat(invoice.buyerReference()).isEqualTo("REF");
        assertThat(invoice.delivery().invoicingPeriod()).isEqualTo(Period.of(LocalDate.of(2026, 11, 1), null));
        assertThat(invoice.delivery().actualDeliveryDate()).isNull();
    }

    @Test
    void readsACreditNoteWithItsOwnElements() {
        Invoice creditNote = creditNote("<cbc:DueDate>2026-01-01</cbc:DueDate>"
                + "<cbc:CreditNoteTypeCode>381</cbc:CreditNoteTypeCode>"
                + "<cbc:InvoiceTypeCode>380</cbc:InvoiceTypeCode>"
                + "<cac:AdditionalDocumentReference><cbc:ID>PROJ</cbc:ID>"
                + "<cbc:DocumentTypeCode>50</cbc:DocumentTypeCode></cac:AdditionalDocumentReference>"
                + "<cac:AdditionalDocumentReference><cbc:ID>SECOND</cbc:ID>"
                + "<cbc:DocumentTypeCode>50</cbc:DocumentTypeCode></cac:AdditionalDocumentReference>"
                + "<cac:PaymentMeans><cbc:PaymentMeansCode>30</cbc:PaymentMeansCode>"
                + "<cbc:PaymentDueDate>2026-12-31</cbc:PaymentDueDate></cac:PaymentMeans>"
                + "<cac:InvoiceLine><cbc:ID>ignored</cbc:ID></cac:InvoiceLine>"
                + "<cac:CreditNoteLine><cbc:ID>1</cbc:ID>"
                + "<cbc:CreditedQuantity unitCode=\"C62\">2</cbc:CreditedQuantity></cac:CreditNoteLine>");

        assertThat(creditNote.typeCode()).isEqualTo("381");
        assertThat(creditNote.paymentDueDate()).isEqualTo(LocalDate.of(2026, 12, 31));
        assertThat(creditNote.projectReference()).isEqualTo("PROJ");
        assertThat(creditNote.additionalDocuments()).hasSize(1);
        assertThat(creditNote.additionalDocuments().get(0).reference()).isEqualTo("SECOND");
        assertThat(creditNote.lines()).hasSize(1);
        assertThat(creditNote.lines().get(0).quantity().toPlainString()).isEqualTo("2");
        assertThat(creditNote.lines().get(0).unitCode()).isEqualTo("C62");

        Invoice invoice = invoice("<cac:AdditionalDocumentReference><cbc:ID>DOC</cbc:ID>"
                + "<cbc:DocumentTypeCode>50</cbc:DocumentTypeCode></cac:AdditionalDocumentReference>"
                + "<cac:ProjectReference><cbc:ID>PROJ</cbc:ID></cac:ProjectReference>");
        assertThat(invoice.projectReference()).isEqualTo("PROJ");
        assertThat(invoice.additionalDocuments()).hasSize(1);
    }

    @Test
    void readsReferencedDocumentsByTheirType() {
        Invoice invoice = invoice("<cac:OrderReference><cbc:ID>NA</cbc:ID></cac:OrderReference>"
                + "<cac:BillingReference><cac:InvoiceDocumentReference><cbc:ID>OLD</cbc:ID>"
                + "<cbc:IssueDate>2026-11-01</cbc:IssueDate></cac:InvoiceDocumentReference></cac:BillingReference>"
                + "<cac:BillingReference><cac:InvoiceDocumentReference/></cac:BillingReference>"
                + "<cac:AdditionalDocumentReference><cbc:ID schemeID=\"AWV\">OBJ</cbc:ID>"
                + "<cbc:DocumentTypeCode>130</cbc:DocumentTypeCode></cac:AdditionalDocumentReference>"
                + "<cac:AdditionalDocumentReference><cbc:ID>DOC</cbc:ID>"
                + "<cbc:DocumentDescription>Timesheet</cbc:DocumentDescription><cac:Attachment>"
                + "<cbc:EmbeddedDocumentBinaryObject filename=\"a.bin\">QUJD\n</cbc:EmbeddedDocumentBinaryObject>"
                + "<cac:ExternalReference><cbc:URI>https://example.com/a</cbc:URI></cac:ExternalReference>"
                + "</cac:Attachment></cac:AdditionalDocumentReference>"
                + "<cac:AdditionalDocumentReference><cac:Attachment><cbc:EmbeddedDocumentBinaryObject/>"
                + "</cac:Attachment></cac:AdditionalDocumentReference>");

        assertThat(invoice.purchaseOrderReference()).isEqualTo("NA");
        assertThat(invoice.precedingInvoices()).hasSize(1);
        assertThat(invoice.precedingInvoices().get(0).issueDate()).isEqualTo(LocalDate.of(2026, 11, 1));
        assertThat(invoice.invoicedObjectIdentifier()).isEqualTo(Identifier.of("OBJ", "AWV"));
        assertThat(invoice.additionalDocuments()).hasSize(2);
        assertThat(invoice.additionalDocuments().get(0).description()).isEqualTo("Timesheet");
        assertThat(invoice.additionalDocuments().get(0).externalLocation()).isEqualTo("https://example.com/a");
        assertThat(invoice.additionalDocuments().get(0).attachment().content()).containsExactly('A', 'B', 'C');
        assertThat(invoice.additionalDocuments().get(0).attachment().mimeCode()).isNull();
        assertThat(invoice.additionalDocuments().get(1).reference()).isNull();
        assertThat(invoice.additionalDocuments().get(1).attachment()).isNull();
    }

    @Test
    void readsPartyVariants() {
        Invoice invoice = invoice("<cac:AccountingSupplierParty><cac:Party><cbc:EndpointID/>"
                + "<cac:PartyIdentification/><cac:PartyIdentification><cbc:ID/></cac:PartyIdentification>"
                + "<cac:PartyIdentification><cbc:ID schemeID=\"SEPA\">DE98ZZZ09999999999</cbc:ID>"
                + "</cac:PartyIdentification>"
                + "<cac:PartyIdentification><cbc:ID>S-1</cbc:ID></cac:PartyIdentification>"
                + "<cac:PartyTaxScheme/>"
                + "<cac:PartyTaxScheme><cbc:CompanyID>12/345</cbc:CompanyID><cac:TaxScheme><cbc:ID>FC</cbc:ID>"
                + "</cac:TaxScheme></cac:PartyTaxScheme>"
                + "<cac:PartyTaxScheme><cbc:CompanyID>DE123456789</cbc:CompanyID><cac:TaxScheme><cbc:ID>vat</cbc:ID>"
                + "</cac:TaxScheme></cac:PartyTaxScheme>"
                + "<cac:Contact><cbc:Name>Sales</cbc:Name></cac:Contact>"
                + "</cac:Party></cac:AccountingSupplierParty>"
                + "<cac:AccountingCustomerParty><cac:Party>"
                + "<cac:PartyIdentification><cbc:ID schemeID=\"0088\">4000001123452</cbc:ID></cac:PartyIdentification>"
                + "<cac:PartyLegalEntity><cbc:RegistrationName>Buyer AG</cbc:RegistrationName></cac:PartyLegalEntity>"
                + "</cac:Party></cac:AccountingCustomerParty>"
                + "<cac:TaxRepresentativeParty><cac:PartyName><cbc:Name>Rep</cbc:Name></cac:PartyName>"
                + "</cac:TaxRepresentativeParty>");

        assertThat(invoice.seller().identifiers()).containsExactly(Identifier.of("S-1"));
        assertThat(invoice.seller().name()).isNull();
        assertThat(invoice.seller().electronicAddress()).isNull();
        assertThat(invoice.seller().vatIdentifier()).isEqualTo("DE123456789");
        assertThat(invoice.seller().taxRegistrationIdentifier()).isEqualTo("12/345");
        assertThat(invoice.seller().contact().contactPoint()).isEqualTo("Sales");
        assertThat(invoice.paymentInstructions().directDebit().creditorIdentifier()).isEqualTo("DE98ZZZ09999999999");
        assertThat(invoice.paymentInstructions().paymentMeansTypeCode()).isNull();
        assertThat(invoice.buyer().identifier()).isEqualTo(Identifier.of("4000001123452", "0088"));
        assertThat(invoice.buyer().name()).isEqualTo("Buyer AG");
        assertThat(invoice.sellerTaxRepresentative().name()).isEqualTo("Rep");
        assertThat(invoice.sellerTaxRepresentative().vatIdentifier()).isNull();
    }

    @Test
    void theCreditorIdentifierOfThePayeeWins() {
        Invoice invoice = invoice("<cac:AccountingSupplierParty><cac:Party>"
                + "<cac:PartyIdentification><cbc:ID schemeID=\"SEPA\">SELLER</cbc:ID></cac:PartyIdentification>"
                + "</cac:Party></cac:AccountingSupplierParty>"
                + "<cac:PayeeParty><cac:PartyIdentification/>"
                + "<cac:PartyIdentification><cbc:ID schemeID=\"SEPA\">PAYEE</cbc:ID></cac:PartyIdentification>"
                + "<cac:PartyIdentification><cbc:ID>P-1</cbc:ID></cac:PartyIdentification>"
                + "<cac:PartyIdentification><cbc:ID>P-2</cbc:ID></cac:PartyIdentification>"
                + "<cac:PartyName><cbc:Name>Factoring Ltd</cbc:Name></cac:PartyName></cac:PayeeParty>");

        assertThat(invoice.payee().name()).isEqualTo("Factoring Ltd");
        assertThat(invoice.payee().identifier()).isEqualTo(Identifier.of("P-1"));
        assertThat(invoice.seller().identifiers()).isEmpty();
        assertThat(invoice.paymentInstructions().directDebit().creditorIdentifier()).isEqualTo("PAYEE");
    }

    @Test
    void readsSeveralPaymentMeansAsOneInstruction() {
        PaymentInstructions payment = invoice("<cac:PaymentMeans><cbc:PaymentMeansCode/>"
                + "<cac:CardAccount/><cac:PaymentMandate/></cac:PaymentMeans>"
                + "<cac:PaymentMeans><cbc:PaymentMeansCode name=\"Transfer\">58</cbc:PaymentMeansCode>"
                + "<cbc:PaymentID>R-1</cbc:PaymentID>"
                + "<cac:CardAccount><cbc:PrimaryAccountNumberID>1234</cbc:PrimaryAccountNumberID>"
                + "<cbc:NetworkID>VISA</cbc:NetworkID></cac:CardAccount>"
                + "<cac:PayeeFinancialAccount><cbc:ID>DE02120300000000202051</cbc:ID>"
                + "<cac:FinancialInstitutionBranch><cbc:ID>BYLADEM1001</cbc:ID></cac:FinancialInstitutionBranch>"
                + "</cac:PayeeFinancialAccount></cac:PaymentMeans>"
                + "<cac:PaymentMeans><cbc:PaymentMeansCode name=\"Other\">30</cbc:PaymentMeansCode>"
                + "<cbc:PaymentID>R-2</cbc:PaymentID>"
                + "<cac:CardAccount><cbc:PrimaryAccountNumberID>9999</cbc:PrimaryAccountNumberID></cac:CardAccount>"
                + "<cac:PayeeFinancialAccount><cbc:ID>12345</cbc:ID><cbc:Name>Second</cbc:Name>"
                + "</cac:PayeeFinancialAccount>"
                + "<cac:PaymentMandate><cbc:ID>M-1</cbc:ID><cac:PayerFinancialAccount><cbc:ID>DE75512108001245126199"
                + "</cbc:ID></cac:PayerFinancialAccount></cac:PaymentMandate></cac:PaymentMeans>"
                + "<cac:PaymentMeans><cac:PaymentMandate><cbc:ID>M-2</cbc:ID><cac:PayerFinancialAccount>"
                + "<cbc:ID>OTHER</cbc:ID></cac:PayerFinancialAccount></cac:PaymentMandate></cac:PaymentMeans>"
                + "<cac:PaymentTerms><cbc:Note>30 days</cbc:Note></cac:PaymentTerms>").paymentInstructions();

        assertThat(payment.paymentMeansTypeCode()).isEqualTo("58");
        assertThat(payment.paymentMeansText()).isEqualTo("Transfer");
        assertThat(payment.remittanceInformation()).isEqualTo("R-1");
        assertThat(payment.paymentCard()).isEqualTo(PaymentCard.of("1234"));
        assertThat(payment.creditTransfers()).containsExactly(
                CreditTransfer.builder().accountIdentifier("DE02120300000000202051")
                        .serviceProviderIdentifier("BYLADEM1001").build(),
                CreditTransfer.builder().accountIdentifier("12345").accountName("Second").build());
        assertThat(payment.directDebit().mandateReference()).isEqualTo("M-1");
        assertThat(payment.directDebit().debitedAccountIdentifier()).isEqualTo("DE75512108001245126199");
        assertThat(payment.directDebit().creditorIdentifier()).isNull();

        Invoice plain = invoice("<cbc:DueDate>2026-12-31</cbc:DueDate><cac:PaymentMeans>"
                + "<cbc:PaymentDueDate>2026-01-01</cbc:PaymentDueDate></cac:PaymentMeans>"
                + "<cac:PaymentTerms><cbc:Note>30 days</cbc:Note></cac:PaymentTerms>");
        assertThat(plain.paymentInstructions().directDebit()).isNull();
        assertThat(plain.paymentDueDate()).isEqualTo(LocalDate.of(2026, 12, 31));
        assertThat(plain.paymentTerms()).isEqualTo("30 days");
        assertThat(invoice("<cac:PaymentTerms/>").paymentInstructions()).isNull();
    }

    @Test
    void readsDeliveryAllowancesAndCharges() {
        Invoice invoice = invoice("<cac:Delivery><cbc:ActualDeliveryDate>2026-11-30</cbc:ActualDeliveryDate>"
                + "<cac:DeliveryLocation><cbc:ID schemeID=\"0088\">LOC</cbc:ID><cac:Address>"
                + "<cbc:StreetName>Dock 4</cbc:StreetName><cbc:AdditionalStreetName>Gate B</cbc:AdditionalStreetName>"
                + "<cbc:CityName>Hamburg</cbc:CityName><cbc:PostalZone>20095</cbc:PostalZone>"
                + "<cbc:CountrySubentity>HH</cbc:CountrySubentity><cac:AddressLine><cbc:Line>Third</cbc:Line>"
                + "</cac:AddressLine><cac:Country><cbc:IdentificationCode>DE</cbc:IdentificationCode></cac:Country>"
                + "</cac:Address></cac:DeliveryLocation>"
                + "<cac:DeliveryParty><cac:PartyName><cbc:Name>Warehouse</cbc:Name></cac:PartyName>"
                + "</cac:DeliveryParty></cac:Delivery>"
                + "<cac:AllowanceCharge><cbc:ChargeIndicator>false</cbc:ChargeIndicator>"
                + "<cbc:AllowanceChargeReasonCode>95</cbc:AllowanceChargeReasonCode>"
                + "<cbc:AllowanceChargeReason>Discount</cbc:AllowanceChargeReason>"
                + "<cbc:MultiplierFactorNumeric>10</cbc:MultiplierFactorNumeric>"
                + "<cbc:Amount currencyID=\"EUR\">10.00</cbc:Amount><cbc:BaseAmount currencyID=\"EUR\">100.00"
                + "</cbc:BaseAmount><cac:TaxCategory><cbc:ID>S</cbc:ID><cbc:Percent>19</cbc:Percent>"
                + "</cac:TaxCategory></cac:AllowanceCharge>"
                + "<cac:AllowanceCharge><cbc:ChargeIndicator>true</cbc:ChargeIndicator>"
                + "<cbc:Amount currencyID=\"EUR\">5.00</cbc:Amount></cac:AllowanceCharge>");

        assertThat(invoice.delivery().actualDeliveryDate()).isEqualTo(LocalDate.of(2026, 11, 30));
        assertThat(invoice.delivery().deliverToLocationIdentifier()).isEqualTo(Identifier.of("LOC", "0088"));
        assertThat(invoice.delivery().deliverToPartyName()).isEqualTo("Warehouse");
        assertThat(invoice.delivery().deliverToAddress().addressLine1()).isEqualTo("Dock 4");
        assertThat(invoice.delivery().deliverToAddress().addressLine2()).isEqualTo("Gate B");
        assertThat(invoice.delivery().deliverToAddress().addressLine3()).isEqualTo("Third");
        assertThat(invoice.delivery().deliverToAddress().city()).isEqualTo("Hamburg");
        assertThat(invoice.delivery().deliverToAddress().postCode()).isEqualTo("20095");
        assertThat(invoice.delivery().deliverToAddress().countrySubdivision()).isEqualTo("HH");
        assertThat(invoice.delivery().deliverToAddress().countryCode()).isEqualTo("DE");
        assertThat(invoice.delivery().invoicingPeriod()).isNull();
        assertThat(invoice.allowances()).hasSize(1);
        assertThat(invoice.allowances().get(0).reason()).isEqualTo("Discount");
        assertThat(invoice.allowances().get(0).reasonCode()).isEqualTo("95");
        assertThat(invoice.allowances().get(0).vatCategory()).isEqualTo(VatCategory.STANDARD_RATE);
        assertThat(invoice.allowances().get(0).vatRate().toPlainString()).isEqualTo("19");
        assertThat(invoice.allowances().get(0).percentage().toPlainString()).isEqualTo("10");
        assertThat(invoice.allowances().get(0).baseAmount()).isEqualTo(Amount.of("100.00"));
        assertThat(invoice.charges()).hasSize(1);
        assertThat(invoice.charges().get(0).amount()).isEqualTo(Amount.of("5.00"));
        assertThat(invoice.charges().get(0).vatCategory()).isNull();
    }

    @Test
    void tellsTheTaxTotalsApart() {
        String one = "<cac:TaxTotal><cbc:TaxAmount currencyID=\"%s\">%s</cbc:TaxAmount>%s</cac:TaxTotal>";
        String subtotal = "<cac:TaxSubtotal><cbc:TaxableAmount currencyID=\"EUR\">100.00</cbc:TaxableAmount>"
                + "<cbc:TaxAmount currencyID=\"EUR\">19.00</cbc:TaxAmount><cac:TaxCategory><cbc:ID>S</cbc:ID>"
                + "<cbc:Percent>19</cbc:Percent><cbc:TaxExemptionReasonCode>VATEX-EU-O</cbc:TaxExemptionReasonCode>"
                + "<cbc:TaxExemptionReason>None</cbc:TaxExemptionReason></cac:TaxCategory></cac:TaxSubtotal>"
                + "<cac:TaxSubtotal/>";
        String eur = "<cbc:DocumentCurrencyCode>EUR</cbc:DocumentCurrencyCode>";
        String sek = "<cbc:TaxCurrencyCode>SEK</cbc:TaxCurrencyCode>";

        Invoice single = invoice(eur + String.format(one, "EUR", "19.00", subtotal));
        Invoice both = invoice(eur + sek + String.format(one, "EUR", "19.00", subtotal)
                + String.format(one, "SEK", "200.00", ""));
        Invoice swapped = invoice(eur + sek + String.format(one, "SEK", "200.00", "")
                + String.format(one, "EUR", "19.00", subtotal));
        Invoice sameCurrency = invoice(eur + "<cbc:TaxCurrencyCode>EUR</cbc:TaxCurrencyCode>"
                + String.format(one, "EUR", "19.00", "") + String.format(one, "EUR", "19.50", ""));

        assertThat(single.currency()).isEqualTo(CurrencyCode.EUR);
        assertThat(single.totals().totalVat()).isEqualTo(Amount.of("19.00"));
        assertThat(single.totals().totalVatInAccountingCurrency()).isNull();
        assertThat(single.totals().amountDueForPayment()).isNull();
        assertThat(single.vatBreakdowns()).hasSize(2);
        assertThat(single.vatBreakdowns().get(0).taxableAmount()).isEqualTo(Amount.of("100.00"));
        assertThat(single.vatBreakdowns().get(0).category()).isEqualTo(VatCategory.STANDARD_RATE);
        assertThat(single.vatBreakdowns().get(0).exemptionReason()).isEqualTo("None");
        assertThat(single.vatBreakdowns().get(0).exemptionReasonCode()).isEqualTo("VATEX-EU-O");
        assertThat(single.vatBreakdowns().get(1).category()).isNull();
        for (Invoice invoice : new Invoice[] {both, swapped}) {
            assertThat(invoice.vatAccountingCurrency()).isEqualTo(CurrencyCode.of("SEK"));
            assertThat(invoice.totals().totalVat()).isEqualTo(Amount.of("19.00"));
            assertThat(invoice.totals().totalVatInAccountingCurrency()).isEqualTo(Amount.of("200.00"));
        }
        assertThat(sameCurrency.totals().totalVat()).isEqualTo(Amount.of("19.00"));
        assertThat(sameCurrency.totals().totalVatInAccountingCurrency()).isEqualTo(Amount.of("19.50"));
        assertThat(invoice("<cac:LegalMonetaryTotal><cbc:PayableAmount currencyID=\"EUR\">1.00</cbc:PayableAmount>"
                + "</cac:LegalMonetaryTotal>").totals().amountDueForPayment()).isEqualTo(Amount.of("1.00"));
    }

    @Test
    void tellsTheTaxTotalsApartByCurrencyAndKeepsTheSubtotalsOfTheAccountingCurrencyOut() {
        String total = "<cac:TaxTotal><cbc:TaxAmount currencyID=\"%1$s\">%2$s</cbc:TaxAmount><cac:TaxSubtotal>"
                + "<cbc:TaxableAmount currencyID=\"%1$s\">%3$s</cbc:TaxableAmount>"
                + "<cbc:TaxAmount currencyID=\"%1$s\">%2$s</cbc:TaxAmount>"
                + "<cac:TaxCategory><cbc:ID>S</cbc:ID><cbc:Percent>19</cbc:Percent></cac:TaxCategory>"
                + "</cac:TaxSubtotal></cac:TaxTotal>";
        String eur = String.format(total, "EUR", "19.00", "100.00");
        String sek = String.format(total, "SEK", "200.00", "1052.63");
        String currencies = "<cbc:DocumentCurrencyCode>EUR</cbc:DocumentCurrencyCode>"
                + "<cbc:TaxCurrencyCode>SEK</cbc:TaxCurrencyCode>";

        for (Invoice invoice : new Invoice[] {invoice(currencies + eur + sek), invoice(currencies + sek + eur)}) {
            assertThat(invoice.totals().totalVat()).isEqualTo(Amount.of("19.00"));
            assertThat(invoice.totals().totalVatInAccountingCurrency()).isEqualTo(Amount.of("200.00"));
            assertThat(invoice.vatBreakdowns()).hasSize(1);
            assertThat(invoice.vatBreakdowns().get(0).taxableAmount()).isEqualTo(Amount.of("100.00"));
        }
        Invoice onlySubtotals = invoice(currencies + "<cac:TaxTotal><cac:TaxSubtotal>"
                + "<cbc:TaxAmount currencyID=\"SEK\">200.00</cbc:TaxAmount></cac:TaxSubtotal></cac:TaxTotal>" + eur);
        assertThat(onlySubtotals.totals().totalVat()).isEqualTo(Amount.of("19.00"));
        assertThat(onlySubtotals.vatBreakdowns()).hasSize(1);
    }

    @Test
    void readsTheChargeIndicatorAsAnXmlBoolean() {
        String allowanceCharge = "<cac:AllowanceCharge><cbc:ChargeIndicator>%s</cbc:ChargeIndicator>"
                + "<cbc:Amount currencyID=\"EUR\">10.00</cbc:Amount></cac:AllowanceCharge>";

        Invoice invoice = invoice(String.format(allowanceCharge, "1") + String.format(allowanceCharge, " true ")
                + String.format(allowanceCharge, "0") + String.format(allowanceCharge, "false"));

        assertThat(invoice.charges()).hasSize(2);
        assertThat(invoice.allowances()).hasSize(2);
        assertThatThrownBy(() -> invoice(String.format(allowanceCharge, "yes")))
                .isInstanceOf(InvoiceFormatException.class).hasMessageContaining("'yes'");
        assertThatThrownBy(() -> invoice("<cac:AllowanceCharge><cbc:Amount currencyID=\"EUR\">1</cbc:Amount>"
                + "</cac:AllowanceCharge>")).isInstanceOf(InvoiceFormatException.class)
                .hasMessageContaining("no <cbc:ChargeIndicator>");
    }

    @Test
    void refusesAChargeOnThePriceInsteadOfReadingItAsADiscount() {
        String price = "<cac:InvoiceLine><cac:Price><cbc:PriceAmount currencyID=\"EUR\">12</cbc:PriceAmount>"
                + "<cac:AllowanceCharge><cbc:ChargeIndicator>%s</cbc:ChargeIndicator>"
                + "<cbc:Amount currencyID=\"EUR\">2</cbc:Amount><cbc:BaseAmount currencyID=\"EUR\">10</cbc:BaseAmount>"
                + "</cac:AllowanceCharge></cac:Price></cac:InvoiceLine>";

        assertThatThrownBy(() -> invoice(String.format(price, "true"))).isInstanceOf(InvoiceFormatException.class)
                .hasMessageContaining("PEPPOL-EN16931-R044");
        assertThat(invoice(String.format(price, "false")).lines().get(0).price().discount())
                .isEqualTo(UnitPrice.of("2"));
    }

    @Test
    void ignoresElementsOfOtherNamespaces() {
        Invoice invoice = invoice("<ext:UBLExtensions xmlns:ext=\"urn:oasis:names:specification:ubl:schema:xsd:"
                + "CommonExtensionComponents-2\"><ext:UBLExtension><ext:ExtensionContent>"
                + "<cbc:Note>Inside an extension</cbc:Note></ext:ExtensionContent></ext:UBLExtension>"
                + "</ext:UBLExtensions>"
                + "<x:ID xmlns:x=\"urn:example:extension\">FORGED</x:ID><cbc:ID>2026-1</cbc:ID>"
                + "<x:Note xmlns:x=\"urn:example:extension\">Forged</x:Note><Note>No namespace</Note>"
                + "<cbc:Note>Real</cbc:Note>");

        assertThat(invoice.number()).isEqualTo("2026-1");
        assertThat(invoice.notes()).containsExactly(InvoiceNote.of("Real"));
        assertThat(invoice).isEqualTo(invoice("<cbc:ID>2026-1</cbc:ID><cbc:Note>Real</cbc:Note>"));
    }

    /**
     * The CEN binding reads the three letters between the first two {@code #} of any UBL note as the
     * subject code (BR-CL-08 of the CEN Schematron, which Peppol BIS runs as well), so a Peppol note
     * is read the same way; it survives writing it again unchanged.
     */
    @Test
    void readsTheSubjectCodeOfANoteAsTheCenBindingDoes() {
        String peppol = "<cbc:CustomizationID>urn:cen.eu:en16931:2017#compliant#urn:fdc:peppol.eu:2017:poacc:"
                + "billing:3.0</cbc:CustomizationID><cbc:Note>#ABC#Text</cbc:Note><cbc:Note>No #code</cbc:Note>";

        Invoice invoice = invoice(peppol);

        assertThat(invoice.notes()).containsExactly(InvoiceNote.of("Text", "ABC"), InvoiceNote.of("No #code"));
        XmlElement written = XmlIo.parse(new ByteArrayInputStream(UblWriter.create().toBytes(invoice)));
        assertThat(written.children("Note")).extracting(XmlElement::text).containsExactly("#ABC#Text", "No #code");
    }

    @Test
    void readsLineVariantsAndIgnoresWhatTheModelDoesNotKnow() {
        Invoice invoice = invoice("<cac:InvoiceLine><cbc:ID>1</cbc:ID><cbc:UUID>ignored</cbc:UUID>"
                + "<cbc:InvoicedQuantity unitCode=\"H87\">3</cbc:InvoicedQuantity>"
                + "<cac:DocumentReference><cbc:ID>X</cbc:ID><cbc:DocumentTypeCode>916</cbc:DocumentTypeCode>"
                + "</cac:DocumentReference>"
                + "<cac:DocumentReference><cbc:ID schemeID=\"AWV\">OBJ</cbc:ID>"
                + "<cbc:DocumentTypeCode>130</cbc:DocumentTypeCode></cac:DocumentReference>"
                + "<cac:AllowanceCharge><cbc:ChargeIndicator>1</cbc:ChargeIndicator>"
                + "<cbc:Amount currencyID=\"EUR\">1.00</cbc:Amount></cac:AllowanceCharge>"
                + "<cac:AllowanceCharge><cbc:ChargeIndicator> 0 </cbc:ChargeIndicator>"
                + "<cbc:Amount currencyID=\"EUR\">2.00</cbc:Amount></cac:AllowanceCharge>"
                + "<cac:Item><cbc:Name>Widget</cbc:Name><cac:CommodityClassification/>"
                + "<cac:CommodityClassification><cbc:ItemClassificationCode/></cac:CommodityClassification>"
                + "<cac:ClassifiedTaxCategory><cbc:Percent>19</cbc:Percent></cac:ClassifiedTaxCategory>"
                + "<cac:AdditionalItemProperty><cbc:Value>Blue</cbc:Value></cac:AdditionalItemProperty></cac:Item>"
                + "<cac:Price><cbc:PriceAmount currencyID=\"EUR\">5</cbc:PriceAmount>"
                + "<cbc:BaseQuantity unitCode=\"C62\">10</cbc:BaseQuantity>"
                + "<cac:AllowanceCharge><cbc:ChargeIndicator>false</cbc:ChargeIndicator>"
                + "<cbc:Amount currencyID=\"EUR\">1</cbc:Amount><cbc:BaseAmount currencyID=\"EUR\">6</cbc:BaseAmount>"
                + "</cac:AllowanceCharge></cac:Price></cac:InvoiceLine>"
                + "<cac:InvoiceLine><cbc:CreditedQuantity>1</cbc:CreditedQuantity>"
                + "<cac:Item><cac:ClassifiedTaxCategory><cbc:ID>O</cbc:ID></cac:ClassifiedTaxCategory></cac:Item>"
                + "<cac:Price/></cac:InvoiceLine>");

        InvoiceLine first = invoice.lines().get(0);
        assertThat(first.quantity().toPlainString()).isEqualTo("3");
        assertThat(first.unitCode()).isEqualTo("H87");
        assertThat(first.objectIdentifier()).isEqualTo(Identifier.of("OBJ", "AWV"));
        assertThat(first.charges()).hasSize(1);
        assertThat(first.allowances()).hasSize(1);
        assertThat(first.item().name()).isEqualTo("Widget");
        assertThat(first.item().classifications()).isEmpty();
        assertThat(first.item().attributes()).isEmpty();
        assertThat(first.vat()).isNull();
        assertThat(first.price().netPrice().toPlainString()).isEqualTo("5");
        assertThat(first.price().baseQuantity().toPlainString()).isEqualTo("10");
        assertThat(first.price().baseQuantityUnitCode()).isEqualTo("C62");
        assertThat(first.price().discount().toPlainString()).isEqualTo("1");
        assertThat(first.price().grossPrice().toPlainString()).isEqualTo("6");
        InvoiceLine second = invoice.lines().get(1);
        assertThat(second.quantity().toPlainString()).isEqualTo("1");
        assertThat(second.item()).isNull();
        assertThat(second.vat().category()).isEqualTo(VatCategory.NOT_SUBJECT_TO_VAT);
        assertThat(second.vat().rate()).isNull();
        assertThat(second.price()).isNull();
    }

    @Test
    void readsTheNotesOfAllPaymentTerms() {
        Invoice invoice = invoice("<cac:PaymentTerms><cbc:Note>#SKONTO#TAGE=7#PROZENT=2.00#\n</cbc:Note>"
                + "<cbc:Note> </cbc:Note></cac:PaymentTerms>"
                + "<cac:PaymentTerms><cbc:Note>30 Tage netto</cbc:Note></cac:PaymentTerms>");

        assertThat(invoice.paymentTerms()).isEqualTo("#SKONTO#TAGE=7#PROZENT=2.00#\n30 Tage netto");
    }
}
