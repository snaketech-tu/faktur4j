package eu.snaketech.faktur4j.core.model;

/**
 * A postal address.
 *
 * <p>The same structure is used for the seller (BG-5, BT-35 to BT-40 and BT-162), the buyer (BG-8,
 * BT-50 to BT-55 and BT-163), the seller tax representative (BG-12, BT-64 to BT-69 and BT-164) and
 * the deliver to address (BG-15, BT-75 to BT-80 and BT-165). The business terms given below are
 * those of the seller.
 *
 * <p>Business groups BG-5, BG-8, BG-12, BG-15 of EN16931-1. Instances are immutable and
 * thread-safe. They are made with {@link #builder()}.
 */
public final class PostalAddress extends ModelObject {

    private static final String[] NAMES = {
        "addressLine1", "addressLine2", "addressLine3", "city", "postCode", "countrySubdivision",
        "countryCode"
    };

    private final String addressLine1;
    private final String addressLine2;
    private final String addressLine3;
    private final String city;
    private final String postCode;
    private final String countrySubdivision;
    private final String countryCode;

    private PostalAddress(Builder builder) {
        this.addressLine1 = builder.addressLine1;
        this.addressLine2 = builder.addressLine2;
        this.addressLine3 = builder.addressLine3;
        this.city = builder.city;
        this.postCode = builder.postCode;
        this.countrySubdivision = builder.countrySubdivision;
        this.countryCode = builder.countryCode;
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
        builder.addressLine1 = addressLine1;
        builder.addressLine2 = addressLine2;
        builder.addressLine3 = addressLine3;
        builder.city = city;
        builder.postCode = postCode;
        builder.countrySubdivision = countrySubdivision;
        builder.countryCode = countryCode;
        return builder;
    }

    /**
     * Returns the first address line (BT-35, 0..1).
     *
     * @return the first address line, or {@code null} if it is not set
     */
    public String addressLine1() {
        return addressLine1;
    }

    /**
     * Returns the second address line (BT-36, 0..1).
     *
     * @return the second address line, or {@code null} if it is not set
     */
    public String addressLine2() {
        return addressLine2;
    }

    /**
     * Returns the third address line (BT-162, 0..1).
     *
     * @return the third address line, or {@code null} if it is not set
     */
    public String addressLine3() {
        return addressLine3;
    }

    /**
     * Returns the city (BT-37, 0..1).
     *
     * @return the city, or {@code null} if it is not set
     */
    public String city() {
        return city;
    }

    /**
     * Returns the post code (BT-38, 0..1).
     *
     * @return the post code, or {@code null} if it is not set
     */
    public String postCode() {
        return postCode;
    }

    /**
     * Returns the country subdivision (BT-39, 0..1).
     *
     * @return the country subdivision, or {@code null} if it is not set
     */
    public String countrySubdivision() {
        return countrySubdivision;
    }

    /**
     * Returns the country code (BT-40, 1..1).
     *
     * <p>A code from {@link eu.snaketech.faktur4j.core.codes.CodeLists#ISO_3166_1}, for example
     * {@code "DE"}.
     *
     * @return the country code, or {@code null} if it is not set
     */
    public String countryCode() {
        return countryCode;
    }

    @Override
    Object[] values() {
        return new Object[] {
            addressLine1, addressLine2, addressLine3, city, postCode, countrySubdivision,
            countryCode
        };
    }

    @Override
    String[] names() {
        return NAMES;
    }

    /**
     * A builder for {@link PostalAddress}.
     *
     * <p>Every setter replaces the value set before. Passing {@code null} removes a value. A
     * builder is not thread-safe and can build any number of objects.
     */
    public static final class Builder {

        private String addressLine1;
        private String addressLine2;
        private String addressLine3;
        private String city;
        private String postCode;
        private String countrySubdivision;
        private String countryCode;

        private Builder() {
        }

        /**
         * Sets the first address line (BT-35, 0..1).
         *
         * @param addressLine1 the first address line, or {@code null} to remove it
         * @return this builder
         */
        public Builder addressLine1(String addressLine1) {
            this.addressLine1 = addressLine1;
            return this;
        }

        /**
         * Sets the second address line (BT-36, 0..1).
         *
         * @param addressLine2 the second address line, or {@code null} to remove it
         * @return this builder
         */
        public Builder addressLine2(String addressLine2) {
            this.addressLine2 = addressLine2;
            return this;
        }

        /**
         * Sets the third address line (BT-162, 0..1).
         *
         * @param addressLine3 the third address line, or {@code null} to remove it
         * @return this builder
         */
        public Builder addressLine3(String addressLine3) {
            this.addressLine3 = addressLine3;
            return this;
        }

        /**
         * Sets the city (BT-37, 0..1).
         *
         * @param city the city, or {@code null} to remove it
         * @return this builder
         */
        public Builder city(String city) {
            this.city = city;
            return this;
        }

        /**
         * Sets the post code (BT-38, 0..1).
         *
         * @param postCode the post code, or {@code null} to remove it
         * @return this builder
         */
        public Builder postCode(String postCode) {
            this.postCode = postCode;
            return this;
        }

        /**
         * Sets the country subdivision (BT-39, 0..1).
         *
         * @param countrySubdivision the country subdivision, or {@code null} to remove it
         * @return this builder
         */
        public Builder countrySubdivision(String countrySubdivision) {
            this.countrySubdivision = countrySubdivision;
            return this;
        }

        /**
         * Sets the country code (BT-40, 1..1).
         *
         * <p>A code from {@link eu.snaketech.faktur4j.core.codes.CodeLists#ISO_3166_1}, for example
         * {@code "DE"}.
         *
         * @param countryCode the country code, or {@code null} to remove it
         * @return this builder
         */
        public Builder countryCode(String countryCode) {
            this.countryCode = countryCode;
            return this;
        }

        /**
         * Builds the postal address from the values set so far.
         *
         * <p>This checks no cardinalities or business rules.
         *
         * @return the postal address
         */
        public PostalAddress build() {
            return new PostalAddress(this);
        }
    }
}
