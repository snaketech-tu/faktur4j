package eu.snaketech.faktur4j.json;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import eu.snaketech.faktur4j.core.io.InvoiceFormatException;
import eu.snaketech.faktur4j.core.model.Invoice;
import eu.snaketech.faktur4j.core.model.VatPointDateCode;
import eu.snaketech.faktur4j.core.rules.BusinessRules;
import eu.snaketech.faktur4j.core.rules.ValidationResult;
import eu.snaketech.faktur4j.core.samples.SampleInvoices;
import eu.snaketech.faktur4j.core.types.Amount;
import eu.snaketech.faktur4j.core.types.Quantity;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.io.UncheckedIOException;
import java.math.BigDecimal;
import java.math.BigInteger;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Paths;
import java.time.LocalDate;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.Test;

class InvoiceJsonTest {

    private static final InvoiceJsonReader READER = InvoiceJsonReader.create();
    private static final InvoiceJsonWriter WRITER = InvoiceJsonWriter.create();

    private static void assertRefused(String json, String message) {
        assertThatThrownBy(() -> READER.read(json)).as(json).isInstanceOf(InvoiceFormatException.class)
                .hasMessage(message);
    }

    @Test
    void everyBusinessTermSurvivesWritingAndReading() {
        Invoice invoice = SampleInvoices.everything();

        assertThat(READER.read(WRITER.toJson(invoice))).isEqualTo(invoice);
        assertThat(READER.read(WRITER.indent(false).toBytes(invoice))).isEqualTo(invoice);
        for (Map.Entry<String, Invoice> sample : SampleInvoices.valid().entrySet()) {
            assertThat(READER.read(WRITER.toJson(sample.getValue()))).as(sample.getKey()).isEqualTo(sample.getValue());
        }
        assertThat(READER.read("{}")).isEqualTo(Invoice.builder().build());
        Invoice extended = SampleInvoices.extendedSubLines();
        assertThat(READER.read(WRITER.toJson(extended))).isEqualTo(extended);
    }

    @Test
    void writesTheVersionFirstAndLeavesOutWhatIsNotSet() {
        Invoice invoice = Invoice.builder().number("1").issueDate(LocalDate.of(2026, 12, 4)).build();
        ByteArrayOutputStream out = new ByteArrayOutputStream();

        WRITER.write(invoice, out);

        assertThat(WRITER.indent(false).toJson(invoice))
                .isEqualTo("{\"formatVersion\":\"1.2\",\"number\":\"1\",\"issueDate\":\"2026-12-04\"}");
        assertThat(new String(out.toByteArray(), StandardCharsets.UTF_8)).isEqualTo(WRITER.toJson(invoice))
                .isEqualTo("{\n  \"formatVersion\": \"1.2\",\n  \"number\": \"1\",\n  \"issueDate\": \"2026-12-04\"\n}\n");
        assertThat(WRITER.indent(false).indent(true)).isSameAs(WRITER);
        assertThat(WRITER.toMap(invoice)).containsOnlyKeys("formatVersion", "number", "issueDate");
    }

    @Test
    void writesDecimalsAsNumbersAndReadsNumbersAndStrings() {
        String json = WRITER.indent(false).toJson(SampleInvoices.standard());

        assertThat(json).contains("\"quantity\":2,").contains("\"netPrice\":50}").contains("\"rate\":19")
                .contains("\"totalWithVat\":119.00");
        Invoice read = READER.read("{\"lines\":[{\"quantity\":\"2.50\",\"netAmount\":1e2},{\"netAmount\":\"7\"}]}");
        assertThat(read.lines().get(0).quantity()).isEqualTo(Quantity.of("2.5"));
        assertThat(read.lines().get(0).netAmount()).isEqualTo(Amount.of("100"));
        assertThat(read.lines().get(1).netAmount()).isEqualTo(Amount.of("7.00"));
    }

    @Test
    void aNumberWithAHugeExponentIsRefusedWithoutBeingExpanded() {
        // The JSON reader refuses an exponent beyond 1000; the format one beyond 100.
        assertThatThrownBy(() -> READER.read("{\"lines\":[{\"quantity\":1e999999999}]}"))
                .isInstanceOf(InvoiceFormatException.class)
                .hasMessage("Invalid JSON at line 1, column 34: A number has an exponent beyond 1000.");
        assertThatThrownBy(() -> READER.read("{\"lines\":[{\"netAmount\":1e-999999999}]}"))
                .isInstanceOf(InvoiceFormatException.class)
                .hasMessageContaining("exponent beyond 1000");
        assertThatThrownBy(() -> READER.read("{\"lines\":[{\"quantity\":1e101}]}"))
                .isInstanceOf(InvoiceFormatException.class)
                .hasMessage("$.lines[0].quantity: the number 1E+101 is out of range.");
        assertThatThrownBy(() -> READER.read("{\"lines\":[{\"netAmount\":1e-101}]}"))
                .isInstanceOf(InvoiceFormatException.class)
                .hasMessage("$.lines[0].netAmount: the number 1E-101 is out of range.");
    }

    @Test
    void readsTheNumberClassesOfTheJdkFromAValueThatTheCallerMade() {
        Object[] numbers = {2, 2L, (short) 2, (byte) 2, BigInteger.valueOf(2), 2.0d, 2.0f, new BigDecimal("2")};
        for (Object number : numbers) {
            Map<String, Object> line = new LinkedHashMap<>();
            line.put("quantity", number);
            Invoice invoice = READER.fromValue(Collections.singletonMap("lines", Collections.singletonList(line)));
            assertThat(invoice.lines().get(0).quantity()).as(number.getClass().getName()).isEqualTo(Quantity.of("2"));
        }
        Map<String, Object> price = new LinkedHashMap<>();
        price.put("netPrice", 0.1d);
        Invoice tenth = READER.fromValue(Collections.singletonMap("lines",
                Collections.singletonList(Collections.singletonMap("price", price))));
        assertThat(tenth.lines().get(0).price().netPrice().toPlainString()).isEqualTo("0.1");

        for (Object invalid : new Object[] {Double.NaN, Float.POSITIVE_INFINITY}) {
            assertThatThrownBy(() -> READER.fromValue(Collections.singletonMap("lines",
                    Collections.singletonList(Collections.singletonMap("quantity", invalid)))))
                    .isInstanceOf(InvoiceFormatException.class)
                    .hasMessage("$.lines[0].quantity: the number " + invalid + " is out of range.");
        }
        assertThatThrownBy(() -> READER.fromValue(Collections.singletonMap("lines",
                Collections.singletonList(Collections.singletonMap("quantity", new AtomicInteger(2))))))
                .hasMessage("$.lines[0].quantity: expected a number, got a value of "
                        + "java.util.concurrent.atomic.AtomicInteger.");
        assertThatThrownBy(() -> READER.fromValue(Collections.singletonMap("number", LocalDate.of(2026, 1, 1))))
                .hasMessage("$.number: expected a string, got a value of java.time.LocalDate.");
    }

    @Test
    void refusesWhatTheSchemaDoesNotAllow() {
        assertRefused("{\"$schema\":5}", "$.$schema: expected a string, got a number.");
        assertRefused("{\"formatVersion\":\"01.2\"}", "$.formatVersion: this library reads version 1 of the "
                + "format, the document is of version 01.2.");
        assertRefused("{\"formatVersion\":\"1.12345\"}", "$.formatVersion: expected a version such as \"1.2\".");
        assertRefused("{\"issueDate\":\"+10000-01-01\"}",
                "$.issueDate: '+10000-01-01' is not a date of the form YYYY-MM-DD.");
        assertRefused("{\"issueDate\":\"-2026-01-01\"}",
                "$.issueDate: '-2026-01-01' is not a date of the form YYYY-MM-DD.");
        assertRefused("{\"lines\":[{\"subtype\":\" DETAIL\"}]}",
                "$.lines[0].subtype: unknown line subtype ' DETAIL', expected DETAIL, GROUP or INFORMATION.");
        Invoice read = READER.read("{\"$schema\":null,\"issueDate\":\"2026-02-28\",\"lines\":[{\"subtype\":\"DETAIL\"}]}");
        assertThat(read.issueDate()).isEqualTo(LocalDate.of(2026, 2, 28));
    }

    @Test
    void refusesToWriteALoneSurrogate() {
        Invoice invoice = Invoice.builder().number("A\ud800").build();

        assertThatThrownBy(() -> WRITER.toJson(invoice)).isInstanceOf(InvoiceFormatException.class)
                .hasMessage("The invoice cannot be written as JSON: JSON in UTF-8 cannot hold the lone surrogate "
                        + "U+D800 in a string.");
        assertThat(READER.read(WRITER.toBytes(Invoice.builder().number("\ud83d\ude00").build())).number())
                .isEqualTo("\ud83d\ude00");
    }

    @Test
    void readsFromStreamsBytesAndParsedValues() {
        Invoice invoice = SampleInvoices.mixedRates();
        byte[] json = WRITER.toBytes(invoice);
        byte[] withBom = new byte[json.length + 3];
        withBom[0] = (byte) 0xEF;
        withBom[1] = (byte) 0xBB;
        withBom[2] = (byte) 0xBF;
        System.arraycopy(json, 0, withBom, 3, json.length);

        assertThat(READER.read(new ByteArrayInputStream(json))).isEqualTo(invoice);
        assertThat(READER.read(withBom)).isEqualTo(invoice);
        assertThat(READER.fromValue(Json.parse(new String(json, StandardCharsets.UTF_8)))).isEqualTo(invoice);
        assertThat(READER.fromValue(WRITER.toMap(invoice))).isEqualTo(invoice);
    }

    @Test
    void acceptsEveryMinorVersionOfItsMajorVersion() {
        assertThat(READER.read("{\"formatVersion\":\"1.0\",\"number\":\"1\"}").number()).isEqualTo("1");
        assertThat(READER.read("{\"formatVersion\":\"1.7\"}")).isNotNull();
        assertThat(READER.read("{\"formatVersion\":\"1\"}")).isNotNull();
        assertThat(READER.read("{\"formatVersion\":null,\"$schema\":\"x\"}")).isNotNull();
        assertRefused("{\"formatVersion\":\"2.0\"}", "$.formatVersion: this library reads version 1 of the format, "
                + "the document is of version 2.0.");
        assertRefused("{\"formatVersion\":1}", "$.formatVersion: expected a version such as \"1.2\".");
        assertRefused("{\"formatVersion\":\"one\"}", "$.formatVersion: expected a version such as \"1.2\".");
    }

    @Test
    void namesThePlaceOfWhatItCannotRead() {
        assertRefused("[]", "$: expected an invoice object, got an array.");
        assertRefused("{\"nummer\":\"1\"}", "$: unknown property \"nummer\".");
        assertRefused("{\"Number\":\"1\"}", "$: unknown property \"Number\", did you mean \"number\".");
        assertRefused("{\"seller\":{\"postalAddress\":{\"town\":\"x\"}}}",
                "$.seller.postalAddress: unknown property \"town\".");
        assertRefused("{\"number\":1}", "$.number: expected a string, got a number.");
        assertRefused("{\"issueDate\":\"04.12.2026\"}",
                "$.issueDate: '04.12.2026' is not a date of the form YYYY-MM-DD.");
        assertRefused("{\"issueDate\":true}", "$.issueDate: expected a string, got a boolean.");
        assertRefused("{\"seller\":\"Seller GmbH\"}", "$.seller: expected an object, got a string.");
        assertRefused("{\"lines\":{}}", "$.lines: expected an array, got an object.");
        assertRefused("{\"lines\":[1]}", "$.lines[0]: expected an object, got a number.");
        assertRefused("{\"lines\":[{},{\"quantity\":true}]}", "$.lines[1].quantity: expected a number, got a boolean.");
        assertRefused("{\"lines\":[{\"vat\":{\"rate\":19}}]}", "$.lines[0].vat: the property \"category\" is required.");
        assertRefused("{\"notes\":[{\"subjectCode\":\"AAI\"}]}", "$.notes[0]: the property \"text\" is required.");
        assertRefused("{\"lines\":[{\"subtype\":\"TOTAL\"}]}",
                "$.lines[0].subtype: unknown line subtype 'TOTAL', expected DETAIL, GROUP or INFORMATION.");
        assertRefused("{\"logisticsServiceCharges\":[{\"description\":\"Freight\",\"vatCategory\":\"S\"}]}",
                "$.logisticsServiceCharges[0]: the property \"amount\" is required.");
        assertRefused("{\"vatPointDateCode\":\"5\"}", "$.vatPointDateCode: '5' is not one of the codes 3, 35 and 432.");
        assertRefused("{\"additionalDocuments\":[{\"attachment\":{\"content\":\"A\"}}]}",
                "$.additionalDocuments[0].attachment.content: the value is not valid Base64.");
        assertThatThrownBy(() -> READER.read("{\"totals\":{\"totalVat\":\"12,50\"}}"))
                .isInstanceOf(InvoiceFormatException.class).hasMessageStartingWith("$.totals.totalVat: ");
        assertThatThrownBy(() -> READER.read("{\"currency\":\"Euro\"}"))
                .isInstanceOf(InvoiceFormatException.class).hasMessageStartingWith("$.currency: ");
        assertThatThrownBy(() -> READER.read("{\"lines\":[{\"price\":{\"netPrice\":-1}}]}"))
                .isInstanceOf(InvoiceFormatException.class).hasMessageStartingWith("$.lines[0].price.netPrice: ");
        assertThatThrownBy(() -> READER.read("{\"number\":"))
                .isInstanceOf(InvoiceFormatException.class).hasMessageStartingWith("Invalid JSON");
        assertThatThrownBy(() -> READER.read(new byte[] {'"', (byte) 0xC3, '"'}))
                .isInstanceOf(InvoiceFormatException.class).hasMessage("The JSON document is not valid UTF-8.");
    }

    @Test
    void canIgnoreUnknownProperties() {
        InvoiceJsonReader tolerant = READER.ignoreUnknownProperties(true);

        Invoice invoice = tolerant.read("{\"number\":\"1\",\"myField\":1,\"seller\":{\"name\":\"S\",\"crm\":{}}}");

        assertThat(invoice.number()).isEqualTo("1");
        assertThat(invoice.seller().name()).isEqualTo("S");
        assertThat(tolerant.ignoreUnknownProperties(false)).isSameAs(READER);
        assertThatThrownBy(() -> tolerant.read("{\"number\":1}")).isInstanceOf(InvoiceFormatException.class);
    }

    @Test
    void readsTheVatPointDateCode() {
        assertThat(READER.read("{\"vatPointDateCode\":\"35\"}").vatPointDateCode())
                .isEqualTo(VatPointDateCode.DELIVERY_DATE);
    }

    @Test
    void refusesNullAndReportsStreamFailures() {
        InputStream broken = new InputStream() {
            @Override
            public int read() throws IOException {
                throw new IOException("gone");
            }
        };
        OutputStream full = new OutputStream() {
            @Override
            public void write(int b) throws IOException {
                throw new IOException("full");
            }
        };

        assertThatThrownBy(() -> READER.read((String) null)).isInstanceOf(NullPointerException.class);
        assertThatThrownBy(() -> READER.read((byte[]) null)).isInstanceOf(NullPointerException.class);
        assertThatThrownBy(() -> READER.read((InputStream) null)).isInstanceOf(NullPointerException.class);
        assertThatThrownBy(() -> READER.read(broken)).isInstanceOf(UncheckedIOException.class);
        assertThatThrownBy(() -> WRITER.toJson(null)).isInstanceOf(NullPointerException.class);
        assertThatThrownBy(() -> WRITER.write(Invoice.builder().build(), null))
                .isInstanceOf(NullPointerException.class);
        assertThatThrownBy(() -> WRITER.write(Invoice.builder().build(), full))
                .isInstanceOf(UncheckedIOException.class);
    }

    @Test
    void reportsValidationResultsAsJson() {
        ValidationResult invalid = BusinessRules.xrechnung().check(SampleInvoices.standard().toBuilder()
                .number(null).typeCode("384").build());

        Map<?, ?> json = (Map<?, ?>) Json.parse(ValidationResultJson.toJson(invalid));

        assertThat(json.get("valid")).isEqualTo(false);
        assertThat(json.get("errors").toString()).isEqualTo("1");
        assertThat(json.get("warnings").toString()).isEqualTo("1");
        List<?> issues = (List<?>) json.get("issues");
        assertThat(issues).hasSize(2);
        assertThat(Json.write(issues.get(0), false)).isEqualTo("{\"rule\":\"BR-02\",\"severity\":\"error\","
                + "\"path\":\"BT-1\",\"message\":\"An invoice must have an invoice number.\"}");
        assertThat(((Map<?, ?>) issues.get(1)).get("severity")).isEqualTo("warning");
        assertThat(ValidationResultJson.toMap(BusinessRules.xrechnung().check(SampleInvoices.standard())))
                .containsEntry("valid", true).containsEntry("errors", 0);
        assertThatThrownBy(() -> ValidationResultJson.toJson(null)).isInstanceOf(NullPointerException.class);
    }

    @Test
    void theExampleInTheDocumentationIsAValidInvoice() throws IOException {
        byte[] example = Files.readAllBytes(Paths.get("../docs/examples/invoice.json"));

        Invoice invoice = READER.read(example);

        assertThat(invoice).as("Update docs/examples/invoice.json from SampleInvoices.mixedRates()")
                .isEqualTo(SampleInvoices.mixedRates());
        assertThat(BusinessRules.matching(invoice).check(invoice).issues()).isEmpty();
    }
}
