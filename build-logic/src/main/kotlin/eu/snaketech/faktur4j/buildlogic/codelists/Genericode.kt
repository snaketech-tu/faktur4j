package eu.snaketech.faktur4j.buildlogic.codelists

import org.w3c.dom.Element
import org.xml.sax.InputSource
import org.xml.sax.SAXParseException
import java.io.ByteArrayInputStream
import javax.xml.XMLConstants
import javax.xml.parsers.DocumentBuilderFactory

/** A code list read from a genericode file: the codes with their names, in file order. */
data class CodeListData(
    val shortName: String,
    val version: String,
    val canonicalVersionUri: String?,
    val entries: List<Pair<String, String>>,
)

/**
 * Reads OASIS genericode 1.0 code lists.
 *
 * Only what the generator needs: the identification, the column set and the rows of the simple
 * code list. DTDs and external entities are rejected.
 */
object GenericodeReader {

    const val NAMESPACE = "http://docs.oasis-open.org/codelist/ns/genericode/1.0/"

    /**
     * @param codeColumn the column with the code, or null for the key column of the file
     * @param nameColumn the column with the name, or null for the column with the id "name"
     */
    fun read(bytes: ByteArray, codeColumn: String? = null, nameColumn: String? = null): CodeListData {
        val root = parse(bytes).documentElement
        require(root.namespaceURI == NAMESPACE && root.localName == "CodeList") {
            "not a genericode code list: root element is {${root.namespaceURI ?: ""}}${root.localName}"
        }

        val identification = child(root, "Identification")
        val shortName = text(child(identification, "ShortName"))
        val version = text(child(identification, "Version"))
        require(version.isNotEmpty()) { "Identification/Version is empty" }
        val canonicalVersionUri = optionalChild(identification, "CanonicalVersionUri")?.let { text(it) }

        val columnSet = child(root, "ColumnSet")
        val columns = children(columnSet, "Column").map { it.getAttribute("Id") }
        require(columns.isNotEmpty()) { "ColumnSet has no columns" }
        require(columns.none { it.isEmpty() }) { "a column has no Id" }
        require(columns.toSet().size == columns.size) { "two columns share an Id" }

        val code = codeColumn ?: run {
            val keys = children(columnSet, "Key")
            require(keys.size == 1) { "expected exactly one Key in ColumnSet, found ${keys.size}; set codeColumn" }
            val refs = children(keys[0], "ColumnRef").map { it.getAttribute("Ref") }
            require(refs.size == 1) { "the Key has ${refs.size} columns; set codeColumn" }
            refs[0]
        }
        require(code in columns) { "code column '$code' does not exist; columns are $columns" }
        val name = nameColumn ?: columns.find { it.equals("name", ignoreCase = true) }
            ?: throw IllegalArgumentException("no column named 'name'; set nameColumn. Columns are $columns")
        require(name in columns) { "name column '$name' does not exist; columns are $columns" }

        val rows = children(child(root, "SimpleCodeList"), "Row")
        val entries = rows.mapIndexed { index, row ->
            val values = rowValues(row, columns, index + 1)
            val codeValue = values[code]?.trim().orEmpty()
            require(codeValue.isNotEmpty()) { "row ${index + 1} has no code" }
            require(codeValue.none { it.isWhitespace() || it.isISOControl() }) {
                "row ${index + 1}: code '$codeValue' contains white space"
            }
            codeValue to normalize(values[name].orEmpty())
        }
        require(entries.isNotEmpty()) { "the code list has no rows" }
        val duplicates = entries.groupBy { it.first }.filter { it.value.size > 1 }.keys
        require(duplicates.isEmpty()) { "duplicate codes: ${duplicates.joinToString()}" }

        return CodeListData(shortName, version, canonicalVersionUri, entries)
    }

    /** Maps column ids to values. A Value without ColumnRef belongs to the column after the previous one. */
    private fun rowValues(row: Element, columns: List<String>, rowNumber: Int): Map<String, String> {
        val result = linkedMapOf<String, String>()
        var position = -1
        for (value in children(row, "Value")) {
            val ref = value.getAttribute("ColumnRef")
            position = if (ref.isEmpty()) position + 1 else columns.indexOf(ref)
            require(position in columns.indices) {
                "row $rowNumber refers to an unknown column" + if (ref.isEmpty()) "" else " '$ref'"
            }
            val column = columns[position]
            require(column !in result) { "row $rowNumber has two values for column '$column'" }
            result[column] = optionalChild(value, "SimpleValue")?.let { text(it) } ?: ""
        }
        return result
    }

    private fun normalize(text: String) = text.trim().replace(Regex("\\s+"), " ")

    private fun parse(bytes: ByteArray) =
        try {
            val factory = DocumentBuilderFactory.newInstance()
            factory.isNamespaceAware = true
            factory.isXIncludeAware = false
            factory.isExpandEntityReferences = false
            factory.setFeature(XMLConstants.FEATURE_SECURE_PROCESSING, true)
            factory.setFeature("http://apache.org/xml/features/disallow-doctype-decl", true)
            factory.setFeature("http://xml.org/sax/features/external-general-entities", false)
            factory.setFeature("http://xml.org/sax/features/external-parameter-entities", false)
            factory.setAttribute(XMLConstants.ACCESS_EXTERNAL_DTD, "")
            factory.setAttribute(XMLConstants.ACCESS_EXTERNAL_SCHEMA, "")
            val builder = factory.newDocumentBuilder()
            // Without this, the parser prints every error to stderr before throwing it.
            builder.setErrorHandler(null)
            builder.parse(InputSource(ByteArrayInputStream(bytes)))
        } catch (e: SAXParseException) {
            throw IllegalArgumentException("not well-formed XML (line ${e.lineNumber}): ${e.message}", e)
        }

    /** The children in no namespace: genericode qualifies only the root element. */
    private fun children(parent: Element, name: String): List<Element> {
        val nodes = parent.childNodes
        return (0 until nodes.length).map { nodes.item(it) }
            .filterIsInstance<Element>()
            .filter { it.namespaceURI == null && it.localName == name }
    }

    private fun optionalChild(parent: Element, name: String): Element? {
        val found = children(parent, name)
        require(found.size <= 1) { "${parent.localName} has ${found.size} $name elements" }
        return found.firstOrNull()
    }

    private fun child(parent: Element, name: String): Element =
        optionalChild(parent, name) ?: throw IllegalArgumentException("${parent.localName} has no $name element")

    private fun text(element: Element) = element.textContent.trim()
}
