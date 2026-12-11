package eu.snaketech.faktur4j.core.samples;

import static eu.snaketech.faktur4j.core.samples.SampleInvoices.calculated;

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
import eu.snaketech.faktur4j.core.model.Profile;
import eu.snaketech.faktur4j.core.model.Seller;
import eu.snaketech.faktur4j.core.model.SellerTaxRepresentative;
import eu.snaketech.faktur4j.core.model.Specification;
import eu.snaketech.faktur4j.core.model.Syntax;
import eu.snaketech.faktur4j.core.model.ThirdPartyPayment;
import eu.snaketech.faktur4j.core.model.VatBreakdown;
import eu.snaketech.faktur4j.core.model.VatCategory;
import eu.snaketech.faktur4j.core.model.VatPointDateCode;
import eu.snaketech.faktur4j.core.rules.Severity;
import eu.snaketech.faktur4j.core.types.Amount;
import eu.snaketech.faktur4j.core.types.CurrencyCode;
import eu.snaketech.faktur4j.core.types.Percentage;
import eu.snaketech.faktur4j.core.types.Quantity;
import eu.snaketech.faktur4j.core.types.UnitPrice;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.function.UnaryOperator;

/**
 * One {@link RuleCase} for every rule identifier that the business rules of faktur4j can report.
 *
 * <p>The rules of EN16931 (BR, BR-CO, BR-CL and the VAT category rules) are listed for the profile
 * EN16931; the rules of XRechnung (BR-DE, the Peppol rules and BR-TMP-2) for XRECHNUNG; the names
 * that only the Factur-X profiles use (BR-AF and BR-AG for the categories L and M, and the BR-FXEXT
 * rules and BR-CO-25 of EXTENDED) for BASIC and EXTENDED. The test {@code EveryRuleTest} checks
 * that this list and the rule identifiers in the code are the same.
 *
 * <p>The passing invoices of EN16931 and XRECHNUNG are valid XRechnung invoices, so that the
 * official validator can check both invoices of a case.
 */
public final class RuleCases {

    private static final List<RuleCase> ALL = Collections.unmodifiableList(new RuleCases().build());

    private final List<RuleCase> cases = new ArrayList<>();

    private RuleCases() {
    }

    /**
     * Returns every case, in a fixed order.
     *
     * @return an unmodifiable list
     */
    public static List<RuleCase> all() {
        return ALL;
    }

    private List<RuleCase> build() {
        header();
        parties();
        lines();
        allowancesAndCharges();
        totalsAndBreakdown();
        payment();
        documentsAndDelivery();
        codeLists();
        for (Category category : Category.values()) {
            category(category, Profile.EN16931, "BR-" + category.prefix + "-");
        }
        category(Category.IP, Profile.BASIC, "BR-AF-");
        category(Category.IG, Profile.BASIC, "BR-AG-");
        categoryExtras();
        syntaxRules();
        extended();
        xrechnung();
        peppol();
        xrechnungExtension();
        cleanVehicles();
        Invoice subLine = line(rich(), 0, l -> l.subtype(LineSubtype.DETAIL));
        error("PROFILE-01", Profile.EN16931, "a line subtype, which only EXTENDED has", rich(), subLine);
        warning("PROFILE-01", Profile.XRECHNUNG, "a line subtype, which only EXTENDED has", rich(), subLine);
        return cases;
    }

    // ---------------------------------------------------------------- EN16931: BR-01 to BR-65 and BR-CO

    private void header() {
        Invoice rich = rich();
        en("BR-01", "no specification identifier", rich, with(rich, b -> b.processControl(null)));
        en("BR-02", "no invoice number", rich, with(rich, b -> b.number(null)));
        en("BR-03", "no issue date", rich, with(rich, b -> b.issueDate(null)));
        en("BR-04", "no invoice type code", rich, with(rich, b -> b.typeCode(null)));
        en("BR-05", "no currency code", rich, with(rich, b -> b.currency(null)));
        en("BR-16", "no invoice line", rich, with(rich, b -> b.lines(Collections.<InvoiceLine>emptyList())));
        Invoice preceding = withPreceding();
        en("BR-55", "a preceding invoice reference without number", preceding,
                with(preceding, b -> b.precedingInvoices(Collections.singletonList(PrecedingInvoiceReference.of(" ")))));
        Invoice pointDate = calculated(rich.toBuilder().vatPointDate(LocalDate.of(2026, 11, 30)));
        en("BR-CO-03", "both a VAT point date and a VAT point date code", pointDate,
                with(pointDate, b -> b.vatPointDateCode(VatPointDateCode.INVOICE_DATE)));
        en("BR-29", "an invoicing period that ends before it starts", rich, delivery(rich,
                d -> d.invoicingPeriod(Period.of(LocalDate.of(2026, 11, 30), LocalDate.of(2026, 11, 1)))));
        en("BR-CO-19", "an invoicing period without dates", rich, delivery(rich,
                d -> d.invoicingPeriod(Period.of(null, null))));
    }

    private void parties() {
        Invoice rich = rich();
        en("BR-06", "no seller name", rich, seller(rich, s -> s.name(null)));
        en("BR-07", "no buyer name", rich, buyer(rich, b -> b.name(null)));
        en("BR-08", "no seller postal address", rich, seller(rich, s -> s.postalAddress(null)));
        en("BR-09", "no seller country code", rich,
                seller(rich, s -> s.postalAddress(rich.seller().postalAddress().toBuilder().countryCode(null).build())));
        en("BR-10", "no buyer postal address", rich, buyer(rich, b -> b.postalAddress(null)));
        en("BR-11", "no buyer country code", rich,
                buyer(rich, b -> b.postalAddress(rich.buyer().postalAddress().toBuilder().countryCode(null).build())));
        en("BR-17", "a payee with the seller's name", rich, with(rich,
                b -> b.payee(rich.payee().toBuilder().name(rich.seller().name()).build())));
        Invoice represented = withTaxRepresentative();
        SellerTaxRepresentative representative = represented.sellerTaxRepresentative();
        en("BR-18", "a tax representative without name", represented,
                with(represented, b -> b.sellerTaxRepresentative(representative.toBuilder().name(null).build())));
        en("BR-19", "a tax representative without postal address", represented,
                with(represented, b -> b.sellerTaxRepresentative(representative.toBuilder().postalAddress(null).build())));
        en("BR-20", "a tax representative without country code", represented, with(represented,
                b -> b.sellerTaxRepresentative(representative.toBuilder().postalAddress(
                        representative.postalAddress().toBuilder().countryCode(null).build()).build())));
        en("BR-56", "a tax representative without VAT identifier", represented,
                with(represented, b -> b.sellerTaxRepresentative(representative.toBuilder().vatIdentifier(null).build())));
        en("BR-62", "a seller electronic address without scheme", rich,
                seller(rich, s -> s.electronicAddress(ElectronicAddress.of("rechnung@seller.example"))));
        en("BR-63", "a buyer electronic address without scheme", rich,
                buyer(rich, b -> b.electronicAddress(ElectronicAddress.of("04011000-12345-03"))));
        en("BR-CO-09", "a seller VAT identifier without country prefix", rich,
                seller(rich, s -> s.vatIdentifier("123456789")));
        en("BR-CO-26", "a seller without VAT, legal registration or seller identifier", rich,
                seller(rich, s -> s.vatIdentifier(null).legalRegistrationIdentifier(null)
                        .identifiers(Collections.<Identifier>emptyList()).taxRegistrationIdentifier("12/345/67890")));
        // An identifier with an empty value is not written, so it identifies no one.
        en("BR-CO-26", "empty", "a seller whose only identifiers have an empty value", rich,
                seller(rich, s -> s.vatIdentifier(null).legalRegistrationIdentifier(Identifier.of(""))
                        .identifiers(Collections.singletonList(Identifier.of("", "0088")))
                        .taxRegistrationIdentifier("12/345/67890")));
    }

    private void lines() {
        Invoice rich = rich();
        en("BR-21", "a line without identifier", rich, line(rich, 0, l -> l.identifier(null)));
        en("BR-22", "a line without quantity", rich, line(rich, 0, l -> l.quantity(null)));
        en("BR-23", "a line without unit code", rich, line(rich, 0, l -> l.unitCode(null)));
        en("BR-24", "a line without net amount", rich, line(rich, 0, l -> l.netAmount(null)));
        en("BR-25", "a line without item name", rich, item(rich, 0, i -> i.name(null)));
        en("BR-26", "a line without net price", rich, price(rich, 0, p -> p.netPrice(null)));
        en("BR-CO-04", "a line without VAT category", rich, line(rich, 0, l -> l.vat(null)));
        en("BR-30", "a line period that ends before it starts", rich,
                line(rich, 0, l -> l.period(Period.of(LocalDate.of(2026, 11, 15), LocalDate.of(2026, 11, 1)))));
        en("BR-CO-20", "a line period without dates", rich, line(rich, 0, l -> l.period(Period.of(null, null))));
        en("BR-54", "an item attribute without value", rich,
                item(rich, 0, i -> i.attributes(Collections.singletonList(ItemAttribute.of("Farbe")))));
        en("BR-64", "an item standard identifier without scheme", rich,
                item(rich, 0, i -> i.standardIdentifier(Identifier.of("4012345678901"))));
        en("BR-65", "an item classification without scheme", rich,
                item(rich, 0, i -> i.classifications(Collections.singletonList(ItemClassification.of("39111500")))));
    }

    private void allowancesAndCharges() {
        Invoice rich = rich();
        en("BR-31", "a document level allowance without amount", rich, allowance(rich, 0, a -> a.amount(null)));
        en("BR-32", "a document level allowance without VAT category", rich,
                allowance(rich, 0, a -> a.vatCategory(null)));
        Invoice noAllowanceReason = allowance(rich, 0, a -> a.reason(null).reasonCode(null));
        en("BR-33", "a document level allowance without reason", rich, noAllowanceReason);
        en("BR-CO-21", "a document level allowance without reason", rich, noAllowanceReason);
        en("BR-36", "a document level charge without amount", rich, charge(rich, 0, c -> c.amount(null)));
        en("BR-37", "a document level charge without VAT category", rich, charge(rich, 0, c -> c.vatCategory(null)));
        Invoice noChargeReason = charge(rich, 0, c -> c.reason(null).reasonCode(null));
        en("BR-38", "a document level charge without reason", rich, noChargeReason);
        en("BR-CO-22", "a document level charge without reason", rich, noChargeReason);
        en("BR-41", "a line allowance without amount", rich, lineAllowance(rich, 0, a -> a.amount(null)));
        Invoice noLineAllowanceReason = lineAllowance(rich, 0, a -> a.reason(null).reasonCode(null));
        en("BR-42", "a line allowance without reason", rich, noLineAllowanceReason);
        en("BR-CO-23", "a line allowance without reason", rich, noLineAllowanceReason);
        en("BR-43", "a line charge without amount", rich, lineCharge(rich, 0, c -> c.amount(null)));
        Invoice noLineChargeReason = lineCharge(rich, 0, c -> c.reason(null).reasonCode(null));
        en("BR-44", "a line charge without reason", rich, noLineChargeReason);
        en("BR-CO-24", "a line charge without reason", rich, noLineChargeReason);
    }

    private void totalsAndBreakdown() {
        Invoice rich = rich();
        DocumentTotals totals = rich.totals();
        en("BR-12", "no sum of line net amounts", rich, totals(rich, t -> t.sumOfLineNetAmounts(null)));
        en("BR-13", "no total without VAT", rich, totals(rich, t -> t.totalWithoutVat(null)));
        en("BR-14", "no total with VAT", rich, totals(rich, t -> t.totalWithVat(null)));
        en("BR-15", "no amount due for payment", rich, totals(rich, t -> t.amountDueForPayment(null)));
        en("BR-CO-10", "a sum of line net amounts 1.00 too high", rich,
                totals(rich, t -> t.sumOfLineNetAmounts(plus(totals.sumOfLineNetAmounts(), "1.00"))));
        en("BR-CO-11", "a sum of allowances 1.00 too high", rich,
                totals(rich, t -> t.sumOfAllowances(plus(totals.sumOfAllowances(), "1.00"))));
        en("BR-CO-12", "a sum of charges 1.00 too high", rich,
                totals(rich, t -> t.sumOfCharges(plus(totals.sumOfCharges(), "1.00"))));
        en("BR-CO-13", "a total without VAT 1.00 too high", rich,
                totals(rich, t -> t.totalWithoutVat(plus(totals.totalWithoutVat(), "1.00"))));
        en("BR-CO-14", "a VAT total 1.00 too high", rich,
                totals(rich, t -> t.totalVat(plus(totals.totalVat(), "1.00"))));
        en("BR-CO-15", "a total with VAT 1.00 too high", rich,
                totals(rich, t -> t.totalWithVat(plus(totals.totalWithVat(), "1.00"))));
        en("BR-CO-16", "an amount due 1.00 too high", rich,
                totals(rich, t -> t.amountDueForPayment(plus(totals.amountDueForPayment(), "1.00"))));
        en("BR-CO-17", "a VAT category tax amount 5.00 too high", rich,
                breakdown(rich, 0, v -> v.taxAmount(plus(rich.vatBreakdowns().get(0).taxAmount(), "5.00"))));
        en("BR-CO-18", "no VAT breakdown", rich, with(rich, b -> b.vatBreakdowns(Collections.<VatBreakdown>emptyList())));
        en("BR-45", "a VAT breakdown without taxable amount", rich, breakdown(rich, 0, v -> v.taxableAmount(null)));
        en("BR-46", "a VAT breakdown without tax amount", rich, breakdown(rich, 0, v -> v.taxAmount(null)));
        en("BR-47", "a VAT breakdown without category", rich, breakdown(rich, 0, v -> v.category(null)));
        en("BR-48", "a VAT breakdown without rate", rich, breakdown(rich, 0, v -> v.rate(null)));
        Invoice accounting = withAccountingCurrency();
        en("BR-53", "a VAT accounting currency without the VAT total in it", accounting,
                totals(accounting, t -> t.totalVatInAccountingCurrency(null)));
    }

    /**
     * Where the CEN artefacts for CII and UBL differ: UBL always needs the VAT total (BR-CO-15), and
     * CII refuses a VAT breakdown of a category that nothing uses (BR-x-01).
     */
    private void syntaxRules() {
        Invoice rich = rich();
        DocumentTotals totals = rich.totals();
        cases.add(new RuleCase("BR-CO-15", "ubl", Syntax.UBL, Profile.EN16931, Severity.ERROR,
                "no VAT total, and a total with VAT that equals the total without VAT, which CII accepts", rich,
                totals(rich, t -> t.totalVat(null).totalWithVat(totals.totalWithoutVat())
                        .amountDueForPayment(totals.amountDueForPayment().minus(totals.totalVat())))));
        cases.add(new RuleCase("BR-E-01", "unused", Syntax.CII, Profile.EN16931, Severity.ERROR,
                "a VAT breakdown of the category E that no line, allowance or charge uses, which UBL accepts", rich,
                with(rich, b -> b.addVatBreakdown(VatBreakdown.builder().category(VatCategory.EXEMPT)
                        .rate(Percentage.of("0")).taxableAmount(Amount.ZERO).taxAmount(Amount.ZERO)
                        .exemptionReason("Exemption reason").build()))));
    }

    private void payment() {
        Invoice rich = rich();
        en("BR-49", "payment instructions without payment means code", rich,
                payment(rich, p -> p.paymentMeansTypeCode(null)));
        en("BR-50", "a credit transfer without account", rich, payment(rich, p -> p.creditTransfers(
                Collections.singletonList(CreditTransfer.builder().accountName("Muster Büromöbel GmbH").build()))));
        en("BR-61", "a SEPA credit transfer without account", rich,
                payment(rich, p -> p.creditTransfers(Collections.<CreditTransfer>emptyList())));
        Invoice card = withCard();
        en("BR-51", "a card number with more than 10 characters", card,
                payment(card, p -> p.paymentCard(PaymentCard.of("5299001234564242", "Erika Mustermann"))));
    }

    private void documentsAndDelivery() {
        Invoice rich = rich();
        en("BR-52", "a supporting document without reference", rich, document(rich, 1, d -> d.reference(" ")));
        en("BR-57", "a deliver to address without country code", rich, delivery(rich,
                d -> d.deliverToAddress(rich.delivery().deliverToAddress().toBuilder().countryCode(null).build())));
    }

    private void codeLists() {
        Invoice rich = rich();
        en("BR-CL-01", "invoice type code 999", rich, with(rich, b -> b.typeCode("999")));
        en("BR-CL-04", "currency ABC", rich, with(rich, b -> b.currency(CurrencyCode.of("ABC"))));
        Invoice accounting = withAccountingCurrency();
        en("BR-CL-05", "VAT accounting currency ABC", accounting,
                with(accounting, b -> b.vatAccountingCurrency(CurrencyCode.of("ABC"))));
        en("BR-CL-07", "invoiced object scheme 9Q9", rich,
                with(rich, b -> b.invoicedObjectIdentifier(Identifier.of("DE-METER-0815", "9Q9"))));
        en("BR-CL-08", "note subject code 9Q9", rich,
                with(rich, b -> b.notes(Collections.singletonList(InvoiceNote.of("Hinweis", "9Q9")))));
        en("BR-CL-10", "payee identifier scheme X999", rich,
                with(rich, b -> b.payee(rich.payee().toBuilder().identifier(Identifier.of("4000001123469", "X999"))
                        .build())));
        en("BR-CL-11", "seller legal registration scheme X999", rich,
                seller(rich, s -> s.legalRegistrationIdentifier(Identifier.of("HRB 12345", "X999"))));
        en("BR-CL-13", "item classification scheme X9", rich, item(rich, 0,
                i -> i.classifications(Collections.singletonList(ItemClassification.of("39111500", "X9")))));
        en("BR-CL-14", "seller country QQ", rich,
                seller(rich, s -> s.postalAddress(rich.seller().postalAddress().toBuilder().countryCode("QQ").build())));
        en("BR-CL-15", "item country of origin QQ", rich, item(rich, 0, i -> i.originCountry("QQ")));
        en("BR-CL-16", "payment means code 999", rich, payment(rich, p -> p.paymentMeansTypeCode("999")));
        en("BR-CL-17", "allowance VAT category XX", rich, allowance(rich, 0, a -> a.vatCategory(VatCategory.of("XX"))));
        en("BR-CL-18", "line VAT category XX", rich, line(rich, 0,
                l -> l.vat(LineVatInformation.of(VatCategory.of("XX"), Percentage.of("19")))));
        en("BR-CL-19", "allowance reason code 999", rich, allowance(rich, 0, a -> a.reasonCode("999")));
        en("BR-CL-20", "charge reason code 999", rich, charge(rich, 0, c -> c.reasonCode("999")));
        en("BR-CL-21", "item standard identifier scheme X999", rich,
                item(rich, 0, i -> i.standardIdentifier(Identifier.of("4012345678901", "X999"))));
        Invoice exempt = category(Category.E, Profile.EN16931);
        en("BR-CL-22", "exemption reason code VATEX-QQ", exempt,
                breakdown(exempt, 0, v -> v.exemptionReasonCode("VATEX-QQ")));
        en("BR-CL-23", "unit code Q9Q", rich, line(rich, 0, l -> l.unitCode("Q9Q")));
        en("BR-CL-24", "attachment MIME code application/x-unknown", rich, document(rich, 0,
                d -> d.attachment(Attachment.of("x".getBytes(StandardCharsets.UTF_8), MimeCode.of("application/x-unknown"),
                        "stundenzettel.csv"))));
        en("BR-CL-25", "seller electronic address scheme X999", rich,
                seller(rich, s -> s.electronicAddress(ElectronicAddress.of("rechnung@seller.example", "X999"))));
        en("BR-CL-26", "deliver to location scheme X999", rich,
                delivery(rich, d -> d.deliverToLocationIdentifier(Identifier.of("4000001987658", "X999"))));
        codeListBoundaries(rich, exempt);
        splitPaymentRules();
    }

    /**
     * BR-B-01 and BR-B-02 on the Italian split payment (category B), for EN16931 and EXTENDED; BASIC
     * does not have the category at all.
     */
    private void splitPaymentRules() {
        for (Profile profile : new Profile[] {Profile.EN16931, Profile.EXTENDED}) {
            Invoice split = splitPayment(profile);
            error("BR-B-01", profile, "a split payment invoice to a buyer in Germany", split,
                    buyer(split, b -> b.postalAddress(split.buyer().postalAddress().toBuilder().countryCode("DE")
                            .build())));
            error("BR-B-02", profile, "a split payment invoice with a charge at the standard rate", split,
                    calculated(split.toBuilder().addCharge(documentLevel("3.00", VatCategory.STANDARD_RATE, "22",
                            "Fracht", "FC"))));
        }
        Invoice basic = category(Category.S, Profile.BASIC);
        cases.add(new RuleCase("BR-CL-18", "B", Profile.BASIC, Severity.ERROR,
                "line VAT category B (split payment), which only EXTENDED has", basic,
                line(basic, 0, l -> l.vat(LineVatInformation.of(VatCategory.of("B"), Percentage.of("19"))))));
    }

    /**
     * The edges of the code lists as EN16931 has them: a code of the source list that EN16931 does
     * not allow must be refused, and a code that EN16931 has, but older versions of the source list
     * do not, must pass.
     */
    private void codeListBoundaries(Invoice rich, Invoice exempt) {
        en("BR-CL-01", "subset", "invoice type code 1, which UNTDID 1001 has but EN16931 does not allow", rich,
                with(rich, b -> b.typeCode("1")));
        en("BR-CL-17", "subset", "allowance VAT category AA, which UNTDID 5305 has but EN16931 does not allow",
                rich, allowance(rich, 0, a -> a.vatCategory(VatCategory.of("AA"))));
        en("BR-CL-18", "subset", "line VAT category AA, which UNTDID 5305 has but EN16931 does not allow", rich,
                line(rich, 0, l -> l.vat(LineVatInformation.of(VatCategory.of("AA"), Percentage.of("19")))));
        en("BR-CL-19", "subset", "allowance reason code 1, which UNTDID 5189 has but EN16931 does not allow",
                rich, allowance(rich, 0, a -> a.reasonCode("1")));
        Invoice northernIreland = seller(rich,
                s -> s.postalAddress(rich.seller().postalAddress().toBuilder().countryCode("XI").build()));
        en("BR-CL-14", "XI", "seller country QQ; the passing invoice has XI (Northern Ireland)", northernIreland,
                seller(rich, s -> s.postalAddress(rich.seller().postalAddress().toBuilder().countryCode("QQ")
                        .build())));
        Invoice caribbean = with(rich, b -> b.currency(CurrencyCode.of("XCG")));
        en("BR-CL-04", "XCG", "currency ABC; the passing invoice is in XCG (Caribbean guilder, 2025)", caribbean,
                with(rich, b -> b.currency(CurrencyCode.of("ABC"))));
        Invoice article135 = breakdown(exempt, 0, v -> v.exemptionReasonCode("VATEX-EU-135-1"));
        en("BR-CL-22", "VATEX-EU-135-1", "exemption reason code VATEX-QQ; the passing invoice has VATEX-EU-135-1",
                article135, breakdown(exempt, 0, v -> v.exemptionReasonCode("VATEX-QQ")));
        // The price base quantity takes the same unit, as PEPPOL-EN16931-R130 asks.
        Invoice sixPack = line(price(rich, 0, p -> p.baseQuantityUnitCode("XSX")), 0, l -> l.unitCode("XSX"));
        en("BR-CL-23", "XSX", "unit code Q9Q; the passing invoice has XSX (shipment)", sixPack,
                line(rich, 0, l -> l.unitCode("Q9Q")));
        Invoice icd0245 = seller(rich, s -> s.legalRegistrationIdentifier(Identifier.of("HRB 12345", "0245")));
        en("BR-CL-11", "0245", "seller legal registration scheme X999; the passing invoice has ICD 0245",
                icd0245, seller(rich, s -> s.legalRegistrationIdentifier(Identifier.of("HRB 12345", "X999"))));
        Invoice eas0154 = seller(rich, s -> s.electronicAddress(ElectronicAddress.of("1234567890123", "0154")));
        en("BR-CL-25", "0154", "seller electronic address scheme X999; the passing invoice has EAS 0154", eas0154,
                seller(rich, s -> s.electronicAddress(ElectronicAddress.of("rechnung@seller.example", "X999"))));
    }

    // ---------------------------------------------------------------- VAT categories

    /** The nine VAT categories and how to break their rules. */
    private enum Category {
        S("S", VatCategory.STANDARD_RATE, "19", "19", false, "0", "0"),
        Z("Z", VatCategory.ZERO_RATED, "0", "0", false, "7", "7"),
        E("E", VatCategory.EXEMPT, "0", "0", true, "7", "7"),
        AE("AE", VatCategory.REVERSE_CHARGE, "0", "0", true, "7", "7"),
        IC("IC", VatCategory.INTRA_COMMUNITY_SUPPLY, "0", "0", true, "7", "7"),
        G("G", VatCategory.EXPORT, "0", "0", true, "7", "7"),
        O("O", VatCategory.NOT_SUBJECT_TO_VAT, null, null, true, "0", "0"),
        IP("IP", VatCategory.CANARY_ISLANDS, "7", "7", false, "0", null),
        IG("IG", VatCategory.CEUTA_MELILLA, "4", "4", false, null, null);

        final String prefix;
        final VatCategory vat;
        final String lineRate;
        final String documentRate;
        final boolean exempt;
        /** A line rate the category does not allow; {@code null} for none. */
        final String badLineRate;
        /** A document level rate the category does not allow; {@code null} for none. */
        final String badDocumentRate;

        Category(String prefix, VatCategory vat, String lineRate, String documentRate, boolean exempt,
                String badLineRate, String badDocumentRate) {
            this.prefix = prefix;
            this.vat = vat;
            this.lineRate = lineRate;
            this.documentRate = documentRate;
            this.exempt = exempt;
            this.badLineRate = badLineRate;
            this.badDocumentRate = badDocumentRate;
        }

        /** S, L and M have one breakdown per rate and a tax amount; the others have zero tax. */
        boolean taxed() {
            return this == S || this == IP || this == IG;
        }
    }

    /** A valid invoice with a line, a document level allowance and a charge of the category. */
    private static Invoice category(Category category, Profile profile) {
        Invoice.Builder invoice = SampleInvoices.header("2026-3" + category.ordinal() + "00");
        Invoice base = invoice.build();
        if (category == Category.O) {
            invoice.seller(base.seller().toBuilder().vatIdentifier(null).build())
                    .buyer(base.buyer().toBuilder().vatIdentifier(null).build());
        }
        if (category == Category.IC) {
            invoice.delivery(base.delivery().toBuilder().deliverToAddress(PostalAddress.builder()
                    .addressLine1("Hauptstraße 1").postCode("1010").city("Wien").countryCode("AT").build()).build());
        }
        if (category.exempt) {
            invoice.addVatBreakdown(VatBreakdown.builder()
                    .category(category.vat)
                    .rate(category.lineRate == null ? null : Percentage.of(category.lineRate))
                    .exemptionReason("Exemption reason")
                    .build());
        }
        invoice.addLine(SampleInvoices.line("1", "2", "50.00", "H87", category.vat, category.lineRate))
                .addAllowance(documentLevel("5.00", category.vat, category.documentRate, "Rabatt", "95"))
                .addCharge(documentLevel("3.00", category.vat, category.documentRate, "Fracht", "FC"));
        if (profile != Profile.EN16931) {
            invoice.processControl(ProcessControl.of(profile == Profile.BASIC ? Specification.FACTUR_X_BASIC
                    : Specification.FACTUR_X_EXTENDED, Specification.PEPPOL_BILLING_PROCESS))
                    .paymentDueDate(LocalDate.of(2027, 1, 3));
        }
        return calculated(invoice);
    }

    private void category(Category category, Profile profile, String prefix) {
        Invoice valid = category(category, profile);
        int index = breakdownIndex(valid, category.vat);
        error(prefix + "01", profile, "no VAT breakdown of the category", valid,
                with(valid, b -> b.vatBreakdowns(without(valid.vatBreakdowns(), index))));
        Invoice parties = partiesBroken(valid, category);
        error(prefix + "02", profile, "a line of the category without the party identifiers it needs", valid, parties);
        error(prefix + "03", profile, "an allowance of the category without the party identifiers it needs", valid,
                parties);
        error(prefix + "04", profile, "a charge of the category without the party identifiers it needs", valid, parties);
        error(prefix + "05", profile, "a line rate the category does not allow", valid,
                line(valid, 0, l -> l.vat(vat(category.vat, category.badLineRate))));
        error(prefix + "06", profile, "an allowance rate the category does not allow", valid,
                allowance(valid, 0, a -> a.vatRate(rate(category.badDocumentRate))));
        error(prefix + "07", profile, "a charge rate the category does not allow", valid,
                charge(valid, 0, c -> c.vatRate(rate(category.badDocumentRate))));
        VatBreakdown breakdown = valid.vatBreakdowns().get(index);
        error(prefix + "08", profile, "a taxable amount 5.00 too high", valid,
                breakdown(valid, index, v -> v.taxableAmount(plus(breakdown.taxableAmount(), "5.00"))));
        error(prefix + "09", profile, category.taxed() ? "a tax amount 5.00 too high" : "a tax amount of 1.00", valid,
                breakdown(valid, index, v -> v.taxAmount(category.taxed() ? plus(breakdown.taxAmount(), "5.00")
                        : Amount.of("1.00"))));
        error(prefix + "10", profile, category.exempt ? "no exemption reason" : "an exemption reason", valid,
                breakdown(valid, index, v -> category.exempt ? v.exemptionReason(null).exemptionReasonCode(null)
                        : v.exemptionReason("Exemption reason")));
    }

    /** BR-IC-11 and 12 and BR-O-11 to 14, which have no counterpart in the other categories. */
    private void categoryExtras() {
        Invoice reverseCharge = category(Category.AE, Profile.EN16931);
        en("BR-AE-02", "empty", "a reverse charge line for a buyer whose legal registration identifier is empty",
                reverseCharge, buyer(reverseCharge, b -> b.vatIdentifier(null)
                        .legalRegistrationIdentifier(Identifier.of(""))));
        Invoice supply = category(Category.IC, Profile.EN16931);
        en("BR-IC-11", "an intra-community supply without delivery date or invoicing period", supply,
                delivery(supply, d -> d.actualDeliveryDate(null)));
        en("BR-IC-12", "an intra-community supply without deliver to country", supply,
                delivery(supply, d -> d.deliverToAddress(null)));
        Invoice notSubject = category(Category.O, Profile.EN16931);
        en("BR-O-11", "a not subject to VAT invoice with a standard rated breakdown", notSubject, with(notSubject,
                b -> b.addVatBreakdown(VatBreakdown.builder().category(VatCategory.STANDARD_RATE)
                        .rate(Percentage.of("19")).taxableAmount(Amount.ZERO).taxAmount(Amount.ZERO).build())));
        en("BR-O-12", "a not subject to VAT invoice with a standard rated line", notSubject, with(notSubject,
                b -> b.addLine(SampleInvoices.line("2", "1", "0.00", "H87", VatCategory.STANDARD_RATE, "19").toBuilder()
                        .netAmount(Amount.ZERO).build())));
        en("BR-O-13", "a not subject to VAT invoice with a standard rated allowance", notSubject, with(notSubject,
                b -> b.addAllowance(documentLevel("0.00", VatCategory.STANDARD_RATE, "19", "Rabatt", "95"))));
        en("BR-O-14", "a not subject to VAT invoice with a standard rated charge", notSubject, with(notSubject,
                b -> b.addCharge(documentLevel("0.00", VatCategory.STANDARD_RATE, "19", "Fracht", "FC"))));
    }

    private static Invoice partiesBroken(Invoice valid, Category category) {
        switch (category) {
            case AE:
            case IC:
                return buyer(valid, b -> b.vatIdentifier(null).legalRegistrationIdentifier(null));
            case O:
                return seller(valid, s -> s.vatIdentifier("DE123456789"));
            default:
                return seller(valid, s -> s.vatIdentifier(null).taxRegistrationIdentifier(null));
        }
    }

    // ---------------------------------------------------------------- Factur-X EXTENDED

    private void extended() {
        Invoice valid = calculated(rich().toBuilder().processControl(ProcessControl.of(Specification.FACTUR_X_EXTENDED,
                Specification.PEPPOL_BILLING_PROCESS)));
        DocumentTotals totals = valid.totals();
        ext("BR-FXEXT-BR-22", "a line without quantity", valid, line(valid, 0, l -> l.quantity(null)));
        ext("BR-FXEXT-BR-23", "a line without unit code", valid, line(valid, 0, l -> l.unitCode(null)));
        ext("BR-FXEXT-BR-24", "a line without net amount", valid, line(valid, 0, l -> l.netAmount(null)));
        ext("BR-FXEXT-BR-26", "a line without net price", valid, price(valid, 0, p -> p.netPrice(null)));
        ext("BR-FXEXT-CO-04", "a line without VAT category", valid, line(valid, 0, l -> l.vat(null)));
        ext("BR-FXEXT-BR-38", "a charge without reason", valid, charge(valid, 0, c -> c.reason(null).reasonCode(null)));
        ext("BR-FXEXT-BR-44", "a line charge without reason", valid,
                lineCharge(valid, 0, c -> c.reason(null).reasonCode(null)));
        ext("BR-FXEXT-BR-54-1", "an item attribute without name", valid,
                item(valid, 0, i -> i.attributes(Collections.singletonList(ItemAttribute.of(" ", "Schwarz")))));
        ext("BR-FXEXT-BR-54-2", "an item attribute without value", valid,
                item(valid, 0, i -> i.attributes(Collections.singletonList(ItemAttribute.of("Farbe")))));
        ext("BR-FXEXT-CO-10", "a sum of line net amounts 1.00 too high", valid,
                totals(valid, t -> t.sumOfLineNetAmounts(plus(totals.sumOfLineNetAmounts(), "1.00"))));
        ext("BR-FXEXT-CO-11", "a sum of allowances 1.00 too high", valid,
                totals(valid, t -> t.sumOfAllowances(plus(totals.sumOfAllowances(), "1.00"))));
        ext("BR-FXEXT-CO-12", "a sum of charges 1.00 too high", valid,
                totals(valid, t -> t.sumOfCharges(plus(totals.sumOfCharges(), "1.00"))));
        ext("BR-FXEXT-CO-13", "a total without VAT 1.00 too high", valid,
                totals(valid, t -> t.totalWithoutVat(plus(totals.totalWithoutVat(), "1.00"))));
        ext("BR-FXEXT-CO-15", "a total with VAT 1.00 too high", valid,
                totals(valid, t -> t.totalWithVat(plus(totals.totalWithVat(), "1.00"))));
        ext("BR-FXEXT-CO-16", "an amount due 1.00 too high", valid,
                totals(valid, t -> t.amountDueForPayment(plus(totals.amountDueForPayment(), "1.00"))));
        ext("BR-CO-25", "an amount due without due date or payment terms", valid,
                with(valid, b -> b.paymentDueDate(null).paymentTerms(null)));
        ext("BR-FXEXT-01", "a note with a subject code and no text", valid,
                with(valid, b -> b.notes(Collections.singletonList(InvoiceNote.of(" ", "AAI")))));
        Invoice codedNote = line(valid, 0, l -> l.noteSubjectCode("AAI"));
        ext("BR-FXEXT-02", "a line note subject code without note text or coded note", codedNote,
                line(codedNote, 0, l -> l.note(null)));
        Invoice onlyCode = line(codedNote, 0, l -> l.note(null).noteContentCode("FREI-HAUS"));
        ext("BR-FXEXT-02", "coded", "a line note subject code with only a coded note, which then goes",
                onlyCode, line(onlyCode, 0, l -> l.noteContentCode(null)));
        Invoice typed = item(valid, 0, i -> i.attributes(Collections.singletonList(
                ItemAttribute.of("Material", "Stoff").withTypeCode("MATERIAL"))));
        warning("BR-FXEXT-04", Profile.EXTENDED, "an item attribute with the type code XYZ", typed,
                item(valid, 0, i -> i.attributes(Collections.singletonList(
                        ItemAttribute.of("Material", "Stoff").withTypeCode("XYZ")))));
        Invoice subLines = SampleInvoices.extendedSubLines();
        int detail = lineIndex(subLines, "1.1");
        ext("BR-FXEXT-06", "a line with a parent line but no subtype", subLines,
                line(subLines, detail, l -> l.subtype(null)));
        ext("BR-FXEXT-11", "a parent line that does not exist", subLines,
                line(subLines, detail, l -> l.parentIdentifier("9")));
        int group = lineIndex(subLines, "1");
        ext("BR-FXEXT-08", "a group line net amount 1.00 too high", subLines,
                line(subLines, group, l -> l.netAmount(plus(subLines.lines().get(group).netAmount(), "1.00"))));
        Invoice nested = nestedGroups();
        ext("BR-FXEXT-12", "a group sub-line without net amount under a group line with one", nested,
                line(nested, lineIndex(nested, "1.1"), l -> l.netAmount(null)));
        // The codes of the terms only EXTENDED has, which its Schematron checks with FX-SCH-A.
        LogisticsServiceCharge freight = subLines.logisticsServiceCharges().get(0);
        ext("BR-CL-17", "logistics", "a logistics service charge of the VAT category XX", subLines,
                with(subLines, b -> b.logisticsServiceCharges(Collections.singletonList(LogisticsServiceCharge.of(
                        freight.description(), freight.amount(), VatCategory.of("XX"), freight.vatRate())))));
        Invoice exempt = withEntryReasons(category(Category.E, Profile.EXTENDED), Category.E);
        ext("BR-CL-22", "line", "a line VAT exemption reason code VATEX-QQ", exempt, line(exempt, 0,
                l -> l.vat(l.build().vat().withExemption(l.build().vat().exemptionReason(), "VATEX-QQ"))));
        for (Category category : Category.values()) {
            String name = category == Category.IP ? "AF" : category == Category.IG ? "AG" : category.prefix;
            Invoice valid2 = category(category, Profile.EXTENDED);
            int index = breakdownIndex(valid2, category.vat);
            VatBreakdown breakdown = valid2.vatBreakdowns().get(index);
            ext("BR-FXEXT-" + name + "-01", "no VAT breakdown of the category", valid2,
                    with(valid2, b -> b.vatBreakdowns(without(valid2.vatBreakdowns(), index))));
            ext(category == Category.S ? "BR-FXEXT-S08b" : "BR-FXEXT-" + name + "-08b", "a taxable amount 5.00 too high",
                    valid2, breakdown(valid2, index, v -> v.taxableAmount(plus(breakdown.taxableAmount(), "5.00"))));
            if (category == Category.S) {
                ext("BR-FXEXT-S-09b", "a tax amount 5.00 too high", valid2,
                        breakdown(valid2, index, v -> v.taxAmount(plus(breakdown.taxAmount(), "5.00"))));
            }
            exemptionReasons(category, name);
        }
    }

    /**
     * The warnings 08ini and 08rev of EXTENDED: the taxable amount compared with the entries of the
     * same rate, and with those that also have the exemption reason of the breakdown.
     */
    private void exemptionReasons(Category category, String name) {
        Invoice valid = withEntryReasons(category(category, Profile.EXTENDED), category);
        int index = breakdownIndex(valid, category.vat);
        Invoice otherReason = line(valid, 0, l -> l.vat(l.build().vat().withExemption("Other reason", null)));
        warning("BR-FXEXT-" + name + "-08rev", Profile.EXTENDED,
                "the line has another exemption reason than the breakdown", valid, otherReason);
        // The breakdown counts only the entries with its reason, so the line is left out of it.
        Amount withoutLine = valid.vatBreakdowns().get(index).taxableAmount()
                .minus(valid.lines().get(0).netAmount());
        warning("BR-FXEXT-" + name + "-08ini", Profile.EXTENDED,
                "the line has another exemption reason and the breakdown leaves it out", valid,
                restated(otherReason, index, withoutLine));
    }

    /** Gives the line, the allowance and the charge of the category the exemption reason of its breakdown. */
    private static Invoice withEntryReasons(Invoice invoice, Category category) {
        if (!category.exempt) {
            return invoice;
        }
        VatBreakdown breakdown = invoice.vatBreakdowns().get(breakdownIndex(invoice, category.vat));
        String reason = breakdown.exemptionReason();
        String code = breakdown.exemptionReasonCode();
        Invoice lines = line(invoice, 0, l -> l.vat(l.build().vat().withExemption(reason, code)));
        Invoice allowances = allowance(lines, 0, a -> a.vatExemptionReason(reason).vatExemptionReasonCode(code));
        return charge(allowances, 0, c -> c.vatExemptionReason(reason).vatExemptionReasonCode(code));
    }

    /**
     * Gives a breakdown another taxable amount, with the tax amount and the totals that follow from
     * it, as if the invoice had been calculated so.
     */
    private static Invoice restated(Invoice invoice, int index, Amount taxableAmount) {
        VatBreakdown breakdown = invoice.vatBreakdowns().get(index);
        Amount tax = breakdown.rate() == null ? Amount.ZERO : Amount.rounded(taxableAmount.toBigDecimal()
                .multiply(breakdown.rate().toBigDecimal()).movePointLeft(2));
        Invoice changed = breakdown(invoice, index, v -> v.taxableAmount(taxableAmount).taxAmount(tax));
        Amount totalVat = Amount.ZERO;
        for (VatBreakdown each : changed.vatBreakdowns()) {
            totalVat = totalVat.plus(each.taxAmount());
        }
        DocumentTotals totals = changed.totals();
        Amount totalWithVat = totals.totalWithoutVat().plus(totalVat);
        Amount due = totalWithVat.minus(totals.paidAmount() == null ? Amount.ZERO : totals.paidAmount())
                .plus(totals.roundingAmount() == null ? Amount.ZERO : totals.roundingAmount());
        Amount vat = totalVat;
        return totals(changed, t -> t.totalVat(vat).totalWithVat(totalWithVat).amountDueForPayment(due));
    }

    /** A group line 1 with a group sub-line 1.1 (which has a detail line 1.1.1) and a detail line 1.2. */
    private static Invoice nestedGroups() {
        InvoiceLine group = InvoiceLine.builder().identifier("1").subtype(LineSubtype.GROUP).quantity(Quantity.of("1"))
                .unitCode("C62").netAmount(Amount.of("150.00")).item(ItemInformation.builder().name("Set").build())
                .build();
        InvoiceLine subGroup = InvoiceLine.builder().identifier("1.1").parentIdentifier("1").subtype(LineSubtype.GROUP)
                .quantity(Quantity.of("1")).unitCode("C62").netAmount(Amount.of("100.00"))
                .item(ItemInformation.builder().name("Teilset").build()).build();
        return calculated(SampleInvoices.header("2026-4001")
                .processControl(ProcessControl.of(Specification.FACTUR_X_EXTENDED, Specification.PEPPOL_BILLING_PROCESS))
                .paymentDueDate(LocalDate.of(2027, 1, 3))
                .addLine(group)
                .addLine(subGroup)
                .addLine(SampleInvoices.line("1.1.1", "1", "100.00", "H87", VatCategory.STANDARD_RATE, "19").toBuilder()
                        .parentIdentifier("1.1").subtype(LineSubtype.DETAIL).build())
                .addLine(SampleInvoices.line("1.2", "2", "25.00", "H87", VatCategory.STANDARD_RATE, "19").toBuilder()
                        .parentIdentifier("1").subtype(LineSubtype.DETAIL).build()));
    }

    // ---------------------------------------------------------------- XRechnung: BR-DE

    private void xrechnung() {
        Invoice rich = rich();
        xr("BR-DE-1", "no payment instructions", rich, with(rich, b -> b.paymentInstructions(null)));
        xr("BR-DE-2", "no seller contact", rich, seller(rich, s -> s.contact(null)));
        xr("BR-DE-3", "no seller city", rich, seller(rich, s -> s.postalAddress(rich.seller().postalAddress().toBuilder()
                .city(null).build())));
        xr("BR-DE-4", "no seller post code", rich, seller(rich, s -> s.postalAddress(rich.seller().postalAddress()
                .toBuilder().postCode(null).build())));
        Contact contact = rich.seller().contact();
        xr("BR-DE-5", "no seller contact point", rich, seller(rich, s -> s.contact(contact.toBuilder()
                .contactPoint(null).build())));
        xr("BR-DE-6", "no seller contact telephone", rich, seller(rich, s -> s.contact(contact.toBuilder()
                .telephone(null).build())));
        xr("BR-DE-7", "no seller contact email", rich, seller(rich, s -> s.contact(contact.toBuilder()
                .email(null).build())));
        xr("BR-DE-8", "no buyer city", rich, buyer(rich, b -> b.postalAddress(rich.buyer().postalAddress().toBuilder()
                .city(null).build())));
        xr("BR-DE-9", "no buyer post code", rich, buyer(rich, b -> b.postalAddress(rich.buyer().postalAddress()
                .toBuilder().postCode(null).build())));
        PostalAddress deliverTo = rich.delivery().deliverToAddress();
        xr("BR-DE-10", "no deliver to city", rich, delivery(rich, d -> d.deliverToAddress(deliverTo.toBuilder()
                .city(null).build())));
        xr("BR-DE-11", "no deliver to post code", rich, delivery(rich, d -> d.deliverToAddress(deliverTo.toBuilder()
                .postCode(null).build())));
        xr("BR-DE-14", "a VAT breakdown without rate", rich, breakdown(rich, 0, v -> v.rate(null)));
        xr("BR-DE-15", "no buyer reference", rich, with(rich, b -> b.buyerReference(null)));
        xr("BR-DE-16", "standard rated lines from a seller without VAT or tax number", rich,
                seller(rich, s -> s.vatIdentifier(null).taxRegistrationIdentifier(null)));
        xrWarning("BR-DE-17", "invoice type code 82", rich, with(rich, b -> b.typeCode("82")));
        xr("BR-DE-18", "a cash discount line with a percentage without decimals", rich,
                with(rich, b -> b.paymentTerms("#SKONTO#TAGE=14#PROZENT=2#\nZahlbar innerhalb von 30 Tagen.\n")));
        xrWarning("BR-DE-19", "a SEPA credit transfer to an account that is no IBAN", rich, payment(rich,
                p -> p.creditTransfers(Collections.singletonList(CreditTransfer.builder()
                        .accountIdentifier("DE02120300000000202052").build()))));
        Invoice debit = SampleInvoices.exemptWithDirectDebit();
        DirectDebit mandate = debit.paymentInstructions().directDebit();
        xrWarning("BR-DE-20", "a SEPA direct debit from an account that is no IBAN", debit,
                payment(debit, p -> p.directDebit(mandate.toBuilder().debitedAccountIdentifier("DE75512108001245126198")
                        .build())));
        xrWarning("BR-DE-21", "the specification identifier of EN16931", rich, with(rich,
                b -> b.processControl(ProcessControl.of(Specification.EN16931, Specification.PEPPOL_BILLING_PROCESS))));
        xr("BR-DE-22", "two attachments with the same file name", rich, with(rich,
                b -> b.addAdditionalDocument(AdditionalDocument.builder().reference("Stundenzettel-12")
                        .attachment(Attachment.of("Datum;Stunden\n".getBytes(StandardCharsets.UTF_8), MimeCode.CSV,
                                "stundenzettel.csv")).build())));
        xr("BR-DE-23-a", "payment means 30 without credit transfer", rich,
                payment(rich, p -> p.paymentMeansTypeCode("30").creditTransfers(Collections.<CreditTransfer>emptyList())));
        xr("BR-DE-23-b", "a credit transfer and a payment card", rich,
                payment(rich, p -> p.paymentCard(PaymentCard.of("5299004242"))));
        Invoice card = withCard();
        xr("BR-DE-24-a", "payment means 48 without payment card", card, payment(card, p -> p.paymentCard(null)));
        xr("BR-DE-24-b", "a payment card and a credit transfer", card, payment(card,
                p -> p.addCreditTransfer(CreditTransfer.builder().accountIdentifier("DE02120300000000202051").build())));
        xr("BR-DE-25-a", "payment means 59 without direct debit", debit, payment(debit,
                p -> p.directDebit(null)));
        xr("BR-DE-25-b", "a direct debit and a credit transfer", debit, payment(debit,
                p -> p.addCreditTransfer(CreditTransfer.builder().accountIdentifier("DE02120300000000202051").build())));
        Invoice corrected = SampleInvoices.correctedPrepaid();
        xrWarning("BR-DE-26", "a corrected invoice without preceding invoice", corrected,
                with(corrected, b -> b.precedingInvoices(Collections.<PrecedingInvoiceReference>emptyList())));
        xrWarning("BR-DE-27", "a telephone number with two digits", rich,
                seller(rich, s -> s.contact(contact.toBuilder().telephone("+49").build())));
        xrWarning("BR-DE-28", "an email address without @", rich,
                seller(rich, s -> s.contact(contact.toBuilder().email("vertrieb.seller.example").build())));
        xr("BR-DE-30", "a direct debit without creditor identifier", debit,
                payment(debit, p -> p.directDebit(mandate.toBuilder().creditorIdentifier(null).build())));
        xr("BR-DE-31", "a direct debit without debited account", debit,
                payment(debit, p -> p.directDebit(mandate.toBuilder().debitedAccountIdentifier(null).build())));
        // The XRechnung configuration of KoSIT lowers these two code list rules to warnings.
        xrWarning("BR-CL-21", "item standard identifier scheme X999", rich,
                item(rich, 0, i -> i.standardIdentifier(Identifier.of("4012345678901", "X999"))));
        xrWarning("BR-CL-23", "unit code Q9Q, for the quantity and the price base quantity", rich,
                line(price(rich, 0, p -> p.baseQuantityUnitCode("Q9Q")), 0, l -> l.unitCode("Q9Q")));
        Invoice standard = SampleInvoices.standard();
        xrWarning("BR-DE-TMP-32", "no delivery date, invoicing period or line periods", standard,
                with(standard, b -> b.delivery(null)));
    }

    // ---------------------------------------------------------------- XRechnung: Peppol rules and BR-TMP-2

    private void peppol() {
        Invoice rich = rich();
        xr("PEPPOL-EN16931-R001", "no business process type", rich,
                with(rich, b -> b.processControl(ProcessControl.of(Specification.XRECHNUNG_3_0))));
        Invoice accounting = withAccountingCurrency();
        xr("PEPPOL-EN16931-R005", "the VAT accounting currency is the invoice currency", accounting,
                with(accounting, b -> b.vatAccountingCurrency(CurrencyCode.EUR)));
        xr("PEPPOL-EN16931-R010", "no buyer electronic address", rich, buyer(rich, b -> b.electronicAddress(null)));
        xr("PEPPOL-EN16931-R020", "no seller electronic address", rich, seller(rich, s -> s.electronicAddress(null)));
        xr("PEPPOL-EN16931-R040", "an allowance amount that is not base amount times percentage", rich,
                allowance(rich, 0, a -> a.percentage(Percentage.of("3"))));
        xr("PEPPOL-EN16931-R041", "an allowance percentage without base amount", rich,
                allowance(rich, 0, a -> a.baseAmount(null)));
        xr("PEPPOL-EN16931-R042", "an allowance base amount without percentage", rich,
                allowance(rich, 0, a -> a.percentage(null)));
        xr("PEPPOL-EN16931-R046", "a net price that is not gross price minus discount", rich,
                price(rich, 0, p -> p.discount(UnitPrice.of("4.00"))));
        xr("PEPPOL-EN16931-R055", "a VAT total in accounting currency with the other sign", accounting,
                totals(accounting, t -> t.totalVatInAccountingCurrency(accounting.totals()
                        .totalVatInAccountingCurrency().negate())));
        Invoice debit = SampleInvoices.exemptWithDirectDebit();
        xr("PEPPOL-EN16931-R061", "a direct debit without mandate reference", debit, payment(debit,
                p -> p.directDebit(debit.paymentInstructions().directDebit().toBuilder().mandateReference(null).build())));
        xr("PEPPOL-EN16931-R110", "a line period that starts before the invoicing period", rich,
                line(rich, 0, l -> l.period(Period.of(LocalDate.of(2026, 10, 31), LocalDate.of(2026, 11, 15)))));
        xr("PEPPOL-EN16931-R111", "a line period that ends after the invoicing period", rich,
                line(rich, 0, l -> l.period(Period.of(LocalDate.of(2026, 11, 1), LocalDate.of(2026, 12, 1)))));
        xrWarning("PEPPOL-EN16931-R120", "a line net amount 1.00 above quantity times price", rich,
                line(rich, 0, l -> l.netAmount(plus(rich.lines().get(0).netAmount(), "1.00"))));
        xr("PEPPOL-EN16931-R121", "a price base quantity of zero", rich,
                price(rich, 0, p -> p.baseQuantity(Quantity.of("0"))));
        xr("PEPPOL-EN16931-R130", "a price base quantity in another unit than the quantity", rich,
                price(rich, 0, p -> p.baseQuantityUnitCode("KGM")));
        xr("BR-TMP-2", "an external document location without scheme", rich,
                document(rich, 1, d -> d.externalLocation("seller.example/docs/da-23.pdf")));
    }

    // ---------------------------------------------------------------- XRechnung extension: BR-DEX

    private void xrechnungExtension() {
        Invoice extension = extension();
        // BR-DEX-01 replaces BR-CL-24 and also allows XML attachments.
        Invoice xml = document(extension, 0, d -> d.attachment(Attachment.of(
                "<Stunden/>".getBytes(StandardCharsets.UTF_8), MimeCode.of("application/xml"), "stunden.xml")));
        xr("BR-DEX-01", "an attachment of type application/zip", xml, document(extension, 0, d -> d.attachment(
                Attachment.of(new byte[] {80, 75, 5, 6}, MimeCode.of("application/zip"), "stunden.zip"))));
        // BR-DEX-04 to 08 replace BR-CL-10, 11, 21, 25 and 26 and also allow the DiGA codes XR01 to XR03.
        Invoice buyerXr = buyer(extension, b -> b.identifier(Identifier.of("B-46", "XR01")));
        xr("BR-DEX-04", "a buyer identifier with the scheme Q999", buyerXr,
                buyer(extension, b -> b.identifier(Identifier.of("B-46", "Q999"))));
        xr("BR-DEX-04", "sepa", "a buyer identifier with the scheme SEPA, which only the seller and payee may use",
                buyerXr, buyer(extension, b -> b.identifier(Identifier.of("DE98ZZZ09999999999", "SEPA"))));
        xr("BR-DEX-05", "a seller legal registration identifier with the scheme Q999",
                seller(extension, s -> s.legalRegistrationIdentifier(Identifier.of("HRB 12345", "XR02"))),
                seller(extension, s -> s.legalRegistrationIdentifier(Identifier.of("HRB 12345", "Q999"))));
        xr("BR-DEX-06", "an item standard identifier with the scheme Q999",
                item(extension, 0, i -> i.standardIdentifier(Identifier.of("4012345678901", "XR03"))),
                item(extension, 0, i -> i.standardIdentifier(Identifier.of("4012345678901", "Q999"))));
        xr("BR-DEX-07", "a buyer electronic address with the scheme Q999",
                buyer(extension, b -> b.electronicAddress(ElectronicAddress.of("diga-4711", "XR01"))),
                buyer(extension, b -> b.electronicAddress(ElectronicAddress.of("diga-4711", "Q999"))));
        xr("BR-DEX-08", "a deliver to location identifier with the scheme Q999",
                delivery(extension, d -> d.deliverToLocationIdentifier(Identifier.of("IK-123456789", "XR02"))),
                delivery(extension, d -> d.deliverToLocationIdentifier(Identifier.of("IK-123456789", "Q999"))));
        // Sub invoice lines exist in UBL only; CII warns about parent lines (BR-DEX-15).
        Invoice sub = subInvoiceLines();
        cases.add(new RuleCase("BR-DEX-02", "", Syntax.UBL, Profile.XRECHNUNG, Severity.WARNING,
                "a sub invoice line whose net amount makes the sum differ from its parent line", sub,
                line(sub, 3, l -> l.price(PriceDetails.builder().netPrice(UnitPrice.of("20.00")).build())
                        .netAmount(Amount.of("30.00")))));
        cases.add(new RuleCase("BR-DEX-03", "", Syntax.UBL, Profile.XRECHNUNG, Severity.ERROR,
                "a sub invoice line without a VAT category", sub, recalculated(line(sub, 2, l -> l.vat(null)))));
        // The code lists also apply to the sub invoice lines, the CEN rules on lines do not.
        cases.add(new RuleCase("BR-CL-15", "sub_invoice_line", Syntax.UBL, Profile.XRECHNUNG, Severity.ERROR,
                "a sub invoice line whose item comes from the country XX", sub,
                item(sub, 3, i -> i.originCountry("XX"))));
        cases.add(new RuleCase("BR-DEX-15", "", Syntax.CII, Profile.XRECHNUNG, Severity.WARNING,
                "a line with a parent line identifier, which CII cannot express as a sub invoice line", extension,
                recalculated(line(extension, 2, l -> l.parentIdentifier("2")))));
        // Third party payments exist in UBL only and raise the amount due.
        Invoice paid = thirdPartyPayment();
        ubl("BR-DEX-09", "an amount due that leaves out the third party payment", paid,
                totals(paid, t -> t.amountDueForPayment(extension.totals().amountDueForPayment())));
        ubl("BR-DEX-10", "a third party payment without a type", paid,
                thirdParty(paid, ThirdPartyPayment.of(null, Amount.of("50.00"), "Anteil der Krankenkasse")));
        ubl("BR-DEX-11", "a third party payment without an amount", paid,
                recalculated(thirdParty(paid, ThirdPartyPayment.of("GKV", null, "Anteil der Krankenkasse"))));
        ubl("BR-DEX-12", "a third party payment without a description", paid,
                thirdParty(paid, ThirdPartyPayment.of("GKV", Amount.of("50.00"), null)));
    }

    /** A case of a rule of the XRechnung extension that exists in UBL only. */
    private void ubl(String rule, String change, Invoice passing, Invoice violating) {
        cases.add(new RuleCase(rule, "", Syntax.UBL, Profile.XRECHNUNG, Severity.ERROR, change, passing, violating));
    }

    private static Invoice thirdParty(Invoice invoice, ThirdPartyPayment payment) {
        return with(invoice, b -> b.thirdPartyPayments(Collections.singletonList(payment)));
    }

    // ---------------------------------------------------------------- XRechnung for clean vehicles: BR-DE-CVD

    private void cleanVehicles() {
        Invoice cvd = cleanVehicle();
        xr("BR-DE-CVD-01", "no contract reference", cvd, with(cvd, b -> b.contractReference(null)));
        xr("BR-DE-CVD-02", "no tender or lot reference", cvd, with(cvd, b -> b.tenderOrLotReference(null)));
        xr("BR-DE-CVD-03", "no item with a CVD classification and an attribute 'cva'", cvd,
                item(cvd, 0, i -> i.classifications(Collections.singletonList(ItemClassification.of("39111500", "TST",
                        "19.05"))).attributes(Collections.singletonList(ItemAttribute.of("Farbe", "Schwarz")))));
        xr("BR-DE-CVD-04", "the vehicle category L3", cvd, item(cvd, 0, i -> i.classifications(
                Collections.singletonList(ItemClassification.of("L3", "CVD")))));
        xr("BR-DE-CVD-05", "the attribute 'cva' with the value 'electric'", cvd, item(cvd, 0, i -> i.attributes(
                Collections.singletonList(ItemAttribute.of("cva", "electric")))));
        xr("BR-DE-CVD-06-a", "two attributes 'cva' on one item", cvd, item(cvd, 0, i -> i.addAttribute(
                ItemAttribute.of("cva", "other"))));
        xr("BR-DE-CVD-06-b", "two CVD classifications on one item", cvd, item(cvd, 0, i -> i.addClassification(
                ItemClassification.of("N1", "CVD"))));
        // BR-TMP-CVD-01 replaces BR-CL-13 and also allows the scheme CVD.
        xr("BR-TMP-CVD-01", "an item classification with the scheme Q99", cvd, item(cvd, 1,
                i -> i.addClassification(ItemClassification.of("4711", "Q99"))));
    }

    // ---------------------------------------------------------------- invoices

    /**
     * A valid XRechnung with most optional terms: two rates, document and line allowances and charges,
     * a payee, delivery details, gross prices, item details and two supporting documents.
     */
    private static Invoice rich() {
        return SampleInvoices.mixedRates();
    }

    private static Invoice withPreceding() {
        return calculated(rich().toBuilder()
                .addPrecedingInvoice(PrecedingInvoiceReference.of("2026-0999", LocalDate.of(2026, 11, 2))));
    }

    private static Invoice withTaxRepresentative() {
        return calculated(rich().toBuilder().sellerTaxRepresentative(SellerTaxRepresentative.builder()
                .name("Steuerberatung Muster")
                .vatIdentifier("DE111111125")
                .postalAddress(PostalAddress.builder().addressLine1("Steuerweg 2").postCode("10117").city("Berlin")
                        .countryCode("DE").build())
                .build()));
    }

    /** A domestic Italian invoice with the VAT category split payment (B), 22 percent. */
    private static Invoice splitPayment(Profile profile) {
        Invoice.Builder invoice = SampleInvoices.header("2026-3990");
        Invoice base = invoice.build();
        invoice.seller(base.seller().toBuilder().vatIdentifier("IT12345678901")
                        .postalAddress(base.seller().postalAddress().toBuilder().postCode("00184").city("Roma")
                                .countryCode("IT").build())
                        .build())
                .buyer(base.buyer().toBuilder().vatIdentifier("IT10987654321")
                        .postalAddress(base.buyer().postalAddress().toBuilder().postCode("20121").city("Milano")
                                .countryCode("IT").build())
                        .build())
                .addLine(SampleInvoices.line("1", "2", "50.00", "H87", VatCategory.of("B"), "22"));
        if (profile == Profile.EXTENDED) {
            invoice.processControl(ProcessControl.of(Specification.FACTUR_X_EXTENDED,
                    Specification.PEPPOL_BILLING_PROCESS)).paymentDueDate(LocalDate.of(2027, 1, 3));
        }
        return calculated(invoice);
    }

    private static Invoice withAccountingCurrency() {
        Invoice invoice = calculated(rich().toBuilder().vatAccountingCurrency(CurrencyCode.of("USD")));
        return totals(invoice, t -> t.totalVatInAccountingCurrency(Amount.of("100.00")));
    }

    private static Invoice withCard() {
        return calculated(rich().toBuilder().paymentInstructions(PaymentInstructions.builder()
                .paymentMeansTypeCode("48")
                .paymentCard(PaymentCard.of("5299004242", "Erika Mustermann"))
                .build()));
    }

    private static DocumentAllowanceCharge documentLevel(String amount, VatCategory category, String rate,
            String reason, String reasonCode) {
        return DocumentAllowanceCharge.builder()
                .amount(Amount.of(amount))
                .vatCategory(category)
                .vatRate(rate(rate))
                .reason(reason)
                .reasonCode(reasonCode)
                .build();
    }

    // ---------------------------------------------------------------- registering cases

    /** An XRechnung with the specification identifier of the XRechnung extension. */
    private static Invoice extension() {
        Invoice rich = rich();
        return with(rich, b -> b.processControl(ProcessControl.of(Specification.XRECHNUNG_3_0_EXTENSION,
                Specification.PEPPOL_BILLING_PROCESS)));
    }

    /**
     * An XRechnung extension invoice whose second line is broken down into two sub invoice lines
     * (2.1 and 2.2) that add up to it.
     */
    private static Invoice subInvoiceLines() {
        Invoice extension = extension();
        List<InvoiceLine> lines = new ArrayList<>(extension.lines());
        lines.add(2, SampleInvoices.line("2.1", "2", "12.345", "KGM", VatCategory.STANDARD_RATE, "7").toBuilder()
                .parentIdentifier("2").build());
        lines.add(3, SampleInvoices.line("2.2", "1.5", "12.345", "KGM", VatCategory.STANDARD_RATE, "7").toBuilder()
                .parentIdentifier("2").build());
        return calculated(extension.toBuilder().lines(lines));
    }

    /** An XRechnung extension invoice of which a health insurer pays 50.00 (BG-DEX-09). */
    private static Invoice thirdPartyPayment() {
        return recalculated(thirdParty(extension(), ThirdPartyPayment.of("GKV", Amount.of("50.00"),
                "Anteil der Krankenkasse")));
    }

    private static Invoice recalculated(Invoice invoice) {
        return calculated(invoice.toBuilder());
    }

    /** An XRechnung for clean vehicles: the first line buys a clean bus of category M3. */
    private static Invoice cleanVehicle() {
        Invoice rich = rich();
        Invoice cvd = with(rich, b -> b.processControl(ProcessControl.of(Specification.XRECHNUNG_3_0_CVD,
                Specification.PEPPOL_BILLING_PROCESS)));
        return item(cvd, 0, i -> i.addClassification(ItemClassification.of("M3", "CVD"))
                .addAttribute(ItemAttribute.of("cva", "clean")));
    }

    /** A further case of an XRechnung rule, named {@code XRECHNUNG_<rule>_<variant>}. */
    private void xr(String rule, String variant, String change, Invoice passing, Invoice violating) {
        cases.add(new RuleCase(rule, variant, Profile.XRECHNUNG, Severity.ERROR, change, passing, violating));
    }

    private void en(String rule, String change, Invoice passing, Invoice violating) {
        error(rule, Profile.EN16931, change, passing, violating);
    }

    /** A further case of an EN16931 rule, named {@code EN16931_<rule>_<variant>}. */
    private void en(String rule, String variant, String change, Invoice passing, Invoice violating) {
        cases.add(new RuleCase(rule, variant, Profile.EN16931, Severity.ERROR, change, passing, violating));
    }

    private void ext(String rule, String change, Invoice passing, Invoice violating) {
        error(rule, Profile.EXTENDED, change, passing, violating);
    }

    /** A further case of an EXTENDED rule, named {@code EXTENDED_<rule>_<variant>}. */
    private void ext(String rule, String variant, String change, Invoice passing, Invoice violating) {
        cases.add(new RuleCase(rule, variant, Profile.EXTENDED, Severity.ERROR, change, passing, violating));
    }

    private void xr(String rule, String change, Invoice passing, Invoice violating) {
        error(rule, Profile.XRECHNUNG, change, passing, violating);
    }

    private void xrWarning(String rule, String change, Invoice passing, Invoice violating) {
        warning(rule, Profile.XRECHNUNG, change, passing, violating);
    }

    private void error(String rule, Profile profile, String change, Invoice passing, Invoice violating) {
        cases.add(new RuleCase(rule, profile, Severity.ERROR, change, passing, violating));
    }

    private void warning(String rule, Profile profile, String change, Invoice passing, Invoice violating) {
        cases.add(new RuleCase(rule, profile, Severity.WARNING, change, passing, violating));
    }

    // ---------------------------------------------------------------- changing one term of an invoice

    private static Invoice with(Invoice invoice, UnaryOperator<Invoice.Builder> change) {
        return change.apply(invoice.toBuilder()).build();
    }

    private static Invoice seller(Invoice invoice, UnaryOperator<Seller.Builder> change) {
        return invoice.toBuilder().seller(change.apply(invoice.seller().toBuilder()).build()).build();
    }

    private static Invoice buyer(Invoice invoice, UnaryOperator<Buyer.Builder> change) {
        return invoice.toBuilder().buyer(change.apply(invoice.buyer().toBuilder()).build()).build();
    }

    private static Invoice totals(Invoice invoice, UnaryOperator<DocumentTotals.Builder> change) {
        return invoice.toBuilder().totals(change.apply(invoice.totals().toBuilder()).build()).build();
    }

    private static Invoice delivery(Invoice invoice, UnaryOperator<DeliveryInformation.Builder> change) {
        DeliveryInformation.Builder delivery = invoice.delivery() == null ? DeliveryInformation.builder()
                : invoice.delivery().toBuilder();
        return invoice.toBuilder().delivery(change.apply(delivery).build()).build();
    }

    private static Invoice payment(Invoice invoice, UnaryOperator<PaymentInstructions.Builder> change) {
        return invoice.toBuilder().paymentInstructions(change.apply(invoice.paymentInstructions().toBuilder()).build())
                .build();
    }

    private static Invoice line(Invoice invoice, int index, UnaryOperator<InvoiceLine.Builder> change) {
        List<InvoiceLine> lines = new ArrayList<>(invoice.lines());
        lines.set(index, change.apply(lines.get(index).toBuilder()).build());
        return invoice.toBuilder().lines(lines).build();
    }

    private static Invoice item(Invoice invoice, int line, UnaryOperator<ItemInformation.Builder> change) {
        return line(invoice, line, l -> l.item(change.apply(invoice.lines().get(line).item().toBuilder()).build()));
    }

    private static Invoice price(Invoice invoice, int line, UnaryOperator<PriceDetails.Builder> change) {
        return line(invoice, line, l -> l.price(change.apply(invoice.lines().get(line).price().toBuilder()).build()));
    }

    private static Invoice lineAllowance(Invoice invoice, int line, UnaryOperator<LineAllowanceCharge.Builder> change) {
        List<LineAllowanceCharge> entries = new ArrayList<>(invoice.lines().get(line).allowances());
        entries.set(0, change.apply(entries.get(0).toBuilder()).build());
        return line(invoice, line, l -> l.allowances(entries));
    }

    private static Invoice lineCharge(Invoice invoice, int line, UnaryOperator<LineAllowanceCharge.Builder> change) {
        List<LineAllowanceCharge> entries = new ArrayList<>(invoice.lines().get(line).charges());
        entries.set(0, change.apply(entries.get(0).toBuilder()).build());
        return line(invoice, line, l -> l.charges(entries));
    }

    private static Invoice allowance(Invoice invoice, int index, UnaryOperator<DocumentAllowanceCharge.Builder> change) {
        List<DocumentAllowanceCharge> entries = new ArrayList<>(invoice.allowances());
        entries.set(index, change.apply(entries.get(index).toBuilder()).build());
        return invoice.toBuilder().allowances(entries).build();
    }

    private static Invoice charge(Invoice invoice, int index, UnaryOperator<DocumentAllowanceCharge.Builder> change) {
        List<DocumentAllowanceCharge> entries = new ArrayList<>(invoice.charges());
        entries.set(index, change.apply(entries.get(index).toBuilder()).build());
        return invoice.toBuilder().charges(entries).build();
    }

    private static Invoice breakdown(Invoice invoice, int index, UnaryOperator<VatBreakdown.Builder> change) {
        List<VatBreakdown> entries = new ArrayList<>(invoice.vatBreakdowns());
        entries.set(index, change.apply(entries.get(index).toBuilder()).build());
        return invoice.toBuilder().vatBreakdowns(entries).build();
    }

    private static Invoice document(Invoice invoice, int index, UnaryOperator<AdditionalDocument.Builder> change) {
        List<AdditionalDocument> entries = new ArrayList<>(invoice.additionalDocuments());
        entries.set(index, change.apply(entries.get(index).toBuilder()).build());
        return invoice.toBuilder().additionalDocuments(entries).build();
    }

    private static <T> List<T> without(List<T> list, int index) {
        List<T> copy = new ArrayList<>(list);
        copy.remove(index);
        return copy;
    }

    private static int breakdownIndex(Invoice invoice, VatCategory category) {
        for (int i = 0; i < invoice.vatBreakdowns().size(); i++) {
            if (category.equals(invoice.vatBreakdowns().get(i).category())) {
                return i;
            }
        }
        throw new IllegalStateException("No breakdown of " + category);
    }

    private static int lineIndex(Invoice invoice, String identifier) {
        for (int i = 0; i < invoice.lines().size(); i++) {
            if (identifier.equals(invoice.lines().get(i).identifier())) {
                return i;
            }
        }
        throw new IllegalStateException("No line " + identifier);
    }

    private static Amount plus(Amount amount, String difference) {
        return amount.plus(Amount.of(difference));
    }

    private static Percentage rate(String rate) {
        return rate == null ? null : Percentage.of(rate);
    }

    private static LineVatInformation vat(VatCategory category, String rate) {
        return rate == null ? LineVatInformation.of(category) : LineVatInformation.of(category, Percentage.of(rate));
    }
}
