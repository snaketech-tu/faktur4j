package eu.snaketech.faktur4j.core.rules;

import static eu.snaketech.faktur4j.core.rules.Findings.at;

import eu.snaketech.faktur4j.core.model.DocumentAllowanceCharge;
import eu.snaketech.faktur4j.core.model.DocumentTotals;
import eu.snaketech.faktur4j.core.model.Invoice;
import eu.snaketech.faktur4j.core.model.InvoiceLine;
import eu.snaketech.faktur4j.core.model.LineSubtype;
import eu.snaketech.faktur4j.core.model.LogisticsServiceCharge;
import eu.snaketech.faktur4j.core.model.Syntax;
import eu.snaketech.faktur4j.core.model.VatBreakdown;
import eu.snaketech.faktur4j.core.types.Amount;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.List;

/**
 * The calculation rules BR-CO-10 to BR-CO-17 on the document totals and the VAT breakdown.
 *
 * <p>A total that is missing is reported by BR-12 to BR-15 and not checked here. The VAT total
 * (BT-110) is required by BR-CO-15 unless the total with VAT (BT-112) equals the total without VAT
 * (BT-109), which the CII binding of the official artefacts accepts without it; an invoice without
 * VAT should still state it as zero, since UBL always needs it, and for an invoice known to be UBL
 * it is always required. A missing paid amount (BT-113) or
 * rounding amount (BT-114) counts as zero, and a missing sum of allowances or charges (BT-107,
 * BT-108) as zero in BR-CO-13.
 *
 * <p>The profile EXTENDED of Factur-X changes BR-CO-10 to 13 and 15: a stated amount may differ
 * from the calculated one by 0.01 for every amount that goes into the sum, and BR-CO-13 adds up the
 * line amounts, allowances and charges themselves. Only detail lines count (BT-X-8 DETAIL or not
 * given), and the logistics service charges (BT-X-272) count as document level charges. It does
 * not have BR-CO-17. The issues keep the
 * names of EN16931 here; {@link ProfileRuleSets} gives them the names of EXTENDED.
 */
final class CalculationRules {

    private CalculationRules() {
    }

    /**
     * Checks the calculation rules.
     *
     * @param syntax the syntax whose official artefacts to follow where those of CII and UBL differ
     *     (BR-CO-15 without a VAT total, BR-CO-17 at a difference of exactly 1), or {@code null} to
     *     accept the VAT total as CII does and BR-CO-17 as UBL does
     */
    static void check(Invoice invoice, Findings findings, boolean extended, Syntax syntax) {
        DocumentTotals totals = invoice.totals();
        if (totals != null) {
            totals(invoice, totals, findings, extended, syntax == Syntax.UBL);
        }
        List<VatBreakdown> breakdowns = invoice.vatBreakdowns();
        for (int i = 0; i < breakdowns.size(); i++) {
            taxAmount(breakdowns.get(i), at("BG-23", i), syntax == Syntax.CII, findings);
        }
    }

    private static void totals(Invoice invoice, DocumentTotals totals, Findings findings, boolean extended,
            boolean ubl) {
        Amount lineSum = Amount.ZERO;
        int counted = 0;
        for (InvoiceLine line : invoice.lines()) {
            if (!extended || LineSubtype.counts(line)) {
                lineSum = lineSum.plus(orZero(line.netAmount()));
                counted++;
            }
        }
        int allowances = invoice.allowances().size();
        Amount chargeSum = sum(invoice.charges());
        int charges = invoice.charges().size();
        if (extended) {
            for (LogisticsServiceCharge charge : invoice.logisticsServiceCharges()) {
                chargeSum = chargeSum.plus(charge.amount());
            }
            charges += invoice.logisticsServiceCharges().size();
        }
        if (totals.sumOfLineNetAmounts() != null) {
            // The official rule of EXTENDED allows 0.01 for every line, sub-lines included.
            equal("BR-CO-10", "BG-22/BT-106", totals.sumOfLineNetAmounts(), lineSum,
                    "the sum of the line net amounts (BT-131)", extended ? invoice.lines().size() : 0, findings);
        }
        sumOf("BR-CO-11", "BG-22/BT-107", totals.sumOfAllowances(), invoice.allowances(), sum(invoice.allowances()),
                allowances, "document level allowances (BT-92)", extended, findings);
        sumOf("BR-CO-12", "BG-22/BT-108", totals.sumOfCharges(), invoice.charges(), chargeSum, charges,
                extended ? "document level charges (BT-99) and logistics service charges (BT-X-272)"
                        : "document level charges (BT-99)", extended, findings);
        int all = counted + allowances + charges;
        if (extended && totals.totalWithoutVat() != null) {
            Amount expected = lineSum.minus(sum(invoice.allowances())).plus(chargeSum);
            equal("BR-CO-13", "BG-22/BT-109", totals.totalWithoutVat(), expected,
                    "the line net amounts minus the allowances plus the charges", all, findings);
        } else if (!extended && totals.totalWithoutVat() != null && totals.sumOfLineNetAmounts() != null) {
            Amount expected = totals.sumOfLineNetAmounts().minus(orZero(totals.sumOfAllowances()))
                    .plus(orZero(totals.sumOfCharges()));
            equal("BR-CO-13", "BG-22/BT-109", totals.totalWithoutVat(), expected,
                    "BT-106 minus BT-107 plus BT-108", 0, findings);
        }
        if (totals.totalVat() != null && !invoice.vatBreakdowns().isEmpty()) {
            Amount taxSum = Amount.ZERO;
            for (VatBreakdown breakdown : invoice.vatBreakdowns()) {
                taxSum = taxSum.plus(orZero(breakdown.taxAmount()));
            }
            equal("BR-CO-14", "BG-22/BT-110", totals.totalVat(), taxSum,
                    "the sum of the VAT category tax amounts (BT-117)", 0, findings);
        }
        if (totals.totalVat() == null && extended) {
            // The official rule of EXTENDED cannot compare without BT-110 and fails.
            findings.error("BR-CO-15", "BG-22/BT-110", "The invoice total VAT amount must be given, as 0.00 "
                    + "if there is no VAT.");
        } else if (totals.totalVat() == null && ubl) {
            // The UBL binding counts the VAT totals in the invoice currency: there must be one.
            findings.error("BR-CO-15", "BG-22/BT-110", "The invoice total VAT amount must be given, as 0.00 "
                    + "if there is no VAT: UBL always needs it.");
        } else if (totals.totalVat() == null) {
            // Without a VAT total the official artefacts (CII binding) accept the invoice only if
            // BT-112 = BT-109; the UBL writer then writes the sum of the breakdown as BT-110.
            if (totals.totalWithVat() == null || !totals.totalWithVat().equals(totals.totalWithoutVat())) {
                findings.error("BR-CO-15", "BG-22/BT-110", "The invoice total VAT amount must be given, as 0.00 "
                        + "if there is no VAT, unless the total with VAT (BT-112) equals the total without VAT "
                        + "(BT-109).");
            }
        } else if (totals.totalWithVat() != null && totals.totalWithoutVat() != null) {
            equal("BR-CO-15", "BG-22/BT-112", totals.totalWithVat(), totals.totalWithoutVat().plus(totals.totalVat()),
                    "BT-109 plus BT-110", extended ? all : 0, findings);
        }
        if (totals.amountDueForPayment() != null && totals.totalWithVat() != null) {
            Amount expected = totals.totalWithVat().minus(orZero(totals.paidAmount()))
                    .plus(orZero(totals.roundingAmount()));
            equal("BR-CO-16", "BG-22/BT-115", totals.amountDueForPayment(), expected,
                    "BT-112 minus BT-113 plus BT-114", 0, findings);
        }
    }

    /**
     * BR-CO-11 and 12: the sum is given exactly when there are entries, and then equals their
     * amounts. In EXTENDED the logistics service charges count as charges, but do not by themselves
     * require BT-108.
     */
    private static void sumOf(String rule, String path, Amount stated, List<DocumentAllowanceCharge> entries,
            Amount sum, int count, String what, boolean extended, Findings findings) {
        if (stated == null && entries.isEmpty()) {
            return;
        }
        if (stated == null) {
            findings.error(rule, path, "The invoice has " + what + ", so their sum " + sum
                    + " must be given.");
        } else {
            equal(rule, path, stated, sum, "the sum of the " + what, extended ? count : 0, findings);
        }
    }

    private static Amount sum(List<DocumentAllowanceCharge> entries) {
        Amount sum = Amount.ZERO;
        for (DocumentAllowanceCharge entry : entries) {
            sum = sum.plus(orZero(entry.amount()));
        }
        return sum;
    }

    /**
     * Reports a stated amount that differs from the calculated one by more than 0.01 for each of
     * {@code summands} amounts; with no summands the two must be equal.
     */
    private static void equal(String rule, String path, Amount stated, Amount expected, String what,
            int summands, Findings findings) {
        BigDecimal difference = stated.toBigDecimal().subtract(expected.toBigDecimal()).abs();
        BigDecimal tolerance = Findings.CENT.multiply(BigDecimal.valueOf(summands));
        if (difference.compareTo(tolerance) > 0) {
            findings.error(rule, path, "The amount " + stated + " must equal " + what + ", which is " + expected
                    + (summands > 0 ? ", give or take " + Amount.rounded(tolerance) : "") + ".");
        }
    }

    /**
     * BR-CO-17: tax = taxable × rate ÷ 100. As in the official artefacts, a difference below 1 is
     * accepted (in CII also a difference of exactly 1), the signs are not compared, and with no rate
     * or a rate that rounds to 0 the tax must round to 0.
     */
    private static void taxAmount(VatBreakdown breakdown, String path, boolean cii, Findings findings) {
        if (breakdown.taxAmount() == null || breakdown.taxableAmount() == null) {
            return;
        }
        BigDecimal tax = breakdown.taxAmount().toBigDecimal();
        boolean noRate = breakdown.rate() == null || xpathRound(breakdown.rate().toBigDecimal()).signum() == 0;
        if (noRate) {
            if (xpathRound(tax).signum() != 0) {
                findings.error("BR-CO-17", path + "/BT-117", "The tax amount " + tax.toPlainString()
                        + " must be zero, because the VAT rate is zero or not given.");
            }
            return;
        }
        BigDecimal expected = VatCategoryRules.expectedTax(breakdown.taxableAmount(), breakdown.rate());
        int difference = tax.abs().subtract(expected).abs().compareTo(BigDecimal.ONE);
        if (difference > 0 || difference == 0 && !cii) {
            findings.error("BR-CO-17", path + "/BT-117", "The tax amount " + tax.toPlainString()
                    + " must equal the taxable amount times the rate, rounded to two decimals: "
                    + expected.toPlainString() + ".");
        }
    }

    /** Rounds to a whole number as XPath {@code round} does: halves go towards positive infinity. */
    private static BigDecimal xpathRound(BigDecimal value) {
        return value.add(new BigDecimal("0.5")).setScale(0, RoundingMode.FLOOR);
    }

    private static Amount orZero(Amount amount) {
        return amount == null ? Amount.ZERO : amount;
    }
}
