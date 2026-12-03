package eu.snaketech.faktur4j.core.types;

import java.io.Serializable;
import java.util.regex.Pattern;

/**
 * An ISO 4217 alphabetic currency code, as used for BT-5 and BT-6.
 *
 * <p>Only the shape is checked here (three upper-case letters). Checking against the current
 * ISO 4217 list is done by the code-list rules, so that new currencies don't need a library
 * release.
 *
 * <p>Instances are immutable and thread-safe.
 */
public final class CurrencyCode implements Serializable {

    private static final long serialVersionUID = 1L;

    private static final Pattern SHAPE = Pattern.compile("[A-Z]{3}");

    public static final CurrencyCode EUR = new CurrencyCode("EUR");

    private final String code;

    private CurrencyCode(String code) {
        this.code = code;
    }

    /**
     * @throws IllegalArgumentException if the code is not three upper-case letters
     */
    public static CurrencyCode of(String code) {
        if (code == null || !SHAPE.matcher(code).matches()) {
            throw new IllegalArgumentException("Not an ISO 4217 alphabetic currency code: '" + code + "'");
        }
        return "EUR".equals(code) ? EUR : new CurrencyCode(code);
    }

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

    @Override
    public String toString() {
        return code;
    }
}
