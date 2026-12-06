// Convention plugin for a module whose tests write valid sample invoices to build/samples.
//
// The task kositValidate hands those samples to the KoSIT validator with the official XRechnung
// configuration, the same check German public authorities run on incoming invoices. The validator
// comes from Maven Central; the configuration is downloaded as pinned in gradle/kosit.properties.
// The task is not part of "check", so that a build needs no access to the download host; CI runs it.

import eu.snaketech.faktur4j.buildlogic.DownloadFile
import eu.snaketech.faktur4j.buildlogic.KositArguments
import eu.snaketech.faktur4j.buildlogic.VerifyKositRuleCases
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
val ruleCasesDirectory = layout.buildDirectory.dir("rule-cases")

tasks.named<Test>("test") {
    // Declared so that the samples come back with the test results from the build cache.
    outputs.dir(samplesDirectory)
    outputs.dir(ruleCasesDirectory)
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

// The rule cases: for every business rule an invoice that keeps it and one that breaks it, as
// written by RuleCaseFilesTest together with what the official rules should say about each file.
val ruleCaseReports = layout.buildDirectory.dir("reports/kosit-rule-cases")

val kositRuleCasesRun = tasks.register<JavaExec>("kositRuleCasesRun") {
    description = "Runs the KoSIT validator on the rule case invoices written by the tests."
    dependsOn(tasks.named("test"))
    classpath = kositValidator
    mainClass = "de.kosit.validationtool.cmd.CommandLineApplication"
    // The validator fails when it refuses an invoice; half of the rule cases are meant to be refused.
    isIgnoreExitValue = true
    // Old reports would hide a file that the validator no longer checks.
    val reportsDirectory = ruleCaseReports
    doFirst { reportsDirectory.get().asFile.deleteRecursively() }
    argumentProviders.add(objects.newInstance<KositArguments>().apply {
        configuration.fileProvider(unpackKositConfiguration.map { it.destinationDir })
        samples = ruleCasesDirectory
        reports = ruleCaseReports
    })
}

tasks.register<VerifyKositRuleCases>("kositRuleCases") {
    group = "verification"
    description = "Checks that the KoSIT validator accepts and refuses the rule case invoices as the tests expect."
    dependsOn(kositRuleCasesRun)
    cases = ruleCasesDirectory
    reports = ruleCaseReports
    summary = layout.buildDirectory.file("kosit-rule-cases-summary.txt")
}
