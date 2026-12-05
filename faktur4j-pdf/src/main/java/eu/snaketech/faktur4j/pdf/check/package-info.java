/**
 * Checks hybrid invoices (ZUGFeRD and Factur-X) as a whole: how the XML is embedded, its business
 * rules, and whether the visible PDF shows the same invoice as the XML.
 *
 * <pre>{@code
 * HybridPdfFacts facts = HybridPdfInspector.create().inspect(pdf);   // eu.snaketech.faktur4j.pdf
 * HybridPdfReport report = HybridPdfCheck.create(CiiReader.create()::read).check(facts);
 * }</pre>
 *
 * <p>{@link eu.snaketech.faktur4j.pdf.HybridPdfInspector} collects the facts from a PDF file;
 * the checks themselves work on {@link eu.snaketech.faktur4j.pdf.check.HybridPdfFacts}
 * and need nothing but faktur4j-core, which is how the browser checker runs them too.
 */
package eu.snaketech.faktur4j.pdf.check;
