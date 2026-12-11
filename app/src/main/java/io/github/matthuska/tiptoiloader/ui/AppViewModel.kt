package io.github.matthuska.tiptoiloader.ui

import android.app.Application
import android.content.Context
import android.net.Uri
import androidx.core.content.edit
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import io.github.matthuska.tiptoiloader.R
import io.github.matthuska.tiptoiloader.core.ArticleRef
import io.github.matthuska.tiptoiloader.core.ArticleTable
import io.github.matthuska.tiptoiloader.core.Articles
import io.github.matthuska.tiptoiloader.core.Book
import io.github.matthuska.tiptoiloader.core.Confidence
import io.github.matthuska.tiptoiloader.core.Books
import io.github.matthuska.tiptoiloader.core.PenBook
import io.github.matthuska.tiptoiloader.core.PenFileStatus
import io.github.matthuska.tiptoiloader.core.PenMatcher
import io.github.matthuska.tiptoiloader.core.PenRules
import io.github.matthuska.tiptoiloader.data.CatalogueRepository
import io.github.matthuska.tiptoiloader.data.Covers
import io.github.matthuska.tiptoiloader.data.LibraryLookup
import io.github.matthuska.tiptoiloader.data.Http
import io.github.matthuska.tiptoiloader.pen.PenConnection
import io.github.matthuska.tiptoiloader.pen.PenState
import io.github.matthuska.tiptoiloader.pen.PenStorage
import io.github.matthuska.tiptoiloader.transfer.Transfer
import io.github.matthuska.tiptoiloader.transfer.TransferQueue
import io.github.matthuska.tiptoiloader.transfer.TransferState
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

data class CatalogueUi(
    val books: List<Book> = emptyList(),
    val fetchedAt: Long? = null,
    val loading: Boolean = false,
    val error: String? = null,
)

data class PenContents(
    val books: List<PenBook> = emptyList(),
    val freeBytes: Long? = null,
    val totalBytes: Long? = null,
    val loading: Boolean = false,
    /** Why the pen couldn't be read, if it couldn't. */
    val error: String? = null,
)

/** A search result, with what the Add screen needs to know about it. */
data class SearchResult(
    val book: Book,
    val onPen: Boolean,
    /** The book's transfer if it is queued, being copied, or just finished; null otherwise. */
    val transfer: Transfer?,
    /** Being checked (size, free space) before it goes into the queue. */
    val checking: Boolean,
    /** The book's article number, for its cover; null if unknown. */
    val article: ArticleRef?,
)

/** Which book the detail page shows. */
sealed interface DetailRef {
    /** A book from the catalogue, by its file name there. */
    data class Catalogue(val fileName: String) : DetailRef

    /** A file on the pen that the catalogue doesn't know, by its name on the pen. */
    data class PenOnly(val name: String) : DetailRef
}

/** Everything the detail page shows about one book. */
data class BookDetail(
    val title: String,
    /** Null for a file on the pen that the catalogue doesn't know. */
    val book: Book?,
    /** The book as it is on the pen; null if it isn't on the pen. */
    val onPen: PenBook?,
    /** Whether it can be added, or how far along it is; null if it isn't in the catalogue. */
    val status: SearchResult?,
)

/** A scanned code that matched books in the article table. */
data class ScanMatch(val scan: Articles.Scan.Ravensburger, val books: List<Pair<Book, Confidence>>)

class AppViewModel(app: Application) : AndroidViewModel(app) {
    private val repository = CatalogueRepository(app)
    private val connection = PenConnection(app)
    private val queue = TransferQueue(app)
    private val scans = app.getSharedPreferences("scans", Context.MODE_PRIVATE)

    /** Cover pictures, shared by all screens. */
    val covers = Covers(app)

    /** Article numbers for catalogue files: the shipped table plus mappings learned from scans. */
    private val _articles = MutableStateFlow(ArticleTable.EMPTY)
    val articles: StateFlow<ArticleTable> = _articles

    /** The books a scanned code matched, shown in a sheet; null when there's nothing to show. */
    private val _scanMatch = MutableStateFlow<ScanMatch?>(null)
    val scanMatch: StateFlow<ScanMatch?> = _scanMatch

    /**
     * A scanned article number the table doesn't know. While set, the Add screen asks the user to
     * find the book, and the next book they add is remembered for this code.
     */
    private val _learning = MutableStateFlow<String?>(null)
    val learning: StateFlow<String?> = _learning

    private val _catalogue = MutableStateFlow(CatalogueUi())
    val catalogue: StateFlow<CatalogueUi> = _catalogue

    private val _penState = MutableStateFlow<PenState>(PenState.NoDevice)
    val penState: StateFlow<PenState> = _penState

    private val _pen = MutableStateFlow(PenContents())
    val pen: StateFlow<PenContents> = _pen

    val query = MutableStateFlow("")

    /**
     * Books selected on the pen screen (by file name), for deleting. Null when not selecting.
     */
    private val _selection = MutableStateFlow<Set<String>?>(null)
    val selection: StateFlow<Set<String>?> = _selection

    /** Whether books are being deleted right now. */
    private val _deleting = MutableStateFlow(false)
    val deleting: StateFlow<Boolean> = _deleting

    /** The book whose detail page is open; null when none is. */
    private val detailRef = MutableStateFlow<DetailRef?>(null)

    /** Books whose size is being checked before they go into the queue. */
    private val adding = MutableStateFlow<Set<String>>(emptySet())

    val transfers: StateFlow<List<Transfer>> = queue.transfers.stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    /** Short messages for a snackbar. */
    private val _messages = MutableSharedFlow<String>(extraBufferCapacity = 4)
    val messages: SharedFlow<String> = _messages

    val results: StateFlow<List<SearchResult>> =
        combine(combine(_catalogue, _articles, ::Pair), query, _pen, transfers, adding) { (cat, table), q, pen, queued, inFlight ->
            val onPen = pen.books.mapNotNull { it.match?.fileName }.toSet()
            // The latest transfer of each book; failed and cancelled ones show the Add button again.
            val active = queued.filter { it.isPending || it.state == TransferState.DONE }.associateBy { it.fileName }
            cat.books.asSequence()
                .filter { Books.matches(it, q) }
                .sortedWith(compareBy({ it.title.lowercase() }, { it.edition }))
                .take(MAX_RESULTS)
                .map {
                    val name = it.item.fileName
                    SearchResult(it, name in onPen, active[name], name in inFlight, table.articleFor(name))
                }
                .toList()
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    /** The detail page's book, kept up to date while it's copied or deleted; null when closed. */
    val detail: StateFlow<BookDetail?> =
        combine(detailRef, _catalogue, _pen, transfers, combine(adding, _articles, ::Pair)) { ref, cat, pen, queued, (inFlight, table) ->
            when (ref) {
                null -> null
                is DetailRef.Catalogue -> cat.books.firstOrNull { it.item.fileName == ref.fileName }?.let { book ->
                    val onPen = pen.books.firstOrNull { it.match?.fileName == ref.fileName }
                    BookDetail(book.title, book, onPen, resultFor(book, onPen != null, queued, inFlight, table))
                }
                // Gone once the file is deleted, which closes the page.
                is DetailRef.PenOnly -> pen.books.firstOrNull { it.file.name == ref.name }?.let { pb ->
                    BookDetail(Books.title(pb.file.name.removeSuffix(".gme")), null, pb, null)
                }
            }
        }.stateIn(viewModelScope, SharingStarted.Eagerly, null)

    init {
        loadCatalogue()
        viewModelScope.launch {
            val shipped = withContext(Dispatchers.IO) {
                try {
                    getApplication<Application>().assets.open("articles.tsv").use { ArticleTable.parse(it.reader().readText()) }
                } catch (e: Exception) {
                    ArticleTable.EMPTY
                }
            }
            _articles.value = shipped.plus(learned())
        }
        // Watch for the pen being plugged in, mounted or removed. Polling is simple and cheap here.
        viewModelScope.launch {
            while (true) {
                val state = withContext(Dispatchers.IO) { connection.state() }
                if (state != _penState.value) {
                    _penState.value = state
                    if (state !is PenState.Ready) {
                        _selection.value = null
                        detailRef.value = null
                    }
                    if (state is PenState.Ready) refreshPen()
                }
                delay(1000)
            }
        }
        // Re-read the pen whenever a transfer finishes.
        viewModelScope.launch {
            transfers.map { list -> list.count { it.state == TransferState.DONE } }
                .distinctUntilChanged()
                .collect { refreshPen() }
        }
    }

    fun pickerIntent() = (_penState.value as? PenState.NoAccess)?.let { connection.pickerIntent(it.volume) }

    fun onTreePicked(uri: Uri?) {
        if (uri == null) return
        if (!connection.acceptPickedTree(uri)) {
            say(R.string.msg_pick_top_folder)
            return
        }
        _penState.value = connection.state()
        refreshPen()
    }

    fun loadCatalogue(force: Boolean = false) {
        viewModelScope.launch {
            _catalogue.value = _catalogue.value.copy(loading = true, error = null)
            val cached = repository.cached()
            if (cached != null) {
                _catalogue.value = CatalogueUi(Books.fromCatalogue(cached.items), cached.fetchedAt, loading = true)
            }
            val stale = cached == null || System.currentTimeMillis() - cached.fetchedAt > CatalogueRepository.MAX_AGE_MILLIS
            if (!force && !stale) {
                _catalogue.value = _catalogue.value.copy(loading = false)
                return@launch
            }
            try {
                val fresh = repository.refresh()
                _catalogue.value = CatalogueUi(Books.fromCatalogue(fresh.items), fresh.fetchedAt)
                refreshPen() // matching depends on the catalogue
            } catch (e: Exception) {
                _catalogue.value = _catalogue.value.copy(loading = false, error = e.message ?: e.toString())
            }
        }
    }

    fun refreshPen() {
        val ready = _penState.value as? PenState.Ready ?: return
        viewModelScope.launch {
            _pen.value = _pen.value.copy(loading = true)
            val contents = withContext(Dispatchers.IO) {
                try {
                    val storage = PenStorage(getApplication(), ready.treeUri)
                    val matcher = PenMatcher(_catalogue.value.books.map { it.item })
                    val books = storage.books().map(matcher::match).sortedBy { it.file.name.lowercase() }
                    val space = storage.space()
                    PenContents(books, space?.free, space?.total)
                } catch (e: Exception) {
                    PenContents(error = e.message ?: e.toString())
                }
            }
            _pen.value = contents
            // Forget selected books that are no longer on the pen.
            _selection.value = _selection.value?.let { sel -> sel intersect contents.books.map { it.file.name }.toSet() }
        }
    }

    /** Puts [book] in the transfer queue, after checking it fits on the pen. */
    fun add(book: Book, replace: String? = null) {
        val ready = _penState.value as? PenState.Ready ?: return
        _learning.value?.let { article ->
            learn(article, book.item.fileName)
            _learning.value = null
        }
        val name = book.item.fileName
        if (name in adding.value) return
        adding.value += name
        viewModelScope.launch {
            try {
                addChecked(book, replace, ready)
            } finally {
                adding.value -= name
            }
        }
    }

    private suspend fun addChecked(book: Book, replace: String?, ready: PenState.Ready) {
        val size = try {
            withContext(Dispatchers.IO) { Http.contentLength(book.item.url) }
        } catch (e: Exception) {
            say(R.string.msg_no_network, book.title)
            return
        }
        val free = _pen.value.freeBytes
        val reserved = transfers.value.filter { it.isPending }.sumOf { it.size }
        if (free != null && replace == null && size + reserved > free) {
            say(R.string.msg_no_space, book.title)
            return
        }
        queue.add(book.title, book.item, size, ready.treeUri, replace)
    }

    fun retry(transfer: Transfer) {
        _catalogue.value.books.firstOrNull { it.item.fileName == transfer.fileName }?.let { add(it) }
    }

    /** What the Add screen shows for [book] right now (on the pen, being copied, …). */
    fun statusOf(book: Book): SearchResult = resultFor(
        book,
        _pen.value.books.any { it.match?.fileName == book.item.fileName },
        transfers.value,
        adding.value,
        _articles.value,
    )

    private fun resultFor(book: Book, onPen: Boolean, queued: List<Transfer>, inFlight: Set<String>, table: ArticleTable): SearchResult {
        val name = book.item.fileName
        val transfer = queued.lastOrNull { it.fileName == name && (it.isPending || it.state == TransferState.DONE) }
        return SearchResult(book, onPen, transfer, name in inFlight, table.articleFor(name))
    }

    fun openDetail(book: Book) {
        detailRef.value = DetailRef.Catalogue(book.item.fileName)
    }

    fun openDetail(pb: PenBook) {
        detailRef.value = pb.match?.let { DetailRef.Catalogue(it.fileName) } ?: DetailRef.PenOnly(pb.file.name)
    }

    fun closeDetail() {
        detailRef.value = null
    }

    /** Handles a code from the barcode scanner. */
    fun onScanned(raw: String) {
        when (val scan = Articles.fromBarcode(raw)) {
            Articles.Scan.Invalid -> say(R.string.scan_invalid)
            Articles.Scan.Other -> say(R.string.scan_not_tiptoi)
            is Articles.Scan.Ravensburger -> {
                val byFile = _catalogue.value.books.associateBy { it.item.fileName }
                val books = _articles.value.filesFor(scan.article).mapNotNull { (file, c) -> byFile[file]?.let { it to c } }
                if (books.isNotEmpty()) _scanMatch.value = ScanMatch(scan, books) else searchForScan(scan)
            }
        }
    }

    fun onScanFailed(unavailable: Boolean) {
        say(if (unavailable) R.string.scan_unavailable else R.string.scan_failed)
    }

    /** The user says the scanned book isn't the one shown: search for it instead. */
    fun scanNotThis() {
        val match = _scanMatch.value ?: return
        _scanMatch.value = null
        searchForScan(match.scan)
    }

    fun dismissScan() {
        _scanMatch.value = null
    }

    /** Stops remembering the next added book for a scanned code. */
    fun stopLearning() {
        _learning.value = null
    }

    /**
     * For a code the table doesn't know: asks the German National Library for the title, searches
     * the book list for it, and remembers the book the user adds next.
     */
    private fun searchForScan(scan: Articles.Scan.Ravensburger) {
        _learning.value = scan.article
        viewModelScope.launch {
            val title = withContext(Dispatchers.IO) { LibraryLookup.title(scan.code) }?.let(Articles::searchTitle)
            if (title.isNullOrBlank()) {
                say(R.string.scan_unknown)
            } else {
                query.value = title
            }
        }
    }

    private fun learned(): Map<String, String> =
        scans.all.mapNotNull { (article, file) -> (file as? String)?.let { article to it } }.toMap()

    private fun learn(article: String, fileName: String) {
        scans.edit { putString(article, fileName) }
        _articles.value = _articles.value.plus(mapOf(article to fileName))
    }

    /** The title to show for a book on the pen: from the book list, or made from its file name. */
    fun titleOf(pb: PenBook): String =
        pb.match?.let { m -> _catalogue.value.books.firstOrNull { it.item.fileName == m.fileName }?.title }
            ?: Books.title(pb.file.name.removeSuffix(".gme"))

    /** Starts selecting books to delete, optionally with [first] already selected. */
    fun startSelection(first: String? = null) {
        _selection.value = setOfNotNull(first?.takeIf(PenRules::isDeletableBook))
    }

    fun toggleSelected(name: String) {
        val current = _selection.value ?: return
        if (!PenRules.isDeletableBook(name)) return
        _selection.value = if (name in current) current - name else current + name
    }

    fun endSelection() {
        _selection.value = null
    }

    /** The selected books, as they are on the pen now. */
    fun selectedBooks(): List<PenBook> {
        val names = _selection.value ?: return emptyList()
        return _pen.value.books.filter { it.file.name in names }
    }

    /**
     * Deletes the selected books from the pen. Not while books are being copied: a delete
     * shouldn't race a copy on the same small drive, and freed space is easier to reason about.
     */
    fun deleteSelected() = deleteBooks(selectedBooks())

    /** Deletes one book from the pen (from its detail page). */
    fun deleteFromPen(pb: PenBook) = deleteBooks(listOf(pb))

    private fun deleteBooks(books: List<PenBook>) {
        val ready = _penState.value as? PenState.Ready ?: return
        if (books.isEmpty()) return
        if (transfers.value.any { it.isPending }) {
            say(R.string.msg_delete_busy)
            return
        }
        viewModelScope.launch {
            _deleting.value = true
            var deleted = 0
            withContext(Dispatchers.IO) {
                val storage = PenStorage(getApplication(), ready.treeUri)
                for (pb in books) {
                    try {
                        storage.deleteBook(pb.file.name)
                        deleted++
                    } catch (e: Exception) {
                        // Reported below as a count; the pen list shows what's still there.
                    }
                }
            }
            _deleting.value = false
            _selection.value = null
            refreshPen()
            val failed = books.size - deleted
            val app = getApplication<Application>()
            _messages.tryEmit(
                if (failed == 0) {
                    app.resources.getQuantityString(R.plurals.msg_deleted, deleted, deleted)
                } else {
                    app.resources.getQuantityString(R.plurals.msg_delete_failed, failed, failed)
                },
            )
        }
    }

    /** Queues the newer version of one outdated book on the pen. */
    fun update(pb: PenBook) {
        val book = _catalogue.value.books.firstOrNull { it.item.fileName == pb.match?.fileName } ?: return
        add(book, replace = pb.file.name)
    }

    /** Queues a newer version of every outdated book on the pen. */
    fun updateAll() {
        val books = _catalogue.value.books.associateBy { it.item.fileName }
        for (pb in _pen.value.books.filter { it.status == PenFileStatus.OUTDATED }) {
            books[pb.match!!.fileName]?.let { add(it, replace = pb.file.name) }
        }
    }

    fun cancelWaiting() = queue.cancelWaiting(transfers.value)

    fun cancelFrom(transfer: Transfer) = queue.cancelFrom(transfer)

    fun clearFinished() {
        viewModelScope.launch { queue.clearFinished() }
    }

    private fun say(res: Int, vararg args: Any) {
        _messages.tryEmit(getApplication<Application>().getString(res, *args))
    }

    private companion object {
        const val MAX_RESULTS = 200
    }
}
