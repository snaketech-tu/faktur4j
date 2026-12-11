# The command line tool

`faktur4j` creates, renders, embeds, extracts, validates and converts invoices from a shell, so that a program in any language can produce e-invoices by starting it. The same functions are available over HTTP, see [rest-api.md](rest-api.md).

## Getting it

Download `faktur4j-<version>.zip` (or `.tar`) from the [releases](https://github.com/snaketech-tu/faktur4j/releases) and unpack it. The directory is self-contained and needs Java 8 or newer; `bin/faktur4j` (`bin\faktur4j.bat` on Windows) is the tool. `SHA256SUMS` next to the downloads has their checksums.

```shell
unzip faktur4j-1.2.1.zip
faktur4j-1.2.1/bin/faktur4j help
```

With Docker there is nothing to install. The image `ghcr.io/snaketech-tu/faktur4j` (also on Docker Hub as `faktur4j/faktur4j`) holds the tool, Java and Ghostscript:

```shell
docker run --rm -i ghcr.io/snaketech-tu/faktur4j create - < invoice.json > invoice.xml
docker run --rm -v "$PWD:/work" ghcr.io/snaketech-tu/faktur4j validate /work/invoice.xml
```

The container runs as an unprivileged user. It can read the files of a mounted directory that everyone may read; to let it write there, hand over the result through standard output as above, or make the directory writable for others.

To build the tool from the sources instead:

```shell
./gradlew :faktur4j-cli:installDist
faktur4j-cli/build/install/faktur4j/bin/faktur4j help

./gradlew :faktur4j-cli:installDist && docker build -t faktur4j .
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

# A hybrid PDF whose visible invoice the tool draws itself
faktur4j create invoice.json --render --logo logo.png -o invoice.pdf
```

| Option | Meaning |
|---|---|
| `--syntax cii\|ubl` | The XML syntax. Default: `cii`. |
| `--calculate` | Calculate line amounts, VAT breakdown and totals before checking and writing. |
| `--rules <name>` | The business rules to check: `auto` or a profile (`minimum`, `basic-wl`, `basic`, `en16931`, `extended`, `xrechnung`). Default `auto`: the profile that the invoice names as its specification (BT-24), EN16931 if it names none; with `--profile`, that profile. |
| `--no-validate` | Write the invoice even if it breaks business rules. |
| `--pdf <file>` | Embed the invoice in this PDF/A file and write a hybrid PDF. |
| `--render` | Draw the visible invoice from the invoice data, embed the invoice in it and write a hybrid PDF. Instead of `--pdf`. |
| `--language de\|en\|fr` | With `--render`: the language of the drawn invoice. Default: German for a seller in Germany, Austria, Switzerland or Liechtenstein, French for one in France or Monaco, English otherwise. |
| `--logo <file>` | With `--render`: a PNG or JPEG image of at most 4000 by 4000 pixels for the letterhead. |
| `--profile <name>` | Write the CII XML in this profile: `minimum`, `basic-wl`, `basic`, `en16931`, `extended` or `xrechnung`. The XML then holds only what the profile allows and names the profile as its specification, and the rules of the profile are checked. Also the profile of a hybrid PDF. Default: the profile the invoice names. Not with `--syntax ubl`. |
| `--convert-pdf` | With `--pdf`: if the PDF is not PDF/A, convert it with Ghostscript first. The result is always checked with veraPDF. |
| `--verify-pdf` | Check the hybrid PDF with veraPDF, as PDF/A-3. |

The invoice is checked before it is written. If it breaks a rule, nothing is written, the broken rules are listed and the exit code is 1.

### embed

Embeds existing CII XML in a PDF/A file.

```shell
faktur4j embed visual.pdf invoice.xml -o invoice.pdf
```

Takes `--profile`, `--convert-pdf` and `--verify-pdf` like `create`. The XML is embedded as it is, so here `--profile` only names the profile of the hybrid PDF; by default it is found from the specification identifier (BT-24) of the XML, and a profile that contradicts that identifier is refused (an XRechnung may be given as `en16931`). It has to be a Cross Industry Invoice, the only syntax a hybrid PDF may carry, but its business rules are not checked; use `validate` for that.

### extract

Writes the XML that is embedded in a hybrid PDF.

```shell
faktur4j extract invoice.pdf -o invoice.xml
```

### render

Draws an invoice as a PDF/A-3 file without embedded XML: a copy to look at or to print. The input can be JSON, CII or UBL XML, or a hybrid PDF.

```shell
faktur4j render invoice.xml -o invoice.pdf
faktur4j render invoice.json --language en --logo logo.png -o invoice.pdf
```

Takes `--language` and `--logo` like `create`, and `--calculate`. The invoice is drawn as it is; its business rules are not checked. For a hybrid PDF use `create --render`.

### validate

Checks the business rules of an invoice. The input can be JSON, CII or UBL XML, or a hybrid PDF.

```shell
faktur4j validate invoice.pdf
faktur4j validate invoice.json --json
```

The exit code is 0 for a valid invoice and 1 for one that breaks rules. `--json` prints the result as JSON, `--rules` and `--calculate` work as for `create`.

A hybrid PDF is checked as a whole, with three groups of rules:

- **How the XML is embedded** (HYB-01 to HYB-12): an embedded file named `factur-x.xml`, `xrechnung.xml` or `zugferd-invoice.xml` holding a Cross Industry Invoice and named as its profile asks, the Factur-X properties in the XMP metadata (file name, document type, version, a profile that matches the XML), PDF/A-3 declared, and the relationship and MIME type of the file.
- **The business rules** of the embedded XML, as for an XML file.
- **The visible PDF against the XML** (VIS-00 to VIS-13): the text of the pages must show the invoice number, the issue date, the names of seller and buyer, the VAT identifier of the seller, the totals and the IBAN that the XML holds. A missing or different value is an error. The due date, the VAT amount of each rate and the VAT identifier of the buyer give warnings. Usual ways of writing amounts and dates are understood (`1.234,56`, `1,234.56`, `05.12.2026`, `5. Dezember 2026`, `December 5, 2026` and more). A whole amount may also be printed without decimals next to its currency (`70 €`, `EUR 70`); found only as a bare number such as `70`, which may as well be a quantity or a year, it gives a warning instead of an error. A PDF without text, such as a scan, gives the warning VIS-00 because it cannot be compared.

Every rule and what it checks: [error-codes.md](error-codes.md).

With `--calculate` a hybrid PDF is only checked for its business rules, because the calculated invoice may differ from what the PDF shows.

The rules are those of this library: its own implementation of every rule of the official EN16931, XRechnung and Factur-X artefacts, each tested against the official validators (see [business-rules.md](business-rules.md)). A warning, for example for a telephone number that does not look like one, leaves the invoice valid. The tool does not run the official Schematron itself. For a formal check, for example before an invoice goes to a public authority, use the KoSIT validator.

### convert

Converts an invoice from JSON, CII or UBL XML, or a hybrid PDF to another form, without checking it.

```shell
faktur4j convert invoice.xml --to json -o invoice.json
faktur4j convert invoice.pdf --to ubl -o invoice.xml
faktur4j convert ubl-invoice.xml --to cii -o invoice.xml
```

`--to` is `json`, `cii` or `ubl`.

### verify-pdf

Checks a PDF against the PDF/A part it claims, with veraPDF. A file that claims nothing is checked against PDF/A-3b.

```shell
faktur4j verify-pdf invoice.pdf
```

### schema

Writes the JSON Schema of the invoice format.

### serve

Starts the REST server. Its options set the address, the limits, the timeouts, a token and whether callers may have PDFs converted with Ghostscript (`--allow-convert`, off by default); see [rest-api.md](rest-api.md).

```shell
faktur4j serve --port 8080
faktur4j serve --host 0.0.0.0 --token-file token.txt --threads 4 --queue 8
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

A hybrid invoice has to be PDF/A-3. With `--render` the tool draws one itself. With `--pdf` it makes one from a file that is PDF/A already (part 1, 2 or 3): most invoicing and office programs can export PDF/A, and that export gives the best result.

For a PDF that is not PDF/A, `--convert-pdf` runs Ghostscript, which has to be installed (it is part of the Docker image). The environment variable `FAKTUR4J_GS` names the program if it is not `gs`. Ghostscript runs in a temporary directory with only the environment variables it needs, for at most 120 seconds, and may write at most four times the size of the PDF (at least 32 MB). It rewrites the file, embeds the fonts and adds a colour profile. This works for ordinary documents but not for every file, so the result is always checked with veraPDF and the tool fails rather than write a hybrid invoice that is not valid.

## Licences of the parts

The tool bundles Apache PDFBox (Apache License 2.0) and veraPDF (GPLv3+ or MPLv2+, used here under the MPL). Ghostscript is not bundled; the Docker image installs the package of the base image, which is licensed under the AGPL.
