# Contributing

## Clean-room rule

This project is an independent implementation. **Do not copy code, stylesheets, resources or test files from mustangproject** (`org.mustangproject`), and do not add it as a dependency, not even for tests.

Build everything from primary sources:

- EN 16931-1 and CEN/TS 16931-3-2 / 3-3 (CII and UBL syntax bindings)
- The FeRD / FNFE ZUGFeRD and Factur-X specification packages
- The KoSIT XRechnung specification, validator configuration and test suite
- The CEF / Connecting Europe code lists
- ISO 19005-3 (PDF/A-3)

The build enforces this: `./gradlew check` scans every file of the library for references to it (`cleanRoomCheck`), and dependency resolution fails on any `org.mustangproject` artifact, including transitive and test dependencies.

There is one exception, and it is not part of the library: the [benchmarks](benchmarks/README.md) measure faktur4j against the released Mustang jars. They are a Gradle build of their own in `benchmarks/`, which the library build does not include and no module can depend on. The benchmarks call Mustang through its public API only; the rule against copying its code holds there as everywhere.

## Developer Certificate of Origin

Contributions from outside the project need a sign-off on every commit (`git commit -s`). By signing off you confirm the [Developer Certificate of Origin](https://developercertificate.org/), including that you did not copy the change from another project in breach of the rule above.

## Code rules

- Java 8 language level and API. The build compiles with `--release 8`, so newer APIs fail the build.
- Compiler and Javadoc warnings fail the build. Every public and protected member has complete Javadoc.
- Value types are immutable, validate their input when they are created, and bound the size of what they accept.
- Invalid values throw `IllegalArgumentException`, `null` arguments throw `NullPointerException`.
- No runtime dependency in `faktur4j-core`, `faktur4j-cii`, `faktur4j-ubl` and `faktur4j-json`.
- Every change comes with tests. The coverage gate is 85 % of lines and 80 % of branches.
- Every business rule is covered by a test: an invoice that keeps it and one that breaks it in `RuleCases` (core test fixtures), checked against the official Factur-X Schematron and the KoSIT validator. A new or changed rule comes with its case; `EveryRuleTest` fails for a rule without one, and [docs/business-rules.md](docs/business-rules.md) lists the status of every official rule. A new or changed rule or message also changes [docs/error-codes.md](docs/error-codes.md): write it again with `./gradlew :faktur4j-pdf:test --tests '*ErrorCodesDocTest' -PupdateDocs`; the test fails until the page matches.
- A change that users notice gets a line in the `Unreleased` section of [CHANGELOG.md](CHANGELOG.md).

Run `./gradlew build` before you push. It runs everything CI runs except the JDK matrix, the reproducible-build check (`scripts/reproducibility-check.sh`), the KoSIT validator (`./gradlew kositValidate`) and the Docker smoke test (`scripts/docker-smoke-test.sh`).

### Downloads and offline builds

Besides the dependencies from Maven Central, the build downloads a few files that are pinned by their SHA-256: the code list files from www.xrepository.de (`faktur4j-core/src/codelists/codelists.properties`), pdf.js from the npm registry (`faktur4j-web/build.gradle.kts`) and the KoSIT validator configuration (`gradle/kosit.properties`). Each is downloaded once into `caches/faktur4j-downloads` in the Gradle user home (`~/.gradle` unless `GRADLE_USER_HOME` says otherwise), shared by every checkout and kept by `clean`. Every use checks the file against its SHA-256 again; a damaged file is downloaded again.

After one build with network, `./gradlew build --offline` works. Offline, a file that is not in the cache fails the build with a message that names it. To move to a new version of a file, change its URL and SHA-256 where it is pinned; the old one stays in the cache until you delete the folder.

If a download from www.xrepository.de fails with `PKIX path building failed`, the trust store of the JDK that runs Gradle lacks the root certificate of the site (Telekom Security TLS RSA Root 2023). Run the build once with a JDK whose trust store has it, such as a current Temurin.

A change to a writer has to keep the sample invoices valid: the tests of `faktur4j-cii` and `faktur4j-ubl` write them to `build/samples`, and CI hands them to the KoSIT validator. A change to the JSON format has to update `docs/invoice.schema.json` (`./gradlew :faktur4j-json:updateSchema`); a change that old readers cannot handle needs a new major format version.

How a release is made is described in [RELEASING.md](RELEASING.md).
