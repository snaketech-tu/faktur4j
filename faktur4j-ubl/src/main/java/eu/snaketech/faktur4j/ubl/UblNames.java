package eu.snaketech.faktur4j.ubl;

import java.util.Arrays;
import java.util.Collections;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;

/** Namespaces and fixed codes of the UBL syntax binding. */
final class UblNames {

    static final String INVOICE = "urn:oasis:names:specification:ubl:schema:xsd:Invoice-2";
    static final String CREDIT_NOTE = "urn:oasis:names:specification:ubl:schema:xsd:CreditNote-2";
    static final String CAC = "urn:oasis:names:specification:ubl:schema:xsd:CommonAggregateComponents-2";
    static final String CBC = "urn:oasis:names:specification:ubl:schema:xsd:CommonBasicComponents-2";

    /** UNTDID 1001 code of an invoiced object identifier (BT-18, BT-128). */
    static final String OBJECT_TYPE = "130";
    /** UNTDID 1001 code that marks the project reference (BT-11) of a credit note. */
    static final String PROJECT_TYPE = "50";
    /** Tax scheme of a VAT identifier (BT-31, BT-48, BT-63) and of the VAT categories. */
    static final String VAT_SCHEME = "VAT";
    /** Tax scheme of a tax registration identifier that is not a VAT identifier (BT-32). */
    static final String TAX_SCHEME = "FC";
    /** Scheme that marks a bank assigned creditor identifier (BT-90) among party identifiers. */
    static final String SEPA_SCHEME = "SEPA";
    /** Order reference of an invoice that names a sales order but no purchase order. */
    static final String NO_ORDER = "NA";

    /** The invoice type codes (BT-3) that UBL writes as a CreditNote document. */
    static final Set<String> CREDIT_NOTE_TYPES = Collections.unmodifiableSet(new HashSet<String>(Arrays.asList(
            "81", "83", "261", "262", "296", "308", "381", "396", "420", "458", "532")));

    private UblNames() {
    }

    /** Returns the prefixes of a document whose root element is in the given namespace. */
    static Map<String, String> namespaces(String root) {
        Map<String, String> namespaces = new LinkedHashMap<String, String>();
        namespaces.put("", root);
        namespaces.put("cac", CAC);
        namespaces.put("cbc", CBC);
        return namespaces;
    }
}
