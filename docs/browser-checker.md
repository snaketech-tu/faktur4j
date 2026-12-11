# The browser checker

A web page that checks ZUGFeRD and Factur-X invoices. Drop a PDF on it and it tells whether the invoice is valid, and if not, why. Everything happens in the browser: the PDF is not uploaded anywhere.

## What it checks

The page runs the same checks as `faktur4j validate` (see [cli.md](cli.md#validate)):

| Group | Rules | What |
|---|---|---|
| Embedded XML and metadata | HYB-01 to HYB-08, HYB-12, HYB-13 | An embedded `factur-x.xml`, `xrechnung.xml` or `zugferd-invoice.xml` with a Cross Industry Invoice, named as its profile asks; the Factur-X properties in the XMP metadata (file name, document type, version, a profile that matches the XML); PDF/A-3 declared |
| Business rules | BR, BR-CO, BR-CL, the VAT category rules, BR-FXEXT, BR-DE, PEPPOL-EN16931 and the others | The rules of the profile that the embedded XML names, as `BusinessRules.matching` checks them |
| Visible PDF against the XML | VIS-00 to VIS-13 | The text of the pages must show the invoice number, the issue date, seller and buyer, the VAT identifier of the seller, the totals and the IBAN of the XML |

Two things are only checked by the command line tool and the library:

- The relationship (`AFRelationship`) and MIME type of the embedded file (HYB-09 to HYB-11), which pdf.js does not expose. The page does not pass them: it reports the warning HYB-13, which says that they were not checked, and shows a PDF that passes every other check as **Valid as far as checked**, never as plainly **Valid**. Only `faktur4j validate` tells whether such a PDF is valid.
- Full PDF/A conformance, which needs veraPDF: `faktur4j verify-pdf`.

Every rule and what it checks: [error-codes.md](error-codes.md).

## Why nothing leaves the browser

The checks are the Java code of faktur4j, compiled to JavaScript with [TeaVM](https://teavm.org), and [pdf.js](https://mozilla.github.io/pdf.js/) reads the PDF. Both run in the page, which has no code that sends the PDF or anything read from it anywhere. Once the page is loaded, checking needs no internet connection.

### What the security policy guarantees

The page carries a Content Security Policy in a `<meta>` element, so it holds on every server, also on GitHub Pages, which cannot send headers of its own:

```
default-src 'none'; script-src 'self'; worker-src blob:; style-src 'self'; img-src 'self';
connect-src 'self'; object-src 'none'; frame-src 'none'; base-uri 'none'; form-action 'none'
```

- Requests the page makes from script (`fetch`, `XMLHttpRequest`, WebSocket, `sendBeacon`) can only go to the server the page came from (`connect-src 'self'`; pdf.js loads its character maps from there). Scripts, styles and images too come only from that server, and fonts, media, plugins and frames from nowhere. So even a changed script could not hand the invoice to another host in a request.
- Forms cannot be sent (`form-action 'none'`), and a `<base>` element cannot redirect the page's own addresses (`base-uri 'none'`).
- The pdf.js worker is started from a `blob:` address that only imports the worker script of the site (`worker-src blob:`), so the policy of the page holds inside the worker as well. A worker started from its script's own address would get only the policy of that file's HTTP headers, and static servers send none.

### What it does not guarantee

- A security policy does not stop the page from navigating away, such as to `https://elsewhere.example/?` followed by data, or from opening a window; browsers dropped the directive that was meant for this. A script changed to do that could carry data off in the address. The scripts of the page do not; this is a promise of the code, not of the policy.
- A policy in a `<meta>` element cannot say who may show the page in a frame (`frame-ancestors`), nor sandbox the page or ask for reports; only HTTP headers can.
- It protects against the page's own scripts, not against whoever serves the files: a server that can change the scripts can change the policy too. Browser extensions are not bound by it at all.

On your own server, send the policy as a header as well, with `frame-ancestors 'none'`, which only a header can set:

```
Content-Security-Policy: default-src 'none'; script-src 'self'; worker-src blob:; style-src 'self'; img-src 'self'; connect-src 'self'; object-src 'none'; frame-src 'none'; base-uri 'none'; form-action 'none'; frame-ancestors 'none'
X-Content-Type-Options: nosniff
Referrer-Policy: no-referrer
```

### What CI tries

CI opens the page in Chromium, checks several invoices with it and fails if the page asks for anything outside its own files, logs an error (such as a request the policy refused) or gives another verdict than expected. It watches requests, not navigation.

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
- The page hands the embedded files to `BrowserChecker.check` as two arrays, names and contents, so no character of a file name can be taken for the end of a name.
- TeaVM has no StAX. The package `eu.snaketech.faktur4j.web.stax` takes its place in the browser and parses with the browser's `DOMParser`, so `XmlIo` of `faktur4j-core` runs unchanged. A document type declaration is still refused. The tree is walked without recursion, so a deeply nested document cannot overflow the stack of the page before `XmlIo` refuses it by its own limit. A document counts as not well-formed when the browser's own `parsererror` element appears, in the namespace the browser uses for it; an element of that name in another namespace is content. Text may come in several events, so the parser does not depend on `XmlIo` asking for coalescing.
- javac copies the values of StAX's constants (`XMLInputFactory.IS_COALESCING`, `XMLStreamConstants.START_ELEMENT` and the others) into `XmlIo`, so its bytecode does not refer to them; the package has them anyway, with the values of the JDK. `StaxShimTest` reads the bytecode of `faktur4j-core`, `faktur4j-cii` and `faktur4j-pdf` and fails if they use a class, method or field of `javax.xml.stream` that the package lacks.
- The code lists of `faktur4j-core` are built into the JavaScript (`CodeListResources`).
- pdf.js comes from the npm registry, pinned by version and SHA-256 like the code lists.
- `scripts/browser-checker-smoke-test.sh` runs the page in Chromium with Playwright, with a valid hybrid invoice and with invoices whose XML was changed after the PDF was drawn. It also hands the checks of the page a deeply nested document, a document that is not well-formed, an invoice with an element named `parsererror` of its own and a file name with U+0000.
