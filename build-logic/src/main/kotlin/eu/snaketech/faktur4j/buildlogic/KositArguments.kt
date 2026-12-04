package eu.snaketech.faktur4j.buildlogic

import org.gradle.api.GradleException
import org.gradle.api.file.DirectoryProperty
import org.gradle.api.tasks.InputDirectory
import org.gradle.api.tasks.OutputDirectory
import org.gradle.api.tasks.PathSensitive
import org.gradle.api.tasks.PathSensitivity
import org.gradle.process.CommandLineArgumentProvider
import java.io.File

/**
 * The command line of the KoSIT validator: the scenarios of the configuration, the directory for
 * the reports and every sample invoice.
 */
abstract class KositArguments : CommandLineArgumentProvider {

    /** The unpacked validator configuration, with scenarios.xml at its top. */
    @get:InputDirectory
    @get:PathSensitive(PathSensitivity.RELATIVE)
    abstract val configuration: DirectoryProperty

    /** The directory with the sample invoices. */
    @get:InputDirectory
    @get:PathSensitive(PathSensitivity.RELATIVE)
    abstract val samples: DirectoryProperty

    /** Where the validator writes one report per invoice. */
    @get:OutputDirectory
    abstract val reports: DirectoryProperty

    override fun asArguments(): Iterable<String> {
        val directory = configuration.get().asFile
        val files = samples.get().asFile.listFiles { file -> file.name.endsWith(".xml") }
            ?.sortedBy { it.name }.orEmpty()
        if (files.isEmpty()) {
            throw GradleException("The tests wrote no sample invoices to ${samples.get().asFile}.")
        }
        return listOf(
            "-s", File(directory, "scenarios.xml").path,
            "-r", directory.path,
            "-o", reports.get().asFile.path,
        ) + files.map { it.path }
    }
}
