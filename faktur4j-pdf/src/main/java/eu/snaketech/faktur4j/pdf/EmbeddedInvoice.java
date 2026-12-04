package eu.snaketech.faktur4j.pdf;

/** The invoice XML found inside a hybrid PDF. */
public final class EmbeddedInvoice {

    private final String fileName;
    private final byte[] xml;

    EmbeddedInvoice(String fileName, byte[] xml) {
        this.fileName = fileName;
        this.xml = xml;
    }

    /**
     * Returns the name the invoice has as a file inside the PDF.
     *
     * @return the file name, for example {@code factur-x.xml}
     */
    public String fileName() {
        return fileName;
    }

    /**
     * Returns the invoice XML.
     *
     * @return a copy of the bytes of the embedded file
     */
    public byte[] xml() {
        return xml.clone();
    }
}
