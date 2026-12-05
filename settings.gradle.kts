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
include("faktur4j-pdf")
include("faktur4j-verapdf")
include("faktur4j-ubl")
include("faktur4j-cli")
include("faktur4j-web")
