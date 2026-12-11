package eu.snaketech.faktur4j.core.rules;

import static eu.snaketech.faktur4j.core.rules.Findings.at;
import static eu.snaketech.faktur4j.core.rules.Findings.blank;

import eu.snaketech.faktur4j.core.model.AdditionalDocument;
import eu.snaketech.faktur4j.core.model.Buyer;
import eu.snaketech.faktur4j.core.model.Contact;
import eu.snaketech.faktur4j.core.model.CreditTransfer;
import eu.snaketech.faktur4j.core.model.DeliveryInformation;
import eu.snaketech.faktur4j.core.model.DirectDebit;
import eu.snaketech.faktur4j.core.model.DocumentAllowanceCharge;
import eu.snaketech.faktur4j.core.model.Invoice;
import eu.snaketech.faktur4j.core.model.InvoiceLine;
import eu.snaketech.faktur4j.core.model.PaymentInstructions;
import eu.snaketech.faktur4j.core.model.PostalAddress;
import eu.snaketech.faktur4j.core.model.Seller;
import eu.snaketech.faktur4j.core.model.Specification;
import eu.snaketech.faktur4j.core.model.VatBreakdown;
import eu.snaketech.faktur4j.core.model.VatCategory;
import java.math.BigInteger;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * The rules that XRechnung 3.0 adds to EN16931: BR-DE, the recommendation BR-DE-TMP-32, the
 * Peppol rules and BR-TMP-2 that its Schematron also checks (see {@link PeppolRules}), and the rules
 * of the extension and of the invoice for clean vehicles (see {@link XRechnungVariantRules}).
 */
final class XRechnungRules {

    private static final Set<String> TYPE_CODES =
            new HashSet<>(Arrays.asList("326", "380", "384", "389", "381", "875", "876", "877"));
    private static final Set<String> CREDIT_TRANSFER_CODES = new HashSet<>(Arrays.asList("30", "58"));
    private static final Set<String> CARD_CODES = new HashSet<>(Arrays.asList("48", "54", "55"));
    private static final String DIRECT_DEBIT_CODE = "59";
    private static final String SEPA_CREDIT_TRANSFER_CODE = "58";
    /** The VAT categories for which the seller must be identified for tax (BR-DE-16). */
    private static final Set<String> TAXED_CATEGORIES =
            new HashSet<>(Arrays.asList("S", "Z", "E", "AE", "K", "G", "L", "M"));
    private static final BigInteger NINETY_SEVEN = BigInteger.valueOf(97);
    /** The form of an IBAN as the KoSIT rules check it: no country specific length, any case after the country. */
    private static final Pattern IBAN_FORM = Pattern.compile("[A-Z]{2}[0-9]{2}[a-zA-Z0-9]{0,30}");
    private static final Pattern LINE_BREAK = Pattern.compile("\r?\n");
    /** The white space of XML, which is what the official rules mean by white space. */
    private static final Pattern XML_SPACE = Pattern.compile("[ \t\r\n]+");
    /** A cash discount line of the payment terms (BT-20), as XRechnung defines it. */
    private static final Pattern CASH_DISCOUNT = Pattern.compile(
            "#SKONTO#TAGE=[0-9]+#PROZENT=[0-9]+\\.[0-9]{2}(#BASISBETRAG=-?[0-9]+\\.[0-9]{2})?#");
    /** Anything between two # characters on one line, as the XPath {@code #.+#} finds it. */
    private static final Pattern STRUCTURED_PART = Pattern.compile("#[^\r\n]+#");
    private static final Pattern STARTS_WITH_LINE_BREAK = Pattern.compile("[ \t\r\n]*\n");
    /** An email address as BR-DE-28 wants it, after white space is normalised. */
    private static final Pattern EMAIL = Pattern.compile("[^@ ]+@([^@. ]+\\.)+[^@. ]+");
    private static final int TELEPHONE_DIGITS = 3;

    private XRechnungRules() {
    }

    static void check(Invoice invoice, Findings findings) {
        String specification = invoice.processControl() == null ? null
                : invoice.processControl().specificationIdentifier();
        if (!Specification.XRECHNUNG_3_0.equals(specification)
                && !Specification.XRECHNUNG_3_0_EXTENSION.equals(specification)
                && !Specification.XRECHNUNG_3_0_CVD.equals(specification)) {
            findings.warning("BR-DE-21", "BG-2/BT-24", "The specification identifier should be that of XRechnung "
                    + "3.0: " + Specification.XRECHNUNG_3_0);
        }
        if (blank(invoice.buyerReference())) {
            findings.error("BR-DE-15", "BT-10", "An XRechnung must have a buyer reference. Any reference the buyer "
                    + "gave works; public buyers in Germany expect their Leitweg-ID here.");
        }
        // The official rules compare the codes after normalize-space.
        String typeCode = normalizeSpace(invoice.typeCode());
        if (!typeCode.isEmpty() && !TYPE_CODES.contains(typeCode)) {
            findings.warning("BR-DE-17", "BT-3", "The invoice type code should be one of 326, 380, 384, 389, 381, "
                    + "875, 876 and 877.");
        }
        if ("384".equals(typeCode) && invoice.precedingInvoices().isEmpty()) {
            findings.warning("BR-DE-26", "BG-3", "A corrected invoice (type code 384) should refer to the "
                    + "preceding invoice.");
        }
        seller(invoice, findings);
        buyer(invoice.buyer(), findings);
        if (invoice.delivery() != null && invoice.delivery().deliverToAddress() != null) {
            cityAndPostCode(invoice.delivery().deliverToAddress(), "BG-13/BG-15", "BT-77", "BT-78", "BR-DE-10",
                    "BR-DE-11", "deliver to", findings);
        }
        payment(invoice.paymentInstructions(), findings);
        cashDiscount(invoice.paymentTerms(), findings);
        List<VatBreakdown> breakdowns = invoice.vatBreakdowns();
        for (int i = 0; i < breakdowns.size(); i++) {
            if (breakdowns.get(i).rate() == null) {
                findings.error("BR-DE-14", at("BG-23", i) + "/BT-119", "A VAT breakdown must have a VAT category "
                        + "rate.");
            }
        }
        attachments(invoice.additionalDocuments(), findings);
        PeppolRules.check(invoice, findings);
        if (!tellsDeliveryDate(invoice)) {
            findings.warning("BR-DE-TMP-32", "BG-13/BT-72", "An invoice should tell when the goods or services were "
                    + "delivered: by the actual delivery date, by the invoicing period (BG-14) or by an invoice "
                    + "line period (BG-26) in every line.");
        }
    }

    private static boolean tellsDeliveryDate(Invoice invoice) {
        DeliveryInformation delivery = invoice.delivery();
        if (delivery != null && (delivery.actualDeliveryDate() != null || delivery.invoicingPeriod() != null)) {
            return true;
        }
        for (InvoiceLine line : invoice.lines()) {
            if (line.period() == null) {
                return false;
            }
        }
        return !invoice.lines().isEmpty();
    }

    private static void seller(Invoice invoice, Findings findings) {
        Seller seller = invoice.seller();
        Contact contact = seller == null ? null : seller.contact();
        if (contact == null) {
            findings.error("BR-DE-2", "BG-4/BG-6", "The seller contact must be given.");
        } else {
            if (blank(contact.contactPoint())) {
                findings.error("BR-DE-5", "BG-4/BG-6/BT-41", "The seller contact point must be given.");
            }
            // The official rules on the form also fire for a missing value; here the missing value
            // is reported once, by the rule that asks for it.
            if (blank(contact.telephone())) {
                findings.error("BR-DE-6", "BG-4/BG-6/BT-42", "The seller contact telephone number must be given.");
            } else if (!hasTelephoneForm(contact.telephone())) {
                findings.warning("BR-DE-27", "BG-4/BG-6/BT-42", "The seller contact telephone number should hold "
                        + "at least three digits.");
            }
            if (blank(contact.email())) {
                findings.error("BR-DE-7", "BG-4/BG-6/BT-43", "The seller contact email address must be given.");
            } else if (!hasEmailForm(contact.email())) {
                findings.warning("BR-DE-28", "BG-4/BG-6/BT-43", "The seller contact email address should hold "
                        + "exactly one @ with text on both sides, no white space, and a dot after the @ that is "
                        + "neither next to the @ nor at the end.");
            }
        }
        if (seller != null && seller.postalAddress() != null) {
            cityAndPostCode(seller.postalAddress(), "BG-4/BG-5", "BT-37", "BT-38", "BR-DE-3", "BR-DE-4", "seller",
                    findings);
        }
        boolean identifiedForTax = invoice.sellerTaxRepresentative() != null || seller != null
                && (!blank(seller.vatIdentifier()) || !blank(seller.taxRegistrationIdentifier()));
        if (!identifiedForTax && usesTaxedCategory(invoice)) {
            findings.error("BR-DE-16", "BG-4/BT-31", "An invoice with one of the VAT categories S, Z, E, AE, K, G, "
                    + "L and M must have the seller VAT identifier, the seller tax registration identifier or a "
                    + "seller tax representative.");
        }
    }

    private static boolean usesTaxedCategory(Invoice invoice) {
        for (VatBreakdown breakdown : invoice.vatBreakdowns()) {
            if (isTaxed(breakdown.category())) {
                return true;
            }
        }
        for (InvoiceLine line : invoice.lines()) {
            if (line.vat() != null && isTaxed(line.vat().category())) {
                return true;
            }
        }
        for (DocumentAllowanceCharge allowance : invoice.allowances()) {
            if (isTaxed(allowance.vatCategory())) {
                return true;
            }
        }
        for (DocumentAllowanceCharge charge : invoice.charges()) {
            if (isTaxed(charge.vatCategory())) {
                return true;
            }
        }
        return false;
    }

    private static boolean isTaxed(VatCategory category) {
        return category != null && TAXED_CATEGORIES.contains(category.code());
    }

    private static void buyer(Buyer buyer, Findings findings) {
        if (buyer != null && buyer.postalAddress() != null) {
            cityAndPostCode(buyer.postalAddress(), "BG-7/BG-8", "BT-52", "BT-53", "BR-DE-8", "BR-DE-9", "buyer",
                    findings);
        }
    }

    private static void cityAndPostCode(PostalAddress address, String group, String cityTerm, String postCodeTerm,
            String cityRule, String postCodeRule, String who, Findings findings) {
        if (blank(address.city())) {
            findings.error(cityRule, group + "/" + cityTerm, "The " + who + " city must be given.");
        }
        if (blank(address.postCode())) {
            findings.error(postCodeRule, group + "/" + postCodeTerm, "The " + who + " post code must be given.");
        }
    }

    private static void payment(PaymentInstructions payment, Findings findings) {
        if (payment == null) {
            findings.error("BR-DE-1", "BG-16", "The payment instructions must be given.");
            return;
        }
        String code = normalizeSpace(payment.paymentMeansTypeCode());
        boolean transfers = !payment.creditTransfers().isEmpty();
        boolean card = payment.paymentCard() != null;
        DirectDebit debit = payment.directDebit();
        if (CREDIT_TRANSFER_CODES.contains(code)) {
            group(transfers, card || debit != null, "BR-DE-23", "BG-17", "credit transfer", code, findings);
        } else if (CARD_CODES.contains(code)) {
            group(card, transfers || debit != null, "BR-DE-24", "BG-18", "payment card", code, findings);
        } else if (DIRECT_DEBIT_CODE.equals(code)) {
            group(debit != null, transfers || card, "BR-DE-25", "BG-19", "direct debit", code, findings);
        }
        if (debit != null) {
            if (blank(debit.creditorIdentifier())) {
                findings.error("BR-DE-30", "BG-16/BG-19/BT-90", "A direct debit must have the bank assigned "
                        + "creditor identifier.");
            }
            if (blank(debit.debitedAccountIdentifier())) {
                findings.error("BR-DE-31", "BG-16/BG-19/BT-91", "A direct debit must have the debited account "
                        + "identifier.");
            } else if (DIRECT_DEBIT_CODE.equals(code) && !isIban(debit.debitedAccountIdentifier())) {
                findings.warning("BR-DE-20", "BG-16/BG-19/BT-91", "The debited account identifier of a SEPA direct "
                        + "debit should be a valid IBAN.");
            }
        }
        if (SEPA_CREDIT_TRANSFER_CODE.equals(code)) {
            List<CreditTransfer> list = payment.creditTransfers();
            for (int i = 0; i < list.size(); i++) {
                String account = list.get(i).accountIdentifier();
                if (!blank(account) && !isIban(account)) {
                    findings.warning("BR-DE-19", "BG-16/" + at("BG-17", i) + "/BT-84", "The payment account "
                            + "identifier of a SEPA credit transfer should be a valid IBAN.");
                }
            }
        }
    }

    /**
     * Checks the cash discount lines of the payment terms (BR-DE-18). Every line that starts with
     * {@code #} has to be a cash discount line, and a line break has to follow the last one.
     */
    private static void cashDiscount(String terms, Findings findings) {
        if (terms == null) {
            return;
        }
        boolean structured = false;
        for (String line : LINE_BREAK.split(terms, -1)) {
            String normalized = normalizeSpace(line);
            if (!normalized.startsWith("#")) {
                continue;
            }
            structured = true;
            if (!CASH_DISCOUNT.matcher(normalized).matches()) {
                findings.error("BR-DE-18", "BT-20", "A line of the payment terms that starts with # must be a "
                        + "cash discount of the form #SKONTO#TAGE=14#PROZENT=2.00# or "
                        + "#SKONTO#TAGE=14#PROZENT=2.00#BASISBETRAG=100.00#, in capital letters and without white "
                        + "space; this line is not: " + normalized);
                return;
            }
        }
        if (!structured) {
            return;
        }
        int end = 0;
        Matcher part = STRUCTURED_PART.matcher(terms);
        while (part.find()) {
            end = part.end();
        }
        if (!STARTS_WITH_LINE_BREAK.matcher(terms).region(end, terms.length()).lookingAt()) {
            findings.error("BR-DE-18", "BT-20", "A line break must follow the last cash discount line of the "
                    + "payment terms.");
        }
    }

    /** At least three digits anywhere in the text. */
    static boolean hasTelephoneForm(String text) {
        int digits = 0;
        for (int i = 0; i < text.length() && digits < TELEPHONE_DIGITS; i++) {
            char c = text.charAt(i);
            if (c >= '0' && c <= '9') {
                digits++;
            }
        }
        return digits >= TELEPHONE_DIGITS;
    }

    static boolean hasEmailForm(String text) {
        return EMAIL.matcher(normalizeSpace(text)).matches();
    }

    /**
     * Removes white space at both ends and makes every other run of white space one space, as XPath
     * {@code normalize-space} does; {@code null} becomes the empty text.
     */
    private static String normalizeSpace(String text) {
        if (text == null) {
            return "";
        }
        String collapsed = XML_SPACE.matcher(text).replaceAll(" ");
        int start = collapsed.startsWith(" ") ? 1 : 0;
        int end = collapsed.endsWith(" ") && collapsed.length() > start ? collapsed.length() - 1 : collapsed.length();
        return collapsed.substring(start, end);
    }

    private static void group(boolean present, boolean othersPresent, String rule, String group, String what,
            String code, Findings findings) {
        if (!present) {
            findings.error(rule + "-a", "BG-16/" + group, "With the payment means type code " + code + ", the "
                    + what + " information must be given.");
        }
        if (othersPresent) {
            findings.error(rule + "-b", "BG-16", "With the payment means type code " + code + ", only the " + what
                    + " information may be given.");
        }
    }

    /**
     * BR-DE-22: as in the official rule, file names are compared as they are, so {@code a.pdf} and
     * {@code A.pdf} are different names.
     */
    private static void attachments(List<AdditionalDocument> documents, Findings findings) {
        Set<String> names = new HashSet<>();
        for (int i = 0; i < documents.size(); i++) {
            AdditionalDocument document = documents.get(i);
            if (document.attachment() != null && document.attachment().filename() != null
                    && !names.add(document.attachment().filename())) {
                findings.error("BR-DE-22", at("BG-24", i) + "/BT-125-2", "Every attached document must have its own "
                        + "file name; '" + document.attachment().filename() + "' is used more than once.");
            }
        }
    }

    /**
     * Checks an IBAN as the function {@code xr:checkIBAN} of the official rules does: white space is
     * ignored, the form is two capital letters, two digits and up to 30 letters or digits (the length
     * of each country is not checked), and the ISO 7064 mod 97-10 check digits must hold, where every
     * letter counts as its code point minus 55, so a small letter does not count as the capital one.
     */
    static boolean isIban(String text) {
        String iban = XML_SPACE.matcher(text).replaceAll("");
        if (!IBAN_FORM.matcher(iban).matches()) {
            return false;
        }
        String rearranged = iban.substring(4) + iban.substring(0, 4);
        StringBuilder digits = new StringBuilder(rearranged.length() * 2);
        for (int i = 0; i < rearranged.length(); i++) {
            char c = rearranged.charAt(i);
            digits.append(c > '@' ? c - 55 : c - '0');
        }
        return new BigInteger(digits.toString()).mod(NINETY_SEVEN).intValue() == 1;
    }
}
