package eu.snaketech.faktur4j.core.model;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Objects;

/**
 * How the invoice is to be paid.
 *
 * <p>Business group BG-16 of EN16931-1. Instances are immutable and thread-safe. They are made with
 * {@link #builder()}.
 */
public final class PaymentInstructions extends ModelObject {

    private static final String[] NAMES = {
        "paymentMeansTypeCode", "paymentMeansText", "remittanceInformation", "creditTransfers",
        "paymentCard", "directDebit"
    };

    private final String paymentMeansTypeCode;
    private final String paymentMeansText;
    private final String remittanceInformation;
    private final List<CreditTransfer> creditTransfers;
    private final PaymentCard paymentCard;
    private final DirectDebit directDebit;

    private PaymentInstructions(Builder builder) {
        this.paymentMeansTypeCode = builder.paymentMeansTypeCode;
        this.paymentMeansText = builder.paymentMeansText;
        this.remittanceInformation = builder.remittanceInformation;
        this.creditTransfers = copy(builder.creditTransfers);
        this.paymentCard = builder.paymentCard;
        this.directDebit = builder.directDebit;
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
        builder.paymentMeansTypeCode = paymentMeansTypeCode;
        builder.paymentMeansText = paymentMeansText;
        builder.remittanceInformation = remittanceInformation;
        builder.creditTransfers.addAll(creditTransfers);
        builder.paymentCard = paymentCard;
        builder.directDebit = directDebit;
        return builder;
    }

    /**
     * Returns the payment means type code (BT-81, 1..1).
     *
     * <p>A code from {@link eu.snaketech.faktur4j.core.codes.CodeLists#UNTDID_4461}, for example
     * {@code "58"} for a SEPA credit transfer.
     *
     * @return the payment means type code, or {@code null} if it is not set
     */
    public String paymentMeansTypeCode() {
        return paymentMeansTypeCode;
    }

    /**
     * Returns the payment means text (BT-82, 0..1).
     *
     * @return the payment means text, or {@code null} if it is not set
     */
    public String paymentMeansText() {
        return paymentMeansText;
    }

    /**
     * Returns the remittance information (BT-83, 0..1).
     *
     * <p>The value the buyer is asked to quote with the payment.
     *
     * @return the remittance information, or {@code null} if it is not set
     */
    public String remittanceInformation() {
        return remittanceInformation;
    }

    /**
     * Returns the credit transfers (BG-17, 0..n).
     *
     * @return the credit transfers, never {@code null}; the list cannot be modified
     */
    public List<CreditTransfer> creditTransfers() {
        return creditTransfers;
    }

    /**
     * Returns the payment card information (BG-18, 0..1).
     *
     * @return the payment card information, or {@code null} if it is not set
     */
    public PaymentCard paymentCard() {
        return paymentCard;
    }

    /**
     * Returns the direct debit (BG-19, 0..1).
     *
     * @return the direct debit, or {@code null} if it is not set
     */
    public DirectDebit directDebit() {
        return directDebit;
    }

    @Override
    Object[] values() {
        return new Object[] {
            paymentMeansTypeCode, paymentMeansText, remittanceInformation, creditTransfers,
            paymentCard, directDebit
        };
    }

    @Override
    String[] names() {
        return NAMES;
    }

    /**
     * A builder for {@link PaymentInstructions}.
     *
     * <p>Every setter replaces the value set before. Passing {@code null} removes a value. A
     * builder is not thread-safe and can build any number of objects.
     */
    public static final class Builder {

        private String paymentMeansTypeCode;
        private String paymentMeansText;
        private String remittanceInformation;
        private final List<CreditTransfer> creditTransfers = new ArrayList<>();
        private PaymentCard paymentCard;
        private DirectDebit directDebit;

        private Builder() {
        }

        /**
         * Sets the payment means type code (BT-81, 1..1).
         *
         * <p>A code from {@link eu.snaketech.faktur4j.core.codes.CodeLists#UNTDID_4461}, for
         * example {@code "58"} for a SEPA credit transfer.
         *
         * @param paymentMeansTypeCode the payment means type code, or {@code null} to remove it
         * @return this builder
         */
        public Builder paymentMeansTypeCode(String paymentMeansTypeCode) {
            this.paymentMeansTypeCode = paymentMeansTypeCode;
            return this;
        }

        /**
         * Sets the payment means text (BT-82, 0..1).
         *
         * @param paymentMeansText the payment means text, or {@code null} to remove it
         * @return this builder
         */
        public Builder paymentMeansText(String paymentMeansText) {
            this.paymentMeansText = paymentMeansText;
            return this;
        }

        /**
         * Sets the remittance information (BT-83, 0..1).
         *
         * <p>The value the buyer is asked to quote with the payment.
         *
         * @param remittanceInformation the remittance information, or {@code null} to remove it
         * @return this builder
         */
        public Builder remittanceInformation(String remittanceInformation) {
            this.remittanceInformation = remittanceInformation;
            return this;
        }

        /**
         * Adds one entry to the credit transfers (BG-17, 0..n).
         *
         * @param creditTransfer the entry to add
         * @return this builder
         * @throws NullPointerException if the entry is {@code null}
         */
        public Builder addCreditTransfer(CreditTransfer creditTransfer) {
            creditTransfers.add(Objects.requireNonNull(creditTransfer,
                    "Credit transfers must not contain null"));
            return this;
        }

        /**
         * Replaces the credit transfers (BG-17, 0..n).
         *
         * @param creditTransfers the new entries, in order; the collection is copied
         * @return this builder
         * @throws NullPointerException if the collection or one of its entries is {@code null}
         */
        public Builder creditTransfers(Collection<? extends CreditTransfer> creditTransfers) {
            List<CreditTransfer> entries = new ArrayList<>(creditTransfers);
            for (CreditTransfer entry : entries) {
                Objects.requireNonNull(entry, "Credit transfers must not contain null");
            }
            this.creditTransfers.clear();
            this.creditTransfers.addAll(entries);
            return this;
        }

        /**
         * Sets the payment card information (BG-18, 0..1).
         *
         * @param paymentCard the payment card information, or {@code null} to remove it
         * @return this builder
         */
        public Builder paymentCard(PaymentCard paymentCard) {
            this.paymentCard = paymentCard;
            return this;
        }

        /**
         * Sets the direct debit (BG-19, 0..1).
         *
         * @param directDebit the direct debit, or {@code null} to remove it
         * @return this builder
         */
        public Builder directDebit(DirectDebit directDebit) {
            this.directDebit = directDebit;
            return this;
        }

        /**
         * Builds the payment instructions from the values set so far.
         *
         * <p>This checks no cardinalities or business rules.
         *
         * @return the payment instructions
         */
        public PaymentInstructions build() {
            return new PaymentInstructions(this);
        }
    }
}
