package io.github.matthuska.tiptoiloader.ui

import android.text.format.DateUtils
import android.text.format.Formatter
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import io.github.matthuska.tiptoiloader.R
import io.github.matthuska.tiptoiloader.core.ArticleRef
import io.github.matthuska.tiptoiloader.core.Book
import io.github.matthuska.tiptoiloader.core.Confidence
import io.github.matthuska.tiptoiloader.core.Edition
import io.github.matthuska.tiptoiloader.core.PenBook
import io.github.matthuska.tiptoiloader.core.PenFileStatus
import io.github.matthuska.tiptoiloader.core.PenRules
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle

/**
 * One book: a large cover, what can be done with it (add, update, delete), and a few facts the
 * app already has. Nothing extra is downloaded for this page apart from the full-size cover.
 */
@Composable
fun DetailScreen(
    detail: BookDetail,
    onAdd: (Book) -> Unit,
    onUpdate: (PenBook) -> Unit,
    onDelete: (PenBook) -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val book = detail.book
    val pb = detail.onPen
    val article = detail.status?.article
    var confirmDelete by rememberSaveable { mutableStateOf(false) }

    Box(modifier.fillMaxSize().verticalScroll(rememberScrollState()), contentAlignment = Alignment.TopCenter) {
        Column(Modifier.widthIn(max = 560.dp).padding(horizontal = 24.dp, vertical = 8.dp)) {
            LargeCover(detail.title, book?.edition, article)
            if (article?.confidence == Confidence.LIKELY) {
                Row(Modifier.padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        painterResource(R.drawable.ic_help),
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(16.dp),
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(
                        stringResource(R.string.cover_uncertain),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            Spacer(Modifier.height(20.dp))
            Text(detail.title, style = MaterialTheme.typography.headlineSmall)
            book?.let { EditionLabel(it.edition, Modifier.padding(top = 4.dp)) }

            Spacer(Modifier.height(20.dp))
            Actions(detail, onAdd = onAdd, onUpdate = { pb?.let(onUpdate) }, onDelete = { confirmDelete = true })

            Spacer(Modifier.height(24.dp))
            SectionHeader(stringResource(R.string.detail_section))
            Surface(
                color = MaterialTheme.colorScheme.surfaceContainer,
                shape = MaterialTheme.shapes.extraLarge,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(Modifier.padding(vertical = 8.dp)) {
                    if (pb != null) {
                        Fact(
                            stringResource(R.string.detail_on_pen),
                            stringResource(R.string.status_with_size, penStatusText(pb.status), Formatter.formatShortFileSize(context, pb.file.size)),
                        )
                        pb.file.modified?.let { Fact(stringResource(R.string.detail_added), addedText(it)) }
                    }
                    book?.let { Fact(stringResource(R.string.detail_version), versionText(it.item.version)) }
                    article?.let {
                        Fact(
                            stringResource(R.string.detail_article),
                            if (it.confidence == Confidence.LIKELY) stringResource(R.string.detail_article_likely, it.article) else it.article,
                        )
                    }
                    (book?.item?.productId ?: pb?.file?.header?.productId)?.let {
                        Fact(stringResource(R.string.detail_product_id), it.toString())
                    }
                    Fact(stringResource(R.string.detail_file), pb?.file?.name ?: book!!.item.penFileName)
                }
            }
            Spacer(Modifier.height(16.dp))
        }
    }

    if (confirmDelete && pb != null) {
        DeleteDialog(
            books = listOf(pb),
            titleOf = { detail.title },
            onConfirm = { confirmDelete = false; onDelete(pb) },
            onDismiss = { confirmDelete = false },
        )
    }
}

/** Add, or progress while it's being added; Update and Delete once it's on the pen. */
@Composable
private fun Actions(detail: BookDetail, onAdd: (Book) -> Unit, onUpdate: () -> Unit, onDelete: () -> Unit) {
    val status = detail.status
    val pb = detail.onPen
    val canAdd = status != null && !status.onPen && status.transfer == null && !status.checking
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        when {
            canAdd -> Button(
                onClick = { onAdd(status!!.book) },
                contentPadding = ButtonDefaults.ButtonWithIconContentPadding,
                modifier = Modifier.fillMaxWidth().height(48.dp),
            ) {
                Icon(painterResource(R.drawable.ic_add), contentDescription = null, modifier = Modifier.size(ButtonDefaults.IconSize))
                Spacer(Modifier.width(ButtonDefaults.IconSpacing))
                Text(stringResource(R.string.detail_add))
            }
            // Being added, or on the pen: the same label as in the search results.
            status != null -> ResultAction(status, onAdd)
        }
        if (pb != null) {
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                if (pb.status == PenFileStatus.OUTDATED) {
                    FilledTonalButton(onClick = onUpdate, contentPadding = ButtonDefaults.ButtonWithIconContentPadding) {
                        Icon(painterResource(R.drawable.ic_update), contentDescription = null, modifier = Modifier.size(ButtonDefaults.IconSize))
                        Spacer(Modifier.width(ButtonDefaults.IconSpacing))
                        Text(stringResource(R.string.update))
                    }
                }
                if (PenRules.isDeletableBook(pb.file.name)) {
                    OutlinedButton(
                        onClick = onDelete,
                        contentPadding = ButtonDefaults.ButtonWithIconContentPadding,
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.error),
                    ) {
                        Icon(painterResource(R.drawable.ic_delete), contentDescription = null, modifier = Modifier.size(ButtonDefaults.IconSize))
                        Spacer(Modifier.width(ButtonDefaults.IconSpacing))
                        Text(stringResource(R.string.detail_delete))
                    }
                }
            }
        }
    }
}

/** The full-size cover, or a large tile when there's no cover. */
@Composable
private fun LargeCover(title: String, edition: Edition?, article: ArticleRef?) {
    val covers = LocalCovers.current
    val image by produceState<ImageBitmap?>(null, article?.article, covers) {
        value = article?.let { covers?.load(it.article, full = true) }
    }
    // The pictures are 520 × 445, with the book in the middle.
    Box(Modifier.fillMaxWidth().aspectRatio(520f / 445f), contentAlignment = Alignment.Center) {
        val img = image
        if (img != null) {
            Image(img, contentDescription = title, contentScale = ContentScale.Fit, modifier = Modifier.fillMaxSize())
        } else {
            BookTile(title, edition, scale = 3f)
        }
    }
}

@Composable
private fun Fact(label: String, value: String) {
    Column(Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 8.dp)) {
        Text(label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(value, style = MaterialTheme.typography.bodyLarge)
    }
}

/** "12 Mar 2026 (3 days ago)": when the file was written to the pen. */
@Composable
private fun addedText(millis: Long): String {
    val context = LocalContext.current
    val date = DateUtils.formatDateTime(context, millis, DateUtils.FORMAT_SHOW_DATE or DateUtils.FORMAT_SHOW_YEAR)
    val ago = DateUtils.getRelativeTimeSpanString(millis, System.currentTimeMillis(), DateUtils.DAY_IN_MILLIS).toString()
    return stringResource(R.string.detail_added_value, date, ago)
}

/** The catalogue's version (`YYYYMMDD`) as a date. */
private fun versionText(version: String): String = try {
    LocalDate.parse(version, DateTimeFormatter.BASIC_ISO_DATE).format(DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM))
} catch (e: Exception) {
    version
}
