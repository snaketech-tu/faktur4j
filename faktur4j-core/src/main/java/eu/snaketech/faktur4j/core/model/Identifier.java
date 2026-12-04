package eu.snaketech.faktur4j.core.model;

import java.util.Objects;

/**
 * An identifier with an optional scheme.
 *
 * <p>Used for business terms such as the seller identifier (BT-29) with its scheme identifier
 * (BT-29-1). Which code list the scheme comes from depends on the business term.
 *
 * <p>Instances are immutable and thread-safe.
 */
public final class Identifier extends ModelObject {

    private static final String[] NAMES = {
        "value", "schemeId"
    };

    private final String value;
    private final String schemeId;

    private Identifier(String value, String schemeId) {
        this.value = value;
        this.schemeId = schemeId;
    }

    /**
     * Creates an identifier without a scheme identifier.
     *
     * @param value the identifier
     * @return the identifier
     * @throws NullPointerException if the identifier is {@code null}
     */
    public static Identifier of(String value) {
        return of(value, null);
    }

    /**
     * Creates an identifier.
     *
     * @param value the identifier
     * @param schemeId the scheme identifier, or {@code null}
     * @return the identifier
     * @throws NullPointerException if the identifier is {@code null}
     */
    public static Identifier of(String value, String schemeId) {
        Objects.requireNonNull(value, "Identifier must not be null");
        return new Identifier(value, schemeId);
    }

    /**
     * Returns the identifier (1..1).
     *
     * @return the identifier, never {@code null}
     */
    public String value() {
        return value;
    }

    /**
     * Returns the scheme identifier (0..1).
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
