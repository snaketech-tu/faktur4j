# Changelog

All notable changes to faktur4j are listed here. The format follows [Keep a Changelog](https://keepachangelog.com/en/1.1.0/), and the versions follow [Semantic Versioning](https://semver.org/spec/v2.0.0.html): within one major version, the Java API, the JSON invoice format, the commands of the command line tool and the REST endpoints stay compatible.

## [Unreleased]

### Added

- **Browser checker** (`faktur4j-web`): a static web page that checks ZUGFeRD and Factur-X invoices entirely in the browser. The faktur4j checks are compiled to JavaScript with TeaVM and pdf.js reads the PDF; the page sends nothing anywhere, which its security policy enforces. It comes as `faktur4j-checker-<version>.zip` with each release.
- **Hybrid PDF check** (`faktur4j-pdf`, package `eu.snaketech.faktur4j.pdf.check`): `HybridPdfCheck` checks how the XML is embedded (file name, Factur-X metadata, PDF/A-3, profile, relationship, MIME type), the business rules of the XML, and with `VisibleContentCheck` whether the visible PDF shows the same invoice number, dates, parties, VAT identifier, totals and IBAN as the XML. `HybridPdfInspector` collects what the check needs from a PDF.
- `XmlElement.attributeIn(namespace, localName)` (`faktur4j-core`) returns an attribute that was read with a namespace, so that attributes with the same local name in different namespaces are told apart.

### Changed

- `faktur4j validate` and `POST /v1/invoice/validate` check a hybrid PDF as a whole with `HybridPdfCheck`. A hybrid PDF whose visible part does not match its XML, or whose XML is not embedded as ZUGFeRD and Factur-X ask, is now reported as not valid. A PDF without an embedded invoice gives exit code 1 with the rule HYB-01 instead of exit code 3.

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

[Unreleased]: https://github.com/snaketech-tu/faktur4j/compare/v1.0.0...HEAD
[1.0.0]: https://github.com/snaketech-tu/faktur4j/releases/tag/v1.0.0
