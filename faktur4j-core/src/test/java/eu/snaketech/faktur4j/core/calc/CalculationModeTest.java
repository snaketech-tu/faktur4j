package eu.snaketech.faktur4j.core.calc;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import eu.snaketech.faktur4j.core.TestInvoices;
import eu.snaketech.faktur4j.core.model.Invoice;
import eu.snaketech.faktur4j.core.types.Amount;
import org.junit.jupiter.api.Test;

class CalculationModeTest {

    private final Invoice uncalculated = TestInvoices.header()
            .addLine(TestInvoices.line("1", "1", "10", eu.snaketech.faktur4j.core.model.VatCategory.STANDARD_RATE,
                    "19"))
            .build();

    @Test
    void calculateUsesTheCalculator() {
        Invoice result = CalculationMode.CALCULATE.apply(uncalculated, InvoiceCalculator.en16931());

        assertThat(result.totals().totalWithVat()).isEqualTo(Amount.of("11.90"));
    }

    @Test
    void verifyAndTrustKeepTheInvoice() {
        InvoiceCalculator failing = invoice -> {
            throw new AssertionError("must not be called");
        };

        assertThat(CalculationMode.VERIFY.apply(uncalculated, failing)).isSameAs(uncalculated);
        assertThat(CalculationMode.TRUST.apply(uncalculated, failing)).isSameAs(uncalculated);
    }

    @Test
    void onlyTrustSkipsTheCalculationRules() {
        assertThat(CalculationMode.CALCULATE.checksCalculation()).isTrue();
        assertThat(CalculationMode.VERIFY.checksCalculation()).isTrue();
        assertThat(CalculationMode.TRUST.checksCalculation()).isFalse();
    }

    @Test
    void rejectsNull() {
        assertThatThrownBy(() -> CalculationMode.CALCULATE.apply(null, InvoiceCalculator.en16931()))
                .isInstanceOf(NullPointerException.class);
        assertThatThrownBy(() -> CalculationMode.TRUST.apply(uncalculated, null))
                .isInstanceOf(NullPointerException.class);
    }
}
