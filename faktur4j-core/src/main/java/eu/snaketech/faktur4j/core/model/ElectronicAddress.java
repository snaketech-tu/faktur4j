package eu.snaketech.faktur4j.core.model;

import java.util.Objects;

/**
 * An electronic address of the seller (BT-34) or the buyer (BT-49), with its scheme.
 *
 * <p>Instances are immutable and thread-safe.
 */
public final class ElectronicAddress extends ModelObject {

    private static final String[] NAMES = {
        "value", "schemeId"
    };

    private final String value;
    private final String schemeId;

    private ElectronicAddress(String value, String schemeId) {
        this.value = value;
        this.schemeId = schemeId;
    }

    /**
     * Creates an electronic address without a scheme identifier.
     *
     * @param value the electronic address
     * @return the electronic address
     * @throws NullPointerException if the electronic address is {@code null}
     */
    public static ElectronicAddress of(String value) {
        return of(value, null);
    }

    /**
     * Creates an electronic address.
     *
     * @param value the electronic address
     * @param schemeId the scheme identifier, or {@code null}
     * @return the electronic address
     * @throws NullPointerException if the electronic address is {@code null}
     */
    public static ElectronicAddress of(String value, String schemeId) {
        Objects.requireNonNull(value, "Electronic address must not be null");
        return new ElectronicAddress(value, schemeId);
    }

    /**
     * Returns the electronic address (BT-34, BT-49, 1..1).
     *
     * @return the electronic address, never {@code null}
     */
    public String value() {
        return value;
    }

    /**
     * Returns the scheme identifier (BT-34-1, BT-49-1, 0..1).
     *
     * <p>A code from {@link eu.snaketech.faktur4j.core.codes.CodeLists#EAS}, for example
     * {@code "EM"} for an email address. EN16931 requires it, but it is optional here so that an
     * invoice without it can be read.
     *
     * @return the scheme identifier, or {@code null} if it is not set
     */
    public String schemeId() {
        return schemeId;
    }

    @Override
    Object[] values() {
        return new Object[] {value, schemeId};
    }

    @Override
    String[] names() {
        return NAMES;
    }
}
