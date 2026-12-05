package eu.snaketech.faktur4j.cii;

import static org.assertj.core.api.Assertions.assertThat;

import eu.snaketech.faktur4j.core.model.Invoice;
import eu.snaketech.faktur4j.core.rules.BusinessRules;
import eu.snaketech.faktur4j.core.samples.SampleInvoices;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.Map;
import org.junit.jupiter.api.Test;

class CiiRoundTripTest {

    @Test
    void validSamplesPassTheRulesAndSurviveWritingAndReading() throws IOException {
        // The build hands these files to the KoSIT validator (task kositValidate).
        Path directory = Paths.get(System.getProperty("faktur4j.samples", "build/samples"));
        Files.createDirectories(directory);
        for (Map.Entry<String, Invoice> sample : SampleInvoices.valid().entrySet()) {
            Invoice invoice = sample.getValue();
            assertThat(BusinessRules.xrechnung().check(invoice).issues()).as(sample.getKey()).isEmpty();

            byte[] xml = CiiWriter.create().toBytes(invoice);
            Files.write(directory.resolve(sample.getKey() + ".xml"), xml);

            assertThat(CiiReader.create().read(xml)).as(sample.getKey()).isEqualTo(invoice);
        }
    }

    @Test
    void everyBusinessTermSurvivesWritingAndReading() {
        Invoice everything = SampleInvoices.everything();
        // CII has room for one preceding invoice only; the writer refuses more.
        Invoice invoice = everything.toBuilder()
                .precedingInvoices(everything.precedingInvoices().subList(0, 1)).build();

        Invoice read = CiiReader.create().read(CiiWriter.create().indent(false).toBytes(invoice));

        assertThat(read).isEqualTo(invoice);
    }
}
