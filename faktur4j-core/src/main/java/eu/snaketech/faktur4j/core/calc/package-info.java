/**
 * Calculation of the derived amounts of an invoice: line net amounts, the VAT breakdown and the
 * document totals.
 *
 * <p>{@link eu.snaketech.faktur4j.core.calc.InvoiceCalculator} is the strategy, and
 * {@link eu.snaketech.faktur4j.core.calc.InvoiceCalculator#en16931()} the default that follows the
 * calculation rules of EN16931-1. {@link eu.snaketech.faktur4j.core.calc.CalculationMode} says
 * whether the totals of an invoice are calculated, checked or taken as they are:
 *
 * <pre>{@code
 * Invoice complete = InvoiceCalculator.en16931().calculate(invoice);
 * }</pre>
 */
package eu.snaketech.faktur4j.core.calc;
