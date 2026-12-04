package eu.snaketech.faktur4j.core.types;

import java.io.InvalidObjectException;
import java.io.ObjectInputStream;
import java.io.Serializable;
import java.math.BigDecimal;

/**
 * Shared behaviour of the decimal value types: one immutable {@link BigDecimal} in a canonical
 * form chosen by the subclass, so that {@code equals}, {@code hashCode} and {@code compareTo}
 * agree with each other.
 *
 * <p>The class is public so that code can treat the value types alike; it cannot be subclassed
 * outside this package.
 *
 * @param <T> the concrete value type
 */
public abstract class DecimalValue<T extends DecimalValue<T>> implements Comparable<T>, Serializable {

    private static final long serialVersionUID = 1L;

    /** The value in the canonical form of the subclass. Never serialized, see {@link #writeReplace()}. */
    private final BigDecimal value;

    /** @param value the value, already validated and in the canonical form of the subclass */
    DecimalValue(BigDecimal value) {
        this.value = value;
    }

    /** The type tag for {@link SerializedValue}. */
    abstract byte serialType();

    /**
     * Returns the numeric value.
     *
     * @return the value in its canonical scale
     */
    public final BigDecimal toBigDecimal() {
        return value;
    }

    /**
     * Returns the value in plain notation without an exponent, as it is written into CII and UBL.
     *
     * @return the plain decimal text, which the {@code of(String)} factory of this type reads back
     */
    public final String toPlainString() {
        return value.toPlainString();
    }

    /**
     * Returns the sign of the value.
     *
     * @return -1, 0 or 1 if the value is negative, zero or positive
     */
    public final int signum() {
        return value.signum();
    }

    /**
     * Tells whether the value is zero.
     *
     * @return {@code true} if the value is zero
     */
    public final boolean isZero() {
        return value.signum() == 0;
    }

    /**
     * Compares the numeric values. The ordering is consistent with {@link #equals(Object)}.
     *
     * @param other the value to compare with
     * @return a negative number, zero or a positive number if this value is less than, equal to or
     *     greater than the other
     */
    @Override
    public final int compareTo(T other) {
        return value.compareTo(other.toBigDecimal());
    }

    /**
     * Tells whether the other object is a value of the same type with the same numeric value.
     *
     * @param obj the object to compare with
     * @return {@code true} if both are numerically equal values of the same type
     */
    @Override
    public final boolean equals(Object obj) {
        if (this == obj) {
            return true;
        }
        return obj != null && getClass() == obj.getClass() && value.equals(((DecimalValue<?>) obj).value);
    }

    @Override
    public final int hashCode() {
        return value.hashCode();
    }

    /**
     * Returns the value in plain notation.
     *
     * @return the same text as {@link #toPlainString()}, unless the subclass documents otherwise
     */
    @Override
    public String toString() {
        return value.toPlainString();
    }

    /**
     * Serializes the plain text form instead of the fields, so reading re-validates the value.
     *
     * @return the serialization proxy
     */
    final Object writeReplace() {
        return new SerializedValue(serialType(), toPlainString());
    }

    /**
     * Refuses a stream that holds the fields of this class instead of the serialization proxy.
     *
     * @param in the stream
     * @throws InvalidObjectException always
     */
    private void readObject(ObjectInputStream in) throws InvalidObjectException {
        throw new InvalidObjectException("Deserialization requires the serialization proxy");
    }

    /**
     * Refuses a stream without data for this class.
     *
     * @throws InvalidObjectException always
     */
    private void readObjectNoData() throws InvalidObjectException {
        throw new InvalidObjectException("Deserialization requires the serialization proxy");
    }
}
