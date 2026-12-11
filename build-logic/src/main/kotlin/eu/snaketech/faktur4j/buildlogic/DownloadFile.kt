package eu.snaketech.faktur4j.buildlogic

import org.gradle.api.DefaultTask
import org.gradle.api.file.DirectoryProperty
import org.gradle.api.file.RegularFileProperty
import org.gradle.api.provider.Property
import org.gradle.api.tasks.CacheableTask
import org.gradle.api.tasks.Input
import org.gradle.api.tasks.Internal
import org.gradle.api.tasks.OutputFile
import org.gradle.api.tasks.TaskAction

/**
 * Downloads one file and checks it against its pinned SHA-256.
 *
 * The file comes from the download cache when it is there (see [Downloads]), so a build after
 * `clean` and an offline build need no network. The output is fully determined by the checksum,
 * so the task is cacheable.
 */
@CacheableTask
abstract class DownloadFile : DefaultTask() {

    @get:Input
    abstract val url: Property<String>

    @get:Input
    abstract val sha256: Property<String>

    @get:OutputFile
    abstract val target: RegularFileProperty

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
        val file = target.get().asFile
        val bytes = Downloads.obtain(
            url = url.get(),
            sha256 = sha256.get(),
            name = file.name,
            cache = cacheDirectory.get().asFile,
            offline = offline.get(),
            log = logger::lifecycle,
        )
        file.parentFile.mkdirs()
        file.writeBytes(bytes)
    }
}
