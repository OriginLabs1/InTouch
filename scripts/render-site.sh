#!/usr/bin/env bash
# Fills the download placeholders in site/index.html from dist/. Run once per release,
# then commit the rendered file.
set -euo pipefail
cd "$(dirname "$0")/.."

VERSION="$(sed -n 's/^versionName=//p' version.properties)"
APK="${1:-dist/InTouch-${VERSION}.apk}"
[ -f "$APK" ] || { echo "missing $APK — build the release first" >&2; exit 1; }

SHA="$(sha256sum "$APK" | cut -d' ' -f1)"
SIZE="$(du -m "$APK" | cut -f1) MB"
DATE="$(date -u +'%d %B %Y')"
CERT="$(cat dist/cert-sha256.txt 2>/dev/null | tr -d '\n' || true)"
[ -n "$CERT" ] || CERT="see dist/signature.txt"

python3 - "$APK" "$SHA" "$SIZE" "$DATE" "$CERT" <<'PY'
import pathlib, sys
apk, sha, size, date, cert = sys.argv[1:6]
path = pathlib.Path("site/index.html")
text = path.read_text(encoding="utf-8")
for token, value in {
    "__SHA256_APK__": sha,
    "__APK_SIZE__": size,
    "__RELEASE_DATE__": date,
    "__CERT_SHA256__": cert,
}.items():
    text = text.replace(token, value)
path.write_text(text, encoding="utf-8")
print(f"rendered {path} with {sha[:16]}… ({size})")
PY
