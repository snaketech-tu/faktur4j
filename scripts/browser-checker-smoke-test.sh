#!/usr/bin/env bash
# Builds the browser checker and tries it in Chromium: a hybrid invoice drawn by faktur4j must be
# valid as far as the page can check it, and invoices whose XML was changed after drawing must show exactly the expected problems.
# The page must not ask for anything outside the site. See scripts/browser-checker-test.mjs.
#
# Needs Node.js 22 or later. Installs Playwright into build/browser-test with npm ci, exactly as
# locked in scripts/browser-test/package-lock.json, unless SKIP_PLAYWRIGHT_INSTALL=true (for
# machines where it is installed there already).
set -euo pipefail
shopt -s inherit_errexit
cd "$(git rev-parse --show-toplevel)"

GRADLE="${GRADLE:-./gradlew}"

"$GRADLE" -q :faktur4j-cli:installDist :faktur4j-web:site
faktur4j=faktur4j-cli/build/install/faktur4j/bin/faktur4j

work=$(mktemp -d)
trap 'rm -rf "$work"' EXIT

# A hybrid invoice whose visible part faktur4j draws from the XML: everything matches.
"$faktur4j" create docs/examples/invoice.json --render --language de -o "$work/valid.pdf"
# The visible invoice alone, and the XML changed in two ways: a total that breaks the business
# rules too, and an IBAN that is still a well-formed account number.
"$faktur4j" render docs/examples/invoice.json --language de -o "$work/visible.pdf"
"$faktur4j" create docs/examples/invoice.json -o "$work/invoice.xml"
sed 's|<ram:GrandTotalAmount>[^<]*</ram:GrandTotalAmount>|<ram:GrandTotalAmount>9999.99</ram:GrandTotalAmount>|' \
  "$work/invoice.xml" > "$work/total.xml"
sed 's|<ram:IBANID>DE02120300000000202051</ram:IBANID>|<ram:IBANID>DE02120300000000202000</ram:IBANID>|' \
  "$work/invoice.xml" > "$work/iban.xml"
if cmp -s "$work/invoice.xml" "$work/total.xml" || cmp -s "$work/invoice.xml" "$work/iban.xml"; then
  echo "The example invoice changed; adjust the changes this test makes to it." >&2
  exit 1
fi
"$faktur4j" embed "$work/visible.pdf" "$work/total.xml" -o "$work/total.pdf"
"$faktur4j" embed "$work/visible.pdf" "$work/iban.xml" -o "$work/iban.pdf"

mkdir -p build/browser-test
cd build/browser-test
if [ "${SKIP_PLAYWRIGHT_INSTALL:-false}" != true ]; then
  cp ../../scripts/browser-test/package.json ../../scripts/browser-test/package-lock.json .
  npm ci --no-audit --no-fund > /dev/null
  npx playwright install --with-deps chromium > /dev/null
fi
# The page cannot see the relationship and MIME type of the embedded file (HYB-13), so a valid
# invoice is "partial": valid as far as checked.
node ../../scripts/browser-checker-test.mjs ../../faktur4j-web/build/site \
  "$work/valid.pdf=partial:HYB-13" \
  "$work/total.pdf=invalid:BR-CO-15,BR-CO-16,VIS-08,HYB-13" \
  "$work/iban.pdf=invalid:BR-DE-19,VIS-10,HYB-13" \
  "$work/visible.pdf=invalid:HYB-01,HYB-05" \
  "$work/invoice.xml=xml"
