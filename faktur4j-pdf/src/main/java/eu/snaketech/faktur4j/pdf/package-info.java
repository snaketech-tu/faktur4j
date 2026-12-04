/**
 * Hybrid invoices: a PDF/A-3 file for people with the invoice XML embedded for machines, as
 * defined by ZUGFeRD and Factur-X.
 *
 * <p>{@link eu.snaketech.faktur4j.pdf.HybridPdfWriter} embeds invoice XML in a PDF/A file, and
 * {@link eu.snaketech.faktur4j.pdf.HybridPdfReader} reads it back. The writer does not turn an
 * ordinary PDF into PDF/A: it expects PDF/A as input and refuses anything else with a
 * {@link eu.snaketech.faktur4j.pdf.NotPdfAException}. The visible invoice can come from
 * {@link eu.snaketech.faktur4j.pdf.render.InvoiceRenderer}, which draws it as PDF/A-3.
 */
package eu.snaketech.faktur4j.pdf;
