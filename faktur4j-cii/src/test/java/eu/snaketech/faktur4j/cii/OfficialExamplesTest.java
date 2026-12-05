package eu.snaketech.faktur4j.cii;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

import eu.snaketech.faktur4j.core.model.Invoice;
import eu.snaketech.faktur4j.core.model.Profile;
import eu.snaketech.faktur4j.core.rules.BusinessRules;
import eu.snaketech.faktur4j.core.rules.Issue;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;

/**
 * Reads every example invoice of the official ZUGFeRD / Factur-X package, checks it with the rules
 * of its profile, writes it again and checks the result with the official schema and Schematron.
 *
 * <p>Runs only with {@code -PfacturxExamples=<folder>}, see build.gradle.kts.
 */
class OfficialExamplesTest {

    @Test
    void everyOfficialExampleIsReadCheckedAndWrittenAgain() throws IOException {
        String folder = System.getProperty("faktur4j.facturxExamples");
        assumeTrue(folder != null, "-PfacturxExamples is not set");
        List<Path> files;
        try (Stream<Path> walk = Files.walk(Paths.get(folder))) {
            files = walk.filter(file -> file.getFileName().toString().endsWith(".xml")).sorted()
                    .collect(Collectors.toList());
        }
        assertThat(files).isNotEmpty();
        List<String> problems = new ArrayList<>();
        for (Path file : files) {
            String name = Paths.get(folder).relativize(file).toString();
            byte[] original = Files.readAllBytes(file);
            Invoice invoice;
            try {
                invoice = CiiReader.create().read(original);
            } catch (RuntimeException e) {
                problems.add(name + ": cannot be read: " + e.getMessage());
                continue;
            }
            Profile profile = Profile.of(invoice);
            if (profile == null) {
                // The package still holds an example of XRechnung 2.1, which is no longer in use.
                if (!invoice.processControl().specificationIdentifier().contains("xrechnung_2")) {
                    problems.add(name + ": no known profile");
                }
                continue;
            }
            for (Issue issue : BusinessRules.forProfile(profile).check(invoice).errors()) {
                problems.add(name + ": rules: " + issue);
            }
            if (profile != Profile.XRECHNUNG) {
                byte[] written = CiiWriter.create().toBytes(invoice);
                for (String error : FacturXValidator.errors(written, profile)) {
                    problems.add(name + ": written XML: " + error);
                }
            }
        }
        assertThat(problems).as("problems with %s official examples", files.size()).isEmpty();
    }
}
