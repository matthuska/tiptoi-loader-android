# Phase 0 findings

Investigated on 2026-12-09. Scripts are in `tools/`, data in `tools/fixtures/`.

## TL;DR

- The catalogue CSV is **not** the plain 4-column file the handover describes. It has a
  3-line preamble (a firmware record plus two header rows) and a trailer line. The 4th
  column is a **file name**, not a display title. There are no human-readable titles.
- Every one of the 321 `.gme` files has the catalogue's product ID at header offset `0x14`.
  The 8-digit date in the header equals the catalogue's `version` column for **320 of 321**
  files. Update detection can compare the header date with the catalogue version.
- **Product IDs are not unique.** Four IDs are shared by several different books (ID 68 is
  used by 12 "Wissen Quizzen" sets). Matching pen files to catalogue entries by ID alone is
  ambiguous, so the app needs ID + file name.
- The pen picks a book by the product ID in the header (tttool docs). Nothing documents
  whether file names matter, so the plan is to keep the catalogue's file name exactly.
- **Checked on a real pen:** books sit at the top level and are named exactly
  `<catalogue fileName>.gme`. Their sizes match the CDN, and the pen holds a set of system
  files that must be left alone (section 4).
- The CDN supports HTTP range requests and returns `Content-Length`, so the app can show
  sizes and check free space before downloading.

## 1. Catalogue CSV

Source: `https://cdn.ravensburger.de/db/tiptoi.csv`, fetched with a browser-like
User-Agent. HTTP 200, `text/csv`, 36,017 bytes. Saved as `tools/fixtures/tiptoi.csv`.

Format:

- ISO-8859-1 (confirmed: contains `ß` and `ö` as single bytes `0xDF` and `0xF6`, not valid UTF-8),
  LF line endings, no BOM, no quoting.
- Every one of the 326 lines has exactly 3 commas. No file name contains a comma, so the
  "titles with commas" worry doesn't apply to the current file. The parser should still
  reject lines with the wrong column count instead of guessing.

```
CSV file version,Firmware version,Firmware checksum,Firmware download address
26092403,6GE027,1872396468,https://cdn.ravensburger.de/db/Firmware-Files/de/27/REV12/Update6E.upd
Items._id,Items._version,Items._url,Items._fileName
0,v201022.1,https://cdn.ravensburger.de/db/Firmware-Files/de/v201022.1/REV-WLAN-MODUL/OTAUpdate.bin,
150,20190529,https://cdn.ravensburger.de/db/applications/CREATE_Kreative_Bildergeschichten.gme,CREATE_Kreative_Bildergeschichten
...
183,20200716,https://cdn.ravensburger.de/db/applications/Abenteuer_Supermarkt.gme,Abenteuer_Supermarkt
"",,,Ravensburger
```

Contents:

| | |
|---|---|
| Item rows | 322 (plus the trailer line) |
| `.gme` books | 321 |
| Non-`.gme` | 1: product ID 0, a WLAN-module firmware image (`OTAUpdate.bin`), version `v201022.1` |
| Version column | always `YYYYMMDD` for books (range 2010–2026) |
| Product IDs | 1–344, plus 970 and 14999 |
| Duplicate file names | none |
| Duplicate IDs | 68 (×12, "WissenQuizzen…"), 53 (×9, "Spielfiguren…"), 91 (×3, "Spielwelt Polizei…"), 92 (×2, "Spielwelt Feuerwehr…") |
| File names | the URL's last path segment, URL-decoded, minus `.gme`, in all 321 cases. 110 contain spaces, 8 contain `ß`/`ö`. |
| Variants | 37 file names end in `_RL` ("relaunch" editions, presumably), e.g. `Mein_großer_Adventskalender_RL` next to `Mein großer Adventskalender` |
| Language/region | German only. The firmware URLs contain `/de/`, so there are probably other catalogues for other countries. |

Odd entries worth knowing about:

- `WissenManage` (ID 14999) is only 18 KB. It's presumably a helper for the Wissen Quizzen
  sets that share ID 68 (see open questions).
- Some entries aren't books: `Puzzlekarte`, `Liedertafel`, `Weihnachtsbriefmarke2024`, `REWE Weihnachtssticker`.

**Consequence for the UI:** there are no proper titles, so the app should display a
prettified file name: replace `_` with space, drop the `_RL` suffix and show it as a badge,
and split CamelCase if it's cheap. Search goes against that, case- and accent-insensitive.

## 2. GME headers

Downloaded `WissenQuizzen1`, `WissenQuizzenPferde` (both ID 68) and `Quiz_Weltraum`
(ID 294), and inspected them with `tiptoi-tools info` and `tools/gme_header.py`.

Layout (matches tttool's `GME-Format.md`):

| Offset | Type | Meaning | Example |
|---|---|---|---|
| `0x08` | u32 LE | magic `0x0000238B`; the pen rejects other values | |
| `0x14` | u32 LE | product ID | `0x126` = 294 |
| `0x20` | u8 | length n of the comment | 49 |
| `0x21` | n bytes | comment | `CHOMPTECH DATA FORMAT CopyRight 2009 Ver2.10.0901` |
| `0x21+n` | 8 ASCII digits | date | `20241203` |
| after that | optional | language string; if present it must match the pen's language | none in the three samples |

**Full-catalogue check.** `tools/check_catalogue_headers.py` fetched the first 512 bytes
of all 321 files (range requests, one every 0.2 s). Result in `tools/fixtures/header_report.tsv`:

- product ID matches the CSV: **321 / 321**
- header date equals the CSV version: **320 / 321**. The one exception is
  `Englisch-Detektive` (ID 6): CSV `20100408`, header `20100507`. The file is newer than the
  catalogue says, which is harmless for "is the pen's copy older than the catalogue's?"
- no errors; every file served `Content-Range` with the full size

Sizes: 18 KB to 184 MB, average 30 MB, **9.8 GB for the whole catalogue**.

The CDN's `Last-Modified` header does *not* track the version (`WissenQuizzenPferde` is
version 20190920 but last-modified 2020-12-30), so don't use it.

## 3. Does the pen care about file names?

From tttool's documentation:

- The pen "looks through all GME files loaded on it and finds the GME file with the matching
  product ID" when the book's start symbol is tapped
  ([konzepte](https://tttool.readthedocs.io/de/latest/konzepte.html)). The header's product ID
  is "compared against the tapped OID code when mounting the file"
  ([GME-Format.md](https://github.com/entropia/tip-toi-reveng/blob/master/GME-Format.md)).
- Nothing in the tttool docs or wiki covers file names, subfolders, or what happens when two
  files share a product ID.

So the ID is what matters to the pen, as far as anyone has documented. The file name
presumably doesn't, but the shared IDs make me want to see a real pen before relying on that.

## 4. A real pen (listing from 2026-12-09)

The pen mounts on Linux as a normal drive (label `tiptoi`). Its top level holds
25 `.gme` files (1.0 GB) and a set of system files. A full `find` confirms there are no
`.gme` files in subfolders.

**Books.** All 25 `.gme` files sit at the top level.

- 24 have a file name that is **exactly** the catalogue's `fileName` + `.gme`, spaces
  included (`WWW Flughafen.gme`, `Erste Zahlen.gme`). This confirms the naming scheme the
  official client uses, and the app should copy it.
- For all 24 the **size on the pen equals the CDN's current `Content-Length`**, so they are
  current.
- `WN.gme` (63.5 MB, dated 2018) is **not in the catalogue**. It's probably a book that has
  since been withdrawn, or something from another source. The app must show such files as
  "not in catalogue" and leave them alone.
- No book with a shared product ID is on the pen, so the shared-ID question stays open (see below).
- File modification times are copy times (e.g. `Die_Eiskoenigin_Buch.gme`, version 2020,
  is dated 2026-08-31). Don't use them for anything.

**Everything else is not ours. Never touch, rename or delete it:**

| Entry | Notes |
|---|---|
| `.tiptoi.log` | 64 bytes, read-only, dated 1980 (written by the pen) |
| `Prodtest.txt` | 381 bytes, dated 1980 (factory test file) |
| `system/download.log`, `system/LanguageInfo5E.txt` | pen/client state. The log might be how the official client tracks what it has copied. `LanguageInfo` presumably holds the pen's language (GME files can carry a language string that must match) |
| `TestFile/Test1.bin` … `Test6.bin`, `TestTone/Test1KHz.wav` | factory test files |
| `System Volume Information/` | created by Windows |
| `LOST.DIR/` | created by Android when the pen is mounted on the phone |
| `autorun.inf`, `install.exe`, `tiptoi.ico`, a macOS `.webloc` link to the official client | shipped on the pen for the official desktop client |

**Consequences for the design:**

- In the Pen view, list only top-level `*.gme` files. Ignore everything else and don't descend
  into folders.
- Write new books to the top level as `<catalogue fileName>.gme`.
- Matching as described in the design below (header ID first, file name only to pick between
  books that share an ID) works for every file on this pen.
- Temporary files must not end in `.gme`, so a half-written file is never seen as a book.
  Use `<name>.gme.part`.

**Space.** `df -h`: 3.4 GB in total, 967 MB used, 2.4 GB free. That's roughly 80 more books of
average size, and the largest book in the catalogue (184 MB) fits easily. The app still has to
check, but space won't be tight in practice.

**Device layout.** The filesystem is on `/dev/sdb` itself, not on `/dev/sdb1`, so the pen is
a "superfloppy" with **no partition table**. Android's storage service doesn't handle every
unpartitioned disk, so this is the most likely reason SAF could fail to see the pen and
`libaums` would be needed. It's cheap to test before writing any code: plug the pen into the
phone over OTG and see whether the Files app shows it.

**On the Xiaomi 13 (2026-12-10). It works.** The first attempt showed nothing in Files.
An `adb logcat` capture on the second attempt showed the whole chain succeeding, and the pen
then appeared in the Files app:

```
usb 1-1: New USB device found, idVendor=04d6, idProduct=e101   Product: usbdisk  Manufacturer: anyka
usb-storage 1-1:1.0: USB Mass Storage device detected
vold: Found disk at ... but delaying scan due to secure keyguard
vold: disk:8,96 has unknown partition table; trying entire device
vold: LABEL="tiptoi" UUID="1234-5678" TYPE="vfat"
vold: Filesystem check completed OK
FAT-fs (sdg): Volume was not properly unmounted. Some data may be corrupt. Please run fsck.
StorageManagerService: Mounted volume ... fsType=vfat fsLabel=tiptoi path=/mnt/media_rw/1234-5678
```

- **Android waits for the phone to be unlocked** before it scans a new USB disk ("delaying scan
  due to secure keyguard"). That most likely explains the first, empty attempt. The app's
  "no pen found" hint must say: unlock the phone, check the OTG switch, and wait a few seconds.
- **The missing partition table is not a problem.** vold falls back to the whole device.
  (`sgdisk` misreads the FAT boot sector as an MBR with nonsense partition types, and vold rejects
  them.)
- **The pen's controller is an Anyka chip** (USB `04d6:e101`, "anyka usbdisk", draws up to
  400 mA), not the Chomptech chip described in the tttool wiki for older pens.
- **The FAT dirty bit was set**, from unplugging without ejecting. Android ran
  `fsck_msdos -p -f -y` itself on mount and found nothing to fix. The app should flush and close
  files properly, and the README should recommend "Eject" before unplugging.
- **The volume is not app-visible by path.** It's mounted with `mountFlags=0` (USB disks aren't
  "adoptable"), so there's no `/storage/1234-5678` for apps or `adb shell`. Access goes only
  through SAF, which is what the design uses anyway. Free space therefore has to come from the
  SAF root (`DocumentsContract.Root.COLUMN_AVAILABLE_BYTES`), not from `StatFs` on a path.
- **The system folder picker works.** Opened with
  `adb shell am start -a android.intent.action.OPEN_DOCUMENT_TREE`, the picker lists the pen in
  its side menu as **"tiptoi"** (the Files app calls it "Usbdisk"). It shows the books, and
  **"Use this folder" is enabled at the pen's root**. Android only blocks the root of internal
  storage and Downloads.
- **Android writes to the pen on mount:** it created an empty `LOST.DIR/` at the top level
  (seen in the picker, timestamp of the mount). It's harmless, since the pen ignores non-`.gme`
  entries. Add it to the never-touch list.
- **Conclusion: SAF is the way to go. `libaums` isn't needed for this pen and phone.**

**Filesystem.** `lsblk -f`: `vfat`, **FAT32**, label `tiptoi`, volume ID `1234-5678`
(a fixed factory value, so it can't be used to tell pens apart). Android supports FAT32, so
the only open storage question is the missing partition table.

**Model.** It's probably the tiptoi® "Der Stift LITE" (153). Whatever the exact model, it
behaves like the classic pen the handover targets: a USB mass-storage drive with books at the
top level, no WLAN or docking needed.

## 5. Cover pictures and barcodes (investigated 2026-12-10)

The Add screen should show book covers, because the same title often exists as an
older white edition and a newer orange one. A later feature might identify a book by
scanning its barcode. Both need data the catalogue doesn't have.

**What exists:**

- **The Ravensburger CDN has no pictures or metadata.** Apache's content negotiation shows only
  `<name>.gme` next to each book, and only `tiptoi.csv` and `tiptoi.backup` under `/db/`. Directory
  listings are forbidden.
- **The Ravensburger shop has everything except the link to our IDs.** A product page such as
  `https://www.ravensburger.de/de-DE/produkte/kinderbuecher/tiptoi-buecher/weltatlas-49287` shows
  the article number (`49287`), EAN `9783473492879` = ISBN `978-3-473-49287-9`, and a cover at
  `https://ravensburger.cloud/images/produktseiten/520x445/49287.webp` (fetched OK, 26 KB). The
  page does not mention the tiptoi product ID or the `.gme` name.
- **The barcode gives the article number for free.** Ravensburger's EAN is its ISBN-13
  (`978-3-473-` + 5-digit article number + check digit).
- **The editions are different products.** According to the tttool wiki
  ([Tiptoi Books in different Languages](https://github.com/entropia/tip-toi-reveng/wiki/Tiptoi-Books-in-different-Languages)),
  the orange books from about 2022–23 are often the same content as older books but with a
  **new product ID**, so they need their own `.gme`. The 37 `_RL` files in the catalogue are
  most likely these. Getting the edition wrong means the pen won't recognise the book, so
  pictures really matter.
- **No public mapping exists.** The tttool wiki's
  [Known Product IDs](https://github.com/entropia/tip-toi-reveng/wiki/Known-Product-IDs) maps
  ID → file name only, and stops at ID 190 (2020). I found no project that maps IDs to article
  numbers, EANs or covers.

**Barcode check with three real books (2026-12-10).**

| Book | Barcode | Article | Cover image | Shop page | Catalogue entry |
|---|---|---|---|---|---|
| Unser Wald, orange | 9783473492725 | 49272 | ✓ | `…/tiptoi-buecher/unser-wald-49272` | `WWW_Unser_Wald` (ID 242, 2023). Confirmed: loading it onto the pen gives that file name |
| Die Welt des Fussballs, white | 9783473329212 | 32921 | ✓ | not found by the shop search (probably no longer sold) | `Die_Welt_des_Fussballs` (ID 121), the only candidate. It's on the pen |
| Meine schönsten Englischen Kinderlieder, orange | 9783473492718 | 49271 | ✓ | `…/tiptoi-buecher/meine-schoensten-englischen-kinderlieder-49271` | `…_RL` (ID 240). The white edition is ID 210. The pen holds the `_RL` file (size 40,557,784 bytes), which matches the orange book |

What this shows:

- All three barcodes are valid EAN-13s, and **barcode → article number → cover** works, even
  for a book the shop no longer sells.
- Shop pages give the title, article number, EAN and ISBN, but **nothing that links to the audio
  file** (no product ID, no `.gme` name).
- `_RL` does mark the orange edition when a title exists in both. But orange-only books like
  *Unser Wald* have no `_RL` suffix, and their file names may carry a series prefix the shop
  title lacks (`WWW_` = *Wieso? Weshalb? Warum?*). Title matching must handle that.
- The three orange books all have article numbers starting with 49 (49271, 49272, and the
  Weltatlas 49287), and the white one doesn't (32921). If the crawl shows that holds generally,
  it's a strong signal for picking between editions.

**The missing piece is a table `product ID / file name → article number`.** With it, covers,
ISBNs and barcode scanning all work.

**Source: the German National Library (DNB), not the shop.** The shop sitemap lists only the
75 tiptoi products currently on sale, and `robots.txt` disallows its search. The DNB catalogues every
German book by ISBN and many Ravensburger games by EAN. Its metadata is CC0 and has a public
SRU API. `tools/dnb_tiptoi.py` runs `woe=tiptoi or woe=Hörstift` (724 records, 8 requests) and
keeps the **311 Ravensburger products** with article number, EAN/ISBN, year, title, series and
keywords (`tools/fixtures/dnb_tiptoi.tsv`). Covers exist for article numbers of games too
(`00243`, `00245`, …), and for discontinued books.

**Automatic matching** (`tools/match_catalogue.py` → `tools/fixtures/id_article.tsv`) uses
weighted word overlap between the file name and the DNB title, series and keywords
(`WWW` → *Wieso? Weshalb? Warum?*). Words that appear in no DNB record count against a match.
Between two editions of the same title, `_RL` takes the newer record and its sibling the older
one. Result: 135 confident, 91 to check, 95 unmatched. A sample of the confident matches was
about 93% right before the last fix. The known errors are ones where the file name has a single
distinctive word (`Mein_Wetter_RL` → *Die Erde – Ozeane, Wetter und Vulkane*). The unmatched
entries are mostly old games, Spielfiguren/Wissen-Quizzen sets and promotional items that the
DNB doesn't list. **This is a draft, not something to ship unreviewed:** a wrong cover would
mislead exactly where covers are supposed to help.

**Editions without any external data.** The real need is telling editions apart. Two
editions of the same title only exist where there's an `_RL` file, and after normalising
names (case, umlauts, separators, stop words) **34 of the 37 `_RL` files pair up with their
older sibling**. The other 3 need a tiny alias list (`Frozen Buch_RL` ↔ `Die_Eiskoenigin_Buch`,
`Wir_entdecken_die_Dinosaurier_RL` ↔ `WWW_Dinosaurier`, `Puzzle_Entdecker_Rettungseinsatz_RL`
↔ ?). So the app can show one title with two choices, *older edition (white)* and *new edition
(orange)*, from the catalogue alone. Evidence that `_RL` = orange: *Englische Kinderlieder* (the orange book goes with the
`_RL` file on the pen), *Meine schönsten Weihnachtslieder* (orange book, `_RL` on
the pen), and probably the other `_RL` files on the pen (borrowed books, believed orange), plus
the tttool wiki's note on orange books with new IDs.

**Barcode scanning itself is realistic.** Google's *code scanner* (Play services, no camera
permission or camera code needed) or ZXing (Apache-2.0) with CameraX can read EAN-13 reliably.
It's a new dependency, so it needs approval, and it should come after the table exists.

**Proposal:**

- **Phase 1:** group editions by name, with white/orange labels from `_RL`. No covers.
- **Follow-up (data task):** review `id_article.tsv` into a curated table. I'd do a first pass
  myself and send the owner only the doubtful ones. Ship it in the app, then show covers + ISBN
  ("compare with the back of the book") for reviewed entries only.
- **Later:** barcode scanning on top of the curated table.

## 6. Environment notes (for Phase 1)

The handover says 4 GB RAM. The container currently has **2 GB RAM and 2 CPUs**
(Debian 13, Python 3.13). No JDK, Android SDK or tttool is installed. Gradle needs to run
with `--no-daemon`, `org.gradle.jvmargs=-Xmx1g` or less, and `org.gradle.workers.max=1`.
Builds will be slow but should fit. Kotlin's compile daemon should be disabled too
(`kotlin.compiler.execution.strategy=in-process`).

## Open questions (need the pen)

1. **Filesystem, and does the phone see it?** The listing and `df` answered the layout and space
   questions (section 4), and `lsblk -f` shows FAT32. ~~Does the phone see it?~~ Yes: it mounts
   as a normal USB volume once the phone is unlocked (section 4), so SAF works. The
   contents of the small text files `system/download.log`, `system/LanguageInfo5E.txt` and
   `.tiptoi.log` would also help, to see whether anything there needs updating when a book is
   added. If it does, the official client writes it and the pen might rely on it.
2. **Shared product IDs.** How do 12 Wissen Quizzen files with ID 68 coexist? My guess is
   that `WissenManage` (ID 14999) switches between them, or that only one is meant to be on the
   pen at a time. If you own any of these, the pen listing will tell us. Until then the app
   should allow them but warn.
3. ~~**Pen model.**~~ Answered: probably "Der Stift LITE" (153), which mounts as a plain USB
   drive (section 4).
4. **Cover pictures:** OK to build the ID → article number table by crawling Ravensburger's shop
   (section 5)?

## Proposed design for Phase 1

### Data model

```kotlin
data class CatalogueItem(val productId: Int, val version: String, val url: String, val fileName: String)
data class PenFile(val name: String, val size: Long, val productId: Int?, val date: String?)
```

### Catalogue

- One constant `CATALOGUE_URL`. Fetch with OkHttp and a browser User-Agent, decode as
  ISO-8859-1, and parse with the layout above: skip the 3-line preamble after checking the
  items header, skip the trailer, and reject rows without exactly 4 columns. Keep only `.gme` items.
- Cache the raw CSV in app storage with a fetch timestamp. Pull-to-refresh re-fetches it.
- Display name is the prettified file name. Search uses a normalised key: lowercase, accents
  stripped via `java.text.Normalizer`, `ß`→`ss`, `_`→space.
- Sizes: `HEAD` request on the detail screen (gives `Content-Length`).

### Matching pen files to catalogue entries

1. Read the first 512 bytes of each `.gme` on the pen and parse product ID and date.
2. Look up catalogue entries with that ID.
   - Exactly one → match.
   - Several (IDs 53, 68, 91, 92) → pick the one whose `fileName` equals the pen file's name
     (without `.gme`, compared after normalising). If none matches, show "unknown variant".
   - None → "not in catalogue" (e.g. a self-made tttool file). Show it but never offer to update it.
3. **Outdated** = header date < catalogue version, compared as `YYYYMMDD` strings. Ignore files
   without a parseable date.

### Writing to the pen

- File name on the pen: the catalogue's `fileName` + `.gme`, as-is (it's what the official
  client presumably uses). Sanitise only characters FAT forbids (`\ / : * ? " < > |` and control
  chars) and trim to 120 chars. None of the current names needs it.
- Download into app storage first. Verify the size equals `Content-Length` and the header
  parses with the expected ID, date and magic.
- Check free space on the pen against the file size plus a margin. Query the SAF root's
  `COLUMN_AVAILABLE_BYTES`; there is no file path for `StatFs`.
- Write as `<name>.gme.part`, then rename it. An update replaces the old file only after
  confirming, and only after the new file has been written completely. If space is too tight
  for both, ask to delete the old file first.

### Background transfers (2026-12-10)

- **One worker, one book at a time.** The queue is processed strictly in order: download →
  verify → copy to the pen → verify → next. Downloading the next book while the current one is
  being copied would be a cheap speed-up later, but the first version keeps it simple.
- **Implementation: WorkManager** (AndroidX). Each book is a `OneTimeWorkRequest` appended to one
  unique work chain (`enqueueUniqueWork("pen-transfers", APPEND_OR_REPLACE, …)`), which gives a
  single-worker queue for free. A worker that fails doesn't block the ones after it, and the queue
  survives the app being closed. While a transfer runs, the worker runs as a foreground service
  (`setForeground`, type `dataSync`) with a progress notification, so Android doesn't kill a
  150 MB copy when the user switches apps or the screen turns off.
- **If the pen disappears mid-copy,** the worker stops, deletes the `.part` file if it still can,
  marks the book as failed and pauses the queue until the pen is back.
- **"Safe to unplug" honestly.** A normal app **cannot unmount** a USB drive: that needs a system
  permission. What the app can do:
  1. Write each file through a file descriptor and call `FileDescriptor.sync()` (`fsync`) before
     closing it and renaming `.part` → `.gme`. That forces the data onto the pen.
  2. Read the file's size back and check that the header still parses.
  3. Only then report the book as done, and say "safe to unplug" once the queue is empty.

  That makes unplugging safe for the books themselves. The FAT "not properly unmounted" flag
  will still be set, because only an unmount clears it. It's harmless: Android checks and clears
  it on the next mount, as seen in the logcat. The "Unplug" screen can also offer Android's own
  **Eject** (the ⏏ next to *tiptoi* in the system file picker, or the USB drive notification) for
  people who want a proper unmount. Whether the app can open that directly is something to test
  on the Xiaomi.

### Storage access

SAF as planned (`ACTION_OPEN_DOCUMENT_TREE` + `takePersistableUriPermission`). Confirmed on
the Xiaomi 13: the pen mounts as a public volume and shows up in Files, so `libaums` is not needed.

### Screens: optimised for adding books (2026-12-10)

The main workflow is **adding one or more new books to the pen**. Everything else (looking at
what's on the pen, updating) is secondary.

1. **Connect screen** (the start screen). The app works out which state it's in and only moves on
   when the pen is ready:
   - **No USB device attached** (nothing with the pen's USB ID in `UsbManager.getDeviceList()`,
     which needs no permission). Show a big **"Turn on the pen"** message first, since that's the
     most common mistake. Below it: check the cable, check the OTG switch.
   - **The pen is attached but not mounted yet.** Show "Unlock the phone and wait a moment". Android
     only mounts USB disks after unlocking.
   - **Mounted, but the app has no access yet.** Show one button that opens the folder picker.
     The first time only, explain "pick *tiptoi* and tap *Use this folder*".
   - **Ready.** Go straight to the Add screen. The app watches for the pen appearing and
     disappearing (USB attach/detach broadcasts plus the SAF roots), so the user never has to tap
     "retry".
2. **Add screen** (the main screen). A search field, focused and with the keyboard open, over
   the catalogue. Each result shows the title, an edition label where two editions exist
   (*older edition (white)* / *new edition (orange)*, see section 5), the size and an "already on
   the pen" or "queued" marker. Covers come later, once the curated table exists. **Tapping "Add"
   on a result puts the book in the transfer queue straight away**, and the user can carry on
   searching and adding. There's no select-then-confirm step. Adding is refused with a clear
   message if the book wouldn't fit, counting the space already reserved by queued books.
   A slim bar at the bottom shows the queue: "Copying *Die Erde* (2 of 4) · 45 %".
3. **Transfer queue and unplugging** (bar → sheet). The queue lists done, current and waiting
   books, with a retry for failed ones and remove for waiting ones. When the queue is empty and
   everything is flushed, the bar turns green: **"All done. You can unplug the pen."** An
   **"Unplug"** button is always reachable. If transfers are still running, it asks whether to
   wait for them or cancel. It then finishes the current file safely and shows the same
   "safe to unplug" message (see *Background transfers* for what "safe" means).
4. **Pen screen** (secondary, reachable from the Add screen). It shows the books on the pen,
   the free space bar, outdated badges and "Update all".

There's no separate Detail screen: the result row carries everything needed to choose.

### Tests

JVM unit tests for the CSV parser against `tools/fixtures/tiptoi.csv`, the header parser
against the 512-byte headers of the three sample files (already in `tools/fixtures/headers/`), name prettifying and search normalisation, and the matching and outdated logic,
including the shared-ID case and `Englisch-Detektive`.
