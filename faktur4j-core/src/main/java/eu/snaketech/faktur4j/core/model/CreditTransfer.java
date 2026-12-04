package eu.snaketech.faktur4j.core.model;

/**
 * An account to which a credit transfer is made.
 *
 * <p>Business group BG-17 of EN16931-1. Instances are immutable and thread-safe. They are made with
 * {@link #builder()}.
 */
public final class CreditTransfer extends ModelObject {

    private static final String[] NAMES = {
        "accountIdentifier", "accountName", "serviceProviderIdentifier"
    };

    private final String accountIdentifier;
    private final String accountName;
    private final String serviceProviderIdentifier;

    private CreditTransfer(Builder builder) {
        this.accountIdentifier = builder.accountIdentifier;
        this.accountName = builder.accountName;
        this.serviceProviderIdentifier = builder.serviceProviderIdentifier;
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
        builder.accountIdentifier = accountIdentifier;
        builder.accountName = accountName;
        builder.serviceProviderIdentifier = serviceProviderIdentifier;
        return builder;
    }

    /**
     * Returns the payment account identifier (BT-84, 1..1).
     *
     * <p>For example an IBAN.
     *
     * @return the payment account identifier, or {@code null} if it is not set
     */
    public String accountIdentifier() {
        return accountIdentifier;
    }

    /**
     * Returns the payment account name (BT-85, 0..1).
     *
     * @return the payment account name, or {@code null} if it is not set
     */
    public String accountName() {
        return accountName;
    }

    /**
     * Returns the payment service provider identifier (BT-86, 0..1).
     *
     * <p>For example a BIC.
     *
     * @return the payment service provider identifier, or {@code null} if it is not set
     */
    public String serviceProviderIdentifier() {
        return serviceProviderIdentifier;
    }

    @Override
    Object[] values() {
        return new Object[] {accountIdentifier, accountName, serviceProviderIdentifier};
    }

    @Override
    String[] names() {
        return NAMES;
    }

    /**
     * A builder for {@link CreditTransfer}.
     *
     * <p>Every setter replaces the value set before. Passing {@code null} removes a value. A
     * builder is not thread-safe and can build any number of objects.
     */
    public static final class Builder {

        private String accountIdentifier;
        private String accountName;
        private String serviceProviderIdentifier;

        private Builder() {
        }

        /**
         * Sets the payment account identifier (BT-84, 1..1).
         *
         * <p>For example an IBAN.
         *
         * @param accountIdentifier the payment account identifier, or {@code null} to remove it
         * @return this builder
         */
        public Builder accountIdentifier(String accountIdentifier) {
            this.accountIdentifier = accountIdentifier;
            return this;
        }

        /**
         * Sets the payment account name (BT-85, 0..1).
         *
         * @param accountName the payment account name, or {@code null} to remove it
         * @return this builder
         */
        public Builder accountName(String accountName) {
            this.accountName = accountName;
            return this;
        }

        /**
         * Sets the payment service provider identifier (BT-86, 0..1).
         *
         * <p>For example a BIC.
         *
         * @param serviceProviderIdentifier the payment service provider identifier, or {@code null}
         *     to remove it
         * @return this builder
         */
        public Builder serviceProviderIdentifier(String serviceProviderIdentifier) {
            this.serviceProviderIdentifier = serviceProviderIdentifier;
            return this;
        }

        /**
         * Builds the credit transfer from the values set so far.
         *
         * <p>This checks no cardinalities or business rules.
         *
         * @return the credit transfer
         */
        public CreditTransfer build() {
            return new CreditTransfer(this);
        }
    }
}
