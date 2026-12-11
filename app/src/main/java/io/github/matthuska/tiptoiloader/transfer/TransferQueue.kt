package io.github.matthuska.tiptoiloader.transfer

import android.content.Context
import android.net.Uri
import androidx.core.content.edit
import androidx.work.BackoffPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkInfo
import androidx.work.WorkManager
import androidx.work.workDataOf
import io.github.matthuska.tiptoiloader.core.CatalogueItem
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import java.util.UUID
import java.util.concurrent.TimeUnit

enum class TransferState { WAITING, PAUSED, DOWNLOADING, COPYING, DONE, FAILED, CANCELLED }

data class Transfer(
    val id: UUID,
    val title: String,
    /** The catalogue file name (without `.gme`). */
    val fileName: String,
    val size: Long,
    val state: TransferState,
    /** 0..1 while downloading or copying. */
    val progress: Float,
    /** Why it failed: one of TransferWorker's REASON_ values, or null if unknown. */
    val reason: String?,
    /** The technical details of a failure. */
    val message: String?,
) {
    val isPending: Boolean get() = state in setOf(TransferState.WAITING, TransferState.PAUSED, TransferState.DOWNLOADING, TransferState.COPYING)
}

/**
 * The transfer queue: one WorkManager "unique work" chain, so books are transferred strictly
 * one at a time, in the order they were added, and the queue survives the app being closed.
 */
class TransferQueue(context: Context) {
    private val workManager = WorkManager.getInstance(context)
    private val prefs = context.getSharedPreferences("transfers", Context.MODE_PRIVATE)

    /**
     * Finished transfers the user cleared from the list. WorkManager can only forget (prune) a
     * finished book once every book queued after it has finished, so the list hides them itself.
     */
    private val hidden = MutableStateFlow(prefs.getStringSet(KEY_HIDDEN, emptySet())!!.toSet())

    fun add(title: String, item: CatalogueItem, size: Long, treeUri: Uri, replace: String? = null) {
        val request = OneTimeWorkRequestBuilder<TransferWorker>()
            .setInputData(
                workDataOf(
                    TransferWorker.KEY_TITLE to title,
                    TransferWorker.KEY_URL to item.url,
                    TransferWorker.KEY_PEN_NAME to item.penFileName,
                    TransferWorker.KEY_PRODUCT_ID to item.productId,
                    TransferWorker.KEY_SIZE to size,
                    TransferWorker.KEY_REPLACE to replace,
                    TransferWorker.KEY_TREE_URI to treeUri.toString(),
                ),
            )
            .setBackoffCriteria(BackoffPolicy.LINEAR, 15, TimeUnit.SECONDS)
            // WorkInfo doesn't expose the input data, so the details the UI needs go in tags.
            .addTag(TAG)
            .addTag("$TAG_SEQ${System.currentTimeMillis()}")
            .addTag("$TAG_TITLE$title")
            .addTag("$TAG_FILE${item.fileName}")
            .addTag("$TAG_SIZE$size")
            .build()
        // APPEND_OR_REPLACE: run after everything already queued; start a fresh chain if the old one ended.
        workManager.enqueueUniqueWork(UNIQUE_NAME, ExistingWorkPolicy.APPEND_OR_REPLACE, request)
    }

    /**
     * The transfers to show, in the order they were added. Leaves out the ones the user cleared,
     * and failed or cancelled ones that were added again later (the newer attempt replaces them).
     */
    val transfers: Flow<List<Transfer>> =
        combine(workManager.getWorkInfosForUniqueWorkFlow(UNIQUE_NAME), hidden) { infos, hiddenIds ->
            val all = infos.sortedBy { it.tag(TAG_SEQ)?.toLongOrNull() ?: 0 }.map(::toTransfer)
            all.filterIndexed { i, t ->
                t.id.toString() !in hiddenIds &&
                    !(t.state in RETRYABLE && all.drop(i + 1).any { it.fileName == t.fileName })
            }
        }

    /** Cancels every book that hasn't started yet. The current one finishes normally. */
    fun cancelWaiting(transfers: List<Transfer>) {
        // Cancelling a book in the chain also cancels all books after it.
        transfers.firstOrNull { it.state == TransferState.WAITING }?.let { workManager.cancelWorkById(it.id) }
    }

    /** Cancels one waiting book and everything queued after it (a WorkManager chain can't skip a step). */
    fun cancelFrom(transfer: Transfer) {
        workManager.cancelWorkById(transfer.id)
    }

    /** Removes finished books from the list, also while others are still being copied. */
    suspend fun clearFinished() {
        val infos = workManager.getWorkInfosForUniqueWorkFlow(UNIQUE_NAME).first()
        val existing = infos.map { it.id.toString() }.toSet()
        val finished = infos.filter { it.state.isFinished }.map { it.id.toString() }
        // Keep only ids WorkManager still knows, so the set doesn't grow forever.
        val updated = (hidden.value intersect existing) + finished
        prefs.edit { putStringSet(KEY_HIDDEN, updated) }
        hidden.value = updated
        workManager.pruneWork()
    }

    private fun toTransfer(info: WorkInfo): Transfer {
        val phase = info.progress.getString(TransferWorker.KEY_PHASE)
        val done = info.progress.getLong(TransferWorker.KEY_DONE, 0)
        val total = info.progress.getLong(TransferWorker.KEY_TOTAL, 0)
        val result = info.outputData.getString(TransferWorker.KEY_RESULT)
        val state = when (info.state) {
            WorkInfo.State.ENQUEUED -> if (info.runAttemptCount > 0) TransferState.PAUSED else TransferState.WAITING
            WorkInfo.State.BLOCKED -> TransferState.WAITING
            WorkInfo.State.RUNNING -> if (phase == TransferWorker.PHASE_COPY) TransferState.COPYING else TransferState.DOWNLOADING
            WorkInfo.State.SUCCEEDED -> if (result == TransferWorker.RESULT_DONE) TransferState.DONE else TransferState.FAILED
            WorkInfo.State.FAILED -> TransferState.FAILED
            WorkInfo.State.CANCELLED -> TransferState.CANCELLED
        }
        return Transfer(
            id = info.id,
            title = info.tag(TAG_TITLE).orEmpty(),
            fileName = info.tag(TAG_FILE).orEmpty(),
            size = info.tag(TAG_SIZE)?.toLongOrNull() ?: 0,
            state = state,
            progress = if (total > 0) done.toFloat() / total else 0f,
            reason = info.outputData.getString(TransferWorker.KEY_REASON),
            message = info.outputData.getString(TransferWorker.KEY_MESSAGE),
        )
    }

    private fun WorkInfo.tag(prefix: String): String? = tags.firstOrNull { it.startsWith(prefix) }?.removePrefix(prefix)

    private companion object {
        const val UNIQUE_NAME = "pen-transfers"
        const val KEY_HIDDEN = "hidden"
        val RETRYABLE = setOf(TransferState.FAILED, TransferState.CANCELLED)
        const val TAG = "transfer"
        const val TAG_SEQ = "seq:"
        const val TAG_TITLE = "title:"
        const val TAG_FILE = "file:"
        const val TAG_SIZE = "size:"
    }
}
