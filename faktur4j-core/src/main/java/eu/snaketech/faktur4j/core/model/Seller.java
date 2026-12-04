package eu.snaketech.faktur4j.core.model;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Objects;

/**
 * The seller: the party that supplies the goods or services.
 *
 * <p>Business group BG-4 of EN16931-1. Instances are immutable and thread-safe. They are made with
 * {@link #builder()}.
 */
public final class Seller extends ModelObject {

    private static final String[] NAMES = {
        "name", "tradingName", "identifiers", "legalRegistrationIdentifier", "vatIdentifier",
        "taxRegistrationIdentifier", "additionalLegalInformation", "electronicAddress",
        "postalAddress", "contact"
    };

    private final String name;
    private final String tradingName;
    private final List<Identifier> identifiers;
    private final Identifier legalRegistrationIdentifier;
    private final String vatIdentifier;
    private final String taxRegistrationIdentifier;
    private final String additionalLegalInformation;
    private final ElectronicAddress electronicAddress;
    private final PostalAddress postalAddress;
    private final Contact contact;

    private Seller(Builder builder) {
        this.name = builder.name;
        this.tradingName = builder.tradingName;
        this.identifiers = copy(builder.identifiers);
        this.legalRegistrationIdentifier = builder.legalRegistrationIdentifier;
        this.vatIdentifier = builder.vatIdentifier;
        this.taxRegistrationIdentifier = builder.taxRegistrationIdentifier;
        this.additionalLegalInformation = builder.additionalLegalInformation;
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
        builder.identifiers.addAll(identifiers);
        builder.legalRegistrationIdentifier = legalRegistrationIdentifier;
        builder.vatIdentifier = vatIdentifier;
        builder.taxRegistrationIdentifier = taxRegistrationIdentifier;
        builder.additionalLegalInformation = additionalLegalInformation;
        builder.electronicAddress = electronicAddress;
        builder.postalAddress = postalAddress;
        builder.contact = contact;
        return builder;
    }

    /**
     * Returns the seller name (BT-27, 1..1).
     *
     * @return the seller name, or {@code null} if it is not set
     */
    public String name() {
        return name;
    }

    /**
     * Returns the seller trading name (BT-28, 0..1).
     *
     * @return the seller trading name, or {@code null} if it is not set
     */
    public String tradingName() {
        return tradingName;
    }

    /**
     * Returns the seller identifiers (BT-29, 0..n).
     *
     * <p>Their scheme identifiers (BT-29-1) are codes from
     * {@link eu.snaketech.faktur4j.core.codes.CodeLists#ICD}.
     *
     * @return the seller identifiers, never {@code null}; the list cannot be modified
     */
    public List<Identifier> identifiers() {
        return identifiers;
    }

    /**
     * Returns the seller legal registration identifier (BT-30, 0..1).
     *
     * <p>Its scheme identifier (BT-30-1) is a code from
     * {@link eu.snaketech.faktur4j.core.codes.CodeLists#ICD}.
     *
     * @return the seller legal registration identifier, or {@code null} if it is not set
     */
    public Identifier legalRegistrationIdentifier() {
        return legalRegistrationIdentifier;
    }

    /**
     * Returns the seller VAT identifier (BT-31, 0..1).
     *
     * <p>The VAT identification number with its country prefix, for example {@code "DE123456789"}.
     *
     * @return the seller VAT identifier, or {@code null} if it is not set
     */
    public String vatIdentifier() {
        return vatIdentifier;
    }

    /**
     * Returns the seller tax registration identifier (BT-32, 0..1).
     *
     * @return the seller tax registration identifier, or {@code null} if it is not set
     */
    public String taxRegistrationIdentifier() {
        return taxRegistrationIdentifier;
    }

    /**
     * Returns the seller additional legal information (BT-33, 0..1).
     *
     * @return the seller additional legal information, or {@code null} if it is not set
     */
    public String additionalLegalInformation() {
        return additionalLegalInformation;
    }

    /**
     * Returns the seller electronic address (BT-34, 0..1).
     *
     * @return the seller electronic address, or {@code null} if it is not set
     */
    public ElectronicAddress electronicAddress() {
        return electronicAddress;
    }

    /**
     * Returns the seller postal address (BG-5, 1..1).
     *
     * @return the seller postal address, or {@code null} if it is not set
     */
    public PostalAddress postalAddress() {
        return postalAddress;
    }

    /**
     * Returns the seller contact (BG-6, 0..1).
     *
     * @return the seller contact, or {@code null} if it is not set
     */
    public Contact contact() {
        return contact;
    }

    @Override
    Object[] values() {
        return new Object[] {
            name, tradingName, identifiers, legalRegistrationIdentifier, vatIdentifier,
            taxRegistrationIdentifier, additionalLegalInformation, electronicAddress, postalAddress,
            contact
        };
    }

    @Override
    String[] names() {
        return NAMES;
    }

    /**
     * A builder for {@link Seller}.
     *
     * <p>Every setter replaces the value set before. Passing {@code null} removes a value. A
     * builder is not thread-safe and can build any number of objects.
     */
    public static final class Builder {

        private String name;
        private String tradingName;
        private final List<Identifier> identifiers = new ArrayList<>();
        private Identifier legalRegistrationIdentifier;
        private String vatIdentifier;
        private String taxRegistrationIdentifier;
        private String additionalLegalInformation;
        private ElectronicAddress electronicAddress;
        private PostalAddress postalAddress;
        private Contact contact;

        private Builder() {
        }

        /**
         * Sets the seller name (BT-27, 1..1).
         *
         * @param name the seller name, or {@code null} to remove it
         * @return this builder
         */
        public Builder name(String name) {
            this.name = name;
            return this;
        }

        /**
         * Sets the seller trading name (BT-28, 0..1).
         *
         * @param tradingName the seller trading name, or {@code null} to remove it
         * @return this builder
         */
        public Builder tradingName(String tradingName) {
            this.tradingName = tradingName;
            return this;
        }

        /**
         * Adds one entry to the seller identifiers (BT-29, 0..n).
         *
         * @param identifier the entry to add
         * @return this builder
         * @throws NullPointerException if the entry is {@code null}
         */
        public Builder addIdentifier(Identifier identifier) {
            identifiers.add(Objects.requireNonNull(identifier,
                    "Seller identifiers must not contain null"));
            return this;
        }

        /**
         * Replaces the seller identifiers (BT-29, 0..n).
         *
         * @param identifiers the new entries, in order; the collection is copied
         * @return this builder
         * @throws NullPointerException if the collection or one of its entries is {@code null}
         */
        public Builder identifiers(Collection<? extends Identifier> identifiers) {
            List<Identifier> entries = new ArrayList<>(identifiers);
            for (Identifier entry : entries) {
                Objects.requireNonNull(entry, "Seller identifiers must not contain null");
            }
            this.identifiers.clear();
            this.identifiers.addAll(entries);
            return this;
        }

        /**
         * Sets the seller legal registration identifier (BT-30, 0..1).
         *
         * <p>Its scheme identifier (BT-30-1) is a code from
         * {@link eu.snaketech.faktur4j.core.codes.CodeLists#ICD}.
         *
         * @param legalRegistrationIdentifier the seller legal registration identifier, or
         *     {@code null} to remove it
         * @return this builder
         */
        public Builder legalRegistrationIdentifier(Identifier legalRegistrationIdentifier) {
            this.legalRegistrationIdentifier = legalRegistrationIdentifier;
            return this;
        }

        /**
         * Sets the seller VAT identifier (BT-31, 0..1).
         *
         * <p>The VAT identification number with its country prefix, for example
         * {@code "DE123456789"}.
         *
         * @param vatIdentifier the seller VAT identifier, or {@code null} to remove it
         * @return this builder
         */
        public Builder vatIdentifier(String vatIdentifier) {
            this.vatIdentifier = vatIdentifier;
            return this;
        }

        /**
         * Sets the seller tax registration identifier (BT-32, 0..1).
         *
         * @param taxRegistrationIdentifier the seller tax registration identifier, or {@code null}
         *     to remove it
         * @return this builder
         */
        public Builder taxRegistrationIdentifier(String taxRegistrationIdentifier) {
            this.taxRegistrationIdentifier = taxRegistrationIdentifier;
            return this;
        }

        /**
         * Sets the seller additional legal information (BT-33, 0..1).
         *
         * @param additionalLegalInformation the seller additional legal information, or
         *     {@code null} to remove it
         * @return this builder
         */
        public Builder additionalLegalInformation(String additionalLegalInformation) {
            this.additionalLegalInformation = additionalLegalInformation;
            return this;
        }

        /**
         * Sets the seller electronic address (BT-34, 0..1).
         *
         * @param electronicAddress the seller electronic address, or {@code null} to remove it
         * @return this builder
         */
        public Builder electronicAddress(ElectronicAddress electronicAddress) {
            this.electronicAddress = electronicAddress;
            return this;
        }

        /**
         * Sets the seller postal address (BG-5, 1..1).
         *
         * @param postalAddress the seller postal address, or {@code null} to remove it
         * @return this builder
         */
        public Builder postalAddress(PostalAddress postalAddress) {
            this.postalAddress = postalAddress;
            return this;
        }

        /**
         * Sets the seller contact (BG-6, 0..1).
         *
         * @param contact the seller contact, or {@code null} to remove it
         * @return this builder
         */
        public Builder contact(Contact contact) {
            this.contact = contact;
            return this;
        }

        /**
         * Builds the seller from the values set so far.
         *
         * <p>This checks no cardinalities or business rules.
         *
         * @return the seller
         */
        public Seller build() {
            return new Seller(this);
        }
    }
}
