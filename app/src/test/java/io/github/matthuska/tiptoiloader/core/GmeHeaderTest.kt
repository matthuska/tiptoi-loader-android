package io.github.matthuska.tiptoiloader.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class GmeHeaderTest {
    private val comment = "CHOMPTECH DATA FORMAT CopyRight 2009 Ver2.10.0901"
    private val bytes = Fixtures.gmeHeader(294, comment, "20241203")

    @Test
    fun readsProductIdAndDate() {
        val h = GmeHeader.parse(bytes)!!
        assertEquals(294, h.productId)
        assertEquals("20241203", h.date)
        assertEquals(comment, h.comment)
    }

    @Test
    fun rejectsNonGmeData() {
        assertNull(GmeHeader.parse(ByteArray(512)))
        assertNull(GmeHeader.parse("hello".toByteArray()))
    }

    @Test
    fun missingDateIsNull() {
        val bytes = bytes.copyOf()
        bytes[0x21 + comment.length] = 0 // first digit of the date
        assertNull(GmeHeader.parse(bytes)!!.date)
    }
}
