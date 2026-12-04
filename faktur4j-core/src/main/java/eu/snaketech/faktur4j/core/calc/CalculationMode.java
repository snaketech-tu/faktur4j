package eu.snaketech.faktur4j.core.calc;

import eu.snaketech.faktur4j.core.model.Invoice;
import java.util.Objects;

/**
 * How the totals of an invoice are handled before it is written or checked.
 */
public enum CalculationMode {

    /**
     * Calculate the derived amounts with an {@link InvoiceCalculator} and check the result against
     * the business rules. The default for writing.
     */
    CALCULATE,

    /**
     * Keep the amounts as given and check them against the calculation rules of EN16931 (the
     * BR-CO rules and the VAT category rules on taxable and tax amounts). Use this when another
     * system calculated the invoice and its totals must not change.
     */
    VERIFY,

    /**
     * Keep the amounts as given and skip the calculation rules. All other business rules are still
     * checked. Use this only for invoices whose totals are known to be correct by other means, for
     * example when an archived invoice is converted.
     */
    TRUST;

    /**
     * Returns the invoice to use in this mode: calculated for {@link #CALCULATE}, otherwise the
     * invoice as it is.
     *
     * @param invoice the invoice
     * @param calculator the calculator for {@link #CALCULATE}
     * @return the invoice to use
     * @throws NullPointerException if an argument is {@code null}
     */
    public Invoice apply(Invoice invoice, InvoiceCalculator calculator) {
        Objects.requireNonNull(invoice, "Invoice must not be null");
        Objects.requireNonNull(calculator, "Calculator must not be null");
        return this == CALCULATE ? calculator.calculate(invoice) : invoice;
    }

    /**
     * Tells whether the calculation rules are checked in this mode.
     *
     * @return {@code false} only for {@link #TRUST}
     */
    public boolean checksCalculation() {
        return this != TRUST;
    }
}
