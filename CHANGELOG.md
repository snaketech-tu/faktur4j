# Changelog

All notable changes to faktur4j are listed here. The format follows [Keep a Changelog](https://keepachangelog.com/en/1.1.0/), and the versions follow [Semantic Versioning](https://semver.org/spec/v2.0.0.html): within one major version, the Java API, the JSON invoice format, the commands of the command line tool and the REST endpoints stay compatible.

## [Unreleased]

### Added

- The browser checker page has a description, a canonical address, link previews with their own image (Open Graph, Twitter), structured data (schema.org `WebApplication`) and, on faktur4j.snaketech.eu, `robots.txt` and `sitemap.xml`. Its header links to the GitHub repository, its footer to snake.tech, the source code and the issue tracker. The tab title follows the chosen language.

### Security

- `faktur4j serve` converts a PDF with Ghostscript only when it is started with the new option `--allow-convert` or with `FAKTUR4J_ALLOW_CONVERT=true`; a request with `"convert": true` is otherwise answered with 403 `convert-not-allowed`. Ghostscript reads what callers send, and crafted files have escaped its sandbox before. The Docker image still contains Ghostscript for the command line tool, but its server no longer converts unless the variable is set.
- **`faktur4j serve` needs a `Content-Type` that fits the endpoint** and answers others with 415 `unsupported-media-type`: `application/json` for `/v1/invoice/xml` and `/v1/invoice/pdf`; JSON, XML, PDF or `application/octet-stream` for the endpoints that read any invoice; PDF or `application/octet-stream` for `/v1/pdf/verify` ([docs/rest-api.md](docs/rest-api.md#endpoints)). The types that a web page can send without asking first, and a missing type, are refused, so that a page in a browser can no longer use a server on the same machine that has no token. Clients that sent no type, or `curl --data-binary` without `-H "Content-Type: ..."`, have to send one now.
- Ghostscript gets only the environment variables it needs, no longer the token of the server. It works in a directory of its own, is stopped when it writes more than four times the size of the PDF (at least 32 MB), and its messages no longer name that directory. A stopped Ghostscript is waited for before its files are deleted, and a temporary directory with characters outside ASCII no longer breaks the conversion.

### Fixed

- `faktur4j serve`: clients that sent a complete head and then their body very slowly held a place among the workers and in the queue until the request timeout, so 24 of them could keep the server answering 503 "busy". A request now takes its place only when its body has arrived; the bodies being read take memory, not places.
- `faktur4j serve` went on after the work on a request ran out of memory, with a JVM that may no longer work reliably. It now answers that request with 500, stops and ends with exit code 3, so that Docker (`--restart`) or Kubernetes start it again. A stack overflow is still only answered with 500.
- `faktur4j serve` keeps the memory of the bodies within (`--threads` + `--queue`) × `--max-body-mb`, as the documentation said: a body takes memory as it arrives, not as its `Content-Length` announces, a body that finds no room is answered with 503 "busy", and work that runs past its timeout keeps counting against the limit until it ends. A body with a `Content-Length` is no longer copied after it is read, and the Base64 of `POST /v1/invoice/pdf` is decoded without copies of its text. [docs/rest-api.md](docs/rest-api.md#protection) now also says what the work needs beyond the bodies, that most of the work cannot be interrupted, and what needs a proxy in front of the server.
- `faktur4j serve` accepted a token of three or more lines, as the check for white space looked at the first line break only; the token is now checked for white space and control characters on every line.
- `faktur4j serve` wrote the decoded path of a request into its log as it was, so that a path with an encoded line break (`%0D%0A`) could add lines of its own. Control characters in its log lines are now written as Unicode escapes.

## [1.2.1] - 2026-12-07

### Security

- The Docker image upgrades its Ubuntu packages when it is built, so it no longer waits for the base image to take Ubuntu's security fixes. This removes the 15 vulnerabilities of the 1.2.0 image that had a fix (sqlite, OpenSSL, util-linux). None of the image's findings were high or critical, and none were in faktur4j or its Java libraries. The rest have no fix from Ubuntu yet.
- CI and the release scan the Docker image and fail on a high or critical vulnerability that has a fix.
- The new weekly workflow "Image refresh" rebuilds the image of the newest release with the latest Ubuntu updates and pushes it under the same tags (RELEASING.md).

### Added

- The Docker image is also published on Docker Hub as `faktur4j/faktur4j`, as a copy of the one on the GitHub Container Registry with the same digest. Versions released before can be copied with the new workflow "Docker Hub".

### Fixed

- The message of BR-DE-15 no longer suggests that BT-10 must be a Leitweg-ID: an XRechnung needs a buyer reference, but any reference the buyer gave meets the rule. The rule is checked for XRechnung invoices only, as before; a test now asserts that no other profile asks for a buyer reference.
- The browser checker put no spaces between the rule, the path and the message of an issue, so copied issues read "BR-DE-15BT-10The buyer ...".

## [1.2.0] - 2026-12-06

### Added

- The browser checker of `main` is published on GitHub Pages at <https://faktur4j.snaketech.eu/>.
- **A test for every business rule**: for each rule faktur4j reports, an invoice that keeps it and one that breaks it (`RuleCases` in the core test fixtures, checked by `EveryRuleTest`). Both are checked against the official Factur-X Schematron of their profile, and in CI against the KoSIT validator for CII and UBL (task `kositRuleCases`). [docs/business-rules.md](docs/business-rules.md) lists every rule of the official artefacts and its status: none is left unimplemented.
- XRechnung: the Peppol rules that the XRechnung Schematron includes (PEPPOL-EN16931-R001, R005, R010, R020, R040 to R042, R046, R055, R061, R110, R111, R120, R121, R130) and BR-TMP-2. Invoices that the KoSIT validator refused for these rules passed `BusinessRules.xrechnung()` before.
- The split payment rules BR-B-01 and BR-B-02 (VAT category B, Italy), and BR-FXEXT-01 for EXTENDED.
- **XRechnung extension** (`Specification.XRECHNUNG_3_0_EXTENSION`): its rules BR-DEX-01 to BR-DEX-15, which take the place of BR-CL-10, 11, 21, 24, 25, 26 and BR-CO-16 for such invoices, as in the KoSIT configuration. Third party payments (BG-DEX-09, `ThirdPartyPayment`, `Invoice.thirdPartyPayments()`) raise the amount due; `UblWriter` and `UblReader` write and read them as `cac:PrepaidPayment`. Lines with a parent line identifier are written and read as nested `cac:SubInvoiceLine` elements, and only the top-level lines count in the totals and the rules on lines (`SubInvoiceLines`). `CiiWriter` refuses both, which CII cannot hold.
- **XRechnung for clean vehicles** (`Specification.XRECHNUNG_3_0_CVD`): BR-DE-CVD-01 to 06-b and BR-TMP-CVD-01.
- `BusinessRules.check(Invoice, Syntax)` checks an invoice as the official artefacts of its syntax (`Syntax.CII`, `Syntax.UBL`) do, for the few rules that exist in one syntax only. The command line tool, the REST server and `HybridPdfCheck` pass the syntax of the XML they read.
- EXTENDED: the warnings BR-FXEXT-..-08ini and 08rev of every VAT category, with the VAT exemption reasons of a line (BT-X-96, BT-X-97), a document level allowance or charge and a logistics service charge that they need; the coded line note (BT-X-9, BT-X-10) with BR-FXEXT-02, and the type code of an item attribute (BT-X-11) with the warning BR-FXEXT-04. These terms are written in EXTENDED only.
- The rendered invoice shows third party payments, and the amounts of sub invoice lines in brackets.

### Changed

- The code list rules (BR-CL) check the codes as the official CEN artefacts allow them, from a list written from those artefacts and compared with them in CI (task `checkEn16931CodeLists`). Before, they accepted every code of the source lists, also those EN 16931 does not allow: invoice type codes such as 1, VAT categories such as AA, allowance reason codes such as 1. They also refused codes that EN 16931 has but the pinned source lists did not, such as the country code XI (Northern Ireland), the currency XCG, the exemption reason VATEX-EU-135-1, the unit XSX and newer ICD and EAS schemes. `CodeLists` keeps the full source lists, with names.
- For XRechnung, BR-CL-21 (item identifier scheme) and BR-CL-23 (unit code) are warnings, as in the KoSIT configuration.
- The Factur-X profiles BASIC WL and BASIC refuse the VAT category B (split payment), which their Schematron does not have.
- The JSON invoice format is now version 1.2, with the new optional properties listed in [docs/json-format.md](docs/json-format.md). Documents of versions 1.0 and 1.1 stay valid.

### Fixed

- `faktur4j serve` could answer a request with 503 "busy" when the client sent it right after the answer to its previous request, while the server still held the place of that request. The place is now given back before the answer is sent.
- `CiiWriter` dropped a buyer or deliver-to party identifier with the scheme SEPA. Only the seller's and the payee's are the SEPA creditor identifier; the others are now written as party identifiers.

## [1.1.0] - 2026-12-05

### Added

- **Browser checker** (`faktur4j-web`): a static web page that checks ZUGFeRD and Factur-X invoices entirely in the browser. The faktur4j checks are compiled to JavaScript with TeaVM and pdf.js reads the PDF; the page sends nothing anywhere, which its security policy enforces. It comes as `faktur4j-checker-<version>.zip` with each release.
- **Hybrid PDF check** (`faktur4j-pdf`, package `eu.snaketech.faktur4j.pdf.check`): `HybridPdfCheck` checks how the XML is embedded (file name, Factur-X metadata, PDF/A-3, profile, relationship, MIME type), the business rules of the XML, and with `VisibleContentCheck` whether the visible PDF shows the same invoice number, dates, parties, VAT identifier, totals and IBAN as the XML. `HybridPdfInspector` collects what the check needs from a PDF.
- **Migrating from Mustang** ([docs/migrating-from-mustang.md](docs/migrating-from-mustang.md)): which faktur4j class and call takes the place of each part of the Mustang API, with examples before and after, the differences that change how code is written, and what faktur4j does not do. The faktur4j examples are compiled and run by `MigrationGuideTest`, which also fails if the guide and the test drift apart.
- `XmlElement.attributeIn(namespace, localName)` (`faktur4j-core`) returns an attribute that was read with a namespace, so that attributes with the same local name in different namespaces are told apart. `XmlElement.isKept()` tells whether an element is written even without content.
- **All ZUGFeRD / Factur-X profiles**: MINIMUM, BASIC WL and BASIC besides EN 16931, EXTENDED and XRECHNUNG. `Profile` names them; `CiiWriter.profile(Profile)` writes an invoice in a profile and leaves out what its schema does not allow; `BusinessRules.forProfile(Profile)` checks the rules of the profile, with the rule names and tolerances of the official Factur-X 1.09.2 Schematron (including BR-FXEXT for EXTENDED). The command line tool and the REST server take these profiles in `--profile` and `--rules`. The calculator keeps the VAT breakdown and the totals of MINIMUM and BASIC WL invoices, which have no lines to derive them from.
- **EXTENDED sub-lines and logistics service charges**: line subtype (BT-X-8) and parent line (BT-X-304), and logistics service charges (BT-X-271 to BT-X-274), in the model, CII, the calculator, the rules, the JSON format and the rendered invoice. All 61 example invoices of the ZUGFeRD 2.5.2 package are read, pass the rules of their profile and are written again valid against the official schema and Schematron. An invoice that uses these terms but is checked with the rules of another profile gets the error PROFILE-01.
- **REST server protection** (`faktur4j-cli`): `faktur4j serve` no longer needs a gateway in front of it. Requests have to arrive within `--request-timeout`, the work on one request is limited by `--processing-timeout`, at most `--threads` requests are worked on and `--queue` more wait (the rest get 503 with `Retry-After`), a declared body above the limit is refused before it is read, the number of connections is limited (`--max-connections`, Java 21), and callers can be asked for a token (`--token-file` or `FAKTUR4J_TOKEN`, `Authorization: Bearer`).

### Changed

- `faktur4j validate` and `POST /v1/invoice/validate` check a hybrid PDF as a whole with `HybridPdfCheck`. A hybrid PDF whose visible part does not match its XML, or whose XML is not embedded as ZUGFeRD and Factur-X ask, is now reported as not valid. A PDF without an embedded invoice gives exit code 1 with the rule HYB-01 instead of exit code 3.
- The JSON invoice format is now version 1.1, with the new optional properties `parentIdentifier` and `subtype` of a line and `logisticsServiceCharges`. Documents of version 1.0 stay valid.
- `UblWriter` refuses an invoice with sub-lines or logistics service charges, which UBL cannot hold.

### Fixed

- The Ghostscript process is stopped when the work that waits for it is interrupted.
- `CiiReader` reads all `SpecifiedTradePaymentTerms`, not only the first: their descriptions become the payment terms (BT-20), one per line; the due date (BT-9) is the latest date of the terms without a cash discount, never a discount deadline while such a term exists; the direct debit mandate (BT-89) is taken from whichever term gives it.
- `UblReader` reads the notes of all `cac:PaymentTerms`, one per line, not only the first.
- `CiiReader` takes the payment means code and text (BT-81, BT-82) from the first payment means instead of the last.
- `HybridPdfWriter.embed` with a profile refuses one that contradicts the specification identifier (BT-24) of the invoice, so the PDF metadata and the file name cannot disagree with the XML. An XRechnung may still be declared as EN 16931.
- The calculator keeps one VAT breakdown for category O when a rate of 0 % is given for some entries and none for others.

## [1.0.0] - 2026-12-05

The first release.

### Added

- **Invoice model** (`faktur4j-core`): the EN16931 semantic model as immutable Java classes, with one accessor per business term (BT) and one class per business group (BG), and value types that refuse malformed values.
- **Code lists** (`faktur4j-core`): the code lists that EN16931 uses, generated from the official genericode files.
- **Calculation** (`faktur4j-core`): line amounts, allowances and charges, the VAT breakdown and the document totals.
- **Business rules** (`faktur4j-core`): the EN16931 rules (BR, BR-CO, the rules of the nine VAT categories and the code list rules BR-CL) and the XRechnung rules (BR-DE), reported with rule and place, all problems at once.
- **CII** (`faktur4j-cii`): reader and writer for UN/CEFACT Cross Industry Invoice D16B, as used by ZUGFeRD, Factur-X and XRechnung.
- **UBL** (`faktur4j-ubl`): reader and writer for UBL 2.1 invoices and credit notes, as used by XRechnung and Peppol.
- **JSON invoice format** (`faktur4j-json`): a versioned JSON form of the invoice model with a JSON Schema, for programs in any language.
- **Hybrid PDFs** (`faktur4j-pdf`): embeds the invoice XML in a PDF/A file as ZUGFeRD and Factur-X ask for it, and extracts it again.
- **Rendering** (`faktur4j-pdf`): draws the visible invoice as PDF/A-3, in German or English.
- **PDF/A check** (`faktur4j-verapdf`): checks a PDF against PDF/A with veraPDF. Optional, because veraPDF is licensed under GPLv3+ or MPLv2+.
- **Command line tool and REST server** (`faktur4j-cli`): create, render, embed, extract, validate and convert invoices without writing Java, also as a Docker image with Ghostscript for the conversion of ordinary PDFs to PDF/A.
- **Version alignment** (`faktur4j-bom`): a BOM for all modules.

The libraries run on Java 8 and newer. `faktur4j-core`, `faktur4j-cii`, `faktur4j-ubl` and `faktur4j-json` have no runtime dependencies.

[Unreleased]: https://github.com/snaketech-tu/faktur4j/compare/v1.2.1...HEAD
[1.2.1]: https://github.com/snaketech-tu/faktur4j/compare/v1.2.0...v1.2.1
[1.2.0]: https://github.com/snaketech-tu/faktur4j/compare/v1.1.0...v1.2.0
[1.1.0]: https://github.com/snaketech-tu/faktur4j/compare/v1.0.0...v1.1.0
[1.0.0]: https://github.com/snaketech-tu/faktur4j/releases/tag/v1.0.0
