package eu.snaketech.faktur4j.core.model;

import eu.snaketech.faktur4j.core.types.Quantity;
import eu.snaketech.faktur4j.core.types.UnitPrice;

/**
 * The price of the item of an invoice line.
 *
 * <p>Business group BG-29 of EN16931-1. Instances are immutable and thread-safe. They are made with
 * {@link #builder()}.
 */
public final class PriceDetails extends ModelObject {

    private static final String[] NAMES = {
        "netPrice", "discount", "grossPrice", "baseQuantity", "baseQuantityUnitCode"
    };

    private final UnitPrice netPrice;
    private final UnitPrice discount;
    private final UnitPrice grossPrice;
    private final Quantity baseQuantity;
    private final String baseQuantityUnitCode;

    private PriceDetails(Builder builder) {
        this.netPrice = builder.netPrice;
        this.discount = builder.discount;
        this.grossPrice = builder.grossPrice;
        this.baseQuantity = builder.baseQuantity;
        this.baseQuantityUnitCode = builder.baseQuantityUnitCode;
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
        builder.netPrice = netPrice;
        builder.discount = discount;
        builder.grossPrice = grossPrice;
        builder.baseQuantity = baseQuantity;
        builder.baseQuantityUnitCode = baseQuantityUnitCode;
        return builder;
    }

    /**
     * Returns the item net price (BT-146, 1..1).
     *
     * <p>The price after the price discount (BT-147), without VAT.
     *
     * @return the item net price, or {@code null} if it is not set
     */
    public UnitPrice netPrice() {
        return netPrice;
    }

    /**
     * Returns the item price discount (BT-147, 0..1).
     *
     * @return the item price discount, or {@code null} if it is not set
     */
    public UnitPrice discount() {
        return discount;
    }

    /**
     * Returns the item gross price (BT-148, 0..1).
     *
     * @return the item gross price, or {@code null} if it is not set
     */
    public UnitPrice grossPrice() {
        return grossPrice;
    }

    /**
     * Returns the item price base quantity (BT-149, 0..1).
     *
     * <p>The number of units that the price applies to. When it is absent, the price applies to one
     * unit.
     *
     * @return the item price base quantity, or {@code null} if it is not set
     */
    public Quantity baseQuantity() {
        return baseQuantity;
    }

    /**
     * Returns the item price base quantity unit of measure code (BT-150, 0..1).
     *
     * @return the item price base quantity unit of measure code, or {@code null} if it is not set
     */
    public String baseQuantityUnitCode() {
        return baseQuantityUnitCode;
    }

    @Override
    Object[] values() {
        return new Object[] {netPrice, discount, grossPrice, baseQuantity, baseQuantityUnitCode};
    }

    @Override
    String[] names() {
        return NAMES;
    }

    /**
     * A builder for {@link PriceDetails}.
     *
     * <p>Every setter replaces the value set before. Passing {@code null} removes a value. A
     * builder is not thread-safe and can build any number of objects.
     */
    public static final class Builder {

        private UnitPrice netPrice;
        private UnitPrice discount;
        private UnitPrice grossPrice;
        private Quantity baseQuantity;
        private String baseQuantityUnitCode;

        private Builder() {
        }

        /**
         * Sets the item net price (BT-146, 1..1).
         *
         * <p>The price after the price discount (BT-147), without VAT.
         *
         * @param netPrice the item net price, or {@code null} to remove it
         * @return this builder
         */
        public Builder netPrice(UnitPrice netPrice) {
            this.netPrice = netPrice;
            return this;
        }

        /**
         * Sets the item price discount (BT-147, 0..1).
         *
         * @param discount the item price discount, or {@code null} to remove it
         * @return this builder
         */
        public Builder discount(UnitPrice discount) {
            this.discount = discount;
            return this;
        }

        /**
         * Sets the item gross price (BT-148, 0..1).
         *
         * @param grossPrice the item gross price, or {@code null} to remove it
         * @return this builder
         */
        public Builder grossPrice(UnitPrice grossPrice) {
            this.grossPrice = grossPrice;
            return this;
        }

        /**
         * Sets the item price base quantity (BT-149, 0..1).
         *
         * <p>The number of units that the price applies to. When it is absent, the price applies to
         * one unit.
         *
         * @param baseQuantity the item price base quantity, or {@code null} to remove it
         * @return this builder
         */
        public Builder baseQuantity(Quantity baseQuantity) {
            this.baseQuantity = baseQuantity;
            return this;
        }

        /**
         * Sets the item price base quantity unit of measure code (BT-150, 0..1).
         *
         * @param baseQuantityUnitCode the item price base quantity unit of measure code, or
         *     {@code null} to remove it
         * @return this builder
         */
        public Builder baseQuantityUnitCode(String baseQuantityUnitCode) {
            this.baseQuantityUnitCode = baseQuantityUnitCode;
            return this;
        }

        /**
         * Builds the price details from the values set so far.
         *
         * <p>This checks no cardinalities or business rules.
         *
         * @return the price details
         */
        public PriceDetails build() {
            return new PriceDetails(this);
        }
    }
}
