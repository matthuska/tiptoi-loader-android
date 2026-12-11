# Working on tiptoi-loader-android

An unofficial Android app (Kotlin, Jetpack Compose, Material 3 Expressive) that loads tiptoi books
onto the pen over USB. See `README.md`, `docs/findings.md` for the design and `docs/next-steps.md`
for the plan.

## Building and checking

- Use pixi for all tools; install nothing system-wide. `pixi run sdk` installs the Android SDK into
  `.android-sdk/`.
- Before every commit: `pixi run ./gradlew testDebugUnitTest lintDebug assembleDebug`. Lint should
  only report `OldTargetApi`.
- The build is tuned for 2 GB of RAM (`gradle.properties`); keep `GRADLE_OPTS` in `pixi.toml`
  identical to `org.gradle.jvmargs`.

## Pull requests

- Work on a branch and open a pull request; never push to `main` directly.
- **UI changes: put a screenshot in the pull request.** If that isn't possible for a change, say so
  in the description.
- Every merge to `main` publishes a signed `build-N` pre-release (`.github/workflows/build.yml`),
  which phones pick up through Obtainium. Signing: `docs/signing.md`.

## Rules

- Don't name Ravensburger's official desktop software anywhere in the app, the package name or the
  docs. Describe it instead.
- Don't copy code from `tt-wizard-core` (GPLv3).
- Don't commit Ravensburger's files (catalogue copies, `.gme` files, covers). Tests use the small
  excerpt in `tools/fixtures/`.
- New dependencies beyond AndroidX/Compose, OkHttp and Google's code scanner need the owner's OK.
- The repo is public: keep personal details out of code, docs and commit messages.
