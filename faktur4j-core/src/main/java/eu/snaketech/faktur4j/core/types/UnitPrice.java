package eu.snaketech.faktur4j.core.types;

import java.math.BigDecimal;
import java.math.RoundingMode;

/**
 * An item net price (BT-146) or item gross price (BT-148).
 *
 * <p>Prices may have more than two fraction digits, but they must not be negative
 * (rules BR-27 and BR-28). Equality is numeric: {@code 3.1} and {@code 3.10} are the same price.
 *
 * <p>A price has at most 38 digits before and 38 digits after the decimal point. Instances are
 * immutable and thread-safe.
 */
public final class UnitPrice extends DecimalValue<UnitPrice> {

    private static final long serialVersionUID = 1L;

    private static final String WHAT = "Unit price";

    private UnitPrice(BigDecimal normalised) {
        super(normalised);
    }

    /**
     * Creates a price from plain decimal text such as {@code "9.99"} or {@code "0.12345"}.
     *
     * @param text the price in {@code xs:decimal} notation; surrounding XML whitespace is ignored
     * @return the price
     * @throws IllegalArgumentException if the text is not a plain decimal, is negative or exceeds
     *     the digit limits
     */
    public static UnitPrice of(String text) {
        return of(Decimals.parse(text, WHAT));
    }

    /**
     * Creates a price from a {@link BigDecimal}.
     *
     * @param value the price
     * @return the price
     * @throws IllegalArgumentException if the value is negative or exceeds the digit limits
     */
    public static UnitPrice of(BigDecimal value) {
        BigDecimal normalised = Decimals.normalise(value, WHAT);
        if (normalised.signum() < 0) {
            throw new IllegalArgumentException(
                    "Item price must not be negative (BR-27, BR-28): " + normalised.toPlainString());
        }
        return new UnitPrice(normalised);
    }

    /**
     * Returns the price of a quantity: quantity × price ÷ base quantity, rounded half-up to two
     * fraction digits. With the item net price this is the invoice line net amount (BT-131)
     * before line allowances and charges.
     *
     * <p>The exact result is rounded once. Intermediate values are not rounded.
     *
     * @param quantity the invoiced quantity (BT-129); may be negative
     * @param baseQuantity the number of units the price applies to (BT-149)
     * @return the rounded amount
     * @throws IllegalArgumentException if the base quantity is zero or negative
     * @throws ArithmeticException if the result has more than 38 integer digits
     */
    public Amount times(Quantity quantity, Quantity baseQuantity) {
        if (baseQuantity.signum() <= 0) {
            throw new IllegalArgumentException("Base quantity must be positive: " + baseQuantity);
        }
        BigDecimal product = quantity.toBigDecimal().multiply(toBigDecimal());
        return Amount.of(Decimals.checkResult(
                product.divide(baseQuantity.toBigDecimal(), Amount.SCALE, RoundingMode.HALF_UP), "Amount"));
    }

    /**
     * Returns the price of a quantity for a base quantity of 1: quantity × price, rounded half-up
     * to two fraction digits.
     *
     * @param quantity the invoiced quantity (BT-129); may be negative
     * @return the rounded amount
     * @throws ArithmeticException if the result has more than 38 integer digits
     */
    public Amount times(Quantity quantity) {
        return times(quantity, Quantity.ONE);
    }

    @Override
    byte serialType() {
        return SerializedValue.UNIT_PRICE;
    }
}
