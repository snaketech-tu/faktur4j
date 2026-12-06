package eu.snaketech.faktur4j.core.samples;

import eu.snaketech.faktur4j.core.calc.InvoiceCalculator;
import eu.snaketech.faktur4j.core.model.AdditionalDocument;
import eu.snaketech.faktur4j.core.model.Attachment;
import eu.snaketech.faktur4j.core.model.Buyer;
import eu.snaketech.faktur4j.core.model.Contact;
import eu.snaketech.faktur4j.core.model.CreditTransfer;
import eu.snaketech.faktur4j.core.model.DeliveryInformation;
import eu.snaketech.faktur4j.core.model.DirectDebit;
import eu.snaketech.faktur4j.core.model.DocumentAllowanceCharge;
import eu.snaketech.faktur4j.core.model.DocumentTotals;
import eu.snaketech.faktur4j.core.model.ElectronicAddress;
import eu.snaketech.faktur4j.core.model.Identifier;
import eu.snaketech.faktur4j.core.model.Invoice;
import eu.snaketech.faktur4j.core.model.InvoiceLine;
import eu.snaketech.faktur4j.core.model.InvoiceNote;
import eu.snaketech.faktur4j.core.model.ItemAttribute;
import eu.snaketech.faktur4j.core.model.ItemClassification;
import eu.snaketech.faktur4j.core.model.ItemInformation;
import eu.snaketech.faktur4j.core.model.LineAllowanceCharge;
import eu.snaketech.faktur4j.core.model.LineSubtype;
import eu.snaketech.faktur4j.core.model.LineVatInformation;
import eu.snaketech.faktur4j.core.model.LogisticsServiceCharge;
import eu.snaketech.faktur4j.core.model.MimeCode;
import eu.snaketech.faktur4j.core.model.Payee;
import eu.snaketech.faktur4j.core.model.PaymentCard;
import eu.snaketech.faktur4j.core.model.PaymentInstructions;
import eu.snaketech.faktur4j.core.model.Period;
import eu.snaketech.faktur4j.core.model.PostalAddress;
import eu.snaketech.faktur4j.core.model.PrecedingInvoiceReference;
import eu.snaketech.faktur4j.core.model.PriceDetails;
import eu.snaketech.faktur4j.core.model.ProcessControl;
import eu.snaketech.faktur4j.core.model.Seller;
import eu.snaketech.faktur4j.core.model.SellerTaxRepresentative;
import eu.snaketech.faktur4j.core.model.Specification;
import eu.snaketech.faktur4j.core.model.ThirdPartyPayment;
import eu.snaketech.faktur4j.core.model.VatBreakdown;
import eu.snaketech.faktur4j.core.model.VatCategory;
import eu.snaketech.faktur4j.core.model.VatPointDateCode;
import eu.snaketech.faktur4j.core.types.Amount;
import eu.snaketech.faktur4j.core.types.CurrencyCode;
import eu.snaketech.faktur4j.core.types.Percentage;
import eu.snaketech.faktur4j.core.types.Quantity;
import eu.snaketech.faktur4j.core.types.UnitPrice;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Sample invoices shared by the tests of all modules.
 *
 * <p>The invoices of {@link #valid()} pass the business rules of XRechnung 3.0 and are the ones
 * that the build checks with the official validators. {@link #everything()} sets every business
 * term of the model, to test that a reader and a writer lose nothing; it is not a valid invoice.
 */
public final class SampleInvoices {

    private SampleInvoices() {
    }

    /**
     * Returns the valid XRechnung samples by name; the names are usable as file names.
     *
     * @return a new map in a fixed order
     */
    public static Map<String, Invoice> valid() {
        Map<String, Invoice> samples = new LinkedHashMap<>();
        samples.put("standard", standard());
        samples.put("mixed-rates-allowances-charges", mixedRates());
        samples.put("credit-note", creditNote());
        samples.put("reverse-charge", reverseCharge());
        samples.put("intra-community-supply", intraCommunitySupply());
        samples.put("exempt-direct-debit", exemptWithDirectDebit());
        samples.put("not-subject-to-vat", notSubjectToVat());
        samples.put("corrected-invoice-prepaid", correctedPrepaid());
        samples.put("vat-point-date-two-rates", vatPointDateTwoRates());
        samples.put("gross-price-without-discount", grossPriceWithoutDiscount());
        return samples;
    }

    /** One standard rated line, paid by SEPA credit transfer: the smallest valid XRechnung. */
    public static Invoice standard() {
        return calculated(header("2026-1001").addLine(line("1", "2", "50.00", "H87", VatCategory.STANDARD_RATE, "19")));
    }

    /** Two VAT rates, a document level allowance and charge, line allowances and many optional terms. */
    public static Invoice mixedRates() {
        Invoice.Builder invoice = header("2026-1002")
                .paymentDueDate(LocalDate.of(2027, 1, 3))
                .paymentTerms("#SKONTO#TAGE=14#PROZENT=2.00#\nZahlbar innerhalb von 30 Tagen ohne Abzug.\n")
                .projectReference("PRJ-7")
                .contractReference("V-2026-15")
                .purchaseOrderReference("PO-4711")
                .salesOrderReference("SO-815")
                .receivingAdviceReference("RA-22")
                .despatchAdviceReference("DA-23")
                .tenderOrLotReference("LOT-3")
                .invoicedObjectIdentifier(Identifier.of("DE-METER-0815", "AAK"))
                .buyerAccountingReference("KST-4000")
                .addNote(InvoiceNote.of("Es gelten unsere allgemeinen Geschäftsbedingungen.", "AAI"))
                .addNote(InvoiceNote.of("Vielen Dank für Ihren Auftrag & bis bald <Team Vertrieb>"))
                .delivery(DeliveryInformation.builder()
                        .deliverToPartyName("Lager Süd")
                        .deliverToLocationIdentifier(Identifier.of("4000001987658", "0088"))
                        .actualDeliveryDate(LocalDate.of(2026, 11, 28))
                        .invoicingPeriod(Period.of(LocalDate.of(2026, 11, 1), LocalDate.of(2026, 11, 30)))
                        .deliverToAddress(address("Rampe 4", "80331", "München", "DE"))
                        .build())
                .payee(Payee.builder()
                        .name("Factoring AG")
                        .identifier(Identifier.of("4000001123469", "0088"))
                        .legalRegistrationIdentifier(Identifier.of("HRB 99999", "0204"))
                        .build())
                .addAllowance(DocumentAllowanceCharge.builder()
                        .percentage(Percentage.of("2"))
                        .baseAmount(Amount.of("500.00"))
                        .amount(Amount.of("10.00"))
                        .vatCategory(VatCategory.STANDARD_RATE)
                        .vatRate(Percentage.of("19"))
                        .reason("Treuerabatt")
                        .reasonCode("95")
                        .build())
                .addCharge(DocumentAllowanceCharge.builder()
                        .amount(Amount.of("15.50"))
                        .vatCategory(VatCategory.STANDARD_RATE)
                        .vatRate(Percentage.of("19"))
                        .reason("Fracht")
                        .reasonCode("FC")
                        .build())
                .addAdditionalDocument(AdditionalDocument.builder()
                        .reference("Stundenzettel-11")
                        .description("Leistungsnachweis")
                        .attachment(Attachment.of("Datum;Stunden\n2026-11-03;8\n".getBytes(StandardCharsets.UTF_8),
                                MimeCode.CSV, "stundenzettel.csv"))
                        .build())
                .addAdditionalDocument(AdditionalDocument.builder()
                        .reference("Lieferschein-23")
                        .externalLocation("https://seller.example/docs/da-23.pdf")
                        .build())
                .addLine(InvoiceLine.builder()
                        .identifier("1")
                        .note("Lieferung frei Haus")
                        .objectIdentifier(Identifier.of("OBJ-1", "AAK"))
                        .quantity(Quantity.of("10"))
                        .unitCode("H87")
                        .orderLineReference("10")
                        .buyerAccountingReference("KST-4001")
                        .period(Period.of(LocalDate.of(2026, 11, 1), LocalDate.of(2026, 11, 15)))
                        .addAllowance(LineAllowanceCharge.builder()
                                .amount(Amount.of("20.00"))
                                .reason("Mengenrabatt")
                                .reasonCode("95")
                                .build())
                        .addCharge(LineAllowanceCharge.builder()
                                .amount(Amount.of("5.00"))
                                .reason("Verpackung")
                                .reasonCode("ABL")
                                .build())
                        .price(PriceDetails.builder()
                                .netPrice(UnitPrice.of("50.00"))
                                .discount(UnitPrice.of("5.00"))
                                .grossPrice(UnitPrice.of("55.00"))
                                .baseQuantity(Quantity.of("1"))
                                .baseQuantityUnitCode("H87")
                                .build())
                        .vat(LineVatInformation.of(VatCategory.STANDARD_RATE, Percentage.of("19")))
                        .item(ItemInformation.builder()
                                .name("Bürostuhl Modell »Ergo«")
                                .description("Drehstuhl, höhenverstellbar")
                                .sellersIdentifier("ERGO-1")
                                .buyersIdentifier("B-7788")
                                .standardIdentifier(Identifier.of("4012345678901", "0160"))
                                .addClassification(ItemClassification.of("39111500", "TST", "19.05"))
                                .originCountry("DE")
                                .addAttribute(ItemAttribute.of("Farbe", "Schwarz"))
                                .addAttribute(ItemAttribute.of("Material", "Stoff"))
                                .build())
                        .build())
                .addLine(line("2", "3.5", "12.345", "KGM", VatCategory.STANDARD_RATE, "7"))
                .addLine(line("3", "1", "0.00", "H87", VatCategory.STANDARD_RATE, "7"));
        return calculated(invoice);
    }

    /** A credit note that refers to the invoice it corrects. */
    public static Invoice creditNote() {
        return calculated(header("2026-1003")
                .typeCode("381")
                .addPrecedingInvoice(PrecedingInvoiceReference.of("2026-1001", LocalDate.of(2026, 12, 4)))
                .addLine(line("1", "1", "50.00", "H87", VatCategory.STANDARD_RATE, "19")));
    }

    /** A reverse charge invoice to a buyer in another member state. */
    public static Invoice reverseCharge() {
        return calculated(withForeignBuyer(header("2026-1004"))
                .addVatBreakdown(reason(VatCategory.REVERSE_CHARGE, "Reverse charge", "VATEX-EU-AE"))
                .addLine(line("1", "8", "120.00", "HUR", VatCategory.REVERSE_CHARGE, "0")));
    }

    /** An intra-community supply with its delivery. */
    public static Invoice intraCommunitySupply() {
        return calculated(withForeignBuyer(header("2026-1005"))
                .delivery(DeliveryInformation.builder()
                        .actualDeliveryDate(LocalDate.of(2026, 12, 1))
                        .deliverToAddress(address("Hauptstraße 1", "1010", "Wien", "AT"))
                        .build())
                .addVatBreakdown(reason(VatCategory.INTRA_COMMUNITY_SUPPLY, "Intra-community supply", "VATEX-EU-IC"))
                .addLine(line("1", "4", "250.00", "H87", VatCategory.INTRA_COMMUNITY_SUPPLY, "0")));
    }

    /** An exempt invoice collected by SEPA direct debit. */
    public static Invoice exemptWithDirectDebit() {
        return calculated(header("2026-1006")
                .paymentInstructions(PaymentInstructions.builder()
                        .paymentMeansTypeCode("59")
                        .paymentMeansText("SEPA-Lastschrift")
                        .remittanceInformation("2026-1006")
                        .directDebit(DirectDebit.builder()
                                .mandateReference("MANDAT-2026-17")
                                .creditorIdentifier("DE98ZZZ09999999999")
                                .debitedAccountIdentifier("DE75512108001245126199")
                                .build())
                        .build())
                .addVatBreakdown(reason(VatCategory.EXEMPT, "Steuerfrei nach § 4 Nr. 21 UStG", null))
                .addLine(line("1", "1", "480.00", "H87", VatCategory.EXEMPT, "0")));
    }

    /** An invoice that is not subject to VAT, from a seller without VAT identifier. */
    public static Invoice notSubjectToVat() {
        Invoice.Builder invoice = header("2026-1007");
        Invoice base = invoice.build();
        return calculated(invoice
                .seller(base.seller().toBuilder().vatIdentifier(null).taxRegistrationIdentifier(null)
                        .legalRegistrationIdentifier(Identifier.of("HRB 12345", "0204")).build())
                .buyer(base.buyer().toBuilder().vatIdentifier(null).build())
                .addVatBreakdown(reason(VatCategory.NOT_SUBJECT_TO_VAT, "Nicht steuerbar", null))
                .addLine(line("1", "1", "99.90", "H87", VatCategory.NOT_SUBJECT_TO_VAT, null)));
    }

    /** A corrected invoice with an amount already paid, a rounding amount and a card payment. */
    public static Invoice correctedPrepaid() {
        return calculated(header("2026-1008")
                .typeCode("384")
                .addPrecedingInvoice(PrecedingInvoiceReference.of("2026-0999"))
                .paymentInstructions(PaymentInstructions.builder()
                        .paymentMeansTypeCode("48")
                        .paymentCard(PaymentCard.of("5299004242", "Erika Mustermann"))
                        .build())
                .totals(DocumentTotals.builder().paidAmount(Amount.of("100.00")).roundingAmount(Amount.of("0.01"))
                        .build())
                .addLine(line("1", "3", "33.33", "H87", VatCategory.STANDARD_RATE, "19")));
    }

    /** A VAT point date with two VAT rates: CII allows the date in one VAT breakdown only. */
    public static Invoice vatPointDateTwoRates() {
        return calculated(header("2026-1009")
                .vatPointDate(LocalDate.of(2026, 11, 30))
                .addLine(line("1", "2", "50.00", "H87", VatCategory.STANDARD_RATE, "19"))
                .addLine(line("2", "4", "2.50", "H87", VatCategory.STANDARD_RATE, "7")));
    }

    /** A gross price without a price discount: UBL needs a discount amount anyway, written as zero. */
    public static Invoice grossPriceWithoutDiscount() {
        return calculated(header("2026-1010")
                .addLine(InvoiceLine.builder()
                        .identifier("1")
                        .quantity(Quantity.of("3"))
                        .unitCode("H87")
                        .price(PriceDetails.builder()
                                .netPrice(UnitPrice.of("12.50"))
                                .grossPrice(UnitPrice.of("12.50"))
                                .build())
                        .vat(LineVatInformation.of(VatCategory.STANDARD_RATE, Percentage.of("19")))
                        .item(ItemInformation.builder().name("Artikel 1").build())
                        .build()));
    }

    /**
     * Returns an invoice in which every business term and group of the model is set. It breaks
     * several business rules (it has, for example, three kinds of payment at once).
     */
    public static Invoice everything() {
        return Invoice.builder()
                .number("INV-1")
                .issueDate(LocalDate.of(2026, 12, 1))
                .typeCode("380")
                .currency(CurrencyCode.EUR)
                .vatAccountingCurrency(CurrencyCode.of("SEK"))
                .vatPointDate(LocalDate.of(2026, 12, 2))
                .vatPointDateCode(VatPointDateCode.DELIVERY_DATE)
                .paymentDueDate(LocalDate.of(2026, 12, 31))
                .buyerReference("04011000-12345-34")
                .projectReference("PROJ-11")
                .contractReference("CON-12")
                .purchaseOrderReference("PO-13")
                .salesOrderReference("SO-14")
                .receivingAdviceReference("RA-15")
                .despatchAdviceReference("DA-16")
                .tenderOrLotReference("LOT-17")
                .invoicedObjectIdentifier(Identifier.of("OBJ-18", "AWV"))
                .buyerAccountingReference("ACC-19")
                .paymentTerms("30 days net")
                .addNote(InvoiceNote.of("Thank you", "AAI"))
                .addNote(InvoiceNote.of("Second note"))
                .processControl(ProcessControl.of(Specification.EN16931, Specification.PEPPOL_BILLING_PROCESS))
                .addPrecedingInvoice(PrecedingInvoiceReference.of("INV-0", LocalDate.of(2026, 11, 1)))
                .addPrecedingInvoice(PrecedingInvoiceReference.of("INV-00"))
                .seller(Seller.builder()
                        .name("Seller GmbH")
                        .tradingName("Seller")
                        .addIdentifier(Identifier.of("S-29"))
                        .addIdentifier(Identifier.of("4000001123452", "0088"))
                        .legalRegistrationIdentifier(Identifier.of("HRB 12345", "0204"))
                        .vatIdentifier("DE123456789")
                        .taxRegistrationIdentifier("12/345/67890")
                        .additionalLegalInformation("Managing director: A. Person")
                        .electronicAddress(ElectronicAddress.of("billing@seller.example", "EM"))
                        .postalAddress(fullAddress("Seller street 1", "DE"))
                        .contact(contact("Sales"))
                        .build())
                .buyer(Buyer.builder()
                        .name("Buyer AG")
                        .tradingName("Buyer")
                        .identifier(Identifier.of("B-46", "0088"))
                        .legalRegistrationIdentifier(Identifier.of("FN 123", "0204"))
                        .vatIdentifier("ATU12345678")
                        .electronicAddress(ElectronicAddress.of("991-1234512345-06", "0204"))
                        .postalAddress(fullAddress("Buyer street 2", "AT"))
                        .contact(contact("Purchasing"))
                        .build())
                .payee(Payee.builder()
                        .name("Factoring Ltd")
                        .identifier(Identifier.of("P-60", "0088"))
                        .legalRegistrationIdentifier(Identifier.of("P-61", "0204"))
                        .build())
                .sellerTaxRepresentative(SellerTaxRepresentative.builder()
                        .name("Tax Rep BV")
                        .vatIdentifier("NL123456789B01")
                        .postalAddress(fullAddress("Rep street 3", "NL"))
                        .build())
                .delivery(DeliveryInformation.builder()
                        .deliverToPartyName("Warehouse")
                        .deliverToLocationIdentifier(Identifier.of("LOC-71", "0088"))
                        .actualDeliveryDate(LocalDate.of(2026, 11, 30))
                        .invoicingPeriod(Period.of(LocalDate.of(2026, 11, 1), LocalDate.of(2026, 11, 30)))
                        .deliverToAddress(fullAddress("Dock 4", "DE"))
                        .build())
                .paymentInstructions(PaymentInstructions.builder()
                        .paymentMeansTypeCode("58")
                        .paymentMeansText("SEPA credit transfer")
                        .remittanceInformation("INV-1")
                        .addCreditTransfer(CreditTransfer.builder()
                                .accountIdentifier("DE02120300000000202051")
                                .accountName("Seller GmbH")
                                .serviceProviderIdentifier("BYLADEM1001")
                                .build())
                        .addCreditTransfer(CreditTransfer.builder()
                                .accountIdentifier("12345-678")
                                .accountName("Seller GmbH, second account")
                                .build())
                        .paymentCard(PaymentCard.of("1234", "A. Holder"))
                        .directDebit(DirectDebit.builder()
                                .mandateReference("MANDATE-89")
                                .creditorIdentifier("DE98ZZZ09999999999")
                                .debitedAccountIdentifier("DE75512108001245126199")
                                .build())
                        .build())
                .addAllowance(DocumentAllowanceCharge.builder()
                        .amount(Amount.of("10"))
                        .baseAmount(Amount.of("100"))
                        .percentage(Percentage.of("10"))
                        .vatCategory(VatCategory.STANDARD_RATE)
                        .vatRate(Percentage.of("19"))
                        .reason("Discount")
                        .reasonCode("95")
                        .build())
                .addCharge(DocumentAllowanceCharge.builder()
                        .amount(Amount.of("5"))
                        .baseAmount(Amount.of("50"))
                        .percentage(Percentage.of("10"))
                        .vatCategory(VatCategory.STANDARD_RATE)
                        .vatRate(Percentage.of("19"))
                        .reason("Freight")
                        .reasonCode("FC")
                        .build())
                .totals(DocumentTotals.builder()
                        .sumOfLineNetAmounts(Amount.of("100"))
                        .sumOfAllowances(Amount.of("10"))
                        .sumOfCharges(Amount.of("5"))
                        .totalWithoutVat(Amount.of("95"))
                        .totalVat(Amount.of("18.05"))
                        .totalVatInAccountingCurrency(Amount.of("200.00"))
                        .totalWithVat(Amount.of("113.05"))
                        .paidAmount(Amount.of("13.05"))
                        .roundingAmount(Amount.of("0.00"))
                        .amountDueForPayment(Amount.of("100"))
                        .build())
                .addVatBreakdown(VatBreakdown.builder()
                        .taxableAmount(Amount.of("95"))
                        .taxAmount(Amount.of("18.05"))
                        .category(VatCategory.STANDARD_RATE)
                        .rate(Percentage.of("19"))
                        .exemptionReason("None")
                        .exemptionReasonCode("VATEX-EU-79-C")
                        .build())
                .addAdditionalDocument(AdditionalDocument.builder()
                        .reference("TIMESHEET-1")
                        .description("Timesheet")
                        .externalLocation("https://example.com/timesheet.pdf")
                        .attachment(Attachment.of("hours".getBytes(StandardCharsets.US_ASCII), MimeCode.CSV,
                                "timesheet.csv"))
                        .build())
                .addLine(InvoiceLine.builder()
                        .identifier("1")
                        .note("Line note")
                        .objectIdentifier(Identifier.of("OBJ-128", "AWV"))
                        .quantity(Quantity.of("2"))
                        .unitCode("C62")
                        .netAmount(Amount.of("100"))
                        .orderLineReference("PO-13/1")
                        .buyerAccountingReference("ACC-133")
                        .period(Period.of(LocalDate.of(2026, 11, 1), LocalDate.of(2026, 11, 15)))
                        .addAllowance(LineAllowanceCharge.builder()
                                .amount(Amount.of("1"))
                                .baseAmount(Amount.of("10"))
                                .percentage(Percentage.of("10"))
                                .reason("Line discount")
                                .reasonCode("95")
                                .build())
                        .addCharge(LineAllowanceCharge.builder()
                                .amount(Amount.of("1"))
                                .baseAmount(Amount.of("10"))
                                .percentage(Percentage.of("10"))
                                .reason("Packing")
                                .reasonCode("ABL")
                                .build())
                        .price(PriceDetails.builder()
                                .netPrice(UnitPrice.of("50"))
                                .discount(UnitPrice.of("5"))
                                .grossPrice(UnitPrice.of("55"))
                                .baseQuantity(Quantity.of("1"))
                                .baseQuantityUnitCode("C62")
                                .build())
                        .vat(LineVatInformation.of(VatCategory.STANDARD_RATE, Percentage.of("19")))
                        .item(ItemInformation.builder()
                                .name("Widget")
                                .description("A blue widget")
                                .sellersIdentifier("W-1")
                                .buyersIdentifier("B-W-1")
                                .standardIdentifier(Identifier.of("4012345678901", "0160"))
                                .addClassification(ItemClassification.of("30192000", "STI", "2008"))
                                .addClassification(ItemClassification.of("43211500", "TST"))
                                .originCountry("CN")
                                .addAttribute(ItemAttribute.of("Colour", "Blue"))
                                .build())
                        .build())
                .addLine(InvoiceLine.builder()
                        .identifier("2")
                        .quantity(Quantity.of("1"))
                        .unitCode("C62")
                        .netAmount(Amount.of("0"))
                        .price(PriceDetails.builder().netPrice(UnitPrice.of("0")).build())
                        .vat(LineVatInformation.of(VatCategory.NOT_SUBJECT_TO_VAT))
                        .item(ItemInformation.builder().name("Sample").build())
                        .build())
                .build();
    }

    /**
     * A Factur-X EXTENDED invoice with sub-lines and a logistics service charge: a GROUP line
     * with two DETAIL lines under it, an INFORMATION line, and a freight charge at 7 %. Only the
     * detail lines and the charge count in the totals. It is not in {@link #valid()}, since only
     * CII in the profile EXTENDED can hold it.
     *
     * @return the calculated invoice
     */
    public static Invoice extendedSubLines() {
        InvoiceLine group = InvoiceLine.builder()
                .identifier("1")
                .subtype(LineSubtype.GROUP)
                .quantity(Quantity.of("1"))
                .unitCode("C62")
                .netAmount(Amount.of("150.00"))
                .item(ItemInformation.builder().name("Büroset").build())
                .build();
        InvoiceLine info = InvoiceLine.builder()
                .identifier("1.3")
                .parentIdentifier("1")
                .subtype(LineSubtype.INFORMATION)
                .note("Aufbau inklusive")
                .item(ItemInformation.builder().name("Hinweis").build())
                .build();
        return calculated(header("2026-1101")
                .processControl(ProcessControl.of(Specification.FACTUR_X_EXTENDED))
                .paymentDueDate(LocalDate.of(2027, 1, 3))
                .addLine(group)
                .addLine(line("1.1", "1", "100.00", "H87", VatCategory.STANDARD_RATE, "19").toBuilder()
                        .parentIdentifier("1").subtype(LineSubtype.DETAIL).build())
                .addLine(line("1.2", "2", "25.00", "H87", VatCategory.STANDARD_RATE, "19").toBuilder()
                        .parentIdentifier("1").subtype(LineSubtype.DETAIL).build())
                .addLine(info)
                .addLine(line("2", "3", "10.00", "H87", VatCategory.STANDARD_RATE, "7"))
                .addLogisticsServiceCharge(LogisticsServiceCharge.of("Fracht", Amount.of("12.50"),
                        VatCategory.STANDARD_RATE, Percentage.of("7"))));
    }

    /**
     * An XRechnung extension invoice (UBL only): line 2 is broken down into the sub invoice lines 2.1
     * and 2.2, and 2.2 again into 2.2.1, and a health insurer pays 50.00 of it (BG-DEX-09). Only the
     * top-level lines count, so BT-106 is 485.00 + 43.21 + 0.00 and the amount due is raised by the
     * third party payment.
     *
     * @return the calculated invoice
     */
    public static Invoice xrechnungExtension() {
        Invoice rich = mixedRates();
        List<InvoiceLine> lines = new ArrayList<>(rich.lines());
        lines.add(2, line("2.1", "2", "12.345", "KGM", VatCategory.STANDARD_RATE, "7").toBuilder()
                .parentIdentifier("2").build());
        lines.add(3, line("2.2", "1.5", "12.345", "KGM", VatCategory.STANDARD_RATE, "7").toBuilder()
                .parentIdentifier("2").build());
        lines.add(4, line("2.2.1", "1.5", "12.345", "KGM", VatCategory.STANDARD_RATE, "7").toBuilder()
                .parentIdentifier("2.2").build());
        return calculated(rich.toBuilder()
                .processControl(ProcessControl.of(Specification.XRECHNUNG_3_0_EXTENSION,
                        Specification.PEPPOL_BILLING_PROCESS))
                .lines(lines)
                .addThirdPartyPayment(ThirdPartyPayment.of("GKV", Amount.of("50.00"), "Anteil der Krankenkasse")));
    }

    /** The header of a valid XRechnung without lines: a German seller and buyer, SEPA credit transfer. */
    public static Invoice.Builder header(String number) {
        return Invoice.builder()
                .number(number)
                .issueDate(LocalDate.of(2026, 12, 4))
                .typeCode("380")
                .currency(CurrencyCode.EUR)
                .buyerReference("04011000-12345-03")
                .processControl(ProcessControl.of(Specification.XRECHNUNG_3_0, Specification.PEPPOL_BILLING_PROCESS))
                .delivery(DeliveryInformation.builder().actualDeliveryDate(LocalDate.of(2026, 12, 1)).build())
                .seller(Seller.builder()
                        .name("Muster Büromöbel GmbH")
                        .vatIdentifier("DE123456789")
                        .legalRegistrationIdentifier(Identifier.of("HRB 12345", "0204"))
                        .electronicAddress(ElectronicAddress.of("rechnung@seller.example", "EM"))
                        .postalAddress(address("Musterstraße 1", "10115", "Berlin", "DE"))
                        .contact(Contact.builder()
                                .contactPoint("Vertrieb")
                                .telephone("+49 30 1234567")
                                .email("vertrieb@seller.example")
                                .build())
                        .build())
                .buyer(Buyer.builder()
                        .name("Stadtverwaltung Beispielstadt")
                        .vatIdentifier("DE987654321")
                        .electronicAddress(ElectronicAddress.of("04011000-12345-03", "0204"))
                        .postalAddress(address("Rathausplatz 1", "50667", "Köln", "DE"))
                        .build())
                .paymentInstructions(PaymentInstructions.builder()
                        .paymentMeansTypeCode("58")
                        .remittanceInformation(number)
                        .addCreditTransfer(CreditTransfer.builder()
                                .accountIdentifier("DE02120300000000202051")
                                .accountName("Muster Büromöbel GmbH")
                                .serviceProviderIdentifier("BYLADEM1001")
                                .build())
                        .build());
    }

    /** A line without net amount, which the calculator fills in; a {@code null} rate means none. */
    public static InvoiceLine line(String id, String quantity, String price, String unit, VatCategory category,
            String rate) {
        return InvoiceLine.builder()
                .identifier(id)
                .quantity(Quantity.of(quantity))
                .unitCode(unit)
                .price(PriceDetails.builder().netPrice(UnitPrice.of(price)).build())
                .vat(rate == null ? LineVatInformation.of(category)
                        : LineVatInformation.of(category, Percentage.of(rate)))
                .item(ItemInformation.builder().name("Artikel " + id).build())
                .build();
    }

    /** Fills in the totals and the VAT breakdown. */
    public static Invoice calculated(Invoice.Builder invoice) {
        return InvoiceCalculator.en16931().calculate(invoice.build());
    }

    private static Invoice.Builder withForeignBuyer(Invoice.Builder invoice) {
        return invoice.buyer(Buyer.builder()
                .name("Beispiel Handels GmbH")
                .vatIdentifier("ATU12345678")
                .electronicAddress(ElectronicAddress.of("einkauf@buyer.example", "EM"))
                .postalAddress(address("Hauptstraße 1", "1010", "Wien", "AT"))
                .build());
    }

    /** A breakdown that only carries the exemption reason; the calculator fills in the amounts. */
    private static VatBreakdown reason(VatCategory category, String reason, String reasonCode) {
        return VatBreakdown.builder()
                .category(category)
                .rate(category.equals(VatCategory.NOT_SUBJECT_TO_VAT) ? null : Percentage.ZERO)
                .exemptionReason(reason)
                .exemptionReasonCode(reasonCode)
                .build();
    }

    private static PostalAddress address(String line, String postCode, String city, String country) {
        return PostalAddress.builder().addressLine1(line).postCode(postCode).city(city).countryCode(country).build();
    }

    private static PostalAddress fullAddress(String line1, String country) {
        return PostalAddress.builder()
                .addressLine1(line1)
                .addressLine2("Building A")
                .addressLine3("Floor 3")
                .city("City")
                .postCode("12345")
                .countrySubdivision("Region")
                .countryCode(country)
                .build();
    }

    private static Contact contact(String point) {
        return Contact.builder().contactPoint(point).telephone("+49 30 1234").email("mail@example.com").build();
    }
}
