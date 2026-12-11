package eu.snaketech.faktur4j.core.io;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import org.junit.jupiter.api.Test;

class XmlIoTest {

    private static final Map<String, String> NONE = Collections.emptyMap();

    private static XmlElement parse(String xml) {
        return XmlIo.parse(new ByteArrayInputStream(xml.getBytes(StandardCharsets.UTF_8)));
    }

    private static String write(XmlElement root, boolean indent) {
        return new String(XmlIo.toBytes(root, NONE, indent), StandardCharsets.UTF_8);
    }

    @Test
    void attributesInNamespacesAreToldApart() {
        String xml = "<d xmlns:a=\"urn:a\" xmlns:b=\"urn:b\" a:part=\"3\" b:part=\"1\" plain=\"x\"/>";
        XmlElement root = XmlIo.parse(new ByteArrayInputStream(xml.getBytes(StandardCharsets.UTF_8)));

        assertThat(root.attributeIn("urn:a", "part")).isEqualTo("3");
        assertThat(root.attributeIn("urn:b", "part")).isEqualTo("1");
        assertThat(root.attributeIn("urn:c", "part")).isNull();
        assertThat(root.attributeIn("urn:a", "plain")).isNull();
        assertThat(root.attribute("plain")).isEqualTo("x");
        assertThat(XmlElement.of("e").attributeIn("urn:a", "part")).isNull();
    }

    @Test
    void attributesInANamespaceDoNotStandInForThoseWithout() {
        String xml = "<d xmlns:x=\"urn:x\"><a x:schemeID=\"EVIL\">1</a><b schemeID=\"0088\" x:schemeID=\"EVIL\">2</b></d>";
        XmlElement root = XmlIo.parse(new ByteArrayInputStream(xml.getBytes(StandardCharsets.UTF_8)));

        assertThat(root.child("a").attribute("schemeID")).isNull();
        assertThat(root.child("a").attributeIn("urn:x", "schemeID")).isEqualTo("EVIL");
        assertThat(root.child("b").attribute("schemeID")).isEqualTo("0088");
        assertThat(root.child("b").attributes()).containsOnlyKeys("schemeID");
    }

    @Test
    void writesIndentedAndCompact() {
        XmlElement root = XmlElement.of("a");
        root.add("b", "1").attribute("x", "y");
        root.add("c").add("d", "2");

        assertThat(write(root, true)).isEqualTo("<?xml version=\"1.0\" encoding=\"UTF-8\"?>\n"
                + "<a>\n  <b x=\"y\">1</b>\n  <c>\n    <d>2</d>\n  </c>\n</a>\n");
        assertThat(write(root, false)).isEqualTo("<?xml version=\"1.0\" encoding=\"UTF-8\"?>\n"
                + "<a><b x=\"y\">1</b><c><d>2</d></c></a>");
    }

    @Test
    void leavesOutElementsWithoutContentUnlessKept() {
        XmlElement root = XmlElement.of("a");
        root.add("empty");
        root.add("nothing", null).attribute("x", "y");
        root.add("blank", "");
        root.add("parent").add("child");
        root.add("kept").keep();
        root.add("text", "t");

        assertThat(write(root, false)).endsWith("<a><kept/><text>t</text></a>");
        assertThat(write(XmlElement.of("a"), false)).endsWith("<a/>");
        assertThat(root.isEmpty()).isFalse();
        assertThat(XmlElement.of("a").isEmpty()).isTrue();
    }

    @Test
    void declaresNamespacesOnTheRoot() {
        Map<String, String> namespaces = new LinkedHashMap<>();
        namespaces.put("", "urn:default");
        namespaces.put("p", "urn:p&q");
        XmlElement root = XmlElement.of("a");
        root.add("p:b", "1");

        String xml = new String(XmlIo.toBytes(root, namespaces, false), StandardCharsets.UTF_8);

        assertThat(xml).endsWith("<a xmlns=\"urn:default\" xmlns:p=\"urn:p&amp;q\"><p:b>1</p:b></a>");
        XmlElement read = parse(xml);
        assertThat(read.namespace()).isEqualTo("urn:default");
        assertThat(read.child("b").namespace()).isEqualTo("urn:p&q");
        assertThat(read.child("b").name()).isEqualTo("p:b");
        assertThat(read.child("b").localName()).isEqualTo("b");
    }

    @Test
    void escapesTextAndAttributes() {
        XmlElement root = XmlElement.of("a");
        root.add("b", "<&>\"' \t\n\r ä😀").attribute("x", "<&>\"\t\n\r");

        String xml = write(root, false);

        assertThat(xml).contains("<b x=\"&lt;&amp;&gt;&quot;&#9;&#10;&#13;\">&lt;&amp;&gt;\"' \t\n&#13; ä😀</b>");
        XmlElement read = parse(xml).child("b");
        assertThat(read.attribute("x")).isEqualTo("<&>\"\t\n\r");
        assertThat(read.text()).isEqualTo("<&>\"' \t\n\r ä😀");
    }

    @Test
    void refusesCharactersThatXmlCannotHold() {
        XmlElement control = XmlElement.of("a");
        control.add("b", "x\u0001y");
        XmlElement surrogate = XmlElement.of("a").text("x\ud83dy");
        XmlElement attribute = XmlElement.of("a").text("t").attribute("x", "￿");

        assertThatThrownBy(() -> write(control, false)).isInstanceOf(InvoiceFormatException.class)
                .hasMessageContaining("<b>").hasMessageContaining("U+0001");
        assertThatThrownBy(() -> write(surrogate, false)).isInstanceOf(InvoiceFormatException.class)
                .hasMessageContaining("U+D83D");
        assertThatThrownBy(() -> write(attribute, false)).isInstanceOf(InvoiceFormatException.class);
    }

    @Test
    void readsTextAttributesAndChildren() {
        XmlElement root = parse("<r:a xmlns:r='urn:r' id='1'> <b> one </b><b><![CDATA[<two>]]></b><c/>"
                + "<d><e>deep</e></d><!-- comment --></r:a>");

        assertThat(root.name()).isEqualTo("r:a");
        assertThat(root.toString()).isEqualTo("<r:a>");
        assertThat(root.attribute("id")).isEqualTo("1");
        assertThat(root.attribute("missing")).isNull();
        assertThat(root.attributes()).containsEntry("id", "1");
        assertThat(root.text()).isNull();
        assertThat(root.children()).hasSize(4);
        assertThat(root.children("b")).extracting(XmlElement::text).containsExactly("one", "<two>");
        assertThat(root.children("x")).isEmpty();
        assertThat(root.child("c").text()).isNull();
        assertThat(root.child("c").children()).isEmpty();
        assertThat(root.child("c").children("x")).isEmpty();
        assertThat(root.child("c").child("x")).isNull();
        assertThat(root.child("c").attributes()).isEmpty();
        assertThat(root.child("x")).isNull();
        assertThat(root.textAt("d", "e")).isEqualTo("deep");
        assertThat(root.textAt("d", "x")).isNull();
        assertThat(root.find("x", "e")).isNull();
        assertThat(root.find()).isSameAs(root);
        assertThat(root.child("b").namespace()).isNull();
    }

    @Test
    void manyThreadsReadAtOnce() throws Exception {
        // All readers come from one shared parser factory.
        ExecutorService threads = Executors.newFixedThreadPool(8);
        try {
            List<Future<String>> results = new ArrayList<>();
            for (int i = 0; i < 400; i++) {
                String number = Integer.toString(i);
                results.add(threads.submit(() -> parse("<a n='" + number + "'><b>text " + number
                        + "</b><c><d>" + number + "</d></c></a>").textAt("c", "d")));
            }
            for (int i = 0; i < results.size(); i++) {
                assertThat(results.get(i).get()).isEqualTo(Integer.toString(i));
            }
        } finally {
            threads.shutdownNow();
        }
    }

    @Test
    void refusesBrokenAndDangerousDocuments() {
        assertThatThrownBy(() -> parse("<a><b></a>")).isInstanceOf(InvoiceFormatException.class)
                .hasMessageContaining("not well-formed");
        assertThatThrownBy(() -> parse("")).isInstanceOf(InvoiceFormatException.class);
        assertThatThrownBy(() -> parse("<!DOCTYPE a [<!ENTITY e SYSTEM 'file:///etc/passwd'>]><a>&e;</a>"))
                .isInstanceOf(InvoiceFormatException.class);
        assertThatThrownBy(() -> parse("<!DOCTYPE a><a/>")).isInstanceOf(InvoiceFormatException.class);
        StringBuilder deep = new StringBuilder();
        for (int i = 0; i <= XmlIo.MAX_DEPTH; i++) {
            deep.append("<a>");
        }
        assertThatThrownBy(() -> parse(deep.toString())).isInstanceOf(InvoiceFormatException.class)
                .hasMessageContaining("nested deeper");
    }

    private static XmlElement parse(String xml, int maxElements, long maxCharacters) {
        return XmlIo.parse(new ByteArrayInputStream(xml.getBytes(StandardCharsets.UTF_8)), maxElements, maxCharacters);
    }

    private static String repeat(String text, int times) {
        StringBuilder result = new StringBuilder(text.length() * times);
        for (int i = 0; i < times; i++) {
            result.append(text);
        }
        return result.toString();
    }

    @Test
    void joinsTheTextThatTheParserGivesInPieces() {
        String large = repeat("0123456789", 100_000);
        XmlElement root = parse("<r><a>" + large + "</a><b>x&amp;y<![CDATA[<z>]]>&#65;</b><c>1<d>2</d>3</c><e/></r>");

        assertThat(root.child("a").text()).isEqualTo(large);
        assertThat(root.child("b").text()).isEqualTo("x&y<z>A");
        assertThat(root.child("c").text()).isEqualTo("13");
        assertThat(root.child("c").child("d").text()).isEqualTo("2");
        assertThat(root.child("e").text()).isNull();
    }

    @Test
    void countsAttributesAgainstTheElements() {
        String xml = "<r a=\"1\" b=\"2\"><s c=\"3\"/></r>";

        assertThat(parse(xml, 5, 100).child("s").attribute("c")).isEqualTo("3");
        assertThatThrownBy(() -> parse(xml, 4, 100)).isInstanceOf(InvoiceFormatException.class)
                .hasMessage("The XML has more than 4 elements and attributes.");
        assertThatThrownBy(() -> parse("<r>" + repeat("<s/>", 5) + "</r>", 5, 100))
                .hasMessage("The XML has more than 5 elements and attributes.");
    }

    @Test
    void countsNamesAttributesAndTextAgainstTheCharacters() {
        // The names r and p:s (without the colon), the attribute a="12", the attribute p:a="3" with
        // its namespace u:x, and the text 4567.
        String xml = "<r xmlns:p=\"u:x\" a=\"12\"><p:s p:a=\"3\">4567</p:s></r>";
        int characters = 1 + 2 + (1 + 2) + (1 + 1) + 3 + 4;

        assertThat(parse(xml, 100, characters).child("s").attributeIn("u:x", "a")).isEqualTo("3");
        assertThatThrownBy(() -> parse(xml, 100, characters - 1)).isInstanceOf(InvoiceFormatException.class)
                .hasMessage("The XML holds more than " + (characters - 1) + " characters.");
        assertThatThrownBy(() -> parse("<r>" + repeat("x", 100_000) + "</r>", 100, 50_000))
                .hasMessage("The XML holds more than 50000 characters.");
        assertThatThrownBy(() -> parse("<r><![CDATA[" + repeat("x", 100) + "]]></r>", 100, 50))
                .hasMessage("The XML holds more than 50 characters.");
        assertThatThrownBy(() -> parse("<" + repeat("n", 60) + "/>", 100, 50))
                .hasMessage("The XML holds more than 50 characters.");
        assertThatThrownBy(() -> parse("<r a=\"" + repeat("v", 60) + "\"/>", 100, 50))
                .hasMessage("The XML holds more than 50 characters.");
    }

    @Test
    void stopsWhenTheThreadIsInterrupted() {
        String xml = "<r>" + repeat("<a>1</a>", 3000) + "</r>";
        try {
            Thread.currentThread().interrupt();
            assertThatThrownBy(() -> parse(xml)).isInstanceOf(InvoiceFormatException.class)
                    .hasMessage("Reading the XML was interrupted.");
            assertThat(Thread.currentThread().isInterrupted()).as("the interrupt is kept").isTrue();
        } finally {
            Thread.interrupted();
        }
        assertThat(parse(xml).children("a")).hasSize(3000);
    }

    @Test
    void reportsStreamFailuresAsIoErrors() {
        InputStream broken = new InputStream() {
            @Override
            public int read() throws IOException {
                throw new IOException("gone");
            }
        };
        OutputStream full = new OutputStream() {
            @Override
            public void write(int b) throws IOException {
                throw new IOException("full");
            }
        };

        assertThatThrownBy(() -> XmlIo.parse(broken)).isInstanceOf(UncheckedIOException.class);
        assertThatThrownBy(() -> XmlIo.write(XmlElement.of("a"), NONE, false, full))
                .isInstanceOf(UncheckedIOException.class);
    }

    @Test
    void writesLargeDocumentsInPieces() {
        XmlElement root = XmlElement.of("a");
        for (int i = 0; i < 20_000; i++) {
            root.add("b", "value " + i);
        }

        XmlElement read = XmlIo.parse(new ByteArrayInputStream(XmlIo.toBytes(root, NONE, true)));

        assertThat(read.children("b")).hasSize(20_000);
        assertThat(read.children("b").get(19_999).text()).isEqualTo("value 19999");
    }

    @Test
    void refusesNullArguments() {
        XmlElement root = XmlElement.of("a");

        assertThatThrownBy(() -> XmlElement.of(null)).isInstanceOf(NullPointerException.class);
        assertThatThrownBy(() -> root.add((XmlElement) null)).isInstanceOf(NullPointerException.class);
        assertThatThrownBy(() -> root.attribute(null, "x")).isInstanceOf(NullPointerException.class);
        assertThatThrownBy(() -> XmlIo.parse(null)).isInstanceOf(NullPointerException.class);
        assertThatThrownBy(() -> XmlIo.toBytes(null, NONE, true)).isInstanceOf(NullPointerException.class);
        assertThatThrownBy(() -> XmlIo.toBytes(root, null, true)).isInstanceOf(NullPointerException.class);
        assertThatThrownBy(() -> XmlIo.write(root, NONE, true, null)).isInstanceOf(NullPointerException.class);
    }

    @Test
    void formatExceptionKeepsItsCause() {
        IllegalStateException cause = new IllegalStateException("x");

        assertThat(new InvoiceFormatException("m", cause)).hasMessage("m").hasCause(cause);
        assertThat(new InvoiceFormatException("m")).hasMessage("m").hasNoCause();
    }
}
