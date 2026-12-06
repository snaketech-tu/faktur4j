package eu.snaketech.faktur4j.core.model;

/**
 * Well-known specification identifiers (BT-24) and business process types (BT-23).
 *
 * <p>The specification identifier tells the receiver which rules an invoice follows. Any other
 * identifier can be used as well; these constants only save looking the common ones up.
 */
public final class Specification {

    /** The EN16931 core invoice model, also used by the EN 16931 profile of ZUGFeRD and Factur-X. */
    public static final String EN16931 = "urn:cen.eu:en16931:2017";

    /** XRechnung 3.0, the German CIUS of EN16931. */
    public static final String XRECHNUNG_3_0 = EN16931 + "#compliant#urn:xeinkauf.de:kosit:xrechnung_3.0";

    /** XRechnung 3.0 with the XRechnung extension. */
    public static final String XRECHNUNG_3_0_EXTENSION =
            XRECHNUNG_3_0 + "#conformant#urn:xeinkauf.de:kosit:extension:xrechnung_3.0";

    /**
     * XRechnung 3.0 for clean vehicles (CVD 0.9): an invoice that reports the purchase of road
     * vehicles under the Clean Vehicles Directive (EU) 2019/1161.
     */
    public static final String XRECHNUNG_3_0_CVD = XRECHNUNG_3_0 + "#compliant#urn:xeinkauf.de:kosit:xrechnung:cvd_0.9";

    /**
     * The MINIMUM profile of Factur-X and ZUGFeRD. Its invoices are not complete invoices in the
     * sense of EN16931: they carry the data for booking only, and the PDF is the invoice.
     */
    public static final String FACTUR_X_MINIMUM = "urn:factur-x.eu:1p0:minimum";

    /**
     * The BASIC WL profile of Factur-X and ZUGFeRD: the header of the BASIC profile without invoice
     * lines. Like MINIMUM, it is not a complete invoice in the sense of EN16931.
     */
    public static final String FACTUR_X_BASIC_WL = "urn:factur-x.eu:1p0:basicwl";

    /** The BASIC profile of Factur-X and ZUGFeRD, a subset of EN16931. */
    public static final String FACTUR_X_BASIC = EN16931 + "#compliant#urn:factur-x.eu:1p0:basic";

    /** The EXTENDED profile of Factur-X and ZUGFeRD, EN16931 with further business terms. */
    public static final String FACTUR_X_EXTENDED = EN16931 + "#conformant#urn:factur-x.eu:1p0:extended";

    /** Peppol BIS Billing 3.0. */
    public static final String PEPPOL_BIS_BILLING_3 =
            EN16931 + "#compliant#urn:fdc:peppol.eu:2017:poacc:billing:3.0";

    /** The Peppol billing process, the usual business process type of XRechnung and Peppol invoices. */
    public static final String PEPPOL_BILLING_PROCESS = "urn:fdc:peppol.eu:2017:poacc:billing:01:1.0";

    private Specification() {
    }

    /**
     * Tells whether a specification identifier names a version of XRechnung.
     *
     * @param specificationIdentifier the specification identifier, or {@code null}
     * @return {@code true} for XRechnung, also with its extension or for clean vehicles
     */
    public static boolean isXRechnung(String specificationIdentifier) {
        return specificationIdentifier != null
                && specificationIdentifier.contains("urn:xeinkauf.de:kosit:xrechnung_");
    }
}
