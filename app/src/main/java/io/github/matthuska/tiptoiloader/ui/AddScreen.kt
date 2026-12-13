package io.github.matthuska.tiptoiloader.ui

import android.text.format.DateUtils
import android.text.format.Formatter
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.SearchBarDefaults
import androidx.compose.material3.SegmentedListItem
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.google.mlkit.common.MlKitException
import com.google.mlkit.vision.barcode.common.Barcode
import com.google.mlkit.vision.codescanner.GmsBarcodeScannerOptions
import com.google.mlkit.vision.codescanner.GmsBarcodeScanning
import io.github.matthuska.tiptoiloader.R
import io.github.matthuska.tiptoiloader.core.Book
import io.github.matthuska.tiptoiloader.core.Confidence
import io.github.matthuska.tiptoiloader.transfer.TransferState

@Composable
fun AddScreen(vm: AppViewModel, onAdd: (Book) -> Unit, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val query by vm.query.collectAsStateWithLifecycle()
    val results by vm.results.collectAsStateWithLifecycle()
    val catalogue by vm.catalogue.collectAsStateWithLifecycle()
    val pen by vm.pen.collectAsStateWithLifecycle()
    val learning by vm.learning.collectAsStateWithLifecycle()
    val scanMatch by vm.scanMatch.collectAsStateWithLifecycle()

    AddScreenContent(
        query = query,
        onQueryChange = { vm.query.value = it },
        onScan = { startScan(context, vm) },
        learning = learning != null,
        onStopLearning = vm::stopLearning,
        freeBytes = pen.freeBytes,
        catalogue = catalogue,
        results = results,
        onRefresh = { vm.loadCatalogue(force = true) },
        onOpen = vm::openDetail,
        onAdd = onAdd,
        modifier = modifier,
    )
    scanMatch?.let { ScanSheet(it, vm, onAdd) }
}

/** The Add screen drawn from plain data, so it can also be rendered in screenshot tests. */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun AddScreenContent(
    query: String,
    onQueryChange: (String) -> Unit,
    onScan: () -> Unit,
    learning: Boolean,
    onStopLearning: () -> Unit,
    freeBytes: Long?,
    catalogue: CatalogueUi,
    results: List<SearchResult>,
    onRefresh: () -> Unit,
    onOpen: (Book) -> Unit,
    onAdd: (Book) -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    Column(modifier.fillMaxSize()) {
        SearchField(query, onQueryChange = onQueryChange, onScan = onScan)
        if (learning) LearningBanner(onStop = onStopLearning)
        freeBytes?.let {
            Row(Modifier.padding(start = 28.dp, end = 16.dp, bottom = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    painterResource(R.drawable.ic_hard_drive),
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(16.dp),
                )
                Spacer(Modifier.width(8.dp))
                Text(
                    stringResource(R.string.free_space, Formatter.formatShortFileSize(context, it)),
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }

        when {
            catalogue.books.isEmpty() && catalogue.error != null -> MessageState(
                icon = R.drawable.ic_error_fill1,
                iconTint = MaterialTheme.colorScheme.error,
                title = stringResource(R.string.catalogue_error),
                body = catalogue.error,
                action = { Button(onClick = { onRefresh() }) { Text(stringResource(R.string.retry)) } },
            )
            catalogue.books.isEmpty() -> MessageState(
                icon = null,
                title = stringResource(R.string.catalogue_loading),
                top = { LoadingIndicator(Modifier.size(64.dp)) },
            )
            else -> PullToRefreshBox(
                isRefreshing = catalogue.loading,
                onRefresh = onRefresh,
                modifier = Modifier.weight(1f),
            ) {
                if (results.isEmpty()) {
                    MessageState(
                        icon = R.drawable.ic_search,
                        title = stringResource(R.string.no_results),
                        body = stringResource(R.string.no_results_body),
                    )
                } else {
                    LazyColumn(
                        Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 16.dp),
                        verticalArrangement = Arrangement.spacedBy(ListItemDefaults.SegmentedGap),
                    ) {
                        if (catalogue.error != null) {
                            item(key = "error") { StaleBanner(onRetry = { onRefresh() }) }
                        }
                        itemsIndexed(results, key = { _, r -> r.book.item.url }) { index, r ->
                            SegmentedListItem(
                                onClick = { onOpen(r.book) },
                                shapes = ListItemDefaults.segmentedShapes(index, results.size),
                                leadingContent = { BookCover(r.book.title, r.book.edition, r.article) },
                                supportingContent = { EditionLabel(r.book.edition) },
                                trailingContent = { ResultAction(r, onAdd) },
                                modifier = Modifier.animateItem(),
                            ) {
                                Text(r.book.title)
                            }
                        }
                        catalogue.fetchedAt?.let { at ->
                            item(key = "age") {
                                Text(
                                    stringResource(R.string.catalogue_age, DateUtils.getRelativeTimeSpanString(at).toString()),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    textAlign = TextAlign.Center,
                                    modifier = Modifier.fillMaxWidth().padding(top = 16.dp),
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

/** Opens Google's barcode scanner (from Play Services) and hands the result to [vm]. */
private fun startScan(context: android.content.Context, vm: AppViewModel) {
    val options = GmsBarcodeScannerOptions.Builder()
        .setBarcodeFormats(Barcode.FORMAT_EAN_13)
        .enableAutoZoom()
        .build()
    GmsBarcodeScanning.getClient(context, options).startScan()
        .addOnSuccessListener { barcode -> vm.onScanned(barcode.rawValue.orEmpty()) }
        .addOnFailureListener { e ->
            vm.onScanFailed(unavailable = (e as? MlKitException)?.errorCode == MlKitException.UNAVAILABLE)
        }
    // Cancelling the scanner needs no reaction.
}

/** What a search result offers: Add, or how far along the book is. */
@Composable
internal fun ResultAction(r: SearchResult, onAdd: (Book) -> Unit) {
    val t = r.transfer
    val muted = MaterialTheme.colorScheme.onSurfaceVariant
    when {
        r.onPen || t?.state == TransferState.DONE ->
            StatusLabel(R.drawable.ic_check_circle_fill1, stringResource(R.string.on_pen), MaterialTheme.colorScheme.primary)
        t?.state == TransferState.DOWNLOADING ->
            ProgressLabel(t.progress, stringResource(R.string.result_downloading, (t.progress * 100).toInt()))
        t?.state == TransferState.COPYING ->
            ProgressLabel(t.progress, stringResource(R.string.result_copying, (t.progress * 100).toInt()))
        t?.state == TransferState.PAUSED -> StatusLabel(R.drawable.ic_pause_circle, stringResource(R.string.result_paused), muted)
        t?.state == TransferState.WAITING -> StatusLabel(R.drawable.ic_schedule, stringResource(R.string.result_waiting), muted)
        r.checking -> ProgressLabel(null, stringResource(R.string.result_adding))
        else -> FilledTonalButton(onClick = { onAdd(r.book) }, contentPadding = ButtonDefaults.ButtonWithIconContentPadding) {
            Icon(painterResource(R.drawable.ic_add), contentDescription = null, modifier = Modifier.size(ButtonDefaults.IconSize))
            Spacer(Modifier.width(ButtonDefaults.IconSpacing))
            Text(stringResource(R.string.add))
        }
    }
}

/** The books a scanned barcode matched, with large covers, to add straight away. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ScanSheet(match: ScanMatch, vm: AppViewModel, onAdd: (Book) -> Unit) {
    // Collected so the sheet updates while a book is being copied.
    val transfers by vm.transfers.collectAsStateWithLifecycle()
    val pen by vm.pen.collectAsStateWithLifecycle()
    ModalBottomSheet(onDismissRequest = vm::dismissScan) {
        Column(Modifier.padding(horizontal = 24.dp).navigationBarsPadding()) {
            Text(stringResource(R.string.scan_found_title), style = MaterialTheme.typography.headlineSmall)
            Spacer(Modifier.height(16.dp))
            for ((book, confidence) in match.books) {
                val r = remember(transfers, pen, book) { vm.statusOf(book) }
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(bottom = 16.dp)) {
                    BookCover(book.title, book.edition, r.article, size = 112.dp)
                    Spacer(Modifier.width(16.dp))
                    Column(Modifier.weight(1f)) {
                        Text(book.title, style = MaterialTheme.typography.titleMedium)
                        EditionLabel(book.edition)
                        if (confidence == Confidence.LIKELY) {
                            Text(
                                stringResource(R.string.scan_found_likely),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        Spacer(Modifier.height(8.dp))
                        ResultAction(r, onAdd)
                    }
                }
            }
            TextButton(onClick = vm::scanNotThis, modifier = Modifier.align(Alignment.End)) {
                Text(stringResource(R.string.scan_not_this))
            }
            Spacer(Modifier.height(8.dp))
        }
    }
}

/** Shown while the app waits for the user to pick the book for a scanned, unknown barcode. */
@Composable
private fun LearningBanner(onStop: () -> Unit) {
    Surface(
        color = MaterialTheme.colorScheme.tertiaryContainer,
        contentColor = MaterialTheme.colorScheme.onTertiaryContainer,
        shape = MaterialTheme.shapes.large,
        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp),
    ) {
        Row(Modifier.padding(start = 16.dp, end = 8.dp, top = 8.dp, bottom = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(painterResource(R.drawable.ic_barcode_scanner), contentDescription = null, modifier = Modifier.size(20.dp))
            Spacer(Modifier.width(12.dp))
            Text(stringResource(R.string.scan_learning), style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
            TextButton(onClick = onStop) { Text(stringResource(R.string.scan_learning_stop)) }
        }
    }
}

/** A Material 3 search field: pill-shaped, with a search icon and a clear button. */
@Composable
private fun SearchField(query: String, onQueryChange: (String) -> Unit, onScan: () -> Unit) {
    val focus = remember { FocusRequester() }
    val focusManager = LocalFocusManager.current
    LaunchedEffect(Unit) { focus.requestFocus() } // opens the keyboard: searching is the main task here

    val container = MaterialTheme.colorScheme.surfaceContainerHigh
    TextField(
        value = query,
        onValueChange = onQueryChange,
        placeholder = { Text(stringResource(R.string.search_hint)) },
        leadingIcon = { Icon(painterResource(R.drawable.ic_search), contentDescription = null) },
        trailingIcon = {
            Row {
                if (query.isNotEmpty()) {
                    IconButton(onClick = { onQueryChange("") }) {
                        Icon(painterResource(R.drawable.ic_close), contentDescription = stringResource(R.string.search_clear))
                    }
                }
                IconButton(onClick = onScan) {
                    Icon(painterResource(R.drawable.ic_barcode_scanner), contentDescription = stringResource(R.string.scan_button))
                }
            }
        },
        singleLine = true,
        shape = SearchBarDefaults.inputFieldShape,
        colors = TextFieldDefaults.colors(
            focusedContainerColor = container,
            unfocusedContainerColor = container,
            focusedIndicatorColor = Color.Transparent,
            unfocusedIndicatorColor = Color.Transparent,
        ),
        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
        keyboardActions = KeyboardActions(onSearch = { focusManager.clearFocus() }),
        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp).focusRequester(focus),
    )
}

@Composable
private fun StatusLabel(icon: Int, text: String, color: Color) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Icon(painterResource(icon), contentDescription = null, tint = color, modifier = Modifier.size(18.dp))
        Spacer(Modifier.width(6.dp))
        Text(text, style = MaterialTheme.typography.labelLarge, color = color)
    }
}

/** A small progress ring (spinning if [progress] is null) with a label. */
@Composable
private fun ProgressLabel(progress: Float?, text: String) {
    val color = MaterialTheme.colorScheme.primary
    Row(verticalAlignment = Alignment.CenterVertically) {
        if (progress == null) {
            CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.5.dp)
        } else {
            CircularProgressIndicator(progress = { progress }, modifier = Modifier.size(18.dp), strokeWidth = 2.5.dp)
        }
        Spacer(Modifier.width(8.dp))
        Text(text, style = MaterialTheme.typography.labelLarge, color = color)
    }
}

/** Shown above the results when the book list couldn't be refreshed but a saved one is used. */
@Composable
private fun StaleBanner(onRetry: () -> Unit) {
    Surface(
        color = MaterialTheme.colorScheme.errorContainer,
        contentColor = MaterialTheme.colorScheme.onErrorContainer,
        shape = MaterialTheme.shapes.large,
        modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp),
    ) {
        Row(Modifier.padding(start = 16.dp, end = 8.dp, top = 4.dp, bottom = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(stringResource(R.string.catalogue_error_stale), style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
            TextButton(onClick = onRetry) { Text(stringResource(R.string.retry)) }
        }
    }
}
