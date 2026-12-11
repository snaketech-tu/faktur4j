package eu.snaketech.faktur4j.web;

import eu.snaketech.faktur4j.core.model.Invoice;
import eu.snaketech.faktur4j.core.rules.Issue;
import eu.snaketech.faktur4j.core.rules.Severity;
import eu.snaketech.faktur4j.core.rules.ValidationResult;
import eu.snaketech.faktur4j.core.types.Amount;
import eu.snaketech.faktur4j.pdf.check.HybridPdfCheck;
import eu.snaketech.faktur4j.pdf.check.HybridPdfReport;

/**
 * Writes a {@link HybridPdfReport} as the JSON that the page shows.
 *
 * <pre>{@code
 * {
 *   "valid": false,
 *   "complete": false,
 *   "fileName": "factur-x.xml",
 *   "profile": "EN 16931",
 *   "invoice": { "number": "...", "issueDate": "2026-12-05", "currency": "EUR", "seller": "...",
 *                "buyer": "...", "totalWithVat": "119.00", "amountDue": "119.00" },
 *   "sections": [
 *     { "id": "embedding", "issues": [ { "rule": "HYB-04", "severity": "error", "path": "...",
 *                                         "message": "..." } ] },
 *     { "id": "rules", "issues": [] },
 *     { "id": "visible", "issues": [] }
 *   ]
 * }
 * }</pre>
 *
 * <p>{@code complete} is {@code false} if a rule could not be checked in the browser
 * ({@link HybridPdfCheck#PROPERTIES_NOT_CHECKED}): then a valid report is valid only as far as it
 * was checked, and the page must not show it as plainly valid.
 */
final class ReportJson {

    private ReportJson() {
    }

    static String toJson(HybridPdfReport report) {
        StringBuilder out = new StringBuilder(1024);
        out.append("{\"valid\":").append(report.isValid());
        out.append(",\"complete\":")
                .append(report.embedding().issuesOf(HybridPdfCheck.PROPERTIES_NOT_CHECKED).isEmpty());
        out.append(",\"fileName\":");
        string(report.fileName(), out);
        out.append(",\"profile\":");
        string(report.profile() == null ? null : report.profile().conformanceLevel(), out);
        out.append(",\"invoice\":");
        invoice(report.invoice(), out);
        out.append(",\"sections\":[");
        section("embedding", report.embedding(), out);
        out.append(',');
        section("rules", report.businessRules(), out);
        out.append(',');
        section("visible", report.visibleContent(), out);
        return out.append("]}").toString();
    }

    static String failure(RuntimeException e) {
        StringBuilder out = new StringBuilder("{\"failure\":");
        string(e.getMessage() == null ? e.getClass().getName() : e.getMessage(), out);
        return out.append('}').toString();
    }

    private static void invoice(Invoice invoice, StringBuilder out) {
        if (invoice == null) {
            out.append("null");
            return;
        }
        out.append("{\"number\":");
        string(invoice.number(), out);
        out.append(",\"issueDate\":");
        string(invoice.issueDate() == null ? null : invoice.issueDate().toString(), out);
        out.append(",\"currency\":");
        string(invoice.currency() == null ? null : invoice.currency().toString(), out);
        out.append(",\"seller\":");
        string(invoice.seller() == null ? null : invoice.seller().name(), out);
        out.append(",\"buyer\":");
        string(invoice.buyer() == null ? null : invoice.buyer().name(), out);
        out.append(",\"totalWithVat\":");
        amount(invoice.totals() == null ? null : invoice.totals().totalWithVat(), out);
        out.append(",\"amountDue\":");
        amount(invoice.totals() == null ? null : invoice.totals().amountDueForPayment(), out);
        out.append('}');
    }

    private static void amount(Amount amount, StringBuilder out) {
        string(amount == null ? null : amount.toPlainString(), out);
    }

    private static void section(String id, ValidationResult result, StringBuilder out) {
        out.append("{\"id\":\"").append(id).append("\",\"issues\":[");
        boolean first = true;
        for (Issue issue : result.issues()) {
            out.append(first ? "" : ",").append("{\"rule\":");
            string(issue.ruleId(), out);
            out.append(",\"severity\":\"").append(issue.severity() == Severity.ERROR ? "error" : "warning");
            out.append("\",\"path\":");
            string(issue.path(), out);
            out.append(",\"message\":");
            string(issue.message(), out);
            out.append('}');
            first = false;
        }
        out.append("]}");
    }

    private static void string(String value, StringBuilder out) {
        if (value == null) {
            out.append("null");
            return;
        }
        out.append('"');
        for (int i = 0; i < value.length(); i++) {
            char c = value.charAt(i);
            switch (c) {
                case '"':
                    out.append("\\\"");
                    break;
                case '\\':
                    out.append("\\\\");
                    break;
                default:
                    if (c < 0x20 || c == '\u2028' || c == '\u2029') {
                        String hex = Integer.toHexString(c);
                        out.append("\\u");
                        for (int pad = hex.length(); pad < 4; pad++) {
                            out.append('0');
                        }
                        out.append(hex);
                    } else {
                        out.append(c);
                    }
                    break;
            }
        }
        out.append('"');
    }
}
