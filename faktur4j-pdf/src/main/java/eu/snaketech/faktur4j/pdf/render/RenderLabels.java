package eu.snaketech.faktur4j.pdf.render;

import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.Reader;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.Collections;
import java.util.Locale;
import java.util.Properties;
import java.util.Set;
import java.util.TreeSet;

/** The fixed texts of a rendered invoice in one language. */
final class RenderLabels {

    static final RenderLabels GERMAN = load("de");
    static final RenderLabels ENGLISH = load("en");
    static final RenderLabels FRENCH = load("fr");

    private final Properties texts;

    private RenderLabels(Properties texts) {
        this.texts = texts;
    }

    /** Returns the German texts for a German locale, the French for a French one and else the English. */
    static RenderLabels of(Locale locale) {
        if ("de".equals(locale.getLanguage())) {
            return GERMAN;
        }
        return "fr".equals(locale.getLanguage()) ? FRENCH : ENGLISH;
    }

    private static RenderLabels load(String language) {
        String resource = "labels_" + language + ".properties";
        Properties texts = new Properties();
        try (InputStream in = RenderLabels.class.getResourceAsStream(resource)) {
            if (in == null) {
                throw new IllegalStateException("The resource " + resource + " is missing from the library.");
            }
            try (Reader reader = new InputStreamReader(in, StandardCharsets.UTF_8)) {
                texts.load(reader);
            }
        } catch (IOException e) {
            throw new UncheckedIOException("The resource " + resource + " cannot be read.", e);
        }
        return new RenderLabels(texts);
    }

    /** Returns a text that has to exist. */
    String get(String key) {
        String text = texts.getProperty(key);
        if (text == null) {
            throw new IllegalStateException("The label " + key + " is missing.");
        }
        return text;
    }

    /** Returns a text with its placeholders {0}, {1} and so on filled in. */
    String get(String key, String... arguments) {
        String text = get(key);
        for (int i = 0; i < arguments.length; i++) {
            text = text.replace("{" + i + "}", arguments[i]);
        }
        return text;
    }

    /** Returns the text for a code, or the fallback if the code has no text of its own. */
    String forCode(String prefix, String code, String fallback) {
        String text = code == null ? null : texts.getProperty(prefix + code);
        return text == null ? fallback : text;
    }

    Set<String> keys() {
        return Collections.unmodifiableSet(new TreeSet<String>(texts.stringPropertyNames()));
    }
}
