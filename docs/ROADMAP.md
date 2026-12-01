# Roadmap

InTouch is a direct, serverless messenger. Anything that would require a relay, a mailbox or an
account is out of scope permanently, not scheduled for later.

## v0.1 — shipped

- Native Android app, Kotlin + Compose, minSdk 26.
- P-256 identity, ECDH/HKDF/AES-256-GCM handshake and message encryption.
- QR and address pairing, DNS-SD discovery, direct TCP sessions.
- Local encrypted store, outbox with acknowledgement, safety numbers.
- Signed APK on GitHub Releases and this website, with checksums.

## v0.2 — make it practical

- Foreground service with a persistent notification, so messages arrive while the screen is
  off — still direct, still no server.
- Session resumption between known peers without rescanning (cached last address + discovery).
- Retry pacing and a visible outbox per chat.
- R8 shrinking and an archived mapping file per release; smaller APK.
- Instrumented tests for the database and pairing flows.

## v0.3 — stronger protocol

- Symmetric-key ratchet (Double Ratchet style) on top of the current handshake, with a
  documented migration for existing contacts.
- Key rotation and a "new identity" flow that tells peers explicitly.
- Padding to bucket message sizes (coarse, optional).
- Independent protocol review before any of this is called stable.

## v0.4 — useful beyond text

- Photo and file transfer over the same socket, chunked and bounded, with the same envelope.
- Voice notes, if they can be done without adding a media server.
- Message search that stays local.

## v1.0 — trustworthy

- External security audit, published in full.
- Reproducible builds documented and checked in CI.
- Accessibility pass (TalkBack, large text, reduced motion).
- Translations, including Nigerian languages.

## Never

- A relay, TURN server, mailbox or store-and-forward service.
- Accounts, phone-number registration or a directory.
- A PWA or a browser build.
- Analytics, crash reporting or advertising SDKs.
- Cloud backup or multi-device sync.
- Group messaging without a proper group key agreement.
