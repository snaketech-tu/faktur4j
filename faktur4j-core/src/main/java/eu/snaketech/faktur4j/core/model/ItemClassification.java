package eu.snaketech.faktur4j.core.model;

import java.util.Objects;

/**
 * A classification of an item, for example a CPV or UNSPSC code.
 *
 * <p>Business term BT-158 of EN16931-1. Instances are immutable and thread-safe.
 */
public final class ItemClassification extends ModelObject {

    private static final String[] NAMES = {
        "code", "listId", "listVersionId"
    };

    private final String code;
    private final String listId;
    private final String listVersionId;

    private ItemClassification(String code, String listId, String listVersionId) {
        this.code = code;
        this.listId = listId;
        this.listVersionId = listVersionId;
    }

    /**
     * Creates an item classification without a scheme identifier and a scheme version identifier.
     *
     * @param code the item classification identifier
     * @return the item classification
     * @throws NullPointerException if the item classification identifier is {@code null}
     */
    public static ItemClassification of(String code) {
        return of(code, null, null);
    }

    /**
     * Creates an item classification without a scheme version identifier.
     *
     * @param code the item classification identifier
     * @param listId the scheme identifier, or {@code null}
     * @return the item classification
     * @throws NullPointerException if the item classification identifier is {@code null}
     */
    public static ItemClassification of(String code, String listId) {
        return of(code, listId, null);
    }

    /**
     * Creates an item classification.
     *
     * @param code the item classification identifier
     * @param listId the scheme identifier, or {@code null}
     * @param listVersionId the scheme version identifier, or {@code null}
     * @return the item classification
     * @throws NullPointerException if the item classification identifier is {@code null}
     */
    public static ItemClassification of(String code, String listId, String listVersionId) {
        Objects.requireNonNull(code, "Item classification identifier must not be null");
        return new ItemClassification(code, listId, listVersionId);
    }

    /**
     * Returns the item classification identifier (BT-158, 1..1).
     *
     * @return the item classification identifier, never {@code null}
     */
    public String code() {
        return code;
    }

    /**
     * Returns the scheme identifier (BT-158-1, 0..1).
     *
     * <p>A code from {@link eu.snaketech.faktur4j.core.codes.CodeLists#UNTDID_7143}. EN16931
     * requires it, but it is optional here so that an invoice without it can be read.
     *
     * @return the scheme identifier, or {@code null} if it is not set
     */
    public String listId() {
        return listId;
    }

    /**
     * Returns the scheme version identifier (BT-158-2, 0..1).
     *
     * @return the scheme version identifier, or {@code null} if it is not set
     */
    public String listVersionId() {
        return listVersionId;
    }

    @Override
    Object[] values() {
        return new Object[] {code, listId, listVersionId};
    }

    @Override
    String[] names() {
        return NAMES;
    }
}
