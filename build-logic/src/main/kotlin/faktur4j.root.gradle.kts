// Convention plugin for the root project: checks that apply to the repository as a whole.

import eu.snaketech.faktur4j.buildlogic.CleanRoomCheck
import eu.snaketech.faktur4j.buildlogic.VerifyCentralBundle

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
        // Another checkout inside this one, such as a git worktree, is not part of it; its
        // benchmarks would fail the check.
        exclude { it.isDirectory && it.file.resolve(".git").exists() }
        // The local data of developer tools, such as a code index of the whole checkout including
        // the benchmarks, is not part of the library either.
        exclude(".codegraph/**", ".claude/**")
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

// The release for Maven Central. Every published module (faktur4j.publish) writes into one staging
// directory, which is checked and packed as the bundle that the Central Portal takes.
val publishedLibraries = listOf(
    "faktur4j-core", "faktur4j-cii", "faktur4j-ubl", "faktur4j-json", "faktur4j-pdf", "faktur4j-verapdf",
)
val publishedPlatforms = listOf("faktur4j-bom")
val stagingRepository = layout.buildDirectory.dir("staging-repository")

val cleanStagingRepository = tasks.register<Delete>("cleanStagingRepository") {
    delete(stagingRepository)
}

val stageRelease = tasks.register("stageRelease") {
    group = "publishing"
    description = "Publishes all modules of the release to build/staging-repository."
    dependsOn(cleanStagingRepository)
    dependsOn((publishedLibraries + publishedPlatforms).map { ":$it:publishAllPublicationsToStagingRepository" })
}

val verifyCentralBundle = tasks.register<VerifyCentralBundle>("verifyCentralBundle") {
    group = "verification"
    description = "Fails if the staged release does not meet the requirements of Maven Central."
    dependsOn(stageRelease)
    repository = stagingRepository
    groupId = provider { project.group.toString() }
    version = provider { project.version.toString() }
    libraries = publishedLibraries
    platforms = publishedPlatforms
    // A release build has the signing key (see faktur4j.publish) and must then sign every file.
    signed = providers.environmentVariable("SIGNING_KEY").map { it.isNotBlank() }.orElse(false)
    report = layout.buildDirectory.file("reports/central-bundle/report.txt")
}

tasks.register<Zip>("centralBundle") {
    group = "publishing"
    description = "Packs the checked release as the bundle for the Maven Central Portal."
    dependsOn(verifyCentralBundle)
    from(stagingRepository)
    // Central writes the version index itself.
    exclude("**/maven-metadata.xml*")
    archiveBaseName = "faktur4j"
    archiveClassifier = "central-bundle"
    destinationDirectory = layout.buildDirectory.dir("distributions")
    isPreserveFileTimestamps = false
    isReproducibleFileOrder = true
}
