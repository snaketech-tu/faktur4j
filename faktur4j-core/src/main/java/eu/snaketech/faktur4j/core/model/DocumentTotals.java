package eu.snaketech.faktur4j.core.model;

import eu.snaketech.faktur4j.core.types.Amount;

/**
 * The monetary totals of the invoice.
 *
 * <p>Business group BG-22 of EN16931-1. Instances are immutable and thread-safe. They are made with
 * {@link #builder()}.
 */
public final class DocumentTotals extends ModelObject {

    private static final String[] NAMES = {
        "sumOfLineNetAmounts", "sumOfAllowances", "sumOfCharges", "totalWithoutVat", "totalVat",
        "totalVatInAccountingCurrency", "totalWithVat", "paidAmount", "roundingAmount",
        "amountDueForPayment"
    };

    private final Amount sumOfLineNetAmounts;
    private final Amount sumOfAllowances;
    private final Amount sumOfCharges;
    private final Amount totalWithoutVat;
    private final Amount totalVat;
    private final Amount totalVatInAccountingCurrency;
    private final Amount totalWithVat;
    private final Amount paidAmount;
    private final Amount roundingAmount;
    private final Amount amountDueForPayment;

    private DocumentTotals(Builder builder) {
        this.sumOfLineNetAmounts = builder.sumOfLineNetAmounts;
        this.sumOfAllowances = builder.sumOfAllowances;
        this.sumOfCharges = builder.sumOfCharges;
        this.totalWithoutVat = builder.totalWithoutVat;
        this.totalVat = builder.totalVat;
        this.totalVatInAccountingCurrency = builder.totalVatInAccountingCurrency;
        this.totalWithVat = builder.totalWithVat;
        this.paidAmount = builder.paidAmount;
        this.roundingAmount = builder.roundingAmount;
        this.amountDueForPayment = builder.amountDueForPayment;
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
        builder.sumOfLineNetAmounts = sumOfLineNetAmounts;
        builder.sumOfAllowances = sumOfAllowances;
        builder.sumOfCharges = sumOfCharges;
        builder.totalWithoutVat = totalWithoutVat;
        builder.totalVat = totalVat;
        builder.totalVatInAccountingCurrency = totalVatInAccountingCurrency;
        builder.totalWithVat = totalWithVat;
        builder.paidAmount = paidAmount;
        builder.roundingAmount = roundingAmount;
        builder.amountDueForPayment = amountDueForPayment;
        return builder;
    }

    /**
     * Returns the sum of invoice line net amounts (BT-106, 1..1).
     *
     * @return the sum of invoice line net amounts, or {@code null} if it is not set
     */
    public Amount sumOfLineNetAmounts() {
        return sumOfLineNetAmounts;
    }

    /**
     * Returns the sum of allowances on document level (BT-107, 0..1).
     *
     * @return the sum of allowances on document level, or {@code null} if it is not set
     */
    public Amount sumOfAllowances() {
        return sumOfAllowances;
    }

    /**
     * Returns the sum of charges on document level (BT-108, 0..1).
     *
     * @return the sum of charges on document level, or {@code null} if it is not set
     */
    public Amount sumOfCharges() {
        return sumOfCharges;
    }

    /**
     * Returns the invoice total amount without VAT (BT-109, 1..1).
     *
     * @return the invoice total amount without VAT, or {@code null} if it is not set
     */
    public Amount totalWithoutVat() {
        return totalWithoutVat;
    }

    /**
     * Returns the invoice total VAT amount (BT-110, 0..1).
     *
     * @return the invoice total VAT amount, or {@code null} if it is not set
     */
    public Amount totalVat() {
        return totalVat;
    }

    /**
     * Returns the invoice total VAT amount in accounting currency (BT-111, 0..1).
     *
     * <p>In the VAT accounting currency (BT-6), not in the invoice currency.
     *
     * @return the invoice total VAT amount in accounting currency, or {@code null} if it is not set
     */
    public Amount totalVatInAccountingCurrency() {
        return totalVatInAccountingCurrency;
    }

    /**
     * Returns the invoice total amount with VAT (BT-112, 1..1).
     *
     * @return the invoice total amount with VAT, or {@code null} if it is not set
     */
    public Amount totalWithVat() {
        return totalWithVat;
    }

    /**
     * Returns the paid amount (BT-113, 0..1).
     *
     * @return the paid amount, or {@code null} if it is not set
     */
    public Amount paidAmount() {
        return paidAmount;
    }

    /**
     * Returns the rounding amount (BT-114, 0..1).
     *
     * @return the rounding amount, or {@code null} if it is not set
     */
    public Amount roundingAmount() {
        return roundingAmount;
    }

    /**
     * Returns the amount due for payment (BT-115, 1..1).
     *
     * @return the amount due for payment, or {@code null} if it is not set
     */
    public Amount amountDueForPayment() {
        return amountDueForPayment;
    }

    @Override
    Object[] values() {
        return new Object[] {
            sumOfLineNetAmounts, sumOfAllowances, sumOfCharges, totalWithoutVat, totalVat,
            totalVatInAccountingCurrency, totalWithVat, paidAmount, roundingAmount,
            amountDueForPayment
        };
    }

    @Override
    String[] names() {
        return NAMES;
    }

    /**
     * A builder for {@link DocumentTotals}.
     *
     * <p>Every setter replaces the value set before. Passing {@code null} removes a value. A
     * builder is not thread-safe and can build any number of objects.
     */
    public static final class Builder {

        private Amount sumOfLineNetAmounts;
        private Amount sumOfAllowances;
        private Amount sumOfCharges;
        private Amount totalWithoutVat;
        private Amount totalVat;
        private Amount totalVatInAccountingCurrency;
        private Amount totalWithVat;
        private Amount paidAmount;
        private Amount roundingAmount;
        private Amount amountDueForPayment;

        private Builder() {
        }

        /**
         * Sets the sum of invoice line net amounts (BT-106, 1..1).
         *
         * @param sumOfLineNetAmounts the sum of invoice line net amounts, or {@code null} to remove
         *     it
         * @return this builder
         */
        public Builder sumOfLineNetAmounts(Amount sumOfLineNetAmounts) {
            this.sumOfLineNetAmounts = sumOfLineNetAmounts;
            return this;
        }

        /**
         * Sets the sum of allowances on document level (BT-107, 0..1).
         *
         * @param sumOfAllowances the sum of allowances on document level, or {@code null} to remove
         *     it
         * @return this builder
         */
        public Builder sumOfAllowances(Amount sumOfAllowances) {
            this.sumOfAllowances = sumOfAllowances;
            return this;
        }

        /**
         * Sets the sum of charges on document level (BT-108, 0..1).
         *
         * @param sumOfCharges the sum of charges on document level, or {@code null} to remove it
         * @return this builder
         */
        public Builder sumOfCharges(Amount sumOfCharges) {
            this.sumOfCharges = sumOfCharges;
            return this;
        }

        /**
         * Sets the invoice total amount without VAT (BT-109, 1..1).
         *
         * @param totalWithoutVat the invoice total amount without VAT, or {@code null} to remove it
         * @return this builder
         */
        public Builder totalWithoutVat(Amount totalWithoutVat) {
            this.totalWithoutVat = totalWithoutVat;
            return this;
        }

        /**
         * Sets the invoice total VAT amount (BT-110, 0..1).
         *
         * @param totalVat the invoice total VAT amount, or {@code null} to remove it
         * @return this builder
         */
        public Builder totalVat(Amount totalVat) {
            this.totalVat = totalVat;
            return this;
        }

        /**
         * Sets the invoice total VAT amount in accounting currency (BT-111, 0..1).
         *
         * <p>In the VAT accounting currency (BT-6), not in the invoice currency.
         *
         * @param totalVatInAccountingCurrency the invoice total VAT amount in accounting currency,
         *     or {@code null} to remove it
         * @return this builder
         */
        public Builder totalVatInAccountingCurrency(Amount totalVatInAccountingCurrency) {
            this.totalVatInAccountingCurrency = totalVatInAccountingCurrency;
            return this;
        }

        /**
         * Sets the invoice total amount with VAT (BT-112, 1..1).
         *
         * @param totalWithVat the invoice total amount with VAT, or {@code null} to remove it
         * @return this builder
         */
        public Builder totalWithVat(Amount totalWithVat) {
            this.totalWithVat = totalWithVat;
            return this;
        }

        /**
         * Sets the paid amount (BT-113, 0..1).
         *
         * @param paidAmount the paid amount, or {@code null} to remove it
         * @return this builder
         */
        public Builder paidAmount(Amount paidAmount) {
            this.paidAmount = paidAmount;
            return this;
        }

        /**
         * Sets the rounding amount (BT-114, 0..1).
         *
         * @param roundingAmount the rounding amount, or {@code null} to remove it
         * @return this builder
         */
        public Builder roundingAmount(Amount roundingAmount) {
            this.roundingAmount = roundingAmount;
            return this;
        }

        /**
         * Sets the amount due for payment (BT-115, 1..1).
         *
         * @param amountDueForPayment the amount due for payment, or {@code null} to remove it
         * @return this builder
         */
        public Builder amountDueForPayment(Amount amountDueForPayment) {
            this.amountDueForPayment = amountDueForPayment;
            return this;
        }

        /**
         * Builds the document totals from the values set so far.
         *
         * <p>This checks no cardinalities or business rules.
         *
         * @return the document totals
         */
        public DocumentTotals build() {
            return new DocumentTotals(this);
        }
    }
}
