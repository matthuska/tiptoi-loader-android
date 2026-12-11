package io.github.matthuska.tiptoiloader.core

import java.text.Normalizer

/** Which edition a book is, where a title exists in two editions (see docs/findings.md, section 5). */
enum class Edition {
    /** The only edition of this title in the catalogue. */
    ONLY,
    /** The original, white edition. Its relaunch has the same name with `_RL`. */
    WHITE,
    /** The orange relaunch edition (`_RL` in the file name). */
    ORANGE,
}

/** A catalogue item prepared for display and search. */
data class Book(
    val item: CatalogueItem,
    val title: String,
    val edition: Edition,
    /** Folded text that search queries are matched against. */
    val searchText: String,
)

object Books {
    /**
     * Title pairs whose file names differ by more than `_RL` and spelling.
     * Key: the orange `_RL` file name, value: the white edition's file name.
     */
    private val EDITION_ALIASES = mapOf(
        "Frozen Buch_RL" to "Die_Eiskoenigin_Buch",
        "Wir_entdecken_die_Dinosaurier_RL" to "WWW_Dinosaurier",
    )

    /** Words ignored when deciding whether two file names are the same title. */
    private val STOPWORDS = (
        "der die das den dem des ein eine einer und mit von im in am an auf zu zum zur fuer " +
            "mein meine meinen ich du wir unser unsere tiptoi ravensburger buch spiel ab jahre " +
            "jahren lernsystem spielerische spielerisches macht wissen lebendig"
        ).split(' ').toSet()

    /** Abbreviations at the start of file names, spelled out for display. */
    private val PREFIXES = listOf(
        "WWW junior " to "Wieso? Weshalb? Warum? junior: ",
        "WWW " to "Wieso? Weshalb? Warum?: ",
        "LSW " to "Lern-Spiel-Welt: ",
    )

    /**
     * Catalogue file names spell umlauts out (ae, oe, ue, ss). This puts them back for display,
     * word by word, for the words that occur in the catalogue. A rule ("ae" → "ä") would break words
     * like "Michael" or "Wasser", so the list is written out. Keys are lowercase.
     */
    private val UMLAUT_WORDS = mapOf(
        "aegypten" to "ägypten", "aufraeum" to "aufräum", "bildwoerterbuch" to "bildwörterbuch",
        "eiskoenigin" to "eiskönigin", "fuer" to "für", "fussball" to "fußball", "fussballs" to "fußballs",
        "grosses" to "großes", "grosswerden" to "großwerden", "grundschulwoerterbuch" to "grundschulwörterbuch",
        "hoernchen" to "hörnchen", "koerper" to "körper", "loewen" to "löwen", "maerchen" to "märchen",
        "muellabfuhr" to "müllabfuhr", "muenchen" to "münchen", "puzzlefuerkleine" to "puzzle für kleine",
        "raetselspass" to "rätselspaß", "ratespass" to "ratespaß", "rechenspass" to "rechenspaß",
        "schoensten" to "schönsten", "spass" to "spaß", "strassenverkehr" to "straßenverkehr",
        "tiergeraeusche" to "tiergeräusche", "toepfchen" to "töpfchen", "ueber" to "über",
        "verrueckte" to "verrückte", "voegel" to "vögel", "weihnachtsbaeckerei" to "weihnachtsbäckerei",
        "weihnachtsmaerchen" to "weihnachtsmärchen", "woerter" to "wörter", "woerterbilderbuch" to "wörterbilderbuch",
    )

    fun fromCatalogue(items: List<CatalogueItem>): List<Book> {
        val byKey = items.groupBy { titleKey(it.fileName) }
        val names = items.map { it.fileName }.toSet()
        val aliasedWhite = EDITION_ALIASES.filterKeys { it in names }.values.toSet()
        return items.map { item ->
            val name = item.fileName
            val isOrange = name.endsWith("_RL")
            val hasSibling = EDITION_ALIASES[name] in names ||
                name in aliasedWhite ||
                byKey.getValue(titleKey(name)).any { it !== item && it.fileName.endsWith("_RL") != isOrange }
            val edition = when {
                !hasSibling -> Edition.ONLY
                isOrange -> Edition.ORANGE
                else -> Edition.WHITE
            }
            val title = title(name)
            Book(item, title, edition, searchText = fold("$title ${name.replace('_', ' ')}"))
        }
    }

    /** A readable title from a catalogue file name, e.g. `WWW_Unser_Wald` → `Wieso? Weshalb? Warum?: Unser Wald`. */
    fun title(fileName: String): String {
        var s = fileName.removeSuffix("_RL").replace('_', ' ')
        s = s.replace(Regex("(?<=[a-zäöüß])(?=[A-ZÄÖÜ])"), " ") // split CamelCase
        s = s.replace(Regex("\\s+"), " ").trim()
        s = s.replace(Regex("[A-Za-z]+")) { m -> withUmlauts(m.value) }
        for ((prefix, replacement) in PREFIXES) {
            if (s.startsWith(prefix)) return replacement + s.removePrefix(prefix)
        }
        return s
    }

    private fun withUmlauts(word: String): String {
        val fixed = UMLAUT_WORDS[word.lowercase()] ?: return word
        return if (word[0].isUpperCase()) fixed.replaceFirstChar { it.uppercaseChar() } else fixed
    }

    /** Lowercase, umlauts spelled out (ä → ae, ß → ss) and accents removed, as in catalogue file names. */
    fun fold(text: String): String {
        val spelled = text
            .replace("ß", "ss").replace("ä", "ae").replace("ö", "oe").replace("ü", "ue")
            .replace("Ä", "Ae").replace("Ö", "Oe").replace("Ü", "Ue")
        return Normalizer.normalize(spelled, Normalizer.Form.NFD)
            .replace(Regex("\\p{M}+"), "")
            .lowercase()
    }

    /** Whether [book] matches every word of [query]. An empty query matches everything. */
    fun matches(book: Book, query: String): Boolean =
        fold(query).split(Regex("[^a-z0-9]+")).filter { it.isNotEmpty() }.all { it in book.searchText }

    /** Identifies a title regardless of edition and spelling, e.g. `Mein Woerter-Bilderbuch` = `Mein_Woerter_Bilderbuch`. */
    internal fun titleKey(fileName: String): String {
        val camelSplit = fileName.removeSuffix("_RL").replace(Regex("(?<=[a-z])(?=[A-Z])"), " ")
        return fold(camelSplit)
            .split(Regex("[^a-z0-9]+"))
            .filter { it.length > 1 && it !in STOPWORDS }
            .joinToString("") // without separators: "Woerterbilderbuch" = "Woerter_Bilderbuch"
    }
}
