package io.github.matthuska.tiptoiloader.core

/** Ways to sort the books on the pen. */
enum class PenSort {
    /** Most recently copied to the pen first. The default. */
    RECENT,
    /** Largest first, to find what to remove when the pen is full. */
    SIZE,
    /** Alphabetically by title. */
    TITLE,
    ;

    /**
     * Sorts [books]. [title] gives the title shown for a book, for sorting by title and as the
     * tie-breaker. Books without a known date go last when sorting by date.
     */
    fun sort(books: List<PenBook>, title: (PenBook) -> String): List<PenBook> {
        val byTitle = compareBy<PenBook> { Books.fold(title(it)) }
        val comparator = when (this) {
            RECENT -> compareByDescending<PenBook, Long?>(nullsFirst()) { it.file.modified }.then(byTitle)
            SIZE -> compareByDescending<PenBook> { it.file.size }.then(byTitle)
            TITLE -> byTitle
        }
        return books.sortedWith(comparator)
    }
}
