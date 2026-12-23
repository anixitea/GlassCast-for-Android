package com.glasscast.app.ui

import dev.chrisbanes.haze.hazeSource
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.ExperimentalFoundationApi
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
import androidx.compose.foundation.background
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Refresh
import com.glasscast.app.ui.liquid.liquidBackdrop
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.foundation.border
import com.glasscast.app.ui.seaglass.rowCard
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.glasscast.app.data.Episode
import com.glasscast.app.data.Feed

/**
 * Everything new across every subscription, newest first.
 *
 * The Library answers "what do I listen to"; this answers "what should I play
 * now", which is the question people actually open a podcast app with. Without
 * it, hearing a new episode means visiting shows one at a time to check.
 */
@OptIn(ExperimentalFoundationApi::class, androidx.compose.material3.ExperimentalMaterial3Api::class)
@Composable
fun LatestScreen(
    feeds: List<Feed>,
    episodeMap: Map<String, List<Episode>>,
    bottomInset: Dp,
    hidePlayed: Boolean,
    onHidePlayedChange: (Boolean) -> Unit,
    refreshing: Boolean,
    onRefresh: () -> Unit,
    onPlay: (Episode) -> Unit,
    /** An episode swiped left: downloads it, or cancels or removes its download. */
    onDownload: (Episode) -> Unit = {},
    onTogglePlayed: (Episode) -> Unit = {},
    playingGuid: String? = null,
    isPlaying: Boolean = false,
    downloads: Map<String, com.glasscast.app.data.DownloadEntry> = emptyMap()
) {
    val haptics = rememberHaptics()
    var downloadedOnly by rememberSaveable { mutableStateOf(false) }
    val feedsByUrl = remember(feeds) { feeds.associateBy { it.url } }

    val all = remember(episodeMap, feeds) {
        episodeMap
            .filterKeys { feedsByUrl.containsKey(it) }
            .values
            .flatten()
            .sortedByDescending { it.pubDate }
            // A cap, not a page: past a couple of hundred this stops being a
            // list of what's new and starts being the whole library again.
            .take(200)
    }

    val latest = remember(all, hidePlayed, downloadedOnly, downloads) {
        (if (hidePlayed) all.filterNot { it.effectivelyPlayed } else all)
            .let { list -> if (downloadedOnly) list.filter { downloads[it.guid]?.state == com.glasscast.app.data.DownloadState.DONE } else list }
    }

    val list = rememberLazyListState()
    val collapse = rememberTitleCollapse(list)
    val pageHaze = rememberPageHaze()
    // Material Glass: what the small title's pill looks through to.
    val pageGlass = com.glasscast.app.ui.liquid.rememberPageBackdrop(MaterialTheme.colorScheme.background)
    OnTabAgain(list)
    Box(Modifier.fillMaxSize()) {
        val pullState = androidx.compose.material3.pulltorefresh.rememberPullToRefreshState()
        androidx.compose.material3.pulltorefresh.PullToRefreshBox(
            isRefreshing = refreshing,
            onRefresh = {
                haptics.play(Haptic.Select)
                onRefresh()
            },
            state = pullState,
            modifier = Modifier.fillMaxSize(),
            indicator = {
                CookieRefreshIndicator(
                    state = pullState,
                    refreshing = refreshing,
                    modifier = Modifier
                        .align(Alignment.TopCenter)
                        .statusBarsPadding()
                )
            }
        ) {
            LazyColumn(
                state = list,
                contentPadding = PaddingValues(bottom = bottomInset + 24.dp),
                modifier = Modifier.followTheme().fillMaxSize().hazeSource(pageHaze).liquidBackdrop(pageGlass).readableWidth()
            ) {
                item(key = "header") {
                    LatestHeader(
                        unplayed = if (all.isEmpty()) null else all.count { !it.effectivelyPlayed },
                        shows = feeds.size,
                        titleModifier = Modifier.bigTitleFade { collapse.value },
                        hidePlayed = hidePlayed,
                        onHidePlayed = { onHidePlayedChange(!hidePlayed) },
                        downloadedOnly = if (downloads.values.any { it.state == com.glasscast.app.data.DownloadState.DONE }) downloadedOnly else null,
                        onDownloadedOnly = { downloadedOnly = !downloadedOnly }
                    )
                }
                itemsIndexed(latest, key = { _, it -> it.guid }) { index, episode ->
                    EpisodeSwipes(
                        accent = MaterialTheme.colorScheme.primary,
                        download = downloads[episode.guid],
                        onDownload = { onDownload(episode) },
                        played = episode.effectivelyPlayed,
                        onTogglePlayed = { onTogglePlayed(episode) },
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = rowGap())
                    ) {
                        LatestRow(
                            episode = episode,
                            feed = feedsByUrl[episode.feedUrl],
                            playing = episode.guid == playingGuid,
                            isPlaying = isPlaying,
                            download = downloads[episode.guid],
                            first = index == 0,
                            last = index == latest.lastIndex,
                            onClick = { onPlay(episode) }
                        )
                    }
                }
            }
        }
        PageTop(tr("Latest"), list, collapse, pageHaze, pageGlass)
        // Refreshing belongs where the new episodes appear, not only on
        // the Library tab: this is the screen you check for them.
        PageButtons(pageGlass, one = true) {
            BarButton(Icons.Filled.Refresh, tr("Refresh all shows"), spinning = refreshing, enabled = !refreshing) {
                haptics.play(Haptic.Tap)
                onRefresh()
            }
        }
    }
}

/** Latest's title, how much is waiting, and what the list leaves out. */
@Composable
private fun LatestHeader(
    /** Null with nothing in the list at all. */
    unplayed: Int?,
    shows: Int,
    titleModifier: Modifier,
    hidePlayed: Boolean,
    onHidePlayed: () -> Unit,
    /** Null while nothing's downloaded, when there's nothing to choose. */
    downloadedOnly: Boolean?,
    onDownloadedOnly: () -> Unit
) {
    Column(Modifier.padding(horizontal = 20.dp)) {
        Spacer(Modifier.statusBarsPadding().height(PageTitleTop))
        Text(
            text = tr("Latest"),
            style = MaterialTheme.typography.displaySmall,
            color = MaterialTheme.colorScheme.onBackground,
            modifier = titleModifier
        )
        Spacer(Modifier.height(4.dp))
        Text(
            text = if (unplayed == null) tr("Nothing yet") else tr("{0} unplayed across {1} shows", unplayed, shows),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Spacer(Modifier.height(12.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Pill(label = tr("Hide played"), active = hidePlayed, icon = OwnGlyphs.HidePlayed, onClick = onHidePlayed)
            if (downloadedOnly != null) Pill(label = tr("Downloaded"), active = downloadedOnly, icon = com.glasscast.app.ui.liquid.LiquidIcons.Downloads, onClick = onDownloadedOnly)
        }
        Spacer(Modifier.height(14.dp))
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun LatestRow(
    episode: Episode,
    feed: Feed?,
    playing: Boolean,
    isPlaying: Boolean,
    download: com.glasscast.app.data.DownloadEntry? = null,
    /** Where it is in the list: the ends of a group are round. */
    first: Boolean = false,
    last: Boolean = false,
    /** In History: when you played it, said in place of when it came out. Heard ones aren't dimmed there, they all are. */
    heard: String? = null,
    onClick: () -> Unit
) {
    // The ⋯ menu, opened from its button or by holding the row (2.3). Held,
    // the row swells and lifts and the menu grows out of it (holdForMenu).
    var menuOpen by remember { mutableStateOf(false) }
    var held by remember { mutableStateOf(false) }
    val row = rememberMenuAnchor()
    val hasMenu = episodeMenuAvailable()
    // A light wash of the show's own color, so shows tell apart at a glance.
    val (showColors, _) = rememberArtworkColors(feed?.imageUrl.orEmpty().ifBlank { episode.imageUrl.orEmpty() })
    // Sea Glass: a paper card, its show's glass color washed in from the
    // cover's side and fading across.
    val tokens = com.glasscast.app.ui.seaglass.LocalSea.current
    val wash by androidx.compose.animation.animateColorAsState(rowColor(showColors), androidx.compose.animation.core.tween(400), label = "rowWash")
    val played = episode.effectivelyPlayed
    val art = episode.imageUrl.ifBlank { feed?.imageUrl.orEmpty() }
    val started = episode.positionMs > 1_000 && !played && episode.durationMs > 0

    // Opaque card, fade on contents only — the swipe reveal behind must stay
    // hidden until the card moves. See SwipeToQueue.
    Row(
        Modifier
            .fillMaxWidth()
            .menuAnchor(row, 20.dp)
            .then(groupedRow(wash, playing, first, last, row) ?: Modifier.rowCard(wash))
            .holdForMenu(row, onClick = onClick, onHold = if (hasMenu) ({
                held = true
                menuOpen = true
            }) else null)
            .padding(start = 14.dp, end = 8.dp, top = 12.dp, bottom = 9.dp),
        horizontalArrangement = Arrangement.spacedBy(13.dp)
    ) {
    Row(
        Modifier
            .weight(1f)
            .alpha(if (played && !playing && heard == null) 0.55f else 1f),
        horizontalArrangement = Arrangement.spacedBy(13.dp)
    ) {
        // Cover on every row, unlike the show page — here the list spans shows,
        // so the artwork is what tells you which one you're looking at.
        Artwork(url = art, sizeDp = 56.dp, corner = 14.dp)

        Column(Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (playing) {
                    Equalizer(
                        color = MaterialTheme.colorScheme.primary,
                        playing = isPlaying,
                        size = 12.dp
                    )
                    Spacer(Modifier.width(7.dp))
                }
                Text(
                    text = buildString {
                        append((heard ?: formatDate(episode.pubDate)).uppercase())
                        feed?.title?.takeIf { it.isNotBlank() }?.let { if (isNotEmpty()) append(" · "); append(it.uppercase()) }
                    },
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Spacer(Modifier.height(3.dp))
            Text(
                text = marked(episode.title),
                style = com.glasscast.app.ui.seaglass.rowTitleStyle(),
                color = MaterialTheme.colorScheme.onBackground,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(Modifier.height(8.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                LengthPill(
                    label = if (started) {
                        tr("{0} left", formatCompact(episode.durationMs - episode.positionMs))
                    } else {
                        formatCompact(episode.durationMs)
                    }
                )
                HeardBeforeChip(episode)
                if (download != null) {
                    Spacer(Modifier.width(8.dp))
                    DownloadBadge(download)
                }
                if (started) {
                    Spacer(Modifier.padding(horizontal = 6.dp))
                    LinearProgressIndicator(
                        progress = { episode.progress },
                        modifier = Modifier
                            .weight(1f)
                            .height(2.dp),
                        color = MaterialTheme.colorScheme.primary,
                        trackColor = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.12f),
                        gapSize = 0.dp,
                        drawStopIndicator = {}
                    )
                } else {
                    Spacer(Modifier.weight(1f))
                }
                if (hasMenu) {
                    Spacer(Modifier.width(8.dp))
                    EpisodeMoreButton(
                        episode = episode,
                        expanded = menuOpen,
                        onExpandedChange = {
                            if (it) held = false
                            menuOpen = it
                        },
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        place = MenuPlace.LIST,
                        size = 32.dp,
                        anchor = if (held) PressedAnchor else null
                    )
                }
            }
        }
    }
    }
}
