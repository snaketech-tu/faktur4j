package eu.snaketech.faktur4j.pdf.render;

import eu.snaketech.faktur4j.core.io.InvoiceFormatException;
import eu.snaketech.faktur4j.core.model.Invoice;
import eu.snaketech.faktur4j.core.model.PostalAddress;
import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.color.ColorSpace;
import java.awt.color.ICC_Profile;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.time.format.DateTimeFormatter;
import java.time.temporal.ChronoUnit;
import java.util.Arrays;
import java.util.Calendar;
import java.util.GregorianCalendar;
import java.util.HashSet;
import java.util.Iterator;
import java.util.Locale;
import java.util.Objects;
import java.util.Set;
import java.util.TimeZone;
import javax.imageio.ImageIO;
import javax.imageio.ImageReader;
import javax.imageio.stream.ImageInputStream;
import org.apache.fontbox.ttf.TTFParser;
import org.apache.fontbox.ttf.TrueTypeFont;
import org.apache.fontbox.ttf.model.GsubData;
import org.apache.fontbox.ttf.model.Language;
import org.apache.pdfbox.io.RandomAccessReadBuffer;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDDocumentInformation;
import org.apache.pdfbox.pdmodel.common.PDMetadata;
import org.apache.pdfbox.pdmodel.font.PDFont;
import org.apache.pdfbox.pdmodel.font.PDType0Font;
import org.apache.pdfbox.pdmodel.graphics.color.PDOutputIntent;
import org.apache.pdfbox.pdmodel.graphics.image.JPEGFactory;
import org.apache.pdfbox.pdmodel.graphics.image.LosslessFactory;
import org.apache.pdfbox.pdmodel.graphics.image.PDImageXObject;

/**
 * Renders the visible form of an invoice: an A4 document in PDF/A-3b with letterhead, address,
 * references, the invoice lines, the totals, the payment details and the details of the seller.
 *
 * <p>The result shows every business term of the invoice that is set, so it can be the visible part
 * of a hybrid invoice: hand it to {@link eu.snaketech.faktur4j.pdf.HybridPdfWriter} together with
 * the XML of the same invoice. The exceptions are the technical identifiers of the business process
 * and the specification (BT-23, BT-24), and attached files (BT-125), which are named but not shown.
 * Where the letterhead or the return address above the address window have too little room for the
 * seller's name or address, they are shortened, ending in "...", as the footer shows the seller in
 * full; so is a buyer address longer than the 30 lines of the address window. A column of the line
 * table is as wide as what it holds, within a limit, and wraps what is wider.
 *
 * <pre>{@code
 * byte[] pdf = InvoiceRenderer.create().render(invoice);
 * byte[] hybrid = HybridPdfWriter.create().embed(pdf, CiiWriter.create().toBytes(invoice));
 * }</pre>
 *
 * <p>The renderer does not calculate and does not check the business rules; it shows the invoice
 * as it is, also an incomplete one. The texts are German, French or English and numbers and
 * dates follow the locale, see {@link #locale(Locale)}. The fonts are embedded. Without fonts of
 * your own the renderer uses Liberation Sans, which comes with PDFBox and covers Latin, Greek and
 * Cyrillic, but not, for example, Chinese, Japanese or Arabic. An invoice with a character that the
 * fonts have no glyph for is refused, so that the visible invoice cannot differ from the XML
 * unnoticed; set {@link #fonts(byte[], byte[]) fonts} that have it, or let such characters be drawn as
 * question marks with {@link #replaceMissingGlyphs(boolean)}. Text that runs from right to left or
 * needs shaping is not supported.
 *
 * <p>The layout is one fixed design in colour and grey: a logo, no letterhead of your own, no QR
 * code for payment (such as the GiroCode of the EPC) and no marks for folding and punching. It is
 * modelled on DIN 5008 (the address field fits the window of a C5/6 or DL envelope) but does not
 * claim to follow it. Where an invoice needs more, draw it with the tool you design documents with,
 * as PDF/A, and hand that to {@code HybridPdfWriter}.
 *
 * <p>Instances are immutable and can be shared between threads.
 */
public final class InvoiceRenderer {

    private static final String DEFAULT_FONT = "/org/apache/pdfbox/resources/ttf/LiberationSans-Regular.ttf";
    private static final String PRODUCER = "faktur4j";
    private static final String COLOUR_PROFILE = "sRGB IEC61966-2.1";
    /** The countries whose invoices are rendered in German unless a locale is set. */
    private static final Set<String> GERMAN_SPEAKING = new HashSet<String>(Arrays.asList("DE", "AT", "CH", "LI"));
    /** The countries whose invoices are rendered in French unless a locale is set. */
    private static final Set<String> FRENCH_SPEAKING = new HashSet<String>(Arrays.asList("FR", "MC"));
    private static final InvoiceRenderer DEFAULT = new InvoiceRenderer(null, null, null, null, null, false);

    private final Locale locale;
    private final byte[] regularFont;
    private final byte[] boldFont;
    /** The largest width and height of a logo in pixels; the logo is drawn at most 60 mm wide. */
    static final int MAX_LOGO_SIDE = 4000;

    private final Logo logo;
    private final Instant creationTime;
    private final boolean replaceMissingGlyphs;

    private InvoiceRenderer(Locale locale, byte[] regularFont, byte[] boldFont, Logo logo,
            Instant creationTime, boolean replaceMissingGlyphs) {
        this.locale = locale;
        this.regularFont = regularFont;
        this.boldFont = boldFont;
        this.logo = logo;
        this.creationTime = creationTime;
        this.replaceMissingGlyphs = replaceMissingGlyphs;
    }

    /**
     * Returns a renderer with the default settings: the language follows the country of the
     * seller, the font is Liberation Sans, and there is no logo.
     *
     * @return the shared renderer
     */
    public static InvoiceRenderer create() {
        return DEFAULT;
    }

    /**
     * Returns a renderer like this one that writes for a locale. The texts are German for a German
     * locale, French for a French one and English for every other; numbers follow the locale; dates
     * are written as {@code 31.12.2026} in German, as {@code 31/12/2026} in French and as
     * {@code 2026-12-31} otherwise.
     *
     * <p>Without a locale, an invoice of a seller in Germany, Austria, Switzerland or Liechtenstein
     * is rendered for {@link Locale#GERMANY}, one of a seller in France or Monaco for
     * {@link Locale#FRANCE} and every other for {@link Locale#UK}.
     *
     * @param newLocale the locale
     * @return the renderer
     * @throws NullPointerException if the locale is {@code null}
     */
    public InvoiceRenderer locale(Locale newLocale) {
        Objects.requireNonNull(newLocale, "Locale must not be null");
        return new InvoiceRenderer(newLocale, regularFont, boldFont, logo, creationTime, replaceMissingGlyphs);
    }

    /**
     * Returns a renderer like this one that uses your fonts, for a corporate design or for scripts
     * that Liberation Sans does not cover. The fonts are embedded in every rendered invoice, so
     * their licence has to allow that. Ligatures of a font of the Latin script are not used.
     *
     * @param regular a TrueType font file ({@code .ttf}, or {@code .otf} with TrueType outlines)
     * @param bold the bold font of the same family, or {@code null} to thicken the regular one
     * @return the renderer
     * @throws NullPointerException if the regular font is {@code null}
     * @throws IllegalArgumentException if a font cannot be read or does not allow embedding
     */
    public InvoiceRenderer fonts(byte[] regular, byte[] bold) {
        Objects.requireNonNull(regular, "Regular font must not be null");
        try (PDDocument probe = new PDDocument()) {
            font(probe, regular);
            if (bold != null) {
                font(probe, bold);
            }
        } catch (IOException | RuntimeException e) {
            throw new IllegalArgumentException("The font cannot be used: " + e.getMessage(), e);
        }
        return new InvoiceRenderer(locale, regular.clone(), bold == null ? null : bold.clone(), logo, creationTime,
                replaceMissingGlyphs);
    }

    /**
     * Returns a renderer like this one that shows a logo at the top right of the first page. The
     * logo is scaled to fit 60 by 22 millimetres; transparent parts become white. A JPEG image is
     * embedded as it is, so it keeps the size of its file; a PNG image is embedded with lossless
     * compression.
     *
     * @param image a PNG or JPEG image of at most 4000 by 4000 pixels, or {@code null} for no logo
     * @return the renderer
     * @throws IllegalArgumentException if the image cannot be read or is larger than that
     */
    public InvoiceRenderer logo(byte[] image) {
        return new InvoiceRenderer(locale, regularFont, boldFont, image == null ? null : decode(image), creationTime,
                replaceMissingGlyphs);
    }

    /**
     * Returns a renderer like this one that writes a fixed creation time, which makes the output
     * the same bytes for the same invoice. Without it the renderer writes the current time.
     *
     * @param time the creation time; fractions of a second are dropped
     * @return the renderer
     * @throws NullPointerException if the time is {@code null}
     */
    public InvoiceRenderer creationTime(Instant time) {
        Objects.requireNonNull(time, "Creation time must not be null");
        return new InvoiceRenderer(locale, regularFont, boldFont, logo, time.truncatedTo(ChronoUnit.SECONDS),
                replaceMissingGlyphs);
    }

    /**
     * Returns a renderer like this one that draws a character its fonts have no glyph for as a
     * question mark ({@code true}), or that refuses an invoice with such a character
     * ({@code false}, the default).
     *
     * <p>A question mark in place of a name or an amount makes the visible invoice differ from the
     * XML, which {@code VisibleContentCheck} then reports. Replacing is meant for invoices whose
     * free texts may hold a character no font of yours has, such as an emoji in a note.
     *
     * @param replace whether to replace such characters
     * @return the renderer
     */
    public InvoiceRenderer replaceMissingGlyphs(boolean replace) {
        return new InvoiceRenderer(locale, regularFont, boldFont, logo, creationTime, replace);
    }

    /**
     * Renders an invoice.
     *
     * @param invoice the invoice
     * @return the PDF, valid PDF/A-3b
     * @throws NullPointerException if the invoice is {@code null}
     * @throws InvoiceFormatException if the invoice has a character that the fonts have no glyph
     *         for, unless {@link #replaceMissingGlyphs(boolean)} lets it be replaced
     */
    public byte[] render(Invoice invoice) {
        ByteArrayOutputStream out = new ByteArrayOutputStream(64 * 1024);
        render(invoice, out);
        return out.toByteArray();
    }

    /**
     * Renders an invoice to a stream.
     *
     * @param invoice the invoice
     * @param out where to write the PDF; it is not closed
     * @throws NullPointerException if an argument is {@code null}
     * @throws InvoiceFormatException if the invoice has a character that the fonts have no glyph
     *         for, unless {@link #replaceMissingGlyphs(boolean)} lets it be replaced; nothing is written
     * @throws UncheckedIOException if the stream cannot be written
     */
    public void render(Invoice invoice, OutputStream out) {
        Objects.requireNonNull(invoice, "Invoice must not be null");
        Objects.requireNonNull(out, "Output must not be null");
        Locale chosen = locale != null ? locale : defaultLocale(invoice);
        RenderLabels labels = RenderLabels.of(chosen);
        Instant time = creationTime != null ? creationTime : Instant.now().truncatedTo(ChronoUnit.SECONDS);
        try (PDDocument document = new PDDocument()) {
            document.setVersion(1.7f);
            PDFont regular = font(document, regularFont);
            PDFont bold = boldFont == null ? null : font(document, boldFont);
            PdfCanvas canvas = new PdfCanvas(document, regular, bold);
            PDImageXObject image = logo == null ? null : logo.draw(document);
            new InvoiceLayout(invoice, labels, new RenderFormats(chosen), document, canvas).draw(image);
            if (!replaceMissingGlyphs && !canvas.missingCharacters().isEmpty()) {
                throw new InvoiceFormatException(missingGlyphs(canvas.missingCharacters()));
            }

            String title = xmlText(InvoiceLayout.title(invoice, labels));
            String author = invoice.seller() == null ? null : xmlText(invoice.seller().name());
            describe(document, title, author, chosen, time);
            if (creationTime != null) {
                // PDFBox derives the file identifier from this, and from the clock without it.
                document.setDocumentId(creationTime.toEpochMilli());
            }
            document.save(out);
        } catch (IOException e) {
            throw new UncheckedIOException("The invoice cannot be rendered: " + e.getMessage(), e);
        }
    }

    /** The message for characters the fonts cannot draw, naming the first few of them. */
    static String missingGlyphs(Set<Integer> characters) {
        StringBuilder named = new StringBuilder();
        int count = 0;
        for (int character : characters) {
            if (count == 8) {
                named.append(", ...");
                count++;
                break;
            }
            named.append(count == 0 ? "" : ", ").append(new String(Character.toChars(character)))
                    .append(String.format(Locale.ROOT, " (U+%04X)", character));
            count++;
        }
        return "The invoice has characters that the fonts have no glyph for: " + named
                + (count > 8 ? "" : ".") + " Set fonts that "
                + "have them with InvoiceRenderer.fonts, or draw them as question marks with "
                + "InvoiceRenderer.replaceMissingGlyphs(true).";
    }

    private static Locale defaultLocale(Invoice invoice) {
        PostalAddress address = invoice.seller() == null ? null : invoice.seller().postalAddress();
        String country = address == null || address.countryCode() == null ? ""
                : address.countryCode().trim().toUpperCase(Locale.ROOT);
        if (FRENCH_SPEAKING.contains(country)) {
            return Locale.FRANCE;
        }
        return GERMAN_SPEAKING.contains(country) ? Locale.GERMANY : Locale.UK;
    }

    private static PDFont font(PDDocument document, byte[] font) throws IOException {
        if (font != null) {
            return font(document, new RandomAccessReadBuffer(font));
        }
        try (InputStream bundled = PDDocument.class.getResourceAsStream(DEFAULT_FONT)) {
            if (bundled == null) {
                throw new IOException("The font Liberation Sans is missing from the PDFBox library; set fonts "
                        + "with InvoiceRenderer.fonts.");
            }
            return font(document, new RandomAccessReadBuffer(bundled));
        }
    }

    /**
     * Loads a font for embedding as a subset.
     *
     * <p>For a font of the Latin script, glyph substitution is switched off. It would only replace
     * letter pairs such as "fi" by ligatures, and PDFBox pays for that with a regular expression
     * that it builds anew for every piece of text, which took two thirds of the time of rendering
     * an invoice. Fonts of scripts that need substitution to be legible keep it.
     */
    private static PDFont font(PDDocument document, RandomAccessReadBuffer bytes) throws IOException {
        TrueTypeFont font = new TTFParser().parse(bytes);
        // The font has to stay open until the document is saved; the document closes it.
        document.registerTrueTypeFontForClosing(font);
        GsubData substitutions = font.getGsubData();
        if (substitutions != GsubData.NO_DATA_FOUND && substitutions.getLanguage() == Language.LATIN) {
            font.setEnableGsub(false);
        }
        return PDType0Font.load(document, font, true);
    }

    /** A logo as it is embedded: the JPEG file itself, or else the pixels. */
    private static final class Logo {
        private final byte[] jpeg;
        private final BufferedImage pixels;

        Logo(byte[] jpeg, BufferedImage pixels) {
            this.jpeg = jpeg;
            this.pixels = pixels;
        }

        PDImageXObject draw(PDDocument document) throws IOException {
            return jpeg != null ? JPEGFactory.createFromByteArray(document, jpeg)
                    : LosslessFactory.createFromImage(document, pixels);
        }
    }

    /**
     * Reads an image. A JPEG image in colour or grey is kept as it is: PDF shows JPEG as it is, and
     * PDF/A allows it with the colour profile of the document. Every other image is put on white, so
     * that the PDF needs no transparency. The size is checked before the pixels are decoded, because
     * a small file can claim a size that fills the memory.
     */
    private static Logo decode(byte[] image) {
        BufferedImage decoded;
        boolean jpeg;
        try (ImageInputStream in = ImageIO.createImageInputStream(new ByteArrayInputStream(image))) {
            Iterator<ImageReader> readers = in == null ? null : ImageIO.getImageReaders(in);
            if (readers == null || !readers.hasNext()) {
                throw new IllegalArgumentException("The logo is not an image that can be read; use PNG or JPEG.");
            }
            ImageReader reader = readers.next();
            try {
                reader.setInput(in, true, true);
                long width = reader.getWidth(0);
                long height = reader.getHeight(0);
                if (width > MAX_LOGO_SIDE || height > MAX_LOGO_SIDE) {
                    throw new IllegalArgumentException("The logo is " + width + " by " + height
                            + " pixels; at most " + MAX_LOGO_SIDE + " by " + MAX_LOGO_SIDE + " are allowed.");
                }
                jpeg = "jpeg".equalsIgnoreCase(reader.getFormatName());
                // Decoded also when it is kept as it is, so that a broken file is refused here.
                decoded = reader.read(0);
            } finally {
                reader.dispose();
            }
        } catch (IOException | RuntimeException e) {
            if (e instanceof IllegalArgumentException) {
                throw (IllegalArgumentException) e;
            }
            throw new IllegalArgumentException("The logo cannot be read: " + e.getMessage(), e);
        }
        int components = decoded.getColorModel().getNumComponents();
        if (jpeg && (components == 1 || components == 3) && !decoded.getColorModel().hasAlpha()) {
            return new Logo(image.clone(), null);
        }
        BufferedImage opaque = new BufferedImage(decoded.getWidth(), decoded.getHeight(), BufferedImage.TYPE_INT_RGB);
        Graphics2D graphics = opaque.createGraphics();
        try {
            graphics.setColor(Color.WHITE);
            graphics.fillRect(0, 0, opaque.getWidth(), opaque.getHeight());
            graphics.drawImage(decoded, 0, 0, null);
        } finally {
            graphics.dispose();
        }
        return new Logo(null, opaque);
    }

    // ---- what makes the file PDF/A-3b: metadata and the colour profile ----

    private static void describe(PDDocument document, String title, String author, Locale locale, Instant time)
            throws IOException {
        Calendar calendar = new GregorianCalendar(TimeZone.getTimeZone("UTC"), Locale.ROOT);
        calendar.setTimeInMillis(time.toEpochMilli());
        PDDocumentInformation information = new PDDocumentInformation();
        information.setTitle(title);
        if (author != null) {
            information.setAuthor(author);
        }
        information.setCreator(PRODUCER);
        information.setProducer(PRODUCER);
        information.setCreationDate(calendar);
        information.setModificationDate(calendar);
        document.setDocumentInformation(information);
        document.getDocumentCatalog().setLanguage(locale.toLanguageTag());

        PDMetadata metadata = new PDMetadata(document);
        metadata.importXMPMetadata(xmp(title, author, time).getBytes(StandardCharsets.UTF_8));
        document.getDocumentCatalog().setMetadata(metadata);

        byte[] profile = ICC_Profile.getInstance(ColorSpace.CS_sRGB).getData();
        PDOutputIntent intent = new PDOutputIntent(document, new ByteArrayInputStream(profile));
        intent.setInfo(COLOUR_PROFILE);
        intent.setOutputCondition(COLOUR_PROFILE);
        intent.setOutputConditionIdentifier(COLOUR_PROFILE);
        intent.setRegistryName("http://www.color.org");
        document.getDocumentCatalog().addOutputIntent(intent);
    }

    /** The XMP packet; it says the same as the document information, as PDF/A asks for. */
    private static String xmp(String title, String author, Instant time) {
        String date = DateTimeFormatter.ISO_INSTANT.format(time);
        StringBuilder xmp = new StringBuilder(2048);
        xmp.append("<?xpacket begin=\"\uFEFF\" id=\"W5M0MpCehiHzreSzNTczkc9d\"?>\n")
                .append("<x:xmpmeta xmlns:x=\"adobe:ns:meta/\">\n")
                .append("<rdf:RDF xmlns:rdf=\"http://www.w3.org/1999/02/22-rdf-syntax-ns#\">\n")
                .append("<rdf:Description rdf:about=\"\" xmlns:pdfaid=\"http://www.aiim.org/pdfa/ns/id/\">\n")
                .append("<pdfaid:part>3</pdfaid:part>\n<pdfaid:conformance>B</pdfaid:conformance>\n")
                .append("</rdf:Description>\n")
                .append("<rdf:Description rdf:about=\"\" xmlns:dc=\"http://purl.org/dc/elements/1.1/\">\n")
                .append("<dc:format>application/pdf</dc:format>\n")
                .append("<dc:title><rdf:Alt><rdf:li xml:lang=\"x-default\">").append(escape(title))
                .append("</rdf:li></rdf:Alt></dc:title>\n");
        if (author != null) {
            xmp.append("<dc:creator><rdf:Seq><rdf:li>").append(escape(author))
                    .append("</rdf:li></rdf:Seq></dc:creator>\n");
        }
        xmp.append("</rdf:Description>\n")
                .append("<rdf:Description rdf:about=\"\" xmlns:xmp=\"http://ns.adobe.com/xap/1.0/\">\n")
                .append("<xmp:CreatorTool>").append(PRODUCER).append("</xmp:CreatorTool>\n")
                .append("<xmp:CreateDate>").append(date).append("</xmp:CreateDate>\n")
                .append("<xmp:ModifyDate>").append(date).append("</xmp:ModifyDate>\n")
                .append("</rdf:Description>\n")
                .append("<rdf:Description rdf:about=\"\" xmlns:pdf=\"http://ns.adobe.com/pdf/1.3/\">\n")
                .append("<pdf:Producer>").append(PRODUCER).append("</pdf:Producer>\n")
                .append("</rdf:Description>\n")
                .append("</rdf:RDF>\n</x:xmpmeta>\n<?xpacket end=\"w\"?>");
        return xmp.toString();
    }

    /** Drops the characters that XML cannot hold, and the white space that a title has no use for. */
    private static String xmlText(String text) {
        if (text == null) {
            return null;
        }
        StringBuilder kept = new StringBuilder(text.length());
        for (int i = 0; i < text.length(); ) {
            int c = text.codePointAt(i);
            i += Character.charCount(c);
            if (c == '\t' || c == '\n' || c == '\r') {
                kept.append(' ');
            } else if (c >= 0x20 && c <= 0xD7FF || c >= 0xE000 && c <= 0xFFFD || c >= 0x10000) {
                kept.appendCodePoint(c);
            }
        }
        String trimmed = kept.toString().trim();
        return trimmed.isEmpty() ? null : trimmed;
    }

    private static String escape(String text) {
        return text.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;");
    }
}
