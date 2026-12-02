# Privacy, plainly

This document describes what InTouch v0.2 stores, where it goes, and what the website does. It is
written to be read by a normal person, not only by a lawyer.

## The short version

- There is **no account**, no sign-up, no email, no phone number.
- There is **no server that can read your messages**. The two phones use a public peer-to-peer
  transport (iroh) to find each other and to connect. A relay may forward encrypted packets when
  a direct connection is blocked, but it cannot read them and does not keep them.
- There is **no server-side mailbox** in this release. If the other phone is offline, your message
  waits on your phone.
- There is **no analytics**, no crash reporting, no advertising SDK, no third-party code that
  profiles you.
- Your identity, contacts and messages stay in the app's private storage on your phone. Names
  and message text are encrypted at rest with a key held by the Android Keystore.
- The website is a set of static files. It sets no cookies and loads nothing from third parties.

## What “no readable server” means

InTouch does not run a backend. The phones use [iroh](https://iroh.computer)’s public
infrastructure:

| Component | What it sees | What it cannot see |
| --- | --- | --- |
| Discovery (n0 DNS/pkarr) | Node ids, advertised addresses, lookup timing | Message contents, names, keys |
| Relay (n0) | Two node ids talking, timing, packet sizes | Message contents (QUIC + InTouch encryption), your contact list |
| Project servers | Nothing — there are none | Everything |

The relay is a packet forwarder, not a mailbox. It does not store a message while the recipient
is offline. That distinction is why an offline message waits on the sender's device.

## What the app stores on the device

| Data | Where | Encrypted at rest |
| --- | --- | --- |
| Display name | app preferences | Yes, AES-256-GCM (Keystore key) |
| Identity private key (PKCS#8) | app preferences | Yes, AES-256-GCM (Keystore key) |
| iroh transport secret (32 bytes) | app preferences | Yes, AES-256-GCM (Keystore key) |
| Identity public key | app preferences + database | No — it is public by design |
| Contact names | SQLite | Yes |
| Contact public keys, fingerprints | SQLite | No — public by design |
| Contact’s last transport ticket / LAN address | SQLite | No — a dialling capability, not a secret message |
| Message text | SQLite | Yes |
| Message ids, timestamps, delivery state, read flag | SQLite | No |

There is no log file of messages, no export and no share-history feature. The only data that
leaves the app is what you type into a chat (sealed end to end), the pairing code you choose to
share, and the transport metadata needed to reach the peer.

## Android permissions and why

| Permission | Why |
| --- | --- |
| `INTERNET` | To reach the peer over TCP or QUIC, and to use iroh discovery/relay infrastructure. |
| `ACCESS_NETWORK_STATE` | To read whether a network exists and to show transport status. |
| `ACCESS_WIFI_STATE` | To hold a multicast lock for optional LAN discovery. |
| `CHANGE_WIFI_MULTICAST_STATE` | Required for receiving mDNS/DNS-SD advertisements on Wi-Fi. |
| `CAMERA` | Only while the QR scanner screen is open. Nothing is recorded or uploaded. |
| `FOREGROUND_SERVICE` + `FOREGROUND_SERVICE_REMOTE_MESSAGING` | To keep the encrypted endpoint open in the background so messages can arrive. |
| `POST_NOTIFICATIONS` | To show the ongoing listener notice and new-message notifications. Optional on Android 13+; the app still works without it, but you will not be alerted while it is in the background. |

InTouch does **not** request location, contacts, storage, SMS, phone state, microphone or the
advertising ID.

Notification previews are rendered by Android and can appear on the lock screen. If that matters
to you, turn off notification previews in Android settings. InTouch itself stores message text
encrypted.

## Backups

`android:allowBackup="false"` is set, and the Android 12+ data-extraction rules exclude the
app's files, databases and preferences from cloud backup and device-to-device transfer. In
practice this means a lost or factory-reset phone loses the identity and history. That is the
price of holding the keys on the device: there is nowhere else for them to live.

## Deletion

- Removing a contact deletes that contact and its messages from the database.
- "Delete my identity and all messages" deletes the database, the encrypted preferences, the
  Keystore key and the stored transport secret, and stops the listener service.
- Uninstalling the app removes the app's data directory and the Keystore alias.
- There is no remote wipe and no account to delete on a server, because neither exists.

## The website

`intouch.cculture.net` is a static site served by Cloudflare Pages.

- **No cookies**, no localStorage, no session storage.
- **No analytics** of any kind, no pixels, no heatmaps.
- **No third-party requests**: fonts, scripts and images are served from this domain.
- The only scripts are `app.js` (the "copy hash" buttons and a table-of-contents highlight) and
  `join.js` (the invite page). Neither makes a network request.
- Invite links carry the sender's public key and transport ticket after `#`. Browsers never send
  the fragment to a server, so the site does not see whose invite was opened or which key it
  contains. `join.js` reads that fragment locally and turns it into an `intouch://` link.
- `/.well-known/assetlinks.json` lets Android verify the domain for App Links. It contains the
  app's package name and public signing-certificate fingerprint; it contains no secret.
- The APK is linked from `/downloads/` on this domain and delivered from a signed GitHub Releases
  asset. GitHub sees the download request like any other file host.

Cloudflare, as the host, processes standard HTTP request data (IP address, user agent, path)
to serve and protect the site, as any web host does. The project does not receive or build
profiles from that data and has no analytics product attached to it.

## Downloads and updates

- The APK is signed; the certificate SHA-256 is published on the download page.
- `SHA256SUMS` is published with each release.
- The app performs **no update check**. It never contacts this website or GitHub. You update by
  downloading a newer APK yourself, or by using Obtainium, which checks GitHub on your behalf.

## Network metadata

InTouch cannot hide the fact that two devices are talking. Transport infrastructure can see node
ids or addresses, connection times and packet sizes. Message content is encrypted end to end; the
fact of the conversation is not hidden. If that matters to you, use a network you trust or a
private hotspot.

## Changes

This document describes v0.2.0. If a later version changes any of the above, the change will be
listed in the release notes before the release is published. The product constraint — no server
that can read messages, no account, no analytics — is not expected to change.
