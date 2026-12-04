plugins {
    id("faktur4j.java-library")
    id("faktur4j.publish")
}

description = "Checks PDF files against PDF/A with veraPDF. Optional: veraPDF is licensed under " +
    "GPLv3+ or MPLv2+, so it is kept out of the other modules."

dependencies {
    api(project(":faktur4j-core"))
    implementation(libs.verapdf.validation)
    testImplementation(testFixtures(project(":faktur4j-pdf")))
    constraints {
        // veraPDF's own modules ask for two versions of the JAXB API; the released one is used.
        implementation("javax.xml.bind:jaxb-api") {
            version { strictly("2.3.1") }
        }
    }
}
