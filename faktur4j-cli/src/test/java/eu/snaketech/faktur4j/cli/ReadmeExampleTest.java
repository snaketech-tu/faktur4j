package eu.snaketech.faktur4j.cli;

import static org.assertj.core.api.Assertions.assertThat;

import eu.snaketech.faktur4j.cii.CiiReader;
import eu.snaketech.faktur4j.cii.CiiWriter;
import eu.snaketech.faktur4j.core.calc.InvoiceCalculator;
import eu.snaketech.faktur4j.core.model.Buyer;
import eu.snaketech.faktur4j.core.model.Contact;
import eu.snaketech.faktur4j.core.model.CreditTransfer;
import eu.snaketech.faktur4j.core.model.DeliveryInformation;
import eu.snaketech.faktur4j.core.model.ElectronicAddress;
import eu.snaketech.faktur4j.core.model.Invoice;
import eu.snaketech.faktur4j.core.model.InvoiceLine;
import eu.snaketech.faktur4j.core.model.ItemInformation;
import eu.snaketech.faktur4j.core.model.LineVatInformation;
import eu.snaketech.faktur4j.core.model.PaymentInstructions;
import eu.snaketech.faktur4j.core.model.PostalAddress;
import eu.snaketech.faktur4j.core.model.PriceDetails;
import eu.snaketech.faktur4j.core.model.ProcessControl;
import eu.snaketech.faktur4j.core.model.Seller;
import eu.snaketech.faktur4j.core.model.Specification;
import eu.snaketech.faktur4j.core.model.VatCategory;
import eu.snaketech.faktur4j.core.rules.BusinessRules;
import eu.snaketech.faktur4j.core.rules.ValidationResult;
import eu.snaketech.faktur4j.core.types.CurrencyCode;
import eu.snaketech.faktur4j.core.types.Percentage;
import eu.snaketech.faktur4j.core.types.Quantity;
import eu.snaketech.faktur4j.core.types.UnitPrice;
import eu.snaketech.faktur4j.pdf.HybridPdfReader;
import eu.snaketech.faktur4j.pdf.HybridPdfWriter;
import eu.snaketech.faktur4j.pdf.render.InvoiceRenderer;
import eu.snaketech.faktur4j.ubl.UblReader;
import eu.snaketech.faktur4j.ubl.UblWriter;
import eu.snaketech.faktur4j.verapdf.PdfAValidator;
import java.time.LocalDate;
import org.junit.jupiter.api.Test;

/**
 * The Java example of the README, so that what the README shows compiles and gives a valid invoice.
 * Keep the two in step.
 */
class ReadmeExampleTest {

    @Test
    void theExampleOfTheReadmeGivesAValidXRechnungAndHybridPdf() {
        Invoice draft = Invoice.builder()
                .number("2026-0001")
                .issueDate(LocalDate.of(2026, 12, 4))
                .typeCode("380")
                .currency(CurrencyCode.EUR)
                .buyerReference("04011000-12345-03")
                .processControl(ProcessControl.of(Specification.XRECHNUNG_3_0, Specification.PEPPOL_BILLING_PROCESS))
                .delivery(DeliveryInformation.builder().actualDeliveryDate(LocalDate.of(2026, 12, 1)).build())
                .seller(Seller.builder()
                        .name("Seller GmbH")
                        .vatIdentifier("DE123456789")
                        .electronicAddress(ElectronicAddress.of("invoice@seller.example", "EM"))
                        .postalAddress(PostalAddress.builder()
                                .addressLine1("Musterstraße 1").postCode("10115").city("Berlin").countryCode("DE")
                                .build())
                        .contact(Contact.builder()
                                .contactPoint("Sales").telephone("+49 30 1234567").email("sales@seller.example")
                                .build())
                        .build())
                .buyer(Buyer.builder()
                        .name("Buyer AG")
                        .electronicAddress(ElectronicAddress.of("invoice@buyer.example", "EM"))
                        .postalAddress(PostalAddress.builder()
                                .addressLine1("Rathausplatz 1").postCode("50667").city("Köln").countryCode("DE")
                                .build())
                        .build())
                .paymentInstructions(PaymentInstructions.builder()
                        .paymentMeansTypeCode("58")
                        .addCreditTransfer(CreditTransfer.builder().accountIdentifier("DE02120300000000202051").build())
                        .build())
                .addLine(InvoiceLine.builder()
                        .identifier("1")
                        .quantity(Quantity.of("2"))
                        .unitCode("H87")
                        .price(PriceDetails.builder().netPrice(UnitPrice.of("50.00")).build())
                        .vat(LineVatInformation.of(VatCategory.STANDARD_RATE, Percentage.of("19")))
                        .item(ItemInformation.builder().name("Office chair").build())
                        .build())
                .build();

        // Line amounts, VAT breakdown and totals
        Invoice invoice = InvoiceCalculator.en16931().calculate(draft);

        // EN16931, the code lists and, because the invoice says it is one, XRechnung
        ValidationResult result = BusinessRules.matching(invoice).check(invoice);
        assertThat(result.issues()).isEmpty();
        assertThat(result.isValid()).isTrue();

        byte[] cii = CiiWriter.create().toBytes(invoice);
        byte[] ubl = UblWriter.create().toBytes(invoice);

        byte[] visible = InvoiceRenderer.create().render(invoice);
        byte[] hybrid = HybridPdfWriter.create().embed(visible, cii);

        Invoice fromPdf = CiiReader.create().read(HybridPdfReader.create().extract(hybrid).xml());
        Invoice fromUbl = UblReader.create().read(ubl);

        assertThat(fromPdf).isEqualTo(invoice);
        assertThat(fromUbl).isEqualTo(invoice);
        assertThat(invoice.totals().amountDueForPayment().toString()).isEqualTo("119.00");
        assertThat(PdfAValidator.create().validate(hybrid).isCompliant()).isTrue();
    }
}
