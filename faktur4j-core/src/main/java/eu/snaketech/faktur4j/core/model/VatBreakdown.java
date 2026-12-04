package eu.snaketech.faktur4j.core.model;

import eu.snaketech.faktur4j.core.types.Amount;
import eu.snaketech.faktur4j.core.types.Percentage;

/**
 * The VAT totals of one VAT category and rate.
 *
 * <p>Business group BG-23 of EN16931-1. Instances are immutable and thread-safe. They are made with
 * {@link #builder()}.
 */
public final class VatBreakdown extends ModelObject {

    private static final String[] NAMES = {
        "taxableAmount", "taxAmount", "category", "rate", "exemptionReason", "exemptionReasonCode"
    };

    private final Amount taxableAmount;
    private final Amount taxAmount;
    private final VatCategory category;
    private final Percentage rate;
    private final String exemptionReason;
    private final String exemptionReasonCode;

    private VatBreakdown(Builder builder) {
        this.taxableAmount = builder.taxableAmount;
        this.taxAmount = builder.taxAmount;
        this.category = builder.category;
        this.rate = builder.rate;
        this.exemptionReason = builder.exemptionReason;
        this.exemptionReasonCode = builder.exemptionReasonCode;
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
        builder.taxableAmount = taxableAmount;
        builder.taxAmount = taxAmount;
        builder.category = category;
        builder.rate = rate;
        builder.exemptionReason = exemptionReason;
        builder.exemptionReasonCode = exemptionReasonCode;
        return builder;
    }

    /**
     * Returns the VAT category taxable amount (BT-116, 1..1).
     *
     * @return the VAT category taxable amount, or {@code null} if it is not set
     */
    public Amount taxableAmount() {
        return taxableAmount;
    }

    /**
     * Returns the VAT category tax amount (BT-117, 1..1).
     *
     * @return the VAT category tax amount, or {@code null} if it is not set
     */
    public Amount taxAmount() {
        return taxAmount;
    }

    /**
     * Returns the VAT category code (BT-118, 1..1).
     *
     * @return the VAT category code, or {@code null} if it is not set
     */
    public VatCategory category() {
        return category;
    }

    /**
     * Returns the VAT category rate (BT-119, 0..1).
     *
     * @return the VAT category rate, or {@code null} if it is not set
     */
    public Percentage rate() {
        return rate;
    }

    /**
     * Returns the VAT exemption reason text (BT-120, 0..1).
     *
     * @return the VAT exemption reason text, or {@code null} if it is not set
     */
    public String exemptionReason() {
        return exemptionReason;
    }

    /**
     * Returns the VAT exemption reason code (BT-121, 0..1).
     *
     * <p>A code from {@link eu.snaketech.faktur4j.core.codes.CodeLists#VATEX}.
     *
     * @return the VAT exemption reason code, or {@code null} if it is not set
     */
    public String exemptionReasonCode() {
        return exemptionReasonCode;
    }

    @Override
    Object[] values() {
        return new Object[] {
            taxableAmount, taxAmount, category, rate, exemptionReason, exemptionReasonCode
        };
    }

    @Override
    String[] names() {
        return NAMES;
    }

    /**
     * A builder for {@link VatBreakdown}.
     *
     * <p>Every setter replaces the value set before. Passing {@code null} removes a value. A
     * builder is not thread-safe and can build any number of objects.
     */
    public static final class Builder {

        private Amount taxableAmount;
        private Amount taxAmount;
        private VatCategory category;
        private Percentage rate;
        private String exemptionReason;
        private String exemptionReasonCode;

        private Builder() {
        }

        /**
         * Sets the VAT category taxable amount (BT-116, 1..1).
         *
         * @param taxableAmount the VAT category taxable amount, or {@code null} to remove it
         * @return this builder
         */
        public Builder taxableAmount(Amount taxableAmount) {
            this.taxableAmount = taxableAmount;
            return this;
        }

        /**
         * Sets the VAT category tax amount (BT-117, 1..1).
         *
         * @param taxAmount the VAT category tax amount, or {@code null} to remove it
         * @return this builder
         */
        public Builder taxAmount(Amount taxAmount) {
            this.taxAmount = taxAmount;
            return this;
        }

        /**
         * Sets the VAT category code (BT-118, 1..1).
         *
         * @param category the VAT category code, or {@code null} to remove it
         * @return this builder
         */
        public Builder category(VatCategory category) {
            this.category = category;
            return this;
        }

        /**
         * Sets the VAT category rate (BT-119, 0..1).
         *
         * @param rate the VAT category rate, or {@code null} to remove it
         * @return this builder
         */
        public Builder rate(Percentage rate) {
            this.rate = rate;
            return this;
        }

        /**
         * Sets the VAT exemption reason text (BT-120, 0..1).
         *
         * @param exemptionReason the VAT exemption reason text, or {@code null} to remove it
         * @return this builder
         */
        public Builder exemptionReason(String exemptionReason) {
            this.exemptionReason = exemptionReason;
            return this;
        }

        /**
         * Sets the VAT exemption reason code (BT-121, 0..1).
         *
         * <p>A code from {@link eu.snaketech.faktur4j.core.codes.CodeLists#VATEX}.
         *
         * @param exemptionReasonCode the VAT exemption reason code, or {@code null} to remove it
         * @return this builder
         */
        public Builder exemptionReasonCode(String exemptionReasonCode) {
            this.exemptionReasonCode = exemptionReasonCode;
            return this;
        }

        /**
         * Builds the VAT breakdown from the values set so far.
         *
         * <p>This checks no cardinalities or business rules.
         *
         * @return the VAT breakdown
         */
        public VatBreakdown build() {
            return new VatBreakdown(this);
        }
    }
}
