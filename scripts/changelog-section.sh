#!/usr/bin/env bash
# Prints the section of CHANGELOG.md for a version: the release notes.
#
#   scripts/changelog-section.sh 1.0.0
#   scripts/changelog-section.sh 1.0.0 --allow-unreleased
#
# Fails if the version has no section, if the section is empty, or if its heading does not carry a
# release date yet ("## [1.0.0] - Unreleased") and --allow-unreleased is not given.
set -euo pipefail
cd "$(git rev-parse --show-toplevel)"

version="${1:?Usage: changelog-section.sh <version> [--allow-unreleased]}"
allow_unreleased="${2:-}"

heading=$(grep -n -F -m 1 "## [$version]" CHANGELOG.md || true)
if [ -z "$heading" ]; then
  echo "CHANGELOG.md has no section \"## [$version]\"." >&2
  exit 1
fi
line="${heading%%:*}"
title="${heading#*:}"

if ! [[ "$title" =~ ^"## [$version] - "[0-9]{4}-[0-9]{2}-[0-9]{2}$ ]]; then
  if [ "$allow_unreleased" != "--allow-unreleased" ]; then
    echo "The heading \"$title\" in CHANGELOG.md needs the release date: \"## [$version] - YYYY-MM-DD\"." >&2
    exit 1
  fi
fi

# Everything up to the next version heading or the link definitions at the end of the file.
section=$(tail -n "+$((line + 1))" CHANGELOG.md | awk '/^## \[/ || /^\[[^]]+\]: / { exit } { print }')
if [ -z "$(echo "$section" | tr -d '[:space:]')" ]; then
  echo "The section \"$title\" in CHANGELOG.md is empty." >&2
  exit 1
fi
# Without the blank lines around it.
echo "$section" | sed -e '/./,$!d' | sed -e ':a' -e '/^\n*$/{$d;N;ba' -e '}'
