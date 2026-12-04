package eu.snaketech.faktur4j.core.codes;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import org.junit.jupiter.api.Test;

/** Loads every generated list, on whatever JDK the tests run on. */
class CodeListsTest {

    @Test
    void everyListLoads() {
        assertThat(CodeLists.all()).hasSize(16);
        assertThat(new HashSet<>(CodeLists.all())).hasSize(16);
        for (CodeList list : CodeLists.all()) {
            assertThat(list.size()).as(list.toString()).isPositive();
            assertThat(list.codes()).as(list.toString()).doesNotContain("");
            assertThat(list.version()).as(list.toString()).isNotEmpty();
            for (String code : list.codes()) {
                assertThat(list.nameOf(code)).as(list + " " + code).isNotNull();
            }
        }
    }

    @Test
    void knownCodes() {
        assertThat(CodeLists.UNTDID_1001.nameOf("380")).isEqualTo("Commercial invoice");
        assertThat(CodeLists.UNTDID_1001.contains("381")).isTrue();
        assertThat(CodeLists.UNTDID_1153.contains("AAA")).isTrue();
        assertThat(CodeLists.UNTDID_2005.contains("35")).isTrue();
        assertThat(CodeLists.UNTDID_4451.contains("AAI")).isTrue();
        assertThat(CodeLists.UNTDID_4461.contains("58")).isTrue();
        assertThat(CodeLists.UNTDID_5189.contains("95")).isTrue();
        assertThat(CodeLists.UNTDID_5305.codes()).contains("S", "Z", "E", "AE", "K", "G", "O", "L", "M");
        assertThat(CodeLists.UNTDID_7143.contains("STI")).isTrue();
        assertThat(CodeLists.UNTDID_7161.contains("FC")).isTrue();
        assertThat(CodeLists.UNECE_REC_20.contains("C62")).isTrue();
        assertThat(CodeLists.UNECE_REC_20.contains("H87")).isTrue();
        assertThat(CodeLists.UNECE_REC_21.contains("XBX")).isTrue();
        assertThat(CodeLists.EAS.contains("EM")).isTrue();
        assertThat(CodeLists.EAS.contains("0204")).isTrue();
        assertThat(CodeLists.ICD.contains("0088")).isTrue();
        assertThat(CodeLists.VATEX.contains("VATEX-EU-AE")).isTrue();
        assertThat(CodeLists.ISO_3166_1.contains("DE")).isTrue();
        assertThat(CodeLists.ISO_3166_1.contains("de")).isFalse();
        assertThat(CodeLists.ISO_4217.nameOf("EUR")).isEqualTo("Euro");
        assertThat(CodeLists.ISO_4217.contains("XYZ")).isFalse();
    }

    @Test
    void concurrentFirstUseLoadsOnce() throws Exception {
        CodeList list = CodeList.fromResource("UN/ECE Rec 20", "3", "rec20.tsv");
        ExecutorService pool = Executors.newFixedThreadPool(8);
        try {
            List<Future<Integer>> results = new ArrayList<>();
            for (int i = 0; i < 8; i++) {
                results.add(pool.submit((Callable<Integer>) list::size));
            }
            for (Future<Integer> result : results) {
                assertThat(result.get()).isEqualTo(CodeLists.UNECE_REC_20.size());
            }
        } finally {
            pool.shutdown();
        }
    }
}
