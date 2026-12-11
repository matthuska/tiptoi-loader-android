package io.github.matthuska.tiptoiloader.core

import org.junit.Assert.assertEquals
import org.junit.Test

class PenMatcherTest {
    private val matcher = PenMatcher(Fixtures.catalogue)
    private fun file(name: String, id: Int, date: String?) =
        PenFile(name, 1, GmeHeader(id, "CHOMPTECH", date))

    @Test
    fun matchesAndChecksVersion() {
        val current = matcher.match(file("Die_Erde.gme", 288, "20250820"))
        assertEquals(PenFileStatus.CURRENT, current.status)
        assertEquals("Die_Erde", current.match!!.fileName)
        assertEquals(PenFileStatus.OUTDATED, matcher.match(file("Die_Erde.gme", 288, "20240101")).status)
    }

    @Test
    fun aRenamedFileStillMatchesByProductId() {
        assertEquals("Die_Erde", matcher.match(file("erde.gme", 288, "20250820")).match!!.fileName)
    }

    @Test
    fun aFileNewerThanTheCatalogueIsCurrent() {
        // Englisch-Detektive: catalogue 20100408, actual file 20100507 (docs/findings.md, section 2)
        assertEquals(PenFileStatus.CURRENT, matcher.match(file("Englisch-Detektive.gme", 6, "20100507")).status)
    }

    @Test
    fun sharedProductIdsAreResolvedByFileName() {
        val pferde = matcher.match(file("WissenQuizzenPferde.gme", 68, "20190920"))
        assertEquals("WissenQuizzenPferde", pferde.match!!.fileName)
        assertEquals(PenFileStatus.UNKNOWN_VARIANT, matcher.match(file("quiz.gme", 68, "20190920")).status)
    }

    @Test
    fun unknownAndUnreadableFilesAreLeftAlone() {
        assertEquals(PenFileStatus.NOT_IN_CATALOGUE, matcher.match(file("WN.gme", 9999, "20180105")).status)
        assertEquals(PenFileStatus.UNREADABLE, matcher.match(PenFile("broken.gme", 0, null)).status)
    }

    @Test
    fun everyBookOnARealPenIsRecognised() {
        // From a real pen's listing (2026-12-09): every file except WN.gme is in the catalogue.
        val onPen = listOf(
            "Bei_der_Polizei", "Darro_Drache_und_die_Sache_mit_dem_Mut", "Die_Eiskoenigin_Buch", "Die_Erde",
            "Die_Welt_des_Fussballs", "Erste Zahlen", "LSW_Buchstaben", "LSW_Englisch",
            "Meine_schoensten_Englischen_Kinderlieder_RL", "Meine_schoensten_Maerchen_RL",
            "Meine_schoensten_Weihnachtslieder_RL", "Meine_schoensten_Weihnachtsmaerchen_RL",
            "PAW_Patrol_Rettungseinsatz", "Pocketwissen_Koerper", "Puzzle_Entdecker_Bauernhof",
            "Puzzle_Entdecker_Rettungseinsatz_RL", "Suchen_und_Entdecken_Meine_Tiere", "WWW Flughafen",
            "WWW Komm mit auf die Baustelle", "WWW Pferde und Ponys", "WWW_Bei_der_Feuerwehr",
            "WWW_Dinosaurier", "WWW_Lexikon", "WWW_junior_Dinosaurier",
        )
        val byName = Fixtures.catalogue.associateBy { it.fileName }
        for (name in onPen) {
            val item = byName.getValue(name)
            val result = matcher.match(file("$name.gme", item.productId, item.version))
            assertEquals(name, PenFileStatus.CURRENT, result.status)
            assertEquals(name, result.match!!.fileName)
        }
    }
}
