# Release plan

Every merge to `main` still publishes a beta APK (`v0.1.N`). On top of that, the work is grouped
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
