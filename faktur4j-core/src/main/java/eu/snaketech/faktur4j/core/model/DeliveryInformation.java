package eu.snaketech.faktur4j.core.model;

import java.time.LocalDate;

/**
 * Where and when the goods or services were delivered, and the invoicing period.
 *
 * <p>Business group BG-13 of EN16931-1. Instances are immutable and thread-safe. They are made with
 * {@link #builder()}.
 */
public final class DeliveryInformation extends ModelObject {

    private static final String[] NAMES = {
        "deliverToPartyName", "deliverToLocationIdentifier", "actualDeliveryDate",
        "invoicingPeriod", "deliverToAddress"
    };

    private final String deliverToPartyName;
    private final Identifier deliverToLocationIdentifier;
    private final LocalDate actualDeliveryDate;
    private final Period invoicingPeriod;
    private final PostalAddress deliverToAddress;

    private DeliveryInformation(Builder builder) {
        this.deliverToPartyName = builder.deliverToPartyName;
        this.deliverToLocationIdentifier = builder.deliverToLocationIdentifier;
        this.actualDeliveryDate = builder.actualDeliveryDate;
        this.invoicingPeriod = builder.invoicingPeriod;
        this.deliverToAddress = builder.deliverToAddress;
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
        builder.deliverToPartyName = deliverToPartyName;
        builder.deliverToLocationIdentifier = deliverToLocationIdentifier;
        builder.actualDeliveryDate = actualDeliveryDate;
        builder.invoicingPeriod = invoicingPeriod;
        builder.deliverToAddress = deliverToAddress;
        return builder;
    }

    /**
     * Returns the deliver to party name (BT-70, 0..1).
     *
     * @return the deliver to party name, or {@code null} if it is not set
     */
    public String deliverToPartyName() {
        return deliverToPartyName;
    }

    /**
     * Returns the deliver to location identifier (BT-71, 0..1).
     *
     * <p>Its scheme identifier (BT-71-1) is a code from
     * {@link eu.snaketech.faktur4j.core.codes.CodeLists#ICD}.
     *
     * @return the deliver to location identifier, or {@code null} if it is not set
     */
    public Identifier deliverToLocationIdentifier() {
        return deliverToLocationIdentifier;
    }

    /**
     * Returns the actual delivery date (BT-72, 0..1).
     *
     * @return the actual delivery date, or {@code null} if it is not set
     */
    public LocalDate actualDeliveryDate() {
        return actualDeliveryDate;
    }

    /**
     * Returns the invoicing period (BG-14, 0..1).
     *
     * @return the invoicing period, or {@code null} if it is not set
     */
    public Period invoicingPeriod() {
        return invoicingPeriod;
    }

    /**
     * Returns the deliver to address (BG-15, 0..1).
     *
     * @return the deliver to address, or {@code null} if it is not set
     */
    public PostalAddress deliverToAddress() {
        return deliverToAddress;
    }

    @Override
    Object[] values() {
        return new Object[] {
            deliverToPartyName, deliverToLocationIdentifier, actualDeliveryDate, invoicingPeriod,
            deliverToAddress
        };
    }

    @Override
    String[] names() {
        return NAMES;
    }

    /**
     * A builder for {@link DeliveryInformation}.
     *
     * <p>Every setter replaces the value set before. Passing {@code null} removes a value. A
     * builder is not thread-safe and can build any number of objects.
     */
    public static final class Builder {

        private String deliverToPartyName;
        private Identifier deliverToLocationIdentifier;
        private LocalDate actualDeliveryDate;
        private Period invoicingPeriod;
        private PostalAddress deliverToAddress;

        private Builder() {
        }

        /**
         * Sets the deliver to party name (BT-70, 0..1).
         *
         * @param deliverToPartyName the deliver to party name, or {@code null} to remove it
         * @return this builder
         */
        public Builder deliverToPartyName(String deliverToPartyName) {
            this.deliverToPartyName = deliverToPartyName;
            return this;
        }

        /**
         * Sets the deliver to location identifier (BT-71, 0..1).
         *
         * <p>Its scheme identifier (BT-71-1) is a code from
         * {@link eu.snaketech.faktur4j.core.codes.CodeLists#ICD}.
         *
         * @param deliverToLocationIdentifier the deliver to location identifier, or {@code null} to
         *     remove it
         * @return this builder
         */
        public Builder deliverToLocationIdentifier(Identifier deliverToLocationIdentifier) {
            this.deliverToLocationIdentifier = deliverToLocationIdentifier;
            return this;
        }

        /**
         * Sets the actual delivery date (BT-72, 0..1).
         *
         * @param actualDeliveryDate the actual delivery date, or {@code null} to remove it
         * @return this builder
         */
        public Builder actualDeliveryDate(LocalDate actualDeliveryDate) {
            this.actualDeliveryDate = actualDeliveryDate;
            return this;
        }

        /**
         * Sets the invoicing period (BG-14, 0..1).
         *
         * @param invoicingPeriod the invoicing period, or {@code null} to remove it
         * @return this builder
         */
        public Builder invoicingPeriod(Period invoicingPeriod) {
            this.invoicingPeriod = invoicingPeriod;
            return this;
        }

        /**
         * Sets the deliver to address (BG-15, 0..1).
         *
         * @param deliverToAddress the deliver to address, or {@code null} to remove it
         * @return this builder
         */
        public Builder deliverToAddress(PostalAddress deliverToAddress) {
            this.deliverToAddress = deliverToAddress;
            return this;
        }

        /**
         * Builds the delivery information from the values set so far.
         *
         * <p>This checks no cardinalities or business rules.
         *
         * @return the delivery information
         */
        public DeliveryInformation build() {
            return new DeliveryInformation(this);
        }
    }
}
