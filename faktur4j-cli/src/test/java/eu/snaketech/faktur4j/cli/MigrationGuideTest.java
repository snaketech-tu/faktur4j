package eu.snaketech.faktur4j.cli;

import static org.assertj.core.api.Assertions.assertThat;

import eu.snaketech.faktur4j.cii.CiiReader;
import eu.snaketech.faktur4j.cii.CiiWriter;
import eu.snaketech.faktur4j.core.calc.InvoiceCalculator;
import eu.snaketech.faktur4j.core.io.XmlElement;
import eu.snaketech.faktur4j.core.io.XmlIo;
import eu.snaketech.faktur4j.core.model.Buyer;
import eu.snaketech.faktur4j.core.model.Contact;
import eu.snaketech.faktur4j.core.model.CreditTransfer;
import eu.snaketech.faktur4j.core.model.DeliveryInformation;
import eu.snaketech.faktur4j.core.model.DocumentAllowanceCharge;
import eu.snaketech.faktur4j.core.model.ElectronicAddress;
import eu.snaketech.faktur4j.core.model.Invoice;
import eu.snaketech.faktur4j.core.model.InvoiceLine;
import eu.snaketech.faktur4j.core.model.ItemInformation;
import eu.snaketech.faktur4j.core.model.LineAllowanceCharge;
import eu.snaketech.faktur4j.core.model.LineVatInformation;
import eu.snaketech.faktur4j.core.model.PaymentInstructions;
import eu.snaketech.faktur4j.core.model.PostalAddress;
import eu.snaketech.faktur4j.core.model.PriceDetails;
import eu.snaketech.faktur4j.core.model.ProcessControl;
import eu.snaketech.faktur4j.core.model.Profile;
import eu.snaketech.faktur4j.core.model.Seller;
import eu.snaketech.faktur4j.core.model.Specification;
import eu.snaketech.faktur4j.core.model.VatBreakdown;
import eu.snaketech.faktur4j.core.model.VatCategory;
import eu.snaketech.faktur4j.core.rules.BusinessRules;
import eu.snaketech.faktur4j.core.rules.Issue;
import eu.snaketech.faktur4j.core.rules.ValidationResult;
import eu.snaketech.faktur4j.core.types.Amount;
import eu.snaketech.faktur4j.core.types.CurrencyCode;
import eu.snaketech.faktur4j.core.types.Percentage;
import eu.snaketech.faktur4j.core.types.Quantity;
import eu.snaketech.faktur4j.core.types.UnitPrice;
import eu.snaketech.faktur4j.pdf.HybridPdfInspector;
import eu.snaketech.faktur4j.pdf.HybridPdfReader;
import eu.snaketech.faktur4j.pdf.HybridPdfWriter;
import eu.snaketech.faktur4j.pdf.check.HybridPdfCheck;
import eu.snaketech.faktur4j.pdf.check.HybridPdfReport;
import eu.snaketech.faktur4j.pdf.render.InvoiceRenderer;
import eu.snaketech.faktur4j.ubl.UblReader;
import eu.snaketech.faktur4j.ubl.UblWriter;
import eu.snaketech.faktur4j.verapdf.PdfAReport;
import eu.snaketech.faktur4j.verapdf.PdfAValidator;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.junit.jupiter.api.Test;

/**
 * The faktur4j examples of {@code docs/migrating-from-mustang.md}. Each example of the guide is marked
 * with {@code <!-- snippet: name -->} and must be the same, apart from indentation, as the region
 * {@code // snippet: name} of {@link #theExamplesOfTheGuideWork()}, which compiles and runs them.
 */
class MigrationGuideTest {

    private static final Path GUIDE = Paths.get("../docs/migrating-from-mustang.md");
    private static final Path SOURCE = Paths.get("src/test/java/eu/snaketech/faktur4j/cli/MigrationGuideTest.java");

    @Test
    void theExamplesOfTheGuideWork() throws IOException {
        // snippet: build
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
        // end snippet

        // snippet: write-xml
        Invoice invoice = InvoiceCalculator.en16931().calculate(draft);    // line amounts, VAT breakdown, totals
        ValidationResult result = BusinessRules.matching(invoice).check(invoice);
        if (!result.isValid()) {
            throw new IllegalStateException("Invoice breaks business rules: " + result.errors());
        }
        byte[] cii = CiiWriter.create().toBytes(invoice);                  // XRechnung, ZUGFeRD, Factur-X
        byte[] ubl = UblWriter.create().toBytes(invoice);                  // the same invoice as UBL
        // end snippet
        assertThat(result.issues()).isEmpty();

        // The PDF/A file that an application would bring along
        byte[] pdfA = InvoiceRenderer.create().render(invoice);

        // snippet: hybrid
        byte[] hybrid = HybridPdfWriter.create().embed(pdfA, cii);
        // end snippet

        // snippet: hybrid-rendered
        byte[] rendered = HybridPdfWriter.create().embed(InvoiceRenderer.create().render(invoice), cii);
        // end snippet
        assertThat(CiiReader.create().read(HybridPdfReader.create().extract(rendered).xml())).isEqualTo(invoice);

        // snippet: read
        Invoice fromPdf = CiiReader.create().read(HybridPdfReader.create().extract(hybrid).xml());
        Invoice fromCii = CiiReader.create().read(cii);
        Invoice fromUbl = UblReader.create().read(ubl);
        // end snippet
        assertThat(fromPdf).isEqualTo(invoice);
        assertThat(fromCii).isEqualTo(invoice);
        assertThat(fromUbl).isEqualTo(invoice);

        for (byte[] xml : new byte[][] {cii, ubl}) {
            // snippet: read-any
            XmlElement root = XmlIo.parse(new ByteArrayInputStream(xml));
            Invoice read = CiiReader.isCii(root) ? CiiReader.create().read(root)
                    : UblReader.isUbl(root) ? UblReader.create().read(root)
                    : null;    // neither CII nor UBL
            // end snippet
            assertThat(read).isEqualTo(invoice);
        }

        // snippet: totals
        Amount due = invoice.totals().amountDueForPayment();       // BT-115
        Amount vat = invoice.totals().totalVat();                  // BT-110
        for (VatBreakdown breakdown : invoice.vatBreakdowns()) {   // BG-23
            System.out.println(breakdown.category().code() + " " + breakdown.rate() + ": " + breakdown.taxAmount());
        }
        // end snippet
        assertThat(due).hasToString("119.00");
        assertThat(vat).hasToString("19.00");

        // snippet: validate
        ValidationResult rules = BusinessRules.matching(invoice).check(invoice);
        for (Issue issue : rules.issues()) {
            System.out.println(issue);        // [BR-CO-15] BG-22/BT-112: ...
        }

        // A hybrid PDF as a whole: the embedding, the business rules and the visible PDF against the XML
        HybridPdfReport report = HybridPdfCheck.create(root -> CiiReader.create().read(root))
                .check(HybridPdfInspector.create().inspect(hybrid));

        // PDF/A, with veraPDF (module faktur4j-verapdf)
        PdfAReport pdfAReport = PdfAValidator.create().validate(hybrid);
        // end snippet
        assertThat(rules.isValid()).isTrue();
        assertThat(report.issues()).isEmpty();
        assertThat(pdfAReport.isCompliant()).isTrue();

        // snippet: render
        byte[] pdf = InvoiceRenderer.create().locale(Locale.GERMANY).render(invoice);
        // end snippet
        assertThat(new String(pdf, 0, 8, StandardCharsets.ISO_8859_1)).startsWith("%PDF-");

        // snippet: profile
        byte[] basicWl = CiiWriter.create().profile(Profile.BASIC_WL).toBytes(invoice);
        ValidationResult basicWlRules = BusinessRules.forProfile(Profile.BASIC_WL).check(invoice);
        // end snippet
        assertThat(CiiReader.create().read(basicWl).processControl().specificationIdentifier())
                .isEqualTo(Specification.FACTUR_X_BASIC_WL);
        assertThat(basicWlRules.errors()).isEmpty();

        // snippet: allowances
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
        // end snippet
        Invoice calculated = InvoiceCalculator.en16931().calculate(withAllowances);
        assertThat(BusinessRules.matching(calculated).check(calculated).issues()).isEmpty();
        // 2 x 50.00 - 5.00 = 95.00; - 10.00 + 5.90 = 90.90; plus 19 % VAT (17.27)
        assertThat(calculated.totals().amountDueForPayment()).hasToString("108.17");
        assertThat(CiiReader.create().read(CiiWriter.create().toBytes(calculated))).isEqualTo(calculated);
    }

    @Test
    void theGuideShowsTheExamplesAsTheyAreTested() throws IOException {
        Map<String, String> guide = blocks(read(GUIDE),
                Pattern.compile("<!-- snippet: ([a-z-]+) -->\\n```java\\n(.*?)```", Pattern.DOTALL));
        Map<String, String> tested = blocks(read(SOURCE),
                Pattern.compile("// snippet: ([a-z-]+)\\n(.*?)\\n\\s*// end snippet", Pattern.DOTALL));

        assertThat(guide).isNotEmpty();
        assertThat(guide.keySet()).containsExactlyElementsOf(tested.keySet());
        guide.forEach((name, code) -> assertThat(code).as("snippet " + name).isEqualTo(tested.get(name)));
    }

    private static String read(Path path) throws IOException {
        return new String(Files.readAllBytes(path), StandardCharsets.UTF_8).replace("\r\n", "\n");
    }

    /** The named code blocks of a text, each without its common indentation and trailing blank lines. */
    private static Map<String, String> blocks(String text, Pattern pattern) {
        Map<String, String> blocks = new LinkedHashMap<>();
        Matcher matcher = pattern.matcher(text);
        while (matcher.find()) {
            String previous = blocks.put(matcher.group(1), dedent(matcher.group(2)));
            assertThat(previous).as("snippet " + matcher.group(1) + " appears twice").isNull();
        }
        return blocks;
    }

    private static String dedent(String code) {
        List<String> lines = new ArrayList<>();
        Collections.addAll(lines, code.split("\n", -1));
        while (!lines.isEmpty() && lines.get(lines.size() - 1).trim().isEmpty()) {
            lines.remove(lines.size() - 1);
        }
        int indent = Integer.MAX_VALUE;
        for (String line : lines) {
            if (!line.trim().isEmpty()) {
                indent = Math.min(indent, line.length() - line.replaceAll("^ +", "").length());
            }
        }
        StringBuilder out = new StringBuilder();
        for (String line : lines) {
            out.append(line.trim().isEmpty() ? "" : line.substring(indent)).append('\n');
        }
        return out.toString();
    }
}
