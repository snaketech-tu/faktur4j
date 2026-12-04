package eu.snaketech.faktur4j.core.types;

import java.math.BigDecimal;
import java.util.Objects;
import java.util.regex.Pattern;

/**
 * Strict parsing and range checks for decimal values as they appear in e-invoices.
 *
 * <p>All decimal value types are limited to {@value #MAX_INTEGER_DIGITS} digits before and
 * {@value #MAX_FRACTION_DIGITS} digits after the decimal point. Real invoices stay far below
 * that; the limit keeps hostile input such as {@code 1E+1000000000} from exhausting memory.
 */
final class Decimals {

    static final int MAX_INTEGER_DIGITS = 38;
    static final int MAX_FRACTION_DIGITS = 38;

    /** Generous upper bound for the text form, so leading and trailing zeros are still accepted. */
    private static final int MAX_TEXT_LENGTH = 128;

    /** The lexical space of {@code xs:decimal}. {@code \d} matches ASCII digits only. */
    private static final Pattern XS_DECIMAL = Pattern.compile("[+-]?(\\d+(\\.\\d*)?|\\.\\d+)");

    private Decimals() {
    }

    /**
     * Parses a decimal in the {@code xs:decimal} notation used by CII and UBL, such as
     * {@code "12.30"} or {@code "-0.5"}. Surrounding XML whitespace is ignored. Exponents,
     * thousands separators, commas and non-ASCII digits are rejected.
     */
    static BigDecimal parse(String text, String what) {
        Objects.requireNonNull(text, what + " must not be null");
        String trimmed = trimXmlWhitespace(text);
        if (trimmed.length() > MAX_TEXT_LENGTH) {
            throw new IllegalArgumentException(
                    what + " is longer than " + MAX_TEXT_LENGTH + " characters");
        }
        if (!XS_DECIMAL.matcher(trimmed).matches()) {
            throw new IllegalArgumentException(what + " is not a plain decimal number: '" + trimmed + "'");
        }
        return new BigDecimal(trimmed);
    }

    /**
     * Returns the value without trailing zeros and with a scale of at least 0, so that numerically
     * equal values are also {@link BigDecimal#equals(Object) equal}.
     *
     * @throws IllegalArgumentException if the value exceeds the digit limits
     */
    static BigDecimal normalise(BigDecimal value, String what) {
        Objects.requireNonNull(value, what + " must not be null");
        if (value.signum() == 0) {
            return BigDecimal.ZERO;
        }
        checkIntegerDigits(value, what);
        BigDecimal stripped = value.stripTrailingZeros();
        if (stripped.scale() > MAX_FRACTION_DIGITS) {
            // Not toPlainString(): the plain form of a value with a huge scale would be huge itself.
            throw new IllegalArgumentException(
                    what + " has more than " + MAX_FRACTION_DIGITS + " fraction digits: " + value);
        }
        // The integer digit check above bounds how far a negative scale can expand here.
        return stripped.scale() < 0 ? stripped.setScale(0) : stripped;
    }

    /** The number of digits before the decimal point. Zero or negative for values below 1. */
    static long integerDigits(BigDecimal value) {
        return (long) value.precision() - value.scale();
    }

    /**
     * @throws IllegalArgumentException if the value has more than {@value #MAX_INTEGER_DIGITS}
     *     digits before the decimal point
     */
    static void checkIntegerDigits(BigDecimal value, String what) {
        if (integerDigits(value) > MAX_INTEGER_DIGITS) {
            throw new IllegalArgumentException(
                    what + " has more than " + MAX_INTEGER_DIGITS + " integer digits: " + value);
        }
    }

    /** Like {@link #checkIntegerDigits} for calculated results, which overflow rather than being invalid input. */
    static BigDecimal checkResult(BigDecimal result, String what) {
        if (integerDigits(result) > MAX_INTEGER_DIGITS) {
            throw new ArithmeticException(
                    what + " overflow: the result has more than " + MAX_INTEGER_DIGITS + " integer digits");
        }
        return result;
    }

    /** Trims the characters XML treats as whitespace: space, tab, line feed and carriage return. */
    private static String trimXmlWhitespace(String text) {
        int start = 0;
        int end = text.length();
        while (start < end && isXmlWhitespace(text.charAt(start))) {
            start++;
        }
        while (end > start && isXmlWhitespace(text.charAt(end - 1))) {
            end--;
        }
        return text.substring(start, end);
    }

    private static boolean isXmlWhitespace(char c) {
        return c == ' ' || c == '\t' || c == '\n' || c == '\r';
    }
}
