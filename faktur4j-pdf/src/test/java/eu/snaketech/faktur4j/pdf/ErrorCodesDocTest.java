package eu.snaketech.faktur4j.pdf;

import static org.assertj.core.api.Assertions.assertThat;

import eu.snaketech.faktur4j.cii.CiiReader;
import eu.snaketech.faktur4j.cii.CiiWriter;
import eu.snaketech.faktur4j.core.model.Profile;
import eu.snaketech.faktur4j.core.rules.Issue;
import eu.snaketech.faktur4j.core.rules.Severity;
import eu.snaketech.faktur4j.core.samples.RuleCase;
import eu.snaketech.faktur4j.core.samples.RuleCases;
import eu.snaketech.faktur4j.core.samples.SampleInvoices;
import eu.snaketech.faktur4j.pdf.check.HybridPdfCheck;
import eu.snaketech.faktur4j.pdf.check.HybridPdfFacts;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.junit.jupiter.api.Test;

/**
 * Keeps docs/error-codes.md true: the tables between its {@code BEGIN GENERATED} and
 * {@code END GENERATED} markers are written from the code. The rules of {@code HybridPdfCheck} and
 * {@code VisibleContentCheck} come from the tables in their Javadoc, the business rules from
 * {@link RuleCases}, with the message each rule gives for the invoice that breaks it.
 *
 * <p>After a change to the rules, run
 * {@code ./gradlew :faktur4j-pdf:test --tests '*ErrorCodesDocTest' -PupdateDocs} to write the
 * tables again, and commit the page.
 */
class ErrorCodesDocTest {

    private static final Path DOC = Paths.get("../docs/error-codes.md");
    private static final Path CHECKS = Paths.get("src/main/java/eu/snaketech/faktur4j/pdf/check");
    private static final boolean UPDATE = Boolean.getBoolean("faktur4j.updateDocs");

    /** The rules the browser checker cannot check: pdf.js does not show the facts they need. */
    private static final Set<String> SKIPPED_IN_BROWSER = new TreeSet<>(Arrays.asList("HYB-09", "HYB-10", "HYB-11"));

    /** The rule that says, in the browser checker, that the rules above were not checked. */
    private static final String REPORTED_IN_BROWSER = HybridPdfCheck.PROPERTIES_NOT_CHECKED;

    private static final Pattern REGION = Pattern.compile(
            "(<!-- BEGIN GENERATED: (\\w+) -->\n)(.*?)(<!-- END GENERATED: \\2 -->)", Pattern.DOTALL);
    private static final Pattern TABLE = Pattern.compile("<table>(.*?)</table>", Pattern.DOTALL);
    private static final Pattern ROW = Pattern.compile(
            "<tr><td>([A-Z]+-\\d\\d)</td><td>(.*?)</td>\\s*<td>(error|warning)</td></tr>", Pattern.DOTALL);
    private static final Pattern ID_IN_SOURCE = Pattern.compile("\"((?:HYB|VIS)-\\d\\d)\"");
    private static final Pattern ID_WITH_SEVERITY = Pattern.compile(
            "\"((?:HYB|VIS)-\\d\\d)\",\\s*Severity\\.(ERROR|WARNING)");

    /** The sections of the business rules, in the order of the page; each rule goes to the first that matches. */
    private static final Map<String, Pattern> SECTIONS = new LinkedHashMap<>();

    static {
        SECTIONS.put("Factur-X EXTENDED (BR-FXEXT)", Pattern.compile("BR-FXEXT-.*"));
        SECTIONS.put("XRechnung clean vehicles (BR-DE-CVD)", Pattern.compile("BR-(DE|TMP)-CVD-.*"));
        SECTIONS.put("XRechnung extension (BR-DEX)", Pattern.compile("BR-DEX-.*"));
        SECTIONS.put("XRechnung (BR-DE, BR-TMP)", Pattern.compile("BR-(DE|TMP)-.*"));
        SECTIONS.put("Peppol (PEPPOL-EN16931)", Pattern.compile("PEPPOL-EN16931-.*"));
        SECTIONS.put("Conditions (BR-CO)", Pattern.compile("BR-CO-.*"));
        SECTIONS.put("Code lists (BR-CL)", Pattern.compile("BR-CL-.*"));
        SECTIONS.put("Core rules (BR)", Pattern.compile("BR-\\d+"));
        SECTIONS.put("VAT categories", Pattern.compile("BR-(S|Z|E|AE|IC|G|O|IP|IG|AF|AG|B)-.*"));
    }

    /** The order the sections appear in on the page. */
    private static final List<String> PAGE_ORDER = Arrays.asList(
            "Core rules (BR)", "Conditions (BR-CO)", "Code lists (BR-CL)", "VAT categories",
            "Factur-X EXTENDED (BR-FXEXT)", "XRechnung (BR-DE, BR-TMP)", "Peppol (PEPPOL-EN16931)",
            "XRechnung extension (BR-DEX)", "XRechnung clean vehicles (BR-DE-CVD)");

    @Test
    void thePageListsEveryCodeAsTheCodeHasIt() throws IOException {
        String page = new String(Files.readAllBytes(DOC), StandardCharsets.UTF_8);
        Map<String, String> generated = new TreeMap<>();
        generated.put("hyb", checkTable("HybridPdfCheck.java", true));
        generated.put("vis", checkTable("VisibleContentCheck.java", false));
        generated.put("rules", businessRules());

        StringBuffer expected = new StringBuffer();
        Matcher region = REGION.matcher(page);
        Set<String> found = new TreeSet<>();
        while (region.find()) {
            String content = generated.get(region.group(2));
            assertThat(content).as("unknown region " + region.group(2)).isNotNull();
            found.add(region.group(2));
            region.appendReplacement(expected, Matcher.quoteReplacement(region.group(1) + content + region.group(4)));
        }
        region.appendTail(expected);
        assertThat(found).containsExactlyElementsOf(generated.keySet());

        if (UPDATE) {
            Files.write(DOC, expected.toString().getBytes(StandardCharsets.UTF_8));
        } else {
            assertThat(page)
                    .as("docs/error-codes.md is out of date; run ./gradlew :faktur4j-pdf:test "
                            + "--tests '*ErrorCodesDocTest' -PupdateDocs")
                    .isEqualTo(expected.toString());
        }
    }

    /** The Javadoc tables name exactly the rules the code reports, with the severity the code gives them. */
    @Test
    void theJavadocTablesMatchTheCode() throws IOException {
        for (String file : new String[] {"HybridPdfCheck.java", "VisibleContentCheck.java"}) {
            String source = source(file);
            Map<String, String[]> table = javadocTable(source);
            Set<String> inCode = new TreeSet<>();
            Matcher id = ID_IN_SOURCE.matcher(source.substring(source.indexOf("</table>")));
            while (id.find()) {
                inCode.add(id.group(1));
            }
            assertThat(table.keySet()).as(file).containsExactlyElementsOf(inCode);

            Matcher given = ID_WITH_SEVERITY.matcher(source);
            while (given.find()) {
                assertThat(table.get(given.group(1))[1]).as(file + " " + given.group(1))
                        .isEqualTo(given.group(2).toLowerCase(Locale.ROOT));
            }
        }
    }

    /**
     * The browser checker cannot see the relationship and the MIME type, since pdf.js does not show
     * them. The rules it skips are exactly those that need these facts, and it reports one rule
     * instead that says so.
     */
    @Test
    void theBrowserSkipsExactlyTheRulesOnRelationshipAndMimeType() {
        byte[] xml = CiiWriter.create().toBytes(SampleInvoices.valid().values().iterator().next());
        HybridPdfCheck check = HybridPdfCheck.create(root -> CiiReader.create().read(root));
        Set<String> withFacts = new TreeSet<>();
        for (String relationship : new String[] {"Supplement", "Data", null}) {
            withFacts.addAll(embeddingRules(check, HybridPdfFacts.EmbeddedFile.of("factur-x.xml", xml, relationship,
                    relationship == null ? null : "application/pdf")));
        }
        Set<String> withoutFacts = embeddingRules(check, HybridPdfFacts.EmbeddedFile.withUnknownProperties(
                "factur-x.xml", xml));

        Set<String> skipped = new TreeSet<>(withFacts);
        skipped.removeAll(withoutFacts);
        assertThat(skipped).containsExactlyElementsOf(SKIPPED_IN_BROWSER);
        Set<String> added = new TreeSet<>(withoutFacts);
        added.removeAll(withFacts);
        assertThat(added).containsExactly(REPORTED_IN_BROWSER);
    }

    private static Set<String> embeddingRules(HybridPdfCheck check, HybridPdfFacts.EmbeddedFile file) {
        HybridPdfFacts facts = HybridPdfFacts.builder().file(file).build();
        Set<String> rules = new TreeSet<>();
        for (Issue issue : check.check(facts).embedding().issues()) {
            rules.add(issue.ruleId());
        }
        return rules;
    }

    private static String checkTable(String file, boolean browserColumn) throws IOException {
        StringBuilder table = new StringBuilder();
        table.append(browserColumn ? "| Rule | Checks | Severity | Browser checker |\n|---|---|---|---|\n"
                : "| Rule | Checks | Severity |\n|---|---|---|\n");
        for (Map.Entry<String, String[]> row : javadocTable(source(file)).entrySet()) {
            table.append("| ").append(row.getKey()).append(" | ").append(row.getValue()[0]).append(" | ")
                    .append(row.getValue()[1]).append(" |");
            if (browserColumn) {
                table.append(SKIPPED_IN_BROWSER.contains(row.getKey()) ? " not checked, " + REPORTED_IN_BROWSER
                        + " says so |" : REPORTED_IN_BROWSER.equals(row.getKey()) ? " reported |" : " checked |");
            }
            table.append('\n');
        }
        return table.toString();
    }

    /** The rows of the first table in the Javadoc: rule, then what it checks and its severity. */
    private static Map<String, String[]> javadocTable(String source) {
        Matcher table = TABLE.matcher(source);
        assertThat(table.find()).isTrue();
        String text = table.group(1).replaceAll("\n\\s*\\*", " ");
        Map<String, String[]> rows = new TreeMap<>();
        Matcher row = ROW.matcher(text);
        while (row.find()) {
            String checks = row.group(2).replaceAll("\\{@code ([^}]*)}", "`$1`").replaceAll("\\s+", " ").trim();
            checks = Character.toUpperCase(checks.charAt(0)) + checks.substring(1);
            rows.put(row.group(1), new String[] {cell(checks), row.group(3)});
        }
        return rows;
    }

    private static String businessRules() {
        Map<String, List<RuleCase>> byRule = new TreeMap<>(ErrorCodesDocTest::compareRules);
        for (RuleCase rule : RuleCases.all()) {
            if (!rule.ruleId().equals("PROFILE-01")) {
                byRule.computeIfAbsent(rule.ruleId(), id -> new ArrayList<>()).add(rule);
            }
        }
        Map<String, StringBuilder> sections = new LinkedHashMap<>();
        for (String name : PAGE_ORDER) {
            sections.put(name, new StringBuilder());
        }
        for (Map.Entry<String, List<RuleCase>> rule : byRule.entrySet()) {
            String section = section(rule.getKey());
            RuleCase first = rule.getValue().get(0);
            Issue issue = first.check(first.violating()).issuesOf(rule.getKey()).get(0);
            sections.get(section).append("| ").append(rule.getKey()).append(" | ").append(severity(rule.getValue()))
                    .append(" | ").append(cell(issue.path())).append(" | ").append(cell(issue.message()))
                    .append(" |\n");
        }
        StringBuilder page = new StringBuilder();
        for (Map.Entry<String, StringBuilder> section : sections.entrySet()) {
            assertThat(section.getValue().length()).as(section.getKey()).isPositive();
            page.append("### ").append(section.getKey()).append("\n\n")
                    .append("| Rule | Severity | Place | Message |\n|---|---|---|---|\n")
                    .append(section.getValue()).append('\n');
        }
        return page.toString();
    }

    private static String section(String rule) {
        for (Map.Entry<String, Pattern> section : SECTIONS.entrySet()) {
            if (section.getValue().matcher(rule).matches()) {
                return section.getKey();
            }
        }
        throw new AssertionError(rule + " belongs to no section of docs/error-codes.md; add one");
    }

    /** The severity, or the severity for each profile where the rule sets differ. */
    private static String severity(List<RuleCase> cases) {
        Map<Profile, Severity> byProfile = new EnumMap<>(Profile.class);
        for (RuleCase rule : cases) {
            byProfile.put(rule.profile(), rule.severity());
        }
        if (new TreeSet<>(byProfile.values()).size() == 1) {
            return name(byProfile.values().iterator().next());
        }
        List<String> parts = new ArrayList<>();
        for (Map.Entry<Profile, Severity> entry : byProfile.entrySet()) {
            parts.add(name(entry.getValue()) + " for " + name(entry.getKey()));
        }
        return String.join(", ", parts);
    }

    private static String name(Severity severity) {
        return severity.name().toLowerCase(Locale.ROOT);
    }

    private static String name(Profile profile) {
        return profile == Profile.XRECHNUNG ? "XRechnung" : profile.name().replace('_', ' ');
    }

    private static String cell(String text) {
        return text.replace("\r", "").replace('\n', ' ').replace("|", "\\|").replace("<", "&lt;").trim();
    }

    /** Orders rule identifiers by their parts, numbers by value: BR-2 before BR-10. */
    private static int compareRules(String a, String b) {
        String[] left = a.split("(?<=\\d)(?=\\D)|(?<=\\D)(?=\\d)");
        String[] right = b.split("(?<=\\d)(?=\\D)|(?<=\\D)(?=\\d)");
        for (int i = 0; i < Math.min(left.length, right.length); i++) {
            int order;
            if (Character.isDigit(left[i].charAt(0)) && Character.isDigit(right[i].charAt(0))) {
                order = Comparator.<Integer>naturalOrder().compare(Integer.valueOf(left[i]), Integer.valueOf(right[i]));
            } else {
                order = left[i].compareTo(right[i]);
            }
            if (order != 0) {
                return order;
            }
        }
        return Integer.compare(left.length, right.length);
    }

    private static String source(String file) throws IOException {
        return new String(Files.readAllBytes(CHECKS.resolve(file)), StandardCharsets.UTF_8);
    }
}
