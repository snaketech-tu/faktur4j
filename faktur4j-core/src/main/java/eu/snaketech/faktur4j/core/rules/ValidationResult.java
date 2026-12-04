package eu.snaketech.faktur4j.core.rules;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.List;
import java.util.Objects;

/**
 * The issues found when an invoice was checked.
 *
 * <p>Instances are immutable and thread-safe, and compare by value.
 */
public final class ValidationResult {

    private static final ValidationResult VALID = new ValidationResult(Collections.<Issue>emptyList());

    private final List<Issue> issues;

    private ValidationResult(List<Issue> issues) {
        this.issues = issues;
    }

    /**
     * Creates a result.
     *
     * @param issues the issues found, in the order to report them; the collection is copied
     * @return the result
     * @throws NullPointerException if the collection or an issue in it is {@code null}
     */
    public static ValidationResult of(Collection<Issue> issues) {
        Objects.requireNonNull(issues, "Issues must not be null");
        if (issues.isEmpty()) {
            return VALID;
        }
        List<Issue> copy = new ArrayList<>(issues.size());
        for (Issue issue : issues) {
            copy.add(Objects.requireNonNull(issue, "Issues must not contain null"));
        }
        return new ValidationResult(Collections.unmodifiableList(copy));
    }

    /**
     * Returns all issues.
     *
     * @return the issues, in the order in which they were found; cannot be modified
     */
    public List<Issue> issues() {
        return issues;
    }

    /**
     * Returns the issues with severity {@link Severity#ERROR}.
     *
     * @return the errors; cannot be modified
     */
    public List<Issue> errors() {
        return filter(Severity.ERROR);
    }

    /**
     * Returns the issues with severity {@link Severity#WARNING}.
     *
     * @return the warnings; cannot be modified
     */
    public List<Issue> warnings() {
        return filter(Severity.WARNING);
    }

    /**
     * Tells whether no rule was broken. Warnings do not make an invoice invalid.
     *
     * @return {@code true} if there are no errors
     */
    public boolean isValid() {
        for (Issue issue : issues) {
            if (issue.severity() == Severity.ERROR) {
                return false;
            }
        }
        return true;
    }

    /**
     * Returns the issues of one rule.
     *
     * @param ruleId the identifier of the rule, for example {@code "BR-CO-15"}
     * @return the issues of that rule; cannot be modified
     */
    public List<Issue> issuesOf(String ruleId) {
        List<Issue> result = new ArrayList<>();
        for (Issue issue : issues) {
            if (issue.ruleId().equals(ruleId)) {
                result.add(issue);
            }
        }
        return Collections.unmodifiableList(result);
    }

    private List<Issue> filter(Severity severity) {
        List<Issue> result = new ArrayList<>();
        for (Issue issue : issues) {
            if (issue.severity() == severity) {
                result.add(issue);
            }
        }
        return Collections.unmodifiableList(result);
    }

    @Override
    public boolean equals(Object obj) {
        return obj instanceof ValidationResult && issues.equals(((ValidationResult) obj).issues);
    }

    @Override
    public int hashCode() {
        return issues.hashCode();
    }

    /**
     * Returns a summary and one line per issue.
     *
     * @return for example {@code "valid"} or {@code "2 issues:\n[BR-02] BT-1: ...\n..."}
     */
    @Override
    public String toString() {
        if (issues.isEmpty()) {
            return "valid";
        }
        StringBuilder text = new StringBuilder().append(issues.size())
                .append(issues.size() == 1 ? " issue:" : " issues:");
        for (Issue issue : issues) {
            text.append('\n').append(issue);
        }
        return text.toString();
    }
}
