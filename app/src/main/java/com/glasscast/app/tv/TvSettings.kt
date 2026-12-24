@file:OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)

package com.glasscast.app.tv

import androidx.compose.material.icons.outlined.Animation
import androidx.compose.material.icons.outlined.LocationOn
import com.glasscast.app.data.WeatherPlace
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.outlined.Logout
import androidx.compose.material.icons.automirrored.outlined.VolumeOff
import androidx.compose.material.icons.automirrored.outlined.VolumeUp
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.outlined.Block
import androidx.compose.material.icons.outlined.FastForward
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.ChatBubbleOutline
import androidx.compose.material.icons.outlined.LocalCafe
import androidx.compose.material.icons.outlined.MusicOff
import androidx.compose.material.icons.outlined.Numbers
import androidx.compose.material.icons.outlined.Opacity
import androidx.compose.material.icons.outlined.Palette
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material.icons.outlined.PlayCircle
import androidx.compose.material.icons.outlined.Podcasts
import androidx.compose.material.icons.outlined.Public
import androidx.compose.material.icons.outlined.Subtitles
import androidx.compose.material.icons.outlined.Sync
import androidx.compose.material.icons.outlined.SystemUpdate
import androidx.compose.material.icons.outlined.Wallpaper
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
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.glasscast.app.GlassCastApp
import com.glasscast.app.data.AppIcon
import com.glasscast.app.data.Background
import com.glasscast.app.data.GOOGLE_SIGN_IN
import com.glasscast.app.data.GPodderSync
import com.glasscast.app.data.Look
import com.glasscast.app.data.SecretStore
import com.glasscast.app.data.Settings
import com.glasscast.app.data.ShowSort
import com.glasscast.app.data.Sky
import com.glasscast.app.data.StoreRegion
import com.glasscast.app.ui.AppIconImage
import com.glasscast.app.ui.AppIconShape
import com.glasscast.app.ui.ArtworkColors
import com.glasscast.app.ui.BUY_ME_A_COFFEE
import com.glasscast.app.ui.CONTACT
import com.glasscast.app.ui.THE_GLASS_MAKER
import com.glasscast.app.ui.Badge
import com.glasscast.app.ui.ChromeInk
import com.glasscast.app.ui.Icon
import com.glasscast.app.ui.IconBadge
import com.glasscast.app.ui.Spinner
import com.glasscast.app.ui.agoText
import com.glasscast.app.ui.chromeButton
import com.glasscast.app.ui.formatBackupTime
import com.glasscast.app.ui.liquid.clear
import com.glasscast.app.ui.lookLabelStyle
import com.glasscast.app.ui.nameOf
import com.glasscast.app.ui.requestSafely
import com.glasscast.app.ui.requestWhenReady
import com.glasscast.app.ui.scenery.Wish
import com.glasscast.app.ui.skipForwardIcon
import com.glasscast.app.ui.tr
import com.glasscast.app.update.UpdateState
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/*
 * Settings, for the sofa (2.7): what there is to set down the left, and what's
 * in the one the remote is on beside it. Every setting is a few presses from
 * where you come in, with its name in words and how it's set at the end of its
 * row, as on the phone. (It was one long page of buttons, and only a line of
 * small letters over each lot said what they were for.)
 *
 * The right follows the remote down the left a moment behind it, so running
 * past a page doesn't set it out. Right or OK goes in, and Left or Back comes
 * out where it went in.
 */

internal enum class TvSettingsPage(val icon: ImageVector, val color: Color) {
    APPEARANCE(Icons.Outlined.Palette, Badge.Blue),
    BACKGROUND(Icons.Outlined.Wallpaper, Badge.Green),
    PLAYBACK(Icons.Outlined.PlayCircle, Badge.Orange),
    LIBRARY(Icons.Outlined.Podcasts, Badge.Purple),
    TRANSCRIPTS(Icons.Outlined.Subtitles, Badge.Teal),
    SYNC(Icons.Outlined.Sync, Badge.Indigo),
    ABOUT(Icons.Outlined.Info, Badge.Gray);

    val label: String
        get() = when (this) {
            APPEARANCE -> tr("Appearance")
            BACKGROUND -> tr("Background")
            PLAYBACK -> tr("Playback")
            LIBRARY -> tr("Library")
            TRANSCRIPTS -> tr("Transcripts")
            SYNC -> tr("Sync")
            ABOUT -> tr("About")
        }
}

/** How long the remote has been on a stop when its page comes up. */
private const val PAGE_AFTER_MS = 130L

/** The left column, and the room between it and the page. */
private val StopsWidth = 218.dp
private val StopsGap = 28.dp

@OptIn(ExperimentalComposeUiApi::class)
@Composable
internal fun TvSettingsScreen(
    settings: Settings,
    library: TvLittleLibrary,
    colors: ArtworkColors,
    focusRequester: FocusRequester,
    updateWaiting: Boolean,
    signingIn: Boolean,
    onSignIn: () -> Unit
) {
    val kept = LocalTvKept.current
    /** The page that's up. */
    var page by remember {
        mutableStateOf(kept.opened(TvKept.SETTINGS)?.let { name -> TvSettingsPage.entries.firstOrNull { it.name == name } } ?: TvSettingsPage.APPEARANCE)
    }
    /** The stop the remote was last on. */
    var over by remember { mutableStateOf(page) }
    var inside by remember { mutableStateOf(false) }
    val stops = remember { TvSettingsPage.entries.associateWith { FocusRequester() } }
    /** Where each page is gone into. */
    val doors = remember { TvSettingsPage.entries.associateWith { FocusRequester() } }
    val scope = rememberCoroutineScope()

    fun show(next: TvSettingsPage) {
        page = next
        kept.open(TvKept.SETTINGS, next.name)
    }
    LaunchedEffect(over) {
        if (over == page) return@LaunchedEffect
        delay(PAGE_AFTER_MS)
        show(over)
    }
    fun goIn() {
        show(over)
        scope.launch { doors.getValue(over).requestWhenReady(attempts = 12) }
    }
    BackHandler(enabled = inside) { stops.getValue(page).requestSafely() }

    Row(Modifier.fillMaxSize().padding(start = TvSpacing.overscanH)) {
        Column(
            Modifier
                .width(StopsWidth)
                .fillMaxHeight()
                .padding(top = TvSpacing.overscanV)
                // From the page it comes back to the stop that's up, wherever on the page it was.
                .focusProperties {
                    enter = { way -> if (way.isArrow()) stops.getValue(page) else FocusRequester.Default }
                    exit = { way -> if (way == FocusDirection.Up || way == FocusDirection.Down) FocusRequester.Cancel else FocusRequester.Default }
                }
                .focusGroup()
                .onPreviewKeyEvent { e ->
                    if (e.key != Key.DirectionRight) return@onPreviewKeyEvent false
                    if (e.type == KeyEventType.KeyDown) goIn()
                    true
                },
            verticalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            TvHeading(tr("Settings"), null, colors)
            TvSettingsPage.entries.forEach { stop ->
                TvSettingsStop(
                    stop = stop,
                    shown = stop == page,
                    dot = stop == TvSettingsPage.ABOUT && updateWaiting,
                    accent = colors.chromeButton,
                    modifier = Modifier
                        .focusRequester(stops.getValue(stop))
                        .then(if (stop == page) Modifier.focusRequester(focusRequester) else Modifier)
                        .onFocusChanged { if (it.isFocused) over = stop }
                        .tvLeftIsRail(),
                    onClick = ::goIn
                )
            }
        }
        Spacer(Modifier.width(StopsGap))
        Box(
            Modifier
                .weight(1f)
                .fillMaxHeight()
                .onFocusChanged { inside = it.hasFocus }
                .focusProperties {
                    exit = { way -> if (way.isArrow() && way != FocusDirection.Left) FocusRequester.Cancel else FocusRequester.Default }
                }
                .focusGroup()
        ) {
            key(page) {
                val up = remember { Animatable(0f) }
                LaunchedEffect(Unit) { up.animateTo(1f, tween(200, easing = FastOutSlowInEasing)) }
                Box(
                    Modifier
                        .fillMaxSize()
                        .graphicsLayer {
                            alpha = up.value
                            translationY = (1f - up.value) * 10.dp.toPx()
                        }
                ) {
                    val door = doors.getValue(page)
                    when (page) {
                        TvSettingsPage.APPEARANCE -> AppearancePane(settings, library, colors, door)
                        TvSettingsPage.BACKGROUND -> BackgroundPane(settings, colors, door)
                        TvSettingsPage.PLAYBACK -> PlaybackPane(settings, colors, door)
                        TvSettingsPage.LIBRARY -> LibraryPane(settings, colors, door)
                        TvSettingsPage.TRANSCRIPTS -> TranscriptsPane(colors, door)
                        TvSettingsPage.SYNC -> SyncPane(colors, door, signingIn, onSignIn)
                        TvSettingsPage.ABOUT -> AboutPane(colors, door)
                    }
                }
            }
        }
    }
}

/** A stop down the left: its badge and its name, a quiet piece while its page is up and lit with the remote on it. */
@Composable
private fun TvSettingsStop(
    stop: TvSettingsPage,
    shown: Boolean,
    /** Something's waiting in it. */
    dot: Boolean,
    accent: Color,
    modifier: Modifier,
    onClick: () -> Unit
) = TvGlass(
    accent = accent,
    modifier = modifier.fillMaxWidth(),
    rest = if (shown) 0.30f else 0f,
    bare = !shown,
    recipe = com.glasscast.app.ui.seaglass.GlassRecipe.Quiet,
    seed = glassSeed(stop.name),
    grow = 1.02f,
    onClick = onClick
) { ink ->
    Row(
        Modifier.fillMaxWidth().padding(start = 8.dp, end = 16.dp, top = 7.dp, bottom = 7.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        IconBadge(stop.icon, stop.color, size = 30.dp)
        Spacer(Modifier.width(13.dp))
        Text(
            text = stop.label,
            style = MaterialTheme.typography.titleSmall,
            color = ink,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f)
        )
        if (dot) Box(Modifier.size(9.dp).clip(CircleShape).background(ink))
    }
}

// ---------------------------------------------------------------- the pieces

/** A page's own column: its name in line with Settings', and what's in it under that. */
@Composable
private fun Pane(title: String, colors: ArtworkColors, content: @Composable ColumnScope.() -> Unit) {
    val scroll = rememberScrollState()
    androidx.compose.runtime.CompositionLocalProvider(
        androidx.compose.foundation.gestures.LocalBringIntoViewSpec provides rememberTvTopOf(scroll, 110.dp)
    ) {
    Column(
        Modifier
            .fillMaxSize()
            .verticalScroll(scroll)
            .padding(start = PaneRoom, end = TvSpacing.overscanH, bottom = TvSpacing.overscanV + 12.dp)
    ) {
        PaneTitle(title, colors)
        content()
    }
    }
}

/** What's on the pane's left inside its edge, for a row or a tile to grow into. */
private val PaneRoom = 8.dp

/** [listed]: in a list, whose own margin is over it. */
@Composable
private fun PaneTitle(title: String, colors: ArtworkColors, listed: Boolean = false) = Text(
    text = title,
    style = MaterialTheme.typography.headlineSmall,
    color = colors.content,
    modifier = Modifier.padding(start = 6.dp, top = if (listed) 11.dp else TvSpacing.overscanV + 11.dp, bottom = 23.dp)
)

@Composable
private fun PaneHeading(text: String, colors: ArtworkColors) = Text(
    text = text,
    style = MaterialTheme.typography.titleSmall,
    color = colors.contentVariant,
    modifier = Modifier.padding(start = 6.dp, top = 24.dp, bottom = 10.dp)
)

/** A line under a group: how it stands, or what to do next. */
@Composable
private fun PaneNote(text: String, colors: ArtworkColors, wrong: Boolean = false) = Text(
    text = text,
    style = MaterialTheme.typography.bodySmall,
    color = if (wrong) WrongInk else colors.contentVariant,
    modifier = Modifier.padding(start = 6.dp, top = 12.dp)
)

private val WrongInk = Color(0xFFFF8A80)

/** Where a row is in its group, for its corners. */
private enum class Place(val first: Boolean, val last: Boolean) { ONLY(true, true), TOP(true, false), MIDDLE(false, false), FOOT(false, true) }

private fun placeOf(i: Int, of: Int): Place = when {
    of == 1 -> Place.ONLY
    i == 0 -> Place.TOP
    i == of - 1 -> Place.FOOT
    else -> Place.MIDDLE
}

@Composable
private fun RowInside(
    icon: ImageVector?,
    badge: Color,
    label: String,
    colors: ArtworkColors,
    modifier: Modifier,
    glyph: Color = Color.White,
    trailing: @Composable RowScope.() -> Unit
) = Row(
    modifier.fillMaxWidth().heightIn(min = 60.dp).padding(start = 14.dp, end = 18.dp),
    verticalAlignment = Alignment.CenterVertically
) {
    if (icon != null) {
        IconBadge(icon, badge, size = 32.dp, glyph = glyph)
        Spacer(Modifier.width(14.dp))
    } else Spacer(Modifier.width(6.dp))
    Text(
        text = label,
        style = MaterialTheme.typography.titleSmall,
        color = colors.content,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
        modifier = Modifier.weight(1f)
    )
    Spacer(Modifier.width(14.dp))
    trailing()
}

/** A setting that's pressed. */
@Composable
private fun TvSettingRow(
    icon: ImageVector?,
    badge: Color,
    label: String,
    colors: ArtworkColors,
    place: Place,
    modifier: Modifier = Modifier,
    /** What's drawn on the badge, where white wouldn't show. */
    glyph: Color = Color.White,
    onClick: () -> Unit,
    trailing: @Composable RowScope.() -> Unit = {}
) = RowInside(
    icon, badge, label, colors,
    modifier.tvFocusableRow(accent = colors.chromeButton, shape = tvRowShape(place.first, place.last), rest = tvPlainCard(colors), onClick = onClick),
    glyph, trailing
)

/** On or off. */
@Composable
private fun TvSwitchRow(
    icon: ImageVector,
    badge: Color,
    label: String,
    on: Boolean,
    colors: ArtworkColors,
    place: Place,
    modifier: Modifier = Modifier,
    onChange: (Boolean) -> Unit
) = TvSettingRow(icon, badge, label, colors, place, modifier.semantics { role = Role.Switch }, onClick = { onChange(!on) }) {
    TvSwitch(on, colors.chromeButton)
}

/** One of two or three, side by side at the end of the row. The remote comes in on the one that's chosen. */
@OptIn(ExperimentalComposeUiApi::class)
@Composable
private fun TvChoiceRow(
    icon: ImageVector,
    badge: Color,
    label: String,
    options: List<String>,
    chosen: Int,
    colors: ArtworkColors,
    place: Place,
    /** Goes to the chosen one, where the page is gone into here. */
    door: FocusRequester? = null,
    onChoose: (Int) -> Unit
) {
    val on = remember { FocusRequester() }
    // On a card, what isn't chosen is the card's own color a step on.
    val tones = tvTones()
    val onCard = remember(tones) { tones?.copy(button = tones.clear()) }
    RowInside(
        icon, badge, label, colors,
        Modifier
            .tvCardAround(tvRowShape(place.first, place.last), colors.chromeButton, tvPlainCard(colors))
            .focusProperties { enter = { way -> if (way.isArrow()) on else FocusRequester.Default } }
            .focusGroup()
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy(9.dp)) {
            options.forEachIndexed { i, option ->
                TvGlass(
                    accent = colors.chromeButton,
                    modifier = Modifier
                        .then(if (i == chosen) Modifier.focusRequester(on).then(if (door != null) Modifier.focusRequester(door) else Modifier) else Modifier)
                        .semantics { selected = i == chosen },
                    filled = i == chosen,
                    focusLights = false,
                    recipe = com.glasscast.app.ui.seaglass.GlassRecipe.Quiet,
                    seed = glassSeed(option),
                    grow = 1.04f,
                    glass = onCard,
                    onClick = { onChoose(i) }
                ) { ink ->
                    Text(
                        text = option,
                        style = MaterialTheme.typography.labelLarge,
                        color = ink,
                        maxLines = 1,
                        modifier = Modifier.padding(horizontal = 17.dp, vertical = 9.dp)
                    )
                }
            }
        }
    }
}

/** One of a list, each a row. */
@Composable
private fun TvRadioRow(label: String, on: Boolean, colors: ArtworkColors, place: Place, modifier: Modifier = Modifier, onClick: () -> Unit) =
    TvSettingRow(null, Color.Unspecified, label, colors, place, modifier.semantics { role = Role.RadioButton; selected = on }, onClick = onClick) {
        if (on) Icon(Icons.Filled.Check, contentDescription = null, tint = colors.chromeButton, modifier = Modifier.size(24.dp))
    }

@Composable
private fun RowValue(text: String, colors: ArtworkColors, wrong: Boolean = false) = Text(
    text = text,
    style = MaterialTheme.typography.bodyMedium,
    color = if (wrong) WrongInk else colors.contentVariant,
    maxLines = 1,
    overflow = TextOverflow.Ellipsis,
    modifier = Modifier.padding(end = 2.dp)
)

@Composable
private fun RowChevron(colors: ArtworkColors) =
    Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = null, tint = colors.contentVariant, modifier = Modifier.padding(start = 4.dp).size(22.dp))

/** A tile that's one of several to pick: what it is, its name under it, and a check on the chosen one's corner. */
@Composable
private fun PickTile(
    label: @Composable () -> Unit,
    chosen: Boolean,
    colors: ArtworkColors,
    modifier: Modifier = Modifier,
    corner: androidx.compose.ui.unit.Dp,
    onClick: () -> Unit,
    picture: @Composable () -> Unit
) {
    val accent = colors.chromeButton
    val room = 7.dp
    Column(
        modifier
            .semantics { role = Role.RadioButton; selected = chosen }
            .tvFocusable(shape = RoundedCornerShape(corner + room), accent = accent, scale = 1.05f, onClick = onClick)
            .padding(room),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Box {
            Box(
                Modifier
                    .fillMaxWidth()
                    .aspectRatio(16f / 9f)
                    .border(if (chosen) 2.5.dp else 1.dp, if (chosen) accent else colors.content.copy(alpha = 0.14f), RoundedCornerShape(corner))
                    .padding(4.dp)
                    .clip(RoundedCornerShape(corner - 3.dp)),
                contentAlignment = Alignment.Center
            ) { picture() }
            if (chosen) Box(
                Modifier.align(Alignment.TopEnd).padding(top = 0.dp).size(21.dp).clip(CircleShape).background(accent),
                contentAlignment = Alignment.Center
            ) {
                Icon(Icons.Filled.Check, contentDescription = null, tint = inkOn(accent), modifier = Modifier.size(15.dp))
            }
        }
        Spacer(Modifier.height(8.dp))
        label()
    }
}

// ----------------------------------------------------------------- the pages

@Composable
private fun AppearancePane(settings: Settings, library: TvLittleLibrary, colors: ArtworkColors, door: FocusRequester) {
    val look by settings.look.collectAsStateWithLifecycle()
    val glassLiquid by settings.glassLiquid.collectAsStateWithLifecycle()
    // Set out one at a time: each is a page of the app.
    var ready by remember { mutableIntStateOf(0) }
    LaunchedEffect(Unit) {
        while (ready < Look.entries.size) {
            delay(if (ready == 0) 90 else 60)
            ready++
        }
    }
    Pane(tr("Appearance"), colors) {
        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            Look.entries.forEachIndexed { i, it ->
                PickTile(
                    label = {
                        Text(
                            text = when (it) {
                                Look.ORIGINAL -> tr("Original")
                                Look.SEA_GLASS -> tr("Sea Glass")
                                Look.LIQUID_GLASS -> tr("Material Glass")
                            },
                            style = lookLabelStyle(it, look == it),
                            color = if (look == it) colors.content else colors.contentVariant,
                            maxLines = 1
                        )
                    },
                    chosen = look == it,
                    colors = colors,
                    corner = 16.dp,
                    modifier = Modifier.weight(1f).then(if (look == it) Modifier.focusRequester(door) else Modifier),
                    onClick = { settings.setLook(it) }
                ) { LittleTv(it, settings, library, ready = ready > i, Modifier.fillMaxSize()) }
            }
        }
        if (look == Look.LIQUID_GLASS) {
            Spacer(Modifier.height(18.dp))
            TvChoiceRow(
                Icons.Outlined.Opacity, Badge.Indigo, tr("Glass"), listOf(tr("Frosted"), tr("Liquid")), if (glassLiquid) 1 else 0,
                colors, Place.ONLY
            ) { settings.setGlassLiquid(it == 1) }
        }
    }
}

/** One of the Background page's pieces, in the order they come. */
private sealed interface Scene {
    data class Heading(val text: String) : Scene
    data class Tile(
        val label: String, val wish: Wish?, val chosen: Boolean,
        /** It's whatever it's doing outside. */
        val live: Boolean = false,
        val pick: () -> Unit
    ) : Scene
    data object Weather : Scene
}

private const val SCENES_ACROSS = 4

@Composable
private fun BackgroundPane(settings: Settings, colors: ArtworkColors, door: FocusRequester) {
    val look by settings.look.collectAsStateWithLifecycle()
    val background by settings.background.collectAsStateWithLifecycle()
    val held by settings.weatherSky.collectAsStateWithLifecycle()
    val real by settings.weatherReal.collectAsStateWithLifecycle()
    val coloring by settings.weatherColoring.collectAsStateWithLifecycle()
    val motion by settings.backgroundMotion.collectAsStateWithLifecycle()
    val app = LocalContext.current.applicationContext as GlassCastApp
    val outside by app.weather.sky.collectAsStateWithLifecycle()
    val place by app.weather.place.collectAsStateWithLifecycle()
    val trouble by app.weather.trouble.collectAsStateWithLifecycle()
    fun tile(it: Background) = Scene.Tile(nameOf(it), tvWish(it, null, false), it == background) { settings.setBackground(it) }
    val scenes = buildList {
        add(tile(Background.NONE))
        Background.entries.filter { it.look == look }.forEach { add(tile(it)) }
        add(Scene.Heading(tr("Weather")))
        add(Scene.Tile(tr("Live"), tvWish(Background.WEATHER, outside ?: Sky.SUNSET, real), background == Background.WEATHER && held == null, live = true) {
            settings.setWeatherSky(null)
            settings.setBackground(Background.WEATHER)
            app.weather.start()
        })
        Sky.entries.filter { it != Sky.SNOWY_NIGHT }.forEach { sky ->
            add(Scene.Tile(nameOf(sky), tvWish(Background.WEATHER, sky, real), background == Background.WEATHER && held == sky) {
                settings.setWeatherSky(sky)
                settings.setBackground(Background.WEATHER)
            })
        }
        add(Scene.Weather)
        add(Scene.Heading(tr("More Backgrounds")))
        Background.entries.filter { it.look != null && it.look != look }.forEach { add(tile(it)) }
    }
    val start = remember { scenes.indexOfFirst { it is Scene.Tile && it.chosen }.coerceAtLeast(0) }
    val firstHeading = scenes.indexOfFirst { it !is Scene.Tile }.let { if (it < 0) scenes.size else it }
    val grid = rememberLazyGridState(
        // From the top, unless it's past the weather.
        initialFirstVisibleItemIndex = scenes.indexOf(Scene.Weather).let { if (start < it) 0 else it + 1 }
    )
    var placing by remember { mutableStateOf(false) }
    var placed by remember { mutableStateOf(false) }
    val back = remember { FocusRequester() }
    LaunchedEffect(placing) { if (!placing && placed) back.requestWhenReady(attempts = 12) }
    if (placing) {
        PlacePane(app, colors) {
            placed = true
            placing = false
        }
        return
    }
    val top = rememberTvTop { grid.animateScrollToItem(0) }
    androidx.compose.runtime.CompositionLocalProvider(androidx.compose.foundation.gestures.LocalBringIntoViewSpec provides top.spec) {
    LazyVerticalGrid(
        state = grid,
        columns = GridCells.Fixed(SCENES_ACROSS),
        contentPadding = PaddingValues(start = PaneRoom, end = TvSpacing.overscanH, top = TvSpacing.overscanV, bottom = TvSpacing.overscanV + 12.dp),
        horizontalArrangement = Arrangement.spacedBy(2.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp),
        modifier = Modifier.fillMaxSize()
    ) {
        item(span = { GridItemSpan(maxLineSpan) }) { PaneTitle(tr("Background"), colors, listed = true) }
        itemsIndexed(
            scenes,
            span = { _, it -> if (it is Scene.Tile) GridItemSpan(1) else GridItemSpan(maxLineSpan) },
            contentType = { _, it -> it::class }
        ) { i, it ->
            when (it) {
                is Scene.Heading -> PaneHeading(it.text, colors)
                is Scene.Tile -> SceneTile(
                    it, colors,
                    (if (i < minOf(SCENES_ACROSS, firstHeading)) top.first(i) else Modifier).then(if (i == start) Modifier.focusRequester(door) else Modifier)
                )
                Scene.Weather -> Column(Modifier.padding(top = 12.dp), verticalArrangement = Arrangement.spacedBy(tvRowGap())) {
                    TvChoiceRow(
                        Icons.Outlined.Wallpaper, Badge.Teal, tr("Style"), listOf(tr("Material"), tr("Realistic")), if (real) 1 else 0,
                        colors, Place.TOP
                    ) { settings.setWeatherReal(it == 1) }
                    TvSwitchRow(
                        Icons.Outlined.Palette, Badge.Purple, tr("Weather Coloring"), coloring, colors, Place.MIDDLE,
                        onChange = settings::setWeatherColoring
                    )
                    TvSettingRow(
                        Icons.Outlined.LocationOn, Badge.Blue, tr("Location"), colors, Place.MIDDLE, Modifier.focusRequester(back),
                        onClick = { placing = true }
                    ) {
                        // With no sky to show yet, why not is said here.
                        RowValue(
                            if (trouble && outside == null) tr("No connection")
                            else place?.let { it.name.ifBlank { tr("Automatic") } } ?: tr("Not set"),
                            colors
                        )
                    }
                    TvSwitchRow(
                        Icons.Outlined.Animation, Badge.Indigo, tr("Motion"), motion, colors, Place.FOOT,
                        onChange = settings::setBackgroundMotion
                    )
                    PaneNote(tr("Weather data by Open-Meteo.com"), colors)
                }
            }
        }
    }
    }
}

/**
 * Where the weather is looked up. A TV can't tell where it is, so by itself
 * it goes by its internet address, and a town can be typed instead.
 */
@Composable
private fun PlacePane(app: GlassCastApp, colors: ArtworkColors, onDone: () -> Unit) {
    val place by app.weather.place.collectAsStateWithLifecycle()
    val scope = rememberCoroutineScope()
    var typed by remember { mutableStateOf("") }
    var towns by remember { mutableStateOf<List<WeatherPlace>>(emptyList()) }
    var problem by remember { mutableStateOf<String?>(null) }
    var looking by remember { mutableStateOf(false) }
    val first = remember { FocusRequester() }
    LaunchedEffect(Unit) { first.requestWhenReady(attempts = 12) }
    BackHandler { onDone() }
    // As it's typed, once it's been left alone for a moment.
    LaunchedEffect(typed) {
        problem = null
        if (typed.trim().length < 2) {
            towns = emptyList()
            return@LaunchedEffect
        }
        delay(500)
        runCatching { app.weather.find(typed) }
            .onSuccess {
                towns = it
                problem = if (it.isEmpty()) tr("No matches") else null
            }
            .onFailure { if (it !is kotlinx.coroutines.CancellationException) problem = tr("No connection") }
    }
    Pane(tr("Location"), colors) {
        Column(verticalArrangement = Arrangement.spacedBy(tvRowGap())) {
            TvSettingRow(
                Icons.Outlined.Public, Badge.Indigo, tr("Automatic"), colors, Place.ONLY, Modifier.focusRequester(first),
                onClick = {
                    if (!looking) {
                        looking = true
                        problem = null
                        scope.launch {
                            val at = runCatching { app.weather.around() }.getOrNull()
                            looking = false
                            if (at == null) problem = tr("No connection") else {
                                app.weather.use(at)
                                onDone()
                            }
                        }
                    }
                }
            ) {
                if (looking) Spinner(20.dp, colors.content)
                else place?.takeIf { it.byAddress }?.let {
                    if (it.name.isNotBlank()) RowValue(it.name, colors)
                    Icon(Icons.Filled.Check, contentDescription = null, tint = colors.chromeButton, modifier = Modifier.padding(start = 10.dp).size(22.dp))
                }
            }
        }
        PaneNote(tr("Automatic goes by your internet address and can be a town off. Only the rough area is ever sent, to about 10 km."), colors)
        Spacer(Modifier.height(22.dp))
        TvTextField(typed, { typed = it }, tr("City"), colors.chromeButton, Modifier.fillMaxWidth())
        problem?.let { PaneNote(it, colors, wrong = true) }
        if (towns.isNotEmpty()) Spacer(Modifier.height(12.dp))
        Column(verticalArrangement = Arrangement.spacedBy(tvRowGap())) {
            towns.forEachIndexed { i, town ->
                TvSettingRow(
                    null, Color.Transparent, listOf(town.name, town.region).filter { it.isNotBlank() }.joinToString(", "), colors, placeOf(i, towns.size),
                    onClick = {
                        app.weather.use(town)
                        onDone()
                    }
                )
            }
        }
    }
}

@Composable
private fun SceneTile(scene: Scene.Tile, colors: ArtworkColors, modifier: Modifier) = PickTile(
    label = {
        Text(
            text = scene.label,
            style = MaterialTheme.typography.labelMedium,
            color = if (scene.chosen) colors.content else colors.contentVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    },
    chosen = scene.chosen,
    colors = colors,
    corner = 15.dp,
    modifier = modifier,
    onClick = scene.pick
) {
    if (scene.wish == null) Box(Modifier.fillMaxSize().background(colors.content.copy(alpha = 0.06f)), contentAlignment = Alignment.Center) {
        Icon(Icons.Outlined.Block, contentDescription = null, tint = colors.content.copy(alpha = 0.40f), modifier = Modifier.size(24.dp))
    } else {
        val px = with(LocalDensity.current) { IntSize(112.dp.roundToPx(), 63.dp.roundToPx()) }
        val art = rememberTvScene(scene.wish, px)
        val shown = remember { Animatable(if (art != null) 1f else 0f) }
        LaunchedEffect(art != null) { if (art != null) shown.animateTo(1f, tween(200)) }
        if (art != null) Canvas(Modifier.fillMaxSize().graphicsLayer { alpha = shown.value }) {
            drawImage(art, dstSize = IntSize(size.width.toInt() + 1, size.height.toInt() + 1), filterQuality = FilterQuality.Medium)
        }
        if (scene.live) Box(
            Modifier.padding(6.dp).size(22.dp).clip(CircleShape).background(Color.Black.copy(alpha = 0.42f)),
            contentAlignment = Alignment.Center
        ) { Icon(Icons.Outlined.LocationOn, contentDescription = null, tint = Color.White, modifier = Modifier.size(14.dp)) }
    }
}

@Composable
private fun PlaybackPane(settings: Settings, colors: ArtworkColors, door: FocusRequester) {
    val skipSeconds by settings.skipSeconds.collectAsStateWithLifecycle()
    val skipSilence by settings.skipSilence.collectAsStateWithLifecycle()
    val voiceBoost by settings.voiceBoost.collectAsStateWithLifecycle()
    val skipAds by settings.skipAds.collectAsStateWithLifecycle()
    val skipIntros by settings.skipIntros.collectAsStateWithLifecycle()
    Pane(tr("Playback"), colors) {
        Column(verticalArrangement = Arrangement.spacedBy(tvRowGap())) {
            TvChoiceRow(
                skipForwardIcon(skipSeconds), Badge.Orange, tr("Skip Buttons"), listOf(tr("{0} seconds", 15), tr("{0} seconds", 30)), if (skipSeconds == 15) 0 else 1,
                colors, Place.TOP, door
            ) { settings.setSkipSeconds(if (it == 0) 15 else 30) }
            TvSwitchRow(Icons.Outlined.FastForward, Badge.Pink, tr("Skip Ads"), skipAds, colors, Place.MIDDLE, onChange = settings::setSkipAds)
            TvSwitchRow(Icons.Outlined.MusicOff, Badge.Purple, tr("Skip Intros & Outros"), skipIntros, colors, Place.FOOT, onChange = settings::setSkipIntros)
        }
        PaneHeading(tr("Sound"), colors)
        Column(verticalArrangement = Arrangement.spacedBy(tvRowGap())) {
            TvSwitchRow(Icons.AutoMirrored.Outlined.VolumeOff, Badge.Teal, tr("Skip Silence"), skipSilence, colors, Place.TOP, onChange = settings::setSkipSilence)
            TvSwitchRow(Icons.AutoMirrored.Outlined.VolumeUp, Badge.Blue, tr("Boost Voices"), voiceBoost, colors, Place.FOOT, onChange = settings::setVoiceBoost)
        }
    }
}

@Composable
private fun LibraryPane(settings: Settings, colors: ArtworkColors, door: FocusRequester) {
    val showSort by settings.showSort.collectAsStateWithLifecycle()
    val unplayedCounts by settings.unplayedCounts.collectAsStateWithLifecycle()
    val country by settings.storeRegion.collectAsStateWithLifecycle()
    var choosing by remember { mutableStateOf(false) }
    val back = remember { FocusRequester() }
    var chose by remember { mutableStateOf(false) }
    LaunchedEffect(choosing) { if (!choosing && chose) back.requestWhenReady(attempts = 12) }
    if (choosing) {
        CountryPane(country, colors) { picked, done ->
            if (done) settings.setStoreRegion(picked)
            choosing = false
        }
        return
    }
    Pane(tr("Library"), colors) {
        Column(verticalArrangement = Arrangement.spacedBy(tvRowGap())) {
            TvSwitchRow(
                Icons.Outlined.Numbers, Badge.Red, tr("Unplayed Counts"), unplayedCounts, colors, Place.TOP,
                Modifier.focusRequester(door), settings::setUnplayedCounts
            )
            TvSettingRow(
                Icons.Outlined.Public, Badge.Blue, tr("Podcasts From"), colors, Place.FOOT, Modifier.focusRequester(back),
                onClick = {
                    chose = true
                    choosing = true
                }
            ) {
                RowValue((if (country == null) tr("Automatic") + " · " else "") + StoreRegion.name(country ?: StoreRegion.automatic), colors)
                RowChevron(colors)
            }
        }
        PaneHeading(tr("Show Order"), colors)
        val orders = listOf(
            ShowSort.RECENTLY_UPDATED to tr("Recently updated"),
            ShowSort.RECENTLY_PLAYED to tr("Recently played"),
            ShowSort.A_TO_Z to tr("A to Z")
        )
        Column(verticalArrangement = Arrangement.spacedBy(tvRowGap())) {
            orders.forEachIndexed { i, (order, label) ->
                TvRadioRow(label, showSort == order, colors, placeOf(i, orders.size)) { settings.setShowSort(order) }
            }
        }
    }
}

/** Whose charts Discover and Search go by: where the TV is, or a country picked here. Back leaves it as it was. */
@Composable
private fun CountryPane(country: String?, colors: ArtworkColors, onDone: (String?, Boolean) -> Unit) {
    val choices = remember { listOf<String?>(null) + StoreRegion.choices() }
    val start = remember { choices.indexOf(country).coerceAtLeast(0) }
    val first = remember { FocusRequester() }
    LaunchedEffect(Unit) { first.requestWhenReady(attempts = 12) }
    BackHandler { onDone(country, false) }
    val grid = rememberLazyGridState(initialFirstVisibleItemIndex = if (start < 9) 0 else start - 4)
    val top = rememberTvTop { grid.animateScrollToItem(0) }
    androidx.compose.runtime.CompositionLocalProvider(androidx.compose.foundation.gestures.LocalBringIntoViewSpec provides top.spec) {
    LazyVerticalGrid(
        state = grid,
        columns = GridCells.Fixed(2),
        contentPadding = PaddingValues(start = PaneRoom, end = TvSpacing.overscanH, top = TvSpacing.overscanV, bottom = TvSpacing.overscanV + 12.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
        modifier = Modifier.fillMaxSize()
    ) {
        item(span = { GridItemSpan(maxLineSpan) }) { PaneTitle(tr("Podcasts From"), colors, listed = true) }
        itemsIndexed(choices, key = { _, it -> it ?: "auto" }) { i, code ->
            val real = code ?: StoreRegion.automatic
            Row(
                Modifier
                    .then(if (i < 2) top.first(i) else Modifier)
                    .then(if (i == start) Modifier.focusRequester(first) else Modifier)
                    .semantics { role = Role.RadioButton; selected = code == country }
                    .tvFocusableRow(accent = colors.chromeButton, shape = RoundedCornerShape(20.dp), rest = tvPlainCard(colors), onClick = { onDone(code, true) })
                    .fillMaxWidth()
                    .heightIn(min = 54.dp)
                    .padding(horizontal = 16.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(StoreRegion.flag(real), style = MaterialTheme.typography.titleMedium)
                Spacer(Modifier.width(12.dp))
                Text(
                    text = if (code == null) tr("Automatic") else StoreRegion.name(code),
                    style = MaterialTheme.typography.titleSmall,
                    color = colors.content,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                if (code == country) Icon(Icons.Filled.Check, contentDescription = null, tint = colors.chromeButton, modifier = Modifier.size(22.dp))
            }
        }
    }
    }
}

/** A key can't be pasted here: it comes from the Google account. This says whether it has, and asks the account again. */
@Composable
private fun TranscriptsPane(colors: ArtworkColors, door: FocusRequester) {
    val app = LocalContext.current.applicationContext as GlassCastApp
    val service by app.settings.transcriptService.collectAsStateWithLifecycle()
    val keys by app.secrets.names.collectAsStateWithLifecycle()
    val account by app.account.state.collectAsStateWithLifecycle()
    val chosen = service
    val ready = chosen != null && SecretStore.keyFor(chosen) in keys
    Pane(tr("Transcripts"), colors) {
        TvSettingRow(
            Icons.Outlined.Subtitles, Badge.Teal, if (ready && chosen != null) chosen.label else tr("Not set"), colors, Place.ONLY, Modifier.focusRequester(door),
            onClick = { if (account.signedIn && !account.syncing) app.account.syncNow() }
        ) {
            if (account.syncing) Spinner(20.dp, colors.content)
            else if (ready) Icon(Icons.Filled.Check, contentDescription = null, tint = colors.chromeButton, modifier = Modifier.size(24.dp))
            else if (account.signedIn) RowValue(tr("Check Again"), colors)
        }
        PaneNote(
            when {
                ready -> tr("The key from your Google account.")
                !account.signedIn -> tr("Sign in with Google to use the key from your phone.")
                else -> tr("Add a transcription key in GlassCast on your phone.")
            },
            colors
        )
    }
}

@Composable
private fun SyncPane(colors: ArtworkColors, door: FocusRequester, signingIn: Boolean, onSignIn: () -> Unit) {
    val context = LocalContext.current
    val app = context.applicationContext as GlassCastApp
    val google = GOOGLE_SIGN_IN && app.account.tv.configured
    Pane(tr("Sync"), colors) {
        if (google) {
            GoogleRows(app, colors, door, signingIn, onSignIn)
            PaneHeading(tr("gPodder Sync"), colors)
        }
        GPodderRows(app.gpodder, colors, if (google) null else door)
    }
}

/** The Google account, the phone's: signed in with a code on the screen (TvAccount.kt). */
@Composable
private fun GoogleRows(app: GlassCastApp, colors: ArtworkColors, door: FocusRequester, signingIn: Boolean, onSignIn: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val state by app.account.state.collectAsStateWithLifecycle()
    // Back here when the code closes, on whichever row is first now.
    var opened by remember { mutableStateOf(false) }
    LaunchedEffect(signingIn) {
        if (signingIn) opened = true
        else if (opened) {
            opened = false
            door.requestWhenReady(attempts = 12)
        }
    }
    val signedIn = state.signedIn
    Column(verticalArrangement = Arrangement.spacedBy(tvRowGap())) {
        if (!signedIn || state.needsSignIn) TvSettingRow(
            Icons.Outlined.Person, Badge.Blue, tr("Sign in with Google"), colors, if (signedIn) Place.TOP else Place.ONLY, Modifier.focusRequester(door), onClick = onSignIn
        ) { RowChevron(colors) }
        else TvSettingRow(
            Icons.Outlined.Sync, Badge.Indigo, tr("Sync now"), colors, Place.TOP, Modifier.focusRequester(door),
            onClick = { if (!state.syncing) app.account.syncNow() }
        ) {
            if (state.syncing) Spinner(20.dp, colors.content)
            else if (state.lastSyncAt > 0) RowValue(tr("Synced {0}", formatBackupTime(context, state.lastSyncAt)), colors)
        }
        if (signedIn) TvSettingRow(
            Icons.AutoMirrored.Outlined.Logout, Badge.Gray, tr("Sign out"), colors, Place.FOOT,
            onClick = { scope.launch { app.account.signOut(context) } }
        ) { RowValue(state.email.ifBlank { state.name }, colors) }
    }
    if (signedIn && (state.needsSignIn || state.error != null)) PaneNote(
        if (state.needsSignIn) tr("Sign in again to keep syncing") else state.error.orEmpty(), colors, wrong = true
    )
}

/**
 * gPodder, the same account as the phone's, so both share one library and one
 * set of positions. A field is typed in once it's pressed; the phone's own
 * remote app has a keyboard for it.
 */
@Composable
private fun GPodderRows(sync: GPodderSync, colors: ArtworkColors, door: FocusRequester?) {
    val status by sync.status.collectAsStateWithLifecycle()
    val scope = rememberCoroutineScope()
    val first = if (door != null) Modifier.focusRequester(door) else Modifier
    if (status.connected) {
        Column(verticalArrangement = Arrangement.spacedBy(tvRowGap())) {
            TvSettingRow(
                Icons.Outlined.Sync, Badge.Indigo, tr("Sync now"), colors, Place.TOP, first,
                onClick = { if (!status.syncing) scope.launch { sync.sync() } }
            ) {
                if (status.syncing) Spinner(20.dp, colors.content)
                else if (status.lastSync > 0) RowValue(tr("Synced {0}", agoText(status.lastSync)), colors)
            }
            TvSettingRow(
                Icons.AutoMirrored.Outlined.Logout, Badge.Gray, tr("Sign out"), colors, Place.FOOT, onClick = { sync.disconnect() }
            ) { RowValue(status.username + " · " + status.server.removePrefix("https://").removePrefix("http://"), colors) }
        }
        status.error?.let { PaneNote(it, colors, wrong = true) }
        return
    }
    var kind by remember { mutableStateOf(GPodderSync.Kind.GPODDER) }
    var server by remember { mutableStateOf("") }
    var user by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    val accent = colors.chromeButton
    val own = kind == GPodderSync.Kind.GPODDER
    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
        TvChoiceRow(
            Icons.Outlined.Public, Badge.Blue, tr("Server"), listOf("gPodder", "Nextcloud"), if (own) 0 else 1, colors, Place.ONLY, door
        ) { kind = if (it == 0) GPodderSync.Kind.GPODDER else GPodderSync.Kind.NEXTCLOUD }
        TvTextField(server, { server = it }, if (own) tr("Server (gpodder.net)") else tr("Server"), accent, Modifier.fillMaxWidth(), keyboard = KeyboardType.Uri)
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            TvTextField(user, { user = it }, tr("Username"), accent, Modifier.weight(1f))
            TvTextField(
                password, { password = it }, if (own) tr("Password") else tr("App password"), accent, Modifier.weight(1f),
                secret = true, keyboard = KeyboardType.Password
            )
        }
        TvSettingRow(
            Icons.Outlined.Sync, Badge.Indigo, if (busy) tr("Connecting…") else tr("Connect"), colors, Place.ONLY,
            onClick = {
                if (busy) return@TvSettingRow
                busy = true
                error = null
                scope.launch {
                    error = sync.connect(kind, server, user, password)
                    busy = false
                }
            }
        ) { if (busy) Spinner(20.dp, colors.content) else RowChevron(colors) }
    }
    error?.let { PaneNote(it, colors, wrong = true) }
}

/** The version, and the way to the next one: checking, downloading and installing it are all the one row. */
@Composable
private fun AboutPane(colors: ArtworkColors, door: FocusRequester) {
    val updater = (LocalContext.current.applicationContext as GlassCastApp).updates
    val update by updater.state.collectAsStateWithLifecycle()
    // The page whose code is up, and the last one that was, while it goes.
    var code by remember { mutableStateOf<String?>(null) }
    var last by remember { mutableStateOf(BUY_ME_A_COFFEE) }
    fun show(url: String) {
        last = url
        code = url.takeIf { it != code }
    }
    val u = update
    val busy = u is UpdateState.Downloading || u is UpdateState.Checking
    Pane(tr("About"), colors) {
        Row(Modifier.padding(start = 6.dp, bottom = 22.dp), verticalAlignment = Alignment.CenterVertically) {
            AppIconImage(AppIcon.ORIGINAL, 66.dp, AppIconShape)
            Spacer(Modifier.width(18.dp))
            Column {
                Text("GlassCast", style = MaterialTheme.typography.titleLarge, color = colors.content)
                Spacer(Modifier.height(2.dp))
                Text(updater.currentVersion, style = MaterialTheme.typography.bodyMedium, color = colors.contentVariant)
            }
        }
        Column(verticalArrangement = Arrangement.spacedBy(tvRowGap())) {
            TvSettingRow(
                icon = Icons.Outlined.SystemUpdate,
                badge = Badge.Green,
                label = when (u) {
                    is UpdateState.Available -> tr("Install {0}", u.release.version)
                    is UpdateState.Downloading -> tr("Downloading {0}%", (u.progress * 100).toInt())
                    is UpdateState.ReadyToInstall -> tr("Install")
                    is UpdateState.NeedsPermission -> tr("Allow installs")
                    is UpdateState.Checking -> tr("Checking…")
                    else -> tr("Check for Updates")
                },
                colors = colors,
                place = Place.TOP,
                modifier = Modifier.focusRequester(door),
                onClick = {
                    when (u) {
                        is UpdateState.Available -> updater.download(u.release)
                        is UpdateState.ReadyToInstall -> updater.install(u.release, u.file)
                        is UpdateState.NeedsPermission -> updater.openInstallPermission()
                        else -> if (!busy) updater.check(manual = true)
                    }
                }
            ) {
                if (busy) Spinner(20.dp, colors.content)
                else if (u is UpdateState.UpToDate) Icon(Icons.Filled.Check, contentDescription = null, tint = colors.chromeButton, modifier = Modifier.size(24.dp))
            }
            // The phone opens these pages. Here it's a code for a phone to open them by.
            TvSettingRow(Icons.Outlined.Public, Badge.Blue, tr("Website"), colors, Place.MIDDLE, onClick = { show(THE_GLASS_MAKER) })
            TvSettingRow(Icons.Outlined.ChatBubbleOutline, Badge.Teal, tr("Contact on X"), colors, Place.MIDDLE, onClick = { show(CONTACT) })
            TvSettingRow(Icons.Outlined.LocalCafe, Badge.Yellow, tr("Buy Me a Coffee"), colors, Place.FOOT, glyph = ChromeInk, onClick = { show(BUY_ME_A_COFFEE) })
        }
        val note = when (u) {
            is UpdateState.UpToDate -> tr("GlassCast {0} — up to date.", updater.currentVersion)
            is UpdateState.Available -> tr("GlassCast {0} is out. You have {1}.", u.release.version, updater.currentVersion)
            is UpdateState.NeedsPermission -> tr("Allow installs, then press Install.")
            is UpdateState.ReadyToInstall -> tr("Confirm in the installer.")
            is UpdateState.Failed -> u.message
            else -> null
        }
        if (note != null) PaneNote(note, colors, wrong = u is UpdateState.Failed)
        AnimatedVisibility(
            visible = code != null,
            enter = fadeIn(tween(200)) + expandVertically(tween(240)),
            exit = fadeOut(tween(120)) + shrinkVertically(tween(200))
        ) {
            Row(Modifier.padding(start = 6.dp, top = 20.dp), verticalAlignment = Alignment.CenterVertically) {
                QrPicture(last, Modifier.size(128.dp).clip(RoundedCornerShape(16.dp)).background(Color.White).padding(12.dp))
                Spacer(Modifier.width(20.dp))
                Text(last.substringAfter("://"), style = MaterialTheme.typography.bodyMedium, color = colors.contentVariant)
            }
        }
    }
}
