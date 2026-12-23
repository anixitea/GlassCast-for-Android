package com.glasscast.app.ui

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.glasscast.app.data.Feed
import com.glasscast.app.data.StatsPeriod
import com.glasscast.app.data.StatsSpan
import com.glasscast.app.ui.liquid.LiquidBackdrop
import com.glasscast.app.ui.liquid.LocalLiquid
import com.glasscast.app.ui.liquid.fillOf
import com.glasscast.app.ui.liquid.liquidBackdrop
import com.glasscast.app.ui.liquid.meltGlass
import com.glasscast.app.ui.liquid.rememberPageBackdrop
import com.glasscast.app.ui.scenery.cardOnPicture
import com.glasscast.app.ui.scenery.hasPicture
import com.glasscast.app.ui.scenery.rememberCalm
import com.glasscast.app.ui.seaglass.GlassContour
import com.glasscast.app.ui.seaglass.LocalSea
import com.glasscast.app.ui.seaglass.quietFill
import com.glasscast.app.ui.seaglass.rememberPigment
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

/*
 * What you've listened to, as History shows it (2.7): a week, a month or a
 * year of tubes standing side by side, each filled as high as that day was
 * long, in the colors of the shows that filled it, with the cover of the one
 * you heard most floating on top. Today's is still filling, and moves while
 * something plays.
 *
 * Tap one, or slide along them, and the page is about that day: its time at
 * the top, its shows, its episodes. In Material Glass what marks it is a
 * piece of clear glass over the tube, the way the tab bar marks a tab.
 *
 * Everything that moves goes by a few animated numbers read only while
 * placing and drawing. Sliding along them recomposes nothing but the words.
 */

/** Where the tubes are: the one that's picked is wider, and the rest make room for it. */
@Stable
internal class TubeRow(val count: Int, private val swell: Float) {
    /** Which one is picked, and it can be between two on its way. */
    val at = Animatable(0f)

    /** How much it's picked. */
    val on = Animatable(0f)

    fun near(i: Int): Float = on.value * (1f - abs(at.value - i)).coerceIn(0f, 1f)

    /** Each one's left edge and width, into [out], which is twice as long as there are tubes. */
    fun lay(width: Float, gap: Float, out: FloatArray) {
        var sum = 0f
        for (i in 0 until count) {
            val share = 1f + swell * near(i)
            out[i * 2 + 1] = share
            sum += share
        }
        val room = width - gap * (count - 1)
        var x = 0f
        for (i in 0 until count) {
            val w = room * out[i * 2 + 1] / sum
            out[i * 2] = x
            out[i * 2 + 1] = w
            x += w + gap
        }
    }

    /** The one at [x], or the nearest to it. */
    fun hit(x: Float, width: Float, gap: Float): Int {
        val out = FloatArray(count * 2)
        lay(width, gap, out)
        for (i in 0 until count) if (x < out[i * 2] + out[i * 2 + 1] + gap / 2f) return i
        return count - 1
    }
}

/** All of the tubes' outlines at once, so there's one card cut into tubes and not a card for each. */
private class TubesShape(private val row: TubeRow, private val gap: Dp) : Shape {
    override fun createOutline(size: Size, layoutDirection: LayoutDirection, density: Density): Outline {
        val lay = FloatArray(row.count * 2)
        row.lay(size.width, with(density) { gap.toPx() }, lay)
        return Outline.Generic(Path().apply {
            for (i in 0 until row.count) {
                val x = lay[i * 2]
                val w = lay[i * 2 + 1]
                addRoundRect(RoundRect(x, 0f, x + w, size.height, CornerRadius(w / 2f)))
            }
        })
    }
}

/** What a show looks like as liquid in a tube: its color, and in Sea Glass its glass's lit edge. */
private class Liquid(val body: Color, val edge: Color)

private val TubeHeight = 196.dp

/** How far the piece that marks the picked one stands out round it. */
private val MarkOut = 7.dp

/** The time at the top, the tubes and what's under them, for one period. [picked] is -1 with none. */
@Composable
internal fun Listening(
    period: StatsPeriod,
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
    /** What's behind all of it on the page, where that's no picture. */
    light: LiquidBackdrop?,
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
            AnimatedContent(
                targetState = title,
                transitionSpec = { fadeIn(Motion.effects()) togetherWith fadeOut(Motion.fastEffects()) using SizeTransform(clip = false) },
                label = "listeningTitle"
            ) { Text(it, style = MaterialTheme.typography.titleMedium, color = if (hasPicture()) ink else MaterialTheme.colorScheme.primary, maxLines = 1) }
            // The serif's own line is tight above its figures.
            if (sea) Spacer(Modifier.height(6.dp))
            Rolling(
                text = formatCompact(pick?.listenedMs ?: period.totalMs).ifBlank { "0m" },
                amount = pick?.listenedMs ?: period.totalMs,
                style = MaterialTheme.typography.displayLarge.copy(fontWeight = if (sea) FontWeight.Normal else FontWeight.Bold),
                color = ink
            )
            Text(
                text = when {
                    pick != null -> if (pick.savedMs >= 60_000L) tr("{0} saved", formatCompact(pick.savedMs)) else " "
                    else -> tr("{0} a day, on average", formatCompact(period.dailyAverageMs).ifBlank { "0m" })
                },
                style = MaterialTheme.typography.bodyMedium,
                color = muted,
                maxLines = 1
            )
        }
        Spacer(Modifier.height(14.dp))
        AnimatedContent(
            targetState = period,
            contentKey = { it.span to it.shift },
            transitionSpec = {
                if (initialState.span != targetState.span) {
                    fadeIn(Motion.effects()) togetherWith fadeOut(Motion.fastEffects()) using SizeTransform(clip = false)
                } else {
                    val back = targetState.shift < initialState.shift
                    (slideInHorizontally(Motion.spatial()) { w -> if (back) -w / 3 else w / 3 } + fadeIn(Motion.effects())) togetherWith
                        (slideOutHorizontally(Motion.spatial()) { w -> if (back) w / 3 else -w / 3 } + fadeOut(Motion.fastEffects())) using
                        SizeTransform(clip = false)
                }
            },
            label = "listeningPeriod"
        ) { shown ->
            val current = shown.span == period.span && shown.shift == period.shift
            Tubes(shown, if (current) picked else -1, onPick, feedsByUrl, live && shown.shift == 0, awake, light)
        }
        // A word more about it, when there's one worth saying.
        val saved = period.savedMs
        AnimatedVisibility(
            visible = pick == null && (saved >= 60_000L || (streak >= 2 && period.shift == 0)),
            enter = expandVertically(spring(dampingRatio = 0.9f, stiffness = 420f)) + fadeIn(Motion.effects()),
            exit = shrinkVertically(spring(dampingRatio = 0.9f, stiffness = 420f)) + fadeOut(Motion.fastEffects())
        ) {
            Row(Modifier.padding(top = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (streak >= 2 && period.shift == 0) Pill(tr("{0} days in a row", streak))
                if (saved >= 60_000L) Pill(tr("{0} saved", formatCompact(saved)))
            }
        }
    }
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

/** Words whose letters roll over one by one as they change, up for more and down for less. */
@Composable
internal fun Rolling(text: String, amount: Long, style: TextStyle, color: Color, modifier: Modifier = Modifier) {
    val before = remember { longArrayOf(amount) }
    val up = remember(amount) { (amount >= before[0]).also { before[0] = amount } }
    Row(modifier.clearAndSetSemantics { contentDescription = text }) {
        text.forEachIndexed { i, c ->
            // Lined up from the end, as numbers are.
            key(text.length - i) {
                AnimatedContent(
                    targetState = c,
                    transitionSpec = {
                        val late = (i * 22).coerceAtMost(110)
                        (slideInVertically(androidx.compose.animation.core.tween(280, late, androidx.compose.animation.core.FastOutSlowInEasing)) { h -> if (up) h * 2 / 3 else -h * 2 / 3 } +
                            fadeIn(androidx.compose.animation.core.tween(180, late))) togetherWith
                            (slideOutVertically(androidx.compose.animation.core.tween(220, late)) { h -> if (up) -h / 2 else h / 2 } + fadeOut(androidx.compose.animation.core.tween(120, late))) using
                            SizeTransform(clip = false)
                    },
                    label = "rolling"
                ) { Text(it.toString(), style = style, color = color, maxLines = 1, softWrap = false) }
            }
        }
    }
}

// ---- The tubes ----

@Composable
private fun Tubes(period: StatsPeriod, picked: Int, onPick: (Int) -> Unit, feedsByUrl: Map<String, Feed>, live: Boolean, awake: Boolean, light: LiquidBackdrop?) {
    val n = period.bars.size
    val thin = n > 12
    val gap = if (thin) 3.5.dp else if (n > 7) 6.dp else 8.dp
    val row = remember(period.span, period.shift) { TubeRow(n, swell = if (thin) 2.4f else if (n > 7) 0.75f else 0.42f) }
    val haptics = rememberHaptics()

    LaunchedEffect(picked) {
        if (picked < 0) {
            row.on.animateTo(0f, Motion.fine(Motion.release()))
            return@LaunchedEffect
        }
        // The first one picked, it comes up where it is. From one to another, it goes.
        if (row.on.value < 0.02f) row.at.snapTo(picked.toFloat())
        launch { row.on.animateTo(1f, Motion.fine(Motion.release())) }
        row.at.animateTo(picked.toFloat(), Motion.fine(spring(dampingRatio = 0.68f, stiffness = 420f)))
    }

    // ---- how high each is, and what's in it
    val top = remember(period) { period.bars.maxOf { it.listenedMs }.coerceAtLeast(1L) }
    val levels = remember(period.span, period.shift) { List(n) { Animatable(0f) } }
    val arrived = remember(period.span, period.shift) { booleanArrayOf(false) }
    LaunchedEffect(period) {
        val first = !arrived[0]
        arrived[0] = true
        period.bars.forEachIndexed { i, bar ->
            // A few minutes are still something: there's a little in it.
            val to = if (bar.listenedMs <= 0L) 0f else 0.05f + 0.95f * (bar.listenedMs.toFloat() / top)
            if (to != levels[i].targetValue || first) launch {
                if (first) delay(60L + i * if (thin) 11L else 38L)
                levels[i].animateTo(to, spring(dampingRatio = 0.56f, stiffness = 105f, visibilityThreshold = 0.0006f))
            }
        }
    }

    val shows = remember(period) { period.topShows(8).map { it.first } }
    val liquids = HashMap<String, Liquid>()
    for (url in shows) key(url) { liquids[url] = liquidOf(feedsByUrl[url]?.imageUrl.orEmpty()) }
    val other = liquidOf("")
    // From the top down, the most first: it's that one's cover that floats there.
    val parts = remember(period) {
        period.bars.map { bar ->
            val all = bar.byShow.values.sum().coerceAtLeast(1L)
            bar.byShow.entries.sortedByDescending { it.value }.map { it.key to it.value.toFloat() / all }
        }
    }

    val calm = rememberCalm()
    val clock by rememberFrameClock(running = awake && !calm, fps = 30)
    val liquid = LocalLiquid.current
    val sea = LocalSea.current
    val ink = MaterialTheme.colorScheme.onSurface
    val accent = MaterialTheme.colorScheme.primary
    // Material Glass: what the glass over the picked one looks through to.
    val behind = rememberPageBackdrop(MaterialTheme.colorScheme.background)
    if (behind != null && behind.under == null) behind.under = light
    val latestPicked by rememberUpdatedState(picked)
    val latestPick by rememberUpdatedState(onPick)

    Column(Modifier.fillMaxWidth()) {
        Box(
            Modifier
                .fillMaxWidth()
                .height(TubeHeight + MarkOut * 2)
                .pointerInput(row, period.elapsed) {
                    awaitEachGesture {
                        val down = awaitFirstDown(requireUnconsumed = false)
                        fun at(x: Float) = row.hit(x, size.width.toFloat(), gap.toPx()).coerceAtMost(period.elapsed - 1)
                        var sliding = false
                        var last = latestPicked
                        while (true) {
                            val event = awaitPointerEvent()
                            val change = event.changes.firstOrNull { it.id == down.id } ?: break
                            if (change.isConsumed) break
                            if (!change.pressed) {
                                if (!sliding) {
                                    val i = at(change.position.x)
                                    haptics.play(if (i == latestPicked) Haptic.Tap else Haptic.Select)
                                    latestPick(if (i == latestPicked) -1 else i)
                                }
                                change.consume()
                                break
                            }
                            val dx = change.position.x - down.position.x
                            val dy = change.position.y - down.position.y
                            if (!sliding) {
                                if (abs(dy) > viewConfiguration.touchSlop && abs(dy) > abs(dx)) break
                                if (abs(dx) > viewConfiguration.touchSlop) sliding = true
                            }
                            if (sliding) {
                                change.consume()
                                val i = at(change.position.x)
                                if (i != last) {
                                    last = i
                                    haptics.play(Haptic.Tick)
                                    latestPick(i)
                                }
                            }
                        }
                    }
                }
        ) {
            // Flat, and behind: Original's mark. Sea Glass's is a paler one with an edge.
            if (liquid == null) Canvas(Modifier.fillMaxSize()) {
                val on = row.on.value.coerceIn(0f, 1f)
                if (on < 0.01f) return@Canvas
                val (x, w) = row.place(size.width, gap.toPx())
                val out = MarkOut.toPx() * on
                val at = Offset(x - out, MarkOut.toPx() - out)
                val box = Size(w + out * 2f, size.height - (MarkOut.toPx() - out) * 2f)
                val round = CornerRadius(box.width / 2f)
                drawRoundRect(if (sea != null) sea.raised.copy(alpha = on) else accent.copy(alpha = 0.22f * on), at, box, round)
                if (sea != null) drawRoundRect(sea.brand.ink.copy(alpha = 0.40f * on), at, box, round, style = Stroke(1.dp.toPx()))
            }
            Box(
                Modifier
                    .fillMaxSize()
                    .liquidBackdrop(behind)
                    .padding(vertical = MarkOut)
            ) {
                val empty = when {
                    liquid != null -> if (hasPicture()) liquid.tones.cardHigh else liquid.tones.onContainer.copy(alpha = if (liquid.dark) 0.11f else 0.075f)
                    sea != null -> if (hasPicture()) sea.card else quietFill(sea)
                    else -> if (hasPicture()) MaterialTheme.colorScheme.surfaceContainerHigh else ink.copy(alpha = 0.075f)
                }
                Box(
                    Modifier
                        .fillMaxSize()
                        .graphicsLayer {
                            shape = TubesShape(row, gap)
                            clip = true
                        }
                        .cardOnPicture(empty)
                )
                val tube = remember { Path() }
                val wave = remember { Path() }
                val lay = remember(n) { FloatArray(n * 2) }
                Canvas(Modifier.fillMaxSize()) {
                    row.lay(size.width, gap.toPx(), lay)
                    val on = row.on.value.coerceIn(0f, 1f)
                    for (i in 0 until n) {
                        val x = lay[i * 2]
                        val w = lay[i * 2 + 1]
                        val level = levels[i].value
                        val quiet = 1f - 0.52f * (on - row.near(i)).coerceIn(0f, 1f)
                        tube.reset()
                        tube.addRoundRect(RoundRect(x, 0f, x + w, size.height, CornerRadius(w / 2f)))
                        if (level > 0.002f) {
                            // It laps a little, rocks as it comes to rest, and today's laps higher while something plays.
                            val rocking = (abs(levels[i].velocity) * 3.4f).coerceAtMost(5f)
                            val lapping = if (live && i == period.elapsed - 1) 2.6f else 1.5f
                            val swing = if (thin) 0f else (rocking + lapping).dp.toPx() * (w / 46.dp.toPx()).coerceAtMost(1.2f)
                            clipPath(tube) {
                                pour(wave, x, w, size.height * (1f - level.coerceAtMost(1.02f)), swing, clock * 1.9f + level * 26f + i * 1.7f, parts[i], quiet) { liquids[it] ?: other }
                                if (sea != null) drawRect(
                                    Brush.horizontalGradient(0f to Color.White.copy(alpha = 0.42f * quiet), 0.42f to Color.White.copy(alpha = 0f), 1f to Color.White.copy(alpha = 0.10f * quiet), startX = x, endX = x + w),
                                    Offset(x, size.height * (1f - level)), Size(w, size.height * level)
                                )
                            }
                        }
                        // Sea Glass: the tube is glass as well, and has an edge.
                        if (sea != null && !thin) drawPath(tube, sea.hairline, style = Stroke(0.75.dp.toPx()))
                    }
                }
                // The cover that floats in each: whose day it was.
                if (!thin) FloatingCovers(
                    art = period.bars.map { bar -> bar.byShow.maxByOrNull { it.value }?.key?.let { feedsByUrl[it]?.imageUrl }.orEmpty() },
                    row = row, gap = gap, levels = levels,
                    bob = { sin(clock * 1.9f + it * 1.7f) * (if (live && it == period.elapsed - 1) 1.6f else 0.9f) }
                )
            }
            // Clear glass over the one that's picked.
            if (liquid != null) Box(
                Modifier
                    .fillMaxSize()
                    .graphicsLayer { alpha = (row.on.value * 2.2f).coerceIn(0f, 1f) }
                    .meltGlass(behind, liquid.dark, blur = 0.dp, bend = if (thin) 7.dp else 11.dp) { d ->
                        val on = row.on.value.coerceIn(0f, 1.15f)
                        if (on > 0.01f) {
                            val (x, w) = row.place(d.size.width, gap.value * d.density)
                            val out = MarkOut.value * d.density
                            val k = 0.82f + 0.18f * on
                            val wide = (w + out * 2f) * k
                            val tall = d.size.height * (0.93f + 0.07f * on)
                            piece(
                                (x + w / 2f - wide / 2f) / d.density, (d.size.height - tall) / 2f / d.density, wide / d.density, tall / d.density,
                                liquid.tones.surface, if (liquid.dark) 0.06f else 0.10f, ink, plain = true
                            )
                        }
                    }
            )
        }
        Names(period, picked, row, gap, thin)
    }
}

/** The picked tube's place, between two of them on its way from one to the other. */
private fun TubeRow.place(width: Float, gap: Float): Pair<Float, Float> {
    val lay = FloatArray(count * 2)
    lay(width, gap, lay)
    val at = at.value.coerceIn(0f, count - 1f)
    val i = at.toInt()
    val next = (i + 1).coerceAtMost(count - 1)
    val k = at - i
    return (lay[i * 2] + (lay[next * 2] - lay[i * 2]) * k) to (lay[i * 2 + 1] + (lay[next * 2 + 1] - lay[i * 2 + 1]) * k)
}

/** Fills a tube from [top] down with its [parts], each lying on the next with a wave between them. */
private fun DrawScope.pour(
    wave: Path, x: Float, w: Float, top: Float, swing: Float, phase: Float,
    parts: List<Pair<String, Float>>, strength: Float, of: (String) -> Liquid
) {
    val deep = size.height - top
    var y = top
    parts.forEachIndexed { n, (show, share) ->
        val look = of(show)
        wave.reset()
        if (swing < 0.3f) wave.addRect(androidx.compose.ui.geometry.Rect(x, y, x + w, size.height)) else {
            wave.moveTo(x, size.height)
            for (s in 0..WAVE_STEPS) {
                val f = s / WAVE_STEPS.toFloat()
                wave.lineTo(x + w * f, y + swing * (if (n == 0) 1f else 0.55f) * sin(f * 2f * PI.toFloat() * 0.92f + phase + n * 1.9f))
            }
            wave.lineTo(x + w, size.height)
            wave.close()
        }
        drawPath(wave, look.body.copy(alpha = strength))
        y += deep * share
    }
}

private const val WAVE_STEPS = 14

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
 * The covers floating in the tubes, [art] by tube (blank: none). One isn't
 * there in a tube too shallow to float it.
 */
@Composable
private fun FloatingCovers(art: List<String>, row: TubeRow, gap: Dp, levels: List<Animatable<Float, *>>, bob: (Int) -> Float) {
    val wide = 44.dp
    val there = art.indices.filter { art[it].isNotBlank() }
    Layout(
        content = { there.forEach { i -> key(i, art[i]) { Artwork(url = art[i], sizeDp = wide, corner = wide / 2) } } },
        modifier = Modifier.fillMaxSize()
    ) { measurables, constraints ->
        val covers = measurables.map { it.measure(Constraints()) }
        val width = constraints.maxWidth.toFloat()
        val height = constraints.maxHeight.toFloat()
        layout(constraints.maxWidth, constraints.maxHeight) {
            covers.forEachIndexed { n, cover ->
                val i = there[n]
                cover.placeWithLayer(0, 0) {
                    val lay = FloatArray(row.count * 2)
                    row.lay(width, gap.toPx(), lay)
                    val w = lay[i * 2 + 1]
                    val h = height * levels[i].value
                    // Just under the surface, as far in from the sides.
                    val rim = 4.5.dp.toPx() * (w / 46.dp.toPx()).coerceAtMost(1f)
                    val k = (w - rim * 2f) / cover.width
                    scaleX = k
                    scaleY = k
                    translationX = lay[i * 2] + w / 2f - cover.width / 2f
                    translationY = height - h + w / 2f - cover.height / 2f + bob(i).dp.toPx()
                    val fits = ((h - w * 0.96f) / (w * 0.22f)).coerceIn(0f, 1f)
                    alpha = fits * (1f - 0.5f * (row.on.value - row.near(i)).coerceIn(0f, 1f))
                }
            }
        }
    }
}

/** The tubes' names under them: today's in the accent, the picked one's strong. */
@Composable
private fun Names(period: StatsPeriod, picked: Int, row: TubeRow, gap: Dp, thin: Boolean) {
    val accent = MaterialTheme.colorScheme.primary
    val ink = MaterialTheme.colorScheme.onBackground
    val muted = MaterialTheme.colorScheme.onSurfaceVariant
    val today = if (period.shift == 0) period.elapsed - 1 else -1
    val pictured = hasPicture()
    val names = period.axis.mapIndexed { i, name -> if (thin && i == picked) (i + 1).toString() else if (thin && picked >= 0 && abs(i - picked) < 3) "" else name }
    Layout(
        content = {
            names.forEachIndexed { i, name ->
                Text(
                    text = name,
                    style = MaterialTheme.typography.labelLarge,
                    color = if (i == picked) ink else if (i == today && !pictured) accent else muted,
                    fontWeight = if (i == picked || i == today) FontWeight.Bold else FontWeight.Medium,
                    maxLines = 1,
                    softWrap = false
                )
            }
        },
        modifier = Modifier.fillMaxWidth().padding(top = 5.dp)
    ) { measurables, constraints ->
        val labels = measurables.map { it.measure(Constraints()) }
        val width = constraints.maxWidth
        layout(width, labels.maxOfOrNull { it.height } ?: 0) {
            val lay = FloatArray(row.count * 2)
            row.lay(width.toFloat(), gap.toPx(), lay)
            labels.forEachIndexed { i, label ->
                val x = (lay[i * 2] + lay[i * 2 + 1] / 2f - label.width / 2f).roundToInt()
                label.place(x.coerceIn(0, (width - label.width).coerceAtLeast(0)), 0)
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

/**
 * The shows behind it, the most played first and largest, each cut to a shape
 * of its own. Tap one for its page.
 */
@Composable
internal fun MostPlayed(shows: List<Pair<Feed, Long>>, onOpen: (Feed) -> Unit, awake: Boolean, modifier: Modifier = Modifier) {
    val calm = rememberCalm()
    val sea = LocalSea.current != null
    // The first one's edge turns, slowly.
    val clock by rememberFrameClock(running = awake && !calm, fps = 20)
    val state = rememberLazyListState()
    // Another order starts at its first; the list would follow whichever was at the edge.
    val order = shows.map { it.first.url }
    val last = remember { arrayOf(order) }
    SideEffect {
        if (last[0] != order) state.requestScrollToItem(0)
        last[0] = order
    }
    LazyRow(
        modifier.followTheme().fillMaxWidth(),
        state = state,
        contentPadding = PaddingValues(horizontal = 20.dp),
        horizontalArrangement = Arrangement.spacedBy(16.dp),
        verticalAlignment = Alignment.Bottom
    ) {
        itemsIndexed(shows, key = { _, it -> it.first.url }) { i, (feed, ms) ->
            val place = i.coerceAtMost(MedalSizes.lastIndex)
            val wide by animateDpAsState(MedalSizes[place], Motion.spatial(), label = "medal")
            val press = remember { MutableInteractionSource() }
            Column(
                Modifier
                    .animateItem()
                    .width(wide)
                    .pressGive(press)
                    .clickable(interactionSource = press, indication = null) { onOpen(feed) }
            ) {
                Box(
                    Modifier
                        .size(wide)
                        .graphicsLayer {
                            shape = if (sea) PebbleShape(place, clock * 0.07f) else RoundShape(if (place == 0) clock * 0.10f else MedalTurns[place], Medals[place])
                            clip = true
                        }
                ) { Artwork(url = feed.imageUrl, sizeDp = 138.dp, corner = 0.dp, fill = true) }
                Spacer(Modifier.height(9.dp))
                Text(formatCompact(ms), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.onBackground, maxLines = 1)
                Text(feed.title, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}
