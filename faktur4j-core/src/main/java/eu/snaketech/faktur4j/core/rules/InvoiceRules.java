package eu.snaketech.faktur4j.core.rules;

import static eu.snaketech.faktur4j.core.rules.Findings.at;
import static eu.snaketech.faktur4j.core.rules.Findings.blank;
import static eu.snaketech.faktur4j.core.rules.Findings.given;

import eu.snaketech.faktur4j.core.codes.CodeLists;
import eu.snaketech.faktur4j.core.model.AdditionalDocument;
import eu.snaketech.faktur4j.core.model.Buyer;
import eu.snaketech.faktur4j.core.model.CreditTransfer;
import eu.snaketech.faktur4j.core.model.DeliveryInformation;
import eu.snaketech.faktur4j.core.model.DocumentAllowanceCharge;
import eu.snaketech.faktur4j.core.model.DocumentTotals;
import eu.snaketech.faktur4j.core.model.Identifier;
import eu.snaketech.faktur4j.core.model.Invoice;
import eu.snaketech.faktur4j.core.model.InvoiceLine;
import eu.snaketech.faktur4j.core.model.InvoiceNote;
import eu.snaketech.faktur4j.core.model.ItemAttribute;
import eu.snaketech.faktur4j.core.model.ItemClassification;
import eu.snaketech.faktur4j.core.model.ItemInformation;
import eu.snaketech.faktur4j.core.model.LineAllowanceCharge;
import eu.snaketech.faktur4j.core.model.LineSubtype;
import eu.snaketech.faktur4j.core.model.Payee;
import eu.snaketech.faktur4j.core.model.PaymentInstructions;
import eu.snaketech.faktur4j.core.model.Period;
import eu.snaketech.faktur4j.core.model.PostalAddress;
import eu.snaketech.faktur4j.core.model.PrecedingInvoiceReference;
import eu.snaketech.faktur4j.core.model.Seller;
import eu.snaketech.faktur4j.core.model.SellerTaxRepresentative;
import eu.snaketech.faktur4j.core.model.VatBreakdown;
import eu.snaketech.faktur4j.core.model.VatCategory;
import eu.snaketech.faktur4j.core.types.Amount;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/** The rules BR-01 to BR-65 and the BR-CO rules that are not calculations. */
final class InvoiceRules {

    /**
     * The card security standards allow at most the first six and the last four digits; like the
     * official artefacts, the rule counts characters, so only the digits that may be shown are given.
     */
    private static final int MAX_CARD_NUMBER_LENGTH = 10;

    private InvoiceRules() {
    }

    static void check(Invoice invoice, Findings findings, boolean extended) {
        header(invoice, findings);
        seller(invoice.seller(), findings);
        buyer(invoice.buyer(), findings);
        payeeAndTaxRepresentative(invoice, findings);
        delivery(invoice.delivery(), findings);
        payment(invoice.paymentInstructions(), findings);
        documentLevel(invoice.allowances(), "BG-20", "BT-92", "BT-95", "BT-97", "BR-31", "BR-32", "BR-33",
                "BR-CO-21", "allowance", findings);
        documentLevel(invoice.charges(), "BG-21", "BT-99", "BT-102", "BT-104", "BR-36", "BR-37", "BR-38",
                "BR-CO-22", "charge", findings);
        totals(invoice, findings);
        vatBreakdowns(invoice.vatBreakdowns(), findings);
        additionalDocuments(invoice.additionalDocuments(), findings);
        lines(invoice.lines(), extended, findings);
        if (extended) {
            subLines(invoice.lines(), findings);
            notes(invoice.notes(), findings);
            lineNotesAndAttributes(invoice.lines(), findings);
        }
    }

    /**
     * BR-FXEXT-02 of Factur-X EXTENDED: a line note with a subject code (BT-X-10) has a text
     * (BT-127) or a coded note (BT-X-9). The warning BR-FXEXT-04: the type code of an item attribute
     * (BT-X-11) comes from UNTDID 6313 or the Factur-X extension of it.
     */
    private static void lineNotesAndAttributes(List<InvoiceLine> lines, Findings findings) {
        for (int i = 0; i < lines.size(); i++) {
            InvoiceLine line = lines.get(i);
            String path = at("BG-25", i);
            if (!blank(line.noteSubjectCode()) && blank(line.note()) && blank(line.noteContentCode())) {
                findings.error("BR-FXEXT-02", path + "/BT-127", "A line note with a subject code (BT-X-10) must "
                        + "have a text (BT-127) or a coded note (BT-X-9).");
            }
            if (line.item() == null) {
                continue;
            }
            List<ItemAttribute> attributes = line.item().attributes();
            for (int j = 0; j < attributes.size(); j++) {
                String typeCode = attributes.get(j).typeCode();
                if (typeCode != null && !En16931CodeLists.allows("BR-FXEXT-04", typeCode.trim())) {
                    findings.warning("BR-FXEXT-04", path + "/BG-31/" + at("BG-32", j) + "/BT-X-11", "The item "
                            + "attribute type code '" + typeCode + "' should come from UNTDID 6313 or the Factur-X "
                            + "extension of it, so that the attribute can be processed without agreement.");
                }
            }
        }
    }

    /**
     * BR-FXEXT-01 of Factur-X EXTENDED: a note with a subject code (BT-21) must have a text (BT-22).
     * The coded note text BT-X-5 is not part of the model, so the text is required.
     */
    private static void notes(List<InvoiceNote> notes, Findings findings) {
        for (int i = 0; i < notes.size(); i++) {
            InvoiceNote note = notes.get(i);
            if (!blank(note.subjectCode()) && blank(note.text())) {
                findings.error("BR-FXEXT-01", at("BG-1", i) + "/BT-22", "An invoice note with a subject code (BT-21) "
                        + "must have a text.");
            }
        }
    }

    /**
     * BR-FXEXT-06, 08, 11 and 12 of Factur-X EXTENDED: a line with a parent line (BT-X-304) has a
     * subtype (BT-X-8), and the parent is a line of the invoice. The net amount of a GROUP line, if
     * given, is the sum of the net amounts of its DETAIL and GROUP sub-lines, and its GROUP
     * sub-lines then have a net amount.
     */
    private static void subLines(List<InvoiceLine> lines, Findings findings) {
        Set<String> identifiers = new HashSet<>();
        for (InvoiceLine line : lines) {
            if (!blank(line.identifier())) {
                identifiers.add(line.identifier().trim());
            }
        }
        for (int i = 0; i < lines.size(); i++) {
            InvoiceLine line = lines.get(i);
            if (blank(line.parentIdentifier())) {
                continue;
            }
            String path = at("BG-25", i);
            if (line.subtype() == null) {
                findings.error("BR-FXEXT-06", path + "/BT-X-8", "A line with a parent line (BT-X-304) must have a "
                        + "line subtype (BT-X-8).");
            }
            if (!identifiers.contains(line.parentIdentifier().trim())) {
                findings.error("BR-FXEXT-11", path + "/BT-X-304", "The parent line '" + line.parentIdentifier()
                        + "' must be the identifier (BT-126) of a line of the invoice.");
            }
        }
        for (int i = 0; i < lines.size(); i++) {
            InvoiceLine group = lines.get(i);
            if (group.subtype() == LineSubtype.GROUP && group.netAmount() != null && !blank(group.identifier())) {
                groupSum(group, at("BG-25", i), lines, findings);
            }
        }
    }

    private static void groupSum(InvoiceLine group, String path, List<InvoiceLine> lines, Findings findings) {
        Amount sum = Amount.ZERO;
        boolean complete = true;
        for (InvoiceLine child : lines) {
            if (child.parentIdentifier() == null || !child.parentIdentifier().trim().equals(group.identifier().trim())
                    || (child.subtype() != LineSubtype.DETAIL && child.subtype() != LineSubtype.GROUP)) {
                continue;
            }
            if (child.netAmount() == null) {
                complete = false;
                if (child.subtype() == LineSubtype.GROUP) {
                    findings.error("BR-FXEXT-12", path + "/BT-131", "The group line '" + group.identifier()
                            + "' has a net amount, so its group sub-line '" + child.identifier()
                            + "' must have one too.");
                }
            } else {
                sum = sum.plus(child.netAmount());
            }
        }
        if (!complete || !sum.equals(group.netAmount())) {
            findings.error("BR-FXEXT-08", path + "/BT-131", "The net amount " + group.netAmount()
                    + " of the group line '" + group.identifier() + "' must equal the sum of the net amounts of "
                    + "its DETAIL and GROUP sub-lines" + (complete ? ", which is " + sum : "") + ".");
        }
    }

    /**
     * BR-CO-25, which the Schematron of Factur-X EXTENDED checks: an amount due above zero needs a
     * payment due date (BT-9) or payment terms (BT-20).
     */
    static void paymentDue(Invoice invoice, Findings findings) {
        DocumentTotals totals = invoice.totals();
        if (totals != null && totals.amountDueForPayment() != null && totals.amountDueForPayment().signum() > 0
                && invoice.paymentDueDate() == null && blank(invoice.paymentTerms())) {
            findings.error("BR-CO-25", "BT-9", "An invoice with an amount due for payment above zero must have a "
                    + "payment due date (BT-9) or payment terms (BT-20).");
        }
    }

    private static void header(Invoice invoice, Findings findings) {
        if (invoice.processControl() == null || blank(invoice.processControl().specificationIdentifier())) {
            findings.error("BR-01", "BG-2/BT-24", "An invoice must have a specification identifier.");
        }
        if (blank(invoice.number())) {
            findings.error("BR-02", "BT-1", "An invoice must have an invoice number.");
        }
        if (invoice.issueDate() == null) {
            findings.error("BR-03", "BT-2", "An invoice must have an issue date.");
        }
        if (blank(invoice.typeCode())) {
            findings.error("BR-04", "BT-3", "An invoice must have an invoice type code.");
        }
        if (invoice.currency() == null) {
            findings.error("BR-05", "BT-5", "An invoice must have an invoice currency code.");
        }
        if (invoice.lines().isEmpty()) {
            findings.error("BR-16", "BG-25", "An invoice must have at least one line.");
        }
        List<PrecedingInvoiceReference> preceding = invoice.precedingInvoices();
        for (int i = 0; i < preceding.size(); i++) {
            if (blank(preceding.get(i).number())) {
                findings.error("BR-55", at("BG-3", i) + "/BT-25",
                        "A preceding invoice reference must name the preceding invoice.");
            }
        }
        if (invoice.vatPointDate() != null && invoice.vatPointDateCode() != null) {
            findings.error("BR-CO-03", "BT-7",
                    "The VAT point date and the VAT point date code must not both be given.");
        }
        if (invoice.delivery() != null) {
            period(invoice.delivery().invoicingPeriod(), "BG-13/BG-14", "BT-73", "BT-74", "BR-29", "BR-CO-19",
                    findings);
        }
    }

    private static void seller(Seller seller, Findings findings) {
        if (seller == null || blank(seller.name())) {
            findings.error("BR-06", "BG-4/BT-27", "An invoice must contain the seller name.");
        }
        PostalAddress address = seller == null ? null : seller.postalAddress();
        if (address == null) {
            findings.error("BR-08", "BG-4/BG-5", "An invoice must contain the seller postal address.");
        } else if (blank(address.countryCode())) {
            findings.error("BR-09", "BG-4/BG-5/BT-40", "The seller postal address must contain a country code.");
        }
        if (seller == null) {
            return;
        }
        if (seller.electronicAddress() != null && blank(seller.electronicAddress().schemeId())) {
            findings.error("BR-62", "BG-4/BT-34-1", "The seller electronic address must have a scheme identifier.");
        }
        if (!identifiesSeller(seller)) {
            findings.error("BR-CO-26", "BG-4/BT-31", "The seller must be identified by a seller identifier, a legal "
                    + "registration identifier or a VAT identifier, so that the buyer can recognise them.");
        }
        vatIdentifierPrefix(seller.vatIdentifier(), "BG-4/BT-31", "seller VAT identifier", findings);
    }

    /**
     * Seller identifiers with the scheme SEPA (a creditor identifier) do not count, as in the official
     * artefacts, and neither do blank ones.
     */
    private static boolean identifiesSeller(Seller seller) {
        if (!blank(seller.vatIdentifier()) || given(seller.legalRegistrationIdentifier())) {
            return true;
        }
        for (Identifier identifier : seller.identifiers()) {
            if (given(identifier) && !"SEPA".equals(identifier.schemeId())) {
                return true;
            }
        }
        return false;
    }

    private static void buyer(Buyer buyer, Findings findings) {
        if (buyer == null || blank(buyer.name())) {
            findings.error("BR-07", "BG-7/BT-44", "An invoice must contain the buyer name.");
        }
        PostalAddress address = buyer == null ? null : buyer.postalAddress();
        if (address == null) {
            findings.error("BR-10", "BG-7/BG-8", "An invoice must contain the buyer postal address.");
        } else if (blank(address.countryCode())) {
            findings.error("BR-11", "BG-7/BG-8/BT-55", "The buyer postal address must contain a country code.");
        }
        if (buyer == null) {
            return;
        }
        if (buyer.electronicAddress() != null && blank(buyer.electronicAddress().schemeId())) {
            findings.error("BR-63", "BG-7/BT-49-1", "The buyer electronic address must have a scheme identifier.");
        }
        vatIdentifierPrefix(buyer.vatIdentifier(), "BG-7/BT-48", "buyer VAT identifier", findings);
    }

    private static void payeeAndTaxRepresentative(Invoice invoice, Findings findings) {
        Payee payee = invoice.payee();
        if (payee != null && (blank(payee.name()) || sameAsSeller(payee, invoice.seller()))) {
            findings.error("BR-17", "BG-10/BT-59", "A payee is only given when it is not the seller: it must "
                    + "have a name, and its name, identifier and legal registration identifier must differ from "
                    + "the seller's.");
        }
        SellerTaxRepresentative representative = invoice.sellerTaxRepresentative();
        if (representative == null) {
            return;
        }
        if (blank(representative.name())) {
            findings.error("BR-18", "BG-11/BT-62", "A seller tax representative must have a name.");
        }
        if (representative.postalAddress() == null) {
            findings.error("BR-19", "BG-11/BG-12", "A seller tax representative must have a postal address.");
        } else if (blank(representative.postalAddress().countryCode())) {
            findings.error("BR-20", "BG-11/BG-12/BT-69",
                    "The seller tax representative postal address must contain a country code.");
        }
        if (blank(representative.vatIdentifier())) {
            findings.error("BR-56", "BG-11/BT-63", "A seller tax representative must have a VAT identifier.");
        } else {
            vatIdentifierPrefix(representative.vatIdentifier(), "BG-11/BT-63",
                    "seller tax representative VAT identifier", findings);
        }
    }

    /** BR-CO-09: a VAT identifier starts with the ISO 3166-1 code of the issuing country; Greece uses EL. */
    private static void vatIdentifierPrefix(String vatIdentifier, String path, String what, Findings findings) {
        if (blank(vatIdentifier)) {
            return;
        }
        String trimmed = vatIdentifier.trim();
        String prefix = trimmed.length() < 2 ? trimmed : trimmed.substring(0, 2);
        // EL is Greece's VAT prefix, XI Northern Ireland's and 1A Kosovo's; the official artefacts accept all three.
        boolean valid = CodeLists.ISO_3166_1.contains(prefix)
                || prefix.equals("EL") || prefix.equals("XI") || prefix.equals("1A");
        if (!valid) {
            findings.error("BR-CO-09", path, "The " + what + " must start with the country code of the "
                    + "issuing country (ISO 3166-1 alpha-2, or EL for Greece), not '" + prefix + "'.");
        }
    }

    private static void delivery(DeliveryInformation delivery, Findings findings) {
        if (delivery != null && delivery.deliverToAddress() != null
                && blank(delivery.deliverToAddress().countryCode())) {
            findings.error("BR-57", "BG-13/BG-15/BT-80", "The deliver to address must contain a country code.");
        }
    }

    private static void payment(PaymentInstructions payment, Findings findings) {
        if (payment == null) {
            return;
        }
        String typeCode = payment.paymentMeansTypeCode();
        if (blank(typeCode)) {
            findings.error("BR-49", "BG-16/BT-81", "Payment instructions must have a payment means type code.");
        }
        List<CreditTransfer> transfers = payment.creditTransfers();
        boolean hasAccount = false;
        for (int i = 0; i < transfers.size(); i++) {
            if (blank(transfers.get(i).accountIdentifier())) {
                findings.error("BR-50", "BG-16/" + at("BG-17", i) + "/BT-84",
                        "A credit transfer must have a payment account identifier.");
            } else {
                hasAccount = true;
            }
        }
        // 30 is a credit transfer and 58 a SEPA credit transfer (UNTDID 4461).
        if (typeCode != null && (typeCode.trim().equals("30") || typeCode.trim().equals("58")) && !hasAccount) {
            findings.error("BR-61", "BG-16/BG-17/BT-84",
                    "Payment by credit transfer needs the payment account identifier.");
        }
        if (payment.paymentCard() != null
                && normaliseSpace(payment.paymentCard().primaryAccountNumber()).length() > MAX_CARD_NUMBER_LENGTH) {
            findings.error("BR-51", "BG-16/BG-18/BT-87", "The payment card number must not be given in full: at "
                    + "most the first six and the last four digits may be shown, so it has at most "
                    + MAX_CARD_NUMBER_LENGTH + " characters.");
        }
    }

    /** Trims the text and collapses each run of whitespace into one space, as XPath normalize-space does. */
    private static String normaliseSpace(String text) {
        return text.trim().replaceAll("\\s+", " ");
    }

    /**
     * The official artefacts treat a payee as the seller when its name, identifier or legal
     * registration identifier equals the seller's.
     */
    private static boolean sameAsSeller(Payee payee, Seller seller) {
        if (seller == null) {
            return false;
        }
        if (payee.name() != null && payee.name().equals(seller.name())) {
            return true;
        }
        if (payee.identifier() != null) {
            for (Identifier identifier : seller.identifiers()) {
                if (identifier.value().equals(payee.identifier().value())) {
                    return true;
                }
            }
        }
        return payee.legalRegistrationIdentifier() != null && seller.legalRegistrationIdentifier() != null
                && payee.legalRegistrationIdentifier().value().equals(seller.legalRegistrationIdentifier().value());
    }

    private static void documentLevel(List<DocumentAllowanceCharge> entries, String group, String amountTerm,
            String categoryTerm, String reasonTerm, String amountRule, String categoryRule, String reasonRule,
            String reasonCoRule, String what, Findings findings) {
        for (int i = 0; i < entries.size(); i++) {
            DocumentAllowanceCharge entry = entries.get(i);
            String path = at(group, i);
            if (entry.amount() == null) {
                findings.error(amountRule, path + "/" + amountTerm, "A document level " + what + " must have an amount.");
            }
            if (entry.vatCategory() == null) {
                findings.error(categoryRule, path + "/" + categoryTerm,
                        "A document level " + what + " must have a VAT category code.");
            }
            if (blank(entry.reason()) && blank(entry.reasonCode())) {
                String message = "A document level " + what + " must have a reason, a reason code or both.";
                findings.error(reasonRule, path + "/" + reasonTerm, message);
                findings.error(reasonCoRule, path + "/" + reasonTerm, message);
            }
        }
    }

    private static void totals(Invoice invoice, Findings findings) {
        DocumentTotals totals = invoice.totals();
        if (totals == null || totals.sumOfLineNetAmounts() == null) {
            findings.error("BR-12", "BG-22/BT-106", "An invoice must have the sum of the line net amounts.");
        }
        if (totals == null || totals.totalWithoutVat() == null) {
            findings.error("BR-13", "BG-22/BT-109", "An invoice must have the total amount without VAT.");
        }
        if (totals == null || totals.totalWithVat() == null) {
            findings.error("BR-14", "BG-22/BT-112", "An invoice must have the total amount with VAT.");
        }
        if (totals == null || totals.amountDueForPayment() == null) {
            findings.error("BR-15", "BG-22/BT-115", "An invoice must have the amount due for payment.");
        }
        if (invoice.vatAccountingCurrency() != null
                && (totals == null || totals.totalVatInAccountingCurrency() == null)) {
            findings.error("BR-53", "BG-22/BT-111", "An invoice with a VAT accounting currency must give the "
                    + "total VAT amount in that currency.");
        }
    }

    private static void vatBreakdowns(List<VatBreakdown> breakdowns, Findings findings) {
        if (breakdowns.isEmpty()) {
            findings.error("BR-CO-18", "BG-23", "An invoice must have at least one VAT breakdown.");
        }
        for (int i = 0; i < breakdowns.size(); i++) {
            VatBreakdown breakdown = breakdowns.get(i);
            String path = at("BG-23", i);
            if (breakdown.taxableAmount() == null) {
                findings.error("BR-45", path + "/BT-116", "A VAT breakdown must have a taxable amount.");
            }
            if (breakdown.taxAmount() == null) {
                findings.error("BR-46", path + "/BT-117", "A VAT breakdown must have a tax amount.");
            }
            if (breakdown.category() == null) {
                findings.error("BR-47", path + "/BT-118", "A VAT breakdown must have a VAT category code.");
            }
            if (breakdown.rate() == null && !VatCategory.NOT_SUBJECT_TO_VAT.equals(breakdown.category())) {
                findings.error("BR-48", path + "/BT-119",
                        "A VAT breakdown must have a VAT rate, unless the invoice is not subject to VAT.");
            }
        }
    }

    private static void additionalDocuments(List<AdditionalDocument> documents, Findings findings) {
        for (int i = 0; i < documents.size(); i++) {
            if (blank(documents.get(i).reference())) {
                findings.error("BR-52", at("BG-24", i) + "/BT-122",
                        "An additional supporting document must have a reference.");
            }
        }
    }

    private static void lines(List<InvoiceLine> lines, boolean extended, Findings findings) {
        for (int i = 0; i < lines.size(); i++) {
            InvoiceLine line = lines.get(i);
            String path = at("BG-25", i);
            if (blank(line.identifier())) {
                findings.error("BR-21", path + "/BT-126", "An invoice line must have an identifier.");
            }
            if (extended && !LineSubtype.counts(line)) {
                // EXTENDED requires quantity, unit, net amount, net price and VAT category only of
                // detail lines; a group or information line keeps the other line rules.
                item(line.item(), path, extended, findings);
                lineRest(line, path, findings);
                continue;
            }
            if (line.quantity() == null) {
                findings.error("BR-22", path + "/BT-129", "An invoice line must have an invoiced quantity.");
            }
            // In CII the unit code is an attribute of the quantity; EXTENDED checks it there.
            if (blank(line.unitCode()) || extended && line.quantity() == null) {
                findings.error("BR-23", path + "/BT-130", "An invoice line must have a unit of measure code.");
            }
            if (line.netAmount() == null) {
                findings.error("BR-24", path + "/BT-131", "An invoice line must have a net amount.");
            }
            item(line.item(), path, extended, findings);
            if (line.price() == null || line.price().netPrice() == null) {
                findings.error("BR-26", path + "/BG-29/BT-146", "An invoice line must have an item net price.");
            }
            if (line.vat() == null) {
                findings.error("BR-CO-04", path + "/BG-30/BT-151",
                        "An invoice line must have an invoiced item VAT category code.");
            }
            lineRest(line, path, findings);
        }
    }

    private static void lineRest(InvoiceLine line, String path, Findings findings) {
        period(line.period(), path + "/BG-26", "BT-134", "BT-135", "BR-30", "BR-CO-20", findings);
        lineLevel(line.allowances(), path + "/BG-27", "BT-136", "BT-139", "BR-41", "BR-42", "BR-CO-23",
                "allowance", findings);
        lineLevel(line.charges(), path + "/BG-28", "BT-141", "BT-144", "BR-43", "BR-44", "BR-CO-24",
                "charge", findings);
    }

    private static void item(ItemInformation item, String linePath, boolean extended, Findings findings) {
        if (item == null || blank(item.name())) {
            findings.error("BR-25", linePath + "/BG-31/BT-153", "An invoice line must have an item name.");
        }
        if (item == null) {
            return;
        }
        if (item.standardIdentifier() != null && blank(item.standardIdentifier().schemeId())) {
            findings.error("BR-64", linePath + "/BG-31/BT-157-1",
                    "The item standard identifier must have a scheme identifier.");
        }
        List<ItemClassification> classifications = item.classifications();
        for (int i = 0; i < classifications.size(); i++) {
            if (blank(classifications.get(i).listId())) {
                findings.error("BR-65", linePath + "/BG-31/" + at("BT-158", i) + "-1",
                        "An item classification identifier must have a scheme identifier.");
            }
        }
        List<ItemAttribute> attributes = item.attributes();
        for (int i = 0; i < attributes.size(); i++) {
            ItemAttribute attribute = attributes.get(i);
            String path = linePath + "/BG-31/" + at("BG-32", i);
            if (!extended) {
                if (blank(attribute.name()) || blank(attribute.value())) {
                    findings.error("BR-54", path, "An item attribute must have a name and a value.");
                }
                continue;
            }
            // EXTENDED splits BR-54 into a rule on the name and one on the value.
            if (blank(attribute.name())) {
                findings.error("BR-FXEXT-BR-54-1", path + "/BT-160", "An item attribute must have a name.");
            }
            if (blank(attribute.value())) {
                findings.error("BR-FXEXT-BR-54-2", path + "/BT-161", "An item attribute must have a value.");
            }
        }
    }

    private static void lineLevel(List<LineAllowanceCharge> entries, String groupPath, String amountTerm,
            String reasonTerm, String amountRule, String reasonRule, String reasonCoRule, String what,
            Findings findings) {
        for (int i = 0; i < entries.size(); i++) {
            LineAllowanceCharge entry = entries.get(i);
            String path = groupPath + "[" + (i + 1) + "]";
            if (entry.amount() == null) {
                findings.error(amountRule, path + "/" + amountTerm, "An invoice line " + what + " must have an amount.");
            }
            if (blank(entry.reason()) && blank(entry.reasonCode())) {
                String message = "An invoice line " + what + " must have a reason, a reason code or both.";
                findings.error(reasonRule, path + "/" + reasonTerm, message);
                findings.error(reasonCoRule, path + "/" + reasonTerm, message);
            }
        }
    }

    private static void period(Period period, String path, String startTerm, String endTerm, String orderRule,
            String presentRule, Findings findings) {
        if (period == null) {
            return;
        }
        if (period.startDate() == null && period.endDate() == null) {
            findings.error(presentRule, path, "A period must have a start date, an end date or both.");
        } else if (period.startDate() != null && period.endDate() != null
                && period.endDate().isBefore(period.startDate())) {
            findings.error(orderRule, path + "/" + endTerm,
                    "The end date of a period must not be before its start date (" + startTerm + ").");
        }
    }
}
