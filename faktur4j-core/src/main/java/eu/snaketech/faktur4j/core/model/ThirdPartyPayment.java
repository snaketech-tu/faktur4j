package eu.snaketech.faktur4j.core.model;

import eu.snaketech.faktur4j.core.types.Amount;

/**
 * A payment by a third party, a business group of the XRechnung extension (BG-DEX-09): an amount
 * that someone other than the buyer pays, such as a health insurer's share. It raises the amount
 * due for payment (BT-115) by its amount (BR-DEX-09).
 *
 * <p>Only the XRechnung extension has it, and only in UBL ({@code cac:PrepaidPayment}): the UBL
 * writer writes it for an invoice with the specification identifier
 * {@link Specification#XRECHNUNG_3_0_EXTENSION} and refuses it otherwise, and the CII writer always
 * refuses it. The three terms are required (BR-DEX-10 to 12), but may be missing here so that an
 * incomplete invoice can be read. Instances are immutable and thread-safe.
 */
public final class ThirdPartyPayment extends ModelObject {

    private static final String[] NAMES = {
        "type", "amount", "description"
    };

    private final String type;
    private final Amount amount;
    private final String description;

    private ThirdPartyPayment(String type, Amount amount, String description) {
        this.type = type;
        this.amount = amount;
        this.description = description;
    }

    /**
     * Creates a third party payment.
     *
     * @param type the third party payment type (BT-DEX-001), or {@code null}
     * @param amount the third party payment amount (BT-DEX-002), or {@code null}
     * @param description the third party payment description (BT-DEX-003), or {@code null}
     * @return the payment
     */
    public static ThirdPartyPayment of(String type, Amount amount, String description) {
        return new ThirdPartyPayment(type, amount, description);
    }

    /**
     * Returns the third party payment type (BT-DEX-001, 1..1), such as the kind of insurer.
     *
     * @return the type, or {@code null} if it is not set
     */
    public String type() {
        return type;
    }

    /**
     * Returns the third party payment amount (BT-DEX-002, 1..1), in the invoice currency.
     *
     * @return the amount, or {@code null} if it is not set
     */
    public Amount amount() {
        return amount;
    }

    /**
     * Returns the third party payment description (BT-DEX-003, 1..1).
     *
     * @return the description, or {@code null} if it is not set
     */
    public String description() {
        return description;
    }

    @Override
    Object[] values() {
        return new Object[] {type, amount, description};
    }

    @Override
    String[] names() {
        return NAMES;
    }
}
