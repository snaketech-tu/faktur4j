#!/usr/bin/env bash
# Builds the project twice from clean, without caches, and fails if any produced jar differs.
set -euo pipefail
shopt -s inherit_errexit
cd "$(git rev-parse --show-toplevel)"

GRADLE="${GRADLE:-./gradlew}"

build() {
  "$GRADLE" -q clean assemble --no-build-cache --no-configuration-cache --rerun-tasks
  find . -path '*/build/libs/*.jar' -not -path './build-logic/*' -print0 | sort -z | xargs -0 sha256sum
}

first=$(build)
second=$(build)
if [ "$first" != "$second" ]; then
  echo "Builds are not reproducible:" >&2
  diff <(echo "$first") <(echo "$second") >&2 || true
  exit 1
fi
echo "Reproducible: both builds produced identical jars."
echo "$first"
