package eu.snaketech.faktur4j.core.model;

import eu.snaketech.faktur4j.core.types.CurrencyCode;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Objects;

/**
 * An invoice or credit note as defined by the EN16931 semantic data model.
 *
 * <p>This is the root of the model. It holds the document-level business terms and the business
 * groups below them. Each accessor names the business term (BT) or business group (BG) of EN16931-1
 * that it carries, and its cardinality in the core invoice model.
 *
 * <p>Building an invoice does not check the cardinalities or business rules of the standard, so an
 * incomplete or invalid invoice, for example one read from a file, can still be represented. The
 * business rules are checked separately.
 *
 * <p>Instances are immutable and thread-safe. They are made with {@link #builder()}.
 */
public final class Invoice extends ModelObject {

    private static final String[] NAMES = {
        "number", "issueDate", "typeCode", "currency", "vatAccountingCurrency", "vatPointDate",
        "vatPointDateCode", "paymentDueDate", "buyerReference", "projectReference",
        "contractReference", "purchaseOrderReference", "salesOrderReference",
        "receivingAdviceReference", "despatchAdviceReference", "tenderOrLotReference",
        "invoicedObjectIdentifier", "buyerAccountingReference", "paymentTerms", "notes",
        "processControl", "precedingInvoices", "seller", "buyer", "payee",
        "sellerTaxRepresentative", "delivery", "paymentInstructions", "allowances", "charges",
        "logisticsServiceCharges", "thirdPartyPayments", "totals", "vatBreakdowns", "additionalDocuments", "lines"
    };

    private final String number;
    private final LocalDate issueDate;
    private final String typeCode;
    private final CurrencyCode currency;
    private final CurrencyCode vatAccountingCurrency;
    private final LocalDate vatPointDate;
    private final VatPointDateCode vatPointDateCode;
    private final LocalDate paymentDueDate;
    private final String buyerReference;
    private final String projectReference;
    private final String contractReference;
    private final String purchaseOrderReference;
    private final String salesOrderReference;
    private final String receivingAdviceReference;
    private final String despatchAdviceReference;
    private final String tenderOrLotReference;
    private final Identifier invoicedObjectIdentifier;
    private final String buyerAccountingReference;
    private final String paymentTerms;
    private final List<InvoiceNote> notes;
    private final ProcessControl processControl;
    private final List<PrecedingInvoiceReference> precedingInvoices;
    private final Seller seller;
    private final Buyer buyer;
    private final Payee payee;
    private final SellerTaxRepresentative sellerTaxRepresentative;
    private final DeliveryInformation delivery;
    private final PaymentInstructions paymentInstructions;
    private final List<DocumentAllowanceCharge> allowances;
    private final List<DocumentAllowanceCharge> charges;
    private final List<LogisticsServiceCharge> logisticsServiceCharges;
    private final List<ThirdPartyPayment> thirdPartyPayments;
    private final DocumentTotals totals;
    private final List<VatBreakdown> vatBreakdowns;
    private final List<AdditionalDocument> additionalDocuments;
    private final List<InvoiceLine> lines;

    private Invoice(Builder builder) {
        this.number = builder.number;
        this.issueDate = builder.issueDate;
        this.typeCode = builder.typeCode;
        this.currency = builder.currency;
        this.vatAccountingCurrency = builder.vatAccountingCurrency;
        this.vatPointDate = builder.vatPointDate;
        this.vatPointDateCode = builder.vatPointDateCode;
        this.paymentDueDate = builder.paymentDueDate;
        this.buyerReference = builder.buyerReference;
        this.projectReference = builder.projectReference;
        this.contractReference = builder.contractReference;
        this.purchaseOrderReference = builder.purchaseOrderReference;
        this.salesOrderReference = builder.salesOrderReference;
        this.receivingAdviceReference = builder.receivingAdviceReference;
        this.despatchAdviceReference = builder.despatchAdviceReference;
        this.tenderOrLotReference = builder.tenderOrLotReference;
        this.invoicedObjectIdentifier = builder.invoicedObjectIdentifier;
        this.buyerAccountingReference = builder.buyerAccountingReference;
        this.paymentTerms = builder.paymentTerms;
        this.notes = copy(builder.notes);
        this.processControl = builder.processControl;
        this.precedingInvoices = copy(builder.precedingInvoices);
        this.seller = builder.seller;
        this.buyer = builder.buyer;
        this.payee = builder.payee;
        this.sellerTaxRepresentative = builder.sellerTaxRepresentative;
        this.delivery = builder.delivery;
        this.paymentInstructions = builder.paymentInstructions;
        this.allowances = copy(builder.allowances);
        this.charges = copy(builder.charges);
        this.logisticsServiceCharges = copy(builder.logisticsServiceCharges);
        this.thirdPartyPayments = copy(builder.thirdPartyPayments);
        this.totals = builder.totals;
        this.vatBreakdowns = copy(builder.vatBreakdowns);
        this.additionalDocuments = copy(builder.additionalDocuments);
        this.lines = copy(builder.lines);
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
        builder.number = number;
        builder.issueDate = issueDate;
        builder.typeCode = typeCode;
        builder.currency = currency;
        builder.vatAccountingCurrency = vatAccountingCurrency;
        builder.vatPointDate = vatPointDate;
        builder.vatPointDateCode = vatPointDateCode;
        builder.paymentDueDate = paymentDueDate;
        builder.buyerReference = buyerReference;
        builder.projectReference = projectReference;
        builder.contractReference = contractReference;
        builder.purchaseOrderReference = purchaseOrderReference;
        builder.salesOrderReference = salesOrderReference;
        builder.receivingAdviceReference = receivingAdviceReference;
        builder.despatchAdviceReference = despatchAdviceReference;
        builder.tenderOrLotReference = tenderOrLotReference;
        builder.invoicedObjectIdentifier = invoicedObjectIdentifier;
        builder.buyerAccountingReference = buyerAccountingReference;
        builder.paymentTerms = paymentTerms;
        builder.notes.addAll(notes);
        builder.processControl = processControl;
        builder.precedingInvoices.addAll(precedingInvoices);
        builder.seller = seller;
        builder.buyer = buyer;
        builder.payee = payee;
        builder.sellerTaxRepresentative = sellerTaxRepresentative;
        builder.delivery = delivery;
        builder.paymentInstructions = paymentInstructions;
        builder.allowances.addAll(allowances);
        builder.charges.addAll(charges);
        builder.logisticsServiceCharges.addAll(logisticsServiceCharges);
        builder.thirdPartyPayments.addAll(thirdPartyPayments);
        builder.totals = totals;
        builder.vatBreakdowns.addAll(vatBreakdowns);
        builder.additionalDocuments.addAll(additionalDocuments);
        builder.lines.addAll(lines);
        return builder;
    }

    /**
     * Returns the invoice number (BT-1, 1..1).
     *
     * <p>A unique identification of the invoice.
     *
     * @return the invoice number, or {@code null} if it is not set
     */
    public String number() {
        return number;
    }

    /**
     * Returns the invoice issue date (BT-2, 1..1).
     *
     * @return the invoice issue date, or {@code null} if it is not set
     */
    public LocalDate issueDate() {
        return issueDate;
    }

    /**
     * Returns the invoice type code (BT-3, 1..1).
     *
     * <p>A code from {@link eu.snaketech.faktur4j.core.codes.CodeLists#UNTDID_1001}, for example
     * {@code "380"} for a commercial invoice or {@code "381"} for a credit note.
     *
     * @return the invoice type code, or {@code null} if it is not set
     */
    public String typeCode() {
        return typeCode;
    }

    /**
     * Returns the invoice currency code (BT-5, 1..1).
     *
     * <p>The currency of all amounts of the invoice, except the total VAT amount in accounting
     * currency (BT-111).
     *
     * @return the invoice currency code, or {@code null} if it is not set
     */
    public CurrencyCode currency() {
        return currency;
    }

    /**
     * Returns the VAT accounting currency code (BT-6, 0..1).
     *
     * @return the VAT accounting currency code, or {@code null} if it is not set
     */
    public CurrencyCode vatAccountingCurrency() {
        return vatAccountingCurrency;
    }

    /**
     * Returns the value added tax point date (BT-7, 0..1).
     *
     * <p>The date when the VAT becomes accountable, if it is known and differs from the issue date.
     *
     * @return the value added tax point date, or {@code null} if it is not set
     */
    public LocalDate vatPointDate() {
        return vatPointDate;
    }

    /**
     * Returns the value added tax point date code (BT-8, 0..1).
     *
     * @return the value added tax point date code, or {@code null} if it is not set
     */
    public VatPointDateCode vatPointDateCode() {
        return vatPointDateCode;
    }

    /**
     * Returns the payment due date (BT-9, 0..1).
     *
     * @return the payment due date, or {@code null} if it is not set
     */
    public LocalDate paymentDueDate() {
        return paymentDueDate;
    }

    /**
     * Returns the buyer reference (BT-10, 0..1).
     *
     * <p>An identifier assigned by the buyer for internal routing, such as the Leitweg-ID of
     * XRechnung.
     *
     * @return the buyer reference, or {@code null} if it is not set
     */
    public String buyerReference() {
        return buyerReference;
    }

    /**
     * Returns the project reference (BT-11, 0..1).
     *
     * @return the project reference, or {@code null} if it is not set
     */
    public String projectReference() {
        return projectReference;
    }

    /**
     * Returns the contract reference (BT-12, 0..1).
     *
     * @return the contract reference, or {@code null} if it is not set
     */
    public String contractReference() {
        return contractReference;
    }

    /**
     * Returns the purchase order reference (BT-13, 0..1).
     *
     * @return the purchase order reference, or {@code null} if it is not set
     */
    public String purchaseOrderReference() {
        return purchaseOrderReference;
    }

    /**
     * Returns the sales order reference (BT-14, 0..1).
     *
     * @return the sales order reference, or {@code null} if it is not set
     */
    public String salesOrderReference() {
        return salesOrderReference;
    }

    /**
     * Returns the receiving advice reference (BT-15, 0..1).
     *
     * @return the receiving advice reference, or {@code null} if it is not set
     */
    public String receivingAdviceReference() {
        return receivingAdviceReference;
    }

    /**
     * Returns the despatch advice reference (BT-16, 0..1).
     *
     * @return the despatch advice reference, or {@code null} if it is not set
     */
    public String despatchAdviceReference() {
        return despatchAdviceReference;
    }

    /**
     * Returns the tender or lot reference (BT-17, 0..1).
     *
     * @return the tender or lot reference, or {@code null} if it is not set
     */
    public String tenderOrLotReference() {
        return tenderOrLotReference;
    }

    /**
     * Returns the invoiced object identifier (BT-18, 0..1).
     *
     * <p>Its scheme identifier (BT-18-1) is a code from
     * {@link eu.snaketech.faktur4j.core.codes.CodeLists#UNTDID_1153}.
     *
     * @return the invoiced object identifier, or {@code null} if it is not set
     */
    public Identifier invoicedObjectIdentifier() {
        return invoicedObjectIdentifier;
    }

    /**
     * Returns the buyer accounting reference (BT-19, 0..1).
     *
     * @return the buyer accounting reference, or {@code null} if it is not set
     */
    public String buyerAccountingReference() {
        return buyerAccountingReference;
    }

    /**
     * Returns the payment terms (BT-20, 0..1).
     *
     * <p>A textual description of the payment terms.
     *
     * @return the payment terms, or {@code null} if it is not set
     */
    public String paymentTerms() {
        return paymentTerms;
    }

    /**
     * Returns the invoice notes (BG-1, 0..n).
     *
     * @return the invoice notes, never {@code null}; the list cannot be modified
     */
    public List<InvoiceNote> notes() {
        return notes;
    }

    /**
     * Returns the process control (BG-2, 1..1).
     *
     * @return the process control, or {@code null} if it is not set
     */
    public ProcessControl processControl() {
        return processControl;
    }

    /**
     * Returns the preceding invoice references (BG-3, 0..n).
     *
     * @return the preceding invoice references, never {@code null}; the list cannot be modified
     */
    public List<PrecedingInvoiceReference> precedingInvoices() {
        return precedingInvoices;
    }

    /**
     * Returns the seller (BG-4, 1..1).
     *
     * @return the seller, or {@code null} if it is not set
     */
    public Seller seller() {
        return seller;
    }

    /**
     * Returns the buyer (BG-7, 1..1).
     *
     * @return the buyer, or {@code null} if it is not set
     */
    public Buyer buyer() {
        return buyer;
    }

    /**
     * Returns the payee (BG-10, 0..1).
     *
     * <p>Only needed if the payee is not the seller.
     *
     * @return the payee, or {@code null} if it is not set
     */
    public Payee payee() {
        return payee;
    }

    /**
     * Returns the seller tax representative party (BG-11, 0..1).
     *
     * @return the seller tax representative party, or {@code null} if it is not set
     */
    public SellerTaxRepresentative sellerTaxRepresentative() {
        return sellerTaxRepresentative;
    }

    /**
     * Returns the delivery information (BG-13, 0..1).
     *
     * @return the delivery information, or {@code null} if it is not set
     */
    public DeliveryInformation delivery() {
        return delivery;
    }

    /**
     * Returns the payment instructions (BG-16, 0..1).
     *
     * @return the payment instructions, or {@code null} if it is not set
     */
    public PaymentInstructions paymentInstructions() {
        return paymentInstructions;
    }

    /**
     * Returns the document level allowances (BG-20, 0..n).
     *
     * @return the document level allowances, never {@code null}; the list cannot be modified
     */
    public List<DocumentAllowanceCharge> allowances() {
        return allowances;
    }

    /**
     * Returns the document level charges (BG-21, 0..n).
     *
     * @return the document level charges, never {@code null}; the list cannot be modified
     */
    public List<DocumentAllowanceCharge> charges() {
        return charges;
    }

    /**
     * Returns the logistics service charges (BT-X-271 to BT-X-274, 0..n), a term of the profile
     * EXTENDED of Factur-X and ZUGFeRD. They count like document level charges.
     *
     * @return the logistics service charges, never {@code null}; the list cannot be modified
     */
    public List<LogisticsServiceCharge> logisticsServiceCharges() {
        return logisticsServiceCharges;
    }

    /**
     * Returns the third party payments (BG-DEX-09, 0..n), a group of the XRechnung extension. Their
     * amounts are added to the amount due for payment (BR-DEX-09).
     *
     * @return the third party payments, never {@code null}; the list cannot be modified
     */
    public List<ThirdPartyPayment> thirdPartyPayments() {
        return thirdPartyPayments;
    }

    /**
     * Returns the document totals (BG-22, 1..1).
     *
     * @return the document totals, or {@code null} if it is not set
     */
    public DocumentTotals totals() {
        return totals;
    }

    /**
     * Returns the VAT breakdown (BG-23, 1..n).
     *
     * <p>One entry per combination of VAT category and rate.
     *
     * @return the VAT breakdown, never {@code null}; the list cannot be modified
     */
    public List<VatBreakdown> vatBreakdowns() {
        return vatBreakdowns;
    }

    /**
     * Returns the additional supporting documents (BG-24, 0..n).
     *
     * @return the additional supporting documents, never {@code null}; the list cannot be modified
     */
    public List<AdditionalDocument> additionalDocuments() {
        return additionalDocuments;
    }

    /**
     * Returns the invoice lines (BG-25, 1..n).
     *
     * @return the invoice lines, never {@code null}; the list cannot be modified
     */
    public List<InvoiceLine> lines() {
        return lines;
    }

    @Override
    Object[] values() {
        return new Object[] {
            number, issueDate, typeCode, currency, vatAccountingCurrency, vatPointDate,
            vatPointDateCode, paymentDueDate, buyerReference, projectReference, contractReference,
            purchaseOrderReference, salesOrderReference, receivingAdviceReference,
            despatchAdviceReference, tenderOrLotReference, invoicedObjectIdentifier,
            buyerAccountingReference, paymentTerms, notes, processControl, precedingInvoices,
            seller, buyer, payee, sellerTaxRepresentative, delivery, paymentInstructions,
            allowances, charges, logisticsServiceCharges, thirdPartyPayments, totals, vatBreakdowns,
            additionalDocuments, lines
        };
    }

    @Override
    String[] names() {
        return NAMES;
    }

    /**
     * A builder for {@link Invoice}.
     *
     * <p>Every setter replaces the value set before. Passing {@code null} removes a value. A
     * builder is not thread-safe and can build any number of objects.
     */
    public static final class Builder {

        private String number;
        private LocalDate issueDate;
        private String typeCode;
        private CurrencyCode currency;
        private CurrencyCode vatAccountingCurrency;
        private LocalDate vatPointDate;
        private VatPointDateCode vatPointDateCode;
        private LocalDate paymentDueDate;
        private String buyerReference;
        private String projectReference;
        private String contractReference;
        private String purchaseOrderReference;
        private String salesOrderReference;
        private String receivingAdviceReference;
        private String despatchAdviceReference;
        private String tenderOrLotReference;
        private Identifier invoicedObjectIdentifier;
        private String buyerAccountingReference;
        private String paymentTerms;
        private final List<InvoiceNote> notes = new ArrayList<>();
        private ProcessControl processControl;
        private final List<PrecedingInvoiceReference> precedingInvoices = new ArrayList<>();
        private Seller seller;
        private Buyer buyer;
        private Payee payee;
        private SellerTaxRepresentative sellerTaxRepresentative;
        private DeliveryInformation delivery;
        private PaymentInstructions paymentInstructions;
        private final List<DocumentAllowanceCharge> allowances = new ArrayList<>();
        private final List<DocumentAllowanceCharge> charges = new ArrayList<>();
        private final List<LogisticsServiceCharge> logisticsServiceCharges = new ArrayList<>();
        private final List<ThirdPartyPayment> thirdPartyPayments = new ArrayList<>();
        private DocumentTotals totals;
        private final List<VatBreakdown> vatBreakdowns = new ArrayList<>();
        private final List<AdditionalDocument> additionalDocuments = new ArrayList<>();
        private final List<InvoiceLine> lines = new ArrayList<>();

        private Builder() {
        }

        /**
         * Sets the invoice number (BT-1, 1..1).
         *
         * <p>A unique identification of the invoice.
         *
         * @param number the invoice number, or {@code null} to remove it
         * @return this builder
         */
        public Builder number(String number) {
            this.number = number;
            return this;
        }

        /**
         * Sets the invoice issue date (BT-2, 1..1).
         *
         * @param issueDate the invoice issue date, or {@code null} to remove it
         * @return this builder
         */
        public Builder issueDate(LocalDate issueDate) {
            this.issueDate = issueDate;
            return this;
        }

        /**
         * Sets the invoice type code (BT-3, 1..1).
         *
         * <p>A code from {@link eu.snaketech.faktur4j.core.codes.CodeLists#UNTDID_1001}, for
         * example {@code "380"} for a commercial invoice or {@code "381"} for a credit note.
         *
         * @param typeCode the invoice type code, or {@code null} to remove it
         * @return this builder
         */
        public Builder typeCode(String typeCode) {
            this.typeCode = typeCode;
            return this;
        }

        /**
         * Sets the invoice currency code (BT-5, 1..1).
         *
         * <p>The currency of all amounts of the invoice, except the total VAT amount in accounting
         * currency (BT-111).
         *
         * @param currency the invoice currency code, or {@code null} to remove it
         * @return this builder
         */
        public Builder currency(CurrencyCode currency) {
            this.currency = currency;
            return this;
        }

        /**
         * Sets the VAT accounting currency code (BT-6, 0..1).
         *
         * @param vatAccountingCurrency the VAT accounting currency code, or {@code null} to remove
         *     it
         * @return this builder
         */
        public Builder vatAccountingCurrency(CurrencyCode vatAccountingCurrency) {
            this.vatAccountingCurrency = vatAccountingCurrency;
            return this;
        }

        /**
         * Sets the value added tax point date (BT-7, 0..1).
         *
         * <p>The date when the VAT becomes accountable, if it is known and differs from the issue
         * date.
         *
         * @param vatPointDate the value added tax point date, or {@code null} to remove it
         * @return this builder
         */
        public Builder vatPointDate(LocalDate vatPointDate) {
            this.vatPointDate = vatPointDate;
            return this;
        }

        /**
         * Sets the value added tax point date code (BT-8, 0..1).
         *
         * @param vatPointDateCode the value added tax point date code, or {@code null} to remove it
         * @return this builder
         */
        public Builder vatPointDateCode(VatPointDateCode vatPointDateCode) {
            this.vatPointDateCode = vatPointDateCode;
            return this;
        }

        /**
         * Sets the payment due date (BT-9, 0..1).
         *
         * @param paymentDueDate the payment due date, or {@code null} to remove it
         * @return this builder
         */
        public Builder paymentDueDate(LocalDate paymentDueDate) {
            this.paymentDueDate = paymentDueDate;
            return this;
        }

        /**
         * Sets the buyer reference (BT-10, 0..1).
         *
         * <p>An identifier assigned by the buyer for internal routing, such as the Leitweg-ID of
         * XRechnung.
         *
         * @param buyerReference the buyer reference, or {@code null} to remove it
         * @return this builder
         */
        public Builder buyerReference(String buyerReference) {
            this.buyerReference = buyerReference;
            return this;
        }

        /**
         * Sets the project reference (BT-11, 0..1).
         *
         * @param projectReference the project reference, or {@code null} to remove it
         * @return this builder
         */
        public Builder projectReference(String projectReference) {
            this.projectReference = projectReference;
            return this;
        }

        /**
         * Sets the contract reference (BT-12, 0..1).
         *
         * @param contractReference the contract reference, or {@code null} to remove it
         * @return this builder
         */
        public Builder contractReference(String contractReference) {
            this.contractReference = contractReference;
            return this;
        }

        /**
         * Sets the purchase order reference (BT-13, 0..1).
         *
         * @param purchaseOrderReference the purchase order reference, or {@code null} to remove it
         * @return this builder
         */
        public Builder purchaseOrderReference(String purchaseOrderReference) {
            this.purchaseOrderReference = purchaseOrderReference;
            return this;
        }

        /**
         * Sets the sales order reference (BT-14, 0..1).
         *
         * @param salesOrderReference the sales order reference, or {@code null} to remove it
         * @return this builder
         */
        public Builder salesOrderReference(String salesOrderReference) {
            this.salesOrderReference = salesOrderReference;
            return this;
        }

        /**
         * Sets the receiving advice reference (BT-15, 0..1).
         *
         * @param receivingAdviceReference the receiving advice reference, or {@code null} to remove
         *     it
         * @return this builder
         */
        public Builder receivingAdviceReference(String receivingAdviceReference) {
            this.receivingAdviceReference = receivingAdviceReference;
            return this;
        }

        /**
         * Sets the despatch advice reference (BT-16, 0..1).
         *
         * @param despatchAdviceReference the despatch advice reference, or {@code null} to remove
         *     it
         * @return this builder
         */
        public Builder despatchAdviceReference(String despatchAdviceReference) {
            this.despatchAdviceReference = despatchAdviceReference;
            return this;
        }

        /**
         * Sets the tender or lot reference (BT-17, 0..1).
         *
         * @param tenderOrLotReference the tender or lot reference, or {@code null} to remove it
         * @return this builder
         */
        public Builder tenderOrLotReference(String tenderOrLotReference) {
            this.tenderOrLotReference = tenderOrLotReference;
            return this;
        }

        /**
         * Sets the invoiced object identifier (BT-18, 0..1).
         *
         * <p>Its scheme identifier (BT-18-1) is a code from
         * {@link eu.snaketech.faktur4j.core.codes.CodeLists#UNTDID_1153}.
         *
         * @param invoicedObjectIdentifier the invoiced object identifier, or {@code null} to remove
         *     it
         * @return this builder
         */
        public Builder invoicedObjectIdentifier(Identifier invoicedObjectIdentifier) {
            this.invoicedObjectIdentifier = invoicedObjectIdentifier;
            return this;
        }

        /**
         * Sets the buyer accounting reference (BT-19, 0..1).
         *
         * @param buyerAccountingReference the buyer accounting reference, or {@code null} to remove
         *     it
         * @return this builder
         */
        public Builder buyerAccountingReference(String buyerAccountingReference) {
            this.buyerAccountingReference = buyerAccountingReference;
            return this;
        }

        /**
         * Sets the payment terms (BT-20, 0..1).
         *
         * <p>A textual description of the payment terms.
         *
         * @param paymentTerms the payment terms, or {@code null} to remove it
         * @return this builder
         */
        public Builder paymentTerms(String paymentTerms) {
            this.paymentTerms = paymentTerms;
            return this;
        }

        /**
         * Adds one entry to the invoice notes (BG-1, 0..n).
         *
         * @param note the entry to add
         * @return this builder
         * @throws NullPointerException if the entry is {@code null}
         */
        public Builder addNote(InvoiceNote note) {
            notes.add(Objects.requireNonNull(note, "Invoice notes must not contain null"));
            return this;
        }

        /**
         * Replaces the invoice notes (BG-1, 0..n).
         *
         * @param notes the new entries, in order; the collection is copied
         * @return this builder
         * @throws NullPointerException if the collection or one of its entries is {@code null}
         */
        public Builder notes(Collection<? extends InvoiceNote> notes) {
            List<InvoiceNote> entries = new ArrayList<>(notes);
            for (InvoiceNote entry : entries) {
                Objects.requireNonNull(entry, "Invoice notes must not contain null");
            }
            this.notes.clear();
            this.notes.addAll(entries);
            return this;
        }

        /**
         * Sets the process control (BG-2, 1..1).
         *
         * @param processControl the process control, or {@code null} to remove it
         * @return this builder
         */
        public Builder processControl(ProcessControl processControl) {
            this.processControl = processControl;
            return this;
        }

        /**
         * Adds one entry to the preceding invoice references (BG-3, 0..n).
         *
         * @param precedingInvoice the entry to add
         * @return this builder
         * @throws NullPointerException if the entry is {@code null}
         */
        public Builder addPrecedingInvoice(PrecedingInvoiceReference precedingInvoice) {
            precedingInvoices.add(Objects.requireNonNull(precedingInvoice,
                    "Preceding invoice references must not contain null"));
            return this;
        }

        /**
         * Replaces the preceding invoice references (BG-3, 0..n).
         *
         * @param precedingInvoices the new entries, in order; the collection is copied
         * @return this builder
         * @throws NullPointerException if the collection or one of its entries is {@code null}
         */
        public Builder precedingInvoices(
                Collection<? extends PrecedingInvoiceReference> precedingInvoices) {
            List<PrecedingInvoiceReference> entries = new ArrayList<>(precedingInvoices);
            for (PrecedingInvoiceReference entry : entries) {
                Objects.requireNonNull(entry, "Preceding invoice references must not contain null");
            }
            this.precedingInvoices.clear();
            this.precedingInvoices.addAll(entries);
            return this;
        }

        /**
         * Sets the seller (BG-4, 1..1).
         *
         * @param seller the seller, or {@code null} to remove it
         * @return this builder
         */
        public Builder seller(Seller seller) {
            this.seller = seller;
            return this;
        }

        /**
         * Sets the buyer (BG-7, 1..1).
         *
         * @param buyer the buyer, or {@code null} to remove it
         * @return this builder
         */
        public Builder buyer(Buyer buyer) {
            this.buyer = buyer;
            return this;
        }

        /**
         * Sets the payee (BG-10, 0..1).
         *
         * <p>Only needed if the payee is not the seller.
         *
         * @param payee the payee, or {@code null} to remove it
         * @return this builder
         */
        public Builder payee(Payee payee) {
            this.payee = payee;
            return this;
        }

        /**
         * Sets the seller tax representative party (BG-11, 0..1).
         *
         * @param sellerTaxRepresentative the seller tax representative party, or {@code null} to
         *     remove it
         * @return this builder
         */
        public Builder sellerTaxRepresentative(SellerTaxRepresentative sellerTaxRepresentative) {
            this.sellerTaxRepresentative = sellerTaxRepresentative;
            return this;
        }

        /**
         * Sets the delivery information (BG-13, 0..1).
         *
         * @param delivery the delivery information, or {@code null} to remove it
         * @return this builder
         */
        public Builder delivery(DeliveryInformation delivery) {
            this.delivery = delivery;
            return this;
        }

        /**
         * Sets the payment instructions (BG-16, 0..1).
         *
         * @param paymentInstructions the payment instructions, or {@code null} to remove it
         * @return this builder
         */
        public Builder paymentInstructions(PaymentInstructions paymentInstructions) {
            this.paymentInstructions = paymentInstructions;
            return this;
        }

        /**
         * Adds one entry to the document level allowances (BG-20, 0..n).
         *
         * @param allowance the entry to add
         * @return this builder
         * @throws NullPointerException if the entry is {@code null}
         */
        public Builder addAllowance(DocumentAllowanceCharge allowance) {
            allowances.add(Objects.requireNonNull(allowance,
                    "Document level allowances must not contain null"));
            return this;
        }

        /**
         * Replaces the document level allowances (BG-20, 0..n).
         *
         * @param allowances the new entries, in order; the collection is copied
         * @return this builder
         * @throws NullPointerException if the collection or one of its entries is {@code null}
         */
        public Builder allowances(Collection<? extends DocumentAllowanceCharge> allowances) {
            List<DocumentAllowanceCharge> entries = new ArrayList<>(allowances);
            for (DocumentAllowanceCharge entry : entries) {
                Objects.requireNonNull(entry, "Document level allowances must not contain null");
            }
            this.allowances.clear();
            this.allowances.addAll(entries);
            return this;
        }

        /**
         * Adds one entry to the document level charges (BG-21, 0..n).
         *
         * @param charge the entry to add
         * @return this builder
         * @throws NullPointerException if the entry is {@code null}
         */
        public Builder addCharge(DocumentAllowanceCharge charge) {
            charges.add(Objects.requireNonNull(charge,
                    "Document level charges must not contain null"));
            return this;
        }

        /**
         * Replaces the document level charges (BG-21, 0..n).
         *
         * @param charges the new entries, in order; the collection is copied
         * @return this builder
         * @throws NullPointerException if the collection or one of its entries is {@code null}
         */
        public Builder charges(Collection<? extends DocumentAllowanceCharge> charges) {
            List<DocumentAllowanceCharge> entries = new ArrayList<>(charges);
            for (DocumentAllowanceCharge entry : entries) {
                Objects.requireNonNull(entry, "Document level charges must not contain null");
            }
            this.charges.clear();
            this.charges.addAll(entries);
            return this;
        }

        /**
         * Adds a logistics service charge (EXTENDED, BT-X-271 to BT-X-274, 0..n).
         *
         * @param charge the charge to add
         * @return this builder
         * @throws NullPointerException if the charge is {@code null}
         */
        public Builder addLogisticsServiceCharge(LogisticsServiceCharge charge) {
            logisticsServiceCharges.add(Objects.requireNonNull(charge,
                    "Logistics service charges must not contain null"));
            return this;
        }

        /**
         * Replaces the logistics service charges (EXTENDED, BT-X-271 to BT-X-274, 0..n).
         *
         * @param charges the new entries, in order; the collection is copied
         * @return this builder
         * @throws NullPointerException if the collection or one of its entries is {@code null}
         */
        public Builder logisticsServiceCharges(Collection<? extends LogisticsServiceCharge> charges) {
            List<LogisticsServiceCharge> entries = new ArrayList<>(charges);
            for (LogisticsServiceCharge entry : entries) {
                Objects.requireNonNull(entry, "Logistics service charges must not contain null");
            }
            this.logisticsServiceCharges.clear();
            this.logisticsServiceCharges.addAll(entries);
            return this;
        }

        /**
         * Adds a third party payment (XRechnung extension, BG-DEX-09, 0..n).
         *
         * @param payment the payment to add
         * @return this builder
         * @throws NullPointerException if the payment is {@code null}
         */
        public Builder addThirdPartyPayment(ThirdPartyPayment payment) {
            thirdPartyPayments.add(Objects.requireNonNull(payment, "Third party payments must not contain null"));
            return this;
        }

        /**
         * Replaces the third party payments (XRechnung extension, BG-DEX-09, 0..n).
         *
         * @param payments the new entries, in order; the collection is copied
         * @return this builder
         * @throws NullPointerException if the collection or one of its entries is {@code null}
         */
        public Builder thirdPartyPayments(Collection<? extends ThirdPartyPayment> payments) {
            List<ThirdPartyPayment> entries = new ArrayList<>(payments);
            for (ThirdPartyPayment entry : entries) {
                Objects.requireNonNull(entry, "Third party payments must not contain null");
            }
            this.thirdPartyPayments.clear();
            this.thirdPartyPayments.addAll(entries);
            return this;
        }

        /**
         * Sets the document totals (BG-22, 1..1).
         *
         * @param totals the document totals, or {@code null} to remove it
         * @return this builder
         */
        public Builder totals(DocumentTotals totals) {
            this.totals = totals;
            return this;
        }

        /**
         * Adds one entry to the VAT breakdown (BG-23, 1..n).
         *
         * @param vatBreakdown the entry to add
         * @return this builder
         * @throws NullPointerException if the entry is {@code null}
         */
        public Builder addVatBreakdown(VatBreakdown vatBreakdown) {
            vatBreakdowns.add(Objects.requireNonNull(vatBreakdown,
                    "VAT breakdown must not contain null"));
            return this;
        }

        /**
         * Replaces the VAT breakdown (BG-23, 1..n).
         *
         * @param vatBreakdowns the new entries, in order; the collection is copied
         * @return this builder
         * @throws NullPointerException if the collection or one of its entries is {@code null}
         */
        public Builder vatBreakdowns(Collection<? extends VatBreakdown> vatBreakdowns) {
            List<VatBreakdown> entries = new ArrayList<>(vatBreakdowns);
            for (VatBreakdown entry : entries) {
                Objects.requireNonNull(entry, "VAT breakdown must not contain null");
            }
            this.vatBreakdowns.clear();
            this.vatBreakdowns.addAll(entries);
            return this;
        }

        /**
         * Adds one entry to the additional supporting documents (BG-24, 0..n).
         *
         * @param additionalDocument the entry to add
         * @return this builder
         * @throws NullPointerException if the entry is {@code null}
         */
        public Builder addAdditionalDocument(AdditionalDocument additionalDocument) {
            additionalDocuments.add(Objects.requireNonNull(additionalDocument,
                    "Additional supporting documents must not contain null"));
            return this;
        }

        /**
         * Replaces the additional supporting documents (BG-24, 0..n).
         *
         * @param additionalDocuments the new entries, in order; the collection is copied
         * @return this builder
         * @throws NullPointerException if the collection or one of its entries is {@code null}
         */
        public Builder additionalDocuments(
                Collection<? extends AdditionalDocument> additionalDocuments) {
            List<AdditionalDocument> entries = new ArrayList<>(additionalDocuments);
            for (AdditionalDocument entry : entries) {
                Objects.requireNonNull(entry,
                        "Additional supporting documents must not contain null");
            }
            this.additionalDocuments.clear();
            this.additionalDocuments.addAll(entries);
            return this;
        }

        /**
         * Adds one entry to the invoice lines (BG-25, 1..n).
         *
         * @param line the entry to add
         * @return this builder
         * @throws NullPointerException if the entry is {@code null}
         */
        public Builder addLine(InvoiceLine line) {
            lines.add(Objects.requireNonNull(line, "Invoice lines must not contain null"));
            return this;
        }

        /**
         * Replaces the invoice lines (BG-25, 1..n).
         *
         * @param lines the new entries, in order; the collection is copied
         * @return this builder
         * @throws NullPointerException if the collection or one of its entries is {@code null}
         */
        public Builder lines(Collection<? extends InvoiceLine> lines) {
            List<InvoiceLine> entries = new ArrayList<>(lines);
            for (InvoiceLine entry : entries) {
                Objects.requireNonNull(entry, "Invoice lines must not contain null");
            }
            this.lines.clear();
            this.lines.addAll(entries);
            return this;
        }

        /**
         * Builds the invoice from the values set so far.
         *
         * <p>This checks no cardinalities or business rules.
         *
         * @return the invoice
         */
        public Invoice build() {
            return new Invoice(this);
        }
    }
}
