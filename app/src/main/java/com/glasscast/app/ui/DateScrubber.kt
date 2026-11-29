package com.glasscast.app.ui

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.UnfoldMore
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import com.glasscast.app.data.Episode
import com.glasscast.app.ui.liquid.frostedGlass
import com.glasscast.app.ui.seaglass.GlassRecipe
import com.glasscast.app.ui.seaglass.Pigment
import com.glasscast.app.ui.seaglass.clearGlass
import com.glasscast.app.ui.seaglass.seaGlass
import kotlinx.coroutines.delay
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.roundToInt

/**
 * A long show's scrubber (2.3), as Google Photos has one: once you're well
 * down a long list of episodes, a handle shows at the right edge while the
 * list moves, and drag it to run through the show by date, a bubble beside
 * it naming the month you're at. It goes again a moment after you stop.
 *
 * In each look's material: the cover's accent in Original, clear sea glass
 * in Sea Glass, frosted glass in Glass.
 */
@Composable
fun DateScrubber(
    state: LazyListState,
    /** The episodes as listed, in their order; each item's key is its guid. */
    episodes: List<Episode>,
    colors: ArtworkColors,
    /** Sea Glass: the show's glass, which the clear glass picks up. */
    glass: Pigment?,
    modifier: Modifier = Modifier
) {
    if (episodes.size < SCRUB_MIN) return
    val places = remember(episodes) { HashMap<String, Int>(episodes.size * 2).apply { episodes.forEachIndexed { i, e -> put(e.guid, i) } } }
    // The episode at the top of the screen, and the list's index of the first episode.
    val top by remember(places) {
        derivedStateOf {
            state.layoutInfo.visibleItemsInfo.firstNotNullOfOrNull { item ->
                places[item.key as? String]?.let { it to (item.index - it) }
            }
        }
    }
    val far = (top?.first ?: 0) >= SCRUB_AFTER
    val haptics = rememberHaptics()

    var dragging by remember { mutableStateOf(false) }
    var dragAt by remember { mutableFloatStateOf(0f) }
    var target by remember { mutableIntStateOf(-1) }
    var base by remember { mutableIntStateOf(0) }

    // Awake while the list moves or the handle is held, and a moment after.
    var awake by remember { mutableStateOf(false) }
    val moving = state.isScrollInProgress
    LaunchedEffect(moving, dragging, far) {
        if (far && (moving || dragging)) {
            awake = true
        } else if (!dragging) {
            delay(1500)
            awake = false
        }
    }
    // Held, it stays, however near the top the list gets: it used to go
    // once the list was back among its first episodes, and the drag with it,
    // a dozen episodes short of the top.
    val shown by animateFloatAsState(if (dragging || (awake && far)) 1f else 0f, Motion.effects(), label = "scrubShown")
    val held by animateFloatAsState(if (dragging) 1f else 0f, Motion.spatial(), label = "scrubHeld")

    // Dragging: the list follows the handle (the latest place only), and
    // at the very top of its run, to the very top of the page, cover and all.
    LaunchedEffect(target) {
        if (target == 0) state.scrollToItem(0) else if (target > 0) state.scrollToItem(base + target)
    }

    val n = episodes.size
    val resting = ((top?.first ?: 0).toFloat() / (n - 1)).coerceIn(0f, 1f)
    val smooth by animateFloatAsState(resting, Motion.fastSpatial(), label = "scrubAt")
    val fraction = if (dragging) dragAt else smooth
    val at = episodes[(fraction * (n - 1)).roundToInt().coerceIn(0, n - 1)]
    val month = remember(at.pubDate) { monthOf(at.pubDate) }
    var lastMonth by remember { mutableStateOf("") }
    LaunchedEffect(month, dragging) {
        if (dragging && month != lastMonth && lastMonth.isNotEmpty()) haptics.play(Haptic.Tick)
        lastMonth = month
    }

    BoxWithConstraints(modifier.width(220.dp)) {
        val handleH = 52.dp
        val travel = (maxHeight - handleH).coerceAtLeast(1.dp)
        Row(
            Modifier
                .align(Alignment.TopEnd)
                .offset { IntOffset(0, (travel.toPx() * fraction).roundToInt()) }
                .graphicsLayer {
                    alpha = shown
                    // In from the edge.
                    translationX = (1f - shown) * 24.dp.toPx()
                },
            verticalAlignment = Alignment.CenterVertically
        ) {
            // The month, beside the handle while it's held.
            if (held > 0.01f) {
                ScrubBubble(
                    text = month,
                    colors = colors,
                    glass = glass,
                    modifier = Modifier.graphicsLayer {
                        alpha = held
                        val s = 0.85f + 0.15f * held
                        scaleX = s
                        scaleY = s
                        transformOrigin = androidx.compose.ui.graphics.TransformOrigin(1f, 0.5f)
                    }
                )
                Spacer(Modifier.width(10.dp))
            }
            ScrubHandle(
                colors = colors,
                glass = glass,
                held = held,
                modifier = Modifier
                    .padding(end = 6.dp)
                    .size(width = 36.dp, height = handleH)
                    .then(
                        if (shown > 0.5f || dragging) {
                            Modifier.pointerInput(n, travel) {
                                val travelPx = travel.toPx()
                                detectVerticalDragGestures(
                                    onDragStart = {
                                        // Where the list is now (read afresh: this block outlives a composition).
                                        val now = top
                                        base = now?.second ?: base
                                        dragAt = ((now?.first ?: 0).toFloat() / (n - 1)).coerceIn(0f, 1f)
                                        dragging = true
                                        haptics.play(Haptic.Select)
                                    },
                                    onDragEnd = {
                                        dragging = false
                                        target = -1
                                    },
                                    onDragCancel = {
                                        dragging = false
                                        target = -1
                                    }
                                ) { change, dy ->
                                    change.consume()
                                    dragAt = (dragAt + dy / travelPx).coerceIn(0f, 1f)
                                    target = (dragAt * (n - 1)).roundToInt()
                                }
                            }
                        } else {
                            Modifier
                        }
                    )
            )
        }
    }
}

@Composable
private fun ScrubHandle(colors: ArtworkColors, glass: Pigment?, held: Float, modifier: Modifier) {
    val tokens = com.glasscast.app.ui.seaglass.LocalSea.current
    val liquid = com.glasscast.app.ui.liquid.LocalLiquid.current
    val shape = RoundedCornerShape(percent = 50)
    val (body, ink) = when {
        tokens != null -> Modifier.seaGlass(
            pigment = tokens.clearGlass(glass),
            recipe = GlassRecipe.Pebble,
            seed = 61,
            dark = tokens.dark,
            glow = { held }
        ) to tokens.ink
        liquid != null -> Modifier
            .frostedGlass(liquid.card.copy(alpha = if (liquid.dark) 0.82f else 0.88f), liquid.dark)
            .clip(shape) to liquid.ink
        else -> Modifier
            .shadow(6.dp, shape)
            .clip(shape)
            .background(colors.accent) to colors.onAccent
    }
    Box(modifier.then(body), contentAlignment = Alignment.Center) {
        Icon(Icons.Filled.UnfoldMore, contentDescription = tr("Scroll by date"), tint = ink, modifier = Modifier.size(22.dp))
    }
}

@Composable
private fun ScrubBubble(text: String, colors: ArtworkColors, glass: Pigment?, modifier: Modifier) {
    val tokens = com.glasscast.app.ui.seaglass.LocalSea.current
    val liquid = com.glasscast.app.ui.liquid.LocalLiquid.current
    val shape = RoundedCornerShape(percent = 50)
    val (body, ink) = when {
        tokens != null -> Modifier
            .shadow(4.dp, shape)
            .clip(shape)
            .background(androidx.compose.ui.graphics.lerp(tokens.card, glass?.body ?: tokens.card, 0.18f))
            .border(0.75.dp, tokens.hairline, shape) to tokens.ink
        liquid != null -> Modifier
            .frostedGlass(liquid.card.copy(alpha = if (liquid.dark) 0.86f else 0.92f), liquid.dark)
            .clip(shape) to liquid.ink
        else -> Modifier
            .shadow(6.dp, shape)
            .clip(shape)
            .background(colors.content) to (if (colors.content.luminance() > 0.5f) Color(0xFF16141A) else Color.White)
    }
    Box(modifier.then(body).padding(horizontal = 16.dp, vertical = 10.dp)) {
        Text(
            text = text,
            style = if (tokens != null) com.glasscast.app.ui.seaglass.rowTitleStyle() else MaterialTheme.typography.titleSmall,
            fontWeight = if (tokens != null) null else FontWeight.SemiBold,
            color = ink,
            maxLines = 1
        )
    }
}

/** "Nov 2024", in the phone's own way of writing a month and year. */
private fun monthOf(epochMs: Long): String {
    if (epochMs <= 0L) return ""
    val locale = Locale.getDefault()
    val pattern = android.text.format.DateFormat.getBestDateTimePattern(locale, "yMMM")
    return SimpleDateFormat(pattern, locale).format(Date(epochMs))
}

/** A list this long gets a scrubber; a shorter one scrolls quickly enough. */
private const val SCRUB_MIN = 30

/** How far down (in episodes) before the scrubber offers itself. */
private const val SCRUB_AFTER = 12
