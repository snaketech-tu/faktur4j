package eu.snaketech.faktur4j.core.model;

/**
 * The value added tax point date code (BT-8): the event on which the VAT becomes accountable.
 *
 * <p>EN16931 takes the codes from UNTDID 2005. The CII syntax writes the same events as UNTDID 2475
 * codes, so each constant knows both.
 */
public enum VatPointDateCode {

    /** The VAT becomes accountable on the invoice issue date. */
    INVOICE_DATE("3", "5"),

    /** The VAT becomes accountable on the delivery date. */
    DELIVERY_DATE("35", "29"),

    /** The VAT becomes accountable on the date the payment is received. */
    PAYMENT_DATE("432", "72");

    private final String untdid2005;
    private final String untdid2475;

    VatPointDateCode(String untdid2005, String untdid2475) {
        this.untdid2005 = untdid2005;
        this.untdid2475 = untdid2475;
    }

    /**
     * Returns the UNTDID 2005 code, as EN16931 and the UBL syntax use it.
     *
     * @return the code, for example {@code "3"} for the invoice date
     */
    public String untdid2005Code() {
        return untdid2005;
    }

    /**
     * Returns the UNTDID 2475 code, as the CII syntax uses it.
     *
     * @return the code, for example {@code "5"} for the invoice date
     */
    public String untdid2475Code() {
        return untdid2475;
    }

    /**
     * Returns the constant for a UNTDID 2005 code.
     *
     * @param code the code, for example {@code "3"}
     * @return the constant, or {@code null} if EN16931 does not allow the code in BT-8
     */
    public static VatPointDateCode fromUntdid2005(String code) {
        for (VatPointDateCode value : values()) {
            if (value.untdid2005.equals(code)) {
                return value;
            }
        }
        return null;
    }

    /**
     * Returns the constant for a UNTDID 2475 code.
     *
     * @param code the code, for example {@code "5"}
     * @return the constant, or {@code null} if the code stands for none of the three events
     */
    public static VatPointDateCode fromUntdid2475(String code) {
        for (VatPointDateCode value : values()) {
            if (value.untdid2475.equals(code)) {
                return value;
            }
        }
        return null;
    }
}
