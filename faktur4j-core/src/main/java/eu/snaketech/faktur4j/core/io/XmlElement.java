package eu.snaketech.faktur4j.core.io;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/**
 * An XML element in a small, mutable tree: a name, attributes, child elements and text.
 *
 * <p>The writers build such a tree and hand it to {@link XmlIo#write}; elements that end up
 * without text and without written children are left out, so a writer can add optional parts
 * without checking each for {@code null}. The readers get such a tree from {@link XmlIo#parse} and
 * look elements up by their local name.
 *
 * <p>Instances are not thread-safe.
 */
public final class XmlElement {

    private final String name;
    private final String localName;
    private final String namespace;
    private Map<String, String> attributes;
    /** The attributes read with a namespace, keyed by namespace URI and local name. */
    private Map<String, String> namespacedAttributes;
    private List<XmlElement> children;
    private String text;
    private boolean kept;

    private XmlElement(String name, String namespace) {
        this.name = name;
        int colon = name.indexOf(':');
        this.localName = colon < 0 ? name : name.substring(colon + 1);
        this.namespace = namespace;
    }

    /**
     * Creates an element without a namespace URI, for writing.
     *
     * @param name the name as it is written, with its prefix, for example {@code "ram:ID"}
     * @return the element
     * @throws NullPointerException if the name is {@code null}
     */
    public static XmlElement of(String name) {
        return of(name, null);
    }

    /**
     * Creates an element.
     *
     * @param name the name with its prefix, if it has one
     * @param namespace the namespace URI, or {@code null}
     * @return the element
     * @throws NullPointerException if the name is {@code null}
     */
    public static XmlElement of(String name, String namespace) {
        return new XmlElement(Objects.requireNonNull(name, "Element name must not be null"), namespace);
    }

    /**
     * Returns the name with its prefix.
     *
     * @return the qualified name
     */
    public String name() {
        return name;
    }

    /**
     * Returns the name without its prefix.
     *
     * @return the local name
     */
    public String localName() {
        return localName;
    }

    /**
     * Returns the namespace URI.
     *
     * @return the namespace URI, or {@code null} if the element has none or was made for writing
     */
    public String namespace() {
        return namespace;
    }

    /**
     * Appends a child element.
     *
     * @param childName the name of the child with its prefix
     * @return the new child
     */
    public XmlElement add(String childName) {
        return add(of(childName));
    }

    /**
     * Appends an existing element as a child.
     *
     * @param child the child
     * @return the child
     * @throws NullPointerException if the child is {@code null}
     */
    public XmlElement add(XmlElement child) {
        Objects.requireNonNull(child, "Child must not be null");
        if (children == null) {
            children = new ArrayList<>();
        }
        children.add(child);
        return child;
    }

    /**
     * Appends a child element with text, unless the text is {@code null} or empty.
     *
     * @param childName the name of the child with its prefix
     * @param childText the text, or {@code null}
     * @return the child; when there is no text, an element that is not part of the tree, so that
     *     attributes can be set on the result either way
     */
    public XmlElement add(String childName, String childText) {
        XmlElement child = of(childName);
        if (childText == null || childText.isEmpty()) {
            return child;
        }
        child.text = childText;
        return add(child);
    }

    /**
     * Sets an attribute, unless the value is {@code null}.
     *
     * @param attributeName the name of the attribute with its prefix, if it has one
     * @param value the value, or {@code null}
     * @return this element
     */
    public XmlElement attribute(String attributeName, String value) {
        Objects.requireNonNull(attributeName, "Attribute name must not be null");
        if (value != null) {
            if (attributes == null) {
                attributes = new LinkedHashMap<>();
            }
            attributes.put(attributeName, value);
        }
        return this;
    }

    /**
     * Sets the text.
     *
     * @param newText the text, or {@code null} for none
     * @return this element
     */
    public XmlElement text(String newText) {
        this.text = newText;
        return this;
    }

    /**
     * Makes the writer write this element even when it has no content, for elements that a schema
     * requires.
     *
     * @return this element
     */
    public XmlElement keep() {
        this.kept = true;
        return this;
    }

    /**
     * Tells whether {@link #keep()} was called, so that this element is written even when it has
     * no content.
     *
     * @return {@code true} if the element is kept
     */
    public boolean isKept() {
        return kept;
    }

    /**
     * Returns the text of this element without surrounding white space.
     *
     * @return the text, or {@code null} if there is none or only white space
     */
    public String text() {
        if (text == null) {
            return null;
        }
        String trimmed = text.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }

    /**
     * Returns the value of an attribute without a namespace. An attribute that was read in a
     * namespace, such as {@code x:schemeID}, is found only by {@link #attributeIn(String, String)}.
     *
     * @param attributeName the name of the attribute without a prefix
     * @return the value, or {@code null} if the attribute is not set
     */
    public String attribute(String attributeName) {
        return attributes == null ? null : attributes.get(attributeName);
    }

    /**
     * Returns the value of an attribute in a namespace, as read from a document. Unlike
     * {@link #attribute(String)}, this tells apart attributes with the same local name in different
     * namespaces, such as {@code pdfaid:part} and {@code pdfuaid:part}.
     *
     * @param attributeNamespace the namespace URI of the attribute
     * @param attributeLocalName the name of the attribute without a prefix
     * @return the value, or {@code null} if the element was not read with that attribute
     */
    public String attributeIn(String attributeNamespace, String attributeLocalName) {
        return namespacedAttributes == null ? null
                : namespacedAttributes.get(key(attributeNamespace, attributeLocalName));
    }

    /** Records an attribute in a namespace; called by the reader, not written. */
    void namespacedAttribute(String attributeNamespace, String attributeLocalName, String value) {
        if (namespacedAttributes == null) {
            namespacedAttributes = new LinkedHashMap<>();
        }
        namespacedAttributes.put(key(attributeNamespace, attributeLocalName), value);
    }

    private static String key(String attributeNamespace, String attributeLocalName) {
        return attributeNamespace + '\u0000' + attributeLocalName;
    }

    /**
     * Returns the attributes in the order they were set.
     *
     * @return an unmodifiable view
     */
    public Map<String, String> attributes() {
        return attributes == null ? Collections.<String, String>emptyMap()
                : Collections.unmodifiableMap(attributes);
    }

    /**
     * Returns all child elements in document order.
     *
     * @return an unmodifiable view
     */
    public List<XmlElement> children() {
        return children == null ? Collections.<XmlElement>emptyList() : Collections.unmodifiableList(children);
    }

    /**
     * Returns the child elements with a local name.
     *
     * @param childLocalName the name without a prefix
     * @return the matching children in document order; empty if there are none
     */
    public List<XmlElement> children(String childLocalName) {
        if (children == null) {
            return Collections.emptyList();
        }
        List<XmlElement> result = new ArrayList<>();
        for (XmlElement child : children) {
            if (child.localName.equals(childLocalName)) {
                result.add(child);
            }
        }
        return result;
    }

    /**
     * Returns the first child element with a local name.
     *
     * @param childLocalName the name without a prefix
     * @return the child, or {@code null} if there is none
     */
    public XmlElement child(String childLocalName) {
        if (children != null) {
            for (XmlElement child : children) {
                if (child.localName.equals(childLocalName)) {
                    return child;
                }
            }
        }
        return null;
    }

    /**
     * Follows a path of local names, taking the first matching child at each step.
     *
     * @param path the local names from a child of this element downwards
     * @return the element at the end of the path, or {@code null} if a step has no match
     */
    public XmlElement find(String... path) {
        XmlElement current = this;
        for (String step : path) {
            current = current.child(step);
            if (current == null) {
                return null;
            }
        }
        return current;
    }

    /**
     * Returns the trimmed text of the element at the end of a path.
     *
     * @param path the local names from a child of this element downwards
     * @return the text, or {@code null} if the element is missing or has no text
     */
    public String textAt(String... path) {
        XmlElement element = find(path);
        return element == null ? null : element.text();
    }

    /**
     * Tells whether this element would be left out when written: it has no text and no child
     * that is written, and {@link #keep()} was not called.
     *
     * @return {@code true} if the element is left out
     */
    public boolean isEmpty() {
        if (kept || text != null && !text.isEmpty()) {
            return false;
        }
        if (children != null) {
            for (XmlElement child : children) {
                if (!child.isEmpty()) {
                    return false;
                }
            }
        }
        return true;
    }

    /**
     * Returns the text exactly as it is in the document, with its white space, for the few terms
     * in which white space has a meaning, such as the line breaks of the payment terms (BT-20).
     *
     * @return the text, or {@code null} if there is none
     */
    public String rawText() {
        return text;
    }

    /**
     * Returns the text exactly as it is in the document, unless it holds only white space.
     *
     * @param path the local names from a child of this element downwards
     * @return the text with its white space, or {@code null} if the element is missing or blank
     */
    public String rawTextAt(String... path) {
        XmlElement element = find(path);
        return element == null || element.text() == null ? null : element.text;
    }

    /**
     * Returns the name, for debugging.
     *
     * @return for example {@code "<ram:ID>"}
     */
    @Override
    public String toString() {
        return "<" + name + ">";
    }
}
