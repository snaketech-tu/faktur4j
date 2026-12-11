package eu.snaketech.faktur4j.pdf.check;

import eu.snaketech.faktur4j.core.model.Buyer;
import eu.snaketech.faktur4j.core.model.CreditTransfer;
import eu.snaketech.faktur4j.core.model.DocumentTotals;
import eu.snaketech.faktur4j.core.model.Invoice;
import eu.snaketech.faktur4j.core.model.PaymentInstructions;
import eu.snaketech.faktur4j.core.model.Seller;
import eu.snaketech.faktur4j.core.model.VatBreakdown;
import eu.snaketech.faktur4j.core.rules.Issue;
import eu.snaketech.faktur4j.core.rules.Severity;
import eu.snaketech.faktur4j.core.rules.ValidationResult;
import eu.snaketech.faktur4j.core.types.Amount;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;

/**
 * Checks that the visible document of a hybrid invoice shows what its embedded XML says.
 *
 * <p>In ZUGFeRD and Factur-X the PDF and the XML are two views of one invoice, and the two must
 * not contradict each other. This check looks up the terms that matter most, such as the invoice
 * number, the dates, the parties and the totals, in the text of the PDF pages. A term that the XML
 * has but the visible document does not show, or shows with another value, is reported.
 *
 * <pre>{@code
 * String text = HybridPdfInspector.create().inspect(pdf).visibleText();
 * ValidationResult result = VisibleContentCheck.create().check(invoice, text);
 * }</pre>
 *
 * <p>The check knows the usual ways of writing amounts ({@code 1.234,56}, {@code 1,234.56},
 * {@code 1 234,56}, {@code 1'234.56}; a whole amount also as {@code 70,-}, and as {@code 70} next to
 * its currency such as {@code 70 €} or {@code EUR 70}) and dates ({@code 05.12.2026}, {@code 2026-12-05},
 * {@code 5. Dezember 2026}, {@code December 5, 2026}, {@code 5 décembre 2026}, {@code 5 dicembre 2026},
 * {@code 5 de diciembre de 2026}, {@code 5 december 2026} and more; month names in German, English,
 * French, Italian, Spanish, Dutch and Portuguese). A date with the month first is only taken in the
 * American form with slashes, {@code 12/05/2026}; as {@code 04/05/2026} can mean either order,
 * such a date is found in both. Names, VAT identifiers and IBANs are compared on their letters and
 * digits, without regard to case, accents and spacing ({@code WEISS GMBH} is {@code Weiß GmbH}).
 * A German tax number is also found in its other form, regional ({@code 21/815/08150}) or nationwide
 * ({@code 1121081508150}).
 *
 * <p>An amount has to be shown with its sign: a negative amount with a minus before or after it
 * ({@code -100,00}, {@code - 100,00}, {@code 100,00-}) or in brackets ({@code (100,00)}), a positive
 * amount without. Only a credit note may show its amounts either way, as credit notes print them in
 * many ways. An amount that stands right next to the sign or code of another currency than the
 * invoice has, such as {@code 100,00 USD} in an invoice in euros, does not count. Amounts of zero are
 * not looked up: a zero is easily found anywhere, and an invoice need not show a VAT total of zero.
 *
 * <p>The rules and their severity:
 * <table>
 * <caption>Rules of the check</caption>
 * <tr><th>Rule</th><th>Term</th><th>Severity</th></tr>
 * <tr><td>VIS-00</td><td>the visible document has text at all</td><td>warning</td></tr>
 * <tr><td>VIS-01</td><td>BT-1 invoice number</td><td>error</td></tr>
 * <tr><td>VIS-02</td><td>BT-2 issue date</td><td>error</td></tr>
 * <tr><td>VIS-03</td><td>BT-27 seller name, or else BT-28 seller trading name</td><td>error</td></tr>
 * <tr><td>VIS-04</td><td>BT-44 buyer name, or else BT-45 buyer trading name</td><td>error</td></tr>
 * <tr><td>VIS-05</td><td>BT-31 seller VAT identifier or BT-32 seller tax registration</td><td>error</td></tr>
 * <tr><td>VIS-06</td><td>BT-109 total without VAT</td><td>error</td></tr>
 * <tr><td>VIS-07</td><td>BT-110 total VAT</td><td>error</td></tr>
 * <tr><td>VIS-08</td><td>BT-112 total with VAT</td><td>error</td></tr>
 * <tr><td>VIS-09</td><td>BT-115 amount due for payment</td><td>error</td></tr>
 * <tr><td>VIS-10</td><td>BT-84 IBAN or account of each credit transfer</td><td>error</td></tr>
 * <tr><td>VIS-11</td><td>BT-9 payment due date</td><td>warning</td></tr>
 * <tr><td>VIS-12</td><td>BT-117 VAT amount of each VAT rate, if there is more than one</td><td>warning</td></tr>
 * <tr><td>VIS-13</td><td>BT-48 buyer VAT identifier</td><td>warning</td></tr>
 * </table>
 *
 * <p>A whole amount that is found only as a bare number, such as {@code 70} for 70.00 with no
 * currency next to it, may as well be a quantity, a house number or a year. The rule then gives a
 * warning instead of an error.
 *
 * <p>If the visible document has no text, for example because it is a scan, nothing can be
 * compared: the result then has only the warning VIS-00, and {@link ValidationResult#isValid()} is
 * {@code true}. A hybrid invoice may be a scan, so this is no error; treat VIS-00 as one where the
 * visible document has to be proven to match.
 *
 * <p>The check sees only the text it is given; whether that text can be seen on the page is up to
 * whoever extracts it. {@code HybridPdfInspector} leaves out invisible text, tiny text and text
 * outside the page, but not text hidden behind other content or in the colour of the background.
 *
 * <p>Instances are immutable and thread-safe.
 */
public final class VisibleContentCheck {

    private static final VisibleContentCheck INSTANCE = new VisibleContentCheck();

    /** The document types of UNTDID 1001 that are credit notes, as EN 16931 and the renderer know them. */
    private static final Set<String> CREDIT_NOTES = new HashSet<>(Arrays.asList(
            "81", "83", "261", "262", "296", "308", "381", "396", "420", "458", "532"));

    private VisibleContentCheck() {
    }

    /**
     * Returns the check.
     *
     * @return the check
     */
    public static VisibleContentCheck create() {
        return INSTANCE;
    }

    /**
     * Compares an invoice with the text of its visible document.
     *
     * @param invoice the invoice read from the embedded XML
     * @param visibleText the text of all pages of the PDF, in reading order
     * @return the differences found; valid if the visible document shows every checked term
     * @throws NullPointerException if an argument is {@code null}
     */
    public ValidationResult check(Invoice invoice, String visibleText) {
        Objects.requireNonNull(invoice, "Invoice must not be null");
        Objects.requireNonNull(visibleText, "Visible text must not be null");
        VisibleText text = VisibleText.of(visibleText);
        List<Issue> issues = new ArrayList<>();
        if (text.isEmpty()) {
            issues.add(Issue.of("VIS-00", Severity.WARNING, "PDF",
                    "The visible document has no text (for example a scan), so it cannot be compared "
                            + "with the embedded XML."));
            return ValidationResult.of(issues);
        }
        if (invoice.number() != null && !text.containsToken(invoice.number())) {
            issues.add(Issue.of("VIS-01", Severity.ERROR, "BT-1",
                    "The invoice number " + invoice.number() + " is not shown in the visible document."));
        }
        date(text, invoice.issueDate(), "VIS-02", Severity.ERROR, "BT-2", "issue date", issues);
        Seller seller = invoice.seller();
        if (seller != null) {
            name(text, seller.name(), seller.tradingName(), "VIS-03", "BT-27", "seller", issues);
            sellerTaxIdentifier(text, seller, issues);
        }
        Buyer buyer = invoice.buyer();
        if (buyer != null) {
            name(text, buyer.name(), buyer.tradingName(), "VIS-04", "BT-44", "buyer", issues);
        }
        DocumentTotals totals = invoice.totals();
        Amounts amounts = new Amounts(text, invoice.currency() == null ? null : invoice.currency().code(),
                invoice.typeCode() != null && CREDIT_NOTES.contains(invoice.typeCode().trim()));
        if (totals != null) {
            amount(amounts, totals.totalWithoutVat(), "VIS-06", Severity.ERROR, "BG-22/BT-109",
                    "total without VAT", issues);
            amount(amounts, totals.totalVat(), "VIS-07", Severity.ERROR, "BG-22/BT-110", "total VAT", issues);
            amount(amounts, totals.totalWithVat(), "VIS-08", Severity.ERROR, "BG-22/BT-112",
                    "total with VAT", issues);
            amount(amounts, totals.amountDueForPayment(), "VIS-09", Severity.ERROR, "BG-22/BT-115",
                    "amount due for payment", issues);
        }
        PaymentInstructions payment = invoice.paymentInstructions();
        if (payment != null) {
            List<CreditTransfer> transfers = payment.creditTransfers();
            for (int i = 0; i < transfers.size(); i++) {
                letters(text, transfers.get(i).accountIdentifier(), "VIS-10", Severity.ERROR,
                        "BG-16/BG-17[" + (i + 1) + "]/BT-84", "payment account", issues);
            }
        }
        date(text, invoice.paymentDueDate(), "VIS-11", Severity.WARNING, "BT-9", "payment due date", issues);
        List<VatBreakdown> breakdowns = invoice.vatBreakdowns();
        if (breakdowns.size() > 1) {
            for (int i = 0; i < breakdowns.size(); i++) {
                VatBreakdown breakdown = breakdowns.get(i);
                String rate = breakdown.rate() == null ? "" : " for the rate "
                        + breakdown.rate().toPlainString() + " %";
                amount(amounts, breakdown.taxAmount(), "VIS-12", Severity.WARNING,
                        "BG-23[" + (i + 1) + "]/BT-117",
                        "VAT amount", rate, issues);
            }
        }
        if (buyer != null) {
            letters(text, buyer.vatIdentifier(), "VIS-13", Severity.WARNING, "BT-48", "buyer VAT identifier", issues);
        }
        return ValidationResult.of(issues);
    }

    private static void date(VisibleText text, LocalDate date, String rule, Severity severity, String path,
            String what, List<Issue> issues) {
        if (date != null && !text.containsNumber(Forms.date(date))) {
            issues.add(Issue.of(rule, severity, path,
                    "The " + what + " " + date + " is not shown in the visible document."));
        }
    }

    /** A name is found as it is, or else as the trading name of the party. */
    private static void name(VisibleText text, String name, String tradingName, String rule, String path,
            String party, List<Issue> issues) {
        if (name == null || text.containsLetters(name)
                || tradingName != null && !tradingName.trim().isEmpty() && text.containsLetters(tradingName)) {
            return;
        }
        String also = tradingName == null || tradingName.trim().isEmpty() ? ""
                : " (trading name '" + tradingName + "')";
        issues.add(Issue.of(rule, Severity.ERROR, path,
                "The " + party + " name '" + name + "'" + also + " is not shown in the visible document."));
    }

    /**
     * The seller's VAT identifier or tax number: German law asks the invoice to show one of them,
     * so either counts where the XML has both.
     */
    private static void sellerTaxIdentifier(VisibleText text, Seller seller, List<Issue> issues) {
        String vat = seller.vatIdentifier();
        String tax = seller.taxRegistrationIdentifier();
        if (vat == null && tax == null || vat != null && text.containsLetters(vat)
                || tax != null && text.containsTaxNumber(tax)) {
            return;
        }
        String what = vat == null ? "seller tax registration identifier " + tax
                : tax == null ? "seller VAT identifier " + vat
                : "seller VAT identifier " + vat + " (or tax registration identifier " + tax + ")";
        issues.add(Issue.of("VIS-05", Severity.ERROR, vat != null ? "BT-31" : "BT-32",
                "The " + what + " is not shown in the visible document."));
    }

    private static void letters(VisibleText text, String value, String rule, Severity severity, String path,
            String what, List<Issue> issues) {
        if (value != null && !text.containsLetters(value)) {
            issues.add(Issue.of(rule, severity, path,
                    "The " + what + " " + value + " is not shown in the visible document."));
        }
    }

    /** What the amounts of one invoice are compared with. */
    private static final class Amounts {
        final VisibleText text;
        final String currency;
        final boolean creditNote;

        Amounts(VisibleText text, String currency, boolean creditNote) {
            this.text = text;
            this.currency = currency;
            this.creditNote = creditNote;
        }
    }

    private static void amount(Amounts amounts, Amount amount, String rule, Severity severity,
            String path, String what, List<Issue> issues) {
        amount(amounts, amount, rule, severity, path, what, "", issues);
    }

    private static void amount(Amounts amounts, Amount amount, String rule, Severity severity,
            String path, String what, String detail, List<Issue> issues) {
        if (amount == null || amount.isZero()) {
            return;
        }
        VisibleText text = amounts.text;
        VisibleText.Sign sign = amounts.creditNote ? VisibleText.Sign.EITHER
                : amount.toBigDecimal().signum() < 0 ? VisibleText.Sign.NEGATIVE : VisibleText.Sign.POSITIVE;
        if (text.containsAmount(Forms.amount(amount.toBigDecimal()), sign, amounts.currency, false)) {
            return;
        }
        List<String> whole = Forms.wholeAmount(amount.toBigDecimal());
        if (text.containsAmount(whole, sign, amounts.currency, true)) {
            return;
        }
        if (text.containsAmount(whole, sign, amounts.currency, false)) {
            // A bare 70 for 70.00 may be the amount, or a quantity or a year that happens to match.
            issues.add(Issue.of(rule, Severity.WARNING, path, "The " + what + " " + amount.toPlainString() + detail
                    + " is shown, if at all, only as a number without decimals or currency."));
            return;
        }
        issues.add(Issue.of(rule, severity, path, "The " + what + " " + amount.toPlainString() + detail
                + " is not shown in the visible document."));
    }
}
