# InTouch

**A private line between two phones — anywhere.**

InTouch is a native Android messenger with end-to-end encryption, no account, no phone number
and no analytics. Two devices find each other through [iroh](https://iroh.computer), a public
peer-to-peer transport: they connect directly when the network allows it, punch through NAT
where they can, and fall back to an encrypted relay when they cannot. Messages are sealed on
the device before any of that happens. **There is no server that can read your messages.**

- Website and documentation: **https://intouch.cculture.net**
- Get InTouch: **[signed 0.2.0 APK](https://intouch.cculture.net/downloads/InTouch-0.2.0.apk)**
- Source: https://github.com/OriginLabs1/InTouch
- License: AGPL-3.0

Developed by **Sir Collins Tech-Agency** and released by **OriginLabs**.

---

## The short version

> A private line between two phones. We build the line. We do not stand on it.

The [manifesto](docs/MANIFESTO.md) sets out the nine beliefs InTouch is measured against. The
[assurance](docs/ASSURANCE.md) is the checkable boundary: what it promises, what it explicitly
does not, and how to verify a release. Both are also published at
**[intouch.cculture.net/manifesto](https://intouch.cculture.net/manifesto)**.

Assurance is a boundary, not a slogan.

---

## What v0.2 is

A small, working, alpha-quality Android app for one-to-one conversations:

- **Native Android** — Kotlin, Jetpack Compose, minSdk 26. Not a PWA, no web build, no wrapper.
- **Worldwide transport** — an iroh QUIC endpoint with a stable node ticket. Direct connections
  are preferred; hole punching handles most NATs; an encrypted relay forwards opaque packets when
  a direct path cannot be established. The same app still uses a direct TCP socket on a LAN.
- **End-to-end encryption** — P-256 ECDH (ephemeral + static), HKDF-SHA256, AES-256-GCM per
  message, ECDSA-signed handshake transcript. The relay sees QUIC ciphertext, never the message.
- **Pinned identities** — a QR scan pins the peer's P-256 public key and its transport ticket.
  A twelve-group safety number can be compared in person.
- **Background listening** — a foreground service keeps the endpoint open with a quiet ongoing
  notification, so a message can arrive while the screen is off.
- **Encrypted at rest** — names and message text are sealed with a non-exportable Android
  Keystore key.
- **Offline queue** — undelivered messages stay in the local outbox and flush on the next
  session, in order, with acknowledgement.

## Design benchmark

[Keet](https://keet.io) is the benchmark for how InTouch should feel: a dark canvas, bold and
generous type, pill-shaped actions, rounded cards and one bright gradient instead of decoration.
The benchmark is about craft, not imitation — InTouch does one thing (a private 1:1 line) and the
interface stays out of the way of it.

The app also has to remain:

- **Lovable** — plain language, honest limits, no dark patterns, no dead ends.
- **Lightweight** — one small APK, Compose and the existing dependencies only. No icon pack, no
  animation library, no analytics SDK. Hand-drawn vector paths replace a 2 MB icon dependency.
- **Universal** — Android 8.0+, arm64 and armv7, phone-sized layouts first, readable at large
  font scales, usable on a slow connection.
- **Adaptive** — the layout follows the width it is given and the theme tokens stay in one place,
  so a tablet or a future platform client can reuse the same visual language.
- **Future-proof** — protocol, transport and UI are separate; a new transport or a new screen does
  not require rewriting the crypto or the design system.
- **Out-of-the-box** — install the APK, name the device, show or scan one code. No account, no
  configuration, no onboarding quiz.

## What v0.2 is not

Saying this plainly is part of the design:

- **Not audited.** The protocol composes standard primitives, but no independent review has
  happened. Treat it as alpha software.
- **No Double Ratchet / MLS.** Session keys are fresh per connection; there is no per-message
  ratchet and no post-compromise recovery yet.
- **No server-side mailbox.** Background listening only works while the process and the
  foreground service are alive. If the app is force-stopped, the phone is off, or there is no
  network, the message waits on the sender's device. It is not held by a relay.
- **Metadata is visible to infrastructure.** Relays and discovery can see node ids, addresses,
  timing and packet sizes. They cannot see message text, names or keys.
- **No metadata padding.** Message lengths and connection times are not hidden.
- **One device, no backup.** Lose the phone, lose the identity and the history.
- **1:1 only.** No groups, no iOS client in this release.

Read [the threat model](docs/THREAT-MODEL.md) and
[the transport ADR](docs/adr/0001-global-transport.md) before trusting it with anything that
matters.

## Install

1. Get `InTouch-0.2.0.apk` from the [website](https://intouch.cculture.net/#download)
   or the [GitHub release](https://github.com/OriginLabs1/InTouch/releases/tag/v0.2.0).
2. Allow your browser to install unknown apps when Android asks.
3. Verify the SHA-256 against `SHA256SUMS` if you want to be sure of the file.
4. Install, open, pick a name, and show your code — or send the invite link — to the other person.
5. Allow notifications if you want to know when a message arrives while the app is in the
   background. The app also asks for a persistent listener notification; that is how Android
   keeps a background connection alive.

Updates install over the top and keep your identity as long as the signing key does not change.
The certificate fingerprint is published on the download page.

Obtainium users can add `https://github.com/OriginLabs1/InTouch` as a source.

## Build

Requirements: JDK 17+, Android SDK 36, no backend, no API keys. The iroh Android bindings are a
prebuilt Maven AAR; no Rust or NDK toolchain is needed.

```bash
./gradlew :core:test                 # protocol, crypto and pairing tests (pure Kotlin)
./gradlew :app:testDebugUnitTest     # host tests, including a real two-endpoint iroh exchange
./gradlew :app:assembleDebug         # debug APK
./gradlew :app:lint                  # Android lint
```

The app ships only `arm64-v8a` and `armeabi-v7a` native libraries. Release signing reads four
environment variables — `INTOUCH_KEYSTORE_PATH`, `INTOUCH_KEYSTORE_PASSWORD`,
`INTOUCH_KEY_ALIAS`, `INTOUCH_KEY_PASSWORD` — and otherwise produces an unsigned release build.
See [docs/BUILD.md](docs/BUILD.md).

## Project layout

```
core/    Pure Kotlin JVM module: crypto, handshake, framing, envelopes, pairing, safety numbers
app/     Native Android app: Compose UI, SQLite, Keystore vault, NSD discovery,
         TCP + iroh transport, foreground listener, notifications
site/    Static website for intouch.cculture.net (no framework, no trackers)
docs/    Protocol, threat model, privacy, build notes, roadmap, ADRs
scripts/ Verification and release helpers
```

## What “no readable server” means

InTouch does not run a backend. It has no directory, no account database and no message store.
The two phones use iroh’s public infrastructure:

- **n0 DNS/pkarr discovery** publishes a node id and its current addresses. It sees lookups, not
  message contents.
- **n0 relays** forward opaque QUIC packets when a direct path is blocked. They can see that two
  node ids are talking, when, and roughly how much. They cannot decrypt the QUIC stream, and the
  InTouch envelope is sealed again inside it.
- The relay is **not a mailbox**. It does not hold messages for an offline recipient. That is why
  “no server-side mailbox” and “encrypted relay fallback” can both be true.

The only alternative that removes even this metadata would be a direct-only build, which fails
on ordinary mobile networks. v0.1 was that build; its limitation is documented in the ADR.

## Verify the claims

The repository ships a merge gate that fails if analytics, a push provider, an HTTP client SDK,
a project-owned server directory or a PWA enters the tree:

```bash
./scripts/check-no-relay.sh
```

It runs in CI on every push. It does **not** ban iroh, UDP or relays, because those are now part
of the documented transport.

## Contributing

Issues and pull requests are welcome, especially protocol review, Android networking edge cases,
battery/background behaviour and accessibility. Please keep the project's constraints intact: no
account system, no analytics, no push provider, no PWA, and no server that can read messages.

## License

GNU Affero General Public License v3.0. See [LICENSE](LICENSE).

Developed by Sir Collins Tech-Agency. Released by OriginLabs.
