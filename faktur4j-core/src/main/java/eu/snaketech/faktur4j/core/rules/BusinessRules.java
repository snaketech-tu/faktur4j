package eu.snaketech.faktur4j.core.rules;

import eu.snaketech.faktur4j.core.calc.CalculationMode;
import eu.snaketech.faktur4j.core.model.Invoice;
import eu.snaketech.faktur4j.core.model.InvoiceLine;
import eu.snaketech.faktur4j.core.model.Profile;
import eu.snaketech.faktur4j.core.model.Specification;
import eu.snaketech.faktur4j.core.model.SubInvoiceLines;
import eu.snaketech.faktur4j.core.model.Syntax;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/**
 * Checks an invoice against the business rules of EN16931-1.
 *
 * <p>The rules are those of the EN16931 core invoice model as the CEN validation artefacts check
 * them:
 *
 * <ul>
 *   <li>BR-01 to BR-65: required terms and groups, and conditions between them.
 *   <li>BR-CO-03 to BR-CO-26: conditions and calculations across terms.
 *   <li>The VAT category rules BR-S, BR-Z, BR-E, BR-AE, BR-IC, BR-G, BR-O, BR-IP (IGIC, code L)
 *       and BR-IG (IPSI, code M), numbered 01 to 14. The identifiers and the rates follow the rule
 *       texts of the CEN artefacts and their CII binding; the UBL binding swaps BR-IP and BR-IG.
 *   <li>BR-CL-01 to BR-CL-26: every code comes from the code list of its business term, see
 *       {@link eu.snaketech.faktur4j.core.codes.CodeLists}.
 * </ul>
 *
 * <p>Rules that the model types already guarantee are not checked again: an item price is never
 * negative (BR-27, BR-28) and an amount never has more than two decimals (BR-DEC). The rules that
 * compare a reason code with a reason text (BR-CO-05 to BR-CO-08) cannot be checked by a machine
 * and are left out, as in the official artefacts. Where the official artefacts allow a rounding
 * difference below 1 between a stated and a calculated amount (BR-CO-17 and the taxable and tax
 * amounts of the categories S, L and M), so does this class, so that it agrees with them; for
 * BR-CO-17 the CII binding also accepts a difference of exactly 1, the UBL binding does not, and this
 * class does so for CII only (see {@link #check(Invoice, Syntax)}). The split payment rules (BR-B,
 * category B, used only in Italy) are not part of this set.
 *
 * <p>The profiles of Factur-X and ZUGFeRD check a part of these rules, see
 * {@link #forProfile(Profile)}: MINIMUM and BASIC WL have no invoice lines and leave out the rules
 * on what they do not hold, and EXTENDED allows a rounding difference of 0.01 per amount in the
 * calculations.
 *
 * <p>Sub-lines (BT-X-8, BT-X-304) and logistics service charges (BT-X-271 to BT-X-274) exist only
 * in EXTENDED. An invoice that uses them and is checked with the rules of another profile gets the
 * error PROFILE-01, a rule of this library: the schemas of the other profiles do not allow them, and
 * their amounts would be counted differently. MINIMUM, which has neither lines nor charges, and
 * BASIC WL, which has no lines, only report the terms they could hold. For XRechnung PROFILE-01 is
 * a warning. An invoice of the XRechnung extension may have parent lines without subtypes: these
 * are its sub invoice lines (see {@link SubInvoiceLines}), which UBL holds and CII only warns about
 * (BR-DEX-15), see {@link #check(Invoice, Syntax)}.
 *
 * <p>Every rule is checked and every issue is reported; a check never throws because the invoice is
 * incomplete. Instances are immutable and thread-safe.
 */
public final class BusinessRules {

    private static final Map<Profile, BusinessRules> WITH_CALCULATION = new EnumMap<>(Profile.class);
    private static final Map<Profile, BusinessRules> WITHOUT_CALCULATION = new EnumMap<>(Profile.class);

    static {
        for (Profile profile : Profile.values()) {
            WITH_CALCULATION.put(profile, new BusinessRules(true, profile));
            WITHOUT_CALCULATION.put(profile, new BusinessRules(false, profile));
        }
    }

    private static final BusinessRules ALL = WITH_CALCULATION.get(Profile.EN16931);
    private static final BusinessRules XRECHNUNG = WITH_CALCULATION.get(Profile.XRECHNUNG);

    private final boolean calculation;
    private final Profile profile;

    private BusinessRules(boolean calculation, Profile profile) {
        this.calculation = calculation;
        this.profile = profile;
    }

    /**
     * Returns all business rules of EN16931-1.
     *
     * @return the shared instance
     */
    public static BusinessRules en16931() {
        return ALL;
    }

    /**
     * Returns the business rules of XRechnung 3.0: all rules of EN16931-1 and the rules of the
     * German CIUS (BR-DE), and the rules of the Peppol BIS Billing 3.0 artefact that the XRechnung
     * Schematron includes (PEPPOL-EN16931-R001 to R130, BR-TMP-2).
     *
     * <p>The rules on the invoice type code (BR-DE-17), on IBANs (BR-DE-19, BR-DE-20), on the
     * specification identifier (BR-DE-21), on corrected invoices (BR-DE-26), on the form of the
     * telephone number and the email address of the seller contact (BR-DE-27, BR-DE-28) and on
     * the delivery date (BR-DE-TMP-32) give warnings, as in the official artefacts, and so do the
     * code list rules on item identifier schemes (BR-CL-21) and units (BR-CL-23), which the KoSIT
     * validator lowers to warnings for XRechnung; an invoice
     * with warnings only is valid. The cash discount rule (BR-DE-18) looks at the payment terms
     * (BT-20) as they are, including their line breaks.
     *
     * <p>An invoice with the specification identifier of the XRechnung extension
     * ({@link Specification#XRECHNUNG_3_0_EXTENSION}) is also checked with the rules of the extension
     * (BR-DEX-01 to 15), and one with the identifier of the invoice for clean vehicles
     * ({@link Specification#XRECHNUNG_3_0_CVD}) with BR-DE-CVD-01 to 06-b and BR-TMP-CVD-01. Where
     * these replace a rule of EN16931, as the KoSIT configuration does, the replaced rule is left out
     * for such an invoice: BR-CL-10, 11, 21, 24, 25, 26 and BR-CO-16 for the extension, BR-CL-13 for
     * clean vehicles.
     *
     * @return the shared instance
     */
    public static BusinessRules xrechnung() {
        return XRECHNUNG;
    }

    /**
     * Returns the business rules of a profile of Factur-X and ZUGFeRD, as its official Schematron
     * (Factur-X 1.09.2) checks them.
     *
     * <ul>
     *   <li>{@link Profile#MINIMUM} and {@link Profile#BASIC_WL}: the rules on the terms these
     *       profiles hold. There are no rules on invoice lines, and MINIMUM checks neither the VAT
     *       breakdown nor the calculations.
     *   <li>{@link Profile#BASIC}: the rules of EN16931 without those on terms BASIC does not have.
     *   <li>{@link Profile#EN16931}: all rules of EN16931-1, as {@link #en16931()}.
     *   <li>{@link Profile#EXTENDED}: the rules of EN16931 as EXTENDED changes them. The
     *       calculation rules accept a difference of 0.01 per amount that goes into a sum, and the
     *       changed rules have the names EXTENDED gives them, such as BR-FXEXT-CO-10. A few rules of
     *       EN16931 are not part of EXTENDED, among them BR-CO-17 and the rules that forbid an
     *       exemption reason for the categories S and Z. EXTENDED adds BR-CO-25: an invoice
     *       with an amount due for payment above zero must have a payment due date or payment terms.
     *   <li>{@link Profile#XRECHNUNG}: the rules of XRechnung, as {@link #xrechnung()}.
     * </ul>
     *
     * <p>The Factur-X profiles follow the CII artefacts of CEN in the VAT category rules BR-x-01
     * and BR-x-08 and in BR-CO-17, while {@link #en16931()} and {@link #xrechnung()} follow the UBL
     * artefacts there unless {@link #check(Invoice, Syntax)} is told the invoice is CII. For
     * EXTENDED the rules on the modelled additional terms are checked too: the sub-line rules
     * BR-FXEXT-06 and 11, and the group sums BR-FXEXT-08 and 12. The code list rules (BR-CL) are
     * checked for every profile.
     *
     * @param profile the profile
     * @return the shared instance for the profile
     * @throws NullPointerException if the profile is {@code null}
     */
    public static BusinessRules forProfile(Profile profile) {
        Objects.requireNonNull(profile, "Profile must not be null");
        return WITH_CALCULATION.get(profile);
    }

    /**
     * Returns the business rules that an invoice claims to follow: those of the profile that its
     * specification identifier (BT-24) names (see {@link #forProfile(Profile)}), or those of
     * EN16931-1 if it names none.
     *
     * @param invoice the invoice
     * @return the shared instance for the invoice
     * @throws NullPointerException if the invoice is {@code null}
     */
    public static BusinessRules matching(Invoice invoice) {
        Objects.requireNonNull(invoice, "Invoice must not be null");
        Profile profile = Profile.of(invoice);
        return profile == null ? ALL : forProfile(profile);
    }

    /**
     * Returns the business rules of EN16931-1 to check in a calculation mode: all of them, or for
     * {@link CalculationMode#TRUST} all but the calculation rules.
     *
     * @param mode the calculation mode
     * @return the shared instance for the mode
     * @throws NullPointerException if the mode is {@code null}
     */
    public static BusinessRules forMode(CalculationMode mode) {
        Objects.requireNonNull(mode, "Calculation mode must not be null");
        return mode.checksCalculation() ? ALL : ALL.withoutCalculationRules();
    }

    /**
     * Returns these rules without the calculation rules: BR-CO-10 to BR-CO-17 and the rules on the
     * taxable and tax amounts of each VAT category (numbered 08 and 09).
     *
     * @return the rules without the calculation rules
     */
    public BusinessRules withoutCalculationRules() {
        return WITHOUT_CALCULATION.get(profile);
    }

    /**
     * Tells whether the calculation rules are checked.
     *
     * @return {@code true} unless these rules come from {@link #withoutCalculationRules()}
     */
    public boolean checksCalculation() {
        return calculation;
    }

    /**
     * Tells whether the rules of XRechnung are checked in addition to those of EN16931-1.
     *
     * @return {@code true} for the rules of {@link #xrechnung()}
     */
    public boolean checksXRechnung() {
        return profile == Profile.XRECHNUNG;
    }

    /**
     * Returns the profile whose rules are checked.
     *
     * @return the profile; {@link Profile#EN16931} for {@link #en16931()}
     */
    public Profile profile() {
        return profile;
    }

    /**
     * Checks an invoice.
     *
     * @param invoice the invoice
     * @return the issues found; {@link ValidationResult#isValid()} tells whether there are errors
     * @throws NullPointerException if the invoice is {@code null}
     */
    public ValidationResult check(Invoice invoice) {
        return check(invoice, null);
    }

    /**
     * Checks an invoice written in or read from a syntax, as the official artefacts of that syntax
     * do where the CEN artefacts for CII and UBL differ. This matters for {@link #en16931()} and
     * {@link #xrechnung()}, whose invoices exist in both syntaxes; the Factur-X profiles exist in CII
     * only and are always checked as CII.
     *
     * <ul>
     *   <li>{@link Syntax#CII}: the VAT category rules BR-x-01 also refuse a VAT breakdown of a
     *       category that no line, allowance or charge uses, rule 08 compares the rounded sums with
     *       the tolerances of the CII artefacts, and BR-CO-17 accepts a difference of exactly 1.
     *   <li>{@link Syntax#UBL}: BR-CO-15 needs the invoice total VAT amount (BT-110), as UBL always
     *       does; CII accepts an invoice without it if the total with VAT (BT-112) equals the total
     *       without VAT (BT-109).
     *   <li>{@code null}: as {@link #check(Invoice)}: the VAT category rules and BR-CO-17 as in UBL,
     *       BR-CO-15 as in CII.
     * </ul>
     *
     * <p>The XRechnung extension has rules that exist in one syntax only: in UBL its sub invoice lines
     * (see {@link SubInvoiceLines}) are checked by BR-DEX-02 and 03 while the rules of EN16931 only
     * see the top-level lines, and in CII a parent line identifier (BT-X-304) only gets the warning
     * BR-DEX-15, as CII has no sub invoice lines. Without a syntax the invoice is checked as UBL
     * there, the only syntax that can hold them.
     *
     * @param invoice the invoice
     * @param syntax the syntax, or {@code null} if it is not known
     * @return the issues found; {@link ValidationResult#isValid()} tells whether there are errors
     * @throws NullPointerException if the invoice is {@code null}
     */
    public ValidationResult check(Invoice invoice, Syntax syntax) {
        Objects.requireNonNull(invoice, "Invoice must not be null");
        boolean xrechnung = profile == Profile.XRECHNUNG;
        XRechnungVariantRules.Variant variant = xrechnung ? XRechnungVariantRules.variant(invoice)
                : XRechnungVariantRules.Variant.CIUS;
        List<Issue> issues;
        boolean subInvoiceLines = xrechnung && syntax != Syntax.CII && SubInvoiceLines.used(invoice)
                && invoice.logisticsServiceCharges().isEmpty();
        if (subInvoiceLines) {
            issues = withSubInvoiceLines(invoice, syntax);
        } else {
            issues = checkLines(invoice, syntax);
        }
        if (xrechnung) {
            Findings findings = new Findings();
            XRechnungVariantRules.check(invoice, variant, findings);
            issues.addAll(findings.issues());
        }
        issues = new ArrayList<>(ProfileRuleSets.apply(profile, issues));
        if (xrechnung) {
            lowerToWarnings(issues);
            issues.removeIf(issue -> XRechnungVariantRules.superseded(variant, issue.ruleId()));
        }
        if (variant == XRechnungVariantRules.Variant.EXTENSION && syntax == Syntax.CII && hasParentLines(invoice)) {
            issues.add(Issue.of("BR-DEX-15", Severity.WARNING, "BG-25/BT-X-304", "The invoice has parent line "
                    + "identifiers (BT-X-304), the sub invoice lines of the XRechnung extension, which CII cannot "
                    + "express: its lines all count as lines of their own. Write the invoice as UBL."));
        } else if (!subInvoiceLines && usesTermsOfExtended(invoice, profile)) {
            issues.add(Issue.of("PROFILE-01", xrechnung ? Severity.WARNING : Severity.ERROR,
                    "BT-24", "The invoice uses sub-lines (BT-X-8, "
                    + "BT-X-304) or logistics service charges (BT-X-271 to BT-X-274), which only the profile "
                    + "EXTENDED has, but it is checked as " + profileName() + ". Give it the specification "
                    + "identifier of EXTENDED (BT-24)."));
        }
        return ValidationResult.of(issues);
    }

    /**
     * Checks the rules of the profile, but for the rules of the XRechnung variants.
     *
     * @param syntax the syntax of the invoice, or {@code null} if it is not known
     */
    private List<Issue> checkLines(Invoice invoice, Syntax syntax) {
        Findings findings = new Findings();
        boolean extended = profile == Profile.EXTENDED;
        InvoiceRules.check(invoice, findings, extended);
        // The Factur-X profiles exist only in CII; EN16931 and XRechnung also in UBL.
        Syntax effective = profile != Profile.EN16931 && profile != Profile.XRECHNUNG ? Syntax.CII : syntax;
        VatCategoryRules.check(invoice, findings, calculation, extended, effective == Syntax.CII);
        if (calculation) {
            CalculationRules.check(invoice, findings, extended, effective);
        }
        if (extended) {
            InvoiceRules.paymentDue(invoice, findings);
        }
        // The Factur-X Schematron of BASIC WL and BASIC leaves the split payment (B) out of its VAT
        // categories; EN16931 (for CII and UBL alike) and EXTENDED have it.
        CodeListRules.check(invoice, findings, profile != Profile.BASIC && profile != Profile.BASIC_WL, extended);
        if (profile == Profile.XRECHNUNG) {
            XRechnungRules.check(invoice, findings);
        }
        return new ArrayList<>(findings.issues());
    }

    /**
     * Checks an XRechnung extension invoice with sub invoice lines as the UBL artefacts do: the rules
     * on lines and amounts see only the top-level lines ({@code cac:InvoiceLine}), and of the rules on
     * the sub invoice lines only those whose context matches anywhere in the document apply to them:
     * the code lists, the item attributes (BR-54) and the price rules of Peppol (R046, R130).
     */
    private List<Issue> withSubInvoiceLines(Invoice invoice, Syntax syntax) {
        List<InvoiceLine> lines = invoice.lines();
        List<Integer> topLevel = new ArrayList<>();
        for (int i = 0; i < lines.size(); i++) {
            if (lines.get(i).parentIdentifier() == null) {
                topLevel.add(i);
            }
        }
        List<Issue> issues = new ArrayList<>();
        Invoice topLevelOnly = invoice.toBuilder().lines(SubInvoiceLines.topLevel(invoice)).build();
        for (Issue issue : checkLines(topLevelOnly, syntax)) {
            int line = lineIndex(issue.path());
            if (line < 0) {
                issues.add(issue);
            } else {
                String path = Findings.at("BG-25", topLevel.get(line))
                        + issue.path().substring(issue.path().indexOf(']') + 1);
                issues.add(Issue.of(issue.ruleId(), issue.severity(), path, issue.message()));
            }
        }
        for (Issue issue : checkLines(invoice, syntax)) {
            int line = lineIndex(issue.path());
            if (line >= 0 && lines.get(line).parentIdentifier() != null && appliesToSubInvoiceLines(issue.ruleId())) {
                issues.add(issue);
            }
        }
        return issues;
    }

    private static boolean appliesToSubInvoiceLines(String ruleId) {
        return ruleId.startsWith("BR-CL-") || ruleId.equals("BR-54") || ruleId.equals("PEPPOL-EN16931-R046")
                || ruleId.equals("PEPPOL-EN16931-R130");
    }

    /** The index of the line a path starts with, as {@code BG-25[2]/BT-131}, or -1. */
    private static int lineIndex(String path) {
        if (path == null || !path.startsWith("BG-25[")) {
            return -1;
        }
        return Integer.parseInt(path.substring(6, path.indexOf(']'))) - 1;
    }

    private static boolean hasParentLines(Invoice invoice) {
        for (InvoiceLine line : invoice.lines()) {
            if (line.parentIdentifier() != null) {
                return true;
            }
        }
        return false;
    }

    /**
     * The XRechnung configuration of the KoSIT validator accepts an invoice that breaks BR-CL-21 (the
     * scheme of an item standard identifier) or BR-CL-23 (a unit code): it lowers both to warnings.
     */
    private static void lowerToWarnings(List<Issue> issues) {
        for (int i = 0; i < issues.size(); i++) {
            Issue issue = issues.get(i);
            if (issue.severity() == Severity.ERROR
                    && (issue.ruleId().equals("BR-CL-21") || issue.ruleId().equals("BR-CL-23"))) {
                issues.set(i, Issue.of(issue.ruleId(), Severity.WARNING, issue.path(), issue.message()));
            }
        }
    }

    /** Whether the invoice holds EXTENDED terms that the profile cannot hold, as CiiWriter sees it. */
    private static boolean usesTermsOfExtended(Invoice invoice, Profile profile) {
        switch (profile) {
            case EXTENDED:
            case MINIMUM:
                return false;
            case BASIC_WL:
                return !invoice.logisticsServiceCharges().isEmpty();
            default:
                return Profile.needsExtended(invoice);
        }
    }

    @Override
    public String toString() {
        return "BusinessRules[" + profileName()
                + (calculation ? "]" : " without calculation rules]");
    }

    private String profileName() {
        switch (profile) {
            case EN16931:
                return "EN16931";
            case XRECHNUNG:
                return "XRechnung";
            case BASIC_WL:
                return "BASIC WL";
            default:
                return profile.name();
        }
    }
}
