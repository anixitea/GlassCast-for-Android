package com.glasscast.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.BiasAlignment
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.Subtitles
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.foundation.layout.offset
import androidx.compose.material.icons.filled.FormatQuote
import androidx.compose.material.icons.outlined.ChatBubbleOutline
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material.icons.rounded.Search
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.shape.CircleShape
import androidx.activity.compose.BackHandler
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import com.glasscast.app.data.TranscriptFlow
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.Stable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.glasscast.app.GlassCastApp
import com.glasscast.app.data.Episode
import com.glasscast.app.data.SecretStore
import com.glasscast.app.data.Transcriber
import com.glasscast.app.data.Transcript
import com.glasscast.app.data.TranscriptJob
import com.glasscast.app.data.TranscriptService
import com.glasscast.app.data.TranscriptSource
import com.glasscast.app.data.TranscriptionFailure
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * The player's Transcript tab (2.5), for every episode.
 *
 * It shows whatever transcript there is — the show's own, one made before, or
 * one another listener shared (which can be reported if it's wrong) — and
 * when there's none, offers to make one with the listener's own Groq or
 * Deepgram key, setting the key up first if there isn't one. While that runs
 * it says so; if it fails it says why, in a way that can be acted on.
 */
@Composable
internal fun TranscriptView(
    episode: Episode,
    accent: Color,
    positionMs: Long,
    onSeekTo: (Long) -> Unit,
    listModifier: Modifier,
    isPlaying: Boolean = false,
    speed: Float = 1f,
    search: TranscriptSearch = remember { TranscriptSearch() },
    /** The episode's chapters, headed and marked in the transcript (2.6.5). */
    chapters: List<com.glasscast.app.data.Chapter> = emptyList()
) {
    val app = LocalContext.current.applicationContext as GlassCastApp
    val transcripts = app.transcripts
    val changes by transcripts.changes.collectAsStateWithLifecycle()
    val jobs by transcripts.jobs.collectAsStateWithLifecycle()
    val service by app.settings.transcriptService.collectAsStateWithLifecycle()
    val keys by app.secrets.names.collectAsStateWithLifecycle()
    val key = remember(episode.feedUrl, episode.guid) { transcripts.keyFor(episode) }

    var transcript by remember(key) { mutableStateOf<Transcript?>(null) }
    // Only a feed transcript, a kept one or one another listener may have
    // shared is worth a "Loading"; otherwise there's nothing to wait for and
    // the tab opens straight on Transcribe.
    var loading by remember(key) {
        mutableStateOf(episode.transcriptUrl.isNotBlank() || transcripts.has(episode) || transcripts.mightBeShared(episode))
    }
    LaunchedEffect(key, changes) {
        transcript = transcripts.load(episode)
        loading = false
    }

    var setupOpen by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val ready = service?.let { SecretStore.keyFor(it) in keys } == true
    // No key here yet: one pasted on another device may be in the account (2.6.5).
    LaunchedEffect(ready) { if (!ready) app.account.syncForKeys(changed = false) }
    val job = jobs[key]

    fun start() {
        transcripts.dismiss(episode)
        if (ready) transcripts.transcribe(episode) else setupOpen = true
    }

    val shown = transcript
    when {
        shown != null -> {
            val lines = remember(shown) { TranscriptFlow.lines(shown.cues) }
            val matches = remember(lines, search.query) { TranscriptFlow.matches(lines, search.query) }
            LaunchedEffect(matches) {
                search.count = matches.size
                if (search.selected >= matches.size) search.selected = 0
            }
            DisposableEffect(lines) {
                search.available = lines.isNotEmpty()
                onDispose { search.available = false }
            }
            TranscriptReader(
                lines = lines,
                positionMs = positionMs,
                isPlaying = isPlaying,
                speed = speed,
                ink = panelInk,
                accent = accent,
                footer = transcriptCredit(shown.source),
                matches = if (search.open) matches else emptyList(),
                selected = search.selected,
                onSeek = {
                    search.close()
                    onSeekTo(it)
                },
                modifier = listModifier,
                chapters = chapters,
                footerAction = if (shown.source == TranscriptSource.COMMUNITY) {
                    { ReportLink(accent) { scope.launch { transcripts.report(episode) } } }
                } else {
                    null
                }
            )
        }
        loading -> TranscriptEmpty(listModifier) {
            StatusLine(accent, tr("Loading transcript…"))
        }
        job == TranscriptJob.Working -> TranscriptEmpty(listModifier) {
            StatusLine(accent, service?.let { tr("Transcribing with {0}…", it.label) } ?: tr("Transcribing…"))
            Spacer(Modifier.height(14.dp))
            TranscriptButton(tr("Cancel"), accent) { transcripts.cancel(episode) }
        }
        job is TranscriptJob.Failed -> TranscriptEmpty(listModifier) {
            Text(
                text = failureText(job.reason, service?.label.orEmpty()),
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
                modifier = Modifier.padding(horizontal = 32.dp)
            )
            Spacer(Modifier.height(18.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                TranscriptButton(tr("Try again"), accent, primary = true, onClick = ::start)
                if (job.reason == TranscriptionFailure.Reason.KEY_REJECTED ||
                    job.reason == TranscriptionFailure.Reason.NOT_SET_UP
                ) {
                    TranscriptButton(tr("Change key"), accent) {
                        transcripts.dismiss(episode)
                        setupOpen = true
                    }
                }
            }
        }
        else -> TranscriptEmpty(listModifier) {
            TranscriptButton(tr("Transcribe"), accent, primary = true, onClick = ::start)
            if (ready) {
                Spacer(Modifier.height(10.dp))
                Text(
                    text = service!!.label,
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }

    if (setupOpen) {
        TranscriptSetupSheet(
            onDismiss = { setupOpen = false },
            onReady = {
                setupOpen = false
                transcripts.transcribe(episode)
            }
        )
    }
}

/** Why a transcription failed, said so the listener knows what to do next. */
internal fun failureText(reason: TranscriptionFailure.Reason, service: String): String = when (reason) {
    TranscriptionFailure.Reason.NOT_SET_UP -> tr("Add a key to transcribe.")
    TranscriptionFailure.Reason.KEY_REJECTED -> tr("{0} didn't accept your key.", service)
    TranscriptionFailure.Reason.RATE_LIMITED -> tr("You've reached {0}'s limit for now. Try again later.", service)
    TranscriptionFailure.Reason.TOO_LARGE -> tr("This episode is too long for {0}.", service)
    TranscriptionFailure.Reason.AUDIO_UNREACHABLE -> tr("{0} couldn't fetch this episode.", service)
    TranscriptionFailure.Reason.NO_SPEECH -> tr("No speech was found in this episode.")
    TranscriptionFailure.Reason.NETWORK -> tr("Couldn't reach {0}. Check your connection.", service)
    TranscriptionFailure.Reason.SERVICE -> tr("{0} couldn't transcribe this episode.", service)
}

/**
 * Where the transcript would be, while there isn't one: the transcript mark,
 * large and faint, with what's happening or what to do under it, a little
 * above the middle of the space the transcript would fill.
 */
@Composable
private fun TranscriptEmpty(listModifier: Modifier, content: @Composable ColumnScope.() -> Unit) {
    Box(
        listModifier
            .fillMaxWidth()
            .padding(top = 28.dp, bottom = 28.dp),
        contentAlignment = BiasAlignment(0f, -0.45f)
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            TranscriptGlyph(
                tint = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.22f),
                size = 56.dp,
                contentDescription = null
            )
            Spacer(Modifier.height(20.dp))
            content()
        }
    }
}

@Composable
private fun StatusLine(accent: Color, text: String) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        CircularProgressIndicator(strokeWidth = 2.dp, color = accent, modifier = Modifier.size(16.dp))
        Spacer(Modifier.size(10.dp))
        Text(
            text = text,
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

/**
 * Report, after a shared transcript's credit: for one that's wrong or isn't
 * this episode's. It takes a second tap, so brushing it does nothing.
 */
@Composable
private fun ReportLink(accent: Color, onReport: () -> Unit) {
    var confirming by remember { mutableStateOf(false) }
    LaunchedEffect(confirming) {
        if (confirming) {
            delay(4_000)
            confirming = false
        }
    }
    Text(
        text = if (confirming) tr("Report as wrong?") else tr("Report"),
        style = MaterialTheme.typography.labelMedium,
        color = accent,
        modifier = Modifier
            .padding(start = 6.dp)
            .clip(RoundedCornerShape(8.dp))
            .clickable {
                if (confirming) {
                    confirming = false
                    onReport()
                } else {
                    confirming = true
                }
            }
            .padding(horizontal = 6.dp, vertical = 4.dp)
    )
}

/** Where a transcript came from, under its last line. */
internal fun transcriptCredit(source: TranscriptSource): String = when (source) {
    TranscriptSource.PUBLISHER -> tr("From the show")
    TranscriptSource.COMMUNITY -> tr("Shared by a listener")
    TranscriptSource.GROQ -> tr("Transcribed with {0}", TranscriptService.GROQ.label)
    TranscriptSource.DEEPGRAM -> tr("Transcribed with {0}", TranscriptService.DEEPGRAM.label)
    TranscriptSource.ON_DEVICE -> tr("Transcribed on this phone")
}

/**
 * A search through the transcript (2.5), shared by the bar above it (in the
 * Info page's tab row) and the reader: the bar holds what's typed and which
 * match is chosen; the reader says how many there are, and whether there's a
 * transcript to search at all.
 */
@Stable
internal class TranscriptSearch {
    var open by mutableStateOf(false)
    var query by mutableStateOf("")
    var selected by mutableIntStateOf(0)
    var count by mutableIntStateOf(0)
    var available by mutableStateOf(false)

    fun close() {
        open = false
        query = ""
        selected = 0
    }

    /** The next match ([by] 1) or the one before (-1), round from the end. */
    fun step(by: Int) {
        if (count > 0) selected = ((selected + by) % count + count) % count
    }
}

@Composable
private fun TranscriptButton(
    label: String,
    accent: Color,
    primary: Boolean = false,
    icon: ImageVector? = null,
    busy: Boolean = false,
    enabled: Boolean = true,
    onClick: () -> Unit
) {
    val bg = if (primary) accent else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.10f)
    val fg = if (primary) (if (accent.luminance() > 0.55f) Color.Black else Color.White) else MaterialTheme.colorScheme.onSurface
    Box(
        Modifier
            .clip(RoundedCornerShape(22.dp))
            .background(if (enabled) bg else bg.copy(alpha = bg.alpha * 0.4f))
            .clickable(enabled = enabled && !busy, onClick = onClick)
            .padding(horizontal = 20.dp, vertical = 11.dp),
        contentAlignment = Alignment.Center
    ) {
        if (busy) {
            CircularProgressIndicator(strokeWidth = 2.dp, color = fg, modifier = Modifier.size(18.dp))
        } else {
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (icon != null) {
                    Icon(icon, contentDescription = null, tint = fg, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                }
                Text(text = label, style = MaterialTheme.typography.labelLarge, color = if (enabled) fg else fg.copy(alpha = 0.5f))
            }
        }
    }
}

/**
 * Choosing a service and pasting its key (2.5). The key is checked with the
 * service before it's kept, so a typo is caught here rather than on the
 * first transcription; offline, it's kept unchecked. [onReady] runs once a
 * service with a key is chosen — from the player, that starts transcribing.
 */
@Composable
internal fun TranscriptSetupSheet(onDismiss: () -> Unit, onReady: (() -> Unit)? = null) {
    val app = LocalContext.current.applicationContext as GlassCastApp
    val context = LocalContext.current
    val current by app.settings.transcriptService.collectAsStateWithLifecycle()
    val names by app.secrets.names.collectAsStateWithLifecycle()
    var service by remember { mutableStateOf(current ?: TranscriptService.GROQ) }
    var typed by remember(service) { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var error by remember(service) { mutableStateOf<String?>(null) }
    val scope = rememberCoroutineScope()
    val haptics = rememberHaptics()
    val accent = MaterialTheme.colorScheme.primary
    val secretName = SecretStore.keyFor(service)
    val stored = secretName in names

    fun finish() {
        app.settings.setTranscriptService(service)
        app.account.syncSoon()
        haptics.play(Haptic.ToggleOn)
        if (onReady != null) onReady() else onDismiss()
    }

    GlassSheet(onDismiss = onDismiss) {
        Column(
            Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 24.dp)
                .padding(bottom = 28.dp)
        ) {
            Text(
                text = tr("TRANSCRIPTS"),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(Modifier.height(10.dp))
            Text(
                text = tr("Bring your own key"),
                style = MaterialTheme.typography.headlineMedium,
                color = MaterialTheme.colorScheme.onSurface
            )
            Spacer(Modifier.height(8.dp))
            Text(
                text = tr("Your key is only sent to the service you choose, and to your Google Drive with your library if you're signed in.") +
                    " " + tr("Transcripts you make are shared with other listeners."),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(Modifier.height(18.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                TranscriptService.entries.forEach { s ->
                    Pill(label = s.label, active = s == service, onClick = { service = s })
                }
            }
            Spacer(Modifier.height(8.dp))
            Text(
                text = when (service) {
                    TranscriptService.GROQ -> tr("Fast and inexpensive, with a free tier.")
                    TranscriptService.DEEPGRAM -> tr("Tells speakers apart.")
                },
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(Modifier.height(16.dp))
            OutlinedTextField(
                value = typed,
                onValueChange = {
                    typed = it
                    error = null
                },
                label = { Text(tr("API key")) },
                placeholder = if (stored) {
                    { Text("•••• " + app.secrets.hint(secretName)) }
                } else {
                    null
                },
                singleLine = true,
                shape = RoundedCornerShape(16.dp),
                visualTransformation = PasswordVisualTransformation(),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password, imeAction = ImeAction.Done),
                modifier = Modifier.fillMaxWidth()
            )
            error?.let {
                Spacer(Modifier.height(10.dp))
                Text(it, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.error)
            }
            Spacer(Modifier.height(20.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                TranscriptButton(
                    label = tr("Save"),
                    accent = accent,
                    primary = true,
                    busy = busy,
                    enabled = typed.isNotBlank() || stored
                ) {
                    val key = typed.trim()
                    if (key.isEmpty()) {
                        // Switching to a service whose key is already kept.
                        finish()
                    } else {
                        busy = true
                        error = null
                        scope.launch {
                            val ok = Transcriber.checkKey(service, key)
                            busy = false
                            if (ok == false) {
                                error = tr("{0} didn't accept that key.", service.label)
                            } else {
                                app.secrets.put(secretName, key)
                                finish()
                            }
                        }
                    }
                }
                TranscriptButton(tr("Get a key"), accent) {
                    runCatching {
                        context.startActivity(
                            android.content.Intent(android.content.Intent.ACTION_VIEW, android.net.Uri.parse(service.keyPage))
                                .addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)
                        )
                    }
                }
                if (stored) {
                    TranscriptButton(tr("Remove"), accent) {
                        app.secrets.remove(secretName)
                        if (current == service) {
                            app.settings.setTranscriptService(null)
                            app.account.syncSoon()
                        }
                        haptics.play(Haptic.ToggleOff)
                    }
                }
            }
        }
    }
}

/**
 * Settings › Transcripts (2.5): which service, if any, and the transcripts
 * kept on the phone, with a way to clear them (asked twice).
 */
@Composable
internal fun TranscriptSettings(title: String? = tr("TRANSCRIPTS")) {
    val app = LocalContext.current.applicationContext as GlassCastApp
    val service by app.settings.transcriptService.collectAsStateWithLifecycle()
    val names by app.secrets.names.collectAsStateWithLifecycle()
    val changes by app.transcripts.changes.collectAsStateWithLifecycle()
    val usage by produceState(0 to 0L, changes) {
        value = withContext(Dispatchers.IO) { app.transcripts.usage() }
    }
    var setupOpen by remember { mutableStateOf(false) }
    var confirming by remember { mutableStateOf(false) }
    LaunchedEffect(confirming) {
        if (confirming) {
            delay(3_000)
            confirming = false
        }
    }
    val active = service?.takeIf { SecretStore.keyFor(it) in names }

    SettingsGroup(title) {
        GroupRow(
            icon = Icons.Outlined.Subtitles,
            color = Badge.Blue,
            label = tr("Transcription"),
            onClick = { setupOpen = true },
            trailing = {
                Text(
                    text = active?.label ?: tr("Off"),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(Modifier.width(4.dp))
                Chevron()
            }
        )
        if (usage.first > 0) {
            GroupDivider()
            GroupRow(
                icon = Icons.Outlined.Description,
                color = Badge.Indigo,
                label = tr("Saved Transcripts"),
                trailing = {
                    Text(
                        text = "${usage.first} · ${formatBytes(usage.second)}",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(Modifier.width(12.dp))
                    Text(
                        text = if (confirming) tr("Delete all?") else tr("Delete"),
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.error,
                        modifier = Modifier
                            .clip(RoundedCornerShape(10.dp))
                            .clickable {
                                if (confirming) {
                                    app.transcripts.clear()
                                    confirming = false
                                } else {
                                    confirming = true
                                }
                            }
                            .padding(horizontal = 6.dp, vertical = 4.dp)
                    )
                }
            )
        }
    }

    if (setupOpen) TranscriptSetupSheet(onDismiss = { setupOpen = false })
}

/** The magnifier beside the transcript's tabs (2.5). */
@Composable
internal fun TranscriptSearchButton(onClick: () -> Unit) {
    val ink = panelInk
    Box(
        Modifier
            .size(38.dp)
            .clip(CircleShape)
            .background(ink.copy(alpha = 0.08f))
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Icon(Icons.Rounded.Search, tr("Search transcript"), tint = ink, modifier = Modifier.size(20.dp))
    }
}

/**
 * Searching the transcript (2.5), in place of the tabs: what to find, which
 * match of how many with the way to the one before or after, and Done. The
 * reader marks every match and glides to the chosen one; tapping a line plays
 * from it and ends the search, as does Back.
 */
@Composable
internal fun TranscriptSearchBar(search: TranscriptSearch, accent: Color) {
    val ink = panelInk
    val focus = remember { FocusRequester() }
    val keyboard = LocalSoftwareKeyboardController.current
    LaunchedEffect(Unit) { runCatching { focus.requestFocus() } }
    BackHandler { search.close() }
    Row(
        Modifier
            .fillMaxWidth()
            .height(42.dp)
            .clip(RoundedCornerShape(21.dp))
            .background(ink.copy(alpha = 0.10f))
            .padding(start = 14.dp, end = 4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(Icons.Rounded.Search, contentDescription = null, tint = ink.copy(alpha = 0.6f), modifier = Modifier.size(18.dp))
        Spacer(Modifier.width(8.dp))
        Box(Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
            if (search.query.isEmpty()) {
                Text(
                    text = tr("Search transcript"),
                    style = MaterialTheme.typography.bodyLarge,
                    color = ink.copy(alpha = 0.5f),
                    maxLines = 1
                )
            }
            BasicTextField(
                value = search.query,
                onValueChange = {
                    search.query = it
                    search.selected = 0
                },
                singleLine = true,
                textStyle = MaterialTheme.typography.bodyLarge.copy(color = ink),
                cursorBrush = SolidColor(accent),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                // Search hides the keyboard, to show the transcript the matches are in.
                keyboardActions = KeyboardActions(onSearch = { keyboard?.hide() }),
                modifier = Modifier
                    .fillMaxWidth()
                    .focusRequester(focus)
            )
        }
        if (search.query.isNotBlank()) {
            Text(
                text = if (search.count == 0) tr("No matches") else "${search.selected + 1}/${search.count}",
                style = MaterialTheme.typography.labelMedium,
                color = ink.copy(alpha = 0.6f),
                modifier = Modifier.padding(horizontal = 6.dp)
            )
            SearchStep(Icons.Rounded.KeyboardArrowUp, tr("Previous match"), ink, enabled = search.count > 1) { search.step(-1) }
            SearchStep(Icons.Rounded.KeyboardArrowDown, tr("Next match"), ink, enabled = search.count > 1) { search.step(1) }
        }
        SearchStep(Icons.Rounded.Close, tr("Done"), ink) {
            keyboard?.hide()
            search.close()
        }
    }
}

@Composable
private fun SearchStep(icon: ImageVector, label: String, ink: Color, enabled: Boolean = true, onClick: () -> Unit) {
    Box(
        Modifier
            .size(34.dp)
            .clip(CircleShape)
            .clickable(enabled = enabled, onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Icon(icon, label, tint = ink.copy(alpha = if (enabled) 0.9f else 0.3f), modifier = Modifier.size(20.dp))
    }
}

/**
 * The transcript's button, after Apple's: a speech bubble with a quotation
 * mark in it (GlassPlay's lyrics button). Two icons laid together; the quote
 * sits a little above the middle, since the bubble's tail takes the bottom.
 */
@Composable
internal fun TranscriptGlyph(tint: Color, size: androidx.compose.ui.unit.Dp, contentDescription: String?) {
    Box(Modifier.size(size), contentAlignment = Alignment.Center) {
        Icon(Icons.Outlined.ChatBubbleOutline, contentDescription, tint = tint, modifier = Modifier.size(size))
        Icon(
            Icons.Filled.FormatQuote,
            contentDescription = null,
            tint = tint,
            modifier = Modifier
                .size(size * 0.52f)
                .offset(y = size * -0.08f)
        )
    }
}
