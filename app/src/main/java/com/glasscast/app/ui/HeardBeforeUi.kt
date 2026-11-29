package com.glasscast.app.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandHorizontally
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkHorizontally
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Done
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.glasscast.app.data.Episode
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

/**
 * Heard before (2.1), in the app: the tag on an episode row and the sheet it
 * opens. Which episodes get one is HeardBefore.find, worked out once in
 * GlassCastRoot and handed down to every row through [LocalHeardBefore], so
 * no screen has to carry it.
 */
@Immutable
class HeardBeforeTags(
    /** Unplayed episodes that look like one you've played, by guid, to when (0 when not known). */
    val heard: Map<String, Long>,
    val open: (Episode) -> Unit
)

val LocalHeardBefore = compositionLocalOf { HeardBeforeTags(emptyMap()) {} }

/**
 * The tag, after an episode row's length. It fades and widens in when the
 * guess arrives (it's worked out after the library loads) and folds away
 * when the episode is played or you say it's not the same.
 */
@Composable
fun RowScope.HeardBeforeChip(episode: Episode) {
    val tags = LocalHeardBefore.current
    AnimatedVisibility(
        visible = episode.guid in tags.heard,
        enter = fadeIn(tween(180)) + expandHorizontally(spring(dampingRatio = 0.9f, stiffness = 420f)),
        exit = fadeOut(tween(140)) + shrinkHorizontally(spring(dampingRatio = 0.9f, stiffness = 420f))
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Spacer(Modifier.width(8.dp))
            Pill(
                label = tr("Heard before"),
                active = true,
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                onClick = { tags.open(episode) }
            )
        }
    }
}

/**
 * What the tag opens: the episode, when you played the one it matches, and
 * the two answers. Mark as played, or Not the same, which keeps the tag off
 * that episode for good.
 */
@Composable
fun HeardBeforeSheet(
    episode: Episode,
    artUrl: String,
    showTitle: String,
    heardAt: Long,
    onMarkPlayed: () -> Unit,
    onNotSame: () -> Unit,
    onDismiss: () -> Unit
) {
    val accent = MaterialTheme.colorScheme.primary
    val haptics = rememberHaptics()
    GlassSheet(onDismiss = onDismiss) {
        Column(
            Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 24.dp)
                .padding(bottom = 28.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Artwork(url = artUrl, sizeDp = 64.dp, corner = 13.dp)
                Spacer(Modifier.width(14.dp))
                Column(Modifier.weight(1f)) {
                    Text(
                        text = episode.title,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                    if (showTitle.isNotBlank()) {
                        Text(
                            text = showTitle,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
            Spacer(Modifier.height(20.dp))
            Text(
                text = if (heardAt > 0L) tr("You played this on {0}", heardDate(heardAt)) else tr("You've played this before"),
                style = MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.onSurface
            )
            Spacer(Modifier.height(20.dp))
            SheetPillButton(
                label = tr("Mark as played"),
                icon = Icons.Filled.Done,
                fill = accent.copy(alpha = 0.16f),
                ink = accent,
                onClick = {
                    haptics.play(Haptic.ToggleOn)
                    onMarkPlayed()
                    onDismiss()
                }
            )
            Spacer(Modifier.height(10.dp))
            SheetPillButton(
                label = tr("Not the same"),
                icon = null,
                fill = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.08f),
                ink = MaterialTheme.colorScheme.onSurface,
                onClick = {
                    onNotSame()
                    onDismiss()
                }
            )
        }
    }
}

/** "August 14", in the phone's language and order; with the year when it isn't this one. */
internal fun heardDate(at: Long): String {
    val locale = Locale.getDefault()
    val then = Calendar.getInstance().apply { timeInMillis = at }
    val sameYear = then.get(Calendar.YEAR) == Calendar.getInstance().get(Calendar.YEAR)
    val pattern = android.text.format.DateFormat.getBestDateTimePattern(locale, if (sameYear) "MMMMd" else "MMMMdyyyy")
    return SimpleDateFormat(pattern, locale).format(Date(at))
}
