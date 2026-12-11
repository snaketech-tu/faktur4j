package eu.snaketech.faktur4j.pdf.render;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import eu.snaketech.faktur4j.cii.CiiReader;
import eu.snaketech.faktur4j.cii.CiiWriter;
import eu.snaketech.faktur4j.core.io.InvoiceFormatException;
import eu.snaketech.faktur4j.core.model.AdditionalDocument;
import eu.snaketech.faktur4j.core.model.Attachment;
import eu.snaketech.faktur4j.core.model.DocumentAllowanceCharge;
import eu.snaketech.faktur4j.core.model.Identifier;
import eu.snaketech.faktur4j.core.model.Invoice;
import eu.snaketech.faktur4j.core.model.InvoiceLine;
import eu.snaketech.faktur4j.core.model.InvoiceNote;
import eu.snaketech.faktur4j.core.model.ItemAttribute;
import eu.snaketech.faktur4j.core.model.ItemInformation;
import eu.snaketech.faktur4j.core.model.LineVatInformation;
import eu.snaketech.faktur4j.core.model.LogisticsServiceCharge;
import eu.snaketech.faktur4j.core.model.MimeCode;
import eu.snaketech.faktur4j.core.model.PostalAddress;
import eu.snaketech.faktur4j.core.model.PriceDetails;
import eu.snaketech.faktur4j.core.model.Seller;
import eu.snaketech.faktur4j.core.model.ThirdPartyPayment;
import eu.snaketech.faktur4j.core.model.VatCategory;
import eu.snaketech.faktur4j.core.samples.SampleInvoices;
import eu.snaketech.faktur4j.core.types.Amount;
import eu.snaketech.faktur4j.core.types.Percentage;
import eu.snaketech.faktur4j.core.types.Quantity;
import eu.snaketech.faktur4j.core.types.UnitPrice;
import eu.snaketech.faktur4j.pdf.HybridPdfReader;
import eu.snaketech.faktur4j.pdf.HybridPdfWriter;
import eu.snaketech.faktur4j.verapdf.PdfAReport;
import eu.snaketech.faktur4j.verapdf.PdfAValidator;
import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.io.UncheckedIOException;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.time.Instant;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.zip.CRC32;
import javax.imageio.ImageIO;
import org.apache.pdfbox.Loader;
import org.apache.pdfbox.cos.COSName;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDResources;
import org.apache.pdfbox.pdmodel.graphics.image.PDImageXObject;
import org.apache.pdfbox.text.PDFTextStripper;
import org.apache.pdfbox.text.TextPosition;
import org.junit.jupiter.api.Test;

class InvoiceRendererTest {

    private static final Instant TIME = Instant.parse("2026-12-04T10:15:30.123Z");
    private static final Invoice STANDARD = SampleInvoices.standard();
    private static final InvoiceRenderer RENDERER = InvoiceRenderer.create().creationTime(TIME);

    /** The rendered files are kept in build/rendered, to look at them. */
    private static byte[] keep(String name, byte[] pdf) throws IOException {
        Path directory = Paths.get("build", "rendered");
        Files.createDirectories(directory);
        Files.write(directory.resolve(name + ".pdf"), pdf);
        return pdf;
    }

    private static String text(byte[] pdf) throws IOException {
        try (PDDocument document = Loader.loadPDF(pdf)) {
            return new PDFTextStripper().getText(document);
        }
    }

    private static int pages(byte[] pdf) throws IOException {
        try (PDDocument document = Loader.loadPDF(pdf)) {
            return document.getNumberOfPages();
        }
    }

    private static void assertValidPdfA3b(String name, byte[] pdf) {
        PdfAReport report = PdfAValidator.create().validate(pdf);
        assertThat(report.failures()).as(name).isEmpty();
        assertThat(report.isCompliant()).as(name).isTrue();
        assertThat(report.flavour()).as(name).isEqualTo("3b");
    }

    private static byte[] logo(boolean transparent) throws IOException {
        BufferedImage image = new BufferedImage(240, 80, transparent ? BufferedImage.TYPE_INT_ARGB
                : BufferedImage.TYPE_INT_RGB);
        Graphics2D graphics = image.createGraphics();
        graphics.setColor(new Color(20, 90, 160));
        graphics.fillOval(10, 10, 220, 60);
        graphics.dispose();
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        ImageIO.write(image, transparent ? "png" : "jpg", out);
        return out.toByteArray();
    }

    @Test
    void everyValidSampleIsRenderedAsValidPdfA3bInEveryLanguage() throws IOException {
        for (Map.Entry<String, Invoice> sample : SampleInvoices.valid().entrySet()) {
            for (Locale locale : new Locale[] {Locale.GERMANY, Locale.UK, Locale.FRANCE}) {
                String name = sample.getKey() + "-" + locale.getLanguage();

                byte[] pdf = keep(name, RENDERER.locale(locale).render(sample.getValue()));

                assertValidPdfA3b(name, pdf);
                assertThat(text(pdf)).as(name).contains(sample.getValue().number())
                        .contains(sample.getValue().seller().name()).contains(sample.getValue().buyer().name());
            }
        }
    }

    @Test
    void theRenderedInvoiceBecomesAValidHybridInvoice() throws IOException {
        byte[] xml = CiiWriter.create().toBytes(STANDARD);

        byte[] hybrid = keep("hybrid", HybridPdfWriter.create().modificationTime(TIME)
                .embed(RENDERER.render(STANDARD), xml));

        assertValidPdfA3b("hybrid", hybrid);
        assertThat(CiiReader.create().read(HybridPdfReader.create().extract(hybrid).xml())).isEqualTo(STANDARD);
        assertThat(text(hybrid)).contains(STANDARD.number());
    }

    @Test
    void everyBusinessTermIsShown() throws IOException {
        Invoice invoice = SampleInvoices.everything();

        byte[] pdf = keep("everything-en", RENDERER.locale(Locale.UK).render(invoice));
        String text = text(pdf).replaceAll("\\s+", " ");

        assertValidPdfA3b("everything", pdf);
        assertThat(text).contains("Invoice INV-1", "2026-12-01", "2026-12-31", "04011000-12345-34", "PROJ-11",
                "CON-12", "PO-13", "SO-14", "RA-15", "DA-16", "LOT-17", "OBJ-18 (AWV)", "ACC-19", "30 days net",
                "Thank you", "Second note", "INV-0 (2026-11-01)", "INV-00", "2026-12-02", "Delivery date");
        assertThat(text).contains("Seller GmbH", "S-29", "4000001123452 (0088)", "HRB 12345 (0204)",
                "DE123456789", "12/345/67890", "Managing director: A. Person", "billing@seller.example (EM)",
                "Seller street 1", "Sales");
        assertThat(text).contains("Buyer AG", "B-46 (0088)", "FN 123 (0204)", "ATU12345678",
                "991-1234512345-06 (0204)", "Buyer street 2", "Purchasing", "Austria");
        assertThat(text).contains("Factoring Ltd", "P-60 (0088)", "P-61 (0204)", "Tax Rep BV", "NL123456789B01",
                "Rep street 3", "Warehouse", "LOC-71 (0088)", "Dock 4", "2026-11-30", "2026-11-01 \u2013 2026-11-30");
        assertThat(text).contains("SEPA credit transfer", "DE02 1203 0000 0000 2020 51", "BYLADEM1001", "12345-678",
                "Seller GmbH, second account", "1234", "A. Holder", "MANDATE-89", "DE98ZZZ09999999999",
                "DE75 5121 0800 1245 1261 99");
        assertThat(text).contains("Allowance: Discount (95), 10 % of 100.00 19 % -10.00",
                "Charge: Freight (FC), 10 % of 50.00 19 % 5.00");
        assertThat(text).contains("Sum of line net amounts 100.00 EUR", "Allowances -10.00 EUR",
                "Charges 5.00 EUR", "Total without VAT 95.00 EUR", "VAT 19 % on 95.00 EUR 18.05 EUR",
                "VAT in SEK 200.00 SEK", "Total with VAT 113.05 EUR", "Paid -13.05 EUR", "Amount due 100.00 EUR",
                "None (VATEX-EU-79-C)");
        assertThat(text).contains("TIMESHEET-1", "Timesheet", "https://example.com/timesheet.pdf", "timesheet.csv");
        assertThat(text).contains("1 Widget 2 pcs 50.00 19 % 100.00", "2 Sample 1 pcs 0.00 O 0.00", "A blue widget", "W-1", "B-W-1", "4012345678901 (0160)",
                "STI 2008 30192000", "TST 43211500", "China", "Colour: Blue", "Line note", "OBJ-128 (AWV)",
                "PO-13/1", "ACC-133", "2026-11-01 \u2013 2026-11-15", "Allowance: Line discount (95), 10 % of 10.00: -1.00",
                "Charge: Packing (ABL), 10 % of 10.00: 1.00", "Gross price: 55.00, Discount: 5.00");
        assertThat(text).contains("Page 1 of");

        byte[] german = keep("everything-de", RENDERER.locale(Locale.GERMANY).render(invoice));
        assertThat(text(german).replaceAll("\\s+", " ")).contains("Rechnung INV-1", "01.12.2026", "113,05 EUR",
                "Zahlbetrag 100,00 EUR", "Umsatzsteuer 19 % auf 95,00 EUR 18,05 EUR", "Seite 1 von", "\u00D6sterreich", "Stk.");
    }

    @Test
    void subLinesAndLogisticsChargesAreShown() throws IOException {
        byte[] pdf = RENDERER.render(SampleInvoices.extendedSubLines());

        assertValidPdfA3b("extended-sub-lines", pdf);
        String text = text(pdf).replaceAll("\\s+", " ");
        assertThat(text).contains("(150,00)", "Summe der Gruppe, nicht in der Rechnungssumme enthalten",
                "Teil von Position 1", "Zur Information, nicht in der Rechnungssumme enthalten",
                "Zuschlag: Fracht", "12,50");
        assertThat(text(RENDERER.locale(Locale.ENGLISH).render(SampleInvoices.extendedSubLines()))
                .replaceAll("\\s+", " ")).contains("(150.00)", "Group total, not included in the invoice total",
                "Part of item 1", "Charge: Fracht");
    }

    @Test
    void theLanguageFollowsTheSellerUnlessALocaleIsSet() throws IOException {
        Seller abroad = STANDARD.seller().toBuilder().postalAddress(STANDARD.seller().postalAddress().toBuilder()
                .countryCode("fr").build()).build();

        Seller italian = STANDARD.seller().toBuilder().postalAddress(STANDARD.seller().postalAddress().toBuilder()
                .countryCode("IT").build()).build();

        assertThat(text(RENDERER.render(STANDARD))).contains("Rechnungsnummer");
        assertThat(text(RENDERER.render(STANDARD.toBuilder().seller(abroad).build())))
                .contains("Num\u00e9ro de facture", "Facture " + STANDARD.number(),
                        STANDARD.issueDate().format(DateTimeFormatter.ofPattern("dd/MM/yyyy")));
        assertThat(text(RENDERER.render(STANDARD.toBuilder().seller(italian).build()))).contains("Invoice number");
        assertThat(text(RENDERER.render(STANDARD.toBuilder().seller(null).build()))).contains("Invoice number");
        assertThat(text(RENDERER.locale(Locale.ITALY).render(STANDARD))).contains("Invoice number");
        assertThat(text(RENDERER.locale(Locale.FRANCE).render(STANDARD))).contains("Num\u00e9ro de facture");
        assertThat(text(RENDERER.locale(Locale.GERMAN).render(STANDARD.toBuilder().seller(abroad).build())))
                .contains("Rechnungsnummer");
    }

    @Test
    void anEmptyInvoiceIsRendered() throws IOException {
        byte[] pdf = keep("empty", RENDERER.render(Invoice.builder().build()));

        assertValidPdfA3b("empty", pdf);
        assertThat(pages(pdf)).isEqualTo(1);
        assertThat(text(pdf)).contains("Invoice").contains("Page 1 of 1");

        Invoice bare = Invoice.builder().typeCode(" 381 ").addLine(InvoiceLine.builder().build())
                .seller(Seller.builder().build()).build();
        assertThat(text(RENDERER.render(bare))).contains("Credit note");
        assertThat(text(RENDERER.render(Invoice.builder().typeCode("262").build()))).contains("Credit note");
        assertThat(text(RENDERER.render(Invoice.builder().typeCode("999").build()))).contains("Invoice");
    }

    @Test
    void manyLinesRunOverSeveralPagesWithTheTableHeaderOnEach() throws IOException {
        List<InvoiceLine> lines = new ArrayList<InvoiceLine>();
        for (int i = 1; i <= 120; i++) {
            lines.add(STANDARD.lines().get(0).toBuilder().identifier(String.valueOf(i)).build());
        }
        Invoice invoice = STANDARD.toBuilder().lines(lines).build();

        byte[] pdf = keep("many-lines", RENDERER.locale(Locale.UK).render(invoice));

        assertValidPdfA3b("many-lines", pdf);
        int pages = pages(pdf);
        assertThat(pages).isGreaterThan(2);
        String text = text(pdf);
        assertThat(text.split("Description", -1)).hasSize(pages + 1);
        assertThat(text).contains("Page " + pages + " of " + pages);
        assertThat(text.split("Seller GmbH|" + java.util.regex.Pattern.quote(STANDARD.seller().name()), -1).length)
                .isGreaterThan(pages);
    }

    @Test
    void longAndUnusualTextIsWrappedCutAndReplaced() throws IOException {
        StringBuilder longWord = new StringBuilder();
        StringBuilder longText = new StringBuilder();
        for (int i = 0; i < 400; i++) {
            if (i < 100) {
                longWord.append("ABCDEFGHIJ");
            }
            longText.append("word").append(i).append(i % 50 == 49 ? "\n\n" : " ");
        }
        InvoiceLine line = STANDARD.lines().get(0);
        Invoice invoice = STANDARD.toBuilder()
                .addNote(InvoiceNote.of(longWord.toString()))
                .addNote(InvoiceNote.of("Tab\there, soft\u00ADhyphen, no\u00A0break, bell\u0007, CJK \u4E2D\u6587, "
                        + "emoji \uD83D\uDE00, Greek \u03A9, Cyrillic \u0416, lone \uD83D surrogate"))
                .paymentTerms("#SKONTO#TAGE=14#PROZENT=2.00#\n#SKONTO#TAGE=7#PROZENT=3.50#BASISBETRAG=100.00#\n"
                        + "30 Tage netto\n")
                .seller(STANDARD.seller().toBuilder().additionalLegalInformation(longText.toString()).build())
                .lines(java.util.Arrays.asList(line.toBuilder().item(ItemInformation.builder()
                        .name(longText.toString()).description(longText.toString()).build()).build()))
                .build();

        assertThatThrownBy(() -> RENDERER.render(invoice)).isInstanceOf(InvoiceFormatException.class);
        byte[] pdf = keep("long-text", RENDERER.replaceMissingGlyphs(true).render(invoice));
        String text = text(pdf);

        assertValidPdfA3b("long-text", pdf);
        assertThat(pages(pdf)).isGreaterThan(1);
        assertThat(text.replaceAll("[ \\r\\n]+", " ")).contains("Tab here, softhyphen, no break, bell, CJK ??, emoji ?, Greek \u03A9, "
                + "Cyrillic \u0416, lone surrogate");
        assertThat(text).contains("2 % Skonto bei Zahlung innerhalb von 14 Tagen",
                "3,5 % Skonto auf 100,00 EUR bei Zahlung innerhalb von 7 Tagen", "30 Tage netto");
        assertThat(text).doesNotContain("#SKONTO#");
        assertThat(text.replaceAll("\\s+", "")).contains(longWord.toString());
        assertThat(text).contains("word399");
    }

    @Test
    void aCharacterTheFontsCannotDrawIsNotLostSilently() throws IOException {
        Invoice chinese = STANDARD.toBuilder().buyer(STANDARD.buyer().toBuilder()
                .name("\u5317\u4EAC\u8D38\u6613\u6709\u9650\u516C\u53F8").build())
                .addNote(InvoiceNote.of("Prices in \u20B9 and \u20BA")).build();

        assertThatThrownBy(() -> RENDERER.render(chinese)).isInstanceOf(InvoiceFormatException.class)
                .hasMessageStartingWith("The invoice has characters that the fonts have no glyph for: "
                        + "\u20B9 (U+20B9), \u20BA (U+20BA), \u4EAC (U+4EAC), ")
                .hasMessageEndingWith(", ... Set fonts that have them with InvoiceRenderer.fonts, or draw them as "
                        + "question marks with InvoiceRenderer.replaceMissingGlyphs(true).");
        OutputStream untouched = new OutputStream() {
            @Override
            public void write(int b) {
                throw new AssertionError("Nothing may be written.");
            }
        };
        assertThatThrownBy(() -> RENDERER.render(chinese, untouched)).isInstanceOf(InvoiceFormatException.class);

        String replaced = text(RENDERER.replaceMissingGlyphs(true).render(chinese));
        assertThat(replaced).contains("????????", "Prices in ? and ?");
        assertThat(RENDERER.replaceMissingGlyphs(true).replaceMissingGlyphs(false).render(STANDARD))
                .isEqualTo(RENDERER.render(STANDARD));
        // Greek, Cyrillic and the euro are in the font.
        assertThat(text(RENDERER.render(STANDARD.toBuilder().addNote(InvoiceNote.of("\u03A9 \u0416 \u20AC")).build())))
                .contains("\u03A9 \u0416 \u20AC");
    }

    @Test
    void noTextIsDrawnOverOtherText() throws IOException {
        InvoiceLine wide = STANDARD.lines().get(0).toBuilder()
                .identifier("2026-0001-000123")
                .quantity(Quantity.of("1234567.8901"))
                .unitCode("XLONGUNITCODE")
                .price(PriceDetails.builder().netPrice(UnitPrice.of("123456789.1234")).build())
                .vat(LineVatInformation.of(VatCategory.STANDARD_RATE, Percentage.of("19.25")))
                .netAmount(Amount.of("1234567890123.45"))
                .build();
        List<InvoiceLine> lines = new ArrayList<InvoiceLine>();
        for (int i = 0; i < 40; i++) {
            lines.add(wide.toBuilder().identifier(wide.identifier() + "-" + i).build());
        }
        StringBuilder address = new StringBuilder();
        for (int i = 0; i < 45; i++) {
            address.append("Zeile ").append(i).append('\n');
        }
        Invoice invoice = STANDARD.toBuilder()
                .lines(lines)
                .addAllowance(DocumentAllowanceCharge.builder().amount(Amount.of("9876543210987.65"))
                        .vatCategory(VatCategory.STANDARD_RATE).vatRate(Percentage.of("19.25"))
                        .reason("Rabatt").build())
                .buyer(STANDARD.buyer().toBuilder().postalAddress(STANDARD.buyer().postalAddress().toBuilder()
                        .addressLine1(address.toString()).build()).build())
                .build();

        for (Locale locale : new Locale[] {Locale.GERMANY, Locale.UK, Locale.FRANCE}) {
            byte[] pdf = keep("wide-" + locale.getLanguage(), RENDERER.locale(locale).render(invoice));

            assertValidPdfA3b("wide", pdf);
            assertNoGlyphsOverlap(pdf);
            assertThat(text(pdf).replaceAll("\\s+", "")).contains("XLONGUN", "ITCODE", "Zeile28...")
                    .doesNotContain("Zeile29");
        }
        // Numbers of a size real invoices have get the room they need and are not wrapped.
        InvoiceLine large = wide.toBuilder().quantity(Quantity.of("12345.678"))
                .price(PriceDetails.builder().netPrice(UnitPrice.of("123456.1234")).build())
                .netAmount(Amount.of("1524157763.20")).build();
        byte[] pdf = RENDERER.render(STANDARD.toBuilder().lines(java.util.Arrays.asList(large, large)).build());
        assertNoGlyphsOverlap(pdf);
        assertThat(text(pdf)).contains("12.345,678", "123.456,1234", "1.524.157.763,20");
        for (Map.Entry<String, Invoice> sample : SampleInvoices.valid().entrySet()) {
            assertNoGlyphsOverlap(RENDERER.render(sample.getValue()));
        }
        assertNoGlyphsOverlap(RENDERER.render(SampleInvoices.everything()));
    }

    /** Fails if two glyphs on a page cover each other. */
    private static void assertNoGlyphsOverlap(byte[] pdf) throws IOException {
        List<List<TextPosition>> pages = new ArrayList<List<TextPosition>>();
        try (PDDocument document = Loader.loadPDF(pdf)) {
            new PDFTextStripper() {
                @Override
                protected void startPage(org.apache.pdfbox.pdmodel.PDPage page) {
                    pages.add(new ArrayList<TextPosition>());
                }

                @Override
                protected void processTextPosition(TextPosition glyph) {
                    if (!glyph.getUnicode().trim().isEmpty()) {
                        pages.get(pages.size() - 1).add(glyph);
                    }
                }
            }.getText(document);
        }
        for (List<TextPosition> glyphs : pages) {
            for (int i = 0; i < glyphs.size(); i++) {
                for (int j = i + 1; j < glyphs.size(); j++) {
                    TextPosition a = glyphs.get(i);
                    TextPosition b = glyphs.get(j);
                    boolean across = a.getXDirAdj() + a.getWidthDirAdj() - 0.1f > b.getXDirAdj()
                            && b.getXDirAdj() + b.getWidthDirAdj() - 0.1f > a.getXDirAdj();
                    boolean down = top(a) < bottom(b) && top(b) < bottom(a);
                    assertThat(across && down).as("'%s' at %.1f, %.1f and '%s' at %.1f, %.1f", a.getUnicode(),
                            a.getXDirAdj(), a.getYDirAdj(), b.getUnicode(), b.getXDirAdj(), b.getYDirAdj()).isFalse();
                }
            }
        }
    }

    /** The top of a glyph, measured from the top of the page: its cap height above the baseline. */
    private static float top(TextPosition glyph) {
        return glyph.getYDirAdj() - 0.72f * glyph.getFontSizeInPt();
    }

    private static float bottom(TextPosition glyph) {
        return glyph.getYDirAdj() + 0.2f * glyph.getFontSizeInPt();
    }

    @Test
    void longNamesAreShortenedVisiblyWhereTheFooterShowsThemInFull() throws IOException {
        StringBuilder name = new StringBuilder();
        for (int i = 0; i < 30; i++) {
            name.append("Firmenname").append(i).append(' ');
        }
        Invoice invoice = STANDARD.toBuilder().seller(STANDARD.seller().toBuilder().name(name.toString().trim())
                .tradingName(name.toString().trim().toUpperCase(Locale.ROOT)).build()).build();

        byte[] pdf = keep("long-seller", RENDERER.render(invoice));

        assertValidPdfA3b("long-seller", pdf);
        assertNoGlyphsOverlap(pdf);
        String text = text(pdf).replaceAll("\\s+", " ");
        assertThat(text).contains("...", "Firmenname29", "FIRMENNAME29");
    }

    @Test
    void theTermsThatWereLeftOutBeforeAreShown() throws IOException {
        Invoice standard = STANDARD;
        InvoiceLine line = standard.lines().get(0).toBuilder()
                .note("Vertragsgemäß").noteSubjectCode("AAI").noteContentCode("ST1")
                .vat(LineVatInformation.of(VatCategory.STANDARD_RATE, Percentage.of("19"))
                        .withExemption("Steuerfrei nach Paragraf 4", "VATEX-EU-132"))
                .item(standard.lines().get(0).item().toBuilder()
                        .addAttribute(ItemAttribute.of("Farbe", "Rot").withTypeCode("COL")).build())
                .build();
        Invoice invoice = standard.toBuilder()
                .typeCode("393")
                .lines(java.util.Arrays.asList(line))
                .addNote(InvoiceNote.of("Lieferung frei Haus", "AAK"))
                .addAllowance(DocumentAllowanceCharge.builder().amount(Amount.of("5.00"))
                        .baseAmount(Amount.of("100.00")).reason("Treue").vatCategory(VatCategory.EXEMPT)
                        .vatRate(Percentage.of("0")).vatExemptionReason("Befreit").vatExemptionReasonCode("VATEX-EU-79-C")
                        .build())
                .addLogisticsServiceCharge(LogisticsServiceCharge.of("Fracht", Amount.of("7.00"), VatCategory.EXEMPT,
                        Percentage.of("0")).withVatExemption("Frei", "VATEX-EU-F"))
                .addThirdPartyPayment(ThirdPartyPayment.of("Gutschein", Amount.of("3.00"), "Bonus"))
                .addAdditionalDocument(AdditionalDocument.builder().reference("ANL-1")
                        .attachment(Attachment.of(new byte[] {1}, MimeCode.PDF, "anlage.pdf")).build())
                .paymentInstructions(standard.paymentInstructions().toBuilder().paymentMeansText("Bank").build())
                .totals(standard.totals().toBuilder().totalVat(Amount.of("99.99")).build())
                .build();

        byte[] pdf = keep("terms", RENDERER.render(invoice));

        assertValidPdfA3b("terms", pdf);
        String text = text(pdf).replaceAll("\\s+", " ");
        assertThat(text).contains("AAK: Lieferung frei Haus", "Dokumentart 393", "AAI, ST1: Vertragsgem\u00e4\u00df",
                "Steuerfrei nach Paragraf 4 (VATEX-EU-132)", "Farbe: Rot (COL)",
                "Nachlass: Treue, Basisbetrag 100,00, Befreit (VATEX-EU-79-C)", "Zuschlag: Fracht, Frei (VATEX-EU-F)",
                "Bonus (Gutschein)", "anlage.pdf (application/pdf)", "Bank (" + standard.paymentInstructions()
                        .paymentMeansTypeCode() + ")", "Umsatzsteuer 99,99 EUR");
    }

    @Test
    void nothingOfThePartiesIsDroppedWhereSpaceIsShort() throws IOException {
        StringBuilder longName = new StringBuilder();
        for (int i = 0; i < 40; i++) {
            longName.append("Abteilung").append(i).append(' ');
        }
        Seller.Builder seller = STANDARD.seller().toBuilder()
                .tradingName("Handelsname")
                .taxRegistrationIdentifier("12/345/67890")
                .additionalLegalInformation("Gesch\u00E4ftsf\u00FChrerin: A. Person")
                .postalAddress(PostalAddress.builder().addressLine1("Zeile1").addressLine2("Zeile2")
                        .addressLine3("Zeile3").postCode("10115").city("Berlin").countrySubdivision("Bundesland")
                        .countryCode("DE").build());
        for (int i = 0; i < 12; i++) {
            seller.addIdentifier(Identifier.of("KENNUNG-" + i, "0088"));
        }
        Invoice invoice = STANDARD.toBuilder()
                .seller(seller.build())
                .buyer(STANDARD.buyer().toBuilder().name(longName.toString().trim()).build())
                .paymentTerms("#SKONTO#TAGE=14#PROZENT=" + longName.toString().replaceAll("\\D", "") + ".00#\n")
                .build();

        byte[] pdf = keep("long-parties", RENDERER.render(invoice));
        String text = text(pdf).replaceAll("\\s+", " ");

        assertValidPdfA3b("long-parties", pdf);
        assertThat(text).contains("Handelsname", "Zeile1", "Zeile2", "Zeile3", "Bundesland", "Deutschland",
                "12/345/67890", "KENNUNG-0 (0088)", "KENNUNG-11 (0088)", "A. Person", "Abteilung0", "Abteilung39");
        // A cash discount with numbers beyond any amount is shown as it is written.
        assertThat(text).contains("#SKONTO#TAGE=14#PROZENT=");
    }

    @Test
    void letterPairsThatHaveLigaturesAreDrawnLetterByLetter() throws IOException {
        // Glyph substitution is switched off for Latin fonts, so no pair may turn into a ligature.
        Invoice invoice = STANDARD.toBuilder()
                .addNote(InvoiceNote.of("Pfiffige Kaffeefilter, flach gefaltet"))
                .build();

        byte[] pdf = keep("ligatures", RENDERER.render(invoice));

        assertValidPdfA3b("ligatures", pdf);
        assertThat(text(pdf)).contains("Pfiffige Kaffeefilter, flach gefaltet");
        List<String> glyphs = new ArrayList<>();
        try (PDDocument document = Loader.loadPDF(pdf)) {
            new PDFTextStripper() {
                @Override
                protected void processTextPosition(TextPosition glyph) {
                    glyphs.add(glyph.getUnicode());
                    super.processTextPosition(glyph);
                }
            }.getText(document);
        }
        // Every drawn glyph stands for one character; a ligature would stand for two.
        assertThat(glyphs).isNotEmpty().allMatch(glyph -> glyph.length() == 1);
    }

    @Test
    void aLogoAndOwnFontsAreUsed() throws IOException {
        byte[] font;
        try (InputStream in = PDDocument.class.getResourceAsStream(
                "/org/apache/pdfbox/resources/ttf/LiberationSans-Regular.ttf")) {
            ByteArrayOutputStream buffer = new ByteArrayOutputStream();
            byte[] chunk = new byte[8192];
            for (int n = in.read(chunk); n >= 0; n = in.read(chunk)) {
                buffer.write(chunk, 0, n);
            }
            font = buffer.toByteArray();
        }
        byte[] plain = RENDERER.render(STANDARD);

        byte[] png = keep("logo-png", RENDERER.logo(logo(true)).fonts(font, font).render(STANDARD));
        byte[] jpeg = keep("logo-jpeg", RENDERER.logo(logo(false)).fonts(font, null).render(STANDARD));

        assertValidPdfA3b("logo-png", png);
        assertValidPdfA3b("logo-jpeg", jpeg);
        // A JPEG logo is embedded as the JPEG file it is, a PNG logo without loss.
        assertThat(logoFilter(png)).isEqualTo(COSName.FLATE_DECODE);
        assertThat(logoFilter(jpeg)).isEqualTo(COSName.DCT_DECODE);
        assertThat(jpeg.length - plain.length).isLessThan(logo(false).length + 2048);
        assertThat(png.length).isGreaterThan(plain.length);
        assertThat(text(png)).isEqualTo(text(plain));
        assertThat(RENDERER.logo(logo(true)).logo(null).render(STANDARD)).isEqualTo(plain);
        try (PDDocument document = Loader.loadPDF(png)) {
            assertThat(document.getPage(0).getResources().getXObjectNames()).hasSize(1);
        }
    }

    @Test
    void aGreyJpegLogoIsEmbeddedAsItIs() throws IOException {
        BufferedImage grey = new BufferedImage(120, 40, BufferedImage.TYPE_BYTE_GRAY);
        Graphics2D graphics = grey.createGraphics();
        graphics.setColor(Color.GRAY);
        graphics.fillRect(10, 10, 100, 20);
        graphics.dispose();
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        ImageIO.write(grey, "jpg", out);

        byte[] pdf = keep("logo-grey-jpeg", RENDERER.logo(out.toByteArray()).render(STANDARD));

        assertValidPdfA3b("logo-grey-jpeg", pdf);
        assertThat(logoFilter(pdf)).isEqualTo(COSName.DCT_DECODE);
    }

    private static COSName logoFilter(byte[] pdf) throws IOException {
        try (PDDocument document = Loader.loadPDF(pdf)) {
            PDResources resources = document.getPage(0).getResources();
            COSName name = resources.getXObjectNames().iterator().next();
            return (COSName) ((PDImageXObject) resources.getXObject(name)).getCOSObject()
                    .getDictionaryObject(COSName.FILTER);
        }
    }

    @Test
    void aLogoThatClaimsAHugeSizeIsRefusedBeforeItsPixelsAreDecoded() throws IOException {
        // 100000 by 100000 pixels would need 40 GB once decoded; the file has a few bytes.
        byte[] huge = pngHeaderOnly(100_000, 100_000);
        byte[] largest = pngHeaderOnly(InvoiceRenderer.MAX_LOGO_SIDE + 1, 1);

        assertThatThrownBy(() -> RENDERER.logo(huge)).isInstanceOf(IllegalArgumentException.class)
                .hasMessage("The logo is 100000 by 100000 pixels; at most 4000 by 4000 are allowed.");
        assertThatThrownBy(() -> RENDERER.logo(largest)).isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("at most 4000 by 4000");
        assertThatThrownBy(() -> RENDERER.logo(new byte[] {1, 2, 3})).isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("use PNG or JPEG");
    }

    /** A PNG signature and an image header chunk, without any pixel data. */
    private static byte[] pngHeaderOnly(int width, int height) {
        ByteBuffer header = ByteBuffer.allocate(17);
        header.put("IHDR".getBytes(StandardCharsets.US_ASCII)).putInt(width).putInt(height)
                .put((byte) 8).put((byte) 0).put((byte) 0).put((byte) 0).put((byte) 0);
        CRC32 crc = new CRC32();
        crc.update(header.array(), 0, 17);
        ByteBuffer png = ByteBuffer.allocate(8 + 4 + 17 + 4);
        png.put(new byte[] {(byte) 0x89, 'P', 'N', 'G', '\r', '\n', 0x1a, '\n'});
        png.putInt(13).put(header.array()).putInt((int) crc.getValue());
        return png.array();
    }

    @Test
    void theOutputIsTheSameBytesForAFixedCreationTime() throws IOException {
        assertThat(RENDERER.render(STANDARD)).isEqualTo(RENDERER.render(STANDARD));
        assertThat(InvoiceRenderer.create().creationTime(TIME.plusSeconds(1)).render(STANDARD))
                .isNotEqualTo(RENDERER.render(STANDARD));

        byte[] now = InvoiceRenderer.create().render(STANDARD);
        assertValidPdfA3b("now", now);
        try (PDDocument document = Loader.loadPDF(RENDERER.render(STANDARD))) {
            assertThat(document.getDocumentInformation().getTitle()).isEqualTo("Rechnung " + STANDARD.number());
            assertThat(document.getDocumentInformation().getAuthor()).isEqualTo(STANDARD.seller().name());
            assertThat(document.getDocumentInformation().getCreationDate().toInstant())
                    .isEqualTo(Instant.parse("2026-12-04T10:15:30Z"));
            assertThat(document.getDocumentCatalog().getLanguage()).isEqualTo("de-DE");
        }
    }

    @Test
    void theMetadataHoldsOnlyWhatXmlCanHold() throws IOException {
        Invoice invoice = STANDARD.toBuilder().number("A&B <1>\u0001\n2").seller(STANDARD.seller().toBuilder()
                .name("M\u00FCller & S\u00F6hne <GmbH>").build()).build();

        byte[] pdf = RENDERER.locale(Locale.UK).render(invoice);

        assertValidPdfA3b("metadata", pdf);
        try (PDDocument document = Loader.loadPDF(pdf)) {
            assertThat(document.getDocumentInformation().getTitle()).isEqualTo("Invoice A&B <1> 2");
            assertThat(document.getDocumentInformation().getAuthor()).isEqualTo("M\u00FCller & S\u00F6hne <GmbH>");
        }
        assertValidPdfA3b("metadata-hybrid", HybridPdfWriter.create().embed(pdf, CiiWriter.create().toBytes(STANDARD)));
    }

    @Test
    void refusesWhatItCannotUse() {
        assertThatThrownBy(() -> RENDERER.render(null)).isInstanceOf(NullPointerException.class);
        assertThatThrownBy(() -> RENDERER.render(STANDARD, null)).isInstanceOf(NullPointerException.class);
        assertThatThrownBy(() -> RENDERER.locale(null)).isInstanceOf(NullPointerException.class);
        assertThatThrownBy(() -> RENDERER.creationTime(null)).isInstanceOf(NullPointerException.class);
        assertThatThrownBy(() -> RENDERER.fonts(null, null)).isInstanceOf(NullPointerException.class);
        assertThatThrownBy(() -> RENDERER.fonts(new byte[] {1, 2, 3}, null))
                .isInstanceOf(IllegalArgumentException.class).hasMessageContaining("font");
        assertThatThrownBy(() -> RENDERER.logo(new byte[] {1, 2, 3}))
                .isInstanceOf(IllegalArgumentException.class).hasMessageContaining("logo");
        OutputStream broken = new OutputStream() {
            @Override
            public void write(int b) throws IOException {
                throw new IOException("disk full");
            }
        };
        assertThatThrownBy(() -> RENDERER.render(STANDARD, broken)).isInstanceOf(UncheckedIOException.class)
                .hasMessageContaining("disk full");
    }
}
