package eu.snaketech.faktur4j.core.types;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InvalidObjectException;
import java.io.ObjectInputStream;
import java.io.ObjectOutputStream;
import java.io.ObjectStreamClass;
import java.io.Serializable;
import org.junit.jupiter.api.Test;

class SerializationTest {

    @Test
    void valuesSurviveARoundTrip() throws Exception {
        assertThat(roundTrip(Amount.of("-1250.50"))).isEqualTo(Amount.of("-1250.50"));
        assertThat(roundTrip(Quantity.of("0.250"))).isEqualTo(Quantity.of("0.25"));
        assertThat(roundTrip(UnitPrice.of("0.12345"))).isEqualTo(UnitPrice.of("0.12345"));
        assertThat(roundTrip(Percentage.of("19"))).isEqualTo(Percentage.of("19"));
        assertThat(roundTrip(CurrencyCode.of("CHF"))).isEqualTo(CurrencyCode.of("CHF"));
    }

    @Test
    void constantsKeepTheirIdentity() throws Exception {
        assertThat(roundTrip(Amount.ZERO)).isSameAs(Amount.ZERO);
        assertThat(roundTrip(Percentage.ZERO)).isSameAs(Percentage.ZERO);
        assertThat(roundTrip(CurrencyCode.EUR)).isSameAs(CurrencyCode.EUR);
    }

    @Test
    void invalidTextInTheStreamIsRejected() {
        assertInvalid(new SerializedValue(SerializedValue.AMOUNT, "1.005"));
        assertInvalid(new SerializedValue(SerializedValue.AMOUNT, null));
        assertInvalid(new SerializedValue(SerializedValue.QUANTITY, "1e9"));
        assertInvalid(new SerializedValue(SerializedValue.UNIT_PRICE, "-1"));
        assertInvalid(new SerializedValue(SerializedValue.PERCENTAGE, "-1"));
        assertInvalid(new SerializedValue(SerializedValue.CURRENCY_CODE, "euro"));
        assertInvalid(new SerializedValue((byte) 99, "1"));
    }

    /**
     * A stream that names a value class directly, instead of the proxy, must not create an
     * instance. The stream is forged by serializing a look-alike class and renaming it.
     */
    @Test
    void streamsThatBypassTheProxyAreRejected() throws Exception {
        assertThatThrownBy(() -> deserialize(forge(CurrencyCode.class)))
                .isInstanceOf(InvalidObjectException.class)
                .hasMessageContaining("proxy");
        assertThatThrownBy(() -> deserialize(forge(Amount.class)))
                .isInstanceOf(InvalidObjectException.class)
                .hasMessageContaining("proxy");
    }

    private static void assertInvalid(SerializedValue forged) {
        assertThatThrownBy(() -> roundTrip(forged)).isInstanceOf(InvalidObjectException.class);
    }

    private static Object roundTrip(Object value) throws IOException, ClassNotFoundException {
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        try (ObjectOutputStream out = new ObjectOutputStream(bytes)) {
            out.writeObject(value);
        }
        return deserialize(bytes.toByteArray());
    }

    private static Object deserialize(byte[] bytes) throws IOException, ClassNotFoundException {
        try (ObjectInputStream in = new ObjectInputStream(new ByteArrayInputStream(bytes))) {
            return in.readObject();
        }
    }

    /** Writes an empty stand-in object whose class descriptor claims to be the target class. */
    private static byte[] forge(Class<? extends Serializable> target) throws IOException {
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        try (ObjectOutputStream out = new ObjectOutputStream(bytes) {
            @Override
            protected void writeClassDescriptor(ObjectStreamClass desc) throws IOException {
                if (desc.forClass() == StandIn.class) {
                    writeUTF(target.getName());
                    writeLong(ObjectStreamClass.lookup(target).getSerialVersionUID());
                    writeByte(2); // SC_SERIALIZABLE
                    writeShort(0); // no fields
                } else {
                    super.writeClassDescriptor(desc);
                }
            }
        }) {
            out.writeObject(new StandIn());
        }
        return bytes.toByteArray();
    }

    private static final class StandIn implements Serializable {
        private static final long serialVersionUID = 1L;
    }
}
