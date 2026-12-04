plugins {
    id("faktur4j.java-library")
    id("faktur4j.publish")
    id("faktur4j.kosit")
}

description = "Reads and writes invoices and credit notes in the UBL 2.1 syntax, as used by XRechnung and Peppol. " +
    "Depends only on faktur4j-core."

dependencies {
    api(project(":faktur4j-core"))
    testImplementation(testFixtures(project(":faktur4j-core")))
}
