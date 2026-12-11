package io.github.matthuska.tiptoiloader.data

import java.net.URLEncoder

/**
 * Looks up a scanned ISBN/EAN in the German National Library's catalogue, to get a title to search
 * for when the article table doesn't know the code. Free and without an API key.
 */
object LibraryLookup {
    /** The title for [code], or null if the library doesn't know it or can't be reached. */
    fun title(code: String): String? = try {
        val query = URLEncoder.encode("num=$code", "UTF-8")
        val url = "https://services.dnb.de/sru/dnb?version=1.1&operation=searchRetrieve&query=$query" +
            "&recordSchema=MARC21-xml&maximumRecords=1"
        Http.get(url).use { response ->
            if (!response.isSuccessful) null else titleFromMarc(response.body.string())
        }
    } catch (e: Exception) {
        null
    }

    /** The main title (MARC field 245, subfield a) from a MARC21-xml response. */
    internal fun titleFromMarc(xml: String): String? {
        val field = Regex("""<datafield[^>]*tag="245"[^>]*>(.*?)</datafield>""", RegexOption.DOT_MATCHES_ALL).find(xml) ?: return null
        val a = Regex("""<subfield code="a">(.*?)</subfield>""", RegexOption.DOT_MATCHES_ALL).find(field.groupValues[1]) ?: return null
        return a.groupValues[1]
            .replace("&amp;", "&").replace("&lt;", "<").replace("&gt;", ">").replace("&quot;", "\"").replace("&apos;", "'")
            .trim()
            .ifEmpty { null }
    }
}
