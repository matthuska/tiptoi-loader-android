# Handover: Android app to load tiptoi books onto the pen

## Goal

Build a small Android app (sideloaded APK for personal use, not for the Play Store) that loads tiptoi books onto the pen. Ravensburger's official desktop client is Windows/Mac only, and I only have Linux at home. Transfer is one way, phone → pen. This is not a sync tool. Don't use the name of Ravensburger's official client anywhere in the app, the package name or the docs. The app should:

1. Search Ravensburger's catalogue of tiptoi products by title.
2. Download a product's `.gme` audio file.
3. Copy it onto a tiptoi pen connected to the phone over USB OTG.
4. Show what's on the pen and update outdated files.

The phone is a Xiaomi 13. The pen connects with a USB-C to Mini-USB data cable. I mostly write Python, so keep the Kotlin idiomatic but simple, and comment anything Android-specific that isn't obvious.

## Background (verify before relying on it)

- **The pen is a plain USB mass-storage device.** It mounts as a FAT drive. Books are single `.gme` files, and as far as we know they sit next to each other at the top level of the drive. On Linux, people just copy the file over and it works. Android's own Files app can do the same over OTG.
- **Catalogue source.** The open-source Python library `tt-wizard-core` (github.com/BumblebeeMan/tt_wizard_core, GPLv3) downloads its list of products from:
  `https://cdn.ravensburger.de/db/tiptoi.csv`
  According to its source, the CSV:
  - is ISO-8859-1 encoded and comma separated, with no quoting handled
  - has columns `0 = product id (int)`, `1 = version (int)`, `2 = download URL`, `3 = title`
  - only has a `.gme` file where column 2 contains `.gme`
  - is requested with a browser-like `User-Agent` header
  Check all of this against the live file. Titles may contain commas, so look at what the extra columns really are.
- **GME format.** It's documented by the tttool project: github.com/entropia/tip-toi-reveng, its wiki and `GME-Format.md`. The 512-byte header holds the product ID at offset `0x14`. The header also seems to contain an 8-digit ASCII date or timestamp, which `tt-wizard-core` has an unused helper to look for. That might be the "version".
- **Licensing.** `tt-wizard-core` is GPLv3. Don't copy its code. Reimplement the CSV handling yourself. It's trivial, and that keeps the licence of this repo up to me.

## Phase 0: Investigate (do this first, report back)

You're running in a headless Linux container. Work from the command line only. It has very little RAM, so keep Gradle lean: no daemon, and a modest `org.gradle.jvmargs`.

1. Fetch the CSV and save a copy as a test fixture. Report the number of rows, a few sample rows, and anything odd: extra columns, duplicate titles, non-`.gme` entries, the language or region of entries.
2. Download one or two `.gme` files and inspect them with `pip install tiptoi-tools` (`tiptoi-tools file.gme info`) or `tttool info`. Work out:
   - where the product ID and any date or version live in the header
   - whether the CSV's `version` column can be matched against something inside the file. That decides how update detection works.
3. Find out whether the pen cares about filenames, or only about the product ID inside the file. Check the tttool docs and wiki first. I can also connect the pen to a Linux machine and show you its file listing.
4. Write up the findings in `docs/findings.md` and propose a design before building the app.

Python scripts are fine for this phase. Keep them in `tools/`.

## Phase 1: The app (MVP)

**Stack:** Kotlin, Jetpack Compose, a single activity. JDK 17, a recent Android Gradle Plugin, minSdk 26 or so. Builds run headless with the Android command-line SDK tools and the Gradle wrapper. No Android Studio and no emulator.

**USB storage access:**

- First choice: the Storage Access Framework. The user picks the pen's root with `ACTION_OPEN_DOCUMENT_TREE`. Keep that grant with `takePersistableUriPermission` and use `DocumentFile` / `DocumentsContract` to list and write files.
- Fallback: if Android won't mount the pen (for example because of an unsupported FAT variant), use `libaums` (Apache-2.0) to talk to the device directly over USB host mode. Only add this if Phase 0 or real testing shows we need it.

**Screens / features:**

1. **Catalogue:** fetch the CSV, cache it locally with a timestamp, and refresh it manually with pull-to-refresh. Let the user search by title, case- and accent-insensitive.
2. **Product detail:** show the title, ID and size if known. A download-to-pen button.
3. **Pen view:** list the `.gme` files on the pen, matched to catalogue entries by product ID read from the header (falling back to filename), and show free space. Flag files that look outdated and offer an "Update all" button.
4. **Writing safely:** download to app storage first, check the size, then write to the pen as a temporary name and rename it into place. Never delete or overwrite anything on the pen without confirming first. Check free space before writing.

**Testing:** JVM unit tests for the CSV parser (using the fixture from Phase 0), the GME header parsing and the update-detection logic. The USB and storage parts get tested manually on the phone.

**Delivery:** a debug APK built in the container. Also document how to install it, either `adb install` over Wi-Fi debugging or simply downloading the APK onto the phone.

## Gotchas

- Xiaomi/HyperOS has an OTG setting that may need switching on and can turn itself off after a period without use. Show a hint in the app if no USB storage is found.
- Titles from the CSV become filenames. Strip characters that FAT doesn't allow and keep names reasonably short.
- The pen's storage is limited. Show free space prominently.
- Newer pens, the ones with a docking station, may behave differently. Treat the classic USB-mounted pen as the target and handle unknown layouts gracefully.
- Ravensburger's CDN could change or block requests. Show clear errors, and make the catalogue URL a single constant.

## Out of scope (for now)

- Creating custom GME files (tttool / ttmp32gme already do this)
- The Play Store, iOS, accounts, analytics
- Wireless loading or docking-station support

## How to work with me

- Start with Phase 0 and stop for my review before starting Phase 1.
- Make small, descriptive commits. Keep a short `README.md` with build and install steps.
- Ask before adding dependencies beyond AndroidX/Compose, OkHttp (or Ktor) and, if needed, libaums.
