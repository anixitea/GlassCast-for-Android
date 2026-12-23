package com.glasscast.app.ui

import com.glasscast.app.ui.liquid.tonePiece
import com.glasscast.app.ui.liquid.liquidBackdrop
import com.glasscast.app.ui.liquid.liquidGlass
import androidx.compose.material.icons.rounded.ChevronLeft
import androidx.compose.material.icons.outlined.Wallpaper
import androidx.compose.material.icons.outlined.Vibration
import androidx.compose.material.icons.outlined.Podcasts
import androidx.compose.material.icons.outlined.Subtitles
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.PlayCircle
import androidx.compose.material.icons.outlined.TouchApp
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.fadeOut
import androidx.compose.animation.fadeIn
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.animation.AnimatedContent
import androidx.activity.compose.BackHandler
import androidx.compose.material.icons.outlined.ColorLens
import androidx.compose.material.icons.outlined.DarkMode
import androidx.compose.material.icons.outlined.Opacity
import androidx.compose.material.icons.outlined.ViewDay
import androidx.compose.material.icons.automirrored.outlined.OpenInNew
import androidx.compose.material.icons.outlined.LocalCafe
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.WavingHand
import androidx.compose.material.icons.outlined.AutoDelete
import androidx.compose.material.icons.outlined.DeleteSweep
import androidx.compose.material.icons.outlined.Fullscreen
import androidx.compose.material.icons.outlined.GraphicEq
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.outlined.BugReport
import androidx.compose.material.icons.outlined.FastForward
import androidx.compose.material.icons.outlined.MusicOff
import androidx.compose.material.icons.outlined.GridView
import androidx.compose.material.icons.outlined.Headphones
import androidx.compose.material.icons.outlined.ImportExport
import androidx.compose.material.icons.outlined.Notifications
import androidx.compose.material.icons.outlined.Numbers
import androidx.compose.material.icons.outlined.Palette
import androidx.compose.material.icons.outlined.SwapVert
import androidx.compose.material.icons.outlined.Sync
import androidx.compose.material.icons.outlined.SystemUpdate
import androidx.compose.material.icons.outlined.VisibilityOff
import com.glasscast.app.ui.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.role
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.glasscast.app.data.GOOGLE_SIGN_IN
import com.glasscast.app.data.Settings
import com.glasscast.app.data.ShowSort
import com.glasscast.app.data.ThemeMode
import com.glasscast.app.data.Look
import com.glasscast.app.ui.seaglass.seaGlass
import com.glasscast.app.ui.seaglass.chromePill
import com.glasscast.app.ui.scenery.cardOnPicture
import com.glasscast.app.ui.scenery.hasPicture
import dev.chrisbanes.haze.hazeSource
import kotlinx.coroutines.launch

/**
 * Settings, as a page: the last tab, with the big title every page has.
 *
 * It was a tall sheet whose handle sat under the camera when fully open, and
 * which opened with the app's name as a header, repeating About. Now it's
 * grouped cards in the shape iOS uses: each row has a small colored
 * badge, so a setting is found by color and icon before its words are read.
 *
 * Settings is for what applies to everything. What belongs to one part of the
 * player (shake to restart, skip silence, boost voices) stays with that part.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun SettingsScreen(
    settings: Settings,
    appVersion: String,
    onCheckUpdates: () -> Unit,
    /** Where the update's tray grows from: the Check for updates row (2.4). */
    updateAnchor: MenuAnchor? = null,
    onOpenOpml: () -> Unit,
    onOpenSync: () -> Unit,
    syncConnected: Boolean,
    bottomInset: Dp,
    /** Library as it is, for Appearance's little phones. */
    library: LittleLibrary,
    /** Replays the welcome tour (2.3). */
    onShowTour: () -> Unit = {}
) {
    val theme by settings.theme.collectAsStateWithLifecycle()
    val look by settings.look.collectAsStateWithLifecycle()
    val glassLiquid by settings.glassLiquid.collectAsStateWithLifecycle()
    val dynamicColor by settings.dynamicColor.collectAsStateWithLifecycle()
    val background by settings.background.collectAsStateWithLifecycle()
    // The sky behind the pages settles the app's color, and light or dark, while it's there.
    val weatherColoring by settings.weatherColoring.collectAsStateWithLifecycle()
    val skied = background == com.glasscast.app.data.Background.WEATHER
    val customColorOn by settings.customColorOn.collectAsStateWithLifecycle()
    val customColor by settings.customColor.collectAsStateWithLifecycle()
    val adaptiveTabBar by settings.adaptiveTabBar.collectAsStateWithLifecycle()
    val amoledBlack by settings.amoledBlack.collectAsStateWithLifecycle()
    val hapticsOn by settings.haptics.collectAsStateWithLifecycle()
    val hapticStrength by settings.hapticStrength.collectAsStateWithLifecycle()
    var pickerOpen by remember { mutableStateOf(false) }
    val haptics = rememberHaptics()
    val skipSeconds by settings.skipSeconds.collectAsStateWithLifecycle()
    val headphoneSkip by settings.headphoneSkip.collectAsStateWithLifecycle()
    val showSort by settings.showSort.collectAsStateWithLifecycle()
    val gridSize by settings.gridSize.collectAsStateWithLifecycle()
    val unplayedCounts by settings.unplayedCounts.collectAsStateWithLifecycle()
    val skipAds by settings.skipAds.collectAsStateWithLifecycle()
    val skipIntros by settings.skipIntros.collectAsStateWithLifecycle()
    val waveLine by settings.waveLine.collectAsStateWithLifecycle()
    val simplePlayer by settings.simplePlayer.collectAsStateWithLifecycle()
    val simpleMenu by settings.simpleMenu.collectAsStateWithLifecycle()
    val fullCover by settings.fullCover.collectAsStateWithLifecycle()
    val keepPlayed by settings.keepPlayed.collectAsStateWithLifecycle()
    val keepDownloads by settings.keepDownloads.collectAsStateWithLifecycle()
    val newEpisodes by settings.newEpisodeNotifications.collectAsStateWithLifecycle()
    val hiddenFromDiscover by settings.discoverHidden.collectAsStateWithLifecycle()
    val hiddenInfo by settings.discoverHiddenInfo.collectAsStateWithLifecycle()
    val crashReport by com.glasscast.app.data.CrashLog.report.collectAsStateWithLifecycle()

    val context = androidx.compose.ui.platform.LocalContext.current
    val clearScope = rememberCoroutineScope()
    var notificationsAllowed by remember {
        mutableStateOf(com.glasscast.app.background.NewEpisodeNotifier.canPost(context))
    }
    val askPermission = androidx.activity.compose.rememberLauncherForActivityResult(
        androidx.activity.result.contract.ActivityResultContracts.RequestPermission()
    ) { granted -> notificationsAllowed = granted }
    fun askForNotifications() {
        if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.TIRAMISU) {
            askPermission.launch(android.Manifest.permission.POST_NOTIFICATIONS)
        }
    }

    // Liquid Glass: Settings is a grouped page, gray by day with white cards.
    val liquid = com.glasscast.app.ui.liquid.LocalLiquid.current
    val pageGround = liquid?.grouped ?: MaterialTheme.colorScheme.background
    val pictured = hasPicture()

    // Pages (2.5): a short list of what there is to set, each opening a page
    // of its own, the way iOS Settings does, instead of every setting on one
    // long page. Back leaves a page for the list.
    var page by rememberSaveable { mutableStateOf(SettingsPage.MAIN) }
    val open: (SettingsPage) -> Unit = { page = it }
    val back: () -> Unit = { page = page.parent ?: SettingsPage.MAIN }
    BackHandler(enabled = page != SettingsPage.MAIN) { back() }
    val app = context.applicationContext as com.glasscast.app.GlassCastApp
    val transcriptService by settings.transcriptService.collectAsStateWithLifecycle()
    val secretNames by app.secrets.names.collectAsStateWithLifecycle()

    @Composable
    fun Page(title: String, onBack: (() -> Unit)?, backTo: String = tr("Settings"), content: @Composable ColumnScope.() -> Unit) =
        SettingsPageFrame(title, onBack, backTo, pageGround, liquid != null && !pictured, bottomInset, content)

    AnimatedContent(
        targetState = page,
        transitionSpec = {
            // GlassPlay's push and pop: a page arrives from the right over
            // the list, which drifts a little left; Back reverses it.
            val push = targetState.depth > initialState.depth
            val enter = slideInHorizontally(settingsPageSpring()) { w -> if (push) w / 3 else -w / 6 } +
                fadeIn(tween(240, delayMillis = 40))
            val exit = slideOutHorizontally(settingsPageSpring()) { w -> if (push) -w / 6 else w / 3 } +
                fadeOut(tween(180))
            (enter togetherWith exit).apply { targetContentZIndex = if (push) 1f else -1f }
        },
        modifier = Modifier.fillMaxSize(),
        label = "settingsPage"
    ) { shown ->
        when (shown) {
            SettingsPage.MAIN -> Page(tr("Settings"), null) {
                if (GOOGLE_SIGN_IN) AccountCard()
                SettingsGroup(null) {
                    SettingsNav(
                        Icons.Outlined.Palette, Badge.Blue, tr("Appearance"),
                        value = when (look) {
                            Look.ORIGINAL -> tr("Original")
                            Look.SEA_GLASS -> tr("Sea Glass")
                            Look.LIQUID_GLASS -> tr("Material Glass")
                        }
                    ) { open(SettingsPage.APPEARANCE) }
                    GroupDivider()
                    SettingsNav(Icons.Outlined.PlayCircle, Badge.Orange, tr("Playback")) { open(SettingsPage.PLAYBACK) }
                    GroupDivider()
                    SettingsNav(
                        Icons.Outlined.Subtitles, Badge.Teal, tr("Transcripts"),
                        value = transcriptService?.takeIf { com.glasscast.app.data.SecretStore.keyFor(it) in secretNames }?.label ?: tr("Off")
                    ) { open(SettingsPage.TRANSCRIPTS) }
                    GroupDivider()
                    SettingsNav(Icons.Outlined.Download, Badge.Green, tr("Downloads")) { open(SettingsPage.DOWNLOADS) }
                }
                SettingsGroup(null) {
                    SettingsNav(Icons.Outlined.Podcasts, Badge.Purple, tr("Library")) { open(SettingsPage.LIBRARY) }
                    GroupDivider()
                    SettingsNav(
                        Icons.Outlined.Notifications, Badge.Red, tr("Notifications"),
                        value = if (newEpisodes) tr("On") else tr("Off")
                    ) { open(SettingsPage.NOTIFICATIONS) }
                    GroupDivider()
                    SettingsNav(
                        Icons.Outlined.Sync, Badge.Indigo, tr("Sync & Backup"),
                        value = if (syncConnected) "gPodder" else null
                    ) { open(SettingsPage.SYNC) }
                }
                SettingsGroup(null) {
                    SettingsNav(Icons.Outlined.Info, Badge.Gray, tr("About"), value = appVersion) { open(SettingsPage.ABOUT) }
                    GroupDivider()
                        GroupRow(
                            icon = Icons.Outlined.LocalCafe,
                            color = Badge.Yellow,
                            glyph = ChromeInk,
                            label = tr("Buy Me a Coffee"),
                            onClick = {
                                runCatching {
                                    context.startActivity(
                                        android.content.Intent(
                                            android.content.Intent.ACTION_VIEW,
                                            android.net.Uri.parse(BUY_ME_A_COFFEE)
                                        ).addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)
                                    )
                                }
                            },
                            trailing = {
                                Icon(
                                    Icons.AutoMirrored.Outlined.OpenInNew,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        )
                        // Only there after a crash (or a hang the system ended), and
                        // gone once sent. Sharing is the only way it leaves the device.
                        crashReport?.let { report ->
                            GroupDivider()
                            GroupRow(
                                icon = Icons.Outlined.BugReport,
                                color = Badge.Orange,
                                label = tr("Crash Report"),
                                onClick = {
                                    val send = android.content.Intent(android.content.Intent.ACTION_SEND)
                                        .setType("text/plain")
                                        .putExtra(android.content.Intent.EXTRA_SUBJECT, "GlassCast crash")
                                        .putExtra(android.content.Intent.EXTRA_TEXT, report)
                                    runCatching {
                                        context.startActivity(
                                            android.content.Intent.createChooser(send, null)
                                                .addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)
                                        )
                                        val app = context.applicationContext
                                        clearScope.launch(kotlinx.coroutines.Dispatchers.IO) {
                                            com.glasscast.app.data.CrashLog.clear(app)
                                        }
                                    }
                                },
                                trailing = {
                                    Text(
                                        text = tr("Send"),
                                        style = MaterialTheme.typography.labelLarge,
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                }
                            )
                        }
                }
            }

            SettingsPage.APPEARANCE -> Page(tr("Appearance"), back) {
                    SettingsGroup(null) {
                        // The look first: Original, Sea Glass or Material Glass, each
                        // as a little phone with the app in it as it is now
                        // (LittlePhone), then the brightness in whichever was picked.
                        // One phone at a time, once the page has come in.
                        var phones by remember { mutableIntStateOf(0) }
                        val phoneContext = androidx.compose.ui.platform.LocalContext.current.applicationContext
                        LaunchedEffect(Unit) {
                            // (Sea Glass's has its type to read first.)
                            kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) { com.glasscast.app.ui.theme.SeaFaces.ready(phoneContext) }
                            kotlinx.coroutines.delay(260)
                            repeat(Look.entries.size + 4) {
                                androidx.compose.runtime.withFrameNanos {}
                                phones++
                            }
                        }
                        val chosenDark = when (theme) {
                            ThemeMode.SYSTEM -> androidx.compose.foundation.isSystemInDarkTheme()
                            ThemeMode.LIGHT -> false
                            ThemeMode.DARK -> true
                        }
                        Row(
                            Modifier
                                .fillMaxWidth()
                                .padding(start = 8.dp, end = 8.dp, top = 10.dp, bottom = 4.dp),
                            horizontalArrangement = Arrangement.spacedBy(2.dp)
                        ) {
                            Look.entries.forEach { option ->
                                LookTile(
                                    look = option,
                                    label = when (option) {
                                        Look.ORIGINAL -> tr("Original")
                                        Look.SEA_GLASS -> tr("Sea Glass")
                                        Look.LIQUID_GLASS -> tr("Material Glass")
                                    },
                                    selected = option == look,
                                    dark = chosenDark,
                                    library = library,
                                    ready = phones > option.ordinal,
                                    modifier = Modifier.weight(1f),
                                    onClick = {
                                        if (option == Look.SEA_GLASS) {
                                            clearScope.launch(kotlinx.coroutines.Dispatchers.Default) {
                                                com.glasscast.app.ui.seaglass.GlassBody.warm()
                                            }
                                        }
                                        if (option == Look.LIQUID_GLASS) {
                                            clearScope.launch(kotlinx.coroutines.Dispatchers.Default) {
                                                com.glasscast.app.ui.liquid.MeltShader.warm()
                                            }
                                        }
                                        settings.setLook(option)
                                    }
                                )
                            }
                        }
                        // Its edge comes frosted or liquid (GlassFinish).
                        if (look == Look.LIQUID_GLASS) {
                            GroupDivider()
                            GroupRow(
                                icon = Icons.Outlined.Opacity,
                                color = Badge.Indigo,
                                label = tr("Glass"),
                                trailing = {
                                    Segmented(
                                        options = listOf(
                                            SegmentOption(tr("Frosted")),
                                            SegmentOption(tr("Liquid"))
                                        ),
                                        selected = if (glassLiquid) 1 else 0,
                                        onSelect = { settings.setGlassLiquid(it == 1) }
                                    )
                                }
                            )
                        }
                        GroupDivider()
                        // With the weather behind the pages it's light or dark by the sky, and this waits.
                        val bySky = skied && hasPicture()
                        Row(
                            Modifier
                                .fillMaxWidth()
                                .padding(start = 8.dp, end = 8.dp, top = 10.dp, bottom = 12.dp)
                                .graphicsLayer { alpha = if (bySky) 0.42f else 1f },
                            horizontalArrangement = Arrangement.spacedBy(2.dp)
                        ) {
                            ThemeMode.entries.forEach { mode ->
                                ThemeTile(
                                    mode = mode,
                                    look = look,
                                    library = library,
                                    ready = { phones > Look.entries.size + it },
                                    label = when (mode) {
                                        ThemeMode.SYSTEM -> tr("System")
                                        ThemeMode.LIGHT -> tr("Light")
                                        ThemeMode.DARK -> tr("Dark")
                                    },
                                    selected = mode == theme,
                                    modifier = Modifier.weight(1f),
                                    onClick = { settings.setTheme(mode) }
                                )
                            }
                        }
                        if (bySky) Text(
                            text = tr("Set by the weather"),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.align(Alignment.CenterHorizontally).padding(bottom = 12.dp)
                        )
                        GroupDivider()
                        // What's behind the pages (2.7), a page of its own: there's a lot to look at.
                        SettingsNav(Icons.Outlined.Wallpaper, Badge.Green, tr("Background"), value = nameOf(background)) { open(SettingsPage.BACKGROUND) }
                        GroupDivider()
                        AppIconRow()
                        GroupDivider()
                        GroupSwitch(
                            icon = Icons.Outlined.Palette,
                            color = Badge.Purple,
                            label = tr("Dynamic Color"),
                            checked = dynamicColor && !(skied && weatherColoring),
                            onChange = { on ->
                                if (on) settings.setWeatherColoring(false)
                                settings.setDynamicColor(on)
                            }
                        )
                        GroupDivider()
                        GroupSwitch(
                            icon = Icons.Outlined.ViewDay,
                            color = Badge.Indigo,
                            label = tr("Adaptive Tab Bar"),
                            checked = adaptiveTabBar,
                            onChange = settings::setAdaptiveTabBar
                        )
                        // Pure black behind dark mode, for OLED screens (2.5).
                        GroupDivider()
                        GroupSwitch(
                            icon = Icons.Outlined.DarkMode,
                            color = Badge.Gray,
                            label = tr("AMOLED Black"),
                            // It's dark mode's page, so there's nothing for it to do in light
                            // mode, or behind the weather, where the sky is the page.
                            enabled = !bySky && theme != ThemeMode.LIGHT,
                            checked = amoledBlack,
                            onChange = settings::setAmoledBlack
                        )
                        // Last: a color of its own, once the rest is settled.
                        GroupDivider()
                        // The row opens the picker; the switch turns the color on and
                        // off without picking again.
                        val swatch = Color(customColor)
                        GroupRow(
                            icon = Icons.Outlined.ColorLens,
                            color = Badge.Pink,
                            label = tr("Custom Color"),
                            onClick = { pickerOpen = true },
                            trailing = {
                                Box(
                                    Modifier
                                        .size(26.dp)
                                        .clip(CircleShape)
                                        .background(swatch)
                                        .border(1.dp, MaterialTheme.colorScheme.onSurface.copy(alpha = 0.12f), CircleShape)
                                )
                                Spacer(Modifier.width(12.dp))
                                AppSwitch(
                                    checked = customColorOn && !(skied && weatherColoring),
                                    onCheckedChange = { on ->
                                        haptics.play(if (on) Haptic.ToggleOn else Haptic.ToggleOff)
                                        if (on) settings.setWeatherColoring(false)
                                        settings.setCustomColorOn(on)
                                    }
                                )
                            }
                        )
                    }
                    // How the player looks (2.3).
                    SettingsGroup(tr("Player")) {
                        GroupSwitch(
                            icon = Icons.Outlined.PlayCircle,
                            color = Badge.Purple,
                            label = tr("Simple Player"),
                            checked = simplePlayer,
                            onChange = settings::setSimplePlayer
                        )
                        GroupDivider()
                        GroupSwitch(
                            icon = Icons.Outlined.TouchApp,
                            color = Badge.Orange,
                            label = tr("Simple Menu"),
                            checked = simpleMenu,
                            onChange = settings::setSimpleMenu
                        )
                        GroupDivider()
                        GroupSwitch(
                            icon = Icons.Outlined.GraphicEq,
                            color = Badge.Teal,
                            label = tr("Wave Line"),
                            checked = waveLine,
                            onChange = settings::setWaveLine
                        )
                        GroupDivider()
                        GroupSwitch(
                            icon = Icons.Outlined.Fullscreen,
                            color = Badge.Indigo,
                            label = tr("Full-Screen Cover"),
                            checked = fullCover,
                            onChange = settings::setFullCover
                        )
                    }
                    // Haptics (2.6.5): off, or as hard as this phone needs.
                    // Some motors play the same tick far softer than others.
                    SettingsGroup(tr("Haptics")) {
                        GroupSwitch(
                            icon = Icons.Outlined.Vibration,
                            color = Badge.Orange,
                            label = tr("Haptics"),
                            checked = hapticsOn,
                            onChange = settings::setHaptics
                        )
                        if (hapticsOn) {
                            GroupDivider()
                            GroupRow(
                                icon = Icons.Outlined.GraphicEq,
                                color = Badge.Red,
                                label = tr("Strength"),
                                trailing = {
                                    Segmented(
                                        options = listOf(
                                            SegmentOption(tr("Soft")),
                                            SegmentOption(tr("Medium")),
                                            SegmentOption(tr("Strong"))
                                        ),
                                        selected = hapticStrength.ordinal,
                                        onSelect = {
                                            settings.setHapticStrength(com.glasscast.app.data.HapticStrength.entries[it])
                                            // Felt at the new strength straight away.
                                            haptics.play(Haptic.Select)
                                        }
                                    )
                                }
                            )
                        }
                    }

            }

            SettingsPage.BACKGROUND -> Page(tr("Background"), back, backTo = tr("Appearance")) { BackgroundPage(settings, look) }

            SettingsPage.PLAYBACK -> Page(tr("Playback"), back) {
                    SettingsGroup(null) {
                        GroupRow(
                            icon = skipForwardIcon(skipSeconds),
                            color = Badge.Orange,
                            label = tr("Skip Buttons"),
                            trailing = {
                                Segmented(
                                    options = listOf(
                                        SegmentOption(tr("{0}s", 15), skipBackIcon(15)),
                                        SegmentOption(tr("{0}s", 30), skipBackIcon(30))
                                    ),
                                    selected = if (skipSeconds == 15) 0 else 1,
                                    onSelect = { settings.setSkipSeconds(if (it == 0) 15 else 30) }
                                )
                            }
                        )
                        GroupDivider()
                        GroupRow(
                            icon = Icons.Outlined.Headphones,
                            color = Badge.Teal,
                            label = tr("Headphone Buttons"),
                            trailing = {
                                Segmented(
                                    options = listOf(
                                        SegmentOption(tr("Skip"), skipForwardIcon(skipSeconds)),
                                        SegmentOption(tr("Next"), Icons.Filled.SkipNext)
                                    ),
                                    selected = if (headphoneSkip) 0 else 1,
                                    onSelect = { settings.setHeadphoneSkip(it == 0) }
                                )
                            }
                        )
                        GroupDivider()
                        // Also in the player's sound menu. Here with what it has done so far.
                        GroupSwitch(
                            icon = Icons.Outlined.FastForward,
                            color = Badge.Pink,
                            label = tr("Skip Ads"),
                            checked = skipAds,
                            onChange = settings::setSkipAds
                        )
                        AnimatedVisibility(visible = skipAds) { SkipAdsStatus() }
                        GroupDivider()
                        // The show's theme at either end (2.6), from the same fingerprints.
                        GroupSwitch(
                            icon = Icons.Outlined.MusicOff,
                            color = Badge.Purple,
                            label = tr("Skip Intros & Outros"),
                            checked = skipIntros,
                            onChange = settings::setSkipIntros
                        )
                    }

            }

            SettingsPage.TRANSCRIPTS -> Page(tr("Transcripts"), back) {
                TranscriptSettings(title = null)
            }

            SettingsPage.DOWNLOADS -> Page(tr("Downloads"), back) {
                    // Deleting downloads by themselves (2.3; DownloadCleanup).
                    SettingsGroup(null) {
                        GroupRow(icon = Icons.Outlined.DeleteSweep, color = Badge.Red, label = tr("Delete Played Downloads"))
                        FlowRow(
                            Modifier
                                .fillMaxWidth()
                                .padding(start = labelStart(), end = 16.dp, bottom = 14.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            keepPlayedOptions().forEach { (keep, label) ->
                                Pill(label = label, active = keepPlayed == keep, onClick = { settings.setKeepPlayed(keep) })
                            }
                        }
                        GroupDivider()
                        GroupRow(icon = Icons.Outlined.AutoDelete, color = Badge.Orange, label = tr("Delete Old Downloads"))
                        FlowRow(
                            Modifier
                                .fillMaxWidth()
                                .padding(start = labelStart(), end = 16.dp, bottom = 14.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            keepDownloadsOptions().forEach { (keep, label) ->
                                Pill(label = label, active = keepDownloads == keep, onClick = { settings.setKeepDownloads(keep) })
                            }
                        }
                    }

            }

            SettingsPage.LIBRARY -> Page(tr("Library"), back) {
                    SettingsGroup(null) {
                        GroupRow(icon = Icons.Outlined.SwapVert, color = Badge.Indigo, label = tr("Show Order"))
                        FlowRow(
                            Modifier
                                .fillMaxWidth()
                                .padding(start = labelStart(), end = 16.dp, bottom = 14.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Pill(
                                label = tr("Recently updated"),
                                active = showSort == ShowSort.RECENTLY_UPDATED,
                                onClick = { settings.setShowSort(ShowSort.RECENTLY_UPDATED) }
                            )
                            Pill(
                                label = tr("Recently played"),
                                active = showSort == ShowSort.RECENTLY_PLAYED,
                                onClick = { settings.setShowSort(ShowSort.RECENTLY_PLAYED) }
                            )
                            Pill(
                                label = tr("A to Z"),
                                active = showSort == ShowSort.A_TO_Z,
                                onClick = { settings.setShowSort(ShowSort.A_TO_Z) }
                            )
                        }
                        GroupDivider()
                        // Also a pinch on the grid itself.
                        GroupRow(
                            icon = Icons.Outlined.GridView,
                            color = Badge.Purple,
                            label = tr("Grid Size"),
                            trailing = {
                                Segmented(
                                    options = listOf(
                                        SegmentOption(tr("Large")),
                                        SegmentOption(tr("Small"))
                                    ),
                                    selected = if (gridSize == com.glasscast.app.data.GridSize.SMALL) 1 else 0,
                                    onSelect = {
                                        settings.setGridSize(
                                            if (it == 1) com.glasscast.app.data.GridSize.SMALL else com.glasscast.app.data.GridSize.LARGE
                                        )
                                    }
                                )
                            }
                        )
                        GroupDivider()
                        GroupSwitch(
                            icon = Icons.Outlined.Numbers,
                            color = Badge.Red,
                            label = tr("Unplayed Counts"),
                            checked = unplayedCounts,
                            onChange = settings::setUnplayedCounts
                        )
                    }
                    if (hiddenFromDiscover.isNotEmpty()) {
                        var hiddenOpen by remember { mutableStateOf(false) }
                        SettingsGroup(tr("Discover")) {
                            GroupRow(
                                icon = Icons.Outlined.VisibilityOff,
                                color = Badge.Pink,
                                label = if (hiddenFromDiscover.size == 1) tr("{0} show marked not interested", 1)
                                else tr("{0} shows marked not interested", hiddenFromDiscover.size),
                                onClick = { hiddenOpen = !hiddenOpen },
                                trailing = {
                                    Icon(
                                        imageVector = if (hiddenOpen) Icons.Filled.KeyboardArrowUp else Icons.Filled.KeyboardArrowDown,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            )
                            AnimatedVisibility(visible = hiddenOpen) {
                                Column(Modifier.padding(start = labelStart(), end = 16.dp, bottom = 10.dp)) {
                                    hiddenFromDiscover.sortedBy { (hiddenInfo[it]?.title ?: it).lowercase() }.forEach { url ->
                                        val info = hiddenInfo[url]
                                        Row(
                                            Modifier
                                                .fillMaxWidth()
                                                .padding(vertical = 6.dp),
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            if (info != null && info.artworkUrl.isNotBlank()) {
                                                Artwork(url = info.artworkUrl, sizeDp = 36.dp, corner = 9.dp)
                                                Spacer(Modifier.width(12.dp))
                                            }
                                            Text(
                                                text = info?.title?.takeIf { it.isNotBlank() }
                                                    ?: (android.net.Uri.parse(url).host ?: url),
                                                style = MaterialTheme.typography.bodyMedium,
                                                color = MaterialTheme.colorScheme.onSurface,
                                                maxLines = 2,
                                                overflow = TextOverflow.Ellipsis,
                                                modifier = Modifier.weight(1f)
                                            )
                                            Spacer(Modifier.width(12.dp))
                                            Text(
                                                text = tr("Show again"),
                                                style = MaterialTheme.typography.labelLarge,
                                                color = MaterialTheme.colorScheme.primary,
                                                modifier = Modifier
                                                    .clip(RoundedCornerShape(12.dp))
                                                    .clickable { settings.unhideFromDiscover(url) }
                                                    .padding(horizontal = 8.dp, vertical = 6.dp)
                                            )
                                        }
                                    }
                                    if (hiddenFromDiscover.size > 1) {
                                        Text(
                                            text = tr("Show all again"),
                                            style = MaterialTheme.typography.labelLarge,
                                            color = MaterialTheme.colorScheme.primary,
                                            modifier = Modifier
                                                .padding(top = 4.dp)
                                                .clip(RoundedCornerShape(12.dp))
                                                .clickable {
                                                    settings.clearDiscoverHidden()
                                                    hiddenOpen = false
                                                }
                                                .padding(vertical = 8.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }

            }

            SettingsPage.NOTIFICATIONS -> Page(tr("Notifications"), back) {
                    SettingsGroup(null) {
                        GroupSwitch(
                            icon = Icons.Outlined.Notifications,
                            color = Badge.Red,
                            label = tr("New Episodes"),
                            checked = newEpisodes,
                            onChange = { on ->
                                settings.setNewEpisodeNotifications(on)
                                if (on && !notificationsAllowed) askForNotifications()
                            }
                        )
                        if (newEpisodes && !notificationsAllowed) {
                            Text(
                                text = tr("Notifications are blocked — tap to allow"),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.error,
                                modifier = Modifier
                                    .padding(start = labelStart(), end = 16.dp, bottom = 12.dp)
                                    .clickable { askForNotifications() }
                            )
                        }
                    }
                    // Show by show (2.5): all of them, or just the ones kept on.
                    if (newEpisodes) ShowNotifications(settings)

            }

            SettingsPage.SYNC -> Page(tr("Sync & Backup"), back) {
                SettingsGroup(tr("Sync")) {
                        GroupRow(
                            icon = Icons.Outlined.ImportExport,
                            color = Badge.Green,
                            label = tr("Import / Export OPML"),
                            onClick = onOpenOpml,
                            trailing = { Chevron() }
                        )
                        GroupDivider()
                        GroupRow(
                            icon = Icons.Outlined.Sync,
                            color = Badge.Blue,
                            label = tr("gPodder Sync"),
                            onClick = onOpenSync,
                            trailing = {
                                if (syncConnected) {
                                    Text(
                                        text = tr("On"),
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    Spacer(Modifier.width(4.dp))
                                }
                                Chevron()
                            }
                        )
                }
                BackupGroup()
            }

            SettingsPage.ABOUT -> Page(tr("About"), back) {
                    SettingsGroup(null) {
                        GroupRow(
                            icon = Icons.Outlined.WavingHand,
                            color = Badge.Purple,
                            label = tr("Welcome Tour"),
                            onClick = onShowTour,
                            trailing = { Chevron() }
                        )
                        GroupDivider()
                        GroupRow(
                            icon = Icons.Outlined.SystemUpdate,
                            color = Badge.Green,
                            label = tr("Check for Updates"),
                            onClick = onCheckUpdates,
                            modifier = if (updateAnchor != null) Modifier.menuAnchor(updateAnchor, 0.dp) else Modifier,
                            trailing = {
                                Text(
                                    text = appVersion,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        )
                    }
            }
        }
    }

    if (pickerOpen) {
        ColorPickerSheet(
            initial = customColor,
            onPick = { argb ->
                settings.setCustomColor(argb)
                settings.setCustomColorOn(true)
            },
            onDismiss = { pickerOpen = false }
        )
    }

}

// ------------------------------------------------------------------ pages

/** Settings' pages (2.5): the list of what there is to set, and a page for each. Back goes to [parent]. */
private enum class SettingsPage(val parent: SettingsPage?) {
    MAIN(null),
    APPEARANCE(MAIN),
    BACKGROUND(APPEARANCE),
    PLAYBACK(MAIN),
    TRANSCRIPTS(MAIN),
    DOWNLOADS(MAIN),
    LIBRARY(MAIN),
    NOTIFICATIONS(MAIN),
    SYNC(MAIN),
    ABOUT(MAIN);

    val depth: Int get() = parent?.let { it.depth + 1 } ?: 0
}

private fun <T> settingsPageSpring() = spring<T>(dampingRatio = 0.92f, stiffness = 380f)

/**
 * One page of Settings: its big title, which hands over to a small one in the
 * bar as the page scrolls, and on every page but the first, a way back in
 * the bar's corner, named for where it goes.
 */
@Composable
private fun SettingsPageFrame(
    title: String,
    onBack: (() -> Unit)?,
    backTo: String,
    pageGround: Color,
    opaque: Boolean,
    bottomInset: Dp,
    content: @Composable ColumnScope.() -> Unit
) {
    val scroll = rememberScrollState()
    val collapse = rememberTitleCollapse({ 0 }, { scroll.value })
    // Its tab tapped again: back to the list of settings, or up to the top of it.
    OnTabAgain(scroll, leave = { (onBack != null).also { if (it) onBack?.invoke() } })
    val scrolled by remember { derivedStateOf { scroll.value > 0 } }
    val liquid = com.glasscast.app.ui.liquid.LocalLiquid.current
    // The way back and the small title are glass over the page, so they need the page to look through to.
    val pageGlass = com.glasscast.app.ui.liquid.rememberPageBackdrop(pageGround)
    val pageHaze = rememberPageHaze()
    Box(
        Modifier
            .fillMaxSize()
            .then(if (opaque) Modifier.background(pageGround) else Modifier)
    ) {
        Column(
            Modifier
                .fillMaxSize()
                .hazeSource(pageHaze)
                .liquidBackdrop(pageGlass)
                .verticalScroll(scroll)
                .padding(horizontal = 20.dp)
                .padding(bottom = bottomInset + 24.dp)
                .widthIn(max = 720.dp)
                .align(Alignment.TopCenter)
        ) {
            Spacer(Modifier.statusBarsPadding().height(PageTitleTop))
            Text(
                text = title,
                style = MaterialTheme.typography.displaySmall,
                color = MaterialTheme.colorScheme.onBackground,
                modifier = Modifier.bigTitleFade { collapse.value }
            )
            content()
        }

        TopGlassFade(
            hazeState = pageHaze,
            pageColor = pageGround,
            modifier = Modifier.align(Alignment.TopCenter),
            active = scrolled
        )

        // The bar: the way back, and the small title once the big one has gone.
        Row(
            Modifier
                .fillMaxWidth()
                .statusBarsPadding()
                .height(60.dp)
                .padding(horizontal = 14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (onBack != null) {
                SettingsBackPill(backTo, onBack, pageGlass)
                Spacer(Modifier.width(8.dp))
            }
            TitlePill(title, collapse, pageGlass)
        }
    }
}

/** Back to the list: a chevron and "Settings", in the bar's pill (glass over the page in Material Glass). */
@Composable
private fun SettingsBackPill(to: String, onBack: () -> Unit, page: com.glasscast.app.ui.liquid.LiquidBackdrop?) {
    val liquid = com.glasscast.app.ui.liquid.LocalLiquid.current
    val tint = liquid?.tones?.onContainer ?: MaterialTheme.colorScheme.onSurface
    Row(
        Modifier
            .then(
                if (liquid != null) Modifier.liquidGlass(page, com.glasscast.app.ui.liquid.LiquidMaterial.regular(liquid.tones), dark = liquid.dark)
                else Modifier.chromePill(MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.94f), seed = 13)
            )
            .clip(RoundedCornerShape(percent = 50))
            .clickable(onClick = onBack)
            .padding(start = 8.dp, end = 16.dp, top = 9.dp, bottom = 9.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(Icons.Rounded.ChevronLeft, contentDescription = null, tint = tint, modifier = Modifier.size(24.dp))
        Text(text = to, style = MaterialTheme.typography.titleMedium, color = tint)
    }
}

/** A row on the first page: what it opens, with its current value on the right where that helps. */
@Composable
private fun SettingsNav(icon: ImageVector, color: Color, label: String, value: String? = null, onClick: () -> Unit) {
    GroupRow(
        icon = icon,
        color = color,
        label = label,
        onClick = onClick,
        trailing = {
            if (value != null) {
                Text(
                    text = value,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1
                )
                Spacer(Modifier.width(4.dp))
            }
            Chevron()
        }
    )
}

// ------------------------------------------------------------------ the parts

/** The badge colors: Apple's system palette, which reads in light and dark alike. */
/** Jonathan's Buy Me a Coffee page, from Settings > About. */
internal const val BUY_ME_A_COFFEE = "https://buymeacoffee.com/theglassmaker"

/**
 * Under Skip ads: how many downloaded episodes it has listened through, the
 * ads it found in them, and how many downloads are still waiting their turn.
 */
@Composable
private fun SkipAdsStatus() {
    val app = androidx.compose.ui.platform.LocalContext.current.applicationContext as com.glasscast.app.GlassCastApp
    val records by app.adPrints.records.collectAsStateWithLifecycle()
    val downloads by app.downloads.entries.collectAsStateWithLifecycle()
    val waiting = downloads.values.count {
        it.state == com.glasscast.app.data.DownloadState.DONE && it.guid !in records
    }
    val checked = records.size
    val ads = records.values.sumOf { it.ads.size }
    val text = if (checked == 0 && waiting == 0) {
        tr("No downloaded episodes")
    } else {
        listOfNotNull(
            if (checked == 1) tr("1 episode checked") else tr("{0} episodes checked", checked),
            if (ads == 1) tr("1 ad found") else tr("{0} ads found", ads),
            if (waiting > 0) tr("{0} waiting", waiting) else null
        ).joinToString(" · ")
    }
    Text(
        text = text,
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(start = labelStart(), end = 16.dp, bottom = 12.dp)
    )
}

internal object Badge {
    val Yellow = Color(0xFFFFCC00)
    val Orange = Color(0xFFFF9500)
    val Pink = Color(0xFFFF2D55)
    val Indigo = Color(0xFF5856D6)
    val Blue = Color(0xFF0A84FF)
    val Teal = Color(0xFF30B0C7)
    val Green = Color(0xFF34C759)
    val Purple = Color(0xFFAF52DE)
    val Red = Color(0xFFFF3B30)
    /** Apple's General and About: the gray of settings that are about the app itself. */
    val Gray = Color(0xFF8E8E93)
}

@Composable
internal fun IconBadge(icon: ImageVector, color: Color, size: Dp = 32.dp, glyph: Color = Color.White) {
    // Sea Glass: each badge is a small pebble of glass in its color, so a
    // setting is still found by color first.
    val tokens = com.glasscast.app.ui.seaglass.LocalSea.current
    if (tokens != null) {
        val pigment = com.glasscast.app.ui.seaglass.rememberPigment(color, tokens.dark)
        com.glasscast.app.ui.seaglass.GlassSurface(
            pigment = pigment,
            dark = tokens.dark,
            recipe = com.glasscast.app.ui.seaglass.GlassRecipe.Pebble,
            seed = icon.name.hashCode(),
            corner = 0.62f,
            modifier = Modifier.size(size)
        ) {
            Icon(icon, contentDescription = null, tint = pigment.ink, modifier = Modifier.size(size * 0.56f))
        }
        return
    }
    // Material Glass: a round of the same hue in the look's own tones, so
    // color still finds the setting but the page stays one family.
    val liquid = com.glasscast.app.ui.liquid.LocalLiquid.current
    if (liquid != null) {
        val t = remember(color, liquid.dark) { com.glasscast.app.ui.liquid.glassTones(color, liquid.dark) }
        Box(
            Modifier.size(size + 4.dp).tonePiece(t.container, light = 0.45f),
            contentAlignment = Alignment.Center
        ) {
            Icon(icon, contentDescription = null, tint = t.onContainer, modifier = Modifier.size(size * 0.62f))
        }
        return
    }
    // Original: a flat round of the color itself.
    Box(
        Modifier.size(size + 4.dp).clip(CircleShape).background(color),
        contentAlignment = Alignment.Center
    ) {
        Icon(icon, contentDescription = null, tint = glyph, modifier = Modifier.size(size * 0.6f))
    }
}

/** Where a row's label starts, for what's under it to start there too. */
@Composable
internal fun labelStart(): Dp = if (inGroups()) 66.dp else 62.dp

/** A titled card of rows. */
@Composable
internal fun SettingsGroup(
    title: String?,
    content: @Composable ColumnScope.() -> Unit
) {
    if (title != null) {
        Caption(title, Modifier.padding(start = 14.dp, top = 22.dp, bottom = 8.dp))
    } else {
        Spacer(Modifier.height(16.dp))
    }
    val tokens = com.glasscast.app.ui.seaglass.LocalSea.current
    val grouped = inGroups()
    val cut = grouped && hasPicture()
    Box(
        Modifier
            .fillMaxWidth()
            // Drawn by itself first, so the gaps between its rows can be cut out of it ([GroupDivider]).
            .graphicsLayer {
                compositingStrategy = if (cut) androidx.compose.ui.graphics.CompositingStrategy.Offscreen else androidx.compose.ui.graphics.CompositingStrategy.Auto
            }
            .clip(RoundedCornerShape(if (grouped) 28.dp else 24.dp))
            // Sea Glass: paper cards with a hairline edge.
            .then(if (tokens != null) Modifier.border(0.75.dp, tokens.hairline, RoundedCornerShape(24.dp)) else Modifier)
    ) {
        // A layer of its own: over a picture it's drawn again as the page scrolls, and the rows aren't.
        Box(Modifier.matchParentSize().graphicsLayer {}.cardOnPicture(MaterialTheme.colorScheme.surfaceContainerHigh, solid = true))
        Column(Modifier.fillMaxWidth().graphicsLayer {}, content = content)
    }
}

/**
 * Between two rows of a group. The card comes apart there into two, a hair of
 * the page between them, their corners just rounded; with a picture behind the
 * page it's the picture that's between them. Sea Glass has a hairline,
 * starting where the labels do, so the badges stay a column.
 */
@Composable
internal fun GroupDivider() {
    if (inGroups()) {
        val page = MaterialTheme.colorScheme.background
        val blend = if (hasPicture()) androidx.compose.ui.graphics.BlendMode.Clear else androidx.compose.ui.graphics.BlendMode.SrcOver
        val cut = remember { androidx.compose.ui.graphics.Path() }
        Box(
            Modifier
                .fillMaxWidth()
                .height(3.dp)
                .drawBehind {
                    val r = 7.dp.toPx()
                    val w = size.width
                    val h = size.height
                    drawRect(page, blendMode = blend)
                    cut.reset()
                    // What rounding each of the four corners takes off.
                    for (left in listOf(true, false)) for (up in listOf(true, false)) {
                        val x = if (left) 0f else w
                        val dx = if (left) r else -r
                        val y = if (up) 0f else h
                        val dy = if (up) -r else r
                        cut.moveTo(x, y)
                        cut.lineTo(x + dx, y)
                        cut.quadraticTo(x + dx * 0.10f, y + dy * 0.10f, x, y + dy)
                        cut.close()
                    }
                    drawPath(cut, page, blendMode = blend)
                }
        )
        return
    }
    Box(
        Modifier
            .padding(start = 62.dp)
            .fillMaxWidth()
            .height(0.5.dp)
            .background(MaterialTheme.colorScheme.onSurface.copy(alpha = 0.08f))
    )
}

@Composable
internal fun GroupRow(
    icon: ImageVector,
    color: Color,
    label: String,
    glyph: Color = Color.White,
    onClick: (() -> Unit)? = null,
    trailing: (@Composable () -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    Row(
        modifier
            .fillMaxWidth()
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        IconBadge(icon, color, glyph = glyph)
        Spacer(Modifier.width(14.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.Medium,
            color = MaterialTheme.colorScheme.onSurface,
            // Beside a wide pair of choices, a long name takes a second line.
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f)
        )
        if (trailing != null) {
            Spacer(Modifier.width(10.dp))
            Row(verticalAlignment = Alignment.CenterVertically) { trailing() }
        }
    }
}

/** A row whose whole width toggles its switch. */
@Composable
internal fun GroupSwitch(
    icon: ImageVector,
    color: Color,
    label: String,
    checked: Boolean,
    /** Off for now, because of something else that's set: it dims, and its switch rests where it was. */
    enabled: Boolean = true,
    onChange: (Boolean) -> Unit
) {
    val haptics = rememberHaptics()
    val shown by animateFloatAsState(if (enabled) 1f else 0.42f, tween(220), label = "switchRow")
    GroupRow(
        icon = icon,
        color = color,
        label = label,
        onClick = if (!enabled) null else ({
            haptics.play(if (!checked) Haptic.ToggleOn else Haptic.ToggleOff)
            onChange(!checked)
        }),
        // (The switch has a feel of its own.)
        trailing = { AppSwitch(checked = checked && enabled, onCheckedChange = if (enabled) onChange else null) },
        modifier = Modifier.graphicsLayer { alpha = shown }
    )
}

@Composable
internal fun Chevron() {
    Icon(
        Icons.AutoMirrored.Filled.KeyboardArrowRight,
        contentDescription = null,
        tint = MaterialTheme.colorScheme.onSurfaceVariant
    )
}

internal data class SegmentOption(val label: String, val icon: ImageVector? = null)

/** Two or three choices as one capsule; the chosen one is filled. */
@Composable
internal fun Segmented(options: List<SegmentOption>, selected: Int, onSelect: (Int) -> Unit) {
    val haptics = rememberHaptics()
    // Sea Glass: a groove in the page, the chosen option a capsule of the
    // accent's glass resting in it.
    val tokens = com.glasscast.app.ui.seaglass.LocalSea.current
    Row(
        Modifier
            .buttonGlass(
                if (tokens != null) com.glasscast.app.ui.seaglass.quietFill(tokens)
                else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.08f),
                CircleShape, ButtonGlass.Clear
            )
            .then(if (tokens != null) Modifier.border(0.75.dp, tokens.hairline, CircleShape) else Modifier)
            .padding(3.dp)
    ) {
        options.forEachIndexed { index, option ->
            val chosen = index == selected
            val ink = when {
                tokens != null && chosen -> tokens.brand.ink
                chosen -> MaterialTheme.colorScheme.onPrimary
                else -> MaterialTheme.colorScheme.onSurface
            }
            Row(
                Modifier
                    .then(
                        if (tokens != null && chosen) {
                            Modifier.seaGlass(
                                pigment = tokens.brand,
                                recipe = com.glasscast.app.ui.seaglass.GlassRecipe.Quiet,
                                seed = 3 + index,
                                dark = tokens.dark,
                                ground = false
                            )
                        } else {
                            Modifier
                        }
                    )
                    .then(if (chosen && tokens == null) Modifier.buttonGlass(MaterialTheme.colorScheme.primary, CircleShape, ButtonGlass.Filled) else Modifier.clip(CircleShape))
                    .clickable {
                        if (!chosen) {
                            haptics.play(Haptic.Select)
                            onSelect(index)
                        }
                    }
                    .padding(horizontal = 12.dp, vertical = 7.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (option.icon != null) {
                    Icon(option.icon, contentDescription = null, tint = ink, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(5.dp))
                }
                Text(
                    text = option.label,
                    style = MaterialTheme.typography.labelLarge,
                    color = ink,
                    maxLines = 1
                )
            }
        }
    }
}

/*
 * The Appearance choices (2.0, round two). Each is a little screen in a
 * frame, the name under it, and the chosen one ringed in the accent with a
 * check. One design for every look: in the first 2.0 build each look drew
 * its own (Liquid Glass had radio buttons under narrower screens), so the
 * tiles jumped in size and style as you picked between them.
 *
 * What's on them is the app itself, made of its own pieces (LittlePhone, 2.7):
 * your Library as each look has it, with its background, its colors and what's
 * playing. The brightness tiles show the look you're in. Each look's name is
 * set in its own typeface.
 */

/** One Appearance choice: the little phone in its frame, the check when it's chosen, the name under it. */
@Composable
private fun AppearanceTile(
    label: String,
    labelStyle: androidx.compose.ui.text.TextStyle,
    selected: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
    phone: @Composable () -> Unit
) {
    val haptics = rememberHaptics()
    val accent = MaterialTheme.colorScheme.primary
    val ink = MaterialTheme.colorScheme.onSurface
    Column(
        modifier
            .clip(RoundedCornerShape(18.dp))
            .clickable {
                if (!selected) haptics.play(Haptic.Select)
                onClick()
            }
            .semantics {
                role = androidx.compose.ui.semantics.Role.RadioButton
                this.selected = selected
            }
            .padding(start = 7.dp, end = 7.dp, top = 7.dp, bottom = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Box {
            Box(
                Modifier
                    .fillMaxWidth()
                    .aspectRatio(LittlePhoneShape)
                    .border(
                        width = if (selected) 2.5.dp else 1.dp,
                        color = if (selected) accent else ink.copy(alpha = 0.12f),
                        shape = RoundedCornerShape(18.dp)
                    )
                    .padding(4.dp)
                    .clip(RoundedCornerShape(14.dp))
            ) { phone() }
            if (selected) {
                Box(
                    Modifier
                        // On the frame's corner, off the page's own buttons.
                        .align(Alignment.TopEnd)
                        .offset(x = 4.dp, y = (-4).dp)
                        .size(20.dp)
                        .clip(CircleShape)
                        .background(accent),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        Icons.Filled.Check,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onPrimary,
                        modifier = Modifier.size(12.dp)
                    )
                }
            }
        }
        Spacer(Modifier.height(8.dp))
        Text(
            text = label,
            style = labelStyle,
            color = if (selected) accent else ink,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

/** A look's name in that look's own typeface, the same whichever look you're in. */
@Composable
internal fun lookLabelStyle(look: Look, selected: Boolean): androidx.compose.ui.text.TextStyle = when (look) {
    Look.ORIGINAL -> com.glasscast.app.ui.theme.GlassType.labelLarge.copy(
        fontSize = 14.sp,
        fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium
    )
    Look.SEA_GLASS -> MaterialTheme.typography.labelLarge.copy(
        fontFamily = com.glasscast.app.ui.theme.SeaSerif,
        fontSize = 15.sp,
        fontWeight = FontWeight.Normal,
        letterSpacing = 0.sp,
        fontSynthesis = androidx.compose.ui.text.font.FontSynthesis.None
    )
    Look.LIQUID_GLASS -> MaterialTheme.typography.labelLarge.copy(
        fontFamily = com.glasscast.app.ui.theme.GlassSans,
        fontSize = 14.sp,
        fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
        letterSpacing = 0.sp
    )
}

@Composable
private fun LookTile(
    look: Look,
    label: String,
    selected: Boolean,
    /** By the Theme setting. The sky decides where it's behind this look's pages. */
    dark: Boolean,
    library: LittleLibrary,
    ready: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) = AppearanceTile(
    label = label,
    labelStyle = lookLabelStyle(look, selected),
    selected = selected,
    modifier = modifier,
    onClick = onClick
) {
    val wish = rememberWish(look, dark)
    LittlePhone(look, wish?.sky?.dark ?: dark, library, wish, Modifier.fillMaxSize(), ready)
}

@Composable
private fun ThemeTile(
    mode: ThemeMode,
    look: Look,
    label: String,
    selected: Boolean,
    library: LittleLibrary,
    /** Whether the [n]th of these tiles' phones may be set out yet; System has two. */
    ready: (n: Int) -> Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) = AppearanceTile(
    label = label,
    labelStyle = MaterialTheme.typography.labelLarge.copy(
        fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium
    ),
    selected = selected,
    modifier = modifier,
    onClick = onClick
) {
    // The weather settles light or dark by itself, so there's no sky in these.
    @Composable
    fun Phone(dark: Boolean, n: Int, modifier: Modifier = Modifier) =
        LittlePhone(look, dark, library, rememberWish(look, dark).takeIf { it?.sky == null }, modifier.fillMaxSize(), ready(n))
    when (mode) {
        ThemeMode.SYSTEM -> {
            Phone(false, 0)
            Phone(true, 1, Modifier.drawWithContent { clipRect(left = size.width / 2f) { this@drawWithContent.drawContent() } })
        }
        ThemeMode.LIGHT -> Phone(false, 2)
        ThemeMode.DARK -> Phone(true, 3)
    }
}

/** The choices for deleting played downloads, with their names (Settings, and Downloads' ⋯). */
internal fun keepPlayedOptions(): List<Pair<com.glasscast.app.data.KeepPlayed, String>> = listOf(
    com.glasscast.app.data.KeepPlayed.FOREVER to tr("Never"),
    com.glasscast.app.data.KeepPlayed.NONE to tr("Right away"),
    com.glasscast.app.data.KeepPlayed.DAY to tr("After a day"),
    com.glasscast.app.data.KeepPlayed.WEEK to tr("After a week")
)

/** The choices for deleting any download after a while. */
internal fun keepDownloadsOptions(): List<Pair<com.glasscast.app.data.KeepDownloads, String>> = listOf(
    com.glasscast.app.data.KeepDownloads.FOREVER to tr("Never"),
    com.glasscast.app.data.KeepDownloads.WEEK to tr("After a week"),
    com.glasscast.app.data.KeepDownloads.TWO_WEEKS to tr("After two weeks"),
    com.glasscast.app.data.KeepDownloads.MONTH to tr("After a month")
)

/**
 * Settings › Notifications, show by show (2.5): every followed show with a
 * switch, and one at the top for all of them, so "just these three" is All
 * off and three on.
 */
@Composable
private fun ShowNotifications(settings: Settings) {
    val app = androidx.compose.ui.platform.LocalContext.current.applicationContext as com.glasscast.app.GlassCastApp
    val feeds by app.feedStore.feeds.collectAsStateWithLifecycle()
    val quiet by settings.quietFeeds.collectAsStateWithLifecycle()
    val haptics = rememberHaptics()
    if (feeds.isEmpty()) return
    val sorted = remember(feeds) { feeds.sortedBy { it.title.lowercase() } }
    val allOn = sorted.none { it.url in quiet }
    SettingsGroup(tr("Shows")) {
        GroupSwitch(
            icon = Icons.Outlined.Podcasts,
            color = Badge.Purple,
            label = tr("All Shows"),
            checked = allOn,
            onChange = { on -> settings.setAllFeedsNotify(on, sorted.map { it.url }) }
        )
        sorted.forEach { feed ->
            GroupDivider()
            val on = feed.url !in quiet
            Row(
                Modifier
                    .fillMaxWidth()
                    .clickable {
                        haptics.play(if (on) Haptic.ToggleOff else Haptic.ToggleOn)
                        settings.setFeedNotifies(feed.url, !on)
                    }
                    .padding(horizontal = 16.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Artwork(url = feed.imageUrl, sizeDp = 32.dp, corner = 8.dp)
                Spacer(Modifier.width(14.dp))
                Text(
                    text = feed.title,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Medium,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                Spacer(Modifier.width(12.dp))
                AppSwitch(
                    checked = on,
                    onCheckedChange = { to ->
                        haptics.play(if (to) Haptic.ToggleOn else Haptic.ToggleOff)
                        settings.setFeedNotifies(feed.url, to)
                    }
                )
            }
        }
    }
}
