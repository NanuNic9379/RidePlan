# Contributing to RidePlan

- Every change starts from an issue, then a branch and a pull request.
- Write from the point of view of the person riding the bike: what changes for them on the road.
- No libraries that collect data or require accounts with external services.
- Dependencies must allow RidePlan to be distributed under the PolyForm Noncommercial License 1.0.0
  and, on request, under a commercial license: permissive licenses (Apache-2.0, MIT, BSD, ISC) are fine,
  GPL/AGPL code is not. Ask in the issue if unsure.
- Write code, code comments and docs in English. The app's own texts come in every language listed in
  [Translations](#translations).

## License of contributions

RidePlan is source available, free for personal and non-commercial use, under the
[PolyForm Noncommercial License 1.0.0](LICENSE). The owner also sells commercial licenses
([COMMERCIAL.md](COMMERCIAL.md)). By sending a contribution (code, text, translations, images or
anything else) you confirm that:

1. You wrote it, or you have the right to submit it.
2. It is licensed to everyone under the PolyForm Noncommercial License 1.0.0, like the rest of the
   project.
3. You also grant Nicola Nanula, the project owner, a perpetual, worldwide, non-exclusive,
   royalty-free and irrevocable license to use, change and relicense your contribution under any
   other terms, including commercial licenses. You keep the copyright in your work.

If you do not agree, please do not send the contribution; opening an issue is always welcome.

## Translations

The app is designed for several languages. The base language is English; today there are also Italian, German, French and Spanish.

- Texts live in `shared/src/commonMain/composeResources/values/strings.xml` (English) and in one `values-xx` folder per language (ISO 639-1 code, e.g. `values-pt`, or with the region, e.g. `values-pt-rBR`). They are shared between Android and iOS.
- No hand-written sentences in the code: only `stringResource(Res.string.key)`. Errors from the shared code are codes (`ImportError`, `UpdateError`) and the UI picks the text.
- **Adding a language:** copy `values/strings.xml` to `values-xx/strings.xml`, translate the texts keeping the key names and placeholders (`%1$s`, `%1$d`) unchanged, and add `xx` to `androidApp/src/main/res/xml/locales_config.xml`. For plurals use the language's categories (`one`, `few`, `many`, `other`).
- Typographic apostrophe (’) instead of `'`, the language's quotation marks (“ ”, « », „ “) instead of `"`.
- `./gradlew :shared:testAndroidHostTest` checks that every language has all the keys and the same placeholders.

## Updating dependencies

Gradle checks every downloaded library against `gradle/verification-metadata.xml` (sha256), so a swapped or tampered artifact fails the build (#121). After adding or updating a dependency (including a Dependabot PR), the build fails with "Dependency verification failed" until the file is refreshed:

1. Push the branch, then run the **Refresh dependency verification** workflow on it (Actions tab, Run workflow, pick the branch).
2. Download the `verification-metadata` artifact and commit it as `gradle/verification-metadata.xml`.

The file is generated on clean Linux and macOS runners, not on a personal PC, and checksums only another platform needs (Windows, macOS, iosArm64) are kept ([maintainers handbook](docs/handbook/maintainers.md#dependency-verification)). Check the diff: only the artifacts of the dependency you changed should appear.
