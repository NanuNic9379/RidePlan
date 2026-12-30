# Maintainers and contributors

Short, current instructions. When a command or policy changes, the workflow files and the repository
settings win over this page. Existing authorities: [CONTRIBUTING.md](https://github.com/NanuNic9379/RidePlan/blob/main/CONTRIBUTING.md),
[maintainer guide](../MAINTAINING.md), [RELEASES.md](../RELEASES.md), [field test](../field-test.md).

## Rules of the road

- Every change starts from an issue, then a branch and a pull request, from the point of view of the
  person riding.
- No library that collects data or needs an account. Dependencies must allow distribution under the PolyForm Noncommercial License 1.0.0 and under commercial licenses (permissive licenses yes, GPL/AGPL no; see [CONTRIBUTING.md](https://github.com/NanuNic9379/RidePlan/blob/main/CONTRIBUTING.md)).
- Code, comments and docs in English; app texts in all five languages.
- Owner approval is required (CODEOWNERS). Do not bypass required checks.

## Local setup

You need JDK 21 and the Android SDK (platform 37). On macOS with Xcode you can also build the iPhone
simulator app.

```
./gradlew :androidApp:assembleGithubDebug   # APK in androidApp/build/outputs/apk/github/debug
./gradlew :androidApp:assembleFdroidDebug   # fdroid flavor (no updater, no Google services)
./gradlew :shared:compileAndroidMain -q     # fast compile of the shared code
./gradlew :shared:testAndroidHostTest       # unit tests of the shared code
python3 -m unittest discover -s data        # road data scripts
python3 data/valhalla_version.py --check    # engine and data versions agree
```

Full check before a pull request: `./gradlew :shared:allTests :androidApp:assembleDebug`. CI runs the same
build plus a release build and an emulator launch test.

## Build variants

| Variant | Use |
|---|---|
| `githubDebug` | Daily development. The updater is off in debug builds. |
| `githubRelease` | What the Releases ship. Signed with the release key only when the key is supplied; otherwise with the debug key, which cannot update a Release install. |
| `fdroidDebug`, `fdroidRelease` | No updater, no install permission. Permission lists in `androidApp/permissions/`. |
| iOS simulator | `./gradlew :shared:iosSimulatorArm64Test`, then `xcodebuild` in `iosApp/` with `CODE_SIGNING_ALLOWED=NO`. macOS only. |

## Tests

- `:shared:testAndroidHostTest` covers the domain code. It also checks that every language has every
  string key with the same placeholders. Add new strings to all five `strings.xml` files, without
  escaping apostrophes.
- The lean analysis is also checked on recorded rides kept as fixtures: see the
  [lean validation bench](lean-validation.md).
- `data/` has Python unit tests, including a check that every shipped library is listed in the app's
  licences screen (`data/test_licences.py`).
- Behavior in the real app is checked on an emulator or phone: record steps and results in the pull request.

## Emulator and simulator

- Use a separate emulator profile or a test phone, never the phone that holds your personal rides, or
  back up its profile first. Installing a debug build over a Release build fails on signature, which is
  expected.
- CI starts an API 35 x86_64 emulator, installs the debug APK, pushes a minimal profile and opens a ride
  link to check that the app launches without a crash. The same recipe works locally with `adb`.
- Real-phone field tests follow [field-test.md](../field-test.md).

## Releases

1. Merge to `main`. If the change affects the app, `release.yml` builds signed APKs for each ABI and
   keeps them as an Actions artifact (an internal build, no Release). Once a day the same workflow
   publishes the beta Release `v0.M.B` (a pre-release) with `rideplan-update.json`, but only if a
   What's New entry or a merged PR labelled `release:fix` landed since the last beta. The build number
   B is commits on `main` + 100 and the tag keeps it; the title, the APK names and the version riders
   see show the 0.M.P version, with P = B - `rideplan.versionPatchBase` (#872). Documentation, `data/`
   and `routing-*` workflow changes do not trigger a build. A beta that has been out 7 days with no
   open P1 bug becomes the Stable version `vX.Y.Z` with the **Promote** workflow (a copy, not a
   rebuild); see [RELEASES.md](../RELEASES.md#release-cadence-891).
2. If the release brings a change riders notice (a new feature, a visible redesign, changed
   behaviour), add its highlights to What's New; fixes get no entry. One entry
   in `WhatsNewHighlights` (`shared/.../personal/WhatsNewHighlights.kt`) keyed by the release code
   `N`, with its `whats_new_<N>_*` strings in all five languages. What's New opens after an
   update only when it brings at least one entry newer than the last release seen (never on a fresh
   install, which gets the tour offer): it lists those highlights, newest first. An update without
   entries opens nothing and just records the new version.
   The dialog links to all changes on GitHub Releases and can offer the guided tour. It opens on
   both channels (#891): with no Stable yet everyone is on Beta. Beta riders also get "See changes"
   in the update banner.
3. Planned releases (v0.2 ... v1.4) are GitHub milestones: [RELEASES.md](../RELEASES.md).
4. Before calling a build stable follow the checklist in [MAINTAINING.md](../MAINTAINING.md#before-calling-a-build-stable).
5. If the signing secret is missing the workflow warns and publishes nothing.

## Data jobs

Italy: `gh workflow run routing-data.yml`. Other areas: `gh workflow run routing-areas.yml -f areas=alps`
(ids, or `europe`, a batch `west`/`central`/`north`/`southeast`, `new`). Both also run monthly. How to add an area, read a failed run and re-enable a schedule disabled after 60
days of inactivity: [MAINTAINING.md](../MAINTAINING.md#build-and-publish-road-data) and
[WORLDWIDE-COVERAGE.md](../WORLDWIDE-COVERAGE.md).

## Dependency verification

Gradle checks every downloaded file against `gradle/verification-metadata.xml` (sha256). After a
dependency change, run **Refresh dependency verification** (`gh workflow run dependency-verification.yml --ref <branch>`)
and commit its `verification-metadata` artifact as `gradle/verification-metadata.xml`.

- The Linux job writes the Android and common checksums; the macOS job then adds the ones only the
  iPhone build downloads: the macOS Kotlin/Native bundle and the iosArm64 resource archives resolved
  by the Xcode build phase. If macOS runners are queued for long, the Linux job's
  `verification-metadata-linux` artifact is enough for Android-only changes.
- A refresh only records what its host downloads, so every job runs
  `scripts/merge_verification_metadata.py` against the committed file: entries the host could not
  compute (Windows, macOS, iosArm64) are put back, never dropped. Run it the same way after a local
  refresh: `python3 scripts/merge_verification_metadata.py <committed copy> gradle/verification-metadata.xml`.
- Check the diff: only the artifacts of the dependency you changed should appear. Stale entries from
  old versions stay until removed by hand.

## Secrets

Only GitHub Actions secrets, never in the repository: `RIDEPLAN_KEYSTORE_B64`, `RIDEPLAN_KEYSTORE_PASSWORD`,
`RIDEPLAN_KEY_ALIAS`, `RIDEPLAN_KEY_PASSWORD`. The decoded key is a temporary runner file removed after the
build. Custody, rotation and what to do after a leak:
[MAINTAINING.md](https://github.com/NanuNic9379/RidePlan/blob/main/docs/MAINTAINING.md#signing-key-custody-rotation-leaks).
Never paste a key, password or Nostr private key (`nsec...`) in an issue or chat. Social account
tokens are handled outside the repository ([social-media.md](../community/social-media.md)).

## Troubleshooting

| Symptom | Check |
|---|---|
| Gradle: "Dependency verification failed" | A dependency changed. Run **Refresh dependency verification** on the branch, commit the artifact as `gradle/verification-metadata.xml` ([CONTRIBUTING.md](https://github.com/NanuNic9379/RidePlan/blob/main/CONTRIBUTING.md#updating-dependencies)). |
| `StringsTest` fails | A language lacks a key, a placeholder differs, or an apostrophe was escaped. |
| Permissions check fails | The manifest changed; update `androidApp/permissions/*.txt` on purpose, with a reason in the PR. |
| APK size budget fails | `scripts/report_apk_size.py` prints sizes against budgets. |
| App does not offer an update | Debug build, update checks off, the wrong channel (Stable has nothing until a beta is promoted, and never downgrades a newer Beta), or the Release APK is not signed with the same key. |
| Data run failed | [Diagnose a failed data run](../MAINTAINING.md#diagnose-a-failed-data-run). |
| Handbook check fails | Read the message: it names the file and the missing link or diagram. |

## Updating the handbook

The handbook and the landing page are in `docs/`, published by GitHub Pages at
<https://nanunic9379.github.io/RidePlan/>. The `pages.yml` workflow builds and deploys them on every
push that changes `docs/` and after a release, and adds the newest published app release (betas
included) and the What's New texts to the landing page. Its header asks for Settings, Pages, Source = "GitHub Actions".
Jekyll uses the layout in `docs/_layouts/` and the style in `docs/assets/handbook.css`.

- **Edit a page:** change the Markdown, open a pull request. Link other pages with relative `.md` links
  inside `docs/` (they work on GitHub and on the site) and with full `https://github.com/NanuNic9379/RidePlan/blob/main/...`
  URLs for files outside `docs/`.
- **Add a page:** create it under `docs/` with a single `# Title` first line, add it to `docs/_data/nav.yml`
  if it is a main topic and to [the index](index.md).
- **Change the landing page:** the site root (`/` and `/it/`) is the landing page, not the handbook.
  Each of the eight feature areas has its own page (`docs/features/`, `docs/it/funzioni/`), which holds
  only front matter. The texts and pictures of those pages are in `docs/_data/features.yml`, the other
  texts in `docs/_data/landing.yml` (both languages, every claim must be true on `main`), the pages in
  `docs/_layouts/landing.html` and `feature.html`, and the style in `docs/assets/landing.css`. Pictures
  in `docs/screenshots/pages/` are cropped, scaled copies of the app's golden screenshots. Quote any
  text that contains `: ` in those files, or Jekyll fails to build.
- **Change a diagram:** edit the `.mmd` file in `docs/diagrams/`, then render:

  ```
  python3 scripts/render_diagrams.py            # needs Node.js and Chrome (set PUPPETEER_EXECUTABLE_PATH if needed)
  ```

  Commit the source and the SVG together. Each SVG starts with the hash of its source; the check fails if
  they differ. Update a diagram whenever the code it describes changes (a flow, a module, a persisted field).
- **Check before the pull request:** `python3 scripts/check_docs.py`. It verifies that relative links
  and images exist, that every diagram source has a current SVG and that every SVG is used by a page. The
  `docs.yml` workflow runs it on every change to `docs/`.
- **Keep it honest:** check statements against the code and workflows, mark planned work as planned, and
  link the authoritative document instead of copying it.
- **Italian pages** live in `docs/it/` and get `lang: it` from `_config.yml`, which switches the
  header, navigation and footer (texts in `docs/_data/ui.yml`, menus in `docs/_data/nav.yml`). Each page
  that exists in both languages is listed in `docs/_data/translations.yml`, so the language switch in the
  header leads to its counterpart; other pages lead to the home page of the other language. When you
  change an English page that has an Italian counterpart, update both in the same pull request. Use the
  words of the app's Italian strings (`shared/src/commonMain/composeResources/values-it/strings.xml`).
- **Site search** is a small script reading `search.json`, generated from the pages at build time; each search page shows only the pages in its own language.
- **Pages settings** belong to the repository owner: Settings, Pages, Source.
