# Security policy

InTouch is an alpha, unaudited messenger. The design and its limits are documented in
[docs/THREAT-MODEL.md](docs/THREAT-MODEL.md); read that first.

## Reporting a vulnerability

Please use GitHub's **private vulnerability reporting** on this repository
(Security → Advisories → "Report a vulnerability"). Do not open a public issue for anything
that could harm people who are already using the app.

Useful reports include:

- A way to read or forge messages without the peer's keys.
- A way to bypass the pinned-key check during a handshake or pairing.
- A crash or data leak triggered by a malformed frame, pairing URI or discovery record.
- An unintended network request from the app or the website.

Please include the version (`0.1.0`), Android version, and a minimal description or trace.
There is no bug bounty, but credit is given in the release notes unless you ask otherwise.

## Supported versions

Only the latest published release is supported. v0.1.x receives fixes for security-relevant
defects; earlier builds should be upgraded.

## Signed releases

Every APK is signed with the certificate published on
[intouch.cculture.net](https://intouch.cculture.net/#download) and shipped with `SHA256SUMS`.
A release signed with a different certificate is not an InTouch update.
