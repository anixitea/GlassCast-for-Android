package com.glasscast.app.ui

import android.os.Build
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.State
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.BlurEffect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.RenderEffect
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.LineBreak
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import com.glasscast.app.data.Chapter
import com.glasscast.app.data.EpisodeExtras
import com.glasscast.app.data.TranscriptLine
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearOutSlowInEasing
import androidx.compose.animation.core.spring
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.size
import androidx.compose.ui.draw.shadow
import com.glasscast.app.data.TranscriptMatch
import androidx.compose.foundation.gestures.scrollBy
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.math.abs
import kotlin.math.min
import kotlin.math.roundToInt

/*
 * The transcript, read along the way GlassPlay shows lyrics (its LyricsView
 * is where all of this comes from), with words lighting one by one as they're
 * said. Every top-level name here starts with "Reader": others share the
 * package.
 */

/*
 * Timing. Words light a touch before they're said, so the light lands with
 * the sound rather than after it. A position a little behind the shown one is
 * the player's tick being late, not a seek: the words hold until the audio
 * catches up instead of stepping back. Between ticks the reader runs its own
 * clock, at the playback speed, for at most a second and a half.
 */
private const val READER_LEAD_MS = 80L
private const val READER_BACKSTEP_MS = 350L
private const val READER_MAX_EXTRAPOLATE_MS = 1_500L

/** How long following stays paused after a hand scroll comes to rest. */
private const val READER_RESUME_AFTER_MS = 3_000L

/**
 * A position this far from the reader's own clock is a jump (a chapter, the
 * seek bar, a skip), not a late tick: the reader stops leaving the listener
 * to read on their own and goes to where the episode now is.
 */
private const val READER_JUMP_MS = 3_000L

private const val READER_FADE_MS = 350
/** Lines already said, and lines still to come. */
private const val READER_SAID_ALPHA = 0.30f
private const val READER_COMING_ALPHA = 0.40f
/** Words of the current line not said yet. */
private const val READER_UNSAID_ALPHA = 0.40f
private const val READER_RESTING_SCALE = 0.98f

/* The glide: a spring the list chases each frame toward the current line. */
private const val READER_STIFFNESS = 115f
private const val READER_DAMPING = 18.9f

/* The cascade: lines below the current one follow the glide a beat late each. */
private const val READER_LAG_STEP_NANOS = 34_000_000L
private const val READER_LAG_ROWS = 8
private const val READER_LAG_WINDOW_NANOS = READER_LAG_STEP_NANOS * READER_LAG_ROWS + 60_000_000L

/*
 * Lines more than this far from the current one soften a little more with
 * each step away (API 31+, where blur is a cheap layer effect). The panel is
 * shorter than GlassPlay's lyrics page, so softening starts sooner.
 */
private const val READER_SHARP_ROWS = 2
private const val READER_SOFT_LEVELS = 3
private val ReaderBlurStep = 1.2.dp

/*
 * The rail (2.6.5): the strip down the right edge that takes a finger, and
 * where its track runs, clear of the faded top and bottom. Within this of a
 * chapter's mark, the thumb settles on the chapter.
 */
private val ReaderRailWidth = 46.dp
/** The line's distance in from the right edge. */
private val ReaderRailCenter = 23.dp
private val ReaderRailTop = 44.dp
private val ReaderRailBottom = 70.dp
private val ReaderRailSnap = 18.dp
private val ReaderBlurSupported = Build.VERSION.SDK_INT >= 31

/**
 * The transcript as lines to read along with.
 *
 * Lines are about a sentence long. The one being said is at full strength
 * with its words lighting left to right as they're spoken, across every line
 * it wraps onto; lines already said and still to come are dimmed, and those
 * further away soften. The list glides each new line to about a quarter of
 * the way down. Scroll by hand and it leaves you to read until a few seconds
 * after you let go; tap a line to play from it.
 *
 * With a search, every matching passage is marked, the lines with matches are
 * brighter than the rest, and the list glides to [selected] instead of
 * following the audio.
 */
@Composable
internal fun TranscriptReader(
    lines: List<TranscriptLine>,
    positionMs: Long,
    isPlaying: Boolean,
    speed: Float,
    ink: Color,
    accent: Color,
    footer: String,
    matches: List<TranscriptMatch>,
    selected: Int,
    onSeek: (Long) -> Unit,
    modifier: Modifier = Modifier,
    footerAction: (@Composable () -> Unit)? = null,
    /** Off on the TV (2.6): soft distant lines cost more than a TV's GPU should spend on them. */
    blur: Boolean = true,
    /** The TV reads from across the room: its lines are larger. */
    textScale: Float = 1f,
    /**
     * The episode's chapters (2.6.5): each one's title over the line it
     * starts on, and marked along the rail.
     */
    chapters: List<Chapter> = emptyList()
) {
    val clock = remember { ReaderClock(positionMs) }

    val latestSeek = rememberUpdatedState(onSeek)
    val current = remember(lines) { derivedStateOf { readerIndexAt(lines, clock.ms.longValue) } }
    val focus = remember(lines) { derivedStateOf { current.value.coerceAtLeast(0) } }
    // Chapter headings are rows of the list too: rows and lines are told apart by these.
    val heads = remember(lines, chapters) { ReaderChapters.of(lines, chapters) }
    val latestHeads = rememberUpdatedState(heads)
    val listState = remember(lines) {
        LazyListState(firstVisibleItemIndex = Snapshot.withoutReadObservation { heads.rowOf(focus.value) })
    }
    val scope = rememberCoroutineScope()
    val reading = remember(lines) { ReaderReading(listState, scope) }
    LaunchedEffect(positionMs, isPlaying, speed) {
        if (abs(positionMs + READER_LEAD_MS - clock.ms.longValue) > READER_JUMP_MS) reading.resume()
        clock.follow(positionMs, isPlaying, speed)
    }
    val cascade = remember(lines) { ReaderCascade() }
    val follower = remember(lines) { ReaderFollower(listState, cascade) }

    val searching = matches.isNotEmpty()
    val target = matches.getOrNull(selected)?.line ?: -1
    val latestTarget = rememberUpdatedState(target)
    val matchedLines = remember(matches) { matches.mapTo(HashSet()) { it.line } }

    // Blur clears while someone reads or searches on their own: every line is theirs then.
    val blurOn = animateFloatAsState(
        if (!blur || reading.active || searching || !ReaderBlurSupported) 0f else 1f,
        tween(300),
        label = "readerBlur"
    )

    LaunchedEffect(cascade) { cascade.run() }
    LaunchedEffect(follower) {
        snapshotFlow {
            val rows = latestHeads.value
            when {
                latestTarget.value >= 0 -> rows.rowOf(latestTarget.value)
                reading.active -> -1
                else -> rows.rowOf(focus.value)
            }
        }.collectLatest { row ->
            if (row < 0) return@collectLatest
            while (!follower.glideTo(row)) {
                snapshotFlow { listState.isScrollInProgress }.first { !it }
                withFrameNanos { }
            }
        }
    }

    val onLine = remember(reading, clock) {
        { startMs: Long ->
            reading.resume()
            clock.jump(startMs)
            latestSeek.value(startMs)
        }
    }

    val style = rememberReaderStyle(textScale)
    BoxWithConstraints(modifier.followTheme().fillMaxSize()) {
        val anchor = maxHeight * 0.24f
        val top = 36.dp
        follower.anchor = with(LocalDensity.current) { (anchor - top).coerceAtLeast(0.dp).toPx() }
        LazyColumn(
            state = listState,
            modifier = Modifier.followTheme()
                .fillMaxSize()
                .nestedScroll(reading)
                .readerEdgeFade(top = 40.dp, bottom = 64.dp),
            contentPadding = PaddingValues(top = top, bottom = (maxHeight - anchor).coerceAtLeast(96.dp))
        ) {
            items(
                count = lines.size + heads.size,
                key = { heads.keyAt(it) },
                contentType = { if (heads.headingAt(it) >= 0) 1 else 0 }
            ) { row ->
                val k = heads.headingAt(row)
                if (k >= 0) {
                    ReaderHeading(
                        heads = heads,
                        k = k,
                        current = current,
                        focus = focus,
                        cascade = cascade,
                        blurOn = blurOn,
                        scale = textScale,
                        ink = ink,
                        accent = accent,
                        onLine = onLine
                    )
                } else {
                    val index = heads.lineAt(row)
                    val line = lines[index]
                    ReaderRow(
                        line = line,
                        index = index,
                        // Named again under a chapter's heading.
                        speaker = line.speaker.takeIf {
                            it.isNotEmpty() && (it != lines.getOrNull(index - 1)?.speaker || heads.startsOn(index))
                        },
                        current = current,
                        focus = focus,
                        cascade = cascade,
                        blurOn = blurOn,
                        clock = clock,
                        style = style,
                        ink = ink,
                        accent = accent,
                        searching = searching,
                        matched = index in matchedLines,
                        marks = if (searching) matches.filter { it.line == index } else emptyList(),
                        mark = matches.getOrNull(selected)?.takeIf { it.line == index },
                        onLine = onLine
                    )
                }
            }
            item(key = "footer") {
                Row(
                    modifier = Modifier.padding(start = 26.dp, top = 12.dp, end = 18.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = footer,
                        style = MaterialTheme.typography.labelMedium,
                        color = ink.copy(alpha = 0.45f),
                        modifier = Modifier.weight(1f, fill = false)
                    )
                    footerAction?.invoke()
                }
            }
        }
        ReaderRail(
            list = listState,
            lines = lines,
            heads = heads,
            anchor = { follower.anchor },
            shown = reading.active,
            ink = ink,
            accent = accent,
            onGrab = { reading.grab() },
            onLetGo = { reading.letGo() }
        )
    }
}

@Composable
private fun rememberReaderStyle(scale: Float = 1f): TextStyle {
    val base = MaterialTheme.typography.headlineSmall
    return remember(base, scale) {
        base.copy(
            fontWeight = FontWeight.Bold,
            fontSize = 25.sp * scale,
            lineHeight = 31.sp * scale,
            letterSpacing = (-0.3 / 25).em,
            // Balanced breaks, so a sentence wraps into even lines instead of
            // leaving a word stranded underneath.
            lineBreak = LineBreak.Heading
        )
    }
}

/** The line being said at [ms]: the last to have started; -1 before the first. */
internal fun readerIndexAt(lines: List<TranscriptLine>, ms: Long): Int {
    var lo = 0
    var hi = lines.size - 1
    var found = -1
    while (lo <= hi) {
        val mid = (lo + hi) ushr 1
        if (lines[mid].startMs <= ms) {
            found = mid
            lo = mid + 1
        } else {
            hi = mid - 1
        }
    }
    return found
}

// ------------------------------------------------------------------ chapters

/**
 * Where an episode's chapters fall in its transcript (2.6.5). Each one's
 * heading is a row of the list of its own, just above the line nearest its
 * start, so a line's row is its index plus the headings up to it. A line
 * keeps its index as its key, so headings arriving later (made chapters)
 * don't move what's on screen.
 */
@Immutable
internal class ReaderChapters private constructor(
    /** The line each heading stands over, rising, one heading to a line. */
    private val starts: IntArray,
    private val titles: List<String>,
    private val times: LongArray
) {
    val size: Int get() = starts.size

    fun title(k: Int): String = titles[k]
    fun time(k: Int): Long = times[k]

    /** The line chapter [k] starts on. */
    fun lineOf(k: Int): Int = starts[k]

    /** The row of chapter [k]'s heading. */
    fun headingRow(k: Int): Int = starts[k] + k

    /** How many chapters start on or before [line]: the one it's in is this less one. */
    fun through(line: Int): Int {
        var lo = 0
        var hi = starts.size
        while (lo < hi) {
            val mid = (lo + hi) ushr 1
            if (starts[mid] <= line) lo = mid + 1 else hi = mid
        }
        return lo
    }

    /** The row [line] is on. */
    fun rowOf(line: Int): Int = line + through(line)

    /** Whether a chapter starts on [line]. */
    fun startsOn(line: Int): Boolean {
        val n = through(line)
        return n > 0 && starts[n - 1] == line
    }

    /** How many headings are on or above [row]. */
    private fun headingsTo(row: Int): Int {
        var lo = 0
        var hi = starts.size
        while (lo < hi) {
            val mid = (lo + hi) ushr 1
            if (headingRow(mid) <= row) lo = mid + 1 else hi = mid
        }
        return lo
    }

    /** The chapter whose heading is [row]; -1 for a line's row. */
    fun headingAt(row: Int): Int {
        val n = headingsTo(row)
        return if (n > 0 && headingRow(n - 1) == row) n - 1 else -1
    }

    /** The line on [row]; a heading's row gives the line under it. */
    fun lineAt(row: Int): Int {
        val n = headingsTo(row)
        return if (n > 0 && headingRow(n - 1) == row) starts[n - 1] else row - n
    }

    fun keyAt(row: Int): Any {
        val k = headingAt(row)
        return if (k >= 0) "chapter" + starts[k] else lineAt(row)
    }

    companion object {
        val None = ReaderChapters(IntArray(0), emptyList(), LongArray(0))

        fun of(lines: List<TranscriptLine>, chapters: List<Chapter>): ReaderChapters {
            // A single time in the notes isn't chapters.
            if (lines.isEmpty() || chapters.size < 2) return None
            val starts = ArrayList<Int>()
            val titles = ArrayList<String>()
            val times = ArrayList<Long>()
            for (chapter in chapters.sortedBy { it.startMs }) {
                var line = readerIndexAt(lines, chapter.startMs).coerceAtLeast(0)
                val next = lines.getOrNull(line + 1)
                if (next != null && next.startMs - chapter.startMs < chapter.startMs - lines[line].startMs) line++
                // Two on one line: the first keeps it.
                if (starts.isNotEmpty() && line <= starts.last()) continue
                starts += line
                titles += chapter.title.trim()
                times += chapter.startMs
            }
            return if (starts.size < 2) None else ReaderChapters(starts.toIntArray(), titles, times.toLongArray())
        }
    }
}

/**
 * A chapter's heading in the transcript: its time and title, lit while the
 * episode is in it, softened and lagging like the lines around it. Tapped,
 * it plays from the chapter's start.
 */
@Composable
private fun ReaderHeading(
    heads: ReaderChapters,
    k: Int,
    current: State<Int>,
    focus: State<Int>,
    cascade: ReaderCascade,
    blurOn: State<Float>,
    scale: Float,
    ink: Color,
    accent: Color,
    onLine: (Long) -> Unit
) {
    val first = heads.lineOf(k)
    val end = if (k + 1 < heads.size) heads.lineOf(k + 1) else Int.MAX_VALUE
    val lit by remember(first, end, current) { derivedStateOf { current.value in first until end } }
    val strength = animateFloatAsState(if (lit) 1f else 0.5f, tween(READER_FADE_MS), label = "readerHeading")
    val softLevel by remember(first, focus) {
        derivedStateOf {
            if (!ReaderBlurSupported) 0 else (abs(first - focus.value) - READER_SHARP_ROWS).coerceIn(0, READER_SOFT_LEVELS)
        }
    }
    val softness = animateFloatAsState(softLevel.toFloat(), tween(READER_FADE_MS * 2), label = "readerHeadingSoftness")
    val time = heads.time(k)
    val titleStyle = MaterialTheme.typography.titleLarge.copy(
        fontWeight = FontWeight.Bold,
        fontSize = 20.sp * scale,
        lineHeight = 25.sp * scale
    )
    val timeStyle = MaterialTheme.typography.labelLarge.copy(
        fontFeatureSettings = "tnum",
        fontSize = 13.sp * scale
    )
    Column(
        Modifier
            .fillMaxWidth()
            .graphicsLayer {
                translationY = cascade.lag(first - focus.value)
                alpha = strength.value
                val effect = ReaderBlurCache.of(softness.value * ReaderBlurStep.toPx() * blurOn.value)
                renderEffect = effect
                compositingStrategy = if (effect != null) CompositingStrategy.Offscreen else CompositingStrategy.ModulateAlpha
            }
            .padding(start = 12.dp, end = 12.dp, top = 22.dp)
            .clip(RoundedCornerShape(14.dp))
            .clickable { onLine(time) }
            .padding(horizontal = 14.dp, vertical = 8.dp)
    ) {
        Text(
            text = EpisodeExtras.formatChapterTime(time),
            style = timeStyle,
            color = accent
        )
        Text(
            text = heads.title(k),
            style = titleStyle,
            color = ink,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis
        )
    }
}

/**
 * The rail down the transcript's right edge (2.6.5), there while you're
 * reading on your own: a thin line with the episode's chapters on it as
 * dots, the one you're in lit. Hold it and slide to go through the whole
 * episode. The dots pull the thumb onto them; crossing one swells it, its
 * title pops out of it beside the finger, a ring ripples out and the phone
 * ticks. Let go and the thumb springs onto the nearest chapter, the
 * transcript goes there, and the title tucks back in a moment later. With
 * no chapters it's a plain scrubber, the time beside the finger. Drawn as
 * the design canvas's prototype ("Transcript chapter rail").
 */
@Composable
private fun ReaderRail(
    list: LazyListState,
    lines: List<TranscriptLine>,
    heads: ReaderChapters,
    anchor: () -> Float,
    shown: Boolean,
    ink: Color,
    accent: Color,
    onGrab: () -> Unit,
    onLetGo: () -> Unit
) {
    val rows = lines.size + heads.size
    if (rows < 2) return
    val last = rows - 1
    val haptics = rememberHaptics()
    val density = LocalDensity.current
    val top = with(density) { ReaderRailTop.toPx() }
    val bottom = with(density) { ReaderRailBottom.toPx() }
    val pull = with(density) { ReaderRailSnap.toPx() }
    val latestAnchor = rememberUpdatedState(anchor)
    val latestGrab = rememberUpdatedState(onGrab)
    val latestLetGo = rememberUpdatedState(onLetGo)

    var held by remember { mutableStateOf(false) }
    // Where the finger has the thumb, 0 to 1, while it's held.
    var heldAt by remember { mutableFloatStateOf(0f) }
    var boxHeight by remember { mutableIntStateOf(0) }
    // The titles stay out a moment after letting go.
    var peek by remember { mutableStateOf(false) }
    LaunchedEffect(held) {
        if (held) {
            peek = true
        } else if (peek) {
            delay(1_500)
            peek = false
        }
    }

    // Where the list is, 0 to 1: the row at the spot the line being said rests.
    val listAt = remember(list, last) {
        derivedStateOf {
            val info = list.layoutInfo
            val at = latestAnchor.value()
            val item = info.visibleItemsInfo.lastOrNull { it.index <= last && it.offset <= at }
                ?: info.visibleItemsInfo.firstOrNull()
            if (item == null) {
                0f
            } else {
                val within = if (item.size > 0) ((at - item.offset) / item.size).coerceIn(0f, 1f) else 0f
                ((item.index.coerceAtMost(last) + within) / last).coerceIn(0f, 1f)
            }
        }
    }
    fun markOf(k: Int): Float = heads.headingRow(k).toFloat() / last
    fun rowAt(f: Float): Int = (f * last).roundToInt().coerceIn(0, last)
    fun chapterAt(f: Float): Int = if (heads.size == 0) -1 else heads.through(heads.lineAt(rowAt(f))) - 1
    fun nearestMark(f: Float): Int {
        var best = 0
        for (k in 1 until heads.size) if (abs(markOf(k) - f) < abs(markOf(best) - f)) best = k
        return best
    }
    fun yOf(f: Float): Float = top + f * (boxHeight - top - bottom).coerceAtLeast(1f)

    // The thumb: on the finger while held, sprung back onto the list after.
    // Driven here, not by composition, so a scrolling list moves it without
    // recomposing the rail every frame.
    val thumb = remember { Animatable(0f) }
    LaunchedEffect(list, last) {
        var first = true
        snapshotFlow { if (held) heldAt else listAt.value }.collectLatest { target ->
            if (first || held) {
                first = false
                thumb.snapTo(target)
            } else {
                thumb.animateTo(target, spring(dampingRatio = 0.55f, stiffness = 380f))
            }
        }
    }
    // The chapter the finger (or the list) is in; changes only at a dot.
    val here by remember(heads, last) { derivedStateOf { chapterAt(if (held) heldAt else listAt.value) } }
    val showing = held || peek

    // The ripple a crossed dot sends out, with the tick.
    val ring = remember { Animatable(1f) }
    var ringAt by remember { mutableFloatStateOf(0f) }
    var ringSeq by remember { mutableIntStateOf(0) }
    LaunchedEffect(ringSeq) {
        if (ringSeq == 0) return@LaunchedEffect
        ring.snapTo(0f)
        ring.animateTo(1f, tween(560, easing = LinearOutSlowInEasing))
    }

    // Rows to go to, newest only: the list catches up with the finger.
    val wanted = remember { Channel<Int>(Channel.CONFLATED) }
    LaunchedEffect(list) {
        for (row in wanted) {
            try {
                list.scrollToItem(row)
                list.scrollBy(-latestAnchor.value())
            } catch (e: CancellationException) {
                // Another scroll took the list; keep taking rows.
                currentCoroutineContext().ensureActive()
            }
        }
    }

    val visible = shown || held || peek
    val shownAlpha = animateFloatAsState(if (visible) 1f else 0f, tween(if (visible) 160 else 420), label = "readerRail")
    val railAlpha = { shownAlpha.value }

    Box(
        Modifier
            .fillMaxSize()
            .onSizeChanged { boxHeight = it.height }
    ) {
        // The line, and the part above the thumb filled in.
        Box(
            Modifier
                .align(Alignment.TopEnd)
                .fillMaxHeight()
                .width(ReaderRailWidth)
                .graphicsLayer { alpha = shownAlpha.value }
                .then(
                    // Only while it shows: hidden, it mustn't take the lines' touches.
                    if (!visible) Modifier else Modifier.pointerInput(heads, last) {
                        awaitEachGesture {
                            val down = awaitFirstDown(requireUnconsumed = false)
                            val span = (size.height - top - bottom).coerceAtLeast(1f)
                            // On the thumb it's taken at once; elsewhere on the
                            // rail, once the finger moves, so a tap at the
                            // edge doesn't send the transcript flying.
                            var taken = abs(down.position.y - (top + thumb.value * span)) < 28.dp.toPx()
                            var sent = -1
                            var chapter = Int.MIN_VALUE
                            fun go(f: Float) {
                                heldAt = f
                                val row = rowAt(f)
                                if (row != sent) {
                                    sent = row
                                    wanted.trySend(row)
                                }
                                val now = chapterAt(f)
                                if (now != chapter) {
                                    if (chapter != Int.MIN_VALUE) {
                                        haptics.play(Haptic.Tick)
                                        ringAt = markOf(nearestMark(f))
                                        ringSeq++
                                    }
                                    chapter = now
                                }
                            }
                            fun move(y: Float) {
                                var f = ((y - top) / span).coerceIn(0f, 1f)
                                // The dots pull the thumb onto them.
                                if (heads.size > 0) {
                                    val k = nearestMark(f)
                                    if (abs(markOf(k) - f) * span < pull) f = markOf(k)
                                }
                                go(f)
                            }
                            fun take() {
                                held = true
                                latestGrab.value()
                            }
                            if (taken) {
                                down.consume()
                                take()
                                move(down.position.y)
                            }
                            try {
                                while (true) {
                                    val event = awaitPointerEvent()
                                    val change = event.changes.firstOrNull { it.id == down.id } ?: break
                                    if (!change.pressed) {
                                        if (taken) {
                                            change.consume()
                                            // Rails enforced: let go between two
                                            // chapters and it lands on the nearer.
                                            if (heads.size > 0) go(markOf(nearestMark(heldAt)))
                                        }
                                        break
                                    }
                                    if (!taken && abs(change.position.y - down.position.y) > viewConfiguration.touchSlop) {
                                        taken = true
                                        take()
                                    }
                                    if (taken) {
                                        change.consume()
                                        move(change.position.y)
                                    }
                                }
                            } finally {
                                if (taken) {
                                    held = false
                                    latestLetGo.value()
                                }
                            }
                        }
                    }
                )
                .drawBehind {
                    val end = size.height - bottom
                    if (end <= top) return@drawBehind
                    val x = size.width - ReaderRailCenter.toPx()
                    drawLine(
                        color = ink.copy(alpha = 0.16f),
                        start = Offset(x, top),
                        end = Offset(x, end),
                        strokeWidth = 2.dp.toPx(),
                        cap = StrokeCap.Round
                    )
                    drawLine(
                        color = accent.copy(alpha = 0.6f),
                        start = Offset(x, top),
                        end = Offset(x, top + thumb.value * (end - top)),
                        strokeWidth = 2.dp.toPx(),
                        cap = StrokeCap.Round
                    )
                }
        )

        for (k in 0 until heads.size) {
            val mark = markOf(k)
            ReaderRailDot(
                y = { yOf(mark) },
                lit = showing && k == here,
                current = k == here,
                ink = ink,
                accent = accent,
                alpha = railAlpha
            )
        }

        // The ripple, under the thumb.
        Box(
            Modifier
                .align(Alignment.TopEnd)
                .offset { IntOffset(-(ReaderRailCenter - 7.dp).roundToPx(), (yOf(ringAt) - 7.dp.toPx()).roundToInt()) }
                .size(14.dp)
                .graphicsLayer {
                    val k = ring.value
                    scaleX = 1f + 2.2f * k
                    scaleY = 1f + 2.2f * k
                    alpha = (1f - k) * 0.8f * shownAlpha.value
                }
                .border(2.dp, accent, CircleShape)
        )

        // The thumb: a white bead ringed in the accent, larger while held.
        val bead by androidx.compose.animation.core.animateDpAsState(
            if (held) 24.dp else 16.dp,
            spring(dampingRatio = 0.6f, stiffness = 500f),
            label = "railBead"
        )
        Box(
            Modifier
                .align(Alignment.TopEnd)
                .offset { IntOffset(-(ReaderRailCenter - bead / 2).roundToPx(), (yOf(thumb.value) - bead.toPx() / 2).roundToInt()) }
                .size(bead)
                .graphicsLayer { alpha = shownAlpha.value }
                .shadow(4.dp, CircleShape)
                .background(Color.White, CircleShape)
                .border(3.dp, accent, CircleShape)
        )

        // The titles, out of their dots; with no chapters, the time by the finger.
        for (k in 0 until heads.size) {
            val mark = markOf(k)
            ReaderRailPill(
                y = { yOf(mark) },
                lit = showing && k == here,
                time = EpisodeExtras.formatChapterTime(heads.time(k)),
                title = heads.title(k),
                accent = accent,
                alpha = railAlpha
            )
        }
        if (heads.size == 0) {
            ReaderRailPill(
                y = { yOf(thumb.value) },
                lit = held,
                time = EpisodeExtras.formatChapterTime(lines[heads.lineAt(rowAt(heldAt)).coerceIn(0, lines.lastIndex)].startMs),
                title = "",
                accent = accent,
                alpha = railAlpha
            )
        }
    }
}

/** A chapter's dot: lit while the episode (or the finger) is in it, swollen while its title is out. */
@Composable
private fun BoxScope.ReaderRailDot(
    y: () -> Float,
    lit: Boolean,
    current: Boolean,
    ink: Color,
    accent: Color,
    alpha: () -> Float
) {
    val scale by animateFloatAsState(
        when {
            lit -> 1.9f
            current -> 1.3f
            else -> 1f
        },
        spring(dampingRatio = 0.5f, stiffness = 500f),
        label = "railDot"
    )
    val color by androidx.compose.animation.animateColorAsState(
        if (current) accent else ink.copy(alpha = 0.5f),
        tween(200),
        label = "railDotColor"
    )
    Box(
        Modifier
            .align(Alignment.TopEnd)
            .offset { IntOffset(-(ReaderRailCenter - 5.dp).roundToPx(), (y() - 5.dp.toPx()).roundToInt()) }
            .size(10.dp)
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
                this.alpha = alpha()
            }
            .background(color, CircleShape)
    )
}

/** A chapter's title, popping out of its dot toward the transcript, and tucking back in. */
@Composable
private fun BoxScope.ReaderRailPill(
    y: () -> Float,
    lit: Boolean,
    time: String,
    title: String,
    accent: Color,
    alpha: () -> Float
) {
    val pop by animateFloatAsState(
        if (lit) 1f else 0f,
        if (lit) spring(dampingRatio = 0.55f, stiffness = 520f) else tween(160),
        label = "railPill"
    )
    if (pop <= 0.01f) return
    val on = if (accent.luminance() > 0.55f) Color(0xFF1C1416) else Color.White
    var height by remember { mutableIntStateOf(0) }
    Row(
        Modifier
            .align(Alignment.TopEnd)
            .padding(end = ReaderRailCenter + 14.dp)
            .onSizeChanged { height = it.height }
            .offset { IntOffset(0, (y() - height / 2f).roundToInt()) }
            .graphicsLayer {
                val s = 0.35f + 0.65f * pop
                scaleX = s
                scaleY = s
                transformOrigin = TransformOrigin(1f, 0.5f)
                translationX = (1f - pop) * 10.dp.toPx()
                this.alpha = (pop * 1.4f).coerceIn(0f, 1f) * alpha()
            }
            .widthIn(max = 240.dp)
            .shadow(8.dp, CircleShape)
            .background(accent, CircleShape)
            .padding(horizontal = 12.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = time,
            style = MaterialTheme.typography.labelMedium.copy(fontFeatureSettings = "tnum"),
            color = on.copy(alpha = 0.7f)
        )
        if (title.isNotBlank()) {
            Spacer(Modifier.width(8.dp))
            Text(
                text = title,
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.Bold,
                color = on,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun ReaderRow(
    line: TranscriptLine,
    index: Int,
    speaker: String?,
    current: State<Int>,
    focus: State<Int>,
    cascade: ReaderCascade,
    blurOn: State<Float>,
    clock: ReaderClock,
    style: TextStyle,
    ink: Color,
    accent: Color,
    searching: Boolean,
    matched: Boolean,
    marks: List<TranscriptMatch>,
    mark: TranscriptMatch?,
    onLine: (Long) -> Unit
) {
    // -1 said, 0 being said, 1 still to come. Only the rows whose role
    // changes recompose as the episode moves on.
    val role by remember(index, current) { derivedStateOf { (index - current.value).coerceIn(-1, 1) } }
    val alpha = animateFloatAsState(
        targetValue = when {
            searching -> if (matched) 1f else 0.35f
            role == 0 -> 1f
            role == -1 -> READER_SAID_ALPHA
            else -> READER_COMING_ALPHA
        },
        animationSpec = tween(READER_FADE_MS, easing = FastOutSlowInEasing),
        label = "readerAlpha"
    )
    val scale = animateFloatAsState(
        if (role == 0 && !searching) 1f else READER_RESTING_SCALE,
        tween(READER_FADE_MS, easing = FastOutSlowInEasing),
        label = "readerScale"
    )
    val softLevel by remember(index, focus) {
        derivedStateOf {
            if (!ReaderBlurSupported) 0 else (abs(index - focus.value) - READER_SHARP_ROWS).coerceIn(0, READER_SOFT_LEVELS)
        }
    }
    val softness = animateFloatAsState(softLevel.toFloat(), tween(READER_FADE_MS * 2), label = "readerSoftness")
    // The current line's words are lit by the wipe; its own text fades to
    // the "not said yet" strength as it becomes current, and back after.
    val live = role == 0 && !searching
    val wipe = animateFloatAsState(if (live) 1f else 0f, tween(READER_FADE_MS), label = "readerWipe")

    Box(
        Modifier
            .fillMaxWidth()
            // What moves every frame is read here, in the layer: it redraws without recomposing.
            .graphicsLayer {
                translationY = cascade.lag(index - focus.value)
                this.alpha = alpha.value
                scaleX = scale.value
                scaleY = scale.value
                transformOrigin = TransformOrigin(0f, 0.5f)
                val effect = ReaderBlurCache.of(softness.value * ReaderBlurStep.toPx() * blurOn.value)
                renderEffect = effect
                compositingStrategy = if (effect != null) CompositingStrategy.Offscreen else CompositingStrategy.ModulateAlpha
            }
            .padding(horizontal = 12.dp)
            .clip(RoundedCornerShape(14.dp))
            .clickable { onLine(line.startMs) }
            .padding(horizontal = 14.dp, vertical = 9.dp)
    ) {
        Column {
            if (speaker != null) {
                Text(
                    text = readerSpeakerName(speaker),
                    style = MaterialTheme.typography.labelLarge,
                    color = accent,
                    modifier = Modifier.padding(bottom = 4.dp)
                )
            }
            ReaderWords(line, marks, mark, style, ink, accent, clock, wipe)
        }
    }
}

/**
 * The line's words, in two layers laid out alike: the whole line at the
 * strength of words not yet said, and over it the same line at full
 * strength, drawn only where the words have been said. That region is every
 * wrapped line above the word being said, and on its line, up to the word's
 * start plus however far into the word the audio is — so the light moves in
 * reading order across a sentence that wraps, never down all its lines at once.
 */
@Composable
private fun ReaderWords(
    line: TranscriptLine,
    marks: List<TranscriptMatch>,
    mark: TranscriptMatch?,
    style: TextStyle,
    ink: Color,
    accent: Color,
    clock: ReaderClock,
    wipe: State<Float>
) {
    var layout by remember(line) { mutableStateOf<TextLayoutResult?>(null) }
    val marked: AnnotatedString = remember(line.text, marks, mark, accent) {
        buildAnnotatedString {
            append(line.text)
            marks.forEach { m ->
                val strong = m == mark
                addStyle(SpanStyle(background = accent.copy(alpha = if (strong) 0.65f else 0.28f)), m.range.first, m.range.last + 1)
            }
        }
    }
    val region = remember { Path() }
    Box(Modifier.widthIn(max = 720.dp)) {
        Text(
            text = marked,
            style = style,
            color = ink,
            onTextLayout = { layout = it },
            modifier = Modifier.graphicsLayer { alpha = 1f - (1f - READER_UNSAID_ALPHA) * wipe.value }
        )
        if (wipe.value > 0f) {
            Text(
                text = line.text,
                style = style,
                color = ink,
                modifier = Modifier
                    .graphicsLayer { alpha = wipe.value }
                    .drawWithContent {
                        val l = layout ?: return@drawWithContent
                        // Read in the draw phase: the wipe redraws every frame
                        // without recomposing anything.
                        if (readerSpokenRegion(l, line, clock.ms.longValue, region)) {
                            clipPath(region) { this@drawWithContent.drawContent() }
                        }
                    }
            )
        }
    }
}

/** Fills [out] with where [line]'s words have been said by [now]; false when none have. */
private fun readerSpokenRegion(layout: TextLayoutResult, line: TranscriptLine, now: Long, out: Path): Boolean {
    out.reset()
    val words = line.words
    if (words.isEmpty() || now < words.first().startMs) return false
    var k = 0
    for (i in words.indices) if (words[i].startMs <= now) k = i else break
    val word = words[k]
    if (word.from >= layout.layoutInput.text.length) return false
    val progress = if (word.endMs > word.startMs) {
        ((now - word.startMs).toFloat() / (word.endMs - word.startMs)).coerceIn(0f, 1f)
    } else {
        1f
    }
    val row = layout.getLineForOffset(word.from)
    val width = layout.size.width.toFloat()
    for (i in 0 until row) {
        out.addRect(Rect(0f, layout.getLineTop(i), width, layout.getLineBottom(i)))
    }
    val left = layout.getBoundingBox(word.from).left
    val right = layout.getBoundingBox((word.to - 1).coerceAtLeast(word.from)).right
    val x = left + (right - left) * progress
    out.addRect(Rect(minOf(layout.getLineLeft(row), left), layout.getLineTop(row), x, layout.getLineBottom(row)))
    return true
}

/** "Speaker 2" from Deepgram, in the phone's language; a transcript's own names as they are. */
private fun readerSpeakerName(raw: String): String {
    val number = Regex("^Speaker (\\d+)$").find(raw)?.groupValues?.get(1) ?: return raw
    return tr("Speaker {0}", number)
}

// ------------------------------------------------------------------ clock

/**
 * Where the transcript is, in milliseconds (the playback position plus
 * [READER_LEAD_MS]), moving smoothly between the player's ticks — which come
 * a few times a second — at the playback [speed], so the words keep pace at
 * 1.5× as well as at 1×. While playing it updates every frame, for the wipe;
 * paused, it rests.
 */
@Stable
private class ReaderClock(positionMs: Long) {
    val ms = mutableLongStateOf(positionMs + READER_LEAD_MS)

    private var baseMs = positionMs + READER_LEAD_MS
    private var baseNanos = System.nanoTime()
    private var holdMs = Long.MIN_VALUE
    private var speed = 1f

    suspend fun follow(positionMs: Long, playing: Boolean, speed: Float) {
        val target = positionMs + READER_LEAD_MS
        val shown = ms.longValue
        this.speed = speed.coerceIn(0.25f, 4f)
        baseMs = target
        baseNanos = System.nanoTime()
        holdMs = if (playing && shown - target in 1..READER_BACKSTEP_MS) shown else Long.MIN_VALUE
        ms.longValue = maxOf(target, holdMs)
        if (!playing) return
        while (true) {
            withFrameNanos { }
            ms.longValue = nowMs()
        }
    }

    /** Straight to [positionMs], for a tapped line: it lights now, not at the next tick. */
    fun jump(positionMs: Long) {
        baseMs = positionMs + READER_LEAD_MS
        baseNanos = System.nanoTime()
        holdMs = Long.MIN_VALUE
        ms.longValue = baseMs
    }

    private fun nowMs(): Long {
        val elapsed = ((System.nanoTime() - baseNanos) / 1_000_000L * speed).toLong()
            .coerceAtMost(READER_MAX_EXTRAPOLATE_MS)
        return maxOf(baseMs + elapsed, holdMs)
    }
}

// ------------------------------------------------------------------ following

/**
 * Whether the person is reading on their own: set by any scroll that comes
 * from them (it reaches the list through nested scrolling; the follower's
 * own glides don't), cleared once the list has been still for
 * [READER_RESUME_AFTER_MS].
 */
@Stable
private class ReaderReading(private val list: LazyListState, private val scope: CoroutineScope) : NestedScrollConnection {
    var active by mutableStateOf(false)
        private set
    private var release: Job? = null
    /** The rail is being held (2.6.5). */
    private var held = false

    override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
        if (available.y != 0f && !held && release?.isActive != true) {
            active = true
            release = scope.launch {
                awaitRest()
                active = false
            }
        }
        return Offset.Zero
    }

    fun resume() {
        release?.cancel()
        release = null
        held = false
        active = false
    }

    /** The rail taken hold of: reading on one's own until it's let go and the list rests. */
    fun grab() {
        release?.cancel()
        release = null
        held = true
        active = true
    }

    fun letGo() {
        if (!held) return
        held = false
        release = scope.launch {
            awaitRest()
            active = false
        }
    }

    private suspend fun awaitRest() {
        while (true) {
            snapshotFlow { list.isScrollInProgress }.first { !it }
            withTimeoutOrNull(READER_RESUME_AFTER_MS) {
                snapshotFlow { list.isScrollInProgress }.first { it }
            } ?: return
        }
    }
}

/** Moves the list so a row rests at the anchor, on a spring. */
private class ReaderFollower(private val list: LazyListState, private val cascade: ReaderCascade) {
    private var velocity = 0f
    private var placed = false

    /**
     * Where the current line rests, in pixels below the top of the list's
     * content (2.5). The first lines can't scroll that far down, so at the
     * start of an episode they sit near the top, as lyrics do, rather than
     * under a gap; from the third line or so on, the line being said settles
     * here, about a quarter of the way down.
     */
    var anchor = 0f

    /** Glides row [index] into place; false when a touch took the list first. */
    suspend fun glideTo(index: Int): Boolean {
        val viewport = snapshotFlow { list.layoutInfo.viewportSize.height }.first { it > 0 }
        try {
            if (!placed) {
                // Opened mid-episode: be there already.
                list.scrollToItem(index)
                list.scrollBy(-anchor)
                placed = true
                return true
            }
            if (list.layoutInfo.visibleItemsInfo.none { it.index == index }) {
                // Far off (a seek, a search, back from reading): land a short
                // way out, so the last stretch still glides in.
                val lead = viewport * 0.2f
                val above = index < list.firstVisibleItemIndex
                list.scrollToItem(index)
                list.scrollBy(if (above) lead - anchor else -anchor - lead)
                velocity = 0f
            }
            list.scroll {
                var last = withFrameNanos { it }
                cascade.begin(last)
                while (true) {
                    val now = withFrameNanos { it }
                    val dt = ((now - last) / 1e9f).coerceIn(0.001f, 0.033f)
                    last = now
                    val item = list.layoutInfo.visibleItemsInfo.firstOrNull { it.index == index } ?: break
                    val distance = item.offset - anchor
                    velocity += (READER_STIFFNESS * distance - READER_DAMPING * velocity) * dt
                    val settled = abs(distance) < 0.75f && abs(velocity) < 20f
                    val step = if (settled) distance else velocity * dt
                    val used = scrollBy(step)
                    cascade.record(now, used)
                    if (settled) break
                    if (abs(step) > 1f && abs(used) < 0.1f) break
                }
                velocity = 0f
            }
            return true
        } catch (e: CancellationException) {
            currentCoroutineContext().ensureActive()
            velocity = 0f
            return false
        }
    }
}

/**
 * The cascade's memory: how far the glide has moved the list over the last
 * few hundred milliseconds. A row n lines below the current one is drawn
 * where the list was n beats ago.
 */
@Stable
private class ReaderCascade {
    private val times = LongArray(SIZE)
    private val totals = FloatArray(SIZE)
    private var head = -1
    private var count = 0
    private var total = 0f
    private var lastMove = Long.MIN_VALUE / 2
    private val glides = mutableIntStateOf(0)
    private val frame = mutableLongStateOf(0L)

    fun begin(now: Long) {
        lastMove = now
        push(now, total)
        glides.intValue++
    }

    fun record(now: Long, delta: Float) {
        if (delta != 0f) {
            total += delta
            lastMove = now
        }
        push(now, total)
        frame.longValue = now
    }

    suspend fun run() {
        snapshotFlow { glides.intValue }.collectLatest {
            while (true) {
                val now = withFrameNanos { it }
                frame.longValue = now
                if (now - lastMove > READER_LAG_WINDOW_NANOS) break
            }
        }
    }

    fun lag(rowsBelow: Int): Float {
        if (rowsBelow <= 0) return 0f
        val now = frame.longValue
        val delay = min(rowsBelow, READER_LAG_ROWS) * READER_LAG_STEP_NANOS
        if (now - lastMove > delay) return 0f
        return (total - totalAt(now - delay)).coerceAtLeast(0f)
    }

    private fun push(time: Long, value: Float) {
        head = (head + 1) % SIZE
        times[head] = time
        totals[head] = value
        if (count < SIZE) count++
    }

    private fun totalAt(time: Long): Float {
        var i = head
        var newerTime = Long.MAX_VALUE
        var newerValue = total
        repeat(count) {
            val t = times[i]
            val v = totals[i]
            if (t <= time) {
                if (newerTime == Long.MAX_VALUE || newerTime == t) return v
                return v + (newerValue - v) * ((time - t).toFloat() / (newerTime - t))
            }
            newerTime = t
            newerValue = v
            i = (i - 1 + SIZE) % SIZE
        }
        return newerValue
    }

    private companion object {
        const val SIZE = 128
    }
}

/** Blur effects by radius, made once each: a layer mustn't allocate per frame. */
private object ReaderBlurCache {
    private val effects = HashMap<Int, RenderEffect>()

    fun of(radiusPx: Float): RenderEffect? {
        if (!ReaderBlurSupported) return null
        val key = (radiusPx * 2f).roundToInt()
        if (key <= 0) return null
        return effects.getOrPut(key) { BlurEffect(key / 2f, key / 2f, TileMode.Decal) }
    }
}

/**
 * Lines melt into the panel at the top and bottom instead of being cut off by
 * its edges. The mask is made once per size, not per frame.
 */
private fun Modifier.readerEdgeFade(top: Dp, bottom: Dp): Modifier = this
    .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
    .drawWithCache {
        val h = size.height.coerceAtLeast(1f)
        val t = (top.toPx() / h).coerceIn(0f, 0.5f)
        val b = (bottom.toPx() / h).coerceIn(0f, 0.5f)
        val mask = Brush.verticalGradient(
            0f to Color.Transparent,
            t to Color.Black,
            1f - b to Color.Black,
            1f to Color.Transparent
        )
        onDrawWithContent {
            drawContent()
            drawRect(mask, blendMode = BlendMode.DstIn)
        }
    }
