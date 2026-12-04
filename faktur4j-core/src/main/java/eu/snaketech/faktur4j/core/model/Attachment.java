package eu.snaketech.faktur4j.core.model;

import java.util.Objects;

/**
 * A document embedded in the invoice (BT-125), with its MIME code (BT-125-1) and file name
 * (BT-125-2).
 *
 * <p>Instances are immutable and thread-safe. The content is copied when the attachment is made
 * and every time it is read.
 */
public final class Attachment extends ModelObject {

    private static final String[] NAMES = {"content", "mimeCode", "filename"};

    private final byte[] content;
    private final MimeCode mimeCode;
    private final String filename;

    private Attachment(byte[] content, MimeCode mimeCode, String filename) {
        this.content = content;
        this.mimeCode = mimeCode;
        this.filename = filename;
    }

    /**
     * Creates an attachment.
     *
     * <p>EN16931 requires the MIME code and the file name, but they may be {@code null} here so that
     * an invoice without them can be read.
     *
     * @param content the content of the document; the array is copied
     * @param mimeCode the MIME code, or {@code null}
     * @param filename the file name, or {@code null}
     * @return the attachment
     * @throws NullPointerException if the content is {@code null}
     */
    public static Attachment of(byte[] content, MimeCode mimeCode, String filename) {
        Objects.requireNonNull(content, "Attachment content must not be null");
        return new Attachment(content.clone(), mimeCode, filename);
    }

    /**
     * Returns the content of the document (BT-125, 0..1).
     *
     * @return a copy of the content, never {@code null}
     */
    public byte[] content() {
        return content.clone();
    }

    /**
     * Returns the size of the content.
     *
     * @return the number of bytes
     */
    public int size() {
        return content.length;
    }

    /**
     * Returns the MIME code of the document (BT-125-1, 1..1).
     *
     * @return the MIME code, or {@code null} if it is not set
     */
    public MimeCode mimeCode() {
        return mimeCode;
    }

    /**
     * Returns the file name of the document (BT-125-2, 1..1).
     *
     * @return the file name, or {@code null} if it is not set
     */
    public String filename() {
        return filename;
    }

    @Override
    Object[] values() {
        return new Object[] {content, mimeCode, filename};
    }

    @Override
    String[] names() {
        return NAMES;
    }

    /** Shows the size of the content instead of the bytes. */
    @Override
    Object describe(Object value) {
        return value instanceof byte[] ? ((byte[]) value).length + " bytes" : value;
    }
}
