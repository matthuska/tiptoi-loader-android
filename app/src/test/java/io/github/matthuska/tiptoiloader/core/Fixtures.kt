package io.github.matthuska.tiptoiloader.core

/** Test data from tools/fixtures (added as test resources in app/build.gradle.kts). */
object Fixtures {
    fun bytes(name: String): ByteArray =
        checkNotNull(Fixtures::class.java.classLoader!!.getResourceAsStream(name)) { "missing fixture $name" }
            .use { it.readBytes() }

    /** 37 rows of the real catalogue (2026-12-09): the books these tests name. */
    val catalogueText: String by lazy { String(bytes("catalogue_sample.csv"), CATALOGUE_CHARSET) }
    val catalogue: List<CatalogueItem> by lazy { CatalogueParser.parse(catalogueText) }

    /** The file name of every book in the full catalogue (2026-12-09), from the article draft. */
    val allFileNames: Set<String> by lazy {
        String(bytes("id_article.tsv"), Charsets.UTF_8).lines().drop(1)
            .filter { it.isNotBlank() }.map { it.split('\t')[1] }.toSet()
    }

    /** A GME header laid out as tttool's GME-Format.md describes. */
    fun gmeHeader(productId: Int, comment: String, date: String): ByteArray {
        val b = ByteArray(GmeHeader.SIZE)
        fun u32(at: Int, v: Int) { for (i in 0..3) b[at + i] = (v ushr (8 * i)).toByte() }
        u32(0x08, 0x238B)
        u32(0x14, productId)
        b[0x20] = comment.length.toByte()
        (comment + date).toByteArray(Charsets.US_ASCII).copyInto(b, 0x21)
        return b
    }
}
