package com.glasscast.app.ui

import androidx.compose.ui.layout.findRootCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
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
import kotlin.math.roundToInt
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.layout.layout
import androidx.compose.runtime.setValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.getValue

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

/** Which tab a page belongs to: part of every show cover's key (see [slotKey]). */
val LocalTabKey = compositionLocalOf { 0 }

/**
 * How deep the page is in its tab: 0 for the tab's own page, 1 for a show or
 * a folder opened from it, 2 for a show inside a folder. Part of every show
 * cover's key, so a key belongs to exactly one page.
 */
val LocalPageDepth = compositionLocalOf { 0 }

/** A show's cover on the current tab and page. Tiles add a slot to it (see [slotKey]). */
@Composable
fun coverKey(feedUrl: String) = "cover:${feedUrl.lowercase()}@${LocalTabKey.current}.${LocalPageDepth.current}"

/** One particular tile's cover: the show, the tab, the page, and which part of the page. */
@Composable
fun slotKey(feedUrl: String, slot: String) = "${coverKey(feedUrl)}#$slot"

/**
 * How show covers fly into a show's page and back (2.6), as GlassBook's do.
 *
 * 1.2 took page-to-page flights out: every cover was keyed by its show alone,
 * so any show on both pages flew, not just the one tapped, and a flight could
 * hang when the list scrolled during it. GlassBook brought them back with a
 * key that can't match twice, and this is that.
 *
 * A flight needs two shared elements with the same key, one on the page
 * leaving and one on the page arriving, and the leaving one has to have been
 * laid out once so its starting bounds are known. So every tile is a shared
 * element all the time (attaching it only on tap makes the cover jump: it
 * has no bounds yet in that frame), but its key includes the page's tab and
 * depth, so no two pages share a tile key. The only pair is a show page's
 * header and the tile it was opened from: the tile writes its key here as
 * it's tapped, the root keeps it with the page it opens (Dest.Show), and the
 * header uses it ([flightTarget]). Going back, the same pair flies home.
 */
object CoverFlight {
    /** The key of the tile tapped last. Read by the root when it opens a show; not state. */
    @JvmField var key: String? = null

    /** The tapped tile's key, if the tile was [feedUrl]'s. Read once. */
    fun take(feedUrl: String): String? =
        key?.takeIf { it.startsWith("cover:${feedUrl.lowercase()}@") }.also { key = null }
}

/** The flight key the page being shown was opened with: its header cover is the other end. */
val LocalPageFlight = compositionLocalOf<String?> { null }

/** A tile's cover, always ready to fly. */
@Composable
fun Modifier.flightSource(key: String, clip: Shape): Modifier =
    sharedArtwork(key, LocalNavScope.current, clip = clip)

/** A show page's header cover, landing place for the flight that opened the page. */
@Composable
fun Modifier.flightTarget(clip: Shape): Modifier {
    val key = LocalPageFlight.current ?: return this
    return sharedArtwork(key, LocalNavScope.current, clip = clip)
}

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
    /** Material Glass: the bubble is the seven-sided cookie (cookie7Radius). */
    @JvmField var seven: Boolean = false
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
    /** Where something is in the window, told each time it moves; whole, whatever it's cut off by. */
    fun Modifier.told(tell: (Rect) -> Unit): Modifier = onGloballyPositioned { tell(it.findRootCoordinates().localBoundingBoxOf(it, clipBounds = false)) }

    var card: Rect? = null
    var art: Rect? = null
    var corner: Float = 0f
    var color: androidx.compose.ui.graphics.Color = androidx.compose.ui.graphics.Color.Unspecified
    var solid: Boolean = true
    /** Material Glass's own: the tones of what's written on it, for the player to land wearing the same. */
    var tones: com.glasscast.app.ui.liquid.GlassTones? = null
    /** Where what goes along with the cover is: the episode's name, the line and play (PlayerFlight.kt). Null where there's none of it, or it isn't known. */
    var title: Rect? = null
    var show: Rect? = null
    var line: Rect? = null
    var play: Rect? = null
    /** What they're in there: the words, the line, and play with its symbol. And how big the name is, in sp. */
    var ink: androidx.compose.ui.graphics.Color = androidx.compose.ui.graphics.Color.Unspecified
    var accent: androidx.compose.ui.graphics.Color = androidx.compose.ui.graphics.Color.Unspecified
    var fill: androidx.compose.ui.graphics.Color = androidx.compose.ui.graphics.Color.Unspecified
    var glyph: androidx.compose.ui.graphics.Color = androidx.compose.ui.graphics.Color.Unspecified
    var titleSp: Float = 15f
    /** Material Glass: the page it's glass over. */
    var page: com.glasscast.app.ui.liquid.LiquidBackdrop? = null
}

/**
 * The playing show's cover while the player turns into the show's page, or
 * the page back into the player (openPlayingShow in GlassCastRoot). They have
 * the same cover, but not quite in the same place or at the same size, so
 * while one fades into the other both of them have it at the same point of
 * the way between: there's one cover to be seen, moving.
 */
internal object CoverBetween {
    /** Whether one's turning into the other now. Neither moves its cover otherwise. */
    var on by mutableStateOf(false)
    /** 0 where the player has it, 1 where the page does. Read while laying out. */
    val at = mutableFloatStateOf(0f)
    /** Where each of them has it, on the screen, and how round the page's corners are. */
    var player: Rect? = null
    var page: Rect? = null
    var corner: Float = 0f

    fun begin(from: Float) {
        // (Whichever is there has said where. The other one will, as it's laid out.)
        if (from < 0.5f) page = null else player = null
        at.floatValue = from
        on = true
    }

    /** Where it is now, or null if there's nowhere for it to be going. */
    fun now(): Rect? {
        if (!on) return null
        val a = player ?: return null
        val b = page ?: return null
        val t = at.floatValue
        fun m(x: Float, y: Float) = x + (y - x) * t
        return Rect(m(a.left, b.left), m(a.top, b.top), m(a.right, b.right), m(a.bottom, b.bottom))
    }
}

/** A show page's cover, [side] across, for [CoverBetween] to move while the player's turning into the page. */
internal fun Modifier.betweenPlayer(side: androidx.compose.ui.unit.Dp, corner: androidx.compose.ui.unit.Dp): Modifier = layout { measurable, _ ->
    val s = side.roundToPx()
    val size = CoverBetween.player?.takeIf { CoverBetween.on }?.let { a ->
        val t = CoverBetween.at.floatValue
        IntSize((a.width + (s - a.width) * t).roundToInt().coerceAtLeast(1), (a.height + (s - a.height) * t).roundToInt().coerceAtLeast(1))
    } ?: IntSize(s, s)
    val placeable = measurable.measure(Constraints.fixed(size.width, size.height))
    layout(s, s) {
        val own = coordinates?.takeIf { it.isAttached }?.positionInRoot()
        if (own != null) {
            CoverBetween.page = Rect(own, Size(s.toFloat(), s.toFloat()))
            CoverBetween.corner = corner.toPx()
        }
        val now = if (own == null) null else CoverBetween.now()
        if (now == null) placeable.place(0, 0) else placeable.place((now.left - own!!.x).roundToInt(), (now.top - own.y).roundToInt())
    }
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
        val r = if (MiniArtShape.seven) {
            se * (1.0 + (cookie7Radius(theta + PI / 2 + MiniArtShape.rotation, 7.0 / 31.0) / (24.0 / 31.0) - 1.0) * g * g * (3f - 2f * g))
        } else {
            se * (1.0 + depth * cos(CookieLobes * (theta + MiniArtShape.rotation))) / (1.0 + depth)
        }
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
