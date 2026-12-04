package eu.snaketech.faktur4j.core.types;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.math.BigDecimal;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

class AmountTest {

    private static final String NINES_38 = "99999999999999999999999999999999999999";

    @ParameterizedTest
    @CsvSource({
        "12,12.00", "12.3,12.30", "-0.5,-0.50", "1250.50,1250.50", "0.000,0.00", "+7,7.00", ".5,0.50",
        "1.,1.00", "007,7.00", "-0,0.00"
    })
    void parsesXsDecimalNotationToScaleTwo(String input, String expected) {
        assertThat(Amount.of(input).toPlainString()).isEqualTo(expected);
    }

    @Test
    void ignoresSurroundingXmlWhitespaceOnly() {
        assertThat(Amount.of(" \t\r\n12.5\n ")).isEqualTo(Amount.of("12.50"));
        assertThatThrownBy(() -> Amount.of(" 12.5")).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> Amount.of("\u000012.5")).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> Amount.of("1 2")).isInstanceOf(IllegalArgumentException.class);
    }

    @ParameterizedTest
    @ValueSource(strings = {
        "1e3", "1E3", "1,50", "1.000,00", "abc", "", " ", "--1", "1.2.3", ".", "+", "-", "0x10", "NaN",
        "Infinity", "١٢" /* Arabic-Indic digits, which BigDecimal itself would accept */
    })
    void rejectsEverythingElse(String input) {
        assertThatThrownBy(() -> Amount.of(input)).isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void rejectsNull() {
        assertThatThrownBy(() -> Amount.of((String) null))
                .isInstanceOf(NullPointerException.class)
                .hasMessageContaining("Amount");
        assertThatThrownBy(() -> Amount.of((BigDecimal) null)).isInstanceOf(NullPointerException.class);
        assertThatThrownBy(() -> Amount.rounded(null)).isInstanceOf(NullPointerException.class);
    }

    @Test
    void rejectsMoreThanTwoSignificantFractionDigits() {
        assertThatThrownBy(() -> Amount.of("1.005"))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("Amount.rounded");
    }

    @Test
    void acceptsTrailingZerosBeyondScaleTwo() {
        assertThat(Amount.of("1.5000")).isEqualTo(Amount.of("1.50"));
        assertThat(Amount.of(new BigDecimal("1.5E+2")).toPlainString()).isEqualTo("150.00");
    }

    @ParameterizedTest
    @CsvSource({
        "1.005,1.01", "1.004,1.00", "-1.005,-1.01", "-1.004,-1.00", "2.675,2.68", "99.995,100.00",
        "0.004,0.00", "0.005,0.01", "-0.005,-0.01", "0.0049999999999999999999,0.00"
    })
    void roundsHalfUpAwayFromZero(String input, String expected) {
        assertThat(Amount.rounded(new BigDecimal(input)).toPlainString()).isEqualTo(expected);
    }

    @Test
    void zeroIsAlwaysTheSameValue() {
        assertThat(Amount.of("0")).isSameAs(Amount.ZERO);
        assertThat(Amount.of(new BigDecimal("0E-50"))).isSameAs(Amount.ZERO);
        assertThat(Amount.rounded(new BigDecimal("0.001"))).isEqualTo(Amount.ZERO);
        assertThat(Amount.rounded(BigDecimal.ZERO)).isSameAs(Amount.ZERO);
        assertThat(Amount.ZERO.negate()).isSameAs(Amount.ZERO);
        assertThat(Amount.ZERO.toPlainString()).isEqualTo("0.00");
    }

    @Test
    void arithmetic() {
        Amount a = Amount.of("10.10");
        Amount b = Amount.of("0.95");
        assertThat(a.plus(b)).isEqualTo(Amount.of("11.05"));
        assertThat(a.minus(b)).isEqualTo(Amount.of("9.15"));
        assertThat(b.minus(a)).isEqualTo(Amount.of("-9.15"));
        assertThat(b.negate()).isEqualTo(Amount.of("-0.95"));
        assertThat(Amount.of(3)).isEqualTo(Amount.of("3"));
        assertThat(Amount.of(Long.MIN_VALUE).toPlainString()).isEqualTo("-9223372036854775808.00");
    }

    @Test
    void appliesVatRateWithHalfUpRounding() {
        assertThat(Amount.of("100.00").percentage(Percentage.of("19"))).isEqualTo(Amount.of("19.00"));
        assertThat(Amount.of("0.50").percentage(Percentage.of("7"))).isEqualTo(Amount.of("0.04"));
        assertThat(Amount.of("12.34").percentage(Percentage.of("5.5"))).isEqualTo(Amount.of("0.68"));
        assertThat(Amount.of("-0.50").percentage(Percentage.of("7"))).isEqualTo(Amount.of("-0.04"));
        assertThat(Amount.of("99.99").percentage(Percentage.ZERO)).isEqualTo(Amount.ZERO);
    }

    @Test
    void signAndZero() {
        assertThat(Amount.ZERO.isZero()).isTrue();
        assertThat(Amount.ZERO.isNegative()).isFalse();
        assertThat(Amount.of("-1").isNegative()).isTrue();
        assertThat(Amount.of("-1").signum()).isEqualTo(-1);
        assertThat(Amount.of("1").signum()).isEqualTo(1);
    }

    @Test
    void equalityAndOrdering() {
        assertThat(Amount.of("1.5")).isEqualTo(Amount.of("1.50")).hasSameHashCodeAs(Amount.of("1.50"));
        assertThat(Amount.of("1.5")).isNotEqualTo(Amount.of("1.51")).isNotEqualTo(null).isNotEqualTo("1.50");
        assertThat(Amount.of("1.5")).isLessThan(Amount.of("1.51")).isGreaterThan(Amount.of("-2"));
        assertThat(Amount.of("1.5")).hasToString("1.50");
        assertThat(Amount.of("1.5").toBigDecimal()).isEqualTo(new BigDecimal("1.50"));
    }

    @Test
    void sameNumberOfAnotherTypeIsNotEqual() {
        assertThat((Object) Quantity.of("5")).isNotEqualTo(UnitPrice.of("5"));
        assertThat((Object) Percentage.of("5")).isNotEqualTo(Quantity.of("5"));
    }

    @Test
    void acceptsUpTo38IntegerDigits() {
        assertThat(Amount.of(NINES_38 + ".99").toPlainString()).isEqualTo(NINES_38 + ".99");
        assertThatThrownBy(() -> Amount.of("1" + NINES_38))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("38 integer digits");
    }

    @Test
    void hostileExponentsFailFastInsteadOfExhaustingMemory() {
        BigDecimal huge = new BigDecimal("1E+1000000000");
        BigDecimal tiny = new BigDecimal("1E-1000000000");
        assertThatThrownBy(() -> Amount.of(huge)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> Amount.rounded(huge)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> Amount.of(tiny)).isInstanceOf(IllegalArgumentException.class);
        assertThat(Amount.rounded(tiny)).isSameAs(Amount.ZERO);
        assertThat(Amount.rounded(tiny.negate())).isSameAs(Amount.ZERO);
    }

    @Test
    void rejectsOverlongText() {
        StringBuilder zeros = new StringBuilder();
        for (int i = 0; i < 200; i++) {
            zeros.append('0');
        }
        assertThatThrownBy(() -> Amount.of(zeros + "1"))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("longer than");
    }

    @Test
    void arithmeticOverflowIsReported() {
        Amount max = Amount.of(NINES_38 + ".99");
        assertThatThrownBy(() -> max.plus(Amount.of("0.01")))
                .isInstanceOf(ArithmeticException.class)
                .hasMessageContaining("overflow");
        assertThatThrownBy(() -> max.negate().minus(Amount.of("0.01"))).isInstanceOf(ArithmeticException.class);
        assertThatThrownBy(() -> max.percentage(Percentage.of("1001"))).isInstanceOf(ArithmeticException.class);
        assertThatThrownBy(() -> Amount.rounded(new BigDecimal(NINES_38 + ".995")))
                .isInstanceOf(IllegalArgumentException.class);
    }
}
