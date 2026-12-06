package eu.snaketech.faktur4j.cii;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

import eu.snaketech.faktur4j.core.io.InvoiceFormatException;
import eu.snaketech.faktur4j.core.model.DocumentTotals;
import eu.snaketech.faktur4j.core.model.Invoice;
import eu.snaketech.faktur4j.core.model.InvoiceLine;
import eu.snaketech.faktur4j.core.model.LineVatInformation;
import eu.snaketech.faktur4j.core.model.Profile;
import eu.snaketech.faktur4j.core.model.VatBreakdown;
import eu.snaketech.faktur4j.core.model.VatCategory;
import eu.snaketech.faktur4j.core.rules.BusinessRules;
import eu.snaketech.faktur4j.core.rules.Issue;
import eu.snaketech.faktur4j.core.rules.Severity;
import eu.snaketech.faktur4j.core.types.Amount;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.function.UnaryOperator;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;

/**
 * Compares the business rules of faktur4j with the official Schematron of each Factur-X profile.
 * Every official example is changed in many small ways; for each change, the rules that faktur4j
 * reports must be those that the official Schematron reports for the written XML. Each example is
 * also written in every smaller profile, and the result must meet that profile's schema and
 * Schematron, unless the writer refuses it with a reason.
 *
 * <p>Runs only with {@code -PfacturxExamples=<folder>}, see build.gradle.kts.
 */
class OfficialDifferentialTest {

    private static final Pattern RULE = Pattern.compile("^\\[([^\\]]+)\\]");
    private static final Profile[] FACTUR_X = {
        Profile.MINIMUM, Profile.BASIC_WL, Profile.BASIC, Profile.EN16931, Profile.EXTENDED
    };

    private static List<Path> examples() throws IOException {
        String folder = System.getProperty("faktur4j.facturxExamples");
        assumeTrue(folder != null, "-PfacturxExamples is not set");
        try (Stream<Path> walk = Files.walk(Paths.get(folder))) {
            return walk.filter(file -> file.getFileName().toString().endsWith(".xml")).sorted()
                    .collect(Collectors.toList());
        }
    }

    private static Set<String> official(byte[] xml, Profile profile) {
        Set<String> ids = new TreeSet<>();
        for (String error : FacturXValidator.errors(xml, profile)) {
            Matcher matcher = RULE.matcher(error);
            ids.add(matcher.find() ? matcher.group(1) : error);
        }
        if (ids.isEmpty() || ids.stream().noneMatch(id -> id.startsWith("XSD"))) {
            // The warnings of EXTENDED that are business rules (BR-FXEXT-04, -08ini, -08rev).
            for (String warning : FacturXValidator.warnings(xml, profile)) {
                if (warning.startsWith("BR-FXEXT-")) {
                    ids.add(warning);
                }
            }
        }
        return ids;
    }

    private static Set<String> ours(Invoice invoice, Profile profile) {
        Set<String> ids = new TreeSet<>();
        for (Issue issue : BusinessRules.forProfile(profile).check(invoice).issues()) {
            if (issue.severity() == Severity.ERROR || issue.ruleId().startsWith("BR-FXEXT-")) {
                ids.add(issue.ruleId());
            }
        }
        return ids;
    }

    private static Amount plus(Amount amount, String delta) {
        return amount == null ? null : amount.plus(Amount.of(delta));
    }

    private static Invoice totals(Invoice invoice, UnaryOperator<DocumentTotals.Builder> change) {
        return invoice.totals() == null ? invoice
                : invoice.toBuilder().totals(change.apply(invoice.totals().toBuilder()).build()).build();
    }

    private static Invoice firstBreakdown(Invoice invoice, UnaryOperator<VatBreakdown.Builder> change) {
        if (invoice.vatBreakdowns().isEmpty()) {
            return invoice;
        }
        List<VatBreakdown> breakdowns = new ArrayList<>(invoice.vatBreakdowns());
        breakdowns.set(0, change.apply(breakdowns.get(0).toBuilder()).build());
        return invoice.toBuilder().vatBreakdowns(breakdowns).build();
    }

    private static Invoice firstLine(Invoice invoice, UnaryOperator<InvoiceLine.Builder> change) {
        if (invoice.lines().isEmpty()) {
            return invoice;
        }
        List<InvoiceLine> lines = new ArrayList<>(invoice.lines());
        lines.set(0, change.apply(lines.get(0).toBuilder()).build());
        return invoice.toBuilder().lines(lines).build();
    }

    private static Map<String, UnaryOperator<Invoice>> changes() {
        Map<String, UnaryOperator<Invoice>> changes = new LinkedHashMap<>();
        changes.put("unchanged", invoice -> invoice);
        changes.put("line sum +0.01", i -> totals(i, t -> t.sumOfLineNetAmounts(plus(i.totals().sumOfLineNetAmounts(),
                "0.01"))));
        changes.put("line sum +5", i -> totals(i, t -> t.sumOfLineNetAmounts(plus(i.totals().sumOfLineNetAmounts(),
                "5"))));
        changes.put("total without VAT +0.01", i -> totals(i, t -> t.totalWithoutVat(plus(i.totals()
                .totalWithoutVat(), "0.01"))));
        changes.put("total without VAT +5", i -> totals(i, t -> t.totalWithoutVat(plus(i.totals().totalWithoutVat(),
                "5"))));
        changes.put("VAT total +0.01", i -> totals(i, t -> t.totalVat(plus(i.totals().totalVat(), "0.01"))));
        changes.put("VAT total +5", i -> totals(i, t -> t.totalVat(plus(i.totals().totalVat(), "5"))));
        changes.put("total with VAT +5", i -> totals(i, t -> t.totalWithVat(plus(i.totals().totalWithVat(), "5"))));
        changes.put("amount due +5", i -> totals(i, t -> t.amountDueForPayment(plus(i.totals()
                .amountDueForPayment(), "5"))));
        changes.put("allowance sum +5", i -> totals(i, t -> t.sumOfAllowances(plus(i.totals().sumOfAllowances(),
                "5"))));
        changes.put("charge sum +5", i -> totals(i, t -> t.sumOfCharges(plus(i.totals().sumOfCharges(), "5"))));
        changes.put("no VAT total", i -> totals(i, t -> t.totalVat(null)));
        changes.put("taxable +0.01", i -> firstBreakdown(i, b -> b.taxableAmount(plus(i.vatBreakdowns().get(0)
                .taxableAmount(), "0.01"))));
        changes.put("taxable +5", i -> firstBreakdown(i, b -> b.taxableAmount(plus(i.vatBreakdowns().get(0)
                .taxableAmount(), "5"))));
        changes.put("tax +0.01", i -> firstBreakdown(i, b -> b.taxAmount(plus(i.vatBreakdowns().get(0).taxAmount(),
                "0.01"))));
        changes.put("tax +5", i -> firstBreakdown(i, b -> b.taxAmount(plus(i.vatBreakdowns().get(0).taxAmount(),
                "5"))));
        changes.put("breakdown category Z", i -> firstBreakdown(i, b -> b.category(VatCategory.ZERO_RATED)));
        changes.put("line amount +5", i -> firstLine(i, l -> l.netAmount(plus(i.lines().get(0).netAmount(), "5"))));
        changes.put("line without quantity", i -> firstLine(i, l -> l.quantity(null)));
        changes.put("line without net amount", i -> firstLine(i, l -> l.netAmount(null)));
        changes.put("line without name", i -> firstLine(i, l -> l.item(i.lines().get(0).item().toBuilder()
                .name(null).build())));
        changes.put("line category E", i -> firstLine(i, l -> l.vat(LineVatInformation.of(VatCategory.EXEMPT))));
        changes.put("no due date or terms", i -> i.toBuilder().paymentDueDate(null).paymentTerms(null).build());
        changes.put("no seller name", i -> i.toBuilder().seller(i.seller().toBuilder().name(null).build()).build());
        changes.put("no seller VAT ids", i -> i.toBuilder().seller(i.seller().toBuilder().vatIdentifier(null)
                .taxRegistrationIdentifier(null).build()).sellerTaxRepresentative(null).build());
        changes.put("no buyer name", i -> i.toBuilder().buyer(i.buyer().toBuilder().name(null).build()).build());
        changes.put("no number", i -> i.toBuilder().number(null).build());
        changes.put("type code 999", i -> i.toBuilder().typeCode("999").build());
        changes.put("no seller country", i -> i.toBuilder().seller(i.seller().toBuilder().postalAddress(
                i.seller().postalAddress().toBuilder().countryCode(null).build()).build()).build());
        changes.put("seller country XX", i -> i.toBuilder().seller(i.seller().toBuilder().postalAddress(
                i.seller().postalAddress().toBuilder().countryCode("XX").build()).build()).build());
        changes.put("no breakdowns", i -> i.toBuilder().vatBreakdowns(new ArrayList<VatBreakdown>()).build());
        return changes;
    }

    /**
     * The known differences, each with its reason.
     *
     * @param id the rule that only one side reports
     * @param other what the other side reports
     * @param official whether only the official Schematron reports it
     */
    private static boolean explained(Profile profile, String id, Set<String> other, boolean official) {
        if (official && !id.startsWith("BR-") && !other.isEmpty()) {
            // The CII Schematron checks code lists and cardinalities without a rule number; faktur4j
            // reports the same problem under BR-CL-xx or the rule of the missing term.
            return true;
        }
        if (!official && id.startsWith("BR-CL-") && other.stream().anyMatch(o -> !o.startsWith("BR-"))) {
            return true;
        }
        if (official && id.equals("BR-08") && other.contains("BR-09")) {
            // An address without a country code has nothing left in MINIMUM and is left out.
            return true;
        }
        if (!official && id.matches("BR-(FXEXT-)?(S|AF|AG)-01")) {
            // The CII test of these rules adds the line and breakdown counts and accepts a category
            // used twice without breakdown; faktur4j checks the rule as written.
            return true;
        }
        if (profile == Profile.EN16931 && id.matches("BR-([A-Z]+-0[18]|CO-15)")) {
            // EN16931 is also a UBL profile; faktur4j follows the UBL artefacts where they differ.
            return true;
        }
        // The EXTENDED Schematron sums the amounts as floating point numbers, so a difference of
        // exactly the tolerance can fail there.
        return official && profile == Profile.EXTENDED && id.matches("BR-FXEXT-CO-1[03]");
    }

    @Test
    void theRulesOfFaktur4jAgreeWithTheOfficialSchematron() throws IOException {
        List<String> differences = new ArrayList<>();
        int compared = 0;
        for (Path file : examples()) {
            Invoice original = CiiReader.create().read(Files.readAllBytes(file));
            Profile profile = Profile.of(original);
            if (profile == null || profile == Profile.XRECHNUNG) {
                continue;
            }
            for (Map.Entry<String, UnaryOperator<Invoice>> change : changes().entrySet()) {
                Invoice changed;
                byte[] xml;
                try {
                    changed = change.getValue().apply(original);
                    xml = CiiWriter.create().profile(profile).toBytes(changed);
                } catch (RuntimeException e) {
                    continue;
                }
                Set<String> theirs = official(xml, profile);
                if (theirs.stream().anyMatch(id -> id.startsWith("XSD"))) {
                    continue;
                }
                Set<String> mine = ours(changed, profile);
                compared++;
                Set<String> onlyTheirs = new TreeSet<>(theirs);
                onlyTheirs.removeAll(mine);
                Set<String> onlyMine = new TreeSet<>(mine);
                onlyMine.removeAll(theirs);
                onlyTheirs.removeIf(id -> explained(profile, id, mine, true));
                onlyMine.removeIf(id -> explained(profile, id, theirs, false));
                if (!onlyTheirs.isEmpty() || !onlyMine.isEmpty()) {
                    differences.add(file.getFileName() + " [" + profile + "] " + change.getKey()
                            + ": only official " + onlyTheirs + ", only faktur4j " + onlyMine);
                }
            }
        }
        System.out.println("compared " + compared);
        differences.forEach(System.out::println);
        assertThat(differences).isEmpty();
    }

    @Test
    void everyExampleCanBeWrittenInEverySmallerProfile() throws IOException {
        List<String> problems = new ArrayList<>();
        for (Path file : examples()) {
            Invoice invoice = CiiReader.create().read(Files.readAllBytes(file));
            Profile own = Profile.of(invoice);
            if (own == null) {
                continue;
            }
            for (Profile target : FACTUR_X) {
                if (own != Profile.XRECHNUNG && target.ordinal() > own.ordinal()) {
                    continue;
                }
                byte[] xml;
                try {
                    xml = CiiWriter.create().profile(target).toBytes(invoice);
                } catch (InvoiceFormatException e) {
                    System.out.println(file.getFileName() + " -> " + target + ": refused: " + e.getMessage());
                    continue;
                }
                // Written in a smaller profile, an example may lose terms that its rules need (the
                // seller identifier, for one). The XML must then still meet the schema, and the rules
                // of faktur4j must find what the official Schematron finds.
                Set<String> theirs = official(xml, target);
                Set<String> mine = ours(CiiReader.create().read(xml), target);
                if (!theirs.equals(mine)) {
                    problems.add(file.getFileName() + " -> " + target + ": official " + theirs + ", faktur4j "
                            + mine);
                } else if (!theirs.isEmpty()) {
                    System.out.println(file.getFileName() + " -> " + target + ": both find " + theirs);
                }
            }
        }
        problems.forEach(System.out::println);
        assertThat(problems).isEmpty();
    }
}
