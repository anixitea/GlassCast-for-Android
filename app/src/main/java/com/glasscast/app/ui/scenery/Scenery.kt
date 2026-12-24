package com.glasscast.app.ui.scenery

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.statusBars
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import com.glasscast.app.R
import com.glasscast.app.data.Background
import com.glasscast.app.data.Sky
import com.glasscast.app.ui.liquid.LiquidBackdrop
import com.glasscast.app.ui.liquid.LocalLiquid
import com.glasscast.app.ui.liquid.liquidBackdrop
import com.glasscast.app.ui.rememberFrameClock
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.hazeSource
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.random.Random

/*
 * The picture behind the pages (Settings > Appearance > Background; 2.7).
 *
 * It's one thing behind all of them: a page has no ground of its own while
 * there's one, and changing tabs slides its layers, the near ones further than
 * the far. Everything that can be drawn once is: each layer is painted into a
 * bitmap off the main thread, and moving it is only moving that. What's drawn
 * again and again is the weather that falls ([Falling]).
 *
 * Three things on a page look at it. Glass that floats over a page has the
 * picture under the page's own content ([SceneryState.backdrop]), the blur at
 * the top of a page likewise ([SceneryState.hazes]), and in Material Glass a
 * page's own cards let it through, blurred ([frost], OnPicture.kt).
 */

/** A background as it's asked for. */
data class Wish(val background: Background, val sky: Sky?, val real: Boolean, val dark: Boolean)

/** What's behind the pages, for whatever on them has to know. */
@Stable
class SceneryState internal constructor() {
    /** The picture, once it's painted. */
    internal var stand by mutableStateOf<Stand?>(null)

    /** The page's own ground, for a picture that's drawn on it. Read while drawing: it goes with the cover that's playing. */
    internal var bare by mutableStateOf(Color.White)

    /** Which tab the layers stand for, on its way there: 0 is Library. */
    internal val place = Animatable(0f)

    /** What glass in a page has under the page. */
    val backdrop = LiquidBackdrop()

    /** The blur at the top of each page that's up. */
    internal val hazes = mutableStateListOf<HazeState>()

    /** Where it is, for a card to know which part of it it's over. */
    internal var frame: LayoutCoordinates? = null

    /** The storm, while there is one: its light comes through a card as well. */
    internal var storm by mutableStateOf<Storm?>(null)
}

/** The picture behind the page this is on. Null with none, and on a page with a ground of its own. */
val LocalScenery = compositionLocalOf<SceneryState?> { null }

/** Tells the picture about a page's own blur, for as long as the page is up. */
@Composable
internal fun ReachScenery(haze: HazeState) {
    val scenery = LocalScenery.current ?: return
    DisposableEffect(scenery, haze) {
        scenery.hazes += haze
        onDispose { scenery.hazes -= haze }
    }
}

// ---- Painting ----

/** A picture and where it goes, in the stage's units. */
internal class Bit(val art: ImageBitmap, val x: Float, val y: Float, val w: Float, val h: Float, val alpha: Float = 1f, val flip: Boolean = false)

/** One layer, painted. */
internal class Slab(
    /** How far it slides across all the tabs, and how far it drifts by itself, either way. */
    val slide: Float,
    val drift: Float,
    /** Seconds from one end of its drift to the other. */
    val slow: Float,
    val bits: List<Bit>,
    /** The same, small and blurred, for what lets it through. */
    val soft: ImageBitmap?,
    val bolts: Boolean = false,
    val lit: List<Bit> = emptyList()
)

/** A background, painted for one size of screen. */
internal class Stand(
    val wish: Wish,
    val size: IntSize,
    /** What it's on, from the top down. Null for the page's own ground. */
    val ground: List<Color>?,
    val slabs: List<Slab>,
    /** Pixels to a unit, and units across. */
    val unit: Float,
    val wide: Float,
    val falls: Falls?,
    /** Units of it off the screen at each side. A TV's keeps still ([paintStill]), and has none. */
    val spare: Float = SPARE
) {
    fun shift(slab: Slab, place: Float): Float = (0.5f - place / 5f) * slab.slide
}

/** Room at each side of the screen, for the layers to slide in. */
internal const val SPARE = 40f

/** The small copy's pixels to a unit. */
private const val SOFT = 1f / 6f

private val Lemonish = mapOf<Background, Scene>(
    Background.LEMON_GROVE to Lemons, Background.PEACHES to Peaches, Background.STRAWBERRIES to Strawberries,
    Background.GREEN_APPLES to GreenApples, Background.WILDFLOWERS to Wildflowers, Background.ON_AIR to OnAir,
    Background.COOKIES to Cookies, Background.DEWDROPS to Dewdrops, Background.GLASS_PETALS to GlassPetals
)

private val Shore = mapOf(
    Background.TUMBLED to intArrayOf(
        R.drawable.sea_pebbles_l0, R.drawable.sea_pebbles_l1, R.drawable.sea_pebbles_l2,
        R.drawable.sea_pebbles_d0, R.drawable.sea_pebbles_d1, R.drawable.sea_pebbles_d2
    ),
    Background.LOW_TIDE to intArrayOf(
        R.drawable.sea_tide_l0, R.drawable.sea_tide_l1, R.drawable.sea_tide_l2,
        R.drawable.sea_tide_d0, R.drawable.sea_tide_d1, R.drawable.sea_tide_d2
    ),
    Background.KELP_GARDEN to intArrayOf(
        R.drawable.sea_garden_l0, R.drawable.sea_garden_l1, R.drawable.sea_garden_l2,
        R.drawable.sea_garden_d0, R.drawable.sea_garden_d1, R.drawable.sea_garden_d2
    )
)

private val SLIDES = floatArrayOf(16f, 36f, 72f)

/** Pebbles lie any way up, so a wide screen has them on their side. The tide's are set down beside themselves there, and what grows has a layout of its own. */
private fun shoreOf(wish: Wish, broad: Boolean): List<RealLayer> {
    val all = Shore.getValue(wish.background).let { if (wish.dark) it.copyOfRange(3, 6) else it.copyOfRange(0, 3) }
    if (broad && wish.background == Background.KELP_GARDEN) return broadGarden(all[0], all[1], all[2])
    return List(3) { i -> RealLayer(SLIDES[i], 0f, listOf(whole(all[i])), from = floatArrayOf(.5f, .25f, 0f)[i], scattered = wish.background == Background.TUMBLED) }
}

/**
 * Paints [wish] for a screen of [size]. [clear] and [title] are how far down
 * and across the page's big title reaches, in pixels. Takes a moment, a layer
 * to a core. Null when there's no memory for it.
 */
internal suspend fun paintStand(context: Context, wish: Wish, size: IntSize, density: Float, clear: Float, title: Float): Stand? = try {
    val unit = size.height / TALL
    val stage = Stage(w = size.width / unit + SPARE * 2f, clear = clear / unit, title = title / unit, dark = wish.dark)
    // As sharp as it needs to be: two and a half pixels to a dp, and less on a screen so big that would be a lot of memory.
    val fine = min(unit, min(2.5f * unit / density, sqrt(3_200_000f / (stage.w * stage.h))))
    val slabs = when {
        wish.background == Background.WEATHER && wish.real -> realSky(wish.sky ?: Sky.CLEAR, stage.broad).let { all ->
            inParallel(all.size) { n -> pictured(context, all[n], stage, max(26f, 62f - n * 9f)) }
        }
        wish.background in Shore -> shoreOf(wish, stage.broad).let { all -> inParallel(3) { i -> pictured(context, all[i], stage, 0f) } }
        else -> {
            val scene = Lemonish[wish.background] ?: drawnSky(wish.sky ?: Sky.CLEAR)
            inParallel(3) { i ->
                val art = Bitmap.createBitmap((stage.w * fine).roundToInt(), (stage.h * fine).roundToInt(), Bitmap.Config.ARGB_8888)
                val c = Canvas(art)
                c.sized(fine, fine)
                scene(Pen(c), i, stage)
                Slab(SLIDES[i], 0f, 0f, listOf(Bit(art.kept(), 0f, 0f, stage.w, stage.h)), softened(stage) { it.drawBitmap(art, null, android.graphics.RectF(0f, 0f, stage.w, stage.h), Smooth) })
            }
        }
    }
    Stand(wish, size, groundOf(wish), slabs, unit, stage.w, fallsOf(wish))
} catch (e: CancellationException) {
    throw e
} catch (e: Throwable) {
    // No memory for it, most likely. The pages have their own ground, then.
    null
}

private suspend fun <T> inParallel(n: Int, make: (Int) -> T): List<T> = coroutineScope { List(n) { i -> async(Dispatchers.Default) { make(i) } }.awaitAll() }

private fun groundOf(wish: Wish): List<Color>? =
    if (wish.background == Background.WEATHER) groundOf(wish.sky ?: Sky.CLEAR).map { Color(it) } else null

private val Smooth = android.graphics.Paint(android.graphics.Paint.FILTER_BITMAP_FLAG)

/** Kept by the graphics chip and nowhere else, where that can be done: a screenful is ten megabytes. */
private fun Bitmap.kept(): ImageBitmap = (runCatching { copy(Bitmap.Config.HARDWARE, false) }.getOrNull() ?: this).asImageBitmap()

/** A layer of pictures, on as many panels as the stage is wide ([cover]). */
private fun pictured(context: Context, layer: RealLayer, stage: Stage, slow: Float): Slab {
    val read = HashMap<Pair<Int, Int>, Bitmap>()
    fun art(p: Piece) = read.getOrPut(p.res to p.half) { BitmapFactory.decodeResource(context.resources, p.res, BitmapFactory.Options().apply { inScaled = false }).laid(p, layer, stage) }
    val kept = HashMap<Pair<Int, Int>, ImageBitmap>()
    fun laid(pieces: List<Piece>): List<Bit> = buildList {
        spread(stage, layer, pieces) { p, x, y, w, h, flip -> add(Bit(kept.getOrPut(p.res to p.half) { art(p).kept() }, x, y, w, h, p.alpha, flip)) }
    }
    val bits = laid(layer.pieces)
    val lit = layer.lit?.let { laid(listOf(it)) }.orEmpty()
    val soft = softened(stage) { c -> spread(stage, layer, layer.pieces) { p, x, y, w, h, flip -> Pen(c).picture(art(p), x, y, w, h, p.alpha, flip) } }
    return Slab(layer.slide, layer.drift, slow, bits, soft, layer.bolts, lit)
}

/** A picture as it goes on [stage]: half of it, if that's what [piece] is, or turned corner to corner, if [layer] is on its side there ([scatter]). */
private fun Bitmap.laid(piece: Piece, layer: RealLayer, stage: Stage): Bitmap = when {
    piece.half != 0 -> Bitmap.createBitmap(this, if (piece.half < 0) 0 else width / 2, 0, width / 2, height)
    layer.scattered && stage.broad -> Bitmap.createBitmap(height, width, Bitmap.Config.ARGB_8888).also { on ->
        Canvas(on).drawBitmap(this, android.graphics.Matrix().apply { setValues(floatArrayOf(0f, 1f, 0f, 1f, 0f, 0f, 0f, 0f, 1f)) }, null)
    }
    else -> this
}

/**
 * Where each of [pieces] goes. What's laid out for a phone is set down beside
 * itself for as far as the stage is wide, every other one turned over so that
 * two meet in the same place. What's laid out for a wide screen is there once.
 */
private inline fun spread(stage: Stage, layer: RealLayer, pieces: List<Piece>, each: (piece: Piece, x: Float, y: Float, w: Float, h: Float, flip: Boolean) -> Unit) {
    if (layer.scattered && stage.broad) {
        val k = max(stage.w / TALL, stage.h / PANEL)
        for (p in pieces) each(p, (stage.w - TALL * k) / 2f, (stage.h - PANEL * k) / 2f, TALL * k, PANEL * k, false)
        return
    }
    val wide = layer.across
    val again = if (wide == PANEL && stage.broad) stage.panels else 1
    val k = if (again > 1) stage.grown else max(1f, stage.w / wide)
    // Set down beside itself, each layer starts somewhere else, so that they don't all turn over in the same place.
    val from = if (again > 1) layer.from else 0f
    val left = (stage.w - wide * again * k) / 2f - from * wide * k
    for (p in pieces) for (i in 0 until again + (if (from > 0f) 1 else 0)) {
        val turned = i % 2 == 1
        val x = if (turned) wide - p.x - p.w else p.x
        each(p, left + (i * wide + x) * k, p.y * k, p.w * k, p.w * p.tall * k, p.flip != turned)
    }
}

/** What [draw] draws on the stage, small and blurred: about twelve dp of it. */
private fun softened(stage: Stage, draw: (Canvas) -> Unit): ImageBitmap {
    val w = (stage.w * SOFT).roundToInt()
    val h = (stage.h * SOFT).roundToInt()
    // Four times the size first, and then halved twice: taken straight down, what's fine in it comes out as noise.
    var b = Bitmap.createBitmap(w * 4, h * 4, Bitmap.Config.ARGB_8888)
    Canvas(b).apply { sized(w * 4 / stage.w, h * 4 / stage.h) }.also(draw)
    repeat(2) { b = Bitmap.createScaledBitmap(b, b.width / 2, b.height / 2, true) }
    val px = IntArray(w * h)
    b.getPixels(px, 0, w, 0, 0, w, h)
    val a = FloatArray(w * h * 4)
    for (i in px.indices) {
        val v = px[i]
        val k = (v ushr 24) / 255f
        a[i * 4] = (v ushr 24).toFloat(); a[i * 4 + 1] = (v shr 16 and 255) * k; a[i * 4 + 2] = (v shr 8 and 255) * k; a[i * 4 + 3] = (v and 255) * k
    }
    repeat(3) { blurLine(a, w, h, 1, w); blurLine(a, h, w, w, 1) }
    for (i in px.indices) {
        val k = if (a[i * 4] > 0.5f) 255f / a[i * 4] else 0f
        fun at(j: Int) = (a[i * 4 + j] * k).roundToInt().coerceIn(0, 255)
        px[i] = (a[i * 4].roundToInt().coerceIn(0, 255) shl 24) or (at(1) shl 16) or (at(2) shl 8) or at(3)
    }
    val out = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
    out.setPixels(px, 0, w, 0, 0, w, h)
    return out.asImageBitmap()
}

/** One pass of a blur along lines [n] long, [step] apart in the line and [next] from one line to the one after. */
private fun blurLine(a: FloatArray, n: Int, lines: Int, step: Int, next: Int) {
    val line = FloatArray(n)
    for (l in 0 until lines) for (j in 0 until 4) {
        fun at(i: Int) = (l * next + i * step) * 4 + j
        for (i in 0 until n) line[i] = a[at(i)]
        var sum = line[0] * 2f + line[min(1, n - 1)]
        for (i in 0 until n) {
            a[at(i)] = sum / 3f
            sum += line[min(n - 1, i + 2)] - line[max(0, i - 1)]
        }
    }
}

// ---- Showing ----

/** The way the layers go to a new tab: off quickly, and a long settling. */
private val Glide = CubicBezierEasing(0.2f, 0.9f, 0.25f, 1f)

/**
 * The picture, behind everything else on the screen. [tab] is the one that's
 * open. [still]: it's out of sight (the player's over it), or it's to keep
 * still, and nothing in it runs.
 */
@Composable
internal fun Scenery(state: SceneryState, wish: Wish, tab: Int, bare: Color, moving: Boolean, still: Boolean) {
    val context = LocalContext.current
    val density = LocalDensity.current.density
    val status = with(LocalDensity.current) { WindowInsets.statusBars.asPaddingValues().calculateTopPadding().toPx() }
    var size by remember { mutableStateOf(IntSize.Zero) }
    SideEffect { state.bare = bare }
    LaunchedEffect(wish, size, density, status) {
        if (size.width == 0 || size.height == 0) return@LaunchedEffect
        state.stand = paintStand(context, wish, size, density, clear = status + 116f * density, title = 238f * density)
    }
    val first = remember { tab }
    LaunchedEffect(tab, moving) {
        if (tab == first && state.place.value == 0f || !moving) state.place.snapTo(tab.toFloat())
        else state.place.animateTo(tab.toFloat(), tween(800, easing = Glide))
    }
    // Every page's blur reads it too: under what the page itself has.
    val watched = state.hazes.fold(Modifier as Modifier) { m, haze -> m.hazeSource(haze, zIndex = -1f) }
    Box(
        Modifier
            .fillMaxSize()
            .onSizeChanged { size = it }
            .onGloballyPositioned { state.frame = it }
            .then(watched)
            // Only Material Glass has glass in a page to look at it.
            .liquidBackdrop(if (LocalLiquid.current != null) state.backdrop.also { it.ground = bare } else null)
    ) {
        Crossfade(targetState = state.stand, animationSpec = tween(420), label = "scenery") { stand ->
            if (stand != null) Standing(state, stand, tab, moving && !still)
        }
    }
}

@Composable
private fun Standing(state: SceneryState, stand: Stand, tab: Int, running: Boolean) {
    // A cloud goes a dp in three seconds. Eight looks a second is plenty.
    val clock = rememberFrameClock(running && stand.slabs.any { it.drift > 0f }, fps = 8)
    val storm = if (stand.falls?.bolts == true) rememberStorm(stand, tab, running) else null
    SideEffect { state.storm = storm }
    Box(Modifier.fillMaxSize().drawBehind { ground(state, stand, size) }) {
        stand.slabs.forEach { slab ->
            Box(
                Modifier
                    .fillMaxSize()
                    .graphicsLayer {
                        val adrift = if (slab.drift == 0f) 0f else slab.drift * sin(clock.value / slab.slow * Math.PI.toFloat())
                        translationX = (stand.shift(slab, state.place.value) + adrift) * stand.unit
                    }
                    .drawBehind {
                        slab.bits.forEach { bit(it, stand) }
                        if (storm != null) {
                            if (slab.bolts) storm.bolt?.let { bit(it, stand, storm.bright) }
                            if (slab.lit.isNotEmpty() && storm.lit > 0f) slab.lit.forEach { bit(it, stand, storm.lit) }
                        }
                    }
            )
        }
        stand.falls?.let { Falling(it, stand, tab, running) }
        if (storm != null) Box(Modifier.fillMaxSize().drawBehind { if (storm.flash > 0f) drawRect(Flash, alpha = storm.flash) })
    }
}

private fun DrawScope.ground(state: SceneryState, stand: Stand, size: Size) {
    if (stand.ground == null) drawRect(state.bare, size = size) else drawRect(Brush.verticalGradient(stand.ground, endY = size.height), size = size)
}

/** The stage's own place on the screen: the spare at its left is off the edge. */
private fun DrawScope.bit(b: Bit, stand: Stand, strength: Float = 1f) {
    val unit = stand.unit
    val x = (b.x - stand.spare) * unit
    val y = b.y * unit
    val to = IntSize((b.w * unit).roundToInt(), (b.h * unit).roundToInt())
    if (b.flip) scale(-1f, 1f, pivot = Offset(x + to.width / 2f, y)) { translate(x, y) { drawImage(b.art, dstSize = to, alpha = b.alpha * strength, filterQuality = FilterQuality.Low) } }
    else translate(x, y) { drawImage(b.art, dstSize = to, alpha = b.alpha * strength, filterQuality = FilterQuality.Low) }
}

/**
 * What's behind [at] (this element's corner, where the picture's own is 0),
 * blurred. For a card that lets the picture through: it clips.
 */
internal fun DrawScope.frost(state: SceneryState, at: Offset) {
    val stand = state.stand ?: return
    translate(-at.x, -at.y) {
        ground(state, stand, Size(stand.size.width.toFloat(), stand.size.height.toFloat()))
        val to = IntSize((stand.wide * stand.unit).roundToInt(), stand.size.height)
        stand.slabs.forEach { slab ->
            val soft = slab.soft ?: return@forEach
            val x = (stand.shift(slab, state.place.value) - stand.spare) * stand.unit
            drawImage(soft, dstOffset = IntOffset(x.roundToInt(), 0), dstSize = to, filterQuality = FilterQuality.Low)
        }
        val flash = state.storm?.flash ?: 0f
        if (flash > 0f) drawRect(Flash, size = Size(stand.size.width.toFloat(), stand.size.height.toFloat()), alpha = flash)
    }
}

private val Flash = Color(0xFFC3D9FF)

// ---- Lightning ----

/** A bolt coming down, and how much light there is from it. */
@Stable
internal class Storm {
    var bolt by mutableStateOf<Bit?>(null)
    val time = Animatable(1f)
    var last = 0L

    val bright: Float get() = flicker(time.value * 1300f / 760f, BOLT)
    val lit: Float get() = flicker(time.value, LIT)
    val flash: Float get() = flicker(time.value * 1300f / 1100f, FLASH)
}

private val BOLT = floatArrayOf(0f, 0f, .05f, 1f, .16f, .35f, .24f, 1f, .42f, .7f, 1f, 0f)
private val LIT = floatArrayOf(0f, 0f, .05f, .95f, .15f, .3f, .22f, 1f, 1f, 0f)
private val FLASH = floatArrayOf(0f, 0f, .05f, .16f, .15f, .04f, .22f, .12f, 1f, 0f)

private val Out = CubicBezierEasing(0f, 0f, 0.58f, 1f)

/** Along [keys], which are pairs: when, and how much. */
private fun flicker(t: Float, keys: FloatArray): Float {
    if (t <= 0f || t >= 1f) return 0f
    val p = Out.transform(t)
    var i = 0
    while (i + 3 < keys.size && p > keys[i + 2]) i += 2
    val from = keys[i]
    val to = keys[i + 2]
    return keys[i + 1] + (keys[i + 3] - keys[i + 1]) * ((p - from) / (to - from)).coerceIn(0f, 1f)
}

/** Lightning now and then, and as often as not when the tab changes. */
@Composable
private fun rememberStorm(stand: Stand, tab: Int, running: Boolean): Storm {
    val context = LocalContext.current
    val storm = remember(stand) { Storm() }
    val arts = remember(stand) { mutableStateOf<List<Pair<ImageBitmap, Float>>>(emptyList()) }
    LaunchedEffect(stand) {
        arts.value = withContext(Dispatchers.IO) {
            Bolts.map { (res, tall) -> BitmapFactory.decodeResource(context.resources, res, BitmapFactory.Options().apply { inScaled = false }).kept() to tall }
        }
    }
    suspend fun strike() {
        val (art, tall) = arts.value.randomOrNull() ?: return
        storm.last = System.nanoTime()
        val w = 190f * (0.8f + Random.nextFloat() * 0.3f)
        storm.bolt = Bit(art, 60f + Random.nextFloat() * max(1f, stand.wide - 120f - w * 0.6f), 70f, w, w * tall, flip = Random.nextBoolean())
        storm.time.snapTo(0f)
        storm.time.animateTo(1f, tween(1300, easing = LinearEasing))
        storm.bolt = null
    }
    LaunchedEffect(storm, running) {
        if (!running) {
            storm.time.snapTo(1f)
            return@LaunchedEffect
        }
        delay(2_600)
        while (true) {
            if (System.nanoTime() - storm.last > 5_000_000_000L) strike()
            delay(7_000 + Random.nextLong(6_000))
        }
    }
    val before = remember { intArrayOf(tab) }
    val on by rememberUpdatedState(running)
    LaunchedEffect(tab) {
        if (tab == before[0]) return@LaunchedEffect
        before[0] = tab
        if (on && System.nanoTime() - storm.last > 3_500_000_000L) strike()
    }
    return storm
}

// ---- What falls ----

/** Rain, snow or stars, and how far the rain leans. */
internal class Falls(val kind: Kind, val slant: Float, val real: Boolean, val bolts: Boolean) {
    enum class Kind { RAIN, SNOW, STARS }
}

private fun fallsOf(wish: Wish): Falls? = if (wish.background != Background.WEATHER) null else when (wish.sky) {
    Sky.RAIN -> Falls(Falls.Kind.RAIN, if (wish.real) 0.24f else 0.26f, wish.real, bolts = false)
    Sky.STORM -> Falls(Falls.Kind.RAIN, if (wish.real) 0.34f else 0.42f, wish.real, bolts = wish.real)
    Sky.SNOW, Sky.SNOWY_NIGHT -> Falls(Falls.Kind.SNOW, 0f, wish.real, bolts = false)
    // The drawn night has its stars drawn in it.
    Sky.NIGHT -> if (wish.real) Falls(Falls.Kind.STARS, 0f, true, bolts = false) else null
    else -> null
}

/**
 * Drops, flakes and stars, drawn again every frame, and only as many as the
 * screen is wide. In a layer of its own, so that a frame of rain draws the
 * rain again and nothing else.
 */
@Composable
private fun Falling(falls: Falls, stand: Stand, tab: Int, running: Boolean) {
    val wide = stand.wide - stand.spare * 2f
    val tv = stand.spare == 0f
    val field = remember(stand) { Field(falls, wide, stand.unit, most = if (tv) TV_MOST else 99f) }
    val frame = remember { mutableLongStateOf(0L) }
    val before = remember { intArrayOf(tab) }
    LaunchedEffect(tab) {
        // The air it falls through goes with the page.
        if (tab != before[0]) field.gust = -(if (tab > before[0]) 1f else -1f) * (0.8f + abs(tab - before[0]) * 0.28f)
        before[0] = tab
    }
    LaunchedEffect(field, running) {
        if (!running) return@LaunchedEffect
        // Sixty a second at the most, and twenty for stars, which only shimmer. A TV's box has half as much to give.
        val gap = if (falls.kind == Falls.Kind.STARS) 42L else if (tv) 28L else 12L
        var last = withFrameNanos { it }
        while (true) {
            delay(gap)
            withFrameNanos { now ->
                field.step(min(0.05f, (now - last) / 1_000_000_000f))
                last = now
                frame.longValue = now
            }
        }
    }
    Box(
        Modifier
            .fillMaxSize()
            .graphicsLayer { }
            .drawBehind {
                frame.longValue
                field.draw(drawContext.canvas.nativeCanvas)
            }
    )
}

/** The page's own drops, in the picture's units from the screen's left edge. */
private class Field(
    private val falls: Falls, private val wide: Float, private val unit: Float,
    /** How many phones' worth of them there may be, however wide the screen. */
    most: Float = 99f
) {
    /** How hard a change of tab is still blowing, and which way. */
    var gust = 0f
    private var time = 0f

    private class Drop(
        /** How near: 0 is far off. */
        val near: Int, var x: Float, var y: Float,
        /** How fast, how long and how wide, or for a flake how big, and how strong. */
        val v: Float, val l: Float, val w: Float, val a: Float, val phase: Float, val beat: Float = 0f, val star: Boolean = false
    )

    private val drops: List<Drop>
    private val flakes = HashMap<Int, Bitmap>()
    private val matrix = android.graphics.Matrix()
    private val paint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG or android.graphics.Paint.FILTER_BITMAP_FLAG)
    private val box = android.graphics.RectF()

    init {
        val r = Rng(77)
        val share = max(1f, wide / 411f).coerceAtMost(most)
        val made = ArrayList<Drop>()
        fun add(n: Int, near: Int, make: (Float, Float, Float) -> Drop) = repeat((n * share).roundToInt()) { made += make(r.of(-30f, wide + 30f), r.to(TALL), r.to(TURN)) }
        fun rain(n: Int, near: Int, v0: Float, v1: Float, l0: Float, l1: Float, w: Float, a: Float) = add(n, near) { x, y, p -> Drop(near, x, y, r.of(v0, v1), r.of(l0, l1), w, a, p) }
        fun snow(n: Int, near: Int, v0: Float, v1: Float, w0: Float, w1: Float, a: Float, star: Boolean = false) = add(n, near) { x, y, p -> Drop(near, x, y, r.of(v0, v1), 0f, r.of(w0, w1), a, p, star = star) }
        when (falls.kind) {
            Falls.Kind.RAIN -> if (falls.real) {
                rain(66, 0, 430f, 540f, 9f, 15f, 1.1f, 0.26f); rain(38, 1, 640f, 780f, 18f, 28f, 1.7f, 0.42f); rain(15, 2, 900f, 1080f, 32f, 48f, 2.6f, 0.58f)
            } else {
                rain(52, 0, 230f, 280f, 12f, 12f, 1.6f, 0.4f); rain(34, 1, 330f, 390f, 19f, 19f, 2.3f, 0.6f); rain(18, 2, 450f, 520f, 27f, 27f, 3.2f, 0.8f)
            }
            Falls.Kind.SNOW -> if (falls.real) {
                snow(120, 0, 13f, 22f, 0.9f, 1.7f, 0.85f); snow(52, 1, 24f, 36f, 1.7f, 3f, 0.95f); snow(13, 2, 42f, 58f, 4f, 8f, 0.72f)
            } else {
                snow(80, 0, 13f, 20f, 1.2f, 2f, 1f); snow(20, 1, 20f, 28f, 4f, 6f, 0.72f, star = true); snow(9, 2, 32f, 42f, 7f, 11f, 0.94f, star = true)
            }
            Falls.Kind.STARS -> add(26, 0) { x, y, p -> Drop(0, x, y * 0.8f, 0f, 0f, r.of(1.1f, 2.3f), r.of(0.5f, 1f), p, beat = r.of(0.5f, 1.5f)) }
        }
        // Clear of the title, and of the moon.
        if (falls.kind == Falls.Kind.STARS) made.removeAll { (it.y < 122f && it.x < 246f) || kotlin.math.hypot(it.x - (wide - 73f), it.y - 104f) < 50f }
        drops = made
    }

    fun step(dt: Float) {
        time += dt
        gust *= kotlin.math.exp(-dt * 2.1f)
        if (falls.kind == Falls.Kind.STARS) return
        for (d in drops) {
            val push = gust * PUSH[d.near]
            d.y += d.v * dt
            d.x += (if (falls.kind == Falls.Kind.RAIN) -falls.slant * d.v else sin(time * 0.7f + d.phase) * SWAY[d.near]) * dt + push * dt
            if (d.y > TALL + 14f) {
                d.y = -50f
                d.x = Random.nextFloat() * (wide + 109f) - 20f
            }
            if (d.x < -40f) d.x += wide + 79f
            if (d.x > wide + 39f) d.x -= wide + 79f
        }
    }

    fun draw(c: android.graphics.Canvas) {
        c.save()
        c.sized(unit, unit)
        for (d in drops) when (falls.kind) {
            Falls.Kind.STARS -> dot(c, d.x, d.y, d.w * 1.6f, d.a * (0.45f + 0.55f * sin(time * d.beat + d.phase).let { it * it }))
            Falls.Kind.SNOW -> if (d.star) flake(c, d) else dot(c, d.x, d.y, d.w * 1.3f, d.a)
            Falls.Kind.RAIN -> {
                val lean = falls.slant - gust * PUSH[d.near] / d.v
                if (falls.real) {
                    // A streak that's brighter at its foot, leaning the way it falls.
                    matrix.setValues(floatArrayOf(d.w * 2f / STREAK.width, -lean * d.l / STREAK.height, d.x - d.w, 0f, d.l / STREAK.height, d.y, 0f, 0f, 1f))
                    paint.alpha = (d.a * 255f).roundToInt()
                    c.drawBitmap(STREAK, matrix, paint)
                } else {
                    paint.color = RAINS[d.near]
                    paint.strokeWidth = d.w
                    paint.strokeCap = android.graphics.Paint.Cap.ROUND
                    c.drawLine(d.x, d.y, d.x - lean * d.l, d.y + d.l, paint)
                }
            }
        }
        c.restore()
    }

    private fun dot(c: android.graphics.Canvas, x: Float, y: Float, r: Float, a: Float) {
        paint.alpha = (a.coerceIn(0f, 1f) * 255f).roundToInt()
        box.set(x - r, y - r, x + r, y + r)
        c.drawBitmap(DOT, null, box, paint)
    }

    private fun flake(c: android.graphics.Canvas, d: Drop) {
        c.save()
        c.translate(d.x, d.y)
        c.rotate((time * 0.25f * (if (d.phase > 3f) 1f else -1f) + d.phase) * 57.29578f)
        paint.alpha = (d.a * 255f).roundToInt()
        val r = d.w * 1.3f
        box.set(-r, -r, r, r)
        // One picture for every two pixels of difference in size.
        val px = ((r * 2f * unit / 2f).roundToInt() * 2).coerceAtLeast(6)
        c.drawBitmap(flakes.getOrPut(px) { flakeOf(px) }, null, box, paint)
        c.restore()
    }

    private companion object {
        val PUSH = floatArrayOf(70f, 150f, 300f)
        val SWAY = floatArrayOf(5f, 9f, 14f)
        val RAINS = intArrayOf(inkOf("#5f86b066"), inkOf("#7fb0e099"), inkOf("#a7d2ffcc"))

        val STREAK: Bitmap by lazy {
            Bitmap.createBitmap(8, 64, Bitmap.Config.ARGB_8888).also { b ->
                Pen(Canvas(b)).fill(rampOf(0f, 0f, 0f, 64f, 0f to "#cfe4ff00", .75f to "#d8e9ffcc", 1f to "#ffffffee")) { addRoundRect(2f, 0f, 6f, 64f, 2f, 2f, android.graphics.Path.Direction.CW) }
            }
        }
        val DOT: Bitmap by lazy {
            Bitmap.createBitmap(32, 32, Bitmap.Config.ARGB_8888).also { b ->
                Pen(Canvas(b)).fill(glowOf(16f, 16f, 16f, 0f to "#ffffff", .45f to "#ffffffd8", 1f to "#ffffff00")) { addRect(0f, 0f, 32f, 32f, android.graphics.Path.Direction.CW) }
            }
        }
        /** Six arms with two pairs of barbs, drawn at about the size it's shown: shrunk from bigger, it's a cog. */
        fun flakeOf(px: Int): Bitmap = Bitmap.createBitmap(px, px, Bitmap.Config.ARGB_8888).also { b ->
            val c = Canvas(b)
            c.translate(px / 2f, px / 2f)
            c.sized(px / 2.5f, px / 2.5f)
            Pen(c).line("#7fa9d8", .15f) {
                for (i in 0 until 6) {
                    val a = i / 6f * TURN
                    val x = kotlin.math.cos(a)
                    val y = sin(a)
                    moveTo(0f, 0f)
                    lineTo(x, y)
                    for ((t, l) in listOf(.46f to .36f, .74f to .25f)) for (s in floatArrayOf(-.9f, .9f)) {
                        moveTo(x * t, y * t)
                        lineTo(x * t + kotlin.math.cos(a + s) * l, y * t + sin(a + s) * l)
                    }
                }
            }
        }
    }
}

/** [wish] as a little picture [w] by [h] pixels, for Settings to show it by. Never on the main thread. */
internal fun preview(context: Context, wish: Wish, w: Int, h: Int, bare: Color): Bitmap? = runCatching {
    val out = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
    val c = Canvas(out)
    // The upper part of a phone's screen, from wherever there's most to see.
    val k = w / 411f
    val tall = h / k
    val from = when (wish.background) {
        Background.WILDFLOWERS, Background.LOW_TIDE -> 330f
        Background.KELP_GARDEN -> 210f
        Background.TUMBLED -> 250f
        Background.WEATHER -> when (wish.sky) {
            Sky.SUNRISE -> if (wish.real) 420f else 400f
            Sky.SUNSET -> if (wish.real) 20f else 150f
            Sky.SNOW -> if (wish.real) 330f else 260f
            else -> if (wish.real) 0f else 40f
        }
        else -> 40f
    }.coerceAtMost(TALL - tall)
    c.sized(k, k)
    c.translate(-SPARE, -from)
    val stage = Stage(w = PANEL, clear = 0f, title = 0f, dark = wish.dark)
    val ground = groundOf(wish) ?: listOf(bare, bare)
    val fill = android.graphics.Paint()
    fill.shader = android.graphics.LinearGradient(0f, 0f, 0f, TALL, ground.map { it.toArgbInt() }.toIntArray(), null, android.graphics.Shader.TileMode.CLAMP)
    c.drawRect(0f, 0f, PANEL, TALL, fill)
    val pen = Pen(c)
    fun pictures(layers: List<RealLayer>) = layers.forEach { l ->
        l.pieces.forEach { p ->
            val art = BitmapFactory.decodeResource(context.resources, p.res, BitmapFactory.Options().apply { inScaled = false; inSampleSize = 2 })
            pen.picture(art, p.x, p.y, p.w, p.w * p.tall, p.alpha, p.flip)
        }
        if (l.bolts) BitmapFactory.decodeResource(context.resources, Bolts[2].first, BitmapFactory.Options().apply { inScaled = false })?.let { pen.picture(it, 214f, 84f, 176f, 176f * Bolts[2].second) }
    }
    when {
        wish.background == Background.WEATHER && wish.real -> pictures(realSky(wish.sky ?: Sky.CLEAR, stage.broad))
        wish.background in Shore -> pictures(shoreOf(wish, stage.broad))
        else -> {
            val scene = Lemonish[wish.background] ?: drawnSky(wish.sky ?: Sky.CLEAR)
            for (i in 0 until 3) scene(pen, i, stage)
        }
    }
    fallsOf(wish)?.let { falls ->
        val field = Field(falls, 411f, 1f)
        c.translate(SPARE, 0f)
        field.draw(c)
    }
    out
}.getOrNull()

// ---- On a TV ----

/** A TV's sky is as wide as four phones. Two and a bit of them's worth of rain is what its box can keep up with. */
private const val TV_MOST = 2.3f

/** How far a TV's clouds go, either way, and what they have off the screen's sides for it. */
private const val TV_DRIFT = 17f

/**
 * [wish] for a TV: one picture where a phone has three and more that slide,
 * since a TV has a fraction of a phone's memory. With [moving] (2.7.5) the
 * weather is weather there too: the clouds are on a picture of their own and
 * drift ([Split]), and what falls is left out, to fall. Without, everything is
 * on the one, and what falls is caught on its way down.
 *
 * A TV's pages are dark, and their words are white. A picture too bright for
 * white words is let down until they can be read on it, so a clear day there
 * is a clear evening.
 */
internal suspend fun paintStill(context: Context, wish: Wish, size: IntSize, moving: Boolean = false): Stand? = try {
    withContext(Dispatchers.Default) {
        val unit = size.height / TALL
        val wide = size.width / unit
        val alive = moving && wish.background == Background.WEATHER
        val split = if (alive) splitOf(wish, wide + SPARE * 2f > PANEL * 1.5f) else null
        val room = TV_DRIFT + 2f
        val art = Bitmap.createBitmap(size.width, size.height, Bitmap.Config.ARGB_8888)
        flat(context, wish, art, falls = !alive) { split == null || it < split.from }
        val clouds = if (split == null) null else Bitmap.createBitmap((size.width + room * 2f * unit).roundToInt(), size.height, Bitmap.Config.ARGB_8888).also { on ->
            flat(context, wish, on, falls = false, ground = false, from = room) { it in split.from until split.to }
        }
        val front = if (split == null || split.to >= split.count) null else Bitmap.createBitmap(size.width, size.height, Bitmap.Config.ARGB_8888).also { on ->
            flat(context, wish, on, falls = false, ground = false) { it >= split.to }
        }
        fun soft() = softened(Stage(w = wide, clear = 0f, title = 0f, dark = wish.dark)) {
            it.drawBitmap(art, null, android.graphics.RectF(0f, 0f, wide, TALL), Smooth)
            if (clouds != null) it.drawBitmap(clouds, null, android.graphics.RectF(-room, 0f, wide + room, TALL), Smooth)
            if (front != null) it.drawBitmap(front, null, android.graphics.RectF(0f, 0f, wide, TALL), Smooth)
        }
        var soft = soft()
        val down = letDown(soft.asAndroidBitmap())
        if (down != null) {
            listOfNotNull(art, clouds, front).forEach(down)
            soft = soft()
        }
        val slabs = buildList {
            add(Slab(0f, 0f, 0f, listOf(Bit(art.kept(), 0f, 0f, wide, TALL)), soft))
            if (clouds != null) add(Slab(0f, TV_DRIFT, 74f, listOf(Bit(clouds.kept(), -room, 0f, wide + room * 2f, TALL)), null))
            if (front != null) add(Slab(0f, 0f, 0f, listOf(Bit(front.kept(), 0f, 0f, wide, TALL)), null))
        }
        Stand(wish, size, null, slabs, unit, wide, if (alive) fallsOf(wish) else null, spare = 0f)
    }
} catch (e: CancellationException) {
    throw e
} catch (e: Throwable) {
    // No memory for it, or none to spare. The pages have their own ground, then.
    null
}

/** Which of a sky's layers drift on a TV: the ones [from] this one up [to] that one. The ones before are behind them, and the ones after in front. */
private class Split(val from: Int, val to: Int, val count: Int)

/** Null for a sky without a cloud that's free to: a hill in front of one would go with it. */
private fun splitOf(wish: Wish, broad: Boolean): Split? {
    val sky = wish.sky ?: Sky.CLEAR
    if (!wish.real) return when (sky) {
        Sky.CLEAR, Sky.CLOUDY, Sky.STORM -> Split(1, 3, 3)
        // In front of these are only the puddles.
        Sky.RAIN -> Split(1, 2, 3)
        Sky.NIGHT, Sky.SNOWY_NIGHT -> Split(2, 3, 3)
        Sky.SUNRISE, Sky.SUNSET, Sky.SNOW -> null
    }
    // The longest run of clouds with nothing between them, and the nearest of two as long.
    val all = realSky(sky, broad)
    var best: Split? = null
    var i = 0
    while (i < all.size) {
        if (all[i].drift <= 0f) { i++; continue }
        val from = i
        while (i < all.size && all[i].drift > 0f) i++
        if (i - from >= (best?.let { it.to - it.from } ?: 0)) best = Split(from, i, all.size)
    }
    return best
}

/**
 * Keeps [state]'s picture the one that's [wish]ed for on a TV's screen of
 * [size], and none when that's null. Apart from where it's shown: a page that
 * has a cover of its own comes and goes, and the picture is still there after.
 */
@Composable
internal fun KeepStill(state: SceneryState, wish: Wish?, size: IntSize, moving: Boolean = false) {
    val context = LocalContext.current
    val made = remember { arrayOf<Boolean?>(null) }
    LaunchedEffect(wish, size, moving) {
        if (wish == null) state.stand = null
        else if (size.width > 0 && size.height > 0 && (made[0] != moving || state.stand?.let { it.wish == wish && it.size == size } != true)) {
            state.stand = paintStill(context, wish, size, moving)
            made[0] = moving
        }
    }
}

/** The picture, on a TV. While it's [running] its weather moves; the rest of it is drawn once, and one gives way to another. */
@Composable
internal fun StillScenery(state: SceneryState, running: Boolean = false) {
    Box(Modifier.fillMaxSize().onGloballyPositioned { state.frame = it }) {
        Crossfade(targetState = state.stand, animationSpec = tween(520), label = "still") { stand ->
            if (stand != null) TvStanding(state, stand, running)
        }
    }
}

@Composable
private fun TvStanding(state: SceneryState, stand: Stand, running: Boolean) {
    val clock = rememberFrameClock(running && stand.slabs.any { it.drift > 0f }, fps = 10)
    val storm = if (stand.falls?.bolts == true) rememberStorm(stand, tab = 0, running) else null
    SideEffect { state.storm = storm }
    Box(Modifier.fillMaxSize()) {
        stand.slabs.forEach { slab ->
            Box(
                Modifier
                    .fillMaxSize()
                    .graphicsLayer { translationX = if (slab.drift == 0f) 0f else slab.drift * sin(clock.value / slab.slow * Math.PI.toFloat()) * stand.unit }
                    .drawBehind {
                        // Behind the clouds, and in front of the sky.
                        if (slab.drift > 0f) storm?.bolt?.let { bit(it, stand, storm.bright) }
                        slab.bits.forEach { bit(it, stand) }
                    }
            )
        }
        stand.falls?.let { Falling(it, stand, 0, running) }
        if (storm != null) Box(Modifier.fillMaxSize().drawBehind { if (storm.flash > 0f) drawRect(Flash, alpha = storm.flash) })
    }
}

/** [wish] as a TV has it, [size] small, for its Settings to show it by. */
internal suspend fun stillTile(context: Context, wish: Wish, size: IntSize): ImageBitmap? = paintStill(context, wish, size)?.slabs?.firstOrNull()?.bits?.firstOrNull()?.art

/**
 * [wish] onto [art], as a TV's screen shows it: the whole height of the stage,
 * and as much of its width as there's room for, starting [from] units off the
 * screen's left. [which] of its layers go on it.
 */
private fun flat(context: Context, wish: Wish, art: Bitmap, falls: Boolean, ground: Boolean = true, from: Float = 0f, which: (Int) -> Boolean) {
    val unit = art.height / TALL
    val across = art.width / unit
    val wide = across - from * 2f
    val stage = Stage(w = wide + SPARE * 2f, clear = 0f, title = 0f, dark = wish.dark)
    val c = Canvas(art)
    c.sized(unit, unit)
    if (ground) groundOf(wish)?.let { colors ->
        val fill = android.graphics.Paint()
        fill.shader = android.graphics.LinearGradient(0f, 0f, 0f, TALL, colors.map { it.toArgbInt() }.toIntArray(), null, android.graphics.Shader.TileMode.CLAMP)
        c.drawRect(0f, 0f, across, TALL, fill)
    }
    val pen = Pen(c)
    c.translate(from - SPARE, 0f)
    // One at a time, no bigger than they'll be drawn, and let go of before the next.
    fun pictures(layers: List<RealLayer>) = layers.forEachIndexed { n, l ->
        if (!which(n)) return@forEachIndexed
        l.pieces.groupBy { it.res to it.half }.forEach { (which, pieces) ->
            val res = which.first
            val room = pieces.maxOf { it.w } * unit
            val read = BitmapFactory.Options().apply { inScaled = false; inJustDecodeBounds = true }
            BitmapFactory.decodeResource(context.resources, res, read)
            read.inSampleSize = max(1, Integer.highestOneBit((read.outWidth / room).toInt().coerceAtLeast(1)))
            read.inJustDecodeBounds = false
            val piece = BitmapFactory.decodeResource(context.resources, res, read)?.laid(pieces[0], l, stage) ?: return@forEach
            spread(stage, l, pieces) { p, x, y, w, h, flip -> pen.picture(piece, x, y, w, h, p.alpha, flip) }
            piece.recycle()
        }
        if (l.bolts && falls) BitmapFactory.decodeResource(context.resources, Bolts[2].first, BitmapFactory.Options().apply { inScaled = false })
            ?.let { pen.picture(it, stage.w * 0.66f, 70f, 230f, 230f * Bolts[2].second) }
    }
    when {
        wish.background == Background.WEATHER && wish.real -> pictures(realSky(wish.sky ?: Sky.CLEAR, stage.broad))
        wish.background in Shore -> pictures(shoreOf(wish, stage.broad))
        else -> {
            val scene = Lemonish[wish.background] ?: drawnSky(wish.sky ?: Sky.CLEAR)
            for (i in 0 until 3) if (which(i)) scene(pen, i, stage)
        }
    }
    if (falls) fallsOf(wish)?.let {
        c.translate(SPARE, 0f)
        Field(it, wide, 1f).draw(c)
    }
}

/** White words on a picture this bright still have four and a half to one. */
private const val BRIGHTEST = 0.17f

/**
 * What takes the light out of a picture until white words can stand on it,
 * going by its [soft] copy. The way a day goes: what's bright comes down to
 * dusk, what was already deep gets deeper, and blue goes last. Null if it's
 * dark enough as it is.
 */
private fun letDown(soft: Bitmap): ((Bitmap) -> Unit)? {
    val px = IntArray(soft.width * soft.height)
    soft.getPixels(px, 0, soft.width, 0, 0, soft.width, soft.height)
    val light = FloatArray(px.size) { i -> Color(px[i]).let { (0.2126f * it.red.pow(2.2f) + 0.7152f * it.green.pow(2.2f) + 0.0722f * it.blue.pow(2.2f)) * it.alpha } }
    light.sort()
    val bright = light[(light.size * 0.96f).toInt().coerceAtMost(light.size - 1)]
    if (bright <= BRIGHTEST) return null
    val top = BRIGHTEST.pow(1f / 2.2f)
    val was = bright.pow(1f / 2.2f)
    fun down(share: Float) = IntArray(256) { v -> (255f * (top * (1f + share)) * (v / 255f / was).pow(DUSK)).roundToInt().coerceIn(0, 255) }
    val r = down(-0.05f)
    val g = down(0f)
    val b = down(0.16f)
    return { art ->
        val line = IntArray(art.width)
        for (y in 0 until art.height) {
            art.getPixels(line, 0, art.width, 0, y, art.width, 1)
            for (x in line.indices) {
                val v = line[x]
                line[x] = (v and 0xff000000.toInt()) or (r[v shr 16 and 255] shl 16) or (g[v shr 8 and 255] shl 8) or b[v and 255]
            }
            art.setPixels(line, 0, art.width, 0, y, art.width, 1)
        }
    }
}

private const val DUSK = 1.45f

private fun Color.toArgbInt(): Int = android.graphics.Color.argb((alpha * 255f).roundToInt(), (red * 255f).roundToInt(), (green * 255f).roundToInt(), (blue * 255f).roundToInt())
