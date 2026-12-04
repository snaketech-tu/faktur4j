package eu.snaketech.faktur4j.cli;

/** The entry point of the {@code faktur4j} command line tool. */
public final class Main {

    private Main() {
    }

    /**
     * Runs the tool and ends the JVM with its exit code: 0 for success, 1 for an invoice or PDF
     * that breaks rules, 2 for wrong usage and 3 for input that cannot be processed.
     *
     * @param args the command and its options; {@code help} lists them
     */
    public static void main(String[] args) {
        int code = new Cli(System.in, System.out, System.err).run(args);
        System.out.flush();
        System.exit(code);
    }
}
