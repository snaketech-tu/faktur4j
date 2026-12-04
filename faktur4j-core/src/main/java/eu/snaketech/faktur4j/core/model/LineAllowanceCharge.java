package eu.snaketech.faktur4j.core.model;

import eu.snaketech.faktur4j.core.types.Amount;
import eu.snaketech.faktur4j.core.types.Percentage;

/**
 * An allowance (BG-27) or a charge (BG-28) on an invoice line.
 *
 * <p>Whether it is an allowance or a charge follows from the list of the line that holds it:
 * {@link InvoiceLine#allowances()} or {@link InvoiceLine#charges()}. The business terms given below
 * are those of an allowance (BT-136 to BT-140). For a charge they are BT-141 to BT-145.
 *
 * <p>Business groups BG-27, BG-28 of EN16931-1. Instances are immutable and thread-safe. They are
 * made with {@link #builder()}.
 */
public final class LineAllowanceCharge extends ModelObject {

    private static final String[] NAMES = {
        "amount", "baseAmount", "percentage", "reason", "reasonCode"
    };

    private final Amount amount;
    private final Amount baseAmount;
    private final Percentage percentage;
    private final String reason;
    private final String reasonCode;

    private LineAllowanceCharge(Builder builder) {
        this.amount = builder.amount;
        this.baseAmount = builder.baseAmount;
        this.percentage = builder.percentage;
        this.reason = builder.reason;
        this.reasonCode = builder.reasonCode;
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
        builder.reason = reason;
        builder.reasonCode = reasonCode;
        return builder;
    }

    /**
     * Returns the amount (BT-136, 1..1).
     *
     * <p>Without VAT.
     *
     * @return the amount, or {@code null} if it is not set
     */
    public Amount amount() {
        return amount;
    }

    /**
     * Returns the base amount (BT-137, 0..1).
     *
     * <p>The amount that the percentage applies to.
     *
     * @return the base amount, or {@code null} if it is not set
     */
    public Amount baseAmount() {
        return baseAmount;
    }

    /**
     * Returns the percentage (BT-138, 0..1).
     *
     * @return the percentage, or {@code null} if it is not set
     */
    public Percentage percentage() {
        return percentage;
    }

    /**
     * Returns the reason (BT-139, 0..1).
     *
     * @return the reason, or {@code null} if it is not set
     */
    public String reason() {
        return reason;
    }

    /**
     * Returns the reason code (BT-140, 0..1).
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

    @Override
    Object[] values() {
        return new Object[] {amount, baseAmount, percentage, reason, reasonCode};
    }

    @Override
    String[] names() {
        return NAMES;
    }

    /**
     * A builder for {@link LineAllowanceCharge}.
     *
     * <p>Every setter replaces the value set before. Passing {@code null} removes a value. A
     * builder is not thread-safe and can build any number of objects.
     */
    public static final class Builder {

        private Amount amount;
        private Amount baseAmount;
        private Percentage percentage;
        private String reason;
        private String reasonCode;

        private Builder() {
        }

        /**
         * Sets the amount (BT-136, 1..1).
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
         * Sets the base amount (BT-137, 0..1).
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
         * Sets the percentage (BT-138, 0..1).
         *
         * @param percentage the percentage, or {@code null} to remove it
         * @return this builder
         */
        public Builder percentage(Percentage percentage) {
            this.percentage = percentage;
            return this;
        }

        /**
         * Sets the reason (BT-139, 0..1).
         *
         * @param reason the reason, or {@code null} to remove it
         * @return this builder
         */
        public Builder reason(String reason) {
            this.reason = reason;
            return this;
        }

        /**
         * Sets the reason code (BT-140, 0..1).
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
         * Builds the line allowance charge from the values set so far.
         *
         * <p>This checks no cardinalities or business rules.
         *
         * @return the line allowance charge
         */
        public LineAllowanceCharge build() {
            return new LineAllowanceCharge(this);
        }
    }
}
