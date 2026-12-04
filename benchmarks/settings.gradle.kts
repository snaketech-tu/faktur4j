// A build of its own, on purpose: it is the only place that may depend on mustangproject,
// and only to measure it. The library build (the parent directory) neither includes nor knows it.

dependencyResolutionManagement {
    repositoriesMode = RepositoriesMode.FAIL_ON_PROJECT_REPOS
    repositories {
        mavenCentral()
    }
    versionCatalogs {
        create("libs") {
            from(files("../gradle/libs.versions.toml"))
        }
    }
}

rootProject.name = "faktur4j-benchmarks"

// The faktur4j modules come from the working tree, not from a published version.
includeBuild("..")
