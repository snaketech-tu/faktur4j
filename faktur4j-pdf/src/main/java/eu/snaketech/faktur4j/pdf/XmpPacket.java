package eu.snaketech.faktur4j.pdf;

import eu.snaketech.faktur4j.core.io.InvoiceFormatException;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.regex.Pattern;
import javax.xml.XMLConstants;
import javax.xml.parsers.DocumentBuilder;
import javax.xml.parsers.DocumentBuilderFactory;
import javax.xml.parsers.ParserConfigurationException;
import javax.xml.transform.OutputKeys;
import javax.xml.transform.Transformer;
import javax.xml.transform.TransformerConfigurationException;
import javax.xml.transform.TransformerFactory;
import javax.xml.transform.dom.DOMSource;
import javax.xml.transform.stream.StreamResult;
import org.w3c.dom.Attr;
import org.w3c.dom.Document;
import org.w3c.dom.Element;
import org.w3c.dom.NamedNodeMap;
import org.w3c.dom.Node;
import org.w3c.dom.NodeList;
import org.w3c.dom.ProcessingInstruction;

/**
 * The XMP metadata of a PDF, as far as hybrid invoices need it: the PDF/A identification and the
 * Factur-X properties with their extension schema.
 */
final class XmpPacket {

    static final String RDF = "http://www.w3.org/1999/02/22-rdf-syntax-ns#";
    static final String PDFA_ID = "http://www.aiim.org/pdfa/ns/id/";
    static final String FACTUR_X = "urn:factur-x:pdfa:CrossIndustryDocument:invoice:1p0#";

    private static final String EXTENSION = "http://www.aiim.org/pdfa/ns/extension/";
    private static final String SCHEMA = "http://www.aiim.org/pdfa/ns/schema#";
    private static final String PROPERTY = "http://www.aiim.org/pdfa/ns/property#";
    private static final String XMLNS = XMLConstants.XMLNS_ATTRIBUTE_NS_URI;

    /** The attributes of the opening xpacket wrapper that PDF/A forbids, with the space before them. */
    private static final Pattern FORBIDDEN_WRAPPER_ATTRIBUTES = Pattern.compile(
            "\\s+(?:bytes|encoding)\\s*=\\s*(?:\"[^\"]*\"|'[^']*')");

    /** The namespaces of Factur-X and of the ZUGFeRD versions before it; stale entries are replaced. */
    private static final Set<String> INVOICE_NAMESPACES = new HashSet<String>(Arrays.asList(
            FACTUR_X,
            "urn:zugferd:pdfa:CrossIndustryDocument:invoice:2p0#",
            "urn:ferd:pdfa:CrossIndustryDocument:invoice:1p0#"));

    private static final String[][] PROPERTIES = {
        {"DocumentFileName", "The name of the embedded invoice file"},
        {"DocumentType", "The type of the embedded document, INVOICE for an invoice"},
        {"Version", "The version of the specification of the embedded invoice"},
        {"ConformanceLevel", "The profile of the embedded invoice"},
    };

    private final Document document;
    private final Element rdf;

    private XmpPacket(Document document, Element rdf) {
        this.document = document;
        this.rdf = rdf;
    }

    /**
     * Reads a packet.
     *
     * @throws InvoiceFormatException if the bytes are not XMP
     */
    static XmpPacket parse(byte[] bytes) {
        Document document;
        try {
            DocumentBuilder builder = Factories.newDocumentBuilder();
            // Without a handler the parser prints errors to the console before throwing them.
            builder.setErrorHandler(null);
            document = builder.parse(new ByteArrayInputStream(bytes));
        } catch (Exception e) {
            throw new InvoiceFormatException("The XMP metadata of the PDF cannot be read: " + e.getMessage(), e);
        }
        NodeList found = document.getElementsByTagNameNS(RDF, "RDF");
        if (found.getLength() == 0) {
            throw new InvoiceFormatException("The XMP metadata of the PDF cannot be read: it has no rdf:RDF element.");
        }
        return new XmpPacket(document, (Element) found.item(0));
    }

    /** Returns the PDF/A part the metadata claims, or {@code null} if it claims none. */
    String pdfaPart() {
        return property(PDFA_ID, "part");
    }

    /** Returns the value of a simple property, written as an attribute or as an element. */
    String property(String namespace, String name) {
        for (Element description : descriptions()) {
            if (description.hasAttributeNS(namespace, name)) {
                return description.getAttributeNS(namespace, name).trim();
            }
            for (Element child : children(description)) {
                if (namespace.equals(child.getNamespaceURI()) && name.equals(child.getLocalName())) {
                    return child.getTextContent().trim();
                }
            }
        }
        return null;
    }

    /** Makes the metadata claim PDF/A-3; the conformance level stays as it is. */
    void claimPdfA3() {
        for (Element description : descriptions()) {
            if (description.hasAttributeNS(PDFA_ID, "part")) {
                description.getAttributeNodeNS(PDFA_ID, "part").setValue("3");
                return;
            }
            for (Element child : children(description)) {
                if (PDFA_ID.equals(child.getNamespaceURI()) && "part".equals(child.getLocalName())) {
                    child.setTextContent("3");
                    return;
                }
            }
        }
        throw new IllegalStateException("The metadata claims no PDF/A part.");
    }

    /** Describes the embedded invoice, replacing an earlier description. */
    void describeInvoice(HybridProfile profile) {
        removeInvoiceProperties();
        removeInvoiceSchemas();

        Element properties = description();
        properties.setAttributeNS(XMLNS, "xmlns:fx", FACTUR_X);
        text(properties, FACTUR_X, "fx:DocumentType", "INVOICE");
        text(properties, FACTUR_X, "fx:DocumentFileName", profile.fileName());
        text(properties, FACTUR_X, "fx:Version", profile.version());
        text(properties, FACTUR_X, "fx:ConformanceLevel", profile.conformanceLevel());

        schemaBag().appendChild(schema());
    }

    /** Returns the packet as bytes, in UTF-8 and inside the xpacket wrapper. */
    byte[] toBytes() {
        ensureWrapper();
        try {
            Transformer transformer = Factories.newTransformer();
            transformer.setOutputProperty(OutputKeys.OMIT_XML_DECLARATION, "yes");
            transformer.setOutputProperty(OutputKeys.ENCODING, "UTF-8");
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            transformer.transform(new DOMSource(document), new StreamResult(out));
            return out.toByteArray();
        } catch (Exception e) {
            throw new InvoiceFormatException("The XMP metadata of the PDF cannot be written: " + e.getMessage(), e);
        }
    }

    /**
     * Makes sure the packet has its xpacket wrapper, and that the opening one has neither the
     * attribute {@code bytes} nor {@code encoding}: XMP deprecates them and PDF/A-2 and PDF/A-3
     * forbid them (ISO 19005-2 and 19005-3, 6.6.2.1).
     */
    private void ensureWrapper() {
        boolean begins = false;
        boolean ends = false;
        for (Node node = document.getFirstChild(); node != null; node = node.getNextSibling()) {
            if (node instanceof ProcessingInstruction && "xpacket".equals(((ProcessingInstruction) node).getTarget())) {
                ProcessingInstruction instruction = (ProcessingInstruction) node;
                String data = instruction.getData();
                if (data.startsWith("begin")) {
                    begins = true;
                    String allowed = FORBIDDEN_WRAPPER_ATTRIBUTES.matcher(data).replaceAll("");
                    if (!allowed.equals(data)) {
                        instruction.setData(allowed);
                    }
                }
                ends |= data.startsWith("end");
            }
        }
        if (!begins) {
            document.insertBefore(document.createProcessingInstruction("xpacket",
                    "begin=\"\uFEFF\" id=\"W5M0MpCehiHzreSzNTczkc9d\""), document.getFirstChild());
        }
        if (!ends) {
            document.appendChild(document.createProcessingInstruction("xpacket", "end=\"w\""));
        }
    }

    private void removeInvoiceProperties() {
        for (Element description : descriptions()) {
            NamedNodeMap attributes = description.getAttributes();
            for (int i = attributes.getLength() - 1; i >= 0; i--) {
                Attr attribute = (Attr) attributes.item(i);
                if (INVOICE_NAMESPACES.contains(attribute.getNamespaceURI())) {
                    description.removeAttributeNode(attribute);
                }
            }
            for (Element child : children(description)) {
                if (INVOICE_NAMESPACES.contains(child.getNamespaceURI())) {
                    description.removeChild(child);
                }
            }
        }
    }

    /**
     * Removes the extension schemas of the invoice namespaces. A schema names its namespace in an
     * element ({@code <pdfaSchema:namespaceURI>}) or, in the short form of RDF, in an attribute of
     * the schema resource; both are found.
     */
    private void removeInvoiceSchemas() {
        NodeList elements = document.getElementsByTagNameNS("*", "*");
        List<Node> stale = new ArrayList<Node>();
        for (int i = 0; i < elements.getLength(); i++) {
            Element element = (Element) elements.item(i);
            boolean invoice = SCHEMA.equals(element.getNamespaceURI()) && "namespaceURI".equals(element.getLocalName())
                    && INVOICE_NAMESPACES.contains(element.getTextContent().trim());
            invoice |= element.hasAttributeNS(SCHEMA, "namespaceURI")
                    && INVOICE_NAMESPACES.contains(element.getAttributeNS(SCHEMA, "namespaceURI").trim());
            if (invoice) {
                Node item = element;
                while (item != null && !(RDF.equals(item.getNamespaceURI()) && "li".equals(item.getLocalName()))) {
                    item = item.getParentNode();
                }
                if (item != null && !stale.contains(item)) {
                    stale.add(item);
                }
            }
        }
        for (Node item : stale) {
            if (item.getParentNode() != null) {
                item.getParentNode().removeChild(item);
            }
        }
    }

    /** Returns the bag of extension schemas, creating it if the metadata has none. */
    private Element schemaBag() {
        NodeList found = document.getElementsByTagNameNS(EXTENSION, "schemas");
        if (found.getLength() > 0) {
            for (Element child : children((Element) found.item(0))) {
                if (RDF.equals(child.getNamespaceURI()) && "Bag".equals(child.getLocalName())) {
                    return child;
                }
            }
        }
        Element description = description();
        description.setAttributeNS(XMLNS, "xmlns:pdfaExtension", EXTENSION);
        Element schemas = document.createElementNS(EXTENSION, "pdfaExtension:schemas");
        description.appendChild(schemas);
        Element bag = document.createElementNS(RDF, "rdf:Bag");
        schemas.appendChild(bag);
        return bag;
    }

    /** Builds the extension schema that declares the four Factur-X properties. */
    private Element schema() {
        Element schema = resource();
        schema.setAttributeNS(XMLNS, "xmlns:pdfaSchema", SCHEMA);
        schema.setAttributeNS(XMLNS, "xmlns:pdfaProperty", PROPERTY);
        text(schema, SCHEMA, "pdfaSchema:schema", "Factur-X PDFA Extension Schema");
        text(schema, SCHEMA, "pdfaSchema:namespaceURI", FACTUR_X);
        text(schema, SCHEMA, "pdfaSchema:prefix", "fx");
        Element property = document.createElementNS(SCHEMA, "pdfaSchema:property");
        schema.appendChild(property);
        Element sequence = document.createElementNS(RDF, "rdf:Seq");
        property.appendChild(sequence);
        for (String[] definition : PROPERTIES) {
            Element item = resource();
            text(item, PROPERTY, "pdfaProperty:name", definition[0]);
            text(item, PROPERTY, "pdfaProperty:valueType", "Text");
            text(item, PROPERTY, "pdfaProperty:category", "external");
            text(item, PROPERTY, "pdfaProperty:description", definition[1]);
            sequence.appendChild(item);
        }
        return schema;
    }

    private Element resource() {
        Element item = document.createElementNS(RDF, "rdf:li");
        item.setAttributeNS(RDF, "rdf:parseType", "Resource");
        return item;
    }

    private Element description() {
        Element description = document.createElementNS(RDF, "rdf:Description");
        description.setAttributeNS(XMLNS, "xmlns:rdf", RDF);
        description.setAttributeNS(RDF, "rdf:about", "");
        rdf.appendChild(description);
        return description;
    }

    private void text(Element parent, String namespace, String name, String value) {
        Element element = document.createElementNS(namespace, name);
        element.setTextContent(value);
        parent.appendChild(element);
    }

    private List<Element> descriptions() {
        List<Element> descriptions = new ArrayList<Element>();
        for (Element child : children(rdf)) {
            if (RDF.equals(child.getNamespaceURI()) && "Description".equals(child.getLocalName())) {
                descriptions.add(child);
            }
        }
        return descriptions;
    }

    private static List<Element> children(Element parent) {
        List<Element> children = new ArrayList<Element>();
        for (Node node = parent.getFirstChild(); node != null; node = node.getNextSibling()) {
            if (node instanceof Element) {
                children.add((Element) node);
            }
        }
        return children;
    }

    /**
     * The XML factories, created on first use and then shared.
     *
     * <p>Looking a factory up searches the whole class path for a provider, which took most of
     * the time of embedding an invoice, so it is done once. JAXP does not promise that a factory
     * can be used by several threads at once, so parsers and transformers are created one at a
     * time; creating one is quick, and each is then used by its own thread only.
     */
    private static final class Factories {
        private static final DocumentBuilderFactory BUILDERS = builders();
        private static final TransformerFactory TRANSFORMERS = transformers();

        private Factories() {
        }

        static DocumentBuilder newDocumentBuilder() throws ParserConfigurationException {
            synchronized (BUILDERS) {
                return BUILDERS.newDocumentBuilder();
            }
        }

        static Transformer newTransformer() throws TransformerConfigurationException {
            synchronized (TRANSFORMERS) {
                return TRANSFORMERS.newTransformer();
            }
        }

        private static DocumentBuilderFactory builders() {
            try {
                DocumentBuilderFactory factory = DocumentBuilderFactory.newInstance();
                factory.setNamespaceAware(true);
                factory.setFeature(XMLConstants.FEATURE_SECURE_PROCESSING, true);
                factory.setFeature("http://apache.org/xml/features/disallow-doctype-decl", true);
                factory.setXIncludeAware(false);
                factory.setExpandEntityReferences(false);
                return factory;
            } catch (ParserConfigurationException e) {
                throw new IllegalStateException("The XML parser cannot be set up to refuse document types: "
                        + e.getMessage(), e);
            }
        }

        private static TransformerFactory transformers() {
            try {
                TransformerFactory factory = TransformerFactory.newInstance();
                factory.setFeature(XMLConstants.FEATURE_SECURE_PROCESSING, true);
                return factory;
            } catch (TransformerConfigurationException e) {
                throw new IllegalStateException("The XML transformer cannot be set up for secure processing: "
                        + e.getMessage(), e);
            }
        }
    }
}
