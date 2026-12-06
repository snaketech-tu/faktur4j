package eu.snaketech.faktur4j.core.model;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * The sub invoice lines of the XRechnung extension (BG-DEX-01): lines that break down a line of the
 * invoice. In UBL they are {@code cac:SubInvoiceLine} elements nested in the line they belong to; in
 * the model they are lines whose parent line identifier (BT-X-304) names that line.
 *
 * <p>An invoice uses sub invoice lines when its specification identifier (BT-24) is that of the
 * XRechnung extension, a line has a parent line identifier and no line has a line subtype (BT-X-8),
 * which belongs to the Factur-X profile EXTENDED. Then only the lines without a parent count: they
 * alone go into the sum of the line net amounts (BT-106) and the VAT breakdown, as in UBL, where
 * the rules of EN16931 only see the top-level {@code cac:InvoiceLine} elements. A sub invoice line
 * should add up to the lines below it (BR-DEX-02, a warning) and must have its own VAT category
 * (BR-DEX-03).
 */
public final class SubInvoiceLines {

    private SubInvoiceLines() {
    }

    /**
     * Tells whether an invoice uses sub invoice lines of the XRechnung extension.
     *
     * @param invoice the invoice
     * @return whether it does
     */
    public static boolean used(Invoice invoice) {
        if (invoice.processControl() == null
                || !Specification.XRECHNUNG_3_0_EXTENSION.equals(invoice.processControl().specificationIdentifier())) {
            return false;
        }
        boolean nested = false;
        for (InvoiceLine line : invoice.lines()) {
            if (line.subtype() != null) {
                return false;
            }
            nested |= line.parentIdentifier() != null;
        }
        return nested;
    }

    /**
     * Tells whether a line of an invoice counts in its totals and VAT breakdown: for an invoice with
     * sub invoice lines only a line without a parent does; otherwise see {@link LineSubtype#counts}.
     *
     * @param invoice the invoice
     * @param line one of its lines
     * @return whether the line counts
     */
    public static boolean counts(Invoice invoice, InvoiceLine line) {
        return used(invoice) ? line.parentIdentifier() == null : LineSubtype.counts(line);
    }

    /**
     * Returns the lines of an invoice that have no parent line.
     *
     * @param invoice the invoice
     * @return the top-level lines, in order
     */
    public static List<InvoiceLine> topLevel(Invoice invoice) {
        List<InvoiceLine> lines = new ArrayList<>();
        for (InvoiceLine line : invoice.lines()) {
            if (line.parentIdentifier() == null) {
                lines.add(line);
            }
        }
        return Collections.unmodifiableList(lines);
    }
}
