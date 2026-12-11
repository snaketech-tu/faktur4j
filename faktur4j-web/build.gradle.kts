// The browser checker: the faktur4j checks compiled to JavaScript with TeaVM, and a static page
// that reads the PDF with pdf.js. Nothing is uploaded; any static web server can serve the page.
//
//   ./gradlew :faktur4j-web:site       writes the page to faktur4j-web/build/site
//   ./gradlew :faktur4j-web:siteZip    packs it as build/distributions/faktur4j-checker-<version>.zip
//
// The module is not published to Maven Central.

import eu.snaketech.faktur4j.buildlogic.DownloadFile
import org.teavm.gradle.api.OptimizationLevel

plugins {
    java
    alias(libs.plugins.teavm)
}

description = "The faktur4j browser checker for ZUGFeRD and Factur-X invoices."

// TeaVM needs Java 17 at build time. The page runs in the browser, so the Java 8 baseline of the
// libraries does not apply here; the library code it compiles is still Java 8.
java {
    sourceCompatibility = JavaVersion.VERSION_17
    targetCompatibility = JavaVersion.VERSION_17
}

tasks.withType<JavaCompile>().configureEach {
    options.release = 17
    options.encoding = "UTF-8"
    // The TeaVM jars refer to annotations of IntelliJ that are not on the class path (-classfile).
    options.compilerArgs.addAll(listOf("-Xlint:all,-options,-processing,-classfile", "-proc:none", "-Werror"))
}

dependencies {
    implementation(project(":faktur4j-core"))
    implementation(project(":faktur4j-cii"))
    // Only the classes that do not read PDF files are reached; PDFBox is not compiled.
    implementation(project(":faktur4j-pdf"))
    implementation(teavm.libs.jsoApis)
    // CodeListResources and StaxSubstitution run inside the TeaVM compiler.
    compileOnly(libs.teavm.extension.spi)
    compileOnly(libs.teavm.extension.apis)
    // Tests of the parts that run on the JVM as well, such as the decoding of the XML.
    // Sample invoices for the tests of BrowserChecker, which run on the JVM.
    testImplementation(testFixtures(project(":faktur4j-core")))
    testImplementation(platform(libs.junit.bom))
    testImplementation(libs.junit.jupiter)
    testImplementation(libs.assertj.core)
    testRuntimeOnly(libs.junit.platform.launcher)
}

tasks.test {
    useJUnitPlatform()
}

teavm {
    js {
        mainClass = "eu.snaketech.faktur4j.web.BrowserChecker"
        targetFileName = "faktur4j.js"
        moduleType = org.teavm.gradle.api.JSModuleType.ES2015
        obfuscated = true
        optimization = OptimizationLevel.AGGRESSIVE
    }
}

// pdf.js reads the PDF in the browser. The release is pinned by its SHA-256, like the code lists.
val pdfjsVersion = "6.5.438"
val downloadPdfJs = tasks.register<DownloadFile>("downloadPdfJs") {
    group = "build"
    description = "Downloads the pinned release of pdf.js."
    url = "https://registry.npmjs.org/pdfjs-dist/-/pdfjs-dist-$pdfjsVersion.tgz"
    sha256 = "7461aefcd27c4ef0dd76f9ca5760f09466eb6b3f934432670c12132e7b3d6faa"
    target = layout.buildDirectory.file("downloads/pdfjs-dist-$pdfjsVersion.tgz")
}

val site = tasks.register<Sync>("site") {
    group = "build"
    description = "Writes the browser checker as a static site to build/site."
    into(layout.buildDirectory.dir("site"))
    from(layout.projectDirectory.dir("src/site"))
    from(tasks.named("generateJavaScript")) {
        include("**/*.js")
        eachFile { path = name }
        includeEmptyDirs = false
    }
    // pdf.js and its character maps go to pdfjs/, with its licence.
    from(downloadPdfJs.map { tarTree(it.target) }) {
        include("package/build/pdf.min.mjs", "package/build/pdf.worker.min.mjs", "package/cmaps/**",
            "package/LICENSE")
        eachFile { path = "pdfjs/" + path.removePrefix("package/").removePrefix("build/") }
        includeEmptyDirs = false
    }
    from(rootProject.layout.projectDirectory.file("LICENSE"))
    from(rootProject.layout.projectDirectory.file("docs/logo/faktur4j-icon.svg"))
    from(rootProject.layout.projectDirectory.file("docs/logo/faktur4j-avatar.png")) {
        rename { "apple-touch-icon.png" }
    }
}

// The site at faktur4j.snaketech.eu: the page plus robots.txt and sitemap.xml, which name that
// address and so stay out of the zip that others put on their own servers.
val pagesSite = tasks.register<Sync>("pagesSite") {
    group = "build"
    description = "Writes the site for GitHub Pages (faktur4j.snaketech.eu) to build/pages-site."
    into(layout.buildDirectory.dir("pages-site"))
    from(site)
    from(layout.projectDirectory.dir("src/pages"))
}

val siteZip = tasks.register<Zip>("siteZip") {
    group = "distribution"
    description = "Packs the browser checker for the GitHub release."
    archiveFileName = provider { "faktur4j-checker-${project.version}.zip" }
    destinationDirectory = layout.buildDirectory.dir("distributions")
    into("faktur4j-checker") {
        from(site)
    }
}

tasks.named("assemble") {
    dependsOn(siteZip)
}

// Reproducible archives, as in the library modules.
tasks.withType<AbstractArchiveTask>().configureEach {
    isPreserveFileTimestamps = false
    isReproducibleFileOrder = true
}
