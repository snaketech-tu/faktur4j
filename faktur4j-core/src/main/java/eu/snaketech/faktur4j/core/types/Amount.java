package eu.snaketech.faktur4j.core.types;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.Objects;

/**
 * A monetary amount as used for EN16931 amounts (for example BT-106, BT-109, BT-112, BT-131).
 *
 * <p>EN16931 allows at most two fraction digits for amounts (rules BR-DEC-xx). An {@code Amount}
 * therefore always has scale 2. {@link #of(String)} and {@link #of(BigDecimal)} reject values with
 * more significant fraction digits; {@link #rounded(BigDecimal)} rounds instead.
 *
 * <p>Rounding is always half-up, away from zero: {@code 1.005} becomes {@code 1.01} and
 * {@code -1.005} becomes {@code -1.01}.
 *
 * <p>The currency is not part of the amount: all amounts of an invoice share the invoice currency
 * (BT-5), except the VAT total in accounting currency (BT-111).
 *
 * <p>An amount has at most 38 digits before the decimal point. Instances are immutable and
 * thread-safe.
 */
public final class Amount extends DecimalValue<Amount> {

    private static final long serialVersionUID = 1L;

    /** The number of fraction digits EN16931 allows for amounts. */
    public static final int SCALE = 2;

    /** Zero, as {@code 0.00}. */
    public static final Amount ZERO = new Amount(BigDecimal.ZERO.setScale(SCALE));

    private static final String WHAT = "Amount";

    private Amount(BigDecimal scaled) {
        super(scaled);
    }

    /**
     * Creates an amount from plain decimal text such as {@code "1250.5"} or {@code "-3.00"}.
     *
     * @param text the amount in {@code xs:decimal} notation; surrounding XML whitespace is ignored
     * @return the amount
     * @throws IllegalArgumentException if the text is not a plain decimal, has more than two
     *     significant fraction digits or more than 38 integer digits
     */
    public static Amount of(String text) {
        return of(Decimals.parse(text, WHAT));
    }

    /**
     * Creates an amount from a {@link BigDecimal}. Trailing zeros beyond two fraction digits are
     * accepted.
     *
     * @param value the amount
     * @return the amount
     * @throws IllegalArgumentException if the value has more than two significant fraction digits
     *     or more than 38 integer digits
     */
    public static Amount of(BigDecimal value) {
        Objects.requireNonNull(value, "Amount must not be null");
        if (value.signum() == 0) {
            return ZERO;
        }
        Decimals.checkIntegerDigits(value, WHAT);
        BigDecimal stripped = value.stripTrailingZeros();
        if (stripped.scale() > SCALE) {
            // Not toPlainString(): the plain form of a value with a huge scale would be huge itself.
            throw new IllegalArgumentException(
                    "Amount has more than " + SCALE + " fraction digits: " + value
                            + " (use Amount.rounded to round)");
        }
        return new Amount(stripped.setScale(SCALE));
    }

    /**
     * Creates an amount from a whole number of currency units.
     *
     * @param units the number of currency units, for example 3 for {@code 3.00}
     * @return the amount
     */
    public static Amount of(long units) {
        return new Amount(BigDecimal.valueOf(units).setScale(SCALE));
    }

    /**
     * Creates an amount by rounding the value half-up to two fraction digits.
     *
     * @param value the value to round
     * @return the rounded amount
     * @throws IllegalArgumentException if the value has more than 38 integer digits
     */
    public static Amount rounded(BigDecimal value) {
        Objects.requireNonNull(value, "Amount must not be null");
        // Anything below 0.001 rounds to zero. Deciding that from the exponent alone avoids
        // rescaling values with a huge scale, such as 1E-1000000000.
        if (value.signum() == 0 || Decimals.integerDigits(value) < -SCALE) {
            return ZERO;
        }
        Decimals.checkIntegerDigits(value, WHAT);
        BigDecimal scaled = value.setScale(SCALE, RoundingMode.HALF_UP);
        // Rounding up can add a digit: 99.995 becomes 100.00.
        Decimals.checkIntegerDigits(scaled, WHAT);
        return new Amount(scaled);
    }

    /**
     * Adds another amount.
     *
     * @param other the amount to add
     * @return the sum
     * @throws ArithmeticException if the sum has more than 38 integer digits
     */
    public Amount plus(Amount other) {
        return new Amount(Decimals.checkResult(toBigDecimal().add(other.toBigDecimal()), WHAT));
    }

    /**
     * Subtracts another amount.
     *
     * @param other the amount to subtract
     * @return the difference
     * @throws ArithmeticException if the difference has more than 38 integer digits
     */
    public Amount minus(Amount other) {
        return new Amount(Decimals.checkResult(toBigDecimal().subtract(other.toBigDecimal()), WHAT));
    }

    /**
     * Returns the amount with the opposite sign.
     *
     * @return the negated amount
     */
    public Amount negate() {
        return isZero() ? this : new Amount(toBigDecimal().negate());
    }

    /**
     * Returns the given percentage of this amount, rounded half-up to two fraction digits. With
     * a VAT rate this gives the VAT amount of a taxable amount (BT-117 = BT-116 × BT-119 ÷ 100).
     *
     * @param rate the percentage to apply
     * @return this amount multiplied by the rate and divided by 100
     */
    public Amount percentage(Percentage rate) {
        BigDecimal exact = toBigDecimal().multiply(rate.toBigDecimal()).movePointLeft(2);
        return new Amount(Decimals.checkResult(exact.setScale(SCALE, RoundingMode.HALF_UP), WHAT));
    }

    /**
     * Tells whether the amount is below zero.
     *
     * @return {@code true} if the amount is negative
     */
    public boolean isNegative() {
        return signum() < 0;
    }

    @Override
    byte serialType() {
        return SerializedValue.AMOUNT;
    }
}
