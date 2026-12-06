package eu.snaketech.faktur4j.core.model;

import eu.snaketech.faktur4j.core.types.Percentage;

import java.util.Objects;

/**
 * The VAT category and rate of an invoice line.
 *
 * <p>Business group BG-30 of EN16931-1. The profile EXTENDED of Factur-X and ZUGFeRD adds a VAT
 * exemption reason for the line (BT-X-96, BT-X-97), which the CII writer writes only for EXTENDED
 * and the UBL writer leaves out. Instances are immutable and thread-safe.
 */
public final class LineVatInformation extends ModelObject {

    private static final String[] NAMES = {
        "category", "rate", "exemptionReason", "exemptionReasonCode"
    };

    private final VatCategory category;
    private final Percentage rate;
    private final String exemptionReason;
    private final String exemptionReasonCode;

    private LineVatInformation(VatCategory category, Percentage rate, String exemptionReason,
            String exemptionReasonCode) {
        this.category = category;
        this.rate = rate;
        this.exemptionReason = exemptionReason;
        this.exemptionReasonCode = exemptionReasonCode;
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
        return new LineVatInformation(category, rate, null, null);
    }

    /**
     * Returns a copy of this VAT information with a VAT exemption reason, business terms of the
     * profile EXTENDED.
     *
     * @param reason the VAT exemption reason text (BT-X-96), or {@code null}
     * @param code the VAT exemption reason code (BT-X-97), a code of the VATEX list, or {@code null}
     * @return the VAT information with the reason
     */
    public LineVatInformation withExemption(String reason, String code) {
        return new LineVatInformation(category, rate, reason, code);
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

    /**
     * Returns the VAT exemption reason text of the line (BT-X-96, 0..1).
     *
     * @return the VAT exemption reason text, or {@code null} if it is not set
     */
    public String exemptionReason() {
        return exemptionReason;
    }

    /**
     * Returns the VAT exemption reason code of the line (BT-X-97, 0..1).
     *
     * @return the VAT exemption reason code, or {@code null} if it is not set
     */
    public String exemptionReasonCode() {
        return exemptionReasonCode;
    }

    @Override
    Object[] values() {
        return new Object[] {category, rate, exemptionReason, exemptionReasonCode};
    }

    @Override
    String[] names() {
        return NAMES;
    }
}
