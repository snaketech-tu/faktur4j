<div align="center">

<picture>
  <source media="(prefers-color-scheme: dark)" srcset="docs/logo/faktur4j-logo-dark.svg">
  <img alt="faktur4j" src="docs/logo/faktur4j-logo.svg" width="340">
</picture>

**E-invoices for Java and for everything else.**

Read, write, render and validate EN16931 e-invoices: ZUGFeRD, Factur-X and XRechnung,<br>
in CII and UBL syntax, as plain XML or as a PDF/A-3 hybrid invoice.

[![CI](https://github.com/snaketech-tu/faktur4j/actions/workflows/ci.yml/badge.svg)](https://github.com/snaketech-tu/faktur4j/actions/workflows/ci.yml)
[![Maven Central](https://img.shields.io/maven-central/v/eu.snaketech.faktur4j/faktur4j-core?label=Maven%20Central)](https://central.sonatype.com/namespace/eu.snaketech.faktur4j)
[![Java 8+](https://img.shields.io/badge/Java-8%2B-blue)](#as-a-java-library)
[![Licence: Apache 2.0](https://img.shields.io/badge/licence-Apache%202.0-green)](LICENSE)

[Quick start](#quick-start) · [Integrate it](#integrate-it) · [Library guide](#library-guide) · [Modules](#modules) · [Error codes](docs/error-codes.md) · [Migrating from Mustang](docs/migrating-from-mustang.md) · [Changelog](CHANGELOG.md)

</div>

---

## What it does

| | |
|---|---|
| **Write** | EN16931 invoices as CII (ZUGFeRD, Factur-X, XRechnung) and as UBL invoices and credit notes (XRechnung, Peppol) |
| **Read** | CII and UBL, including the XML inside a hybrid PDF |
| **Render** | the visible invoice as a PDF/A-3 file, in German or English |
| **Embed** | the XML in a PDF/A file, which gives a ZUGFeRD or Factur-X hybrid invoice, and extract it again |
| **Calculate** | line amounts, the VAT breakdown and the totals |
| **Check** | every business rule of the official EN16931, XRechnung (with Peppol, extension and clean vehicles) and Factur-X artefacts, with one finding per problem; for a hybrid PDF also the embedding and whether the visible PDF shows the same invoice as the XML |
| **Check in the browser** | ZUGFeRD and Factur-X PDFs on a static web page that sends nothing anywhere: [faktur4j.snaketech.eu](https://faktur4j.snaketech.eu/), or on your own server, see [the browser checker](docs/browser-checker.md) |
| **Speak JSON** | a versioned JSON form of the invoice with a JSON Schema, for programs in any language |

<p align="center">
  <picture>
    <source media="(prefers-color-scheme: dark)" srcset="docs/diagram/how-it-works-dark.svg">
    <img alt="Your application passes an invoice as a Java model or as JSON to faktur4j, which calculates, checks and renders it and writes XML (XRechnung, CII, UBL) or a hybrid PDF (ZUGFeRD, Factur-X). faktur4j reads both back as well." src="docs/diagram/how-it-works.svg" width="100%">
  </picture>
</p>

Why faktur4j:

- **One typed model.** An immutable EN16931 model where every field maps to a business term (BT-xx), written to and read from CII and UBL.
- **Small modules.** Writing XML needs no PDF or validator dependencies. The core, CII, UBL and JSON modules have no runtime dependencies at all.
- **Java 8 and newer.** Compiled for Java 8 and tested on JDK 8, 11, 17, 21 and 25.
- **Every official rule.** All 369 business rules of the official EN16931, XRechnung and Factur-X artefacts are implemented, or kept by the model or the writers; none is left out. Each rule faktur4j reports has a test with an invoice that keeps it and one that breaks it. See [docs/business-rules.md](docs/business-rules.md), and [docs/error-codes.md](docs/error-codes.md) for every code faktur4j reports and what it means.
- **Verified output.** CI checks the generated invoices with independent, official tools: the XML with the KoSIT validator and its XRechnung configuration and with the Factur-X Schematron, the hybrid PDFs with veraPDF.
- **Not only for Java.** The command line tool, the REST server and the Docker image do the same from any language.
- **Clean room.** Implemented from the specifications only. See [CONTRIBUTING.md](CONTRIBUTING.md).
- **Fast and light.** Measured against Mustang with JMH: reading an invoice takes microseconds instead of milliseconds. See [Performance](#performance).

A plain XML invoice is a complete result: since the German e-invoice mandate, an XRechnung or a CII or UBL file is a valid invoice without any PDF. The PDF is optional.

## Quick start

The fastest way to a first invoice needs only Docker. Take the [example invoice](docs/examples/invoice.json), a valid XRechnung in the [JSON invoice format](docs/json-format.md):

```shell
curl -LO https://raw.githubusercontent.com/snaketech-tu/faktur4j/main/docs/examples/invoice.json

# An XRechnung as XML
docker run --rm -i ghcr.io/snaketech-tu/faktur4j create - < invoice.json > invoice.xml

# A ZUGFeRD / Factur-X hybrid PDF, with the visible invoice drawn for you
docker run --rm -i ghcr.io/snaketech-tu/faktur4j create - --render < invoice.json > invoice.pdf

# Check any invoice: JSON, XML or hybrid PDF
docker run --rm -i ghcr.io/snaketech-tu/faktur4j validate - < invoice.pdf
```

The same image is on Docker Hub as [`faktur4j/faktur4j`](https://hub.docker.com/r/faktur4j/faktur4j), if you prefer to pull from there.

In Java it is one dependency and a few lines:

```kotlin
dependencies {
    implementation(platform("eu.snaketech.faktur4j:faktur4j-bom:1.2.1"))
    implementation("eu.snaketech.faktur4j:faktur4j-cii")
}
```

```java
Invoice invoice = InvoiceCalculator.en16931().calculate(draft);       // totals and VAT breakdown
ValidationResult result = BusinessRules.matching(invoice).check(invoice);
if (result.isValid()) {
    byte[] xml = CiiWriter.create().toBytes(invoice);                 // the XRechnung
}
```

[The complete example](#a-complete-example) shows how `draft` is built.

## Integrate it

There are three ways to use faktur4j. They do the same work; choose by what your application is written in and how it is run.

| Your application | Use | You get |
|---|---|---|
| Java, Kotlin, Scala or another JVM language | [The library](#as-a-java-library) from Maven Central | The typed model and everything in process |
| Any language, runs programs | [The command line tool](#through-the-command-line-tool) | One call per invoice: JSON in, XML or PDF out |
| Any language, talks HTTP | [The REST server](#through-the-rest-server-and-docker) as a Docker container | A stateless service next to your application |

### As a Java library

faktur4j is on Maven Central and runs on Java 8 and newer. The BOM keeps the versions of the modules in step; add the modules you need.

<details open>
<summary><b>Gradle</b></summary>

```kotlin
dependencies {
    implementation(platform("eu.snaketech.faktur4j:faktur4j-bom:1.2.1"))

    implementation("eu.snaketech.faktur4j:faktur4j-cii")       // write and read CII: ZUGFeRD, Factur-X, XRechnung
    implementation("eu.snaketech.faktur4j:faktur4j-ubl")       // write and read UBL: XRechnung, Peppol
    implementation("eu.snaketech.faktur4j:faktur4j-pdf")       // render the invoice, build and read hybrid PDFs
    implementation("eu.snaketech.faktur4j:faktur4j-json")      // the JSON invoice format
    implementation("eu.snaketech.faktur4j:faktur4j-verapdf")   // check PDF/A with veraPDF (GPLv3+ or MPLv2+)
}
```

</details>

<details>
<summary><b>Maven</b></summary>

```xml
<dependencyManagement>
  <dependencies>
    <dependency>
      <groupId>eu.snaketech.faktur4j</groupId>
      <artifactId>faktur4j-bom</artifactId>
      <version>1.2.1</version>
      <type>pom</type>
      <scope>import</scope>
    </dependency>
  </dependencies>
</dependencyManagement>

<dependencies>
  <!-- write and read CII: ZUGFeRD, Factur-X, XRechnung -->
  <dependency>
    <groupId>eu.snaketech.faktur4j</groupId>
    <artifactId>faktur4j-cii</artifactId>
  </dependency>
  <!-- render the invoice, build and read hybrid PDFs -->
  <dependency>
    <groupId>eu.snaketech.faktur4j</groupId>
    <artifactId>faktur4j-pdf</artifactId>
  </dependency>
</dependencies>
```

</details>

Every module brings `faktur4j-core` with the model, the calculation and the business rules. [Modules](#modules) lists what each one holds and depends on.

Coming from Mustang? [Migrating from Mustang](docs/migrating-from-mustang.md) maps its classes and calls to faktur4j, with examples before and after.

#### A complete example

A small XRechnung, from the model to XML and to a hybrid PDF, and back:

```java
Invoice draft = Invoice.builder()
        .number("2026-0001")
        .issueDate(LocalDate.of(2026, 12, 4))
        .typeCode("380")
        .currency(CurrencyCode.EUR)
        .buyerReference("04011000-12345-03")
        .processControl(ProcessControl.of(Specification.XRECHNUNG_3_0, Specification.PEPPOL_BILLING_PROCESS))
        .delivery(DeliveryInformation.builder().actualDeliveryDate(LocalDate.of(2026, 12, 1)).build())
        .seller(Seller.builder()
                .name("Seller GmbH")
                .vatIdentifier("DE123456789")
                .electronicAddress(ElectronicAddress.of("invoice@seller.example", "EM"))
                .postalAddress(PostalAddress.builder()
                        .addressLine1("Musterstraße 1").postCode("10115").city("Berlin").countryCode("DE")
                        .build())
                .contact(Contact.builder()
                        .contactPoint("Sales").telephone("+49 30 1234567").email("sales@seller.example")
                        .build())
                .build())
        .buyer(Buyer.builder()
                .name("Buyer AG")
                .electronicAddress(ElectronicAddress.of("invoice@buyer.example", "EM"))
                .postalAddress(PostalAddress.builder()
                        .addressLine1("Rathausplatz 1").postCode("50667").city("Köln").countryCode("DE")
                        .build())
                .build())
        .paymentInstructions(PaymentInstructions.builder()
                .paymentMeansTypeCode("58")
                .addCreditTransfer(CreditTransfer.builder().accountIdentifier("DE02120300000000202051").build())
                .build())
        .addLine(InvoiceLine.builder()
                .identifier("1")
                .quantity(Quantity.of("2"))
                .unitCode("H87")
                .price(PriceDetails.builder().netPrice(UnitPrice.of("50.00")).build())
                .vat(LineVatInformation.of(VatCategory.STANDARD_RATE, Percentage.of("19")))
                .item(ItemInformation.builder().name("Office chair").build())
                .build())
        .build();

// Line amounts, VAT breakdown and totals
Invoice invoice = InvoiceCalculator.en16931().calculate(draft);

// EN16931, the code lists and, because the invoice says it is one, XRechnung
ValidationResult result = BusinessRules.matching(invoice).check(invoice);
if (!result.isValid()) {
    result.errors().forEach(System.out::println);
    return;
}

byte[] cii = CiiWriter.create().toBytes(invoice);      // ZUGFeRD, Factur-X, XRechnung-CII
byte[] ubl = UblWriter.create().toBytes(invoice);      // XRechnung-UBL, Peppol

// Optional: a hybrid PDF, from a rendered invoice or from a PDF/A file you already have
byte[] visible = InvoiceRenderer.create().render(invoice);
byte[] hybrid = HybridPdfWriter.create().embed(visible, cii);

// And back
Invoice fromPdf = CiiReader.create().read(HybridPdfReader.create().extract(hybrid).xml());
Invoice fromUbl = UblReader.create().read(ubl);
```

The specification identifier of the invoice (BT-24) says what it is. `Specification` has the common ones, for example `Specification.XRECHNUNG_3_0` and `Specification.EN16931`. For a hybrid PDF the profile is found from it: an XRechnung is embedded as `xrechnung.xml`, an EN16931 invoice as `factur-x.xml`.

All ZUGFeRD 2.5 / Factur-X 1.09 profiles are supported: MINIMUM, BASIC WL, BASIC, EN 16931, EXTENDED and XRECHNUNG. `CiiWriter.create().profile(Profile.BASIC_WL)` writes only what the profile allows and names it in BT-24, and `BusinessRules.forProfile(Profile.BASIC_WL)` checks the rules of that profile, as the official Schematron does. Of the terms that only EXTENDED has, faktur4j models those that change the amounts: sub-lines (BT-X-8, BT-X-304) and logistics service charges (BT-X-271 to BT-X-274).

If your application already holds its invoices as JSON, `InvoiceJsonReader` in `faktur4j-json` reads the [JSON invoice format](docs/json-format.md) into the same model.

### Through the command line tool

For an application in PHP, Python, C#, Node.js or any other language: write the invoice as JSON in the [JSON invoice format](docs/json-format.md), start `faktur4j` and take the result. The tool needs Java 8 or newer, or no Java at all with the Docker image.

1. Download `faktur4j-1.2.1.zip` from the [releases](https://github.com/snaketech-tu/faktur4j/releases) and unpack it. `bin/faktur4j` (`bin\faktur4j.bat` on Windows) is the tool.
2. Call it from your application:

```shell
faktur4j create invoice.json -o invoice.xml                 # XRechnung or Factur-X XML
faktur4j create invoice.json --syntax ubl -o invoice.xml    # the same as UBL
faktur4j create invoice.json --calculate -o invoice.xml     # let the tool work out the totals
faktur4j create invoice.json --render -o invoice.pdf        # hybrid PDF, visible invoice drawn by the tool
faktur4j create invoice.json --pdf mine.pdf -o invoice.pdf  # hybrid PDF from your own PDF/A file
faktur4j validate incoming.pdf --json                       # check an invoice you received
faktur4j convert incoming.xml --to json                     # read an invoice you received
```

Input can come from standard input (`-`) and output goes to standard output unless `-o` names a file, so no temporary files are needed. The exit code tells the outcome: 0 for success, 1 for an invoice that breaks business rules, 2 for wrong usage and 3 for input that cannot be processed. For example in Python:

```python
import json, subprocess

done = subprocess.run(["faktur4j", "create", "-", "--calculate"],
                      input=json.dumps(invoice).encode(), capture_output=True)
if done.returncode == 0:
    xml = done.stdout                  # the finished XRechnung
else:
    print(done.stderr.decode())        # the broken rules, with rule and place
```

All commands and options: [docs/cli.md](docs/cli.md).

### Through the REST server and Docker

The Docker image runs the same tool as a small HTTP server. It keeps no state and stores nothing, so it can run next to your application as a sidecar and be scaled freely.

```shell
docker run --rm -p 8080:8080 ghcr.io/snaketech-tu/faktur4j:1.2.1
```

```yaml
# docker-compose.yml
services:
  faktur4j:
    image: ghcr.io/snaketech-tu/faktur4j:1.2.1
    ports:
      - "127.0.0.1:8080:8080"
```

```shell
# JSON in, XML out; calculate=true lets the server work out the totals
curl -H "Content-Type: application/json" --data-binary @invoice.json "http://localhost:8080/v1/invoice/xml?calculate=true" \
  -o invoice.xml

# A hybrid PDF with a rendered invoice
jq -n --slurpfile invoice invoice.json '{render: true, invoice: $invoice[0]}' \
  | curl -H "Content-Type: application/json" --data-binary @- http://localhost:8080/v1/invoice/pdf -o invoice.pdf

# Check an invoice you received, and read it as JSON
curl -H "Content-Type: application/pdf" --data-binary @incoming.pdf http://localhost:8080/v1/invoice/validate
curl -H "Content-Type: application/pdf" --data-binary @incoming.pdf http://localhost:8080/v1/invoice/json
```

| Method and path | Does |
|---|---|
| `POST /v1/invoice/xml` | Invoice as JSON in, XML out (CII or UBL) |
| `POST /v1/invoice/pdf` | Invoice and a PDF/A file (or `render`) in, hybrid PDF out |
| `POST /v1/invoice/render` | Any invoice in, the drawn invoice as PDF/A-3 out |
| `POST /v1/invoice/validate` | Any invoice in, the validation result out |
| `POST /v1/invoice/json` | XML or hybrid PDF in, the invoice as JSON out |
| `POST /v1/pdf/verify` | A PDF in, the result of the PDF/A check out |
| `GET /v1/schema`, `GET /health` | The JSON Schema of the invoice format, and a health check |

An invoice that breaks business rules is answered with status 422 and the list of broken rules. The server limits what requests can take: size limits, timeouts for slow clients and long work, a memory limit for the bodies, a fixed number of workers with a short queue (503 when full) and an optional token (`FAKTUR4J_TOKEN`). That is enough next to your application or inside a private network. It has no TLS and no limits per caller, and work that reads a file cannot be interrupted, so put a reverse proxy in front of it if it is reached over the internet or by callers you do not trust ([what needs a proxy](docs/rest-api.md#what-needs-a-proxy)). Parameters, errors and limits: [docs/rest-api.md](docs/rest-api.md).

The image is published on the GitHub Container Registry (`ghcr.io/snaketech-tu/faktur4j`) and on Docker Hub (`faktur4j/faktur4j`), with the same digest. The tags follow the versions: `1.0.0` is one release, `1.0` and `1` move with the newest release of their line, `latest` is the newest release. The image is built for `linux/amd64` and `linux/arm64`. It contains Ghostscript, so the tool in it can also convert an ordinary PDF to PDF/A before embedding (`--convert-pdf`); every converted file is checked with veraPDF. The server converts the PDFs that callers send only when the container is started with `-e FAKTUR4J_ALLOW_CONVERT=true`, as Ghostscript then reads files from callers; see [Ghostscript](docs/rest-api.md#ghostscript).

## Library guide

### The invoice model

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

[docs/business-rules.md](docs/business-rules.md) lists all 369 rules of the official EN 16931, XRechnung and Factur-X artefacts and what faktur4j does with each: 323 are checked and tested, the others are kept by the model or the writers or need a human, and none is left unimplemented. Each rule faktur4j reports has a test with an invoice that keeps it and one that breaks it, and both are checked against the official Factur-X Schematron and the KoSIT validator.

### Calculation and business rules

`InvoiceCalculator.en16931()` fills in what can be derived: missing line net amounts, allowance and charge amounts given as a percentage, the VAT breakdown (one entry per VAT category and rate) and the document totals. Paid amount, rounding amount and exemption reasons are kept.

`BusinessRules` checks an invoice and reports every problem with its rule and place, for example `[BR-CO-15] BG-22/BT-112`. [docs/error-codes.md](docs/error-codes.md) lists every code faktur4j reports, with its severity and an example message:

- `BusinessRules.en16931()`: the EN16931 rules: BR-01 to BR-65, BR-CO, the rules of the ten VAT categories (including the split payment, B) and the code list rules BR-CL, with the codes the official CEN artefacts allow. The decimal rules BR-DEC need no check: `Amount` and the other value types hold no more decimals than they allow.
- `BusinessRules.xrechnung()`: all of these, the XRechnung rules (BR-DE, BR-TMP) and the Peppol rules that the XRechnung Schematron includes (PEPPOL-EN16931-R001 to R130). An invoice of the XRechnung extension (`Specification.XRECHNUNG_3_0_EXTENSION`) is also checked with BR-DEX-01 to 15, and one for clean vehicles (`Specification.XRECHNUNG_3_0_CVD`) with BR-DE-CVD. As in the official rules and the KoSIT configuration, some are warnings and leave the invoice valid, for example an unusual type code (BR-DE-17) or a seller telephone number that does not look like one (BR-DE-27).
- `BusinessRules.forProfile(profile)`: the rules of a ZUGFeRD / Factur-X profile, from MINIMUM to EXTENDED (with BR-FXEXT), as the official Factur-X 1.09.2 Schematron checks them.
- `BusinessRules.matching(invoice)`: the rules of the profile that the specification identifier of the invoice (BT-24) names, the EN16931 rules if it names none.

A few rules of the XRechnung extension exist in one syntax only. `check(invoice, Syntax.CII)` or `check(invoice, Syntax.UBL)` checks an invoice as the official artefacts of that syntax do; the command line tool, the REST server and `HybridPdfCheck` pass the syntax of the XML they read.

`CalculationMode` chooses between calculating the totals (`CALCULATE`), checking the totals as given (`VERIFY`) and taking them as they are (`TRUST`, which skips only the calculation rules). Where the official CEN artefacts accept a rounding difference below 1 (BR-CO-17 and the taxable and tax amounts of the categories S, L and M), so do these rules.

### The visible invoice

`InvoiceRenderer` in `faktur4j-pdf` draws an invoice as an A4 document: letterhead, address window, the references, the lines with their allowances and charges, the totals, the VAT exemption reasons, the payment details and a footer with the details of the seller on every page. It shows what the invoice says and calculates nothing.

```java
byte[] pdf = InvoiceRenderer.create()
        .locale(Locale.GERMANY)          // German texts; French for Locale.FRANCE, else English
        .logo(logoPngOrJpeg)             // optional
        .render(invoice);
```

- The result is PDF/A-3b with embedded fonts, so `HybridPdfWriter` takes it as it is.
- Without a locale, an invoice of a seller in Germany, Austria, Switzerland or Liechtenstein is rendered in German, one of a seller in France or Monaco in French and every other in English.
- The font is Liberation Sans, which comes with PDFBox; it has Latin, Greek and Cyrillic letters but no Chinese, Japanese, Arabic or Indian ones, nor the rupee, lira or rouble signs. `fonts(regular, bold)` sets TrueType fonts of your own. An invoice with a character the fonts have no glyph for is refused with an `InvoiceFormatException` that names the characters; `replaceMissingGlyphs(true)` draws them as question marks instead.
- The columns of the line table are as wide as what they hold, and text that is too long for its place is wrapped. Only the letterhead, the return address, the trading name and an address of more than 30 lines are shortened, with "...", and the footer and the text below the lines show the names of the seller in full.
- It has one fixed design. It cannot draw your own letterhead or stationery, has no GiroCode or other payment QR code and no fold or punch marks, and is laid out after DIN 5008 without claiming to follow it to the millimetre. For any of that, create the visible PDF with the tool you already use and let `HybridPdfWriter` attach the invoice.
- The same invoice always gives the same file if `creationTime` is set.

### Hybrid PDFs

For a hybrid invoice the visible PDF comes from the library, which renders it from the invoice data, or from you: a PDF created with the tool you already use. Such a PDF has to be PDF/A. An ordinary PDF is refused with a clear message; the command line tool and the Docker image can convert it with Ghostscript first.

`HybridPdfWriter` takes a PDF/A-1, PDF/A-2 or PDF/A-3 file, attaches the XML as Factur-X and ZUGFeRD ask for it, describes it in the metadata and marks the result as PDF/A-3. An invoice that is already embedded is replaced; other attachments stay.

- A PDF that does not claim to be PDF/A is refused with a `NotPdfAException`. Encrypted files and PDF/A-4 are refused as well.
- PDF/A-3 input changes in nothing but the invoice and its metadata. Attachments of PDF/A-2 input become associated files with the relationship `Unspecified`, as PDF/A-3 asks. PDF/A-1 is not a subset of PDF/A-3: a few PDF/A-1 files break rules that came with PDF/A-2 in their fonts or page content (a string longer than 32767 bytes, the `.notdef` glyph), which the writer cannot repair, so check the result of PDF/A-1 input.
- The writer trusts the claim of the input. `PdfAValidator` in `faktur4j-verapdf` checks the result with veraPDF where the input is not known to be sound.
- `HybridPdfReader` finds the invoice by its file name (`factur-x.xml`, `xrechnung.xml`, `zugferd-invoice.xml`), also in files that are not quite valid PDF/A.
- `HybridPdfCheck` checks a hybrid invoice you received as a whole: how the XML is embedded, its business rules, and whether the visible PDF shows the same invoice number, dates, parties, totals and IBAN as the XML. The PDF and the XML are two views of one invoice and must not contradict each other.

```java
HybridPdfFacts facts = HybridPdfInspector.create().inspect(pdf);
HybridPdfReport report = HybridPdfCheck.create(root -> CiiReader.create().read(root)).check(facts);
report.issues().forEach(System.out::println);   // [VIS-08] BG-22/BT-112: The total with VAT ...
```

The rules of the embedding (HYB-01 to HYB-12) and of the visible PDF (VIS-00 to VIS-13) are listed in [docs/error-codes.md](docs/error-codes.md).

### The JSON invoice format

The JSON invoice format is the model as JSON, with the same names as the Java accessors (`seller.vatIdentifier`), a version and a JSON Schema. It is what the command line tool and the REST server take and return.

- [docs/json-format.md](docs/json-format.md): the rules of the format
- [docs/invoice.schema.json](docs/invoice.schema.json): the JSON Schema, for validation and code generation in your language
- [docs/examples/invoice.json](docs/examples/invoice.json): a valid XRechnung with two VAT rates, an allowance and a charge

### Limits

- The model holds the EN16931 core invoice, the terms of the profile EXTENDED that its rules need (sub-lines, logistics service charges, coded line notes, item attribute type codes and VAT exemption reasons of lines) and the third party payments and sub invoice lines of the XRechnung extension. When an invoice is read, other content is left out, such as the further parties and references of EXTENDED. Converting such an invoice drops that content.
- Sub-lines and logistics service charges exist in CII only, in the profile EXTENDED: `CiiWriter` refuses them for every other profile, `UblWriter` always. Third party payments and sub invoice lines of the XRechnung extension exist in UBL only: `CiiWriter` refuses them, and `UblWriter` writes them in an invoice, not in a credit note.
- CII has room for one preceding invoice reference (BG-3) in EN16931 and XRechnung. `CiiWriter` refuses an invoice with more; write it as UBL, or in the Factur-X profile BASIC WL, BASIC or EXTENDED, whose schemas allow several.
- BASIC and BASIC WL have no rounding amount (BT-114), so `CiiWriter` refuses an invoice with one for them. A UBL credit note holds the payment due date (BT-9) inside the payment instructions (BG-16), so `UblWriter` refuses a credit note with a due date and no payment instructions.
- The official UBL and CII artefacts of EN16931 differ in a few VAT category rules (BR-x-01, BR-x-08). `BusinessRules.en16931()` and `xrechnung()` follow the UBL artefacts there, also for an invoice checked with `Syntax.CII`; the Factur-X profiles, which exist only in CII, follow the CII artefacts.
- `InvoiceRenderer` draws the visible invoice in German, French or English.
- The browser checker cannot see the relationship and the MIME type of the embedded XML, so it skips HYB-09 to HYB-11. The command line tool and the REST server check them.

## Modules

| Module | Contents | Runtime dependencies |
|---|---|---|
| `faktur4j-bom` | Version alignment for all modules | none |
| `faktur4j-core` | Value types, the EN16931 code lists, the invoice model, the totals calculation, the business rules (EN16931, XRechnung with Peppol, extension and clean vehicles, the Factur-X profiles) | none |
| `faktur4j-cii` | Reader and writer for CII D16B: ZUGFeRD, Factur-X, XRechnung-CII | core |
| `faktur4j-ubl` | Reader and writer for UBL 2.1 invoices and credit notes: XRechnung-UBL, Peppol | core |
| `faktur4j-json` | The JSON invoice format with its JSON Schema, and its own small JSON reader and writer | core |
| `faktur4j-pdf` | Renders the visible invoice as PDF/A-3, embeds invoice XML in PDF/A and extracts it: hybrid invoices | core, Apache PDFBox 3 |
| `faktur4j-verapdf` | Checks a PDF against PDF/A with veraPDF. Optional, because veraPDF is licensed under GPLv3+ or MPLv2+ | core, veraPDF |
| `faktur4j-cli` | The command line tool and REST server. Not on Maven Central: it comes as a download and as the Docker image | all of the above |
| `faktur4j-web` | The browser checker: the checks compiled to JavaScript with TeaVM, and a static page that reads PDFs with pdf.js. Not on Maven Central: it comes as a download | core, cii, pdf (without PDFBox), pdf.js |

## Versions

faktur4j follows [Semantic Versioning](https://semver.org/): within one major version the Java API, the JSON invoice format, the commands of the command line tool and the REST endpoints stay compatible. [CHANGELOG.md](CHANGELOG.md) lists what each release brings, and [RELEASING.md](RELEASING.md) describes how a release is made.

## Performance

The [benchmarks](benchmarks/README.md) measure faktur4j against Mustang 2.26.0 with JMH, on the same invoices and files. For an invoice with 10 lines, after warm-up:

| Task | faktur4j | Mustang |
|---|---:|---:|
| Write CII XML, with totals | 65 µs | 474 µs |
| Read CII XML | 144 µs | 18.9 ms |
| Write a hybrid PDF | 1.4 ms | 15.8 ms |
| Read a hybrid PDF | 0.35 ms | 20.5 ms |

faktur4j also needs less memory. It allocates between 2 and 190 times less in these tasks, and the smallest heap they run in is 2 to 11 MB for faktur4j and 11 to 19 MB for Mustang; validation and rendering need 5 to 13 MB against 35 to 95 MB. The numbers for more lines, for validation, rendering and the first call in a new JVM are in [benchmarks/RESULTS.md](benchmarks/RESULTS.md), with what they do and do not say: validation and rendering, for example, are not the same work in the two libraries.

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

The tests also check both invoices of every business rule case against the official Factur-X Schematron. Some checks need more than the build and run in CI:

```shell
./gradlew kositValidate                            # the sample invoices against the KoSIT validator for XRechnung
./gradlew kositRuleCases                           # both invoices of every rule case against the KoSIT validator
./gradlew :faktur4j-cii:checkEn16931CodeLists      # the allowed codes against the CEN artefacts
scripts/docker-smoke-test.sh                       # builds the Docker image and uses it
```

The KoSIT tasks take the validator from Maven Central and download the XRechnung configuration pinned by SHA-256 in [`gradle/kosit.properties`](gradle/kosit.properties).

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

The command line tool and the Docker image bundle Apache PDFBox (Apache License 2.0) and veraPDF (GPLv3+ or MPLv2+, used under the MPL). The Docker image also installs Ghostscript from its base image, which is licensed under the AGPL.
