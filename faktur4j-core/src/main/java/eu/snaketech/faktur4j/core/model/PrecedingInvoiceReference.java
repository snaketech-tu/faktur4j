package eu.snaketech.faktur4j.core.model;

import java.time.LocalDate;
import java.util.Objects;

/**
 * A reference to an invoice issued before, for example the invoice that a credit note corrects.
 *
 * <p>Business group BG-3 of EN16931-1. Instances are immutable and thread-safe.
 */
public final class PrecedingInvoiceReference extends ModelObject {

    private static final String[] NAMES = {
        "number", "issueDate"
    };

    private final String number;
    private final LocalDate issueDate;

    private PrecedingInvoiceReference(String number, LocalDate issueDate) {
        this.number = number;
        this.issueDate = issueDate;
    }

    /**
     * Creates a preceding invoice reference without a preceding invoice issue date.
     *
     * @param number the preceding invoice reference
     * @return the preceding invoice reference
     * @throws NullPointerException if the preceding invoice reference is {@code null}
     */
    public static PrecedingInvoiceReference of(String number) {
        return of(number, null);
    }

    /**
     * Creates a preceding invoice reference.
     *
     * @param number the preceding invoice reference
     * @param issueDate the preceding invoice issue date, or {@code null}
     * @return the preceding invoice reference
     * @throws NullPointerException if the preceding invoice reference is {@code null}
     */
    public static PrecedingInvoiceReference of(String number, LocalDate issueDate) {
        Objects.requireNonNull(number, "Preceding invoice reference must not be null");
        return new PrecedingInvoiceReference(number, issueDate);
    }

    /**
     * Returns the preceding invoice reference (BT-25, 1..1).
     *
     * @return the preceding invoice reference, never {@code null}
     */
    public String number() {
        return number;
    }

    /**
     * Returns the preceding invoice issue date (BT-26, 0..1).
     *
     * @return the preceding invoice issue date, or {@code null} if it is not set
     */
    public LocalDate issueDate() {
        return issueDate;
    }

    @Override
    Object[] values() {
        return new Object[] {number, issueDate};
    }

    @Override
    String[] names() {
        return NAMES;
    }
}
