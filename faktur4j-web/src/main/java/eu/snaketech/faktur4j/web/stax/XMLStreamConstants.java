package eu.snaketech.faktur4j.web.stax;

/**
 * The event types of {@code javax.xml.stream.XMLStreamConstants} that faktur4j uses.
 */
public interface XMLStreamConstants {

    /** An element starts. */
    int START_ELEMENT = 1;

    /** An element ends. */
    int END_ELEMENT = 2;

    /** Text. */
    int CHARACTERS = 4;

    /** The document ends. */
    int END_DOCUMENT = 8;

    /** A CDATA section. */
    int CDATA = 12;

    /** A document type declaration. */
    int DTD = 11;
}
