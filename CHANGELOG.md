# Changelog

All notable changes to faktur4j are listed here. The format follows [Keep a Changelog](https://keepachangelog.com/en/1.1.0/), and the versions follow [Semantic Versioning](https://semver.org/spec/v2.0.0.html): within one major version, the Java API, the JSON invoice format, the commands of the command line tool and the REST endpoints stay compatible.

## [Unreleased]

### Security

- The pdf.js worker of the browser checker started from the address of its script, so the Content Security Policy of the page did not hold inside it. It now starts from a blob: address, and the policy allows workers from blob: addresses only; it also allows images from the site only. [docs/browser-checker.md](docs/browser-checker.md) now says exactly what the policy guarantees and what it does not (navigation, framing), and which headers to add on your own server.
- `faktur4j serve` converts a PDF with Ghostscript only when it is started with the new option `--allow-convert` or with `FAKTUR4J_ALLOW_CONVERT=true`; a request with `"convert": true` is otherwise answered with 403 `convert-not-allowed`. Ghostscript reads what callers send, and crafted files have escaped its sandbox before. The Docker image still contains Ghostscript for the command line tool, but its server no longer converts unless the variable is set.
- **`faktur4j serve` needs a `Content-Type` that fits the endpoint** and answers others with 415 `unsupported-media-type`: `application/json` for `/v1/invoice/xml` and `/v1/invoice/pdf`; JSON, XML, PDF or `application/octet-stream` for the endpoints that read any invoice; PDF or `application/octet-stream` for `/v1/pdf/verify` ([docs/rest-api.md](docs/rest-api.md#endpoints)). The types that a web page can send without asking first, and a missing type, are refused, so that a page in a browser can no longer use a server on the same machine that has no token. Clients that sent no type, or `curl --data-binary` without `-H "Content-Type: ..."`, have to send one now.
- Ghostscript gets only the environment variables it needs, no longer the token of the server. It works in a directory of its own, is stopped when it writes more than four times the size of the PDF (at least 32 MB), and its messages no longer name that directory. A stopped Ghostscript is waited for before its files are deleted, and a temporary directory with characters outside ASCII no longer breaks the conversion.

### Added

- `InvoiceRenderer` renders in French for a French locale (`Locale.FRANCE`), with dates as `31/12/2026`. Without a locale, an invoice of a seller in France or Monaco is now rendered in French instead of English.
- The browser checker page has a description, a canonical address, link previews with their own image (Open Graph, Twitter), structured data (schema.org `WebApplication`) and, on faktur4j.snaketech.eu, `robots.txt` and `sitemap.xml`. Its header links to the GitHub repository, its footer to snake.tech, the source code and the issue tracker. The tab title follows the chosen language.
- `PdfAValidator.requirePart(int)` demands a part of PDF/A. Any valid PDF/A passed `PdfAValidator` before, PDF/A-1b and PDF/A-2b as well; with `requirePart(3)`, which ZUGFeRD and Factur-X need, such a file is not compliant and the first failure says which part it claims.
- `HybridPdfFacts.EmbeddedFile.withUnknownProperties` describes an embedded file whose relationship and MIME type cannot be seen, such as with pdf.js. `HybridPdfCheck` then reports the new warning HYB-13 (`HybridPdfCheck.PROPERTIES_NOT_CHECKED`) instead of passing HYB-09 to HYB-11.
- `PdfAValidator.maxFailures(int)`: the check stops after this many failed checks, 10,000 unless set (`PdfAValidator.DEFAULT_MAX_FAILURES`), and `PdfAReport.stoppedEarly()` tells whether it did.

### Changed

- `PdfAValidator` has veraPDF record one failed check per rule instead of up to 100, so a badly broken PDF no longer fills the memory with failures that are reported as one line each anyway.
- `PdfAValidator` registers veraPDF's foundry as veraPDF's process-wide default on its first check, not when the class is loaded, and leaves a default foundry that the application registered before in place.
- `BusinessRules.check(Invoice, Syntax)` now follows the CEN artefact of the syntax for `en16931()` and `xrechnung()` too, where the CII and UBL artefacts differ: with `Syntax.CII` a VAT breakdown of a category that nothing uses is refused (BR-x-01), rule 08 of the VAT categories uses the tolerances of CII, and BR-CO-17 accepts a difference of exactly 1; with `Syntax.UBL` BR-CO-15 requires the VAT total (BT-110). Without a syntax nothing changes. The Factur-X profiles accept a BR-CO-17 difference of exactly 1, as their Schematron does.

### Fixed

- `XmlIo.parse` kept an attribute in a namespace, such as `x:schemeID`, also under its local name, where the readers look up `schemeID`; an attribute of another namespace could so stand in for the real one. Such attributes are now found only by `XmlElement.attributeIn`.
- `create --render --verify-pdf` and `embed --verify-pdf` check the hybrid PDF as PDF/A-3, whatever part it claims. The command line tool and the REST server draw invoices in French too (`--language fr`, `language=fr`).
- The browser checker showed "Valid" for a PDF although it cannot check the relationship and MIME type of the embedded XML (HYB-09 to HYB-11): a PDF with a relationship that ZUGFeRD and Factur-X do not allow was valid there and not valid for `faktur4j validate`. It now reports the warning HYB-13 and shows such a PDF as "Valid as far as checked".
- The browser checker separated the embedded files by the character U+0000, so a file name holding it could pass for the end of one file and the start of another. Names and contents now go to the checks as two arrays.
- The browser checker kept a blob: address with the embedded XML of every report for as long as the page was open. It now makes one when the XML is saved and revokes it right after.
- The XML parser of the browser checker walked the document by recursion, so a deeply nested document could overflow the stack of the page before `XmlIo` refused it, and it took any element named `parsererror`, in any namespace, for an error of the browser's parser. It now walks without recursion and counts only the error element of the browser. It no longer depends on `XmlIo` asking for coalesced text, and has the StAX constants with the values of the JDK; `StaxShimTest` checks that it has every class, method and field of `javax.xml.stream` that the compiled modules use.
- `HybridPdfCheck` passed an embedded invoice that has no relationship (`AFRelationship`) or no MIME type. PDF/A-3 needs both: a missing relationship is now the error HYB-09, a missing MIME type the warning HYB-11.
- `Json.parse` refuses a number whose exponent does not fit into an `int` (`1e2147483648`) with an `InvoiceFormatException` instead of a `NumberFormatException`, and a number with an exponent beyond 1000, whose plain form would be huge. It takes only ASCII hexadecimal digits in a `\u` escape, and refuses a string with a lone UTF-16 surrogate, which was turned into `?` when the JSON was written as UTF-8. `Json.write` refuses such a string too (`InvoiceJsonWriter` with an `InvoiceFormatException`), and writes a `BigDecimal` with a scale beyond 100 with its exponent instead of expanding it.
- `Json.parse` reads at most `Json.MAX_VALUES` (1,000,000) values, so that a 32 MB array of small numbers can no longer take more than a gigabyte of memory, and stops when the thread is interrupted, as the REST server does when the processing timeout is reached.
- The JSON Schema of the invoice format (`docs/invoice.schema.json`) and the reader take the same documents: the schema allows `null` for every property that is not required, as the reader always did, a decimal string with a sign, white space or a trailing point (`"+1"`, `" 7 "`, `"1."`), and a format version with at most four minor digits; it gives dates a pattern, since many validators do not check the format `date`. The reader in turn refuses a `$schema` that is not a string, a format version with leading zeros (`"01.2"`), a date with a year of more than four digits or a sign, and a line subtype with white space around it, which the schema refused. `InvoiceJsonReader.fromValue` reads the number classes of the JDK (`Integer`, `Long`, `Double`, `BigInteger` and others) from a map that the caller made; it said "expected a number, got a number" before.
- `XmlIo.parse`, which the CII and UBL readers use, checks its limits before it keeps a text instead of after: the parser no longer joins the pieces of a text (`IS_COALESCING` is off), and a text over the limit is refused before it is added. Attributes count against `XmlIo.MAX_ELEMENTS`, and element and attribute names against `XmlIo.MAX_CHARACTERS`. The limits are tighter: 1,000,000 elements and attributes (was 2,000,000 elements) and 100 million characters (was 256 million), which still fits invoices of 20,000 lines and attachments of 70 MB. Reading stops when the thread is interrupted, as the REST server does when the processing timeout is reached.
- The model classes compute their hash code once and keep it, so that hashing an invoice no longer hashes all its lines and the content of its attachments again; `equals` tells objects with different known hash codes apart without comparing their values.
- XRechnung rules that disagreed with the KoSIT validator: BR-DE-22 compares the file names of attachments as they are, so `Anlage.pdf` next to `anlage.PDF` is no longer an error; the payment means code and the invoice type code are compared after removing surrounding white space, so a code such as `" 58 "` no longer skips BR-DE-19 and BR-DE-23 to 25 or gives a false BR-DE-17 warning; BR-DE-19 and BR-DE-20 check an IBAN as the official function does (no length per country, a small-letter country code is not an IBAN, tabs and line breaks are ignored); and BR-DE-18 no longer lets a structured part span a carriage return.
- EXTENDED: the VAT category code of a logistics service charge (BR-CL-17) and the VAT exemption reason codes of lines, document level allowances and charges and logistics service charges (BR-CL-22) are checked against their code lists, as the Factur-X Schematron does. Unknown codes there passed before.
- An identifier with an empty or blank value no longer identifies the seller (BR-CO-26) or the buyer of a reverse charge (BR-AE-02 to 04). The writers leave an empty identifier out, so the official validators refused such invoices while faktur4j accepted them.
- `CiiWriter` left elements in MINIMUM, BASIC WL and BASIC that the schema of the profile allows but its Schematron reports as not used in the given context: the address and VAT identifier of the buyer and the VAT total in the accounting currency in MINIMUM, the trading name of the buyer in BASIC WL and BASIC, the base amount and percentage of a line allowance or charge in BASIC, and others. They are left out now; a test derives the list from the official Schematron. The Factur-X tests now also fail on such reports, not only on failed assertions.
- `CiiReader` and `UblReader` tell the VAT total (BT-110) and the VAT total in the accounting currency (BT-111) apart by their currency, not by their order. A MINIMUM invoice with both, which has no `TaxCurrencyCode`, had its VAT total overwritten, and the subtotals of a UBL tax total in the accounting currency ended up in the VAT breakdown.
- The readers take a charge indicator of `1` or `0` as the XML Schema boolean it is; `CiiReader` read every `1` as an allowance. A charge indicator with another value, or none, is refused instead of being read as an allowance.
- A charge on the price of a line was read as a price discount (BT-147). `CiiReader` now reads only the net price (BT-146) of such a line, and adds up several price discounts; `UblReader` refuses a price charge, which the model cannot hold and PEPPOL-EN16931-R044 forbids.
- `CiiWriter` wrote a note with a subject code but no text, such as `#REG#` from UBL, without the `ram:Content` the schema requires; `CiiReader` keeps such a note.
- `UblWriter` wrote a tax total without a tax amount for an invoice with a VAT breakdown but no totals, and a VAT total of 0.00 for an invoice with neither a VAT total nor a breakdown. It now writes the sum of the breakdown, or no tax total.
- The readers ignore elements of other namespaces, such as UBL extensions, which could stand in for an element of the same local name.
- `InvoiceRenderer` refuses an invoice with a character its fonts have no glyph for, such as Chinese or the rupee sign, with an `InvoiceFormatException` that names the characters, where it drew a question mark before. `replaceMissingGlyphs(true)` keeps the question marks.
- `InvoiceRenderer` embeds a JPEG logo as the JPEG it is, instead of decoding it and embedding its pixels without loss, which made a photograph many times larger.
- `VisibleContentCheck` checks the sign and the currency of the totals: a negative amount has to be shown with a minus or in brackets and a positive one without (a credit note may show either), and an amount right next to another currency, such as `100,00 USD` in an invoice in euros, or a whole amount next to it, such as `70 CHF`, no longer counts. A date with the month first counts only with slashes, so `04.05.2026` is no longer taken for 5 April 2026.
- `HybridPdfInspector` leaves out text that cannot be seen: invisible text (rendering mode 3 or 7, as the OCR layer of a scan has it), text smaller than 2 points and text outside the page. A PDF could pass the visible content check with such text before. A scan with an OCR layer now gives VIS-00.
- `VisibleContentCheck` no longer reports a name that differs only in `ß` and `SS` (`WEISS GMBH`, `Weiß GmbH`), takes the trading name for the name of the seller (VIS-03) and of the buyer (VIS-04), takes the seller's tax number where the XML also has its VAT identifier (VIS-05, German invoices have to show one of them), finds a German tax number in its regional and its 13-digit form, and knows the month names of Italian, Spanish, Dutch and Portuguese.
- The line table of the rendered invoice fits its columns to what they hold. A line identifier longer than 10 mm, a large quantity, price or amount or a long unit ran into the next column before.
- The rendered invoice shows the terms it left out: the subject code of a note (BT-21), the base amount of an allowance or charge without a percentage, the VAT exemption reason of a document allowance or charge, a logistics service charge and a line, the type code of an item attribute, the codes of a line note, the type of a third party payment, the MIME type of an attachment, the payment means code next to its text, a document type code it has no name for, and the VAT total (BT-110) where it differs from the one VAT breakdown. A seller name too long for the letterhead is set smaller and then shortened with "...", like the trading name and the return address, where they were cut without a sign before.
- `HybridPdfWriter` gives the attachments of a PDF/A-2 input what PDF/A-3 asks of every embedded file: a relationship (`Unspecified`), a place among the associated files of the document, and a MIME type and file name where they are missing. The result failed veraPDF before (ISO 19005-3, 6.8). Its Javadoc and the README say which differences between PDF/A-1 and PDF/A-3 it cannot repair.
- `HybridPdfWriter` removes the `bytes` and `encoding` attributes from the `xpacket` header of the XMP metadata, which PDF/A-1 allows and PDF/A-3 forbids, and it also replaces a Factur-X or ZUGFeRD extension schema written in the short attribute form of RDF, which it left as a second schema before.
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
