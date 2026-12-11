package eu.snaketech.faktur4j.pdf;

import eu.snaketech.faktur4j.core.io.InvoiceFormatException;
import eu.snaketech.faktur4j.core.io.XmlElement;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.OutputStream;
import java.time.Instant;
import java.util.Calendar;
import java.util.GregorianCalendar;
import java.util.Iterator;
import java.util.Locale;
import java.util.Map;
import java.util.TimeZone;
import java.util.zip.CRC32;
import org.apache.pdfbox.cos.COSArray;
import org.apache.pdfbox.cos.COSBase;
import org.apache.pdfbox.cos.COSDictionary;
import org.apache.pdfbox.cos.COSName;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDDocumentCatalog;
import org.apache.pdfbox.pdmodel.common.PDMetadata;
import org.apache.pdfbox.pdmodel.common.filespecification.PDComplexFileSpecification;
import org.apache.pdfbox.pdmodel.common.filespecification.PDEmbeddedFile;

/**
 * Embeds invoice XML in a PDF/A file, which makes it a hybrid invoice as defined by ZUGFeRD and
 * Factur-X.
 *
 * <p>The input has to be PDF/A-1, PDF/A-2 or PDF/A-3 already. The writer attaches the XML, describes
 * it in the metadata and marks the result as PDF/A-3 with the conformance level of the input. It
 * does not convert an ordinary PDF: such input is refused with a {@link NotPdfAException}. An
 * invoice that is already embedded is replaced; other attachments stay. A PDF that is encrypted or
 * digitally signed is refused, as is PDF/A-4.
 *
 * <p>PDF/A-3 is the best input: nothing but the invoice and its metadata changes. PDF/A-2 and
 * PDF/A-1 are raised to PDF/A-3, which asks for a few things the earlier parts do not, and the
 * writer adds those it can:
 * <ul>
 * <li>Every embedded file gets the relationship to the document that PDF/A-3 asks for
 *     ({@code /AFRelationship}). A file that has none, as in PDF/A-2, which has no such thing, is
 *     associated with the document as a whole with the relationship {@code Unspecified}; a file
 *     without a MIME type gets one from its file name.</li>
 * <li>The XMP metadata loses the {@code bytes} and {@code encoding} attributes of its
 *     {@code xpacket} header, which PDF/A-1 allows and the later parts forbid.</li>
 * </ul>
 * <p>PDF/A-1 is not a subset of PDF/A-3. A few of its files break rules that came with PDF/A-2 and
 * that the writer cannot repair, because they are in the page content or the fonts: for example a
 * string longer than 32767 bytes, or text that uses the {@code .notdef} glyph of a font. Most
 * PDF/A-1 files have none of these, but where it matters, give the writer PDF/A-2 or PDF/A-3, or
 * check the result.
 *
 * <p>The writer trusts the claim of the input to be PDF/A and does not verify it. Checking the
 * result with a PDF/A validator such as veraPDF ({@code PdfAValidator} in {@code faktur4j-verapdf})
 * is recommended wherever the input is not known to be sound, and for every PDF/A-1 input.
 *
 * <pre>{@code
 * byte[] hybrid = HybridPdfWriter.create().embed(pdfA, invoiceXml);
 * }</pre>
 *
 * <p>Instances are immutable and can be shared between threads.
 */
public final class HybridPdfWriter {

    private static final COSName AF = EmbeddedFiles.AF;
    private static final COSName AF_RELATIONSHIP = COSName.getPDFName("AFRelationship");
    /** The relationship of a file whose relationship to the document is not known. */
    private static final String UNSPECIFIED = "Unspecified";
    private static final String ADVICE = "Convert it to PDF/A first; only PDF/A can carry an invoice.";

    private final Instant modificationTime;

    private HybridPdfWriter(Instant modificationTime) {
        this.modificationTime = modificationTime;
    }

    /**
     * Creates a writer that stamps the embedded file with the current time.
     *
     * @return the writer
     */
    public static HybridPdfWriter create() {
        return new HybridPdfWriter(null);
    }

    /**
     * Returns a writer that stamps the embedded file with the given time instead of the current
     * time. With a fixed time the same input gives the same output, byte for byte.
     *
     * @param time the modification time of the embedded file
     * @return a writer with that time
     */
    public HybridPdfWriter modificationTime(Instant time) {
        if (time == null) {
            throw new IllegalArgumentException("The modification time must not be null.");
        }
        return new HybridPdfWriter(time);
    }

    /**
     * Embeds an invoice and finds the profile from its specification identifier.
     *
     * @param pdf the PDF/A file
     * @param xml the invoice in the Cross Industry Invoice syntax
     * @return the hybrid PDF
     * @throws NotPdfAException if the PDF does not claim to be PDF/A
     * @throws InvoiceFormatException if the profile cannot be found, or the PDF is unreadable,
     *         encrypted, signed or PDF/A-4
     */
    public byte[] embed(byte[] pdf, byte[] xml) {
        if (pdf == null || xml == null) {
            throw new IllegalArgumentException("The PDF and the XML must not be null.");
        }
        ByteArrayOutputStream out = new ByteArrayOutputStream(sizeOfResult(pdf, xml));
        // Finding the profile has read the XML, which proves that it is a Cross Industry Invoice.
        write(pdf, xml, HybridProfile.detect(xml), out);
        return out.toByteArray();
    }

    /**
     * Embeds an invoice.
     *
     * @param pdf the PDF/A file
     * @param xml the invoice in the Cross Industry Invoice syntax
     * @param profile the profile of the invoice
     * @return the hybrid PDF
     * @throws NotPdfAException if the PDF does not claim to be PDF/A
     * @throws InvoiceFormatException if the XML is not a Cross Industry Invoice, its specification
     *         identifier names another profile (an XRechnung may be given as {@link HybridProfile#EN16931}),
     *         or the PDF is unreadable, encrypted, signed or PDF/A-4
     */
    public byte[] embed(byte[] pdf, byte[] xml, HybridProfile profile) {
        if (pdf == null || xml == null) {
            throw new IllegalArgumentException("The PDF and the XML must not be null.");
        }
        ByteArrayOutputStream out = new ByteArrayOutputStream(sizeOfResult(pdf, xml));
        embed(pdf, xml, profile, out);
        return out.toByteArray();
    }

    /**
     * Embeds an invoice and writes the hybrid PDF to a stream.
     *
     * @param pdf the PDF/A file
     * @param xml the invoice in the Cross Industry Invoice syntax
     * @param profile the profile of the invoice
     * @param out receives the hybrid PDF; it is not closed
     * @throws NotPdfAException if the PDF does not claim to be PDF/A
     * @throws InvoiceFormatException if the XML is not a Cross Industry Invoice, its specification
     *         identifier names another profile (an XRechnung may be given as {@link HybridProfile#EN16931}),
     *         the PDF is unreadable, encrypted, signed or PDF/A-4, or the stream cannot be written
     */
    public void embed(byte[] pdf, byte[] xml, HybridProfile profile, OutputStream out) {
        if (pdf == null || xml == null || profile == null || out == null) {
            throw new IllegalArgumentException("The PDF, the XML, the profile and the output must not be null.");
        }
        XmlElement root = HybridProfile.crossIndustryInvoice(xml);
        // The profile goes into the XMP metadata and names the attached file; it must not contradict
        // the specification identifier (BT-24) of the invoice. An XRechnung also conforms to EN 16931, so
        // it may be declared as that. An identifier of no known profile, such as that of another CIUS,
        // leaves the choice to the caller.
        String identifier = root.textAt("ExchangedDocumentContext", "GuidelineSpecifiedDocumentContextParameter",
                "ID");
        HybridProfile named = HybridProfile.forSpecification(identifier);
        if (named != null && named != profile
                && !(named == HybridProfile.XRECHNUNG && profile == HybridProfile.EN16931)) {
            throw new InvoiceFormatException("The invoice names the profile " + named + " in its specification "
                    + "identifier '" + identifier.trim() + "', but the profile " + profile + " was given. "
                    + "Leave the profile out, or change the specification identifier of the invoice.");
        }
        write(pdf, xml, profile, out);
    }

    /** A first size for the buffer of the result: the PDF grows by the XML and some metadata. */
    private static int sizeOfResult(byte[] pdf, byte[] xml) {
        return (int) Math.min(Integer.MAX_VALUE - 8, (long) pdf.length + xml.length + 8192);
    }

    /** Embeds XML that is known to be a Cross Industry Invoice. */
    private void write(byte[] pdf, byte[] xml, HybridProfile profile, OutputStream out) {
        Instant time = modificationTime == null ? Instant.now() : modificationTime;
        try (PDDocument document = HybridPdfReader.load(pdf)) {
            if (document.isEncrypted()) {
                throw new InvoiceFormatException("The PDF is encrypted. PDF/A does not allow encryption, "
                        + "so an encrypted file cannot become a hybrid invoice.");
            }
            if (!document.getSignatureDictionaries().isEmpty()) {
                throw new InvoiceFormatException("The PDF is digitally signed. Embedding the invoice would break "
                        + "the signature; embed the invoice first and sign the hybrid PDF afterwards.");
            }
            PDDocumentCatalog catalog = document.getDocumentCatalog();
            XmpPacket metadata = pdfAMetadata(catalog);
            metadata.claimPdfA3();
            metadata.describeInvoice(profile);
            PDMetadata stream = new PDMetadata(document);
            stream.importXMPMetadata(metadata.toBytes());
            catalog.setMetadata(stream);

            attach(document, xml, profile, time);

            if (document.getVersion() < 1.7f) {
                document.setVersion(1.7f);
            }
            // Makes the file identifier depend on the content instead of the clock.
            CRC32 checksum = new CRC32();
            checksum.update(xml, 0, xml.length);
            document.setDocumentId(time.toEpochMilli() ^ (checksum.getValue() << 20));
            document.save(out);
        } catch (IOException e) {
            throw new InvoiceFormatException("The hybrid PDF cannot be written: " + e.getMessage(), e);
        }
    }

    /** Reads the metadata and refuses everything but PDF/A-1, PDF/A-2 and PDF/A-3. */
    private static XmpPacket pdfAMetadata(PDDocumentCatalog catalog) throws IOException {
        PDMetadata stream = catalog.getMetadata();
        if (stream == null) {
            throw new NotPdfAException("The PDF is not PDF/A: it has no XMP metadata. " + ADVICE);
        }
        XmpPacket metadata;
        try {
            metadata = XmpPacket.parse(stream.toByteArray());
        } catch (InvoiceFormatException e) {
            throw new NotPdfAException("The PDF is not PDF/A: its XMP metadata is unreadable. " + ADVICE);
        }
        String part = metadata.pdfaPart();
        if (part == null) {
            throw new NotPdfAException("The PDF is not PDF/A: its metadata does not claim a PDF/A part. " + ADVICE);
        }
        if ("4".equals(part)) {
            throw new InvoiceFormatException("The PDF is PDF/A-4. A hybrid invoice has to be PDF/A-3, and "
                    + "PDF/A-4 cannot be turned into it; create the PDF as PDF/A-3 or earlier instead.");
        }
        if (!"1".equals(part) && !"2".equals(part) && !"3".equals(part)) {
            throw new NotPdfAException("The PDF is not PDF/A: its metadata claims the unknown PDF/A part '"
                    + part + "'. " + ADVICE);
        }
        return metadata;
    }

    private static void attach(PDDocument document, byte[] xml, HybridProfile profile, Instant time)
            throws IOException {
        PDDocumentCatalog catalog = document.getDocumentCatalog();
        Map<String, PDComplexFileSpecification> files = EmbeddedFiles.all(catalog);
        COSArray associated = catalog.getCOSObject().getCOSArray(AF);
        if (associated == null) {
            associated = new COSArray();
            catalog.getCOSObject().setItem(AF, associated);
        }
        // An invoice that is already there is replaced; the other files are made fit for PDF/A-3.
        for (Iterator<Map.Entry<String, PDComplexFileSpecification>> i = files.entrySet().iterator(); i.hasNext();) {
            Map.Entry<String, PDComplexFileSpecification> entry = i.next();
            if (EmbeddedFiles.rank(entry.getKey(), entry.getValue()) >= 0) {
                remove(associated, entry.getValue().getCOSObject());
                i.remove();
            } else {
                associate(entry.getKey(), entry.getValue(), associated);
            }
        }

        Calendar modified = new GregorianCalendar(TimeZone.getTimeZone("UTC"));
        modified.setTimeInMillis(time.toEpochMilli());
        PDEmbeddedFile embedded = new PDEmbeddedFile(document, new ByteArrayInputStream(xml), COSName.FLATE_DECODE);
        embedded.setSubtype("text/xml");
        embedded.setSize(xml.length);
        embedded.setModDate(modified);

        PDComplexFileSpecification file = new PDComplexFileSpecification();
        file.setFile(profile.fileName());
        file.setFileUnicode(profile.fileName());
        file.setFileDescription("Factur-X/ZUGFeRD invoice, profile " + profile.conformanceLevel());
        file.setEmbeddedFile(embedded);
        file.setEmbeddedFileUnicode(embedded);
        file.getCOSObject().setName(AF_RELATIONSHIP, profile.relationship());

        files.put(profile.fileName(), file);
        EmbeddedFiles.replace(catalog, files);
        associated.add(file);
    }

    /**
     * Gives a file that is already embedded what ISO 19005-3, 6.8 asks of every embedded file: a
     * relationship to the document, a file name in {@code /F} and {@code /UF}, and a MIME type. A
     * file without a relationship was attached without PDF/A-3 in mind, as PDF/A-2 does it, so it is
     * associated with the document as a whole, with the relationship {@code Unspecified}.
     */
    private static void associate(String name, PDComplexFileSpecification file, COSArray associated) {
        COSDictionary dictionary = file.getCOSObject();
        if (!(dictionary.getDictionaryObject(AF_RELATIONSHIP) instanceof COSName)) {
            dictionary.setName(AF_RELATIONSHIP, UNSPECIFIED);
            if (!contains(associated, dictionary)) {
                associated.add(dictionary);
            }
        }
        if (file.getFile() == null) {
            file.setFile(name);
        }
        if (file.getFileUnicode() == null) {
            file.setFileUnicode(file.getFile());
        }
        for (PDEmbeddedFile embedded : new PDEmbeddedFile[] {file.getEmbeddedFile(), file.getEmbeddedFileUnicode()}) {
            if (embedded != null && embedded.getSubtype() == null) {
                embedded.setSubtype(mimeType(file.getFileUnicode()));
            }
        }
    }

    /** A MIME type for a file that has none, from the ending of its name. */
    static String mimeType(String name) {
        String lower = name.toLowerCase(Locale.ROOT);
        if (lower.endsWith(".pdf")) {
            return "application/pdf";
        }
        return lower.endsWith(".xml") ? "text/xml" : "application/octet-stream";
    }

    private static boolean contains(COSArray array, COSDictionary dictionary) {
        for (int i = 0; i < array.size(); i++) {
            if (array.getObject(i) == dictionary) {
                return true;
            }
        }
        return false;
    }

    private static void remove(COSArray array, COSDictionary dictionary) {
        for (int i = array.size() - 1; i >= 0; i--) {
            COSBase item = array.getObject(i);
            if (item == dictionary) {
                array.remove(i);
            }
        }
    }
}
