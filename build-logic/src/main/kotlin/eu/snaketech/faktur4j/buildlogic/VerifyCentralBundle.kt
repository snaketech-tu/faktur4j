package eu.snaketech.faktur4j.buildlogic

import java.io.File
import java.security.MessageDigest
import javax.xml.parsers.DocumentBuilderFactory
import org.gradle.api.DefaultTask
import org.gradle.api.GradleException
import org.gradle.api.file.DirectoryProperty
import org.gradle.api.file.RegularFileProperty
import org.gradle.api.provider.ListProperty
import org.gradle.api.provider.Property
import org.gradle.api.tasks.Input
import org.gradle.api.tasks.InputDirectory
import org.gradle.api.tasks.OutputFile
import org.gradle.api.tasks.PathSensitive
import org.gradle.api.tasks.PathSensitivity
import org.gradle.api.tasks.TaskAction
import org.w3c.dom.Element

/**
 * Fails if the staged release does not meet the requirements of Maven Central.
 *
 * Central refuses a deployment as a whole when a single file is missing, and a published version
 * can never be replaced. So every build checks what a release would upload: the expected modules
 * and nothing else, a POM with the required metadata, jars with sources and Javadoc, MD5 and SHA-1
 * checksums that match and, for a release, a signature for every file.
 */
abstract class VerifyCentralBundle : DefaultTask() {

    /** The staging repository in Maven layout. */
    @get:InputDirectory
    @get:PathSensitive(PathSensitivity.RELATIVE)
    abstract val repository: DirectoryProperty

    @get:Input
    abstract val groupId: Property<String>

    @get:Input
    abstract val version: Property<String>

    /** The modules that are published with a jar, a sources jar and a Javadoc jar. */
    @get:Input
    abstract val libraries: ListProperty<String>

    /** The modules that are published as a POM only. */
    @get:Input
    abstract val platforms: ListProperty<String>

    /** Whether every file has to carry a signature, as Maven Central demands. */
    @get:Input
    abstract val signed: Property<Boolean>

    @get:OutputFile
    abstract val report: RegularFileProperty

    @TaskAction
    fun verify() {
        if (version.get().endsWith("-SNAPSHOT")) {
            throw GradleException(
                "Version ${version.get()} is a snapshot, and Maven Central takes releases only. " +
                    "Name the version of the release, for example -Pversion=1.0.0."
            )
        }
        val problems = mutableListOf<String>()
        val groupDirectory = repository.get().asFile.resolve(groupId.get().replace('.', '/'))
        val expected = (libraries.get() + platforms.get()).toSortedSet()
        val found = (groupDirectory.listFiles() ?: emptyArray()).filter { it.isDirectory }.map { it.name }.toSortedSet()
        (expected - found).forEach { problems += "$it: not staged" }
        (found - expected).forEach { problems += "$it: staged, but not meant to be published" }

        var checkedFiles = 0
        for (module in expected.intersect(found)) {
            val moduleDirectory = groupDirectory.resolve(module)
            val versions = (moduleDirectory.listFiles() ?: emptyArray()).filter { it.isDirectory }.map { it.name }
            if (versions != listOf(version.get())) {
                problems += "$module: staged versions $versions, expected only ${version.get()}"
                continue
            }
            val directory = moduleDirectory.resolve(version.get())
            val base = "$module-${version.get()}"
            val wanted = if (module in platforms.get()) {
                listOf("$base.pom")
            } else {
                listOf("$base.pom", "$base.jar", "$base-sources.jar", "$base-javadoc.jar")
            }
            val files = (directory.listFiles() ?: emptyArray())
                .filter { it.isFile && !isCompanion(it.name) }
                .sortedBy { it.name }
            wanted.filter { name -> files.none { it.name == name } }.forEach { problems += "$module: $it is missing" }
            // Gradle Module Metadata is welcome on Central; anything else is not expected.
            files.map { it.name }.filter { it !in wanted && it != "$base.module" }.forEach {
                problems += "$module: unexpected file $it"
            }
            for (file in files) {
                checkedFiles++
                checkChecksum(file, "md5", "MD5", problems)
                checkChecksum(file, "sha1", "SHA-1", problems)
                val signature = File(file.path + ".asc")
                if (signed.get() && (!signature.isFile || signature.length() == 0L)) {
                    problems += "${file.name}: not signed"
                }
            }
            val pom = directory.resolve("$base.pom")
            if (pom.isFile) {
                checkPom(pom, module, problems)
            }
        }

        if (problems.isNotEmpty()) {
            throw GradleException(
                "The staged release does not meet the requirements of Maven Central:\n" +
                    problems.joinToString("\n") { "  $it" }
            )
        }
        report.get().asFile.writeText(
            "${expected.size} modules and $checkedFiles files of version ${version.get()} checked, " +
                (if (signed.get()) "all signed" else "not signed") + ".\n"
        )
    }

    private fun isCompanion(name: String): Boolean =
        COMPANION_SUFFIXES.any { name.endsWith(it) } || name.startsWith("maven-metadata.xml")

    private fun checkChecksum(file: File, extension: String, algorithm: String, problems: MutableList<String>) {
        val checksumFile = File(file.path + "." + extension)
        if (!checksumFile.isFile) {
            problems += "${file.name}: no $algorithm checksum"
            return
        }
        val actual = MessageDigest.getInstance(algorithm).digest(file.readBytes())
            .joinToString("") { "%02x".format(it) }
        if (checksumFile.readText().trim() != actual) {
            problems += "${file.name}: the $algorithm checksum does not match"
        }
    }

    private fun checkPom(pom: File, module: String, problems: MutableList<String>) {
        val factory = DocumentBuilderFactory.newInstance()
        factory.setFeature("http://apache.org/xml/features/disallow-doctype-decl", true)
        val project = factory.newDocumentBuilder().parse(pom).documentElement
        fun require(description: String, vararg path: String) {
            var element: Element? = project
            for (name in path) {
                element = element?.let { child(it, name) }
            }
            if (element == null || element.textContent.trim().isEmpty()) {
                problems += "$module: the POM has no $description"
            }
        }
        require("groupId", "groupId")
        require("artifactId", "artifactId")
        require("version", "version")
        require("name", "name")
        require("description", "description")
        require("url", "url")
        require("licence name", "licenses", "license", "name")
        require("licence url", "licenses", "license", "url")
        require("developer name", "developers", "developer", "name")
        require("scm url", "scm", "url")
        require("scm connection", "scm", "connection")
        if (child(project, "version")?.textContent?.trim() != version.get()) {
            problems += "$module: the POM does not carry version ${version.get()}"
        }
    }

    private fun child(parent: Element, name: String): Element? {
        val children = parent.childNodes
        for (index in 0 until children.length) {
            val node = children.item(index)
            if (node is Element && node.tagName == name) {
                return node
            }
        }
        return null
    }

    private companion object {
        val COMPANION_SUFFIXES = listOf(".md5", ".sha1", ".sha256", ".sha512", ".asc")
    }
}
