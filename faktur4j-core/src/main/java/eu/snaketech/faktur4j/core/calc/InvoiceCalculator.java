package eu.snaketech.faktur4j.core.calc;

import eu.snaketech.faktur4j.core.model.Invoice;

/**
 * Calculates the derived amounts of an invoice.
 *
 * <p>The default, {@link #en16931()}, follows EN16931-1. Implement this interface to calculate in
 * another way, for example to round each line's VAT, which some accounting systems do.
 * Implementations must be thread-safe.
 */
public interface InvoiceCalculator {

    /**
     * Returns the invoice with its derived amounts calculated. The given invoice is not changed.
     *
     * @param invoice the invoice
     * @return the invoice with calculated amounts
     * @throws NullPointerException if the invoice is {@code null}
     */
    Invoice calculate(Invoice invoice);

    /**
     * Returns the calculator that follows the calculation rules of EN16931-1.
     *
     * @return the shared, thread-safe calculator
     * @see En16931Calculator
     */
    static InvoiceCalculator en16931() {
        return En16931Calculator.INSTANCE;
    }
}
