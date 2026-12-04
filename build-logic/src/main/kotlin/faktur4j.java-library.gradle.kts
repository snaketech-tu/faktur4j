// Convention plugin for every faktur4j library module.

import eu.snaketech.faktur4j.buildlogic.VerifyBytecodeVersion

plugins {
    `java-library`
    jacoco
}

val libs = versionCatalogs.named("libs")

// The oldest Java version the libraries run on.
val javaBaseline = 8

java {
    withSourcesJar()
    withJavadocJar()
}

// Compiled with --release on the build JDK (17+), so no API newer than the baseline can slip in.
tasks.withType<JavaCompile>().configureEach {
    options.release = javaBaseline
    options.encoding = "UTF-8"
    // "-options" silences the "release 8 is obsolete" notice from newer JDKs.
    options.compilerArgs.addAll(listOf("-Xlint:all,-options,-processing", "-Werror"))
}

// Every public and protected member needs complete Javadoc; warnings fail the build.
tasks.withType<Javadoc>().configureEach {
    (options as StandardJavadocDocletOptions).apply {
        encoding = "UTF-8"
        addBooleanOption("Xdoclint:all", true)
        addBooleanOption("Werror", true)
    }
}

// Reproducible archives.
tasks.withType<AbstractArchiveTask>().configureEach {
    isPreserveFileTimestamps = false
    isReproducibleFileOrder = true
}

tasks.named<Jar>("jar") {
    manifest {
        // faktur4j-core becomes eu.snaketech.faktur4j.core
        attributes("Automatic-Module-Name" to "eu.snaketech." + project.name.replace('-', '.'))
    }
}

// Fail instead of silently picking a version when two dependencies disagree.
listOf("compileClasspath", "runtimeClasspath", "testCompileClasspath", "testRuntimeClasspath").forEach {
    configurations.named(it) {
        resolutionStrategy.failOnVersionConflict()
    }
}

// Clean-room rule: no code from mustangproject, not even as a transitive or test dependency.
configurations.configureEach {
    resolutionStrategy.eachDependency {
        if (requested.group == "org.mustangproject") {
            throw GradleException("Clean-room rule: ${requested.group}:${requested.name} must not be used.")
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
        // Lets TestRuntimeTest prove that the tests really run on the requested version.
        systemProperty("faktur4j.test.javaVersion", testJavaVersion.get())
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
            limit {
                counter = "BRANCH"
                minimum = "0.80".toBigDecimal()
            }
        }
    }
}

val verifyBytecodeVersion = tasks.register<VerifyBytecodeVersion>("verifyBytecodeVersion") {
    group = "verification"
    description = "Fails if a compiled class needs a newer JVM than Java $javaBaseline."
    classes.from(sourceSets.main.map { it.output.classesDirs })
    maxJavaVersion = javaBaseline
    report = layout.buildDirectory.file("reports/bytecode-version/report.txt")
}

tasks.named("check") {
    dependsOn(verifyBytecodeVersion)
    if (!testJavaVersion.isPresent) {
        dependsOn(tasks.named("jacocoTestCoverageVerification"))
    }
}
