package eu.snaketech.faktur4j.core.model;

/**
 * The subtype of an invoice line (BT-X-8), a business term of the profile EXTENDED of Factur-X and
 * ZUGFeRD that builds invoice lines into a tree of sub-lines.
 *
 * <p>Only {@link #DETAIL} lines count towards the totals and the VAT breakdown. A {@link #GROUP}
 * line sums up its sub-lines (those whose parent line identifier, BT-X-304, is its identifier), and
 * an {@link #INFORMATION} line is there for information only. A line without a subtype counts as
 * {@link #DETAIL}.
 */
public enum LineSubtype {

    /** A normal line that counts towards the totals. */
    DETAIL,

    /** A line that sums up its sub-lines; its amounts do not count towards the totals. */
    GROUP,

    /** A line for information only; its amounts do not count towards the totals. */
    INFORMATION;

    /**
     * Returns the code of the subtype, as it is written in CII.
     *
     * @return {@code DETAIL}, {@code GROUP} or {@code INFORMATION}
     */
    public String code() {
        return name();
    }

    /**
     * Finds the subtype for a code.
     *
     * @param code the code, or {@code null}
     * @return the subtype, or {@code null} if the code is {@code null} or not a subtype
     */
    public static LineSubtype forCode(String code) {
        if (code != null) {
            for (LineSubtype subtype : values()) {
                if (subtype.name().equals(code.trim())) {
                    return subtype;
                }
            }
        }
        return null;
    }

    /**
     * Tells whether a line counts towards the totals and the VAT breakdown: it has no subtype or the
     * subtype {@link #DETAIL}.
     *
     * @param line the line
     * @return {@code true} if the amounts of the line count
     */
    public static boolean counts(InvoiceLine line) {
        return line.subtype() == null || line.subtype() == DETAIL;
    }
}
