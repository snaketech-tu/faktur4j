package eu.snaketech.faktur4j.core.types;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.math.BigDecimal;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

class AmountTest {

    @ParameterizedTest
    @CsvSource({"12,12.00", "12.3,12.30", "-0.5,-0.50", "1250.50,1250.50", "0.000,0.00", "+7,7.00", ".5,0.50"})
    void parsesPlainDecimalsToScaleTwo(String input, String expected) {
        assertThat(Amount.of(input).toPlainString()).isEqualTo(expected);
    }

    @ParameterizedTest
    @ValueSource(strings = {"1e3", "1,50", "1.000,00", "abc", "", " ", "--1", "1.2.3"})
    void rejectsNonPlainNotation(String input) {
        assertThatThrownBy(() -> Amount.of(input)).isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void rejectsNull() {
        assertThatThrownBy(() -> Amount.of((String) null)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> Amount.of((BigDecimal) null)).isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void rejectsMoreThanTwoSignificantFractionDigits() {
        assertThatThrownBy(() -> Amount.of("1.005"))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("Amount.rounded");
    }

    @Test
    void allowsTrailingZerosBeyondScaleTwo() {
        assertThat(Amount.of("1.5000")).isEqualTo(Amount.of("1.50"));
    }

    @ParameterizedTest
    @CsvSource({"1.005,1.01", "1.004,1.00", "-1.005,-1.01", "2.675,2.68"})
    void roundsHalfUp(String input, String expected) {
        assertThat(Amount.rounded(new BigDecimal(input)).toPlainString()).isEqualTo(expected);
    }

    @Test
    void arithmetic() {
        Amount a = Amount.of("10.10");
        Amount b = Amount.of("0.95");
        assertThat(a.plus(b)).isEqualTo(Amount.of("11.05"));
        assertThat(a.minus(b)).isEqualTo(Amount.of("9.15"));
        assertThat(b.negate()).isEqualTo(Amount.of("-0.95"));
        assertThat(Amount.of(3)).isEqualTo(Amount.of("3"));
    }

    @Test
    void appliesVatRateWithHalfUpRounding() {
        assertThat(Amount.of("100.00").percentage(Percentage.of("19"))).isEqualTo(Amount.of("19.00"));
        assertThat(Amount.of("0.50").percentage(Percentage.of("7"))).isEqualTo(Amount.of("0.04"));
        assertThat(Amount.of("12.34").percentage(Percentage.of("5.5"))).isEqualTo(Amount.of("0.68"));
    }

    @Test
    void signAndZero() {
        assertThat(Amount.ZERO.isZero()).isTrue();
        assertThat(Amount.of("-1").isNegative()).isTrue();
        assertThat(Amount.of("1").signum()).isEqualTo(1);
    }

    @Test
    void equalityAndOrdering() {
        assertThat(Amount.of("1.5")).isEqualTo(Amount.of("1.50")).hasSameHashCodeAs(Amount.of("1.50"));
        assertThat(Amount.of("1.5")).isLessThan(Amount.of("1.51"));
        assertThat(Amount.of("1.5").toString()).isEqualTo("1.50");
        assertThat(Amount.of("1.5").toBigDecimal().scale()).isEqualTo(2);
    }
}
