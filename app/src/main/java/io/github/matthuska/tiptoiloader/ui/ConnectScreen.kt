package io.github.matthuska.tiptoiloader.ui

import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.dp
import io.github.matthuska.tiptoiloader.R
import io.github.matthuska.tiptoiloader.pen.PenState

private data class Step(@DrawableRes val icon: Int, @StringRes val title: Int, @StringRes val body: Int)

private val STEPS = listOf(
    Step(R.drawable.ic_power_settings_new, R.string.connect_step_on, R.string.connect_step_on_body),
    Step(R.drawable.ic_lock_open, R.string.connect_step_unlock, R.string.connect_step_unlock_body),
    Step(R.drawable.ic_folder_open, R.string.connect_step_access, R.string.connect_step_access_body),
)

/** The first screen: walks through the three steps to a usable pen, showing which one is next. */
@Composable
fun ConnectScreen(state: PenState, onChoosePen: () -> Unit, modifier: Modifier = Modifier) {
    val current = when (state) {
        PenState.NoDevice -> 0
        PenState.NotMounted -> 1
        else -> 2
    }
    Box(modifier.fillMaxSize().verticalScroll(rememberScrollState()), contentAlignment = Alignment.TopCenter) {
        Column(
            Modifier.widthIn(max = 560.dp).padding(horizontal = 24.dp, vertical = 16.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Surface(color = MaterialTheme.colorScheme.primaryContainer, shape = CircleShape, modifier = Modifier.size(144.dp)) {
                Image(painterResource(R.drawable.ic_launcher_foreground), contentDescription = null)
            }
            Spacer(Modifier.height(24.dp))
            Text(stringResource(R.string.connect_title), style = MaterialTheme.typography.headlineMedium)
            Spacer(Modifier.height(24.dp))
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                STEPS.forEachIndexed { index, step ->
                    StepCard(step, number = index + 1, done = index < current, active = index == current) {
                        if (index == 2) {
                            Spacer(Modifier.height(16.dp))
                            Button(onClick = onChoosePen, contentPadding = ButtonDefaults.ButtonWithIconContentPadding) {
                                Icon(
                                    painterResource(R.drawable.ic_usb),
                                    contentDescription = null,
                                    modifier = Modifier.size(ButtonDefaults.IconSize),
                                )
                                Spacer(Modifier.width(ButtonDefaults.IconSpacing))
                                Text(stringResource(R.string.connect_access_button))
                            }
                        }
                    }
                }
            }
            Spacer(Modifier.height(24.dp))
            Text(
                stringResource(R.string.unofficial_note),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun StepCard(step: Step, number: Int, done: Boolean, active: Boolean, extra: @Composable () -> Unit) {
    val colors = MaterialTheme.colorScheme
    val doneText = stringResource(R.string.connect_step_done)
    Surface(
        color = if (active) colors.secondaryContainer else colors.surfaceContainerLow,
        contentColor = if (active) colors.onSecondaryContainer else colors.onSurfaceVariant,
        shape = MaterialTheme.shapes.large,
        modifier = Modifier.fillMaxWidth().semantics { if (done) stateDescription = doneText },
    ) {
        Row(Modifier.padding(16.dp)) {
            // Number badge: a check once the step is done.
            Surface(
                color = when {
                    done -> colors.primary
                    active -> colors.onSecondaryContainer
                    else -> colors.surfaceContainerHighest
                },
                contentColor = when {
                    done -> colors.onPrimary
                    active -> colors.secondaryContainer
                    else -> colors.onSurfaceVariant
                },
                shape = CircleShape,
                modifier = Modifier.size(32.dp),
            ) {
                Box(contentAlignment = Alignment.Center) {
                    if (done) {
                        Icon(painterResource(R.drawable.ic_check), contentDescription = null, modifier = Modifier.size(20.dp))
                    } else {
                        Text(number.toString(), style = MaterialTheme.typography.labelLarge)
                    }
                }
            }
            Spacer(Modifier.width(16.dp))
            Column(Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.height(32.dp)) {
                    Text(
                        stringResource(step.title),
                        style = if (active) MaterialTheme.typography.titleMedium else MaterialTheme.typography.bodyLarge,
                        modifier = Modifier.weight(1f),
                    )
                    Icon(painterResource(step.icon), contentDescription = null, modifier = Modifier.size(20.dp))
                }
                AnimatedVisibility(visible = active) {
                    Column {
                        Spacer(Modifier.height(4.dp))
                        Text(stringResource(step.body), style = MaterialTheme.typography.bodyMedium)
                        extra()
                    }
                }
            }
        }
    }
}
