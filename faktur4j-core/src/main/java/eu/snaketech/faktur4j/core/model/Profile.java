package eu.snaketech.faktur4j.core.model;

/**
 * The profiles of Factur-X and ZUGFeRD, and XRechnung as the profile that ZUGFeRD calls XRECHNUNG.
 *
 * <p>A profile is a set of business terms that an invoice in the Cross Industry Invoice syntax may
 * hold, named by the specification identifier (BT-24) of the invoice. From the smallest to the
 * largest:
 *
 * <ul>
 *   <li>{@link #MINIMUM} and {@link #BASIC_WL} carry the data for booking, without invoice lines.
 *       They are not complete invoices in the sense of EN16931; in Germany they do not count as
 *       electronic invoices.
 *   <li>{@link #BASIC} is a subset of EN16931 with invoice lines.
 *   <li>{@link #EN16931} is the complete core invoice model, called COMFORT in ZUGFeRD 1.
 *   <li>{@link #EXTENDED} is EN16931 with further business terms. Of those, this library models
 *       sub-lines (BT-X-8, BT-X-304) and logistics service charges (BT-X-271 to BT-X-274).
 *   <li>{@link #XRECHNUNG} is XRechnung 3.0, the German CIUS of EN16931.
 * </ul>
 */
public enum Profile {

    /** The MINIMUM profile: the data for booking, no invoice lines. */
    MINIMUM(Specification.FACTUR_X_MINIMUM, false, "urn:zugferd.de:2p0:minimum"),

    /** The BASIC WL profile: BASIC without the invoice lines. */
    BASIC_WL(Specification.FACTUR_X_BASIC_WL, false, "urn:zugferd.de:2p0:basicwl"),

    /** The BASIC profile: a subset of EN16931. */
    BASIC(Specification.FACTUR_X_BASIC, true, Specification.EN16931 + "#compliant#urn:zugferd.de:2p0:basic"),

    /** The EN 16931 profile: the complete core invoice model. */
    EN16931(Specification.EN16931, true, null),

    /** The EXTENDED profile: EN16931 with further business terms. */
    EXTENDED(Specification.FACTUR_X_EXTENDED, true,
            Specification.EN16931 + "#conformant#urn:zugferd.de:2p0:extended"),

    /** XRechnung 3.0, the XRECHNUNG profile of ZUGFeRD. */
    XRECHNUNG(Specification.XRECHNUNG_3_0, true, null);

    private final String specificationIdentifier;
    private final boolean complete;
    /** The identifier of ZUGFeRD 2.0, which Factur-X and ZUGFeRD still accept. */
    private final String zugferd20Identifier;

    Profile(String specificationIdentifier, boolean complete, String zugferd20Identifier) {
        this.specificationIdentifier = specificationIdentifier;
        this.complete = complete;
        this.zugferd20Identifier = zugferd20Identifier;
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
     * Tells whether invoices of this profile are complete invoices in the sense of EN16931, with
     * invoice lines.
     *
     * @return {@code false} for {@link #MINIMUM} and {@link #BASIC_WL}
     */
    public boolean isCompleteInvoice() {
        return complete;
    }

    /**
     * Finds the profile for a specification identifier (BT-24). Every version of XRechnung, with
     * or without its extension, counts as {@link #XRECHNUNG}, and the identifiers of ZUGFeRD 2.0
     * ({@code urn:zugferd.de:2p0:...}), which the current schemas still accept, count as the
     * profile of the same name.
     *
     * @param specificationIdentifier the specification identifier, or {@code null}
     * @return the profile, or {@code null} if the identifier belongs to none
     */
    public static Profile forSpecification(String specificationIdentifier) {
        if (specificationIdentifier == null) {
            return null;
        }
        String identifier = specificationIdentifier.trim();
        if (Specification.isXRechnung(identifier)) {
            return XRECHNUNG;
        }
        for (Profile profile : values()) {
            if (profile.specificationIdentifier.equals(identifier) || identifier.equals(profile.zugferd20Identifier)) {
                return profile;
            }
        }
        return null;
    }

    /**
     * Finds the profile that an invoice names in its specification identifier (BT-24).
     *
     * @param invoice the invoice
     * @return the profile, or {@code null} if the invoice has no specification identifier or one
     *         that belongs to no profile
     * @throws NullPointerException if the invoice is {@code null}
     */
    public static Profile of(Invoice invoice) {
        ProcessControl control = invoice.processControl();
        return control == null ? null : forSpecification(control.specificationIdentifier());
    }

    /**
     * Tells whether an invoice uses terms that only the profile {@link #EXTENDED} has: line
     * subtypes (BT-X-8), parent lines (BT-X-304) or logistics service charges (BT-X-271 to
     * BT-X-274). Such an invoice can be written only as CII in the profile EXTENDED.
     *
     * @param invoice the invoice
     * @return {@code true} if the invoice uses one of these terms
     * @throws NullPointerException if the invoice is {@code null}
     */
    public static boolean needsExtended(Invoice invoice) {
        if (!invoice.logisticsServiceCharges().isEmpty()) {
            return true;
        }
        for (InvoiceLine line : invoice.lines()) {
            if (line.subtype() != null || line.parentIdentifier() != null) {
                return true;
            }
        }
        return false;
    }
}
