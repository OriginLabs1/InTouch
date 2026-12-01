#!/usr/bin/env bash
# Fails if anything relay-shaped, HTTP-client-shaped, push-shaped or analytics-shaped
# enters the build. InTouch is direct peer-to-peer only; this is a merge gate.
set -euo pipefail
cd "$(dirname "$0")/.."

status=0
fail() {
  printf '\nFAIL: %s\n' "$1" >&2
  status=1
}

echo "== checking build files for network / analytics dependencies"
forbidden='okhttp|retrofit|ktor|firebase|crashlytics|play-services|google-services|com\.google\.android\.gms|workmanager|websocket|socket\.io|pusher|ably|signalr|appcenter'
if grep -RniE "$forbidden" \
  --include='*.gradle.kts' --include='*.toml' \
  build.gradle.kts settings.gradle.kts app core gradle 2>/dev/null; then
  fail "a relay/HTTP/analytics dependency appeared in the build files"
fi

echo "== checking app and core sources for HTTP clients or relay endpoints"
if grep -RnE 'HttpURLConnection|java\.net\.http|OkHttpClient|new URL\(|WebSocket|relay\.|turn:|stun:' \
  app/src/main/kotlin core/src/main/kotlin 2>/dev/null; then
  fail "an HTTP client, WebSocket or relay endpoint appeared in app code"
fi

echo "== checking that only expected permissions are requested"
allowed='android.permission.INTERNET|android.permission.ACCESS_NETWORK_STATE|android.permission.ACCESS_WIFI_STATE|android.permission.CHANGE_WIFI_MULTICAST_STATE|android.permission.CAMERA'
while IFS= read -r permission; do
  name="$(printf '%s' "$permission" | sed -E 's/.*android:name="([^"]+)".*/\1/')"
  if ! printf '%s' "$name" | grep -qE "^($allowed)$"; then
    fail "unexpected permission: $name"
  fi
done < <(grep -oE '<uses-permission[^>]*android:name="[^"]+"' app/src/main/AndroidManifest.xml)

echo "== checking that the website is not a PWA"
if find site -maxdepth 3 \( -name 'sw.js' -o -name 'service-worker.js' -o -name 'manifest.webmanifest' -o -name 'manifest.json' \) -print | grep -q .; then
  fail "a service worker or web app manifest appeared in site/ (InTouch is not a PWA)"
fi

echo "== checking that no server component exists"
for dir in server backend relay mailbox api; do
  if [ -d "$dir" ]; then
    fail "a '$dir' directory exists; InTouch has no server component"
  fi
done

if [ "$status" -ne 0 ]; then
  echo
  echo "No-relay check failed." >&2
  exit 1
fi

echo
echo "OK: no relay, no HTTP client, no analytics, no push, no PWA."
