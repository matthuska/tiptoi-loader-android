package io.github.matthuska.tiptoiloader.ui

import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.github.matthuska.tiptoiloader.R
import io.github.matthuska.tiptoiloader.transfer.Transfer
import io.github.matthuska.tiptoiloader.transfer.TransferState
import io.github.matthuska.tiptoiloader.transfer.TransferWorker

/**
 * Whether to show [TransferStatusCard]. With the pen connected, whenever there are transfers.
 * Without it only while some are unfinished (e.g. paused because the pen was unplugged): "All done,
 * you can unplug the pen" makes no sense when there's no pen.
 */
fun showTransferStatus(penReady: Boolean, transfers: List<Transfer>): Boolean =
    if (penReady) transfers.isNotEmpty() else transfers.any { it.isPending }

/**
 * The transfer status above the navigation bar: what's being copied, or that it's safe to unplug.
 * Tapping it opens the full list.
 */
@Composable
fun TransferStatusCard(transfers: List<Transfer>, onOpen: () -> Unit, onUnplug: () -> Unit, modifier: Modifier = Modifier) {
    val colors = MaterialTheme.colorScheme
    val pending = transfers.filter { it.isPending }
    val current = pending.firstOrNull { it.state == TransferState.DOWNLOADING || it.state == TransferState.COPYING }
    val paused = pending.any { it.state == TransferState.PAUSED }
    val failed = transfers.count { it.state == TransferState.FAILED }
    val done = pending.isEmpty()

    Surface(
        onClick = onOpen,
        color = if (done) colors.primaryContainer else colors.secondaryContainer,
        contentColor = if (done) colors.onPrimaryContainer else colors.onSecondaryContainer,
        shape = MaterialTheme.shapes.large,
        modifier = modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp),
    ) {
        Row(Modifier.padding(start = 16.dp, end = 12.dp, top = 12.dp, bottom = 12.dp).animateContentSize(), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(40.dp), contentAlignment = Alignment.Center) {
                when {
                    done -> Icon(painterResource(R.drawable.ic_check_circle_fill1), contentDescription = null, modifier = Modifier.size(32.dp))
                    paused -> Icon(painterResource(R.drawable.ic_pause_circle), contentDescription = null, modifier = Modifier.size(32.dp))
                    current != null -> CircularProgressIndicator(progress = { current.progress }, modifier = Modifier.size(36.dp))
                    else -> CircularProgressIndicator(modifier = Modifier.size(36.dp))
                }
            }
            Spacer(Modifier.width(16.dp))
            Column(Modifier.weight(1f)) {
                val (title, body) = when {
                    done -> stringResource(R.string.queue_done) to stringResource(R.string.queue_done_body)
                    paused -> stringResource(R.string.queue_paused) to stringResource(R.string.queue_paused_body)
                    current != null -> {
                        val counted = transfers.filter { it.state != TransferState.CANCELLED && it.state != TransferState.FAILED }
                        val position = counted.count { !it.isPending } + 1
                        stringResource(
                            if (current.state == TransferState.COPYING) R.string.queue_copying else R.string.queue_downloading,
                            current.title,
                        ) to stringResource(R.string.queue_position, position, counted.size, (current.progress * 100).toInt())
                    }
                    else -> pending.first().title to stringResource(R.string.state_waiting)
                }
                Text(title, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(body, style = MaterialTheme.typography.bodyMedium)
                if (failed > 0) {
                    Text(
                        pluralStringResource(R.plurals.queue_failed, failed, failed),
                        style = MaterialTheme.typography.bodyMedium,
                        color = colors.error,
                    )
                }
            }
            if (done) {
                Spacer(Modifier.width(8.dp))
                FilledTonalButton(
                    onClick = onUnplug,
                    contentPadding = ButtonDefaults.ButtonWithIconContentPadding,
                    colors = ButtonDefaults.filledTonalButtonColors(containerColor = colors.primary, contentColor = colors.onPrimary),
                ) {
                    Icon(painterResource(R.drawable.ic_eject), contentDescription = null, modifier = Modifier.size(ButtonDefaults.IconSize))
                    Spacer(Modifier.width(ButtonDefaults.IconSpacing))
                    Text(stringResource(R.string.action_unplug))
                }
            }
        }
    }
}

/** All transfers, with retry for failed books. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TransferSheet(
    transfers: List<Transfer>,
    onRetry: (Transfer) -> Unit,
    onCancelWaiting: () -> Unit,
    onClear: () -> Unit,
    onDismiss: () -> Unit,
) {
    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(Modifier.padding(horizontal = 24.dp)) {
            Text(stringResource(R.string.queue_title), style = MaterialTheme.typography.headlineSmall)
            Spacer(Modifier.height(12.dp))
            Row {
                if (transfers.any { !it.isPending }) {
                    OutlinedButton(onClick = onClear) { Text(stringResource(R.string.queue_clear)) }
                    Spacer(Modifier.width(8.dp))
                }
                if (transfers.any { it.state == TransferState.WAITING }) {
                    OutlinedButton(onClick = onCancelWaiting) { Text(stringResource(R.string.queue_cancel_waiting)) }
                }
            }
        }
        Spacer(Modifier.height(8.dp))
        LazyColumn(Modifier.navigationBarsPadding()) {
            items(transfers, key = { it.id }) { t -> TransferRow(t, onRetry = { onRetry(t) }) }
            item { Spacer(Modifier.height(16.dp)) }
        }
    }
}

@Composable
private fun TransferRow(t: Transfer, onRetry: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    var showDetails by remember { mutableStateOf(false) }
    val failed = t.state == TransferState.FAILED
    val itemColors = ListItemDefaults.colors(containerColor = Color.Transparent)
    val leading: @Composable () -> Unit = {
        Box(Modifier.size(40.dp), contentAlignment = Alignment.Center) {
            when (t.state) {
                TransferState.DOWNLOADING, TransferState.COPYING ->
                    CircularProgressIndicator(progress = { t.progress }, modifier = Modifier.size(28.dp))
                TransferState.WAITING -> Icon(painterResource(R.drawable.ic_schedule), contentDescription = null, tint = colors.onSurfaceVariant)
                TransferState.PAUSED -> Icon(painterResource(R.drawable.ic_pause_circle), contentDescription = null, tint = colors.onSurfaceVariant)
                TransferState.DONE -> Icon(painterResource(R.drawable.ic_check_circle_fill1), contentDescription = null, tint = colors.primary)
                TransferState.FAILED -> Icon(painterResource(R.drawable.ic_error_fill1), contentDescription = null, tint = colors.error)
                TransferState.CANCELLED -> Icon(painterResource(R.drawable.ic_cancel_fill1), contentDescription = null, tint = colors.onSurfaceVariant)
            }
        }
    }
    val supporting: @Composable () -> Unit = {
        Column(Modifier.animateContentSize()) {
            Text(stateText(t), color = if (failed) colors.error else colors.onSurfaceVariant)
            if (failed && t.message != null) {
                if (showDetails) {
                    Text(t.message, style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant)
                }
                Text(
                    stringResource(if (showDetails) R.string.failure_hide_details else R.string.failure_show_details),
                    style = MaterialTheme.typography.labelLarge,
                    color = colors.primary,
                )
            }
        }
    }
    val trailing: (@Composable () -> Unit)? = if (failed) {
        { TextButton(onClick = onRetry) { Text(stringResource(R.string.retry)) } }
    } else {
        null
    }
    if (failed && t.message != null) {
        ListItem(
            onClick = { showDetails = !showDetails },
            leadingContent = leading,
            supportingContent = supporting,
            trailingContent = trailing,
            colors = itemColors,
        ) { Text(t.title) }
    } else {
        ListItem(leadingContent = leading, supportingContent = supporting, trailingContent = trailing, colors = itemColors) { Text(t.title) }
    }
}

@Composable
private fun stateText(t: Transfer): String = when (t.state) {
    TransferState.WAITING -> stringResource(R.string.state_waiting)
    TransferState.PAUSED -> stringResource(R.string.state_paused)
    TransferState.DOWNLOADING -> stringResource(R.string.state_downloading, (t.progress * 100).toInt())
    TransferState.COPYING -> stringResource(R.string.state_copying, (t.progress * 100).toInt())
    TransferState.DONE -> stringResource(R.string.state_done)
    TransferState.CANCELLED -> stringResource(R.string.state_cancelled)
    TransferState.FAILED -> stringResource(
        when (t.reason) {
            TransferWorker.REASON_DOWNLOAD -> R.string.failure_download
            TransferWorker.REASON_BAD_DOWNLOAD -> R.string.failure_bad_download
            TransferWorker.REASON_NO_SPACE -> R.string.failure_no_space
            TransferWorker.REASON_PEN -> R.string.failure_pen
            TransferWorker.REASON_PEN_MISSING -> R.string.failure_pen_missing
            else -> R.string.failure_other
        },
    )
}
