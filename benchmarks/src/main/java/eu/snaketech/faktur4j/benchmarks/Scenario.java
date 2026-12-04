package eu.snaketech.faktur4j.benchmarks;

import java.math.BigDecimal;
import java.time.LocalDate;

/**
 * The invoice that both libraries are asked to handle, described without either library's types.
 *
 * <p>Every value both models are built from is defined here once, so the two libraries get the
 * same seller, buyer, payment details and lines. Lines alternate between the VAT rates 19 and 7.
 */
final class Scenario {

    static final String NUMBER = "2026-4711";
    static final LocalDate ISSUE_DATE = LocalDate.of(2026, 12, 4);
    static final LocalDate DELIVERY_DATE = LocalDate.of(2026, 12, 1);
    static final LocalDate DUE_DATE = LocalDate.of(2027, 1, 3);
    static final String CURRENCY = "EUR";
    static final String BUYER_REFERENCE = "04011000-12345-03";

    static final String SELLER_NAME = "Muster Bueromoebel GmbH";
    static final String SELLER_STREET = "Musterstrasse 1";
    static final String SELLER_POST_CODE = "10115";
    static final String SELLER_CITY = "Berlin";
    static final String SELLER_COUNTRY = "DE";
    static final String SELLER_VAT_ID = "DE123456789";
    static final String SELLER_CONTACT = "Vertrieb";
    static final String SELLER_PHONE = "+49 30 1234567";
    static final String SELLER_EMAIL = "vertrieb@seller.example";
    static final String IBAN = "DE02120300000000202051";
    static final String BIC = "BYLADEM1001";

    static final String BUYER_NAME = "Stadtverwaltung Beispielstadt";
    static final String BUYER_STREET = "Rathausplatz 1";
    static final String BUYER_POST_CODE = "50667";
    static final String BUYER_CITY = "Koeln";
    static final String BUYER_COUNTRY = "DE";
    static final String BUYER_VAT_ID = "DE987654321";

    static final String UNIT = "H87";

    private Scenario() {
    }

    static String lineName(int index) {
        return "Artikel " + (index + 1);
    }

    static String lineDescription(int index) {
        return "Beschreibung zu Artikel " + (index + 1) + ", geliefert frei Haus";
    }

    static BigDecimal lineQuantity(int index) {
        return BigDecimal.valueOf(1 + index % 7);
    }

    /** A price with two decimals between 10.00 and 109.99. */
    static BigDecimal linePrice(int index) {
        return BigDecimal.valueOf(1000 + (index * 37) % 10000, 2);
    }

    static BigDecimal lineVatRate(int index) {
        return BigDecimal.valueOf(index % 2 == 0 ? 19 : 7);
    }
}
