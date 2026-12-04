package eu.snaketech.faktur4j.benchmarks;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.Collection;
import java.util.Locale;
import java.util.concurrent.TimeUnit;
import org.openjdk.jmh.annotations.Mode;
import org.openjdk.jmh.profile.GCProfiler;
import org.openjdk.jmh.results.RunResult;
import org.openjdk.jmh.results.format.ResultFormatType;
import org.openjdk.jmh.runner.Runner;
import org.openjdk.jmh.runner.RunnerException;
import org.openjdk.jmh.runner.options.ChainedOptionsBuilder;
import org.openjdk.jmh.runner.options.OptionsBuilder;
import org.openjdk.jmh.runner.options.TimeValue;

/**
 * Runs the benchmarks and writes the report.
 *
 * <p>Arguments: the mode ({@code full}, {@code quick} or {@code smoke}), the output directory
 * and, optionally, a regular expression that selects benchmarks. Two series are measured:
 *
 * <ul>
 * <li><b>Warmed up</b>: the average time and the allocated memory of one call, after the JIT
 *     compiler has done its work. This is what a server or a batch job sees.</li>
 * <li><b>Cold start</b>: the time of the very first call in a new JVM, which includes loading
 *     the classes and, for Mustang, compiling its stylesheets. This is what a command line
 *     call or a short-lived function sees.</li>
 * </ul>
 */
public final class BenchmarkRunner {

    /** Every measured JVM gets the same fixed heap, so that neither library profits from resizing. */
    private static final String HEAP = "1g";

    /** The number of invoice lines of the cold start series. */
    static final int COLD_START_LINES = 10;

    private BenchmarkRunner() {
    }

    /**
     * Runs the benchmarks.
     *
     * @param args the mode, the output directory and optionally a pattern for the benchmark names
     * @throws IOException if a file cannot be written
     * @throws RunnerException if a benchmark fails
     */
    public static void main(String[] args) throws IOException, RunnerException {
        if (args.length < 2 || args.length > 3) {
            throw new IllegalArgumentException("Usage: <full|quick|smoke> <output directory> [<pattern>]");
        }
        RunMode mode = RunMode.valueOf(args[0].toUpperCase(Locale.ROOT));
        Path output = Paths.get(args[1]).toAbsolutePath();
        String pattern = args.length == 3 ? args[2] : "eu\\.snaketech\\.faktur4j\\.benchmarks\\..*";

        Path inputs = output.resolve("inputs");
        Inputs.writeTo(inputs);

        ChainedOptionsBuilder warm = common(pattern, inputs)
                .mode(Mode.AverageTime)
                .timeUnit(TimeUnit.MICROSECONDS)
                .forks(mode.forks)
                .warmupIterations(mode.warmupIterations)
                .warmupTime(mode.iterationTime)
                .measurementIterations(mode.iterations)
                .measurementTime(mode.iterationTime)
                .addProfiler(GCProfiler.class)
                .result(output.resolve("warmed-up.json").toString());
        if (mode == RunMode.SMOKE) {
            warm.param("lines", Integer.toString(COLD_START_LINES));
        }
        Collection<RunResult> warmResults = new Runner(warm.build()).run();

        Collection<RunResult> coldResults = new Runner(common(pattern, inputs)
                .mode(Mode.SingleShotTime)
                .timeUnit(TimeUnit.MILLISECONDS)
                .forks(mode.coldStarts)
                .warmupIterations(0)
                .measurementIterations(1)
                .param("lines", Integer.toString(COLD_START_LINES))
                .result(output.resolve("cold-start.json").toString())
                .build()).run();

        String report = Report.create(mode, warmResults, coldResults);
        Files.write(output.resolve("report.md"), report.getBytes(StandardCharsets.UTF_8));
        System.out.println();
        System.out.println(report);
        System.out.println("Report: " + output.resolve("report.md"));
    }

    private static ChainedOptionsBuilder common(String pattern, Path inputs) {
        return new OptionsBuilder()
                .include(pattern)
                .jvmArgsAppend("-Xms" + HEAP, "-Xmx" + HEAP, "-D" + Inputs.DIRECTORY_PROPERTY + "=" + inputs)
                .shouldFailOnError(true)
                .resultFormat(ResultFormatType.JSON);
    }

    /** How long and how often to measure. */
    enum RunMode {
        /** The run behind published numbers: about half an hour. */
        FULL(2, 3, 5, TimeValue.seconds(2), 10),
        /** A few minutes; good enough to see the effect of a change. */
        QUICK(1, 2, 3, TimeValue.seconds(1), 3),
        /** Only proves that every benchmark runs; the numbers mean nothing. */
        SMOKE(1, 0, 1, TimeValue.milliseconds(200), 1);

        final int forks;
        final int warmupIterations;
        final int iterations;
        final TimeValue iterationTime;
        final int coldStarts;

        RunMode(int forks, int warmupIterations, int iterations, TimeValue iterationTime, int coldStarts) {
            this.forks = forks;
            this.warmupIterations = warmupIterations;
            this.iterations = iterations;
            this.iterationTime = iterationTime;
            this.coldStarts = coldStarts;
        }
    }
}
