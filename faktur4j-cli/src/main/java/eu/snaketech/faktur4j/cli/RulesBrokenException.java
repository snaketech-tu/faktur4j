package eu.snaketech.faktur4j.cli;

import eu.snaketech.faktur4j.core.rules.ValidationResult;
import java.util.List;

/** Thrown when an invoice breaks business rules, or a PDF breaks the rules of PDF/A. */
final class RulesBrokenException extends RuntimeException {

    private static final long serialVersionUID = 1L;

    private final transient ValidationResult validation;
    private final transient List<String> pdfFailures;

    RulesBrokenException(ValidationResult validation) {
        super("The invoice breaks " + validation.errors().size() + " business rule(s).");
        this.validation = validation;
        this.pdfFailures = null;
    }

    RulesBrokenException(String flavour, List<String> pdfFailures) {
        super("The PDF is not valid PDF/A-" + flavour + ": it breaks " + pdfFailures.size() + " rule(s).");
        this.validation = null;
        this.pdfFailures = pdfFailures;
    }

    /** Returns the result of the business rules, or {@code null} if a PDF broke the rules. */
    ValidationResult validation() {
        return validation;
    }

    /** Returns the broken PDF/A rules, or {@code null} if an invoice broke the rules. */
    List<String> pdfFailures() {
        return pdfFailures;
    }
}
