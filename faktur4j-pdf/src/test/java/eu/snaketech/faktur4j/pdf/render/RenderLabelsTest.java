package eu.snaketech.faktur4j.pdf.render;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.Locale;
import org.junit.jupiter.api.Test;

class RenderLabelsTest {

    @Test
    void everyLanguageHasTheSameLabels() {
        assertThat(RenderLabels.GERMAN.keys()).isEqualTo(RenderLabels.ENGLISH.keys())
                .isEqualTo(RenderLabels.FRENCH.keys());
        for (String key : RenderLabels.GERMAN.keys()) {
            assertThat(RenderLabels.GERMAN.get(key)).as(key).isNotBlank();
            assertThat(RenderLabels.ENGLISH.get(key)).as(key).isNotBlank();
            assertThat(RenderLabels.FRENCH.get(key)).as(key).isNotBlank();
        }
    }

    @Test
    void germanAndFrenchAreForTheirLocalesAndEnglishForTheRest() {
        assertThat(RenderLabels.of(Locale.GERMANY)).isSameAs(RenderLabels.GERMAN);
        assertThat(RenderLabels.of(new Locale("de", "AT"))).isSameAs(RenderLabels.GERMAN);
        assertThat(RenderLabels.of(Locale.FRANCE)).isSameAs(RenderLabels.FRENCH);
        assertThat(RenderLabels.of(Locale.CANADA_FRENCH)).isSameAs(RenderLabels.FRENCH);
        assertThat(RenderLabels.of(Locale.ITALY)).isSameAs(RenderLabels.ENGLISH);
        assertThat(RenderLabels.of(Locale.ROOT)).isSameAs(RenderLabels.ENGLISH);
    }

    @Test
    void labelsAreFilledInAndCodesFallBack() {
        assertThat(RenderLabels.ENGLISH.get("page", "2", "5")).isEqualTo("Page 2 of 5");
        assertThat(RenderLabels.GERMAN.get("totals.due")).isEqualTo("Zahlbetrag");
        assertThat(RenderLabels.FRENCH.get("totals.due")).isEqualTo("Net \u00e0 payer");
        assertThat(RenderLabels.GERMAN.forCode("unit.", "HUR", "HUR")).isEqualTo("Std.");
        assertThat(RenderLabels.GERMAN.forCode("unit.", "XYZ", "XYZ")).isEqualTo("XYZ");
        assertThat(RenderLabels.GERMAN.forCode("unit.", null, "")).isEmpty();
        assertThatThrownBy(() -> RenderLabels.ENGLISH.get("no.such.label")).isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("no.such.label");
    }
}
