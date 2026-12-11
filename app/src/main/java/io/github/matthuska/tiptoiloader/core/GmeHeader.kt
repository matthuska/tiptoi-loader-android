package io.github.matthuska.tiptoiloader.core

/**
 * The identifying fields of a GME file header (tttool's GME-Format.md, checked against all 321
 * files in the catalogue; see docs/findings.md, section 2).
 */
data class GmeHeader(
    val productId: Int,
    val comment: String,
    /** `YYYYMMDD`, or null if the header has no date. */
    val date: String?,
) {
    companion object {
        /** Read this many bytes from the start of a file to parse its header. */
        const val SIZE = 512
        private const val MAGIC = 0x0000238B

        /** Returns null if [bytes] doesn't look like a GME header. */
        fun parse(bytes: ByteArray): GmeHeader? {
            if (bytes.size < 0x21) return null
            if (u32(bytes, 0x08) != MAGIC) return null
            val productId = u32(bytes, 0x14)
            val n = bytes[0x20].toInt() and 0xFF
            if (0x21 + n > bytes.size) return null
            val comment = String(bytes, 0x21, n, Charsets.US_ASCII)
            val dateStart = 0x21 + n
            val date = if (dateStart + 8 <= bytes.size) {
                String(bytes, dateStart, 8, Charsets.US_ASCII).takeIf { s -> s.all { it in '0'..'9' } }
            } else {
                null
            }
            return GmeHeader(productId, comment, date)
        }

        private fun u32(b: ByteArray, at: Int): Int =
            (b[at].toInt() and 0xFF) or
                ((b[at + 1].toInt() and 0xFF) shl 8) or
                ((b[at + 2].toInt() and 0xFF) shl 16) or
                ((b[at + 3].toInt() and 0xFF) shl 24)
    }
}
