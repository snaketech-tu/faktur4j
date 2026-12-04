// Convention plugin for the root project: checks that apply to the repository as a whole.

import eu.snaketech.faktur4j.buildlogic.CleanRoomCheck

plugins {
    base
}

val cleanRoomCheck = tasks.register<CleanRoomCheck>("cleanRoomCheck") {
    group = "verification"
    description = "Fails if any file of the library refers to the mustangproject code base (clean-room rule)."
    rootDirectory = layout.projectDirectory
    files.from(fileTree(layout.projectDirectory) {
        exclude(
            ".git/**", "**/.gradle/**", "**/build/**", "**/.kotlin/**",
            ".idea/**", ".vscode/**", "**/*.jar",
        )
        // The benchmarks are a build of their own that measures that code base through its
        // released jars. No library module can depend on them.
        exclude("benchmarks/**")
    })
    forbiddenPatterns = listOf("org[./]mustangproject")
    // The files that state or enforce the rule have to name what is forbidden.
    allowedFiles = setOf(
        "CONTRIBUTING.md",
        "build-logic/src/main/kotlin/faktur4j.root.gradle.kts",
        "build-logic/src/main/kotlin/faktur4j.java-library.gradle.kts",
    )
    report = layout.buildDirectory.file("reports/clean-room/report.txt")
}

tasks.named("check") {
    dependsOn(cleanRoomCheck)
}

// The build logic has its own tests (code list reader and generator); run them with every check.
tasks.named("check") {
    dependsOn(gradle.includedBuild("build-logic").task(":check"))
}
