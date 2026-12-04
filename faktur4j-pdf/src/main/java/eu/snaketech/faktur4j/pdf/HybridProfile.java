package eu.snaketech.faktur4j.pdf;

import eu.snaketech.faktur4j.core.io.InvoiceFormatException;
import eu.snaketech.faktur4j.core.io.XmlElement;
import eu.snaketech.faktur4j.core.io.XmlIo;
import eu.snaketech.faktur4j.core.model.Specification;
import java.io.ByteArrayInputStream;

/**
 * The profiles of ZUGFeRD and Factur-X, as far as embedding in a PDF is concerned.
 *
 * <p>The profile decides the name of the embedded file, the conformance level stated in the
 * metadata of the PDF, and how the PDF relates the file to the visible pages.
 */
public enum HybridProfile {

    /** The MINIMUM profile: not a complete invoice, only the data for booking. */
    MINIMUM("MINIMUM", "urn:factur-x.eu:1p0:minimum", "factur-x.xml", "1.0", "Data"),

    /** The BASIC WL profile: BASIC without the invoice lines, not a complete invoice. */
    BASIC_WL("BASIC WL", "urn:factur-x.eu:1p0:basicwl", "factur-x.xml", "1.0", "Data"),

    /** The BASIC profile: a subset of EN16931. */
    BASIC("BASIC", Specification.EN16931 + "#compliant#urn:factur-x.eu:1p0:basic", "factur-x.xml", "1.0",
            "Alternative"),

    /** The EN 16931 profile: the complete core invoice model, called COMFORT in ZUGFeRD. */
    EN16931("EN 16931", Specification.EN16931, "factur-x.xml", "1.0", "Alternative"),

    /** The EXTENDED profile: EN16931 with extensions. */
    EXTENDED("EXTENDED", Specification.EN16931 + "#conformant#urn:factur-x.eu:1p0:extended", "factur-x.xml",
            "1.0", "Alternative"),

    /** The XRECHNUNG profile of ZUGFeRD: an XRechnung 3.0 invoice inside the PDF. */
    XRECHNUNG("XRECHNUNG", Specification.XRECHNUNG_3_0, "xrechnung.xml", "3.0", "Alternative");

    private final String conformanceLevel;
    private final String specificationIdentifier;
    private final String fileName;
    private final String version;
    private final String relationship;

    HybridProfile(String conformanceLevel, String specificationIdentifier, String fileName, String version,
            String relationship) {
        this.conformanceLevel = conformanceLevel;
        this.specificationIdentifier = specificationIdentifier;
        this.fileName = fileName;
        this.version = version;
        this.relationship = relationship;
    }

    /**
     * Returns the conformance level as the metadata of the PDF states it.
     *
     * @return the conformance level, for example {@code EN 16931}
     */
    public String conformanceLevel() {
        return conformanceLevel;
    }

    /**
     * Returns the specification identifier (BT-24) that invoices of this profile carry.
     *
     * @return the specification identifier
     */
    public String specificationIdentifier() {
        return specificationIdentifier;
    }

    /**
     * Returns the name the invoice has as a file inside the PDF.
     *
     * @return {@code factur-x.xml} or {@code xrechnung.xml}
     */
    public String fileName() {
        return fileName;
    }

    /**
     * Returns the version stated in the metadata of the PDF.
     *
     * @return the version of the Factur-X XML, or of XRechnung for {@link #XRECHNUNG}
     */
    public String version() {
        return version;
    }

    /**
     * Returns how the PDF relates the embedded file to its pages.
     *
     * @return {@code Alternative} if the XML holds the whole invoice, {@code Data} if it holds a part
     */
    public String relationship() {
        return relationship;
    }

    /**
     * Finds the profile for a specification identifier (BT-24).
     *
     * @param specificationIdentifier the specification identifier, or {@code null}
     * @return the profile, or {@code null} if the identifier belongs to none
     */
    public static HybridProfile forSpecification(String specificationIdentifier) {
        if (specificationIdentifier == null) {
            return null;
        }
        String identifier = specificationIdentifier.trim();
        if (Specification.isXRechnung(identifier)) {
            return XRECHNUNG;
        }
        for (HybridProfile profile : values()) {
            if (profile.specificationIdentifier.equals(identifier)) {
                return profile;
            }
        }
        return null;
    }

    /**
     * Finds the profile of an invoice in the Cross Industry Invoice syntax from its specification
     * identifier.
     *
     * @param xml the invoice XML
     * @return the profile
     * @throws InvoiceFormatException if the XML is not a Cross Industry Invoice, or its
     *         specification identifier belongs to no profile
     */
    public static HybridProfile detect(byte[] xml) {
        XmlElement root = crossIndustryInvoice(xml);
        String identifier = root.textAt("ExchangedDocumentContext", "GuidelineSpecifiedDocumentContextParameter",
                "ID");
        HybridProfile profile = forSpecification(identifier);
        if (profile == null) {
            throw new InvoiceFormatException("The specification identifier "
                    + (identifier == null ? "is missing" : "'" + identifier + "' belongs to no profile")
                    + ", so the profile has to be given.");
        }
        return profile;
    }

    /**
     * Parses invoice XML and makes sure it is a Cross Industry Invoice, the only syntax that ZUGFeRD
     * and Factur-X allow inside a PDF.
     */
    static XmlElement crossIndustryInvoice(byte[] xml) {
        XmlElement root = XmlIo.parse(new ByteArrayInputStream(xml));
        if (!"CrossIndustryInvoice".equals(root.localName())) {
            throw new InvoiceFormatException("Only invoices in the Cross Industry Invoice syntax can be "
                    + "embedded in a PDF, but the root element is " + root.localName() + ".");
        }
        return root;
    }
}
