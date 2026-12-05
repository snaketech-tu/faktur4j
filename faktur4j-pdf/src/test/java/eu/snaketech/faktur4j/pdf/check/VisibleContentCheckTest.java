package eu.snaketech.faktur4j.pdf.check;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import eu.snaketech.faktur4j.core.model.CreditTransfer;
import eu.snaketech.faktur4j.core.model.Invoice;
import eu.snaketech.faktur4j.core.rules.Issue;
import eu.snaketech.faktur4j.core.rules.Severity;
import eu.snaketech.faktur4j.core.rules.ValidationResult;
import eu.snaketech.faktur4j.core.samples.SampleInvoices;
import eu.snaketech.faktur4j.core.types.Amount;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class VisibleContentCheckTest {

    private static final Invoice INVOICE = SampleInvoices.standard();

    /** The text of a visible invoice that shows everything the check looks for. */
    private static String text(Invoice invoice, String date, String total) {
        StringBuilder text = new StringBuilder();
        text.append(invoice.seller().name()).append('\n');
        text.append("USt-IdNr. ").append(invoice.seller().vatIdentifier()).append('\n');
        text.append(invoice.buyer().name()).append(", ").append(invoice.buyer().vatIdentifier()).append('\n');
        text.append("Rechnung Nr. ").append(invoice.number()).append("  Datum: ").append(date).append('\n');
        text.append("Netto ").append(german(invoice.totals().totalWithoutVat())).append('\n');
        text.append("USt ").append(german(invoice.totals().totalVat())).append('\n');
        text.append("Brutto ").append(total).append(" EUR\n");
        text.append("Zu zahlen ").append(german(invoice.totals().amountDueForPayment())).append('\n');
        for (CreditTransfer transfer : invoice.paymentInstructions().creditTransfers()) {
            text.append("IBAN ").append(transfer.accountIdentifier()).append('\n');
        }
        return text.toString();
    }

    private static String german(Amount amount) {
        return amount.toPlainString().replace('.', ',');
    }

    private static List<String> rules(ValidationResult result) {
        List<String> rules = new ArrayList<>();
        for (Issue issue : result.issues()) {
            rules.add(issue.ruleId());
        }
        return rules;
    }

    @Test
    void aMatchingDocumentPasses() {
        String text = text(INVOICE, german(INVOICE.issueDate()), german(INVOICE.totals().totalWithVat()));
        ValidationResult result = VisibleContentCheck.create().check(INVOICE, text);
        assertThat(result.issues()).isEmpty();
        assertThat(result.isValid()).isTrue();
    }

    private static String german(LocalDate date) {
        return String.format("%02d.%02d.%d", date.getDayOfMonth(), date.getMonthValue(), date.getYear());
    }

    @Test
    void everyDifferenceIsReported() {
        Invoice other = INVOICE.toBuilder().number("OTHER-1").issueDate(INVOICE.issueDate().plusDays(1)).build();
        // The total with VAT is also the amount due, so both are shown wrong.
        String text = text(other, german(other.issueDate()), "1.000,00")
                .replace(INVOICE.seller().name(), "Someone Else")
                .replace(INVOICE.buyer().name(), "Another Buyer")
                .replace(german(INVOICE.totals().amountDueForPayment()), "1.000,00");

        ValidationResult result = VisibleContentCheck.create().check(INVOICE, text);

        assertThat(INVOICE.totals().amountDueForPayment()).isEqualTo(INVOICE.totals().totalWithVat());
        assertThat(rules(result)).containsExactly("VIS-01", "VIS-02", "VIS-03", "VIS-04", "VIS-08", "VIS-09");
        assertThat(result.isValid()).isFalse();
        assertThat(result.issues().get(0).message())
                .isEqualTo("The invoice number " + INVOICE.number() + " is not shown in the visible document.");
        assertThat(result.issues().get(4).path()).isEqualTo("BG-22/BT-112");
    }

    @Test
    void aDocumentWithoutTextCannotBeCompared() {
        ValidationResult result = VisibleContentCheck.create().check(INVOICE, " \n\t ");
        assertThat(result.issues()).containsExactly(Issue.of("VIS-00", Severity.WARNING, "PDF",
                "The visible document has no text (for example a scan), so it cannot be compared with the "
                        + "embedded XML."));
        assertThat(result.isValid()).isTrue();
    }

    @Test
    void argumentsMustBeGiven() {
        assertThatThrownBy(() -> VisibleContentCheck.create().check(null, ""))
                .isInstanceOf(NullPointerException.class);
        assertThatThrownBy(() -> VisibleContentCheck.create().check(INVOICE, null))
                .isInstanceOf(NullPointerException.class);
    }

    @ParameterizedTest
    @ValueSource(strings = {
        "1234,56", "1.234,56", "1,234.56", "1 234,56", "1 234,56", "1 234,56", "1'234.56",
        "1234.56", "€ 1.234,56", "1.234 ,56", "-1.234,56", "1.234,56-", "Summe:1.234,56EUR",
    })
    void amountsAreFoundInEveryUsualForm(String shown) {
        assertThat(VisibleText.of("Total " + shown).containsNumber(Forms.amount(new BigDecimal("1234.56"))))
                .as(shown).isTrue();
    }

    @ParameterizedTest
    @ValueSource(strings = {"11.234,56", "1.234,567", "234,56", "1.234,5", "21234.56", "1.234,56.7"})
    void amountsAreNotFoundInsideOtherNumbers(String shown) {
        assertThat(VisibleText.of("Total " + shown).containsNumber(Forms.amount(new BigDecimal("1234.56"))))
                .as(shown).isFalse();
    }

    @ParameterizedTest
    @ValueSource(strings = {"21,30", "21,3", "21.3 EUR", "Steuer:21,3"})
    void aTrailingZeroMayBeLeftOut(String shown) {
        assertThat(VisibleText.of(shown).containsNumber(Forms.amount(new BigDecimal("21.3")))).as(shown).isTrue();
    }

    @ParameterizedTest
    @ValueSource(strings = {"1070 €", "1070 EUR", "EUR 1 070", "€1070", "1070 Euro", "1'070 CHF", "Fr. 1070",
        "SFr. 1070", "1070 kr", "1 070 zł"})
    void wholeAmountsMayBeShownWithoutDecimalsNextToACurrency(String shown) {
        assertThat(VisibleText.of("Steuerbetrag " + shown)
                .containsNextToCurrency(Forms.wholeAmount(new BigDecimal("1070")), "EUR")).as(shown).isTrue();
        assertThat(VisibleText.of("Steuerbetrag " + shown).containsNumber(Forms.amount(new BigDecimal("1070"))))
                .as(shown).isFalse();
    }

    @ParameterizedTest
    @ValueSource(strings = {"1070", "1070 Stück", "Hausnummer 1070", "1070 %", "Europa 1070", "1070 Eure",
        "1,070 €/kWh", "1.070 EUR"})
    void wholeAmountsWithoutDecimalsNeedACurrency(String shown) {
        assertThat(VisibleText.of(shown).containsNextToCurrency(Forms.wholeAmount(new BigDecimal("1070")), "EUR"))
                .as(shown).isFalse();
    }

    @Test
    void wholeAmountFormsAreOnlyMadeForWholeAmounts() {
        assertThat(Forms.wholeAmount(new BigDecimal("21.30"))).isEmpty();
        assertThat(Forms.wholeAmount(new BigDecimal("-1070.00"))).contains("1070", "1 070", "1'070")
                .doesNotContain("1.070", "1,070");
        assertThat(VisibleText.of("1070 SEK").containsNextToCurrency(Forms.wholeAmount(new BigDecimal("1070")),
                "SEK")).isTrue();
        assertThat(VisibleText.of("1070 SEK").containsNextToCurrency(Forms.wholeAmount(new BigDecimal("1070")),
                null)).isFalse();
    }

    @Test
    void aQuantityIsNotTakenForAWholeTotal() {
        Invoice invoice = INVOICE.toBuilder().totals(INVOICE.totals().toBuilder()
                .totalWithVat(Amount.of("7000.00")).amountDueForPayment(Amount.of("7000.00")).build()).build();
        String text = text(invoice, german(invoice.issueDate()), "120,00")
                .replace(german(invoice.totals().amountDueForPayment()), "120,00") + "\nLieferung: 7000 Stück";

        // The quantity might be the total: a warning, not an error.
        ValidationResult wrong = VisibleContentCheck.create().check(invoice, text);
        assertThat(rules(wrong)).containsExactly("VIS-08", "VIS-09");
        assertThat(wrong.errors()).isEmpty();
        assertThat(wrong.warnings().get(0).message()).isEqualTo("The total with VAT 7000.00 is shown, if at all, "
                + "only as a number without decimals or currency.");
        // Without such a number, the wrong total is an error.
        ValidationResult missing = VisibleContentCheck.create().check(invoice, text.replace("7000 Stück", ""));
        assertThat(missing.errors()).extracting(Issue::ruleId).containsExactly("VIS-08", "VIS-09");
        // Next to its currency, the whole number counts, for both totals of that amount.
        assertThat(rules(VisibleContentCheck.create().check(invoice, text.replace("Brutto 120,00", "Brutto 7000"))))
                .isEmpty();
    }

    @ParameterizedTest
    @ValueSource(strings = {"21,31", "121,3", "1.070,50", "21070", "21070 €", "1070,5 €"})
    void shortenedFormsStillNeedTheRightDigits(String shown) {
        assertThat(VisibleText.of(shown).containsNumber(Forms.amount(new BigDecimal("21.3")))).as(shown).isFalse();
        assertThat(VisibleText.of(shown).containsNumber(Forms.amount(new BigDecimal("1070")))).as(shown).isFalse();
        assertThat(VisibleText.of(shown).containsNextToCurrency(Forms.wholeAmount(new BigDecimal("1070")), "EUR"))
                .as(shown).isFalse();
    }

    @ParameterizedTest
    @ValueSource(strings = {"USt 19 %", "USt 19%", "19,00 % MwSt", "MwSt. 19 %"})
    void amountsAreNotTakenFromPercentages(String shown) {
        assertThat(VisibleText.of(shown).containsNumber(Forms.amount(new BigDecimal("19")))).as(shown).isFalse();
        assertThat(VisibleText.of(shown + " Steuer 19,00 EUR").containsNumber(Forms.amount(new BigDecimal("19"))))
                .as(shown).isTrue();
    }

    @ParameterizedTest
    @ValueSource(strings = {"100,00", "100.00", "100,-", "100.--", "€ 100,00"})
    void wholeAmountsMayBeShortened(String shown) {
        assertThat(VisibleText.of(shown).containsNumber(Forms.amount(new BigDecimal("-100")))).as(shown).isTrue();
    }

    @ParameterizedTest
    @ValueSource(strings = {
        "05.12.2026", "5.12.2026", "05.12.26", "2026-12-05", "05/12/2026", "12/05/2026", "12/5/2026",
        "5. Dezember 2026", "05. Dez. 2026", "December 5, 2026", "5 December 2026", "5 décembre 2026",
        "Dec 5, 2026", "05-Dec-2026", "05. 12. 2026", "Datum:05.12.2026",
    })
    void datesAreFoundInEveryUsualForm(String shown) {
        assertThat(VisibleText.of("Datum " + shown).containsNumber(Forms.date(LocalDate.of(2026, 12, 5))))
                .as(shown).isTrue();
    }

    @ParameterizedTest
    @ValueSource(strings = {"15.12.2026", "05.12.2025", "05.12.20261", "06.12.2026", "2026-12-50"})
    void otherDatesAreNotTaken(String shown) {
        assertThat(VisibleText.of("Datum " + shown).containsNumber(Forms.date(LocalDate.of(2026, 12, 5))))
                .as(shown).isFalse();
    }

    @Test
    void theFirstOfTheMonthMayBeWrittenTheFrenchWay() {
        assertThat(VisibleText.of("le 1er mars 2027").containsNumber(Forms.date(LocalDate.of(2027, 3, 1))))
                .isTrue();
    }

    @ParameterizedTest
    @ValueSource(strings = {"5. März 2027", "5. Maerz 2027", "5. Mrz. 2027", "5 mars 2027", "5. Jänner 2027"})
    void monthNamesWithAccentsAreFound(String shown) {
        LocalDate date = shown.contains("nner") ? LocalDate.of(2027, 1, 5) : LocalDate.of(2027, 3, 5);
        assertThat(VisibleText.of(shown).containsNumber(Forms.date(date))).as(shown).isTrue();
    }

    @Test
    void theFrenchAugustIsFoundWithAndWithoutItsAccent() {
        assertThat(VisibleText.of("15 août 2027").containsNumber(Forms.date(LocalDate.of(2027, 8, 15)))).isTrue();
        assertThat(VisibleText.of("15 aout 2027").containsNumber(Forms.date(LocalDate.of(2027, 8, 15)))).isTrue();
        assertThat(VisibleText.of("15 aoû. 2027").containsNumber(Forms.date(LocalDate.of(2027, 8, 15)))).isTrue();
    }

    @Test
    void englishOrdinalDatesAreFound() {
        assertThat(VisibleText.of("Date: 22nd March 2027").containsNumber(Forms.date(LocalDate.of(2027, 3, 22))))
                .isTrue();
        assertThat(VisibleText.of("December 1st, 2026").containsNumber(Forms.date(LocalDate.of(2026, 12, 1))))
                .isTrue();
        assertThat(VisibleText.of("the 11th of May 2027").containsNumber(Forms.date(LocalDate.of(2027, 5, 11))))
                .isTrue();
        assertThat(VisibleText.of("December 21st, 2026").containsNumber(Forms.date(LocalDate.of(2026, 12, 1))))
                .isFalse();
    }

    @Test
    void accentsAndLigaturesDoNotMatter() {
        // "u" followed by a combining diaeresis, and the ligature fi, as some extractors give them.
        VisibleText text = VisibleText.of("Mu\u0308ller Pro\ufb01 Bu\u0308robedarf, Société Générale");
        assertThat(text.containsLetters("Müller Profi Bürobedarf")).isTrue();
        assertThat(text.containsLetters("Societe Generale")).isTrue();
        assertThat(text.containsToken("société")).isTrue();
        assertThat(text.containsLetters("Möller")).isFalse();
    }

    @Test
    void namesIgnoreCaseSpacingAndPunctuation() {
        VisibleText text = VisibleText.of("MUSTER-\nLIEFERANT  GmbH & Co.KG");
        assertThat(text.containsLetters("Muster Lieferant GmbH & Co. KG")).isTrue();
        assertThat(text.containsLetters("Muster Kunde GmbH")).isFalse();
        assertThat(text.containsLetters(" - ")).isTrue();
    }

    @Test
    void identifiersMustStandOnTheirOwn() {
        VisibleText text = VisibleText.of("Rechnung Nr. RE-2026-1001 vom");
        assertThat(text.containsToken("re-2026-1001")).isTrue();
        assertThat(text.containsToken("2026-100")).isFalse();
        assertThat(text.containsToken("RE-2026-10")).isFalse();
        assertThat(VisibleText.of("Rechnung Nr.RE 2026 1001").containsToken("RE-2026-1001")).isFalse();
        assertThat(VisibleText.of("Rechnung Nr. RE-2026- 1001").containsToken("RE-2026-1001")).isTrue();
        assertThat(text.containsToken("   ")).isTrue();
    }

    @Test
    void ibansAreComparedWithoutSpaces() {
        VisibleText text = VisibleText.of("IBAN: DE02 1203 0000 0000 2020 51");
        assertThat(text.containsLetters("DE02120300000000202051")).isTrue();
        assertThat(text.containsLetters("DE02120300000000202052")).isFalse();
    }

    @Test
    void anyTermOfTheInvoiceMayBeMissing() {
        Invoice empty = Invoice.builder().build();
        assertThat(VisibleContentCheck.create().check(empty, "Rechnung").issues()).isEmpty();
    }
}
