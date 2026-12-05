plugins {
    id("faktur4j.java-library")
    application
}

description = "The faktur4j command line tool and REST server: creates, renders, embeds, extracts, " +
    "validates and converts invoices without writing Java."

dependencies {
    implementation(project(":faktur4j-core"))
    implementation(project(":faktur4j-cii"))
    implementation(project(":faktur4j-ubl"))
    implementation(project(":faktur4j-json"))
    implementation(project(":faktur4j-pdf"))
    implementation(project(":faktur4j-verapdf"))

    testImplementation(libs.pdfbox)
    testImplementation(testFixtures(project(":faktur4j-core")))
    testImplementation(testFixtures(project(":faktur4j-pdf")))
}

application {
    applicationName = "faktur4j"
    mainClass = "eu.snaketech.faktur4j.cli.Main"
}

// The downloads and the Docker image carry the licence and the changes with them.
distributions {
    main {
        contents {
            from(rootProject.layout.projectDirectory) {
                include("LICENSE", "CHANGELOG.md")
            }
        }
    }
}

tasks.named<Jar>("jar") {
    manifest {
        attributes("Implementation-Version" to project.version)
    }
}

// The examples of docs/migrating-from-mustang.md are compared with MigrationGuideTest.
tasks.named<Test>("test") {
    inputs.file(rootProject.layout.projectDirectory.file("docs/migrating-from-mustang.md"))
        .withPathSensitivity(PathSensitivity.NONE)
}
