package eu.snaketech.faktur4j.pdf;

import eu.snaketech.faktur4j.core.io.InvoiceFormatException;

/**
 * Thrown when a PDF that should carry an invoice does not claim to be PDF/A.
 *
 * <p>A hybrid invoice must be PDF/A-3, and only a PDF/A file can become one by embedding the
 * invoice. An ordinary PDF has to be converted to PDF/A first, with a tool made for that, for
 * example Ghostscript or the PDF/A export of the program that created the PDF.
 */
public class NotPdfAException extends InvoiceFormatException {

    private static final long serialVersionUID = 1L;

    /**
     * Creates the exception.
     *
     * @param message what is wrong with the PDF
     */
    public NotPdfAException(String message) {
        super(message);
    }
}
