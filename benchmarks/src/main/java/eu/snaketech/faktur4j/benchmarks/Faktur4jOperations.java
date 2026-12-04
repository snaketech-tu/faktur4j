package eu.snaketech.faktur4j.benchmarks;

import eu.snaketech.faktur4j.cii.CiiReader;
import eu.snaketech.faktur4j.cii.CiiWriter;
import eu.snaketech.faktur4j.core.calc.InvoiceCalculator;
import eu.snaketech.faktur4j.core.model.Invoice;
import eu.snaketech.faktur4j.core.rules.BusinessRules;
import eu.snaketech.faktur4j.core.rules.ValidationResult;
import eu.snaketech.faktur4j.pdf.HybridPdfReader;
import eu.snaketech.faktur4j.pdf.HybridPdfWriter;
import eu.snaketech.faktur4j.pdf.render.InvoiceRenderer;
import java.util.Locale;

/**
 * The measured tasks, done with faktur4j. Each method is one benchmark operation and uses the
 * library the way its README shows; the tests run the same methods to prove that they do the
 * same work as their counterparts in {@link MustangOperations}.
 */
final class Faktur4jOperations {

    private Faktur4jOperations() {
    }

    /** Calculates the totals of a draft and writes it as CII. */
    static byte[] writeCii(Invoice draft) {
        return CiiWriter.create().toBytes(InvoiceCalculator.en16931().calculate(draft));
    }

    /** Reads a CII invoice into the model. */
    static Invoice readCii(byte[] xml) {
        return CiiReader.create().read(xml);
    }

    /** Reads a CII invoice and checks the EN16931 business rules, including the calculation. */
    static ValidationResult validateCii(byte[] xml) {
        Invoice invoice = CiiReader.create().read(xml);
        return BusinessRules.matching(invoice).check(invoice);
    }

    /** Calculates a draft, writes it as CII and embeds it in a PDF/A file. */
    static byte[] writeHybridPdf(byte[] pdfA, Invoice draft) {
        return HybridPdfWriter.create().embed(pdfA, writeCii(draft));
    }

    /** Extracts the invoice from a hybrid PDF and reads it into the model. */
    static Invoice readHybridPdf(byte[] hybridPdf) {
        return CiiReader.create().read(HybridPdfReader.create().extract(hybridPdf).xml());
    }

    /** Reads a CII invoice and draws it as a PDF. */
    static byte[] renderPdf(byte[] xml) {
        return InvoiceRenderer.create().locale(Locale.GERMANY).render(CiiReader.create().read(xml));
    }
}
