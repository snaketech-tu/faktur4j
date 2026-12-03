// Convention plugin for every faktur4j library module.

plugins {
    `java-library`
    jacoco
}

val libs = versionCatalogs.named("libs")

java {
    withSourcesJar()
    withJavadocJar()
}

// Java 8 baseline: compiled with release 8 on the build JDK (17+), so no newer API can slip in.
tasks.withType<JavaCompile>().configureEach {
    options.release = 8
    options.encoding = "UTF-8"
    // "-options" silences the "release 8 is obsolete" notice from newer JDKs.
    options.compilerArgs.addAll(listOf("-Xlint:all,-options,-processing", "-Werror"))
}

tasks.withType<Javadoc>().configureEach {
    (options as StandardJavadocDocletOptions).apply {
        encoding = "UTF-8"
        addStringOption("Xdoclint:all,-missing", "-quiet")
    }
}

// Reproducible archives.
tasks.withType<AbstractArchiveTask>().configureEach {
    isPreserveFileTimestamps = false
    isReproducibleFileOrder = true
}

tasks.named<Jar>("jar") {
    manifest {
        attributes("Automatic-Module-Name" to project.name.replace('-', '.').replace("faktur4j.", "eu.snaketech.faktur4j."))
    }
}

configurations.configureEach {
    resolutionStrategy {
        // Fail instead of silently picking a version when two dependencies disagree.
        failOnVersionConflict()
        // Clean-room rule: no code from mustangproject, not even as a test dependency.
        eachDependency {
            if (requested.group == "org.mustangproject") {
                throw GradleException("Clean-room rule: ${requested.group}:${requested.name} must not be used.")
            }
        }
    }
}

dependencies {
    testImplementation(platform(libs.findLibrary("junit-bom").get()))
    testImplementation(libs.findLibrary("junit-jupiter").get())
    testImplementation(libs.findLibrary("assertj-core").get())
    testRuntimeOnly(libs.findLibrary("junit-platform-launcher").get())
}

jacoco {
    toolVersion = libs.findVersion("jacoco").get().requiredVersion
}

// -PtestJavaVersion=8 runs the tests on that JDK instead of the build JDK.
// CI points Gradle at the installed JDKs with org.gradle.java.installations.fromEnv.
val testJavaVersion = providers.gradleProperty("testJavaVersion")

tasks.named<Test>("test") {
    useJUnitPlatform()
    testLogging {
        events("failed")
        exceptionFormat = org.gradle.api.tasks.testing.logging.TestExceptionFormat.FULL
    }
    if (testJavaVersion.isPresent) {
        javaLauncher = javaToolchains.launcherFor {
            languageVersion = JavaLanguageVersion.of(testJavaVersion.get())
        }
        // Coverage is measured once, on the build JDK.
        extensions.configure<JacocoTaskExtension> { isEnabled = false }
    } else {
        finalizedBy(tasks.named("jacocoTestReport"))
    }
}

tasks.named<JacocoReport>("jacocoTestReport") {
    reports {
        xml.required = true
        html.required = true
    }
}

tasks.named<JacocoCoverageVerification>("jacocoTestCoverageVerification") {
    violationRules {
        rule {
            limit {
                counter = "LINE"
                minimum = "0.85".toBigDecimal()
            }
        }
    }
}

tasks.named("check") {
    if (!testJavaVersion.isPresent) {
        dependsOn(tasks.named("jacocoTestCoverageVerification"))
    }
}
