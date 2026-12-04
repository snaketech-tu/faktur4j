# The command line tool

`faktur4j` creates, embeds, extracts, validates and converts invoices from a shell, so that a program in any language can produce e-invoices by starting it. The same functions are available over HTTP, see [rest-api.md](rest-api.md).

## Getting it

```shell
./gradlew :faktur4j-cli:installDist
faktur4j-cli/build/install/faktur4j/bin/faktur4j help
```

The directory `faktur4j-cli/build/install/faktur4j` is self-contained and needs Java 8 or newer. `./gradlew :faktur4j-cli:distZip` packs it as a zip file. With Docker there is nothing to install:

```shell
./gradlew :faktur4j-cli:installDist && docker build -t faktur4j .
docker run --rm -v "$PWD:/work" faktur4j create /work/invoice.json -o /work/invoice.xml
```

## Commands

Input comes from a file, or from standard input if the file is `-`. Output goes to standard output, or to the file given with `-o`.

### create

Writes an invoice in the [JSON invoice format](json-format.md) as XML, or as a hybrid PDF.

```shell
# An XRechnung or Factur-X XML file (CII)
faktur4j create invoice.json -o invoice.xml

# The same invoice as UBL
faktur4j create invoice.json --syntax ubl -o invoice.xml

# Let the tool calculate line amounts, VAT breakdown and totals
faktur4j create invoice.json --calculate -o invoice.xml

# A hybrid PDF (ZUGFeRD, Factur-X) from a PDF/A file
faktur4j create invoice.json --pdf visual.pdf -o invoice.pdf
```

| Option | Meaning |
|---|---|
| `--syntax cii\|ubl` | The XML syntax. Default: `cii`. |
| `--calculate` | Calculate line amounts, VAT breakdown and totals before checking and writing. |
| `--rules auto\|en16931\|xrechnung` | The business rules to check. Default `auto`: XRechnung if the invoice names it as its specification, EN16931 otherwise. |
| `--no-validate` | Write the invoice even if it breaks business rules. |
| `--pdf <file>` | Embed the invoice in this PDF/A file and write a hybrid PDF. |
| `--profile <name>` | The profile of the hybrid PDF: `minimum`, `basic-wl`, `basic`, `en16931`, `extended` or `xrechnung`. Default: found from the specification identifier of the invoice. |
| `--convert-pdf` | If the PDF is not PDF/A, convert it with Ghostscript first. The result is always checked with veraPDF. |
| `--verify-pdf` | Check the hybrid PDF with veraPDF. |

The invoice is checked before it is written. If it breaks a rule, nothing is written, the broken rules are listed and the exit code is 1.

### embed

Embeds existing CII XML in a PDF/A file.

```shell
faktur4j embed visual.pdf invoice.xml -o invoice.pdf
```

Takes `--profile`, `--convert-pdf` and `--verify-pdf` like `create`. The XML is embedded as it is. It has to be a Cross Industry Invoice, the only syntax a hybrid PDF may carry, but its business rules are not checked; use `validate` for that.

### extract

Writes the XML that is embedded in a hybrid PDF.

```shell
faktur4j extract invoice.pdf -o invoice.xml
```

### validate

Checks the business rules of an invoice. The input can be JSON, CII XML or a hybrid PDF.

```shell
faktur4j validate invoice.pdf
faktur4j validate invoice.json --json
```

The exit code is 0 for a valid invoice and 1 for one that breaks rules. `--json` prints the result as JSON, `--rules` and `--calculate` work as for `create`.

The rules are those of this library: the EN16931 business rules, the code lists and the XRechnung rules. They are not the official schematron. For a formal check, for example before an invoice goes to a public authority, use the KoSIT validator.

### convert

Converts an invoice from JSON, CII XML or a hybrid PDF to another form, without checking it.

```shell
faktur4j convert invoice.xml --to json -o invoice.json
faktur4j convert invoice.pdf --to ubl -o invoice.xml
```

`--to` is `json`, `cii` or `ubl`. UBL can be written but not read.

### verify-pdf

Checks a PDF against the PDF/A part it claims, with veraPDF. A file that claims nothing is checked against PDF/A-3b.

```shell
faktur4j verify-pdf invoice.pdf
```

### schema

Writes the JSON Schema of the invoice format.

### serve

Starts the REST server, see [rest-api.md](rest-api.md).

```shell
faktur4j serve --port 8080
```

## Exit codes

| Code | Meaning |
|---|---|
| 0 | Success. |
| 1 | The invoice breaks business rules, or the PDF is not valid PDF/A. |
| 2 | Wrong usage: unknown command or option, missing file argument. |
| 3 | The input cannot be processed: a missing or unreadable file, broken JSON or XML, a PDF that is not PDF/A. |

Messages go to standard error, results to standard output.

## PDF/A

A hybrid invoice has to be PDF/A-3. The tool makes one from a file that is PDF/A already (part 1, 2 or 3): most invoicing and office programs can export PDF/A, and that export gives the best result.

For a PDF that is not PDF/A, `--convert-pdf` runs Ghostscript, which has to be installed (it is part of the Docker image). The environment variable `FAKTUR4J_GS` names the program if it is not `gs`. Ghostscript rewrites the file, embeds the fonts and adds a colour profile. This works for ordinary documents but not for every file, so the result is always checked with veraPDF and the tool fails rather than write a hybrid invoice that is not valid.

## Licences of the parts

The tool bundles Apache PDFBox (Apache License 2.0) and veraPDF (GPLv3+ or MPLv2+, used here under the MPL). Ghostscript is not bundled; the Docker image installs the package of the base image, which is licensed under the AGPL.
