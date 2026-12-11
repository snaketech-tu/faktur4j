package eu.snaketech.faktur4j.cii;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import eu.snaketech.faktur4j.core.io.InvoiceFormatException;
import eu.snaketech.faktur4j.core.model.AdditionalDocument;
import eu.snaketech.faktur4j.core.model.Attachment;
import eu.snaketech.faktur4j.core.model.CreditTransfer;
import eu.snaketech.faktur4j.core.model.DirectDebit;
import eu.snaketech.faktur4j.core.model.Identifier;
import eu.snaketech.faktur4j.core.model.Invoice;
import eu.snaketech.faktur4j.core.model.InvoiceLine;
import eu.snaketech.faktur4j.core.model.InvoiceNote;
import eu.snaketech.faktur4j.core.model.Payee;
import eu.snaketech.faktur4j.core.model.PaymentInstructions;
import eu.snaketech.faktur4j.core.model.PrecedingInvoiceReference;
import eu.snaketech.faktur4j.core.model.PriceDetails;
import eu.snaketech.faktur4j.core.model.Profile;
import eu.snaketech.faktur4j.core.model.Seller;
import eu.snaketech.faktur4j.core.samples.SampleInvoices;
import eu.snaketech.faktur4j.core.types.Quantity;
import eu.snaketech.faktur4j.core.types.UnitPrice;
import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

class CiiWriterTest {

    private static String compact(Invoice invoice) {
        return CiiWriter.create().indent(false).toXml(invoice);
    }

    @Test
    void refusesThirdPartyPaymentsWhichOnlyUblHas() {
        assertThatThrownBy(() -> CiiWriter.create().toBytes(SampleInvoices.xrechnungExtension()))
                .isInstanceOf(InvoiceFormatException.class)
                .hasMessageContaining("BG-DEX-09");
    }

    @Test
    void writesTheSameDocumentToAStreamAStringAndBytes() {
        Invoice invoice = SampleInvoices.standard();
        ByteArrayOutputStream out = new ByteArrayOutputStream();

        CiiWriter.create().write(invoice, out);

        assertThat(out.toByteArray()).isEqualTo(CiiWriter.create().toBytes(invoice));
        assertThat(CiiWriter.create().toXml(invoice))
                .isEqualTo(new String(out.toByteArray(), StandardCharsets.UTF_8))
                .startsWith("<?xml version=\"1.0\" encoding=\"UTF-8\"?>\n<rsm:CrossIndustryInvoice ")
                .contains("\n  <rsm:ExchangedDocument>\n    <ram:ID>2026-1001</ram:ID>");
        assertThat(compact(invoice)).doesNotContain("> ").contains("<ram:ID>2026-1001</ram:ID><ram:TypeCode>");
        assertThat(CiiWriter.create().indent(false).indent(true)).isSameAs(CiiWriter.create());
    }

    @Test
    void writesAnEmptyInvoiceWithTheElementsTheSchemaRequires() {
        assertThat(compact(Invoice.builder().build())).endsWith("<rsm:SupplyChainTradeTransaction>"
                + "<ram:ApplicableHeaderTradeDelivery/></rsm:SupplyChainTradeTransaction></rsm:CrossIndustryInvoice>");
    }

    @Test
    void refusesNullAndCharactersThatXmlCannotHold() {
        Invoice broken = SampleInvoices.standard().toBuilder().number("A\u0000B").build();

        assertThatThrownBy(() -> CiiWriter.create().toBytes(null)).isInstanceOf(NullPointerException.class);
        assertThatThrownBy(() -> CiiWriter.create().write(broken, null)).isInstanceOf(NullPointerException.class);
        assertThatThrownBy(() -> CiiWriter.create().toBytes(broken)).isInstanceOf(InvoiceFormatException.class)
                .hasMessageContaining("<ram:ID>");
    }

    @Test
    void writesTheVatPointDateOnlyOnce() {
        String xml = compact(SampleInvoices.vatPointDateTwoRates());

        assertThat(xml.split("<ram:ApplicableTradeTax><ram:CalculatedAmount>", -1)).hasSize(3);
        assertThat(xml.split("<ram:TaxPointDate>", -1)).hasSize(2);
        assertThat(CiiReader.create().read(xml.getBytes(StandardCharsets.UTF_8)).vatPointDate())
                .isEqualTo(SampleInvoices.vatPointDateTwoRates().vatPointDate());
    }

    @Test
    void refusesMoreThanOnePrecedingInvoiceBecauseTheSchemaHoldsOne() {
        Invoice one = SampleInvoices.creditNote();
        Invoice two = one.toBuilder().addPrecedingInvoice(PrecedingInvoiceReference.of("2026-0998")).build();

        assertThat(compact(one)).contains("<ram:InvoiceReferencedDocument><ram:IssuerAssignedID>2026-1001");
        assertThatThrownBy(() -> CiiWriter.create().toBytes(two)).isInstanceOf(InvoiceFormatException.class)
                .hasMessageContaining("one preceding invoice (BG-3) only, but the invoice refers to 2");
    }

    @Test
    void writesAccountsAsIbanOrProprietaryIdentifier() {
        Invoice invoice = SampleInvoices.standard().toBuilder().paymentInstructions(PaymentInstructions.builder()
                .paymentMeansTypeCode("30")
                .addCreditTransfer(CreditTransfer.builder().accountIdentifier("de02 1203 0000 0000 2020 51").build())
                .addCreditTransfer(CreditTransfer.builder().accountIdentifier("12345-678").build())
                .addCreditTransfer(CreditTransfer.builder().accountName("Name only").build())
                .build()).build();

        String xml = compact(invoice);

        assertThat(xml).contains("<ram:IBANID>de02 1203 0000 0000 2020 51</ram:IBANID>")
                .contains("<ram:ProprietaryID>12345-678</ram:ProprietaryID>")
                .contains("<ram:AccountName>Name only</ram:AccountName>");
        assertThat(xml.split("<ram:SpecifiedTradeSettlementPaymentMeans>", -1)).hasSize(4);
    }

    @Test
    void writesASepaIdentifierOfSellerOrPayeeAsCreditorReference() {
        Invoice base = SampleInvoices.standard();
        Seller seller = base.seller().toBuilder().addIdentifier(Identifier.of("DE98ZZZ09999999999", "SEPA")).build();
        Invoice fromSeller = base.toBuilder().seller(seller).build();
        Invoice fromPayee = base.toBuilder().payee(Payee.builder().name("Payee")
                .identifier(Identifier.of("DE11ZZZ01111111111", "SEPA")).build()).build();
        Invoice fromDebit = fromSeller.toBuilder().paymentInstructions(PaymentInstructions.builder()
                .paymentMeansTypeCode("59")
                .directDebit(DirectDebit.builder().creditorIdentifier("DE22ZZZ02222222222").build()).build()).build();
        Invoice payeeWithoutIdentifier = base.toBuilder().payee(Payee.builder().name("Payee").build())
                .paymentInstructions(PaymentInstructions.builder().paymentMeansTypeCode("59")
                        .directDebit(DirectDebit.builder().mandateReference("M").build()).build()).build();

        assertThat(compact(fromSeller)).doesNotContain("schemeID=\"SEPA\"")
                .contains("<ram:CreditorReferenceID>DE98ZZZ09999999999</ram:CreditorReferenceID>");
        assertThat(compact(fromPayee)).doesNotContain("schemeID=\"SEPA\"")
                .contains("<ram:CreditorReferenceID>DE11ZZZ01111111111</ram:CreditorReferenceID>");
        assertThat(compact(fromDebit))
                .contains("<ram:CreditorReferenceID>DE22ZZZ02222222222</ram:CreditorReferenceID>");
        assertThat(compact(payeeWithoutIdentifier)).doesNotContain("CreditorReferenceID");
    }

    @Test
    void writesPartialGroups() {
        Invoice invoice = Invoice.builder()
                .addAdditionalDocument(AdditionalDocument.builder().reference("D")
                        .attachment(Attachment.of(new byte[] {1}, null, null)).build())
                .addLine(InvoiceLine.builder()
                        .quantity(Quantity.ONE)
                        .price(PriceDetails.builder().grossPrice(UnitPrice.of("2")).build())
                        .build())
                .addLine(InvoiceLine.builder().build())
                .build();

        String xml = compact(invoice);

        assertThat(xml).contains("<ram:AttachmentBinaryObject>AQ==</ram:AttachmentBinaryObject>")
                .contains("<ram:BilledQuantity>1</ram:BilledQuantity>")
                .contains("<ram:GrossPriceProductTradePrice><ram:ChargeAmount>2</ram:ChargeAmount>"
                        + "</ram:GrossPriceProductTradePrice>")
                .doesNotContain("NetPriceProductTradePrice");
    }

    /** A note from UBL such as "#REG#" has a subject code but no text; the schema still wants the content. */
    @ParameterizedTest
    @EnumSource(value = Profile.class, names = {"BASIC_WL", "BASIC", "EN16931"})
    void writesTheContentOfANoteWithoutText(Profile profile) {
        Invoice invoice = SampleInvoices.standard().toBuilder()
                .notes(Arrays.asList(InvoiceNote.of("", "REG"), InvoiceNote.of(""), InvoiceNote.of("Text", "AAI")))
                .build();

        byte[] xml = CiiWriter.create().profile(profile).toBytes(invoice);

        assertThat(new String(xml, StandardCharsets.UTF_8)).contains("<ram:Content/>");
        assertThat(FacturXValidator.errors(xml, profile)).isEmpty();
        assertThat(CiiReader.create().read(xml).notes())
                .containsExactly(InvoiceNote.of("", "REG"), InvoiceNote.of("Text", "AAI"));
    }
}
