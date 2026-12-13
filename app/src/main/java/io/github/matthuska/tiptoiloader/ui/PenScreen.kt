package io.github.matthuska.tiptoiloader.ui

import android.text.format.DateUtils
import android.text.format.Formatter
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SegmentedListItem
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.matthuska.tiptoiloader.R
import io.github.matthuska.tiptoiloader.core.ArticleRef
import io.github.matthuska.tiptoiloader.core.ArticleTable
import io.github.matthuska.tiptoiloader.core.Book
import io.github.matthuska.tiptoiloader.core.Books
import io.github.matthuska.tiptoiloader.core.Edition
import io.github.matthuska.tiptoiloader.core.PenBook
import io.github.matthuska.tiptoiloader.core.PenFileStatus
import io.github.matthuska.tiptoiloader.core.PenSort

@Composable
fun PenScreen(vm: AppViewModel, modifier: Modifier = Modifier) {
    val pen by vm.pen.collectAsStateWithLifecycle()
    val selection by vm.selection.collectAsStateWithLifecycle()
    val articles by vm.articles.collectAsStateWithLifecycle()
    val catalogue by vm.catalogue.collectAsStateWithLifecycle()
    PenScreenContent(
        pen = pen,
        selection = selection,
        articles = articles,
        catalogue = catalogue.books,
        onRefresh = vm::refreshPen,
        onToggle = vm::toggleSelected,
        onStartSelection = { vm.startSelection(it) },
        onUpdate = vm::update,
        onUpdateAll = vm::updateAll,
        onOpen = { vm.openDetail(it) },
        modifier = modifier,
    )
}

/** The pen screen drawn from plain data, so it can also be rendered in screenshot tests. */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun PenScreenContent(
    pen: PenContents,
    selection: Set<String>?,
    articles: ArticleTable,
    catalogue: List<Book>,
    onRefresh: () -> Unit,
    onToggle: (String) -> Unit,
    onStartSelection: (String) -> Unit,
    onUpdate: (PenBook) -> Unit,
    onUpdateAll: () -> Unit,
    onOpen: (PenBook) -> Unit,
    modifier: Modifier = Modifier,
) {
    val byFile = remember(catalogue) { catalogue.associateBy { it.item.fileName } }
    var confirmUpdate by rememberSaveable { mutableStateOf(false) }
    var sort by rememberSaveable { mutableStateOf(PenSort.RECENT) }

    val titleOf: (PenBook) -> String = { pb ->
        pb.match?.let { byFile[it.fileName]?.title } ?: Books.title(pb.file.name.removeSuffix(".gme"))
    }
    val isKnown: (PenBook) -> Boolean = { it.status == PenFileStatus.CURRENT || it.status == PenFileStatus.OUTDATED }
    val known = remember(pen.books, sort, byFile) { sort.sort(pen.books.filter(isKnown), titleOf) }
    val other = remember(pen.books, sort, byFile) { sort.sort(pen.books.filterNot(isKnown), titleOf) }
    val outdated = known.count { it.status == PenFileStatus.OUTDATED }

    when {
        pen.error != null -> {
            MessageState(
                icon = R.drawable.ic_error_fill1,
                iconTint = MaterialTheme.colorScheme.error,
                title = stringResource(R.string.pen_read_error),
                body = pen.error,
                action = { Button(onClick = onRefresh) { Text(stringResource(R.string.retry)) } },
                modifier = modifier,
            )
            return
        }
        pen.loading && pen.books.isEmpty() -> {
            MessageState(icon = null, title = stringResource(R.string.pen_reading), top = { LoadingIndicator(Modifier.size(64.dp)) }, modifier = modifier)
            return
        }
    }

    LazyColumn(
        modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 16.dp),
        verticalArrangement = Arrangement.spacedBy(ListItemDefaults.SegmentedGap),
    ) {
        if (selection != null) {
            item(key = "select-hint") {
                Text(
                    stringResource(R.string.delete_select_hint),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 4.dp, vertical = 8.dp),
                )
            }
        }
        item(key = "space") { SpaceCard(pen, known.size) }
        if (outdated > 0) {
            item(key = "updates") { UpdatesCard(outdated, onUpdateAll = { confirmUpdate = true }) }
        }

        if (known.isEmpty()) {
            item(key = "empty") {
                Text(
                    stringResource(R.string.pen_empty),
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(16.dp),
                )
            }
        } else {
            item(key = "books-header") {
                SectionHeader(stringResource(R.string.pen_section_books), trailing = { SortMenu(sort, onSort = { sort = it }) })
            }
            itemsIndexed(known, key = { _, pb -> pb.file.name }) { index, pb ->
                val book = pb.match?.let { byFile[it.fileName] }
                PenBookItem(
                    pb, title = book?.title, edition = book?.edition, index = index, count = known.size,
                    selection = selection, article = pb.match?.let { articles.articleFor(it.fileName) }, onToggle = { onToggle(pb.file.name) },
                    onStartSelection = { onStartSelection(pb.file.name) }, onUpdate = { onUpdate(pb) },
                    onOpen = { onOpen(pb) },
                )
            }
        }

        if (other.isNotEmpty()) {
            item(key = "other-header") {
                SectionHeader(stringResource(R.string.pen_section_other), body = stringResource(R.string.pen_section_other_body))
            }
            itemsIndexed(other, key = { _, pb -> pb.file.name }) { index, pb ->
                PenBookItem(
                    pb, title = null, edition = null, index = index, count = other.size,
                    selection = selection, article = null, onToggle = { onToggle(pb.file.name) },
                    onStartSelection = { onStartSelection(pb.file.name) }, onUpdate = {},
                    onOpen = { onOpen(pb) },
                )
            }
        }
    }

    if (confirmUpdate) {
        AlertDialog(
            onDismissRequest = { confirmUpdate = false },
            icon = { Icon(painterResource(R.drawable.ic_update), contentDescription = null) },
            title = { Text(stringResource(R.string.update_confirm_title)) },
            text = { Text(pluralStringResource(R.plurals.update_confirm_body, outdated, outdated)) },
            confirmButton = {
                TextButton(onClick = { onUpdateAll(); confirmUpdate = false }) { Text(stringResource(R.string.update_all)) }
            },
            dismissButton = { TextButton(onClick = { confirmUpdate = false }) { Text(stringResource(R.string.cancel)) } },
        )
    }
}

/** A button showing the current sort order, opening a menu with the others. */
@Composable
private fun SortMenu(sort: PenSort, onSort: (PenSort) -> Unit) {
    var open by remember { mutableStateOf(false) }
    val label: @Composable (PenSort) -> String = {
        stringResource(
            when (it) {
                PenSort.RECENT -> R.string.sort_recent
                PenSort.SIZE -> R.string.sort_size
                PenSort.TITLE -> R.string.sort_title
            },
        )
    }
    Box {
        TextButton(
            onClick = { open = true },
            contentPadding = ButtonDefaults.TextButtonWithIconContentPadding,
        ) {
            Icon(painterResource(R.drawable.ic_sort), contentDescription = null, modifier = Modifier.size(ButtonDefaults.IconSize))
            Spacer(Modifier.width(ButtonDefaults.IconSpacing))
            Text(label(sort))
        }
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            PenSort.entries.forEach { option ->
                DropdownMenuItem(
                    text = { Text(label(option)) },
                    onClick = { onSort(option); open = false },
                    trailingIcon = {
                        if (option == sort) Icon(painterResource(R.drawable.ic_check), contentDescription = null)
                    },
                )
            }
        }
    }
}

/** Free space as a bar, and the number of books. */
@Composable
private fun SpaceCard(pen: PenContents, books: Int) {
    val context = LocalContext.current
    Surface(
        color = MaterialTheme.colorScheme.surfaceContainer,
        shape = MaterialTheme.shapes.extraLarge,
        modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp),
    ) {
        Column(Modifier.padding(20.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(painterResource(R.drawable.ic_hard_drive), contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                Spacer(Modifier.width(12.dp))
                Text(pluralStringResource(R.plurals.pen_count, books, books), style = MaterialTheme.typography.titleLarge)
            }
            val free = pen.freeBytes
            val total = pen.totalBytes
            if (free != null && total != null && total > 0) {
                Spacer(Modifier.height(16.dp))
                LinearProgressIndicator(
                    progress = { (total - free).toFloat() / total },
                    modifier = Modifier.fillMaxWidth().height(8.dp),
                    drawStopIndicator = {},
                )
                Spacer(Modifier.height(8.dp))
                Text(
                    stringResource(
                        R.string.pen_space,
                        Formatter.formatShortFileSize(context, free),
                        Formatter.formatShortFileSize(context, total),
                    ),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

@Composable
private fun UpdatesCard(outdated: Int, onUpdateAll: () -> Unit) {
    Surface(
        color = MaterialTheme.colorScheme.tertiaryContainer,
        contentColor = MaterialTheme.colorScheme.onTertiaryContainer,
        shape = MaterialTheme.shapes.extraLarge,
        modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp),
    ) {
        Column(Modifier.padding(20.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(painterResource(R.drawable.ic_update), contentDescription = null)
                Spacer(Modifier.width(12.dp))
                Text(pluralStringResource(R.plurals.pen_updates, outdated, outdated), style = MaterialTheme.typography.titleMedium)
            }
            Spacer(Modifier.height(4.dp))
            Text(stringResource(R.string.pen_updates_body), style = MaterialTheme.typography.bodyMedium)
            Spacer(Modifier.height(12.dp))
            Button(onClick = onUpdateAll, modifier = Modifier.align(Alignment.End)) { Text(stringResource(R.string.update_all)) }
        }
    }
}

@Composable
private fun PenBookItem(
    pb: PenBook,
    title: String?,
    edition: Edition?,
    index: Int,
    count: Int,
    selection: Set<String>?,
    article: ArticleRef?,
    onToggle: () -> Unit,
    onStartSelection: () -> Unit,
    onUpdate: () -> Unit,
    onOpen: () -> Unit,
) {
    val selecting = selection != null
    val selected = selection?.contains(pb.file.name) == true
    val context = LocalContext.current
    val name = title ?: Books.title(pb.file.name.removeSuffix(".gme"))
    val status = penStatusText(pb.status)
    val size = Formatter.formatShortFileSize(context, pb.file.size)
    val supporting = pb.file.modified?.let {
        val date = DateUtils.getRelativeTimeSpanString(it, System.currentTimeMillis(), DateUtils.DAY_IN_MILLIS).toString()
        stringResource(R.string.status_with_size_date, status, size, date)
    } ?: stringResource(R.string.status_with_size, status, size)
    val selectedText = stringResource(R.string.state_selected)
    SegmentedListItem(
        selected = selected,
        // Outside selection mode a tap opens the book's page; long-press starts selecting.
        onClick = { if (selecting) onToggle() else onOpen() },
        onLongClick = if (selecting) null else onStartSelection,
        onLongClickLabel = stringResource(R.string.delete_long_click),
        shapes = ListItemDefaults.segmentedShapes(index, count),
        modifier = Modifier.semantics { if (selected) stateDescription = selectedText },
        leadingContent = {
            if (selected) {
                Box(Modifier.size(56.dp), contentAlignment = Alignment.Center) {
                    Surface(
                        color = MaterialTheme.colorScheme.primary,
                        contentColor = MaterialTheme.colorScheme.onPrimary,
                        shape = RoundedCornerShape(topStart = 4.dp, bottomStart = 4.dp, topEnd = 10.dp, bottomEnd = 10.dp),
                        modifier = Modifier.size(width = 40.dp, height = 52.dp),
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(painterResource(R.drawable.ic_check), contentDescription = null)
                        }
                    }
                }
            } else {
                BookCover(name, edition, article)
            }
        },
        supportingContent = {
            Text(
                supporting,
                color = if (pb.status == PenFileStatus.OUTDATED) MaterialTheme.colorScheme.tertiary else MaterialTheme.colorScheme.onSurfaceVariant,
            )
        },
        trailingContent = if (pb.status == PenFileStatus.OUTDATED && !selecting) {
            {
                FilledTonalIconButton(onClick = onUpdate) {
                    Icon(painterResource(R.drawable.ic_update), contentDescription = stringResource(R.string.update))
                }
            }
        } else {
            null
        },
    ) {
        Text(name)
    }
}

/** "Up to date", "Update available", … for a file on the pen. */
@Composable
internal fun penStatusText(status: PenFileStatus): String = stringResource(
    when (status) {
        PenFileStatus.CURRENT -> R.string.status_current
        PenFileStatus.OUTDATED -> R.string.status_outdated
        PenFileStatus.UNKNOWN_VARIANT -> R.string.status_unknown_variant
        PenFileStatus.NOT_IN_CATALOGUE -> R.string.status_not_in_catalogue
        PenFileStatus.UNREADABLE -> R.string.status_unreadable
    },
)
