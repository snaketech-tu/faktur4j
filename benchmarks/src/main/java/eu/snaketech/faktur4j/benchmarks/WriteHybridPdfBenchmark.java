package eu.snaketech.faktur4j.benchmarks;

import eu.snaketech.faktur4j.core.model.Invoice;
import org.openjdk.jmh.annotations.Benchmark;
import org.openjdk.jmh.annotations.Param;
import org.openjdk.jmh.annotations.Scope;
import org.openjdk.jmh.annotations.Setup;
import org.openjdk.jmh.annotations.State;

/** Invoice model and a PDF/A-3 file to a hybrid PDF. */
@State(Scope.Benchmark)
public class WriteHybridPdfBenchmark {

    /** The number of invoice lines. */
    @Param({"10", "100"})
    public int lines;

    private byte[] pdfA;
    private Invoice faktur4jDraft;
    private org.mustangproject.Invoice mustangInvoice;

    /** Builds the two models and the PDF that both libraries embed the invoice in. */
    @Setup
    public void setUp() {
        pdfA = Inputs.pdfA(lines);
        faktur4jDraft = Faktur4jInvoices.draft(lines);
        mustangInvoice = MustangInvoices.invoice(lines);
    }

    /**
     * faktur4j.
     *
     * @return the hybrid PDF
     */
    @Benchmark
    public byte[] faktur4j() {
        return Faktur4jOperations.writeHybridPdf(pdfA, faktur4jDraft);
    }

    /**
     * Mustang.
     *
     * @return the hybrid PDF
     * @throws Exception if the PDF cannot be written
     */
    @Benchmark
    public byte[] mustang() throws Exception {
        return MustangOperations.writeHybridPdf(pdfA, mustangInvoice);
    }
}
