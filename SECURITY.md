# Security

## How to report

If you find a flaw (for example a way to forge a route, get a non-official APK installed
or read someone's location), **do not open a public issue**: use
"Report a vulnerability" in the Security tab of this repository.

- Reply within **7 days**.
- Fix or fix plan within **90 days**; then the flaw is made public with
  acknowledgements, if you want them.

## Supported versions

Only the latest version published in the Releases (today the newest beta). Fixes are not backported.

## Scope

In scope: the Android app (and the iOS code), the web pages of ride, group and follow links, updates from the Releases, GPX, KML and link import,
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

### Build provenance

Release APKs also carry a signed [build provenance attestation](https://docs.github.com/en/actions/security-guides/using-artifact-attestations-to-establish-provenance-for-builds)
(SLSA), created by the `Release` workflow of this repository. It proves the file was built from
this repository's code by GitHub Actions, not on someone's laptop. With the
[GitHub CLI](https://cli.github.com/) and the downloaded APK:

```
gh attestation verify RidePlan-0.5.N-arm64-v8a.apk --repo NanuNic9379/RidePlan
```

A successful check prints the workflow and the commit the APK was built from. If it fails, do not
install the file. APKs from Releases before this was added have no attestation.

## Installing the APK: which warning is it?

Two different Android screens look alike but mean different things.

- **"Install unknown apps" confirmation (normal).** Android asks you to allow your browser or file
  manager (or RidePlan itself, for in-app updates) to install apps from outside Google Play. It is
  generic: it appears for every app that is not from a store and says nothing about RidePlan.
- **Play Protect "harmful app" or "app blocked" warning (not expected).** Google Play Protect, or a
  phone-maker scanner such as Xiaomi Security, says the app is harmful, unsafe or blocked. This is
  a classification of the file and we want to hear about it.

Before installing, you can check the file you downloaded:

1. SHA-256 of the file: each Release has a `SHA256SUMS.txt` (also shown by GitHub next to every file).
   With the APK and `SHA256SUMS.txt` in the same folder, run `sha256sum -c --ignore-missing SHA256SUMS.txt`
   (Linux, macOS), or compare by hand with `sha256sum RidePlan-*.apk` (Linux, macOS),
   `Get-FileHash RidePlan-*.apk` (Windows PowerShell) or a hash app on the phone.
2. Signer: `apksigner verify --print-certs RidePlan.apk` must print the certificate SHA-256 above.

Other messages you may meet, none of them specific to RidePlan:

- **Android 13+ "Restricted setting" when enabling notification access.** RidePlan uses notification
  access only to read and control the music player (play/pause, next track) during a ride. Android blocks
  that switch for apps installed from a file instead of a store and says "Restricted setting". It is a
  general Android rule for sideloaded apps, not a verdict on RidePlan. To allow it: Settings, Apps,
  RidePlan, tap the three-dot menu (top right), "Allow restricted settings", confirm with your screen lock,
  then turn on notification access for RidePlan. The wording and menu position vary by phone maker
  ([Google help](https://support.google.com/android/answer/12623953)). Skip it if you do not use the
  music controls: everything else works without it.
- **Chrome "this file might be harmful" / "uncommon download".** Chrome (Safe Browsing) warns about
  APK files in general and about files it has not seen often. Check the hash and signer above, then keep it.
- **Play Protect "scan app" / "unknown developer".** Play Protect offers to send an app from outside
  Google Play to Google for scanning ([Play Protect help](https://support.google.com/googleplay/answer/2812853)).
  Choosing "Scan app" is safe. "Install anyway" is fine once hash and signer match.
- **Android developer verification (Google, 2026).** From 30 September 2026 apps must come from a
  registered developer to be installed from participating stores on certified devices in Brazil, Indonesia,
  Singapore and Thailand, with a global rollout planned from 2027. Unregistered apps can still be installed
  with adb or Android's "advanced flow" for power users. See the
  [official page](https://developer.android.com/developer-verification). The project is preparing to
  register the package name and signing certificate so installs stay as simple as today (#390).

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

## Names on shared rides

A ride sent as a link, QR or GPX file can carry the sender's nickname and, if Nostr is on, their public
key as "Created by" and "Received from". They are not signed, so anyone can write any name:
the app marks them as not verified and they prove nothing about who made a ride. They are never put in
published Nostr rides, and the switch "Share my nickname with rides I create or send" turns them off.

## Ordinary bugs

The project email, rideplan.app.assistance@gmail.com, is for ordinary bugs and suggestions only, never for vulnerabilities:
use the private vulnerability report above for those.
