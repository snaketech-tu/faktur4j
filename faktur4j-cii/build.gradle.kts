import java.util.Properties

plugins {
    id("faktur4j.java-library")
    id("faktur4j.publish")
    id("faktur4j.kosit")
}

description = "Reads and writes invoices in the UN/CEFACT Cross Industry Invoice syntax (CII D16B), " +
    "as used by ZUGFeRD, Factur-X and XRechnung. Depends only on faktur4j-core."

dependencies {
    api(project(":faktur4j-core"))
    testImplementation(testFixtures(project(":faktur4j-core")))
    // Runs the official Factur-X Schematron (XSLT 2.0) on the XML the tests write.
    testImplementation(libs.saxon.he)
}

// -PfacturxExamples=<folder> runs OfficialExamplesTest and OfficialDifferentialTest on the example invoices of the ZUGFeRD /
// Factur-X information package (its "Examples" folder). FeRD publishes them behind a download
// form, so they are not part of the repository.
val facturxExamples = providers.gradleProperty("facturxExamples")
tasks.named<Test>("test") {
    if (facturxExamples.isPresent) {
        systemProperty("faktur4j.facturxExamples", facturxExamples.get())
        // The folder lies outside the build; run the test every time instead of tracking it.
        outputs.upToDateWhen { false }
    }
}

// The code list rules (BR-CL) of faktur4j-core check the codes that the official CEN artefacts
// allow. The file with those codes is written from the artefacts in the pinned KoSIT configuration
// (which has both the CII and the UBL artefact); CI checks that it still matches them.
val kositSource = Properties().apply {
    rootProject.file("gradle/kosit.properties").inputStream().use { load(it) }
}.getProperty("configuration.url")
val unpackKositConfiguration = tasks.named<Sync>("unpackKositConfiguration")
val en16931CodeLists = project(":faktur4j-core").layout.projectDirectory
    .file("src/main/resources/eu/snaketech/faktur4j/core/rules/en16931-code-lists.properties")

tasks.register<eu.snaketech.faktur4j.buildlogic.en16931.En16931CodeListsTask>("checkEn16931CodeLists") {
    group = "verification"
    description = "Checks that the EN16931 code lists of faktur4j-core match the official CEN artefacts."
    configuration.fileProvider(unpackKositConfiguration.map { it.destinationDir })
    source = kositSource
    codeLists = en16931CodeLists
    facturXExtended = layout.projectDirectory.file("src/test/resources/facturx/EXTENDED/FACTUR-X_EXTENDED.xslt")
    update = false
}

tasks.register<eu.snaketech.faktur4j.buildlogic.en16931.En16931CodeListsTask>("updateEn16931CodeLists") {
    description = "Writes the EN16931 code lists of faktur4j-core from the official CEN artefacts."
    configuration.fileProvider(unpackKositConfiguration.map { it.destinationDir })
    source = kositSource
    codeLists = en16931CodeLists
    facturXExtended = layout.projectDirectory.file("src/test/resources/facturx/EXTENDED/FACTUR-X_EXTENDED.xslt")
    update = true
}
