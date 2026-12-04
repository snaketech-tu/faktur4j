package eu.snaketech.faktur4j.verapdf;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/** The result of checking a PDF against PDF/A. */
public final class PdfAReport {

    private final String flavour;
    private final boolean compliant;
    private final List<String> failures;

    PdfAReport(String flavour, boolean compliant, List<String> failures) {
        this.flavour = flavour;
        this.compliant = compliant;
        this.failures = Collections.unmodifiableList(new ArrayList<String>(failures));
    }

    /**
     * Returns the PDF/A flavour the file was checked against.
     *
     * @return the part and conformance level, for example {@code 3b}
     */
    public String flavour() {
        return flavour;
    }

    /**
     * Tells whether the file keeps all rules of the flavour.
     *
     * @return {@code true} if no rule is broken
     */
    public boolean isCompliant() {
        return compliant;
    }

    /**
     * Returns the broken rules.
     *
     * @return one entry per broken rule, with the clause of the standard and the description of the
     *         rule; empty if the file is compliant
     */
    public List<String> failures() {
        return failures;
    }

    @Override
    public String toString() {
        return "PDF/A-" + flavour + (compliant ? ": compliant" : ": " + failures.size() + " broken rules");
    }
}
