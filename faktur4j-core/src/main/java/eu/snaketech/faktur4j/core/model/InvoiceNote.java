package eu.snaketech.faktur4j.core.model;

import java.util.Objects;

/**
 * An invoice note: a free text with an optional subject.
 *
 * <p>Business group BG-1 of EN16931-1. Instances are immutable and thread-safe.
 */
public final class InvoiceNote extends ModelObject {

    private static final String[] NAMES = {
        "text", "subjectCode"
    };

    private final String text;
    private final String subjectCode;

    private InvoiceNote(String text, String subjectCode) {
        this.text = text;
        this.subjectCode = subjectCode;
    }

    /**
     * Creates an invoice note without an invoice note subject code.
     *
     * @param text the invoice note
     * @return the invoice note
     * @throws NullPointerException if the invoice note is {@code null}
     */
    public static InvoiceNote of(String text) {
        return of(text, null);
    }

    /**
     * Creates an invoice note.
     *
     * @param text the invoice note
     * @param subjectCode the invoice note subject code, or {@code null}
     * @return the invoice note
     * @throws NullPointerException if the invoice note is {@code null}
     */
    public static InvoiceNote of(String text, String subjectCode) {
        Objects.requireNonNull(text, "Invoice note must not be null");
        return new InvoiceNote(text, subjectCode);
    }

    /**
     * Returns the invoice note (BT-22, 1..1).
     *
     * @return the invoice note, never {@code null}
     */
    public String text() {
        return text;
    }

    /**
     * Returns the invoice note subject code (BT-21, 0..1).
     *
     * <p>A code from {@link eu.snaketech.faktur4j.core.codes.CodeLists#UNTDID_4451}.
     *
     * @return the invoice note subject code, or {@code null} if it is not set
     */
    public String subjectCode() {
        return subjectCode;
    }

    @Override
    Object[] values() {
        return new Object[] {text, subjectCode};
    }

    @Override
    String[] names() {
        return NAMES;
    }
}
