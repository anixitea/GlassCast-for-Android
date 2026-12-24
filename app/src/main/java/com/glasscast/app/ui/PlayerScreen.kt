package com.glasscast.app.ui

import com.glasscast.app.data.art
import com.glasscast.app.ui.seaglass.drawSeaWash
import com.glasscast.app.ui.seaglass.clearGlass
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.union
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.runtime.key
import kotlinx.coroutines.withContext
import kotlinx.coroutines.Dispatchers
import androidx.compose.animation.EnterExitState
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.unit.Dp
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.offset
import androidx.compose.material.icons.filled.Cast
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.derivedStateOf
import android.content.Context
import android.database.ContentObserver
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AllInclusive
import androidx.compose.material.icons.filled.Replay
import androidx.compose.material.icons.outlined.BookmarkAdd
import androidx.compose.material.icons.filled.MoreHoriz
import androidx.compose.material.icons.automirrored.filled.VolumeDown
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.Bedtime
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.SkipPrevious
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.automirrored.filled.QueueMusic
import androidx.compose.material3.CircularProgressIndicator
import com.glasscast.app.ui.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.util.addPointerInputChange
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.glasscast.app.data.Episode
import com.glasscast.app.data.Feed
import com.glasscast.app.player.SleepTimer
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.roundToInt
import com.glasscast.app.player.AdSkipper
import com.glasscast.app.data.usable
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import com.glasscast.app.ui.seaglass.coverPool
import com.glasscast.app.ui.seaglass.seaGlass
import androidx.compose.animation.core.FastOutLinearInEasing
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import com.glasscast.app.ui.liquid.drawTonePiece
import com.glasscast.app.ui.liquid.filled
import com.glasscast.app.ui.liquid.liquidBackdrop
import com.glasscast.app.ui.liquid.quiet
import com.glasscast.app.ui.liquid.liquidGlass
import com.glasscast.app.ui.liquid.meltGlass
import androidx.compose.foundation.interaction.InteractionSource
import androidx.compose.foundation.interaction.PressInteraction
import androidx.compose.animation.core.AnimationVector1D
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearOutSlowInEasing
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.geometry.isSpecified
import androidx.compose.runtime.rememberUpdatedState
import kotlinx.coroutines.flow.takeWhile
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.disabled
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.ui.layout.layout
import androidx.compose.ui.unit.Constraints
import androidx.compose.material.icons.filled.FastForward
import kotlinx.coroutines.Job
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.unit.Density
import kotlin.math.pow

private val OnPlayer = Color(0xFFF7F7F9)
private val PlayGlyph = Color(0xFF141418)

/**
 * The full player.
 *
 * **The background is the artwork, blurred.** Every previous version tried to
 * *derive* a background from the cover — a palette, then a mesh of four
 * swatches, then clamps on the mesh — and each one had a seam somewhere,
 * because a derived color is an approximation of the picture and an
 * approximation always disagrees with the original along some edge.
 *
 * A blurred copy of the same image cannot disagree with it. The sharp artwork
 * sits at the top and dissolves (an alpha mask, as before) into a blurred,
 * enlarged version of itself, so the transition is the picture losing focus
 * rather than one surface meeting another. There is no seam to hide because
 * there is only one image.
 *
 * A dark scrim deepens toward the foot so the controls are always white on
 * something dark enough, which is how a pale cover and white type can share
 * the same screen.
 */
@Composable
internal fun PlayerScreen(
    /** The key of whichever the player grows from: the card or the bubble. */
    artKey: String = MiniArtKey,
    episode: Episode,
    feed: Feed?,
    isPlaying: Boolean,
    buffering: Boolean,
    positionMs: Long,
    durationMs: Long,
    speed: Float,
    onPlayPause: () -> Unit,
    onSeekTo: (Long) -> Unit,
    onSeekBy: (Long) -> Unit,
    /** How far back and forward skip (Settings.skipSeconds). */
    skipSeconds: Int = 30,
    onSpeedChange: (Float) -> Unit,
    upNextCount: Int,
    upNext: List<Episode>,
    /** Keep playing's line after Up Next (2.3), in the order it will play. */
    keepLine: List<Episode> = emptyList(),
    /** Plays an episode now (a row of [keepLine] was tapped). */
    onPlayEpisode: (Episode) -> Unit = {},
    feedFor: (Episode) -> Feed?,
    onPlayFromUpNext: (Int) -> Unit,
    onRemoveFromQueue: (Episode) -> Unit,
    onClearQueue: () -> Unit,
    onRestartEpisode: () -> Unit,
    onSkipNext: () -> Unit,
    /** Next held down: true while it's held (playing faster), false once it's let go. */
    onHoldFast: (Boolean) -> Unit = {},
    /** Up Next's handles: a queued episode a place up (-1) or down (1). */
    onMoveInQueue: (String, Int) -> Boolean = { _, _ -> false },
    /** Up Next: an episode swiped out of keep playing's line. */
    onDropFromLine: (Episode) -> Unit = {},
    /** Up Next: an episode of the line dragged up into the queue, queued at its end. */
    onQueue: (Episode) -> Unit = {},
    /** Up Next, scrolled up: what's been heard lately, oldest first. */
    heard: List<Episode> = emptyList(),
    shakeToRestart: Boolean,
    skipSilence: Boolean = false,
    voiceBoost: Boolean = false,
    onSkipSilenceChange: (Boolean) -> Unit = {},
    onVoiceBoostChange: (Boolean) -> Unit = {},
    skipAds: Boolean = false,
    onSkipAdsChange: (Boolean) -> Unit = {},
    /** Skip the show's intro and outro (2.6). */
    skipIntros: Boolean = false,
    onSkipIntrosChange: (Boolean) -> Unit = {},
    onShakeToggle: (Boolean) -> Unit,
    onCollapse: () -> Unit,
    /**
     * Closes the player as it shrinks into the mini player (2.4, see
     * Minimize): called the moment it starts, while the card is still
     * closing. Null keeps the old close (the cover flies, the rest fades).
     */
    onMinimize: (() -> Unit)? = null,
    /** The mini player being pulled up into this. */
    lift: PlayerLift = NoLift,
    /** It's fading over its show's page, on the way to it or back from it, and doesn't grow out of the mini player. */
    fading: Boolean = false,
    /** The title or show name was tapped: close the player onto the show's page. */
    onOpenShow: () -> Unit = {},
    /** This episode's bookmarks, in order. */
    bookmarks: List<com.glasscast.app.data.Bookmark> = emptyList(),
    /** Adds a bookmark where playback is and returns its id. */
    onAddBookmark: () -> Long = { 0L },
    onBookmarkMemo: (Long, String) -> Unit = { _, _ -> },
    onRemoveBookmark: (Long) -> Unit = {},
    /** This episode's download, for the ring round the ⋯ while it's coming in. */
    download: com.glasscast.app.data.DownloadEntry? = null,
    /** Every download by episode guid, for Up Next's badges (2.6). */
    downloads: Map<String, com.glasscast.app.data.DownloadEntry> = emptyMap(),
    /** Downloads an episode swiped right in Up Next (2.6). */
    onDownload: (Episode) -> Unit = {},
    /** The progress line as a wave; off, a plain line (Settings › Player, 2.3). */
    waveLine: Boolean = true,
    /** Material Glass: three big buttons in place of five, and no volume line. */
    simplePlayer: Boolean = false,
    /** The cover across the top, dissolving; off, a card on its blur (Settings › Player, 2.3). */
    fullCover: Boolean = true,
    /** Keep playing the show when Up Next runs out, and in what order (2.3). */
    keepPlaying: Boolean = false,
    onKeepPlaying: (Boolean) -> Unit = {},
    shuffleShow: Boolean = false,
    onShuffleShow: (Boolean) -> Unit = {}
) {
    val art = episode.art(feed)
    val (colors, _) = rememberArtworkColors(art)
    // Ad breaks, colored on the progress line while Skip ads is on.
    val adBreaks by AdSkipper.breaks.collectAsStateWithLifecycle()
    val adMarks = remember(adBreaks, episode.guid, durationMs, skipAds) {
        if (!skipAds || durationMs <= 0 || adBreaks.first != episode.guid) {
            emptyList()
        } else {
            adBreaks.second.usable(durationMs).map {
                (it.startMs.toFloat() / durationMs).coerceIn(0f, 1f)..(it.endMs.toFloat() / durationMs).coerceIn(0f, 1f)
            }
        }
    }
    val accent = colors.meshAccent
    /*
     * Sea Glass turns the player from a poster into a page: the cover inset on
     * paper (or the tide at night) washed with its own color, ink type, and
     * the transport as glass: clear pebbles for the skips and a worn pebble
     * of the cover's glass for play. Everything that moves keeps its geometry
     * (the morph below is the same); only what it's made of changes.
     */
    val tokens = com.glasscast.app.ui.seaglass.LocalSea.current
    val pigment = if (tokens != null) {
        com.glasscast.app.ui.seaglass.animatePigment(
            remember(colors, tokens.dark) { com.glasscast.app.ui.seaglass.seaPigment(colors.meshAccent, tokens.dark) }
        )
    } else {
        null
    }
    /*
     * Material Glass keeps the Original player's picture (the cover across the
     * top, dissolving into its own blur) and makes everything that sits on
     * it glass: the panel at the foot, the transport, the buttons by the
     * title. The picture is recorded as their backdrop (playerGlass) the way
     * the page is for the tab bar.
     *
     * Its colors are the cover's, and it's a light page in light mode: the
     * blur the controls stand on is veiled with the cover's own pale surface
     * rather than darkened, and the type on it is dark.
     */
    val liquidPlayer = com.glasscast.app.ui.liquid.LocalLiquid.current != null
    val glassNow = com.glasscast.app.ui.liquid.LocalLiquid.current?.let { look ->
        val to = remember(colors.meshAccent, colors.foot, look.dark) { com.glasscast.app.ui.liquid.coverTones(colors.meshAccent, colors.foot, look.dark, player = true) }
        // A new cover's colors come in over the old ones, as its picture does.
        @Composable
        fun ease(c: Color, name: String) = animateColorAsState(c, tween(420), label = name).value
        to.copy(
            primary = ease(to.primary, "gPrimary"), onPrimary = ease(to.onPrimary, "gOnPrimary"),
            container = ease(to.container, "gContainer"), onContainer = ease(to.onContainer, "gOnContainer"), button = ease(to.button, "gButton"), chip = ease(to.chip, "gChip"),
            surface = ease(to.surface, "gSurface"), wash = ease(to.wash, "gWash"), onSurface = ease(to.onSurface, "gOnSurface"),
            onSurfaceVariant = ease(to.onSurfaceVariant, "gVariant")
        )
    }
    val playerBackdrop = remember { com.glasscast.app.ui.liquid.LiquidBackdrop() }
    val playerGlass = if (liquidPlayer && tokens == null) playerBackdrop else null
    val glassPlayer = if (tokens == null) glassNow else null
    // The pull-up's own colors at rest: the other side of the theme, as the tab bar's.
    val barTones = com.glasscast.app.ui.liquid.LocalLiquid.current?.let { look ->
        remember(colors.meshAccent, colors.foot, look.dark) { com.glasscast.app.ui.liquid.coverTones(colors.meshAccent, colors.foot, !look.dark, player = true) }
    }
    if (glassPlayer != null) {
        playerBackdrop.ground = glassPlayer.surface
        SideEffect { playerBackdrop.tones = glassPlayer }
    }
    val onPlayer = tokens?.ink ?: glassPlayer?.onSurface ?: OnPlayer
    // Over a picture, small words want more than a page's own quiet ink.
    val onPlayerDim = tokens?.muted
        ?: glassPlayer?.let { androidx.compose.ui.graphics.lerp(it.onSurfaceVariant, it.onSurface, if (it.dark) 0.35f else 0.55f) }
        ?: OnPlayer.copy(alpha = 0.66f)
    // Sea Glass: the cover's own ink for the small type, the line and the
    // volume, so the page carries its color past the wash.
    val seaInk = if (tokens != null && pigment != null) (if (tokens.dark) pigment.edge else pigment.ink) else null
    val wash = if (tokens != null && pigment != null) com.glasscast.app.ui.seaglass.seaWash(colors, pigment, tokens) else null
    // The panel is dark in every case, so its accent is the pale tone of the
    // cover's accent — the same one the mini player's play button uses. In Sea
    // Glass it's paper, and the accent is the cover glass's ink.
    val panelColor by animateColorAsState(
        if (tokens != null && pigment != null) androidx.compose.ui.graphics.lerp(tokens.card, pigment.body, if (tokens.dark) 0.22f else 0.30f)
        else glassPlayer?.container ?: colors.panelSurface,
        tween(500),
        label = "panelSurface"
    )
    val panelAccent by animateColorAsState(
        if (tokens != null && pigment != null) (if (tokens.dark) pigment.edge else pigment.ink) else glassPlayer?.primary ?: colors.chromeButton,
        tween(500),
        label = "panelAccent"
    )
    val haptics = rememberHaptics()
    val toast = LocalToast.current
    // 0 = panel collapsed to its strip, 1 = pulled all the way up.
    val expand = remember { Animatable(0f) }
    var panelTab by remember { mutableStateOf(PanelTab.UP_NEXT) }
    var showDevices by remember { mutableStateOf(false) }
    // The player's ⋯ (2.3): its own row of buttons (a bookmark where you
    // are, keep playing, shuffle, restart), ahead of the episode's tiles.
    val playerQuick = listOf(
        MenuItem(tr("Bookmark"), Icons.Outlined.BookmarkAdd) {
            val at = formatTime(positionMs)
            onAddBookmark()
            toast.show(text = tr("Bookmark {0}", at), artUrl = art, icon = Icons.Outlined.BookmarkAdd)
        },
        MenuItem(tr("Keep playing this show"), Icons.Filled.AllInclusive, checked = keepPlaying, keepOpen = true) { onKeepPlaying(!keepPlaying) },
        MenuItem(tr("Shuffle"), ShuffleIcon, checked = shuffleShow && keepPlaying, keepOpen = true) {
            // Shuffle is keep playing's order, so turning it on turns that on too.
            if (!keepPlaying) onKeepPlaying(true)
            onShuffleShow(!(shuffleShow && keepPlaying))
        },
        MenuItem(tr("Restart episode"), Icons.Filled.Replay) { onRestartEpisode() }
    )
    val playerTiles = listOf(
        MenuItem(tr("Play on another device"), Icons.Filled.Cast) { showDevices = true }
    )

    var panelTravel by remember { mutableStateOf(1f) }
    /** Where the words are and go: the color behind them follows (Material Glass). */
    val wordsPath = remember { mutableStateOf<WordsPath?>(null) }
    var draggingPanel by remember { mutableStateOf(false) }
    val context = LocalContext.current
    var scrubbing by remember { mutableStateOf(false) }
    var scrubValue by remember { mutableStateOf(0f) }

    val endsAt by SleepTimer.endsAtMs.collectAsStateWithLifecycle()
    val endOfEpisode by SleepTimer.endOfEpisode.collectAsStateWithLifecycle()
    var timerRemaining by remember { mutableStateOf(SleepTimer.remainingMs()) }
    LaunchedEffect(endsAt) {
        while (endsAt != null) {
            timerRemaining = SleepTimer.remainingMs()
            delay(1_000)
        }
        timerRemaining = null
    }
    val timerArmed = endsAt != null || endOfEpisode
    val timerLabel = when {
        endOfEpisode -> tr("End of episode")
        timerRemaining != null -> formatTime(timerRemaining ?: 0L)
        else -> tr("Timer")
    }

    val progress = if (durationMs > 0) (positionMs.toFloat() / durationMs).coerceIn(0f, 1f) else 0f
    val shownPosition = if (scrubbing && durationMs > 0) (scrubValue * durationMs).toLong() else positionMs

    /*
     * The status bar's icons: light, since the top of this screen is the
     * artwork under a scrim. Sea Glass on paper has dark ones, as on any light
     * page. Material Glass goes by the cover: dark on a light one, light on a
     * dark one, whichever the theme, and light again over the black the page
     * draws back into while the player opens and closes.
     */
    val darkPlayer = glassPlayer?.dark != false
    val lightTop = glassPlayer != null && colors.head.luminance() > 0.56f
    val lightBars = tokens != null && !tokens.dark
    val darkIcons by remember(lightBars, lightTop, darkPlayer, glassPlayer != null) {
        androidx.compose.runtime.derivedStateOf {
            val p = PlayerDepth.floatValue
            when {
                glassPlayer == null -> lightBars
                p > 0.12f && p < 0.96f -> false
                expand.value > 0.5f -> !darkPlayer
                else -> lightTop
            }
        }
    }
    val lightFoot = lightBars || !darkPlayer
    SideEffect {
        com.glasscast.app.ui.theme.BarIcons.status = darkIcons
        com.glasscast.app.ui.theme.BarIcons.foot = lightFoot
    }
    DisposableEffect(Unit) {
        onDispose {
            com.glasscast.app.ui.theme.BarIcons.status = null
            com.glasscast.app.ui.theme.BarIcons.foot = null
        }
    }

    /*
     * Drag down to dismiss. The one rule that mattered still holds: the
     * offset is never reset after onCollapse(), because the composable
     * outlives that call by the length of the exit transition.
     */
    val dragOffset = remember { Animatable(0f) }
    val dismissThreshold = with(LocalDensity.current) { 140.dp.toPx() }
    val screenHeight = with(LocalDensity.current) {
        LocalConfiguration.current.screenHeightDp.dp.toPx()
    }
    val scope = rememberCoroutineScope()

    // Landscape closes as one sheet sliding away (see settle).
    val landscapeScreen = LocalConfiguration.current.let { playerSideBySide(it.screenWidthDp.toFloat(), it.screenHeightDp.toFloat()) }
    var closing by remember { mutableStateOf(false) }

    // The minimize (2.4; see Minimize). Let go, [release] runs 0 → 1 while
    // the card closes on the mini player; opened, it runs 1 → 0 as the card
    // grows out of it. Upright only: beside the controls the cover still
    // flies between them (sharedArtwork).
    val morphs = !landscapeScreen && onMinimize != null
    val release = remember { Animatable(if (morphs && !fading) 1f else 0f) }
    var minimizing by remember { mutableStateOf(false) }
    val minimizeDensity = LocalDensity.current
    val toMini = remember(minimizeDensity) { Minimize(minimizeDensity).also { it.fadingIn = morphs && !fading } }
    val window = androidx.compose.ui.platform.LocalView.current
    SideEffect { toMini.screen = screenCorner(window) }
    // The name, the line and play go along with the cover (PlayerFlight.kt).
    val flight = remember(toMini) {
        Flight(
            release = { release.value },
            between = { here, there -> toMini.between(here, there, dragOffset.value, release.value) },
            there = { toMini.seen(it) },
            under = { here, there -> toMini.under(here, there, dragOffset.value, release.value) },
            within = { y, room -> toMini.within(y, room, dragOffset.value, release.value) }
        )
    }
    LaunchedEffect(Unit) {
        if (release.value > 0f && !lift.opening) {
            release.animateTo(0f, MinimizeSpring)
            toMini.fadingIn = false
        }
    }
    // Opened again while it was still closing (the mini player tapped as
    // the card lands): it grows back out from wherever it had got to.
    val shownAs = LocalPlayerScope.current?.transition?.targetState
    LaunchedEffect(shownAs) {
        if (shownAs == EnterExitState.Visible && minimizing && !lift.opening) {
            minimizing = false
            toMini.fadingIn = false
            launch { dragOffset.animateTo(0f, MinimizeSpring) }
            release.animateTo(0f, MinimizeSpring)
        }
    }
    // The page behind sinks back as the player comes up over it, and comes
    // forward again as it goes, with the finger all the way (PlayerDepth).
    // Fading over its show's page it leaves that where it is.
    LaunchedEffect(morphs, fading) {
        if (fading) PlayerDepth.floatValue = 0f
        else if (morphs) androidx.compose.runtime.snapshotFlow {
            (1f - release.value).coerceIn(0f, 1f) * (1f - dragOffset.value / screenHeight).coerceIn(0f, 1f)
        }.collect { PlayerDepth.floatValue = it }
    }
    // And what's written over the cover goes first and comes back last, the
    // cover it's over being the page's too.
    val overIt by rememberUpdatedState(fading)
    val written = LocalPlayerScope.current?.transition?.animateFloat(
        transitionSpec = { if (targetState == EnterExitState.Visible) tween(230, delayMillis = 110) else tween(170) },
        label = "playerWritten"
    ) { if (it == EnterExitState.Visible || !overIt) 1f else 0f }
    DisposableEffect(Unit) { onDispose { PlayerDepth.floatValue = 0f } }

    // What the card turns to when there's no card to land on: the mini
    // player's own default.
    val closeFace = if (tokens != null) tokens.card else glassPlayer?.surface ?: colors.chromeSurface
    // The full screen's own pieces (the top scrim, the handle) go as the
    // cover draws in, and at once when it's let go.
    val chromeLeft: () -> Float = {
        if (landscapeScreen) 1f
        else {
            val k = toMini.drawIn(dragOffset.value, toMini.home())
            (1f - k * 2.5f).coerceIn(0f, 1f) * (1f - release.value / 0.15f).coerceIn(0f, 1f)
        }
    }

    // From wherever the finger left it: the card and its cover close on the
    // mini player together, both worked out from [release] every frame.
    // No haptic: closing the player isn't an event to feel (Jonathan, 2.4).
    // Thrown, it goes on as fast as the finger had it ([speed], in pixels a
    // second), and doesn't stop for a moment first and set off again.
    fun minimize(speed: Float = 0f) {
        if (minimizing) return
        minimizing = true
        haptics.play(Haptic.Select)
        toMini.fadingIn = false
        onMinimize?.invoke()
        val left = (toMini.home().card.top - dragOffset.value).coerceAtLeast(screenHeight * 0.2f)
        scope.launch { release.animateTo(1f, MinimizeSpring, initialVelocity = (speed / left).coerceIn(0f, 7f)) }
    }

    // The mini player or the bubble pulled up (2.7; see PlayerLift): the card
    // comes out of it with its top at the finger, as wide as the screen well
    // before half way, and from there it's the player pulled down and going
    // back up. Let go, it goes on to the top or back into the mini player.
    val arriving = remember { Animatable(0f) }
    LaunchedEffect(lift.grabs) {
        if (!lift.opening) return@LaunchedEffect
        if (!morphs) {
            lift.opening = false
            return@LaunchedEffect
        }
        minimizing = false
        toMini.fadingIn = true
        toMini.lifted = true
        arriving.snapTo(0f)
        // The finger's gone on a little by the time the player's there, so
        // the card starts on the mini player and catches up with it, over
        // the mini player at once however slowly it's pulled.
        launch { arriving.animateTo(1f, tween(LIFT_CATCH_MS, easing = LinearEasing)) }
        var pulled = 0f
        androidx.compose.runtime.snapshotFlow { Triple(lift.held, lift.pulled, arriving.value) }.takeWhile { (held, y) -> pulled = y; held }.collect { (_, y, caught) ->
            val way = toMini.home().card.top.coerceAtLeast(1f)
            val p = (y * FastOutSlowInEasing.transform(caught) / way).coerceIn(0f, 1f)
            val open = 1f - (1f - (p / LIFT_OPENS).coerceIn(0f, 1f)).pow(2)
            release.snapTo(1f - open)
            dragOffset.snapTo(way * (1f - p / open.coerceAtLeast(0.001f)).coerceIn(0f, 1f))
        }
        val flick = with(minimizeDensity) { LiftFlick.toPx() }
        lift.opening = false
        if (lift.velocity < -flick || (lift.velocity < flick && pulled > dismissThreshold)) {
            haptics.play(Haptic.Expand)
            launch { dragOffset.animateTo(0f, MinimizeSpring, initialVelocity = lift.velocity.coerceIn(-12f * flick, 0f)) }
            release.animateTo(0f, MinimizeSpring)
            toMini.fadingIn = false
        } else {
            minimize(lift.velocity)
        }
    }

    fun settle(velocity: Float) {
        if (minimizing) return
        scope.launch {
            if (dragOffset.value > dismissThreshold || velocity > 1800f) {
                if (!landscapeScreen && onMinimize != null) {
                    minimize(velocity)
                    return@launch
                }
                if (landscapeScreen) {
                    // Landscape: the player leaves as one sheet, sliding down,
                    // while the mini player fades in. Flying the cover from the
                    // left of the screen to the bubble at the bottom right cut
                    // diagonally across the page, after the drag had already
                    // carried the cover down.
                    closing = true
                    dragOffset.animateTo(screenHeight, tween(240, easing = FastOutLinearInEasing))
                }
                // Straight to collapse, from wherever the finger left it: the
                // cover then flies from its dragged position back into the
                // mini player while the rest fades. Animating the whole player
                // off-screen first would send the cover below the bottom edge
                // and then fly it back up — backwards.
                onCollapse()
            } else {
                dragOffset.animateTo(0f, spring(dampingRatio = 0.82f))
            }
        }
    }
    // Glass goes to its stop and stays: the whole player rides on this, so a
    // few dp past the stop and back read as a twitch. The play lives in the
    // buttons on it instead.
    val panelSpring = if (playerGlass != null) spring(dampingRatio = 1f, stiffness = 420f, visibilityThreshold = Motion.FINE) else spring(dampingRatio = 0.82f, stiffness = 380f, visibilityThreshold = Motion.FINE)

    fun dragPanel(amount: Float) {
        scope.launch { expand.snapTo((expand.value - amount / panelTravel).coerceIn(0f, 1f)) }
    }

    // How fast a flick is, as fast for the finger on any screen.
    val flick = with(LocalDensity.current) { 320.dp.toPx() }

    /*
     * Open or closed, decided on release by velocity first and position second:
     * a flick either way wins, a slow drag goes wherever it was left nearest.
     * Slightly underdamped so it lands with a little life rather than stopping
     * dead — the same feel as the pill in the tab bar.
     */
    fun settlePanel(velocity: Float) {
        val open = when {
            velocity < -flick -> true
            velocity > flick -> false
            else -> expand.value > 0.5f
        }
        if (open != expand.value >= 0.5f) haptics.play(if (open) Haptic.Expand else Haptic.Select)
        scope.launch {
            expand.animateTo(
                targetValue = if (open) 1f else 0f,
                animationSpec = panelSpring
            )
        }
    }

    fun openPanel(tab: PanelTab) {
        if (expand.value > 0.5f && panelTab == tab) {
            settlePanel(flick * 2f)
        } else {
            panelTab = tab
            haptics.play(Haptic.Expand)
            scope.launch {
                expand.animateTo(1f, panelSpring)
            }
        }
    }

    BackHandler(enabled = expand.value > 0.5f) { settlePanel(flick * 2f) }
    // Back closes it the same way the drag does.
    BackHandler(enabled = expand.value <= 0.5f && !landscapeScreen && onMinimize != null && !minimizing) { minimize() }

    CompositionLocalProvider(LocalContentColor provides onPlayer) {
        BoxWithConstraints(
            Modifier
                .fillMaxSize()
                .onPlaced {
                    toMini.origin = it.positionInRoot()
                    toMini.width = it.size.width.toFloat()
                    toMini.height = it.size.height.toFloat()
                }
                .graphicsLayer {
                    if (landscapeScreen) {
                        // Landscape still slides away as one sheet (see settle).
                        translationY = dragOffset.value
                        val p = (dragOffset.value / screenHeight).coerceIn(0f, 1f)
                        val shrink = 1f - p * 0.06f
                        scaleX = shrink
                        scaleY = shrink
                    } else {
                        // A card: its top follows the finger with everything
                        // on it, then it closes on the mini player (or grows
                        // out of it, opening).
                        toMini.width = size.width
                        toMini.height = size.height
                        val d = dragOffset.value
                        val r = release.value
                        if (d > 0f || r > 0f) {
                            val home = toMini.home()
                            val card = toMini.card(d, r, home)
                            if (home.fills) {
                                // The whole player, as small as the card is wide, and the card cut out of it.
                                val s = toMini.shrunk(card)
                                val up = toMini.raised(card, r)
                                transformOrigin = TransformOrigin(0f, 0f)
                                scaleX = s
                                scaleY = s
                                translationX = card.left
                                translationY = card.top - up
                                shape = toMini.outline(card, d, r, home).let { CardShape(Rect(0f, up / s, size.width, (up + card.height) / s), it.top / s, it.bottom / s) }
                                shadowElevation = 22.dp.toPx() / s * smoothstep(d / (120.dp.toPx())) * (1f - r).coerceIn(0f, 1f)
                            } else {
                                translationY = card.top
                                shape = toMini.outline(card.translate(0f, -card.top), d, r, home)
                            }
                            clip = true
                            // On the mini player it's the same as the mini player,
                            // with the same things in the same places, so it's
                            // there from the start and gives way once it's landed.
                            // (It faded, and for two frames either way there was
                            // some of both, a few pixels apart.)
                            var shown = if (flight.on()) (if (minimizing) 1f - smoothstep((r - 0.990f) / 0.009f) else 1f)
                            else if (home.solid) 1f
                            else if (glassPlayer != null) 1f - smoothstep((r - 0.84f) / 0.16f)
                            else 1f - smoothstep((r - 0.5f) / 0.5f)
                            // The bubble hasn't room for them: opening, it comes
                            // up over that in its first steps.
                            if (toMini.fadingIn && !flight.on()) {
                                shown = if (toMini.lifted) smoothstep(arriving.value / 0.3f)
                                else minOf(shown, ((1f - r) / 0.2f).coerceIn(0f, 1f))
                            }
                            alpha = shown
                        }
                    }
                }
                .background(tokens?.ground ?: glassPlayer?.surface ?: Color.Black)
                .pointerInput(Unit) {
                    /*
                     * One gesture, two meanings, decided by direction at the
                     * start and then held: pulling up anywhere on the player
                     * raises the panel; pulling down dismisses
                     * the player. Once the panel is partly open, all vertical
                     * movement belongs to it, so it can't be dismissed from
                     * underneath the queue.
                     */
                    val speed = androidx.compose.ui.input.pointer.util.VelocityTracker()
                    detectVerticalDragGestures(
                        onDragStart = {
                            speed.resetTracking()
                            draggingPanel = expand.value > 0f
                        },
                        onVerticalDrag = { change, amount ->
                            speed.addPointerInputChange(change)
                            change.consume()
                            if (minimizing) return@detectVerticalDragGestures
                            if (!draggingPanel && dragOffset.value == 0f && amount < 0f) {
                                draggingPanel = true
                            }
                            if (draggingPanel) {
                                dragPanel(amount)
                            } else {
                                val next = (dragOffset.value + amount).coerceAtLeast(0f)
                                scope.launch { dragOffset.snapTo(next) }
                            }
                        },
                        onDragEnd = {
                            val gone = speed.calculateVelocity().y
                            if (draggingPanel) settlePanel(gone) else settle(gone)
                            draggingPanel = false
                        },
                        onDragCancel = {
                            if (draggingPanel) settlePanel(0f) else settle(0f)
                            draggingPanel = false
                        }
                    )
                }
                .pointerInput(Unit) {}
        ) {
            // Zoomed a little past square, but never so tall
            // that the title lands on the cover's sharp part. The title sits
            // 292dp above the panel strip (see the morph below); the cover is
            // cut so that's 86% of the way down it, where the dissolve is past
            // 70%. Phones never reach the cap; tall tablet screens did, and
            // their titles sat over the sharp middle of the cover.
            val simple = simplePlayer && !playerSideBySide(maxWidth.value, maxHeight.value)
            val titleTopPortrait = maxHeight - PanelHeaderHeight -
                WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding() - ((if (playerGlass != null) 312.dp else 292.dp) - (if (simple) 36.dp else 0.dp))
            // (Floored, so a squat window, a split screen, still gets a
            // real piece of cover.)
            val artHeight = minOf(maxWidth * 1.2f, titleTopPortrait / 0.86f)
                .coerceAtLeast(minOf(maxWidth, maxHeight) * 0.6f)
            // Landscape on a tablet: the portrait player turned on its side.
            // The cover fills the height on the left and dissolves rightward
            // into its blur; the controls keep their order in a column beside
            // it, and the panel rises inside that column. (The portrait cover,
            // maxWidth × 1.2 tall, was taller than a landscape screen: it hid
            // every control, so they seemed to load late while it flew in.)
            //
            // A phone turned sideways gets the same layout, packed for its
            // height (see shortLandscape below). It used to keep the portrait
            // one, which needs about 400dp above the panel strip: on a phone's
            // ~390dp the title went up under the status bar and the cover was
            // only the blur behind the controls.
            //
            // 2.1: and a screen that's close to square, a foldable's inner
            // screen held upright. The portrait layout cut its cover into a
            // wide strip there; beside the controls it stays whole.
            val landscape = playerSideBySide(maxWidth.value, maxHeight.value)
            val shortLandscape = landscape && maxHeight < 480.dp
            val artWidth = if (landscape) minOf(maxHeight, maxWidth * 0.55f) else maxWidth
            // Beside the controls on a screen taller than its cover band (the
            // near-square one), a band the full height would crop the cover
            // to a tall strip. There it's the whole cover instead, rounded and
            // centered in its half, over the same blur.
            val coverOnly = landscape && (maxHeight > artWidth * 1.15f || !fullCover)
            val wholeCover = (artWidth - 64.dp).coerceAtMost(maxHeight - 120.dp).coerceAtLeast(120.dp)
            // Full-screen cover off (2.3), upright: the cover is a card, whole
            // and rounded, in the room between the handle and the title, on
            // the same blur. The title sits 292dp above the strip, as below.
            val coverCard = !fullCover && !landscape && tokens == null
            // Sea Glass with Full-screen cover on (2.3): the cover across the
            // top as in the other looks, dissolving into the paper instead of
            // into its own blur. Off, it's the inset card Sea Glass has had.
            val seaFull = tokens != null && fullCover && !landscape
            // Clear of the two buttons at the top, where the look has them.
            val cardTop = WindowInsets.statusBars.asPaddingValues().calculateTopPadding() + if (glassPlayer != null) 62.dp else 44.dp
            val cardSize = minOf(maxWidth - 56.dp, titleTopPortrait - 24.dp - cardTop).coerceAtLeast(120.dp)
            // The cover's own corners, which its shape on the way to the mini
            // player starts from (FlightClip): square across the top, rounded
            // as a card or as Sea Glass's inset cover.
            val bigCorner = with(LocalDensity.current) {
                when {
                    tokens != null && !seaFull -> SeaCoverCorner.toPx()
                    coverCard -> CoverCardCorner.toPx()
                    coverOnly -> 24.dp.toPx()
                    else -> 0f
                }
            }
            // And a card's side, for a card smaller than the shape's start.
            val bigSide = with(LocalDensity.current) {
                when {
                    coverCard -> cardSize.toPx()
                    coverOnly -> wholeCover.toPx()
                    else -> 0f
                }
            }
            SideEffect {
                MiniArtShape.bigCorner = bigCorner
                if (tokens == null || seaFull) MiniArtShape.bigSide = bigSide
            }

            if (tokens != null && wash != null) {
                SeaPlayerGround(
                    wash = wash,
                    dark = tokens.dark,
                    landscape = landscape,
                    modifier = Modifier.fillMaxSize()
                )
                if (!landscape) MinimizeWash(toMini, { dragOffset.value }, { release.value }, closeFace)
                if (seaFull) {
                    // (Upright only, so it never flies: it's drawn in with the card.)
                    PlayerArtwork(
                        url = art,
                        modifier = Modifier
                            .drawnIn(toMini, { dragOffset.value }, { release.value }) { Rect(0f, 0f, maxWidth.toPx(), artHeight.toPx()) }
                            .graphicsLayer {
                                // On its way to the mini player, it takes its shape as it shrinks.
                                clip = toMini.morph(dragOffset.value, release.value) > 0f
                                shape = FlightClip
                            }
                            .fillMaxWidth()
                            .height(artHeight),
                        sideways = false,
                        dissolve = true,
                        dissolveLeft = { 1f - toMini.morph(dragOffset.value, release.value) / 0.6f }
                    )
                    // A little paper over its top edge, so the handle and the
                    // status bar read on any cover, as the page does at its foot.
                    Box(
                        Modifier
                            .graphicsLayer { alpha = chromeLeft() }
                            .fillMaxWidth()
                            .height(120.dp)
                            .background(Brush.verticalGradient(listOf(tokens.ground.copy(alpha = 0.6f), Color.Transparent)))
                    )
                }
            } else {
            // One box, so Liquid Glass can record the whole picture for its glass.
            val screenW = maxWidth
            val screenH = maxHeight
            Box(
                Modifier
                    .fillMaxSize()
                    .liquidBackdrop(playerGlass)
            ) {
            PlayerBackdrop(
                url = art,
                band = if (landscape) artWidth else artHeight,
                length = if (landscape) screenW else screenH,
                sideways = landscape,
                aspect = if (landscape) screenH / artWidth else artHeight / screenW,
                veil = glassPlayer?.takeIf { !it.dark }?.surface,
                water = glassPlayer != null && com.glasscast.app.ui.liquid.GlassFinish.liquid,
                playing = isPlaying,
                modifier = Modifier.fillMaxSize()
            )
            val barWears = MiniHome.tones
            if (!landscape && glassPlayer != null && barWears != null) GlassFace(
                page = MiniHome.page,
                tones = barWears,
                release = { if (toMini.home().fills) 0f else release.value.coerceIn(0f, 1f) },
                card = { toMini.home().let { h -> toMini.card(dragOffset.value, release.value, h).let { it.translate(0f, -it.top) } } },
                cover = { toMini.art(toMini.natural, dragOffset.value, release.value, toMini.home()) },
                corner = { toMini.home().let { h -> toMini.outline(Rect.Zero, dragOffset.value, release.value, h).top } },
                place = { toMini.origin + Offset(0f, toMini.card(dragOffset.value, release.value, toMini.home()).top) }
            )
            else if (!landscape && glassPlayer == null) MinimizeWash(toMini, { dragOffset.value }, { release.value }, closeFace)

            // ---- sharp artwork, dissolving into its own blur ----
            PlayerArtwork(
                url = art,
                modifier = Modifier
                    // Placed before the flight, so the cover flies to where it sits.
                    .then(
                        when {
                            coverOnly -> Modifier.offset(x = (artWidth - 24.dp - wholeCover) / 2 + 4.dp, y = (screenH - wholeCover) / 2)
                            coverCard -> Modifier
                                .drawnIn(toMini, { dragOffset.value }, { release.value }) {
                                    Rect(Offset(((screenW - cardSize) / 2).toPx(), cardTop.toPx()), Size(cardSize.toPx(), cardSize.toPx()))
                                }
                                // It leaves as the panel rises, as the Sea Glass cover does.
                                .graphicsLayer { alpha = (1f - expand.value * 1.6f).coerceIn(0f, 1f) }
                            landscape -> Modifier
                            else -> Modifier.drawnIn(toMini, { dragOffset.value }, { release.value }) { Rect(0f, 0f, screenW.toPx(), artHeight.toPx()) }
                        }
                    )
                    .then(
                        // Only beside the controls does the cover fly; upright
                        // it's drawn in with the card (see Minimize).
                        if (closing || !landscape) Modifier
                        else Modifier.sharedArtwork(artKey, LocalPlayerScope.current, clip = FlightClip)
                    )
                    .then(
                        when {
                            coverOnly -> Modifier
                                .size(wholeCover)
                                .shadow(28.dp, RoundedCornerShape(24.dp), clip = false)
                                .clip(RoundedCornerShape(24.dp))
                            // On its way to the mini player it takes its shape
                            // as it shrinks, its shadow going as it does.
                            coverCard -> Modifier
                                .size(cardSize)
                                .graphicsLayer {
                                    val p = toMini.morph(dragOffset.value, release.value)
                                    shadowElevation = 28.dp.toPx() * (1f - p / 0.6f).coerceIn(0f, 1f)
                                    shape = if (p > 0f) FlightClip else CoverCardShape
                                    clip = true
                                }
                            landscape -> Modifier.width(artWidth).fillMaxHeight()
                            else -> Modifier
                                .graphicsLayer {
                                    // (To its show's page, only the corners change.)
                                    if (CoverBetween.on && CoverBetween.corner > 0f) {
                                        clip = true
                                        shape = RoundedCornerShape(CoverBetween.corner * CoverBetween.at.floatValue)
                                    } else {
                                        clip = toMini.morph(dragOffset.value, release.value) > 0f && !toMini.home().fills
                                        shape = FlightClip
                                    }
                                }
                                .fillMaxWidth()
                                .height(artHeight)
                        }
                    ),
                sideways = landscape,
                dissolve = !coverOnly && !coverCard,
                dissolveLeft = {
                    if (landscape || (glassPlayer != null && toMini.home().fills)) 1f
                    else if (glassPlayer != null) 1f - smoothstep((toMini.morph(dragOffset.value, release.value) - 0.52f) / 0.32f)
                    else 1f - toMini.morph(dragOffset.value, release.value) / 0.6f
                },
                // Drawn in, it keeps melting into the card's blur on every side
                // it has some, and gets an edge only as it nears its place.
                feather = {
                    if (landscape || glassPlayer == null || toMini.home().fills) 0f
                    else toMini.morph(dragOffset.value, release.value).let { m -> smoothstep(m / 0.14f) * (1f - smoothstep((m - 0.52f) / 0.32f)) }
                }
            )

            // Top scrim for the status bar and the handle; the cover up there
            // could be anything, including white. Beside the controls it's
            // above the cover while that flies in, or it only appears once
            // the cover lands.
            Box(
                Modifier
                    .aboveFlyingArtwork(if (landscape) LocalPlayerScope.current else null)
                    .graphicsLayer { alpha = chromeLeft() }
                    .fillMaxWidth()
                    .height(140.dp)
                    .background(
                        Brush.verticalGradient(
                            if (lightTop) listOf(Color.White.copy(alpha = 0.30f), Color.White.copy(alpha = 0f))
                            else listOf(Color.Black.copy(alpha = 0.34f), Color.Transparent)
                        )
                    )
            )
            // Material Glass: the page's own color gathers behind the words.
            // By day it's there at rest, where a dark cover runs down into
            // them; and as the panel is pulled up it goes up with them, by day
            // and by night, so they're never on the bare cover on their way to
            // the header. It's part of the picture, so the glass sees it.
            // Under the panel the picture stays as it is, or its glass has
            // nothing to show.
            if (glassPlayer != null && !landscape) {
                val page = glassPlayer.surface
                Box(
                    Modifier
                        .fillMaxSize()
                        .graphicsLayer {
                            // It goes with them to the mini player, and comes back with them.
                            val to = if (flight.along() > 0f) flight.title()?.centerLeft else null
                            alpha = if (to == null) chromeLeft() else flight.rest()
                            translationY = if (to == null) 0f else flight.name(to).y - flight.name.y
                        }
                        .drawBehind {
                            val path = wordsPath.value ?: return@drawBehind
                            val up = expand.value.coerceIn(0f, 1f)
                            val rest = if (glassPlayer.dark) 0f else (1f - up * 2.5f).coerceIn(0f, 1f)
                            if (rest > 0f) drawRect(
                                Brush.verticalGradient(
                                    0f to page.copy(alpha = 0f),
                                    0.13f to page.copy(alpha = 0.14f * rest),
                                    0.26f to page.copy(alpha = 0.40f * rest),
                                    0.72f to page.copy(alpha = 0.27f * rest),
                                    1f to page.copy(alpha = 0f),
                                    startY = path.words - 60.dp.toPx(), endY = path.words + 192.dp.toPx()
                                )
                            )
                            if (up > 0f) {
                                val veil = page.copy(alpha = 0.70f * com.glasscast.app.ui.liquid.smooth(0f, 0.30f, up))
                                val words = path.words + (path.header - path.words) * up
                                val panel = path.strip + (path.open - path.strip) * up
                                // A soft edge over the words, gone off the top of the screen by the time they're up.
                                val from = words - (110.dp + 110.dp * up).toPx()
                                val to = panel + 90.dp.toPx()
                                val whole = (to - from).coerceAtLeast(1f)
                                drawRect(
                                    Brush.verticalGradient(
                                        0f to veil.copy(alpha = 0f),
                                        ((words - 14.dp.toPx() - from) / whole).coerceIn(0f, 1f) to veil,
                                        ((panel - from) / whole).coerceIn(0f, 1f) to veil,
                                        1f to veil.copy(alpha = 0f),
                                        startY = from, endY = to
                                    )
                                )
                            }
                        }
                )
            }
            }
            }

            // The handle is the dismiss affordance now, in place of a chevron:
            // the gesture is drag-down, so the hint should look draggable.
            // A phone on its side lends its place to the open panel's header
            // (see compactTop): it fades as the panel rises, while a drag down
            // would close the panel first anyway.
            // (Material Glass goes without: the picture runs to the top.)
            if (playerGlass == null || landscape) Box(
                Modifier
                    .align(Alignment.TopCenter)
                    .aboveFlyingArtwork(if (landscape) LocalPlayerScope.current else null)
                    .graphicsLayer {
                        alpha = chromeLeft() * if (shortLandscape) (1f - expand.value * 2.5f).coerceIn(0f, 1f) else 1f
                    }
                    .statusBarsPadding()
                    .padding(top = 10.dp)
                    .size(width = 40.dp, height = 5.dp)
                    .clip(CircleShape)
                    // Over the cover and its scrim, so white, by day too.
                    .background(if (tokens != null) onPlayer.copy(alpha = 0.22f) else OnPlayer.copy(alpha = 0.55f))
            )

            val navInset = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
            val statusInset = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
            val w = maxWidth
            val collapsedTop = maxHeight - PanelHeaderHeight - navInset
            // The header over the open panel: the title and the three buttons
            // in a row, the wave under them. A phone on its side has about
            // 400dp of height, and the usual header left the open panel half
            // of it, so the sleep timer's chips and the switch below them were
            // cut off. There the header moves up under the status bar (the
            // handle gives way) and the wave tucks in closer, which gives the
            // panel about 60dp more.
            val compactTop = statusInset + if (shortLandscape) 4.dp else if (playerGlass != null && !landscape) 16.dp else 40.dp
            val compactWaveTop = compactTop + if (shortLandscape) 52.dp else 60.dp
            val expandedTop = compactTop + if (shortLandscape) 80.dp else 104.dp
            val density = LocalDensity.current
            SideEffect {
                panelTravel = with(density) { (collapsedTop - expandedTop).toPx() }.coerceAtLeast(1f)
            }
            val e = expand.value
            // Things with no place in the compact layout leave early, by the
            // time the panel is 40% open, so they never overlap the moving parts.
            val fade = (1f - e * 2.5f).coerceIn(0f, 1f)

            /*
             * The full layout is computed from the bottom up, anchored to the
             * panel's collapsed top, so it holds its shape on any screen
             * height (the morph below has the rest). It comes first so the
             * Sea Glass cover can fit itself above the title.
             */
            val side = 26.dp
            // Sideways, the camera cutout or the three-button bar can be on
            // the right: the column keeps clear of them.
            val endInset = if (landscape) {
                WindowInsets.displayCutout.union(WindowInsets.navigationBars).asPaddingValues()
                    .calculateRightPadding(LayoutDirection.Ltr)
            } else {
                0.dp
            }
            // The controls' column: the full width in portrait (the same
            // numbers as ever); beside the cover in landscape, starting just
            // inside its dissolve. The compact header above an open panel
            // follows the column too.
            val colLeft = if (landscape) artWidth - 24.dp else side
            val colW = if (landscape) w - colLeft - side - endInset else w - side * 2
            val cLeft = if (landscape) colLeft else 24.dp
            val cW = if (landscape) colW else w - 48.dp
            // Landscape: the stack (title to volume, 274dp) centers in the
            // height above the strip, beside a cover that fills it, instead
            // of sitting on the strip as it does under a portrait cover.
            //
            // A phone sideways has no room for that: the volume row goes (the
            // phone's own buttons are right there), the transport is 64dp
            // rather than 76, and the gaps tighten, so title to transport is
            // 196dp and still centers between the status bar and the strip.
            val groupH = if (shortLandscape) 64.dp else if (simple) 88.dp else 76.dp
            val lift = when {
                shortLandscape -> ((collapsedTop - 14.dp - (statusInset + 12.dp) - 196.dp) / 2).coerceAtLeast(0.dp)
                landscape -> ((collapsedTop - 18.dp - (statusInset + 32.dp) - 274.dp) / 2).coerceAtLeast(0.dp)
                else -> 0.dp
            }
            val volumeTop = collapsedTop - 18.dp - 32.dp - lift
            val groupTop = if (simple) collapsedTop - 26.dp - groupH else if (shortLandscape) collapsedTop - 14.dp - groupH - lift else volumeTop - 22.dp - groupH
            val timesTop = groupTop - (if (shortLandscape) 10.dp else 16.dp) - 18.dp
            val sliderTop = timesTop - (if (shortLandscape) 4.dp else 6.dp) - 30.dp
            val titleTop = sliderTop - (if (shortLandscape) 10.dp else 14.dp) - if (playerGlass != null && !landscape) 80.dp else 60.dp
            SideEffect {
                wordsPath.value = with(density) { WordsPath(titleTop.toPx(), compactTop.toPx(), collapsedTop.toPx(), expandedTop.toPx()) }
            }
            // Material Glass, upright: the ⋯ is at the top right, so the title has
            // its whole line. It's pulled down to close, or back closes it.
            val topButtons = playerGlass != null && !landscape

            // Sea Glass: the cover sits on the page, inset and rounded, in the
            // room between the line of small type at the top and the title;
            // in landscape, centered in its half.
            val seaPortrait = tokens != null && !landscape && !seaFull
            if (tokens != null && pigment != null && !seaFull) {
                val coverTop = statusInset + 58.dp
                val coverSize = if (landscape) {
                    minOf(artWidth - 56.dp, maxHeight - statusInset - navInset - 40.dp).coerceAtLeast(120.dp)
                } else {
                    minOf(w - 56.dp, titleTop - 18.dp - coverTop).coerceAtLeast(120.dp)
                }
                val coverX = if (landscape) (artWidth - 24.dp - coverSize) / 2 + 4.dp else (w - coverSize) / 2
                val coverSidePx = with(LocalDensity.current) { coverSize.toPx() }
                SideEffect { MiniArtShape.bigSide = coverSidePx }
                val coverY = if (landscape) statusInset + (maxHeight - statusInset - navInset - coverSize) / 2 else coverTop
                // In portrait it leaves as the panel rises (it would only be a
                // ghost behind the header's controls), its pool with it.
                val coverShown = if (landscape) 1f else (1f - e * 1.6f).coerceIn(0f, 1f)
                // Upright it's drawn in with the card, its pool going as it
                // shrinks; beside the controls it flies (see Minimize).
                val seaMorph: () -> Float = { if (landscape) 0f else toMini.morph(dragOffset.value, release.value) }
                SeaPlayerCover(
                    url = art,
                    morph = seaMorph,
                    modifier = Modifier
                        .then(
                            if (landscape) Modifier.offset(coverX, coverY)
                            else Modifier.drawnIn(toMini, { dragOffset.value }, { release.value }) {
                                Rect(Offset(coverX.toPx(), coverY.toPx()), Size(coverSize.toPx(), coverSize.toPx()))
                            }
                        )
                        .size(coverSize)
                        .coverPool(pigment, SeaCoverCorner.value, tokens.dark, strength = coverShown, fade = { 1f - seaMorph() })
                        .then(
                            if (closing || !landscape) Modifier
                            else Modifier.sharedArtwork(artKey, LocalPlayerScope.current, clip = FlightClip)
                        )
                        .graphicsLayer { alpha = coverShown }
                )
            }

            // The cover dims as the panel rises, so the compact controls that
            // arrive over it stay legible on a bright cover.
            // Not in landscape: there the panel covers only the column and
            // the compact controls sit over the blur, never the cover — a
            // dimmed column read as a dark box cut out of the screen. (Sea
            // Glass: the paper comes back over the cover instead.)
            if (e > 0f && !landscape && playerGlass == null) {
                Box(
                    Modifier
                        .fillMaxSize()
                        .background(
                            if (tokens != null) tokens.ground.copy(alpha = 0.94f * e)
                            else Color.Black.copy(alpha = 0.46f * e)
                        )
                )
            }

            // Everything from here on is the player's controls: they ride down
            // with the card, and go at once as it closes on the mini player
            // (and come last as it grows out of it).
            val fullHeight = maxHeight
            val coverHole = remember { androidx.compose.ui.graphics.Path() }
            // The four that are on the mini player too go along with it
            // instead, and the rest goes and comes round them (PlayerFlight.kt).
            Box(
                Modifier
                    .fillMaxSize()
                    .onPlaced { flight.sheet = it }
                    .graphicsLayer {
                        alpha = (if (flight.on()) 1f else (1f - release.value / 0.25f).coerceIn(0f, 1f)) *
                            toMini.words(dragOffset.value) * (written?.value ?: 1f)
                    }
                    .drawWithContent {
                        // The cover's beside them as it sets off, and growing:
                        // it goes over them, not they over it.
                        if (flight.along() < 0.72f) return@drawWithContent drawContent()
                        val at = toMini.art(toMini.natural, dragOffset.value, release.value, toMini.home())
                        coverHole.reset()
                        coverHole.addRoundRect(RoundRect(at, CornerRadius(at.width * MiniArtShape.roundness * release.value.coerceIn(0f, 1f))))
                        clipPath(coverHole, androidx.compose.ui.graphics.ClipOp.Difference) { this@drawWithContent.drawContent() }
                    }
            ) {
            /*
             * ---- the morph ----
             *
             * The title, the transport and the wave are drawn once each, and
             * every one has two rectangles: where it sits in the full player,
             * and where it sits in the compact header above the open panel.
             * Their position, size, corners and icon sizes are interpolated by
             * `e` — how far the panel is open — and `e` follows the finger. So
             * they travel with the drag, every frame,
             * instead of fading out below and fading back in above.
             *
             * The full layout is computed from the bottom up, anchored to the
             * panel's collapsed top, so it holds its shape on any screen height.
             */
            // Title and show name, scaled down into the header.
            // The icons beside the title: download and cast. (A moon joined
            // them while a timer ran; it took room from the title and repeated
            // the one in the panel bar, which now shows a running timer.)
            val iconsWidth = 48.dp
            val titleFull = DpRect(colLeft, titleTop, if (seaPortrait || topButtons) colW else colW - iconsWidth - 4.dp, 60.dp)
            val titleCompact = DpRect(cLeft, compactTop, cW - 178.dp - 12.dp, 48.dp)
            val titleScale = mix(1f, 0.8f, e)
            // How big the name is on the mini player, of its size here, and where its middle is in the block.
            val nameEnd = MiniHome.titleSp / MaterialTheme.typography.headlineMedium.fontSize.value
            val blockAt = with(density) { Offset(titleFull.x.toPx(), titleFull.y.toPx()) }
            if (glassPlayer == null) flight.over = 0f
            Column(
                Modifier
                    .offset(mix(titleFull.x, titleCompact.x, e), mix(titleFull.y, titleCompact.y, e))
                    .width(mix(titleFull.w, titleCompact.w / 0.8f, e))
                    .graphicsLayer {
                        flight.block = blockAt
                        val r = flight.along()
                        val to = if (r > 0f) flight.title() else null
                        if (to == null) {
                            scaleX = titleScale
                            scaleY = titleScale
                            transformOrigin = TransformOrigin(0f, 0f)
                        } else {
                            // On its way to the mini player, the name to the name's
                            // place there and what's round it with it.
                            val now = flight.name(to.centerLeft)
                            transformOrigin = TransformOrigin(0f, (flight.name.y - flight.block.y) / size.height.coerceAtLeast(1f))
                            scaleX = mix(1f, nameEnd, r)
                            scaleY = scaleX
                            translationX = now.x - flight.name.x
                            translationY = now.y - flight.name.y
                        }
                    }
                    // The title and show name lead to the show's page.
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null
                    ) {
                        haptics.play(Haptic.Tap)
                        onOpenShow()
                    }
            ) {
                /*
                 * A long title scrolls through once, Apple Music style: a
                 * beat after the player opens it glides across to show the
                 * whole name, comes back round to the start, and stops. Not a
                 * perpetual ticker — it runs again only when the player is
                 * opened again (the player is composed fresh each time), or
                 * when the episode changes (the key). A short title never
                 * moves. The right edge fades rather than cutting the text off
                 * mid-letter, and the left fades too while it scrolls (2.5).
                 */
                // Material Glass puts the show over the title, in its color.
                if (glassPlayer != null) Text(
                    text = feed?.title.orEmpty(),
                    style = MaterialTheme.typography.titleMedium,
                    color = androidx.compose.ui.graphics.lerp(glassPlayer.primary, glassPlayer.onSurface, if (glassPlayer.dark) 0.12f else 0.42f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.tallAs { flight.over = it }.graphicsLayer { alpha = flight.rest() }
                )
                key(episode.guid) {
                    ScrollOnceTitle(
                        text = episode.title,
                        style = MaterialTheme.typography.headlineMedium,
                        color = onPlayer,
                        ink = { flight.ink(onPlayer, MiniHome.ink) },
                        back = { flight.along() },
                        modifier = Modifier.lengthens(flight, nameEnd)
                    )
                }
                if (playerGlass != null && !landscape && fade > 0f) {
                    Spacer(Modifier.height(3.dp))
                    Text(
                        text = listOf(formatDate(episode.pubDate), formatLength(if (durationMs > 0) durationMs else episode.durationMs))
                            .filter { it.isNotBlank() }.joinToString(" · "),
                        style = MaterialTheme.typography.bodyMedium,
                        color = onPlayerDim,
                        maxLines = 1,
                        modifier = Modifier.graphicsLayer { alpha = fade * flight.rest() }
                    )
                }
                if (glassPlayer == null) {
                    // Sea Glass sets the show in the sans, under the serif title.
                    val style = if (tokens != null) MaterialTheme.typography.titleSmall.copy(fontWeight = androidx.compose.ui.text.font.FontWeight.Medium)
                    else MaterialTheme.typography.titleMedium
                    val own = seaInk ?: onPlayerDim
                    val showEnd = MaterialTheme.typography.bodySmall.fontSize.value / style.fontSize.value
                    Text(
                        text = feed?.title.orEmpty(),
                        style = style,
                        color = own,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        // Under the name there too, and not so much smaller, so nearer to it.
                        modifier = Modifier
                            .graphicsLayer {
                                val r = flight.along()
                                val name = if (r > 0f) flight.title() else null
                                val to = (if (name != null) flight.show() else null) ?: return@graphicsLayer
                                val block = mix(1f, nameEnd, r)
                                val gap = (flight.tall + size.height) / 2f
                                transformOrigin = TransformOrigin(0f, 0.5f)
                                scaleX = mix(1f, showEnd, r) / block
                                scaleY = scaleX
                                translationY = mix(gap, to.center.y - name!!.center.y, r) / block - gap
                            }
                            .inked { if (flight.along() > 0f) flight.ink(own, MiniHome.ink.copy(alpha = 0.70f)) else null }
                    )
                }
            }

            // Simple Player has no button for it.
            val tilesNow = (if (simple) listOf(MenuItem(tr("Restart episode"), Icons.Filled.Replay) { onRestartEpisode() }) else emptyList()) + playerTiles

            // Sea Glass, portrait: a line of small capitals at the top, the
            // episode's date and length, with download and cast at its end.
            if (seaPortrait && fade > 0f) {
                val length = if (durationMs > 0) durationMs else episode.durationMs
                val eyebrow = listOf(formatDate(episode.pubDate), formatLength(length))
                    .filter { it.isNotBlank() }
                    .joinToString("  ·  ")
                    .uppercase()
                Row(
                    Modifier
                        .offset(colLeft, statusInset + 14.dp)
                        .width(colW)
                        .height(44.dp)
                        .graphicsLayer { alpha = fade * flight.rest() },
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = eyebrow,
                        style = MaterialTheme.typography.labelMedium,
                        color = seaInk ?: onPlayerDim,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    // Play on another device is in the ⋯ (2.3).
                    PlayerMoreButton(episode, download, tint = onPlayer, quick = playerQuick, tiles = tilesNow)
                }
            }

            // The ⋯, beside the title (Play on another device is in it, 2.3).
            if (fade > 0f && topButtons) {
                Box(
                    Modifier
                        // A margin inside the fading layer, or it cuts the button's
                        // shadow off square while it comes and goes.
                        .offset(w - 14.dp - 44.dp - GlassMargin, statusInset + 6.dp - GlassMargin)
                        .graphicsLayer { alpha = fade * chromeLeft() }
                        .padding(GlassMargin)
                ) {
                    PlayerMoreButton(
                        episode, download, tint = glassPlayer?.onContainer ?: onPlayer, glass = playerGlass,
                        // Only what isn't already a button on the player or a tab under it.
                        quick = emptyList(),
                        tiles = tilesNow,
                        plain = true
                    )
                }
            }
            if (fade > 0f && !seaPortrait && !topButtons) {
                Row(
                    Modifier
                        .offset(colLeft + colW - iconsWidth, titleTop + 8.dp)
                        .width(iconsWidth)
                        .graphicsLayer { alpha = fade * flight.rest() },
                    horizontalArrangement = Arrangement.spacedBy(if (playerGlass != null) 8.dp else 0.dp, Alignment.End),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    PlayerMoreButton(episode, download, tint = glassPlayer?.onContainer ?: onPlayer, glass = playerGlass, quick = playerQuick, tiles = tilesNow)
                }
            }

            // Play shows what a press asked for at once, and holds steady
            // through the stall a skip causes.
            val shown = rememberSteadyPlaying(isPlaying, loading = buffering)
            val playing = shown.value

            // The wave (a rod of glass in the Glass look), thinning into the header's.
            val sliderRect = mix(
                DpRect(colLeft, sliderTop, colW, 30.dp),
                DpRect(cLeft, compactWaveTop, cW, 18.dp),
                e
            )
            // Its left end and middle, in its place.
            val lineAt: () -> Offset = { with(density) { Offset(sliderRect.x.toPx(), (sliderRect.y + sliderRect.h / 2).toPx()) } }
            WavySlider(
                progress = if (scrubbing) scrubValue else progress,
                // Wave line off: the line lies flat and still.
                playing = isPlaying && waveLine,
                color = seaInk ?: glassPlayer?.primary ?: onPlayer,
                thumbGlass = pigment,
                thumbGlassDark = tokens?.dark == true,
                glassLine = false,
                enabled = durationMs > 0,
                height = sliderRect.h,
                amplitude = mix(4.dp, 3.dp, e),
                wavelength = mix(30.dp, 26.dp, e),
                strokeWidth = mix(4.5.dp, 3.5.dp, e),
                showThumb = e < 0.5f,
                // Waiting for the audio shows here, in the line, not on the button.
                // Paused while it loads, there's nothing being waited for.
                loading = buffering && playing,
                voice = { com.glasscast.app.player.VoiceLevel.current() },
                marks = adMarks,
                markColor = colors.adMark,
                onScrubStart = {
                    haptics.play(Haptic.Tick)
                    scrubbing = true
                    scrubValue = progress
                },
                onScrub = { scrubValue = it },
                onScrubEnd = {
                    if (durationMs > 0) onSeekTo((it * durationMs).toLong())
                    haptics.play(Haptic.Select)
                    scrubbing = false
                },
                ink = { flight.ink(seaInk ?: glassPlayer?.primary ?: onPlayer, MiniHome.accent) },
                thumb = { flight.rest() },
                modifier = Modifier
                    .offset(sliderRect.x, sliderRect.y)
                    .width(sliderRect.w)
                    // (Its stroke there, over its stroke here.)
                    .flies(flight, 2.6f / 4.5f) { flight.line() }
            )

            if (fade > 0f) {
                Row(
                    Modifier
                        .offset(colLeft, timesTop)
                        .width(colW)
                        .graphicsLayer {
                            alpha = fade * flight.rest()
                            val off = flight.off(lineAt())
                            translationX = off.x
                            translationY = off.y
                        }
                ) {
                    Text(
                        text = formatTime(shownPosition),
                        style = MaterialTheme.typography.bodySmall,
                        color = onPlayerDim
                    )
                    Spacer(Modifier.weight(1f))
                    Text(
                        text = formatRemaining(shownPosition, durationMs),
                        style = MaterialTheme.typography.bodySmall,
                        color = onPlayerDim
                    )
                }
            }

            // The transport: five buttons at rest, three in the header. Back
            // and forward 30 and play travel to their compact slots; restart
            // and next narrow away into the group's ends as they fade.
            val fullSlots = if (simple) {
                // Three, and room for them. The two that aren't there have no width.
                // (The Original look's are one connected group, as its five are.)
                val three = DpRect(colLeft, groupTop, colW, groupH).split(listOf(1f, 1.45f, 1f), if (playerGlass == null && tokens == null) 4.dp else 10.dp)
                listOf(three[0].copy(w = 0.dp), three[0], three[1], three[2], three[2].copy(x = three[2].x + three[2].w, w = 0.dp))
            } else DpRect(colLeft, groupTop, colW, groupH)
                .split(
                    if (playerGlass != null) listOf(0.76f, 1f, 1.8f, 1f, 0.76f) else listOf(0.78f, 1f, 1.7f, 1f, 0.78f),
                    // Glass: far enough apart to be separate pieces.
                    if (playerGlass != null) 8.dp else 4.dp
                )
            val compactSlots = DpRect(cLeft + cW - 178.dp, compactTop, 178.dp, 48.dp)
                .split(listOf(1f, 1.3f, 1f), 4.dp)
            // Liquid Glass: Apple's player has no tiles under its controls,
            // just the symbols on the picture's own blur.
            val liquidLook = com.glasscast.app.ui.liquid.LocalLiquid.current != null
            val quiet = if (tokens != null || liquidLook) Color.Transparent else OnPlayer.copy(alpha = 0.16f)
            val leftEdge = compactSlots[0].copy(w = 0.dp)
            val rightEdge = compactSlots[2].copy(x = compactSlots[2].x + compactSlots[2].w, w = 0.dp)
            // Sea Glass: the skips are clear pebbles, drawn once at their full
            // size and scaled into the header, so the morph never redraws them.
            val skipGlass = tokens?.let { SkipGlass(it.clearGlass(pigment), it.dark, minOf(fullSlots[1].w, fullSlots[1].h).coerceAtLeast(8.dp)) }

            // The group answers a press: the pressed button swells about 12%
            // wider, half into each neighbour (all into the one there is, at
            // an end), and they're squeezed by as much, their far edges
            // staying put; let go, it springs back past its width and settles.
            // Original look, at full size; read at layout, so a press doesn't
            // recompose the player.
            // Material Glass answers a press the same way, in glass.
            val original = tokens == null
            val presses = remember { List(5) { MutableInteractionSource() } }
            val swells = presses.map { rememberSwell(it) }
            val swellBy = if (original) fade else 0f
            fun boundary(b: Int): Dp {
                val left = fullSlots[b].w * (SwellRatio * swells[b].value * swellBy)
                val right = fullSlots[b + 1].w * (SwellRatio * swells[b + 1].value * swellBy)
                return (if (b == 0) left else left / 2) - (if (b + 1 == 4) right else right / 2)
            }
            fun edges(i: Int): () -> EdgeShift = {
                EdgeShift(if (i == 0) 0.dp else boundary(i - 1), if (i == 4) 0.dp else boundary(i))
            }
            // At full size the swell is the press; in the header, a squash.
            val squeeze = if (original) mix(0.93f, 1f, fade) else 0.93f
            // (Material Glass deepens the piece of glass itself, below: a wash
            // is a shape of its own, and it showed as a square round each egg.)
            val quietWash = if (playerGlass == null && original) onPlayer else null
            // Play's corners, as a share of its height: round paused, a
            // little less so under the finger, a softer square playing.
            val playPressed by presses[2].collectIsPressedAsState()
            val playRound by animateFloatAsState(
                targetValue = when {
                    playing -> if (playerGlass != null) 0.30f else 0.24f
                    playPressed -> 0.46f
                    else -> 0.5f
                },
                animationSpec = spring(dampingRatio = 0.6f, stiffness = 900f),
                label = "playShape"
            )
            val playPress = {
                haptics.play(if (playing) Haptic.Pause else Haptic.Resume)
                shown.pressed()
                onPlayPause()
            }

            /*
             * Material Glass: paused, play stands alone and the four beside it
             * are tucked inside it; playing, they come out of it, one body of
             * glass that stretches, necks and lets go (Melt). [split] is how
             * far out they are. It's read while placing and drawing, so the
             * move never recomposes the player.
             */
            val split = remember { Animatable(0f) }
            LaunchedEffect(playing) { split.animateTo(if (playing) 1f else 0f, spring(dampingRatio = 0.72f, stiffness = 105f, visibilityThreshold = 0.001f)) }
            val out by remember { derivedStateOf { split.value > 0.6f } }
            val sideTops = listOf(12.dp, 0.dp, 0.dp, 0.dp, 12.dp)
            // Material Glass: previous and next have no place in the header, and
            // slip in behind the skips on the way up. (Narrowing away at the
            // ends, they went to two upright slivers.)
            val slipped = com.glasscast.app.ui.liquid.smooth(0f, 0.44f, e)
            /** On its way in behind [skip], level with it all the while. */
            fun behind(full: DpRect, skip: DpRect): DpRect {
                val at = mix(full, DpRect(skip.x + skip.w * 0.25f, skip.y, skip.w * 0.5f, skip.h * 0.5f), slipped)
                return at.copy(y = skip.y + (skip.h - at.h) / 2)
            }
            val backSlot = mix(fullSlots[1], compactSlots[0], e)
            val aheadSlot = mix(fullSlots[3], compactSlots[2], e)
            val nowSlots = listOf(
                if (playerGlass != null) behind(fullSlots[0], backSlot) else mix(fullSlots[0], leftEdge, e),
                backSlot, mix(fullSlots[2], compactSlots[1], e), aheadSlot,
                if (playerGlass != null) behind(fullSlots[4], aheadSlot) else mix(fullSlots[4], rightEdge, e)
            )
            /*
             * On the way to the mini player it's only play that goes, and it
             * has taken the others in by the time it's half way there; coming
             * back they're let out again as it gets to its place.
             */
            val apart: () -> Float = { split.value * (1f - com.glasscast.app.ui.liquid.smooth(0.06f, 0.50f, flight.along())) }
            /** A side button's way into play: both edges move by this much. */
            fun tuck(i: Int): Dp {
                if (playerGlass == null) return 0.dp
                val home = nowSlots[i].x + nowSlots[i].w / 2
                val play = nowSlots[2].x + nowSlots[2].w / 2
                return (play - home) * (1f - apart())
            }
            fun placed(i: Int): () -> EdgeShift = {
                val shift = edges(i)()
                val by = tuck(i)
                EdgeShift(shift.left + by, shift.right + by)
            }
            // The symbols come up once their piece is nearly clear of play.
            val sideShown: () -> Float = {
                if (playerGlass == null) flight.rest() else com.glasscast.app.ui.liquid.smooth(0.62f, 0.95f, apart())
            }
            /** Play's middle in its place, in px. */
            fun Density.playStands() = Offset((nowSlots[2].x + nowSlots[2].w / 2).toPx(), (nowSlots[2].y + nowSlots[2].h / 2).toPx())
            /** How big play is by [r] of the way, of its size here. The others keep to it. */
            fun Density.playSize(to: Rect, r: Float) = mix(1f, to.height / nowSlots[2].h.toPx().coerceAtLeast(1f), r)
            /** And where its middle is by then, always with as much of the card under it as it has on the mini player. */
            fun Density.playGoes(to: Rect, r: Float) = flight.at(playStands(), to.center, nowSlots[2].h.toPx() * playSize(to, r) / 2f + 10.dp.toPx())
            /** How much narrower it is than that makes it, on each side: it's as wide as it's tall there. */
            val narrower: () -> Dp = {
                val r = flight.along()
                val to = if (r > 0f) flight.play() else null
                if (to == null) 0.dp else with(density) {
                    val w = nowSlots[2].w.toPx()
                    ((w - mix(w, to.width, r) / playSize(to, r)) / 2f).toDp()
                }
            }
            if (playerGlass != null && glassPlayer != null) {
                Box(
                    Modifier
                        .fillMaxSize()
                        .meltGlass(playerGlass, glassPlayer.dark, blur = com.glasscast.app.ui.liquid.GlassFinish.buttonBlur) {
                            calm = 2f
                            val s = apart()
                            melt = maxOf(26f * com.glasscast.app.ui.liquid.meltBell(s), 14f * com.glasscast.app.ui.liquid.meltBell(slipped))
                            val quietly = com.glasscast.app.ui.liquid.GlassFinish.Button
                            val filled = com.glasscast.app.ui.liquid.GlassFinish.Filled
                            finish = 1f
                            fun under(i: Int, c: Color, ink: Color) =
                                androidx.compose.ui.graphics.lerp(c, ink, 0.13f * swells[i].value.coerceIn(0f, 1f))
                            // On its way to the mini player or back: where play is by
                            // now, and how big, and everything here goes by that.
                            val r = flight.along()
                            val to = if (r > 0f) flight.play() else null
                            val px = density.density
                            val stands = density.playStands()
                            val now = if (to == null) stands else density.playGoes(to, r)
                            val k = if (to == null) 1f else density.playSize(to, r)
                            fun put(
                                x: Float, y: Float, w: Float, h: Float, c: Color, strength: Float, ink: Color,
                                inkTo: Color = ink, turned: Float = 0f, corner: Float = 999f
                            ) = piece(
                                now.x / px + (x - stands.x / px) * k, now.y / px + (y - stands.y / px) * k,
                                w * k, h * k, c, strength, ink, inkTo, turned, corner = corner * k
                            )
                            // Play is in front, and takes them in: it swells a little as
                            // they go, and once they're all in it (the spring runs past
                            // its end) it gives sideways and settles.
                            val at = nowSlots[2]
                            val give = edges(2)()
                            val gulp = 5f * com.glasscast.app.ui.liquid.meltBell(s) + 90f * (-s).coerceIn(0f, 0.12f)
                            val thin = narrower().value
                            val playX = (at.x + give.left).value - gulp / 2f + thin
                            val playW = (at.w - give.left + give.right).value + gulp - thin * 2f
                            val playH = at.h.value - gulp * 0.35f
                            put(
                                playX, at.y.value + (at.h.value - playH) / 2f, playW, playH,
                                flight.color(under(2, glassPlayer.primary, glassPlayer.onPrimary), MiniHome.fill), mix(filled, 1f, if (to == null) 0f else miniShare(r)),
                                glassPlayer.onPrimary, if (to == null) glassPlayer.onPrimary else MiniHome.glyph, if (to == null) 0f else miniShare(r),
                                corner = mix(playH * playRound, if (playing) 15f / k else 24f / k, r)
                            )
                            inFront()
                            if (s > 0.02f) {
                                for (i in listOf(1, 3, 0, 4)) {
                                    val end = i == 0 || i == 4
                                    if (end && (simple || slipped >= 0.995f)) continue
                                    val slot = nowSlots[i]
                                    val shift = placed(i)()
                                    val grown = s.coerceIn(0f, 1.1f)
                                    val room = (slot.w - (shift.left - tuck(i)) + (shift.right - tuck(i))).value
                                    val wide = room * (0.6f + 0.4f * grown)
                                    val tall = (slot.h.value - sideTops[i].value * 2f * (1f - if (end) slipped else e)) * (0.7f + 0.3f * grown)
                                    val mid = (slot.x + shift.left).value + room / 2f
                                    // Its own color until there's only a little of it left to go
                                    // in, and then play's.
                                    val shows = if (i < 2) playX - (mid - wide / 2f) else mid + wide / 2f - (playX + playW)
                                    val own = com.glasscast.app.ui.liquid.smooth(-3f, 12f, shows)
                                    put(
                                        mid - wide / 2f, slot.y.value + (slot.h.value - tall) / 2f, wide, tall,
                                        under(i, androidx.compose.ui.graphics.lerp(glassPlayer.primary, glassPlayer.container, own), glassPlayer.onContainer),
                                        quietly + (filled - quietly) * (1f - own),
                                        glassPlayer.onPrimary, glassPlayer.onContainer, own
                                    )
                                }
                            }
                        }
                )
            }

            Box(
                Modifier
                    .fillMaxSize()
                    .graphicsLayer {
                        val r = flight.along()
                        val to = (if (r > 0f) flight.play() else null) ?: return@graphicsLayer
                        val stands = playStands()
                        val now = playGoes(to, r)
                        val k = playSize(to, r)
                        transformOrigin = TransformOrigin(stands.x / size.width.coerceAtLeast(1f), stands.y / size.height.coerceAtLeast(1f))
                        scaleX = k
                        scaleY = k
                        translationX = now.x - stands.x
                        translationY = now.y - stands.y
                    }
            ) {
            if (fade > 0f && !simple) {
                MorphButton(
                    rect = nowSlots[0],
                    edges = placed(0), shown = sideShown, enabled = playerGlass == null || out,
                    corners = Corners(30.dp, 10.dp, 10.dp, 30.dp),
                    container = quiet, content = glassPlayer?.onContainer ?: onPlayer,
                    icon = Icons.Filled.SkipPrevious, description = tr("Restart episode"),
                    iconSize = if (liquidLook) 29.dp else 24.dp, alpha = fade,
                    interaction = presses[0], squeeze = squeeze, wash = quietWash
                ) {
                    haptics.play(Haptic.SkipBack)
                    onRestartEpisode()
                }
            }
            MorphButton(
                rect = mix(fullSlots[1], compactSlots[0], e),
                edges = placed(1), shown = sideShown, enabled = playerGlass == null || out,
                corners = mix(if (simple) Corners(34.dp, 10.dp, 10.dp, 34.dp) else Corners(10.dp, 10.dp, 10.dp, 10.dp), Corners(20.dp, 8.dp, 8.dp, 20.dp), e),
                container = quiet, content = glassPlayer?.onContainer ?: onPlayer,
                icon = if (liquidLook) skipArrow(false) else skipBackIcon(skipSeconds), description = tr("Back {0} seconds", skipSeconds),
                iconSize = if (liquidLook) mix(if (simple) 40.dp else 35.dp, 25.dp, e) else mix(if (simple) 34.dp else 28.dp, 20.dp, e),
                spin = if (liquidLook) -1f else 0f, still = if (liquidLook) skipNumber(skipSeconds) else null,
                glass = skipGlass?.copy(seed = 32),
                interaction = presses[1], squeeze = squeeze, wash = quietWash
            ) {
                haptics.play(Haptic.SkipBack)
                onSeekBy(-skipSeconds * 1_000L)
            }
            Box(
                Modifier
                    .offset(mix(fullSlots[2].x, compactSlots[1].x, e), mix(fullSlots[2].y, compactSlots[1].y, e))
                    .size(mix(fullSlots[2].w, compactSlots[1].w, e), mix(fullSlots[2].h, compactSlots[1].h, e))
            ) {
                if (tokens != null && pigment != null) {
                    // Drawn at its full size and scaled, like the skips.
                    val fullH = fullSlots[2].h.coerceAtLeast(8.dp)
                    val fullW = minOf(fullSlots[2].w, fullH * 1.25f).coerceAtLeast(8.dp)
                    val nowH = mix(fullSlots[2].h, compactSlots[1].h, e)
                    SeaPlayPebble(
                        isPlaying = isPlaying,
                        pigment = pigment,
                        dark = tokens.dark,
                        size = fullH,
                        width = fullW,
                        iconSize = if (simple) 42.dp else 38.dp,
                        modifier = Modifier
                            .align(Alignment.Center)
                            .requiredSize(fullW, fullH)
                            .graphicsLayer {
                                val k = nowH / fullH
                                // (As wide as it's tall on the mini player.)
                                scaleX = k * mix(1f, fullH / fullW, flight.along())
                                scaleY = k
                            }
                    ) {
                        haptics.play(if (isPlaying) Haptic.Pause else Haptic.Resume)
                        onPlayPause()
                    }
                } else if (glassPlayer != null) {
                    // Its glass is the group's, drawn above; this is the touch and the symbol.
                    val h = mix(fullSlots[2].h, compactSlots[1].h, e)
                    val c = h * playRound
                    MorphButton(
                        rect = DpRect(0.dp, 0.dp, mix(fullSlots[2].w, compactSlots[1].w, e), h),
                        edges = edges(2),
                        corners = Corners(c, c, c, c),
                        container = Color.Transparent,
                        content = glassPlayer.onPrimary,
                        inkNow = { if (flight.along() > 0f) flight.color(glassPlayer.onPrimary, MiniHome.glyph) else null },
                        iconNow = { mix(1f, 24f / 46f / (48f / 76f), flight.along()) },
                        icon = if (playing) Icons.Filled.Pause else Icons.Filled.PlayArrow,
                        description = if (playing) tr("Pause") else tr("Play"),
                        iconSize = mix(if (simple) 52.dp else 46.dp, 32.dp, e),
                        interaction = presses[2], squeeze = squeeze,
                        onClick = playPress
                    )
                } else {
                    val h = mix(fullSlots[2].h, compactSlots[1].h, e)
                    val c = h * playRound
                    MorphButton(
                        rect = DpRect(0.dp, 0.dp, mix(fullSlots[2].w, compactSlots[1].w, e), h),
                        edges = { edges(2)().let { val n = narrower(); EdgeShift(it.left + n, it.right - n) } },
                        corners = Corners(c, c, c, c),
                        // The mini player's, which are the cover's own, turning to the player's.
                        container = if (tokens == null) Color.Transparent else OnPlayer,
                        fillNow = { flight.color(OnPlayer, MiniHome.fill) },
                        inkNow = { if (flight.along() > 0f) flight.color(PlayGlyph, MiniHome.glyph) else null },
                        content = PlayGlyph,
                        icon = if (playing) Icons.Filled.Pause else Icons.Filled.PlayArrow,
                        description = if (playing) tr("Pause") else tr("Play"),
                        iconSize = mix(if (simple) 44.dp else 38.dp, 24.dp, e),
                        interaction = presses[2], squeeze = squeeze, wash = PlayGlyph,
                        onClick = playPress
                    )
                }
            }
            MorphButton(
                rect = mix(fullSlots[3], compactSlots[2], e),
                edges = placed(3), shown = sideShown, enabled = playerGlass == null || out,
                corners = mix(if (simple) Corners(10.dp, 34.dp, 34.dp, 10.dp) else Corners(10.dp, 10.dp, 10.dp, 10.dp), Corners(8.dp, 20.dp, 20.dp, 8.dp), e),
                container = quiet, content = glassPlayer?.onContainer ?: onPlayer,
                icon = if (liquidLook) skipArrow(true) else skipForwardIcon(skipSeconds), description = tr("Forward {0} seconds", skipSeconds),
                iconSize = if (liquidLook) mix(if (simple) 40.dp else 35.dp, 25.dp, e) else mix(if (simple) 34.dp else 28.dp, 20.dp, e),
                spin = if (liquidLook) 1f else 0f, still = if (liquidLook) skipNumber(skipSeconds) else null,
                glass = skipGlass?.copy(seed = 33),
                interaction = presses[3], squeeze = squeeze, wash = quietWash
            ) {
                haptics.play(Haptic.SkipForward)
                onSeekBy(skipSeconds * 1_000L)
            }
            if (fade > 0f && !simple) {
                // Next, and held down, faster until it's let go.
                var fast by remember { mutableStateOf(false) }
                MorphButton(
                    rect = nowSlots[4],
                    edges = placed(4), shown = sideShown, enabled = playerGlass == null || out,
                    corners = Corners(10.dp, 30.dp, 30.dp, 10.dp),
                    container = quiet, content = glassPlayer?.onContainer ?: onPlayer,
                    icon = if (fast) Icons.Filled.FastForward else Icons.Filled.SkipNext,
                    description = tr("Next episode"),
                    iconSize = if (liquidLook) 29.dp else 24.dp, alpha = fade,
                    interaction = presses[4], squeeze = squeeze, wash = quietWash,
                    onHold = { on ->
                        fast = on
                        haptics.play(if (on) Haptic.ToggleOn else Haptic.ToggleOff)
                        onHoldFast(on)
                    }
                ) {
                    haptics.play(Haptic.SkipForward)
                    onSkipNext()
                }
            }
            }

            if (fade > 0f && !shortLandscape && !simple) {
                Box(
                    Modifier
                        .offset(colLeft, volumeTop)
                        .width(colW)
                        .graphicsLayer { alpha = fade * flight.rest() }
                ) {
                    VolumeRow(
                        accent = seaInk ?: glassPlayer?.primary ?: onPlayer,
                        onGround = onPlayerDim,
                        // As the line above it: what's left is the same color, fainter.
                        track = glassPlayer?.primary?.copy(alpha = 0.26f)
                    )
                }
            }

            // ---- the panel: strip at rest, the four tabs when pulled up ----
            PlayerPanel(
                expand = e,
                tab = panelTab,
                art = art,
                upNextCount = upNextCount,
                bookmarkCount = bookmarks.size,
                speed = speed,
                timerArmed = timerArmed,
                surface = panelColor,
                accent = panelAccent,
                ink = onPlayer,
                glass = pigment,
                glassBackdrop = playerGlass,
                barTones = barTones,
                onTab = { openPanel(it) },
                onPick = { panelTab = it },
                onDrag = { dragPanel(it) },
                onDragEnd = { settlePanel(it) },
                modifier = Modifier
                    .then(
                        if (landscape) Modifier.offset(x = colLeft - 10.dp).width(colW + side + endInset + 10.dp)
                        else Modifier.fillMaxWidth()
                    )
                    .height(fullHeight - expandedTop)
                    .offset(y = mix(collapsedTop, expandedTop, e))
                    // It comes up from the foot of the screen as the rest does, and goes back down there.
                    .graphicsLayer {
                        val left = flight.rest()
                        alpha = left
                        translationY = 56.dp.toPx() * (1f - left)
                    }
            ) { tab ->
                when (tab) {
                    PanelTab.UP_NEXT -> PanelQueue(
                        upNext = upNext,
                        then = keepLine,
                        onPlayThen = onPlayEpisode,
                        feedFor = feedFor,
                        // On glass the rows are the glass itself.
                        surface = if (playerGlass != null) Color.Transparent else panelColor,
                        onPlayAt = onPlayFromUpNext,
                        onRemove = onRemoveFromQueue,
                        onClear = onClearQueue,
                        bottomInset = navInset,
                        keepPlaying = keepPlaying,
                        onKeepPlaying = onKeepPlaying,
                        shuffle = shuffleShow,
                        onShuffle = onShuffleShow,
                        onMove = onMoveInQueue,
                        onDropFromLine = onDropFromLine,
                        onQueue = onQueue,
                        heard = heard,
                        playing = episode,
                        isPlaying = isPlaying,
                        downloads = downloads,
                        onDownload = onDownload
                    )
                    PanelTab.INFO -> EpisodeInfoContent(
                        episode = episode,
                        feed = feed,
                        accent = panelAccent,
                        positionMs = positionMs,
                        onSeekTo = onSeekTo,
                        isPlaying = isPlaying,
                        speed = speed,
                        showHeader = false,
                        listModifier = Modifier
                            .fillMaxSize()
                            .padding(bottom = navInset)
                    )
                    PanelTab.BOOKMARKS -> PanelBookmarks(
                        bookmarks = bookmarks,
                        positionMs = positionMs,
                        surface = if (playerGlass != null) Color.Transparent else panelColor,
                        accent = panelAccent,
                        onAdd = onAddBookmark,
                        onSeekTo = onSeekTo,
                        onMemo = onBookmarkMemo,
                        onRemove = onRemoveBookmark,
                        bottomInset = navInset
                    )
                    PanelTab.SPEED -> SpeedPanel(
                        speed = speed,
                        accent = panelAccent,
                        onSpeedChange = onSpeedChange,
                        bottomInset = navInset,
                        skipSilence = skipSilence,
                        voiceBoost = voiceBoost,
                        onSkipSilence = onSkipSilenceChange,
                        onVoiceBoost = onVoiceBoostChange,
                        skipAds = skipAds,
                        onSkipAds = onSkipAdsChange,
                        skipIntros = skipIntros,
                        onSkipIntros = onSkipIntrosChange
                    )
                    PanelTab.TIMER -> TimerPanel(
                        armed = timerArmed,
                        remainingLabel = timerLabel,
                        accent = panelAccent,
                        shakeToRestart = shakeToRestart,
                        onShakeToggle = onShakeToggle,
                        bottomInset = navInset
                    )
                }
            }
            }

            // Material Glass: the show's name is over the episode's in the
            // player and under it on the mini player, so it doesn't go along
            // with it. Over the last of the way down it comes up where it'll be.
            val landing by remember { derivedStateOf { release.value > 0.8f } }
            val wears = MiniHome.tones
            if (glassPlayer != null && !landscape && landing && wears != null) {
                com.glasscast.app.ui.liquid.LiquidMiniWords(
                    title = episode.title,
                    show = feed?.title.orEmpty(),
                    progress = progress,
                    isPlaying = isPlaying,
                    waveLine = waveLine,
                    loading = buffering && isPlaying,
                    tones = wears,
                    rest = true,
                    modifier = Modifier
                        .layout { measurable, constraints ->
                            val home = toMini.home()
                            // Not on the bubble: there's only its cover.
                            val words = if (!home.wide) null
                            else measurable.measure(Constraints.fixed(home.card.width.roundToInt(), home.card.height.roundToInt()))
                            layout(constraints.maxWidth, constraints.maxHeight) {
                                val card = toMini.card(dragOffset.value, release.value, home)
                                words?.place((card.center.x - home.card.width / 2f).roundToInt(), 0)
                            }
                        }
                        // (The name comes down over it as soon as it sets off.)
                        .graphicsLayer { alpha = smoothstep((release.value - 0.966f) / 0.03f) },
                    clearOf = { toMini.reach(dragOffset.value, release.value) }
                )
            }
        }
    }

    if (showDevices) {
        DeviceSheet(
            surface = panelColor,
            accent = panelAccent,
            onDismiss = { showDevices = false }
        )
    }
}

// ---- morph geometry ----

private data class DpRect(val x: Dp, val y: Dp, val w: Dp, val h: Dp) {
    /** Split horizontally by [weights], with [gap] between parts — a button group's slots. */
    fun split(weights: List<Float>, gap: Dp): List<DpRect> {
        val unit = (w - gap * (weights.size - 1)) / weights.sum()
        var cursor = x
        return weights.map { weight ->
            val part = DpRect(cursor, y, unit * weight, h)
            cursor += unit * weight + gap
            part
        }
    }
}

private data class Corners(val topStart: Dp, val topEnd: Dp, val bottomEnd: Dp, val bottomStart: Dp)

/** Where the title is at rest and in the header, and the panel's top at rest and pulled up: for the page's color that goes with them. In pixels. */
private data class WordsPath(val words: Float, val header: Float, val strip: Float, val open: Float)

private fun mix(a: Float, b: Float, t: Float) = a + (b - a) * t
private fun mix(a: Dp, b: Dp, t: Float) = a + (b - a) * t
private fun mix(a: DpRect, b: DpRect, t: Float) =
    DpRect(mix(a.x, b.x, t), mix(a.y, b.y, t), mix(a.w, b.w, t), mix(a.h, b.h, t))
private fun mix(a: Corners, b: Corners, t: Float) = Corners(
    mix(a.topStart, b.topStart, t), mix(a.topEnd, b.topEnd, t),
    mix(a.bottomEnd, b.bottomEnd, t), mix(a.bottomStart, b.bottomStart, t)
)

/** Room round a piece of glass for its shadow, inside a layer that fades it. */
private val GlassMargin = 16.dp

/** How far a button's edges have moved from its slot's (positive: rightward). */
private data class EdgeShift(val left: Dp, val right: Dp)

/** How much wider a pressed transport button gets. */
private const val SwellRatio = 0.12f

/** Its press, measured: out in about a tenth of a second, no overshoot. */
private val SwellIn = spring<Float>(dampingRatio = 1f, stiffness = 3000f)

/** And back: a sixth past its width the other way, settled in a quarter second. */
private val SwellOut = spring<Float>(dampingRatio = 0.48f, stiffness = 950f)

/** How long Next is held before it plays faster instead of skipping. */
private const val HoldForFastMs = 350L

/**
 * A press's swell: 1 under the finger, back to 0 with a bounce when it's let
 * go (a little below 0 on the way). A tap quicker than the swell still shows
 * it, out and back.
 */
@Composable
private fun rememberSwell(source: InteractionSource): Animatable<Float, AnimationVector1D> {
    val swell = remember { Animatable(0f) }
    LaunchedEffect(source) {
        source.interactions.collect { i ->
            when (i) {
                is PressInteraction.Press -> launch { swell.animateTo(1f, SwellIn) }
                is PressInteraction.Release, is PressInteraction.Cancel -> launch {
                    if (swell.value < 0.5f) swell.animateTo(1f, tween(90, easing = FastOutSlowInEasing))
                    swell.animateTo(0f, SwellOut)
                }
            }
        }
    }
    return swell
}

/**
 * A press's wash: a soft round of the symbol's
 * color spreads from the finger to fill the button, stays a moment after
 * it lifts, and fades.
 */
private class Wash {
    var origin by mutableStateOf(Offset.Unspecified)
    val spread = Animatable(0f)
    val strength = Animatable(0f)
}

@Composable
private fun rememberWash(source: InteractionSource): Wash {
    val wash = remember { Wash() }
    LaunchedEffect(source) {
        var spreading: Job? = null
        source.interactions.collect { i ->
            when (i) {
                is PressInteraction.Press -> {
                    wash.origin = i.pressPosition
                    spreading = launch {
                        launch { wash.strength.animateTo(1f, tween(90)) }
                        wash.spread.snapTo(0f)
                        wash.spread.animateTo(1f, tween(260, easing = FastOutSlowInEasing))
                    }
                }
                is PressInteraction.Release, is PressInteraction.Cancel -> {
                    val growing = spreading
                    launch {
                        growing?.join()
                        delay(90)
                        wash.strength.animateTo(0f, tween(420, easing = LinearOutSlowInEasing))
                    }
                }
            }
        }
    }
    return wash
}

private fun DrawScope.drawWash(wash: Wash, color: Color) {
    val s = wash.strength.value
    if (s <= 0f) return
    val o = if (wash.origin.isSpecified) wash.origin else center
    val far = maxOf(
        o.getDistance(),
        (o - Offset(size.width, 0f)).getDistance(),
        (o - Offset(0f, size.height)).getDistance(),
        (o - Offset(size.width, size.height)).getDistance()
    )
    val r = (far * (0.15f + 1.25f * wash.spread.value)).coerceAtLeast(1f)
    val c = color.copy(alpha = 0.1f * s)
    drawCircle(
        brush = Brush.radialGradient(0f to c, 0.8f to c, 1f to c.copy(alpha = 0f), center = o, radius = r),
        radius = r,
        center = o
    )
}

/** A symbol that fades through to the next when it changes (play to pause): the old one out at once, the new one in. */
@Composable
private fun SwapIcon(icon: ImageVector, description: String?, tint: Color, size: Dp) {
    AnimatedContent(
        targetState = icon,
        transitionSpec = { fadeIn(tween(110, delayMillis = 30)) togetherWith fadeOut(tween(50)) using null },
        contentAlignment = Alignment.Center,
        label = "swapIcon"
    ) { shownIcon ->
        Icon(imageVector = shownIcon, contentDescription = description, tint = tint, modifier = Modifier.size(size))
    }
}

/**
 * A click, or with [onHold] a press that becomes a hold once it's down for
 * [HoldForFastMs]: [onHold] true then, false when it's let go, and no click.
 */
@Composable
private fun pressModifier(
    source: MutableInteractionSource,
    enabled: Boolean,
    onHold: ((Boolean) -> Unit)?,
    tap: () -> Unit
): Modifier {
    if (onHold == null) {
        return Modifier.clickable(enabled = enabled, interactionSource = source, indication = null, onClick = tap)
    }
    val click by rememberUpdatedState(tap)
    val hold by rememberUpdatedState(onHold)
    val scope = rememberCoroutineScope()
    return Modifier
        .semantics(mergeDescendants = true) {
            role = Role.Button
            if (enabled) onClick { click(); true } else disabled()
        }
        .pointerInput(enabled) {
            if (!enabled) return@pointerInput
            detectTapGestures(onPress = { at ->
                val press = PressInteraction.Press(at)
                source.emit(press)
                var held = false
                val timer = scope.launch {
                    delay(HoldForFastMs)
                    held = true
                    hold(true)
                }
                try {
                    val up = tryAwaitRelease()
                    timer.cancel()
                    source.emit(if (up) PressInteraction.Release(press) else PressInteraction.Cancel(press))
                    if (up && !held) click()
                } finally {
                    timer.cancel()
                    if (held) hold(false)
                }
            })
        }
}

/**
 * A transport button placed by rectangle rather than by a Row — so it can be
 * anywhere between its full and compact slots, its edges moved by the
 * group's swell ([edges], read at layout).
 */
@Composable
private fun MorphButton(
    rect: DpRect,
    corners: Corners,
    container: Color,
    content: Color,
    icon: ImageVector,
    description: String,
    iconSize: Dp,
    alpha: Float = 1f,
    enabled: Boolean = true,
    /** Sea Glass: a pebble instead of the filled shape. */
    glass: SkipGlass? = null,
    /** Material Glass: how much of it shows (it's tucked into play while paused). Read while drawing. */
    shown: () -> Float = { 1f },
    /** The group's swell, moving this button's edges. */
    edges: (() -> EdgeShift)? = null,
    /** Shared with the group, which swells the pressed button. */
    interaction: MutableInteractionSource? = null,
    /** How far a press squashes it (1: not at all; the swell is the press). */
    squeeze: Float = 0.93f,
    /** Original look: the press's wash, in this color. */
    wash: Color? = null,
    /** Held down: true, then false when it's let go (and no click). */
    onHold: ((Boolean) -> Unit)? = null,
    /** Material Glass: the symbol goes once round when it's pressed, this way (-1 back, 1 on). */
    spin: Float = 0f,
    /** What stays the right way up while the symbol goes round: a skip's number. */
    still: ImageVector? = null,
    /** Play on its way to the mini player: what it's filled with and its symbol's color by now, and the symbol's size. Read while drawing. */
    fillNow: (() -> Color)? = null,
    inkNow: (() -> Color?)? = null,
    iconNow: (() -> Float)? = null,
    onClick: () -> Unit
) {
    val round = remember { Animatable(0f) }
    val rounding = rememberCoroutineScope()
    val act = {
        if (spin != 0f) rounding.launch {
            round.snapTo(0f)
            round.animateTo(360f * spin, spring(dampingRatio = 0.58f, stiffness = 130f))
            round.snapTo(0f)
        }
        onClick()
    }
    val source = interaction ?: remember { MutableInteractionSource() }
    val pressed by source.collectIsPressedAsState()
    val squash by animateFloatAsState(
        targetValue = if (pressed) squeeze else 1f,
        animationSpec = spring(dampingRatio = 0.55f),
        label = "morphPress"
    )
    val live = enabled && alpha > 0.3f
    // Not there to be touched at all when it isn't live. Disabled, it still
    // took the touches on it, and tucked into play it lay over play's own.
    val press = if (live) pressModifier(source, live, onHold, act) else Modifier
    // Placed by hand: the slot, with its edges where the swell has them.
    val place = Modifier.layout { measurable, _ ->
        val shift = edges?.invoke()
        val left = shift?.left ?: 0.dp
        val right = shift?.right ?: 0.dp
        val w = (rect.w - left + right).roundToPx().coerceAtLeast(0)
        val h = rect.h.roundToPx().coerceAtLeast(0)
        val placeable = measurable.measure(Constraints.fixed(w, h))
        layout(w, h) { placeable.place((rect.x + left).roundToPx(), rect.y.roundToPx()) }
    }
    if (glass != null) {
        val glow by animateFloatAsState(if (pressed) 1f else 0f, tween(if (pressed) 90 else 260), label = "morphGlow")
        Box(
            place
                .graphicsLayer {
                    scaleX = squash
                    scaleY = squash
                    this.alpha = alpha * shown()
                }
                .then(press),
            contentAlignment = Alignment.Center
        ) {
            Box(
                Modifier
                    .requiredSize(glass.reference)
                    .graphicsLayer {
                        val k = minOf(rect.w, rect.h) / glass.reference
                        scaleX = k
                        scaleY = k
                    }
                    .seaGlass(
                        pigment = glass.pigment,
                        recipe = com.glasscast.app.ui.seaglass.GlassRecipe.Pebble,
                        seed = glass.seed,
                        dark = glass.dark,
                        glow = { glow }
                    )
            )
            SwapIcon(
                icon = icon,
                description = description,
                tint = if (enabled) glass.pigment.ink else glass.pigment.ink.copy(alpha = 0.35f),
                size = iconSize
            )
        }
        return
    }
    val shape = RoundedCornerShape(corners.topStart, corners.topEnd, corners.bottomEnd, corners.bottomStart)
    val washing = wash?.let { rememberWash(source) }
    Box(
        place
            .graphicsLayer {
                scaleX = squash
                scaleY = squash
                this.alpha = alpha * shown()
            }
            .clip(shape)
            .then(if (fillNow != null) Modifier.drawBehind { drawRect(fillNow()) } else Modifier.background(if (enabled) container else container.copy(alpha = container.alpha * 0.5f)))
            .then(if (washing != null && wash != null) Modifier.drawBehind { drawWash(washing, wash) } else Modifier)
            .then(press),
        contentAlignment = Alignment.Center
    ) {
        val tint = if (enabled) content else content.copy(alpha = 0.35f)
        Box(
            Modifier.graphicsLayer {
                rotationZ = round.value
                // About the arrow's own middle, which sits a little under the symbol's.
                if (still != null) transformOrigin = TransformOrigin(0.5f, SkipArrowMiddle)
                iconNow?.let { val k = it(); scaleX = k; scaleY = k }
            }.then(if (inkNow != null) Modifier.inked(inkNow) else Modifier)
        ) {
            SwapIcon(icon = icon, description = description, tint = tint, size = iconSize)
        }
        if (still != null) androidx.compose.material3.Icon(still, contentDescription = null, tint = tint, modifier = Modifier.size(iconSize))
    }
}

/**
 * The field behind everything.
 *
 * The first version blurred a separate, full-screen copy of the cover. That
 * copy was framed differently from the sharp artwork above it (zoomed to the
 * screen's height, centered), so whatever sat just below the cover's bottom edge
 * came from the *middle* of the image. On a cover whose center differs from its
 * foot, the color broke at the seam and settled into a mud of the whole.
 *
 * Now the cover is mirrored vertically underneath itself. Then the first thing
 * below the bottom edge is that same edge, reflected, and every color carries
 * straight on down — the legs in a photo continue as their own reflection, a
 * colored band at the foot of the art continues as the same band. The pair
 * (cover over its reflection) is blurred as one image, so the blur runs across
 * the seam instead of stopping at it, and the sharp cover laid on top dissolves
 * into its own blurred self before the reflection begins.
 *
 * The reflection runs to the far edge of the screen ([length]). It used to be
 * exactly as long as the cover, which covers a portrait phone, but a phone on
 * its side is more than twice as wide as it is tall: the reflection stopped
 * short and left a strip of the plain blur below as a block of another color
 * down the right side. Where the screen is longer than twice the cover, the
 * reflection is stretched to fill it.
 *
 * Underneath, a tiny full-screen blur shows before the pair is ready, and a
 * scrim deepens toward the controls so white type always reads.
 */
@Composable
private fun PlayerBackdrop(
    url: String,
    band: Dp,
    length: Dp,
    sideways: Boolean,
    aspect: Float,
    modifier: Modifier = Modifier,
    /** Material Glass by day: the pale surface the blur is veiled with, in place of the dark. */
    veil: Color? = null,
    /** The Liquid finish: the reflection is one you can make out, in water that moves while something's [playing]. */
    water: Boolean = false,
    playing: Boolean = false
) {
    // Rounded, so the mirror is made once per layout, not on every tiny change.
    val aspectKey = (aspect * 100f).roundToInt() / 100f
    val reach = if (band > 0.dp) ((length / band).coerceIn(2f, 4f) * 20f).roundToInt() / 20f else 2f
    val store = LocalImageStore.current
    // Both layers are made once per cover, off the main thread, as tiny
    // pre-blurred bitmaps (see SoftBitmaps.kt). They used to be live
    // Modifier.blur layers — two full-screen GPU blurs recomputed on every
    // frame, and the player redraws every frame while the wave moves.
    val blurs = remember { Arriving<Blurred>(null) }
    LaunchedEffect(url, sideways, aspectKey, reach, water) {
        if (url.isBlank()) {
            blurs.clear()
            return@LaunchedEffect
        }
        val from = if (water) 480 else 160
        val fine = if (water) 150 else 48
        val source = store.peek(url, from) ?: store.load(url, from) ?: return@LaunchedEffect
        blurs.show(
            withContext(Dispatchers.Default) {
                // Portrait: the reflection below. Landscape: to the right, flipped
                // sideways — stretching the portrait one sideways smeared the
                // cover's right edge across the controls.
                val pair = if (sideways) softenedMirrorSideways(source, aspectKey, reach, fine) else softenedMirror(source, aspectKey, reach, fine)
                Blurred(softened(source).asImageBitmap(), pair.asImageBitmap(), pair.lightPast(0.58f, sideways))
            }
        )
    }

    // By day the pale surface is there from the first frame, so the page never
    // shows gray while the cover's blur is made.
    Box(if (veil != null) modifier.background(veil) else modifier) {
        @Composable
        fun Layers(b: Blurred, shown: () -> Float) {
            Image(
                bitmap = b.field,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                filterQuality = FilterQuality.Low,   // bilinear: the stretch is the blur
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer {
                        scaleX = 1.3f
                        scaleY = 1.3f
                        alpha = shown()
                    }
            )
            // Cover over its own reflection, softened as one image — so the blur
            // runs across the seam — and stretched to the cover band plus its
            // mirror below, to the screen's far edge.
            if (water && !sideways) com.glasscast.app.ui.liquid.StillWater(
                b.pair, seam = 1f / reach, playing = playing,
                modifier = Modifier.fillMaxWidth().height(band * reach).graphicsLayer { alpha = shown() }
            ) else Image(
                bitmap = b.pair,
                contentDescription = null,
                contentScale = ContentScale.FillBounds,
                filterQuality = FilterQuality.Low,
                modifier = (if (sideways) Modifier.width(band * reach).fillMaxHeight() else Modifier.fillMaxWidth().height(band * reach))
                    .graphicsLayer { alpha = shown() }
            )
        }
        blurs.was?.let { Layers(it) { 1f } }
        blurs.now?.let { Layers(it) { blurs.shown.value } }

        if (veil != null) {
            // The same ramp toward the controls, in the cover's own pale tone.
            // It reaches its strength by the title, which is dark on it, and
            // that strength is only what this cover needs: a light one is
            // barely veiled, and shows its own colors.
            val light = blurs.now?.light ?: 0.5f
            val room = veil.luminance() - light
            val need by animateFloatAsState(
                targetValue = if (room < 0.02f) VeilLeast else ((VeilLight - light) / room).coerceIn(VeilLeast, VeilMost),
                animationSpec = tween(320),
                label = "veil"
            )
            val stops = arrayOf(
                0.00f to veil.copy(alpha = 0f),
                0.38f to veil.copy(alpha = 0.10f * need),
                0.60f to veil.copy(alpha = 0.90f * need),
                1.00f to veil.copy(alpha = need)
            )
            Box(
                Modifier
                    .fillMaxSize()
                    .background(if (sideways) Brush.horizontalGradient(*stops) else Brush.verticalGradient(*stops))
            )
            return@Box
        }

        // Clear over the cover, deepening through the reflection toward the
        // controls — the "common color" the foot settles into is the blurred
        // reflection darkened, so it's always this cover's own color.
        Box(
            Modifier
                .fillMaxSize()
                .background(
                    if (sideways) {
                        Brush.horizontalGradient(
                            0.00f to Color.Black.copy(alpha = 0.06f),
                            0.42f to Color.Black.copy(alpha = 0.16f),
                            0.62f to Color.Black.copy(alpha = 0.34f),
                            1.00f to Color.Black.copy(alpha = 0.62f)
                        )
                    } else {
                        Brush.verticalGradient(
                            0.00f to Color.Black.copy(alpha = 0.06f),
                            0.42f to Color.Black.copy(alpha = 0.16f),
                            0.62f to Color.Black.copy(alpha = 0.34f),
                            1.00f to Color.Black.copy(alpha = 0.62f)
                        )
                    }
                )
        )
    }
}

/** A cover softened for the player's backdrop: the whole of it, and it over its reflection. */
private class Blurred(
    val field: androidx.compose.ui.graphics.ImageBitmap,
    val pair: androidx.compose.ui.graphics.ImageBitmap,
    /** How light [pair] is under the controls, 0 to 1. */
    val light: Float
)

/** The least and the most the day veil is over a cover, and how light the page under the controls should come out. */
private const val VeilLeast = 0.34f
private const val VeilMost = 0.56f
private const val VeilLight = 0.71f

/** The mean lightness of this past [from] of its length (down it, or along it [sideways]). */
private fun android.graphics.Bitmap.lightPast(from: Float, sideways: Boolean): Float {
    val x0 = if (sideways) (width * from).toInt().coerceIn(0, width - 1) else 0
    val y0 = if (sideways) 0 else (height * from).toInt().coerceIn(0, height - 1)
    val w = width - x0
    val h = height - y0
    val px = IntArray(w * h)
    getPixels(px, 0, w, x0, y0, w, h)
    var sum = 0.0
    px.forEach { sum += 0.2126 * ((it shr 16) and 0xFF) + 0.7152 * ((it shr 8) and 0xFF) + 0.0722 * (it and 0xFF) }
    return (sum / px.size / 255.0).toFloat()
}

/**
 * A picture that's replaced while it's being looked at: the next episode's
 * cover, or its blur. The old one stays until the new one is ready, and the
 * new one comes up over it. Both used to go the moment the episode changed,
 * and the page under them, white by day, flashed until the next cover was in.
 */
private class Arriving<T : Any>(first: T?) {
    var was by mutableStateOf<T?>(null)
        private set
    var now by mutableStateOf(first)
        private set
    val shown = Animatable(1f)

    suspend fun show(next: T) {
        if (next == now) return
        if (now == null) {
            now = next
            return
        }
        was = now
        shown.snapTo(0f)
        now = next
        shown.animateTo(1f, tween(320, easing = LinearOutSlowInEasing))
        was = null
    }

    /** The same picture, sharper: no fade. */
    fun sharpen(next: T) {
        now = next
    }

    fun clear() {
        was = null
        now = null
    }
}

/** The cover at [url] for the player, whatever size is in memory first and then the full one. */
@Composable
private fun rememberCover(url: String): Arriving<android.graphics.Bitmap> {
    val store = LocalImageStore.current
    // Any size already in memory (the mini player's) for the first frames,
    // so the cover is there as the player grows out of the mini player.
    val cover = remember { Arriving(store.peek(url, 1080) ?: store.peekLargest(url)) }
    val of = remember { arrayOf(url) }
    LaunchedEffect(url) {
        if (url.isBlank()) {
            cover.clear()
            return@LaunchedEffect
        }
        val ready = store.peek(url, 1080) ?: store.peekLargest(url)
        // Another size of the one that's there already is only sharper. (It
        // came up over it, while the cover was still growing.)
        val same = of[0] == url
        of[0] = url
        if (ready != null) { if (same) cover.sharpen(ready) else launch { cover.show(ready) } }
        if (store.peek(url, 1080) == null) {
            val full = store.load(url, 1080) ?: return@LaunchedEffect
            if (ready != null) cover.sharpen(full) else cover.show(full)
        }
    }
    return cover
}

@Composable
private fun CoverImages(cover: Arriving<android.graphics.Bitmap>) {
    cover.was?.let {
        Image(bitmap = it.asImageBitmap(), contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
    }
    cover.now?.let {
        Image(
            bitmap = it.asImageBitmap(),
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxSize().graphicsLayer { alpha = cover.shown.value }
        )
    }
}

/** The sharp cover, erased at its foot — a mask, never a color overlay. */
@Composable
private fun PlayerArtwork(
    url: String,
    modifier: Modifier = Modifier,
    sideways: Boolean = false,
    /** Off for a whole cover standing on its own (a near-square screen). */
    dissolve: Boolean = true,
    /** How much of the dissolve is left (1 all of it): it goes as the cover draws in toward the mini player. */
    dissolveLeft: () -> Float = { 1f },
    /** Material Glass: how far its right side dissolves too, while it's drawn in and has the card's blur beside it. */
    feather: () -> Float = { 0f }
) {
    val cover = rememberCover(url)

    Box(
        modifier
            .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
            .drawWithContent {
                drawContent()
                if (!dissolve) return@drawWithContent
                val left = dissolveLeft().coerceIn(0f, 1f)
                if (left <= 0f) return@drawWithContent
                fun kept(a: Float) = Color.Black.copy(alpha = 1f - (1f - a) * left)
                // The same dissolve either way: downward in portrait, toward the
                // controls in landscape.
                val stops = arrayOf(
                    0.00f to Color.Black,
                    0.56f to Color.Black,
                    0.74f to kept(0.70f),
                    0.88f to kept(0.28f),
                    1.00f to kept(0f)
                )
                drawRect(
                    brush = if (sideways) Brush.horizontalGradient(*stops) else Brush.verticalGradient(*stops),
                    blendMode = BlendMode.DstIn
                )
                val side = feather().coerceIn(0f, 1f)
                if (side > 0f) drawRect(
                    brush = Brush.horizontalGradient(
                        0.00f to Color.Black,
                        1f - 0.42f * side to Color.Black,
                        1f - 0.18f * side to Color.Black.copy(alpha = 1f - 0.5f * side),
                        1.00f to Color.Black.copy(alpha = 1f - side)
                    ),
                    blendMode = BlendMode.DstIn
                )
            }
    ) {
        CoverImages(cover)
    }
}

/** Material Glass: a small disc of glass under a player button, refracting the picture. */
private fun Modifier.playerDisc(glass: com.glasscast.app.ui.liquid.LiquidBackdrop?): Modifier =
    if (glass == null) this
    else this
        .padding(2.dp)
        .liquidGlass(glass, com.glasscast.app.ui.liquid.LiquidMaterial.regular(glass.tones), dark = glass.tones.dark)

/**
 * The player's ⋯: the episode's menu with the player's own choices ahead of
 * it, growing out of the button. While the episode downloads, a ring round
 * the button fills, so the download still shows without its own button.
 */
@Composable
private fun PlayerMoreButton(
    episode: com.glasscast.app.data.Episode,
    entry: com.glasscast.app.data.DownloadEntry?,
    tint: Color = OnPlayer,
    glass: com.glasscast.app.ui.liquid.LiquidBackdrop? = null,
    quick: List<MenuItem>,
    tiles: List<MenuItem>,
    /** Material Glass: one plain column of choices, with no head (the player's title is right there). */
    plain: Boolean = false
) {
    val source = LocalEpisodeMenu.current
    var open by remember { mutableStateOf(false) }
    val haptics = rememberHaptics()
    val interaction = remember { androidx.compose.foundation.interaction.MutableInteractionSource() }
    val scale = rememberPressScale(interaction, 0.86f)
    val anchor = rememberMenuAnchor()
    Box(
        Modifier
            .size(44.dp)
            .menuAnchor(anchor)
            .graphicsLayer {
                val k = scale()
                scaleX = k
                scaleY = k
            }
            .playerDisc(glass)
            .clip(CircleShape)
            .clickable(interaction, indication = null) {
                haptics.play(Haptic.Tap)
                open = !open
            },
        contentAlignment = Alignment.Center
    ) {
        if (entry?.state == com.glasscast.app.data.DownloadState.QUEUED || entry?.state == com.glasscast.app.data.DownloadState.RUNNING) {
            CircularProgressIndicator(
                progress = { entry.progress.coerceAtLeast(0.04f) },
                strokeWidth = 2.dp,
                color = tint,
                trackColor = tint.copy(alpha = 0.22f),
                modifier = Modifier.size(34.dp)
            )
        }
        Icon(Icons.Filled.MoreHoriz, contentDescription = tr("More"), tint = tint, modifier = Modifier.size(if (glass != null) 26.dp else 24.dp))
        if (source != null) {
            // The episode's tray, with the player's row of buttons first and
            // its tiles joining the episode's. Always dark: the player is.
            val own = source.content(episode, MenuPlace.PLAYER)
            GlassMenu(
                expanded = open,
                onDismiss = { open = false },
                content = if (plain) MenuContent(glass = own.glass.orEmpty() + quick.map { listOf(it) } + tiles.map { listOf(it) }) else MenuContent(
                    header = own.header,
                    quick = listOf(quick) + own.quick,
                    wide = own.wide,
                    groups = own.groups.mapIndexed { i, g -> if (i == 0) g + tiles else g }.ifEmpty { listOf(tiles) }
                ),
                // The player is dark in every look but Material Glass, which has a light one.
                dark = if (glass != null) null else true,
                anchor = anchor
            )
        }
    }
}

/**
 * System volume, not a per-app gain.
 *
 * Observed, not polled. A poll was showing the hardware keys a second or two
 * late — and the interval can't just be shortened, because a fast poll of an
 * always-visible control is a wakeup every frame for a value that changes twice
 * an hour. A ContentObserver on the system settings URI fires the moment the
 * volume actually changes and costs nothing in between; the DisposableEffect
 * unregisters it when the player closes.
 */
@Composable
private fun VolumeRow(accent: Color, onGround: Color, track: Color? = null) {
    val context = LocalContext.current
    val audio = remember {
        context.getSystemService(Context.AUDIO_SERVICE) as android.media.AudioManager
    }
    val maxVolume = remember {
        audio.getStreamMaxVolume(android.media.AudioManager.STREAM_MUSIC).coerceAtLeast(1)
    }
    var volume by remember {
        mutableStateOf(audio.getStreamVolume(android.media.AudioManager.STREAM_MUSIC))
    }

    DisposableEffect(Unit) {
        val observer = object : ContentObserver(Handler(Looper.getMainLooper())) {
            override fun onChange(selfChange: Boolean) {
                volume = audio.getStreamVolume(android.media.AudioManager.STREAM_MUSIC)
            }
        }
        context.contentResolver.registerContentObserver(
            Settings.System.CONTENT_URI,
            true,
            observer
        )
        // Catch anything that moved between composing and registering.
        volume = audio.getStreamVolume(android.media.AudioManager.STREAM_MUSIC)
        onDispose { context.contentResolver.unregisterContentObserver(observer) }
    }

    fun apply(fraction: Float) {
        val target = (fraction * maxVolume).roundToInt().coerceIn(0, maxVolume)
        if (target != volume) {
            volume = target
            runCatching {
                audio.setStreamVolume(android.media.AudioManager.STREAM_MUSIC, target, 0)
            }
        }
    }

    Row(
        // Inset from the scrubber's full width — the volume line is shorter,
        // not thinner.
        Modifier
            .fillMaxWidth()
            .padding(horizontal = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            Icons.AutoMirrored.Filled.VolumeDown,
            contentDescription = null,
            tint = onGround,
            modifier = Modifier.size(22.dp)
        )
        Spacer(Modifier.width(16.dp))
        ThinSlider(
            progress = volume.toFloat() / maxVolume,
            accent = if (track != null) accent else accent.copy(alpha = 0.85f),
            trackColor = track ?: onGround.copy(alpha = 0.18f),
            // Same weight as the scrubber. Differentiating by thickness was a
            // reasonable idea that read as inconsistency instead — two bars of
            // different heights on one screen looks like a mistake, not a
            // hierarchy. The inset and the larger icons carry the distinction.
            restHeight = 6.dp,
            activeHeight = 12.dp,
            enabled = true,
            onScrubStart = {},
            onScrub = { apply(it) },
            onScrubEnd = { apply(it) },
            modifier = Modifier.weight(1f)
        )
        Spacer(Modifier.width(16.dp))
        Icon(
            Icons.AutoMirrored.Filled.VolumeUp,
            contentDescription = null,
            tint = onGround,
            modifier = Modifier.size(22.dp)
        )
    }
}

/** The Sea Glass cover's corner, here and where the flight lands. */
private val SeaCoverCorner = 24.dp
private val SeaCoverShape = RoundedCornerShape(SeaCoverCorner)

/** The cover as a card, Full-screen cover off (2.3). */
private val CoverCardCorner = 22.dp
private val CoverCardShape = RoundedCornerShape(CoverCardCorner)

/** A skip button's glass: its pigment, and the size it's drawn at before scaling. */
private data class SkipGlass(
    val pigment: com.glasscast.app.ui.seaglass.Pigment,
    val dark: Boolean,
    val reference: Dp,
    val seed: Int = 32
)

/**
 * Sea Glass's ground behind the player: the page (paper, or the tide at
 * night) with the cover's glass color washed across its upper part, as light
 * through colored glass would pool on a table.
 */
@Composable
private fun SeaPlayerGround(
    wash: com.glasscast.app.ui.seaglass.SeaWash,
    dark: Boolean,
    landscape: Boolean,
    modifier: Modifier = Modifier
) {
    Box(
        modifier.drawBehind {
            val center = if (landscape) Offset(size.width * 0.28f, size.height * 0.5f) else Offset(size.width / 2f, size.height * 0.30f)
            drawSeaWash(wash, dark, center, maxOf(size.width, size.height) * 0.62f)
        }
    )
}

/**
 * The cover as Sea Glass sets it: inset on the page, rounded, whole. While
 * [morph] is past 0 it's on its way to the mini player and takes that shape
 * as it shrinks (FlightClip).
 */
@Composable
private fun SeaPlayerCover(url: String, modifier: Modifier = Modifier, morph: () -> Float = { 0f }) {
    val cover = rememberCover(url)
    Box(
        modifier.graphicsLayer {
            shape = if (morph() > 0f) FlightClip else SeaCoverShape
            clip = true
        }
    ) {
        CoverImages(cover)
    }
}

/**
 * An episode's length in words, for the player's line of small capitals:
 * "32 min", "1 hr 4 min". (formatCompact's "32m" reads as 32 million once
 * it's set in capitals.)
 */
internal fun formatLength(ms: Long): String {
    if (ms <= 0) return ""
    val minutes = ((ms + 30_000) / 60_000).toInt().coerceAtLeast(1)
    val h = minutes / 60
    val m = minutes % 60
    return when {
        h == 0 -> tr("{0} min", m)
        m == 0 -> tr("{0} hr", h)
        else -> tr("{0} hr {1} min", h, m)
    }
}

/**
 * Whether the player puts its cover beside the controls: any screen wider
 * than it is tall, and one within a fifth of square (a foldable unfolded,
 * either way up). A phone upright, or a tablet, is far taller than that.
 */
internal fun playerSideBySide(widthDp: Float, heightDp: Float): Boolean = widthDp > heightDp * 0.8f

/**
 * The minimize (2.4): the player is a card that closes on the mini player,
 * matched frame by frame to the recordings Jonathan sent.
 *
 * Pulled down, the card's top follows the finger and everything on it goes
 * down with it, rounding at the top, while the cover draws in toward where
 * the mini player's cover sits (shrinking as the card does, to the mini
 * player's side of it, the right for the bubble), takes its shape on the
 * way, and leaves the card's own color around it. Let go past the point of
 * no return, the card closes on the mini player's card or the bubble, its
 * cover landing on the mini player's cover and its face turning to the mini
 * player's color, so what lands is the mini player itself; then it fades
 * away over it. Opening is the same run backward: the card grows out of the
 * mini player, its controls coming last.
 *
 * Upright, nothing here flies on the shared-transition overlay: the cover
 * is laid out inside the card, so the card's clip and position always hold
 * it. (Flown on the overlay, it was sometimes drawn where the card had been
 * a frame before, outside the card, at the top of the screen.) Everything
 * is read while placing and drawing, from the drag and from [release] in
 * PlayerScreen; nothing recomposes.
 */
private class Minimize(density: Density) {
    private val corner = with(density) { 28.dp.toPx() }
    private val middle = with(density) { 36.dp.toPx() }
    /** From the cover's foot to the middle of the name under it. */
    private val room = with(density) { 20.dp.toPx() }
    /** How far it's pulled before its top corners are fully round. */
    private val cornerReach = with(density) { 36.dp.toPx() }
    private val gutter = with(density) { GlassGutter.toPx() }
    private val cardH = with(density) { 68.dp.toPx() }
    private val cardCorner = with(density) { 30.dp.toPx() }
    private val artSide = with(density) { 48.dp.toPx() }
    private val artIn = with(density) { 10.dp.toPx() }
    /** With no mini player drawn yet: about where its card sits above the screen's foot. */
    private val lift = with(density) { 150.dp.toPx() }

    /** How round the screen's own corners are, 0 for a square one or where it doesn't say. */
    var screen = 0f

    /** The player's top-left in the window, and its size. */
    var origin = Offset.Zero
    var width = 0f
    var height = 0f

    /** Opening: the card comes up over the mini player in its first steps (see PlayerScreen). */
    var fadingIn = false
    /** And it was pulled up, not tapped. */
    var lifted = false

    class Home(val card: Rect, val art: Rect, val corner: Float, val color: Color, val solid: Boolean) {
        /** The mini player's card, with its words beside the cover; not the bubble. */
        val wide = card.width > card.height * 2f

        /**
         * Material Glass's bubble: the whole player is the picture that shrinks
         * into it, words and all, a little smaller with every bit the finger
         * pulls. (It only went down under the finger at first, as big as it
         * was, and all of the shrinking was left for the moment it was let go.)
         */
        val fills = MiniHome.tones != null && !wide
    }

    /** The cover's own place in the player, as it was last laid out. */
    var natural = Rect.Zero
    /** How far past its place on the mini player the cover reaches, on its way there: the words beside it keep clear of it. */
    fun reach(drag: Float, release: Float): Float {
        if (release >= 1f || natural.isEmpty) return 0f
        val home = home()
        return (art(natural, drag, release, home).right - home.art.right).coerceAtLeast(0f)
    }

    /** Where on the way something is that's [here] in the player and [there] on the mini player, in the content's coordinates (see [art]). */
    fun between(here: Offset, there: Offset, drag: Float, release: Float): Offset {
        if (release <= 0f) return here
        val x = mix(here.x, there.x, release)
        val y = mix(here.y + drag, there.y, release)
        return Offset(x, y - card(drag, release, home()).top)
    }

    /**
     * How much further down than [between] has it the name is on its way, from
     * [here] in the player to [there]: under the cover's foot. The cover starts
     * beside it and goes across the whole card above it, and straight there the
     * name went over the picture. (Where the cover fills the top of the player
     * it dissolves toward its foot, and the name's on that.)
     */
    fun under(here: Offset, there: Offset, drag: Float, release: Float): Float {
        if (release <= 0f || release >= 1f || natural.isEmpty) return 0f
        val gone = 1f - release
        val cover = art(natural, drag, release, home())
        val over = ((natural.bottom + room - here.y) / natural.height).coerceAtLeast(0f)
        val foot = cover.bottom - cover.height * over * smoothstep((gone - 0.15f) / 0.6f) + room
        return (foot - between(here, there, drag, release).y).coerceAtLeast(0f) * smoothstep(gone / 0.17f)
    }

    /**
     * How far down the card something is that's [y] down it on its way, and
     * wants [room] under its middle. Pulled down, much of the player's below
     * the screen, and play came up from there after the card, cut in half by
     * its foot nearly until it landed: it's in the card soon after it's let go.
     */
    fun within(y: Float, room: Float, drag: Float, release: Float): Float {
        if (release <= 0f) return y
        val foot = card(drag, release, home()).height - room
        return y - (y - foot).coerceAtLeast(0f) * smoothstep(release / 0.42f)
    }

    /** Something the mini player has said it has there ([MiniHome]), in the player's coordinates; null if it hasn't it now. */
    fun seen(said: Rect?): Rect? {
        val at = said?.translate(-origin.x, -origin.y) ?: return null
        val home = home()
        return at.takeIf { home.wide && it.width > 1f && home.card.inflate(2f).contains(it.center) }
    }

    /** The mini player's card and cover, where it last stood (see MiniHome), in the player's coordinates. */
    fun home(): Home {
        val card = MiniHome.card?.translate(-origin.x, -origin.y)
        val art = MiniHome.art?.translate(-origin.x, -origin.y)
        // Only if it fits the player as it is now (it was placed before a turn, say).
        if (card != null && art != null && card.width > 1f && card.height > 1f &&
            card.left >= -1f && card.top >= -1f && card.right <= width + 1f && card.bottom <= height + 1f
        ) {
            val bubble = MiniHome.tones != null && card.width <= card.height * 2f
            return Home(card, if (bubble) card else art, MiniHome.corner, MiniHome.color, MiniHome.solid)
        }
        val top = height - lift
        val stand = Rect(gutter, top, width - gutter, top + cardH)
        return Home(stand, Rect(Offset(stand.left + artIn, stand.top + artIn), Size(artSide, artSide)), cardCorner, Color.Unspecified, true)
    }

    /**
     * How far the cover has drawn in at [drag]: 0 in its place, 1 the mini
     * player's. It keeps pace with the card's height, a little ahead of it
     * (the recording's: at a third of the way down it's nearly half way in).
     */
    fun drawIn(drag: Float, home: Home): Float {
        if (drag <= 0f) return 0f
        val k = (drag / (height - home.card.height).coerceAtLeast(1f)).coerceIn(0f, 1f)
        return 1f - (1f - k).pow(1.3f)
    }

    /** The card in the player's coordinates: pulled down by [drag], then [release] of the way to the mini player. */
    fun card(drag: Float, release: Float, home: Home): Rect = mixRect(pulled(drag, home), home.card, release)

    /** The card while the finger still has it: its top's where the finger is, and one that [Home.fills] draws in toward the bubble. */
    private fun pulled(drag: Float, home: Home): Rect {
        if (!home.fills || drag <= 0f || width <= 0f) return Rect(0f, drag, width, height)
        val k = drawIn(drag, home)
        val top = minOf(drag, home.card.top)
        val left = home.card.left * k
        val right = mix(width, home.card.right, k)
        // No taller than the player is at that size, or there'd be nothing in the rest of it.
        return Rect(left, top, right, minOf(mix(height, home.card.bottom, k), top + height * (right - left) / width))
    }

    /**
     * The card's outline, [card] given in its own coordinates. Filling the
     * screen its corners are the screen's own ([screen]), which is what's
     * hiding them; they're never less round than that on the way to the mini
     * player's, or it's a square sheet until just before it lands.
     */
    fun outline(card: Rect, drag: Float, release: Float, home: Home): CardShape {
        val pulled = mix(screen, corner, (drag / cornerReach).coerceIn(0f, 1f))
        val r = release.coerceIn(0f, 1f)
        fun at(from: Float): Float {
            // On a square screen it would have next to none by half way.
            val more = if (home.fills) 0f else (middle - (from + home.corner) / 2f).coerceAtLeast(0f)
            return mix(from, home.corner, r) + more * 4f * r * (1f - r)
        }
        return CardShape(rect = card, top = at(pulled), bottom = at(if (home.fills) pulled else screen))
    }

    /** How much smaller than itself a player that [Home.fills] is, in [card]. */
    fun shrunk(card: Rect): Float = if (width <= 0f) 1f else (card.width / width).coerceAtLeast(0.01f)

    /**
     * How far up in [card] the picture sits by the end: the bubble's is cut
     * from the middle of the cover, and the card's from its top.
     */
    fun raised(card: Rect, release: Float): Float =
        ((natural.height * shrunk(card) - card.height) / 2f).coerceAtLeast(0f) * release.coerceIn(0f, 1f)

    /** How much there is left of the words on a player that [Home.fills], at [drag]: they're still read a third of the way down. */
    fun words(drag: Float): Float {
        if (drag <= 0f) return 1f
        val home = home()
        return if (!home.fills) 1f else 1f - smoothstep((drawIn(drag, home) - 0.34f) / 0.32f)
    }

    /**
     * How far the cover is on its way to the mini player's, either way it
     * goes: drawn in by the drag, or carried there by [release].
     */
    fun morph(drag: Float, release: Float): Float {
        if (drag <= 0f && release <= 0f) return 0f
        return maxOf(drawIn(drag, home()), release.coerceIn(0f, 1f))
    }

    /**
     * The cover's place, in the content's coordinates (the content moves
     * with the card's top). Pulled down by [drag], it draws in from [natural]
     * toward where the mini player's cover sits in its card; then [release]
     * carries it the rest of the way, onto the mini player's cover itself,
     * on the screen. Its place is worked out on the screen and the card's
     * top taken off, so it always lands exactly where the card does.
     */
    fun art(natural: Rect, drag: Float, release: Float, home: Home): Rect {
        // Filling the card, it stays in its place in the player, and it's the player that shrinks.
        if (home.fills) return natural
        val k = drawIn(drag, home)
        val drawn = if (k > 0f) mixRect(natural, home.art.translate(0f, -home.card.top), k) else natural
        if (release <= 0f) return drawn
        val onScreen = mixRect(drawn.translate(0f, drag), home.art, release)
        return onScreen.translate(0f, -card(drag, release, home).top)
    }

    /** The color the card lands as: the mini player's card, or [fallback] where there's none to land on. */
    fun face(home: Home, fallback: Color): Color =
        if (home.solid && home.color != Color.Unspecified) home.color else fallback
}

/** How round the corners of the screen itself are, in px. */
private fun screenCorner(view: android.view.View): Float =
    if (android.os.Build.VERSION.SDK_INT < android.os.Build.VERSION_CODES.S) 0f
    else view.rootWindowInsets?.getRoundedCorner(android.view.RoundedCorner.POSITION_TOP_LEFT)?.radius?.toFloat() ?: 0f

/** The card's own outline: rounded at the top while it's pulled, all round as it lands. */
private class CardShape(val rect: Rect, val top: Float, val bottom: Float) : Shape {
    override fun createOutline(size: Size, layoutDirection: LayoutDirection, density: Density): Outline {
        val half = minOf(rect.width, rect.height) / 2f
        val t = CornerRadius(top.coerceIn(0f, half))
        val b = CornerRadius(bottom.coerceIn(0f, half))
        return Outline.Rounded(RoundRect(rect, topLeft = t, topRight = t, bottomRight = b, bottomLeft = b))
    }
}

/** Pulled up, how much of the way it's gone when the card is as wide as the screen. */
private const val LIFT_OPENS = 0.40f

/** Pulled up, how long the card takes to be where the finger is. */
private const val LIFT_CATCH_MS = 130

/** How fast a flick is, up to open or down to let go of it, a second. */
private val LiftFlick = 420.dp

/** The card's spring, closing and opening. A little softer since there's something to see on the way (2.7.5). */
private val MinimizeSpring = spring(dampingRatio = 0.90f, stiffness = 235f, visibilityThreshold = Motion.FINE)

private fun mixRect(a: Rect, b: Rect, t: Float) =
    Rect(mix(a.left, b.left, t), mix(a.top, b.top, t), mix(a.right, b.right, t), mix(a.bottom, b.bottom, t))

private fun smoothstep(x: Float): Float {
    val t = x.coerceIn(0f, 1f)
    return t * t * (3f - 2f * t)
}

/**
 * Places the cover at its [natural] place in the player, or on its way to the
 * mini player's cover, pulled down or let go or opening (see Minimize). Laid
 * out there rather than moved by a layer, read at layout from the drag and
 * [release], so nothing recomposes.
 */
private fun Modifier.drawnIn(toMini: Minimize, drag: () -> Float, release: () -> Float, natural: Density.() -> Rect): Modifier =
    layout { measurable, constraints ->
        // The player's size (the cover's parent fills it), in case this is
        // the first frame and the player hasn't drawn yet.
        if (constraints.hasBoundedWidth && constraints.hasBoundedHeight) {
            toMini.width = constraints.maxWidth.toFloat()
            toMini.height = constraints.maxHeight.toFloat()
        }
        val n = natural()
        val d = drag()
        val r = release()
        CoverBetween.player = n.translate(toMini.origin)
        val rect = if (d > 0f || r > 0f) toMini.art(n, d, r, toMini.home())
        // Or on its way to its show's page.
        else CoverBetween.now()?.translate(-toMini.origin.x, -toMini.origin.y) ?: n
        toMini.natural = n
        val placeable = measurable.measure(
            Constraints.fixed(rect.width.roundToInt().coerceAtLeast(1), rect.height.roundToInt().coerceAtLeast(1))
        )
        layout(constraints.maxWidth, constraints.maxHeight) {
            placeable.place(rect.left.roundToInt(), rect.top.roundToInt())
        }
    }

/**
 * Under the cover on its way to the mini player: the card's own color
 * coming up round it, where the blurred picture was, turning to the mini
 * player's color as it lands, so what lands is the mini player's card (see
 * Minimize). Opening, the same in reverse.
 */
@Composable
private fun MinimizeWash(
    toMini: Minimize,
    drag: () -> Float,
    release: () -> Float,
    color: Color
) {
    Box(
        Modifier
            .fillMaxSize()
            .drawBehind {
                val d = drag()
                val r = release().coerceIn(0f, 1f)
                if (d <= 0f && r <= 0f) return@drawBehind
                val home = toMini.home()
                if (home.fills) return@drawBehind
                // Pulled down, it comes up all over at once, as the cover draws in.
                val pulled = (toMini.drawIn(d, home) / 0.5f).coerceIn(0f, 1f)
                val face = androidx.compose.ui.graphics.lerp(color, toMini.face(home, color), if (pulled > 0f) r else 1f)
                if (pulled > 0f) drawRect(face, alpha = pulled)
                // Otherwise the picture draws back under the cover, and comes out from there.
                if (pulled < 1f && r > 0f) {
                    if (home.wide) drawRunning(face, toMini.card(d, r, home).let { it.translate(0f, -it.top) }, toMini.art(toMini.natural, d, r, home), r)
                    else drawRect(face, alpha = (r / 0.4f).coerceIn(0f, 1f))
                }
            }
    )
}

private val SpeedRowHeight = 48.dp
private val SpeedChoices = listOf(0.8f, 1f, 1.2f, 1.5f, 1.8f, 2f)

/**
 * The speeds in the pull-up tab, as one joined row: the one that's on filled
 * and round, the others squared off where they meet it, and a press swelling
 * into its neighbors.
 */
@Composable
internal fun SpeedRow(
    speed: Float,
    tones: com.glasscast.app.ui.liquid.GlassTones,
    onSpeed: (Float) -> Unit,
    modifier: Modifier = Modifier
) {
    val haptics = rememberHaptics()
    val soft = com.glasscast.app.ui.liquid.softPieces
    val on = SpeedChoices.indexOfFirst { kotlin.math.abs(it - speed) < 0.011f }
    val count = SpeedChoices.size
    val presses = remember { List(count) { MutableInteractionSource() } }
    val swells = presses.map { rememberSwell(it) }
    val lit = List(count) { i ->
        animateFloatAsState(if (i == on) 1f else 0f, spring(dampingRatio = 0.55f, stiffness = 420f), label = "speed$i")
    }
    /** Each one's left edge and width, in a row [w] wide. */
    fun slot(i: Int, w: Float, gap: Float): Pair<Float, Float> {
        fun weight(k: Int) = 1f + 0.22f * lit[k].value + 0.26f * swells[k].value
        var all = 0f
        for (k in 0 until count) all += weight(k)
        val unit = (w - gap * (count - 1)) / all
        var x = 0f
        for (k in 0 until i) x += weight(k) * unit + gap
        return x to weight(i) * unit
    }
    androidx.compose.ui.layout.Layout(
        modifier = modifier
            .height(SpeedRowHeight)
            .drawBehind {
                val h = size.height
                for (i in 0 until count) {
                    val (x, wide) = slot(i, size.width, 3.dp.toPx())
                    val k = lit[i].value.coerceIn(0f, 1f)
                    val sq = 1f - 0.45f * swells[i].value.coerceIn(0f, 1f)
                    val round = h / 2f * sq
                    val inner = (9.dp.toPx() + (h / 2f - 9.dp.toPx()) * k) * sq
                    val l = androidx.compose.ui.geometry.CornerRadius(if (i == 0) round else inner)
                    val r = androidx.compose.ui.geometry.CornerRadius(if (i == count - 1) round else inner)
                    drawTonePiece(androidx.compose.ui.geometry.RoundRect(x, 0f, x + wide, h, l, r, r, l), androidx.compose.ui.graphics.lerp(tones.quiet(), tones.filled(), k), soft)
                }
            },
        content = {
            for (i in 0 until count) {
                Box(
                    Modifier.clickable(presses[i], indication = null) {
                        haptics.play(Haptic.Select)
                        onSpeed(SpeedChoices[i])
                    },
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = formatSpeed(SpeedChoices[i]),
                        style = MaterialTheme.typography.titleSmall,
                        color = androidx.compose.ui.graphics.lerp(tones.onContainer, tones.onPrimary, lit[i].value.coerceIn(0f, 1f)),
                        maxLines = 1,
                        softWrap = false
                    )
                }
            }
        }
    ) { measurables, constraints ->
        val w = constraints.maxWidth
        val h = constraints.maxHeight
        layout(w, h) {
            measurables.forEachIndexed { i, m ->
                val (x, wide) = slot(i, w.toFloat(), 3.dp.toPx())
                m.measure(Constraints.fixed(wide.toInt().coerceAtLeast(0), h)).place(x.toInt(), 0)
            }
        }
    }
}

/** How far the full player is over the page: 0 closed, 1 open. Read while drawing. */
internal val PlayerDepth = androidx.compose.runtime.mutableFloatStateOf(0f)

/**
 * How far the page has drawn back, for the player this far over it. Not at
 * all to begin with: the bars and the blur at the page's foot hold a picture
 * of it as it stands, so until they've gone it has to stay put, or its words
 * show twice down there.
 */
private fun drawnBack(p: Float) = smoothstep((p - 0.2f) / 0.8f)

/**
 * The page under the player: as the player rises it draws back into the
 * screen as a card with rounded corners, a little darker, and it comes
 * forward again as the player goes.
 */
internal fun Modifier.behindPlayer(ground: Color): Modifier = this
    .drawBehind { if (PlayerDepth.floatValue > 0f) drawRect(Color.Black) }
    .graphicsLayer {
        val back = drawnBack(PlayerDepth.floatValue)
        val k = 1f - 0.085f * back
        scaleX = k
        scaleY = k
        shape = RoundedCornerShape(30.dp * (back * 2.5f).coerceAtMost(1f))
        clip = back > 0f
    }
    .drawWithContent {
        val p = PlayerDepth.floatValue
        // Its own ground, which is otherwise the window's.
        if (p > 0f) drawRect(ground)
        drawContent()
        if (p > 0f) drawRect(Color.Black.copy(alpha = 0.22f * p))
    }

/** The bars at the page's foot, which go as the player comes, and are back in place before it lands on them. */
internal fun Modifier.chromeBehindPlayer(screenHeight: androidx.compose.ui.unit.Dp): Modifier = this.graphicsLayer {
    val p = PlayerDepth.floatValue
    val k = 1f - 0.085f * drawnBack(p)
    scaleX = k
    scaleY = k
    // Round the middle of the screen, which for something at its foot is well above it.
    if (size.height > 0f) transformOrigin = TransformOrigin(0.5f, 1f - screenHeight.toPx() / 2f / size.height)
    alpha = 1f - smoothstep((p - 0.2f) / 0.3f)
}
