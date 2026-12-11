package eu.snaketech.faktur4j.cli;

import eu.snaketech.faktur4j.core.io.InvoiceFormatException;
import java.awt.color.ColorSpace;
import java.awt.color.ICC_Profile;
import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.TimeUnit;

/**
 * Converts an ordinary PDF to PDF/A-3 by running Ghostscript, which has to be installed.
 *
 * <p>The conversion is a best effort: Ghostscript rewrites the file and embeds fonts and a colour
 * profile, but it cannot repair everything. The result is therefore always checked with veraPDF
 * by the caller.
 *
 * <p>Ghostscript runs in a directory of its own, which is deleted afterwards, with only the
 * environment variables it needs, and it is stopped when it takes too long or writes too much.
 * Its messages are passed on without the paths of that directory.
 */
final class Ghostscript {

    /** The environment variable that names the Ghostscript program if it is not {@code gs}. */
    static final String PROGRAM_VARIABLE = "FAKTUR4J_GS";

    /** The variables of the environment that Ghostscript gets; it gets no others. */
    static final List<String> PASSED_VARIABLES = Arrays.asList("PATH", "SystemRoot", "GS_LIB", "GS_FONTPATH");
    /** The variables that name the directory for temporary files; they name the work directory. */
    static final List<String> TEMP_VARIABLES = Arrays.asList("TMPDIR", "TEMP", "TMP");
    /** The least that Ghostscript may write: the result, its temporary files and its messages. */
    static final long MIN_WRITE_LIMIT = 32L * 1024 * 1024;
    /** How much of the messages of Ghostscript is read. */
    static final int MAX_LOG = 4096;

    private static final String PREFIX = "faktur4j-gs";
    /** The name under which the path of the colour profile is handed to the PostScript. */
    private static final String PROFILE_NAME = "faktur4jIccProfile";
    private static final long TIMEOUT_SECONDS = 120;
    /** How often a running conversion is checked for its time and the size of what it wrote. */
    private static final long POLL_MILLISECONDS = 50;
    /** How long a stopped Ghostscript is waited for before its directory is deleted. */
    private static final long STOP_SECONDS = 10;

    /**
     * The PostScript that gives the PDF its output intent. It takes the path of the profile from
     * the command line, where Java passes it in the encoding of the system; written into the
     * PostScript, a path with other than ASCII characters would need that encoding too.
     */
    private static final String DEFINITION = "%!\n"
            + "[/_objdef {icc_PDFA} /type /stream /OBJ pdfmark\n"
            + "[{icc_PDFA} << /N 3 >> /PUT pdfmark\n"
            + "[{icc_PDFA} " + PROFILE_NAME + " (r) file /PUT pdfmark\n"
            + "[/_objdef {OutputIntent_PDFA} /type /dict /OBJ pdfmark\n"
            + "[{OutputIntent_PDFA} << /Type /OutputIntent /S /GTS_PDFA1 /DestOutputProfile {icc_PDFA}"
            + " /OutputConditionIdentifier (sRGB) >> /PUT pdfmark\n"
            + "[{Catalog} << /OutputIntents [ {OutputIntent_PDFA} ] >> /PUT pdfmark\n";

    private final String program;
    private final Path parent;
    private final Map<String, String> environment;

    Ghostscript(String program) {
        this(program, null, System.getenv());
    }

    /**
     * @param program the Ghostscript program
     * @param parent where the work directory is created, or {@code null} for the temporary directory
     * @param environment the environment the variables Ghostscript gets are taken from
     */
    Ghostscript(String program, Path parent, Map<String, String> environment) {
        this.program = program;
        this.parent = parent;
        this.environment = environment;
    }

    /** Returns Ghostscript as the environment names it, {@code gs} by default. */
    static Ghostscript fromEnvironment() {
        String program = System.getenv(PROGRAM_VARIABLE);
        return new Ghostscript(program == null || program.trim().isEmpty() ? "gs" : program.trim());
    }

    /**
     * The most that Ghostscript may write for a PDF: four times its size, and at least
     * {@link #MIN_WRITE_LIMIT}.
     */
    static long writeLimit(int pdfLength) {
        return Math.max(MIN_WRITE_LIMIT, 4L * pdfLength);
    }

    /**
     * Converts a PDF to PDF/A-3b with sRGB as its output intent.
     *
     * @throws InvoiceFormatException if Ghostscript is not installed, fails, takes too long or
     *     writes too much
     */
    byte[] toPdfA(byte[] pdf) {
        Path directory = null;
        Set<String> hidden = new HashSet<String>();
        Process process = null;
        try {
            directory = parent == null ? Files.createTempDirectory(PREFIX) : Files.createTempDirectory(parent, PREFIX);
            remember(hidden, directory);
            Path input = directory.resolve("input.pdf");
            Path output = directory.resolve("output.pdf");
            Path profile = directory.resolve("srgb.icc");
            Path definition = directory.resolve("pdfa.ps");
            Path log = directory.resolve("gs.log");
            Files.write(input, pdf);
            Files.write(profile, ICC_Profile.getInstance(ColorSpace.CS_sRGB).getData());
            Files.write(definition, DEFINITION.getBytes(StandardCharsets.US_ASCII));

            List<String> command = Arrays.asList(program, "-dPDFA=3", "-dBATCH", "-dNOPAUSE", "-dQUIET", "-dSAFER",
                    "-sColorConversionStrategy=RGB", "-sDEVICE=pdfwrite", "-dPDFACompatibilityPolicy=1",
                    "-s" + PROFILE_NAME + "=" + profile, "--permit-file-read=" + profile, "-sOutputFile=" + output,
                    definition.toString(), input.toString());
            try {
                process = builder(command, directory, log).start();
            } catch (IOException e) {
                throw new InvoiceFormatException("Ghostscript is needed to convert the PDF to PDF/A, but '" + program
                        + "' cannot be started. Install Ghostscript, or name the program in the environment "
                        + "variable " + PROGRAM_VARIABLE + ".", e);
            }
            await(process, directory, writeLimit(pdf.length));
            if (process.exitValue() != 0 || !Files.isRegularFile(output) || Files.size(output) == 0) {
                String message = hide(hidden, readLog(log)).trim();
                throw new InvoiceFormatException("Ghostscript could not convert the PDF to PDF/A"
                        + (message.isEmpty() ? "." : ": " + shorten(message)));
            }
            return Files.readAllBytes(output);
        } catch (IOException e) {
            throw new InvoiceFormatException("The PDF cannot be converted to PDF/A: "
                    + hide(hidden, String.valueOf(e.getMessage())), e);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new InvoiceFormatException("The conversion of the PDF to PDF/A was interrupted.", e);
        } finally {
            // Ghostscript has to be gone before its directory can be deleted.
            if (process != null) {
                stop(process);
            }
            delete(directory);
        }
    }

    /**
     * The process of Ghostscript: in the work directory, with its output in the log and only the
     * variables of {@link #PASSED_VARIABLES} from the environment, which may hold secrets such as the
     * token of the REST server. Its temporary files go to the work directory.
     */
    ProcessBuilder builder(List<String> command, Path directory, Path log) {
        ProcessBuilder builder = new ProcessBuilder(command).directory(directory.toFile()).redirectErrorStream(true)
                .redirectOutput(log.toFile());
        Map<String, String> variables = builder.environment();
        variables.clear();
        for (String name : PASSED_VARIABLES) {
            String value = environment.get(name);
            if (value != null) {
                variables.put(name, value);
            }
        }
        for (String name : TEMP_VARIABLES) {
            variables.put(name, directory.toString());
        }
        return builder;
    }

    /**
     * Waits for Ghostscript to end, and fails when it takes longer than the timeout or the work
     * directory grows beyond the limit, as with a file that expands to an enormous output.
     */
    private static void await(Process process, Path directory, long limit) throws IOException,
            InterruptedException {
        long end = System.nanoTime() + TimeUnit.SECONDS.toNanos(TIMEOUT_SECONDS);
        boolean finished = false;
        while (!finished) {
            finished = process.waitFor(POLL_MILLISECONDS, TimeUnit.MILLISECONDS);
            if (size(directory) > limit) {
                throw new InvoiceFormatException("Ghostscript wrote more than " + limit / (1024 * 1024)
                        + " MB while converting the PDF to PDF/A, and was stopped.");
            }
            if (!finished && System.nanoTime() - end > 0) {
                throw new InvoiceFormatException("Ghostscript did not finish converting the PDF to PDF/A within "
                        + TIMEOUT_SECONDS + " seconds.");
            }
        }
    }

    /** The size of the files in a directory. */
    static long size(Path directory) {
        long size = 0;
        File[] files = directory.toFile().listFiles();
        if (files != null) {
            for (File file : files) {
                size += file.length();
            }
        }
        return size;
    }

    /**
     * Stops Ghostscript if it still runs, and waits for it to end, also when the thread is
     * interrupted; the interrupt is kept for the caller.
     */
    static void stop(Process process) {
        if (!process.isAlive()) {
            return;
        }
        process.destroyForcibly();
        boolean interrupted = Thread.interrupted();
        try {
            long end = System.nanoTime() + TimeUnit.SECONDS.toNanos(STOP_SECONDS);
            for (long left = end - System.nanoTime(); left > 0 && process.isAlive(); left = end - System.nanoTime()) {
                try {
                    process.waitFor(left, TimeUnit.NANOSECONDS);
                } catch (InterruptedException e) {
                    interrupted = true;
                }
            }
        } finally {
            if (interrupted) {
                Thread.currentThread().interrupt();
            }
        }
    }

    /** The start of the messages of Ghostscript; they can be as long as a PostScript program makes them. */
    private static String readLog(Path log) throws IOException {
        if (!Files.isRegularFile(log)) {
            return "";
        }
        byte[] buffer = new byte[MAX_LOG];
        int length = 0;
        try (InputStream in = Files.newInputStream(log)) {
            for (int n = 0; n >= 0 && length < buffer.length; n = in.read(buffer, length, buffer.length - length)) {
                length += n;
            }
        }
        return new String(buffer, 0, length, StandardCharsets.UTF_8);
    }

    /** Adds the ways the work directory may be written, so that they can be left out of messages. */
    private static void remember(Set<String> hidden, Path directory) {
        for (Path path : new Path[] {directory, directory.toAbsolutePath(), realPath(directory)}) {
            String name = path.toString();
            hidden.add(name + File.separator);
            hidden.add(name.replace('\\', '/') + "/");
            hidden.add(name);
            hidden.add(name.replace('\\', '/'));
        }
    }

    private static Path realPath(Path directory) {
        try {
            return directory.toRealPath();
        } catch (IOException e) {
            return directory;
        }
    }

    /**
     * Leaves the work directory out of a message: its files are named alone, the directory itself
     * as {@code .}. Messages go back to callers of the REST server, who need not know where it works.
     */
    static String hide(Set<String> hidden, String message) {
        List<String> paths = new ArrayList<String>(hidden);
        // The longest first, so that a shorter way of writing the path does not leave a part of a longer one.
        Collections.sort(paths, (a, b) -> b.length() - a.length());
        String result = message;
        for (String path : paths) {
            if (!path.isEmpty()) {
                result = result.replace(path, path.endsWith("/") || path.endsWith(File.separator) ? "" : ".");
            }
        }
        return result;
    }

    private static String shorten(String message) {
        return message.length() <= 500 ? message : message.substring(0, 500) + "...";
    }

    /**
     * Deletes the work directory. Windows may keep a file of a process that was just stopped open
     * for a moment longer, so deleting is tried again for a while.
     */
    private static void delete(Path directory) {
        if (directory == null) {
            return;
        }
        long end = System.nanoTime() + TimeUnit.SECONDS.toNanos(STOP_SECONDS);
        boolean interrupted = Thread.interrupted();
        try {
            while (!deleteOnce(directory.toFile()) && System.nanoTime() - end < 0) {
                try {
                    Thread.sleep(POLL_MILLISECONDS);
                } catch (InterruptedException e) {
                    interrupted = true;
                }
            }
        } finally {
            if (interrupted) {
                Thread.currentThread().interrupt();
            }
        }
    }

    private static boolean deleteOnce(File directory) {
        File[] files = directory.listFiles();
        if (files != null) {
            for (File file : files) {
                file.delete();
            }
        }
        return directory.delete() || !directory.exists();
    }
}
