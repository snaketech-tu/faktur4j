/**
 * The EN16931 semantic data model of an invoice, as immutable Java objects.
 *
 * <p>{@link eu.snaketech.faktur4j.core.model.Invoice} is the root. Each class stands for a business
 * group (BG) of EN16931-1, and each accessor for a business term (BT) or a nested group. The
 * Javadoc of every accessor names its business term and its cardinality in the core invoice
 * model, so "how do I set BT-x" is answered by searching for "BT-x".
 *
 * <p>Larger groups are made with a builder, small ones with a static {@code of} method:
 *
 * <pre>{@code
 * Invoice invoice = Invoice.builder()
 *         .number("2026-0001")
 *         .issueDate(LocalDate.of(2026, 12, 4))
 *         .typeCode("380")
 *         .currency(CurrencyCode.EUR)
 *         .processControl(ProcessControl.of("urn:cen.eu:en16931:2017"))
 *         .seller(seller)
 *         .buyer(buyer)
 *         .addLine(line)
 *         .build();
 * }</pre>
 *
 * <p>Conventions:
 *
 * <ul>
 *   <li>All classes are immutable and thread-safe, and compare by value.
 *   <li>A single value that is not set is {@code null}. A list is never {@code null}; when nothing
 *       is set it is empty. Lists cannot be modified.
 *   <li>Building checks no cardinalities and no business rules: an invoice with missing required
 *       terms, for example one read from a damaged file, can still be represented. The business
 *       rules are checked separately and report every problem at once. Only the parts without
 *       which a small object has no meaning, such as the value of an
 *       {@link eu.snaketech.faktur4j.core.model.Identifier}, are required when it is made.
 *   <li>Values are still always well-formed: amounts, prices, quantities and percentages are the
 *       types of {@link eu.snaketech.faktur4j.core.types}, which refuse values that no valid
 *       invoice can hold, such as a negative price. A reader reports such a value as a problem of
 *       the file instead of putting it into the model.
 *   <li>Codes from large or changing code lists are plain strings; the Javadoc names the list in
 *       {@link eu.snaketech.faktur4j.core.codes.CodeLists} that they come from. Codes that the
 *       business rules depend on have their own types, such as
 *       {@link eu.snaketech.faktur4j.core.model.VatCategory}, which still accept unknown codes.
 * </ul>
 */
package eu.snaketech.faktur4j.core.model;
