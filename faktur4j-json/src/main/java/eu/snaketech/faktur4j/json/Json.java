package eu.snaketech.faktur4j.json;

import eu.snaketech.faktur4j.core.io.InvoiceFormatException;
import java.math.BigDecimal;
import java.nio.ByteBuffer;
import java.nio.charset.CharacterCodingException;
import java.nio.charset.CodingErrorAction;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/**
 * A small JSON reader and writer over plain Java values, so that faktur4j needs no JSON library.
 *
 * <p>JSON values map to Java like this: an object is a {@link Map} with string keys in document
 * order, an array a {@link List}, a string a {@link String}, a number a {@link BigDecimal} that
 * keeps the digits as written, {@code true} and {@code false} a {@link Boolean}, and {@code null}
 * is {@code null}.
 *
 * <p>Reading is strict (RFC 8259, no comments, no trailing commas), refuses an object that has the
 * same key twice and a string with a lone UTF-16 surrogate, which UTF-8 cannot hold. As RFC 8259
 * allows, it sets limits that keep hostile input from exhausting memory: the nesting is limited to
 * {@link #MAX_DEPTH} levels and the document to {@link #MAX_VALUES} values, and a number to 100
 * characters and to a {@linkplain BigDecimal#scale() scale} between -1000 and 1000, so that its
 * plain form stays small. Reading stops with an {@link InvoiceFormatException} when the thread is
 * interrupted.
 *
 * <p>Writing refuses what JSON in UTF-8 cannot hold, see {@link #write(Object, boolean)}. A
 * {@link BigDecimal} is written without an exponent unless its scale is beyond -100 or 100.
 */
public final class Json {

    /** The deepest nesting of arrays and objects that is read or written. */
    public static final int MAX_DEPTH = 64;

    /**
     * The largest number of values in a document that is read: every object, array, string, number,
     * literal and array entry counts. A large invoice has some ten thousand.
     */
    public static final int MAX_VALUES = 1_000_000;

    /** The longest text of a number that is read. */
    private static final int MAX_NUMBER_LENGTH = 100;

    /** The largest scale, positive or negative, of a number that is read. */
    private static final int MAX_SCALE = 1000;

    /** The largest scale of a number that is written in plain form; beyond it the exponent is written. */
    private static final int MAX_PLAIN_SCALE = 100;

    /** How many values are read between two checks whether the thread is interrupted. */
    private static final int INTERRUPT_CHECK_INTERVAL = 4096;

    private static final String INDENT = "  ";

    private Json() {
    }

    /**
     * Reads a JSON document.
     *
     * @param text the JSON text
     * @return the value, see the class description for the Java types
     * @throws NullPointerException if the text is {@code null}
     * @throws InvoiceFormatException if the text is not valid JSON or larger than the limits of this
     *     class, the message names line and column; or if the thread is interrupted
     */
    public static Object parse(String text) {
        Objects.requireNonNull(text, "JSON text must not be null");
        Parser parser = new Parser(text);
        parser.skipWhiteSpace();
        Object value = parser.value(0);
        parser.skipWhiteSpace();
        if (parser.position < text.length()) {
            throw parser.error("Unexpected text after the JSON value");
        }
        return value;
    }

    /**
     * Reads a UTF-8 encoded JSON document; a byte order mark at its start is skipped.
     *
     * @param json the JSON document
     * @return the value, see the class description for the Java types
     * @throws NullPointerException if the document is {@code null}
     * @throws InvoiceFormatException if the document is not UTF-8, not valid JSON or larger than the
     *     limits of this class; or if the thread is interrupted
     */
    public static Object parse(byte[] json) {
        Objects.requireNonNull(json, "JSON must not be null");
        int start = json.length >= 3 && json[0] == (byte) 0xEF && json[1] == (byte) 0xBB && json[2] == (byte) 0xBF
                ? 3 : 0;
        try {
            return parse(StandardCharsets.UTF_8.newDecoder()
                    .onMalformedInput(CodingErrorAction.REPORT)
                    .onUnmappableCharacter(CodingErrorAction.REPORT)
                    .decode(ByteBuffer.wrap(json, start, json.length - start))
                    .toString());
        } catch (CharacterCodingException e) {
            throw new InvoiceFormatException("The JSON document is not valid UTF-8.", e);
        }
    }

    /**
     * Writes a value as JSON.
     *
     * @param value a {@link Map} with string keys, an {@link Iterable}, a {@link CharSequence}, a
     *     {@link Number}, a {@link Boolean} or {@code null}, nested as needed
     * @param indent whether to put every member on its own, indented line
     * @return the JSON text
     * @throws IllegalArgumentException if a value is of another type, a map key is not a string, a
     *     number is not finite, a string has a lone UTF-16 surrogate or the nesting is deeper than
     *     {@link #MAX_DEPTH}
     */
    public static String write(Object value, boolean indent) {
        StringBuilder out = new StringBuilder(256);
        write(value, indent, 0, out);
        if (indent) {
            out.append('\n');
        }
        return out.toString();
    }

    private static void write(Object value, boolean indent, int depth, StringBuilder out) {
        if (value == null || value instanceof Boolean) {
            out.append(value);
        } else if (value instanceof CharSequence) {
            string(value.toString(), out);
        } else if (value instanceof BigDecimal) {
            BigDecimal number = (BigDecimal) value;
            // The plain form of a number such as 1E+999999999 would not fit into memory.
            out.append(Math.abs((long) number.scale()) > MAX_PLAIN_SCALE ? number.toString() : number.toPlainString());
        } else if (value instanceof Number) {
            String text = value.toString();
            if (text.contains("N") || text.contains("y")) {
                throw new IllegalArgumentException("JSON cannot hold the number " + text);
            }
            out.append(text);
        } else if (value instanceof Map) {
            members(((Map<?, ?>) value).entrySet(), true, indent, depth, out);
        } else if (value instanceof Iterable) {
            members((Iterable<?>) value, false, indent, depth, out);
        } else {
            throw new IllegalArgumentException("JSON cannot hold a value of " + value.getClass());
        }
    }

    private static void members(Iterable<?> members, boolean object, boolean indent, int depth, StringBuilder out) {
        if (depth >= MAX_DEPTH) {
            throw new IllegalArgumentException("The value is nested deeper than " + MAX_DEPTH + " levels");
        }
        out.append(object ? '{' : '[');
        boolean first = true;
        for (Object member : members) {
            if (!first) {
                out.append(',');
            }
            first = false;
            newLine(indent, depth + 1, out);
            Object value = member;
            if (object) {
                Map.Entry<?, ?> entry = (Map.Entry<?, ?>) member;
                if (!(entry.getKey() instanceof String)) {
                    throw new IllegalArgumentException("A JSON object key must be a string, got " + entry.getKey());
                }
                string((String) entry.getKey(), out);
                out.append(indent ? ": " : ":");
                value = entry.getValue();
            }
            write(value, indent, depth + 1, out);
        }
        if (!first) {
            newLine(indent, depth, out);
        }
        out.append(object ? '}' : ']');
    }

    private static void newLine(boolean indent, int depth, StringBuilder out) {
        if (indent) {
            out.append('\n');
            for (int i = 0; i < depth; i++) {
                out.append(INDENT);
            }
        }
    }

    private static void string(String text, StringBuilder out) {
        out.append('"');
        for (int i = 0; i < text.length(); i++) {
            char c = text.charAt(i);
            switch (c) {
                case '"':
                    out.append("\\\"");
                    break;
                case '\\':
                    out.append("\\\\");
                    break;
                case '\n':
                    out.append("\\n");
                    break;
                case '\r':
                    out.append("\\r");
                    break;
                case '\t':
                    out.append("\\t");
                    break;
                default:
                    if (c < 0x20 || c == 0x2028 || c == 0x2029) {
                        out.append(String.format("\\u%04x", (int) c));
                    } else if (!Character.isSurrogate(c)) {
                        out.append(c);
                    } else if (Character.isHighSurrogate(c) && i + 1 < text.length()
                            && Character.isLowSurrogate(text.charAt(i + 1))) {
                        out.append(c).append(text.charAt(++i));
                    } else {
                        throw new IllegalArgumentException("JSON in UTF-8 cannot hold the lone surrogate "
                                + String.format("U+%04X", (int) c) + " in a string");
                    }
                    break;
            }
        }
        out.append('"');
    }

    /** A recursive descent parser over the text. */
    private static final class Parser {

        private final String text;
        private int position;
        private int values;

        Parser(String text) {
            this.text = text;
        }

        Object value(int depth) {
            if (position >= text.length()) {
                throw error("Unexpected end of the JSON text");
            }
            if (++values > MAX_VALUES) {
                throw error("The JSON has more than " + MAX_VALUES + " values");
            }
            // The REST server stops work that takes too long by interrupting it.
            if (values % INTERRUPT_CHECK_INTERVAL == 0 && Thread.currentThread().isInterrupted()) {
                throw new InvoiceFormatException("Reading the JSON was interrupted.");
            }
            char c = text.charAt(position);
            switch (c) {
                case '{':
                    return object(depth);
                case '[':
                    return array(depth);
                case '"':
                    return string();
                case 't':
                    return literal("true", Boolean.TRUE);
                case 'f':
                    return literal("false", Boolean.FALSE);
                case 'n':
                    return literal("null", null);
                default:
                    if (c == '-' || c >= '0' && c <= '9') {
                        return number();
                    }
                    throw error("Unexpected character '" + c + "'");
            }
        }

        private Map<String, Object> object(int depth) {
            enter(depth);
            Map<String, Object> result = new LinkedHashMap<>();
            position++;
            skipWhiteSpace();
            if (peek() == '}') {
                position++;
                return result;
            }
            while (true) {
                skipWhiteSpace();
                if (peek() != '"') {
                    throw error("Expected a property name in double quotes");
                }
                String key = string();
                skipWhiteSpace();
                expect(':');
                skipWhiteSpace();
                if (result.containsKey(key)) {
                    throw error("The property \"" + key + "\" is given twice");
                }
                result.put(key, value(depth + 1));
                skipWhiteSpace();
                if (peek() == ',') {
                    position++;
                } else {
                    expect('}');
                    return result;
                }
            }
        }

        private List<Object> array(int depth) {
            enter(depth);
            List<Object> result = new ArrayList<>();
            position++;
            skipWhiteSpace();
            if (peek() == ']') {
                position++;
                return result;
            }
            while (true) {
                skipWhiteSpace();
                result.add(value(depth + 1));
                skipWhiteSpace();
                if (peek() == ',') {
                    position++;
                } else {
                    expect(']');
                    return result;
                }
            }
        }

        private void enter(int depth) {
            if (depth >= MAX_DEPTH) {
                throw error("The JSON is nested deeper than " + MAX_DEPTH + " levels");
            }
        }

        private String string() {
            position++;
            StringBuilder result = null;
            int start = position;
            while (true) {
                if (position >= text.length()) {
                    throw error("A string is not closed");
                }
                char c = text.charAt(position);
                if (c == '"') {
                    String tail = text.substring(start, position++);
                    return result == null ? tail : result.append(tail).toString();
                }
                if (c < 0x20) {
                    throw error("A control character must be escaped inside a string");
                }
                if (c == '\\') {
                    if (result == null) {
                        result = new StringBuilder();
                    }
                    result.append(text, start, position);
                    escapedCharacter(result);
                    start = position;
                } else if (Character.isSurrogate(c)) {
                    if (!Character.isHighSurrogate(c) || position + 1 >= text.length()
                            || !Character.isLowSurrogate(text.charAt(position + 1))) {
                        throw loneSurrogate(c);
                    }
                    position += 2;
                } else {
                    position++;
                }
            }
        }

        /** Reads an escape sequence at the backslash; an escaped surrogate pair is read as a whole. */
        private void escapedCharacter(StringBuilder result) {
            position++;
            char c = escape();
            if (Character.isHighSurrogate(c)) {
                if (!text.startsWith("\\u", position)) {
                    throw loneSurrogate(c);
                }
                position++;
                char low = escape();
                if (!Character.isLowSurrogate(low)) {
                    throw loneSurrogate(c);
                }
                result.append(c).append(low);
            } else if (Character.isLowSurrogate(c)) {
                throw loneSurrogate(c);
            } else {
                result.append(c);
            }
        }

        private InvoiceFormatException loneSurrogate(char c) {
            return error("A string holds the lone surrogate " + String.format("U+%04X", (int) c)
                    + ", which UTF-8 cannot hold");
        }

        private char escape() {
            if (position >= text.length()) {
                throw error("A string is not closed");
            }
            char c = text.charAt(position++);
            switch (c) {
                case '"':
                case '\\':
                case '/':
                    return c;
                case 'b':
                    return '\b';
                case 'f':
                    return '\f';
                case 'n':
                    return '\n';
                case 'r':
                    return '\r';
                case 't':
                    return '\t';
                case 'u':
                    if (position + 4 > text.length()) {
                        throw error("A \\u escape needs four hexadecimal digits");
                    }
                    int code = 0;
                    for (int i = 0; i < 4; i++) {
                        int digit = hexDigit(text.charAt(position++));
                        if (digit < 0) {
                            throw error("A \\u escape needs four hexadecimal digits");
                        }
                        code = code * 16 + digit;
                    }
                    return (char) code;
                default:
                    throw error("Unknown escape '\\" + c + "'");
            }
        }

        /** The value of an ASCII hexadecimal digit, or -1; {@link Character#digit} takes other scripts too. */
        private static int hexDigit(char c) {
            if (c >= '0' && c <= '9') {
                return c - '0';
            }
            if (c >= 'a' && c <= 'f') {
                return c - 'a' + 10;
            }
            return c >= 'A' && c <= 'F' ? c - 'A' + 10 : -1;
        }

        private BigDecimal number() {
            int start = position;
            if (peek() == '-') {
                position++;
            }
            if (peek() == '0') {
                position++;
            } else if (digits() == 0) {
                throw error("A number needs digits");
            }
            if (peek() == '.') {
                position++;
                if (digits() == 0) {
                    throw error("A number needs digits after the decimal point");
                }
            }
            if (peek() == 'e' || peek() == 'E') {
                position++;
                if (peek() == '+' || peek() == '-') {
                    position++;
                }
                if (digits() == 0) {
                    throw error("A number needs digits in its exponent");
                }
            }
            if (position - start > MAX_NUMBER_LENGTH) {
                throw error("A number has more than " + MAX_NUMBER_LENGTH + " characters");
            }
            BigDecimal number;
            try {
                number = new BigDecimal(text.substring(start, position));
            } catch (NumberFormatException e) {
                // The exponent does not fit into an int.
                number = null;
            }
            if (number == null || Math.abs((long) number.scale()) > MAX_SCALE) {
                throw error("A number has an exponent beyond " + MAX_SCALE);
            }
            return number;
        }

        private int digits() {
            int start = position;
            while (position < text.length() && text.charAt(position) >= '0' && text.charAt(position) <= '9') {
                position++;
            }
            return position - start;
        }

        private Object literal(String word, Object value) {
            if (!text.startsWith(word, position)) {
                throw error("Unexpected character '" + text.charAt(position) + "'");
            }
            position += word.length();
            return value;
        }

        private char peek() {
            return position < text.length() ? text.charAt(position) : '\0';
        }

        private void expect(char expected) {
            if (peek() != expected) {
                throw error("Expected '" + expected + "'");
            }
            position++;
        }

        void skipWhiteSpace() {
            while (position < text.length()) {
                char c = text.charAt(position);
                if (c != ' ' && c != '\t' && c != '\n' && c != '\r') {
                    return;
                }
                position++;
            }
        }

        InvoiceFormatException error(String message) {
            int line = 1;
            int column = 1;
            for (int i = 0; i < position && i < text.length(); i++) {
                if (text.charAt(i) == '\n') {
                    line++;
                    column = 1;
                } else {
                    column++;
                }
            }
            return new InvoiceFormatException("Invalid JSON at line " + line + ", column " + column + ": " + message
                    + ".");
        }
    }
}
