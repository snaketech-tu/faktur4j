package eu.snaketech.faktur4j.buildlogic

import org.gradle.api.DefaultTask
import org.gradle.api.GradleException
import org.gradle.api.file.ConfigurableFileCollection
import org.gradle.api.file.RegularFileProperty
import org.gradle.api.provider.Property
import org.gradle.api.tasks.CacheableTask
import org.gradle.api.tasks.Input
import org.gradle.api.tasks.InputFiles
import org.gradle.api.tasks.OutputFile
import org.gradle.api.tasks.PathSensitive
import org.gradle.api.tasks.PathSensitivity
import org.gradle.api.tasks.TaskAction

/**
 * Fails if a compiled class needs a newer JVM than the baseline.
 *
 * The compiler's `--release` flag already guarantees this for our own sources. This task is the
 * independent check on what is actually packaged, including classes that do not come from javac.
 */
@CacheableTask
abstract class VerifyBytecodeVersion : DefaultTask() {

    @get:InputFiles
    @get:PathSensitive(PathSensitivity.RELATIVE)
    abstract val classes: ConfigurableFileCollection

    /** The highest allowed Java version, for example 8. */
    @get:Input
    abstract val maxJavaVersion: Property<Int>

    @get:OutputFile
    abstract val report: RegularFileProperty

    @TaskAction
    fun verify() {
        // Class file major version = Java version + 44 (Java 8 is 52).
        val maxMajor = maxJavaVersion.get() + 44
        val classFiles = classes.asFileTree.matching {
            include("**/*.class")
            // Module descriptors and multi-release variants are only read by newer JVMs.
            exclude("**/module-info.class", "META-INF/versions/**")
        }.files.sorted()

        val tooNew = classFiles.mapNotNull { file ->
            val header = file.inputStream().use { input -> ByteArray(8).also { input.read(it) } }
            val isClassFile = header[0] == 0xCA.toByte() && header[1] == 0xFE.toByte() &&
                header[2] == 0xBA.toByte() && header[3] == 0xBE.toByte()
            if (!isClassFile) {
                throw GradleException("Not a class file: $file")
            }
            val major = ((header[6].toInt() and 0xFF) shl 8) or (header[7].toInt() and 0xFF)
            if (major > maxMajor) "${file.name} needs Java ${major - 44}" else null
        }

        if (tooNew.isNotEmpty()) {
            throw GradleException(
                "Classes newer than Java ${maxJavaVersion.get()}:\n" + tooNew.joinToString("\n") { "  $it" }
            )
        }
        report.get().asFile.writeText(
            "${classFiles.size} class files checked, all run on Java ${maxJavaVersion.get()}.\n"
        )
    }
}
