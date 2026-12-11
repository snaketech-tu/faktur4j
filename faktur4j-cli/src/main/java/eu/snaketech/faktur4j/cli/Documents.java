package eu.snaketech.faktur4j.cli;

import eu.snaketech.faktur4j.cii.CiiReader;
import eu.snaketech.faktur4j.cii.CiiWriter;
import eu.snaketech.faktur4j.core.calc.InvoiceCalculator;
import eu.snaketech.faktur4j.core.io.InvoiceFormatException;
import eu.snaketech.faktur4j.core.io.XmlElement;
import eu.snaketech.faktur4j.core.io.XmlIo;
import eu.snaketech.faktur4j.core.model.Invoice;
import eu.snaketech.faktur4j.core.model.Profile;
import eu.snaketech.faktur4j.core.model.Syntax;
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
     * @param rules the name of a profile ({@code minimum}, {@code basic-wl}, {@code basic},
     *        {@code en16931}, {@code extended} or {@code xrechnung}), or {@code auto} or
     *        {@code null} for the rules that the specification identifier of the invoice names
     */
    static ValidationResult check(Invoice invoice, String rules) {
        return check(invoice, rules, null);
    }

    /**
     * Checks the business rules of an invoice read from a syntax, see
     * {@link BusinessRules#check(Invoice, Syntax)}.
     */
    private static ValidationResult check(Invoice invoice, String rules, Syntax syntax) {
        Profile profile = rulesProfile(rules);
        return (profile == null ? BusinessRules.matching(invoice) : BusinessRules.forProfile(profile))
                .check(invoice, syntax);
    }

    /** The XML syntax of a document, or {@code null} for JSON. */
    private static Syntax syntax(byte[] data) {
        Kind kind = kind(data);
        if (kind == Kind.JSON) {
            return null;
        }
        byte[] xml = kind == Kind.PDF ? HybridPdfReader.create().extract(data).xml() : data;
        XmlElement root = XmlIo.parse(new ByteArrayInputStream(xml));
        return CiiReader.isCii(root) ? Syntax.CII : UblReader.isUbl(root) ? Syntax.UBL : null;
    }

    /** Returns the profile whose rules are asked for, {@code null} for auto, or refuses an unknown name. */
    private static Profile rulesProfile(String rules) {
        if (rules == null || "auto".equalsIgnoreCase(rules.trim())) {
            return null;
        }
        Profile profile = findProfile(rules);
        if (profile == null) {
            throw new UsageException("Unknown rules '" + rules
                    + "': use auto, minimum, basic-wl, basic, en16931, extended or xrechnung.");
        }
        return profile;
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
            return check(prepare(read(data), calculate, false, null), rules, syntax(data));
        }
        Profile profile = rulesProfile(rules);
        HybridPdfReport report = HybridPdfCheck.create(root -> CiiReader.create().read(root))
                .check(HybridPdfInspector.create().inspect(data));
        if (report.invoice() == null || profile == null) {
            return ValidationResult.of(report.issues());
        }
        List<Issue> issues = new ArrayList<>(report.embedding().issues());
        issues.addAll(BusinessRules.forProfile(profile).check(report.invoice(), Syntax.CII).issues());
        issues.addAll(report.visibleContent().issues());
        return ValidationResult.of(issues);
    }

    /**
     * Writes an invoice as XML.
     *
     * @param syntax {@code cii}, {@code ubl}, or {@code null} for CII
     */
    static byte[] xml(Invoice invoice, String syntax) {
        return xml(invoice, syntax, null);
    }

    /**
     * Writes an invoice as XML in a profile.
     *
     * @param syntax {@code cii}, {@code ubl}, or {@code null} for CII
     * @param profile the profile of the CII XML, or {@code null} for the one the invoice names
     */
    static byte[] xml(Invoice invoice, String syntax, Profile profile) {
        String name = syntax == null ? "cii" : syntax.toLowerCase(Locale.ROOT);
        if (profile != null && !name.equals("cii")) {
            throw new UsageException("A profile can be chosen for CII only; UBL has no profiles.");
        }
        switch (name) {
            case "cii":
                return CiiWriter.create().profile(profile).toBytes(invoice);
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
        Profile profile = findProfile(name);
        if (profile == null) {
            throw new UsageException("Unknown profile '" + name
                    + "': use minimum, basic-wl, basic, en16931, extended or xrechnung.");
        }
        return HybridProfile.of(profile);
    }

    /** Finds a profile by a name such as {@code basic-wl}, {@code BASIC WL} or {@code basicwl}. */
    private static Profile findProfile(String name) {
        String wanted = name.trim().replace("-", "").replace("_", "").replace(" ", "").toUpperCase(Locale.ROOT);
        for (Profile profile : Profile.values()) {
            if (profile.name().replace("_", "").equals(wanted)) {
                return profile;
            }
        }
        return null;
    }

    /**
     * Draws the visible invoice as a PDF/A-3 file.
     *
     * @param language {@code de}, {@code en} or {@code fr}, or {@code null} for the language that fits the
     *        country of the seller
     * @param logo a PNG or JPEG image for the letterhead, or {@code null}
     */
    static byte[] render(Invoice invoice, String language, byte[] logo) {
        InvoiceRenderer renderer = InvoiceRenderer.create();
        if (language != null) {
            String name = language.trim().toLowerCase(Locale.ROOT);
            Locale locale = name.equals("de") ? Locale.GERMANY
                    : name.equals("en") ? Locale.UK
                    : name.equals("fr") ? Locale.FRANCE
                    : null;
            if (locale == null) {
                throw new UsageException("Unknown language '" + language + "': use de, en or fr.");
            }
            renderer = renderer.locale(locale);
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
            // A hybrid invoice has to be PDF/A-3, whatever part the file claims.
            check(PdfAValidator.create().requirePart(3).validate(result));
        }
        return result;
    }

    /**
     * Checks a PDF against PDF/A.
     *
     * @throws RulesBrokenException if it is not valid
     */
    static PdfAReport verifyPdf(byte[] pdf) {
        return check(PdfAValidator.create().validate(pdf));
    }

    private static PdfAReport check(PdfAReport report) {
        if (!report.isCompliant()) {
            throw new RulesBrokenException(report.flavour(), report.failures());
        }
        return report;
    }
}
