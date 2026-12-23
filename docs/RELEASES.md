# Release plan

Every merge to `main` still publishes a beta APK (`v0.1.N`). On top of that, the work is grouped
into planned releases, one GitHub milestone each, ordered by issue priority (P1 first, then P2,
then P3). A planned release is cut when its milestone has no open issues; the dates are targets,
not promises.

| Release | Target | Content |
|---|---|---|
| v0.2 Ready to ride | 2026-12-06 | All P1: data builds, background navigation, ready without signal, safe sharing and import, field test |
| v0.3 Ride day | 2027-01-17 | P2 riding without signal: navigation extras, per-ride mode and bike, stop editing, track guidance |
| v0.4 Plan and share | 2027-02-28 | P2 planning and sharing: France, Spain-Portugal, ride sheet details, web page, own Nostr key, profile with photo and social links |
| v0.5 Open project | 2027-03-31 | P2 project: accessibility, Weblate, App Links, supply chain, tests, licences |
| **v1.0 Official release** | **2027-04-30** | First stable Android release (criteria below) |
| v1.1 More Europe | 2027-05-31 | P3: DE-AT-CH, Balkans, region maps, more riding modes |
| v1.2 Ride tools | 2027-07-31 | P3: ride extras, battery, release channels and maintenance |
| v1.3 Community | 2027-09-30 | P3: Nostr community, friends on the map |
| v1.4 iPhone | 2027-12-31 | P3: the iPhone app |

## When RidePlan stops being a beta (v1.0)

- All P1 and P2 issues closed (milestones v0.2 to v0.5).
- A release candidate ridden for at least two weeks with no open P1 bug, following
  [field-test.md](field-test.md).
- Offline data for Italy, the Alps, France and Spain-Portugal rebuilt automatically every month.
- Stable and beta update channels (#183), release notes (#182) and the maintenance guide (#181).
- Signing key custody documented (#125).

The iPhone app is not part of v1.0: it follows in v1.4.

## Update channels: Stable and Beta (#183)

The app has two update channels, chosen in **About and updates**. A rider on one never sees the
other's versions.

| | Stable | Beta |
|---|---|---|
| Release tag | `vX.Y.Z` (X at least 1) | `v0.1.N` |
| GitHub flag | not a pre-release, marked **latest** | **pre-release** |
| Made by | `promote.yml`, by hand | `release.yml`, on every merge to `main` |
| The app reads | `/releases/latest/download/rideplan-update.json` | the newest 10 Releases from the GitHub API, the highest `version_code` among the pre-releases (about one call every 12 hours) |
| Notifications | as before, once per version | at most one a day; the banner always shows |
| What's New | full sheet after an update | a short message with "See changes" |

The pre-release flag is the source of truth. `rideplan-update.json` carries `channel` and an explicit
`version_code`, because the tag of a Stable Release (`v1.0.0`) does not hold the number the app
compares. The app only installs a higher `version_code` than the installed one
(`UpdateRules.isNewer`): a rider who goes from Beta back to Stable with a newer build installs
nothing and sees "Waiting for the next Stable version". There is never a downgrade.

### Promoting a beta to Stable

A Stable version is a tested beta, **copied, not rebuilt**: the APK bytes, the signature and the
version code stay exactly what was tested.

1. Ride the beta you want to promote (see [field-test.md](field-test.md)).
2. Actions > **Promote** > Run workflow: `beta_tag` = `v0.1.340`, `version` = `1.0.0`
   (`gh workflow run promote.yml -f beta_tag=v0.1.340 -f version=1.0.0`).
3. The workflow stops if the beta is missing, is not a pre-release, was promoted before, is not
   newer than the last Stable, or the version already exists. It checks `SHA256SUMS.txt`, the build
   attestation and the signer certificate pinned in `SECURITY.md`, then creates Release `vX.Y.Z`
   with the same files and a manifest with `channel: stable` and the beta's `version_code`. The
   notes list the betas since the last Stable. The Release is marked **latest**; F-Droid builds
   from these `vX.Y.Z` tags.
4. Promote an early version soon after the channels ship: until the first Stable exists, the
   Stable channel says "No Stable version yet" and new installs follow Beta.

Pruning (`release.yml`, #182) only ever deletes `v0.1.N` pre-releases beyond the newest 30; a Stable
Release is never a candidate. Promote a beta while it is still inside that window.

### Existing and new installs

Installs that already had the app stay on **Beta** and see a one-time notice. A new install follows
Beta until a Stable Release exists, then Stable. F-Droid builds have no channel choice and no check
button: they show "F-Droid keeps RidePlan up to date" with an "Open F-Droid" button.
