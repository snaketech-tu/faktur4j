package eu.snaketech.faktur4j.core.rules;

/**
 * How serious an {@link Issue} is.
 */
public enum Severity {

    /** The invoice breaks a rule and is not valid. */
    ERROR,

    /** The invoice is valid, but something looks wrong. */
    WARNING
}
