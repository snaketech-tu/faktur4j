# The browser checker

A web page that checks ZUGFeRD and Factur-X invoices. Drop a PDF on it and it tells whether the invoice is valid, and if not, why. Everything happens in the browser: the PDF is not uploaded anywhere.

## What it checks

The page runs the same checks as `faktur4j validate` (see [cli.md](cli.md#validate)):

| Group | Rules | What |
|---|---|---|
| Embedded XML and metadata | HYB-01 to HYB-08, HYB-12 | An embedded `factur-x.xml`, `xrechnung.xml` or `zugferd-invoice.xml` with a Cross Industry Invoice, named as its profile asks; the Factur-X properties in the XMP metadata (file name, document type, version, a profile that matches the XML); PDF/A-3 declared |
| Business rules | BR, BR-CO, BR-CL, the VAT category rules, BR-FXEXT, BR-DE, PEPPOL-EN16931 and the others | The rules of the profile that the embedded XML names, as `BusinessRules.matching` checks them |
| Visible PDF against the XML | VIS-00 to VIS-13 | The text of the pages must show the invoice number, the issue date, seller and buyer, the VAT identifier of the seller, the totals and the IBAN of the XML |

Two things are only checked by the command line tool and the library:

- The relationship (`AFRelationship`) and MIME type of the embedded file (HYB-09 to HYB-11), which pdf.js does not expose.
- Full PDF/A conformance, which needs veraPDF: `faktur4j verify-pdf`.

Every rule and what it checks: [error-codes.md](error-codes.md).

## Why nothing leaves the browser

- The checks are the Java code of faktur4j, compiled to JavaScript with [TeaVM](https://teavm.org). [pdf.js](https://mozilla.github.io/pdf.js/) reads the PDF. Both run in the page.
- The page loads only its own files. Its Content Security Policy forbids connections to any other host, forms and frames, so even a changed script could not send the invoice away.
- CI opens the page in Chromium, checks several invoices with it and fails if the page asks for anything outside its own files.
- Once the page is loaded, checking needs no internet connection.

## Run it

### Online

The page of the current `main` is published at <https://faktur4j.snaketech.eu/> by the workflow `pages.yml` (GitHub Pages). GitHub only serves the files; the check runs in your browser like on your own server, and the invoice is not uploaded. The published site also has `robots.txt` and `sitemap.xml` (from `faktur4j-web/src/pages`, task `:faktur4j-web:pagesSite`); the zip for your own server leaves them out. The page's canonical address and link preview tags point to faktur4j.snaketech.eu in every copy.

### On your own server

The page is a folder of static files. Each [release](https://github.com/snaketech-tu/faktur4j/releases) has it as `faktur4j-checker-<version>.zip`; CI builds it as the artifact `browser-checker`.

Any static web server can serve it, on your own computer or on an intranet server. It has to come from a server (also `localhost`), because browsers do not run its modules from a `file://` address. For example:

```shell
unzip faktur4j-checker-*.zip
jwebserver -d "$PWD/faktur4j-checker" -p 8000     # comes with Java 18 and later
# or: python3 -m http.server 8000 -d faktur4j-checker
```

Then open <http://localhost:8000/>.

Built from source:

```shell
./gradlew :faktur4j-web:site        # writes the page to faktur4j-web/build/site
```

## How it is built

- `faktur4j-web` compiles `BrowserChecker` with TeaVM. It reaches `HybridPdfCheck` and `VisibleContentCheck` from `faktur4j-pdf`, the CII reader and the rules of `faktur4j-core`; PDFBox is never reached and not compiled.
- TeaVM has no StAX. The package `eu.snaketech.faktur4j.web.stax` takes its place in the browser and parses with the browser's `DOMParser`, so `XmlIo` of `faktur4j-core` runs unchanged. A document type declaration is still refused.
- The code lists of `faktur4j-core` are built into the JavaScript (`CodeListResources`).
- pdf.js comes from the npm registry, pinned by version and SHA-256 like the code lists.
- `scripts/browser-checker-smoke-test.sh` runs the page in Chromium with Playwright, with a valid hybrid invoice and with invoices whose XML was changed after the PDF was drawn.
