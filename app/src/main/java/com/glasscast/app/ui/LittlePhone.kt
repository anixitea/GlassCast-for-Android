package com.glasscast.app.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.outlined.History
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.glasscast.app.GlassCastApp
import com.glasscast.app.data.Background
import com.glasscast.app.data.Episode
import com.glasscast.app.data.Feed
import com.glasscast.app.data.GridSize
import com.glasscast.app.data.Look
import com.glasscast.app.ui.liquid.LiquidBackdrop
import com.glasscast.app.ui.liquid.LiquidChrome
import com.glasscast.app.ui.liquid.LiquidIcons
import com.glasscast.app.ui.liquid.LiquidMini
import com.glasscast.app.ui.liquid.LocalLiquid
import com.glasscast.app.ui.liquid.LocalLiquidBackdrop
import com.glasscast.app.ui.liquid.liquidBackdrop
import com.glasscast.app.ui.scenery.LocalScenery
import com.glasscast.app.ui.scenery.PictureInk
import com.glasscast.app.ui.scenery.Wish
import com.glasscast.app.ui.seaglass.LocalSea
import com.glasscast.app.ui.seaglass.chromePill
import com.glasscast.app.ui.theme.AccentPurple
import com.glasscast.app.ui.theme.LookTheme
import dev.chrisbanes.haze.HazeState

/*
 * The app as a little phone, for Settings > Appearance to show each look by:
 * your Library, with what's playing under it.
 *
 * It isn't a drawing of the app. It was one, and every time the app changed the
 * drawing was a version behind. It's the app's own pieces, the tiles, the
 * pills, the mini player and the tab bar, set out as Library sets them out, in
 * a theme of their own. All of them go by the density they're given, so given
 * a quarter of the screen's they're a quarter of the size: type, corners,
 * glass and all.
 */

/** What's in the little phones: Library as it is now. */
@Immutable
internal class LittleLibrary(
    val items: List<LibraryItem>,
    val unplayed: Map<String, Int>,
    val gridSize: GridSize,
    val folderCover: (String) -> String,
    /** What's playing, or what would be. */
    val episode: Episode?,
    val feed: Feed?,
    val isPlaying: Boolean,
    val progress: Float,
    val waveLine: Boolean,
    val adaptive: Boolean
)

/** How wide the phone in it is, and how much of its height is shown. */
private const val WIDTH = 411f
internal const val LittlePhoneShape = 0.60f

/** Where the page starts, under what would be the status bar. */
private val Top = 20.dp

/** Where the bars stand, over what would be the gesture bar. */
private val Foot = 16.dp

private val Rest = mutableFloatStateOf(0f)

/**
 * [look], by day or at night ([dark]), with [wish] behind its pages. It's there
 * once [ready]: setting out several at once would hold up the page they're on.
 */
@OptIn(ExperimentalLayoutApi::class, androidx.compose.animation.ExperimentalSharedTransitionApi::class)
@Composable
internal fun LittlePhone(
    look: Look,
    dark: Boolean,
    library: LittleLibrary,
    wish: Wish?,
    modifier: Modifier = Modifier,
    ready: Boolean = true
) {
    val app = LocalContext.current.applicationContext as GlassCastApp
    val settings = app.settings
    val dynamicColor by settings.dynamicColor.collectAsStateWithLifecycle()
    val customColorOn by settings.customColorOn.collectAsStateWithLifecycle()
    val customColor by settings.customColor.collectAsStateWithLifecycle()
    val weatherColoring by settings.weatherColoring.collectAsStateWithLifecycle()
    val black by settings.amoledBlack.collectAsStateWithLifecycle()
    val playing by app.player.currentEpisode.collectAsStateWithLifecycle()
    val playingFeed by app.player.currentFeed.collectAsStateWithLifecycle()
    val art = playing?.imageUrl?.ifBlank { playingFeed?.imageUrl.orEmpty() }.orEmpty()
    // As GlassCastActivity settles it: the sky's color, the cover's, or the one picked.
    val cover = rememberArtworkColors(art, dark, AccentPurple).first
    val accent = wish?.sky?.takeIf { weatherColoring }?.let { Color(it.tint) }
        ?: cover.accent.takeIf { dynamicColor && art.isNotBlank() }
        ?: Color(customColor).takeIf { customColorOn }
    val shown = remember { Animatable(0f) }
    LaunchedEffect(ready) { if (ready) shown.animateTo(1f, tween(220)) }

    BoxWithConstraints(modifier.clearAndSetSemantics {}) {
        val density = LocalDensity.current.density
        CompositionLocalProvider(
            LocalDensity provides Density(constraints.maxWidth / WIDTH, 1f),
            LocalStill provides true,
            LocalScenery provides null,
            LocalSharedTransitionScope provides null,
            LocalNavScope provides null,
            LocalPlayerScope provides null
        ) {
            LookTheme(dark, accent, look, black && wish?.sky == null) {
                // The ground's there from the start.
                Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background).consumeWindowInsets(WindowInsets.systemBars)) {
                    if (ready) Box(Modifier.fillMaxSize().graphicsLayer { alpha = shown.value }) { LittleScreen(library, wish) }
                }
            }
        }
        // Over all of it, so none of its buttons are.
        Box(Modifier.matchParentSize().pointerInput(density) {})
    }
}

@Composable
private fun LittleScreen(library: LittleLibrary, wish: Wish?) {
    val glass = LocalLiquid.current
    val ground = MaterialTheme.colorScheme.background
    val behind = remember { LiquidBackdrop() }
    behind.ground = ground
    if (glass != null) SideEffect { behind.tones = glass.tones }
    var size by remember { mutableStateOf(IntSize.Zero) }
    val picture = rememberScene(wish.takeIf { size != IntSize.Zero }, size, ground)
    PictureInk(wish != null) {
        Box(Modifier.fillMaxSize().onSizeChanged { size = it }) {
            Box(Modifier.fillMaxSize().liquidBackdrop(behind.takeIf { glass != null })) {
                if (wish == null) com.glasscast.app.ui.seaglass.SeaLight(tab = 0)
                if (picture != null) Canvas(Modifier.fillMaxSize()) {
                    drawImage(picture, dstSize = IntSize(this.size.width.toInt() + 1, this.size.height.toInt() + 1), filterQuality = FilterQuality.Medium)
                }
                LittlePage(library, pictured = wish != null)
            }
            // Library's buttons.
            Row(
                Modifier
                    .align(Alignment.TopEnd)
                    .padding(top = Top, end = 14.dp)
                    .height(60.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    Modifier
                        .chromePill(MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.94f), seed = 13, backdrop = behind.takeIf { glass != null })
                        .padding(horizontal = 4.dp, vertical = 2.dp)
                ) {
                    BarButton(Icons.Outlined.History, "") {}
                    BarButton(Icons.Filled.Refresh, "") {}
                    BarButton(Icons.Filled.Add, "") {}
                }
            }
            CompositionLocalProvider(LocalLiquidBackdrop provides behind) {
                LittleBars(library, Modifier.align(Alignment.BottomCenter).padding(bottom = Foot))
            }
        }
    }
}

/** Library: its title, its search bar, and as many shows as there's room for. */
@Composable
private fun LittlePage(library: LittleLibrary, pictured: Boolean) {
    val glass = LocalLiquid.current
    val sea = LocalSea.current
    val small = library.gridSize == GridSize.SMALL
    val gap = library.gridSize.columnGap()
    val columns = ((WIDTH.dp - 40.dp + gap) / (library.gridSize.cell() + gap)).toInt().coerceAtLeast(1)
    Column(
        Modifier
            .fillMaxWidth()
            .wrapContentHeight(Alignment.Top, unbounded = true)
            .padding(horizontal = 20.dp)
    ) {
        Spacer(Modifier.height(Top + PageTitleTop))
        Text(tr("Podcasts"), style = MaterialTheme.typography.displaySmall, color = MaterialTheme.colorScheme.onBackground)
        Spacer(Modifier.height(14.dp))
        // With a picture behind it the field lets it through, as every card does in Material Glass.
        val field = glass?.tones?.cardHigh?.let { if (pictured) it.copy(alpha = it.alpha * 0.62f) else it } ?: MaterialTheme.colorScheme.surfaceContainerHigh
        val quiet = MaterialTheme.colorScheme.onSurfaceVariant
        Row(
            Modifier
                .fillMaxWidth()
                .height(50.dp)
                .clip(RoundedCornerShape(25.dp))
                .background(field)
                .then(if (sea != null) Modifier.border(0.75.dp, sea.hairline, RoundedCornerShape(25.dp)) else Modifier)
                .padding(horizontal = 18.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(Icons.Filled.Search, contentDescription = null, tint = quiet, modifier = Modifier.size(20.dp))
            Spacer(Modifier.width(14.dp))
            Text(tr("Search your library"), style = MaterialTheme.typography.bodyMedium, color = quiet, maxLines = 1)
        }
        Spacer(Modifier.height(18.dp))
        // Nothing in it yet: the welcome tour's shows.
        val made = if (library.items.isEmpty()) tourShows() else emptyList()
        val count = minOf(columns * if (small) 4 else 3, if (made.isEmpty()) library.items.size else made.size)
        Column(verticalArrangement = Arrangement.spacedBy(library.gridSize.rowGap())) {
            (0 until count).chunked(columns).forEach { row ->
                Row(horizontalArrangement = Arrangement.spacedBy(gap)) {
                    row.forEach { i ->
                        Box(Modifier.weight(1f)) {
                            when (val item = library.items.getOrNull(i)) {
                                null -> MadeTile(made[i], small)
                                is LibraryItem.Show -> LibraryShowTile(item.feed, library.unplayed[item.feed.url] ?: 0, small, onClick = {}, onLongClick = {})
                                is LibraryItem.Folder -> FolderTile(
                                    item.name, item.feeds, item.feeds.sumOf { library.unplayed[it.url] ?: 0 }, small,
                                    library.folderCover(item.name), onClick = {}, onLongClick = {}
                                )
                            }
                        }
                    }
                    repeat(columns - row.size) { Spacer(Modifier.weight(1f)) }
                }
            }
        }
    }
}

@Composable
private fun MadeTile(show: TourShow, small: Boolean) = Column {
    TourCover(show.art, Modifier.fillMaxWidth().aspectRatio(1f), corner = if (small) 14.dp else 18.dp)
    Spacer(Modifier.height(if (LocalSea.current != null) 12.dp else 9.dp))
    Text(show.name, style = com.glasscast.app.ui.seaglass.rowTitleStyle(), color = MaterialTheme.colorScheme.onBackground, maxLines = 1)
}

/** What floats over the page, in whichever look: the mini player and the tab bar. */
@Composable
private fun LittleBars(library: LittleLibrary, modifier: Modifier) {
    val glass = LocalLiquid.current
    val tabs = listOf(
        GlassTab(tr("Library"), LiquidIcons.Library),
        GlassTab(tr("Latest"), LiquidIcons.Latest),
        GlassTab(tr("Downloads"), LiquidIcons.Downloads),
        GlassTab(tr("Discover"), LiquidIcons.Discover),
        GlassTab(tr("Search"), LiquidIcons.Search),
        GlassTab(tr("Settings"), LiquidIcons.Settings)
    )
    val made = tourShows()[1]
    val episode = library.episode
    val title = episode?.title ?: made.episode
    val show = if (episode != null) library.feed?.title.orEmpty() else made.name
    val art = episode?.imageUrl?.ifBlank { library.feed?.imageUrl.orEmpty() }.orEmpty()
    if (glass != null) {
        LiquidChrome(
            tabs = tabs,
            selected = 0,
            onSelect = {},
            minimize = Rest,
            minimized = false,
            dark = !glass.dark,
            hasAccessory = true,
            accessory = {
                LiquidMini(
                    title = title,
                    show = show,
                    progress = library.progress,
                    isPlaying = library.isPlaying,
                    minimize = Rest,
                    dark = !glass.dark,
                    waveLine = library.waveLine,
                    loading = false,
                    onPlayPause = {},
                    onOpen = {},
                    home = false
                ) {
                    if (episode != null) Artwork(url = art, sizeDp = 48.dp, corner = 0.dp, fill = true)
                    else TourCover(made.art, Modifier.fillMaxSize(), corner = 0.dp)
                }
            },
            modifier = modifier
        )
        return
    }
    val dark = com.glasscast.app.ui.theme.LocalIsDark.current
    val pale = remember(dark) { mutableFloatStateOf(if (dark) 1f else 0f) }
    val (colors, _) = rememberArtworkColors(art)
    Column(modifier) {
        MiniPlayer(
            episode = episode ?: remember(title) { Episode(guid = "", feedUrl = "", title = title, audioUrl = "") },
            feed = library.feed ?: remember(show) { Feed(url = "", title = show) },
            isPlaying = library.isPlaying,
            positionMs = (library.progress * 10_000f).toLong(),
            durationMs = 10_000L,
            collapse = Rest,
            collapsed = false,
            pale = pale,
            barBounds = { null },
            onPlayPause = {},
            onOpen = {},
            waveLine = library.waveLine,
            home = false
        )
        GlassTabBar(
            tabs = tabs,
            selectedIndex = 0,
            hazeState = remember { HazeState() },
            onTabSelected = {},
            tint = { if (library.adaptive && dark) colors.chromeBarPale else colors.chromeBar },
            content = { if (library.adaptive && dark) ChromeInk else BarContentLight }
        )
    }
}

/**
 * What [look] has behind its pages now, by day or at night as [chosenDark] has
 * it: for a look that isn't the one that's on. Null for nothing.
 */
@Composable
internal fun rememberWish(look: Look, chosenDark: Boolean): Wish? {
    val app = LocalContext.current.applicationContext as GlassCastApp
    val current by app.settings.background.collectAsStateWithLifecycle()
    val on by app.settings.look.collectAsStateWithLifecycle()
    val real by app.settings.weatherReal.collectAsStateWithLifecycle()
    val held by app.settings.weatherSky.collectAsStateWithLifecycle()
    val live by app.weather.sky.collectAsStateWithLifecycle()
    val background = if (look == on) current else remember(look, on, current) { app.settings.backgroundOf(look) }
    return when (background) {
        Background.NONE -> null
        Background.WEATHER -> (held ?: live)?.let { Wish(Background.WEATHER, it, real, it.dark) }
        else -> Wish(background, null, real = false, dark = chosenDark)
    }
}
