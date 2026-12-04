package eu.snaketech.faktur4j.buildlogic

import org.gradle.api.DefaultTask
import org.gradle.api.GradleException
import org.gradle.api.file.RegularFileProperty
import org.gradle.api.provider.Property
import org.gradle.api.tasks.CacheableTask
import org.gradle.api.tasks.Input
import org.gradle.api.tasks.OutputFile
import org.gradle.api.tasks.TaskAction

/**
 * Downloads one file and checks it against its pinned SHA-256.
 *
 * The output is fully determined by the checksum, so the task is cacheable. A file that is already
 * present with the right checksum is not downloaded again.
 */
@CacheableTask
abstract class DownloadFile : DefaultTask() {

    @get:Input
    abstract val url: Property<String>

    @get:Input
    abstract val sha256: Property<String>

    @get:OutputFile
    abstract val target: RegularFileProperty

    @TaskAction
    fun download() {
        val file = target.get().asFile
        val expected = sha256.get().trim().lowercase()
        if (file.isFile && Downloads.sha256(file.readBytes()) == expected) {
            return
        }
        logger.lifecycle("Downloading ${url.get()}")
        val bytes = Downloads.fetch(url.get())
        val actual = Downloads.sha256(bytes)
        if (actual != expected) {
            throw GradleException(
                "Checksum mismatch for ${url.get()}:\n" +
                    "  expected $expected\n" +
                    "  actual   $actual\n" +
                    "The published file changed. Review it, then update the pinned checksum."
            )
        }
        file.parentFile.mkdirs()
        file.writeBytes(bytes)
    }
}
