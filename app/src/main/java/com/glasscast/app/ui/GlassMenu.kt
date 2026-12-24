package com.glasscast.app.ui

import androidx.compose.ui.semantics.toggleableState
import androidx.compose.ui.semantics.semantics
import com.glasscast.app.ui.liquid.filled
import androidx.compose.ui.unit.sp
import androidx.compose.ui.platform.LocalGraphicsContext
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.FilterQuality
import com.glasscast.app.ui.liquid.liquidGlass
import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.os.Build
import android.view.View
import android.view.Window
import android.view.WindowManager
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.MoreHoriz
import com.glasscast.app.ui.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.State
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.layout.positionOnScreen
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.DialogWindowProvider
import androidx.core.view.WindowCompat
import com.glasscast.app.ui.liquid.clear
import com.glasscast.app.ui.liquid.tonePiece
import com.glasscast.app.ui.seaglass.GlassRecipe
import com.glasscast.app.ui.seaglass.Pigment
import com.glasscast.app.ui.seaglass.Pigments
import com.glasscast.app.ui.seaglass.SeaTokens
import com.glasscast.app.ui.seaglass.SeaWash
import com.glasscast.app.ui.seaglass.clearGlass
import com.glasscast.app.ui.seaglass.drawSeaWash
import com.glasscast.app.ui.seaglass.seaGlass
import com.glasscast.app.ui.seaglass.seaPigment
import com.glasscast.app.ui.seaglass.seaWash
import kotlinx.coroutines.launch
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.combinedClickable
import androidx.compose.animation.core.keyframes
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.ui.platform.LocalViewConfiguration
import androidx.compose.ui.graphics.BlurEffect
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.unit.IntOffset
import androidx.compose.runtime.mutableFloatStateOf
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/*
 * The ⋯ menu (2.3), one for the whole app.
 *
 * The tray grows out of the button that opened it: a shape the size of the
 * ⋯ travels down to the foot of the screen, widening and taking the tray's
 * corners as it goes, the choices showing through it from the bottom up, and
 * the page dimming under it. Put away, it folds back into the button the
 * same way, quicker, its choices gone first.
 *
 * In the tray: the thing it's about at its head (cover, title, its show);
 * under that a row or two of pill buttons, joined as a group (Material 3's
 * connected buttons: round at the group's ends, squarer where they meet);
 * one wide pill for where to go; then the rest, each choice a tile.
 *
 * Each look keeps its own material: Original solid, Glass a frosted pane,
 * Sea Glass paper washed with the cover's color, its buttons pieces of sea
 * glass and its tiles the show page's cards. With dynamic color on, a menu
 * about a show or an episode takes that show's colors (its cover's hue at
 * night, a pale wash of it by day); with it off, the look's own.
 *
 * A finger can slide across the buttons and tiles, each lighting with a tick
 * as it's crossed, and lift on the one it wants, as along the tab bar. The
 * head can be pulled down to put the tray away. A choice with more behind it
 * opens a page in the tray (sliding in as the tray resizes) with a back row.
 *
 * The tray shows in a window of its own, over a page, a sheet or the player
 * alike, and that window covers the whole screen, status bar included, so
 * the dim does too.
 */

/** One choice in a [GlassMenu]: a button, a tile, or a toggle at its head. */
@Immutable
class MenuItem(
    val label: String,
    val icon: ImageVector? = null,
    /** A second line under the label ("12 episodes"). */
    val detail: String? = null,
    /** An option that's on or off. Null for an action. */
    val checked: Boolean? = null,
    /** In red: removing, unsubscribing. */
    val destructive: Boolean = false,
    /** Stays open after the tap: an option you may flip more than once. */
    val keepOpen: Boolean = false,
    /** Opens another page of choices in the tray, instead of [onClick]. */
    val page: (() -> MenuPage)? = null,
    val onClick: () -> Unit = {}
)

/** A page opened from a [MenuItem]: its title, for the back row, and its choices. */
@Immutable
class MenuPage(
    val title: String,
    val groups: List<List<MenuItem>> = emptyList(),
    val quick: List<List<MenuItem>> = emptyList(),
    val wide: MenuItem? = null,
    /** Notes to read instead of choices (2.6.5). */
    val notes: MenuNotes? = null
)

/**
 * An episode's notes, read in the tray (2.6.5): the page keeps the size the
 * menu had and the notes scroll inside it.
 */
@Immutable
class MenuNotes(
    val html: String,
    /** Over the notes: when it came out and how long it is. */
    val eyebrow: String = "",
    /** A time in the notes, tapped: play from there. */
    val onTime: (Long) -> Unit = {}
)

/**
 * What the menu is about, at its head: the cover, a title, a line under it,
 * and icon toggles at its end ([actions], icon only).
 */
@Immutable
class MenuHeader(
    val title: String,
    val subtitle: String = "",
    val artUrl: String = "",
    val actions: List<MenuItem> = emptyList()
)

/**
 * A whole menu: the head, rows of buttons ([quick]: a row of two labeled
 * buttons, or one labeled and the rest icons), the one
 * wide button, and the tiles in groups.
 */
@Immutable
class MenuContent(
    val header: MenuHeader? = null,
    val quick: List<List<MenuItem>> = emptyList(),
    val wide: MenuItem? = null,
    val groups: List<List<MenuItem>> = emptyList(),
    /**
     * Material Glass: the same menu as its lines, one or two choices to a
     * line and four lines at the most. Null, it's made of the rest, one line
     * a choice. There's no title over it (it hangs from what it's about)
     * unless it has something to ask: [glassHeader].
     */
    val glass: List<List<MenuItem>>? = null,
    val glassHeader: MenuHeader? = null,
    /**
     * With Simple Menu on: the same choices as round buttons in a fan
     * (FanMenu.kt), known by their symbols, six at the most. Null where a
     * menu has no such form: a list to pick from, or a question.
     */
    val fan: List<MenuItem>? = null
)

/** Settings › Appearance › Dynamic color: a menu about a show takes that show's colors. */
val LocalDynamicColor = compositionLocalOf { false }

/**
 * Where a menu opens from, so its tray can grow out of it and fold back into
 * it. The ⋯ buttons set it for what they hold ([LocalMenuAnchor]); anything
 * else can be marked with [menuAnchor].
 */
@Stable
class MenuAnchor internal constructor() {
    internal var coords: LayoutCoordinates? = null
    /** Or just a place, in the app's window (TouchedAnchor). */
    internal var spot: Offset? = null
    /** The thing's own corner; null for a round button. [foot] is its lower two's, where they differ (a row in a group). */
    internal var corner: Dp? = null
    internal var foot: Dp? = null
    /** Held for its menu (2.4): how far it has swelled, 1 at rest (see holdForMenu). */
    internal val lift = Animatable(1f)
    /** [PressedAnchor]'s: the held thing's swell the moment its menu opened. */
    internal var scale = 1f

    /*
     * Material Glass: the finger that's holding, on the screen, for a menu
     * that opens round it. The page keeps the gesture after the menu's window
     * is up (Android gives a finger to the window it landed on until it
     * lifts), so it passes the finger on from here: slide onto a choice and
     * let go. [lifts] counts the times it has lifted.
     */
    internal var finger by mutableStateOf<Offset?>(null)
    internal var lifts by mutableIntStateOf(0)
    internal var following = false

    /**
     * It has gone looking since the menu opened, and not just rested where it
     * held. Let go on nothing then, it means to be out of the menu; let go
     * where it was, it's a menu held open, to be tapped.
     */
    internal var wandered = false
    internal var pressedAt: Offset? = null
}

/**
 * The page without the bars over it, as their blur records it. Something held
 * low on the page is lifted from here: in the window's copy the mini player
 * and the tab bar lie across it.
 */
internal val LocalPageItself = androidx.compose.runtime.staticCompositionLocalOf<dev.chrisbanes.haze.HazeState?> { null }

/** The anchor of the button a menu is composed in. */
val LocalMenuAnchor = compositionLocalOf<MenuAnchor?> { null }

@Composable
fun rememberMenuAnchor(): MenuAnchor = remember { MenuAnchor() }

/**
 * Long-press menus (a cover in Library or Discover): each cover keeps its own
 * anchor, and the one held lends its place here as its menu opens, so the
 * tray grows out of that cover.
 */
internal val PressedAnchor = MenuAnchor()

/** Lends this anchor's place to [PressedAnchor]; call it as a long-press opens its menu. */
internal fun MenuAnchor.press() {
    PressedAnchor.coords = coords
    PressedAnchor.corner = corner
    PressedAnchor.foot = foot
    PressedAnchor.scale = lift.value
    PressedAnchor.finger = finger
    PressedAnchor.following = finger != null
    PressedAnchor.pressedAt = finger
    PressedAnchor.wandered = false
}

/** [press], for a tap: the thing is lifted out of the page just the same, with no finger on it any more. */
internal fun MenuAnchor.tapped() {
    press()
    PressedAnchor.scale = 1f
    PressedAnchor.finger = null
    PressedAnchor.pressedAt = null
    PressedAnchor.following = false
}

/**
 * Marks this as where [anchor]'s menu opens from; [corner] when it isn't
 * round, and [foot] when its lower two are another. Held for its menu, it's
 * this that swells (see holdForMenu), about its own middle, so its place
 * stays the one the menu knows, and lifted it's cut to these corners.
 */
fun Modifier.menuAnchor(anchor: MenuAnchor, corner: Dp? = null, foot: Dp? = corner): Modifier {
    anchor.corner = corner
    anchor.foot = foot
    return this
        .onGloballyPositioned { anchor.coords = it }
        .graphicsLayer {
            val k = anchor.lift.value
            scaleX = k
            scaleY = k
        }
}

/**
 * Tap, or hold for [anchor]'s menu, the way every held menu works (2.4,
 * after 3D Touch): no highlight (the default drew a hard-cornered gray square
 * round a held cover), the thing giving a little under the finger and then
 * swelling as it's held, a beat as the menu opens, and the menu growing out
 * of it over the page, blurred, with it lifted sharp above (see TrayWindow).
 * [onHold] null: just a tap.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun Modifier.holdForMenu(
    anchor: MenuAnchor,
    onClick: () -> Unit,
    enabled: Boolean = true,
    onHold: (() -> Unit)?
): Modifier {
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val haptics = rememberHaptics()
    val scope = rememberCoroutineScope()
    val density = LocalDensity.current
    // The press shows a beat after the finger lands (it might be a scroll),
    // so the swell runs that much short of the hold, to arrive as it opens.
    val swellMs = (LocalViewConfiguration.current.longPressTimeoutMillis.toInt() - 100).coerceAtLeast(200)
    var swell by remember { mutableFloatStateOf(1f) }
    LaunchedEffect(pressed, onHold != null) {
        if (pressed && onHold == null) {
            // Nothing to hold for: it just gives, as any card does (pressGive).
            anchor.lift.animateTo(Motion.pressScale, Motion.fine(Motion.hold()))
        } else if (pressed) {
            // A few dp bigger, whatever its size: a cover grows by about
            // 5%, a row by 2%, never more than 6%.
            val side = anchor.coords?.takeIf { it.isAttached }?.size?.let { max(it.width, it.height).toFloat() } ?: 0f
            swell = 1f + if (side > 0f) min(HeldSwellMax, with(density) { HeldSwellBy.toPx() } / side) else HeldSwellMax
            anchor.lift.animateTo(
                swell,
                keyframes {
                    durationMillis = swellMs
                    Motion.pressScale at 90 using FastOutSlowInEasing
                }
            )
        } else {
            anchor.lift.animateTo(1f, Motion.fine(Motion.release()))
        }
    }
    val follow = if (onHold == null || (com.glasscast.app.ui.liquid.LocalLiquid.current == null && !LocalSimpleMenu.current)) Modifier else Modifier.pointerInput(anchor) {
        val astray = Astray.toPx()
        awaitEachGesture {
            val down = awaitFirstDown(requireUnconsumed = false, pass = androidx.compose.ui.input.pointer.PointerEventPass.Initial)
            fun screen(at: Offset): Offset? = anchor.coords?.takeIf { it.isAttached }?.let { it.positionOnScreen() + at }
            anchor.finger = screen(down.position)
            PressedAnchor.following = false
            while (true) {
                val event = awaitPointerEvent(androidx.compose.ui.input.pointer.PointerEventPass.Initial)
                val change = event.changes.firstOrNull { it.id == down.id } ?: break
                if (PressedAnchor.following) {
                    if (change.pressed) {
                        val here = screen(change.position)
                        PressedAnchor.finger = here
                        val from = PressedAnchor.pressedAt
                        if (here != null && from != null && (here - from).getDistance() > astray) PressedAnchor.wandered = true
                    }
                    change.consume()
                }
                if (!change.pressed) {
                    if (PressedAnchor.following) {
                        PressedAnchor.following = false
                        PressedAnchor.lifts++
                    }
                    break
                }
            }
        }
    }
    return this.then(follow).combinedClickable(
        interactionSource = interaction,
        indication = null,
        enabled = enabled,
        onClick = {
            onClick()
            haptics.touch()
        },
        onLongClick = onHold?.let { hold ->
            {
                haptics.play(Haptic.Hold)
                // Fully swollen as it opens, so the copy of the page the
                // menu takes has it at exactly the size it lifts at.
                scope.launch { anchor.lift.snapTo(swell) }
                anchor.press()
                PressedAnchor.scale = swell
                hold()
            }
        }
    )
}

/** How much a held thing swells: this much on its longer side, up to this share. */
private val HeldSwellBy = 8.dp
private const val HeldSwellMax = 0.06f

/** How far a finger goes, once a menu's open under it, before it's more than an unsteady hold. */
private val Astray = 34.dp

/** How hard the page behind a held thing's menu blurs. Through Liquid it's still a page. */
private fun heldBlur(glass: Boolean) = if (glass && com.glasscast.app.ui.liquid.GlassFinish.liquid) 7.dp else 18.dp

// 32dp at 12dp from the sides: round enough to sit over the tab bar's ends
// (its own are 30dp at 14dp) without them showing past its corners.
private val TrayCorner = 32.dp
private val TileCorner = 14.dp
private val InnerCorner = 10.dp
private val OuterCorner = 26.dp

/**
 * The menu. Compose it where it's opened from; [expanded] opens and closes it
 * (closing folds the tray back into [anchor] before it goes). [dark] keeps
 * it dark whatever the theme (the player's, which is dark itself). [artUrl]
 * is whose colors it takes, the head's cover unless said otherwise.
 */
@Composable
fun GlassMenu(
    expanded: Boolean,
    onDismiss: () -> Unit,
    content: MenuContent,
    dark: Boolean? = null,
    anchor: MenuAnchor? = LocalMenuAnchor.current,
    artUrl: String = content.header?.artUrl.orEmpty()
) {
    val simple = LocalSimpleMenu.current
    // Material Glass has no tray: its choices are pieces of glass that come
    // out of the button by themselves (MeltMenu).
    val pieces: (@Composable (TrayInk, TrayFrame, com.glasscast.app.ui.liquid.LiquidBackdrop?, Boolean, Raise) -> Unit) = { ink, frame, behind, ready, raise ->
        MeltMenu(
            content = content,
            tones = ink.tones ?: com.glasscast.app.ui.liquid.glassTones(ink.accent, ink.dark),
            glass = ink.over ?: com.glasscast.app.ui.liquid.glassTones(ink.accent, !ink.dark),
            behind = behind,
            ready = ready,
            open = expanded,
            anchor = frame.anchor,
            anchorCorner = frame.anchorCorner,
            held = anchor === PressedAnchor,
            top = frame.statusBottom,
            foot = frame.navTop,
            raise = raise.by,
            raised = { raise.done.value },
            fan = simple,
            onDismiss = onDismiss
        )
    }
    // Simple Menu in the other looks: the fan in their own buttons, and the
    // tray only for a page behind one of them (an episode's notes).
    var reading by remember { mutableStateOf<MenuPage?>(null) }
    LaunchedEffect(expanded) { if (expanded) reading = null }
    val round = content.fan?.takeIf { simple && it.isNotEmpty() && reading == null }
    val fan: (@Composable (TrayInk, TrayFrame, Offset) -> Unit)? = if (round == null) null else { ink, frame, origin ->
        val haptics = rememberHaptics()
        val held = anchor === PressedAnchor
        val middle = remember(frame.anchor, held) {
            PressedAnchor.finger?.takeIf { held }?.minus(origin) ?: frame.anchor?.center ?: Offset(0f, frame.navTop)
        }
        Fan(
            items = round,
            center = middle,
            held = held,
            open = expanded,
            ready = true,
            origin = { origin },
            top = frame.statusBottom,
            foot = frame.navTop,
            ink = ink.round?.ink ?: ink.on(false),
            hotInk = ink.round?.litInk ?: ink.on(true),
            danger = ink.round?.danger ?: MaterialTheme.colorScheme.error,
            button = { i, lit ->
                val t = ink.round
                if (t != null) Modifier.roundPiece(if (i < round.size) t.button else t.lit, t.lit, lit)
                else Modifier.trayPiece(ink, CircleShape, on = lit.value > 0.5f, seed = 71 + i, lit = lit)
            },
            plate = ink.round?.let { Modifier.background(it.button, RoundedCornerShape(percent = 50)) }
                ?: Modifier.trayPiece(ink, RoundedCornerShape(percent = 50), on = false, seed = 70, lit = remember { mutableStateOf(0f) }),
            cross = !held,
            crossInk = ink.round?.litInk ?: ink.on(false),
            onChoose = { item, _ ->
                haptics.play(Haptic.Tap)
                val page = item.page
                if (page != null) reading = page() else {
                    if (!item.keepOpen) onDismiss()
                    item.onClick()
                }
            },
            onDismiss = onDismiss
        )
    }
    TrayWindow(expanded, onDismiss, anchor, artUrl, dark, pieces, fan) { ink, pull ->
        var stack by remember { mutableStateOf(listOfNotNull(reading)) }
        LaunchedEffect(expanded) { if (expanded && reading == null) stack = emptyList() }
        val haptics = rememberHaptics()
        // The first page's height, for a page of notes to keep.
        var firstHeight by remember { mutableIntStateOf(0) }

        AnimatedContent(
            targetState = stack,
            transitionSpec = {
                val deeper = targetState.size >= initialState.size
                (slideInHorizontally(Motion.spatial()) { w -> if (deeper) w / 4 else -w / 4 } +
                    fadeIn(Motion.effects())) togetherWith
                    (slideOutHorizontally(Motion.spatial()) { w -> if (deeper) -w / 4 else w / 4 } +
                        fadeOut(Motion.fastEffects())) using
                    SizeTransform(clip = false) { _, _ ->
                        spring(dampingRatio = 0.9f, stiffness = 700f, visibilityThreshold = IntSize(1, 1))
                    }
            },
            label = "trayPage"
        ) { pages ->
            val page = pages.lastOrNull()
            val quick = page?.quick ?: content.quick
            val wide = if (page != null) page.wide else content.wide
            val groups = (page?.groups ?: content.groups).filter { it.isNotEmpty() }
            // Every choice numbered once, here, in order: buttons, the wide
            // one, the tiles. (A counter bumped while composing went wrong
            // when one group recomposed alone: its rows took the next
            // numbers, and faded out as a finger slid.)
            val quickStarts = quick.runningFold(0) { at, row -> at + row.size }
            val firstWide = quickStarts.last()
            val firstTile = firstWide + if (wide != null) 1 else 0
            val tileStarts = groups.runningFold(firstTile) { at, g -> at + g.size }

            fun choose(item: MenuItem) {
                haptics.play(if (item.checked != null) (if (item.checked) Haptic.ToggleOff else Haptic.ToggleOn) else Haptic.Tap)
                val next = item.page
                if (next != null) {
                    stack = stack + next()
                } else {
                    if (!item.keepOpen) onDismiss()
                    item.onClick()
                }
            }

            val scroll = rememberScrollState()
            val spots = remember(pages) { HashMap<Int, Pair<LayoutCoordinates, MenuItem>>() }
            var hovered by remember(pages) { mutableIntStateOf(-1) }
            val here = remember(pages) { arrayOfNulls<LayoutCoordinates>(1) }

            val notes = page?.notes
            if (page != null && notes != null) {
                Column(
                    if (firstHeight > 0) Modifier.height(with(LocalDensity.current) { firstHeight.toDp() })
                    else Modifier.heightIn(max = 520.dp)
                ) {
                    BackTile(page.title, ink) {
                        haptics.play(Haptic.Tap)
                        stack = stack.dropLast(1)
                    }
                    Spacer(Modifier.height(10.dp))
                    Column(
                        Modifier
                            .weight(1f, fill = false)
                            .verticalScroll(rememberScrollState())
                            .padding(horizontal = 10.dp)
                    ) {
                        if (notes.eyebrow.isNotBlank()) {
                            Text(
                                text = notes.eyebrow,
                                style = MaterialTheme.typography.labelMedium,
                                color = ink.muted
                            )
                            Spacer(Modifier.height(12.dp))
                        }
                        ShowNotes(
                            html = notes.html,
                            accent = ink.accent,
                            color = ink.ink.copy(alpha = 0.88f),
                            onSeekTo = { ms ->
                                onDismiss()
                                notes.onTime(ms)
                            }
                        )
                        Spacer(Modifier.height(12.dp))
                    }
                }
            }
            if (notes == null) Column(
                if (page == null) Modifier.onSizeChanged { firstHeight = it.height } else Modifier
            ) {
                if (page == null && content.header != null) {
                    TrayHeader(content.header, ink, pull, onAction = ::choose)
                    Spacer(Modifier.height(14.dp))
                }
                if (page != null) {
                    BackTile(page.title, ink) {
                        haptics.play(Haptic.Tap)
                        stack = stack.dropLast(1)
                    }
                    Spacer(Modifier.height(10.dp))
                }
                Column(
                    Modifier
                        // Taller than the screen allows, the choices scroll
                        // under the head; otherwise the tray fits them.
                        .weight(1f, fill = false)
                        .onGloballyPositioned { here[0] = it }
                        .pointerInput(pages) {
                            awaitEachGesture {
                                val down = awaitFirstDown(requireUnconsumed = false)
                                if (scroll.maxValue > 0) return@awaitEachGesture
                                var sliding = false
                                try {
                                    while (true) {
                                        val event = awaitPointerEvent()
                                        val change = event.changes.firstOrNull { it.id == down.id } ?: break
                                        if (!change.pressed) {
                                            if (sliding) {
                                                change.consume()
                                                val chosen = spots[hovered]?.second
                                                hovered = -1
                                                if (chosen != null) choose(chosen)
                                            }
                                            break
                                        }
                                        if (!sliding && (change.position - down.position).getDistance() > viewConfiguration.touchSlop) {
                                            sliding = true
                                        }
                                        if (sliding) {
                                            change.consume()
                                            val at = here[0]?.takeIf { it.isAttached }?.localToWindow(change.position) ?: continue
                                            val over = spots.entries.firstOrNull { (_, spot) ->
                                                spot.first.isAttached && spot.first.boundsInWindow().contains(at)
                                            }?.key ?: -1
                                            if (over != hovered) {
                                                hovered = over
                                                if (over >= 0) haptics.play(Haptic.Tick)
                                            }
                                        }
                                    }
                                } finally {
                                    hovered = -1
                                }
                            }
                        }
                        .verticalScroll(scroll)
                ) {
                    quick.forEachIndexed { r, row ->
                        Row(
                            Modifier
                                .fillMaxWidth()
                                .height(52.dp),
                            horizontalArrangement = Arrangement.spacedBy(if (ink.sea != null) 7.dp else 5.dp)
                        ) {
                            // Three or more: the first is the wide labeled
                            // one, the rest icons.
                            val packed = row.size > 2
                            row.forEachIndexed { i, item ->
                                val index = quickStarts[r] + i
                                QuickButton(
                                    item = item,
                                    ink = ink,
                                    shape = joinedShape(i, row.size),
                                    iconOnly = packed && i > 0,
                                    weight = if (packed && i == 0) 2.6f else 1f,
                                    lit = hovered == index,
                                    seed = 31 + index,
                                    onPlaced = { spots[index] = it to item },
                                    onClick = { choose(item) }
                                )
                            }
                        }
                        Spacer(Modifier.height(if (ink.sea != null) 8.dp else 6.dp))
                    }
                    if (wide != null) {
                        WideButton(
                            item = wide,
                            ink = ink,
                            lit = hovered == firstWide,
                            onPlaced = { spots[firstWide] = it to wide },
                            onClick = { choose(wide) }
                        )
                        Spacer(Modifier.height(8.dp))
                    }
                    groups.forEachIndexed { g, group ->
                        if (g > 0) Spacer(Modifier.height(8.dp))
                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            group.forEachIndexed { i, item ->
                                val index = tileStarts[g] + i
                                MenuTile(
                                    item = item,
                                    ink = ink,
                                    lit = hovered == index,
                                    onPlaced = { spots[index] = it to item },
                                    onClick = { choose(item) }
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

/** The colors a [GlassPanel]'s own content is drawn in, and a sheet that wants to look like a tray. */
@Immutable
class TrayColors(
    /** The tray itself. */
    val tray: Color,
    val ink: Color,
    val muted: Color,
    val accent: Color,
    /** A tile's fill, for a chip or a card inside the panel. */
    val tile: Color,
    val dark: Boolean
)

/**
 * The tray's colors in this look, for a sheet that should match the menus
 * (History, 2.3): [artUrl]'s when dynamic color is on, the look's own
 * otherwise.
 */
@Composable
fun trayColors(artUrl: String = "", dark: Boolean? = null): TrayColors {
    val ink = trayInk(artUrl, dark)
    return remember(ink) { TrayColors(ink.tray, ink.ink, ink.muted, ink.accent, ink.tile, ink.dark) }
}

/**
 * A tray with something to read or fill in rather than choices (2.3: a
 * show's description from the ⓘ on its page, adding a show by its feed):
 * the same window, head, materials and growing out of [anchor] as
 * [GlassMenu], and [body] under the head, scrolling when it's long.
 */
@Composable
fun GlassPanel(
    expanded: Boolean,
    onDismiss: () -> Unit,
    header: MenuHeader,
    anchor: MenuAnchor? = LocalMenuAnchor.current,
    dark: Boolean? = null,
    artUrl: String = header.artUrl,
    /**
     * Under the body and held there while it scrolls (2.4, the update's
     * tray): [foot] (a line of status, a progress bar), then [wide] and
     * [tiles] in the menus' own buttons. A choice closes the tray unless
     * it's keepOpen.
     */
    foot: (@Composable ColumnScope.(TrayColors) -> Unit)? = null,
    wide: MenuItem? = null,
    tiles: List<MenuItem> = emptyList(),
    body: @Composable ColumnScope.(TrayColors) -> Unit
) {
    TrayWindow(expanded, onDismiss, anchor, artUrl, dark) { ink, pull ->
        val colors = remember(ink) { TrayColors(ink.tray, ink.ink, ink.muted, ink.accent, ink.tile, ink.dark) }
        val haptics = rememberHaptics()
        fun choose(item: MenuItem) {
            haptics.play(Haptic.Tap)
            if (!item.keepOpen) onDismiss()
            item.onClick()
        }
        Column {
            TrayHeader(header, ink, pull, onAction = {
                if (it.checked == null) choose(it) else {
                    haptics.play(if (it.checked) Haptic.ToggleOff else Haptic.ToggleOn)
                    it.onClick()
                }
            })
            Spacer(Modifier.height(14.dp))
            Column(
                Modifier
                    .weight(1f, fill = false)
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 4.dp)
            ) {
                body(colors)
            }
            if (foot != null) {
                Spacer(Modifier.height(12.dp))
                Column(Modifier.padding(horizontal = 4.dp)) { foot(colors) }
            }
            if (wide != null) {
                Spacer(Modifier.height(12.dp))
                WideButton(item = wide, ink = ink, lit = false, onPlaced = {}, onClick = { choose(wide) })
            }
            if (tiles.isNotEmpty()) {
                Spacer(Modifier.height(8.dp))
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    tiles.forEach { item ->
                        MenuTile(item = item, ink = ink, lit = false, onPlaced = {}, onClick = { choose(item) })
                    }
                }
            }
        }
    }
}

/**
 * [TrayWindow] for [SheetPanel]: what's in it is the caller's, drawn in the
 * tray's own colors all through, and `head` is the menus' own head.
 */
@Composable
internal fun TrayPanel(
    expanded: Boolean,
    onDismiss: () -> Unit,
    onGone: () -> Unit,
    anchor: MenuAnchor?,
    dark: Boolean?,
    atTop: Boolean,
    tall: Boolean,
    body: @Composable (TrayColors, head: @Composable (MenuHeader, (@Composable () -> Unit)?) -> Unit) -> Unit
) {
    TrayWindow(expanded, onDismiss, anchor, "", dark, toTop = atTop, tall = tall, onGone = onGone) { ink, pull ->
        val colors = remember(ink) { TrayColors(ink.tray, ink.ink, ink.muted, ink.accent, ink.tile, ink.dark) }
        val inside: @Composable () -> Unit = {
            CompositionLocalProvider(androidx.compose.material3.LocalContentColor provides ink.ink) {
                body(colors) { header, lead -> TrayHeader(header, ink, pull, lead) {} }
            }
        }
        val look = com.glasscast.app.ui.liquid.LocalLiquid.current
        if (look == null || ink.tones == null || ink.over == null) inside() else {
            // On glass, everything a page would set in its own cards is a
            // tint of what's under it instead.
            val pane = remember(ink) { com.glasscast.app.ui.liquid.paneTokens(ink.tones, ink.over) }
            CompositionLocalProvider(com.glasscast.app.ui.liquid.LocalLiquid provides pane) {
                MaterialTheme(colorScheme = remember(pane) { com.glasscast.app.ui.liquid.liquidScheme(pane) }, typography = MaterialTheme.typography, content = inside)
            }
        }
    }
}

/**
 * Material Glass: what opened a menu near the foot of the screen comes up to
 * make room for it underneath: how far, and how much of that it has come.
 */
@Stable
private class Raise {
    val by = mutableFloatStateOf(0f)
    val done = Animatable(0f)
}

/** Pulling the tray's head away (down at the foot, up at the top): how far, and letting go. */
private class TrayPull(val onPull: (Float) -> Unit, val onRelease: () -> Unit)

/**
 * Where things are, in the tray window's pixels: what it grows from, the
 * foot of the status bar, the top of the gesture bar, and the screen's foot.
 */
private data class TrayFrame(
    val anchor: Rect?,
    val anchorCorner: Float?,
    val anchorFoot: Float?,
    val statusBottom: Float,
    val navTop: Float,
    val screenBottom: Float
)

/**
 * Both ways, the spring the cover flies on between the mini player and the
 * full player (SharedElements' ArtBounds): a little bounce as it arrives,
 * settling rather than stopping. 2.3's first springs were quicker and
 * stiffer than that, and the menus read as snappier than the rest of the app.
 */
private val TrayOpen get() = if (Motion.lively) spring(dampingRatio = 0.64f, stiffness = 300f, visibilityThreshold = Motion.FINE) else spring(dampingRatio = 0.86f, stiffness = 320f, visibilityThreshold = Motion.FINE)
private val TrayClose = spring<Float>(dampingRatio = 0.86f, stiffness = 320f)

/** 0 below [from], 1 above [to], eased between (smoothstep). */
private fun ease(from: Float, to: Float, x: Float): Float {
    val t = ((x - from) / (to - from)).coerceIn(0f, 1f)
    return t * t * (3f - 2f * t)
}

/**
 * The window, the dim and the tray's growing out of [anchor] and back, with
 * [body] in the tray. Nothing at all is composed while it's closed, so a list
 * of rows, each with its ⋯, costs nothing until one opens.
 *
 * Where it settles: opened from the top half of the screen, just under what
 * opened it, growing down; from the bottom half (or from nothing), at the
 * foot, over the tab bar exactly, so none of the bar shows under it. Either
 * way never taller than 55% of the screen; its choices scroll past that.
 */
@Composable
private fun TrayWindow(
    expanded: Boolean,
    onDismiss: () -> Unit,
    anchor: MenuAnchor?,
    artUrl: String,
    dark: Boolean?,
    /** Material Glass: drawn over the page in place of the tray. Given the page to refract, and whether it's been copied yet. */
    pieces: (@Composable (TrayInk, TrayFrame, com.glasscast.app.ui.liquid.LiquidBackdrop?, Boolean, Raise) -> Unit)? = null,
    /** Simple Menu in the other looks: drawn over the page in place of the tray, while there is one. Given where this window is on the screen. */
    fan: (@Composable (TrayInk, TrayFrame, Offset) -> Unit)? = null,
    /** At the top of the screen wherever it was opened from: it's typed in, and the keyboard has the foot. */
    toTop: Boolean = false,
    /** May take most of the screen. */
    tall: Boolean = false,
    /** It has folded away. */
    onGone: () -> Unit = {},
    body: @Composable (TrayInk, TrayPull) -> Unit
) {
    var showing by remember { mutableStateOf(false) }
    if (!expanded && !showing) return

    // 0 is the button, 1 the tray. Everything else (the dim, the tray's
    // body, its choices) is read from this one number, so the fades move
    // with the shape instead of on clocks of their own.
    val grow = remember { Animatable(0f) }
    var closing by remember { mutableStateOf(false) }
    LaunchedEffect(expanded) {
        if (expanded) {
            showing = true
            closing = false
            grow.animateTo(1f, TrayOpen)
        } else {
            closing = true
            grow.animateTo(0f, TrayClose)
            showing = false
            onGone()
        }
    }
    // Opening, the choices come up once the shape has some size. Closing,
    // the choices are gone in the first
    // frame or two, and the shape goes back solid, all the way into the
    // button, fading only once it's the button's size. Into something big
    // (a held cover) it fades earlier instead: landing solid there, it sat
    // on the cover as a dark square for a moment (Discover, 2.3's first build).
    val choicesAlpha: (Float) -> Float = { g -> if (closing) ease(0.8f, 0.98f, g) else ease(0.15f, 0.7f, g) }
    val bodyAlpha: (Float, Boolean) -> Float = { g, small ->
        when {
            !closing -> ease(0.02f, 0.2f, g)
            small -> ease(0.008f, 0.06f, g)
            else -> ease(0.08f, 0.45f, g)
        }
    }

    // A page opened from the fan: the tray grows out of what the fan was round
    // as any does, under a dim that's already there.
    var fanned by remember { mutableStateOf(false) }
    var regrown by remember { mutableStateOf(false) }
    LaunchedEffect(expanded, fan != null) {
        if (!expanded) return@LaunchedEffect
        if (fan != null) fanned = true else if (fanned) {
            fanned = false
            regrown = true
            grow.snapTo(0f)
            grow.animateTo(1f, TrayOpen)
        }
    }
    LaunchedEffect(expanded) { if (!expanded) { regrown = false; fanned = false } }
    val dimmed: () -> Float = { if (regrown && !closing) 1f else grow.value.coerceIn(0f, 1f) }

    val raise = remember { Raise() }
    LaunchedEffect(expanded) {
        raise.done.animateTo(if (expanded) 1f else 0f, spring(dampingRatio = 0.9f, stiffness = if (expanded) 420f else 520f, visibilityThreshold = 0.001f))
    }

    val ink = trayInk(artUrl, dark)
    val density = LocalDensity.current
    val hostView = LocalView.current

    // Held (2.4, after 3D Touch): the page blurs behind the menu and what was
    // held stays sharp over it, lifted, at the size it swelled to. Both are
    // the same copy of the page, at full size, taken as the menu opens
    // (Android 12 and up; before that, the plain dim).
    val lifted = anchor === PressedAnchor && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S
    var page by remember { mutableStateOf<ImageBitmap?>(null) }
    var pageSize by remember { mutableStateOf(IntSize.Zero) }
    var liftedScale by remember { mutableFloatStateOf(1f) }
    val pageItself = LocalPageItself.current
    var bare by remember { mutableStateOf<ImageBitmap?>(null) }
    var bareAt by remember { mutableStateOf(Offset.Zero) }
    val ground = MaterialTheme.colorScheme.background
    val liftClip = remember { Path() }
    LaunchedEffect(expanded) { if (expanded) liftedScale = PressedAnchor.scale.coerceAtLeast(1f) }

    // Glass (2.3): the tray is real glass over the screen it opened from,
    // as the player's panel is over its picture: blurred, its color pushed,
    // bent at the rim. What's behind is copied once as it opens (it doesn't
    // move while a menu's up), at half size, and laid where it was. Until
    // the copy is in (and on phones before Android 12), the frosted pane.
    val graphics = LocalGraphicsContext.current
    val glassWanted = ink.glass && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S
    val behind = remember { com.glasscast.app.ui.liquid.LiquidBackdrop() }
    var behindReady by remember { mutableStateOf(false) }
    LaunchedEffect(expanded, glassWanted, lifted) {
        if (!expanded || !(glassWanted || lifted)) return@LaunchedEffect
        val window = hostView.context.findActivity()?.window ?: return@LaunchedEffect
        val decor = window.decorView
        val w = decor.width
        val h = decor.height
        if (w <= 0 || h <= 0) return@LaunchedEffect
        // Half size is plenty under the glass; what's held needs it whole.
        val shrink = if (lifted) 1 else 2
        val copy = android.graphics.Bitmap.createBitmap((w / shrink).coerceAtLeast(1), (h / shrink).coerceAtLeast(1), android.graphics.Bitmap.Config.ARGB_8888)
        val copied = kotlinx.coroutines.suspendCancellableCoroutine<Boolean> { done ->
            runCatching {
                android.view.PixelCopy.request(
                    window,
                    copy,
                    { result -> if (done.isActive) done.resumeWith(Result.success(result == android.view.PixelCopy.SUCCESS)) },
                    android.os.Handler(android.os.Looper.getMainLooper())
                )
            }.onFailure { if (done.isActive) done.resumeWith(Result.success(false)) }
        }
        if (!copied) return@LaunchedEffect
        val image = copy.asImageBitmap()
        if (lifted) {
            // Down where the bars are: the page by itself, or they'd be lifted with it.
            // Not in the player, which is over the page and the bars both.
            val low = PlayerDepth.floatValue < 0.01f && PressedAnchor.coords?.takeIf { it.isAttached }?.let { it.positionInRoot().y + it.size.height > h - with(density) { 190.dp.toPx() } } == true
            val own = if (low) pageItself?.areas?.firstOrNull { it.contentLayer != null } else null
            bare = own?.let { area ->
                bareAt = area.positionOnScreen
                runCatching { area.contentLayer?.takeUnless { it.isReleased }?.toImageBitmap() }.getOrNull()
            }
            pageSize = IntSize(w, h)
            page = image
        }
        if (!glassWanted) return@LaunchedEffect
        val layer = behind.layer?.takeUnless { it.isReleased } ?: graphics.createGraphicsLayer().also { behind.layer = it }
        layer.record(density, LayoutDirection.Ltr, IntSize(w, h)) {
            drawImage(image, dstSize = IntSize(w, h), filterQuality = FilterQuality.Low)
        }
        behind.size = IntSize(w, h)
        // The page's own color, which is what's down its side: the glass
        // looks for what's different from it (MELT_AGSL's busy).
        behind.ground = (2..7).map { copy.getPixel(1, copy.height * it / 10) }.groupingBy { it }.eachCount().maxBy { it.value }.key.let { Color(it).copy(alpha = 1f) }
        behind.ready = true
        behindReady = true
    }
    DisposableEffect(Unit) {
        onDispose {
            behind.layer?.let { runCatching { graphics.releaseGraphicsLayer(it) } }
            behind.layer = null
            behind.ready = false
        }
    }
    // The app's own insets and window, read here: the tray's window is laid
    // out over the whole screen and can't be trusted to report them.
    val navBottom = WindowInsets.navigationBars.getBottom(density).toFloat()
    val statusTop = WindowInsets.statusBars.getTop(density).toFloat()
    val hostLightBars = remember(hostView) {
        hostView.context.findActivity()?.window?.let { WindowCompat.getInsetsController(it, hostView).isAppearanceLightStatusBars }
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)
    ) {
        // The picture behind the page (ui/scenery) is behind the page, not in here.
        CompositionLocalProvider(com.glasscast.app.ui.scenery.LocalScenery provides null) {
        val view = LocalView.current
        DisposableEffect(view) {
            (view.parent as? DialogWindowProvider)?.window?.let { coverScreen(it, view, hostLightBars) }
            onDispose { }
        }
        var frame by remember { mutableStateOf<TrayFrame?>(null) }
        var windowAt by remember { mutableStateOf(Offset.Zero) }
        // Opened from the top half: settle under the button, if there's room.
        val atTop = toTop || frame?.let { f ->
            val a = f.anchor
            a != null && a.center.y < f.screenBottom / 2f &&
                f.navTop - a.bottom > with(density) { 260.dp.toPx() }
        } == true
        val pullBy = remember { Animatable(0f) }
        val scope = rememberCoroutineScope()
        val pull = remember(atTop) {
            TrayPull(
                onPull = { dy ->
                    scope.launch {
                        val to = pullBy.value + dy
                        pullBy.snapTo(if (atTop) to.coerceAtMost(0f) else to.coerceAtLeast(0f))
                    }
                },
                onRelease = {
                    scope.launch {
                        if (kotlin.math.abs(pullBy.value) > with(density) { 90.dp.toPx() }) onDismiss()
                        pullBy.animateTo(0f, Motion.release())
                    }
                }
            )
        }

        Box(
            Modifier
                .fillMaxSize()
                .onGloballyPositioned { box ->
                    // Everything in this window's terms: the button (in the
                    // app's window), the status bar, the foot of the screen.
                    val origin = box.positionOnScreen()
                    windowAt = origin
                    val from = anchor?.coords?.takeIf { it.isAttached }?.let { c ->
                        Rect(c.positionOnScreen() - origin, Size(c.size.width.toFloat(), c.size.height.toFloat()))
                    } ?: frame?.anchor ?: anchor?.spot?.let { s ->
                        val on = IntArray(2).also { hostView.rootView.getLocationOnScreen(it) }
                        Rect(Offset(s.x + on[0] - origin.x, s.y + on[1] - origin.y), with(density) { 24.dp.toPx() })
                    }
                    val at = IntArray(2).also { hostView.rootView.getLocationOnScreen(it) }
                    behind.origin = Offset(at[0] - origin.x, at[1] - origin.y)
                    val foot = (at[1] + hostView.rootView.height - origin.y).coerceAtMost(box.size.height.toFloat())
                    val next = TrayFrame(
                        anchor = from,
                        anchorCorner = anchor?.corner?.let { with(density) { it.toPx() } },
                        anchorFoot = anchor?.foot?.let { with(density) { it.toPx() } },
                        statusBottom = (statusTop - origin.y).coerceAtLeast(0f),
                        navTop = foot - navBottom,
                        screenBottom = foot
                    )
                    if (next != frame) frame = next
                }
        ) {
            // Held: the page, blurred, coming in with the menu.
            val pageImage = page
            if (pageImage != null) {
                Box(
                    Modifier
                        .fillMaxSize()
                        .graphicsLayer {
                            alpha = dimmed()
                            val r = heldBlur(ink.glass).toPx()
                            renderEffect = BlurEffect(r, r, TileMode.Clamp)
                        }
                        .drawBehind {
                            val o = behind.origin
                            drawImage(pageImage, dstOffset = IntOffset(o.x.roundToInt(), o.y.roundToInt()), dstSize = pageSize)
                        }
                )
            }
            // Frosted: the page goes a little out of focus under any of its menus.
            else if (behindReady && com.glasscast.app.ui.liquid.GlassFinish.pageBlur > 0.dp) Box(
                Modifier
                    .fillMaxSize()
                    .graphicsLayer {
                        alpha = dimmed()
                        val r = com.glasscast.app.ui.liquid.GlassFinish.pageBlur.toPx()
                        renderEffect = BlurEffect(r, r, TileMode.Clamp)
                    }
                    .drawBehind {
                        behind.layer?.takeUnless { it.isReleased }?.let { translate(behind.origin.x, behind.origin.y) { drawLayer(it) } }
                    }
            )
            // The page dims under it, the whole screen (less over the blur).
            Box(
                Modifier
                    .fillMaxSize()
                    .graphicsLayer { alpha = dimmed() }
                    .background(
                        Color.Black.copy(
                            alpha = when {
                                pageImage != null -> if (ink.dark) 0.30f else 0.14f
                                // Pieces of glass over a page that's still there.
                                ink.glass -> if (ink.dark) 0.26f else 0.10f
                                ink.dark -> 0.46f
                                else -> 0.30f
                            }
                        )
                    )
                    .clickable(remember { MutableInteractionSource() }, indication = null, onClick = onDismiss)
            )
            // What was held, sharp over the blur at the size it swelled to.
            // Closing, it settles back to its own size as the blur clears,
            // and fades at the very end (if what was held is gone, it goes
            // with the menu rather than staying a beat).
            if (pageImage != null) {
                Box(
                    Modifier
                        .fillMaxSize()
                        .graphicsLayer {
                            alpha = if (closing) ease(0f, 0.25f, grow.value) else 1f
                        }
                        .drawBehind {
                            val up = raise.by.floatValue * raise.done.value
                            val a = frame?.anchor?.translate(0f, -up) ?: return@drawBehind
                            val s0 = liftedScale
                            val q = grow.value.coerceIn(0f, 1f)
                            val k = if (closing) mix(1f, s0, q) else s0
                            val corner = (frame?.anchorCorner ?: (min(a.width, a.height) / 2f)) * k
                            val c = a.center
                            // Half a dp inside it: its own edge is already
                            // blended with the page it's cut from, and that
                            // came along as a pale line round it.
                            // (Sea Glass's cards have a hairline there, and paper behind them.)
                            val trim = if (ink.sea != null) 0f else 0.5.dp.toPx()
                            val hw = a.width * k / 2f - trim
                            val hh = a.height * k / 2f - trim
                            liftClip.reset()
                            val high = CornerRadius((corner - trim).coerceAtLeast(0f))
                            val low = CornerRadius(((frame?.anchorFoot?.times(k) ?: corner) - trim).coerceAtLeast(0f))
                            liftClip.addRoundRect(RoundRect(Rect(c.x - hw, c.y - hh, c.x + hw, c.y + hh), high, high, low, low))
                            clipPath(liftClip) {
                                scale(k / s0, pivot = c) {
                                    val sharp = bare
                                    if (sharp != null) {
                                        drawRect(ground)
                                        drawImage(sharp, topLeft = Offset(bareAt.x - windowAt.x, bareAt.y - windowAt.y - up))
                                    } else {
                                        val o = behind.origin
                                        drawImage(pageImage, dstOffset = IntOffset(o.x.roundToInt(), (o.y - up).roundToInt()), dstSize = pageSize)
                                    }
                                }
                            }
                        }
                )
            }
            val f = frame
            if (f != null && ink.glass && pieces != null) {
                pieces(ink, f, if (behindReady) behind else null, behindReady || !glassWanted, raise)
            } else if (f != null && fan != null) {
                fan(ink, f, windowAt)
            } else if (f != null) {
                Layout(
                    content = {
                        Box(
                            trayMaterial(ink, if (behindReady) behind else null)
                                // A tap between its choices stays on the tray
                                // instead of falling through to the dim.
                                .pointerInput(Unit) { awaitPointerEventScope { while (true) awaitPointerEvent() } }
                        ) {
                            Box(
                                Modifier
                                    .graphicsLayer { alpha = choicesAlpha(grow.value) }
                                    .padding(14.dp)
                            ) {
                                body(ink, pull)
                            }
                        }
                    },
                    modifier = Modifier.fillMaxSize()
                ) { measurables, constraints ->
                    val side = 12.dp.roundToPx()
                    val w = (constraints.maxWidth - side * 2).coerceAtMost(520.dp.roundToPx()).coerceAtLeast(0)
                    // The tab bar's foot: it stands 8dp over the gesture bar in every look.
                    val foot = f.navTop - 8.dp.toPx()
                    val tallest = f.screenBottom * if (tall) 0.80f else 0.55f
                    val ceiling = f.statusBottom + (if (toTop) 10.dp else 16.dp).toPx()
                    val topY = if (toTop) ceiling else if (atTop) f.anchor!!.bottom + 10.dp.toPx() else 0f
                    // One that may be tall comes up over what opened it rather than being cut short.
                    val room = if (atTop && !tall) foot - topY else foot - ceiling
                    val tray = measurables.first().measure(
                        Constraints(minWidth = w, maxWidth = w, minHeight = 0, maxHeight = minOf(tallest, room).roundToInt().coerceAtLeast(0))
                    )
                    val corner = TrayCorner.toPx()
                    val lift = 16.dp.toPx()
                    val nub = 28.dp.toPx()
                    layout(constraints.maxWidth, constraints.maxHeight) {
                        val x = (constraints.maxWidth - w) / 2
                        val h = tray.height.toFloat()
                        val y = (if (atTop) minOf(topY, foot - h).coerceAtLeast(ceiling) else foot - h).roundToInt()
                        val target = Rect(x.toFloat(), y.toFloat(), x + w.toFloat(), y + h)
                        // No button to grow from: a small pill at the tray's foot.
                        val from = f.anchor ?: Rect(target.center.x - nub, target.bottom - nub * 2, target.center.x + nub, target.bottom)
                        val fromCorner = f.anchorCorner ?: (min(from.width, from.height) / 2f)
                        val small = max(from.width, from.height) <= 72.dp.toPx()
                        tray.placeWithLayer(x, y) {
                            val g = grow.value
                            val q = g.coerceIn(0f, 1f)
                            // The shape travels from the button to the tray
                            // (a little past it, on the spring), widening;
                            // the tray inside is drawn at its full size,
                            // centered on the shape and hanging from the
                            // side nearest the button (its top under a
                            // button above, its foot at the foot), so the
                            // choices nearest the button show first.
                            val rw = mix(from.width, target.width, q)
                            val rh = mix(from.height, target.height, q)
                            translationX = mix(from.center.x, target.center.x, g) - target.center.x
                            translationY = pullBy.value + if (atTop) {
                                mix(from.top, target.top, g) - target.top
                            } else {
                                mix(from.bottom, target.bottom, g) - target.bottom
                            }
                            shape = MorphShape((w - rw) / 2f, if (atTop) 0f else h - rh, rw, rh, mix(fromCorner, corner, q))
                            clip = true
                            alpha = bodyAlpha(g, small)
                            // Glass is flat, and the dim already lifts it off the page.
                            shadowElevation = if (ink.glass) 0f else lift * q * if (ink.dark) 0.5f else 1f
                            ambientShadowColor = Color.Black.copy(alpha = 0.4f)
                            spotShadowColor = Color.Black.copy(alpha = 0.4f)
                        }
                    }
                }
            }
        }
        }
    }
}

private fun mix(a: Float, b: Float, t: Float) = a + (b - a) * t

/** The growing shape: a rounded rect inside the tray's own bounds. */
private data class MorphShape(val left: Float, val top: Float, val width: Float, val height: Float, val radius: Float) : Shape {
    override fun createOutline(size: Size, layoutDirection: LayoutDirection, density: Density): Outline {
        val r = radius.coerceIn(0f, min(width, height) / 2f)
        return Outline.Rounded(RoundRect(left, top, left + width, top + height, CornerRadius(r)))
    }
}

/**
 * The tray's window over the whole display, status bar, cutout and gesture
 * bar included, from its top corner: a dialog's window otherwise stops short
 * of the top and paints its own black bar under the gestures, and the dim
 * stopped short with it. No dim, bar colors or animation of its own, and the
 * app's status bar icons kept.
 */
@Suppress("DEPRECATION")
private fun coverScreen(w: Window, view: View, lightBars: Boolean?) {
    w.setDimAmount(0f)
    w.clearFlags(
        WindowManager.LayoutParams.FLAG_DIM_BEHIND or
            WindowManager.LayoutParams.FLAG_TRANSLUCENT_STATUS or
            WindowManager.LayoutParams.FLAG_TRANSLUCENT_NAVIGATION
    )
    w.setWindowAnimations(0)
    w.addFlags(
        WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS or
            WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
            WindowManager.LayoutParams.FLAG_DRAWS_SYSTEM_BAR_BACKGROUNDS
    )
    w.statusBarColor = android.graphics.Color.TRANSPARENT
    w.navigationBarColor = android.graphics.Color.TRANSPARENT
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
        w.isStatusBarContrastEnforced = false
        w.isNavigationBarContrastEnforced = false
    }
    val (width, height) = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
        w.windowManager.currentWindowMetrics.bounds.let { it.width() to it.height() }
    } else {
        android.util.DisplayMetrics().also { w.windowManager.defaultDisplay.getRealMetrics(it) }.let { it.widthPixels to it.heightPixels }
    }
    w.attributes = w.attributes.also {
        it.gravity = android.view.Gravity.TOP or android.view.Gravity.START
        it.x = 0
        it.y = 0
        it.width = width
        it.height = height
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            it.layoutInDisplayCutoutMode = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS
            } else {
                WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
            }
        }
    }
    WindowCompat.setDecorFitsSystemWindows(w, false)
    if (lightBars != null) {
        WindowCompat.getInsetsController(w, view).apply {
            isAppearanceLightStatusBars = lightBars
            isAppearanceLightNavigationBars = lightBars
        }
    }
}

private tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}

/** The tray's colors and materials, in each look. */
@Immutable
private class TrayInk(
    val tray: Color,
    val tile: Color,
    val button: Color,
    val buttonOn: Color,
    val ink: Color,
    val muted: Color,
    val accent: Color,
    val hairline: Color?,
    val dark: Boolean,
    val glass: Boolean,
    /** Sea Glass: the look's tokens. Null in the other looks. */
    val sea: SeaTokens? = null,
    /** Sea Glass: the glass of a button, and of one that's on. */
    val clear: Pigment = Pigments.FogLight,
    val colored: Pigment = Pigments.FogLight,
    /** Sea Glass: the cover's color washed over the paper, and into each tile. */
    val wash: SeaWash? = null,
    val tileWash: Color = Color.Transparent,
    /** Material Glass: the tones all of these come from. */
    val tones: com.glasscast.app.ui.liquid.GlassTones? = null,
    /** And the other way round, as the bars are: what a menu's choices are made of. */
    val over: com.glasscast.app.ui.liquid.GlassTones? = null,
    /** Original: Simple Menu's round buttons. */
    val round: com.glasscast.app.ui.liquid.RoundTones? = null
) {
    /** What reads on a button. */
    fun on(lit: Boolean): Color = if (sea != null) (if (lit) colored.ink else clear.ink) else ink
}

@Composable
private fun trayInk(artUrl: String, forceDark: Boolean?): TrayInk {
    val tokens = com.glasscast.app.ui.seaglass.LocalSea.current
    val liquid = com.glasscast.app.ui.liquid.LocalLiquid.current
    val scheme = MaterialTheme.colorScheme
    // Whose colors: the show's, when dynamic color is on and it has a cover.
    val cover = LocalDynamicColor.current && artUrl.isNotBlank()
    val (art, _) = rememberArtworkColors(if (cover) artUrl else "")
    val dark = forceDark ?: (tokens?.dark ?: liquid?.dark ?: com.glasscast.app.ui.theme.LocalIsDark.current)
    val round = remember(art.meshAccent, cover, dark, scheme.primary) {
        com.glasscast.app.ui.liquid.roundTones(if (cover) art.meshAccent else scheme.primary, scheme.primary, dark)
    }
    return when {
        // Sea Glass: paper washed with the cover's glass, glass buttons, the
        // show page's cards for tiles. Without a cover, plain paper and
        // clear glass, the accent's glass for what's on.
        tokens != null -> {
            val coverGlass = remember(art, tokens.dark) { seaPigment(art.meshAccent, tokens.dark) }
            val colored = if (cover) coverGlass else tokens.brand
            TrayInk(
                tray = tokens.card,
                tile = lerp(tokens.card, tokens.ink, 0.05f),
                button = lerp(tokens.card, tokens.ink, 0.09f),
                buttonOn = colored.body,
                ink = tokens.ink,
                muted = tokens.muted,
                accent = colored.ink,
                hairline = tokens.hairline,
                dark = tokens.dark,
                glass = false,
                sea = tokens,
                clear = if (cover) tokens.clearGlass(coverGlass) else tokens.fog,
                colored = colored,
                wash = if (cover) remember(art, coverGlass, tokens) { seaWash(art, coverGlass, tokens) } else null,
                tileWash = if (cover) art.meshAccent else Color.Transparent
            )
        }
        // Glass: a frosted pane (a breath of the cover in it), tiles and
        // buttons as clearer glass in it.
        liquid != null -> {
            val t = remember(art.meshAccent, cover, dark, liquid) {
                if (cover) com.glasscast.app.ui.liquid.glassTones(art.meshAccent, dark) else liquid.tones(dark)
            }
            val over = remember(art.meshAccent, cover, dark, liquid) {
                if (cover) com.glasscast.app.ui.liquid.glassTones(art.meshAccent, !dark) else liquid.tones(!dark)
            }
            TrayInk(
                tray = t.container,
                tile = t.onContainer.copy(alpha = 0.07f),
                button = t.onContainer.copy(alpha = 0.10f),
                buttonOn = t.onContainer.copy(alpha = 0.24f),
                ink = t.onContainer,
                muted = t.onContainer.copy(alpha = 0.72f),
                accent = t.primary,
                hairline = null,
                dark = dark,
                glass = true,
                tones = t,
                over = over
            )
        }
        // Original, at night: the cover's hue, deep and quiet; a near-black
        // without one.
        dark -> {
            val tray = if (cover) art.menuTray else Color(0xFF222225)
            TrayInk(
                tray = tray,
                tile = lerp(tray, Color.White, 0.07f),
                button = lerp(tray, Color.White, 0.13f),
                buttonOn = lerp(tray, Color.White, 0.28f),
                ink = Color.White,
                muted = Color.White.copy(alpha = 0.62f),
                accent = if (cover) art.menuAccentDark else com.glasscast.app.ui.liquid.legibleAccent(scheme.primary, true),
                hairline = null,
                dark = true,
                glass = false,
                round = round
            )
        }
        // Original, by day: a pale wash of the cover, its tiles and buttons a
        // step and two deeper; white with gray tiles without one.
        cover -> {
            val ink = art.menuInkLight
            TrayInk(
                tray = art.menuTrayLight,
                tile = art.menuTileLight,
                button = art.menuButtonLight,
                buttonOn = art.menuButtonOnLight,
                ink = ink,
                muted = ink.copy(alpha = 0.58f),
                accent = art.menuAccentLight,
                hairline = null,
                dark = false,
                glass = false,
                round = round
            )
        }
        else -> TrayInk(
            tray = Color.White,
            tile = Color(0xFFEDEDF1),
            button = Color(0xFFDDDDE2),
            buttonOn = Color(0xFFC6C6CD),
            ink = Color(0xFF111114),
            muted = Color(0xFF111114).copy(alpha = 0.55f),
            accent = com.glasscast.app.ui.liquid.legibleAccent(scheme.primary, false),
            hairline = null,
            dark = false,
            glass = false,
            round = round
        )
    }
}

@Composable
private fun trayMaterial(ink: TrayInk, behind: com.glasscast.app.ui.liquid.LiquidBackdrop? = null): Modifier {
    val shape = RoundedCornerShape(TrayCorner)
    val sea = ink.sea
    return when {
        ink.glass && behind != null -> Modifier
            .liquidGlass(behind, trayGlass(ink), TrayCorner, ink.dark)
            .clip(shape)
        sea != null -> Modifier
            .clip(shape)
            .drawBehind {
                drawRect(ink.tray)
                ink.wash?.let { drawSeaWash(it, sea.dark, Offset(size.width * 0.2f, 0f), size.width * 0.95f) }
            }
            .border(0.75.dp, sea.hairline, shape)
        ink.glass -> Modifier.tonePiece(ink.tray.copy(alpha = 0.97f), TrayCorner, light = 0.7f).clip(shape)
        else -> Modifier
            .clip(shape)
            .background(ink.tray)
            .then(if (ink.hairline != null) Modifier.border(0.75.dp, ink.hairline, shape) else Modifier)
    }
}

/**
 * Glass's tray over what's behind it, for something to read or fill in: more
 * blur than a menu's pieces, so nothing under it competes with the words, and
 * no more color than it needs, so what's under it still comes through.
 */
private fun trayGlass(ink: TrayInk) = com.glasscast.app.ui.liquid.LiquidMaterial(
    tint = ink.tray,
    strength = com.glasscast.app.ui.liquid.GlassFinish.Color + 0.06f,
    ink = ink.ink,
    blur = com.glasscast.app.ui.liquid.GlassFinish.trayBlur
)

/**
 * A button's body: a filled shape, or in Sea Glass a piece of glass (clear,
 * or colored when it's on), brightening under the finger as the look's
 * glass does. [lit] is 0–1.
 */
private fun Modifier.trayPiece(
    ink: TrayInk,
    shape: Shape,
    on: Boolean,
    seed: Int,
    lit: State<Float>,
    recipe: GlassRecipe = GlassRecipe.Quiet
): Modifier {
    val sea = ink.sea
    return if (sea != null) {
        this.seaGlass(
            pigment = if (on) ink.colored else ink.clear,
            recipe = recipe,
            seed = seed,
            corner = 1f,
            dark = sea.dark,
            glow = { lit.value }
        )
    } else if (ink.glass) {
        // Glass: the pane is glass, and its buttons are pieces of it set into the pane.
        val capsule = RoundedCornerShape(percent = 50)
        this
            .tonePiece(if (on) ink.buttonOn else ink.button)
            .clip(capsule)
            .drawBehind {
                val a = lit.value * 0.10f
                if (a > 0f) drawRect(ink.ink.copy(alpha = a))
            }
    } else {
        this
            .clip(shape)
            .background(if (on) ink.buttonOn else ink.button)
            .then(if (ink.hairline != null) Modifier.border(0.75.dp, ink.hairline, shape) else Modifier)
            .drawBehind {
                val a = lit.value * 0.10f
                if (a > 0f) drawRect(ink.ink.copy(alpha = a))
            }
    }
}

/** Original's round menu button: [color], turning to [to] under the finger, and squarer, as Material's buttons do. */
private fun Modifier.roundPiece(color: Color, to: Color, lit: State<Float>): Modifier = drawBehind {
    val q = lit.value.coerceIn(0f, 1f)
    val round = size.minDimension / 2f
    drawRoundRect(lerp(color, to, q), cornerRadius = CornerRadius(round + (round * 0.66f - round) * q))
}

/** Pressed, or slid onto: 1, eased in quickly and out more slowly. */
@Composable
private fun rememberLit(interaction: MutableInteractionSource, lit: Boolean): State<Float> {
    val pressed by interaction.collectIsPressedAsState()
    val on = pressed || lit
    return animateFloatAsState(if (on) 1f else 0f, if (on) Motion.fastEffects() else Motion.effects(), label = "trayLit")
}

/** Round at a group's outer ends, squarer where buttons meet (Material 3's connected buttons). */
private fun joinedShape(index: Int, count: Int): Shape = when {
    count == 1 -> RoundedCornerShape(percent = 50)
    index == 0 -> RoundedCornerShape(topStart = OuterCorner, bottomStart = OuterCorner, topEnd = InnerCorner, bottomEnd = InnerCorner)
    index == count - 1 -> RoundedCornerShape(topStart = InnerCorner, bottomStart = InnerCorner, topEnd = OuterCorner, bottomEnd = OuterCorner)
    else -> RoundedCornerShape(InnerCorner)
}

@Composable
private fun TrayHeader(
    header: MenuHeader,
    ink: TrayInk,
    pull: TrayPull,
    lead: (@Composable () -> Unit)? = null,
    onAction: (MenuItem) -> Unit
) {
    Row(
        Modifier
            .fillMaxWidth()
            .pointerInput(Unit) {
                detectVerticalDragGestures(
                    onDragEnd = pull.onRelease,
                    onDragCancel = pull.onRelease
                ) { change, dy ->
                    change.consume()
                    pull.onPull(dy)
                }
            }
            .padding(start = 2.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (lead != null) {
            lead()
            Spacer(Modifier.width(13.dp))
        } else if (header.artUrl.isNotBlank()) {
            Artwork(url = header.artUrl, sizeDp = 54.dp, corner = 12.dp)
            Spacer(Modifier.width(13.dp))
        }
        Column(Modifier.weight(1f)) {
            Text(
                text = header.title,
                style = if (ink.sea != null) com.glasscast.app.ui.seaglass.rowTitleStyle() else MaterialTheme.typography.titleMedium,
                fontWeight = if (ink.sea != null) null else FontWeight.Bold,
                color = ink.ink,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
            if (header.subtitle.isNotBlank()) {
                Text(
                    text = header.subtitle,
                    style = MaterialTheme.typography.bodyMedium,
                    color = ink.muted,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
        header.actions.forEach { action ->
            val on = action.checked == true
            val interaction = remember { MutableInteractionSource() }
            val k = rememberPressScale(interaction, 0.84f)
            // Turned on or off, its symbol swings, as a bell does.
            val swing = remember { Animatable(0f) }
            val first = remember { action.checked }
            var turned by remember { mutableStateOf(false) }
            LaunchedEffect(action.checked) {
                if (action.checked != first) turned = true
                if (turned && action.checked != null) swing.animateTo(0f, keyframes {
                    durationMillis = 620
                    16f at 90 using FastOutSlowInEasing
                    -12f at 230 using FastOutSlowInEasing
                    7f at 370 using FastOutSlowInEasing
                    -3f at 500 using FastOutSlowInEasing
                })
            }
            val glass = if (action.checked == null) null else ink.tones
            Spacer(Modifier.width(8.dp))
            Box(
                Modifier
                    .size(44.dp)
                    .graphicsLayer {
                        val s = k()
                        scaleX = s
                        scaleY = s
                    }
                    .then(
                        if (glass != null) Modifier.tonePiece(if (on) glass.filled() else glass.clear()).clip(CircleShape)
                        else Modifier.clip(CircleShape).background(if (on) ink.button else Color.Transparent)
                    )
                    .clickable(interaction, indication = null, role = if (action.checked == null) Role.Button else Role.Switch) { onAction(action) }
                    .semantics { if (action.checked != null) toggleableState = androidx.compose.ui.state.ToggleableState(on) },
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    action.icon ?: Icons.Filled.Check,
                    contentDescription = action.label,
                    tint = if (glass != null) (if (on) glass.onPrimary else glass.onContainer) else if (on) ink.accent else ink.ink,
                    modifier = Modifier
                        .size(if (action.checked != null) 25.dp else 24.dp)
                        .graphicsLayer {
                            rotationZ = swing.value
                            transformOrigin = androidx.compose.ui.graphics.TransformOrigin(0.5f, 0.1f)
                        }
                )
            }
        }
    }
}

@Composable
private fun RowScope.QuickButton(
    item: MenuItem,
    ink: TrayInk,
    shape: Shape,
    iconOnly: Boolean,
    weight: Float,
    lit: Boolean,
    seed: Int,
    onPlaced: (LayoutCoordinates) -> Unit,
    onClick: () -> Unit
) {
    val interaction = remember { MutableInteractionSource() }
    val k = rememberPressScale(interaction, 0.94f)
    val glow = rememberLit(interaction, lit)
    val on = item.checked == true
    val tint = if (item.destructive) MaterialTheme.colorScheme.error else ink.on(on)
    Box(
        Modifier
            .weight(weight)
            .fillMaxSize()
            .onGloballyPositioned(onPlaced)
            .graphicsLayer {
                val s = k()
                scaleX = s
                scaleY = s
            }
            .trayPiece(ink, shape, on, seed, glow)
            .clickable(interaction, indication = null, role = if (item.checked != null) Role.Switch else Role.Button, onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            if (item.icon != null) {
                Icon(
                    item.icon,
                    contentDescription = if (iconOnly) item.label else null,
                    tint = tint,
                    modifier = Modifier.size(22.dp)
                )
            }
            if (!iconOnly && item.label.isNotBlank()) {
                if (item.icon != null) Spacer(Modifier.width(9.dp))
                Text(
                    text = item.label,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = tint,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
private fun WideButton(
    item: MenuItem,
    ink: TrayInk,
    lit: Boolean,
    onPlaced: (LayoutCoordinates) -> Unit,
    onClick: () -> Unit
) {
    val interaction = remember { MutableInteractionSource() }
    val k = rememberPressScale(interaction, 0.96f)
    val glow = rememberLit(interaction, lit)
    val tint = ink.on(false)
    Row(
        Modifier
            .fillMaxWidth()
            .height(56.dp)
            .onGloballyPositioned(onPlaced)
            .graphicsLayer {
                val s = k()
                scaleX = s
                scaleY = s
            }
            .trayPiece(ink, RoundedCornerShape(percent = 50), on = false, seed = 21, lit = glow)
            .clickable(interaction, indication = null, role = Role.Button, onClick = onClick),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (item.icon != null) {
            Icon(item.icon, contentDescription = null, tint = tint, modifier = Modifier.size(22.dp))
            Spacer(Modifier.width(10.dp))
        }
        // The quick buttons' face, a size up: Sea Glass sets titleMedium in
        // its serif, and this one button read as a different menu's.
        Text(
            text = item.label,
            style = MaterialTheme.typography.titleSmall.copy(fontSize = 16.sp, lineHeight = 22.sp),
            fontWeight = FontWeight.SemiBold,
            color = tint,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun MenuTile(
    item: MenuItem,
    ink: TrayInk,
    lit: Boolean,
    onPlaced: (LayoutCoordinates) -> Unit,
    onClick: () -> Unit
) {
    val interaction = remember { MutableInteractionSource() }
    val glow = rememberLit(interaction, lit)
    val tint = if (item.destructive) MaterialTheme.colorScheme.error else ink.on(false)
    val shape = RoundedCornerShape(TileCorner)
    Row(
        Modifier
            .fillMaxWidth()
            .heightIn(min = 52.dp)
            .onGloballyPositioned(onPlaced)
            .then(
                if (ink.sea != null) {
                    // Sea Glass: clear glass, as its buttons are (the show
                    // page's white card here read as a piece of another menu).
                    Modifier.seaGlass(
                        pigment = ink.clear,
                        recipe = GlassRecipe.Quiet,
                        seed = 40 + (item.label.hashCode() and 15),
                        corner = 0.5f,
                        dark = ink.sea.dark,
                        glow = { glow.value }
                    )
                } else if (ink.glass) {
                    // Glass: a clearer piece of it.
                    Modifier
                        .tonePiece(ink.tile, TileCorner)
                        .clip(shape)
                } else {
                    Modifier
                        .clip(shape)
                        .background(ink.tile)
                        .then(if (ink.hairline != null) Modifier.border(0.75.dp, ink.hairline, shape) else Modifier)
                }
            )
            .drawBehind {
                // Sea Glass's glass brightens by itself.
                val a = if (ink.sea != null) 0f else glow.value * 0.10f
                if (a > 0f) drawRect(ink.ink.copy(alpha = a))
            }
            .clickable(
                interactionSource = interaction,
                indication = null,
                role = if (item.checked != null) Role.Checkbox else Role.Button,
                onClick = onClick
            )
            .padding(horizontal = 18.dp, vertical = 9.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (item.icon != null) {
            Icon(item.icon, contentDescription = null, tint = tint, modifier = Modifier.size(22.dp))
            Spacer(Modifier.width(16.dp))
        }
        Column(Modifier.weight(1f)) {
            Text(
                text = item.label,
                style = MaterialTheme.typography.bodyLarge,
                fontWeight = FontWeight.Medium,
                color = tint,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
            if (!item.detail.isNullOrBlank()) {
                Text(
                    text = item.detail,
                    style = MaterialTheme.typography.bodySmall,
                    color = ink.muted,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
        when {
            item.page != null -> Icon(
                Icons.AutoMirrored.Filled.KeyboardArrowRight,
                contentDescription = null,
                tint = ink.muted,
                modifier = Modifier.size(20.dp)
            )
            item.checked != null -> {
                val on by animateFloatAsState(if (item.checked) 1f else 0f, Motion.release(), label = "tileCheck")
                Icon(
                    Icons.Filled.Check,
                    contentDescription = null,
                    tint = ink.accent,
                    modifier = Modifier
                        .size(20.dp)
                        .graphicsLayer {
                            alpha = on.coerceIn(0f, 1f)
                            scaleX = 0.5f + 0.5f * on
                            scaleY = 0.5f + 0.5f * on
                        }
                )
            }
        }
    }
}

@Composable
private fun BackTile(title: String, ink: TrayInk, onBack: () -> Unit) {
    val interaction = remember { MutableInteractionSource() }
    val glow = rememberLit(interaction, false)
    Row(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(percent = 50))
            .clickable(interaction, indication = null, role = Role.Button, onClick = onBack)
            .padding(horizontal = 8.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            Modifier
                .size(36.dp)
                .trayPiece(ink, CircleShape, on = false, seed = 7, lit = glow, recipe = GlassRecipe.Pebble),
            contentAlignment = Alignment.Center
        ) {
            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = tr("Back"), tint = ink.on(false), modifier = Modifier.size(20.dp))
        }
        Spacer(Modifier.width(12.dp))
        Text(
            text = title,
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold,
            color = ink.ink,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

/**
 * The ⋯ button: a small round button that sinks under the finger and keeps
 * a soft disc behind it while its menu is open. Compose the menu in [menu];
 * it grows out of this button.
 */
@Composable
fun MoreButton(
    expanded: Boolean,
    onClick: () -> Unit,
    tint: Color,
    modifier: Modifier = Modifier,
    size: Dp = 34.dp,
    description: String = tr("More"),
    menu: @Composable () -> Unit = {}
) {
    val haptics = rememberHaptics()
    val interaction = remember { MutableInteractionSource() }
    val scale = rememberPressScale(interaction, 0.86f)
    val disc by animateFloatAsState(if (expanded) 1f else 0f, Motion.effects(), label = "moreDisc")
    val anchor = rememberMenuAnchor()
    // Glass: the ⋯ is a small disc of glass, as the look's other buttons are.
    val liquid = com.glasscast.app.ui.liquid.LocalLiquid.current
    Box(
        modifier
            .size(size)
            .menuAnchor(anchor)
            .graphicsLayer {
                val k = scale()
                scaleX = k
                scaleY = k
            }
            .then(
                // Set into the card it's on, as its length is.
                if (liquid != null) Modifier.tonePiece(liquid.tones.clear(), light = 0.7f)
                else if (inGroups()) Modifier.background(tint.copy(alpha = 0.10f), CircleShape)
                else Modifier
            )
            .drawBehind {
                if (disc > 0f) drawRoundRect(tint.copy(alpha = 0.13f * disc), cornerRadius = CornerRadius(this.size.minDimension / 2f))
            }
            .clip(CircleShape)
            .clickable(interaction, indication = null, role = Role.Button) {
                haptics.play(Haptic.Tap)
                onClick()
            },
        contentAlignment = Alignment.Center
    ) {
        Icon(
            if (liquid != null) com.glasscast.app.ui.liquid.LiquidIcons.More else Icons.Filled.MoreHoriz,
            contentDescription = description,
            tint = tint,
            modifier = Modifier.size(if (liquid != null) 20.dp else 22.dp)
        )
        CompositionLocalProvider(LocalMenuAnchor provides anchor) { menu() }
    }
}
