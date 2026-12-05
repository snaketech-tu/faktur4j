package eu.snaketech.faktur4j.core.calc;

import eu.snaketech.faktur4j.core.model.DocumentAllowanceCharge;
import eu.snaketech.faktur4j.core.model.DocumentTotals;
import eu.snaketech.faktur4j.core.model.Invoice;
import eu.snaketech.faktur4j.core.model.InvoiceLine;
import eu.snaketech.faktur4j.core.model.LineAllowanceCharge;
import eu.snaketech.faktur4j.core.model.LineSubtype;
import eu.snaketech.faktur4j.core.model.LogisticsServiceCharge;
import eu.snaketech.faktur4j.core.model.PriceDetails;
import eu.snaketech.faktur4j.core.model.VatBreakdown;
import eu.snaketech.faktur4j.core.model.VatCategory;
import eu.snaketech.faktur4j.core.types.Amount;
import eu.snaketech.faktur4j.core.types.Percentage;
import eu.snaketech.faktur4j.core.types.Quantity;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/**
 * The calculator that follows the calculation rules of EN16931-1.
 *
 * <p>It fills in, in this order:
 *
 * <ol>
 *   <li>The amount of each allowance and charge that has none, on lines and on document level, as
 *       base amount × percentage ÷ 100 (BT-136 from BT-137 and BT-138, BT-92 from BT-93 and BT-94,
 *       and the same for charges).
 *   <li>The net amount of each line that has none (BT-131): invoiced quantity × item net price ÷
 *       item price base quantity, rounded to two decimals, plus the line charges, minus the line
 *       allowances. A line net amount that is set is kept, because EN16931 does not fix how a seller
 *       arrives at it.
 *   <li>The VAT breakdown (BG-23), rebuilt with one entry for each VAT category and rate used by the
 *       lines, document allowances and document charges, in the order in which they first appear.
 *       The taxable amount (BT-116) is the sum of the line net amounts plus charges minus
 *       allowances; the tax amount (BT-117) is the taxable amount × rate ÷ 100, rounded half-up to
 *       two decimals, and zero for the categories Z, E, AE, K, G and O. The breakdown of the
 *       category O gets the rate 0, although its lines have no rate. The exemption reason and
 *       code (BT-120, BT-121) are taken from the breakdown that the invoice had for the same
 *       category and rate, or else for the same category; the categories S, Z, L and M get none,
 *       since they must not have one.
 *   <li>The document totals (BG-22): BT-106 to BT-110, BT-112 and BT-115 are calculated. BT-107 and
 *       BT-108 are only set if the invoice has document allowances or charges. The paid amount
 *       (BT-113), the rounding amount (BT-114) and the VAT total in accounting currency (BT-111)
 *       are kept, since they cannot be derived.
 * </ol>
 *
 * <p>For Factur-X EXTENDED, only detail lines count: a line whose subtype (BT-X-8) is GROUP or
 * INFORMATION gets its net amount filled in but stays out of the VAT breakdown and the totals. The
 * logistics service charges (BT-X-271 to BT-X-274) count as document level charges: they go into
 * the VAT breakdown and into BT-108 and BT-109.
 *
 * <p>Values that are missing and cannot be calculated stay missing, so that the business rules
 * report them; the calculator never throws because an invoice is incomplete. It throws
 * {@link ArithmeticException} only if a sum has more than 38 integer digits. A line or an
 * allowance without a VAT category is left out of the VAT breakdown for the same reason.
 *
 * <p>This class is stateless and thread-safe. Use {@link InvoiceCalculator#en16931()} to get it.
 */
public final class En16931Calculator implements InvoiceCalculator {

    static final En16931Calculator INSTANCE = new En16931Calculator();

    private En16931Calculator() {
    }

    @Override
    public Invoice calculate(Invoice invoice) {
        Objects.requireNonNull(invoice, "Invoice must not be null");
        List<InvoiceLine> lines = new ArrayList<>(invoice.lines().size());
        for (InvoiceLine line : invoice.lines()) {
            lines.add(completeLine(line));
        }
        List<DocumentAllowanceCharge> allowances = completeDocumentLevel(invoice.allowances());
        List<DocumentAllowanceCharge> charges = completeDocumentLevel(invoice.charges());
        List<LogisticsServiceCharge> logistics = invoice.logisticsServiceCharges();
        List<VatBreakdown> breakdowns = vatBreakdowns(lines, allowances, charges, logistics,
                invoice.vatBreakdowns());
        DocumentTotals totals = totals(invoice.totals(), lines, allowances, charges, logistics, breakdowns);
        return invoice.toBuilder()
                .lines(lines)
                .allowances(allowances)
                .charges(charges)
                .vatBreakdowns(breakdowns)
                .totals(totals)
                .build();
    }

    @Override
    public String toString() {
        return "En16931Calculator";
    }

    private static InvoiceLine completeLine(InvoiceLine line) {
        List<LineAllowanceCharge> allowances = completeLineLevel(line.allowances());
        List<LineAllowanceCharge> charges = completeLineLevel(line.charges());
        Amount netAmount = line.netAmount();
        if (netAmount == null) {
            netAmount = lineNetAmount(line, allowances, charges);
        }
        return line.toBuilder().allowances(allowances).charges(charges).netAmount(netAmount).build();
    }

    /** Returns quantity × price ÷ base quantity + charges − allowances, or null if it cannot be calculated. */
    private static Amount lineNetAmount(InvoiceLine line, List<LineAllowanceCharge> allowances,
            List<LineAllowanceCharge> charges) {
        PriceDetails price = line.price();
        Quantity quantity = line.quantity();
        if (price == null || price.netPrice() == null || quantity == null) {
            return null;
        }
        Quantity baseQuantity = price.baseQuantity() == null ? Quantity.ONE : price.baseQuantity();
        if (baseQuantity.signum() <= 0) {
            return null;
        }
        Amount amount = price.netPrice().times(quantity, baseQuantity);
        for (LineAllowanceCharge charge : charges) {
            amount = amount.plus(orZero(charge.amount()));
        }
        for (LineAllowanceCharge allowance : allowances) {
            amount = amount.minus(orZero(allowance.amount()));
        }
        return amount;
    }

    private static List<LineAllowanceCharge> completeLineLevel(List<LineAllowanceCharge> entries) {
        List<LineAllowanceCharge> result = new ArrayList<>(entries.size());
        for (LineAllowanceCharge entry : entries) {
            Amount amount = fromPercentage(entry.amount(), entry.baseAmount(), entry.percentage());
            result.add(amount == entry.amount() ? entry : entry.toBuilder().amount(amount).build());
        }
        return result;
    }

    private static List<DocumentAllowanceCharge> completeDocumentLevel(List<DocumentAllowanceCharge> entries) {
        List<DocumentAllowanceCharge> result = new ArrayList<>(entries.size());
        for (DocumentAllowanceCharge entry : entries) {
            Amount amount = fromPercentage(entry.amount(), entry.baseAmount(), entry.percentage());
            result.add(amount == entry.amount() ? entry : entry.toBuilder().amount(amount).build());
        }
        return result;
    }

    /** Returns the amount if it is set, else base × percentage ÷ 100 if both are set, else null. */
    private static Amount fromPercentage(Amount amount, Amount base, Percentage percentage) {
        if (amount != null || base == null || percentage == null) {
            return amount;
        }
        return base.percentage(percentage);
    }

    private static List<VatBreakdown> vatBreakdowns(List<InvoiceLine> lines,
            List<DocumentAllowanceCharge> allowances, List<DocumentAllowanceCharge> charges,
            List<LogisticsServiceCharge> logistics, List<VatBreakdown> given) {
        Map<VatKey, Amount> taxable = new LinkedHashMap<>();
        for (InvoiceLine line : lines) {
            if (LineSubtype.counts(line) && line.vat() != null) {
                add(taxable, new VatKey(line.vat().category(), line.vat().rate()), line.netAmount());
            }
        }
        for (DocumentAllowanceCharge allowance : allowances) {
            if (allowance.vatCategory() != null) {
                add(taxable, new VatKey(allowance.vatCategory(), allowance.vatRate()),
                        orZero(allowance.amount()).negate());
            }
        }
        for (DocumentAllowanceCharge charge : charges) {
            if (charge.vatCategory() != null) {
                add(taxable, new VatKey(charge.vatCategory(), charge.vatRate()), charge.amount());
            }
        }
        for (LogisticsServiceCharge charge : logistics) {
            add(taxable, new VatKey(charge.vatCategory(), charge.vatRate()), charge.amount());
        }
        List<VatBreakdown> result = new ArrayList<>(taxable.size());
        for (Map.Entry<VatKey, Amount> entry : taxable.entrySet()) {
            VatKey key = entry.getKey();
            Amount taxableAmount = entry.getValue();
            VatBreakdown.Builder builder = VatBreakdown.builder()
                    .category(key.category)
                    .rate(breakdownRate(key))
                    .taxableAmount(taxableAmount)
                    .taxAmount(taxAmount(key, taxableAmount));
            VatBreakdown previous = mayHaveExemptionReason(key.category) ? previous(given, key) : null;
            if (previous != null) {
                builder.exemptionReason(previous.exemptionReason())
                        .exemptionReasonCode(previous.exemptionReasonCode());
            }
            result.add(builder.build());
        }
        return result;
    }

    /**
     * Lines and allowances that are not subject to VAT must not have a rate (BR-O-05 to BR-O-07);
     * their breakdown gets the rate 0, which EN16931 allows and XRechnung requires (BR-DE-14).
     */
    private static Percentage breakdownRate(VatKey key) {
        return key.rate == null && key.category.equals(VatCategory.NOT_SUBJECT_TO_VAT) ? Percentage.ZERO : key.rate;
    }

    private static void add(Map<VatKey, Amount> taxable, VatKey key, Amount amount) {
        Amount sum = taxable.get(key);
        Amount value = orZero(amount);
        taxable.put(key, sum == null ? value : sum.plus(value));
    }

    private static Amount taxAmount(VatKey key, Amount taxableAmount) {
        if (key.rate == null || isZeroTaxCategory(key.category)) {
            return Amount.ZERO;
        }
        return taxableAmount.percentage(key.rate);
    }

    /** The categories whose tax amount EN16931 fixes at zero (rules BR-x-09). */
    static boolean isZeroTaxCategory(VatCategory category) {
        return category.equals(VatCategory.ZERO_RATED)
                || category.equals(VatCategory.EXEMPT)
                || category.equals(VatCategory.REVERSE_CHARGE)
                || category.equals(VatCategory.INTRA_COMMUNITY_SUPPLY)
                || category.equals(VatCategory.EXPORT)
                || category.equals(VatCategory.NOT_SUBJECT_TO_VAT);
    }

    /** S, Z, L and M must not have an exemption reason (rules BR-x-10), so none is carried over to them. */
    private static boolean mayHaveExemptionReason(VatCategory category) {
        return !category.equals(VatCategory.STANDARD_RATE)
                && !category.equals(VatCategory.ZERO_RATED)
                && !category.equals(VatCategory.CANARY_ISLANDS)
                && !category.equals(VatCategory.CEUTA_MELILLA);
    }

    /** The given breakdown for the same category and rate, else the first for the same category. */
    private static VatBreakdown previous(List<VatBreakdown> given, VatKey key) {
        VatBreakdown sameCategory = null;
        for (VatBreakdown breakdown : given) {
            if (key.category.equals(breakdown.category())) {
                if (Objects.equals(key.rate, breakdown.rate())) {
                    return breakdown;
                }
                if (sameCategory == null) {
                    sameCategory = breakdown;
                }
            }
        }
        return sameCategory;
    }

    private static DocumentTotals totals(DocumentTotals given, List<InvoiceLine> lines,
            List<DocumentAllowanceCharge> allowances, List<DocumentAllowanceCharge> charges,
            List<LogisticsServiceCharge> logistics, List<VatBreakdown> breakdowns) {
        Amount lineSum = Amount.ZERO;
        for (InvoiceLine line : lines) {
            if (LineSubtype.counts(line)) {
                lineSum = lineSum.plus(orZero(line.netAmount()));
            }
        }
        Amount allowanceSum = allowances.isEmpty() ? null : sum(allowances);
        Amount chargeSum = charges.isEmpty() && logistics.isEmpty() ? null : sum(charges);
        for (LogisticsServiceCharge charge : logistics) {
            chargeSum = chargeSum.plus(charge.amount());
        }
        Amount withoutVat = lineSum.minus(orZero(allowanceSum)).plus(orZero(chargeSum));
        Amount vat = Amount.ZERO;
        for (VatBreakdown breakdown : breakdowns) {
            vat = vat.plus(breakdown.taxAmount());
        }
        Amount withVat = withoutVat.plus(vat);
        DocumentTotals.Builder builder = given == null ? DocumentTotals.builder() : given.toBuilder();
        Amount paid = given == null ? null : given.paidAmount();
        Amount rounding = given == null ? null : given.roundingAmount();
        return builder
                .sumOfLineNetAmounts(lineSum)
                .sumOfAllowances(allowanceSum)
                .sumOfCharges(chargeSum)
                .totalWithoutVat(withoutVat)
                .totalVat(vat)
                .totalWithVat(withVat)
                .amountDueForPayment(withVat.minus(orZero(paid)).plus(orZero(rounding)))
                .build();
    }

    private static Amount sum(List<DocumentAllowanceCharge> entries) {
        Amount sum = Amount.ZERO;
        for (DocumentAllowanceCharge entry : entries) {
            sum = sum.plus(orZero(entry.amount()));
        }
        return sum;
    }

    private static Amount orZero(Amount amount) {
        return amount == null ? Amount.ZERO : amount;
    }

    /** A VAT category with its rate; the rate may be missing. */
    private static final class VatKey {

        final VatCategory category;
        final Percentage rate;

        VatKey(VatCategory category, Percentage rate) {
            this.category = category;
            // Category O has no rate (BR-O-05 to BR-O-07); a 0 % given anyway must not split its breakdown.
            this.rate = category.equals(VatCategory.NOT_SUBJECT_TO_VAT) && rate != null
                    && rate.toBigDecimal().signum() == 0 ? null : rate;
        }

        @Override
        public boolean equals(Object obj) {
            if (!(obj instanceof VatKey)) {
                return false;
            }
            VatKey other = (VatKey) obj;
            return category.equals(other.category) && Objects.equals(rate, other.rate);
        }

        @Override
        public int hashCode() {
            return 31 * category.hashCode() + Objects.hashCode(rate);
        }
    }
}
