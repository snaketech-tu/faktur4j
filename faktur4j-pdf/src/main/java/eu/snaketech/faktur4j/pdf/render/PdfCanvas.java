package eu.snaketech.faktur4j.pdf.render;

import java.io.IOException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDPage;
import org.apache.pdfbox.pdmodel.PDPageContentStream;
import org.apache.pdfbox.pdmodel.common.PDRectangle;
import org.apache.pdfbox.pdmodel.font.PDFont;
import org.apache.pdfbox.pdmodel.graphics.image.PDImageXObject;
import org.apache.pdfbox.pdmodel.graphics.state.RenderingMode;

/**
 * Draws text, lines and images on A4 pages, top down.
 *
 * <p>The canvas keeps a cursor: {@link #y()} is the distance of the next thing to draw from the
 * bottom of the page, and it goes down as content is added. A character that the font has no glyph
 * for is drawn as a question mark and noted, see {@link #missingCharacters()}.
 */
final class PdfCanvas {

    /** A way to write text: size, weight and shade of grey. */
    static final class Style {

        final float size;
        final boolean bold;
        final float gray;

        Style(float size, boolean bold, float gray) {
            this.size = size;
            this.bold = bold;
            this.gray = gray;
        }

        /** The distance between two baselines. */
        float lineHeight() {
            return size * LINE_SPACING;
        }
    }

    /** Called when a page break happens, after the new page is there. */
    interface PageStart {
        void started() throws IOException;
    }

    static final float PAGE_WIDTH = PDRectangle.A4.getWidth();
    static final float PAGE_HEIGHT = PDRectangle.A4.getHeight();
    static final float LEFT = mm(25);
    static final float RIGHT = PAGE_WIDTH - mm(20);
    static final float TOP = PAGE_HEIGHT - mm(18);
    static final float CONTENT_WIDTH = RIGHT - LEFT;

    private static final float LINE_SPACING = 1.32f;
    private static final float POINTS_PER_MM = 72f / 25.4f;
    /** How much of the font size the baseline lies below the top of a line. */
    private static final float ASCENT = 0.8f;
    /** The stroke that makes regular glyphs look bold, as a share of the font size. */
    private static final float FAUX_BOLD_STROKE = 0.032f;
    private static final String REPLACEMENT = "?";

    private final PDDocument document;
    private final PDFont regular;
    private final PDFont bold;
    private final Map<Integer, Boolean> regularGlyphs = new HashMap<Integer, Boolean>();
    private final Map<Integer, Boolean> boldGlyphs = new HashMap<Integer, Boolean>();
    private final Set<Integer> missing = new TreeSet<Integer>();
    private float bottom;
    private PDPageContentStream content;
    private PageStart pageStart;
    private float y;

    /**
     * Creates a canvas with its first page.
     *
     * @param bold the bold font, or {@code null} to thicken the regular one
     */
    PdfCanvas(PDDocument document, PDFont regular, PDFont bold) throws IOException {
        this.document = document;
        this.regular = regular;
        this.bold = bold;
        this.bottom = mm(20);
        addPage();
    }

    /** Sets how far from the bottom edge of a page the content has to end. */
    void bottom(float distance) {
        this.bottom = distance;
    }

    static float mm(float millimetres) {
        return millimetres * POINTS_PER_MM;
    }

    float y() {
        return y;
    }

    void y(float newY) {
        this.y = newY;
    }

    void down(float distance) {
        y -= distance;
    }

    void onPageStart(PageStart listener) {
        this.pageStart = listener;
    }

    /** Starts a new page if less than the given height is left on this one. */
    void ensure(float height) throws IOException {
        if (y - height < bottom) {
            content.close();
            addPage();
            if (pageStart != null) {
                pageStart.started();
            }
        }
    }

    private void addPage() throws IOException {
        PDPage page = new PDPage(PDRectangle.A4);
        document.addPage(page);
        content = new PDPageContentStream(document, page);
        y = TOP;
    }

    /** Ends the last page. Nothing can be drawn on the canvas afterwards. */
    void finish() throws IOException {
        content.close();
    }

    // ---- text ----

    /** Draws one line of text whose top is at the cursor, without moving the cursor. */
    void text(String text, float x, Style style) throws IOException {
        textAt(text, x, y - style.size * ASCENT, style, content);
    }

    /** Draws one line of text on the baseline that text of another style has at the cursor. */
    void text(String text, float x, Style style, Style lineStyle) throws IOException {
        textAt(text, x, y - lineStyle.size * ASCENT, style, content);
    }

    /** Draws one line of text that ends at the given x. */
    void textRight(String text, float rightX, Style style) throws IOException {
        String cleaned = clean(text, style);
        textAt(cleaned, rightX - rawWidth(cleaned, style), y - style.size * ASCENT, style, content);
    }

    /** Draws wrapped text at the cursor and moves the cursor below it; breaks pages as needed. */
    void paragraph(String text, float x, float width, Style style) throws IOException {
        for (String line : wrap(text, style, width)) {
            ensure(style.lineHeight());
            text(line, x, style);
            down(style.lineHeight());
        }
    }

    /** Draws lines that are already wrapped at the cursor, without breaking the page. */
    void lines(List<String> lines, float x, Style style) throws IOException {
        float baseline = y - style.size * ASCENT;
        for (String line : lines) {
            textAt(line, x, baseline, style, content);
            baseline -= style.lineHeight();
        }
    }

    /** Draws one line on a page that is already finished, for the footers. */
    void textOnPage(PDPageContentStream stream, String text, float x, float baseline, Style style)
            throws IOException {
        textAt(text, x, baseline, style, stream);
    }

    private void textAt(String text, float x, float baseline, Style style, PDPageContentStream stream)
            throws IOException {
        String cleaned = clean(text, style);
        if (cleaned.isEmpty()) {
            return;
        }
        boolean faux = style.bold && bold == null;
        stream.beginText();
        stream.setFont(font(style), style.size);
        stream.setNonStrokingColor(style.gray);
        if (faux) {
            stream.setStrokingColor(style.gray);
            stream.setLineWidth(style.size * FAUX_BOLD_STROKE);
            stream.setRenderingMode(RenderingMode.FILL_STROKE);
        }
        stream.newLineAtOffset(x, baseline);
        stream.showText(cleaned);
        if (faux) {
            stream.setRenderingMode(RenderingMode.FILL);
        }
        stream.endText();
    }

    float width(String text, Style style) throws IOException {
        return rawWidth(clean(text, style), style);
    }

    private float rawWidth(String cleaned, Style style) throws IOException {
        return font(style).getStringWidth(cleaned) / 1000f * style.size;
    }

    private PDFont font(Style style) {
        return style.bold && bold != null ? bold : regular;
    }

    /**
     * Breaks text into lines that fit a width. Line breaks of the text are kept, words are kept
     * whole where they fit, and a word that is wider than a line is cut.
     */
    List<String> wrap(String text, Style style, float width) throws IOException {
        List<String> lines = new ArrayList<String>();
        if (text == null) {
            return lines;
        }
        for (String paragraph : text.split("\r?\n", -1)) {
            wrapParagraph(clean(paragraph, style).trim(), style, width, lines);
        }
        while (!lines.isEmpty() && lines.get(lines.size() - 1).isEmpty()) {
            lines.remove(lines.size() - 1);
        }
        while (!lines.isEmpty() && lines.get(0).isEmpty()) {
            lines.remove(0);
        }
        return lines;
    }

    private void wrapParagraph(String paragraph, Style style, float width, List<String> lines) throws IOException {
        StringBuilder current = new StringBuilder();
        float currentWidth = 0;
        float space = rawWidth(" ", style);
        for (String word : paragraph.split(" +")) {
            float wordWidth = rawWidth(word, style);
            if (current.length() > 0 && currentWidth + space + wordWidth <= width) {
                current.append(' ').append(word);
                currentWidth += space + wordWidth;
                continue;
            }
            if (current.length() > 0) {
                lines.add(current.toString());
                current.setLength(0);
            }
            String rest = word;
            while (wordWidth > width) {
                int cut = fitting(rest, style, width);
                lines.add(rest.substring(0, cut));
                rest = rest.substring(cut);
                wordWidth = rawWidth(rest, style);
            }
            current.append(rest);
            currentWidth = wordWidth;
        }
        lines.add(current.toString());
    }

    /** The length of the longest start of a word that fits a width; at least one character. */
    private int fitting(String word, Style style, float width) throws IOException {
        float used = 0;
        int index = 0;
        while (index < word.length()) {
            int next = index + Character.charCount(word.codePointAt(index));
            used += rawWidth(word.substring(index, next), style);
            if (used > width && index > 0) {
                break;
            }
            index = next;
        }
        return index;
    }

    /**
     * Makes text drawable: tabs and unusual spaces become spaces, control characters and half
     * surrogate pairs go, and a character that the font has no glyph for becomes a question mark
     * and is noted as missing.
     */
    String clean(String text, Style style) {
        if (text == null) {
            return "";
        }
        PDFont font = font(style);
        Map<Integer, Boolean> known = font == regular ? regularGlyphs : boldGlyphs;
        StringBuilder cleaned = null;
        for (int i = 0; i < text.length(); ) {
            int c = text.codePointAt(i);
            int length = Character.charCount(c);
            String replacement = null;
            if (c == '\t' || c == '\n' || c == '\r' || Character.isSpaceChar(c) && c != ' ') {
                replacement = " ";
            } else if (Character.isISOControl(c) || Character.getType(c) == Character.FORMAT
                    || Character.getType(c) == Character.SURROGATE) {
                replacement = "";
            } else if (!hasGlyph(font, known, c)) {
                replacement = REPLACEMENT;
                missing.add(c);
            }
            if (replacement != null) {
                if (cleaned == null) {
                    cleaned = new StringBuilder(text.length()).append(text, 0, i);
                }
                cleaned.append(replacement);
            } else if (cleaned != null) {
                cleaned.appendCodePoint(c);
            }
            i += length;
        }
        return cleaned == null ? text : cleaned.toString();
    }

    /** The characters of the text drawn so far that the fonts have no glyph for, by code point. */
    Set<Integer> missingCharacters() {
        return missing;
    }

    private static boolean hasGlyph(PDFont font, Map<Integer, Boolean> known, int codePoint) {
        Boolean cached = known.get(codePoint);
        if (cached == null) {
            try {
                font.encode(new String(Character.toChars(codePoint)));
                cached = Boolean.TRUE;
            } catch (IllegalArgumentException | IOException e) {
                cached = Boolean.FALSE;
            }
            known.put(codePoint, cached);
        }
        return cached;
    }

    // ---- lines and images ----

    /** Draws a horizontal line at the cursor. */
    void rule(float fromX, float toX, float lineWidth, float gray) throws IOException {
        rule(content, fromX, toX, y, lineWidth, gray);
    }

    void rule(PDPageContentStream stream, float fromX, float toX, float atY, float lineWidth, float gray)
            throws IOException {
        stream.setStrokingColor(gray);
        stream.setLineWidth(lineWidth);
        stream.moveTo(fromX, atY);
        stream.lineTo(toX, atY);
        stream.stroke();
    }

    /** Draws an image with its top right corner at the given point. */
    void image(PDImageXObject image, float rightX, float topY, float width, float height) throws IOException {
        content.drawImage(image, rightX - width, topY - height, width, height);
    }
}
