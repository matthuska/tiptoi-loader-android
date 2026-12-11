package io.github.matthuska.tiptoiloader.data

import android.content.Context
import android.graphics.BitmapFactory
import android.util.LruCache
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import io.github.matthuska.tiptoiloader.core.Articles
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File
import java.util.concurrent.ConcurrentHashMap

/**
 * Cover pictures from Ravensburger's image server, cached on the phone. For unknown article
 * numbers the server answers with a small SVG placeholder; that's remembered as "no cover".
 */
class Covers(context: Context) {
    private val dir = File(context.cacheDir, "covers").apply { mkdirs() }
    private val memory = LruCache<String, ImageBitmap>(MEMORY_ITEMS)
    /** Full-size covers for the detail page: few, and much larger. */
    private val memoryFull = LruCache<String, ImageBitmap>(MEMORY_FULL_ITEMS)
    private val locks = ConcurrentHashMap<String, Mutex>()

    /**
     * The cover for [article], or null if there is none or it can't be loaded right now. List
     * thumbnails are scaled down; [full] gives the picture at its full size (520 × 445).
     */
    suspend fun load(article: String, full: Boolean = false): ImageBitmap? {
        val cache = if (full) memoryFull else memory
        cache.get(article)?.let { return it }
        // One download per article, even if several list items ask at once.
        return locks.getOrPut(article) { Mutex() }.withLock {
            cache.get(article) ?: withContext(Dispatchers.IO) { loadFromDiskOrNetwork(article, full) }?.also { cache.put(article, it) }
        }
    }

    private fun loadFromDiskOrNetwork(article: String, full: Boolean): ImageBitmap? {
        val file = File(dir, "$article.webp")
        val none = File(dir, "$article.none")
        if (none.exists() && System.currentTimeMillis() - none.lastModified() < RETRY_MISSING_MILLIS) return null
        if (!file.exists()) {
            try {
                Http.get(Articles.coverUrl(article)).use { response ->
                    val type = response.header("Content-Type").orEmpty()
                    val bytes = if (response.isSuccessful) response.body.bytes() else return null
                    if (type.contains("svg") || bytes.size < MIN_REAL_IMAGE_BYTES) {
                        none.writeText("")
                        return null
                    }
                    val part = File(dir, "$article.webp.part")
                    part.writeBytes(bytes)
                    part.renameTo(file)
                }
            } catch (e: Exception) {
                return null // offline: try again next time
            }
        }
        return decode(file, full)
    }

    /** Decodes [file], scaled down to roughly the size a list shows it at unless [full]. */
    private fun decode(file: File, full: Boolean): ImageBitmap? {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(file.path, bounds)
        if (bounds.outHeight <= 0) {
            file.delete() // damaged; fetch again next time
            return null
        }
        var sample = 1
        while (!full && bounds.outHeight / (sample * 2) >= TARGET_HEIGHT_PX) sample *= 2
        return BitmapFactory.decodeFile(file.path, BitmapFactory.Options().apply { inSampleSize = sample })?.asImageBitmap()
    }

    private companion object {
        const val MEMORY_ITEMS = 120
        const val MEMORY_FULL_ITEMS = 4
        const val TARGET_HEIGHT_PX = 220
        const val MIN_REAL_IMAGE_BYTES = 2000
        const val RETRY_MISSING_MILLIS = 30L * 24 * 60 * 60 * 1000
    }
}
