package eu.snaketech.faktur4j.cli;

import eu.snaketech.faktur4j.core.io.InvoiceFormatException;
import java.awt.color.ColorSpace;
import java.awt.color.ICC_Profile;
import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.List;
import java.util.concurrent.TimeUnit;

/**
 * Converts an ordinary PDF to PDF/A-3 by running Ghostscript, which has to be installed.
 *
 * <p>The conversion is a best effort: Ghostscript rewrites the file and embeds fonts and a colour
 * profile, but it cannot repair everything. The result is therefore always checked with veraPDF
 * by the caller.
 */
final class Ghostscript {

    /** The environment variable that names the Ghostscript program if it is not {@code gs}. */
    static final String PROGRAM_VARIABLE = "FAKTUR4J_GS";

    private static final long TIMEOUT_SECONDS = 120;

    private final String program;

    Ghostscript(String program) {
        this.program = program;
    }

    /** Returns Ghostscript as the environment names it, {@code gs} by default. */
    static Ghostscript fromEnvironment() {
        String program = System.getenv(PROGRAM_VARIABLE);
        return new Ghostscript(program == null || program.trim().isEmpty() ? "gs" : program.trim());
    }

    /**
     * Converts a PDF to PDF/A-3b with sRGB as its output intent.
     *
     * @throws InvoiceFormatException if Ghostscript is not installed, fails or takes too long
     */
    byte[] toPdfA(byte[] pdf) {
        Path directory = null;
        try {
            directory = Files.createTempDirectory("faktur4j-gs");
            Path input = directory.resolve("input.pdf");
            Path output = directory.resolve("output.pdf");
            Path profile = directory.resolve("srgb.icc");
            Path definition = directory.resolve("pdfa.ps");
            Path log = directory.resolve("gs.log");
            Files.write(input, pdf);
            Files.write(profile, ICC_Profile.getInstance(ColorSpace.CS_sRGB).getData());
            Files.write(definition, definition(profile).getBytes(StandardCharsets.ISO_8859_1));

            List<String> command = Arrays.asList(program, "-dPDFA=3", "-dBATCH", "-dNOPAUSE", "-dQUIET", "-dSAFER",
                    "-sColorConversionStrategy=RGB", "-sDEVICE=pdfwrite", "-dPDFACompatibilityPolicy=1",
                    "--permit-file-read=" + profile, "-sOutputFile=" + output, definition.toString(),
                    input.toString());
            Process process;
            try {
                process = new ProcessBuilder(command).redirectErrorStream(true).redirectOutput(log.toFile()).start();
            } catch (IOException e) {
                throw new InvoiceFormatException("Ghostscript is needed to convert the PDF to PDF/A, but '" + program
                        + "' cannot be started. Install Ghostscript, or name the program in the environment "
                        + "variable " + PROGRAM_VARIABLE + ".", e);
            }
            boolean finished;
            try {
                finished = process.waitFor(TIMEOUT_SECONDS, TimeUnit.SECONDS);
            } catch (InterruptedException e) {
                // The REST server interrupts work that takes too long; Ghostscript must not live on.
                process.destroyForcibly();
                throw e;
            }
            if (!finished) {
                process.destroyForcibly();
                throw new InvoiceFormatException("Ghostscript did not finish converting the PDF to PDF/A within "
                        + TIMEOUT_SECONDS + " seconds.");
            }
            if (process.exitValue() != 0 || !Files.isRegularFile(output) || Files.size(output) == 0) {
                String message = new String(Files.readAllBytes(log), StandardCharsets.UTF_8).trim();
                throw new InvoiceFormatException("Ghostscript could not convert the PDF to PDF/A"
                        + (message.isEmpty() ? "." : ": " + shorten(message)));
            }
            return Files.readAllBytes(output);
        } catch (IOException e) {
            throw new InvoiceFormatException("The PDF cannot be converted to PDF/A: " + e.getMessage(), e);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new InvoiceFormatException("The conversion of the PDF to PDF/A was interrupted.", e);
        } finally {
            delete(directory);
        }
    }

    /** The PostScript that gives the PDF its output intent, with the path as a PostScript string. */
    private static String definition(Path profile) {
        String path = profile.toString().replace("\\", "\\\\").replace("(", "\\(").replace(")", "\\)");
        return "%!\n"
                + "[/_objdef {icc_PDFA} /type /stream /OBJ pdfmark\n"
                + "[{icc_PDFA} << /N 3 >> /PUT pdfmark\n"
                + "[{icc_PDFA} (" + path + ") (r) file /PUT pdfmark\n"
                + "[/_objdef {OutputIntent_PDFA} /type /dict /OBJ pdfmark\n"
                + "[{OutputIntent_PDFA} << /Type /OutputIntent /S /GTS_PDFA1 /DestOutputProfile {icc_PDFA}"
                + " /OutputConditionIdentifier (sRGB) >> /PUT pdfmark\n"
                + "[{Catalog} << /OutputIntents [ {OutputIntent_PDFA} ] >> /PUT pdfmark\n";
    }

    private static String shorten(String message) {
        return message.length() <= 500 ? message : message.substring(0, 500) + "...";
    }

    private static void delete(Path directory) {
        if (directory == null) {
            return;
        }
        File[] files = directory.toFile().listFiles();
        if (files != null) {
            for (File file : files) {
                file.delete();
            }
        }
        directory.toFile().delete();
    }
}
