package com.glasscast.app.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.spring
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Path
import com.glasscast.app.ui.liquid.meltGlass
import kotlinx.coroutines.launch
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.pulltorefresh.PullToRefreshState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * What a page is pulled down for: a drop out of the top of the screen
 * ([TopDrop]). It hangs from a neck for as long as letting go would do
 * nothing. At the pull that counts it lets go of the screen's edge, and while
 * the page refreshes it's there by itself, with Material's loader in it, one
 * shape turning into the next. Then the edge takes it back in.
 *
 * (It was the bubble's cookie, riding down and winding up. In Sea Glass it's
 * still a pebble, which doesn't melt.)
 *
 * Laid over the whole top of the page: it finds its own way past the clock.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BoxScope.RefreshDrop(
    state: PullToRefreshState,
    refreshing: Boolean,
    /** Material Glass: the page, for the drop to be glass over it. */
    page: com.glasscast.app.ui.liquid.LiquidBackdrop? = null
) {
    if (com.glasscast.app.ui.seaglass.LocalSea.current != null) {
        PebbleRefreshIndicator(state, refreshing, Modifier.align(Alignment.TopCenter).statusBarsPadding())
        return
    }
    val haptics = rememberHaptics()
    val busy by rememberUpdatedState(refreshing)
    // Let go of the edge, and not back in it yet.
    var loose by remember { mutableStateOf(refreshing) }
    val apart = remember { Animatable(if (refreshing) 1f else 0f) }
    val shake = remember { Animatable(0f) }
    LaunchedEffect(state) {
        snapshotFlow { state.distanceFraction }.collect { f ->
            if (f >= 1f && !loose) {
                loose = true
                if (!busy) haptics.play(Haptic.Reach)
                launch { apart.snapTo(0f); apart.animateTo(1f, tween(240, easing = CubicBezierEasing(0.16f, 0.55f, 0.35f, 1f))) }
                launch { shake.animateTo(0f, spring(0.30f + 0.4f * (1f - Motion.bounce), 560f, 0.001f), initialVelocity = 6.5f * (0.35f + 0.65f * Motion.bounce)) }
            } else if (f <= 0.02f && loose && !busy) {
                loose = false
                apart.snapTo(0f)
            }
        }
    }
    val there by remember { derivedStateOf { state.distanceFraction > 0.001f || busy } }
    if (!there) return

    val glass = com.glasscast.app.ui.liquid.LocalLiquid.current
    val fill = glass?.tones?.container ?: MaterialTheme.colorScheme.surfaceContainerHighest
    val accent = glass?.tones?.primary ?: MaterialTheme.colorScheme.primary
    val clock = WindowInsets.statusBars.asPaddingValues().calculateTopPadding().value
    val drop = remember { TopDrop() }
    fun pose() {
        val f = state.distanceFraction
        val rest = clock + 40f
        if (!loose) drop.hang(f, rest, DropRound)
        // Further than that it only gives; and going back, it's in past the edge at the end.
        else drop.loose(
            if (f > 1f) rest + 26f * (f - 1f) else -DropRound - 4f + (rest + DropRound + 4f) * f,
            DropRound, DropRound, apart.value, shake.value
        )
    }
    val path = remember { Path() }
    Box(
        Modifier
            .align(Alignment.TopCenter)
            .fillMaxWidth()
            .height((clock + 110f).dp)
            .then(
                if (glass != null && page != null) Modifier.meltGlass(page, glass.dark, blur = com.glasscast.app.ui.liquid.GlassFinish.buttonBlur) { d ->
                    pose()
                    calm = 1f
                    finish = 1f
                    drop.glass(this, d.size.width / d.density / 2f, fill, com.glasscast.app.ui.liquid.GlassFinish.Button, glass.tones.onContainer)
                } else Modifier.drawBehind {
                    pose()
                    drop.trace(path, size.width / 2f, density)
                    drawPath(path, fill)
                }
            )
    ) {
        Box(
            Modifier
                .align(Alignment.TopCenter)
                .size(36.dp)
                .graphicsLayer {
                    pose()
                    translationY = (drop.y - 18f).dp.toPx()
                    // It's in there from the start, small and turning with the pull.
                    val f = state.distanceFraction
                    val k = if (loose) 1f + 0.8f * shake.value else 0.30f + 0.55f * f.coerceIn(0f, 1f)
                    scaleX = k
                    scaleY = k
                    alpha = ((f - 0.22f) / 0.35f).coerceIn(0f, 1f)
                    rotationZ = if (loose) 0f else f * 200f
                },
            contentAlignment = Alignment.Center
        ) { ShapeLoader(progress = null, size = 36.dp, accent = accent) }
    }
}

/** Half the drop across, in dp. */
private const val DropRound = 25f

/** Sea Glass's: a pebble of clear glass, turning as it comes. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun PebbleRefreshIndicator(
    state: PullToRefreshState,
    refreshing: Boolean,
    modifier: Modifier = Modifier
) {
    // Felt as the pull gets far enough: let go now and it refreshes.
    val haptics = rememberHaptics()
    val busy by androidx.compose.runtime.rememberUpdatedState(refreshing)
    androidx.compose.runtime.LaunchedEffect(state) {
        var far = false
        androidx.compose.runtime.snapshotFlow { state.distanceFraction >= 1f }.collect { now ->
            if (now && !far && !busy) haptics.play(Haptic.Reach)
            far = now
        }
    }
    val fraction = state.distanceFraction
    if (fraction <= 0f && !refreshing) return

    val spin by rememberInfiniteTransition(label = "refreshSpin").animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(tween(1_100, easing = LinearEasing)),
        label = "refreshSpinValue"
    )
    val accent = MaterialTheme.colorScheme.primary
    val tokens = com.glasscast.app.ui.seaglass.LocalSea.current
    val pebble = remember { com.glasscast.app.ui.seaglass.GlassPainter(com.glasscast.app.ui.seaglass.GlassRecipe.Pebble, seed = 71) }

    Box(
        modifier
            .graphicsLayer {
                val f = fraction.coerceIn(0f, 1.4f)
                translationY = 72.dp.toPx() * f - 28.dp.toPx()
                val grow = if (refreshing) 1f else 0.45f + 0.55f * f.coerceAtMost(1f)
                scaleX = grow
                scaleY = grow
                alpha = if (refreshing) 1f else f.coerceIn(0f, 1f)
                rotationZ = if (refreshing) spin else f * 220f
            }
            .size(48.dp)
    ) {
        /*
         * The shadow is cast by a plain circle tucked just inside the
         * scallops' dips, not by the cookie itself. A shadow from a concave
         * outline has to be cut into triangles by the system's renderer, and
         * this one turns and grows on every frame of the pull and spins
         * through the refresh, so that work ran every frame. On an Android 17
         * pad it took the render thread seconds a frame, and the app stopped
         * answering mid-pull (two reports, both "phone library", both waiting
         * on a drag). A circle's shadow is drawn straight from its radius.
         * The cookie covers the circle, so it looks the same.
         */
        Box(
            Modifier
                .matchParentSize()
                .padding(CookieShadowInset)
                .shadow(10.dp, CircleShape)
        )
        Canvas(Modifier.size(48.dp)) {
            if (tokens != null) pebble.draw(this, size.width, size.height, tokens.fog)
            val stroke = 3.dp.toPx()
            val inset = 14.dp.toPx()
            val sweep = if (refreshing) 270f else 330f * fraction.coerceIn(0f, 1f)
            drawArc(
                color = accent,
                startAngle = -90f,
                sweepAngle = sweep,
                useCenter = false,
                topLeft = Offset(inset, inset),
                size = Size(size.width - inset * 2, size.height - inset * 2),
                style = Stroke(width = stroke, cap = StrokeCap.Round)
            )
        }
    }
}

/** How far in from the 48dp indicator's edge the pebble's least round part is. */
private val CookieShadowInset: Dp = 24.dp * (1f - (1f - CookieDepth) / (1f + CookieDepth)) + 0.5.dp
