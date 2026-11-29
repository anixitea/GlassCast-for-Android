package com.glasscast.app.ui

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.glasscast.app.data.DayStats
import com.glasscast.app.data.Feed
import com.glasscast.app.data.ListenStats
import com.glasscast.app.data.StatsPeriod
import com.glasscast.app.data.StatsSpan
import kotlin.math.ceil

/**
 * History's listening card (2.3), on the lines of Apple's Health app: a week,
 * a month or a year at a time, a bar a day (a bar a month for a year), with
 * the period's total and daily average over it and the shows behind it
 * under it.
 *
 * Tap a bar for that day: the number at the top becomes the day's, and the
 * shows under the chart become what you heard that day. Hold and slide to
 * run along the bars. Swipe the chart, or use the arrows, to go back a week
 * (or month, or year) and forward again, as far back as anything was
 * counted.
 */
@Composable
fun ListeningCard(
    stats: ListenStats,
    days: Map<String, DayStats>,
    feedsByUrl: Map<String, Feed>,
    modifier: Modifier = Modifier
) {
    var span by rememberSaveable { mutableStateOf(StatsSpan.WEEK) }
    var offset by rememberSaveable { mutableIntStateOf(0) }
    val period = remember(span, offset, days) { stats.period(span, offset, days) }
    val haptics = rememberHaptics()

    val sea = com.glasscast.app.ui.seaglass.LocalSea.current
    val shape = RoundedCornerShape(22.dp)
    val ground = if (sea != null) {
        Modifier
            .clip(shape)
            .background(com.glasscast.app.ui.seaglass.quietFill(sea))
            .border(0.75.dp, sea.hairline, shape)
    } else {
        Modifier.glassField(MaterialTheme.colorScheme.onSurface.copy(alpha = 0.06f), 22.dp)
    }

    fun page(by: Int) {
        val to = offset + by
        if (to > 0 || (by < 0 && !period.hasEarlier)) return
        haptics.play(Haptic.Select)
        offset = to
    }

    Column(
        modifier
            .fillMaxWidth()
            .then(ground)
            .padding(horizontal = 16.dp, vertical = 14.dp)
    ) {
        Segmented(
            options = listOf(SegmentOption(tr("Week")), SegmentOption(tr("Month")), SegmentOption(tr("Year"))),
            selected = span.ordinal,
            onSelect = {
                span = StatsSpan.entries[it]
                offset = 0
            }
        )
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
            // AnimatedContent lays its content out in a Box: without a Column
            // of its own, the period's rows all landed on top of each other.
            Column(Modifier.fillMaxWidth()) {
            PeriodView(
                period = shown,
                feedsByUrl = feedsByUrl,
                canEarlier = shown.hasEarlier,
                canLater = shown.shift < 0,
                onPage = ::page
            )
            }
        }
    }
}

@Composable
private fun PeriodView(
    period: StatsPeriod,
    feedsByUrl: Map<String, Feed>,
    canEarlier: Boolean,
    canLater: Boolean,
    onPage: (Int) -> Unit
) {
    val accent = MaterialTheme.colorScheme.primary
    val ink = MaterialTheme.colorScheme.onSurface
    val muted = MaterialTheme.colorScheme.onSurfaceVariant
    var selected by remember { mutableIntStateOf(-1) }
    val pick = period.bars.getOrNull(selected)

    // ---- the number at the top: the period, or the bar tapped ----
    Row(verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(
                text = when {
                    pick != null -> period.names[selected].uppercase()
                    period.shift == 0 -> when (period.span) {
                        StatsSpan.WEEK -> tr("THIS WEEK")
                        StatsSpan.MONTH -> tr("THIS MONTH")
                        StatsSpan.YEAR -> tr("THIS YEAR")
                    }
                    else -> period.title.uppercase()
                },
                style = MaterialTheme.typography.labelMedium,
                color = muted,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = formatCompact(pick?.listenedMs ?: period.totalMs).ifBlank { "0m" },
                style = MaterialTheme.typography.headlineMedium,
                fontWeight = FontWeight.Bold,
                color = ink,
                maxLines = 1
            )
            Text(
                text = when {
                    pick != null -> if (pick.savedMs > 0) tr("{0} saved", formatCompact(pick.savedMs)) else " "
                    else -> tr("{0} a day, on average", formatCompact(period.dailyAverageMs).ifBlank { "0m" })
                },
                style = MaterialTheme.typography.bodySmall,
                color = muted,
                maxLines = 1
            )
        }
        PageArrow(Icons.AutoMirrored.Filled.KeyboardArrowLeft, tr("Earlier"), canEarlier) { onPage(-1) }
        Spacer(Modifier.width(4.dp))
        PageArrow(Icons.AutoMirrored.Filled.KeyboardArrowRight, tr("Later"), canLater) { onPage(1) }
    }
    Spacer(Modifier.height(12.dp))

    // ---- the chart ----
    BarChart(
        period = period,
        selected = selected,
        accent = accent,
        grid = muted,
        onSelect = { selected = if (it == selected) -1 else it },
        onScrub = { selected = it },
        onPage = onPage
    )

    // ---- what's behind it ----
    val among = if (pick != null) listOf(pick) else period.bars
    val saved = if (pick != null) pick.savedMs else period.savedMs
    val top = remember(period, selected) { period.topShows(4, among) }
    if (pick == null && saved > 0) {
        Spacer(Modifier.height(14.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = formatCompact(saved),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = ink
            )
            Spacer(Modifier.width(8.dp))
            Text(
                text = tr("saved by speed and Skip silence"),
                style = MaterialTheme.typography.bodySmall,
                color = muted,
                maxLines = 2
            )
        }
    }
    val known = top.filter { feedsByUrl[it.first] != null }
    if (known.isNotEmpty()) {
        Spacer(Modifier.height(14.dp))
        Text(
            text = tr("MOST PLAYED"),
            style = MaterialTheme.typography.labelMedium,
            color = muted
        )
        Spacer(Modifier.height(6.dp))
        val most = known.first().second.coerceAtLeast(1L)
        known.forEach { (url, ms) ->
            val feed = feedsByUrl.getValue(url)
            Row(
                Modifier
                    .fillMaxWidth()
                    .padding(vertical = 5.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Artwork(url = feed.imageUrl, sizeDp = 34.dp, corner = 8.dp)
                Spacer(Modifier.width(10.dp))
                Column(Modifier.weight(1f)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = feed.title,
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = ink,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = formatCompact(ms),
                            style = MaterialTheme.typography.labelLarge,
                            color = muted
                        )
                    }
                    Spacer(Modifier.height(4.dp))
                    val share by animateFloatAsState((ms.toFloat() / most).coerceIn(0.04f, 1f), Motion.spatial(), label = "showShare")
                    Box(
                        Modifier
                            .fillMaxWidth(share)
                            .height(4.dp)
                            .clip(CircleShape)
                            .background(accent.copy(alpha = 0.55f))
                    )
                }
            }
        }
    }
}

@Composable
private fun PageArrow(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    description: String,
    enabled: Boolean,
    onClick: () -> Unit
) {
    Box(
        Modifier
            .size(34.dp)
            .clip(CircleShape)
            .background(MaterialTheme.colorScheme.onSurface.copy(alpha = if (enabled) 0.08f else 0.03f))
            .clickable(enabled = enabled, onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            icon,
            contentDescription = description,
            tint = MaterialTheme.colorScheme.onSurface.copy(alpha = if (enabled) 0.9f else 0.25f),
            modifier = Modifier.size(22.dp)
        )
    }
}

/**
 * The bars. Each rises when its period appears, a beat after the one before
 * it. A dashed line at the daily (or, for a year, monthly) average, and the
 * scale's top and middle at the right, as Health marks them.
 */
@Composable
private fun BarChart(
    period: StatsPeriod,
    selected: Int,
    accent: Color,
    grid: Color,
    onSelect: (Int) -> Unit,
    onScrub: (Int) -> Unit,
    onPage: (Int) -> Unit
) {
    val haptics = rememberHaptics()
    val n = period.bars.size
    val rise = remember { Animatable(0f) }
    LaunchedEffect(Unit) { rise.animateTo(1f, spring(dampingRatio = 0.8f, stiffness = 180f)) }
    val measurer = rememberTextMeasurer()
    val scaleStyle = TextStyle(fontSize = 10.sp, color = grid)
    // How far a swipe has pulled the chart, before it pages.
    var pull by remember { mutableStateOf(0f) }
    val shown by animateFloatAsState(pull, if (pull == 0f) Motion.release() else Motion.hold(), label = "chartPull")

    val values = period.bars.map { it.listenedMs }
    val average = if (period.span == StatsSpan.YEAR) period.totalMs / period.elapsed.coerceAtLeast(1) else period.dailyAverageMs
    val top = niceTop(maxOf(values.maxOrNull() ?: 0L, average))
    val scaleRoom = 30.dp

    fun barAt(x: Float, width: Float): Int {
        val slot = width / n
        return (x / slot).toInt().coerceIn(0, n - 1)
    }

    Canvas(
        Modifier
            .fillMaxWidth()
            .height(130.dp)
            .graphicsLayer { translationX = shown * 0.35f }
            .pointerInput(period.span, period.shift) {
                detectTapGestures { p ->
                    val w = size.width - scaleRoom.toPx()
                    if (p.x <= w) {
                        val i = barAt(p.x, w)
                        if (i < period.elapsed) {
                            haptics.play(Haptic.Tick)
                            onSelect(i)
                        }
                    }
                }
            }
            .pointerInput(period.span, period.shift) {
                var last = -1
                detectDragGesturesAfterLongPress(
                    onDragStart = { p ->
                        val w = size.width - scaleRoom.toPx()
                        last = barAt(p.x.coerceAtMost(w - 1f), w).coerceAtMost(period.elapsed - 1)
                        haptics.play(Haptic.Select)
                        onScrub(last)
                    },
                    onDrag = { change, _ ->
                        change.consume()
                        val w = size.width - scaleRoom.toPx()
                        val i = barAt(change.position.x.coerceIn(0f, w - 1f), w).coerceAtMost(period.elapsed - 1)
                        if (i != last && i >= 0) {
                            last = i
                            haptics.play(Haptic.Tick)
                            onScrub(i)
                        }
                    }
                )
            }
            .pointerInput(period.span, period.shift) {
                detectHorizontalDragGestures(
                    onDragEnd = {
                        val far = 56.dp.toPx()
                        when {
                            pull > far -> onPage(-1)
                            pull < -far -> onPage(1)
                        }
                        pull = 0f
                    },
                    onDragCancel = { pull = 0f }
                ) { change, dx ->
                    change.consume()
                    pull += dx
                }
            }
    ) {
        val chartW = size.width - scaleRoom.toPx()
        val baseY = size.height - 2.dp.toPx()
        val usable = baseY - 8.dp.toPx()
        // The scale: top, middle and zero, faint, with their values at the right.
        listOf(1f, 0.5f, 0f).forEach { f ->
            val y = baseY - usable * f
            drawLine(grid.copy(alpha = if (f == 0f) 0.30f else 0.14f), Offset(0f, y), Offset(chartW, y), strokeWidth = 1.dp.toPx())
            if (f > 0f) {
                val label = measurer.measure(formatCompact((top * f).toLong()), scaleStyle)
                drawText(label, topLeft = Offset(chartW + 6.dp.toPx(), y - label.size.height / 2f))
            }
        }
        val slot = chartW / n
        val barW = (slot * if (n > 12) 0.62f else 0.56f).coerceAtMost(28.dp.toPx())
        val r = rise.value
        values.forEachIndexed { i, ms ->
            val future = i >= period.elapsed
            val grow = ((r * 1.35f) - i.toFloat() / n * 0.35f).coerceIn(0f, 1f)
            val h = if (future || ms <= 0L) 3.dp.toPx() else (usable * (ms.toFloat() / top)).coerceAtLeast(3.dp.toPx()) * grow
            val x = slot * i + (slot - barW) / 2f
            val color = when {
                future -> accent.copy(alpha = 0.10f)
                selected >= 0 -> if (i == selected) accent else accent.copy(alpha = 0.26f)
                ms <= 0L -> accent.copy(alpha = 0.16f)
                period.shift == 0 && i == period.elapsed - 1 -> accent
                else -> accent.copy(alpha = 0.72f)
            }
            val corner = minOf(barW / 2f, 6.dp.toPx())
            val path = Path().apply {
                addRoundRect(
                    RoundRect(
                        left = x, top = baseY - h, right = x + barW, bottom = baseY,
                        topLeftCornerRadius = CornerRadius(corner), topRightCornerRadius = CornerRadius(corner),
                        bottomLeftCornerRadius = CornerRadius(1.dp.toPx()), bottomRightCornerRadius = CornerRadius(1.dp.toPx())
                    )
                )
            }
            drawPath(path, color)
        }
        // The average, dashed across.
        if (average > 0) {
            val y = baseY - usable * (average.toFloat() / top)
            drawLine(
                color = accent.copy(alpha = 0.9f),
                start = Offset(0f, y),
                end = Offset(chartW, y),
                strokeWidth = 1.5.dp.toPx(),
                pathEffect = PathEffect.dashPathEffect(floatArrayOf(5.dp.toPx(), 4.dp.toPx()))
            )
        }
    }
    // The bars' names under them, each centered under its bar at its own
    // width. They were each held to their bar's width, and a month's bars
    // are narrower than "15": its numbers came out cut in half (2.4).
    androidx.compose.ui.layout.Layout(
        content = {
            period.axis.forEachIndexed { i, label ->
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelSmall,
                    color = if (i == selected) accent else MaterialTheme.colorScheme.onSurfaceVariant,
                    fontWeight = if (i == selected) FontWeight.Bold else FontWeight.Medium,
                    maxLines = 1,
                    softWrap = false
                )
            }
        },
        modifier = Modifier.fillMaxWidth().padding(end = scaleRoom, top = 4.dp)
    ) { measurables, constraints ->
        val width = constraints.maxWidth
        val cell = width.toFloat() / measurables.size.coerceAtLeast(1)
        val labels = measurables.map { it.measure(androidx.compose.ui.unit.Constraints()) }
        layout(width, labels.maxOfOrNull { it.height } ?: 0) {
            labels.forEachIndexed { i, label ->
                // Centered on its bar, kept inside the chart at the ends.
                val x = (cell * i + cell / 2f - label.width / 2f).toInt()
                label.place(x.coerceIn(0, (width - label.width).coerceAtLeast(0)), 0)
            }
        }
    }
}

/** The chart's top: the biggest bar rounded up to a round number of minutes or hours. */
private fun niceTop(ms: Long): Long {
    val minutes = ms / 60_000.0
    val step = when {
        minutes <= 30 -> 10.0
        minutes <= 120 -> 30.0
        minutes <= 600 -> 60.0
        minutes <= 3000 -> 300.0
        else -> 600.0
    }
    val top = (ceil(minutes / step) * step).coerceAtLeast(step)
    return (top * 60_000).toLong().coerceAtLeast(1L)
}
