plugins {
    id("faktur4j.java-library")
    id("faktur4j.publish")
}

description = "The faktur4j JSON invoice format: a versioned JSON form of the EN16931 invoice model, " +
    "with its JSON Schema. Depends only on faktur4j-core; brings its own small JSON reader and writer."

dependencies {
    api(project(":faktur4j-core"))
    testImplementation(testFixtures(project(":faktur4j-core")))
}

// docs/invoice.schema.json and docs/examples are checked against the code by the tests.
val schemaFile = rootProject.layout.projectDirectory.file("docs/invoice.schema.json")

tasks.register<JavaExec>("updateSchema") {
    group = "documentation"
    description = "Writes the JSON Schema of the invoice format to docs/invoice.schema.json."
    classpath = sourceSets.main.get().runtimeClasspath
    mainClass = "eu.snaketech.faktur4j.json.InvoiceJsonSchema"
    args(schemaFile.asFile.path)
}

tasks.named<Test>("test") {
    inputs.file(schemaFile).withPathSensitivity(PathSensitivity.NONE)
    inputs.dir(rootProject.layout.projectDirectory.dir("docs/examples")).withPathSensitivity(PathSensitivity.RELATIVE)
}
