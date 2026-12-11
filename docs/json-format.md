# The JSON invoice format

The faktur4j JSON invoice format is the EN16931 invoice model as JSON. It is what the command line tool and the REST server take as input, and what they return when they read an invoice from XML or from a hybrid PDF. In Java, `InvoiceJsonReader` and `InvoiceJsonWriter` in `faktur4j-json` convert between JSON and the model.

- Schema: [invoice.schema.json](invoice.schema.json) (JSON Schema, draft 2020-12)
- Example: [examples/invoice.json](examples/invoice.json), a valid XRechnung with two VAT rates, an allowance and a charge

## A small invoice

```json
{
  "formatVersion": "1.2",
  "number": "2026-0001",
  "issueDate": "2026-12-04",
  "typeCode": "380",
  "currency": "EUR",
  "processControl": { "specificationIdentifier": "urn:cen.eu:en16931:2017" },
  "seller": {
    "name": "Seller GmbH",
    "vatIdentifier": "DE123456789",
    "postalAddress": { "city": "Berlin", "countryCode": "DE" }
  },
  "buyer": {
    "name": "Buyer AG",
    "postalAddress": { "city": "Hamburg", "countryCode": "DE" }
  },
  "lines": [
    {
      "identifier": "1",
      "quantity": 2,
      "unitCode": "H87",
      "price": { "netPrice": 50.00 },
      "vat": { "category": "S", "rate": 19 },
      "item": { "name": "Widget" }
    }
  ]
}
```

This invoice has no totals and no VAT breakdown. With the option to calculate (`--calculate` on the command line, `calculate=true` over HTTP, `InvoiceCalculator` in Java) they are filled in: the line net amounts, the VAT breakdown and the document totals. Without it, the invoice has to carry them, and the business rules check that they add up.

## Names

The property names are the names of the model in `eu.snaketech.faktur4j.core.model`, so the JSON reads like the Java code: `seller.vatIdentifier`, `lines[0].price.netPrice`. Every property stands for one business term (BT) or business group (BG) of EN16931-1, and the schema names it in the description of the property. To find the property for a business term, search the schema for its number, for example `BT-31`.

## Rules of the format

- A property without a value is left out. `null` means the same, except for a required property such as `category` in `vat`. An empty list can be left out; an entry of a list cannot be `null`.
- Dates are strings of the form `YYYY-MM-DD`.
- Amounts, quantities, prices and percentages are JSON numbers or strings with a decimal point: `19.5` or `"19.50"`. They are never read as binary floating point numbers, so no digit is lost. If your JSON library cannot write exact decimals, write strings. A string has no exponent; a number may have one, up to `e100` and `e-100`.
- Codes are strings, as in the XML syntaxes: `"380"`, `"EUR"`, `"S"`.
- Attached documents are Base64 strings.
- A property that the format does not know is an error and not ignored, so that a typing mistake cannot drop data silently. The error names the place, for example `$.lines[0].quantity`.

`$schema` may name the schema, so that an editor can offer completion; the reader ignores it.

The schema describes the same documents that the reader reads. What the value types check beyond the form, such as at most 38 digits before and after the decimal point or a percentage that is not negative, is left to the reader, like the business rules.

The format carries the content of an invoice, not its correctness: an invoice with missing terms can be written and read. Whether it is a valid invoice is the question the business rules answer.

## Limits

So that hostile input cannot exhaust memory, the reader refuses a document that is nested deeper than 64 levels or has more than 1,000,000 values (every object, array, string, number, `true`, `false` and `null` counts; an invoice line takes some 10 to 50), and a number of more than 100 characters. An attached document is one value, whatever its size. The size of the document itself is limited by the caller; the REST server takes 32 MB by default (`--max-body-mb`).

## Versions

`formatVersion` names the version of the format. This is version `1.2`.

- 1.1 added the Factur-X EXTENDED terms for sub-lines (`parentIdentifier`, `subtype` on a line) and logistics service charges (`logisticsServiceCharges`).
- 1.2 added the VAT exemption reasons of the Factur-X EXTENDED profile on a line (`exemptionReason`, `exemptionReasonCode` in `vat`), on a document level allowance or charge and on a logistics service charge (`vatExemptionReason`, `vatExemptionReasonCode`), the coded line note and its subject code (`noteContentCode`, `noteSubjectCode`) and the type code of an item attribute (`typeCode`), and the third party payments of the XRechnung extension (`thirdPartyPayments`, UBL only).

- A new optional property raises the minor version. Documents of version 1.0 stay valid.
- Any change that an older reader cannot handle raises the major version.
- A reader accepts every document of its major version and refuses others. A document without `formatVersion` is read as the current version. The version is the major version, optionally followed by a dot and up to four digits: `"1"`, `"1.2"`.

## Validation results

The result of checking the business rules has its own small form, used by `faktur4j validate --json` and by the server:

```json
{
  "valid": false,
  "errors": 1,
  "warnings": 0,
  "issues": [
    { "rule": "BR-02", "severity": "error", "path": "BT-1", "message": "An invoice must have an invoice number." }
  ]
}
```
