package com.glasscast.app.ui

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.MoreHoriz
import androidx.compose.material.icons.outlined.CreateNewFolder
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.Folder
import androidx.compose.material.icons.outlined.FolderOff
import androidx.compose.material.icons.outlined.GridView
import androidx.compose.material.icons.outlined.HideImage
import androidx.compose.material.icons.outlined.Image
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChanged
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.glasscast.app.data.Episode
import com.glasscast.app.data.Feed
import com.glasscast.app.data.FeedStore
import com.glasscast.app.data.GridSize
import com.glasscast.app.ui.liquid.liquidBackdrop
import com.glasscast.app.ui.seaglass.chromePill
import com.glasscast.app.ui.seaglass.seaCoverPool
import com.glasscast.app.ui.theme.ErrorRed
import dev.chrisbanes.haze.HazeState
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/*
 * Library folders (2.1).
 *
 * A folder is only a name a show carries (Feed.folder). Library draws the
 * shows that share one as a single tile with up to four covers, where the
 * first of them would have been; opening it is a page of just those shows.
 * Folders are made, renamed and emptied from the long-press menu, all of it
 * in one sheet whose pages slide into each other.
 *
 * The motion, since a lot moves here at once:
 * - The grid's items animate their places (animateItem), so a show leaving
 *   for a folder fades out while the rest close the gap, and a new folder
 *   fades in where its first show was.
 * - A folder opens out of its tile and closes back into it: the pages scale
 *   about the tile's center (GlassCastRoot), never a shared-element flight,
 *   which hung when the grid was scrolled mid-flight (1.2).
 * - Changing the grid size keeps each cover where it was and grows or shrinks
 *   it into its new cell ([GridMorph]), rather than snapping to new columns.
 */

/** One place in Library's grid: a show, or a folder of them. */
internal sealed interface LibraryItem {
    val key: String

    data class Show(val feed: Feed) : LibraryItem {
        override val key: String get() = feed.url
    }

    data class Folder(val name: String, val feeds: List<Feed>) : LibraryItem {
        override val key: String get() = "folder:$name"
    }
}

/** [feeds] (already sorted) as the grid shows them: a folder where its first show falls. */
internal fun libraryItems(feeds: List<Feed>): List<LibraryItem> {
    val byFolder = feeds.filter { it.folder.isNotBlank() }.groupBy { it.folder }
    val placed = HashSet<String>()
    val out = ArrayList<LibraryItem>(feeds.size)
    for (feed in feeds) {
        if (feed.folder.isBlank()) {
            out += LibraryItem.Show(feed)
        } else if (placed.add(feed.folder)) {
            out += LibraryItem.Folder(feed.folder, byFolder[feed.folder].orEmpty())
        }
    }
    return out
}

/** Every folder's name, A to Z. */
internal fun folderNames(feeds: List<Feed>): List<String> =
    feeds.asSequence().map { it.folder }.filter { it.isNotBlank() }.distinct()
        .sortedWith(String.CASE_INSENSITIVE_ORDER).toList()

/** A typed name, as an existing folder's when only the case differs, so "sports" joins "Sports". */
internal fun resolveFolderName(typed: String, existing: List<String>): String {
    val name = typed.trim()
    return existing.firstOrNull { it.equals(name, ignoreCase = true) } ?: name
}

/** A name for a show's new folder: its first category ("Sports", "History"), if it has one. */
internal fun suggestFolderName(feed: Feed): String =
    feed.categories.firstOrNull { it.isNotBlank() }?.trim().orEmpty()

/**
 * The number on a cover: every episode of the show that isn't played.
 *
 * It used to count only episodes you hadn't started, published since you
 * followed the show and since the newest one you'd played, so a backlog
 * wouldn't turn every cover into 99+. But then an older episode marked
 * unplayed never counted, and a listener who did exactly that saw no badges
 * at all (a GitHub issue, 2.4). Unplayed means unplayed; the badge stops at
 * 99+, and Mark as played clears a backlog you won't get to.
 */
@Suppress("UNUSED_PARAMETER")
internal fun unplayedCount(feed: Feed, episodes: List<Episode>): Int =
    episodes.count { !it.effectivelyPlayed }

// ------------------------------------------------------------- grid size

internal fun GridSize.cell(): Dp = if (this == GridSize.SMALL) 96.dp else 160.dp
internal fun GridSize.columnGap(): Dp = if (this == GridSize.SMALL) 12.dp else 16.dp
internal fun GridSize.rowGap(): Dp = if (this == GridSize.SMALL) 16.dp else 20.dp

/**
 * The grid between sizes. [shown] is the size the grid is laid out at; when
 * the setting changes, it switches at once and every tile starts at the size
 * it was ([scale] = old cell / new cell), then grows or shrinks into its new
 * cell while animateItem carries it to its new place. Read in graphicsLayer
 * only, so the morph never recomposes the grid.
 */
@Stable
internal class GridMorph(initial: GridSize) {
    var shown by mutableStateOf(initial)
    val scale = Animatable(1f)

    /** The grid's width, for working out a cell's size. Not state: only read when the size changes. */
    var widthPx = 0
}

@Composable
internal fun rememberGridMorph(target: GridSize, sidePadding: Dp = 40.dp): GridMorph {
    val density = LocalDensity.current
    val morph = remember { GridMorph(target) }
    LaunchedEffect(target) {
        if (morph.shown == target) return@LaunchedEffect
        // From what's on screen now, so a pinch mid-morph carries on from there.
        val from = cellPx(morph.shown, morph.widthPx, density, sidePadding) * morph.scale.value
        val to = cellPx(target, morph.widthPx, density, sidePadding)
        morph.shown = target
        if (from > 0f && to > 0f) {
            morph.scale.snapTo(from / to)
            morph.scale.animateTo(1f, spring(dampingRatio = 0.9f, stiffness = 380f))
        }
    }
    return morph
}

/** One cell's width, the way GridCells.Adaptive works it out. */
private fun cellPx(size: GridSize, widthPx: Int, density: Density, side: Dp): Float = with(density) {
    val avail = widthPx - side.toPx()
    if (avail <= 0f) return 0f
    val gap = size.columnGap().toPx()
    val n = ((avail + gap) / (size.cell().toPx() + gap)).toInt().coerceAtLeast(1)
    (avail - gap * (n - 1)) / n
}

/** Feeds the grid's width to [morph]. */
internal fun Modifier.measuredBy(morph: GridMorph): Modifier = onSizeChanged { morph.widthPx = it.width }

/** A tile, at the morph's scale, held by its leading top corner. */
@Composable
internal fun Modifier.morphing(morph: GridMorph): Modifier {
    val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    return graphicsLayer {
        val s = morph.scale.value
        scaleX = s
        scaleY = s
        transformOrigin = TransformOrigin(if (rtl) 1f else 0f, 0f)
    }
}

/** The springs every Library tile moves by. */
internal fun <T> tileFadeIn() = tween<T>(durationMillis = 220, delayMillis = 60)
internal fun <T> tileFadeOut() = tween<T>(durationMillis = 160)
internal fun <T> tilePlacement() = spring<T>(dampingRatio = 0.9f, stiffness = 380f)

/**
 * Pinch the grid: apart for Large, together for Small. Once per gesture, with
 * a tick, at a quarter of a zoom either way. Watches before the grid does
 * (the Initial pass) and takes the two-finger movement for itself, so the
 * grid doesn't scroll under a pinch and a cover doesn't take it as a press.
 */
@Composable
internal fun Modifier.pinchToResize(current: GridSize, onChange: (GridSize) -> Unit): Modifier {
    val haptics = rememberHaptics()
    val now by rememberUpdatedState(current)
    val change by rememberUpdatedState(onChange)
    return pointerInput(Unit) {
        awaitEachGesture {
            awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
            var zoom = 1f
            var decided = false
            while (true) {
                val event = awaitPointerEvent(PointerEventPass.Initial)
                val down = event.changes.count { it.pressed }
                if (down == 0) break
                if (down >= 2) {
                    zoom *= event.calculateZoom()
                    if (!decided) {
                        val next = when {
                            zoom > 1.25f -> GridSize.LARGE
                            zoom < 0.8f -> GridSize.SMALL
                            else -> null
                        }
                        if (next != null) {
                            decided = true
                            if (next != now) {
                                haptics.play(Haptic.Select)
                                change(next)
                            }
                        }
                    }
                    event.changes.forEach { if (it.positionChanged()) it.consume() }
                }
            }
        }
    }
}

// ------------------------------------------------------------- tiles

/** A show in Library's grid (and a folder's): its cover, its count, its name. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun LibraryShowTile(
    feed: Feed,
    unplayed: Int,
    small: Boolean,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val sea = com.glasscast.app.ui.seaglass.LocalSea.current != null
    val corner = if (small) 14.dp else 18.dp
    // Held, its menu grows out of the cover (2.3).
    val cover = rememberMenuAnchor()
    // Tapped, the cover flies up into the show's page (2.6).
    val flight = slotKey(feed.url, "tile")
    Column(
        modifier
            .fillMaxWidth()
            .holdForMenu(
                cover,
                onClick = {
                    CoverFlight.key = flight
                    onClick()
                },
                onHold = onLongClick
            )
    ) {
        Box(Modifier.menuAnchor(cover, corner)) {
            // Sea Glass: rounder covers, each lying in a pool of its own color,
            // and the show's name in the serif. 18dp in every look: about a
            // ninth of the cover, the same share as Discover's covers.
            Artwork(
                url = feed.imageUrl,
                sizeDp = if (small) 110.dp else 180.dp,
                corner = corner,
                fill = true,
                modifier = Modifier
                    .seaCoverPool(feed.imageUrl, corner, strength = 0.9f)
                    .flightSource(flight, RoundedCornerShape(corner))
            )
            UnplayedBadge(
                count = unplayed,
                small = small,
                art = feed.imageUrl,
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(if (small) 5.dp else 7.dp)
            )
        }
        Spacer(Modifier.height(if (small) 6.dp else if (sea) 12.dp else 9.dp))
        TileTitle(feed.title, small)
        if (!small && feed.author.isNotBlank()) {
            Text(
                text = feed.author,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun TileTitle(text: String, small: Boolean) {
    val base = com.glasscast.app.ui.seaglass.rowTitleStyle()
    Text(
        text = text,
        style = if (small) base.copy(fontSize = 13.sp, lineHeight = 17.sp) else base,
        color = MaterialTheme.colorScheme.onBackground,
        maxLines = if (small) 1 else 2,
        overflow = TextOverflow.Ellipsis
    )
}

/**
 * A folder in the grid: up to four of its covers in a rounded pane the size
 * of a cover, its name and how many shows. [onClick] gets the pane's center
 * in root coordinates, for the folder to open out of.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun FolderTile(
    name: String,
    feeds: List<Feed>,
    unplayed: Int,
    small: Boolean,
    coverUrl: String = "",
    onClick: (Offset) -> Unit,
    onLongClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val sea = com.glasscast.app.ui.seaglass.LocalSea.current != null
    // Not state: the pane's place is only needed at the moment of a tap.
    val pane = remember { arrayOfNulls<LayoutCoordinates>(1) }
    fun center(): Offset {
        val c = pane[0]?.takeIf { it.isAttached } ?: return Offset.Unspecified
        return c.localToRoot(Offset(c.size.width / 2f, c.size.height / 2f))
    }
    val cover = rememberMenuAnchor()
    Column(
        modifier
            .fillMaxWidth()
            .holdForMenu(cover, onClick = { onClick(center()) }, onHold = onLongClick)
    ) {
        // Held, the pane and its badge swell and lift together.
        Box(Modifier.menuAnchor(cover, if (small) 14.dp else 18.dp)) {
            FolderCovers(
                feeds = feeds,
                corner = if (small) 14.dp else 18.dp,
                coverUrl = coverUrl,
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(1f)
                    .onGloballyPositioned { pane[0] = it }
            )
            UnplayedBadge(
                count = unplayed,
                small = small,
                art = folderBadgeArt(feeds, coverUrl),
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(if (small) 5.dp else 7.dp)
            )
        }
        Spacer(Modifier.height(if (small) 6.dp else if (sea) 12.dp else 9.dp))
        TileTitle(name, small)
        if (!small) {
            Text(
                text = showCount(feeds.size),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1
            )
        }
    }
}

internal fun showCount(n: Int): String = if (n == 1) tr("1 show") else tr("{0} shows", n)

/**
 * The folder's pane: its first four covers in a square of two by two. A
 * raised fill in Original, a groove in the paper in Sea Glass, frosted glass
 * in Glass. Empty places stay empty, as on a home screen.
 */
@Composable
internal fun FolderCovers(
    feeds: List<Feed>,
    corner: Dp,
    modifier: Modifier = Modifier,
    /** The pane's own fill, for a page with a ground of its own (the TV's). */
    fill: Color? = null,
    /** The folder's own cover (FolderArt), in place of the four; blank for none. */
    coverUrl: String = ""
) {
    val shape = RoundedCornerShape(corner)
    val sea = com.glasscast.app.ui.seaglass.LocalSea.current
    val ground = when {
        sea != null -> Modifier
            .clip(shape)
            .background(com.glasscast.app.ui.seaglass.quietFill(sea))
            .border(0.75.dp, sea.hairline, shape)
        fill != null -> Modifier.clip(shape).background(fill)
        else -> Modifier.glassField(MaterialTheme.colorScheme.surfaceContainerHigh, corner)
    }
    // A cover set or taken off crossfades with the four, rather than swapping.
    androidx.compose.animation.Crossfade(
        targetState = coverUrl,
        animationSpec = tween(280),
        modifier = modifier.then(ground),
        label = "folderCover"
    ) { url ->
        if (url.isNotBlank()) {
            Artwork(url = url, sizeDp = 180.dp, corner = corner, fill = true)
        } else {
            androidx.compose.foundation.layout.BoxWithConstraints(Modifier.fillMaxSize()) {
                // Margins and gaps scale with the pane, so a small tile is the same picture.
                val pad = maxWidth * 0.09f
                val gap = maxWidth * 0.06f
                val cell = (maxWidth - pad * 2 - gap) / 2
                val covers = feeds.take(4)
                Column(
                    Modifier.padding(pad),
                    verticalArrangement = Arrangement.spacedBy(gap)
                ) {
                    for (row in 0 until 2) {
                        Row(horizontalArrangement = Arrangement.spacedBy(gap)) {
                            for (col in 0 until 2) {
                                val feed = covers.getOrNull(row * 2 + col)
                                if (feed != null) {
                                    Artwork(url = feed.imageUrl, sizeDp = cell, corner = cell * 0.2f)
                                } else {
                                    Spacer(Modifier.size(cell))
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

/**
 * The count on a cover, in that cover's own color ([art]: its accent, as the
 * show page uses it): a filled badge in Original and Glass, a pebble of
 * glass in that color in Sea Glass. It pops in when episodes arrive, rolls
 * when the number changes, and shrinks away at zero. Shown at once when the
 * page appears, never animated in then. Settings can turn the counts off
 * (Settings.unplayedCounts; the roots pass zero).
 */
@Composable
internal fun UnplayedBadge(count: Int, small: Boolean, art: String, modifier: Modifier = Modifier) {
    // The last count above zero, so the badge keeps its number while it leaves.
    val last = remember { intArrayOf(count) }
    if (count > 0) last[0] = count
    AnimatedVisibility(
        visible = count > 0,
        modifier = modifier,
        enter = scaleIn(spring(dampingRatio = 0.55f, stiffness = 600f), initialScale = 0.3f) + fadeIn(tween(120)),
        exit = scaleOut(tween(180), targetScale = 0.5f) + fadeOut(tween(160)),
        label = "unplayedBadge"
    ) {
        BadgeBody(last[0], small, art)
    }
}

@Composable
private fun BadgeBody(count: Int, small: Boolean, art: String) {
    val height = if (small) 18.dp else 22.dp
    val style = (if (small) MaterialTheme.typography.labelSmall else MaterialTheme.typography.labelMedium)
        .copy(fontWeight = FontWeight.Bold, fontFeatureSettings = "tnum")
    val sea = com.glasscast.app.ui.seaglass.LocalSea.current
    val liquid = com.glasscast.app.ui.liquid.LocalLiquid.current
    val inner = Modifier
        .heightIn(min = height)
        .widthIn(min = height)
        .padding(horizontal = if (small) 5.dp else 6.5.dp)
    val number: @Composable (Color) -> Unit = { ink ->
        AnimatedContent(
            targetState = count,
            transitionSpec = {
                val up = targetState > initialState
                (slideInVertically(tween(200)) { h -> if (up) h / 2 else -h / 2 } + fadeIn(tween(160))) togetherWith
                    (slideOutVertically(tween(200)) { h -> if (up) -h / 2 else h / 2 } + fadeOut(tween(120))) using
                    SizeTransform(clip = false)
            },
            label = "badgeCount"
        ) { n ->
            Text(text = if (n > 99) "99+" else n.toString(), style = style, color = ink, maxLines = 1)
        }
    }
    val pill = RoundedCornerShape(percent = 50)
    // The cover's accent. Until its colors are read (the first time a cover
    // is seen; they're cached after) it's the app's accent, and it eases over.
    val (colors, known) = rememberArtworkColors(art)
    val spec = if (known) androidx.compose.animation.core.snap<Color>() else tween<Color>(320)
    val fillColor by androidx.compose.animation.animateColorAsState(colors.accent, spec, label = "badgeFill")
    val inkColor by androidx.compose.animation.animateColorAsState(colors.onAccent, spec, label = "badgeInk")
    if (sea != null) {
        val pigment = com.glasscast.app.ui.seaglass.animatePigment(
            com.glasscast.app.ui.seaglass.rememberPigment(colors.accent, sea.dark),
            millis = if (known) 0 else 320
        )
        com.glasscast.app.ui.seaglass.GlassSurface(pigment = pigment, dark = sea.dark, seed = 41) {
            Box(inner, contentAlignment = Alignment.Center) { number(pigment.ink) }
        }
        return
    }
    Box(
        Modifier
            .shadow(3.dp, pill, ambientColor = Color.Black.copy(alpha = 0.3f), spotColor = Color.Black.copy(alpha = 0.3f))
            .clip(pill)
            .background(fillColor)
            // A hairline, so a badge the color of the cover under it still has an edge.
            .border(0.75.dp, Color.White.copy(alpha = if (liquid != null) 0.45f else 0.30f), pill)
            .then(inner),
        contentAlignment = Alignment.Center
    ) { number(inkColor) }
}

/** What a folder's count takes its color from: its own cover, or the one the badge sits on (top right). */
internal fun folderBadgeArt(feeds: List<Feed>, coverUrl: String): String =
    coverUrl.ifBlank { (feeds.getOrNull(1) ?: feeds.firstOrNull())?.imageUrl.orEmpty() }

// ------------------------------------------------------------- the folder's page

/**
 * Inside a folder: its name as the page's title and its shows in the same
 * grid as Library, at the same size, with the same pinch. ⋯ has Rename and
 * Ungroup; a show's long-press has Move to folder (No folder takes it out).
 */
@Composable
internal fun FolderScreen(
    name: String,
    feeds: List<Feed>,
    unplayed: (Feed) -> Int,
    gridSize: GridSize,
    onGridSize: (GridSize) -> Unit,
    bottomInset: Dp,
    hazeState: HazeState,
    onBack: () -> Unit,
    onOpenFeed: (Feed) -> Unit,
    onShowActions: (Feed) -> Unit,
    onFolderActions: () -> Unit
) {
    val gridState = rememberLazyGridState()
    val morph = rememberGridMorph(gridSize)
    val small = morph.shown == GridSize.SMALL
    val collapse = rememberTitleCollapse(
        { gridState.firstVisibleItemIndex },
        { gridState.firstVisibleItemScrollOffset }
    )
    val pageGlass = com.glasscast.app.ui.liquid.rememberPageBackdrop(MaterialTheme.colorScheme.background)
    Box(Modifier.fillMaxSize()) {
        LazyVerticalGrid(
            columns = GridCells.Adaptive(minSize = morph.shown.cell()),
            state = gridState,
            modifier = Modifier
                .fillMaxSize()
                .measuredBy(morph)
                .pinchToResize(gridSize, onGridSize)
                // Frosted Glass: recorded for the bar buttons' glass.
                .liquidBackdrop(pageGlass),
            contentPadding = PaddingValues(start = 20.dp, end = 20.dp, bottom = bottomInset + 24.dp),
            horizontalArrangement = Arrangement.spacedBy(morph.shown.columnGap()),
            verticalArrangement = Arrangement.spacedBy(morph.shown.rowGap())
        ) {
            item(span = { GridItemSpan(maxLineSpan) }, key = "title", contentType = "title") {
                Column {
                    Spacer(Modifier.statusBarsPadding().height(56.dp))
                    Text(
                        text = name,
                        style = MaterialTheme.typography.displaySmall,
                        color = MaterialTheme.colorScheme.onBackground,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.bigTitleFade { collapse.value }
                    )
                    Spacer(Modifier.height(6.dp))
                    Text(
                        text = showCount(feeds.size),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.bigTitleFade { collapse.value }
                    )
                    Spacer(Modifier.height(18.dp))
                }
            }
            items(feeds, key = { it.url }, contentType = { "show" }) { feed ->
                LibraryShowTile(
                    feed = feed,
                    unplayed = unplayed(feed),
                    small = small,
                    onClick = { onOpenFeed(feed) },
                    onLongClick = { onShowActions(feed) },
                    modifier = Modifier
                        .animateItem(fadeInSpec = tileFadeIn(), placementSpec = tilePlacement(), fadeOutSpec = tileFadeOut())
                        .morphing(morph)
                )
            }
        }

        val scrolled by remember {
            derivedStateOf { gridState.firstVisibleItemIndex > 0 || gridState.firstVisibleItemScrollOffset > 0 }
        }
        TopGlassFade(
            hazeState = hazeState,
            pageColor = MaterialTheme.colorScheme.background,
            modifier = Modifier.align(Alignment.TopCenter),
            active = scrolled
        )

        // The bar: back on the left, the folder's name arriving beside it as
        // the big title scrolls away, ⋯ on the right. Library's pills.
        val pillColor = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.94f)
        Box(
            Modifier
                .fillMaxWidth()
                .statusBarsPadding()
                .height(60.dp)
                .padding(horizontal = 14.dp)
        ) {
            Box(
                Modifier
                    .align(Alignment.CenterStart)
                    .chromePill(pillColor, seed = 14, backdrop = pageGlass)
                    .padding(2.dp)
            ) {
                BarButton(Icons.AutoMirrored.Filled.ArrowBack, tr("Back"), onClick = onBack)
            }
            Box(
                Modifier
                    .align(Alignment.CenterStart)
                    .padding(horizontal = 54.dp)
                    .graphicsLayer {
                        val shown = ((collapse.value - 0.55f) / 0.45f).coerceIn(0f, 1f)
                        alpha = shown
                        translationY = (1f - shown) * 8.dp.toPx()
                    }
                    .then(
                        if (com.glasscast.app.ui.liquid.LocalLiquid.current != null) Modifier.padding(horizontal = 8.dp, vertical = 11.dp)
                        else Modifier.chromePill(pillColor, seed = 15).padding(horizontal = 20.dp, vertical = 11.dp)
                    )
            ) {
                Text(
                    text = name,
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            val optionsFrom = rememberMenuAnchor()
            Box(
                Modifier
                    .align(Alignment.CenterEnd)
                    .chromePill(pillColor, seed = 16, backdrop = pageGlass)
                    .padding(2.dp)
                    .menuAnchor(optionsFrom)
            ) {
                BarButton(Icons.Filled.MoreHoriz, tr("Folder options")) {
                    optionsFrom.press()
                    onFolderActions()
                }
            }
        }
    }
}

// ------------------------------------------------------------- the menu

/**
 * Library's long-press menu, as pages of one sheet: a show's actions, where
 * to move it, a new folder's name, unsubscribing; a folder's actions and its
 * new name. Going deeper slides the next page in from the side and the sheet
 * grows or shrinks to fit, instead of one sheet dropping and another rising.
 */
internal sealed interface LibraryMenu {
    /** How deep the page is, for which way it slides. */
    val depth: Int

    data class ShowActions(val feed: Feed) : LibraryMenu {
        override val depth: Int get() = 0
    }

    data class MoveTo(val feed: Feed) : LibraryMenu {
        override val depth: Int get() = 1
    }

    data class NewFolder(val feed: Feed) : LibraryMenu {
        override val depth: Int get() = 2
    }

    data class Unsubscribe(val feed: Feed) : LibraryMenu {
        override val depth: Int get() = 1
    }

    data class FolderActions(val name: String) : LibraryMenu {
        override val depth: Int get() = 0
    }

    data class Rename(val name: String) : LibraryMenu {
        override val depth: Int get() = 1
    }
}

@Composable
internal fun LibraryMenuSheet(
    menu: LibraryMenu?,
    onMenu: (LibraryMenu?) -> Unit,
    store: FeedStore,
    feeds: List<Feed>,
    /** A folder was renamed (or joined another): the open folder follows it. */
    onRenamed: (from: String, to: String) -> Unit,
    onUngrouped: (String) -> Unit,
    /** Folders' own covers. */
    art: com.glasscast.app.data.FolderArt
) {
    val toast = LocalToast.current
    val scope = rememberCoroutineScope()
    val haptics = rememberHaptics()
    val covers by art.covers.collectAsStateWithLifecycle()
    // The photo picker outlives the sheet (it closes as the picker opens),
    // so it's held here, above the sheet, with the folder it's for.
    var coverFor by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf<String?>(null) }
    val pickCover = androidx.activity.compose.rememberLauncherForActivityResult(
        androidx.activity.result.contract.ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        val name = coverFor
        coverFor = null
        if (uri != null && name != null) {
            scope.launch {
                if (art.set(name, uri)) {
                    haptics.play(Haptic.ToggleOn)
                    toast.show(text = tr("Cover set"), artUrl = art.urlFor(name), icon = Icons.Outlined.Image)
                } else {
                    toast.show(text = tr("Couldn't use that picture"), icon = Icons.Outlined.Image)
                }
            }
        }
    }
    val folders = remember(feeds) { folderNames(feeds) }
    val close = { onMenu(null) }

    // A move lands just after the sheet has gone, so the grid's reflow is
    // seen rather than finished behind the sheet.
    fun move(feed: Feed, folder: String) {
        val from = feed.folder
        close()
        if (folder == from) return
        haptics.play(Haptic.Tap)
        scope.launch {
            delay(120)
            store.moveToFolder(feed.url, folder)
        }
        toast.show(
            text = if (folder.isBlank()) tr("Removed from {0}", from) else tr("Moved to {0}", folder),
            artUrl = feed.imageUrl,
            icon = if (folder.isBlank()) Icons.Outlined.GridView else Icons.Outlined.Folder
        )
    }

    /*
     * A show's or a folder's actions are a tray now (2.3), like every ⋯,
     * growing out of the cover that was held; moving to a folder is a page
     * in it. What needs typing or a second look (naming a folder,
     * unsubscribing) is still a sheet.
     */
    val trayFor = menu?.takeIf { it is LibraryMenu.ShowActions || it is LibraryMenu.FolderActions }
    var lastTray by remember { mutableStateOf<LibraryMenu?>(null) }
    androidx.compose.runtime.SideEffect { if (trayFor != null) lastTray = trayFor }
    (trayFor ?: lastTray)?.let { t ->
        GlassMenu(
            expanded = trayFor != null,
            onDismiss = close,
            anchor = PressedAnchor,
            content = when (t) {
                is LibraryMenu.ShowActions -> MenuContent(
                    header = MenuHeader(t.feed.title, t.feed.folder.ifBlank { t.feed.author }, t.feed.imageUrl),
                    groups = listOf(
                        listOf(
                            MenuItem(tr("Move to folder"), Icons.Outlined.Folder, page = {
                                MenuPage(
                                    title = tr("Move to folder"),
                                    groups = listOf(
                                        buildList {
                                            add(MenuItem(tr("No folder"), Icons.Outlined.GridView, checked = t.feed.folder.isBlank()) { move(t.feed, "") })
                                            folders.forEach { name ->
                                                add(
                                                    MenuItem(
                                                        name,
                                                        Icons.Outlined.Folder,
                                                        detail = showCount(feeds.count { it.folder == name }),
                                                        checked = t.feed.folder == name
                                                    ) { move(t.feed, name) }
                                                )
                                            }
                                        },
                                        listOf(MenuItem(tr("New folder"), Icons.Outlined.CreateNewFolder) { onMenu(LibraryMenu.NewFolder(t.feed)) })
                                    )
                                )
                            }),
                            MenuItem(tr("Unsubscribe"), Icons.Outlined.DeleteOutline, destructive = true) {
                                onMenu(LibraryMenu.Unsubscribe(t.feed))
                            }
                        )
                    )
                )
                is LibraryMenu.FolderActions -> {
                    val members = feeds.filter { it.folder == t.name }
                    val coverUrl = art.urlFor(t.name, covers)
                    MenuContent(
                        header = MenuHeader(t.name, showCount(members.size), coverUrl.ifBlank { members.firstOrNull()?.imageUrl.orEmpty() }),
                        groups = listOf(
                            buildList {
                                add(MenuItem(tr("Rename"), Icons.Outlined.Edit) { onMenu(LibraryMenu.Rename(t.name)) })
                                add(MenuItem(tr("Choose cover"), Icons.Outlined.Image) {
                                    coverFor = t.name
                                    pickCover.launch(
                                        androidx.activity.result.PickVisualMediaRequest(
                                            androidx.activity.result.contract.ActivityResultContracts.PickVisualMedia.ImageOnly
                                        )
                                    )
                                })
                                if (coverUrl.isNotBlank()) {
                                    add(MenuItem(tr("Remove cover"), Icons.Outlined.HideImage) { art.remove(t.name) })
                                }
                                add(MenuItem(tr("Ungroup"), Icons.Outlined.FolderOff) {
                                    haptics.play(Haptic.ToggleOff)
                                    onUngrouped(t.name)
                                    art.remove(t.name)
                                    scope.launch {
                                        delay(120)
                                        store.renameFolder(t.name, "")
                                    }
                                    toast.show(text = tr("Ungrouped {0}", t.name), icon = Icons.Outlined.GridView)
                                })
                            }
                        )
                    )
                }
                else -> MenuContent()
            }
        )
    }

    val current = menu?.takeIf { trayFor == null } ?: return
    GlassSheet(onDismiss = close) {
        AnimatedContent(
            targetState = current,
            transitionSpec = {
                val deeper = targetState.depth >= initialState.depth
                (slideInHorizontally(spring(dampingRatio = 0.92f, stiffness = 420f)) { w -> if (deeper) w / 5 else -w / 5 } +
                    fadeIn(tween(200, delayMillis = 50))) togetherWith
                    (slideOutHorizontally(spring(dampingRatio = 0.92f, stiffness = 420f)) { w -> if (deeper) -w / 5 else w / 5 } +
                        fadeOut(tween(130))) using
                    SizeTransform(clip = true) { _, _ ->
                        spring(dampingRatio = 0.9f, stiffness = 420f, visibilityThreshold = IntSize(1, 1))
                    }
            },
            label = "libraryMenu"
        ) { page ->
            Column(
                Modifier
                    .fillMaxWidth()
                    .imePadding()
                    .navigationBarsPadding()
                    // The confirmation has its own margin under its buttons.
                    .padding(bottom = if (page is LibraryMenu.Unsubscribe) 0.dp else 20.dp)
            ) {
                when (page) {
                    is LibraryMenu.ShowActions -> {
                        SheetHeader(
                            art = { Artwork(url = page.feed.imageUrl, sizeDp = 56.dp, corner = 12.dp) },
                            title = page.feed.title,
                            subtitle = page.feed.folder.ifBlank { page.feed.author }
                        )
                        MenuRow(Icons.Outlined.Folder, tr("Move to folder")) { onMenu(LibraryMenu.MoveTo(page.feed)) }
                        MenuRow(Icons.Outlined.DeleteOutline, tr("Unsubscribe"), tint = ErrorRed) {
                            onMenu(LibraryMenu.Unsubscribe(page.feed))
                        }
                    }

                    is LibraryMenu.MoveTo -> {
                        PageTitle(tr("Move to folder")) { onMenu(LibraryMenu.ShowActions(page.feed)) }
                        Column(
                            Modifier
                                .heightIn(max = 420.dp)
                                .verticalScroll(rememberScrollState())
                        ) {
                            MenuRow(
                                Icons.Outlined.GridView,
                                tr("No folder"),
                                checked = page.feed.folder.isBlank()
                            ) { move(page.feed, "") }
                            folders.forEach { name ->
                                val members = feeds.filter { it.folder == name }
                                MenuRow(
                                    icon = null,
                                    label = name,
                                    detail = showCount(members.size),
                                    leading = {
                                        FolderCovers(members, corner = 8.dp, modifier = Modifier.size(36.dp), coverUrl = art.urlFor(name, covers))
                                    },
                                    checked = page.feed.folder == name
                                ) { move(page.feed, name) }
                            }
                            MenuRow(
                                Icons.Outlined.CreateNewFolder,
                                tr("New folder"),
                                tint = MaterialTheme.colorScheme.primary
                            ) { onMenu(LibraryMenu.NewFolder(page.feed)) }
                        }
                    }

                    is LibraryMenu.NewFolder -> NamePage(
                        title = tr("New folder"),
                        initial = suggestFolderName(page.feed),
                        action = tr("Create"),
                        onBack = { onMenu(LibraryMenu.MoveTo(page.feed)) },
                        onDone = { typed -> move(page.feed, resolveFolderName(typed, folders)) }
                    )

                    is LibraryMenu.Unsubscribe -> ConfirmBody(
                        artUrl = page.feed.imageUrl,
                        title = page.feed.title,
                        subtitle = page.feed.author,
                        meta = store.episodesFor(page.feed.url).size.takeIf { it > 0 }?.let { tr("{0} EPISODES", it) },
                        action = tr("Unsubscribe"),
                        icon = Icons.Outlined.DeleteOutline,
                        onConfirm = { scope.launch { store.unsubscribe(page.feed) } },
                        onDismiss = close
                    )

                    is LibraryMenu.FolderActions -> {
                        val members = feeds.filter { it.folder == page.name }
                        val coverUrl = art.urlFor(page.name, covers)
                        SheetHeader(
                            art = { FolderCovers(members, corner = 12.dp, modifier = Modifier.size(56.dp), coverUrl = coverUrl) },
                            title = page.name,
                            subtitle = showCount(members.size)
                        )
                        MenuRow(Icons.Outlined.Edit, tr("Rename")) { onMenu(LibraryMenu.Rename(page.name)) }
                        MenuRow(Icons.Outlined.Image, tr("Choose cover")) {
                            coverFor = page.name
                            close()
                            pickCover.launch(
                                androidx.activity.result.PickVisualMediaRequest(
                                    androidx.activity.result.contract.ActivityResultContracts.PickVisualMedia.ImageOnly
                                )
                            )
                        }
                        if (coverUrl.isNotBlank()) {
                            MenuRow(Icons.Outlined.HideImage, tr("Remove cover")) {
                                close()
                                art.remove(page.name)
                            }
                        }
                        MenuRow(Icons.Outlined.FolderOff, tr("Ungroup")) {
                            close()
                            haptics.play(Haptic.ToggleOff)
                            onUngrouped(page.name)
                            art.remove(page.name)
                            scope.launch {
                                delay(120)
                                store.renameFolder(page.name, "")
                            }
                            toast.show(text = tr("Ungrouped {0}", page.name), icon = Icons.Outlined.GridView)
                        }
                    }

                    is LibraryMenu.Rename -> NamePage(
                        title = tr("Rename folder"),
                        initial = page.name,
                        action = tr("Save"),
                        onBack = { onMenu(LibraryMenu.FolderActions(page.name)) },
                        onDone = { typed ->
                            val to = resolveFolderName(typed, folders - page.name)
                            close()
                            if (to != page.name) {
                                store.renameFolder(page.name, to)
                                art.rename(page.name, to)
                                onRenamed(page.name, to)
                            }
                        }
                    )
                }
            }
        }
    }
}

@Composable
private fun SheetHeader(art: @Composable () -> Unit, title: String, subtitle: String) {
    Row(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = 24.dp)
            .padding(bottom = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        art()
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
            if (subtitle.isNotBlank()) {
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

/** A deeper page's title, with the way back beside it. */
@Composable
private fun PageTitle(text: String, onBack: () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .padding(start = 12.dp, end = 24.dp, bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            Modifier
                .size(40.dp)
                .clip(CircleShape)
                .clickable(onClick = onBack),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                Icons.AutoMirrored.Filled.ArrowBack,
                contentDescription = tr("Back"),
                tint = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.size(22.dp)
            )
        }
        Spacer(Modifier.width(6.dp))
        Text(
            text = text,
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onSurface
        )
    }
}

@Composable
private fun MenuRow(
    icon: ImageVector?,
    label: String,
    detail: String? = null,
    tint: Color? = null,
    checked: Boolean = false,
    leading: (@Composable () -> Unit)? = null,
    onClick: () -> Unit
) {
    Row(
        Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 24.dp, vertical = if (leading != null) 9.dp else 15.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (leading != null) {
            leading()
            Spacer(Modifier.width(14.dp))
        } else if (icon != null) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = tint ?: MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(21.dp)
            )
            Spacer(Modifier.width(16.dp))
        }
        Column(Modifier.weight(1f)) {
            Text(
                text = label,
                style = MaterialTheme.typography.titleSmall,
                color = tint ?: MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            if (!detail.isNullOrBlank()) {
                Text(
                    text = detail,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1
                )
            }
        }
        if (checked) {
            Icon(
                Icons.Filled.Check,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(20.dp)
            )
        }
    }
}

/**
 * A folder's name, typed: the field with [initial] selected (so typing
 * replaces a suggestion, or the old name), and the button. The keyboard
 * comes up once the page has slid in, not during the slide.
 */
@Composable
private fun NamePage(
    title: String,
    initial: String,
    action: String,
    onBack: () -> Unit,
    onDone: (String) -> Unit
) {
    var value by remember { mutableStateOf(TextFieldValue(initial, TextRange(0, initial.length))) }
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) {
        delay(260)
        focus.requestWhenReady()
    }
    val ready = value.text.isNotBlank()
    val submit = { if (ready) onDone(value.text) }
    PageTitle(title, onBack)
    Column(Modifier.padding(horizontal = 24.dp)) {
        OutlinedTextField(
            value = value,
            onValueChange = { if (it.text.length <= 40) value = it },
            singleLine = true,
            placeholder = {
                Text(
                    tr("Folder name"),
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            },
            textStyle = MaterialTheme.typography.bodyLarge,
            keyboardOptions = KeyboardOptions(
                capitalization = KeyboardCapitalization.Words,
                imeAction = ImeAction.Done
            ),
            keyboardActions = KeyboardActions(onDone = { submit() }),
            colors = OutlinedTextFieldDefaults.colors(
                focusedTextColor = MaterialTheme.colorScheme.onSurface,
                unfocusedTextColor = MaterialTheme.colorScheme.onSurface,
                focusedBorderColor = MaterialTheme.colorScheme.primary,
                unfocusedBorderColor = MaterialTheme.colorScheme.outline,
                cursorColor = MaterialTheme.colorScheme.primary
            ),
            shape = RoundedCornerShape(16.dp),
            modifier = Modifier
                .fillMaxWidth()
                .focusRequester(focus)
        )
        Spacer(Modifier.height(16.dp))
        val accent = MaterialTheme.colorScheme.primary
        SheetPillButton(
            label = action,
            icon = null,
            fill = accent.copy(alpha = if (ready) 0.18f else 0.08f),
            ink = if (ready) accent else MaterialTheme.colorScheme.onSurfaceVariant,
            onClick = submit
        )
    }
}
