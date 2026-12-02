# ADR 0002 — A signed naming log, not a directory service

- **Status:** accepted, shipped in v0.3.0 as a local protocol; public name nodes not operated
- **Date:** 2026-12-02
- **Related:** [Name system](../NAME-SYSTEM.md), [ADR 0001](0001-global-transport.md)

## Context

v0.3 adds a human handle (`@sam`) alongside the existing display name and key fingerprint. A
handle is useful only if two people can agree on who owns a word. The obvious options were a
project-run directory, a DHT record, or no handle at all.

Two facts constrained the choice:

1. The app is native Kotlin/Compose on top of **iroh 1.2.0**. Its Android artifact exposes
   endpoints, tickets, relays and addresses. It does **not** expose a generic pkarr/DHT
   record API. There is no supported call to store arbitrary signed bytes under a key.
2. InTouch has no account system and no project-owned server. A directory would become a service
   that can read nothing but can still censor, surveil lookups and disappear.

The requested product behaviour was a naming system with consensus/first-write-wins rules and
abuse handling, not a company-maintained username table.

## Decision

Implement naming as a **small, self-contained protocol on top of signed claims**, with a local
reference implementation in the app.

- **Claim:** `NameClaim(handle, owner, node?, seq, issuedAt, expiresAt, revoked)`, signed by the
  P-256 identity key and mined with hashcash-style proof of work.
- **Wire record:** `NameRecord(claim, nonce, powBits, signature)` in a length-prefixed canonical
  form, encoded as `intouch-name-v1` text for sharing and later name-node transport.
- **Rules:** verify first; one current state per owner by highest `seq`; first valid claim wins
  by earliest `issuedAt` with a deterministic owner-key tie-break; live leases are exclusive;
  owners renew with a higher sequence; revocation frees the word; replay cannot roll back.
- **Leases:** at most 400 days, plus a 10-minute clock-skew allowance. No auto-renewal in v0.3.
- **Abuse cost:** 16 leading zero bits by default (range 8–28), plus the reserved-label policy
  list. This is a cost, not a consensus or Sybil defence, and the docs say so.
- **Recovery:** the written kit carries the identity key, transport seed, display name, handle
  and last sequence, but not contacts or messages. A restore publishes `seq + 1`, which
  supersedes the old claim under the same owner.
- **Carrier:** the app stores and verifies records locally. A future name node is a dumb,
  append-only store of valid records; clients union answers from several nodes and apply the
  same rules themselves.

The app therefore guarantees a **cryptographic binding to one key and uniqueness among the
records this device has seen**. It does not claim global uniqueness until independent name nodes
are deployed and documented.

## Alternatives considered

| Option | Why not |
| --- | --- |
| **Project-run username API** | Adds a central directory, an operator who can censor, a lookup metadata trail and an availability dependency. Directly against the product constraint. |
| **pkarr / Mainline DHT records via iroh** | No record API in the shipped Android bindings; reaching into internals or adding a second DHT stack would be a large, brittle dependency. |
| **HyperDHT / Pear** | A different runtime and network stack (Node/Javascript), a large APK increase and a rewrite of the transport. Keet is a UX reference, not an implementation target. |
| **No handle, fingerprint only** | Honest but unusable for ordinary people. A fingerprint is not something a person can type or remember. |
| **First-come-first-served, no leases** | Squatting becomes permanent and abandoned names never return. Leases plus revocation are a better default. |
| **Last-write-wins** | Trivially hijacked by a later claimant. Rejected. |

## Consequences

- A handle is **not** a security boundary. Pinning a key and comparing a safety number remain the
  authenticity checks; a handle is a convenience label that is cryptographically bound to a key.
- A malicious peer can still show a different display name or a lookalike handle in their own UI;
  the owner key and safety number are what settle it.
- A public deployment needs independent node operators, a quorum-read strategy and a
  transparency digest. Those are specified in [NAME-SYSTEM.md](../NAME-SYSTEM.md) but are not
  part of this release.
- The local log is another piece of on-device state to delete and to keep out of backups. It is
  cleared by "Delete my identity and all messages"; Android backup remains disabled.
- Proof of work adds a short, visible delay when creating or changing a handle. It is run on a
  background dispatcher.
- Recovery is now possible, but only with a kit the user wrote down. There is still no
  server-side reset, and concurrent multi-device use is still unsupported.

## Verification in this release

- JVM tests for canonical handles, reserved labels, signing, encoding, tamper detection, proof of
  work, first-write-wins, lease expiry, renewal, replay and revocation.
- Recovery tests for phrase generation, sealing/opening, wrong-phrase rejection, damaged blobs and
  the single-string code.
- App lint and unit tests; a signed release APK inspected for the expected permissions and
  native libraries.
- No emulator or physical device was available in the build environment. The onboarding,
  lock, backup and restore screens are compile- and lint-checked but need field testing.
