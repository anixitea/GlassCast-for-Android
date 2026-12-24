package com.glasscast.app.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.isSpecified
import androidx.compose.ui.geometry.lerp
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import com.glasscast.app.ui.liquid.GlassFinish
import com.glasscast.app.ui.liquid.GlassTones
import com.glasscast.app.ui.liquid.LiquidBackdrop
import com.glasscast.app.ui.liquid.Parting
import com.glasscast.app.ui.liquid.meltGlass
import com.glasscast.app.ui.liquid.smooth
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import androidx.compose.ui.graphics.lerp as mixColor

/*
 * Simple Menu (Settings > Appearance; 2.7): an episode's choices as round
 * buttons fanned round the finger that held it, or round its ⋯, instead of a
 * list of them.
 *
 * Every button is the same way off, so none is a reach, and they're always in
 * the same order from the top round, on whichever side has the room. Holding,
 * the finger slides to one and lets go; the one it's on fills with the accent
 * and is named over the fan. Tapped open, or held and let go where it was, a
 * tap does it. A finger that has been round the buttons and comes off them
 * again is done with it: let go there, and it closes.
 *
 * Every look has it: Material Glass in the bars' glass, the buttons running
 * out of the finger like drops, and the others in their own buttons.
 *
 * What's in it comes from the menu itself ([MenuContent.fan]): six at the most,
 * the same choices the menu has there.
 */

/** Settings > Appearance > Simple Menu. */
val LocalSimpleMenu = compositionLocalOf { false }

/** A button across, how far it is from the finger, and how far round to the next, as they are when there's room. In dp, and radians. */
private const val ROUND = 52f
private const val REACH = 102f
private const val STEP = 0.61f

/** The least two neighbors can be apart, middle to middle. */
private const val APART = 60f
private const val LABEL = 38f

/**
 * Where [n] buttons go round [center]: from straight up, down the side of the
 * screen that's further, all of them on the screen. Where the arc is cut short
 * (near the top, or the foot) they close up, and then stand further out.
 */
internal fun fanSpots(n: Int, center: Offset, width: Float, top: Float, foot: Float, density: Float): List<Offset> {
    if (n <= 0) return emptyList()
    val half = ROUND / 2f * density
    val edge = 8f * density
    val side = if (center.x > width / 2f) -1f else 1f
    var reach = REACH * density
    while (true) {
        fun at(a: Float) = Offset(center.x + side * sin(a) * reach, center.y - cos(a) * reach)
        fun fits(a: Float) = at(a).let { it.x in (edge + half)..(width - edge - half) && it.y in (top + edge + half)..(foot - edge - half) }
        var from = 0.05f
        while (from < 3.1f && !fits(from)) from += 0.02f
        var to = from
        while (to < PI.toFloat() + 0.6f && fits(to + 0.02f)) to += 0.02f
        val step = if (n > 1) minOf(STEP, (to - from) / (n - 1)) else 0f
        if (n == 1 || step * reach >= APART * density) return List(n) { at(from + step * it) }
        if (reach > 200f * density) {
            // Nowhere it all fits (a sliver of a split screen): in a column beside it, then.
            val x = (center.x + side * REACH * density).coerceIn(edge + half, maxOf(edge + half, width - edge - half))
            val tall = APART * density * (n - 1)
            val y = (center.y - tall / 2f).coerceIn(top + edge + half, maxOf(top + edge + half, foot - edge - half - tall))
            return List(n) { Offset(x, y + APART * density * it) }
        }
        reach += 6f * density
    }
}

@Composable
internal fun Fan(
    items: List<MenuItem>,
    /** What it's round, in pixels of this window. */
    center: Offset,
    /** Opened by holding: the finger may still be down, and can slide to a choice and let go. */
    held: Boolean,
    open: Boolean,
    ready: Boolean,
    origin: () -> Offset,
    top: Float,
    foot: Float,
    /** What's written on a button, and on the one the finger's on. */
    ink: Color,
    hotInk: Color,
    danger: Color,
    /** Material Glass's tones, for buttons of glass over [behind]. Null, and the look draws each with [button] and the name on [plate]. */
    glass: GlassTones? = null,
    behind: LiquidBackdrop? = null,
    button: @Composable (index: Int, lit: State<Float>) -> Modifier = { _, _ -> Modifier },
    plate: Modifier = Modifier,
    /** The × in the middle, for the looks that draw their own; Material Glass's is the button's own glass (MeltMenu). */
    cross: Boolean = false,
    crossInk: Color = ink,
    onChoose: (MenuItem, Rect?) -> Unit,
    onDismiss: () -> Unit
) {
    val density = LocalDensity.current.density
    val haptics = rememberHaptics()
    val scope = rememberCoroutineScope()
    var size by remember { mutableStateOf(IntSize.Zero) }
    val spots = remember(items.size, center, size, top, foot) {
        if (size.width == 0) emptyList() else fanSpots(items.size, center, size.width.toFloat(), top, foot, density)
    }
    val out = remember(items.size) { List(items.size) { Animatable(0f) } }
    val hot = remember(items.size) { List(items.size) { Animatable(0f) } }
    // How long each has been letting go of the one before it, in ms, and the
    // last one of the finger's bead. Material Glass's (Parting.kt).
    val parting = remember(items.size) { List(items.size) { Animatable(0f) } }
    val leftBead = remember(items.size) { Animatable(0f) }
    val started = spots.isNotEmpty()
    LaunchedEffect(open, ready, started, items.size) {
        if (open) {
            if (ready && started) out.forEachIndexed { i, a ->
                launch {
                    delay(28L * i)
                    a.animateTo(1f, spring(dampingRatio = 0.66f, stiffness = 210f, visibilityThreshold = 0.001f))
                }
                if (glass != null) launch {
                    delay(28L * i + Parting.AFTER)
                    parting[i].animateTo(Parting.LONG.toFloat(), tween(Parting.LONG, easing = LinearEasing))
                }
            }
            if (ready && started && glass != null && held) launch {
                delay(28L * items.lastIndex + Parting.BEAD_AFTER)
                leftBead.animateTo(Parting.BEAD_LONG.toFloat(), tween(Parting.BEAD_LONG, easing = LinearEasing))
            }
        } else {
            // All home together, quicker than they came, and running into each other on the way.
            out.forEach { a -> launch { a.animateTo(0f, tween(190, easing = FastOutSlowInEasing)) } }
            parting.forEach { a -> launch { a.animateTo(0f, tween(110, easing = LinearEasing)) } }
            leftBead.snapTo(0f)
        }
    }
    val leaving by animateFloatAsState(if (open) 1f else 0f, tween(if (open) 1 else 190), label = "fanLeave")

    var lit by remember { mutableIntStateOf(-1) }
    /** Whose name is over the fan: the one the finger's on, or was last, while it fades. */
    var named by remember { mutableIntStateOf(0) }
    val now by rememberUpdatedState(items)
    val at by rememberUpdatedState(spots)
    val away by rememberUpdatedState(onDismiss)
    fun light(i: Int) {
        if (i == lit) return
        val was = lit
        lit = i
        if (i >= 0) named = i
        if (was in hot.indices) scope.launch { hot[was].animateTo(0f, Motion.fine(Motion.release())) }
        if (i in hot.indices) scope.launch { hot[i].animateTo(1f, spring(dampingRatio = 0.6f, stiffness = 700f, visibilityThreshold = 0.001f)) }
    }
    /** The button under [p], and a little round it: a thumb is wider than they are. */
    fun over(p: Offset): Int {
        val near = at.indices.minByOrNull { (at[it] - p).getDistance() } ?: return -1
        return if ((at[near] - p).getDistance() < 42f * density) near else -1
    }
    fun act(i: Int) {
        val item = now.getOrNull(i) ?: return
        val r = ROUND / 2f * density
        onChoose(item, at.getOrNull(i)?.let { Rect(it.x - r, it.y - r, it.x + r, it.y + r) })
    }

    // The finger that held it, still down in the page's own window.
    if (held) {
        val finger = PressedAnchor.finger
        val lifts = PressedAnchor.lifts
        val first = remember { lifts }
        LaunchedEffect(finger, spots) {
            if (!open || finger == null || lifts != first) return@LaunchedEffect
            val i = over(finger - origin())
            if (i != lit) {
                if (i >= 0) {
                    haptics.play(Haptic.Tick)
                    PressedAnchor.wandered = true
                }
                light(i)
            }
        }
        LaunchedEffect(lifts) {
            if (!open || lifts == first) return@LaunchedEffect
            val i = lit
            if (i >= 0) {
                light(-1)
                act(i)
            } else if (PressedAnchor.wandered) away()
        }
    }

    // The name, over the fan, or under it where there's no room above.
    val measurer = rememberTextMeasurer()
    val style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold)
    val label = items.getOrNull(named)?.label.orEmpty()
    val wide by animateFloatAsState(
        remember(label, style) { measurer.measure(label, style, maxLines = 1).size.width.toFloat() } + 34f * density,
        Motion.fastSpatial(), label = "fanLabel"
    )
    val said by animateFloatAsState(if (lit >= 0 && open) 1f else 0f, if (lit >= 0) Motion.fastEffects() else Motion.effects(), label = "fanSaid")
    fun labelAt(): Offset {
        if (spots.isEmpty()) return center
        val r = ROUND / 2f * density
        val up = minOf(spots.minOf { it.y }, if (held) center.y else Float.MAX_VALUE) - r
        val low = spots.maxOf { it.y } + r
        val gap = (14f + LABEL / 2f) * density
        val y = if (up - gap - LABEL / 2f * density > top + 4f * density) up - gap else low + gap
        val mid = (minOf(spots.minOf { it.x }, center.x) + maxOf(spots.maxOf { it.x }, center.x)) / 2f
        val room = wide / 2f + 10f * density
        return Offset(mid.coerceIn(room, maxOf(room, size.width - room)), y)
    }

    Box(
        Modifier
            .fillMaxSize()
            .onSizeChanged { size = it }
            .graphicsLayer { alpha = leaving }
            .then(
                if (glass == null) Modifier else Modifier.meltGlass(behind, glass.dark, blur = GlassFinish.menuBlur) {
                    calm = 1f
                    finish = 1f
                    // They run out of the finger like drops, and let go of each other one by one.
                    var most = 0f
                    for (a in out) most = maxOf(most, a.value)
                    val wet = smooth(0f, 0.10f, most)
                    // The finger's own bead of clear glass, which they come out of.
                    val bead = if (held) 46f * smooth(0f, 0.5f, out.firstOrNull()?.value ?: 0f) else 0f
                    if (bead > 2f) piece(center.x / density - bead / 2f, center.y / density - bead / 2f, bead, bead, glass.container, 0.16f, Color.Unspecified)
                    var before = Offset.Unspecified
                    var beforeWide = 0f
                    for (i in spots.indices) {
                        val v = out[i].value
                        if (v < 0.03f) continue
                        val k = hot[i].value
                        val c = lerp(center, spots[i], v)
                        val w = 30f + (ROUND - 30f) * v + 10f * k
                        val q = k.coerceIn(0f, 1f)
                        val ms = parting[i].value
                        val first = !before.isSpecified
                        val apart = if (first) 0f else (c - before).getDistance() / density
                        val round = (w + beforeWide) / 4f
                        // (The first has nothing before it but the bead, and on the way home there's nothing to let go of.)
                        val pull = Parting.pull(ms, if (first || !open) 99f else apart - round * 2f) * wet
                        melt = maxOf(melt, pull)
                        piece(
                            c.x / density - w / 2f, c.y / density - w / 2f, w, w,
                            mixColor(glass.container, glass.primary, q), GlassFinish.Button + (0.88f - GlassFinish.Button) * q,
                            glass.onContainer, glass.onPrimary, q,
                            // Round, and squarer under the finger, as every button here is.
                            corner = w / 2f + (18f - w / 2f) * q,
                            pull = pull
                        )
                        if (!first) {
                            val half = Parting.thread(ms, apart, round, pull)
                            if (!half.isNaN()) thread(before.x / density, before.y / density, c.x / density, c.y / density, half, pull)
                        }
                        if (i == spots.lastIndex && bead > 2f) {
                            val reach = (c - center).getDistance() / density
                            val half = Parting.beadThread(leftBead.value, reach, (w + bead) / 4f, pull)
                            if (!half.isNaN()) thread(center.x / density, center.y / density, c.x / density, c.y / density, half, Parting.BEAD_PULL)
                        }
                        before = c
                        beforeWide = w
                    }
                    if (said > 0.02f) {
                        val c = labelAt()
                        val w = wide / density * (0.86f + 0.14f * said)
                        piece(c.x / density - w / 2f, c.y / density - LABEL / 2f, w, LABEL, glass.container, GlassFinish.Button * said, glass.onContainer, pull = 0f)
                    }
                }
            )
            .pointerInput(items.size) {
                awaitEachGesture {
                    val down = awaitFirstDown()
                    var i = over(down.position)
                    if (i >= 0) {
                        haptics.play(Haptic.Tick)
                        down.consume()
                    }
                    light(i)
                    while (true) {
                        val change = awaitPointerEvent().changes.firstOrNull { it.id == down.id } ?: break
                        if (!change.pressed) {
                            light(-1)
                            if (i >= 0) {
                                change.consume()
                                act(i)
                            } else if (!change.isConsumed) {
                                // Beside them, or slid off them.
                                change.consume()
                                away()
                            }
                            break
                        }
                        val next = over(change.position)
                        if (next != i) {
                            i = next
                            light(next)
                            if (next >= 0) haptics.play(Haptic.Tick)
                        }
                    }
                }
            }
    ) {
        if (spots.size == items.size) items.forEachIndexed { i, item ->
            Box(
                Modifier
                    .size(ROUND.dp)
                    .graphicsLayer {
                        val v = out[i].value
                        val c = lerp(center, spots[i], v)
                        translationX = c.x - this.size.width / 2f
                        translationY = c.y - this.size.height / 2f
                        val k = (if (glass != null) 1f else 0.58f + 0.42f * v) * (1f + (if (glass != null) 0.10f else 0.18f) * hot[i].value)
                        scaleX = k
                        scaleY = k
                        alpha = if (glass != null) smooth(0.45f, 0.9f, v) else smooth(0.02f, 0.3f, v)
                    }
                    .then(if (glass == null) button(i, hot[i].asState()) else Modifier)
                    .semantics {
                        contentDescription = item.label
                        role = Role.Button
                        onClick { act(i); true }
                    },
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    item.icon ?: Icons.Filled.Check, contentDescription = null,
                    tint = if (lit == i) hotInk else if (item.destructive) danger else ink,
                    modifier = Modifier.size(24.dp)
                )
            }
        }
        if (cross) Box(
            Modifier
                .size(44.dp)
                .graphicsLayer {
                    translationX = center.x - this.size.width / 2f
                    translationY = center.y - this.size.height / 2f
                    val v = smooth(0f, 0.5f, out.firstOrNull()?.value ?: 0f)
                    alpha = v
                    rotationZ = -90f * (1f - v)
                }
                .then(button(items.size, remember { mutableStateOf(0f) }))
                .semantics { contentDescription = tr("Close"); role = Role.Button; onClick { away(); true } },
            contentAlignment = Alignment.Center
        ) {
            Icon(Icons.Filled.Close, contentDescription = null, tint = crossInk, modifier = Modifier.size(20.dp))
        }
        if (said > 0.01f) Box(
            Modifier
                .width((wide / density).dp)
                .height(LABEL.dp)
                .graphicsLayer {
                    val c = labelAt()
                    translationX = c.x - this.size.width / 2f
                    translationY = c.y - this.size.height / 2f
                    alpha = said
                }
                .then(plate),
            contentAlignment = Alignment.Center
        ) {
            Text(label, style = style, color = ink, maxLines = 1, softWrap = false)
        }
    }
}
