# tiptoi-loader-android

An Android app that loads books onto a tiptoi pen over USB. It's a sideloaded APK for personal use.

Ravensburger's official software for loading books onto the pen only runs on Windows and macOS.
This app was written to do the same job from an Android phone instead.

> **Unofficial.** Not affiliated with or endorsed by Ravensburger. tiptoi® is a trademark of
> Ravensburger. The app downloads the same freely available files as Ravensburger's own software,
> from Ravensburger's servers; this repository doesn't contain or redistribute any of them.

You search Ravensburger's book list, tap **Add**, and the app downloads each book and copies it
onto the pen in the background, one at a time. It also shows what's on the pen and updates
outdated books.

- Plan: [docs/HANDOVER.md](docs/HANDOVER.md)
- Investigation results and design: [docs/findings.md](docs/findings.md)

## Using the app

1. Connect the pen to the phone with a USB data cable (OTG adapter if needed) and switch the pen on.
   If the phone has an OTG switch in its settings, turn it on.
2. Unlock the phone. Android only shows a newly connected USB drive once the phone is unlocked.
3. The first time only: tap **Choose the pen**, then **Use this folder** and **Allow**.
4. Search for a book and tap **Add**. You can keep adding books while earlier ones are copied.
5. When the bar at the bottom says **All done**, it's safe to unplug the pen. The **Unplug**
   button tells you whether anything is still being copied.

## Building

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

## Installing on the phone

Signed builds are published as [GitHub releases](../../releases): every commit to `main` as a
`build-N` pre-release, and tagged versions as `vX.Y.Z`. Each one installs as an update of the last.

**With [Obtainium](https://github.com/ImranR98/Obtainium)** (recommended): add this repository's
URL as a new app and turn on *Include prereleases* to get every `main` build. Obtainium checks for
new releases and, once it has installed the app, can update it in the background on Android 12+.
No GitHub token is needed.

**By hand:** download the APK from the releases page on the phone and open it.
