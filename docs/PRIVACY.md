# Privacy, plainly

This document describes what InTouch v0.1 stores, where it goes, and what the website does.
It is written to be read by a normal person, not only by a lawyer.

## The short version

- There is **no account**, no sign-up, no email, no phone number.
- There is **no server** operated by this project. No message ever transits a machine we control.
- There is **no analytics**, no crash reporting, no advertising SDK, no third-party code that
  phones home.
- Your identity, contacts and messages stay in the app's private storage on your phone. Names
  and message text are encrypted at rest with a key held by the Android Keystore.
- The website is a set of static files. It sets no cookies and loads nothing from third parties.

## What the app stores on the device

| Data | Where | Encrypted at rest |
| --- | --- | --- |
| Display name | app preferences | Yes, AES-256-GCM (Keystore key) |
| Identity private key (PKCS#8) | app preferences | Yes, AES-256-GCM (Keystore key) |
| Identity public key | app preferences + database | No — it is public by design |
| Contact names | SQLite | Yes |
| Contact public keys, fingerprints | SQLite | No — public by design |
| Message text | SQLite | Yes |
| Message ids, timestamps, delivery state, read flag | SQLite | No |
| Last known address/port of a contact | SQLite | No |

There is no log file of messages, no export and no share-history feature. The only data that
leaves the app is what you type into a chat, sent over the direct socket to that one peer, and
optionally a pairing URI or safety number you copy or share yourself.

## Android permissions and why

| Permission | Why |
| --- | --- |
| `INTERNET` | To open a raw TCP socket to a peer you chose. There is no HTTP client in the app. |
| `ACCESS_NETWORK_STATE` | To read whether a network exists and to show your local address. |
| `ACCESS_WIFI_STATE` | To hold a multicast lock for optional LAN discovery. |
| `CHANGE_WIFI_MULTICAST_STATE` | Required for receiving mDNS/DNS-SD advertisements on Wi-Fi. |
| `CAMERA` | Only while the QR scanner screen is open. Nothing is recorded or uploaded. |

InTouch does **not** request location, contacts, storage, notifications, SMS, phone state,
microphone or the advertising ID.

## Backups

`android:allowBackup="false"` is set, and the Android 12+ data-extraction rules exclude the
app's files, databases and preferences from cloud backup and device-to-device transfer. In
practice this means a lost or factory-reset phone loses the identity and history. That is the
price of "no server": there is nowhere else for it to live.

## Deletion

- Removing a contact deletes that contact and its messages from the database.
- "Delete my identity and all messages" deletes the database, the encrypted preferences and the
  Keystore key.
- Uninstalling the app removes the app's data directory and the Keystore alias.
- There is no remote wipe and no account to delete on a server, because neither exists.

## The website

`intouch.cculture.net` is a static site served by Cloudflare Pages.

- **No cookies**, no localStorage, no session storage.
- **No analytics** of any kind, no pixels, no heatmaps.
- **No third-party requests**: fonts, scripts and images are served from this domain.
- The only script is `app.js`, which implements the "copy hash" buttons and a table-of-contents
  highlight. It makes no network requests.
- The APK is served from `/downloads/` on this domain and mirrored on GitHub Releases.

Cloudflare, as the host, processes standard HTTP request data (IP address, user agent, path)
to serve and protect the site, as any web host does. The project does not receive or build
profiles from that data and has no analytics product attached to it.

## Downloads and updates

- The APK is signed; the certificate SHA-256 is published on the download page.
- `SHA256SUMS` is published with each release.
- The app performs **no update check**. It never contacts this website or GitHub. You update by
  downloading a newer APK yourself, or by using Obtainium, which checks GitHub on your behalf.

## Network metadata

InTouch cannot hide the fact that two devices are talking. Someone observing the same network
can see addresses, ports, connection times and message sizes. The content is encrypted; the
fact of the conversation is not hidden. If that matters to you, use a network you trust or a
private hotspot.

## Changes

This document describes v0.1.0. If a later version changes any of the above, the change will be
listed in the release notes before the release is published. The product constraint — no
relay, no server, no analytics — is not expected to change, because it is the reason the app
exists.
