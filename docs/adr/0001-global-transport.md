# ADR 0001 — Global transport for InTouch

- **Status:** accepted, shipped in v0.2.0
- **Date:** 2026-12-02
- **Supersedes:** the v0.1 “no relay for any reason” product constraint

## Context

v0.1 was honest and deliberately small: two phones on the same Wi-Fi (or a reachable address)
opened a TCP socket, ran an in-band ECDH handshake, and exchanged framed, sealed messages. No
server, no NAT traversal, no offline delivery. That worked, but it meant InTouch was unusable
for the ordinary case: two people on mobile networks, in different cities, behind carrier NAT.

The requested product goal is the connectivity model used by Keet: a stable identity, global
peer discovery, direct connections where possible, hole punching through NAT, an encrypted relay
when a direct path cannot be found, and a listener that keeps running in the background. Keet is
not actually serverless — HyperDHT uses public bootstrap nodes, relays assist hole punching, and
Keet’s own documentation describes blind peers as “putting the server in serverless”.

The old constraint (“no relay, ever”) therefore had to change, or the product could not do the
thing it was asked to do. The new constraint is narrower and testable: **no central server that
can read, forge or retain message contents**.

## Decision

Use **iroh 1.2.0** (`computer.iroh:iroh-android:1.2.0`) as the global transport, alongside the
existing LAN TCP path.

- **Discovery:** iroh’s n0 DNS/pkarr discovery publishes a node id and its current addresses.
  It sees node ids and address records, not messages.
- **Connectivity:** QUIC over UDP, with hole punching. When a direct path fails, an n0 relay
  forwards opaque QUIC packets between the two node ids.
- **ALPN:** `intouch/1`, one application protocol for all InTouch traffic.
- **Identity:** the app-level P-256 identity is unchanged. The iroh node has a separate Ed25519
  transport key. The pairing code carries the peer’s `EndpointTicket`; after pairing, the ticket
  is pinned in the contacts database. The existing in-band handshake still proves possession of
  the P-256 identity, so a swapped transport key cannot impersonate a contact.
- **Pairing:** version 2 of `intouch://pair` adds `t=<ticket>` and makes the LAN `h`/`p` fields
  optional. Version 1 codes still parse.
- **Background:** a foreground service owns the process-wide endpoint and shows a quiet ongoing
  notification, so messages can arrive with the screen off. This is listening, not storing.
- **Offline delivery:** not part of this decision. A sender’s message waits on the sender’s
  device and is retried when a session opens. Blind ciphertext replicas are a later, separate
  design (v0.3), and must be described as infrastructure if they ship.

## Alternatives considered

| Option | Why not |
| --- | --- |
| **jvm-libp2p** | The JVM implementation does not ship Kademlia DHT, DCUtR hole punching or bootstrap. It offers circuit-relay-v2, AutoNAT and mDNS. That is not a Keet-equivalent connectivity model and would need major upstream work. |
| **nodejs-mobile + HyperDHT** | This is Keet’s exact JS stack and would work, but adds a Node runtime, a second language/runtime boundary and a much larger APK. Rejected for this release; still the fallback if iroh’s Android bindings prove unstable. |
| **Custom DHT + hole punching** | A distributed-systems project in its own right. Unacceptable security and maintenance surface for a two-person messenger. |
| **Direct TCP only, as v0.1** | Fails the actual product requirement. Kept as the LAN fast path, not as the whole product. |

## Trust model

The relay and discovery service are run by the iroh project (n0), not by OriginLabs. They are
public infrastructure and are treated as untrusted for content:

1. **QUIC already encrypts** each connection between node ids.
2. **InTouch seals every message again** with AES-256-GCM under the in-band session keys, and
   authenticates the message id and session id as associated data.
3. The relay can observe that two node ids are communicating, when, and roughly how many bytes.
   It cannot read or modify message contents, and it does not store messages.
4. Discovery can observe which node ids are looked up and their advertised addresses. It cannot
   read messages.

A relay is therefore a metadata-visible, content-blind packet forwarder. That is a real
trade-off, and the public docs say so.

## Costs

- The APK grows by roughly 21 MB of native libraries (`libiroh_ffi.so`, `libjnidispatch.so`)
  for `arm64-v8a` and `armeabi-v7a`. The desktop natives bundled in the JVM jar are excluded.
- The AAR requires minSdk 24; InTouch already targets minSdk 26.
- iroh’s Android bindings need `IrohAndroid.installAndroidContext(context)` before the first
  endpoint, so `InTouchApp` does that in `Application.onCreate`.
- Both shipped ABIs’ native libraries are 16 KB page-size aligned.

## Consequences

- Docs, site copy, the threat model and the privacy page must stop claiming “no server”. They
  now say “no server that can read your messages”, and explain relay metadata.
- `scripts/check-no-relay.sh` no longer bans relays or UDP. It bans analytics, push providers,
  HTTP client SDKs, a project-owned server directory and PWA files, and it checks the permission
  allowlist.
- A relay outage or DNS discovery outage degrades reachability but does not expose plaintext.
- A future self-hosted relay mode is possible; the app currently uses iroh’s default n0 relays.

## Verification in this release

- Host JVM test: two real iroh endpoints, ticket round-trip, QUIC connect, ALPN `intouch/1`,
  framed message exchange (`IrohTransportTest`).
- Ticket round-trip through the `intouch://pair?v=2` parser.
- `:app:assembleDebug` packaging inspection: only `arm64-v8a` and `armeabi-v7a` native libraries,
  no desktop natives.
- No emulator or physical device was available in the build environment; device behaviour
  (background service, notifications, real NAT traversal) still needs field testing.
