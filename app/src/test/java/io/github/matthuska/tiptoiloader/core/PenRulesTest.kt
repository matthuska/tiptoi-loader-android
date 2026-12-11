package io.github.matthuska.tiptoiloader.core

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PenRulesTest {
    @Test
    fun booksCanBeDeleted() {
        assertTrue(PenRules.isDeletableBook("WWW_Unser_Wald.gme"))
        assertTrue(PenRules.isDeletableBook("WN.GME"))
    }

    @Test
    fun thePensOwnFilesCannot() {
        // Everything else at the top of Matt's pen (docs/findings.md, section 4).
        for (name in listOf(
            ".tiptoi.log", "Prodtest.txt", "system", "TestFile", "TestTone", "System Volume Information",
            "autorun.inf", "install.exe", "tiptoi.ico", "LOST.DIR", "Buch.gme.part", ".gme", ".hidden.gme",
            "system/download.log", "a/b.gme",
        )) {
            assertFalse(name, PenRules.isDeletableBook(name))
        }
    }
}
