package eu.snaketech.faktur4j.core.rules;

import eu.snaketech.faktur4j.core.model.Identifier;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;

/** Collects the issues of one check, and holds small helpers shared by the rule classes. */
final class Findings {

    /** The rounding difference the profile EXTENDED accepts for each amount that goes into a sum. */
    static final BigDecimal CENT = new BigDecimal("0.01");

    private final List<Issue> issues = new ArrayList<>();

    void error(String ruleId, String path, String message) {
        issues.add(Issue.of(ruleId, Severity.ERROR, path, message));
    }

    void warning(String ruleId, String path, String message) {
        issues.add(Issue.of(ruleId, Severity.WARNING, path, message));
    }

    ValidationResult result() {
        return ValidationResult.of(issues);
    }

    List<Issue> issues() {
        return issues;
    }

    /** True if the text is null or holds only whitespace. */
    static boolean blank(String text) {
        return text == null || text.trim().isEmpty();
    }

    /**
     * True if the identifier is given with a value: an empty value is not written at all, and one of
     * white space only counts as missing, as a blank text does.
     */
    static boolean given(Identifier identifier) {
        return identifier != null && !blank(identifier.value());
    }

    /** The path of an entry of a repeated group, for example {@code BG-25[2]} for index 1. */
    static String at(String group, int index) {
        return group + "[" + (index + 1) + "]";
    }
}
