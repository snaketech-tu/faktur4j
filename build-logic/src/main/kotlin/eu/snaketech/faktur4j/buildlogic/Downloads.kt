package eu.snaketech.faktur4j.buildlogic

import org.gradle.api.GradleException
import org.gradle.api.invocation.Gradle
import java.io.File
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URI
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.security.MessageDigest

/**
 * Downloads over HTTPS for the tasks that fetch pinned files, with a cache that survives `clean`.
 *
 * Every file is pinned by its SHA-256, so the cache is addressed by it: `<cache>/<sha256>/<name>`.
 * It lies in the Gradle user home ([cacheDirectory]) and is shared by every checkout of the
 * project. A cached file is checked against its SHA-256 each time it is used; a file that does not
 * match is downloaded again. Offline (`--offline`), a file that is not in the cache fails the build
 * instead of being downloaded.
 */
object Downloads {

    /** The download cache in the given Gradle user home. */
    fun cacheDirectory(gradleUserHome: File): File = File(gradleUserHome, "caches/faktur4j-downloads")

    /** The download cache of a build. */
    fun cacheDirectory(gradle: Gradle): File = cacheDirectory(gradle.gradleUserHomeDir)

    /**
     * Returns the file pinned by [sha256]: from the cache when it is there and intact, otherwise
     * downloaded from [url], checked and put into the cache.
     *
     * @param name the file name in the cache, for people who look into it
     * @param offline true to fail instead of downloading a file that is not in the cache
     * @param log receives a line for every download
     * @param mismatchHint what to do when the published file no longer matches the checksum
     */
    fun obtain(
        url: String,
        sha256: String,
        name: String,
        cache: File,
        offline: Boolean,
        log: (String) -> Unit,
        mismatchHint: String = "update the pinned checksum",
        fetch: (String) -> ByteArray = ::fetch,
    ): ByteArray {
        val expected = sha256.trim().lowercase()
        require(expected.matches(Regex("[0-9a-f]{64}"))) { "Not a SHA-256: $sha256" }
        val cached = File(File(cache, expected), name)
        if (cached.isFile) {
            val bytes = cached.readBytes()
            if (sha256(bytes) == expected) {
                return bytes
            }
            log("The cached $cached does not match its SHA-256; it is downloaded again.")
            cached.delete()
        }
        if (offline) {
            throw GradleException(
                "$url is not in the download cache, and Gradle runs offline (--offline).\n" +
                    "Run the build once without --offline to download it to $cached."
            )
        }
        log("Downloading $url")
        val bytes = fetch(url)
        val actual = sha256(bytes)
        if (actual != expected) {
            throw GradleException(
                "Checksum mismatch for $url:\n" +
                    "  expected $expected\n" +
                    "  actual   $actual\n" +
                    "The published file changed. Review it, then $mismatchHint."
            )
        }
        store(cached, bytes)
        return bytes
    }

    /** Writes a cache entry so that another build reading it at the same time never sees half a file. */
    private fun store(target: File, bytes: ByteArray) {
        target.parentFile.mkdirs()
        val temporary = File.createTempFile(target.name, ".part", target.parentFile)
        try {
            temporary.writeBytes(bytes)
            try {
                Files.move(temporary.toPath(), target.toPath(), StandardCopyOption.ATOMIC_MOVE)
            } catch (e: IOException) {
                // Another build has stored the same file in the meantime (on Windows the move then
                // fails); its content is the same, since the name is its checksum.
                if (!target.isFile) {
                    throw e
                }
            }
        } finally {
            temporary.delete()
        }
    }

    /** Fetches a URL, following redirects, with three attempts. */
    fun fetch(url: String): ByteArray {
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

    fun sha256(bytes: ByteArray): String =
        MessageDigest.getInstance("SHA-256").digest(bytes).joinToString("") { "%02x".format(it) }
}
