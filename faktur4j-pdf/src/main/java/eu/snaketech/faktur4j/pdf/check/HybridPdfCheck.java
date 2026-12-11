package eu.snaketech.faktur4j.pdf.check;

import eu.snaketech.faktur4j.core.io.InvoiceFormatException;
import eu.snaketech.faktur4j.core.io.XmlElement;
import eu.snaketech.faktur4j.core.io.XmlIo;
import eu.snaketech.faktur4j.core.model.Invoice;
import eu.snaketech.faktur4j.core.model.Syntax;
import eu.snaketech.faktur4j.core.rules.BusinessRules;
import eu.snaketech.faktur4j.core.rules.Issue;
import eu.snaketech.faktur4j.core.rules.Severity;
import eu.snaketech.faktur4j.core.rules.ValidationResult;
import eu.snaketech.faktur4j.pdf.HybridProfile;
import java.io.ByteArrayInputStream;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.function.Function;

/**
 * Checks a hybrid invoice (ZUGFeRD or Factur-X) as a whole: the way the XML is embedded, the
 * business rules of the XML, and whether the visible PDF shows the same invoice as the XML.
 *
 * <pre>{@code
 * HybridPdfCheck check = HybridPdfCheck.create(CiiReader.create()::read);   // faktur4j-cii
 * HybridPdfReport report = check.check(HybridPdfInspector.create().inspect(pdf));
 * if (!report.isValid()) {
 *     report.issues().forEach(System.out::println);
 * }
 * }</pre>
 *
 * <p>The check does not test the PDF against PDF/A; use {@code faktur4j-verapdf} for that. It
 * relies only on the facts it is given, so it runs wherever those can be collected, including in
 * the browser.
 *
 * <p>The rules about the embedding:
 * <table>
 * <caption>Rules about the embedding</caption>
 * <tr><th>Rule</th><th>Checks</th><th>Severity</th></tr>
 * <tr><td>HYB-01</td><td>an embedded file is named factur-x.xml, xrechnung.xml or zugferd-invoice.xml</td>
 *     <td>error</td></tr>
 * <tr><td>HYB-02</td><td>that file has content and is a Cross Industry Invoice that can be read</td>
 *     <td>error</td></tr>
 * <tr><td>HYB-03</td><td>the PDF has readable XMP metadata</td><td>error</td></tr>
 * <tr><td>HYB-04</td><td>the metadata declares PDF/A-3</td><td>error</td></tr>
 * <tr><td>HYB-05</td><td>the metadata has the Factur-X properties DocumentFileName, DocumentType,
 *     Version and ConformanceLevel</td><td>error</td></tr>
 * <tr><td>HYB-06</td><td>DocumentFileName is the name of the embedded file</td><td>error</td></tr>
 * <tr><td>HYB-07</td><td>DocumentType is INVOICE</td><td>error</td></tr>
 * <tr><td>HYB-08</td><td>ConformanceLevel is the profile that the XML names; an XRechnung may be
 *     declared as EN 16931, as {@code HybridPdfWriter} allows</td><td>error</td></tr>
 * <tr><td>HYB-09</td><td>the file has a relationship ({@code AFRelationship}), and it is Data, Source or
 *     Alternative</td><td>error</td></tr>
 * <tr><td>HYB-10</td><td>the relationship is the one the profile asks for: Data for MINIMUM and BASIC WL,
 *     Alternative for the others (France also allows Data and Source there)</td><td>warning</td></tr>
 * <tr><td>HYB-11</td><td>the file has a MIME type, and it is text/xml, as Factur-X 1.09 asks</td>
 *     <td>warning</td></tr>
 * <tr><td>HYB-12</td><td>the file has the name of its profile: xrechnung.xml for XRECHNUNG, factur-x.xml
 *     for the others and for an XRechnung declared as EN 16931</td><td>warning</td></tr>
 * <tr><td>HYB-13</td><td>the relationship and the MIME type of the file could be seen, so that HYB-09 to HYB-11
 *     were checked; where they cannot be seen, as in the browser checker, the check says so instead of
 *     passing them</td><td>warning</td></tr>
 * </table>
 *
 * <p>The visible content is compared by {@link VisibleContentCheck}.
 *
 * <p>Instances are immutable and thread-safe if the reader is.
 */
public final class HybridPdfCheck {

    /**
     * The rule that reports that the relationship and the MIME type of the embedded invoice could
     * not be seen, so that HYB-09 to HYB-11 were not checked; see
     * {@link HybridPdfFacts.EmbeddedFile#withUnknownProperties(String, byte[])}. A report with this
     * warning can be valid, but it is not complete.
     */
    public static final String PROPERTIES_NOT_CHECKED = "HYB-13";

    /** The names of embedded invoices, the current ones first; the same as HybridPdfReader looks for. */
    private static final List<String> INVOICE_NAMES = Arrays.asList(
            "factur-x.xml", "xrechnung.xml", "zugferd-invoice.xml");

    private static final String PDFA_ID = "http://www.aiim.org/pdfa/ns/id/";

    /** The namespaces of the Factur-X properties, and of the ZUGFeRD versions before it. */
    private static final Set<String> INVOICE_NAMESPACES = new HashSet<>(Arrays.asList(
            "urn:factur-x:pdfa:CrossIndustryDocument:invoice:1p0#",
            "urn:zugferd:pdfa:CrossIndustryDocument:invoice:2p0#",
            "urn:ferd:pdfa:CrossIndustryDocument:invoice:1p0#"));

    private static final List<String> PROPERTIES = Arrays.asList(
            "DocumentFileName", "DocumentType", "Version", "ConformanceLevel");

    private static final Set<String> RELATIONSHIPS = new HashSet<>(Arrays.asList("Data", "Source", "Alternative"));

    private final Function<XmlElement, Invoice> reader;

    private HybridPdfCheck(Function<XmlElement, Invoice> reader) {
        this.reader = reader;
    }

    /**
     * Creates a check.
     *
     * @param ciiReader reads a Cross Industry Invoice, for example {@code CiiReader.create()::read};
     *     it may throw {@link InvoiceFormatException}
     * @return the check
     * @throws NullPointerException if the reader is {@code null}
     */
    public static HybridPdfCheck create(Function<XmlElement, Invoice> ciiReader) {
        return new HybridPdfCheck(Objects.requireNonNull(ciiReader, "Reader must not be null"));
    }

    /**
     * Checks a hybrid invoice.
     *
     * @param facts what is known about the PDF
     * @return the report
     * @throws NullPointerException if the facts are {@code null}
     */
    public HybridPdfReport check(HybridPdfFacts facts) {
        Objects.requireNonNull(facts, "Facts must not be null");
        List<Issue> structure = new ArrayList<>();
        HybridPdfFacts.EmbeddedFile file = invoiceFile(facts.files());
        if (file == null) {
            structure.add(Issue.of("HYB-01", Severity.ERROR, "PDF",
                    "The PDF has no embedded invoice: no embedded file is named factur-x.xml, xrechnung.xml "
                            + "or zugferd-invoice.xml" + names(facts.files()) + "."));
            metadata(facts, null, null, structure);
            return new HybridPdfReport(null, null, null, ValidationResult.of(structure), null, null);
        }
        XmlElement root = null;
        if (file.content() == null || file.content().length == 0) {
            structure.add(Issue.of("HYB-02", Severity.ERROR, file.name(), "The embedded invoice file is empty."));
        } else {
            try {
                root = XmlIo.parse(new ByteArrayInputStream(file.content()));
                if (!"CrossIndustryInvoice".equals(root.localName())) {
                    structure.add(Issue.of("HYB-02", Severity.ERROR, file.name(),
                            "ZUGFeRD and Factur-X embed a Cross Industry Invoice, but the root element of the "
                                    + "embedded file is " + root.localName() + "."));
                    root = null;
                }
            } catch (InvoiceFormatException e) {
                structure.add(Issue.of("HYB-02", Severity.ERROR, file.name(), e.getMessage()));
            }
        }
        HybridProfile profile = root == null ? null : HybridProfile.forSpecification(
                root.textAt("ExchangedDocumentContext", "GuidelineSpecifiedDocumentContextParameter", "ID"));
        String level = metadata(facts, file, profile, structure);
        // An XRechnung also conforms to EN 16931, and HybridPdfWriter lets it be embedded as that.
        HybridProfile declared = profile == HybridProfile.XRECHNUNG && level != null
                && sameLevel(level, HybridProfile.EN16931) ? HybridProfile.EN16931 : profile;
        if (declared != null && !declared.fileName().equalsIgnoreCase(file.name().trim())) {
            structure.add(Issue.of("HYB-12", Severity.WARNING, file.name(),
                    "The embedded invoice is named " + file.name() + "; for the profile "
                            + declared.conformanceLevel() + " ZUGFeRD and Factur-X name it " + declared.fileName()
                            + "."));
        }
        if (file.propertiesKnown()) {
            relationship(file, profile, structure);
            mimeType(file, structure);
        } else {
            structure.add(Issue.of("HYB-13", Severity.WARNING, file.name(),
                    "The relationship (AFRelationship) and the MIME type of the embedded invoice cannot be seen "
                            + "here, so HYB-09, HYB-10 and HYB-11 were not checked."));
        }
        Invoice invoice = null;
        if (root != null) {
            try {
                invoice = reader.apply(root);
            } catch (InvoiceFormatException e) {
                structure.add(Issue.of("HYB-02", Severity.ERROR, file.name(),
                        "The embedded invoice cannot be read: " + e.getMessage()));
            }
        }
        if (invoice == null) {
            return new HybridPdfReport(file.name(), profile, null, ValidationResult.of(structure), null, null);
        }
        return new HybridPdfReport(file.name(), profile, invoice, ValidationResult.of(structure),
                BusinessRules.matching(invoice).check(invoice, syntax(root)),
                VisibleContentCheck.create().check(invoice, facts.visibleText()));
    }

    /** The syntax of the embedded XML, told by its root element: Factur-X and ZUGFeRD embed CII. */
    private static Syntax syntax(XmlElement root) {
        if ("CrossIndustryInvoice".equals(root.localName())) {
            return Syntax.CII;
        }
        return "Invoice".equals(root.localName()) || "CreditNote".equals(root.localName()) ? Syntax.UBL : null;
    }

    private static HybridPdfFacts.EmbeddedFile invoiceFile(List<HybridPdfFacts.EmbeddedFile> files) {
        HybridPdfFacts.EmbeddedFile best = null;
        int bestRank = Integer.MAX_VALUE;
        for (HybridPdfFacts.EmbeddedFile file : files) {
            int rank = INVOICE_NAMES.indexOf(file.name().trim().toLowerCase(Locale.ROOT));
            if (rank >= 0 && rank < bestRank) {
                best = file;
                bestRank = rank;
            }
        }
        return best;
    }

    private static String names(List<HybridPdfFacts.EmbeddedFile> files) {
        if (files.isEmpty()) {
            return " (it has no embedded files)";
        }
        StringBuilder out = new StringBuilder(" (its embedded files: ");
        for (int i = 0; i < files.size(); i++) {
            out.append(i == 0 ? "" : ", ").append(files.get(i).name());
        }
        return out.append(')').toString();
    }

    /** Checks the XMP metadata and returns the conformance level it gives, or null. */
    private static String metadata(HybridPdfFacts facts, HybridPdfFacts.EmbeddedFile file, HybridProfile profile,
            List<Issue> issues) {
        if (facts.xmp() == null) {
            issues.add(Issue.of("HYB-03", Severity.ERROR, "XMP",
                    "The PDF has no XMP metadata, so it is neither PDF/A nor a ZUGFeRD or Factur-X invoice."));
            return null;
        }
        XmlElement xmp;
        try {
            xmp = XmlIo.parse(new ByteArrayInputStream(facts.xmp()));
        } catch (InvoiceFormatException e) {
            issues.add(Issue.of("HYB-03", Severity.ERROR, "XMP", "The XMP metadata cannot be read: " + e.getMessage()));
            return null;
        }
        Map<String, String> found = new LinkedHashMap<>();
        collect(xmp, found);
        String part = found.get("part");
        if (part == null) {
            issues.add(Issue.of("HYB-04", Severity.ERROR, "XMP/pdfaid:part",
                    "The PDF does not declare PDF/A; ZUGFeRD and Factur-X need PDF/A-3."));
        } else if (!"3".equals(part)) {
            issues.add(Issue.of("HYB-04", Severity.ERROR, "XMP/pdfaid:part",
                    "The PDF declares PDF/A-" + part + "; ZUGFeRD and Factur-X need PDF/A-3."));
        }
        List<String> missing = new ArrayList<>();
        for (String property : PROPERTIES) {
            if (found.get(property) == null) {
                missing.add(property);
            }
        }
        if (!missing.isEmpty()) {
            issues.add(Issue.of("HYB-05", Severity.ERROR, "XMP",
                    "The XMP metadata lacks the Factur-X properties " + String.join(", ", missing) + "."));
        }
        String fileName = found.get("DocumentFileName");
        if (file != null && fileName != null && !fileName.equals(file.name())) {
            issues.add(Issue.of("HYB-06", Severity.ERROR, "XMP/fx:DocumentFileName",
                    "The XMP metadata names the invoice file " + fileName + ", but the embedded file is "
                            + file.name() + "."));
        }
        String type = found.get("DocumentType");
        if (type != null && !"INVOICE".equals(type)) {
            issues.add(Issue.of("HYB-07", Severity.ERROR, "XMP/fx:DocumentType",
                    "The XMP metadata gives the document type " + type + " instead of INVOICE."));
        }
        String level = found.get("ConformanceLevel");
        if (profile != null && level != null && !sameLevel(level, profile)
                && !(profile == HybridProfile.XRECHNUNG && sameLevel(level, HybridProfile.EN16931))) {
            issues.add(Issue.of("HYB-08", Severity.ERROR, "XMP/fx:ConformanceLevel",
                    "The XMP metadata gives the profile " + level + ", but the embedded invoice is "
                            + profile.conformanceLevel() + "."));
        }
        return level;
    }

    /** ZUGFeRD 2.0 wrote some levels differently, such as BASIC-WL or EN16931. */
    private static boolean sameLevel(String level, HybridProfile profile) {
        return squeeze(level).equals(squeeze(profile.conformanceLevel()));
    }

    private static String squeeze(String text) {
        StringBuilder out = new StringBuilder();
        for (int i = 0; i < text.length(); i++) {
            char c = text.charAt(i);
            if (Character.isLetterOrDigit(c)) {
                out.append(Character.toUpperCase(c));
            }
        }
        return out.toString();
    }

    /** Collects the PDF/A part and the Factur-X properties, written as elements or as attributes. */
    private static void collect(XmlElement element, Map<String, String> found) {
        String name = element.localName();
        String text = element.text();
        if (text != null) {
            if ("part".equals(name) && PDFA_ID.equals(element.namespace())) {
                found.putIfAbsent("part", text.trim());
            } else if (PROPERTIES.contains(name) && INVOICE_NAMESPACES.contains(element.namespace())) {
                found.putIfAbsent(name, text.trim());
            }
        }
        if ("Description".equals(name)) {
            putIfPresent(found, "part", element.attributeIn(PDFA_ID, "part"));
            for (String namespace : INVOICE_NAMESPACES) {
                for (String property : PROPERTIES) {
                    putIfPresent(found, property, element.attributeIn(namespace, property));
                }
            }
        }
        for (XmlElement child : element.children()) {
            collect(child, found);
        }
    }

    private static void putIfPresent(Map<String, String> found, String key, String value) {
        if (value != null) {
            found.putIfAbsent(key, value.trim());
        }
    }

    private static void relationship(HybridPdfFacts.EmbeddedFile file, HybridProfile profile, List<Issue> issues) {
        String relationship = file.relationship();
        if (relationship == null) {
            issues.add(Issue.of("HYB-09", Severity.ERROR, file.name() + "/AFRelationship",
                    "The embedded invoice has no relationship (AFRelationship); ZUGFeRD and Factur-X ask for Data, "
                            + "Source or Alternative."));
        } else if (!RELATIONSHIPS.contains(relationship)) {
            issues.add(Issue.of("HYB-09", Severity.ERROR, file.name() + "/AFRelationship",
                    "The embedded invoice has the relationship " + relationship + "; ZUGFeRD and Factur-X "
                            + "allow Data, Source and Alternative."));
        } else if (profile != null && !relationship.equals(profile.relationship())) {
            issues.add(Issue.of("HYB-10", Severity.WARNING, file.name() + "/AFRelationship",
                    "The embedded invoice has the relationship " + relationship + "; the profile "
                            + profile.conformanceLevel() + " asks for " + profile.relationship()
                            + (profile.relationship().equals("Alternative")
                                    ? ", the only value allowed in Germany (France also allows Data and Source)."
                                    : ".")));
        }
    }

    private static void mimeType(HybridPdfFacts.EmbeddedFile file, List<Issue> issues) {
        if (file.mimeType() == null) {
            issues.add(Issue.of("HYB-11", Severity.WARNING, file.name(),
                    "The embedded invoice has no MIME type; ZUGFeRD and Factur-X ask for text/xml."));
        } else if (!"text/xml".equalsIgnoreCase(file.mimeType())) {
            issues.add(Issue.of("HYB-11", Severity.WARNING, file.name(),
                    "The embedded invoice has the MIME type " + file.mimeType() + "; ZUGFeRD and Factur-X ask "
                            + "for text/xml."));
        }
    }
}
