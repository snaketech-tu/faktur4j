plugins {
    id("faktur4j.java-library")
    id("faktur4j.publish")
    `java-test-fixtures`
}

description = "Renders invoices as PDF/A-3, embeds invoice XML in PDF/A files and reads it back: the hybrid " +
    "invoices of ZUGFeRD and Factur-X. Built on Apache PDFBox."

dependencies {
    api(project(":faktur4j-core"))
    implementation(libs.pdfbox)

    testFixturesImplementation(libs.pdfbox)
    testImplementation(libs.pdfbox)
    testImplementation(project(":faktur4j-cii"))
    testImplementation(project(":faktur4j-ubl"))
    testImplementation(project(":faktur4j-verapdf"))
    testImplementation(testFixtures(project(":faktur4j-core")))
}

// ErrorCodesDocTest compares docs/error-codes.md with the rules; -PupdateDocs writes the page again.
tasks.named<Test>("test") {
    inputs.file(rootProject.file("docs/error-codes.md"))
        .withPathSensitivity(PathSensitivity.RELATIVE)
        .withPropertyName("errorCodes")
    systemProperty("faktur4j.updateDocs", providers.gradleProperty("updateDocs").isPresent.toString())
}
