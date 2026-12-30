# Release plan

Betas (`v0.M.N`) are published once a day, not on every merge (see
[Release cadence](#release-cadence-891)). On top of that, the work is grouped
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

Status on 2026-12-30:

- All P1 and P2 issues closed (milestones v0.2 to v0.5). **Partly met:** v0.2, v0.3 and v0.4 have no
  open issue; v0.5 has some left.
- A release candidate ridden for at least two weeks with no open P1 bug, following
  [field-test.md](field-test.md) (#792). **Not met:** no RC exists yet.
- Offline data for Italy, the Alps, France and Spain-Portugal rebuilt automatically every month.
  **Met in design:** all areas have a published build; the first scheduled cycles for France and
  Spain-Portugal are still to be seen (2027-01-01 and 2027-01-08).
- Stable and beta update channels (#183). **Met:** betas are published daily; no Stable has been
  promoted yet.
- Release notes (#182). **Met.**
- Maintenance guide (#181). **Met.**
- Signing key custody documented (#125). **Met:** see
  [MAINTAINING.md](MAINTAINING.md#signing-key-custody-rotation-leaks).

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
6. Weblate project (#120), user Pages repo (#127), Discussions (#133).
7. UI redesign epic (#497) is not a v1.0 blocker unless the owner decides otherwise.
8. iPhone stays on hold (v1.4).

## Release cadence (#891)

Frequent releases, but not one per merge.

| What | When | What riders see |
|---|---|---|
| Internal build | every merge to `main` | nothing: CI builds and signs the APKs and keeps them as an Actions artifact for 14 days |
| Beta `v0.M.N` | once a day (04:17 UTC), or by hand for a hotfix | a pre-release on the Beta channel |
| Stable `vX.Y.Z` | by hand, from a beta that has been out 7 days | the Release marked **latest** |

**The daily beta train** is a scheduled run of `release.yml` (and `workflow_dispatch`, for a hotfix).
It publishes only if something rider-visible landed since the last published beta:

- a new **What's New entry**: `WhatsNewHighlights.kt` (the one table described there) gained a
  `WhatsNewRelease` since the last published beta's tag (the gate compares the file at that tag with
  the file now), or
- a merged PR labelled **`release:fix`**: put it on a fix riders will notice, which gets no What's New entry.
  Such a PR must have a "## For the rider" section: the "Release fix note" check fails the PR
  without it, because a PR title never reaches riders (#841).

Otherwise the run ends cleanly: no build, no Release. A manual run can set `force` to publish anyway
(hotfix), but never when there is no commit since the last beta: a published beta is never published
again or replaced. Betas are only ever published from `main`. Only published Releases count as "the
last beta"; leftover drafts of a failed run are removed at the start of the next publish. The notes of a beta list the "For the rider"
lines of every PR merged since the last one.

**Version code.** `versionCode` = commits on `main` + 100, computed from the checked-out commit. A
daily beta is built from the head of `main` at run time, so its tag `v0.M.N` and the code inside the
APK always agree; days with no beta just leave gaps in the numbers. What's New entries keep their
official codes: a rider who skips several betas sees all the entries since the last version in one sheet.

**Runs do not cancel each other.** A push builds in its own concurrency group, so it never takes the
place of a pending daily or manual run; publishing runs and `promote.yml` share one group and queue.

**The bridge build (one time).** Installs from before the channels (`UpdateChannels.ENABLED` false)
follow only the Release marked **latest**. So the **first** daily beta after the channels shipped is
also published as `--latest` (not a pre-release), with a `stable` manifest, which those installs
accept; it is a build with the channels on. Its title ends with `(beta, bridge)`, the durable marker:
the workflow publishes a bridge only while no published pre-release and no published bridge exists.
From the next beta on, betas are pre-releases with a `beta` manifest, and promotable. The
app reads any `v0.M.N` tag as a beta whatever its manifest says, so the bridge build and the older
"latest" betas never pin a new install to Stable. The bridge stays "latest" until the first Stable
is promoted. It cannot be promoted itself (it is not a pre-release).

**Stable after N days.** A beta can become Stable when it has been out **N = 7 days** and no P1 bug
is open (any open issue labelled `P1` and `bug`). N lives in one place, `STABLE_AFTER_DAYS` in
`data/release_notes.py`. Promotion is still `promote.yml` (copy, not rebuild); it runs this check first
and stops unless `ignore_soak` is set. To see which beta is ready now:

```
gh release list --limit 1000 --json tagName,isPrerelease,isDraft,publishedAt > releases.json
gh issue list --state open --label P1 --label bug --json number,title > bugs.json
python data/release_notes.py stable-check releases.json bugs.json "$(date -u +%Y-%m-%dT%H:%M:%SZ)"   # newest eligible beta
```

**A Stable carries every point of the betas it covers.**

- *In the app:* What's New opens with every `WhatsNewRelease` whose code is above the last version
  the rider saw and not above the installed version code, newest first, in one sheet
  (`WhatsNewCatalog.releasesSince`). A Stable is a copied beta, so its version code is that beta's
  code: a rider going from Stable A to Stable B sees every entry in (A, B] and none from later betas.
  `WhatsNewCatalogTest` covers a multi-beta jump.
- *On GitHub:* `promote.yml` writes the Stable's notes as the union of the "For the rider" notes of
  every beta after the previous Stable, up to the promoted one, newest beta first, each note once
  (`promote-notes` in `data/release_notes.py`). A daily beta lists one note per merged PR so this works.

**Finding the newest beta.** The Releases list also holds the many `routing-*` data pre-releases,
published in batches. The app reads it in pages of 30, newest first, until a page has an app
pre-release (at most 5 pages), and skips every non-app tag. A stored "Stable" record that is really a
`v0.M.N` tag (saved by an older app) is dropped at start and never counts as a Stable.

Pruning keeps the newest 30 pre-releases, about a month of daily betas: promote well inside that window.

## Update channels: Stable and Beta (#183)

The app has two update channels, chosen in **About and updates**. A rider on one never sees the
other's versions.

| | Stable | Beta |
|---|---|---|
| Release tag | `vX.Y.Z` (X at least 1) | `v0.M.<build>` (the Release title and APK names show `0.M.P`, P restarting at 0 for every minor) |
| GitHub flag | not a pre-release, marked **latest** | **pre-release** |
| Made by | `promote.yml`, by hand | `release.yml`, the daily beta train |
| The app reads | `/releases/latest/download/rideplan-update.json` | the newest 10 Releases from the GitHub API, the highest `version_code` among the pre-releases (about one call every 12 hours) |
| Notifications | as before, once per version | at most one a day; the banner always shows |
| What's New | full sheet after an update | full sheet after an update (all entries since the last version seen), plus "See changes" in the banner |

The pre-release flag is the source of truth. `rideplan-update.json` carries `channel` and an explicit
`version_code`, because the tag of a Stable Release (`v1.0.0`) does not hold the number the app
compares. The app only installs a higher `version_code` than the installed one
(`UpdateRules.isNewer`): a rider who goes from Beta back to Stable with a newer build installs
nothing and sees "Waiting for the next Stable version". There is never a downgrade.

### Promoting a beta to Stable

A Stable version is a tested beta, **copied, not rebuilt**: the APK bytes, the signature and the
version code stay exactly what was tested.

1. Pick a beta that has been out 7 days with no open P1 bug (see above) and ride it (see
   [field-test.md](field-test.md)).
2. Actions > **Promote** > Run workflow: `beta_tag` = the beta's tag, `version` = the Stable number
   (`gh workflow run promote.yml -f beta_tag=v0.2.340 -f version=1.0.0`; the tag here is only an
   example). `promote.yml` accepts only `X.Y.Z` with **X at least 1**: `v0.M.N` tags are the betas
   (the app, the pruning and the gate all read them as such), so a Stable can never be `0.3.x`.
   The versions shown to riders follow the milestone scheme (0.2, 0.3, ... #872), while Stable
   Release tags start at `v1.0.0`. Which Stable number the first promotion gets, before the
   official v1.0, is an owner decision; there is no `0.x` Stable.
3. The workflow stops if the beta is younger than 7 days or a P1 bug is open (unless `ignore_soak`),
   is missing, is not a pre-release, was promoted before, is not
   newer than the last Stable, or the version already exists. It checks `SHA256SUMS.txt`, the build
   attestation and the signer certificate pinned in `SECURITY.md`, then creates Release `vX.Y.Z`
   with the same files and a manifest with `channel: stable` and the beta's `version_code`. The
   notes list the betas since the last Stable. The Release is marked **latest**; F-Droid builds
   from these `vX.Y.Z` tags.
4. Until the first Stable exists, the Stable channel says "No Stable version yet" and new installs
   follow Beta: promote the first one as soon as a beta is 7 days old.

Pruning (`release.yml`, #182) only ever deletes `v0.M.N` pre-releases (any minor) beyond the newest 30; a Stable
Release is never a candidate. Promote a beta while it is still inside that window.

### Existing and new installs

Installs that already had the app stay on **Beta** and see a one-time notice. A new install follows
Beta until a Stable Release exists, then Stable. F-Droid builds have no channel choice and no check
button: they show "F-Droid keeps RidePlan up to date" with an "Open F-Droid" button.
