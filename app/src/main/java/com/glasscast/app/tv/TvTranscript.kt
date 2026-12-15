package com.glasscast.app.tv

import android.os.SystemClock
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.glasscast.app.GlassCastApp
import com.glasscast.app.data.Episode
import com.glasscast.app.data.Feed
import com.glasscast.app.data.SecretStore
import com.glasscast.app.data.Transcript
import com.glasscast.app.data.TranscriptFlow
import com.glasscast.app.data.TranscriptJob
import com.glasscast.app.data.TranscriptMatch
import com.glasscast.app.ui.Artwork
import com.glasscast.app.ui.ArtworkColors
import com.glasscast.app.ui.TranscriptGlyph
import com.glasscast.app.ui.TranscriptReader
import com.glasscast.app.ui.failureText
import com.glasscast.app.ui.readerIndexAt
import com.glasscast.app.ui.requestWhenReady
import com.glasscast.app.ui.tr
import com.glasscast.app.ui.transcriptCredit
import kotlinx.coroutines.delay

/**
 * Read along on the TV (2.6): the phone's reader, full screen. The cover and
 * the episode sit on the left, the transcript on the right, the line being
 * said lit word by word, larger than on the phone and without the soft
 * distant lines (a TV's GPU has better things to do).
 *
 * The remote: up and down pick a line (OK plays from it), left and right
 * skip ten seconds, OK otherwise plays and pauses. Back lets go of a picked
 * line first, then closes. A picked line lets go by itself after a while.
 *
 * Without a transcript it offers what the phone does: Transcribe, with the
 * key the phone synced through the Google account (2.5). A TV without one
 * says so, since keys are typed on the phone.
 */
@Composable
internal fun TvTranscriptScreen(
    episode: Episode,
    feed: Feed?,
    colors: ArtworkColors,
    accent: Color,
    glyph: Color,
    positionMs: Long,
    isPlaying: Boolean,
    speed: Float,
    onSeekTo: (Long) -> Unit,
    onSeekBy: (Long) -> Unit,
    onPlayPause: () -> Unit,
    onClose: () -> Unit
) {
    val app = LocalContext.current.applicationContext as GlassCastApp
    val transcripts = app.transcripts
    val changes by transcripts.changes.collectAsStateWithLifecycle()
    val jobs by transcripts.jobs.collectAsStateWithLifecycle()
    val service by app.settings.transcriptService.collectAsStateWithLifecycle()
    val keys by app.secrets.names.collectAsStateWithLifecycle()
    val key = remember(episode.feedUrl, episode.guid) { transcripts.keyFor(episode) }

    var transcript by remember(key) { mutableStateOf<Transcript?>(null) }
    var loading by remember(key) {
        mutableStateOf(episode.transcriptUrl.isNotBlank() || transcripts.has(episode) || transcripts.mightBeShared(episode))
    }
    LaunchedEffect(key, changes) {
        transcript = transcripts.load(episode)
        loading = false
    }
    val ready = service?.let { SecretStore.keyFor(it) in keys } == true
    // No key here yet: one pasted on another device may be in the account (2.6.5).
    LaunchedEffect(ready) { if (!ready) app.account.syncForKeys(changed = false) }
    val job = jobs[key]
    val art = episode.imageUrl.ifBlank { feed?.imageUrl.orEmpty() }

    val shown = transcript
    val lines = remember(shown) { shown?.let { TranscriptFlow.lines(it.cues) }.orEmpty() }

    // The line picked with up and down, or null while it follows the audio.
    var picked by remember(key) { mutableStateOf<Int?>(null) }
    var pickedAt by remember { mutableLongStateOf(0L) }
    LaunchedEffect(picked, pickedAt) {
        if (picked != null) {
            delay(PICK_HOLD_MS)
            picked = null
        }
    }

    val focus = remember { FocusRequester() }
    // Whatever holds focus here: the reader, or the one button of a state without one.
    LaunchedEffect(shown != null, loading, job) { focus.requestWhenReady() }
    BackHandler { if (picked != null) picked = null else onClose() }

    fun start() {
        transcripts.dismiss(episode)
        transcripts.transcribe(episode)
    }

    Box(
        Modifier
            .fillMaxSize()
            // Nothing behind this screen is reachable from it: the arrows stay here.
            .onPreviewKeyEvent { e ->
                shown == null && e.type == KeyEventType.KeyDown &&
                    e.key in setOf(Key.DirectionUp, Key.DirectionDown, Key.DirectionLeft, Key.DirectionRight)
            }
    ) {
        TvCoverBackdrop(url = art, colors = colors, darken = 1.4f)
        Row(
            Modifier
                .fillMaxSize()
                .padding(horizontal = TvSpacing.overscanH * 1.4f, vertical = TvSpacing.overscanV),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(Modifier.width(300.dp)) {
                Artwork(url = art, sizeDp = 300.dp, corner = 26.dp)
                Spacer(Modifier.height(20.dp))
                Text(
                    text = feed?.title.orEmpty().uppercase(),
                    style = MaterialTheme.typography.labelLarge,
                    color = accent,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    text = episode.title,
                    style = MaterialTheme.typography.titleLarge,
                    color = Color.White,
                    maxLines = 3,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Spacer(Modifier.width(72.dp))
            Box(
                Modifier
                    .weight(1f)
                    .fillMaxHeight()
            ) {
                when {
                    shown != null && lines.isNotEmpty() -> {
                        val p = picked
                        TranscriptReader(
                            lines = lines,
                            positionMs = positionMs,
                            isPlaying = isPlaying,
                            speed = speed,
                            ink = Color.White,
                            accent = accent,
                            footer = transcriptCredit(shown.source),
                            // A picked line is shown the way a search match is: marked, and glided to.
                            matches = if (p != null) listOf(TranscriptMatch(p, 0 until lines[p].text.length)) else emptyList(),
                            selected = 0,
                            onSeek = onSeekTo,
                            blur = false,
                            textScale = 1.3f,
                            modifier = Modifier
                                .fillMaxSize()
                                .focusRequester(focus)
                                .focusable()
                                .onPreviewKeyEvent { e ->
                                    if (e.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
                                    when (e.key) {
                                        Key.DirectionUp, Key.DirectionDown -> {
                                            val from = picked ?: readerIndexAt(lines, positionMs).coerceAtLeast(0)
                                            val step = if (e.key == Key.DirectionUp) -1 else 1
                                            picked = (from + step).coerceIn(0, lines.lastIndex)
                                            pickedAt = SystemClock.uptimeMillis()
                                            true
                                        }
                                        Key.DirectionLeft -> {
                                            onSeekBy(-SKIP_MS)
                                            true
                                        }
                                        Key.DirectionRight -> {
                                            onSeekBy(SKIP_MS)
                                            true
                                        }
                                        Key.DirectionCenter, Key.Enter, Key.NumPadEnter -> {
                                            val chosen = picked
                                            if (chosen != null) {
                                                onSeekTo(lines[chosen].startMs)
                                                picked = null
                                            } else {
                                                onPlayPause()
                                            }
                                            true
                                        }
                                        else -> false
                                    }
                                }
                        )
                    }
                    else -> Column(
                        Modifier
                            .fillMaxSize()
                            .padding(horizontal = 24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center
                    ) {
                        TranscriptGlyph(tint = Color.White.copy(alpha = 0.28f), size = 72.dp, contentDescription = null)
                        Spacer(Modifier.height(26.dp))
                        when {
                            loading -> ReadAlongStatus(accent, tr("Loading transcript…"))
                            job == TranscriptJob.Working -> {
                                ReadAlongStatus(accent, service?.let { tr("Transcribing with {0}…", it.label) } ?: tr("Transcribing…"))
                                Spacer(Modifier.height(22.dp))
                                TvChip(tr("Cancel"), selected = false, accent = accent, glyph = glyph, modifier = Modifier.focusRequester(focus)) {
                                    transcripts.cancel(episode)
                                }
                            }
                            job is TranscriptJob.Failed -> {
                                ReadAlongNote(failureText(job.reason, service?.label.orEmpty()))
                                Spacer(Modifier.height(22.dp))
                                TvChip(tr("Try again"), selected = true, accent = accent, glyph = glyph, modifier = Modifier.focusRequester(focus)) {
                                    start()
                                }
                            }
                            ready -> {
                                TvChip(tr("Transcribe"), selected = true, accent = accent, glyph = glyph, modifier = Modifier.focusRequester(focus)) {
                                    start()
                                }
                                Spacer(Modifier.height(12.dp))
                                Text(
                                    text = service?.label.orEmpty(),
                                    style = MaterialTheme.typography.bodyLarge,
                                    color = Color.White.copy(alpha = 0.6f)
                                )
                            }
                            else -> ReadAlongNote(tr("Add a transcription key in GlassCast on your phone."))
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ReadAlongStatus(accent: Color, text: String) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        CircularProgressIndicator(strokeWidth = 2.dp, color = accent, modifier = Modifier.size(20.dp))
        Spacer(Modifier.width(12.dp))
        Text(text, style = MaterialTheme.typography.titleMedium, color = Color.White.copy(alpha = 0.78f))
    }
}

@Composable
private fun ReadAlongNote(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.titleMedium,
        color = Color.White.copy(alpha = 0.78f),
        textAlign = TextAlign.Center
    )
}

private const val SKIP_MS = 10_000L

/** How long a picked line waits for OK before the reader follows the audio again. */
private const val PICK_HOLD_MS = 8_000L
