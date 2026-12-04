package eu.snaketech.faktur4j.core.codes;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.io.IOException;
import java.io.StringReader;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;
import org.junit.jupiter.api.Test;

class CodeListTest {

    private static Map<String, String> entries(String... codesAndNames) {
        Map<String, String> map = new LinkedHashMap<>();
        for (int i = 0; i < codesAndNames.length; i += 2) {
            map.put(codesAndNames[i], codesAndNames[i + 1]);
        }
        return map;
    }

    @Test
    void userDefinedListKeepsOrderAndIsCopied() {
        Map<String, String> source = entries("B", "Bee", "A", "Ant");
        CodeList list = CodeList.of("Insects", "1", source);
        source.put("C", "Cicada");

        assertThat(list.id()).isEqualTo("Insects");
        assertThat(list.version()).isEqualTo("1");
        assertThat(list.codes()).containsExactly("B", "A");
        assertThat(list.size()).isEqualTo(2);
        assertThat(list.contains("A")).isTrue();
        assertThat(list.contains("a")).isFalse();
        assertThat(list.contains("C")).isFalse();
        assertThat(list.nameOf("B")).isEqualTo("Bee");
        assertThat(list.nameOf("C")).isNull();
        assertThat(list).hasToString("Insects (version 1)");
        assertThatThrownBy(() -> list.codes().add("D")).isInstanceOf(UnsupportedOperationException.class);
    }

    @Test
    void rejectsInvalidArguments() {
        Map<String, String> ok = entries("A", "Ant");
        assertThatThrownBy(() -> CodeList.of(null, "1", ok)).isInstanceOf(NullPointerException.class);
        assertThatThrownBy(() -> CodeList.of("L", null, ok)).isInstanceOf(NullPointerException.class);
        assertThatThrownBy(() -> CodeList.of("L", "1", null)).isInstanceOf(NullPointerException.class);
        assertThatThrownBy(() -> CodeList.of("", "1", ok)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> CodeList.of("L", "", ok)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> CodeList.of("L", "1", Collections.<String, String>emptyMap()))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> CodeList.of("L", "1", entries("", "Empty")))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> CodeList.of("L", "1", Collections.singletonMap((String) null, "x")))
                .isInstanceOf(NullPointerException.class);
        assertThatThrownBy(() -> CodeList.of("L", "1", Collections.singletonMap("A", (String) null)))
                .isInstanceOf(NullPointerException.class);

        CodeList list = CodeList.of("L", "1", ok);
        assertThatThrownBy(() -> list.contains(null)).isInstanceOf(NullPointerException.class);
        assertThatThrownBy(() -> list.nameOf(null)).isInstanceOf(NullPointerException.class);
    }

    @Test
    void rejectsTooManyEntries() {
        Map<String, String> many = new LinkedHashMap<>();
        for (int i = 0; i <= 100_000; i++) {
            many.put(Integer.toString(i), "");
        }
        assertThatThrownBy(() -> CodeList.of("L", "1", many)).isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void parsesResourceLines() throws IOException {
        Map<String, String> parsed = CodeList.parse(new StringReader("380\tCommercial invoice\nX\t\n"), "t");
        assertThat(parsed).containsExactly(
                org.assertj.core.api.Assertions.entry("380", "Commercial invoice"),
                org.assertj.core.api.Assertions.entry("X", ""));
    }

    @Test
    void rejectsBrokenResources() {
        assertThatThrownBy(() -> CodeList.parse(new StringReader("380\n"), "t"))
                .isInstanceOf(IllegalStateException.class).hasMessageContaining("line 1");
        assertThatThrownBy(() -> CodeList.parse(new StringReader("A\ta\n\tb\n"), "t"))
                .isInstanceOf(IllegalStateException.class).hasMessageContaining("line 2");
        assertThatThrownBy(() -> CodeList.parse(new StringReader("A\ta\nA\tb\n"), "t"))
                .isInstanceOf(IllegalStateException.class).hasMessageContaining("Duplicate");
        assertThatThrownBy(() -> CodeList.parse(new StringReader(""), "t"))
                .isInstanceOf(IllegalStateException.class).hasMessageContaining("Empty");
        StringBuilder many = new StringBuilder();
        for (int i = 0; i <= 100_000; i++) {
            many.append(i).append("\tx\n");
        }
        assertThatThrownBy(() -> CodeList.parse(new StringReader(many.toString()), "t"))
                .isInstanceOf(IllegalStateException.class);
    }

    @Test
    void missingResourceFailsOnFirstUse() {
        CodeList list = CodeList.fromResource("Missing", "1", "does-not-exist.tsv");
        assertThat(list).hasToString("Missing (version 1)");
        assertThatThrownBy(() -> list.contains("A"))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("does-not-exist.tsv");
    }
}
