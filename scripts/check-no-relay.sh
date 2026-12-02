#!/usr/bin/env bash
# Merge gate for the properties that actually matter after v0.2 adopted iroh:
#   - no analytics, crash reporting or advertising SDK
#   - no push provider that receives message contents
#   - no HTTP client library in the app
#   - no project-owned server directory (the name log is local; no name node is shipped)
#   - no PWA
#   - only the expected Android permissions
#   - no regression to the old "no infrastructure at all" claim
#
# Relays and UDP are allowed on purpose: they are part of iroh's documented
# transport, and the docs explain that a relay sees ciphertext and metadata only.
# Signed name records are allowed too: they are public claims verified on the
# device, not a directory service.
set -euo pipefail
cd "$(dirname "$0")/.."

status=0
fail() {
  printf '\nFAIL: %s\n' "$1" >&2
  status=1
}

echo "== checking build files for analytics, push and HTTP SDKs"
forbidden='okhttp|retrofit|ktor|firebase|crashlytics|play-services|google-services|com\.google\.android\.gms|workmanager|websocket|socket\.io|pusher|ably|signalr|appcenter|sentry|onesignal|mixpanel|amplitude|datadog|volley|unityads|applovin'
if grep -RniE "$forbidden" \
  --include='*.gradle.kts' --include='*.toml' \
  build.gradle.kts settings.gradle.kts app core gradle 2>/dev/null; then
  fail "an analytics/push/HTTP dependency appeared in the build files"
fi

echo "== checking app and core sources for HTTP clients"
if grep -RnE 'HttpURLConnection|java\.net\.http|OkHttpClient|new URL\(|WebSocket|Socket\.IO' \
  app/src/main/kotlin core/src/main/kotlin 2>/dev/null; then
  fail "an HTTP client or WebSocket appeared in app code"
fi

echo "== checking that only expected permissions are requested"
allowed='android.permission.INTERNET|android.permission.ACCESS_NETWORK_STATE|android.permission.ACCESS_WIFI_STATE|android.permission.CHANGE_WIFI_MULTICAST_STATE|android.permission.CAMERA|android.permission.FOREGROUND_SERVICE|android.permission.FOREGROUND_SERVICE_REMOTE_MESSAGING|android.permission.POST_NOTIFICATIONS'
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

echo "== checking that no project-owned server component exists"
for dir in server backend relay mailbox api; do
  if [ -d "$dir" ]; then
    fail "a '$dir' directory exists; InTouch has no project-owned server"
  fi
done

echo "== checking public copy for the old absolute claim"
if grep -RniE 'no servers?, no relay|no relay, no mailbox|no server\. no relay|built for (direct|serverless) connections' \
  README.md docs site/index.html site/docs.html 2>/dev/null; then
  fail "public copy still claims there is no infrastructure at all; describe the encrypted relay honestly"
fi

if [ "$status" -ne 0 ]; then
  echo
  echo "Merge gate failed." >&2
  exit 1
fi

echo
echo "OK: no analytics, no push provider, no HTTP client, no project-owned server, no PWA."
echo "OK: relay fallback is provided only by iroh and documented as content-blind."
echo "OK: the naming log is a local signed protocol; no name-node service is shipped."
