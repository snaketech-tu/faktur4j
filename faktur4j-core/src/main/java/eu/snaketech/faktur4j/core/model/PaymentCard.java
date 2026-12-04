package eu.snaketech.faktur4j.core.model;

import java.util.Objects;

/**
 * The payment card used to pay the invoice.
 *
 * <p>Business group BG-18 of EN16931-1. Instances are immutable and thread-safe.
 */
public final class PaymentCard extends ModelObject {

    private static final String[] NAMES = {
        "primaryAccountNumber", "holderName"
    };

    private final String primaryAccountNumber;
    private final String holderName;

    private PaymentCard(String primaryAccountNumber, String holderName) {
        this.primaryAccountNumber = primaryAccountNumber;
        this.holderName = holderName;
    }

    /**
     * Creates a payment card without a payment card holder name.
     *
     * @param primaryAccountNumber the payment card primary account number
     * @return the payment card
     * @throws NullPointerException if the payment card primary account number is {@code null}
     */
    public static PaymentCard of(String primaryAccountNumber) {
        return of(primaryAccountNumber, null);
    }

    /**
     * Creates a payment card.
     *
     * @param primaryAccountNumber the payment card primary account number
     * @param holderName the payment card holder name, or {@code null}
     * @return the payment card
     * @throws NullPointerException if the payment card primary account number is {@code null}
     */
    public static PaymentCard of(String primaryAccountNumber, String holderName) {
        Objects.requireNonNull(primaryAccountNumber,
                "Payment card primary account number must not be null");
        return new PaymentCard(primaryAccountNumber, holderName);
    }

    /**
     * Returns the payment card primary account number (BT-87, 1..1).
     *
     * <p>An invoice should never hold the full card number: the card payment security standards
     * allow at most the first six and the last four digits.
     *
     * @return the payment card primary account number, never {@code null}
     */
    public String primaryAccountNumber() {
        return primaryAccountNumber;
    }

    /**
     * Returns the payment card holder name (BT-88, 0..1).
     *
     * @return the payment card holder name, or {@code null} if it is not set
     */
    public String holderName() {
        return holderName;
    }

    @Override
    Object[] values() {
        return new Object[] {primaryAccountNumber, holderName};
    }

    @Override
    String[] names() {
        return NAMES;
    }
}
