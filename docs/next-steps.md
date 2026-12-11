# Next steps

Updated on 2026-12-11, after PRs #3–#7. Each step is meant to be its own PR.
Steps marked **needs Matt** can't start without a decision or something only Matt has.

## Done

- **Material 3 Expressive redesign** (#4), with the pen list sortable by date, size and title.
- **Deleting books from the pen** (#5).
- **Covers and barcode scanning** (#6). `assets/articles.tsv` links 230 of the 321 catalogue
  files to an article number (228 sure, 4 likely). Scanning an unknown barcode searches by the
  German National Library's title, and the book added next is remembered for that barcode.
- **Signed builds** (#7, [signing.md](signing.md)). Every push to main publishes a signed
  `build-N` pre-release; a `v*` tag publishes a release.

## 1. Test on the phone (needs Matt)

Uninstall the old debug-signed build once, then install the latest signed one (`build-N` or
`v0.2.0-rc.1`). Everything after it installs as an update. Ideally through Obtainium, with
pre-releases included, so updates install without a prompt.

Not yet tried on the phone:

- the redesign as a whole, and sorting the pen list;
- deleting books, including several at once;
- covers: do they match the books on the shelf? Note any wrong cover, especially one shown
  without the "?" badge;
- scanning: library books in the table, unknown ones (title search, then remembered), and
  something that isn't a tiptoi product;
- from Phase 1: the copied books play on the pen; unplugging mid-copy pauses the queue and it
  carries on afterwards; the Unplug button and the storage settings page it opens.

Fix whatever turns up. Wrong covers go into `tools/fixtures/article_review.tsv` as `reject`.

## 2. Keep the scanner or not (needs Matt)

After a few weeks of library visits: does scanning find the right book often enough to be worth
having? It brings in Google's ML Kit, which sends anonymous usage statistics to Google. If it
isn't worth it, remove the button, the dependency and the learning code; covers don't depend on it.

## 3. Public repo (done 2026-12-11)

The repo was republished as a fresh public repository with a clean history; the earlier private
one is kept as an archive. Before that: the full catalogue copy and the GME headers left
`tools/fixtures` (tests use a 37-row excerpt and generated headers), personal details left the
docs, the README and the connect screen say the app is unofficial, and the code is MIT-licensed.

## 4. German user interface

All text is in `res/values/strings.xml`. Add `res/values-de/strings.xml`; the phone's language picks one.

## 5. Smaller things

- Raise `targetSdk` to 37 (the one Lint warning left), and check nothing changes on the phone.
- Use the pen icon for the progress notification, instead of Android's download arrow.
- Delete the merged branches: `phase0-investigation`, `phase1-app`, `next-steps`,
  `material3-polish`, `delete-books`, `covers-scanner`, `ci-signing`.
- Publish `v0.2.0` once step 1 has found nothing serious.
- Add a screenshot or two to the README once the screens settle down.
