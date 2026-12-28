#!/usr/bin/env bash
# Generate an upload keystore for Google Play App Signing (DO NOT commit .jks to Git!)
set -euo pipefail

KEYSTORE_FILE="upload-keystore.jks"
KEY_ALIAS="redmiwatch-upload"

echo "1) Generating $KEYSTORE_FILE ..."
keytool -genkeypair -v \
  -keystore "$KEYSTORE_FILE" \
  -alias "$KEY_ALIAS" \
  -keyalg RSA \
  -keysize 2048 \
  -validity 10000

echo ""
echo "2) Base64 output for GitHub Secret ANDROID_KEYSTORE_BASE64:"
if base64 --help 2>&1 | grep -q -- "-w"; then
  base64 -w 0 "$KEYSTORE_FILE" > "${KEYSTORE_FILE}.base64"
else
  base64 "$KEYSTORE_FILE" | tr -d '\n' > "${KEYSTORE_FILE}.base64"
fi
echo "Saved to ${KEYSTORE_FILE}.base64 — add its contents to GitHub Secrets and delete both local backup copies securely."
