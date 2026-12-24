package com.glasscast.app.tv

import com.glasscast.app.data.art
import android.os.Build
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Stable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.graphics.BlurEffect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathMeasure
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.drawscope.ContentDrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.node.DrawModifierNode
import androidx.compose.ui.node.GlobalPositionAwareModifierNode
import androidx.compose.ui.node.ModifierNodeElement
import androidx.compose.ui.node.invalidateDraw
import androidx.compose.ui.node.requireGraphicsContext
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import com.glasscast.app.data.Episode
import com.glasscast.app.data.Feed
import com.glasscast.app.ui.Artwork
import com.glasscast.app.ui.ArtworkColors
import com.glasscast.app.ui.CookieShape
import com.glasscast.app.ui.Icon
import com.glasscast.app.ui.chromeBar
import com.glasscast.app.ui.chromeButton
import com.glasscast.app.ui.cookiePath
import com.glasscast.app.ui.liquid.GlassTones
import com.glasscast.app.ui.liquid.LiquidBackdrop
import com.glasscast.app.ui.liquid.LocalLiquid
import com.glasscast.app.ui.liquid.drawTonePiece
import com.glasscast.app.ui.liquid.smooth
import com.glasscast.app.ui.scenery.LocalScenery
import com.glasscast.app.ui.scenery.SceneryState
import com.glasscast.app.ui.scenery.StillScenery
import com.glasscast.app.ui.scenery.frost
import com.glasscast.app.ui.tr
import kotlinx.coroutines.launch
import kotlin.math.ceil
import kotlin.math.roundToInt

/*
 * The rail (2.7.5: a file of its own, and made over to open smoothly).
 *
 * Opening it used to cost a Streamer everything it had. Its width was read
 * where the whole shell is composed, so every page, card and row was gone
 * through again for each step of it; every word in it was measured again at
 * each width, to find where to cut it off; and Material Glass bent and blurred
 * the page behind it afresh each time, at full size.
 *
 * Now nothing is composed for it at all. How far open it is ([TvRailState]) is
 * read while laying out and drawing the rail, and nowhere else. Its words are
 * there from the start, as long as they'll be, and come up out of nothing.
 * And what's behind the glass is blurred once, small, as it starts to open:
 * the page stands still for as long as the rail is.
 */
@Stable
internal class TvRailState {
    /** The remote's in it. */
    var focused by mutableStateOf(false)
    private val way = Animatable(0f)
    private val over by derivedStateOf { focused || way.value > 0.001f }

    /** How far open it is, to be read while laying out or drawing. */
    val open: () -> Float = { way.value }

    /** Whether there's any of it over the page. (Changes twice, and not at every step of the way.) */
    val live: () -> Boolean = { over }

    /** Opens or closes, whichever the remote wants by now. */
    suspend fun follow() {
        val to = focused
        way.animateTo(if (to) 1f else 0f, spring(dampingRatio = if (to) 0.86f else 1f, stiffness = if (to) 460f else 620f, visibilityThreshold = 0.002f))
    }
}

/** [content] with its backdrops standing still while the remote's in the rail, or [otherwise] says so. Only what listens is gone through again. */
@Composable
internal fun TvMoves(rail: TvRailState, otherwise: () -> Boolean, content: @Composable () -> Unit) {
    CompositionLocalProvider(LocalTvBackdropMoving provides (otherwise() && !rail.focused), content = content)
}

/** The weather outside, moving while there's nothing else to do. */
@Composable
internal fun TvMovingScenery(scenery: SceneryState) = StillScenery(scenery, running = LocalTvBackdropMoving.current)

private val RailRest = TvSpacing.railCollapsed - 24.dp
private val RailOpen = TvSpacing.railExpanded - 24.dp

/** The rail itself, over the page's left edge. */
@OptIn(ExperimentalComposeUiApi::class)
@Composable
internal fun TvRail(
    rail: TvRailState,
    tab: TvTab,
    colors: ArtworkColors,
    episode: Episode?,
    feed: Feed?,
    isPlaying: Boolean,
    progress: () -> Float,
    updateWaiting: Boolean,
    /** Material Glass: the page it opens over. */
    under: LiquidBackdrop?,
    /** The stop for the page that's up. */
    stop: FocusRequester,
    onStray: () -> FocusRequester,
    /** Right was pressed: back to the page. */
    onLeave: () -> Unit,
    onPlaying: () -> Unit,
    onPick: (TvTab) -> Unit
) {
    val scope = rememberCoroutineScope()
    val sea = com.glasscast.app.ui.seaglass.LocalSea.current != null
    val bar = LocalLiquid.current?.flipped
    // The rail is the phone tab bar's counterpart: a floating panel in the
    // cover's hue, a step darker than the page.
    val surface by animateColorAsState(if (sea) tvPanelColor(colors) else colors.chromeBar, tween(600), label = "railSurface")
    val accent by animateColorAsState(colors.chromeButton, tween(600), label = "railAccent")
    val tones = tvRailTones(accent)
    Box(Modifier.fillMaxHeight()) {
        Column(
            Modifier
                .align(Alignment.CenterStart)
                .padding(start = 16.dp)
                .railWide(rail.open, snaps = sea)
                // Material Glass: the phone's bar, stood on end, and light
                // where the page is dark as the phone's is.
                .then(
                    if (bar != null) Modifier.railGlass(under, LocalScenery.current, bar.container, rail.open)
                    else Modifier.railCard(surface, rail.open)
                )
                // Left from the page comes in at the page that's up, wherever
                // the remote was. Focus that Android hands over because what
                // had it is gone doesn't come in at all (see between).
                .focusProperties {
                    enter = { way ->
                        when (way) {
                            FocusDirection.Left -> stop
                            FocusDirection.Up, FocusDirection.Down -> onStray()
                            else -> FocusRequester.Default
                        }
                    }
                }
                .focusGroup()
                .onFocusChanged { state ->
                    if (rail.focused != state.hasFocus) {
                        rail.focused = state.hasFocus
                        scope.launch { rail.follow() }
                    }
                }
                // Right always leads back to the page. requestFocus() doesn't
                // say whether focus moved — only that the target exists — so
                // this checks that the rail actually let go. If it didn't,
                // the key isn't consumed and the ordinary move to the right
                // gets its turn. (Consuming it regardless was the trap: on
                // a show opened from Search or Discover, right did nothing.)
                .onPreviewKeyEvent { e ->
                    if (e.type == KeyEventType.KeyDown && e.key == Key.DirectionRight) {
                        onLeave()
                        !rail.focused
                    } else {
                        false
                    }
                }
                .padding(vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            // Nothing playing, no Playing entry — a stop that opens an
            // empty screen is worse than one that isn't there.
            if (episode != null) {
                TvRailNowPlaying(
                    artworkUrl = episode.art(feed),
                    title = episode.title,
                    show = feed?.title.orEmpty(),
                    isPlaying = isPlaying,
                    progress = progress,
                    open = rail.open,
                    accent = accent,
                    glass = tones,
                    onClick = onPlaying
                )
                Box(
                    Modifier
                        .padding(horizontal = 22.dp, vertical = 4.dp)
                        .fillMaxWidth()
                        .height(1.dp)
                        .background(bar?.onContainer?.copy(alpha = 0.16f) ?: Color.White.copy(alpha = 0.10f))
                )
            }

            TvTab.entries.forEach { entry ->
                if (entry == TvTab.PLAYING) return@forEach
                TvRailItem(
                    label = entry.label,
                    icon = entry.icon,
                    badge = entry == TvTab.SETTINGS && updateWaiting,
                    selected = tab == entry,
                    open = rail.open,
                    accent = accent,
                    glass = tones,
                    modifier = if (entry == tab) Modifier.focusRequester(stop) else Modifier,
                    onClick = { onPick(entry) }
                )
            }
        }
    }
}

/** As wide as it is by now. [snaps] for Sea Glass, whose pebbles take a moment to make at each new size: it's as wide as it will be at once, and shown a little at a time ([railCard]). */
private fun Modifier.railWide(open: () -> Float, snaps: Boolean): Modifier = layout { measurable, constraints ->
    val o = open()
    val w = (RailRest + (RailOpen - RailRest) * (if (snaps) (if (o > 0f) 1f else 0f) else o)).roundToPx().coerceAtLeast(1)
    val it = measurable.measure(constraints.copy(minWidth = w, maxWidth = w))
    layout(w, it.height) { it.place(0, 0) }
}

/** The other looks' card, as much of it as is out. */
private fun Modifier.railCard(color: Color, open: () -> Float): Modifier = this
    .graphicsLayer {
        clip = true
        shape = RailShape((RailRest + (RailOpen - RailRest) * open()).toPx(), 32.dp.toPx())
    }
    .background(color.copy(alpha = 0.96f))

private data class RailShape(val wide: Float, val corner: Float) : Shape {
    override fun createOutline(size: androidx.compose.ui.geometry.Size, layoutDirection: androidx.compose.ui.unit.LayoutDirection, density: androidx.compose.ui.unit.Density) =
        Outline.Rounded(RoundRect(0f, 0f, minOf(wide, size.width), size.height, CornerRadius(corner)))
}

/**
 * Something said beside a symbol: laid out once, as long as it'll be, and
 * taking up no room, so the rail can open over it without measuring it again.
 */
private fun Modifier.railWords(wide: Dp, open: () -> Float): Modifier = this
    .layout { measurable, _ ->
        val it = measurable.measure(Constraints(maxWidth = wide.roundToPx()))
        layout(0, 0) {
            it.placeWithLayer(0, -it.height / 2) {
                val o = smooth(0.18f, 0.92f, open())
                alpha = o
                translationX = -14.dp.toPx() * (1f - o)
            }
        }
    }
    // The symbol says it already, to anyone listening.
    .clearAndSetSemantics {}

/** A rail stop: the icon at rest, the icon and its label while the rail is open. */
@Composable
internal fun TvRailItem(
    label: String,
    icon: ImageVector,
    badge: Boolean = false,
    selected: Boolean,
    /** How far open the rail is. */
    open: () -> Float,
    accent: Color,
    /** The rail's tones ([tvRailTones]). */
    glass: GlassTones?,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    TvGlass(
        accent = accent,
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 8.dp),
        // The current tab is filled, and focus is a ring round a piece of the
        // rail's own, so the two never look alike.
        filled = selected,
        bare = true,
        focusLights = false,
        recipe = com.glasscast.app.ui.seaglass.GlassRecipe.Quiet,
        seed = glassSeed(label),
        // The ring says it; the rail has no room to grow into. Sea Glass has no ring.
        grow = if (glass != null) 1f else 1.03f,
        glass = glass,
        onClick = onClick
    ) { ink ->
        Row(
            Modifier
                .fillMaxWidth()
                .padding(horizontal = 9.dp, vertical = 11.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(Modifier.size(34.dp), contentAlignment = Alignment.Center) {
                Icon(imageVector = icon, contentDescription = label, tint = ink, modifier = Modifier.size(24.dp))
                if (badge) {
                    Box(
                        Modifier
                            .align(Alignment.TopEnd)
                            .size(9.dp)
                            .clip(CircleShape)
                            .background(accent)
                    )
                }
            }
            Text(
                text = label,
                style = MaterialTheme.typography.titleSmall,
                color = ink,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(start = 14.dp).railWords(RailOpen - 82.dp, open)
            )
        }
    }
}

/**
 * The phone's bubble, in the rail: the cover in the scalloped cookie shape,
 * with a progress ring tracing its outline. Open, it adds the title and show.
 *
 * The ring reads `progress` inside the draw lambda only, and its path and
 * PathMeasure are built once per size in drawWithCache — so the 0.4s position
 * tick redraws one small ring and recomposes nothing. It doesn't spin as the
 * phone's does: a perpetual animation would keep every browse screen
 * redrawing at 60fps for decoration.
 */
@Composable
internal fun TvRailNowPlaying(
    artworkUrl: String,
    title: String,
    show: String,
    isPlaying: Boolean,
    progress: () -> Float,
    /** How far open the rail is. */
    open: () -> Float,
    accent: Color,
    /** The rail's tones ([tvRailTones]). */
    glass: GlassTones?,
    onClick: () -> Unit
) = TvGlass(
    accent = accent,
    modifier = Modifier.fillMaxWidth().padding(horizontal = 6.dp),
    bare = true,
    focusLights = false,
    recipe = com.glasscast.app.ui.seaglass.GlassRecipe.Quiet,
    corner = 0.86f,
    grow = 1f,
    glass = glass,
    onClick = onClick
) {
    Row(Modifier.fillMaxWidth().padding(horizontal = 4.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
        // Sea Glass: the phone's pebble bubble, held still, the line tracing
        // the pebble's edge.
        val sea = com.glasscast.app.ui.seaglass.LocalSea.current != null
        // Material Glass: the phone's seven-sided cookie, held still, the
        // time along its edge.
        val seven = tvLiquid()
        val line = glass?.primary?.takeIf { seven } ?: accent
        val track = glass?.onContainer?.copy(alpha = 0.20f) ?: Color.White.copy(alpha = 0.18f)
        Box(
            Modifier
                .size(48.dp)
                .drawWithCache {
                    val strokePx = 3.dp.toPx()
                    val outline = if (sea) {
                        Path().also {
                            com.glasscast.app.ui.seaBubbleOutline(
                                it, size.width - strokePx, size.height - strokePx, density,
                                e = 1f, cornerDp = 0f, turn = 0f
                            )
                            it.translate(Offset(strokePx / 2f, strokePx / 2f))
                        }
                    } else if (seven) {
                        Path().also {
                            com.glasscast.app.ui.cookie7Path(it, size.width / 2f, size.height / 2f, size.minDimension / 2f, inset = strokePx / 2f)
                        }
                    } else {
                        cookiePath(size.width, size.height, inset = strokePx / 2f)
                    }
                    outline.close()
                    val measure = PathMeasure().apply { setPath(outline, true) }
                    val length = measure.length
                    val stroke = Stroke(width = strokePx, cap = StrokeCap.Round)
                    val arc = Path()
                    onDrawWithContent {
                        drawContent()
                        drawPath(outline, track, style = stroke)
                        val fraction = progress().coerceIn(0f, 1f)
                        if (fraction > 0f) {
                            arc.reset()
                            measure.getSegment(0f, length * fraction, arc, true)
                            drawPath(arc, line, style = stroke)
                        }
                    }
                }
        ) {
            Box(
                Modifier
                    .padding(6.dp)
                    .fillMaxSize()
                    .clip(if (sea) SeaBubbleShape else if (seven) Cookie7 else CookieShape())
            ) {
                Artwork(url = artworkUrl, sizeDp = 48.dp, corner = 0.dp, fill = true)
            }
        }
        Column(Modifier.padding(start = 10.dp).railWords(RailOpen - 88.dp, open)) {
            Text(
                text = if (isPlaying) tr("Now playing") else tr("Paused"),
                style = MaterialTheme.typography.labelSmall,
                color = line,
                maxLines = 1
            )
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall,
                color = glass?.onContainer ?: Color.White,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = show,
                style = MaterialTheme.typography.bodySmall,
                color = glass?.onContainer?.copy(alpha = 0.78f) ?: Color.White.copy(alpha = 0.65f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

/** The phone's bubble's outline: Material's seven-sided cookie, held still. */
private val Cookie7: Shape = object : Shape {
    override fun createOutline(
        size: androidx.compose.ui.geometry.Size,
        layoutDirection: androidx.compose.ui.unit.LayoutDirection,
        density: androidx.compose.ui.unit.Density
    ) = Outline.Generic(
        Path().also {
            com.glasscast.app.ui.cookie7Path(it, size.width / 2f, size.height / 2f, size.minDimension / 2f)
            it.close()
        }
    )
}

// ------------------------------------------------------------- its glass

/** How small the page behind it is blurred: next to nothing to do, and nobody can tell from what's blurred. */
private const val RAIL_SCALE = 0.25f

/**
 * Material Glass's rail: a piece of the bar's own color, with what's behind
 * it blurred. That's the picture behind the pages, if they have one, and once
 * it's open the page itself ([under]), taken once.
 */
private fun Modifier.railGlass(under: LiquidBackdrop?, scenery: SceneryState?, color: Color, open: () -> Float): Modifier =
    this.then(RailGlassElement(under, scenery, color, open)).clip(RoundedCornerShape(34.dp))

private data class RailGlassElement(val under: LiquidBackdrop?, val scenery: SceneryState?, val color: Color, val open: () -> Float) : ModifierNodeElement<RailGlassNode>() {
    override fun create() = RailGlassNode(under, scenery, color, open)
    override fun update(node: RailGlassNode) {
        node.under = under
        node.scenery = scenery
        node.color = color
        node.open = open
        node.invalidateDraw()
    }
}

private class RailGlassNode(var under: LiquidBackdrop?, var scenery: SceneryState?, var color: Color, var open: () -> Float) :
    Modifier.Node(), DrawModifierNode, GlobalPositionAwareModifierNode {
    private val shape = Path()
    private var inScenery = Offset.Zero
    private var inRoot = Offset.Zero
    private var small: GraphicsLayer? = null
    /** The page it was taken from. */
    private var takenFrom: GraphicsLayer? = null
    private var taken = IntSize.Zero

    override fun onGloballyPositioned(coordinates: LayoutCoordinates) {
        val root = coordinates.positionInRoot()
        val frame = scenery?.frame?.takeIf { it.isAttached }
        val here = frame?.localPositionOf(coordinates, Offset.Zero) ?: Offset.Zero
        if (root != inRoot || here != inScenery) {
            inRoot = root
            inScenery = here
            invalidateDraw()
        }
    }

    override fun ContentDrawScope.draw() {
        val o = open()
        val cut = RoundRect(0f, 0f, size.width, size.height, CornerRadius(minOf(34.dp.toPx(), size.minDimension / 2f)))
        shape.reset()
        shape.addRoundRect(cut)
        clipPath(shape) {
            scenery?.let { frost(it, inScenery) }
            if (o > 0f) this@draw.page()?.let {
                it.alpha = smooth(0f, 0.30f, o)
                scale(1f / RAIL_SCALE, pivot = Offset.Zero) { drawLayer(it) }
            } else takenFrom = null
        }
        drawTonePiece(cut, color.copy(alpha = 0.60f), soft = true)
        drawContent()
    }

    /** The page behind all of it that there'll be, small and blurred. */
    private fun ContentDrawScope.page(): GraphicsLayer? {
        val from = under?.takeIf { it.ready } ?: return null
        val page = from.layer?.takeUnless { it.isReleased } ?: return null
        val all = IntSize(ceil(RailOpen.toPx() * RAIL_SCALE).toInt() + 1, ceil(size.height * RAIL_SCALE).toInt() + 1)
        val it = small?.takeUnless { it.isReleased } ?: requireGraphicsContext().createGraphicsLayer().also { made ->
            small = made
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) (11.dp.toPx() * RAIL_SCALE).let { made.renderEffect = BlurEffect(it, it, TileMode.Clamp) }
        }
        if (takenFrom !== page || taken != all) {
            takenFrom = page
            taken = all
            it.record(all) {
                drawRect(from.ground)
                scale(RAIL_SCALE, pivot = Offset.Zero) {
                    from.under?.layer?.takeUnless { u -> u.isReleased }?.let { u ->
                        translate(from.under!!.origin.x - inRoot.x, from.under!!.origin.y - inRoot.y) { drawLayer(u) }
                    }
                    translate(from.origin.x - inRoot.x, from.origin.y - inRoot.y) { drawLayer(page) }
                }
            }
        }
        return it
    }

    override fun onDetach() {
        small?.let { runCatching { requireGraphicsContext().releaseGraphicsLayer(it) } }
        small = null
        takenFrom = null
    }
}
