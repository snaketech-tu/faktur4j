package eu.snaketech.faktur4j.pdf.samples;

import java.awt.color.ColorSpace;
import java.awt.color.ICC_Profile;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.Collections;
import org.apache.pdfbox.Loader;
import org.apache.pdfbox.cos.COSName;
import org.apache.pdfbox.pdfwriter.compress.CompressParameters;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDDocumentInformation;
import org.apache.pdfbox.pdmodel.PDDocumentNameDictionary;
import org.apache.pdfbox.pdmodel.PDEmbeddedFilesNameTreeNode;
import org.apache.pdfbox.pdmodel.PDPage;
import org.apache.pdfbox.pdmodel.PDPageContentStream;
import org.apache.pdfbox.pdmodel.common.PDMetadata;
import org.apache.pdfbox.pdmodel.common.PDRectangle;
import org.apache.pdfbox.pdmodel.common.filespecification.PDComplexFileSpecification;
import org.apache.pdfbox.pdmodel.common.filespecification.PDEmbeddedFile;
import org.apache.pdfbox.pdmodel.encryption.AccessPermission;
import org.apache.pdfbox.pdmodel.encryption.StandardProtectionPolicy;
import org.apache.pdfbox.pdmodel.font.PDFont;
import org.apache.pdfbox.pdmodel.font.PDType0Font;
import org.apache.pdfbox.pdmodel.graphics.color.PDOutputIntent;
import org.apache.pdfbox.pdmodel.interactive.digitalsignature.PDSignature;
import org.apache.pdfbox.pdmodel.interactive.form.PDAcroForm;
import org.apache.pdfbox.pdmodel.interactive.form.PDSignatureField;

/** Small PDF files for tests: valid PDF/A of each part, and files that are not PDF/A. */
public final class SamplePdfs {

    private SamplePdfs() {
    }

    /**
     * Builds a one-page PDF/A file.
     *
     * @param part the PDF/A part: 1, 2 or 3
     * @return the PDF, valid PDF/A of that part with conformance level B
     */
    public static byte[] pdfA(int part) {
        return build(xmp(String.valueOf(part), true), part == 1, null);
    }

    /**
     * Builds a PDF/A-3 file whose metadata writes the PDF/A identification as elements, not as
     * attributes.
     *
     * @return the PDF
     */
    public static byte[] pdfAWithElementMetadata() {
        return build(xmp("3", false), false, null);
    }

    /**
     * Builds a PDF that claims to be PDF/A-4.
     *
     * @return the PDF
     */
    public static byte[] pdfA4() {
        return build(xmp("4", true), false, null);
    }

    /**
     * Builds a PDF/A-2 file with an attachment as PDF/A-2 has it: the attachment is itself PDF/A,
     * and its file specification has no relationship ({@code /AFRelationship}), is not listed as an
     * associated file of the document and its embedded file has no MIME type.
     *
     * @param name the file name of the attachment
     * @return the PDF, valid PDF/A-2b
     */
    public static byte[] pdfA2WithAttachment(String name) {
        try (PDDocument document = Loader.loadPDF(pdfA(2))) {
            PDEmbeddedFile embedded = new PDEmbeddedFile(document, new ByteArrayInputStream(pdfA(1)));
            PDComplexFileSpecification file = new PDComplexFileSpecification();
            file.setFile(name);
            file.setFileUnicode(name);
            file.setEmbeddedFile(embedded);
            file.setEmbeddedFileUnicode(embedded);
            PDEmbeddedFilesNameTreeNode tree = new PDEmbeddedFilesNameTreeNode();
            tree.setNames(Collections.singletonMap(name, file));
            PDDocumentNameDictionary names = new PDDocumentNameDictionary(document.getDocumentCatalog());
            names.setEmbeddedFiles(tree);
            document.getDocumentCatalog().setNames(names);
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            document.save(out);
            return out.toByteArray();
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    /**
     * Builds an ordinary PDF without metadata.
     *
     * @return the PDF
     */
    public static byte[] plain() {
        return build(null, false, null);
    }

    /**
     * Builds a PDF whose metadata does not claim PDF/A.
     *
     * @return the PDF
     */
    public static byte[] withMetadataButNotPdfA() {
        return build(xmp(null, true), false, null);
    }

    /**
     * Builds a PDF/A-looking file with the given metadata.
     *
     * @param xmp the XMP packet
     * @return the PDF
     */
    public static byte[] withMetadata(String xmp) {
        return build(xmp, false, null);
    }

    /**
     * Builds an encrypted PDF.
     *
     * @param userPassword the password needed to open the file; empty for a file that opens without
     * @return the PDF
     */
    public static byte[] encrypted(String userPassword) {
        return build(xmp("2", true), false, userPassword);
    }

    /**
     * Builds a PDF/A-looking file with a signature field that holds a signature. The signature is
     * not a real one, but the file has everything by which a signed PDF is recognised.
     *
     * @return the PDF
     */
    public static byte[] signed() {
        try (PDDocument document = Loader.loadPDF(pdfA(2))) {
            PDAcroForm form = new PDAcroForm(document);
            document.getDocumentCatalog().setAcroForm(form);
            PDSignatureField field = new PDSignatureField(form);
            PDSignature signature = new PDSignature();
            signature.setFilter(PDSignature.FILTER_ADOBE_PPKLITE);
            signature.setSubFilter(PDSignature.SUBFILTER_ADBE_PKCS7_DETACHED);
            field.getCOSObject().setItem(COSName.V, signature);
            form.getFields().add(field);
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            document.save(out);
            return out.toByteArray();
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    private static byte[] build(String xmp, boolean pdf14, String userPassword) {
        try (PDDocument document = new PDDocument()) {
            PDPage page = new PDPage(PDRectangle.A4);
            document.addPage(page);
            PDFont font;
            try (InputStream ttf = PDDocument.class.getResourceAsStream(
                    "/org/apache/pdfbox/resources/ttf/LiberationSans-Regular.ttf")) {
                font = PDType0Font.load(document, ttf);
            }
            try (PDPageContentStream content = new PDPageContentStream(document, page)) {
                content.beginText();
                content.setFont(font, 12);
                content.newLineAtOffset(72, 760);
                content.showText("Invoice 2026-0042");
                content.endText();
            }
            PDDocumentInformation information = new PDDocumentInformation();
            information.setTitle("Invoice 2026-0042");
            document.setDocumentInformation(information);

            byte[] srgb = ICC_Profile.getInstance(ColorSpace.CS_sRGB).getData();
            PDOutputIntent intent = new PDOutputIntent(document, new ByteArrayInputStream(srgb));
            intent.setInfo("sRGB IEC61966-2.1");
            intent.setOutputCondition("sRGB IEC61966-2.1");
            intent.setOutputConditionIdentifier("sRGB IEC61966-2.1");
            intent.setRegistryName("http://www.color.org");
            document.getDocumentCatalog().addOutputIntent(intent);

            if (xmp != null) {
                PDMetadata metadata = new PDMetadata(document);
                metadata.importXMPMetadata(xmp.getBytes(StandardCharsets.UTF_8));
                document.getDocumentCatalog().setMetadata(metadata);
            }
            if (userPassword != null) {
                document.protect(new StandardProtectionPolicy("owner", userPassword, new AccessPermission()));
            }
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            if (pdf14) {
                // PDF/A-1 is PDF 1.4, which has no object streams.
                document.setVersion(1.4f);
                document.save(out, CompressParameters.NO_COMPRESSION);
            } else {
                document.save(out);
            }
            return out.toByteArray();
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    private static String xmp(String part, boolean attributes) {
        String identification = "";
        if (part != null && attributes) {
            identification = "<rdf:Description rdf:about=\"\" xmlns:pdfaid=\"http://www.aiim.org/pdfa/ns/id/\""
                    + " pdfaid:part=\"" + part + "\" pdfaid:conformance=\"B\"/>\n";
        } else if (part != null) {
            identification = "<rdf:Description rdf:about=\"\" xmlns:pdfaid=\"http://www.aiim.org/pdfa/ns/id/\">"
                    + "<pdfaid:part>" + part + "</pdfaid:part><pdfaid:conformance>B</pdfaid:conformance>"
                    + "</rdf:Description>\n";
        }
        return "<?xpacket begin=\"\uFEFF\" id=\"W5M0MpCehiHzreSzNTczkc9d\"?>\n"
                + "<x:xmpmeta xmlns:x=\"adobe:ns:meta/\">\n"
                + "<rdf:RDF xmlns:rdf=\"http://www.w3.org/1999/02/22-rdf-syntax-ns#\">\n"
                + "<rdf:Description rdf:about=\"\" xmlns:dc=\"http://purl.org/dc/elements/1.1/\">"
                + "<dc:title><rdf:Alt><rdf:li xml:lang=\"x-default\">Invoice 2026-0042</rdf:li></rdf:Alt></dc:title>"
                + "</rdf:Description>\n"
                + identification
                + "</rdf:RDF>\n</x:xmpmeta>\n<?xpacket end=\"w\"?>";
    }
}
