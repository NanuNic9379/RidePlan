# Security

## How to report

If you find a flaw (for example a way to forge a route, get a non-official APK installed
or read someone's location), **do not open a public issue**: use
"Report a vulnerability" in the Security tab of this repository.

- Reply within **7 days**.
- Fix or fix plan within **90 days**; then the flaw is made public with
  acknowledgements, if you want them.

## Supported versions

Only the latest version published in the Releases. Fixes are not backported.

## Scope

In scope: the Android and iOS app, updates from the Releases, GPX, KML and link import,
the road data (`routing-data`) and the pipelines of this repository.
Out of scope: external services (OpenFreeMap, Google, GitHub, Nostr relays), rooted or
modified phones, attacks that require the unlocked phone in hand.

## Verifying the APK

Official APKs are signed with this certificate (CN=RidePlan, O=NanuNic9379):

```
SHA-256: B6:B2:A9:4D:4D:6F:A4:F9:D9:D9:8C:57:50:95:71:61:15:07:AB:BE:10:A1:FE:DA:F9:02:3A:54:99:B9:5C:40
```

To check: `apksigner verify --print-certs RidePlan.apk`. If the fingerprint differs, do not
install it. The app updates itself only with APKs signed with the same certificate.

## Installing the APK: which warning is it?

Two different Android screens look alike but mean different things.

- **"Install unknown apps" confirmation (normal).** Android asks you to allow your browser or file
  manager (or RidePlan itself, for in-app updates) to install apps from outside Google Play. It is
  generic: it appears for every app that is not from a store and says nothing about RidePlan.
- **Play Protect "harmful app" or "app blocked" warning (not expected).** Google Play Protect, or a
  phone-maker scanner such as Xiaomi Security, says the app is harmful, unsafe or blocked. This is
  a classification of the file and we want to hear about it.

Before installing, you can check the file you downloaded:

1. SHA-256 of the file: each file in the [Releases](https://github.com/NanuNic9379/RidePlan/releases)
   shows its SHA-256 next to the download. Compare it with `sha256sum RidePlan-*.apk` (Linux, macOS),
   `Get-FileHash RidePlan-*.apk` (Windows PowerShell) or a hash app on the phone.
2. Signer: `apksigner verify --print-certs RidePlan.apk` must print the certificate SHA-256 above.

If a scanner warns about an APK whose hash and signer both match, please tell us. Send a screenshot
(or the exact text), the name of the scanner (Play Protect, Package Installer, Xiaomi Security, other),
the app version, the phone model and Android or ROM version, and where you downloaded the APK from. Open a
[GitHub issue](https://github.com/NanuNic9379/RidePlan/issues) or write to
rideplan.app.assistance@gmail.com. Do not send private keys or personal data.

## Nostr keys and relays

The app can publish rides and photo spots on Nostr, follow rides and share live positions with a
group, encrypted. The private key of your Nostr identity (`nsec...`) lives in a separate signer app.
Do not paste it anywhere: not in an issue, a chat or a web page. The project will never ask you
for it.

Relays, and anyone watching them, can see public Nostr events and the requests the app sends.
Live positions are encrypted so only the group can read them, yet relays still see who connects
and the outer part of each short-lived event. Treat group links and keys as private, as
[the privacy policy](docs/PRIVACY.md) explains.

## Ordinary bugs

The project email, rideplan.app.assistance@gmail.com, is for ordinary bugs and suggestions only, never for vulnerabilities:
use the private vulnerability report above for those.
