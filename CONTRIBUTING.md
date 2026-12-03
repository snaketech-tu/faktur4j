# Contributing

## Clean-room rule

This project is an independent implementation. **Do not copy code, stylesheets, resources or test files from mustangproject** (`org.mustangproject`), and do not add it as a dependency, not even for tests.

Build everything from primary sources:

- EN 16931-1 and CEN/TS 16931-3-2 / 3-3 (CII and UBL syntax bindings)
- The FeRD / FNFE ZUGFeRD and Factur-X specification packages
- The KoSIT XRechnung specification, validator configuration and test suite
- The CEF / Connecting Europe code lists
- ISO 19005-3 (PDF/A-3)

CI enforces this: `scripts/clean-room-check.sh` scans the sources, and the Gradle build refuses to resolve any `org.mustangproject` dependency.

## Developer Certificate of Origin

Sign off every commit (`git commit -s`). By signing off you confirm the [Developer Certificate of Origin](https://developercertificate.org/), including that you did not copy the change from another project in breach of the rule above.

## Code rules

- Java 8 language level and API. The build compiles with `--release 8`, so newer APIs fail the build.
- Value types are immutable and validate their input when they are created.
- No new runtime dependency in `faktur4j-core`.
- Every change comes with tests. The coverage gate is 85 % of lines.
