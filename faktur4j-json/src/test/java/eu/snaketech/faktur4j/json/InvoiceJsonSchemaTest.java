package eu.snaketech.faktur4j.json;

import static org.assertj.core.api.Assertions.assertThat;

import eu.snaketech.faktur4j.core.samples.SampleInvoices;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.PrintStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class InvoiceJsonSchemaTest {

    @Test
    void theCopyInTheRepositoryIsUpToDate() throws IOException {
        String copy = new String(Files.readAllBytes(Paths.get("../docs/invoice.schema.json")), StandardCharsets.UTF_8);

        assertThat(copy).as("Run ./gradlew :faktur4j-json:updateSchema").isEqualTo(InvoiceJsonSchema.toJson());
    }

    @Test
    void describesTheDocumentThatTheWriterWrites() {
        Map<String, Object> schema = InvoiceJsonSchema.toMap();
        Map<String, Object> invoice = InvoiceJsonWriter.create().toMap(SampleInvoices.everything());

        assertThat(schema.get("$schema")).isEqualTo("https://json-schema.org/draft/2020-12/schema");
        assertThat(schema.get("$id")).isEqualTo(InvoiceJson.SCHEMA_ID);
        assertFollows(invoice, schema, schema, "$");
    }

    @Test
    void namesTheBusinessTermOfEveryProperty() {
        Map<?, ?> properties = (Map<?, ?>) InvoiceJsonSchema.toMap().get("properties");
        Map<?, ?> definitions = (Map<?, ?>) InvoiceJsonSchema.toMap().get("$defs");

        assertThat(((Map<?, ?>) properties.get("number")).get("description")).isEqualTo("BT-1: Invoice number");
        assertThat(((Map<?, ?>) properties.get("seller")).get("$ref")).isEqualTo("#/$defs/Seller");
        assertThat(((Map<?, ?>) properties.get("lines")).get("type")).isEqualTo("array");
        assertThat(definitions.keySet()).extracting(Object::toString).contains("Seller", "InvoiceLine",
                "PostalAddress", "Identifier", "ItemAttribute", "Attachment").isSorted();
        Map<?, ?> vat = (Map<?, ?>) definitions.get("LineVatInformation");
        assertThat(vat.get("required")).isEqualTo(java.util.Collections.singletonList("category"));
        assertThat(vat.get("additionalProperties")).isEqualTo(false);
    }

    @Test
    void mainPrintsOrWritesTheSchema(@TempDir Path directory) throws IOException {
        Path file = directory.resolve("schema.json");
        PrintStream original = System.out;
        ByteArrayOutputStream printed = new ByteArrayOutputStream();
        try {
            System.setOut(new PrintStream(printed, true, "UTF-8"));
            InvoiceJsonSchema.main(new String[0]);
        } finally {
            System.setOut(original);
        }
        InvoiceJsonSchema.main(new String[] {file.toString()});

        assertThat(new String(printed.toByteArray(), StandardCharsets.UTF_8)).isEqualTo(InvoiceJsonSchema.toJson());
        assertThat(Files.readAllBytes(file)).isEqualTo(printed.toByteArray());
    }

    /** A small check of the schema keywords that the format uses: type, properties, items and $ref. */
    private static void assertFollows(Object value, Map<?, ?> schema, Map<?, ?> root, String path) {
        Map<?, ?> resolved = schema;
        if (schema.containsKey("$ref")) {
            String name = schema.get("$ref").toString().substring("#/$defs/".length());
            resolved = (Map<?, ?>) ((Map<?, ?>) root.get("$defs")).get(name);
            assertThat(resolved).as(path + " refers to " + name).isNotNull();
        }
        Object type = resolved.get("type");
        if (value instanceof Map) {
            assertThat(type).as(path).isEqualTo("object");
            Map<?, ?> properties = (Map<?, ?>) resolved.get("properties");
            for (Map.Entry<?, ?> member : ((Map<?, ?>) value).entrySet()) {
                Object memberSchema = properties.get(member.getKey());
                assertThat(memberSchema).as(path + "." + member.getKey() + " is in the schema").isNotNull();
                assertThat(((Map<?, ?>) memberSchema).get("description")).as(path + "." + member.getKey())
                        .isNotNull();
                assertFollows(member.getValue(), (Map<?, ?>) memberSchema, root, path + "." + member.getKey());
            }
        } else if (value instanceof List) {
            assertThat(type).as(path).isEqualTo("array");
            for (Object entry : (List<?>) value) {
                assertFollows(entry, (Map<?, ?>) resolved.get("items"), root, path + "[]");
            }
        } else if (value instanceof String) {
            assertThat(type).as(path).isEqualTo("string");
        } else {
            assertThat(type).as(path).isEqualTo(java.util.Arrays.asList("number", "string"));
        }
    }
}
