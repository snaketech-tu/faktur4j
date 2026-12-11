package eu.snaketech.faktur4j.benchmarks;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.TimeUnit;
import org.openjdk.jmh.annotations.Mode;
import org.openjdk.jmh.profile.GCProfiler;
import org.openjdk.jmh.results.RunResult;
import org.openjdk.jmh.results.format.ResultFormatType;
import org.openjdk.jmh.runner.NoBenchmarksException;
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

    /**
     * The benchmarks in which one call of Mustang takes about a second. A few iterations of a few
     * seconds hold only a handful of calls, too few to warm up and to measure, so these get more
     * iterations; the faktur4j side of them too, so that both are measured alike.
     */
    private static final String SLOW = "\\.(?:ValidateCiiBenchmark|RenderPdfBenchmark)\\.";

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

        List<RunResult> warmResults = new ArrayList<>();
        warmResults.addAll(warm(mode, mode.warm, common(inputs).include(pattern).exclude(SLOW),
                output.resolve("warmed-up.json")));
        // JMH runs a benchmark that matches any of its include patterns; this one needs both.
        warmResults.addAll(warm(mode, mode.slowWarm, common(inputs).include("^(?=.*(?:" + pattern + ")).*" + SLOW),
                output.resolve("warmed-up-slow.json")));

        Collection<RunResult> coldResults = new Runner(common(inputs)
                .include(pattern)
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

    /** Runs the warmed-up series of the benchmarks that the options select; none may match. */
    private static Collection<RunResult> warm(RunMode mode, Series series, ChainedOptionsBuilder options,
            Path result) throws RunnerException {
        options.mode(Mode.AverageTime)
                .timeUnit(TimeUnit.MICROSECONDS)
                .forks(mode.forks)
                .warmupIterations(series.warmupIterations)
                .warmupTime(series.iterationTime)
                .measurementIterations(series.iterations)
                .measurementTime(series.iterationTime)
                .addProfiler(GCProfiler.class)
                .result(result.toString());
        if (mode == RunMode.SMOKE) {
            options.param("lines", Integer.toString(COLD_START_LINES));
        }
        try {
            return new Runner(options.build()).run();
        } catch (NoBenchmarksException e) {
            return Collections.emptyList();
        }
    }

    private static ChainedOptionsBuilder common(Path inputs) {
        return new OptionsBuilder()
                .jvmArgsAppend("-Xms" + HEAP, "-Xmx" + HEAP, "-D" + Inputs.DIRECTORY_PROPERTY + "=" + inputs)
                .shouldFailOnError(true)
                .resultFormat(ResultFormatType.JSON);
    }

    /** The iterations of the warmed-up series in each JVM. */
    static final class Series {

        final int warmupIterations;
        final int iterations;
        final TimeValue iterationTime;

        Series(int warmupIterations, int iterations, TimeValue iterationTime) {
            this.warmupIterations = warmupIterations;
            this.iterations = iterations;
            this.iterationTime = iterationTime;
        }
    }

    /** How long and how often to measure. */
    enum RunMode {
        /** The run behind published numbers: about 45 minutes. */
        FULL(2, new Series(3, 5, TimeValue.seconds(2)), new Series(10, 10, TimeValue.seconds(2)), 10),
        /** A few minutes; good enough to see the effect of a change. */
        QUICK(1, new Series(2, 3, TimeValue.seconds(1)), new Series(5, 5, TimeValue.seconds(1)), 3),
        /** Only proves that every benchmark runs; the numbers mean nothing. */
        SMOKE(1, new Series(0, 1, TimeValue.milliseconds(200)), new Series(0, 1, TimeValue.milliseconds(200)), 1);

        final int forks;
        /** The warmed-up series of most benchmarks. */
        final Series warm;
        /** The warmed-up series of the benchmarks in which Mustang takes about a second per call. */
        final Series slowWarm;
        final int coldStarts;

        RunMode(int forks, Series warm, Series slowWarm, int coldStarts) {
            this.forks = forks;
            this.warm = warm;
            this.slowWarm = slowWarm;
            this.coldStarts = coldStarts;
        }
    }
}
