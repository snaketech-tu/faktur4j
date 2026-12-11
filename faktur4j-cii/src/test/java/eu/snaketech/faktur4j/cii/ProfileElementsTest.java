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
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import javax.xml.parsers.DocumentBuilderFactory;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.w3c.dom.Document;
import org.w3c.dom.Element;
import org.w3c.dom.Node;
import org.w3c.dom.NodeList;

/**
 * Derives the elements and attributes a profile allows from its official XML schema, and those its
 * official Schematron marks as not used, and compares them with the lists the writer uses. If the
 * profiles change, the failure shows the new list.
 */
class ProfileElementsTest {

    private static final String XS = "http://www.w3.org/2001/XMLSchema";
    private static final String SCH = "http://purl.oclc.org/dsdl/schematron";
    private static final Pattern INDICATOR = Pattern.compile("ram:ChargeIndicator/udt:Indicator=\"(true|false)\"");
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
    @EnumSource(value = Profile.class, names = {"MINIMUM", "BASIC_WL", "BASIC"})
    void theListOfWhatIsNotUsedIsTheSchematronOfTheProfile(Profile profile) throws Exception {
        Path directory = FacturXValidator.directory(profile);
        Set<String> fromSchematron = notUsed(directory.resolve("FACTUR-X_" + directory.getFileName() + ".sch"));

        assertThat(new TreeSet<>(CiiProfiles.notUsed(profile)))
                .as("profiles/%s-not-used.txt must be:%n%s", profile, String.join("\n", fromSchematron))
                .containsExactlyElementsOf(fromSchematron);
    }

    @ParameterizedTest
    @EnumSource(value = Profile.class, names = {"MINIMUM", "BASIC_WL", "BASIC"})
    void whatIsNotUsedIsNotKept(Profile profile) {
        assertThat(CiiProfiles.notUsed(profile)).isNotEmpty().allSatisfy(path ->
                assertThat(CiiProfiles.keeps(profile, path)).as(path).isFalse());
        assertThat(CiiProfiles.keeps(profile, "rsm:CrossIndustryInvoice")).isTrue();
        assertThat(CiiProfiles.keeps(Profile.EN16931, "anything")).isTrue();
    }

    @ParameterizedTest
    @EnumSource(value = Profile.class, names = {"EN16931", "EXTENDED", "XRECHNUNG"})
    void theLargerProfilesAreNotCutDown(Profile profile) {
        assertThat(CiiProfiles.isRestricted(profile)).isFalse();
    }

    /**
     * The paths that the Schematron reports as "not used in the given context" in every case the
     * writer can produce: a report of an element ({@code true()}) or attribute ({@code @name}) whose
     * context has no condition, or whose only condition is the charge indicator and which holds for
     * every indicator value the Schematron knows in that context (the writer writes only true and
     * false). Reports under other conditions, such as a tax registration with another scheme or a
     * VAT total in a third currency, depend on values; the writer does not produce them.
     */
    private static Set<String> notUsed(Path schematron) throws Exception {
        DocumentBuilderFactory factory = DocumentBuilderFactory.newInstance();
        factory.setNamespaceAware(true);
        Document document = factory.newDocumentBuilder().parse(schematron.toFile());
        NodeList rules = document.getElementsByTagNameNS(SCH, "rule");
        Map<String, Set<String>> indicators = new HashMap<>();
        Map<String, Set<String>> reported = new HashMap<>();
        Map<String, String> prefixes = new HashMap<>();
        Set<String> paths = new TreeSet<>();
        for (int i = 0; i < rules.getLength(); i++) {
            Element rule = (Element) rules.item(i);
            StringBuilder path = new StringBuilder();
            String indicator = null;
            String prefix = null;
            boolean conditional = false;
            for (String step : steps(rule.getAttribute("context"))) {
                int bracket = step.indexOf('[');
                path.append(path.length() == 0 ? "" : "/").append(bracket < 0 ? step : step.substring(0, bracket));
                if (bracket >= 0) {
                    Matcher matcher = INDICATOR.matcher(step.substring(bracket + 1, step.length() - 1).trim());
                    if (matcher.matches() && indicator == null) {
                        indicator = matcher.group(1);
                        prefix = path.toString();
                    } else {
                        conditional = true;
                    }
                }
            }
            if (conditional) {
                continue;
            }
            if (indicator != null) {
                indicators.computeIfAbsent(prefix, key -> new TreeSet<>()).add(indicator);
            }
            for (Node node = rule.getFirstChild(); node != null; node = node.getNextSibling()) {
                if (!(node instanceof Element) || !"report".equals(node.getLocalName())) {
                    continue;
                }
                String test = ((Element) node).getAttribute("test");
                assertThat(test).as("a report of %s", rule.getAttribute("context")).matches("true\\(\\)|@[A-Za-z]+");
                String reportedPath = path + (test.startsWith("@") ? "/" + test : "");
                if (indicator == null) {
                    paths.add(reportedPath);
                } else {
                    reported.computeIfAbsent(reportedPath, key -> new TreeSet<>()).add(indicator);
                    prefixes.put(reportedPath, prefix);
                }
            }
        }
        for (Map.Entry<String, Set<String>> entry : reported.entrySet()) {
            if (entry.getValue().containsAll(indicators.get(prefixes.get(entry.getKey())))) {
                paths.add(entry.getKey());
            }
        }
        return paths;
    }

    /** The steps of an absolute path, split at the slashes outside the conditions. */
    private static List<String> steps(String context) {
        List<String> steps = new ArrayList<>();
        int depth = 0;
        int start = 0;
        for (int i = 0; i <= context.length(); i++) {
            char c = i < context.length() ? context.charAt(i) : '/';
            if (c == '[') {
                depth++;
            } else if (c == ']') {
                depth--;
            } else if (c == '/' && depth == 0) {
                if (i > start) {
                    steps.add(context.substring(start, i));
                }
                start = i + 1;
            }
        }
        return steps;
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
