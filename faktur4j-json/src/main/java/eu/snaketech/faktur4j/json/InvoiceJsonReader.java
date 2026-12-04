package eu.snaketech.faktur4j.json;

import eu.snaketech.faktur4j.core.io.InvoiceFormatException;
import eu.snaketech.faktur4j.core.model.Invoice;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.nio.ByteBuffer;
import java.nio.charset.CharacterCodingException;
import java.nio.charset.CodingErrorAction;
import java.nio.charset.StandardCharsets;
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
        Objects.requireNonNull(json, "JSON must not be null");
        return read(decode(json));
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
        invoice.remove("$schema");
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
        int dot = text.indexOf('.');
        int major = Integer.parseInt(dot < 0 ? text : text.substring(0, dot));
        if (major != InvoiceJson.MAJOR_VERSION) {
            throw new InvoiceFormatException(path + ": this library reads version " + InvoiceJson.MAJOR_VERSION
                    + " of the format, the document is of version " + text + ".");
        }
    }

    private static String decode(byte[] json) {
        int start = json.length >= 3 && json[0] == (byte) 0xEF && json[1] == (byte) 0xBB && json[2] == (byte) 0xBF
                ? 3 : 0;
        try {
            return StandardCharsets.UTF_8.newDecoder()
                    .onMalformedInput(CodingErrorAction.REPORT)
                    .onUnmappableCharacter(CodingErrorAction.REPORT)
                    .decode(ByteBuffer.wrap(json, start, json.length - start))
                    .toString();
        } catch (CharacterCodingException e) {
            throw new InvoiceFormatException("The JSON document is not valid UTF-8.", e);
        }
    }
}
