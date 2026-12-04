package eu.snaketech.faktur4j.buildlogic

import org.gradle.api.DefaultTask
import org.gradle.api.GradleException
import org.gradle.api.file.ConfigurableFileCollection
import org.gradle.api.file.DirectoryProperty
import org.gradle.api.file.RegularFileProperty
import org.gradle.api.provider.ListProperty
import org.gradle.api.provider.SetProperty
import org.gradle.api.tasks.CacheableTask
import org.gradle.api.tasks.Input
import org.gradle.api.tasks.InputFiles
import org.gradle.api.tasks.Internal
import org.gradle.api.tasks.OutputFile
import org.gradle.api.tasks.PathSensitive
import org.gradle.api.tasks.PathSensitivity
import org.gradle.api.tasks.TaskAction

/**
 * Clean-room rule: fails if a source or build file refers to a forbidden code base.
 *
 * This scans the files. Forbidden dependencies are rejected separately, when they are resolved.
 */
@CacheableTask
abstract class CleanRoomCheck : DefaultTask() {

    @get:InputFiles
    @get:PathSensitive(PathSensitivity.RELATIVE)
    abstract val files: ConfigurableFileCollection

    /** Used only to print paths relative to the repository root. */
    @get:Internal
    abstract val rootDirectory: DirectoryProperty

    /** Regular expressions that must not occur in any scanned file. */
    @get:Input
    abstract val forbiddenPatterns: ListProperty<String>

    /** Root-relative paths, with forward slashes, that may name the forbidden code base. */
    @get:Input
    abstract val allowedFiles: SetProperty<String>

    @get:OutputFile
    abstract val report: RegularFileProperty

    @TaskAction
    fun check() {
        val patterns = forbiddenPatterns.get().map { Regex(it) }
        val root = rootDirectory.get().asFile
        val allowed = allowedFiles.get()

        val scanned = files.asFileTree.files
            .map { it to it.relativeTo(root).invariantSeparatorsPath }
            .filter { (_, path) -> path !in allowed }
            .sortedBy { (_, path) -> path }

        val hits = scanned.flatMap { (file, path) ->
            // ISO-8859-1 maps every byte to a character, so binary files cannot break the scan.
            file.readLines(Charsets.ISO_8859_1).mapIndexedNotNull { index, line ->
                if (patterns.any { it.containsMatchIn(line) }) "$path:${index + 1}: ${line.trim().take(160)}" else null
            }
        }

        if (hits.isNotEmpty()) {
            throw GradleException(
                "Clean-room check failed. References to a forbidden code base:\n" +
                    hits.joinToString("\n") { "  $it" }
            )
        }
        report.get().asFile.writeText("${scanned.size} files scanned, no forbidden references.\n")
    }
}
