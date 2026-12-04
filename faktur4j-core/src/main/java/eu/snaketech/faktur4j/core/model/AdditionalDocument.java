package eu.snaketech.faktur4j.core.model;

/**
 * A document that supports the invoice, given by reference, by location or as an attachment.
 *
 * <p>Business group BG-24 of EN16931-1. Instances are immutable and thread-safe. They are made with
 * {@link #builder()}.
 */
public final class AdditionalDocument extends ModelObject {

    private static final String[] NAMES = {
        "reference", "description", "externalLocation", "attachment"
    };

    private final String reference;
    private final String description;
    private final String externalLocation;
    private final Attachment attachment;

    private AdditionalDocument(Builder builder) {
        this.reference = builder.reference;
        this.description = builder.description;
        this.externalLocation = builder.externalLocation;
        this.attachment = builder.attachment;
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
        builder.reference = reference;
        builder.description = description;
        builder.externalLocation = externalLocation;
        builder.attachment = attachment;
        return builder;
    }

    /**
     * Returns the supporting document reference (BT-122, 1..1).
     *
     * @return the supporting document reference, or {@code null} if it is not set
     */
    public String reference() {
        return reference;
    }

    /**
     * Returns the supporting document description (BT-123, 0..1).
     *
     * @return the supporting document description, or {@code null} if it is not set
     */
    public String description() {
        return description;
    }

    /**
     * Returns the external document location (BT-124, 0..1).
     *
     * <p>The URL where the document can be found.
     *
     * @return the external document location, or {@code null} if it is not set
     */
    public String externalLocation() {
        return externalLocation;
    }

    /**
     * Returns the attached document (BT-125, 0..1).
     *
     * @return the attached document, or {@code null} if it is not set
     */
    public Attachment attachment() {
        return attachment;
    }

    @Override
    Object[] values() {
        return new Object[] {reference, description, externalLocation, attachment};
    }

    @Override
    String[] names() {
        return NAMES;
    }

    /**
     * A builder for {@link AdditionalDocument}.
     *
     * <p>Every setter replaces the value set before. Passing {@code null} removes a value. A
     * builder is not thread-safe and can build any number of objects.
     */
    public static final class Builder {

        private String reference;
        private String description;
        private String externalLocation;
        private Attachment attachment;

        private Builder() {
        }

        /**
         * Sets the supporting document reference (BT-122, 1..1).
         *
         * @param reference the supporting document reference, or {@code null} to remove it
         * @return this builder
         */
        public Builder reference(String reference) {
            this.reference = reference;
            return this;
        }

        /**
         * Sets the supporting document description (BT-123, 0..1).
         *
         * @param description the supporting document description, or {@code null} to remove it
         * @return this builder
         */
        public Builder description(String description) {
            this.description = description;
            return this;
        }

        /**
         * Sets the external document location (BT-124, 0..1).
         *
         * <p>The URL where the document can be found.
         *
         * @param externalLocation the external document location, or {@code null} to remove it
         * @return this builder
         */
        public Builder externalLocation(String externalLocation) {
            this.externalLocation = externalLocation;
            return this;
        }

        /**
         * Sets the attached document (BT-125, 0..1).
         *
         * @param attachment the attached document, or {@code null} to remove it
         * @return this builder
         */
        public Builder attachment(Attachment attachment) {
            this.attachment = attachment;
            return this;
        }

        /**
         * Builds the additional document from the values set so far.
         *
         * <p>This checks no cardinalities or business rules.
         *
         * @return the additional document
         */
        public AdditionalDocument build() {
            return new AdditionalDocument(this);
        }
    }
}
