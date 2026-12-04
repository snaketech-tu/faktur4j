/**
 * The faktur4j JSON invoice format: the EN16931 invoice model as JSON, for applications that are
 * not written in Java.
 *
 * <p>The format is the input of the command line tool and the REST server, and the output when an
 * invoice is read from XML or a PDF. Its property names are the names of the accessors of the
 * model classes in {@link eu.snaketech.faktur4j.core.model}, and each property stands for one
 * business term or group of EN16931-1:
 *
 * <pre>{@code
 * {
 *   "formatVersion": "1.0",
 *   "number": "2026-0001",
 *   "issueDate": "2026-12-04",
 *   "typeCode": "380",
 *   "currency": "EUR",
 *   "seller": { "name": "Seller GmbH", "vatIdentifier": "DE123456789",
 *               "postalAddress": { "city": "Berlin", "countryCode": "DE" } },
 *   "lines": [ { "identifier": "1", "quantity": 2, "unitCode": "H87",
 *                "price": { "netPrice": 50.00 },
 *                "vat": { "category": "S", "rate": 19 },
 *                "item": { "name": "Widget" } } ]
 * }
 * }</pre>
 *
 * <p>Rules of the format:
 *
 * <ul>
 *   <li>A property without a value is left out; {@code null} means the same. Lists may be left out
 *       when empty.
 *   <li>Dates are strings of the form {@code YYYY-MM-DD}.
 *   <li>Amounts, quantities, prices and percentages are JSON numbers or strings with a decimal
 *       point, such as {@code 19.5} or {@code "19.50"}. They are never read as binary floating
 *       point numbers, so no digit is lost. The writer writes numbers.
 *   <li>Codes are strings, as in the XML syntaxes.
 *   <li>Attached documents are Base64 strings.
 *   <li>{@code formatVersion} names the version of the format, see
 *       {@link eu.snaketech.faktur4j.json.InvoiceJson#VERSION}. A new optional property raises the
 *       minor version, any other change the major version. A reader refuses a document of another
 *       major version.
 * </ul>
 *
 * <p>{@link eu.snaketech.faktur4j.json.InvoiceJsonSchema} gives the JSON Schema of the format, which
 * names the business term of every property. {@link eu.snaketech.faktur4j.json.InvoiceJsonReader}
 * and {@link eu.snaketech.faktur4j.json.InvoiceJsonWriter} convert between JSON and the model.
 */
package eu.snaketech.faktur4j.json;
