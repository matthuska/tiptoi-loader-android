package io.github.matthuska.tiptoiloader.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.io.File

class ArticlesTest {
    @Test
    fun readsMattsBarcodes() {
        // The three books checked in Phase 0 (docs/findings.md, section 5).
        assertEquals(Articles.Scan.Ravensburger("49272", "9783473492725"), Articles.fromBarcode("9783473492725"))
        assertEquals(Articles.Scan.Ravensburger("32921", "9783473329212"), Articles.fromBarcode("9783473329212"))
        assertEquals(Articles.Scan.Ravensburger("49271", "9783473492718"), Articles.fromBarcode("978-3-473-49271-8"))
    }

    @Test
    fun readsGameEans() {
        assertEquals(Articles.Scan.Ravensburger("00001", "4005556000012"), Articles.fromBarcode("4005556000012"))
    }

    @Test
    fun rejectsOtherAndBrokenCodes() {
        assertEquals(Articles.Scan.Other, Articles.fromBarcode("9780306406157")) // another publisher's ISBN
        assertEquals(Articles.Scan.Invalid, Articles.fromBarcode("9783473492726")) // wrong check digit
        assertEquals(Articles.Scan.Invalid, Articles.fromBarcode("12345"))
    }

    @Test
    fun cleansLibraryTitlesForSearch() {
        assertEquals("Unser Wald", Articles.searchTitle("Unser Wald : Wissen, Geschichten und Spiele"))
        assertEquals(
            "Der verrückte Rechen-Zoo",
            Articles.searchTitle("Ravensburger tiptoi Spiel 00104 - Der verrückte Rechen-Zoo - Lernspiel ab 4 Jahren"),
        )
        assertEquals("Unterwegs in der Natur", Articles.searchTitle("tiptoi® Unterwegs in der Natur"))
    }

    private val table = ArticleTable.parse(File("src/main/assets/articles.tsv").readText())

    @Test
    fun theAppsTableHasTheCheckedBooks() {
        assertEquals(ArticleRef("49272", Confidence.SURE), table.articleFor("WWW_Unser_Wald"))
        assertEquals(ArticleRef("49271", Confidence.SURE), table.articleFor("Meine_schoensten_Englischen_Kinderlieder_RL"))
        assertEquals(listOf("Die_Welt_des_Fussballs" to Confidence.SURE), table.filesFor("32921"))
        assertNull(table.articleFor("Spielfiguren1"))
    }

    @Test
    fun learnedMappingsAreAdded() {
        val learned = table.plus(mapOf("99999" to "Spielfiguren1"))
        assertEquals(ArticleRef("99999", Confidence.SURE), learned.articleFor("Spielfiguren1"))
        assertEquals(listOf("Spielfiguren1" to Confidence.SURE), learned.filesFor("99999"))
    }

    @Test
    fun everyTableEntryIsInTheCatalogue() {
        val names = Fixtures.allFileNames
        val missing = File("src/main/assets/articles.tsv").readLines()
            .filter { it.isNotBlank() && !it.startsWith("#") }.drop(1)
            .map { it.substringBefore('\t') }.filter { it !in names }
        assertEquals(emptyList<String>(), missing)
    }
}
