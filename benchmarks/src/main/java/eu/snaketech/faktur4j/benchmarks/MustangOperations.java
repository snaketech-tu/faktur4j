package eu.snaketech.faktur4j.benchmarks;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.text.ParseException;
import javax.xml.xpath.XPathExpressionException;
import org.mustangproject.Invoice;
import org.mustangproject.ZUGFeRD.Profiles;
import org.mustangproject.ZUGFeRD.ZUGFeRD2PullProvider;
import org.mustangproject.ZUGFeRD.ZUGFeRDExporterFromA3;
import org.mustangproject.ZUGFeRD.ZUGFeRDInvoiceImporter;
import org.mustangproject.ZUGFeRD.ZUGFeRDVisualizer;
import org.mustangproject.validator.ZUGFeRDValidator;

/**
 * The measured tasks, done with Mustang through its public API, as its documentation shows it.
 * Each method is the counterpart of the method of the same name in {@link Faktur4jOperations}.
 */
final class MustangOperations {

    /** The profile that corresponds to the specification identifier of the faktur4j invoices. */
    static final String PROFILE = "EN16931";

    private MustangOperations() {
    }

    /** Writes an invoice as CII; Mustang calculates the totals while it writes. */
    static byte[] writeCii(Invoice invoice) {
        ZUGFeRD2PullProvider provider = new ZUGFeRD2PullProvider();
        provider.setProfile(Profiles.getByName(PROFILE));
        provider.generateXML(invoice);
        return provider.getXML();
    }

    /** Reads a CII invoice into the model. */
    static Invoice readCii(byte[] xml) throws IOException, ParseException, XPathExpressionException {
        ZUGFeRDInvoiceImporter importer = new ZUGFeRDInvoiceImporter();
        importer.setRawXML(xml);
        return importer.extractInvoice();
    }

    /**
     * Validates a CII invoice: XML schema, the official Schematron rules and Mustang's own
     * calculation check. This is a deeper check than the one of faktur4j, see the README.
     */
    static Validation validateCii(byte[] xml) {
        ZUGFeRDValidator validator = new ZUGFeRDValidator();
        String report = validator.validate(xml, "invoice.xml");
        return new Validation(validator.wasCompletelyValid(), report);
    }

    /** Writes an invoice as CII, calculating its totals, and embeds it in a PDF/A file. */
    static byte[] writeHybridPdf(byte[] pdfA, Invoice invoice) throws IOException {
        ByteArrayOutputStream out = new ByteArrayOutputStream(8192);
        try (ZUGFeRDExporterFromA3 exporter = new ZUGFeRDExporterFromA3()) {
            exporter.setProducer("faktur4j benchmarks").setCreator("faktur4j benchmarks").setProfile(PROFILE)
                    .load(pdfA);
            exporter.setTransaction(invoice);
            exporter.export(out);
        }
        return out.toByteArray();
    }

    /** Extracts the invoice from a hybrid PDF and reads it into the model. */
    static Invoice readHybridPdf(byte[] hybridPdf) throws ParseException, XPathExpressionException {
        return new ZUGFeRDInvoiceImporter(new ByteArrayInputStream(hybridPdf)).extractInvoice();
    }

    /** Draws a CII invoice as a PDF. */
    static byte[] renderPdf(byte[] xml) {
        return new ZUGFeRDVisualizer().toPDF(new String(xml, StandardCharsets.UTF_8), ZUGFeRDVisualizer.Language.DE);
    }

    /** The outcome of a validation. */
    static final class Validation {
        final boolean valid;
        final String report;

        Validation(boolean valid, String report) {
            this.valid = valid;
            this.report = report;
        }
    }
}
