# InTouch protocol v1

Status: **alpha**, implemented in `core/` and exercised by unit tests. Not a standard, not
audited. This document is the specification the code is expected to match; if they disagree,
the code is wrong and this file should be fixed with it.

## 1. Roles and transport

Two parties, exactly one connection. The side that dials is the **initiator**; the side that
accepts is the **responder**. Transport is TCP, no TLS, no HTTP, no WebSocket. The session
carries framed binary messages in both directions.

Timeouts:

| Constant | Value |
| --- | --- |
| connect | 10 s |
| handshake | 15 s |
| read / heartbeat | 90 s read, PING every 20 s |
| max frame | 1 MiB |
| max message text | 32 KiB UTF-8 |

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

```
intouch://pair?v=1&id=<handle>&name=<urlencoded>&pk=<urlencoded base64>&h=<host>&p=<port>
```

- `id` must match `pk`; `name` must pass the display-name rules; `port` must be 1..65535.
- Parsing is untrusted-input safe: it returns `null` on any inconsistency and never throws.
- The URI contains a public key and a network address. It never contains private material.
- Scanning it is treated as an out-of-band key confirmation, so the peer is pinned as verified.
  Typing an address instead leaves the peer unverified until the safety number is compared.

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

## 9. Security properties and non-goals

Provided:

- Mutual authentication of identity keys, bound to the transcript (both HELLOs).
- Session confidentiality and integrity with per-session forward secrecy.
- Message integrity and replay resistance within a session and across the local database.
- Key pinning: a paired peer answering with a different key aborts the session.

Not provided:

- Per-message ratcheting, post-compromise security, deniability analysis.
- Metadata protection, traffic padding, or resistance to traffic analysis.
- Hiding the fact that a device is running InTouch (the mDNS service and TCP port are visible).
- Protection against a compromised endpoint or a malicious peer with the real key.

## 10. Versioning

`v` is 1 for this document. A future incompatible change increments it and the verifier
rejects unknown versions rather than guessing. There is no negotiation in v1.
