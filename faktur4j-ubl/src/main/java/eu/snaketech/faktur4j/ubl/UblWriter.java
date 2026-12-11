package eu.snaketech.faktur4j.ubl;

import eu.snaketech.faktur4j.core.io.InvoiceFormatException;
import eu.snaketech.faktur4j.core.io.XmlElement;
import eu.snaketech.faktur4j.core.io.XmlIo;
import eu.snaketech.faktur4j.core.model.AdditionalDocument;
import eu.snaketech.faktur4j.core.model.Attachment;
import eu.snaketech.faktur4j.core.model.Buyer;
import eu.snaketech.faktur4j.core.model.Contact;
import eu.snaketech.faktur4j.core.model.CreditTransfer;
import eu.snaketech.faktur4j.core.model.DeliveryInformation;
import eu.snaketech.faktur4j.core.model.DirectDebit;
import eu.snaketech.faktur4j.core.model.DocumentAllowanceCharge;
import eu.snaketech.faktur4j.core.model.DocumentTotals;
import eu.snaketech.faktur4j.core.model.ElectronicAddress;
import eu.snaketech.faktur4j.core.model.Identifier;
import eu.snaketech.faktur4j.core.model.Invoice;
import eu.snaketech.faktur4j.core.model.InvoiceLine;
import eu.snaketech.faktur4j.core.model.InvoiceNote;
import eu.snaketech.faktur4j.core.model.ItemAttribute;
import eu.snaketech.faktur4j.core.model.ItemClassification;
import eu.snaketech.faktur4j.core.model.ItemInformation;
import eu.snaketech.faktur4j.core.model.LineAllowanceCharge;
import eu.snaketech.faktur4j.core.model.Payee;
import eu.snaketech.faktur4j.core.model.PaymentInstructions;
import eu.snaketech.faktur4j.core.model.Period;
import eu.snaketech.faktur4j.core.model.PostalAddress;
import eu.snaketech.faktur4j.core.model.PrecedingInvoiceReference;
import eu.snaketech.faktur4j.core.model.PriceDetails;
import eu.snaketech.faktur4j.core.model.ProcessControl;
import eu.snaketech.faktur4j.core.model.Profile;
import eu.snaketech.faktur4j.core.model.Seller;
import eu.snaketech.faktur4j.core.model.SellerTaxRepresentative;
import eu.snaketech.faktur4j.core.model.Specification;
import eu.snaketech.faktur4j.core.model.SubInvoiceLines;
import eu.snaketech.faktur4j.core.model.ThirdPartyPayment;
import eu.snaketech.faktur4j.core.model.VatBreakdown;
import eu.snaketech.faktur4j.core.model.VatCategory;
import eu.snaketech.faktur4j.core.types.Amount;
import eu.snaketech.faktur4j.core.types.DecimalValue;
import eu.snaketech.faktur4j.core.types.Percentage;
import eu.snaketech.faktur4j.core.types.Quantity;
import java.io.OutputStream;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Base64;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/**
 * Writes an invoice as UBL 2.1 XML following CEN/TS 16931-3-2.
 *
 * <p>The invoice type code (BT-3) decides the document: credit notes (for example 381) become a
 * {@code CreditNote} document, everything else an {@code Invoice} document. The writer writes every
 * business term that is set and leaves out what is not. It does not check the business rules: check
 * the invoice with {@link eu.snaketech.faktur4j.core.rules.BusinessRules} first, because an invoice
 * that breaks them gives XML that receivers reject.
 *
 * <p>UBL differs from the invoice model in a few places, and the writer bridges them like this:
 * <ul>
 *   <li>A bank assigned creditor identifier (BT-90) is written as an identifier with the scheme
 *       {@code SEPA} of the payee, or of the seller if the invoice has no payee.</li>
 *   <li>The subject code of a note (BT-21) is written in front of the text, between {@code #}
 *       characters, where the CEN binding looks for it (BR-CL-08).</li>
 *   <li>UBL wants the network of a payment card, which the model does not have; {@code NA} is
 *       written.</li>
 *   <li>An invoice with a sales order reference but no purchase order reference gets the purchase
 *       order reference {@code NA}, because UBL cannot write the one without the other.</li>
 * </ul>
 *
 * <p>Instances are immutable and thread-safe.
 */
public final class UblWriter {

    private static final UblWriter INDENTED = new UblWriter(true);
    private static final UblWriter COMPACT = new UblWriter(false);

    private final boolean indent;

    private UblWriter(boolean indent) {
        this.indent = indent;
    }

    /**
     * Returns a writer that puts every element on its own, indented line.
     *
     * @return the shared writer
     */
    public static UblWriter create() {
        return INDENTED;
    }

    /**
     * Returns a writer like this one that indents the XML or writes it without any white space
     * between elements.
     *
     * @param indented whether to indent
     * @return the writer
     */
    public UblWriter indent(boolean indented) {
        return indented ? INDENTED : COMPACT;
    }

    /**
     * Tells whether an invoice is written as a {@code CreditNote} document.
     *
     * @param invoice the invoice
     * @return {@code true} if its type code (BT-3) is one of a credit note
     * @throws NullPointerException if the invoice is {@code null}
     */
    public static boolean isCreditNote(Invoice invoice) {
        return invoice.typeCode() != null && UblNames.CREDIT_NOTE_TYPES.contains(invoice.typeCode().trim());
    }

    /**
     * Writes an invoice as UTF-8 XML.
     *
     * @param invoice the invoice
     * @param out where to write; it is flushed but not closed
     * @throws NullPointerException if an argument is {@code null}
     * @throws InvoiceFormatException if a text of the invoice holds a character that XML cannot
     *     hold, or the invoice is a credit note with a payment due date but without payment
     *     instructions, which UBL cannot express, or it uses terms of the Factur-X profile
     *     EXTENDED (see {@link Profile#needsExtended}) other than the sub invoice lines of an XRechnung
     *     extension invoice (see {@link SubInvoiceLines}), or it has third party payments (BG-DEX-09)
     *     but is not an XRechnung extension invoice
     * @throws UncheckedIOException if the stream cannot be written
     */
    public void write(Invoice invoice, OutputStream out) {
        Objects.requireNonNull(invoice, "Invoice must not be null");
        Objects.requireNonNull(out, "Output must not be null");
        XmlIo.write(document(invoice), namespaces(invoice), indent, out);
    }

    /**
     * Returns an invoice as UTF-8 XML.
     *
     * @param invoice the invoice
     * @return the XML document
     * @throws NullPointerException if the invoice is {@code null}
     * @throws InvoiceFormatException if the invoice cannot be written, see {@link #write}
     */
    public byte[] toBytes(Invoice invoice) {
        Objects.requireNonNull(invoice, "Invoice must not be null");
        return XmlIo.toBytes(document(invoice), namespaces(invoice), indent);
    }

    /**
     * Returns an invoice as an XML string. The XML declaration names UTF-8, so encode the string
     * as UTF-8 when storing it.
     *
     * @param invoice the invoice
     * @return the XML document
     * @throws NullPointerException if the invoice is {@code null}
     * @throws InvoiceFormatException if the invoice cannot be written, see {@link #write}
     */
    public String toXml(Invoice invoice) {
        return new String(toBytes(invoice), StandardCharsets.UTF_8);
    }

    private static java.util.Map<String, String> namespaces(Invoice invoice) {
        return UblNames.namespaces(isCreditNote(invoice) ? UblNames.CREDIT_NOTE : UblNames.INVOICE);
    }

    private static XmlElement document(Invoice invoice) {
        boolean creditNote = isCreditNote(invoice);
        ProcessControl control = invoice.processControl();
        String currency = invoice.currency() == null ? null : invoice.currency().code();
        PaymentInstructions payment = invoice.paymentInstructions();
        if (creditNote && invoice.paymentDueDate() != null && payment == null) {
            throw new InvoiceFormatException("A UBL credit note holds the payment due date (BT-9) inside the "
                    + "payment instructions (BG-16), but the invoice has none.");
        }
        boolean subInvoiceLines = !creditNote && SubInvoiceLines.used(invoice);
        if (Profile.needsExtended(invoice) && (!subInvoiceLines || !invoice.logisticsServiceCharges().isEmpty())) {
            throw new InvoiceFormatException("Sub-lines (BT-X-8, BT-X-304) and logistics service charges "
                    + "(BT-X-271 to BT-X-274) belong to the Factur-X profile EXTENDED, which UBL cannot express. "
                    + "Write the invoice as CII in the profile EXTENDED. UBL holds parent lines only as the sub "
                    + "invoice lines of an XRechnung extension invoice.");
        }
        boolean extension = control != null
                && Specification.XRECHNUNG_3_0_EXTENSION.equals(control.specificationIdentifier());
        if (!invoice.thirdPartyPayments().isEmpty() && (creditNote || !extension)) {
            throw new InvoiceFormatException("Third party payments (BG-DEX-09) belong to the XRechnung extension: "
                    + "only an invoice (not a credit note) with the specification identifier "
                    + Specification.XRECHNUNG_3_0_EXTENSION + " can hold them.");
        }
        XmlElement root = XmlElement.of(creditNote ? "CreditNote" : "Invoice");
        if (control != null) {
            root.add("cbc:CustomizationID", control.specificationIdentifier());
            root.add("cbc:ProfileID", control.businessProcessType());
        }
        root.add("cbc:ID", invoice.number());
        root.add("cbc:IssueDate", date(invoice.issueDate()));
        if (creditNote) {
            root.add("cbc:TaxPointDate", date(invoice.vatPointDate()));
            root.add("cbc:CreditNoteTypeCode", invoice.typeCode());
            notes(root, invoice.notes());
        } else {
            root.add("cbc:DueDate", date(invoice.paymentDueDate()));
            root.add("cbc:InvoiceTypeCode", invoice.typeCode());
            notes(root, invoice.notes());
            root.add("cbc:TaxPointDate", date(invoice.vatPointDate()));
        }
        root.add("cbc:DocumentCurrencyCode", currency);
        if (invoice.vatAccountingCurrency() != null) {
            root.add("cbc:TaxCurrencyCode", invoice.vatAccountingCurrency().code());
        }
        root.add("cbc:AccountingCost", invoice.buyerAccountingReference());
        root.add("cbc:BuyerReference", invoice.buyerReference());

        DeliveryInformation delivery = invoice.delivery();
        XmlElement period = root.add("cac:InvoicePeriod");
        period(period, delivery == null ? null : delivery.invoicingPeriod());
        if (invoice.vatPointDateCode() != null) {
            period.add("cbc:DescriptionCode", invoice.vatPointDateCode().untdid2005Code());
        }

        references(root, invoice, creditNote);

        seller(root.add("cac:AccountingSupplierParty").add("cac:Party"), invoice);
        buyer(root.add("cac:AccountingCustomerParty").add("cac:Party"), invoice.buyer());
        payee(root, invoice);
        taxRepresentative(root, invoice.sellerTaxRepresentative());
        delivery(root, delivery);
        paymentMeans(root, payment, creditNote ? invoice.paymentDueDate() : null);
        root.add("cac:PaymentTerms").add("cbc:Note", invoice.paymentTerms());
        for (ThirdPartyPayment thirdParty : invoice.thirdPartyPayments()) {
            XmlElement prepaid = root.add("cac:PrepaidPayment");
            prepaid.add("cbc:ID", thirdParty.type());
            amount(prepaid, "cbc:PaidAmount", thirdParty.amount(), currency);
            prepaid.add("cbc:InstructionID", thirdParty.description());
        }
        for (DocumentAllowanceCharge allowance : invoice.allowances()) {
            documentAllowanceCharge(root, false, allowance, currency);
        }
        for (DocumentAllowanceCharge charge : invoice.charges()) {
            documentAllowanceCharge(root, true, charge, currency);
        }
        taxTotals(root, invoice, currency);
        totals(root.add("cac:LegalMonetaryTotal"), invoice.totals(), currency);
        if (subInvoiceLines) {
            subInvoiceLines(root, invoice.lines(), currency);
        } else {
            for (InvoiceLine line : invoice.lines()) {
                line(root.add(creditNote ? "cac:CreditNoteLine" : "cac:InvoiceLine"), line, creditNote, currency);
            }
        }
        return root;
    }

    /**
     * Writes the lines of an XRechnung extension invoice: each line with a parent line identifier
     * (BT-X-304) as a {@code cac:SubInvoiceLine} inside its parent, in the order of the lines.
     */
    private static void subInvoiceLines(XmlElement root, List<InvoiceLine> lines, String currency) {
        Map<String, List<InvoiceLine>> children = new HashMap<>();
        for (InvoiceLine line : lines) {
            if (line.parentIdentifier() != null) {
                children.computeIfAbsent(line.parentIdentifier(), parent -> new ArrayList<>()).add(line);
            }
        }
        int[] written = {0};
        for (InvoiceLine line : lines) {
            if (line.parentIdentifier() == null) {
                nestedLine(root.add("cac:InvoiceLine"), line, children, currency, written);
            }
        }
        if (written[0] != lines.size()) {
            throw new InvoiceFormatException("A line names a parent line (BT-X-304) that the invoice does not have, "
                    + "or the lines name each other as parents; " + (lines.size() - written[0])
                    + " lines cannot be written as sub invoice lines.");
        }
    }

    private static void nestedLine(XmlElement element, InvoiceLine line, Map<String, List<InvoiceLine>> children,
            String currency, int[] written) {
        line(element, line, false, currency);
        written[0]++;
        // Taken out of the map so that a line that is its own ancestor cannot be written twice.
        List<InvoiceLine> below = line.identifier() == null ? null : children.remove(line.identifier());
        if (below != null) {
            for (InvoiceLine child : below) {
                nestedLine(element.add("cac:SubInvoiceLine"), child, children, currency, written);
            }
        }
    }

    private static void notes(XmlElement root, List<InvoiceNote> notes) {
        for (InvoiceNote note : notes) {
            String code = note.subjectCode();
            String text = note.text();
            root.add("cbc:Note", code == null ? text : "#" + code + "#" + (text == null ? "" : text));
        }
    }

    // ---- references to other documents ----

    private static void references(XmlElement root, Invoice invoice, boolean creditNote) {
        if (invoice.purchaseOrderReference() != null || invoice.salesOrderReference() != null) {
            XmlElement order = root.add("cac:OrderReference");
            order.add("cbc:ID", invoice.purchaseOrderReference() == null
                    ? UblNames.NO_ORDER : invoice.purchaseOrderReference());
            order.add("cbc:SalesOrderID", invoice.salesOrderReference());
        }
        for (PrecedingInvoiceReference preceding : invoice.precedingInvoices()) {
            XmlElement reference = root.add("cac:BillingReference").add("cac:InvoiceDocumentReference");
            reference.add("cbc:ID", preceding.number());
            reference.add("cbc:IssueDate", date(preceding.issueDate()));
        }
        root.add("cac:DespatchDocumentReference").add("cbc:ID", invoice.despatchAdviceReference());
        root.add("cac:ReceiptDocumentReference").add("cbc:ID", invoice.receivingAdviceReference());
        // The two document types order the following references differently.
        if (creditNote) {
            root.add("cac:ContractDocumentReference").add("cbc:ID", invoice.contractReference());
            additionalDocuments(root, invoice);
            if (invoice.projectReference() != null) {
                XmlElement project = root.add("cac:AdditionalDocumentReference");
                project.add("cbc:ID", invoice.projectReference());
                project.add("cbc:DocumentTypeCode", UblNames.PROJECT_TYPE);
            }
            root.add("cac:OriginatorDocumentReference").add("cbc:ID", invoice.tenderOrLotReference());
        } else {
            root.add("cac:OriginatorDocumentReference").add("cbc:ID", invoice.tenderOrLotReference());
            root.add("cac:ContractDocumentReference").add("cbc:ID", invoice.contractReference());
            additionalDocuments(root, invoice);
            root.add("cac:ProjectReference").add("cbc:ID", invoice.projectReference());
        }
    }

    private static void additionalDocuments(XmlElement root, Invoice invoice) {
        Identifier object = invoice.invoicedObjectIdentifier();
        if (object != null) {
            XmlElement reference = root.add("cac:AdditionalDocumentReference");
            reference.add("cbc:ID", object.value()).attribute("schemeID", object.schemeId());
            reference.add("cbc:DocumentTypeCode", UblNames.OBJECT_TYPE);
        }
        for (AdditionalDocument document : invoice.additionalDocuments()) {
            XmlElement reference = root.add("cac:AdditionalDocumentReference");
            reference.add("cbc:ID", document.reference());
            reference.add("cbc:DocumentDescription", document.description());
            XmlElement attached = reference.add("cac:Attachment");
            Attachment attachment = document.attachment();
            if (attachment != null) {
                attached.add("cbc:EmbeddedDocumentBinaryObject",
                                Base64.getEncoder().encodeToString(attachment.content()))
                        .attribute("mimeCode", attachment.mimeCode() == null ? null : attachment.mimeCode().code())
                        .attribute("filename", attachment.filename());
            }
            attached.add("cac:ExternalReference").add("cbc:URI", document.externalLocation());
        }
    }

    // ---- parties ----

    private static void seller(XmlElement party, Invoice invoice) {
        Seller seller = invoice.seller();
        if (seller == null) {
            return;
        }
        electronicAddress(party, seller.electronicAddress());
        boolean creditorIdentifierWritten = false;
        for (Identifier identifier : seller.identifiers()) {
            identification(party, identifier);
            creditorIdentifierWritten |= UblNames.SEPA_SCHEME.equals(identifier.schemeId());
        }
        DirectDebit debit = invoice.paymentInstructions() == null ? null : invoice.paymentInstructions().directDebit();
        if (debit != null && debit.creditorIdentifier() != null && invoice.payee() == null
                && !creditorIdentifierWritten) {
            party.add("cac:PartyIdentification").add("cbc:ID", debit.creditorIdentifier())
                    .attribute("schemeID", UblNames.SEPA_SCHEME);
        }
        party.add("cac:PartyName").add("cbc:Name", seller.tradingName());
        address(party.add("cac:PostalAddress"), seller.postalAddress());
        taxScheme(party, seller.vatIdentifier(), UblNames.VAT_SCHEME);
        taxScheme(party, seller.taxRegistrationIdentifier(), UblNames.TAX_SCHEME);
        XmlElement legal = party.add("cac:PartyLegalEntity");
        legal.add("cbc:RegistrationName", seller.name());
        companyId(legal, seller.legalRegistrationIdentifier());
        legal.add("cbc:CompanyLegalForm", seller.additionalLegalInformation());
        contact(party, seller.contact());
    }

    private static void buyer(XmlElement party, Buyer buyer) {
        if (buyer == null) {
            return;
        }
        electronicAddress(party, buyer.electronicAddress());
        identification(party, buyer.identifier());
        party.add("cac:PartyName").add("cbc:Name", buyer.tradingName());
        address(party.add("cac:PostalAddress"), buyer.postalAddress());
        taxScheme(party, buyer.vatIdentifier(), UblNames.VAT_SCHEME);
        XmlElement legal = party.add("cac:PartyLegalEntity");
        legal.add("cbc:RegistrationName", buyer.name());
        companyId(legal, buyer.legalRegistrationIdentifier());
        contact(party, buyer.contact());
    }

    private static void payee(XmlElement root, Invoice invoice) {
        Payee payee = invoice.payee();
        if (payee == null) {
            return;
        }
        XmlElement party = root.add("cac:PayeeParty");
        identification(party, payee.identifier());
        DirectDebit debit = invoice.paymentInstructions() == null ? null : invoice.paymentInstructions().directDebit();
        boolean hasCreditorIdentifier = payee.identifier() != null
                && UblNames.SEPA_SCHEME.equals(payee.identifier().schemeId());
        if (debit != null && debit.creditorIdentifier() != null && !hasCreditorIdentifier) {
            party.add("cac:PartyIdentification").add("cbc:ID", debit.creditorIdentifier())
                    .attribute("schemeID", UblNames.SEPA_SCHEME);
        }
        party.add("cac:PartyName").add("cbc:Name", payee.name());
        companyId(party.add("cac:PartyLegalEntity"), payee.legalRegistrationIdentifier());
    }

    private static void taxRepresentative(XmlElement root, SellerTaxRepresentative representative) {
        if (representative != null) {
            XmlElement party = root.add("cac:TaxRepresentativeParty");
            party.add("cac:PartyName").add("cbc:Name", representative.name());
            address(party.add("cac:PostalAddress"), representative.postalAddress());
            taxScheme(party, representative.vatIdentifier(), UblNames.VAT_SCHEME);
        }
    }

    private static void electronicAddress(XmlElement party, ElectronicAddress address) {
        if (address != null) {
            party.add("cbc:EndpointID", address.value()).attribute("schemeID", address.schemeId());
        }
    }

    private static void identification(XmlElement party, Identifier identifier) {
        if (identifier != null) {
            party.add("cac:PartyIdentification").add("cbc:ID", identifier.value())
                    .attribute("schemeID", identifier.schemeId());
        }
    }

    private static void companyId(XmlElement legal, Identifier registration) {
        if (registration != null) {
            legal.add("cbc:CompanyID", registration.value()).attribute("schemeID", registration.schemeId());
        }
    }

    private static void taxScheme(XmlElement party, String identifier, String scheme) {
        if (identifier != null) {
            XmlElement tax = party.add("cac:PartyTaxScheme");
            tax.add("cbc:CompanyID", identifier);
            tax.add("cac:TaxScheme").add("cbc:ID", scheme);
        }
    }

    private static void contact(XmlElement party, Contact contact) {
        if (contact != null) {
            XmlElement element = party.add("cac:Contact");
            element.add("cbc:Name", contact.contactPoint());
            element.add("cbc:Telephone", contact.telephone());
            element.add("cbc:ElectronicMail", contact.email());
        }
    }

    private static void address(XmlElement element, PostalAddress address) {
        if (address != null) {
            element.add("cbc:StreetName", address.addressLine1());
            element.add("cbc:AdditionalStreetName", address.addressLine2());
            element.add("cbc:CityName", address.city());
            element.add("cbc:PostalZone", address.postCode());
            element.add("cbc:CountrySubentity", address.countrySubdivision());
            element.add("cac:AddressLine").add("cbc:Line", address.addressLine3());
            element.add("cac:Country").add("cbc:IdentificationCode", address.countryCode());
        }
    }

    // ---- delivery (BG-13) ----

    private static void delivery(XmlElement root, DeliveryInformation delivery) {
        if (delivery == null) {
            return;
        }
        XmlElement element = root.add("cac:Delivery");
        element.add("cbc:ActualDeliveryDate", date(delivery.actualDeliveryDate()));
        XmlElement location = element.add("cac:DeliveryLocation");
        Identifier identifier = delivery.deliverToLocationIdentifier();
        if (identifier != null) {
            location.add("cbc:ID", identifier.value()).attribute("schemeID", identifier.schemeId());
        }
        address(location.add("cac:Address"), delivery.deliverToAddress());
        element.add("cac:DeliveryParty").add("cac:PartyName").add("cbc:Name", delivery.deliverToPartyName());
    }

    // ---- payment (BG-16) ----

    /** One payment means element per credit transfer; card and direct debit go into the first. */
    private static void paymentMeans(XmlElement root, PaymentInstructions payment, LocalDate creditNoteDueDate) {
        if (payment == null) {
            return;
        }
        List<CreditTransfer> transfers = payment.creditTransfers();
        int count = Math.max(1, transfers.size());
        for (int i = 0; i < count; i++) {
            XmlElement means = root.add("cac:PaymentMeans");
            // The rules of the binding allow the text and the due date only once.
            means.add("cbc:PaymentMeansCode", payment.paymentMeansTypeCode())
                    .attribute("name", i == 0 ? payment.paymentMeansText() : null);
            means.add("cbc:PaymentDueDate", i == 0 ? date(creditNoteDueDate) : null);
            means.add("cbc:PaymentID", payment.remittanceInformation());
            if (i == 0 && payment.paymentCard() != null) {
                XmlElement card = means.add("cac:CardAccount");
                card.add("cbc:PrimaryAccountNumberID", payment.paymentCard().primaryAccountNumber());
                card.add("cbc:NetworkID", "NA");
                card.add("cbc:HolderName", payment.paymentCard().holderName());
            }
            if (i < transfers.size()) {
                CreditTransfer transfer = transfers.get(i);
                XmlElement account = means.add("cac:PayeeFinancialAccount");
                account.add("cbc:ID", transfer.accountIdentifier());
                account.add("cbc:Name", transfer.accountName());
                account.add("cac:FinancialInstitutionBranch").add("cbc:ID", transfer.serviceProviderIdentifier());
            }
            if (i == 0 && payment.directDebit() != null) {
                XmlElement mandate = means.add("cac:PaymentMandate");
                mandate.add("cbc:ID", payment.directDebit().mandateReference());
                mandate.add("cac:PayerFinancialAccount")
                        .add("cbc:ID", payment.directDebit().debitedAccountIdentifier());
            }
        }
    }

    // ---- allowances, charges, VAT and totals ----

    private static void documentAllowanceCharge(XmlElement root, boolean charge, DocumentAllowanceCharge entry,
            String currency) {
        XmlElement element = allowanceCharge(root, charge, entry.percentage(), entry.baseAmount(), entry.amount(),
                entry.reasonCode(), entry.reason(), currency);
        taxCategory(element.add("cac:TaxCategory"), entry.vatCategory(), entry.vatRate(), null, null);
    }

    private static XmlElement allowanceCharge(XmlElement parent, boolean charge, Percentage percentage, Amount base,
            Amount amount, String reasonCode, String reason, String currency) {
        XmlElement element = parent.add("cac:AllowanceCharge");
        element.add("cbc:ChargeIndicator", charge ? "true" : "false");
        element.add("cbc:AllowanceChargeReasonCode", reasonCode);
        element.add("cbc:AllowanceChargeReason", reason);
        element.add("cbc:MultiplierFactorNumeric", plain(percentage));
        amount(element, "cbc:Amount", amount, currency);
        amount(element, "cbc:BaseAmount", base, currency);
        return element;
    }

    private static void taxCategory(XmlElement element, VatCategory category, Percentage rate, String exemptionCode,
            String exemptionReason) {
        element.add("cbc:ID", category == null ? null : category.code());
        element.add("cbc:Percent", plain(rate));
        element.add("cbc:TaxExemptionReasonCode", exemptionCode);
        element.add("cbc:TaxExemptionReason", exemptionReason);
        if (!element.isEmpty()) {
            element.add("cac:TaxScheme").add("cbc:ID", UblNames.VAT_SCHEME);
        }
    }

    /**
     * The tax total of the VAT total (BT-110) and the breakdown, and one of the VAT total in the
     * accounting currency (BT-111). UBL requires the tax amount in a tax total, while CII does not
     * require the VAT total when it is zero: an invoice with a breakdown but without a VAT total gets
     * the sum of the tax amounts of the breakdown (BR-CO-14). An invoice with neither gets no tax
     * total, rather than one with a made-up amount.
     */
    private static void taxTotals(XmlElement root, Invoice invoice, String currency) {
        DocumentTotals totals = invoice.totals();
        XmlElement total = root.add("cac:TaxTotal");
        Amount totalVat = totals == null ? null : totals.totalVat();
        if (totalVat == null && !invoice.vatBreakdowns().isEmpty()) {
            totalVat = Amount.ZERO;
            for (VatBreakdown breakdown : invoice.vatBreakdowns()) {
                totalVat = breakdown.taxAmount() == null ? totalVat : totalVat.plus(breakdown.taxAmount());
            }
        }
        amount(total, "cbc:TaxAmount", totalVat, currency);
        for (VatBreakdown breakdown : invoice.vatBreakdowns()) {
            XmlElement subtotal = total.add("cac:TaxSubtotal");
            amount(subtotal, "cbc:TaxableAmount", breakdown.taxableAmount(), currency);
            amount(subtotal, "cbc:TaxAmount", breakdown.taxAmount(), currency);
            taxCategory(subtotal.add("cac:TaxCategory"), breakdown.category(), breakdown.rate(),
                    breakdown.exemptionReasonCode(), breakdown.exemptionReason());
        }
        if (invoice.vatAccountingCurrency() != null && totals != null) {
            amount(root.add("cac:TaxTotal"), "cbc:TaxAmount", totals.totalVatInAccountingCurrency(),
                    invoice.vatAccountingCurrency().code());
        }
    }

    private static void totals(XmlElement element, DocumentTotals totals, String currency) {
        if (totals == null) {
            return;
        }
        amount(element, "cbc:LineExtensionAmount", totals.sumOfLineNetAmounts(), currency);
        amount(element, "cbc:TaxExclusiveAmount", totals.totalWithoutVat(), currency);
        amount(element, "cbc:TaxInclusiveAmount", totals.totalWithVat(), currency);
        amount(element, "cbc:AllowanceTotalAmount", totals.sumOfAllowances(), currency);
        amount(element, "cbc:ChargeTotalAmount", totals.sumOfCharges(), currency);
        amount(element, "cbc:PrepaidAmount", totals.paidAmount(), currency);
        amount(element, "cbc:PayableRoundingAmount", totals.roundingAmount(), currency);
        amount(element, "cbc:PayableAmount", totals.amountDueForPayment(), currency);
    }

    // ---- lines (BG-25) ----

    private static void line(XmlElement element, InvoiceLine line, boolean creditNote, String currency) {
        element.add("cbc:ID", line.identifier());
        element.add("cbc:Note", line.note());
        quantity(element, creditNote ? "cbc:CreditedQuantity" : "cbc:InvoicedQuantity", line.quantity(),
                line.unitCode());
        amount(element, "cbc:LineExtensionAmount", line.netAmount(), currency);
        element.add("cbc:AccountingCost", line.buyerAccountingReference());
        period(element.add("cac:InvoicePeriod"), line.period());
        element.add("cac:OrderLineReference").add("cbc:LineID", line.orderLineReference());
        Identifier object = line.objectIdentifier();
        if (object != null) {
            XmlElement reference = element.add("cac:DocumentReference");
            reference.add("cbc:ID", object.value()).attribute("schemeID", object.schemeId());
            reference.add("cbc:DocumentTypeCode", UblNames.OBJECT_TYPE);
        }
        for (LineAllowanceCharge allowance : line.allowances()) {
            allowanceCharge(element, false, allowance.percentage(), allowance.baseAmount(), allowance.amount(),
                    allowance.reasonCode(), allowance.reason(), currency);
        }
        for (LineAllowanceCharge charge : line.charges()) {
            allowanceCharge(element, true, charge.percentage(), charge.baseAmount(), charge.amount(),
                    charge.reasonCode(), charge.reason(), currency);
        }
        item(element.add("cac:Item"), line);
        price(element.add("cac:Price"), line.price(), currency);
    }

    private static void item(XmlElement element, InvoiceLine line) {
        ItemInformation item = line.item();
        if (item != null) {
            element.add("cbc:Description", item.description());
            element.add("cbc:Name", item.name());
            element.add("cac:BuyersItemIdentification").add("cbc:ID", item.buyersIdentifier());
            element.add("cac:SellersItemIdentification").add("cbc:ID", item.sellersIdentifier());
            if (item.standardIdentifier() != null) {
                element.add("cac:StandardItemIdentification").add("cbc:ID", item.standardIdentifier().value())
                        .attribute("schemeID", item.standardIdentifier().schemeId());
            }
            element.add("cac:OriginCountry").add("cbc:IdentificationCode", item.originCountry());
            for (ItemClassification classification : item.classifications()) {
                element.add("cac:CommodityClassification")
                        .add("cbc:ItemClassificationCode", classification.code())
                        .attribute("listID", classification.listId())
                        .attribute("listVersionID", classification.listVersionId());
            }
        }
        if (line.vat() != null) {
            taxCategory(element.add("cac:ClassifiedTaxCategory"), line.vat().category(), line.vat().rate(), null,
                    null);
        }
        if (item != null) {
            for (ItemAttribute attribute : item.attributes()) {
                XmlElement property = element.add("cac:AdditionalItemProperty");
                property.add("cbc:Name", attribute.name());
                property.add("cbc:Value", attribute.value());
            }
        }
    }

    private static void price(XmlElement element, PriceDetails price, String currency) {
        if (price == null) {
            return;
        }
        amount(element, "cbc:PriceAmount", price.netPrice(), currency);
        quantity(element, "cbc:BaseQuantity", price.baseQuantity(), price.baseQuantityUnitCode());
        if (price.discount() != null || price.grossPrice() != null) {
            XmlElement allowance = element.add("cac:AllowanceCharge");
            allowance.add("cbc:ChargeIndicator", "false");
            // The schema requires the amount, so a gross price without a discount gets a discount of zero.
            amount(allowance, "cbc:Amount", price.discount() == null ? Amount.ZERO : price.discount(), currency);
            amount(allowance, "cbc:BaseAmount", price.grossPrice(), currency);
        }
    }

    // ---- small shared parts ----

    private static void period(XmlElement element, Period period) {
        if (period != null) {
            element.add("cbc:StartDate", date(period.startDate()));
            element.add("cbc:EndDate", date(period.endDate()));
        }
    }

    private static void amount(XmlElement parent, String name, DecimalValue<?> value, String currency) {
        if (value != null) {
            parent.add(name, value.toPlainString()).attribute("currencyID", currency);
        }
    }

    private static void quantity(XmlElement parent, String name, Quantity quantity, String unitCode) {
        if (quantity != null) {
            parent.add(name, quantity.toPlainString()).attribute("unitCode", unitCode);
        }
    }

    private static String date(LocalDate date) {
        return date == null ? null : date.toString();
    }

    private static String plain(DecimalValue<?> value) {
        return value == null ? null : value.toPlainString();
    }
}
