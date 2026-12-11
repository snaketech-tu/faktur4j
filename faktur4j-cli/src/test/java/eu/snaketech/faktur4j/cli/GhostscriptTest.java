package eu.snaketech.faktur4j.cli;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

import eu.snaketech.faktur4j.cii.CiiWriter;
import eu.snaketech.faktur4j.core.io.InvoiceFormatException;
import eu.snaketech.faktur4j.core.samples.SampleInvoices;
import eu.snaketech.faktur4j.pdf.HybridPdfReader;
import eu.snaketech.faktur4j.pdf.NotPdfAException;
import eu.snaketech.faktur4j.pdf.samples.SamplePdfs;
import eu.snaketech.faktur4j.verapdf.PdfAValidator;
import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.Map;
import java.util.TreeSet;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class GhostscriptTest {

    private static final byte[] XML = CiiWriter.create().toBytes(SampleInvoices.valid().get("standard"));

    private static boolean installed() {
        try {
            return new ProcessBuilder("gs", "--version").redirectErrorStream(true).start().waitFor() == 0;
        } catch (Exception e) {
            return false;
        }
    }

    @Test
    void anOrdinaryPdfIsConvertedAndBecomesAValidHybridInvoice() {
        assumeTrue(installed(), "Ghostscript is not installed");

        byte[] hybrid = Documents.hybrid(SamplePdfs.plain(), XML, null, true, false);

        assertThat(PdfAValidator.create().validate(hybrid).failures()).isEmpty();
        assertThat(HybridPdfReader.create().extract(hybrid).xml()).isEqualTo(XML);
    }

    @Test
    void withoutConversionAnOrdinaryPdfIsRefused() {
        assertThatThrownBy(() -> Documents.hybrid(SamplePdfs.plain(), XML, null, false, false))
                .isInstanceOf(NotPdfAException.class);
    }

    @Test
    void aFileGhostscriptCannotReadIsReported() {
        assumeTrue(installed(), "Ghostscript is not installed");

        assertThatThrownBy(() -> new Ghostscript("gs").toPdfA("no pdf".getBytes(StandardCharsets.UTF_8)))
                .isInstanceOf(InvoiceFormatException.class)
                .hasMessageStartingWith("Ghostscript could not convert the PDF to PDF/A");
    }

    @Test
    void aMissingGhostscriptIsExplained() {
        assertThatThrownBy(() -> new Ghostscript("no-such-ghostscript").toPdfA(SamplePdfs.plain()))
                .isInstanceOf(InvoiceFormatException.class)
                .hasMessageContaining("'no-such-ghostscript' cannot be started")
                .hasMessageContaining("FAKTUR4J_GS");
    }

    @Test
    void ghostscriptGetsOnlyTheVariablesItNeeds(@TempDir Path directory) {
        Map<String, String> environment = new HashMap<String, String>();
        environment.put("PATH", "/usr/bin");
        environment.put("GS_LIB", "/opt/gs/lib");
        environment.put(Cli.TOKEN_VARIABLE, "a-token-that-ghostscript-must-not-see");
        environment.put("HOME", "/home/someone");
        Ghostscript ghostscript = new Ghostscript("gs", null, environment);

        ProcessBuilder builder = ghostscript.builder(Arrays.asList("gs", "-v"), directory, directory.resolve("gs.log"));

        assertThat(new TreeSet<String>(builder.environment().keySet())).containsExactlyInAnyOrder("PATH", "GS_LIB",
                "TMPDIR", "TEMP", "TMP");
        assertThat(builder.environment().get("PATH")).isEqualTo("/usr/bin");
        assertThat(builder.environment().get("TMPDIR")).isEqualTo(directory.toString());
        assertThat(builder.directory()).isEqualTo(directory.toFile());
    }

    @Test
    void theMessagesOfGhostscriptDoNotNameItsDirectory(@TempDir Path parent) throws IOException {
        String program = fake(parent, "echo Error: /undefinedfilename in (%CD%\\input.pdf)\r\nexit /b 1",
                "echo \"Error: /undefinedfilename in ($(pwd)/input.pdf)\"\nexit 1");

        assertThatThrownBy(() -> new Ghostscript(program, parent, System.getenv()).toPdfA(SamplePdfs.plain()))
                .isInstanceOf(InvoiceFormatException.class)
                .hasMessage("Ghostscript could not convert the PDF to PDF/A: Error: /undefinedfilename in (input.pdf)");
        assertThat(workDirectories(parent)).isEmpty();
    }

    @Test
    void ghostscriptIsStoppedWhenItWritesTooMuch(@TempDir Path parent) throws IOException {
        long tooMuch = Ghostscript.MIN_WRITE_LIMIT + 1;
        String program = fake(parent, "fsutil file createnew output.pdf " + tooMuch + " > nul\r\nexit /b 0",
                "head -c " + tooMuch + " /dev/zero > output.pdf\nexit 0");

        assertThatThrownBy(() -> new Ghostscript(program, parent, System.getenv()).toPdfA(SamplePdfs.plain()))
                .isInstanceOf(InvoiceFormatException.class)
                .hasMessage("Ghostscript wrote more than 32 MB while converting the PDF to PDF/A, and was stopped.");
        assertThat(workDirectories(parent)).isEmpty();
    }

    @Test
    void anInterruptedConversionStopsGhostscriptAndCleansUp(@TempDir Path parent) throws Exception {
        // A loop of the shell itself, so that stopping the shell stops all of it.
        String program = fake(parent, "type nul > started\r\n:loop\r\ngoto loop", "touch started\nexec sleep 60");
        AtomicReference<Throwable> failure = new AtomicReference<Throwable>();
        AtomicReference<Boolean> interruptKept = new AtomicReference<Boolean>();
        Thread converter = new Thread(() -> {
            try {
                new Ghostscript(program, parent, System.getenv()).toPdfA(SamplePdfs.plain());
            } catch (Throwable e) {
                failure.set(e);
            }
            interruptKept.set(Thread.currentThread().isInterrupted());
        });
        converter.start();
        long end = System.nanoTime() + java.util.concurrent.TimeUnit.SECONDS.toNanos(20);
        while (!started(parent) && System.nanoTime() < end) {
            Thread.sleep(20);
        }
        assertThat(started(parent)).isTrue();

        converter.interrupt();
        converter.join(20000);

        assertThat(converter.isAlive()).isFalse();
        assertThat(failure.get()).isInstanceOf(InvoiceFormatException.class)
                .hasMessage("The conversion of the PDF to PDF/A was interrupted.");
        assertThat(interruptKept.get()).isTrue();
        // The directory is deleted only after Ghostscript has ended; on Windows a running process keeps it.
        assertThat(workDirectories(parent)).isEmpty();
    }

    @Test
    void theWorkMayWriteFourTimesThePdfAndAtLeast32Mb() {
        assertThat(Ghostscript.writeLimit(1000)).isEqualTo(32L * 1024 * 1024);
        assertThat(Ghostscript.writeLimit(16 * 1024 * 1024)).isEqualTo(64L * 1024 * 1024);
    }

    @Test
    void everyWayOfWritingTheDirectoryIsLeftOut() {
        java.util.Set<String> hidden = new java.util.HashSet<String>(Arrays.asList("/tmp/faktur4j-gs1/",
                "/tmp/faktur4j-gs1", "/private/tmp/faktur4j-gs1/", "/private/tmp/faktur4j-gs1"));

        assertThat(Ghostscript.hide(hidden, "in /private/tmp/faktur4j-gs1/input.pdf, /tmp/faktur4j-gs1 and x"))
                .isEqualTo("in input.pdf, . and x");
        assertThat(Ghostscript.hide(Collections.<String>emptySet(), "as it is")).isEqualTo("as it is");
    }

    /** Writes a program that stands in for Ghostscript: a batch file on Windows, a shell script elsewhere. */
    private static String fake(Path parent, String windows, String unix) throws IOException {
        boolean onWindows = File.separatorChar == '\\';
        Path script = Files.createTempFile(parent, "fake-gs", onWindows ? ".cmd" : ".sh");
        Files.write(script, (onWindows ? "@echo off\r\n" + windows + "\r\n" : "#!/bin/sh\n" + unix + "\n")
                .getBytes(StandardCharsets.US_ASCII));
        assertThat(script.toFile().setExecutable(true)).isTrue();
        return script.toString();
    }

    private static java.util.List<File> workDirectories(Path parent) {
        java.util.List<File> found = new java.util.ArrayList<File>();
        File[] files = parent.toFile().listFiles();
        for (File file : files == null ? new File[0] : files) {
            if (file.getName().startsWith("faktur4j-gs")) {
                found.add(file);
            }
        }
        return found;
    }

    private static boolean started(Path parent) {
        for (File directory : workDirectories(parent)) {
            if (new File(directory, "started").isFile()) {
                return true;
            }
        }
        return false;
    }
}
