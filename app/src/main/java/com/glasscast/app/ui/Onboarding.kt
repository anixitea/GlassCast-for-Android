package com.glasscast.app.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.animateColorAsState
import com.glasscast.app.data.Look
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Done
import androidx.compose.material.icons.outlined.FileOpen
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Subtitles
import com.glasscast.app.ui.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.glasscast.app.GlassCastApp
import com.glasscast.app.data.GOOGLE_SIGN_IN
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.launch

/**
 * The first run (2.3): ten short pages for someone who has just installed
 * GlassCast, answering what new listeners kept asking. Where do my shows
 * come from (search, or an OPML file from the app they're leaving). Which
 * look (Original, Sea Glass or Material Glass, picked right there, and the
 * rest of the tour is in it) and what Dynamic Color does (covers to try,
 * with its switch). What do the swipes do, and the ⋯ (2.3's biggest change,
 * so a page of its own). Where the player keeps everything else. What Skip
 * Ads is, with its switch. And how the library reaches their other phones
 * and the TV, with the sign-in.
 *
 * Always in GlassCast's own purple, whatever's playing: the tour is the
 * app introducing itself. All of it, the page and its glass too (InAccent).
 * The one exception is the Dynamic Color page, where the cover picked colors
 * the whole page while it's the one showing.
 *
 * Each page is a picture of the app that moves (TourPictures.kt, TourLooks.kt)
 * and a sentence or two; the doing is a
 * tap away on the page itself. Skip leaves at any point, and Settings ›
 * About › Welcome tour brings it back. Shown once, only to someone with an
 * empty library (GlassCastRoot); updating doesn't show it.
 */
@Composable
fun Onboarding(
    onDone: () -> Unit,
    onFindShows: () -> Unit,
    onImport: () -> Unit
) {
    val app = LocalContext.current.applicationContext as GlassCastApp
    val pager = rememberPagerState { PAGES }
    val scope = rememberCoroutineScope()
    val haptics = rememberHaptics()
    val dark = com.glasscast.app.ui.theme.LocalIsDark.current
    val brand = if (dark) com.glasscast.app.ui.theme.AccentPurple else com.glasscast.app.ui.theme.AccentPurpleLight
    // The dynamic color page: one of its three covers is what's "playing"
    // (the first, to begin with). With Dynamic color on, the page takes that
    // cover's color; off, it stays GlassCast's purple, as the app would. Only
    // on that page: swiping away from it, the purple comes back.
    val dynamicOn by app.settings.dynamicColor.collectAsStateWithLifecycle()
    var playing by remember { mutableStateOf(TourCovers[0]) }
    val triedShown by animateColorAsState(
        if (dynamicOn) themeAccent(playing.color, dark) else brand,
        tween(450),
        label = "tourTried"
    )
    val onColorPage = (1f - kotlin.math.abs(pager.currentPage + pager.currentPageOffsetFraction - COLOR_PAGE)).coerceIn(0f, 1f)
    val accent = lerp(brand, triedShown, onColorPage)
    val last = pager.currentPage == PAGES - 1

    BackHandler {
        if (pager.currentPage > 0) scope.launch { pager.animateScrollToPage(pager.currentPage - 1) } else onDone()
    }

    // Everything in it takes the tour's accent, not the theme's.
    com.glasscast.app.ui.theme.InAccent(accent) {
    val ground = MaterialTheme.colorScheme.background
    val ink = MaterialTheme.colorScheme.onBackground
    val muted = MaterialTheme.colorScheme.onSurfaceVariant
    Box(
        Modifier
            .fillMaxSize()
            .background(ground)
            // Nothing under it takes a touch.
            .pointerInput(Unit) { awaitPointerEventScope { while (true) awaitPointerEvent() } }
    ) {
        // A glow of the accent behind the pictures, drifting with the pages.
        Canvas(Modifier.fillMaxSize()) {
            val drift = (pager.currentPage + pager.currentPageOffsetFraction) / (PAGES - 1).toFloat()
            val center = Offset(size.width * (0.3f + 0.4f * drift), size.height * 0.30f)
            drawCircle(
                brush = Brush.radialGradient(
                    listOf(accent.copy(alpha = 0.26f), accent.copy(alpha = 0.07f), Color.Transparent),
                    center = center,
                    radius = size.minDimension * 0.85f
                ),
                radius = size.minDimension * 0.85f,
                center = center
            )
        }

        Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding()) {
            Row(
                Modifier
                    .fillMaxWidth()
                    .height(52.dp)
                    .padding(horizontal = 12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Spacer(Modifier.weight(1f))
                if (!last) {
                    Text(
                        text = tr("Skip tour"),
                        style = MaterialTheme.typography.titleSmall,
                        color = muted,
                        modifier = Modifier
                            .clip(CircleShape)
                            .clickable { onDone() }
                            .padding(horizontal = 14.dp, vertical = 8.dp)
                    )
                }
            }

            HorizontalPager(state = pager, modifier = Modifier.weight(1f)) { page ->
                // Each page's picture slides a little slower than its words,
                // and is gone before its page is: slower, it was still showing
                // past the page's edge once the next page had come to rest.
                val away = (pager.currentPage - page) + pager.currentPageOffsetFraction
                Column(
                    Modifier.fillMaxSize().padding(horizontal = 28.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Box(
                        Modifier
                            .weight(1f)
                            .fillMaxWidth()
                            .graphicsLayer {
                                translationX = away * size.width * 0.35f
                                alpha = (1f - kotlin.math.abs(away) / 0.7f).coerceIn(0f, 1f)
                            },
                        contentAlignment = Alignment.Center
                    ) {
                        when (page) {
                            0 -> WelcomePicture()
                            SHOWS_PAGE -> ShowsPicture()
                            LOOK_PAGE -> LookPicture()
                            // Trying a cover with Dynamic Color off turns it on:
                            // that's what trying it is.
                            COLOR_PAGE -> ColorPicture(playing) { cover ->
                                haptics.play(Haptic.Select)
                                playing = cover
                                if (!dynamicOn) app.settings.setDynamicColor(true)
                            }
                            SWIPE_PAGE -> SwipePicture()
                            MENU_PAGE -> MenuPicture()
                            PLAYER_PAGE -> PlayerPicture()
                            ADS_PAGE -> SkipAdsPicture()
                            TRANSCRIPT_PAGE -> TranscriptPicture()
                            else -> EverywherePicture()
                        }
                    }
                    Column(
                        Modifier.widthIn(max = 380.dp).padding(bottom = 8.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Text(
                            text = pageTitle(page),
                            style = MaterialTheme.typography.headlineMedium,
                            fontWeight = FontWeight.Bold,
                            color = ink,
                            textAlign = TextAlign.Center
                        )
                        Spacer(Modifier.height(10.dp))
                        Text(
                            text = pageLine(page),
                            style = MaterialTheme.typography.bodyLarge,
                            color = muted,
                            textAlign = TextAlign.Center
                        )
                        Spacer(Modifier.height(18.dp))
                        // What the page is about, to do right here.
                        Box(Modifier.height(56.dp), contentAlignment = Alignment.Center) {
                            when (page) {
                                LOOK_PAGE -> {
                                    val look by app.settings.look.collectAsStateWithLifecycle()
                                    LookChoices(look, ink) {
                                        haptics.play(Haptic.Select)
                                        app.settings.setLook(it)
                                    }
                                }
                                COLOR_PAGE -> {
                                    Row(
                                        Modifier
                                            .buttonGlass(ink.copy(alpha = 0.07f), CircleShape)
                                            .clickable { app.settings.setDynamicColor(!dynamicOn) }
                                            .padding(start = 18.dp, end = 10.dp, top = 6.dp, bottom = 6.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(tr("Dynamic Color"), style = MaterialTheme.typography.titleSmall, color = ink)
                                        Spacer(Modifier.width(12.dp))
                                        AppSwitch(checked = dynamicOn, onCheckedChange = { app.settings.setDynamicColor(it) })
                                    }
                                }
                                SHOWS_PAGE -> Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                    SoftButton(Icons.Outlined.Search, tr("Find shows")) { onFindShows() }
                                    SoftButton(Icons.Outlined.FileOpen, tr("Import OPML")) { onImport() }
                                }
                                ADS_PAGE -> {
                                    val on by app.settings.skipAds.collectAsStateWithLifecycle()
                                    Row(
                                        Modifier
                                            .buttonGlass(ink.copy(alpha = 0.07f), CircleShape)
                                            .clickable { app.settings.setSkipAds(!on) }
                                            .padding(start = 18.dp, end = 10.dp, top = 6.dp, bottom = 6.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(tr("Skip Ads"), style = MaterialTheme.typography.titleSmall, color = ink)
                                        Spacer(Modifier.width(12.dp))
                                        AppSwitch(checked = on, onCheckedChange = { app.settings.setSkipAds(it) })
                                    }
                                }
                                TRANSCRIPT_PAGE -> {
                                    var setup by remember { mutableStateOf(false) }
                                    SoftButton(Icons.Outlined.Subtitles, tr("Add a Key")) { setup = true }
                                    if (setup) TranscriptSetupSheet(onDismiss = { setup = false })
                                }
                                EVERYWHERE_PAGE -> if (GOOGLE_SIGN_IN) SignInButton()
                            }
                        }
                    }
                }
            }

            // The dots, the current one stretched into a pill, and the button.
            Row(
                Modifier
                    .fillMaxWidth()
                    .padding(top = 6.dp, bottom = 14.dp),
                horizontalArrangement = Arrangement.Center
            ) {
                repeat(PAGES) { i ->
                    val near = (1f - kotlin.math.abs(pager.currentPage + pager.currentPageOffsetFraction - i)).coerceIn(0f, 1f)
                    Box(
                        Modifier
                            .padding(horizontal = 3.dp)
                            .height(7.dp)
                            .width(7.dp + 15.dp * near)
                            .clip(CircleShape)
                            .background(lerp(ink.copy(alpha = 0.18f), MaterialTheme.colorScheme.primary, near))
                    )
                }
            }
            val press = remember { MutableInteractionSource() }
            Box(
                Modifier
                    .padding(horizontal = 28.dp)
                    .padding(bottom = 18.dp)
                    .fillMaxWidth()
                    .widthIn(max = 420.dp)
                    .align(Alignment.CenterHorizontally)
                    .height(56.dp)
                    .pressGive(press)
                    .buttonGlass(MaterialTheme.colorScheme.primary, CircleShape, ButtonGlass.Filled)
                    .clickable(interactionSource = press, indication = null) {
                        haptics.play(if (last) Haptic.ToggleOn else Haptic.Tap)
                        if (last) onDone() else scope.launch { pager.animateScrollToPage(pager.currentPage + 1) }
                    },
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = if (last) tr("Get started") else tr("Continue"),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = buttonInk(MaterialTheme.colorScheme.onPrimary, ButtonGlass.Filled)
                )
            }
        }
    }
    }
}

private const val PAGES = 10
// Shows first, right after the welcome (Jonathan, 2.4): it's what everyone
// arrives needing.
private const val SHOWS_PAGE = 1
private const val LOOK_PAGE = 2
private const val COLOR_PAGE = 3
private const val SWIPE_PAGE = 4
private const val MENU_PAGE = 5
// The panel under the player: speed, the timer and Up Next are nowhere else.
private const val PLAYER_PAGE = 6
private const val ADS_PAGE = 7
// Read along (2.5), after Skip Ads: the two things a transcript is for.
private const val TRANSCRIPT_PAGE = 8
private const val EVERYWHERE_PAGE = 9

private fun pageTitle(page: Int): String = when (page) {
    0 -> tr("Welcome to GlassCast")
    SHOWS_PAGE -> tr("Bring your shows")
    LOOK_PAGE -> tr("Pick a look")
    COLOR_PAGE -> tr("Dynamic Color")
    SWIPE_PAGE -> tr("Swipe an episode")
    MENU_PAGE -> tr("Tap the ⋯")
    PLAYER_PAGE -> tr("Pull up the player")
    ADS_PAGE -> tr("Skip Ads")
    TRANSCRIPT_PAGE -> tr("Read along")
    else -> tr("On every screen you own")
}

private fun pageLine(page: Int): String = when (page) {
    0 -> tr("Podcasts that look and feel as good as they sound.")
    SHOWS_PAGE -> tr("Search for any show, or bring everything from your old app with an OPML file.")
    LOOK_PAGE -> tr("Three looks for the whole app. Change it any time in Settings.")
    COLOR_PAGE -> tr("The app takes on the colors of what's playing. Try a cover.")
    SWIPE_PAGE -> tr("Left downloads it. Right marks it played.")
    MENU_PAGE -> tr("Every episode, show and cover has one. Tap it, or hold the thing itself, and everything you can do with it is right there.")
    PLAYER_PAGE -> tr("Up Next, the transcript, bookmarks, speed and the sleep timer are all underneath.")
    ADS_PAGE -> tr("GlassCast learns the ads that repeat across your downloads and skips them. It all happens on your phone.")
    TRANSCRIPT_PAGE -> tr("Every word lights up as it's said, and a tap on any line plays from there. Make a transcript with your own key and it's shared, so the next listener gets it free.")
    else -> tr("Sign in with Google and your shows, progress and history follow you to your other phones and your TV.")
}

@Composable
private fun SoftButton(icon: ImageVector, label: String, onClick: () -> Unit) {
    val press = remember { MutableInteractionSource() }
    Row(
        Modifier
            .pressGive(press)
            .buttonGlass(MaterialTheme.colorScheme.primary.copy(alpha = 0.14f), CircleShape)
            .clickable(interactionSource = press, indication = null, onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 11.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        val ink = buttonInk(MaterialTheme.colorScheme.primary)
        Icon(icon, contentDescription = null, tint = ink, modifier = Modifier.size(20.dp))
        Spacer(Modifier.width(8.dp))
        Text(label, style = MaterialTheme.typography.titleSmall, color = ink)
    }
}

/** Sign in with Google, as the Settings card does it; once signed in, says so. */
@Composable
private fun SignInButton() {
    val app = LocalContext.current.applicationContext as GlassCastApp
    val account by app.account.state.collectAsStateWithLifecycle()
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    val access = rememberGoogleAccess(onError = {
        busy = false
        error = it
    })
    if (account.signedIn && !account.needsSignIn) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Filled.Done, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(20.dp))
            Spacer(Modifier.width(8.dp))
            Text(account.email.ifBlank { tr("Signed in") }, style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onBackground)
        }
        return
    }
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        val press = remember { MutableInteractionSource() }
        Row(
            Modifier
                .pressGive(press)
                .buttonGlass(MaterialTheme.colorScheme.primary.copy(alpha = 0.14f), CircleShape)
                .clickable(interactionSource = press, indication = null, enabled = !busy) {
                    busy = true
                    error = null
                    access { token ->
                        app.account.onSignedIn(token)
                        busy = false
                    }
                }
                .padding(horizontal = 18.dp, vertical = 11.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            val ink = buttonInk(MaterialTheme.colorScheme.primary)
            if (busy) {
                Spinner(18.dp, ink)
                Spacer(Modifier.width(10.dp))
            }
            Text(tr("Sign in with Google"), style = MaterialTheme.typography.titleSmall, color = ink)
        }
        error?.let {
            Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error, maxLines = 1)
        }
    }
}

/** The three looks, to pick right here; the one on is filled. */
@Composable
private fun LookChoices(look: Look, ink: Color, onPick: (Look) -> Unit) {
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        listOf(
            Look.ORIGINAL to tr("Original"),
            Look.SEA_GLASS to tr("Sea Glass"),
            Look.LIQUID_GLASS to tr("Material Glass")
        ).forEach { (option, label) ->
            val on = option == look
            val kind = if (on) ButtonGlass.Filled else ButtonGlass.Quiet
            val press = remember { MutableInteractionSource() }
            Box(
                Modifier
                    .pressGive(press)
                    .buttonGlass(if (on) MaterialTheme.colorScheme.primary else ink.copy(alpha = 0.07f), CircleShape, kind)
                    .clickable(interactionSource = press, indication = null) { if (!on) onPick(option) }
                    .padding(horizontal = 16.dp, vertical = 11.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    label,
                    style = MaterialTheme.typography.titleSmall,
                    color = buttonInk(if (on) MaterialTheme.colorScheme.onPrimary else ink, kind),
                    maxLines = 1
                )
            }
        }
    }
}
