package eu.snaketech.faktur4j.buildlogic.codelists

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
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URI
import java.security.MessageDigest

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
            val bytes = fetch(spec.url)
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

    private fun fetch(url: String): ByteArray {
        var lastError: IOException? = null
        for (attempt in 1..3) {
            try {
                val connection = URI(url).toURL().openConnection() as HttpURLConnection
                connection.connectTimeout = 30_000
                connection.readTimeout = 60_000
                connection.instanceFollowRedirects = true
                try {
                    val status = connection.responseCode
                    if (status != 200) {
                        throw IOException("HTTP $status")
                    }
                    return connection.inputStream.use { it.readBytes() }
                } finally {
                    connection.disconnect()
                }
            } catch (e: IOException) {
                lastError = e
                if (attempt < 3) {
                    Thread.sleep(2_000L * attempt)
                }
            }
        }
        throw GradleException("Could not download $url: ${lastError?.message}", lastError)
    }

    companion object {
        fun sha256(bytes: ByteArray): String =
            MessageDigest.getInstance("SHA-256").digest(bytes).joinToString("") { "%02x".format(it) }
    }
}
