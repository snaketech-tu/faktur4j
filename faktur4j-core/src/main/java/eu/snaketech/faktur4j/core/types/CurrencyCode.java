package eu.snaketech.faktur4j.core.types;

import java.io.InvalidObjectException;
import java.io.ObjectInputStream;
import java.io.Serializable;
import java.util.Objects;
import java.util.regex.Pattern;

/**
 * An ISO 4217 alphabetic currency code, as used for the invoice currency (BT-5) and the VAT
 * accounting currency (BT-6).
 *
 * <p>Only the shape is checked here: three upper-case ASCII letters. Checking against the current
 * ISO 4217 list is the job of the code-list rules, so that a new currency does not need a new
 * release of this class.
 *
 * <p>Instances are immutable and thread-safe.
 */
public final class CurrencyCode implements Serializable {

    private static final long serialVersionUID = 1L;

    private static final Pattern SHAPE = Pattern.compile("[A-Z]{3}");

    /** The euro. */
    public static final CurrencyCode EUR = new CurrencyCode("EUR");

    /** The three-letter code. The serialized form is a {@link SerializedValue}, not this field. */
    private final String code;

    private CurrencyCode(String code) {
        this.code = code;
    }

    /**
     * Creates a currency code.
     *
     * @param code the alphabetic code, for example {@code "EUR"}
     * @return the currency code
     * @throws IllegalArgumentException if the code is not three upper-case ASCII letters
     */
    public static CurrencyCode of(String code) {
        Objects.requireNonNull(code, "Currency code must not be null");
        if (!SHAPE.matcher(code).matches()) {
            throw new IllegalArgumentException("Not an ISO 4217 alphabetic currency code: '" + code + "'");
        }
        return EUR.code.equals(code) ? EUR : new CurrencyCode(code);
    }

    /**
     * Returns the alphabetic code.
     *
     * @return the three-letter code, for example {@code "EUR"}
     */
    public String code() {
        return code;
    }

    @Override
    public boolean equals(Object obj) {
        return obj instanceof CurrencyCode && code.equals(((CurrencyCode) obj).code);
    }

    @Override
    public int hashCode() {
        return code.hashCode();
    }

    /**
     * Returns the alphabetic code.
     *
     * @return the same text as {@link #code()}
     */
    @Override
    public String toString() {
        return code;
    }

    /**
     * Replaces this object with its serialization proxy, so that reading validates the code again.
     *
     * @return the proxy holding the code as text
     */
    private Object writeReplace() {
        return new SerializedValue(SerializedValue.CURRENCY_CODE, code);
    }

    /**
     * Rejects streams that name this class directly instead of the serialization proxy.
     *
     * @param in the stream, which is not read
     * @throws InvalidObjectException always
     */
    private void readObject(ObjectInputStream in) throws InvalidObjectException {
        throw new InvalidObjectException("Deserialization requires the serialization proxy");
    }

    /**
     * Rejects streams that name this class directly instead of the serialization proxy.
     *
     * @throws InvalidObjectException always
     */
    private void readObjectNoData() throws InvalidObjectException {
        throw new InvalidObjectException("Deserialization requires the serialization proxy");
    }
}
