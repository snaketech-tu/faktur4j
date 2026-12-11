package eu.snaketech.faktur4j.pdf;

import java.io.IOException;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.graphics.state.RenderingMode;
import org.apache.pdfbox.text.PDFTextStripper;
import org.apache.pdfbox.text.TextPosition;
import org.apache.pdfbox.util.Matrix;

/**
 * Extracts the text of the pages that a reader can see, for the comparison with the embedded XML.
 *
 * <p>An ordinary text extractor also returns text that is never shown, and a PDF could carry the
 * values of the XML that way while it shows others. This one leaves out a glyph that
 * <ul>
 * <li>is drawn with the rendering mode that paints nothing (3 and 7), as is the text layer that OCR
 *     lays over a scan;</li>
 * <li>is smaller than {@link #MIN_SIZE} points on the page, which no one can read; or</li>
 * <li>lies outside the visible area of the page (the crop box).</li>
 * </ul>
 *
 * <p>Text in the colour of the background, and text covered by an image or another drawing, is
 * still counted: telling it apart would need the page to be rendered, and white text on a dark box
 * is common in invoices.
 *
 * <p>The text comes in the order of the content stream, not sorted by position. Generators
 * usually draw a block of text, such as an address, as a whole, so a name that wraps over two lines
 * stays together; sorting would interleave the lines of blocks that stand side by side.
 */
final class VisibleTextStripper extends PDFTextStripper {

    /** The smallest height in points that a glyph must have on the page to count as visible. */
    static final float MIN_SIZE = 2f;

    VisibleTextStripper() {
        setLineSeparator("\n");
    }

    @Override
    protected void processTextPosition(TextPosition text) {
        if (isVisible(text)) {
            super.processTextPosition(text);
        }
    }

    private boolean isVisible(TextPosition text) {
        RenderingMode mode = getGraphicsState().getTextState().getRenderingMode();
        if (mode == RenderingMode.NEITHER || mode == RenderingMode.NEITHER_CLIP) {
            return false;
        }
        Matrix matrix = text.getTextMatrix();
        float size = Math.abs(matrix.getScalingFactorY());
        if (size < MIN_SIZE) {
            return false;
        }
        // The text matrix is relative to the lower left corner of the crop box, before page rotation.
        float x = matrix.getTranslateX();
        float y = matrix.getTranslateY();
        float reach = Math.max(size, text.getWidth());
        return x > -reach && y > -reach && x < text.getPageWidth() && y < text.getPageHeight();
    }

    /** Returns the visible text of a document; see the class description. */
    static String text(PDDocument document) throws IOException {
        return new VisibleTextStripper().getText(document);
    }
}
