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
 * are refused, and the depth, the number of elements and attributes and the number of characters
 * are limited. The limits are checked before text is kept, so a document over a limit is refused
 * before it takes the memory. Reading stops with an {@link InvoiceFormatException} when the thread
 * is interrupted. Writing always produces UTF-8 and refuses characters that XML 1.0 cannot hold.
 */
public final class XmlIo {

    /** The deepest nesting of elements that is read. */
    public static final int MAX_DEPTH = 64;

    /**
     * The largest number of elements and attributes, together, that is read. An invoice line takes
     * some 20 to 50, so this fits invoices of 20,000 lines and more.
     */
    public static final int MAX_ELEMENTS = 1_000_000;

    /**
     * The largest number of characters of text, attribute values and names that is read (100
     * million). Attached documents are Base64 text, which takes four characters for three bytes, so
     * this fits attachments of 70 MB.
     */
    public static final long MAX_CHARACTERS = 100_000_000L;

    /** How many parser events are read between two checks whether the thread is interrupted. */
    private static final int INTERRUPT_CHECK_INTERVAL = 4096;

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
     *     declaration or is larger than the limits of this class; or if the thread is interrupted
     * @throws UncheckedIOException if the stream cannot be read
     */
    public static XmlElement parse(InputStream in) {
        return parse(in, MAX_ELEMENTS, MAX_CHARACTERS);
    }

    /** Reads an XML document with other limits, for the tests. */
    static XmlElement parse(InputStream in, int maxElements, long maxCharacters) {
        Objects.requireNonNull(in, "Input must not be null");
        try {
            XMLStreamReader reader = InputFactory.INSTANCE.createXMLStreamReader(in);
            try {
                return read(reader, new Limits(maxElements, maxCharacters));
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
            // Not coalescing: a parser that joins the pieces of a text holds all of it before the
            // limits can be checked. read() joins them itself.
            factory.setProperty(XMLInputFactory.IS_COALESCING, Boolean.FALSE);
            return factory;
        }
    }

    private static XmlElement read(XMLStreamReader reader, Limits limits) throws XMLStreamException {
        Deque<XmlElement> open = new ArrayDeque<>();
        // The text of the open element at each depth, reused for its siblings.
        StringBuilder[] texts = new StringBuilder[MAX_DEPTH];
        XmlElement root = null;
        int events = 0;
        while (reader.hasNext()) {
            int event = reader.next();
            // The REST server stops work that takes too long by interrupting it.
            if (++events % INTERRUPT_CHECK_INTERVAL == 0 && Thread.currentThread().isInterrupted()) {
                throw new InvoiceFormatException("Reading the XML was interrupted.");
            }
            switch (event) {
                case XMLStreamConstants.DTD:
                    throw new InvoiceFormatException("A document type declaration is not allowed.");
                case XMLStreamConstants.START_ELEMENT:
                    int depth = open.size();
                    if (depth >= MAX_DEPTH) {
                        throw new InvoiceFormatException("The XML is nested deeper than " + MAX_DEPTH + " levels.");
                    }
                    XmlElement element = start(reader, limits);
                    if (open.isEmpty()) {
                        root = element;
                    } else {
                        open.peek().add(element);
                    }
                    open.push(element);
                    if (texts[depth] == null) {
                        texts[depth] = new StringBuilder();
                    } else {
                        texts[depth].setLength(0);
                    }
                    break;
                case XMLStreamConstants.CHARACTERS:
                case XMLStreamConstants.CDATA:
                    if (!open.isEmpty()) {
                        int length = reader.getTextLength();
                        limits.characters(length);
                        texts[open.size() - 1].append(reader.getTextCharacters(), reader.getTextStart(), length);
                    }
                    break;
                case XMLStreamConstants.END_ELEMENT:
                    StringBuilder text = texts[open.size() - 1];
                    open.pop().text(text.length() == 0 ? null : text.toString());
                    break;
                default:
                    break;
            }
        }
        return root;
    }

    /** Counts what a document holds against the limits, before it is kept. */
    private static final class Limits {

        private final int maxElements;
        private final long maxCharacters;
        private int elements;
        private long characters;

        Limits(int maxElements, long maxCharacters) {
            this.maxElements = maxElements;
            this.maxCharacters = maxCharacters;
        }

        void elements(int count) {
            elements += count;
            if (elements > maxElements) {
                throw new InvoiceFormatException("The XML has more than " + maxElements + " elements and attributes.");
            }
        }

        void characters(long count) {
            characters += count;
            if (characters > maxCharacters) {
                throw new InvoiceFormatException("The XML holds more than " + maxCharacters + " characters.");
            }
        }
    }

    private static XmlElement start(XMLStreamReader reader, Limits limits) {
        int attributes = reader.getAttributeCount();
        limits.elements(1 + attributes);
        String prefix = reader.getPrefix();
        String localName = reader.getLocalName();
        limits.characters((long) localName.length() + (prefix == null ? 0 : prefix.length()));
        String name = prefix == null || prefix.isEmpty() ? localName : prefix + ":" + localName;
        String namespace = reader.getNamespaceURI();
        XmlElement element = XmlElement.of(name, namespace == null || namespace.isEmpty() ? null : namespace);
        for (int i = 0; i < attributes; i++) {
            String attributeName = reader.getAttributeLocalName(i);
            String value = reader.getAttributeValue(i);
            String attributeNamespace = reader.getAttributeNamespace(i);
            boolean namespaced = attributeNamespace != null && !attributeNamespace.isEmpty();
            limits.characters((long) attributeName.length() + value.length()
                    + (namespaced ? attributeNamespace.length() : 0));
            // An attribute in a namespace, such as x:schemeID, must not stand in for the attribute
            // without one that the readers look up by its local name.
            if (namespaced) {
                element.namespacedAttribute(attributeNamespace, attributeName, value);
            } else {
                element.attribute(attributeName, value);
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
