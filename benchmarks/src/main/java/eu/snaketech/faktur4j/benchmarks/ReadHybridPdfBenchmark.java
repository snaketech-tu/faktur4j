package eu.snaketech.faktur4j.benchmarks;

import org.openjdk.jmh.annotations.Benchmark;
import org.openjdk.jmh.annotations.Param;
import org.openjdk.jmh.annotations.Scope;
import org.openjdk.jmh.annotations.Setup;
import org.openjdk.jmh.annotations.State;

/** Hybrid PDF to invoice model. */
@State(Scope.Benchmark)
public class ReadHybridPdfBenchmark {

    /** The number of invoice lines. */
    @Param({"10", "100"})
    public int lines;

    private byte[] hybridPdf;

    /** Writes the hybrid PDF that both libraries read. */
    @Setup
    public void setUp() {
        hybridPdf = Inputs.hybridPdf(lines);
    }

    /**
     * faktur4j.
     *
     * @return the invoice
     */
    @Benchmark
    public Object faktur4j() {
        return Faktur4jOperations.readHybridPdf(hybridPdf);
    }

    /**
     * Mustang.
     *
     * @return the invoice
     * @throws Exception if the invoice cannot be read
     */
    @Benchmark
    public Object mustang() throws Exception {
        return MustangOperations.readHybridPdf(hybridPdf);
    }
}
