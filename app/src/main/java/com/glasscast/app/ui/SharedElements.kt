package com.glasscast.app.ui

import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.cos
import kotlin.math.abs
import kotlin.math.PI
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Shape
import androidx.compose.animation.AnimatedVisibilityScope
import androidx.compose.animation.BoundsTransform
import androidx.compose.animation.ExperimentalSharedTransitionApi
import androidx.compose.animation.SharedTransitionScope
import androidx.compose.animation.core.spring
import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.animation.EnterExitState
import androidx.compose.animation.core.animateFloat
import androidx.compose.ui.graphics.graphicsLayer

/**
 * Shared-element plumbing.
 *
 * A shared element needs two things wherever it appears: the SharedTransition
 * layout that spans both screens, and the AnimatedVisibility scope of whichever
 * screen it belongs to — the one that is entering or leaving. Both are
 * provided here as composition locals, so any artwork in the app can opt in
 * with one modifier and no screen has to thread scopes through its parameters.
 *
 * When either is missing — a preview, the TV build, a screen outside any
 * transition — the modifier does nothing, rather than crashing.
 */
@OptIn(ExperimentalSharedTransitionApi::class)
val LocalSharedTransitionScope = compositionLocalOf<SharedTransitionScope?> { null }

/** The page-level scope: the AnimatedContent that swaps library, shows, search… */
val LocalNavScope = compositionLocalOf<AnimatedVisibilityScope?> { null }

/** The player's scope: the mini player and the full player hand the cover between them. */
val LocalPlayerScope = compositionLocalOf<AnimatedVisibilityScope?> { null }

/**
 * Keys. The now-playing cover has one fixed key so whichever of the card, the
 * bubble or the full player is visible hands off to the others. Show covers
 * are keyed by feed URL, so a library tile, a search result and a Discover card
 * all fly into the same show page.
 */
const val NowPlayingArtKey = "now-playing-art"

/*
 * The now-playing cover's key. The card and the bubble are one element now
 * (MiniPlayer morphs between them), so there is one cover, one key, and the
 * full player grows from wherever that cover currently is. When they were two
 * elements sharing a key, every scroll-driven swap also ran a shared-element
 * flight between them.
 */
const val MiniArtKey = "now-playing-art-card"
fun coverKey(feedUrl: String) = "cover:${feedUrl.lowercase()}"

/**
 * Slightly underdamped: the cover should *arrive*, overshooting a hair and
 * settling, the way the tab pill does. A tween here reads as a zoom effect
 * rather than an object moving.
 */
@OptIn(ExperimentalSharedTransitionApi::class)
private val ArtBounds = BoundsTransform { _: Rect, _: Rect ->
    spring(dampingRatio = 0.86f, stiffness = 320f)
}

/**
 * Draws this above the flying cover while the player opens and closes.
 *
 * A shared element flies in the overlay, above the whole window — so the
 * full player's top scrim and handle sat under the cover for the entire
 * flight and only showed up when it landed, a beat after the player had
 * opened. Rendered in the overlay one layer up, they're there from the
 * start. The overlay doesn't inherit the player's own fade, so the alpha
 * follows the player's enter/exit transition here.
 */
@OptIn(ExperimentalSharedTransitionApi::class)
@Composable
fun Modifier.aboveFlyingArtwork(scope: AnimatedVisibilityScope?): Modifier {
    val shared = LocalSharedTransitionScope.current ?: return this
    val visibility = scope ?: return this
    val shown = visibility.transition.animateFloat(label = "aboveFlyingArtwork") { state ->
        if (state == EnterExitState.Visible) 1f else 0f
    }
    return with(shared) {
        this@aboveFlyingArtwork
            .renderInSharedTransitionScopeOverlay(zIndexInOverlay = 1f)
            .graphicsLayer { alpha = shown.value }
    }
}

/**
 * [clip] shapes the cover *while it flies*. In flight it's drawn on the
 * transition's overlay, above everything, and the clip its home gives it
 * doesn't reach there — so without this, the mini player's cover traveled as
 * a hard-cornered square and only took its shape once it landed.
 */
@OptIn(ExperimentalSharedTransitionApi::class)
@Composable
fun Modifier.sharedArtwork(key: String, scope: AnimatedVisibilityScope?, clip: Shape? = null): Modifier {
    val shared = LocalSharedTransitionScope.current ?: return this
    val visibility = scope ?: return this
    return with(shared) {
        if (clip != null) {
            this@sharedArtwork.sharedElement(
                state = rememberSharedContentState(key),
                animatedVisibilityScope = visibility,
                boundsTransform = ArtBounds,
                clipInOverlayDuringTransition = OverlayClip(clip)
            )
        } else {
            this@sharedArtwork.sharedElement(
                state = rememberSharedContentState(key),
                animatedVisibilityScope = visibility,
                boundsTransform = ArtBounds
            )
        }
    }
}

/**
 * The mini player cover's shape right now, for the flight to land on. Written
 * by MiniPlayer each time it draws — a plain field, so writing it costs
 * nothing and recomposes nothing; the flight's clip reads it every frame.
 */
internal object MiniArtShape {
    /** Corner radius as a fraction of the cover's side: 0.25 on the card, 0.5 in the bubble. */
    @JvmField var roundness: Float = 0.25f
    /** How far into the bubble it is: 0 card, 1 bubble (scalloped). */
    @JvmField var bubble: Float = 0f
    /** The bubble's current spin, so the scallops line up on landing. */
    @JvmField var rotation: Float = 0f
    /**
     * The player's cover corner in pixels: 0 for the Original look's
     * full-bleed cover, the inset cover's rounding in Sea Glass. Written by
     * the player.
     */
    @JvmField var bigCorner: Float = 0f
    /**
     * The player's cover's side in pixels, when it's smaller than where the
     * shape starts changing (280dp): then it starts from there, so the cover
     * is exactly its own shape the moment it starts moving. 0: not set.
     */
    @JvmField var bigSide: Float = 0f
    /** Sea Glass: the bubble is a pebble (seaBubbleOutline), at this turn. */
    @JvmField var sea: Boolean = false
    @JvmField var seaTurn: Float = 0f
}

/**
 * Where the mini player stands, for the player to close on (2.4): its card
 * (or the bubble) and its cover, in root coordinates, the card's corner and
 * color, and whether the card is solid there (the bubble and the Liquid
 * Glass capsule aren't, so the player fades into them rather than landing on
 * them). Written by whichever mini player is showing, each time it's placed
 * or drawn. While the player is open the mini player isn't composed, so this
 * is where it last stood, which is where it comes back.
 */
internal object MiniHome {
    var card: Rect? = null
    var art: Rect? = null
    var corner: Float = 0f
    var color: androidx.compose.ui.graphics.Color = androidx.compose.ui.graphics.Color.Unspecified
    var solid: Boolean = true
}

/**
 * The now-playing cover's shape in flight, between the player and the mini
 * player. Worked out from its size at each frame: square-cornered at the
 * player's size (the player's cover is full-bleed), and arriving at exactly the
 * mini player's current shape. The same clip serves the opening flight, in
 * reverse.
 *
 * To the card it rounds into a 12dp-cornered square. To the bubble it can't
 * just round off, or it lands as a plain circle and the scallops pop in after:
 * it's drawn as a superellipse — near-rectangular while large, relaxing into a
 * circle as it shrinks — with the scallops growing in over the last part of the
 * trip at the bubble's own spin. On landing it is, point for point, the path
 * the bubble draws (see cookiePath).
 */
internal val FlightClip: Shape = object : Shape {
    override fun createOutline(size: Size, layoutDirection: LayoutDirection, density: Density): Outline {
        val side = minOf(size.width, size.height)
        val small = with(density) { 48.dp.toPx() }
        val big = with(density) { 280.dp.toPx() }.let { b ->
            if (MiniArtShape.bigSide > small * 2f) minOf(b, MiniArtShape.bigSide) else b
        }
        val t = ((big - side) / (big - small)).coerceIn(0f, 1f)
        if (MiniArtShape.bubble >= 1f) {
            if (MiniArtShape.sea) {
                // From the player's rounded cover into the bubble's pebble:
                // the corners round off and the edge starts to wander as it
                // shrinks, arriving as exactly the bubble's outline.
                val path = Path()
                val k = t * t * (3f - 2f * t)
                seaBubbleOutline(
                    path, size.width, size.height, density.density,
                    e = k, cornerDp = MiniArtShape.bigCorner / density.density, turn = MiniArtShape.seaTurn
                )
                return Outline.Generic(path)
            }
            return Outline.Generic(bubbleFlightPath(size, t, MiniArtShape.bigCorner))
        }
        val radius = MiniArtShape.bigCorner * (1f - t) + MiniArtShape.roundness * side * t * t
        return Outline.Rounded(RoundRect(0f, 0f, size.width, size.height, CornerRadius(radius)))
    }
}

private fun bubbleFlightPath(size: Size, t: Float, corner: Float): Path {
    // Squareness: a superellipse exponent from 24 (all but a rectangle) down
    // to 2 (an ellipse — a circle once the bounds are square), done by 70%.
    val relax = (t / 0.7f).coerceIn(0f, 1f)
    val ease = 1f - (1f - relax) * (1f - relax)
    val n = 24.0 + (2.0 - 24.0) * ease
    // Scallops grow in over the last 40%, eased at both ends.
    val g = ((t - 0.6f) / 0.4f).coerceIn(0f, 1f)
    val depth = CookieDepth * g * g * (3f - 2f * g)
    val a = size.width / 2.0
    val b = size.height / 2.0
    // A cover with rounded corners of its own (the cover card, Sea Glass's
    // inset one) starts from exactly those: its corners round on out to the
    // circle instead, finer stepped so they stay round while large.
    val rounded = corner > 0f
    val cornerNow = if (rounded) corner + (minOf(a, b) - corner) * ease else 0.0
    val steps = if (rounded) 192 else 96
    val path = Path()
    for (i in 0..steps) {
        val theta = -PI / 2 + 2 * PI * i / steps
        val c = abs(cos(theta))
        val s = abs(sin(theta))
        // Superellipse radius in this direction; written as a·b / (…)^(1/n)
        // so the powers stay in range at any size.
        val se = if (rounded) roundedRectRadius(c, s, a, b, cornerNow)
        else a * b / ((b * c).pow(n) + (a * s).pow(n)).pow(1.0 / n)
        // As cookiePath: shrunk by the depth so the crests land on the edge.
        val r = se * (1.0 + depth * cos(CookieLobes * (theta + MiniArtShape.rotation))) / (1.0 + depth)
        val x = (a + r * cos(theta)).toFloat()
        val y = (b + r * sin(theta)).toFloat()
        if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
    }
    path.close()
    return path
}

/**
 * How far a rounded rectangle's edge is from its middle in the direction
 * whose cosine and sine are [c] and [s] (both taken positive): half-sides
 * [a] and [b], corners [r].
 */
private fun roundedRectRadius(c: Double, s: Double, a: Double, b: Double, r: Double): Double {
    val rr = r.coerceIn(0.0, minOf(a, b))
    // The straight sides first: the right one, then the top.
    if (c > 1e-9) {
        val t = a / c
        if (t * s <= b - rr) return t
    }
    if (s > 1e-9) {
        val t = b / s
        if (t * c <= a - rr) return t
    }
    // Then the corner's arc, round (a − r, b − r).
    val ox = a - rr
    val oy = b - rr
    val dot = c * ox + s * oy
    return dot + kotlin.math.sqrt((dot * dot - (ox * ox + oy * oy) + rr * rr).coerceAtLeast(0.0))
}
