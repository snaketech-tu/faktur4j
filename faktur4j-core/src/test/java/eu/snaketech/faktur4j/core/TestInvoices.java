package eu.snaketech.faktur4j.core;

import eu.snaketech.faktur4j.core.calc.InvoiceCalculator;
import eu.snaketech.faktur4j.core.model.Buyer;
import eu.snaketech.faktur4j.core.model.DocumentAllowanceCharge;
import eu.snaketech.faktur4j.core.model.Invoice;
import eu.snaketech.faktur4j.core.model.InvoiceLine;
import eu.snaketech.faktur4j.core.model.ItemInformation;
import eu.snaketech.faktur4j.core.model.LineVatInformation;
import eu.snaketech.faktur4j.core.model.PostalAddress;
import eu.snaketech.faktur4j.core.model.PriceDetails;
import eu.snaketech.faktur4j.core.model.ProcessControl;
import eu.snaketech.faktur4j.core.model.Seller;
import eu.snaketech.faktur4j.core.model.VatCategory;
import eu.snaketech.faktur4j.core.types.Amount;
import eu.snaketech.faktur4j.core.types.CurrencyCode;
import eu.snaketech.faktur4j.core.types.Percentage;
import eu.snaketech.faktur4j.core.types.Quantity;
import eu.snaketech.faktur4j.core.types.UnitPrice;
import java.time.LocalDate;

/** Invoices for the calculation and business rule tests. */
public final class TestInvoices {

    private TestInvoices() {
    }

    /** An invoice without lines, totals or VAT breakdown, but with every other required term. */
    public static Invoice.Builder header() {
        return Invoice.builder()
                .number("2026-0042")
                .issueDate(LocalDate.of(2026, 12, 4))
                .typeCode("380")
                .currency(CurrencyCode.EUR)
                .processControl(ProcessControl.of("urn:cen.eu:en16931:2017"))
                .seller(Seller.builder()
                        .name("Seller GmbH")
                        .vatIdentifier("DE123456789")
                        .postalAddress(PostalAddress.builder().city("Berlin").countryCode("DE").build())
                        .build())
                .buyer(Buyer.builder()
                        .name("Buyer AG")
                        .vatIdentifier("ATU12345678")
                        .postalAddress(PostalAddress.builder().city("Wien").countryCode("AT").build())
                        .build());
    }

    /** A line of the given category and rate; the net amount is left to the calculator. */
    public static InvoiceLine line(String id, String quantity, String price, VatCategory category, String rate) {
        return InvoiceLine.builder()
                .identifier(id)
                .quantity(Quantity.of(quantity))
                .unitCode("C62")
                .price(PriceDetails.builder().netPrice(UnitPrice.of(price)).build())
                .vat(rate == null ? LineVatInformation.of(category)
                        : LineVatInformation.of(category, Percentage.of(rate)))
                .item(ItemInformation.builder().name("Item " + id).build())
                .build();
    }

    /** A document level allowance or charge with a reason. */
    public static DocumentAllowanceCharge documentLevel(String amount, VatCategory category, String rate) {
        return DocumentAllowanceCharge.builder()
                .amount(Amount.of(amount))
                .vatCategory(category)
                .vatRate(rate == null ? null : Percentage.of(rate))
                .reason("Reason")
                .build();
    }

    /** A valid invoice with one standard rated line of 100.00 at 19 %, calculated. */
    public static Invoice valid() {
        return calculated(header().addLine(line("1", "2", "50", VatCategory.STANDARD_RATE, "19")));
    }

    /** Builds and calculates the invoice. */
    public static Invoice calculated(Invoice.Builder builder) {
        return InvoiceCalculator.en16931().calculate(builder.build());
    }
}
