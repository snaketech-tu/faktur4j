package eu.snaketech.faktur4j.buildlogic.en16931

import java.io.File
import java.util.SortedMap
import java.util.SortedSet
import java.util.TreeMap
import java.util.TreeSet
import org.gradle.api.DefaultTask
import org.gradle.api.GradleException
import org.gradle.api.file.DirectoryProperty
import org.gradle.api.file.RegularFileProperty
import org.gradle.api.provider.Property
import org.gradle.api.tasks.Input
import org.gradle.api.tasks.InputDirectory
import org.gradle.api.tasks.InputFile
import org.gradle.api.tasks.Internal
import org.gradle.api.tasks.PathSensitive
import org.gradle.api.tasks.PathSensitivity
import org.gradle.api.tasks.TaskAction

/**
 * The codes that the code list rules (BR-CL) of the official CEN validation artefacts allow.
 *
 * EN16931 restricts several code lists to part of their source list (the invoice type codes, the
 * VAT categories, the allowance reasons) and publishes its own version of the others, which is not
 * always the version of the KoSIT code list repository. The business rules of faktur4j check the
 * codes as the artefacts do, from a file that this class writes from the artefacts and that a task
 * compares with them in CI.
 */
object En16931CodeLists {

    /** The XSLT of the EN16931 Schematron for CII and for UBL in the unpacked KoSIT configuration. */
    val ARTEFACTS = listOf(
        "resources/cii/16b/xsl/EN16931-CII-validation.xsl",
        "resources/ubl/2.1/xsl/EN16931-UBL-validation.xsl",
    )

    /**
     * The XSLT of the XRechnung Schematron. Its extension and CVD rules (BR-DEX, BR-TMP-CVD-01)
     * replace some BR-CL rules with longer lists; the file name is searched, since its folder
     * carries the XRechnung version.
     */
    val XRECHNUNG_ARTEFACTS = listOf("XRechnung-CII-validation.xsl", "XRechnung-UBL-validation.xsl")

    /** The XRechnung rules that check a code list, each against the first list in its test. */
    val XRECHNUNG_RULES = listOf(
        "BR-DEX-01", "BR-DEX-04", "BR-DEX-05", "BR-DEX-06", "BR-DEX-07", "BR-DEX-08", "BR-TMP-CVD-01",
    )

    private val RULE = Regex("""id="(BR-CL-\d+)"""")
    private val VARIABLE = Regex("""<xsl:variable\s+name="([^"]+)"\s+select="([^"]*)"""")
    private val REFERENCE = Regex("""\$([A-Za-z][A-Za-z0-9-]*)""")
    private val TEST = Regex("""\btest="([^"]*)"""")
    private val LIST = Regex("""contains\(\s*'\s([^']*)\s'""")
    private val EQUALS = Regex("""=\s*'([^' ]+)'""")

    /**
     * Reads the codes of every BR-CL rule from one artefact: the space separated lists (or the
     * compared values) in the test of the assertion with the rule's id, united over every place the
     * rule is checked.
     */
    fun read(xslt: String): SortedMap<String, SortedSet<String>> {
        val rules = TreeMap<String, SortedSet<String>>()
        for (rule in RULE.findAll(xslt)) {
            val test = TEST.findAll(xslt.substring(maxOf(0, rule.range.first - 60_000), rule.range.first))
                .lastOrNull()?.groupValues?.get(1)
                ?: throw GradleException("The rule ${rule.groupValues[1]} has no test before it.")
            // Most rules test a space separated list; BR-CL-24 compares the MIME code with each value.
            val codes = LIST.findAll(test).flatMap { it.groupValues[1].trim().split(Regex("\\s+")) }.toList()
                .ifEmpty { EQUALS.findAll(test).map { it.groupValues[1] }.toList() }
            if (codes.isEmpty()) {
                throw GradleException("The test of ${rule.groupValues[1]} has no list of codes: $test")
            }
            rules.getOrPut(rule.groupValues[1]) { TreeSet() }.addAll(codes)
        }
        if (rules.isEmpty()) {
            throw GradleException("The artefact has no code list rules.")
        }
        return rules
    }

    /**
     * Reads the codes of the XRechnung rules that check a code list. Their tests name variables,
     * such as `${'$'}ISO-6523-ICD-EXT-CODES`, which are concatenations of quoted lists; they are
     * resolved first. Only the first list of a test counts: BR-DEX-04 also allows the scheme SEPA
     * for some parties, which the rules of faktur4j handle themselves.
     */
    fun readXRechnung(xslt: String): SortedMap<String, SortedSet<String>> {
        val variables = VARIABLE.findAll(xslt).associate { it.groupValues[1] to it.groupValues[2] }
        val rules = TreeMap<String, SortedSet<String>>()
        for (rule in XRECHNUNG_RULES) {
            val at = xslt.indexOf("id=\"$rule\"")
            if (at < 0) {
                throw GradleException("The XRechnung artefact has no rule $rule.")
            }
            val test = TEST.findAll(xslt.substring(maxOf(0, at - 60_000), at)).last().groupValues[1]
            val resolved = REFERENCE.replace(test) { reference ->
                resolve(reference.groupValues[1], variables)?.let { "'$it'" } ?: reference.value
            }
            val codes = LIST.find(resolved)?.groupValues?.get(1)?.trim()?.split(Regex("\\s+"))
                ?: EQUALS.findAll(resolved).map { it.groupValues[1] }.toList()
            if (codes.isEmpty()) {
                throw GradleException("The test of $rule has no list of codes: $test")
            }
            rules[rule] = TreeSet(codes)
        }
        return rules
    }

    /** Resolves a variable that is a quoted list or a concat of such, or returns null. */
    private fun resolve(name: String, variables: Map<String, String>): String? {
        val select = variables[name]?.trim() ?: return null
        if (select.length >= 2 && select.startsWith("'") && select.endsWith("'")) {
            return select.substring(1, select.length - 1)
        }
        if (select.startsWith("concat(") && select.endsWith(")")) {
            val parts = select.substring(7, select.length - 1).split(',').map { it.trim() }
            val values = parts.map { part ->
                when {
                    part.startsWith("${'$'}") -> resolve(part.substring(1), variables)
                    part.length >= 2 && part.startsWith("'") && part.endsWith("'") -> part.substring(1, part.length - 1)
                    else -> null
                }
            }
            return if (values.all { it != null }) values.joinToString("") else null
        }
        return null
    }

    /** The Factur-X rules that check a code list, in the XSLT of the EXTENDED Schematron. */
    val FACTUR_X_RULES = listOf("BR-FXEXT-04")

    /**
     * Reads the codes of the Factur-X rules that check a code list. Their ids are written as
     * `<xsl:attribute name="id">`; the test before the id holds the list.
     */
    fun readFacturX(xslt: String): SortedMap<String, SortedSet<String>> {
        val rules = TreeMap<String, SortedSet<String>>()
        for (rule in FACTUR_X_RULES) {
            val at = xslt.indexOf(">$rule<")
            if (at < 0) {
                throw GradleException("The Factur-X Schematron has no rule $rule.")
            }
            val test = TEST.findAll(xslt.substring(maxOf(0, at - 60_000), at)).last().groupValues[1]
            val codes = LIST.find(test)?.groupValues?.get(1)?.trim()?.split(Regex("\\s+"))
                ?: throw GradleException("The test of $rule has no list of codes: $test")
            rules[rule] = TreeSet(codes)
        }
        return rules
    }

    /**
     * Unites the rules of the CII and the UBL artefact. Where the two differ (a handful of codes),
     * faktur4j accepts what either accepts, since its rules do not depend on the syntax.
     */
    fun read(configuration: File): SortedMap<String, SortedSet<String>> {
        val united = TreeMap<String, SortedSet<String>>()
        for (path in ARTEFACTS) {
            val file = configuration.walkTopDown().maxDepth(2).map { File(it, path) }.firstOrNull { it.isFile }
                ?: throw GradleException("The KoSIT configuration in $configuration has no $path.")
            for ((rule, codes) in read(file.readText())) {
                united.getOrPut(rule) { TreeSet() }.addAll(codes)
            }
        }
        for (name in XRECHNUNG_ARTEFACTS) {
            val file = configuration.walkTopDown().firstOrNull { it.isFile && it.name == name }
                ?: throw GradleException("The KoSIT configuration in $configuration has no $name.")
            for ((rule, codes) in readXRechnung(file.readText())) {
                united.getOrPut(rule) { TreeSet() }.addAll(codes)
            }
        }
        return united
    }

    /** The content of the properties file, one line per rule, without a time stamp. */
    fun format(rules: Map<String, Set<String>>, source: String): String = buildString {
        append("# The codes that the code list rules of EN16931 (BR-CL) allow, as the official CEN validation\n")
        append("# artefacts for CII and UBL check them (united where the two differ), and those of the\n")
        append("# XRechnung extension and CVD rules that replace some of them, and of the Factur-X EXTENDED\n")
        append("# rule BR-FXEXT-04 (from faktur4j-cii/src/test/resources/facturx). Generated from the\n")
        append("# KoSIT configuration $source\n")
        append("# by ./gradlew :faktur4j-cii:updateEn16931CodeLists; CI checks it with checkEn16931CodeLists.\n")
        append("# Do not edit.\n")
        for ((rule, codes) in rules) {
            append(rule).append(" = ").append(codes.joinToString(" ")).append('\n')
        }
    }
}

/** Writes or checks the file of the EN16931 code lists against the pinned KoSIT configuration. */
abstract class En16931CodeListsTask : DefaultTask() {

    /** The unpacked KoSIT configuration. */
    @get:InputDirectory
    @get:PathSensitive(PathSensitivity.RELATIVE)
    abstract val configuration: DirectoryProperty

    /** Where the configuration comes from, written into the header of the file. */
    @get:Input
    abstract val source: Property<String>

    /** The properties file in faktur4j-core. */
    @get:Internal
    abstract val codeLists: RegularFileProperty

    /** The XSLT of the Factur-X EXTENDED Schematron, for the code lists of its own rules. */
    @get:InputFile
    @get:PathSensitive(PathSensitivity.RELATIVE)
    abstract val facturXExtended: RegularFileProperty

    /** Whether to write the file instead of checking it. */
    @get:Input
    abstract val update: Property<Boolean>

    init {
        // The check compares a file in the source tree; it is cheap, so it always runs.
        outputs.upToDateWhen { false }
    }

    @TaskAction
    fun run() {
        val rules = En16931CodeLists.read(configuration.get().asFile)
        rules.putAll(En16931CodeLists.readFacturX(facturXExtended.get().asFile.readText()))
        val expected = En16931CodeLists.format(rules, source.get())
        val file = codeLists.get().asFile
        if (update.get()) {
            file.parentFile.mkdirs()
            file.writeText(expected)
            logger.lifecycle("Wrote $file.")
            return
        }
        val actual = if (file.isFile) file.readText() else ""
        if (actual != expected) {
            throw GradleException(
                "$file does not match the code lists of the official artefacts in the pinned KoSIT " +
                    "configuration. Run ./gradlew :faktur4j-cii:updateEn16931CodeLists and review the change."
            )
        }
        logger.lifecycle("The EN16931 code lists of faktur4j match the official artefacts.")
    }
}
