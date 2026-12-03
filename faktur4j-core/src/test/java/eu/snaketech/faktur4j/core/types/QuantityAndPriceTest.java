package eu.snaketech.faktur4j.core.types;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.math.BigDecimal;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

class QuantityAndPriceTest {

    private static final String NINES_38 = "99999999999999999999999999999999999999";

    @Test
    void quantityEqualityIsNumeric() {
        assertThat(Quantity.of("2")).isEqualTo(Quantity.of("2.000")).hasSameHashCodeAs(Quantity.of("2.0"));
        assertThat(Quantity.of(new BigDecimal("1E+2")).toPlainString()).isEqualTo("100");
        assertThat(Quantity.of("0.0000").isZero()).isTrue();
        assertThat(Quantity.of("0.0000").toPlainString()).isEqualTo("0");
        assertThat(Quantity.of("-3").isNegative()).isTrue();
        assertThat(Quantity.of("3").isNegative()).isFalse();
        assertThat(Quantity.of(5)).isGreaterThan(Quantity.of("4.9999"));
        assertThat(Quantity.of("1.250")).hasToString("1.25");
        assertThat(Quantity.ONE).isEqualTo(Quantity.of("1.0"));
    }

    @Test
    void quantityLimits() {
        String fraction38 = "0.00000000000000000000000000000000000001";
        assertThat(Quantity.of(fraction38).toPlainString()).isEqualTo(fraction38);
        assertThat(Quantity.of(NINES_38).toPlainString()).isEqualTo(NINES_38);
        assertThatThrownBy(() -> Quantity.of(fraction38.replace("0.", "0.0")))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("38 fraction digits");
        assertThatThrownBy(() -> Quantity.of("1" + NINES_38))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("38 integer digits");
        assertThatThrownBy(() -> Quantity.of(new BigDecimal("1E+1000000000")))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> Quantity.of(new BigDecimal("1E-1000000000")))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> Quantity.of((String) null)).isInstanceOf(NullPointerException.class);
        assertThatThrownBy(() -> Quantity.of((BigDecimal) null)).isInstanceOf(NullPointerException.class);
    }

    @Test
    void priceKeepsMoreThanTwoFractionDigits() {
        assertThat(UnitPrice.of("0.12345").toPlainString()).isEqualTo("0.12345");
        assertThat(UnitPrice.of("3.10")).isEqualTo(UnitPrice.of("3.1")).isLessThan(UnitPrice.of("3.11"));
        assertThat(UnitPrice.of(new BigDecimal("0.00")).isZero()).isTrue();
    }

    @Test
    void priceMustNotBeNegative() {
        assertThatThrownBy(() -> UnitPrice.of("-0.01"))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("BR-27");
        assertThatThrownBy(() -> UnitPrice.of((String) null)).isInstanceOf(NullPointerException.class);
    }

    @ParameterizedTest
    @CsvSource({
        "3,     9.99,    1,   29.97",
        "1.5,   0.333,   1,   0.50",
        "1000,  12.50,   100, 125.00",
        "7,     0.12345, 1,   0.86",
        "-2,    10,      1,   -20.00",
        "1,     1,       3,   0.33",
        "2,     1,       3,   0.67",
        "1,     0.005,   1,   0.01",
        "-1,    0.005,   1,   -0.01",
        "0,     9.99,    1,   0.00",
        "5,     0,       1,   0.00"
    })
    void lineNetAmount(String qty, String price, String base, String expected) {
        Amount net = UnitPrice.of(price).times(Quantity.of(qty), Quantity.of(base));
        assertThat(net).isEqualTo(Amount.of(expected));
    }

    /**
     * 0.0149999999999999999999 / 3 is just below 0.005, so it rounds to 0.00. Rounding an
     * intermediate value first would lift it to exactly 0.005 and then wrongly to 0.01.
     */
    @Test
    void lineNetAmountIsRoundedOnlyOnce() {
        Amount net = UnitPrice.of("0.0149999999999999999999").times(Quantity.ONE, Quantity.of(3));
        assertThat(net).isEqualTo(Amount.ZERO);
    }

    @Test
    void lineNetAmountWithoutBaseQuantity() {
        assertThat(UnitPrice.of("2.50").times(Quantity.of(4))).isEqualTo(Amount.of("10.00"));
    }

    @Test
    void baseQuantityMustBePositive() {
        UnitPrice price = UnitPrice.of("1");
        assertThatThrownBy(() -> price.times(Quantity.ONE, Quantity.of(0)))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> price.times(Quantity.ONE, Quantity.of(-1)))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void lineNetAmountOverflowIsReported() {
        assertThatThrownBy(() -> UnitPrice.of(NINES_38).times(Quantity.of(10)))
                .isInstanceOf(ArithmeticException.class);
    }

    @Test
    void percentage() {
        assertThat(Percentage.of("19.00")).isEqualTo(Percentage.of("19")).hasToString("19%");
        assertThat(Percentage.of("19.00").toPlainString()).isEqualTo("19");
        assertThat(Percentage.of("0.0")).isSameAs(Percentage.ZERO);
        assertThat(Percentage.ZERO.toPlainString()).isEqualTo("0");
        assertThat(Percentage.of(new BigDecimal("5.5"))).isGreaterThan(Percentage.of("5"));
        assertThatThrownBy(() -> Percentage.of("-1")).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> Percentage.of((String) null)).isInstanceOf(NullPointerException.class);
    }

    @Test
    void currencyCode() {
        assertThat(CurrencyCode.of("EUR")).isSameAs(CurrencyCode.EUR);
        assertThat(CurrencyCode.of("CHF").code()).isEqualTo("CHF");
        assertThat(CurrencyCode.of("USD"))
                .isEqualTo(CurrencyCode.of("USD"))
                .hasSameHashCodeAs(CurrencyCode.of("USD"))
                .isNotEqualTo(CurrencyCode.EUR)
                .isNotEqualTo("USD")
                .hasToString("USD");
        assertThatThrownBy(() -> CurrencyCode.of("eur")).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> CurrencyCode.of("EURO")).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> CurrencyCode.of("EU")).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> CurrencyCode.of(" EUR")).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> CurrencyCode.of("ÄUR")).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> CurrencyCode.of(null)).isInstanceOf(NullPointerException.class);
    }
}
