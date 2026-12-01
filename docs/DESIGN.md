# Architecture

InTouch is deliberately two Gradle modules and one Compose activity.

```
core/   pure Kotlin/JVM
  Crypto.kt        JCA wrappers: P-256 ECDH/ECDSA, HKDF-SHA256, AES-256-GCM, canonical encoding
  Identity.kt      key pair + display name, public identity, handle/fingerprint derivation
  Handshake.kt     hello/transcript/auth, session key derivation
  Frames.kt        4-byte length + 1-byte type framing, bounded
  Envelope.kt      per-message AES-GCM seal/open, message model, replay-safe ids
  Pairing.kt       intouch://pair URI build/parse (untrusted input)
  SafetyNumber.kt  12-group human comparison
  Protocol.kt      version, limits, timeouts, frame types

app/    Android
  data/  Vault (Keystore), IdentityStore, IntouchDatabase (SQLite), models
  net/   LocalAddress, LanDiscovery (NsdManager), PeerServer, PeerSession, SessionManager
  ui/    theme, components, screens, one controller
  InTouchController.kt   app state + orchestration, no Android UI types
  MainActivity.kt        edge-to-edge host, deep link intake
```

## Why this split

The protocol and crypto code is the part worth testing and reviewing. Keeping it in a pure JVM
module means it can be tested without an emulator, reused by a future client, and audited
without reading Android glue. The Android module contains no hand-rolled cryptography: it
calls `core`.

## Runtime model

```
MainActivity
  └── InTouchController (Compose state + coroutines on Main)
        ├── IdentityStore ── Vault (AndroidKeyStore)
        ├── IntouchDatabase (SQLiteOpenHelper, encrypted text columns)
        ├── PeerServer (ServerSocket on an ephemeral port)
        ├── LanDiscovery (NsdManager register + discover, WifiManager multicast lock)
        └── SessionManager
              └── PeerSession per socket: handshake, read loop, keepalive, write mutex
```

- All UI state lives in `InTouchController` as Compose `mutableStateOf` values. Screens read
  it; no ViewModel factory, no DI framework.
- `PeerServer` accepts sockets and hands them to `SessionManager.accept`. Outbound sessions
  come from `SessionManager.connect`. Both paths converge on `PeerSession`.
- Peer callbacks arrive on IO threads; `InTouchController` re-dispatches to Main before
  touching state or the database. SQLite writes are small and serialized by the helper.
- `pause()` closes discovery, sessions and the listening socket. `resume()` reopens them. There
  is no background service in v0.1, so this is also the honest delivery boundary.

## Data model

`peers(id PK, name sealed, public_key, fingerprint, verified, last_seen, last_host, last_port)`

`messages(id PK, peer_id, outgoing, body sealed, sent_at, state, read)`

States: `PENDING` (created, not written), `SENT` (frame written), `DELIVERED` (ACK received).
`sent_at` is the sender's clock; ordering uses it with id as a tiebreaker. Timestamps are
displayed as-is, not trusted for security.

## Failure handling

- Handshake failures close the socket and surface one sentence, not an exception dump.
- A message that cannot be sent stays `PENDING`; the composer tells the user it is waiting.
- A socket read timeout or EOF closes the session; the peer is marked offline, messages remain
  queued.
- Database reads that fail to decrypt a field fall back to a placeholder rather than crashing
  the list (`[unreadable message]`), which can only happen if the Keystore key is gone.
- The QR parser returns `null` for anything malformed; it never throws at the UI.

## Size and dependencies

v0.1 uses Compose, coroutines, kotlinx-serialization and ZXing for QR generation/scanning.
There is no HTTP client, no image loader, no DI, no navigation library and no analytics. The
release build is intentionally not minified so stack traces are readable and the first signed
release has no R8 surprises; shrinking is a v0.2 task with the mapping file archived per build.

## Deliberate omissions

No relay, no push, no accounts, no PWA, no server directory. These are architectural
constraints, enforced by `scripts/check-no-relay.sh`, not backlog items.
