package eu.snaketech.faktur4j.core.types;

import java.io.InvalidObjectException;
import java.io.ObjectStreamException;
import java.io.Serializable;

/**
 * The serialized form of all value types in this package: a type tag and the text form.
 *
 * <p>Reading goes through the public factory of the value type, so a forged or damaged stream
 * cannot create a value that breaks the type's rules.
 */
final class SerializedValue implements Serializable {

    private static final long serialVersionUID = 1L;

    static final byte AMOUNT = 1;
    static final byte QUANTITY = 2;
    static final byte UNIT_PRICE = 3;
    static final byte PERCENTAGE = 4;
    static final byte CURRENCY_CODE = 5;

    private final byte type;
    private final String text;

    SerializedValue(byte type, String text) {
        this.type = type;
        this.text = text;
    }

    private Object readResolve() throws ObjectStreamException {
        try {
            switch (type) {
                case AMOUNT:
                    return Amount.of(text);
                case QUANTITY:
                    return Quantity.of(text);
                case UNIT_PRICE:
                    return UnitPrice.of(text);
                case PERCENTAGE:
                    return Percentage.of(text);
                case CURRENCY_CODE:
                    return CurrencyCode.of(text);
                default:
                    throw new InvalidObjectException("Unknown value type: " + type);
            }
        } catch (IllegalArgumentException | NullPointerException e) {
            InvalidObjectException invalid = new InvalidObjectException(e.getMessage());
            invalid.initCause(e);
            throw invalid;
        }
    }
}
