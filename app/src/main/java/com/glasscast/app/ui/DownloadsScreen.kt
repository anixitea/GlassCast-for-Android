package com.glasscast.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AutoDelete
import androidx.compose.material.icons.outlined.DeleteSweep
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import com.glasscast.app.ui.seaglass.rowCard
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.glasscast.app.data.DownloadEntry
import com.glasscast.app.data.DownloadState
import com.glasscast.app.data.Episode
import com.glasscast.app.data.Feed
import androidx.activity.compose.BackHandler
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.TextButton
import androidx.compose.material.icons.outlined.RadioButtonUnchecked
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.luminance

/**
 * Downloads: what's saved on the phone, and what's on its way.
 *
 * In-flight downloads sit on top with their progress; finished ones below,
 * newest first, each with its size and a downloaded mark. Tap to play (it
 * plays from the file, no connection needed); swipe left to delete, as a
 * show page's swipe left queues. The select button at the top turns the marks
 * into circles: pick episodes (or all of them) and delete them together. An
 * in-flight download keeps its cancel button. The header says how much space
 * it's all using, since that's the question a downloads page exists to answer.
 */
@Composable
fun DownloadsScreen(
    downloads: Map<String, DownloadEntry>,
    episodeMap: Map<String, List<Episode>>,
    feeds: List<Feed>,
    bottomInset: Dp,
    playingGuid: String?,
    onPlay: (Episode) -> Unit,
    onRemove: (String) -> Unit,
    /** Deleting by themselves (2.3), also in Settings › Downloads. */
    keepPlayed: com.glasscast.app.data.KeepPlayed = com.glasscast.app.data.KeepPlayed.FOREVER,
    onKeepPlayed: (com.glasscast.app.data.KeepPlayed) -> Unit = {},
    keepDownloads: com.glasscast.app.data.KeepDownloads = com.glasscast.app.data.KeepDownloads.FOREVER,
    onKeepDownloads: (com.glasscast.app.data.KeepDownloads) -> Unit = {}
) {
    val feedsByUrl = remember(feeds) { feeds.associateBy { it.url } }
    val episodesByGuid = remember(episodeMap) {
        episodeMap.values.flatten().associateBy { it.guid }
    }
    val active = downloads.values
        .filter { it.state == DownloadState.QUEUED || it.state == DownloadState.RUNNING || it.state == DownloadState.FAILED }
        .sortedBy { it.addedAt }
    val done = downloads.values.filter { it.state == DownloadState.DONE }.sortedByDescending { it.addedAt }
    val bytes = done.sumOf { it.bytes }

    var selecting by rememberSaveable { mutableStateOf(false) }
    var selected by remember { mutableStateOf(emptySet<String>()) }
    var confirming by remember { mutableStateOf(false) }
    // Selection only covers what's still on the phone.
    val doneGuids = done.map { it.guid }.toSet()
    LaunchedEffect(doneGuids) {
        selected = selected intersect doneGuids
        if (doneGuids.isEmpty()) selecting = false
    }
    fun exitSelecting() {
        selecting = false
        selected = emptySet()
    }
    BackHandler(enabled = selecting) { exitSelecting() }
    if (confirming) {
        // The first chosen download stands for the set: its cover, and its
        // title when it's the only one.
        val chosen = selected.mapNotNull { downloads[it] }
        val first = chosen.firstOrNull()
        val firstEpisode = first?.let { episodesByGuid[it.guid] }
        val firstFeed = first?.let { feedsByUrl[it.feedUrl] }
        ConfirmSheet(
            artUrl = firstEpisode?.imageUrl?.ifBlank { null } ?: firstFeed?.imageUrl.orEmpty(),
            title = if (chosen.size == 1) first?.title.orEmpty() else tr("{0} downloads", chosen.size),
            subtitle = if (chosen.size == 1) firstFeed?.title else null,
            meta = formatBytes(chosen.sumOf { it.bytes }),
            action = tr("Delete"),
            icon = Icons.Outlined.DeleteOutline,
            onConfirm = {
                selected.forEach(onRemove)
                exitSelecting()
            },
            onDismiss = { confirming = false }
        )
    }

    LazyColumn(
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = bottomInset + 24.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
        modifier = Modifier
            .fillMaxSize()
            .readableWidth()
    ) {
        item(key = "header") {
            Column(
                Modifier
                    .statusBarsPadding()
                    .padding(horizontal = 8.dp)
                    .padding(top = 44.dp, bottom = 10.dp)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = tr("Downloads"),
                        style = MaterialTheme.typography.displaySmall,
                        color = MaterialTheme.colorScheme.onBackground,
                        modifier = Modifier.weight(1f)
                    )
                    if (selecting) {
                        HeaderIcon(
                            icon = com.glasscast.app.ui.liquid.LiquidIcons.SelectAll,
                            description = tr("Select all"),
                            active = selected.size == doneGuids.size
                        ) { selected = if (selected.size == doneGuids.size) emptySet() else doneGuids }
                        Spacer(Modifier.width(8.dp))
                        HeaderIcon(
                            icon = com.glasscast.app.ui.liquid.LiquidIcons.Trash,
                            description = tr("Delete"),
                            enabled = selected.isNotEmpty(),
                            tint = MaterialTheme.colorScheme.error
                        ) { confirming = true }
                        Spacer(Modifier.width(8.dp))
                        HeaderIcon(icon = com.glasscast.app.ui.liquid.LiquidIcons.Close, description = tr("Cancel")) { exitSelecting() }
                    } else {
                        // ⋯: selecting, and (2.3) deleting by themselves, each
                        // choice a page of the menu.
                        var menuOpen by remember { mutableStateOf(false) }
                        val played = keepPlayedOptions()
                        val old = keepDownloadsOptions()
                        val menuFrom = rememberMenuAnchor()
                        Box(Modifier.menuAnchor(menuFrom)) {
                            HeaderIcon(
                                icon = com.glasscast.app.ui.liquid.LiquidIcons.More,
                                description = tr("More"),
                                active = menuOpen
                            ) {
                                menuOpen = !menuOpen
                            }
                            GlassMenu(
                                expanded = menuOpen,
                                onDismiss = { menuOpen = false },
                                anchor = menuFrom,
                                content = MenuContent(
                                    header = MenuHeader(
                                        title = tr("Downloads"),
                                        subtitle = if (done.isEmpty()) "" else formatBytes(bytes)
                                    ),
                                    quick = if (done.isEmpty()) emptyList() else listOf(
                                        listOf(
                                            MenuItem(tr("Select"), com.glasscast.app.ui.liquid.LiquidIcons.Select) { selecting = true },
                                            MenuItem(tr("Select all"), com.glasscast.app.ui.liquid.LiquidIcons.SelectAll) {
                                                selecting = true
                                                selected = doneGuids
                                            }
                                        )
                                    ),
                                    groups = listOf(
                                        listOf(
                                            MenuItem(
                                                tr("Delete played downloads"),
                                                Icons.Outlined.DeleteSweep,
                                                detail = played.firstOrNull { it.first == keepPlayed }?.second,
                                                page = {
                                                    MenuPage(
                                                        tr("Delete played downloads"),
                                                        listOf(played.map { (keep, label) ->
                                                            MenuItem(label, checked = keep == keepPlayed) { onKeepPlayed(keep) }
                                                        })
                                                    )
                                                }
                                            ),
                                            MenuItem(
                                                tr("Delete old downloads"),
                                                Icons.Outlined.AutoDelete,
                                                detail = old.firstOrNull { it.first == keepDownloads }?.second,
                                                page = {
                                                    MenuPage(
                                                        tr("Delete old downloads"),
                                                        listOf(old.map { (keep, label) ->
                                                            MenuItem(label, checked = keep == keepDownloads) { onKeepDownloads(keep) }
                                                        })
                                                    )
                                                }
                                            )
                                        )
                                    )
                                )
                            )
                        }
                    }
                }
                Text(
                    text = when {
                        selecting -> tr("{0} selected", selected.size)
                        done.isEmpty() && active.isEmpty() -> tr("Episodes you save to listen offline")
                        else -> tr(if (done.size == 1) tr("{0} episode · {1} on this phone") else tr("{0} episodes · {1} on this phone"), done.size, formatBytes(bytes))
                    },
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        if (done.isEmpty() && active.isEmpty()) {
            item(key = "empty") {
                Column(
                    Modifier
                        .fillMaxWidth()
                        .padding(top = 60.dp, start = 24.dp, end = 24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Icon(
                        com.glasscast.app.ui.liquid.LiquidIcons.Downloads,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(44.dp)
                    )
                    Spacer(Modifier.height(12.dp))
                    Text(
                        text = tr("Nothing downloaded yet"),
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onBackground
                    )
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = tr("Long-press any episode and choose Download to keep it for when you're offline."),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }

        items(active, key = { "active:" + it.guid }) { entry ->
            val episode = episodesByGuid[entry.guid]
            DownloadRow(
                entry = entry,
                episode = episode,
                feed = feedsByUrl[entry.feedUrl],
                playing = false,
                onClick = {},
                onRemove = { onRemove(entry.guid) }
            )
        }
        items(done, key = { "done:" + it.guid }) { entry ->
            val episode = episodesByGuid[entry.guid]
            SwipeToDelete(onDelete = { onRemove(entry.guid) }, enabled = !selecting) {
                DownloadRow(
                    entry = entry,
                    episode = episode,
                    feed = feedsByUrl[entry.feedUrl],
                    playing = entry.guid == playingGuid,
                    selecting = selecting,
                    selected = entry.guid in selected,
                    onClick = {
                        if (selecting) {
                            selected = if (entry.guid in selected) selected - entry.guid else selected + entry.guid
                        } else {
                            episode?.let(onPlay)
                        }
                    },
                    onRemove = { onRemove(entry.guid) }
                )
            }
        }
    }
}

@Composable
private fun DownloadRow(
    entry: DownloadEntry,
    episode: Episode?,
    feed: Feed?,
    playing: Boolean,
    onClick: () -> Unit,
    onRemove: () -> Unit,
    selecting: Boolean = false,
    selected: Boolean = false
) {
    // A light wash of the show's own color, so shows tell apart at a glance.
    val (showColors, _) = rememberArtworkColors(feed?.imageUrl.orEmpty().ifBlank { episode?.imageUrl.orEmpty() })
    val wash by androidx.compose.animation.animateColorAsState(showColors.elevated, androidx.compose.animation.core.tween(400), label = "rowWash")
    val art = episode?.imageUrl?.ifBlank { null } ?: feed?.imageUrl.orEmpty()
    // The episode's menu, from its ⋯ or by holding the row (2.4), the row
    // swelling and lifting as it opens (holdForMenu).
    val hasMenu = entry.state == DownloadState.DONE && !selecting && episode != null && episodeMenuAvailable()
    var menuOpen by remember { mutableStateOf(false) }
    var held by remember { mutableStateOf(false) }
    val row = rememberMenuAnchor()
    Row(
        Modifier
            .fillMaxWidth()
            .menuAnchor(row, 20.dp)
            .rowCard(if (com.glasscast.app.ui.seaglass.LocalSea.current != null) showColors.meshAccent else wash)
            .holdForMenu(
                row,
                enabled = entry.state == DownloadState.DONE && (selecting || episode != null),
                onClick = onClick,
                onHold = if (hasMenu) ({
                    held = true
                    menuOpen = true
                }) else null
            )
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Artwork(url = art, sizeDp = 56.dp, corner = 11.dp)
        Spacer(Modifier.width(13.dp))
        Column(Modifier.weight(1f)) {
            Text(
                text = (feed?.title ?: "").uppercase(),
                style = MaterialTheme.typography.labelMedium,
                color = if (playing) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(Modifier.height(3.dp))
            Text(
                text = episode?.title ?: entry.title,
                style = com.glasscast.app.ui.seaglass.rowTitleStyle(),
                color = MaterialTheme.colorScheme.onBackground,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(Modifier.height(6.dp))
            when (entry.state) {
                DownloadState.DONE -> Text(
                    text = formatBytes(entry.bytes) + if (episode == null) " · " + tr("no longer in your library") else "",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                DownloadState.FAILED -> Text(
                    text = tr("Download failed — remove it and try again"),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error
                )
                else -> LinearProgressIndicator(
                    progress = { entry.progress },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(4.dp)
                        .clip(CircleShape)
                )
            }
        }
        Spacer(Modifier.width(10.dp))
        if (hasMenu && episode != null) {
            // Every row here is downloaded, so the mark that said so is now
            // the episode's ⋯ (2.3): play it, queue it, mark it, delete it.
            EpisodeMoreButton(
                episode = episode,
                expanded = menuOpen,
                onExpandedChange = {
                    if (it) held = false
                    menuOpen = it
                },
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                size = 40.dp,
                anchor = if (held) PressedAnchor else null
            )
        } else if (entry.state == DownloadState.DONE) {
            // While selecting, a circle that fills when picked.
            Box(Modifier.size(40.dp), contentAlignment = Alignment.Center) {
                Icon(
                    imageVector = when {
                        !selecting -> com.glasscast.app.ui.liquid.LiquidIcons.Downloads
                        selected -> Icons.Filled.CheckCircle
                        else -> Icons.Outlined.RadioButtonUnchecked
                    },
                    contentDescription = when {
                        !selecting -> tr("Downloaded")
                        selected -> tr("{0} selected", 1)
                        else -> null
                    },
                    tint = if (selecting && !selected) MaterialTheme.colorScheme.onSurfaceVariant else showColors.accent,
                    modifier = Modifier.size(24.dp)
                )
            }
        } else {
            Box(
                Modifier
                    .size(40.dp)
                    .clip(CircleShape)
                    .clickable(onClick = onRemove),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Outlined.Close,
                    contentDescription = tr("Cancel download"),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(22.dp)
                )
            }
        }
    }
}

/**
 * The download state, sized to sit in an episode row's detail line: a small
 * filling ring while downloading, a check once it's on the phone, a warning if
 * it failed, and nothing at all otherwise.
 */
@Composable
fun DownloadBadge(entry: DownloadEntry?, modifier: Modifier = Modifier) {
    when (entry?.state) {
        // The tab bar's own glyph, as everywhere a download is shown (2.3).
        DownloadState.DONE -> Icon(
            com.glasscast.app.ui.liquid.LiquidIcons.Downloads,
            contentDescription = tr("Downloaded"),
            tint = MaterialTheme.colorScheme.primary,
            modifier = modifier.size(16.dp)
        )
        DownloadState.QUEUED, DownloadState.RUNNING -> CircularProgressIndicator(
            progress = { entry.progress.coerceAtLeast(0.04f) },
            strokeWidth = 2.dp,
            color = MaterialTheme.colorScheme.primary,
            trackColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.2f),
            modifier = modifier.size(14.dp)
        )
        DownloadState.FAILED -> Icon(
            Icons.Filled.ErrorOutline,
            contentDescription = tr("Download failed"),
            tint = MaterialTheme.colorScheme.error,
            modifier = modifier.size(16.dp)
        )
        null -> Unit
    }
}

internal fun formatBytes(bytes: Long): String = when {
    bytes >= 1_000_000_000 -> String.format("%.1f GB", bytes / 1_000_000_000.0)
    bytes >= 1_000_000 -> String.format("%.0f MB", bytes / 1_000_000.0)
    bytes > 0 -> "${bytes / 1000} KB"
    else -> "0 MB"
}

/** A round header button, as on the other pages' top bars. */
@Composable
private fun HeaderIcon(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    description: String,
    enabled: Boolean = true,
    active: Boolean = false,
    tint: Color = MaterialTheme.colorScheme.onSurface,
    onClick: () -> Unit
) {
    // Sea Glass: a pebble of clear glass, or of the accent's glass when on.
    val tokens = com.glasscast.app.ui.seaglass.LocalSea.current
    if (tokens != null) {
        val glass = if (active) tokens.brand else tokens.fog
        com.glasscast.app.ui.seaglass.GlassButton(
            onClick = onClick,
            pigment = glass,
            dark = tokens.dark,
            enabled = enabled,
            seed = icon.name.hashCode(),
            modifier = Modifier.size(44.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = description,
                tint = if (tint == MaterialTheme.colorScheme.onSurface) glass.ink else tint,
                modifier = Modifier.size(22.dp)
            )
        }
        return
    }
    // Liquid Glass: Apple's toolbar glass (a pane lifted off the page).
    val liquid = com.glasscast.app.ui.liquid.LocalLiquid.current
    Box(
        Modifier
            .size(44.dp)
            .then(
                if (liquid != null && !active) with(com.glasscast.app.ui.liquid.Panes) { Modifier.pane(liquid) }
                else Modifier
            )
            .clip(CircleShape)
            .background(
                if (active) MaterialTheme.colorScheme.primary.copy(alpha = 0.18f)
                else if (liquid != null) Color.Transparent
                else MaterialTheme.colorScheme.onBackground.copy(alpha = 0.08f)
            )
            .clickable(enabled = enabled, onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            imageVector = icon,
            contentDescription = description,
            tint = when {
                !enabled -> MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.4f)
                active -> MaterialTheme.colorScheme.primary
                else -> tint
            },
            modifier = Modifier.size(22.dp)
        )
    }
}
