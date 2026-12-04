package eu.snaketech.faktur4j.core.model;

import eu.snaketech.faktur4j.core.codes.CodeLists;
import java.util.Objects;

/**
 * A VAT category code (BT-95, BT-102, BT-118, BT-151): a code from the subset of UNTDID 5305 that
 * EN16931 allows.
 *
 * <p>The constants are the nine categories of EN16931. {@link #of(String)} also accepts any other
 * code, so that an invoice that uses a code unknown to this library can still be read. The
 * business rules report such a code.
 *
 * <p>Instances are immutable and thread-safe. Two categories are equal if their codes are equal.
 */
public final class VatCategory {

    /** S: standard rate. */
    public static final VatCategory STANDARD_RATE = new VatCategory("S", true);

    /** Z: zero rated goods. */
    public static final VatCategory ZERO_RATED = new VatCategory("Z", true);

    /** E: exempt from VAT. */
    public static final VatCategory EXEMPT = new VatCategory("E", true);

    /** AE: VAT reverse charge. */
    public static final VatCategory REVERSE_CHARGE = new VatCategory("AE", true);

    /** K: VAT exempt for an intra-community supply of goods and services. */
    public static final VatCategory INTRA_COMMUNITY_SUPPLY = new VatCategory("K", true);

    /** G: free export item, VAT not charged. */
    public static final VatCategory EXPORT = new VatCategory("G", true);

    /** O: services outside the scope of VAT. */
    public static final VatCategory NOT_SUBJECT_TO_VAT = new VatCategory("O", true);

    /** L: Canary Islands general indirect tax (IGIC). */
    public static final VatCategory CANARY_ISLANDS = new VatCategory("L", true);

    /** M: tax for production, services and importation in Ceuta and Melilla (IPSI). */
    public static final VatCategory CEUTA_MELILLA = new VatCategory("M", true);

    private static final VatCategory[] KNOWN = {
        STANDARD_RATE, ZERO_RATED, EXEMPT, REVERSE_CHARGE, INTRA_COMMUNITY_SUPPLY, EXPORT,
        NOT_SUBJECT_TO_VAT, CANARY_ISLANDS, CEUTA_MELILLA
    };

    private final String code;
    private final boolean known;

    private VatCategory(String code, boolean known) {
        this.code = code;
        this.known = known;
    }

    /**
     * Returns the category for a code.
     *
     * @param code the code, for example {@code "S"}
     * @return the constant for a known code, otherwise a category that holds the code
     * @throws NullPointerException if the code is {@code null}
     * @throws IllegalArgumentException if the code is empty
     */
    public static VatCategory of(String code) {
        Objects.requireNonNull(code, "VAT category code must not be null");
        for (VatCategory known : KNOWN) {
            if (known.code.equals(code)) {
                return known;
            }
        }
        if (code.isEmpty()) {
            throw new IllegalArgumentException("VAT category code must not be empty");
        }
        return new VatCategory(code, false);
    }

    /**
     * Returns the code.
     *
     * @return the code, for example {@code "S"}
     */
    public String code() {
        return code;
    }

    /**
     * Tells whether the code is one of the nine categories of EN16931.
     *
     * @return {@code true} for the constants of this class
     */
    public boolean isKnown() {
        return known;
    }

    /**
     * Returns the name of a known category, as {@link CodeLists#UNTDID_5305} gives it.
     *
     * @return the name, for example {@code "Standard rate"}, or {@code null} for an unknown code
     */
    public String name() {
        return known ? CodeLists.UNTDID_5305.nameOf(code) : null;
    }

    @Override
    public boolean equals(Object obj) {
        return obj instanceof VatCategory && code.equals(((VatCategory) obj).code);
    }

    @Override
    public int hashCode() {
        return code.hashCode();
    }

    /**
     * Returns the code.
     *
     * @return the code, for example {@code "S"}
     */
    @Override
    public String toString() {
        return code;
    }
}
