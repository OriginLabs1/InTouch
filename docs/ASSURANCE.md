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
  rest with a non-exportable Android Keystore key. There is nothing to sign up for and nothing to
  recover.
- **Nothing to mine.** No analytics, no crash reporting, no advertising SDK, no update pings, no
  third-party scripts or fonts in the app.
- **Signed and published.** Every release is signed; its SHA-256 and signing certificate are
  published next to the download. The full source is AGPL-3.0.
- **Delete means delete.** Removing the app removes the local identity, contacts and message
  history. Android backup is disabled for InTouch. Uninstalling is account deletion.

## What InTouch does not assure

- **Endpoint security.** If the phone is compromised, the messages on it are exposed. InTouch
  cannot defend a device it does not control.
- **Metadata privacy.** A network observer or relay can tell that two node ids are talking,
  roughly when, and how much. It cannot read the contents.
- **Availability.** If both phones are offline, nothing stores the message for you. A relay
  forwards packets; it is not a mailbox.
- **Forward secrecy beyond a session.** v0.2 uses a per-session ECDH construction, not a Double
  Ratchet, MLS or post-compromise recovery.
- **An audit.** The protocol and the code have not been independently audited. Treat v0.2 as
  alpha software.
- **Recovery or multi-device.** Lose the phone, lose the identity. There is no backup, sync or
  recovery by design.

## How to check it

1. Compare `sha256sum InTouch-0.2.0.apk` with the published `SHA256SUMS`.
2. Run `keytool -printcert -jarfile InTouch-0.2.0.apk` and compare the certificate SHA-256 with the
   one on the download page.
3. Read the [threat model](THREAT-MODEL.md) and the [protocol](PROTOCOL.md), or build from source.

This statement is versioned with the release. If any of it stops being true, the release is
wrong — not the assurance.
