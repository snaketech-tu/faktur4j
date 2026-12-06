package eu.snaketech.faktur4j.core.rules;

import static org.assertj.core.api.Assertions.assertThat;

import eu.snaketech.faktur4j.core.model.Profile;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Paths;
import java.util.Set;
import java.util.TreeSet;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

/**
 * Compares the rule lists of {@link ProfileRuleSets} with the official Schematron of each profile.
 * It lives in this module because the Schematron files are among its test resources.
 */
class ProfileRuleSetsTest {

    private static final Pattern ASSERT = Pattern.compile("<assert\\b([^>]*)>");
    private static final Pattern ID = Pattern.compile("id=\"([^\"]*)\"");

    @ParameterizedTest
    @EnumSource(value = Profile.class, names = {"MINIMUM", "BASIC_WL", "BASIC", "EXTENDED"})
    void theListsAreTheRulesOfTheOfficialSchematron(Profile profile) throws Exception {
        String folder = profile == Profile.BASIC_WL ? "BASIC-WL" : profile.name();
        URL url = getClass().getResource("/facturx/" + folder + "/FACTUR-X_" + folder + ".sch");
        String schematron = new String(Files.readAllBytes(Paths.get(url.toURI())), StandardCharsets.UTF_8);
        Set<String> rules = new TreeSet<>();
        Set<String> warnings = new TreeSet<>();
        Matcher assertion = ASSERT.matcher(schematron);
        while (assertion.find()) {
            Matcher id = ID.matcher(assertion.group(1));
            if (!id.find()) {
                continue;
            }
            String rule = id.group(1);
            // Decimals are guaranteed by the model types; the CII date rules by the writer.
            if (rule.startsWith("BR-") && !rule.startsWith("BR-DEC") && !rule.contains("CII-DT")) {
                (assertion.group(1).contains("flag=\"warning\"") ? warnings : rules).add(rule);
            }
        }

        assertThat(new TreeSet<>(ProfileRuleSets.official(profile))).containsExactlyElementsOf(rules);
        assertThat(new TreeSet<>(ProfileRuleSets.warnings(profile))).containsExactlyElementsOf(warnings);
    }

    @ParameterizedTest
    @EnumSource(value = Profile.class, names = {"EN16931", "XRECHNUNG"})
    void enAndXRechnungCheckEveryRule(Profile profile) {
        assertThat(ProfileRuleSets.official(profile)).isNull();
    }

    @org.junit.jupiter.api.Test
    void theCanaryIslandsAndCeutaRulesHaveTheirOfficialNames() {
        assertThat(ProfileRuleSets.officialName("BR-IP-05")).isEqualTo("BR-AF-05");
        assertThat(ProfileRuleSets.officialName("BR-IG-05")).isEqualTo("BR-AG-05");
        assertThat(ProfileRuleSets.officialName("BR-S-05")).isEqualTo("BR-S-05");
    }
}
