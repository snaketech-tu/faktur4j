package eu.snaketech.faktur4j.cli;

import eu.snaketech.faktur4j.core.io.InvoiceFormatException;
import eu.snaketech.faktur4j.core.model.Invoice;
import eu.snaketech.faktur4j.core.rules.Issue;
import eu.snaketech.faktur4j.core.rules.Severity;
import eu.snaketech.faktur4j.core.rules.ValidationResult;
import eu.snaketech.faktur4j.json.InvoiceJsonSchema;
import eu.snaketech.faktur4j.json.InvoiceJsonWriter;
import eu.snaketech.faktur4j.json.ValidationResultJson;
import eu.snaketech.faktur4j.pdf.EmbeddedInvoice;
import eu.snaketech.faktur4j.pdf.HybridPdfReader;
import eu.snaketech.faktur4j.pdf.HybridProfile;
import eu.snaketech.faktur4j.pdf.NotPdfAException;
import eu.snaketech.faktur4j.verapdf.PdfAReport;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.PrintStream;
import java.io.UncheckedIOException;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.NoSuchFileException;
import java.nio.file.Paths;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/** The commands of the tool. Reads files or standard input and writes files or standard output. */
final class Cli {

    /** Everything went well. */
    static final int OK = 0;
    /** The invoice breaks business rules, or the PDF breaks the rules of PDF/A. */
    static final int INVALID = 1;
    /** The tool was called with wrong arguments. */
    static final int USAGE = 2;
    /** The input cannot be read or processed, or the output cannot be written. */
    static final int FAILED = 3;

    private static final String HELP = String.join("\n",
            "faktur4j - electronic invoices: EN16931, XRechnung, ZUGFeRD and Factur-X",
            "",
            "Usage: faktur4j <command> [options]",
            "",
            "Commands:",
            "  create <invoice.json>      Write an invoice in the faktur4j JSON format as XML,",
            "                             or as a hybrid PDF with --pdf or --render.",
            "      --syntax cii|ubl       The XML syntax (default: cii).",
            "      --pdf <file>           The PDF/A file to embed the invoice in.",
            "      --render               Draw the visible invoice and embed the invoice in it.",
            "      --language de|en       The language of the drawn invoice (default: from the",
            "                             country of the seller).",
            "      --logo <file>          A PNG or JPEG image for the letterhead of the drawn invoice.",
            "      --profile <name>       Write the CII XML in a profile: minimum, basic-wl, basic,",
            "                             en16931, extended or xrechnung (default: the one the",
            "                             invoice names). Also checks the rules of that profile.",
            "      --calculate            Calculate line amounts, VAT breakdown and totals first.",
            "      --no-validate          Write the invoice even if it breaks business rules.",
            "      --rules <name>         The rules to check: auto or a profile (default: auto, the",
            "                             profile the invoice names; with --profile, that profile).",
            "      --convert-pdf          Convert a PDF that is not PDF/A with Ghostscript first.",
            "      --verify-pdf           Check the hybrid PDF with veraPDF.",
            "  embed <file.pdf> <invoice.xml>   Embed existing CII XML in a PDF/A file.",
            "      --profile, --convert-pdf, --verify-pdf   As for create.",
            "  extract <hybrid.pdf>       Write the XML embedded in a hybrid PDF.",
            "  render <file>              Draw an invoice (JSON, CII or UBL XML, or hybrid PDF) as",
            "                             a PDF/A-3 file without embedded XML.",
            "      --language, --logo     As for create.",
            "      --calculate            Calculate first.",
            "  validate <file>            Check the business rules of an invoice (JSON, CII or UBL",
            "                             XML, or hybrid PDF). Exit code 1 if it breaks rules.",
            "                             A hybrid PDF is also checked for the way the XML is",
            "                             embedded, and the visible PDF must show the same invoice",
            "                             number, dates, parties, totals and IBAN as the XML.",
            "      --rules <name>         As for create.",
            "      --calculate            Calculate before checking.",
            "      --json                 Print the result as JSON.",
            "  convert <file> --to json|cii|ubl   Convert an invoice (JSON, CII or UBL XML, or",
            "                             hybrid PDF).",
            "      --calculate            Calculate first.",
            "  verify-pdf <file.pdf>      Check a PDF against PDF/A with veraPDF.",
            "  schema                     Write the JSON Schema of the invoice format.",
            "  serve                      Start the REST server.",
            "      --host <address>       The address to listen on (default: 127.0.0.1).",
            "      --port <number>        The port (default: 8080).",
            "      --max-body-mb <n>      The largest request body in MB (default: 32).",
            "      --threads <n>          The number of requests worked on at once (default: 8).",
            "      --queue <n>            The number of requests that may wait for a worker;",
            "                             more are answered with 503 (default: 16).",
            "      --request-timeout <s>  Seconds for a request to arrive, and again for a free",
            "                             worker and for the answer to leave (default: 30).",
            "      --processing-timeout <s>",
            "                             Seconds for the work on one request (default: 180).",
            "      --max-connections <n>  The most open connections (default: 256; Java 21).",
            "      --token-file <file>    Ask callers for the token in this file, sent as",
            "                             'Authorization: Bearer <token>'. The environment",
            "                             variable FAKTUR4J_TOKEN does the same.",
            "      --allow-convert        Let callers have a PDF converted to PDF/A with",
            "                             Ghostscript ('convert' of /v1/invoice/pdf). Off by",
            "                             default, as Ghostscript then reads what callers send.",
            "                             FAKTUR4J_ALLOW_CONVERT=true does the same.",
            "  version                    Print the version.",
            "  help                       Print this help.",
            "",
            "Common options:",
            "  -o, --output <file>        Where to write (default: standard output).",
            "  A file named - is standard input.",
            "",
            "Exit codes: 0 success, 1 rules broken, 2 wrong usage, 3 input cannot be processed.",
            "");

    /** The environment variable with the token of the REST server. */
    static final String TOKEN_VARIABLE = "FAKTUR4J_TOKEN";
    /** The environment variable that does what {@code --allow-convert} does. */
    static final String ALLOW_CONVERT_VARIABLE = "FAKTUR4J_ALLOW_CONVERT";

    private final InputStream in;
    private final PrintStream out;
    private final PrintStream err;
    private final Map<String, String> environment;

    Cli(InputStream in, PrintStream out, PrintStream err) {
        this(in, out, err, System.getenv());
    }

    Cli(InputStream in, PrintStream out, PrintStream err, Map<String, String> environment) {
        this.in = in;
        this.out = out;
        this.err = err;
        this.environment = environment;
    }

    /** Runs a command and returns the exit code. Never throws. */
    int run(String... args) {
        try {
            if (args.length == 0) {
                err.print(HELP);
                return USAGE;
            }
            return command(args[0], Arrays.asList(args).subList(1, args.length));
        } catch (UsageException e) {
            err.println("Error: " + e.getMessage());
            err.println("Run 'faktur4j help' for the commands and their options.");
            return USAGE;
        } catch (RulesBrokenException e) {
            err.println("Error: " + e.getMessage());
            if (e.validation() != null) {
                print(e.validation(), err);
            } else {
                for (String failure : e.pdfFailures()) {
                    err.println("  " + failure);
                }
            }
            return INVALID;
        } catch (NotPdfAException e) {
            err.println("Error: " + e.getMessage());
            err.println("With --convert-pdf the tool converts the PDF with Ghostscript first.");
            return FAILED;
        } catch (InvoiceFormatException | UncheckedIOException e) {
            err.println("Error: " + e.getMessage());
            return FAILED;
        } catch (RuntimeException e) {
            err.println("Error: unexpected failure, please report it: " + e);
            return FAILED;
        }
    }

    private int command(String command, List<String> rest) {
        switch (command) {
            case "create":
                return create(rest);
            case "embed":
                return embed(rest);
            case "extract":
                return extract(rest);
            case "render":
                return render(rest);
            case "validate":
                return validate(rest);
            case "convert":
                return convert(rest);
            case "verify-pdf":
                return verifyPdf(rest);
            case "schema":
                write(arguments(rest, 0, set("--output"), set()),
                        InvoiceJsonSchema.toJson().getBytes(StandardCharsets.UTF_8));
                return OK;
            case "serve":
                return serve(rest);
            case "version":
            case "--version":
                out.println("faktur4j " + version());
                return OK;
            case "help":
            case "--help":
            case "-h":
                out.print(HELP);
                return OK;
            default:
                throw new UsageException("Unknown command '" + command + "'.");
        }
    }

    private int create(List<String> rest) {
        Arguments arguments = arguments(rest, 1,
                set("--output", "--syntax", "--pdf", "--profile", "--rules", "--language", "--logo"),
                set("--calculate", "--no-validate", "--convert-pdf", "--verify-pdf", "--render"));
        String syntax = arguments.value("--syntax");
        String pdf = arguments.value("--pdf");
        boolean render = arguments.flag("--render");
        boolean hybrid = pdf != null || render;
        if (pdf != null && render) {
            throw new UsageException("Give either --pdf with a finished PDF or --render to have the invoice "
                    + "drawn, not both.");
        }
        if (hybrid && syntax != null && !"cii".equalsIgnoreCase(syntax)) {
            throw new UsageException("A hybrid PDF always carries CII; --pdf and --render cannot be combined "
                    + "with --syntax " + syntax + ".");
        }
        if (!hybrid && arguments.flag("--verify-pdf")) {
            throw new UsageException("--verify-pdf needs --pdf or --render.");
        }
        if (pdf == null && arguments.flag("--convert-pdf")) {
            throw new UsageException("--convert-pdf needs --pdf.");
        }
        if (!render && (arguments.value("--language") != null || arguments.value("--logo") != null)) {
            throw new UsageException("--language and --logo need --render.");
        }
        byte[] input = read(arguments.positional().get(0));
        if (Documents.kind(input) != Documents.Kind.JSON) {
            throw new UsageException("create takes an invoice in the faktur4j JSON format; use convert or embed "
                    + "for XML and PDF.");
        }
        String profile = arguments.value("--profile");
        HybridProfile hybridProfile = Documents.profile(profile);
        String rules = arguments.value("--rules") == null ? profile : arguments.value("--rules");
        Invoice invoice = Documents.prepare(Documents.read(input), arguments.flag("--calculate"),
                !arguments.flag("--no-validate"), rules);
        byte[] xml = Documents.xml(invoice, syntax, hybridProfile == null ? null : hybridProfile.profile());
        if (!hybrid) {
            write(arguments, xml);
        } else {
            byte[] visible = render ? Documents.render(invoice, arguments.value("--language"), logo(arguments))
                    : read(pdf);
            write(arguments, Documents.hybrid(visible, xml, hybridProfile,
                    arguments.flag("--convert-pdf"), arguments.flag("--verify-pdf")));
        }
        return OK;
    }

    private int render(List<String> rest) {
        Arguments arguments = arguments(rest, 1, set("--output", "--language", "--logo"), set("--calculate"));
        Invoice invoice = Documents.prepare(Documents.read(read(arguments.positional().get(0))),
                arguments.flag("--calculate"), false, null);
        write(arguments, Documents.render(invoice, arguments.value("--language"), logo(arguments)));
        return OK;
    }

    private byte[] logo(Arguments arguments) {
        String file = arguments.value("--logo");
        return file == null ? null : read(file);
    }

    private int embed(List<String> rest) {
        Arguments arguments = arguments(rest, 2, set("--output", "--profile"),
                set("--convert-pdf", "--verify-pdf"));
        byte[] pdf = read(arguments.positional().get(0));
        byte[] xml = read(arguments.positional().get(1));
        write(arguments, Documents.hybrid(pdf, xml, Documents.profile(arguments.value("--profile")),
                arguments.flag("--convert-pdf"), arguments.flag("--verify-pdf")));
        return OK;
    }

    private int extract(List<String> rest) {
        Arguments arguments = arguments(rest, 1, set("--output"), set());
        EmbeddedInvoice invoice = HybridPdfReader.create().extract(read(arguments.positional().get(0)));
        write(arguments, invoice.xml());
        return OK;
    }

    private int validate(List<String> rest) {
        Arguments arguments = arguments(rest, 1, set("--output", "--rules"), set("--calculate", "--json"));
        ValidationResult result = Documents.validate(read(arguments.positional().get(0)),
                arguments.flag("--calculate"), arguments.value("--rules"));
        if (arguments.flag("--json")) {
            write(arguments, (ValidationResultJson.toJson(result) + "\n").getBytes(StandardCharsets.UTF_8));
        } else {
            ByteArrayOutputStream text = new ByteArrayOutputStream();
            PrintStream printer = printer(text);
            print(result, printer);
            printer.println(result.isValid()
                    ? "The invoice is valid" + (result.warnings().isEmpty() ? "."
                            : ", with " + result.warnings().size() + " warning(s).")
                    : "The invoice is not valid: " + result.errors().size() + " error(s), "
                            + result.warnings().size() + " warning(s).");
            printer.flush();
            write(arguments, text.toByteArray());
        }
        return result.isValid() ? OK : INVALID;
    }

    private int convert(List<String> rest) {
        Arguments arguments = arguments(rest, 1, set("--output", "--to"), set("--calculate"));
        String target = arguments.value("--to");
        if (target == null) {
            throw new UsageException("convert needs --to json, --to cii or --to ubl.");
        }
        target = target.toLowerCase(Locale.ROOT);
        if (!target.equals("json") && !target.equals("cii") && !target.equals("ubl")) {
            throw new UsageException("Unknown target '" + arguments.value("--to") + "': use json, cii or ubl.");
        }
        Invoice invoice = Documents.prepare(Documents.read(read(arguments.positional().get(0))),
                arguments.flag("--calculate"), false, null);
        write(arguments, target.equals("json")
                ? (InvoiceJsonWriter.create().toJson(invoice) + "\n").getBytes(StandardCharsets.UTF_8)
                : Documents.xml(invoice, target));
        return OK;
    }

    private int verifyPdf(List<String> rest) {
        Arguments arguments = arguments(rest, 1, set(), set());
        PdfAReport report = Documents.verifyPdf(read(arguments.positional().get(0)));
        out.println("The PDF is valid PDF/A-" + report.flavour() + ".");
        return OK;
    }

    private int serve(List<String> rest) {
        Arguments arguments = serveArguments(rest);
        int port = number(arguments, "--port", 8080, 0, 65535);
        String host = arguments.value("--host", "127.0.0.1");
        ServerLimits limits = limits(arguments);
        Server server;
        try {
            server = new Server(new InetSocketAddress(host, port), limits, err);
        } catch (IOException e) {
            throw new UncheckedIOException("The server cannot listen on port " + port + ": " + e.getMessage(), e);
        }
        server.start();
        err.println("faktur4j " + version() + " is listening on " + server.address() + ".");
        if (limits.token == null && !server.address().getAddress().isLoopbackAddress()) {
            err.println("Warning: the server takes requests from other machines without a token. Set one with "
                    + "--token-file or FAKTUR4J_TOKEN unless only trusted programs can reach it.");
        }
        if (limits.convert) {
            err.println("Callers can have PDFs converted to PDF/A with Ghostscript (--allow-convert).");
        }
        Runtime.getRuntime().addShutdownHook(new Thread(server::stop, "faktur4j-shutdown"));
        server.awaitStop();
        // After an error that may have broken the JVM, the process ends so that it can be started again.
        return server.failure() == null ? OK : FAILED;
    }

    private static Arguments serveArguments(List<String> rest) {
        return arguments(rest, 0, set("--host", "--port", "--max-body-mb", "--threads", "--queue",
                "--request-timeout", "--processing-timeout", "--max-connections", "--token-file"),
                set("--allow-convert"));
    }

    /** The limits of the server that the options of {@code serve} and the environment give. */
    ServerLimits limits(List<String> rest) {
        return limits(serveArguments(rest));
    }

    private ServerLimits limits(Arguments arguments) {
        ServerLimits defaults = ServerLimits.defaults();
        return defaults
                .withMaxBody(number(arguments, "--max-body-mb", defaults.maxBody / (1024 * 1024), 1, 1024) * 1024
                        * 1024)
                .withWorkers(number(arguments, "--threads", defaults.threads, 1, 1024),
                        number(arguments, "--queue", defaults.queue, 0, 10000))
                .withTimeouts(number(arguments, "--request-timeout", defaults.requestTimeoutSeconds, 1, 3600),
                        number(arguments, "--processing-timeout", defaults.processingTimeoutSeconds, 1, 86400))
                .withMaxConnections(number(arguments, "--max-connections", defaults.maxConnections, 1, 100000))
                .withToken(token(arguments.value("--token-file")))
                .withConvert(arguments.flag("--allow-convert") || allowConvertVariable());
    }

    /** Whether the environment lets the server convert PDFs: {@code true} or {@code false}, empty for false. */
    private boolean allowConvertVariable() {
        String value = environment.get(ALLOW_CONVERT_VARIABLE);
        if (value == null || value.trim().isEmpty() || value.trim().equalsIgnoreCase("false")) {
            return false;
        }
        if (value.trim().equalsIgnoreCase("true")) {
            return true;
        }
        throw new UsageException(ALLOW_CONVERT_VARIABLE + " has to be true or false.");
    }

    /** The token of the server: from the file if one is named, else from the environment, else none. */
    private String token(String file) {
        String token;
        if (file != null) {
            token = new String(read(file), StandardCharsets.UTF_8);
        } else {
            token = environment.get(TOKEN_VARIABLE);
            if (token == null) {
                return null;
            }
        }
        token = token.trim();
        if (token.length() < 16 || hasSpace(token)) {
            throw new UsageException("The token needs at least 16 characters and no spaces"
                    + (file != null ? " (in " + file + ")." : " (in " + TOKEN_VARIABLE + ")."));
        }
        return token;
    }

    /** Whether a text has white space or control characters anywhere, also on more than one line. */
    static boolean hasSpace(String text) {
        for (int i = 0; i < text.length(); i++) {
            char c = text.charAt(i);
            if (Character.isWhitespace(c) || Character.isSpaceChar(c) || Character.isISOControl(c)) {
                return true;
            }
        }
        return false;
    }

    private static int number(Arguments arguments, String name, int fallback, int min, int max) {
        String value = arguments.value(name);
        if (value == null) {
            return fallback;
        }
        try {
            int number = Integer.parseInt(value.trim());
            if (number >= min && number <= max) {
                return number;
            }
        } catch (NumberFormatException e) {
            // Reported below.
        }
        throw new UsageException("The option " + name + " needs a number from " + min + " to " + max + ".");
    }

    private static Arguments arguments(List<String> rest, int positional, Set<String> valueOptions, Set<String> flags) {
        Arguments arguments = Arguments.parse(rest, valueOptions, flags);
        if (arguments.positional().size() != positional) {
            throw new UsageException(positional == 0 ? "This command takes no file."
                    : "This command needs " + positional + " file(s), but got " + arguments.positional().size() + ".");
        }
        return arguments;
    }

    private static Set<String> set(String... names) {
        return names.length == 0 ? Collections.<String>emptySet() : new HashSet<String>(Arrays.asList(names));
    }

    private byte[] read(String file) {
        try {
            if (file.equals("-")) {
                ByteArrayOutputStream buffer = new ByteArrayOutputStream();
                byte[] chunk = new byte[8192];
                for (int n = in.read(chunk); n >= 0; n = in.read(chunk)) {
                    buffer.write(chunk, 0, n);
                }
                return buffer.toByteArray();
            }
            return Files.readAllBytes(Paths.get(file));
        } catch (NoSuchFileException e) {
            throw new UncheckedIOException("The file " + file + " does not exist.", e);
        } catch (IOException e) {
            throw new UncheckedIOException("The file " + file + " cannot be read: " + e.getMessage(), e);
        }
    }

    private void write(Arguments arguments, byte[] data) {
        String file = arguments.value("--output");
        try {
            if (file == null || file.equals("-")) {
                out.write(data);
                out.flush();
            } else {
                Files.write(Paths.get(file), data);
            }
        } catch (IOException e) {
            throw new UncheckedIOException("The file " + file + " cannot be written: " + e.getMessage(), e);
        }
    }

    private static void print(ValidationResult result, PrintStream stream) {
        for (Issue issue : result.issues()) {
            stream.println((issue.severity() == Severity.ERROR ? "error   " : "warning ") + issue.ruleId()
                    + (issue.path() == null ? "" : " (" + issue.path() + ")") + ": " + issue.message());
        }
    }

    private static PrintStream printer(ByteArrayOutputStream target) {
        try {
            return new PrintStream(target, false, "UTF-8");
        } catch (java.io.UnsupportedEncodingException e) {
            throw new IllegalStateException(e);
        }
    }

    /** Returns the version from the manifest of the jar, or {@code development} outside a jar. */
    static String version() {
        String version = Cli.class.getPackage().getImplementationVersion();
        return version == null ? "development" : version;
    }
}
