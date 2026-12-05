package eu.snaketech.faktur4j.benchmarks;

import eu.snaketech.faktur4j.core.model.Invoice;

/**
 * The measured tasks, in a form that a program can pick by name. Each one is prepared the way the
 * JMH benchmark of the same task is set up, and then calls the same method of
 * {@link Faktur4jOperations} or {@link MustangOperations}.
 */
enum Task {
    WRITE_CII("Write CII XML (with totals)", 10, 1000),
    READ_CII("Read CII XML", 10, 1000),
    VALIDATE_CII("Validate CII XML (different depth)", 10, 1000),
    WRITE_HYBRID_PDF("Write hybrid PDF", 10, 100),
    READ_HYBRID_PDF("Read hybrid PDF", 10, 100),
    RENDER_PDF("Render invoice as PDF (different layout)", 10, 100);

    /** The name of the task in a report. */
    final String title;

    /** The numbers of invoice lines the memory of the task is measured with, smallest first. */
    final int[] lineCounts;

    Task(String title, int... lineCounts) {
        this.title = title;
        this.lineCounts = lineCounts;
    }

    /** One call of a task; the result is returned so that it stays alive until the call ends. */
    interface Call {
        Object run() throws Exception;
    }

    /**
     * Prepares the task for one library: loads the input and builds the model, which are no part
     * of the task itself.
     */
    Call prepare(Library library, int lines) {
        boolean faktur4j = library == Library.FAKTUR4J;
        switch (this) {
            case WRITE_CII:
                if (faktur4j) {
                    Invoice draft = Faktur4jInvoices.draft(lines);
                    return () -> Faktur4jOperations.writeCii(draft);
                } else {
                    org.mustangproject.Invoice invoice = MustangInvoices.invoice(lines);
                    return () -> MustangOperations.writeCii(invoice);
                }
            case READ_CII: {
                byte[] xml = Inputs.cii(lines);
                return faktur4j ? () -> Faktur4jOperations.readCii(xml) : () -> MustangOperations.readCii(xml);
            }
            case VALIDATE_CII: {
                byte[] xml = Inputs.cii(lines);
                return faktur4j ? () -> Faktur4jOperations.validateCii(xml)
                        : () -> MustangOperations.validateCii(xml);
            }
            case WRITE_HYBRID_PDF: {
                byte[] pdfA = Inputs.pdfA(lines);
                if (faktur4j) {
                    Invoice draft = Faktur4jInvoices.draft(lines);
                    return () -> Faktur4jOperations.writeHybridPdf(pdfA, draft);
                } else {
                    org.mustangproject.Invoice invoice = MustangInvoices.invoice(lines);
                    return () -> MustangOperations.writeHybridPdf(pdfA, invoice);
                }
            }
            case READ_HYBRID_PDF: {
                byte[] hybridPdf = Inputs.hybridPdf(lines);
                return faktur4j ? () -> Faktur4jOperations.readHybridPdf(hybridPdf)
                        : () -> MustangOperations.readHybridPdf(hybridPdf);
            }
            case RENDER_PDF: {
                byte[] xml = Inputs.cii(lines);
                return faktur4j ? () -> Faktur4jOperations.renderPdf(xml) : () -> MustangOperations.renderPdf(xml);
            }
            default:
                throw new IllegalStateException("Unknown task " + this);
        }
    }

    /** The two libraries. */
    enum Library {
        FAKTUR4J, MUSTANG
    }
}
