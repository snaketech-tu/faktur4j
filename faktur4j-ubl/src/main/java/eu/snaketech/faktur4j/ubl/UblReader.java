package eu.snaketech.faktur4j.ubl;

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
import eu.snaketech.faktur4j.core.model.LineVatInformation;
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
import eu.snaketech.faktur4j.core.model.Specification;
import eu.snaketech.faktur4j.core.model.ThirdPartyPayment;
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
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Reads a UBL 2.1 invoice or credit note into the invoice model, following CEN/TS 16931-3-2.
 *
 * <p>The reader takes what the EN16931 core invoice model knows and ignores every other element.
 * Missing terms are no error: the invoice is returned as far as it is there, and
 * {@link eu.snaketech.faktur4j.core.rules.BusinessRules} report what is missing. Only a value that
 * the model cannot hold, such as an amount that is not a number, stops the reading.
 *
 * <p>Texts are read without the white space around them. The payment terms (BT-20) are the
 * exception and are read exactly as written, because XRechnung gives their line breaks a meaning.
 *
 * <p>UBL differs from the invoice model in a few places, and the reader bridges them as the
 * {@link UblWriter} does, the other way round:
 * <ul>
 *   <li>A party identifier with the scheme {@code SEPA}, of the payee or else of the seller, is the
 *       bank assigned creditor identifier (BT-90) and not an identifier of that party.</li>
 *   <li>A note that starts with a subject code between {@code #} characters, such as
 *       {@code #AAI#}, is split into the code (BT-21) and the text (BT-22). This is how the CEN
 *       binding reads a note of any UBL invoice, Peppol BIS included: its rule BR-CL-08 checks the
 *       three letters between the first two {@code #} against UNTDID 4451.</li>
 *   <li>The purchase order reference {@code NA} next to a sales order reference stands for no
 *       purchase order reference.</li>
 *   <li>Several payment means are read as one payment instruction with all their credit transfer
 *       accounts; the type code, the text and the remittance information come from the first
 *       payment means that has them.</li>
 *   <li>In a credit note, the additional document with the type code 50 is the project reference
 *       (BT-11), and the due date of the payment means is the payment due date (BT-9).</li>
 *   <li>Of the tax totals, the one in the document currency holds the VAT total (BT-110) and the
 *       VAT breakdown (BG-23), and one in another currency the VAT total in the accounting currency
 *       (BT-111), whatever their order.</li>
 * </ul>
 *
 * <p>A charge indicator is {@code true} or {@code 1} for a charge and {@code false} or {@code 0}
 * for an allowance; any other value, or none, stops the reading. So does a charge on the price of a
 * line, which the model cannot hold: the price allowance is the item price discount (BT-147), and
 * the CEN binding of XRechnung and Peppol forbids a price charge (PEPPOL-EN16931-R044). Elements of
 * other namespaces than those of UBL are ignored, so that an extension element cannot stand in for a
 * UBL element of the same name.
 *
 * <p>Input is treated as untrusted, see {@link XmlIo}. Instances are immutable and thread-safe.
 */
public final class UblReader {

    private static final UblReader INSTANCE = new UblReader();
    /** A subject code of UNTDID 4451 in front of a note, as the CEN binding of UBL reads it (BR-CL-08). */
    private static final Pattern CODED_NOTE = Pattern.compile("#([A-Z]{3})#(.*)", Pattern.DOTALL);

    private UblReader() {
    }

    /**
     * Returns the reader.
     *
     * @return the shared reader
     */
    public static UblReader create() {
        return INSTANCE;
    }

    /**
     * Reads an invoice from XML.
     *
     * @param xml the XML document
     * @return the invoice
     * @throws NullPointerException if the document is {@code null}
     * @throws InvoiceFormatException if the document is not well-formed XML, is not a UBL invoice
     *     or credit note, or holds a value that the model cannot hold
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
     * @throws InvoiceFormatException if the document is not well-formed XML, is not a UBL invoice
     *     or credit note, or holds a value that the model cannot hold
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
     * @throws InvoiceFormatException if the root is not a UBL invoice or credit note, or the
     *     document holds a value that the model cannot hold
     */
    public Invoice read(XmlElement root) {
        Objects.requireNonNull(root, "Root element must not be null");
        if (!isUbl(root)) {
            throw new InvoiceFormatException("The document is not a UBL invoice or credit note: its root element "
                    + "is " + root + (root.namespace() == null ? "" : " in the namespace " + root.namespace()) + ".");
        }
        return readInvoice(hasForeignElements(root) ? withoutForeignElements(root) : root);
    }

    private static Invoice readInvoice(XmlElement root) {
        boolean creditNote = UblNames.CREDIT_NOTE.equals(root.namespace());
        Invoice.Builder invoice = Invoice.builder();
        header(root, creditNote, invoice);
        references(root, creditNote, invoice);

        Parties parties = new Parties();
        XmlElement seller = root.find("AccountingSupplierParty", "Party");
        if (seller != null) {
            invoice.seller(seller(seller, parties));
        }
        XmlElement buyer = root.find("AccountingCustomerParty", "Party");
        if (buyer != null) {
            invoice.buyer(buyer(buyer));
        }
        XmlElement payee = root.child("PayeeParty");
        if (payee != null) {
            invoice.payee(payee(payee, parties));
        }
        XmlElement representative = root.find("TaxRepresentativeParty");
        if (representative != null) {
            invoice.sellerTaxRepresentative(SellerTaxRepresentative.builder()
                    .name(representative.textAt("PartyName", "Name"))
                    .vatIdentifier(taxIdentifier(representative, true))
                    .postalAddress(address(representative.child("PostalAddress")))
                    .build());
        }
        delivery(root, invoice);
        payment(root, creditNote, parties.creditorIdentifier(), invoice);
        // Line breaks have a meaning in the payment terms of an XRechnung (BR-DE-18).
        invoice.paymentTerms(paymentTerms(root));
        for (XmlElement element : root.children("AllowanceCharge")) {
            DocumentAllowanceCharge entry = documentAllowanceCharge(element);
            if (isCharge(element)) {
                invoice.addCharge(entry);
            } else {
                invoice.addAllowance(entry);
            }
        }
        CurrencyCode currency = value(root.child("DocumentCurrencyCode"), CurrencyCode::of);
        CurrencyCode taxCurrency = value(root.child("TaxCurrencyCode"), CurrencyCode::of);
        invoice.currency(currency);
        invoice.vatAccountingCurrency(taxCurrency);
        totals(root, currency, invoice);
        // The XRechnung extension, for invoices only, adds third party payments and sub invoice lines;
        // for any other invoice they have no meaning in EN16931 and are left out.
        String specification = root.textAt("CustomizationID");
        boolean extension = !creditNote && specification != null
                && Specification.XRECHNUNG_3_0_EXTENSION.equals(specification.trim());
        if (extension) {
            for (XmlElement prepaid : root.children("PrepaidPayment")) {
                invoice.addThirdPartyPayment(ThirdPartyPayment.of(prepaid.textAt("ID"),
                        value(prepaid.child("PaidAmount"), Amount::of), prepaid.textAt("InstructionID")));
            }
        }
        for (XmlElement line : root.children(creditNote ? "CreditNoteLine" : "InvoiceLine")) {
            lines(line, null, extension, invoice);
        }
        return invoice.build();
    }

    /**
     * Tells whether a parsed XML document is a UBL invoice or credit note.
     *
     * @param root the root element
     * @return {@code true} if the root element is {@code Invoice} or {@code CreditNote} in its UBL
     *     namespace
     * @throws NullPointerException if the root is {@code null}
     */
    public static boolean isUbl(XmlElement root) {
        return "Invoice".equals(root.localName()) && UblNames.INVOICE.equals(root.namespace())
                || "CreditNote".equals(root.localName()) && UblNames.CREDIT_NOTE.equals(root.namespace());
    }

    /** Tells whether an element below the root is in one of the namespaces of its UBL content. */
    private static boolean isOwn(XmlElement element) {
        String namespace = element.namespace();
        return UblNames.CBC.equals(namespace) || UblNames.CAC.equals(namespace);
    }

    /**
     * Tells whether a document holds an element of another namespace, such as the UBL extensions.
     * The elements are looked up by their local name, so such an element could stand in for a UBL
     * element; this check costs no allocation, and the copy without them is made only for a document
     * that needs it.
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

    // ---- header and references to other documents ----

    private static void header(XmlElement root, boolean creditNote, Invoice.Builder invoice) {
        String specification = root.textAt("CustomizationID");
        if (specification != null) {
            invoice.processControl(ProcessControl.of(specification, root.textAt("ProfileID")));
        }
        invoice.number(root.textAt("ID"));
        invoice.issueDate(date(root.child("IssueDate")));
        invoice.typeCode(root.textAt(creditNote ? "CreditNoteTypeCode" : "InvoiceTypeCode"));
        invoice.vatPointDate(date(root.child("TaxPointDate")));
        if (!creditNote) {
            invoice.paymentDueDate(date(root.child("DueDate")));
        }
        for (XmlElement note : root.children("Note")) {
            if (note.text() != null) {
                invoice.addNote(note(note.text()));
            }
        }
        invoice.buyerAccountingReference(root.textAt("AccountingCost"));
        invoice.buyerReference(root.textAt("BuyerReference"));
        XmlElement pointCode = root.find("InvoicePeriod", "DescriptionCode");
        if (pointCode != null && pointCode.text() != null) {
            VatPointDateCode code = VatPointDateCode.fromUntdid2005(pointCode.text());
            if (code == null) {
                throw new InvoiceFormatException("The VAT point date code '" + pointCode.text() + "' in "
                        + pointCode + " is not one of 3, 35 and 432.");
            }
            invoice.vatPointDateCode(code);
        }
    }

    private static InvoiceNote note(String text) {
        Matcher coded = CODED_NOTE.matcher(text);
        return coded.matches() ? InvoiceNote.of(coded.group(2).trim(), coded.group(1)) : InvoiceNote.of(text);
    }

    private static void references(XmlElement root, boolean creditNote, Invoice.Builder invoice) {
        String salesOrder = root.textAt("OrderReference", "SalesOrderID");
        String purchaseOrder = root.textAt("OrderReference", "ID");
        invoice.salesOrderReference(salesOrder);
        invoice.purchaseOrderReference(salesOrder != null && UblNames.NO_ORDER.equals(purchaseOrder)
                ? null : purchaseOrder);
        for (XmlElement billing : root.children("BillingReference")) {
            XmlElement reference = billing.child("InvoiceDocumentReference");
            if (reference != null && reference.textAt("ID") != null) {
                invoice.addPrecedingInvoice(PrecedingInvoiceReference.of(reference.textAt("ID"),
                        date(reference.child("IssueDate"))));
            }
        }
        invoice.despatchAdviceReference(root.textAt("DespatchDocumentReference", "ID"));
        invoice.receivingAdviceReference(root.textAt("ReceiptDocumentReference", "ID"));
        invoice.tenderOrLotReference(root.textAt("OriginatorDocumentReference", "ID"));
        invoice.contractReference(root.textAt("ContractDocumentReference", "ID"));
        String project = root.textAt("ProjectReference", "ID");
        for (XmlElement reference : root.children("AdditionalDocumentReference")) {
            String type = reference.textAt("DocumentTypeCode");
            XmlElement id = reference.child("ID");
            if (UblNames.OBJECT_TYPE.equals(type)) {
                invoice.invoicedObjectIdentifier(identifier(id));
            } else if (creditNote && UblNames.PROJECT_TYPE.equals(type) && project == null) {
                project = id == null ? null : id.text();
            } else {
                invoice.addAdditionalDocument(AdditionalDocument.builder()
                        .reference(id == null ? null : id.text())
                        .description(reference.textAt("DocumentDescription"))
                        .externalLocation(reference.textAt("Attachment", "ExternalReference", "URI"))
                        .attachment(attachment(reference.find("Attachment", "EmbeddedDocumentBinaryObject")))
                        .build());
            }
        }
        invoice.projectReference(project);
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

    // ---- parties ----

    /** What the parties tell about the payment: UBL keeps the creditor identifier (BT-90) there. */
    private static final class Parties {

        private String sellerCreditorIdentifier;
        private String payeeCreditorIdentifier;

        /** The identifier of the payee wins, as the payee is the one who collects the money. */
        String creditorIdentifier() {
            return payeeCreditorIdentifier != null ? payeeCreditorIdentifier : sellerCreditorIdentifier;
        }
    }

    private static Seller seller(XmlElement party, Parties parties) {
        XmlElement legal = party.child("PartyLegalEntity");
        Seller.Builder seller = Seller.builder()
                .name(legal == null ? null : legal.textAt("RegistrationName"))
                .tradingName(party.textAt("PartyName", "Name"))
                .legalRegistrationIdentifier(legal == null ? null : identifier(legal.child("CompanyID")))
                .additionalLegalInformation(legal == null ? null : legal.textAt("CompanyLegalForm"))
                .vatIdentifier(taxIdentifier(party, true))
                .taxRegistrationIdentifier(taxIdentifier(party, false))
                .electronicAddress(electronicAddress(party))
                .postalAddress(address(party.child("PostalAddress")))
                .contact(contact(party.child("Contact")));
        for (XmlElement identification : party.children("PartyIdentification")) {
            XmlElement id = identification.child("ID");
            if (id == null || id.text() == null) {
                continue;
            }
            if (UblNames.SEPA_SCHEME.equals(id.attribute("schemeID"))) {
                parties.sellerCreditorIdentifier = id.text();
            } else {
                seller.addIdentifier(identifier(id));
            }
        }
        return seller.build();
    }

    private static Buyer buyer(XmlElement party) {
        XmlElement legal = party.child("PartyLegalEntity");
        return Buyer.builder()
                .name(legal == null ? null : legal.textAt("RegistrationName"))
                .tradingName(party.textAt("PartyName", "Name"))
                .identifier(identifier(party.find("PartyIdentification", "ID")))
                .legalRegistrationIdentifier(legal == null ? null : identifier(legal.child("CompanyID")))
                .vatIdentifier(taxIdentifier(party, true))
                .electronicAddress(electronicAddress(party))
                .postalAddress(address(party.child("PostalAddress")))
                .contact(contact(party.child("Contact")))
                .build();
    }

    private static Payee payee(XmlElement party, Parties parties) {
        Payee.Builder payee = Payee.builder()
                .name(party.textAt("PartyName", "Name"))
                .legalRegistrationIdentifier(identifier(party.find("PartyLegalEntity", "CompanyID")));
        boolean identified = false;
        for (XmlElement identification : party.children("PartyIdentification")) {
            XmlElement id = identification.child("ID");
            if (id == null || id.text() == null) {
                continue;
            }
            if (UblNames.SEPA_SCHEME.equals(id.attribute("schemeID"))) {
                parties.payeeCreditorIdentifier = id.text();
            } else if (!identified) {
                payee.identifier(identifier(id));
                identified = true;
            }
        }
        return payee.build();
    }

    /**
     * The company identifier of a tax scheme of a party: the one of the scheme {@code VAT}, or the
     * first of any other scheme, which is the tax registration identifier (BT-32).
     */
    private static String taxIdentifier(XmlElement party, boolean vat) {
        for (XmlElement scheme : party.children("PartyTaxScheme")) {
            if (vat == UblNames.VAT_SCHEME.equalsIgnoreCase(scheme.textAt("TaxScheme", "ID"))
                    && scheme.textAt("CompanyID") != null) {
                return scheme.textAt("CompanyID");
            }
        }
        return null;
    }

    private static ElectronicAddress electronicAddress(XmlElement party) {
        XmlElement endpoint = party.child("EndpointID");
        return endpoint == null || endpoint.text() == null ? null
                : ElectronicAddress.of(endpoint.text(), endpoint.attribute("schemeID"));
    }

    private static Identifier identifier(XmlElement element) {
        return element == null || element.text() == null ? null
                : Identifier.of(element.text(), element.attribute("schemeID"));
    }

    private static Contact contact(XmlElement contact) {
        if (contact == null) {
            return null;
        }
        return Contact.builder()
                .contactPoint(contact.textAt("Name"))
                .telephone(contact.textAt("Telephone"))
                .email(contact.textAt("ElectronicMail"))
                .build();
    }

    private static PostalAddress address(XmlElement address) {
        if (address == null) {
            return null;
        }
        return PostalAddress.builder()
                .addressLine1(address.textAt("StreetName"))
                .addressLine2(address.textAt("AdditionalStreetName"))
                .addressLine3(address.textAt("AddressLine", "Line"))
                .city(address.textAt("CityName"))
                .postCode(address.textAt("PostalZone"))
                .countrySubdivision(address.textAt("CountrySubentity"))
                .countryCode(address.textAt("Country", "IdentificationCode"))
                .build();
    }

    // ---- delivery (BG-13) ----

    private static void delivery(XmlElement root, Invoice.Builder invoice) {
        Period invoicingPeriod = period(root.child("InvoicePeriod"));
        XmlElement element = root.child("Delivery");
        if (invoicingPeriod == null && element == null) {
            return;
        }
        DeliveryInformation.Builder delivery = DeliveryInformation.builder().invoicingPeriod(invoicingPeriod);
        if (element != null) {
            delivery.actualDeliveryDate(date(element.child("ActualDeliveryDate")))
                    .deliverToLocationIdentifier(identifier(element.find("DeliveryLocation", "ID")))
                    .deliverToAddress(address(element.find("DeliveryLocation", "Address")))
                    .deliverToPartyName(element.textAt("DeliveryParty", "PartyName", "Name"));
        }
        invoice.delivery(delivery.build());
    }

    // ---- payment (BG-16) ----

    private static void payment(XmlElement root, boolean creditNote, String creditorIdentifier,
            Invoice.Builder invoice) {
        List<XmlElement> means = root.children("PaymentMeans");
        if (means.isEmpty() && creditorIdentifier == null) {
            return;
        }
        PaymentInstructions.Builder payment = PaymentInstructions.builder();
        String code = null;
        String text = null;
        String remittance = null;
        String mandate = null;
        String debited = null;
        PaymentCard card = null;
        LocalDate due = null;
        for (XmlElement entry : means) {
            XmlElement meansCode = entry.child("PaymentMeansCode");
            if (code == null && meansCode != null) {
                code = meansCode.text();
            }
            if (text == null && meansCode != null) {
                text = meansCode.attribute("name");
            }
            if (remittance == null) {
                remittance = entry.textAt("PaymentID");
            }
            if (due == null) {
                due = date(entry.child("PaymentDueDate"));
            }
            XmlElement cardAccount = entry.child("CardAccount");
            if (card == null && cardAccount != null && cardAccount.textAt("PrimaryAccountNumberID") != null) {
                card = PaymentCard.of(cardAccount.textAt("PrimaryAccountNumberID"),
                        cardAccount.textAt("HolderName"));
            }
            XmlElement account = entry.child("PayeeFinancialAccount");
            if (account != null) {
                payment.addCreditTransfer(CreditTransfer.builder()
                        .accountIdentifier(account.textAt("ID"))
                        .accountName(account.textAt("Name"))
                        .serviceProviderIdentifier(account.textAt("FinancialInstitutionBranch", "ID"))
                        .build());
            }
            XmlElement paymentMandate = entry.child("PaymentMandate");
            if (paymentMandate != null) {
                if (mandate == null) {
                    mandate = paymentMandate.textAt("ID");
                }
                if (debited == null) {
                    debited = paymentMandate.textAt("PayerFinancialAccount", "ID");
                }
            }
        }
        payment.paymentMeansTypeCode(code).paymentMeansText(text).remittanceInformation(remittance)
                .paymentCard(card);
        if (mandate != null || debited != null || creditorIdentifier != null) {
            payment.directDebit(DirectDebit.builder()
                    .mandateReference(mandate)
                    .creditorIdentifier(creditorIdentifier)
                    .debitedAccountIdentifier(debited)
                    .build());
        }
        invoice.paymentInstructions(payment.build());
        if (creditNote) {
            invoice.paymentDueDate(due);
        }
    }

    /**
     * The payment terms (BT-20): the notes of all cac:PaymentTerms, one per line, exactly as written,
     * because XRechnung gives their line breaks a meaning (BR-DE-18). UBL allows several terms and
     * notes; EN16931 has one text.
     */
    private static String paymentTerms(XmlElement root) {
        StringBuilder text = new StringBuilder();
        for (XmlElement terms : root.children("PaymentTerms")) {
            for (XmlElement note : terms.children("Note")) {
                String value = note.rawText();
                if (value == null || value.trim().isEmpty()) {
                    continue;
                }
                if (text.length() > 0 && text.charAt(text.length() - 1) != '\n') {
                    text.append('\n');
                }
                text.append(value);
            }
        }
        return text.length() == 0 ? null : text.toString();
    }

    // ---- allowances, charges, VAT and totals ----

    private static DocumentAllowanceCharge documentAllowanceCharge(XmlElement element) {
        XmlElement tax = element.child("TaxCategory");
        return DocumentAllowanceCharge.builder()
                .amount(value(element.child("Amount"), Amount::of))
                .baseAmount(value(element.child("BaseAmount"), Amount::of))
                .percentage(value(element.child("MultiplierFactorNumeric"), Percentage::of))
                .vatCategory(tax == null ? null : value(tax.child("ID"), VatCategory::of))
                .vatRate(tax == null ? null : value(tax.child("Percent"), Percentage::of))
                .reason(element.textAt("AllowanceChargeReason"))
                .reasonCode(element.textAt("AllowanceChargeReasonCode"))
                .build();
    }

    /**
     * Reads the VAT breakdown (BG-23) and the totals (BG-22). The tax total in the document currency
     * holds the VAT total (BT-110) and the breakdown; a tax total in another currency, or a second one
     * in the document currency, holds the VAT total in the accounting currency (BT-111), and its
     * subtotals, which are in that currency, are no part of the breakdown. The currency of a tax total
     * is the one of its tax amount, or else of its first subtotal; one without a currency counts as
     * the document currency.
     */
    private static void totals(XmlElement root, CurrencyCode currency, Invoice.Builder invoice) {
        XmlElement monetary = root.child("LegalMonetaryTotal");
        List<XmlElement> taxTotals = root.children("TaxTotal");
        DocumentTotals.Builder totals = DocumentTotals.builder();
        boolean invoiceCurrencySeen = false;
        boolean anyTaxAmount = false;
        for (XmlElement taxTotal : taxTotals) {
            XmlElement amount = taxTotal.child("TaxAmount");
            List<XmlElement> subtotals = taxTotal.children("TaxSubtotal");
            boolean hasAmount = amount != null && amount.text() != null;
            if (!hasAmount && subtotals.isEmpty()) {
                continue;
            }
            String id = currencyOf(amount != null ? amount : subtotals.get(0).child("TaxAmount"));
            boolean documentCurrency = !invoiceCurrencySeen
                    && (id == null || currency == null || currency.code().equals(id.trim()));
            if (!documentCurrency) {
                if (hasAmount) {
                    anyTaxAmount = true;
                    totals.totalVatInAccountingCurrency(value(amount, Amount::of));
                }
                continue;
            }
            invoiceCurrencySeen = true;
            for (XmlElement subtotal : subtotals) {
                XmlElement category = subtotal.child("TaxCategory");
                invoice.addVatBreakdown(VatBreakdown.builder()
                        .taxableAmount(value(subtotal.child("TaxableAmount"), Amount::of))
                        .taxAmount(value(subtotal.child("TaxAmount"), Amount::of))
                        .category(category == null ? null : value(category.child("ID"), VatCategory::of))
                        .rate(category == null ? null : value(category.child("Percent"), Percentage::of))
                        .exemptionReason(category == null ? null : category.textAt("TaxExemptionReason"))
                        .exemptionReasonCode(category == null ? null : category.textAt("TaxExemptionReasonCode"))
                        .build());
            }
            if (hasAmount) {
                anyTaxAmount = true;
                totals.totalVat(value(amount, Amount::of));
            }
        }
        if (monetary == null && !anyTaxAmount) {
            return;
        }
        if (monetary != null) {
            totals.sumOfLineNetAmounts(value(monetary.child("LineExtensionAmount"), Amount::of))
                    .totalWithoutVat(value(monetary.child("TaxExclusiveAmount"), Amount::of))
                    .totalWithVat(value(monetary.child("TaxInclusiveAmount"), Amount::of))
                    .sumOfAllowances(value(monetary.child("AllowanceTotalAmount"), Amount::of))
                    .sumOfCharges(value(monetary.child("ChargeTotalAmount"), Amount::of))
                    .paidAmount(value(monetary.child("PrepaidAmount"), Amount::of))
                    .roundingAmount(value(monetary.child("PayableRoundingAmount"), Amount::of))
                    .amountDueForPayment(value(monetary.child("PayableAmount"), Amount::of));
        }
        invoice.totals(totals.build());
    }

    private static String currencyOf(XmlElement amount) {
        return amount == null ? null : amount.attribute("currencyID");
    }

    // ---- lines (BG-25) ----

    /** Reads a line and, for the XRechnung extension, its sub invoice lines, which name it as their parent. */
    private static void lines(XmlElement element, String parent, boolean extension, Invoice.Builder invoice) {
        InvoiceLine line = line(element);
        invoice.addLine(parent == null ? line : line.toBuilder().parentIdentifier(parent).build());
        if (extension) {
            for (XmlElement sub : element.children("SubInvoiceLine")) {
                lines(sub, line.identifier(), true, invoice);
            }
        }
    }

    private static InvoiceLine line(XmlElement element) {
        InvoiceLine.Builder line = InvoiceLine.builder()
                .identifier(element.textAt("ID"))
                .note(element.textAt("Note"))
                .netAmount(value(element.child("LineExtensionAmount"), Amount::of))
                .buyerAccountingReference(element.textAt("AccountingCost"))
                .period(period(element.child("InvoicePeriod")))
                .orderLineReference(element.textAt("OrderLineReference", "LineID"));
        XmlElement quantity = element.child("InvoicedQuantity");
        if (quantity == null) {
            quantity = element.child("CreditedQuantity");
        }
        if (quantity != null) {
            line.quantity(value(quantity, Quantity::of));
            line.unitCode(quantity.attribute("unitCode"));
        }
        for (XmlElement reference : element.children("DocumentReference")) {
            if (UblNames.OBJECT_TYPE.equals(reference.textAt("DocumentTypeCode"))) {
                line.objectIdentifier(identifier(reference.child("ID")));
            }
        }
        for (XmlElement allowanceCharge : element.children("AllowanceCharge")) {
            LineAllowanceCharge entry = LineAllowanceCharge.builder()
                    .amount(value(allowanceCharge.child("Amount"), Amount::of))
                    .baseAmount(value(allowanceCharge.child("BaseAmount"), Amount::of))
                    .percentage(value(allowanceCharge.child("MultiplierFactorNumeric"), Percentage::of))
                    .reason(allowanceCharge.textAt("AllowanceChargeReason"))
                    .reasonCode(allowanceCharge.textAt("AllowanceChargeReasonCode"))
                    .build();
            if (isCharge(allowanceCharge)) {
                line.addCharge(entry);
            } else {
                line.addAllowance(entry);
            }
        }
        XmlElement item = element.child("Item");
        if (item != null) {
            if (describesItem(item)) {
                line.item(item(item));
            }
            XmlElement tax = item.child("ClassifiedTaxCategory");
            if (tax != null && tax.textAt("ID") != null) {
                line.vat(LineVatInformation.of(value(tax.child("ID"), VatCategory::of),
                        value(tax.child("Percent"), Percentage::of)));
            }
        }
        line.price(price(element.child("Price")));
        return line.build();
    }

    /** UBL keeps the VAT of a line (BG-30) in the item; an item with nothing else is no item (BG-31). */
    private static boolean describesItem(XmlElement item) {
        for (XmlElement child : item.children()) {
            if (!"ClassifiedTaxCategory".equals(child.localName())) {
                return true;
            }
        }
        return false;
    }

    private static ItemInformation item(XmlElement element) {
        ItemInformation.Builder item = ItemInformation.builder()
                .name(element.textAt("Name"))
                .description(element.textAt("Description"))
                .buyersIdentifier(element.textAt("BuyersItemIdentification", "ID"))
                .sellersIdentifier(element.textAt("SellersItemIdentification", "ID"))
                .standardIdentifier(identifier(element.find("StandardItemIdentification", "ID")))
                .originCountry(element.textAt("OriginCountry", "IdentificationCode"));
        for (XmlElement classification : element.children("CommodityClassification")) {
            XmlElement code = classification.child("ItemClassificationCode");
            if (code != null && code.text() != null) {
                item.addClassification(ItemClassification.of(code.text(), code.attribute("listID"),
                        code.attribute("listVersionID")));
            }
        }
        for (XmlElement property : element.children("AdditionalItemProperty")) {
            if (property.textAt("Name") != null) {
                item.addAttribute(ItemAttribute.of(property.textAt("Name"), property.textAt("Value")));
            }
        }
        return item.build();
    }

    private static PriceDetails price(XmlElement element) {
        if (element == null || element.children().isEmpty()) {
            return null;
        }
        PriceDetails.Builder price = PriceDetails.builder()
                .netPrice(value(element.child("PriceAmount"), UnitPrice::of));
        XmlElement base = element.child("BaseQuantity");
        if (base != null) {
            price.baseQuantity(value(base, Quantity::of));
            price.baseQuantityUnitCode(base.attribute("unitCode"));
        }
        for (XmlElement allowanceCharge : element.children("AllowanceCharge")) {
            if (isCharge(allowanceCharge)) {
                throw new InvoiceFormatException("A line price has a charge (cbc:ChargeIndicator true), which the "
                        + "invoice model cannot hold: the price allowance is the item price discount (BT-147), and a "
                        + "charge on the price is not allowed (PEPPOL-EN16931-R044).");
            }
        }
        XmlElement allowance = element.child("AllowanceCharge");
        if (allowance != null) {
            UnitPrice discount = value(allowance.child("Amount"), UnitPrice::of);
            UnitPrice gross = value(allowance.child("BaseAmount"), UnitPrice::of);
            // The schema requires the amount, so a gross price without a discount is written with a
            // discount of zero; that zero is no discount (BT-147).
            price.discount(gross != null && discount != null && discount.isZero() ? null : discount);
            price.grossPrice(gross);
        }
        return price.build();
    }

    // ---- small shared parts ----

    /** Reads the xs:boolean of a charge indicator, which tells a charge from an allowance. */
    private static boolean isCharge(XmlElement allowanceCharge) {
        String indicator = allowanceCharge.textAt("ChargeIndicator");
        if ("true".equals(indicator) || "1".equals(indicator)) {
            return true;
        }
        if ("false".equals(indicator) || "0".equals(indicator)) {
            return false;
        }
        throw new InvoiceFormatException(indicator == null
                ? "An allowance or charge in " + allowanceCharge + " has no <cbc:ChargeIndicator>, so it cannot be "
                        + "told whether it is an allowance or a charge."
                : "The charge indicator '" + indicator + "' in " + allowanceCharge
                        + " is not one of true, false, 1 and 0.");
    }

    private static Period period(XmlElement period) {
        if (period == null) {
            return null;
        }
        LocalDate start = date(period.child("StartDate"));
        LocalDate end = date(period.child("EndDate"));
        return start == null && end == null ? null : Period.of(start, end);
    }

    /** Reads an {@code xs:date}; a time zone behind the date, which XML Schema allows, is dropped. */
    private static LocalDate date(XmlElement element) {
        if (element == null || element.text() == null) {
            return null;
        }
        try {
            return LocalDate.parse(element.text(), DateTimeFormatter.ISO_DATE);
        } catch (DateTimeParseException e) {
            throw new InvoiceFormatException("The date '" + element.text() + "' in " + element
                    + " is not a date of the form CCYY-MM-DD.", e);
        }
    }

    private static <T> T value(XmlElement element, Function<String, T> parser) {
        return XmlValues.value(element, parser);
    }
}
