package com.glasscast.app.ui

import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.glasscast.app.GlassCastApp
import com.glasscast.app.data.Look
import com.glasscast.app.ui.liquid.LiquidBackdrop
import com.glasscast.app.ui.liquid.LiquidChrome
import com.glasscast.app.ui.liquid.LiquidMini
import com.glasscast.app.ui.liquid.LocalLiquid
import com.glasscast.app.ui.liquid.LocalLiquidBackdrop
import com.glasscast.app.ui.liquid.liquidBackdrop
import com.glasscast.app.ui.liquid.liquidTokens
import com.glasscast.app.ui.seaglass.coverPool
import com.glasscast.app.ui.seaglass.seaGlass
import kotlinx.coroutines.delay

/**
 * The look, as the foot of a page shows it: the mini player over the tab
 * bar, over a shelf of covers someone's looking through. Each is drawn the
 * way the app draws it, from its own pieces (the tab strip itself, Sea
 * Glass's paper and glass, Material Glass's bars whole), so what's picked
 * here is what the app becomes. Picking one below changes it (and the app
 * with it), crossfading.
 *
 * Under it, with Material Glass on, which of its two glasses.
 */
@Composable
internal fun LookPicture() {
    val app = LocalContext.current.applicationContext as GlassCastApp
    val look by app.settings.look.collectAsStateWithLifecycle()
    val clear by app.settings.glassLiquid.collectAsStateWithLifecycle()
    val dark = com.glasscast.app.ui.theme.LocalIsDark.current
    val brand = if (dark) com.glasscast.app.ui.theme.AccentPurple else com.glasscast.app.ui.theme.AccentPurpleLight
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Crossfade(targetState = look, animationSpec = tween(320), label = "tourLook") { shown ->
            Box(
                Modifier
                    // Out past the words toward the screen's edges (12dp into
                    // the page's margins), so the bar has about the room it has
                    // in the app and the selected tab shows its whole name.
                    .layout { measurable, constraints ->
                        val w = (constraints.maxWidth + 24.dp.roundToPx()).coerceAtMost(400.dp.roundToPx())
                        // Shorter only where there's no room for it and the choice under it.
                        val h = minOf(300.dp.roundToPx(), constraints.maxHeight - 60.dp.roundToPx()).coerceAtLeast(190.dp.roundToPx())
                        val p = measurable.measure(androidx.compose.ui.unit.Constraints.fixed(w, h))
                        layout(constraints.maxWidth, p.height) { p.place((constraints.maxWidth - w) / 2, 0) }
                    }
                    .clip(RoundedCornerShape(34.dp))
            ) {
                when (shown) {
                    Look.SEA_GLASS -> SeaLookPreview(dark, brand)
                    Look.LIQUID_GLASS -> GlassLookPreview(dark, brand)
                    else -> OriginalLookPreview(dark)
                }
            }
        }
        // Its place is kept in the other looks, so the picture doesn't move.
        val there by animateFloatAsState(if (look == Look.LIQUID_GLASS) 1f else 0f, tween(260), label = "tourGlass")
        Box(Modifier.padding(top = 14.dp).height(44.dp).graphicsLayer { alpha = there }, contentAlignment = Alignment.Center) {
            if (look == Look.LIQUID_GLASS) Segmented(
                listOf(SegmentOption(tr("Frosted")), SegmentOption(tr("Liquid"))),
                selected = if (clear) 1 else 0
            ) { app.settings.setGlassLiquid(it == 1) }
        }
    }
}

/** What's playing in the previews: the rings on the water. */
private val TourPlaying get() = TourCovers[1]

/** Rows of covers, some of them passing under the chrome; [read] is how far down it has been scrolled. */
@Composable
private fun TourShelf(corner: Dp, modifier: Modifier = Modifier, read: Density.() -> Float) {
    val shelf = listOf(0, 3, 2, 4, 1, 5, 2, 0, 3, 5, 4, 1).map { TourCovers[it] }
    Column(
        modifier
            .fillMaxWidth()
            // As tall as it is, whatever's showing of it.
            .layout { measurable, constraints ->
                val p = measurable.measure(constraints.copy(minHeight = 0, maxHeight = androidx.compose.ui.unit.Constraints.Infinity))
                layout(p.width, constraints.maxHeight.takeIf { it != androidx.compose.ui.unit.Constraints.Infinity } ?: p.height) { p.place(0, 0) }
            }
            .graphicsLayer { translationY = -read() }
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        shelf.chunked(3).forEach { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                row.forEach { cover ->
                    TourCover(cover, Modifier.weight(1f).aspectRatio(1f), corner = corner)
                }
            }
        }
    }
}

/** The shelf looked through, down and back, 0 to 1. */
@Composable
private fun rememberReading(): State<Float> =
    rememberInfiniteTransition(label = "tourShelf")
        .animateFloat(0f, 1f, infiniteRepeatable(tween(5200, easing = FastOutSlowInEasing), RepeatMode.Reverse), label = "tourRead")

/**
 * The tab bar's tabs, with the app's own glyphs. Settings is left off: six
 * in a bar this wide would leave the selected tab no room for its name.
 */
@Composable
private fun tourTabs(): List<GlassTab> = listOf(
    GlassTab(tr("Library"), com.glasscast.app.ui.liquid.LiquidIcons.Library),
    GlassTab(tr("Latest"), com.glasscast.app.ui.liquid.LiquidIcons.Latest),
    GlassTab(tr("Downloads"), com.glasscast.app.ui.liquid.LiquidIcons.Downloads),
    GlassTab(tr("Discover"), com.glasscast.app.ui.liquid.LiquidIcons.Discover),
    GlassTab(tr("Search"), com.glasscast.app.ui.liquid.LiquidIcons.Search)
)

/** The mini player's two lines. */
@Composable
private fun TourNowPlaying(ink: Color, quiet: Color, titleStyle: androidx.compose.ui.text.TextStyle, showStyle: androidx.compose.ui.text.TextStyle) {
    Text(
        tr("Rings on the Water"),
        style = titleStyle,
        color = ink,
        maxLines = 1,
        overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis
    )
    Text(
        tr("The Tide Hour"),
        style = showStyle,
        color = quiet,
        maxLines = 1,
        overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis
    )
}

/**
 * Original: solid chrome in the playing cover's own hue. Over a light page
 * the dark card with the cover's pale tone on play and the line; over a dark
 * page the card goes pale (MiniPlayer). The bar stays dark.
 */
@Composable
private fun OriginalLookPreview(dark: Boolean) {
    val chrome = remember { chromeColorsFor(TourPlaying.color) }
    val card = if (dark) chrome.button else chrome.surface
    val fill = if (dark) chrome.surface else chrome.button
    val glyph = if (dark) chrome.button else ChromeInk
    val ink = if (dark) ChromeInk else Color.White
    var tab by remember { mutableIntStateOf(0) }
    val read = rememberReading()
    Box(Modifier.fillMaxSize().background(if (dark) com.glasscast.app.ui.theme.DarkGround0 else com.glasscast.app.ui.theme.LightGround0)) {
        TourShelf(corner = 14.dp) { read.value * 60.dp.toPx() }
        Column(
            Modifier
                .align(Alignment.BottomCenter)
                .padding(horizontal = GlassGutter)
                .padding(bottom = 8.dp)
        ) {
            Row(
                Modifier
                    .fillMaxWidth()
                    .height(68.dp)
                    .clip(RoundedCornerShape(30.dp))
                    .background(card)
                    .padding(horizontal = 10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                TourCover(TourPlaying, Modifier.size(48.dp), corner = 12.dp)
                Spacer(Modifier.width(14.dp))
                Column(Modifier.weight(1f)) {
                    TourNowPlaying(ink, ink.copy(alpha = 0.70f), MaterialTheme.typography.titleSmall, MaterialTheme.typography.bodySmall)
                    Spacer(Modifier.height(5.dp))
                    TourLine(fill)
                }
                Spacer(Modifier.width(12.dp))
                Box(Modifier.size(48.dp).clip(CircleShape).background(fill), contentAlignment = Alignment.Center) {
                    Icon(Icons.Filled.PlayArrow, contentDescription = null, tint = glyph, modifier = Modifier.size(24.dp))
                }
            }
            Spacer(Modifier.height(8.dp))
            Box(
                Modifier
                    .fillMaxWidth()
                    .clip(CircleShape)
                    .drawBehind {
                        drawRect(chrome.bar)
                        val hairline = 0.5.dp.toPx()
                        drawRoundRect(
                            color = BarContentLight.copy(alpha = 0.08f),
                            topLeft = Offset(hairline / 2f, hairline / 2f),
                            size = Size(size.width - hairline, size.height - hairline),
                            cornerRadius = CornerRadius(size.height / 2f),
                            style = androidx.compose.ui.graphics.drawscope.Stroke(hairline)
                        )
                    }
                    .padding(6.dp)
            ) {
                TabStrip(
                    tabs = tourTabs(),
                    selectedIndex = tab,
                    onTabSelected = { tab = it },
                    compact = false,
                    ink = { BarContentLight },
                    selectedInk = { BarContentLight },
                    restAlpha = 0.66f,
                    drawPill = { x, w ->
                        drawRoundRect(
                            color = BarContentLight.copy(alpha = 0.16f),
                            topLeft = Offset(x, 0f),
                            size = Size(w, size.height),
                            cornerRadius = CornerRadius(size.height / 2f)
                        )
                    },
                    modifier = Modifier.fillMaxWidth().height(48.dp)
                )
            }
        }
    }
}

/**
 * Sea Glass: paper with a little of the cover's color in it, lying in a pool
 * of that color with a hairline round it; the title set in the serif; play a
 * tumbled pebble of the cover's glass; the bar a long piece of clear glass
 * with a pebble of the accent's glass for the selection.
 */
@Composable
private fun SeaLookPreview(dark: Boolean, brand: Color) {
    val tokens = remember(dark, brand) { com.glasscast.app.ui.seaglass.seaTokens(dark, brand) }
    val pigment = remember(dark) { com.glasscast.app.ui.seaglass.seaPigment(TourPlaying.color, dark) }
    val card = lerp(tokens.card, pigment.body, if (dark) 0.18f else 0.24f)
    val selection = remember { com.glasscast.app.ui.seaglass.GlassPainter(com.glasscast.app.ui.seaglass.GlassRecipe.Pebble, seed = 21) }
    var tab by remember { mutableIntStateOf(0) }
    val read = rememberReading()
    Box(Modifier.fillMaxSize().background(tokens.ground)) {
        TourShelf(corner = 18.dp) { read.value * 60.dp.toPx() }
        Column(
            Modifier
                .align(Alignment.BottomCenter)
                .padding(horizontal = GlassGutter)
                .padding(bottom = 8.dp)
        ) {
            Row(
                Modifier
                    .fillMaxWidth()
                    .height(68.dp)
                    .coverPool(pigment, 30f, tokens.dark, strength = 0.55f)
                    .clip(RoundedCornerShape(30.dp))
                    .background(card)
                    .border(0.75.dp, tokens.hairline, RoundedCornerShape(30.dp))
                    .padding(horizontal = 10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                TourCover(TourPlaying, Modifier.size(48.dp), corner = 12.dp)
                Spacer(Modifier.width(14.dp))
                Column(Modifier.weight(1f)) {
                    TourNowPlaying(
                        tokens.ink,
                        tokens.muted,
                        MaterialTheme.typography.titleSmall.copy(
                            fontFamily = com.glasscast.app.ui.theme.SeaSerif,
                            fontWeight = FontWeight.Normal,
                            fontSize = 16.sp
                        ),
                        MaterialTheme.typography.bodySmall
                    )
                    Spacer(Modifier.height(5.dp))
                    TourLine(tokens.ink)
                }
                Spacer(Modifier.width(12.dp))
                SeaPlayPebble(
                    isPlaying = false,
                    pigment = pigment,
                    dark = tokens.dark,
                    size = 48.dp,
                    iconSize = 24.dp,
                    onClick = {}
                )
            }
            Spacer(Modifier.height(8.dp))
            Box(
                Modifier
                    .fillMaxWidth()
                    .seaGlass(
                        pigment = tokens.fog,
                        recipe = com.glasscast.app.ui.seaglass.GlassRecipe.Quiet,
                        seed = 5,
                        dark = tokens.dark
                    )
                    .padding(6.dp)
            ) {
                TabStrip(
                    tabs = tourTabs(),
                    selectedIndex = tab,
                    onTabSelected = { tab = it },
                    compact = false,
                    ink = { tokens.ink },
                    selectedInk = { tokens.brand.ink },
                    restAlpha = 0.62f,
                    drawPill = { x, w -> translate(left = x) { selection.draw(this, w, size.height, tokens.brand) } },
                    modifier = Modifier.fillMaxWidth().height(48.dp)
                )
            }
        }
    }
}

/**
 * Material Glass, its own bars over the shelf: dark glass on a light page and
 * pale on a dark one, bending what's under them. The shelf's read down a
 * little and the mini player rolls up beside the bar, and back and it opens
 * out again, as they do in the app.
 */
@Composable
private fun GlassLookPreview(dark: Boolean, brand: Color) {
    val tokens = remember(dark, brand) { liquidTokens(dark, brand) }
    val backdrop = remember { LiquidBackdrop() }
    backdrop.ground = tokens.ground
    SideEffect { backdrop.tones = tokens.tones }
    var tab by remember { mutableIntStateOf(0) }
    var down by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        while (true) {
            delay(2800)
            down = !down
        }
    }
    // The app's own spring for it (GlassCastRoot).
    val minimize = animateFloatAsState(if (down) 1f else 0f, spring(dampingRatio = 0.66f, stiffness = 190f), visibilityThreshold = Motion.FINE, label = "tourMinimize")
    val read = animateFloatAsState(if (down) 1f else 0f, tween(1000, easing = FastOutSlowInEasing), label = "tourRead")
    Box(Modifier.fillMaxSize().background(tokens.ground)) {
        TourShelf(corner = 18.dp, modifier = Modifier.liquidBackdrop(backdrop)) { read.value * 118.dp.toPx() }
        CompositionLocalProvider(LocalLiquid provides tokens, LocalLiquidBackdrop provides backdrop) {
            LiquidChrome(
                tabs = tourTabs(),
                selected = tab,
                onSelect = { tab = it },
                minimize = minimize,
                minimized = down,
                dark = !dark,
                hasAccessory = true,
                accessory = {
                    LiquidMini(
                        title = tr("Rings on the Water"),
                        show = tr("The Tide Hour"),
                        progress = 0.38f,
                        isPlaying = true,
                        minimize = minimize,
                        dark = !dark,
                        waveLine = true,
                        loading = false,
                        onPlayPause = {},
                        onOpen = {},
                        home = false
                    ) { TourCover(TourPlaying, Modifier.fillMaxSize(), corner = 0.dp) }
                },
                modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = 10.dp)
            )
        }
    }
}

/** The mini player's line, as it sits while paused: level, a little way in. */
@Composable
private fun TourLine(color: Color) {
    WavySlider(
        progress = 0.38f,
        playing = false,
        color = color,
        enabled = false,
        height = 8.dp,
        amplitude = 1.8.dp,
        wavelength = 18.dp,
        strokeWidth = 2.6.dp,
        showThumb = false
    )
}
