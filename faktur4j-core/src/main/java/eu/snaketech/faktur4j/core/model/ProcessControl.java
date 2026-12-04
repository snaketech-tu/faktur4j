package eu.snaketech.faktur4j.core.model;

import java.util.Objects;

/**
 * The process control: the specification the invoice follows and its business process.
 *
 * <p>Business group BG-2 of EN16931-1. Instances are immutable and thread-safe.
 */
public final class ProcessControl extends ModelObject {

    private static final String[] NAMES = {
        "specificationIdentifier", "businessProcessType"
    };

    private final String specificationIdentifier;
    private final String businessProcessType;

    private ProcessControl(String specificationIdentifier, String businessProcessType) {
        this.specificationIdentifier = specificationIdentifier;
        this.businessProcessType = businessProcessType;
    }

    /**
     * Creates a process control without a business process type.
     *
     * @param specificationIdentifier the specification identifier
     * @return the process control
     * @throws NullPointerException if the specification identifier is {@code null}
     */
    public static ProcessControl of(String specificationIdentifier) {
        return of(specificationIdentifier, null);
    }

    /**
     * Creates a process control.
     *
     * @param specificationIdentifier the specification identifier
     * @param businessProcessType the business process type, or {@code null}
     * @return the process control
     * @throws NullPointerException if the specification identifier is {@code null}
     */
    public static ProcessControl of(String specificationIdentifier, String businessProcessType) {
        Objects.requireNonNull(specificationIdentifier,
                "Specification identifier must not be null");
        return new ProcessControl(specificationIdentifier, businessProcessType);
    }

    /**
     * Returns the specification identifier (BT-24, 1..1).
     *
     * <p>Identifies the specification, profile or extension the invoice complies with, for example
     * {@code "urn:cen.eu:en16931:2017"}.
     *
     * @return the specification identifier, never {@code null}
     */
    public String specificationIdentifier() {
        return specificationIdentifier;
    }

    /**
     * Returns the business process type (BT-23, 0..1).
     *
     * @return the business process type, or {@code null} if it is not set
     */
    public String businessProcessType() {
        return businessProcessType;
    }

    @Override
    Object[] values() {
        return new Object[] {specificationIdentifier, businessProcessType};
    }

    @Override
    String[] names() {
        return NAMES;
    }
}
