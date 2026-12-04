package eu.snaketech.faktur4j.pdf;

import eu.snaketech.faktur4j.core.io.InvoiceFormatException;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.util.Map;
import org.apache.pdfbox.Loader;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.common.filespecification.PDComplexFileSpecification;
import org.apache.pdfbox.pdmodel.common.filespecification.PDEmbeddedFile;
import org.apache.pdfbox.pdmodel.encryption.InvalidPasswordException;

/**
 * Reads the invoice XML out of a hybrid PDF.
 *
 * <p>The invoice is found by its file name: {@code factur-x.xml} (Factur-X, ZUGFeRD 2.1 and later),
 * {@code xrechnung.xml} (the XRECHNUNG profile) or {@code zugferd-invoice.xml} (ZUGFeRD 2.0 and 1).
 * The reader does not check that the file is PDF/A, so it also reads invoices from files that are
 * not quite conformant. Instances are immutable and can be shared between threads.
 */
public final class HybridPdfReader {

    /** The largest embedded invoice that is read, in bytes after decompression. */
    public static final int MAX_XML_SIZE = 256 * 1024 * 1024;

    private HybridPdfReader() {
    }

    /**
     * Creates a reader.
     *
     * @return the reader
     */
    public static HybridPdfReader create() {
        return new HybridPdfReader();
    }

    /**
     * Reads the embedded invoice.
     *
     * @param pdf the PDF
     * @return the invoice, or {@code null} if the PDF has no embedded invoice
     * @throws InvoiceFormatException if the bytes are not a readable PDF, or the PDF needs a password
     */
    public EmbeddedInvoice find(byte[] pdf) {
        try (PDDocument document = load(pdf)) {
            String bestName = null;
            PDComplexFileSpecification best = null;
            int bestRank = -1;
            for (Map.Entry<String, PDComplexFileSpecification> entry
                    : EmbeddedFiles.all(document.getDocumentCatalog()).entrySet()) {
                int rank = EmbeddedFiles.rank(entry.getKey(), entry.getValue());
                if (rank >= 0 && (best == null || rank < bestRank)) {
                    bestName = EmbeddedFiles.INVOICE_NAMES.get(rank);
                    best = entry.getValue();
                    bestRank = rank;
                }
            }
            if (best == null) {
                return null;
            }
            PDEmbeddedFile file = best.getEmbeddedFileUnicode() != null
                    ? best.getEmbeddedFileUnicode() : best.getEmbeddedFile();
            if (file == null) {
                throw new InvoiceFormatException("The PDF names an embedded invoice " + bestName
                        + ", but the file itself is missing.");
            }
            return new EmbeddedInvoice(bestName, read(file));
        } catch (IOException e) {
            throw new InvoiceFormatException("The PDF cannot be read: " + e.getMessage(), e);
        }
    }

    /**
     * Reads the embedded invoice of a PDF that must have one.
     *
     * @param pdf the PDF
     * @return the invoice
     * @throws InvoiceFormatException if the PDF has no embedded invoice, the bytes are not a readable
     *         PDF, or the PDF needs a password
     */
    public EmbeddedInvoice extract(byte[] pdf) {
        EmbeddedInvoice invoice = find(pdf);
        if (invoice == null) {
            throw new InvoiceFormatException("The PDF has no embedded invoice: no attached file is named "
                    + "factur-x.xml, xrechnung.xml or zugferd-invoice.xml.");
        }
        return invoice;
    }

    /** Opens a PDF and turns the errors of PDFBox into errors about the invoice. */
    static PDDocument load(byte[] pdf) {
        try {
            return Loader.loadPDF(pdf);
        } catch (InvalidPasswordException e) {
            throw new InvoiceFormatException("The PDF is protected by a password and cannot be opened.", e);
        } catch (IOException e) {
            throw new InvoiceFormatException("The file is not a readable PDF: " + e.getMessage(), e);
        }
    }

    private static byte[] read(PDEmbeddedFile file) throws IOException {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        byte[] buffer = new byte[8192];
        try (InputStream in = file.createInputStream()) {
            for (int n = in.read(buffer); n >= 0; n = in.read(buffer)) {
                if (out.size() + n > MAX_XML_SIZE) {
                    throw new InvoiceFormatException("The embedded invoice is larger than "
                            + MAX_XML_SIZE / (1024 * 1024) + " MB.");
                }
                out.write(buffer, 0, n);
            }
        }
        return out.toByteArray();
    }
}
