package io.github.matthuska.tiptoiloader.ui

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.provider.Settings
import android.text.format.Formatter
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.ShortNavigationBar
import androidx.compose.material3.ShortNavigationBarItem
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import io.github.matthuska.tiptoiloader.R
import io.github.matthuska.tiptoiloader.core.Book
import io.github.matthuska.tiptoiloader.core.PenBook
import io.github.matthuska.tiptoiloader.core.PenFileStatus
import io.github.matthuska.tiptoiloader.pen.PenState

private enum class Destination { ADD, PEN }

/**
 * The whole app: the connect screen until the pen is ready, then two destinations in a
 * navigation bar, Add books (the main task) and On the pen. Transfer status sits above the bar.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun App(vm: AppViewModel = viewModel()) {
    val context = LocalContext.current
    val penState by vm.penState.collectAsStateWithLifecycle()
    val transfers by vm.transfers.collectAsStateWithLifecycle()
    val pen by vm.pen.collectAsStateWithLifecycle()
    var destination by rememberSaveable { mutableStateOf(Destination.ADD) }
    var showTransfers by rememberSaveable { mutableStateOf(false) }
    var showUnplug by rememberSaveable { mutableStateOf(false) }
    val snackbar = remember { SnackbarHostState() }
    val scrollBehavior = TopAppBarDefaults.pinnedScrollBehavior()
    val ready = penState is PenState.Ready
    val outdated = pen.books.count { it.status == PenFileStatus.OUTDATED }
    val selection by vm.selection.collectAsStateWithLifecycle()
    val deleting by vm.deleting.collectAsStateWithLifecycle()
    var confirmDelete by rememberSaveable { mutableStateOf(false) }
    val detail by vm.detail.collectAsStateWithLifecycle()
    val openDetail = detail.takeIf { ready }
    val selecting = ready && openDetail == null && destination == Destination.PEN && selection != null

    // Opening a book's page hides the search field, so it shouldn't keep the keyboard open.
    val focusManager = LocalFocusManager.current
    LaunchedEffect(openDetail != null) { if (openDetail != null) focusManager.clearFocus() }

    // Back closes the detail page or ends selection mode instead of leaving the app.
    BackHandler(enabled = openDetail != null) { vm.closeDetail() }
    BackHandler(enabled = selecting) { vm.endSelection() }

    LaunchedEffect(Unit) { vm.messages.collect { snackbar.showSnackbar(it) } }

    val pickTree = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) {
        vm.onTreePicked(it.data?.data)
    }
    // Android 13+ asks before an app may show notifications (here: the transfer progress).
    val askNotifications = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {}
    val add: (Book) -> Unit = { book ->
        if (Build.VERSION.SDK_INT >= 33 &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            askNotifications.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
        vm.add(book)
    }

    CompositionLocalProvider(LocalCovers provides vm.covers) {
    Scaffold(
        modifier = Modifier.nestedScroll(scrollBehavior.nestedScrollConnection),
        topBar = {
            if (openDetail != null) {
                TopAppBar(
                    title = {},
                    navigationIcon = {
                        IconButton(onClick = vm::closeDetail) {
                            Icon(painterResource(R.drawable.ic_arrow_back), contentDescription = stringResource(R.string.detail_back))
                        }
                    },
                    scrollBehavior = scrollBehavior,
                )
            } else if (selecting) {
                SelectionTopBar(
                    selected = vm.selectedBooks(),
                    deleting = deleting,
                    onClose = vm::endSelection,
                    onDelete = { confirmDelete = true },
                )
            } else TopAppBar(
                title = {
                    Text(
                        stringResource(
                            when {
                                !ready -> R.string.app_name
                                destination == Destination.ADD -> R.string.nav_add
                                else -> R.string.nav_pen
                            },
                        ),
                    )
                },
                actions = {
                    if (ready && destination == Destination.PEN && pen.books.isNotEmpty()) {
                        IconButton(onClick = { vm.startSelection() }) {
                            Icon(painterResource(R.drawable.ic_delete), contentDescription = stringResource(R.string.delete_start))
                        }
                    }
                    if (penState !is PenState.NoDevice || transfers.any { it.isPending }) {
                        IconButton(onClick = { showUnplug = true }) {
                            Icon(painterResource(R.drawable.ic_eject), contentDescription = stringResource(R.string.action_unplug))
                        }
                    }
                },
                scrollBehavior = scrollBehavior,
            )
        },
        bottomBar = {
            Column {
                if (showTransferStatus(ready, transfers)) {
                    TransferStatusCard(transfers, onOpen = { showTransfers = true }, onUnplug = { showUnplug = true })
                }
                if (ready && openDetail == null) {
                    ShortNavigationBar {
                        ShortNavigationBarItem(
                            selected = destination == Destination.ADD,
                            onClick = { destination = Destination.ADD; vm.endSelection() },
                            icon = {
                                Icon(
                                    painterResource(if (destination == Destination.ADD) R.drawable.ic_library_add_fill1 else R.drawable.ic_library_add),
                                    contentDescription = null,
                                )
                            },
                            label = { Text(stringResource(R.string.nav_add)) },
                        )
                        ShortNavigationBarItem(
                            selected = destination == Destination.PEN,
                            onClick = { destination = Destination.PEN },
                            icon = {
                                BadgedBox(badge = { if (outdated > 0) Badge { Text(outdated.toString()) } }) {
                                    Icon(
                                        painterResource(if (destination == Destination.PEN) R.drawable.ic_stylus_fill1 else R.drawable.ic_stylus),
                                        contentDescription = null,
                                    )
                                }
                            },
                            label = { Text(stringResource(R.string.nav_pen)) },
                        )
                    }
                }
            }
        },
        snackbarHost = { SnackbarHost(snackbar) },
    ) { padding ->
        val modifier = Modifier.padding(padding).consumeWindowInsets(padding).imePadding()
        when (val state = penState) {
            // The detail page covers the list, which stays composed so it keeps its scroll position.
            is PenState.Ready -> Box(modifier) {
                val hidden = if (openDetail != null) Modifier.clearAndSetSemantics {} else Modifier
                when (destination) {
                    Destination.ADD -> AddScreen(vm, onAdd = add, modifier = hidden)
                    Destination.PEN -> PenScreen(vm, hidden)
                }
                if (openDetail != null) {
                    Surface(Modifier.fillMaxSize()) { DetailScreen(openDetail, onAdd = add, onUpdate = vm::update, onDelete = vm::deleteFromPen) }
                }
            }
            else -> ConnectScreen(state, onChoosePen = { vm.pickerIntent()?.let(pickTree::launch) }, modifier = modifier)
        }
    }
    }

    if (showTransfers) {
        TransferSheet(
            transfers,
            onRetry = vm::retry,
            onCancelWaiting = vm::cancelWaiting,
            onClear = { vm.clearFinished(); showTransfers = false },
            onDismiss = { showTransfers = false },
        )
    }

    if (confirmDelete && selecting) {
        DeleteDialog(
            books = vm.selectedBooks(),
            titleOf = vm::titleOf,
            onConfirm = { confirmDelete = false; vm.deleteSelected() },
            onDismiss = { confirmDelete = false },
        )
    }

    if (showUnplug) {
        UnplugDialog(
            busy = transfers.any { it.isPending },
            onStopAfterCurrent = { vm.cancelWaiting(); showUnplug = false },
            onOpenSettings = {
                showUnplug = false
                context.startActivity(Intent(Settings.ACTION_INTERNAL_STORAGE_SETTINGS))
            },
            onDismiss = { showUnplug = false },
        )
    }
}

@Composable
private fun UnplugDialog(busy: Boolean, onStopAfterCurrent: () -> Unit, onOpenSettings: () -> Unit, onDismiss: () -> Unit) {
    if (busy) {
        AlertDialog(
            onDismissRequest = onDismiss,
            icon = { Icon(painterResource(R.drawable.ic_download), contentDescription = null) },
            title = { Text(stringResource(R.string.unplug_busy_title)) },
            text = { Text(stringResource(R.string.unplug_busy_body)) },
            confirmButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.unplug_keep)) } },
            dismissButton = { TextButton(onClick = onStopAfterCurrent) { Text(stringResource(R.string.unplug_stop)) } },
        )
    } else {
        AlertDialog(
            onDismissRequest = onDismiss,
            icon = { Icon(painterResource(R.drawable.ic_check_circle_fill1), contentDescription = null) },
            title = { Text(stringResource(R.string.unplug_safe_title)) },
            text = { Text(stringResource(R.string.unplug_safe_body)) },
            confirmButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.ok)) } },
            dismissButton = { TextButton(onClick = onOpenSettings) { Text(stringResource(R.string.unplug_settings)) } },
        )
    }
}

/** The top bar while selecting books to delete: how many, how much space that frees, and Delete. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SelectionTopBar(selected: List<PenBook>, deleting: Boolean, onClose: () -> Unit, onDelete: () -> Unit) {
    val context = LocalContext.current
    TopAppBar(
        navigationIcon = {
            IconButton(onClick = onClose) {
                Icon(painterResource(R.drawable.ic_close), contentDescription = stringResource(R.string.delete_cancel_selection))
            }
        },
        title = {
            if (selected.isEmpty()) {
                Text(stringResource(R.string.delete_select_title))
            } else {
                Column {
                    Text(pluralStringResource(R.plurals.delete_selected, selected.size, selected.size))
                    Text(
                        stringResource(R.string.delete_frees, Formatter.formatShortFileSize(context, selected.sumOf { it.file.size })),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        },
        actions = {
            IconButton(onClick = onDelete, enabled = selected.isNotEmpty() && !deleting) {
                Icon(painterResource(R.drawable.ic_delete), contentDescription = stringResource(R.string.delete_action))
            }
        },
        colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.surfaceContainerHigh),
    )
}

/** Confirms deleting, naming the books and the space they free. */
@Composable
internal fun DeleteDialog(books: List<PenBook>, titleOf: (PenBook) -> String, onConfirm: () -> Unit, onDismiss: () -> Unit) {
    val context = LocalContext.current
    val shown = books.take(MAX_NAMED)
    AlertDialog(
        onDismissRequest = onDismiss,
        icon = { Icon(painterResource(R.drawable.ic_delete), contentDescription = null) },
        title = { Text(pluralStringResource(R.plurals.delete_confirm_title, books.size, books.size)) },
        text = {
            Column {
                for (pb in shown) {
                    Text("• " + titleOf(pb), style = MaterialTheme.typography.bodyMedium)
                }
                if (books.size > shown.size) {
                    Text(pluralStringResource(R.plurals.delete_confirm_more, books.size - shown.size, books.size - shown.size), style = MaterialTheme.typography.bodyMedium)
                }
                Spacer(Modifier.height(12.dp))
                Text(stringResource(R.string.delete_confirm_body, Formatter.formatShortFileSize(context, books.sumOf { it.file.size })))
            }
        },
        confirmButton = {
            TextButton(
                onClick = onConfirm,
                colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error),
            ) { Text(stringResource(R.string.delete_action)) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) } },
    )
}

private const val MAX_NAMED = 5
