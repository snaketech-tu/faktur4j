package eu.snaketech.faktur4j.web.stax;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.nio.charset.Charset;
import java.nio.charset.StandardCharsets;
import java.util.Locale;
import org.teavm.jso.JSBody;

/**
 * {@code javax.xml.stream.XMLInputFactory} for TeaVM, see {@link XMLStreamConstants}: parses with
 * the {@code DOMParser} of the browser and hands the result out as StAX events.
 *
 * <p>The browser parser never loads external entities. A document type declaration is reported as
 * a {@link XMLStreamConstants#DTD} event, which {@code XmlIo} refuses.
 */
public final class XMLInputFactory {

    /** Field separator of the events that the JavaScript side returns; XML cannot hold U+0000. */
    static final char SEPARATOR = '\u0000';

    private XMLInputFactory() {
    }

    /**
     * Creates a factory.
     *
     * @return the factory
     */
    public static XMLInputFactory newInstance() {
        return new XMLInputFactory();
    }

    /**
     * Accepts a property and ignores it; the browser parser behaves as {@code XmlIo} asks anyway.
     *
     * @param name the name of the property
     * @param value the value
     */
    public void setProperty(String name, Object value) {
        // Namespace aware, coalescing, without external entities: that is what the browser does.
    }

    /**
     * Parses a document.
     *
     * @param in the document
     * @return the reader of its events
     * @throws XMLStreamException if the document is not well-formed
     */
    public XMLStreamReader createXMLStreamReader(InputStream in) throws XMLStreamException {
        String events = parse(decode(readAll(in)));
        if (events.startsWith("E" + SEPARATOR)) {
            throw new XMLStreamException(events.substring(2));
        }
        return new DomEventReader(events.split(String.valueOf(SEPARATOR), -1));
    }

    private static byte[] readAll(InputStream in) {
        try {
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            byte[] buffer = new byte[8192];
            for (int n = in.read(buffer); n >= 0; n = in.read(buffer)) {
                out.write(buffer, 0, n);
            }
            return out.toByteArray();
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    /** Decodes by the byte order mark or the XML declaration, as an XML parser would. */
    static String decode(byte[] bytes) {
        if (bytes.length >= 2 && ((bytes[0] == (byte) 0xFE && bytes[1] == (byte) 0xFF)
                || (bytes[0] == (byte) 0xFF && bytes[1] == (byte) 0xFE))) {
            return new String(bytes, StandardCharsets.UTF_16);
        }
        int start = bytes.length >= 3 && bytes[0] == (byte) 0xEF && bytes[1] == (byte) 0xBB
                && bytes[2] == (byte) 0xBF ? 3 : 0;
        Charset charset = StandardCharsets.UTF_8;
        String head = new String(bytes, start, Math.min(bytes.length - start, 200), StandardCharsets.ISO_8859_1);
        if (head.startsWith("<?xml")) {
            int end = head.indexOf("?>");
            String declaration = (end < 0 ? head : head.substring(0, end)).toLowerCase(Locale.ROOT);
            if (declaration.contains("iso-8859-1") || declaration.contains("latin1")
                    || declaration.contains("windows-1252")) {
                charset = StandardCharsets.ISO_8859_1;
            }
        }
        return new String(bytes, start, bytes.length - start, charset);
    }

    /**
     * Parses with the browser and returns the events, each field followed by U+0000: {@code S}
     * prefix, local name, namespace, attribute count, then local name, namespace and value of each
     * attribute;
     * {@code C} text; {@code X} for an end; {@code D} for a document type declaration. A document
     * that is not well-formed gives {@code E} and the message.
     */
    @JSBody(params = "text", script = ""
            + "var doc = new DOMParser().parseFromString(text, 'application/xml');"
            + "var errors = doc.getElementsByTagName('parsererror');"
            + "if (errors.length > 0) { return 'E\\u0000' + (errors[0].textContent || 'not well-formed'); }"
            + "var out = [];"
            + "if (doc.doctype) { out.push('D'); }"
            + "var walk = function (node) {"
            + "  var children = node.childNodes;"
            + "  for (var i = 0; i < children.length; i++) {"
            + "    var child = children[i];"
            + "    if (child.nodeType === 1) {"
            + "      var attributes = [];"
            + "      for (var j = 0; j < child.attributes.length; j++) {"
            + "        var a = child.attributes[j];"
            + "        if (a.namespaceURI !== 'http://www.w3.org/2000/xmlns/') { attributes.push(a.localName, a.namespaceURI || '', a.value); }"
            + "      }"
            + "      out.push('S', child.prefix || '', child.localName, child.namespaceURI || '',"
            + "          String(attributes.length / 3));"
            + "      for (var k = 0; k < attributes.length; k++) { out.push(attributes[k]); }"
            + "      walk(child);"
            + "      out.push('X');"
            + "    } else if (child.nodeType === 3 || child.nodeType === 4) {"
            + "      out.push('C', child.nodeValue);"
            + "    }"
            + "  }"
            + "};"
            + "walk(doc);"
            + "return out.join('\\u0000');")
    private static native String parse(String text);
}
