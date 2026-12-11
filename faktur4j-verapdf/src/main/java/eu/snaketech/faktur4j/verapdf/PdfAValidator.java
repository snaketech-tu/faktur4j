package eu.snaketech.faktur4j.verapdf;

import eu.snaketech.faktur4j.core.io.InvoiceFormatException;
import java.io.ByteArrayInputStream;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import org.verapdf.gf.foundry.VeraGreenfieldFoundryProvider;
import org.verapdf.pdfa.Foundries;
import org.verapdf.pdfa.PDFAParser;
import org.verapdf.pdfa.PDFAValidator;
import org.verapdf.pdfa.VeraPDFFoundry;
import org.verapdf.pdfa.flavours.PDFAFlavour;
import org.verapdf.pdfa.results.TestAssertion;
import org.verapdf.pdfa.results.ValidationResult;

/**
 * Checks PDF files against PDF/A with veraPDF.
 *
 * <p>The file is checked against the PDF/A part and conformance level that its own metadata claims.
 * A file that claims nothing is checked against PDF/A-3b, the least a hybrid invoice has to be.
 *
 * <pre>{@code
 * PdfAReport report = PdfAValidator.create().validate(pdf);
 * if (!report.isCompliant()) {
 *     report.failures().forEach(System.err::println);
 * }
 * }</pre>
 *
 * <p>Any valid PDF/A passes this check, PDF/A-1b and PDF/A-2b as well. ZUGFeRD and Factur-X need
 * PDF/A-3, which {@link #requirePart(int) requirePart(3)} asks for:
 *
 * <pre>{@code
 * PdfAReport report = PdfAValidator.create().requirePart(3).validate(pdf);
 * }</pre>
 *
 * <p>A broken file can break the rules of PDF/A many thousand times. The check stops after
 * {@link #DEFAULT_MAX_FAILURES} failed checks, or as many as {@link #maxFailures(int)} sets, and
 * {@link PdfAReport#stoppedEarly()} tells so; each broken rule is reported once.
 *
 * <p><b>veraPDF's process-wide default.</b> veraPDF finds its parser through
 * {@code org.verapdf.pdfa.Foundries}, a registry shared by the whole JVM. The first check of this
 * class that runs registers veraPDF's Greenfield foundry there as the default
 * ({@code VeraGreenfieldFoundryProvider.initialise()}), as veraPDF's own tools do, unless the
 * application has registered a default foundry before; then that one is used and left in place.
 * Loading this class changes nothing, and the registration happens once.
 *
 * <p>Instances are immutable and can be shared between threads; each check uses its own veraPDF
 * parser and validator.
 */
public final class PdfAValidator {

    /**
     * How many failed checks a validation collects before it stops, unless {@link #maxFailures(int)}
     * sets another number.
     */
    public static final int DEFAULT_MAX_FAILURES = 10_000;

    /** veraPDF records this many failed checks of each rule; one is enough to report the rule. */
    private static final int CHECKS_PER_RULE = 1;

    private final int maxFailures;
    private final int requiredPart;

    private PdfAValidator(int maxFailures, int requiredPart) {
        this.maxFailures = maxFailures;
        this.requiredPart = requiredPart;
    }

    /**
     * Creates a validator that accepts every part of PDF/A and stops after
     * {@link #DEFAULT_MAX_FAILURES} failed checks.
     *
     * @return the validator
     */
    public static PdfAValidator create() {
        return new PdfAValidator(DEFAULT_MAX_FAILURES, 0);
    }

    /**
     * Returns a validator like this one that stops after a number of failed checks. A failed check
     * is one object of the file that breaks one rule, so a single broken rule can fail many checks.
     *
     * @param max the number of failed checks after which the validation stops, at least 1
     * @return the validator
     * @throws IllegalArgumentException if the number is less than 1
     */
    public PdfAValidator maxFailures(int max) {
        if (max < 1) {
            throw new IllegalArgumentException("The number of failures must be at least 1, not " + max + ".");
        }
        return new PdfAValidator(max, requiredPart);
    }

    /**
     * Returns a validator like this one that demands a part of PDF/A. A file that claims another
     * part, or none, is not compliant; it is checked against conformance level B of the part
     * demanded, and the first failure says which part it claims.
     *
     * <p>ZUGFeRD and Factur-X need PDF/A-3 (any conformance level: a, b or u).
     *
     * @param part the part of ISO 19005: 1, 2, 3 or 4
     * @return the validator
     * @throws IllegalArgumentException if the part is not 1, 2, 3 or 4
     */
    public PdfAValidator requirePart(int part) {
        if (part < 1 || part > 4) {
            throw new IllegalArgumentException("PDF/A has the parts 1 to 4, not " + part + ".");
        }
        return new PdfAValidator(maxFailures, part);
    }

    /**
     * Checks a PDF.
     *
     * @param pdf the PDF
     * @return the report
     * @throws IllegalArgumentException if the PDF is {@code null}
     * @throws InvoiceFormatException if the bytes cannot be read as a PDF at all
     */
    public PdfAReport validate(byte[] pdf) {
        if (pdf == null) {
            throw new IllegalArgumentException("The PDF must not be null.");
        }
        VeraPDFFoundry foundry = Foundry.INSTANCE;
        try (PDFAParser parser = foundry.createParser(new ByteArrayInputStream(pdf))) {
            PDFAFlavour claimed = null;
            for (PDFAFlavour flavour : parser.getFlavours()) {
                if (flavour.getPart().getFamily() == PDFAFlavour.SpecificationFamily.PDF_A) {
                    claimed = flavour;
                    break;
                }
            }
            Set<String> failures = new LinkedHashSet<String>();
            PDFAFlavour flavour = claimed == null ? PDFAFlavour.PDFA_3_B : claimed;
            if (requiredPart != 0 && (claimed == null || partOf(claimed) != requiredPart)) {
                failures.add((claimed == null ? "The file does not claim PDF/A" : "The file claims PDF/A-"
                        + claimed.getId()) + ", but PDF/A-" + requiredPart + " is required.");
                flavour = levelB(requiredPart);
            }
            try (PDFAValidator validator = foundry.createFailFastValidator(flavour, maxFailures, CHECKS_PER_RULE,
                    false, false, false)) {
                ValidationResult result = validator.validate(parser);
                for (TestAssertion assertion : result.getTestAssertions()) {
                    if (assertion.getStatus() == TestAssertion.Status.FAILED) {
                        failures.add("Clause " + assertion.getRuleId().getClause() + ", test "
                                + assertion.getRuleId().getTestNumber() + ": " + assertion.getMessage());
                    }
                }
                int failed = 0;
                for (Integer count : result.getFailedChecks().values()) {
                    failed += count;
                }
                List<String> list = new ArrayList<String>(failures);
                return new PdfAReport(flavour.getId(), result.isCompliant() && failures.isEmpty(), list,
                        failed >= maxFailures);
            }
        } catch (Exception e) {
            throw new InvoiceFormatException("The PDF cannot be checked against PDF/A: " + e.getMessage(), e);
        }
    }

    /** The part of ISO 19005 of a PDF/A flavour, such as 3 for {@code 3b}. */
    static int partOf(PDFAFlavour flavour) {
        return flavour.getId().charAt(0) - '0';
    }

    private static PDFAFlavour levelB(int part) {
        switch (part) {
            case 1:
                return PDFAFlavour.PDFA_1_B;
            case 2:
                return PDFAFlavour.PDFA_2_B;
            case 3:
                return PDFAFlavour.PDFA_3_B;
            default:
                return PDFAFlavour.PDFA_4;
        }
    }

    /**
     * The veraPDF foundry, set up on first use: by the JVM's rules for initialising a class, once
     * and safely for every thread.
     */
    private static final class Foundry {

        static final VeraPDFFoundry INSTANCE = create();

        private Foundry() {
        }

        private static VeraPDFFoundry create() {
            if (!Foundries.getProviderIds().contains(Foundries.DEFAULT_PROVIDER_ID)) {
                VeraGreenfieldFoundryProvider.initialise();
            }
            return Foundries.defaultInstance();
        }
    }
}
