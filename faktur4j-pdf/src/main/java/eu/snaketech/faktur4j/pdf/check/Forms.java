package eu.snaketech.faktur4j.pdf.check;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/**
 * The ways in which invoices print amounts and dates, in lower case.
 *
 * <p>Written by hand rather than with the formatters of the JDK, so that the result does not
 * depend on the locale data of the platform the check runs on.
 */
final class Forms {

    /**
     * Month names in German, English, French, Italian, Spanish, Dutch and Portuguese, January
     * first. A name that two languages share is listed once.
     */
    private static final String[][] MONTHS = {
        {"januar", "jänner", "january", "janvier", "gennaio", "enero", "januari", "janeiro"},
        {"februar", "february", "février", "fevrier", "febbraio", "febrero", "februari", "fevereiro"},
        {"märz", "maerz", "march", "mars", "marzo", "maart", "março"},
        {"april", "avril", "aprile", "abril"},
        {"mai", "may", "maggio", "mayo", "mei", "maio"},
        {"juni", "june", "juin", "giugno", "junio", "junho"},
        {"juli", "july", "juillet", "luglio", "julio", "julho"},
        {"august", "août", "aout", "agosto", "augustus"},
        {"september", "septembre", "settembre", "septiembre", "setiembre", "setembro"},
        {"oktober", "october", "octobre", "ottobre", "octubre", "outubro"},
        {"november", "novembre", "noviembre", "novembro"},
        {"dezember", "december", "décembre", "decembre", "dicembre", "diciembre", "dezembro"},
    };

    /** Short month names; a full stop after them is optional. */
    private static final String[][] SHORT_MONTHS = {
        {"jan", "jän", "janv", "gen", "ene"},
        {"feb", "febr", "févr", "fevr", "fev"},
        {"mär", "mrz", "mar", "mrt"},
        {"apr", "avr", "abr"},
        {"mai", "may", "mag", "mei"},
        {"jun", "juin", "giu"},
        {"jul", "juil", "lug"},
        {"aug", "aoû", "ago"},
        {"sep", "sept", "set"},
        {"okt", "oct", "ott", "out"},
        {"nov"},
        {"dez", "dec", "déc", "dic"},
    };

    private static final char[] GROUPING = {'.', ',', ' ', '\'', '’'};

    private Forms() {
    }

    /**
     * Returns the ways of writing an amount with decimals, without its sign, which
     * {@link VisibleText#containsAmount} looks at around the amount. A whole amount is also found as
     * {@code 70,-} and {@code 70,--}; for {@code 70} alone see {@link #wholeAmount}.
     *
     * @param amount the amount with two decimals
     */
    static List<String> amount(BigDecimal amount) {
        BigDecimal value = amount.abs().setScale(2, RoundingMode.HALF_UP);
        String plain = value.toPlainString();
        int dot = plain.indexOf('.');
        String units = plain.substring(0, dot);
        String cents = plain.substring(dot + 1);
        Set<String> forms = new LinkedHashSet<>();
        addAmount(units, cents, forms);
        if (cents.equals("00")) {
            for (char decimal : new char[] {',', '.'}) {
                for (String whole : grouped(units, decimal)) {
                    forms.add(whole + decimal + "-");
                    forms.add(whole + decimal + "--");
                }
            }
        } else if (cents.endsWith("0")) {
            addAmount(units, cents.substring(0, 1), forms);
        }
        return new ArrayList<>(forms);
    }

    /**
     * Returns the ways of writing a whole amount without decimals, as some documents print it: 70
     * instead of 70,00. Such a number is easily a quantity, a house number or a year, so it only
     * counts next to a currency, see {@link VisibleText#containsAmount}. Grouping with a
     * full stop or a comma is left out, since {@code 1.070} and {@code 1,070} are also prices with
     * three decimals; a space or an apostrophe may group.
     *
     * @param amount the amount with two decimals
     * @return the forms, or none if the amount has cents
     */
    static List<String> wholeAmount(BigDecimal amount) {
        BigDecimal value = amount.abs().setScale(2, RoundingMode.HALF_UP);
        if (value.remainder(BigDecimal.ONE).signum() != 0) {
            return new ArrayList<>();
        }
        String units = value.setScale(0, RoundingMode.UNNECESSARY).toPlainString();
        Set<String> forms = new LinkedHashSet<>();
        for (String form : grouped(units, ',')) {
            if (form.indexOf('.') < 0) {
                forms.add(form);
            }
        }
        return new ArrayList<>(forms);
    }

    private static void addAmount(String units, String decimals, Set<String> forms) {
        for (char decimal : new char[] {',', '.'}) {
            for (String whole : grouped(units, decimal)) {
                forms.add(whole + decimal + decimals);
            }
        }
    }

    /** The units without grouping, and with every grouping mark that is not the decimal mark. */
    private static List<String> grouped(String units, char decimal) {
        List<String> forms = new ArrayList<>();
        forms.add(units);
        if (units.length() > 3) {
            for (char grouping : GROUPING) {
                if (grouping != decimal) {
                    forms.add(group(units, grouping));
                }
            }
        }
        return forms;
    }

    private static String group(String units, char grouping) {
        StringBuilder out = new StringBuilder();
        int first = units.length() % 3 == 0 ? 3 : units.length() % 3;
        out.append(units, 0, first);
        for (int i = first; i < units.length(); i += 3) {
            out.append(grouping).append(units, i, i + 3);
        }
        return out.toString();
    }

    /**
     * Returns the ways of writing a date.
     *
     * @param date the date
     */
    static List<String> date(LocalDate date) {
        String day = Integer.toString(date.getDayOfMonth());
        String dd = twoDigits(date.getDayOfMonth());
        String month = Integer.toString(date.getMonthValue());
        String mm = twoDigits(date.getMonthValue());
        String yyyy = Integer.toString(date.getYear());
        String yy = twoDigits(date.getYear() % 100);
        Set<String> forms = new LinkedHashSet<>();
        forms.add(yyyy + "-" + mm + "-" + dd);
        forms.add(yyyy + "/" + mm + "/" + dd);
        forms.add(yyyy + "." + mm + "." + dd);
        for (String year : new String[] {yyyy, yy}) {
            for (String separator : new String[] {".", "/", "-"}) {
                forms.add(dd + separator + mm + separator + year);
                forms.add(day + separator + month + separator + year);
            }
            // The American order, month first, is written with slashes only. 05/04/2026 may mean either
            // day, which the text cannot tell; 05.04.2026 and 05-04-2026 are always the 5th of April.
            forms.add(mm + "/" + dd + "/" + year);
            forms.add(month + "/" + day + "/" + year);
        }
        List<String> names = new ArrayList<>();
        for (String name : MONTHS[date.getMonthValue() - 1]) {
            names.add(name);
        }
        for (String name : SHORT_MONTHS[date.getMonthValue() - 1]) {
            names.add(name);
            names.add(name + ".");
        }
        for (String name : names) {
            for (String d : new String[] {day, dd}) {
                forms.add(d + ". " + name + " " + yyyy);
                forms.add(d + " " + name + " " + yyyy);
                forms.add(d + "-" + name + "-" + yyyy);
                forms.add(name + " " + d + ", " + yyyy);
                forms.add(name + " " + d + " " + yyyy);
            }
            String ordinal = day + ordinalSuffix(date.getDayOfMonth());
            forms.add(ordinal + " " + name + " " + yyyy);
            forms.add(ordinal + " of " + name + " " + yyyy);
            forms.add(name + " " + ordinal + ", " + yyyy);
            forms.add(name + " " + ordinal + " " + yyyy);
            // Spanish and Portuguese: 5 de diciembre de 2026.
            forms.add(day + " de " + name + " de " + yyyy);
            forms.add(day + " de " + name + " " + yyyy);
            if (date.getDayOfMonth() == 1) {
                forms.add("1er " + name + " " + yyyy);
                forms.add("1º " + name + " " + yyyy);
                forms.add("1° " + name + " " + yyyy);
                forms.add("1º de " + name + " de " + yyyy);
            }
        }
        return new ArrayList<>(forms);
    }

    /** The English ordinal suffix: 1st, 2nd, 3rd, 4th, 11th, 21st. */
    private static String ordinalSuffix(int day) {
        if (day >= 11 && day <= 13) {
            return "th";
        }
        switch (day % 10) {
            case 1:
                return "st";
            case 2:
                return "nd";
            case 3:
                return "rd";
            default:
                return "th";
        }
    }

    private static String twoDigits(int value) {
        return value < 10 ? "0" + value : Integer.toString(value);
    }
}
