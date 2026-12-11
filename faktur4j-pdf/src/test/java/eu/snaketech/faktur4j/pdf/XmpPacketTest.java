package eu.snaketech.faktur4j.pdf;

import static org.assertj.core.api.Assertions.assertThat;

import java.nio.charset.StandardCharsets;
import org.junit.jupiter.api.Test;

class XmpPacketTest {

    private static final String PACKET = "<?xpacket begin=\"﻿\" id=\"W5M0MpCehiHzreSzNTczkc9d\" bytes=\"2048\""
            + " encoding=\"UTF-8\"?>\n"
            + "<x:xmpmeta xmlns:x=\"adobe:ns:meta/\">\n"
            + "<rdf:RDF xmlns:rdf=\"http://www.w3.org/1999/02/22-rdf-syntax-ns#\">\n"
            + "<rdf:Description rdf:about=\"\" xmlns:pdfaid=\"http://www.aiim.org/pdfa/ns/id/\""
            + " pdfaid:part=\"3\" pdfaid:conformance=\"B\"/>\n"
            + "<rdf:Description rdf:about=\"\" xmlns:fx=\"urn:factur-x:pdfa:CrossIndustryDocument:invoice:1p0#\""
            + " fx:DocumentType=\"INVOICE\" fx:ConformanceLevel=\"BASIC\"/>\n"
            + "<rdf:Description rdf:about=\"\" xmlns:pdfaExtension=\"http://www.aiim.org/pdfa/ns/extension/\""
            + " xmlns:pdfaSchema=\"http://www.aiim.org/pdfa/ns/schema#\">\n"
            + "<pdfaExtension:schemas><rdf:Bag>\n"
            // The short form of RDF: the schema as attributes of the item, or of a description in it.
            + "<rdf:li pdfaSchema:schema=\"Factur-X\" pdfaSchema:prefix=\"fx\""
            + " pdfaSchema:namespaceURI=\"urn:factur-x:pdfa:CrossIndustryDocument:invoice:1p0#\"/>\n"
            + "<rdf:li><rdf:Description pdfaSchema:prefix=\"zf\""
            + " pdfaSchema:namespaceURI=\"urn:zugferd:pdfa:CrossIndustryDocument:invoice:2p0#\"/></rdf:li>\n"
            + "<rdf:li rdf:parseType=\"Resource\"><pdfaSchema:schema>Other</pdfaSchema:schema>"
            + "<pdfaSchema:namespaceURI>http://example.com/other#</pdfaSchema:namespaceURI>"
            + "<pdfaSchema:prefix>other</pdfaSchema:prefix></rdf:li>\n"
            + "</rdf:Bag></pdfaExtension:schemas>\n"
            + "</rdf:Description>\n"
            + "</rdf:RDF>\n</x:xmpmeta>\n<?xpacket end=\"w\"?>";

    @Test
    void schemasInTheShortFormOfRdfAreReplacedToo() {
        XmpPacket packet = XmpPacket.parse(PACKET.getBytes(StandardCharsets.UTF_8));

        packet.describeInvoice(HybridProfile.EN16931);
        String written = new String(packet.toBytes(), StandardCharsets.UTF_8);

        assertThat(count(written, "urn:factur-x:pdfa:CrossIndustryDocument:invoice:1p0#</pdfaSchema:namespaceURI>"))
                .isEqualTo(1);
        assertThat(written).doesNotContain("pdfaSchema:namespaceURI=\"urn:factur-x")
                .doesNotContain("urn:zugferd").doesNotContain("BASIC")
                .contains("http://example.com/other#");
        assertThat(packet.property(XmpPacket.FACTUR_X, "ConformanceLevel")).isEqualTo("EN 16931");
    }

    @Test
    void theXpacketHeaderKeepsOnlyWhatPdfAAllows() {
        XmpPacket packet = XmpPacket.parse(PACKET.getBytes(StandardCharsets.UTF_8));

        String written = new String(packet.toBytes(), StandardCharsets.UTF_8);

        assertThat(written).startsWith("<?xpacket begin=\"﻿\" id=\"W5M0MpCehiHzreSzNTczkc9d\"?>")
                .endsWith("<?xpacket end=\"w\"?>");
    }

    private static int count(String text, String part) {
        int count = 0;
        for (int at = text.indexOf(part); at >= 0; at = text.indexOf(part, at + 1)) {
            count++;
        }
        return count;
    }
}
