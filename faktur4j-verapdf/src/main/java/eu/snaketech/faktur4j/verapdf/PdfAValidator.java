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
 * <p>Instances are immutable and can be shared between threads.
 */
public final class PdfAValidator {

    static {
        VeraGreenfieldFoundryProvider.initialise();
    }

    private PdfAValidator() {
    }

    /**
     * Creates a validator.
     *
     * @return the validator
     */
    public static PdfAValidator create() {
        return new PdfAValidator();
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
        try (PDFAParser parser = Foundries.defaultInstance().createParser(new ByteArrayInputStream(pdf))) {
            PDFAFlavour flavour = PDFAFlavour.PDFA_3_B;
            for (PDFAFlavour claimed : parser.getFlavours()) {
                if (claimed.getPart().getFamily() == PDFAFlavour.SpecificationFamily.PDF_A) {
                    flavour = claimed;
                    break;
                }
            }
            try (PDFAValidator validator = Foundries.defaultInstance().createValidator(flavour, false)) {
                ValidationResult result = validator.validate(parser);
                Set<String> failures = new LinkedHashSet<String>();
                for (TestAssertion assertion : result.getTestAssertions()) {
                    if (assertion.getStatus() == TestAssertion.Status.FAILED) {
                        failures.add("Clause " + assertion.getRuleId().getClause() + ", test "
                                + assertion.getRuleId().getTestNumber() + ": " + assertion.getMessage());
                    }
                }
                List<String> list = new ArrayList<String>(failures);
                return new PdfAReport(flavour.getId(), result.isCompliant(), list);
            }
        } catch (Exception e) {
            throw new InvoiceFormatException("The PDF cannot be checked against PDF/A: " + e.getMessage(), e);
        }
    }
}
