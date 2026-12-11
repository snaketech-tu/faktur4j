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
import eu.snaketech.faktur4j.pdf.check.VisibleText.Sign;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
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
    @CsvSource(delimiter = '|', value = {"1070 €|EUR", "1070 EUR|EUR", "EUR 1 070|EUR", "€1070|EUR", "1070 Euro|EUR",
        "1'070 CHF|CHF", "Fr. 1070|CHF", "SFr. 1070|CHF", "1070 kr|SEK", "1070 kr.|DKK", "1 070 zł|PLN",
        "1070 SEK|SEK", "$1070|USD", "1070 RSD|RSD", "1070 €|"})
    void wholeAmountsMayBeShownWithoutDecimalsNextToTheirCurrency(String shown, String currency) {
        assertThat(VisibleText.of("Steuerbetrag " + shown)
                .containsAmount(Forms.wholeAmount(new BigDecimal("1070")), Sign.POSITIVE, currency, true))
                .as(shown).isTrue();
        assertThat(VisibleText.of("Steuerbetrag " + shown).containsNumber(Forms.amount(new BigDecimal("1070"))))
                .as(shown).isFalse();
    }

    @ParameterizedTest
    @ValueSource(strings = {"1070", "1070 Stück", "Hausnummer 1070", "1070 %", "Europa 1070", "1070 Eure",
        "1,070 €/kWh", "1.070 EUR", "1070 CHF", "Fr. 1070", "1070 kr", "$1070", "1070 USD"})
    void wholeAmountsWithoutDecimalsNeedTheirCurrency(String shown) {
        assertThat(VisibleText.of(shown).containsAmount(Forms.wholeAmount(new BigDecimal("1070")), Sign.POSITIVE,
                "EUR", true)).as(shown).isFalse();
    }

    @Test
    void wholeAmountFormsAreOnlyMadeForWholeAmounts() {
        assertThat(Forms.wholeAmount(new BigDecimal("21.30"))).isEmpty();
        assertThat(Forms.wholeAmount(new BigDecimal("-1070.00"))).contains("1070", "1 070", "1'070")
                .doesNotContain("1.070", "1,070");
        // Without a currency of the invoice, any currency counts.
        assertThat(VisibleText.of("1070 SEK").containsAmount(Forms.wholeAmount(new BigDecimal("1070")),
                Sign.POSITIVE, null, true)).isTrue();
        assertThat(VisibleText.of("1070 lightyears").containsAmount(Forms.wholeAmount(new BigDecimal("1070")),
                Sign.POSITIVE, null, true)).isFalse();
    }

    @ParameterizedTest
    @ValueSource(strings = {"-100,00", "- 100,00", "(100,00)", "100,00-", "\u2212100,00", "\u2013100.00", "-€ 100,00",
        "-€100,00", "€ -100,00", "EUR -100,00", "(100,00 €)", "(€ 100,00)", "-100,00 EUR", "Summe:-100,00EUR",
        "- € 100,00"})
    void aNegativeAmountIsFoundOnlyWithItsSign(String shown) {
        VisibleText text = VisibleText.of("Gesamt " + shown + " netto");
        List<String> forms = Forms.amount(new BigDecimal("-100"));
        assertThat(text.containsAmount(forms, Sign.NEGATIVE, "EUR", false)).as(shown).isTrue();
        assertThat(text.containsAmount(forms, Sign.EITHER, "EUR", false)).as(shown).isTrue();
        if (!shown.startsWith("- ")) {
            assertThat(text.containsAmount(forms, Sign.POSITIVE, "EUR", false)).as(shown).isFalse();
        }
    }

    @ParameterizedTest
    @ValueSource(strings = {"100,00", "100.00 EUR", "€ 100,00", "Summe: 100,00", "(Netto 100,00 €, 19 %)",
        "100,00-200,00", "Pos. 1 - 100,00"})
    void aPositiveAmountIsFoundWithoutASign(String shown) {
        VisibleText text = VisibleText.of("Gesamt " + shown);
        List<String> forms = Forms.amount(new BigDecimal("100"));
        assertThat(text.containsAmount(forms, Sign.POSITIVE, "EUR", false)).as(shown).isTrue();
        if (!shown.contains("- ")) {
            assertThat(text.containsAmount(forms, Sign.NEGATIVE, "EUR", false)).as(shown).isFalse();
        }
    }

    @ParameterizedTest
    @ValueSource(strings = {"100,00 USD", "USD 100,00", "$ 100.00", "100,00 CHF", "£100.00", "100,00 kr"})
    void anAmountInAnotherCurrencyDoesNotCount(String shown) {
        List<String> forms = Forms.amount(new BigDecimal("100"));
        assertThat(VisibleText.of("Total " + shown).containsAmount(forms, Sign.POSITIVE, "EUR", false))
                .as(shown).isFalse();
        assertThat(VisibleText.of("Total " + shown + ", 100,00").containsAmount(forms, Sign.POSITIVE, "EUR", false))
                .as(shown).isTrue();
        assertThat(VisibleText.of("Total " + shown).containsAmount(forms, Sign.POSITIVE, null, false))
                .as(shown).isTrue();
    }

    @Test
    void theSignOfTheTotalsIsChecked() {
        Invoice negative = negated(INVOICE);
        String positiveText = text(INVOICE, german(INVOICE.issueDate()), german(INVOICE.totals().totalWithVat()));

        assertThat(rules(VisibleContentCheck.create().check(negative, positiveText)))
                .containsExactly("VIS-06", "VIS-07", "VIS-08", "VIS-09");
        String negativeText = text(negative, german(negative.issueDate()), german(negative.totals().totalWithVat()));
        assertThat(VisibleContentCheck.create().check(negative, negativeText).issues()).isEmpty();
        // An invoice with positive totals that are shown negative contradicts itself as well.
        assertThat(rules(VisibleContentCheck.create().check(INVOICE, negativeText)))
                .containsExactly("VIS-06", "VIS-07", "VIS-08", "VIS-09");
    }

    @Test
    void aCreditNoteMayShowItsAmountsWithEitherSign() {
        Invoice creditNote = INVOICE.toBuilder().typeCode("381").build();
        String text = text(creditNote, german(creditNote.issueDate()), "-" + german(INVOICE.totals().totalWithVat()));

        assertThat(VisibleContentCheck.create().check(creditNote, text.replace("Netto ", "Netto -")).issues())
                .isEmpty();
        assertThat(VisibleContentCheck.create().check(creditNote, text(creditNote, german(creditNote.issueDate()),
                german(INVOICE.totals().totalWithVat()))).issues()).isEmpty();
    }

    @Test
    void totalsInAnotherCurrencyAreReported() {
        String due = german(INVOICE.totals().amountDueForPayment());
        String text = text(INVOICE, german(INVOICE.issueDate()), german(INVOICE.totals().totalWithVat()))
                .replace(" EUR", " USD").replace("Zu zahlen " + due, "Zu zahlen " + due + " USD");

        assertThat(rules(VisibleContentCheck.create().check(INVOICE, text))).containsExactly("VIS-08", "VIS-09");
        assertThat(VisibleContentCheck.create().check(INVOICE, text.replace("USD", "EUR")).issues()).isEmpty();
    }

    private static Invoice negated(Invoice invoice) {
        return invoice.toBuilder().totals(invoice.totals().toBuilder()
                .totalWithoutVat(invoice.totals().totalWithoutVat().negate())
                .totalVat(invoice.totals().totalVat().negate())
                .totalWithVat(invoice.totals().totalWithVat().negate())
                .amountDueForPayment(invoice.totals().amountDueForPayment().negate()).build()).build();
    }

    private static String german(Amount amount) {
        return amount.toPlainString().replace('.', ',');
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
        assertThat(VisibleText.of(shown).containsAmount(Forms.wholeAmount(new BigDecimal("1070")), Sign.POSITIVE,
                "EUR", true)).as(shown).isFalse();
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
    @ValueSource(strings = {"15.12.2026", "05.12.2025", "05.12.20261", "06.12.2026", "2026-12-50", "12.05.2026",
        "12-05-2026", "12.5.26"})
    void otherDatesAreNotTaken(String shown) {
        assertThat(VisibleText.of("Datum " + shown).containsNumber(Forms.date(LocalDate.of(2026, 12, 5))))
                .as(shown).isFalse();
    }

    @Test
    void aDateWithTheMonthFirstIsOnlyTakenWithSlashes() {
        LocalDate fifthOfApril = LocalDate.of(2026, 4, 5);
        assertThat(VisibleText.of("Datum 04.05.2026").containsNumber(Forms.date(fifthOfApril))).isFalse();
        assertThat(VisibleText.of("Datum 04-05-2026").containsNumber(Forms.date(fifthOfApril))).isFalse();
        assertThat(VisibleText.of("Datum 05.04.2026").containsNumber(Forms.date(fifthOfApril))).isTrue();
        // With slashes the order cannot be told: 04/05/2026 is the 5th of April in the United States.
        assertThat(VisibleText.of("Date 04/05/2026").containsNumber(Forms.date(fifthOfApril))).isTrue();
        assertThat(VisibleText.of("Date 05/04/2026").containsNumber(Forms.date(fifthOfApril))).isTrue();
    }

    @ParameterizedTest
    @ValueSource(strings = {"5 dicembre 2026", "5 dic. 2026", "5 de diciembre de 2026", "5 dic 2026", "5 december 2026",
        "5 dec. 2026", "5 de dezembro de 2026", "5 dez. 2026", "5 décembre 2026"})
    void monthNamesOfTheLargerEuropeanLanguagesAreKnown(String shown) {
        assertThat(VisibleText.of("Data " + shown).containsNumber(Forms.date(LocalDate.of(2026, 12, 5))))
                .as(shown).isTrue();
    }

    @ParameterizedTest
    @ValueSource(strings = {"5 marzo 2027", "5 mrt 2027", "5 maart 2027", "5 de março de 2027", "5 de marzo de 2027"})
    void marchIsKnownInEveryLanguage(String shown) {
        assertThat(VisibleText.of(shown).containsNumber(Forms.date(LocalDate.of(2027, 3, 5)))).as(shown).isTrue();
        assertThat(VisibleText.of(shown).containsNumber(Forms.date(LocalDate.of(2027, 5, 5)))).as(shown).isFalse();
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
    void theSharpSIsTheSameAsTwoEsses() {
        assertThat(VisibleText.of("WEISS GMBH").containsLetters("Wei\u00df GmbH")).isTrue();
        assertThat(VisibleText.of("Wei\u00df GmbH").containsLetters("WEISS GMBH")).isTrue();
        assertThat(VisibleText.of("WEI\u1e9e GMBH").containsLetters("Weiss GmbH")).isTrue();
        assertThat(VisibleText.of("\u0152uvre \u00c6sir").containsLetters("oeuvre aesir")).isTrue();
        assertThat(VisibleText.of("WEIS GMBH").containsLetters("Wei\u00df GmbH")).isFalse();
    }

    @Test
    void aTradingNameStandsForTheName() {
        Invoice invoice = INVOICE.toBuilder()
                .seller(INVOICE.seller().toBuilder().name("Acme Holding Europe GmbH").tradingName("ACME").build())
                .buyer(INVOICE.buyer().toBuilder().name("Kunde Beteiligungs AG").tradingName("Kundenmarkt").build())
                .build();
        String text = text(INVOICE, german(INVOICE.issueDate()), german(INVOICE.totals().totalWithVat()))
                .replace(INVOICE.seller().name(), "ACME").replace(INVOICE.buyer().name(), "Kundenmarkt");

        assertThat(VisibleContentCheck.create().check(invoice, text).issues()).isEmpty();
        ValidationResult neither = VisibleContentCheck.create().check(invoice, text.replace("ACME", "Other"));
        assertThat(neither.issues()).extracting(Issue::message).containsExactly(
                "The seller name 'Acme Holding Europe GmbH' (trading name 'ACME') is not shown in the visible document.");
    }

    @ParameterizedTest
    @CsvSource(delimiter = '|', value = {
        "21/815/08150|Steuernummer 1121081508150",
        "1121081508150|St.-Nr. 21/815/08150",
        "181/815/08155|Steuernummer: 9181081508155",
        "9181081508155|Steuernr. 181/815/08155",
        "013 815 08153|Steuernummer 2613081508153",
        "2613081508153|Steuernummer 013 815 08153",
        "133/8150/8159|5133081508159",
        "22/815/0815/4|2722081508154",
        "21/815/08150|Steuernummer 21 815 08150",
    })
    void aGermanTaxNumberIsFoundInBothForms(String inXml, String shown) {
        assertThat(VisibleText.of(shown).containsTaxNumber(inXml)).isTrue();
    }

    @ParameterizedTest
    @CsvSource(delimiter = '|', value = {
        "21/815/08150|Steuernummer 1121081508151",
        "21/815/08150|Steuernummer 1122081508150",
        "1121081508150|St.-Nr. 21/815/08151",
        "21/815/08150|Steuernummer 1121181508150",
        "ATU12345678|ATU 1234 5679",
        "12345|Nr. 12346",
    })
    void anotherTaxNumberIsNotTaken(String inXml, String shown) {
        assertThat(VisibleText.of(shown).containsTaxNumber(inXml)).isFalse();
    }

    @Test
    void eitherTheVatIdentifierOrTheTaxNumberOfTheSellerIsEnough() {
        Invoice both = INVOICE.toBuilder().seller(INVOICE.seller().toBuilder()
                .taxRegistrationIdentifier("21/815/08150").build()).build();
        String text = text(INVOICE, german(INVOICE.issueDate()), german(INVOICE.totals().totalWithVat()));
        String withTaxNumber = text.replace(INVOICE.seller().vatIdentifier(), "1121081508150");

        assertThat(VisibleContentCheck.create().check(both, text).issues()).isEmpty();
        assertThat(VisibleContentCheck.create().check(both, withTaxNumber).issues()).isEmpty();
        ValidationResult neither = VisibleContentCheck.create().check(both,
                text.replace(INVOICE.seller().vatIdentifier(), "nothing"));
        assertThat(neither.issues()).extracting(Issue::path).containsExactly("BT-31");
        assertThat(neither.issues().get(0).message()).contains("(or tax registration identifier 21/815/08150)");
        Invoice taxNumberOnly = INVOICE.toBuilder().seller(INVOICE.seller().toBuilder().vatIdentifier(null)
                .taxRegistrationIdentifier("21/815/08150").build()).build();
        assertThat(VisibleContentCheck.create().check(taxNumberOnly, text).issues()).extracting(Issue::path)
                .containsExactly("BT-32");
        assertThat(VisibleContentCheck.create().check(taxNumberOnly, withTaxNumber).issues()).isEmpty();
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
