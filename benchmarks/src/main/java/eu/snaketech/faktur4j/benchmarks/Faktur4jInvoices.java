package eu.snaketech.faktur4j.benchmarks;

import eu.snaketech.faktur4j.core.model.Buyer;
import eu.snaketech.faktur4j.core.model.Contact;
import eu.snaketech.faktur4j.core.model.CreditTransfer;
import eu.snaketech.faktur4j.core.model.DeliveryInformation;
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
import eu.snaketech.faktur4j.core.types.CurrencyCode;
import eu.snaketech.faktur4j.core.types.Percentage;
import eu.snaketech.faktur4j.core.types.Quantity;
import eu.snaketech.faktur4j.core.types.UnitPrice;

/** Builds the {@link Scenario} with the faktur4j model. */
final class Faktur4jInvoices {

    private Faktur4jInvoices() {
    }

    /** The invoice as an application hands it over: without totals and VAT breakdown. */
    static Invoice draft(int lines) {
        Invoice.Builder invoice = Invoice.builder()
                .number(Scenario.NUMBER)
                .issueDate(Scenario.ISSUE_DATE)
                .typeCode("380")
                .currency(CurrencyCode.of(Scenario.CURRENCY))
                .buyerReference(Scenario.BUYER_REFERENCE)
                .paymentDueDate(Scenario.DUE_DATE)
                .processControl(ProcessControl.of(Specification.EN16931))
                .delivery(DeliveryInformation.builder().actualDeliveryDate(Scenario.DELIVERY_DATE).build())
                .seller(Seller.builder()
                        .name(Scenario.SELLER_NAME)
                        .vatIdentifier(Scenario.SELLER_VAT_ID)
                        .postalAddress(PostalAddress.builder()
                                .addressLine1(Scenario.SELLER_STREET)
                                .postCode(Scenario.SELLER_POST_CODE)
                                .city(Scenario.SELLER_CITY)
                                .countryCode(Scenario.SELLER_COUNTRY)
                                .build())
                        .contact(Contact.builder()
                                .contactPoint(Scenario.SELLER_CONTACT)
                                .telephone(Scenario.SELLER_PHONE)
                                .email(Scenario.SELLER_EMAIL)
                                .build())
                        .build())
                .buyer(Buyer.builder()
                        .name(Scenario.BUYER_NAME)
                        .vatIdentifier(Scenario.BUYER_VAT_ID)
                        .postalAddress(PostalAddress.builder()
                                .addressLine1(Scenario.BUYER_STREET)
                                .postCode(Scenario.BUYER_POST_CODE)
                                .city(Scenario.BUYER_CITY)
                                .countryCode(Scenario.BUYER_COUNTRY)
                                .build())
                        .build())
                .paymentInstructions(PaymentInstructions.builder()
                        .paymentMeansTypeCode("58")
                        .addCreditTransfer(CreditTransfer.builder()
                                .accountIdentifier(Scenario.IBAN)
                                .serviceProviderIdentifier(Scenario.BIC)
                                .build())
                        .build());
        for (int i = 0; i < lines; i++) {
            invoice.addLine(InvoiceLine.builder()
                    .identifier(Integer.toString(i + 1))
                    .quantity(Quantity.of(Scenario.lineQuantity(i).toPlainString()))
                    .unitCode(Scenario.UNIT)
                    .price(PriceDetails.builder()
                            .netPrice(UnitPrice.of(Scenario.linePrice(i).toPlainString()))
                            .build())
                    .vat(LineVatInformation.of(VatCategory.STANDARD_RATE,
                            Percentage.of(Scenario.lineVatRate(i).toPlainString())))
                    .item(ItemInformation.builder()
                            .name(Scenario.lineName(i))
                            .description(Scenario.lineDescription(i))
                            .build())
                    .build());
        }
        return invoice.build();
    }
}
