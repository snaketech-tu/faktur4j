package eu.snaketech.faktur4j.pdf.render;

import eu.snaketech.faktur4j.core.model.Period;
import eu.snaketech.faktur4j.core.types.DecimalValue;
import java.math.BigDecimal;
import java.text.DecimalFormat;
import java.text.DecimalFormatSymbols;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.Locale;

/** Writes numbers, dates and countries the way a locale does. */
final class RenderFormats {

    private static final int AMOUNT_DECIMALS = 2;

    private final Locale locale;
    private final DecimalFormatSymbols symbols;
    private final DateTimeFormatter dates;

    RenderFormats(Locale locale) {
        this.locale = locale;
        this.symbols = DecimalFormatSymbols.getInstance(locale);
        // Fixed patterns: the patterns of the JDK differ between its versions.
        String language = locale.getLanguage();
        this.dates = "de".equals(language) ? DateTimeFormatter.ofPattern("dd.MM.yyyy", Locale.ROOT)
                : "fr".equals(language) ? DateTimeFormatter.ofPattern("dd/MM/yyyy", Locale.ROOT)
                : DateTimeFormatter.ISO_LOCAL_DATE;
    }

    /** An amount or price: at least two decimals, and every decimal that is given. */
    String money(DecimalValue<?> value) {
        return value == null ? "" : number(value.toBigDecimal(), AMOUNT_DECIMALS);
    }

    /** An amount with its sign turned, for what is taken off: allowances and what is already paid. */
    String negated(DecimalValue<?> value) {
        return value == null ? "" : number(value.toBigDecimal().negate(), AMOUNT_DECIMALS);
    }

    /** An amount with its currency behind it. */
    String money(DecimalValue<?> value, String currency) {
        if (value == null) {
            return "";
        }
        return currency == null ? money(value) : money(value) + " " + currency;
    }

    /** A quantity or percentage: only the decimals that carry a value. */
    String plain(DecimalValue<?> value) {
        if (value == null) {
            return "";
        }
        BigDecimal number = value.toBigDecimal().stripTrailingZeros();
        return number(number.scale() < 0 ? number.setScale(0) : number, 0);
    }

    String percent(DecimalValue<?> value) {
        return value == null ? "" : plain(value) + " %";
    }

    private String number(BigDecimal value, int minimumDecimals) {
        DecimalFormat format = new DecimalFormat("#,##0", symbols);
        format.setMinimumFractionDigits(Math.max(minimumDecimals, 0));
        format.setMaximumFractionDigits(Math.max(Math.max(value.scale(), minimumDecimals), 0));
        return format.format(value);
    }

    String date(LocalDate date) {
        return date == null ? "" : dates.format(date);
    }

    String period(Period period) {
        if (period == null || period.startDate() == null && period.endDate() == null) {
            return "";
        }
        if (period.startDate() != null && period.endDate() != null) {
            return date(period.startDate()) + " \u2013 " + date(period.endDate());
        }
        return period.startDate() != null ? date(period.startDate()) + " \u2013" : "\u2013 " + date(period.endDate());
    }

    /** The name of a country in the language of the locale, or the code if it is not a known one. */
    String country(String code) {
        if (code == null) {
            return null;
        }
        String trimmed = code.trim();
        if (trimmed.length() != 2) {
            return trimmed;
        }
        String name = new Locale("", trimmed.toUpperCase(Locale.ROOT)).getDisplayCountry(locale);
        return name.isEmpty() ? trimmed : name;
    }
}
