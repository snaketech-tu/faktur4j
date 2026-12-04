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
 * same key twice, and limits the nesting to {@link #MAX_DEPTH} levels.
 */
public final class Json {

    /** The deepest nesting of arrays and objects that is read or written. */
    public static final int MAX_DEPTH = 64;

    private static final String INDENT = "  ";

    private Json() {
    }

    /**
     * Reads a JSON document.
     *
     * @param text the JSON text
     * @return the value, see the class description for the Java types
     * @throws NullPointerException if the text is {@code null}
     * @throws InvoiceFormatException if the text is not valid JSON; the message names line and column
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
     * @throws InvoiceFormatException if the document is not UTF-8 or not valid JSON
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
     *     number is not finite or the nesting is deeper than {@link #MAX_DEPTH}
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
            out.append(((BigDecimal) value).toPlainString());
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
                    } else {
                        out.append(c);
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

        Parser(String text) {
            this.text = text;
        }

        Object value(int depth) {
            if (position >= text.length()) {
                throw error("Unexpected end of the JSON text");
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
                    position++;
                    result.append(escape());
                    start = position;
                } else {
                    position++;
                }
            }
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
                        int digit = Character.digit(text.charAt(position++), 16);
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
            String number = text.substring(start, position);
            if (number.length() > 100) {
                throw error("A number has more than 100 characters");
            }
            return new BigDecimal(number);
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
