# Contributing to RidePlan

- Every change starts from an issue, then a branch and a pull request.
- Write from the point of view of the person riding the bike: what changes for them on the road.
- No libraries that collect data or require accounts with external services.
- Dependencies must be compatible with GPL-3.0.
- Code, comments and documentation in English; app texts in the languages listed under [Translations](#translations).

By contributing you agree that your code is distributed under the GPL-3.0 license and the
additional store permission described in [LICENSE-STORE.md](LICENSE-STORE.md).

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
