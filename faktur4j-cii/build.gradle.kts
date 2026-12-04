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
}
