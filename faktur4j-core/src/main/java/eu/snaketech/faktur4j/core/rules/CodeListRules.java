package eu.snaketech.faktur4j.core.rules;

import static eu.snaketech.faktur4j.core.rules.Findings.at;
import static eu.snaketech.faktur4j.core.rules.Findings.blank;

import eu.snaketech.faktur4j.core.codes.CodeList;
import eu.snaketech.faktur4j.core.codes.CodeLists;
import eu.snaketech.faktur4j.core.model.AdditionalDocument;
import eu.snaketech.faktur4j.core.model.Buyer;
import eu.snaketech.faktur4j.core.model.DeliveryInformation;
import eu.snaketech.faktur4j.core.model.DocumentAllowanceCharge;
import eu.snaketech.faktur4j.core.model.ElectronicAddress;
import eu.snaketech.faktur4j.core.model.Identifier;
import eu.snaketech.faktur4j.core.model.Invoice;
import eu.snaketech.faktur4j.core.model.InvoiceLine;
import eu.snaketech.faktur4j.core.model.InvoiceNote;
import eu.snaketech.faktur4j.core.model.ItemClassification;
import eu.snaketech.faktur4j.core.model.ItemInformation;
import eu.snaketech.faktur4j.core.model.LineAllowanceCharge;
import eu.snaketech.faktur4j.core.model.LogisticsServiceCharge;
import eu.snaketech.faktur4j.core.model.Payee;
import eu.snaketech.faktur4j.core.model.PostalAddress;
import eu.snaketech.faktur4j.core.model.Seller;
import eu.snaketech.faktur4j.core.model.VatBreakdown;
import eu.snaketech.faktur4j.core.model.VatCategory;
import java.util.List;

/**
 * The code list rules BR-CL-01 to BR-CL-26: every code must come from the list that EN16931 names
 * for its business term, in the part and the version that EN16931 allows ({@link En16931CodeLists}).
 *
 * <p>BR-CL-03 (the currency of an amount) and BR-CL-06 (the VAT point date code) cannot be broken
 * in this model: amounts carry no currency of their own and the date code is an enum.
 *
 * <p>The profile EXTENDED has codes of its own, which its Schematron checks against the same lists:
 * the VAT category of a logistics service charge (BT-X-273, reported as BR-CL-17 like that of a
 * document level charge) and the VAT exemption reason codes of a line (BT-X-97), a document level
 * allowance or charge (BT-174, BT-176) and a logistics service charge (BT-X-592), reported as
 * BR-CL-22. The writers write these terms in EXTENDED only, so the other profiles do not check them.
 */
final class CodeListRules {

    private CodeListRules() {
    }

    /**
     * Checks the codes of an invoice.
     *
     * @param splitPayment whether the VAT category B (split payment) is allowed; the Factur-X
     *     profiles BASIC WL and BASIC do not have it
     * @param extended whether to check the codes that only the profile EXTENDED has
     */
    static void check(Invoice invoice, Findings findings, boolean splitPayment, boolean extended) {
        code(invoice.typeCode(), CodeLists.UNTDID_1001, "BR-CL-01", "BT-3", "invoice type code", findings);
        if (invoice.currency() != null) {
            code(invoice.currency().code(), CodeLists.ISO_4217, "BR-CL-04", "BT-5", "invoice currency code",
                    findings);
        }
        if (invoice.vatAccountingCurrency() != null) {
            code(invoice.vatAccountingCurrency().code(), CodeLists.ISO_4217, "BR-CL-05", "BT-6",
                    "VAT accounting currency code", findings);
        }
        scheme(invoice.invoicedObjectIdentifier(), CodeLists.UNTDID_1153, "BR-CL-07", "BT-18-1",
                "scheme of the invoiced object identifier", findings);
        List<InvoiceNote> notes = invoice.notes();
        for (int i = 0; i < notes.size(); i++) {
            code(notes.get(i).subjectCode(), CodeLists.UNTDID_4451, "BR-CL-08", at("BG-1", i) + "/BT-21",
                    "invoice note subject code", findings);
        }
        parties(invoice, findings);
        if (invoice.paymentInstructions() != null) {
            code(invoice.paymentInstructions().paymentMeansTypeCode(), CodeLists.UNTDID_4461, "BR-CL-16",
                    "BG-16/BT-81", "payment means type code", findings);
        }
        documentLevel(invoice.allowances(), "BG-20", "BT-95", "BT-98", CodeLists.UNTDID_5189, "BR-CL-19",
                "allowance", splitPayment, findings);
        documentLevel(invoice.charges(), "BG-21", "BT-102", "BT-105", CodeLists.UNTDID_7161, "BR-CL-20",
                "charge", splitPayment, findings);
        List<VatBreakdown> breakdowns = invoice.vatBreakdowns();
        for (int i = 0; i < breakdowns.size(); i++) {
            VatBreakdown breakdown = breakdowns.get(i);
            category(breakdown.category(), "BR-CL-18", at("BG-23", i) + "/BT-118", splitPayment, findings);
            code(breakdown.exemptionReasonCode(), CodeLists.VATEX, "BR-CL-22", at("BG-23", i) + "/BT-121",
                    "VAT exemption reason code", findings);
        }
        List<AdditionalDocument> documents = invoice.additionalDocuments();
        for (int i = 0; i < documents.size(); i++) {
            AdditionalDocument document = documents.get(i);
            if (document.attachment() != null && document.attachment().mimeCode() != null
                    && !En16931CodeLists.allows("BR-CL-24", document.attachment().mimeCode().code().trim())) {
                findings.error("BR-CL-24", at("BG-24", i) + "/BT-125-1", "The MIME code '"
                        + document.attachment().mimeCode().code() + "' is not allowed for an attached document.");
            }
        }
        List<InvoiceLine> lines = invoice.lines();
        for (int i = 0; i < lines.size(); i++) {
            line(lines.get(i), at("BG-25", i), splitPayment, findings);
        }
        if (extended) {
            extended(invoice, splitPayment, findings);
        }
    }

    /** The codes of the terms that only EXTENDED has. */
    private static void extended(Invoice invoice, boolean splitPayment, Findings findings) {
        List<InvoiceLine> lines = invoice.lines();
        for (int i = 0; i < lines.size(); i++) {
            if (lines.get(i).vat() != null) {
                exemptionCode(lines.get(i).vat().exemptionReasonCode(), at("BG-25", i) + "/BG-30/BT-X-97", findings);
            }
        }
        List<DocumentAllowanceCharge> allowances = invoice.allowances();
        for (int i = 0; i < allowances.size(); i++) {
            exemptionCode(allowances.get(i).vatExemptionReasonCode(), at("BG-20", i) + "/BT-174", findings);
        }
        List<DocumentAllowanceCharge> charges = invoice.charges();
        for (int i = 0; i < charges.size(); i++) {
            exemptionCode(charges.get(i).vatExemptionReasonCode(), at("BG-21", i) + "/BT-176", findings);
        }
        List<LogisticsServiceCharge> logistics = invoice.logisticsServiceCharges();
        for (int i = 0; i < logistics.size(); i++) {
            LogisticsServiceCharge charge = logistics.get(i);
            category(charge.vatCategory(), "BR-CL-17", at("BG-X-42", i) + "/BT-X-273", splitPayment, findings);
            exemptionCode(charge.vatExemptionReasonCode(), at("BG-X-42", i) + "/BT-X-592", findings);
        }
    }

    private static void exemptionCode(String code, String path, Findings findings) {
        code(code, CodeLists.VATEX, "BR-CL-22", path, "VAT exemption reason code", findings);
    }

    private static void parties(Invoice invoice, Findings findings) {
        Seller seller = invoice.seller();
        if (seller != null) {
            List<Identifier> identifiers = seller.identifiers();
            for (int i = 0; i < identifiers.size(); i++) {
                partyScheme(identifiers.get(i), "BG-4/" + at("BT-29", i) + "-1", "seller", findings);
            }
            scheme(seller.legalRegistrationIdentifier(), CodeLists.ICD, "BR-CL-11", "BG-4/BT-30-1",
                    "scheme of the seller legal registration identifier", findings);
            endpoint(seller.electronicAddress(), "BG-4/BT-34-1", "seller", findings);
            country(seller.postalAddress(), "BG-4/BG-5/BT-40", "seller", findings);
        }
        Buyer buyer = invoice.buyer();
        if (buyer != null) {
            scheme(buyer.identifier(), CodeLists.ICD, "BR-CL-10", "BG-7/BT-46-1", "scheme of the buyer identifier",
                    findings);
            scheme(buyer.legalRegistrationIdentifier(), CodeLists.ICD, "BR-CL-11", "BG-7/BT-47-1",
                    "scheme of the buyer legal registration identifier", findings);
            endpoint(buyer.electronicAddress(), "BG-7/BT-49-1", "buyer", findings);
            country(buyer.postalAddress(), "BG-7/BG-8/BT-55", "buyer", findings);
        }
        Payee payee = invoice.payee();
        if (payee != null) {
            partyScheme(payee.identifier(), "BG-10/BT-60-1", "payee", findings);
            scheme(payee.legalRegistrationIdentifier(), CodeLists.ICD, "BR-CL-11", "BG-10/BT-61-1",
                    "scheme of the payee legal registration identifier", findings);
        }
        if (invoice.sellerTaxRepresentative() != null) {
            country(invoice.sellerTaxRepresentative().postalAddress(), "BG-11/BG-12/BT-69", "tax representative",
                    findings);
        }
        DeliveryInformation delivery = invoice.delivery();
        if (delivery != null) {
            scheme(delivery.deliverToLocationIdentifier(), CodeLists.ICD, "BR-CL-26", "BG-13/BT-71-1",
                    "scheme of the deliver to location identifier", findings);
            country(delivery.deliverToAddress(), "BG-13/BG-15/BT-80", "deliver to", findings);
        }
    }

    private static void documentLevel(List<DocumentAllowanceCharge> entries, String group, String categoryTerm,
            String reasonTerm, CodeList reasons, String reasonRule, String what, boolean splitPayment,
            Findings findings) {
        for (int i = 0; i < entries.size(); i++) {
            DocumentAllowanceCharge entry = entries.get(i);
            category(entry.vatCategory(), "BR-CL-17", at(group, i) + "/" + categoryTerm, splitPayment, findings);
            code(entry.reasonCode(), reasons, reasonRule, at(group, i) + "/" + reasonTerm,
                    "document level " + what + " reason code", findings);
        }
    }

    private static void line(InvoiceLine line, String path, boolean splitPayment, Findings findings) {
        scheme(line.objectIdentifier(), CodeLists.UNTDID_1153, "BR-CL-07", path + "/BT-128-1",
                "scheme of the invoice line object identifier", findings);
        unit(line.unitCode(), path + "/BT-130", "invoiced quantity unit of measure", findings);
        if (line.price() != null) {
            unit(line.price().baseQuantityUnitCode(), path + "/BG-29/BT-150",
                    "item price base quantity unit of measure", findings);
        }
        if (line.vat() != null) {
            category(line.vat().category(), "BR-CL-18", path + "/BG-30/BT-151", splitPayment, findings);
        }
        List<LineAllowanceCharge> allowances = line.allowances();
        for (int i = 0; i < allowances.size(); i++) {
            code(allowances.get(i).reasonCode(), CodeLists.UNTDID_5189, "BR-CL-19",
                    path + "/" + at("BG-27", i) + "/BT-140", "invoice line allowance reason code", findings);
        }
        List<LineAllowanceCharge> charges = line.charges();
        for (int i = 0; i < charges.size(); i++) {
            code(charges.get(i).reasonCode(), CodeLists.UNTDID_7161, "BR-CL-20",
                    path + "/" + at("BG-28", i) + "/BT-145", "invoice line charge reason code", findings);
        }
        ItemInformation item = line.item();
        if (item == null) {
            return;
        }
        scheme(item.standardIdentifier(), CodeLists.ICD, "BR-CL-21", path + "/BG-31/BT-157-1",
                "scheme of the item standard identifier", findings);
        List<ItemClassification> classifications = item.classifications();
        for (int i = 0; i < classifications.size(); i++) {
            code(classifications.get(i).listId(), CodeLists.UNTDID_7143, "BR-CL-13",
                    path + "/BG-31/" + at("BT-158", i) + "-1", "scheme of the item classification identifier",
                    findings);
        }
        code(item.originCountry(), CodeLists.ISO_3166_1, "BR-CL-15", path + "/BG-31/BT-159",
                "item country of origin", findings);
    }

    private static void endpoint(ElectronicAddress address, String path, String who, Findings findings) {
        if (address != null) {
            code(address.schemeId(), CodeLists.EAS, "BR-CL-25", path, "scheme of the " + who + " electronic address",
                    findings);
        }
    }

    private static void country(PostalAddress address, String path, String who, Findings findings) {
        if (address != null) {
            code(address.countryCode(), CodeLists.ISO_3166_1, "BR-CL-14", path, who + " country code", findings);
        }
    }

    /** The scheme SEPA marks a bank assigned creditor identifier (BT-90) among the identifiers of a party. */
    private static void partyScheme(Identifier identifier, String path, String who, Findings findings) {
        if (identifier != null && !"SEPA".equals(identifier.schemeId())) {
            scheme(identifier, CodeLists.ICD, "BR-CL-10", path, "scheme of the " + who + " identifier", findings);
        }
    }

    private static void scheme(Identifier identifier, CodeList list, String rule, String path, String what,
            Findings findings) {
        if (identifier != null) {
            code(identifier.schemeId(), list, rule, path, what, findings);
        }
    }

    private static void category(VatCategory category, String rule, String path, boolean splitPayment,
            Findings findings) {
        if (category == null) {
            return;
        }
        if (!splitPayment && "B".equals(category.code().trim())) {
            findings.error(rule, path, "The VAT category code 'B' (split payment) is not allowed in this profile; "
                    + "of the Factur-X profiles only EXTENDED has it.");
            return;
        }
        code(category.code(), CodeLists.UNTDID_5305, rule, path, "VAT category code", findings);
    }

    /** A unit is a code of UN/ECE Recommendation 20 or, with the prefix X, of Recommendation 21. */
    private static void unit(String code, String path, String what, Findings findings) {
        if (!blank(code) && !En16931CodeLists.allows("BR-CL-23", code.trim())) {
            findings.error("BR-CL-23", path, "The " + what + " '" + code
                    + "' is in neither UN/ECE Recommendation 20 nor Recommendation 21 as EN16931 allows them.");
        }
    }

    /**
     * Reports a code that the rule does not allow. The list names the source list for the message;
     * the codes allowed are those of EN16931 (see {@link En16931CodeLists}).
     */
    private static void code(String code, CodeList list, String rule, String path, String what, Findings findings) {
        if (!blank(code) && !En16931CodeLists.allows(rule, code.trim())) {
            findings.error(rule, path, "The " + what + " '" + code + "' is not in the code list " + list.id()
                    + " as EN16931 allows it.");
        }
    }
}
