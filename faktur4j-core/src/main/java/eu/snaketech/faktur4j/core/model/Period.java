package eu.snaketech.faktur4j.core.model;

import java.time.LocalDate;

/**
 * A period of time: the invoicing period (BG-14) of the invoice or of an invoice line (BG-26).
 *
 * <p>The business terms are BT-73 and BT-74 for the invoice, and BT-134 and BT-135 for a line.
 *
 * <p>Business groups BG-14, BG-26 of EN16931-1. Instances are immutable and thread-safe.
 */
public final class Period extends ModelObject {

    private static final String[] NAMES = {
        "startDate", "endDate"
    };

    private final LocalDate startDate;
    private final LocalDate endDate;

    private Period(LocalDate startDate, LocalDate endDate) {
        this.startDate = startDate;
        this.endDate = endDate;
    }

    /**
     * Creates a period.
     *
     * @param startDate the start date, or {@code null}
     * @param endDate the end date, or {@code null}
     * @return the period
     */
    public static Period of(LocalDate startDate, LocalDate endDate) {
        return new Period(startDate, endDate);
    }

    /**
     * Returns the start date (BT-73, BT-134, 0..1).
     *
     * @return the start date, or {@code null} if it is not set
     */
    public LocalDate startDate() {
        return startDate;
    }

    /**
     * Returns the end date (BT-74, BT-135, 0..1).
     *
     * @return the end date, or {@code null} if it is not set
     */
    public LocalDate endDate() {
        return endDate;
    }

    @Override
    Object[] values() {
        return new Object[] {startDate, endDate};
    }

    @Override
    String[] names() {
        return NAMES;
    }
}
