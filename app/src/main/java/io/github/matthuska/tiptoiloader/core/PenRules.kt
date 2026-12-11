package io.github.matthuska.tiptoiloader.core

/** What the app may do to files on the pen. See docs/findings.md, section 4. */
object PenRules {
    /**
     * Whether a top-level file on the pen may be deleted: only tiptoi books (`.gme`), never the
     * pen's own files (`system/`, `.tiptoi.log`, `autorun.inf`, …) or hidden files.
     */
    fun isDeletableBook(name: String): Boolean =
        name.endsWith(".gme", ignoreCase = true) &&
            name.length > ".gme".length &&
            !name.startsWith(".") &&
            '/' !in name &&
            '\\' !in name
}
