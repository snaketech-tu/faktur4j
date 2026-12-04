package eu.snaketech.faktur4j.core.rules;

import static eu.snaketech.faktur4j.core.rules.Findings.at;
import static eu.snaketech.faktur4j.core.rules.Findings.blank;

import eu.snaketech.faktur4j.core.model.Buyer;
import eu.snaketech.faktur4j.core.model.DeliveryInformation;
import eu.snaketech.faktur4j.core.model.DocumentAllowanceCharge;
import eu.snaketech.faktur4j.core.model.Invoice;
import eu.snaketech.faktur4j.core.model.InvoiceLine;
import eu.snaketech.faktur4j.core.model.Period;
import eu.snaketech.faktur4j.core.model.Seller;
import eu.snaketech.faktur4j.core.model.SellerTaxRepresentative;
import eu.snaketech.faktur4j.core.model.VatBreakdown;
import eu.snaketech.faktur4j.core.model.VatCategory;
import eu.snaketech.faktur4j.core.types.Amount;
import eu.snaketech.faktur4j.core.types.Percentage;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.List;
import java.util.Objects;

/**
 * The rules of the nine VAT categories, BR-S-01 to BR-IP-10, plus BR-IC-11, BR-IC-12 and BR-O-11 to
 * BR-O-14. The rules numbered 08 and 09 are calculation rules.
 */
final class VatCategoryRules {

    /** What the VAT rate of a line, allowance or charge of a category must be. */
    private enum Rate {
        POSITIVE("greater than zero"),
        ZERO("zero"),
        PRESENT("given (zero or more)"),
        ABSENT("absent");

        final String text;

        Rate(String text) {
            this.text = text;
        }

        boolean accepts(Percentage rate) {
            switch (this) {
                case POSITIVE:
                    return rate != null && rate.signum() > 0;
                case ZERO:
                    return rate != null && rate.isZero();
                case PRESENT:
                    return rate != null;
                default:
                    return rate == null;
            }
        }
    }

    /** Which parties must or must not have a VAT identifier when a category is used (rules 02 to 04). */
    private enum Parties {
        /** The seller VAT identifier, the seller tax registration identifier or the representative VAT identifier. */
        SELLER_TAX_ID,
        /** As {@link #SELLER_TAX_ID}, and the buyer VAT identifier or legal registration identifier. */
        SELLER_AND_BUYER,
        /** The seller or representative VAT identifier, and the buyer VAT identifier. */
        SELLER_AND_BUYER_VAT,
        /** The seller or representative VAT identifier. */
        SELLER_VAT,
        /** None of the seller, representative and buyer VAT identifiers. */
        NONE
    }

    private static final class Spec {
        final VatCategory category;
        final String prefix;
        final String name;
        final Parties parties;
        final Rate lineRate;
        final Rate documentRate;
        /** S, L and M: one breakdown per rate, amounts with a rounding tolerance. */
        final boolean perRate;
        /** E, AE, K, G and O need an exemption reason; the others must not have one. */
        final boolean exempt;

        Spec(VatCategory category, String prefix, String name, Parties parties, Rate lineRate,
                Rate documentRate, boolean perRate, boolean exempt) {
            this.category = category;
            this.prefix = prefix;
            this.name = name;
            this.parties = parties;
            this.lineRate = lineRate;
            this.documentRate = documentRate;
            this.perRate = perRate;
            this.exempt = exempt;
        }

        String rule(String number) {
            return "BR-" + prefix + "-" + number;
        }
    }

    private static final Spec[] SPECS = {
        new Spec(VatCategory.STANDARD_RATE, "S", "standard rated", Parties.SELLER_TAX_ID,
                Rate.POSITIVE, Rate.POSITIVE, true, false),
        new Spec(VatCategory.ZERO_RATED, "Z", "zero rated", Parties.SELLER_TAX_ID,
                Rate.ZERO, Rate.ZERO, false, false),
        new Spec(VatCategory.EXEMPT, "E", "exempt from VAT", Parties.SELLER_TAX_ID,
                Rate.ZERO, Rate.ZERO, false, true),
        new Spec(VatCategory.REVERSE_CHARGE, "AE", "reverse charge", Parties.SELLER_AND_BUYER,
                Rate.ZERO, Rate.ZERO, false, true),
        new Spec(VatCategory.INTRA_COMMUNITY_SUPPLY, "IC", "intra-community supply",
                Parties.SELLER_AND_BUYER_VAT, Rate.ZERO, Rate.ZERO, false, true),
        new Spec(VatCategory.EXPORT, "G", "export outside the EU", Parties.SELLER_VAT,
                Rate.ZERO, Rate.ZERO, false, true),
        new Spec(VatCategory.NOT_SUBJECT_TO_VAT, "O", "not subject to VAT", Parties.NONE,
                Rate.ABSENT, Rate.ABSENT, false, true),
        // The rule texts of the CEN artefacts and their CII binding name the IGIC rules BR-IP and the
        // IPSI rules BR-IG; the UBL binding has the two swapped. This follows the rule texts.
        new Spec(VatCategory.CANARY_ISLANDS, "IP", "IGIC (Canary Islands)", Parties.SELLER_TAX_ID,
                Rate.POSITIVE, Rate.PRESENT, true, false),
        new Spec(VatCategory.CEUTA_MELILLA, "IG", "IPSI (Ceuta and Melilla)", Parties.SELLER_TAX_ID,
                Rate.PRESENT, Rate.PRESENT, true, false),
    };

    private static final BigDecimal ONE = BigDecimal.ONE;

    private VatCategoryRules() {
    }

    static void check(Invoice invoice, Findings findings, boolean calculation) {
        for (Spec spec : SPECS) {
            category(invoice, spec, findings, calculation);
        }
        intraCommunitySupply(invoice, findings);
        notSubjectToVat(invoice, findings);
    }

    private static void category(Invoice invoice, Spec spec, Findings findings, boolean calculation) {
        boolean inLines = usedInLines(invoice.lines(), spec.category);
        boolean inAllowances = usedIn(invoice.allowances(), spec.category);
        boolean inCharges = usedIn(invoice.charges(), spec.category);
        int breakdowns = 0;
        for (VatBreakdown breakdown : invoice.vatBreakdowns()) {
            if (spec.category.equals(breakdown.category())) {
                breakdowns++;
            }
        }
        boolean used = inLines || inAllowances || inCharges;
        if (spec.perRate) {
            if (used != (breakdowns > 0)) {
                findings.error(spec.rule("01"), "BG-23", used
                        ? "The invoice uses the VAT category '" + spec.name + "' (" + spec.category
                                + "), so the VAT breakdown must contain it."
                        : "The VAT breakdown contains the category '" + spec.name + "' (" + spec.category
                                + "), but no line, allowance or charge uses it.");
            }
        } else if (used && breakdowns != 1) {
            findings.error(spec.rule("01"), "BG-23", "The invoice uses the VAT category '" + spec.name + "' ("
                    + spec.category + "), so the VAT breakdown must contain it exactly once, not "
                    + breakdowns + " times.");
        }
        String partiesPath = partiesProblem(invoice, spec.parties);
        if (partiesPath != null) {
            if (inLines) {
                findings.error(spec.rule("02"), partiesPath, partiesMessage(spec, "an invoice line"));
            }
            if (inAllowances) {
                findings.error(spec.rule("03"), partiesPath, partiesMessage(spec, "a document level allowance"));
            }
            if (inCharges) {
                findings.error(spec.rule("04"), partiesPath, partiesMessage(spec, "a document level charge"));
            }
        }
        rates(invoice, spec, findings);
        List<VatBreakdown> all = invoice.vatBreakdowns();
        for (int i = 0; i < all.size(); i++) {
            VatBreakdown breakdown = all.get(i);
            if (!spec.category.equals(breakdown.category())) {
                continue;
            }
            String path = at("BG-23", i);
            if (calculation) {
                taxableAmount(invoice, spec, breakdown, path, findings);
                taxAmount(spec, breakdown, path, findings);
            }
            boolean hasReason = !blank(breakdown.exemptionReason()) || !blank(breakdown.exemptionReasonCode());
            if (spec.exempt && !hasReason) {
                findings.error(spec.rule("10"), path + "/BT-120", "A VAT breakdown of the category '" + spec.name
                        + "' must have an exemption reason text or code.");
            } else if (!spec.exempt && hasReason) {
                findings.error(spec.rule("10"), path + "/BT-120", "A VAT breakdown of the category '" + spec.name
                        + "' must not have an exemption reason text or code.");
            }
        }
    }

    private static void rates(Invoice invoice, Spec spec, Findings findings) {
        List<InvoiceLine> lines = invoice.lines();
        for (int i = 0; i < lines.size(); i++) {
            InvoiceLine line = lines.get(i);
            if (line.vat() != null && spec.category.equals(line.vat().category())
                    && !spec.lineRate.accepts(line.vat().rate())) {
                findings.error(spec.rule("05"), at("BG-25", i) + "/BG-30/BT-152", "The VAT rate of a line of the "
                        + "category '" + spec.name + "' must be " + spec.lineRate.text + ".");
            }
        }
        documentRates(invoice.allowances(), spec, "06", "BG-20", "BT-96", "allowance", findings);
        documentRates(invoice.charges(), spec, "07", "BG-21", "BT-103", "charge", findings);
    }

    private static void documentRates(List<DocumentAllowanceCharge> entries, Spec spec, String number,
            String group, String term, String what, Findings findings) {
        for (int i = 0; i < entries.size(); i++) {
            DocumentAllowanceCharge entry = entries.get(i);
            if (spec.category.equals(entry.vatCategory()) && !spec.documentRate.accepts(entry.vatRate())) {
                findings.error(spec.rule(number), at(group, i) + "/" + term, "The VAT rate of a document level "
                        + what + " of the category '" + spec.name + "' must be " + spec.documentRate.text + ".");
            }
        }
    }

    /** Rule 08: the taxable amount is the sum of what the lines, allowances and charges put into the category. */
    private static void taxableAmount(Invoice invoice, Spec spec, VatBreakdown breakdown, String path,
            Findings findings) {
        if (breakdown.taxableAmount() == null || (spec.perRate && breakdown.rate() == null)) {
            return;
        }
        Percentage rate = spec.perRate ? breakdown.rate() : null;
        BigDecimal expected = BigDecimal.ZERO;
        boolean found = false;
        for (InvoiceLine line : invoice.lines()) {
            if (line.vat() != null && matches(spec, rate, line.vat().category(), line.vat().rate())) {
                expected = expected.add(value(line.netAmount()));
                found = true;
            }
        }
        for (DocumentAllowanceCharge charge : invoice.charges()) {
            if (matches(spec, rate, charge.vatCategory(), charge.vatRate())) {
                expected = expected.add(value(charge.amount()));
                found = true;
            }
        }
        for (DocumentAllowanceCharge allowance : invoice.allowances()) {
            if (matches(spec, rate, allowance.vatCategory(), allowance.vatRate())) {
                expected = expected.subtract(value(allowance.amount()));
                found = true;
            }
        }
        BigDecimal stated = breakdown.taxableAmount().toBigDecimal();
        boolean ok;
        if (spec.perRate) {
            ok = stated.subtract(expected).abs().compareTo(ONE) < 0;
            // The official rule for S also requires a line, allowance or charge with this rate.
            ok = ok && (found || !spec.category.equals(VatCategory.STANDARD_RATE));
        } else {
            ok = stated.compareTo(expected) == 0;
        }
        if (!ok) {
            String scope = spec.perRate ? "with the rate " + breakdown.rate() : "of this category";
            findings.error(spec.rule("08"), path + "/BT-116", "The taxable amount " + stated.toPlainString()
                    + " of the category '" + spec.name + "' must equal the line net amounts plus charges minus "
                    + "allowances " + scope + ", which is " + Amount.rounded(expected) + ".");
        }
    }

    /** Tells whether an entry counts towards a breakdown: same category, and for S, L and M the same rate. */
    private static boolean matches(Spec spec, Percentage rate, VatCategory category, Percentage itemRate) {
        return spec.category.equals(category) && (!spec.perRate || Objects.equals(rate, itemRate));
    }

    /** Rule 09: the tax amount is zero, or for S, L and M the taxable amount times the rate. */
    private static void taxAmount(Spec spec, VatBreakdown breakdown, String path, Findings findings) {
        if (breakdown.taxAmount() == null) {
            return;
        }
        BigDecimal tax = breakdown.taxAmount().toBigDecimal();
        if (!spec.perRate) {
            if (tax.signum() != 0) {
                findings.error(spec.rule("09"), path + "/BT-117", "The tax amount of the category '" + spec.name
                        + "' must be zero.");
            }
            return;
        }
        if (breakdown.rate() == null || breakdown.taxableAmount() == null) {
            return;
        }
        BigDecimal expected = expectedTax(breakdown.taxableAmount(), breakdown.rate());
        if (tax.abs().subtract(expected).abs().compareTo(ONE) >= 0) {
            findings.error(spec.rule("09"), path + "/BT-117", "The tax amount " + tax.toPlainString()
                    + " of the category '" + spec.name + "' must equal the taxable amount times the rate, "
                    + expected.toPlainString() + ".");
        }
    }

    /** |taxable| × rate ÷ 100, rounded half-up to two decimals. */
    static BigDecimal expectedTax(Amount taxable, Percentage rate) {
        return taxable.toBigDecimal().abs().multiply(rate.toBigDecimal()).movePointLeft(2)
                .setScale(Amount.SCALE, RoundingMode.HALF_UP);
    }

    private static BigDecimal value(Amount amount) {
        return amount == null ? BigDecimal.ZERO : amount.toBigDecimal();
    }

    private static void intraCommunitySupply(Invoice invoice, Findings findings) {
        if (!hasBreakdown(invoice, VatCategory.INTRA_COMMUNITY_SUPPLY)) {
            return;
        }
        DeliveryInformation delivery = invoice.delivery();
        Period period = delivery == null ? null : delivery.invoicingPeriod();
        boolean hasPeriod = period != null && (period.startDate() != null || period.endDate() != null);
        if ((delivery == null || delivery.actualDeliveryDate() == null) && !hasPeriod) {
            findings.error("BR-IC-11", "BG-13/BT-72", "An intra-community supply needs the actual delivery date or "
                    + "the invoicing period.");
        }
        if (delivery == null || delivery.deliverToAddress() == null
                || blank(delivery.deliverToAddress().countryCode())) {
            findings.error("BR-IC-12", "BG-13/BG-15/BT-80", "An intra-community supply needs the deliver to country code.");
        }
    }

    private static void notSubjectToVat(Invoice invoice, Findings findings) {
        if (!hasBreakdown(invoice, VatCategory.NOT_SUBJECT_TO_VAT)) {
            return;
        }
        List<VatBreakdown> breakdowns = invoice.vatBreakdowns();
        for (int i = 0; i < breakdowns.size(); i++) {
            VatBreakdown breakdown = breakdowns.get(i);
            if (breakdown.category() != null && !VatCategory.NOT_SUBJECT_TO_VAT.equals(breakdown.category())) {
                findings.error("BR-O-11", at("BG-23", i) + "/BT-118", "An invoice that is not subject to VAT "
                        + "must not have VAT breakdowns of other categories.");
            }
        }
        List<InvoiceLine> lines = invoice.lines();
        for (int i = 0; i < lines.size(); i++) {
            InvoiceLine line = lines.get(i);
            if (line.vat() != null && !VatCategory.NOT_SUBJECT_TO_VAT.equals(line.vat().category())) {
                findings.error("BR-O-12", at("BG-25", i) + "/BG-30/BT-151", "An invoice that is not subject to "
                        + "VAT must not have lines of other VAT categories.");
            }
        }
        otherCategories(invoice.allowances(), "BR-O-13", "BG-20", "BT-95", "allowances", findings);
        otherCategories(invoice.charges(), "BR-O-14", "BG-21", "BT-102", "charges", findings);
    }

    private static void otherCategories(List<DocumentAllowanceCharge> entries, String rule, String group,
            String term, String what, Findings findings) {
        for (int i = 0; i < entries.size(); i++) {
            VatCategory category = entries.get(i).vatCategory();
            if (category != null && !VatCategory.NOT_SUBJECT_TO_VAT.equals(category)) {
                findings.error(rule, at(group, i) + "/" + term, "An invoice that is not subject to VAT must not "
                        + "have document level " + what + " of other VAT categories.");
            }
        }
    }

    private static boolean hasBreakdown(Invoice invoice, VatCategory category) {
        for (VatBreakdown breakdown : invoice.vatBreakdowns()) {
            if (category.equals(breakdown.category())) {
                return true;
            }
        }
        return false;
    }

    private static boolean usedInLines(List<InvoiceLine> lines, VatCategory category) {
        for (InvoiceLine line : lines) {
            if (line.vat() != null && category.equals(line.vat().category())) {
                return true;
            }
        }
        return false;
    }

    private static boolean usedIn(List<DocumentAllowanceCharge> entries, VatCategory category) {
        for (DocumentAllowanceCharge entry : entries) {
            if (category.equals(entry.vatCategory())) {
                return true;
            }
        }
        return false;
    }

    /**
     * Returns the path of the party term that breaks the requirement, or {@code null} if it is met:
     * the seller VAT identifier when the seller side is missing (or, for O, present), else the buyer
     * VAT identifier.
     */
    private static String partiesProblem(Invoice invoice, Parties parties) {
        Seller seller = invoice.seller();
        Buyer buyer = invoice.buyer();
        SellerTaxRepresentative representative = invoice.sellerTaxRepresentative();
        boolean sellerVat = seller != null && !blank(seller.vatIdentifier());
        boolean sellerTaxRegistration = seller != null && !blank(seller.taxRegistrationIdentifier());
        boolean representativeVat = representative != null && !blank(representative.vatIdentifier());
        boolean buyerVat = buyer != null && !blank(buyer.vatIdentifier());
        boolean buyerLegal = buyer != null && buyer.legalRegistrationIdentifier() != null;
        boolean sellerOk;
        boolean buyerOk;
        switch (parties) {
            case SELLER_TAX_ID:
                sellerOk = sellerVat || sellerTaxRegistration || representativeVat;
                buyerOk = true;
                break;
            case SELLER_AND_BUYER:
                sellerOk = sellerVat || sellerTaxRegistration || representativeVat;
                buyerOk = buyerVat || buyerLegal;
                break;
            case SELLER_AND_BUYER_VAT:
                sellerOk = sellerVat || representativeVat;
                buyerOk = buyerVat;
                break;
            case SELLER_VAT:
                sellerOk = sellerVat || representativeVat;
                buyerOk = true;
                break;
            default:
                sellerOk = !sellerVat && !representativeVat;
                buyerOk = !buyerVat;
                break;
        }
        if (!sellerOk) {
            return representativeVat ? "BG-11/BT-63" : "BG-4/BT-31";
        }
        return buyerOk ? null : "BG-7/BT-48";
    }

    private static String partiesMessage(Spec spec, String what) {
        String start = "An invoice with " + what + " of the category '" + spec.name + "' must ";
        switch (spec.parties) {
            case SELLER_TAX_ID:
                return start + "give the seller VAT identifier (BT-31), the seller tax registration identifier "
                        + "(BT-32) or the seller tax representative VAT identifier (BT-63).";
            case SELLER_AND_BUYER:
                return start + "give the seller VAT identifier (BT-31), the seller tax registration identifier "
                        + "(BT-32) or the seller tax representative VAT identifier (BT-63), and the buyer VAT "
                        + "identifier (BT-48) or the buyer legal registration identifier (BT-47).";
            case SELLER_AND_BUYER_VAT:
                return start + "give the seller VAT identifier (BT-31) or the seller tax representative VAT "
                        + "identifier (BT-63), and the buyer VAT identifier (BT-48).";
            case SELLER_VAT:
                return start + "give the seller VAT identifier (BT-31) or the seller tax representative VAT "
                        + "identifier (BT-63).";
            default:
                return start + "not give the seller VAT identifier (BT-31), the seller tax representative VAT "
                        + "identifier (BT-63) or the buyer VAT identifier (BT-48).";
        }
    }
}
