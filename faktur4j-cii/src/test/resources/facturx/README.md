# Factur-X 1.09.2 / ZUGFeRD 2.5.2 schemas and Schematron

The XML schemas, the Schematron files and the XSLT compiled from them for the five profiles
MINIMUM, BASIC WL, BASIC, EN 16931 and EXTENDED, copied unchanged from the ZUGFeRD 2.5.2
information package (English, release date 2026-08-04) of FeRD, the German Forum
elektronische Rechnung Deutschland, published together with FNFE-MPE as Factur-X 1.09.2.

FeRD's terms of use state that "for the use of the ZUGFeRD Technical Artifacts (Schemata and
Schematron) the Apache 2.0 license conditions apply"; see
https://www.ferd-net.de/en/ueber-uns/ressourcen-1/veroeffentlichungen/disclaimer-and-rights-of-use-zugferd.

The files are used by the tests only (`FacturXConformanceTest`, `ProfileElementsTest`) and are
not part of the published library. To move to a new release, replace the files of every profile
and run the tests: `ProfileElementsTest` and `ProfileRuleSetsTest` fail and print the new lists
if the profiles changed.
