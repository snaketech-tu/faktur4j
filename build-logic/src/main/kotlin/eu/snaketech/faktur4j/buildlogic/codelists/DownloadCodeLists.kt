package eu.snaketech.faktur4j.buildlogic.codelists

import eu.snaketech.faktur4j.buildlogic.Downloads
import org.gradle.api.DefaultTask
import org.gradle.api.GradleException
import org.gradle.api.file.DirectoryProperty
import org.gradle.api.file.RegularFileProperty
import org.gradle.api.tasks.CacheableTask
import org.gradle.api.tasks.InputFile
import org.gradle.api.tasks.OutputDirectory
import org.gradle.api.tasks.PathSensitive
import org.gradle.api.tasks.PathSensitivity
import org.gradle.api.tasks.TaskAction
import java.io.File

/**
 * Downloads the genericode files named in the manifest and checks each against its pinned SHA-256.
 *
 * The output is fully determined by the checksums in the manifest, so the task is cacheable.
 * A file that is already present with the right checksum is not downloaded again.
 */
@CacheableTask
abstract class DownloadCodeLists : DefaultTask() {

    @get:InputFile
    @get:PathSensitive(PathSensitivity.NONE)
    abstract val manifest: RegularFileProperty

    @get:OutputDirectory
    abstract val outputDirectory: DirectoryProperty

    @TaskAction
    fun download() {
        val lists = CodeListManifest.read(manifest.get().asFile).lists
        val dir = outputDirectory.get().asFile
        val wanted = lists.map { it.file }.toSet()
        dir.listFiles()?.filter { it.name !in wanted }?.forEach { it.delete() }

        for (spec in lists) {
            val target = File(dir, spec.file)
            if (target.isFile && sha256(target.readBytes()) == spec.sha256) {
                continue
            }
            logger.lifecycle("Downloading ${spec.id} from ${spec.url}")
            val bytes = Downloads.fetch(spec.url)
            val actual = sha256(bytes)
            if (actual != spec.sha256) {
                throw GradleException(
                    "Checksum mismatch for ${spec.id} (${spec.url}):\n" +
                        "  expected ${spec.sha256}\n" +
                        "  actual   $actual\n" +
                        "The published file changed. Review it, then update list.${spec.key}.sha256 in the manifest."
                )
            }
            target.writeBytes(bytes)
        }
    }

    companion object {
        fun sha256(bytes: ByteArray): String = Downloads.sha256(bytes)
    }
}
