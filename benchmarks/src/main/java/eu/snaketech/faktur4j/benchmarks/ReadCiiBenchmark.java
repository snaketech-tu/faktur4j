package eu.snaketech.faktur4j.benchmarks;

import org.openjdk.jmh.annotations.Benchmark;
import org.openjdk.jmh.annotations.Param;
import org.openjdk.jmh.annotations.Scope;
import org.openjdk.jmh.annotations.Setup;
import org.openjdk.jmh.annotations.State;

/** CII XML to invoice model. */
@State(Scope.Benchmark)
public class ReadCiiBenchmark {

    /** The number of invoice lines. */
    @Param({"1", "10", "100", "1000"})
    public int lines;

    private byte[] xml;

    /** Writes the invoice that both libraries read. */
    @Setup
    public void setUp() {
        xml = Inputs.cii(lines);
    }

    /**
     * faktur4j.
     *
     * @return the invoice
     */
    @Benchmark
    public Object faktur4j() {
        return Faktur4jOperations.readCii(xml);
    }

    /**
     * Mustang.
     *
     * @return the invoice
     * @throws Exception if the invoice cannot be read
     */
    @Benchmark
    public Object mustang() throws Exception {
        return MustangOperations.readCii(xml);
    }
}
