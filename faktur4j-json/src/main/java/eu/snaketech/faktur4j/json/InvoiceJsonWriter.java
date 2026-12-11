package eu.snaketech.faktur4j.json;

import eu.snaketech.faktur4j.core.io.InvoiceFormatException;
import eu.snaketech.faktur4j.core.model.Invoice;
import java.io.IOException;
import java.io.OutputStream;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;

/**
 * Writes an invoice in the faktur4j JSON invoice format, see the
 * {@linkplain eu.snaketech.faktur4j.json package description}.
 *
 * <p>Every business term that is set is written; nothing is checked. Instances are immutable and
 * thread-safe.
 */
public final class InvoiceJsonWriter {

    private static final InvoiceJsonWriter INDENTED = new InvoiceJsonWriter(true);
    private static final InvoiceJsonWriter COMPACT = new InvoiceJsonWriter(false);

    private final boolean indent;

    private InvoiceJsonWriter(boolean indent) {
        this.indent = indent;
    }

    /**
     * Returns a writer that puts every property on its own, indented line.
     *
     * @return the shared writer
     */
    public static InvoiceJsonWriter create() {
        return INDENTED;
    }

    /**
     * Returns a writer like this one that indents the JSON or writes it on one line.
     *
     * @param indented whether to indent
     * @return the writer
     */
    public InvoiceJsonWriter indent(boolean indented) {
        return indented ? INDENTED : COMPACT;
    }

    /**
     * Returns an invoice as JSON text.
     *
     * @param invoice the invoice
     * @return the JSON document
     * @throws NullPointerException if the invoice is {@code null}
     * @throws InvoiceFormatException if a text holds a lone UTF-16 surrogate, which JSON in UTF-8
     *     cannot hold
     */
    public String toJson(Invoice invoice) {
        Map<String, Object> json = toMap(invoice);
        try {
            return Json.write(json, indent);
        } catch (IllegalArgumentException e) {
            throw new InvoiceFormatException("The invoice cannot be written as JSON: " + e.getMessage() + ".", e);
        }
    }

    /**
     * Returns an invoice as UTF-8 encoded JSON.
     *
     * @param invoice the invoice
     * @return the JSON document
     * @throws NullPointerException if the invoice is {@code null}
     * @throws InvoiceFormatException if a text holds a lone UTF-16 surrogate, which JSON in UTF-8
     *     cannot hold
     */
    public byte[] toBytes(Invoice invoice) {
        return toJson(invoice).getBytes(StandardCharsets.UTF_8);
    }

    /**
     * Writes an invoice as UTF-8 encoded JSON.
     *
     * @param invoice the invoice
     * @param out where to write; it is flushed but not closed
     * @throws NullPointerException if an argument is {@code null}
     * @throws InvoiceFormatException if a text holds a lone UTF-16 surrogate, which JSON in UTF-8
     *     cannot hold
     * @throws UncheckedIOException if the stream cannot be written
     */
    public void write(Invoice invoice, OutputStream out) {
        Objects.requireNonNull(out, "Output must not be null");
        try {
            out.write(toBytes(invoice));
            out.flush();
        } catch (IOException e) {
            throw new UncheckedIOException("Cannot write the JSON document", e);
        }
    }

    /**
     * Returns an invoice as the plain Java values that {@link Json#write} takes, to embed it in a
     * larger JSON document.
     *
     * @param invoice the invoice
     * @return a new map, starting with the format version
     * @throws NullPointerException if the invoice is {@code null}
     */
    public Map<String, Object> toMap(Invoice invoice) {
        Objects.requireNonNull(invoice, "Invoice must not be null");
        Map<String, Object> result = new LinkedHashMap<>();
        result.put(InvoiceJson.VERSION_PROPERTY, InvoiceJson.VERSION);
        result.putAll(InvoiceShapes.INVOICE.toJson(invoice));
        return result;
    }
}
