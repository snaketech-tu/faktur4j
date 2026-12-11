package eu.snaketech.faktur4j.json;

import eu.snaketech.faktur4j.core.io.InvoiceFormatException;
import eu.snaketech.faktur4j.core.model.Invoice;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;

/**
 * Reads an invoice in the faktur4j JSON invoice format, see the
 * {@linkplain eu.snaketech.faktur4j.json package description}.
 *
 * <p>The reader is strict about the form: a property that the format does not know, a value of the
 * wrong type or a number that is not an amount stops the reading with a message that names the
 * place, such as {@code $.lines[0].quantity}. That finds typing mistakes that would otherwise drop
 * data silently. It is not strict about the content: missing terms and broken business rules are
 * left to {@link eu.snaketech.faktur4j.core.rules.BusinessRules}.
 *
 * <p>Instances are immutable and thread-safe.
 */
public final class InvoiceJsonReader {

    private static final InvoiceJsonReader STRICT = new InvoiceJsonReader(false);
    private static final InvoiceJsonReader TOLERANT = new InvoiceJsonReader(true);
    private static final String ROOT = "$";
    private static final String SCHEMA_PROPERTY = "$schema";

    /** The versions that this reader reads, as a regular expression; the schema uses it too. */
    static final String VERSION_PATTERN = InvoiceJson.MAJOR_VERSION + "(\\.[0-9]{1,4})?";

    private final boolean ignoreUnknown;

    private InvoiceJsonReader(boolean ignoreUnknown) {
        this.ignoreUnknown = ignoreUnknown;
    }

    /**
     * Returns a reader that refuses properties that the format does not know.
     *
     * @return the shared reader
     */
    public static InvoiceJsonReader create() {
        return STRICT;
    }

    /**
     * Returns a reader like this one that ignores properties that the format does not know, or
     * refuses them. Ignoring them lets an application keep its own data in the same document.
     *
     * @param ignore whether to ignore unknown properties
     * @return the reader
     */
    public InvoiceJsonReader ignoreUnknownProperties(boolean ignore) {
        return ignore ? TOLERANT : STRICT;
    }

    /**
     * Reads an invoice from JSON text.
     *
     * @param json the JSON document
     * @return the invoice
     * @throws NullPointerException if the text is {@code null}
     * @throws InvoiceFormatException if the text is not valid JSON, is of another major format
     *     version or does not follow the format
     */
    public Invoice read(String json) {
        return fromValue(Json.parse(json));
    }

    /**
     * Reads an invoice from UTF-8 encoded JSON.
     *
     * @param json the JSON document
     * @return the invoice
     * @throws NullPointerException if the document is {@code null}
     * @throws InvoiceFormatException if the document is not UTF-8, not valid JSON, of another major
     *     format version or does not follow the format
     */
    public Invoice read(byte[] json) {
        return fromValue(Json.parse(json));
    }

    /**
     * Reads an invoice from a stream of UTF-8 encoded JSON.
     *
     * @param in the JSON document; it is read to its end but not closed
     * @return the invoice
     * @throws NullPointerException if the stream is {@code null}
     * @throws InvoiceFormatException if the document is not UTF-8, not valid JSON, of another major
     *     format version or does not follow the format
     * @throws UncheckedIOException if the stream cannot be read
     */
    public Invoice read(InputStream in) {
        Objects.requireNonNull(in, "Input must not be null");
        ByteArrayOutputStream buffer = new ByteArrayOutputStream();
        byte[] chunk = new byte[8192];
        try {
            for (int n = in.read(chunk); n >= 0; n = in.read(chunk)) {
                buffer.write(chunk, 0, n);
            }
        } catch (IOException e) {
            throw new UncheckedIOException("Cannot read the JSON document", e);
        }
        return read(buffer.toByteArray());
    }

    /**
     * Makes an invoice from a JSON value that is already parsed, for an invoice that is part of a
     * larger JSON document.
     *
     * @param value the value as {@link Json#parse} returns it; it must be a JSON object
     * @return the invoice
     * @throws InvoiceFormatException if the value is of another major format version or does not
     *     follow the format
     */
    public Invoice fromValue(Object value) {
        if (!(value instanceof Map)) {
            throw new InvoiceFormatException(ROOT + ": expected an invoice object, got " + Shape.describe(value)
                    + ".");
        }
        Map<Object, Object> invoice = new LinkedHashMap<>((Map<?, ?>) value);
        checkVersion(invoice.remove(InvoiceJson.VERSION_PROPERTY));
        // Editors add this property to offer completion from the schema.
        Object schema = invoice.remove(SCHEMA_PROPERTY);
        if (schema != null && !(schema instanceof String)) {
            throw new InvoiceFormatException(ROOT + "." + SCHEMA_PROPERTY + ": expected a string, got "
                    + Shape.describe(schema) + ".");
        }
        return InvoiceShapes.INVOICE.fromJson(invoice, ROOT, ignoreUnknown);
    }

    private static void checkVersion(Object version) {
        if (version == null) {
            return;
        }
        String path = ROOT + "." + InvoiceJson.VERSION_PROPERTY;
        if (!(version instanceof String) || !((String) version).matches("[0-9]{1,4}(\\.[0-9]{1,4})?")) {
            throw new InvoiceFormatException(path + ": expected a version such as \"" + InvoiceJson.VERSION + "\".");
        }
        String text = (String) version;
        if (!text.matches(VERSION_PATTERN)) {
            throw new InvoiceFormatException(path + ": this library reads version " + InvoiceJson.MAJOR_VERSION
                    + " of the format, the document is of version " + text + ".");
        }
    }
}
