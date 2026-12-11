package eu.snaketech.faktur4j.cii;

import static org.assertj.core.api.Assertions.assertThat;

import eu.snaketech.faktur4j.core.model.Invoice;
import eu.snaketech.faktur4j.core.model.Profile;
import eu.snaketech.faktur4j.core.model.Syntax;
import eu.snaketech.faktur4j.core.rules.Severity;
import eu.snaketech.faktur4j.core.samples.OfficialExpectations;
import eu.snaketech.faktur4j.core.samples.RuleCase;
import eu.snaketech.faktur4j.core.samples.RuleCases;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;

/**
 * Checks every rule case of the Factur-X profiles (EN16931, BASIC, EXTENDED) but those of UBL with
 * the official schema and Schematron of the profile: the passing invoice must be accepted, and the violating
 * invoice refused for the same rule, by the schema, or as {@link OfficialExpectations} says.
 *
 * <p>The Factur-X Schematron checks the code lists under rules of its own (FX-SCH-A), so a case of
 * a code list rule (BR-CL) expects one of those. The cases of XRechnung are checked by the KoSIT
 * validator in the task kositRuleCases.
 */
class OfficialRuleCasesTest {

    private static final Pattern ID = Pattern.compile("^\\[([^\\]]+)\\]");

    static Stream<RuleCase> cases() {
        return RuleCases.all().stream()
                .filter(rule -> rule.profile() != Profile.XRECHNUNG && rule.syntax() != Syntax.UBL);
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("cases")
    void theOfficialSchematronAgrees(RuleCase rule) {
        String passing = OfficialExpectations.facturX(rule.name() + ".pass");
        assertThat(outcome(rule.passing(), rule.profile())).as("passing invoice " + (passing == null ? "" : passing))
                .isEqualTo(passing == null ? "accepted" : passing.substring(0, passing.indexOf(':')));

        if (rule.severity() == Severity.WARNING && passing == null) {
            // A warning of the Schematron: the passing invoice does not get it, the violating one
            // is accepted with it.
            String official = OfficialExpectations.officialName(rule.ruleId());
            assertThat(warnings(rule.passing(), rule.profile())).as("warnings of the passing invoice")
                    .doesNotContain(official);
            String expected = OfficialExpectations.facturX(rule.name());
            String outcome = outcome(rule.violating(), rule.profile());
            if (expected != null) {
                assertThat(outcome).as(expected).isEqualTo(expected.substring(0, expected.indexOf(':')));
                return;
            }
            assertThat(outcome).as("the violating invoice has no error").isEqualTo("accepted");
            assertThat(warnings(rule.violating(), rule.profile())).as("warnings of the violating invoice")
                    .contains(official);
            return;
        }
        String outcome = outcome(rule.violating(), rule.profile());
        String expected = OfficialExpectations.facturX(rule.name());
        if (expected != null) {
            assertThat(outcome).as(expected).isEqualTo(expected.substring(0, expected.indexOf(':')));
        } else if (rule.ruleId().startsWith("BR-CL-")) {
            assertThat(outcome).as("a code list rule of Factur-X").startsWith("rules ").contains(" FX-SCH-A-");
        } else if (!outcome.equals("schema")) {
            String official = OfficialExpectations.officialName(rule.ruleId());
            assertThat(outcome).as("the official rule " + official).startsWith("rules ")
                    .matches(".*\\b" + Pattern.quote(official) + "\\b.*");
        }
    }

    @Test
    void everyExpectationBelongsToACase() {
        Set<String> names = new TreeSet<>();
        cases().forEach(rule -> names.add(rule.name()));
        for (Map.Entry<String, String> expectation : OfficialExpectations.facturX().entrySet()) {
            assertThat(names).as(expectation.getValue()).contains(expectation.getKey().replaceFirst("\\.pass$", ""));
        }
    }

    /** The warnings of the official Schematron for an invoice. */
    private static List<String> warnings(Invoice invoice, Profile profile) {
        return FacturXValidator.warnings(CiiWriter.create().profile(profile).toBytes(invoice), profile);
    }

    /**
     * What the official files make of an invoice: {@code accepted}, {@code schema} if the schema
     * refuses it, {@code rejected} if the writer cannot write it, or {@code rules} and the rules of
     * the Schematron that fail, in order.
     */
    private static String outcome(Invoice invoice, Profile profile) {
        byte[] xml;
        try {
            xml = CiiWriter.create().profile(profile).toBytes(invoice);
        } catch (RuntimeException e) {
            return "rejected";
        }
        List<String> errors = FacturXValidator.errors(xml, profile);
        if (errors.isEmpty()) {
            return "accepted";
        }
        if (errors.get(0).startsWith("XSD")) {
            return "schema";
        }
        Set<String> ids = new TreeSet<>();
        for (String error : errors) {
            Matcher id = ID.matcher(error);
            ids.add(id.find() ? id.group(1) : error);
        }
        return "rules " + String.join(" ", ids);
    }
}
