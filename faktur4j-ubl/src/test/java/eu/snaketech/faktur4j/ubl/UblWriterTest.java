package eu.snaketech.faktur4j.ubl;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import eu.snaketech.faktur4j.core.io.InvoiceFormatException;
import eu.snaketech.faktur4j.core.io.XmlElement;
import eu.snaketech.faktur4j.core.io.XmlIo;
import eu.snaketech.faktur4j.core.model.Invoice;
import eu.snaketech.faktur4j.core.model.InvoiceLine;
import eu.snaketech.faktur4j.core.model.Specification;
import eu.snaketech.faktur4j.core.model.VatCategory;
import eu.snaketech.faktur4j.core.rules.BusinessRules;
import eu.snaketech.faktur4j.core.samples.SampleInvoices;
import eu.snaketech.faktur4j.core.types.CurrencyCode;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

class UblWriterTest {

    private static XmlElement write(Invoice invoice) {
        return XmlIo.parse(new ByteArrayInputStream(UblWriter.create().toBytes(invoice)));
    }

    @Test
    void validSamplesAreWrittenForTheValidator() throws IOException {
        // The build hands these files to the KoSIT validator (task kositValidate).
        Path directory = Paths.get(System.getProperty("faktur4j.samples", "build/samples"));
        Files.createDirectories(directory);
        for (Map.Entry<String, Invoice> sample : SampleInvoices.valid().entrySet()) {
            Invoice invoice = sample.getValue();
            assertThat(BusinessRules.xrechnung().check(invoice).issues()).as(sample.getKey()).isEmpty();

            byte[] xml = UblWriter.create().toBytes(invoice);
            Files.write(directory.resolve(sample.getKey() + ".xml"), xml);

            XmlElement root = XmlIo.parse(new ByteArrayInputStream(xml));
            assertThat(root.localName()).as(sample.getKey())
                    .isEqualTo(UblWriter.isCreditNote(invoice) ? "CreditNote" : "Invoice");
            assertThat(root.textAt("ID")).isEqualTo(invoice.number());
            assertThat(root.children(UblWriter.isCreditNote(invoice) ? "CreditNoteLine" : "InvoiceLine"))
                    .hasSameSizeAs(invoice.lines());
        }
    }

    @Test
    void anInvoiceIsWrittenWithItsHeaderPartiesAndTotals() {
        Invoice invoice = SampleInvoices.valid().get("standard").toBuilder()
                .paymentDueDate(LocalDate.of(2026, 12, 31)).build();

        XmlElement root = write(invoice);

        assertThat(root.namespace()).isEqualTo(UblNames.INVOICE);
        assertThat(root.textAt("CustomizationID")).isEqualTo(Specification.XRECHNUNG_3_0);
        assertThat(root.textAt("ProfileID")).isEqualTo(invoice.processControl().businessProcessType());
        assertThat(root.textAt("IssueDate")).isEqualTo(invoice.issueDate().toString());
        assertThat(root.textAt("DueDate")).isEqualTo(invoice.paymentDueDate().toString());
        assertThat(root.textAt("InvoiceTypeCode")).isEqualTo("380");
        assertThat(root.textAt("DocumentCurrencyCode")).isEqualTo("EUR");
        assertThat(root.textAt("BuyerReference")).isEqualTo(invoice.buyerReference());

        XmlElement seller = root.find("AccountingSupplierParty", "Party");
        assertThat(seller.textAt("PartyLegalEntity", "RegistrationName")).isEqualTo(invoice.seller().name());
        assertThat(seller.textAt("PartyTaxScheme", "CompanyID")).isEqualTo(invoice.seller().vatIdentifier());
        assertThat(seller.textAt("PartyTaxScheme", "TaxScheme", "ID")).isEqualTo("VAT");
        assertThat(seller.textAt("PostalAddress", "Country", "IdentificationCode"))
                .isEqualTo(invoice.seller().postalAddress().countryCode());
        assertThat(seller.child("EndpointID").attribute("schemeID"))
                .isEqualTo(invoice.seller().electronicAddress().schemeId());
        assertThat(root.textAt("AccountingCustomerParty", "Party", "PartyLegalEntity", "RegistrationName"))
                .isEqualTo(invoice.buyer().name());

        XmlElement total = root.child("LegalMonetaryTotal");
        assertThat(total.textAt("PayableAmount"))
                .isEqualTo(invoice.totals().amountDueForPayment().toPlainString());
        assertThat(total.child("PayableAmount").attribute("currencyID")).isEqualTo("EUR");
        assertThat(root.textAt("TaxTotal", "TaxAmount")).isEqualTo(invoice.totals().totalVat().toPlainString());
        assertThat(root.textAt("TaxTotal", "TaxSubtotal", "TaxCategory", "TaxScheme", "ID")).isEqualTo("VAT");

        XmlElement line = root.child("InvoiceLine");
        assertThat(line.textAt("InvoicedQuantity")).isEqualTo(invoice.lines().get(0).quantity().toPlainString());
        assertThat(line.textAt("Item", "Name")).isEqualTo(invoice.lines().get(0).item().name());
        assertThat(line.textAt("Item", "ClassifiedTaxCategory", "ID")).isEqualTo("S");
        assertThat(line.textAt("Price", "PriceAmount"))
                .isEqualTo(invoice.lines().get(0).price().netPrice().toPlainString());
    }

    @Test
    void aGrossPriceWithoutDiscountGetsTheRequiredDiscountAmountOfZero() {
        Invoice invoice = SampleInvoices.grossPriceWithoutDiscount();

        XmlElement allowance = write(invoice).find("InvoiceLine", "Price", "AllowanceCharge");

        assertThat(allowance.textAt("Amount")).isEqualTo("0.00");
        assertThat(allowance.textAt("BaseAmount")).isEqualTo("12.5");
        assertThat(UblReader.create().read(UblWriter.create().toBytes(invoice))).isEqualTo(invoice);
    }

    @Test
    void aMissingVatTotalIsWrittenAsTheSumOfTheBreakdownBecauseUblRequiresIt() {
        Invoice zero = SampleInvoices.calculated(SampleInvoices.header("2026-2001")
                .addLine(SampleInvoices.line("1", "1", "10.00", "H87", VatCategory.ZERO_RATED, "0")));
        Invoice withoutVatTotal = zero.toBuilder().totals(zero.totals().toBuilder().totalVat(null).build()).build();

        assertThat(write(withoutVatTotal).find("TaxTotal", "TaxAmount").text()).isEqualTo("0.00");
        assertThat(write(withoutVatTotal).find("TaxTotal", "TaxSubtotal")).isNotNull();
    }

    @Test
    void aTaxTotalAlwaysHasItsTaxAmountAndNoneIsMadeUp() {
        Invoice standard = SampleInvoices.standard();
        Invoice withoutTotals = standard.toBuilder().totals(null).build();
        Invoice withoutVat = standard.toBuilder().vatBreakdowns(Collections.emptyList())
                .totals(standard.totals().toBuilder().totalVat(null).build()).build();
        Invoice withoutAccountingTotal = standard.toBuilder().vatAccountingCurrency(CurrencyCode.of("SEK")).build();

        XmlElement taxTotal = write(withoutTotals).child("TaxTotal");
        assertThat(taxTotal.textAt("TaxAmount")).isEqualTo(standard.totals().totalVat().toPlainString());
        assertThat(taxTotal.child("TaxSubtotal")).isNotNull();
        assertThat(write(withoutVat).children("TaxTotal")).isEmpty();
        assertThat(write(withoutAccountingTotal).children("TaxTotal")).hasSize(1);
        assertThat(UblReader.create().read(UblWriter.create().toBytes(withoutTotals)).totals().totalVat())
                .isEqualTo(standard.totals().totalVat());
    }

    @Test
    void aCreditNoteIsWrittenAsItsOwnDocument() {
        Invoice invoice = SampleInvoices.valid().get("credit-note");

        XmlElement root = write(invoice);

        assertThat(UblWriter.isCreditNote(invoice)).isTrue();
        assertThat(root.localName()).isEqualTo("CreditNote");
        assertThat(root.namespace()).isEqualTo(UblNames.CREDIT_NOTE);
        assertThat(root.textAt("CreditNoteTypeCode")).isEqualTo("381");
        assertThat(root.child("DueDate")).isNull();
        assertThat(root.textAt("BillingReference", "InvoiceDocumentReference", "ID"))
                .isEqualTo(invoice.precedingInvoices().get(0).number());
        assertThat(root.child("CreditNoteLine").child("CreditedQuantity")).isNotNull();
    }

    @Test
    void aCreditNoteCarriesTheDueDateInThePaymentMeans() {
        Invoice invoice = SampleInvoices.valid().get("credit-note").toBuilder()
                .paymentDueDate(LocalDate.of(2026, 12, 31)).build();

        assertThat(write(invoice).textAt("PaymentMeans", "PaymentDueDate")).isEqualTo("2026-12-31");

        Invoice withoutPayment = invoice.toBuilder().paymentInstructions(null).build();
        assertThatThrownBy(() -> UblWriter.create().toBytes(withoutPayment))
                .isInstanceOf(InvoiceFormatException.class)
                .hasMessageContaining("payment due date (BT-9)");
    }

    @Test
    void refusesTheTermsOfFacturXExtended() {
        assertThatThrownBy(() -> UblWriter.create().toBytes(SampleInvoices.extendedSubLines()))
                .isInstanceOf(InvoiceFormatException.class)
                .hasMessageContaining("EXTENDED");
    }

    @Test
    void subInvoiceLinesAreNestedInTheirParentAndThirdPartyPaymentsArePrepaidPayments() {
        Invoice invoice = SampleInvoices.xrechnungExtension();

        XmlElement root = write(invoice);

        assertThat(root.children("InvoiceLine")).extracting(line -> line.textAt("ID")).containsExactly("1", "2", "3");
        XmlElement second = root.children("InvoiceLine").get(1);
        assertThat(second.children("SubInvoiceLine")).extracting(line -> line.textAt("ID"))
                .containsExactly("2.1", "2.2");
        assertThat(second.children("SubInvoiceLine").get(1).find("SubInvoiceLine").textAt("ID"))
                .isEqualTo("2.2.1");
        XmlElement prepaid = root.child("PrepaidPayment");
        assertThat(prepaid.textAt("ID")).isEqualTo("GKV");
        assertThat(prepaid.textAt("PaidAmount")).isEqualTo("50.00");
        assertThat(prepaid.child("PaidAmount").attribute("currencyID")).isEqualTo("EUR");
        assertThat(prepaid.textAt("InstructionID")).isEqualTo("Anteil der Krankenkasse");
    }

    @Test
    void refusesTheTermsOfTheXRechnungExtensionWhereUblCannotHoldThem() {
        Invoice extension = SampleInvoices.xrechnungExtension();
        Invoice plain = extension.toBuilder().processControl(SampleInvoices.mixedRates().processControl()).build();
        assertThatThrownBy(() -> UblWriter.create().toBytes(plain.toBuilder()
                .lines(SampleInvoices.mixedRates().lines()).build()))
                .isInstanceOf(InvoiceFormatException.class).hasMessageContaining("BG-DEX-09");
        assertThatThrownBy(() -> UblWriter.create().toBytes(plain.toBuilder()
                .thirdPartyPayments(Collections.emptyList()).build()))
                .isInstanceOf(InvoiceFormatException.class).hasMessageContaining("EXTENDED");
        assertThatThrownBy(() -> UblWriter.create().toBytes(extension.toBuilder().typeCode("381")
                .thirdPartyPayments(Collections.emptyList()).build()))
                .isInstanceOf(InvoiceFormatException.class).hasMessageContaining("EXTENDED");
        List<InvoiceLine> orphan = new ArrayList<>(extension.lines());
        orphan.set(2, orphan.get(2).toBuilder().parentIdentifier("9").build());
        assertThatThrownBy(() -> UblWriter.create().toBytes(extension.toBuilder().lines(orphan).build()))
                .isInstanceOf(InvoiceFormatException.class).hasMessageContaining("parent line");
    }

    @Test
    void everyBusinessTermIsWritten() {
        Invoice invoice = SampleInvoices.everything();

        XmlElement root = write(invoice);

        assertThat(root.textAt("TaxPointDate")).isEqualTo(invoice.vatPointDate().toString());
        assertThat(root.textAt("TaxCurrencyCode")).isEqualTo(invoice.vatAccountingCurrency().code());
        assertThat(root.textAt("AccountingCost")).isEqualTo(invoice.buyerAccountingReference());
        assertThat(root.textAt("InvoicePeriod", "StartDate"))
                .isEqualTo(invoice.delivery().invoicingPeriod().startDate().toString());
        assertThat(root.textAt("OrderReference", "ID")).isEqualTo(invoice.purchaseOrderReference());
        assertThat(root.textAt("OrderReference", "SalesOrderID")).isEqualTo(invoice.salesOrderReference());
        assertThat(root.textAt("DespatchDocumentReference", "ID")).isEqualTo(invoice.despatchAdviceReference());
        assertThat(root.textAt("ReceiptDocumentReference", "ID")).isEqualTo(invoice.receivingAdviceReference());
        assertThat(root.textAt("OriginatorDocumentReference", "ID")).isEqualTo(invoice.tenderOrLotReference());
        assertThat(root.textAt("ContractDocumentReference", "ID")).isEqualTo(invoice.contractReference());
        assertThat(root.textAt("ProjectReference", "ID")).isEqualTo(invoice.projectReference());
        List<XmlElement> documents = root.children("AdditionalDocumentReference");
        assertThat(documents).hasSize(1 + invoice.additionalDocuments().size());
        assertThat(documents.get(0).textAt("DocumentTypeCode")).isEqualTo("130");
        assertThat(documents.get(0).textAt("ID")).isEqualTo(invoice.invoicedObjectIdentifier().value());

        assertThat(root.textAt("PayeeParty", "PartyName", "Name")).isEqualTo(invoice.payee().name());
        assertThat(root.textAt("TaxRepresentativeParty", "PartyName", "Name"))
                .isEqualTo(invoice.sellerTaxRepresentative().name());
        assertThat(root.textAt("Delivery", "ActualDeliveryDate"))
                .isEqualTo(invoice.delivery().actualDeliveryDate().toString());
        assertThat(root.textAt("Delivery", "DeliveryParty", "PartyName", "Name"))
                .isEqualTo(invoice.delivery().deliverToPartyName());
        assertThat(root.textAt("PaymentTerms", "Note")).isEqualTo(invoice.paymentTerms());
        assertThat(root.children("AllowanceCharge"))
                .hasSize(invoice.allowances().size() + invoice.charges().size());
        assertThat(root.children("TaxTotal")).hasSize(2);
        assertThat(root.children("TaxTotal").get(1).child("TaxAmount").attribute("currencyID"))
                .isEqualTo(invoice.vatAccountingCurrency().code());
        assertThat(root.children("PaymentMeans")).hasSize(invoice.paymentInstructions().creditTransfers().size());
        assertThat(root.textAt("PaymentMeans", "PaymentID"))
                .isEqualTo(invoice.paymentInstructions().remittanceInformation());

        XmlElement line = root.child("InvoiceLine");
        assertThat(line.textAt("Note")).isEqualTo(invoice.lines().get(0).note());
        assertThat(line.textAt("OrderLineReference", "LineID")).isEqualTo(invoice.lines().get(0).orderLineReference());
        assertThat(line.textAt("DocumentReference", "DocumentTypeCode")).isEqualTo("130");
        assertThat(line.textAt("Price", "AllowanceCharge", "BaseAmount"))
                .isEqualTo(invoice.lines().get(0).price().grossPrice().toPlainString());
    }

    @Test
    void noteSubjectCodesAndMissingPurchaseOrdersAreBridged() {
        Invoice invoice = SampleInvoices.everything().toBuilder().purchaseOrderReference(null).build();

        XmlElement root = write(invoice);

        assertThat(root.textAt("OrderReference", "ID")).isEqualTo("NA");
        String code = invoice.notes().get(0).subjectCode();
        assertThat(code).isNotNull();
        assertThat(root.textAt("Note")).isEqualTo("#" + code + "#" + invoice.notes().get(0).text());
    }

    @Test
    void theCreditorIdentifierOfADirectDebitBecomesASepaIdentifier() {
        Invoice invoice = SampleInvoices.valid().get("exempt-direct-debit");
        String creditor = invoice.paymentInstructions().directDebit().creditorIdentifier();
        assertThat(creditor).isNotNull();

        XmlElement root = write(invoice);

        boolean found = false;
        for (XmlElement identification : root.find("AccountingSupplierParty", "Party")
                .children("PartyIdentification")) {
            XmlElement id = identification.child("ID");
            found |= "SEPA".equals(id.attribute("schemeID")) && creditor.equals(id.text());
        }
        assertThat(found).isTrue();
        assertThat(root.textAt("PaymentMeans", "PaymentMandate", "ID"))
                .isEqualTo(invoice.paymentInstructions().directDebit().mandateReference());
    }

    @Test
    void compactOutputHasNoWhiteSpaceAndStreamsGetTheSameBytes() {
        Invoice invoice = SampleInvoices.valid().get("standard");

        String compact = UblWriter.create().indent(false).toXml(invoice);
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        UblWriter.create().write(invoice, out);

        assertThat(compact).doesNotContain("\n  ").contains("<Invoice xmlns=");
        assertThat(out.toByteArray()).isEqualTo(UblWriter.create().indent(true).toBytes(invoice));
        assertThat(new String(out.toByteArray(), StandardCharsets.UTF_8)).contains("\n  <cbc:ID>");
    }

    @Test
    void argumentsMustNotBeNull() {
        assertThatThrownBy(() -> UblWriter.create().toBytes(null)).isInstanceOf(NullPointerException.class);
        assertThatThrownBy(() -> UblWriter.create().write(SampleInvoices.everything(), null))
                .isInstanceOf(NullPointerException.class);
    }
}
