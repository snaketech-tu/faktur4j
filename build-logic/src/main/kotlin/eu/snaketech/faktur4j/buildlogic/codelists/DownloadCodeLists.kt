package eu.snaketech.faktur4j.buildlogic.codelists

import eu.snaketech.faktur4j.buildlogic.Downloads
import org.gradle.api.DefaultTask
import org.gradle.api.file.DirectoryProperty
import org.gradle.api.file.RegularFileProperty
import org.gradle.api.provider.Property
import org.gradle.api.tasks.CacheableTask
import org.gradle.api.tasks.InputFile
import org.gradle.api.tasks.Internal
import org.gradle.api.tasks.OutputDirectory
import org.gradle.api.tasks.PathSensitive
import org.gradle.api.tasks.PathSensitivity
import org.gradle.api.tasks.TaskAction
import java.io.File

/**
 * Downloads the genericode files named in the manifest and checks each against its pinned SHA-256.
 *
 * The files come from the download cache when they are there (see [Downloads]), so a build after
 * `clean` and an offline build need no network. The output is fully determined by the checksums in
 * the manifest, so the task is cacheable.
 */
@CacheableTask
abstract class DownloadCodeLists : DefaultTask() {

    @get:InputFile
    @get:PathSensitive(PathSensitivity.NONE)
    abstract val manifest: RegularFileProperty

    @get:OutputDirectory
    abstract val outputDirectory: DirectoryProperty

    /** The download cache; by default the one in the Gradle user home. */
    @get:Internal
    abstract val cacheDirectory: DirectoryProperty

    /** True to fail instead of downloading; by default true when Gradle runs with `--offline`. */
    @get:Internal
    abstract val offline: Property<Boolean>

    init {
        cacheDirectory.convention(project.layout.dir(project.provider { Downloads.cacheDirectory(project.gradle) }))
        offline.convention(project.gradle.startParameter.isOffline)
    }

    @TaskAction
    fun download() {
        val lists = CodeListManifest.read(manifest.get().asFile).lists
        val dir = outputDirectory.get().asFile
        val wanted = lists.map { it.file }.toSet()
        dir.listFiles()?.filter { it.name !in wanted }?.forEach { it.delete() }

        for (spec in lists) {
            val bytes = Downloads.obtain(
                url = spec.url,
                sha256 = spec.sha256,
                name = spec.file,
                cache = cacheDirectory.get().asFile,
                offline = offline.get(),
                log = { logger.lifecycle("${spec.id}: $it") },
                mismatchHint = "update list.${spec.key}.sha256 in the manifest",
            )
            File(dir, spec.file).writeBytes(bytes)
        }
    }

    companion object {
        fun sha256(bytes: ByteArray): String = Downloads.sha256(bytes)
    }
}
