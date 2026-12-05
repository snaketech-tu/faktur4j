package eu.snaketech.faktur4j.web.stax;

/** {@code javax.xml.stream.XMLStreamException} for TeaVM, see {@link XMLStreamConstants}. */
public class XMLStreamException extends Exception {

    private static final long serialVersionUID = 1L;

    /**
     * Creates an exception.
     *
     * @param message the description
     */
    public XMLStreamException(String message) {
        super(message);
    }

    /**
     * Returns the cause, as StAX calls it.
     *
     * @return always {@code null}; the browser parser reads from memory
     */
    public Throwable getNestedException() {
        return null;
    }
}
