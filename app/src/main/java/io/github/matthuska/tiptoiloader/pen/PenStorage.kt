package io.github.matthuska.tiptoiloader.pen

import android.content.ContentResolver
import android.content.Context
import android.net.Uri
import android.os.ParcelFileDescriptor
import android.provider.DocumentsContract
import android.provider.DocumentsContract.Document
import android.system.Os
import io.github.matthuska.tiptoiloader.core.GmeHeader
import io.github.matthuska.tiptoiloader.core.PenFile
import io.github.matthuska.tiptoiloader.core.PenRules
import java.io.File
import java.io.IOException

/**
 * Reads and writes the top level of the pen through the Storage Access Framework.
 * Only touches `.gme` files (and our own `.gme.part` temporary files); see docs/findings.md,
 * section 4, for the pen's other files that must be left alone.
 */
class PenStorage(context: Context, private val treeUri: Uri) {
    private val resolver: ContentResolver = context.contentResolver
    private val rootDocId = DocumentsContract.getTreeDocumentId(treeUri)
    private val rootUri = DocumentsContract.buildDocumentUriUsingTree(treeUri, rootDocId)

    private data class Entry(val docId: String, val name: String, val size: Long, val modified: Long?)

    /** Whether the pen is still there and readable. */
    fun isAvailable(): Boolean = runCatching { children().let { true } }.getOrDefault(false)

    /** The `.gme` books at the top level, with their headers. */
    fun books(): List<PenFile> =
        children().filter { it.name.endsWith(".gme", ignoreCase = true) }.map {
            PenFile(it.name, it.size, runCatching { readHeader(docUri(it.docId)) }.getOrNull(), it.modified)
        }

    /**
     * Deletes the book [name] from the top level of the pen. Refuses anything that isn't a book
     * (see [PenRules.isDeletableBook]), so the pen's own files can't be deleted by mistake.
     */
    fun deleteBook(name: String) {
        require(PenRules.isDeletableBook(name)) { "$name is not a book" }
        val entry = children().firstOrNull { it.name == name } ?: return // already gone
        delete(entry.docId)
        if (children().any { it.name == name }) throw IOException("Couldn't delete $name")
    }

    /** Free and total space on the pen, in bytes. */
    data class Space(val free: Long, val total: Long)

    /**
     * Free and total space on the pen, or null if it can't be found out.
     *
     * Android only lets the system's own file manager ask a storage provider for free space,
     * so instead this opens a file on the pen (read-only) and asks the file system it lives on.
     */
    fun space(): Space? = try {
        val files = children()
        val probe = files.firstOrNull { it.name.endsWith(".gme", ignoreCase = true) } ?: files.firstOrNull()
        probe?.let { entry ->
            resolver.openFileDescriptor(docUri(entry.docId), "r")?.use { pfd ->
                val st = Os.fstatvfs(pfd.fileDescriptor)
                Space(free = st.f_bavail * st.f_frsize, total = st.f_blocks * st.f_frsize)
            }
        }
    } catch (_: Exception) {
        null // free space is only used for warnings; a copy fails cleanly if the pen is full
    }

    /**
     * Copies [source] onto the pen as [name], safely:
     * 1. write `<name>.part` and force it onto the pen with fsync,
     * 2. check its size and header,
     * 3. delete [replace] (the outdated copy of this book), if given,
     * 4. rename `<name>.part` to [name].
     * If anything fails, the `.part` file is removed and the pen is left as it was.
     */
    fun writeBook(source: File, name: String, expectedProductId: Int, replace: String?, onProgress: (Long) -> Unit) {
        val partName = "$name.part"
        val existing = children()
        existing.firstOrNull { it.name == partName }?.let { delete(it.docId) } // left over from an interrupted copy
        if (existing.any { it.name == name } && replace != name) throw IOException("$name is already on the pen")

        val partUri = DocumentsContract.createDocument(resolver, rootUri, "application/octet-stream", partName)
            ?: throw IOException("Couldn't create a file on the pen")
        try {
            resolver.openFileDescriptor(partUri, "w")?.let { pfd ->
                ParcelFileDescriptor.AutoCloseOutputStream(pfd).use { out ->
                    source.inputStream().use { input ->
                        val buffer = ByteArray(256 * 1024)
                        var done = 0L
                        while (true) {
                            val n = input.read(buffer)
                            if (n < 0) break
                            out.write(buffer, 0, n)
                            done += n
                            onProgress(done)
                        }
                    }
                    out.flush()
                    out.fd.sync() // fsync: the data is on the pen, not just in a cache
                }
            } ?: throw IOException("Couldn't open the file on the pen")

            val written = children().firstOrNull { it.name == partName }
                ?: throw IOException("The copied file disappeared")
            if (written.size != source.length()) {
                throw IOException("Copy is incomplete (${written.size} of ${source.length()} bytes)")
            }
            if (readHeader(partUri)?.productId != expectedProductId) throw IOException("The copied file is damaged")

            if (replace != null) {
                children().firstOrNull { it.name == replace }?.let { delete(it.docId) }
            }
            DocumentsContract.renameDocument(resolver, partUri, name)
            if (children().none { it.name == name }) throw IOException("Couldn't rename the file on the pen")
        } catch (e: Exception) {
            try {
                DocumentsContract.deleteDocument(resolver, partUri)
            } catch (_: Exception) {
                // The pen may be gone; a leftover .part file is cleaned up on the next copy.
            }
            throw e
        }
    }

    private fun children(): List<Entry> {
        val uri = DocumentsContract.buildChildDocumentsUriUsingTree(treeUri, rootDocId)
        val cols = arrayOf(Document.COLUMN_DOCUMENT_ID, Document.COLUMN_DISPLAY_NAME, Document.COLUMN_SIZE, Document.COLUMN_MIME_TYPE, Document.COLUMN_LAST_MODIFIED)
        val out = mutableListOf<Entry>()
        resolver.query(uri, cols, null, null, null)?.use { c ->
            while (c.moveToNext()) {
                if (c.getString(3) == Document.MIME_TYPE_DIR) continue
                out += Entry(c.getString(0), c.getString(1), if (c.isNull(2)) 0 else c.getLong(2), if (c.isNull(4)) null else c.getLong(4))
            }
        } ?: throw IOException("The pen can't be read")
        return out
    }

    private fun docUri(docId: String) = DocumentsContract.buildDocumentUriUsingTree(treeUri, docId)

    private fun delete(docId: String) {
        if (!DocumentsContract.deleteDocument(resolver, docUri(docId))) throw IOException("Couldn't delete a file on the pen")
    }

    private fun readHeader(uri: Uri): GmeHeader? =
        resolver.openInputStream(uri)?.use { GmeHeader.parse(it.readUpTo(GmeHeader.SIZE)) }
}

/** Reads up to [n] bytes (InputStream.readNBytes needs Android 13). */
internal fun java.io.InputStream.readUpTo(n: Int): ByteArray {
    val buf = ByteArray(n)
    var off = 0
    while (off < n) {
        val r = read(buf, off, n - off)
        if (r < 0) break
        off += r
    }
    return buf.copyOf(off)
}
