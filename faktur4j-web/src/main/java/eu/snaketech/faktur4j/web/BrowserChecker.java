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
     * @param files the embedded files: name and Base64 content, alternately, each followed by the
     *     character U+0000
     * @param xmp the XMP metadata in Base64, or an empty string if the PDF has none
     * @param text the text of all pages
     * @return the report as JSON, see {@link ReportJson}
     */
    @JSExport
    public static String check(String files, String xmp, String text) {
        try {
            HybridPdfFacts.Builder facts = HybridPdfFacts.builder().visibleText(text);
            String[] parts = files.split("\u0000", -1);
            for (int i = 0; i + 1 < parts.length; i += 2) {
                // The page sends the content of XML files only; for the others it is unknown.
                byte[] content = parts[i + 1].isEmpty() ? null : Base64.getDecoder().decode(parts[i + 1]);
                facts.file(HybridPdfFacts.EmbeddedFile.of(parts[i], content, null, null));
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
