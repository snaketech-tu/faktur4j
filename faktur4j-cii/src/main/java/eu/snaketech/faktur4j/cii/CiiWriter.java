package eu.snaketech.faktur4j.cii;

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
import eu.snaketech.faktur4j.core.model.Seller;
import eu.snaketech.faktur4j.core.model.SellerTaxRepresentative;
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
import java.time.format.DateTimeFormatter;
import java.util.Base64;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.regex.Pattern;

/**
 * Writes an invoice as Cross Industry Invoice XML (CII D16B) following CEN/TS 16931-3-3.
 *
 * <p>The same XML serves the EN 16931 profile of ZUGFeRD and Factur-X and XRechnung-CII; the
 * specification identifier of the invoice (BT-24) says which one it is. The writer writes every
 * business term that is set and leaves out what is not. It does not check the business rules:
 * check the invoice with {@link eu.snaketech.faktur4j.core.rules.BusinessRules} first, because an
 * invoice that breaks them gives XML that receivers reject.
 *
 * <p>A payment account identifier (BT-84) is written as an IBAN if it has the form of one and as a
 * proprietary identifier otherwise. CII has room for one preceding invoice reference (BG-3) only;
 * an invoice with more is refused, since UBL can hold them. Instances are immutable and thread-safe.
 */
public final class CiiWriter {

    private static final CiiWriter INDENTED = new CiiWriter(true);
    private static final CiiWriter COMPACT = new CiiWriter(false);
    private static final DateTimeFormatter DATE = DateTimeFormatter.BASIC_ISO_DATE;
    private static final Pattern IBAN_FORM = Pattern.compile("[A-Z]{2}[0-9]{2}[A-Z0-9]{11,30}");

    private final boolean indent;

    private CiiWriter(boolean indent) {
        this.indent = indent;
    }

    /**
     * Returns a writer that puts every element on its own, indented line.
     *
     * @return the shared writer
     */
    public static CiiWriter create() {
        return INDENTED;
    }

    /**
     * Returns a writer like this one that indents the XML or writes it without any white space
     * between elements.
     *
     * @param indented whether to indent
     * @return the writer
     */
    public CiiWriter indent(boolean indented) {
        return indented ? INDENTED : COMPACT;
    }

    /**
     * Writes an invoice as UTF-8 XML.
     *
     * @param invoice the invoice
     * @param out where to write; it is flushed but not closed
     * @throws NullPointerException if an argument is {@code null}
     * @throws InvoiceFormatException if a text of the invoice holds a character that XML cannot
     *     hold, such as a control character, or if the invoice refers to more than one preceding
     *     invoice, which CII cannot hold
     * @throws UncheckedIOException if the stream cannot be written
     */
    public void write(Invoice invoice, OutputStream out) {
        Objects.requireNonNull(out, "Output must not be null");
        XmlIo.write(document(invoice), CiiNames.NAMESPACES, indent, out);
    }

    /**
     * Returns an invoice as UTF-8 XML.
     *
     * @param invoice the invoice
     * @return the XML document
     * @throws NullPointerException if the invoice is {@code null}
     * @throws InvoiceFormatException if a text of the invoice holds a character that XML cannot hold,
     *     or if the invoice refers to more than one preceding invoice
     */
    public byte[] toBytes(Invoice invoice) {
        return XmlIo.toBytes(document(invoice), CiiNames.NAMESPACES, indent);
    }

    /**
     * Returns an invoice as an XML string. The XML declaration names UTF-8, so encode the string
     * as UTF-8 when storing it.
     *
     * @param invoice the invoice
     * @return the XML document
     * @throws NullPointerException if the invoice is {@code null}
     * @throws InvoiceFormatException if a text of the invoice holds a character that XML cannot hold,
     *     or if the invoice refers to more than one preceding invoice
     */
    public String toXml(Invoice invoice) {
        return new String(toBytes(invoice), StandardCharsets.UTF_8);
    }

    private static XmlElement document(Invoice invoice) {
        Objects.requireNonNull(invoice, "Invoice must not be null");
        XmlElement root = XmlElement.of("rsm:CrossIndustryInvoice");
        context(root.add("rsm:ExchangedDocumentContext"), invoice.processControl());
        header(root.add("rsm:ExchangedDocument"), invoice);
        XmlElement transaction = root.add("rsm:SupplyChainTradeTransaction");
        for (InvoiceLine line : invoice.lines()) {
            line(transaction.add("ram:IncludedSupplyChainTradeLineItem"), line);
        }
        agreement(transaction.add("ram:ApplicableHeaderTradeAgreement"), invoice);
        // The schema requires the delivery element even when it has no content.
        delivery(transaction.add("ram:ApplicableHeaderTradeDelivery").keep(), invoice);
        settlement(transaction.add("ram:ApplicableHeaderTradeSettlement"), invoice);
        return root;
    }

    private static void context(XmlElement context, ProcessControl control) {
        if (control != null) {
            context.add("ram:BusinessProcessSpecifiedDocumentContextParameter")
                    .add("ram:ID", control.businessProcessType());
            context.add("ram:GuidelineSpecifiedDocumentContextParameter")
                    .add("ram:ID", control.specificationIdentifier());
        }
    }

    private static void header(XmlElement document, Invoice invoice) {
        document.add("ram:ID", invoice.number());
        document.add("ram:TypeCode", invoice.typeCode());
        dateTime(document.add("ram:IssueDateTime"), "udt", invoice.issueDate());
        for (InvoiceNote note : invoice.notes()) {
            XmlElement included = document.add("ram:IncludedNote");
            included.add("ram:Content", note.text());
            included.add("ram:SubjectCode", note.subjectCode());
        }
    }

    // ---- lines (BG-25) ----

    private static void line(XmlElement item, InvoiceLine line) {
        XmlElement document = item.add("ram:AssociatedDocumentLineDocument");
        document.add("ram:LineID", line.identifier());
        document.add("ram:IncludedNote").add("ram:Content", line.note());
        product(item.add("ram:SpecifiedTradeProduct"), line.item());

        XmlElement agreement = item.add("ram:SpecifiedLineTradeAgreement");
        agreement.add("ram:BuyerOrderReferencedDocument").add("ram:LineID", line.orderLineReference());
        price(agreement, line.price());

        quantity(item.add("ram:SpecifiedLineTradeDelivery"), "ram:BilledQuantity", line.quantity(), line.unitCode());

        XmlElement settlement = item.add("ram:SpecifiedLineTradeSettlement");
        if (line.vat() != null) {
            XmlElement tax = settlement.add("ram:ApplicableTradeTax");
            tax.add("ram:TypeCode", "VAT");
            tax.add("ram:CategoryCode", code(line.vat().category()));
            tax.add("ram:RateApplicablePercent", plain(line.vat().rate()));
        }
        period(settlement, line.period());
        for (LineAllowanceCharge allowance : line.allowances()) {
            allowanceCharge(settlement, false, allowance.percentage(), allowance.baseAmount(), allowance.amount(),
                    allowance.reasonCode(), allowance.reason());
        }
        for (LineAllowanceCharge charge : line.charges()) {
            allowanceCharge(settlement, true, charge.percentage(), charge.baseAmount(), charge.amount(),
                    charge.reasonCode(), charge.reason());
        }
        settlement.add("ram:SpecifiedTradeSettlementLineMonetarySummation")
                .add("ram:LineTotalAmount", plain(line.netAmount()));
        Identifier object = line.objectIdentifier();
        if (object != null) {
            XmlElement reference = settlement.add("ram:AdditionalReferencedDocument");
            reference.add("ram:IssuerAssignedID", object.value());
            reference.add("ram:TypeCode", CiiNames.OBJECT_TYPE);
            reference.add("ram:ReferenceTypeCode", object.schemeId());
        }
        settlement.add("ram:ReceivableSpecifiedTradeAccountingAccount")
                .add("ram:ID", line.buyerAccountingReference());
    }

    private static void product(XmlElement product, ItemInformation item) {
        if (item == null) {
            return;
        }
        if (item.standardIdentifier() != null) {
            product.add("ram:GlobalID", item.standardIdentifier().value())
                    .attribute("schemeID", item.standardIdentifier().schemeId());
        }
        product.add("ram:SellerAssignedID", item.sellersIdentifier());
        product.add("ram:BuyerAssignedID", item.buyersIdentifier());
        product.add("ram:Name", item.name());
        product.add("ram:Description", item.description());
        for (ItemAttribute attribute : item.attributes()) {
            XmlElement characteristic = product.add("ram:ApplicableProductCharacteristic");
            characteristic.add("ram:Description", attribute.name());
            characteristic.add("ram:Value", attribute.value());
        }
        for (ItemClassification classification : item.classifications()) {
            product.add("ram:DesignatedProductClassification")
                    .add("ram:ClassCode", classification.code())
                    .attribute("listID", classification.listId())
                    .attribute("listVersionID", classification.listVersionId());
        }
        product.add("ram:OriginTradeCountry").add("ram:ID", item.originCountry());
    }

    private static void price(XmlElement agreement, PriceDetails price) {
        if (price == null) {
            return;
        }
        if (price.grossPrice() != null) {
            XmlElement gross = agreement.add("ram:GrossPriceProductTradePrice");
            gross.add("ram:ChargeAmount", plain(price.grossPrice()));
            quantity(gross, "ram:BasisQuantity", price.baseQuantity(), price.baseQuantityUnitCode());
            if (price.discount() != null) {
                XmlElement discount = gross.add("ram:AppliedTradeAllowanceCharge");
                discount.add("ram:ChargeIndicator").add("udt:Indicator", "false");
                discount.add("ram:ActualAmount", plain(price.discount()));
            }
        }
        XmlElement net = agreement.add("ram:NetPriceProductTradePrice");
        net.add("ram:ChargeAmount", plain(price.netPrice()));
        quantity(net, "ram:BasisQuantity", price.baseQuantity(), price.baseQuantityUnitCode());
    }

    // ---- agreement: parties and references ----

    private static void agreement(XmlElement agreement, Invoice invoice) {
        agreement.add("ram:BuyerReference", invoice.buyerReference());
        seller(agreement.add("ram:SellerTradeParty"), invoice.seller());
        buyer(agreement.add("ram:BuyerTradeParty"), invoice.buyer());
        taxRepresentative(agreement.add("ram:SellerTaxRepresentativeTradeParty"), invoice.sellerTaxRepresentative());
        agreement.add("ram:SellerOrderReferencedDocument").add("ram:IssuerAssignedID", invoice.salesOrderReference());
        agreement.add("ram:BuyerOrderReferencedDocument")
                .add("ram:IssuerAssignedID", invoice.purchaseOrderReference());
        agreement.add("ram:ContractReferencedDocument").add("ram:IssuerAssignedID", invoice.contractReference());
        for (AdditionalDocument document : invoice.additionalDocuments()) {
            XmlElement reference = agreement.add("ram:AdditionalReferencedDocument");
            reference.add("ram:IssuerAssignedID", document.reference());
            reference.add("ram:URIID", document.externalLocation());
            reference.add("ram:TypeCode", CiiNames.SUPPORTING_TYPE);
            reference.add("ram:Name", document.description());
            Attachment attachment = document.attachment();
            if (attachment != null) {
                reference.add("ram:AttachmentBinaryObject", Base64.getEncoder().encodeToString(attachment.content()))
                        .attribute("mimeCode", attachment.mimeCode() == null ? null : attachment.mimeCode().code())
                        .attribute("filename", attachment.filename());
            }
        }
        if (invoice.tenderOrLotReference() != null) {
            XmlElement reference = agreement.add("ram:AdditionalReferencedDocument");
            reference.add("ram:IssuerAssignedID", invoice.tenderOrLotReference());
            reference.add("ram:TypeCode", CiiNames.TENDER_TYPE);
        }
        Identifier object = invoice.invoicedObjectIdentifier();
        if (object != null) {
            XmlElement reference = agreement.add("ram:AdditionalReferencedDocument");
            reference.add("ram:IssuerAssignedID", object.value());
            reference.add("ram:TypeCode", CiiNames.OBJECT_TYPE);
            reference.add("ram:ReferenceTypeCode", object.schemeId());
        }
        if (invoice.projectReference() != null) {
            XmlElement project = agreement.add("ram:SpecifiedProcuringProject");
            project.add("ram:ID", invoice.projectReference());
            project.add("ram:Name", "Project reference");
        }
    }

    private static void seller(XmlElement party, Seller seller) {
        if (seller == null) {
            return;
        }
        identifiers(party, seller.identifiers());
        party.add("ram:Name", seller.name());
        party.add("ram:Description", seller.additionalLegalInformation());
        legalOrganization(party, seller.legalRegistrationIdentifier(), seller.tradingName());
        contact(party, seller.contact());
        address(party, seller.postalAddress());
        electronicAddress(party, seller.electronicAddress());
        taxRegistration(party, seller.vatIdentifier(), CiiNames.VAT_SCHEME);
        taxRegistration(party, seller.taxRegistrationIdentifier(), CiiNames.TAX_SCHEME);
    }

    private static void buyer(XmlElement party, Buyer buyer) {
        if (buyer == null) {
            return;
        }
        identifiers(party, single(buyer.identifier()));
        party.add("ram:Name", buyer.name());
        legalOrganization(party, buyer.legalRegistrationIdentifier(), buyer.tradingName());
        contact(party, buyer.contact());
        address(party, buyer.postalAddress());
        electronicAddress(party, buyer.electronicAddress());
        taxRegistration(party, buyer.vatIdentifier(), CiiNames.VAT_SCHEME);
    }

    private static void taxRepresentative(XmlElement party, SellerTaxRepresentative representative) {
        if (representative != null) {
            party.add("ram:Name", representative.name());
            address(party, representative.postalAddress());
            taxRegistration(party, representative.vatIdentifier(), CiiNames.VAT_SCHEME);
        }
    }

    private static List<Identifier> single(Identifier identifier) {
        return identifier == null ? Collections.<Identifier>emptyList() : Collections.singletonList(identifier);
    }

    /**
     * Identifiers without a scheme are written as ID, those with a scheme as GlobalID; all IDs come
     * first. An identifier with the scheme SEPA is a creditor identifier and belongs to the payment.
     */
    private static void identifiers(XmlElement party, List<Identifier> identifiers) {
        for (Identifier identifier : identifiers) {
            if (identifier.schemeId() == null) {
                party.add("ram:ID", identifier.value());
            }
        }
        for (Identifier identifier : identifiers) {
            if (identifier.schemeId() != null && !isCreditorIdentifier(identifier)) {
                party.add("ram:GlobalID", identifier.value()).attribute("schemeID", identifier.schemeId());
            }
        }
    }

    private static void legalOrganization(XmlElement party, Identifier registration, String tradingName) {
        XmlElement organization = party.add("ram:SpecifiedLegalOrganization");
        if (registration != null) {
            organization.add("ram:ID", registration.value()).attribute("schemeID", registration.schemeId());
        }
        organization.add("ram:TradingBusinessName", tradingName);
    }

    private static void contact(XmlElement party, Contact contact) {
        if (contact != null) {
            XmlElement defined = party.add("ram:DefinedTradeContact");
            defined.add("ram:PersonName", contact.contactPoint());
            defined.add("ram:TelephoneUniversalCommunication").add("ram:CompleteNumber", contact.telephone());
            defined.add("ram:EmailURIUniversalCommunication").add("ram:URIID", contact.email());
        }
    }

    private static void address(XmlElement party, PostalAddress address) {
        if (address != null) {
            XmlElement postal = party.add("ram:PostalTradeAddress");
            postal.add("ram:PostcodeCode", address.postCode());
            postal.add("ram:LineOne", address.addressLine1());
            postal.add("ram:LineTwo", address.addressLine2());
            postal.add("ram:LineThree", address.addressLine3());
            postal.add("ram:CityName", address.city());
            postal.add("ram:CountryID", address.countryCode());
            postal.add("ram:CountrySubDivisionName", address.countrySubdivision());
        }
    }

    private static void electronicAddress(XmlElement party, ElectronicAddress address) {
        if (address != null) {
            party.add("ram:URIUniversalCommunication").add("ram:URIID", address.value())
                    .attribute("schemeID", address.schemeId());
        }
    }

    private static void taxRegistration(XmlElement party, String identifier, String scheme) {
        party.add("ram:SpecifiedTaxRegistration").add("ram:ID", identifier).attribute("schemeID", scheme);
    }

    // ---- delivery (BG-13) ----

    private static void delivery(XmlElement trade, Invoice invoice) {
        DeliveryInformation delivery = invoice.delivery();
        if (delivery != null) {
            XmlElement shipTo = trade.add("ram:ShipToTradeParty");
            identifiers(shipTo, single(delivery.deliverToLocationIdentifier()));
            shipTo.add("ram:Name", delivery.deliverToPartyName());
            address(shipTo, delivery.deliverToAddress());
            dateTime(trade.add("ram:ActualDeliverySupplyChainEvent").add("ram:OccurrenceDateTime"), "udt",
                    delivery.actualDeliveryDate());
        }
        trade.add("ram:DespatchAdviceReferencedDocument")
                .add("ram:IssuerAssignedID", invoice.despatchAdviceReference());
        trade.add("ram:ReceivingAdviceReferencedDocument")
                .add("ram:IssuerAssignedID", invoice.receivingAdviceReference());
    }

    // ---- settlement: payment, VAT, allowances and charges, totals ----

    private static void settlement(XmlElement settlement, Invoice invoice) {
        PaymentInstructions payment = invoice.paymentInstructions();
        DirectDebit debit = payment == null ? null : payment.directDebit();
        String currency = invoice.currency() == null ? null : invoice.currency().code();
        settlement.add("ram:CreditorReferenceID", creditorIdentifier(invoice, debit));
        if (payment != null) {
            settlement.add("ram:PaymentReference", payment.remittanceInformation());
        }
        if (invoice.vatAccountingCurrency() != null) {
            settlement.add("ram:TaxCurrencyCode", invoice.vatAccountingCurrency().code());
        }
        settlement.add("ram:InvoiceCurrencyCode", currency);
        payee(settlement, invoice.payee());
        paymentMeans(settlement, payment);
        boolean first = true;
        for (VatBreakdown breakdown : invoice.vatBreakdowns()) {
            XmlElement tax = settlement.add("ram:ApplicableTradeTax");
            tax.add("ram:CalculatedAmount", plain(breakdown.taxAmount()));
            tax.add("ram:TypeCode", "VAT");
            tax.add("ram:ExemptionReason", breakdown.exemptionReason());
            tax.add("ram:BasisAmount", plain(breakdown.taxableAmount()));
            tax.add("ram:CategoryCode", code(breakdown.category()));
            tax.add("ram:ExemptionReasonCode", breakdown.exemptionReasonCode());
            // The VAT point date belongs to the whole invoice, and the binding allows it only once (CII-SR-461).
            if (first && invoice.vatPointDate() != null) {
                tax.add("ram:TaxPointDate").add("udt:DateString", DATE.format(invoice.vatPointDate()))
                        .attribute("format", CiiNames.DATE_FORMAT);
            }
            if (invoice.vatPointDateCode() != null) {
                tax.add("ram:DueDateTypeCode", invoice.vatPointDateCode().untdid2475Code());
            }
            tax.add("ram:RateApplicablePercent", plain(breakdown.rate()));
            first = false;
        }
        if (invoice.delivery() != null) {
            period(settlement, invoice.delivery().invoicingPeriod());
        }
        for (DocumentAllowanceCharge allowance : invoice.allowances()) {
            documentAllowanceCharge(settlement, false, allowance);
        }
        for (DocumentAllowanceCharge charge : invoice.charges()) {
            documentAllowanceCharge(settlement, true, charge);
        }
        XmlElement terms = settlement.add("ram:SpecifiedTradePaymentTerms");
        terms.add("ram:Description", invoice.paymentTerms());
        dateTime(terms.add("ram:DueDateDateTime"), "udt", invoice.paymentDueDate());
        if (debit != null) {
            terms.add("ram:DirectDebitMandateID", debit.mandateReference());
        }
        totals(settlement.add("ram:SpecifiedTradeSettlementHeaderMonetarySummation"), invoice, currency);
        if (invoice.precedingInvoices().size() > 1) {
            // EN16931 allows several (BG-3), but the CII D16B schema has room for one only.
            throw new InvoiceFormatException("A Cross Industry Invoice can refer to one preceding invoice (BG-3) "
                    + "only, but the invoice refers to " + invoice.precedingInvoices().size()
                    + ". Write it as UBL, or keep one reference.");
        }
        for (PrecedingInvoiceReference preceding : invoice.precedingInvoices()) {
            XmlElement reference = settlement.add("ram:InvoiceReferencedDocument");
            reference.add("ram:IssuerAssignedID", preceding.number());
            dateTime(reference.add("ram:FormattedIssueDateTime"), "qdt", preceding.issueDate());
        }
        settlement.add("ram:ReceivableSpecifiedTradeAccountingAccount")
                .add("ram:ID", invoice.buyerAccountingReference());
    }

    /** BT-90: from the direct debit, or else an identifier of the seller or payee with the scheme SEPA. */
    private static String creditorIdentifier(Invoice invoice, DirectDebit debit) {
        if (debit != null && debit.creditorIdentifier() != null) {
            return debit.creditorIdentifier();
        }
        if (invoice.payee() != null && isCreditorIdentifier(invoice.payee().identifier())) {
            return invoice.payee().identifier().value();
        }
        if (invoice.seller() != null) {
            for (Identifier identifier : invoice.seller().identifiers()) {
                if (isCreditorIdentifier(identifier)) {
                    return identifier.value();
                }
            }
        }
        return null;
    }

    private static boolean isCreditorIdentifier(Identifier identifier) {
        return identifier != null && CiiNames.SEPA_SCHEME.equals(identifier.schemeId());
    }

    private static void payee(XmlElement settlement, Payee payee) {
        if (payee != null) {
            XmlElement party = settlement.add("ram:PayeeTradeParty");
            identifiers(party, single(payee.identifier()));
            party.add("ram:Name", payee.name());
            legalOrganization(party, payee.legalRegistrationIdentifier(), null);
        }
    }

    /** One payment means element per credit transfer; card and direct debit go into the first. */
    private static void paymentMeans(XmlElement settlement, PaymentInstructions payment) {
        if (payment == null) {
            return;
        }
        List<CreditTransfer> transfers = payment.creditTransfers();
        int count = Math.max(1, transfers.size());
        for (int i = 0; i < count; i++) {
            XmlElement means = settlement.add("ram:SpecifiedTradeSettlementPaymentMeans");
            means.add("ram:TypeCode", payment.paymentMeansTypeCode());
            means.add("ram:Information", payment.paymentMeansText());
            if (i == 0 && payment.paymentCard() != null) {
                XmlElement card = means.add("ram:ApplicableTradeSettlementFinancialCard");
                card.add("ram:ID", payment.paymentCard().primaryAccountNumber());
                card.add("ram:CardholderName", payment.paymentCard().holderName());
            }
            if (i == 0 && payment.directDebit() != null) {
                means.add("ram:PayerPartyDebtorFinancialAccount")
                        .add("ram:IBANID", payment.directDebit().debitedAccountIdentifier());
            }
            if (i < transfers.size()) {
                CreditTransfer transfer = transfers.get(i);
                XmlElement account = means.add("ram:PayeePartyCreditorFinancialAccount");
                String identifier = transfer.accountIdentifier();
                boolean iban = identifier != null && looksLikeIban(identifier);
                account.add("ram:IBANID", iban ? identifier : null);
                account.add("ram:AccountName", transfer.accountName());
                account.add("ram:ProprietaryID", iban ? null : identifier);
                means.add("ram:PayeeSpecifiedCreditorFinancialInstitution")
                        .add("ram:BICID", transfer.serviceProviderIdentifier());
            }
        }
    }

    static boolean looksLikeIban(String identifier) {
        return IBAN_FORM.matcher(identifier.replace(" ", "").toUpperCase(Locale.ROOT)).matches();
    }

    private static void documentAllowanceCharge(XmlElement settlement, boolean charge, DocumentAllowanceCharge entry) {
        XmlElement element = allowanceCharge(settlement, charge, entry.percentage(), entry.baseAmount(),
                entry.amount(), entry.reasonCode(), entry.reason());
        XmlElement tax = element.add("ram:CategoryTradeTax");
        tax.add("ram:TypeCode", "VAT");
        tax.add("ram:CategoryCode", code(entry.vatCategory()));
        tax.add("ram:RateApplicablePercent", plain(entry.vatRate()));
    }

    private static XmlElement allowanceCharge(XmlElement parent, boolean charge, Percentage percentage, Amount base,
            Amount amount, String reasonCode, String reason) {
        XmlElement element = parent.add("ram:SpecifiedTradeAllowanceCharge");
        element.add("ram:ChargeIndicator").add("udt:Indicator", charge ? "true" : "false");
        element.add("ram:CalculationPercent", plain(percentage));
        element.add("ram:BasisAmount", plain(base));
        element.add("ram:ActualAmount", plain(amount));
        element.add("ram:ReasonCode", reasonCode);
        element.add("ram:Reason", reason);
        return element;
    }

    private static void totals(XmlElement summation, Invoice invoice, String currency) {
        DocumentTotals totals = invoice.totals();
        if (totals == null) {
            return;
        }
        summation.add("ram:LineTotalAmount", plain(totals.sumOfLineNetAmounts()));
        summation.add("ram:ChargeTotalAmount", plain(totals.sumOfCharges()));
        summation.add("ram:AllowanceTotalAmount", plain(totals.sumOfAllowances()));
        summation.add("ram:TaxBasisTotalAmount", plain(totals.totalWithoutVat()));
        summation.add("ram:TaxTotalAmount", plain(totals.totalVat())).attribute("currencyID", currency);
        if (invoice.vatAccountingCurrency() != null) {
            summation.add("ram:TaxTotalAmount", plain(totals.totalVatInAccountingCurrency()))
                    .attribute("currencyID", invoice.vatAccountingCurrency().code());
        }
        summation.add("ram:RoundingAmount", plain(totals.roundingAmount()));
        summation.add("ram:GrandTotalAmount", plain(totals.totalWithVat()));
        summation.add("ram:TotalPrepaidAmount", plain(totals.paidAmount()));
        summation.add("ram:DuePayableAmount", plain(totals.amountDueForPayment()));
    }

    // ---- small shared parts ----

    private static void period(XmlElement parent, Period period) {
        if (period != null) {
            XmlElement billing = parent.add("ram:BillingSpecifiedPeriod");
            dateTime(billing.add("ram:StartDateTime"), "udt", period.startDate());
            dateTime(billing.add("ram:EndDateTime"), "udt", period.endDate());
        }
    }

    private static void dateTime(XmlElement parent, String prefix, LocalDate date) {
        if (date != null) {
            parent.add(prefix + ":DateTimeString", DATE.format(date)).attribute("format", CiiNames.DATE_FORMAT);
        }
    }

    private static void quantity(XmlElement parent, String name, Quantity quantity, String unitCode) {
        if (quantity != null) {
            parent.add(name, quantity.toPlainString()).attribute("unitCode", unitCode);
        }
    }

    private static String plain(DecimalValue<?> value) {
        return value == null ? null : value.toPlainString();
    }

    private static String code(VatCategory category) {
        return category == null ? null : category.code();
    }
}
