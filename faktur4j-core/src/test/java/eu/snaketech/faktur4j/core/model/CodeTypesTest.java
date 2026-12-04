package eu.snaketech.faktur4j.core.model;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import eu.snaketech.faktur4j.core.codes.CodeLists;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.List;
import org.junit.jupiter.api.Test;

class CodeTypesTest {

    private static final List<VatCategory> CATEGORIES = Arrays.asList(VatCategory.STANDARD_RATE,
            VatCategory.ZERO_RATED, VatCategory.EXEMPT, VatCategory.REVERSE_CHARGE,
            VatCategory.INTRA_COMMUNITY_SUPPLY, VatCategory.EXPORT, VatCategory.NOT_SUBJECT_TO_VAT,
            VatCategory.CANARY_ISLANDS, VatCategory.CEUTA_MELILLA);

    @Test
    void knownVatCategoriesAreTheConstants() {
        for (VatCategory category : CATEGORIES) {
            assertThat(VatCategory.of(category.code())).isSameAs(category);
            assertThat(category.isKnown()).isTrue();
            assertThat(category.name()).isNotEmpty();
            assertThat(category).hasToString(category.code());
        }
        assertThat(VatCategory.REVERSE_CHARGE.code()).isEqualTo("AE");
        assertThat(VatCategory.STANDARD_RATE.name()).isEqualTo("Standard rate");
    }

    @Test
    void everyVatCategoryIsInTheOfficialCodeList() {
        for (VatCategory category : CATEGORIES) {
            assertThat(CodeLists.UNTDID_5305.contains(category.code())).as(category.code()).isTrue();
        }
    }

    @Test
    void unknownVatCategoriesAreKept() {
        VatCategory unknown = VatCategory.of("B");

        assertThat(unknown.code()).isEqualTo("B");
        assertThat(unknown.isKnown()).isFalse();
        assertThat(unknown.name()).isNull();
        assertThat(unknown).isEqualTo(VatCategory.of("B")).hasSameHashCodeAs(VatCategory.of("B"))
                .isNotEqualTo(VatCategory.STANDARD_RATE).isNotEqualTo("B");
        assertThat(VatCategory.of("s")).isNotEqualTo(VatCategory.STANDARD_RATE);
        assertThatThrownBy(() -> VatCategory.of("")).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> VatCategory.of(null)).isInstanceOf(NullPointerException.class);
    }

    @Test
    void mimeCodes() {
        for (MimeCode code : Arrays.asList(MimeCode.PDF, MimeCode.PNG, MimeCode.JPEG, MimeCode.CSV,
                MimeCode.XLSX, MimeCode.ODS)) {
            assertThat(MimeCode.of(code.code())).isSameAs(code);
            assertThat(code.isKnown()).isTrue();
            assertThat(code).hasToString(code.code());
        }
        MimeCode xml = MimeCode.of("application/xml");
        assertThat(xml.isKnown()).isFalse();
        assertThat(xml).isEqualTo(MimeCode.of("application/xml")).hasSameHashCodeAs(MimeCode.of("application/xml"))
                .isNotEqualTo(MimeCode.PDF).isNotEqualTo("application/xml");
        assertThatThrownBy(() -> MimeCode.of("")).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> MimeCode.of(null)).isInstanceOf(NullPointerException.class);
    }

    @Test
    void vatPointDateCodesMapBetweenBothCodeLists() {
        for (VatPointDateCode code : VatPointDateCode.values()) {
            assertThat(VatPointDateCode.fromUntdid2005(code.untdid2005Code())).isSameAs(code);
            assertThat(VatPointDateCode.fromUntdid2475(code.untdid2475Code())).isSameAs(code);
            assertThat(CodeLists.UNTDID_2005.contains(code.untdid2005Code())).isTrue();
        }
        assertThat(VatPointDateCode.INVOICE_DATE.untdid2005Code()).isEqualTo("3");
        assertThat(VatPointDateCode.INVOICE_DATE.untdid2475Code()).isEqualTo("5");
        assertThat(VatPointDateCode.fromUntdid2005("5")).isNull();
        assertThat(VatPointDateCode.fromUntdid2475("3")).isNull();
        assertThat(VatPointDateCode.fromUntdid2005(null)).isNull();
    }

    @Test
    void attachmentsCopyTheirContent() {
        byte[] content = "a,b".getBytes(StandardCharsets.US_ASCII);
        Attachment attachment = Attachment.of(content, MimeCode.CSV, "data.csv");
        content[0] = 'x';
        attachment.content()[1] = 'x';

        assertThat(attachment.content()).containsExactly('a', ',', 'b');
        assertThat(attachment.size()).isEqualTo(3);
        assertThat(attachment.mimeCode()).isSameAs(MimeCode.CSV);
        assertThat(attachment.filename()).isEqualTo("data.csv");
        assertThat(attachment)
                .isEqualTo(Attachment.of("a,b".getBytes(StandardCharsets.US_ASCII), MimeCode.CSV, "data.csv"))
                .hasSameHashCodeAs(Attachment.of("a,b".getBytes(StandardCharsets.US_ASCII), MimeCode.CSV,
                        "data.csv"))
                .isNotEqualTo(Attachment.of(new byte[3], MimeCode.CSV, "data.csv"))
                .hasToString("Attachment{content=3 bytes, mimeCode=text/csv, filename=data.csv}");
        assertThatThrownBy(() -> Attachment.of(null, MimeCode.CSV, "a")).isInstanceOf(NullPointerException.class);
        Attachment bare = Attachment.of(new byte[0], null, null);
        assertThat(bare.mimeCode()).isNull();
        assertThat(bare.filename()).isNull();
        assertThat(bare).hasToString("Attachment{content=0 bytes}");
    }
}
