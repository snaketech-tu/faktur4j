/**
 * The code lists of EN16931: document types, units of measure, VAT categories, countries,
 * currencies and the others that business terms take their values from.
 *
 * <p>{@link eu.snaketech.faktur4j.core.codes.CodeLists} holds the lists that this library ships,
 * generated from the official KoSIT genericode files. {@link eu.snaketech.faktur4j.core.codes.CodeList}
 * is the type of each list and can also hold a list of your own.
 *
 * <p>Code lists are open: an invoice may carry a code that a list of this library version does not
 * know yet, and reading such an invoice does not fail. Validation reports the unknown code instead.
 */
package eu.snaketech.faktur4j.core.codes;
