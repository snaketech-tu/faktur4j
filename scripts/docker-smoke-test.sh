#!/usr/bin/env bash
# Builds the Docker image and checks that it works: the REST server answers, and the tool converts
# an ordinary PDF with Ghostscript, embeds an invoice and produces a PDF/A-3 hybrid invoice (whose
# visible page does not match the XML, which validate reports), and a valid hybrid invoice with a
# visible invoice that it draws itself.
set -euo pipefail
shopt -s inherit_errexit
cd "$(git rev-parse --show-toplevel)"

IMAGE="${IMAGE:-faktur4j:smoke-test}"
PORT="${PORT:-18080}"

# CI builds the image beforehand with the layer cache of GitHub Actions and sets SKIP_BUILD=true.
if [ "${SKIP_BUILD:-false}" != true ]; then
  "${GRADLE:-./gradlew}" -q :faktur4j-cli:installDist
  docker build -q -t "$IMAGE" . > /dev/null
fi

work=$(mktemp -d)
container=""
cleanup() {
  if [ -n "$container" ]; then
    docker rm -f "$container" > /dev/null 2>&1 || true
  fi
  rm -rf "$work"
}
trap cleanup EXIT
# The container runs as its own user, which has to be able to write the results.
chmod 777 "$work"
cp docs/examples/invoice.json "$work/invoice.json"

echo "1. The REST server answers"
container=$(docker run -d -p "127.0.0.1:$PORT:8080" "$IMAGE")
for attempt in $(seq 1 30); do
  if curl -fsS "http://127.0.0.1:$PORT/health" > "$work/health.json" 2> /dev/null; then
    break
  fi
  if [ "$attempt" = 30 ]; then
    echo "The server did not answer within 30 seconds." >&2
    docker logs "$container" >&2
    exit 1
  fi
  sleep 1
done
grep -q '"status": "ok"' "$work/health.json"

echo "2. The server turns the example invoice into XML"
curl -fsS -H "Content-Type: application/json" --data-binary "@$work/invoice.json" \
  "http://127.0.0.1:$PORT/v1/invoice/xml" > "$work/invoice.xml"
grep -q '<rsm:CrossIndustryInvoice' "$work/invoice.xml"
curl -fsS -H "Content-Type: application/xml" --data-binary "@$work/invoice.xml" \
  "http://127.0.0.1:$PORT/v1/invoice/validate" | grep -q '"valid": true'

echo "3. The tool converts an ordinary PDF and embeds the invoice; validate sees the visible page differ"
docker run --rm -v "$work:/work" --entrypoint gs "$IMAGE" -q -dBATCH -dNOPAUSE -sDEVICE=pdfwrite \
  -sOutputFile=/work/plain.pdf \
  -c "/Helvetica findfont 12 scalefont setfont 72 720 moveto (Invoice 2026-1002) show showpage"
docker run --rm -v "$work:/work" "$IMAGE" create /work/invoice.json --pdf /work/plain.pdf --convert-pdf \
  -o /work/hybrid.pdf
docker run --rm -v "$work:/work" "$IMAGE" verify-pdf /work/hybrid.pdf
# The visible page shows only a heading, not the invoice of the XML: the embedding is right, but
# the comparison of the visible PDF with the XML fails, as it has to.
if docker run --rm -v "$work:/work" "$IMAGE" validate /work/hybrid.pdf > "$work/hybrid.txt"; then
  echo "A PDF that does not show the invoice of its XML was accepted." >&2
  exit 1
fi
grep -q 'VIS-08' "$work/hybrid.txt"
if grep -q 'HYB-' "$work/hybrid.txt"; then
  echo "The invoice was not embedded as ZUGFeRD and Factur-X ask:" >&2
  cat "$work/hybrid.txt" >&2
  exit 1
fi

echo "4. Without conversion an ordinary PDF is refused"
if docker run --rm -v "$work:/work" "$IMAGE" create /work/invoice.json --pdf /work/plain.pdf \
  -o /work/refused.pdf 2> "$work/refused.txt"; then
  echo "An ordinary PDF was accepted without conversion." >&2
  exit 1
fi
grep -q 'The PDF is not PDF/A' "$work/refused.txt"

echo "5. The tool draws the visible invoice itself"
docker run --rm -v "$work:/work" "$IMAGE" create /work/invoice.json --render -o /work/rendered.pdf
docker run --rm -v "$work:/work" "$IMAGE" verify-pdf /work/rendered.pdf
docker run --rm -v "$work:/work" "$IMAGE" validate /work/rendered.pdf

echo "The Docker image works."
