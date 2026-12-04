package eu.snaketech.faktur4j.core.model;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Objects;

/**
 * The goods or services invoiced on a line.
 *
 * <p>Business group BG-31 of EN16931-1. Instances are immutable and thread-safe. They are made with
 * {@link #builder()}.
 */
public final class ItemInformation extends ModelObject {

    private static final String[] NAMES = {
        "name", "description", "sellersIdentifier", "buyersIdentifier", "standardIdentifier",
        "classifications", "originCountry", "attributes"
    };

    private final String name;
    private final String description;
    private final String sellersIdentifier;
    private final String buyersIdentifier;
    private final Identifier standardIdentifier;
    private final List<ItemClassification> classifications;
    private final String originCountry;
    private final List<ItemAttribute> attributes;

    private ItemInformation(Builder builder) {
        this.name = builder.name;
        this.description = builder.description;
        this.sellersIdentifier = builder.sellersIdentifier;
        this.buyersIdentifier = builder.buyersIdentifier;
        this.standardIdentifier = builder.standardIdentifier;
        this.classifications = copy(builder.classifications);
        this.originCountry = builder.originCountry;
        this.attributes = copy(builder.attributes);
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
        builder.description = description;
        builder.sellersIdentifier = sellersIdentifier;
        builder.buyersIdentifier = buyersIdentifier;
        builder.standardIdentifier = standardIdentifier;
        builder.classifications.addAll(classifications);
        builder.originCountry = originCountry;
        builder.attributes.addAll(attributes);
        return builder;
    }

    /**
     * Returns the item name (BT-153, 1..1).
     *
     * @return the item name, or {@code null} if it is not set
     */
    public String name() {
        return name;
    }

    /**
     * Returns the item description (BT-154, 0..1).
     *
     * @return the item description, or {@code null} if it is not set
     */
    public String description() {
        return description;
    }

    /**
     * Returns the item seller's identifier (BT-155, 0..1).
     *
     * @return the item seller's identifier, or {@code null} if it is not set
     */
    public String sellersIdentifier() {
        return sellersIdentifier;
    }

    /**
     * Returns the item buyer's identifier (BT-156, 0..1).
     *
     * @return the item buyer's identifier, or {@code null} if it is not set
     */
    public String buyersIdentifier() {
        return buyersIdentifier;
    }

    /**
     * Returns the item standard identifier (BT-157, 0..1).
     *
     * <p>Its scheme identifier (BT-157-1) is a code from
     * {@link eu.snaketech.faktur4j.core.codes.CodeLists#ICD}, for example {@code "0160"} for a
     * GTIN.
     *
     * @return the item standard identifier, or {@code null} if it is not set
     */
    public Identifier standardIdentifier() {
        return standardIdentifier;
    }

    /**
     * Returns the item classification identifiers (BT-158, 0..n).
     *
     * @return the item classification identifiers, never {@code null}; the list cannot be modified
     */
    public List<ItemClassification> classifications() {
        return classifications;
    }

    /**
     * Returns the item country of origin (BT-159, 0..1).
     *
     * <p>A code from {@link eu.snaketech.faktur4j.core.codes.CodeLists#ISO_3166_1}.
     *
     * @return the item country of origin, or {@code null} if it is not set
     */
    public String originCountry() {
        return originCountry;
    }

    /**
     * Returns the item attributes (BG-32, 0..n).
     *
     * @return the item attributes, never {@code null}; the list cannot be modified
     */
    public List<ItemAttribute> attributes() {
        return attributes;
    }

    @Override
    Object[] values() {
        return new Object[] {
            name, description, sellersIdentifier, buyersIdentifier, standardIdentifier,
            classifications, originCountry, attributes
        };
    }

    @Override
    String[] names() {
        return NAMES;
    }

    /**
     * A builder for {@link ItemInformation}.
     *
     * <p>Every setter replaces the value set before. Passing {@code null} removes a value. A
     * builder is not thread-safe and can build any number of objects.
     */
    public static final class Builder {

        private String name;
        private String description;
        private String sellersIdentifier;
        private String buyersIdentifier;
        private Identifier standardIdentifier;
        private final List<ItemClassification> classifications = new ArrayList<>();
        private String originCountry;
        private final List<ItemAttribute> attributes = new ArrayList<>();

        private Builder() {
        }

        /**
         * Sets the item name (BT-153, 1..1).
         *
         * @param name the item name, or {@code null} to remove it
         * @return this builder
         */
        public Builder name(String name) {
            this.name = name;
            return this;
        }

        /**
         * Sets the item description (BT-154, 0..1).
         *
         * @param description the item description, or {@code null} to remove it
         * @return this builder
         */
        public Builder description(String description) {
            this.description = description;
            return this;
        }

        /**
         * Sets the item seller's identifier (BT-155, 0..1).
         *
         * @param sellersIdentifier the item seller's identifier, or {@code null} to remove it
         * @return this builder
         */
        public Builder sellersIdentifier(String sellersIdentifier) {
            this.sellersIdentifier = sellersIdentifier;
            return this;
        }

        /**
         * Sets the item buyer's identifier (BT-156, 0..1).
         *
         * @param buyersIdentifier the item buyer's identifier, or {@code null} to remove it
         * @return this builder
         */
        public Builder buyersIdentifier(String buyersIdentifier) {
            this.buyersIdentifier = buyersIdentifier;
            return this;
        }

        /**
         * Sets the item standard identifier (BT-157, 0..1).
         *
         * <p>Its scheme identifier (BT-157-1) is a code from
         * {@link eu.snaketech.faktur4j.core.codes.CodeLists#ICD}, for example {@code "0160"} for a
         * GTIN.
         *
         * @param standardIdentifier the item standard identifier, or {@code null} to remove it
         * @return this builder
         */
        public Builder standardIdentifier(Identifier standardIdentifier) {
            this.standardIdentifier = standardIdentifier;
            return this;
        }

        /**
         * Adds one entry to the item classification identifiers (BT-158, 0..n).
         *
         * @param classification the entry to add
         * @return this builder
         * @throws NullPointerException if the entry is {@code null}
         */
        public Builder addClassification(ItemClassification classification) {
            classifications.add(Objects.requireNonNull(classification,
                    "Item classification identifiers must not contain null"));
            return this;
        }

        /**
         * Replaces the item classification identifiers (BT-158, 0..n).
         *
         * @param classifications the new entries, in order; the collection is copied
         * @return this builder
         * @throws NullPointerException if the collection or one of its entries is {@code null}
         */
        public Builder classifications(Collection<? extends ItemClassification> classifications) {
            List<ItemClassification> entries = new ArrayList<>(classifications);
            for (ItemClassification entry : entries) {
                Objects.requireNonNull(entry,
                        "Item classification identifiers must not contain null");
            }
            this.classifications.clear();
            this.classifications.addAll(entries);
            return this;
        }

        /**
         * Sets the item country of origin (BT-159, 0..1).
         *
         * <p>A code from {@link eu.snaketech.faktur4j.core.codes.CodeLists#ISO_3166_1}.
         *
         * @param originCountry the item country of origin, or {@code null} to remove it
         * @return this builder
         */
        public Builder originCountry(String originCountry) {
            this.originCountry = originCountry;
            return this;
        }

        /**
         * Adds one entry to the item attributes (BG-32, 0..n).
         *
         * @param attribute the entry to add
         * @return this builder
         * @throws NullPointerException if the entry is {@code null}
         */
        public Builder addAttribute(ItemAttribute attribute) {
            attributes.add(Objects.requireNonNull(attribute,
                    "Item attributes must not contain null"));
            return this;
        }

        /**
         * Replaces the item attributes (BG-32, 0..n).
         *
         * @param attributes the new entries, in order; the collection is copied
         * @return this builder
         * @throws NullPointerException if the collection or one of its entries is {@code null}
         */
        public Builder attributes(Collection<? extends ItemAttribute> attributes) {
            List<ItemAttribute> entries = new ArrayList<>(attributes);
            for (ItemAttribute entry : entries) {
                Objects.requireNonNull(entry, "Item attributes must not contain null");
            }
            this.attributes.clear();
            this.attributes.addAll(entries);
            return this;
        }

        /**
         * Builds the item information from the values set so far.
         *
         * <p>This checks no cardinalities or business rules.
         *
         * @return the item information
         */
        public ItemInformation build() {
            return new ItemInformation(this);
        }
    }
}
