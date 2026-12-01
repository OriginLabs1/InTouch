# InTouch threat model

Scope: InTouch v0.1, the Android app in this repository and the static site at
intouch.cculture.net. Reviewed: 2026-12, by the project itself. This is a design document, not
an independent audit.

## 1. Assets

1. **Message content** — text a person sends to one peer.
2. **Identity private key** — the P-256 key that authenticates a person.
3. **Contact list and metadata** — who someone talks to, when, and from which address.
4. **Availability** — the ability to communicate when both people want to.

## 2. Adversaries

| # | Adversary | Capability | In scope |
| --- | --- | --- | --- |
| A1 | Passive network observer | Reads packets on the shared Wi-Fi, hotspot or path | Yes |
| A2 | Active network attacker | Injects, drops, modifies, substitutes a connection | Yes |
| A3 | Malicious peer | Holds a real key, behaves dishonestly | Partly |
| A4 | Device thief / forensic tool | Has the storage image, possibly the unlocked app | Partly |
| A5 | Platform / supply chain | Compromised OS, Keystore, or build | No |
| A6 | Physical coercion | Can compel a person | No |
| A7 | Hoster / DNS | Controls the website and download path | Out of app scope |

## 3. Guarantees

### A1 — passive observer

Messages are sealed with AES-256-GCM under keys derived from a fresh ECDH agreement. An
observer sees connection metadata, frame sizes and timing, but not text, names or keys.

*Residual risk:* traffic analysis. Message lengths are not padded; connection times are not
hidden. An observer on the same network can tell that two devices are talking.

### A2 — active attacker

The handshake is signed by both identity keys and covers both hellos. A substituted ephemeral
key changes the transcript and invalidates both signatures. If the peer's key was pinned, the
session is refused unless the key matches the pin; the app reports this rather than silently
accepting a new key.

*Residual risk:* if the attacker controls the code exchange — for example, replaces a QR shown
on a screen or sends a screenshot with a different code — the key is pinned to the attacker.
The defense is physical: scan from the person's own screen and/or compare the safety number
over a channel you already trust. The app shows the safety number prominently for this reason.

### A3 — malicious peer

A peer with the real private key is, by definition, the person you are talking to. They can
keep, forward or screenshot anything. They can also open many connections; there is no rate
limiting beyond timeouts. They cannot read messages you send to a different peer, because
session keys are per-pair.

### A4 — device compromise

At rest, names and message text are sealed with AES-256-GCM under a key generated in the
Android Keystore and marked non-exportable. A raw database copy is therefore not readable off
the device by ordinary means. Public keys, fingerprints, timestamps and delivery states are
stored unencrypted so the app can index and order them.

*Residual risk:* a rooted device or malware running as the app can ask the Keystore to decrypt,
and the app displays plaintext while a chat is open. The private identity key lives in the
Keystore-sealed preferences but is still usable by the app process. There is no duress mode,
no PIN gate and no plausible deniability.

### A5 / A6 / A7 — out of scope

A compromised OS, a backdoored Keystore, a compromised build host or a coerced person can defeat
any messenger. The website and download path are protected by the hosting account; the APK is
checksummed and signed so a modified download can be detected, but users must actually check.

## 4. Explicit non-goals for v0.1

- **No server, ever.** This is a hard product constraint, not a current limitation. It means no
  offline delivery, no push notifications, no account recovery, no multi-device sync and no
  NAT traversal. These are consequences, not bugs.
- **No PWA.** A browser tab shares an origin and a storage model with the web. InTouch is an
  installed app with its own Keystore-backed storage. A web build was deliberately not made.
- **No group messaging.** Multi-party key agreement (MLS or similar) is a different design.
- **No cover traffic.** Padding and timing obfuscation would help against A1 but also make the
  app heavier; they are not present.
- **No anonymous identity.** The key is stable for the install. Rotation exists only by
  reinstalling, which changes the key visibly to peers.

## 5. Attack surface

| Surface | Exposure | Mitigation |
| --- | --- | --- |
| TCP listener | Any host that can reach the port | Handshake timeout, frame caps, signature checks, no message processing before AUTH |
| mDNS advertisement | Same link | Contains only name, handle, public key, port; can be disabled by not using discovery |
| QR input | Untrusted text | Strict parser, returns null on inconsistency, bounds key size, never executes content |
| Deep link `intouch://pair` | Any app on the device | Same strict parser; cannot create an identity or bypass verification |
| Clipboard | System-wide | Only copies the pairing URI or a safety number; never private keys |
| Backups | Google backup / device transfer | Disabled in the manifest and data-extraction rules |
| Website | Public | Static files, no cookies, no analytics, strict CSP, no third-party requests |

## 6. Known weaknesses

1. **No independent audit.** The construction is conventional but unproven in review.
2. **No ratchet.** A stolen identity key impersonates the user to peers who have not pinned a
   newer key, and past sessions are not recoverable but future ones are forgeable.
3. **No certificate/transparency layer.** Pairing is the only authenticity signal.
4. **Handshake DoS.** An attacker on the LAN can consume handshake slots; each is bounded by a
   timeout and there is no global session cap beyond memory.
5. **Foreground-only.** Delivery requires both apps open. This is a privacy choice with a
   usability cost, and users should know it before relying on it.
6. **Metadata.** Addresses, ports and timing are visible to the network. A pair of users on a
   shared network are linkable to each other.
7. **No key rotation UI.** Reinstalling is the only rotation. There is no "change identity" flow.

## 7. Reporting

Security reports are welcome through the repository's private security advisory channel.
Please do not open a public issue for a vulnerability that could harm users before a fix is
available. There is no bug bounty.
