package eu.snaketech.faktur4j.core.model;

/**
 * The buyer: the party that acquires the goods or services.
 *
 * <p>Business group BG-7 of EN16931-1. Instances are immutable and thread-safe. They are made with
 * {@link #builder()}.
 */
public final class Buyer extends ModelObject {

    private static final String[] NAMES = {
        "name", "tradingName", "identifier", "legalRegistrationIdentifier", "vatIdentifier",
        "electronicAddress", "postalAddress", "contact"
    };

    private final String name;
    private final String tradingName;
    private final Identifier identifier;
    private final Identifier legalRegistrationIdentifier;
    private final String vatIdentifier;
    private final ElectronicAddress electronicAddress;
    private final PostalAddress postalAddress;
    private final Contact contact;

    private Buyer(Builder builder) {
        this.name = builder.name;
        this.tradingName = builder.tradingName;
        this.identifier = builder.identifier;
        this.legalRegistrationIdentifier = builder.legalRegistrationIdentifier;
        this.vatIdentifier = builder.vatIdentifier;
        this.electronicAddress = builder.electronicAddress;
        this.postalAddress = builder.postalAddress;
        this.contact = builder.contact;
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
        builder.tradingName = tradingName;
        builder.identifier = identifier;
        builder.legalRegistrationIdentifier = legalRegistrationIdentifier;
        builder.vatIdentifier = vatIdentifier;
        builder.electronicAddress = electronicAddress;
        builder.postalAddress = postalAddress;
        builder.contact = contact;
        return builder;
    }

    /**
     * Returns the buyer name (BT-44, 1..1).
     *
     * @return the buyer name, or {@code null} if it is not set
     */
    public String name() {
        return name;
    }

    /**
     * Returns the buyer trading name (BT-45, 0..1).
     *
     * @return the buyer trading name, or {@code null} if it is not set
     */
    public String tradingName() {
        return tradingName;
    }

    /**
     * Returns the buyer identifier (BT-46, 0..1).
     *
     * <p>Its scheme identifier (BT-46-1) is a code from
     * {@link eu.snaketech.faktur4j.core.codes.CodeLists#ICD}.
     *
     * @return the buyer identifier, or {@code null} if it is not set
     */
    public Identifier identifier() {
        return identifier;
    }

    /**
     * Returns the buyer legal registration identifier (BT-47, 0..1).
     *
     * <p>Its scheme identifier (BT-47-1) is a code from
     * {@link eu.snaketech.faktur4j.core.codes.CodeLists#ICD}.
     *
     * @return the buyer legal registration identifier, or {@code null} if it is not set
     */
    public Identifier legalRegistrationIdentifier() {
        return legalRegistrationIdentifier;
    }

    /**
     * Returns the buyer VAT identifier (BT-48, 0..1).
     *
     * @return the buyer VAT identifier, or {@code null} if it is not set
     */
    public String vatIdentifier() {
        return vatIdentifier;
    }

    /**
     * Returns the buyer electronic address (BT-49, 0..1).
     *
     * @return the buyer electronic address, or {@code null} if it is not set
     */
    public ElectronicAddress electronicAddress() {
        return electronicAddress;
    }

    /**
     * Returns the buyer postal address (BG-8, 1..1).
     *
     * @return the buyer postal address, or {@code null} if it is not set
     */
    public PostalAddress postalAddress() {
        return postalAddress;
    }

    /**
     * Returns the buyer contact (BG-9, 0..1).
     *
     * @return the buyer contact, or {@code null} if it is not set
     */
    public Contact contact() {
        return contact;
    }

    @Override
    Object[] values() {
        return new Object[] {
            name, tradingName, identifier, legalRegistrationIdentifier, vatIdentifier,
            electronicAddress, postalAddress, contact
        };
    }

    @Override
    String[] names() {
        return NAMES;
    }

    /**
     * A builder for {@link Buyer}.
     *
     * <p>Every setter replaces the value set before. Passing {@code null} removes a value. A
     * builder is not thread-safe and can build any number of objects.
     */
    public static final class Builder {

        private String name;
        private String tradingName;
        private Identifier identifier;
        private Identifier legalRegistrationIdentifier;
        private String vatIdentifier;
        private ElectronicAddress electronicAddress;
        private PostalAddress postalAddress;
        private Contact contact;

        private Builder() {
        }

        /**
         * Sets the buyer name (BT-44, 1..1).
         *
         * @param name the buyer name, or {@code null} to remove it
         * @return this builder
         */
        public Builder name(String name) {
            this.name = name;
            return this;
        }

        /**
         * Sets the buyer trading name (BT-45, 0..1).
         *
         * @param tradingName the buyer trading name, or {@code null} to remove it
         * @return this builder
         */
        public Builder tradingName(String tradingName) {
            this.tradingName = tradingName;
            return this;
        }

        /**
         * Sets the buyer identifier (BT-46, 0..1).
         *
         * <p>Its scheme identifier (BT-46-1) is a code from
         * {@link eu.snaketech.faktur4j.core.codes.CodeLists#ICD}.
         *
         * @param identifier the buyer identifier, or {@code null} to remove it
         * @return this builder
         */
        public Builder identifier(Identifier identifier) {
            this.identifier = identifier;
            return this;
        }

        /**
         * Sets the buyer legal registration identifier (BT-47, 0..1).
         *
         * <p>Its scheme identifier (BT-47-1) is a code from
         * {@link eu.snaketech.faktur4j.core.codes.CodeLists#ICD}.
         *
         * @param legalRegistrationIdentifier the buyer legal registration identifier, or
         *     {@code null} to remove it
         * @return this builder
         */
        public Builder legalRegistrationIdentifier(Identifier legalRegistrationIdentifier) {
            this.legalRegistrationIdentifier = legalRegistrationIdentifier;
            return this;
        }

        /**
         * Sets the buyer VAT identifier (BT-48, 0..1).
         *
         * @param vatIdentifier the buyer VAT identifier, or {@code null} to remove it
         * @return this builder
         */
        public Builder vatIdentifier(String vatIdentifier) {
            this.vatIdentifier = vatIdentifier;
            return this;
        }

        /**
         * Sets the buyer electronic address (BT-49, 0..1).
         *
         * @param electronicAddress the buyer electronic address, or {@code null} to remove it
         * @return this builder
         */
        public Builder electronicAddress(ElectronicAddress electronicAddress) {
            this.electronicAddress = electronicAddress;
            return this;
        }

        /**
         * Sets the buyer postal address (BG-8, 1..1).
         *
         * @param postalAddress the buyer postal address, or {@code null} to remove it
         * @return this builder
         */
        public Builder postalAddress(PostalAddress postalAddress) {
            this.postalAddress = postalAddress;
            return this;
        }

        /**
         * Sets the buyer contact (BG-9, 0..1).
         *
         * @param contact the buyer contact, or {@code null} to remove it
         * @return this builder
         */
        public Builder contact(Contact contact) {
            this.contact = contact;
            return this;
        }

        /**
         * Builds the buyer from the values set so far.
         *
         * <p>This checks no cardinalities or business rules.
         *
         * @return the buyer
         */
        public Buyer build() {
            return new Buyer(this);
        }
    }
}
