package eu.snaketech.faktur4j.json;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import eu.snaketech.faktur4j.core.io.InvoiceFormatException;
import eu.snaketech.faktur4j.core.samples.SampleInvoices;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.PrintStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.regex.Pattern;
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
        assertThat(violation(invoice, schema, schema, "$")).isNull();
    }

    @Test
    void namesTheBusinessTermOfEveryProperty() {
        Map<?, ?> properties = (Map<?, ?>) InvoiceJsonSchema.toMap().get("properties");
        Map<?, ?> definitions = (Map<?, ?>) InvoiceJsonSchema.toMap().get("$defs");

        assertThat(((Map<?, ?>) properties.get("number")).get("description")).isEqualTo("BT-1: Invoice number");
        assertThat(((Map<?, ?>) properties.get("seller")).get("anyOf")).isEqualTo(Arrays.asList(
                Collections.singletonMap("$ref", "#/$defs/Seller"), Collections.singletonMap("type", "null")));
        assertThat(((Map<?, ?>) properties.get("lines")).get("type")).isEqualTo(Arrays.asList("array", "null"));
        assertThat(definitions.keySet()).extracting(Object::toString).contains("Seller", "InvoiceLine",
                "PostalAddress", "Identifier", "ItemAttribute", "Attachment").isSorted();
        Map<?, ?> vat = (Map<?, ?>) definitions.get("LineVatInformation");
        assertThat(vat.get("required")).isEqualTo(Collections.singletonList("category"));
        assertThat(vat.get("additionalProperties")).isEqualTo(false);
        assertThat(((Map<?, ?>) ((Map<?, ?>) vat.get("properties")).get("category")).get("type")).isEqualTo("string");
    }

    /**
     * The schema and the reader agree on every document: what one takes the other takes too. The
     * cases are those where they could differ, such as {@code null}, the version and decimal strings.
     */
    @Test
    void acceptsTheSameDocumentsAsTheReader() {
        String[] accepted = {
            "{}",
            "{\"$schema\":\"../docs/invoice.schema.json\",\"formatVersion\":\"1.2\"}",
            "{\"$schema\":null,\"formatVersion\":null}",
            "{\"formatVersion\":\"1\"}",
            "{\"formatVersion\":\"1.9999\"}",
            "{\"number\":null,\"issueDate\":null,\"currency\":null,\"vatPointDateCode\":null,\"notes\":null}",
            "{\"seller\":null,\"buyer\":{\"name\":null,\"postalAddress\":null,\"identifier\":null}}",
            "{\"vatPointDateCode\":\"35\",\"issueDate\":\"2026-12-04\"}",
            "{\"lines\":[{\"quantity\":null,\"subtype\":null,\"price\":{\"netPrice\":null}}]}",
            "{\"lines\":[{\"subtype\":\"GROUP\",\"vat\":{\"category\":\"S\",\"rate\":null}}]}",
            "{\"lines\":[{\"quantity\":2},{\"quantity\":1.5e1},{\"quantity\":\"2.50\"},{\"quantity\":\"+1\"},"
                + "{\"quantity\":\"1.\"},{\"quantity\":\".5\"},{\"quantity\":\" 7 \"},{\"quantity\":\"-0\"}]}",
            "{\"invoicedObjectIdentifier\":{\"value\":\"1\",\"schemeId\":null}}",
            "{\"additionalDocuments\":[{\"reference\":\"A\",\"attachment\":null}]}",
        };
        String[] refused = {
            "{\"$schema\":5}",
            "{\"formatVersion\":1.2}",
            "{\"formatVersion\":\"2.0\"}",
            "{\"formatVersion\":\"01.2\"}",
            "{\"formatVersion\":\"1.12345\"}",
            "{\"formatVersion\":\"1.\"}",
            "{\"number\":1}",
            "{\"vatPointDateCode\":\"5\"}",
            "{\"vatPointDateCode\":35}",
            "{\"issueDate\":\"+10000-01-01\"}",
            "{\"seller\":\"S\"}",
            "{\"notes\":[null]}",
            "{\"notes\":{}}",
            "{\"lines\":[{\"vat\":{\"category\":null}}]}",
            "{\"lines\":[{\"vat\":{\"rate\":19}}]}",
            "{\"lines\":[{\"subtype\":\" DETAIL\"}]}",
            "{\"lines\":[{\"subtype\":\"detail\"}]}",
            "{\"lines\":[{\"quantity\":true}]}",
            "{\"lines\":[{\"quantity\":\"1e5\"}]}",
            "{\"lines\":[{\"quantity\":\"1,5\"}]}",
            "{\"lines\":[{\"quantity\":\"\"}]}",
            "{\"lines\":[{\"quantity\":\".\"}]}",
            "{\"lines\":[{\"quantity\":\"\u0661\"}]}",
            "{\"invoicedObjectIdentifier\":{\"schemeId\":\"0088\"}}",
            "{\"invoicedObjectIdentifier\":{\"value\":null}}",
            "{\"nummer\":\"1\"}",
            "{\"seller\":{\"town\":\"x\"}}",
        };
        Map<String, Object> schema = InvoiceJsonSchema.toMap();
        for (String json : accepted) {
            assertThat(violation(Json.parse(json), schema, schema, "$")).as(json).isNull();
            assertThat(InvoiceJsonReader.create().read(json)).as(json).isNotNull();
        }
        for (String json : refused) {
            assertThat(violation(Json.parse(json), schema, schema, "$")).as(json).isNotNull();
            assertThatThrownBy(() -> InvoiceJsonReader.create().read(json)).as(json)
                    .isInstanceOf(InvoiceFormatException.class);
        }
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

    /**
     * A small validator for the keywords that the schema uses: {@code $ref}, {@code anyOf},
     * {@code type}, {@code enum}, {@code pattern}, {@code properties}, {@code required},
     * {@code additionalProperties} and {@code items}. It also checks that every property has a
     * description.
     *
     * @return what is wrong, or {@code null} if the value follows the schema
     */
    private static String violation(Object value, Map<?, ?> schema, Map<?, ?> root, String path) {
        if (schema.containsKey("$ref")) {
            String name = schema.get("$ref").toString().substring("#/$defs/".length());
            Map<?, ?> resolved = (Map<?, ?>) ((Map<?, ?>) root.get("$defs")).get(name);
            assertThat(resolved).as(path + " refers to " + name).isNotNull();
            return violation(value, resolved, root, path);
        }
        if (schema.containsKey("anyOf")) {
            for (Object option : (List<?>) schema.get("anyOf")) {
                if (violation(value, (Map<?, ?>) option, root, path) == null) {
                    return null;
                }
            }
            return path + " matches none of anyOf";
        }
        Object type = schema.get("type");
        List<?> types = type instanceof List ? (List<?>) type : Collections.singletonList(type);
        if (!types.contains(typeOf(value))) {
            return path + " is " + typeOf(value) + ", not " + type;
        }
        if (schema.containsKey("enum") && !((List<?>) schema.get("enum")).contains(value)) {
            return path + " is not in the enum";
        }
        if (value instanceof String && schema.containsKey("pattern")
                && !Pattern.compile(schema.get("pattern").toString()).matcher((String) value).find()) {
            return path + " does not match " + schema.get("pattern");
        }
        if (value instanceof Map) {
            Map<?, ?> properties = (Map<?, ?>) schema.get("properties");
            Object required = schema.get("required");
            if (required != null) {
                for (Object name : (List<?>) required) {
                    if (!((Map<?, ?>) value).containsKey(name)) {
                        return path + " lacks " + name;
                    }
                }
            }
            for (Map.Entry<?, ?> member : ((Map<?, ?>) value).entrySet()) {
                Map<?, ?> memberSchema = (Map<?, ?>) properties.get(member.getKey());
                if (memberSchema == null) {
                    assertThat(schema.get("additionalProperties")).as(path).isEqualTo(false);
                    return path + "." + member.getKey() + " is not in the schema";
                }
                assertThat(memberSchema.get("description")).as(path + "." + member.getKey()).isNotNull();
                String violation = violation(member.getValue(), memberSchema, root, path + "." + member.getKey());
                if (violation != null) {
                    return violation;
                }
            }
        } else if (value instanceof List) {
            for (Object entry : (List<?>) value) {
                String violation = violation(entry, (Map<?, ?>) schema.get("items"), root, path + "[]");
                if (violation != null) {
                    return violation;
                }
            }
        }
        return null;
    }

    private static String typeOf(Object value) {
        if (value == null) {
            return "null";
        }
        if (value instanceof Map) {
            return "object";
        }
        if (value instanceof List) {
            return "array";
        }
        if (value instanceof String) {
            return "string";
        }
        return value instanceof Boolean ? "boolean" : "number";
    }
}
