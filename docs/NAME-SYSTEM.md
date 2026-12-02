# The InTouch name system

*A handle is a promise one key makes about a word. It is not a row in a company database.*

InTouch v0.3 lets a person claim a handle such as `@sam` or `@ada.lovelace`. The handle is
optional to conversation, but it is the part other people can type, and therefore the part an
attacker most wants to take. This document describes exactly what the app does today, what the
protocol is designed to do once public name nodes exist, and which claims are **not** true yet.

## The honest summary

| Question | v0.3 answer |
| --- | --- |
| Is a handle bound to my identity key? | Yes. Every claim is signed by the P-256 identity key. |
| Can someone edit a claim in transit? | No. The signature covers every field; the proof of work covers the signature. |
| Does the app enforce first-write-wins, leases and revocation? | Yes, on the records it has seen, offline and deterministically. |
| Is `@sam` unique across all InTouch users on Earth? | **No, not yet.** That needs public name nodes, and none are operated by this project. |
| Can I move my handle to a new phone? | Yes, by restoring the written recovery kit and publishing a higher sequence. |
| Can the project take my handle away? | No. There is no project-operated directory and no admin key. |

The last two rows are the point. The name system is a **protocol, not a service**. A name node is
infrastructure that stores signed records and answers lookups, similar to a relay: it can refuse
to answer, but it cannot forge an owner's signature. InTouch ships the client, the wire format and
the rules now; the public nodes are a separate deployment problem.

## Why not pkarr or HyperDHT

iroh 1.2 exposes endpoints, tickets and relays, but its Android artifact has **no generic pkarr or
DHT record API**. There is no call that says "store these bytes under this key". Reaching into
iroh internals or adding a second DHT library would add a large dependency and a second discovery
model to an app whose transport is already settled.

So the naming log is its own small protocol on top of signed records. It can be carried by name
nodes later, by an iroh request/response ALPN, or by a peer handing records to another peer. The
rules do not depend on the carrier. This is recorded in
[ADR 0002](adr/0002-name-system.md).

## The handle

A handle is deliberately narrower than a display name:

- 3–24 characters;
- lowercase ASCII `a–z`, digits `0–9`, `.` and a single `-`;
- no leading or trailing separator, no `--`, no `..`, no `.-` or `-.`;
- a fixed list of reserved labels (`admin`, `security`, `intouch`, `support`, …).

The canonical form is lowercase and has no `@`. The app displays `@name`; the protocol never
stores the `@`. Display names remain free text and are not unique.

The narrow alphabet is a usability and anti-impersonation measure: a handle cannot contain a
Cyrillic `а` that looks like `a`, a zero-width joiner, or an emoji sequence that a phone renders
differently from a desktop. It also makes a handle safe in a URL, a QR payload and a spoken
sentence.

## A claim

```text
NameClaim
  handle      canonical handle, e.g. "sam"
  owner       Base64 X.509 P-256 public key
  node        optional iroh node hint (routing only, never trusted for identity)
  seq         monotonic per owner; higher supersedes that owner's earlier claims
  issuedAt    Unix milliseconds, signed
  expiresAt   issuedAt + lease, at most 400 days
  revoked     owner-signed early release
```

A `NameRecord` adds:

```text
  nonce       proof-of-work nonce
  powBits     difficulty the miner claims
  signature   ECDSA-P256 over the canonical claim bytes
```

Canonical bytes are length-prefixed fields, so no field can be shifted into another. The
proof-of-work digest covers the canonical bytes, the signature and the nonce; the signature does
not have to be recomputed for each nonce attempt. Evidence that work was done is therefore
independent of the owner's key.

The wire form is a line-oriented text block beginning `intouch-name-v1`, and the QR/share form
is the same text. A parser rejects a wrong version, a wrong field count, a malformed key, a bad
signature or a short proof of work.

## The rules

Every client applies the same pure function to the records it holds. No clock authority, no
server, no "latest write wins" race.

1. **Verify first.** The handle must be canonical; the key must be P-256; the signature must
   verify; the lease must be positive and at most 400 days; the issue time must not be more than
   10 minutes in the future; `powBits` must be between 8 and 28 and actually met.
2. **One state per owner.** For each owner key, the record with the highest `seq` is that owner's
   current state. An older record cannot roll an owner back.
3. **First write wins.** Among owners who have claimed the handle, the owner whose earliest valid
   `issuedAt` is oldest keeps it. If two owners share the exact same earliest timestamp, the
   lexicographically smaller owner key wins. The result is deterministic on every device.
4. **A live lease is exclusive.** A different owner's claim is not applied until the current
   lease expires or the owner signs a revocation.
5. **Renewal is an owner update.** The owner publishes a higher `seq` with a new `expiresAt`.
   Peers that see it extend the lease; peers that miss it still honour the old one until it
   lapses.
6. **Revocation frees the word.** The owner signs a record with a higher `seq` and `revoked =
   true`. Resolution ignores that owner, and the next first-valid claim can take the handle.
7. **Replay is harmless.** A stale record loses on `seq` or on the rules above. It cannot be used
   to evict the current owner.

`NameRules.resolve` and `NameRules.canApply` in `core` implement these rules and are covered by
JVM tests for first-write-wins, expiry, renewal, replay and revocation.

## Proof of work and abuse

The default difficulty is 16 leading zero bits (about 65,536 SHA-256 attempts). It costs a phone
a fraction of a second and makes registering thousands of handles materially expensive without
making a single registration feel slow. It is **not** a consensus mechanism and **not** a
Sybil-proof identity: a determined attacker with many keys can still mine many claims.

It raises the cost of:

- scripted squatting on short or desirable words;
- flooding a name node with records;
- casually re-registering a word after every lease.

It does **not** stop:

- a well-funded attacker mining many claims;
- a name node refusing to relay a record;
- two partitions of the network disagreeing about which claim they saw first.

The rules are designed so that a record is valid or invalid on its own. Abuse handling therefore
lives in two places: the cost above, and the policy of each name node (rate limits, storage
quotas, a reserved-label list). A name node cannot forge an owner, but it can ignore them. That
is why a client should be able to read from several nodes and compare; it is also why the project
does not claim a global guarantee yet.

## Leases and recovery

A lease is at most 400 days. v0.3 does not renew automatically; it publishes a fresh claim when
the user creates or changes a handle, or restores a kit. Changing the handle also publishes a
higher-sequence revocation for the old word. Automatic renewal before expiry is on the roadmap.

The recovery kit contains the identity key, the iroh transport seed, the display name, the
current handle and the last sequence number. Restoring on a new phone:

1. decrypts the kit locally with the twelve words;
2. loads the same P-256 key, so pinned safety numbers do not change;
3. clears the local name log, contacts and message database on the new phone;
4. publishes `seq + 1` for the handle, signed by the same owner.

The higher sequence is what supersedes the old device's claim. Two phones restored from the same
kit are **the same identity**, not two devices with a shared account; messages are not synced and
using both at once is not supported.

Changing the handle publishes a claim for the new word and a higher-sequence revocation for the
old one. The old word becomes free after the revocation is seen. The recovery kit is re-sealed
under the same twelve words with the new handle and sequence.

## What is stored, and where

On the device, `NameRegistry` keeps verified records in app preferences. The records are public
by design: handle, owner public key, node hint, sequence, timestamps, nonce, difficulty and
signature. No private key and no message content is in a claim.

The name log is part of the app's private storage and is removed by "Delete my identity and all
messages". Android backup remains disabled, so the log does not travel with a phone image unless
the user restores from a written kit.

## When public name nodes exist

The protocol is ready for a deployment with these properties:

- **Append-only, signature-checked.** A node verifies before storing; it cannot rewrite history
  without the owner's key.
- **Deterministic reads.** Every honest node returns the same set of valid records, or a subset;
  clients apply the rules, not the node's opinion.
- **Quorum reads.** A client asks several independent nodes and unions the records it receives.
  A single node cannot hide a claim from everyone, though it can hide it from one client.
- **Lease renewal.** Owners republish before expiry; nodes garbage-collect expired records.
- **Reserved labels.** Nodes refuse the same policy list the app refuses.
- **Transparency.** A node publishes a digest of its log so clients can detect a split view.

Until such nodes are operated, the app says what it can prove: a handle is **cryptographically
bound to one key and unique among the records this device has seen**. The UI and the assurance do
not use the phrase "globally unique".

## Tests

`core/src/test/kotlin/net/cculture/intouch/core/NameSystemTest.kt` covers:

- canonical handles and reserved labels;
- claim signing, encoding and round-trip;
- tampering with owner, handle, sequence, revocation, expiry and nonce;
- required proof of work;
- first-write-wins with an out-of-order record list;
- lease expiry freeing a handle;
- owner renewal and replay rejection;
- revocation freeing a handle;
- records for one handle never resolving another.

Run `./gradlew :core:test`.
