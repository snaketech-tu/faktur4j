package eu.snaketech.faktur4j.pdf;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import eu.snaketech.faktur4j.cii.CiiReader;
import eu.snaketech.faktur4j.cii.CiiWriter;
import eu.snaketech.faktur4j.core.io.InvoiceFormatException;
import eu.snaketech.faktur4j.core.model.Invoice;
import eu.snaketech.faktur4j.core.model.ProcessControl;
import eu.snaketech.faktur4j.core.samples.SampleInvoices;
import eu.snaketech.faktur4j.pdf.samples.SamplePdfs;
import eu.snaketech.faktur4j.verapdf.PdfAReport;
import eu.snaketech.faktur4j.verapdf.PdfAValidator;
import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Calendar;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import org.apache.pdfbox.Loader;
import org.apache.pdfbox.cos.COSArray;
import org.apache.pdfbox.cos.COSName;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.common.filespecification.PDComplexFileSpecification;
import org.apache.pdfbox.pdmodel.common.filespecification.PDEmbeddedFile;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class HybridPdfTest {

    private static final Instant TIME = Instant.parse("2026-12-04T10:15:30Z");
    private static final Invoice INVOICE = SampleInvoices.valid().get("standard");
    private static final byte[] XML = CiiWriter.create().toBytes(INVOICE);

    private final HybridPdfWriter writer = HybridPdfWriter.create().modificationTime(TIME);
    private final HybridPdfReader reader = HybridPdfReader.create();

    @ParameterizedTest
    @ValueSource(ints = {1, 2, 3})
    void theSamplePdfsAreValidPdfA(int part) {
        PdfAReport report = PdfAValidator.create().validate(SamplePdfs.pdfA(part));

        assertThat(report.failures()).isEmpty();
        assertThat(report.flavour()).isEqualTo(part + "b");
    }

    @ParameterizedTest
    @ValueSource(ints = {1, 2, 3})
    void pdfAOfEveryPartBecomesValidPdfA3WithTheInvoice(int part) {
        byte[] hybrid = writer.embed(SamplePdfs.pdfA(part), XML);

        PdfAReport report = PdfAValidator.create().validate(hybrid);
        assertThat(report.failures()).isEmpty();
        assertThat(report.isCompliant()).isTrue();
        assertThat(report.flavour()).isEqualTo("3b");

        EmbeddedInvoice embedded = reader.extract(hybrid);
        assertThat(embedded.fileName()).isEqualTo("xrechnung.xml");
        assertThat(embedded.xml()).isEqualTo(XML);
        assertThat(CiiReader.create().read(embedded.xml())).isEqualTo(INVOICE);
    }

    @Test
    void manyThreadsEmbedAtOnce() throws Exception {
        // All calls share the XML factories of the metadata.
        byte[] pdf = SamplePdfs.pdfA(3);
        byte[] expected = writer.embed(pdf, XML);
        ExecutorService threads = Executors.newFixedThreadPool(8);
        try {
            List<Future<byte[]>> results = new ArrayList<>();
            for (int i = 0; i < 64; i++) {
                results.add(threads.submit(() -> writer.embed(pdf, XML)));
            }
            for (Future<byte[]> result : results) {
                assertThat(Arrays.equals(result.get(), expected)).isTrue();
            }
        } finally {
            threads.shutdownNow();
        }
    }

    @Test
    void anAttachmentOfPdfA2BecomesAnAssociatedFileOfPdfA3() throws Exception {
        byte[] input = SamplePdfs.pdfA2WithAttachment("delivery-note.pdf");
        assertThat(PdfAValidator.create().validate(input).failures()).isEmpty();

        byte[] hybrid = writer.embed(input, XML);

        PdfAReport report = PdfAValidator.create().validate(hybrid);
        assertThat(report.failures()).isEmpty();
        assertThat(report.flavour()).isEqualTo("3b");
        try (PDDocument document = Loader.loadPDF(hybrid)) {
            Map<String, PDComplexFileSpecification> files = EmbeddedFiles.all(document.getDocumentCatalog());
            assertThat(files).containsOnlyKeys("delivery-note.pdf", "xrechnung.xml");
            PDComplexFileSpecification note = files.get("delivery-note.pdf");
            assertThat(note.getCOSObject().getNameAsString("AFRelationship")).isEqualTo("Unspecified");
            assertThat(note.getEmbeddedFile().getSubtype()).isEqualTo("application/pdf");
            COSArray associated = document.getDocumentCatalog().getCOSObject().getCOSArray(COSName.getPDFName("AF"));
            assertThat(associated.size()).isEqualTo(2);
            assertThat(associated.getObject(0)).isSameAs(note.getCOSObject());
        }
        // Embedding again changes nothing about the attachment.
        try (PDDocument document = Loader.loadPDF(writer.embed(hybrid, XML))) {
            assertThat(document.getDocumentCatalog().getCOSObject().getCOSArray(COSName.getPDFName("AF")).size())
                    .isEqualTo(2);
        }
    }

    @Test
    void aMissingNameAndMimeTypeOfAnAttachmentAreFilledIn() throws Exception {
        byte[] input;
        try (PDDocument document = Loader.loadPDF(SamplePdfs.pdfA2WithAttachment("terms.txt"))) {
            PDComplexFileSpecification file = EmbeddedFiles.all(document.getDocumentCatalog()).get("terms.txt");
            file.getCOSObject().removeItem(COSName.UF);
            file.getCOSObject().removeItem(COSName.F);
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            document.save(out);
            input = out.toByteArray();
        }

        try (PDDocument document = Loader.loadPDF(writer.embed(input, XML))) {
            PDComplexFileSpecification file = EmbeddedFiles.all(document.getDocumentCatalog()).get("terms.txt");
            assertThat(file.getFile()).isEqualTo("terms.txt");
            assertThat(file.getFileUnicode()).isEqualTo("terms.txt");
            assertThat(file.getEmbeddedFile().getSubtype()).isEqualTo("application/octet-stream");
        }
        assertThat(HybridPdfWriter.mimeType("Data.XML")).isEqualTo("text/xml");
    }

    @Test
    void theXpacketHeaderLosesTheAttributesPdfAForbids() {
        String xmp = new String(metadata(SamplePdfs.pdfA(1)).toBytes(), StandardCharsets.UTF_8)
                .replace("id=\"W5M0MpCehiHzreSzNTczkc9d\"",
                        "id=\"W5M0MpCehiHzreSzNTczkc9d\" bytes=\"4096\" encoding='UTF-8'");
        assertThat(xmp).contains("bytes=");

        byte[] hybrid = writer.embed(SamplePdfs.withMetadata(xmp), XML);

        assertThat(new String(metadata(hybrid).toBytes(), StandardCharsets.UTF_8))
                .contains("id=\"W5M0MpCehiHzreSzNTczkc9d\"").doesNotContain("bytes=").doesNotContain("encoding=");
    }

    @Test
    void metadataWrittenAsElementsIsUnderstood() {
        byte[] hybrid = writer.embed(SamplePdfs.pdfAWithElementMetadata(), XML);

        assertThat(PdfAValidator.create().validate(hybrid).failures()).isEmpty();
        assertThat(metadata(hybrid).pdfaPart()).isEqualTo("3");
    }

    @Test
    void theMetadataDescribesTheInvoice() {
        XmpPacket metadata = metadata(writer.embed(SamplePdfs.pdfA(2), XML, HybridProfile.EN16931));

        assertThat(metadata.pdfaPart()).isEqualTo("3");
        assertThat(metadata.property(XmpPacket.PDFA_ID, "conformance")).isEqualTo("B");
        assertThat(metadata.property(XmpPacket.FACTUR_X, "DocumentType")).isEqualTo("INVOICE");
        assertThat(metadata.property(XmpPacket.FACTUR_X, "DocumentFileName")).isEqualTo("factur-x.xml");
        assertThat(metadata.property(XmpPacket.FACTUR_X, "Version")).isEqualTo("1.0");
        assertThat(metadata.property(XmpPacket.FACTUR_X, "ConformanceLevel")).isEqualTo("EN 16931");
    }

    @Test
    void theFileIsAttachedAsFacturXAsksForIt() throws Exception {
        byte[] xml = CiiWriter.create().toBytes(INVOICE.toBuilder()
                .processControl(ProcessControl.of(HybridProfile.BASIC_WL.specificationIdentifier())).build());
        byte[] hybrid = writer.embed(SamplePdfs.pdfA(3), xml, HybridProfile.BASIC_WL);

        try (PDDocument document = Loader.loadPDF(hybrid)) {
            Map<String, PDComplexFileSpecification> files = EmbeddedFiles.all(document.getDocumentCatalog());
            assertThat(files).containsOnlyKeys("factur-x.xml");
            PDComplexFileSpecification file = files.get("factur-x.xml");
            assertThat(file.getFile()).isEqualTo("factur-x.xml");
            assertThat(file.getFileUnicode()).isEqualTo("factur-x.xml");
            assertThat(file.getCOSObject().getNameAsString("AFRelationship")).isEqualTo("Data");
            PDEmbeddedFile embedded = file.getEmbeddedFile();
            assertThat(embedded.getSubtype()).isEqualTo("text/xml");
            assertThat(embedded.getSize()).isEqualTo(xml.length);
            Calendar modified = embedded.getModDate();
            assertThat(modified.toInstant()).isEqualTo(TIME);
            COSArray associated = document.getDocumentCatalog().getCOSObject().getCOSArray(COSName.getPDFName("AF"));
            assertThat(associated.size()).isEqualTo(1);
            assertThat(associated.getObject(0)).isSameAs(file.getCOSObject());
        }
    }

    @Test
    void anEmbeddedInvoiceIsReplacedAndOtherAttachmentsStay() throws Exception {
        byte[] withOther = attach(SamplePdfs.pdfA(3), "terms.txt");
        byte[] first = writer.embed(withOther, XML, HybridProfile.EN16931);
        byte[] changedXml = new String(XML, StandardCharsets.UTF_8).replace("2026-0042", "2026-0043")
                .getBytes(StandardCharsets.UTF_8);

        byte[] second = writer.embed(first, changedXml);

        try (PDDocument document = Loader.loadPDF(second)) {
            assertThat(EmbeddedFiles.all(document.getDocumentCatalog())).containsOnlyKeys("terms.txt", "xrechnung.xml");
            COSArray associated = document.getDocumentCatalog().getCOSObject().getCOSArray(COSName.getPDFName("AF"));
            assertThat(associated.size()).isEqualTo(2);
        }
        assertThat(reader.extract(second).xml()).isEqualTo(changedXml);
        XmpPacket metadata = metadata(second);
        assertThat(metadata.property(XmpPacket.FACTUR_X, "DocumentFileName")).isEqualTo("xrechnung.xml");
        assertThat(new String(metadata.toBytes(), StandardCharsets.UTF_8)).doesNotContain("EN 16931");
        assertThat(PdfAValidator.create().validate(second).failures()).isEmpty();
    }

    @Test
    void theSameInputGivesTheSameBytes() {
        byte[] pdf = SamplePdfs.pdfA(2);

        assertThat(writer.embed(pdf, XML)).isEqualTo(writer.embed(pdf, XML));
    }

    @Test
    void withoutAFixedTimeTheCurrentTimeIsUsed() throws Exception {
        Instant before = Instant.now().minusSeconds(2);

        byte[] hybrid = HybridPdfWriter.create().embed(SamplePdfs.pdfA(3), XML);

        try (PDDocument document = Loader.loadPDF(hybrid)) {
            PDEmbeddedFile embedded = EmbeddedFiles.all(document.getDocumentCatalog()).get("xrechnung.xml")
                    .getEmbeddedFile();
            assertThat(embedded.getModDate().toInstant()).isBetween(before, Instant.now().plusSeconds(2));
        }
    }

    @Test
    void anOrdinaryPdfIsRefusedWithAdvice() {
        assertThatThrownBy(() -> writer.embed(SamplePdfs.plain(), XML))
                .isInstanceOf(NotPdfAException.class)
                .hasMessage("The PDF is not PDF/A: it has no XMP metadata. "
                        + "Convert it to PDF/A first; only PDF/A can carry an invoice.");
        assertThatThrownBy(() -> writer.embed(SamplePdfs.withMetadataButNotPdfA(), XML))
                .isInstanceOf(NotPdfAException.class)
                .hasMessageContaining("does not claim a PDF/A part");
        assertThatThrownBy(() -> writer.embed(SamplePdfs.withMetadata("<broken"), XML))
                .isInstanceOf(NotPdfAException.class)
                .hasMessageContaining("its XMP metadata is unreadable");
        assertThatThrownBy(() -> writer.embed(SamplePdfs.withMetadata("<a/>"), XML))
                .isInstanceOf(NotPdfAException.class);
    }

    @Test
    void otherPdfAPartsAreRefused() {
        assertThatThrownBy(() -> writer.embed(SamplePdfs.pdfA4(), XML))
                .isInstanceOf(InvoiceFormatException.class)
                .isNotInstanceOf(NotPdfAException.class)
                .hasMessageContaining("PDF/A-4");
        String unknown = new String(metadata(SamplePdfs.pdfA(2)).toBytes(), StandardCharsets.UTF_8)
                .replace("pdfaid:part=\"2\"", "pdfaid:part=\"9\"");
        assertThatThrownBy(() -> writer.embed(SamplePdfs.withMetadata(unknown), XML))
                .isInstanceOf(NotPdfAException.class)
                .hasMessageContaining("unknown PDF/A part '9'");
    }

    @Test
    void encryptedAndBrokenFilesAreRefused() {
        assertThatThrownBy(() -> writer.embed(SamplePdfs.encrypted(""), XML))
                .isInstanceOf(InvoiceFormatException.class)
                .hasMessageContaining("The PDF is encrypted");
        assertThatThrownBy(() -> writer.embed(SamplePdfs.encrypted("secret"), XML))
                .isInstanceOf(InvoiceFormatException.class)
                .hasMessage("The PDF is protected by a password and cannot be opened.");
        assertThatThrownBy(() -> writer.embed("no pdf".getBytes(StandardCharsets.UTF_8), XML))
                .isInstanceOf(InvoiceFormatException.class)
                .hasMessageStartingWith("The file is not a readable PDF");
        assertThatThrownBy(() -> reader.find("no pdf".getBytes(StandardCharsets.UTF_8)))
                .isInstanceOf(InvoiceFormatException.class);
    }

    @Test
    void aSignedPdfIsRefusedBecauseEmbeddingWouldBreakTheSignature() {
        assertThatThrownBy(() -> writer.embed(SamplePdfs.signed(), XML))
                .isInstanceOf(InvoiceFormatException.class)
                .hasMessageStartingWith("The PDF is digitally signed.");
    }

    @Test
    void anInvoiceThatIsOnlyListedAsAssociatedFileIsFoundAndReplaced() throws Exception {
        byte[] hybrid = writer.embed(SamplePdfs.pdfA(3), XML, HybridProfile.EN16931);
        byte[] withoutTree;
        try (PDDocument document = Loader.loadPDF(hybrid)) {
            document.getDocumentCatalog().getNames().setEmbeddedFiles(null);
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            document.save(out);
            withoutTree = out.toByteArray();
        }

        assertThat(reader.extract(withoutTree).xml()).isEqualTo(XML);

        byte[] again = writer.embed(withoutTree, XML);
        try (PDDocument document = Loader.loadPDF(again)) {
            assertThat(EmbeddedFiles.all(document.getDocumentCatalog())).containsOnlyKeys("xrechnung.xml");
            assertThat(document.getDocumentCatalog().getCOSObject().getCOSArray(COSName.getPDFName("AF")).size())
                    .isEqualTo(1);
        }
    }

    @Test
    void refusesAProfileThatContradictsTheInvoice() {
        assertThatThrownBy(() -> writer.embed(SamplePdfs.pdfA(3), XML, HybridProfile.BASIC))
                .isInstanceOf(InvoiceFormatException.class)
                .hasMessageContaining("names the profile XRECHNUNG")
                .hasMessageContaining("BASIC was given");
    }

    @Test
    void takesTheGivenProfileWhenTheInvoiceNamesNone() throws Exception {
        byte[] xml = CiiWriter.create().toBytes(INVOICE.toBuilder()
                .processControl(ProcessControl.of("urn:example:cius")).build());
        byte[] hybrid = writer.embed(SamplePdfs.pdfA(3), xml, HybridProfile.EN16931);

        assertThat(reader.extract(hybrid).fileName()).isEqualTo("factur-x.xml");
    }

    @Test
    void argumentsAreChecked() {
        assertThatThrownBy(() -> writer.embed(SamplePdfs.pdfA(3), "<Invoice/>".getBytes(StandardCharsets.UTF_8),
                HybridProfile.EN16931))
                .isInstanceOf(InvoiceFormatException.class).hasMessageContaining("Cross Industry Invoice");
        assertThatThrownBy(() -> writer.embed(SamplePdfs.pdfA(3), "no xml".getBytes(StandardCharsets.UTF_8),
                HybridProfile.EN16931)).isInstanceOf(InvoiceFormatException.class);
        assertThatThrownBy(() -> writer.embed(null, XML, HybridProfile.BASIC))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> writer.embed(SamplePdfs.pdfA(3), XML, null))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> writer.embed(null, XML)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> writer.embed(SamplePdfs.pdfA(3), null)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> writer.embed(SamplePdfs.pdfA(3), null, HybridProfile.BASIC))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> writer.modificationTime(null)).isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void aPdfWithoutInvoiceHasNothingToExtract() throws Exception {
        assertThat(reader.find(SamplePdfs.pdfA(3))).isNull();
        assertThat(reader.find(attach(SamplePdfs.pdfA(3), "terms.txt"))).isNull();
        assertThatThrownBy(() -> reader.extract(SamplePdfs.plain()))
                .isInstanceOf(InvoiceFormatException.class)
                .hasMessageStartingWith("The PDF has no embedded invoice");
    }

    @Test
    void olderFileNamesAreFoundAndTheCurrentNameWins() throws Exception {
        byte[] old = attach(SamplePdfs.pdfA(3), "ZUGFeRD-invoice.xml");
        assertThat(reader.extract(old).fileName()).isEqualTo("zugferd-invoice.xml");
        assertThat(new String(reader.extract(old).xml(), StandardCharsets.UTF_8)).isEqualTo("ZUGFeRD-invoice.xml");

        byte[] both = attach(old, "factur-x.xml");
        assertThat(reader.extract(both).fileName()).isEqualTo("factur-x.xml");
    }

    /** Attaches a file whose content is its own name. */
    private static byte[] attach(byte[] pdf, String name) throws Exception {
        try (PDDocument document = Loader.loadPDF(pdf)) {
            Map<String, PDComplexFileSpecification> files = EmbeddedFiles.all(document.getDocumentCatalog());
            PDEmbeddedFile embedded = new PDEmbeddedFile(document,
                    new java.io.ByteArrayInputStream(name.getBytes(StandardCharsets.UTF_8)));
            embedded.setSubtype("text/plain");
            PDComplexFileSpecification file = new PDComplexFileSpecification();
            file.setFile(name);
            file.setFileUnicode(name);
            file.setEmbeddedFile(embedded);
            file.setEmbeddedFileUnicode(embedded);
            file.getCOSObject().setName("AFRelationship", "Unspecified");
            COSArray associated = document.getDocumentCatalog().getCOSObject().getCOSArray(COSName.getPDFName("AF"));
            if (associated == null) {
                associated = new COSArray();
                document.getDocumentCatalog().getCOSObject().setItem(COSName.getPDFName("AF"), associated);
            }
            associated.add(file);
            files.put(name, file);
            EmbeddedFiles.replace(document.getDocumentCatalog(), files);
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            document.save(out);
            return out.toByteArray();
        }
    }

    private static XmpPacket metadata(byte[] pdf) {
        try (PDDocument document = Loader.loadPDF(pdf)) {
            return XmpPacket.parse(document.getDocumentCatalog().getMetadata().toByteArray());
        } catch (java.io.IOException e) {
            throw new IllegalStateException(e);
        }
    }
}
