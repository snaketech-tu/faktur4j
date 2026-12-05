package eu.snaketech.faktur4j.cli;

import eu.snaketech.faktur4j.cii.CiiReader;
import eu.snaketech.faktur4j.cii.CiiWriter;
import eu.snaketech.faktur4j.core.calc.InvoiceCalculator;
import eu.snaketech.faktur4j.core.io.InvoiceFormatException;
import eu.snaketech.faktur4j.core.io.XmlElement;
import eu.snaketech.faktur4j.core.io.XmlIo;
import eu.snaketech.faktur4j.core.model.Invoice;
import eu.snaketech.faktur4j.core.rules.BusinessRules;
import eu.snaketech.faktur4j.core.rules.Issue;
import eu.snaketech.faktur4j.core.rules.ValidationResult;
import eu.snaketech.faktur4j.json.InvoiceJsonReader;
import eu.snaketech.faktur4j.pdf.HybridPdfInspector;
import eu.snaketech.faktur4j.pdf.HybridPdfReader;
import eu.snaketech.faktur4j.pdf.HybridPdfWriter;
import eu.snaketech.faktur4j.pdf.HybridProfile;
import eu.snaketech.faktur4j.pdf.NotPdfAException;
import eu.snaketech.faktur4j.pdf.check.HybridPdfCheck;
import eu.snaketech.faktur4j.pdf.check.HybridPdfReport;
import eu.snaketech.faktur4j.pdf.render.InvoiceRenderer;
import eu.snaketech.faktur4j.ubl.UblReader;
import eu.snaketech.faktur4j.ubl.UblWriter;
import eu.snaketech.faktur4j.verapdf.PdfAReport;
import eu.snaketech.faktur4j.verapdf.PdfAValidator;
import java.io.ByteArrayInputStream;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/** What the command line tool and the server do with documents, in one place for both. */
final class Documents {

    /** The kinds of files the tool reads, told apart by their first bytes. */
    enum Kind { JSON, XML, PDF }

    private Documents() {
    }

    /**
     * Tells what a file is.
     *
     * @throws InvoiceFormatException if it is neither JSON nor XML nor PDF
     */
    static Kind kind(byte[] data) {
        int i = 0;
        if (data.length >= 3 && (data[0] & 0xFF) == 0xEF && (data[1] & 0xFF) == 0xBB && (data[2] & 0xFF) == 0xBF) {
            i = 3;
        }
        while (i < data.length && (data[i] == ' ' || data[i] == '\t' || data[i] == '\r' || data[i] == '\n')) {
            i++;
        }
        if (i < data.length && data[i] == '{') {
            return Kind.JSON;
        }
        if (i < data.length && data[i] == '<') {
            return Kind.XML;
        }
        if (i + 4 < data.length && data[i] == '%' && data[i + 1] == 'P' && data[i + 2] == 'D' && data[i + 3] == 'F') {
            return Kind.PDF;
        }
        throw new InvoiceFormatException("The input is not recognised: it is neither JSON nor XML nor a PDF.");
    }

    /**
     * Reads an invoice from the faktur4j JSON format, from Cross Industry Invoice or UBL XML, or
     * from a hybrid PDF.
     */
    static Invoice read(byte[] data) {
        switch (kind(data)) {
            case JSON:
                return InvoiceJsonReader.create().read(data);
            case PDF:
                return readXml(HybridPdfReader.create().extract(data).xml());
            default:
                return readXml(data);
        }
    }

    private static Invoice readXml(byte[] xml) {
        XmlElement root = XmlIo.parse(new ByteArrayInputStream(xml));
        if (CiiReader.isCii(root)) {
            return CiiReader.create().read(root);
        }
        if (UblReader.isUbl(root)) {
            return UblReader.create().read(root);
        }
        throw new InvoiceFormatException("The XML is not an invoice this tool reads: the root element is "
                + root.localName() + ", not a Cross Industry Invoice and not a UBL invoice or credit note.");
    }

    /** Calculates the totals if asked to, and checks the business rules if asked to. */
    static Invoice prepare(Invoice invoice, boolean calculate, boolean validate, String rules) {
        Invoice prepared;
        try {
            prepared = calculate ? InvoiceCalculator.en16931().calculate(invoice) : invoice;
        } catch (ArithmeticException e) {
            throw new InvoiceFormatException("The invoice cannot be calculated: " + e.getMessage() + ".", e);
        }
        if (validate) {
            ValidationResult result = check(prepared, rules);
            if (!result.isValid()) {
                throw new RulesBrokenException(result);
            }
        }
        return prepared;
    }

    /**
     * Checks the business rules.
     *
     * @param rules {@code en16931}, {@code xrechnung}, or {@code auto} or {@code null} for the rules
     *        that the specification identifier of the invoice names
     */
    static ValidationResult check(Invoice invoice, String rules) {
        switch (rulesName(rules)) {
            case "en16931":
                return BusinessRules.en16931().check(invoice);
            case "xrechnung":
                return BusinessRules.xrechnung().check(invoice);
            default:
                return BusinessRules.matching(invoice).check(invoice);
        }
    }

    /** Returns {@code auto}, {@code en16931} or {@code xrechnung}, or refuses any other name. */
    private static String rulesName(String rules) {
        String name = rules == null ? "auto" : rules.toLowerCase(Locale.ROOT);
        if (!name.equals("auto") && !name.equals("en16931") && !name.equals("xrechnung")) {
            throw new UsageException("Unknown rules '" + rules + "': use auto, en16931 or xrechnung.");
        }
        return name;
    }

    /**
     * Checks the business rules of an invoice. A hybrid PDF is checked as a whole: how the XML is
     * embedded, its business rules, and whether the visible PDF shows the same invoice.
     *
     * @param calculate whether to calculate before checking; a hybrid PDF is then only checked
     *        for its business rules, because the visible PDF shows the invoice before the calculation
     * @param rules as for {@link #check(Invoice, String)}
     */
    static ValidationResult validate(byte[] data, boolean calculate, String rules) {
        if (calculate || kind(data) != Kind.PDF) {
            return check(prepare(read(data), calculate, false, null), rules);
        }
        String name = rulesName(rules);
        HybridPdfReport report = HybridPdfCheck.create(root -> CiiReader.create().read(root))
                .check(HybridPdfInspector.create().inspect(data));
        if (report.invoice() == null || name.equals("auto")) {
            return ValidationResult.of(report.issues());
        }
        List<Issue> issues = new ArrayList<>(report.embedding().issues());
        issues.addAll(check(report.invoice(), rules).issues());
        issues.addAll(report.visibleContent().issues());
        return ValidationResult.of(issues);
    }

    /**
     * Writes an invoice as XML.
     *
     * @param syntax {@code cii}, {@code ubl}, or {@code null} for CII
     */
    static byte[] xml(Invoice invoice, String syntax) {
        String name = syntax == null ? "cii" : syntax.toLowerCase(Locale.ROOT);
        switch (name) {
            case "cii":
                return CiiWriter.create().toBytes(invoice);
            case "ubl":
                return UblWriter.create().toBytes(invoice);
            default:
                throw new UsageException("Unknown syntax '" + syntax + "': use cii or ubl.");
        }
    }

    /**
     * Finds a profile by its name.
     *
     * @param name the name of the constant or the conformance level, or {@code null}
     * @return the profile, or {@code null} for {@code null}
     */
    static HybridProfile profile(String name) {
        if (name == null) {
            return null;
        }
        String wanted = name.trim().replace('-', '_').replace(' ', '_').toUpperCase(Locale.ROOT);
        for (HybridProfile profile : HybridProfile.values()) {
            if (profile.name().equals(wanted) || profile.name().replace("_", "").equals(wanted.replace("_", ""))) {
                return profile;
            }
        }
        throw new UsageException("Unknown profile '" + name
                + "': use minimum, basic-wl, basic, en16931, extended or xrechnung.");
    }

    /**
     * Draws the visible invoice as a PDF/A-3 file.
     *
     * @param language {@code de} or {@code en}, or {@code null} for the language that fits the
     *        country of the seller
     * @param logo a PNG or JPEG image for the letterhead, or {@code null}
     */
    static byte[] render(Invoice invoice, String language, byte[] logo) {
        InvoiceRenderer renderer = InvoiceRenderer.create();
        if (language != null) {
            String name = language.trim().toLowerCase(Locale.ROOT);
            if (!name.equals("de") && !name.equals("en")) {
                throw new UsageException("Unknown language '" + language + "': use de or en.");
            }
            renderer = renderer.locale(name.equals("de") ? Locale.GERMANY : Locale.UK);
        }
        if (logo != null) {
            try {
                renderer = renderer.logo(logo);
            } catch (IllegalArgumentException e) {
                throw new InvoiceFormatException(e.getMessage(), e);
            }
        }
        return renderer.render(invoice);
    }

    /**
     * Embeds invoice XML in a PDF.
     *
     * @param profile the profile, or {@code null} to find it from the XML
     * @param convert whether a PDF that is not PDF/A is converted with Ghostscript first
     * @param verify whether the result is checked with veraPDF; a converted PDF always is
     * @throws RulesBrokenException if the checked result is not valid PDF/A
     */
    static byte[] hybrid(byte[] pdf, byte[] xml, HybridProfile profile, boolean convert, boolean verify) {
        HybridProfile chosen = profile == null ? HybridProfile.detect(xml) : profile;
        HybridPdfWriter writer = HybridPdfWriter.create();
        byte[] result;
        boolean check = verify;
        try {
            result = writer.embed(pdf, xml, chosen);
        } catch (NotPdfAException e) {
            if (!convert) {
                throw e;
            }
            result = writer.embed(Ghostscript.fromEnvironment().toPdfA(pdf), xml, chosen);
            check = true;
        }
        if (check) {
            verifyPdf(result);
        }
        return result;
    }

    /**
     * Checks a PDF against PDF/A.
     *
     * @throws RulesBrokenException if it is not valid
     */
    static PdfAReport verifyPdf(byte[] pdf) {
        PdfAReport report = PdfAValidator.create().validate(pdf);
        if (!report.isCompliant()) {
            throw new RulesBrokenException(report.flavour(), report.failures());
        }
        return report;
    }
}
