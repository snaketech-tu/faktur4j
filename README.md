# faktur4j

A Java library to read, write and validate EN16931 e-invoices: ZUGFeRD, Factur-X and XRechnung, in CII and UBL syntax, including PDF/A-3 hybrid invoices.

> Status: early development. So far there is the build, the value types, the EN16931 code lists, the invoice model, the totals calculation and the EN16931 business rules. The API will change.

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
| `faktur4j-core` | Value types (amounts, prices, quantities, percentages, codes), the EN16931 code lists, the invoice model, the totals calculation and the EN16931 business rules | none |

CII, UBL, PDF/A-3, validation and rendering modules follow, as described in the project plan.

## The invoice model

`eu.snaketech.faktur4j.core.model` holds the EN16931 semantic model as immutable classes. `Invoice` is the root, and each class stands for a business group (BG-1 to BG-32). The Javadoc of every accessor names its business term and cardinality, so searching for "BT-31" finds the seller VAT identifier.

```java
Invoice invoice = Invoice.builder()
        .number("2026-0001")
        .issueDate(LocalDate.of(2026, 12, 4))
        .typeCode("380")
        .currency(CurrencyCode.EUR)
        .processControl(ProcessControl.of("urn:cen.eu:en16931:2017"))
        .seller(Seller.builder()
                .name("Seller GmbH")
                .vatIdentifier("DE123456789")
                .postalAddress(PostalAddress.builder().city("Berlin").countryCode("DE").build())
                .build())
        // buyer, totals, VAT breakdown and lines in the same way
        .build();
```

Building does not check cardinalities or business rules, so an incomplete invoice (for example one read from a damaged file) can still be held in the model. Single values are still well-formed: a negative price, for example, is refused by its value type. The business rules are checked separately and report all problems at once.

## Calculation and business rules

`InvoiceCalculator.en16931()` fills in what can be derived: missing line net amounts, allowance and charge amounts given as a percentage, the VAT breakdown (one entry per VAT category and rate) and the document totals. Paid amount, rounding amount and exemption reasons are kept.

`BusinessRules.en16931()` checks an invoice against the EN16931 rules BR-01 to BR-65, BR-CO-03 to BR-CO-26 and the rules of the nine VAT categories. Each issue names the rule and the place, for example `[BR-CO-15] BG-22/BT-112`.

```java
Invoice complete = InvoiceCalculator.en16931().calculate(invoice);
ValidationResult result = BusinessRules.en16931().check(complete);
if (!result.isValid()) {
    result.errors().forEach(System.out::println);
}
```

`CalculationMode` chooses between calculating the totals (`CALCULATE`), checking the totals as given (`VERIFY`) and taking them as they are (`TRUST`, which skips only the calculation rules). Where the official CEN artefacts accept a rounding difference below 1 (BR-CO-17 and the taxable and tax amounts of the categories S, L and M), so do these rules.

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

### Code lists

The code lists in `eu.snaketech.faktur4j.core.codes` (UNTDID 1001, UN/ECE Rec 20, ISO 3166-1 and the others EN16931 uses) are generated at build time from the KoSIT genericode files on [XRepository](https://www.xrepository.de). The files are not part of the repository: the build downloads each one once, checks it against the SHA-256 pinned in [`faktur4j-core/src/codelists/codelists.properties`](faktur4j-core/src/codelists/codelists.properties) and fails if it differs. A build from a clean checkout therefore needs access to www.xrepository.de.

To move a list to a new version, change its `url`, `file` and `sha256` in that file.

To run the tests on another installed JDK, for example Java 8:

```shell
./gradlew test -PtestJavaVersion=8 -Porg.gradle.java.installations.paths=/path/to/jdk8
```

Gradle never downloads a JDK on its own; point it at installed JDKs as shown above. A test fails if the tests do not actually run on the requested version.

The Gradle distribution is pinned by checksum in `gradle/wrapper/gradle-wrapper.properties`.

## Licence

[Apache License 2.0](LICENSE).
