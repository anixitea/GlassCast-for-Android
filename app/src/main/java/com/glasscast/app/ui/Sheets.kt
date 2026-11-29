package com.glasscast.app.ui

import androidx.compose.foundation.clickable
import androidx.compose.ui.focus.focusRequester
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.material.icons.outlined.LibraryAddCheck
import androidx.compose.runtime.Composable
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.glasscast.app.data.EpisodeSort
import com.glasscast.app.data.FeedStore
import com.glasscast.app.data.Settings
import com.glasscast.app.data.ShowSort
import com.glasscast.app.data.ThemeMode
import com.glasscast.app.player.SleepTimer
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.util.Locale
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.draw.clip

private val SPEED_PRESETS = listOf(0.5f, 0.75f, 1f, 1.25f, 1.5f, 1.75f, 2f)

@Composable
private fun SheetLabel(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.labelMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SpeedSheet(
    speed: Float,
    accent: Color,
    onSpeedChange: (Float) -> Unit,
    onDismiss: () -> Unit
) {
    GlassSheet(
        onDismiss = onDismiss,
        containerColor = MaterialTheme.colorScheme.surfaceContainer,
        contentColor = MaterialTheme.colorScheme.onSurface
    ) {
        Column(
            Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 24.dp)
                .padding(bottom = 28.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            SheetLabel(tr("SPEED"))
            Spacer(Modifier.height(10.dp))
            Text(
                text = String.format(Locale.US, "%.2f", speed).trimEnd('0').trimEnd('.') + "×",
                style = MaterialTheme.typography.displaySmall,
                color = MaterialTheme.colorScheme.onSurface,
                textAlign = TextAlign.Center
            )
            Spacer(Modifier.height(8.dp))

            // 0.5×–3× in 0.05 steps: 50 intervals, so 49 stops between the ends.
            Slider(
                value = speed,
                onValueChange = { onSpeedChange(Math.round(it / 0.05f) * 0.05f) },
                valueRange = 0.5f..3f,
                steps = 49,
                colors = SliderDefaults.colors(
                    thumbColor = accent,
                    activeTrackColor = accent,
                    inactiveTrackColor = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.18f),
                    activeTickColor = Color.Transparent,
                    inactiveTickColor = Color.Transparent
                )
            )

            Spacer(Modifier.height(14.dp))

            Row(
                Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally)
            ) {
                SPEED_PRESETS.forEach { preset ->
                    val label = String.format(Locale.US, "%.2f", preset)
                        .trimEnd('0').trimEnd('.') + "×"
                    Pill(
                        label = label,
                        active = kotlin.math.abs(preset - speed) < 0.001f,
                        accent = accent,
                        contentPadding = PaddingValues(horizontal = 11.dp, vertical = 7.dp),
                        onClick = { onSpeedChange(preset) }
                    )
                }
            }
        }
    }
}


private val TIMER_MINUTES = listOf(5, 10, 15, 30, 45, 60, 90)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SleepSheet(
    accent: Color,
    armed: Boolean,
    remainingLabel: String,
    shakeToRestart: Boolean,
    onShakeToggle: (Boolean) -> Unit,
    onDismiss: () -> Unit
) {
    GlassSheet(
        onDismiss = onDismiss,
        containerColor = MaterialTheme.colorScheme.surfaceContainer,
        contentColor = MaterialTheme.colorScheme.onSurface
    ) {
        Column(
            Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 24.dp)
                .padding(bottom = 28.dp)
        ) {
            SheetLabel(tr("TIMER"))
            Spacer(Modifier.height(10.dp))
            Text(
                text = if (armed) remainingLabel else tr("Off"),
                style = MaterialTheme.typography.displaySmall,
                color = if (armed) accent else MaterialTheme.colorScheme.onSurface
            )
            Spacer(Modifier.height(4.dp))
            Text(
                text = tr("Volume fades over the last 15 seconds rather than cutting mid-word."),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            Spacer(Modifier.height(20.dp))

            Row(
                Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                TIMER_MINUTES.forEach { minutes ->
                    Pill(
                        label = "${minutes}m",
                        accent = accent,
                        contentPadding = PaddingValues(horizontal = 13.dp, vertical = 8.dp),
                        onClick = {
                            SleepTimer.armMinutes(minutes)
                            onDismiss()
                        }
                    )
                }
            }

            Spacer(Modifier.height(12.dp))

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Pill(
                    label = tr("End of episode"),
                    accent = accent,
                    onClick = {
                        SleepTimer.armEndOfEpisode()
                        onDismiss()
                    }
                )
                if (armed) {
                    Pill(
                        label = "+10m",
                        accent = accent,
                        onClick = { SleepTimer.addMinutes(10) }
                    )
                    Pill(
                        label = tr("Cancel"),
                        accent = accent,
                        onClick = {
                            SleepTimer.cancel()
                            onDismiss()
                        }
                    )
                }
            }

            Spacer(Modifier.height(20.dp))
            Hairline(alpha = 0.5f)
            Spacer(Modifier.height(8.dp))

            Row(
                Modifier
                    .fillMaxWidth()
                    .clickable { onShakeToggle(!shakeToRestart) }
                    .padding(vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(Modifier.weight(1f)) {
                    Text(
                        text = tr("Shake to restart"),
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
                Spacer(Modifier.size(12.dp))
                AppSwitch(
                    checked = shakeToRestart,
                    onCheckedChange = onShakeToggle,
                    colors = glassSwitchColors(accent),
                    accent = accent
                )
            }
        }
    }
}

/**
 * RSS only. Directory search lives on its own tab now — one field trying to be
 * both a search box and a URL box meant every pasted URL fired a search request
 * on the way in, and neither job read as the primary one.
 */
@OptIn(ExperimentalMaterial3Api::class)
/**
 * Add by RSS (2.3): a tray like the ⋯ menus, growing out of Library's +
 * (under it, as it's at the top), with the feed's address to paste in a
 * field of the tray's own tile and Add as its one button.
 */
@Composable
fun AddFeedPanel(expanded: Boolean, anchor: MenuAnchor?, store: FeedStore, onDismiss: () -> Unit) {
    val toast = LocalToast.current
    val scope = rememberCoroutineScope()
    GlassPanel(
        expanded = expanded,
        onDismiss = onDismiss,
        header = MenuHeader(tr("Paste an RSS feed"), tr("Add by RSS")),
        anchor = anchor
    ) { c ->
        var url by remember { mutableStateOf("") }
        var busy by remember { mutableStateOf(false) }
        var error by remember { mutableStateOf<String?>(null) }
        val focus = remember { androidx.compose.ui.focus.FocusRequester() }
        // The keyboard comes up as the tray settles: pasting is why it's open.
        LaunchedEffect(Unit) {
            delay(320)
            runCatching { focus.requestFocus() }
        }
        fun add() {
            if (busy || url.isBlank()) return
            busy = true
            error = null
            scope.launch {
                val reason = store.subscribe(url.trim())
                busy = false
                if (reason == null) {
                    toast.show(
                        tr("Added to library"),
                        store.feeds.value.lastOrNull()?.imageUrl.orEmpty(),
                        androidx.compose.material.icons.Icons.Outlined.LibraryAddCheck
                    )
                    onDismiss()
                } else {
                    error = reason
                }
            }
        }
        androidx.compose.foundation.text.BasicTextField(
            value = url,
            onValueChange = {
                url = it
                error = null
            },
            singleLine = true,
            textStyle = MaterialTheme.typography.bodyLarge.copy(color = c.ink),
            cursorBrush = androidx.compose.ui.graphics.SolidColor(c.accent),
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri, imeAction = ImeAction.Done),
            keyboardActions = androidx.compose.foundation.text.KeyboardActions(onDone = { add() }),
            modifier = Modifier
                .fillMaxWidth()
                .focusRequester(focus),
            decorationBox = { field ->
                androidx.compose.foundation.layout.Box(
                    Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .background(c.tile)
                        .padding(horizontal = 18.dp, vertical = 16.dp)
                ) {
                    if (url.isEmpty()) {
                        Text("https://example.com/feed.xml", style = MaterialTheme.typography.bodyLarge, color = c.muted, maxLines = 1)
                    }
                    field()
                }
            }
        )
        error?.let {
            Spacer(Modifier.height(8.dp))
            Text(text = it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
        }
        Spacer(Modifier.height(10.dp))
        val onAccent = if (c.accent.luminance() > 0.55f) Color(0xFF111114) else Color.White
        Row(
            Modifier
                .fillMaxWidth()
                .height(54.dp)
                .clip(RoundedCornerShape(percent = 50))
                .background(if (url.isBlank()) c.tile else c.accent)
                .clickable(enabled = url.isNotBlank() && !busy) { add() },
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (busy) {
                CircularProgressIndicator(strokeWidth = 2.dp, color = onAccent, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(10.dp))
            }
            Text(
                text = if (busy) tr("Adding…") else tr("Add"),
                style = MaterialTheme.typography.titleMedium,
                color = if (url.isBlank()) c.muted else onAccent
            )
        }
        Spacer(Modifier.height(12.dp))
        Text(
            text = tr("Looking for a show by name? Use the Search tab."),
            style = MaterialTheme.typography.bodySmall,
            color = c.muted,
            modifier = Modifier.padding(horizontal = 4.dp)
        )
        Spacer(Modifier.height(4.dp))
    }
}
