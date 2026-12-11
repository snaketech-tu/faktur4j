package eu.snaketech.faktur4j.web;

import eu.snaketech.faktur4j.cii.CiiReader;
import eu.snaketech.faktur4j.pdf.check.HybridPdfCheck;
import eu.snaketech.faktur4j.pdf.check.HybridPdfFacts;
import eu.snaketech.faktur4j.pdf.check.HybridPdfReport;
import java.util.Base64;
import org.teavm.jso.JSExport;

/**
 * The entry point of the browser checker, compiled to JavaScript by TeaVM.
 *
 * <p>The page reads the PDF with pdf.js and hands its facts to {@link #check}, which runs the same
 * {@link HybridPdfCheck} as the library and the command line tool. Everything happens in the
 * browser; nothing is sent anywhere.
 *
 * <p>pdf.js does not show the relationship ({@code AFRelationship}) and the MIME type of an
 * embedded file, so the files are described with
 * {@link HybridPdfFacts.EmbeddedFile#withUnknownProperties(String, byte[])}: the report then has the
 * warning {@link HybridPdfCheck#PROPERTIES_NOT_CHECKED} instead of passing those rules.
 */
public final class BrowserChecker {

    private static final HybridPdfCheck CHECK = HybridPdfCheck.create(root -> CiiReader.create().read(root));

    private BrowserChecker() {
    }

    /**
     * Does nothing; TeaVM needs a main method.
     *
     * @param args not used
     */
    public static void main(String[] args) {
        // The page calls check().
    }

    /**
     * Checks a hybrid invoice.
     *
     * <p>The embedded files come as two arrays of the same length, so that no character of a file
     * name can be taken for a separator: TeaVM copies JavaScript arrays of strings into them.
     *
     * @param names the names of the embedded files
     * @param contents the content of each file in Base64, at the same position as its name; an
     *     empty string if the page did not read it
     * @param xmp the XMP metadata in Base64, or an empty string if the PDF has none
     * @param text the text of all pages
     * @return the report as JSON, see {@link ReportJson}; a failure if the arguments are missing,
     *     the arrays differ in length or a content is not Base64
     */
    @JSExport
    public static String check(String[] names, String[] contents, String xmp, String text) {
        try {
            if (names == null || contents == null || xmp == null || text == null) {
                throw new IllegalArgumentException("The page passed no files, metadata or text.");
            }
            if (names.length != contents.length) {
                throw new IllegalArgumentException("The page passed " + names.length + " file names but "
                        + contents.length + " contents.");
            }
            HybridPdfFacts.Builder facts = HybridPdfFacts.builder().visibleText(text);
            for (int i = 0; i < names.length; i++) {
                // The page sends the content of XML files only; for the others it is unknown.
                byte[] content = contents[i] == null || contents[i].isEmpty() ? null
                        : Base64.getDecoder().decode(contents[i]);
                facts.file(HybridPdfFacts.EmbeddedFile.withUnknownProperties(
                        names[i] == null ? "" : names[i], content));
            }
            if (!xmp.isEmpty()) {
                facts.xmp(Base64.getDecoder().decode(xmp));
            }
            HybridPdfReport report = CHECK.check(facts.build());
            return ReportJson.toJson(report);
        } catch (RuntimeException e) {
            return ReportJson.failure(e);
        }
    }
}
