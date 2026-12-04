package eu.snaketech.faktur4j.core.model;

/**
 * Contact details of the seller (BG-6, BT-41 to BT-43) or the buyer (BG-9, BT-56 to BT-58).
 *
 * <p>The business terms given below are those of the seller.
 *
 * <p>Business groups BG-6, BG-9 of EN16931-1. Instances are immutable and thread-safe. They are
 * made with {@link #builder()}.
 */
public final class Contact extends ModelObject {

    private static final String[] NAMES = {
        "contactPoint", "telephone", "email"
    };

    private final String contactPoint;
    private final String telephone;
    private final String email;

    private Contact(Builder builder) {
        this.contactPoint = builder.contactPoint;
        this.telephone = builder.telephone;
        this.email = builder.email;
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
        builder.contactPoint = contactPoint;
        builder.telephone = telephone;
        builder.email = email;
        return builder;
    }

    /**
     * Returns the contact point (BT-41, 0..1).
     *
     * <p>A person, department or office.
     *
     * @return the contact point, or {@code null} if it is not set
     */
    public String contactPoint() {
        return contactPoint;
    }

    /**
     * Returns the telephone number (BT-42, 0..1).
     *
     * @return the telephone number, or {@code null} if it is not set
     */
    public String telephone() {
        return telephone;
    }

    /**
     * Returns the email address (BT-43, 0..1).
     *
     * @return the email address, or {@code null} if it is not set
     */
    public String email() {
        return email;
    }

    @Override
    Object[] values() {
        return new Object[] {contactPoint, telephone, email};
    }

    @Override
    String[] names() {
        return NAMES;
    }

    /**
     * A builder for {@link Contact}.
     *
     * <p>Every setter replaces the value set before. Passing {@code null} removes a value. A
     * builder is not thread-safe and can build any number of objects.
     */
    public static final class Builder {

        private String contactPoint;
        private String telephone;
        private String email;

        private Builder() {
        }

        /**
         * Sets the contact point (BT-41, 0..1).
         *
         * <p>A person, department or office.
         *
         * @param contactPoint the contact point, or {@code null} to remove it
         * @return this builder
         */
        public Builder contactPoint(String contactPoint) {
            this.contactPoint = contactPoint;
            return this;
        }

        /**
         * Sets the telephone number (BT-42, 0..1).
         *
         * @param telephone the telephone number, or {@code null} to remove it
         * @return this builder
         */
        public Builder telephone(String telephone) {
            this.telephone = telephone;
            return this;
        }

        /**
         * Sets the email address (BT-43, 0..1).
         *
         * @param email the email address, or {@code null} to remove it
         * @return this builder
         */
        public Builder email(String email) {
            this.email = email;
            return this;
        }

        /**
         * Builds the contact from the values set so far.
         *
         * <p>This checks no cardinalities or business rules.
         *
         * @return the contact
         */
        public Contact build() {
            return new Contact(this);
        }
    }
}
