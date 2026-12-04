#!/usr/bin/env bash
# Uploads a release bundle to the Maven Central Portal and waits until Central has checked it.
#
#   CENTRAL_USERNAME=... CENTRAL_PASSWORD=... scripts/publish-to-central.sh <bundle.zip> <name>
#
# CENTRAL_USERNAME and CENTRAL_PASSWORD are the two parts of a user token of the Portal.
# CENTRAL_PUBLISHING_TYPE says what happens after the checks:
#   USER_MANAGED (default)  the deployment waits in the Portal until someone presses "Publish"
#   AUTOMATIC               the deployment is published at once
# A published version cannot be changed or removed.
set -euo pipefail

bundle="${1:?Usage: publish-to-central.sh <bundle.zip> <name>}"
name="${2:?Usage: publish-to-central.sh <bundle.zip> <name>}"
: "${CENTRAL_USERNAME:?CENTRAL_USERNAME is not set}"
: "${CENTRAL_PASSWORD:?CENTRAL_PASSWORD is not set}"
publishing_type="${CENTRAL_PUBLISHING_TYPE:-USER_MANAGED}"
api="${CENTRAL_API:-https://central.sonatype.com/api/v1/publisher}"

case "$publishing_type" in
  USER_MANAGED | AUTOMATIC) ;;
  *)
    echo "CENTRAL_PUBLISHING_TYPE must be USER_MANAGED or AUTOMATIC, not \"$publishing_type\"." >&2
    exit 1
    ;;
esac
if ! [[ "$name" =~ ^[A-Za-z0-9._-]+$ ]]; then
  echo "The name \"$name\" may only hold letters, digits, dots, hyphens and underscores." >&2
  exit 1
fi
if [ ! -f "$bundle" ]; then
  echo "There is no bundle at $bundle." >&2
  exit 1
fi

# The token goes to curl in a file that only this user can read, not on the command line.
headers=$(mktemp)
trap 'rm -f "$headers"' EXIT
chmod 600 "$headers"
printf 'Authorization: Bearer %s\n' "$(printf '%s:%s' "$CENTRAL_USERNAME" "$CENTRAL_PASSWORD" | base64 | tr -d '\n')" \
  > "$headers"

echo "Uploading $(basename "$bundle") as \"$name\" ($publishing_type)"
deployment=$(curl --fail-with-body -sS -X POST -H "@$headers" \
  -F "bundle=@$bundle;type=application/octet-stream" \
  "$api/upload?name=$name&publishingType=$publishing_type")
if ! [[ "$deployment" =~ ^[A-Za-z0-9-]+$ ]]; then
  echo "The Portal did not answer with a deployment id: $deployment" >&2
  exit 1
fi
echo "Deployment $deployment"

# Central checks the bundle in the background; that takes from seconds to several minutes.
for _ in $(seq 1 90); do
  status=$(curl --fail-with-body -sS -X POST -H "@$headers" "$api/status?id=$deployment")
  state=$(echo "$status" | jq -r '.deploymentState')
  case "$state" in
    PENDING | VALIDATING)
      sleep 10
      ;;
    VALIDATED)
      echo "Central accepted the deployment. It is published once you press \"Publish\" at"
      echo "https://central.sonatype.com/publishing/deployments"
      exit 0
      ;;
    PUBLISHING | PUBLISHED)
      echo "Central accepted the deployment and publishes it (state $state)."
      exit 0
      ;;
    FAILED)
      echo "Central refused the deployment:" >&2
      echo "$status" | jq '.errors' >&2
      exit 1
      ;;
    *)
      echo "Unknown deployment state \"$state\": $status" >&2
      exit 1
      ;;
  esac
done
echo "Central did not finish checking deployment $deployment within 15 minutes." >&2
echo "See https://central.sonatype.com/publishing/deployments" >&2
exit 1
