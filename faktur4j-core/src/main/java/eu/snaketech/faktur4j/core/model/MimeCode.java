package eu.snaketech.faktur4j.core.model;

import java.util.Objects;

/**
 * The MIME code of an attached document (BT-125-1).
 *
 * <p>The constants are the six types that EN16931 allows. {@link #of(String)} also accepts any
 * other type, so that an invoice that uses one can still be read. The business rules report such
 * a type.
 *
 * <p>Instances are immutable and thread-safe. Two MIME codes are equal if their texts are equal.
 */
public final class MimeCode {

    /** {@code application/pdf}. */
    public static final MimeCode PDF = new MimeCode("application/pdf", true);

    /** {@code image/png}. */
    public static final MimeCode PNG = new MimeCode("image/png", true);

    /** {@code image/jpeg}. */
    public static final MimeCode JPEG = new MimeCode("image/jpeg", true);

    /** {@code text/csv}. */
    public static final MimeCode CSV = new MimeCode("text/csv", true);

    /** {@code application/vnd.openxmlformats-officedocument.spreadsheetml.sheet} (Excel). */
    public static final MimeCode XLSX = new MimeCode(
            "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet", true);

    /** {@code application/vnd.oasis.opendocument.spreadsheet} (OpenDocument spreadsheet). */
    public static final MimeCode ODS = new MimeCode("application/vnd.oasis.opendocument.spreadsheet",
            true);

    private static final MimeCode[] KNOWN = {PDF, PNG, JPEG, CSV, XLSX, ODS};

    private final String code;
    private final boolean known;

    private MimeCode(String code, boolean known) {
        this.code = code;
        this.known = known;
    }

    /**
     * Returns the MIME code for a text.
     *
     * @param code the MIME type, for example {@code "application/pdf"}
     * @return the constant for a known type, otherwise a MIME code that holds the text
     * @throws NullPointerException if the code is {@code null}
     * @throws IllegalArgumentException if the code is empty
     */
    public static MimeCode of(String code) {
        Objects.requireNonNull(code, "MIME code must not be null");
        for (MimeCode candidate : KNOWN) {
            if (candidate.code.equals(code)) {
                return candidate;
            }
        }
        if (code.isEmpty()) {
            throw new IllegalArgumentException("MIME code must not be empty");
        }
        return new MimeCode(code, false);
    }

    /**
     * Returns the MIME type.
     *
     * @return the type, for example {@code "application/pdf"}
     */
    public String code() {
        return code;
    }

    /**
     * Tells whether EN16931 allows this type.
     *
     * @return {@code true} for the constants of this class
     */
    public boolean isKnown() {
        return known;
    }

    @Override
    public boolean equals(Object obj) {
        return obj instanceof MimeCode && code.equals(((MimeCode) obj).code);
    }

    @Override
    public int hashCode() {
        return code.hashCode();
    }

    /**
     * Returns the MIME type.
     *
     * @return the type, for example {@code "application/pdf"}
     */
    @Override
    public String toString() {
        return code;
    }
}
