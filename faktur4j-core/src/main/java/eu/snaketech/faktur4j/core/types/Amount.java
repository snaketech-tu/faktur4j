package eu.snaketech.faktur4j.core.types;

import java.io.Serializable;
import java.math.BigDecimal;
import java.math.RoundingMode;

/**
 * A monetary amount as used for EN16931 amounts (for example BT-106, BT-109, BT-112, BT-131).
 *
 * <p>EN16931 allows at most two fraction digits for amounts (rules BR-DEC-xx). An {@code Amount}
 * therefore always has scale 2. {@link #of(String)} and {@link #of(BigDecimal)} reject values with
 * more significant fraction digits; {@link #rounded(BigDecimal)} rounds half-up instead.
 *
 * <p>The currency is not part of the amount: all amounts of an invoice share the invoice currency
 * (BT-5), except the VAT total in accounting currency (BT-111).
 *
 * <p>Instances are immutable and thread-safe.
 */
public final class Amount implements Comparable<Amount>, Serializable {

    private static final long serialVersionUID = 1L;

    /** The number of fraction digits EN16931 allows for amounts. */
    public static final int SCALE = 2;

    /** Zero, as {@code 0.00}. */
    public static final Amount ZERO = new Amount(BigDecimal.ZERO.setScale(SCALE));

    private final BigDecimal value;

    private Amount(BigDecimal value) {
        this.value = value;
    }

    /**
     * Creates an amount from plain decimal text such as {@code "1250.5"} or {@code "-3.00"}.
     *
     * @throws IllegalArgumentException if the text is not a plain decimal or has more than two
     *     significant fraction digits
     */
    public static Amount of(String text) {
        return of(Decimals.parse(text, "Amount"));
    }

    /**
     * Creates an amount from a {@link BigDecimal}.
     *
     * @throws IllegalArgumentException if the value is null or has more than two significant
     *     fraction digits
     */
    public static Amount of(BigDecimal value) {
        Decimals.requireNonNull(value, "Amount");
        try {
            return new Amount(value.setScale(SCALE, RoundingMode.UNNECESSARY));
        } catch (ArithmeticException e) {
            throw new IllegalArgumentException(
                    "Amount has more than " + SCALE + " fraction digits: " + value.toPlainString()
                            + " (use Amount.rounded to round)", e);
        }
    }

    /** Creates an amount from a whole number of currency units. */
    public static Amount of(long units) {
        return new Amount(BigDecimal.valueOf(units).setScale(SCALE));
    }

    /** Creates an amount by rounding the value half-up to two fraction digits. */
    public static Amount rounded(BigDecimal value) {
        Decimals.requireNonNull(value, "Amount");
        return new Amount(value.setScale(SCALE, RoundingMode.HALF_UP));
    }

    public Amount plus(Amount other) {
        return new Amount(value.add(other.value));
    }

    public Amount minus(Amount other) {
        return new Amount(value.subtract(other.value));
    }

    public Amount negate() {
        return new Amount(value.negate());
    }

    /** Applies a percentage, such as a VAT rate, and rounds the result half-up. */
    public Amount percentage(Percentage rate) {
        return rounded(value.multiply(rate.toBigDecimal()).movePointLeft(2));
    }

    public boolean isZero() {
        return value.signum() == 0;
    }

    public boolean isNegative() {
        return value.signum() < 0;
    }

    public int signum() {
        return value.signum();
    }

    /** The value with scale 2. */
    public BigDecimal toBigDecimal() {
        return value;
    }

    /** The value as it is written into CII and UBL, for example {@code "1250.50"}. */
    public String toPlainString() {
        return value.toPlainString();
    }

    @Override
    public int compareTo(Amount other) {
        return value.compareTo(other.value);
    }

    @Override
    public boolean equals(Object obj) {
        return obj instanceof Amount && value.equals(((Amount) obj).value);
    }

    @Override
    public int hashCode() {
        return value.hashCode();
    }

    @Override
    public String toString() {
        return value.toPlainString();
    }
}
