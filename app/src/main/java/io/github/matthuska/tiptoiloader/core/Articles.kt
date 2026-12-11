package io.github.matthuska.tiptoiloader.core

/** How sure we are that an article number belongs to a catalogue file. */
enum class Confidence { SURE, LIKELY }

/** A Ravensburger article number for a catalogue file, e.g. 49272 for `WWW_Unser_Wald`. */
data class ArticleRef(val article: String, val confidence: Confidence)

/**
 * The (incomplete) table linking catalogue files to Ravensburger article numbers, used for cover
 * pictures and barcode scanning. Built by tools/build_articles.py; see docs/findings.md, section 5.
 * Books without an entry simply have no cover and can't be found by scanning.
 */
class ArticleTable(rows: List<Pair<String, ArticleRef>>) {
    private val byFile: Map<String, List<ArticleRef>> =
        rows.groupBy({ it.first }, { it.second }).mapValues { (_, refs) -> refs.sortedBy { it.confidence } }
    private val byArticle: Map<String, List<Pair<String, Confidence>>> =
        rows.groupBy({ it.second.article }, { it.first to it.second.confidence })

    /** The best article number for a file: a sure one if there is one. */
    fun articleFor(fileName: String): ArticleRef? = byFile[fileName]?.firstOrNull()

    /** The catalogue files an article number belongs to, sure ones first. */
    fun filesFor(article: String): List<Pair<String, Confidence>> =
        byArticle[article].orEmpty().sortedBy { it.second }

    /** This table plus [extra] rows (e.g. mappings learned from scans), which count as sure. */
    fun plus(extra: Map<String, String>): ArticleTable =
        ArticleTable(rows() + extra.map { (article, file) -> file to ArticleRef(article, Confidence.SURE) })

    private fun rows(): List<Pair<String, ArticleRef>> = byFile.flatMap { (file, refs) -> refs.map { file to it } }

    companion object {
        val EMPTY = ArticleTable(emptyList())

        /** Parses the tab-separated table (`file_name`, `article`, `confidence`), skipping `#` comments and the header. */
        fun parse(text: String): ArticleTable = ArticleTable(
            text.lineSequence()
                .filter { it.isNotBlank() && !it.startsWith("#") }
                .drop(1)
                .mapNotNull { line ->
                    val cols = line.split('\t')
                    if (cols.size < 3) return@mapNotNull null
                    val confidence = if (cols[2].trim() == "sure") Confidence.SURE else Confidence.LIKELY
                    cols[0] to ArticleRef(cols[1].trim(), confidence)
                }
                .toList(),
        )
    }
}

object Articles {
    private const val ISBN_PREFIX = "9783473" // 978-3-473: Ravensburger's ISBN publisher prefix (books)
    private const val EAN_PREFIX = "4005556" // Ravensburger's EAN prefix (games, puzzles, sets)

    /** Ravensburger's product picture for an article number. */
    fun coverUrl(article: String) = "https://ravensburger.cloud/images/produktseiten/520x445/$article.webp"

    /** What a scanned code is. */
    sealed interface Scan {
        /** A Ravensburger product with this 5-digit article number. */
        data class Ravensburger(val article: String, val code: String) : Scan

        /** A valid barcode, but not a Ravensburger product. */
        data object Other : Scan

        /** Not an EAN-13 / ISBN-13 barcode, or its check digit is wrong. */
        data object Invalid : Scan
    }

    /**
     * Reads a scanned EAN-13: books carry an ISBN, 978-3-473-AAAAA-C, games and puzzles an EAN,
     * 4005556-AAAAA-C. Both contain the 5-digit article number AAAAA.
     */
    fun fromBarcode(raw: String): Scan {
        val code = raw.filter { it.isDigit() }
        if (code.length != 13 || !checkDigitOk(code)) return Scan.Invalid
        return when {
            code.startsWith(ISBN_PREFIX) -> Scan.Ravensburger(code.substring(7, 12), code)
            code.startsWith(EAN_PREFIX) -> Scan.Ravensburger(code.substring(7, 12), code)
            else -> Scan.Other
        }
    }

    private fun checkDigitOk(code: String): Boolean {
        val sum = code.take(12).mapIndexed { i, c -> (c - '0') * if (i % 2 == 0) 1 else 3 }.sum()
        return (10 - sum % 10) % 10 == code[12] - '0'
    }

    /**
     * Turns a German National Library title into search words: drops the brand, article numbers
     * and subtitles, e.g. "Ravensburger tiptoi Spiel 00104 - Der verrückte Rechen-Zoo - Lernspiel ab 4"
     * → "Der verrückte Rechen-Zoo", and "Unser Wald : Wissen, Geschichten und Spiele" → "Unser Wald".
     */
    fun searchTitle(libraryTitle: String): String {
        val cleaned = libraryTitle
            .replace("®", "")
            .replace("™", "")
            .replace(Regex("\\b(Ravensburger|tiptoi|Spiel|Puzzle)\\b", RegexOption.IGNORE_CASE), " ")
            .replace(Regex("\\b\\d{5}\\b"), " ")
        val part = cleaned.split(" - ", " : ", " – ").map { it.trim(' ', ',', ':', '-') }.firstOrNull { it.length > 2 } ?: cleaned
        return part.replace(Regex("\\s+"), " ").trim()
    }
}
