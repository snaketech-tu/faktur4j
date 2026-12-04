package eu.snaketech.faktur4j.core.model;

/**
 * The direct debit mandate under which the invoice is collected.
 *
 * <p>Business group BG-19 of EN16931-1. Instances are immutable and thread-safe. They are made with
 * {@link #builder()}.
 */
public final class DirectDebit extends ModelObject {

    private static final String[] NAMES = {
        "mandateReference", "creditorIdentifier", "debitedAccountIdentifier"
    };

    private final String mandateReference;
    private final String creditorIdentifier;
    private final String debitedAccountIdentifier;

    private DirectDebit(Builder builder) {
        this.mandateReference = builder.mandateReference;
        this.creditorIdentifier = builder.creditorIdentifier;
        this.debitedAccountIdentifier = builder.debitedAccountIdentifier;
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
        builder.mandateReference = mandateReference;
        builder.creditorIdentifier = creditorIdentifier;
        builder.debitedAccountIdentifier = debitedAccountIdentifier;
        return builder;
    }

    /**
     * Returns the mandate reference identifier (BT-89, 0..1).
     *
     * @return the mandate reference identifier, or {@code null} if it is not set
     */
    public String mandateReference() {
        return mandateReference;
    }

    /**
     * Returns the bank assigned creditor identifier (BT-90, 0..1).
     *
     * @return the bank assigned creditor identifier, or {@code null} if it is not set
     */
    public String creditorIdentifier() {
        return creditorIdentifier;
    }

    /**
     * Returns the debited account identifier (BT-91, 0..1).
     *
     * @return the debited account identifier, or {@code null} if it is not set
     */
    public String debitedAccountIdentifier() {
        return debitedAccountIdentifier;
    }

    @Override
    Object[] values() {
        return new Object[] {mandateReference, creditorIdentifier, debitedAccountIdentifier};
    }

    @Override
    String[] names() {
        return NAMES;
    }

    /**
     * A builder for {@link DirectDebit}.
     *
     * <p>Every setter replaces the value set before. Passing {@code null} removes a value. A
     * builder is not thread-safe and can build any number of objects.
     */
    public static final class Builder {

        private String mandateReference;
        private String creditorIdentifier;
        private String debitedAccountIdentifier;

        private Builder() {
        }

        /**
         * Sets the mandate reference identifier (BT-89, 0..1).
         *
         * @param mandateReference the mandate reference identifier, or {@code null} to remove it
         * @return this builder
         */
        public Builder mandateReference(String mandateReference) {
            this.mandateReference = mandateReference;
            return this;
        }

        /**
         * Sets the bank assigned creditor identifier (BT-90, 0..1).
         *
         * @param creditorIdentifier the bank assigned creditor identifier, or {@code null} to
         *     remove it
         * @return this builder
         */
        public Builder creditorIdentifier(String creditorIdentifier) {
            this.creditorIdentifier = creditorIdentifier;
            return this;
        }

        /**
         * Sets the debited account identifier (BT-91, 0..1).
         *
         * @param debitedAccountIdentifier the debited account identifier, or {@code null} to remove
         *     it
         * @return this builder
         */
        public Builder debitedAccountIdentifier(String debitedAccountIdentifier) {
            this.debitedAccountIdentifier = debitedAccountIdentifier;
            return this;
        }

        /**
         * Builds the direct debit from the values set so far.
         *
         * <p>This checks no cardinalities or business rules.
         *
         * @return the direct debit
         */
        public DirectDebit build() {
            return new DirectDebit(this);
        }
    }
}
