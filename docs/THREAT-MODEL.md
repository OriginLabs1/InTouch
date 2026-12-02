# InTouch threat model

Scope: InTouch v0.2.0, the Android app in this repository and the static site at
intouch.cculture.net. Reviewed: 2026-12, by the project itself. This is a design document, not
an independent audit.

## 1. Assets

1. **Message content** — text a person sends to one peer.
2. **Identity private key** — the P-256 key that authenticates a person.
3. **Contact list and metadata** — who someone talks to, when, and from which address or node.
4. **Availability** — the ability to communicate when both people want to.

## 2. Adversaries

| # | Adversary | Capability | In scope |
| --- | --- | --- | --- |
| A1 | Passive network observer | Reads packets on the shared Wi-Fi, hotspot, carrier path or relay path | Yes |
| A2 | Active network attacker | Injects, drops, modifies, substitutes a connection | Yes |
| A3 | Malicious peer | Holds a real key, behaves dishonestly | Partly |
| A4 | Device thief / forensic tool | Has the storage image, possibly the unlocked app | Partly |
| A5 | Platform / supply chain | Compromised OS, Keystore, or build | No |
| A6 | Physical coercion | Can compel a person | No |
| A7 | Relay and discovery operator | Sees node ids, addresses, timing and sizes; forwards packets | Yes, as an honest-but-curious party |
| A8 | Hoster / DNS | Controls the website and download path | Out of app scope |

## 3. Guarantees

### A1 — passive observer

Messages are sealed with AES-256-GCM under keys derived from a fresh ECDH agreement inside a
QUIC stream that is itself encrypted. An observer sees connection metadata, frame sizes and
timing, but not text, names or keys.

*Residual risk:* traffic analysis. Message lengths are not padded; connection times are not
hidden. An observer can tell that two node ids or two addresses are talking.

### A2 — active attacker

The in-band handshake is signed by both P-256 identity keys and covers both hellos. A substituted
ephemeral key changes the transcript and invalidates both signatures. If the peer's identity was
pinned, the session is refused unless the key matches the pin. The transport node key is separate
and is not trusted on its own; it only has to carry the in-band handshake.

*Residual risk:* if the attacker controls the code exchange — for example, replaces a QR shown on
a screen, sends a screenshot with a different code, or swaps an invite link in transit — the
identity key and ticket are pinned to the attacker. The defence is out-of-band: scan from the
person's own screen where possible, and compare the safety number over a channel you already
trust. A link sent through a chat app inherits that chat app's security; the safety number is what
closes the gap, which is why the app always shows one.

### A3 — malicious peer

A peer with the real private key is, by definition, the person you are talking to. They can keep,
forward or screenshot anything. They can open many connections; there is no rate limiting beyond
timeouts. They cannot read messages you send to a different peer, because session keys are
per-pair.

### A4 — device compromise

At rest, names and message text are sealed with AES-256-GCM under a key generated in the Android
Keystore and marked non-exportable. A raw database copy is therefore not readable off the device
by ordinary means. Public keys, fingerprints, timestamps, delivery states and the last known
ticket/address are stored unencrypted so the app can index, order and reconnect.

*Residual risk:* a rooted device or malware running as the app can ask the Keystore to decrypt,
and the app displays plaintext while a chat is open. The private identity key lives in
Keystore-sealed preferences but is still usable by the app process. There is no duress mode, no
PIN gate and no plausible deniability.

### A7 — relay and discovery

InTouch uses iroh’s default public infrastructure: n0 DNS/pkarr discovery and n0 relays.

- **Discovery** sees node ids, advertised addresses and lookup timing. It does not receive
  messages.
- **Relay** forwards QUIC packets when a direct path is unavailable. It sees that two node ids are
  communicating, when, and roughly how many bytes. QUIC encrypts the stream, and the InTouch
  envelope is sealed again inside it, so the relay cannot read or undetectably modify message
  contents.
- The relay is **not a mailbox**. It does not retain messages for an offline recipient. v0.2 has
  no store-and-forward service.
- A malicious relay can deny service, delay packets or attempt traffic analysis. It cannot
  impersonate a peer: the in-band handshake authenticates the P-256 identity that was pinned.

*Residual risk:* availability and metadata correlation depend on infrastructure the project does
not operate. A future self-hosted relay option is on the roadmap; the content guarantee does not
change.

### A5 / A6 / A8 — out of scope

A compromised OS, a backdoored Keystore, a compromised build host or a coerced person can defeat
any messenger. The website and download path are protected by the hosting account; the APK is
checksummed and signed so a modified download can be detected, but users must actually check.

## 4. Explicit non-goals for v0.2

- **No server that can read messages.** This is the hard product constraint. It does not mean
  “no infrastructure at all”: relay and discovery are infrastructure, but they are content-blind
  and are not operated by this project.
- **No server-side mailbox.** Offline delivery is not implemented. A message waits on the
  sender’s device and is retried on the next session. Blind ciphertext replicas are a separate
  v0.3 design and will be documented before they ship.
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
| iroh QUIC endpoint (UDP) | Any node that can reach the port, plus relays | QUIC encryption, ALPN `intouch/1`, in-band P-256 handshake, frame caps, handshake timeout |
| Relay path | n0 relays and anyone watching them | Relay sees ciphertext and metadata only; in-band authentication is independent of the transport key |
| Discovery | n0 DNS/pkarr | Publishes node id and addresses only; no message content |
| TCP listener (LAN) | Any host that can reach the port | Handshake timeout, frame caps, signature checks, no message processing before AUTH |
| mDNS advertisement | Same link | Contains only name, handle, public key, port; can be disabled by not using discovery |
| QR input | Untrusted text | Strict parser, returns null on inconsistency, bounds key size, never executes content |
| Deep link `intouch://pair` | Any app on the device | Same strict parser; cannot create an identity or bypass verification |
| Notifications | Lock screen | Content preview is shown by the system; the app itself stores text encrypted |
| Clipboard | System-wide | Only copies the pairing URI or a safety number; never private keys |
| Backups | Google backup / device transfer | Disabled in the manifest and data-extraction rules |
| Website | Public | Static files, no cookies, no analytics, strict CSP, no third-party requests |

## 6. Known weaknesses

1. **No independent audit.** The construction is conventional but unproven in review.
2. **No ratchet.** A stolen identity key impersonates the user to peers who have not pinned a
   newer key, and future sessions are forgeable.
3. **No certificate/transparency layer.** Pairing is the only authenticity signal.
4. **Handshake DoS.** Anyone who can reach the endpoint can consume handshake slots; each is
   bounded by a timeout and there is no global session cap beyond memory.
5. **Background limits.** The foreground service keeps the endpoint alive while Android allows
   it. A force-stop, battery optimizer, reboot or network loss stops delivery until the app is
   opened again. There is no push wake-up.
6. **Metadata.** Node ids, addresses, ports, timing and packet sizes are visible to transport
   infrastructure. A pair of users can be linked by traffic analysis.
7. **Relay dependency.** Reachability relies on n0’s discovery and relays. Content is not exposed
   if they fail, but availability is.
8. **Ticket as a capability.** A pairing ticket lets anyone who holds it attempt to dial the
   node. It does not let them read messages or pass the in-band identity check.
9. **No key rotation UI.** Reinstalling is the only rotation. There is no "change identity" flow.

## 7. Reporting

Security reports are welcome through the repository's private security advisory channel.
Please do not open a public issue for a vulnerability that could harm users before a fix is
available. There is no bug bounty.
