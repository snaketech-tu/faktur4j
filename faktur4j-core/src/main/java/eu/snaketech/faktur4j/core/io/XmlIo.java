package eu.snaketech.faktur4j.core.io;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.io.OutputStreamWriter;
import java.io.UncheckedIOException;
import java.io.Writer;
import java.nio.charset.StandardCharsets;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.Map;
import java.util.Objects;
import javax.xml.stream.XMLInputFactory;
import javax.xml.stream.XMLStreamConstants;
import javax.xml.stream.XMLStreamException;
import javax.xml.stream.XMLStreamReader;

/**
 * Reads and writes {@link XmlElement} trees.
 *
 * <p>Reading is hardened for untrusted input: document type declarations and external entities
 * are refused, and the depth, the number of elements and the amount of text are limited. Writing
 * always produces UTF-8 and refuses characters that XML 1.0 cannot hold.
 */
public final class XmlIo {

    /** The deepest nesting of elements that is read. */
    public static final int MAX_DEPTH = 64;

    /** The largest number of elements that is read. */
    public static final int MAX_ELEMENTS = 2_000_000;

    /** The largest number of characters of text and attribute values that is read (256 million). */
    public static final long MAX_CHARACTERS = 256_000_000L;

    private static final String INDENT = "  ";

    private XmlIo() {
    }

    /**
     * Reads an XML document.
     *
     * @param in the document; it is read to its end but not closed
     * @return the root element
     * @throws NullPointerException if the stream is {@code null}
     * @throws InvoiceFormatException if the document is not well-formed, has a document type
     *     declaration or is larger than the limits of this class
     * @throws UncheckedIOException if the stream cannot be read
     */
    public static XmlElement parse(InputStream in) {
        Objects.requireNonNull(in, "Input must not be null");
        try {
            XMLStreamReader reader = InputFactory.INSTANCE.createXMLStreamReader(in);
            try {
                return read(reader);
            } finally {
                reader.close();
            }
        } catch (XMLStreamException e) {
            if (e.getNestedException() instanceof IOException) {
                throw new UncheckedIOException("Cannot read the XML document", (IOException) e.getNestedException());
            }
            throw new InvoiceFormatException("The document is not well-formed XML: " + e.getMessage(), e);
        }
    }

    /**
     * The parser factory, created on first use and then shared.
     *
     * <p>Looking a factory up searches the whole class path for a provider, which takes far
     * longer than reading an invoice, so it is done once. The factory is only read after it is
     * set up; the parser of the JDK and the common replacements (Woodstox, Aalto) allow threads
     * to create readers from one factory in that case.
     */
    private static final class InputFactory {
        static final XMLInputFactory INSTANCE = create();

        private InputFactory() {
        }

        private static XMLInputFactory create() {
            XMLInputFactory factory = XMLInputFactory.newInstance();
            factory.setProperty(XMLInputFactory.SUPPORT_DTD, Boolean.FALSE);
            factory.setProperty(XMLInputFactory.IS_SUPPORTING_EXTERNAL_ENTITIES, Boolean.FALSE);
            factory.setProperty(XMLInputFactory.IS_NAMESPACE_AWARE, Boolean.TRUE);
            factory.setProperty(XMLInputFactory.IS_COALESCING, Boolean.TRUE);
            return factory;
        }
    }

    private static XmlElement read(XMLStreamReader reader) throws XMLStreamException {
        Deque<XmlElement> open = new ArrayDeque<>();
        Deque<StringBuilder> texts = new ArrayDeque<>();
        XmlElement root = null;
        int elements = 0;
        long characters = 0;
        while (reader.hasNext()) {
            switch (reader.next()) {
                case XMLStreamConstants.DTD:
                    throw new InvoiceFormatException("A document type declaration is not allowed.");
                case XMLStreamConstants.START_ELEMENT:
                    if (open.size() >= MAX_DEPTH) {
                        throw new InvoiceFormatException("The XML is nested deeper than " + MAX_DEPTH + " levels.");
                    }
                    if (++elements > MAX_ELEMENTS) {
                        throw new InvoiceFormatException("The XML has more than " + MAX_ELEMENTS + " elements.");
                    }
                    XmlElement element = start(reader);
                    for (String value : element.attributes().values()) {
                        characters += value.length();
                    }
                    if (open.isEmpty()) {
                        root = element;
                    } else {
                        open.peek().add(element);
                    }
                    open.push(element);
                    texts.push(new StringBuilder());
                    break;
                case XMLStreamConstants.CHARACTERS:
                case XMLStreamConstants.CDATA:
                    if (!open.isEmpty()) {
                        characters += reader.getTextLength();
                        texts.peek().append(reader.getTextCharacters(), reader.getTextStart(),
                                reader.getTextLength());
                    }
                    break;
                case XMLStreamConstants.END_ELEMENT:
                    StringBuilder text = texts.pop();
                    open.pop().text(text.length() == 0 ? null : text.toString());
                    break;
                default:
                    break;
            }
            if (characters > MAX_CHARACTERS) {
                throw new InvoiceFormatException("The XML holds more than " + MAX_CHARACTERS + " characters of text.");
            }
        }
        return root;
    }

    private static XmlElement start(XMLStreamReader reader) {
        String prefix = reader.getPrefix();
        String name = prefix == null || prefix.isEmpty() ? reader.getLocalName()
                : prefix + ":" + reader.getLocalName();
        String namespace = reader.getNamespaceURI();
        XmlElement element = XmlElement.of(name, namespace == null || namespace.isEmpty() ? null : namespace);
        for (int i = 0; i < reader.getAttributeCount(); i++) {
            element.attribute(reader.getAttributeLocalName(i), reader.getAttributeValue(i));
            String attributeNamespace = reader.getAttributeNamespace(i);
            if (attributeNamespace != null && !attributeNamespace.isEmpty()) {
                element.namespacedAttribute(attributeNamespace, reader.getAttributeLocalName(i),
                        reader.getAttributeValue(i));
            }
        }
        return element;
    }

    /**
     * Writes an XML document in UTF-8, with an XML declaration.
     *
     * <p>Elements without content are left out, see {@link XmlElement#isEmpty()}.
     *
     * @param root the root element
     * @param namespaces the namespace declarations for the root element, prefix to URI; an empty
     *     prefix declares the default namespace
     * @param indent whether to put every element on its own, indented line
     * @param out where to write; it is flushed but not closed
     * @throws NullPointerException if an argument is {@code null}
     * @throws InvoiceFormatException if a text or attribute holds a character that XML 1.0 cannot
     *     hold, such as a control character
     * @throws UncheckedIOException if the stream cannot be written
     */
    public static void write(XmlElement root, Map<String, String> namespaces, boolean indent, OutputStream out) {
        Objects.requireNonNull(root, "Root element must not be null");
        Objects.requireNonNull(namespaces, "Namespaces must not be null");
        Objects.requireNonNull(out, "Output must not be null");
        try {
            Writer writer = new OutputStreamWriter(out, StandardCharsets.UTF_8);
            StringBuilder text = new StringBuilder(4096);
            text.append("<?xml version=\"1.0\" encoding=\"UTF-8\"?>\n");
            element(root, namespaces, indent, 0, text, writer);
            if (indent) {
                text.append('\n');
            }
            writer.append(text);
            writer.flush();
        } catch (IOException e) {
            throw new UncheckedIOException("Cannot write the XML document", e);
        }
    }

    /**
     * Writes an XML document to a byte array, see {@link #write}.
     *
     * @param root the root element
     * @param namespaces the namespace declarations for the root element, prefix to URI
     * @param indent whether to put every element on its own, indented line
     * @return the document in UTF-8
     * @throws NullPointerException if an argument is {@code null}
     * @throws InvoiceFormatException if a text holds a character that XML 1.0 cannot hold
     */
    public static byte[] toBytes(XmlElement root, Map<String, String> namespaces, boolean indent) {
        ByteArrayOutputStream out = new ByteArrayOutputStream(8192);
        write(root, namespaces, indent, out);
        return out.toByteArray();
    }

    private static void element(XmlElement element, Map<String, String> namespaces, boolean indent, int depth,
            StringBuilder text, Writer writer) throws IOException {
        if (text.length() > 1 << 16) {
            writer.append(text);
            text.setLength(0);
        }
        indent(indent, depth, text);
        text.append('<').append(element.name());
        if (namespaces != null) {
            for (Map.Entry<String, String> namespace : namespaces.entrySet()) {
                text.append(namespace.getKey().isEmpty() ? " xmlns" : " xmlns:" + namespace.getKey()).append("=\"");
                escape(namespace.getValue(), true, element, text);
                text.append('"');
            }
        }
        for (Map.Entry<String, String> attribute : element.attributes().entrySet()) {
            text.append(' ').append(attribute.getKey()).append("=\"");
            escape(attribute.getValue(), true, element, text);
            text.append('"');
        }
        String content = element.rawText();
        boolean hasChildren = false;
        for (XmlElement child : element.children()) {
            if (!child.isEmpty()) {
                if (!hasChildren) {
                    text.append('>');
                    hasChildren = true;
                }
                if (indent) {
                    text.append('\n');
                }
                element(child, null, indent, depth + 1, text, writer);
            }
        }
        if (hasChildren) {
            if (indent) {
                text.append('\n');
            }
            indent(indent, depth, text);
        } else if (content == null || content.isEmpty()) {
            text.append("/>");
            return;
        } else {
            text.append('>');
            escape(content, false, element, text);
        }
        text.append("</").append(element.name()).append('>');
    }

    private static void indent(boolean indent, int depth, StringBuilder text) {
        if (indent) {
            for (int i = 0; i < depth; i++) {
                text.append(INDENT);
            }
        }
    }

    private static void escape(String value, boolean attribute, XmlElement where, StringBuilder text) {
        for (int i = 0; i < value.length(); ) {
            int c = value.codePointAt(i);
            i += Character.charCount(c);
            switch (c) {
                case '&':
                    text.append("&amp;");
                    break;
                case '<':
                    text.append("&lt;");
                    break;
                case '>':
                    text.append("&gt;");
                    break;
                case '"':
                    text.append(attribute ? "&quot;" : "\"");
                    break;
                case '\t':
                case '\n':
                case '\r':
                    if (attribute || c == '\r') {
                        text.append("&#").append(c).append(';');
                    } else {
                        text.append((char) c);
                    }
                    break;
                default:
                    if (!isXmlCharacter(c)) {
                        throw new InvoiceFormatException("The text of " + where + " holds the character U+"
                                + String.format("%04X", c) + ", which XML cannot hold.");
                    }
                    text.appendCodePoint(c);
                    break;
            }
        }
    }

    private static boolean isXmlCharacter(int c) {
        return c >= 0x20 && c <= 0xD7FF || c >= 0xE000 && c <= 0xFFFD || c >= 0x10000 && c <= 0x10FFFF;
    }
}
