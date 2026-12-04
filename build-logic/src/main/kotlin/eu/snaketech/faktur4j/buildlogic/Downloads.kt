package eu.snaketech.faktur4j.buildlogic

import org.gradle.api.GradleException
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URI
import java.security.MessageDigest

/** Downloads over HTTPS for the tasks that fetch pinned files. */
object Downloads {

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
