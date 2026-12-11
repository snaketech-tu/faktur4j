package eu.snaketech.faktur4j.cii;

import eu.snaketech.faktur4j.core.io.InvoiceFormatException;
import eu.snaketech.faktur4j.core.io.XmlElement;
import eu.snaketech.faktur4j.core.io.XmlIo;
import eu.snaketech.faktur4j.core.io.XmlValues;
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
import eu.snaketech.faktur4j.core.model.LineSubtype;
import eu.snaketech.faktur4j.core.model.LineVatInformation;
import eu.snaketech.faktur4j.core.model.LogisticsServiceCharge;
import eu.snaketech.faktur4j.core.model.MimeCode;
import eu.snaketech.faktur4j.core.model.Payee;
import eu.snaketech.faktur4j.core.model.PaymentCard;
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
import eu.snaketech.faktur4j.core.model.VatPointDateCode;
import eu.snaketech.faktur4j.core.types.Amount;
import eu.snaketech.faktur4j.core.types.CurrencyCode;
import eu.snaketech.faktur4j.core.types.Percentage;
import eu.snaketech.faktur4j.core.types.Quantity;
import eu.snaketech.faktur4j.core.types.UnitPrice;
import java.io.ByteArrayInputStream;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.function.Function;

/**
 * Reads a Cross Industry Invoice (CII D16B) into the invoice model, following CEN/TS 16931-3-3.
 *
 * <p>The reader takes what the EN16931 core invoice model knows and ignores every other element,
 * so files of the EXTENDED profile of ZUGFeRD are read without their extensions. Missing terms are
 * no error: the invoice is returned as far as it is there, and
 * {@link eu.snaketech.faktur4j.core.rules.BusinessRules} report what is missing. Only a value that
 * the model cannot hold, such as an amount that is not a number, stops the reading.
 *
 * <p>Texts are read without the white space around them. The payment terms (BT-20) are the
 * exception and are read exactly as written, because XRechnung gives their line breaks a meaning.
 *
 * <p>Where CII allows more than the model holds, the reader combines. Several payment terms, as the
 * EXTENDED profile uses them for a net term next to a cash discount term, become one payment terms
 * text (BT-20), one description per line; the due date (BT-9) is the latest date of the terms
 * without a cash discount (of all terms only when each has a discount); the mandate (BT-89) is the
 * first one given. Of several SpecifiedTradeSettlementPaymentMeans, the first code and text
 * (BT-81, BT-82) count, and the accounts of all are read. The price discounts of a line are added up
 * into one item price discount (BT-147). A surcharge on the gross price, which EXTENDED allows,
 * has no place in the model: for a line with one, the gross price and the discount are left out
 * and only the net price (BT-146), which includes the surcharge, is read.
 *
 * <p>Of the VAT totals, the one in the invoice currency is BT-110 and one in another currency is
 * the VAT total in the accounting currency (BT-111), whatever their order. A charge indicator is
 * {@code true} or {@code 1} for a charge and {@code false} or {@code 0} for an allowance; any other
 * value, or none, stops the reading. Elements of other namespaces than those of CII are ignored, so
 * that an extension element cannot stand in for a CII element of the same name.
 *
 * <p>Input is treated as untrusted, see {@link XmlIo}. Instances are immutable and thread-safe.
 */
public final class CiiReader {

    private static final CiiReader INSTANCE = new CiiReader();
    private static final DateTimeFormatter BASIC_DATE = DateTimeFormatter.BASIC_ISO_DATE;

    private CiiReader() {
    }

    /**
     * Returns the reader.
     *
     * @return the shared reader
     */
    public static CiiReader create() {
        return INSTANCE;
    }

    /**
     * Reads an invoice from XML.
     *
     * @param xml the XML document
     * @return the invoice
     * @throws NullPointerException if the document is {@code null}
     * @throws InvoiceFormatException if the document is not well-formed XML, is not a Cross
     *     Industry Invoice or holds a value that the model cannot hold
     */
    public Invoice read(byte[] xml) {
        Objects.requireNonNull(xml, "XML must not be null");
        return read(new ByteArrayInputStream(xml));
    }

    /**
     * Reads an invoice from an XML stream.
     *
     * @param in the XML document; it is read to its end but not closed
     * @return the invoice
     * @throws NullPointerException if the stream is {@code null}
     * @throws InvoiceFormatException if the document is not well-formed XML, is not a Cross
     *     Industry Invoice or holds a value that the model cannot hold
     * @throws UncheckedIOException if the stream cannot be read
     */
    public Invoice read(InputStream in) {
        return read(XmlIo.parse(in));
    }

    /**
     * Reads an invoice from a parsed XML document.
     *
     * @param root the root element
     * @return the invoice
     * @throws NullPointerException if the root is {@code null}
     * @throws InvoiceFormatException if the root is not a Cross Industry Invoice or the document
     *     holds a value that the model cannot hold
     */
    public Invoice read(XmlElement root) {
        Objects.requireNonNull(root, "Root element must not be null");
        if (!isCii(root)) {
            throw new InvoiceFormatException("The document is not a Cross Industry Invoice: its root element is "
                    + root + (root.namespace() == null ? "" : " in the namespace " + root.namespace()) + ".");
        }
        return readInvoice(hasForeignElements(root) ? withoutForeignElements(root) : root);
    }

    private static Invoice readInvoice(XmlElement root) {
        Invoice.Builder invoice = Invoice.builder();
        context(root.child("ExchangedDocumentContext"), invoice);
        header(root.child("ExchangedDocument"), invoice);
        XmlElement transaction = root.child("SupplyChainTradeTransaction");
        if (transaction != null) {
            for (XmlElement item : transaction.children("IncludedSupplyChainTradeLineItem")) {
                invoice.addLine(line(item));
            }
            XmlElement settlement = transaction.child("ApplicableHeaderTradeSettlement");
            agreement(transaction.child("ApplicableHeaderTradeAgreement"), invoice);
            delivery(transaction.child("ApplicableHeaderTradeDelivery"), settlement, invoice);
            settlement(settlement, invoice);
        }
        return invoice.build();
    }

    /**
     * Tells whether a parsed XML document is a Cross Industry Invoice.
     *
     * @param root the root element
     * @return {@code true} if the root element is {@code CrossIndustryInvoice} in the CII namespace
     * @throws NullPointerException if the root is {@code null}
     */
    public static boolean isCii(XmlElement root) {
        return "CrossIndustryInvoice".equals(root.localName()) && CiiNames.RSM.equals(root.namespace());
    }

    /** Tells whether an element is in one of the namespaces of CII. */
    private static boolean isOwn(XmlElement element) {
        String namespace = element.namespace();
        return CiiNames.RAM.equals(namespace) || CiiNames.UDT.equals(namespace) || CiiNames.RSM.equals(namespace)
                || CiiNames.QDT.equals(namespace);
    }

    /**
     * Tells whether a document holds an element of another namespace. The elements are looked up by
     * their local name, so such an element could stand in for a CII element; this check costs no
     * allocation, and the copy without them is made only for the rare document that needs it.
     */
    private static boolean hasForeignElements(XmlElement element) {
        for (XmlElement child : element.children()) {
            if (!isOwn(child) || hasForeignElements(child)) {
                return true;
            }
        }
        return false;
    }

    /** A copy of an element without the elements of other namespaces and their content. */
    private static XmlElement withoutForeignElements(XmlElement element) {
        XmlElement copy = XmlElement.of(element.name(), element.namespace()).text(element.rawText());
        for (Map.Entry<String, String> attribute : element.attributes().entrySet()) {
            copy.attribute(attribute.getKey(), attribute.getValue());
        }
        for (XmlElement child : element.children()) {
            if (isOwn(child)) {
                copy.add(withoutForeignElements(child));
            }
        }
        return copy;
    }

    private static void context(XmlElement context, Invoice.Builder invoice) {
        if (context == null) {
            return;
        }
        String specification = context.textAt("GuidelineSpecifiedDocumentContextParameter", "ID");
        String process = context.textAt("BusinessProcessSpecifiedDocumentContextParameter", "ID");
        if (specification != null) {
            invoice.processControl(ProcessControl.of(specification, process));
        }
    }

    private static void header(XmlElement document, Invoice.Builder invoice) {
        if (document == null) {
            return;
        }
        invoice.number(document.textAt("ID"));
        invoice.typeCode(document.textAt("TypeCode"));
        invoice.issueDate(date(document.child("IssueDateTime")));
        for (XmlElement note : document.children("IncludedNote")) {
            String content = note.textAt("Content");
            String subject = note.textAt("SubjectCode");
            if (content != null || subject != null) {
                // A subject without a text is kept, so that the business rules can report it (BR-FXEXT-01).
                invoice.addNote(InvoiceNote.of(content == null ? "" : content, subject));
            }
        }
    }

    // ---- lines (BG-25) ----

    private static InvoiceLine line(XmlElement item) {
        InvoiceLine.Builder line = InvoiceLine.builder();
        line.identifier(item.textAt("AssociatedDocumentLineDocument", "LineID"));
        line.parentIdentifier(item.textAt("AssociatedDocumentLineDocument", "ParentLineID"));
        String subtype = item.textAt("AssociatedDocumentLineDocument", "LineStatusReasonCode");
        if (subtype != null) {
            LineSubtype known = LineSubtype.forCode(subtype);
            if (known == null) {
                throw new InvoiceFormatException("The line subtype '" + subtype
                        + "' in <ram:LineStatusReasonCode> is not one of DETAIL, GROUP and INFORMATION.");
            }
            line.subtype(known);
        }
        line.note(item.textAt("AssociatedDocumentLineDocument", "IncludedNote", "Content"));
        // BT-X-9 and BT-X-10 of EXTENDED.
        line.noteContentCode(item.textAt("AssociatedDocumentLineDocument", "IncludedNote", "ContentCode"));
        line.noteSubjectCode(item.textAt("AssociatedDocumentLineDocument", "IncludedNote", "SubjectCode"));
        XmlElement product = item.child("SpecifiedTradeProduct");
        if (product != null) {
            line.item(item(product));
        }
        XmlElement agreement = item.child("SpecifiedLineTradeAgreement");
        if (agreement != null) {
            line.orderLineReference(agreement.textAt("BuyerOrderReferencedDocument", "LineID"));
            line.price(price(agreement));
        }
        XmlElement quantity = item.find("SpecifiedLineTradeDelivery", "BilledQuantity");
        if (quantity != null) {
            line.quantity(value(quantity, Quantity::of));
            line.unitCode(quantity.attribute("unitCode"));
        }
        XmlElement settlement = item.child("SpecifiedLineTradeSettlement");
        if (settlement == null) {
            return line.build();
        }
        XmlElement tax = settlement.child("ApplicableTradeTax");
        if (tax != null && tax.textAt("CategoryCode") != null) {
            LineVatInformation vat = LineVatInformation.of(VatCategory.of(tax.textAt("CategoryCode")),
                    value(tax.child("RateApplicablePercent"), Percentage::of));
            // BT-X-96 and BT-X-97 of EXTENDED.
            if (tax.textAt("ExemptionReason") != null || tax.textAt("ExemptionReasonCode") != null) {
                vat = vat.withExemption(tax.textAt("ExemptionReason"), tax.textAt("ExemptionReasonCode"));
            }
            line.vat(vat);
        }
        line.period(period(settlement.child("BillingSpecifiedPeriod")));
        for (XmlElement element : settlement.children("SpecifiedTradeAllowanceCharge")) {
            LineAllowanceCharge entry = LineAllowanceCharge.builder()
                    .amount(value(element.child("ActualAmount"), Amount::of))
                    .baseAmount(value(element.child("BasisAmount"), Amount::of))
                    .percentage(value(element.child("CalculationPercent"), Percentage::of))
                    .reason(element.textAt("Reason"))
                    .reasonCode(element.textAt("ReasonCode"))
                    .build();
            if (isCharge(element)) {
                line.addCharge(entry);
            } else {
                line.addAllowance(entry);
            }
        }
        line.netAmount(value(settlement.find("SpecifiedTradeSettlementLineMonetarySummation", "LineTotalAmount"),
                Amount::of));
        for (XmlElement reference : settlement.children("AdditionalReferencedDocument")) {
            String id = reference.textAt("IssuerAssignedID");
            if (id != null && CiiNames.OBJECT_TYPE.equals(reference.textAt("TypeCode"))) {
                line.objectIdentifier(Identifier.of(id, reference.textAt("ReferenceTypeCode")));
            }
        }
        line.buyerAccountingReference(settlement.textAt("ReceivableSpecifiedTradeAccountingAccount", "ID"));
        return line.build();
    }

    private static ItemInformation item(XmlElement product) {
        ItemInformation.Builder item = ItemInformation.builder()
                .name(product.textAt("Name"))
                .description(product.textAt("Description"))
                .sellersIdentifier(product.textAt("SellerAssignedID"))
                .buyersIdentifier(product.textAt("BuyerAssignedID"))
                .standardIdentifier(identifier(product.child("GlobalID")))
                .originCountry(product.textAt("OriginTradeCountry", "ID"));
        for (XmlElement characteristic : product.children("ApplicableProductCharacteristic")) {
            String name = characteristic.textAt("Description");
            if (name != null) {
                ItemAttribute attribute = ItemAttribute.of(name, characteristic.textAt("Value"));
                // BT-X-11 of EXTENDED.
                String typeCode = characteristic.textAt("TypeCode");
                item.addAttribute(typeCode == null ? attribute : attribute.withTypeCode(typeCode));
            }
        }
        for (XmlElement classification : product.children("DesignatedProductClassification")) {
            XmlElement code = classification.child("ClassCode");
            if (code != null && code.text() != null) {
                item.addClassification(ItemClassification.of(code.text(), code.attribute("listID"),
                        code.attribute("listVersionID")));
            }
        }
        return item.build();
    }

    private static PriceDetails price(XmlElement agreement) {
        XmlElement net = agreement.child("NetPriceProductTradePrice");
        XmlElement gross = agreement.child("GrossPriceProductTradePrice");
        if (net == null && gross == null) {
            return null;
        }
        PriceDetails.Builder price = PriceDetails.builder();
        XmlElement basis = null;
        if (gross != null) {
            UnitPrice discount = null;
            boolean surcharge = false;
            for (XmlElement applied : gross.children("AppliedTradeAllowanceCharge")) {
                if (isCharge(applied)) {
                    surcharge = true;
                } else {
                    UnitPrice amount = value(applied.child("ActualAmount"), UnitPrice::of);
                    if (amount != null) {
                        discount = discount == null ? amount
                                : UnitPrice.of(discount.toBigDecimal().add(amount.toBigDecimal()));
                    }
                }
            }
            if (!surcharge) {
                // The model holds a price discount (BT-147) only; with a surcharge, the net price stands alone.
                price.grossPrice(value(gross.child("ChargeAmount"), UnitPrice::of));
                price.discount(discount);
            }
            basis = gross.child("BasisQuantity");
        }
        if (net != null) {
            price.netPrice(value(net.child("ChargeAmount"), UnitPrice::of));
            if (net.child("BasisQuantity") != null) {
                basis = net.child("BasisQuantity");
            }
        }
        if (basis != null) {
            price.baseQuantity(value(basis, Quantity::of));
            price.baseQuantityUnitCode(basis.attribute("unitCode"));
        }
        return price.build();
    }

    // ---- agreement: parties and references ----

    private static void agreement(XmlElement agreement, Invoice.Builder invoice) {
        if (agreement == null) {
            return;
        }
        invoice.buyerReference(agreement.textAt("BuyerReference"));
        XmlElement seller = agreement.child("SellerTradeParty");
        if (seller != null) {
            invoice.seller(seller(seller));
        }
        XmlElement buyer = agreement.child("BuyerTradeParty");
        if (buyer != null) {
            invoice.buyer(buyer(buyer));
        }
        XmlElement representative = agreement.child("SellerTaxRepresentativeTradeParty");
        if (representative != null) {
            invoice.sellerTaxRepresentative(SellerTaxRepresentative.builder()
                    .name(representative.textAt("Name"))
                    .vatIdentifier(taxRegistration(representative, CiiNames.VAT_SCHEME))
                    .postalAddress(address(representative.child("PostalTradeAddress")))
                    .build());
        }
        invoice.salesOrderReference(agreement.textAt("SellerOrderReferencedDocument", "IssuerAssignedID"));
        invoice.purchaseOrderReference(agreement.textAt("BuyerOrderReferencedDocument", "IssuerAssignedID"));
        invoice.contractReference(agreement.textAt("ContractReferencedDocument", "IssuerAssignedID"));
        invoice.projectReference(agreement.textAt("SpecifiedProcuringProject", "ID"));
        for (XmlElement reference : agreement.children("AdditionalReferencedDocument")) {
            String type = reference.textAt("TypeCode");
            String id = reference.textAt("IssuerAssignedID");
            if (CiiNames.TENDER_TYPE.equals(type)) {
                invoice.tenderOrLotReference(id);
            } else if (CiiNames.OBJECT_TYPE.equals(type)) {
                if (id != null) {
                    invoice.invoicedObjectIdentifier(Identifier.of(id, reference.textAt("ReferenceTypeCode")));
                }
            } else {
                invoice.addAdditionalDocument(AdditionalDocument.builder()
                        .reference(id)
                        .description(reference.textAt("Name"))
                        .externalLocation(reference.textAt("URIID"))
                        .attachment(attachment(reference.child("AttachmentBinaryObject")))
                        .build());
            }
        }
    }

    private static Attachment attachment(XmlElement binary) {
        byte[] content = XmlValues.base64(binary);
        if (content == null) {
            return null;
        }
        String mime = binary.attribute("mimeCode");
        return XmlValues.convert(binary, () -> Attachment.of(content, mime == null ? null : MimeCode.of(mime),
                binary.attribute("filename")));
    }

    private static Seller seller(XmlElement party) {
        Seller.Builder seller = Seller.builder()
                .name(party.textAt("Name"))
                .additionalLegalInformation(party.textAt("Description"))
                .tradingName(party.textAt("SpecifiedLegalOrganization", "TradingBusinessName"))
                .legalRegistrationIdentifier(identifier(party.find("SpecifiedLegalOrganization", "ID")))
                .vatIdentifier(taxRegistration(party, CiiNames.VAT_SCHEME))
                .taxRegistrationIdentifier(taxRegistration(party, CiiNames.TAX_SCHEME))
                .electronicAddress(electronicAddress(party))
                .postalAddress(address(party.child("PostalTradeAddress")))
                .contact(contact(party.child("DefinedTradeContact")));
        for (XmlElement id : party.children("ID")) {
            if (id.text() != null) {
                seller.addIdentifier(Identifier.of(id.text(), id.attribute("schemeID")));
            }
        }
        for (XmlElement id : party.children("GlobalID")) {
            if (id.text() != null) {
                seller.addIdentifier(Identifier.of(id.text(), id.attribute("schemeID")));
            }
        }
        return seller.build();
    }

    private static Buyer buyer(XmlElement party) {
        return Buyer.builder()
                .name(party.textAt("Name"))
                .tradingName(party.textAt("SpecifiedLegalOrganization", "TradingBusinessName"))
                .identifier(partyIdentifier(party))
                .legalRegistrationIdentifier(identifier(party.find("SpecifiedLegalOrganization", "ID")))
                .vatIdentifier(taxRegistration(party, CiiNames.VAT_SCHEME))
                .electronicAddress(electronicAddress(party))
                .postalAddress(address(party.child("PostalTradeAddress")))
                .contact(contact(party.child("DefinedTradeContact")))
                .build();
    }

    /** The identifier of a party that has at most one: its ID or, failing that, its GlobalID. */
    private static Identifier partyIdentifier(XmlElement party) {
        Identifier identifier = identifier(party.child("ID"));
        return identifier != null ? identifier : identifier(party.child("GlobalID"));
    }

    private static Identifier identifier(XmlElement element) {
        return element == null || element.text() == null ? null
                : Identifier.of(element.text(), element.attribute("schemeID"));
    }

    private static String taxRegistration(XmlElement party, String scheme) {
        for (XmlElement registration : party.children("SpecifiedTaxRegistration")) {
            XmlElement id = registration.child("ID");
            if (id != null && scheme.equals(id.attribute("schemeID"))) {
                return id.text();
            }
        }
        return null;
    }

    private static ElectronicAddress electronicAddress(XmlElement party) {
        XmlElement uri = party.find("URIUniversalCommunication", "URIID");
        return uri == null || uri.text() == null ? null : ElectronicAddress.of(uri.text(), uri.attribute("schemeID"));
    }

    private static PostalAddress address(XmlElement address) {
        if (address == null) {
            return null;
        }
        return PostalAddress.builder()
                .addressLine1(address.textAt("LineOne"))
                .addressLine2(address.textAt("LineTwo"))
                .addressLine3(address.textAt("LineThree"))
                .city(address.textAt("CityName"))
                .postCode(address.textAt("PostcodeCode"))
                .countrySubdivision(address.textAt("CountrySubDivisionName"))
                .countryCode(address.textAt("CountryID"))
                .build();
    }

    private static Contact contact(XmlElement contact) {
        if (contact == null) {
            return null;
        }
        String point = contact.textAt("PersonName");
        return Contact.builder()
                .contactPoint(point != null ? point : contact.textAt("DepartmentName"))
                .telephone(contact.textAt("TelephoneUniversalCommunication", "CompleteNumber"))
                .email(contact.textAt("EmailURIUniversalCommunication", "URIID"))
                .build();
    }

    // ---- delivery (BG-13) ----

    private static void delivery(XmlElement trade, XmlElement settlement, Invoice.Builder invoice) {
        Period invoicingPeriod = settlement == null ? null : period(settlement.child("BillingSpecifiedPeriod"));
        XmlElement shipTo = trade == null ? null : trade.child("ShipToTradeParty");
        LocalDate delivered = trade == null ? null
                : date(trade.find("ActualDeliverySupplyChainEvent", "OccurrenceDateTime"));
        if (trade != null) {
            invoice.despatchAdviceReference(trade.textAt("DespatchAdviceReferencedDocument", "IssuerAssignedID"));
            invoice.receivingAdviceReference(trade.textAt("ReceivingAdviceReferencedDocument", "IssuerAssignedID"));
        }
        if (invoicingPeriod == null && shipTo == null && delivered == null) {
            return;
        }
        DeliveryInformation.Builder delivery = DeliveryInformation.builder()
                .actualDeliveryDate(delivered)
                .invoicingPeriod(invoicingPeriod);
        if (shipTo != null) {
            delivery.deliverToPartyName(shipTo.textAt("Name"))
                    .deliverToLocationIdentifier(partyIdentifier(shipTo))
                    .deliverToAddress(address(shipTo.child("PostalTradeAddress")));
        }
        invoice.delivery(delivery.build());
    }

    // ---- settlement: payment, VAT, allowances and charges, totals ----

    private static void settlement(XmlElement settlement, Invoice.Builder invoice) {
        if (settlement == null) {
            return;
        }
        CurrencyCode currency = value(settlement.child("InvoiceCurrencyCode"), CurrencyCode::of);
        invoice.currency(currency);
        CurrencyCode taxCurrency = value(settlement.child("TaxCurrencyCode"), CurrencyCode::of);
        invoice.vatAccountingCurrency(taxCurrency);
        XmlElement payee = settlement.child("PayeeTradeParty");
        if (payee != null) {
            invoice.payee(Payee.builder()
                    .name(payee.textAt("Name"))
                    .identifier(partyIdentifier(payee))
                    .legalRegistrationIdentifier(identifier(payee.find("SpecifiedLegalOrganization", "ID")))
                    .build());
        }
        List<XmlElement> terms = settlement.children("SpecifiedTradePaymentTerms");
        invoice.paymentInstructions(payment(settlement, mandate(terms)));
        invoice.paymentTerms(paymentTerms(terms));
        invoice.paymentDueDate(dueDate(terms));
        for (XmlElement tax : settlement.children("ApplicableTradeTax")) {
            String category = tax.textAt("CategoryCode");
            invoice.addVatBreakdown(VatBreakdown.builder()
                    .taxableAmount(value(tax.child("BasisAmount"), Amount::of))
                    .taxAmount(value(tax.child("CalculatedAmount"), Amount::of))
                    .category(category == null ? null : VatCategory.of(category))
                    .rate(value(tax.child("RateApplicablePercent"), Percentage::of))
                    .exemptionReason(tax.textAt("ExemptionReason"))
                    .exemptionReasonCode(tax.textAt("ExemptionReasonCode"))
                    .build());
            XmlElement pointDate = tax.find("TaxPointDate", "DateString");
            if (pointDate != null && pointDate.text() != null) {
                invoice.vatPointDate(parseDate(pointDate));
            }
            String pointCode = tax.textAt("DueDateTypeCode");
            if (pointCode != null) {
                VatPointDateCode code = VatPointDateCode.fromUntdid2475(pointCode);
                if (code == null) {
                    throw new InvoiceFormatException("The VAT point date code '" + pointCode
                            + "' in <ram:DueDateTypeCode> is not one of 5, 29 and 72.");
                }
                invoice.vatPointDateCode(code);
            }
        }
        for (XmlElement element : settlement.children("SpecifiedTradeAllowanceCharge")) {
            String category = element.textAt("CategoryTradeTax", "CategoryCode");
            DocumentAllowanceCharge entry = DocumentAllowanceCharge.builder()
                    .amount(value(element.child("ActualAmount"), Amount::of))
                    .baseAmount(value(element.child("BasisAmount"), Amount::of))
                    .percentage(value(element.child("CalculationPercent"), Percentage::of))
                    .vatCategory(category == null ? null : VatCategory.of(category))
                    .vatRate(value(element.find("CategoryTradeTax", "RateApplicablePercent"), Percentage::of))
                    .reason(element.textAt("Reason"))
                    .reasonCode(element.textAt("ReasonCode"))
                    .vatExemptionReason(element.textAt("CategoryTradeTax", "ExemptionReason"))
                    .vatExemptionReasonCode(element.textAt("CategoryTradeTax", "ExemptionReasonCode"))
                    .build();
            if (isCharge(element)) {
                invoice.addCharge(entry);
            } else {
                invoice.addAllowance(entry);
            }
        }
        for (XmlElement element : settlement.children("SpecifiedLogisticsServiceCharge")) {
            invoice.addLogisticsServiceCharge(logisticsServiceCharge(element));
        }
        XmlElement summation = settlement.child("SpecifiedTradeSettlementHeaderMonetarySummation");
        if (summation != null) {
            invoice.totals(totals(summation, currency));
        }
        for (XmlElement reference : settlement.children("InvoiceReferencedDocument")) {
            String number = reference.textAt("IssuerAssignedID");
            if (number != null) {
                invoice.addPrecedingInvoice(PrecedingInvoiceReference.of(number,
                        date(reference.child("FormattedIssueDateTime"))));
            }
        }
        invoice.buyerAccountingReference(settlement.textAt("ReceivableSpecifiedTradeAccountingAccount", "ID"));
    }

    /** A logistics service charge of EXTENDED (BT-X-271 to BT-X-274). */
    private static LogisticsServiceCharge logisticsServiceCharge(XmlElement element) {
        String description = element.textAt("Description");
        Amount amount = value(element.child("AppliedAmount"), Amount::of);
        String category = element.textAt("AppliedTradeTax", "CategoryCode");
        if (description == null || amount == null || category == null) {
            throw new InvoiceFormatException("A <ram:SpecifiedLogisticsServiceCharge> needs a description, an "
                    + "applied amount and a VAT category code.");
        }
        LogisticsServiceCharge charge = LogisticsServiceCharge.of(description, amount, VatCategory.of(category),
                value(element.find("AppliedTradeTax", "RateApplicablePercent"), Percentage::of));
        String reason = element.textAt("AppliedTradeTax", "ExemptionReason");
        String reasonCode = element.textAt("AppliedTradeTax", "ExemptionReasonCode");
        return reason == null && reasonCode == null ? charge : charge.withVatExemption(reason, reasonCode);
    }

    /** The descriptions of all payment terms, one per line, in document order. */
    private static String paymentTerms(List<XmlElement> terms) {
        StringBuilder text = new StringBuilder();
        for (XmlElement entry : terms) {
            // Line breaks have a meaning in the payment terms of an XRechnung (BR-DE-18).
            String description = entry.rawTextAt("Description");
            if (description != null && !description.trim().isEmpty()) {
                // A description that already ends with a line break, as XRechnung asks for after each
                // #SKONTO# entry, needs no second one.
                if (text.length() > 0 && text.charAt(text.length() - 1) != '\n') {
                    text.append('\n');
                }
                text.append(description);
            }
        }
        return text.length() == 0 ? null : text.toString();
    }

    /**
     * The due date: the latest date of the terms without a cash discount. Only when every term has
     * a discount, the latest date of all terms. A discount deadline is never taken while there is a
     * term without a discount, even one without a date.
     */
    private static LocalDate dueDate(List<XmlElement> terms) {
        boolean netTerm = false;
        LocalDate net = null;
        LocalDate any = null;
        for (XmlElement entry : terms) {
            boolean discount = entry.child("ApplicableTradePaymentDiscountTerms") != null;
            netTerm |= !discount;
            LocalDate date = date(entry.child("DueDateDateTime"));
            if (date != null) {
                any = later(any, date);
                if (!discount) {
                    net = later(net, date);
                }
            }
        }
        return netTerm ? net : any;
    }

    private static LocalDate later(LocalDate current, LocalDate candidate) {
        return current == null || candidate.isAfter(current) ? candidate : current;
    }

    /** The first direct debit mandate reference of the payment terms. */
    private static String mandate(List<XmlElement> terms) {
        for (XmlElement entry : terms) {
            String mandate = entry.textAt("DirectDebitMandateID");
            if (mandate != null) {
                return mandate;
            }
        }
        return null;
    }

    private static PaymentInstructions payment(XmlElement settlement, String mandate) {
        List<XmlElement> means = settlement.children("SpecifiedTradeSettlementPaymentMeans");
        String creditor = settlement.textAt("CreditorReferenceID");
        String remittance = settlement.textAt("PaymentReference");
        if (means.isEmpty() && creditor == null && remittance == null && mandate == null) {
            return null;
        }
        PaymentInstructions.Builder payment = PaymentInstructions.builder().remittanceInformation(remittance);
        String debited = null;
        String typeCode = null;
        String text = null;
        for (XmlElement entry : means) {
            if (typeCode == null) {
                typeCode = entry.textAt("TypeCode");
            }
            if (text == null) {
                text = entry.textAt("Information");
            }
            XmlElement card = entry.child("ApplicableTradeSettlementFinancialCard");
            if (card != null && card.textAt("ID") != null) {
                payment.paymentCard(PaymentCard.of(card.textAt("ID"), card.textAt("CardholderName")));
            }
            if (entry.textAt("PayerPartyDebtorFinancialAccount", "IBANID") != null) {
                debited = entry.textAt("PayerPartyDebtorFinancialAccount", "IBANID");
            }
            XmlElement account = entry.child("PayeePartyCreditorFinancialAccount");
            String bic = entry.textAt("PayeeSpecifiedCreditorFinancialInstitution", "BICID");
            if (account != null || bic != null) {
                String iban = account == null ? null : account.textAt("IBANID");
                payment.addCreditTransfer(CreditTransfer.builder()
                        .accountIdentifier(iban != null || account == null ? iban : account.textAt("ProprietaryID"))
                        .accountName(account == null ? null : account.textAt("AccountName"))
                        .serviceProviderIdentifier(bic)
                        .build());
            }
        }
        payment.paymentMeansTypeCode(typeCode).paymentMeansText(text);
        if (mandate != null || creditor != null || debited != null) {
            payment.directDebit(DirectDebit.builder()
                    .mandateReference(mandate)
                    .creditorIdentifier(creditor)
                    .debitedAccountIdentifier(debited)
                    .build());
        }
        return payment.build();
    }

    /**
     * The VAT total in the invoice currency is BT-110 and one in another currency is BT-111, in any
     * order. A VAT total without a currency is BT-110 if it is the first, otherwise BT-111, as is a
     * second one in the invoice currency.
     */
    private static DocumentTotals totals(XmlElement summation, CurrencyCode currency) {
        DocumentTotals.Builder totals = DocumentTotals.builder()
                .sumOfLineNetAmounts(value(summation.child("LineTotalAmount"), Amount::of))
                .sumOfAllowances(value(summation.child("AllowanceTotalAmount"), Amount::of))
                .sumOfCharges(value(summation.child("ChargeTotalAmount"), Amount::of))
                .totalWithoutVat(value(summation.child("TaxBasisTotalAmount"), Amount::of))
                .totalWithVat(value(summation.child("GrandTotalAmount"), Amount::of))
                .paidAmount(value(summation.child("TotalPrepaidAmount"), Amount::of))
                .roundingAmount(value(summation.child("RoundingAmount"), Amount::of))
                .amountDueForPayment(value(summation.child("DuePayableAmount"), Amount::of));
        boolean invoiceCurrencySeen = false;
        for (XmlElement tax : summation.children("TaxTotalAmount")) {
            String id = tax.attribute("currencyID");
            boolean invoiceCurrency = id == null || currency == null || currency.code().equals(id.trim());
            if (invoiceCurrency && !invoiceCurrencySeen) {
                totals.totalVat(value(tax, Amount::of));
                invoiceCurrencySeen = true;
            } else {
                totals.totalVatInAccountingCurrency(value(tax, Amount::of));
            }
        }
        return totals.build();
    }

    // ---- small shared parts ----

    /** Reads the xs:boolean of a charge indicator, which tells a charge from an allowance. */
    private static boolean isCharge(XmlElement allowanceCharge) {
        String indicator = allowanceCharge.textAt("ChargeIndicator", "Indicator");
        if ("true".equals(indicator) || "1".equals(indicator)) {
            return true;
        }
        if ("false".equals(indicator) || "0".equals(indicator)) {
            return false;
        }
        throw new InvoiceFormatException(indicator == null
                ? "An allowance or charge in " + allowanceCharge + " has no <udt:Indicator> in <ram:ChargeIndicator>, "
                        + "so it cannot be told whether it is an allowance or a charge."
                : "The charge indicator '" + indicator + "' in " + allowanceCharge
                        + " is not one of true, false, 1 and 0.");
    }

    private static Period period(XmlElement period) {
        if (period == null) {
            return null;
        }
        LocalDate start = date(period.child("StartDateTime"));
        LocalDate end = date(period.child("EndDateTime"));
        return start == null && end == null ? null : Period.of(start, end);
    }

    /** Reads the date in the DateTimeString child of an element. */
    private static LocalDate date(XmlElement parent) {
        XmlElement text = parent == null ? null : parent.child("DateTimeString");
        return text == null || text.text() == null ? null : parseDate(text);
    }

    private static LocalDate parseDate(XmlElement element) {
        String text = element.text();
        try {
            return text.indexOf('-') >= 0 ? LocalDate.parse(text) : LocalDate.parse(text, BASIC_DATE);
        } catch (DateTimeParseException e) {
            throw new InvoiceFormatException("The date '" + text + "' in " + element
                    + " is not a date of the form CCYYMMDD.", e);
        }
    }

    private static <T> T value(XmlElement element, Function<String, T> parser) {
        return XmlValues.value(element, parser);
    }
}
