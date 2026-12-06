package eu.snaketech.faktur4j.core.model;

import eu.snaketech.faktur4j.core.types.Amount;
import eu.snaketech.faktur4j.core.types.Percentage;
import java.util.Objects;

/**
 * A logistics service charge, such as freight or packing, a business term of the profile EXTENDED
 * of Factur-X and ZUGFeRD (BT-X-271 to BT-X-274).
 *
 * <p>It counts like a document level charge: towards the sum of charges (BT-108), the total without
 * VAT (BT-109) and the taxable amount of its VAT category. Only the profile EXTENDED can hold it,
 * so the CII writer refuses it for other profiles and the UBL writer refuses it always. Instances
 * are immutable and thread-safe.
 */
public final class LogisticsServiceCharge extends ModelObject {

    private static final String[] NAMES = {
        "description", "amount", "vatCategory", "vatRate", "vatExemptionReason", "vatExemptionReasonCode"
    };

    private final String description;
    private final Amount amount;
    private final VatCategory vatCategory;
    private final Percentage vatRate;
    private final String vatExemptionReason;
    private final String vatExemptionReasonCode;

    private LogisticsServiceCharge(String description, Amount amount, VatCategory vatCategory, Percentage vatRate,
            String vatExemptionReason, String vatExemptionReasonCode) {
        this.description = description;
        this.amount = amount;
        this.vatCategory = vatCategory;
        this.vatRate = vatRate;
        this.vatExemptionReason = vatExemptionReason;
        this.vatExemptionReasonCode = vatExemptionReasonCode;
    }

    /**
     * Creates a logistics service charge.
     *
     * @param description what is charged (BT-X-271), for example {@code "Freight"}
     * @param amount the amount without VAT (BT-X-272)
     * @param vatCategory the VAT category code (BT-X-273)
     * @param vatRate the VAT rate (BT-X-274), or {@code null}
     * @return the charge
     * @throws NullPointerException if the description, the amount or the VAT category is {@code null}
     */
    public static LogisticsServiceCharge of(String description, Amount amount, VatCategory vatCategory,
            Percentage vatRate) {
        Objects.requireNonNull(description, "Description must not be null");
        Objects.requireNonNull(amount, "Amount must not be null");
        Objects.requireNonNull(vatCategory, "VAT category must not be null");
        return new LogisticsServiceCharge(description, amount, vatCategory, vatRate, null, null);
    }

    /**
     * Returns a copy of this charge with a VAT exemption reason.
     *
     * @param reason the VAT exemption reason text (BT-X-591), or {@code null}
     * @param code the VAT exemption reason code (BT-X-592), a code of the VATEX list, or {@code null}
     * @return the charge with the reason
     */
    public LogisticsServiceCharge withVatExemption(String reason, String code) {
        return new LogisticsServiceCharge(description, amount, vatCategory, vatRate, reason, code);
    }

    /**
     * Returns the description of the service (BT-X-271, 1..1).
     *
     * @return the description, never {@code null}
     */
    public String description() {
        return description;
    }

    /**
     * Returns the amount without VAT (BT-X-272, 1..1).
     *
     * @return the amount, never {@code null}
     */
    public Amount amount() {
        return amount;
    }

    /**
     * Returns the VAT category code (BT-X-273, 1..1).
     *
     * @return the VAT category, never {@code null}
     */
    public VatCategory vatCategory() {
        return vatCategory;
    }

    /**
     * Returns the VAT rate (BT-X-274, 0..1).
     *
     * @return the VAT rate, or {@code null} if it is not set
     */
    public Percentage vatRate() {
        return vatRate;
    }

    /**
     * Returns the VAT exemption reason text (BT-X-591, 0..1).
     *
     * @return the VAT exemption reason text, or {@code null} if it is not set
     */
    public String vatExemptionReason() {
        return vatExemptionReason;
    }

    /**
     * Returns the VAT exemption reason code (BT-X-592, 0..1).
     *
     * @return the VAT exemption reason code, or {@code null} if it is not set
     */
    public String vatExemptionReasonCode() {
        return vatExemptionReasonCode;
    }

    @Override
    Object[] values() {
        return new Object[] {description, amount, vatCategory, vatRate, vatExemptionReason, vatExemptionReasonCode};
    }

    @Override
    String[] names() {
        return NAMES;
    }
}
