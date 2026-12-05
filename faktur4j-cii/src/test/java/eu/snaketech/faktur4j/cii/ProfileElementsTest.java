package eu.snaketech.faktur4j.cii;

import static org.assertj.core.api.Assertions.assertThat;

import eu.snaketech.faktur4j.core.model.Profile;
import java.io.IOException;
import java.nio.file.DirectoryStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import javax.xml.parsers.DocumentBuilderFactory;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.w3c.dom.Element;
import org.w3c.dom.Node;

/**
 * Derives the elements and attributes a profile allows from its official XML schema and compares
 * them with the list the writer uses. If the profiles change, the failure shows the new list.
 */
class ProfileElementsTest {

    private static final String XS = "http://www.w3.org/2001/XMLSchema";
    private static final Map<String, String> PREFIXES = new HashMap<>();

    static {
        PREFIXES.put(CiiNames.RSM, "rsm");
        PREFIXES.put(CiiNames.RAM, "ram");
        PREFIXES.put(CiiNames.QDT, "qdt");
        PREFIXES.put(CiiNames.UDT, "udt");
    }

    @ParameterizedTest
    @EnumSource(value = Profile.class, names = {"MINIMUM", "BASIC_WL", "BASIC"})
    void theListOfTheWriterIsTheSchemaOfTheProfile(Profile profile) throws Exception {
        Set<String> fromSchema = fromSchema(FacturXValidator.directory(profile));

        assertThat(new TreeSet<>(CiiProfiles.allowed(profile)))
                .as("profiles/%s.txt must be:%n%s", profile, String.join("\n", fromSchema))
                .containsExactlyElementsOf(fromSchema);
    }

    @ParameterizedTest
    @EnumSource(value = Profile.class, names = {"EN16931", "EXTENDED", "XRECHNUNG"})
    void theLargerProfilesAreNotCutDown(Profile profile) {
        assertThat(CiiProfiles.isRestricted(profile)).isFalse();
    }

    private static Set<String> fromSchema(Path directory) throws Exception {
        Map<String, Element> types = new HashMap<>();
        Map<String, String> typePrefixes = new HashMap<>();
        List<Element> roots = new ArrayList<>();
        Map<Element, String> rootPrefixes = new HashMap<>();
        DocumentBuilderFactory factory = DocumentBuilderFactory.newInstance();
        factory.setNamespaceAware(true);
        try (DirectoryStream<Path> files = Files.newDirectoryStream(directory, "*.xsd")) {
            for (Path file : files) {
                Element schema = factory.newDocumentBuilder().parse(file.toFile()).getDocumentElement();
                String prefix = PREFIXES.get(schema.getAttribute("targetNamespace"));
                for (Node node = schema.getFirstChild(); node != null; node = node.getNextSibling()) {
                    if (node instanceof Element && XS.equals(node.getNamespaceURI())) {
                        Element element = (Element) node;
                        if ("complexType".equals(element.getLocalName()) || "simpleType".equals(element.getLocalName())) {
                            types.put(prefix + ":" + element.getAttribute("name"), element);
                            typePrefixes.put(prefix + ":" + element.getAttribute("name"), prefix);
                        } else if ("element".equals(element.getLocalName())) {
                            roots.add(element);
                            rootPrefixes.put(element, prefix);
                        }
                    }
                }
            }
        }
        Set<String> paths = new TreeSet<>();
        for (Element root : roots) {
            element(root, rootPrefixes.get(root), "", types, typePrefixes, paths);
        }
        return paths;
    }

    private static void element(Element element, String prefix, String parent, Map<String, Element> types,
            Map<String, String> typePrefixes, Set<String> paths) throws IOException {
        String path = (parent.isEmpty() ? "" : parent + "/") + prefix + ":" + element.getAttribute("name");
        paths.add(path);
        String type = element.getAttribute("type");
        if (type.isEmpty()) {
            content(element, prefix, path, types, typePrefixes, paths);
        } else if (types.containsKey(type)) {
            content(types.get(type), typePrefixes.get(type), path, types, typePrefixes, paths);
        }
    }

    /** The attributes and child elements of a type, without going into the elements it declares. */
    private static void content(Element definition, String prefix, String path, Map<String, Element> types,
            Map<String, String> typePrefixes, Set<String> paths) throws IOException {
        for (Node node = definition.getFirstChild(); node != null; node = node.getNextSibling()) {
            if (!(node instanceof Element) || !XS.equals(node.getNamespaceURI())) {
                continue;
            }
            Element child = (Element) node;
            if ("attribute".equals(child.getLocalName())) {
                paths.add(path + "/@" + child.getAttribute("name"));
            } else if ("element".equals(child.getLocalName())) {
                element(child, prefix, path, types, typePrefixes, paths);
            } else if (!"annotation".equals(child.getLocalName())) {
                content(child, prefix, path, types, typePrefixes, paths);
            }
        }
    }
}
