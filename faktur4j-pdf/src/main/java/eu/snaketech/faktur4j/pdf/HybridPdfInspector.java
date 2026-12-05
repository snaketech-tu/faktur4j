package eu.snaketech.faktur4j.pdf;

import eu.snaketech.faktur4j.core.io.InvoiceFormatException;
import eu.snaketech.faktur4j.pdf.check.HybridPdfCheck;
import eu.snaketech.faktur4j.pdf.check.HybridPdfFacts;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.util.Locale;
import java.util.Map;
import org.apache.pdfbox.cos.COSName;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.common.PDMetadata;
import org.apache.pdfbox.pdmodel.common.filespecification.PDComplexFileSpecification;
import org.apache.pdfbox.pdmodel.common.filespecification.PDEmbeddedFile;
import org.apache.pdfbox.text.PDFTextStripper;

/**
 * Collects the {@link HybridPdfFacts} of a PDF with PDFBox, for {@link HybridPdfCheck}: the
 * embedded files, the XMP metadata and the text of the pages.
 *
 * <p>Of the embedded files only an invoice ({@code factur-x.xml}, {@code xrechnung.xml},
 * {@code zugferd-invoice.xml}) is read; the others are listed without their content.
 *
 * <p>Instances are immutable and can be shared between threads.
 */
public final class HybridPdfInspector {

    private static final COSName AF_RELATIONSHIP = COSName.getPDFName("AFRelationship");

    private HybridPdfInspector() {
    }

    /**
     * Creates an inspector.
     *
     * @return the inspector
     */
    public static HybridPdfInspector create() {
        return new HybridPdfInspector();
    }

    /**
     * Reads the facts of a PDF.
     *
     * @param pdf the PDF
     * @return the facts
     * @throws InvoiceFormatException if the bytes are not a readable PDF, the PDF needs a password,
     *     or an embedded file is larger than {@link HybridPdfReader#MAX_XML_SIZE}
     */
    public HybridPdfFacts inspect(byte[] pdf) {
        try (PDDocument document = HybridPdfReader.load(pdf)) {
            HybridPdfFacts.Builder facts = HybridPdfFacts.builder();
            for (Map.Entry<String, PDComplexFileSpecification> entry
                    : EmbeddedFiles.all(document.getDocumentCatalog()).entrySet()) {
                PDComplexFileSpecification spec = entry.getValue();
                PDEmbeddedFile file = spec.getEmbeddedFileUnicode() != null
                        ? spec.getEmbeddedFileUnicode() : spec.getEmbeddedFile();
                String name = name(entry.getKey(), spec);
                // Only an invoice is read; other attachments can be large and are not checked.
                boolean invoice = EmbeddedFiles.INVOICE_NAMES.contains(name.trim().toLowerCase(Locale.ROOT));
                facts.file(HybridPdfFacts.EmbeddedFile.of(name,
                        file == null || !invoice ? null : read(file),
                        spec.getCOSObject().getNameAsString(AF_RELATIONSHIP),
                        file == null ? null : file.getSubtype()));
            }
            PDMetadata metadata = document.getDocumentCatalog().getMetadata();
            if (metadata != null) {
                facts.xmp(metadata.toByteArray());
            }
            PDFTextStripper stripper = new PDFTextStripper();
            stripper.setLineSeparator("\n");
            facts.visibleText(stripper.getText(document));
            return facts.build();
        } catch (IOException e) {
            throw new InvoiceFormatException("The PDF cannot be read: " + e.getMessage(), e);
        }
    }

    /**
     * Returns the name of a file: the first of its names in the name tree, {@code /UF} and
     * {@code /F} that is the name of an invoice, or else {@code /UF}, {@code /F} or the key.
     */
    private static String name(String key, PDComplexFileSpecification spec) {
        String[] names = {spec.getFileUnicode(), spec.getFile(), key};
        for (String name : names) {
            if (name != null && EmbeddedFiles.INVOICE_NAMES.contains(name.trim().toLowerCase(Locale.ROOT))) {
                return name;
            }
        }
        for (String name : names) {
            if (name != null) {
                return name;
            }
        }
        return "";
    }

    private static byte[] read(PDEmbeddedFile file) throws IOException {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        byte[] buffer = new byte[8192];
        try (InputStream in = file.createInputStream()) {
            for (int n = in.read(buffer); n >= 0; n = in.read(buffer)) {
                if (out.size() + n > HybridPdfReader.MAX_XML_SIZE) {
                    throw new InvoiceFormatException("An embedded file is larger than "
                            + HybridPdfReader.MAX_XML_SIZE / (1024 * 1024) + " MB.");
                }
                out.write(buffer, 0, n);
            }
        }
        return out.toByteArray();
    }
}
