# InTouch

**A private line between two phones.**

InTouch is a native Android messenger that sends messages **directly** from one device to
another. No account. No server. No relay. No mailbox. If the other phone is not reachable,
the message waits on the sender's phone — not on someone else's computer.

- Website and documentation: **https://intouch.cculture.net**
- Download: **[InTouch 0.1.0 APK](https://intouch.cculture.net/downloads/InTouch-0.1.0.apk)**
- Source: https://github.com/OriginLabs1/InTouch
- License: AGPL-3.0

Developed by **Sir Collins Tech-Agency** and released by **OriginLabs**.

---

## What v0.1 is

A small, working, alpha-quality Android app for one-to-one conversations:

- **Native Android** — Kotlin, Jetpack Compose, minSdk 26. Not a PWA, no web build, no wrapper.
- **Direct transport** — one TCP socket between two devices. Optional LAN discovery via
  DNS-SD, plus QR-code and address pairing for networks where discovery is blocked.
- **End-to-end encryption** — P-256 ECDH (ephemeral + static), HKDF-SHA256, AES-256-GCM per
  message, ECDSA-signed handshake transcript.
- **Pinned identities** — a QR scan pins the peer's public key; a twelve-group safety number
  can be compared in person.
- **Encrypted at rest** — names and message text are sealed with a non-exportable Android
  Keystore key.
- **Offline queue** — undelivered messages stay in the local outbox and flush on the next
  direct session, in order, with acknowledgement.
- **No infrastructure** — there is no backend directory in this repository, because there is
  no backend.

## What v0.1 is not

Saying this plainly is part of the design:

- **Not audited.** The protocol composes standard primitives, but no independent review has
  happened. Treat it as alpha software.
- **No Double Ratchet / MLS.** Session keys are fresh per connection; there is no per-message
  ratchet and no post-compromise recovery yet.
- **Foreground only.** Both people need the app open. There is no push service and no
  background delivery in this release.
- **No metadata padding.** An observer on the network can see that two addresses are talking,
  when, and roughly how much.
- **One device, no backup.** Lose the phone, lose the identity and the history.
- **1:1 only.** No groups, no iOS client in this release.

Read [the threat model](docs/THREAT-MODEL.md) before trusting it with anything that matters.

## Install

1. Download `InTouch-0.1.0.apk` from the [website](https://intouch.cculture.net/#download)
   or the [GitHub release](https://github.com/OriginLabs1/InTouch/releases/tag/v0.1.0).
2. Allow your browser to install unknown apps when Android asks.
3. Verify the SHA-256 against `SHA256SUMS` if you want to be sure of the file.
4. Install, open, pick a name, and show your code to the other person.

Updates install over the top and keep your identity as long as the signing key does not change.
The certificate fingerprint is published on the download page.

Obtainium users can add `https://github.com/OriginLabs1/InTouch` as a source.

## Build

Requirements: JDK 17+, Android SDK 36, no backend, no API keys.

```bash
./gradlew :core:test          # protocol and crypto tests (pure Kotlin)
./gradlew :app:assembleDebug  # debug APK
./gradlew :app:lint           # Android lint
```

Release signing reads four environment variables — `INTOUCH_KEYSTORE_PATH`,
`INTOUCH_KEYSTORE_PASSWORD`, `INTOUCH_KEY_ALIAS`, `INTOUCH_KEY_PASSWORD` — and otherwise
produces an unsigned release build. See [docs/BUILD.md](docs/BUILD.md).

## Project layout

```
core/    Pure Kotlin JVM module: crypto, handshake, framing, envelopes, pairing, safety numbers
app/     Native Android app: Compose UI, SQLite, Keystore vault, NSD discovery, TCP sessions
site/    Static website for intouch.cculture.net (no framework, no trackers)
docs/    Protocol, threat model, privacy, build notes, roadmap
scripts/ Verification and release helpers, including the no-relay check
```

## Verify the "no relay" claim

The repository ships a check that fails if an HTTP client, push service, analytics SDK or
relay-shaped dependency enters the app:

```bash
./scripts/check-no-relay.sh
```

It runs in CI on every push. The app's only socket code is the direct peer connection in
`app/src/main/kotlin/net/cculture/intouch/net/`.

## Contributing

Issues and pull requests are welcome, especially protocol review, Android networking edge
cases and accessibility. Please keep the project's constraints intact: no relay, no account
system, no analytics, no PWA.

## License

GNU Affero General Public License v3.0. See [LICENSE](LICENSE).

Developed by Sir Collins Tech-Agency. Released by OriginLabs.
