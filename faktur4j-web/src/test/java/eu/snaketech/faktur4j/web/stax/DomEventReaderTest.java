package eu.snaketech.faktur4j.web.stax;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.junit.jupiter.api.Test;

/** The events that the page parsed, as the reader hands them out. */
class DomEventReaderTest {

    private static DomEventReader reader(String... fields) {
        return new DomEventReader(String.join(String.valueOf(XMLInputFactory.SEPARATOR), fields)
                .split(String.valueOf(XMLInputFactory.SEPARATOR), -1));
    }

    /** Text can come in several events, as a text node and a CDATA section give it; the caller joins them. */
    @Test
    void elementsAttributesAndTextInSeveralEvents() throws XMLStreamException {
        DomEventReader reader = reader("S", "rsm", "CrossIndustryInvoice", "urn:cii", "1", "id", "", "1",
                "C", "a < ", "C", "b", "S", "", "Note", "", "0", "X", "X");

        assertThat(reader.getEventType()).isZero();
        assertThat(reader.next()).isEqualTo(XMLStreamConstants.START_ELEMENT);
        assertThat(reader.getPrefix()).isEqualTo("rsm");
        assertThat(reader.getLocalName()).isEqualTo("CrossIndustryInvoice");
        assertThat(reader.getNamespaceURI()).isEqualTo("urn:cii");
        assertThat(reader.getAttributeCount()).isEqualTo(1);
        assertThat(reader.getAttributeLocalName(0)).isEqualTo("id");
        assertThat(reader.getAttributeNamespace(0)).isNull();
        assertThat(reader.getAttributeValue(0)).isEqualTo("1");

        StringBuilder text = new StringBuilder();
        while (reader.next() == XMLStreamConstants.CHARACTERS) {
            assertThat(reader.getEventType()).isEqualTo(XMLStreamConstants.CHARACTERS);
            text.append(reader.getTextCharacters(), reader.getTextStart(), reader.getTextLength());
            assertThat(reader.getText()).isEqualTo(new String(reader.getTextCharacters()));
        }
        assertThat(text).hasToString("a < b");

        assertThat(reader.getEventType()).isEqualTo(XMLStreamConstants.START_ELEMENT);
        assertThat(reader.getPrefix()).isNull();
        assertThat(reader.getNamespaceURI()).isNull();
        assertThat(reader.getAttributeCount()).isZero();
        assertThat(reader.next()).isEqualTo(XMLStreamConstants.END_ELEMENT);
        assertThat(reader.hasNext()).isTrue();
        assertThat(reader.next()).isEqualTo(XMLStreamConstants.END_ELEMENT);
        assertThat(reader.hasNext()).isFalse();
        reader.close();
    }

    @Test
    void aDocumentTypeDeclarationIsAnEvent() throws XMLStreamException {
        DomEventReader reader = reader("D", "S", "", "a", "", "0", "X");
        assertThat(reader.next()).isEqualTo(XMLStreamConstants.DTD);
        assertThat(reader.next()).isEqualTo(XMLStreamConstants.START_ELEMENT);
    }

    @Test
    void anEmptyDocumentHasNoEvents() throws XMLStreamException {
        assertThat(reader("").hasNext()).isFalse();
        assertThatThrownBy(() -> reader("Q").next()).isInstanceOf(IllegalStateException.class)
                .hasMessage("Unknown XML event Q");
    }
}
