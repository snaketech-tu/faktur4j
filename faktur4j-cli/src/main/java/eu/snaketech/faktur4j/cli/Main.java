package eu.snaketech.faktur4j.cli;

import java.util.logging.Level;
import java.util.logging.Logger;

/** The entry point of the {@code faktur4j} command line tool. */
public final class Main {

    /**
     * The loggers of the PDF libraries, which report every flaw of a damaged PDF on standard error.
     * The tool gives its own message instead. They are kept here because the logging framework
     * forgets the settings of loggers that nobody holds.
     */
    private static final Logger[] QUIET = {
        Logger.getLogger("org.apache.pdfbox"), Logger.getLogger("org.apache.fontbox"), Logger.getLogger("org.verapdf"),
    };

    private Main() {
    }

    /**
     * Runs the tool and ends the JVM with its exit code: 0 for success, 1 for an invoice or PDF
     * that breaks rules, 2 for wrong usage and 3 for input that cannot be processed.
     *
     * @param args the command and its options; {@code help} lists them
     */
    public static void main(String[] args) {
        for (Logger logger : QUIET) {
            logger.setLevel(Level.OFF);
        }
        int code = new Cli(System.in, System.out, System.err).run(args);
        System.out.flush();
        System.exit(code);
    }
}
