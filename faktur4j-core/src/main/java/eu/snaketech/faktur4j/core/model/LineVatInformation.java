package eu.snaketech.faktur4j.core.model;

import eu.snaketech.faktur4j.core.types.Percentage;

import java.util.Objects;

/**
 * The VAT category and rate of an invoice line.
 *
 * <p>Business group BG-30 of EN16931-1. Instances are immutable and thread-safe.
 */
public final class LineVatInformation extends ModelObject {

    private static final String[] NAMES = {
        "category", "rate"
    };

    private final VatCategory category;
    private final Percentage rate;

    private LineVatInformation(VatCategory category, Percentage rate) {
        this.category = category;
        this.rate = rate;
    }

    /**
     * Creates a line VAT information without an invoiced item VAT rate.
     *
     * @param category the invoiced item VAT category code
     * @return the line VAT information
     * @throws NullPointerException if the invoiced item VAT category code is {@code null}
     */
    public static LineVatInformation of(VatCategory category) {
        return of(category, null);
    }

    /**
     * Creates a line VAT information.
     *
     * @param category the invoiced item VAT category code
     * @param rate the invoiced item VAT rate, or {@code null}
     * @return the line VAT information
     * @throws NullPointerException if the invoiced item VAT category code is {@code null}
     */
    public static LineVatInformation of(VatCategory category, Percentage rate) {
        Objects.requireNonNull(category, "Invoiced item VAT category code must not be null");
        return new LineVatInformation(category, rate);
    }

    /**
     * Returns the invoiced item VAT category code (BT-151, 1..1).
     *
     * @return the invoiced item VAT category code, never {@code null}
     */
    public VatCategory category() {
        return category;
    }

    /**
     * Returns the invoiced item VAT rate (BT-152, 0..1).
     *
     * @return the invoiced item VAT rate, or {@code null} if it is not set
     */
    public Percentage rate() {
        return rate;
    }

    @Override
    Object[] values() {
        return new Object[] {category, rate};
    }

    @Override
    String[] names() {
        return NAMES;
    }
}
