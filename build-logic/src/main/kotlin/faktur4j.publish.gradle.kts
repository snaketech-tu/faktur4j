// Convention plugin for every module that is published to Maven Central.
//
// The modules are published to a staging directory of the root project. The root project packs
// that directory as the bundle that the Central Portal takes (see faktur4j.root).

import org.gradle.api.publish.maven.tasks.PublishToMavenRepository

plugins {
    `maven-publish`
    signing
}

val repositoryUrl = "https://github.com/snaketech-tu/faktur4j"

publishing {
    publications {
        create<MavenPublication>("maven") {
            pom {
                name = project.name
                // The modules set their description after this plugin is applied.
                description = provider { project.description }
                url = repositoryUrl
                inceptionYear = "2026"
                licenses {
                    license {
                        name = "Apache-2.0"
                        url = "https://www.apache.org/licenses/LICENSE-2.0.txt"
                        distribution = "repo"
                    }
                }
                developers {
                    developer {
                        id = "snaketech-tu"
                        name = "SnakeTech"
                        url = "https://github.com/snaketech-tu"
                    }
                }
                scm {
                    url = repositoryUrl
                    connection = "scm:git:$repositoryUrl.git"
                    developerConnection = "scm:git:ssh://git@github.com/snaketech-tu/faktur4j.git"
                }
                issueManagement {
                    system = "GitHub"
                    url = "$repositoryUrl/issues"
                }
            }
        }
    }
    repositories {
        maven {
            name = "staging"
            url = uri(rootProject.layout.buildDirectory.dir("staging-repository"))
        }
    }
}

val publication = publishing.publications.named<MavenPublication>("maven")

plugins.withId("java-library") {
    publication { from(components["java"]) }
}
plugins.withId("java-platform") {
    publication { from(components["javaPlatform"]) }
}

// Test fixtures hold the sample invoices of the tests; they are not part of the release.
plugins.withId("java-test-fixtures") {
    val java = components["java"] as AdhocComponentWithVariants
    listOf("testFixturesApiElements", "testFixturesRuntimeElements").forEach {
        java.withVariantsFromConfiguration(configurations[it]) { skip() }
    }
}

// The bundle must hold this version only, so the root project empties the staging directory first.
tasks.withType<PublishToMavenRepository>().configureEach {
    mustRunAfter(":cleanStagingRepository")
}

// Maven Central takes signed files only. The key comes from the environment, as an ASCII-armoured
// private key; without it (every build but a release) nothing is signed.
val signingKey = providers.environmentVariable("SIGNING_KEY").filter { it.isNotBlank() }
val signingPassword = providers.environmentVariable("SIGNING_PASSWORD")

signing {
    if (signingKey.isPresent) {
        useInMemoryPgpKeys(signingKey.get(), signingPassword.orNull)
        sign(publication.get())
    }
}
