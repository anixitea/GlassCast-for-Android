package com.glasscast.app.ui

import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.Color
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import dev.chrisbanes.haze.hazeSource
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.glasscast.app.data.Episode
import com.glasscast.app.data.Feed
import com.glasscast.app.data.HistoryEntry
import com.glasscast.app.data.ListenStats
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

/**
 * Library > History: every episode you've listened to, most recent first,
 * under the day you last played it. Each row says how far you got, played
 * or the time that's left, and tapping it plays it from there. Clear empties
 * it. Episodes from shows you've since unfollowed drop out (there's nothing
 * left to play).
 *
 * 2.1: a search field (an episode's title or its show's), and over the list
 * the listening card. 2.3: it's a week, a month or a year, any of them back
 * to when counting began, with each bar a day to tap (ListeningCard). It
 * appears once anything has been counted; stats count from 2.1 on.
 */
@Composable
fun HistorySheet(
    entries: List<HistoryEntry>,
    episodeMap: Map<String, List<Episode>>,
    feeds: List<Feed>,
    onPlay: (Episode) -> Unit,
    onClear: () -> Unit,
    onDismiss: () -> Unit,
    stats: ListenStats? = null
) {
    val byGuid = remember(episodeMap) { episodeMap.values.asSequence().flatten().associateBy { it.guid } }
    val feedsByUrl = remember(feeds) { feeds.associateBy { it.url } }
    val rows = remember(entries, byGuid) {
        entries.mapNotNull { e -> byGuid[e.guid]?.let { e to it } }
    }
    var query by rememberSaveable { mutableStateOf("") }
    val shown = remember(rows, query, feedsByUrl) {
        val q = query.trim()
        if (q.isEmpty()) rows
        else rows.filter { (_, ep) ->
            ep.title.contains(q, ignoreCase = true) ||
                feedsByUrl[ep.feedUrl]?.title?.contains(q, ignoreCase = true) == true
        }
    }
    val days = remember(shown) { shown.groupBy { historyDay(it.first.at) }.toList() }

    val statDays = stats?.days?.collectAsStateWithLifecycle()?.value
    val anyListening = remember(statDays) { statDays?.values?.any { it.listenedMs > 0 } == true }

    // In the menus' colors and shape (2.3), the list running under the
    // gesture bar into a blur, as the Library's pages do, instead of
    // stopping at a hard edge above it.
    val liquid = com.glasscast.app.ui.liquid.LocalLiquid.current
    val tray = trayColors()
    val ground = if (liquid != null) MaterialTheme.colorScheme.surfaceContainer else tray.tray
    val navInset = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    val listHaze = remember { dev.chrisbanes.haze.HazeState() }
    GlassSheet(
        onDismiss = onDismiss,
        containerColor = ground,
        contentColor = MaterialTheme.colorScheme.onSurface,
        tray = true
    ) {
        Column(
            Modifier
                .fillMaxWidth()
                .imePadding()
        ) {
            Row(
                Modifier
                    .fillMaxWidth()
                    .padding(start = 20.dp, end = 12.dp, bottom = 6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = tr("History"),
                    style = MaterialTheme.typography.headlineMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.weight(1f)
                )
                if (rows.isNotEmpty()) {
                    Text(
                        text = tr("Clear history"),
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier
                            .clip(CircleShape)
                            .clickable { onClear() }
                            .padding(horizontal = 10.dp, vertical = 8.dp)
                    )
                }
            }
            if (rows.isNotEmpty()) {
                HistorySearchField(
                    query = query,
                    onQuery = { query = it },
                    modifier = Modifier.padding(horizontal = 20.dp, vertical = 6.dp)
                )
            }
            if (rows.isEmpty()) {
                Text(
                    text = tr("Nothing here yet"),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier
                        .navigationBarsPadding()
                        .padding(horizontal = 20.dp, vertical = 16.dp)
                        .padding(bottom = 12.dp)
                )
            } else {
                Box(Modifier.weight(1f, fill = false)) {
                LazyColumn(
                    modifier = if (liquid != null) {
                        // Glass: the sheet floats above the foot of the screen,
                        // see-through, so the list just fades out into its
                        // round foot. The blur under the gesture bar drew its
                        // ground solid there, a hard band across the glass.
                        Modifier
                            .graphicsLayer { compositingStrategy = androidx.compose.ui.graphics.CompositingStrategy.Offscreen }
                            .drawWithContent {
                                drawContent()
                                val fade = 44.dp.toPx()
                                drawRect(
                                    brush = androidx.compose.ui.graphics.Brush.verticalGradient(
                                        0f to Color.Black,
                                        1f to Color.Transparent,
                                        startY = size.height - fade,
                                        endY = size.height
                                    ),
                                    topLeft = androidx.compose.ui.geometry.Offset(0f, size.height - fade),
                                    size = androidx.compose.ui.geometry.Size(size.width, fade),
                                    blendMode = androidx.compose.ui.graphics.BlendMode.DstIn
                                )
                            }
                    } else {
                        Modifier.hazeSource(listHaze)
                    },
                    contentPadding = PaddingValues(bottom = if (liquid != null) 28.dp else navInset + 60.dp)
                ) {
                    // The week, folded away while searching: the results
                    // are what you're looking for then.
                    if (stats != null && statDays != null && anyListening) {
                        item(key = "week", contentType = "week") {
                            // The plain one: inside the Box, the Column's own doesn't apply.
                            androidx.compose.animation.AnimatedVisibility(
                                visible = query.isBlank(),
                                enter = expandVertically(spring(dampingRatio = 0.9f, stiffness = 420f)) + fadeIn(tween(180, delayMillis = 60)),
                                exit = shrinkVertically(spring(dampingRatio = 0.9f, stiffness = 420f)) + fadeOut(tween(120))
                            ) {
                                ListeningCard(
                                    stats = stats,
                                    days = statDays,
                                    feedsByUrl = feedsByUrl,
                                    modifier = Modifier.padding(start = 20.dp, end = 20.dp, top = 8.dp, bottom = 4.dp)
                                )
                            }
                        }
                    }
                    if (shown.isEmpty()) {
                        item(key = "none", contentType = "none") {
                            Text(
                                text = tr("No matches"),
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier
                                    .animateItem()
                                    .padding(horizontal = 20.dp, vertical = 16.dp)
                            )
                        }
                    }
                    days.forEach { (day, list) ->
                        item(key = "day:$day", contentType = "day") {
                            Text(
                                text = day.uppercase(),
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier
                                    .animateItem()
                                    .padding(start = 20.dp, top = 14.dp, bottom = 4.dp)
                            )
                        }
                        items(list, key = { "h:" + it.first.guid }, contentType = { "row" }) { (_, episode) ->
                            val feed = feedsByUrl[episode.feedUrl]
                            val status = when {
                                episode.effectivelyPlayed -> tr("Played")
                                episode.durationMs > 0 && episode.positionMs > 0 ->
                                    tr("{0} left", formatCompact((episode.durationMs - episode.positionMs).coerceAtLeast(0L)))
                                else -> ""
                            }
                            // Rows slide into place as a search narrows the
                            // list, instead of the list redrawing in one jump.
                            Row(
                                Modifier
                                    .animateItem()
                                    .fillMaxWidth()
                                    .clickable {
                                        onPlay(episode)
                                        onDismiss()
                                    }
                                    .padding(horizontal = 20.dp, vertical = 9.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                Artwork(
                                    url = episode.imageUrl.ifBlank { feed?.imageUrl.orEmpty() },
                                    sizeDp = 52.dp,
                                    corner = 10.dp
                                )
                                Column(Modifier.weight(1f)) {
                                    Text(
                                        text = episode.title,
                                        style = MaterialTheme.typography.titleSmall,
                                        color = MaterialTheme.colorScheme.onSurface,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = listOfNotNull(
                                            feed?.title?.takeIf { it.isNotBlank() },
                                            status.takeIf { it.isNotBlank() }
                                        ).joinToString(" · "),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                // The episode's ⋯, as on every other list (2.3).
                                var menuOpen by remember { mutableStateOf(false) }
                                EpisodeMoreButton(
                                    episode = episode,
                                    expanded = menuOpen,
                                    onExpandedChange = { menuOpen = it },
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    size = 38.dp
                                )
                            }
                        }
                    }
                }
                if (liquid == null) {
                    BottomGlassFade(
                        hazeState = listHaze,
                        pageColor = ground,
                        height = { navInset + 56.dp },
                        modifier = Modifier.align(Alignment.BottomCenter)
                    )
                }
                }
            }
        }
    }
}

/** History's search: a field in the shape of Library's, with a clear button once there's text. */
@Composable
private fun HistorySearchField(query: String, onQuery: (String) -> Unit, modifier: Modifier = Modifier) {
    val sea = com.glasscast.app.ui.seaglass.LocalSea.current
    Row(
        modifier
            .fillMaxWidth()
            .height(46.dp)
            .glassField(MaterialTheme.colorScheme.onSurface.copy(alpha = 0.07f), 23.dp)
            .then(if (sea != null) Modifier.border(0.75.dp, sea.hairline, RoundedCornerShape(23.dp)) else Modifier)
            .padding(start = 16.dp, end = 6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            Icons.Filled.Search,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(19.dp)
        )
        Spacer(Modifier.width(12.dp))
        Box(Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
            if (query.isEmpty()) {
                Text(
                    text = tr("Search your history"),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1
                )
            }
            BasicTextField(
                value = query,
                onValueChange = onQuery,
                singleLine = true,
                textStyle = MaterialTheme.typography.bodyMedium.copy(color = MaterialTheme.colorScheme.onSurface),
                cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                modifier = Modifier.fillMaxWidth()
            )
        }
        AnimatedVisibility(visible = query.isNotEmpty(), enter = fadeIn(tween(120)), exit = fadeOut(tween(120))) {
            Box(
                Modifier
                    .size(36.dp)
                    .clip(CircleShape)
                    .clickable { onQuery("") },
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    Icons.Filled.Close,
                    contentDescription = tr("Clear"),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(18.dp)
                )
            }
        }
    }
}

private val historyDayFormat = SimpleDateFormat("EEEE, d MMM", Locale.getDefault())

/** The calendar day [at] falls on, as a heading: Today, Yesterday, or the date. Also the car's History and Latest headings. */
internal fun historyDay(at: Long): String {
    if (at <= 0) return tr("Earlier")
    val day = Calendar.getInstance().apply {
        timeInMillis = at
        set(Calendar.HOUR_OF_DAY, 0); set(Calendar.MINUTE, 0); set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0)
    }
    val today = Calendar.getInstance().apply {
        set(Calendar.HOUR_OF_DAY, 0); set(Calendar.MINUTE, 0); set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0)
    }
    val diff = ((today.timeInMillis - day.timeInMillis) / 86_400_000L).toInt()
    return when (diff) {
        0 -> tr("Today")
        1 -> tr("Yesterday")
        else -> historyDayFormat.format(Date(at))
    }
}
