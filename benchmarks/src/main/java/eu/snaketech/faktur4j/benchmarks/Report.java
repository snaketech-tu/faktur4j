package eu.snaketech.faktur4j.benchmarks;

import eu.snaketech.faktur4j.benchmarks.BenchmarkRunner.RunMode;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.TreeMap;
import org.openjdk.jmh.results.Result;
import org.openjdk.jmh.results.RunResult;

/** Turns the JMH results into a Markdown report that sets the two libraries side by side. */
final class Report {

    /** The benchmark classes in the order of the report, with the task each one stands for. */
    private static final List<String[]> TASKS = Arrays.asList(
            new String[] {"WriteCiiBenchmark", "Write CII XML (with totals)"},
            new String[] {"ReadCiiBenchmark", "Read CII XML"},
            new String[] {"ValidateCiiBenchmark", "Validate CII XML (different depth)"},
            new String[] {"WriteHybridPdfBenchmark", "Write hybrid PDF"},
            new String[] {"ReadHybridPdfBenchmark", "Read hybrid PDF"},
            new String[] {"RenderPdfBenchmark", "Render invoice as PDF (different layout)"});

    private static final String ALLOCATION = "gc.alloc.rate.norm";

    private Report() {
    }

    static String create(RunMode mode, Collection<RunResult> warm, Collection<RunResult> cold) {
        StringBuilder out = new StringBuilder();
        out.append("# faktur4j and Mustang, measured\n\n");
        if (mode != RunMode.FULL) {
            out.append("> Mode `").append(mode.name().toLowerCase(Locale.ROOT)).append("`: ")
                    .append(mode == RunMode.SMOKE ? "these numbers mean nothing; the run only proves that "
                            + "every benchmark works." : "a short run with wide error margins.")
                    .append("\n\n");
        }
        out.append("- faktur4j from the working tree, Mustang ")
                .append(System.getProperty("benchmarks.mustangVersion", "of an unknown version")).append('\n');
        out.append("- JVM: ").append(System.getProperty("java.vm.name")).append(' ')
                .append(System.getProperty("java.vm.version")).append(", heap fixed at 1 GB, default collector\n");
        out.append("- Machine: ").append(System.getProperty("os.name")).append(' ')
                .append(System.getProperty("os.arch")).append(", ")
                .append(Runtime.getRuntime().availableProcessors()).append(" processors, one benchmark thread\n\n");

        out.append("## Warmed up\n\n");
        out.append("Average time and allocated memory of one call. \"Factor\" is Mustang divided by faktur4j: ")
                .append("above 1, faktur4j is faster or allocates less.\n\n");
        out.append("| Task | Lines | faktur4j | Mustang | Time factor | faktur4j memory | Mustang memory | Memory factor |\n");
        out.append("|---|---:|---:|---:|---:|---:|---:|---:|\n");
        for (Row row : rows(warm)) {
            out.append("| ").append(row.task).append(" | ").append(row.lines)
                    .append(" | ").append(time(row.faktur4j, 1)).append(" | ").append(time(row.mustang, 1))
                    .append(" | ").append(factor(row.faktur4j, row.mustang))
                    .append(" | ").append(bytes(allocation(row.faktur4j)))
                    .append(" | ").append(bytes(allocation(row.mustang)))
                    .append(" | ").append(factor(allocation(row.faktur4j), allocation(row.mustang)))
                    .append(" |\n");
        }

        out.append("\n## Cold start\n\n");
        out.append("Time of the first call in a new JVM, with ").append(BenchmarkRunner.COLD_START_LINES)
                .append(" lines: the average of ").append(mode.coldStarts).append(" JVM starts. ")
                .append("The start of the JVM itself is not included.\n\n");
        out.append("| Task | faktur4j | Mustang | Time factor |\n");
        out.append("|---|---:|---:|---:|\n");
        for (Row row : rows(cold)) {
            out.append("| ").append(row.task)
                    .append(" | ").append(time(row.faktur4j, 1000)).append(" | ").append(time(row.mustang, 1000))
                    .append(" | ").append(factor(row.faktur4j, row.mustang)).append(" |\n");
        }
        return out.toString();
    }

    /** One row per task and number of lines, for the tasks that both libraries were measured on. */
    private static List<Row> rows(Collection<RunResult> results) {
        Map<String, Row> rows = new TreeMap<>();
        for (RunResult result : results) {
            String benchmark = result.getParams().getBenchmark();
            String library = benchmark.substring(benchmark.lastIndexOf('.') + 1);
            String type = benchmark.substring(0, benchmark.lastIndexOf('.'));
            type = type.substring(type.lastIndexOf('.') + 1);
            int task = taskIndex(type);
            int lines = Integer.parseInt(result.getParams().getParam("lines"));
            Row row = rows.computeIfAbsent(String.format(Locale.ROOT, "%02d-%06d", task, lines),
                    key -> new Row(TASKS.get(task)[1], lines));
            if (library.equals("faktur4j")) {
                row.faktur4j = result;
            } else {
                row.mustang = result;
            }
        }
        List<Row> complete = new ArrayList<>();
        for (Row row : rows.values()) {
            if (row.faktur4j != null && row.mustang != null) {
                complete.add(row);
            }
        }
        return complete;
    }

    private static int taskIndex(String type) {
        for (int i = 0; i < TASKS.size(); i++) {
            if (TASKS.get(i)[0].equals(type)) {
                return i;
            }
        }
        throw new IllegalStateException("The report does not know the benchmark " + type + ".");
    }

    private static Result<?> allocation(RunResult result) {
        return result.getSecondaryResults().get(ALLOCATION);
    }

    private static String factor(RunResult faktur4j, RunResult mustang) {
        return factor(faktur4j.getPrimaryResult(), mustang.getPrimaryResult());
    }

    private static String factor(Result<?> faktur4j, Result<?> mustang) {
        if (faktur4j == null || mustang == null || faktur4j.getScore() <= 0) {
            return "n/a";
        }
        double factor = mustang.getScore() / faktur4j.getScore();
        return String.format(Locale.ROOT, factor >= 10 ? "%.0f" : factor >= 1 ? "%.1f" : "%.2f", factor);
    }

    /** A time with its error margin (the 99.9 % confidence interval of JMH), in a readable unit. */
    private static String time(RunResult result, double microsPerUnit) {
        double micros = result.getPrimaryResult().getScore() * microsPerUnit;
        double error = result.getPrimaryResult().getScoreError() * microsPerUnit;
        String unit = "µs";
        if (micros >= 1_000_000) {
            micros /= 1_000_000;
            error /= 1_000_000;
            unit = "s";
        } else if (micros >= 1000) {
            micros /= 1000;
            error /= 1000;
            unit = "ms";
        }
        String margin = Double.isNaN(error) ? "" : " ± " + significant(error, 2);
        return significant(micros, 3) + margin + " " + unit;
    }

    private static String bytes(Result<?> allocation) {
        if (allocation == null) {
            return "n/a";
        }
        double bytes = allocation.getScore();
        if (bytes >= 1024 * 1024) {
            return significant(bytes / (1024 * 1024), 3) + " MB";
        }
        return significant(bytes / 1024, 3) + " KB";
    }

    /** Formats a number with the given count of significant digits and no exponent. */
    private static String significant(double value, int digits) {
        if (value == 0) {
            return "0";
        }
        int magnitude = (int) Math.floor(Math.log10(Math.abs(value)));
        int decimals = Math.max(0, digits - 1 - magnitude);
        return String.format(Locale.ROOT, "%." + decimals + "f", value);
    }

    private static final class Row {
        final String task;
        final int lines;
        RunResult faktur4j;
        RunResult mustang;

        Row(String task, int lines) {
            this.task = task;
            this.lines = lines;
        }
    }
}
