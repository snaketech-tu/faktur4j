package eu.snaketech.faktur4j.json;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import eu.snaketech.faktur4j.core.io.InvoiceFormatException;
import java.math.BigDecimal;
import java.math.BigInteger;
import java.util.Arrays;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

class JsonTest {

    @Test
    void readsEveryKindOfValue() {
        Object value = Json.parse(" {\"s\": \"a\\\"b\\\\c\\/d\\b\\f\\n\\r\\t\\u00e4\\uD83D\\uDE00\", \"n\": [0, -1, 1.50,"
                + " 1e2, 2.5E-1, 3e+1], \"t\": true, \"f\": false, \"z\": null, \"o\": {}, \"a\": [],\r\n\t"
                + "\"plain\": \"x\"} ");

        Map<?, ?> object = (Map<?, ?>) value;
        assertThat(object.get("s")).isEqualTo("a\"b\\c/d\b\f\n\r\t\u00e4\ud83d\ude00");
        assertThat((List<?>) object.get("n")).extracting(Object::toString)
                .containsExactly("0", "-1", "1.50", "1E+2", "0.25", "3E+1");
        assertThat(object.get("t")).isEqualTo(true);
        assertThat(object.get("f")).isEqualTo(false);
        assertThat(object.containsKey("z")).isTrue();
        assertThat(object.get("z")).isNull();
        assertThat((Map<?, ?>) object.get("o")).isEmpty();
        assertThat((List<?>) object.get("a")).isEmpty();
        assertThat(object.keySet()).extracting(Object::toString)
                .containsExactly("s", "n", "t", "f", "z", "o", "a", "plain");
        assertThat(Json.parse("\"top\"")).isEqualTo("top");
        assertThat(Json.parse("12")).isEqualTo(new BigDecimal("12"));
        assertThat(Json.parse("null")).isNull();
    }

    @Test
    void refusesInvalidJsonAndNamesThePlace() {
        String[] invalid = {
            "", " ", "{", "[", "{\"a\"}", "{\"a\":}", "{\"a\":1,}", "[1,]", "[1 2]", "{a:1}", "{'a':1}", "tru", "nul",
            "falsy", "01", "-", "1.", "1e", "1e+", ".5", "+1", "\"abc", "\"a\\", "\"a\\x\"", "\"\\u12\"", "\"\\u12G4\"",
            "\"a\nb\"", "1 2", "{} x", "// c\n1", "{\"a\":1 \"b\":2}", "NaN", "\"\\u1\"",
        };
        for (String text : invalid) {
            assertThatThrownBy(() -> Json.parse(text)).as(text).isInstanceOf(InvoiceFormatException.class)
                    .hasMessageStartingWith("Invalid JSON at line ");
        }
        assertThatThrownBy(() -> Json.parse("{\n  \"a\": 1,\n  \"a\": 2\n}"))
                .hasMessage("Invalid JSON at line 3, column 8: The property \"a\" is given twice.");
        assertThatThrownBy(() -> Json.parse((String) null)).isInstanceOf(NullPointerException.class);
        assertThatThrownBy(() -> Json.parse((byte[]) null)).isInstanceOf(NullPointerException.class);
        byte[] withMark = {(byte) 0xEF, (byte) 0xBB, (byte) 0xBF, '[', '1', ']'};
        assertThat(Json.parse(withMark)).isEqualTo(Json.parse("[1]"));
        assertThatThrownBy(() -> Json.parse(new byte[] {'"', (byte) 0xFF, '"'}))
                .isInstanceOf(InvoiceFormatException.class).hasMessageContaining("UTF-8");
    }

    @Test
    void limitsNestingAndNumberLength() {
        StringBuilder arrays = new StringBuilder();
        StringBuilder objects = new StringBuilder();
        StringBuilder fine = new StringBuilder();
        for (int i = 0; i <= Json.MAX_DEPTH; i++) {
            arrays.append('[');
            objects.append("{\"a\":");
        }
        for (int i = 0; i < Json.MAX_DEPTH; i++) {
            fine.append('[');
        }
        for (int i = 0; i < Json.MAX_DEPTH; i++) {
            fine.append(']');
        }
        StringBuilder longNumber = new StringBuilder();
        for (int i = 0; i < 101; i++) {
            longNumber.append('1');
        }

        assertThatThrownBy(() -> Json.parse(arrays.toString())).hasMessageContaining("nested deeper");
        assertThatThrownBy(() -> Json.parse(objects.toString())).hasMessageContaining("nested deeper");
        assertThat(Json.parse(fine.toString())).isInstanceOf(List.class);
        assertThatThrownBy(() -> Json.parse(longNumber.toString())).hasMessageContaining("more than 100");
    }

    @Test
    void writesCompactAndIndented() {
        Map<String, Object> object = new LinkedHashMap<>();
        object.put("text", "a\"b\\c\n\r\t\u0001\u2028\u00e4");
        object.put("amount", new BigDecimal("1E+2"));
        object.put("scaled", new BigDecimal("10.50"));
        object.put("count", 3);
        object.put("big", BigInteger.TEN);
        object.put("yes", true);
        object.put("none", null);
        object.put("list", Arrays.asList(1, "two", Collections.emptyList(), Collections.emptyMap()));
        object.put("builder", new StringBuilder("chars"));

        assertThat(Json.write(object, false)).isEqualTo("{\"text\":\"a\\\"b\\\\c\\n\\r\\t\\u0001\\u2028\u00e4\","
                + "\"amount\":100,\"scaled\":10.50,\"count\":3,\"big\":10,\"yes\":true,\"none\":null,"
                + "\"list\":[1,\"two\",[],{}],\"builder\":\"chars\"}");
        assertThat(Json.write(Arrays.asList(1, Collections.singletonMap("a", Collections.singletonList(2))), true))
                .isEqualTo("[\n  1,\n  {\n    \"a\": [\n      2\n    ]\n  }\n]\n");
        assertThat(Json.parse(Json.write(object, true))).isEqualTo(Json.parse(Json.write(object, false)));
    }

    @Test
    void refusesValuesThatJsonCannotHold() {
        Map<Object, Object> badKey = new LinkedHashMap<>();
        badKey.put(1, "x");
        Object deep = "x";
        for (int i = 0; i <= Json.MAX_DEPTH; i++) {
            deep = Collections.singletonList(deep);
        }
        Object tooDeep = deep;

        assertThatThrownBy(() -> Json.write(new Object(), false)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> Json.write(badKey, false)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> Json.write(Double.NaN, false)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> Json.write(Double.POSITIVE_INFINITY, false))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> Json.write(tooDeep, false)).isInstanceOf(IllegalArgumentException.class);
        assertThat(Json.write(1.5d, false)).isEqualTo("1.5");
    }
}
