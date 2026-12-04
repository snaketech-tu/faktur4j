/**
 * The business rules of EN16931-1, checked on the model before any XML is written.
 *
 * <pre>{@code
 * ValidationResult result = BusinessRules.en16931().check(invoice);
 * for (Issue issue : result.errors()) {
 *     System.out.println(issue); // [BR-CO-15] BT-112: ...
 * }
 * }</pre>
 *
 * <p>Each {@link eu.snaketech.faktur4j.core.rules.Issue} names the rule (for example
 * {@code BR-16} or {@code BR-CO-15}) and the place in the invoice as a path of business groups
 * and terms, such as {@code BG-25[2]/BT-146} for the item net price of the second line.
 */
package eu.snaketech.faktur4j.core.rules;
