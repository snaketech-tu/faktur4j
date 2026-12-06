package eu.snaketech.faktur4j.ubl;

import static org.assertj.core.api.Assertions.assertThat;

import eu.snaketech.faktur4j.core.model.Invoice;
import eu.snaketech.faktur4j.core.model.PaymentCard;
import eu.snaketech.faktur4j.core.model.PaymentInstructions;
import eu.snaketech.faktur4j.core.samples.SampleInvoices;
import java.time.LocalDate;
import java.util.Map;
import org.junit.jupiter.api.Test;

class UblRoundTripTest {

    @Test
    void validSamplesSurviveWritingAndReading() {
        for (Map.Entry<String, Invoice> sample : SampleInvoices.valid().entrySet()) {
            Invoice invoice = sample.getValue();

            Invoice read = UblReader.create().read(UblWriter.create().toBytes(invoice));

            assertThat(read).as(sample.getKey()).isEqualTo(invoice);
        }
    }

    @Test
    void subInvoiceLinesAndThirdPartyPaymentsOfTheXRechnungExtensionSurvive() {
        Invoice invoice = SampleInvoices.xrechnungExtension();

        Invoice read = UblReader.create().read(UblWriter.create().toBytes(invoice));

        assertThat(read).isEqualTo(invoice);
    }

    @Test
    void everyBusinessTermSurvivesWritingAndReading() {
        Invoice invoice = SampleInvoices.everything();

        Invoice read = UblReader.create().read(UblWriter.create().indent(false).toBytes(invoice));

        assertThat(read).isEqualTo(invoice);
    }

    @Test
    void everyBusinessTermOfACreditNoteSurvivesWritingAndReading() {
        // A credit note keeps the due date, the project reference and the quantities elsewhere.
        Invoice creditNote = SampleInvoices.everything().toBuilder().typeCode("381").build();

        byte[] xml = UblWriter.create().toBytes(creditNote);

        assertThat(UblWriter.isCreditNote(creditNote)).isTrue();
        assertThat(UblReader.create().read(xml)).isEqualTo(creditNote);
    }

    @Test
    void aSalesOrderWithoutAPurchaseOrderSurvives() {
        Invoice invoice = SampleInvoices.standard().toBuilder().purchaseOrderReference(null)
                .salesOrderReference("SO-1").build();

        Invoice read = UblReader.create().read(UblWriter.create().toBytes(invoice));

        assertThat(read.purchaseOrderReference()).isNull();
        assertThat(read.salesOrderReference()).isEqualTo("SO-1");
    }

    @Test
    void aCreditNoteKeepsItsDueDateAndACardLosesNothing() {
        Invoice creditNote = SampleInvoices.creditNote().toBuilder()
                .paymentDueDate(LocalDate.of(2026, 12, 31))
                .paymentInstructions(PaymentInstructions.builder().paymentMeansTypeCode("48")
                        .paymentCard(PaymentCard.of("1234", "A. Holder")).build())
                .build();

        Invoice read = UblReader.create().read(UblWriter.create().toBytes(creditNote));

        assertThat(read).isEqualTo(creditNote);
    }
}
