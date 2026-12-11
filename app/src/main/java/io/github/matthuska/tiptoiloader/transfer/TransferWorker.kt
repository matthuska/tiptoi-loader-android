package io.github.matthuska.tiptoiloader.transfer

import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.content.pm.ServiceInfo
import android.net.Uri
import androidx.core.app.NotificationCompat
import androidx.work.CoroutineWorker
import androidx.work.ForegroundInfo
import androidx.work.WorkerParameters
import androidx.work.workDataOf
import io.github.matthuska.tiptoiloader.R
import io.github.matthuska.tiptoiloader.core.GmeHeader
import io.github.matthuska.tiptoiloader.data.Http
import io.github.matthuska.tiptoiloader.pen.PenStorage
import io.github.matthuska.tiptoiloader.pen.readUpTo
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException

/**
 * Transfers one book: download → check → copy to the pen → check.
 *
 * WorkManager runs these one after another (see [TransferQueue]). A failed book reports
 * "failed" as its result instead of failing the work, because in a WorkManager chain a failed
 * step would also fail every book queued after it. The only time a worker asks to be retried is
 * when the pen is gone: that pauses the whole queue until the pen is back.
 */
class TransferWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    private val notifications = context.getSystemService(NotificationManager::class.java)

    override suspend fun doWork(): Result = withContext(Dispatchers.IO) {
        val title = inputData.getString(KEY_TITLE).orEmpty()
        val url = inputData.getString(KEY_URL)!!
        val penName = inputData.getString(KEY_PEN_NAME)!!
        val productId = inputData.getInt(KEY_PRODUCT_ID, -1)
        val size = inputData.getLong(KEY_SIZE, -1)
        val replace = inputData.getString(KEY_REPLACE)
        val pen = PenStorage(applicationContext, Uri.parse(inputData.getString(KEY_TREE_URI)))

        // Running as a foreground service keeps Android from stopping a long copy in the background.
        // Android 12+ refuses this if the app isn't visible (e.g. the queue resumed on its own when
        // the pen came back); the copy then still runs, just without that protection.
        try {
            setForeground(foregroundInfo(title, null))
        } catch (e: IllegalStateException) {
            // ForegroundServiceStartNotAllowedException is an IllegalStateException.
        }

        if (!pen.isAvailable()) return@withContext waitForPen()

        val download = File(applicationContext.cacheDir, "downloads/$productId-$penName")
        var keepDownload = false
        var reason = REASON_DOWNLOAD // what went wrong, if something does: which step we're at
        try {
            if (download.length() != size) downloadTo(download, url, size, title)
            reason = REASON_BAD_DOWNLOAD
            val header = download.inputStream().use { GmeHeader.parse(it.readUpTo(GmeHeader.SIZE)) }
            if (header?.productId != productId) throw IOException("The downloaded file isn't the expected book")

            reason = REASON_NO_SPACE
            val free = pen.space()?.free
            if (free != null && free < size + SPACE_MARGIN) throw IOException("Not enough space on the pen")

            reason = REASON_PEN

            var lastReported = -1L
            pen.writeBook(download, penName, productId, replace) { done ->
                val step = done * 50 / size // report every 2 %
                if (step != lastReported) {
                    lastReported = step
                    progress(PHASE_COPY, done, size, title)
                }
            }
            Result.success(workDataOf(KEY_RESULT to RESULT_DONE))
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (!pen.isAvailable()) {
                keepDownload = true // no need to download again when the pen is back
                waitForPen()
            } else {
                Result.success(workDataOf(KEY_RESULT to RESULT_FAILED, KEY_REASON to reason, KEY_MESSAGE to (e.message ?: e.toString())))
            }
        } finally {
            if (!keepDownload) download.delete()
        }
    }

    private fun waitForPen(): Result =
        if (runAttemptCount < MAX_PEN_WAITS) {
            Result.retry()
        } else {
            Result.success(workDataOf(KEY_RESULT to RESULT_FAILED, KEY_REASON to REASON_PEN_MISSING, KEY_MESSAGE to "The pen wasn't connected"))
        }

    private fun downloadTo(target: File, url: String, size: Long, title: String) {
        target.parentFile!!.mkdirs()
        val part = File(target.path + ".part")
        Http.get(url).use { response ->
            if (!response.isSuccessful) throw IOException("Download failed: HTTP ${response.code}")
            response.body.byteStream().use { input ->
                part.outputStream().use { out ->
                    val buffer = ByteArray(256 * 1024)
                    var done = 0L
                    var lastReported = -1L
                    while (true) {
                        if (isStopped) throw CancellationException()
                        val n = input.read(buffer)
                        if (n < 0) break
                        out.write(buffer, 0, n)
                        done += n
                        val step = done * 50 / size
                        if (step != lastReported) {
                            lastReported = step
                            progress(PHASE_DOWNLOAD, done, size, title)
                        }
                    }
                }
            }
        }
        if (part.length() != size) {
            part.delete()
            throw IOException("Download incomplete (${part.length()} of $size bytes)")
        }
        if (!part.renameTo(target)) throw IOException("Couldn't save the download")
    }

    private fun progress(phase: String, done: Long, total: Long, title: String) {
        setProgressAsync(workDataOf(KEY_PHASE to phase, KEY_DONE to done, KEY_TOTAL to total))
        notifications.notify(NOTIFICATION_ID, notification(title, (done * 100 / total).toInt(), phase))
    }

    private fun foregroundInfo(title: String, percent: Int?) =
        ForegroundInfo(NOTIFICATION_ID, notification(title, percent, PHASE_DOWNLOAD), ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC)

    private fun notification(title: String, percent: Int?, phase: String): android.app.Notification {
        if (notifications.getNotificationChannel(CHANNEL_ID) == null) {
            val name = applicationContext.getString(R.string.notification_channel)
            notifications.createNotificationChannel(NotificationChannel(CHANNEL_ID, name, NotificationManager.IMPORTANCE_LOW))
        }
        val text = applicationContext.getString(
            if (phase == PHASE_COPY) R.string.notification_copying else R.string.notification_downloading,
        )
        return NotificationCompat.Builder(applicationContext, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.stat_sys_download)
            .setContentTitle(title)
            .setContentText(text)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setProgress(100, percent ?: 0, percent == null)
            .build()
    }

    companion object {
        const val KEY_TITLE = "title"
        const val KEY_URL = "url"
        const val KEY_PEN_NAME = "penName"
        const val KEY_PRODUCT_ID = "productId"
        const val KEY_SIZE = "size"
        const val KEY_REPLACE = "replace"
        const val KEY_TREE_URI = "treeUri"

        const val KEY_RESULT = "result"
        const val KEY_MESSAGE = "message"
        const val KEY_REASON = "reason"
        const val REASON_DOWNLOAD = "download"
        const val REASON_BAD_DOWNLOAD = "bad_download"
        const val REASON_NO_SPACE = "no_space"
        const val REASON_PEN = "pen"
        const val REASON_PEN_MISSING = "pen_missing"
        const val RESULT_DONE = "done"
        const val RESULT_FAILED = "failed"

        const val KEY_PHASE = "phase"
        const val KEY_DONE = "done"
        const val KEY_TOTAL = "total"
        const val PHASE_DOWNLOAD = "download"
        const val PHASE_COPY = "copy"

        /** With a 15 s backoff, the queue waits about 10 minutes for the pen before giving up on a book. */
        const val MAX_PEN_WAITS = 40
        private const val SPACE_MARGIN = 1L shl 20
        private const val CHANNEL_ID = "transfers"
        private const val NOTIFICATION_ID = 1
    }
}
