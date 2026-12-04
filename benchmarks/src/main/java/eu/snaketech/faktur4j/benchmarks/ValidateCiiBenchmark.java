package eu.snaketech.faktur4j.benchmarks;

import org.openjdk.jmh.annotations.Benchmark;
import org.openjdk.jmh.annotations.Param;
import org.openjdk.jmh.annotations.Scope;
import org.openjdk.jmh.annotations.Setup;
import org.openjdk.jmh.annotations.State;

/**
 * CII XML to a validation result. The two libraries do not check the same things here: faktur4j
 * checks its business rules in Java, Mustang runs the XML schema and the official Schematron.
 */
@State(Scope.Benchmark)
public class ValidateCiiBenchmark {

    /** The number of invoice lines. */
    @Param({"1", "10", "100", "1000"})
    public int lines;

    private byte[] xml;

    /** Writes the invoice that both libraries validate. */
    @Setup
    public void setUp() {
        xml = Inputs.cii(lines);
    }

    /**
     * faktur4j.
     *
     * @return the result
     */
    @Benchmark
    public Object faktur4j() {
        return Faktur4jOperations.validateCii(xml);
    }

    /**
     * Mustang.
     *
     * @return the result
     */
    @Benchmark
    public Object mustang() {
        return MustangOperations.validateCii(xml);
    }
}
