package eu.snaketech.faktur4j.core.rules;

import static eu.snaketech.faktur4j.core.rules.Findings.at;
import static eu.snaketech.faktur4j.core.rules.Findings.blank;
import static eu.snaketech.faktur4j.core.rules.Findings.given;

import eu.snaketech.faktur4j.core.model.Buyer;
import eu.snaketech.faktur4j.core.model.DeliveryInformation;
import eu.snaketech.faktur4j.core.model.DocumentAllowanceCharge;
import eu.snaketech.faktur4j.core.model.Invoice;
import eu.snaketech.faktur4j.core.model.InvoiceLine;
import eu.snaketech.faktur4j.core.model.LineSubtype;
import eu.snaketech.faktur4j.core.model.LineVatInformation;
import eu.snaketech.faktur4j.core.model.LogisticsServiceCharge;
import eu.snaketech.faktur4j.core.model.Period;
import eu.snaketech.faktur4j.core.model.PostalAddress;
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
 *
 * <p>The official UBL and CII artefacts of EN16931 differ in rule 08: in UBL the taxable amount of
 * S, L and M may differ from the sum by less than 1 and that of the other categories must equal
 * it; in CII it is the other way round, and rule 01 of Z, E, AE, K, G and O also refuses a
 * breakdown of a category that nothing uses. The rules of EN16931 and XRechnung follow UBL here; the
 * Factur-X profiles, which exist only in CII, follow CII.
 *
 * <p>For the profile EXTENDED of Factur-X, rule 08 of every category and rule 09 of S accept a
 * difference of 0.01 for each line, allowance and charge of the category, as the rules
 * BR-FXEXT-..-08b and BR-FXEXT-S-09b do. Rule 08 matches every category but O by rate, only
 * detail lines (BT-X-8 DETAIL or not given) count, and the logistics service charges (BT-X-272)
 * count as charges of their category. It compares the sum once by rate (the warning
 * BR-FXEXT-..-08ini) and once by rate and VAT exemption reason (the warning BR-FXEXT-..-08rev), and
 * is broken when neither holds. Rule 01 accepts several breakdowns of a category. The issues keep
 * the names of EN16931 here, but for the two warnings; {@link ProfileRuleSets} gives them the names
 * of EXTENDED.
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

    /**
     * Checks the rules of the categories.
     *
     * @param calculation whether to check the rules 08 and 09
     * @param extended whether to check them as the profile EXTENDED of Factur-X does
     * @param cii whether to follow the CII artefacts where the official UBL and CII artefacts
     *        differ, as for the Factur-X profiles; otherwise the UBL artefacts are followed
     */
    static void check(Invoice invoice, Findings findings, boolean calculation, boolean extended, boolean cii) {
        for (Spec spec : SPECS) {
            category(invoice, spec, findings, calculation, extended, cii);
        }
        intraCommunitySupply(invoice, findings);
        notSubjectToVat(invoice, findings);
        splitPayment(invoice, findings);
    }

    /**
     * BR-B-01 and BR-B-02 on the Italian split payment (category B): the invoice must be domestic,
     * every country code of an address being IT, and must not use the standard rate (S) as well.
     * Like the official artefacts, both look at every category code of the invoice.
     */
    private static void splitPayment(Invoice invoice, Findings findings) {
        if (!usesCategory(invoice, VatCategory.of("B"))) {
            return;
        }
        PostalAddress[] addresses = {
            invoice.seller() == null ? null : invoice.seller().postalAddress(),
            invoice.buyer() == null ? null : invoice.buyer().postalAddress(),
            invoice.sellerTaxRepresentative() == null ? null : invoice.sellerTaxRepresentative().postalAddress(),
            invoice.delivery() == null ? null : invoice.delivery().deliverToAddress(),
        };
        for (PostalAddress address : addresses) {
            if (address != null && address.countryCode() != null && !"IT".equals(address.countryCode().trim())) {
                findings.error("BR-B-01", "BG-5/BT-40", "An invoice with the VAT category split payment (B) must be "
                        + "a domestic Italian invoice, but it has an address in '" + address.countryCode() + "'.");
                break;
            }
        }
        if (usesCategory(invoice, VatCategory.STANDARD_RATE)) {
            findings.error("BR-B-02", "BG-23/BT-118", "An invoice with the VAT category split payment (B) must not "
                    + "use the category standard rate (S) as well.");
        }
    }

    /** Whether a line, an allowance, a charge, a logistics service charge or a breakdown has the category. */
    private static boolean usesCategory(Invoice invoice, VatCategory category) {
        if (usedInLines(invoice.lines(), category) || usedIn(invoice.allowances(), category)
                || usedIn(invoice.charges(), category) || usedInLogistics(invoice.logisticsServiceCharges(), category)) {
            return true;
        }
        for (VatBreakdown breakdown : invoice.vatBreakdowns()) {
            if (category.equals(breakdown.category())) {
                return true;
            }
        }
        return false;
    }

    private static void category(Invoice invoice, Spec spec, Findings findings, boolean calculation,
            boolean extended, boolean cii) {
        // The official rules of EXTENDED (BR-FXEXT-..-01) mean to count detail lines only, but their
        // test counts every line, so every line counts here too.
        boolean inLines = usedInLines(invoice.lines(), spec.category);
        boolean inLogistics = extended && usedInLogistics(invoice.logisticsServiceCharges(), spec.category);
        boolean inAllowances = usedIn(invoice.allowances(), spec.category);
        boolean inCharges = usedIn(invoice.charges(), spec.category);
        int breakdowns = 0;
        for (VatBreakdown breakdown : invoice.vatBreakdowns()) {
            if (spec.category.equals(breakdown.category())) {
                breakdowns++;
            }
        }
        boolean used = inLines || inAllowances || inCharges || inLogistics;
        if (spec.perRate || extended) {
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
        } else if (cii && !used && breakdowns > 0) {
            // The CII artefacts also refuse a breakdown of a category that nothing uses.
            findings.error(spec.rule("01"), "BG-23", "The VAT breakdown contains the category '" + spec.name
                    + "' (" + spec.category + "), but no line, allowance or charge uses it.");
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
                int entries = taxableAmount(invoice, spec, breakdown, path, extended, cii, findings);
                taxAmount(spec, breakdown, path, extended ? entries : -1, findings);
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

    /**
     * Rule 08: the taxable amount is the sum of what the lines, allowances and charges put into the
     * category.
     *
     * @return the number of lines, allowances and charges that put something into the breakdown
     */
    private static int taxableAmount(Invoice invoice, Spec spec, VatBreakdown breakdown, String path,
            boolean extended, boolean cii, Findings findings) {
        if (extended) {
            return extendedTaxableAmount(invoice, spec, breakdown, path, findings);
        }
        boolean byRate = spec.perRate;
        Percentage rate = byRate ? breakdown.rate() : null;
        BigDecimal lineSum = BigDecimal.ZERO;
        BigDecimal chargeSum = BigDecimal.ZERO;
        BigDecimal allowanceSum = BigDecimal.ZERO;
        int entries = 0;
        for (InvoiceLine line : invoice.lines()) {
            if (line.vat() != null && matches(spec, byRate, rate, line.vat().category(), line.vat().rate())) {
                lineSum = lineSum.add(value(line.netAmount()));
                entries++;
            }
        }
        for (DocumentAllowanceCharge charge : invoice.charges()) {
            if (matches(spec, byRate, rate, charge.vatCategory(), charge.vatRate())) {
                chargeSum = chargeSum.add(value(charge.amount()));
                entries++;
            }
        }
        for (DocumentAllowanceCharge allowance : invoice.allowances()) {
            if (matches(spec, byRate, rate, allowance.vatCategory(), allowance.vatRate())) {
                allowanceSum = allowanceSum.add(value(allowance.amount()));
                entries++;
            }
        }
        BigDecimal expected = lineSum.add(chargeSum).subtract(allowanceSum);
        if (breakdown.taxableAmount() == null || byRate && breakdown.rate() == null) {
            return entries;
        }
        boolean found = entries > 0;
        BigDecimal stated = breakdown.taxableAmount().toBigDecimal();
        BigDecimal difference = stated.subtract(expected);
        boolean ok;
        if (cii) {
            // The CII artefacts compare the sums of lines, charges and allowances, each rounded.
            expected = cent(lineSum).add(cent(chargeSum)).subtract(cent(allowanceSum));
            difference = stated.subtract(expected);
            if (spec.perRate || spec.category.equals(VatCategory.NOT_SUBJECT_TO_VAT)) {
                ok = difference.signum() == 0;
            } else {
                // -1 < difference <= 1
                ok = difference.compareTo(ONE) <= 0 && difference.compareTo(ONE.negate()) > 0;
            }
        } else if (spec.perRate) {
            ok = difference.abs().compareTo(ONE) < 0;
            // The official rule for S also requires a line, allowance or charge with this rate.
            ok = ok && (found || !spec.category.equals(VatCategory.STANDARD_RATE));
        } else {
            ok = difference.signum() == 0;
        }
        if (!ok) {
            String scope = byRate ? "with the rate " + breakdown.rate() : "of this category";
            findings.error(spec.rule("08"), path + "/BT-116", "The taxable amount " + stated.toPlainString()
                    + " of the category '" + spec.name + "' must equal the line net amounts plus charges minus "
                    + "allowances " + scope + ", which is " + Amount.rounded(expected) + ".");
        }
        return entries;
    }

    /**
     * Rule 08 of EXTENDED. The Schematron of EXTENDED compares the taxable amount twice: with the
     * lines, allowances, charges and logistics service charges of the same category and rate
     * (BR-FXEXT-..-08ini), and with those that also have the same VAT exemption reason text and code
     * (BR-FXEXT-..-08rev). Both are warnings; the error BR-FXEXT-..-08b fires when neither holds.
     * Each may differ by 0.01 for each entry it counts. The category O matches without the rate.
     *
     * @return the number of entries of the category and rate, for rule 09
     */
    private static int extendedTaxableAmount(Invoice invoice, Spec spec, VatBreakdown breakdown, String path,
            Findings findings) {
        boolean byRate = !spec.category.equals(VatCategory.NOT_SUBJECT_TO_VAT);
        Sum initial = sum(invoice, spec, breakdown, byRate, false);
        if (breakdown.taxableAmount() == null) {
            return initial.entries;
        }
        Sum revised = sum(invoice, spec, breakdown, byRate, true);
        // Without a rate the official rules cannot compare and fail.
        boolean rateMissing = byRate && breakdown.rate() == null;
        BigDecimal stated = breakdown.taxableAmount().toBigDecimal();
        boolean initialHolds = !rateMissing && initial.holds(stated);
        boolean revisedHolds = !rateMissing && revised.holds(stated);
        String name = "BR-FXEXT-" + ProfileRuleSets.officialName("BR-" + spec.prefix + "-").substring(3);
        String scope = byRate ? "with the rate " + breakdown.rate() : "of this category";
        if (!initialHolds) {
            findings.warning(name + "08ini", path + "/BT-116", "The taxable amount " + stated.toPlainString()
                    + " of the category '" + spec.name + "' should equal the line net amounts plus charges and "
                    + "logistics service charges minus allowances " + scope + (rateMissing ? ", but the "
                    + "breakdown has no rate." : ", which is " + Amount.rounded(initial.expected()) + "."));
        }
        if (!revisedHolds) {
            findings.warning(name + "08rev", path + "/BT-116", "The taxable amount " + stated.toPlainString()
                    + " of the category '" + spec.name + "' should equal the line net amounts plus charges and "
                    + "logistics service charges minus allowances " + scope + " that also have the exemption "
                    + "reason of the breakdown" + (rateMissing ? ", but the breakdown has no rate."
                    : ", which is " + Amount.rounded(revised.expected()) + "."));
        }
        if (!initialHolds && !revisedHolds) {
            findings.error(spec.rule("08"), path + "/" + (rateMissing ? "BT-119" : "BT-116"), rateMissing
                    ? "The VAT breakdown of the category '" + spec.name + "' needs a rate (BT-119) to check its "
                            + "taxable amount."
                    : "The taxable amount " + stated.toPlainString() + " of the category '" + spec.name
                            + "' must equal the line net amounts plus charges and logistics service charges minus "
                            + "allowances " + scope + ", which is " + Amount.rounded(initial.expected())
                            + ", up to 0.01 for each of them.");
        }
        return initial.entries;
    }

    /** What the entries of a breakdown add up to in EXTENDED. */
    private static final class Sum {
        BigDecimal lines = BigDecimal.ZERO;
        BigDecimal charges = BigDecimal.ZERO;
        BigDecimal allowances = BigDecimal.ZERO;
        int entries;

        BigDecimal expected() {
            // The official rules round each sum to cents.
            return cent(lines).add(cent(charges)).subtract(cent(allowances));
        }

        boolean holds(BigDecimal stated) {
            return stated.subtract(expected()).abs().compareTo(Findings.CENT.multiply(BigDecimal.valueOf(entries)))
                    <= 0;
        }
    }

    /**
     * Adds up the detail lines (BT-X-8 DETAIL or not given), allowances, charges and logistics
     * service charges that belong to a breakdown in EXTENDED.
     *
     * @param byRate whether the rate must equal that of the breakdown
     * @param byReason whether the VAT exemption reason text and code must equal those of the breakdown
     */
    private static Sum sum(Invoice invoice, Spec spec, VatBreakdown breakdown, boolean byRate, boolean byReason) {
        Percentage rate = byRate ? breakdown.rate() : null;
        String reason = byReason ? normalize(breakdown.exemptionReason()) : null;
        String code = byReason ? normalize(breakdown.exemptionReasonCode()) : null;
        Sum sum = new Sum();
        for (InvoiceLine line : invoice.lines()) {
            LineVatInformation vat = line.vat();
            if (LineSubtype.counts(line) && vat != null && matches(spec, byRate, rate, vat.category(), vat.rate())
                    && (!byReason || sameReason(reason, code, vat.exemptionReason(), vat.exemptionReasonCode()))) {
                sum.lines = sum.lines.add(value(line.netAmount()));
                sum.entries++;
            }
        }
        for (DocumentAllowanceCharge charge : invoice.charges()) {
            if (matches(spec, byRate, rate, charge.vatCategory(), charge.vatRate()) && (!byReason
                    || sameReason(reason, code, charge.vatExemptionReason(), charge.vatExemptionReasonCode()))) {
                sum.charges = sum.charges.add(value(charge.amount()));
                sum.entries++;
            }
        }
        for (LogisticsServiceCharge charge : invoice.logisticsServiceCharges()) {
            if (matches(spec, byRate, rate, charge.vatCategory(), charge.vatRate()) && (!byReason
                    || sameReason(reason, code, charge.vatExemptionReason(), charge.vatExemptionReasonCode()))) {
                sum.charges = sum.charges.add(value(charge.amount()));
                sum.entries++;
            }
        }
        for (DocumentAllowanceCharge allowance : invoice.allowances()) {
            if (matches(spec, byRate, rate, allowance.vatCategory(), allowance.vatRate()) && (!byReason
                    || sameReason(reason, code, allowance.vatExemptionReason(), allowance.vatExemptionReasonCode()))) {
                sum.allowances = sum.allowances.add(value(allowance.amount()));
                sum.entries++;
            }
        }
        return sum;
    }

    private static boolean sameReason(String reason, String code, String entryReason, String entryCode) {
        return reason.equals(normalize(entryReason)) && code.equals(normalize(entryCode));
    }

    /** XPath {@code normalize-space}, with {@code null} as the empty text. */
    private static String normalize(String text) {
        return text == null ? "" : text.replaceAll("[ \t\r\n]+", " ").trim();
    }

    /** Rounds to cents as XPath {@code round} does: halves go towards positive infinity. */
    private static BigDecimal cent(BigDecimal value) {
        return value.movePointRight(2).add(new BigDecimal("0.5")).setScale(0, RoundingMode.FLOOR).movePointLeft(2);
    }

    /** Tells whether an entry counts towards a breakdown: same category, and if by rate, the same rate. */
    private static boolean matches(Spec spec, boolean byRate, Percentage rate, VatCategory category,
            Percentage itemRate) {
        return spec.category.equals(category) && (!byRate || Objects.equals(rate, itemRate));
    }

    /**
     * Rule 09: the tax amount is zero, or for S, L and M the taxable amount times the rate.
     *
     * @param entries for EXTENDED, the number of lines, allowances and charges of the breakdown:
     *        for S the tax may differ by 0.01 for each; -1 for the rule of EN16931
     */
    private static void taxAmount(Spec spec, VatBreakdown breakdown, String path, int entries, Findings findings) {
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
        if (entries >= 0 && spec.category.equals(VatCategory.STANDARD_RATE)) {
            // BR-FXEXT-S-09b: taxable × rate ÷ 100 rounded as XPath rounds, with the sign kept.
            BigDecimal exact = breakdown.taxableAmount().toBigDecimal().multiply(breakdown.rate().toBigDecimal())
                    .movePointLeft(2);
            BigDecimal rounded = exact.movePointRight(2).add(new BigDecimal("0.5")).setScale(0, RoundingMode.FLOOR)
                    .movePointLeft(2);
            if (tax.subtract(rounded).abs().compareTo(Findings.CENT.multiply(BigDecimal.valueOf(entries))) > 0) {
                findings.error(spec.rule("09"), path + "/BT-117", "The tax amount " + tax.toPlainString()
                        + " of the category '" + spec.name + "' must equal the taxable amount times the rate, "
                        + rounded.toPlainString() + ", give or take 0.01 for each line, allowance and charge "
                        + "with this rate.");
            }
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

    private static boolean usedInLogistics(List<LogisticsServiceCharge> charges, VatCategory category) {
        for (LogisticsServiceCharge charge : charges) {
            if (category.equals(charge.vatCategory())) {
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
        boolean buyerLegal = buyer != null && given(buyer.legalRegistrationIdentifier());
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
