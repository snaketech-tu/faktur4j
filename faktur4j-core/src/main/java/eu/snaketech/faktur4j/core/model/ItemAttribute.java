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
     * Creates an item attribute.
     *
     * @param name the item attribute name
     * @param value the item attribute value
     * @return the item attribute
     * @throws NullPointerException if the item attribute name or the item attribute value is
     *     {@code null}
     */
    public static ItemAttribute of(String name, String value) {
        Objects.requireNonNull(name, "Item attribute name must not be null");
        Objects.requireNonNull(value, "Item attribute value must not be null");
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
     * @return the item attribute value, never {@code null}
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
