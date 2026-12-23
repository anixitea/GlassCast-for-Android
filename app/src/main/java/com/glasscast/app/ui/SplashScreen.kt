package com.glasscast.app.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.AnimationVector1D
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.ClipOp
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import com.glasscast.app.data.AppIcon
import com.glasscast.app.data.AppIcons
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * The opening (2.3): the mark becomes the mini player's bubble, and the app
 * is through it.
 *
 * On the icon's ground, the mark's big arc sweeps on round into a ring as it
 * comes to the middle, the dot and the small arc drawn in after it; the ring
 * thins to the bubble's weight and its nine scallops ripple out on a spring
 * (the mark from ic_mark.xml, the ring CookieShape's with the bubble's 3.5dp
 * on 58dp). Then the ring opens: it grows past the screen's corners with the
 * app inside it, the app coming up to full size as it does ([launchAppScale],
 * read by GlassCastRoot). Jonathan approved it as a video first; this is that
 * video's curves and timing, 15% quicker, about 2.2 seconds.
 *
 * In the colors of the app icon that's on (2.4): its ground and its glyph's
 * color, so the icon that was tapped carries on into the opening.
 *
 * Drawn over the app, which is already composed underneath, so the first
 * screen's work happens behind it. It takes every touch until it's gone.
 * [onOpening] is when the ring starts to open: the app is showing from then.
 * The clock is GlassCastRoot's, so the app's scale reads the same time.
 * With animations turned off on the phone, it's over at once.
 */
@Composable
fun SplashScreen(
    clock: Animatable<Float, AnimationVector1D>,
    onOpening: () -> Unit,
    onFinished: () -> Unit
) {
    val context = LocalContext.current
    var palette by remember { mutableStateOf<OpeningPalette?>(null) }
    LaunchedEffect(Unit) {
        // Which icon is on: a few calls to the package manager, off the main
        // thread. Until then it's the plain launch screen, as Android's own.
        val icon = withTimeoutOrNull(300) {
            withContext(Dispatchers.IO) { runCatching { AppIcons.current(context) }.getOrNull() }
        } ?: AppIcon.ORIGINAL
        palette = openingPalette(icon)
        val opener = launch {
            snapshotFlow { clock.value >= OpenAt }.first { it }
            onOpening()
        }
        clock.animateTo(EndAt, tween((EndAt * Pace * 1000).toInt(), easing = LinearEasing))
        if (opener.isActive) {
            opener.cancel()
            onOpening()
        }
        onFinished()
    }

    // Android's own launch screen is the app's plain ground (it shows on
    // warm starts too, when this doesn't play); the icon's ground comes up from it.
    val base = MaterialTheme.colorScheme.background
    Canvas(
        Modifier
            .fillMaxSize()
            // Nothing underneath takes a touch until it's gone.
            .pointerInput(Unit) {
                awaitPointerEventScope {
                    while (true) awaitPointerEvent().changes.forEach { it.consume() }
                }
            }
    ) {
        val colors = palette
        if (colors == null) drawRect(base) else drawOpening(clock.value, base, colors)
    }
}

/** How big the app is at [u] on the opening's clock: small behind the mark, full size as the ring opens. */
fun launchAppScale(u: Float): Float = mix(0.84f, 1f, Emphasized.transform(span(u, OpenAt, EndAt)))

/** Seconds of the approved video per second shown: 15% quicker. */
private const val Pace = 0.85f

/** On the video's clock (seconds): where the ring starts to open, and where it's gone. */
private const val OpenAt = 1.95f
private const val EndAt = 2.62f

private val Emphasized = CubicBezierEasing(0.2f, 0f, 0f, 1f)
private val DrawIn = CubicBezierEasing(0.3f, 0f, 0.6f, 1f)
private val ZoomIn = CubicBezierEasing(0.45f, 0f, 0.85f, 0.3f)

/** The opening's colors: the icon's ground, top to bottom, and its glyph. */
private class OpeningPalette(val top: Color, val middle: Color, val bottom: Color, val mark: Color)

/**
 * Each icon's colors, read off its picture: the ground down its middle and
 * the glyph. Glass glyphs are drawn solid, in the color they show as.
 */
private fun openingPalette(icon: AppIcon): OpeningPalette = when (icon) {
    AppIcon.ORIGINAL -> OpeningPalette(Color(0xFFDDACFC), Color(0xFFB062E8), Color(0xFF7A22C2), Color.White)
    AppIcon.MIDNIGHT -> OpeningPalette(Color(0xFF1C1726), Color(0xFF14101B), Color(0xFF0D0B11), Color(0xFFB668DB))
    AppIcon.PAPER -> OpeningPalette(Color(0xFFF8F7F2), Color(0xFFF1F0EA), Color(0xFFEBEAE3), Color(0xFF9542C9))
    AppIcon.SEA_GLASS -> OpeningPalette(Color(0xFFD6B2F1), Color(0xFFBA8CE0), Color(0xFF935AC6), Color(0xFFF7F0FC))
    AppIcon.PEBBLE -> OpeningPalette(Color(0xFFEFE7EC), Color(0xFFE8E1E6), Color(0xFFE6DCE5), Color(0xFF642D80))
    AppIcon.SHORE -> OpeningPalette(Color(0xFFF4EFEF), Color(0xFFEDE8E6), Color(0xFFE8E5DA), Color(0xFFB58AD6))
    AppIcon.TIDE -> OpeningPalette(Color(0xFF2B2137), Color(0xFF251D31), Color(0xFF12151B), Color(0xFFCBAAE3))
    AppIcon.LAGOON -> OpeningPalette(Color(0xFFA8CBEC), Color(0xFF83AAD4), Color(0xFF5480B4), Color(0xFFFAFAF8))
    AppIcon.ROSE -> OpeningPalette(Color(0xFFF1B9CA), Color(0xFFDC91A8), Color(0xFFC45D80), Color(0xFFFAFAF8))
    AppIcon.AMBER -> OpeningPalette(Color(0xFFF3CE9E), Color(0xFFE0B075), Color(0xFFC98A41), Color(0xFFFCF9F8))
    AppIcon.MINT -> OpeningPalette(Color(0xFFABDBC6), Color(0xFF84BCA5), Color(0xFF509679), Color(0xFFFBFAF7))
    AppIcon.LIQUID_GLASS -> OpeningPalette(Color(0xFFEAC6FE), Color(0xFFBF94E7), Color(0xFF7335B0), Color(0xFF3B0F73))
    AppIcon.PRISM -> OpeningPalette(Color(0xFFFFDAC3), Color(0xFFE3BEC0), Color(0xFFA97FA8), Color(0xFF45145F))
    AppIcon.CLEAR -> OpeningPalette(Color(0xFF916CC3), Color(0xFF855CB9), Color(0xFFC8B5DE), Color(0xFFF4E6FF))
    AppIcon.DARK -> OpeningPalette(Color(0xFF775E9F), Color(0xFF705991), Color(0xFF1B0C23), Color(0xFFF6ECFF))
    AppIcon.GRAPHITE -> OpeningPalette(Color(0xFF5A5C61), Color(0xFF424448), Color(0xFF0D0D0F), Color(0xFFFDFDFF))
    AppIcon.OCEAN -> OpeningPalette(Color(0xFF569EFF), Color(0xFF3C7AED), Color(0xFF0D3183), Color(0xFFFDFDFF))
    AppIcon.EMBER -> OpeningPalette(Color(0xFFFF8379), Color(0xFFF75977), Color(0xFF881C44), Color(0xFFFDFDFF))
    AppIcon.EMERALD -> OpeningPalette(Color(0xFF5BC693), Color(0xFF33A582), Color(0xFF065042), Color(0xFFFDFDFF))
}

/** The mark's bounds in its 24-unit viewport (ic_mark.xml), round caps included. */
private const val MarkX0 = 3.0f
private const val MarkY0 = 5.22f - 3.63f / 2f
private const val MarkX1 = 19.08f + 3.63f / 2f
private const val MarkY1 = 20.41f

private const val Lobes = 9
private const val Depth = 0.06f

private fun span(t: Float, a: Float, b: Float) = ((t - a) / (b - a)).coerceIn(0f, 1f)
private fun mix(a: Float, b: Float, k: Float) = a + (b - a) * k

/** The scallops' spring: settles with a little past their depth on the way. */
private fun scallopSpring(tau: Float, zeta: Float = 0.5f, omega: Float = 11f): Float {
    if (tau <= 0f) return 0f
    val wd = omega * sqrt(1f - zeta * zeta)
    return 1f - exp(-zeta * omega * tau) * (cos(wd * tau) + zeta / sqrt(1f - zeta * zeta) * sin(wd * tau))
}

/** The ring (or the arc on its way to being one): CookieShape's curve, from [a0] to [a1]. */
private fun ringPath(cx: Float, cy: Float, radius: Float, a0: Float, a1: Float, depth: Float, rot: Float, closed: Boolean): Path {
    val base = radius / (1f + depth)
    val steps = max(8, (kotlin.math.abs(a1 - a0) / (2f * PI.toFloat()) * 360f).toInt())
    val path = Path()
    for (i in 0..steps) {
        val t = a0 + (a1 - a0) * i / steps
        val r = base * (1f + depth * cos(Lobes * (t + rot)))
        val x = cx + r * cos(t)
        val y = cy + r * sin(t)
        if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
    }
    if (closed) path.close()
    return path
}

private fun DrawScope.drawOpening(u: Float, base: Color, colors: OpeningPalette) {
    val w = size.width
    val h = size.height
    val s = min(w, h)
    val unit = s * 0.42f / max(MarkX1 - MarkX0, MarkY1 - MarkY0)
    val ox = w / 2f - (MarkX0 + (MarkX1 - MarkX0) / 2f) * unit
    val oy = h / 2f - (MarkY0 + (MarkY1 - MarkY0) / 2f) * unit
    fun mark(x: Float, y: Float) = Offset(ox + x * unit, oy + y * unit)

    val arcs = mark(5.74f, 18.56f)
    val dot = mark(5.91f, 17.50f)
    val rOut = 13.34f * unit
    val wOut = 3.63f * unit
    val rIn = 7.43f * unit
    val wIn = 3.44f * unit
    val rDot = 2.91f * unit

    val center = Offset(w / 2f, h / 2f)
    val ringD = s * 0.42f
    val wRing = ringD * 3.5f / 58f
    val rRing = ringD / 2f - wRing / 2f

    val move = Emphasized.transform(span(u, 0.30f, 1.25f))
    val sweep = Emphasized.transform(span(u, 0.32f, 1.35f))
    val absorb = DrawIn.transform(span(u, 0.28f, 0.92f))
    val thin = Emphasized.transform(span(u, 0.22f, 0.95f))
    val depth = Depth * scallopSpring(u - 1.12f)
    val rot = 0.30f * Emphasized.transform(span(u, 1.12f, 2.4f)) + 0.05f * max(0f, u - 1.12f)
    val zoom = ZoomIn.transform(span(u, OpenAt, EndAt))

    val ground = Brush.verticalGradient(0f to colors.top, 0.5f to colors.middle, 1f to colors.bottom)
    val ink = colors.mark
    val round = { width: Float -> Stroke(width = width, cap = StrokeCap.Round, join = StrokeJoin.Round) }

    if (zoom > 0f) {
        // The ring opening: the app inside it (the ground there fading off
        // as it starts), the ring carried out past the corners, thickening
        // as it comes closer, then gone.
        val reach = hypot(w / 2f, h / 2f) * 1.2f / rRing
        val ring = ringPath(center.x, center.y, rRing * mix(1f, reach, zoom), -PI.toFloat() / 2f, 1.5f * PI.toFloat(), depth, rot, true)
        clipPath(ring, ClipOp.Difference) { drawRect(ground) }
        val inside = 1f - span(zoom, 0f, 0.12f)
        if (inside > 0f) clipPath(ring) { drawRect(ground, alpha = inside) }
        val ringAlpha = 1f - span(zoom, 0.45f, 0.85f)
        if (ringAlpha > 0f) drawPath(ring, ink.copy(alpha = ringAlpha), style = round(wRing * mix(1f, 4f, zoom)))
        return
    }

    // The ground and the mark come up from the plain launch screen.
    val shown = span(u, 0f, 0.14f)
    if (shown < 1f) drawRect(base)
    drawRect(ground, alpha = shown)

    // The dot and the small arc, drawn into the middle.
    val cx = mix(arcs.x, center.x, move)
    val cy = mix(arcs.y, center.y, move)
    if (absorb < 1f) {
        val k = 1f - absorb
        val r = rIn * k
        if (r > 0.5f) {
            drawArc(
                color = ink.copy(alpha = shown),
                startAngle = -90f,
                sweepAngle = 90f,
                useCenter = false,
                topLeft = Offset(cx - r, cy - r),
                size = Size(r * 2f, r * 2f),
                style = round(max(0.5f, wIn * k))
            )
        }
        drawCircle(ink.copy(alpha = shown), radius = rDot * k, center = Offset(mix(dot.x, cx, absorb), mix(dot.y, cy, absorb)))
    }

    // The big arc, sweeping on round into the ring.
    val a0 = -PI.toFloat() / 2f
    val closed = sweep >= 0.9995f
    val a1 = if (closed) a0 + 2f * PI.toFloat() else a0 + PI.toFloat() / 2f + sweep * 1.5f * PI.toFloat()
    val arc = ringPath(cx, cy, mix(rOut, rRing, move), a0, a1, depth, rot, closed)
    drawPath(arc, ink.copy(alpha = shown), style = round(mix(wOut, wRing, thin)))
}
