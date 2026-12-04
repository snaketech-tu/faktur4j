package eu.snaketech.faktur4j.buildlogic.codelists

import org.assertj.core.api.Assertions.assertThat
import org.assertj.core.api.Assertions.assertThatThrownBy
import org.junit.jupiter.api.Test

class CodeListGeneratorTest {

    private val spec = CodeListSpec(
        key = "doc", id = "UNTDID 1001", title = "Document <name> code", constant = "UNTDID_1001",
        url = "https://example.org", file = "doc.xml", sha256 = "0".repeat(64), terms = "BT-3",
        codeColumn = null, nameColumn = null,
    )
    private val data = CodeListData("UNTDID.1001", "5", "urn:test:doc_5", listOf("380" to "Commercial invoice", "381" to "Crédit"))
    private val manifest = CodeListManifest("a.b", "Lists", listOf(spec))

    @Test
    fun `resource has one line per code in file order`() {
        assertThat(CodeListGenerator.resource(data)).isEqualTo("380\tCommercial invoice\n381\tCrédit\n")
    }

    @Test
    fun `java source declares a constant per list and is deterministic`() {
        val source = CodeListGenerator.javaSource(manifest, listOf(spec to data))
        assertThat(source)
            .contains("package a.b;")
            .contains("public final class Lists {")
            .contains("UNTDID 1001: Document &lt;name&gt; code.")
            .contains("Used by BT-3. 2 codes, version 5 ({@code urn:test:doc_5}).")
            .contains("public static final CodeList UNTDID_1001 =")
            .contains("CodeList.fromResource(\"UNTDID 1001\", \"5\", \"doc.tsv\");")
            .contains("public static List<CodeList> all()")
        assertThat(CodeListGenerator.javaSource(manifest, listOf(spec to data))).isEqualTo(source)
    }

    @Test
    fun `java source without canonical version uri`() {
        val source = CodeListGenerator.javaSource(manifest, listOf(spec to data.copy(canonicalVersionUri = null)))
        assertThat(source).contains("2 codes, version 5.").doesNotContain("{@code")
    }

    @Test
    fun `rejects a canonical version uri that cannot go into Javadoc`() {
        assertThatThrownBy { CodeListGenerator.javaSource(manifest, listOf(spec to data.copy(canonicalVersionUri = "urn:{x}"))) }
            .isInstanceOf(IllegalArgumentException::class.java)
    }

    @Test
    fun `escapes literals and Javadoc`() {
        assertThat(CodeListGenerator.literal("a\"b\\cé\n")).isEqualTo("\"a\\\"b\\\\c\\u00e9\\u000a\"")
        assertThat(CodeListGenerator.html("a & b @c */")).isEqualTo("a &amp; b &#64;c *&#47;")
    }
}
