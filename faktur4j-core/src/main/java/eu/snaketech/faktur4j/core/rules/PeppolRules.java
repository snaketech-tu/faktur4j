package eu.snaketech.faktur4j.core.rules;

import static eu.snaketech.faktur4j.core.rules.Findings.at;
import static eu.snaketech.faktur4j.core.rules.Findings.blank;

import eu.snaketech.faktur4j.core.model.AdditionalDocument;
import eu.snaketech.faktur4j.core.model.DirectDebit;
import eu.snaketech.faktur4j.core.model.DocumentAllowanceCharge;
import eu.snaketech.faktur4j.core.model.DocumentTotals;
import eu.snaketech.faktur4j.core.model.Invoice;
import eu.snaketech.faktur4j.core.model.InvoiceLine;
import eu.snaketech.faktur4j.core.model.LineAllowanceCharge;
import eu.snaketech.faktur4j.core.model.PaymentInstructions;
import eu.snaketech.faktur4j.core.model.Period;
import eu.snaketech.faktur4j.core.model.PriceDetails;
import eu.snaketech.faktur4j.core.types.Amount;
import eu.snaketech.faktur4j.core.types.Percentage;
import java.math.BigDecimal;
import java.math.MathContext;
import java.math.RoundingMode;
import java.util.List;
import java.util.regex.Pattern;

/**
 * The rules of the Peppol BIS Billing 3.0 CIUS (PEPPOL-EN16931-R...) and the rule BR-TMP-2 that
 * the official Schematron of XRechnung 3.0 checks for every XRechnung, on top of BR-DE.
 *
 * <p>Only the rules on business terms are here. The rules on the XML itself (R008 no empty
 * elements, R043 the charge indicator, R044 no charge on the price, R053 and R054 the number of
 * tax totals, R101 the type of a line document reference, and BR-TMP-3 to 7 on dates and repeated
 * elements) are kept by the writers; the official validators check them on the written files in the
 * tests.
 *
 * <p>Where the UBL and CII forms of a rule differ, the stricter one is followed: R055 (the signs of
 * BT-110 and BT-111) as in CII, where a VAT total of zero and a negative total in the accounting
 * currency do not agree.
 */
final class PeppolRules {

    /** The difference the rules accept between a stated and a calculated amount, and that for forints. */
    private static final BigDecimal SLACK = new BigDecimal("0.02");
    private static final BigDecimal SLACK_HUF = new BigDecimal("0.5");
    private static final BigDecimal HUNDRED = BigDecimal.valueOf(100);
    /** An absolute URL as BR-TMP-2 wants it: a scheme of two or more characters, then a colon. */
    private static final Pattern ABSOLUTE_URL = Pattern.compile("[a-zA-Z][a-zA-Z0-9+.-]+:.*", Pattern.DOTALL);

    private PeppolRules() {
    }

    static void check(Invoice invoice, Findings findings) {
        BigDecimal slack = invoice.currency() != null && "HUF".equals(invoice.currency().code()) ? SLACK_HUF : SLACK;
        if (invoice.processControl() == null || blank(invoice.processControl().businessProcessType())) {
            findings.error("PEPPOL-EN16931-R001", "BG-2/BT-23", "The business process type must be given.");
        }
        if (invoice.vatAccountingCurrency() != null && invoice.vatAccountingCurrency().equals(invoice.currency())) {
            findings.error("PEPPOL-EN16931-R005", "BT-6", "The VAT accounting currency code must differ from the "
                    + "invoice currency code when it is given.");
        }
        if (invoice.buyer() != null && (invoice.buyer().electronicAddress() == null
                || blank(invoice.buyer().electronicAddress().value()))) {
            findings.error("PEPPOL-EN16931-R010", "BG-7/BT-49", "The buyer electronic address must be given.");
        }
        if (invoice.seller() != null && (invoice.seller().electronicAddress() == null
                || blank(invoice.seller().electronicAddress().value()))) {
            findings.error("PEPPOL-EN16931-R020", "BG-4/BT-34", "The seller electronic address must be given.");
        }
        List<DocumentAllowanceCharge> allowances = invoice.allowances();
        for (int i = 0; i < allowances.size(); i++) {
            DocumentAllowanceCharge entry = allowances.get(i);
            percentage(entry.amount(), entry.baseAmount(), entry.percentage(), at("BG-20", i), "BT-92", "BT-93",
                    "BT-94", slack, findings);
        }
        List<DocumentAllowanceCharge> charges = invoice.charges();
        for (int i = 0; i < charges.size(); i++) {
            DocumentAllowanceCharge entry = charges.get(i);
            percentage(entry.amount(), entry.baseAmount(), entry.percentage(), at("BG-21", i), "BT-99", "BT-100",
                    "BT-101", slack, findings);
        }
        totalVatSign(invoice.totals(), findings);
        directDebitMandate(invoice.paymentInstructions(), findings);
        Period invoicePeriod = invoice.delivery() == null ? null : invoice.delivery().invoicingPeriod();
        List<InvoiceLine> lines = invoice.lines();
        for (int i = 0; i < lines.size(); i++) {
            line(lines.get(i), at("BG-25", i), invoicePeriod, slack, findings);
        }
        List<AdditionalDocument> documents = invoice.additionalDocuments();
        for (int i = 0; i < documents.size(); i++) {
            String location = documents.get(i).externalLocation();
            if (location != null && !ABSOLUTE_URL.matcher(location).matches()) {
                findings.error("BR-TMP-2", at("BG-24", i) + "/BT-124", "The external document location must be an "
                        + "absolute URL with a scheme, such as https://, not '" + location + "'.");
            }
        }
    }

    /** R040 to R042: base amount and percentage come together, and then give the amount. */
    private static void percentage(Amount amount, Amount base, Percentage percentage, String path, String amountTerm,
            String percentageTerm, String baseTerm, BigDecimal slack, Findings findings) {
        if (percentage != null && base == null) {
            findings.error("PEPPOL-EN16931-R041", path + "/" + baseTerm, "An allowance or charge with a percentage ("
                    + percentageTerm + ") must have a base amount (" + baseTerm + ").");
        } else if (percentage == null && base != null) {
            findings.error("PEPPOL-EN16931-R042", path + "/" + percentageTerm, "An allowance or charge with a base "
                    + "amount (" + baseTerm + ") must have a percentage (" + percentageTerm + ").");
        } else if (percentage != null) {
            BigDecimal expected = base.toBigDecimal().multiply(percentage.toBigDecimal())
                    .divide(HUNDRED, MathContext.DECIMAL128);
            BigDecimal stated = amount == null ? BigDecimal.ZERO : amount.toBigDecimal();
            if (stated.subtract(expected).abs().compareTo(slack) > 0) {
                findings.error("PEPPOL-EN16931-R040", path + "/" + amountTerm, "The amount "
                        + stated.toPlainString() + " must equal the base amount times the percentage, "
                        + expected.stripTrailingZeros().toPlainString() + ", give or take " + slack + ".");
            }
        }
    }

    /** R055: the VAT total in the invoice currency and that in the VAT accounting currency have one sign. */
    private static void totalVatSign(DocumentTotals totals, Findings findings) {
        if (totals == null || totals.totalVat() == null || totals.totalVatInAccountingCurrency() == null) {
            return;
        }
        int invoiceSign = totals.totalVat().signum();
        int accountingSign = totals.totalVatInAccountingCurrency().signum();
        boolean bothNegative = invoiceSign < 0 && accountingSign < 0;
        boolean bothNotNegative = invoiceSign >= 0 && accountingSign >= 0;
        if (!bothNegative && !bothNotNegative) {
            findings.error("PEPPOL-EN16931-R055", "BG-22/BT-111", "The VAT total (BT-110) and the VAT total in the "
                    + "accounting currency (BT-111) must have the same sign.");
        }
    }

    /** R061: payment by direct debit (UNTDID 4461 codes 49 and 59) needs the mandate reference. */
    private static void directDebitMandate(PaymentInstructions payment, Findings findings) {
        if (payment == null || payment.paymentMeansTypeCode() == null) {
            return;
        }
        String code = payment.paymentMeansTypeCode().trim();
        DirectDebit debit = payment.directDebit();
        if ((code.equals("49") || code.equals("59")) && (debit == null || blank(debit.mandateReference()))) {
            findings.error("PEPPOL-EN16931-R061", "BG-16/BG-19/BT-89", "Payment by direct debit (payment means type "
                    + "code " + code + ") needs the mandate reference.");
        }
    }

    private static void line(InvoiceLine line, String path, Period invoicePeriod, BigDecimal slack,
            Findings findings) {
        Period period = line.period();
        if (invoicePeriod != null && period != null) {
            if (invoicePeriod.startDate() != null && period.startDate() != null
                    && period.startDate().isBefore(invoicePeriod.startDate())) {
                findings.error("PEPPOL-EN16931-R110", path + "/BG-26/BT-134", "The start date of the line period must "
                        + "not be before the start of the invoicing period (BT-73).");
            }
            if (invoicePeriod.endDate() != null && period.endDate() != null
                    && period.endDate().isAfter(invoicePeriod.endDate())) {
                findings.error("PEPPOL-EN16931-R111", path + "/BG-26/BT-135", "The end date of the line period must "
                        + "not be after the end of the invoicing period (BT-74).");
            }
        }
        List<LineAllowanceCharge> allowances = line.allowances();
        for (int i = 0; i < allowances.size(); i++) {
            LineAllowanceCharge entry = allowances.get(i);
            percentage(entry.amount(), entry.baseAmount(), entry.percentage(), path + "/" + at("BG-27", i), "BT-136",
                    "BT-138", "BT-137", slack, findings);
        }
        List<LineAllowanceCharge> charges = line.charges();
        for (int i = 0; i < charges.size(); i++) {
            LineAllowanceCharge entry = charges.get(i);
            percentage(entry.amount(), entry.baseAmount(), entry.percentage(), path + "/" + at("BG-28", i), "BT-141",
                    "BT-143", "BT-142", slack, findings);
        }
        PriceDetails price = line.price();
        if (price != null) {
            if (price.grossPrice() != null && price.netPrice() != null) {
                BigDecimal discount = price.discount() == null ? BigDecimal.ZERO : price.discount().toBigDecimal();
                BigDecimal expected = price.grossPrice().toBigDecimal().subtract(discount);
                if (price.netPrice().toBigDecimal().compareTo(expected) != 0) {
                    findings.error("PEPPOL-EN16931-R046", path + "/BG-29/BT-146", "The item net price "
                            + price.netPrice() + " must equal the gross price (BT-148) minus the price discount "
                            + "(BT-147), " + expected.toPlainString() + ".");
                }
            }
            if (price.baseQuantity() != null && price.baseQuantity().signum() <= 0) {
                findings.error("PEPPOL-EN16931-R121", path + "/BG-29/BT-149", "The item price base quantity must be "
                        + "above zero.");
            }
            if (!blank(price.baseQuantityUnitCode()) && !blank(line.unitCode())
                    && !price.baseQuantityUnitCode().trim().equals(line.unitCode().trim())) {
                findings.error("PEPPOL-EN16931-R130", path + "/BG-29/BT-150", "The unit of the item price base "
                        + "quantity '" + price.baseQuantityUnitCode() + "' must be the unit of the invoiced quantity "
                        + "(BT-130) '" + line.unitCode() + "'.");
            }
        }
        lineNetAmount(line, path, slack, findings);
    }

    /**
     * R120, a warning: the line net amount is the quantity times the net price per base quantity,
     * plus the line charges, minus the line allowances. As in the official rule, a missing value
     * counts as zero (the net amount, the price) or one (the quantity, the base quantity).
     */
    private static void lineNetAmount(InvoiceLine line, String path, BigDecimal slack, Findings findings) {
        BigDecimal stated = line.netAmount() == null ? BigDecimal.ZERO : line.netAmount().toBigDecimal();
        BigDecimal quantity = line.quantity() == null ? BigDecimal.ONE : line.quantity().toBigDecimal();
        PriceDetails price = line.price();
        BigDecimal netPrice = price == null || price.netPrice() == null ? BigDecimal.ZERO
                : price.netPrice().toBigDecimal();
        BigDecimal baseQuantity = price == null || price.baseQuantity() == null || price.baseQuantity().isZero()
                ? BigDecimal.ONE : price.baseQuantity().toBigDecimal();
        BigDecimal expected = quantity.multiply(netPrice.divide(baseQuantity, MathContext.DECIMAL128))
                .add(roundedSum(line.charges())).subtract(roundedSum(line.allowances()));
        if (stated.subtract(expected).abs().compareTo(slack) > 0) {
            findings.warning("PEPPOL-EN16931-R120", path + "/BT-131", "The line net amount " + stated.toPlainString()
                    + " should equal the quantity times the net price per base quantity, plus the line charges, "
                    + "minus the line allowances: " + expected.setScale(2, RoundingMode.HALF_UP).toPlainString() + ".");
        }
    }

    private static BigDecimal roundedSum(List<LineAllowanceCharge> entries) {
        BigDecimal sum = BigDecimal.ZERO;
        for (LineAllowanceCharge entry : entries) {
            if (entry.amount() != null) {
                sum = sum.add(entry.amount().toBigDecimal());
            }
        }
        return sum.setScale(2, RoundingMode.HALF_UP);
    }
}
