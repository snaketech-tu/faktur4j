package eu.snaketech.faktur4j.buildlogic.codelists

import org.assertj.core.api.Assertions.assertThat
import org.assertj.core.api.Assertions.assertThatThrownBy
import org.junit.jupiter.api.Test

class GenericodeReaderTest {

    private fun codeList(
        rows: String,
        columns: String = """<Column Id="code"/><Column Id="name"/><Column Id="note"/>""",
        key: String = """<Key Id="k"><ColumnRef Ref="code"/></Key>""",
        identification: String = "<ShortName>Test</ShortName><Version>3</Version>" +
            "<CanonicalVersionUri>urn:test:list_3</CanonicalVersionUri>",
        prolog: String = "",
    ): ByteArray = """<?xml version="1.0" encoding="UTF-8"?>$prolog
        <gc:CodeList xmlns:gc="http://docs.oasis-open.org/codelist/ns/genericode/1.0/">
          <Identification>$identification</Identification>
          <ColumnSet>$columns$key</ColumnSet>
          <SimpleCodeList>$rows</SimpleCodeList>
        </gc:CodeList>""".toByteArray()

    private fun row(vararg values: Pair<String, String?>) = "<Row>" + values.joinToString("") { (column, value) ->
        if (value == null) """<Value ColumnRef="$column"/>"""
        else """<Value ColumnRef="$column"><SimpleValue>$value</SimpleValue></Value>"""
    } + "</Row>"

    @Test
    fun `reads identification and rows in file order`() {
        val data = GenericodeReader.read(
            codeList(row("code" to "B", "name" to "Bee") + row("code" to "A", "name" to "  An\n   ant  ", "note" to "x"))
        )
        assertThat(data.shortName).isEqualTo("Test")
        assertThat(data.version).isEqualTo("3")
        assertThat(data.canonicalVersionUri).isEqualTo("urn:test:list_3")
        assertThat(data.entries).containsExactly("B" to "Bee", "A" to "An ant")
    }

    @Test
    fun `missing and empty names become empty strings`() {
        val data = GenericodeReader.read(codeList(row("code" to "A") + row("code" to "B", "name" to null)))
        assertThat(data.entries).containsExactly("A" to "", "B" to "")
    }

    @Test
    fun `values without column reference follow the previous column`() {
        val rows = "<Row><Value><SimpleValue>A</SimpleValue></Value><Value><SimpleValue>Ant</SimpleValue></Value></Row>" +
            """<Row><Value ColumnRef="name"><SimpleValue>Bee</SimpleValue></Value></Row>""".replace(
                "<Row>", """<Row><Value ColumnRef="code"><SimpleValue>B</SimpleValue></Value>"""
            )
        assertThat(GenericodeReader.read(codeList(rows)).entries).containsExactly("A" to "Ant", "B" to "Bee")
    }

    @Test
    fun `explicit code and name columns override the defaults`() {
        val data = GenericodeReader.read(
            codeList(row("code" to "A", "name" to "Ant", "note" to "first")),
            codeColumn = "name",
            nameColumn = "note",
        )
        assertThat(data.entries).containsExactly("Ant" to "first")
    }

    @Test
    fun `name column is found ignoring case and canonical version uri is optional`() {
        val data = GenericodeReader.read(
            codeList(
                row("Code" to "A", "Name" to "Ant"),
                columns = """<Column Id="Code"/><Column Id="Name"/>""",
                key = """<Key Id="k"><ColumnRef Ref="Code"/></Key>""",
                identification = "<ShortName>T</ShortName><Version>1</Version>",
            )
        )
        assertThat(data.canonicalVersionUri).isNull()
        assertThat(data.entries).containsExactly("A" to "Ant")
    }

    @Test
    fun `rejects duplicate codes`() {
        assertThatThrownBy { GenericodeReader.read(codeList(row("code" to "A") + row("code" to "A"))) }
            .hasMessageContaining("duplicate codes: A")
    }

    @Test
    fun `rejects empty codes and codes with white space`() {
        assertThatThrownBy { GenericodeReader.read(codeList(row("code" to " ", "name" to "x"))) }
            .hasMessageContaining("row 1 has no code")
        assertThatThrownBy { GenericodeReader.read(codeList(row("name" to "x"))) }
            .hasMessageContaining("row 1 has no code")
        assertThatThrownBy { GenericodeReader.read(codeList(row("code" to "A B"))) }
            .hasMessageContaining("white space")
    }

    @Test
    fun `rejects an empty list`() {
        assertThatThrownBy { GenericodeReader.read(codeList("")) }.hasMessageContaining("no rows")
    }

    @Test
    fun `rejects unknown and repeated columns in a row`() {
        assertThatThrownBy { GenericodeReader.read(codeList(row("other" to "A"))) }
            .hasMessageContaining("unknown column 'other'")
        assertThatThrownBy { GenericodeReader.read(codeList(row("code" to "A", "code" to "B"))) }
            .hasMessageContaining("two values for column 'code'")
        val tooMany = "<Row>" + "<Value><SimpleValue>x</SimpleValue></Value>".repeat(4) + "</Row>"
        assertThatThrownBy { GenericodeReader.read(codeList(tooMany)) }.hasMessageContaining("unknown column")
    }

    @Test
    fun `rejects unclear or missing columns`() {
        assertThatThrownBy { GenericodeReader.read(codeList(row("code" to "A"), key = "")) }
            .hasMessageContaining("exactly one Key")
        assertThatThrownBy {
            GenericodeReader.read(codeList(row("code" to "A"), key = """<Key Id="k"><ColumnRef Ref="code"/><ColumnRef Ref="name"/></Key>"""))
        }.hasMessageContaining("set codeColumn")
        assertThatThrownBy { GenericodeReader.read(codeList(row("code" to "A")), codeColumn = "nope") }
            .hasMessageContaining("code column 'nope' does not exist")
        assertThatThrownBy { GenericodeReader.read(codeList(row("code" to "A")), nameColumn = "nope") }
            .hasMessageContaining("name column 'nope' does not exist")
        assertThatThrownBy {
            GenericodeReader.read(codeList(row("code" to "A"), columns = """<Column Id="code"/><Column Id="label"/>"""))
        }.hasMessageContaining("no column named 'name'")
        assertThatThrownBy { GenericodeReader.read(codeList(row("code" to "A"), columns = "")) }
            .hasMessageContaining("no columns")
        assertThatThrownBy {
            GenericodeReader.read(codeList(row("code" to "A"), columns = """<Column Id="code"/><Column Id="code"/>"""))
        }.hasMessageContaining("share an Id")
    }

    @Test
    fun `rejects a missing version and other root elements`() {
        assertThatThrownBy { GenericodeReader.read(codeList(row("code" to "A"), identification = "<ShortName>T</ShortName><Version/>")) }
            .hasMessageContaining("Version is empty")
        assertThatThrownBy { GenericodeReader.read(codeList(row("code" to "A"), identification = "<ShortName>T</ShortName>")) }
            .hasMessageContaining("Identification has no Version")
        assertThatThrownBy { GenericodeReader.read("<CodeList/>".toByteArray()) }
            .hasMessageContaining("not a genericode code list")
    }

    @Test
    fun `rejects document type declarations and entities`() {
        val xxe = """<!DOCTYPE gc:CodeList [<!ENTITY x SYSTEM "file:///etc/passwd">]>"""
        assertThatThrownBy { GenericodeReader.read(codeList(row("code" to "&x;"), prolog = xxe)) }
            .isInstanceOf(IllegalArgumentException::class.java)
            .hasMessageContaining("not well-formed XML")
    }

    @Test
    fun `rejects malformed XML`() {
        assertThatThrownBy { GenericodeReader.read("<gc:CodeList".toByteArray()) }
            .hasMessageContaining("not well-formed XML")
    }
}
