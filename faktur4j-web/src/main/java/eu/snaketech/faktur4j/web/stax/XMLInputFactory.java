package eu.snaketech.faktur4j.web.stax;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.Locale;
import org.teavm.jso.JSBody;

/**
 * {@code javax.xml.stream.XMLInputFactory} for TeaVM, see {@link XMLStreamConstants}: parses with
 * the {@code DOMParser} of the browser and hands the result out as StAX events.
 *
 * <p>The browser parser never loads external entities and is always namespace aware. A document
 * type declaration is reported as a {@link XMLStreamConstants#DTD} event, which {@code XmlIo}
 * refuses. The properties are accepted and ignored, so the reader does not depend on any of them
 * being set: text comes as one {@link XMLStreamConstants#CHARACTERS} event per text node or CDATA
 * section, so that the text of one element can come in several events, as a non-coalescing StAX
 * parser gives it; the caller joins them.
 *
 * <p><b>Why the constants are here.</b> TeaVM compiles the bytecode of {@code XmlIo}, in which
 * {@link eu.snaketech.faktur4j.web.StaxSubstitution} puts the classes of this package in place of
 * {@code javax.xml.stream}. javac copies the values of {@code static final} String and int
 * constants such as {@link #IS_COALESCING} or {@link XMLStreamConstants#START_ELEMENT} into the
 * classes that use them, so the bytecode does not refer to them; this package still has them, with
 * the values of the JDK, so that nothing depends on that. {@code StaxShimTest} checks on the JVM
 * that every class, method and field of {@code javax.xml.stream} that the compiled faktur4j
 * modules refer to exists here, and that the constants have the values of the JDK.
 */
public final class XMLInputFactory {

    /** Whether the parser is namespace aware; the browser parser always is. */
    public static final String IS_NAMESPACE_AWARE = "javax.xml.stream.isNamespaceAware";

    /** Whether the parser validates against a DTD; the browser parser never does. */
    public static final String IS_VALIDATING = "javax.xml.stream.isValidating";

    /** Whether adjacent text is joined into one event; this parser gives one event per text node. */
    public static final String IS_COALESCING = "javax.xml.stream.isCoalescing";

    /** Whether entity references are replaced; the browser parser replaces the predefined ones. */
    public static final String IS_REPLACING_ENTITY_REFERENCES = "javax.xml.stream.isReplacingEntityReferences";

    /** Whether external entities are loaded; the browser parser never loads them. */
    public static final String IS_SUPPORTING_EXTERNAL_ENTITIES = "javax.xml.stream.isSupportingExternalEntities";

    /** Whether a DTD is read; this parser reports a document type declaration as an event. */
    public static final String SUPPORT_DTD = "javax.xml.stream.supportDTD";

    /** The reporter of problems; not used. */
    public static final String REPORTER = "javax.xml.stream.reporter";

    /** The resolver of external resources; not used. */
    public static final String RESOLVER = "javax.xml.stream.resolver";

    /** The allocator of events; not used. */
    public static final String ALLOCATOR = "javax.xml.stream.allocator";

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
     * Accepts a property and ignores it; the browser parser is namespace aware and loads no
     * external entities whatever is set, and the reader works the same whether coalescing is asked
     * for or not.
     *
     * @param name the name of the property
     * @param value the value
     */
    public void setProperty(String name, Object value) {
        // Nothing to set: see the class comment.
    }

    /**
     * Parses a document.
     *
     * @param in the document
     * @return the reader of its events
     * @throws XMLStreamException if the document is not well-formed
     */
    public XMLStreamReader createXMLStreamReader(InputStream in) throws XMLStreamException {
        String text;
        try {
            text = decode(readAll(in));
        } catch (IllegalArgumentException e) {
            throw new XMLStreamException(e.getMessage());
        }
        String events = parse(text);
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

    /**
     * Decodes by the byte order mark or the XML declaration, as an XML parser would.
     *
     * @throws IllegalArgumentException if the declared encoding is one this page cannot decode
     */
    static String decode(byte[] bytes) {
        if (bytes.length >= 2 && ((bytes[0] == (byte) 0xFE && bytes[1] == (byte) 0xFF)
                || (bytes[0] == (byte) 0xFF && bytes[1] == (byte) 0xFE))) {
            return new String(bytes, StandardCharsets.UTF_16);
        }
        // UTF-16 without a byte order mark: the document starts with "<" and a zero byte.
        if (bytes.length >= 2 && bytes[0] == 0 && bytes[1] == '<') {
            return new String(bytes, StandardCharsets.UTF_16BE);
        }
        if (bytes.length >= 2 && bytes[0] == '<' && bytes[1] == 0) {
            return new String(bytes, StandardCharsets.UTF_16LE);
        }
        int start = bytes.length >= 3 && bytes[0] == (byte) 0xEF && bytes[1] == (byte) 0xBB
                && bytes[2] == (byte) 0xBF ? 3 : 0;
        String head = new String(bytes, start, Math.min(bytes.length - start, 200), StandardCharsets.ISO_8859_1);
        String declared = "";
        if (head.startsWith("<?xml")) {
            int end = head.indexOf("?>");
            declared = encoding((end < 0 ? head : head.substring(0, end)).toLowerCase(Locale.ROOT));
        }
        switch (declared.replace("-", "").replace("_", "").replace(" ", "")) {
            case "":
            case "utf8":
                return new String(bytes, start, bytes.length - start, StandardCharsets.UTF_8);
            case "windows1252":
            case "cp1252":
                return singleByte(bytes, start, WINDOWS_1252_80_TO_9F, 0x80);
            case "iso885915":
            case "latin9":
            case "l9":
                return singleByte(bytes, start, ISO_8859_15_A0_TO_BF, 0xA0);
            case "iso88591":
            case "latin1":
            case "l1":
            case "cp819":
            case "ibm819":
            case "usascii":
            case "ascii":
                // ISO-8859-1 maps every byte to the character of the same number, ASCII is a part of it.
                return new String(bytes, start, bytes.length - start, StandardCharsets.ISO_8859_1);
            default:
                throw new IllegalArgumentException("The XML is declared in the encoding " + declared
                        + ", which the browser checker cannot read. It reads UTF-8, UTF-16, ISO-8859-1, "
                        + "ISO-8859-15 and windows-1252; the command line tool reads every encoding.");
        }
    }

    /** The value of the encoding pseudo-attribute of an XML declaration in lower case, or "". */
    static String encoding(String declaration) {
        int at = declaration.indexOf("encoding");
        if (at < 0) {
            return "";
        }
        int quote = at + "encoding".length();
        while (quote < declaration.length() && (declaration.charAt(quote) == ' ' || declaration.charAt(quote) == '='
                || declaration.charAt(quote) == '\t' || declaration.charAt(quote) == '\r'
                || declaration.charAt(quote) == '\n')) {
            quote++;
        }
        if (quote >= declaration.length()) {
            return "";
        }
        char mark = declaration.charAt(quote);
        int end = declaration.indexOf(mark, quote + 1);
        return (mark == '"' || mark == '\'') && end > quote ? declaration.substring(quote + 1, end).trim() : "";
    }

    /** The characters of windows-1252 for the bytes 0x80 to 0x9F; the five unused ones are kept as C1 controls. */
    private static final String WINDOWS_1252_80_TO_9F = "\u20ac\u0081\u201a\u0192\u201e\u2026\u2020\u2021"
            + "\u02c6\u2030\u0160\u2039\u0152\u008d\u017d\u008f"
            + "\u0090\u2018\u2019\u201c\u201d\u2022\u2013\u2014"
            + "\u02dc\u2122\u0161\u203a\u0153\u009d\u017e\u0178";

    /** The characters of ISO-8859-15 for the bytes 0xA0 to 0xBF, where it differs from ISO-8859-1. */
    private static final String ISO_8859_15_A0_TO_BF = "\u00a0\u00a1\u00a2\u00a3\u20ac\u00a5\u0160\u00a7"
            + "\u0161\u00a9\u00aa\u00ab\u00ac\u00ad\u00ae\u00af"
            + "\u00b0\u00b1\u00b2\u00b3\u017d\u00b5\u00b6\u00b7"
            + "\u017e\u00b9\u00ba\u00bb\u0152\u0153\u0178\u00bf";

    /**
     * Decodes a single byte encoding that is ISO-8859-1 except for 32 bytes from {@code first}, by hand:
     * the JavaScript runtime of TeaVM has only the charsets every Java has.
     */
    private static String singleByte(byte[] bytes, int start, String table, int first) {
        StringBuilder out = new StringBuilder(bytes.length - start);
        for (int i = start; i < bytes.length; i++) {
            int b = bytes[i] & 0xFF;
            out.append(b >= first && b < first + 32 ? table.charAt(b - first) : (char) b);
        }
        return out.toString();
    }

    /**
     * Parses with the browser and returns the events, each field followed by U+0000: {@code S}
     * prefix, local name, namespace, attribute count, then local name, namespace and value of each
     * attribute; {@code C} text; {@code X} for an end; {@code D} for a document type declaration. A
     * document that is not well-formed gives {@code E} and the message.
     *
     * <p>The tree is walked without recursion, along the first child, next sibling and parent of
     * each node, so that a deeply nested document cannot overflow the stack of the page; {@code
     * XmlIo} refuses it by its own limit afterwards.
     *
     * <p>A document that is not well-formed is told by the {@code parsererror} element that the
     * browser puts in its place (Firefox) or into it (Chromium, WebKit). Only such an element in the
     * namespace the browser uses for it counts, found by parsing a broken document first; an
     * element of that name in another namespace is ordinary content.
     */
    @JSBody(params = "text", script = ""
            + "var parser = new DOMParser();"
            + "var probe = parser.parseFromString('<', 'application/xml').getElementsByTagNameNS('*', 'parsererror');"
            + "var errorNamespaces = probe.length > 0 ? [probe[0].namespaceURI]"
            + "    : ['http://www.w3.org/1999/xhtml', 'http://www.mozilla.org/newlayout/xml/parsererror.xml'];"
            + "var doc = parser.parseFromString(text, 'application/xml');"
            + "var errors = doc.getElementsByTagNameNS('*', 'parsererror');"
            + "for (var e = 0; e < errors.length; e++) {"
            + "  if (errorNamespaces.indexOf(errors[e].namespaceURI) >= 0) {"
            + "    return 'E\\u0000' + (errors[e].textContent || 'not well-formed');"
            + "  }"
            + "}"
            + "var out = [];"
            + "if (doc.doctype) { out.push('D'); }"
            + "var node = doc.firstChild;"
            + "while (node !== null) {"
            + "  var leaf = true;"
            + "  if (node.nodeType === 1) {"
            + "    var attributes = [];"
            + "    for (var j = 0; j < node.attributes.length; j++) {"
            + "      var a = node.attributes[j];"
            + "      if (a.namespaceURI !== 'http://www.w3.org/2000/xmlns/') {"
            + "        attributes.push(a.localName, a.namespaceURI || '', a.value);"
            + "      }"
            + "    }"
            + "    out.push('S', node.prefix || '', node.localName, node.namespaceURI || '',"
            + "        String(attributes.length / 3));"
            + "    for (var k = 0; k < attributes.length; k++) { out.push(attributes[k]); }"
            + "    if (node.firstChild !== null) { node = node.firstChild; leaf = false; } else { out.push('X'); }"
            + "  } else if (node.nodeType === 3 || node.nodeType === 4) {"
            + "    out.push('C', node.nodeValue);"
            + "  }"
            + "  if (leaf) {"
            + "    while (node !== null && node.nextSibling === null) {"
            + "      node = node.parentNode;"
            + "      if (node === null || node === doc) { node = null; } else { out.push('X'); }"
            + "    }"
            + "    if (node !== null) { node = node.nextSibling; }"
            + "  }"
            + "}"
            + "return out.join('\\u0000');")
    private static native String parse(String text);
}
