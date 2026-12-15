package com.glasscast.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.layout.width
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.rememberTextMeasurer
import com.glasscast.app.GlassCastApp
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.glasscast.app.data.Chapter
import com.glasscast.app.data.Episode
import com.glasscast.app.data.EpisodeExtras
import com.glasscast.app.data.Feed

private enum class InfoTab(val label: String) { TRANSCRIPT(tr("Transcript")), CHAPTERS(tr("Chapters")), NOTES(tr("Notes")) }

/**
 * Notes, chapters and transcript without a container — the Info tab of the
 * player's pull-up panel.
 *
 * Chapter sourcing, in order of how good the data is and inverse order of how
 * often it's there: a <podcast:chapters> JSON file, then timestamps parsed out
 * of the show notes. Most feeds only give you the second.
 * [showHeader] is off in the panel, where the
 * compact header already names the episode; [listModifier] lets the panel's
 * lists fill it instead of stopping at a sheet-sized cap.
 */
@Composable
fun EpisodeInfoContent(
    episode: Episode,
    feed: Feed?,
    accent: Color,
    positionMs: Long,
    onSeekTo: (Long) -> Unit,
    modifier: Modifier = Modifier,
    showHeader: Boolean = true,
    listModifier: Modifier = Modifier.heightIn(max = 460.dp),
    isPlaying: Boolean = false,
    speed: Float = 1f
) {
    var ownChapters by remember(episode.guid) {
        mutableStateOf(EpisodeExtras.chaptersFromNotes(episode.description))
    }
    LaunchedEffect(episode.guid) {
        if (episode.chaptersUrl.isNotBlank()) {
            val fetched = EpisodeExtras.fetchChapters(episode.chaptersUrl)
            if (fetched.isNotEmpty()) ownChapters = fetched
        }
    }
    // Made from the transcript (2.6), for an episode whose show gave none:
    // read from the kept transcript, and made with the listener's Groq key
    // when the transcript came without them. They show up when they're made.
    val app = LocalContext.current.applicationContext as GlassCastApp
    val transcripts = app.transcripts
    val transcriptChanges by transcripts.changes.collectAsStateWithLifecycle()
    var made by remember(episode.guid) { mutableStateOf<List<Chapter>>(emptyList()) }
    LaunchedEffect(episode.guid, transcriptChanges) {
        if (transcripts.hasOwnChapters(episode)) return@LaunchedEffect
        val kept = transcripts.cached(episode)
        made = kept?.chapters.orEmpty()
        if (kept != null && made.isEmpty()) transcripts.makeChaptersSoon(episode)
    }
    // A single time in the notes isn't chapters; made ones win over it.
    val chapters = if (ownChapters.size >= 2 || made.isEmpty()) ownChapters else made

    // Where the episode is, read from the player itself while it's the one
    // playing (2.6.5), so a chapter picked here and then the transcript
    // finds the transcript at the chapter, not where it was before the jump.
    val nowPlaying by app.player.currentEpisode.collectAsStateWithLifecycle()
    val playerAt by app.player.positionMs.collectAsStateWithLifecycle()
    val playerPlaying by app.player.isPlaying.collectAsStateWithLifecycle()
    val playerSpeed by app.player.speed.collectAsStateWithLifecycle()
    val live = nowPlaying?.guid == episode.guid
    val at = if (live) playerAt else positionMs
    val running = if (live) playerPlaying else isPlaying
    val rate = if (live) playerSpeed else speed

    val notes = remember(episode.description) { stripHtml(episode.description) }

    // The transcript first, and where the page opens (2.5): the panel's
    // button for this page is a transcript's. Chapters when there are some,
    // then the notes.
    val tabs = buildList {
        add(InfoTab.TRANSCRIPT)
        if (chapters.isNotEmpty()) add(InfoTab.CHAPTERS)
        add(InfoTab.NOTES)
    }
    var tab by remember(episode.guid) { mutableStateOf(InfoTab.TRANSCRIPT) }
    val search = remember(episode.guid) { TranscriptSearch() }

        Column(
            modifier
                .fillMaxWidth()
                .padding(bottom = 20.dp)
        ) {
            Column(Modifier.padding(horizontal = 24.dp)) {
                if (showHeader) {
                Text(
                    text = formatDate(episode.pubDate).uppercase(),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(Modifier.height(6.dp))
                Text(
                    text = episode.title,
                    style = MaterialTheme.typography.headlineMedium,
                    color = MaterialTheme.colorScheme.onSurface
                )
                if (!feed?.title.isNullOrBlank()) {
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = feed.title,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                }

                Spacer(Modifier.height(16.dp))
                if (search.open && tab == InfoTab.TRANSCRIPT) {
                    TranscriptSearchBar(search, accent)
                } else {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Row(
                            Modifier.weight(1f),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            tabs.forEach { entry ->
                                Pill(
                                    label = entry.label,
                                    active = entry == tab,
                                    accent = accent,
                                    solid = true,
                                    onClick = {
                                        tab = entry
                                        search.close()
                                    }
                                )
                            }
                        }
                        if (tab == InfoTab.TRANSCRIPT && search.available) {
                            TranscriptSearchButton { search.open = true }
                        }
                    }
                }
                Spacer(Modifier.height(if (tab == InfoTab.TRANSCRIPT) 4.dp else 16.dp))
            }

            when (tab) {
                InfoTab.NOTES -> LazyColumn(
                    listModifier
                        .padding(horizontal = 24.dp)
                ) {
                    item {
                        // When it came out and how long it is, above the notes.
                        val eyebrow = listOf(formatDate(episode.pubDate), formatLength(episode.durationMs))
                            .filter { it.isNotBlank() }
                            .joinToString("  ·  ")
                            .uppercase()
                        if (eyebrow.isNotEmpty()) {
                            Text(
                                text = eyebrow,
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Spacer(Modifier.height(12.dp))
                        }
                        if (notes.isBlank()) {
                            Text(
                                text = tr("This episode has no notes."),
                                style = MaterialTheme.typography.bodyLarge,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        } else {
                            ShowNotes(html = episode.description, accent = accent, onSeekTo = onSeekTo)
                        }
                        Spacer(Modifier.height(32.dp))
                    }
                }

                InfoTab.CHAPTERS -> {
                    // Every time in one column as wide as the longest, so the
                    // titles line up whether it says 2:30 or 1:02:30.
                    val measurer = rememberTextMeasurer()
                    val timeStyle = MaterialTheme.typography.bodyMedium.copy(fontFeatureSettings = "tnum")
                    val density = LocalDensity.current
                    val timeWidth = remember(chapters, timeStyle, density) {
                        val widest = chapters.maxOfOrNull {
                            measurer.measure(EpisodeExtras.formatChapterTime(it.startMs), timeStyle).size.width
                        } ?: 0
                        with(density) { widest.toDp() }
                    }
                    LazyColumn(
                        listModifier
                            .padding(horizontal = 24.dp)
                    ) {
                        // By position: two chapters can start at the same time,
                        // and a list's keys must be unique.
                        items(chapters.size, key = { it }) { i ->
                            val chapter = chapters[i]
                            val end = chapters.getOrNull(i + 1)?.startMs
                                ?: episode.durationMs.takeIf { it > chapter.startMs }
                                ?: Long.MAX_VALUE
                            val progress = when {
                                at >= end -> 1f
                                at < chapter.startMs -> 0f
                                end == Long.MAX_VALUE -> 0f
                                else -> (at - chapter.startMs).toFloat() / (end - chapter.startMs)
                            }
                            ChapterRow(
                                chapter = chapter,
                                accent = accent,
                                playing = isCurrent(chapter, chapters, at),
                                played = at >= end,
                                progress = progress,
                                timeWidth = timeWidth
                            ) {
                                onSeekTo(chapter.startMs)
                            }
                        }
                    }
                }

                InfoTab.TRANSCRIPT -> TranscriptView(
                    episode = episode,
                    accent = accent,
                    positionMs = at,
                    onSeekTo = onSeekTo,
                    listModifier = listModifier,
                    isPlaying = running,
                    speed = rate,
                    search = search,
                    chapters = chapters
                )
            }
        }
}

private fun isCurrent(chapter: Chapter, all: List<Chapter>, positionMs: Long): Boolean {
    val index = all.indexOf(chapter)
    val end = all.getOrNull(index + 1)?.startMs ?: Long.MAX_VALUE
    return positionMs >= chapter.startMs && positionMs < end
}

/**
 * A chapter: its start in a column of its own, then its name. The one playing
 * fills from the left as it goes, as a progress bar would; ones already heard
 * are quieter.
 */
@Composable
private fun ChapterRow(
    chapter: Chapter,
    accent: Color,
    playing: Boolean,
    played: Boolean,
    progress: Float,
    timeWidth: androidx.compose.ui.unit.Dp,
    onClick: () -> Unit
) {
    val ink = MaterialTheme.colorScheme.onSurface
    Row(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .drawBehind {
                if (playing) {
                    drawRect(ink.copy(alpha = 0.07f))
                    drawRect(accent.copy(alpha = 0.16f), size = size.copy(width = size.width * progress.coerceIn(0f, 1f)))
                }
            }
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 12.dp),
        horizontalArrangement = Arrangement.spacedBy(14.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = EpisodeExtras.formatChapterTime(chapter.startMs),
            style = MaterialTheme.typography.bodyMedium.copy(fontFeatureSettings = "tnum"),
            color = if (playing) accent else accent.copy(alpha = if (played) 0.55f else 0.85f),
            textAlign = TextAlign.End,
            maxLines = 1,
            modifier = Modifier.width(timeWidth)
        )
        Text(
            text = chapter.title,
            style = MaterialTheme.typography.bodyLarge,
            color = ink.copy(alpha = if (played && !playing) 0.55f else 1f),
            fontWeight = if (playing) FontWeight.SemiBold else FontWeight.Normal,
            modifier = Modifier.weight(1f)
        )
    }
}
