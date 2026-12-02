# InTouch threat model

Scope: InTouch v0.3.0, the Android app in this repository and the static site at
intouch.cculture.net. Reviewed: 2026-12, by the project itself. This is a design document, not
an independent audit.

## 1. Assets

1. **Message content** — text a person sends to one peer.
2. **Identity private key** — the P-256 key that authenticates a person.
3. **Recovery kit** — the twelve words plus the sealed identity blob; together they are the key.
4. **Contact list and metadata** — who someone talks to, when, and from which address or node.
5. **Handle claim log** — which key claims which public word, with sequence and lease.
6. **Availability** — the ability to communicate when both people want to.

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
| A9 | Name squatter / claim spammer | Mines many keys and claims desirable handles | Yes, as a cost problem |
| A10 | Name node operator (future) | Stores and answers claims; can omit or split its view | Yes, when nodes exist |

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

At rest, names, message text, the recovery phrase and the recovery blob are sealed with
AES-256-GCM under a key generated in the Android Keystore and marked non-exportable. A raw
database copy is therefore not readable off the device by ordinary means. Public keys,
fingerprints, timestamps, delivery states, handle claims and the last known ticket/address are
stored unencrypted so the app can index, order and reconnect.

The local unlock phrase adds a gate in front of the app: on a cold start, or after "Lock now",
the identity is not loaded, the endpoint is closed and no chat screen is rendered until the
phrase is entered. The verifier is a salted PBKDF2-HMAC-SHA256 value, not the phrase and not the
identity key.

*Residual risk:* a rooted device or malware running as the app can ask the Keystore to decrypt,
and the app displays plaintext while a chat is open. The lock is a UI and process gate, not a
hardware boundary: it does not make the Keystore key unavailable. There is no duress mode and no
plausible deniability. Someone who photographs the recovery kit, or who gets both the code and
the twelve words, becomes the identity.

### A7 — relay and discovery

InTouch uses iroh’s default public infrastructure: n0 DNS/pkarr discovery and n0 relays.

- **Discovery** sees node ids, advertised addresses and lookup timing. It does not receive
  messages.
- **Relay** forwards QUIC packets when a direct path is unavailable. It sees that two node ids are
  communicating, when, and roughly how many bytes. QUIC encrypts the stream, and the InTouch
  envelope is sealed again inside it, so the relay cannot read or undetectably modify message
  contents.
- The relay is **not a mailbox**. It does not retain messages for an offline recipient. v0.3 has
  no store-and-forward service.
- A malicious relay can deny service, delay packets or attempt traffic analysis. It cannot
  impersonate a peer: the in-band handshake authenticates the P-256 identity that was pinned.

*Residual risk:* availability and metadata correlation depend on infrastructure the project does
not operate. A future self-hosted relay option is on the roadmap; the content guarantee does not
change.

### A9 — name squatting and claim spam

A claim costs a signature and proof of work. The default is 16 leading zero bits (about 65,536
SHA-256 attempts), with a floor of 8 and a ceiling of 28. This makes a single registration quick
and thousands of registrations expensive, but it is not a Sybil defence: a funded attacker with
many keys can still mine many claims.

*Residual risk:* without public name nodes, an attacker cannot affect another device's local log;
they can only claim handles that device has not seen. When nodes exist, a node can rate-limit and
refuse records, but it cannot forge an owner's signature. A split view can show different claims
to different clients, which is why the design calls for quorum reads and a log digest. v0.3 does
not claim an answer to that deployment problem.

### A10 — a name node's view

A name node is content-blind by construction: it stores public claims, not messages. It can omit,
delay or partition records, and it can learn which client asked for which handle. It cannot
change a claim without the owner's key, and a client that asks several nodes can union their
answers. The app does not contact any name node in v0.3; the local registry is the only store.

### A5 / A6 / A8 — out of scope

A compromised OS, a backdoored Keystore, a compromised build host or a coerced person can defeat
any messenger. The website and download path are protected by the hosting account; the APK is
checksummed and signed so a modified download can be detected, but users must actually check.

## 4. Explicit non-goals for v0.3

- **No server that can read messages.** This is the hard product constraint. It does not mean
  “no infrastructure at all”: relay, discovery and (future) name nodes are infrastructure, but
  they are content-blind. Relay and discovery are not operated by this project; no name node is
  operated at all yet.
- **No server-side mailbox.** Offline delivery is not implemented. A message waits on the
  sender’s device and is retried on the next session. Blind ciphertext replicas are a separate
  design and will be documented before they ship.
- **No global username authority.** The naming protocol is implemented and tested locally, but
  the project does not run a directory and does not claim that `@name` is unique across every
  install. That needs independent public name nodes first.
- **No account recovery service.** A written kit can restore a key; nobody at the project can.
- **No PWA.** A browser tab shares an origin and a storage model with the web. InTouch is an
  installed app with its own Keystore-backed storage. A web build was deliberately not made.
- **No group messaging.** Multi-party key agreement (MLS or similar) is a different design.
- **No cover traffic.** Padding and timing obfuscation would help against A1 but also make the
  app heavier; they are not present.
- **No concurrent multi-device sync.** Restoring a kit moves the identity; it does not merge two
  live phones. Messages on the new phone start empty.
- **No anonymous identity.** The key is stable for the install. Handle changes revoke a name;
  they do not rotate the identity key.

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
| Notifications | Lock screen | Content preview is shown by the system; the app itself stores text encrypted; a locked app has no endpoint |
| Clipboard | System-wide | Copies the pairing URI, a safety number, or the recovery code on request; never copies the identity key or the twelve words automatically |
| Recovery kit | Paper, screen, optional clipboard | The blob is AES-256-GCM sealed under PBKDF2 from twelve words; the phrase is the real secret and is shown only behind the local lock |
| Name log | App preferences | Public signed claims only; no private keys or messages; verified before storage |
| Local lock | App process | Salted PBKDF2 verifier; gates cold start and “Lock now”, not a hardware boundary |
| Backups | Google backup / device transfer | Disabled in the manifest and data-extraction rules |
| Website | Public | Static files, no cookies, no analytics, strict CSP, no third-party requests |

## 6. Known weaknesses

1. **No independent audit.** The construction is conventional but unproven in review.
2. **No ratchet.** A stolen identity key impersonates the user to peers who have not pinned a
   newer key, and future sessions are forgeable.
3. **No certificate/transparency layer for keys.** Pairing is the only authenticity signal; the
   handle is bound to a key but does not prove that the key belongs to a particular person.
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
9. **No key rotation UI.** Reinstalling or restoring a new identity is the only rotation. A handle
   change revokes the name, not the key.
10. **Handles are not globally unique yet.** A clean install starts with an empty local log, so it
    cannot know about claims made elsewhere. Public name nodes, quorum reads and a transparency
    digest are specified but not deployed.
11. **The local lock is not hardware-backed.** It protects a lost, unlocked phone from a casual
    viewer. Malware running as the app, or a rooted device, can still reach the Keystore and the
    loaded identity.
12. **Leases do not renew themselves in v0.3.** A claim lasts up to 400 days and is refreshed when
    the handle is created, changed or restored. A user who never touches the setting can let it
    lapse, after which another owner may take the word.
13. **Recovery is a single point of failure.** The written kit is powerful and easy to lose. A
    photographed kit is a stolen identity; a lost kit with a lost phone is an unrecoverable
    identity.

## 7. Reporting

Security reports are welcome through the repository's private security advisory channel.
Please do not open a public issue for a vulnerability that could harm users before a fix is
available. There is no bug bounty.
