package com.glasscast.app.ui

import android.Manifest
import android.util.LruCache
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.outlined.Animation
import androidx.compose.material.icons.outlined.Block
import androidx.compose.material.icons.outlined.LocationOn
import androidx.compose.material.icons.outlined.Palette
import androidx.compose.material.icons.outlined.Wallpaper
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.glasscast.app.GlassCastApp
import com.glasscast.app.data.Background
import com.glasscast.app.data.Look
import com.glasscast.app.data.Settings
import com.glasscast.app.data.Sky
import com.glasscast.app.data.WeatherPlace
import com.glasscast.app.ui.scenery.Wish
import com.glasscast.app.ui.scenery.preview
import com.glasscast.app.ui.theme.LocalIsDark
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/*
 * Settings > Appearance > Background (2.7): what's behind the pages. The look's
 * own set first, then the weather with what it can do, then the other looks'
 * sets, each shown as it is.
 */

internal fun nameOf(background: Background): String = when (background) {
    Background.NONE -> tr("None")
    Background.WEATHER -> tr("Weather")
    Background.LEMON_GROVE -> tr("Lemon Grove")
    Background.PEACHES -> tr("Peaches")
    Background.STRAWBERRIES -> tr("Strawberries")
    Background.GREEN_APPLES -> tr("Green Apples")
    Background.WILDFLOWERS -> tr("Wildflowers")
    Background.ON_AIR -> tr("On Air")
    Background.TUMBLED -> tr("Tumbled")
    Background.LOW_TIDE -> tr("Low Tide")
    Background.KELP_GARDEN -> tr("Kelp Garden")
    Background.COOKIES -> tr("Cookies")
    Background.DEWDROPS -> tr("Dewdrops")
    Background.GLASS_PETALS -> tr("Glass Petals")
}

internal fun nameOf(sky: Sky): String = when (sky) {
    Sky.CLEAR -> tr("Clear Sky")
    Sky.SUNRISE -> tr("Sunrise")
    Sky.SUNSET -> tr("Sunset")
    Sky.CLOUDY -> tr("Cloudy")
    Sky.RAIN -> tr("Rain")
    Sky.STORM -> tr("Storm")
    Sky.SNOW, Sky.SNOWY_NIGHT -> tr("Snow")
    Sky.NIGHT -> tr("Night Sky")
}

@Composable
internal fun ColumnScope.BackgroundPage(settings: Settings, look: Look) {
    val app = LocalContext.current.applicationContext as GlassCastApp
    val haptics = rememberHaptics()
    val background by settings.background.collectAsStateWithLifecycle()
    val held by settings.weatherSky.collectAsStateWithLifecycle()
    val live by app.weather.sky.collectAsStateWithLifecycle()
    val place by app.weather.place.collectAsStateWithLifecycle()
    val trouble by app.weather.trouble.collectAsStateWithLifecycle()
    val real by settings.weatherReal.collectAsStateWithLifecycle()
    val coloring by settings.weatherColoring.collectAsStateWithLifecycle()
    val motion by settings.backgroundMotion.collectAsStateWithLifecycle()
    val dark = LocalIsDark.current
    val weather = background == Background.WEATHER
    var placing by remember { mutableStateOf(false) }

    fun pick(next: Background, sky: Sky? = null) {
        haptics.play(Haptic.Select)
        if (next == Background.WEATHER) settings.setWeatherSky(sky)
        settings.setBackground(next)
        if (next == Background.WEATHER && sky == null) app.weather.look()
    }

    SettingsGroup(null) {
        TileShelf(
            listOf(Background.NONE) + Background.entries.filter { it.look == look },
            chosen = { it == background }
        ) { it, on ->
            SceneTile(nameOf(it), if (it == Background.NONE) null else Wish(it, null, real = false, dark = dark), on) { pick(it) }
        }
    }

    SettingsGroup(tr("Weather")) {
        TileShelf(
            listOf<Sky?>(null) + Sky.entries.filter { it != Sky.SNOWY_NIGHT },
            chosen = { weather && held == it }
        ) { it, on ->
            // The first is whatever it's doing outside.
            SceneTile(
                if (it == null) tr("Live") else nameOf(it),
                Wish(Background.WEATHER, it ?: live ?: Sky.SUNSET, real, dark = (it ?: live ?: Sky.SUNSET).dark), on,
                mark = it == null
            ) {
                if (it == null && place == null) placing = true else pick(Background.WEATHER, it)
            }
        }
        GroupDivider()
        GroupRow(
            icon = Icons.Outlined.Wallpaper,
            color = Badge.Teal,
            label = tr("Style"),
            trailing = {
                Segmented(
                    options = listOf(SegmentOption(tr("Material")), SegmentOption(tr("Realistic"))),
                    selected = if (real) 1 else 0,
                    onSelect = { settings.setWeatherReal(it == 1) }
                )
            }
        )
        GroupDivider()
        // The app's own color, from the sky.
        GroupSwitch(
            icon = Icons.Outlined.Palette,
            color = Badge.Purple,
            label = tr("Weather Coloring"),
            checked = coloring,
            onChange = settings::setWeatherColoring
        )
        GroupDivider()
        GroupRow(
            icon = Icons.Outlined.LocationOn,
            color = Badge.Blue,
            label = tr("Location"),
            onClick = { placing = true },
            trailing = {
                // With no sky to show yet, why not is said here.
                val cut = trouble && live == null && place != null
                Text(
                    text = if (cut) tr("No connection") else place?.let { it.name.ifBlank { tr("Current Location") } } ?: tr("Not set"),
                    style = MaterialTheme.typography.bodyMedium,
                    color = if (cut) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(Modifier.width(4.dp))
                Chevron()
            }
        )
    }
    Text(
        text = tr("Weather data by Open-Meteo.com"),
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(start = 14.dp, top = 12.dp)
    )

    SettingsGroup(tr("More Backgrounds")) {
        TileShelf(
            Background.entries.filter { it.look != null && it.look != look },
            chosen = { it == background }
        ) { it, on ->
            SceneTile(nameOf(it), Wish(it, null, real = false, dark = dark), on) { pick(it) }
        }
    }

    SettingsGroup(null) {
        // It slides as the tabs change, and what falls, falls.
        GroupSwitch(
            icon = Icons.Outlined.Animation,
            color = Badge.Indigo,
            label = tr("Motion"),
            checked = motion,
            onChange = settings::setBackgroundMotion
        )
    }

    if (placing) PlacePanel(
        app = app,
        onDismiss = { placing = false },
        onFound = {
            app.weather.use(it)
            // Asked from the live tile, or with another picture up: it was for this.
            if (!weather || held != null) pick(Background.WEATHER)
        }
    )
}

/** A row of tiles that pages sideways, starting at the one that's chosen. */
@Composable
private fun <T> TileShelf(all: List<T>, chosen: (T) -> Boolean, tile: @Composable (T, Boolean) -> Unit) {
    val list = rememberLazyListState(initialFirstVisibleItemIndex = (all.indexOfFirst(chosen) - 1).coerceAtLeast(0))
    LazyRow(
        state = list,
        contentPadding = PaddingValues(horizontal = 12.dp),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        modifier = Modifier.followTheme().fillMaxWidth().padding(top = 12.dp, bottom = 10.dp)
    ) {
        items(all.size) { i -> tile(all[i], chosen(all[i])) }
    }
}

/** Little pictures already made, so that coming back to the page has them there. */
private val made = LruCache<String, ImageBitmap>(48)

/** [wish] as a little picture of [px] pixels, on [bare] where it's drawn on the page's own ground. Null until it's painted, and for nothing. */
@Composable
internal fun rememberScene(wish: Wish?, px: IntSize, bare: Color): ImageBitmap? {
    val context = LocalContext.current
    val key = "$wish/$bare/$px"
    val art by produceState(made.get(key), key) {
        if (wish == null) {
            value = null
            return@produceState
        }
        value = made.get(key) ?: withContext(Dispatchers.Default) { preview(context, wish, px.width, px.height, bare)?.asImageBitmap() }?.also { made.put(key, it) }
    }
    return art
}

@Composable
private fun SceneTile(
    label: String,
    /** Null for nothing at all. */
    wish: Wish?,
    selected: Boolean,
    /** It follows the weather where you are. */
    mark: Boolean = false,
    onClick: () -> Unit
) {
    val accent = MaterialTheme.colorScheme.primary
    val ink = MaterialTheme.colorScheme.onSurface
    val bare = MaterialTheme.colorScheme.background
    val px = with(LocalDensity.current) { IntSize(84.dp.roundToPx(), 122.dp.roundToPx()) }
    val art = rememberScene(wish, px, bare)
    Column(
        Modifier
            .width(98.dp)
            .clip(RoundedCornerShape(20.dp))
            .clickable(onClick = onClick)
            .semantics {
                role = Role.RadioButton
                this.selected = selected
            }
            .padding(3.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Box {
            Box(
                Modifier
                    .fillMaxWidth()
                    .aspectRatio(0.70f)
                    .border(if (selected) 2.5.dp else 1.dp, if (selected) accent else ink.copy(alpha = 0.12f), RoundedCornerShape(18.dp))
                    .padding(4.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(bare),
                contentAlignment = Alignment.Center
            ) {
                if (wish == null) Icon(Icons.Outlined.Block, contentDescription = null, tint = ink.copy(alpha = 0.32f), modifier = Modifier.size(26.dp))
                art?.let { b ->
                    Canvas(Modifier.matchParentSize()) { drawImage(b, dstSize = IntSize(size.width.toInt() + 1, size.height.toInt() + 1), filterQuality = FilterQuality.Medium) }
                }
                if (mark) Box(
                    Modifier.align(Alignment.BottomStart).padding(6.dp).size(24.dp).clip(CircleShape).background(Color.Black.copy(alpha = 0.42f)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(Icons.Outlined.LocationOn, contentDescription = null, tint = Color.White, modifier = Modifier.size(15.dp))
                }
            }
            if (selected) Box(
                Modifier.align(Alignment.TopEnd).padding(7.dp).size(19.dp).clip(CircleShape).background(accent),
                contentAlignment = Alignment.Center
            ) {
                Icon(Icons.Filled.Check, contentDescription = null, tint = MaterialTheme.colorScheme.onPrimary, modifier = Modifier.size(13.dp))
            }
        }
        Spacer(Modifier.height(7.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.labelLarge,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
            color = if (selected) accent else ink,
            textAlign = TextAlign.Center,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

/** Where the weather is looked up: here, or a town by name. */
@Composable
private fun PlacePanel(app: GlassCastApp, onDismiss: () -> Unit, onFound: (WeatherPlace) -> Unit) {
    val scope = rememberCoroutineScope()
    var typed by remember { mutableStateOf("") }
    var towns by remember { mutableStateOf<List<WeatherPlace>>(emptyList()) }
    var problem by remember { mutableStateOf<String?>(null) }
    var looking by remember { mutableStateOf(false) }
    var asking by remember { mutableStateOf(false) }

    SheetPanel(onDismiss = onDismiss, title = tr("Location"), subtitle = tr("Weather"), typing = true) { c, close ->
        fun here() {
            looking = true
            problem = null
            scope.launch {
                val at = runCatching { app.weather.locate() }.getOrNull()
                looking = false
                if (at == null) problem = tr("Couldn't find your location. Type a city instead.") else {
                    onFound(at)
                    close()
                }
            }
        }
        val ask = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
            if (granted) here() else problem = tr("Couldn't find your location. Type a city instead.")
        }
        fun find() {
            if (typed.trim().length < 2) return
            asking = true
            problem = null
            scope.launch {
                runCatching { app.weather.find(typed) }
                    .onSuccess {
                        towns = it
                        problem = if (it.isEmpty()) tr("No matches") else null
                    }
                    .onFailure { problem = tr("No connection") }
                asking = false
            }
        }
        // As it's typed, once it's been left alone for a moment.
        LaunchedEffect(typed) {
            if (typed.trim().length < 2) {
                towns = emptyList()
                return@LaunchedEffect
            }
            kotlinx.coroutines.delay(450)
            find()
        }
        PanelField(
            value = typed,
            onChange = { typed = it },
            hint = tr("City"),
            c = c,
            keyboard = KeyboardOptions(capitalization = KeyboardCapitalization.Words, imeAction = ImeAction.Search),
            actions = KeyboardActions(onSearch = { find() })
        )
        PanelError(problem)
        if (towns.isNotEmpty()) Spacer(Modifier.height(8.dp))
        towns.forEach { town ->
            Row(
                Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(18.dp))
                    .clickable {
                        onFound(town)
                        close()
                    }
                    .padding(horizontal = 18.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(Modifier.weight(1f)) {
                    Text(town.name, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold, color = c.ink, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    if (town.region.isNotBlank()) Text(town.region, style = MaterialTheme.typography.bodySmall, color = c.muted, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                if (asking) Spinner(16.dp, c.muted)
            }
        }
        // Or not typed at all. Out of the way once there are towns to pick from.
        if (towns.isEmpty()) {
            Spacer(Modifier.height(10.dp))
            PanelButton(tr("Use My Location"), c, fill = c.accent, icon = Icons.Outlined.LocationOn, busy = looking) {
                if (app.weather.mayLocate) here() else ask.launch(Manifest.permission.ACCESS_COARSE_LOCATION)
            }
        }
        Spacer(Modifier.height(12.dp))
        PanelNote(tr("Only the rough area is sent, to about 10 km."), c)
    }
}
