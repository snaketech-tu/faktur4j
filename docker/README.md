# faktur4j

**E-invoices from any language.** Create, read, render and validate EN16931 e-invoices (ZUGFeRD, Factur-X and XRechnung, in CII and UBL syntax, as plain XML or as a PDF/A-3 hybrid invoice), from the command line or over a small REST API.

This image holds the faktur4j command line tool and REST server, with Java 21 and Ghostscript. It is the same image as `ghcr.io/snaketech-tu/faktur4j`, with the same digest.

- **Source, documentation, issues:** [github.com/snaketech-tu/faktur4j](https://github.com/snaketech-tu/faktur4j)
- **Java library:** [`eu.snaketech.faktur4j` on Maven Central](https://central.sonatype.com/namespace/eu.snaketech.faktur4j)
- **Platforms:** `linux/amd64`, `linux/arm64`

## Tags

| Tag | Meaning |
|---|---|
| `1.2.0` | Exactly that release. Pin this in production. |
| `1.2`, `1` | The newest release of that line. |
| `latest` | The newest release. |

Every release is listed in the [changelog](https://github.com/snaketech-tu/faktur4j/blob/main/CHANGELOG.md).

## As a REST server

Without arguments the container starts the server on port 8080. It keeps no state and stores nothing, so it can run next to your application as a sidecar and be scaled freely.

```shell
docker run --rm -p 8080:8080 faktur4j/faktur4j:1.2.0
```

```yaml
# docker-compose.yml
services:
  faktur4j:
    image: faktur4j/faktur4j:1.2.0
    ports:
      - "127.0.0.1:8080:8080"
```

```shell
curl -LO https://raw.githubusercontent.com/snaketech-tu/faktur4j/main/docs/examples/invoice.json

# JSON in, XML out; calculate=true lets the server work out the totals
curl --data-binary @invoice.json "http://localhost:8080/v1/invoice/xml?calculate=true" -o invoice.xml

# A hybrid PDF (ZUGFeRD, Factur-X) with a rendered invoice
jq -n --slurpfile invoice invoice.json '{render: true, invoice: $invoice[0]}' \
  | curl --data-binary @- http://localhost:8080/v1/invoice/pdf -o invoice.pdf

# Check an invoice you received, and read it as JSON
curl --data-binary @invoice.pdf http://localhost:8080/v1/invoice/validate
curl --data-binary @invoice.pdf http://localhost:8080/v1/invoice/json
```

| Method and path | Does |
|---|---|
| `POST /v1/invoice/xml` | Invoice as JSON in, XML out (CII or UBL) |
| `POST /v1/invoice/pdf` | Invoice and a PDF/A file (or `render`) in, hybrid PDF out |
| `POST /v1/invoice/render` | Any invoice in, the drawn invoice as PDF/A-3 out |
| `POST /v1/invoice/validate` | Any invoice in, the validation result out |
| `POST /v1/invoice/json` | XML or hybrid PDF in, the invoice as JSON out |
| `POST /v1/pdf/verify` | A PDF in, the result of the PDF/A check out |
| `GET /v1/schema` | The JSON Schema of the invoice format |
| `GET /health` | `{"status": "ok", "version": "..."}` |

Invoices are in the [JSON invoice format](https://github.com/snaketech-tu/faktur4j/blob/main/docs/json-format.md). An invoice that breaks business rules is answered with status 422 and the list of broken rules.

The server protects itself: size limits, timeouts for slow clients and long work, a fixed number of workers with a short queue (503 when full) and an optional token. It has no TLS; over the internet, put a TLS proxy in front of it.

| Setting | Meaning |
|---|---|
| `-e FAKTUR4J_TOKEN=...` | Ask every caller but `GET /health` for `Authorization: Bearer <token>`. At least 16 characters. |
| `-e JAVA_OPTS=-Xmx2g` | Options for the JVM, for example more memory. |
| `serve --host 0.0.0.0 --port 8080 ...` | As the command, to change the limits: `--max-body-mb`, `--threads`, `--queue`, `--request-timeout`, `--processing-timeout`, `--max-connections`. |

```shell
docker run --rm -p 8080:8080 -e FAKTUR4J_TOKEN="$(openssl rand -hex 32)" faktur4j/faktur4j:1.2.0
```

All parameters, errors and limits: [the REST API](https://github.com/snaketech-tu/faktur4j/blob/main/docs/rest-api.md).

## As a command line tool

Give a command instead, and the container runs the tool once. Files come in on standard input or through a mounted folder.

```shell
# An XRechnung as XML
docker run --rm -i faktur4j/faktur4j:1.2.0 create - < invoice.json > invoice.xml

# A ZUGFeRD / Factur-X hybrid PDF, with the visible invoice drawn for you
docker run --rm -i faktur4j/faktur4j:1.2.0 create - --render < invoice.json > invoice.pdf

# Check any invoice: JSON, XML or hybrid PDF
docker run --rm -i faktur4j/faktur4j:1.2.0 validate - < invoice.pdf

# Files from the current folder
docker run --rm -v "$PWD:/work" faktur4j/faktur4j:1.2.0 validate /work/invoice.xml

docker run --rm faktur4j/faktur4j:1.2.0 help
```

The exit code is 0 for success, 1 for an invoice that breaks business rules, 2 for wrong usage and 3 for input that cannot be read. All commands and options: [the command line tool](https://github.com/snaketech-tu/faktur4j/blob/main/docs/cli.md).

## What it checks

Every business rule of the official EN16931, XRechnung (with Peppol, extension and clean vehicles) and Factur-X artefacts, with one finding per problem; for a hybrid PDF also the PDF/A conformance (veraPDF), the embedding, and whether the visible PDF shows the same invoice as the XML. Its output is checked in CI with the KoSIT validator, the Factur-X Schematron and veraPDF.

## Licence

faktur4j is licensed under the [Apache License 2.0](https://github.com/snaketech-tu/faktur4j/blob/main/LICENSE). The image also contains Apache PDFBox (Apache License 2.0), veraPDF (GPLv3+ or MPLv2+, used under the MPL), Eclipse Temurin (GPLv2 with the Classpath Exception) and Ghostscript from the Ubuntu base image (AGPL).
