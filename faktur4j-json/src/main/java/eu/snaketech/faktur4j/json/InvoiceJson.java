package eu.snaketech.faktur4j.json;

/** The constants of the faktur4j JSON invoice format. */
public final class InvoiceJson {

    /** The version of the format that this library writes. */
    public static final String VERSION = "1.0";

    /** The major version of {@link #VERSION}; the reader accepts every document of this major version. */
    public static final int MAJOR_VERSION = 1;

    /** The name of the property that holds the format version. */
    public static final String VERSION_PROPERTY = "formatVersion";

    /** The identifier of the JSON Schema of the format ({@code $id}). */
    public static final String SCHEMA_ID = "urn:faktur4j:schema:invoice:1.0";

    /** The media type for documents in the format. */
    public static final String MEDIA_TYPE = "application/json";

    private InvoiceJson() {
    }
}
