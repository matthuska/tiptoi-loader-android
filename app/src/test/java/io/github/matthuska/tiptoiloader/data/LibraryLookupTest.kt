package io.github.matthuska.tiptoiloader.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class LibraryLookupTest {
    @Test
    fun readsTheMainTitle() {
        val xml = """
            <record><datafield tag="020" ind1=" " ind2=" "><subfield code="a">9783473492725</subfield></datafield>
            <datafield tag="245" ind1="1" ind2="0"><subfield code="a">Unser Wald</subfield>
            <subfield code="b">Wissen, Geschichten &amp; Spiele</subfield></datafield></record>
        """.trimIndent()
        assertEquals("Unser Wald", LibraryLookup.titleFromMarc(xml))
    }

    @Test
    fun noRecordNoTitle() {
        assertNull(LibraryLookup.titleFromMarc("<searchRetrieveResponse><numberOfRecords>0</numberOfRecords></searchRetrieveResponse>"))
    }
}
