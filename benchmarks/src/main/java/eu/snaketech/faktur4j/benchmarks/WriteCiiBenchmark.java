package eu.snaketech.faktur4j.benchmarks;

import eu.snaketech.faktur4j.core.model.Invoice;
import org.openjdk.jmh.annotations.Benchmark;
import org.openjdk.jmh.annotations.Param;
import org.openjdk.jmh.annotations.Scope;
import org.openjdk.jmh.annotations.Setup;
import org.openjdk.jmh.annotations.State;
import org.openjdk.jmh.infra.BenchmarkParams;

/** Invoice model to CII XML, including the calculation of the totals. */
@State(Scope.Benchmark)
public class WriteCiiBenchmark {

    /** The number of invoice lines. */
    @Param({"1", "10", "100", "1000"})
    public int lines;

    private Invoice faktur4jDraft;
    private org.mustangproject.Invoice mustangInvoice;

    /**
     * Builds the model of the library that is measured; building it is not measured. The model of
     * the other library is not built, so that none of its classes are loaded in this JVM.
     *
     * @param params the benchmark that runs in this JVM
     */
    @Setup
    public void setUp(BenchmarkParams params) {
        if (params.getBenchmark().endsWith(".mustang")) {
            mustangInvoice = MustangInvoices.invoice(lines);
        } else {
            faktur4jDraft = Faktur4jInvoices.draft(lines);
        }
    }

    /**
     * faktur4j.
     *
     * @return the XML
     */
    @Benchmark
    public byte[] faktur4j() {
        return Faktur4jOperations.writeCii(faktur4jDraft);
    }

    /**
     * Mustang.
     *
     * @return the XML
     */
    @Benchmark
    public byte[] mustang() {
        return MustangOperations.writeCii(mustangInvoice);
    }
}
