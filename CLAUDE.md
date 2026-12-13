# Working on tiptoi-loader-android

An unofficial Android app (Kotlin, Jetpack Compose, Material 3 Expressive) that loads tiptoi books
onto the pen over USB. Developer documentation: `docs/DEVELOPMENT.md`.

## Building and checking

Follow [docs/DEVELOPMENT.md](docs/DEVELOPMENT.md). In short: use pixi for all tools and install
nothing system-wide, and run `pixi run ./gradlew testDebugUnitTest lintDebug assembleDebug` before
every commit.

## Pull requests

- Work on a branch and open a pull request; never push to `main` directly.
- **UI changes: put a screenshot in the pull request.** Record them with
  `pixi run ./gradlew recordRoborazziDebug --tests '*ScreenshotTest*'` (see `docs/DEVELOPMENT.md`),
  commit the images and link them in the description. If that isn't possible, say so.
- Every merge to `main` publishes a signed `build-N` pre-release (`.github/workflows/build.yml`),
  which phones pick up through Obtainium. Signing: `docs/signing.md`.

## Rules

- Don't name Ravensburger's official desktop software anywhere in the app, the package name or the
  docs. Describe it instead.
- Don't copy code from `tt-wizard-core` (GPLv3).
- Don't commit Ravensburger's files (catalogue copies, `.gme` files, covers). Tests use the small
  excerpt in `tools/fixtures/`.
- New dependencies beyond AndroidX/Compose, OkHttp, Google's code scanner and the test-only
  Robolectric and Roborazzi need the owner's OK.
- The repo is public: keep personal details out of code, docs and commit messages.
