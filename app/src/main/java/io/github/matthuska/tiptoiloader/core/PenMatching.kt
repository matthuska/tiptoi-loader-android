package io.github.matthuska.tiptoiloader.core

/** A `.gme` file found at the top level of the pen. */
data class PenFile(
    val name: String,
    val size: Long,
    /** Null if the first bytes couldn't be read or aren't a GME header. */
    val header: GmeHeader?,
    /** When the file was last written (copied to the pen), in milliseconds since 1970; null if unknown. */
    val modified: Long? = null,
)

enum class PenFileStatus {
    /** Matches the catalogue and is up to date. */
    CURRENT,
    /** Matches the catalogue, but the catalogue has a newer version. */
    OUTDATED,
    /** Several catalogue entries share this product ID and none has this file name. */
    UNKNOWN_VARIANT,
    /** The product ID isn't in the catalogue (withdrawn book, self-made file, ...). Never touched. */
    NOT_IN_CATALOGUE,
    /** Not a readable GME file. Never touched. */
    UNREADABLE,
}

data class PenBook(val file: PenFile, val match: CatalogueItem?, val status: PenFileStatus)

/** Matches files on the pen to catalogue entries (docs/findings.md, "Matching pen files"). */
class PenMatcher(catalogue: List<CatalogueItem>) {
    private val byId = catalogue.groupBy { it.productId }

    fun match(file: PenFile): PenBook {
        val header = file.header ?: return PenBook(file, null, PenFileStatus.UNREADABLE)
        val candidates = byId[header.productId].orEmpty()
        val match = when (candidates.size) {
            0 -> return PenBook(file, null, PenFileStatus.NOT_IN_CATALOGUE)
            1 -> candidates.single()
            else -> {
                // Shared product IDs (Wissen Quizzen, Spielfiguren, ...): fall back to the file name.
                val name = Books.fold(file.name.removeSuffix(".gme"))
                candidates.firstOrNull { Books.fold(it.fileName) == name }
                    ?: return PenBook(file, null, PenFileStatus.UNKNOWN_VARIANT)
            }
        }
        val outdated = header.date != null && header.date < match.version
        return PenBook(file, match, if (outdated) PenFileStatus.OUTDATED else PenFileStatus.CURRENT)
    }
}
