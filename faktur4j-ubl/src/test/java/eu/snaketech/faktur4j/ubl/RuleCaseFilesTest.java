package eu.snaketech.faktur4j.ubl;

import static org.assertj.core.api.Assertions.assertThat;

import eu.snaketech.faktur4j.core.model.Profile;
import eu.snaketech.faktur4j.core.model.Syntax;
import eu.snaketech.faktur4j.core.samples.OfficialExpectations;
import eu.snaketech.faktur4j.core.samples.RuleCase;
import eu.snaketech.faktur4j.core.samples.RuleCases;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.Locale;
import org.junit.jupiter.api.Test;

/**
 * Writes both invoices of every rule case of EN16931 and XRechnung as UBL, for the official
 * validator: the task kositRuleCases checks that it accepts each passing invoice and refuses each
 * violating one for the same rule.
 */
class RuleCaseFilesTest {

    @Test
    void writesTheRuleCasesForTheValidator() throws IOException {
        Path directory = Paths.get(System.getProperty("faktur4j.ruleCases", "build/rule-cases"));
        Files.createDirectories(directory);
        int written = 0;
        StringBuilder expected = new StringBuilder();
        for (RuleCase rule : RuleCases.all()) {
            if (rule.profile() != Profile.EN16931 && rule.profile() != Profile.XRECHNUNG
                    || rule.syntax() == Syntax.CII) {
                continue;
            }
            Files.write(directory.resolve(rule.name() + ".pass.ubl.xml"),
                    UblWriter.create().toBytes(rule.passing()));
            written++;
            expected.append(rule.name()).append(".pass.ubl.xml=accepted\n");
            String outcome = OfficialExpectations.kosit(rule.name(), "ubl");
            expected.append(rule.name()).append(".fail.ubl.xml=").append(outcome != null ? outcome
                    : "rule " + OfficialExpectations.officialName(rule.ruleId()) + " "
                    + rule.severity().name().toLowerCase(Locale.ROOT)).append('\n');
            try {
                byte[] xml = UblWriter.create().toBytes(rule.violating());
                Files.write(directory.resolve(rule.name() + ".fail.ubl.xml"), xml);
                written++;
            } catch (RuntimeException e) {
                // The writer refuses invoices it cannot express; such a case must expect a rejection.
                assertThat(outcome).as(rule.name()).startsWith("rejected");
            }
        }
        Files.write(directory.resolve("expected-ubl.txt"), expected.toString().getBytes(StandardCharsets.UTF_8));
        assertThat(written).isGreaterThan(400);
    }
}
