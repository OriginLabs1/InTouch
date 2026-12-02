# Building InTouch

## Requirements

- JDK 17 or newer (JDK 21 is used for releases).
- Android SDK with platform 36 and build-tools 35+.
- Gradle 8.14.3 via the included wrapper. No backend. No Rust/NDK toolchain: the iroh Android
  bindings are consumed as a prebuilt Maven AAR.

The `core` module is pure Kotlin/JVM and its tests run without an Android SDK:

```bash
./gradlew :core:test
```

The app also has a host JVM test that runs the real iroh core: two endpoints, a ticket, a QUIC
connection and an InTouch frame. It needs the desktop JNA jar, which the app declares only for
tests:

```bash
./gradlew :app:testDebugUnitTest
```

## Debug build

```bash
export ANDROID_HOME=$HOME/Android/Sdk     # or wherever the SDK lives
./gradlew :app:assembleDebug
# app/build/outputs/apk/debug/app-debug.apk
```

The debug variant uses the application id suffix `.debug`, so it can live next to a release
install without sharing data.

Native code is limited to `arm64-v8a` and `armeabi-v7a`. The iroh AAR ships 16 KB page-size
aligned `libiroh_ffi.so` and `libjnidispatch.so`; the desktop natives inside the iroh JVM jar are
excluded from packaging to avoid adding tens of megabytes of dead weight.

## Release build and signing

Signing is driven by environment variables so no key material is ever committed:

| Variable | Meaning |
| --- | --- |
| `INTOUCH_KEYSTORE_PATH` | Path to the `.jks` file |
| `INTOUCH_KEYSTORE_PASSWORD` | Keystore password |
| `INTOUCH_KEY_ALIAS` | Key alias |
| `INTOUCH_KEY_PASSWORD` | Key password |

If `INTOUCH_KEYSTORE_PATH` is unset, the release variant builds unsigned; that is useful for
inspecting the manifest but cannot be installed as an update.

Create a key once and keep it safe — losing it means every future update is a different app:

```bash
keytool -genkeypair -v -keystore intouch-release.jks -alias intouch-release \
  -keyalg RSA -keysize 4096 -validity 10950 \
  -dname "CN=InTouch, OU=Release Engineering, O=OriginLabs, C=NG"
```

Full signed build:

```bash
export INTOUCH_KEYSTORE_PATH=$HOME/.intouch-keys/intouch-release.jks
export INTOUCH_KEYSTORE_PASSWORD=...
export INTOUCH_KEY_ALIAS=intouch-release
export INTOUCH_KEY_PASSWORD=...

./scripts/build-release.sh
# dist/InTouch-<version>.apk
# dist/SHA256SUMS
# dist/signature.txt
```

The script runs the no-relay check, the core tests, the host transport tests, the release
assembly, and then verifies the APK signature with `apksigner`.

## Versioning

`version.properties` is the single source of truth:

```properties
versionName=0.3.0
versionCode=3
```

Both the app and the website download link use these values. Bump `versionCode` for every
release; Android refuses to install an update with a lower or equal code over an existing one.

## CI

- `.github/workflows/ci.yml` — no-relay check, core tests, debug build and lint on every push.
- `.github/workflows/release.yml` — on a `v*` tag, builds a signed APK from repository secrets
  and publishes a GitHub Release with checksums and the signing certificate.
- `.github/workflows/pages.yml` — deploys `site/` to Cloudflare Pages on changes to `site/`.

Cloudflare Pages rejects individual files above 25 MiB. The universal APK is ~29 MB because it
carries the iroh native library for both arm64 and armv7, so the site does not host it: the stable
`/downloads/InTouch-<version>.apk` path is a 302 in `site/_redirects` to the signed GitHub Release
asset. The QR code and every published link stay on `intouch.cculture.net`, while the bytes come
from GitHub. Keep the redirect in step with the version in `version.properties`.

Repository secrets used by the release workflow:

```
INTOUCH_KEYSTORE_BASE64        # base64 -w0 intouch-release.jks
INTOUCH_KEYSTORE_PASSWORD
INTOUCH_KEY_ALIAS
INTOUCH_KEY_PASSWORD
```

Pages secrets:

```
CLOUDFLARE_API_TOKEN
CLOUDFLARE_ACCOUNT_ID
```

## Verifying a published APK

```bash
sha256sum InTouch-0.3.0.apk        # compare with SHA256SUMS
keytool -printcert -jarfile InTouch-0.3.0.apk
```

The certificate SHA-256 on the download page must match. If an update has a different
certificate, do not install it over the old app — verify the source first.

## Notes for the aarch64 development host

The Android build tools ship x86-64 binaries. On an aarch64 machine, `aapt2` can be run through
a qemu wrapper and pointed at with `android.aapt2FromMavenOverride` in `~/.gradle/gradle.properties`.
This is a local development workaround only; CI runs on x86-64 and needs no override.
