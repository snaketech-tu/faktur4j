package eu.snaketech.faktur4j.core.model;

/**
 * The payee: the party that receives the payment, if it is not the seller.
 *
 * <p>Business group BG-10 of EN16931-1. Instances are immutable and thread-safe. They are made with
 * {@link #builder()}.
 */
public final class Payee extends ModelObject {

    private static final String[] NAMES = {
        "name", "identifier", "legalRegistrationIdentifier"
    };

    private final String name;
    private final Identifier identifier;
    private final Identifier legalRegistrationIdentifier;

    private Payee(Builder builder) {
        this.name = builder.name;
        this.identifier = builder.identifier;
        this.legalRegistrationIdentifier = builder.legalRegistrationIdentifier;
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
        builder.name = name;
        builder.identifier = identifier;
        builder.legalRegistrationIdentifier = legalRegistrationIdentifier;
        return builder;
    }

    /**
     * Returns the payee name (BT-59, 1..1).
     *
     * @return the payee name, or {@code null} if it is not set
     */
    public String name() {
        return name;
    }

    /**
     * Returns the payee identifier (BT-60, 0..1).
     *
     * <p>Its scheme identifier (BT-60-1) is a code from
     * {@link eu.snaketech.faktur4j.core.codes.CodeLists#ICD}.
     *
     * @return the payee identifier, or {@code null} if it is not set
     */
    public Identifier identifier() {
        return identifier;
    }

    /**
     * Returns the payee legal registration identifier (BT-61, 0..1).
     *
     * <p>Its scheme identifier (BT-61-1) is a code from
     * {@link eu.snaketech.faktur4j.core.codes.CodeLists#ICD}.
     *
     * @return the payee legal registration identifier, or {@code null} if it is not set
     */
    public Identifier legalRegistrationIdentifier() {
        return legalRegistrationIdentifier;
    }

    @Override
    Object[] values() {
        return new Object[] {name, identifier, legalRegistrationIdentifier};
    }

    @Override
    String[] names() {
        return NAMES;
    }

    /**
     * A builder for {@link Payee}.
     *
     * <p>Every setter replaces the value set before. Passing {@code null} removes a value. A
     * builder is not thread-safe and can build any number of objects.
     */
    public static final class Builder {

        private String name;
        private Identifier identifier;
        private Identifier legalRegistrationIdentifier;

        private Builder() {
        }

        /**
         * Sets the payee name (BT-59, 1..1).
         *
         * @param name the payee name, or {@code null} to remove it
         * @return this builder
         */
        public Builder name(String name) {
            this.name = name;
            return this;
        }

        /**
         * Sets the payee identifier (BT-60, 0..1).
         *
         * <p>Its scheme identifier (BT-60-1) is a code from
         * {@link eu.snaketech.faktur4j.core.codes.CodeLists#ICD}.
         *
         * @param identifier the payee identifier, or {@code null} to remove it
         * @return this builder
         */
        public Builder identifier(Identifier identifier) {
            this.identifier = identifier;
            return this;
        }

        /**
         * Sets the payee legal registration identifier (BT-61, 0..1).
         *
         * <p>Its scheme identifier (BT-61-1) is a code from
         * {@link eu.snaketech.faktur4j.core.codes.CodeLists#ICD}.
         *
         * @param legalRegistrationIdentifier the payee legal registration identifier, or
         *     {@code null} to remove it
         * @return this builder
         */
        public Builder legalRegistrationIdentifier(Identifier legalRegistrationIdentifier) {
            this.legalRegistrationIdentifier = legalRegistrationIdentifier;
            return this;
        }

        /**
         * Builds the payee from the values set so far.
         *
         * <p>This checks no cardinalities or business rules.
         *
         * @return the payee
         */
        public Payee build() {
            return new Payee(this);
        }
    }
}
