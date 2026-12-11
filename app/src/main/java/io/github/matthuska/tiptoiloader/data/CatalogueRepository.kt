package io.github.matthuska.tiptoiloader.data

import android.content.Context
import io.github.matthuska.tiptoiloader.core.CATALOGUE_CHARSET
import io.github.matthuska.tiptoiloader.core.CATALOGUE_URL
import io.github.matthuska.tiptoiloader.core.CatalogueItem
import io.github.matthuska.tiptoiloader.core.CatalogueParser
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException

data class Catalogue(val items: List<CatalogueItem>, val fetchedAt: Long)

/** Downloads the catalogue and keeps the last good copy in app storage. */
class CatalogueRepository(context: Context) {
    private val cacheFile = File(context.filesDir, "tiptoi.csv")

    /** The cached catalogue, or null if it has never been downloaded. */
    suspend fun cached(): Catalogue? = withContext(Dispatchers.IO) {
        if (!cacheFile.exists()) return@withContext null
        runCatching {
            Catalogue(CatalogueParser.parse(cacheFile.readText(CATALOGUE_CHARSET)), cacheFile.lastModified())
        }.getOrNull()
    }

    /** Downloads the catalogue. Only replaces the cached copy if the new one parses. */
    suspend fun refresh(): Catalogue = withContext(Dispatchers.IO) {
        val bytes = Http.get(CATALOGUE_URL).use { response ->
            if (!response.isSuccessful) throw IOException("Catalogue download failed: HTTP ${response.code}")
            response.body.bytes()
        }
        val items = CatalogueParser.parse(String(bytes, CATALOGUE_CHARSET))
        if (items.isEmpty()) throw IOException("The downloaded catalogue is empty")
        val tmp = File(cacheFile.path + ".tmp")
        tmp.writeBytes(bytes)
        if (!tmp.renameTo(cacheFile)) throw IOException("Couldn't save the catalogue")
        Catalogue(items, cacheFile.lastModified())
    }

    companion object {
        /** Refresh automatically when the cached copy is older than this. */
        const val MAX_AGE_MILLIS = 3L * 24 * 60 * 60 * 1000
    }
}
