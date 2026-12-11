// Convention plugin for a module that ships code lists generated from genericode files.
//
// The module keeps its manifest in src/codelists/codelists.properties. The build downloads the
// pinned files once into the download cache of the Gradle user home (see Downloads), checks their
// SHA-256 and generates one Java class and one resource per list.

import eu.snaketech.faktur4j.buildlogic.codelists.DownloadCodeLists
import eu.snaketech.faktur4j.buildlogic.codelists.GenerateCodeLists

plugins {
    java
}

val manifestFile = layout.projectDirectory.file("src/codelists/codelists.properties")

val downloadCodeLists = tasks.register<DownloadCodeLists>("downloadCodeLists") {
    group = "build"
    description = "Downloads the genericode files named in the code list manifest and checks their SHA-256."
    manifest = manifestFile
    outputDirectory = layout.buildDirectory.dir("codelists/genericode")
}

val generateCodeLists = tasks.register<GenerateCodeLists>("generateCodeLists") {
    group = "build"
    description = "Generates the code list class and resources from the genericode files."
    manifest = manifestFile
    sourceDirectory = downloadCodeLists.flatMap { it.outputDirectory }
    javaOutputDirectory = layout.buildDirectory.dir("generated/sources/codelists/java")
    resourceOutputDirectory = layout.buildDirectory.dir("generated/resources/codelists")
}

sourceSets.named("main") {
    java.srcDir(generateCodeLists.flatMap { it.javaOutputDirectory })
    resources.srcDir(generateCodeLists.flatMap { it.resourceOutputDirectory })
}
