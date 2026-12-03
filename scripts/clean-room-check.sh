#!/usr/bin/env bash
# Clean-room rule: no code from mustangproject may enter this repository.
# Fails if its package names or Maven coordinates appear anywhere in tracked sources or build files.
# Dependencies are additionally blocked by the resolution rule in the faktur4j.java-library convention plugin.
set -euo pipefail
cd "$(git rev-parse --show-toplevel)"

pattern='org[.]mustangproject|org/mustangproject'
# This script and the enforcer rule name the banned coordinates on purpose.
allowed='^(scripts/clean-room-check[.]sh|build-logic/src/main/kotlin/faktur4j[.]java-library[.]gradle[.]kts|CONTRIBUTING[.]md)$'

hits=$(git ls-files -z | grep -zvE "$allowed" | xargs -0 -r grep -nE "$pattern" -- || true)
if [ -n "$hits" ]; then
  echo "Clean-room check failed: references to mustangproject found:" >&2
  echo "$hits" >&2
  exit 1
fi
echo "Clean-room check passed."
