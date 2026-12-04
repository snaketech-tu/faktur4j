# faktur4j

A Java library to read, write and validate EN16931 e-invoices: ZUGFeRD, Factur-X and XRechnung, in CII and UBL syntax, including PDF/A-3 hybrid invoices.

> Status: first release in preparation (0.1.0). The API can still change until 1.0.

faktur4j can be used in two ways:

- **As a Java library**, from Java 8 on: build an invoice with the typed model, calculate and check it, and write it as XML or as a hybrid PDF with a rendered invoice.
- **Without Java code**, through the command line tool, the REST server or the Docker image: hand over the invoice as JSON and get XML or a hybrid PDF back. See [Use without Java](#use-without-java).

## What it does

- **Writes** EN16931 invoices as CII (ZUGFeRD, Factur-X, XRechnung) and as UBL invoices and credit notes (XRechnung, Peppol).
- **Reads** CII and UBL, including the XML inside a hybrid PDF.
- **Renders** the visible invoice as a PDF/A-3 file, in German or English, ready to carry the XML.
- **Embeds** the XML in a PDF/A file, which gives a ZUGFeRD or Factur-X hybrid invoice (PDF/A-3), and extracts it again.
- **Calculates** line amounts, the VAT breakdown and the totals.
- **Checks** the EN16931 business rules, the code lists and the XRechnung rules, with one finding per problem.
- **Speaks JSON**: a versioned JSON form of the invoice model with a JSON Schema, for programs in any language.

A plain XML invoice is a complete result: since the German e-invoice mandate, an XRechnung or a CII or UBL file is a valid invoice without any PDF. The PDF is optional.

For a hybrid invoice the visible PDF comes from the library, which renders it from the invoice data, or from you: a PDF created with the tool you already use. Such a PDF has to be PDF/A. An ordinary PDF is refused with a clear message; the command line tool and the Docker image can convert it with Ghostscript first.

## Goals

- **One typed model.** An immutable EN16931 model where every field maps to a business term (BT-xx), written to and read from CII and UBL.
- **Small modules.** Writing XML needs no PDF or validator dependencies. The core, CII, UBL and JSON modules have no runtime dependencies at all.
- **Java 8 and newer.** Compiled for Java 8 and tested on JDK 8, 11, 17, 21 and 25.
- **Verified output.** CI checks the generated invoices with independent, official tools: the XML with the KoSIT validator and its XRechnung configuration, the hybrid PDFs with veraPDF.
- **Clean room.** Implemented from the specifications only. See [CONTRIBUTING.md](CONTRIBUTING.md).
- **Fast and light.** Measured against Mustang with JMH: reading an invoice takes microseconds instead of milliseconds. See [Performance](#performance).

## Modules

| Module | Contents | Runtime dependencies |
|---|---|---|
| `faktur4j-bom` | Version alignment for all modules | none |
| `faktur4j-core` | Value types, the EN16931 code lists, the invoice model, the totals calculation, the business rules (EN16931, code lists, XRechnung) | none |
| `faktur4j-cii` | Reader and writer for CII D16B: ZUGFeRD, Factur-X, XRechnung-CII | core |
| `faktur4j-ubl` | Reader and writer for UBL 2.1 invoices and credit notes: XRechnung-UBL, Peppol | core |
| `faktur4j-json` | The JSON invoice format with its JSON Schema, and its own small JSON reader and writer | core |
| `faktur4j-pdf` | Renders the visible invoice as PDF/A-3, embeds invoice XML in PDF/A and extracts it: hybrid invoices | core, Apache PDFBox 3 |
| `faktur4j-verapdf` | Checks a PDF against PDF/A with veraPDF. Optional, because veraPDF is licensed under GPLv3+ or MPLv2+ | core, veraPDF |
| `faktur4j-cli` | The command line tool and REST server | all of the above |

## Quick start

```java
// Totals, VAT breakdown and line amounts
Invoice invoice = InvoiceCalculator.en16931().calculate(draft);

// EN16931, code lists and, if the invoice says it is one, XRechnung
ValidationResult result = BusinessRules.matching(invoice).check(invoice);
if (!result.isValid()) {
    result.errors().forEach(System.out::println);
    return;
}

byte[] cii = CiiWriter.create().toBytes(invoice);      // ZUGFeRD, Factur-X, XRechnung-CII
byte[] ubl = UblWriter.create().toBytes(invoice);      // XRechnung-UBL, Peppol

// Optional: a hybrid PDF, from a rendered invoice or from a PDF/A file you already have
byte[] pdfA = InvoiceRenderer.create().render(invoice);
byte[] hybrid = HybridPdfWriter.create().embed(pdfA, cii);

// And back
Invoice fromPdf = CiiReader.create().read(HybridPdfReader.create().extract(hybrid).xml());
Invoice fromUbl = UblReader.create().read(ubl);
```

The specification identifier of the invoice (BT-24) says what it is. `Specification` has the common ones, for example `Specification.XRECHNUNG_3_0` and `Specification.EN16931`. For a hybrid PDF the profile is found from it: an XRechnung is embedded as `xrechnung.xml`, an EN 16931 invoice as `factur-x.xml`.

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

`BusinessRules` checks an invoice and reports every problem with its rule and place, for example `[BR-CO-15] BG-22/BT-112`:

- `BusinessRules.en16931()`: the EN16931 rules BR-01 to BR-65, BR-CO-03 to BR-CO-26, the rules of the nine VAT categories and the code list rules BR-CL-01 to BR-CL-26.
- `BusinessRules.xrechnung()`: all of these and the XRechnung rules (BR-DE), including the form of a cash discount in the payment terms (BR-DE-18). As in the official rules, some are warnings and leave the invoice valid: a type code that is not usual (BR-DE-17), a specification identifier that is not the one of XRechnung (BR-DE-21) and a telephone number or e-mail address of the seller contact that does not look like one (BR-DE-27, BR-DE-28). An XRechnung that tells no delivery date, invoicing period or line periods gets the warning BR-DE-TMP-32.
- `BusinessRules.matching(invoice)`: the XRechnung rules if the invoice names XRechnung as its specification, the EN16931 rules otherwise.

`CalculationMode` chooses between calculating the totals (`CALCULATE`), checking the totals as given (`VERIFY`) and taking them as they are (`TRUST`, which skips only the calculation rules). Where the official CEN artefacts accept a rounding difference below 1 (BR-CO-17 and the taxable and tax amounts of the categories S, L and M), so do these rules.

## The visible invoice

`InvoiceRenderer` in `faktur4j-pdf` draws an invoice as an A4 document: letterhead, address window, the references, the lines with their allowances and charges, the totals, the VAT exemption reasons, the payment details and a footer with the details of the seller on every page. It shows what the invoice says and calculates nothing.

```java
byte[] pdf = InvoiceRenderer.create()
        .locale(Locale.GERMANY)          // German texts; every other locale gives English
        .logo(logoPngOrJpeg)             // optional
        .render(invoice);
```

- The result is PDF/A-3b with embedded fonts, so `HybridPdfWriter` takes it as it is.
- Without a locale, an invoice of a seller in Germany, Austria, Switzerland or Liechtenstein is rendered in German and every other in English.
- The font is Liberation Sans, which comes with PDFBox. `fonts(regular, bold)` sets TrueType fonts of your own. A character the font has no glyph for is drawn as a question mark.
- The same invoice always gives the same file if `creationTime` is set.

## Hybrid PDFs

`HybridPdfWriter` takes a PDF/A-1, PDF/A-2 or PDF/A-3 file, attaches the XML as Factur-X and ZUGFeRD ask for it, describes it in the metadata and marks the result as PDF/A-3. An invoice that is already embedded is replaced; other attachments stay.

- A PDF that does not claim to be PDF/A is refused with a `NotPdfAException`. Encrypted files and PDF/A-4 are refused as well.
- The writer trusts the claim of the input. `PdfAValidator` in `faktur4j-verapdf` checks the result with veraPDF where the input is not known to be sound.
- `HybridPdfReader` finds the invoice by its file name (`factur-x.xml`, `xrechnung.xml`, `zugferd-invoice.xml`), also in files that are not quite valid PDF/A.

## Use without Java

The command line tool does everything above from a shell, and `faktur4j serve` offers the same over HTTP. Both take the invoice in the [JSON invoice format](docs/json-format.md).

```shell
./gradlew :faktur4j-cli:installDist
faktur4j-cli/build/install/faktur4j/bin/faktur4j create docs/examples/invoice.json -o invoice.xml
faktur4j-cli/build/install/faktur4j/bin/faktur4j create docs/examples/invoice.json --render -o invoice.pdf
```

```shell
docker build -t faktur4j .
docker run --rm -p 8080:8080 faktur4j
curl --data-binary @docs/examples/invoice.json http://localhost:8080/v1/invoice/xml
```

- [docs/cli.md](docs/cli.md): the commands, with examples
- [docs/rest-api.md](docs/rest-api.md): the endpoints of the server
- [docs/json-format.md](docs/json-format.md): the JSON invoice format, with [its schema](docs/invoice.schema.json) and [an example](docs/examples/invoice.json)

The Docker image contains Ghostscript, so it can also convert an ordinary PDF to PDF/A before embedding (`--convert-pdf`). Every converted file is checked with veraPDF, and the tool fails if it is not valid PDF/A-3.

## Performance

The [benchmarks](benchmarks/README.md) measure faktur4j against Mustang 2.26.0 with JMH, on the same invoices and files. For an invoice with 10 lines, after warm-up:

| Task | faktur4j | Mustang |
|---|---:|---:|
| Write CII XML, with totals | 65 µs | 474 µs |
| Read CII XML | 144 µs | 18.9 ms |
| Write a hybrid PDF | 1.4 ms | 15.8 ms |
| Read a hybrid PDF | 0.35 ms | 20.5 ms |

faktur4j also allocates between 2 and 190 times less memory in these tasks. The numbers for more lines, for validation, rendering and the first call in a new JVM are in [benchmarks/RESULTS.md](benchmarks/RESULTS.md), with what they do and do not say: validation and rendering, for example, are not the same work in the two libraries.

The benchmarks are a build of their own and no part of the library:

```shell
./gradlew -p benchmarks jmh -Pmode=quick
```

## Building

The build uses Gradle (wrapper included) and needs JDK 17 or newer to run. The produced bytecode targets Java 8.

```shell
./gradlew build
```

`build` compiles, runs the tests and these checks:

- coverage gate: 85 % of lines, 80 % of branches
- compiler and Javadoc warnings are errors
- every class is Java 8 bytecode (`verifyBytecodeVersion`)
- no reference to the mustangproject code base in the library (`cleanRoomCheck`)

Reports are in the `build/reports/` directory of each module. The tests that convert a PDF with Ghostscript are skipped where Ghostscript is not installed.

Two checks need more than the build and run in CI:

```shell
./gradlew kositValidate          # the sample invoices against the KoSIT validator for XRechnung
scripts/docker-smoke-test.sh     # builds the Docker image and uses it
```

`kositValidate` takes the validator from Maven Central and downloads the XRechnung configuration pinned by SHA-256 in [`gradle/kosit.properties`](gradle/kosit.properties).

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
