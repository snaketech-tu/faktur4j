package eu.snaketech.faktur4j.benchmarks;

import eu.snaketech.faktur4j.cii.CiiWriter;
import eu.snaketech.faktur4j.core.calc.InvoiceCalculator;
import eu.snaketech.faktur4j.core.model.Invoice;
import eu.snaketech.faktur4j.pdf.HybridPdfWriter;
import eu.snaketech.faktur4j.pdf.render.InvoiceRenderer;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.time.Instant;
import java.util.Locale;

/**
 * The files that both libraries are given to read: one CII invoice, one PDF/A-3 file and one
 * hybrid PDF per number of lines. Both libraries always get the very same bytes.
 *
 * <p>The files are written by faktur4j. The tests prove that Mustang reads and accepts each of
 * them, so neither library works on input that suits only the other.
 *
 * <p>A benchmark run writes the files once, before the first measurement, and the measured JVMs
 * only load them. A measured JVM therefore starts without any class of either library loaded,
 * which the cold start measurement depends on.
 */
final class Inputs {

    /** The system property that names the directory of the files written by {@link #writeTo}. */
    static final String DIRECTORY_PROPERTY = "benchmarks.inputs";

    /** Every number of lines that a benchmark asks for. */
    static final int[] LINE_COUNTS = {1, 10, 100, 1000};

    private static final Instant FIXED_TIME = Instant.parse("2026-12-04T12:00:00Z");

    private Inputs() {
    }

    /** The scenario as a CII invoice. */
    static byte[] cii(int lines) {
        return stored("invoice-" + lines + ".xml", () -> CiiWriter.create().toBytes(calculated(lines)));
    }

    /** The visible invoice of the scenario: a PDF/A-3 file without embedded XML. */
    static byte[] pdfA(int lines) {
        return stored("visible-" + lines + ".pdf", () -> InvoiceRenderer.create()
                .locale(Locale.GERMANY).creationTime(FIXED_TIME).render(calculated(lines)));
    }

    /** The scenario as a hybrid PDF: {@link #pdfA(int)} with {@link #cii(int)} embedded. */
    static byte[] hybridPdf(int lines) {
        return stored("hybrid-" + lines + ".pdf", () -> HybridPdfWriter.create()
                .modificationTime(FIXED_TIME).embed(pdfA(lines), cii(lines)));
    }

    /** Writes every file into a directory, for measured JVMs that are pointed at it. */
    static void writeTo(Path directory) throws IOException {
        if (System.getProperty(DIRECTORY_PROPERTY) != null) {
            throw new IllegalStateException("This JVM reads the inputs; it must not write them.");
        }
        Files.createDirectories(directory);
        for (int lines : LINE_COUNTS) {
            Files.write(directory.resolve("invoice-" + lines + ".xml"), cii(lines));
            Files.write(directory.resolve("visible-" + lines + ".pdf"), pdfA(lines));
            Files.write(directory.resolve("hybrid-" + lines + ".pdf"), hybridPdf(lines));
        }
    }

    private static byte[] stored(String fileName, Source source) {
        String directory = System.getProperty(DIRECTORY_PROPERTY);
        if (directory == null) {
            return source.create();
        }
        try {
            return Files.readAllBytes(Paths.get(directory, fileName));
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    private static Invoice calculated(int lines) {
        return InvoiceCalculator.en16931().calculate(Faktur4jInvoices.draft(lines));
    }

    private interface Source {
        byte[] create();
    }
}
