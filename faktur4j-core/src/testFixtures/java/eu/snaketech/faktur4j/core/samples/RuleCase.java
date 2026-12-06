package eu.snaketech.faktur4j.core.samples;

import eu.snaketech.faktur4j.core.model.Invoice;
import eu.snaketech.faktur4j.core.model.Profile;
import eu.snaketech.faktur4j.core.model.Syntax;
import eu.snaketech.faktur4j.core.rules.BusinessRules;
import eu.snaketech.faktur4j.core.rules.Severity;
import eu.snaketech.faktur4j.core.rules.ValidationResult;
import java.util.Objects;

/**
 * One business rule with an invoice that keeps it and an invoice that breaks it.
 *
 * <p>The two invoices differ only in what the rule is about: the passing invoice has every term
 * the rule looks at, and the violating invoice is the passing one with that term removed or
 * changed. The passing invoice is valid for the rules of {@link #profile()}; the violating one
 * breaks at least this rule, and may break others that follow from the same change.
 */
public final class RuleCase {

    private final String ruleId;
    private final Profile profile;
    private final Severity severity;
    private final String change;
    private final Invoice passing;
    private final Invoice violating;
    private final String variant;
    private final Syntax syntax;

    RuleCase(String ruleId, Profile profile, Severity severity, String change, Invoice passing, Invoice violating) {
        this(ruleId, "", profile, severity, change, passing, violating);
    }

    RuleCase(String ruleId, String variant, Profile profile, Severity severity, String change, Invoice passing,
            Invoice violating) {
        this(ruleId, variant, null, profile, severity, change, passing, violating);
    }

    RuleCase(String ruleId, String variant, Syntax syntax, Profile profile, Severity severity, String change,
            Invoice passing, Invoice violating) {
        this.syntax = syntax;
        this.variant = Objects.requireNonNull(variant);
        this.ruleId = Objects.requireNonNull(ruleId);
        this.profile = Objects.requireNonNull(profile);
        this.severity = Objects.requireNonNull(severity);
        this.change = Objects.requireNonNull(change);
        this.passing = Objects.requireNonNull(passing);
        this.violating = Objects.requireNonNull(violating);
    }

    /** The identifier faktur4j reports for the rule, for example {@code BR-CO-15}. */
    public String ruleId() {
        return ruleId;
    }

    /** The profile whose rules are checked. */
    public Profile profile() {
        return profile;
    }

    /** The rules of {@link #profile()}. */
    public BusinessRules rules() {
        return BusinessRules.forProfile(profile);
    }

    /** Whether breaking the rule is an error or a warning. */
    /**
     * Returns the syntax the rule exists in, for the few rules that exist in one syntax only.
     *
     * @return the syntax, or {@code null} if the rule exists in every syntax of its profile
     */
    public Syntax syntax() {
        return syntax;
    }

    /**
     * Checks an invoice of this case with the rules of its profile, in its syntax.
     *
     * @param invoice the passing or the violating invoice
     * @return the result
     */
    public ValidationResult check(Invoice invoice) {
        return rules().check(invoice, syntax);
    }

    public Severity severity() {
        return severity;
    }

    /** What the violating invoice changes, in a few words. */
    public String change() {
        return change;
    }

    /** An invoice that keeps the rule and every other rule of the profile. */
    public Invoice passing() {
        return passing;
    }

    /** The passing invoice with the change that breaks the rule. */
    public Invoice violating() {
        return violating;
    }

    /**
     * A name usable in file names, such as {@code EN16931_BR-CO-15}, or {@code EN16931_BR-CL-01_subset}
     * for a further case of the same rule.
     */
    public String name() {
        return profile.name() + "_" + ruleId + (variant.isEmpty() ? "" : "_" + variant);
    }

    @Override
    public String toString() {
        return ruleId + " (" + profile + "): " + change;
    }
}
