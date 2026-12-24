package com.glasscast.app.ui

import com.glasscast.app.data.art
import androidx.compose.material.icons.filled.History
import androidx.compose.animation.core.spring
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.ui.zIndex
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.foundation.interaction.collectIsDraggedAsState
import androidx.compose.material.icons.filled.DragHandle
import androidx.compose.ui.geometry.Offset
import android.content.Context
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.wrapContentSize
import com.glasscast.app.ui.liquid.clear
import com.glasscast.app.ui.liquid.filled
import com.glasscast.app.ui.liquid.tonePiece
import com.glasscast.app.ui.liquid.tray
import com.glasscast.app.ui.liquid.liquidGlass
import com.glasscast.app.ui.liquid.quiet
import com.glasscast.app.ui.liquid.tile
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.AllInclusive
import androidx.compose.material.icons.filled.Bedtime
import androidx.compose.material.icons.filled.DeleteOutline
import com.glasscast.app.ui.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.ui.draw.drawBehind
import androidx.compose.foundation.border
import com.glasscast.app.ui.seaglass.seaGlass
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.glasscast.app.data.DownloadEntry
import com.glasscast.app.data.DownloadState
import com.glasscast.app.data.Episode
import com.glasscast.app.data.Feed
import com.glasscast.app.player.SleepTimer
import kotlin.math.roundToInt
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.TextButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.runtime.rememberCoroutineScope
import kotlinx.coroutines.launch
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.geometry.RoundRect
import com.glasscast.app.ui.liquid.meltGlass
import androidx.compose.foundation.layout.widthIn
import androidx.compose.runtime.setValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.ui.focus.focusRequester
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.BookmarkAdd
import androidx.compose.material.icons.outlined.BookmarkBorder
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.ui.layout.layout

enum class PanelTab { UP_NEXT, INFO, BOOKMARKS, SPEED, TIMER }

/** Height of the panel's header — also the collapsed strip, since they're one surface. */
val PanelHeaderHeight: Dp = 80.dp

/*
 * The panel's text color: white on the dark panel of the Original look, ink
 * on Sea Glass's paper. Provided by PlayerPanel to everything inside it.
 */
private val LocalPanelInk = androidx.compose.runtime.staticCompositionLocalOf { Color.White }

/** The panel's ink, for pages drawn inside it (the transcript reader). */
internal val panelInk: Color
    @Composable @androidx.compose.runtime.ReadOnlyComposable get() = LocalPanelInk.current
private val Ink: Color
    @Composable @androidx.compose.runtime.ReadOnlyComposable get() = LocalPanelInk.current
private val InkDim: Color
    @Composable @androidx.compose.runtime.ReadOnlyComposable get() = LocalPanelInk.current.copy(alpha = 0.62f)

/**
 * The pull-up panel: Up Next, episode info, speed and the sleep timer, inside
 * the player rather than in sheets laid over it.
 *
 * One surface in two states. Collapsed, its header is the strip along the
 * player's foot; pulled up, that same header rides to the top and the body
 * comes into view below it.
 *
 * **Opaque, in the cover's hue.** The first version was a translucent dark
 * layer over the artwork, and the artwork showed straight through it — faces
 * and cover type behind the queue, which is what made it look broken. It's a
 * solid surface now, the cover's own hue at a fixed dark lightness, so it
 * belongs to the episode and still reads cleanly. And it renders under a full
 * dark color scheme rather than a patched copy of the app's, so nothing in it
 * can pick up a light-theme color — which is why light mode looked worse.
 */
@Composable
fun PlayerPanel(
    expand: Float,
    tab: PanelTab,
    art: String,
    upNextCount: Int,
    bookmarkCount: Int,
    speed: Float,
    timerArmed: Boolean,
    surface: Color,
    accent: Color,
    /** The text color: white on the Original look's dark panel, ink on Sea Glass's paper. */
    ink: Color = Color.White,
    /** Sea Glass: the cover's glass, for the capsule of buttons. */
    glass: com.glasscast.app.ui.seaglass.Pigment? = null,
    /** Liquid Glass: the player's picture, for the panel to be glass over. */
    glassBackdrop: com.glasscast.app.ui.liquid.LiquidBackdrop? = null,
    /** Material Glass: the strip's own colors at rest, the opposite of the page's, as the tab bar's are. */
    barTones: com.glasscast.app.ui.liquid.GlassTones? = null,
    onTab: (PanelTab) -> Unit,
    /** It's being pulled up from this one: that's the page to come up. */
    onPick: (PanelTab) -> Unit,
    onDrag: (Float) -> Unit,
    onDragEnd: (Float) -> Unit,
    modifier: Modifier = Modifier,
    body: @Composable (PanelTab) -> Unit
) {
    androidx.compose.runtime.CompositionLocalProvider(LocalPanelInk provides (glassBackdrop?.tones?.onContainer ?: ink)) {
        if (glassBackdrop != null) {
            LiquidPanelContent(expand, tab, upNextCount, bookmarkCount, speed, timerArmed, accent, glassBackdrop, barTones ?: glassBackdrop.tones, onTab, onPick, onDrag, onDragEnd, modifier, body)
        } else {
            PanelContent(expand, tab, art, upNextCount, bookmarkCount, speed, timerArmed, surface, accent, glass, onTab, onPick, onDrag, onDragEnd, modifier, body)
        }
    }
}

/**
 * What a tab is called, in the room its buttons leave: in smaller letters when
 * it takes that to show all of it, as it does in some languages, and cut short
 * only where even that isn't enough and it has no shorter name. [room] is what
 * there'll be once the panel is open, for a title whose room grows with it:
 * the letters don't.
 */
@Composable
private fun PanelName(shown: PanelTab?, style: androidx.compose.ui.text.TextStyle, room: Dp = Dp.Unspecified) {
    val measurer = androidx.compose.ui.text.rememberTextMeasurer()
    val long = panelTitle(shown)
    val short = if (shown == PanelTab.TIMER) tr("Timer") else long
    fun wide(name: String) = measurer.measure(name, style, softWrap = false, maxLines = 1).size.width
    val needs = androidx.compose.runtime.remember(long, short, style, measurer) { wide(long) to wide(short) }
    androidx.compose.foundation.layout.BoxWithConstraints {
        val has = if (room == Dp.Unspecified) constraints.maxWidth.toFloat() else with(androidx.compose.ui.platform.LocalDensity.current) { room.toPx() }
        val whole = needs.first * SmallestName <= has
        val need = if (whole) needs.first else needs.second
        // A hair less than all of it: letters don't get narrower quite as evenly as numbers do.
        val k = if (need <= has) 1f else (has * 0.985f / need).coerceIn(SmallestName, 1f)
        Text(
            text = if (whole) long else short,
            style = if (k == 1f) style else style.copy(fontSize = style.fontSize * k),
            color = Ink,
            maxLines = 1,
            softWrap = false,
            overflow = TextOverflow.Ellipsis
        )
    }
}

private const val SmallestName = 0.76f

/** The panel's title for a tab, and the line under it. */
@Composable
private fun panelTitle(shown: PanelTab?): String = when (shown) {
    PanelTab.INFO -> tr("Transcript")
    PanelTab.BOOKMARKS -> tr("Bookmarks")
    PanelTab.SPEED -> tr("Speed & sound")
    PanelTab.TIMER -> tr("Sleep timer")
    else -> tr("Playing Next")
}

@Composable
private fun panelSubtitle(shown: PanelTab?, upNextCount: Int, bookmarkCount: Int, speed: Float, timerArmed: Boolean): String = when {
    shown == PanelTab.INFO -> tr("Chapters and notes")
    shown == PanelTab.BOOKMARKS -> when (bookmarkCount) {
        0 -> tr("No bookmarks")
        1 -> tr("1 bookmark")
        else -> tr("{0} bookmarks", bookmarkCount)
    }
    shown == PanelTab.SPEED -> formatSpeed(speed)
    shown == PanelTab.TIMER -> if (timerArmed) tr("Running") else tr("Off")
    upNextCount == 0 -> tr("Nothing queued")
    upNextCount == 1 -> tr("1 episode")
    else -> tr("{0} episodes", upNextCount)
}

/**
 * Material Glass's panel. At rest it's a capsule of glass floating over the
 * foot of the player, the five buttons spread along it. Pulled up, the
 * capsule grows out to the edges and up into a sheet of the same glass, the
 * buttons gather to the right and the tab's title comes in at the left. It
 * refracts the player's picture ([backdrop]) all the way, so the cover's
 * color carries on through it.
 */
@Composable
private fun LiquidPanelContent(
    expand: Float,
    tab: PanelTab,
    upNextCount: Int,
    bookmarkCount: Int,
    speed: Float,
    timerArmed: Boolean,
    accent: Color,
    backdrop: com.glasscast.app.ui.liquid.LiquidBackdrop,
    barTones: com.glasscast.app.ui.liquid.GlassTones,
    onTab: (PanelTab) -> Unit,
    onPick: (PanelTab) -> Unit,
    onDrag: (Float) -> Unit,
    onDragEnd: (Float) -> Unit,
    modifier: Modifier,
    body: @Composable (PanelTab) -> Unit
) {
    val e = expand.coerceIn(0f, 1f)
    val open = e > 0.5f
    // At rest it's a bar, and stands off the page as the tab bar does (dark
    // on a light page, pale on a dark one). Opening, it turns into a page of
    // the player's own light or dark, so reading in bed isn't a bright sheet.
    // The glass turns all the way; what's written on it turns in the middle
    // of that, quickly, so it's never long the same gray as the glass.
    val turned = com.glasscast.app.ui.liquid.smooth(0.06f, 0.62f, e)
    val glassTones = com.glasscast.app.ui.liquid.mixTones(barTones, backdrop.tones, turned)
    val panelInk = androidx.compose.ui.graphics.lerp(barTones.onContainer, backdrop.tones.onContainer, com.glasscast.app.ui.liquid.smooth(0.36f, 0.64f, turned))
    // The capsule: in from the sides and off the top edge at rest, the
    // height of the header strip less its margins.
    val capsule = PanelHeaderHeight - 14.dp
    val drop = rememberRailDrop(PanelTabs.size, if (e > 0.02f) tab.ordinal else -1)
    val density = androidx.compose.ui.platform.LocalDensity.current
    androidx.compose.foundation.layout.BoxWithConstraints(modifier) {
        val inset = 12.dp * (1f - e)
        val top = 6.dp * (1f - e)
        val shapeH = capsule + (maxHeight - capsule) * e
        val shape = RoundedCornerShape(34.dp)
        // Pulled up, it's as wide as the screen exactly, so both its top
        // corners are whole, and only that top edge catches the light: down
        // the screen's sides it read as stray white lines. (It used to reach
        // past the sides to hide them, and took most of each corner with it.)
        // It does reach past the foot.
        Box(
            Modifier
                .offset(inset, top)
                // Allowed past the panel's bounds, at the foot.
                .wrapContentSize(Alignment.TopStart, unbounded = true)
                .size(maxWidth - inset * 2, shapeH + 24.dp * e)
                .panelShadow(34.dp) { 0.16f + 0.24f * (e * 3f).coerceIn(0f, 1f) }
                .liquidGlass(
                    backdrop,
                    // A bar of the usual glass at rest; pulled up it's a page of
                    // text, so it gathers body and blur on the way.
                    remember(e, glassTones, com.glasscast.app.ui.liquid.GlassFinish.liquid) {
                        val rest = com.glasscast.app.ui.liquid.LiquidMaterial.bar(glassTones)
                        val slab = com.glasscast.app.ui.liquid.LiquidMaterial.slab(glassTones)
                        rest.copy(
                            ink = barTones.onContainer, inkTo = backdrop.tones.onContainer, turned = turned,
                            dusk = (if (barTones.dark) 1f - turned else 0f) + (if (backdrop.tones.dark) turned else 0f),
                            tint = androidx.compose.ui.graphics.lerp(rest.tint, slab.tint, e),
                            strength = rest.strength + (slab.strength - rest.strength) * e,
                            // A page of it bends at the top edge only a little.
                            bend = com.glasscast.app.ui.liquid.GlassFinish.Bend * (1f - 0.75f * e),
                            blur = com.glasscast.app.ui.liquid.GlassFinish.barBlur.let { it + ((slab.blur ?: it) - it) * e },
                            finish = e,
                            shadow = false
                        )
                    },
                    corner = 34.dp,
                    dark = glassTones.dark,
                    sheet = e
                )
        )
        Column(
            Modifier
                .offset(inset, top)
                .size(maxWidth - inset * 2, maxHeight - top)
                .clip(shape)
                // The panel owns every touch that lands on it.
                .pointerInput(Unit) {}
        ) {
            Column(
                Modifier
                    .fillMaxWidth()
                    .height(capsule)
                    .railTouch(
                        drop, with(density) { PanelEdge.toPx() }, with(density) { PanelSlot.toPx() },
                        open = if (open) tab.ordinal else -1,
                        onPick = { onPick(PanelTabs[it]) }, onChoose = { onTab(PanelTabs[it]) },
                        onDrag = onDrag, onDragEnd = onDragEnd
                    ),
                // Just the row, in the middle of the capsule. There was a
                // handle over it, which said what the glass already does and
                // pushed the symbols 5dp below the middle.
                verticalArrangement = Arrangement.Center
            ) {
                androidx.compose.runtime.CompositionLocalProvider(LocalPanelInk provides panelInk) {
                androidx.compose.foundation.layout.BoxWithConstraints(
                    Modifier
                        .fillMaxWidth()
                        .height(44.dp)
                        .padding(horizontal = 10.dp)
                ) {
                    // Spread along the capsule at rest; gathered into a
                    // pill at the right once it's open.
                    val packed = 46.dp * 5 + 8.dp
                    val rowW = maxWidth + (packed - maxWidth) * e
                    val titleShown = ((e - 0.35f) / 0.5f).coerceIn(0f, 1f)
                    val titleRoom = maxWidth - packed - 18.dp
                    if (titleShown > 0f) {
                        Column(
                            Modifier
                                .align(Alignment.CenterStart)
                                .width((maxWidth - rowW - 10.dp).coerceAtLeast(0.dp))
                                .padding(start = 8.dp)
                                .graphicsLayer { alpha = titleShown }
                        ) {
                            val shown = if (open) tab else null
                            PanelName(shown, MaterialTheme.typography.titleMedium, room = titleRoom)
                            Text(
                                text = panelSubtitle(shown, upNextCount, bookmarkCount, speed, timerArmed),
                                style = MaterialTheme.typography.bodySmall,
                                color = InkDim,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                    // Gathered, the buttons sit in a pill of glass set into
                    // the panel. The one that's open has the drop under it.
                    Box(
                        Modifier
                            .align(Alignment.CenterEnd)
                            .width(rowW)
                            .railRow(drop)
                    ) {
                        if (e > 0.01f) {
                            Box(
                                Modifier
                                    .matchParentSize()
                                    .graphicsLayer { alpha = e }
                                    .tonePiece(glassTones.tray(), 24.dp)
                            )
                        }
                        RailSymbols(drop, glassTones, backdrop, bookmarkCount, timerArmed, onTab)
                    }
                }
                }
            }
            Box(
                Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .graphicsLayer { alpha = ((e - 0.2f) / 0.5f).coerceIn(0f, 1f) }
            ) {
                PanelColors(accent) {
                    androidx.compose.runtime.CompositionLocalProvider(LocalPanelOpen provides (e > 0.3f)) { body(tab) }
                }
            }
        }
    }
}

/** The five buttons at the head of the panel, side by side. */
private val PanelTabsWidth = 246.dp

@Composable
private fun PanelContent(
    expand: Float,
    tab: PanelTab,
    art: String,
    upNextCount: Int,
    bookmarkCount: Int,
    speed: Float,
    timerArmed: Boolean,
    surface: Color,
    accent: Color,
    glass: com.glasscast.app.ui.seaglass.Pigment?,
    onTab: (PanelTab) -> Unit,
    onPick: (PanelTab) -> Unit,
    onDrag: (Float) -> Unit,
    onDragEnd: (Float) -> Unit,
    modifier: Modifier,
    body: @Composable (PanelTab) -> Unit
) {
    val shape = RoundedCornerShape(topStart = 30.dp, topEnd = 30.dp)
    val open = expand > 0.5f
    val tokens = com.glasscast.app.ui.seaglass.LocalSea.current
    val drop = rememberRailDrop(PanelTabs.size, if (expand > 0.02f) tab.ordinal else -1)
    val density = androidx.compose.ui.platform.LocalDensity.current

    Column(
        modifier
            // Sea Glass: a sheet of paper laid over the page, its edge
            // lifted by a soft shadow above it and a hairline.
            .then(
                if (tokens != null) {
                    Modifier.drawBehind {
                        val lift = 14.dp.toPx()
                        drawRect(
                            brush = androidx.compose.ui.graphics.Brush.verticalGradient(
                                0f to Color.Transparent,
                                1f to Color.Black.copy(alpha = if (tokens.dark) 0.28f else 0.06f),
                                startY = -lift,
                                endY = 30.dp.toPx()
                            ),
                            topLeft = androidx.compose.ui.geometry.Offset(0f, -lift),
                            size = androidx.compose.ui.geometry.Size(size.width, lift + 30.dp.toPx())
                        )
                    }
                } else {
                    Modifier
                }
            )
            // Original (2.3): it casts a shadow up over the
            // player as it's pulled up.
            .then(if (tokens == null) Modifier.panelShadow(30.dp) { 0.5f * (expand * 3f).coerceIn(0f, 1f) } else Modifier)
            .clip(shape)
            .background(surface)
            .then(if (tokens != null) Modifier.border(0.75.dp, tokens.hairline, shape) else Modifier)
            // The panel owns every touch that lands on it.
            .pointerInput(Unit) {}
    ) {
        // ---- header: the strip when collapsed, the title bar when open ----
        Column(
            Modifier
                .fillMaxWidth()
                .height(PanelHeaderHeight)
                .railTouch(
                    drop, with(density) { PanelEdge.toPx() }, with(density) { PanelSlot.toPx() },
                    open = if (open) tab.ordinal else -1,
                    onPick = { onPick(PanelTabs[it]) }, onChoose = { onTab(PanelTabs[it]) },
                    onDrag = onDrag, onDragEnd = onDragEnd
                )
                .padding(top = 8.dp)
        ) {
            Box(
                Modifier
                    .align(Alignment.CenterHorizontally)
                    .size(width = 36.dp, height = 4.dp)
                    .clip(CircleShape)
                    .background(Ink.copy(alpha = 0.34f))
            )
            Spacer(Modifier.height(12.dp))
            /*
             * At rest it's the five buttons, across the whole width. Pulled up,
             * they draw in to the right and what's open gets its name beside
             * them. (The name used to be there from the start, with the cover,
             * in the room the buttons left: "Playing …".)
             */
            Box(
                Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp),
                contentAlignment = Alignment.CenterStart
            ) {
                val named = com.glasscast.app.ui.liquid.smooth(0.30f, 0.85f, expand)
                AnimatedContent(
                    targetState = if (open) tab else null,
                    transitionSpec = { fadeIn(tween(160)) togetherWith fadeOut(tween(120)) },
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 6.dp, end = PanelTabsWidth + 12.dp)
                        .graphicsLayer {
                            alpha = named
                            translationX = (1f - named) * -14.dp.toPx()
                        },
                    label = "panelTitle"
                ) { shown ->
                    Column {
                        PanelName(shown, if (tokens != null) com.glasscast.app.ui.seaglass.rowTitleStyle() else MaterialTheme.typography.titleMedium)
                        Text(
                            text = panelSubtitle(shown, upNextCount, bookmarkCount, speed, timerArmed),
                            style = MaterialTheme.typography.bodySmall,
                            color = InkDim,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                // On glass, the icons take the glass's ink.
                val onCapsule = if (tokens != null && glass != null) glass.ink else Ink
                // The button pill, with speed and timer joining Up Next and
                // info. Each opens the panel on its own tab, and the one that's
                // open has the drop under it (RailDrop).
                Row(
                    Modifier
                        .align(Alignment.CenterEnd)
                        .layout { measurable, constraints ->
                            val own = PanelTabsWidth.toPx()
                            val w = (constraints.maxWidth + (own - constraints.maxWidth) * com.glasscast.app.ui.liquid.smooth(0.05f, 0.80f, expand)).roundToInt()
                            val p = measurable.measure(constraints.copy(minWidth = w, maxWidth = w))
                            layout(w, p.height) { p.place(0, 0) }
                        }
                        .railRow(drop)
                        .then(
                            if (tokens != null && glass != null) {
                                Modifier.seaGlass(
                                    pigment = glass,
                                    recipe = com.glasscast.app.ui.seaglass.GlassRecipe.Quiet,
                                    seed = 17,
                                    dark = tokens.dark
                                )
                            } else {
                                Modifier
                                    .clip(RoundedCornerShape(24.dp))
                                    .background(Ink.copy(alpha = 0.10f))
                            }
                        )
                        .then(railMark(drop, glass, onCapsule))
                        .padding(PanelEdge),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    androidx.compose.runtime.CompositionLocalProvider(
                        LocalPanelInk provides onCapsule,
                        com.glasscast.app.ui.seaglass.LocalSeaTint provides glass
                    ) {
                    PanelTabButton(drop, PanelTab.UP_NEXT, { onTab(PanelTab.UP_NEXT) }) {
                        Icon(OwnGlyphs.UpNext, tr("Up Next"), Modifier.size(20.dp), tint = Ink)
                    }
                    PanelTabButton(drop, PanelTab.INFO, { onTab(PanelTab.INFO) }) {
                        TranscriptGlyph(tint = Ink, size = 21.dp, contentDescription = tr("Transcript"))
                    }
                    PanelTabButton(drop, PanelTab.BOOKMARKS, { onTab(PanelTab.BOOKMARKS) }) {
                        Icon(
                            if (bookmarkCount > 0) Icons.Filled.Bookmark else Icons.Outlined.BookmarkBorder,
                            tr("Bookmarks"),
                            Modifier.size(21.dp),
                            tint = Ink
                        )
                    }
                    PanelTabButton(drop, PanelTab.SPEED, { onTab(PanelTab.SPEED) }) {
                        Icon(OwnGlyphs.Pulse, tr("Speed & sound"), Modifier.size(19.5.dp), tint = Ink)
                    }
                    // Lit while a timer runs, not only while its tab is open —
                    // with the accent moon, the timer's only status in the player.
                    PanelTabButton(drop, PanelTab.TIMER, { onTab(PanelTab.TIMER) }, lit = timerArmed) {
                        Icon(
                            Icons.Filled.Bedtime,
                            tr("Sleep timer"),
                            Modifier.size(18.5.dp),
                            tint = if (timerArmed && glass == null) accent else Ink
                        )
                    }
                    }
                }
            }
        }

        // ---- body ----
        Box(
            Modifier
                .fillMaxWidth()
                .weight(1f)
                .graphicsLayer { alpha = ((expand - 0.2f) / 0.5f).coerceIn(0f, 1f) }
        ) {
            PanelColors(accent) {
                androidx.compose.runtime.CompositionLocalProvider(LocalPanelOpen provides (expand > 0.3f)) { body(tab) }
            }
        }
    }
}

/** The five, in their order along the bar. */
private val PanelTabs = PanelTab.entries

/** Each of the five's own width, and what there is at the ends of the row they're in. */
private val PanelSlot = 46.dp
private val PanelEdge = 4.dp

/**
 * Material Glass's five, with the drop under them: the play button's own
 * glass, milky or clear as the finish has it. What's over the drop is in its
 * ink and what isn't in the bar's, cut at the drop's edge as it goes by, so
 * the symbols themselves never bend. (It was a lens over them in Liquid, for
 * an afternoon. It looked like a soap bubble.)
 */
@Composable
private fun androidx.compose.foundation.layout.BoxScope.RailSymbols(
    drop: RailDrop,
    tones: com.glasscast.app.ui.liquid.GlassTones,
    /** The player's picture, which the drop is glass over. */
    page: com.glasscast.app.ui.liquid.LiquidBackdrop,
    bookmarkCount: Int,
    timerArmed: Boolean,
    onTab: (PanelTab) -> Unit
) {
    val shape = remember { RailShape() }
    val path = remember { androidx.compose.ui.graphics.Path() }
    fun androidx.compose.ui.graphics.drawscope.DrawScope.traced(): Boolean {
        if (drop.there.value <= 0.01f) return false
        shape.pose(drop, wide = 44f, high = 36f, grown = 6f) { railSpot(it, drop.count, size.width / density, PanelEdge.value, PanelSlot.value) }
        shape.trace(path, size.height / 2f, density)
        return true
    }
    @Composable
    fun Symbols(asButtons: Boolean) {
        PanelTabs.forEach { tab ->
            RailButton(drop, tab, tones, if (asButtons) ({ onTab(tab) }) else null, lit = tab == PanelTab.TIMER && timerArmed) {
                // The second time round it's only paint.
                fun said(name: String) = name.takeIf { asButtons }
                when (tab) {
                    PanelTab.UP_NEXT -> Icon(OwnGlyphs.UpNext, said(tr("Up Next")), Modifier.size(22.dp), tint = Ink)
                    PanelTab.INFO -> TranscriptGlyph(tint = Ink, size = 23.dp, contentDescription = said(tr("Transcript")))
                    PanelTab.BOOKMARKS -> Icon(
                        if (bookmarkCount > 0) Icons.Filled.Bookmark else Icons.Outlined.BookmarkBorder,
                        said(tr("Bookmarks")), Modifier.size(23.dp), tint = Ink
                    )
                    PanelTab.SPEED -> Icon(OwnGlyphs.Pulse, said(tr("Speed & sound")), Modifier.size(21.5.dp), tint = Ink)
                    PanelTab.TIMER -> Icon(Icons.Filled.Bedtime, said(tr("Sleep timer")), Modifier.size(20.dp), tint = Ink)
                }
            }
        }
    }
    Box(
        Modifier
            .matchParentSize()
            .meltGlass(page, tones.dark, blur = com.glasscast.app.ui.liquid.GlassFinish.buttonBlur, shadow = false) {
                if (!it.traced()) return@meltGlass
                calm = 2f
                finish = 1f
                shape.glass(this, 0f, it.size.height / 2f / it.density, tones.filled(), com.glasscast.app.ui.liquid.GlassFinish.Filled, tones.onPrimary)
            }
    )
    Row(
        Modifier
            .fillMaxWidth()
            .drawWithContent {
                if (!traced()) drawContent()
                else clipPath(path, androidx.compose.ui.graphics.ClipOp.Difference) { this@drawWithContent.drawContent() }
            }
            .padding(PanelEdge),
        horizontalArrangement = Arrangement.SpaceBetween
    ) { Symbols(asButtons = true) }
    Row(
        Modifier
            .matchParentSize()
            .drawWithContent { if (traced()) clipPath(path) { this@drawWithContent.drawContent() } }
            .padding(PanelEdge)
            .clearAndSetSemantics { },
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        androidx.compose.runtime.CompositionLocalProvider(LocalPanelInk provides tones.onPrimary) { Symbols(asButtons = false) }
    }
}

/** One of the five: its symbol, bigger while the drop is held over it. */
@Composable
private fun RailButton(
    drop: RailDrop,
    tab: PanelTab,
    glass: com.glasscast.app.ui.liquid.GlassTones,
    onClick: (() -> Unit)?,
    /** It has a mark of its own, whatever's open: the timer, while one's running. */
    lit: Boolean = false,
    content: @Composable () -> Unit
) {
    val interaction = remember { androidx.compose.foundation.interaction.MutableInteractionSource() }
    if (onClick != null) FeltTaps(interaction)
    val i = tab.ordinal
    Box(
        Modifier
            .size(width = PanelSlot, height = 40.dp)
            .then(if (onClick != null) Modifier.clickable(interactionSource = interaction, indication = null, onClick = onClick) else Modifier),
        contentAlignment = Alignment.Center
    ) {
        if (lit && onClick != null) Box(
            Modifier
                .size(width = 44.dp, height = 36.dp)
                .tonePiece(glass.filled(), 18.dp)
        )
        Box(
            Modifier.graphicsLayer {
                val k = 1f + 0.24f * drop.under(i) * drop.lift.value
                scaleX = k
                scaleY = k
            },
            contentAlignment = Alignment.Center
        ) {
            if (lit) androidx.compose.runtime.CompositionLocalProvider(LocalPanelInk provides glass.onPrimary) { content() } else content()
        }
    }
}

@Composable
private fun PanelTabButton(
    drop: RailDrop,
    tab: PanelTab,
    onClick: () -> Unit,
    /** It has a mark of its own, whatever's open: the timer, while one's running. */
    lit: Boolean = false,
    content: @Composable () -> Unit
) {
    val i = tab.ordinal
    val lifted = Modifier.graphicsLayer {
        val k = 1f + 0.16f * drop.under(i) * drop.lift.value
        scaleX = k
        scaleY = k
    }
    // Sea Glass: no rectangle of ripple on a pebble. The button gives a
    // little under the finger, and the open tab is a small, clearer pebble
    // set into the capsule.
    val tokens = com.glasscast.app.ui.seaglass.LocalSea.current
    val tint = com.glasscast.app.ui.seaglass.LocalSeaTint.current
    if (tokens != null && tint != null) {
        val interaction = remember { androidx.compose.foundation.interaction.MutableInteractionSource() }
        val pressed by interaction.collectIsPressedAsState()
        val squash by androidx.compose.animation.core.animateFloatAsState(
            targetValue = if (pressed) 0.86f else 1f,
            animationSpec = androidx.compose.animation.core.spring(dampingRatio = 0.8f, stiffness = 700f),
            label = "panelTabPress"
        )
        val pebble = railPebble(tint, tokens.dark)
        Box(
            Modifier
                .size(width = 46.dp, height = 40.dp)
                .graphicsLayer {
                    scaleX = squash
                    scaleY = squash
                }
                .clickable(interactionSource = interaction, indication = null, onClick = onClick),
            contentAlignment = Alignment.Center
        ) {
            if (lit) {
                Box(
                    Modifier
                        .size(width = 42.dp, height = 34.dp)
                        .graphicsLayer { alpha = 1f - drop.under(i) }
                        .seaGlass(
                            pigment = pebble,
                            recipe = com.glasscast.app.ui.seaglass.GlassRecipe.Pebble,
                            seed = 23,
                            dark = tokens.dark,
                            ground = false
                        )
                )
            }
            Box(lifted) { content() }
        }
        return
    }
    // Original: the pill's own curve, a step in from it. Squarer corners ran
    // into the pill's round end at the first button and the last. The drop is
    // what answers a press here. (There was a ripple as well: slide away, and
    // it was a second circle, staying behind.)
    val interaction = remember { androidx.compose.foundation.interaction.MutableInteractionSource() }
    FeltTaps(interaction)
    Box(
        Modifier
            .size(width = 46.dp, height = 40.dp)
            .clip(RoundedCornerShape(percent = 50))
            .background(if (lit) Ink.copy(alpha = 0.18f) else Color.Transparent)
            .clickable(interactionSource = interaction, indication = null, onClick = onClick),
        contentAlignment = Alignment.Center
    ) { Box(lifted) { content() } }
}

/** Sea Glass's pebble for the one that's open: clearer than the capsule it's in. */
@Composable
private fun railPebble(tint: com.glasscast.app.ui.seaglass.Pigment, dark: Boolean) = remember(tint, dark) {
    com.glasscast.app.ui.seaglass.Pigment(
        body = androidx.compose.ui.graphics.lerp(tint.edge, Color.White, if (dark) 0.1f else 0.45f),
        edge = Color.White,
        ink = tint.ink
    )
}

/** The drop in the other two looks: a pebble in Sea Glass, which moves as one, and in Original a flat one that melts along. */
@Composable
private fun railMark(drop: RailDrop, glass: com.glasscast.app.ui.seaglass.Pigment?, ink: Color): Modifier {
    val shape = remember { RailShape() }
    val path = remember { androidx.compose.ui.graphics.Path() }
    val tokens = com.glasscast.app.ui.seaglass.LocalSea.current
    val pebble = if (tokens != null && glass != null) railPebble(glass, tokens.dark) else null
    val painter = remember { com.glasscast.app.ui.seaglass.GlassPainter(com.glasscast.app.ui.seaglass.GlassRecipe.Pebble, seed = 23) }
    return Modifier.drawBehind {
        if (drop.there.value <= 0.01f) return@drawBehind
        shape.pose(drop, wide = 42f, high = 34f, grown = 4f) { railSpot(it, drop.count, size.width / density, PanelEdge.value, PanelSlot.value) }
        val y = size.height / 2f
        if (pebble != null) {
            translate((shape.x - shape.hx) * density, y - shape.hy * density) { painter.draw(this, shape.hx * 2f * density, shape.hy * 2f * density, pebble) }
        } else {
            shape.trace(path, y, density)
            drawPath(path, ink.copy(alpha = 0.18f + 0.10f * drop.lift.value.coerceIn(0f, 1f)))
        }
    }
}

/**
 * A complete dark scheme, not a patched copy of the app's. Patching left every
 * field I didn't name at its light-theme value — which is what broke light mode.
 */
@Composable
private fun PanelColors(accent: Color, content: @Composable () -> Unit) {
    val ink = Ink
    // Ink on paper in Sea Glass: the same roles, on a light scheme.
    val dark = ink.luminance() > 0.5f
    FeltTheme(
        colorScheme = if (!dark) androidx.compose.material3.lightColorScheme(
            primary = accent,
            onPrimary = if (accent.luminance() > 0.62f) Color(0xFF101014) else Color.White,
            background = Color.Transparent,
            onBackground = ink,
            surface = Color.Transparent,
            onSurface = ink,
            onSurfaceVariant = ink.copy(alpha = 0.62f),
            surfaceVariant = ink.copy(alpha = 0.06f),
            surfaceContainer = ink.copy(alpha = 0.05f),
            surfaceContainerHigh = ink.copy(alpha = 0.08f),
            surfaceContainerHighest = ink.copy(alpha = 0.11f),
            outline = ink.copy(alpha = 0.16f),
            outlineVariant = ink.copy(alpha = 0.10f)
        ) else darkColorScheme(
            primary = accent,
            onPrimary = if (accent.luminance() > 0.62f) Color(0xFF101014) else Color.White,
            background = Color.Transparent,
            onBackground = ink,
            surface = Color.Transparent,
            onSurface = ink,
            onSurfaceVariant = ink.copy(alpha = 0.62f),
            surfaceVariant = ink.copy(alpha = 0.10f),
            surfaceContainer = ink.copy(alpha = 0.08f),
            surfaceContainerHigh = ink.copy(alpha = 0.12f),
            surfaceContainerHighest = ink.copy(alpha = 0.16f),
            outline = ink.copy(alpha = 0.20f),
            outlineVariant = ink.copy(alpha = 0.12f)
        ),
        content = content
    )
}

// ------------------------------------------------------------------ queue

/**
 * A soft shadow around the panel's shape, [strength] dark: a blurred copy of
 * it drawn behind, so it follows the round corners instead of ending in a
 * straight band. Read at draw time.
 */
private fun Modifier.panelShadow(corner: Dp, strength: () -> Float): Modifier = drawBehind {
    val a = strength().coerceIn(0f, 1f)
    // The blur needs Android 9's drawing; before it, no shadow at all.
    if (a <= 0.004f || android.os.Build.VERSION.SDK_INT < 28) return@drawBehind
    val r = corner.toPx()
    drawIntoCanvas { canvas ->
        val paint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
            color = android.graphics.Color.argb((a * 255).toInt(), 0, 0, 0)
            maskFilter = android.graphics.BlurMaskFilter(24.dp.toPx(), android.graphics.BlurMaskFilter.Blur.NORMAL)
        }
        canvas.nativeCanvas.drawRoundRect(0f, -6.dp.toPx(), size.width, size.height, r, r, paint)
    }
}

/** Whether the panel is pulled up, for what flows in as it opens (Up Next's rows). */
internal val LocalPanelOpen = androidx.compose.runtime.compositionLocalOf { true }

/**
 * Up Next's rows dealt in as the panel opens: a row every 60ms, each sliding
 * up from under its place and easing into it over 420ms, so three or four are
 * on their way at once. (At 22ms apart they came up with the panel as one,
 * and there was nothing to see of it.)
 */
private const val FlowStaggerMs = 60f
private const val FlowRowMs = 420f
private const val FlowRows = 10

/** Off quickly, and a long glide to a stop. */
private val FlowEasing = androidx.compose.animation.core.CubicBezierEasing(0.12f, 0.72f, 0.16f, 1f)

/** One row of Up Next's draggable part: a queued episode, keep playing's head, or one of its line. */
private sealed interface NextRow { val key: String }
private class QueuedRow(val episode: Episode) : NextRow { override val key: String get() = episode.guid }
private class LineRow(val episode: Episode) : NextRow { override val key: String get() = "then-" + episode.guid }
private object LineHead : NextRow { override val key: String = "then-head" }

/**
 * Up Next (2.3): each episode on a tile of its own, the tiles stacked as
 * groups (round at their ends, close between), a handle on each to drag it
 * to another place. It opens on the queue; above it, scrolled up to, is
 * what's been heard lately and what's playing. As the panel opens the rows
 * flow in, one after another, rising into place.
 *
 * Dragging moves the row in a list of its own while it's held, and the
 * player is changed once, when it's let go. A queued episode stays in the
 * queue. One of keep playing's line dragged up into the queue joins it
 * there; dragged higher in the line, it's queued at the end, so it plays
 * before the rest of the line. While a row moves, the list keeps its place
 * (a list keeps its place by its top row, and followed that row when it
 * was the one moving).
 *
 * Swipe a row left to take it out, queued or not: out of keep playing's
 * line, it stays out (the show goes on without it). Swipe it right to download it
 * (2.6): the stream-ahead cache only holds the start of the next episode,
 * and a listener asked for whole ones to take offline. Once it's
 * downloading or downloaded, the row's badge says so and the right swipe
 * rests.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun PanelQueue(
    upNext: List<Episode>,
    feedFor: (Episode) -> Feed?,
    surface: Color,
    onPlayAt: (Int) -> Unit,
    onRemove: (Episode) -> Unit,
    onClear: () -> Unit,
    bottomInset: Dp,
    /** Keep playing (2.3): when Up Next runs out, the show goes on. */
    keepPlaying: Boolean = false,
    onKeepPlaying: (Boolean) -> Unit = {},
    /** With keep playing: the show's unplayed episodes at random. */
    shuffle: Boolean = false,
    onShuffle: (Boolean) -> Unit = {},
    /** Keep playing's line, after what's queued, in the order it plays. */
    then: List<Episode> = emptyList(),
    /** Plays an episode now (a row of the line, or of what's been heard). */
    onPlayThen: (Episode) -> Unit = {},
    /** Moves a queued episode [Int] places (negative: up); false if it couldn't. */
    onMove: (String, Int) -> Boolean = { _, _ -> false },
    /** Takes an episode out of keep playing's line. */
    onDropFromLine: (Episode) -> Unit = {},
    /** Queues an episode at the end of Up Next (one dragged up out of the line). */
    onQueue: (Episode) -> Unit = {},
    /** What's been heard lately, oldest first, above the queue. */
    heard: List<Episode> = emptyList(),
    /** What's playing, between what's been heard and what's next. */
    playing: Episode? = null,
    isPlaying: Boolean = false,
    /** Every download by episode guid, for the rows' badges. */
    downloads: Map<String, DownloadEntry> = emptyMap(),
    /** Downloads an episode (a row swiped right). */
    onDownload: (Episode) -> Unit = {}
) {
    // Up Next's head: keep playing (∞) and shuffle at the start, Clear at
    // the end once there's something to clear.
    @Composable
    fun Head(modifier: Modifier = Modifier) {
        Row(
            modifier
                .fillMaxWidth()
                .padding(horizontal = 10.dp)
                .padding(top = 4.dp, bottom = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            QueueToggle(Icons.Filled.AllInclusive, tr("Keep playing this show"), keepPlaying) { onKeepPlaying(!keepPlaying) }
            Spacer(Modifier.width(8.dp))
            QueueToggle(ShuffleIcon, tr("Shuffle"), shuffle, enabled = keepPlaying) { onShuffle(!shuffle) }
            Spacer(Modifier.weight(1f))
            if (upNext.isNotEmpty()) {
                Box(
                    Modifier
                        .panelQuiet(0.10f)
                        .clickable(onClick = onClear)
                        .padding(horizontal = 16.dp, vertical = 8.dp)
                ) {
                    Text(tr("Clear"), style = MaterialTheme.typography.titleSmall, color = Ink)
                }
            }
        }
    }

    // The rows flow in each time the panel opens (or Up Next is turned to).
    val open = LocalPanelOpen.current
    val flow = remember { Animatable(0f) }
    val rise = with(LocalDensity.current) { 40.dp.toPx() }
    fun Modifier.flowIn(i: Int): Modifier = graphicsLayer {
        val total = FlowStaggerMs * FlowRows + FlowRowMs
        val t = ((flow.value * total - minOf(i, FlowRows) * FlowStaggerMs) / FlowRowMs).coerceIn(0f, 1f)
        val k = FlowEasing.transform(t)
        // There to be seen well before it stops, or the slide is over by the time it shows.
        alpha = (t / 0.34f).coerceAtMost(1f)
        translationY = (1f - k) * rise
        val s = 0.965f + 0.035f * k
        scaleX = s
        scaleY = s
    }

    // The tiles: the panel's ink, faint, made solid against the panel (on
    // glass, faint glass).
    val solid = surface.alpha >= 0.99f
    // Material Glass: a step lighter than the panel by day and by night, in
    // the cover's accent. Faint ink over the panel's own glass all but
    // disappeared into it.
    val glass = com.glasscast.app.ui.liquid.LocalLiquid.current?.tones
    val tile = glass?.tile()
        ?: if (solid) Ink.copy(alpha = 0.075f).compositeOver(surface) else Ink.copy(alpha = 0.085f)
    val quietTile = glass?.tile()?.let { it.copy(alpha = it.alpha * 0.58f) }
        ?: if (solid) Ink.copy(alpha = 0.045f).compositeOver(surface) else Ink.copy(alpha = 0.05f)
    val playingTile = glass?.lit?.copy(alpha = 0.80f)
        ?: if (solid) Ink.copy(alpha = 0.14f).compositeOver(surface) else Ink.copy(alpha = 0.16f)
    val liftedTile = glass?.lit?.copy(alpha = 0.96f) ?: playingTile

    val built = remember(upNext, then) {
        buildList<NextRow> {
            upNext.forEach { add(QueuedRow(it)) }
            if (then.isNotEmpty()) {
                add(LineHead)
                then.forEach { add(LineRow(it)) }
            }
        }
    }
    // Where things are in the list: what's been heard (a heading and its
    // rows), what's playing, the head, then the rows.
    val pastCount = (if (heard.isNotEmpty()) 1 + heard.size else 0) + (if (playing != null) 1 else 0)
    val headIndex = pastCount
    val rowsBase = headIndex + 1

    val haptics = rememberHaptics()
    val scope = rememberCoroutineScope()
    val listState = rememberLazyListState(initialFirstVisibleItemIndex = headIndex)
    // Each time it opens, it opens on what's next, not what's been heard.
    LaunchedEffect(open) {
        flow.snapTo(0f)
        if (open) {
            runCatching { listState.scrollToItem(headIndex) }
            flow.animateTo(1f, tween((FlowStaggerMs * FlowRows + FlowRowMs).toInt(), easing = LinearEasing))
        }
    }

    var order by remember { mutableStateOf<List<NextRow>?>(null) }
    var lifted by remember { mutableStateOf<String?>(null) }

    /*
     * What's been heard has a door (2.4). The list rests with the head at
     * its top; scrolled up a little and let go, it eases back there with a
     * beat (most of the time that's a scroll that went the wrong way), and
     * only a real scroll up stays in what's been heard. Coming back down out
     * of it, the moment it's all out of view is a beat too, and a fling stops
     * there, at the head, rather than running on into the queue: you're back
     * where you were, the way you left.
     */
    val dragging by listState.interactionSource.collectIsDraggedAsState()
    val snapBack = with(LocalDensity.current) { 150.dp.toPx() }
    LaunchedEffect(listState, headIndex, pastCount, open) {
        if (pastCount == 0 || !open) return@LaunchedEffect
        // Only what a finger did counts: the list's own moves (opening on
        // the head, keeping its place while a row is dragged) never do.
        var touched = false
        var fromPast = false
        androidx.compose.runtime.snapshotFlow {
            Triple(listState.firstVisibleItemIndex, listState.isScrollInProgress, dragging)
        }.collect { (first, moving, finger) ->
            if (lifted != null) return@collect
            if (finger) touched = true
            val inPast = first < headIndex
            if (inPast) {
                if (touched) fromPast = true
            } else if (fromPast) {
                // Out of it, coming back down: a beat, and a fling stops here.
                fromPast = false
                haptics.play(Haptic.Select)
                if (moving && !finger) {
                    // Taking the list over ends the fling.
                    runCatching { listState.animateScrollToItem(headIndex) }
                }
                return@collect
            }
            if (inPast && touched && !moving && !finger) {
                touched = false
                // Let go with only a little of it showing: back to the head.
                val info = listState.layoutInfo
                val head = info.visibleItemsInfo.firstOrNull { it.index == headIndex }
                val showing = head?.let { (it.offset - info.viewportStartOffset).toFloat() }
                if (showing != null && showing < minOf(snapBack, info.viewportSize.height * 0.35f)) {
                    fromPast = false
                    haptics.play(Haptic.Select)
                    runCatching { listState.animateScrollToItem(headIndex) }
                }
            }
        }
    }
    var liftBy by remember { mutableFloatStateOf(0f) }
    // The row just let go, easing from where the finger left it into its place.
    var dropped by remember { mutableStateOf<String?>(null) }
    val landing = remember { Animatable(0f) }
    var settling by remember { mutableStateOf(false) }
    val rows = order ?: built
    val latestBuilt by rememberUpdatedState(built)
    val latestQueue by rememberUpdatedState(upNext)
    val move by rememberUpdatedState(onMove)
    val queueIt by rememberUpdatedState(onQueue)
    // The player's answer is in: show its order (or, failing that, a moment later anyway).
    LaunchedEffect(built) {
        if (settling) {
            order = null
            settling = false
        }
    }
    LaunchedEffect(settling) {
        if (settling) {
            kotlinx.coroutines.delay(700)
            order = null
            settling = false
        }
    }

    fun settle() {
        val key = lifted ?: return
        val list = order ?: return
        val i = list.indexOfFirst { it.key == key }
        if (i < 0) return
        val me = list[i]
        val items = listState.layoutInfo.visibleItemsInfo
        // Not laid out in its new place yet: wait for it.
        val mine = items.firstOrNull { it.key == key }?.takeIf { it.index == rowsBase + i } ?: return
        val j = when {
            liftBy > 0f && i < list.lastIndex -> i + 1
            liftBy < 0f && i > 0 -> i - 1
            else -> return
        }
        val other = list[j]
        // A queued episode stays in the queue.
        if (me is QueuedRow && other is LineHead) return
        val theirs = items.firstOrNull { it.key == other.key } ?: return
        val middle = mine.offset + liftBy + mine.size / 2f
        val passed = if (j > i) middle > theirs.offset + theirs.size / 2f else middle < theirs.offset + theirs.size / 2f
        if (!passed) return
        val anchor = listState.firstVisibleItemIndex
        val anchorOffset = listState.firstVisibleItemScrollOffset
        order = list.toMutableList().apply { add(j, removeAt(i)) }
        liftBy -= if (j > i) {
            ((theirs.offset + theirs.size) - (mine.offset + mine.size)).toFloat()
        } else {
            (theirs.offset - mine.offset).toFloat()
        }
        // The list stays where it is, whichever row is at its top.
        listState.requestScrollToItem(anchor, anchorOffset)
        haptics.play(Haptic.Tick)
    }

    fun commit() {
        val key = lifted
        val list = order
        val from = liftBy
        lifted = null
        liftBy = 0f
        if (key == null || list == null) {
            order = null
            return
        }
        dropped = key
        scope.launch {
            landing.snapTo(from)
            landing.animateTo(0f, spring(dampingRatio = 0.8f, stiffness = 600f))
            if (dropped == key) dropped = null
        }
        val headAt = list.indexOfFirst { it is LineHead }.let { if (it < 0) list.size else it }
        val want = list.take(headAt).mapNotNull {
            when (it) {
                is QueuedRow -> it.episode
                is LineRow -> it.episode
                else -> null
            }
        }.toMutableList()
        val dragged = list.firstOrNull { it.key == key }
        if (dragged is LineRow && want.none { it.guid == dragged.episode.guid }) {
            val was = latestBuilt.indexOfFirst { it.key == key }
            val now = list.indexOfFirst { it.key == key }
            if (now in 0 until was) want += dragged.episode
        }
        val queued = latestQueue.map { it.guid }
        val current = queued.toMutableList()
        var changed = false
        want.filter { it.guid !in queued }.forEach {
            queueIt(it)
            current += it.guid
            changed = true
        }
        want.forEachIndexed { target, ep ->
            val at = current.indexOf(ep.guid)
            if (at >= 0 && at != target && move(ep.guid, target - at)) {
                current.add(target, current.removeAt(at))
                changed = true
            }
        }
        if (changed) settling = true else order = null
    }

    Column(Modifier.fillMaxSize()) {
        LazyColumn(
            state = listState,
            contentPadding = PaddingValues(start = 12.dp, end = 12.dp, bottom = bottomInset + 16.dp),
            verticalArrangement = Arrangement.spacedBy(3.dp),
            modifier = Modifier.followTheme().fillMaxSize()
        ) {
            // What's been heard, scrolled up to.
            if (heard.isNotEmpty()) {
                item(key = "heard-head") {
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .padding(start = 10.dp, end = 10.dp, top = 6.dp, bottom = 3.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(Icons.Filled.History, contentDescription = null, tint = InkDim, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(8.dp))
                        Text(tr("History"), style = MaterialTheme.typography.labelLarge, color = InkDim)
                    }
                }
                itemsIndexed(heard, key = { _, ep -> "heard-" + ep.guid }) { index, episode ->
                    QueueRow(
                        episode = episode,
                        feed = feedFor(episode),
                        tile = quietTile,
                        corners = tileCorners(index, heard.size + (if (playing != null) 1 else 0), false),
                        quiet = true,
                        showShow = true,
                        download = downloads[episode.guid]
                    ) { onPlayThen(episode) }
                }
            }
            if (playing != null) {
                item(key = "playing-" + playing.guid) {
                    QueueRow(
                        episode = playing,
                        feed = feedFor(playing),
                        tile = playingTile,
                        corners = tileCorners(heard.size, heard.size + 1, false),
                        quiet = false,
                        showShow = true,
                        download = downloads[playing.guid],
                        trailing = {
                            Box(Modifier.size(48.dp), contentAlignment = Alignment.Center) {
                                Equalizer(color = Ink, playing = isPlaying, size = 18.dp)
                            }
                        }
                    ) {}
                }
            }
            item(key = "head") { Head(Modifier.padding(top = if (pastCount > 0) 10.dp else 0.dp)) }
            if (rows.isEmpty()) {
                item(key = "empty") {
                    Column(
                        Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 20.dp, vertical = 40.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Icon(OwnGlyphs.UpNext, contentDescription = null, tint = InkDim, modifier = Modifier.size(38.dp))
                        Spacer(Modifier.height(12.dp))
                        Text(tr("Nothing queued"), style = MaterialTheme.typography.titleMedium, color = Ink)
                        Spacer(Modifier.height(4.dp))
                        Text(
                            text = tr("Tap ⋯ on any episode to add it here."),
                            style = MaterialTheme.typography.bodyMedium,
                            color = InkDim
                        )
                    }
                }
            }
            val headAt = rows.indexOfFirst { it is LineHead }.let { if (it < 0) rows.size else it }
            itemsIndexed(rows, key = { _, row -> row.key }) { index, row ->
                when (row) {
                    is LineHead -> Row(
                        Modifier
                            .fillMaxWidth()
                            .animateItem()
                            .flowIn(index)
                            .padding(start = 10.dp, end = 10.dp, top = if (index == 0) 2.dp else 15.dp, bottom = 3.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            if (shuffle) ShuffleIcon else Icons.Filled.AllInclusive,
                            contentDescription = null,
                            tint = InkDim,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = then.firstOrNull()?.let { feedFor(it)?.title }.orEmpty(),
                            style = MaterialTheme.typography.labelLarge,
                            color = InkDim,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    else -> {
                        val episode = (row as? QueuedRow)?.episode ?: (row as LineRow).episode
                        val inQueue = index < headAt
                        val held = lifted == row.key
                        val landingHere = dropped == row.key
                        val corners = if (inQueue) tileCorners(index, headAt, held) else tileCorners(index - headAt - 1, rows.size - headAt - 1, held)
                        val handle = Modifier.pointerInput(row.key) {
                            detectDragGestures(
                                onDragStart = {
                                    order = latestBuilt
                                    lifted = row.key
                                    liftBy = 0f
                                    haptics.play(Haptic.Select)
                                },
                                onDragEnd = { commit() },
                                onDragCancel = { commit() }
                            ) { change, amount ->
                                change.consume()
                                liftBy += amount.y
                                settle()
                            }
                        }
                        val moves = if (row is QueuedRow) listOf(
                            CustomAccessibilityAction(tr("Move up")) { move(episode.guid, -1) },
                            CustomAccessibilityAction(tr("Move down")) { move(episode.guid, 1) }
                        ) else emptyList()
                        val download = downloads[episode.guid]
                        val canDownload = download == null || download.state == DownloadState.FAILED
                        SwipeToDelete(
                            onDelete = { if (row is QueuedRow) onRemove(episode) else onDropFromLine(episode) },
                            description = tr("Remove"),
                            enabled = !held,
                            onDownload = if (canDownload) ({ onDownload(episode) }) else null,
                            modifier = Modifier
                                .then(if (held || landingHere) Modifier.zIndex(1f) else Modifier.animateItem())
                                .flowIn(index)
                                .graphicsLayer {
                                    if (held || landingHere) {
                                        translationY = if (held) liftBy else landing.value
                                        val k = if (held) 1.02f else 1f
                                        scaleX = k
                                        scaleY = k
                                        shadowElevation = if (held) 10.dp.toPx() else 0f
                                        this.shape = RoundedCornerShape(22.dp)
                                        clip = false
                                    }
                                }
                                .semantics { customActions = moves }
                        ) {
                            QueueRow(
                                episode = episode,
                                feed = feedFor(episode),
                                tile = when {
                                    held -> liftedTile
                                    inQueue -> tile
                                    else -> quietTile
                                },
                                corners = corners,
                                quiet = !inQueue,
                                handle = handle,
                                download = download
                            ) {
                                if (row is QueuedRow) onPlayAt(upNext.indexOfFirst { it.guid == episode.guid }.coerceAtLeast(0))
                                else onPlayThen(episode)
                            }
                        }
                    }
                }
            }
        }
    }
}

/**
 * A tile's shape in its group (Material's expressive lists): round at the
 * group's top and foot, close between; held, round all the way, lifted off
 * the rest.
 */
private fun tileCorners(index: Int, count: Int, held: Boolean): Pair<Dp, Dp> {
    val outer = 22.dp
    val inner = 6.dp
    if (held || count <= 1) return outer to outer
    return (if (index == 0) outer else inner) to (if (index == count - 1) outer else inner)
}

/**
 * A queue row's show, told by color as in every other list: its cover's own
 * deep color over the whole tile in Original, and in Sea Glass a wash of its
 * glass coming in from the cover's side. Material Glass's tiles are the
 * panel's own glass.
 */
@Composable
private fun queueLook(tile: Color, corners: Pair<Dp, Dp>, art: String, strength: Float): RowLook {
    val plain = RowLook(tile, corners.first, corners.second)
    if (com.glasscast.app.ui.liquid.LocalLiquid.current != null) return plain
    val (own, _) = rememberArtworkColors(art)
    val sea = com.glasscast.app.ui.seaglass.LocalSea.current
        ?: return plain.copy(coat = own.chromeSurface.copy(alpha = 0.72f * strength))
    val glass = com.glasscast.app.ui.seaglass.rememberPigment(own.meshAccent, sea.dark).body
    return plain.copy(wash = glass.copy(alpha = (if (sea.dark) 0.40f else 0.62f) * strength), washTo = 0.62f)
}

/**
 * One row of Up Next on its tile: cover, title, the show (or for keep
 * playing's line, the date) and length, and a handle, or whatever
 * [trailing] puts at its end. [quiet] for keep playing's line and what's
 * been heard, a step back from what you queued.
 */
@Composable
private fun QueueRow(
    episode: Episode,
    feed: Feed?,
    tile: Color,
    corners: Pair<Dp, Dp>,
    quiet: Boolean,
    /** The handle's drag, or null for no handle. */
    handle: Modifier? = null,
    /** The show's name under the title even when [quiet] (what's been heard is from any show). */
    showShow: Boolean = false,
    trailing: (@Composable () -> Unit)? = null,
    /** Its download, shown at the head of the detail line. */
    download: DownloadEntry? = null,
    onClick: () -> Unit
) {
    Row(
        Modifier
            .fillMaxWidth()
            .rowLook(queueLook(tile, corners, episode.art(feed), if (quiet) 0.62f else 1f))
            .clickable(onClick = onClick)
            .padding(start = 9.dp, end = if (handle != null || trailing != null) 2.dp else 16.dp, top = 9.dp, bottom = 9.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(Modifier.graphicsLayer { alpha = if (quiet) 0.78f else 1f }) {
            Artwork(
                url = episode.art(feed),
                sizeDp = 48.dp,
                corner = 9.dp
            )
        }
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Text(
                text = episode.title,
                style = MaterialTheme.typography.titleMedium,
                color = if (quiet) Ink.copy(alpha = 0.74f) else Ink,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            val where = if (quiet && !showShow) formatDate(episode.pubDate) else feed?.title.orEmpty()
            val long = formatCompact(episode.durationMs)
            // The badge leads, so a long show name can't push it out of sight.
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (download != null) {
                    DownloadBadge(download)
                    Spacer(Modifier.width(6.dp))
                }
                Text(
                    text = listOf(where, long).filter { it.isNotBlank() }.joinToString(" · "),
                    style = MaterialTheme.typography.bodyMedium,
                    color = InkDim,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
        when {
            trailing != null -> trailing()
            handle != null -> Box(
                Modifier
                    .size(48.dp)
                    .then(handle),
                contentAlignment = Alignment.Center
            ) {
                Icon(Icons.Filled.DragHandle, contentDescription = null, tint = InkDim, modifier = Modifier.size(22.dp))
            }
        }
    }
}

// ------------------------------------------------------------------ bookmarks

/**
 * Bookmarks in this episode, as an audiobook player keeps them: a place to
 * come back to, with a memo if you want one. Bookmark adds one where you are
 * and opens its memo; tap a row to go there; swipe it left to delete it.
 */
@Composable
fun PanelBookmarks(
    bookmarks: List<com.glasscast.app.data.Bookmark>,
    positionMs: Long,
    surface: Color,
    accent: Color,
    onAdd: () -> Long,
    onSeekTo: (Long) -> Unit,
    onMemo: (Long, String) -> Unit,
    onRemove: (Long) -> Unit,
    bottomInset: Dp
) {
    val haptics = rememberHaptics()
    // The bookmark whose memo is open for typing.
    var editing by remember { mutableStateOf<Long?>(null) }

    Column(Modifier.fillMaxSize()) {
        Row(
            Modifier
                .fillMaxWidth()
                .padding(horizontal = 22.dp)
                .padding(top = 4.dp, bottom = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Spacer(Modifier.weight(1f))
            val tokens = com.glasscast.app.ui.seaglass.LocalSea.current
            Row(
                Modifier
                    .then(
                        if (tokens != null) {
                            Modifier.seaGlass(
                                pigment = com.glasscast.app.ui.seaglass.rememberPigment(accent, tokens.dark),
                                recipe = com.glasscast.app.ui.seaglass.GlassRecipe.Quiet,
                                seed = 44,
                                dark = tokens.dark
                            )
                        } else {
                            Modifier.buttonGlass(accent.copy(alpha = 0.22f))
                        }
                    )
                    .clickable(
                        interactionSource = remember { androidx.compose.foundation.interaction.MutableInteractionSource() },
                        indication = if (tokens != null) null else androidx.compose.foundation.LocalIndication.current
                    ) {
                        haptics.play(Haptic.Select)
                        editing = onAdd()
                    }
                    .padding(start = 12.dp, end = 16.dp, top = 8.dp, bottom = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(Icons.Outlined.BookmarkAdd, contentDescription = null, tint = Ink, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text(
                    text = tr("Bookmark {0}", formatTime(positionMs)),
                    style = MaterialTheme.typography.titleSmall,
                    color = Ink
                )
            }
        }

        if (bookmarks.isEmpty()) {
            Column(
                Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .padding(horizontal = 32.dp),
                verticalArrangement = Arrangement.Center,
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Icon(
                    Icons.Outlined.BookmarkBorder,
                    contentDescription = null,
                    tint = InkDim,
                    modifier = Modifier.size(40.dp)
                )
                Spacer(Modifier.height(12.dp))
                Text(tr("No bookmarks"), style = MaterialTheme.typography.titleMedium, color = Ink)
                Spacer(Modifier.height(bottomInset + 60.dp))
            }
            return@Column
        }

        LazyColumn(
            contentPadding = PaddingValues(bottom = bottomInset + 16.dp),
            modifier = Modifier.followTheme()
                .fillMaxSize()
                .imePadding()
        ) {
            items(bookmarks, key = { it.id }) { bookmark ->
                SwipeToDelete(
                    onDelete = { onRemove(bookmark.id) },
                    description = tr("Remove"),
                    enabled = editing != bookmark.id,
                    modifier = Modifier.animateItem()
                ) {
                    BookmarkRow(
                        bookmark = bookmark,
                        surface = surface,
                        accent = accent,
                        editing = editing == bookmark.id,
                        onClick = {
                            haptics.play(Haptic.Tap)
                            onSeekTo(bookmark.positionMs)
                        },
                        onEdit = { editing = bookmark.id },
                        onDone = { memo ->
                            onMemo(bookmark.id, memo)
                            editing = null
                        }
                    )
                }
            }
        }
    }
}

@Composable
private fun BookmarkRow(
    bookmark: com.glasscast.app.data.Bookmark,
    surface: Color,
    accent: Color,
    editing: Boolean,
    onClick: () -> Unit,
    onEdit: () -> Unit,
    onDone: (String) -> Unit
) {
    Row(
        Modifier
            .fillMaxWidth()
            .rowLook(RowLook(surface, 0.dp))
            .clickable(enabled = !editing, onClick = onClick)
            .padding(horizontal = 22.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            Modifier
                .buttonGlass(accent.copy(alpha = 0.18f), RoundedCornerShape(10.dp), ButtonGlass.Clear)
                .padding(horizontal = 10.dp, vertical = 6.dp)
        ) {
            Text(
                text = formatTime(bookmark.positionMs),
                style = MaterialTheme.typography.titleSmall,
                color = accent
            )
        }
        Spacer(Modifier.width(14.dp))
        if (editing) {
            var text by remember(bookmark.id) {
                mutableStateOf(androidx.compose.ui.text.input.TextFieldValue(bookmark.memo))
            }
            val focus = remember { androidx.compose.ui.focus.FocusRequester() }
            androidx.compose.runtime.LaunchedEffect(Unit) { focus.requestFocus() }
            Box(Modifier.weight(1f)) {
                if (text.text.isEmpty()) {
                    Text(tr("Memo"), style = MaterialTheme.typography.bodyMedium, color = InkDim)
                }
                androidx.compose.foundation.text.BasicTextField(
                    value = text,
                    onValueChange = { text = it },
                    textStyle = MaterialTheme.typography.bodyMedium.copy(color = Ink),
                    cursorBrush = androidx.compose.ui.graphics.SolidColor(accent),
                    keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(
                        capitalization = androidx.compose.ui.text.input.KeyboardCapitalization.Sentences,
                        imeAction = androidx.compose.ui.text.input.ImeAction.Done
                    ),
                    keyboardActions = androidx.compose.foundation.text.KeyboardActions(onDone = { onDone(text.text) }),
                    modifier = Modifier
                        .fillMaxWidth()
                        .focusRequester(focus)
                )
            }
            Spacer(Modifier.width(8.dp))
            Box(
                Modifier
                    .size(36.dp)
                    .buttonGlass(accent, CircleShape, ButtonGlass.Filled)
                    .clickable { onDone(text.text) },
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    Icons.Filled.Check,
                    contentDescription = tr("Done"),
                    tint = if (accent.luminance() > 0.62f) Color(0xFF101014) else Color.White,
                    modifier = Modifier.size(20.dp)
                )
            }
        } else {
            Column(Modifier.weight(1f)) {
                if (bookmark.memo.isNotBlank()) {
                    Text(
                        text = bookmark.memo,
                        style = MaterialTheme.typography.bodyMedium,
                        color = Ink,
                        maxLines = 3,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Text(
                    text = formatDate(bookmark.createdAt),
                    style = MaterialTheme.typography.bodySmall,
                    color = InkDim
                )
            }
            Spacer(Modifier.width(8.dp))
            Box(
                Modifier
                    .size(36.dp)
                    .clip(CircleShape)
                    .clickable(onClick = onEdit),
                contentAlignment = Alignment.Center
            ) {
                Icon(Icons.Outlined.Edit, contentDescription = tr("Memo"), tint = InkDim, modifier = Modifier.size(20.dp))
            }
        }
    }
}

// ------------------------------------------------------------------ speed

private val SpeedPresets = listOf(0.8f, 1f, 1.2f, 1.5f, 1.8f, 2f)
/** 0.5× to 3× in steps of 0.05. */
private const val SPEED_STEPS = 51

/**
 * Speed as a panel rather than a sheet: the number large, a rail for fine
 * control (2.5), and the common speeds as one-tap chips. The chips are what
 * people actually use; the rail is for the 1.35× crowd.
 */
@Composable
fun SpeedPanel(
    speed: Float,
    accent: Color,
    onSpeedChange: (Float) -> Unit,
    bottomInset: Dp,
    skipSilence: Boolean = false,
    voiceBoost: Boolean = false,
    onSkipSilence: (Boolean) -> Unit = {},
    onVoiceBoost: (Boolean) -> Unit = {},
    skipAds: Boolean = false,
    onSkipAds: (Boolean) -> Unit = {},
    skipIntros: Boolean = false,
    onSkipIntros: (Boolean) -> Unit = {}
) {
    val haptics = rememberHaptics()
    Column(
        Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 26.dp)
            .padding(top = 12.dp, bottom = bottomInset + 16.dp)
    ) {
        Text(
            text = formatSpeed(speed),
            style = MaterialTheme.typography.displaySmall,
            color = Ink,
            modifier = Modifier.align(Alignment.CenterHorizontally)
        )
        Spacer(Modifier.height(6.dp))
        // The rail (2.5): 0.5× to 3× in twentieths, slid under the marker,
        // the speed changing as it goes. Whole and half speeds are labeled.
        Rail(
            count = SPEED_STEPS,
            index = ((speed - 0.5f) * 20f).roundToInt().coerceIn(0, SPEED_STEPS - 1),
            onIndexChange = { onSpeedChange(((50 + it * 5) / 100f).coerceIn(0.5f, 3f)) },
            label = { i -> if (i % 10 == 0) formatSpeed((50 + i * 5) / 100f) else null },
            medium = { i -> i % 2 == 0 },
            ink = Ink,
            accent = accent,
            description = tr("Speed")
        )
        Spacer(Modifier.height(10.dp))
        // Material Glass: the speeds as one joined row (SpeedRow).
        val glass = com.glasscast.app.ui.liquid.LocalLiquid.current?.tones
        if (glass != null) SpeedRow(speed = speed, tones = glass, onSpeed = onSpeedChange, modifier = Modifier.fillMaxWidth())
        // One row, six equal chips — a lone 2× wrapping onto a second line
        // looked like an afterthought. Equal widths fill the row exactly.
        if (glass == null) Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            val tokens = com.glasscast.app.ui.seaglass.LocalSea.current
            SpeedPresets.forEach { preset ->
                val active = kotlin.math.abs(preset - speed) < 0.001f
                if (tokens != null) {
                    // Sea Glass: the chosen speed is a pebble of the cover's
                    // glass; the others quiet grooves.
                    val glass = com.glasscast.app.ui.seaglass.rememberPigment(accent, tokens.dark)
                    Box(
                        Modifier
                            .weight(1f)
                            .height(44.dp)
                            .then(
                                if (active) {
                                    Modifier.seaGlass(glass, com.glasscast.app.ui.seaglass.GlassRecipe.Pebble, seed = 40 + (preset * 10).roundToInt(), dark = tokens.dark)
                                } else {
                                    Modifier
                                        .clip(RoundedCornerShape(percent = 50))
                                        .background(com.glasscast.app.ui.seaglass.quietFill(tokens))
                                        .border(0.75.dp, tokens.hairline, RoundedCornerShape(percent = 50))
                                }
                            )
                            .clickable(
                                interactionSource = remember { androidx.compose.foundation.interaction.MutableInteractionSource() },
                                indication = null
                            ) {
                                haptics.play(Haptic.Select)
                                onSpeedChange(preset)
                            },
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = formatSpeed(preset),
                            style = MaterialTheme.typography.titleSmall,
                            color = if (active) glass.ink else Ink,
                            maxLines = 1
                        )
                    }
                    return@forEach
                }
                Box(
                    Modifier
                        .weight(1f)
                        .height(44.dp)
                        .clip(RoundedCornerShape(percent = 50))
                        .background(if (active) accent else Ink.copy(alpha = 0.10f))
                        .clickable {
                            haptics.play(Haptic.Select)
                            onSpeedChange(preset)
                        },
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = formatSpeed(preset),
                        style = MaterialTheme.typography.titleSmall,
                        color = if (active && accent.luminance() > 0.62f) Color(0xFF101014) else Ink,
                        maxLines = 1
                    )
                }
            }
        }
        Spacer(Modifier.height(22.dp))
        Caption(tr("Sound"), color = InkDim)
        Spacer(Modifier.height(4.dp))
        PanelSwitchRow(
            title = tr("Skip Silence"),
            checked = skipSilence,
            accent = accent,
            onChange = onSkipSilence
        )
        PanelSwitchRow(
            title = tr("Boost Voices"),
            checked = voiceBoost,
            accent = accent,
            onChange = onVoiceBoost
        )
        PanelSwitchRow(
            title = tr("Skip Ads"),
            checked = skipAds,
            accent = accent,
            onChange = onSkipAds
        )
        PanelSwitchRow(
            title = tr("Skip Intros & Outros"),
            checked = skipIntros,
            accent = accent,
            onChange = onSkipIntros
        )
    }
}

@Composable
private fun PanelSwitchRow(
    title: String,
    detail: String? = null,
    checked: Boolean,
    accent: Color,
    onChange: (Boolean) -> Unit
) {
    Row(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .clickable { onChange(!checked) }
            .padding(vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleSmall, color = Ink)
            if (detail != null) Text(detail, style = MaterialTheme.typography.bodySmall, color = InkDim)
        }
        Spacer(Modifier.width(12.dp))
        AppSwitch(
            checked = checked,
            onCheckedChange = onChange,
            accent = accent,
            colors = SwitchDefaults.colors(
                checkedTrackColor = accent,
                checkedThumbColor = Color(0xFF16141A),
                uncheckedTrackColor = Ink.copy(alpha = 0.14f),
                uncheckedThumbColor = InkDim,
                uncheckedBorderColor = Color.Transparent
            )
        )
    }
}

// ------------------------------------------------------------------ timer

/** 5 minutes to 3 hours, in fives. */
private const val TIMER_STEPS = 36

/**
 * The sleep timer (2.5): a rail of minutes to slide to how long, Start, or
 * End of Episode. While one runs, what's left counts down at the top, a
 * button to cancel it joins the others, and the rail can set a new one.
 */
@Composable
fun TimerPanel(
    armed: Boolean,
    remainingLabel: String,
    accent: Color,
    shakeToRestart: Boolean,
    onShakeToggle: (Boolean) -> Unit,
    bottomInset: Dp
) {
    val haptics = rememberHaptics()
    val last = SleepTimer.lastDurationMs.collectAsStateWithLifecycle().value
    var minutes by rememberSaveable {
        mutableIntStateOf(((last / 60_000L).toInt().takeIf { it in 5..180 } ?: 30).let { (it / 5) * 5 })
    }
    // Scrolls, for a short open panel (a phone on its side): the chips and
    // the switch were cut off below the panel's edge with no way to reach them.
    Column(
        Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 26.dp)
            .padding(top = 12.dp, bottom = bottomInset + 16.dp)
    ) {
        // Over the middle of the rail, as the speed is on its page, whether it's
        // how long it'll be or how long is left. (Digits of one width, so it
        // doesn't shift about as it counts down.)
        Text(
            text = if (armed) remainingLabel else formatMinutes(minutes),
            style = MaterialTheme.typography.displaySmall.copy(fontFeatureSettings = "tnum"),
            color = if (armed) accent else Ink,
            maxLines = 1,
            modifier = Modifier.align(Alignment.CenterHorizontally)
        )
        Spacer(Modifier.height(6.dp))
        Rail(
            count = TIMER_STEPS,
            index = (minutes / 5 - 1).coerceIn(0, TIMER_STEPS - 1),
            onIndexChange = { minutes = (it + 1) * 5 },
            label = { i -> ((i + 1) * 5).takeIf { it % 30 == 0 }?.let { m -> if (m % 60 == 0) tr("{0} hr", m / 60) else formatMinutes(m, short = true) } },
            medium = { i -> ((i + 1) * 5) % 15 == 0 },
            ink = Ink,
            accent = accent,
            description = tr("Sleep timer")
        )
        Spacer(Modifier.height(12.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Box(
                Modifier
                    .weight(1f)
                    .height(48.dp)
                    .buttonGlass(accent, kind = ButtonGlass.Filled)
                    .clickable {
                        haptics.play(Haptic.ToggleOn)
                        SleepTimer.armMinutes(minutes)
                    },
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = if (armed) tr("Restart") else tr("Start"),
                    style = MaterialTheme.typography.titleSmall,
                    color = buttonInk(if (accent.luminance() > 0.62f) Color(0xFF101014) else Color.White, ButtonGlass.Filled)
                )
            }
            Box(
                Modifier
                    .weight(1f)
                    .height(48.dp)
                    .panelQuiet(0.10f)
                    .clickable {
                        haptics.play(Haptic.ToggleOn)
                        SleepTimer.armEndOfEpisode()
                    },
                contentAlignment = Alignment.Center
            ) {
                Text(tr("End of Episode"), style = MaterialTheme.typography.titleSmall, color = Ink, maxLines = 1)
            }
            // And while one's running, a way to stop it.
            androidx.compose.animation.AnimatedVisibility(
                visible = armed,
                enter = fadeIn(tween(200)) + androidx.compose.animation.expandHorizontally(spring(dampingRatio = 0.8f, stiffness = 500f), clip = false),
                exit = fadeOut(tween(120)) + androidx.compose.animation.shrinkHorizontally(spring(dampingRatio = 1f, stiffness = 500f), clip = false)
            ) {
                Box(
                    Modifier
                        .size(48.dp)
                        .panelQuiet(0.10f)
                        .clickable {
                            haptics.play(Haptic.ToggleOff)
                            SleepTimer.cancel()
                        },
                    contentAlignment = Alignment.Center
                ) {
                    Icon(Icons.Filled.Close, contentDescription = tr("Cancel"), tint = Ink, modifier = Modifier.size(22.dp))
                }
            }
        }
        Spacer(Modifier.height(22.dp))
        Row(
            Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(16.dp))
                .clickable { onShakeToggle(!shakeToRestart) }
                .padding(vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(Modifier.weight(1f)) {
                Text(tr("Shake to Restart"), style = MaterialTheme.typography.titleSmall, color = Ink)
            }
            Spacer(Modifier.width(12.dp))
            AppSwitch(
                checked = shakeToRestart,
                onCheckedChange = onShakeToggle,
                accent = accent,
                colors = SwitchDefaults.colors(
                    checkedTrackColor = accent,
                    checkedThumbColor = Color.White,
                    uncheckedTrackColor = Ink.copy(alpha = 0.14f),
                    uncheckedThumbColor = InkDim,
                    uncheckedBorderColor = Color.Transparent
                )
            )
        }
    }
}

/** "45 min", "1 hr 30 min"; [short] drops the unit for the rail's labels under an hour ("30"). */
private fun formatMinutes(minutes: Int, short: Boolean = false): String {
    val h = minutes / 60
    val m = minutes % 60
    return when {
        h == 0 && short -> "$m"
        h == 0 -> tr("{0} min", m)
        m == 0 -> tr("{0} hr", h)
        else -> tr("{0} hr {1} min", h, m)
    }
}

fun formatSpeed(speed: Float): String {
    val rounded = (speed * 100).roundToInt() / 100f
    val text = if (rounded % 1f == 0f) rounded.toInt().toString() else rounded.toString().trimEnd('0')
    return "${text}×"
}

/**
 * The system's own output picker — speakers, Bluetooth, and Cast devices for
 * apps that register them.
 */
fun openOutputSwitcher(context: Context) {
    runCatching {
        androidx.mediarouter.app.SystemOutputSwitcherDialogController.showDialog(context)
    }
}

/**
 * A quiet capsule in the panel: a faint fill of the panel's ink, or in Sea
 * Glass a groove in the paper with a hairline, as on every other page.
 */
@Composable
private fun Modifier.panelQuiet(alpha: Float): Modifier {
    val tokens = com.glasscast.app.ui.seaglass.LocalSea.current
    val shape = RoundedCornerShape(percent = 50)
    return if (tokens != null) {
        this
            .clip(shape)
            .background(com.glasscast.app.ui.seaglass.quietFill(tokens))
            .border(0.75.dp, tokens.hairline, shape)
    } else {
        this.buttonGlass(Ink.copy(alpha = alpha), shape)
    }
}

/** One of Up Next's round toggles: filled while on, faint while it can't be used. */
@Composable
private fun QueueToggle(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    description: String,
    on: Boolean,
    enabled: Boolean = true,
    onClick: () -> Unit
) {
    val haptics = rememberHaptics()
    val fill by animateFloatAsState(if (on && enabled) 1f else 0f, Motion.effects(), label = "queueToggle")
    val glass = com.glasscast.app.ui.liquid.LocalLiquid.current?.tones
    Box(
        Modifier
            .size(40.dp)
            .graphicsLayer { alpha = if (enabled) 1f else 0.35f }
            .then(
                if (glass != null) Modifier
                    .tonePiece(androidx.compose.ui.graphics.lerp(glass.quiet(), glass.filled(), fill))
                    .clip(CircleShape)
                else Modifier.panelQuiet(0.10f).background(Ink.copy(alpha = 0.18f * fill), CircleShape)
            )
            .clickable(enabled = enabled, role = androidx.compose.ui.semantics.Role.Switch) {
                haptics.play(if (on) Haptic.ToggleOff else Haptic.ToggleOn)
                onClick()
            },
        contentAlignment = Alignment.Center
    ) {
        Icon(icon, contentDescription = description, tint = if (on && enabled) glass?.onPrimary ?: Ink else InkDim, modifier = Modifier.size(20.dp))
    }
}
