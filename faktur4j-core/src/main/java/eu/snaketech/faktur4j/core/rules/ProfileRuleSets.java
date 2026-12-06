package eu.snaketech.faktur4j.core.rules;

import eu.snaketech.faktur4j.core.model.Profile;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Which of the EN16931 rules the Schematron of a Factur-X profile checks, and under which names.
 *
 * <p>The profiles MINIMUM and BASIC WL hold fewer business terms than EN16931, so their Schematron
 * leaves out the rules on what they do not hold, such as the invoice lines. BASIC leaves out a few
 * rules on terms it does not have. EXTENDED replaces some rules by its own (BR-FXEXT), mostly to
 * allow sub-lines and a rounding difference of 0.01 per amount in the calculations. The lists are
 * those of the Schematron of Factur-X 1.09.2; a test checks them against the official files.
 *
 * <p>The code list rules (BR-CL) are kept for every profile: the Factur-X Schematron checks the
 * same code lists under rules of its own (FX-SCH-A).
 */
final class ProfileRuleSets {

    private static final Set<String> MINIMUM = set(
            "BR-01", "BR-02", "BR-03", "BR-04", "BR-05", "BR-06", "BR-07", "BR-08", "BR-09", "BR-13", "BR-14",
            "BR-15", "BR-CO-09", "BR-CO-26");

    private static final Set<String> BASIC_WL = set(
            "BR-01", "BR-02", "BR-03", "BR-04", "BR-05", "BR-06", "BR-07", "BR-08", "BR-09", "BR-10", "BR-11",
            "BR-12", "BR-13", "BR-14", "BR-15", "BR-17", "BR-18", "BR-19", "BR-20", "BR-29", "BR-31", "BR-32",
            "BR-33", "BR-36", "BR-37", "BR-38", "BR-45", "BR-46", "BR-47", "BR-48", "BR-49", "BR-50", "BR-53",
            "BR-55", "BR-56", "BR-57", "BR-61", "BR-62", "BR-63", "BR-AE-03", "BR-AE-04", "BR-AE-06",
            "BR-AE-07", "BR-AE-09", "BR-AE-10", "BR-AF-03", "BR-AF-04", "BR-AF-06", "BR-AF-07", "BR-AF-09",
            "BR-AF-10", "BR-AG-03", "BR-AG-04", "BR-AG-06", "BR-AG-07", "BR-AG-09", "BR-AG-10", "BR-CO-03",
            "BR-CO-05", "BR-CO-06", "BR-CO-09", "BR-CO-11", "BR-CO-12", "BR-CO-13", "BR-CO-14", "BR-CO-15",
            "BR-CO-16", "BR-CO-17", "BR-CO-18", "BR-CO-19", "BR-CO-21", "BR-CO-22", "BR-CO-26", "BR-E-03",
            "BR-E-04", "BR-E-06", "BR-E-07", "BR-E-09", "BR-E-10", "BR-G-03", "BR-G-04", "BR-G-06", "BR-G-07",
            "BR-G-09", "BR-G-10", "BR-IC-03", "BR-IC-04", "BR-IC-06", "BR-IC-07", "BR-IC-09", "BR-IC-10",
            "BR-IC-11", "BR-IC-12", "BR-O-03", "BR-O-04", "BR-O-06", "BR-O-07", "BR-O-09", "BR-O-10", "BR-O-11",
            "BR-O-13", "BR-O-14", "BR-S-03", "BR-S-04", "BR-S-06", "BR-S-07", "BR-S-09", "BR-S-10", "BR-Z-03",
            "BR-Z-04", "BR-Z-06", "BR-Z-07", "BR-Z-09", "BR-Z-10");

    private static final Set<String> BASIC = set(
            "BR-01", "BR-02", "BR-03", "BR-04", "BR-05", "BR-06", "BR-07", "BR-08", "BR-09", "BR-10", "BR-11",
            "BR-12", "BR-13", "BR-14", "BR-15", "BR-16", "BR-17", "BR-18", "BR-19", "BR-20", "BR-21", "BR-22",
            "BR-23", "BR-24", "BR-25", "BR-26", "BR-27", "BR-28", "BR-29", "BR-30", "BR-31", "BR-32", "BR-33",
            "BR-36", "BR-37", "BR-38", "BR-41", "BR-42", "BR-43", "BR-44", "BR-45", "BR-46", "BR-47", "BR-48",
            "BR-49", "BR-50", "BR-53", "BR-54", "BR-55", "BR-56", "BR-57", "BR-61", "BR-62", "BR-63", "BR-64",
            "BR-65", "BR-AE-01", "BR-AE-02", "BR-AE-03", "BR-AE-04", "BR-AE-05", "BR-AE-06", "BR-AE-07",
            "BR-AE-08", "BR-AE-09", "BR-AE-10", "BR-AF-01", "BR-AF-02", "BR-AF-03", "BR-AF-04", "BR-AF-05",
            "BR-AF-06", "BR-AF-07", "BR-AF-08", "BR-AF-09", "BR-AF-10", "BR-AG-01", "BR-AG-02", "BR-AG-03",
            "BR-AG-04", "BR-AG-05", "BR-AG-06", "BR-AG-07", "BR-AG-08", "BR-AG-09", "BR-AG-10", "BR-B-01",
            "BR-B-02", "BR-CO-03", "BR-CO-04", "BR-CO-05", "BR-CO-06", "BR-CO-07", "BR-CO-08", "BR-CO-09",
            "BR-CO-10", "BR-CO-11", "BR-CO-12", "BR-CO-13", "BR-CO-14", "BR-CO-15", "BR-CO-16", "BR-CO-17",
            "BR-CO-18", "BR-CO-19", "BR-CO-20", "BR-CO-21", "BR-CO-22", "BR-CO-23", "BR-CO-24", "BR-CO-26",
            "BR-E-01", "BR-E-02", "BR-E-03", "BR-E-04", "BR-E-05", "BR-E-06", "BR-E-07", "BR-E-08", "BR-E-09",
            "BR-E-10", "BR-G-01", "BR-G-02", "BR-G-03", "BR-G-04", "BR-G-05", "BR-G-06", "BR-G-07", "BR-G-08",
            "BR-G-09", "BR-G-10", "BR-IC-01", "BR-IC-02", "BR-IC-03", "BR-IC-04", "BR-IC-05", "BR-IC-06",
            "BR-IC-07", "BR-IC-08", "BR-IC-09", "BR-IC-10", "BR-IC-11", "BR-IC-12", "BR-O-01", "BR-O-02",
            "BR-O-03", "BR-O-04", "BR-O-05", "BR-O-06", "BR-O-07", "BR-O-08", "BR-O-09", "BR-O-10", "BR-O-11",
            "BR-O-12", "BR-O-13", "BR-O-14", "BR-S-01", "BR-S-02", "BR-S-03", "BR-S-04", "BR-S-05", "BR-S-06",
            "BR-S-07", "BR-S-08", "BR-S-09", "BR-S-10", "BR-Z-01", "BR-Z-02", "BR-Z-03", "BR-Z-04", "BR-Z-05",
            "BR-Z-06", "BR-Z-07", "BR-Z-08", "BR-Z-09", "BR-Z-10");

    private static final Set<String> EXTENDED = set(
            "BR-01", "BR-02", "BR-03", "BR-04", "BR-05", "BR-06", "BR-07", "BR-08", "BR-09", "BR-10", "BR-11",
            "BR-12", "BR-13", "BR-14", "BR-15", "BR-16", "BR-17", "BR-18", "BR-19", "BR-20", "BR-21", "BR-25",
            "BR-29", "BR-30", "BR-31", "BR-32", "BR-33", "BR-36", "BR-37", "BR-41", "BR-42", "BR-43", "BR-45",
            "BR-46", "BR-47", "BR-48", "BR-49", "BR-50", "BR-51", "BR-52", "BR-53", "BR-55", "BR-56", "BR-57",
            "BR-61", "BR-62", "BR-63", "BR-64", "BR-65", "BR-AE-02", "BR-AE-03", "BR-AE-04", "BR-AE-05",
            "BR-AE-06", "BR-AE-07", "BR-AE-09", "BR-AE-10", "BR-AF-02", "BR-AF-03", "BR-AF-04", "BR-AF-05",
            "BR-AF-06", "BR-AF-07", "BR-AF-09", "BR-AG-02", "BR-AG-03", "BR-AG-04", "BR-AG-05", "BR-AG-06",
            "BR-AG-07", "BR-AG-09", "BR-B-01", "BR-B-02", "BR-CO-03", "BR-CO-05", "BR-CO-07", "BR-CO-09",
            "BR-CO-14", "BR-CO-18", "BR-CO-19", "BR-CO-20", "BR-CO-21", "BR-CO-23", "BR-CO-25", "BR-CO-26",
            "BR-E-02", "BR-E-03", "BR-E-04", "BR-E-05", "BR-E-06", "BR-E-07", "BR-E-09", "BR-E-10",
            "BR-FXEXT-01", "BR-FXEXT-02", "BR-FXEXT-03", "BR-FXEXT-06", "BR-FXEXT-08", "BR-FXEXT-11",
            "BR-FXEXT-12", "BR-FXEXT-AE-01", "BR-FXEXT-AE-08b", "BR-FXEXT-AF-01", "BR-FXEXT-AF-08b",
            "BR-FXEXT-AG-01", "BR-FXEXT-AG-08b", "BR-FXEXT-BR-22", "BR-FXEXT-BR-23", "BR-FXEXT-BR-24",
            "BR-FXEXT-BR-26", "BR-FXEXT-BR-38", "BR-FXEXT-BR-44", "BR-FXEXT-BR-54-1", "BR-FXEXT-BR-54-2",
            "BR-FXEXT-CO-04", "BR-FXEXT-CO-10", "BR-FXEXT-CO-11", "BR-FXEXT-CO-12", "BR-FXEXT-CO-13",
            "BR-FXEXT-CO-15", "BR-FXEXT-CO-16", "BR-FXEXT-E-01", "BR-FXEXT-E-08b", "BR-FXEXT-G-01",
            "BR-FXEXT-G-08b", "BR-FXEXT-IC-01", "BR-FXEXT-IC-08b", "BR-FXEXT-O-01", "BR-FXEXT-O-08b",
            "BR-FXEXT-S-01", "BR-FXEXT-S-09b", "BR-FXEXT-S08b", "BR-FXEXT-Z-01", "BR-FXEXT-Z-08b", "BR-G-02",
            "BR-G-03", "BR-G-04", "BR-G-05", "BR-G-06", "BR-G-07", "BR-G-09", "BR-G-10", "BR-IC-02", "BR-IC-03",
            "BR-IC-04", "BR-IC-05", "BR-IC-06", "BR-IC-07", "BR-IC-09", "BR-IC-10", "BR-IC-11", "BR-IC-12",
            "BR-O-05", "BR-O-06", "BR-O-07", "BR-O-09", "BR-O-10", "BR-S-02", "BR-S-03", "BR-S-04", "BR-S-05",
            "BR-S-06", "BR-S-07", "BR-Z-02", "BR-Z-03", "BR-Z-04", "BR-Z-05", "BR-Z-06", "BR-Z-07", "BR-Z-09");

    /** The warnings of the Schematron of EXTENDED that are business rules. */
    private static final Set<String> EXTENDED_WARNINGS = set(
            "BR-FXEXT-04", "BR-FXEXT-AE-08ini", "BR-FXEXT-AE-08rev", "BR-FXEXT-AF-08ini", "BR-FXEXT-AF-08rev",
            "BR-FXEXT-AG-08ini", "BR-FXEXT-AG-08rev", "BR-FXEXT-E-08ini", "BR-FXEXT-E-08rev", "BR-FXEXT-G-08ini",
            "BR-FXEXT-G-08rev", "BR-FXEXT-IC-08ini", "BR-FXEXT-IC-08rev", "BR-FXEXT-O-08ini", "BR-FXEXT-O-08rev",
            "BR-FXEXT-S-08ini", "BR-FXEXT-S-08rev", "BR-FXEXT-Z-08ini", "BR-FXEXT-Z-08rev");

    /** The rules of EN16931 that EXTENDED checks in a changed form, under the name it gives them. */
    private static final Map<String, String> EXTENDED_NAMES = new HashMap<>();

    static {
        for (String rule : new String[] {"22", "23", "24", "26", "38", "44"}) {
            EXTENDED_NAMES.put("BR-" + rule, "BR-FXEXT-BR-" + rule);
        }
        for (String rule : new String[] {"04", "10", "11", "12", "13", "15", "16"}) {
            EXTENDED_NAMES.put("BR-CO-" + rule, "BR-FXEXT-CO-" + rule);
        }
        for (String category : new String[] {"S", "Z", "E", "AE", "IC", "G", "O", "AF", "AG"}) {
            EXTENDED_NAMES.put("BR-" + category + "-01", "BR-FXEXT-" + category + "-01");
            EXTENDED_NAMES.put("BR-" + category + "-08",
                    "S".equals(category) ? "BR-FXEXT-S08b" : "BR-FXEXT-" + category + "-08b");
        }
        EXTENDED_NAMES.put("BR-S-09", "BR-FXEXT-S-09b");
    }

    private ProfileRuleSets() {
    }

    /**
     * Returns the rules the Schematron of a profile checks, or {@code null} if all rules of EN16931
     * apply, as for EN 16931 and XRECHNUNG.
     */
    static Set<String> official(Profile profile) {
        switch (profile) {
            case MINIMUM:
                return MINIMUM;
            case BASIC_WL:
                return BASIC_WL;
            case BASIC:
                return BASIC;
            case EXTENDED:
                return EXTENDED;
            default:
                return null;
        }
    }

    /**
     * Returns the warnings of the Schematron of a Factur-X profile that are business rules, or an
     * empty set. They are not part of {@link #official(Profile)}, which lists the errors.
     */
    static Set<String> warnings(Profile profile) {
        return profile == Profile.EXTENDED ? EXTENDED_WARNINGS : Collections.<String>emptySet();
    }

    /**
     * Keeps the issues of the rules a profile checks, under the names the profile gives them.
     *
     * @param profile the profile, or {@code null} for EN16931
     */
    static List<Issue> apply(Profile profile, List<Issue> issues) {
        Set<String> official = profile == null ? null : official(profile);
        if (official == null) {
            return issues;
        }
        List<Issue> kept = new ArrayList<>(issues.size());
        for (Issue issue : issues) {
            String rule = issue.ruleId();
            if (rule.startsWith("BR-CL-")) {
                kept.add(issue);
                continue;
            }
            String name = officialName(rule);
            if (profile == Profile.EXTENDED && EXTENDED_NAMES.containsKey(name)) {
                name = EXTENDED_NAMES.get(name);
            }
            if (official.contains(name) || warnings(profile).contains(name)) {
                kept.add(name.equals(rule) ? issue
                        : Issue.of(name, issue.severity(), issue.path(), issue.message()));
            }
        }
        return kept;
    }

    /**
     * The Factur-X Schematron follows the newer CEN artefacts and calls the rules of the Canary
     * Islands tax (L) BR-AF and those of Ceuta and Melilla (M) BR-AG; this library calls them BR-IP
     * and BR-IG, after the rule texts of EN16931.
     */
    static String officialName(String rule) {
        if (rule.startsWith("BR-IP-")) {
            return "BR-AF-" + rule.substring(6);
        }
        if (rule.startsWith("BR-IG-")) {
            return "BR-AG-" + rule.substring(6);
        }
        return rule;
    }

    private static Set<String> set(String... rules) {
        return Collections.unmodifiableSet(new HashSet<>(Arrays.asList(rules)));
    }
}
