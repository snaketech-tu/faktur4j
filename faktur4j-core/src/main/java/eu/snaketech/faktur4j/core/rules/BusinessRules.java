package eu.snaketech.faktur4j.core.rules;

import eu.snaketech.faktur4j.core.calc.CalculationMode;
import eu.snaketech.faktur4j.core.model.Invoice;
import eu.snaketech.faktur4j.core.model.ProcessControl;
import eu.snaketech.faktur4j.core.model.Specification;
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
 * BR-CO-17 the CII binding also accepts a difference of exactly 1, the UBL binding and this class do
 * not. The split payment rules (BR-B, category B, used only in Italy) are not part of this set.
 *
 * <p>Every rule is checked and every issue is reported; a check never throws because the invoice is
 * incomplete. Instances are immutable and thread-safe.
 */
public final class BusinessRules {

    private static final BusinessRules ALL = new BusinessRules(true, false);
    private static final BusinessRules WITHOUT_CALCULATION = new BusinessRules(false, false);
    private static final BusinessRules XRECHNUNG = new BusinessRules(true, true);
    private static final BusinessRules XRECHNUNG_WITHOUT_CALCULATION = new BusinessRules(false, true);

    private final boolean calculation;
    private final boolean xrechnung;

    private BusinessRules(boolean calculation, boolean xrechnung) {
        this.calculation = calculation;
        this.xrechnung = xrechnung;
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
     * German CIUS (BR-DE).
     *
     * <p>The rules on the invoice type code (BR-DE-17), on IBANs (BR-DE-19, BR-DE-20), on the
     * specification identifier (BR-DE-21), on corrected invoices (BR-DE-26), on the form of the
     * telephone number and the email address of the seller contact (BR-DE-27, BR-DE-28) and on
     * the delivery date (BR-DE-TMP-32) give warnings, as in the official artefacts; an invoice
     * with warnings only is valid. The cash discount rule (BR-DE-18) looks at the payment terms
     * (BT-20) as they are, including their line breaks.
     *
     * @return the shared instance
     */
    public static BusinessRules xrechnung() {
        return XRECHNUNG;
    }

    /**
     * Returns the business rules that an invoice claims to follow: those of XRechnung if its
     * specification identifier (BT-24) names XRechnung, otherwise those of EN16931-1.
     *
     * @param invoice the invoice
     * @return the shared instance for the invoice
     * @throws NullPointerException if the invoice is {@code null}
     */
    public static BusinessRules matching(Invoice invoice) {
        Objects.requireNonNull(invoice, "Invoice must not be null");
        ProcessControl control = invoice.processControl();
        return control != null && Specification.isXRechnung(control.specificationIdentifier()) ? XRECHNUNG : ALL;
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
        return mode.checksCalculation() ? ALL : WITHOUT_CALCULATION;
    }

    /**
     * Returns these rules without the calculation rules: BR-CO-10 to BR-CO-17 and the rules on the
     * taxable and tax amounts of each VAT category (numbered 08 and 09).
     *
     * @return the rules without the calculation rules
     */
    public BusinessRules withoutCalculationRules() {
        return xrechnung ? XRECHNUNG_WITHOUT_CALCULATION : WITHOUT_CALCULATION;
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
        return xrechnung;
    }

    /**
     * Checks an invoice.
     *
     * @param invoice the invoice
     * @return the issues found; {@link ValidationResult#isValid()} tells whether there are errors
     * @throws NullPointerException if the invoice is {@code null}
     */
    public ValidationResult check(Invoice invoice) {
        Objects.requireNonNull(invoice, "Invoice must not be null");
        Findings findings = new Findings();
        InvoiceRules.check(invoice, findings);
        VatCategoryRules.check(invoice, findings, calculation);
        if (calculation) {
            CalculationRules.check(invoice, findings);
        }
        CodeListRules.check(invoice, findings);
        if (xrechnung) {
            XRechnungRules.check(invoice, findings);
        }
        return findings.result();
    }

    @Override
    public String toString() {
        return "BusinessRules[" + (xrechnung ? "XRechnung" : "EN16931")
                + (calculation ? "]" : " without calculation rules]");
    }
}
