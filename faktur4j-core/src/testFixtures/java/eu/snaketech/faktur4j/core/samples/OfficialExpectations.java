package eu.snaketech.faktur4j.core.samples;

import java.util.Collections;
import java.util.HashMap;
import java.util.Map;

/**
 * What the official validators do with the violating invoice of a {@link RuleCase} where they do
 * not simply report the same rule.
 *
 * <p>By default a violating invoice, written as XML, is refused by the official validator for the
 * same rule, or by the XML schema when the term the rule asks for is required there as well. This
 * class lists every case where that is not so, with the reason; the tests fail if a listed case
 * starts to behave as the default, so that the list stays true.
 *
 * <p>An expectation has one of four forms:
 *
 * <ul>
 *   <li>{@code accepted: reason}: the official validator accepts the invoice, faktur4j does not.
 *   <li>{@code warns A B: reason}: the official validator accepts the invoice, but reports the rules A
 *       and B as warnings.
 *   <li>{@code rules A B: reason}: the official validator refuses it, but for the rules A and B.
 *   <li>{@code rejected: reason}: the official validator refuses it without naming a rule.
 * </ul>
 */
public final class OfficialExpectations {

    private static final String BLANK = "the official rule only asks that the element exists; faktur4j also counts "
            + "a text of white space only as missing";
    private static final String EMPTY_PERIOD = "a period without dates has nothing to write, so the writers leave "
            + "it out; faktur4j reports the empty period of the model";
    private static final String CII_08 = "the official CII rule iterates over ../ram:RateApplicablePercent, which "
            + "never exists, so it never fails; the UBL rule and faktur4j check the taxable amount";
    private static final String CII_09 = "the official CII rule is test=\"true()\"; the wrong tax amount is caught by "
            + "the totals";

    private static final Map<String, String> FACTUR_X;
    private static final Map<String, String> KOSIT;

    static {
        Map<String, String> facturX = new HashMap<>();
        facturX.put("EN16931_BR-55", "accepted: " + BLANK);
        facturX.put("EN16931_BR-52", "accepted: " + BLANK);
        facturX.put("EXTENDED_BR-FXEXT-BR-54-1", "accepted: " + BLANK);
        facturX.put("EXTENDED_BR-FXEXT-01", "accepted: " + BLANK);
        facturX.put("EN16931_BR-CO-19", "accepted: " + EMPTY_PERIOD);
        facturX.put("EN16931_BR-CO-20", "accepted: " + EMPTY_PERIOD);
        facturX.put("EN16931_BR-17", "accepted: the official CII rule compares the payee with "
                + "../ram:SellerTradeParty, a path that never exists below the settlement, so it never compares "
                + "the names; the UBL rules (UBL-SR-19 to 21) and faktur4j do");
        facturX.put("EN16931_BR-61", "rules CII-SR-470: the official BR-61 only looks at a payment account that "
                + "exists; CII-SR-470 asks for the account itself");
        for (String rule : new String[] {"EN16931_BR-IP-08", "EN16931_BR-IG-08", "BASIC_BR-AF-08",
            "BASIC_BR-AG-08"}) {
            facturX.put(rule, "accepted: " + CII_08);
        }
        for (String rule : new String[] {"EN16931_BR-IP-09", "EN16931_BR-IG-09", "BASIC_BR-AF-09",
            "BASIC_BR-AG-09"}) {
            facturX.put(rule, "rules BR-CO-14 BR-CO-17: " + CII_09);
        }
        facturX.put("EN16931_BR-01", "accepted: the writer always writes the specification identifier of the "
                + "profile it writes, so the file has one");
        // Keys ending in ".pass" are about the passing invoice of a case.
        for (String rule : new String[] {"EN16931_BR-B-01", "EN16931_BR-B-02"}) {
            facturX.put(rule + ".pass", "rules FX-SCH-A-000587 FX-SCH-A-000619: the Factur-X Schematron of EN16931 "
                    + "leaves the split payment (B) out of its VAT categories, the CEN artefacts and EXTENDED have it");
        }
        facturX.put("EN16931_PROFILE-01", "rejected: the writer refuses EXTENDED terms in another profile");
        FACTUR_X = Collections.unmodifiableMap(facturX);

        Map<String, String> kosit = new HashMap<>();
        for (String syntax : new String[] {"cii", "ubl"}) {
            kosit.put("EN16931_BR-01." + syntax, "rejected: without a specification identifier no scenario of the "
                    + "validator matches");
            kosit.put("EN16931_BR-CO-19." + syntax, "accepted: " + EMPTY_PERIOD);
            kosit.put("EN16931_BR-CO-20." + syntax, "accepted: " + EMPTY_PERIOD);
            kosit.put("EN16931_PROFILE-01." + syntax, "rejected: the writer refuses EXTENDED terms in another profile");
            kosit.put("XRECHNUNG_PROFILE-01." + syntax, "rejected: the writer refuses EXTENDED terms in another "
                    + "profile");
            kosit.put("EN16931_BR-CL-21." + syntax, "warns BR-CL-21: the XRechnung configuration of the validator "
                    + "lowers BR-CL-21 to a warning");
            for (String rule : new String[] {"BR-CL-21", "BR-CL-23"}) {
                kosit.put("XRECHNUNG_" + rule + "." + syntax, "warns " + rule + ": the XRechnung configuration of the "
                        + "validator lowers " + rule + " to a warning; the report still says error");
            }
            kosit.put("XRECHNUNG_BR-DE-21." + syntax, "accepted: an invoice with the identifier of EN16931 gets the "
                    + "scenario of EN16931, without the rules of XRechnung");
        }
        kosit.put("EN16931_BR-17.ubl", "rules UBL-SR-19 UBL-SR-20 UBL-SR-21: in UBL a payee with the seller's name "
                + "counts as the seller");
        kosit.put("EN16931_BR-51.ubl", "warns BR-51: the official UBL rule is a warning, the CII rule (in "
                + "Factur-X too) and faktur4j treat a full card number as an error");
        kosit.put("EN16931_BR-55.ubl", "rules PEPPOL-EN16931-R008: the blank number is written as an element "
                + "without content, which XRechnung forbids");
        kosit.put("EN16931_BR-61.cii", "rules BR-DE-23-a CII-SR-470: the official BR-61 only looks at a payment "
                + "account that exists; CII-SR-470 asks for the account itself");
        kosit.put("EN16931_BR-IP-08.cii", "accepted: " + CII_08);
        kosit.put("EN16931_BR-IG-08.cii", "accepted: " + CII_08);
        kosit.put("EN16931_BR-IP-09.cii", "rules BR-CO-14: " + CII_09);
        kosit.put("EN16931_BR-IG-09.cii", "rules BR-CO-14: " + CII_09);
        kosit.put("EN16931_BR-IP-05.ubl", "rules BR-AF-08: the official UBL rule allows a line rate of zero for "
                + "IGIC, the CII rule and faktur4j do not; the line then counts towards no breakdown");
        kosit.put("EN16931_BR-O-01.cii", "rules BR-CO-18: without its only breakdown the invoice has none, and the "
                + "official CII rule BR-O-01 is checked on a breakdown");
        KOSIT = Collections.unmodifiableMap(kosit);
    }

    private OfficialExpectations() {
    }

    /**
     * Returns the expectation for the violating invoice of a case written for the Factur-X
     * Schematron of its profile.
     *
     * @param caseName {@link RuleCase#name()}, with {@code .pass} for the passing invoice
     * @return the expectation, or {@code null} for the default
     */
    public static String facturX(String caseName) {
        return FACTUR_X.get(caseName);
    }

    /** All Factur-X expectations, by case name. */
    public static Map<String, String> facturX() {
        return FACTUR_X;
    }

    /**
     * Returns the expectation for the violating invoice of a case checked by the KoSIT validator.
     *
     * @param caseName {@link RuleCase#name()}
     * @param syntax {@code cii} or {@code ubl}
     * @return the expectation, or {@code null} for the default
     */
    public static String kosit(String caseName, String syntax) {
        return KOSIT.get(caseName + "." + syntax);
    }

    /**
     * Returns the name the official artefacts give to a rule of faktur4j: BR-AF for the IGIC rules
     * (category L) and BR-AG for the IPSI rules (category M), which faktur4j calls BR-IP and BR-IG.
     *
     * @param ruleId a rule identifier of faktur4j
     * @return the official identifier
     */
    public static String officialName(String ruleId) {
        if (ruleId.startsWith("BR-IP-")) {
            return "BR-AF-" + ruleId.substring(6);
        }
        if (ruleId.startsWith("BR-IG-")) {
            return "BR-AG-" + ruleId.substring(6);
        }
        return ruleId;
    }
}
