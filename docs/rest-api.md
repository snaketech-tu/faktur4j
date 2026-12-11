# The REST server

`faktur4j serve` offers the functions of the [command line tool](cli.md) over HTTP, for programs in any language. It keeps no state and stores nothing.

```shell
faktur4j serve --port 8080
# or
docker run --rm -p 8080:8080 ghcr.io/snaketech-tu/faktur4j
```

The image tags follow the versions: `1.0.0` is one release, `1.0` and `1` move with the newest release of their line, and `latest` is the newest release. Pin a version for anything but a first try.

| Option | Meaning |
|---|---|
| `--host <address>` | The address to listen on. Default: `127.0.0.1`, which only accepts requests from the same machine. The Docker image uses `0.0.0.0`. |
| `--port <number>` | The port. Default: 8080. |
| `--max-body-mb <n>` | The largest request body in MB. Default: 32. |
| `--threads <n>` | The number of requests worked on at once. Default: 8. |
| `--queue <n>` | The number of requests that may wait for a free worker. Default: 16. |
| `--request-timeout <seconds>` | The time a request has to arrive completely, head and body. The same time again is the longest wait for a free worker and for the answer to be taken. Default: 30. |
| `--processing-timeout <seconds>` | The longest work on one request. Default: 180. |
| `--max-connections <n>` | The most open connections; more are closed at once. Default: 256. Needs Java 21 (the Docker image has it); older Java versions may ignore it. |
| `--token-file <file>` | Ask every caller for the token in this file. |
| `--allow-convert` | Let callers have a PDF converted to PDF/A with Ghostscript (`convert` of `POST /v1/invoice/pdf`). Off by default; see [Ghostscript](#ghostscript). |

The environment variable `FAKTUR4J_TOKEN` sets the token as well; `--token-file` wins. A token has at least 16 characters and no spaces. `FAKTUR4J_ALLOW_CONVERT=true` does what `--allow-convert` does.

## Protection

The server protects itself, so it can run without a gateway in front of it:

- **Size:** a body above `--max-body-mb` is refused with 413. When its `Content-Length` already says so, it is refused before it is read, even on a busy server.
- **Slow clients:** a request that has not arrived completely within `--request-timeout`, and an answer that is not taken in time, lose their connection. Idle connections are closed after 30 seconds. At 30 seconds a body of 32 MB needs about 10 Mbit/s; raise `--request-timeout` if large files come over slow links. Every connection that the server lets in (`--max-connections`) gets a thread of its own to read its request, so clients that send slowly cannot hold up the others or `GET /health`. Java versions before 21 do not limit the connections; there, put a gateway in front of the server if very many clients may connect at once.
- **Load:** at most `--threads` requests are worked on at once, and at most `--queue` more wait. A request beyond that is answered at once with 503 `busy` and `Retry-After: 1`, and so is one that has waited `--request-timeout` for a worker. `GET /health` is always answered.
- **Long work:** work that takes longer than `--processing-timeout` is answered with 503 `timeout` and interrupted. Work that does not stop keeps its worker until it ends, so it still counts against `--threads`. The conversion with Ghostscript ends after 120 seconds in any case.
- **Callers:** with a token, every request but `GET /health` needs the header `Authorization: Bearer <token>`; without it the answer is 401.

The answers 401, 413 and 503 `busy` come before the body is read. A client that is still sending a large body may then see its connection closed instead of the answer; treat that like a 503 and try again later.

The memory the bodies can take is at most (`--threads` + `--queue`) × `--max-body-mb`, 768 MB with the defaults, plus what the work on them needs. Lower the limits, or give the JVM more memory (`JAVA_OPTS=-Xmx2g`), to match the machine.

```shell
openssl rand -hex 32 > token.txt
faktur4j serve --host 0.0.0.0 --token-file token.txt
curl -H "Authorization: Bearer $(cat token.txt)" -H "Content-Type: application/json" \
  --data-binary @invoice.json http://localhost:8080/v1/invoice/validate

docker run --rm -p 8080:8080 -e FAKTUR4J_TOKEN="$(cat token.txt)" ghcr.io/snaketech-tu/faktur4j
```

The receive and send timeouts and the connection limit are settings of the HTTP server built into Java (`sun.net.httpserver.maxReqTime`, `sun.net.httpserver.maxRspTime` and `jdk.httpserver.maxConnections`); a value given as a system property wins over the option.

The server has no TLS. Inside a private network or a cluster it can be reached directly; over the internet, put a TLS terminating proxy or load balancer in front of it.

### Ghostscript

`"convert": true` of `POST /v1/invoice/pdf` runs Ghostscript on the PDF that the caller sends. Ghostscript is a large program written in C that interprets PostScript and PDF, and crafted files have escaped its sandbox (`-dSAFER`) more than once. The server therefore converts only when it is started with `--allow-convert` or `FAKTUR4J_ALLOW_CONVERT=true`; otherwise such a request is answered with 403 `convert-not-allowed`. Allow it only if the callers are trusted, or if a PDF/A export is not available to them and you keep Ghostscript up to date.

Ghostscript then runs in a temporary directory of its own with only the environment variables `PATH`, `SystemRoot`, `GS_LIB` and `GS_FONTPATH` (not the token of the server). It is stopped after 120 seconds or when it has written more than four times the size of the PDF (at least 32 MB), and its messages are passed on without the path of its directory.

The Docker image contains Ghostscript, so that the command line tool in it can convert (`--convert-pdf`), but its server converts only with `-e FAKTUR4J_ALLOW_CONVERT=true`.

## Endpoints

Invoices are in the [JSON invoice format](json-format.md).

| Method and path | Body | Answer |
|---|---|---|
| `GET /health` | | `{"status": "ok", "version": "..."}` |
| `GET /v1/schema` | | The JSON Schema of the invoice format |
| `POST /v1/invoice/xml` | An invoice as JSON | The invoice as XML |
| `POST /v1/invoice/pdf` | A JSON object with the PDF and the invoice, see below | The hybrid PDF |
| `POST /v1/invoice/render` | An invoice as JSON, CII or UBL XML, or hybrid PDF | The drawn invoice as PDF/A-3, without embedded XML |
| `POST /v1/invoice/validate` | An invoice as JSON, CII or UBL XML, or hybrid PDF | The validation result as JSON |
| `POST /v1/invoice/json` | An invoice as CII or UBL XML, or hybrid PDF | The invoice as JSON |
| `POST /v1/pdf/verify` | A PDF | The result of the PDF/A check as JSON |

Every `POST` needs a `Content-Type` that fits its endpoint, or it is answered with 415 `unsupported-media-type`:

| Endpoints | `Content-Type` |
|---|---|
| `/v1/invoice/xml`, `/v1/invoice/pdf` | `application/json` |
| `/v1/invoice/render`, `/v1/invoice/validate`, `/v1/invoice/json` | `application/json`, `application/xml`, `text/xml`, `application/pdf` or `application/octet-stream` |
| `/v1/pdf/verify` | `application/pdf` or `application/octet-stream` |

Parameters such as `charset` are allowed. Where several types are taken, the server tells JSON, XML and PDF apart by the content of the body, not by the type. A web page can make a browser send a `POST` with `text/plain`, `multipart/form-data` or `application/x-www-form-urlencoded`, or without a type, to any address without asking it first; these are refused, so that a page cannot use a server on the same machine that has no token. `curl --data-binary` sends `application/x-www-form-urlencoded` unless it is told otherwise with `-H "Content-Type: ..."`.

### POST /v1/invoice/xml

```shell
curl -H "Content-Type: application/json" --data-binary @invoice.json "http://localhost:8080/v1/invoice/xml?syntax=ubl&calculate=true"
```

| Query parameter | Meaning |
|---|---|
| `syntax` | `cii` (default) or `ubl`. |
| `calculate` | `true` to calculate line amounts, VAT breakdown and totals first. Default: `false`. |
| `validate` | `false` to get the XML even if the invoice breaks business rules. Default: `true`. |
| `rules` | `auto` (default) or a profile: `minimum`, `basic-wl`, `basic`, `en16931`, `extended` or `xrechnung`. `auto` takes the profile that the invoice names. |

An invoice that breaks rules is answered with status 422 and the validation result:

```json
{
  "error": { "code": "invalid-invoice", "message": "The invoice breaks 1 business rule(s)." },
  "validation": { "valid": false, "errors": 1, "warnings": 0, "issues": [ ... ] }
}
```

### POST /v1/invoice/pdf

The body is a JSON object:

| Property | Meaning |
|---|---|
| `pdf` | The PDF/A file, in Base64. Give this or `render`. |
| `render` | `true` to have the visible invoice drawn from the invoice data, instead of `pdf`. |
| `language` | With `render`: `de` or `en`. Default: German for a seller in Germany, Austria, Switzerland or Liechtenstein, English otherwise. |
| `logo` | With `render`: a PNG or JPEG image of at most 4000 by 4000 pixels for the letterhead, in Base64. |
| `invoice` | The invoice in the JSON invoice format. Give this or `xml`. |
| `xml` | Finished CII XML, in Base64. It is embedded as it is; the business rules are not checked, only that it is a Cross Industry Invoice. |
| `profile` | The profile, as for the command line tool. Default: found from the invoice. A profile that contradicts the invoice is refused. |
| `calculate`, `validate`, `rules` | As for `/v1/invoice/xml`; they apply to `invoice`. |
| `convert` | `true` to convert a PDF that is not PDF/A with Ghostscript first. Default: `false`. Only on a server started with `--allow-convert`; otherwise the answer is 403 `convert-not-allowed`. |
| `verify` | `true` to check the result with veraPDF. Default: `false`; a converted PDF is always checked. |

```shell
jq -n --arg pdf "$(base64 -w0 visual.pdf)" --slurpfile invoice invoice.json \
  '{pdf: $pdf, invoice: $invoice[0], calculate: true}' \
  | curl -H "Content-Type: application/json" --data-binary @- http://localhost:8080/v1/invoice/pdf -o invoice.pdf

# Without a PDF of your own
jq -n --slurpfile invoice invoice.json '{render: true, invoice: $invoice[0]}' \
  | curl -H "Content-Type: application/json" --data-binary @- http://localhost:8080/v1/invoice/pdf -o invoice.pdf
```

### POST /v1/invoice/render

Draws the invoice and answers with a PDF/A-3 file without embedded XML. The invoice is drawn as it is; its business rules are not checked. Takes the query parameters `language` (`de` or `en`) and `calculate`.

```shell
curl -H "Content-Type: application/xml" --data-binary @invoice.xml "http://localhost:8080/v1/invoice/render?language=en" \
  -o invoice.pdf
```

### POST /v1/invoice/validate

Answers with status 200 and the validation result, whether the invoice is valid or not; `valid` in the result tells. Takes the query parameters `rules` and `calculate`.

A hybrid PDF is checked as a whole, as by `faktur4j validate`: how the XML is embedded (rules HYB-01 to HYB-12), its business rules, and whether the visible PDF shows the same invoice as the XML (rules VIS-00 to VIS-13). See [cli.md](cli.md#validate), and [error-codes.md](error-codes.md) for every rule.

### POST /v1/invoice/json

Reads an invoice from CII or UBL XML or from a hybrid PDF and answers with the JSON invoice format. Takes the query parameter `calculate`.

### POST /v1/pdf/verify

```json
{ "compliant": true, "flavour": "3b", "failures": [] }
```

## Errors

Every error is a JSON object with a code and a message:

```json
{ "error": { "code": "not-pdfa", "message": "The PDF is not PDF/A: it has no XMP metadata. Convert it to PDF/A first; only PDF/A can carry an invoice." } }
```

| Status | Code | Meaning |
|---|---|---|
| 400 | `bad-request` | A wrong query parameter or property, or a missing body. |
| 400 | `unreadable` | The body cannot be read: broken JSON or XML, an unknown property of the invoice, a file that is not a PDF, a logo that is not an image. |
| 404 | `not-found` | No such endpoint. |
| 405 | `method-not-allowed` | The wrong HTTP method. |
| 415 | `unsupported-media-type` | The `Content-Type` of the body is missing or not one the endpoint takes. |
| 401 | `unauthorized` | The server has a token, and the request does not carry it. |
| 403 | `convert-not-allowed` | `convert` is `true`, but the server was not started with `--allow-convert`. |
| 413 | `too-large` | The body is larger than the limit. |
| 422 | `invalid-invoice` | The invoice breaks business rules; `validation` has the result. |
| 422 | `not-pdfa` | The PDF is not PDF/A and `convert` is not set. |
| 422 | `invalid-pdf` | The checked hybrid PDF is not valid PDF/A; `failures` lists the broken rules. |
| 500 | `internal-error` | An unexpected failure; the log of the server has the details. |
| 503 | `busy` | All workers and places in the queue are taken; try again after `Retry-After` seconds. |
| 503 | `timeout` | The work took longer than `--processing-timeout`. |
