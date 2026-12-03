package eu.snaketech.faktur4j.core.types;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.math.BigDecimal;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

class QuantityAndPriceTest {

    @Test
    void quantityEqualityIsNumeric() {
        assertThat(Quantity.of("2")).isEqualTo(Quantity.of("2.000")).hasSameHashCodeAs(Quantity.of("2.0"));
        assertThat(Quantity.of(new BigDecimal("1E+2")).toPlainString()).isEqualTo("100");
        assertThat(Quantity.of("0.0000").isZero()).isTrue();
        assertThat(Quantity.of("-3").isNegative()).isTrue();
        assertThat(Quantity.of(5)).isGreaterThan(Quantity.of("4.9999"));
        assertThat(Quantity.of("1.250").toString()).isEqualTo("1.25");
    }

    @Test
    void priceKeepsMoreThanTwoFractionDigits() {
        assertThat(UnitPrice.of("0.12345").toPlainString()).isEqualTo("0.12345");
        assertThat(UnitPrice.of("3.10")).isEqualTo(UnitPrice.of("3.1"));
    }

    @Test
    void priceMustNotBeNegative() {
        assertThatThrownBy(() -> UnitPrice.of("-0.01"))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("BR-27");
    }

    @ParameterizedTest
    @CsvSource({
        "3,     9.99,    1,   29.97",
        "1.5,   0.333,   1,   0.50",
        "1000,  12.50,   100, 125.00",
        "7,     0.12345, 1,   0.86",
        "-2,    10,      1,   -20.00"
    })
    void lineNetAmount(String qty, String price, String base, String expected) {
        Amount net = UnitPrice.of(price).times(Quantity.of(qty), Quantity.of(base));
        assertThat(net).isEqualTo(Amount.of(expected));
    }

    @Test
    void lineNetAmountWithoutBaseQuantity() {
        assertThat(UnitPrice.of("2.50").times(Quantity.of(4))).isEqualTo(Amount.of("10.00"));
    }

    @Test
    void baseQuantityMustBePositive() {
        assertThatThrownBy(() -> UnitPrice.of("1").times(Quantity.ONE, Quantity.of(0)))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void percentage() {
        assertThat(Percentage.of("19.00")).isEqualTo(Percentage.of("19")).hasToString("19%");
        assertThat(Percentage.ZERO.toPlainString()).isEqualTo("0");
        assertThatThrownBy(() -> Percentage.of("-1")).isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void currencyCode() {
        assertThat(CurrencyCode.of("EUR")).isSameAs(CurrencyCode.EUR);
        assertThat(CurrencyCode.of("CHF").code()).isEqualTo("CHF");
        assertThat(CurrencyCode.of("USD")).isEqualTo(CurrencyCode.of("USD")).hasToString("USD");
        assertThatThrownBy(() -> CurrencyCode.of("eur")).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> CurrencyCode.of("EURO")).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> CurrencyCode.of(null)).isInstanceOf(IllegalArgumentException.class);
    }
}
