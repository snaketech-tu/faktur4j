package eu.snaketech.faktur4j.benchmarks;

import eu.snaketech.faktur4j.benchmarks.Task.Library;
import java.io.BufferedReader;
import java.io.File;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

/**
 * Measures how much memory the tasks need, which the JMH run cannot tell: JMH reports how much a
 * call allocates, not how much has to fit into the heap at once.
 *
 * <p>Arguments: the mode ({@code full} or {@code smoke}) and the output directory. For every
 * task, library and number of lines, {@link MemoryProbe} runs in JVMs of their own:
 *
 * <ul>
 * <li><b>Smallest heap</b>: the smallest {@code -Xmx} with which a new JVM completes the calls,
 *     found by trying. This is the peak of what the task needs at one time, and it decides the
 *     size of a container or function.</li>
 * <li><b>Kept after the calls</b>: the heap still in use after a full collection, the memory
 *     outside the heap for classes and compiled code, and the number of loaded classes, in a JVM
 *     with plenty of heap. This is what stays occupied between calls in a server.</li>
 * </ul>
 *
 * <p>All JVMs use the serial collector. It has the least overhead of its own, so the smallest
 * heap says most about the task, and its full collection leaves an exact number.
 */
public final class MemoryRunner {

    /** The heap of the runs that measure what is kept, and the upper end of the search, in MB. */
    private static final int LARGE_HEAP = 2048;

    private MemoryRunner() {
    }

    /**
     * Runs the measurement.
     *
     * @param args the mode and the output directory
     * @throws IOException if a file cannot be written or a JVM cannot be started
     * @throws InterruptedException if the run is interrupted
     * @throws ExecutionException if a measurement fails
     */
    public static void main(String[] args) throws IOException, InterruptedException, ExecutionException {
        if (args.length != 2) {
            throw new IllegalArgumentException("Usage: <full|smoke> <output directory>");
        }
        boolean smoke = args[0].toLowerCase(Locale.ROOT).equals("smoke");
        if (!smoke && !args[0].toLowerCase(Locale.ROOT).equals("full")) {
            throw new IllegalArgumentException("Unknown mode " + args[0]);
        }
        Path output = Paths.get(args[1]).toAbsolutePath();
        Path inputs = output.resolve("inputs");
        Inputs.writeTo(inputs);
        int calls = smoke ? 2 : 10;

        // The JVMs do not compete for heap, and their times are not measured, so some run side by side.
        ExecutorService workers = Executors.newFixedThreadPool(
                Math.max(1, Runtime.getRuntime().availableProcessors() - 1));
        List<Future<Measurement>> running = new ArrayList<>();
        try {
            for (Task task : Task.values()) {
                for (int lines : smoke ? new int[] {task.lineCounts[0]} : task.lineCounts) {
                    for (Library library : Library.values()) {
                        running.add(workers.submit(() -> measure(task, library, lines, calls, inputs, smoke)));
                    }
                }
            }
            List<Measurement> measurements = new ArrayList<>();
            for (Future<Measurement> future : running) {
                Measurement measurement = future.get();
                measurements.add(measurement);
                System.out.println(measurement);
            }
            String report = report(measurements, calls, smoke);
            Files.write(output.resolve("memory.md"), report.getBytes(StandardCharsets.UTF_8));
            System.out.println();
            System.out.println(report);
            System.out.println("Report: " + output.resolve("memory.md"));
        } finally {
            workers.shutdownNow();
        }
    }

    private static Measurement measure(Task task, Library library, int lines, int calls, Path inputs, boolean smoke)
            throws IOException, InterruptedException {
        Measurement measurement = new Measurement(task, library, lines);
        long start = System.nanoTime();
        String[] kept = probe(task, library, lines, calls, inputs, LARGE_HEAP, TimeUnit.MINUTES.toMillis(10));
        if (kept == null) {
            throw new IllegalStateException(task + " with " + library + " fails even with " + LARGE_HEAP + " MB.");
        }
        long unconstrained = TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - start);
        measurement.keptHeap = Long.parseLong(kept[0]);
        measurement.keptOutsideHeap = Long.parseLong(kept[1]);
        measurement.classes = Integer.parseInt(kept[2]);

        // A heap that is almost large enough makes the collector run all the time. A JVM that takes
        // far longer than the one with plenty of heap counts as "too small".
        long patience = unconstrained * 4 + TimeUnit.SECONDS.toMillis(20);
        int tooSmall = 1;
        int enough = LARGE_HEAP;
        while (enough - tooSmall > Math.max(1, enough / (smoke ? 3 : 50))) {
            int tried = (tooSmall + enough) / 2;
            if (probe(task, library, lines, calls, inputs, tried, patience) != null) {
                enough = tried;
            } else {
                tooSmall = tried;
            }
        }
        measurement.smallestHeap = enough;
        return measurement;
    }

    /** Runs the probe in a new JVM; returns its measurements, or {@code null} if the heap was too small. */
    private static String[] probe(Task task, Library library, int lines, int calls, Path inputs, int heap,
            long patienceMillis) throws IOException, InterruptedException {
        List<String> command = Arrays.asList(
                Paths.get(System.getProperty("java.home"), "bin", "java").toString(),
                "-XX:+UseSerialGC", "-Xmx" + heap + "m",
                "-D" + Inputs.DIRECTORY_PROPERTY + "=" + inputs,
                "-cp", System.getProperty("java.class.path"),
                MemoryProbe.class.getName(), task.name(), library.name(), Integer.toString(lines),
                Integer.toString(calls));
        Process process = new ProcessBuilder(command)
                .redirectErrorStream(true)
                .redirectInput(ProcessBuilder.Redirect.from(new File(isWindows() ? "NUL" : "/dev/null")))
                .start();
        // The output is read on another thread, so that a JVM that hangs cannot block this one.
        StringBuilder text = new StringBuilder();
        Thread reader = new Thread(() -> {
            try (BufferedReader output = new BufferedReader(
                    new InputStreamReader(process.getInputStream(), StandardCharsets.UTF_8))) {
                for (String line = output.readLine(); line != null; line = output.readLine()) {
                    synchronized (text) {
                        text.append(line).append('\n');
                    }
                }
            } catch (IOException e) {
                // The process was stopped; what was read so far is all there is.
            }
        });
        reader.setDaemon(true);
        reader.start();
        if (!process.waitFor(patienceMillis, TimeUnit.MILLISECONDS)) {
            process.destroyForcibly().waitFor();
            return null;
        }
        reader.join(TimeUnit.SECONDS.toMillis(10));
        String out;
        synchronized (text) {
            out = text.toString();
        }
        if (process.exitValue() == MemoryProbe.OK) {
            for (String line : out.split("\n")) {
                if (line.startsWith(MemoryProbe.RESULT_PREFIX)) {
                    return line.substring(MemoryProbe.RESULT_PREFIX.length()).trim().split(" ");
                }
            }
        }
        // A JVM whose heap is far too small does not get as far as the probe: it ends with an
        // error of its own, or is ended by the first OutOfMemoryError in some other thread.
        if (process.exitValue() == MemoryProbe.OUT_OF_MEMORY || heap < LARGE_HEAP) {
            return null;
        }
        throw new IllegalStateException(task + " with " + library + " failed:\n" + out);
    }

    private static boolean isWindows() {
        return System.getProperty("os.name").toLowerCase(Locale.ROOT).contains("win");
    }

    private static String report(List<Measurement> measurements, int calls, boolean smoke) {
        StringBuilder out = new StringBuilder();
        out.append("## Memory\n\n");
        if (smoke) {
            out.append("> Mode `smoke`: these numbers mean nothing; the run only proves that the measurement works.\n\n");
        }
        out.append("Each number comes from a new JVM (").append(System.getProperty("java.vm.name")).append(' ')
                .append(System.getProperty("java.vm.version")).append(", serial collector) that does the task ")
                .append(calls).append(" times. \"Factor\" is Mustang divided by faktur4j.\n\n");
        out.append("### Smallest heap\n\n");
        out.append("The smallest `-Xmx` with which the JVM completes the calls: the peak of what the task ")
                .append("needs at one time.\n\n");
        out.append("| Task | Lines | faktur4j | Mustang | Factor |\n|---|---:|---:|---:|---:|\n");
        for (int i = 0; i < measurements.size(); i += 2) {
            Measurement faktur4j = measurements.get(i);
            Measurement mustang = measurements.get(i + 1);
            out.append("| ").append(faktur4j.task.title).append(" | ").append(faktur4j.lines)
                    .append(" | ").append(faktur4j.smallestHeap).append(" MB | ").append(mustang.smallestHeap)
                    .append(" MB | ").append(factor(faktur4j.smallestHeap, mustang.smallestHeap)).append(" |\n");
        }
        out.append("\n### Kept after the calls\n\n");
        out.append("What stays occupied when the calls are done, in a JVM with plenty of heap: the heap in ")
                .append("use after a full collection (including the prepared input), the memory outside the ")
                .append("heap for classes and compiled code, and the number of loaded classes.\n\n");
        out.append("| Task | Lines | faktur4j heap | Mustang heap | Factor | faktur4j outside heap ")
                .append("| Mustang outside heap | faktur4j classes | Mustang classes |\n")
                .append("|---|---:|---:|---:|---:|---:|---:|---:|---:|\n");
        for (int i = 0; i < measurements.size(); i += 2) {
            Measurement faktur4j = measurements.get(i);
            Measurement mustang = measurements.get(i + 1);
            out.append("| ").append(faktur4j.task.title).append(" | ").append(faktur4j.lines)
                    .append(" | ").append(megabytes(faktur4j.keptHeap)).append(" | ").append(megabytes(mustang.keptHeap))
                    .append(" | ").append(factor(faktur4j.keptHeap, mustang.keptHeap))
                    .append(" | ").append(megabytes(faktur4j.keptOutsideHeap))
                    .append(" | ").append(megabytes(mustang.keptOutsideHeap))
                    .append(" | ").append(faktur4j.classes).append(" | ").append(mustang.classes).append(" |\n");
        }
        return out.toString();
    }

    private static String megabytes(long bytes) {
        return String.format(Locale.ROOT, "%.1f MB", bytes / (1024.0 * 1024.0));
    }

    private static String factor(double faktur4j, double mustang) {
        double factor = mustang / faktur4j;
        return String.format(Locale.ROOT, factor >= 10 ? "%.0f" : "%.1f", factor);
    }

    /** What was measured for one task, library and number of lines. */
    private static final class Measurement {
        final Task task;
        final Library library;
        final int lines;
        int smallestHeap;
        long keptHeap;
        long keptOutsideHeap;
        int classes;

        Measurement(Task task, Library library, int lines) {
            this.task = task;
            this.library = library;
            this.lines = lines;
        }

        @Override
        public String toString() {
            return String.format(Locale.ROOT, "%s, %d lines, %s: smallest heap %d MB, kept %s heap and %s outside, "
                    + "%d classes", task, lines, library, smallestHeap, megabytes(keptHeap),
                    megabytes(keptOutsideHeap), classes);
        }
    }
}
