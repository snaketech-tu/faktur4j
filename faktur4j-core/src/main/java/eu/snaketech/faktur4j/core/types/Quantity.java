package eu.snaketech.faktur4j.core.types;

import java.math.BigDecimal;

/**
 * An invoiced quantity (BT-129) or item price base quantity (BT-149).
 *
 * <p>EN16931 does not limit the number of fraction digits for quantities. Equality is numeric:
 * {@code 2}, {@code 2.0} and {@code 2.000} are the same quantity. Quantities may be negative, for
 * example on credit notes and corrections. The unit of measure is kept separately.
 *
 * <p>A quantity has at most 38 digits before and 38 digits after the decimal point. Instances are
 * immutable and thread-safe.
 */
public final class Quantity extends DecimalValue<Quantity> {

    private static final long serialVersionUID = 1L;

    /** The quantity 1, the default item price base quantity. */
    public static final Quantity ONE = new Quantity(BigDecimal.ONE);

    private static final String WHAT = "Quantity";

    private Quantity(BigDecimal normalised) {
        super(normalised);
    }

    /**
     * Creates a quantity from plain decimal text such as {@code "12"} or {@code "0.250"}.
     *
     * @param text the quantity in {@code xs:decimal} notation; surrounding XML whitespace is ignored
     * @return the quantity
     * @throws IllegalArgumentException if the text is not a plain decimal or exceeds the digit limits
     */
    public static Quantity of(String text) {
        return of(Decimals.parse(text, WHAT));
    }

    /**
     * Creates a quantity from a {@link BigDecimal}.
     *
     * @param value the quantity
     * @return the quantity
     * @throws IllegalArgumentException if the value exceeds the digit limits
     */
    public static Quantity of(BigDecimal value) {
        return new Quantity(Decimals.normalise(value, WHAT));
    }

    /**
     * Creates a quantity from a whole number.
     *
     * @param value the quantity
     * @return the quantity
     */
    public static Quantity of(long value) {
        return new Quantity(Decimals.normalise(BigDecimal.valueOf(value), WHAT));
    }

    /**
     * Tells whether the quantity is below zero.
     *
     * @return {@code true} if the quantity is negative
     */
    public boolean isNegative() {
        return signum() < 0;
    }

    @Override
    byte serialType() {
        return SerializedValue.QUANTITY;
    }
}
