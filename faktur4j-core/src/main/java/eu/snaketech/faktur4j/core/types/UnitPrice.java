package eu.snaketech.faktur4j.core.types;

import java.io.Serializable;
import java.math.BigDecimal;
import java.math.RoundingMode;

/**
 * An item net or gross price (BT-146, BT-148).
 *
 * <p>Prices may have more than two fraction digits, but they must not be negative
 * (rules BR-27 and BR-28). Equality is numeric.
 *
 * <p>Instances are immutable and thread-safe.
 */
public final class UnitPrice implements Comparable<UnitPrice>, Serializable {

    private static final long serialVersionUID = 1L;

    private final BigDecimal value;

    private UnitPrice(BigDecimal value) {
        if (value.signum() < 0) {
            throw new IllegalArgumentException(
                    "Item price must not be negative (BR-27, BR-28): " + value.toPlainString());
        }
        this.value = Decimals.normalise(value);
    }

    public static UnitPrice of(String text) {
        return new UnitPrice(Decimals.parse(text, "Unit price"));
    }

    public static UnitPrice of(BigDecimal value) {
        return new UnitPrice(Decimals.requireNonNull(value, "Unit price"));
    }

    /**
     * The line net amount for a quantity: quantity times price divided by the base quantity,
     * rounded half-up to two fraction digits (BT-131 = BT-129 * BT-146 / BT-149).
     */
    public Amount times(Quantity quantity, Quantity baseQuantity) {
        if (baseQuantity.isZero() || baseQuantity.isNegative()) {
            throw new IllegalArgumentException("Base quantity must be positive: " + baseQuantity);
        }
        BigDecimal gross = quantity.toBigDecimal().multiply(value);
        BigDecimal perBase = gross.divide(baseQuantity.toBigDecimal(), gross.scale() + 10, RoundingMode.HALF_UP);
        return Amount.rounded(perBase);
    }

    /** The line net amount for a quantity with base quantity 1. */
    public Amount times(Quantity quantity) {
        return times(quantity, Quantity.ONE);
    }

    public BigDecimal toBigDecimal() {
        return value;
    }

    public String toPlainString() {
        return value.toPlainString();
    }

    @Override
    public int compareTo(UnitPrice other) {
        return value.compareTo(other.value);
    }

    @Override
    public boolean equals(Object obj) {
        return obj instanceof UnitPrice && value.equals(((UnitPrice) obj).value);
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
