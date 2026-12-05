package eu.snaketech.faktur4j.web;

import org.teavm.extension.spi.substitution.SimpleSubstitutionPolicy;
import org.teavm.extension.spi.substitution.SubstitutionSink;

/**
 * Tells TeaVM to take the classes of {@code javax.xml.stream}, which it does not have, from
 * {@link eu.snaketech.faktur4j.web.stax}.
 *
 * <p>Runs inside the TeaVM compiler, not in the browser.
 */
public final class StaxSubstitution extends SimpleSubstitutionPolicy {

    /** Creates the policy; TeaVM finds it as a service. */
    public StaxSubstitution() {
        // Nothing to set up.
    }

    @Override
    public void contribute(SubstitutionSink sink) {
        sink.selectClasses(inPackage("javax.xml.stream"))
                .replacePackage("javax.xml.stream", "eu.snaketech.faktur4j.web.stax");
    }
}
