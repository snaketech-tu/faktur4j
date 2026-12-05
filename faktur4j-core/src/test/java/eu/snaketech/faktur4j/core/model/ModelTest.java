package eu.snaketech.faktur4j.core.model;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import eu.snaketech.faktur4j.core.types.Amount;
import eu.snaketech.faktur4j.core.types.CurrencyCode;
import eu.snaketech.faktur4j.core.types.Quantity;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

class ModelTest {

    @Test
    void minimalInvoiceKeepsItsValues() {
        Invoice invoice = InvoiceFixtures.minimal();

        assertThat(invoice.number()).isEqualTo("2026-0001");
        assertThat(invoice.issueDate()).isEqualTo(LocalDate.of(2026, 12, 4));
        assertThat(invoice.currency()).isEqualTo(CurrencyCode.EUR);
        assertThat(invoice.seller().postalAddress().countryCode()).isEqualTo("DE");
        assertThat(invoice.lines()).hasSize(1);
        assertThat(invoice.lines().get(0).vat().category()).isSameAs(VatCategory.STANDARD_RATE);
        assertThat(invoice.totals().amountDueForPayment()).isEqualTo(Amount.of("119"));
        assertThat(invoice.payee()).isNull();
        assertThat(invoice.notes()).isEmpty();
    }

    @Test
    void fullInvoiceKeepsItsValues() {
        Invoice invoice = InvoiceFixtures.full();

        assertThat(invoice.vatPointDateCode()).isEqualTo(VatPointDateCode.DELIVERY_DATE);
        assertThat(invoice.invoicedObjectIdentifier()).isEqualTo(Identifier.of("OBJ-18", "AWV"));
        assertThat(invoice.processControl().businessProcessType())
                .isEqualTo("urn:fdc:peppol.eu:2017:poacc:billing:01:1.0");
        assertThat(invoice.seller().identifiers()).containsExactly(Identifier.of("4000001123452", "0088"));
        assertThat(invoice.buyer().electronicAddress().schemeId()).isEqualTo("0204");
        assertThat(invoice.allowances().get(0).reason()).isEqualTo("Discount");
        assertThat(invoice.charges().get(0).reason()).isEqualTo("Freight");
        InvoiceLine line = invoice.lines().get(0);
        assertThat(line.allowances().get(0).reason()).isEqualTo("Line discount");
        assertThat(line.charges().get(0).reason()).isEqualTo("Packing");
        assertThat(line.item().classifications()).extracting(ItemClassification::code)
                .containsExactly("30192000", "43211500");
        assertThat(line.item().classifications().get(1).listId()).isNull();
        assertThat(invoice.delivery().invoicingPeriod().endDate()).isEqualTo(LocalDate.of(2026, 11, 30));
    }

    @Test
    void lineSubtypesHaveTheirCodesAndOnlyDetailLinesCount() {
        assertThat(LineSubtype.forCode(" GROUP ")).isEqualTo(LineSubtype.GROUP);
        assertThat(LineSubtype.forCode("DETAIL").code()).isEqualTo("DETAIL");
        assertThat(LineSubtype.forCode("PREMIUM")).isNull();
        assertThat(LineSubtype.forCode(null)).isNull();
        InvoiceLine line = InvoiceFixtures.minimal().lines().get(0);
        assertThat(LineSubtype.counts(line)).isTrue();
        assertThat(LineSubtype.counts(line.toBuilder().subtype(LineSubtype.DETAIL).build())).isTrue();
        assertThat(LineSubtype.counts(line.toBuilder().subtype(LineSubtype.GROUP).build())).isFalse();
        assertThat(LineSubtype.counts(line.toBuilder().subtype(LineSubtype.INFORMATION).build())).isFalse();
    }

    @Test
    void aLogisticsServiceChargeNeedsDescriptionAmountAndCategory() {
        assertThatThrownBy(() -> LogisticsServiceCharge.of(null, Amount.of("1"), VatCategory.EXEMPT, null))
                .isInstanceOf(NullPointerException.class);
        assertThatThrownBy(() -> LogisticsServiceCharge.of("Freight", null, VatCategory.EXEMPT, null))
                .isInstanceOf(NullPointerException.class);
        assertThatThrownBy(() -> LogisticsServiceCharge.of("Freight", Amount.of("1"), null, null))
                .isInstanceOf(NullPointerException.class);
        LogisticsServiceCharge charge = LogisticsServiceCharge.of("Freight", Amount.of("1"), VatCategory.EXEMPT, null);
        assertThat(charge.vatRate()).isNull();
        assertThat(charge).isEqualTo(LogisticsServiceCharge.of("Freight", Amount.of("1"), VatCategory.EXEMPT, null));
        assertThat(charge.toString()).contains("Freight");
    }

    @Test
    void anInvoiceNeedsExtendedOnlyForSubLinesAndLogisticsCharges() {
        Invoice invoice = InvoiceFixtures.minimal();
        assertThat(Profile.needsExtended(invoice)).isFalse();
        InvoiceLine line = invoice.lines().get(0);
        assertThat(Profile.needsExtended(invoice.toBuilder()
                .lines(Collections.singletonList(line.toBuilder().subtype(LineSubtype.DETAIL).build())).build()))
                .isTrue();
        assertThat(Profile.needsExtended(invoice.toBuilder()
                .lines(Collections.singletonList(line.toBuilder().parentIdentifier("0").build())).build())).isTrue();
        assertThat(Profile.needsExtended(invoice.toBuilder().addLogisticsServiceCharge(
                LogisticsServiceCharge.of("Freight", Amount.of("1"), VatCategory.EXEMPT, null)).build())).isTrue();
    }

    /**
     * Walks the full invoice and checks every model object in it: each accessor returns a value
     * (so the fixture sets every term and each setter reaches its field), each list cannot be
     * modified, and rebuilding through the builder, also with the list setters, gives an equal
     * object.
     */
    @Test
    void everyTermOfTheFullInvoiceIsSetAndSurvivesRebuilding() throws Exception {
        Map<Object, Boolean> visited = new IdentityHashMap<>();
        List<Class<?>> classes = new ArrayList<>();
        walk(InvoiceFixtures.full(), visited, classes);

        assertThat(classes).contains(Invoice.class, Seller.class, Buyer.class, Payee.class,
                SellerTaxRepresentative.class, DeliveryInformation.class, Period.class, PostalAddress.class,
                Contact.class, PaymentInstructions.class, CreditTransfer.class, PaymentCard.class,
                DirectDebit.class, DocumentAllowanceCharge.class, DocumentTotals.class, VatBreakdown.class,
                AdditionalDocument.class, Attachment.class, InvoiceLine.class, LineAllowanceCharge.class,
                PriceDetails.class, LineVatInformation.class, ItemInformation.class,
                ItemClassification.class, ItemAttribute.class, Identifier.class, ElectronicAddress.class,
                InvoiceNote.class, ProcessControl.class, PrecedingInvoiceReference.class,
                LogisticsServiceCharge.class);
    }

    private static void walk(Object node, Map<Object, Boolean> visited, List<Class<?>> classes)
            throws Exception {
        if (!(node instanceof ModelObject) || visited.put(node, Boolean.TRUE) != null) {
            return;
        }
        Class<?> type = node.getClass();
        if (!classes.contains(type)) {
            classes.add(type);
        }
        for (Method accessor : accessors(type)) {
            Object value = accessor.invoke(node);
            assertThat(value).as("%s.%s()", type.getSimpleName(), accessor.getName()).isNotNull();
            if (value instanceof List) {
                List<?> list = (List<?>) value;
                assertThat(list).as("%s.%s()", type.getSimpleName(), accessor.getName()).isNotEmpty();
                assertThatThrownBy(list::clear).isInstanceOf(UnsupportedOperationException.class);
                // Only the first entry: later ones may leave optional terms out on purpose.
                walk(list.get(0), visited, classes);
            } else {
                walk(value, visited, classes);
            }
        }
        checkRebuild(node);
    }

    private static List<Method> accessors(Class<?> type) {
        List<Method> result = new ArrayList<>();
        for (Method method : type.getDeclaredMethods()) {
            if (Modifier.isPublic(method.getModifiers()) && !Modifier.isStatic(method.getModifiers())
                    && method.getParameterCount() == 0 && !method.getName().equals("toBuilder")) {
                result.add(method);
            }
        }
        return result;
    }

    private static void checkRebuild(Object node) throws Exception {
        Method toBuilder;
        try {
            toBuilder = node.getClass().getMethod("toBuilder");
        } catch (NoSuchMethodException e) {
            return; // a small value class without a builder
        }
        Object builder = toBuilder.invoke(node);
        Method build = builder.getClass().getMethod("build");
        assertThat(build.invoke(builder)).isEqualTo(node).hasSameHashCodeAs(node).isNotSameAs(node);

        // Every list setter, given the current entries, leaves the object unchanged.
        for (Method setter : builder.getClass().getMethods()) {
            if (setter.getParameterCount() == 1 && setter.getParameterTypes()[0] == Collection.class) {
                Object current = node.getClass().getMethod(setter.getName()).invoke(node);
                Object rebuilt = build.invoke(setter.invoke(node.getClass().getMethod("toBuilder").invoke(node),
                        current));
                assertThat(rebuilt).as(setter.getName()).isEqualTo(node);

                Object emptied = build.invoke(setter.invoke(toBuilder.invoke(node), Collections.emptyList()));
                assertThat(emptied).as(setter.getName()).isNotEqualTo(node);

                Object target = toBuilder.invoke(node);
                assertThatThrownBy(() -> invoke(setter, target, Arrays.asList((Object) null)))
                        .isInstanceOf(NullPointerException.class);
                assertThat(build.invoke(target)).as("unchanged after a refused %s", setter.getName())
                        .isEqualTo(node);
            }
        }
    }

    private static void invoke(Method method, Object target, Object argument) throws Throwable {
        try {
            method.invoke(target, argument);
        } catch (InvocationTargetException e) {
            throw e.getCause();
        }
    }

    @Test
    void builtObjectsDoNotChangeWhenTheBuilderDoes() {
        InvoiceLine line = InvoiceFixtures.minimal().lines().get(0);
        Invoice.Builder builder = Invoice.builder().number("1").addLine(line);
        Invoice first = builder.build();

        builder.number("2").addLine(line);
        Invoice second = builder.build();

        assertThat(first.number()).isEqualTo("1");
        assertThat(first.lines()).hasSize(1);
        assertThat(second.number()).isEqualTo("2");
        assertThat(second.lines()).hasSize(2);
    }

    @Test
    void listSettersCopyTheirArgument() {
        List<InvoiceNote> notes = new ArrayList<>();
        notes.add(InvoiceNote.of("one"));
        Invoice.Builder builder = Invoice.builder().notes(notes);
        notes.add(InvoiceNote.of("two"));

        assertThat(builder.build().notes()).containsExactly(InvoiceNote.of("one"));
    }

    @Test
    void addersRefuseNull() {
        assertThatThrownBy(() -> Invoice.builder().addLine(null))
                .isInstanceOf(NullPointerException.class)
                .hasMessage("Invoice lines must not contain null");
        assertThatThrownBy(() -> Invoice.builder().lines(null)).isInstanceOf(NullPointerException.class);
    }

    @Test
    void anEmptyBuilderBuildsAnEmptyInvoice() {
        Invoice invoice = Invoice.builder().build();

        assertThat(invoice.number()).isNull();
        assertThat(invoice.lines()).isEmpty();
        assertThat(invoice).hasToString("Invoice{}").isEqualTo(Invoice.builder().build());
    }

    @Test
    void settingNullRemovesAValue() {
        Invoice invoice = InvoiceFixtures.minimal().toBuilder().seller(null).build();

        assertThat(invoice.seller()).isNull();
        assertThat(invoice).isNotEqualTo(InvoiceFixtures.minimal());
    }

    @Test
    void equalityIsByValue() {
        Identifier id = Identifier.of("1", "0088");

        assertThat(id).isEqualTo(id)
                .isEqualTo(Identifier.of("1", "0088"))
                .hasSameHashCodeAs(Identifier.of("1", "0088"))
                .isNotEqualTo(Identifier.of("1"))
                .isNotEqualTo(Identifier.of("2", "0088"))
                .isNotEqualTo(null)
                .isNotEqualTo("1");
        // Same values, different classes.
        assertThat(ItemAttribute.of("a", "b")).isNotEqualTo(Identifier.of("a", "b"));
        assertThat(InvoiceNote.of("a")).isNotEqualTo(Identifier.of("a"));
    }

    @Test
    void toStringShowsTheValuesThatAreSet() {
        assertThat(Identifier.of("4000001123452", "0088"))
                .hasToString("Identifier{value=4000001123452, schemeId=0088}");
        assertThat(Identifier.of("X")).hasToString("Identifier{value=X}");
        assertThat(InvoiceLine.builder().identifier("1").quantity(Quantity.of("2")).build())
                .hasToString("InvoiceLine{identifier=1, quantity=2}");
        assertThat(Seller.builder().addIdentifier(Identifier.of("X")).build())
                .hasToString("Seller{identifiers=[Identifier{value=X}]}");
    }

    @Test
    void smallObjectsNeedTheirMainValue() {
        assertThatThrownBy(() -> Identifier.of(null)).isInstanceOf(NullPointerException.class)
                .hasMessage("Identifier must not be null");
        assertThatThrownBy(() -> ElectronicAddress.of(null, "EM")).isInstanceOf(NullPointerException.class);
        assertThatThrownBy(() -> InvoiceNote.of(null)).isInstanceOf(NullPointerException.class);
        assertThatThrownBy(() -> ProcessControl.of(null)).isInstanceOf(NullPointerException.class);
        assertThatThrownBy(() -> PrecedingInvoiceReference.of(null)).isInstanceOf(NullPointerException.class);
        assertThatThrownBy(() -> PaymentCard.of(null)).isInstanceOf(NullPointerException.class);
        assertThatThrownBy(() -> LineVatInformation.of(null)).isInstanceOf(NullPointerException.class);
        assertThatThrownBy(() -> ItemClassification.of(null)).isInstanceOf(NullPointerException.class);
        assertThatThrownBy(() -> ItemAttribute.of(null, "value")).isInstanceOf(NullPointerException.class);
    }

    @Test
    void shortFactoriesLeaveTheOtherValuesEmpty() {
        assertThat(ElectronicAddress.of("x@example.com").schemeId()).isNull();
        assertThat(InvoiceNote.of("text").subjectCode()).isNull();
        assertThat(ProcessControl.of("urn:cen.eu:en16931:2017").businessProcessType()).isNull();
        assertThat(PrecedingInvoiceReference.of("1").issueDate()).isNull();
        assertThat(PaymentCard.of("1234").holderName()).isNull();
        assertThat(LineVatInformation.of(VatCategory.EXEMPT).rate()).isNull();
        assertThat(ItemAttribute.of("Colour").value()).isNull();
        assertThat(ItemClassification.of("43211500", "TST")).isEqualTo(ItemClassification.of("43211500", "TST", null));
        assertThat(Period.of(null, null)).hasToString("Period{}");
    }
}
