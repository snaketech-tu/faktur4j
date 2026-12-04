package eu.snaketech.faktur4j.cii;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;

/** Namespaces and fixed codes of the CII syntax binding. */
final class CiiNames {

    static final String RSM = "urn:un:unece:uncefact:data:standard:CrossIndustryInvoice:100";
    static final String RAM = "urn:un:unece:uncefact:data:standard:ReusableAggregateBusinessInformationEntity:100";
    static final String QDT = "urn:un:unece:uncefact:data:standard:QualifiedDataType:100";
    static final String UDT = "urn:un:unece:uncefact:data:standard:UnqualifiedDataType:100";

    static final Map<String, String> NAMESPACES;

    /** The date format code for CCYYMMDD. */
    static final String DATE_FORMAT = "102";
    /** UNTDID 1001 code of a tender or lot reference (BT-17). */
    static final String TENDER_TYPE = "50";
    /** UNTDID 1001 code of an invoiced object identifier (BT-18, BT-128). */
    static final String OBJECT_TYPE = "130";
    /** UNTDID 1001 code of an additional supporting document (BG-24). */
    static final String SUPPORTING_TYPE = "916";
    /** Scheme of a VAT identifier in a tax registration. */
    static final String VAT_SCHEME = "VA";
    /** Scheme of a tax registration identifier (BT-32). */
    static final String TAX_SCHEME = "FC";

    /** Scheme that marks a bank assigned creditor identifier (BT-90) among party identifiers. */
    static final String SEPA_SCHEME = "SEPA";

    static {
        Map<String, String> namespaces = new LinkedHashMap<>();
        namespaces.put("rsm", RSM);
        namespaces.put("ram", RAM);
        namespaces.put("qdt", QDT);
        namespaces.put("udt", UDT);
        NAMESPACES = Collections.unmodifiableMap(namespaces);
    }

    private CiiNames() {
    }
}
