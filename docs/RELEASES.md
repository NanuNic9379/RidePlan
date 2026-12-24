# Release plan

Every merge to `main` still publishes a beta APK (`v0.M.N`). On top of that, the work is grouped
into planned releases, one GitHub milestone each, ordered by issue priority (P1 first, then P2,
then P3). A planned release is cut when its milestone has no open issues; the dates are targets,
not promises.

| Release | Target | Content |
|---|---|---|
| v0.2 Ready to ride | 2026-12-06 | All P1: data builds, background navigation, ready without signal, safe sharing and import, field test. Milestone complete, tag not cut yet |
| v0.3 Ride day | 2027-01-10 | P2 riding without signal: navigation extras, per-ride mode and bike, stop editing, track guidance. Left: device checks (#73, #74, #75, #77, #111) |
| v0.4 Plan and share | 2027-01-24 | P2 planning and sharing: France, Spain-Portugal, ride sheet details, web page, own Nostr key, profile with photo and social links. Left: offline checks for #71 and #72, #84 elevation, #227 closing |
| v0.5 Open project | 2027-02-07 | P2 project: accessibility, Weblate, App Links, supply chain, tests, licences, stable and beta channels (#183) |
| RC1 | 2027-02-08 | Release candidate: two-week field ride (#792) |
| **v1.0 Official release** | **2027-03-15** | First stable Android release (criteria below). Two weeks of RC plus one buffer week; 2027-04-30 stays the fallback |
| v1.1 More Europe | 2027-05-31 | P3: DE-AT-CH, Balkans, region maps, more riding modes, ZTL warning (#287), F-Droid alternatives (#126) |
| v1.2 Ride tools | 2027-07-31 | P3: ride extras, battery, maintenance, cornering analysis (#296), voice leftovers (#793, #794) |
| v1.3 Community | 2027-09-30 | P3: Nostr community, Explore tab (#98), friends on the map |
| v1.4 iPhone | 2027-12-31 | P3: the iPhone app (on hold) |

## When RidePlan stops being a beta (v1.0)

Status on 2026-12-23:

- All P1 and P2 issues closed (milestones v0.2 to v0.5). **Partly met:** v0.2 is done; the rest
  are mostly field checks and small agent tasks.
- A release candidate ridden for at least two weeks with no open P1 bug, following
  [field-test.md](field-test.md) (#792). **Not met:** no RC exists yet.
- Offline data for Italy, the Alps, France and Spain-Portugal rebuilt automatically every month.
  **Met in design:** all areas have a published build; the first scheduled cycles for France and
  Spain-Portugal are still to be seen (2027-01-01 and 2027-01-08).
- Stable and beta update channels (#183). **Not met**, next in line.
- Release notes (#182). **Met.**
- Maintenance guide (#181). **Met.**
- Signing key custody documented (#125). **Partly met:** secrets are listed, custody text is open.

The iPhone app is not part of v1.0: it follows in v1.4.

## Owner decisions

Open decisions that the dates depend on (status 2026-12-23):

1. Ride the RC for two weeks and do the device checks (#73, #74, #75, #77, #111, Bluetooth intercom).
   If there is no riding time before 2027-01-10, #73 to #75 move to v0.5.
2. Licence and F-Droid (#126): keep PolyForm Noncommercial and use IzzyOnDroid or an own repo, or
   change the licence. F-Droid left the v1.0 gate.
3. Google Play: recommended is GitHub-only for v1.0 and Play as a later track.
4. Elevation source for #84 (Valhalla height or an external DEM).
5. Google Assistant integration (#794), a privacy decision.
6. Weblate project (#120), user Pages repo (#127), Discussions (#133), key custody facts (#125).
7. UI redesign epic (#497) is not a v1.0 blocker unless the owner decides otherwise.
8. iPhone stays on hold (v1.4).

## Update channels: Stable and Beta (#183)

The app has two update channels, chosen in **About and updates**. A rider on one never sees the
other's versions.

| | Stable | Beta |
|---|---|---|
| Release tag | `vX.Y.Z` (X at least 1) | `v0.M.P` (P = patch, restarts at 0 for every minor; the build number is in the manifest and the notes) |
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
2. Actions > **Promote** > Run workflow: `beta_tag` = `v0.2.340`, `version` = `1.0.0`
   (`gh workflow run promote.yml -f beta_tag=v0.2.340 -f version=1.0.0`).
3. The workflow stops if the beta is missing, is not a pre-release, was promoted before, is not
   newer than the last Stable, or the version already exists. It checks `SHA256SUMS.txt`, the build
   attestation and the signer certificate pinned in `SECURITY.md`, then creates Release `vX.Y.Z`
   with the same files and a manifest with `channel: stable` and the beta's `version_code`. The
   notes list the betas since the last Stable. The Release is marked **latest**; F-Droid builds
   from these `vX.Y.Z` tags.
4. Promote an early version soon after the channels ship: until the first Stable exists, the
   Stable channel says "No Stable version yet" and new installs follow Beta.

Pruning (`release.yml`, #182) only ever deletes `v0.M.N` pre-releases (any minor) beyond the newest 30; a Stable
Release is never a candidate. Promote a beta while it is still inside that window.

### Existing and new installs

Installs that already had the app stay on **Beta** and see a one-time notice. A new install follows
Beta until a Stable Release exists, then Stable. F-Droid builds have no channel choice and no check
button: they show "F-Droid keeps RidePlan up to date" with an "Open F-Droid" button.
