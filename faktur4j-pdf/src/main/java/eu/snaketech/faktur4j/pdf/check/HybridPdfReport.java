package eu.snaketech.faktur4j.pdf.check;

import eu.snaketech.faktur4j.core.model.Invoice;
import eu.snaketech.faktur4j.core.rules.Issue;
import eu.snaketech.faktur4j.core.rules.ValidationResult;
import eu.snaketech.faktur4j.pdf.HybridProfile;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * The result of a {@link HybridPdfCheck}: three groups of issues, and the invoice if it could be
 * read.
 *
 * <p>Instances are immutable.
 */
public final class HybridPdfReport {

    private static final ValidationResult NOTHING = ValidationResult.of(Collections.<Issue>emptyList());

    private final String fileName;
    private final HybridProfile profile;
    private final Invoice invoice;
    private final ValidationResult embedding;
    private final ValidationResult businessRules;
    private final ValidationResult visibleContent;

    HybridPdfReport(String fileName, HybridProfile profile, Invoice invoice, ValidationResult embedding,
            ValidationResult businessRules, ValidationResult visibleContent) {
        this.fileName = fileName;
        this.profile = profile;
        this.invoice = invoice;
        this.embedding = embedding;
        this.businessRules = businessRules == null ? NOTHING : businessRules;
        this.visibleContent = visibleContent == null ? NOTHING : visibleContent;
    }

    /**
     * Returns the name of the embedded invoice file.
     *
     * @return such as {@code factur-x.xml}, or {@code null} if the PDF has no embedded invoice
     */
    public String fileName() {
        return fileName;
    }

    /**
     * Returns the profile that the embedded invoice names.
     *
     * @return the profile, or {@code null} if the invoice names none that is known or cannot be read
     */
    public HybridProfile profile() {
        return profile;
    }

    /**
     * Returns the embedded invoice.
     *
     * @return the invoice, or {@code null} if it cannot be read; then only {@link #embedding()} has
     *     issues
     */
    public Invoice invoice() {
        return invoice;
    }

    /**
     * Returns the issues with the way the invoice is embedded: the rules HYB-01 to HYB-12.
     *
     * @return the issues of the embedding
     */
    public ValidationResult embedding() {
        return embedding;
    }

    /**
     * Returns the business rules of the embedded invoice: EN16931 and, where the invoice names it,
     * XRechnung.
     *
     * @return the issues of the business rules; empty if the invoice cannot be read
     */
    public ValidationResult businessRules() {
        return businessRules;
    }

    /**
     * Returns the differences between the visible PDF and the embedded invoice: the rules VIS-00
     * to VIS-13 of {@link VisibleContentCheck}.
     *
     * @return the issues of the comparison; empty if the invoice cannot be read
     */
    public ValidationResult visibleContent() {
        return visibleContent;
    }

    /**
     * Returns all issues: the embedding first, then the business rules, then the visible content.
     *
     * @return all issues; cannot be modified
     */
    public List<Issue> issues() {
        List<Issue> all = new ArrayList<>(embedding.issues());
        all.addAll(businessRules.issues());
        all.addAll(visibleContent.issues());
        return Collections.unmodifiableList(all);
    }

    /**
     * Tells whether the hybrid invoice is valid: it could be read and no check found an error.
     *
     * @return {@code true} if valid; warnings are allowed
     */
    public boolean isValid() {
        return invoice != null && embedding.isValid() && businessRules.isValid() && visibleContent.isValid();
    }
}
