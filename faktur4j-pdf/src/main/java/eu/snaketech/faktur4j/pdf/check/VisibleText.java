package eu.snaketech.faktur4j.pdf.check;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;

/**
 * The text of the visible document in the forms that the searches need.
 *
 * <p>Text from PDF files is unreliable in its spacing: one extractor puts a space between two
 * runs of text where another puts none, and amounts are sometimes split at the decimal mark. So
 * every value is looked up in more than one form of the text.
 */
final class VisibleText {

    /**
     * Lower case without accents, every run of white space turned into one space; see
     * {@link #spaced(String)}.
     */
    private final String spaced;

    /** As {@link #spaced}, with the spaces next to a decimal or grouping mark between digits removed. */
    private final String joined;

    /** As {@link #spaced}, without any spaces. */
    private final String unspaced;

    /** Lower case letters and digits only. */
    private final String compact;

    private VisibleText(String spaced) {
        this.spaced = spaced;
        this.joined = joined(spaced);
        this.unspaced = removeSpaces(spaced);
        this.compact = compact(spaced);
    }

    static VisibleText of(String text) {
        return new VisibleText(spaced(text));
    }

    /** Whether the text has any letter or digit at all. */
    boolean isEmpty() {
        return compact.isEmpty();
    }

    /**
     * Whether a word or number is in the text with no letter or digit right before or after it.
     *
     * @param value the value, compared without regard to case and white space
     */
    boolean containsToken(String value) {
        String needle = spaced(value);
        if (needle.isEmpty()) {
            return true;
        }
        return containsBounded(spaced, needle) || containsBounded(joined, needle)
                || containsBounded(unspaced, removeSpaces(needle));
    }

    /**
     * Whether a name is in the text, compared on letters and digits only.
     *
     * @param value the name
     */
    boolean containsLetters(String value) {
        String needle = compact(spaced(value));
        return needle.isEmpty() || compact.contains(needle);
    }

    /**
     * Whether a tax registration identifier is in the text, compared on letters and digits only. A
     * German tax number (Steuernummer) is also found in its other form: the regional form of ten or
     * eleven digits, such as {@code 21/815/08150}, and the nationwide form of thirteen digits, such
     * as {@code 1121081508150}, which puts the number of the state before the number of the tax
     * office and a zero after it.
     *
     * @param value the identifier
     */
    boolean containsTaxNumber(String value) {
        if (containsLetters(value)) {
            return true;
        }
        String digits = compact(spaced(value));
        if (!isDigits(digits)) {
            return false;
        }
        if (digits.length() == 13 && digits.charAt(4) == '0') {
            // The regional form ends with the last two digits of the office and the eight after the zero.
            return compact.contains(digits.substring(2, 4) + digits.substring(5));
        }
        if (digits.length() != 10 && digits.length() != 11) {
            return false;
        }
        String office = digits.substring(0, digits.length() - 8);
        while (office.startsWith("0")) {
            office = office.substring(1);
        }
        String rest = "0" + digits.substring(digits.length() - 8);
        for (int at = compact.indexOf(rest, 4); at >= 0; at = compact.indexOf(rest, at + 1)) {
            String start = compact.substring(at - 4, at);
            if (isDigits(start) && start.endsWith(office)) {
                return true;
            }
        }
        return false;
    }

    /**
     * Whether one of the ways of writing a number is in the text with no digit around it.
     *
     * @param forms the ways of writing the number, in lower case
     */
    boolean containsNumber(List<String> forms) {
        for (String form : forms) {
            // Folded as the text is, so that "märz" is found in "5. März" read as "5. marz".
            String needle = spaced(form);
            if (containsNumber(spaced, needle) || containsNumber(joined, needle)) {
                return true;
            }
        }
        return false;
    }

    /**
     * Whether one of the ways of writing an amount is in the text with no digit around it, with the
     * sign the amount has and in its currency.
     *
     * <p>A negative amount is found only with a sign: {@code -100,00}, {@code - 100,00},
     * {@code (100,00)}, {@code 100,00-}, also with the currency in between such as {@code -€ 100,00}
     * or {@code EUR -100,00}. A positive amount is not found where it has a minus right before or
     * after it or stands in brackets. An amount right next to the sign or code of another currency
     * than the invoice has is not found either.
     *
     * @param forms the ways of writing the amount without its sign, in lower case
     * @param sign the sign the amount must be shown with
     * @param currencyCode the currency of the invoice, or {@code null} to take every currency
     * @param needsCurrency whether only an amount right next to its currency counts
     */
    boolean containsAmount(List<String> forms, Sign sign, String currencyCode, boolean needsCurrency) {
        String code = currencyCode == null || currencyCode.trim().isEmpty() ? null
                : currencyCode.trim().toUpperCase(Locale.ROOT);
        List<Mark> marks = new ArrayList<>(MARKS);
        if (code != null) {
            marks.add(0, new Mark(spaced(code), code));
        }
        for (String form : forms) {
            String needle = spaced(form);
            if (containsAmount(spaced, needle, sign, code, needsCurrency, marks)
                    || containsAmount(joined, needle, sign, code, needsCurrency, marks)) {
                return true;
            }
        }
        return false;
    }

    /** The sign an amount must be shown with. */
    enum Sign {
        /** Without a minus and not in brackets. */
        POSITIVE,
        /** With a minus or in brackets. */
        NEGATIVE,
        /** Either way, for a credit note, which prints its amounts with or without a minus. */
        EITHER
    }

    /** A currency sign or code as it stands next to an amount, and the currencies it can mean. */
    private static final class Mark {
        final String text;
        final List<String> currencies;

        Mark(String text, String currencies) {
            this.text = text;
            this.currencies = Arrays.asList(currencies.split(" "));
        }
    }

    /** Currency signs and codes that commonly stand next to an amount, folded as the text is, longest first. */
    private static final List<Mark> MARKS = marks(
            "euros EUR", "euro EUR", "eur EUR", "€ EUR",
            "us$ USD", "usd USD", "$ USD CAD AUD NZD HKD SGD MXN", "cad CAD", "aud AUD",
            "£ GBP", "gbp GBP",
            "sfr. CHF", "sfr CHF", "fr. CHF", "chf CHF",
            "kr. SEK NOK DKK ISK", "kr SEK NOK DKK ISK", "sek SEK", "nok NOK", "dkk DKK", "isk ISK",
            "zł PLN", "pln PLN", "kč CZK", "czk CZK", "ft HUF", "huf HUF", "lei RON", "ron RON",
            "лв BGN", "bgn BGN", "¥ JPY CNY", "jpy JPY", "cny CNY", "₺ TRY", "₹ INR", "inr INR");

    private static List<Mark> marks(String... definitions) {
        List<Mark> marks = new ArrayList<>();
        for (String definition : definitions) {
            int space = definition.indexOf(' ');
            marks.add(new Mark(spaced(definition.substring(0, space)), definition.substring(space + 1)));
        }
        Collections.sort(marks, new Comparator<Mark>() {
            @Override
            public int compare(Mark a, Mark b) {
                return b.text.length() - a.text.length();
            }
        });
        return Collections.unmodifiableList(marks);
    }

    private static boolean containsAmount(String text, String number, Sign sign, String code, boolean needsCurrency,
            List<Mark> marks) {
        boolean endsWithDigit = Character.isDigit(number.charAt(number.length() - 1));
        for (int at = text.indexOf(number); at >= 0; at = text.indexOf(number, at + 1)) {
            int end = at + number.length();
            if (continuesNumberBefore(text, at) || continuesNumberAfter(text, end) || isPercentage(text, end)) {
                continue;
            }
            Surroundings around = new Surroundings(text, at, end, endsWithDigit, marks);
            if (!around.fits(sign)) {
                continue;
            }
            boolean anyCurrency = !around.currencies.isEmpty();
            boolean ownCurrency = false;
            for (Mark mark : around.currencies) {
                ownCurrency |= code == null || mark.currencies.contains(code);
            }
            if (anyCurrency && !ownCurrency || needsCurrency && !anyCurrency) {
                continue;
            }
            return true;
        }
        return false;
    }

    /** What stands right before and after an amount: its sign and its currency. */
    private static final class Surroundings {

        /** A minus right before the amount or its currency: {@code -100}, {@code -€ 100}, {@code € -100}. */
        private boolean minus;
        /** A minus and a space before the amount or its currency: {@code - 100}. */
        private boolean spacedMinus;
        private boolean open;
        private boolean close;
        /** A minus right after the amount: {@code 100,00-}. */
        private boolean trailingMinus;
        final List<Mark> currencies = new ArrayList<>(2);

        Surroundings(String text, int at, int end, boolean endsWithDigit, List<Mark> marks) {
            int p = sign(text, at);
            int q = p > 0 && text.charAt(p - 1) == ' ' ? p - 1 : p;
            Mark before = markEndingAt(text, q, marks);
            if (before != null) {
                currencies.add(before);
                if (!minus && !open) {
                    sign(text, q - before.text.length());
                }
            }
            int e = end;
            if (endsWithDigit && e < text.length() && text.charAt(e) == '-'
                    && (e + 1 == text.length() || !Character.isDigit(text.charAt(e + 1)))) {
                trailingMinus = true;
                e++;
            } else if (e < text.length() && text.charAt(e) == ')') {
                close = true;
                e++;
            }
            q = e < text.length() && text.charAt(e) == ' ' ? e + 1 : e;
            Mark after = markStartingAt(text, q, marks);
            if (after != null) {
                currencies.add(after);
                e = q + after.text.length();
                close |= e < text.length() && text.charAt(e) == ')';
            }
        }

        /** Notes the sign that stands before a position, and returns where it starts. */
        private int sign(String text, int at) {
            if (at > 0 && text.charAt(at - 1) == '-') {
                minus = true;
                return at - 1;
            }
            if (at > 0 && text.charAt(at - 1) == '(') {
                open = true;
                return at - 1;
            }
            if (at > 1 && text.charAt(at - 1) == ' ' && text.charAt(at - 2) == '-') {
                spacedMinus = true;
            }
            return at;
        }

        boolean fits(Sign sign) {
            boolean negative = minus || trailingMinus || open && close;
            switch (sign) {
                case POSITIVE:
                    return !negative;
                case NEGATIVE:
                    return negative || spacedMinus;
                default:
                    return true;
            }
        }
    }

    private static Mark markEndingAt(String text, int end, List<Mark> marks) {
        for (Mark mark : marks) {
            if (endsWithWord(text, end, mark.text)) {
                return mark;
            }
        }
        return null;
    }

    private static Mark markStartingAt(String text, int start, List<Mark> marks) {
        for (Mark mark : marks) {
            if (startsWithWord(text, start, mark.text)) {
                return mark;
            }
        }
        return null;
    }

    private static boolean endsWithWord(String text, int end, String word) {
        int start = end - word.length();
        return start >= 0 && text.startsWith(word, start)
                && (start == 0 || !Character.isLetter(text.charAt(start - 1)) || !Character.isLetter(word.charAt(0)));
    }

    private static boolean startsWithWord(String text, int start, String word) {
        int end = start + word.length();
        return text.startsWith(word, start) && (end == text.length() || !Character.isLetter(text.charAt(end))
                || !Character.isLetter(word.charAt(word.length() - 1)));
    }

    private static boolean containsBounded(String text, String needle) {
        for (int at = text.indexOf(needle); at >= 0; at = text.indexOf(needle, at + 1)) {
            int end = at + needle.length();
            boolean before = at == 0 || !isWordChar(text.charAt(at - 1)) || !isWordChar(needle.charAt(0));
            boolean after = end == text.length() || !isWordChar(text.charAt(end))
                    || !isWordChar(needle.charAt(needle.length() - 1));
            if (before && after) {
                return true;
            }
        }
        return false;
    }

    /** Finds a number that is not part of a longer number and not a percentage. */
    private static boolean containsNumber(String text, String number) {
        for (int at = text.indexOf(number); at >= 0; at = text.indexOf(number, at + 1)) {
            int end = at + number.length();
            if (!continuesNumberBefore(text, at) && !continuesNumberAfter(text, end) && !isPercentage(text, end)) {
                return true;
            }
        }
        return false;
    }

    /**
     * Whether a percent sign follows, as in "19 %": a VAT total of 19.00 must not be found in the
     * VAT rate.
     */
    private static boolean isPercentage(String text, int end) {
        int at = end < text.length() && text.charAt(end) == ' ' ? end + 1 : end;
        return at < text.length() && text.charAt(at) == '%';
    }

    private static boolean continuesNumberBefore(String text, int at) {
        if (at == 0) {
            return false;
        }
        char before = text.charAt(at - 1);
        if (Character.isDigit(before)) {
            return true;
        }
        return isNumberMark(before) && at >= 2 && Character.isDigit(text.charAt(at - 2));
    }

    private static boolean continuesNumberAfter(String text, int end) {
        if (end >= text.length()) {
            return false;
        }
        char after = text.charAt(end);
        if (Character.isDigit(after)) {
            return true;
        }
        return isNumberMark(after) && end + 1 < text.length() && Character.isDigit(text.charAt(end + 1));
    }

    private static boolean isNumberMark(char c) {
        return c == '.' || c == ',' || c == '\'' || c == '’';
    }

    private static boolean isDigits(String text) {
        for (int i = 0; i < text.length(); i++) {
            if (text.charAt(i) < '0' || text.charAt(i) > '9') {
                return false;
            }
        }
        return !text.isEmpty();
    }

    private static boolean isWordChar(char c) {
        return Character.isLetterOrDigit(c);
    }

    /**
     * Lower case, without accents and ligatures, with every kind of white space collapsed to one
     * ordinary space.
     */
    static String spaced(String text) {
        StringBuilder out = new StringBuilder(text.length());
        boolean space = false;
        for (int i = 0; i < text.length(); i++) {
            char c = text.charAt(i);
            if (Character.isWhitespace(c) || Character.isSpaceChar(c)) {
                space = out.length() > 0;
            } else if (c >= '\u0300' && c <= '\u036f') {
                // A combining accent, as some extractors give "u" and "\u0308" for "ü": dropped, as
                // are the accents of letters below, so both spellings compare equal.
                continue;
            } else {
                if (space) {
                    out.append(' ');
                    space = false;
                }
                fold(Character.toLowerCase(c), out);
            }
        }
        return out.toString();
    }

    private static final String ACCENTED = "àáâãäåāăąçćĉċčďđèéêëēĕėęěĝğġģĥħìíîïĩīĭįıĵķĺļľŀłñńņňòóôõöøōŏőŕŗřśŝşšţťŧùúûüũūŭůűųŵýÿŷźżž";
    private static final String PLAIN = "aaaaaaaaacccccddeeeeeeeeegggghhiiiiiiiiijklllllnnnnooooooooorrrsssstttuuuuuuuuuuwyyyzzz";

    /**
     * Writes a lower case character without its accent. Typographic ligatures and the letters that
     * upper case writes with two, such as ß for SS, are written out, and the dashes that stand for
     * a minus become one.
     */
    private static void fold(char c, StringBuilder out) {
        int accented = ACCENTED.indexOf(c);
        if (accented >= 0) {
            out.append(PLAIN.charAt(accented));
            return;
        }
        switch (c) {
            case '\u00df':
                out.append("ss");
                break;
            case '\u00e6':
                out.append("ae");
                break;
            case '\u0153':
                out.append("oe");
                break;
            case '\u0133':
                out.append("ij");
                break;
            case '\u03c2':
                out.append('\u03c3');
                break;
            case '\u2010':
            case '\u2011':
            case '\u2012':
            case '\u2013':
            case '\u2212':
                out.append('-');
                break;
            case '\ufb00':
                out.append("ff");
                break;
            case '\ufb01':
                out.append("fi");
                break;
            case '\ufb02':
                out.append("fl");
                break;
            case '\ufb03':
                out.append("ffi");
                break;
            case '\ufb04':
                out.append("ffl");
                break;
            case '\ufb05':
            case '\ufb06':
                out.append("st");
                break;
            default:
                out.append(c);
        }
    }

    /** Removes the spaces in "1.234 ,56" or "05. 12. 2026" that some extractors insert. */
    private static String joined(String spaced) {
        StringBuilder out = new StringBuilder(spaced.length());
        for (int i = 0; i < spaced.length(); i++) {
            char c = spaced.charAt(i);
            if (c == ' ' && i > 0 && i + 1 < spaced.length()) {
                char before = spaced.charAt(i - 1);
                char after = spaced.charAt(i + 1);
                boolean markBefore = isNumberMark(before) && i >= 2 && Character.isDigit(spaced.charAt(i - 2))
                        && Character.isDigit(after);
                boolean markAfter = Character.isDigit(before) && isNumberMark(after) && i + 2 < spaced.length()
                        && Character.isDigit(spaced.charAt(i + 2));
                if (markBefore || markAfter) {
                    continue;
                }
            }
            out.append(c);
        }
        return out.toString();
    }

    private static String removeSpaces(String text) {
        StringBuilder out = new StringBuilder(text.length());
        for (int i = 0; i < text.length(); i++) {
            if (text.charAt(i) != ' ') {
                out.append(text.charAt(i));
            }
        }
        return out.toString();
    }

    private static String compact(String text) {
        StringBuilder out = new StringBuilder(text.length());
        for (int i = 0; i < text.length(); i++) {
            char c = text.charAt(i);
            if (Character.isLetterOrDigit(c)) {
                out.append(c);
            }
        }
        return out.toString();
    }
}
