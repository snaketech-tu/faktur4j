package eu.snaketech.faktur4j.buildlogic

import java.io.File
import org.gradle.api.DefaultTask
import org.gradle.api.GradleException
import org.gradle.api.file.DirectoryProperty
import org.gradle.api.file.RegularFileProperty
import org.gradle.api.tasks.InputDirectory
import org.gradle.api.tasks.OutputFile
import org.gradle.api.tasks.PathSensitive
import org.gradle.api.tasks.PathSensitivity
import org.gradle.api.tasks.TaskAction

/**
 * Compares the reports of the KoSIT validator on the rule case invoices with what the tests
 * expect of each file (the `expected-*.txt` files next to the invoices):
 *
 * - `accepted`: the validator accepts the invoice.
 * - `rule X error`: it refuses the invoice and reports rule X, or the XML schema refuses it.
 * - `rule X warning`: it reports rule X as a warning.
 * - `rules A B: reason`: it refuses the invoice and reports the rules A and B.
 * - `warns A B: reason`: it accepts the invoice and still reports the rules A and B (the scenario can
 *   lower a rule below the error level without changing the level in the message).
 * - `rejected: reason`: it refuses the invoice, or the writer refused to write it.
 * - `accepted: reason`: it accepts the invoice, although faktur4j does not.
 */
abstract class VerifyKositRuleCases : DefaultTask() {

    @get:InputDirectory
    @get:PathSensitive(PathSensitivity.RELATIVE)
    abstract val cases: DirectoryProperty

    @get:InputDirectory
    @get:PathSensitive(PathSensitivity.RELATIVE)
    abstract val reports: DirectoryProperty

    @get:OutputFile
    abstract val summary: RegularFileProperty

    @TaskAction
    fun verify() {
        val expectations = cases.get().asFile.listFiles { file -> file.name.matches(Regex("expected-.*\\.txt")) }
            ?.flatMap { it.readLines() }?.filter { it.isNotBlank() }.orEmpty()
        if (expectations.isEmpty()) {
            throw GradleException("The tests wrote no expectations to ${cases.get().asFile}.")
        }
        val problems = mutableListOf<String>()
        for (line in expectations) {
            val file = line.substringBefore('=')
            val expected = line.substringAfter('=')
            val problem = check(file, expected)
            if (problem != null) {
                problems += "$file: expected '$expected', but $problem"
            }
        }
        summary.get().asFile.writeText(
            "${expectations.size} invoices checked, ${problems.size} problems\n" + problems.joinToString("\n")
        )
        if (problems.isNotEmpty()) {
            throw GradleException(
                "The KoSIT validator disagrees with ${problems.size} rule cases:\n" + problems.joinToString("\n")
            )
        }
        logger.lifecycle("The KoSIT validator agrees with all ${expectations.size} rule case invoices.")
    }

    /** Returns what is wrong, or null. */
    private fun check(file: String, expected: String): String? {
        val report = File(reports.get().asFile, file.removeSuffix(".xml") + "-report.xml")
        if (!report.isFile) {
            val written = File(cases.get().asFile, file).isFile
            return when {
                !written && expected.startsWith("rejected") -> null
                !written -> "the writer refused to write it"
                else -> "there is no report"
            }
        }
        val text = report.readText()
        val accepted = text.contains("<rep:accept")
        val messages = MESSAGE.findAll(text).map { message ->
            val attributes = message.value
            Pair(LEVEL.find(attributes)?.groupValues?.get(1) ?: "", CODE.find(attributes)?.groupValues?.get(1) ?: "")
        }.toList()
        val codes = messages.map { it.second }.toSet()
        val found = if (accepted) "it was accepted with $codes" else "it was refused with $codes"
        return when {
            expected == "accepted" || expected.startsWith("accepted:") -> if (accepted) null else found
            expected.startsWith("rejected") -> if (!accepted) null else found
            expected.startsWith("warns ") -> {
                val rules = expected.substringAfter("warns ").substringBefore(':').split(' ').toSet()
                if (accepted && codes.containsAll(rules)) null else found
            }
            expected.startsWith("rules ") -> {
                val rules = expected.substringAfter("rules ").substringBefore(':').split(' ').toSet()
                if (!accepted && codes.containsAll(rules)) null else found
            }
            expected.startsWith("rule ") -> {
                val (rule, severity) = expected.substringAfter("rule ").split(' ')
                val reported = messages.any { it.second == rule && (severity == "error") == isError(it.first) }
                val schema = severity == "error" && codes.any { it.startsWith("cvc-") }
                if ((reported || schema) && (severity == "warning" || !accepted)) null else found
            }
            else -> "the expectation is not understood"
        }
    }

    /** KoSIT reports information, warning, error and fatal; the XRechnung rules use information for hints. */
    private fun isError(level: String) = level == "error" || level == "fatal"

    private companion object {
        val MESSAGE = Regex("<rep:message\\b[^>]*>")
        val LEVEL = Regex("\\blevel=\"([^\"]*)\"")
        val CODE = Regex("\\bcode=\"([^\"]*)\"")
    }
}
