package eu.snaketech.faktur4j.core.model;

import eu.snaketech.faktur4j.core.types.Amount;
import eu.snaketech.faktur4j.core.types.Quantity;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Objects;

/**
 * One line of the invoice.
 *
 * <p>Business group BG-25 of EN16931-1. Instances are immutable and thread-safe. They are made with
 * {@link #builder()}.
 */
public final class InvoiceLine extends ModelObject {

    private static final String[] NAMES = {
        "identifier", "parentIdentifier", "subtype", "note", "noteContentCode", "noteSubjectCode", "objectIdentifier",
        "quantity", "unitCode", "netAmount",
        "orderLineReference", "buyerAccountingReference", "period", "allowances", "charges",
        "price", "vat", "item"
    };

    private final String identifier;
    private final String parentIdentifier;
    private final LineSubtype subtype;
    private final String note;
    private final String noteContentCode;
    private final String noteSubjectCode;
    private final Identifier objectIdentifier;
    private final Quantity quantity;
    private final String unitCode;
    private final Amount netAmount;
    private final String orderLineReference;
    private final String buyerAccountingReference;
    private final Period period;
    private final List<LineAllowanceCharge> allowances;
    private final List<LineAllowanceCharge> charges;
    private final PriceDetails price;
    private final LineVatInformation vat;
    private final ItemInformation item;

    private InvoiceLine(Builder builder) {
        this.identifier = builder.identifier;
        this.parentIdentifier = builder.parentIdentifier;
        this.subtype = builder.subtype;
        this.note = builder.note;
        this.noteContentCode = builder.noteContentCode;
        this.noteSubjectCode = builder.noteSubjectCode;
        this.objectIdentifier = builder.objectIdentifier;
        this.quantity = builder.quantity;
        this.unitCode = builder.unitCode;
        this.netAmount = builder.netAmount;
        this.orderLineReference = builder.orderLineReference;
        this.buyerAccountingReference = builder.buyerAccountingReference;
        this.period = builder.period;
        this.allowances = copy(builder.allowances);
        this.charges = copy(builder.charges);
        this.price = builder.price;
        this.vat = builder.vat;
        this.item = builder.item;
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
        builder.identifier = identifier;
        builder.parentIdentifier = parentIdentifier;
        builder.subtype = subtype;
        builder.note = note;
        builder.noteContentCode = noteContentCode;
        builder.noteSubjectCode = noteSubjectCode;
        builder.objectIdentifier = objectIdentifier;
        builder.quantity = quantity;
        builder.unitCode = unitCode;
        builder.netAmount = netAmount;
        builder.orderLineReference = orderLineReference;
        builder.buyerAccountingReference = buyerAccountingReference;
        builder.period = period;
        builder.allowances.addAll(allowances);
        builder.charges.addAll(charges);
        builder.price = price;
        builder.vat = vat;
        builder.item = item;
        return builder;
    }

    /**
     * Returns the invoice line identifier (BT-126, 1..1).
     *
     * @return the invoice line identifier, or {@code null} if it is not set
     */
    public String identifier() {
        return identifier;
    }

    /**
     * Returns the identifier of the parent line (BT-X-304, 0..1), a term of the profile EXTENDED:
     * the line identifier (BT-126) of the {@link LineSubtype#GROUP} line this line belongs to.
     *
     * @return the parent line identifier, or {@code null} if it is not set
     */
    public String parentIdentifier() {
        return parentIdentifier;
    }

    /**
     * Returns the subtype of the line (BT-X-8, 0..1), a term of the profile EXTENDED. Only lines
     * without a subtype or with {@link LineSubtype#DETAIL} count towards the totals.
     *
     * @return the subtype, or {@code null} if it is not set
     */
    public LineSubtype subtype() {
        return subtype;
    }

    /**
     * Returns the invoice line note (BT-127, 0..1).
     *
     * @return the invoice line note, or {@code null} if it is not set
     */
    public String note() {
        return note;
    }

    /**
     * Returns the coded invoice line note (BT-X-9, 0..1), a business term of the profile EXTENDED of
     * Factur-X and ZUGFeRD: a bilaterally agreed code with the same meaning as the note.
     *
     * <p>The CII writer writes it only for EXTENDED; the UBL writer leaves it out.
     *
     * @return the coded note, or {@code null} if it is not set
     */
    public String noteContentCode() {
        return noteContentCode;
    }

    /**
     * Returns the invoice line note subject code (BT-X-10, 0..1), a business term of the profile
     * EXTENDED: a code of UNTDID 4451. With it, the note or the coded note must be given
     * (BR-FXEXT-02).
     *
     * <p>The CII writer writes it only for EXTENDED; the UBL writer leaves it out.
     *
     * @return the subject code, or {@code null} if it is not set
     */
    public String noteSubjectCode() {
        return noteSubjectCode;
    }

    /**
     * Returns the invoice line object identifier (BT-128, 0..1).
     *
     * <p>Its scheme identifier (BT-128-1) is a code from
     * {@link eu.snaketech.faktur4j.core.codes.CodeLists#UNTDID_1153}.
     *
     * @return the invoice line object identifier, or {@code null} if it is not set
     */
    public Identifier objectIdentifier() {
        return objectIdentifier;
    }

    /**
     * Returns the invoiced quantity (BT-129, 1..1).
     *
     * @return the invoiced quantity, or {@code null} if it is not set
     */
    public Quantity quantity() {
        return quantity;
    }

    /**
     * Returns the invoiced quantity unit of measure code (BT-130, 1..1).
     *
     * <p>A code from {@link eu.snaketech.faktur4j.core.codes.CodeLists#UNECE_REC_20} or
     * {@link eu.snaketech.faktur4j.core.codes.CodeLists#UNECE_REC_21}, for example {@code "C62"}
     * for one piece.
     *
     * @return the invoiced quantity unit of measure code, or {@code null} if it is not set
     */
    public String unitCode() {
        return unitCode;
    }

    /**
     * Returns the invoice line net amount (BT-131, 1..1).
     *
     * @return the invoice line net amount, or {@code null} if it is not set
     */
    public Amount netAmount() {
        return netAmount;
    }

    /**
     * Returns the referenced purchase order line reference (BT-132, 0..1).
     *
     * @return the referenced purchase order line reference, or {@code null} if it is not set
     */
    public String orderLineReference() {
        return orderLineReference;
    }

    /**
     * Returns the invoice line buyer accounting reference (BT-133, 0..1).
     *
     * @return the invoice line buyer accounting reference, or {@code null} if it is not set
     */
    public String buyerAccountingReference() {
        return buyerAccountingReference;
    }

    /**
     * Returns the invoice line period (BG-26, 0..1).
     *
     * @return the invoice line period, or {@code null} if it is not set
     */
    public Period period() {
        return period;
    }

    /**
     * Returns the invoice line allowances (BG-27, 0..n).
     *
     * @return the invoice line allowances, never {@code null}; the list cannot be modified
     */
    public List<LineAllowanceCharge> allowances() {
        return allowances;
    }

    /**
     * Returns the invoice line charges (BG-28, 0..n).
     *
     * @return the invoice line charges, never {@code null}; the list cannot be modified
     */
    public List<LineAllowanceCharge> charges() {
        return charges;
    }

    /**
     * Returns the price details (BG-29, 1..1).
     *
     * @return the price details, or {@code null} if it is not set
     */
    public PriceDetails price() {
        return price;
    }

    /**
     * Returns the line VAT information (BG-30, 1..1).
     *
     * @return the line VAT information, or {@code null} if it is not set
     */
    public LineVatInformation vat() {
        return vat;
    }

    /**
     * Returns the item information (BG-31, 1..1).
     *
     * @return the item information, or {@code null} if it is not set
     */
    public ItemInformation item() {
        return item;
    }

    @Override
    Object[] values() {
        return new Object[] {
            identifier, parentIdentifier, subtype, note, noteContentCode, noteSubjectCode, objectIdentifier, quantity,
            unitCode, netAmount, orderLineReference, buyerAccountingReference, period, allowances, charges, price, vat, item
        };
    }

    @Override
    String[] names() {
        return NAMES;
    }

    /**
     * A builder for {@link InvoiceLine}.
     *
     * <p>Every setter replaces the value set before. Passing {@code null} removes a value. A
     * builder is not thread-safe and can build any number of objects.
     */
    public static final class Builder {

        private String identifier;
        private String parentIdentifier;
        private LineSubtype subtype;
        private String note;
        private String noteContentCode;
        private String noteSubjectCode;
        private Identifier objectIdentifier;
        private Quantity quantity;
        private String unitCode;
        private Amount netAmount;
        private String orderLineReference;
        private String buyerAccountingReference;
        private Period period;
        private final List<LineAllowanceCharge> allowances = new ArrayList<>();
        private final List<LineAllowanceCharge> charges = new ArrayList<>();
        private PriceDetails price;
        private LineVatInformation vat;
        private ItemInformation item;

        private Builder() {
        }

        /**
         * Sets the invoice line identifier (BT-126, 1..1).
         *
         * @param identifier the invoice line identifier, or {@code null} to remove it
         * @return this builder
         */
        public Builder identifier(String identifier) {
            this.identifier = identifier;
            return this;
        }

        /**
         * Sets the identifier of the parent line (BT-X-304, 0..1), a term of the profile EXTENDED.
         *
         * @param parentIdentifier the line identifier of the parent line, or {@code null} to remove it
         * @return this builder
         */
        public Builder parentIdentifier(String parentIdentifier) {
            this.parentIdentifier = parentIdentifier;
            return this;
        }

        /**
         * Sets the subtype of the line (BT-X-8, 0..1), a term of the profile EXTENDED.
         *
         * @param subtype the subtype, or {@code null} to remove it
         * @return this builder
         */
        public Builder subtype(LineSubtype subtype) {
            this.subtype = subtype;
            return this;
        }

        /**
         * Sets the invoice line note (BT-127, 0..1).
         *
         * @param note the invoice line note, or {@code null} to remove it
         * @return this builder
         */
        public Builder note(String note) {
            this.note = note;
            return this;
        }

        /**
         * Sets the coded invoice line note (BT-X-9, 0..1), a business term of the profile EXTENDED.
         *
         * @param noteContentCode the coded note, or {@code null} to remove it
         * @return this builder
         */
        public Builder noteContentCode(String noteContentCode) {
            this.noteContentCode = noteContentCode;
            return this;
        }

        /**
         * Sets the invoice line note subject code (BT-X-10, 0..1), a business term of the profile
         * EXTENDED.
         *
         * @param noteSubjectCode the subject code, a code of UNTDID 4451, or {@code null} to remove it
         * @return this builder
         */
        public Builder noteSubjectCode(String noteSubjectCode) {
            this.noteSubjectCode = noteSubjectCode;
            return this;
        }

        /**
         * Sets the invoice line object identifier (BT-128, 0..1).
         *
         * <p>Its scheme identifier (BT-128-1) is a code from
         * {@link eu.snaketech.faktur4j.core.codes.CodeLists#UNTDID_1153}.
         *
         * @param objectIdentifier the invoice line object identifier, or {@code null} to remove it
         * @return this builder
         */
        public Builder objectIdentifier(Identifier objectIdentifier) {
            this.objectIdentifier = objectIdentifier;
            return this;
        }

        /**
         * Sets the invoiced quantity (BT-129, 1..1).
         *
         * @param quantity the invoiced quantity, or {@code null} to remove it
         * @return this builder
         */
        public Builder quantity(Quantity quantity) {
            this.quantity = quantity;
            return this;
        }

        /**
         * Sets the invoiced quantity unit of measure code (BT-130, 1..1).
         *
         * <p>A code from {@link eu.snaketech.faktur4j.core.codes.CodeLists#UNECE_REC_20} or
         * {@link eu.snaketech.faktur4j.core.codes.CodeLists#UNECE_REC_21}, for example
         * {@code "C62"} for one piece.
         *
         * @param unitCode the invoiced quantity unit of measure code, or {@code null} to remove it
         * @return this builder
         */
        public Builder unitCode(String unitCode) {
            this.unitCode = unitCode;
            return this;
        }

        /**
         * Sets the invoice line net amount (BT-131, 1..1).
         *
         * @param netAmount the invoice line net amount, or {@code null} to remove it
         * @return this builder
         */
        public Builder netAmount(Amount netAmount) {
            this.netAmount = netAmount;
            return this;
        }

        /**
         * Sets the referenced purchase order line reference (BT-132, 0..1).
         *
         * @param orderLineReference the referenced purchase order line reference, or {@code null}
         *     to remove it
         * @return this builder
         */
        public Builder orderLineReference(String orderLineReference) {
            this.orderLineReference = orderLineReference;
            return this;
        }

        /**
         * Sets the invoice line buyer accounting reference (BT-133, 0..1).
         *
         * @param buyerAccountingReference the invoice line buyer accounting reference, or
         *     {@code null} to remove it
         * @return this builder
         */
        public Builder buyerAccountingReference(String buyerAccountingReference) {
            this.buyerAccountingReference = buyerAccountingReference;
            return this;
        }

        /**
         * Sets the invoice line period (BG-26, 0..1).
         *
         * @param period the invoice line period, or {@code null} to remove it
         * @return this builder
         */
        public Builder period(Period period) {
            this.period = period;
            return this;
        }

        /**
         * Adds one entry to the invoice line allowances (BG-27, 0..n).
         *
         * @param allowance the entry to add
         * @return this builder
         * @throws NullPointerException if the entry is {@code null}
         */
        public Builder addAllowance(LineAllowanceCharge allowance) {
            allowances.add(Objects.requireNonNull(allowance,
                    "Invoice line allowances must not contain null"));
            return this;
        }

        /**
         * Replaces the invoice line allowances (BG-27, 0..n).
         *
         * @param allowances the new entries, in order; the collection is copied
         * @return this builder
         * @throws NullPointerException if the collection or one of its entries is {@code null}
         */
        public Builder allowances(Collection<? extends LineAllowanceCharge> allowances) {
            List<LineAllowanceCharge> entries = new ArrayList<>(allowances);
            for (LineAllowanceCharge entry : entries) {
                Objects.requireNonNull(entry, "Invoice line allowances must not contain null");
            }
            this.allowances.clear();
            this.allowances.addAll(entries);
            return this;
        }

        /**
         * Adds one entry to the invoice line charges (BG-28, 0..n).
         *
         * @param charge the entry to add
         * @return this builder
         * @throws NullPointerException if the entry is {@code null}
         */
        public Builder addCharge(LineAllowanceCharge charge) {
            charges.add(Objects.requireNonNull(charge,
                    "Invoice line charges must not contain null"));
            return this;
        }

        /**
         * Replaces the invoice line charges (BG-28, 0..n).
         *
         * @param charges the new entries, in order; the collection is copied
         * @return this builder
         * @throws NullPointerException if the collection or one of its entries is {@code null}
         */
        public Builder charges(Collection<? extends LineAllowanceCharge> charges) {
            List<LineAllowanceCharge> entries = new ArrayList<>(charges);
            for (LineAllowanceCharge entry : entries) {
                Objects.requireNonNull(entry, "Invoice line charges must not contain null");
            }
            this.charges.clear();
            this.charges.addAll(entries);
            return this;
        }

        /**
         * Sets the price details (BG-29, 1..1).
         *
         * @param price the price details, or {@code null} to remove it
         * @return this builder
         */
        public Builder price(PriceDetails price) {
            this.price = price;
            return this;
        }

        /**
         * Sets the line VAT information (BG-30, 1..1).
         *
         * @param vat the line VAT information, or {@code null} to remove it
         * @return this builder
         */
        public Builder vat(LineVatInformation vat) {
            this.vat = vat;
            return this;
        }

        /**
         * Sets the item information (BG-31, 1..1).
         *
         * @param item the item information, or {@code null} to remove it
         * @return this builder
         */
        public Builder item(ItemInformation item) {
            this.item = item;
            return this;
        }

        /**
         * Builds the invoice line from the values set so far.
         *
         * <p>This checks no cardinalities or business rules.
         *
         * @return the invoice line
         */
        public InvoiceLine build() {
            return new InvoiceLine(this);
        }
    }
}
