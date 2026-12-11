package eu.snaketech.faktur4j.json;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Paths;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.TreeMap;

/**
 * The JSON Schema (draft 2020-12) of the faktur4j JSON invoice format.
 *
 * <p>The schema is derived from the same descriptions as the reader and the writer, so it always
 * matches them. The description of every property starts with its business term, for example
 * {@code "BT-1: Invoice number"}. The repository holds a copy in {@code docs/invoice.schema.json}.
 */
public final class InvoiceJsonSchema {

    private InvoiceJsonSchema() {
    }

    /**
     * Writes the schema to a file, or prints it when no file is given. The build uses this to keep
     * the copy in the repository up to date.
     *
     * @param args optionally the path of the file to write
     * @throws IOException if the file cannot be written
     */
    public static void main(String[] args) throws IOException {
        byte[] schema = toJson().getBytes(StandardCharsets.UTF_8);
        if (args.length == 0) {
            System.out.write(schema);
            System.out.flush();
        } else {
            Files.write(Paths.get(args[0]), schema);
        }
    }

    /**
     * Returns the schema as indented JSON text.
     *
     * @return the JSON Schema document
     */
    public static String toJson() {
        return Json.write(toMap(), true);
    }

    /**
     * Returns the schema as the plain Java values that {@link Json#write} takes.
     *
     * @return a new map
     */
    public static Map<String, Object> toMap() {
        Map<String, Shape<?>> referenced = new TreeMap<>();
        Map<String, Object> invoice = InvoiceShapes.INVOICE.schema(referenced);

        Map<String, Object> schema = new LinkedHashMap<>();
        schema.put("$schema", "https://json-schema.org/draft/2020-12/schema");
        schema.put("$id", InvoiceJson.SCHEMA_ID);
        schema.put("title", "faktur4j invoice, format version " + InvoiceJson.VERSION);
        schema.put("type", "object");
        schema.put("description", "An EN16931 invoice. Each property stands for the business term (BT) or "
                + "business group (BG) named in its description. Decimal values may be given as numbers or as "
                + "strings.");

        Map<String, Object> version = new LinkedHashMap<>();
        version.put("description", "The version of this format that the document follows.");
        version.put("type", Arrays.asList("string", "null"));
        version.put("pattern", "^" + InvoiceJsonReader.VERSION_PATTERN + "$");
        Map<String, Object> schemaReference = new LinkedHashMap<>();
        schemaReference.put("description", "The schema, for editors.");
        schemaReference.put("type", Arrays.asList("string", "null"));
        Map<String, Object> properties = new LinkedHashMap<>();
        properties.put("$schema", schemaReference);
        properties.put(InvoiceJson.VERSION_PROPERTY, version);
        @SuppressWarnings("unchecked")
        Map<String, Object> invoiceProperties = (Map<String, Object>) invoice.get("properties");
        properties.putAll(invoiceProperties);
        schema.put("properties", properties);
        schema.put("additionalProperties", Boolean.FALSE);

        Map<String, Object> definitions = new LinkedHashMap<>();
        for (Shape<?> shape : referenced.values()) {
            definitions.put(shape.name(), shape.schema(new TreeMap<String, Shape<?>>()));
        }
        schema.put("$defs", definitions);
        return schema;
    }
}
