package eu.snaketech.faktur4j.core.rules;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.Arrays;
import java.util.Collections;
import org.junit.jupiter.api.Test;

class ValidationResultTest {

    private final Issue error = Issue.of("BR-02", Severity.ERROR, "BT-1", "An invoice must have an invoice number.");
    private final Issue warning = Issue.of("X-1", Severity.WARNING, "BT-20", "Payment terms look odd.");

    @Test
    void issueKeepsItsValues() {
        assertThat(error.ruleId()).isEqualTo("BR-02");
        assertThat(error.severity()).isEqualTo(Severity.ERROR);
        assertThat(error.path()).isEqualTo("BT-1");
        assertThat(error.message()).isEqualTo("An invoice must have an invoice number.");
        assertThat(error).hasToString("[BR-02] BT-1: An invoice must have an invoice number.");
        assertThat(warning).hasToString("[X-1] BT-20: (warning) Payment terms look odd.");
    }

    @Test
    void issuesCompareByValue() {
        assertThat(error).isEqualTo(Issue.of("BR-02", Severity.ERROR, "BT-1", error.message()))
                .hasSameHashCodeAs(Issue.of("BR-02", Severity.ERROR, "BT-1", error.message()))
                .isEqualTo(error)
                .isNotEqualTo(Issue.of("BR-03", Severity.ERROR, "BT-1", error.message()))
                .isNotEqualTo(Issue.of("BR-02", Severity.WARNING, "BT-1", error.message()))
                .isNotEqualTo(Issue.of("BR-02", Severity.ERROR, "BT-2", error.message()))
                .isNotEqualTo(Issue.of("BR-02", Severity.ERROR, "BT-1", "Other"))
                .isNotEqualTo("BR-02");
    }

    @Test
    void issueRejectsNull() {
        assertThatThrownBy(() -> Issue.of(null, Severity.ERROR, "", "")).isInstanceOf(NullPointerException.class);
        assertThatThrownBy(() -> Issue.of("", null, "", "")).isInstanceOf(NullPointerException.class);
        assertThatThrownBy(() -> Issue.of("", Severity.ERROR, null, "")).isInstanceOf(NullPointerException.class);
        assertThatThrownBy(() -> Issue.of("", Severity.ERROR, "", null)).isInstanceOf(NullPointerException.class);
    }

    @Test
    void separatesErrorsAndWarnings() {
        ValidationResult result = ValidationResult.of(Arrays.asList(warning, error));

        assertThat(result.isValid()).isFalse();
        assertThat(result.errors()).containsExactly(error);
        assertThat(result.warnings()).containsExactly(warning);
        assertThat(result.issuesOf("X-1")).containsExactly(warning);
        assertThat(result.issuesOf("BR-99")).isEmpty();
        assertThat(result).hasToString("2 issues:\n" + warning + "\n" + error);
        assertThatThrownBy(() -> result.issues().clear()).isInstanceOf(UnsupportedOperationException.class);
    }

    @Test
    void warningsAloneAreValid() {
        ValidationResult result = ValidationResult.of(Collections.singletonList(warning));

        assertThat(result.isValid()).isTrue();
        assertThat(result).hasToString("1 issue:\n" + warning);
    }

    @Test
    void resultsCompareByValue() {
        ValidationResult result = ValidationResult.of(Collections.singletonList(error));

        assertThat(result).isEqualTo(ValidationResult.of(Collections.singletonList(error)))
                .hasSameHashCodeAs(ValidationResult.of(Collections.singletonList(error)))
                .isNotEqualTo(ValidationResult.of(Collections.<Issue>emptyList()))
                .isNotEqualTo("valid");
        assertThat(ValidationResult.of(Collections.<Issue>emptyList()).isValid()).isTrue();
    }

    @Test
    void resultRejectsNull() {
        assertThatThrownBy(() -> ValidationResult.of(null)).isInstanceOf(NullPointerException.class);
        assertThatThrownBy(() -> ValidationResult.of(Collections.<Issue>singletonList(null)))
                .isInstanceOf(NullPointerException.class);
    }
}
