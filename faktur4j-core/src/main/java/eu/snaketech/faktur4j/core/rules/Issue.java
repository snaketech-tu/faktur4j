package eu.snaketech.faktur4j.core.rules;

import java.util.Objects;

/**
 * One problem found in an invoice: the rule it breaks, where, and why.
 *
 * <p>Instances are immutable and thread-safe, and compare by value.
 */
public final class Issue {

    private final String ruleId;
    private final Severity severity;
    private final String path;
    private final String message;

    private Issue(String ruleId, Severity severity, String path, String message) {
        this.ruleId = ruleId;
        this.severity = severity;
        this.path = path;
        this.message = message;
    }

    /**
     * Creates an issue.
     *
     * @param ruleId the identifier of the rule, for example {@code "BR-CO-15"}
     * @param severity how serious the issue is
     * @param path where in the invoice the issue is, as a path of business groups and terms such as
     *     {@code "BG-25[2]/BT-146"}; positions in lists count from 1
     * @param message a description for people
     * @return the issue
     * @throws NullPointerException if an argument is {@code null}
     */
    public static Issue of(String ruleId, Severity severity, String path, String message) {
        return new Issue(
                Objects.requireNonNull(ruleId, "Rule identifier must not be null"),
                Objects.requireNonNull(severity, "Severity must not be null"),
                Objects.requireNonNull(path, "Path must not be null"),
                Objects.requireNonNull(message, "Message must not be null"));
    }

    /**
     * Returns the identifier of the rule.
     *
     * @return for example {@code "BR-CO-15"}
     */
    public String ruleId() {
        return ruleId;
    }

    /**
     * Returns how serious the issue is.
     *
     * @return the severity
     */
    public Severity severity() {
        return severity;
    }

    /**
     * Returns where in the invoice the issue is.
     *
     * @return a path of business groups and terms, for example {@code "BG-25[2]/BT-146"}
     */
    public String path() {
        return path;
    }

    /**
     * Returns a description of the issue for people.
     *
     * @return the message
     */
    public String message() {
        return message;
    }

    @Override
    public boolean equals(Object obj) {
        if (this == obj) {
            return true;
        }
        if (!(obj instanceof Issue)) {
            return false;
        }
        Issue other = (Issue) obj;
        return ruleId.equals(other.ruleId) && severity == other.severity && path.equals(other.path)
                && message.equals(other.message);
    }

    @Override
    public int hashCode() {
        return Objects.hash(ruleId, severity, path, message);
    }

    /**
     * Returns the issue in one line.
     *
     * @return for example {@code "[BR-16] BG-25: An invoice must have at least one line."}, with
     *     {@code "(warning) "} before the message of a warning
     */
    @Override
    public String toString() {
        return "[" + ruleId + "] " + path + ": " + (severity == Severity.WARNING ? "(warning) " : "") + message;
    }
}
