package io.github.matthuska.tiptoiloader.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class BooksTest {
    private val books = Books.fromCatalogue(Fixtures.catalogue)
    private fun book(fileName: String) = books.single { it.item.fileName == fileName }

    @Test
    fun titles() {
        assertEquals("Wieso? Weshalb? Warum?: Unser Wald", Books.title("WWW_Unser_Wald"))
        assertEquals("Wieso? Weshalb? Warum?: Flughafen", Books.title("WWW Flughafen"))
        assertEquals("Wieso? Weshalb? Warum? junior: Dinosaurier", Books.title("WWW_junior_Dinosaurier"))
        assertEquals("Lern-Spiel-Welt: Englisch", Books.title("LSW_Englisch"))
        assertEquals("Meine schönsten Märchen", Books.title("Meine_schoensten_Maerchen_RL"))
        assertEquals("Die Welt des Fußballs", Books.title("Die_Welt_des_Fussballs"))
        assertEquals("Adventskalender Weihnachtsbäckerei", Books.title("Adventskalender_Weihnachtsbaeckerei"))
        assertEquals("Puzzle für kleine Entdecker Rettungseinsatz", Books.title("PuzzlefuerkleineEntdecker_Rettungseinsatz"))
        assertEquals("Abenteuer Wasser Michael", Books.title("Abenteuer_Wasser_Michael")) // no ae/ue/ss rule
        assertEquals("Wissen Quizzen Pferde", Books.title("WissenQuizzenPferde"))
    }

    @Test
    fun editionsOfTheSameTitleAreLabelled() {
        assertEquals(Edition.WHITE, book("Meine_schoensten_Englischen_Kinderlieder").edition)
        assertEquals(Edition.ORANGE, book("Meine_schoensten_Englischen_Kinderlieder_RL").edition)
        // Different spelling between editions
        assertEquals(Edition.WHITE, book("Mein Woerter-Bilderbuch Unser Zuhause").edition)
        assertEquals(Edition.ORANGE, book("Mein_Woerter_Bilderbuch_Unser_Zuhause_RL").edition)
        // Different names, paired by the alias list
        assertEquals(Edition.WHITE, book("Die_Eiskoenigin_Buch").edition)
        assertEquals(Edition.ORANGE, book("Frozen Buch_RL").edition)
        // Only one edition
        assertEquals(Edition.ONLY, book("WWW_Unser_Wald").edition)
        assertEquals(Edition.ONLY, book("Die_Welt_des_Fussballs").edition)
    }

    @Test
    fun relaunchesFindTheirOriginal() {
        val orange = books.filter { it.item.fileName.endsWith("_RL") }
        assertEquals(8, orange.size)
        // Puzzle_Entdecker_Rettungseinsatz_RL has no known white counterpart in the catalogue.
        assertEquals(listOf("Puzzle_Entdecker_Rettungseinsatz_RL"), orange.filter { it.edition != Edition.ORANGE }.map { it.item.fileName })
    }

    @Test
    fun searchIgnoresCaseUmlautsAndWordOrder() {
        assertTrue(Books.matches(book("Die_Welt_des_Fussballs"), "fußball"))
        assertTrue(Books.matches(book("Meine_schoensten_Maerchen_RL"), "Märchen schönsten"))
        assertTrue(Books.matches(book("WWW_Unser_Wald"), "wieso wald"))
        assertTrue(Books.matches(book("WWW_Unser_Wald"), "www wald"))
        assertTrue(Books.matches(book("WWW_Unser_Wald"), ""))
        assertFalse(Books.matches(book("WWW_Unser_Wald"), "dinosaurier"))
    }
}
