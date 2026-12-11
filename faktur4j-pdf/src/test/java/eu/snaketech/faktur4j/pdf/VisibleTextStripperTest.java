package eu.snaketech.faktur4j.pdf;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDPage;
import org.apache.pdfbox.pdmodel.PDPageContentStream;
import org.apache.pdfbox.pdmodel.common.PDRectangle;
import org.apache.pdfbox.pdmodel.font.PDFont;
import org.apache.pdfbox.pdmodel.font.PDType0Font;
import org.apache.pdfbox.pdmodel.graphics.state.RenderingMode;
import org.apache.pdfbox.util.Matrix;
import org.junit.jupiter.api.Test;

class VisibleTextStripperTest {

    /** Draws one line of text. */
    private interface Line {
        void draw(PDPageContentStream content, PDFont font) throws IOException;
    }

    private static Line text(String text, float x, float y, float size, RenderingMode mode) {
        return (content, font) -> {
            content.beginText();
            content.setFont(font, size);
            content.setRenderingMode(mode);
            content.newLineAtOffset(x, y);
            content.showText(text);
            content.endText();
        };
    }

    private static byte[] pdf(Line... lines) throws IOException {
        try (PDDocument document = new PDDocument()) {
            PDPage page = new PDPage(PDRectangle.A4);
            document.addPage(page);
            PDFont font;
            try (InputStream ttf = PDDocument.class.getResourceAsStream(
                    "/org/apache/pdfbox/resources/ttf/LiberationSans-Regular.ttf")) {
                font = PDType0Font.load(document, ttf);
            }
            try (PDPageContentStream content = new PDPageContentStream(document, page)) {
                for (Line line : lines) {
                    line.draw(content, font);
                }
            }
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            document.save(out);
            return out.toByteArray();
        }
    }

    private static String visibleText(byte[] pdf) {
        return HybridPdfInspector.create().inspect(pdf).visibleText();
    }

    @Test
    void textThatCannotBeSeenIsLeftOut() throws IOException {
        byte[] pdf = pdf(
                text("Shown 100,00", 72, 700, 10, RenderingMode.FILL),
                text("Outlined 150,00", 72, 680, 10, RenderingMode.STROKE),
                text("Hidden 200,00", 72, 660, 10, RenderingMode.NEITHER),
                text("Clipping 300,00", 72, 640, 10, RenderingMode.NEITHER_CLIP),
                text("Tiny 400,00", 72, 620, 1.5f, RenderingMode.FILL),
                text("Left 600,00", -400, 600, 10, RenderingMode.FILL),
                text("Above 700,00", 72, 900, 10, RenderingMode.FILL),
                text("Below 750,00", 72, -30, 10, RenderingMode.FILL),
                (content, font) -> {
                    // Font size 1, made 10 points high by the text matrix: readable.
                    content.beginText();
                    content.setFont(font, 1);
                    content.setRenderingMode(RenderingMode.FILL);
                    content.setTextMatrix(Matrix.getScaleInstance(10, 10));
                    content.newLineAtOffset(7.2f, 58);
                    content.showText("Scaled 500,00");
                    content.endText();
                },
                (content, font) -> {
                    // Font size 10, made 0.5 points high by the transformation: not readable.
                    content.saveGraphicsState();
                    content.transform(Matrix.getScaleInstance(0.05f, 0.05f));
                    text("Shrunk 800,00", 1440, 11000, 10, RenderingMode.FILL).draw(content, font);
                    content.restoreGraphicsState();
                });

        String text = visibleText(pdf);

        assertThat(text).contains("Shown 100,00", "Outlined 150,00", "Scaled 500,00");
        assertThat(text).doesNotContain("Hidden", "200,00", "Clipping", "Tiny", "Left", "Above", "Below", "Shrunk");
    }

    @Test
    void theTextKeepsTheOrderOfTheContentStream() throws IOException {
        // A block on the right drawn before a block on the left at the same height stays whole.
        byte[] pdf = pdf(
                text("Muster Lieferant", 320, 700, 10, RenderingMode.FILL),
                text("GmbH & Co. KG", 320, 688, 10, RenderingMode.FILL),
                text("Kunde AG", 72, 700, 10, RenderingMode.FILL),
                text("Einkauf", 72, 688, 10, RenderingMode.FILL));

        assertThat(visibleText(pdf).replaceAll("\\s+", " ").trim())
                .isEqualTo("Muster Lieferant GmbH & Co. KG Kunde AG Einkauf");
    }
}
