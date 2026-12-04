package eu.snaketech.faktur4j.buildlogic.codelists

import org.gradle.api.DefaultTask
import org.gradle.api.GradleException
import org.gradle.api.file.DirectoryProperty
import org.gradle.api.file.RegularFileProperty
import org.gradle.api.tasks.CacheableTask
import org.gradle.api.tasks.InputDirectory
import org.gradle.api.tasks.InputFile
import org.gradle.api.tasks.OutputDirectory
import org.gradle.api.tasks.PathSensitive
import org.gradle.api.tasks.PathSensitivity
import org.gradle.api.tasks.TaskAction
import java.io.File

/**
 * Generates the code list class and resources from the manifest and the genericode files.
 *
 * Every file is checked against its SHA-256 again, so a file that was changed after the download
 * cannot reach the generated code.
 */
@CacheableTask
abstract class GenerateCodeLists : DefaultTask() {

    @get:InputFile
    @get:PathSensitive(PathSensitivity.NONE)
    abstract val manifest: RegularFileProperty

    /** The directory with the genericode files. */
    @get:InputDirectory
    @get:PathSensitive(PathSensitivity.RELATIVE)
    abstract val sourceDirectory: DirectoryProperty

    @get:OutputDirectory
    abstract val javaOutputDirectory: DirectoryProperty

    @get:OutputDirectory
    abstract val resourceOutputDirectory: DirectoryProperty

    @TaskAction
    fun generate() {
        val manifest = CodeListManifest.read(manifest.get().asFile)
        val sources = sourceDirectory.get().asFile

        val lists = manifest.lists.map { spec ->
            val file = File(sources, spec.file)
            if (!file.isFile) {
                throw GradleException("Missing genericode file for ${spec.id}: $file")
            }
            val bytes = file.readBytes()
            val actual = DownloadCodeLists.sha256(bytes)
            if (actual != spec.sha256) {
                throw GradleException("Checksum mismatch for ${spec.id} ($file): expected ${spec.sha256}, actual $actual")
            }
            val data = try {
                GenericodeReader.read(bytes, spec.codeColumn, spec.nameColumn)
            } catch (e: IllegalArgumentException) {
                throw GradleException("${spec.file}: ${e.message}", e)
            }
            spec to data
        }

        val packagePath = manifest.packageName.replace('.', '/')
        val javaDir = javaOutputDirectory.get().asFile.also { it.deleteRecursively() }
        val resourceDir = resourceOutputDirectory.get().asFile.also { it.deleteRecursively() }

        File(javaDir, "$packagePath/${manifest.className}.java").apply {
            parentFile.mkdirs()
            writeText(CodeListGenerator.javaSource(manifest, lists), Charsets.UTF_8)
        }
        for ((spec, data) in lists) {
            File(resourceDir, "$packagePath/${spec.resource}").apply {
                parentFile.mkdirs()
                writeText(CodeListGenerator.resource(data), Charsets.UTF_8)
            }
        }
    }
}
