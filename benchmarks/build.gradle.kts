// Benchmarks that set faktur4j side by side with Mustang (mustangproject). See README.md.

plugins {
    java
}

// The one place where a dependency on mustangproject is allowed: it is measured here, not used.
val mustangVersion = "2.26.0"
val jmhVersion = "1.37"

dependencies {
    implementation("eu.snaketech.faktur4j:faktur4j-core")
    implementation("eu.snaketech.faktur4j:faktur4j-cii")
    implementation("eu.snaketech.faktur4j:faktur4j-pdf")
    implementation("org.mustangproject:library:$mustangVersion")
    implementation("org.mustangproject:validator:$mustangVersion")
    implementation("org.openjdk.jmh:jmh-core:$jmhVersion")
    annotationProcessor("org.openjdk.jmh:jmh-generator-annprocess:$jmhVersion")
    // Mustang logs through SLF4J. Without a backend nothing is written, so no library pays for log output.
    runtimeOnly("org.slf4j:slf4j-nop:2.0.20")

    testImplementation(platform(libs.junit.bom))
    testImplementation(libs.junit.jupiter)
    testImplementation(libs.assertj.core)
    testImplementation(libs.pdfbox)
    testRuntimeOnly(libs.junit.platform.launcher)
}

tasks.withType<JavaCompile>().configureEach {
    options.encoding = "UTF-8"
    options.compilerArgs.addAll(listOf("-Xlint:all,-processing", "-Werror"))
}

tasks.named<Test>("test") {
    useJUnitPlatform()
    testLogging {
        events("failed")
        exceptionFormat = org.gradle.api.tasks.testing.logging.TestExceptionFormat.FULL
    }
}

// ./gradlew -p benchmarks jmh                      the full run, about half an hour
// ./gradlew -p benchmarks jmh -Pmode=quick         a few minutes, wide error margins
// ./gradlew -p benchmarks jmh -Pmode=smoke         only proves that every benchmark runs
// ./gradlew -p benchmarks jmh -Ppattern=ReadCii    only the benchmarks whose name matches
tasks.register<JavaExec>("jmh") {
    group = "verification"
    description = "Measures faktur4j and Mustang and writes build/results/report.md."
    classpath = sourceSets.main.get().runtimeClasspath
    mainClass = "eu.snaketech.faktur4j.benchmarks.BenchmarkRunner"
    // JMH keeps a lock file in the working directory.
    workingDir = temporaryDir
    jvmArgs("-Dstdout.encoding=UTF-8", "-Dbenchmarks.mustangVersion=$mustangVersion")

    val mode = providers.gradleProperty("mode").orElse("full")
    val pattern = providers.gradleProperty("pattern")
    val results = layout.buildDirectory.dir("results")
    argumentProviders.add(CommandLineArgumentProvider {
        listOf(mode.get(), results.get().asFile.path) + listOfNotNull(pattern.orNull)
    })
    outputs.dir(results)
    // A measurement is never up to date.
    outputs.upToDateWhen { false }
}

// ./gradlew -p benchmarks memory                   smallest heap and kept memory, about 15 minutes
// ./gradlew -p benchmarks memory -Pmode=smoke      only proves that the measurement works
tasks.register<JavaExec>("memory") {
    group = "verification"
    description = "Measures the memory faktur4j and Mustang need and writes build/results/memory/memory.md."
    classpath = sourceSets.main.get().runtimeClasspath
    mainClass = "eu.snaketech.faktur4j.benchmarks.MemoryRunner"
    jvmArgs("-Dstdout.encoding=UTF-8")

    val mode = providers.gradleProperty("mode").orElse("full")
    val results = layout.buildDirectory.dir("results/memory")
    argumentProviders.add(CommandLineArgumentProvider {
        listOf(mode.get(), results.get().asFile.path)
    })
    outputs.dir(results)
    // A measurement is never up to date.
    outputs.upToDateWhen { false }
}
