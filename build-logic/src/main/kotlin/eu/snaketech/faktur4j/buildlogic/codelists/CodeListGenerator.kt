package eu.snaketech.faktur4j.buildlogic.codelists

/**
 * Turns parsed code lists into the generated sources: one Java class with a constant per list and
 * one resource per list. The output depends only on the input, so builds are reproducible.
 */
object CodeListGenerator {

    /** The resource text: one `code<TAB>name` line per entry, in file order, with LF line ends. */
    fun resource(data: CodeListData): String = buildString {
        for ((code, name) in data.entries) {
            append(code).append('\t').append(name).append('\n')
        }
    }

    fun javaSource(manifest: CodeListManifest, lists: List<Pair<CodeListSpec, CodeListData>>): String = buildString {
        val cls = manifest.className
        append("// Generated from codelists.properties by the faktur4j build. Do not edit.\n")
        append("package ${manifest.packageName};\n\n")
        append("import java.util.Arrays;\n")
        append("import java.util.Collections;\n")
        append("import java.util.List;\n\n")
        append("/**\n")
        append(" * The EN16931 code lists that this library ships.\n")
        append(" *\n")
        append(" * <p>Each list is generated from an OASIS genericode file of the KoSIT code list repository\n")
        append(" * (XRepository). A list is loaded the first time one of its codes is looked up.\n")
        append(" *\n")
        append(" * <p>The lists hold every code of the source list. Where EN16931 or a CIUS allows only part\n")
        append(" * of a list, the validation rules check that, not these lists.\n")
        append(" */\n")
        append("public final class $cls {\n")
        for ((spec, data) in lists) {
            append("\n    /**\n")
            append("     * ${html(spec.id)}: ${html(spec.title)}.\n")
            append("     *\n")
            append("     * <p>Used by ${html(spec.terms)}. ${data.entries.size} codes, version ${html(data.version)}")
            if (data.canonicalVersionUri != null) {
                append(" ({@code ${javadocCode(data.canonicalVersionUri)}})")
            }
            append(".\n")
            append("     */\n")
            append("    public static final CodeList ${spec.constant} =\n")
            append("            CodeList.fromResource(${literal(spec.id)}, ${literal(data.version)}, ${literal(spec.resource)});\n")
        }
        append("\n    private static final List<CodeList> ALL = Collections.unmodifiableList(Arrays.asList(\n")
        append(lists.joinToString(",\n") { "            ${it.first.constant}" })
        append("));\n\n")
        append("    private $cls() {\n")
        append("    }\n\n")
        append("    /**\n")
        append("     * Returns every code list of this class.\n")
        append("     *\n")
        append("     * @return the lists, in the order in which they are declared; the list cannot be modified\n")
        append("     */\n")
        append("    public static List<CodeList> all() {\n")
        append("        return ALL;\n")
        append("    }\n")
        append("}\n")
    }

    /** A Java string literal. Non-ASCII characters are escaped so the source does not depend on its encoding. */
    internal fun literal(value: String): String = buildString {
        append('"')
        for (c in value) {
            when {
                c == '"' -> append("\\\"")
                c == '\\' -> append("\\\\")
                c.code in 0x20..0x7e -> append(c)
                else -> append("\\u%04x".format(c.code))
            }
        }
        append('"')
    }

    /** Escapes text for Javadoc HTML. */
    internal fun html(value: String): String =
        value.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;").replace("@", "&#64;")
            .replace("*/", "*&#47;")

    /** Text for an inline {@code} tag, which cannot hold unbalanced braces or the end of a comment. */
    private fun javadocCode(value: String): String {
        require(value.none { it == '{' || it == '}' } && "*/" !in value && value.all { it.code in 0x20..0x7e }) {
            "cannot put '$value' into Javadoc"
        }
        return value.replace("@", "&#64;")
    }
}
