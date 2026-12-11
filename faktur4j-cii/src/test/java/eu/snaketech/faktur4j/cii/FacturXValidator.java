package eu.snaketech.faktur4j.cii;

import eu.snaketech.faktur4j.core.model.Profile;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.StringReader;
import java.net.URISyntaxException;
import java.net.URL;
import java.nio.file.DirectoryStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import javax.xml.XMLConstants;
import javax.xml.parsers.DocumentBuilderFactory;
import javax.xml.transform.stream.StreamSource;
import javax.xml.validation.Schema;
import javax.xml.validation.SchemaFactory;
import javax.xml.validation.Validator;
import net.sf.saxon.s9api.Processor;
import net.sf.saxon.s9api.SaxonApiException;
import net.sf.saxon.s9api.XdmDestination;
import net.sf.saxon.s9api.XsltExecutable;
import net.sf.saxon.s9api.XsltTransformer;
import org.w3c.dom.Document;
import org.w3c.dom.Element;
import org.w3c.dom.NodeList;
import org.xml.sax.ErrorHandler;
import org.xml.sax.InputSource;
import org.xml.sax.SAXParseException;

/**
 * Checks XML with the official schema and Schematron of a Factur-X 1.09.2 profile, the files in
 * {@code src/test/resources/facturx}. XRECHNUNG is not covered here; the KoSIT validator checks it.
 */
final class FacturXValidator {

    private static final String SVRL = "http://purl.oclc.org/dsdl/svrl";
    private static final Processor SAXON = new Processor(false);
    private static final Map<Profile, Schema> SCHEMAS = new EnumMap<>(Profile.class);
    private static final Map<Profile, XsltExecutable> SCHEMATRONS = new EnumMap<>(Profile.class);

    private FacturXValidator() {
    }

    /** The folder of a profile below src/test/resources/facturx. */
    static Path directory(Profile profile) {
        String name = profile == Profile.BASIC_WL ? "BASIC-WL" : profile.name();
        URL url = FacturXValidator.class.getResource("/facturx/" + name);
        if (url == null || profile == Profile.XRECHNUNG) {
            throw new IllegalArgumentException("No Factur-X files for " + profile);
        }
        try {
            return Paths.get(url.toURI());
        } catch (URISyntaxException e) {
            throw new IllegalStateException(e);
        }
    }

    /**
     * Returns the errors the schema and the Schematron of the profile find: schema errors first, then
     * the failed assertions and the reports of the Schematron that are not warnings, each as
     * "[id] text at location".
     */
    static synchronized List<String> errors(byte[] xml, Profile profile) {
        List<String> errors = schemaErrors(xml, profile);
        if (errors.isEmpty()) {
            errors.addAll(schematronErrors(xml, profile));
        }
        return errors;
    }

    private static List<String> schemaErrors(byte[] xml, Profile profile) {
        List<String> errors = new ArrayList<>();
        try {
            Validator validator = schema(profile).newValidator();
            validator.setErrorHandler(new ErrorHandler() {
                @Override
                public void warning(SAXParseException e) {
                }

                @Override
                public void error(SAXParseException e) {
                    errors.add("XSD line " + e.getLineNumber() + ": " + e.getMessage());
                }

                @Override
                public void fatalError(SAXParseException e) {
                    errors.add("XSD line " + e.getLineNumber() + ": " + e.getMessage());
                }
            });
            validator.validate(new StreamSource(new ByteArrayInputStream(xml)));
        } catch (Exception e) {
            if (errors.isEmpty()) {
                errors.add("XSD: " + e.getMessage());
            }
        }
        return errors;
    }

    /**
     * Returns the identifiers of the warnings of the Schematron of the profile that fail, for an
     * invoice the schema accepts, in order and without repeats.
     */
    static synchronized List<String> warnings(byte[] xml, Profile profile) {
        List<String> ids = new ArrayList<>();
        for (String warning : schematron(xml, profile, true)) {
            String id = warning.substring(1, warning.indexOf(']'));
            if (!ids.contains(id)) {
                ids.add(id);
            }
        }
        return ids;
    }

    private static List<String> schematronErrors(byte[] xml, Profile profile) {
        return schematron(xml, profile, false);
    }

    /**
     * The failed assertions and the successful reports of the Schematron: the warnings, or all
     * others. The Factur-X Schematron reports an element or attribute that the profile marks as not
     * used with a {@code report} rule, without an identifier and without a flag; such a report is an
     * error and is returned as "[report] text at location".
     */
    private static List<String> schematron(byte[] xml, Profile profile, boolean warnings) {
        try {
            XsltTransformer transformer = schematron(profile).load();
            transformer.setSource(new StreamSource(new ByteArrayInputStream(xml), "invoice.xml"));
            XdmDestination report = new XdmDestination();
            transformer.setDestination(report);
            transformer.transform();
            DocumentBuilderFactory factory = DocumentBuilderFactory.newInstance();
            factory.setNamespaceAware(true);
            Document document = factory.newDocumentBuilder()
                    .parse(new InputSource(new StringReader(report.getXdmNode().toString())));
            List<String> errors = new ArrayList<>();
            for (String kind : new String[] {"failed-assert", "successful-report"}) {
                NodeList results = document.getElementsByTagNameNS(SVRL, kind);
                for (int i = 0; i < results.getLength(); i++) {
                    Element result = (Element) results.item(i);
                    if ("warning".equals(result.getAttribute("flag")) == warnings) {
                        String id = result.getAttribute("id");
                        errors.add("[" + (id.isEmpty() ? "report" : id) + "] " + result.getTextContent().trim()
                                .replaceAll("\\s+", " ") + " at " + location(result.getAttribute("location")));
                    }
                }
            }
            return errors;
        } catch (Exception e) {
            throw new IllegalStateException("The Schematron of " + profile + " cannot be run", e);
        }
    }

    /** A location of the report without the namespace conditions, such as /*:CrossIndustryInvoice[1]/... */
    private static String location(String location) {
        return location.replaceAll("\\[namespace-uri\\(\\)='[^']*'\\]", "");
    }

    private static Schema schema(Profile profile) throws IOException, org.xml.sax.SAXException {
        Schema schema = SCHEMAS.get(profile);
        if (schema == null) {
            SchemaFactory factory = SchemaFactory.newInstance(XMLConstants.W3C_XML_SCHEMA_NS_URI);
            schema = factory.newSchema(file(profile, ".xsd", "Factur-X_").toFile());
            SCHEMAS.put(profile, schema);
        }
        return schema;
    }

    private static XsltExecutable schematron(Profile profile) throws IOException, SaxonApiException {
        XsltExecutable executable = SCHEMATRONS.get(profile);
        if (executable == null) {
            executable = SAXON.newXsltCompiler().compile(new StreamSource(file(profile, ".xslt", "").toFile()));
            SCHEMATRONS.put(profile, executable);
        }
        return executable;
    }

    /** The main schema is the one file named like the profile without a data type suffix. */
    private static Path file(Profile profile, String extension, String prefix) throws IOException {
        Path found = null;
        try (DirectoryStream<Path> files = Files.newDirectoryStream(directory(profile), "*" + extension)) {
            for (Path file : files) {
                String name = file.getFileName().toString();
                if (name.startsWith(prefix) && !name.contains("_urn_")) {
                    found = file;
                }
            }
        }
        if (found == null) {
            throw new IOException("No " + extension + " file for " + profile);
        }
        return found;
    }
}
