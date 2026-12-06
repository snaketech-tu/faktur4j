package eu.snaketech.faktur4j.core.rules;

import static org.assertj.core.api.Assertions.assertThat;

import eu.snaketech.faktur4j.core.model.Invoice;
import eu.snaketech.faktur4j.core.model.Profile;
import eu.snaketech.faktur4j.core.samples.RuleCase;
import eu.snaketech.faktur4j.core.samples.RuleCases;
import eu.snaketech.faktur4j.core.samples.SampleInvoices;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.DirectoryStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Set;
import java.util.TreeSet;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;

/**
 * One test for every rule that faktur4j checks: an invoice that keeps the rule passes, and the
 * same invoice changed to break it reports exactly this rule, with its severity.
 *
 * <p>The cases are in {@link RuleCases}. This class also makes sure that the list is complete:
 * every rule identifier in the rule classes has a case, and no check of any case or sample invoice
 * reports a rule that has none.
 */
class EveryRuleTest {

    private static final Path RULE_SOURCES = Paths.get("src/main/java/eu/snaketech/faktur4j/core/rules");
    private static final Path COVERAGE = Paths.get("../docs/business-rules.md");
    private static final Pattern TESTED_ROW =
            Pattern.compile("^\\| ([A-Za-z0-9-]+) \\|[^|]*\\|[^|]*\\| Tested(?: as ([^|]+))? \\|");
    private static final Pattern RULE_ID = Pattern.compile("\"((?:BR|PEPPOL|PROFILE)-[A-Za-z0-9-]*[A-Za-z0-9])\"");
    private static final Pattern CATEGORY_PREFIX = Pattern.compile("new Spec\\(VatCategory\\.\\w+, \"(\\w+)\"");
    /** The rules that XRechnungRules.group reports with the suffixes -a and -b. */
    private static final Pattern GROUP_RULE = Pattern.compile("group\\([^;]*?\"(BR-DE-\\d+)\"", Pattern.DOTALL);

    static Stream<RuleCase> cases() {
        return RuleCases.all().stream();
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("cases")
    void thePassingInvoiceKeepsTheRuleAndIsValid(RuleCase rule) {
        ValidationResult result = rule.rules().check(rule.passing());

        assertThat(result.issuesOf(rule.ruleId())).as(result.toString()).isEmpty();
        assertThat(result.errors()).as(result.toString()).isEmpty();
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("cases")
    void theViolatingInvoiceBreaksTheRule(RuleCase rule) {
        ValidationResult result = rule.rules().check(rule.violating());

        assertThat(result.issuesOf(rule.ruleId())).as(result.toString()).isNotEmpty()
                .allSatisfy(issue -> assertThat(issue.severity()).isEqualTo(rule.severity()));
        if (rule.severity() == Severity.ERROR) {
            assertThat(result.isValid()).isFalse();
        }
    }

    @Test
    void everyRuleInTheCodeHasACaseAndEveryCaseARule() throws IOException {
        Set<String> inCode = rulesInCode();
        Set<String> withCase = new TreeSet<>();
        for (RuleCase rule : RuleCases.all()) {
            withCase.add(rule.ruleId());
        }

        assertThat(withCase).containsExactlyElementsOf(inCode);
    }

    /**
     * docs/business-rules.md lists as tested exactly the rules that have a case here (PROFILE-01, a
     * rule of this library, is described in its text).
     */
    @Test
    void theCoverageListMatchesTheCases() throws IOException {
        List<String> lines = Files.readAllLines(COVERAGE, StandardCharsets.UTF_8);
        Set<String> documented = new TreeSet<>();
        for (String line : lines) {
            Matcher row = TESTED_ROW.matcher(line);
            if (row.find()) {
                if (row.group(2) == null) {
                    documented.add(row.group(1));
                } else {
                    for (String name : row.group(2).split(",")) {
                        documented.add(name.trim());
                    }
                }
            }
        }
        Set<String> withCase = new TreeSet<>();
        for (RuleCase rule : RuleCases.all()) {
            withCase.add(rule.ruleId());
        }
        withCase.remove("PROFILE-01");

        assertThat(documented).containsExactlyElementsOf(withCase);
        assertThat(String.join("\n", lines)).contains("**PROFILE-01**");
    }

    @Test
    void theCasesAreUnique() {
        Set<String> names = new TreeSet<>();
        for (RuleCase rule : RuleCases.all()) {
            assertThat(names.add(rule.name())).as(rule.name()).isTrue();
        }
    }

    /**
     * Guards against rule identifiers that the source scan cannot see, such as one put together at
     * run time: every rule any profile reports for any invoice of the tests must have a case.
     */
    @Test
    void everyReportedRuleHasACase() {
        Set<String> withCase = new TreeSet<>();
        List<Invoice> invoices = new ArrayList<>(SampleInvoices.valid().values());
        invoices.add(SampleInvoices.everything());
        invoices.add(SampleInvoices.extendedSubLines());
        invoices.add(Invoice.builder().build());
        for (RuleCase rule : RuleCases.all()) {
            withCase.add(rule.ruleId());
            invoices.add(rule.passing());
            invoices.add(rule.violating());
        }
        Set<String> reported = new TreeSet<>();
        for (Invoice invoice : invoices) {
            for (Profile profile : Profile.values()) {
                for (BusinessRules rules : new BusinessRules[] {BusinessRules.forProfile(profile),
                        BusinessRules.forProfile(profile).withoutCalculationRules()}) {
                    for (Issue issue : rules.check(invoice).issues()) {
                        reported.add(issue.ruleId());
                    }
                }
            }
        }

        assertThat(withCase).containsAll(reported);
    }

    /** A Factur-X profile reports only rules its official Schematron has, plus BR-CL and PROFILE-01. */
    @Test
    void theFacturXProfilesReportOnlyTheirOwnRules() {
        for (Profile profile : new Profile[] {Profile.MINIMUM, Profile.BASIC_WL, Profile.BASIC, Profile.EXTENDED}) {
            Set<String> official = ProfileRuleSets.official(profile);
            for (RuleCase rule : RuleCases.all()) {
                for (Invoice invoice : new Invoice[] {rule.passing(), rule.violating()}) {
                    for (Issue issue : BusinessRules.forProfile(profile).check(invoice).issues()) {
                        String id = issue.ruleId();
                        if (!id.startsWith("BR-CL-") && !id.equals("PROFILE-01")
                                && !ProfileRuleSets.warnings(profile).contains(id)) {
                            assertThat(official).as(profile + " " + rule).contains(id);
                        }
                    }
                }
            }
        }
    }

    /**
     * The rule identifiers in the rule classes: string literals, the VAT category rules 01 to 10 of
     * each category with the warnings 08ini and 08rev of EXTENDED, the -a and -b forms of the BR-DE rules on payment groups, and the names the
     * Factur-X profiles give to rules (BR-AF, BR-AG, BR-FXEXT).
     */
    static Set<String> rulesInCode() throws IOException {
        Set<String> rules = new TreeSet<>();
        try (DirectoryStream<Path> files = Files.newDirectoryStream(RULE_SOURCES, "*.java")) {
            for (Path file : files) {
                if (file.getFileName().toString().equals("ProfileRuleSets.java")) {
                    continue;
                }
                String source = new String(Files.readAllBytes(file), StandardCharsets.UTF_8);
                Matcher id = RULE_ID.matcher(source);
                while (id.find()) {
                    rules.add(id.group(1));
                }
                Matcher prefix = CATEGORY_PREFIX.matcher(source);
                while (prefix.find()) {
                    for (int number = 1; number <= 10; number++) {
                        rules.add("BR-" + prefix.group(1) + "-" + (number < 10 ? "0" : "") + number);
                    }
                    // The two warnings of rule 08 that only EXTENDED has, under its names.
                    String extended = "BR-FXEXT-" + ProfileRuleSets.officialName("BR-" + prefix.group(1) + "-")
                            .substring(3);
                    rules.add(extended + "08ini");
                    rules.add(extended + "08rev");
                }
                Matcher group = GROUP_RULE.matcher(source);
                while (group.find()) {
                    rules.remove(group.group(1));
                    rules.add(group.group(1) + "-a");
                    rules.add(group.group(1) + "-b");
                }
            }
        }
        Set<String> renamed = new TreeSet<>();
        for (String rule : rules) {
            for (Profile profile : Profile.values()) {
                for (Issue issue : ProfileRuleSets.apply(profile,
                        Collections.singletonList(Issue.of(rule, Severity.ERROR, "", "")))) {
                    renamed.add(issue.ruleId());
                }
            }
        }
        rules.addAll(renamed);
        return rules;
    }
}
