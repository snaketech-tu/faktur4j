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
