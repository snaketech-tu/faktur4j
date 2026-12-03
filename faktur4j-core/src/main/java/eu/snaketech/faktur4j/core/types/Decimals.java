package eu.snaketech.faktur4j.core.types;

import java.math.BigDecimal;
import java.util.regex.Pattern;

/** Strict parsing of decimal values as they appear in e-invoices: plain notation, dot as separator. */
final class Decimals {

    private static final Pattern PLAIN_DECIMAL = Pattern.compile("[+-]?(\\d+(\\.\\d*)?|\\.\\d+)");

    private Decimals() {
    }

    /**
     * Parses a decimal in plain notation, such as {@code "12.30"} or {@code "-0.5"}.
     * Exponents, thousands separators and commas are rejected.
     */
    static BigDecimal parse(String text, String what) {
        if (text == null) {
            throw new IllegalArgumentException(what + " must not be null");
        }
        String trimmed = text.trim();
        if (!PLAIN_DECIMAL.matcher(trimmed).matches()) {
            throw new IllegalArgumentException(what + " is not a plain decimal number: '" + text + "'");
        }
        return new BigDecimal(trimmed);
    }

    static BigDecimal requireNonNull(BigDecimal value, String what) {
        if (value == null) {
            throw new IllegalArgumentException(what + " must not be null");
        }
        return value;
    }

    /** Numeric value without trailing zeros, with zero normalised to scale 0. */
    static BigDecimal normalise(BigDecimal value) {
        if (value.signum() == 0) {
            return BigDecimal.ZERO;
        }
        BigDecimal stripped = value.stripTrailingZeros();
        return stripped.scale() < 0 ? stripped.setScale(0) : stripped;
    }
}
