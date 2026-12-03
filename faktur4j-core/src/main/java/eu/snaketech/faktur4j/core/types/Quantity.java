package eu.snaketech.faktur4j.core.types;

import java.io.Serializable;
import java.math.BigDecimal;

/**
 * An invoiced quantity (BT-129) or base quantity (BT-149).
 *
 * <p>EN16931 does not limit the number of fraction digits for quantities. Equality is numeric:
 * {@code 2}, {@code 2.0} and {@code 2.000} are the same quantity. The unit of measure is kept
 * separately.
 *
 * <p>Instances are immutable and thread-safe.
 */
public final class Quantity implements Comparable<Quantity>, Serializable {

    private static final long serialVersionUID = 1L;

    public static final Quantity ONE = new Quantity(BigDecimal.ONE);

    private final BigDecimal value;

    private Quantity(BigDecimal value) {
        this.value = Decimals.normalise(value);
    }

    public static Quantity of(String text) {
        return new Quantity(Decimals.parse(text, "Quantity"));
    }

    public static Quantity of(BigDecimal value) {
        return new Quantity(Decimals.requireNonNull(value, "Quantity"));
    }

    public static Quantity of(long value) {
        return new Quantity(BigDecimal.valueOf(value));
    }

    public boolean isZero() {
        return value.signum() == 0;
    }

    public boolean isNegative() {
        return value.signum() < 0;
    }

    /** The value without trailing zeros. */
    public BigDecimal toBigDecimal() {
        return value;
    }

    public String toPlainString() {
        return value.toPlainString();
    }

    @Override
    public int compareTo(Quantity other) {
        return value.compareTo(other.value);
    }

    @Override
    public boolean equals(Object obj) {
        return obj instanceof Quantity && value.equals(((Quantity) obj).value);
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
