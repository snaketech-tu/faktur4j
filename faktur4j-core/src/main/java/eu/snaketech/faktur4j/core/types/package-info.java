/**
 * Immutable value types for EN16931 data: amounts, prices, quantities, percentages and codes.
 *
 * <p>The types enforce the decimal and sign rules of the standard when a value is created, so an
 * invalid value cannot exist. Factory methods throw {@link java.lang.IllegalArgumentException}
 * for invalid values and {@link java.lang.NullPointerException} for {@code null} arguments.
 *
 * <p>All types are immutable, thread-safe and serializable. Their serialized form is the text
 * form, which is validated again when it is read.
 */
package eu.snaketech.faktur4j.core.types;
