package eu.snaketech.faktur4j.benchmarks;

import org.openjdk.jmh.annotations.Benchmark;
import org.openjdk.jmh.annotations.Param;
import org.openjdk.jmh.annotations.Scope;
import org.openjdk.jmh.annotations.Setup;
import org.openjdk.jmh.annotations.State;

/**
 * CII XML to a visible invoice as PDF. The two libraries draw different layouts with different
 * techniques: faktur4j draws with PDFBox, Mustang transforms to XSL-FO and renders with FOP.
 */
@State(Scope.Benchmark)
public class RenderPdfBenchmark {

    /** The number of invoice lines. */
    @Param({"10", "100"})
    public int lines;

    private byte[] xml;

    /** Writes the invoice that both libraries render. */
    @Setup
    public void setUp() {
        xml = Inputs.cii(lines);
    }

    /**
     * faktur4j.
     *
     * @return the PDF
     */
    @Benchmark
    public byte[] faktur4j() {
        return Faktur4jOperations.renderPdf(xml);
    }

    /**
     * Mustang.
     *
     * @return the PDF
     */
    @Benchmark
    public byte[] mustang() {
        return MustangOperations.renderPdf(xml);
    }
}
