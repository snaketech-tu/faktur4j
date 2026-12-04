# Contributing

## Clean-room rule

This project is an independent implementation. **Do not copy code, stylesheets, resources or test files from mustangproject** (`org.mustangproject`), and do not add it as a dependency, not even for tests.

Build everything from primary sources:

- EN 16931-1 and CEN/TS 16931-3-2 / 3-3 (CII and UBL syntax bindings)
- The FeRD / FNFE ZUGFeRD and Factur-X specification packages
- The KoSIT XRechnung specification, validator configuration and test suite
- The CEF / Connecting Europe code lists
- ISO 19005-3 (PDF/A-3)

The build enforces this: `./gradlew check` scans every file in the repository for references to it (`cleanRoomCheck`), and dependency resolution fails on any `org.mustangproject` artifact, including transitive and test dependencies.

## Developer Certificate of Origin

Contributions from outside the project need a sign-off on every commit (`git commit -s`). By signing off you confirm the [Developer Certificate of Origin](https://developercertificate.org/), including that you did not copy the change from another project in breach of the rule above.

## Code rules

- Java 8 language level and API. The build compiles with `--release 8`, so newer APIs fail the build.
- Compiler and Javadoc warnings fail the build. Every public and protected member has complete Javadoc.
- Value types are immutable, validate their input when they are created, and bound the size of what they accept.
- Invalid values throw `IllegalArgumentException`, `null` arguments throw `NullPointerException`.
- No new runtime dependency in `faktur4j-core`.
- Every change comes with tests. The coverage gate is 85 % of lines and 80 % of branches.

Run `./gradlew build` before you push. It runs everything CI runs except the JDK matrix and the reproducible-build check (`scripts/reproducibility-check.sh`).
