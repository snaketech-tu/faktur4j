package eu.snaketech.faktur4j.cii;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import eu.snaketech.faktur4j.core.io.InvoiceFormatException;
import eu.snaketech.faktur4j.core.io.XmlElement;
import eu.snaketech.faktur4j.core.model.CreditTransfer;
import eu.snaketech.faktur4j.core.model.Identifier;
import eu.snaketech.faktur4j.core.model.Invoice;
import eu.snaketech.faktur4j.core.model.InvoiceNote;
import eu.snaketech.faktur4j.core.model.LineSubtype;
import eu.snaketech.faktur4j.core.model.LogisticsServiceCharge;
import eu.snaketech.faktur4j.core.model.PaymentInstructions;
import eu.snaketech.faktur4j.core.model.PriceDetails;
import eu.snaketech.faktur4j.core.model.VatCategory;
import eu.snaketech.faktur4j.core.model.VatPointDateCode;
import eu.snaketech.faktur4j.core.types.Amount;
import eu.snaketech.faktur4j.core.types.CurrencyCode;
import eu.snaketech.faktur4j.core.types.Percentage;
import eu.snaketech.faktur4j.core.types.UnitPrice;
import java.io.ByteArrayInputStream;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import org.junit.jupiter.api.Test;

class CiiReaderTest {

    private static final String OPEN = "<rsm:CrossIndustryInvoice"
            + " xmlns:rsm=\"urn:un:unece:uncefact:data:standard:CrossIndustryInvoice:100\""
            + " xmlns:ram=\"urn:un:unece:uncefact:data:standard:ReusableAggregateBusinessInformationEntity:100\""
            + " xmlns:udt=\"urn:un:unece:uncefact:data:standard:UnqualifiedDataType:100\">";
    private static final String CLOSE = "</rsm:CrossIndustryInvoice>";

    private static Invoice read(String body) {
        return CiiReader.create().read((OPEN + body + CLOSE).getBytes(StandardCharsets.UTF_8));
    }

    private static Invoice transaction(String body) {
        return read("<rsm:SupplyChainTradeTransaction>" + body + "</rsm:SupplyChainTradeTransaction>");
    }

    private static Invoice settlement(String body) {
        return transaction("<ram:ApplicableHeaderTradeSettlement>" + body + "</ram:ApplicableHeaderTradeSettlement>");
    }

    @Test
    void readsAnEmptyInvoice() {
        assertThat(read("")).isEqualTo(Invoice.builder().build());
        assertThat(read("<rsm:ExchangedDocumentContext/><rsm:ExchangedDocument/><rsm:SupplyChainTradeTransaction/>"))
                .isEqualTo(Invoice.builder().build());
        assertThat(transaction("<ram:IncludedSupplyChainTradeLineItem/><ram:ApplicableHeaderTradeAgreement/>"
                + "<ram:ApplicableHeaderTradeDelivery/><ram:ApplicableHeaderTradeSettlement/>").lines()).hasSize(1);
    }

    @Test
    void refusesOtherDocuments() {
        byte[] ubl = "<Invoice xmlns=\"urn:oasis:names:specification:ubl:schema:xsd:Invoice-2\"/>"
                .getBytes(StandardCharsets.UTF_8);
        byte[] noNamespace = "<CrossIndustryInvoice/>".getBytes(StandardCharsets.UTF_8);

        assertThatThrownBy(() -> CiiReader.create().read(ubl)).isInstanceOf(InvoiceFormatException.class)
                .hasMessageContaining("not a Cross Industry Invoice").hasMessageContaining("ubl:schema:xsd:Invoice-2");
        assertThatThrownBy(() -> CiiReader.create().read(noNamespace)).isInstanceOf(InvoiceFormatException.class);
        assertThatThrownBy(() -> CiiReader.create().read("<a".getBytes(StandardCharsets.UTF_8)))
                .isInstanceOf(InvoiceFormatException.class);
        assertThat(CiiReader.isCii(XmlElement.of("x:CrossIndustryInvoice", CiiNames.RSM))).isTrue();
    }

    @Test
    void refusesNull() {
        assertThatThrownBy(() -> CiiReader.create().read((byte[]) null)).isInstanceOf(NullPointerException.class);
        assertThatThrownBy(() -> CiiReader.create().read((ByteArrayInputStream) null))
                .isInstanceOf(NullPointerException.class);
        assertThatThrownBy(() -> CiiReader.create().read((XmlElement) null))
                .isInstanceOf(NullPointerException.class);
    }

    @Test
    void namesTheElementOfAValueThatCannotBeRead() {
        assertThatThrownBy(() -> settlement("<ram:SpecifiedTradeSettlementHeaderMonetarySummation>"
                + "<ram:LineTotalAmount>12,50</ram:LineTotalAmount>"
                + "</ram:SpecifiedTradeSettlementHeaderMonetarySummation>"))
                .isInstanceOf(InvoiceFormatException.class).hasMessageContaining("<ram:LineTotalAmount>");
        assertThatThrownBy(() -> settlement("<ram:InvoiceCurrencyCode>Euro</ram:InvoiceCurrencyCode>"))
                .isInstanceOf(InvoiceFormatException.class).hasMessageContaining("<ram:InvoiceCurrencyCode>");
        assertThatThrownBy(() -> read("<rsm:ExchangedDocument><ram:IssueDateTime>"
                + "<udt:DateTimeString format=\"102\">2026130</udt:DateTimeString></ram:IssueDateTime>"
                + "</rsm:ExchangedDocument>"))
                .isInstanceOf(InvoiceFormatException.class).hasMessageContaining("'2026130'");
        assertThatThrownBy(() -> settlement("<ram:ApplicableTradeTax><ram:DueDateTypeCode>1</ram:DueDateTypeCode>"
                + "</ram:ApplicableTradeTax>"))
                .isInstanceOf(InvoiceFormatException.class).hasMessageContaining("'1'");
        assertThatThrownBy(() -> transaction("<ram:ApplicableHeaderTradeAgreement><ram:AdditionalReferencedDocument>"
                + "<ram:AttachmentBinaryObject mimeCode=\"\">QUJD</ram:AttachmentBinaryObject>"
                + "</ram:AdditionalReferencedDocument></ram:ApplicableHeaderTradeAgreement>"))
                .isInstanceOf(InvoiceFormatException.class).hasMessageContaining("<ram:AttachmentBinaryObject>");
        assertThatThrownBy(() -> transaction("<ram:ApplicableHeaderTradeAgreement><ram:AdditionalReferencedDocument>"
                + "<ram:AttachmentBinaryObject>A</ram:AttachmentBinaryObject>"
                + "</ram:AdditionalReferencedDocument></ram:ApplicableHeaderTradeAgreement>"))
                .isInstanceOf(InvoiceFormatException.class).hasMessageContaining("Base64");
    }

    @Test
    void readsDatesInBothForms() {
        Invoice basic = read("<rsm:ExchangedDocument><ram:IssueDateTime>"
                + "<udt:DateTimeString format=\"102\"> 20261204 </udt:DateTimeString></ram:IssueDateTime>"
                + "</rsm:ExchangedDocument>");
        Invoice iso = read("<rsm:ExchangedDocument><ram:IssueDateTime>"
                + "<udt:DateTimeString>2026-12-04</udt:DateTimeString></ram:IssueDateTime></rsm:ExchangedDocument>");
        Invoice none = read("<rsm:ExchangedDocument><ram:IssueDateTime><udt:DateTimeString/></ram:IssueDateTime>"
                + "<ram:IncludedNote/></rsm:ExchangedDocument>");

        assertThat(basic.issueDate()).isEqualTo(LocalDate.of(2026, 12, 4));
        assertThat(iso.issueDate()).isEqualTo(LocalDate.of(2026, 12, 4));
        assertThat(none.issueDate()).isNull();
        assertThat(none.notes()).isEmpty();
    }

    @Test
    void readsTheVatPointFromTheBreakdown() {
        Invoice invoice = settlement("<ram:ApplicableTradeTax><ram:TaxPointDate>"
                + "<udt:DateString format=\"102\">20261202</udt:DateString></ram:TaxPointDate>"
                + "<ram:DueDateTypeCode>72</ram:DueDateTypeCode></ram:ApplicableTradeTax>"
                + "<ram:ApplicableTradeTax><ram:TaxPointDate><udt:DateString/></ram:TaxPointDate>"
                + "</ram:ApplicableTradeTax>");

        assertThat(invoice.vatPointDate()).isEqualTo(LocalDate.of(2026, 12, 2));
        assertThat(invoice.vatPointDateCode()).isEqualTo(VatPointDateCode.PAYMENT_DATE);
        assertThat(invoice.vatBreakdowns()).hasSize(2);
        assertThat(invoice.vatBreakdowns().get(0).category()).isNull();
    }

    @Test
    void tellsTheTaxTotalsApart() {
        String one = "<ram:TaxTotalAmount currencyID=\"%s\">%s</ram:TaxTotalAmount>";
        String open = "<ram:InvoiceCurrencyCode>EUR</ram:InvoiceCurrencyCode>%s"
                + "<ram:SpecifiedTradeSettlementHeaderMonetarySummation>";
        String close = "</ram:SpecifiedTradeSettlementHeaderMonetarySummation>";
        String sek = "<ram:TaxCurrencyCode>SEK</ram:TaxCurrencyCode>";

        Invoice single = settlement(String.format(open, "") + String.format(one, "EUR", "19.00") + close);
        Invoice both = settlement(String.format(open, sek) + String.format(one, "EUR", "19.00")
                + String.format(one, "SEK", "200.00") + close);
        Invoice swapped = settlement(String.format(open, sek) + String.format(one, "SEK", "200.00")
                + String.format(one, "EUR", "19.00") + close);
        Invoice sameCurrency = settlement(String.format(open, "<ram:TaxCurrencyCode>EUR</ram:TaxCurrencyCode>")
                + String.format(one, "EUR", "19.00") + String.format(one, "EUR", "19.50") + close);

        assertThat(single.totals().totalVat()).isEqualTo(Amount.of("19.00"));
        assertThat(single.totals().totalVatInAccountingCurrency()).isNull();
        for (Invoice invoice : new Invoice[] {both, swapped}) {
            assertThat(invoice.vatAccountingCurrency()).isEqualTo(CurrencyCode.of("SEK"));
            assertThat(invoice.totals().totalVat()).isEqualTo(Amount.of("19.00"));
            assertThat(invoice.totals().totalVatInAccountingCurrency()).isEqualTo(Amount.of("200.00"));
        }
        assertThat(sameCurrency.totals().totalVat()).isEqualTo(Amount.of("19.00"));
        assertThat(sameCurrency.totals().totalVatInAccountingCurrency()).isEqualTo(Amount.of("19.50"));
    }

    @Test
    void tellsTheTaxTotalsApartByTheirCurrencyWithoutATaxCurrencyCode() {
        // MINIMUM has no TaxCurrencyCode, but a second VAT total in another currency is still BT-111.
        String one = "<ram:TaxTotalAmount currencyID=\"%s\">%s</ram:TaxTotalAmount>";
        String open = "<ram:InvoiceCurrencyCode>EUR</ram:InvoiceCurrencyCode>"
                + "<ram:SpecifiedTradeSettlementHeaderMonetarySummation>";
        String close = "</ram:SpecifiedTradeSettlementHeaderMonetarySummation>";

        Invoice inOrder = settlement(open + String.format(one, "EUR", "19.00") + String.format(one, "SEK", "200.00")
                + close);
        Invoice swapped = settlement(open + String.format(one, "SEK", "200.00") + String.format(one, "EUR", "19.00")
                + close);
        Invoice withoutCurrency = settlement(open + "<ram:TaxTotalAmount>19.00</ram:TaxTotalAmount>"
                + "<ram:TaxTotalAmount>200.00</ram:TaxTotalAmount>" + close);

        for (Invoice invoice : new Invoice[] {inOrder, swapped, withoutCurrency}) {
            assertThat(invoice.vatAccountingCurrency()).isNull();
            assertThat(invoice.totals().totalVat()).isEqualTo(Amount.of("19.00"));
            assertThat(invoice.totals().totalVatInAccountingCurrency()).isEqualTo(Amount.of("200.00"));
        }
    }

    @Test
    void readsTheChargeIndicatorAsAnXmlBoolean() {
        String allowanceCharge = "<ram:SpecifiedTradeAllowanceCharge><ram:ChargeIndicator>"
                + "<udt:Indicator>%s</udt:Indicator></ram:ChargeIndicator>"
                + "<ram:ActualAmount>10.00</ram:ActualAmount></ram:SpecifiedTradeAllowanceCharge>";

        Invoice invoice = settlement(String.format(allowanceCharge, "1") + String.format(allowanceCharge, " true ")
                + String.format(allowanceCharge, "0") + String.format(allowanceCharge, "\n false\n"));

        assertThat(invoice.charges()).hasSize(2);
        assertThat(invoice.allowances()).hasSize(2);
        assertThatThrownBy(() -> settlement(String.format(allowanceCharge, "yes")))
                .isInstanceOf(InvoiceFormatException.class).hasMessageContaining("'yes'");
        assertThatThrownBy(() -> settlement(String.format(allowanceCharge, "TRUE")))
                .isInstanceOf(InvoiceFormatException.class).hasMessageContaining("true, false, 1 and 0");
        assertThatThrownBy(() -> settlement("<ram:SpecifiedTradeAllowanceCharge>"
                + "<ram:ActualAmount>10.00</ram:ActualAmount></ram:SpecifiedTradeAllowanceCharge>"))
                .isInstanceOf(InvoiceFormatException.class).hasMessageContaining("no <udt:Indicator>");
        assertThat(transaction("<ram:IncludedSupplyChainTradeLineItem><ram:SpecifiedLineTradeSettlement>"
                + String.format(allowanceCharge, "1") + "</ram:SpecifiedLineTradeSettlement>"
                + "</ram:IncludedSupplyChainTradeLineItem>").lines().get(0).charges()).hasSize(1);
    }

    @Test
    void readsNoSurchargeOnTheGrossPriceAsADiscount() {
        String line = "<ram:IncludedSupplyChainTradeLineItem><ram:SpecifiedLineTradeAgreement>"
                + "<ram:GrossPriceProductTradePrice><ram:ChargeAmount>10.00</ram:ChargeAmount>%s"
                + "</ram:GrossPriceProductTradePrice>"
                + "<ram:NetPriceProductTradePrice><ram:ChargeAmount>%s</ram:ChargeAmount>"
                + "</ram:NetPriceProductTradePrice></ram:SpecifiedLineTradeAgreement>"
                + "</ram:IncludedSupplyChainTradeLineItem>";
        String applied = "<ram:AppliedTradeAllowanceCharge><ram:ChargeIndicator><udt:Indicator>%s</udt:Indicator>"
                + "</ram:ChargeIndicator><ram:ActualAmount>%s</ram:ActualAmount></ram:AppliedTradeAllowanceCharge>";

        PriceDetails surcharge = transaction(String.format(line, String.format(applied, "true", "2.00"), "12.00"))
                .lines().get(0).price();
        PriceDetails discounts = transaction(String.format(line, String.format(applied, "false", "1.00")
                + String.format(applied, "0", "0.50"), "8.50")).lines().get(0).price();
        PriceDetails mixed = transaction(String.format(line, String.format(applied, "false", "1.00")
                + String.format(applied, "1", "0.50"), "9.50")).lines().get(0).price();

        assertThat(surcharge.netPrice()).isEqualTo(UnitPrice.of("12.00"));
        assertThat(surcharge.grossPrice()).isNull();
        assertThat(surcharge.discount()).isNull();
        assertThat(discounts.grossPrice()).isEqualTo(UnitPrice.of("10.00"));
        assertThat(discounts.discount()).isEqualTo(UnitPrice.of("1.50"));
        assertThat(mixed.netPrice()).isEqualTo(UnitPrice.of("9.50"));
        assertThat(mixed.grossPrice()).isNull();
        assertThat(mixed.discount()).isNull();
    }

    @Test
    void keepsANoteWithASubjectButNoText() {
        Invoice invoice = read("<rsm:ExchangedDocument>"
                + "<ram:IncludedNote><ram:Content/><ram:SubjectCode>REG</ram:SubjectCode></ram:IncludedNote>"
                + "<ram:IncludedNote><ram:SubjectCode>AAI</ram:SubjectCode></ram:IncludedNote>"
                + "<ram:IncludedNote><ram:Content> </ram:Content></ram:IncludedNote>"
                + "</rsm:ExchangedDocument>");

        assertThat(invoice.notes()).containsExactly(InvoiceNote.of("", "REG"), InvoiceNote.of("", "AAI"));
    }

    @Test
    void ignoresElementsOfOtherNamespaces() {
        Invoice invoice = read("<rsm:ExchangedDocument xmlns:x=\"urn:example:extension\">"
                + "<x:ID>FORGED</x:ID><ram:ID>2026-1</ram:ID>"
                + "<x:IncludedNote><ram:Content>Hidden</ram:Content></x:IncludedNote>"
                + "<ram:IncludedNote><x:Content>Forged</x:Content><ram:Content>Real</ram:Content></ram:IncludedNote>"
                + "<IncludedNote><ram:Content>No namespace</ram:Content></IncludedNote>"
                + "</rsm:ExchangedDocument>");
        Invoice plain = read("<rsm:ExchangedDocument><ram:ID>2026-1</ram:ID>"
                + "<ram:IncludedNote><ram:Content>Real</ram:Content></ram:IncludedNote></rsm:ExchangedDocument>");

        assertThat(invoice.number()).isEqualTo("2026-1");
        assertThat(invoice.notes()).containsExactly(InvoiceNote.of("Real"));
        assertThat(invoice).isEqualTo(plain);
    }

    @Test
    void readsPartyVariants() {
        Invoice invoice = transaction("<ram:ApplicableHeaderTradeAgreement>"
                + "<ram:SellerTradeParty><ram:ID/><ram:GlobalID/><ram:DefinedTradeContact>"
                + "<ram:DepartmentName>Sales</ram:DepartmentName></ram:DefinedTradeContact>"
                + "<ram:URIUniversalCommunication><ram:URIID/></ram:URIUniversalCommunication>"
                + "<ram:SpecifiedTaxRegistration/>"
                + "<ram:SpecifiedTaxRegistration><ram:ID schemeID=\"XX\">1</ram:ID></ram:SpecifiedTaxRegistration>"
                + "</ram:SellerTradeParty>"
                + "<ram:BuyerTradeParty><ram:GlobalID schemeID=\"0088\">4000001123452</ram:GlobalID>"
                + "</ram:BuyerTradeParty>"
                + "<ram:SellerTaxRepresentativeTradeParty><ram:Name>Rep</ram:Name>"
                + "</ram:SellerTaxRepresentativeTradeParty>"
                + "</ram:ApplicableHeaderTradeAgreement>");

        assertThat(invoice.seller().identifiers()).isEmpty();
        assertThat(invoice.seller().contact().contactPoint()).isEqualTo("Sales");
        assertThat(invoice.seller().electronicAddress()).isNull();
        assertThat(invoice.seller().vatIdentifier()).isNull();
        assertThat(invoice.buyer().identifier()).isEqualTo(Identifier.of("4000001123452", "0088"));
        assertThat(invoice.sellerTaxRepresentative().name()).isEqualTo("Rep");
    }

    @Test
    void readsReferencedDocumentsByTheirType() {
        Invoice invoice = transaction("<ram:ApplicableHeaderTradeAgreement>"
                + "<ram:AdditionalReferencedDocument><ram:IssuerAssignedID>LOT</ram:IssuerAssignedID>"
                + "<ram:TypeCode>50</ram:TypeCode></ram:AdditionalReferencedDocument>"
                + "<ram:AdditionalReferencedDocument><ram:TypeCode>130</ram:TypeCode>"
                + "</ram:AdditionalReferencedDocument>"
                + "<ram:AdditionalReferencedDocument><ram:IssuerAssignedID>DOC</ram:IssuerAssignedID>"
                + "<ram:AttachmentBinaryObject filename=\"a.bin\">QUJD\n</ram:AttachmentBinaryObject>"
                + "</ram:AdditionalReferencedDocument>"
                + "<ram:AdditionalReferencedDocument><ram:IssuerAssignedID>EMPTY</ram:IssuerAssignedID>"
                + "<ram:AttachmentBinaryObject/></ram:AdditionalReferencedDocument>"
                + "</ram:ApplicableHeaderTradeAgreement>");

        assertThat(invoice.tenderOrLotReference()).isEqualTo("LOT");
        assertThat(invoice.invoicedObjectIdentifier()).isNull();
        assertThat(invoice.additionalDocuments()).hasSize(2);
        assertThat(invoice.additionalDocuments().get(0).attachment().content()).containsExactly('A', 'B', 'C');
        assertThat(invoice.additionalDocuments().get(0).attachment().mimeCode()).isNull();
        assertThat(invoice.additionalDocuments().get(1).attachment()).isNull();
    }

    @Test
    void readsPaymentVariants() {
        PaymentInstructions onlyMandate = settlement("<ram:SpecifiedTradePaymentTerms>"
                + "<ram:DirectDebitMandateID>M-1</ram:DirectDebitMandateID></ram:SpecifiedTradePaymentTerms>")
                .paymentInstructions();
        PaymentInstructions accounts = settlement("<ram:SpecifiedTradeSettlementPaymentMeans>"
                + "<ram:ApplicableTradeSettlementFinancialCard/>"
                + "<ram:PayeePartyCreditorFinancialAccount><ram:ProprietaryID>12345</ram:ProprietaryID>"
                + "</ram:PayeePartyCreditorFinancialAccount></ram:SpecifiedTradeSettlementPaymentMeans>"
                + "<ram:SpecifiedTradeSettlementPaymentMeans><ram:TypeCode>30</ram:TypeCode>"
                + "<ram:PayeeSpecifiedCreditorFinancialInstitution><ram:BICID>BYLADEM1001</ram:BICID>"
                + "</ram:PayeeSpecifiedCreditorFinancialInstitution></ram:SpecifiedTradeSettlementPaymentMeans>")
                .paymentInstructions();

        assertThat(onlyMandate.directDebit().mandateReference()).isEqualTo("M-1");
        assertThat(onlyMandate.paymentMeansTypeCode()).isNull();
        assertThat(accounts.paymentMeansTypeCode()).isEqualTo("30");
        assertThat(accounts.paymentCard()).isNull();
        assertThat(accounts.directDebit()).isNull();
        assertThat(accounts.creditTransfers()).containsExactly(
                CreditTransfer.builder().accountIdentifier("12345").build(),
                CreditTransfer.builder().serviceProviderIdentifier("BYLADEM1001").build());
        assertThat(settlement("<ram:SpecifiedTradePaymentTerms/>").paymentInstructions()).isNull();
        assertThat(settlement("<ram:PaymentReference>R</ram:PaymentReference>").paymentInstructions()
                .remittanceInformation()).isEqualTo("R");
        assertThat(settlement("<ram:CreditorReferenceID>C</ram:CreditorReferenceID>").paymentInstructions()
                .directDebit().creditorIdentifier()).isEqualTo("C");
    }

    @Test
    void readsLineVariantsAndIgnoresWhatTheModelDoesNotKnow() {
        Invoice invoice = transaction("<ram:IncludedSupplyChainTradeLineItem>"
                + "<ram:SpecifiedTradeProduct><ram:BatchID>ignored</ram:BatchID>"
                + "<ram:ApplicableProductCharacteristic/><ram:DesignatedProductClassification/>"
                + "<ram:DesignatedProductClassification><ram:ClassCode/></ram:DesignatedProductClassification>"
                + "</ram:SpecifiedTradeProduct>"
                + "<ram:SpecifiedLineTradeAgreement><ram:GrossPriceProductTradePrice>"
                + "<ram:ChargeAmount>5</ram:ChargeAmount><ram:BasisQuantity unitCode=\"C62\">10</ram:BasisQuantity>"
                + "</ram:GrossPriceProductTradePrice></ram:SpecifiedLineTradeAgreement>"
                + "<ram:SpecifiedLineTradeSettlement><ram:ApplicableTradeTax/>"
                + "<ram:BillingSpecifiedPeriod/>"
                + "<ram:AdditionalReferencedDocument><ram:IssuerAssignedID>X</ram:IssuerAssignedID>"
                + "<ram:TypeCode>916</ram:TypeCode></ram:AdditionalReferencedDocument>"
                + "</ram:SpecifiedLineTradeSettlement></ram:IncludedSupplyChainTradeLineItem>"
                + "<ram:IncludedSupplyChainTradeLineItem><ram:SpecifiedLineTradeAgreement/>"
                + "</ram:IncludedSupplyChainTradeLineItem>"
                + "<ram:ApplicableHeaderTradeDelivery><ram:ShipToTradeParty><ram:Name>Dock</ram:Name>"
                + "</ram:ShipToTradeParty></ram:ApplicableHeaderTradeDelivery>");

        assertThat(invoice.lines()).hasSize(2);
        assertThat(invoice.lines().get(0).item().attributes()).isEmpty();
        assertThat(invoice.lines().get(0).item().classifications()).isEmpty();
        assertThat(invoice.lines().get(0).price().grossPrice().toPlainString()).isEqualTo("5");
        assertThat(invoice.lines().get(0).price().netPrice()).isNull();
        assertThat(invoice.lines().get(0).price().baseQuantityUnitCode()).isEqualTo("C62");
        assertThat(invoice.lines().get(0).vat()).isNull();
        assertThat(invoice.lines().get(0).period()).isNull();
        assertThat(invoice.lines().get(0).objectIdentifier()).isNull();
        assertThat(invoice.lines().get(1).price()).isNull();
        assertThat(invoice.delivery().deliverToPartyName()).isEqualTo("Dock");
        assertThat(invoice.delivery().invoicingPeriod()).isNull();
    }

    @Test
    void readsSubLinesAndLogisticsCharges() {
        Invoice invoice = transaction("<ram:IncludedSupplyChainTradeLineItem><ram:AssociatedDocumentLineDocument>"
                + "<ram:LineID>2</ram:LineID><ram:ParentLineID>1</ram:ParentLineID>"
                + "<ram:LineStatusReasonCode>INFORMATION</ram:LineStatusReasonCode>"
                + "</ram:AssociatedDocumentLineDocument></ram:IncludedSupplyChainTradeLineItem>"
                + "<ram:ApplicableHeaderTradeSettlement><ram:SpecifiedLogisticsServiceCharge>"
                + "<ram:Description>Fracht</ram:Description><ram:AppliedAmount>12.50</ram:AppliedAmount>"
                + "<ram:AppliedTradeTax><ram:TypeCode>VAT</ram:TypeCode><ram:CategoryCode>S</ram:CategoryCode>"
                + "<ram:RateApplicablePercent>7</ram:RateApplicablePercent></ram:AppliedTradeTax>"
                + "</ram:SpecifiedLogisticsServiceCharge></ram:ApplicableHeaderTradeSettlement>");

        assertThat(invoice.lines().get(0).parentIdentifier()).isEqualTo("1");
        assertThat(invoice.lines().get(0).subtype()).isEqualTo(LineSubtype.INFORMATION);
        assertThat(invoice.logisticsServiceCharges()).containsExactly(LogisticsServiceCharge.of("Fracht",
                Amount.of("12.50"), VatCategory.STANDARD_RATE, Percentage.of("7")));
    }

    @Test
    void refusesUnknownSubtypesAndIncompleteLogisticsCharges() {
        assertThatThrownBy(() -> transaction("<ram:IncludedSupplyChainTradeLineItem>"
                + "<ram:AssociatedDocumentLineDocument><ram:LineStatusReasonCode>TOTAL</ram:LineStatusReasonCode>"
                + "</ram:AssociatedDocumentLineDocument></ram:IncludedSupplyChainTradeLineItem>"))
                .isInstanceOf(InvoiceFormatException.class).hasMessageContaining("'TOTAL'");
        assertThatThrownBy(() -> settlement("<ram:SpecifiedLogisticsServiceCharge>"
                + "<ram:Description>Fracht</ram:Description></ram:SpecifiedLogisticsServiceCharge>"))
                .isInstanceOf(InvoiceFormatException.class).hasMessageContaining("SpecifiedLogisticsServiceCharge");
    }

    @Test
    void readsAllPaymentTerms() {
        String terms = "<ram:SpecifiedTradePaymentTerms><ram:Description>%s</ram:Description>"
                + "<ram:DueDateDateTime><udt:DateTimeString format=\"102\">%s</udt:DateTimeString>"
                + "</ram:DueDateDateTime>%s</ram:SpecifiedTradePaymentTerms>";
        String discount = "<ram:ApplicableTradePaymentDiscountTerms><ram:CalculationPercent>2</ram:CalculationPercent>"
                + "</ram:ApplicableTradePaymentDiscountTerms>";
        Invoice invoice = settlement(String.format(terms, "2 % Skonto bis 10.12.", "20261210", discount)
                + String.format(terms, "30 Tage netto", "20261231",
                        "<ram:DirectDebitMandateID>M-1</ram:DirectDebitMandateID>"));

        assertThat(invoice.paymentTerms()).isEqualTo("2 % Skonto bis 10.12.\n30 Tage netto");
        assertThat(invoice.paymentDueDate()).isEqualTo(LocalDate.of(2026, 12, 31));
        assertThat(invoice.paymentInstructions().directDebit().mandateReference()).isEqualTo("M-1");
    }

    @Test
    void takesTheLatestDateWhenEveryTermHasADiscount() {
        String terms = "<ram:SpecifiedTradePaymentTerms><ram:DueDateDateTime>"
                + "<udt:DateTimeString format=\"102\">%s</udt:DateTimeString></ram:DueDateDateTime>"
                + "<ram:ApplicableTradePaymentDiscountTerms/></ram:SpecifiedTradePaymentTerms>";
        Invoice invoice = settlement(String.format(terms, "20261220") + String.format(terms, "20261210"));

        assertThat(invoice.paymentTerms()).isNull();
        assertThat(invoice.paymentDueDate()).isEqualTo(LocalDate.of(2026, 12, 20));
    }

    @Test
    void takesTheFirstPaymentMeansCodeAndTheAccountsOfAll() {
        String means = "<ram:SpecifiedTradeSettlementPaymentMeans><ram:TypeCode>%s</ram:TypeCode>"
                + "<ram:Information>%s</ram:Information><ram:PayeePartyCreditorFinancialAccount>"
                + "<ram:IBANID>%s</ram:IBANID></ram:PayeePartyCreditorFinancialAccount>"
                + "</ram:SpecifiedTradeSettlementPaymentMeans>";
        Invoice invoice = settlement(String.format(means, "58", "SEPA", "DE02120300000000202051")
                + String.format(means, "30", "Transfer", "AT611904300234573201"));

        assertThat(invoice.paymentInstructions().paymentMeansTypeCode()).isEqualTo("58");
        assertThat(invoice.paymentInstructions().paymentMeansText()).isEqualTo("SEPA");
        assertThat(invoice.paymentInstructions().creditTransfers()).hasSize(2);
    }

    @Test
    void addsNoSecondLineBreakBetweenPaymentTerms() {
        Invoice invoice = settlement("<ram:SpecifiedTradePaymentTerms><ram:Description>#SKONTO#TAGE=7#PROZENT=2.00#\n"
                + "</ram:Description></ram:SpecifiedTradePaymentTerms><ram:SpecifiedTradePaymentTerms>"
                + "<ram:Description>30 Tage netto</ram:Description></ram:SpecifiedTradePaymentTerms>");

        assertThat(invoice.paymentTerms()).isEqualTo("#SKONTO#TAGE=7#PROZENT=2.00#\n30 Tage netto");
    }

    @Test
    void neverTakesTheDiscountDeadlineWhileANetTermExists() {
        Invoice invoice = settlement("<ram:SpecifiedTradePaymentTerms><ram:DueDateDateTime>"
                + "<udt:DateTimeString format=\"102\">20261210</udt:DateTimeString></ram:DueDateDateTime>"
                + "<ram:ApplicableTradePaymentDiscountTerms/></ram:SpecifiedTradePaymentTerms>"
                + "<ram:SpecifiedTradePaymentTerms><ram:Description>30 Tage netto</ram:Description>"
                + "</ram:SpecifiedTradePaymentTerms>");

        assertThat(invoice.paymentDueDate()).isNull();
        assertThat(invoice.paymentTerms()).isEqualTo("30 Tage netto");
    }
}
