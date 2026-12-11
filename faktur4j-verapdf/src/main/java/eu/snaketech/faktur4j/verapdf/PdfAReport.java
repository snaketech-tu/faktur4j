package eu.snaketech.faktur4j.verapdf;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/** The result of checking a PDF against PDF/A. */
public final class PdfAReport {

    private final String flavour;
    private final boolean compliant;
    private final List<String> failures;
    private final boolean stoppedEarly;

    PdfAReport(String flavour, boolean compliant, List<String> failures, boolean stoppedEarly) {
        this.flavour = flavour;
        this.compliant = compliant;
        this.failures = Collections.unmodifiableList(new ArrayList<String>(failures));
        this.stoppedEarly = stoppedEarly;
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
     * Tells whether the file keeps all rules of the flavour, and is of the part that the validator
     * demands, if it demands one.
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
     *         rule; first, if the validator demands a part of PDF/A that the file does not claim, an
     *         entry that says so; empty if the file is compliant
     */
    public List<String> failures() {
        return failures;
    }

    /**
     * Tells whether the check reached the largest number of failed checks it collects
     * ({@link PdfAValidator#maxFailures(int)}) and stopped there, so that the file may break more
     * rules than {@link #failures()} lists.
     *
     * @return {@code true} if the check stopped early
     */
    public boolean stoppedEarly() {
        return stoppedEarly;
    }

    @Override
    public String toString() {
        return "PDF/A-" + flavour + (compliant ? ": compliant" : ": " + failures.size() + " broken rules"
                + (stoppedEarly ? " (the check stopped early)" : ""));
    }
}
