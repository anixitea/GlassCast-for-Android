package com.glasscast.app.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionOnScreen
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import com.glasscast.app.ui.Icon
import com.glasscast.app.ui.liquid.GlassFinish
import com.glasscast.app.ui.liquid.GlassTones
import com.glasscast.app.ui.liquid.LiquidBackdrop
import com.glasscast.app.ui.liquid.meltBell
import com.glasscast.app.ui.liquid.meltGlass
import com.glasscast.app.ui.liquid.smooth
import kotlin.math.roundToInt
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/*
 * Material Glass's menus.
 *
 * Nothing opens to hold the choices. The button turns into an ×, and each
 * choice drops out of the one before it as its own piece of glass, then opens
 * out to its width. Closing, the whole column draws in to the button.
 *
 * It always hangs under what opened it, wherever that is on the screen, in
 * the same order and flush with the same side, so the same button's menu is
 * always in the same place. Near the foot, where there's no room under it,
 * the button comes up to make some, with its menu hanging from it.
 *
 * Four lines at the most, two short choices to a line, all one width: the
 * menus say so in [MenuContent.glass]. They were a line for every choice, up
 * to seven with the title over them, each its own length, and stood over the
 * button or under it by whichever had room.
 *
 * Something held (a cover, an episode) lifts, and the same column hangs from
 * it. The finger that held it can slide to a choice and let go, or lift and
 * tap.
 *
 * They're the bars' own glass: dark over the light app, pale over the dark
 * one, thin enough to see the page through. In the page's own tones a pale
 * pill over a pale page had nothing to show, and looked like a solid button.
 *
 * It takes the same [MenuContent] every other look's tray does, so no caller
 * knows the difference. Lists too long to be separate pieces (Discover's
 * countries), and notes, are one pane that scrolls.
 */

/** One thing in the stack: what it draws, what it does, and the shape and color it's made in. */
private class Piece(
    val item: MenuItem? = null,
    val header: MenuHeader? = null,
    val back: String? = null,
    val list: List<MenuItem>? = null,
    val notes: MenuNotes? = null,
    /** Its place in a row of joined buttons, and how many there are. */
    val index: Int = 0,
    val count: Int = 1,
    val iconOnly: Boolean = false,
    val row: Int
)

private const val PILL = 50f
private const val GAP = 5f
private const val JOINED = 4f
private const val MARGIN = 12f

/** More choices than this and they're one pane that scrolls. */
private const val MOST = 4

/**
 * [lines] the way they were put, as long as every one fits. Where a language's
 * words are too long for that, the same choices in the same order, two to a
 * line where two do.
 */
private fun packed(lines: List<List<MenuItem>>, fits: (List<MenuItem>) -> Boolean): List<List<MenuItem>> {
    if (lines.all(fits)) return lines
    val out = mutableListOf<List<MenuItem>>()
    lines.flatten().forEach { item ->
        val last = out.lastOrNull()
        if (last != null && last.size == 1 && fits(last + item)) out[out.lastIndex] = last + item else out += listOf(item)
    }
    return out
}

/**
 * A menu as its pieces: a column, each line one choice or two. [held], what
 * was held is right there, so it doesn't need naming again.
 */
private fun piecesOf(content: MenuContent, page: MenuPage?, held: Boolean, fits: (List<MenuItem>) -> Boolean): List<Piece> = buildList {
    var row = 0
    val lines = content.glass?.let { packed(it, fits) }
    if (page == null && lines != null) {
        content.glassHeader?.let { add(Piece(header = it, row = row++)) }
        lines.filter { it.isNotEmpty() }.forEach { line ->
            line.forEachIndexed { i, item -> add(Piece(item = item, index = i, count = line.size, row = row)) }
            row++
        }
        return@buildList
    }
    val rest = (page?.groups ?: content.groups).flatten()
    // A list out of its own button says what it is by itself.
    val only = rest.size > MOST && content.quick.isEmpty() && content.wide == null
    if (page != null) add(Piece(back = page.title, row = row++))
    else content.header?.takeIf { it.title.isNotBlank() && !held && !only }?.let { add(Piece(header = it, row = row++)) }
    if (page?.notes != null) {
        add(Piece(notes = page.notes, row = row++))
        return@buildList
    }
    (page?.quick ?: content.quick).forEach { items ->
        items.forEachIndexed { i, item ->
            add(Piece(item = item, index = i, count = items.size, iconOnly = items.size > 2 && i > 0, row = row))
        }
        if (items.isNotEmpty()) row++
    }
    (if (page != null) page.wide else content.wide)?.let { add(Piece(item = it, row = row++)) }
    if (rest.size > MOST) add(Piece(list = rest, row = row)) else rest.forEach { add(Piece(item = it, row = row++)) }
}

@Composable
internal fun MeltMenu(
    content: MenuContent,
    /** The page's, for the × the button turns into. */
    tones: GlassTones,
    /** What the choices are made of: the bars', which are the other way round. */
    glass: GlassTones,
    behind: LiquidBackdrop?,
    /** The page behind has been copied, so the glass has something to refract. */
    ready: Boolean,
    open: Boolean,
    /** What it comes out of, and its corner, in pixels of this window. */
    anchor: Rect?,
    anchorCorner: Float?,
    held: Boolean,
    top: Float,
    foot: Float,
    /** How far what opened it comes up to make room under it. Worked out here; what was held is drawn by the window. */
    raise: androidx.compose.runtime.MutableFloatState,
    /** How much of that it has come, 0 to 1. */
    raised: () -> Float,
    /** Simple Menu is on: a menu that has a fan ([MenuContent.fan]) opens as one. */
    fan: Boolean = false,
    onDismiss: () -> Unit
) {
    val density = LocalDensity.current.density
    val haptics = rememberHaptics()
    val round = content.fan?.takeIf { fan && it.isNotEmpty() }
    var pages by remember { mutableStateOf(emptyList<MenuPage>()) }
    /** Where the stack comes out of, once it isn't the button: a choice with a page behind it. */
    var from by remember { mutableStateOf<Rect?>(null) }
    LaunchedEffect(open) {
        if (open) {
            pages = emptyList()
            from = null
        }
    }
    val small = anchor != null && maxOf(anchor.width, anchor.height) <= 116f * density
    val origin = remember { arrayOf(Offset.Zero) }

    // Opened from a page's own small button, that button becomes the ×, and
    // closing, the × turns back into it: the whole of it, glass and symbol,
    // fades over the button that has been there all along. (It gave up its
    // color first, and what was left of the glass sat there gray for a
    // moment and then was gone.)
    val shut = remember { Animatable(0f) }
    LaunchedEffect(open, ready) {
        if (open && ready) shut.animateTo(1f, spring(dampingRatio = 0.55f, stiffness = 420f))
        if (!open) shut.animateTo(0f, androidx.compose.animation.core.tween(260, easing = androidx.compose.animation.core.FastOutSlowInEasing))
    }
    /** How much of the × is left. Come up to make room for its menu, it goes home first. */
    fun left(): Float = if (open) 1f else {
        val away = if (raise.floatValue > 1f) smooth(0.04f, 0.3f, raised()) else 0f
        maxOf(smooth(0.05f, 0.85f, shut.value), away)
    }

    // Whether choices can share a line and each still be read whole.
    val measurer = rememberTextMeasurer()
    val style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold)
    val room = minOf(LocalConfiguration.current.screenWidthDp - MARGIN * 2f, 400f)
    val fits = remember(style, room, density) {
        { line: List<MenuItem> ->
            line.size < 2 || line.sumOf { item ->
                // Its own edges and symbol (PieceContent), and the arrow of one that opens a page.
                (measurer.measure(item.label, style, maxLines = 1).size.width / density + 71f + (if (item.page != null) 30f else 0f)).toDouble()
            } + JOINED * (line.size - 1) <= room
        }
    }

    fun choose(item: MenuItem, at: Rect?) {
        haptics.play(if (item.checked != null) (if (item.checked) Haptic.ToggleOff else Haptic.ToggleOn) else Haptic.Tap)
        val next = item.page
        if (next != null) {
            from = at
            pages = pages + next()
        } else {
            if (!item.keepOpen) onDismiss()
            item.onClick()
        }
    }

    Box(
        Modifier
            .fillMaxSize()
            .onGloballyPositioned { origin[0] = it.positionOnScreen() }
    ) {
        run {
            val page = pages.lastOrNull()
            // A new page is a new set of pieces, out of the choice that opened it.
            if (round != null && pages.isEmpty()) {
                val middle = remember(anchor, held) {
                    PressedAnchor.finger?.takeIf { held }?.minus(origin[0]) ?: anchor?.center ?: Offset(0f, foot)
                }
                Fan(
                    items = round,
                    center = middle,
                    held = held,
                    open = open,
                    ready = ready,
                    origin = { origin[0] },
                    top = top,
                    foot = foot,
                    ink = glass.onContainer,
                    hotInk = glass.onPrimary,
                    danger = if (glass.dark) Color(0xFFFFB4AB) else Color(0xFF8C0B0B),
                    glass = glass,
                    behind = behind,
                    onChoose = ::choose,
                    onDismiss = onDismiss
                )
            } else key(pages.size) {
                Stack(
                    pieces = piecesOf(content, page, held, fits),
                    tones = glass,
                    behind = behind,
                    ready = ready,
                    open = open,
                    from = from,
                    beside = anchor,
                    small = small || from != null,
                    clear = small || held,
                    held = held && pages.isEmpty(),
                    raise = raise,
                    raised = raised,
                    origin = { origin[0] },
                    top = top,
                    foot = foot,
                    onChoose = ::choose,
                    onDismiss = onDismiss,
                    onBack = {
                        haptics.play(Haptic.Tap)
                        from = null
                        pages = pages.dropLast(1)
                    }
                )
            }
        }
        if (small && anchor != null && !held) {
            // Its own shape: a circle for a round button, an oval for a group's.
            val wide = maxOf(anchor.width, 40f * density)
            val high = maxOf(anchor.height, 40f * density)
            Box(
                Modifier
                    .fillMaxSize()
                    .graphicsLayer { alpha = left() }
                    .meltGlass(behind, tones.dark, blur = GlassFinish.menuBlur) {
                        calm = 1f
                        val k = shut.value
                        val s = if (open) 0.86f + 0.14f * k else 1f
                        val pw = wide / density * s
                        val ph = high / density * s
                        val y = anchor.center.y - raise.floatValue * raised()
                        if (k > 0.02f || !open) piece(
                            anchor.center.x / density - pw / 2f, y / density - ph / 2f, pw, ph,
                            tones.primary, if (open) 0.94f * smooth(0f, 0.35f, k) else 0.94f, tones.onPrimary
                        )
                    }
            )
            Box(
                Modifier
                    .graphicsLayer {
                        translationX = anchor.center.x - wide / 2f
                        translationY = anchor.center.y - raise.floatValue * raised() - high / 2f
                        alpha = if (open) smooth(0.2f, 0.7f, shut.value) else left() * smooth(0.25f, 0.9f, shut.value)
                        // The plus or the dots turn into it.
                        rotationZ = -135f * (1f - shut.value)
                    }
                    .size((wide / density).dp, (high / density).dp)
                    .pointerInput(Unit) { awaitEachGesture { awaitFirstDown().consume(); onDismiss() } }
                    .semantics { contentDescription = tr("Close"); role = Role.Button; onClick { onDismiss(); true } },
                contentAlignment = Alignment.Center
            ) {
                Icon(Icons.Filled.Close, contentDescription = null, tint = tones.onPrimary, modifier = Modifier.size(20.dp))
            }
        }
    }
}

/** Which side of what opened it a stack is flush with (1 right, -1 left, 0 the middle), and how far that had to come up. */
private data class Standing(val side: Float, val raise: Float)

@Composable
private fun Stack(
    pieces: List<Piece>,
    tones: GlassTones,
    behind: LiquidBackdrop?,
    ready: Boolean,
    open: Boolean,
    /** What it comes out of, when that isn't [beside]: a choice with a page behind it. */
    from: Rect?,
    /** What it hangs under. */
    beside: Rect?,
    small: Boolean,
    /** Keeps clear of [beside] (a button that's now the ×), which comes up by [raise] if there's no room under it. */
    clear: Boolean,
    raise: androidx.compose.runtime.MutableFloatState,
    raised: () -> Float,
    /** Opened by holding [beside]: the finger may still be down, and can slide to a choice and let go. */
    held: Boolean,
    origin: () -> Offset,
    top: Float,
    foot: Float,
    onChoose: (MenuItem, Rect?) -> Unit,
    onDismiss: () -> Unit,
    onBack: () -> Unit
) {
    val density = LocalDensity.current.density
    val haptics = rememberHaptics()
    // Out one row after another, nearest the button first, each dropping out
    // of the one before it. Closing, they don't go back the way they came:
    // the whole stack draws in to the button and is gone.
    var standing by remember { mutableStateOf<Standing?>(null) }
    val out = remember(pieces.size) { List(pieces.size) { Animatable(0f) } }
    val started = standing != null
    LaunchedEffect(open, ready, started, pieces.size) {
        if (!open || !ready || !started) return@LaunchedEffect
        out.forEachIndexed { i, a ->
            launch {
                delay(36L * pieces[i].row)
                a.animateTo(1f, spring(dampingRatio = 0.66f, stiffness = 330f, visibilityThreshold = 0.001f))
            }
        }
    }
    val leaving by animateFloatAsState(if (open) 1f else 0f, androidx.compose.animation.core.tween(if (open) 1 else 170), label = "menuLeave")
    val press = remember(pieces.size) { List(pieces.size) { Animatable(0f) } }
    val scope = rememberCoroutineScope()
    // Where each has settled. Written while measuring, read while drawing.
    var settled by remember { mutableStateOf(emptyList<Rect>()) }
    val now by rememberUpdatedState(pieces)
    val away by rememberUpdatedState(onDismiss)
    var lit by remember { mutableIntStateOf(-1) }

    fun light(i: Int) {
        if (i == lit) return
        val was = lit
        lit = i
        if (was in press.indices) scope.launch { press[was].animateTo(0f, Motion.release()) }
        if (i in press.indices) scope.launch { press[i].animateTo(1f, Motion.hold()) }
    }
    fun act(i: Int) {
        val p = now.getOrNull(i) ?: return
        if (p.back != null) onBack() else p.item?.let { onChoose(it, settled.getOrNull(i)) }
    }

    // The finger that held it, still down in the page's own window.
    if (held) {
        val finger = PressedAnchor.finger
        val lifts = PressedAnchor.lifts
        val first = remember { lifts }
        LaunchedEffect(finger, settled) {
            if (!open || finger == null || lifts != first) return@LaunchedEffect
            val at = finger - origin()
            val i = settled.indexOfFirst { it.inflate(GAP / 2f * density).contains(at) }.takeIf { now.getOrNull(it)?.item != null } ?: -1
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

    /** What it comes out of, where it stands once it's up. */
    fun start(): Rect = from ?: beside?.translate(0f, -(standing?.raise ?: 0f)) ?: Rect(Offset(0f, foot), Offset(0f, foot))
    /** The round end a piece drops out of: the button's, or the row before's. */
    fun cap(i: Int): Rect? {
        val place = standing ?: return null
        val start = start()
        val before = pieces[i].row - 1
        val near = pieces.indices.filter { pieces[it].row == before }.mapNotNull { settled.getOrNull(it) }
        val r = if (near.isEmpty()) {
            if (small) return Rect(start.center, minOf(start.width, start.height, 48f * density) / 2f)
            // Out of the edge of something bigger, at the side it'll stand on.
            val half = 22f * density
            val x = when (place.side) { 1f -> start.right - half; -1f -> start.left + half; else -> start.center.x }
            return Rect(Offset(x, start.bottom - half), half)
        } else {
            Rect(near.minOf { it.left }, near.minOf { it.top }, near.maxOf { it.right }, near.maxOf { it.bottom })
        }
        val h = minOf(r.height, PILL * density)
        val cx = when (place.side) { 1f -> r.right - h / 2f; -1f -> r.left + h / 2f; else -> r.center.x }
        return Rect(Offset(cx, r.center.y), h / 2f)
    }
    fun at(i: Int): Rect? {
        val to = settled.getOrNull(i) ?: return null
        val p = out.getOrNull(i)?.value ?: return null
        val c = cap(i) ?: return null
        // Down first, then out to its width.
        val q = if (p >= 1f) p else smooth(0.22f, 1f, p)
        val w = c.width + (to.width - c.width) * q
        val h = c.height + (to.height - c.height) * p.coerceAtMost(1f)
        val cy = c.center.y + (to.center.y - c.center.y) * p
        val left = when (standing?.side) {
            1f -> c.right + (to.right - c.right) * p - w
            -1f -> c.left + (to.left - c.left) * p
            else -> c.center.x + (to.center.x - c.center.x) * p - w / 2f
        }
        // On its way up with the button.
        val under = (standing?.raise ?: 0f) * (1f - raised())
        return Rect(left, cy - h / 2f + under, left + w, cy + h / 2f + under)
    }

    Box(
        Modifier
            .fillMaxSize()
            .graphicsLayer {
                if (leaving < 1f && size.width > 0f) {
                    alpha = leaving
                    val k = 0.82f + 0.18f * leaving
                    scaleX = k
                    scaleY = k
                    val start = start()
                    transformOrigin = androidx.compose.ui.graphics.TransformOrigin(start.center.x / size.width, start.center.y / size.height)
                }
            }
            .meltGlass(behind, tones.dark, blur = GlassFinish.menuBlur) {
                calm = 1f
                finish = 1f
                var pull = 0f
                for (i in pieces.indices) pull = maxOf(pull, meltBell(out[i].value))
                // Enough for each to neck as it lets go of the last; not enough for rows to run together.
                melt = 11f * pull
                for (i in pieces.indices) {
                    val p = out[i].value
                    if (p < 0.03f) continue
                    val r = at(i) ?: continue
                    val piece = pieces[i]
                    val k = press[i].value
                    val on = piece.item?.checked == true
                    val body = when {
                        on -> tones.primary
                        else -> tones.container
                    }
                    val ink = if (on) tones.onPrimary else tones.onContainer
                    val swell = 3f * k
                    val h = r.height / density
                    // Round, and squarer under the finger; joined ones squarer where they meet.
                    val round = (if (piece.header != null || piece.list != null || piece.notes != null) 28f else h / 2f)
                    val out0 = round + (16f - round) * k.coerceIn(0f, 1f)
                    val inner = if (on) out0 else 9f + (16f - 9f) * k.coerceIn(0f, 1f)
                    val first = piece.index == 0
                    val last = piece.index == piece.count - 1
                    val solid = when {
                        // More to read, over more of the page.
                        piece.notes != null || piece.list != null -> GlassFinish.Filled
                        on -> 0.86f
                        else -> GlassFinish.Button
                    }
                    piece(
                        r.left / density - swell, r.top / density - swell * 0.6f, r.width / density + swell * 2f, h + swell * 1.2f,
                        body, solid, ink,
                        topStart = if (first) out0 else inner, bottomStart = if (first) out0 else inner,
                        topEnd = if (last) out0 else inner, bottomEnd = if (last) out0 else inner
                    )
                }
            }
            // One gesture for the whole stack: a tap, or a finger sliding from
            // one to the next, each lighting with a tick, and lifting on the
            // one it wants.
            .pointerInput(pieces.size) {
                awaitEachGesture {
                    val down = awaitFirstDown()
                    fun over(p: Offset) = settled.indexOfFirst { it.inflate(GAP / 2f * density).contains(p) }
                        .takeIf { it >= 0 && now.getOrNull(it)?.let { x -> x.item != null || x.back != null } == true } ?: -1
                    var i = over(down.position)
                    light(i)
                    if (i >= 0) down.consume()
                    while (true) {
                        val change = awaitPointerEvent().changes.firstOrNull { it.id == down.id } ?: break
                        if (!change.pressed) {
                            light(-1)
                            if (i >= 0) {
                                change.consume()
                                act(i)
                            } else if (!change.isConsumed && settled.none { it.contains(change.position) }) {
                                // Between the pieces is the page: let go there, it closes.
                                change.consume()
                                away()
                            }
                            break
                        }
                        if (change.isConsumed) {
                            light(-1)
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
        Layout(
            content = {
                pieces.forEachIndexed { i, piece ->
                    Box(contentAlignment = Alignment.CenterStart) {
                        PieceContent(piece, tones, onAct = { act(i) }, onChoose = { onChoose(it, settled.getOrNull(i)) }, onDone = { onChoose(MenuItem("") {}, null) })
                    }
                }
            },
            modifier = Modifier.fillMaxSize()
        ) { measurables, constraints ->
            val w = constraints.maxWidth
            val margin = (MARGIN * density).roundToInt()
            val room = (w - margin * 2).coerceAtMost((400 * density).roundToInt())
            val gap = GAP * density
            val rows = pieces.indices.groupBy { pieces[it].row }.toSortedMap()
            val tall = (foot - top - 16f * density)
            val pill = (PILL * density).roundToInt()
            val joined = (JOINED * density).roundToInt()
            fun scrolls(i: Int) = pieces[i].list != null || pieces[i].notes != null
            // One width for the whole column: its longest line's, and a line
            // of two gives each half, or what it needs where a half is short.
            val needs = pieces.indices.map { if (scrolls(it)) 0 else measurables[it].maxIntrinsicWidth(pill) }
            val widest = rows.values.maxOf { row ->
                if (scrolls(row[0])) 0 else {
                    val halves = row.maxOf { needs[it] } * row.size + joined * (row.size - 1)
                    if (halves <= room) halves else row.sumOf { needs[it] } + joined * (row.size - 1)
                }
            }.coerceIn((168f * density).roundToInt(), room)
            // Everything but the panes that scroll first; those get what's left.
            val sized = arrayOfNulls<androidx.compose.ui.layout.Placeable>(pieces.size)
            var used = gap * (rows.size - 1)
            rows.values.forEach { row ->
                if (!scrolls(row[0])) {
                    val own = widest - joined * (row.size - 1)
                    val spare = own - row.sumOf { needs[it] }
                    val uneven = spare >= 0 && row.maxOf { needs[it] } * row.size > own
                    row.forEach {
                        val each = if (uneven) needs[it] + spare / row.size else own / row.size
                        sized[it] = measurables[it].measure(Constraints(minWidth = each, maxWidth = each, minHeight = pill))
                    }
                    used += row.maxOf { sized[it]!!.height }
                }
            }
            pieces.indices.filter { sized[it] == null }.forEach {
                // Notes are for reading, and get more of the screen than a list does.
                val most = tall * (if (pieces[it].notes != null) 0.72f else 0.56f)
                val wide = if (pieces[it].notes != null) room else widest.coerceAtLeast((264f * density).roundToInt()).coerceAtMost(room)
                sized[it] = measurables[it].measure(
                    Constraints(minWidth = wide, maxWidth = wide, maxHeight = (most - used).coerceAtLeast(160f * density).roundToInt())
                )
                used += sized[it]!!.height
            }
            // Under it. What's in the way of that is only ever the foot of the
            // screen, and then it comes up by as much as the column needs.
            val clearance = 10f * density
            val end = foot - 8f * density
            val up = if (beside == null || !clear) 0f
            else (beside.bottom + clearance + used - end).coerceIn(0f, (beside.top - top - 8f * density).coerceAtLeast(0f))
            val anchorRect = beside?.translate(0f, -up)
            val side = when {
                anchorRect == null -> 0f
                // A row is as wide as the page: its ⋯ is at the right, and so is its menu, held or tapped.
                anchorRect.width > w * 0.7f -> if (held) 1f else 0f
                anchorRect.center.x > w * 0.60f -> 1f
                anchorRect.center.x < w * 0.40f -> -1f
                else -> 0f
            }
            var y = when {
                anchorRect == null -> end - used
                clear -> anchorRect.bottom + clearance
                else -> anchorRect.center.y + clearance
            }.coerceAtMost(end - used).coerceAtLeast(top + 8f * density)
            val next = arrayOfNulls<Rect>(pieces.size)
            rows.values.forEach { row ->
                val wide = row.sumOf { sized[it]!!.width } + joined * (row.size - 1)
                val h = row.maxOf { sized[it]!!.height }
                var x = when (side) {
                    1f -> minOf(w - margin.toFloat(), maxOf(anchorRect!!.right, wide + margin.toFloat())) - wide
                    -1f -> maxOf(margin.toFloat(), minOf(anchorRect!!.left, w - margin - wide.toFloat()))
                    else -> (w - wide) / 2f
                }.coerceAtLeast(margin.toFloat())
                row.forEach {
                    val p = sized[it]!!
                    next[it] = Rect(x, y, x + p.width, y + h)
                    x += p.width + joined
                }
                y += h + gap
            }
            val rects = next.map { it!! }
            if (rects != settled) settled = rects
            val stand = Standing(side, up)
            if (stand != standing) {
                standing = stand
                raise.floatValue = up
            }
            layout(w, constraints.maxHeight) {
                pieces.indices.forEach { i ->
                    val r = rects[i]
                    val p = sized[i]!!
                    p.placeWithLayer(r.left.roundToInt(), (r.top + (r.height - p.height) / 2f).roundToInt()) {
                        val g = out[i].value
                        val here = at(i)
                        if (here != null) {
                            // With the end it grows from, so the words are uncovered, not stretched.
                            translationX = when (side) {
                                1f -> here.right - r.right
                                -1f -> here.left - r.left
                                else -> here.center.x - r.center.x
                            }
                            translationY = here.center.y - r.center.y
                        }
                        val k = 1f + 0.03f * press[i].value
                        scaleX = k
                        scaleY = k
                        alpha = smooth(0.62f, 0.96f, g)
                    }
                }
            }
        }
    }
}

@Composable
private fun PieceContent(
    piece: Piece,
    tones: GlassTones,
    onAct: () -> Unit,
    onChoose: (MenuItem) -> Unit,
    onDone: () -> Unit
) {
    val ink = tones.onContainer
    when {
        piece.header != null -> Row(
            Modifier.padding(start = 9.dp, end = if (piece.header.actions.isEmpty()) 22.dp else 8.dp, top = 8.dp, bottom = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (piece.header.artUrl.isNotBlank()) {
                Artwork(url = piece.header.artUrl, sizeDp = 44.dp, corner = 19.dp)
                Spacer(Modifier.width(12.dp))
            } else {
                Spacer(Modifier.width(13.dp))
            }
            Column(Modifier.weight(1f, fill = false)) {
                Text(piece.header.title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, color = ink, maxLines = 2, overflow = TextOverflow.Ellipsis)
                if (piece.header.subtitle.isNotBlank()) {
                    Text(piece.header.subtitle, style = MaterialTheme.typography.bodySmall, color = ink.copy(alpha = 0.82f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
            piece.header.actions.forEach { action ->
                Tapped(action.label, { onChoose(action) }) {
                    Icon(action.icon ?: Icons.Filled.Check, contentDescription = null, tint = ink, modifier = Modifier.size(22.dp))
                }
            }
        }
        piece.back != null -> Row(
            Modifier
                .padding(start = 16.dp, end = 22.dp)
                .semantics { role = Role.Button; contentDescription = tr("Back"); onClick { onAct(); true } },
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = null, tint = ink, modifier = Modifier.size(21.dp))
            Spacer(Modifier.width(12.dp))
            Text(piece.back, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, color = ink, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        piece.notes != null -> Column(
            Modifier
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 22.dp, vertical = 20.dp)
        ) {
            if (piece.notes.eyebrow.isNotBlank()) {
                Text(piece.notes.eyebrow, style = MaterialTheme.typography.labelMedium, color = ink.copy(alpha = 0.8f))
                Spacer(Modifier.height(12.dp))
            }
            ShowNotes(html = piece.notes.html, accent = tones.primary, color = ink, onSeekTo = { ms ->
                onDone()
                piece.notes.onTime(ms)
            })
        }
        piece.list != null -> Column(
            Modifier
                .verticalScroll(rememberScrollState())
                .padding(vertical = 10.dp)
        ) {
            piece.list.forEach { item ->
                val on = item.checked == true
                Tapped(item.label, { onChoose(item) }, Modifier.fillMaxWidth(), shape = 0) {
                    Row(Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                        if (item.icon != null) {
                            Icon(item.icon, contentDescription = null, tint = ink, modifier = Modifier.size(21.dp))
                            Spacer(Modifier.width(14.dp))
                        }
                        Column(Modifier.weight(1f)) {
                            Text(item.label, style = MaterialTheme.typography.titleSmall, fontWeight = if (on) FontWeight.Bold else FontWeight.Medium, color = ink, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            if (!item.detail.isNullOrBlank()) Text(item.detail, style = MaterialTheme.typography.bodySmall, color = ink.copy(alpha = 0.8f), maxLines = 1)
                        }
                        if (on) Icon(Icons.Filled.Check, contentDescription = null, tint = ink, modifier = Modifier.size(20.dp))
                    }
                }
            }
        }
        piece.item != null -> {
            val item = piece.item
            val on = item.checked == true
            val tint = when {
                on -> tones.onPrimary
                item.destructive -> if (tones.dark) Color(0xFFFFB4AB) else Color(0xFF8C0B0B)
                else -> ink
            }
            Row(
                Modifier
                    .heightIn(min = PILL.dp)
                    .padding(start = if (piece.iconOnly) 15.dp else 17.dp, end = if (piece.iconOnly) 15.dp else 21.dp, top = 6.dp, bottom = 6.dp)
                    .semantics {
                        role = if (item.checked != null) Role.Switch else Role.Button
                        if (piece.iconOnly) contentDescription = item.label
                        onClick { onAct(); true }
                    },
                verticalAlignment = Alignment.CenterVertically
            ) {
                // On, its symbol gives way to a check.
                val icon = if (on) Icons.Filled.Check else item.icon
                if (icon != null) Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(22.dp))
                if (!piece.iconOnly) {
                    if (icon != null) Spacer(Modifier.width(10.dp))
                    Column(Modifier.weight(1f, fill = false)) {
                        Text(item.label, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold, color = tint, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        if (!item.detail.isNullOrBlank()) Text(item.detail, style = MaterialTheme.typography.bodySmall, color = tint.copy(alpha = 0.82f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                    if (item.page != null) {
                        Spacer(Modifier.width(6.dp))
                        Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = null, tint = tint, modifier = Modifier.size(20.dp))
                    }
                }
            }
        }
    }
}

/** A tap inside a piece that has more than one thing on it; it keeps the tap from the stack. */
@Composable
private fun Tapped(label: String, onTap: () -> Unit, modifier: Modifier = Modifier, shape: Int = 44, content: @Composable () -> Unit) {
    val tap by rememberUpdatedState(onTap)
    Box(
        modifier
            .then(if (shape > 0) Modifier.size(shape.dp) else Modifier)
            .semantics { contentDescription = label; role = Role.Button; onClick { tap(); true } }
            .pointerInput(Unit) {
                awaitEachGesture {
                    val down = awaitFirstDown()
                    down.consume()
                    while (true) {
                        val c = awaitPointerEvent().changes.firstOrNull { it.id == down.id } ?: break
                        if (!c.pressed) {
                            if (!c.isConsumed) tap()
                            c.consume()
                            break
                        }
                        // It became a scroll.
                        if ((c.position - down.position).getDistance() > viewConfiguration.touchSlop) break
                    }
                }
            },
        contentAlignment = Alignment.Center
    ) { content() }
}
