package eu.snaketech.faktur4j.pdf.check;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import eu.snaketech.faktur4j.cii.CiiReader;
import eu.snaketech.faktur4j.cii.CiiWriter;
import eu.snaketech.faktur4j.core.io.InvoiceFormatException;
import eu.snaketech.faktur4j.core.model.Invoice;
import eu.snaketech.faktur4j.core.rules.Issue;
import eu.snaketech.faktur4j.core.samples.SampleInvoices;
import eu.snaketech.faktur4j.pdf.HybridPdfInspector;
import eu.snaketech.faktur4j.pdf.HybridPdfWriter;
import eu.snaketech.faktur4j.pdf.HybridProfile;
import eu.snaketech.faktur4j.pdf.render.InvoiceRenderer;
import eu.snaketech.faktur4j.pdf.samples.SamplePdfs;
import eu.snaketech.faktur4j.ubl.UblWriter;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import org.junit.jupiter.api.Test;

class HybridPdfCheckTest {

    private static final HybridPdfCheck CHECK = HybridPdfCheck.create(root -> CiiReader.create().read(root));
    private static final Invoice INVOICE = SampleInvoices.standard();
    private static final byte[] XML = CiiWriter.create().toBytes(INVOICE);

    private static List<String> rules(List<Issue> issues) {
        List<String> rules = new ArrayList<>();
        for (Issue issue : issues) {
            rules.add(issue.ruleId());
        }
        return rules;
    }

    private static String xmp(String fileName, String type, String level, String part) {
        return "<?xpacket begin=\"\" id=\"W5M0MpCehiHzreSzNTczkc9d\"?>"
                + "<x:xmpmeta xmlns:x=\"adobe:ns:meta/\"><rdf:RDF xmlns:rdf=\"http://www.w3.org/1999/02/22-rdf-syntax-ns#\">"
                + "<rdf:Description rdf:about=\"\" xmlns:pdfaid=\"http://www.aiim.org/pdfa/ns/id/\""
                + (part == null ? "" : " pdfaid:part=\"" + part + "\"") + " pdfaid:conformance=\"B\"/>"
                + "<rdf:Description rdf:about=\"\" xmlns:fx=\"urn:factur-x:pdfa:CrossIndustryDocument:invoice:1p0#\">"
                + (fileName == null ? "" : "<fx:DocumentFileName>" + fileName + "</fx:DocumentFileName>")
                + (type == null ? "" : "<fx:DocumentType>" + type + "</fx:DocumentType>")
                + "<fx:Version>1.0</fx:Version>"
                + (level == null ? "" : "<fx:ConformanceLevel>" + level + "</fx:ConformanceLevel>")
                + "</rdf:Description></rdf:RDF></x:xmpmeta><?xpacket end=\"w\"?>";
    }

    private static HybridPdfFacts.Builder facts(String name, byte[] xml, String xmp) {
        return HybridPdfFacts.builder()
                .file(HybridPdfFacts.EmbeddedFile.of("logo.png", new byte[] {1}, "Supplement", "image/png"))
                .file(HybridPdfFacts.EmbeddedFile.of(name, xml, "Alternative", "text/xml"))
                .xmp(xmp == null ? null : xmp.getBytes(StandardCharsets.UTF_8));
    }

    @Test
    void everySampleDrawnByFaktur4jPassesInEveryLanguage() {
        for (Map.Entry<String, Invoice> sample : SampleInvoices.valid().entrySet()) {
            for (Locale locale : new Locale[] {Locale.GERMANY, Locale.UK, Locale.FRANCE}) {
                byte[] drawn = InvoiceRenderer.create().locale(locale).render(sample.getValue());
                byte[] hybrid = HybridPdfWriter.create().embed(drawn, CiiWriter.create().toBytes(sample.getValue()));

                HybridPdfReport report = CHECK.check(HybridPdfInspector.create().inspect(hybrid));

                assertThat(report.issues()).as(sample.getKey() + " " + locale).isEmpty();
                assertThat(report.isValid()).isTrue();
                assertThat(report.fileName()).isEqualTo(report.profile().fileName());
                assertThat(report.invoice()).isEqualTo(sample.getValue());
            }
        }
    }

    @Test
    void aPdfThatShowsAnotherInvoiceIsNotValid() {
        byte[] hybrid = HybridPdfWriter.create().embed(SamplePdfs.pdfA(3), XML);

        HybridPdfReport report = CHECK.check(HybridPdfInspector.create().inspect(hybrid));

        assertThat(report.embedding().issues()).isEmpty();
        assertThat(report.businessRules().issues()).isEmpty();
        assertThat(rules(report.visibleContent().errors())).contains("VIS-01", "VIS-02", "VIS-03", "VIS-08");
        assertThat(report.isValid()).isFalse();
        assertThat(report.profile()).isEqualTo(HybridProfile.XRECHNUNG);
        assertThat(report.fileName()).isEqualTo("xrechnung.xml");
    }

    @Test
    void theInspectorReadsWhatTheWriterWrote() {
        HybridPdfFacts facts = HybridPdfInspector.create()
                .inspect(HybridPdfWriter.create().embed(SamplePdfs.pdfA(3), XML, HybridProfile.EN16931));

        assertThat(facts.files()).hasSize(1);
        HybridPdfFacts.EmbeddedFile file = facts.files().get(0);
        assertThat(file.name()).isEqualTo("factur-x.xml");
        assertThat(file.content()).isEqualTo(XML);
        assertThat(file.relationship()).isEqualTo("Alternative");
        assertThat(file.mimeType()).isEqualTo("text/xml");
        assertThat(new String(facts.xmp(), StandardCharsets.UTF_8)).contains("ConformanceLevel");
    }

    @Test
    void anXRechnungEmbeddedAsEn16931PassesTheCheck() {
        byte[] hybrid = HybridPdfWriter.create().embed(SamplePdfs.pdfA(3), XML, HybridProfile.EN16931);

        HybridPdfReport report = CHECK.check(HybridPdfInspector.create().inspect(hybrid));

        assertThat(report.embedding().issues()).isEmpty();
        assertThat(report.fileName()).isEqualTo("factur-x.xml");
        assertThat(report.profile()).isEqualTo(HybridProfile.XRECHNUNG);

        // Declared as EN 16931, the file has the name of that profile.
        HybridPdfReport named = CHECK.check(facts("xrechnung.xml", XML,
                xmp("xrechnung.xml", "INVOICE", "EN 16931", "3")).build());
        assertThat(rules(named.embedding().issues())).containsExactly("HYB-12");
        assertThat(named.embedding().issues().get(0).message()).isEqualTo("The embedded invoice is named "
                + "xrechnung.xml; for the profile EN 16931 ZUGFeRD and Factur-X name it factur-x.xml.");

        // Any other profile still contradicts an XRechnung.
        HybridPdfReport extended = CHECK.check(facts("factur-x.xml", XML,
                xmp("factur-x.xml", "INVOICE", "EXTENDED", "3")).build());
        assertThat(rules(extended.embedding().issues())).containsExactly("HYB-08", "HYB-12");
    }

    @Test
    void aPdfWithoutInvoiceIsReported() {
        HybridPdfReport report = CHECK.check(HybridPdfInspector.create().inspect(SamplePdfs.pdfA(3)));

        assertThat(rules(report.issues())).containsExactly("HYB-01", "HYB-05");
        assertThat(report.issues().get(0).message()).isEqualTo("The PDF has no embedded invoice: no embedded "
                + "file is named factur-x.xml, xrechnung.xml or zugferd-invoice.xml (it has no embedded files).");
        assertThat(report.invoice()).isNull();
        assertThat(report.fileName()).isNull();
        assertThat(report.isValid()).isFalse();
        assertThat(report.businessRules().issues()).isEmpty();
        assertThat(report.visibleContent().issues()).isEmpty();
    }

    @Test
    void theEmbeddedFilesAreNamedIfNoneIsAnInvoice() {
        HybridPdfReport report = CHECK.check(facts("invoice.xml", XML, xmp("invoice.xml", "INVOICE", "EN 16931", "3"))
                .build());
        assertThat(report.issues().get(0).message()).endsWith("(its embedded files: logo.png, invoice.xml).");
    }

    @Test
    void theMetadataMustDescribeTheInvoice() {
        HybridPdfReport good = CHECK.check(facts("xrechnung.xml", XML, xmp("xrechnung.xml", "INVOICE", "XRECHNUNG", "3"))
                .build());
        assertThat(good.embedding().issues()).isEmpty();
        assertThat(rules(good.visibleContent().issues())).contains("VIS-00");

        HybridPdfReport bad = CHECK.check(facts("xrechnung.xml", XML, xmp("zugferd-invoice.xml", "ORDER", "BASIC", "2"))
                .build());
        assertThat(rules(bad.embedding().issues())).containsExactly("HYB-04", "HYB-06", "HYB-07", "HYB-08");
        assertThat(bad.embedding().issues().get(3).message()).isEqualTo(
                "The XMP metadata gives the profile BASIC, but the embedded invoice is XRECHNUNG.");

        HybridPdfReport incomplete = CHECK.check(facts("xrechnung.xml", XML, xmp(null, null, null, null)).build());
        assertThat(rules(incomplete.embedding().issues())).containsExactly("HYB-04", "HYB-05");
        assertThat(incomplete.embedding().issues().get(1).message())
                .isEqualTo("The XMP metadata lacks the Factur-X properties DocumentFileName, DocumentType, "
                        + "ConformanceLevel.");

        HybridPdfReport missing = CHECK.check(facts("xrechnung.xml", XML, null).build());
        assertThat(rules(missing.embedding().issues())).containsExactly("HYB-03");

        HybridPdfReport broken = CHECK.check(facts("xrechnung.xml", XML, "<x:xmpmeta").build());
        assertThat(rules(broken.embedding().issues())).containsExactly("HYB-03");
    }

    @Test
    void propertiesWrittenAsAttributesAndOldSpellingsCount() {
        String xmp = "<x:xmpmeta xmlns:x=\"adobe:ns:meta/\"><rdf:RDF xmlns:rdf=\"http://www.w3.org/1999/02/22-rdf-syntax-ns#\">"
                + "<rdf:Description rdf:about=\"\" xmlns:pdfuaid=\"http://www.aiim.org/pdfua/ns/id/\" pdfuaid:part=\"1\""
                + " xmlns:pdfaid=\"http://www.aiim.org/pdfa/ns/id/\" pdfaid:part=\"3\" pdfaid:conformance=\"B\""
                + " xmlns:other=\"urn:other\" other:DocumentType=\"ORDER\""
                + " xmlns:zf=\"urn:zugferd:pdfa:CrossIndustryDocument:invoice:2p0#\" zf:DocumentFileName=\"zugferd-invoice.xml\""
                + " zf:DocumentType=\"INVOICE\" zf:Version=\"2p0\" zf:ConformanceLevel=\"x-rechnung\"/>"
                + "</rdf:RDF></x:xmpmeta>";
        HybridPdfReport report = CHECK.check(facts("ZUGFeRD-invoice.xml", XML, xmp).build());
        assertThat(rules(report.embedding().issues())).containsExactly("HYB-06", "HYB-12");
        assertThat(report.embedding().issues().get(1).message()).contains("ZUGFeRD-invoice.xml", "xrechnung.xml");
    }

    @Test
    void theRelationshipAndTypeOfTheFileAreChecked() {
        String xmp = xmp("xrechnung.xml", "INVOICE", "XRECHNUNG", "3");
        HybridPdfFacts wrong = HybridPdfFacts.builder()
                .file(HybridPdfFacts.EmbeddedFile.of("xrechnung.xml", XML, "Supplement", "application/xml"))
                .xmp(xmp.getBytes(StandardCharsets.UTF_8)).build();
        assertThat(rules(CHECK.check(wrong).embedding().issues())).containsExactly("HYB-09", "HYB-11");

        HybridPdfFacts data = HybridPdfFacts.builder()
                .file(HybridPdfFacts.EmbeddedFile.of("xrechnung.xml", XML, "Data", "text/xml"))
                .xmp(xmp.getBytes(StandardCharsets.UTF_8)).build();
        assertThat(rules(CHECK.check(data).embedding().issues())).containsExactly("HYB-10");
        assertThat(CHECK.check(data).embedding().isValid()).isTrue();

        assertThat(CHECK.check(data).embedding().issues().get(0).message()).isEqualTo("The embedded invoice has "
                + "the relationship Data; the profile XRECHNUNG asks for Alternative, the only value allowed in "
                + "Germany (France also allows Data and Source).");

        HybridPdfFacts alternative = HybridPdfFacts.builder()
                .file(HybridPdfFacts.EmbeddedFile.of("xrechnung.xml", XML, "Alternative", "text/xml"))
                .xmp(xmp.getBytes(StandardCharsets.UTF_8)).build();
        assertThat(CHECK.check(alternative).embedding().issues()).isEmpty();
        assertThat(alternative.files().get(0).propertiesKnown()).isTrue();
    }

    @Test
    void aMissingRelationshipOrTypeIsReported() {
        String xmp = xmp("xrechnung.xml", "INVOICE", "XRECHNUNG", "3");
        HybridPdfFacts missing = HybridPdfFacts.builder()
                .file(HybridPdfFacts.EmbeddedFile.of("xrechnung.xml", XML, null, null))
                .xmp(xmp.getBytes(StandardCharsets.UTF_8)).build();

        HybridPdfReport report = CHECK.check(missing);

        assertThat(rules(report.embedding().issues())).containsExactly("HYB-09", "HYB-11");
        assertThat(report.embedding().issues().get(0).message()).isEqualTo("The embedded invoice has no "
                + "relationship (AFRelationship); ZUGFeRD and Factur-X ask for Data, Source or Alternative.");
        assertThat(report.embedding().issues().get(0).path()).isEqualTo("xrechnung.xml/AFRelationship");
        assertThat(report.embedding().issues().get(1).message())
                .isEqualTo("The embedded invoice has no MIME type; ZUGFeRD and Factur-X ask for text/xml.");
        assertThat(report.isValid()).isFalse();
    }

    /** Where the relationship and the MIME type cannot be seen, the check says so instead of passing them. */
    @Test
    void relationshipAndTypeThatCannotBeSeenAreNotPassed() {
        String xmp = xmp("xrechnung.xml", "INVOICE", "XRECHNUNG", "3");
        HybridPdfFacts.EmbeddedFile unknown = HybridPdfFacts.EmbeddedFile.withUnknownProperties("xrechnung.xml", XML);
        HybridPdfFacts facts = HybridPdfFacts.builder().file(unknown).xmp(xmp.getBytes(StandardCharsets.UTF_8))
                .build();

        HybridPdfReport report = CHECK.check(facts);

        assertThat(unknown.propertiesKnown()).isFalse();
        assertThat(unknown.relationship()).isNull();
        assertThat(unknown.mimeType()).isNull();
        assertThat(unknown.content()).isEqualTo(XML);
        assertThat(rules(report.embedding().issues())).containsExactly(HybridPdfCheck.PROPERTIES_NOT_CHECKED);
        Issue issue = report.embedding().issues().get(0);
        assertThat(issue.ruleId()).isEqualTo("HYB-13");
        assertThat(issue.severity()).isEqualTo(eu.snaketech.faktur4j.core.rules.Severity.WARNING);
        assertThat(issue.path()).isEqualTo("xrechnung.xml");
        assertThat(issue.message()).isEqualTo("The relationship (AFRelationship) and the MIME type of the embedded "
                + "invoice cannot be seen here, so HYB-09, HYB-10 and HYB-11 were not checked.");
        assertThat(report.embedding().isValid()).isTrue();

        // Only the invoice file matters; another file whose properties are unknown is not reported.
        HybridPdfFacts other = HybridPdfFacts.builder()
                .file(HybridPdfFacts.EmbeddedFile.withUnknownProperties("logo.png", null))
                .file(HybridPdfFacts.EmbeddedFile.of("xrechnung.xml", XML, "Alternative", "text/xml"))
                .xmp(xmp.getBytes(StandardCharsets.UTF_8)).build();
        assertThat(CHECK.check(other).embedding().issues()).isEmpty();
    }

    @Test
    void anUnreadableInvoiceFileIsReported() {
        String xmp = xmp("xrechnung.xml", "INVOICE", "XRECHNUNG", "3");
        assertThat(CHECK.check(facts("xrechnung.xml", null, xmp).build()).embedding().issues().get(0).message())
                .isEqualTo("The embedded invoice file is empty.");
        assertThat(rules(CHECK.check(facts("xrechnung.xml", "<a".getBytes(StandardCharsets.UTF_8), xmp).build())
                .embedding().issues())).containsExactly("HYB-02");
        HybridPdfReport ubl = CHECK.check(facts("xrechnung.xml", UblWriter.create().toBytes(INVOICE), xmp).build());
        assertThat(ubl.embedding().issues().get(0).message())
                .isEqualTo("ZUGFeRD and Factur-X embed a Cross Industry Invoice, but the root element of the "
                        + "embedded file is Invoice.");
        assertThat(ubl.invoice()).isNull();

        HybridPdfCheck failing = HybridPdfCheck.create(root -> {
            throw new InvoiceFormatException("BT-1 is broken.");
        });
        HybridPdfReport unread = failing.check(facts("xrechnung.xml", XML, xmp).build());
        assertThat(unread.embedding().issues().get(0).message())
                .isEqualTo("The embedded invoice cannot be read: BT-1 is broken.");
        assertThat(unread.profile()).isEqualTo(HybridProfile.XRECHNUNG);
    }

    @Test
    void argumentsMustBeGiven() {
        assertThatThrownBy(() -> HybridPdfCheck.create(null)).isInstanceOf(NullPointerException.class);
        assertThatThrownBy(() -> CHECK.check(null)).isInstanceOf(NullPointerException.class);
        assertThatThrownBy(() -> HybridPdfFacts.builder().file(null)).isInstanceOf(NullPointerException.class);
        assertThatThrownBy(() -> HybridPdfFacts.builder().visibleText(null))
                .isInstanceOf(NullPointerException.class);
        assertThatThrownBy(() -> HybridPdfFacts.EmbeddedFile.of(null, null, null, null))
                .isInstanceOf(NullPointerException.class);
        assertThatThrownBy(() -> HybridPdfFacts.EmbeddedFile.withUnknownProperties(null, null))
                .isInstanceOf(NullPointerException.class);
    }

    @Test
    void theInspectorRefusesWhatIsNotAPdf() {
        assertThatThrownBy(() -> HybridPdfInspector.create().inspect(new byte[] {1, 2, 3}))
                .isInstanceOf(InvoiceFormatException.class);
    }
}
