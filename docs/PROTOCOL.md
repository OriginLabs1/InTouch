# InTouch protocol v1

Status: **alpha**, implemented in `core/` and exercised by unit tests. Not a standard, not
audited. This document is the specification the code is expected to match; if they disagree,
the code is wrong and this file should be fixed with it.

## 1. Roles and transport

Two parties, exactly one connection. The side that dials is the **initiator**; the side that
accepts is the **responder**. The in-band protocol below is transport-agnostic: the same frames
and handshake run over a direct TCP socket on a LAN or over an iroh QUIC stream.

Timeouts:

| Constant | Value |
| --- | --- |
| connect | 10 s TCP; 30 s iroh dial |
| handshake | 15 s |
| read / heartbeat | 90 s read, PING every 20 s |
| max frame | 1 MiB |
| max message text | 32 KiB UTF-8 |

### 1.1 Transports since v0.2

| Path | Framing carrier | Notes |
| --- | --- | --- |
| LAN TCP | `java.net.Socket` on port 48211, with DNS-SD discovery | Direct, no infrastructure, kept from v0.1 |
| iroh QUIC | bidirectional QUIC stream, ALPN `intouch/1` | Global; discovery, hole punching and encrypted relay fallback |

The iroh node has its own Ed25519 transport key and a shareable `EndpointTicket`. The
`endpoint…` ticket is carried in the pairing code and cached per contact. It is a dialling
capability, not an identity: the in-band HELLO/AUTH exchange still proves possession of the P-256
identity that was pinned. A relay forwards ciphertext packets and never sees the in-band keys or
message plaintext.

`Frames` exposes a suspend `Channel` (`read(size)`, `write(bytes)`) so `PeerSession` does not know
which carrier it is using. TCP adapters block on `Dispatchers.IO`; the iroh adapter reads and
writes QUIC streams.

## 2. Keys and identity

- Identity key: P-256 ECDSA (`secp256r1`), generated on the device.
- Handle: first 32 hex characters of `SHA-256(publicKey.X509)`.
- Fingerprint: full lowercase hex SHA-256 of the X.509 public key encoding.
- Ephemeral key: fresh P-256 ECDH pair per session.

An identity is the key pair. There is no registration, no certificate authority and no
revocation list. A peer is trusted because its key was pinned (QR scan) or its safety number
was compared.

## 3. Framing

```
+----------------+--------+-------------------+
| length (4, BE) | type 1 | payload (n bytes) |
+----------------+--------+-------------------+
```

`length = 1 + payload.size`, includes the type byte, must be in `1..1_048_576`. Readers
enforce the bound before allocating. EOF at a frame start closes the session; a truncated
frame is an error.

| Type | Name | Direction | Payload |
| --- | --- | --- | --- |
| 1 | HELLO | both | JSON object (below) |
| 2 | AUTH | both | JSON `{"sig": base64}` |
| 3 | MESSAGE | both | id(32) ‖ nonce(12) ‖ AES-GCM ciphertext |
| 4 | ACK | both | 32-byte ASCII message id |
| 5 | PING | both | empty |
| 6 | PONG | both | empty |
| 7 | BYE | both | empty |
| 8 | TYPING | both | reserved |

## 4. Handshake

```
initiator                                          responder
    |  HELLO(i)  ------------------------------------->  |
    |                                                    | verify signature, key, handle
    |  <---------------------------  HELLO(r) + AUTH(r)  | sign both hellos
    |  verify, sign both hellos                          |
    |  AUTH(i)  ---------------------------------------> |
    |                                                    | verify
    |  ============  session established  =============  |
```

### 4.1 HELLO

```json
{
  "v": 1,
  "id": "32 hex chars",
  "name": "display name, 1..32 chars, no control chars",
  "pk": "base64 X.509 DER P-256 public key",
  "eph": "base64 X.509 DER P-256 ephemeral key",
  "nonce": "base64, 16..64 random bytes",
  "sig": "base64 ECDSA-SHA256 signature"
}
```

The signature covers a length-prefixed concatenation:

```
canonical("InTouch/hello/v1", id, name, pkBytes, ephBytes, nonceBytes)
```

where `canonical` writes each part as `uint32 big-endian length ‖ bytes`. Version must equal
1. The verifier recomputes the handle from `pk` and rejects a mismatch, so a HELLO cannot
assert someone else's handle. The responder also rejects a peer whose handle equals its own.

### 4.2 Transcript and AUTH

```
transcript = canonical(
  "InTouch/transcript/v1",
  i.id, i.name, i.pk, i.eph, i.nonce,
  r.id, r.name, r.pk, r.eph, r.nonce
)
authPayload = canonical("InTouch/auth/v1", transcript)
```

Both sides sign `authPayload` with their identity key. Both AUTH signatures are verified
against the identity key that signed the corresponding HELLO before any message is accepted.

### 4.3 Key derivation

```
ephemeralSecret = ECDH(myEphemeral, theirEphemeral)      // 32 bytes, P-256
identitySecret  = ECDH(myIdentity,  theirIdentity)       // 32 bytes, P-256
salt            = SHA-256(canonical("InTouch/salt/v1", transcript))
master          = HKDF-SHA256(ikm = ephemeralSecret ‖ identitySecret,
                              salt = salt,
                              info = "InTouch/session/v1",
                              L = 64)
```

The initiator's send key is `master[0..32)`, its receive key is `master[32..64)`. The
responder uses the opposite assignment. `sessionId = first 32 hex chars of SHA-256(transcript)`.

Because both sides mix the ephemeral and static agreements, a session is confidential against
a later compromise of the identity key alone, and it is authenticated against an active
attacker who does not hold the identity keys.

## 5. Message envelope

```
payload = messageId(32 ASCII) ‖ nonce(12) ‖ AES-256-GCM(key, nonce, aad, plaintext)
aad     = canonical("InTouch/msg/v1", sessionId, messageId)
plaintext = JSON {
  "id": messageId, "at": epoch millis, "text": "...", "kind": "text"
}
```

- Key: 32 bytes from the directional session key.
- Nonce: 12 random bytes per message. The GCM safe volume for a random 96-bit nonce is far
  above the v0.1 usage cap; a ratchet would make this stricter.
- The id and nonce are authenticated as associated data. `open` also checks the cleartext id
  equals the id inside the plaintext.
- Receivers validate id format, non-empty text, UTF-8 length ≤ 32 KiB, kind == "text", and
  `at > 0`.
- Receiving databases insert with conflict-ignore on `messages.id`, so a replay is
  acknowledged and dropped instead of being displayed twice.

## 6. Delivery semantics

- Outgoing messages are persisted as `PENDING` **before** transmission.
- A message is marked `SENT` once the frame is written; `DELIVERED` when the ACK arrives.
- On session establishment, the sender flushes its outbox for that peer in timestamp order.
- There is no retransmission timer inside a session. If the socket dies, the message remains
  `PENDING`/`SENT` and is retried on the next direct connection.
- ACKs are not stored beyond the message state; replaying an ACK is a no-op.

## 7. Pairing URI

Version 2 (current):

```
intouch://pair?v=2&id=<handle>&name=<urlencoded>&pk=<urlencoded base64>
              [&h=<host>&p=<port>] [&t=<endpoint ticket>]
```

- `id` must match `pk`; `name` must pass the display-name rules; `port` must be 1..65535.
- `h` and `p` travel together. They are optional in v2.
- `t` is an iroh `EndpointTicket` (32..512 characters, URL-safe). It is optional, but a code
  must contain at least one of the LAN route or the ticket route.
- Version 1 codes (`intouch://pair?v=1&…&h=…&p=…`) are still accepted so an old build can be
  paired with a new one. They have no `t`.
- Parsing is untrusted-input safe: it returns `null` on any inconsistency and never throws.
- The URI contains a public key, an optional network address and an optional dialling ticket. It
  never contains private material.
- Scanning it is treated as an out-of-band key confirmation, so the peer is pinned as verified.
  Typing an address instead leaves the peer unverified until the safety number is compared.

The ticket is not a secret message key. Anyone who holds it can attempt to dial that node, just
as anyone on the LAN can attempt the TCP port. It does not let them pass the in-band identity
check or read any message.

### 7.1 Share link

The same query string is also offered as an ordinary https link:

```
https://intouch.cculture.net/join#v=2&id=…&name=…&pk=…[&h=…&p=…][&t=…]
```

- The payload is in the fragment. Browsers do not send the fragment to the server, so the key and
  ticket never appear in an access log, proxy cache or `Referer` header.
- The join page is static; it does not upload, store or echo the fragment. It converts the link to
  `intouch://pair?…` for the app and offers a copy button.
- `PairingInfo.parse` accepts both forms and applies exactly the same validation. A link for any
  other host, port or path is rejected, as is one with embedded `user@` credentials.
- With Android App Links (`autoVerify` plus `/.well-known/assetlinks.json`) the https link can open
  InTouch directly; otherwise the browser shows the join page, which is the fallback.
- The link is stable for the life of the identity and ticket. It is not an account, not a one-time
  token, and it grants no ability to decrypt messages.

## 8. Safety number

```
ordered = min(pkA, pkB) ‖ max(pkA, pkB)         // bytewise unsigned comparison
material = SHA-256(canonical("InTouch/safety/v1", ordered, 0x00)) ‖
           SHA-256(canonical("InTouch/safety/v1", ordered, 0x01)) ‖
           SHA-256(canonical("InTouch/safety/v1", ordered, 0x02))
number = 12 groups of five decimal digits, each from 31 bits of material modulo 100000
```

Both sides compute the same value because the key order is canonical. It is a convenience for
human comparison; it does not add cryptographic strength.

### 8.1 Handles are a separate layer

A user-chosen handle (`@sam`) is not part of the session handshake and does not affect message
keys. It is an owner-signed claim stored in the [name system](NAME-SYSTEM.md): a handle, owner
public key, sequence, lease, optional revocation, proof of work and signature. A peer's identity
is still the P-256 key pinned at pairing; the handle is a label bound to that key, never a
substitute for it. The local log is verified offline; public name nodes are not operated in v0.3.

## 9. Security properties and non-goals

Provided:

- Mutual authentication of identity keys, bound to the transcript (both HELLOs).
- Session confidentiality and integrity with per-session forward secrecy.
- Message integrity and replay resistance within a session and across the local database.
- Key pinning: a paired peer answering with a different key aborts the session.

Not provided:

- Per-message ratcheting, post-compromise security, deniability analysis.
- Metadata protection, traffic padding, or resistance to traffic analysis. A relay or discovery
  service can observe node ids, timing and packet sizes.
- Offline delivery. There is no server-side mailbox in v0.3; an undelivered message waits on the
  sender's device.
- Hiding the fact that a device is running InTouch (the mDNS service, TCP port and iroh endpoint
  are visible to the relevant networks).
- Protection against a compromised endpoint or a malicious peer with the real key.

Relay and discovery infrastructure is treated as untrusted for content: QUIC encrypts the
transport, and the InTouch envelope is sealed again inside it. The relay can deny service and
observe metadata, but it cannot read, forge or retain message contents.

## 10. Versioning

The in-band protocol version is 1. A future incompatible change increments it and the verifier
rejects unknown versions rather than guessing. There is no negotiation in v1. The pairing URI has
its own version (`v=2`); parsers accept v1 and v2 and reject anything else.
