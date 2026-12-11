package io.github.matthuska.tiptoiloader.core

import org.junit.Assert.assertEquals
import org.junit.Test

class PenSortTest {
    private fun book(name: String, size: Long, modified: Long?) =
        PenBook(PenFile("$name.gme", size, null, modified), match = null, status = PenFileStatus.NOT_IN_CATALOGUE)

    private val books = listOf(
        book("Bauernhof", size = 30, modified = 2_000),
        book("Ärzte", size = 50, modified = null),
        book("Zoo", size = 10, modified = 3_000),
        book("Wald", size = 50, modified = 1_000),
    )

    private fun names(sort: PenSort) = sort.sort(books) { it.file.name.removeSuffix(".gme") }.map { it.file.name.removeSuffix(".gme") }

    @Test
    fun recentFirstUnknownDatesLast() {
        assertEquals(listOf("Zoo", "Bauernhof", "Wald", "Ärzte"), names(PenSort.RECENT))
    }

    @Test
    fun largestFirstThenByTitle() {
        assertEquals(listOf("Ärzte", "Wald", "Bauernhof", "Zoo"), names(PenSort.SIZE))
    }

    @Test
    fun byTitleIgnoresUmlauts() {
        assertEquals(listOf("Ärzte", "Bauernhof", "Wald", "Zoo"), names(PenSort.TITLE))
    }
}
