package eu.snaketech.faktur4j.core.model;

import eu.snaketech.faktur4j.core.types.Amount;
import eu.snaketech.faktur4j.core.types.Percentage;

/**
 * An allowance (BG-20) or a charge (BG-21) on document level.
 *
 * <p>Whether it is an allowance or a charge follows from the list of the invoice that holds it:
 * {@link Invoice#allowances()} or {@link Invoice#charges()}. The business terms given below are
 * those of an allowance (BT-92 to BT-98). For a charge they are BT-99 to BT-105.
 *
 * <p>Business groups BG-20, BG-21 of EN16931-1. Instances are immutable and thread-safe. They are
 * made with {@link #builder()}.
 */
public final class DocumentAllowanceCharge extends ModelObject {

    private static final String[] NAMES = {
        "amount", "baseAmount", "percentage", "vatCategory", "vatRate", "reason", "reasonCode", "vatExemptionReason",
        "vatExemptionReasonCode"
    };

    private final Amount amount;
    private final Amount baseAmount;
    private final Percentage percentage;
    private final VatCategory vatCategory;
    private final Percentage vatRate;
    private final String reason;
    private final String reasonCode;
    private final String vatExemptionReason;
    private final String vatExemptionReasonCode;

    private DocumentAllowanceCharge(Builder builder) {
        this.amount = builder.amount;
        this.baseAmount = builder.baseAmount;
        this.percentage = builder.percentage;
        this.vatCategory = builder.vatCategory;
        this.vatRate = builder.vatRate;
        this.reason = builder.reason;
        this.reasonCode = builder.reasonCode;
        this.vatExemptionReason = builder.vatExemptionReason;
        this.vatExemptionReasonCode = builder.vatExemptionReasonCode;
    }

    /**
     * Returns a new, empty builder.
     *
     * @return the builder
     */
    public static Builder builder() {
        return new Builder();
    }

    /**
     * Returns a new builder that starts with the values of this object.
     *
     * @return the builder
     */
    public Builder toBuilder() {
        Builder builder = new Builder();
        builder.amount = amount;
        builder.baseAmount = baseAmount;
        builder.percentage = percentage;
        builder.vatCategory = vatCategory;
        builder.vatRate = vatRate;
        builder.reason = reason;
        builder.reasonCode = reasonCode;
        builder.vatExemptionReason = vatExemptionReason;
        builder.vatExemptionReasonCode = vatExemptionReasonCode;
        return builder;
    }

    /**
     * Returns the amount (BT-92, 1..1).
     *
     * <p>Without VAT.
     *
     * @return the amount, or {@code null} if it is not set
     */
    public Amount amount() {
        return amount;
    }

    /**
     * Returns the base amount (BT-93, 0..1).
     *
     * <p>The amount that the percentage applies to.
     *
     * @return the base amount, or {@code null} if it is not set
     */
    public Amount baseAmount() {
        return baseAmount;
    }

    /**
     * Returns the percentage (BT-94, 0..1).
     *
     * @return the percentage, or {@code null} if it is not set
     */
    public Percentage percentage() {
        return percentage;
    }

    /**
     * Returns the VAT category code (BT-95, 1..1).
     *
     * @return the VAT category code, or {@code null} if it is not set
     */
    public VatCategory vatCategory() {
        return vatCategory;
    }

    /**
     * Returns the VAT rate (BT-96, 0..1).
     *
     * @return the VAT rate, or {@code null} if it is not set
     */
    public Percentage vatRate() {
        return vatRate;
    }

    /**
     * Returns the reason (BT-97, 0..1).
     *
     * @return the reason, or {@code null} if it is not set
     */
    public String reason() {
        return reason;
    }

    /**
     * Returns the reason code (BT-98, 0..1).
     *
     * <p>A code from {@link eu.snaketech.faktur4j.core.codes.CodeLists#UNTDID_5189} for an
     * allowance, or from {@link eu.snaketech.faktur4j.core.codes.CodeLists#UNTDID_7161} for a
     * charge.
     *
     * @return the reason code, or {@code null} if it is not set
     */
    public String reasonCode() {
        return reasonCode;
    }

    /**
     * Returns the VAT exemption reason text (BT-173 for an allowance, BT-175 for a charge, 0..1).
     *
     * <p>A business term of the profile EXTENDED of Factur-X and ZUGFeRD: why the amount is exempt
     * from VAT. The CII writer writes it only for EXTENDED; the UBL writer leaves it out.
     *
     * @return the VAT exemption reason text, or {@code null} if it is not set
     */
    public String vatExemptionReason() {
        return vatExemptionReason;
    }

    /**
     * Returns the VAT exemption reason code (BT-174 for an allowance, BT-176 for a charge, 0..1).
     *
     * <p>A code of the VATEX list, a business term of the profile EXTENDED as {@link
     * #vatExemptionReason()}.
     *
     * @return the VAT exemption reason code, or {@code null} if it is not set
     */
    public String vatExemptionReasonCode() {
        return vatExemptionReasonCode;
    }

    @Override
    Object[] values() {
        return new Object[] {
            amount, baseAmount, percentage, vatCategory, vatRate, reason, reasonCode, vatExemptionReason,
            vatExemptionReasonCode
        };
    }

    @Override
    String[] names() {
        return NAMES;
    }

    /**
     * A builder for {@link DocumentAllowanceCharge}.
     *
     * <p>Every setter replaces the value set before. Passing {@code null} removes a value. A
     * builder is not thread-safe and can build any number of objects.
     */
    public static final class Builder {

        private Amount amount;
        private Amount baseAmount;
        private Percentage percentage;
        private VatCategory vatCategory;
        private Percentage vatRate;
        private String reason;
        private String reasonCode;
        private String vatExemptionReason;
        private String vatExemptionReasonCode;

        private Builder() {
        }

        /**
         * Sets the amount (BT-92, 1..1).
         *
         * <p>Without VAT.
         *
         * @param amount the amount, or {@code null} to remove it
         * @return this builder
         */
        public Builder amount(Amount amount) {
            this.amount = amount;
            return this;
        }

        /**
         * Sets the base amount (BT-93, 0..1).
         *
         * <p>The amount that the percentage applies to.
         *
         * @param baseAmount the base amount, or {@code null} to remove it
         * @return this builder
         */
        public Builder baseAmount(Amount baseAmount) {
            this.baseAmount = baseAmount;
            return this;
        }

        /**
         * Sets the percentage (BT-94, 0..1).
         *
         * @param percentage the percentage, or {@code null} to remove it
         * @return this builder
         */
        public Builder percentage(Percentage percentage) {
            this.percentage = percentage;
            return this;
        }

        /**
         * Sets the VAT category code (BT-95, 1..1).
         *
         * @param vatCategory the VAT category code, or {@code null} to remove it
         * @return this builder
         */
        public Builder vatCategory(VatCategory vatCategory) {
            this.vatCategory = vatCategory;
            return this;
        }

        /**
         * Sets the VAT rate (BT-96, 0..1).
         *
         * @param vatRate the VAT rate, or {@code null} to remove it
         * @return this builder
         */
        public Builder vatRate(Percentage vatRate) {
            this.vatRate = vatRate;
            return this;
        }

        /**
         * Sets the reason (BT-97, 0..1).
         *
         * @param reason the reason, or {@code null} to remove it
         * @return this builder
         */
        public Builder reason(String reason) {
            this.reason = reason;
            return this;
        }

        /**
         * Sets the reason code (BT-98, 0..1).
         *
         * <p>A code from {@link eu.snaketech.faktur4j.core.codes.CodeLists#UNTDID_5189} for an
         * allowance, or from {@link eu.snaketech.faktur4j.core.codes.CodeLists#UNTDID_7161} for a
         * charge.
         *
         * @param reasonCode the reason code, or {@code null} to remove it
         * @return this builder
         */
        public Builder reasonCode(String reasonCode) {
            this.reasonCode = reasonCode;
            return this;
        }

        /**
         * Sets the VAT exemption reason text (BT-173 for an allowance, BT-175 for a charge, 0..1),
         * a business term of the profile EXTENDED.
         *
         * @param vatExemptionReason the VAT exemption reason text, or {@code null} to remove it
         * @return this builder
         */
        public Builder vatExemptionReason(String vatExemptionReason) {
            this.vatExemptionReason = vatExemptionReason;
            return this;
        }

        /**
         * Sets the VAT exemption reason code (BT-174 for an allowance, BT-176 for a charge, 0..1),
         * a business term of the profile EXTENDED.
         *
         * @param vatExemptionReasonCode the VAT exemption reason code, or {@code null} to remove it
         * @return this builder
         */
        public Builder vatExemptionReasonCode(String vatExemptionReasonCode) {
            this.vatExemptionReasonCode = vatExemptionReasonCode;
            return this;
        }

        /**
         * Builds the document allowance charge from the values set so far.
         *
         * <p>This checks no cardinalities or business rules.
         *
         * @return the document allowance charge
         */
        public DocumentAllowanceCharge build() {
            return new DocumentAllowanceCharge(this);
        }
    }
}
