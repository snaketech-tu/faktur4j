package eu.snaketech.faktur4j.core.types;

import java.io.Serializable;
import java.math.BigDecimal;

/**
 * A percentage such as a VAT rate (BT-119, BT-152) or an allowance percentage (BT-94, BT-138).
 * {@code Percentage.of("19")} means 19 %. Equality is numeric.
 *
 * <p>Instances are immutable and thread-safe.
 */
public final class Percentage implements Comparable<Percentage>, Serializable {

    private static final long serialVersionUID = 1L;

    public static final Percentage ZERO = new Percentage(BigDecimal.ZERO);

    private final BigDecimal value;

    private Percentage(BigDecimal value) {
        if (value.signum() < 0) {
            throw new IllegalArgumentException("Percentage must not be negative: " + value.toPlainString());
        }
        this.value = Decimals.normalise(value);
    }

    public static Percentage of(String text) {
        return new Percentage(Decimals.parse(text, "Percentage"));
    }

    public static Percentage of(BigDecimal value) {
        return new Percentage(Decimals.requireNonNull(value, "Percentage"));
    }

    public BigDecimal toBigDecimal() {
        return value;
    }

    public String toPlainString() {
        return value.toPlainString();
    }

    @Override
    public int compareTo(Percentage other) {
        return value.compareTo(other.value);
    }

    @Override
    public boolean equals(Object obj) {
        return obj instanceof Percentage && value.equals(((Percentage) obj).value);
    }

    @Override
    public int hashCode() {
        return value.hashCode();
    }

    @Override
    public String toString() {
        return value.toPlainString() + "%";
    }
}
