# The Assurance

InTouch makes a small number of promises. Each one is a boundary you can check, not a mood.
This is the short version; the [threat model](THREAT-MODEL.md) and [privacy notes](PRIVACY.md)
are the long one.

**Assurance is a boundary, not a slogan.**

## What InTouch assures

- **Sealed on your device.** Message text is encrypted with AES-256-GCM before it reaches the
  network. Session keys come from a P-256 ECDH handshake that both sides sign with their identity
  keys.
- **No readable server.** Discovery sees node ids and lookups; relays see timing and packet
  sizes. Neither receives message text, names or keys.
- **No account and no phone number.** Identity is a key pair generated on the device and sealed at
  rest with a non-exportable Android Keystore key. There is nothing to sign up for and no
  operator who can reset your key.
- **A local lock, not a password.** A phrase of your own words gates the app on this phone. It is
  stored as a salted PBKDF2 verifier, never as the identity key, and it is never sent anywhere.
- **Recovery you hold.** Twelve written words seal the identity into a portable kit. Restoring on
  a new phone keeps the same key, so pinned safety numbers do not change. There is no server-side
  backup and no reset link.
- **A handle bound to a key.** `@name` is a signed claim: owner key, sequence, lease and optional
  revocation. Every record is verified offline. First-write-wins, lease expiry and revocation are
  deterministic; changing a handle publishes a revocation and restoring a kit publishes a higher
  sequence.
- **Nothing to mine.** No analytics, no crash reporting, no advertising SDK, no update pings, no
  third-party scripts or fonts in the app.
- **Signed and published.** Every release is signed; its SHA-256 and signing certificate are
  published next to the download. The full source is AGPL-3.0.
- **Delete means delete.** Removing the app removes the local identity, contacts, handle log,
  recovery kit, lock verifier and message history. Android backup is disabled for InTouch.
  Uninstalling is account deletion.

## What InTouch does not assure

- **Global username uniqueness.** The naming rules are implemented and tested, but the project
  does not operate public name nodes yet. A handle is unique among the records this device has
  seen, not across every InTouch install on Earth. The UI does not claim otherwise.
- **Handle ownership without your key.** A handle is not a security boundary. Pin the key and
  compare the safety number; the handle only makes a key easier to type.
- **Endpoint security.** If the phone is compromised, the messages on it are exposed. InTouch
  cannot defend a device it does not control. The local lock is a UI gate, not a hardware
  boundary against a rooted device.
- **Metadata privacy.** A network observer or relay can tell that two node ids are talking,
  roughly when, and how much. It cannot read the contents.
- **Availability.** If both phones are offline, nothing stores the message for you. A relay
  forwards packets; it is not a mailbox.
- **Forward secrecy beyond a session.** v0.3 uses a per-session ECDH construction, not a Double
  Ratchet, MLS or post-compromise recovery.
- **Concurrent multi-device use.** A recovered identity replaces the old phone's app state; it
  does not sync two live devices. Restoring clears local messages on the new phone.
- **An audit.** The protocol and the code have not been independently audited. Treat v0.3 as
  alpha software.
- **Recovery if you lose the written kit.** The phrase and identity exist on your phone and on
  the paper you wrote. They do not exist on a server, so nobody can reconstruct them for you.

## How to check it

1. Compare `sha256sum InTouch-0.3.0.apk` with the published `SHA256SUMS`.
2. Run `keytool -printcert -jarfile InTouch-0.3.0.apk` and compare the certificate SHA-256 with
   the one on the download page.
3. Read the [threat model](THREAT-MODEL.md), the [name system](NAME-SYSTEM.md) and the
   [protocol](PROTOCOL.md), or build from source.
4. Run `./gradlew :core:test` to execute the naming, recovery and protocol tests.

This statement is versioned with the release. If any of it stops being true, the release is
wrong — not the assurance.
