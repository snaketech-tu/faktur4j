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
