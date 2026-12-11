# Error codes

Every problem faktur4j finds in an invoice is reported as an issue with four parts: the rule, its severity, the place in the invoice and a message.

```text
[BR-CO-15] BG-22/BT-112: The invoice total amount with VAT ...
[VIS-11] BT-9: (warning) The payment due date 2026-12-31 ...
```

- **Rule**: an identifier from the list below, such as `BR-CO-15`. Most are the identifiers of the official rules, so the specifications and other validators use the same names.
- **Severity**: an error makes the invoice invalid; a warning leaves it valid but points at something that looks wrong.
- **Place**: the business group and term of EN 16931 (`BG-22/BT-112`), a part of the PDF (`XMP/fx:DocumentType`) or the name of the embedded file.
- **Message**: what is wrong, in English, with the values found.

In Java an issue is an `Issue` (`ruleId()`, `severity()`, `path()`, `message()`). The command line tool with `--json`, the REST server and the browser checker give the same four parts as `rule`, `severity`, `path` and `message`.

This page is checked by `ErrorCodesDocTest`: the tables of rules come from the code and the rule cases, so a rule that is added, removed or reworded fails the build until this page is regenerated.

## Overview

| Codes | What they check | Reported by |
|---|---|---|
| [BR-01 to BR-65](#core-rules-br) | The core rules of EN 16931 | `BusinessRules`, the command line tool, the REST server, the browser checker |
| [BR-CO](#conditions-br-co) | Conditions and calculations of EN 16931 | the same |
| [BR-CL](#code-lists-br-cl) | Codes from the code lists of EN 16931 | the same |
| [BR-S, Z, E, AE, IC, G, O, IP, IG, AF, AG, B](#vat-categories) | The rules of each VAT category | the same |
| [BR-FXEXT](#factur-x-extended-br-fxext) | The profile EXTENDED of Factur-X and ZUGFeRD | the same, for EXTENDED |
| [BR-DE, BR-TMP](#xrechnung-br-de-br-tmp) | XRechnung | the same, for XRechnung |
| [PEPPOL-EN16931](#peppol-peppol-en16931) | The Peppol rules that the XRechnung Schematron includes | the same, for XRechnung |
| [BR-DEX](#xrechnung-extension-br-dex) | The XRechnung extension | the same, for XRechnung extension invoices |
| [BR-DE-CVD, BR-TMP-CVD](#xrechnung-clean-vehicles-br-de-cvd) | XRechnung for clean vehicles | the same, for such invoices |
| [PROFILE-01](#profile-01) | Terms that only EXTENDED has | `BusinessRules` (a rule of faktur4j) |
| [HYB-01 to HYB-13](#hyb-01-to-hyb-13-the-embedded-invoice) | How the XML is embedded in a hybrid PDF | `HybridPdfCheck`: `faktur4j validate` of a PDF, `POST /v1/invoice/validate`, the browser checker |
| [VIS-00 to VIS-13](#vis-00-to-vis-13-the-visible-invoice) | Whether the visible PDF shows the invoice the XML holds | `VisibleContentCheck`, through `HybridPdfCheck` as above |
| [PDF/A rules](#pdfa) | Whether a PDF is valid PDF/A | `PdfAValidator` (veraPDF): `faktur4j verify-pdf`, `POST /v1/pdf/verify` |
| [Exit codes](cli.md#exit-codes) | How the command line tool ends | `faktur4j` |
| [Error codes of the REST server](rest-api.md#errors) | Why a request failed, such as `invalid-invoice` or `not-pdfa` | the REST server |

Which rule sets check which rules, which official artefacts have each rule and how each rule is tested is in [business-rules.md](business-rules.md). Some official rules are never reported, because the model or the writers cannot break them: the decimal rules BR-DEC, for example, are kept by `Amount` and the other value types, which hold no more decimals than the rules allow. business-rules.md lists them as "Model" or "Writer".

## Rules of faktur4j

These rules are faktur4j's own. The official artefacts have nothing like them, because they check the XML only.

### PROFILE-01

The invoice uses terms that only the profile EXTENDED has, such as sub-lines or logistics service charges. It is an error for the other Factur-X profiles, whose schemas refuse such terms, and a warning for XRechnung, where `CiiWriter` and `UblWriter` leave the terms out. An XRechnung extension invoice may have parent lines: in UBL they are its sub invoice lines, which are not reported, and in CII they get the official warning BR-DEX-15 instead.

### HYB-01 to HYB-13: the embedded invoice

`HybridPdfCheck` checks how the XML is embedded in a hybrid PDF and how the metadata describes it. It does not check PDF/A itself; see [PDF/A](#pdfa).

The browser checker reads the PDF with pdf.js, which does not show the relationship (`AFRelationship`) and the MIME type of an embedded file. It cannot check HYB-09 to HYB-11, and reports the warning HYB-13 instead, so that a PDF it finds valid is shown as "valid as far as checked", not as plainly valid. The command line tool and the REST server check HYB-01 to HYB-12 and never report HYB-13.

<!-- BEGIN GENERATED: hyb -->
| Rule | Checks | Severity | Browser checker |
|---|---|---|---|
| HYB-01 | An embedded file is named factur-x.xml, xrechnung.xml or zugferd-invoice.xml | error | checked |
| HYB-02 | That file has content and is a Cross Industry Invoice that can be read | error | checked |
| HYB-03 | The PDF has readable XMP metadata | error | checked |
| HYB-04 | The metadata declares PDF/A-3 | error | checked |
| HYB-05 | The metadata has the Factur-X properties DocumentFileName, DocumentType, Version and ConformanceLevel | error | checked |
| HYB-06 | DocumentFileName is the name of the embedded file | error | checked |
| HYB-07 | DocumentType is INVOICE | error | checked |
| HYB-08 | ConformanceLevel is the profile that the XML names; an XRechnung may be declared as EN 16931, as `HybridPdfWriter` allows | error | checked |
| HYB-09 | The file has a relationship (`AFRelationship`), and it is Data, Source or Alternative | error | not checked, HYB-13 says so |
| HYB-10 | The relationship is the one the profile asks for: Data for MINIMUM and BASIC WL, Alternative for the others (France also allows Data and Source there) | warning | not checked, HYB-13 says so |
| HYB-11 | The file has a MIME type, and it is text/xml, as Factur-X 1.09 asks | warning | not checked, HYB-13 says so |
| HYB-12 | The file has the name of its profile: xrechnung.xml for XRECHNUNG, factur-x.xml for the others and for an XRechnung declared as EN 16931 | warning | checked |
| HYB-13 | The relationship and the MIME type of the file could be seen, so that HYB-09 to HYB-11 were checked; where they cannot be seen, as in the browser checker, the check says so instead of passing them | warning | reported |
<!-- END GENERATED: hyb -->

### VIS-00 to VIS-13: the visible invoice

`VisibleContentCheck` compares the text of the visible PDF with the XML: a value the XML has that the pages do not show, or show with another value, is reported. Amounts and dates are recognised in the usual ways of writing them (`1.234,56`, `1,234.56`, `05.12.2026`, `5. Dezember 2026`, `December 5, 2026`, `5 de diciembre de 2026` and more, with the month names of German, English, French, Italian, Spanish, Dutch and Portuguese). A date with the month first counts only with slashes (`12/05/2026`). An amount has to be shown with its sign (`-100,00`, `(100,00)` or `100,00-` for a negative one; a credit note may show either sign), and an amount right next to another currency than the invoice's does not count. Amounts of zero are not looked up. A name counts if the party's name or its trading name is shown, the seller's VAT identifier or its tax number, a German tax number in its regional or its 13-digit form. A whole amount found only as a bare number such as `70`, which may as well be a quantity or a year, gives a warning instead of an error. A PDF without text, such as a scan, gives only the warning VIS-00, and the check is valid; treat VIS-00 as a failure where the visible PDF has to be proven to match.

`HybridPdfInspector` hands the check only the text a reader can see: invisible text (rendering mode 3 or 7, such as the OCR layer of a scan), text smaller than 2 points and text outside the page are left out. Text hidden behind an image or drawn in the colour of the background still counts; finding it would need the page rendered.

All of these are checked by the command line tool, the REST server and the browser checker.

<!-- BEGIN GENERATED: vis -->
| Rule | Checks | Severity |
|---|---|---|
| VIS-00 | The visible document has text at all | warning |
| VIS-01 | BT-1 invoice number | error |
| VIS-02 | BT-2 issue date | error |
| VIS-03 | BT-27 seller name, or else BT-28 seller trading name | error |
| VIS-04 | BT-44 buyer name, or else BT-45 buyer trading name | error |
| VIS-05 | BT-31 seller VAT identifier or BT-32 seller tax registration | error |
| VIS-06 | BT-109 total without VAT | error |
| VIS-07 | BT-110 total VAT | error |
| VIS-08 | BT-112 total with VAT | error |
| VIS-09 | BT-115 amount due for payment | error |
| VIS-10 | BT-84 IBAN or account of each credit transfer | error |
| VIS-11 | BT-9 payment due date | warning |
| VIS-12 | BT-117 VAT amount of each VAT rate, if there is more than one | warning |
| VIS-13 | BT-48 buyer VAT identifier | warning |
<!-- END GENERATED: vis -->

### PDF/A

`faktur4j verify-pdf`, `POST /v1/pdf/verify` and `PdfAValidator` check a PDF against PDF/A with veraPDF. A broken rule is named by the clause of ISO 19005 and the number of the test, as veraPDF reports it, for example `Clause 6.2.11.4.1, test 1: ...`. The [validation rules of veraPDF](https://docs.verapdf.org/validation/) explain each one.

## Business rules

The rules of the official artefacts of EN 16931, XRechnung and Factur-X, as faktur4j reports them. The message is the one faktur4j gives for the invoice of the test that breaks the rule, so its values are examples. Where the severity differs between rule sets, both are given.

<!-- BEGIN GENERATED: rules -->
### Core rules (BR)

| Rule | Severity | Place | Message |
|---|---|---|---|
| BR-01 | error | BG-2/BT-24 | An invoice must have a specification identifier. |
| BR-02 | error | BT-1 | An invoice must have an invoice number. |
| BR-03 | error | BT-2 | An invoice must have an issue date. |
| BR-04 | error | BT-3 | An invoice must have an invoice type code. |
| BR-05 | error | BT-5 | An invoice must have an invoice currency code. |
| BR-06 | error | BG-4/BT-27 | An invoice must contain the seller name. |
| BR-07 | error | BG-7/BT-44 | An invoice must contain the buyer name. |
| BR-08 | error | BG-4/BG-5 | An invoice must contain the seller postal address. |
| BR-09 | error | BG-4/BG-5/BT-40 | The seller postal address must contain a country code. |
| BR-10 | error | BG-7/BG-8 | An invoice must contain the buyer postal address. |
| BR-11 | error | BG-7/BG-8/BT-55 | The buyer postal address must contain a country code. |
| BR-12 | error | BG-22/BT-106 | An invoice must have the sum of the line net amounts. |
| BR-13 | error | BG-22/BT-109 | An invoice must have the total amount without VAT. |
| BR-14 | error | BG-22/BT-112 | An invoice must have the total amount with VAT. |
| BR-15 | error | BG-22/BT-115 | An invoice must have the amount due for payment. |
| BR-16 | error | BG-25 | An invoice must have at least one line. |
| BR-17 | error | BG-10/BT-59 | A payee is only given when it is not the seller: it must have a name, and its name, identifier and legal registration identifier must differ from the seller's. |
| BR-18 | error | BG-11/BT-62 | A seller tax representative must have a name. |
| BR-19 | error | BG-11/BG-12 | A seller tax representative must have a postal address. |
| BR-20 | error | BG-11/BG-12/BT-69 | The seller tax representative postal address must contain a country code. |
| BR-21 | error | BG-25[1]/BT-126 | An invoice line must have an identifier. |
| BR-22 | error | BG-25[1]/BT-129 | An invoice line must have an invoiced quantity. |
| BR-23 | error | BG-25[1]/BT-130 | An invoice line must have a unit of measure code. |
| BR-24 | error | BG-25[1]/BT-131 | An invoice line must have a net amount. |
| BR-25 | error | BG-25[1]/BG-31/BT-153 | An invoice line must have an item name. |
| BR-26 | error | BG-25[1]/BG-29/BT-146 | An invoice line must have an item net price. |
| BR-29 | error | BG-13/BG-14/BT-74 | The end date of a period must not be before its start date (BT-73). |
| BR-30 | error | BG-25[1]/BG-26/BT-135 | The end date of a period must not be before its start date (BT-134). |
| BR-31 | error | BG-20[1]/BT-92 | A document level allowance must have an amount. |
| BR-32 | error | BG-20[1]/BT-95 | A document level allowance must have a VAT category code. |
| BR-33 | error | BG-20[1]/BT-97 | A document level allowance must have a reason, a reason code or both. |
| BR-36 | error | BG-21[1]/BT-99 | A document level charge must have an amount. |
| BR-37 | error | BG-21[1]/BT-102 | A document level charge must have a VAT category code. |
| BR-38 | error | BG-21[1]/BT-104 | A document level charge must have a reason, a reason code or both. |
| BR-41 | error | BG-25[1]/BG-27[1]/BT-136 | An invoice line allowance must have an amount. |
| BR-42 | error | BG-25[1]/BG-27[1]/BT-139 | An invoice line allowance must have a reason, a reason code or both. |
| BR-43 | error | BG-25[1]/BG-28[1]/BT-141 | An invoice line charge must have an amount. |
| BR-44 | error | BG-25[1]/BG-28[1]/BT-144 | An invoice line charge must have a reason, a reason code or both. |
| BR-45 | error | BG-23[1]/BT-116 | A VAT breakdown must have a taxable amount. |
| BR-46 | error | BG-23[1]/BT-117 | A VAT breakdown must have a tax amount. |
| BR-47 | error | BG-23[1]/BT-118 | A VAT breakdown must have a VAT category code. |
| BR-48 | error | BG-23[1]/BT-119 | A VAT breakdown must have a VAT rate, unless the invoice is not subject to VAT. |
| BR-49 | error | BG-16/BT-81 | Payment instructions must have a payment means type code. |
| BR-50 | error | BG-16/BG-17[1]/BT-84 | A credit transfer must have a payment account identifier. |
| BR-51 | error | BG-16/BG-18/BT-87 | The payment card number must not be given in full: at most the first six and the last four digits may be shown, so it has at most 10 characters. |
| BR-52 | error | BG-24[2]/BT-122 | An additional supporting document must have a reference. |
| BR-53 | error | BG-22/BT-111 | An invoice with a VAT accounting currency must give the total VAT amount in that currency. |
| BR-54 | error | BG-25[1]/BG-31/BG-32[1] | An item attribute must have a name and a value. |
| BR-55 | error | BG-3[1]/BT-25 | A preceding invoice reference must name the preceding invoice. |
| BR-56 | error | BG-11/BT-63 | A seller tax representative must have a VAT identifier. |
| BR-57 | error | BG-13/BG-15/BT-80 | The deliver to address must contain a country code. |
| BR-61 | error | BG-16/BG-17/BT-84 | Payment by credit transfer needs the payment account identifier. |
| BR-62 | error | BG-4/BT-34-1 | The seller electronic address must have a scheme identifier. |
| BR-63 | error | BG-7/BT-49-1 | The buyer electronic address must have a scheme identifier. |
| BR-64 | error | BG-25[1]/BG-31/BT-157-1 | The item standard identifier must have a scheme identifier. |
| BR-65 | error | BG-25[1]/BG-31/BT-158[1]-1 | An item classification identifier must have a scheme identifier. |

### Conditions (BR-CO)

| Rule | Severity | Place | Message |
|---|---|---|---|
| BR-CO-03 | error | BT-7 | The VAT point date and the VAT point date code must not both be given. |
| BR-CO-04 | error | BG-25[1]/BG-30/BT-151 | An invoice line must have an invoiced item VAT category code. |
| BR-CO-09 | error | BG-4/BT-31 | The seller VAT identifier must start with the country code of the issuing country (ISO 3166-1 alpha-2, or EL for Greece), not '12'. |
| BR-CO-10 | error | BG-22/BT-106 | The amount 529.21 must equal the sum of the line net amounts (BT-131), which is 528.21. |
| BR-CO-11 | error | BG-22/BT-107 | The amount 11.00 must equal the sum of the document level allowances (BT-92), which is 10.00. |
| BR-CO-12 | error | BG-22/BT-108 | The amount 16.50 must equal the sum of the document level charges (BT-99), which is 15.50. |
| BR-CO-13 | error | BG-22/BT-109 | The amount 534.71 must equal BT-106 minus BT-107 plus BT-108, which is 533.71. |
| BR-CO-14 | error | BG-22/BT-110 | The amount 97.22 must equal the sum of the VAT category tax amounts (BT-117), which is 96.22. |
| BR-CO-15 | error | BG-22/BT-112 | The amount 630.93 must equal BT-109 plus BT-110, which is 629.93. |
| BR-CO-16 | error | BG-22/BT-115 | The amount 630.93 must equal BT-112 minus BT-113 plus BT-114, which is 629.93. |
| BR-CO-17 | error | BG-23[1]/BT-117 | The tax amount 98.20 must equal the taxable amount times the rate, rounded to two decimals: 93.20. |
| BR-CO-18 | error | BG-23 | An invoice must have at least one VAT breakdown. |
| BR-CO-19 | error | BG-13/BG-14 | A period must have a start date, an end date or both. |
| BR-CO-20 | error | BG-25[1]/BG-26 | A period must have a start date, an end date or both. |
| BR-CO-21 | error | BG-20[1]/BT-97 | A document level allowance must have a reason, a reason code or both. |
| BR-CO-22 | error | BG-21[1]/BT-104 | A document level charge must have a reason, a reason code or both. |
| BR-CO-23 | error | BG-25[1]/BG-27[1]/BT-139 | An invoice line allowance must have a reason, a reason code or both. |
| BR-CO-24 | error | BG-25[1]/BG-28[1]/BT-144 | An invoice line charge must have a reason, a reason code or both. |
| BR-CO-25 | error | BT-9 | An invoice with an amount due for payment above zero must have a payment due date (BT-9) or payment terms (BT-20). |
| BR-CO-26 | error | BG-4/BT-31 | The seller must be identified by a seller identifier, a legal registration identifier or a VAT identifier, so that the buyer can recognise them. |

### Code lists (BR-CL)

| Rule | Severity | Place | Message |
|---|---|---|---|
| BR-CL-01 | error | BT-3 | The invoice type code '999' is not in the code list UNTDID 1001 as EN16931 allows it. |
| BR-CL-04 | error | BT-5 | The invoice currency code 'ABC' is not in the code list ISO 4217 as EN16931 allows it. |
| BR-CL-05 | error | BT-6 | The VAT accounting currency code 'ABC' is not in the code list ISO 4217 as EN16931 allows it. |
| BR-CL-07 | error | BT-18-1 | The scheme of the invoiced object identifier '9Q9' is not in the code list UNTDID 1153 as EN16931 allows it. |
| BR-CL-08 | error | BG-1[1]/BT-21 | The invoice note subject code '9Q9' is not in the code list UNTDID 4451 as EN16931 allows it. |
| BR-CL-10 | error | BG-10/BT-60-1 | The scheme of the payee identifier 'X999' is not in the code list ISO 6523 ICD as EN16931 allows it. |
| BR-CL-11 | error | BG-4/BT-30-1 | The scheme of the seller legal registration identifier 'X999' is not in the code list ISO 6523 ICD as EN16931 allows it. |
| BR-CL-13 | error | BG-25[1]/BG-31/BT-158[1]-1 | The scheme of the item classification identifier 'X9' is not in the code list UNTDID 7143 as EN16931 allows it. |
| BR-CL-14 | error | BG-4/BG-5/BT-40 | The seller country code 'QQ' is not in the code list ISO 3166-1 as EN16931 allows it. |
| BR-CL-15 | error | BG-25[1]/BG-31/BT-159 | The item country of origin 'QQ' is not in the code list ISO 3166-1 as EN16931 allows it. |
| BR-CL-16 | error | BG-16/BT-81 | The payment means type code '999' is not in the code list UNTDID 4461 as EN16931 allows it. |
| BR-CL-17 | error | BG-20[1]/BT-95 | The VAT category code 'XX' is not in the code list UNTDID 5305 as EN16931 allows it. |
| BR-CL-18 | error | BG-25[1]/BG-30/BT-151 | The VAT category code 'XX' is not in the code list UNTDID 5305 as EN16931 allows it. |
| BR-CL-19 | error | BG-20[1]/BT-98 | The document level allowance reason code '999' is not in the code list UNTDID 5189 as EN16931 allows it. |
| BR-CL-20 | error | BG-21[1]/BT-105 | The document level charge reason code '999' is not in the code list UNTDID 7161 as EN16931 allows it. |
| BR-CL-21 | error for EN16931, warning for XRechnung | BG-25[1]/BG-31/BT-157-1 | The scheme of the item standard identifier 'X999' is not in the code list ISO 6523 ICD as EN16931 allows it. |
| BR-CL-22 | error | BG-23[1]/BT-121 | The VAT exemption reason code 'VATEX-QQ' is not in the code list VATEX as EN16931 allows it. |
| BR-CL-23 | error for EN16931, warning for XRechnung | BG-25[1]/BT-130 | The invoiced quantity unit of measure 'Q9Q' is in neither UN/ECE Recommendation 20 nor Recommendation 21 as EN16931 allows them. |
| BR-CL-24 | error | BG-24[1]/BT-125-1 | The MIME code 'application/x-unknown' is not allowed for an attached document. |
| BR-CL-25 | error | BG-4/BT-34-1 | The scheme of the seller electronic address 'X999' is not in the code list EAS as EN16931 allows it. |
| BR-CL-26 | error | BG-13/BT-71-1 | The scheme of the deliver to location identifier 'X999' is not in the code list ISO 6523 ICD as EN16931 allows it. |

### VAT categories

| Rule | Severity | Place | Message |
|---|---|---|---|
| BR-AE-01 | error | BG-23 | The invoice uses the VAT category 'reverse charge' (AE), so the VAT breakdown must contain it exactly once, not 0 times. |
| BR-AE-02 | error | BG-7/BT-48 | An invoice with an invoice line of the category 'reverse charge' must give the seller VAT identifier (BT-31), the seller tax registration identifier (BT-32) or the seller tax representative VAT identifier (BT-63), and the buyer VAT identifier (BT-48) or the buyer legal registration identifier (BT-47). |
| BR-AE-03 | error | BG-7/BT-48 | An invoice with a document level allowance of the category 'reverse charge' must give the seller VAT identifier (BT-31), the seller tax registration identifier (BT-32) or the seller tax representative VAT identifier (BT-63), and the buyer VAT identifier (BT-48) or the buyer legal registration identifier (BT-47). |
| BR-AE-04 | error | BG-7/BT-48 | An invoice with a document level charge of the category 'reverse charge' must give the seller VAT identifier (BT-31), the seller tax registration identifier (BT-32) or the seller tax representative VAT identifier (BT-63), and the buyer VAT identifier (BT-48) or the buyer legal registration identifier (BT-47). |
| BR-AE-05 | error | BG-25[1]/BG-30/BT-152 | The VAT rate of a line of the category 'reverse charge' must be zero. |
| BR-AE-06 | error | BG-20[1]/BT-96 | The VAT rate of a document level allowance of the category 'reverse charge' must be zero. |
| BR-AE-07 | error | BG-21[1]/BT-103 | The VAT rate of a document level charge of the category 'reverse charge' must be zero. |
| BR-AE-08 | error | BG-23[1]/BT-116 | The taxable amount 103.00 of the category 'reverse charge' must equal the line net amounts plus charges minus allowances of this category, which is 98.00. |
| BR-AE-09 | error | BG-23[1]/BT-117 | The tax amount of the category 'reverse charge' must be zero. |
| BR-AE-10 | error | BG-23[1]/BT-120 | A VAT breakdown of the category 'reverse charge' must have an exemption reason text or code. |
| BR-AF-01 | error | BG-23 | The invoice uses the VAT category 'IGIC (Canary Islands)' (L), so the VAT breakdown must contain it. |
| BR-AF-02 | error | BG-4/BT-31 | An invoice with an invoice line of the category 'IGIC (Canary Islands)' must give the seller VAT identifier (BT-31), the seller tax registration identifier (BT-32) or the seller tax representative VAT identifier (BT-63). |
| BR-AF-03 | error | BG-4/BT-31 | An invoice with a document level allowance of the category 'IGIC (Canary Islands)' must give the seller VAT identifier (BT-31), the seller tax registration identifier (BT-32) or the seller tax representative VAT identifier (BT-63). |
| BR-AF-04 | error | BG-4/BT-31 | An invoice with a document level charge of the category 'IGIC (Canary Islands)' must give the seller VAT identifier (BT-31), the seller tax registration identifier (BT-32) or the seller tax representative VAT identifier (BT-63). |
| BR-AF-05 | error | BG-25[1]/BG-30/BT-152 | The VAT rate of a line of the category 'IGIC (Canary Islands)' must be greater than zero. |
| BR-AF-06 | error | BG-20[1]/BT-96 | The VAT rate of a document level allowance of the category 'IGIC (Canary Islands)' must be given (zero or more). |
| BR-AF-07 | error | BG-21[1]/BT-103 | The VAT rate of a document level charge of the category 'IGIC (Canary Islands)' must be given (zero or more). |
| BR-AF-08 | error | BG-23[1]/BT-116 | The taxable amount 103.00 of the category 'IGIC (Canary Islands)' must equal the line net amounts plus charges minus allowances with the rate 7%, which is 98.00. |
| BR-AF-09 | error | BG-23[1]/BT-117 | The tax amount 11.86 of the category 'IGIC (Canary Islands)' must equal the taxable amount times the rate, 6.86. |
| BR-AF-10 | error | BG-23[1]/BT-120 | A VAT breakdown of the category 'IGIC (Canary Islands)' must not have an exemption reason text or code. |
| BR-AG-01 | error | BG-23 | The invoice uses the VAT category 'IPSI (Ceuta and Melilla)' (M), so the VAT breakdown must contain it. |
| BR-AG-02 | error | BG-4/BT-31 | An invoice with an invoice line of the category 'IPSI (Ceuta and Melilla)' must give the seller VAT identifier (BT-31), the seller tax registration identifier (BT-32) or the seller tax representative VAT identifier (BT-63). |
| BR-AG-03 | error | BG-4/BT-31 | An invoice with a document level allowance of the category 'IPSI (Ceuta and Melilla)' must give the seller VAT identifier (BT-31), the seller tax registration identifier (BT-32) or the seller tax representative VAT identifier (BT-63). |
| BR-AG-04 | error | BG-4/BT-31 | An invoice with a document level charge of the category 'IPSI (Ceuta and Melilla)' must give the seller VAT identifier (BT-31), the seller tax registration identifier (BT-32) or the seller tax representative VAT identifier (BT-63). |
| BR-AG-05 | error | BG-25[1]/BG-30/BT-152 | The VAT rate of a line of the category 'IPSI (Ceuta and Melilla)' must be given (zero or more). |
| BR-AG-06 | error | BG-20[1]/BT-96 | The VAT rate of a document level allowance of the category 'IPSI (Ceuta and Melilla)' must be given (zero or more). |
| BR-AG-07 | error | BG-21[1]/BT-103 | The VAT rate of a document level charge of the category 'IPSI (Ceuta and Melilla)' must be given (zero or more). |
| BR-AG-08 | error | BG-23[1]/BT-116 | The taxable amount 103.00 of the category 'IPSI (Ceuta and Melilla)' must equal the line net amounts plus charges minus allowances with the rate 4%, which is 98.00. |
| BR-AG-09 | error | BG-23[1]/BT-117 | The tax amount 8.92 of the category 'IPSI (Ceuta and Melilla)' must equal the taxable amount times the rate, 3.92. |
| BR-AG-10 | error | BG-23[1]/BT-120 | A VAT breakdown of the category 'IPSI (Ceuta and Melilla)' must not have an exemption reason text or code. |
| BR-B-01 | error | BG-5/BT-40 | An invoice with the VAT category split payment (B) must be a domestic Italian invoice, but it has an address in 'DE'. |
| BR-B-02 | error | BG-23/BT-118 | An invoice with the VAT category split payment (B) must not use the category standard rate (S) as well. |
| BR-E-01 | error | BG-23 | The invoice uses the VAT category 'exempt from VAT' (E), so the VAT breakdown must contain it exactly once, not 0 times. |
| BR-E-02 | error | BG-4/BT-31 | An invoice with an invoice line of the category 'exempt from VAT' must give the seller VAT identifier (BT-31), the seller tax registration identifier (BT-32) or the seller tax representative VAT identifier (BT-63). |
| BR-E-03 | error | BG-4/BT-31 | An invoice with a document level allowance of the category 'exempt from VAT' must give the seller VAT identifier (BT-31), the seller tax registration identifier (BT-32) or the seller tax representative VAT identifier (BT-63). |
| BR-E-04 | error | BG-4/BT-31 | An invoice with a document level charge of the category 'exempt from VAT' must give the seller VAT identifier (BT-31), the seller tax registration identifier (BT-32) or the seller tax representative VAT identifier (BT-63). |
| BR-E-05 | error | BG-25[1]/BG-30/BT-152 | The VAT rate of a line of the category 'exempt from VAT' must be zero. |
| BR-E-06 | error | BG-20[1]/BT-96 | The VAT rate of a document level allowance of the category 'exempt from VAT' must be zero. |
| BR-E-07 | error | BG-21[1]/BT-103 | The VAT rate of a document level charge of the category 'exempt from VAT' must be zero. |
| BR-E-08 | error | BG-23[1]/BT-116 | The taxable amount 103.00 of the category 'exempt from VAT' must equal the line net amounts plus charges minus allowances of this category, which is 98.00. |
| BR-E-09 | error | BG-23[1]/BT-117 | The tax amount of the category 'exempt from VAT' must be zero. |
| BR-E-10 | error | BG-23[1]/BT-120 | A VAT breakdown of the category 'exempt from VAT' must have an exemption reason text or code. |
| BR-G-01 | error | BG-23 | The invoice uses the VAT category 'export outside the EU' (G), so the VAT breakdown must contain it exactly once, not 0 times. |
| BR-G-02 | error | BG-4/BT-31 | An invoice with an invoice line of the category 'export outside the EU' must give the seller VAT identifier (BT-31) or the seller tax representative VAT identifier (BT-63). |
| BR-G-03 | error | BG-4/BT-31 | An invoice with a document level allowance of the category 'export outside the EU' must give the seller VAT identifier (BT-31) or the seller tax representative VAT identifier (BT-63). |
| BR-G-04 | error | BG-4/BT-31 | An invoice with a document level charge of the category 'export outside the EU' must give the seller VAT identifier (BT-31) or the seller tax representative VAT identifier (BT-63). |
| BR-G-05 | error | BG-25[1]/BG-30/BT-152 | The VAT rate of a line of the category 'export outside the EU' must be zero. |
| BR-G-06 | error | BG-20[1]/BT-96 | The VAT rate of a document level allowance of the category 'export outside the EU' must be zero. |
| BR-G-07 | error | BG-21[1]/BT-103 | The VAT rate of a document level charge of the category 'export outside the EU' must be zero. |
| BR-G-08 | error | BG-23[1]/BT-116 | The taxable amount 103.00 of the category 'export outside the EU' must equal the line net amounts plus charges minus allowances of this category, which is 98.00. |
| BR-G-09 | error | BG-23[1]/BT-117 | The tax amount of the category 'export outside the EU' must be zero. |
| BR-G-10 | error | BG-23[1]/BT-120 | A VAT breakdown of the category 'export outside the EU' must have an exemption reason text or code. |
| BR-IC-01 | error | BG-23 | The invoice uses the VAT category 'intra-community supply' (K), so the VAT breakdown must contain it exactly once, not 0 times. |
| BR-IC-02 | error | BG-7/BT-48 | An invoice with an invoice line of the category 'intra-community supply' must give the seller VAT identifier (BT-31) or the seller tax representative VAT identifier (BT-63), and the buyer VAT identifier (BT-48). |
| BR-IC-03 | error | BG-7/BT-48 | An invoice with a document level allowance of the category 'intra-community supply' must give the seller VAT identifier (BT-31) or the seller tax representative VAT identifier (BT-63), and the buyer VAT identifier (BT-48). |
| BR-IC-04 | error | BG-7/BT-48 | An invoice with a document level charge of the category 'intra-community supply' must give the seller VAT identifier (BT-31) or the seller tax representative VAT identifier (BT-63), and the buyer VAT identifier (BT-48). |
| BR-IC-05 | error | BG-25[1]/BG-30/BT-152 | The VAT rate of a line of the category 'intra-community supply' must be zero. |
| BR-IC-06 | error | BG-20[1]/BT-96 | The VAT rate of a document level allowance of the category 'intra-community supply' must be zero. |
| BR-IC-07 | error | BG-21[1]/BT-103 | The VAT rate of a document level charge of the category 'intra-community supply' must be zero. |
| BR-IC-08 | error | BG-23[1]/BT-116 | The taxable amount 103.00 of the category 'intra-community supply' must equal the line net amounts plus charges minus allowances of this category, which is 98.00. |
| BR-IC-09 | error | BG-23[1]/BT-117 | The tax amount of the category 'intra-community supply' must be zero. |
| BR-IC-10 | error | BG-23[1]/BT-120 | A VAT breakdown of the category 'intra-community supply' must have an exemption reason text or code. |
| BR-IC-11 | error | BG-13/BT-72 | An intra-community supply needs the actual delivery date or the invoicing period. |
| BR-IC-12 | error | BG-13/BG-15/BT-80 | An intra-community supply needs the deliver to country code. |
| BR-IG-01 | error | BG-23 | The invoice uses the VAT category 'IPSI (Ceuta and Melilla)' (M), so the VAT breakdown must contain it. |
| BR-IG-02 | error | BG-4/BT-31 | An invoice with an invoice line of the category 'IPSI (Ceuta and Melilla)' must give the seller VAT identifier (BT-31), the seller tax registration identifier (BT-32) or the seller tax representative VAT identifier (BT-63). |
| BR-IG-03 | error | BG-4/BT-31 | An invoice with a document level allowance of the category 'IPSI (Ceuta and Melilla)' must give the seller VAT identifier (BT-31), the seller tax registration identifier (BT-32) or the seller tax representative VAT identifier (BT-63). |
| BR-IG-04 | error | BG-4/BT-31 | An invoice with a document level charge of the category 'IPSI (Ceuta and Melilla)' must give the seller VAT identifier (BT-31), the seller tax registration identifier (BT-32) or the seller tax representative VAT identifier (BT-63). |
| BR-IG-05 | error | BG-25[1]/BG-30/BT-152 | The VAT rate of a line of the category 'IPSI (Ceuta and Melilla)' must be given (zero or more). |
| BR-IG-06 | error | BG-20[1]/BT-96 | The VAT rate of a document level allowance of the category 'IPSI (Ceuta and Melilla)' must be given (zero or more). |
| BR-IG-07 | error | BG-21[1]/BT-103 | The VAT rate of a document level charge of the category 'IPSI (Ceuta and Melilla)' must be given (zero or more). |
| BR-IG-08 | error | BG-23[1]/BT-116 | The taxable amount 103.00 of the category 'IPSI (Ceuta and Melilla)' must equal the line net amounts plus charges minus allowances with the rate 4%, which is 98.00. |
| BR-IG-09 | error | BG-23[1]/BT-117 | The tax amount 8.92 of the category 'IPSI (Ceuta and Melilla)' must equal the taxable amount times the rate, 3.92. |
| BR-IG-10 | error | BG-23[1]/BT-120 | A VAT breakdown of the category 'IPSI (Ceuta and Melilla)' must not have an exemption reason text or code. |
| BR-IP-01 | error | BG-23 | The invoice uses the VAT category 'IGIC (Canary Islands)' (L), so the VAT breakdown must contain it. |
| BR-IP-02 | error | BG-4/BT-31 | An invoice with an invoice line of the category 'IGIC (Canary Islands)' must give the seller VAT identifier (BT-31), the seller tax registration identifier (BT-32) or the seller tax representative VAT identifier (BT-63). |
| BR-IP-03 | error | BG-4/BT-31 | An invoice with a document level allowance of the category 'IGIC (Canary Islands)' must give the seller VAT identifier (BT-31), the seller tax registration identifier (BT-32) or the seller tax representative VAT identifier (BT-63). |
| BR-IP-04 | error | BG-4/BT-31 | An invoice with a document level charge of the category 'IGIC (Canary Islands)' must give the seller VAT identifier (BT-31), the seller tax registration identifier (BT-32) or the seller tax representative VAT identifier (BT-63). |
| BR-IP-05 | error | BG-25[1]/BG-30/BT-152 | The VAT rate of a line of the category 'IGIC (Canary Islands)' must be greater than zero. |
| BR-IP-06 | error | BG-20[1]/BT-96 | The VAT rate of a document level allowance of the category 'IGIC (Canary Islands)' must be given (zero or more). |
| BR-IP-07 | error | BG-21[1]/BT-103 | The VAT rate of a document level charge of the category 'IGIC (Canary Islands)' must be given (zero or more). |
| BR-IP-08 | error | BG-23[1]/BT-116 | The taxable amount 103.00 of the category 'IGIC (Canary Islands)' must equal the line net amounts plus charges minus allowances with the rate 7%, which is 98.00. |
| BR-IP-09 | error | BG-23[1]/BT-117 | The tax amount 11.86 of the category 'IGIC (Canary Islands)' must equal the taxable amount times the rate, 6.86. |
| BR-IP-10 | error | BG-23[1]/BT-120 | A VAT breakdown of the category 'IGIC (Canary Islands)' must not have an exemption reason text or code. |
| BR-O-01 | error | BG-23 | The invoice uses the VAT category 'not subject to VAT' (O), so the VAT breakdown must contain it exactly once, not 0 times. |
| BR-O-02 | error | BG-4/BT-31 | An invoice with an invoice line of the category 'not subject to VAT' must not give the seller VAT identifier (BT-31), the seller tax representative VAT identifier (BT-63) or the buyer VAT identifier (BT-48). |
| BR-O-03 | error | BG-4/BT-31 | An invoice with a document level allowance of the category 'not subject to VAT' must not give the seller VAT identifier (BT-31), the seller tax representative VAT identifier (BT-63) or the buyer VAT identifier (BT-48). |
| BR-O-04 | error | BG-4/BT-31 | An invoice with a document level charge of the category 'not subject to VAT' must not give the seller VAT identifier (BT-31), the seller tax representative VAT identifier (BT-63) or the buyer VAT identifier (BT-48). |
| BR-O-05 | error | BG-25[1]/BG-30/BT-152 | The VAT rate of a line of the category 'not subject to VAT' must be absent. |
| BR-O-06 | error | BG-20[1]/BT-96 | The VAT rate of a document level allowance of the category 'not subject to VAT' must be absent. |
| BR-O-07 | error | BG-21[1]/BT-103 | The VAT rate of a document level charge of the category 'not subject to VAT' must be absent. |
| BR-O-08 | error | BG-23[1]/BT-116 | The taxable amount 103.00 of the category 'not subject to VAT' must equal the line net amounts plus charges minus allowances of this category, which is 98.00. |
| BR-O-09 | error | BG-23[1]/BT-117 | The tax amount of the category 'not subject to VAT' must be zero. |
| BR-O-10 | error | BG-23[1]/BT-120 | A VAT breakdown of the category 'not subject to VAT' must have an exemption reason text or code. |
| BR-O-11 | error | BG-23[2]/BT-118 | An invoice that is not subject to VAT must not have VAT breakdowns of other categories. |
| BR-O-12 | error | BG-25[2]/BG-30/BT-151 | An invoice that is not subject to VAT must not have lines of other VAT categories. |
| BR-O-13 | error | BG-20[2]/BT-95 | An invoice that is not subject to VAT must not have document level allowances of other VAT categories. |
| BR-O-14 | error | BG-21[2]/BT-102 | An invoice that is not subject to VAT must not have document level charges of other VAT categories. |
| BR-S-01 | error | BG-23 | The invoice uses the VAT category 'standard rated' (S), so the VAT breakdown must contain it. |
| BR-S-02 | error | BG-4/BT-31 | An invoice with an invoice line of the category 'standard rated' must give the seller VAT identifier (BT-31), the seller tax registration identifier (BT-32) or the seller tax representative VAT identifier (BT-63). |
| BR-S-03 | error | BG-4/BT-31 | An invoice with a document level allowance of the category 'standard rated' must give the seller VAT identifier (BT-31), the seller tax registration identifier (BT-32) or the seller tax representative VAT identifier (BT-63). |
| BR-S-04 | error | BG-4/BT-31 | An invoice with a document level charge of the category 'standard rated' must give the seller VAT identifier (BT-31), the seller tax registration identifier (BT-32) or the seller tax representative VAT identifier (BT-63). |
| BR-S-05 | error | BG-25[1]/BG-30/BT-152 | The VAT rate of a line of the category 'standard rated' must be greater than zero. |
| BR-S-06 | error | BG-20[1]/BT-96 | The VAT rate of a document level allowance of the category 'standard rated' must be greater than zero. |
| BR-S-07 | error | BG-21[1]/BT-103 | The VAT rate of a document level charge of the category 'standard rated' must be greater than zero. |
| BR-S-08 | error | BG-23[1]/BT-116 | The taxable amount 103.00 of the category 'standard rated' must equal the line net amounts plus charges minus allowances with the rate 19%, which is 98.00. |
| BR-S-09 | error | BG-23[1]/BT-117 | The tax amount 23.62 of the category 'standard rated' must equal the taxable amount times the rate, 18.62. |
| BR-S-10 | error | BG-23[1]/BT-120 | A VAT breakdown of the category 'standard rated' must not have an exemption reason text or code. |
| BR-Z-01 | error | BG-23 | The invoice uses the VAT category 'zero rated' (Z), so the VAT breakdown must contain it exactly once, not 0 times. |
| BR-Z-02 | error | BG-4/BT-31 | An invoice with an invoice line of the category 'zero rated' must give the seller VAT identifier (BT-31), the seller tax registration identifier (BT-32) or the seller tax representative VAT identifier (BT-63). |
| BR-Z-03 | error | BG-4/BT-31 | An invoice with a document level allowance of the category 'zero rated' must give the seller VAT identifier (BT-31), the seller tax registration identifier (BT-32) or the seller tax representative VAT identifier (BT-63). |
| BR-Z-04 | error | BG-4/BT-31 | An invoice with a document level charge of the category 'zero rated' must give the seller VAT identifier (BT-31), the seller tax registration identifier (BT-32) or the seller tax representative VAT identifier (BT-63). |
| BR-Z-05 | error | BG-25[1]/BG-30/BT-152 | The VAT rate of a line of the category 'zero rated' must be zero. |
| BR-Z-06 | error | BG-20[1]/BT-96 | The VAT rate of a document level allowance of the category 'zero rated' must be zero. |
| BR-Z-07 | error | BG-21[1]/BT-103 | The VAT rate of a document level charge of the category 'zero rated' must be zero. |
| BR-Z-08 | error | BG-23[1]/BT-116 | The taxable amount 103.00 of the category 'zero rated' must equal the line net amounts plus charges minus allowances of this category, which is 98.00. |
| BR-Z-09 | error | BG-23[1]/BT-117 | The tax amount of the category 'zero rated' must be zero. |
| BR-Z-10 | error | BG-23[1]/BT-120 | A VAT breakdown of the category 'zero rated' must not have an exemption reason text or code. |

### Factur-X EXTENDED (BR-FXEXT)

| Rule | Severity | Place | Message |
|---|---|---|---|
| BR-FXEXT-01 | error | BG-1[1]/BT-22 | An invoice note with a subject code (BT-21) must have a text. |
| BR-FXEXT-02 | error | BG-25[1]/BT-127 | A line note with a subject code (BT-X-10) must have a text (BT-127) or a coded note (BT-X-9). |
| BR-FXEXT-04 | warning | BG-25[1]/BG-31/BG-32[1]/BT-X-11 | The item attribute type code 'XYZ' should come from UNTDID 6313 or the Factur-X extension of it, so that the attribute can be processed without agreement. |
| BR-FXEXT-06 | error | BG-25[2]/BT-X-8 | A line with a parent line (BT-X-304) must have a line subtype (BT-X-8). |
| BR-FXEXT-08 | error | BG-25[1]/BT-131 | The net amount 151.00 of the group line '1' must equal the sum of the net amounts of its DETAIL and GROUP sub-lines, which is 150.00. |
| BR-FXEXT-11 | error | BG-25[2]/BT-X-304 | The parent line '9' must be the identifier (BT-126) of a line of the invoice. |
| BR-FXEXT-12 | error | BG-25[1]/BT-131 | The group line '1' has a net amount, so its group sub-line '1.1' must have one too. |
| BR-FXEXT-AE-01 | error | BG-23 | The invoice uses the VAT category 'reverse charge' (AE), so the VAT breakdown must contain it. |
| BR-FXEXT-AE-08b | error | BG-23[1]/BT-116 | The taxable amount 103.00 of the category 'reverse charge' must equal the line net amounts plus charges and logistics service charges minus allowances with the rate 0%, which is 98.00, up to 0.01 for each of them. |
| BR-FXEXT-AE-08ini | warning | BG-23[1]/BT-116 | The taxable amount -2.00 of the category 'reverse charge' should equal the line net amounts plus charges and logistics service charges minus allowances with the rate 0%, which is 98.00. |
| BR-FXEXT-AE-08rev | warning | BG-23[1]/BT-116 | The taxable amount 98.00 of the category 'reverse charge' should equal the line net amounts plus charges and logistics service charges minus allowances with the rate 0% that also have the exemption reason of the breakdown, which is -2.00. |
| BR-FXEXT-AF-01 | error | BG-23 | The invoice uses the VAT category 'IGIC (Canary Islands)' (L), so the VAT breakdown must contain it. |
| BR-FXEXT-AF-08b | error | BG-23[1]/BT-116 | The taxable amount 103.00 of the category 'IGIC (Canary Islands)' must equal the line net amounts plus charges and logistics service charges minus allowances with the rate 7%, which is 98.00, up to 0.01 for each of them. |
| BR-FXEXT-AF-08ini | warning | BG-23[1]/BT-116 | The taxable amount -2.00 of the category 'IGIC (Canary Islands)' should equal the line net amounts plus charges and logistics service charges minus allowances with the rate 7%, which is 98.00. |
| BR-FXEXT-AF-08rev | warning | BG-23[1]/BT-116 | The taxable amount 98.00 of the category 'IGIC (Canary Islands)' should equal the line net amounts plus charges and logistics service charges minus allowances with the rate 7% that also have the exemption reason of the breakdown, which is -2.00. |
| BR-FXEXT-AG-01 | error | BG-23 | The invoice uses the VAT category 'IPSI (Ceuta and Melilla)' (M), so the VAT breakdown must contain it. |
| BR-FXEXT-AG-08b | error | BG-23[1]/BT-116 | The taxable amount 103.00 of the category 'IPSI (Ceuta and Melilla)' must equal the line net amounts plus charges and logistics service charges minus allowances with the rate 4%, which is 98.00, up to 0.01 for each of them. |
| BR-FXEXT-AG-08ini | warning | BG-23[1]/BT-116 | The taxable amount -2.00 of the category 'IPSI (Ceuta and Melilla)' should equal the line net amounts plus charges and logistics service charges minus allowances with the rate 4%, which is 98.00. |
| BR-FXEXT-AG-08rev | warning | BG-23[1]/BT-116 | The taxable amount 98.00 of the category 'IPSI (Ceuta and Melilla)' should equal the line net amounts plus charges and logistics service charges minus allowances with the rate 4% that also have the exemption reason of the breakdown, which is -2.00. |
| BR-FXEXT-BR-22 | error | BG-25[1]/BT-129 | An invoice line must have an invoiced quantity. |
| BR-FXEXT-BR-23 | error | BG-25[1]/BT-130 | An invoice line must have a unit of measure code. |
| BR-FXEXT-BR-24 | error | BG-25[1]/BT-131 | An invoice line must have a net amount. |
| BR-FXEXT-BR-26 | error | BG-25[1]/BG-29/BT-146 | An invoice line must have an item net price. |
| BR-FXEXT-BR-38 | error | BG-21[1]/BT-104 | A document level charge must have a reason, a reason code or both. |
| BR-FXEXT-BR-44 | error | BG-25[1]/BG-28[1]/BT-144 | An invoice line charge must have a reason, a reason code or both. |
| BR-FXEXT-BR-54-1 | error | BG-25[1]/BG-31/BG-32[1]/BT-160 | An item attribute must have a name. |
| BR-FXEXT-BR-54-2 | error | BG-25[1]/BG-31/BG-32[1]/BT-161 | An item attribute must have a value. |
| BR-FXEXT-CO-04 | error | BG-25[1]/BG-30/BT-151 | An invoice line must have an invoiced item VAT category code. |
| BR-FXEXT-CO-10 | error | BG-22/BT-106 | The amount 529.21 must equal the sum of the line net amounts (BT-131), which is 528.21, give or take 0.03. |
| BR-FXEXT-CO-11 | error | BG-22/BT-107 | The amount 11.00 must equal the sum of the document level allowances (BT-92), which is 10.00, give or take 0.01. |
| BR-FXEXT-CO-12 | error | BG-22/BT-108 | The amount 16.50 must equal the sum of the document level charges (BT-99) and logistics service charges (BT-X-272), which is 15.50, give or take 0.01. |
| BR-FXEXT-CO-13 | error | BG-22/BT-109 | The amount 534.71 must equal the line net amounts minus the allowances plus the charges, which is 533.71, give or take 0.05. |
| BR-FXEXT-CO-15 | error | BG-22/BT-112 | The amount 630.93 must equal BT-109 plus BT-110, which is 629.93, give or take 0.05. |
| BR-FXEXT-CO-16 | error | BG-22/BT-115 | The amount 630.93 must equal BT-112 minus BT-113 plus BT-114, which is 629.93. |
| BR-FXEXT-E-01 | error | BG-23 | The invoice uses the VAT category 'exempt from VAT' (E), so the VAT breakdown must contain it. |
| BR-FXEXT-E-08b | error | BG-23[1]/BT-116 | The taxable amount 103.00 of the category 'exempt from VAT' must equal the line net amounts plus charges and logistics service charges minus allowances with the rate 0%, which is 98.00, up to 0.01 for each of them. |
| BR-FXEXT-E-08ini | warning | BG-23[1]/BT-116 | The taxable amount -2.00 of the category 'exempt from VAT' should equal the line net amounts plus charges and logistics service charges minus allowances with the rate 0%, which is 98.00. |
| BR-FXEXT-E-08rev | warning | BG-23[1]/BT-116 | The taxable amount 98.00 of the category 'exempt from VAT' should equal the line net amounts plus charges and logistics service charges minus allowances with the rate 0% that also have the exemption reason of the breakdown, which is -2.00. |
| BR-FXEXT-G-01 | error | BG-23 | The invoice uses the VAT category 'export outside the EU' (G), so the VAT breakdown must contain it. |
| BR-FXEXT-G-08b | error | BG-23[1]/BT-116 | The taxable amount 103.00 of the category 'export outside the EU' must equal the line net amounts plus charges and logistics service charges minus allowances with the rate 0%, which is 98.00, up to 0.01 for each of them. |
| BR-FXEXT-G-08ini | warning | BG-23[1]/BT-116 | The taxable amount -2.00 of the category 'export outside the EU' should equal the line net amounts plus charges and logistics service charges minus allowances with the rate 0%, which is 98.00. |
| BR-FXEXT-G-08rev | warning | BG-23[1]/BT-116 | The taxable amount 98.00 of the category 'export outside the EU' should equal the line net amounts plus charges and logistics service charges minus allowances with the rate 0% that also have the exemption reason of the breakdown, which is -2.00. |
| BR-FXEXT-IC-01 | error | BG-23 | The invoice uses the VAT category 'intra-community supply' (K), so the VAT breakdown must contain it. |
| BR-FXEXT-IC-08b | error | BG-23[1]/BT-116 | The taxable amount 103.00 of the category 'intra-community supply' must equal the line net amounts plus charges and logistics service charges minus allowances with the rate 0%, which is 98.00, up to 0.01 for each of them. |
| BR-FXEXT-IC-08ini | warning | BG-23[1]/BT-116 | The taxable amount -2.00 of the category 'intra-community supply' should equal the line net amounts plus charges and logistics service charges minus allowances with the rate 0%, which is 98.00. |
| BR-FXEXT-IC-08rev | warning | BG-23[1]/BT-116 | The taxable amount 98.00 of the category 'intra-community supply' should equal the line net amounts plus charges and logistics service charges minus allowances with the rate 0% that also have the exemption reason of the breakdown, which is -2.00. |
| BR-FXEXT-O-01 | error | BG-23 | The invoice uses the VAT category 'not subject to VAT' (O), so the VAT breakdown must contain it. |
| BR-FXEXT-O-08b | error | BG-23[1]/BT-116 | The taxable amount 103.00 of the category 'not subject to VAT' must equal the line net amounts plus charges and logistics service charges minus allowances of this category, which is 98.00, up to 0.01 for each of them. |
| BR-FXEXT-O-08ini | warning | BG-23[1]/BT-116 | The taxable amount -2.00 of the category 'not subject to VAT' should equal the line net amounts plus charges and logistics service charges minus allowances of this category, which is 98.00. |
| BR-FXEXT-O-08rev | warning | BG-23[1]/BT-116 | The taxable amount 98.00 of the category 'not subject to VAT' should equal the line net amounts plus charges and logistics service charges minus allowances of this category that also have the exemption reason of the breakdown, which is -2.00. |
| BR-FXEXT-S08b | error | BG-23[1]/BT-116 | The taxable amount 103.00 of the category 'standard rated' must equal the line net amounts plus charges and logistics service charges minus allowances with the rate 19%, which is 98.00, up to 0.01 for each of them. |
| BR-FXEXT-S-01 | error | BG-23 | The invoice uses the VAT category 'standard rated' (S), so the VAT breakdown must contain it. |
| BR-FXEXT-S-08ini | warning | BG-23[1]/BT-116 | The taxable amount -2.00 of the category 'standard rated' should equal the line net amounts plus charges and logistics service charges minus allowances with the rate 19%, which is 98.00. |
| BR-FXEXT-S-08rev | warning | BG-23[1]/BT-116 | The taxable amount 98.00 of the category 'standard rated' should equal the line net amounts plus charges and logistics service charges minus allowances with the rate 19% that also have the exemption reason of the breakdown, which is -2.00. |
| BR-FXEXT-S-09b | error | BG-23[1]/BT-117 | The tax amount 23.62 of the category 'standard rated' must equal the taxable amount times the rate, 18.62, give or take 0.01 for each line, allowance and charge with this rate. |
| BR-FXEXT-Z-01 | error | BG-23 | The invoice uses the VAT category 'zero rated' (Z), so the VAT breakdown must contain it. |
| BR-FXEXT-Z-08b | error | BG-23[1]/BT-116 | The taxable amount 103.00 of the category 'zero rated' must equal the line net amounts plus charges and logistics service charges minus allowances with the rate 0%, which is 98.00, up to 0.01 for each of them. |
| BR-FXEXT-Z-08ini | warning | BG-23[1]/BT-116 | The taxable amount -2.00 of the category 'zero rated' should equal the line net amounts plus charges and logistics service charges minus allowances with the rate 0%, which is 98.00. |
| BR-FXEXT-Z-08rev | warning | BG-23[1]/BT-116 | The taxable amount 98.00 of the category 'zero rated' should equal the line net amounts plus charges and logistics service charges minus allowances with the rate 0% that also have the exemption reason of the breakdown, which is -2.00. |

### XRechnung (BR-DE, BR-TMP)

| Rule | Severity | Place | Message |
|---|---|---|---|
| BR-DE-1 | error | BG-16 | The payment instructions must be given. |
| BR-DE-2 | error | BG-4/BG-6 | The seller contact must be given. |
| BR-DE-3 | error | BG-4/BG-5/BT-37 | The seller city must be given. |
| BR-DE-4 | error | BG-4/BG-5/BT-38 | The seller post code must be given. |
| BR-DE-5 | error | BG-4/BG-6/BT-41 | The seller contact point must be given. |
| BR-DE-6 | error | BG-4/BG-6/BT-42 | The seller contact telephone number must be given. |
| BR-DE-7 | error | BG-4/BG-6/BT-43 | The seller contact email address must be given. |
| BR-DE-8 | error | BG-7/BG-8/BT-52 | The buyer city must be given. |
| BR-DE-9 | error | BG-7/BG-8/BT-53 | The buyer post code must be given. |
| BR-DE-10 | error | BG-13/BG-15/BT-77 | The deliver to city must be given. |
| BR-DE-11 | error | BG-13/BG-15/BT-78 | The deliver to post code must be given. |
| BR-DE-14 | error | BG-23[1]/BT-119 | A VAT breakdown must have a VAT category rate. |
| BR-DE-15 | error | BT-10 | An XRechnung must have a buyer reference. Any reference the buyer gave works; public buyers in Germany expect their Leitweg-ID here. |
| BR-DE-16 | error | BG-4/BT-31 | An invoice with one of the VAT categories S, Z, E, AE, K, G, L and M must have the seller VAT identifier, the seller tax registration identifier or a seller tax representative. |
| BR-DE-17 | warning | BT-3 | The invoice type code should be one of 326, 380, 384, 389, 381, 875, 876 and 877. |
| BR-DE-18 | error | BT-20 | A line of the payment terms that starts with # must be a cash discount of the form #SKONTO#TAGE=14#PROZENT=2.00# or #SKONTO#TAGE=14#PROZENT=2.00#BASISBETRAG=100.00#, in capital letters and without white space; this line is not: #SKONTO#TAGE=14#PROZENT=2# |
| BR-DE-19 | warning | BG-16/BG-17[1]/BT-84 | The payment account identifier of a SEPA credit transfer should be a valid IBAN. |
| BR-DE-20 | warning | BG-16/BG-19/BT-91 | The debited account identifier of a SEPA direct debit should be a valid IBAN. |
| BR-DE-21 | warning | BG-2/BT-24 | The specification identifier should be that of XRechnung 3.0: urn:cen.eu:en16931:2017#compliant#urn:xeinkauf.de:kosit:xrechnung_3.0 |
| BR-DE-22 | error | BG-24[3]/BT-125-2 | Every attached document must have its own file name; 'stundenzettel.csv' is used more than once. |
| BR-DE-23-a | error | BG-16/BG-17 | With the payment means type code 30, the credit transfer information must be given. |
| BR-DE-23-b | error | BG-16 | With the payment means type code 58, only the credit transfer information may be given. |
| BR-DE-24-a | error | BG-16/BG-18 | With the payment means type code 48, the payment card information must be given. |
| BR-DE-24-b | error | BG-16 | With the payment means type code 48, only the payment card information may be given. |
| BR-DE-25-a | error | BG-16/BG-19 | With the payment means type code 59, the direct debit information must be given. |
| BR-DE-25-b | error | BG-16 | With the payment means type code 59, only the direct debit information may be given. |
| BR-DE-26 | warning | BG-3 | A corrected invoice (type code 384) should refer to the preceding invoice. |
| BR-DE-27 | warning | BG-4/BG-6/BT-42 | The seller contact telephone number should hold at least three digits. |
| BR-DE-28 | warning | BG-4/BG-6/BT-43 | The seller contact email address should hold exactly one @ with text on both sides, no white space, and a dot after the @ that is neither next to the @ nor at the end. |
| BR-DE-30 | error | BG-16/BG-19/BT-90 | A direct debit must have the bank assigned creditor identifier. |
| BR-DE-31 | error | BG-16/BG-19/BT-91 | A direct debit must have the debited account identifier. |
| BR-DE-TMP-32 | warning | BG-13/BT-72 | An invoice should tell when the goods or services were delivered: by the actual delivery date, by the invoicing period (BG-14) or by an invoice line period (BG-26) in every line. |
| BR-TMP-2 | error | BG-24[2]/BT-124 | The external document location must be an absolute URL with a scheme, such as https://, not 'seller.example/docs/da-23.pdf'. |

### Peppol (PEPPOL-EN16931)

| Rule | Severity | Place | Message |
|---|---|---|---|
| PEPPOL-EN16931-R001 | error | BG-2/BT-23 | The business process type must be given. |
| PEPPOL-EN16931-R005 | error | BT-6 | The VAT accounting currency code must differ from the invoice currency code when it is given. |
| PEPPOL-EN16931-R010 | error | BG-7/BT-49 | The buyer electronic address must be given. |
| PEPPOL-EN16931-R020 | error | BG-4/BT-34 | The seller electronic address must be given. |
| PEPPOL-EN16931-R040 | error | BG-20[1]/BT-92 | The amount 10.00 must equal the base amount times the percentage, 15, give or take 0.02. |
| PEPPOL-EN16931-R041 | error | BG-20[1]/BT-94 | An allowance or charge with a percentage (BT-93) must have a base amount (BT-94). |
| PEPPOL-EN16931-R042 | error | BG-20[1]/BT-93 | An allowance or charge with a base amount (BT-94) must have a percentage (BT-93). |
| PEPPOL-EN16931-R046 | error | BG-25[1]/BG-29/BT-146 | The item net price 50 must equal the gross price (BT-148) minus the price discount (BT-147), 51. |
| PEPPOL-EN16931-R055 | error | BG-22/BT-111 | The VAT total (BT-110) and the VAT total in the accounting currency (BT-111) must have the same sign. |
| PEPPOL-EN16931-R061 | error | BG-16/BG-19/BT-89 | Payment by direct debit (payment means type code 59) needs the mandate reference. |
| PEPPOL-EN16931-R110 | error | BG-25[1]/BG-26/BT-134 | The start date of the line period must not be before the start of the invoicing period (BT-73). |
| PEPPOL-EN16931-R111 | error | BG-25[1]/BG-26/BT-135 | The end date of the line period must not be after the end of the invoicing period (BT-74). |
| PEPPOL-EN16931-R120 | warning | BG-25[1]/BT-131 | The line net amount 486.00 should equal the quantity times the net price per base quantity, plus the line charges, minus the line allowances: 485.00. |
| PEPPOL-EN16931-R121 | error | BG-25[1]/BG-29/BT-149 | The item price base quantity must be above zero. |
| PEPPOL-EN16931-R130 | error | BG-25[1]/BG-29/BT-150 | The unit of the item price base quantity 'KGM' must be the unit of the invoiced quantity (BT-130) 'H87'. |

### XRechnung extension (BR-DEX)

| Rule | Severity | Place | Message |
|---|---|---|---|
| BR-DEX-01 | error | BG-24[1]/BT-125-1 | The MIME code 'application/zip' is not allowed for an attached document of the XRechnung extension. |
| BR-DEX-02 | warning | BG-25[2]/BT-131 | The net amount 43.21 of a line with sub invoice lines should equal the sum of their net amounts, which is 54.69. |
| BR-DEX-03 | error | BG-25[3]/BG-30 | A sub invoice line must have exactly one VAT category (BG-DEX-06). |
| BR-DEX-04 | error | BG-7/BT-46-1 | The scheme 'Q999' of the buyer identifier is not in ISO 6523 ICD nor one of the codes XR01, XR02 and XR03; SEPA is allowed for the seller and the payee only. |
| BR-DEX-05 | error | BG-4/BT-30-1 | The scheme 'Q999' of the seller legal registration identifier is not in ISO 6523 ICD nor one of the codes XR01, XR02 and XR03. |
| BR-DEX-06 | error | BG-25[1]/BG-31/BT-157-1 | The scheme 'Q999' of the item standard identifier is not in ISO 6523 ICD nor one of the codes XR01, XR02 and XR03. |
| BR-DEX-07 | error | BG-7/BT-49-1 | The scheme 'Q999' of the buyer electronic address is not in the EAS code list nor one of the codes XR01, XR02 and XR03. |
| BR-DEX-08 | error | BG-13/BT-71-1 | The scheme 'Q999' of the deliver to location identifier is not in ISO 6523 ICD nor one of the codes XR01, XR02 and XR03. |
| BR-DEX-09 | error | BG-22/BT-115 | The amount due 629.93 must equal BT-112 minus BT-113 plus BT-114 plus the third party payments (BT-DEX-002), which is 679.93. |
| BR-DEX-10 | error | BG-DEX-09[1]/BT-DEX-001 | A third party payment must have a type. |
| BR-DEX-11 | error | BG-DEX-09[1]/BT-DEX-002 | A third party payment must have an amount. |
| BR-DEX-12 | error | BG-DEX-09[1]/BT-DEX-003 | A third party payment must have a description. |
| BR-DEX-15 | warning | BG-25/BT-X-304 | The invoice has parent line identifiers (BT-X-304), the sub invoice lines of the XRechnung extension, which CII cannot express: its lines all count as lines of their own. Write the invoice as UBL. |

### XRechnung clean vehicles (BR-DE-CVD)

| Rule | Severity | Place | Message |
|---|---|---|---|
| BR-DE-CVD-01 | error | BT-12 | An invoice for clean vehicles must have a contract reference. |
| BR-DE-CVD-02 | error | BT-17 | An invoice for clean vehicles must have a tender or lot reference. |
| BR-DE-CVD-03 | error | BG-25/BG-31 | An invoice for clean vehicles must have a line whose item has a classification with the scheme 'CVD' (BT-158-1) and an attribute named 'cva' (BT-160). |
| BR-DE-CVD-04 | error | BG-25[1]/BG-31/BT-158[1] | The vehicle category 'L3' of a CVD classification must be one of M1, M2, M3, N1, N2 and N3. |
| BR-DE-CVD-05 | error | BG-25[1]/BG-31/BG-32[1]/BT-161 | The value 'electric' of the item attribute 'cva' must be clean, zero-emission or other. |
| BR-DE-CVD-06-a | error | BG-25[1]/BG-31/BG-32 | An item with a CVD classification must have exactly one attribute named 'cva', not 2. |
| BR-DE-CVD-06-b | error | BG-25[1]/BG-31/BT-158 | An item with an attribute named 'cva' must have exactly one classification with the scheme 'CVD', not 2. |
| BR-TMP-CVD-01 | error | BG-25[2]/BG-31/BT-158[1]-1 | The scheme 'Q99' of the item classification identifier is in neither UNTDID 7143 nor 'CVD'. |

<!-- END GENERATED: rules -->
