package eu.snaketech.faktur4j.web.stax;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.ByteArrayOutputStream;
import java.nio.charset.Charset;
import java.nio.charset.StandardCharsets;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

/** The decoding of the XML before it goes to the parser of the browser. */
class XMLInputFactoryTest {

    private static final String TEXT = "Müller & Söhne – „Café“ ‘x’ • 10 € … Œuvre Šp ž Ÿ ™ † ‰";

    private static byte[] document(String encoding, String text, Charset charset) {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        byte[] head = ("<?xml version=\"1.0\" encoding=\"" + encoding + "\"?><a>").getBytes(StandardCharsets.US_ASCII);
        out.write(head, 0, head.length);
        byte[] body = text.getBytes(charset);
        out.write(body, 0, body.length);
        byte[] tail = "</a>".getBytes(StandardCharsets.US_ASCII);
        out.write(tail, 0, tail.length);
        return out.toByteArray();
    }

    @ParameterizedTest
    @ValueSource(strings = {"windows-1252", "Windows-1252", "cp1252"})
    void windows1252IsDecodedWithItsOwnCharacters(String encoding) {
        byte[] xml = document(encoding, TEXT, Charset.forName("windows-1252"));

        assertThat(XMLInputFactory.decode(xml)).contains(TEXT);
    }

    @Test
    void iso885915HasTheEuroSign() {
        String text = "10 € Œuvre Šp ž Ÿ äöü";
        byte[] xml = document("ISO-8859-15", text, Charset.forName("ISO-8859-15"));

        assertThat(XMLInputFactory.decode(xml)).contains(text);
    }

    @Test
    void latin1AndUtf8AreDecodedAsDeclared() {
        String text = "Müller ¤ «x» ÿ";
        assertThat(XMLInputFactory.decode(document("ISO-8859-1", text, StandardCharsets.ISO_8859_1))).contains(text);
        assertThat(XMLInputFactory.decode(document("UTF-8", TEXT, StandardCharsets.UTF_8))).contains(TEXT);
        assertThat(XMLInputFactory.decode(("<a>" + TEXT + "</a>").getBytes(StandardCharsets.UTF_8)))
                .isEqualTo("<a>" + TEXT + "</a>");
        byte[] bom = ("﻿<a>" + TEXT + "</a>").getBytes(StandardCharsets.UTF_8);
        assertThat(XMLInputFactory.decode(bom)).isEqualTo("<a>" + TEXT + "</a>");
        byte[] utf16 = ("<a>" + TEXT + "</a>").getBytes(StandardCharsets.UTF_16);
        assertThat(XMLInputFactory.decode(utf16)).isEqualTo("<a>" + TEXT + "</a>");
    }

    @ParameterizedTest
    @ValueSource(strings = {"ISO_8859-1", "iso8859-1", "l1", "CP819", "latin-1"})
    void theAliasesOfLatin1AreKnown(String encoding) {
        String text = "Müller ¤ ÿ";
        assertThat(XMLInputFactory.decode(document(encoding, text, StandardCharsets.ISO_8859_1))).contains(text);
    }

    @Test
    void utf16WithoutByteOrderMarkIsRecognised() {
        String xml = "<a>" + TEXT + "</a>";
        assertThat(XMLInputFactory.decode(xml.getBytes(StandardCharsets.UTF_16BE))).isEqualTo(xml);
        assertThat(XMLInputFactory.decode(xml.getBytes(StandardCharsets.UTF_16LE))).isEqualTo(xml);
    }

    @Test
    void anEncodingThatCannotBeReadIsRefused() {
        byte[] xml = document("ISO-8859-2", "Łódź", Charset.forName("ISO-8859-2"));
        org.assertj.core.api.Assertions.assertThatThrownBy(() -> XMLInputFactory.decode(xml))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageStartingWith("The XML is declared in the encoding iso-8859-2, which the browser checker "
                        + "cannot read.");
    }

    @Test
    void theEncodingIsTakenFromItsPseudoAttribute() {
        assertThat(XMLInputFactory.encoding("<?xml version=\"1.0\" encoding = 'iso-8859-15'")).isEqualTo("iso-8859-15");
        assertThat(XMLInputFactory.encoding("<?xml version=\"1.0\"")).isEmpty();
        assertThat(XMLInputFactory.encoding("<?xml version=\"1.0\" encoding=")).isEmpty();
        assertThat(XMLInputFactory.encoding("<?xml version=\"1.0\" encoding=\"iso-8859-1")).isEmpty();
    }
}
