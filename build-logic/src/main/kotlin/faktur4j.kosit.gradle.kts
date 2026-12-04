// Convention plugin for a module whose tests write valid sample invoices to build/samples.
//
// The task kositValidate hands those samples to the KoSIT validator with the official XRechnung
// configuration, the same check German public authorities run on incoming invoices. The validator
// comes from Maven Central; the configuration is downloaded as pinned in gradle/kosit.properties.
// The task is not part of "check", so that a build needs no access to the download host; CI runs it.

import eu.snaketech.faktur4j.buildlogic.DownloadFile
import eu.snaketech.faktur4j.buildlogic.KositArguments
import java.util.Properties

plugins {
    java
}

val libs = versionCatalogs.named("libs")

val pinned = Properties().apply {
    rootProject.file("gradle/kosit.properties").inputStream().use { load(it) }
}

val kositValidator = configurations.create("kositValidator") {
    isCanBeConsumed = false
    isCanBeResolved = true
}

dependencies {
    // The plain jar comes without the libraries it needs; "standalone" is the one that runs.
    kositValidator(libs.findLibrary("kosit-validator").get().map { "${it.group}:${it.name}:${it.version}:standalone" })
}

val samplesDirectory = layout.buildDirectory.dir("samples")

tasks.named<Test>("test") {
    // Declared so that the samples come back with the test results from the build cache.
    outputs.dir(samplesDirectory)
}

val downloadKositConfiguration = tasks.register<DownloadFile>("downloadKositConfiguration") {
    group = "verification"
    description = "Downloads the pinned XRechnung configuration of the KoSIT validator and checks its SHA-256."
    url = pinned.getProperty("configuration.url")
    sha256 = pinned.getProperty("configuration.sha256")
    target = layout.buildDirectory.file("kosit/configuration.zip")
}

val unpackKositConfiguration = tasks.register<Sync>("unpackKositConfiguration") {
    from(zipTree(downloadKositConfiguration.flatMap { it.target }))
    into(layout.buildDirectory.dir("kosit/configuration"))
}

tasks.register<JavaExec>("kositValidate") {
    group = "verification"
    description = "Checks the sample invoices written by the tests with the KoSIT validator for XRechnung."
    dependsOn(tasks.named("test"))
    classpath = kositValidator
    mainClass = "de.kosit.validationtool.cmd.CommandLineApplication"
    argumentProviders.add(objects.newInstance<KositArguments>().apply {
        configuration.fileProvider(unpackKositConfiguration.map { it.destinationDir })
        samples = samplesDirectory
        reports = layout.buildDirectory.dir("reports/kosit")
    })
}
