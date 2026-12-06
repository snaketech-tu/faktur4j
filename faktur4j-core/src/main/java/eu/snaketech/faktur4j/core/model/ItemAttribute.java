package eu.snaketech.faktur4j.core.model;

import java.util.Objects;

/**
 * A property of an item, as a name and a value.
 *
 * <p>Business group BG-32 of EN16931-1. The profile EXTENDED of Factur-X and ZUGFeRD adds a type
 * code (BT-X-11), which the CII writer writes only for EXTENDED and the UBL writer leaves out.
 * Instances are immutable and thread-safe.
 */
public final class ItemAttribute extends ModelObject {

    private static final String[] NAMES = {
        "name", "value", "typeCode"
    };

    private final String name;
    private final String value;
    private final String typeCode;

    private ItemAttribute(String name, String value, String typeCode) {
        this.name = name;
        this.value = value;
        this.typeCode = typeCode;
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
        return new ItemAttribute(name, value, null);
    }

    /**
     * Returns a copy of this attribute with a type code (BT-X-11), a business term of the profile
     * EXTENDED: a code of UNTDID 6313 or of the Factur-X extension of it, such as {@code "MATERIAL"}.
     * Other codes get the warning BR-FXEXT-04.
     *
     * @param typeCode the type code, or {@code null}
     * @return the attribute with the type code
     */
    public ItemAttribute withTypeCode(String typeCode) {
        return new ItemAttribute(name, value, typeCode);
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

    /**
     * Returns the item attribute type code (BT-X-11, 0..1).
     *
     * @return the type code, or {@code null} if it is not set
     */
    public String typeCode() {
        return typeCode;
    }

    @Override
    Object[] values() {
        return new Object[] {name, value, typeCode};
    }

    @Override
    String[] names() {
        return NAMES;
    }
}
