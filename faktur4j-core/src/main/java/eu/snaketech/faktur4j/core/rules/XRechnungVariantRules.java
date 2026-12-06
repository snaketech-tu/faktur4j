package eu.snaketech.faktur4j.core.rules;

import static eu.snaketech.faktur4j.core.rules.Findings.at;
import static eu.snaketech.faktur4j.core.rules.Findings.blank;

import eu.snaketech.faktur4j.core.model.AdditionalDocument;
import eu.snaketech.faktur4j.core.model.Buyer;
import eu.snaketech.faktur4j.core.model.DocumentTotals;
import eu.snaketech.faktur4j.core.model.ElectronicAddress;
import eu.snaketech.faktur4j.core.model.Identifier;
import eu.snaketech.faktur4j.core.model.Invoice;
import eu.snaketech.faktur4j.core.model.InvoiceLine;
import eu.snaketech.faktur4j.core.model.ItemAttribute;
import eu.snaketech.faktur4j.core.model.ItemClassification;
import eu.snaketech.faktur4j.core.model.ItemInformation;
import eu.snaketech.faktur4j.core.model.Payee;
import eu.snaketech.faktur4j.core.model.Seller;
import eu.snaketech.faktur4j.core.model.Specification;
import eu.snaketech.faktur4j.core.model.SubInvoiceLines;
import eu.snaketech.faktur4j.core.model.ThirdPartyPayment;
import eu.snaketech.faktur4j.core.types.Amount;
import java.util.Arrays;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * The rules of the two variants of XRechnung 3.0 that its Schematron knows by their specification
 * identifier (BT-24): the XRechnung extension (BR-DEX) and the invoice for clean vehicles
 * (BR-DE-CVD, BR-TMP-CVD-01).
 *
 * <p>Some of these rules replace rules of EN16931 that the KoSIT validator lowers to information
 * for the variant: BR-DEX-01 replaces BR-CL-24, BR-DEX-04 to 08 replace BR-CL-10, 11, 21, 25 and 26,
 * BR-DEX-09 replaces BR-CO-16, and BR-TMP-CVD-01 replaces BR-CL-13. {@link #superseded} names them,
 * so that {@link BusinessRules} drops them for the variant.
 */
final class XRechnungVariantRules {

    /** The variant of XRechnung an invoice follows. */
    enum Variant {
        /** XRechnung 3.0 itself, or any other identifier. */
        CIUS,
        /** The XRechnung extension. */
        EXTENSION,
        /** The invoice for clean vehicles. */
        CVD
    }

    private static final Set<String> SUPERSEDED_BY_EXTENSION = new HashSet<>(Arrays.asList(
            "BR-CL-10", "BR-CL-11", "BR-CL-21", "BR-CL-24", "BR-CL-25", "BR-CL-26", "BR-CO-16"));
    private static final Set<String> SUPERSEDED_BY_CVD = new HashSet<>(Arrays.asList("BR-CL-13"));
    /** The vehicle categories of the CVD classification (BR-DE-CVD-04). */
    private static final Set<String> VEHICLE_CATEGORIES =
            new HashSet<>(Arrays.asList("M1", "M2", "M3", "N1", "N2", "N3"));
    /** The values of the item attribute 'cva' (BR-DE-CVD-05). */
    private static final Set<String> CLEAN_VEHICLE_VALUES =
            new HashSet<>(Arrays.asList("clean", "zero-emission", "other"));
    private static final String CVD = "CVD";
    private static final String CVA = "cva";
    private static final String SEPA = "SEPA";

    private XRechnungVariantRules() {
    }

    static Variant variant(Invoice invoice) {
        String specification = invoice.processControl() == null ? null
                : invoice.processControl().specificationIdentifier();
        if (Specification.XRECHNUNG_3_0_EXTENSION.equals(specification)) {
            return Variant.EXTENSION;
        }
        if (Specification.XRECHNUNG_3_0_CVD.equals(specification)) {
            return Variant.CVD;
        }
        return Variant.CIUS;
    }

    /** Tells whether the variant replaces a rule of EN16931 with its own. */
    static boolean superseded(Variant variant, String ruleId) {
        switch (variant) {
            case EXTENSION:
                return SUPERSEDED_BY_EXTENSION.contains(ruleId);
            case CVD:
                return SUPERSEDED_BY_CVD.contains(ruleId);
            default:
                return false;
        }
    }

    static void check(Invoice invoice, Variant variant, Findings findings) {
        if (variant == Variant.EXTENSION) {
            extension(invoice, findings);
        } else if (variant == Variant.CVD) {
            cleanVehicles(invoice, findings);
        }
    }

    // --- The XRechnung extension ---

    private static void extension(Invoice invoice, Findings findings) {
        List<AdditionalDocument> documents = invoice.additionalDocuments();
        for (int i = 0; i < documents.size(); i++) {
            AdditionalDocument document = documents.get(i);
            if (document.attachment() != null && document.attachment().mimeCode() != null
                    && !En16931CodeLists.allows("BR-DEX-01", document.attachment().mimeCode().code().trim())) {
                findings.error("BR-DEX-01", at("BG-24", i) + "/BT-125-1", "The MIME code '"
                        + document.attachment().mimeCode().code() + "' is not allowed for an attached document of "
                        + "the XRechnung extension.");
            }
        }
        Seller seller = invoice.seller();
        if (seller != null) {
            List<Identifier> identifiers = seller.identifiers();
            for (int i = 0; i < identifiers.size(); i++) {
                partyIdentifier(identifiers.get(i), true, "BG-4/" + at("BT-29", i) + "-1", "seller", findings);
            }
            scheme(seller.legalRegistrationIdentifier(), "BR-DEX-05", "BG-4/BT-30-1",
                    "seller legal registration identifier", findings);
            endpoint(seller.electronicAddress(), "BG-4/BT-34-1", "seller", findings);
        }
        Buyer buyer = invoice.buyer();
        if (buyer != null) {
            partyIdentifier(buyer.identifier(), false, "BG-7/BT-46-1", "buyer", findings);
            scheme(buyer.legalRegistrationIdentifier(), "BR-DEX-05", "BG-7/BT-47-1",
                    "buyer legal registration identifier", findings);
            endpoint(buyer.electronicAddress(), "BG-7/BT-49-1", "buyer", findings);
        }
        Payee payee = invoice.payee();
        if (payee != null) {
            partyIdentifier(payee.identifier(), true, "BG-10/BT-60-1", "payee", findings);
            scheme(payee.legalRegistrationIdentifier(), "BR-DEX-05", "BG-10/BT-61-1",
                    "payee legal registration identifier", findings);
        }
        if (invoice.delivery() != null) {
            scheme(invoice.delivery().deliverToLocationIdentifier(), "BR-DEX-08", "BG-13/BT-71-1",
                    "deliver to location identifier", findings);
        }
        List<InvoiceLine> lines = invoice.lines();
        for (int i = 0; i < lines.size(); i++) {
            ItemInformation item = lines.get(i).item();
            if (item != null) {
                scheme(item.standardIdentifier(), "BR-DEX-06", at("BG-25", i) + "/BG-31/BT-157-1",
                        "item standard identifier", findings);
            }
        }
        if (SubInvoiceLines.used(invoice)) {
            subInvoiceLines(lines, findings);
        }
        thirdPartyPayments(invoice, findings);
    }

    /**
     * BR-DEX-02 (a warning): a line with sub invoice lines has the sum of their net amounts; BR-DEX-03:
     * a sub invoice line has its VAT category. The UBL artefacts check them on {@code cac:SubInvoiceLine}.
     */
    private static void subInvoiceLines(List<InvoiceLine> lines, Findings findings) {
        Map<String, Amount> sums = new HashMap<>();
        for (int i = 0; i < lines.size(); i++) {
            InvoiceLine line = lines.get(i);
            if (line.parentIdentifier() == null) {
                continue;
            }
            if (line.vat() == null) {
                findings.error("BR-DEX-03", at("BG-25", i) + "/BG-30", "A sub invoice line must have exactly one "
                        + "VAT category (BG-DEX-06).");
            }
            Amount sum = sums.get(line.parentIdentifier());
            Amount net = line.netAmount() == null ? Amount.ZERO : line.netAmount();
            sums.put(line.parentIdentifier(), sum == null ? net : sum.plus(net));
        }
        for (int i = 0; i < lines.size(); i++) {
            InvoiceLine line = lines.get(i);
            Amount sum = line.identifier() == null ? null : sums.get(line.identifier());
            if (sum != null && (line.netAmount() == null || !line.netAmount().equals(sum))) {
                findings.warning("BR-DEX-02", at("BG-25", i) + "/BT-131", "The net amount "
                        + line.netAmount() + " of a line with sub invoice lines should equal the sum of their net "
                        + "amounts, which is " + sum + ".");
            }
        }
    }

    /**
     * BR-DEX-09 to 12: the third party payments are complete and raise the amount due. BR-DEX-13
     * (two decimals) holds by the model, BR-DEX-14 (the currency) by the UBL writer.
     */
    private static void thirdPartyPayments(Invoice invoice, Findings findings) {
        List<ThirdPartyPayment> payments = invoice.thirdPartyPayments();
        Amount sum = Amount.ZERO;
        for (int i = 0; i < payments.size(); i++) {
            ThirdPartyPayment payment = payments.get(i);
            String path = at("BG-DEX-09", i);
            if (blank(payment.type())) {
                findings.error("BR-DEX-10", path + "/BT-DEX-001", "A third party payment must have a type.");
            }
            if (payment.amount() == null) {
                findings.error("BR-DEX-11", path + "/BT-DEX-002", "A third party payment must have an amount.");
            } else {
                sum = sum.plus(payment.amount());
            }
            if (blank(payment.description())) {
                findings.error("BR-DEX-12", path + "/BT-DEX-003", "A third party payment must have a description.");
            }
        }
        DocumentTotals totals = invoice.totals();
        if (totals != null && totals.amountDueForPayment() != null && totals.totalWithVat() != null) {
            Amount due = totals.amountDueForPayment().minus(orZero(totals.roundingAmount()));
            Amount expected = totals.totalWithVat().minus(orZero(totals.paidAmount())).plus(sum);
            if (!due.equals(expected)) {
                findings.error("BR-DEX-09", "BG-22/BT-115", "The amount due " + totals.amountDueForPayment()
                        + " must equal BT-112 minus BT-113 plus BT-114 plus the third party payments (BT-DEX-002), "
                        + "which is " + expected.plus(orZero(totals.roundingAmount())) + ".");
            }
        }
    }

    private static Amount orZero(Amount amount) {
        return amount == null ? Amount.ZERO : amount;
    }

    /** BR-DEX-04: the scheme SEPA (a bank assigned creditor identifier) only for the seller and the payee. */
    private static void partyIdentifier(Identifier identifier, boolean sepaAllowed, String path, String who,
            Findings findings) {
        if (identifier == null || blank(identifier.schemeId())) {
            return;
        }
        String scheme = identifier.schemeId().trim();
        if (sepaAllowed && SEPA.equals(scheme)) {
            return;
        }
        if (!En16931CodeLists.allows("BR-DEX-04", scheme)) {
            findings.error("BR-DEX-04", path, "The scheme '" + identifier.schemeId() + "' of the " + who
                    + " identifier is not in ISO 6523 ICD nor one of the codes XR01, XR02 and XR03"
                    + (sepaAllowed ? ", and not SEPA." : "; SEPA is allowed for the seller and the payee only."));
        }
    }

    private static void scheme(Identifier identifier, String rule, String path, String what, Findings findings) {
        if (identifier != null && !blank(identifier.schemeId())
                && !En16931CodeLists.allows(rule, identifier.schemeId().trim())) {
            findings.error(rule, path, "The scheme '" + identifier.schemeId() + "' of the " + what
                    + " is not in ISO 6523 ICD nor one of the codes XR01, XR02 and XR03.");
        }
    }

    private static void endpoint(ElectronicAddress address, String path, String who, Findings findings) {
        if (address != null && !blank(address.schemeId())
                && !En16931CodeLists.allows("BR-DEX-07", address.schemeId().trim())) {
            findings.error("BR-DEX-07", path, "The scheme '" + address.schemeId() + "' of the " + who
                    + " electronic address is not in the EAS code list nor one of the codes XR01, XR02 and XR03.");
        }
    }

    // --- Clean vehicles ---

    private static void cleanVehicles(Invoice invoice, Findings findings) {
        if (blank(invoice.contractReference())) {
            findings.error("BR-DE-CVD-01", "BT-12", "An invoice for clean vehicles must have a contract reference.");
        }
        if (blank(invoice.tenderOrLotReference())) {
            findings.error("BR-DE-CVD-02", "BT-17", "An invoice for clean vehicles must have a tender or lot "
                    + "reference.");
        }
        boolean reported = false;
        List<InvoiceLine> lines = invoice.lines();
        for (int i = 0; i < lines.size(); i++) {
            ItemInformation item = lines.get(i).item();
            if (item != null && cleanVehicleItem(item, at("BG-25", i) + "/BG-31", findings)) {
                reported = true;
            }
        }
        if (!reported) {
            findings.error("BR-DE-CVD-03", "BG-25/BG-31", "An invoice for clean vehicles must have a line whose "
                    + "item has a classification with the scheme 'CVD' (BT-158-1) and an attribute named 'cva' "
                    + "(BT-160).");
        }
    }

    /**
     * Checks the CVD classification and the attribute 'cva' of an item.
     *
     * @return whether the item has both
     */
    private static boolean cleanVehicleItem(ItemInformation item, String path, Findings findings) {
        int vehicleClassifications = 0;
        List<ItemClassification> classifications = item.classifications();
        for (int i = 0; i < classifications.size(); i++) {
            ItemClassification classification = classifications.get(i);
            String listId = classification.listId();
            String classificationPath = path + "/" + at("BT-158", i);
            if (listId != null && !En16931CodeLists.allows("BR-TMP-CVD-01", listId.trim())) {
                findings.error("BR-TMP-CVD-01", classificationPath + "-1", "The scheme '" + listId + "' of the item "
                        + "classification identifier is in neither UNTDID 7143 nor 'CVD'.");
            }
            if (listId != null && CVD.equals(listId.trim())) {
                if (CVD.equals(listId)) {
                    vehicleClassifications++;
                }
                String code = classification.code() == null ? "" : normalize(classification.code());
                if (!VEHICLE_CATEGORIES.contains(code)) {
                    findings.error("BR-DE-CVD-04", classificationPath, "The vehicle category '" + classification.code()
                            + "' of a CVD classification must be one of M1, M2, M3, N1, N2 and N3.");
                }
            }
        }
        int cleanVehicleAttributes = 0;
        List<ItemAttribute> attributes = item.attributes();
        for (int i = 0; i < attributes.size(); i++) {
            ItemAttribute attribute = attributes.get(i);
            if (!CVA.equals(attribute.name())) {
                continue;
            }
            cleanVehicleAttributes++;
            String value = attribute.value() == null ? "" : normalize(attribute.value());
            if (!CLEAN_VEHICLE_VALUES.contains(value)) {
                findings.error("BR-DE-CVD-05", path + "/" + at("BG-32", i) + "/BT-161", "The value '"
                        + attribute.value() + "' of the item attribute 'cva' must be clean, zero-emission or other.");
            }
        }
        if (vehicleClassifications > 0 && cleanVehicleAttributes != 1) {
            findings.error("BR-DE-CVD-06-a", path + "/BG-32", "An item with a CVD classification must have exactly "
                    + "one attribute named 'cva', not " + cleanVehicleAttributes + ".");
        }
        if (cleanVehicleAttributes > 0 && vehicleClassifications != 1) {
            findings.error("BR-DE-CVD-06-b", path + "/BT-158", "An item with an attribute named 'cva' must have "
                    + "exactly one classification with the scheme 'CVD', not " + vehicleClassifications + ".");
        }
        return vehicleClassifications > 0 && cleanVehicleAttributes > 0;
    }

    /** Collapses XML white space as XPath {@code normalize-space} does. */
    private static String normalize(String text) {
        return text.replaceAll("[ \t\r\n]+", " ").trim();
    }
}
