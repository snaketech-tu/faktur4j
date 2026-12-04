package eu.snaketech.faktur4j.core.types;

import java.math.BigDecimal;

/**
 * A percentage such as a VAT rate (BT-119, BT-152) or an allowance or charge percentage
 * (BT-94, BT-101, BT-138, BT-143). {@code Percentage.of("19")} means 19 %.
 *
 * <p>Percentages must not be negative. Equality is numeric: {@code 19} and {@code 19.00} are the
 * same percentage.
 *
 * <p>A percentage has at most 38 digits before and 38 digits after the decimal point. Instances
 * are immutable and thread-safe.
 */
public final class Percentage extends DecimalValue<Percentage> {

    private static final long serialVersionUID = 1L;

    /** Zero percent. */
    public static final Percentage ZERO = new Percentage(BigDecimal.ZERO);

    private static final String WHAT = "Percentage";

    private Percentage(BigDecimal normalised) {
        super(normalised);
    }

    /**
     * Creates a percentage from plain decimal text such as {@code "19"} or {@code "5.5"}.
     *
     * @param text the percentage in {@code xs:decimal} notation, without a percent sign;
     *     surrounding XML whitespace is ignored
     * @return the percentage
     * @throws IllegalArgumentException if the text is not a plain decimal, is negative or exceeds
     *     the digit limits
     */
    public static Percentage of(String text) {
        return of(Decimals.parse(text, WHAT));
    }

    /**
     * Creates a percentage from a {@link BigDecimal}.
     *
     * @param value the percentage, for example 19 for 19 %
     * @return the percentage
     * @throws IllegalArgumentException if the value is negative or exceeds the digit limits
     */
    public static Percentage of(BigDecimal value) {
        BigDecimal normalised = Decimals.normalise(value, WHAT);
        if (normalised.signum() < 0) {
            throw new IllegalArgumentException(
                    "Percentage must not be negative: " + normalised.toPlainString());
        }
        return normalised.signum() == 0 ? ZERO : new Percentage(normalised);
    }

    /**
     * Returns the percentage with a percent sign, for example {@code "19%"}. Use
     * {@link #toPlainString()} for the value that is written into an invoice.
     *
     * @return the plain value followed by {@code %}
     */
    @Override
    public String toString() {
        return toPlainString() + "%";
    }

    @Override
    byte serialType() {
        return SerializedValue.PERCENTAGE;
    }
}
