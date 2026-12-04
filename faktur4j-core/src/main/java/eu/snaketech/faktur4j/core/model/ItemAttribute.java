package eu.snaketech.faktur4j.core.model;

import java.util.Objects;

/**
 * A property of an item, as a name and a value.
 *
 * <p>Business group BG-32 of EN16931-1. Instances are immutable and thread-safe.
 */
public final class ItemAttribute extends ModelObject {

    private static final String[] NAMES = {
        "name", "value"
    };

    private final String name;
    private final String value;

    private ItemAttribute(String name, String value) {
        this.name = name;
        this.value = value;
    }

    /**
     * Creates an item attribute without an item attribute value.
     *
     * @param name the item attribute name
     * @return the item attribute
     * @throws NullPointerException if the item attribute name is {@code null}
     */
    public static ItemAttribute of(String name) {
        return of(name, null);
    }

    /**
     * Creates an item attribute.
     *
     * @param name the item attribute name
     * @param value the item attribute value, or {@code null}
     * @return the item attribute
     * @throws NullPointerException if the item attribute name is {@code null}
     */
    public static ItemAttribute of(String name, String value) {
        Objects.requireNonNull(name, "Item attribute name must not be null");
        return new ItemAttribute(name, value);
    }

    /**
     * Returns the item attribute name (BT-160, 1..1).
     *
     * @return the item attribute name, never {@code null}
     */
    public String name() {
        return name;
    }

    /**
     * Returns the item attribute value (BT-161, 1..1).
     *
     * <p>EN16931 requires it, but it is optional here so that an invoice without it can be read.
     *
     * @return the item attribute value, or {@code null} if it is not set
     */
    public String value() {
        return value;
    }

    @Override
    Object[] values() {
        return new Object[] {name, value};
    }

    @Override
    String[] names() {
        return NAMES;
    }
}
