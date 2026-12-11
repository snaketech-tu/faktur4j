# Migrating from Mustang

This guide is for applications that use the Mustang library (mustangproject) today and want to move to faktur4j. It maps the usual Mustang calls to their faktur4j counterparts, with a short example before and after, and lists the differences that change how your code is written.

faktur4j is an independent implementation, written from the specifications. It shares no code with Mustang and does not try to be compatible with its API, so migrating means rewriting the places where your application builds, writes, reads or checks invoices. In most applications that is one class that maps your own invoice data to the Mustang model, plus a few calls around it.

The Mustang examples below show only the calls, in the form the Mustang documentation uses them, and are not compiled. Every faktur4j example in this guide is compiled and run by the test `MigrationGuideTest`, so it works as shown.

## Contents

- [The differences at a glance](#the-differences-at-a-glance)
- [Dependencies](#dependencies)
- [Which class does what](#which-class-does-what)
- [Building an invoice](#building-an-invoice)
- [Writing XML](#writing-xml)
- [Writing a hybrid PDF](#writing-a-hybrid-pdf)
- [Reading an invoice](#reading-an-invoice)
- [Totals](#totals)
- [Validation](#validation)
- [The visible invoice](#the-visible-invoice)
- [Profiles](#profiles)
- [Allowances, charges and credit notes](#allowances-charges-and-credit-notes)
- [The command line](#the-command-line)
- [What faktur4j does not do](#what-faktur4j-does-not-do)

## The differences at a glance

| | Mustang | faktur4j |
|---|---|---|
| Java | 11 or newer (since Mustang 2.12) | 8 or newer |
| Model | Mutable classes with fluent setters (`Invoice`, `Item`, `Product`, `TradeParty`) | Immutable classes with builders, one per EN16931 business group, every accessor named after its business term (BT-xx) |
| Values | `BigDecimal`, `String` and `java.util.Date` | Value types (`Amount`, `UnitPrice`, `Quantity`, `Percentage`, `CurrencyCode`) and `java.time.LocalDate` |
| Totals | Calculated while the XML is written | Calculated when you ask for it, with `InvoiceCalculator`; or given by you and checked |
| VAT category | Derived from the rate of the product | Given on each line, for example `VatCategory.STANDARD_RATE` |
| Syntaxes | Writes CII; reads CII and UBL | Writes and reads CII and UBL, credit notes included |
| Validation | `ZUGFeRDValidator`: XML schema, the official Schematron and veraPDF, as an XML report | `BusinessRules`: the EN16931, code list and XRechnung rules in code, one `Issue` per problem; `HybridPdfCheck` for hybrid PDFs; `PdfAValidator` for PDF/A |
| PDF input | PDF/A-1 or PDF/A-3; errors can be ignored with `ignorePDFAErrors()` | PDF/A-1, PDF/A-2 or PDF/A-3; anything else is refused with `NotPdfAException`, there is no switch to ignore it |
| Visible invoice | `ZUGFeRDVisualizer`: HTML or PDF from the XML | `InvoiceRenderer`: PDF/A-3 from the model, ready to embed |
| Errors | Checked exceptions (`IOException`, `ParseException`, `XPathExpressionException`) | Unchecked exceptions (`InvoiceFormatException`, `NotPdfAException`) |
| Other languages | Command line tool | Command line tool, REST server, Docker image and a versioned JSON format with a JSON Schema |

## Dependencies

Mustang comes as one large artifact (`library`, or `validator`, which also holds the library). Remove it and add the faktur4j modules you need. The BOM keeps their versions in step:

```kotlin
dependencies {
    implementation(platform("eu.snaketech.faktur4j:faktur4j-bom:1.2.1"))

    implementation("eu.snaketech.faktur4j:faktur4j-cii")       // ZUGFeRD, Factur-X, XRechnung as CII
    implementation("eu.snaketech.faktur4j:faktur4j-ubl")       // XRechnung and Peppol as UBL
    implementation("eu.snaketech.faktur4j:faktur4j-pdf")       // hybrid PDFs and the visible invoice
    implementation("eu.snaketech.faktur4j:faktur4j-verapdf")   // only if you check PDF/A with veraPDF
}
```

An application that only writes XML needs only `faktur4j-cii` or `faktur4j-ubl`. They have no runtime dependencies besides `faktur4j-core`, so PDFBox, veraPDF and the Schematron engine drop out of your classpath. The README lists [the Maven form](../README.md#as-a-java-library) and [what each module holds](../README.md#modules).

## Which class does what

| Mustang | faktur4j | Module |
|---|---|---|
| `Invoice` | `Invoice` (`Invoice.builder()`) | core |
| `TradeParty` as sender | `Seller` | core |
| `TradeParty` as recipient | `Buyer` | core |
| `Contact` | `Contact` | core |
| `BankDetails` | `CreditTransfer` inside `PaymentInstructions` | core |
| `Item` and `Product` | `InvoiceLine` with `ItemInformation`, `PriceDetails` and `LineVatInformation` | core |
| `Charge`, `Allowance` | `DocumentAllowanceCharge` on the invoice, `LineAllowanceCharge` on a line | core |
| `TransactionCalculator`, `CalculatedInvoice` | `InvoiceCalculator.en16931()` and `Invoice.totals()` | core |
| `Profiles` | `Profile` | core |
| `ZUGFeRD2PullProvider` | `CiiWriter` | cii |
| (no UBL writer) | `UblWriter` | ubl |
| `ZUGFeRDInvoiceImporter`, `ZUGFeRDImporter` | `HybridPdfReader` with `CiiReader` or `UblReader` | pdf, cii, ubl |
| `ZUGFeRDExporterFromPDFA`, `ZUGFeRDExporterFromA1`, `ZUGFeRDExporterFromA3` | `HybridPdfWriter` | pdf |
| `ZUGFeRDVisualizer` | `InvoiceRenderer` | pdf |
| `ZUGFeRDValidator` | `BusinessRules`, `HybridPdfCheck`, `PdfAValidator` | core, pdf, verapdf |

### Fields

| Mustang | faktur4j | Term |
|---|---|---|
| `setNumber` | `number` | BT-1 |
| `setIssueDate` | `issueDate` | BT-2 |
| `setCreditNote()` | `typeCode("381")` | BT-3 |
| `setCurrency` | `currency(CurrencyCode.EUR)` | BT-5 |
| `setDueDate` | `paymentDueDate` | BT-9 |
| `setReferenceNumber` (the Leitweg-ID of an XRechnung) | `buyerReference` | BT-10 |
| `setDeliveryDate` | `delivery(DeliveryInformation.builder().actualDeliveryDate(...))` | BT-72 |
| the profile of the exporter or pull provider | `processControl(ProcessControl.of(Specification...))`, or `CiiWriter.profile(...)` | BT-24 |
| `new TradeParty(name, street, zip, city, country)` | `Seller` or `Buyer` with `name` and a `PostalAddress` | BG-4, BG-7 |
| `addVATID` | `vatIdentifier` | BT-31, BT-48 |
| `setOwnTaxID` (the German Steuernummer) | `Seller.taxRegistrationIdentifier` | BT-32 |
| `new Contact(name, phone, email)` | `Contact.builder().contactPoint(...).telephone(...).email(...)` | BG-6 |
| `new BankDetails(iban, bic)` | `CreditTransfer.builder().accountIdentifier(iban).serviceProviderIdentifier(bic)` | BG-17 |
| `new Product(name, description, unit, vatPercent)` | `ItemInformation` (name, description), `unitCode` and `LineVatInformation` of the line | BG-31, BT-130, BG-30 |
| `new Item(product, price, quantity)` | `InvoiceLine` with `quantity` and `PriceDetails.netPrice` | BG-25, BT-129, BT-146 |

## Building an invoice

Mustang: setters on mutable objects, with `java.util.Date` and `BigDecimal`.

```java
// Mustang
Invoice invoice = new Invoice()
        .setNumber("2026-0001")
        .setIssueDate(issueDate)
        .setDueDate(dueDate)
        .setDeliveryDate(deliveryDate)
        .setCurrency("EUR")
        .setReferenceNumber("04011000-12345-03")
        .setSender(new TradeParty("Seller GmbH", "Musterstraße 1", "10115", "Berlin", "DE")
                .addVATID("DE123456789")
                .setContact(new Contact("Sales", "+49 30 1234567", "sales@seller.example"))
                .addBankDetails(new BankDetails("DE02120300000000202051", "BYLADEM1001")))
        .setRecipient(new TradeParty("Buyer AG", "Rathausplatz 1", "50667", "Köln", "DE"))
        .addItem(new Item(new Product("Office chair", "", "H87", new BigDecimal("19")),
                new BigDecimal("50.00"), new BigDecimal("2")));
```

faktur4j: builders that give immutable objects. What Mustang decides for you is said explicitly: the type code, the specification the invoice follows, the payment means and the VAT category of each line. The electronic addresses (BT-34, BT-49) are required by XRechnung.

<!-- snippet: build -->
```java
Invoice draft = Invoice.builder()
        .number("2026-0001")
        .issueDate(LocalDate.of(2026, 12, 4))
        .typeCode("380")
        .currency(CurrencyCode.EUR)
        .paymentDueDate(LocalDate.of(2027, 1, 3))
        .buyerReference("04011000-12345-03")
        .processControl(ProcessControl.of(Specification.XRECHNUNG_3_0, Specification.PEPPOL_BILLING_PROCESS))
        .delivery(DeliveryInformation.builder().actualDeliveryDate(LocalDate.of(2026, 12, 1)).build())
        .seller(Seller.builder()
                .name("Seller GmbH")
                .vatIdentifier("DE123456789")
                .electronicAddress(ElectronicAddress.of("invoice@seller.example", "EM"))
                .postalAddress(PostalAddress.builder()
                        .addressLine1("Musterstraße 1").postCode("10115").city("Berlin").countryCode("DE")
                        .build())
                .contact(Contact.builder()
                        .contactPoint("Sales").telephone("+49 30 1234567").email("sales@seller.example")
                        .build())
                .build())
        .buyer(Buyer.builder()
                .name("Buyer AG")
                .electronicAddress(ElectronicAddress.of("invoice@buyer.example", "EM"))
                .postalAddress(PostalAddress.builder()
                        .addressLine1("Rathausplatz 1").postCode("50667").city("Köln").countryCode("DE")
                        .build())
                .build())
        .paymentInstructions(PaymentInstructions.builder()
                .paymentMeansTypeCode("58")
                .addCreditTransfer(CreditTransfer.builder()
                        .accountIdentifier("DE02120300000000202051")
                        .serviceProviderIdentifier("BYLADEM1001")
                        .build())
                .build())
        .addLine(InvoiceLine.builder()
                .identifier("1")
                .quantity(Quantity.of("2"))
                .unitCode("H87")
                .price(PriceDetails.builder().netPrice(UnitPrice.of("50.00")).build())
                .vat(LineVatInformation.of(VatCategory.STANDARD_RATE, Percentage.of("19")))
                .item(ItemInformation.builder().name("Office chair").build())
                .build())
        .build();
```

To change an invoice, use `toBuilder()`: `draft.toBuilder().number("2026-0002").build()` gives a new invoice and leaves `draft` as it was. Building checks the form of each value but not the business rules, so a half-filled invoice can still be built; [Validation](#validation) checks it.

If your application converts its own data to the Mustang model in one place, rewrite that place against these builders. If it already holds its invoices as JSON, the [JSON invoice format](json-format.md) and `InvoiceJsonReader` may save the mapping code altogether.

## Writing XML

Mustang calculates the totals while it writes:

```java
// Mustang
ZUGFeRD2PullProvider provider = new ZUGFeRD2PullProvider();
provider.setProfile(Profiles.getByName("XRechnung"));
provider.generateXML(invoice);
byte[] xml = provider.getXML();
```

faktur4j keeps the steps apart, so that you can see and check the totals before anything is written:

<!-- snippet: write-xml -->
```java
Invoice invoice = InvoiceCalculator.en16931().calculate(draft);    // line amounts, VAT breakdown, totals
ValidationResult result = BusinessRules.matching(invoice).check(invoice);
if (!result.isValid()) {
    throw new IllegalStateException("Invoice breaks business rules: " + result.errors());
}
byte[] cii = CiiWriter.create().toBytes(invoice);                  // XRechnung, ZUGFeRD, Factur-X
byte[] ubl = UblWriter.create().toBytes(invoice);                  // the same invoice as UBL
```

If your application calculates the totals itself and they must appear exactly as it has them, skip the calculator, set `totals(...)` and `addVatBreakdown(...)` on the builder, and let `BusinessRules` check that they add up.

## Writing a hybrid PDF

Mustang loads a PDF/A file, sets the invoice and writes:

```java
// Mustang
ZUGFeRDExporterFromPDFA exporter = new ZUGFeRDExporterFromPDFA();
exporter.load(pdfA);
exporter.setProducer("My Application").setCreator("me");
exporter.setProfile(Profiles.getByName("EN16931"));
exporter.setTransaction(invoice);
exporter.export(out);
```

faktur4j writes the XML first and embeds it. The profile, the file name (`factur-x.xml` or `xrechnung.xml`) and the XMP metadata follow from the specification identifier of the XML:

<!-- snippet: hybrid -->
```java
byte[] hybrid = HybridPdfWriter.create().embed(pdfA, cii);
```

If you have no PDF/A file, let faktur4j draw the visible invoice (see [The visible invoice](#the-visible-invoice)):

<!-- snippet: hybrid-rendered -->
```java
byte[] rendered = HybridPdfWriter.create().embed(InvoiceRenderer.create().render(invoice), cii);
```

To embed XML your application already has, which Mustang does with `setXML(bytes)`, pass those bytes as `cii`; `HybridPdfWriter` does not care where they came from. `embed(pdf, xml, HybridProfile.EXTENDED)` names the profile explicitly, and refuses one that does not match the XML.

**PDF/A is required.** Mustang can be told to ignore PDF/A errors in the input. faktur4j refuses a PDF that does not claim to be PDF/A, because the result would not be a valid ZUGFeRD or Factur-X invoice. Where your PDFs are ordinary PDFs, either have your PDF tool write PDF/A, render the invoice with `InvoiceRenderer`, or convert with Ghostscript first: the faktur4j command line tool and Docker image do that with `--convert-pdf` and check every converted file with veraPDF.

Mustang's exporters can also attach further files to the PDF. `HybridPdfWriter` keeps attachments the input PDF already has but adds none besides the invoice. Supporting documents that belong to the invoice go into the invoice itself, as `AdditionalDocument` with an `Attachment` (BG-24), which every receiving system can read.

## Reading an invoice

Mustang reads a PDF or XML with one importer, which detects the syntax:

```java
// Mustang
ZUGFeRDInvoiceImporter importer = new ZUGFeRDInvoiceImporter(new ByteArrayInputStream(pdf));
Invoice invoice = importer.extractInvoice();

// or from XML
ZUGFeRDInvoiceImporter importer = new ZUGFeRDInvoiceImporter();
importer.setRawXML(xml);
Invoice invoice = importer.extractInvoice();
```

In faktur4j, getting the XML out of the PDF and reading it are two steps, each with its own class:

<!-- snippet: read -->
```java
Invoice fromPdf = CiiReader.create().read(HybridPdfReader.create().extract(hybrid).xml());
Invoice fromCii = CiiReader.create().read(cii);
Invoice fromUbl = UblReader.create().read(ubl);
```

`HybridPdfReader.find(pdf)` returns `null` for a PDF without an embedded invoice, where `extract` throws. For XML whose syntax you do not know, parse it once and ask:

<!-- snippet: read-any -->
```java
XmlElement root = XmlIo.parse(new ByteArrayInputStream(xml));
Invoice read = CiiReader.isCii(root) ? CiiReader.create().read(root)
        : UblReader.isUbl(root) ? UblReader.create().read(root)
        : null;    // neither CII nor UBL
```

A file that cannot be read gives an `InvoiceFormatException` that says what is wrong. The read invoice is the same model as the one you build, so `invoice.seller().vatIdentifier()` or `invoice.totals().amountDueForPayment()` take the place of Mustang's getters and of the `ZUGFeRDImporter` methods that return strings.

## Totals

Mustang calculates with `TransactionCalculator` or a `CalculatedInvoice`:

```java
// Mustang
TransactionCalculator calculator = new TransactionCalculator(invoice);
BigDecimal due = calculator.getDuePayable();
```

In faktur4j the calculated invoice carries its totals and VAT breakdown like every other field:

<!-- snippet: totals -->
```java
Amount due = invoice.totals().amountDueForPayment();       // BT-115
Amount vat = invoice.totals().totalVat();                  // BT-110
for (VatBreakdown breakdown : invoice.vatBreakdowns()) {   // BG-23
    System.out.println(breakdown.category().code() + " " + breakdown.rate() + ": " + breakdown.taxAmount());
}
```

`InvoiceCalculator` keeps what you give it where EN16931 allows a choice: the paid amount, a rounding amount and the VAT exemption reasons.

## Validation

`ZUGFeRDValidator` checks a file against the XML schema, the official Schematron and, for PDFs, veraPDF, and returns an XML report. faktur4j checks the business rules in code and returns each problem as an `Issue` with its rule and place, which your application can show or log as it is:

<!-- snippet: validate -->
```java
ValidationResult rules = BusinessRules.matching(invoice).check(invoice);
for (Issue issue : rules.issues()) {
    System.out.println(issue);        // [BR-CO-15] BG-22/BT-112: ...
}

// A hybrid PDF as a whole: the embedding, the business rules and the visible PDF against the XML
HybridPdfReport report = HybridPdfCheck.create(root -> CiiReader.create().read(root))
        .check(HybridPdfInspector.create().inspect(hybrid));

// PDF/A, with veraPDF (module faktur4j-verapdf)
PdfAReport pdfAReport = PdfAValidator.create().validate(hybrid);
```

`BusinessRules.matching(invoice)` takes the XRechnung rules for an invoice that names XRechnung as its specification and the EN16931 rules otherwise; `BusinessRules.forProfile(Profile.BASIC)` checks the rules of one Factur-X profile.

The rules are faktur4j's own implementation of the EN16931 rules, the code lists and the XRechnung rules, not the official Schematron, and faktur4j does not check against the XML schema at run time. The XML that faktur4j writes is checked in its CI with the KoSIT validator and veraPDF. For a formal verdict on an invoice you received, for example before it goes to a public authority, run the KoSIT validator as well.

## The visible invoice

`ZUGFeRDVisualizer` turns invoice XML into HTML or PDF. `InvoiceRenderer` draws the model as a PDF/A-3 file, in German, French or English, which `HybridPdfWriter` takes as it is:

```java
// Mustang
byte[] pdf = new ZUGFeRDVisualizer().toPDF(xmlString, ZUGFeRDVisualizer.Language.DE);
```

<!-- snippet: render -->
```java
byte[] pdf = InvoiceRenderer.create().locale(Locale.GERMANY).render(invoice);
```

To draw an invoice you received, read it first: `InvoiceRenderer.create().render(CiiReader.create().read(xml))`. There is no HTML output.

## Profiles

Mustang names profiles with `Profiles.getByName("EN16931")` and versions with `setZUGFeRDVersion`. faktur4j has the enum `Profile`, and the profile an invoice follows is its specification identifier (BT-24):

| Profile | faktur4j `Profile` | Specification identifier |
|---|---|---|
| MINIMUM | `MINIMUM` | `Specification.FACTUR_X_MINIMUM` |
| BASIC WL | `BASIC_WL` | `Specification.FACTUR_X_BASIC_WL` |
| BASIC | `BASIC` | `Specification.FACTUR_X_BASIC` |
| EN 16931 (formerly COMFORT) | `EN16931` | `Specification.EN16931` |
| EXTENDED | `EXTENDED` | `Specification.FACTUR_X_EXTENDED` |
| XRECHNUNG | `XRECHNUNG` | `Specification.XRECHNUNG_3_0` |

<!-- snippet: profile -->
```java
byte[] basicWl = CiiWriter.create().profile(Profile.BASIC_WL).toBytes(invoice);
ValidationResult basicWlRules = BusinessRules.forProfile(Profile.BASIC_WL).check(invoice);
```

With a profile, `CiiWriter` writes only what the profile allows and names the profile in BT-24. faktur4j writes ZUGFeRD 2.x and Factur-X 1.0x (ZUGFeRD 2.5 / Factur-X 1.09); there is no version switch, and ZUGFeRD 1 is neither written nor read.

## Allowances, charges and credit notes

Mustang adds `Charge` and `Allowance` objects to the invoice or to an item. In faktur4j an allowance or charge on the whole invoice has its own VAT category and rate, as EN16931 asks; one on a line takes the VAT of its line:

<!-- snippet: allowances -->
```java
Invoice withAllowances = draft.toBuilder()
        .addAllowance(DocumentAllowanceCharge.builder()               // BG-20
                .amount(Amount.of("10.00"))
                .reason("Loyalty discount")
                .reasonCode("95")
                .vatCategory(VatCategory.STANDARD_RATE)
                .vatRate(Percentage.of("19"))
                .build())
        .addCharge(DocumentAllowanceCharge.builder()                  // BG-21
                .amount(Amount.of("5.90"))
                .reason("Shipping")
                .reasonCode("FC")
                .vatCategory(VatCategory.STANDARD_RATE)
                .vatRate(Percentage.of("19"))
                .build())
        .lines(Collections.singletonList(draft.lines().get(0).toBuilder()
                .addAllowance(LineAllowanceCharge.builder()           // BG-27
                        .amount(Amount.of("5.00"))
                        .reason("Display model")
                        .reasonCode("95")
                        .build())
                .build()))
        .build();
```

A percentage instead of an amount is given with `percentage(...)` and `baseAmount(...)`; `InvoiceCalculator` works out the amount.

Mustang writes a credit note with `setCreditNote()`. In faktur4j it is the type code: `typeCode("381")`. A corrected invoice is `typeCode("384")` with `addPrecedingInvoice(PrecedingInvoiceReference.of(number, date))`. `UblWriter` writes a credit note as a UBL `CreditNote` document.

## The command line

Both libraries come with a command line tool. faktur4j's also takes the invoice as JSON, so a program in any language can create invoices with it, and it runs as a REST server in the Docker image. See [cli.md](cli.md) and [rest-api.md](rest-api.md).

| Mustang action | faktur4j command |
|---|---|
| `combine` (PDF/A and XML to a hybrid PDF) | `faktur4j embed visual.pdf invoice.xml -o invoice.pdf` |
| `extract` | `faktur4j extract invoice.pdf -o invoice.xml` |
| `validate` | `faktur4j validate invoice.pdf` (exit code 1 if rules are broken; `--json` for a machine-readable result) |
| `visualize` | `faktur4j render invoice.xml -o invoice.pdf` |
| (none) | `faktur4j create invoice.json -o invoice.xml`, `faktur4j convert invoice.xml --to ubl` |

Received ZUGFeRD and Factur-X PDFs can also be checked on a web page without uploading them anywhere: see [the browser checker](browser-checker.md).

## What faktur4j does not do

Check these before you migrate, in case your application relies on one of them:

- **ZUGFeRD 1.** Neither read nor written, and there is no upgrade from ZUGFeRD 1 to 2.
- **Order-X.** Orders are not read.
- **EXTENDED-CTC-FR.** The French profile is not supported.
- **Ignoring PDF/A errors.** On purpose: the input must be PDF/A. Convert other PDFs first, see [Writing a hybrid PDF](#writing-a-hybrid-pdf).
- **Further PDF attachments.** Only the invoice XML is attached; supporting documents go into the invoice as BG-24.
- **HTML output** of the visible invoice.
- **Schema and Schematron validation at run time.** faktur4j checks the rules in code; use the KoSIT validator for the official Schematron.
- **All of EXTENDED.** The model holds EN16931 plus the EXTENDED terms that change the amounts (sub-lines and logistics service charges). Other EXTENDED content and the XRechnung extension are left out when an invoice is read; see [Limits](../README.md#limits).
- **XRechnung 4.0.** faktur4j follows XRechnung 3.0.
