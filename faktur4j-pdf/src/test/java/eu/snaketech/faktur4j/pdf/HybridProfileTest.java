package eu.snaketech.faktur4j.pdf;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import eu.snaketech.faktur4j.cii.CiiWriter;
import eu.snaketech.faktur4j.core.io.InvoiceFormatException;
import eu.snaketech.faktur4j.core.model.Specification;
import eu.snaketech.faktur4j.core.samples.SampleInvoices;
import java.nio.charset.StandardCharsets;
import org.junit.jupiter.api.Test;

class HybridProfileTest {

    @Test
    void everyProfileIsFoundByItsSpecificationIdentifier() {
        for (HybridProfile profile : HybridProfile.values()) {
            assertThat(HybridProfile.forSpecification(" " + profile.specificationIdentifier() + " "))
                    .isEqualTo(profile);
        }
        assertThat(HybridProfile.forSpecification(Specification.XRECHNUNG_3_0_EXTENSION))
                .isEqualTo(HybridProfile.XRECHNUNG);
        assertThat(HybridProfile.forSpecification(Specification.PEPPOL_BIS_BILLING_3)).isNull();
        assertThat(HybridProfile.forSpecification(null)).isNull();
    }

    @Test
    void theProfilesFollowFacturX() {
        assertThat(HybridProfile.EN16931.fileName()).isEqualTo("factur-x.xml");
        assertThat(HybridProfile.EN16931.conformanceLevel()).isEqualTo("EN 16931");
        assertThat(HybridProfile.EN16931.version()).isEqualTo("1.0");
        assertThat(HybridProfile.EN16931.relationship()).isEqualTo("Alternative");
        assertThat(HybridProfile.MINIMUM.relationship()).isEqualTo("Data");
        assertThat(HybridProfile.BASIC_WL.conformanceLevel()).isEqualTo("BASIC WL");
        assertThat(HybridProfile.XRECHNUNG.fileName()).isEqualTo("xrechnung.xml");
        assertThat(HybridProfile.XRECHNUNG.version()).isEqualTo("3.0");
    }

    @Test
    void theProfileIsDetectedFromTheInvoice() {
        byte[] xml = CiiWriter.create().toBytes(SampleInvoices.valid().get("standard"));

        assertThat(HybridProfile.detect(xml)).isEqualTo(HybridProfile.XRECHNUNG);
    }

    @Test
    void detectionExplainsWhatIsMissing() {
        String xml = new String(CiiWriter.create().toBytes(SampleInvoices.valid().get("standard")),
                StandardCharsets.UTF_8);

        assertThatThrownBy(() -> HybridProfile.detect(
                xml.replace(Specification.XRECHNUNG_3_0, "urn:example:other").getBytes(StandardCharsets.UTF_8)))
                .isInstanceOf(InvoiceFormatException.class)
                .hasMessage("The specification identifier 'urn:example:other' belongs to no profile, "
                        + "so the profile has to be given.");
        assertThatThrownBy(() -> HybridProfile.detect("<rsm:CrossIndustryInvoice xmlns:rsm=\"urn:x\"/>"
                .getBytes(StandardCharsets.UTF_8)))
                .hasMessage("The specification identifier is missing, so the profile has to be given.");
        assertThatThrownBy(() -> HybridProfile.detect("<Invoice/>".getBytes(StandardCharsets.UTF_8)))
                .hasMessageContaining("the root element is Invoice");
    }
}
