# Roadmap

InTouch is a two-person, end-to-end encrypted messenger with no account and no server that can
read messages. Reachability is provided by a public peer-to-peer transport (iroh), with an
encrypted relay fallback. A feature that would require a central service to read, forge or retain
message contents is out of scope permanently.

## v0.2 — shipped

- iroh QUIC transport with a stable endpoint ticket, global discovery, NAT hole punching and
  encrypted relay fallback.
- Pairing code v2: carries the peer’s ticket; LAN address is optional; v1 codes still parse.
- Transport-agnostic sessions: the same handshake, envelope, outbox and ACK logic runs over a LAN
  TCP socket or an iroh stream.
- App-scoped controller plus a foreground listener service and message notifications, so messages
  can arrive with the screen off.
- Database v2 with an additive `last_ticket` column; no message loss on upgrade.
- Host test that runs two real iroh endpoints and exchanges a framed message over QUIC.
- Docs, threat model, privacy page, site copy and the merge gate rewritten around the real
  transport model.
- New signed APK and versioned site assets.

## v0.3 — shipped

- **Local lock**: a three-or-more-word phrase gates a cold start and "Lock now"; only a salted
  PBKDF2 verifier is stored.
- **Written recovery kit**: twelve words seal the identity, transport seed, display name, handle
  and last sequence. Restore re-publishes the same owner key with a higher sequence.
- **Signed handles**: owner-signed, mined `NameClaim` records with leases, renewal, revocation,
  first-write-wins and a reserved-label policy. Local log, offline verification, tested rules.
- **Honest naming docs**: [NAME-SYSTEM.md](NAME-SYSTEM.md) and
  [ADR 0002](adr/0002-name-system.md) state that public name nodes are not operated, so global
  uniqueness is not claimed.
- New onboarding (name, handle, phrase, recovery kit), lock and recovery screens, settings cards.
- Signed APK and versioned site assets.

## v0.4 — offline delivery and a stronger protocol

- **Blind ciphertext replicas** for store-and-forward when the recipient is offline: a replica
  stores an opaque sealed envelope with a retention limit and a deletion rule, cannot read it,
  and cannot forge it. This is a separate design and must be documented before it ships.
- **Ratchet** (Double Ratchet style) on top of the current handshake, with a documented migration
  for existing contacts.
- **Public name nodes**: independent operators, quorum reads and a transparency digest, so a
  handle can be called globally unique without a directory that can read or forge.
- **Automatic lease renewal** before a handle expires, with a visible status.
- **Self-hosted relay option** for people who do not want to use the default n0 relays.
- Retry pacing and a visible outbox per chat; better battery behaviour for the listener.
- R8 shrinking and an archived mapping file per release; smaller APK.
- Instrumented tests for the database, notifications and pairing flows.

## v0.5 — useful beyond text

- Photo and file transfer over the same session, chunked and bounded, with the same envelope.
- Voice notes, if they can be done without adding a media server.
- Message search that stays local.

## v1.0 — trustworthy

- External security audit, published in full.
- Reproducible builds documented and checked in CI.
- Accessibility pass (TalkBack, large text, reduced motion).
- Translations, including Nigerian languages.

## Never

- A server that can read, forge or retain message contents.
- Accounts, phone-number registration or a contact directory.
- A PWA or a browser build.
- Analytics, crash reporting or advertising SDKs.
- A push provider that receives message contents.
- Cloud backup or multi-device sync.
- Group messaging without a proper group key agreement.
