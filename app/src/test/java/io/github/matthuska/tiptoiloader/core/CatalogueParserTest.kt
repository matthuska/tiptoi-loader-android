package io.github.matthuska.tiptoiloader.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class CatalogueParserTest {
    @Test
    fun parsesTheRealCatalogueFormat() {
        val items = Fixtures.catalogue
        assertEquals(37, items.size)
        assertTrue(items.all { it.url.endsWith(".gme") })
    }

    @Test
    fun decodesLatin1FileNames() {
        val item = Fixtures.catalogue.single { it.productId == 193 }
        assertEquals("Mein großer Adventskalender", item.fileName)
        assertEquals("Mein großer Adventskalender.gme", item.penFileName)
    }

    @Test
    fun penFileNamesAreFatSafe() {
        assertEquals("A_B_.gme", CatalogueItem(1, "1", "u", "A:B?").penFileName)
        // None of the real names needs changing
        assertTrue(Fixtures.catalogue.all { it.penFileName == it.fileName + ".gme" })
    }

    @Test
    fun readsAllColumns() {
        val item = Fixtures.catalogue.single { it.fileName == "WWW_Unser_Wald" }
        assertEquals(242, item.productId)
        assertEquals("20230418", item.version)
        assertEquals("https://cdn.ravensburger.de/db/applications/WWW_Unser_Wald.gme", item.url)
    }

    @Test
    fun skipsFirmwareAndTrailer() {
        val text = """
            CSV file version,Firmware version,Firmware checksum,Firmware download address
            1,FW,2,https://example.org/fw.upd
            Items._id,Items._version,Items._url,Items._fileName
            0,v1,https://example.org/OTAUpdate.bin,
            5,20200101,https://example.org/A.gme,A
            "",,,Ravensburger
        """.trimIndent()
        assertEquals(listOf(CatalogueItem(5, "20200101", "https://example.org/A.gme", "A")), CatalogueParser.parse(text))
    }

    @Test(expected = CatalogueFormatException::class)
    fun rejectsRowsWithExtraColumns() {
        CatalogueParser.parse("Items._id,Items._version,Items._url,Items._fileName\n5,1,u.gme,A,B\n")
    }

    @Test(expected = CatalogueFormatException::class)
    fun rejectsUnknownLayout() {
        CatalogueParser.parse("id,version,url,title\n5,1,u.gme,A\n")
    }
}
