package eu.snaketech.faktur4j.web.stax;

/**
 * The event types of {@code javax.xml.stream.XMLStreamConstants}, with the values of the JDK. The
 * reader of this package gives {@link #START_ELEMENT}, {@link #END_ELEMENT}, {@link #CHARACTERS}
 * and {@link #DTD} only.
 */
public interface XMLStreamConstants {

    /** An element starts. */
    int START_ELEMENT = 1;

    /** An element ends. */
    int END_ELEMENT = 2;

    /** A processing instruction. */
    int PROCESSING_INSTRUCTION = 3;

    /** Text. */
    int CHARACTERS = 4;

    /** A comment. */
    int COMMENT = 5;

    /** Ignorable white space. */
    int SPACE = 6;

    /** The document starts. */
    int START_DOCUMENT = 7;

    /** The document ends. */
    int END_DOCUMENT = 8;

    /** An entity reference. */
    int ENTITY_REFERENCE = 9;

    /** An attribute. */
    int ATTRIBUTE = 10;

    /** A document type declaration. */
    int DTD = 11;

    /** A CDATA section. */
    int CDATA = 12;

    /** A namespace declaration. */
    int NAMESPACE = 13;

    /** A notation declaration. */
    int NOTATION_DECLARATION = 14;

    /** An entity declaration. */
    int ENTITY_DECLARATION = 15;
}
