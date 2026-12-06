package eu.snaketech.faktur4j.core.rules;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;

/**
 * The codes that the code list rules of EN16931 (BR-CL) allow, as the official CEN validation
 * artefacts check them.
 *
 * <p>EN16931 allows only part of some source lists (62 of the UNTDID 1001 document types, 10 of the
 * UNTDID 5305 VAT categories, 19 of the UNTDID 5189 allowance reasons) and keeps its own version
 * of the others, which differs in a few codes from the lists of the KoSIT code list repository in
 * {@link eu.snaketech.faktur4j.core.codes.CodeLists} (it has XI for Northern Ireland, for example).
 * The codes are read from {@code en16931-code-lists.properties}, which the build writes from the
 * artefacts in the pinned KoSIT configuration; CI checks that the file still matches them.
 */
final class En16931CodeLists {

    /** The resource name, also used by the browser checker to bundle the file. */
    static final String RESOURCE = "en16931-code-lists.properties";

    private static final Map<String, Set<String>> CODES = load();

    private En16931CodeLists() {
    }

    /**
     * Whether a rule allows a code.
     *
     * @param rule a code list rule, for example {@code BR-CL-01}
     * @param code the code, without surrounding white space
     * @throws IllegalArgumentException if the file has no codes for the rule
     */
    static boolean allows(String rule, String code) {
        Set<String> codes = CODES.get(rule);
        if (codes == null) {
            throw new IllegalArgumentException("No EN16931 code list for " + rule);
        }
        return codes.contains(code);
    }

    /** The codes a rule allows. */
    static Set<String> codes(String rule) {
        Set<String> codes = CODES.get(rule);
        return codes == null ? Collections.<String>emptySet() : codes;
    }

    /** Reads the lines {@code RULE = code code ...}; lines starting with # are comments. */
    private static Map<String, Set<String>> load() {
        Map<String, Set<String>> codes = new HashMap<>();
        try (InputStream in = En16931CodeLists.class.getResourceAsStream(RESOURCE)) {
            if (in == null) {
                throw new IllegalStateException(RESOURCE + " is missing from faktur4j-core");
            }
            BufferedReader reader = new BufferedReader(new InputStreamReader(in, StandardCharsets.UTF_8));
            for (String line = reader.readLine(); line != null; line = reader.readLine()) {
                int equals = line.indexOf('=');
                if (line.trim().isEmpty() || line.startsWith("#") || equals < 0) {
                    continue;
                }
                codes.put(line.substring(0, equals).trim(), Collections.unmodifiableSet(
                        new HashSet<>(Arrays.asList(line.substring(equals + 1).trim().split("\\s+")))));
            }
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
        return Collections.unmodifiableMap(codes);
    }
}
