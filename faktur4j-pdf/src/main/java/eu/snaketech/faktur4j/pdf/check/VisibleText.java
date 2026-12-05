package eu.snaketech.faktur4j.pdf.check;

import java.util.ArrayList;
import java.util.List;

/**
 * The text of the visible document in the forms that the searches need.
 *
 * <p>Text from PDF files is unreliable in its spacing: one extractor puts a space between two
 * runs of text where another puts none, and amounts are sometimes split at the decimal mark. So
 * every value is looked up in more than one form of the text.
 */
final class VisibleText {

    /** Lower case without accents, every run of white space turned into one space. */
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
     * Whether one of the ways of writing a number is in the text with no digit around it and a
     * currency right before or after it, such as {@code 70 €}, {@code EUR 70} or {@code SFr. 70}.
     *
     * @param forms the ways of writing the number, in lower case
     * @param currencyCode the currency of the invoice, or {@code null}
     */
    boolean containsNextToCurrency(List<String> forms, String currencyCode) {
        List<String> currencies = new ArrayList<>();
        for (String mark : CURRENCY_MARKS) {
            currencies.add(spaced(mark));
        }
        if (currencyCode != null && !currencyCode.trim().isEmpty()) {
            currencies.add(spaced(currencyCode));
        }
        for (String form : forms) {
            String needle = spaced(form);
            if (nextToCurrency(spaced, needle, currencies) || nextToCurrency(joined, needle, currencies)) {
                return true;
            }
        }
        return false;
    }

    /** Currency signs and codes that commonly stand next to an amount, folded as the text is. */
    private static final String[] CURRENCY_MARKS = {
        "€", "eur", "euro", "$", "usd", "£", "gbp", "chf", "fr.", "sfr.", "sfr", "kr", "kr.", "zł", "kč", "¥",
    };

    private static boolean nextToCurrency(String text, String number, List<String> currencies) {
        for (int at = text.indexOf(number); at >= 0; at = text.indexOf(number, at + 1)) {
            int end = at + number.length();
            if (continuesNumberBefore(text, at) || continuesNumberAfter(text, end) || isPercentage(text, end)) {
                continue;
            }
            int before = at > 0 && text.charAt(at - 1) == ' ' ? at - 1 : at;
            int after = end < text.length() && text.charAt(end) == ' ' ? end + 1 : end;
            for (String currency : currencies) {
                if (endsWithWord(text, before, currency) || startsWithWord(text, after, currency)) {
                    return true;
                }
            }
        }
        return false;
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

    /** Writes a lower case character without its accent; typographic ligatures are written out. */
    private static void fold(char c, StringBuilder out) {
        int accented = ACCENTED.indexOf(c);
        if (accented >= 0) {
            out.append(PLAIN.charAt(accented));
            return;
        }
        switch (c) {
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
