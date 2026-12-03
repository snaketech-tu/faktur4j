plugins {
    `java-platform`
}

description = "Aligns the versions of all faktur4j modules."

dependencies {
    constraints {
        api(project(":faktur4j-core"))
    }
}
