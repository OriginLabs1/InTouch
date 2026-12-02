# Architecture

InTouch is deliberately two Gradle modules and one Compose activity.

```
core/   pure Kotlin/JVM
  Crypto.kt        JCA wrappers: P-256 ECDH/ECDSA, HKDF-SHA256, AES-256-GCM, canonical encoding
  Identity.kt      key pair + display name, public identity, handle/fingerprint derivation
  Handshake.kt     hello/transcript/auth, session key derivation
  Frames.kt        4-byte length + 1-byte type framing, bounded
  Envelope.kt      per-message AES-GCM seal/open, message model, replay-safe ids
  Pairing.kt       intouch://pair and https://…/join URI build/parse (untrusted input)
  NameSystem.kt    handle rules, signed claims, proof of work, first-write-wins/leases
  Recovery.kt      12-word recovery kit, PBKDF2 seal/open, local unlock verifier
  SafetyNumber.kt  12-group human comparison
  Protocol.kt      version, limits, timeouts, frame types

app/    Android
  data/  Vault (Keystore), IdentityStore, SecurityStore (lock/recovery),
         NameRegistry (local signed log), IntouchDatabase (SQLite), models
  net/   LocalAddress, LanDiscovery (NsdManager), PeerServer, PeerLink,
         IrohTransport, PeerSession, SessionManager
  ui/    theme, components, screens, one controller
  InTouchController.kt   app state + orchestration, no Android UI types
  InTouchApp.kt          process-wide controller, iroh Android context
  InTouchService.kt      foreground listener
  Notifications.kt       channels and message notifications
  MainActivity.kt        edge-to-edge host, deep link and notification intake
```

## Why this split

The protocol and crypto code is the part worth testing and reviewing. Keeping it in a pure JVM
module means it can be tested without an emulator, reused by a future client, and audited
without reading Android glue. The Android module contains no hand-rolled cryptography: it
calls `core`.

## Interface

The visual language is benchmarked against Keet: a near-black canvas, bold display type, pill
CTAs, 22–30 dp cards, circular gradient avatars and one violet→azure→mint sweep. The rules that
keep it InTouch rather than a copy:

- **Tokens first.** Colours, gradients and type live in `ui/theme/Theme.kt`. Screens use
  `MaterialTheme` roles (`background`, `surface`, `onSurfaceVariant`, `outline`) so a palette
  change is one file, not a hunt through layouts.
- **No heavy UI dependency.** The tab bar and the chat glyph are drawn from foundation and a
  short vector path. The app ships `material-icons-core`, not the multi-megabyte extended set.
- **One primary action per screen.** Gradient is reserved for the next step; everything else is a
  quiet surface. That is what makes the screens scannable on a phone in daylight.
- **States are designed, not accidental.** Empty chats, an offline peer, a waiting message and a
  failed scan all have a sentence and a way forward. Honesty is part of the interface: the app
  never implies a mailbox or a delivery guarantee it does not have.
- **Adaptive by construction.** Content uses `fillMaxWidth`, weights and scroll containers; the
  composer and tab bar respect IME and navigation-bar insets; nothing assumes one screen size.
- **Lightweight by default.** A dark theme is the design, so there is no second palette to
  maintain, and the release APK stays a single download rather than a bundle of UI assets.

## Runtime model

```
InTouchApp (Application)
  └── InTouchController (process-wide Compose state + Main coroutines)
        ├── IdentityStore ── Vault (AndroidKeyStore)
        ├── SecurityStore (handle, lock verifier, sealed recovery kit)
        ├── NameRegistry (local signed name log, verified offline)
        ├── IntouchDatabase (SQLiteOpenHelper, encrypted text columns)
        ├── PeerServer (ServerSocket on an ephemeral port)
        ├── LanDiscovery (NsdManager register + discover, WifiManager multicast lock)
        ├── IrohTransport (QUIC endpoint, ALPN intouch/1, ticket dial/accept)
        └── SessionManager
              └── PeerSession per PeerLink: handshake, read loop, keepalive, write mutex

MainActivity ── observes the controller, starts InTouchService when an identity exists
InTouchService ── foreground notification, calls controller.resume() on start/restart
```

- `InTouchApp` creates one controller for the process, so the activity and the service cannot
  open two endpoints with the same node key. `IrohAndroid.installAndroidContext` runs before the
  controller is constructed.
- All UI state lives in `InTouchController` as Compose `mutableStateOf` values. Screens read
  it; no ViewModel factory, no DI framework.
- `PeerServer` accepts sockets and hands them to `SessionManager.accept`. Outbound LAN sessions
  come from `SessionManager.connect`; global sessions come from `connectToTicket`. Both converge
  on `PeerSession` over a `PeerLink`.
- Peer callbacks arrive on IO threads; `InTouchController` re-dispatches to Main before touching
  state or the database. SQLite writes are small and serialized by the helper.
- `InTouchService` keeps the endpoint open in the background. `pause()` still exists as an
  explicit stop path and shuts the service down; normal activity stops do not call it.

## Data model

`peers(id PK, name sealed, public_key, fingerprint, verified, last_seen, last_host, last_port, last_ticket)`

`messages(id PK, peer_id, outgoing, body sealed, sent_at, state, read)`

States: `PENDING` (created, not written), `SENT` (frame written), `DELIVERED` (ACK received).
`sent_at` is the sender's clock; ordering uses it with id as a tiebreaker. Timestamps are
displayed as-is, not trusted for security.

The schema is at version 2. The v1→v2 migration is additive (`ALTER TABLE peers ADD COLUMN
last_ticket TEXT`); it never drops messages.

## Failure handling

- Handshake failures close the socket and surface one sentence, not an exception dump.
- A message that cannot be sent stays `PENDING`; the composer tells the user it is waiting.
- A socket read timeout or EOF closes the session; the peer is marked offline, messages remain
  queued.
- Database reads that fail to decrypt a field fall back to a placeholder rather than crashing
  the list (`[unreadable message]`), which can only happen if the Keystore key is gone.
- The QR parser returns `null` for anything malformed; it never throws at the UI. The same parser
  accepts the shareable `https://intouch.cculture.net/join#…` form, but only for that exact host and
  path — a lookalike domain in a chat message is rejected.

## Size and dependencies

v0.3 uses Compose, coroutines, kotlinx-serialization, ZXing for QR generation/scanning, and
iroh for the global transport (plus JNA, which iroh’s Android bindings use to reach the Rust
core). There is no HTTP client, no image loader, no DI, no navigation library and no analytics.
The native libraries add roughly 21 MB for the two shipped phone ABIs. The release build is
intentionally not minified so stack traces are readable; shrinking is a later task with the
mapping file archived per build.

## Deliberate omissions

No accounts, no PWA, no server directory, no message mailbox, no push provider that sees message
contents. These are architectural constraints, enforced by `scripts/check-no-relay.sh`, not
backlog items. Relay and discovery are transport infrastructure and are documented as such.
