package eu.snaketech.faktur4j.core.model;

/**
 * The seller tax representative: the party that accounts for VAT on behalf of the seller.
 *
 * <p>Business group BG-11 of EN16931-1. Instances are immutable and thread-safe. They are made with
 * {@link #builder()}.
 */
public final class SellerTaxRepresentative extends ModelObject {

    private static final String[] NAMES = {
        "name", "vatIdentifier", "postalAddress"
    };

    private final String name;
    private final String vatIdentifier;
    private final PostalAddress postalAddress;

    private SellerTaxRepresentative(Builder builder) {
        this.name = builder.name;
        this.vatIdentifier = builder.vatIdentifier;
        this.postalAddress = builder.postalAddress;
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
        builder.vatIdentifier = vatIdentifier;
        builder.postalAddress = postalAddress;
        return builder;
    }

    /**
     * Returns the seller tax representative name (BT-62, 1..1).
     *
     * @return the seller tax representative name, or {@code null} if it is not set
     */
    public String name() {
        return name;
    }

    /**
     * Returns the seller tax representative VAT identifier (BT-63, 1..1).
     *
     * @return the seller tax representative VAT identifier, or {@code null} if it is not set
     */
    public String vatIdentifier() {
        return vatIdentifier;
    }

    /**
     * Returns the seller tax representative postal address (BG-12, 1..1).
     *
     * @return the seller tax representative postal address, or {@code null} if it is not set
     */
    public PostalAddress postalAddress() {
        return postalAddress;
    }

    @Override
    Object[] values() {
        return new Object[] {name, vatIdentifier, postalAddress};
    }

    @Override
    String[] names() {
        return NAMES;
    }

    /**
     * A builder for {@link SellerTaxRepresentative}.
     *
     * <p>Every setter replaces the value set before. Passing {@code null} removes a value. A
     * builder is not thread-safe and can build any number of objects.
     */
    public static final class Builder {

        private String name;
        private String vatIdentifier;
        private PostalAddress postalAddress;

        private Builder() {
        }

        /**
         * Sets the seller tax representative name (BT-62, 1..1).
         *
         * @param name the seller tax representative name, or {@code null} to remove it
         * @return this builder
         */
        public Builder name(String name) {
            this.name = name;
            return this;
        }

        /**
         * Sets the seller tax representative VAT identifier (BT-63, 1..1).
         *
         * @param vatIdentifier the seller tax representative VAT identifier, or {@code null} to
         *     remove it
         * @return this builder
         */
        public Builder vatIdentifier(String vatIdentifier) {
            this.vatIdentifier = vatIdentifier;
            return this;
        }

        /**
         * Sets the seller tax representative postal address (BG-12, 1..1).
         *
         * @param postalAddress the seller tax representative postal address, or {@code null} to
         *     remove it
         * @return this builder
         */
        public Builder postalAddress(PostalAddress postalAddress) {
            this.postalAddress = postalAddress;
            return this;
        }

        /**
         * Builds the seller tax representative from the values set so far.
         *
         * <p>This checks no cardinalities or business rules.
         *
         * @return the seller tax representative
         */
        public SellerTaxRepresentative build() {
            return new SellerTaxRepresentative(this);
        }
    }
}
