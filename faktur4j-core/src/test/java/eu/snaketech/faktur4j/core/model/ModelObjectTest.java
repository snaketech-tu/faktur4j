package eu.snaketech.faktur4j.core.model;

import static org.assertj.core.api.Assertions.assertThat;

import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import org.junit.jupiter.api.Test;

class ModelObjectTest {

    private static int cachedHash(ModelObject object) throws ReflectiveOperationException {
        Field field = ModelObject.class.getDeclaredField("hash");
        field.setAccessible(true);
        return field.getInt(object);
    }

    private static Attachment attachment(int size, byte last) {
        byte[] content = new byte[size];
        content[size - 1] = last;
        return Attachment.of(content, MimeCode.PDF, "a.pdf");
    }

    @Test
    void theHashCodeIsComputedOnceAndKept() throws ReflectiveOperationException {
        Attachment attachment = attachment(1 << 20, (byte) 1);
        int expected = 31 * Attachment.class.getName().hashCode()
                + Arrays.deepHashCode(new Object[] {attachment.content(), MimeCode.PDF, "a.pdf"});

        assertThat(cachedHash(attachment)).isZero();
        assertThat(attachment.hashCode()).isEqualTo(expected);
        assertThat(cachedHash(attachment)).isEqualTo(expected);
        assertThat(attachment.hashCode()).isEqualTo(expected);
    }

    @Test
    void equalsComparesTheValuesWhateverHashCodesAreKnown() {
        Attachment one = attachment(1 << 20, (byte) 1);
        Attachment same = attachment(1 << 20, (byte) 1);
        Attachment other = attachment(1 << 20, (byte) 2);

        // No hash code known yet.
        assertThat(one.equals(same)).isTrue();
        assertThat(one.equals(other)).isFalse();
        // One of them known.
        one.hashCode();
        assertThat(one.equals(same)).isTrue();
        assertThat(same.equals(one)).isTrue();
        assertThat(one.equals(other)).isFalse();
        // Both known.
        same.hashCode();
        other.hashCode();
        assertThat(one.equals(same)).isTrue();
        assertThat(one.equals(other)).isFalse();
        assertThat(one).hasSameHashCodeAs(same);
    }

    @Test
    void equalHashCodesDoNotMakeObjectsEqual() {
        // "Aa" and "BB" have the same hash code.
        Identifier aa = Identifier.of("Aa");
        Identifier bb = Identifier.of("BB");

        assertThat(aa.hashCode()).isEqualTo(bb.hashCode());
        assertThat(aa).isNotEqualTo(bb);
        assertThat(InvoiceNote.of("Aa")).isNotEqualTo(Identifier.of("Aa"));
    }

    @Test
    void nestedObjectsKeepTheirHashCodes() throws ReflectiveOperationException {
        Attachment attachment = attachment(1 << 16, (byte) 3);
        AdditionalDocument document = AdditionalDocument.builder().reference("A").attachment(attachment).build();
        Invoice invoice = Invoice.builder().number("1").additionalDocuments(Arrays.asList(document)).build();

        int hash = invoice.hashCode();

        assertThat(cachedHash(document)).isEqualTo(document.hashCode()).isNotZero();
        assertThat(cachedHash(attachment)).isEqualTo(attachment.hashCode()).isNotZero();
        assertThat(invoice.toBuilder().build()).isEqualTo(invoice).hasSameHashCodeAs(invoice);
        assertThat(invoice.hashCode()).isEqualTo(hash);
    }

    @Test
    void threadsGetTheSameHashCode() throws Exception {
        Attachment attachment = attachment(1 << 20, (byte) 4);
        ExecutorService threads = Executors.newFixedThreadPool(4);
        try {
            List<Future<Integer>> results = new ArrayList<>();
            for (int i = 0; i < 8; i++) {
                results.add(threads.submit((Callable<Integer>) attachment::hashCode));
            }
            Set<Integer> hashes = new HashSet<>();
            for (Future<Integer> result : results) {
                hashes.add(result.get());
            }

            assertThat(hashes).containsExactly(attachment(1 << 20, (byte) 4).hashCode());
        } finally {
            threads.shutdownNow();
        }
    }
}
