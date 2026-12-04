package eu.snaketech.faktur4j.json;

import eu.snaketech.faktur4j.core.rules.Issue;
import eu.snaketech.faktur4j.core.rules.Severity;
import eu.snaketech.faktur4j.core.rules.ValidationResult;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/**
 * The JSON form of a {@link ValidationResult}, as the command line tool and the REST server report
 * it:
 *
 * <pre>{@code
 * {
 *   "valid": false,
 *   "errors": 1,
 *   "warnings": 0,
 *   "issues": [
 *     { "rule": "BR-02", "severity": "error", "path": "BT-1",
 *       "message": "An invoice must have an invoice number." }
 *   ]
 * }
 * }</pre>
 */
public final class ValidationResultJson {

    private ValidationResultJson() {
    }

    /**
     * Returns a validation result as indented JSON text.
     *
     * @param result the result
     * @return the JSON document
     * @throws NullPointerException if the result is {@code null}
     */
    public static String toJson(ValidationResult result) {
        return Json.write(toMap(result), true);
    }

    /**
     * Returns a validation result as the plain Java values that {@link Json#write} takes.
     *
     * @param result the result
     * @return a new map
     * @throws NullPointerException if the result is {@code null}
     */
    public static Map<String, Object> toMap(ValidationResult result) {
        Objects.requireNonNull(result, "Validation result must not be null");
        List<Object> issues = new ArrayList<>();
        for (Issue issue : result.issues()) {
            Map<String, Object> entry = new LinkedHashMap<>();
            entry.put("rule", issue.ruleId());
            entry.put("severity", issue.severity() == Severity.ERROR ? "error" : "warning");
            entry.put("path", issue.path());
            entry.put("message", issue.message());
            issues.add(entry);
        }
        Map<String, Object> map = new LinkedHashMap<>();
        map.put("valid", result.isValid());
        map.put("errors", result.errors().size());
        map.put("warnings", result.warnings().size());
        map.put("issues", issues);
        return map;
    }
}
