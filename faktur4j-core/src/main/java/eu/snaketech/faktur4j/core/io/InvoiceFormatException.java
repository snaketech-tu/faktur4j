package eu.snaketech.faktur4j.core.io;

/**
 * Thrown when a document cannot be read as an invoice, or an invoice cannot be written.
 *
 * <p>Examples are XML that is not well-formed, an amount that is not a number, or a text with a
 * character that the target format cannot hold. The message names the place where it is known.
 * Missing terms and broken business rules are not format errors: such invoices are read and then
 * reported by the business rules.
 */
public class InvoiceFormatException extends RuntimeException {

    private static final long serialVersionUID = 1L;

    /**
     * Creates the exception.
     *
     * @param message what is wrong, and where
     */
    public InvoiceFormatException(String message) {
        super(message);
    }

    /**
     * Creates the exception with its cause.
     *
     * @param message what is wrong, and where
     * @param cause the underlying problem
     */
    public InvoiceFormatException(String message, Throwable cause) {
        super(message, cause);
    }
}
