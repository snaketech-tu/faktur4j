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
     * @return {@code true} for XRechnung with or without its extension
     */
    public static boolean isXRechnung(String specificationIdentifier) {
        return specificationIdentifier != null
                && specificationIdentifier.contains("urn:xeinkauf.de:kosit:xrechnung_");
    }
}
