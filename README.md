# InTouch

**A private line between two phones — anywhere.**

InTouch is a native Android messenger with end-to-end encryption, no account, no phone number
and no analytics. Two devices find each other through [iroh](https://iroh.computer), a public
peer-to-peer transport: they connect directly when the network allows it, punch through NAT
where they can, and fall back to an encrypted relay when they cannot. Messages are sealed on
the device before any of that happens. **There is no server that can read your messages.**

- Website and documentation: **https://intouch.cculture.net**
- Get InTouch: **[signed 0.3.0 APK](https://intouch.cculture.net/downloads/InTouch-0.3.0.apk)**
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

## What v0.3 is

A small, working, alpha-quality Android app for one-to-one conversations:

- **Native Android** — Kotlin, Jetpack Compose, minSdk 26. Not a PWA, no web build, no wrapper.
- **Worldwide transport** — an iroh QUIC endpoint with a stable node ticket. Direct connections
  are preferred; hole punching handles most NATs; an encrypted relay forwards opaque packets when
  a direct path cannot be established. The same app still uses a direct TCP socket on a LAN.
- **End-to-end encryption** — P-256 ECDH (ephemeral + static), HKDF-SHA256, AES-256-GCM per
  message, ECDSA-signed handshake transcript. The relay sees QUIC ciphertext, never the message.
- **Pinned identities** — a QR scan pins the peer's P-256 public key and its transport ticket.
  A twelve-group safety number can be compared in person.
- **A local lock** — a phrase of three or more words gates a cold start and "Lock now". Only a
  salted verifier is stored; the phrase is never sent anywhere and never becomes the identity key.
- **A written recovery kit** — twelve words seal the identity, transport seed and current handle.
  Restoring on a new phone keeps the same key, so safety numbers do not change.
- **A signed handle** — `@name` is an owner-signed, mined claim with a sequence, a lease and an
  optional revocation. First-write-wins and renewal are checked offline by every client. Public
  name nodes are specified but not operated yet, so global uniqueness is not claimed.
- **Background listening** — a foreground service keeps the endpoint open with a quiet ongoing
  notification, so a message can arrive while the screen is off.
- **Encrypted at rest** — names, message text, the recovery phrase and the recovery blob are
  sealed with a non-exportable Android Keystore key.
- **Offline queue** — undelivered messages stay in the local outbox and flush on the next
  session, in order, with acknowledgement.

The naming rules, the recovery format and the local lock are documented in
[docs/NAME-SYSTEM.md](docs/NAME-SYSTEM.md), [docs/adr/0002-name-system.md](docs/adr/0002-name-system.md)
and the [threat model](docs/THREAT-MODEL.md).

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
- **Out-of-the-box** — install the APK, choose a name and a handle, write down one kit, show or
  scan one code. No account, no configuration, no onboarding quiz.

## What v0.3 is not

Saying this plainly is part of the design:

- **Not audited.** The protocol composes standard primitives, but no independent review has
  happened. Treat it as alpha software.
- **No Double Ratchet / MLS.** Session keys are fresh per connection; there is no per-message
  ratchet and no post-compromise recovery yet.
- **No server-side mailbox.** Background listening only works while the process and the
  foreground service are alive. If the app is force-stopped, the phone is off, or there is no
  network, the message waits on the sender's device. It is not held by a relay.
- **No global username authority.** The naming protocol is real and tested, but the project does
  not operate public name nodes. A handle is cryptographically bound to one key and unique among
  the records a device has seen, not across every install yet.
- **No multi-device sync.** A recovery kit restores the same identity on a new phone; it does not
  merge two live phones, and the new phone starts with an empty message history.
- **No reset link.** Lose the written kit and the phone, and the identity is gone. The project
  cannot recover it.
- **Metadata is visible to infrastructure.** Relays and discovery can see node ids, addresses,
  timing and packet sizes. They cannot see message text, names or keys.
- **No metadata padding.** Message lengths and connection times are not hidden.
- **1:1 only.** No groups, no iOS client in this release.

Read [the threat model](docs/THREAT-MODEL.md), [the name system](docs/NAME-SYSTEM.md) and
[the transport ADR](docs/adr/0001-global-transport.md) before trusting it with anything that
matters.

## Install

1. Get `InTouch-0.3.0.apk` from the [website](https://intouch.cculture.net/#download)
   or the [GitHub release](https://github.com/OriginLabs1/InTouch/releases/tag/v0.3.0).
2. Allow your browser to install unknown apps when Android asks.
3. Verify the SHA-256 against `SHA256SUMS` if you want to be sure of the file.
4. Install, open, pick a name, a handle and an unlock phrase, then write down the recovery kit.
5. Show your code — or send the invite link — to the other person.
6. Allow notifications if you want to know when a message arrives while the app is in the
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
core/    Pure Kotlin JVM module: crypto, handshake, framing, envelopes, pairing, names, recovery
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
- The **name log is not a service** in v0.3. Claims are signed records, checked by the client. A
  future name node would store public claims only; it could hide a record, but it could not forge
  an owner or read a message. No such node is operated by this project yet.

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
