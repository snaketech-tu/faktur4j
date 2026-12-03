package eu.snaketech.faktur4j.core;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

import org.junit.jupiter.api.Test;

/**
 * Guards the JDK test matrix: when the build asks for the tests to run on a specific Java version
 * ({@code -PtestJavaVersion=8}), this fails if they run on another one.
 */
class TestRuntimeTest {

    @Test
    void testsRunOnTheRequestedJavaVersion() {
        String requested = System.getProperty("faktur4j.test.javaVersion");
        assumeTrue(requested != null && !requested.isEmpty(), "no specific Java version requested");

        String specification = System.getProperty("java.specification.version");
        String major = specification.startsWith("1.") ? specification.substring(2) : specification;

        assertThat(major).isEqualTo(requested);
    }
}
