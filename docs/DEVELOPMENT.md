# Development

## Documents

- [HANDOVER.md](HANDOVER.md): the original brief.
- [findings.md](findings.md): investigation results and the app's design.
- [next-steps.md](next-steps.md): the plan.
- [signing.md](signing.md): how release builds are signed.

## Building and checking

Everything the build needs is installed inside the project folder; nothing goes system-wide.
You need [pixi](https://pixi.sh).

```
pixi run build    # installs the JDK (pixi) and Android SDK (into .android-sdk/), then builds
pixi run test     # unit tests
```

The APK ends up in `app/build/outputs/apk/debug/app-debug.apk`.

The build is tuned for a machine with 2 GB of RAM: no Gradle daemon, one worker and one JVM
(see `gradle.properties`). The first build downloads Gradle and the dependencies and takes a
while; later builds are faster.

Before committing, run the same checks as CI:

```
pixi run ./gradlew testDebugUnitTest lintDebug assembleDebug
```

Lint should only report `OldTargetApi` (deliberate for now). The Lint report is in
`app/build/reports/lint-results-debug.html`.

The build reads the Android SDK from `.android-sdk/` (`ANDROID_HOME` and `ANDROID_SDK_ROOT`, set
in `pixi.toml`). Keep `GRADLE_OPTS` in `pixi.toml` identical to `org.gradle.jvmargs` in
`gradle.properties`; otherwise Gradle forks a second JVM and runs out of memory on small machines.

## Pull requests and releases

- Work on a branch and open a pull request; changes to the UI include a screenshot.
- `.github/workflows/build.yml` runs the unit tests and Lint on every pull request.
- Every merge to `main` builds a signed APK and publishes it as a `build-N` pre-release. A `v*`
  tag publishes a release (a pre-release if the tag contains a `-`).
- `versionCode` is the workflow run number plus 100, so every build installs as an update.
- Signing uses the `KEYSTORE_BASE64` and `KEYSTORE_PASSWORD` repository secrets; see
  [signing.md](signing.md). Local release builds without them are signed with the debug key.

## Icons

Icons are Material Symbols (rounded), fetched by `tools/fetch_icons.sh`. To add one, add its name
to the list in the script and run it from the repository root.

## Investigation and data tools

Python scripts, standard library only. Run them from `tools/`, e.g. with
`pixi run python tiptoi_catalogue.py`:

```
python3 tiptoi_catalogue.py --save cache/tiptoi.csv  # fetch the live catalogue (cache/ is git-ignored)
python3 gme_header.py some.gme                       # print product id and date of GME files
python3 check_catalogue_headers.py cache/tiptoi.csv > report.tsv  # compare every catalogue entry with its file header
python3 dnb_tiptoi.py > fixtures/dnb_tiptoi.tsv      # tiptoi products from the German National Library
python3 match_catalogue.py cache/tiptoi.csv fixtures/dnb_tiptoi.tsv > fixtures/id_article.tsv
python3 build_articles.py                            # run from the repo root: writes app/src/main/assets/articles.tsv
```

`tools/fixtures/` holds a 37-row excerpt of the catalogue (2026-12-09) for the unit tests, the
header report, the German National Library's records, the draft product id → article number
table and the manual review of it. The full catalogue isn't kept in the repo; fetch it as above.
