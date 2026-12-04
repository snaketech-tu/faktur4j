package eu.snaketech.faktur4j.core.io;

import java.util.Base64;
import java.util.Objects;
import java.util.function.Function;
import java.util.function.Supplier;
import java.util.regex.Pattern;

/**
 * Turns the text of XML elements into values of the invoice model, for the readers.
 *
 * <p>A text that the model cannot hold, such as an amount that is not a number, gives an
 * {@link InvoiceFormatException} that names the element.
 */
public final class XmlValues {

    private static final Pattern WHITE_SPACE = Pattern.compile("\\s+");

    private XmlValues() {
    }

    /**
     * Converts the text of an element.
     *
     * @param element the element, or {@code null}
     * @param parser turns the trimmed text into the value, for example {@code Amount::of}
     * @param <T> the type of the value
     * @return the value, or {@code null} if the element is {@code null} or has no text
     * @throws NullPointerException if the parser is {@code null}
     * @throws InvoiceFormatException if the parser refuses the text
     */
    public static <T> T value(XmlElement element, Function<String, T> parser) {
        Objects.requireNonNull(parser, "Parser must not be null");
        if (element == null || element.text() == null) {
            return null;
        }
        String text = element.text();
        return convert(element, () -> parser.apply(text));
    }

    /**
     * Runs a conversion and reports a refused value with the element it comes from.
     *
     * @param element the element that holds the value
     * @param conversion builds the value
     * @param <T> the type of the value
     * @return what the conversion returns
     * @throws NullPointerException if an argument is {@code null}
     * @throws InvoiceFormatException if the conversion throws an {@link IllegalArgumentException}
     *     or a {@link NullPointerException}
     */
    public static <T> T convert(XmlElement element, Supplier<T> conversion) {
        Objects.requireNonNull(element, "Element must not be null");
        Objects.requireNonNull(conversion, "Conversion must not be null");
        try {
            return conversion.get();
        } catch (IllegalArgumentException | NullPointerException e) {
            throw new InvoiceFormatException("The value of " + element + " cannot be read: " + e.getMessage(), e);
        }
    }

    /**
     * Decodes the Base64 text of an element. White space inside the text is allowed, as in XML
     * Schema; any other character outside the Base64 alphabet is an error.
     *
     * @param element the element, or {@code null}
     * @return the bytes, or {@code null} if the element is {@code null} or has no text
     * @throws InvoiceFormatException if the text is not valid Base64
     */
    public static byte[] base64(XmlElement element) {
        if (element == null || element.text() == null) {
            return null;
        }
        try {
            return Base64.getDecoder().decode(WHITE_SPACE.matcher(element.text()).replaceAll(""));
        } catch (IllegalArgumentException e) {
            throw new InvoiceFormatException("The attached document in " + element + " is not valid Base64.", e);
        }
    }
}
