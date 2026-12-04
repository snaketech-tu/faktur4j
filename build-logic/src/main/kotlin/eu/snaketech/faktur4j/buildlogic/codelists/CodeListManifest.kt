package eu.snaketech.faktur4j.buildlogic.codelists

import java.io.File
import java.io.StringReader
import java.util.Properties

/** One code list entry of the manifest. */
data class CodeListSpec(
    /** The key in the manifest, for example `untdid1001`. Also the base name of the resource. */
    val key: String,
    /** The name of the list as EN16931 uses it, for example `UNTDID 1001`. */
    val id: String,
    val title: String,
    /** The name of the generated Java constant. */
    val constant: String,
    val url: String,
    /** The local file name of the genericode file. */
    val file: String,
    /** Lower-case hex SHA-256 of the genericode file. */
    val sha256: String,
    /** The business terms that use the list, for example `BT-3`. */
    val terms: String,
    val codeColumn: String?,
    val nameColumn: String?,
) {
    /** The file name of the generated resource. */
    val resource: String get() = "$key.tsv"
}

/** The parsed manifest: where the generated class goes and which lists it holds. */
data class CodeListManifest(
    val packageName: String,
    val className: String,
    val lists: List<CodeListSpec>,
) {
    companion object {
        private val LIST_KEYS = setOf(
            "id", "title", "constant", "url", "file", "sha256", "terms", "codeColumn", "nameColumn",
        )
        private val JAVA_NAME = Regex("[A-Za-z_][A-Za-z0-9_]*")
        private val LIST_KEY = Regex("[a-z][a-z0-9]*")
        private val SHA256 = Regex("[0-9a-f]{64}")
        private val FILE_NAME = Regex("[A-Za-z0-9._-]+")

        fun read(file: File): CodeListManifest =
            try {
                parse(file.readText(Charsets.UTF_8))
            } catch (e: IllegalArgumentException) {
                throw IllegalArgumentException("${file.name}: ${e.message}", e)
            }

        /** Parses the manifest text. Throws [IllegalArgumentException] with every problem found. */
        fun parse(text: String): CodeListManifest {
            val props = Properties()
            props.load(StringReader(text))
            val values = props.stringPropertyNames().associateWith { props.getProperty(it).trim() }
            val errors = mutableListOf<String>()

            fun required(key: String): String {
                val value = values[key]
                if (value.isNullOrEmpty()) {
                    errors += "missing '$key'"
                    return ""
                }
                return value
            }

            val packageName = required("package")
            if (packageName.isNotEmpty() && !packageName.split('.').all { JAVA_NAME.matches(it) }) {
                errors += "'package' is not a Java package name: $packageName"
            }
            val className = required("class")
            if (className.isNotEmpty() && !JAVA_NAME.matches(className)) {
                errors += "'class' is not a Java class name: $className"
            }
            val keys = required("lists").split(',').map { it.trim() }.filter { it.isNotEmpty() }
            keys.groupBy { it }.filter { it.value.size > 1 }.keys.forEach { errors += "list '$it' is listed twice" }
            keys.filterNot { LIST_KEY.matches(it) }.forEach { errors += "list key '$it' must be lower-case letters and digits" }

            val known = setOf("package", "class", "lists") + keys.flatMap { k -> LIST_KEYS.map { "list.$k.$it" } }
            values.keys.filter { it !in known }.sorted().forEach { errors += "unknown key '$it'" }

            val lists = keys.map { key ->
                fun field(name: String) = required("list.$key.$name")
                fun optional(name: String) = values["list.$key.$name"]?.takeIf { it.isNotEmpty() }
                val spec = CodeListSpec(
                    key = key,
                    id = field("id"),
                    title = field("title"),
                    constant = field("constant"),
                    url = field("url"),
                    file = field("file"),
                    sha256 = field("sha256"),
                    terms = field("terms"),
                    codeColumn = optional("codeColumn"),
                    nameColumn = optional("nameColumn"),
                )
                if (spec.constant.isNotEmpty() && !JAVA_NAME.matches(spec.constant)) {
                    errors += "list.$key.constant is not a Java name: ${spec.constant}"
                }
                if (spec.sha256.isNotEmpty() && !SHA256.matches(spec.sha256)) {
                    errors += "list.$key.sha256 must be 64 lower-case hex digits"
                }
                if (spec.url.isNotEmpty() && !spec.url.startsWith("https://")) {
                    errors += "list.$key.url must be an https URL"
                }
                if (spec.file.isNotEmpty() && !FILE_NAME.matches(spec.file)) {
                    errors += "list.$key.file must be a plain file name: ${spec.file}"
                }
                spec
            }
            lists.groupBy { it.constant }.filter { it.key.isNotEmpty() && it.value.size > 1 }.keys
                .forEach { errors += "constant '$it' is used twice" }
            lists.groupBy { it.file }.filter { it.key.isNotEmpty() && it.value.size > 1 }.keys
                .forEach { errors += "file '$it' is used twice" }
            if (keys.isEmpty() && values.containsKey("lists")) {
                errors += "'lists' is empty"
            }

            require(errors.isEmpty()) { "invalid code list manifest:\n" + errors.joinToString("\n") { "  $it" } }
            return CodeListManifest(packageName, className, lists)
        }
    }
}
