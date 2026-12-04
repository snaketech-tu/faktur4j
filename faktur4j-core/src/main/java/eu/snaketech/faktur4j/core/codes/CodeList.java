package eu.snaketech.faktur4j.core.codes;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.Reader;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

/**
 * A code list: a set of codes, each with a name, for example the UNTDID 1001 document types.
 *
 * <p>The lists that this library ships are the constants of {@link CodeLists}. They are loaded the
 * first time one of their codes is looked up. A list of your own is made with
 * {@link #of(String, String, Map)}.
 *
 * <p>Codes are compared exactly, including case. Instances are immutable and thread-safe. Two
 * lists are equal only if they are the same instance.
 */
public final class CodeList {

    /** Codes and names are limited so that a broken or hostile resource cannot exhaust memory. */
    private static final int MAX_ENTRIES = 100_000;

    private final String id;
    private final String version;
    /** The resource to load the entries from, or {@code null} once they are loaded. */
    private String resource;
    /** Code to name, in list order; {@code null} until loaded. */
    private volatile Map<String, String> entries;

    private CodeList(String id, String version, String resource, Map<String, String> entries) {
        this.id = id;
        this.version = version;
        this.resource = resource;
        this.entries = entries;
    }

    /**
     * Creates a code list from the given codes and names.
     *
     * @param id the name of the list, for example {@code "UNTDID 1001"}
     * @param version the version of the list, as its publisher numbers it
     * @param entries the names by code, in the order that {@link #codes()} returns them; the map is
     *     copied
     * @return the code list
     * @throws NullPointerException if an argument, a code or a name is {@code null}
     * @throws IllegalArgumentException if the id, the version or a code is empty, or the list has
     *     no entries or more than 100,000
     */
    public static CodeList of(String id, String version, Map<String, String> entries) {
        checkLabel(id, "id");
        checkLabel(version, "version");
        Objects.requireNonNull(entries, "Code list entries must not be null");
        if (entries.isEmpty() || entries.size() > MAX_ENTRIES) {
            throw new IllegalArgumentException("A code list needs between 1 and " + MAX_ENTRIES
                    + " entries, got " + entries.size());
        }
        Map<String, String> copy = new LinkedHashMap<>();
        for (Map.Entry<String, String> entry : entries.entrySet()) {
            String code = Objects.requireNonNull(entry.getKey(), "Code must not be null");
            String name = Objects.requireNonNull(entry.getValue(), "Name must not be null");
            if (code.isEmpty()) {
                throw new IllegalArgumentException("Code must not be empty");
            }
            copy.put(code, name);
        }
        return new CodeList(id, version, null, Collections.unmodifiableMap(copy));
    }

    /**
     * Creates a code list that loads its entries from a resource next to this class, the first time
     * they are needed. Used by the generated {@link CodeLists}.
     */
    static CodeList fromResource(String id, String version, String resource) {
        return new CodeList(id, version, resource, null);
    }

    /**
     * Returns the name of the list.
     *
     * @return the name, for example {@code "UNTDID 1001"}
     */
    public String id() {
        return id;
    }

    /**
     * Returns the version of the list, as its publisher numbers it.
     *
     * @return the version, for example {@code "5"}
     */
    public String version() {
        return version;
    }

    /**
     * Tells whether the list holds a code.
     *
     * @param code the code, for example {@code "380"}
     * @return {@code true} if the list holds exactly this code
     * @throws NullPointerException if the code is {@code null}
     */
    public boolean contains(String code) {
        Objects.requireNonNull(code, "Code must not be null");
        return entries().containsKey(code);
    }

    /**
     * Returns the name of a code.
     *
     * @param code the code, for example {@code "380"}
     * @return the name as the source list gives it, for example {@code "Commercial invoice"}, or
     *     {@code null} if the list does not hold the code
     * @throws NullPointerException if the code is {@code null}
     */
    public String nameOf(String code) {
        Objects.requireNonNull(code, "Code must not be null");
        return entries().get(code);
    }

    /**
     * Returns every code of the list.
     *
     * @return the codes, in the order of the source list; the set cannot be modified
     */
    public Set<String> codes() {
        return entries().keySet();
    }

    /**
     * Returns the number of codes in the list.
     *
     * @return the number of codes, at least 1
     */
    public int size() {
        return entries().size();
    }

    /**
     * Returns the name and version of the list.
     *
     * @return for example {@code "UNTDID 1001 (version 5)"}
     */
    @Override
    public String toString() {
        return id + " (version " + version + ")";
    }

    private Map<String, String> entries() {
        Map<String, String> loaded = entries;
        if (loaded == null) {
            synchronized (this) {
                loaded = entries;
                if (loaded == null) {
                    loaded = load(resource);
                    entries = loaded;
                    resource = null;
                }
            }
        }
        return loaded;
    }

    private Map<String, String> load(String name) {
        InputStream in = CodeList.class.getResourceAsStream(name);
        if (in == null) {
            throw new IllegalStateException("Code list resource not found: " + name);
        }
        try (Reader reader = new InputStreamReader(in, StandardCharsets.UTF_8)) {
            return parse(reader, name);
        } catch (IOException e) {
            throw new UncheckedIOException("Cannot read code list resource " + name, e);
        }
    }

    /** Reads {@code code<TAB>name} lines. Visible for tests. */
    static Map<String, String> parse(Reader source, String name) throws IOException {
        Map<String, String> result = new LinkedHashMap<>();
        BufferedReader reader = new BufferedReader(source);
        int lineNumber = 0;
        for (String line = reader.readLine(); line != null; line = reader.readLine()) {
            lineNumber++;
            int tab = line.indexOf('\t');
            if (tab <= 0 || result.size() >= MAX_ENTRIES) {
                throw new IllegalStateException("Broken code list resource " + name + " at line " + lineNumber);
            }
            if (result.put(line.substring(0, tab), line.substring(tab + 1)) != null) {
                throw new IllegalStateException("Duplicate code in " + name + " at line " + lineNumber);
            }
        }
        if (result.isEmpty()) {
            throw new IllegalStateException("Empty code list resource " + name);
        }
        return Collections.unmodifiableMap(result);
    }

    private static void checkLabel(String value, String what) {
        Objects.requireNonNull(value, "Code list " + what + " must not be null");
        if (value.isEmpty()) {
            throw new IllegalArgumentException("Code list " + what + " must not be empty");
        }
    }
}
