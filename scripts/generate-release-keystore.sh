#!/usr/bin/env bash
set -euo pipefail

KEYSTORE_PATH="${1:-lalumana-release.jks}"
KEY_ALIAS="${2:-lalumana}"

if [ -f "$KEYSTORE_PATH" ]; then
  echo "Fail keystore '$KEYSTORE_PATH' sudah wujud. Memaparkan maklumat SHA-1:"
  keytool -list -v -keystore "$KEYSTORE_PATH" -alias "$KEY_ALIAS"
  exit 0
fi

echo "Menjana Release Keystore rasmi LaluMana? ($KEYSTORE_PATH, alias: $KEY_ALIAS)..."
keytool -genkeypair \
  -v \
  -keystore "$KEYSTORE_PATH" \
  -alias "$KEY_ALIAS" \
  -keyalg RSA \
  -keysize 2048 \
  -validity 10000

echo ""
echo "=== SIJIL SHA-1 & SHA-256 (Daftarkan di Google Cloud Console untuk kunci MAPS_API_KEY & Google Login) ==="
keytool -list -v -keystore "$KEYSTORE_PATH" -alias "$KEY_ALIAS" | grep -E "SHA1:|SHA256:" || true
echo ""
echo "=== BASE64 UNTUK GITHUB SECRET 'RELEASE_KEYSTORE_BASE64' ==="
base64 -w 0 "$KEYSTORE_PATH"
echo ""
