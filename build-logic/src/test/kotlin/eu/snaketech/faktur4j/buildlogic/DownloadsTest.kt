package eu.snaketech.faktur4j.buildlogic

import org.assertj.core.api.Assertions.assertThat
import org.assertj.core.api.Assertions.assertThatThrownBy
import org.gradle.api.GradleException
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir
import java.io.File

class DownloadsTest {

    @TempDir
    lateinit var cache: File

    private val content = "the published file".toByteArray()
    private val sha = Downloads.sha256(content)
    private val url = "https://example.org/list.xml"
    private val fetched = mutableListOf<String>()
    private val log = mutableListOf<String>()

    private fun obtain(offline: Boolean = false, served: ByteArray = content) = Downloads.obtain(
        url, sha, "list.xml", cache, offline, { log += it },
        fetch = { fetched += it; served },
    )

    @Test
    fun `downloads a file once and then takes it from the cache`() {
        assertThat(obtain()).isEqualTo(content)
        assertThat(obtain()).isEqualTo(content)
        assertThat(fetched).containsExactly(url)
        assertThat(File(cache, "$sha/list.xml")).hasBinaryContent(content)
        assertThat(cache.walk().filter { it.name.endsWith(".part") }.toList()).isEmpty()
    }

    @Test
    fun `takes a cached file offline`() {
        obtain()
        assertThat(obtain(offline = true)).isEqualTo(content)
        assertThat(fetched).hasSize(1)
    }

    @Test
    fun `fails offline when the file is not cached`() {
        assertThatThrownBy { obtain(offline = true) }
            .isInstanceOf(GradleException::class.java)
            .hasMessageContaining(url)
            .hasMessageContaining("--offline")
        assertThat(fetched).isEmpty()
    }

    @Test
    fun `downloads a cached file again when it does not match its checksum`() {
        obtain()
        File(cache, "$sha/list.xml").writeText("damaged")
        assertThat(obtain()).isEqualTo(content)
        assertThat(fetched).hasSize(2)
        assertThat(log).anyMatch { it.contains("does not match") }
    }

    @Test
    fun `does not take a damaged cached file offline`() {
        obtain()
        File(cache, "$sha/list.xml").writeText("damaged")
        assertThatThrownBy { obtain(offline = true) }.hasMessageContaining("--offline")
    }

    @Test
    fun `refuses a download that does not match the checksum and caches nothing`() {
        assertThatThrownBy { obtain(served = "changed".toByteArray()) }
            .hasMessageContaining("Checksum mismatch")
            .hasMessageContaining(sha)
        assertThat(File(cache, "$sha/list.xml")).doesNotExist()
    }
}
