# Business rules: what faktur4j checks and how it is tested

Every business rule of the official validation artefacts, and what faktur4j does with it. The artefacts are the CEN Schematron of EN 16931 for CII and UBL and the XRechnung 3.0.2 Schematron (both from the KoSIT configuration pinned in `gradle/kosit.properties`), and the Schematron of the five Factur-X 1.09.2 profiles in `faktur4j-cii/src/test/resources/facturx`.

## How the rules are tested

- **One case per rule.** `RuleCases` (core test fixtures) holds, for every rule faktur4j reports, an invoice that keeps the rule and one that breaks it with a single change. `EveryRuleTest` checks that the first has no issue of the rule and no error at all, and that the second reports exactly that rule with its severity. It also fails when a rule in the code has no case, or when a check reports a rule that has none.
- **Against the official Factur-X Schematron.** `OfficialRuleCasesTest` writes both invoices of every EN16931, BASIC and EXTENDED case as CII and runs the official schema and Schematron of the profile on them: the first must be accepted, the second refused for the same rule.
- **Against the KoSIT validator.** The tests write both invoices of every EN16931 and XRechnung case as CII and as UBL; the task `kositRuleCases` runs the KoSIT validator with the official XRechnung configuration on them in CI and fails on any disagreement.
- **Code lists.** The code list rules take their codes from `en16931-code-lists.properties`, which is written from the CEN artefacts; the task `checkEn16931CodeLists` fails in CI when the file no longer matches them.
- Where an official validator does not report the same rule, `OfficialExpectations` says what it does instead and why. The tests fail when such a case starts to behave as the default, so the list stays true. These differences are listed [below](#differences-from-the-official-artefacts).

Run them with `./gradlew test` (and `./gradlew kositRuleCases :faktur4j-cii:checkEn16931CodeLists` for the KoSIT part, which downloads the pinned configuration).

## Summary

| Status | Rules | Meaning |
|---|---|---|
| Tested | 282 | Implemented, with a passing and a violating case, checked against the official validators |
| Model | 26 | The model cannot hold an invoice that breaks the rule |
| Writer | 13 | A rule on the XML itself; the writers never write what it forbids, and the official validators check every written test invoice |
| Not checkable | 4 | The rule needs a human; the official artefacts never fail it either |
| **Not implemented** | 44 | See [the list below](#rules-that-are-not-implemented) |
| Total | 369 | Rules of the official artefacts, without the syntax rules |

Besides these, faktur4j reports **PROFILE-01**, a rule of its own (tested for EN16931 and XRechnung): an invoice uses terms that only EXTENDED has. It is an error for the Factur-X profiles, whose schemas refuse such terms, and a warning for XRechnung.

The syntax rules (CII-SR, CII-DT, UBL-SR, UBL-CR, UBL-DT, FX-SCH-A) check the XML itself, such as the order of elements or the format of a date. They are not business rules of the model: the writers produce XML that keeps them, and every test invoice the writers produce is checked by the official schema and Schematron, both by the Factur-X tests and by the KoSIT validator in CI.

## Rules that are not implemented

These rules of the official artefacts are not checked by faktur4j. An invoice that breaks one of them passes `BusinessRules`, but the official validators refuse it (or warn).

| Rules | Severity | Why |
|---|---|---|
| BR-DE-CVD-01, BR-DE-CVD-02, BR-DE-CVD-03, BR-DE-CVD-04, BR-DE-CVD-05, BR-DE-CVD-06-a, BR-DE-CVD-06-b, BR-TMP-CVD-01 | error | XRechnung extension for the Clean Vehicles Directive (CVD); faktur4j does not model its terms. Only for invoices that declare the CVD extension. |
| BR-DEX-01 to BR-DEX-15 (15 rules) | error, warning | XRechnung extension (third party payments, sub-invoice lines, ...); faktur4j does not model its terms. Only for invoices that declare the extension. |
| BR-FXEXT-02 | error | Needs the line note subject code (BT-X-10), which faktur4j does not model. |
| BR-FXEXT-03 | error | Names EXTENDED parties (line ship-to, sales agent, buyer agent, ...) that faktur4j does not model. |
| BR-FXEXT-04 | warning | Needs the code of a product characteristic (UNTDED 6313), which faktur4j does not model. |
| BR-FXEXT-AE-08ini to BR-FXEXT-Z-08rev (18 rules) | warning | Warnings of EXTENDED that recompute the taxable amount of a breakdown in two more ways than the error BR-FXEXT-..-08b, which faktur4j checks. |

## Differences from the official artefacts

Each of these is a test expectation in `OfficialExpectations`, so a change in faktur4j or in the artefacts shows up as a failing test.

### Where faktur4j is stricter on purpose

- **Blank values** (BR-52, BR-55, BR-FXEXT-BR-54-1, BR-FXEXT-01): faktur4j counts a value of white space only as missing. The official rules only ask that the element exists.
- **Empty periods** (BR-CO-19, BR-CO-20): faktur4j reports an invoicing period without dates; the writers leave such a period out, so the XML passes.
- **BR-61**: the official rule only looks at a payment account that exists; faktur4j reports a credit transfer without an account as BR-61, the official CII artefacts as CII-SR-470 (and BR-DE-23-a for XRechnung).
- **BR-51** (full card number): an error in faktur4j and in the CEN CII artefact (and so in Factur-X); the CEN UBL artefact makes it a warning.
- **Category B in BASIC and BASIC WL**: the Factur-X Schematron of these profiles (and of EN16931) leaves the split payment (B) out of its VAT categories; faktur4j refuses it in BASIC and BASIC WL (BR-CL-17, BR-CL-18). For EN16931 it follows the CEN artefacts, which allow B, because EN16931 is also used for UBL and plain CII.

### Where the official artefacts are wrong or weaker

- **BR-17** (CEN CII): compares the payee with `../ram:SellerTradeParty`, a path that never exists below the settlement, so it never fails. The UBL rules and faktur4j compare the names.
- **BR-AF-08, BR-AG-08** (CEN CII, Factur-X): iterate over `../ram:RateApplicablePercent`, which never exists, so they never fail. The UBL rules and faktur4j check the taxable amount.
- **BR-AF-09, BR-AG-09** (CEN CII, Factur-X): the test is `true()`. A wrong tax amount is still caught by BR-CO-14 (and BR-CO-17).
- **BR-AF-05** (CEN UBL): allows a line rate of zero for IGIC, while the CII rule and faktur4j require a rate above zero.
- **BR-O-01** (CEN CII): is checked on a breakdown, so an invoice without its only breakdown is refused for BR-CO-18 instead.
- **Code lists of CII and UBL differ** in a few codes: AN (CII) and SS (UBL) as country codes (BR-CL-14, BR-CL-15), SEPA as a party identifier scheme (UBL, BR-CL-10), and 18 more note subject codes in CII (BR-CL-08). faktur4j accepts what either artefact accepts.

### Where the validators apply other settings

- **BR-CL-21 and BR-CL-23** for XRechnung: the KoSIT configuration lowers both to warnings, and faktur4j does the same for `Profile.XRECHNUNG`. For EN16931 they stay errors.
- **BR-DE-21**: KoSIT gives an invoice with the identifier of EN16931 the EN16931 scenario, without the XRechnung rules, so the KoSIT check of this case accepts it.
- **BR-01**: the KoSIT validator finds no scenario without a specification identifier, and the Factur-X writer always writes the identifier of its profile.

### Names

The rules for the Canary Islands (category L) and for Ceuta and Melilla (category M) are BR-AF and BR-AG in the current artefacts. faktur4j reports them as BR-IP and BR-IG for EN16931 and XRechnung, after the rule texts of EN 16931-1, and as BR-AF and BR-AG for the Factur-X profiles. Renaming them would change what callers see, so it is left for a major version.

## All rules

"Official" says which artefacts have the rule; "Tested in" names the profiles of its cases. EN16931 cases are checked by the Factur-X EN16931 Schematron and by KoSIT (CII and UBL), BASIC and EXTENDED cases by their Factur-X Schematron, XRechnung cases by KoSIT (CII and UBL).

### Core rules (BR)

| Rule | Official | Severity | Status | Tested in / why not |
|---|---|---|---|---|
| BR-01 | CEN; Factur-X MINIMUM, BASIC-WL, BASIC, EN16931, EXTENDED | error | Tested | EN16931 |
| BR-02 | CEN; Factur-X MINIMUM, BASIC-WL, BASIC, EN16931, EXTENDED | error | Tested | EN16931 |
| BR-03 | CEN; Factur-X MINIMUM, BASIC-WL, BASIC, EN16931, EXTENDED | error | Tested | EN16931 |
| BR-04 | CEN; Factur-X MINIMUM, BASIC-WL, BASIC, EN16931, EXTENDED | error | Tested | EN16931 |
| BR-05 | CEN; Factur-X MINIMUM, BASIC-WL, BASIC, EN16931, EXTENDED | error | Tested | EN16931 |
| BR-06 | CEN; Factur-X MINIMUM, BASIC-WL, BASIC, EN16931, EXTENDED | error | Tested | EN16931 |
| BR-07 | CEN; Factur-X MINIMUM, BASIC-WL, BASIC, EN16931, EXTENDED | error | Tested | EN16931 |
| BR-08 | CEN; Factur-X MINIMUM, BASIC-WL, BASIC, EN16931, EXTENDED | error | Tested | EN16931 |
| BR-09 | CEN; Factur-X MINIMUM, BASIC-WL, BASIC, EN16931, EXTENDED | error | Tested | EN16931 |
| BR-10 | CEN; Factur-X BASIC-WL, BASIC, EN16931, EXTENDED | error | Tested | EN16931 |
| BR-11 | CEN; Factur-X BASIC-WL, BASIC, EN16931, EXTENDED | error | Tested | EN16931 |
| BR-12 | CEN; Factur-X BASIC-WL, BASIC, EN16931, EXTENDED | error | Tested | EN16931 |
| BR-13 | CEN; Factur-X MINIMUM, BASIC-WL, BASIC, EN16931, EXTENDED | error | Tested | EN16931 |
| BR-14 | CEN; Factur-X MINIMUM, BASIC-WL, BASIC, EN16931, EXTENDED | error | Tested | EN16931 |
| BR-15 | CEN; Factur-X MINIMUM, BASIC-WL, BASIC, EN16931, EXTENDED | error | Tested | EN16931 |
| BR-16 | CEN; Factur-X BASIC, EN16931, EXTENDED | error | Tested | EN16931 |
| BR-17 | CEN; Factur-X BASIC-WL, BASIC, EN16931, EXTENDED | error | Tested | EN16931 |
| BR-18 | CEN; Factur-X BASIC-WL, BASIC, EN16931, EXTENDED | error | Tested | EN16931 |
| BR-19 | CEN; Factur-X BASIC-WL, BASIC, EN16931, EXTENDED | error | Tested | EN16931 |
| BR-20 | CEN; Factur-X BASIC-WL, BASIC, EN16931, EXTENDED | error | Tested | EN16931 |
| BR-21 | CEN; Factur-X BASIC, EN16931, EXTENDED | error | Tested | EN16931 |
| BR-22 | CEN; Factur-X BASIC, EN16931 | error | Tested | EN16931 |
| BR-23 | CEN; Factur-X BASIC, EN16931 | error | Tested | EN16931 |
| BR-24 | CEN; Factur-X BASIC, EN16931 | error | Tested | EN16931 |
| BR-25 | CEN; Factur-X BASIC, EN16931, EXTENDED | error | Tested | EN16931 |
| BR-26 | CEN; Factur-X BASIC, EN16931 | error | Tested | EN16931 |
| BR-27 | CEN; Factur-X BASIC, EN16931 | error | Model | `UnitPrice` refuses a negative price, so an invoice cannot hold one. |
| BR-28 | CEN; Factur-X BASIC, EN16931 | error | Model | `UnitPrice` refuses a negative price, so an invoice cannot hold one. |
| BR-29 | CEN; Factur-X BASIC-WL, BASIC, EN16931, EXTENDED | error | Tested | EN16931 |
| BR-30 | CEN; Factur-X BASIC, EN16931, EXTENDED | error | Tested | EN16931 |
| BR-31 | CEN; Factur-X BASIC-WL, BASIC, EN16931, EXTENDED | error | Tested | EN16931 |
| BR-32 | CEN; Factur-X BASIC-WL, BASIC, EN16931, EXTENDED | error | Tested | EN16931 |
| BR-33 | CEN; Factur-X BASIC-WL, BASIC, EN16931, EXTENDED | error | Tested | EN16931 |
| BR-36 | CEN; Factur-X BASIC-WL, BASIC, EN16931, EXTENDED | error | Tested | EN16931 |
| BR-37 | CEN; Factur-X BASIC-WL, BASIC, EN16931, EXTENDED | error | Tested | EN16931 |
| BR-38 | CEN; Factur-X BASIC-WL, BASIC, EN16931 | error | Tested | EN16931 |
| BR-41 | CEN; Factur-X BASIC, EN16931, EXTENDED | error | Tested | EN16931 |
| BR-42 | CEN; Factur-X BASIC, EN16931, EXTENDED | error | Tested | EN16931 |
| BR-43 | CEN; Factur-X BASIC, EN16931, EXTENDED | error | Tested | EN16931 |
| BR-44 | CEN; Factur-X BASIC, EN16931 | error | Tested | EN16931 |
| BR-45 | CEN; Factur-X BASIC-WL, BASIC, EN16931, EXTENDED | error | Tested | EN16931 |
| BR-46 | CEN; Factur-X BASIC-WL, BASIC, EN16931, EXTENDED | error | Tested | EN16931 |
| BR-47 | CEN; Factur-X BASIC-WL, BASIC, EN16931, EXTENDED | error | Tested | EN16931 |
| BR-48 | CEN; Factur-X BASIC-WL, BASIC, EN16931, EXTENDED | error | Tested | EN16931 |
| BR-49 | CEN; Factur-X BASIC-WL, BASIC, EN16931, EXTENDED | error | Tested | EN16931 |
| BR-50 | CEN; Factur-X BASIC-WL, BASIC, EN16931, EXTENDED | error | Tested | EN16931 |
| BR-51 | CEN; Factur-X EN16931, EXTENDED | error/warning | Tested | EN16931 |
| BR-52 | CEN; Factur-X EN16931, EXTENDED | error | Tested | EN16931 |
| BR-53 | CEN; Factur-X BASIC-WL, BASIC, EN16931, EXTENDED | error | Tested | EN16931 |
| BR-54 | CEN; Factur-X BASIC, EN16931 | error | Tested | EN16931 |
| BR-55 | CEN; Factur-X BASIC-WL, BASIC, EN16931, EXTENDED | error | Tested | EN16931 |
| BR-56 | CEN; Factur-X BASIC-WL, BASIC, EN16931, EXTENDED | error | Tested | EN16931 |
| BR-57 | CEN; Factur-X BASIC-WL, BASIC, EN16931, EXTENDED | error | Tested | EN16931 |
| BR-61 | CEN; Factur-X BASIC-WL, BASIC, EN16931, EXTENDED | error | Tested | EN16931 |
| BR-62 | CEN; Factur-X BASIC-WL, BASIC, EN16931, EXTENDED | error | Tested | EN16931 |
| BR-63 | CEN; Factur-X BASIC-WL, BASIC, EN16931, EXTENDED | error | Tested | EN16931 |
| BR-64 | CEN; Factur-X BASIC, EN16931, EXTENDED | error | Tested | EN16931 |
| BR-65 | CEN; Factur-X BASIC, EN16931, EXTENDED | error | Tested | EN16931 |

### Conditions (BR-CO)

| Rule | Official | Severity | Status | Tested in / why not |
|---|---|---|---|---|
| BR-CO-03 | CEN; Factur-X BASIC-WL, BASIC, EN16931, EXTENDED | error | Tested | EN16931 |
| BR-CO-04 | CEN; Factur-X BASIC, EN16931 | error | Tested | EN16931 |
| BR-CO-05 | CEN; Factur-X BASIC-WL, BASIC, EN16931, EXTENDED | error | Not checkable | Compares the meaning of a reason code with a reason text. The official artefacts test `true()` and never fail either. |
| BR-CO-06 | CEN; Factur-X BASIC-WL, BASIC, EN16931 | error | Not checkable | Compares the meaning of a reason code with a reason text. The official artefacts test `true()` and never fail either. |
| BR-CO-07 | CEN; Factur-X BASIC, EN16931, EXTENDED | error | Not checkable | Compares the meaning of a reason code with a reason text. The official artefacts test `true()` and never fail either. |
| BR-CO-08 | CEN; Factur-X BASIC, EN16931 | error | Not checkable | Compares the meaning of a reason code with a reason text. The official artefacts test `true()` and never fail either. |
| BR-CO-09 | CEN; Factur-X MINIMUM, BASIC-WL, BASIC, EN16931, EXTENDED | error | Tested | EN16931 |
| BR-CO-10 | CEN; Factur-X BASIC, EN16931 | error | Tested | EN16931 |
| BR-CO-11 | CEN; Factur-X BASIC-WL, BASIC, EN16931 | error | Tested | EN16931 |
| BR-CO-12 | CEN; Factur-X BASIC-WL, BASIC, EN16931 | error | Tested | EN16931 |
| BR-CO-13 | CEN; Factur-X BASIC-WL, BASIC, EN16931 | error | Tested | EN16931 |
| BR-CO-14 | CEN; Factur-X BASIC-WL, BASIC, EN16931, EXTENDED | error | Tested | EN16931 |
| BR-CO-15 | CEN; Factur-X BASIC-WL, BASIC, EN16931 | error | Tested | EN16931 |
| BR-CO-16 | CEN; Factur-X BASIC-WL, BASIC, EN16931 | error | Tested | EN16931 |
| BR-CO-17 | CEN; Factur-X BASIC-WL, BASIC, EN16931 | error | Tested | EN16931 |
| BR-CO-18 | CEN; Factur-X BASIC-WL, BASIC, EN16931, EXTENDED | error | Tested | EN16931 |
| BR-CO-19 | CEN; Factur-X BASIC-WL, BASIC, EN16931, EXTENDED | error | Tested | EN16931 |
| BR-CO-20 | CEN; Factur-X BASIC, EN16931, EXTENDED | error | Tested | EN16931 |
| BR-CO-21 | CEN; Factur-X BASIC-WL, BASIC, EN16931, EXTENDED | error | Tested | EN16931 |
| BR-CO-22 | CEN; Factur-X BASIC-WL, BASIC, EN16931 | error | Tested | EN16931 |
| BR-CO-23 | CEN; Factur-X BASIC, EN16931, EXTENDED | error | Tested | EN16931 |
| BR-CO-24 | CEN; Factur-X BASIC, EN16931 | error | Tested | EN16931 |
| BR-CO-25 | Factur-X EXTENDED | error | Tested | EXTENDED |
| BR-CO-26 | CEN; Factur-X MINIMUM, BASIC-WL, BASIC, EN16931, EXTENDED | error | Tested | EN16931 |

### Code lists (BR-CL)

| Rule | Official | Severity | Status | Tested in / why not |
|---|---|---|---|---|
| BR-CL-01 | CEN | error | Tested | EN16931 |
| BR-CL-03 | CEN | error | Model | Amounts carry no currency of their own; the writers use the invoice currency (BR-CL-04). |
| BR-CL-04 | CEN | error | Tested | EN16931 |
| BR-CL-05 | CEN | error | Tested | EN16931 |
| BR-CL-06 | CEN | error | Model | The VAT point date code is the enum `VatPointDateCode`. |
| BR-CL-07 | CEN | error | Tested | EN16931 |
| BR-CL-08 | CEN | error | Tested | EN16931 |
| BR-CL-10 | CEN | error | Tested | EN16931 |
| BR-CL-11 | CEN | error | Tested | EN16931 |
| BR-CL-13 | CEN | error | Tested | EN16931 |
| BR-CL-14 | CEN | error | Tested | EN16931 |
| BR-CL-15 | CEN | error | Tested | EN16931 |
| BR-CL-16 | CEN | error | Tested | EN16931 |
| BR-CL-17 | CEN | error | Tested | EN16931 |
| BR-CL-18 | CEN | error | Tested | BASIC, EN16931 |
| BR-CL-19 | CEN | error | Tested | EN16931 |
| BR-CL-20 | CEN | error | Tested | EN16931 |
| BR-CL-21 | CEN | error | Tested | EN16931, XRechnung |
| BR-CL-22 | CEN | error | Tested | EN16931 |
| BR-CL-23 | CEN | error | Tested | EN16931, XRechnung |
| BR-CL-24 | CEN | error | Tested | EN16931 |
| BR-CL-25 | CEN | error | Tested | EN16931 |
| BR-CL-26 | CEN | error | Tested | EN16931 |

### Decimals (BR-DEC)

| Rule | Official | Severity | Status | Tested in / why not |
|---|---|---|---|---|
| BR-DEC-01 | CEN; Factur-X BASIC-WL, BASIC, EN16931, EXTENDED | error | Model | `Amount` keeps at most two decimals, so an invoice cannot hold more. |
| BR-DEC-02 | CEN; Factur-X BASIC-WL, BASIC, EN16931, EXTENDED | error | Model | `Amount` keeps at most two decimals, so an invoice cannot hold more. |
| BR-DEC-05 | CEN; Factur-X BASIC-WL, BASIC, EN16931, EXTENDED | error | Model | `Amount` keeps at most two decimals, so an invoice cannot hold more. |
| BR-DEC-06 | CEN; Factur-X BASIC-WL, BASIC, EN16931, EXTENDED | error | Model | `Amount` keeps at most two decimals, so an invoice cannot hold more. |
| BR-DEC-09 | CEN; Factur-X BASIC-WL, BASIC, EN16931, EXTENDED | error | Model | `Amount` keeps at most two decimals, so an invoice cannot hold more. |
| BR-DEC-10 | CEN; Factur-X BASIC-WL, BASIC, EN16931, EXTENDED | error | Model | `Amount` keeps at most two decimals, so an invoice cannot hold more. |
| BR-DEC-11 | CEN; Factur-X BASIC-WL, BASIC, EN16931, EXTENDED | error | Model | `Amount` keeps at most two decimals, so an invoice cannot hold more. |
| BR-DEC-12 | CEN; Factur-X MINIMUM, BASIC-WL, BASIC, EN16931, EXTENDED | error | Model | `Amount` keeps at most two decimals, so an invoice cannot hold more. |
| BR-DEC-13 | CEN; Factur-X MINIMUM, BASIC-WL, BASIC, EN16931, EXTENDED | error | Model | `Amount` keeps at most two decimals, so an invoice cannot hold more. |
| BR-DEC-14 | CEN; Factur-X MINIMUM, BASIC-WL, BASIC, EN16931, EXTENDED | error | Model | `Amount` keeps at most two decimals, so an invoice cannot hold more. |
| BR-DEC-15 | CEN; Factur-X BASIC-WL, BASIC, EN16931, EXTENDED | error | Model | `Amount` keeps at most two decimals, so an invoice cannot hold more. |
| BR-DEC-16 | CEN; Factur-X BASIC-WL, BASIC, EN16931, EXTENDED | error | Model | `Amount` keeps at most two decimals, so an invoice cannot hold more. |
| BR-DEC-17 | CEN; Factur-X BASIC-WL, BASIC, EN16931, EXTENDED | error | Model | `Amount` keeps at most two decimals, so an invoice cannot hold more. |
| BR-DEC-18 | CEN; Factur-X MINIMUM, BASIC-WL, BASIC, EN16931, EXTENDED | error | Model | `Amount` keeps at most two decimals, so an invoice cannot hold more. |
| BR-DEC-19 | CEN; Factur-X BASIC-WL, BASIC, EN16931, EXTENDED | error | Model | `Amount` keeps at most two decimals, so an invoice cannot hold more. |
| BR-DEC-20 | CEN; Factur-X BASIC-WL, BASIC, EN16931, EXTENDED | error | Model | `Amount` keeps at most two decimals, so an invoice cannot hold more. |
| BR-DEC-23 | CEN; Factur-X BASIC, EN16931, EXTENDED | error | Model | `Amount` keeps at most two decimals, so an invoice cannot hold more. |
| BR-DEC-24 | CEN; Factur-X BASIC, EN16931, EXTENDED | error | Model | `Amount` keeps at most two decimals, so an invoice cannot hold more. |
| BR-DEC-25 | CEN; Factur-X BASIC, EN16931, EXTENDED | error | Model | `Amount` keeps at most two decimals, so an invoice cannot hold more. |
| BR-DEC-27 | CEN; Factur-X BASIC, EN16931, EXTENDED | error | Model | `Amount` keeps at most two decimals, so an invoice cannot hold more. |
| BR-DEC-28 | CEN; Factur-X BASIC, EN16931, EXTENDED | error | Model | `Amount` keeps at most two decimals, so an invoice cannot hold more. |

### VAT categories (BR-S, Z, E, AE, IC, G, O, AF, AG, B)

| Rule | Official | Severity | Status | Tested in / why not |
|---|---|---|---|---|
| BR-AE-01 | CEN; Factur-X BASIC, EN16931 | error | Tested | EN16931 |
| BR-AE-02 | CEN; Factur-X BASIC, EN16931, EXTENDED | error | Tested | EN16931 |
| BR-AE-03 | CEN; Factur-X BASIC-WL, BASIC, EN16931, EXTENDED | error | Tested | EN16931 |
| BR-AE-04 | CEN; Factur-X BASIC-WL, BASIC, EN16931, EXTENDED | error | Tested | EN16931 |
| BR-AE-05 | CEN; Factur-X BASIC, EN16931, EXTENDED | error | Tested | EN16931 |
| BR-AE-06 | CEN; Factur-X BASIC-WL, BASIC, EN16931, EXTENDED | error | Tested | EN16931 |
| BR-AE-07 | CEN; Factur-X BASIC-WL, BASIC, EN16931, EXTENDED | error | Tested | EN16931 |
| BR-AE-08 | CEN; Factur-X BASIC, EN16931 | error | Tested | EN16931 |
| BR-AE-09 | CEN; Factur-X BASIC-WL, BASIC, EN16931, EXTENDED | error | Tested | EN16931 |
| BR-AE-10 | CEN; Factur-X BASIC-WL, BASIC, EN16931, EXTENDED | error | Tested | EN16931 |
| BR-AF-01 | CEN; Factur-X BASIC, EN16931 | error | Tested as BR-AF-01, BR-IP-01 | BASIC, EN16931 |
| BR-AF-02 | CEN; Factur-X BASIC, EN16931, EXTENDED | error | Tested as BR-AF-02, BR-IP-02 | BASIC, EN16931 |
| BR-AF-03 | CEN; Factur-X BASIC-WL, BASIC, EN16931, EXTENDED | error | Tested as BR-AF-03, BR-IP-03 | BASIC, EN16931 |
| BR-AF-04 | CEN; Factur-X BASIC-WL, BASIC, EN16931, EXTENDED | error | Tested as BR-AF-04, BR-IP-04 | BASIC, EN16931 |
| BR-AF-05 | CEN; Factur-X BASIC, EN16931, EXTENDED | error | Tested as BR-AF-05, BR-IP-05 | BASIC, EN16931 |
| BR-AF-06 | CEN; Factur-X BASIC-WL, BASIC, EN16931, EXTENDED | error | Tested as BR-AF-06, BR-IP-06 | BASIC, EN16931 |
| BR-AF-07 | CEN; Factur-X BASIC-WL, BASIC, EN16931, EXTENDED | error | Tested as BR-AF-07, BR-IP-07 | BASIC, EN16931 |
| BR-AF-08 | CEN; Factur-X BASIC, EN16931 | error | Tested as BR-AF-08, BR-IP-08 | BASIC, EN16931 |
| BR-AF-09 | CEN; Factur-X BASIC-WL, BASIC, EN16931, EXTENDED | error | Tested as BR-AF-09, BR-IP-09 | BASIC, EN16931 |
| BR-AF-10 | CEN; Factur-X BASIC-WL, BASIC, EN16931 | error | Tested as BR-AF-10, BR-IP-10 | BASIC, EN16931 |
| BR-AG-01 | CEN; Factur-X BASIC, EN16931 | error | Tested as BR-AG-01, BR-IG-01 | BASIC, EN16931 |
| BR-AG-02 | CEN; Factur-X BASIC, EN16931, EXTENDED | error | Tested as BR-AG-02, BR-IG-02 | BASIC, EN16931 |
| BR-AG-03 | CEN; Factur-X BASIC-WL, BASIC, EN16931, EXTENDED | error | Tested as BR-AG-03, BR-IG-03 | BASIC, EN16931 |
| BR-AG-04 | CEN; Factur-X BASIC-WL, BASIC, EN16931, EXTENDED | error | Tested as BR-AG-04, BR-IG-04 | BASIC, EN16931 |
| BR-AG-05 | CEN; Factur-X BASIC, EN16931, EXTENDED | error | Tested as BR-AG-05, BR-IG-05 | BASIC, EN16931 |
| BR-AG-06 | CEN; Factur-X BASIC-WL, BASIC, EN16931, EXTENDED | error | Tested as BR-AG-06, BR-IG-06 | BASIC, EN16931 |
| BR-AG-07 | CEN; Factur-X BASIC-WL, BASIC, EN16931, EXTENDED | error | Tested as BR-AG-07, BR-IG-07 | BASIC, EN16931 |
| BR-AG-08 | CEN; Factur-X BASIC, EN16931 | error | Tested as BR-AG-08, BR-IG-08 | BASIC, EN16931 |
| BR-AG-09 | CEN; Factur-X BASIC-WL, BASIC, EN16931, EXTENDED | error | Tested as BR-AG-09, BR-IG-09 | BASIC, EN16931 |
| BR-AG-10 | CEN; Factur-X BASIC-WL, BASIC, EN16931 | error | Tested as BR-AG-10, BR-IG-10 | BASIC, EN16931 |
| BR-B-01 | CEN; Factur-X BASIC, EN16931, EXTENDED | error | Tested | EN16931, EXTENDED |
| BR-B-02 | CEN; Factur-X BASIC, EN16931, EXTENDED | error | Tested | EN16931, EXTENDED |
| BR-E-01 | CEN; Factur-X BASIC, EN16931 | error | Tested | EN16931 |
| BR-E-02 | CEN; Factur-X BASIC, EN16931, EXTENDED | error | Tested | EN16931 |
| BR-E-03 | CEN; Factur-X BASIC-WL, BASIC, EN16931, EXTENDED | error | Tested | EN16931 |
| BR-E-04 | CEN; Factur-X BASIC-WL, BASIC, EN16931, EXTENDED | error | Tested | EN16931 |
| BR-E-05 | CEN; Factur-X BASIC, EN16931, EXTENDED | error | Tested | EN16931 |
| BR-E-06 | CEN; Factur-X BASIC-WL, BASIC, EN16931, EXTENDED | error | Tested | EN16931 |
| BR-E-07 | CEN; Factur-X BASIC-WL, BASIC, EN16931, EXTENDED | error | Tested | EN16931 |
| BR-E-08 | CEN; Factur-X BASIC, EN16931 | error | Tested | EN16931 |
| BR-E-09 | CEN; Factur-X BASIC-WL, BASIC, EN16931, EXTENDED | error | Tested | EN16931 |
| BR-E-10 | CEN; Factur-X BASIC-WL, BASIC, EN16931, EXTENDED | error | Tested | EN16931 |
| BR-G-01 | CEN; Factur-X BASIC, EN16931 | error | Tested | EN16931 |
| BR-G-02 | CEN; Factur-X BASIC, EN16931, EXTENDED | error | Tested | EN16931 |
| BR-G-03 | CEN; Factur-X BASIC-WL, BASIC, EN16931, EXTENDED | error | Tested | EN16931 |
| BR-G-04 | CEN; Factur-X BASIC-WL, BASIC, EN16931, EXTENDED | error | Tested | EN16931 |
| BR-G-05 | CEN; Factur-X BASIC, EN16931, EXTENDED | error | Tested | EN16931 |
| BR-G-06 | CEN; Factur-X BASIC-WL, BASIC, EN16931, EXTENDED | error | Tested | EN16931 |
| BR-G-07 | CEN; Factur-X BASIC-WL, BASIC, EN16931, EXTENDED | error | Tested | EN16931 |
| BR-G-08 | CEN; Factur-X BASIC, EN16931 | error | Tested | EN16931 |
| BR-G-09 | CEN; Factur-X BASIC-WL, BASIC, EN16931, EXTENDED | error | Tested | EN16931 |
| BR-G-10 | CEN; Factur-X BASIC-WL, BASIC, EN16931, EXTENDED | error | Tested | EN16931 |
| BR-IC-01 | CEN; Factur-X BASIC, EN16931 | error | Tested | EN16931 |
| BR-IC-02 | CEN; Factur-X BASIC, EN16931, EXTENDED | error | Tested | EN16931 |
| BR-IC-03 | CEN; Factur-X BASIC-WL, BASIC, EN16931, EXTENDED | error | Tested | EN16931 |
| BR-IC-04 | CEN; Factur-X BASIC-WL, BASIC, EN16931, EXTENDED | error | Tested | EN16931 |
| BR-IC-05 | CEN; Factur-X BASIC, EN16931, EXTENDED | error | Tested | EN16931 |
| BR-IC-06 | CEN; Factur-X BASIC-WL, BASIC, EN16931, EXTENDED | error | Tested | EN16931 |
| BR-IC-07 | CEN; Factur-X BASIC-WL, BASIC, EN16931, EXTENDED | error | Tested | EN16931 |
| BR-IC-08 | CEN; Factur-X BASIC, EN16931 | error | Tested | EN16931 |
| BR-IC-09 | CEN; Factur-X BASIC-WL, BASIC, EN16931, EXTENDED | error | Tested | EN16931 |
| BR-IC-10 | CEN; Factur-X BASIC-WL, BASIC, EN16931, EXTENDED | error | Tested | EN16931 |
| BR-IC-11 | CEN; Factur-X BASIC-WL, BASIC, EN16931, EXTENDED | error | Tested | EN16931 |
| BR-IC-12 | CEN; Factur-X BASIC-WL, BASIC, EN16931, EXTENDED | error | Tested | EN16931 |
| BR-O-01 | CEN; Factur-X BASIC, EN16931 | error | Tested | EN16931 |
| BR-O-02 | CEN; Factur-X BASIC, EN16931 | error | Tested | EN16931 |
| BR-O-03 | CEN; Factur-X BASIC-WL, BASIC, EN16931 | error | Tested | EN16931 |
| BR-O-04 | CEN; Factur-X BASIC-WL, BASIC, EN16931 | error | Tested | EN16931 |
| BR-O-05 | CEN; Factur-X BASIC, EN16931, EXTENDED | error | Tested | EN16931 |
| BR-O-06 | CEN; Factur-X BASIC-WL, BASIC, EN16931, EXTENDED | error | Tested | EN16931 |
| BR-O-07 | CEN; Factur-X BASIC-WL, BASIC, EN16931, EXTENDED | error | Tested | EN16931 |
| BR-O-08 | CEN; Factur-X BASIC, EN16931 | error | Tested | EN16931 |
| BR-O-09 | CEN; Factur-X BASIC-WL, BASIC, EN16931, EXTENDED | error | Tested | EN16931 |
| BR-O-10 | CEN; Factur-X BASIC-WL, BASIC, EN16931, EXTENDED | error | Tested | EN16931 |
| BR-O-11 | CEN; Factur-X BASIC-WL, BASIC, EN16931 | error | Tested | EN16931 |
| BR-O-12 | CEN; Factur-X BASIC, EN16931 | error | Tested | EN16931 |
| BR-O-13 | CEN; Factur-X BASIC-WL, BASIC, EN16931 | error | Tested | EN16931 |
| BR-O-14 | CEN; Factur-X BASIC-WL, BASIC, EN16931 | error | Tested | EN16931 |
| BR-S-01 | CEN; Factur-X BASIC, EN16931 | error | Tested | EN16931 |
| BR-S-02 | CEN; Factur-X BASIC, EN16931, EXTENDED | error | Tested | EN16931 |
| BR-S-03 | CEN; Factur-X BASIC-WL, BASIC, EN16931, EXTENDED | error | Tested | EN16931 |
| BR-S-04 | CEN; Factur-X BASIC-WL, BASIC, EN16931, EXTENDED | error | Tested | EN16931 |
| BR-S-05 | CEN; Factur-X BASIC, EN16931, EXTENDED | error | Tested | EN16931 |
| BR-S-06 | CEN; Factur-X BASIC-WL, BASIC, EN16931, EXTENDED | error | Tested | EN16931 |
| BR-S-07 | CEN; Factur-X BASIC-WL, BASIC, EN16931, EXTENDED | error | Tested | EN16931 |
| BR-S-08 | CEN; Factur-X BASIC, EN16931 | error | Tested | EN16931 |
| BR-S-09 | CEN; Factur-X BASIC-WL, BASIC, EN16931 | error | Tested | EN16931 |
| BR-S-10 | CEN; Factur-X BASIC-WL, BASIC, EN16931 | error | Tested | EN16931 |
| BR-Z-01 | CEN; Factur-X BASIC, EN16931 | error | Tested | EN16931 |
| BR-Z-02 | CEN; Factur-X BASIC, EN16931, EXTENDED | error | Tested | EN16931 |
| BR-Z-03 | CEN; Factur-X BASIC-WL, BASIC, EN16931, EXTENDED | error | Tested | EN16931 |
| BR-Z-04 | CEN; Factur-X BASIC-WL, BASIC, EN16931, EXTENDED | error | Tested | EN16931 |
| BR-Z-05 | CEN; Factur-X BASIC, EN16931, EXTENDED | error | Tested | EN16931 |
| BR-Z-06 | CEN; Factur-X BASIC-WL, BASIC, EN16931, EXTENDED | error | Tested | EN16931 |
| BR-Z-07 | CEN; Factur-X BASIC-WL, BASIC, EN16931, EXTENDED | error | Tested | EN16931 |
| BR-Z-08 | CEN; Factur-X BASIC, EN16931 | error | Tested | EN16931 |
| BR-Z-09 | CEN; Factur-X BASIC-WL, BASIC, EN16931, EXTENDED | error | Tested | EN16931 |
| BR-Z-10 | CEN; Factur-X BASIC-WL, BASIC, EN16931 | error | Tested | EN16931 |

### Factur-X EXTENDED (BR-FXEXT)

| Rule | Official | Severity | Status | Tested in / why not |
|---|---|---|---|---|
| BR-FXEXT-01 | Factur-X EXTENDED | error | Tested | EXTENDED |
| BR-FXEXT-02 | Factur-X EXTENDED | error | **Not implemented** | Needs the line note subject code (BT-X-10), which faktur4j does not model. |
| BR-FXEXT-03 | Factur-X EXTENDED | error | **Not implemented** | Names EXTENDED parties (line ship-to, sales agent, buyer agent, ...) that faktur4j does not model. |
| BR-FXEXT-04 | Factur-X EXTENDED | warning | **Not implemented** (warning) | Needs the code of a product characteristic (UNTDED 6313), which faktur4j does not model. |
| BR-FXEXT-06 | Factur-X EXTENDED | error | Tested | EXTENDED |
| BR-FXEXT-08 | Factur-X EXTENDED | error | Tested | EXTENDED |
| BR-FXEXT-11 | Factur-X EXTENDED | error | Tested | EXTENDED |
| BR-FXEXT-12 | Factur-X EXTENDED | error | Tested | EXTENDED |
| BR-FXEXT-AE-01 | Factur-X EXTENDED | error | Tested | EXTENDED |
| BR-FXEXT-AE-08b | Factur-X EXTENDED | error | Tested | EXTENDED |
| BR-FXEXT-AE-08ini | Factur-X EXTENDED | warning | **Not implemented** (warning) | Warnings of EXTENDED that recompute the taxable amount of a breakdown in two more ways than the error BR-FXEXT-..-08b, which faktur4j checks. |
| BR-FXEXT-AE-08rev | Factur-X EXTENDED | warning | **Not implemented** (warning) | Warnings of EXTENDED that recompute the taxable amount of a breakdown in two more ways than the error BR-FXEXT-..-08b, which faktur4j checks. |
| BR-FXEXT-AF-01 | Factur-X EXTENDED | error | Tested | EXTENDED |
| BR-FXEXT-AF-08b | Factur-X EXTENDED | error | Tested | EXTENDED |
| BR-FXEXT-AF-08ini | Factur-X EXTENDED | warning | **Not implemented** (warning) | Warnings of EXTENDED that recompute the taxable amount of a breakdown in two more ways than the error BR-FXEXT-..-08b, which faktur4j checks. |
| BR-FXEXT-AF-08rev | Factur-X EXTENDED | warning | **Not implemented** (warning) | Warnings of EXTENDED that recompute the taxable amount of a breakdown in two more ways than the error BR-FXEXT-..-08b, which faktur4j checks. |
| BR-FXEXT-AG-01 | Factur-X EXTENDED | error | Tested | EXTENDED |
| BR-FXEXT-AG-08b | Factur-X EXTENDED | error | Tested | EXTENDED |
| BR-FXEXT-AG-08ini | Factur-X EXTENDED | warning | **Not implemented** (warning) | Warnings of EXTENDED that recompute the taxable amount of a breakdown in two more ways than the error BR-FXEXT-..-08b, which faktur4j checks. |
| BR-FXEXT-AG-08rev | Factur-X EXTENDED | warning | **Not implemented** (warning) | Warnings of EXTENDED that recompute the taxable amount of a breakdown in two more ways than the error BR-FXEXT-..-08b, which faktur4j checks. |
| BR-FXEXT-BR-22 | Factur-X EXTENDED | error | Tested | EXTENDED |
| BR-FXEXT-BR-23 | Factur-X EXTENDED | error | Tested | EXTENDED |
| BR-FXEXT-BR-24 | Factur-X EXTENDED | error | Tested | EXTENDED |
| BR-FXEXT-BR-26 | Factur-X EXTENDED | error | Tested | EXTENDED |
| BR-FXEXT-BR-38 | Factur-X EXTENDED | error | Tested | EXTENDED |
| BR-FXEXT-BR-44 | Factur-X EXTENDED | error | Tested | EXTENDED |
| BR-FXEXT-BR-54-1 | Factur-X EXTENDED | error | Tested | EXTENDED |
| BR-FXEXT-BR-54-2 | Factur-X EXTENDED | error | Tested | EXTENDED |
| BR-FXEXT-CII-DT-097a | Factur-X EXTENDED | error | Writer | The writers write dates in format 102 only. |
| BR-FXEXT-CO-04 | Factur-X EXTENDED | error | Tested | EXTENDED |
| BR-FXEXT-CO-10 | Factur-X EXTENDED | error | Tested | EXTENDED |
| BR-FXEXT-CO-11 | Factur-X EXTENDED | error | Tested | EXTENDED |
| BR-FXEXT-CO-12 | Factur-X EXTENDED | error | Tested | EXTENDED |
| BR-FXEXT-CO-13 | Factur-X EXTENDED | error | Tested | EXTENDED |
| BR-FXEXT-CO-15 | Factur-X EXTENDED | error | Tested | EXTENDED |
| BR-FXEXT-CO-16 | Factur-X EXTENDED | error | Tested | EXTENDED |
| BR-FXEXT-E-01 | Factur-X EXTENDED | error | Tested | EXTENDED |
| BR-FXEXT-E-08b | Factur-X EXTENDED | error | Tested | EXTENDED |
| BR-FXEXT-E-08ini | Factur-X EXTENDED | warning | **Not implemented** (warning) | Warnings of EXTENDED that recompute the taxable amount of a breakdown in two more ways than the error BR-FXEXT-..-08b, which faktur4j checks. |
| BR-FXEXT-E-08rev | Factur-X EXTENDED | warning | **Not implemented** (warning) | Warnings of EXTENDED that recompute the taxable amount of a breakdown in two more ways than the error BR-FXEXT-..-08b, which faktur4j checks. |
| BR-FXEXT-G-01 | Factur-X EXTENDED | error | Tested | EXTENDED |
| BR-FXEXT-G-08b | Factur-X EXTENDED | error | Tested | EXTENDED |
| BR-FXEXT-G-08ini | Factur-X EXTENDED | warning | **Not implemented** (warning) | Warnings of EXTENDED that recompute the taxable amount of a breakdown in two more ways than the error BR-FXEXT-..-08b, which faktur4j checks. |
| BR-FXEXT-G-08rev | Factur-X EXTENDED | warning | **Not implemented** (warning) | Warnings of EXTENDED that recompute the taxable amount of a breakdown in two more ways than the error BR-FXEXT-..-08b, which faktur4j checks. |
| BR-FXEXT-IC-01 | Factur-X EXTENDED | error | Tested | EXTENDED |
| BR-FXEXT-IC-08b | Factur-X EXTENDED | error | Tested | EXTENDED |
| BR-FXEXT-IC-08ini | Factur-X EXTENDED | warning | **Not implemented** (warning) | Warnings of EXTENDED that recompute the taxable amount of a breakdown in two more ways than the error BR-FXEXT-..-08b, which faktur4j checks. |
| BR-FXEXT-IC-08rev | Factur-X EXTENDED | warning | **Not implemented** (warning) | Warnings of EXTENDED that recompute the taxable amount of a breakdown in two more ways than the error BR-FXEXT-..-08b, which faktur4j checks. |
| BR-FXEXT-O-01 | Factur-X EXTENDED | error | Tested | EXTENDED |
| BR-FXEXT-O-08b | Factur-X EXTENDED | error | Tested | EXTENDED |
| BR-FXEXT-O-08ini | Factur-X EXTENDED | warning | **Not implemented** (warning) | Warnings of EXTENDED that recompute the taxable amount of a breakdown in two more ways than the error BR-FXEXT-..-08b, which faktur4j checks. |
| BR-FXEXT-O-08rev | Factur-X EXTENDED | warning | **Not implemented** (warning) | Warnings of EXTENDED that recompute the taxable amount of a breakdown in two more ways than the error BR-FXEXT-..-08b, which faktur4j checks. |
| BR-FXEXT-S08b | Factur-X EXTENDED | error | Tested | EXTENDED |
| BR-FXEXT-S-01 | Factur-X EXTENDED | error | Tested | EXTENDED |
| BR-FXEXT-S-08ini | Factur-X EXTENDED | warning | **Not implemented** (warning) | Warnings of EXTENDED that recompute the taxable amount of a breakdown in two more ways than the error BR-FXEXT-..-08b, which faktur4j checks. |
| BR-FXEXT-S-08rev | Factur-X EXTENDED | warning | **Not implemented** (warning) | Warnings of EXTENDED that recompute the taxable amount of a breakdown in two more ways than the error BR-FXEXT-..-08b, which faktur4j checks. |
| BR-FXEXT-S-09b | Factur-X EXTENDED | error | Tested | EXTENDED |
| BR-FXEXT-Z-01 | Factur-X EXTENDED | error | Tested | EXTENDED |
| BR-FXEXT-Z-08b | Factur-X EXTENDED | error | Tested | EXTENDED |
| BR-FXEXT-Z-08ini | Factur-X EXTENDED | warning | **Not implemented** (warning) | Warnings of EXTENDED that recompute the taxable amount of a breakdown in two more ways than the error BR-FXEXT-..-08b, which faktur4j checks. |
| BR-FXEXT-Z-08rev | Factur-X EXTENDED | warning | **Not implemented** (warning) | Warnings of EXTENDED that recompute the taxable amount of a breakdown in two more ways than the error BR-FXEXT-..-08b, which faktur4j checks. |

### XRechnung (BR-DE, BR-TMP)

| Rule | Official | Severity | Status | Tested in / why not |
|---|---|---|---|---|
| BR-DE-1 | XRechnung | error | Tested | XRechnung |
| BR-DE-2 | XRechnung | error | Tested | XRechnung |
| BR-DE-3 | XRechnung | error | Tested | XRechnung |
| BR-DE-4 | XRechnung | error | Tested | XRechnung |
| BR-DE-5 | XRechnung | error | Tested | XRechnung |
| BR-DE-6 | XRechnung | error | Tested | XRechnung |
| BR-DE-7 | XRechnung | error | Tested | XRechnung |
| BR-DE-8 | XRechnung | error | Tested | XRechnung |
| BR-DE-9 | XRechnung | error | Tested | XRechnung |
| BR-DE-10 | XRechnung | error | Tested | XRechnung |
| BR-DE-11 | XRechnung | error | Tested | XRechnung |
| BR-DE-14 | XRechnung | error | Tested | XRechnung |
| BR-DE-15 | XRechnung | error | Tested | XRechnung |
| BR-DE-16 | XRechnung | error | Tested | XRechnung |
| BR-DE-17 | XRechnung | warning | Tested | XRechnung |
| BR-DE-18 | XRechnung | error | Tested | XRechnung |
| BR-DE-19 | XRechnung | warning | Tested | XRechnung |
| BR-DE-20 | XRechnung | warning | Tested | XRechnung |
| BR-DE-21 | XRechnung | warning | Tested | XRechnung |
| BR-DE-22 | XRechnung | error | Tested | XRechnung |
| BR-DE-23-a | XRechnung | error | Tested | XRechnung |
| BR-DE-23-b | XRechnung | error | Tested | XRechnung |
| BR-DE-24-a | XRechnung | error | Tested | XRechnung |
| BR-DE-24-b | XRechnung | error | Tested | XRechnung |
| BR-DE-25-a | XRechnung | error | Tested | XRechnung |
| BR-DE-25-b | XRechnung | error | Tested | XRechnung |
| BR-DE-26 | XRechnung | warning | Tested | XRechnung |
| BR-DE-27 | XRechnung | warning | Tested | XRechnung |
| BR-DE-28 | XRechnung | warning | Tested | XRechnung |
| BR-DE-30 | XRechnung | error | Tested | XRechnung |
| BR-DE-31 | XRechnung | error | Tested | XRechnung |
| BR-DE-TMP-32 | XRechnung | error | Tested | XRechnung |
| BR-TMP-2 | XRechnung | error | Tested | XRechnung |
| BR-TMP-3 | XRechnung | error | Writer | CiiWriter writes the price base quantity the same way on the gross and the net price. |
| BR-TMP-4 | XRechnung | warning | Writer | CiiWriter writes one description and one attachment per supporting document. |
| BR-TMP-5 | XRechnung | warning | Writer | CiiWriter writes one description and one attachment per supporting document. |
| BR-TMP-6 | XRechnung | warning | Writer | The writers write dates as YYYY-MM-DD (UBL) and as format 102 (CII). |
| BR-TMP-7 | XRechnung | warning | Writer | The writers write dates as YYYY-MM-DD (UBL) and as format 102 (CII). |

### Peppol rules in the XRechnung Schematron (PEPPOL-EN16931)

| Rule | Official | Severity | Status | Tested in / why not |
|---|---|---|---|---|
| PEPPOL-EN16931-R001 | XRechnung | error | Tested | XRechnung |
| PEPPOL-EN16931-R005 | XRechnung | error | Tested | XRechnung |
| PEPPOL-EN16931-R008 | XRechnung; Factur-X BASIC, EN16931, EXTENDED | error/warning | Writer | The writers leave absent values out. A value of white space only is reported by the rule of its term (for example BR-55). |
| PEPPOL-EN16931-R010 | XRechnung | error | Tested | XRechnung |
| PEPPOL-EN16931-R020 | XRechnung | error | Tested | XRechnung |
| PEPPOL-EN16931-R040 | XRechnung | error | Tested | XRechnung |
| PEPPOL-EN16931-R041 | XRechnung | error | Tested | XRechnung |
| PEPPOL-EN16931-R042 | XRechnung | error | Tested | XRechnung |
| PEPPOL-EN16931-R043 | XRechnung | error | Writer | The writers write the charge indicator as true or false. |
| PEPPOL-EN16931-R043-1 | XRechnung | error | Writer | The writers write the charge indicator as true or false. |
| PEPPOL-EN16931-R043-2 | XRechnung | error | Writer | The writers write the charge indicator as true or false. |
| PEPPOL-EN16931-R044 | XRechnung | error | Model | The model has no charge on the price, only the price discount. |
| PEPPOL-EN16931-R046 | XRechnung | error | Tested | XRechnung |
| PEPPOL-EN16931-R053 | XRechnung | error | Writer | UblWriter writes one tax total with the subtotals, and one without for the VAT accounting currency. |
| PEPPOL-EN16931-R054 | XRechnung | error | Writer | UblWriter writes one tax total with the subtotals, and one without for the VAT accounting currency. |
| PEPPOL-EN16931-R055 | XRechnung | error | Tested | XRechnung |
| PEPPOL-EN16931-R061 | XRechnung | error | Tested | XRechnung |
| PEPPOL-EN16931-R101 | XRechnung | error | Writer | UblWriter writes the invoiced object identifier (BT-18) as the only additional document reference with a scheme. |
| PEPPOL-EN16931-R110 | XRechnung | error | Tested | XRechnung |
| PEPPOL-EN16931-R111 | XRechnung | error | Tested | XRechnung |
| PEPPOL-EN16931-R120 | XRechnung | warning | Tested | XRechnung |
| PEPPOL-EN16931-R121 | XRechnung | error | Tested | XRechnung |
| PEPPOL-EN16931-R130 | XRechnung | error | Tested | XRechnung |

### XRechnung extension (BR-DEX)

| Rule | Official | Severity | Status | Tested in / why not |
|---|---|---|---|---|
| BR-DEX-01 | XRechnung | error | **Not implemented** | XRechnung extension (third party payments, sub-invoice lines, ...); faktur4j does not model its terms. Only for invoices that declare the extension. |
| BR-DEX-02 | XRechnung | warning | **Not implemented** | XRechnung extension (third party payments, sub-invoice lines, ...); faktur4j does not model its terms. Only for invoices that declare the extension. |
| BR-DEX-03 | XRechnung | error | **Not implemented** | XRechnung extension (third party payments, sub-invoice lines, ...); faktur4j does not model its terms. Only for invoices that declare the extension. |
| BR-DEX-04 | XRechnung | error | **Not implemented** | XRechnung extension (third party payments, sub-invoice lines, ...); faktur4j does not model its terms. Only for invoices that declare the extension. |
| BR-DEX-05 | XRechnung | error | **Not implemented** | XRechnung extension (third party payments, sub-invoice lines, ...); faktur4j does not model its terms. Only for invoices that declare the extension. |
| BR-DEX-06 | XRechnung | error | **Not implemented** | XRechnung extension (third party payments, sub-invoice lines, ...); faktur4j does not model its terms. Only for invoices that declare the extension. |
| BR-DEX-07 | XRechnung | error | **Not implemented** | XRechnung extension (third party payments, sub-invoice lines, ...); faktur4j does not model its terms. Only for invoices that declare the extension. |
| BR-DEX-08 | XRechnung | error | **Not implemented** | XRechnung extension (third party payments, sub-invoice lines, ...); faktur4j does not model its terms. Only for invoices that declare the extension. |
| BR-DEX-09 | XRechnung | error | **Not implemented** | XRechnung extension (third party payments, sub-invoice lines, ...); faktur4j does not model its terms. Only for invoices that declare the extension. |
| BR-DEX-10 | XRechnung | error | **Not implemented** | XRechnung extension (third party payments, sub-invoice lines, ...); faktur4j does not model its terms. Only for invoices that declare the extension. |
| BR-DEX-11 | XRechnung | error | **Not implemented** | XRechnung extension (third party payments, sub-invoice lines, ...); faktur4j does not model its terms. Only for invoices that declare the extension. |
| BR-DEX-12 | XRechnung | error | **Not implemented** | XRechnung extension (third party payments, sub-invoice lines, ...); faktur4j does not model its terms. Only for invoices that declare the extension. |
| BR-DEX-13 | XRechnung | error | **Not implemented** | XRechnung extension (third party payments, sub-invoice lines, ...); faktur4j does not model its terms. Only for invoices that declare the extension. |
| BR-DEX-14 | XRechnung | error | **Not implemented** | XRechnung extension (third party payments, sub-invoice lines, ...); faktur4j does not model its terms. Only for invoices that declare the extension. |
| BR-DEX-15 | XRechnung | warning | **Not implemented** | XRechnung extension (third party payments, sub-invoice lines, ...); faktur4j does not model its terms. Only for invoices that declare the extension. |

### XRechnung extension: Clean Vehicles Directive (BR-DE-CVD)

| Rule | Official | Severity | Status | Tested in / why not |
|---|---|---|---|---|
| BR-DE-CVD-01 | XRechnung | error | **Not implemented** | XRechnung extension for the Clean Vehicles Directive (CVD); faktur4j does not model its terms. Only for invoices that declare the CVD extension. |
| BR-DE-CVD-02 | XRechnung | error | **Not implemented** | XRechnung extension for the Clean Vehicles Directive (CVD); faktur4j does not model its terms. Only for invoices that declare the CVD extension. |
| BR-DE-CVD-03 | XRechnung | error | **Not implemented** | XRechnung extension for the Clean Vehicles Directive (CVD); faktur4j does not model its terms. Only for invoices that declare the CVD extension. |
| BR-DE-CVD-04 | XRechnung | error | **Not implemented** | XRechnung extension for the Clean Vehicles Directive (CVD); faktur4j does not model its terms. Only for invoices that declare the CVD extension. |
| BR-DE-CVD-05 | XRechnung | error | **Not implemented** | XRechnung extension for the Clean Vehicles Directive (CVD); faktur4j does not model its terms. Only for invoices that declare the CVD extension. |
| BR-DE-CVD-06-a | XRechnung | error | **Not implemented** | XRechnung extension for the Clean Vehicles Directive (CVD); faktur4j does not model its terms. Only for invoices that declare the CVD extension. |
| BR-DE-CVD-06-b | XRechnung | error | **Not implemented** | XRechnung extension for the Clean Vehicles Directive (CVD); faktur4j does not model its terms. Only for invoices that declare the CVD extension. |
| BR-TMP-CVD-01 | XRechnung | error | **Not implemented** | XRechnung extension for the Clean Vehicles Directive (CVD); faktur4j does not model its terms. Only for invoices that declare the CVD extension. |
