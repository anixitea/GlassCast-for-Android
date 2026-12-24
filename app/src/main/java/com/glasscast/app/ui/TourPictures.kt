package com.glasscast.app.ui

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.wrapContentSize
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Bedtime
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Done
import androidx.compose.material.icons.filled.FastForward
import androidx.compose.material.icons.filled.MoreHoriz
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.outlined.FileOpen
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Podcasts
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.State
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.glasscast.app.R
import com.glasscast.app.ui.liquid.GlassFinish
import com.glasscast.app.ui.liquid.LiquidBackdrop
import com.glasscast.app.ui.liquid.LiquidIcons
import com.glasscast.app.ui.liquid.LocalLiquid
import com.glasscast.app.ui.liquid.clear
import com.glasscast.app.ui.liquid.coverTones
import com.glasscast.app.ui.liquid.filled
import com.glasscast.app.ui.liquid.tonePiece
import com.glasscast.app.ui.liquid.liquidBackdrop
import com.glasscast.app.ui.liquid.meltBell
import com.glasscast.app.ui.liquid.meltGlass
import com.glasscast.app.ui.liquid.quiet
import com.glasscast.app.ui.liquid.rememberPageBackdrop
import com.glasscast.app.ui.liquid.tile
import com.glasscast.app.ui.seaglass.GlassRecipe
import com.glasscast.app.ui.seaglass.LocalSea
import com.glasscast.app.ui.seaglass.rowCard
import com.glasscast.app.ui.seaglass.rowTitleStyle
import com.glasscast.app.ui.seaglass.seaGlass
import com.glasscast.app.ui.seaglass.seaPigment
import com.glasscast.app.ui.theme.LocalIsDark
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.roundToInt
import kotlin.math.sin

/*
 * The welcome tour's pictures (Onboarding.kt has its pages, TourLooks.kt the
 * three looks).
 *
 * They're the app itself, small: its rows, its menu, its player and its
 * line, made of the same pieces in whichever look is on, with six shows made
 * up for the tour in them. They were gray bars standing in for all that,
 * drawn once for every look, and showed menus the app no longer had.
 *
 * Each runs on one clock that goes round, and reads it while drawing, so a
 * picture moving is layout and paint. Only the page that's showing has one.
 */

// ------------------------------------------------------------------- time

/** 0 to 1 and round again, every [ms]. */
@Composable
internal fun rememberLoop(ms: Int): State<Float> =
    rememberInfiniteTransition(label = "tour").animateFloat(0f, 1f, infiniteRepeatable(tween(ms, easing = LinearEasing)), label = "tourLoop")

/** How far [t] is from [from] to [to], easing out of one and into the other. */
private fun part(t: Float, from: Float, to: Float): Float {
    val x = ((t - from) / (to - from)).coerceIn(0f, 1f)
    return x * x * (3f - 2f * x)
}

/** The same, going a little past and coming back. */
private fun land(t: Float, from: Float, to: Float): Float {
    val x = (t - from) / (to - from)
    if (x <= 0f) return 0f
    if (x >= 1f) return 1f
    return 1f - exp(-5.6f * x) * cos(8.2f * x) * (1f - x * x * x)
}

private fun mix(a: Float, b: Float, k: Float) = a + (b - a) * k

// ------------------------------------------------------------------ shows

/** A made-up cover: a ground, and a shape or two on it. [color] is the accent it gives. */
internal class TourCoverArt(val color: Color, val top: Color, val bottom: Color, val kind: Int)

internal val TourCovers = listOf(
    TourCoverArt(color = Color(0xFFE2574C), top = Color(0xFFFF9A6B), bottom = Color(0xFFC63A5E), kind = 0),
    TourCoverArt(color = Color(0xFF1A9BB0), top = Color(0xFF39D0D8), bottom = Color(0xFF15507F), kind = 1),
    TourCoverArt(color = Color(0xFFE39B1B), top = Color(0xFFFFD25A), bottom = Color(0xFFDA6B12), kind = 2),
    TourCoverArt(color = Color(0xFF6A5FD6), top = Color(0xFF3A2F86), bottom = Color(0xFF8A7BE8), kind = 3),
    TourCoverArt(color = Color(0xFFE0708C), top = Color(0xFFFFCBD2), bottom = Color(0xFFF394A8), kind = 4),
    TourCoverArt(color = Color(0xFF3E9B63), top = Color(0xFFA9DBA0), bottom = Color(0xFF3F9468), kind = 5)
)

/** One of the tour's shows, and the episode of it that's shown. */
internal class TourShow(val art: TourCoverArt, val name: String, val episode: String, val length: String)

@Composable
internal fun tourShows(): List<TourShow> = listOf(
    TourShow(TourCovers[0], tr("Golden Hour"), tr("Last Light on the Pier"), "38m"),
    TourShow(TourCovers[1], tr("The Tide Hour"), tr("Rings on the Water"), "47m"),
    TourShow(TourCovers[2], tr("Side Streets"), tr("The Café With No Sign"), "52m"),
    TourShow(TourCovers[3], tr("Night Shift"), tr("What the Moon Heard"), "1h 4m"),
    TourShow(TourCovers[4], tr("Slice of Life"), tr("Too Many Lemons"), "29m"),
    TourShow(TourCovers[5], tr("Paper Garden"), tr("Everything in Bloom"), "41m")
)

@Composable
internal fun TourCover(art: TourCoverArt, modifier: Modifier, corner: Dp) {
    Canvas(modifier.clip(RoundedCornerShape(corner))) {
        drawRect(Brush.verticalGradient(listOf(art.top, art.bottom)))
        val w = size.width
        val h = size.height
        when (art.kind) {
            // A sun going down over the sea.
            0 -> {
                drawCircle(Color(0xFFFFE0A3), radius = w * 0.22f, center = Offset(w * 0.5f, h * 0.56f))
                for (i in 0 until 3) {
                    val y = h * (0.70f + i * 0.08f)
                    drawLine(Color(0xFF9E2B4E).copy(alpha = 0.55f), Offset(w * 0.18f, y), Offset(w * 0.82f, y), strokeWidth = h * 0.035f)
                }
            }
            // Rings on the water.
            1 -> for (i in 1..3) {
                drawCircle(
                    Color.White.copy(alpha = 0.55f - i * 0.12f),
                    radius = w * 0.12f * i,
                    center = Offset(w * 0.5f, h * 0.55f),
                    style = Stroke(width = w * 0.035f)
                )
            }
            // Stripes and a dot.
            2 -> {
                for (i in 0 until 4) {
                    val x = w * (-0.2f + i * 0.34f)
                    drawLine(Color.White.copy(alpha = 0.22f), Offset(x, h), Offset(x + w * 0.6f, 0f), strokeWidth = w * 0.08f)
                }
                drawCircle(Color(0xFF5A2A0C).copy(alpha = 0.8f), radius = w * 0.14f, center = Offset(w * 0.66f, h * 0.36f))
            }
            // The moon over the hills.
            3 -> {
                for ((x, y, r) in listOf(Triple(0.16f, 0.18f, 0.012f), Triple(0.30f, 0.36f, 0.009f), Triple(0.40f, 0.14f, 0.010f), Triple(0.88f, 0.22f, 0.010f), Triple(0.12f, 0.46f, 0.009f))) {
                    drawCircle(Color.White.copy(alpha = 0.85f), radius = w * r, center = Offset(w * x, h * y))
                }
                drawCircle(Color(0xFFF6EED6), radius = w * 0.17f, center = Offset(w * 0.64f, h * 0.34f))
                drawCircle(Color(0xFFDDD2B2), radius = w * 0.04f, center = Offset(w * 0.59f, h * 0.30f))
                drawCircle(Color(0xFFDDD2B2), radius = w * 0.025f, center = Offset(w * 0.69f, h * 0.41f))
                hill(w, h, 0.70f, 0.50f, 0.74f, 0.92f, 0.68f, Color(0xFF4A3FA0))
                hill(w, h, 0.88f, 0.70f, 0.86f, 1.02f, 0.80f, Color(0xFF2A2269))
            }
            // Slices of lemon.
            4 -> {
                lemon(Offset(w * 0.36f, h * 0.40f), w * 0.27f, 12f)
                lemon(Offset(w * 0.76f, h * 0.73f), w * 0.19f, 30f)
                lemon(Offset(w * 0.84f, h * 0.16f), w * 0.12f, 4f)
                lemon(Offset(w * 0.20f, h * 0.88f), w * 0.13f, 22f)
            }
            // A paper flower.
            else -> {
                val c = Offset(w * 0.52f, h * 0.44f)
                drawLine(Color(0xFF276B49), Offset(c.x, c.y), Offset(w * 0.47f, h), strokeWidth = w * 0.035f)
                rotate(-38f, Offset(w * 0.48f, h * 0.88f)) { drawOval(Color(0xFF276B49), Offset(w * 0.48f, h * 0.80f), Size(w * 0.30f, h * 0.13f)) }
                rotate(30f, Offset(w * 0.48f, h * 0.96f)) { drawOval(Color(0xFF2F7C55), Offset(w * 0.19f, h * 0.88f), Size(w * 0.29f, h * 0.12f)) }
                for (i in 0 until 9) rotate(i * 40f, c) {
                    drawOval(if (i % 2 == 0) Color.White else Color(0xFFF1F7EC), Offset(c.x - w * 0.075f, c.y - h * 0.33f), Size(w * 0.15f, h * 0.27f))
                }
                drawCircle(Color(0xFFFFC43D), radius = w * 0.105f, center = c)
                drawCircle(Color(0xFFE9A21F), radius = w * 0.055f, center = c)
            }
        }
    }
}

/** A hill's line from the left edge to the right, by way of a rise and a dip, and all that's under it. */
private fun DrawScope.hill(w: Float, h: Float, a: Float, rise: Float, b: Float, dip: Float, c: Float, color: Color) {
    val path = Path()
    path.moveTo(0f, h * a)
    path.quadraticTo(w * 0.26f, h * rise, w * 0.54f, h * b)
    path.quadraticTo(w * 0.78f, h * dip, w, h * c)
    path.lineTo(w, h)
    path.lineTo(0f, h)
    path.close()
    drawPath(path, color)
}

private fun DrawScope.lemon(at: Offset, r: Float, turn: Float) {
    drawCircle(Color(0xFFFFC928), radius = r, center = at)
    drawCircle(Color(0xFFFFF7D6), radius = r * 0.88f, center = at)
    val inner = r * 0.79f
    for (i in 0 until 8) drawArc(
        Color(0xFFFFDC4A), startAngle = turn + i * 45f + 4f, sweepAngle = 37f, useCenter = true,
        topLeft = at - Offset(inner, inner), size = Size(inner * 2f, inner * 2f)
    )
    drawCircle(Color(0xFFFFF7D6), radius = r * 0.12f, center = at)
}

// ------------------------------------------------------------------ parts

/**
 * What's in it is laid out for [width] by [height] and made to fit where it
 * is, all of it together, words and corners too: smaller on a small phone, a
 * little larger where there's room.
 */
@Composable
internal fun Fit(width: Dp, height: Dp, content: @Composable BoxScope.() -> Unit) {
    BoxWithConstraints(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        val k = minOf(1.2f, maxWidth / width, maxHeight / height)
        val d = LocalDensity.current
        CompositionLocalProvider(LocalDensity provides Density(d.density * k, d.fontScale.coerceAtMost(1.1f))) {
            Box(Modifier.requiredSize(width, height), content = content)
        }
    }
}

/** An episode as Latest has it, one of a group. */
@Composable
private fun TourRow(
    show: TourShow,
    first: Boolean,
    last: Boolean,
    modifier: Modifier = Modifier,
    /** How far it has gone to played: its words and cover step back. */
    played: () -> Float = { 0f },
    badge: @Composable () -> Unit = {},
    more: @Composable () -> Unit = { TourMore() }
) {
    val glass = LocalLiquid.current != null
    // Original fills a row with its cover's color, quieter than the cover has it (rowColor).
    val wash = if (glass || LocalSea.current != null) show.art.color
    else lerp(MaterialTheme.colorScheme.surfaceContainerHigh, show.art.color, if (com.glasscast.app.ui.theme.LocalIsDark.current) 0.34f else 0.28f)
    Row(
        modifier
            .fillMaxWidth()
            .then(groupedRow(wash, playing = false, first = first, last = last) ?: Modifier.rowCard(wash))
            .padding(start = 14.dp, end = 8.dp, top = 12.dp, bottom = 9.dp),
        horizontalArrangement = Arrangement.spacedBy(13.dp)
    ) {
        TourCover(show.art, Modifier.size(56.dp).graphicsLayer { alpha = 1f - 0.45f * played() }, corner = 14.dp)
        Column(Modifier.weight(1f)) {
            Text(
                show.name.uppercase(),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.graphicsLayer { alpha = 1f - 0.45f * played() }
            )
            Spacer(Modifier.height(3.dp))
            Text(
                show.episode,
                style = rowTitleStyle(),
                color = MaterialTheme.colorScheme.onBackground,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.graphicsLayer { alpha = 1f - 0.45f * played() }
            )
            Spacer(Modifier.height(7.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                LengthPill(show.length)
                Spacer(Modifier.width(9.dp))
                badge()
                Spacer(Modifier.weight(1f))
                more()
            }
        }
    }
}

/** A row's ⋯, as MoreButton draws it. */
@Composable
private fun TourMore(modifier: Modifier = Modifier) {
    val glass = LocalLiquid.current
    Box(
        modifier
            .size(32.dp)
            .then(
                if (glass != null) Modifier.tonePiece(glass.tones.clear(), light = 0.7f)
                else if (inGroups()) Modifier.background(MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.10f), CircleShape)
                else Modifier
            ),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            if (glass != null) LiquidIcons.More else Icons.Filled.MoreHoriz,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(20.dp)
        )
    }
}

/** A finger on the glass, [down] while it's touching. Its middle is where it's put. */
@Composable
private fun TourFinger(down: () -> Float, at: Density.() -> Offset) {
    val ink = MaterialTheme.colorScheme.onSurface
    Canvas(
        Modifier
            .offset { at().let { IntOffset((it.x - 26.dp.toPx()).roundToInt(), (it.y - 26.dp.toPx()).roundToInt()) } }
            .size(52.dp)
    ) {
        val k = down()
        if (k <= 0.01f) return@Canvas
        val r = size.minDimension / 2f * (1f - 0.18f * k)
        drawCircle(ink.copy(alpha = 0.12f * k), radius = r)
        drawCircle(ink.copy(alpha = 0.26f * k), radius = r, style = Stroke(1.5.dp.toPx()))
    }
}

// ---------------------------------------------------------------- welcome

/**
 * A wall of shows going by, and the mark in front of it on a cookie of the
 * look's own material, sound going out from it over them: in Material Glass
 * it's real glass, and they bend as they pass behind it.
 */
@Composable
internal fun WelcomePicture() {
    val by by rememberLoop(46_000)
    val beat by rememberLoop(4_400)
    val behind = rememberPageBackdrop(MaterialTheme.colorScheme.background)
    val path = remember { Path() }
    fun turn() = by * 2f * PI.toFloat()
    Fit(360.dp, 380.dp) {
        Box(
            Modifier
                .fillMaxSize()
                .liquidBackdrop(behind)
                .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
                .drawWithContent {
                    drawContent()
                    // Gone into the page before it reaches an edge.
                    drawRect(
                        Brush.radialGradient(0.56f to Color.Black, 0.80f to Color.Black.copy(alpha = 0.45f), 1f to Color.Transparent, radius = size.minDimension * 0.5f),
                        blendMode = BlendMode.DstIn
                    )
                }
        ) {
            Column(
                Modifier.align(Alignment.Center).wrapContentSize(unbounded = true).graphicsLayer { rotationZ = -11f },
                verticalArrangement = Arrangement.spacedBy(12.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                for (row in 0 until 4) Row(
                    Modifier.graphicsLayer {
                        // Six along is where it started. Every other row goes the other way.
                        val along = (by + row * 0.13f) % 1f
                        translationX = ((if (row % 2 == 0) along else 1f - along) - 0.5f) * (6 * 108).dp.toPx()
                    },
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    for (i in 0 until 12) TourCover(TourCovers[(i * 5 + row * 2) % 6], Modifier.size(96.dp), corner = 22.dp)
                }
            }
        }
        Canvas(Modifier.fillMaxSize()) {
            for (i in 0 until 2) {
                val p = (beat + i / 2f) % 1f
                cookie7Path(path, size.width / 2f, size.height / 2f, (80.dp + 74.dp * p).toPx(), turn = turn())
                drawPath(path, Color.White.copy(alpha = 0.75f * (1f - p) * (1f - p) * part(p, 0f, 0.12f)), style = Stroke((3.2f - 1.8f * p).dp.toPx()))
            }
        }
        TourMark(Modifier.align(Alignment.Center).size(160.dp), behind) { turn() }
    }
}

/** GlassCast's mark on a piece of what the look is made of. */
@Composable
private fun TourMark(modifier: Modifier, behind: LiquidBackdrop?, turn: () -> Float) {
    val glass = LocalLiquid.current
    val sea = LocalSea.current
    val accent = MaterialTheme.colorScheme.primary
    val path = remember { Path() }
    Box(
        modifier.then(
            when {
                // Clearer than the app's own, being what there is to look at.
                glass != null -> Modifier.meltGlass(behind, glass.dark, blur = if (GlassFinish.liquid) 0.8.dp else 3.dp) { d ->
                    piece(0f, 0f, d.size.width / d.density, d.size.height / d.density, glass.tones.container, 0.42f, glass.tones.onContainer)
                    cookie(1f, turn())
                }
                sea != null -> Modifier.seaGlass(sea.brand, GlassRecipe.Pebble, seed = 9, dark = sea.dark)
                else -> Modifier.drawBehind {
                    cookie7Path(path, size.width / 2f, size.height / 2f + 4.dp.toPx(), size.minDimension / 2f, turn = turn())
                    drawPath(path, Color.Black.copy(alpha = 0.14f))
                    cookie7Path(path, size.width / 2f, size.height / 2f, size.minDimension / 2f, turn = turn())
                    drawPath(path, accent)
                }
            }
        ),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            painterResource(R.drawable.ic_mark),
            contentDescription = null,
            tint = glass?.tones?.onContainer ?: sea?.brand?.ink ?: MaterialTheme.colorScheme.onPrimary,
            modifier = Modifier.size(72.dp)
        )
    }
}

// ------------------------------------------------------------------ shows

/**
 * A shelf filling up, the two ways the page says: a search finds one show,
 * and then a file from the old app brings all the rest.
 */
@Composable
internal fun ShowsPicture() {
    val t by rememberLoop(7_800)
    val ink = MaterialTheme.colorScheme.onBackground
    val file by remember { derivedStateOf { t > 0.27f } }
    Fit(336.dp, 312.dp) {
        // The places they'll go.
        Canvas(Modifier.fillMaxSize()) {
            for (i in 0 until 6) drawRoundRect(
                ink.copy(alpha = 0.055f),
                topLeft = Offset((12 + 108 * (i % 3)).dp.toPx(), (96 + 108 * (i / 3)).dp.toPx()),
                size = Size(96.dp.toPx(), 96.dp.toPx()),
                cornerRadius = CornerRadius(22.dp.toPx())
            )
        }
        TourCovers.forEachIndexed { i, art ->
            val from = if (i == 0) 0.09f else 0.33f + (i - 1) * 0.028f
            TourCover(
                art,
                Modifier
                    .size(96.dp)
                    .graphicsLayer {
                        val k = land(t, from, from + 0.115f)
                        val straight = part(t, from, from + 0.085f)
                        val gone = part(t, 0.925f, 0.965f)
                        val x = (12 + 108 * (i % 3)).dp.toPx()
                        val y = (96 + 108 * (i / 3)).dp.toPx()
                        translationX = mix(120.dp.toPx(), x, k)
                        // Up out of it a little, then down.
                        translationY = mix((-16).dp.toPx(), y, k) - sin(straight * PI.toFloat()) * 26.dp.toPx()
                        rotationZ = (1f - k) * (if (i % 2 == 0) -34f else 30f)
                        val s = mix(0.18f, 1f, k) * (1f - 0.12f * gone)
                        scaleX = s
                        scaleY = s
                        alpha = if (t < from) 0f else (straight * 5f).coerceAtMost(1f) * (1f - gone)
                    },
                corner = 22.dp
            )
        }
        // Where they come from: the search, then the file.
        Box(
            Modifier
                .align(Alignment.TopCenter)
                .size(64.dp)
                .graphicsLayer {
                    fun kick(at: Float) = part(t, at, at + 0.02f) - part(t, at + 0.02f, at + 0.07f)
                    val s = 1f + 0.16f * kick(0.075f) + 0.12f * (0..4).maxOf { kick(0.315f + it * 0.028f) } - 0.30f * (part(t, 0.24f, 0.27f) - part(t, 0.27f, 0.31f))
                    scaleX = s
                    scaleY = s
                }
                .buttonGlass(MaterialTheme.colorScheme.primary, CircleShape, ButtonGlass.Filled),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                if (file) Icons.Outlined.FileOpen else Icons.Outlined.Search,
                contentDescription = null,
                tint = buttonInk(MaterialTheme.colorScheme.onPrimary, ButtonGlass.Filled),
                modifier = Modifier.size(30.dp)
            )
        }
    }
}

// ------------------------------------------------------------------ swipe

/** Three episodes, the middle one swiped left to download it, and then right, and it's played: a real row, pulled by the clock. */
@Composable
internal fun SwipePicture() {
    val t by rememberLoop(8_000)
    val shows = tourShows()
    val accent = LocalLiquid.current?.tones?.primary ?: MaterialTheme.colorScheme.primary
    val here by remember { derivedStateOf { t in 0.25f..0.965f } }
    val pull = remember { RowPull() }
    val scope = rememberCoroutineScope()
    val density = LocalDensity.current.density
    val keep = SwipeAction(LiquidIcons.Downloads, tr("Download"), accent) { }
    val mark = SwipeAction(Icons.Filled.Done, tr("Mark as played"), accent) { }
    LaunchedEffect(pull, keep.color) {
        var last = 0f
        var held = false
        snapshotFlow { t }.collect { now ->
            // How far the finger is, in pulls that count: a little past one, held there, and let go.
            val want = 1.14f * (if (now in 0.07f..0.245f) -part(now, 0.07f, 0.19f) else if (now in 0.53f..0.705f) part(now, 0.53f, 0.65f) else 0f)
            if (want != 0f) {
                if (!held) {
                    held = true
                    last = 0f
                    pull.grab()
                }
                val at = want * pull.reach(density)
                pull.drag(at - last, scope, density, right = true, left = true, haptics = null)
                last = at
            } else if (held) {
                held = false
                pull.done = if (now < 0.5f) keep else mark
                pull.release(scope)
            }
        }
    }
    fun touch() = maxOf(
        part(t, 0.035f, 0.06f) * (1f - part(t, 0.225f, 0.25f)),
        part(t, 0.49f, 0.515f) * (1f - part(t, 0.685f, 0.71f))
    )
    Fit(344.dp, 324.dp) {
        Column(
            Modifier.fillMaxWidth().align(Alignment.Center),
            verticalArrangement = Arrangement.spacedBy(rowGap() * 2)
        ) {
            TourRow(shows[3], first = true, last = false)
            Box {
                MeltSwipe(right = mark, left = keep, enabled = false, pull = pull) {
                    TourRow(
                        shows[1],
                        first = false,
                        last = false,
                        played = { part(t, 0.72f, 0.78f) - part(t, 0.955f, 0.995f) },
                        badge = { if (here) ComingDown(accent) { part(t, 0.25f, 0.46f) } }
                    )
                }
                TourFinger(::touch) { Offset(172.dp.toPx() + (if (t < 0.45f) 66.dp else (-66).dp).toPx() + pull.at, 50.dp.toPx()) }
            }
            TourRow(shows[2], first = false, last = true)
        }
    }
}

/** A download on its way: a ring that fills, and then the mark that it's on the phone. */
@Composable
private fun ComingDown(accent: Color, far: () -> Float) {
    val done by remember { derivedStateOf { far() >= 1f } }
    if (done) {
        Icon(LiquidIcons.Downloads, contentDescription = null, tint = accent, modifier = Modifier.size(17.dp))
    } else {
        Canvas(Modifier.size(15.dp)) {
            val line = Stroke(2.dp.toPx(), cap = StrokeCap.Round)
            val inset = line.width / 2f
            val box = Size(size.width - line.width, size.height - line.width)
            drawArc(accent.copy(alpha = 0.2f), 0f, 360f, false, Offset(inset, inset), box, style = line)
            drawArc(accent, -90f, 360f * maxOf(0.04f, far()), false, Offset(inset, inset), box, style = line)
        }
    }
}

// ------------------------------------------------------------------- menu

/** What an episode's ⋯ opens, as the look on opens it. */
@Composable
internal fun MenuPicture() {
    if (LocalLiquid.current != null) PillsPicture() else TrayPicture()
}

/** Material Glass: the ⋯ turns to an ×, and the choices drop out of it as glass. */
@Composable
private fun PillsPicture() {
    val glass = LocalLiquid.current ?: return
    val tones = glass.tones
    // The choices are the bars' own glass, the other way round from the page.
    val over = remember(glass) { glass.tones(!glass.dark) }
    val t by rememberLoop(6_400)
    val shows = tourShows()
    val behind = rememberPageBackdrop(MaterialTheme.colorScheme.background)
    var box by remember { mutableStateOf(Offset.Zero) }
    var dots by remember { mutableStateOf(Offset.Zero) }
    val lines = listOf(
        listOf(PlayNextIcon to tr("Play next"), PlayLaterIcon to tr("Play later")),
        listOf(Icons.Outlined.Info to tr("Notes"), Icons.Outlined.Podcasts to tr("Go to show"))
    )
    fun out(line: Int) = land(t, 0.15f + line * 0.02f, 0.27f + line * 0.02f)
    fun left() = 1f - part(t, 0.63f, 0.66f)
    fun shut() = land(t, 0.15f, 0.25f) * (1f - part(t, 0.63f, 0.69f))
    fun press() = part(t, 0.52f, 0.55f) * (1f - part(t, 0.585f, 0.615f))
    fun touch() = maxOf(
        part(t, 0.09f, 0.12f) * (1f - part(t, 0.15f, 0.18f)),
        part(t, 0.50f, 0.53f) * (1f - part(t, 0.585f, 0.61f))
    )
    val wide = 138f
    val tall = 46f
    Fit(344.dp, 300.dp) {
        Box(Modifier.fillMaxSize().onGloballyPositioned { box = it.positionInRoot() }) {
            Column(
                Modifier.fillMaxWidth().align(Alignment.Center).liquidBackdrop(behind),
                verticalArrangement = Arrangement.spacedBy(3.dp)
            ) {
                TourRow(shows[4], first = true, last = false) {
                    TourMore(Modifier.onGloballyPositioned { dots = it.positionInRoot() + Offset(it.size.width / 2f, it.size.height / 2f) })
                }
                TourRow(shows[5], first = false, last = false)
                TourRow(shows[0], first = false, last = true)
            }
            /** A choice's place, in dp: right edges together with the ⋯'s, a line under the last. */
            fun place(line: Int, i: Int, density: Float): Offset {
                val x = (dots.x - box.x) / density + 17f - (wide * 2f + 4f) + i * (wide + 4f)
                val y = (dots.y - box.y) / density + 27f + line * (tall + 5f)
                return Offset(x, y)
            }
            Box(
                Modifier
                    .fillMaxSize()
                    .graphicsLayer { alpha = left() }
                    .meltGlass(behind, glass.dark, blur = GlassFinish.menuBlur) { d ->
                        calm = 1f
                        melt = 11f * maxOf(meltBell(out(0)), meltBell(out(1)))
                        val cx = (dots.x - box.x) / d.density
                        val cy = (dots.y - box.y) / d.density
                        for (line in 0..1) {
                            val p = out(line)
                            if (p < 0.03f) continue
                            // Out of the button, and out of the line before.
                            val fromY = if (line == 0) cy else place(0, 1, d.density).y + tall / 2f
                            val q = part(p, 0.22f, 1f).let { if (p > 1f) p else it }
                            for (i in 0..1) {
                                val to = place(line, i, d.density)
                                val w = mix(tall, wide, q)
                                val h = mix(34f, tall, p.coerceAtMost(1f))
                                val x = mix(cx + 17f - w, to.x + wide - w, q)
                                val y = mix(fromY, to.y + tall / 2f, p) - h / 2f
                                val k = if (line == 0 && i == 0) press() else 0f
                                val r = mix(h / 2f, 15f, k)
                                piece(
                                    x - 3f * k, y - 2f * k, w + 6f * k, h + 4f * k, over.container, GlassFinish.Color, over.onContainer,
                                    topStart = if (i == 0) r else 9f, bottomStart = if (i == 0) r else 9f,
                                    topEnd = if (i == 1) r else mix(9f, 15f, k), bottomEnd = if (i == 1) r else mix(9f, 15f, k)
                                )
                            }
                        }
                    }
            )
            lines.forEachIndexed { line, two ->
                two.forEachIndexed { i, (icon, label) ->
                    Row(
                        Modifier
                            .size(wide.dp, tall.dp)
                            .graphicsLayer {
                                val to = place(line, i, density)
                                translationX = to.x * density
                                translationY = to.y * density
                                alpha = part(out(line), 0.62f, 0.96f) * left()
                            }
                            .padding(start = 14.dp, end = 10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(icon, contentDescription = null, tint = over.onContainer, modifier = Modifier.size(20.dp))
                        Spacer(Modifier.width(8.dp))
                        Text(label, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold, color = over.onContainer, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
            }
            // The ⋯, turned to an ×.
            Box(
                Modifier
                    .size(36.dp)
                    .graphicsLayer {
                        translationX = dots.x - box.x - size.width / 2f
                        translationY = dots.y - box.y - size.height / 2f
                        val k = shut()
                        alpha = part(k, 0f, 0.35f)
                        scaleX = 0.86f + 0.14f * k
                        scaleY = 0.86f + 0.14f * k
                    }
                    .tonePiece(tones.filled()),
                contentAlignment = Alignment.Center
            ) {
                Icon(Icons.Filled.Close, contentDescription = null, tint = tones.onPrimary, modifier = Modifier.size(19.dp).graphicsLayer { rotationZ = -135f * (1f - shut()) })
            }
            TourFinger(::touch) {
                if (t < 0.3f) dots - box
                else place(0, 0, density).let { Offset((it.x + wide / 2f) * density, (it.y + tall / 2f) * density) }
            }
        }
    }
}

/** The other looks: a tray that grows out of the ⋯, and folds back into it. */
@Composable
private fun TrayPicture() {
    val t by rememberLoop(6_400)
    val shows = tourShows()
    val scheme = MaterialTheme.colorScheme
    val tray = lerp(scheme.background, lerp(scheme.onBackground, scheme.primary, 0.4f), if (LocalIsDark.current) 0.18f else 0.12f)
    val tile = lerp(tray, scheme.onBackground, 0.075f)
    var box by remember { mutableStateOf(Offset.Zero) }
    var dots by remember { mutableStateOf(Offset.Zero) }
    val outline = remember { Path() }
    fun grow() = if (t < 0.5f) land(t, 0.15f, 0.28f) else 1f - part(t, 0.63f, 0.70f)
    fun touch() = maxOf(
        part(t, 0.09f, 0.12f) * (1f - part(t, 0.15f, 0.18f)),
        part(t, 0.50f, 0.53f) * (1f - part(t, 0.585f, 0.61f))
    )
    Fit(344.dp, 324.dp) {
        Box(Modifier.fillMaxSize().onGloballyPositioned { box = it.positionInRoot() }) {
            Column(Modifier.fillMaxWidth().align(Alignment.Center), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                TourRow(shows[4], first = true, last = false) {
                    TourMore(Modifier.onGloballyPositioned { dots = it.positionInRoot() + Offset(it.size.width / 2f, it.size.height / 2f) })
                }
                TourRow(shows[5], first = false, last = false)
                TourRow(shows[0], first = false, last = true)
            }
            Box(
                Modifier
                    .fillMaxWidth()
                    .height(176.dp)
                    .graphicsLayer {
                        translationY = dots.y - box.y + 24.dp.toPx()
                        alpha = if (t < 0.001f) 0.999f else 1f
                    }
                    .drawWithContent {
                        val k = grow()
                        if (k <= 0.004f) return@drawWithContent
                        val cx = dots.x - box.x
                        val cy = -24.dp.toPx()
                        val r0 = 16.dp.toPx()
                        val at = RoundRect(
                            mix(cx - r0, 0f, k), mix(cy - r0, 0f, k), mix(cx + r0, size.width, k), mix(cy + r0, size.height, k),
                            CornerRadius(mix(r0, 28.dp.toPx(), k.coerceAtMost(1f)))
                        )
                        outline.reset()
                        outline.addRoundRect(at)
                        for (i in 1..4) drawRoundRect(
                            Color.Black.copy(alpha = 0.045f), Offset(at.left - i * 1.5f, at.top + i * 2f), Size(at.width + i * 3f, at.height + i * 2.5f),
                            CornerRadius(at.topLeftCornerRadius.x + i)
                        )
                        drawPath(outline, tray)
                        clipPath(outline) { this@drawWithContent.drawContent() }
                    }
                    .padding(12.dp)
                    .graphicsLayer { alpha = part(grow(), 0.72f, 0.97f) },
                contentAlignment = Alignment.TopStart
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        TrayChoice(PlayNextIcon, tr("Play next"), tile, Modifier.weight(1f), round = true, middle = true)
                        TrayChoice(PlayLaterIcon, tr("Play later"), tile, Modifier.weight(1f), round = true, middle = true)
                    }
                    TrayChoice(Icons.Outlined.Podcasts, tr("Go to show"), tile, Modifier.fillMaxWidth())
                    TrayChoice(Icons.Outlined.Info, tr("Notes"), tile, Modifier.fillMaxWidth())
                }
            }
            TourFinger(::touch) {
                if (t < 0.3f) dots - box else Offset(90.dp.toPx(), dots.y - box.y + 60.dp.toPx())
            }
        }
    }
}

@Composable
private fun TrayChoice(icon: ImageVector, label: String, fill: Color, modifier: Modifier, round: Boolean = false, middle: Boolean = false) {
    val scheme = MaterialTheme.colorScheme
    Row(
        modifier
            .height(if (round) 48.dp else 44.dp)
            .clip(if (round) CircleShape else RoundedCornerShape(16.dp))
            .background(fill)
            .padding(horizontal = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = if (middle) Arrangement.Center else Arrangement.Start
    ) {
        Icon(icon, contentDescription = null, tint = scheme.primary, modifier = Modifier.size(21.dp))
        Spacer(Modifier.width(10.dp))
        Text(label, style = MaterialTheme.typography.titleSmall, color = scheme.onSurface, maxLines = 1)
    }
}

// ----------------------------------------------------------------- player

/** What the player's drawn in here: the look's own colors for the cover that's playing. */
private class TourPlayerInk(val page: Color, val ink: Color, val accent: Color, val panel: Color, val panelInk: Color, val open: Color, val openInk: Color, val tile: Color)

/** The player, and the panel under it pulled up and put back. */
@Composable
internal fun PlayerPicture() {
    val t by rememberLoop(7_600)
    val shows = tourShows()
    val show = shows[0]
    val dark = LocalIsDark.current
    val glass = LocalLiquid.current != null
    val sea = LocalSea.current
    val tones = remember(dark) { coverTones(show.art.color, show.art.bottom, dark, player = true) }
    val other = remember(dark) { coverTones(show.art.color, show.art.bottom, !dark, player = true) }
    val ink = remember(dark, glass, sea) {
        when {
            glass -> TourPlayerInk(tones.surface, tones.onSurface, tones.primary, other.container, other.onContainer, tones.container, tones.onContainer, tones.tile())
            sea != null -> seaPigment(show.art.color, sea.dark).let { TourPlayerInk(lerp(sea.ground, it.body, 0.30f), sea.ink, it.ink, sea.card, sea.ink, sea.card, sea.ink, sea.ink.copy(alpha = 0.06f)) }
            else -> chromeColorsFor(show.art.color).let { TourPlayerInk(it.surface, Color.White, it.button, it.bar, Color.White, it.bar, Color.White, Color.White.copy(alpha = 0.08f)) }
        }
    }
    val behind = rememberPageBackdrop(ink.page)
    fun up() = part(t, 0.20f, 0.35f) - part(t, 0.74f, 0.88f)
    fun touch() = maxOf(
        part(t, 0.15f, 0.18f) * (1f - part(t, 0.36f, 0.39f)),
        part(t, 0.69f, 0.72f) * (1f - part(t, 0.88f, 0.91f))
    )
    val shape = RoundedCornerShape(38.dp)
    Fit(252.dp, 420.dp) {
        Box(Modifier.fillMaxSize().clip(shape).background(ink.page).border(1.dp, MaterialTheme.colorScheme.onBackground.copy(alpha = 0.10f), shape)) {
            Box(Modifier.fillMaxSize().liquidBackdrop(behind)) {
                TourCover(
                    show.art,
                    Modifier
                        .fillMaxWidth()
                        .height(252.dp)
                        .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
                        .drawWithContent {
                            drawContent()
                            drawRect(Brush.verticalGradient(0.52f to Color.Black, 0.80f to Color.Black.copy(alpha = 0.3f), 0.96f to Color.Transparent), blendMode = BlendMode.DstIn)
                        },
                    corner = 0.dp
                )
                Column(Modifier.fillMaxWidth().padding(horizontal = 18.dp).offset(y = 214.dp)) {
                    Text(show.name, style = MaterialTheme.typography.labelLarge, color = ink.accent, maxLines = 1)
                    Text(show.episode, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = ink.ink, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Spacer(Modifier.height(8.dp))
                    WavySlider(
                        progress = 0.34f, playing = true, color = ink.accent, enabled = false, height = 20.dp,
                        amplitude = 2.6.dp, wavelength = 24.dp, strokeWidth = 3.4.dp, showThumb = false, frameRate = 30
                    )
                    Spacer(Modifier.height(10.dp))
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
                        PlayerPiece(skipBackIcon(30), 38.dp, 38.dp, tones.quiet(), tones.onContainer, ink, glass, tones.dark)
                        Spacer(Modifier.width(10.dp))
                        PlayerPiece(Icons.Filled.Pause, 62.dp, 46.dp, tones.filled(), tones.onPrimary, ink, glass, tones.dark, filled = true)
                        Spacer(Modifier.width(10.dp))
                        PlayerPiece(skipForwardIcon(30), 38.dp, 38.dp, tones.quiet(), tones.onContainer, ink, glass, tones.dark)
                    }
                }
            }
            // The panel: a bar of its own at rest, a sheet from side to side once it's up.
            val top = 356f
            val high = 78f
            Box(
                Modifier
                    .fillMaxSize()
                    .then(
                        if (glass) Modifier.meltGlass(behind, tones.dark, blur = GlassFinish.menuBlur, shadow = false) { d ->
                            val e = up()
                            val w = d.size.width / d.density
                            piece(
                                mix(10f, -2f, e), mix(top, high, e), mix(w - 20f, w + 4f, e), mix(54f, 380f, e),
                                lerp(ink.panel, ink.open, part(e, 0.06f, 0.62f)), GlassFinish.Color + 0.08f, ink.panelInk,
                                inkTo = ink.openInk, turned = part(e, 0.06f, 0.62f), corner = mix(27f, 30f, e)
                            )
                        } else Modifier.drawBehind {
                            val e = up()
                            val left = mix(10f, 0f, e).dp.toPx()
                            drawRoundRect(
                                ink.panel, Offset(left, mix(top, high, e).dp.toPx()), Size(size.width - left * 2f, mix(54f, 400f, e).dp.toPx()),
                                CornerRadius(mix(27f, 30f, e).dp.toPx())
                            )
                        }
                    )
            )
            val glyphs = listOf<@Composable (Color) -> Unit>(
                { Icon(OwnGlyphs.UpNext, null, Modifier.size(18.dp), tint = it) },
                { TranscriptGlyph(tint = it, size = 19.dp, contentDescription = null) },
                { Icon(Icons.Filled.Bookmark, null, Modifier.size(19.dp), tint = it) },
                { Icon(OwnGlyphs.Pulse, null, Modifier.size(17.5.dp), tint = it) },
                { Icon(Icons.Filled.Bedtime, null, Modifier.size(18.dp), tint = it) }
            )
            val pale by remember { derivedStateOf { up() > 0.34f } }
            glyphs.forEachIndexed { i, draw ->
                Box(
                    Modifier
                        .size(30.dp)
                        .graphicsLayer {
                            val e = up()
                            // Spread along the bar, then gathered at the right of the sheet.
                            translationX = mix(10f + 232f * (i + 0.5f) / 5f, 118f + i * 26f, e).dp.toPx() - 15.dp.toPx()
                            translationY = mix(top + 27f, high + 28f, e).dp.toPx() - 15.dp.toPx()
                        },
                    contentAlignment = Alignment.Center
                ) { draw(if (pale) ink.openInk else ink.panelInk) }
            }
            Text(
                tr("Up Next"),
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold,
                color = ink.openInk,
                maxLines = 1,
                modifier = Modifier
                    .width(90.dp)
                    .graphicsLayer {
                        translationX = 18.dp.toPx()
                        translationY = mix(top + 16f, high + 18f, up()).dp.toPx()
                        alpha = part(up(), 0.66f, 0.96f)
                    }
            )
            shows.drop(1).take(4).forEachIndexed { i, next ->
                Row(
                    Modifier
                        .padding(horizontal = 10.dp)
                        .fillMaxWidth()
                        .graphicsLayer {
                            val e = up()
                            translationY = (mix(top, high, e) + 60f + i * 57f + 24f * (1f - part(e, 0.45f + i * 0.07f, 0.92f + i * 0.02f))).dp.toPx()
                            alpha = part(e, 0.45f + i * 0.07f, 0.9f + i * 0.02f)
                        }
                        .clip(RoundedCornerShape(topStart = if (i == 0) 20.dp else 6.dp, topEnd = if (i == 0) 20.dp else 6.dp, bottomStart = 6.dp, bottomEnd = 6.dp))
                        .background(ink.tile)
                        .padding(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    TourCover(next.art, Modifier.size(38.dp), corner = 10.dp)
                    Spacer(Modifier.width(10.dp))
                    Column {
                        Text(next.episode, style = MaterialTheme.typography.labelLarge, color = ink.openInk, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(next.name, style = MaterialTheme.typography.bodySmall.copy(fontSize = 11.sp), color = ink.openInk.copy(alpha = 0.72f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
            }
            TourFinger(::touch) { Offset(126.dp.toPx(), mix(top + 27f, high + 20f, up()).dp.toPx()) }
        }
    }
}

@Composable
private fun PlayerPiece(icon: ImageVector, w: Dp, h: Dp, fill: Color, on: Color, ink: TourPlayerInk, glass: Boolean, dark: Boolean, filled: Boolean = false) {
    Box(
        Modifier
            .size(w, h)
            .then(
                when {
                    glass -> Modifier.tonePiece(fill, 18.dp)
                    filled -> Modifier.clip(CircleShape).background(ink.accent)
                    else -> Modifier
                }
            ),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            icon,
            contentDescription = null,
            tint = if (glass) on else if (filled) (if (ink.accent.luminance() > 0.4f) Color(0xFF16141A) else Color.White) else ink.ink,
            modifier = Modifier.size(if (filled) 26.dp else 22.dp)
        )
    }
}

// --------------------------------------------------------------- skip ads

/** An episode playing up to an ad break and over it. */
@Composable
internal fun SkipAdsPicture() {
    val t by rememberLoop(6_200)
    val shows = tourShows()
    val show = shows[5]
    val scheme = MaterialTheme.colorScheme
    val glass = LocalLiquid.current
    val sea = LocalSea.current
    val behind = rememberPageBackdrop(scheme.background)
    fun head() = when {
        t < 0.40f -> mix(0.10f, 0.36f, t / 0.40f)
        t < 0.455f -> mix(0.36f, 0.60f, part(t, 0.40f, 0.455f))
        else -> mix(0.60f, 0.90f, (t - 0.455f) / 0.545f)
    }
    fun pill() = land(t, 0.43f, 0.53f) * (1f - part(t, 0.80f, 0.85f))
    Fit(332.dp, 236.dp) {
        Column(
            Modifier
                .fillMaxWidth()
                .align(Alignment.BottomCenter)
                .liquidBackdrop(behind)
                .clip(RoundedCornerShape(28.dp))
                .background(glass?.card ?: scheme.surfaceContainerHigh)
                .then(if (sea != null) Modifier.border(0.75.dp, sea.hairline, RoundedCornerShape(28.dp)) else Modifier)
                .padding(16.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                TourCover(show.art, Modifier.size(58.dp), corner = 15.dp)
                Spacer(Modifier.width(14.dp))
                Column(Modifier.weight(1f)) {
                    Text(show.episode, style = rowTitleStyle(), color = scheme.onSurface, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(show.name, style = MaterialTheme.typography.bodySmall, color = scheme.onSurfaceVariant, maxLines = 1)
                }
                Spacer(Modifier.width(10.dp))
                Box(Modifier.size(46.dp).buttonGlass(scheme.primary, CircleShape, ButtonGlass.Filled), contentAlignment = Alignment.Center) {
                    Icon(Icons.Filled.Pause, contentDescription = null, tint = buttonInk(scheme.onPrimary, ButtonGlass.Filled), modifier = Modifier.size(24.dp))
                }
            }
            Spacer(Modifier.height(14.dp))
            WavySlider(
                progress = head(), playing = true, color = scheme.primary, enabled = false, height = 28.dp,
                amplitude = 3.6.dp, wavelength = 28.dp, strokeWidth = 4.2.dp,
                marks = listOf(0.36f..0.60f), markColor = Color(0xFFFFB020)
            )
            Row {
                val at = (head() * 41 * 60).roundToInt()
                val left = 41 * 60 - at
                Text("%d:%02d".format(at / 60, at % 60), style = MaterialTheme.typography.bodySmall, color = scheme.onSurfaceVariant)
                Spacer(Modifier.weight(1f))
                Text("-%d:%02d".format(left / 60, left % 60), style = MaterialTheme.typography.bodySmall, color = scheme.onSurfaceVariant)
            }
        }
        // What the app says when it does.
        val on = sea?.ink ?: glass?.tones?.onContainer ?: Color.White
        Row(
            Modifier
                .align(Alignment.TopCenter)
                .graphicsLayer {
                    val k = pill()
                    alpha = part(k, 0f, 0.5f)
                    translationY = -34.dp.toPx() * (1f - k)
                    scaleX = 0.86f + 0.14f * k
                    scaleY = 0.86f + 0.14f * k
                }
                .then(
                    when {
                        glass != null -> Modifier.tonePiece(glass.tones.quiet())
                        sea != null -> Modifier.seaGlass(sea.fog, GlassRecipe.Quiet, seed = 61, dark = sea.dark)
                        else -> Modifier.clip(CircleShape).background(Color(0xF02A292F))
                    }
                )
                .padding(start = 7.dp, end = 18.dp, top = 7.dp, bottom = 7.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            TourCover(show.art, Modifier.size(34.dp), corner = 17.dp)
            Spacer(Modifier.width(11.dp))
            Icon(Icons.Filled.FastForward, contentDescription = null, tint = on.copy(alpha = 0.8f), modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(7.dp))
            Text(tr("Ad skipped"), style = MaterialTheme.typography.titleSmall, color = on)
        }
    }
}

// ------------------------------------------------------------- transcript

/**
 * A few lines of a transcript reading along: the line being said lights word
 * by word, then the lines move up and the next one starts, as in the player.
 */
@Composable
internal fun TranscriptPicture() {
    val scheme = MaterialTheme.colorScheme
    val ink = scheme.onSurface
    val lines = listOf(
        tr("Welcome back to the show."),
        tr("Today we're talking about"),
        tr("the best podcast app on Android."),
        tr("Let's get into it.")
    )
    // Each line takes 2.4 s: 1.9 s lighting up, 0.5 s moving on.
    val loop by rememberLoop(2400 * lines.size)
    val run = loop * lines.size
    val index = run.toInt().coerceIn(0, lines.size - 1)
    val within = run - index
    val lit = (within / 0.79f).coerceIn(0f, 1f)
    val glide = part(within, 0.79f, 1f)
    val rowHeight = 40.dp
    val sea = LocalSea.current
    val style = MaterialTheme.typography.headlineSmall.copy(fontWeight = if (sea != null) FontWeight.Normal else FontWeight.Bold, fontSize = 17.5.sp, lineHeight = 24.sp)
    Fit(332.dp, 230.dp) {
        Box(
            Modifier
                .fillMaxSize()
                .clip(RoundedCornerShape(30.dp))
                .background(LocalLiquid.current?.card ?: scheme.surfaceContainerHigh)
                .then(if (sea != null) Modifier.border(0.75.dp, sea.hairline, RoundedCornerShape(30.dp)) else Modifier)
        ) {
            Column(
                Modifier
                    .fillMaxSize()
                    .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
                    .drawWithContent {
                        drawContent()
                        drawRect(
                            Brush.verticalGradient(0f to Color.Transparent, 0.24f to Color.Black, 0.76f to Color.Black, 1f to Color.Transparent),
                            blendMode = BlendMode.DstIn
                        )
                    }
                    .padding(horizontal = 24.dp)
                    .graphicsLayer { translationY = (rowHeight * 2f - rowHeight * (index + glide)).toPx() }
            ) {
                // The lines twice over, so the loop comes round without a jump.
                (lines + lines).forEachIndexed { i, line ->
                    val said = i < index
                    Box(Modifier.height(rowHeight), contentAlignment = Alignment.CenterStart) {
                        Text(line, style = style, color = ink.copy(alpha = if (said) 0.28f else 0.36f), maxLines = 1, softWrap = false)
                        if (i == index) {
                            Text(
                                line,
                                style = style,
                                color = ink,
                                maxLines = 1,
                                softWrap = false,
                                modifier = Modifier.drawWithContent {
                                    clipRect(right = size.width * lit) { this@drawWithContent.drawContent() }
                                }
                            )
                        }
                    }
                }
            }
            // The transcript mark, small, in the accent.
            Box(Modifier.align(Alignment.TopEnd).padding(18.dp)) {
                TranscriptGlyph(tint = scheme.primary, size = 22.dp, contentDescription = null)
            }
        }
    }
}

// ------------------------------------------------------------- everywhere

/**
 * An episode on the phone, paused, and going on from the same place on the
 * TV: what signing in is for. Its cover is lifted off the one and lands on
 * the other. Then back again, and on to the next one.
 */
@Composable
internal fun EverywherePicture() {
    val t by rememberLoop(11_000)
    val show = tourShows()[1]
    val scheme = MaterialTheme.colorScheme
    val screen = remember { chromeColorsFor(show.art.color) }
    val light = remember { Brush.linearGradient(listOf(screen.surface, screen.bar)) }
    // How far over it is: on the phone at 0, on the TV at 1.
    fun over() = part(t, 0.32f, 0.42f) - part(t, 0.78f, 0.88f)
    fun landed() = land(t, 0.32f, 0.47f) - land(t, 0.78f, 0.93f)
    // Off the one and not yet on the other.
    fun up() = sin(over() * PI.toFloat())
    val phonePlays by remember { derivedStateOf { t < 0.30f || t > 0.89f } }
    val tvPlays by remember { derivedStateOf { t in 0.43f..0.76f } }
    // The phone's end of it goes past the end of the loop, and past the end of the episode.
    val phoneAt = ((if (t < 0.5f) mix(0.79f, 1.38f, t / 0.30f) else mix(0.65f, 0.79f, (t - 0.89f) / 0.11f)).coerceIn(0.65f, 1.38f)).let { p ->
        if (p < 1f) p else if (p < 1.04f) mix(1f, 0.04f, part(p, 1f, 1.04f)) else p - 1f
    }
    val tvAt = mix(0.38f, 0.65f, ((t - 0.43f) / 0.33f).coerceIn(0f, 1f))
    Fit(344.dp, 292.dp) {
        // The TV, and what it stands on.
        Box(Modifier.offset(x = 86.dp, y = 14.dp)) {
            Box(
                Modifier
                    .size(256.dp, 156.dp)
                    .clip(RoundedCornerShape(18.dp))
                    .background(Color(0xFF17161B))
                    .border(1.dp, Color.White.copy(alpha = 0.16f), RoundedCornerShape(18.dp))
                    .padding(5.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .drawBehind { drawRect(light, alpha = 0.34f + 0.66f * over()) }
            ) {
                // Asleep, there's nothing on it.
                Row(
                    Modifier.fillMaxSize().padding(start = 38.dp, end = 12.dp).graphicsLayer { alpha = part(over(), 0.55f, 1f) },
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Spacer(Modifier.size(62.dp))
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Text(show.name, style = MaterialTheme.typography.labelMedium, color = Color.White.copy(alpha = 0.7f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(show.episode, style = MaterialTheme.typography.labelMedium.copy(fontSize = 12.5.sp, letterSpacing = 0.sp), fontWeight = FontWeight.Bold, color = Color.White, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Spacer(Modifier.height(8.dp))
                        WavySlider(
                            progress = tvAt, playing = tvPlays, color = screen.button, enabled = false, height = 12.dp,
                            amplitude = 2.2.dp, wavelength = 20.dp, strokeWidth = 3.dp, showThumb = false, frameRate = 30
                        )
                    }
                }
            }
            Box(Modifier.offset(x = 78.dp, y = 162.dp).size(100.dp, 6.dp).clip(CircleShape).background(scheme.onBackground.copy(alpha = 0.22f)))
        }
        // The phone, in front.
        Box(
            Modifier
                .offset(x = 6.dp, y = 62.dp)
                .size(112.dp, 224.dp)
                .drawBehind {
                    for (i in 1..4) drawRoundRect(
                        Color.Black.copy(alpha = 0.05f), Offset(-i * 1.5.dp.toPx(), i * 1.5.dp.toPx()), Size(size.width + i * 3.dp.toPx(), size.height + i * 1.dp.toPx()),
                        CornerRadius(27.dp.toPx())
                    )
                }
                .clip(RoundedCornerShape(26.dp))
                .background(Color(0xFF17161B))
                .border(1.dp, Color.White.copy(alpha = 0.18f), RoundedCornerShape(26.dp))
                .padding(5.dp)
                .clip(RoundedCornerShape(21.dp))
                .background(Brush.verticalGradient(listOf(screen.surface, screen.bar)))
        ) {
            Column(
                Modifier.fillMaxSize().padding(11.dp).graphicsLayer { alpha = 1f - 0.5f * over() },
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Spacer(Modifier.height(10.dp))
                Box(Modifier.size(80.dp).clip(RoundedCornerShape(14.dp)).background(Color.White.copy(alpha = 0.10f)))
                Spacer(Modifier.height(12.dp))
                Text(show.name, style = MaterialTheme.typography.labelMedium.copy(fontSize = 11.5.sp, letterSpacing = 0.sp), color = Color.White, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.fillMaxWidth())
                Spacer(Modifier.height(6.dp))
                WavySlider(
                    progress = phoneAt, playing = phonePlays, color = screen.button, enabled = false, height = 12.dp,
                    amplitude = 2.dp, wavelength = 17.dp, strokeWidth = 2.6.dp, showThumb = false, frameRate = 30
                )
                Spacer(Modifier.height(10.dp))
                Box(Modifier.size(36.dp).clip(CircleShape).background(screen.button), contentAlignment = Alignment.Center) {
                    Icon(if (phonePlays) Icons.Filled.Pause else Icons.Filled.PlayArrow, contentDescription = null, tint = screen.surface, modifier = Modifier.size(20.dp))
                }
            }
        }
        // The cover, wherever it is: in its place on the phone, in its place on the TV, or in the air between them.
        TourCover(
            show.art,
            Modifier
                .offset(x = 22.dp, y = 88.dp)
                .size(80.dp)
                .graphicsLayer {
                    val k = over()
                    val air = up()
                    translationX = (98f * k).dp.toPx()
                    translationY = (-36f * k - 40f * air).dp.toPx()
                    val s = mix(1f, 62f / 80f, landed()) * (1f + 0.14f * air)
                    scaleX = s
                    scaleY = s
                    rotationZ = (if (t < 0.6f) -9f else 9f) * air
                },
            corner = 14.dp
        )
    }
}

// ---------------------------------------------------------- dynamic color

/**
 * Six covers to try, and under them a corner of the app with one of them
 * playing. The whole page is in that cover's color (Onboarding), as the app
 * would be; with Dynamic Color off it's GlassCast's purple, whatever's playing.
 */
@Composable
internal fun ColorPicture(playing: TourCoverArt, onTry: (TourCoverArt) -> Unit) {
    val scheme = MaterialTheme.colorScheme
    val shows = tourShows()
    val show = shows.first { it.art == playing }
    val sea = LocalSea.current
    Fit(336.dp, 330.dp) {
        Column(Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
            shows.chunked(3).forEach { row ->
                Row(horizontalArrangement = Arrangement.spacedBy(14.dp), modifier = Modifier.padding(bottom = 12.dp)) {
                    row.forEach { one -> TriedCover(one, on = one.art == playing) { onTry(one.art) } }
                }
            }
            Spacer(Modifier.height(8.dp))
            Column(
                Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(28.dp))
                    .background(LocalLiquid.current?.card ?: scheme.surfaceContainerHigh)
                    .then(if (sea != null) Modifier.border(0.75.dp, sea.hairline, RoundedCornerShape(28.dp)) else Modifier)
                    .padding(14.dp)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    TourCover(show.art, Modifier.size(50.dp), corner = 13.dp)
                    Spacer(Modifier.width(13.dp))
                    Column(Modifier.weight(1f)) {
                        Text(show.episode, style = rowTitleStyle(), color = scheme.onSurface, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(show.name, style = MaterialTheme.typography.bodySmall, color = scheme.primary, maxLines = 1)
                    }
                }
                Spacer(Modifier.height(8.dp))
                WavySlider(progress = 0.42f, playing = true, color = scheme.primary, enabled = false, height = 24.dp, amplitude = 3.2.dp, wavelength = 26.dp, strokeWidth = 4.dp, frameRate = 30)
                Spacer(Modifier.height(8.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Row(
                        Modifier.weight(1f).height(44.dp).buttonGlass(scheme.primary, CircleShape, ButtonGlass.Filled),
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        val on = buttonInk(scheme.onPrimary, ButtonGlass.Filled)
                        Icon(Icons.Filled.PlayArrow, contentDescription = null, tint = on, modifier = Modifier.size(22.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(tr("Play"), style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold, color = on)
                    }
                    listOf(PlayLaterIcon, LiquidIcons.Downloads).forEach { icon ->
                        Spacer(Modifier.width(9.dp))
                        Box(Modifier.size(44.dp).buttonGlass(scheme.primary.copy(alpha = 0.16f), CircleShape), contentAlignment = Alignment.Center) {
                            Icon(icon, contentDescription = null, tint = buttonInk(scheme.primary), modifier = Modifier.size(22.dp))
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun TriedCover(show: TourShow, on: Boolean, onTry: () -> Unit) {
    val k by androidx.compose.animation.core.animateFloatAsState(if (on) 1f else 0f, Motion.pop(), label = "triedCover")
    val ring = MaterialTheme.colorScheme.primary
    val ground = MaterialTheme.colorScheme.background
    Box(
        Modifier
            .size(72.dp)
            .graphicsLayer {
                val s = 0.94f + 0.10f * k
                scaleX = s
                scaleY = s
            }
            // A ring in its color, a hair of the page between.
            .drawBehind {
                val out = 5.dp.toPx() * k.coerceIn(0f, 1.2f)
                if (out <= 0.5f) return@drawBehind
                fun box(by: Float, color: Color) = drawRoundRect(color, Offset(-by, -by), Size(size.width + by * 2f, size.height + by * 2f), CornerRadius(19.dp.toPx() + by))
                box(out, ring)
                box(out * 0.5f, ground)
            }
            .clip(RoundedCornerShape(19.dp))
            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null, onClick = onTry)
    ) {
        TourCover(show.art, Modifier.fillMaxSize(), corner = 0.dp)
    }
}
