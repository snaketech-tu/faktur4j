package eu.snaketech.faktur4j.cii;

import static org.assertj.core.api.Assertions.assertThat;

import eu.snaketech.faktur4j.core.model.Invoice;
import eu.snaketech.faktur4j.core.model.InvoiceLine;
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
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import org.junit.jupiter.api.Test;

/**
 * Writes both invoices of every rule case of EN16931 and XRechnung as CII, for the official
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
                    || rule.syntax() == Syntax.UBL) {
                continue;
            }
            Files.write(directory.resolve(rule.name() + ".pass.cii.xml"),
                    CiiWriter.create().toBytes(rule.passing()));
            written++;
            expected.append(rule.name()).append(".pass.cii.xml=accepted\n");
            String outcome = OfficialExpectations.kosit(rule.name(), "cii");
            expected.append(rule.name()).append(".fail.cii.xml=").append(outcome != null ? outcome
                    : "rule " + OfficialExpectations.officialName(rule.ruleId()) + " "
                    + rule.severity().name().toLowerCase(Locale.ROOT)).append('\n');
            try {
                byte[] xml = rule.syntax() == Syntax.CII ? withParentLines(rule.violating())
                        : CiiWriter.create().toBytes(rule.violating());
                Files.write(directory.resolve(rule.name() + ".fail.cii.xml"), xml);
                written++;
            } catch (RuntimeException e) {
                // The writer refuses invoices it cannot express; such a case must expect a rejection.
                assertThat(outcome).as(rule.name()).startsWith("rejected");
            }
        }
        Files.write(directory.resolve("expected-cii.txt"), expected.toString().getBytes(StandardCharsets.UTF_8));
        assertThat(written).isGreaterThan(400);
    }

    /**
     * Writes an invoice whose lines name parent lines, which the writer refuses for XRechnung (CII
     * has no sub invoice lines): without them, and then with each ram:ParentLineID put in by hand,
     * so that the validator sees what BR-DEX-15 warns about.
     */
    private static byte[] withParentLines(Invoice invoice) {
        List<InvoiceLine> lines = new ArrayList<>();
        for (InvoiceLine line : invoice.lines()) {
            lines.add(line.toBuilder().parentIdentifier(null).build());
        }
        String xml = new String(CiiWriter.create().toBytes(invoice.toBuilder().lines(lines).build()),
                StandardCharsets.UTF_8);
        for (InvoiceLine line : invoice.lines()) {
            if (line.parentIdentifier() != null) {
                String id = "<ram:LineID>" + line.identifier() + "</ram:LineID>";
                assertThat(xml).contains(id);
                xml = xml.replace(id, id + "<ram:ParentLineID>" + line.parentIdentifier() + "</ram:ParentLineID>");
            }
        }
        return xml.getBytes(StandardCharsets.UTF_8);
    }
}
