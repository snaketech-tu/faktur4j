package eu.snaketech.faktur4j.benchmarks;

import java.time.LocalDate;
import java.time.ZoneId;
import java.util.Date;
import org.mustangproject.BankDetails;
import org.mustangproject.Contact;
import org.mustangproject.Invoice;
import org.mustangproject.Item;
import org.mustangproject.Product;
import org.mustangproject.TradeParty;

/** Builds the {@link Scenario} with the Mustang model. */
final class MustangInvoices {

    private MustangInvoices() {
    }

    /** The invoice as an application hands it over; Mustang calculates the totals when it writes. */
    static Invoice invoice(int lines) {
        Invoice invoice = new Invoice()
                .setNumber(Scenario.NUMBER)
                .setIssueDate(date(Scenario.ISSUE_DATE))
                .setDeliveryDate(date(Scenario.DELIVERY_DATE))
                .setDueDate(date(Scenario.DUE_DATE))
                .setCurrency(Scenario.CURRENCY)
                .setReferenceNumber(Scenario.BUYER_REFERENCE)
                .setSender(new TradeParty(Scenario.SELLER_NAME, Scenario.SELLER_STREET, Scenario.SELLER_POST_CODE,
                        Scenario.SELLER_CITY, Scenario.SELLER_COUNTRY)
                        .addVATID(Scenario.SELLER_VAT_ID)
                        .setContact(new Contact(Scenario.SELLER_CONTACT, Scenario.SELLER_PHONE,
                                Scenario.SELLER_EMAIL))
                        .addBankDetails(new BankDetails(Scenario.IBAN, Scenario.BIC)))
                .setRecipient(new TradeParty(Scenario.BUYER_NAME, Scenario.BUYER_STREET, Scenario.BUYER_POST_CODE,
                        Scenario.BUYER_CITY, Scenario.BUYER_COUNTRY)
                        .addVATID(Scenario.BUYER_VAT_ID));
        for (int i = 0; i < lines; i++) {
            invoice.addItem(new Item(
                    new Product(Scenario.lineName(i), Scenario.lineDescription(i), Scenario.UNIT,
                            Scenario.lineVatRate(i)),
                    Scenario.linePrice(i), Scenario.lineQuantity(i)));
        }
        return invoice;
    }

    private static Date date(LocalDate date) {
        return Date.from(date.atStartOfDay(ZoneId.systemDefault()).toInstant());
    }
}
