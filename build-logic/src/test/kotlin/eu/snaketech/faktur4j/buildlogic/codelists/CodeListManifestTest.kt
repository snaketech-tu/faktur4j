package eu.snaketech.faktur4j.buildlogic.codelists

import org.assertj.core.api.Assertions.assertThat
import org.assertj.core.api.Assertions.assertThatThrownBy
import org.junit.jupiter.api.Test

class CodeListManifestTest {

    private val sha = "a".repeat(64)

    private fun list(key: String, constant: String = key.uppercase(), file: String = "$key.xml") = """
        list.$key.id = List $key
        list.$key.title = Title of $key
        list.$key.constant = $constant
        list.$key.url = https://example.org/$key
        list.$key.file = $file
        list.$key.sha256 = $sha
        list.$key.terms = BT-1
    """.trimIndent()

    private fun manifest(lists: String, vararg extra: String) =
        "package = a.b\nclass = Lists\nlists = $lists\n" + extra.joinToString("\n")

    @Test
    fun `parses lists in declared order`() {
        val manifest = CodeListManifest.parse(
            manifest("b1, a1", list("b1"), list("a1"), "list.a1.nameColumn = label", "list.a1.codeColumn = ")
        )
        assertThat(manifest.packageName).isEqualTo("a.b")
        assertThat(manifest.className).isEqualTo("Lists")
        assertThat(manifest.lists.map { it.key }).containsExactly("b1", "a1")
        val a1 = manifest.lists[1]
        assertThat(a1.id).isEqualTo("List a1")
        assertThat(a1.resource).isEqualTo("a1.tsv")
        assertThat(a1.nameColumn).isEqualTo("label")
        assertThat(a1.codeColumn).isNull()
        assertThat(a1.sha256).isEqualTo(sha)
    }

    @Test
    fun `rejects unknown and missing keys`() {
        assertThatThrownBy { CodeListManifest.parse(manifest("x", list("x"), "list.x.colour = red", "other = 1")) }
            .hasMessageContaining("unknown key 'list.x.colour'")
            .hasMessageContaining("unknown key 'other'")
        assertThatThrownBy { CodeListManifest.parse(manifest("x", list("x").replace("list.x.terms = BT-1", ""))) }
            .hasMessageContaining("missing 'list.x.terms'")
        assertThatThrownBy { CodeListManifest.parse("lists = x\n" + list("x")) }
            .hasMessageContaining("missing 'package'")
            .hasMessageContaining("missing 'class'")
        assertThatThrownBy { CodeListManifest.parse(manifest(" , ")) }.hasMessageContaining("'lists' is empty")
    }

    @Test
    fun `rejects invalid values`() {
        val bad = list("x", constant = "9X", file = "../x.xml")
            .replace(sha, "ABC")
            .replace("https://example.org", "http://example.org")
        assertThatThrownBy { CodeListManifest.parse("package = a.1b\nclass = A-B\nlists = x, Y\n$bad") }
            .hasMessageContaining("'package' is not a Java package name")
            .hasMessageContaining("'class' is not a Java class name")
            .hasMessageContaining("list key 'Y'")
            .hasMessageContaining("constant is not a Java name")
            .hasMessageContaining("sha256 must be 64 lower-case hex digits")
            .hasMessageContaining("url must be an https URL")
            .hasMessageContaining("file must be a plain file name")
    }

    @Test
    fun `rejects duplicates`() {
        assertThatThrownBy {
            CodeListManifest.parse(manifest("x, y, x", list("x"), list("y", constant = "X", file = "x.xml")))
        }
            .hasMessageContaining("list 'x' is listed twice")
            .hasMessageContaining("constant 'X' is used twice")
            .hasMessageContaining("file 'x.xml' is used twice")
    }
}
