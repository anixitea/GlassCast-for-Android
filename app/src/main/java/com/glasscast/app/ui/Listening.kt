package com.glasscast.app.ui

import com.glasscast.app.data.art
import android.os.Build
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.ContentTransform
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandHorizontally
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.shrinkHorizontally
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.ClipOp
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.glasscast.app.data.Feed
import com.glasscast.app.data.StatsPeriod
import com.glasscast.app.data.StatsSpan
import com.glasscast.app.ui.liquid.GlassFinish
import com.glasscast.app.ui.liquid.LocalLiquid
import com.glasscast.app.ui.liquid.fillOf
import com.glasscast.app.ui.liquid.filled
import com.glasscast.app.ui.liquid.smooth
import com.glasscast.app.ui.scenery.hasPicture
import com.glasscast.app.ui.scenery.rememberCalm
import com.glasscast.app.ui.seaglass.GlassContour
import com.glasscast.app.ui.seaglass.LocalSea
import com.glasscast.app.ui.seaglass.quietFill
import com.glasscast.app.ui.seaglass.rememberPigment
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

/*
 * What you've listened to, as History shows it (2.7, and made over in 2.7.5):
 * how long at the top, rolling over as it changes, and under it a row of tubes
 * filled as high as each day was long, in the colors of the shows that filled
 * it, with the cover of the one you heard most floating on top. Today's is
 * still filling, and laps higher while something plays.
 *
 * Tap one, or slide along them, and the page is about that day: a drop under
 * its name goes along with your finger, the same one the player's bar has
 * (RailDrop), and the others stand back. How the row goes from a week to a
 * month and a year is in ListeningTubes.kt.
 *
 * Everything that moves goes by a few animated numbers read only while
 * placing and drawing. Sliding along recomposes nothing but the words.
 */

/** What a show looks like as liquid in a tube: its color, and in Sea Glass its glass's lit edge. */
private class Liquid(val body: Color, val edge: Color)

private val TubeHeight = 196.dp
private val NamesHeight = 30.dp
private val NamesGap = 9.dp

/** The time at the top, the tubes and what's under them, for one period. [picked] is -1 with none. */
@Composable
internal fun Listening(
    period: StatsPeriod,
    chart: Chart,
    onSpan: (StatsSpan) -> Unit,
    onPage: (Int) -> Unit,
    picked: Int,
    onPick: (Int) -> Unit,
    feedsByUrl: Map<String, Feed>,
    /** Something is playing now, so today is still filling. */
    live: Boolean,
    /** Nothing is over the page, so what moves in it may. */
    awake: Boolean,
    /** How many days in a row, today or yesterday the last of them. */
    streak: Int,
    modifier: Modifier = Modifier
) {
    val haptics = rememberHaptics()
    fun page(by: Int) {
        if (period.shift + by > 0 || (by < 0 && !period.hasEarlier)) return
        haptics.play(Haptic.Select)
        onPage(by)
    }
    val pick = period.bars.getOrNull(picked)
    val ink = MaterialTheme.colorScheme.onBackground
    val muted = MaterialTheme.colorScheme.onSurfaceVariant
    Column(modifier.fillMaxWidth()) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Segmented(
                options = listOf(SegmentOption(tr("Week")), SegmentOption(tr("Month")), SegmentOption(tr("Year"))),
                selected = period.span.ordinal,
                onSelect = { onSpan(StatsSpan.entries[it]) }
            )
            Spacer(Modifier.weight(1f))
            PageArrow(Icons.AutoMirrored.Filled.KeyboardArrowLeft, tr("Earlier"), period.hasEarlier) { page(-1) }
            Spacer(Modifier.width(6.dp))
            PageArrow(Icons.AutoMirrored.Filled.KeyboardArrowRight, tr("Later"), period.shift < 0) { page(1) }
        }
        Spacer(Modifier.height(18.dp))
        // Swiped sideways up here, it's the week before or the one after.
        Column(
            Modifier
                .fillMaxWidth()
                .pointerInput(period.span, period.shift, period.hasEarlier) {
                    var pull = 0f
                    detectHorizontalDragGestures(
                        onDragStart = { pull = 0f },
                        onDragEnd = { if (abs(pull) > 48.dp.toPx()) page(if (pull > 0f) -1 else 1) }
                    ) { change, dx ->
                        change.consume()
                        pull += dx
                    }
                }
        ) {
            val sea = LocalSea.current != null
            val title = when {
                pick != null -> period.names[picked]
                period.shift == 0 -> when (period.span) {
                    StatsSpan.WEEK -> tr("This Week")
                    StatsSpan.MONTH -> tr("This Month")
                    StatsSpan.YEAR -> tr("This Year")
                }
                else -> period.title
            }
            Changing(title) { Text(it, style = MaterialTheme.typography.titleMedium, color = if (hasPicture()) ink else MaterialTheme.colorScheme.primary, maxLines = 1) }
            // The serif's own line is tight above its figures.
            if (sea) Spacer(Modifier.height(6.dp))
            RollingTime(
                ms = pick?.listenedMs ?: period.totalMs,
                style = MaterialTheme.typography.displayLarge.copy(fontWeight = if (sea || LocalLiquid.current != null) FontWeight.Normal else FontWeight.Bold),
                color = ink
            )
            // There's always something on this line, so what's under it stays put.
            val best = pick?.byShow?.maxByOrNull { it.value }
            val name = best?.let { feedsByUrl[it.key]?.title }
            val line = when {
                pick == null -> tr("{0} a day, on average", formatCompact(period.dailyAverageMs).ifBlank { "0m" })
                pick.listenedMs < 1_000L -> tr("Nothing played")
                name == null -> tr("{0} saved", formatCompact(pick.savedMs).ifBlank { "0m" })
                best.value >= pick.listenedMs * 0.9f -> name
                else -> tr("Mostly {0}", name)
            }
            Changing(line) { Text(it, style = MaterialTheme.typography.bodyMedium, color = muted, maxLines = 1, overflow = TextOverflow.Ellipsis) }
        }
        Spacer(Modifier.height(16.dp))
        Tubes(chart, picked, onPick, feedsByUrl, live && period.shift == 0, awake)
        /*
         * A word more about the period, when there's one worth saying. It
         * stays while a day of it is picked: it went, and everything below
         * jumped up under your finger.
         */
        val saved = period.savedMs
        val facts = buildList {
            if (streak >= 2 && period.shift == 0) add(tr("{0} days in a row", streak))
            if (saved >= 60_000L) add(tr("{0} saved", formatCompact(saved)))
        }
        val last = remember { arrayOf(facts) }
        if (facts.isNotEmpty()) last[0] = facts
        AnimatedVisibility(
            visible = facts.isNotEmpty(),
            enter = expandVertically(spring(dampingRatio = 0.9f, stiffness = 420f)) + fadeIn(Motion.effects()),
            exit = shrinkVertically(spring(dampingRatio = 0.9f, stiffness = 420f)) + fadeOut(Motion.fastEffects())
        ) {
            Row(
                Modifier
                    .padding(top = 14.dp)
                    .graphicsLayer { alpha = 1f - 0.55f * chart.drop.there.value.coerceIn(0f, 1f) },
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) { facts.ifEmpty { last[0] }.forEach { Pill(it) } }
        }
    }
}

/** A line of words that changes in place: the old one goes, and the new one comes up into the same line. */
@Composable
private fun Changing(text: String, content: @Composable (String) -> Unit) {
    AnimatedContent(
        targetState = text,
        transitionSpec = { fadeIn(tween(170, delayMillis = 50)) togetherWith fadeOut(tween(90)) using SizeTransform(clip = false) },
        label = "changing"
    ) { content(it) }
}

@Composable
private fun PageArrow(icon: androidx.compose.ui.graphics.vector.ImageVector, description: String, enabled: Boolean, onClick: () -> Unit) {
    Box(
        Modifier
            .size(38.dp)
            .graphicsLayer { alpha = if (enabled) 1f else 0.45f }
            .buttonGlass(MaterialTheme.colorScheme.onSurface.copy(alpha = 0.08f), CircleShape)
            .clickable(enabled = enabled, onClick = onClick),
        contentAlignment = Alignment.Center
    ) { Icon(icon, contentDescription = description, tint = buttonInk(MaterialTheme.colorScheme.onSurface), modifier = Modifier.size(24.dp)) }
}

// ---- The tubes ----

@Composable
private fun Tubes(chart: Chart, picked: Int, onPick: (Int) -> Unit, feedsByUrl: Map<String, Feed>, live: Boolean, awake: Boolean) {
    val to = chart.to
    if (to == null) {
        Spacer(Modifier.height(TubeHeight + NamesGap + NamesHeight))
        return
    }
    val from = chart.from
    val drop = chart.drop
    val haptics = rememberHaptics()
    LaunchedEffect(drop, picked, drop.held, to.count) { drop.rest(picked) }

    // The colors of everything in the row it was and the row it is.
    val shows = remember(from, to) { (to.shows + from?.shows.orEmpty()).distinct() }
    val paint = HashMap<String, Liquid>()
    for (url in shows) key(url) { paint[url] = liquidOf(feedsByUrl[url]?.art.orEmpty()) }
    val other = liquidOf("")

    val calm = rememberCalm()
    val clock by rememberFrameClock(running = awake && !calm, fps = 30)
    val liquid = LocalLiquid.current
    val sea = LocalSea.current
    val pictured = hasPicture()
    val ink = MaterialTheme.colorScheme.onSurface
    /*
     * The tubes: a veil over whatever is behind the page and nothing more.
     * (They were ground glass over a sky, and every empty one had its own
     * patch of cloud in it.)
     */
    val glass = when {
        liquid != null && pictured -> liquid.tones.surface.copy(alpha = if (GlassFinish.liquid) 0.26f else 0.44f)
        liquid != null -> liquid.tones.onContainer.copy(alpha = (if (liquid.dark) 0.115f else 0.085f) * if (GlassFinish.liquid) 0.8f else 1f)
        sea != null -> if (pictured) sea.card.copy(alpha = 0.72f) else quietFill(sea)
        else -> if (pictured) MaterialTheme.colorScheme.surfaceContainerHigh else ink.copy(alpha = 0.075f)
    }
    val line = sea?.hairline ?: Color.Transparent
    // Liquid's can be seen into, a little. It moves more, too.
    val clear = if (liquid != null && GlassFinish.liquid) 0.90f else 1f
    val laps = when {
        calm -> 0f
        liquid != null && GlassFinish.liquid -> 1.9f
        sea != null -> 1.0f
        else -> 1.3f
    }
    val swings = if (liquid != null && GlassFinish.liquid) 6.5f else 4.6f
    fun amp() = laps + swings * chart.stir.value
    fun phase() = clock * 2.7f

    val latestPicked by rememberUpdatedState(picked)
    val latestPick by rememberUpdatedState(onPick)
    Column(
        Modifier
            .fillMaxWidth()
            .pointerInput(to.count, to.period.elapsed) {
                // Where along the row that is, up to the last day there's been.
                val last = (to.period.elapsed - 1).coerceAtLeast(0).toFloat()
                fun along(x: Float): Float {
                    val across = size.width / density
                    val i = (x / density - to.wide(across) / 2f) / (to.wide(across) + to.gap)
                    fun give(by: Float) = 0.30f * by / (by + 0.6f)
                    return if (i < 0f) -give(-i) else if (i > last) last + give(i - last) else i
                }
                fun near(x: Float) = along(x).roundToInt().coerceIn(0, last.toInt())
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    var sliding = false
                    var was = latestPicked
                    try {
                        while (true) {
                            val event = awaitPointerEvent()
                            val change = event.changes.firstOrNull { it.id == down.id } ?: break
                            if (change.isConsumed) break
                            if (!change.pressed) {
                                if (!sliding) {
                                    val i = near(change.position.x)
                                    haptics.play(if (i == latestPicked) Haptic.Tap else Haptic.Select)
                                    latestPick(if (i == latestPicked) -1 else i)
                                }
                                change.consume()
                                break
                            }
                            val gone = change.position - down.position
                            if (!sliding) {
                                if (abs(gone.y) > viewConfiguration.touchSlop && abs(gone.y) > abs(gone.x)) break
                                if (abs(gone.x) > viewConfiguration.touchSlop) sliding = true
                            }
                            if (sliding) {
                                change.consume()
                                drop.slide(along(change.position.x))
                                val i = near(change.position.x)
                                if (i != was) {
                                    was = i
                                    haptics.play(Haptic.Tick)
                                    latestPick(i)
                                }
                            }
                        }
                    } finally {
                        if (sliding) drop.release()
                    }
                }
            }
    ) {
        Box(Modifier.fillMaxWidth().height(TubeHeight)) {
            val shaded = TubesShader.there && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU
            val path = remember { Path() }
            val a = remember { FloatArray(TubesShader.MOST) }
            val b = remember { FloatArray(TubesShader.MOST) }
            Canvas(
                Modifier
                    .fillMaxSize()
                    .then(
                        if (!shaded) Modifier else Modifier.graphicsLayer {
                            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) renderEffect = TubesShader.effect(
                                chart, size.width / density, size.height / density, density,
                                amp = amp(), phase = phase(), lively = if (live && !calm) 1.5f else 0f,
                                glass = glass, line = line, clear = clear
                            )
                        }
                    )
            ) {
                val across = size.width / density
                val tall = size.height / density
                chart.heights(across, tall, a, b)
                val t = chart.flow.value
                fun fill(stand: Stand, high: FloatArray, shown: (Int) -> Float) {
                    for (i in 0 until stand.count) {
                        val strength = shown(i)
                        if (high[i] < 0.3f || strength <= 0.004f) continue
                        pour(path, stand, i, across, high[i], amp(), phase(), strength, sea != null) { paint[it] ?: other }
                    }
                }
                if (!shaded) {
                    // Without the shader: one row after the other, cut to its tubes.
                    val old = from?.takeIf { it.count != to.count && t < 0.4f }
                    val stand = old ?: to
                    val high = if (old != null) a else b
                    val here = if (from == null || from.count == to.count) 1f else if (old != null) 1f - t / 0.4f else (t - 0.4f) / 0.6f
                    for (i in 0 until stand.count) {
                        val w = stand.wide(across)
                        val x = stand.middle(i.toFloat(), across) - w / 2f
                        val top = if (stand.tubes) 0f else tall - w
                        val later = if (i < stand.period.elapsed) 1f else 0.5f
                        drawRoundRect(glass.copy(alpha = glass.alpha * here * later), Offset(x, top) * density, Size(w, tall - top) * density, CornerRadius(w / 2f * density))
                        path.rewind()
                        val from0 = if (stand.tubes) 0f else tall - high[i]
                        path.addRoundRect(RoundRect(Rect(x * density, from0 * density, (x + w) * density, size.height), CornerRadius(w / 2f * density)))
                        val tube = path
                        if (high[i] >= 0.3f) clipPath(tube) {
                            pour(Path(), stand, i, across, high[i], amp(), phase(), here * chart.quiet(i), sea != null) { paint[it] ?: other }
                        }
                    }
                    return@Canvas
                }
                when {
                    from == null || t >= 1f -> fill(to, b) { 1f }
                    from.count == to.count -> {
                        // The same tubes: what's in them turns from the one to the other as it moves.
                        fill(from, b) { if (from.parts[it] == to.parts[it]) 0f else 1f }
                        fill(to, b) { if (from.parts[it] == to.parts[it]) 1f else smooth(0.10f, 0.75f, chart.along((it + 0.5f) / to.count, t)) }
                    }
                    else -> {
                        fill(from, a) { 1f }
                        fill(to, b) { smooth(0.15f, 0.80f, chart.along((it + 0.5f) / to.count, t)) }
                    }
                }
            }
            // The cover that floats in each: whose day it was.
            val moving = chart.flow.isRunning
            if (from != null && moving && from.tubes) Covers(chart, from, old = true, ::amp, ::phase)
            if (to.tubes) Covers(chart, to, old = false, ::amp, ::phase)
        }
        Spacer(Modifier.height(NamesGap))
        Names(chart, picked)
    }
}

/** What's in the tube at [i], [high] dp up from its foot: a color for each show, one lying on the next with the same swell on each. */
private fun DrawScope.pour(
    path: Path, stand: Stand, i: Int, across: Float, high: Float, amp: Float, phase: Float, strength: Float, sheen: Boolean, of: (String) -> Liquid
) {
    val w = stand.wide(across)
    val left = (stand.middle(i.toFloat(), across) - w / 2f - stand.gap / 2f) * density
    val right = left + (w + stand.gap) * density
    val foot = size.height
    val top = foot - high * density
    val fading = strength < 0.996f
    val room = 14f * density
    if (fading) drawIntoCanvas { it.saveLayer(Rect(left, top - room, right, foot), Paint().apply { alpha = strength }) }
    var y = top
    stand.parts[i].forEachIndexed { n, (show, share) ->
        val look = of(show)
        if (n == 0) drawRect(look.body, Offset(left, top - room), Size(right - left, foot - top + room))
        else if (!stand.tubes) drawRect(look.body, Offset(left, y.roundToInt().toFloat()), Size(right - left, foot - y.roundToInt()))
        else {
            path.rewind()
            path.moveTo(left, foot)
            for (s in 0..STEPS) {
                val x = left + (right - left) * s / STEPS
                path.lineTo(x, y + 0.7f * amp * density * swell(x / density, phase))
            }
            path.lineTo(right, foot)
            path.close()
            drawPath(path, look.body)
        }
        y += high * density * share
    }
    // Sea Glass: it's glass as well, and lit from the one side.
    if (sheen) drawRect(
        Brush.horizontalGradient(
            0f to Color.White.copy(alpha = 0.42f), 0.42f to Color.White.copy(alpha = 0f), 1f to Color.White.copy(alpha = 0.10f), startX = left, endX = right
        ),
        Offset(left, top - room), Size(right - left, foot - top + room)
    )
    if (fading) drawIntoCanvas { it.restore() }
}

private const val STEPS = 14

/** A show's color as the look has it, to fill a tube with. No cover: whatever isn't in the library any more. */
@Composable
private fun liquidOf(art: String): Liquid {
    val liquid = LocalLiquid.current
    val sea = LocalSea.current
    if (art.isBlank()) {
        val gray = MaterialTheme.colorScheme.outline
        return remember(gray) { Liquid(gray, gray) }
    }
    val colors = rememberArtworkColors(art).first
    if (sea != null) {
        val glass = rememberPigment(colors.meshAccent, sea.dark)
        return remember(glass) { Liquid(lerp(glass.body, glass.ink, if (sea.dark) 0.10f else 0.20f), glass.edge) }
    }
    return remember(colors, liquid?.tones) {
        val c = if (liquid != null) liquid.tones.fillOf(colors.meshAccent) else colors.accent
        Liquid(c, c)
    }
}

/**
 * The covers floating in [stand]'s tubes, on the swell that goes through them
 * all. One that's in the same place before and after stays; the [old] ones
 * that aren't go under, and the new ones come up.
 */
@Composable
private fun Covers(chart: Chart, stand: Stand, old: Boolean, amp: () -> Float, phase: () -> Float) {
    val wide = 44.dp
    val before = chart.from
    val after = chart.to ?: return
    val same = before != null && before.count == after.count
    fun stays(i: Int) = same && before!!.covers[i] == after.covers[i] && before.levels[i] > 0f && after.levels[i] > 0f
    val there = stand.covers.indices.filter { stand.covers[it].isNotBlank() && stand.levels[it] > 0f && !(old && stays(it)) }
    val high = remember { FloatArray(TubesShader.MOST) }
    val spare = remember { FloatArray(TubesShader.MOST) }
    Layout(
        content = { there.forEach { i -> key(i, stand.covers[i]) { Artwork(url = stand.covers[i], sizeDp = wide, corner = wide / 2) } } },
        modifier = Modifier.fillMaxSize()
    ) { measurables, constraints ->
        val covers = measurables.map { it.measure(Constraints()) }
        layout(constraints.maxWidth, constraints.maxHeight) {
            covers.forEachIndexed { n, cover ->
                val i = there[n]
                cover.placeWithLayer(0, 0) {
                    val across = constraints.maxWidth / density
                    val tall = constraints.maxHeight / density
                    if (old && !same) chart.heights(across, tall, high, spare) else chart.heights(across, tall, spare, high)
                    val w = stand.wide(across)
                    val x = stand.middle(i.toFloat(), across)
                    val k = chart.along((i + 0.5f) / stand.count)
                    val shown = when {
                        old -> 1f - smooth(0f, 0.30f, k)
                        chart.flow.value >= 1f || stays(i) -> 1f
                        else -> popped((k - 0.42f) / 0.52f)
                    }
                    // Just under the surface, as far in from the sides, and never past the foot.
                    val rim = 4.5f * (w / 46f).coerceAtMost(1f)
                    val size = (w - rim * 2f) * density / cover.width
                    val y = tall - high[i].coerceAtLeast(w) + w / 2f + amp() * swell(x, phase())
                    scaleX = size * shown.coerceAtLeast(0f)
                    scaleY = scaleX
                    translationX = x * density - cover.width / 2f
                    translationY = y.coerceAtMost(tall - w / 2f + 1.5f) * density - cover.height / 2f
                    // It tips a little with the slope it's on.
                    rotationZ = amp() * (swell(x + 6f, phase()) - swell(x - 6f, phase())) * 3f
                    alpha = shown.coerceIn(0f, 1f) * chart.quiet(i)
                }
            }
        }
    }
}

/**
 * The tubes' names under them, today's in the accent. The one that's picked
 * has the drop under it, and is in the drop's ink wherever the drop is: it's
 * cut at the drop's edge as it goes by. A month's names are every seventh date,
 * and the drop says which it's on.
 */
@Composable
private fun Names(chart: Chart, picked: Int) {
    val to = chart.to ?: return
    val from = chart.from
    val drop = chart.drop
    val liquid = LocalLiquid.current
    val sea = LocalSea.current
    val muted = MaterialTheme.colorScheme.onSurfaceVariant
    val ink = MaterialTheme.colorScheme.onBackground
    val accent = if (hasPicture()) ink else MaterialTheme.colorScheme.primary
    val fill = liquid?.tones?.filled() ?: sea?.brand?.body ?: MaterialTheme.colorScheme.primary
    val onFill = liquid?.tones?.onPrimary ?: sea?.brand?.ink ?: MaterialTheme.colorScheme.onPrimary
    val style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold)
    val measurer = rememberTextMeasurer(cacheSize = 80)
    val density = LocalDensity.current
    fun set(words: List<String>) = words.map { if (it.isBlank()) null else measurer.measure(it, style, softWrap = false, maxLines = 1) }
    val now = remember(to.period.axis, style, density) { set(to.period.axis) }
    val then = remember(from?.period?.axis, style, density) { from?.let { set(it.period.axis) } }
    val dates = remember(to.count, style, density) { if (to.tubes) null else set(List(to.count) { (it + 1).toString() }) }
    val shape = remember { RailShape() }
    val path = remember { Path() }
    Canvas(Modifier.fillMaxWidth().height(NamesHeight)) {
        val across = size.width / this.density
        val t = chart.flow.value
        // Under a week the names stay as they are, and only which is today's changes.
        val same = from == null || from.period.axis == to.period.axis
        fun word(it: TextLayoutResult, middle: Float, color: Color, alpha: Float = 1f) {
            val x = (middle * this.density - it.size.width / 2f).coerceIn(0f, (size.width - it.size.width).coerceAtLeast(0f))
            drawText(it, color = color, topLeft = Offset(x, (size.height - it.size.height) / 2f), alpha = alpha)
        }
        fun row(stand: Stand, words: List<TextLayoutResult?>, alpha: Float, on: Boolean) {
            if (alpha <= 0.004f) return
            words.forEachIndexed { i, it ->
                if (it == null) return@forEachIndexed
                val today = if (!same || from == null) (if (i == stand.now) 1f else 0f)
                else (if (i == to.now) t else 0f) + (if (i == from.now) 1f - t else 0f)
                val at = stand.middle(i.toFloat(), across)
                // A date gets out of the way of the drop, which has one of its own on it.
                val clear = if (stand.tubes || drop.there.value <= 0.01f) 1f else 1f - drop.there.value.coerceIn(0f, 1f) * (1f - smooth(23f, 34f, abs(at - shape.x)))
                word(it, at, if (on) onFill else lerp(muted, accent, today.coerceIn(0f, 1f)), alpha * clear)
            }
        }
        val there = drop.there.value > 0.01f
        if (there) {
            val widest = now.maxOfOrNull { it?.size?.width ?: 0 } ?: 0
            val wide = if (to.tubes) (widest / this.density + 17f).coerceIn(28f, (to.wide(across) + to.gap - 1f).coerceAtLeast(28f)) else 34f
            shape.pose(drop, wide = wide, high = 28f, grown = 1.5f) { to.middle(it, across) }
            shape.trace(path, size.height / 2f, this.density)
            drawPath(path, fill)
        }
        val out = if (same) 0f else 1f - smooth(0f, 0.30f, t)
        val into = if (same) 1f else smooth(0.38f, 0.80f, t)
        fun words(on: Boolean) {
            if (from != null && then != null) row(from, then, out, on)
            row(to, now, into, on)
        }
        if (!there) words(on = false) else {
            clipPath(path, ClipOp.Difference) { words(on = false) }
            clipPath(path) {
                val date = dates?.getOrNull(drop.at.value.roundToInt().coerceIn(0, to.count - 1))
                if (date != null) {
                    val x = shape.x * this.density - date.size.width / 2f
                    drawText(date, color = onFill, topLeft = Offset(x, (size.height - date.size.height) / 2f))
                } else words(on = true)
            }
        }
    }
}

// ---- Most played ----

/** A cover cut to one of Material's shapes: how far out its edge is all the way round, as a share of its half-width. */
private class RoundShape(private val turn: Float, private val edge: (Double) -> Double) : Shape {
    override fun createOutline(size: Size, layoutDirection: LayoutDirection, density: Density): Outline = Outline.Generic(Path().apply {
        val r = size.minDimension / 2f
        for (i in 0..STEPS) {
            val a = 2.0 * PI * i / STEPS
            val out = edge(a + turn) * r
            val x = size.width / 2f + (out * cos(a)).toFloat()
            val y = size.height / 2f + (out * sin(a)).toFloat()
            if (i == 0) moveTo(x, y) else lineTo(x, y)
        }
        close()
    })

    private companion object {
        const val STEPS = 180
    }
}

/** Sea Glass: a cover as a pebble, no two alike, slowly turned over in the hand. */
private class PebbleShape(private val seed: Int, private val turn: Float) : Shape {
    override fun createOutline(size: Size, layoutDirection: LayoutDirection, density: Density): Outline = Outline.Generic(Path().also {
        GlassContour(size.width / density.density, size.height / density.density, 0.78f, 0.052f, 40 + seed * 9, turn).outline(density.density, it)
    })
}

/** First to fifth: the seven-sided cookie, a clover, a sunny one, a softer cookie, a circle. */
private val Medals: List<(Double) -> Double> = listOf(
    { a -> 0.96 + 0.04 * cos(7 * a) },
    { a -> 0.915 + 0.085 * cos(4 * a) },
    { a -> 0.955 + 0.045 * cos(10 * a) },
    { a -> 0.965 + 0.035 * cos(6 * a) },
    { _ -> 1.0 }
)

/** Each at rest: the clover with a leaf in each corner. */
private val MedalTurns = floatArrayOf(0f, (PI / 4).toFloat(), 0f, (PI / 6).toFloat(), 0f)

private val MedalSizes = listOf(138.dp, 116.dp, 102.dp, 92.dp, 84.dp)

/** Off quickly, a little too far, and back. */
private val Settling = CubicBezierEasing(0.30f, 1.35f, 0.50f, 1f)

/**
 * The shows behind it, the most played first and largest, each cut to a shape
 * of its own. Tap one for its page.
 *
 * The five places stay where they are, and it's what's in them that changes:
 * the one that was there shrinks away and the next comes up in its shape. (The
 * covers used to go to their new places, over each other.)
 */
@Composable
internal fun MostPlayed(shows: List<Pair<Feed, Long>>, onOpen: (Feed) -> Unit, awake: Boolean, modifier: Modifier = Modifier) {
    val calm = rememberCalm()
    // The first one's edge turns, slowly.
    val clock = rememberFrameClock(running = awake && !calm, fps = 20)
    Row(
        modifier
            .followTheme()
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState())
            .padding(start = 20.dp, end = 4.dp),
        verticalAlignment = Alignment.Bottom
    ) {
        MedalSizes.indices.forEach { place ->
            val here = shows.getOrNull(place)
            // What was there, for the way out.
            val last = remember { arrayOf(here) }
            if (here != null) last[0] = here
            AnimatedVisibility(
                visible = here != null,
                enter = expandHorizontally(spring(dampingRatio = 0.9f, stiffness = 420f), clip = false) + fadeIn(tween(160, 60)),
                exit = shrinkHorizontally(spring(dampingRatio = 0.9f, stiffness = 420f), clip = false) + fadeOut(tween(110))
            ) { last[0]?.let { (feed, ms) -> Medal(place, feed, ms, onOpen, clock::value) } }
        }
    }
}

@Composable
private fun Medal(place: Int, feed: Feed, ms: Long, onOpen: (Feed) -> Unit, clock: () -> Float) {
    val wide = MedalSizes[place]
    val sea = LocalSea.current != null
    val press = remember { MutableInteractionSource() }
    val late = place * 45
    Column(
        Modifier
            .padding(end = 16.dp)
            .width(wide)
            .pressGive(press)
            .clickable(interactionSource = press, indication = null) { onOpen(feed) }
    ) {
        AnimatedContent(
            targetState = feed,
            contentKey = { it.url },
            transitionSpec = {
                ContentTransform(
                    targetContentEnter = scaleIn(tween(460, late + 70, Settling), 0.35f) + fadeIn(tween(130, late + 70)),
                    initialContentExit = scaleOut(tween(190, late), 0.35f) + fadeOut(tween(120, late + 60)),
                    sizeTransform = SizeTransform(clip = false)
                )
            },
            label = "medal"
        ) { shown ->
            Box(
                Modifier
                    .size(wide)
                    .graphicsLayer {
                        shape = if (sea) PebbleShape(place, clock() * 0.07f) else RoundShape(if (place == 0) clock() * 0.10f else MedalTurns[place], Medals[place])
                        clip = true
                    }
            ) { Artwork(url = shown.art, sizeDp = 138.dp, corner = 0.dp, fill = true) }
        }
        Spacer(Modifier.height(9.dp))
        RollingTime(ms, MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold), MaterialTheme.colorScheme.onBackground)
        Changing(feed.title) { Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis) }
    }
}
