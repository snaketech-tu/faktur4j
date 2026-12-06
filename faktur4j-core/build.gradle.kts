plugins {
    id("faktur4j.java-library")
    id("faktur4j.publish")
    id("faktur4j.codelists")
    `java-test-fixtures`
}

description = "The EN16931 semantic model, value types, calculation and business rules. No runtime dependencies."

// Deliberately no api or implementation dependencies.

// The test fixtures hold the sample invoices that the tests of all modules share.
dependencies {
    testImplementation(testFixtures(project(":faktur4j-core")))
}

// EveryRuleTest compares the coverage list in the docs with the rule cases.
tasks.named<Test>("test") {
    inputs.file(rootProject.file("docs/business-rules.md"))
        .withPathSensitivity(PathSensitivity.RELATIVE)
        .withPropertyName("businessRules")
}
