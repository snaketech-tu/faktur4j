# faktur4j

A Java library to read, write and validate EN16931 e-invoices: ZUGFeRD, Factur-X and XRechnung, in CII and UBL syntax, including PDF/A-3 hybrid invoices.

> Status: early development. So far there is the build and the first value types. The API will change.

## Goals

What the library is being built towards:

- **One typed model.** An immutable EN16931 model where every field maps to a business term (BT-xx), written to and read from CII and UBL.
- **Small modules.** Writing XML needs no PDF, rendering or schematron dependencies. The core has no runtime dependencies at all.
- **Java 8 and newer.** Compiled for Java 8 and tested on JDK 8, 11, 17, 21 and 25.
- **Verified output.** CI will check generated invoices with independent, official validators.
- **Clean room.** Implemented from the specifications only. See [CONTRIBUTING.md](CONTRIBUTING.md).

## Modules

| Module | Contents | Runtime dependencies |
|---|---|---|
| `faktur4j-bom` | Version alignment for all modules | none |
| `faktur4j-core` | Value types (amounts, prices, quantities, percentages, codes); model and rules to follow | none |

CII, UBL, PDF/A-3, validation and rendering modules follow, as described in the project plan.

## Building

The build uses Gradle (wrapper included) and needs JDK 17 or newer to run. The produced bytecode targets Java 8.

```shell
./gradlew build
```

`build` compiles, runs the tests and these checks:

- coverage gate: 85 % of lines, 80 % of branches
- compiler and Javadoc warnings are errors
- every class is Java 8 bytecode (`verifyBytecodeVersion`)
- no reference to the mustangproject code base (`cleanRoomCheck`)

Reports are in `faktur4j-core/build/reports/`.

To run the tests on another installed JDK, for example Java 8:

```shell
./gradlew test -PtestJavaVersion=8 -Porg.gradle.java.installations.paths=/path/to/jdk8
```

Gradle never downloads a JDK on its own; point it at installed JDKs as shown above. A test fails if the tests do not actually run on the requested version.

The Gradle distribution is pinned by checksum in `gradle/wrapper/gradle-wrapper.properties`.

## Licence

[Apache License 2.0](LICENSE).
