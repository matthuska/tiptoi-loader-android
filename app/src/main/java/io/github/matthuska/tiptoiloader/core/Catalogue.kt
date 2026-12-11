package io.github.matthuska.tiptoiloader.core

/** The catalogue of tiptoi audio files published by Ravensburger. See docs/findings.md, section 1. */
const val CATALOGUE_URL = "https://cdn.ravensburger.de/db/tiptoi.csv"

/** The CDN expects a browser-like User-Agent. */
const val USER_AGENT =
    "Mozilla/5.0 (X11; Linux x86_64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/120.0 Safari/537.36"

/** The file encoding of the catalogue CSV. */
val CATALOGUE_CHARSET: java.nio.charset.Charset = Charsets.ISO_8859_1

/** One `.gme` audio file from the catalogue. */
data class CatalogueItem(
    val productId: Int,
    /** `YYYYMMDD`. The same date is stored in the GME header (see [GmeHeader.date]). */
    val version: String,
    val url: String,
    /** The file name without `.gme`, exactly as the official client names files on the pen. */
    val fileName: String,
) {
    /** The name on the pen: [fileName] + `.gme`, with characters FAT doesn't allow replaced. */
    val penFileName: String
        get() = fileName.replace(FAT_FORBIDDEN, "_").trimEnd('.', ' ').take(120) + ".gme"

    private companion object {
        val FAT_FORBIDDEN = Regex("[\\\\/:*?\"<>|\\x00-\\x1f]")
    }
}

class CatalogueFormatException(message: String) : Exception(message)

object CatalogueParser {
    private const val ITEMS_HEADER = "Items._id,Items._version,Items._url,Items._fileName"

    /**
     * Parses the catalogue text (already decoded from ISO-8859-1).
     *
     * Layout: a firmware header and record, then [ITEMS_HEADER], then one item per line
     * (`id,version,url,fileName`, no quoting), then a trailer line `"",,,Ravensburger`.
     * Only `.gme` items are returned.
     */
    fun parse(text: String): List<CatalogueItem> {
        val lines = text.lines().filter { it.isNotBlank() }
        val headerIndex = lines.indexOf(ITEMS_HEADER)
        if (headerIndex < 0) throw CatalogueFormatException("items header not found")
        return lines.drop(headerIndex + 1).mapNotNull { line ->
            val cols = line.split(',')
            if (cols.size != 4) throw CatalogueFormatException("expected 4 columns: $line")
            val id = cols[0].toIntOrNull() ?: return@mapNotNull null // trailer line
            val item = CatalogueItem(id, cols[1], cols[2], cols[3])
            item.takeIf { it.url.endsWith(".gme", ignoreCase = true) && it.fileName.isNotEmpty() }
        }
    }
}
