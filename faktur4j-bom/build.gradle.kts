plugins {
    `java-platform`
    id("faktur4j.publish")
}

description = "Aligns the versions of all faktur4j modules."

dependencies {
    constraints {
        api(project(":faktur4j-core"))
        api(project(":faktur4j-cii"))
        api(project(":faktur4j-ubl"))
        api(project(":faktur4j-json"))
        api(project(":faktur4j-pdf"))
        api(project(":faktur4j-verapdf"))
    }
}
