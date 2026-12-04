package eu.snaketech.faktur4j.cli;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** The parsed arguments of a command: its positional arguments, options with a value and flags. */
final class Arguments {

    private final List<String> positional = new ArrayList<String>();
    private final Map<String, String> values = new LinkedHashMap<String, String>();

    private Arguments() {
    }

    /**
     * Parses the arguments of a command.
     *
     * @param args the arguments after the command
     * @param valueOptions the options that take a value, such as {@code --output}
     * @param flags the options without a value, such as {@code --calculate}
     * @throws UsageException for an unknown option, a missing value or an option given twice
     */
    static Arguments parse(List<String> args, Set<String> valueOptions, Set<String> flags) {
        Arguments arguments = new Arguments();
        for (int i = 0; i < args.size(); i++) {
            String arg = args.get(i);
            if (!arg.startsWith("-") || arg.equals("-")) {
                arguments.positional.add(arg);
                continue;
            }
            String name = arg.equals("-o") ? "--output" : arg;
            String value = null;
            int equals = name.indexOf('=');
            if (equals > 0) {
                value = name.substring(equals + 1);
                name = name.substring(0, equals);
            }
            if (flags.contains(name)) {
                if (value != null) {
                    throw new UsageException("The option " + name + " takes no value.");
                }
                value = "true";
            } else if (valueOptions.contains(name)) {
                if (value == null) {
                    if (i + 1 >= args.size()) {
                        throw new UsageException("The option " + name + " needs a value.");
                    }
                    value = args.get(++i);
                }
            } else {
                throw new UsageException("Unknown option " + name + ".");
            }
            if (arguments.values.put(name, value) != null) {
                throw new UsageException("The option " + name + " is given twice.");
            }
        }
        return arguments;
    }

    List<String> positional() {
        return Collections.unmodifiableList(positional);
    }

    /** Returns the value of an option, or {@code null} if it is not given. */
    String value(String name) {
        return values.get(name);
    }

    String value(String name, String fallback) {
        String value = values.get(name);
        return value == null ? fallback : value;
    }

    boolean flag(String name) {
        return values.containsKey(name);
    }
}
