pluginManagement {
    includeBuild("build-logic")
}

dependencyResolutionManagement {
    repositoriesMode = RepositoriesMode.FAIL_ON_PROJECT_REPOS
    repositories {
        mavenCentral()
    }
}

rootProject.name = "faktur4j"

include("faktur4j-bom")
include("faktur4j-core")
include("faktur4j-cii")
include("faktur4j-json")
