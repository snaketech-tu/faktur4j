package eu.snaketech.faktur4j.core.model;

/**
 * The XML syntax an invoice is written in or was read from. A few official rules exist in one
 * syntax only, such as the rules on the sub-lines of the XRechnung extension, and a few differ
 * between the CEN artefacts for CII and UBL, such as BR-CO-15 without a VAT total; tell the business
 * rules the syntax with {@code BusinessRules.check(Invoice, Syntax)} to check those exactly as the
 * official artefacts of that syntax do.
 */
public enum Syntax {

    /** UN/CEFACT Cross Industry Invoice (D16B), used by Factur-X, ZUGFeRD and XRechnung. */
    CII,

    /** OASIS UBL 2.1, used by EN16931 and XRechnung. */
    UBL
}
