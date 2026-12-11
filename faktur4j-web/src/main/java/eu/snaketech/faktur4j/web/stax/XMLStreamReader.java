package eu.snaketech.faktur4j.web.stax;

/** The part of {@code javax.xml.stream.XMLStreamReader} that faktur4j uses, see {@link XMLStreamConstants}. */
public interface XMLStreamReader {

    /**
     * Tells whether there is another event.
     *
     * @return {@code true} before the end of the document
     * @throws XMLStreamException never
     */
    boolean hasNext() throws XMLStreamException;

    /**
     * Moves to the next event.
     *
     * @return the event type, see {@link XMLStreamConstants}
     * @throws XMLStreamException never
     */
    int next() throws XMLStreamException;

    /**
     * Returns the type of the current event.
     *
     * @return the event type, see {@link XMLStreamConstants}; 0 before the first event
     */
    int getEventType();

    /**
     * Returns the prefix of the current element.
     *
     * @return the prefix, or {@code null}
     */
    String getPrefix();

    /**
     * Returns the local name of the current element.
     *
     * @return the local name
     */
    String getLocalName();

    /**
     * Returns the namespace of the current element.
     *
     * @return the namespace URI, or {@code null}
     */
    String getNamespaceURI();

    /**
     * Returns the number of attributes of the current element.
     *
     * @return the number of attributes, namespace declarations not counted
     */
    int getAttributeCount();

    /**
     * Returns the local name of an attribute.
     *
     * @param index the position of the attribute
     * @return the local name
     */
    String getAttributeLocalName(int index);

    /**
     * Returns the namespace URI of an attribute.
     *
     * @param index the position of the attribute
     * @return the namespace URI, or {@code null} if the attribute has none
     */
    String getAttributeNamespace(int index);

    /**
     * Returns the value of an attribute.
     *
     * @param index the position of the attribute
     * @return the value
     */
    String getAttributeValue(int index);

    /**
     * Returns the current text.
     *
     * @return the text of the current {@link XMLStreamConstants#CHARACTERS} event
     */
    String getText();

    /**
     * Returns the characters of the current text.
     *
     * @return an array that holds the text
     */
    char[] getTextCharacters();

    /**
     * Returns where the current text starts in {@link #getTextCharacters()}.
     *
     * @return the start
     */
    int getTextStart();

    /**
     * Returns the length of the current text.
     *
     * @return the length
     */
    int getTextLength();

    /**
     * Frees the reader.
     *
     * @throws XMLStreamException never
     */
    void close() throws XMLStreamException;
}
