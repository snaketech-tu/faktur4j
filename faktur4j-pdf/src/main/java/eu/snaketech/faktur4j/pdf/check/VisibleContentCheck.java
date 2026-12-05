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
import java.util.List;
import java.util.Objects;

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
 * a currency such as {@code 70 €} or {@code EUR 70}) and dates ({@code 05.12.2026}, {@code 2026-12-05},
 * {@code 5. Dezember 2026}, {@code December 5, 2026}, {@code 5 décembre 2026} and more). Names,
 * VAT identifiers and IBANs are compared on their letters and digits, so line breaks and spacing
 * do not matter. Signs are ignored, because credit notes print them in many ways. Amounts of zero
 * are not looked up.
 *
 * <p>The rules and their severity:
 * <table>
 * <caption>Rules of the check</caption>
 * <tr><th>Rule</th><th>Term</th><th>Severity</th></tr>
 * <tr><td>VIS-00</td><td>the visible document has text at all</td><td>warning</td></tr>
 * <tr><td>VIS-01</td><td>BT-1 invoice number</td><td>error</td></tr>
 * <tr><td>VIS-02</td><td>BT-2 issue date</td><td>error</td></tr>
 * <tr><td>VIS-03</td><td>BT-27 seller name</td><td>error</td></tr>
 * <tr><td>VIS-04</td><td>BT-44 buyer name</td><td>error</td></tr>
 * <tr><td>VIS-05</td><td>BT-31 seller VAT identifier, or else BT-32 tax registration</td><td>error</td></tr>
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
 * compared: the result then has only the warning VIS-00.
 *
 * <p>Instances are immutable and thread-safe.
 */
public final class VisibleContentCheck {

    private static final VisibleContentCheck INSTANCE = new VisibleContentCheck();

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
            name(text, seller.name(), "VIS-03", "BT-27", "seller name", issues);
            if (seller.vatIdentifier() != null) {
                letters(text, seller.vatIdentifier(), "VIS-05", Severity.ERROR, "BT-31",
                        "seller VAT identifier", issues);
            } else if (seller.taxRegistrationIdentifier() != null) {
                letters(text, seller.taxRegistrationIdentifier(), "VIS-05", Severity.ERROR, "BT-32",
                        "seller tax registration identifier", issues);
            }
        }
        Buyer buyer = invoice.buyer();
        if (buyer != null) {
            name(text, buyer.name(), "VIS-04", "BT-44", "buyer name", issues);
        }
        DocumentTotals totals = invoice.totals();
        String currency = invoice.currency() == null ? null : invoice.currency().code();
        if (totals != null) {
            amount(text, currency, totals.totalWithoutVat(), "VIS-06", Severity.ERROR, "BG-22/BT-109",
                    "total without VAT", issues);
            amount(text, currency, totals.totalVat(), "VIS-07", Severity.ERROR, "BG-22/BT-110", "total VAT", issues);
            amount(text, currency, totals.totalWithVat(), "VIS-08", Severity.ERROR, "BG-22/BT-112",
                    "total with VAT", issues);
            amount(text, currency, totals.amountDueForPayment(), "VIS-09", Severity.ERROR, "BG-22/BT-115",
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
                amount(text, currency, breakdown.taxAmount(), "VIS-12", Severity.WARNING,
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

    private static void name(VisibleText text, String name, String rule, String path, String what,
            List<Issue> issues) {
        if (name != null && !text.containsLetters(name)) {
            issues.add(Issue.of(rule, Severity.ERROR, path,
                    "The " + what + " '" + name + "' is not shown in the visible document."));
        }
    }

    private static void letters(VisibleText text, String value, String rule, Severity severity, String path,
            String what, List<Issue> issues) {
        if (value != null && !text.containsLetters(value)) {
            issues.add(Issue.of(rule, severity, path,
                    "The " + what + " " + value + " is not shown in the visible document."));
        }
    }

    private static void amount(VisibleText text, String currency, Amount amount, String rule, Severity severity,
            String path, String what, List<Issue> issues) {
        amount(text, currency, amount, rule, severity, path, what, "", issues);
    }

    private static void amount(VisibleText text, String currency, Amount amount, String rule, Severity severity,
            String path, String what, String detail, List<Issue> issues) {
        if (amount == null || amount.isZero() || text.containsNumber(Forms.amount(amount.toBigDecimal()))) {
            return;
        }
        List<String> whole = Forms.wholeAmount(amount.toBigDecimal());
        if (text.containsNextToCurrency(whole, currency)) {
            return;
        }
        if (text.containsNumber(whole)) {
            // A bare 70 for 70.00 may be the amount, or a quantity or a year that happens to match.
            issues.add(Issue.of(rule, Severity.WARNING, path, "The " + what + " " + amount.toPlainString() + detail
                    + " is shown, if at all, only as a number without decimals or currency."));
            return;
        }
        issues.add(Issue.of(rule, severity, path, "The " + what + " " + amount.toPlainString() + detail
                + " is not shown in the visible document."));
    }
}
