package com.glasscast.app.ui

import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.Crossfade
import androidx.compose.foundation.border
import androidx.compose.material.icons.filled.PlayArrow
import com.glasscast.app.data.Look
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.keyframes
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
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
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.PlaylistAdd
import androidx.compose.material.icons.filled.Done
import androidx.compose.material.icons.filled.FastForward
import androidx.compose.material.icons.filled.MoreHoriz
import androidx.compose.material.icons.outlined.FileOpen
import androidx.compose.material.icons.outlined.PhoneAndroid
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Subtitles
import androidx.compose.material.icons.outlined.Tv
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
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
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.glasscast.app.GlassCastApp
import com.glasscast.app.R
import com.glasscast.app.data.GOOGLE_SIGN_IN
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.launch
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.layout.layout
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.unit.sp
import com.glasscast.app.ui.liquid.liquidBackdrop
import com.glasscast.app.ui.liquid.liquidGlass
import com.glasscast.app.ui.seaglass.coverPool
import com.glasscast.app.ui.seaglass.seaGlass

/**
 * The first run (2.3): nine short pages for someone who has just installed
 * GlassCast, answering what new listeners kept asking. Where do my shows
 * come from (search, or an OPML file from the app they're leaving). Which
 * look (Original, Sea Glass or Glass, picked right there, and the rest of
 * the tour is in it) and what dynamic color does (three covers to try, with
 * its switch). What do
 * the swipes do, and the ⋯ (2.3's biggest change, so a page of its own).
 * What Skip ads is, with its switch. And how the library reaches their
 * other phones and the TV, with the sign-in.
 *
 * Always in GlassCast's own purple, whatever's playing: the tour is the
 * app introducing itself. The one exception is the dynamic color page,
 * where the cover picked colors that page while it's the one showing.
 *
 * Each page is a picture that moves and a sentence or two; the doing is a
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
    val onAccent = if (accent.luminance() > 0.6f) Color(0xFF16141A) else Color.White
    val ground = MaterialTheme.colorScheme.background
    val ink = MaterialTheme.colorScheme.onBackground
    val muted = MaterialTheme.colorScheme.onSurfaceVariant
    val last = pager.currentPage == PAGES - 1

    BackHandler {
        if (pager.currentPage > 0) scope.launch { pager.animateScrollToPage(pager.currentPage - 1) } else onDone()
    }

    // The buttons and switches in it take the tour's accent, not the theme's.
    MaterialTheme(
        colorScheme = MaterialTheme.colorScheme.copy(
            primary = accent,
            onPrimary = onAccent,
            secondary = accent,
            tertiary = accent,
            surfaceTint = accent
        ),
        typography = MaterialTheme.typography,
        shapes = MaterialTheme.shapes
    ) {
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
                            0 -> WelcomePicture(accent)
                            SHOWS_PAGE -> ShowsPicture(accent)
                            LOOK_PAGE -> LookPicture()
                            // Trying a cover with Dynamic color off turns it on:
                            // that's what trying it is.
                            COLOR_PAGE -> ColorPicture(playing, accent, ink) { cover ->
                                haptics.play(Haptic.Select)
                                playing = cover
                                if (!dynamicOn) app.settings.setDynamicColor(true)
                            }
                            4 -> SwipePicture(accent, ink)
                            5 -> MenuPicture(accent, ink)
                            6 -> SkipAdsPicture(accent, ink)
                            TRANSCRIPT_PAGE -> TranscriptPicture(accent, ink)
                            else -> EverywherePicture(accent, ink)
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
                                            .clip(CircleShape)
                                            .background(ink.copy(alpha = 0.07f))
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
                                6 -> {
                                    val on by app.settings.skipAds.collectAsStateWithLifecycle()
                                    Row(
                                        Modifier
                                            .clip(CircleShape)
                                            .background(ink.copy(alpha = 0.07f))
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
                                    if (setup) TranscriptSetupSheet(onDismiss = { setup = false }, onReady = { setup = false })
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
                            .background(lerp(ink.copy(alpha = 0.18f), accent, near))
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
                    .clip(CircleShape)
                    .background(accent)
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
                    color = onAccent
                )
            }
        }
    }
    }
}

private const val PAGES = 9
// Shows first, right after the welcome (Jonathan, 2.4): it's what everyone
// arrives needing.
private const val SHOWS_PAGE = 1
private const val LOOK_PAGE = 2
private const val COLOR_PAGE = 3
// Read along (2.5), after Skip ads: the two things a transcript is for.
private const val TRANSCRIPT_PAGE = 7
private const val EVERYWHERE_PAGE = 8

private fun pageTitle(page: Int): String = when (page) {
    0 -> tr("Welcome to GlassCast")
    SHOWS_PAGE -> tr("Bring your shows")
    LOOK_PAGE -> tr("Pick a look")
    COLOR_PAGE -> tr("Dynamic Color")
    4 -> tr("Swipe an episode")
    5 -> tr("Tap the ⋯")
    6 -> tr("Skip Ads")
    TRANSCRIPT_PAGE -> tr("Read along")
    else -> tr("On every screen you own")
}

private fun pageLine(page: Int): String = when (page) {
    0 -> tr("Podcasts that look and feel as good as they sound.")
    SHOWS_PAGE -> tr("Search for any show, or bring everything from your old app with an OPML file.")
    LOOK_PAGE -> tr("Three looks for the whole app. Change it any time in Settings.")
    COLOR_PAGE -> tr("The app takes on the colors of what's playing. Try a cover.")
    4 -> tr("Left adds it to Up Next. Right marks it played.")
    5 -> tr("Every episode, show and cover has one. Tap it, or hold the thing itself, and everything you can do with it is right there.")
    6 -> tr("GlassCast learns the ads that repeat across your downloads and skips them. It all happens on your phone.")
    TRANSCRIPT_PAGE -> tr("Every word lights up as it's said, and a tap on any line plays from there. Make a transcript with your own key and it's shared, so the next listener gets it free.")
    else -> tr("Sign in with Google and your shows, progress and history follow you to your other phones and your TV.")
}

@Composable
private fun SoftButton(icon: ImageVector, label: String, onClick: () -> Unit) {
    val press = remember { MutableInteractionSource() }
    Row(
        Modifier
            .pressGive(press)
            .clip(CircleShape)
            .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.14f))
            .clickable(interactionSource = press, indication = null, onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 11.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(20.dp))
        Spacer(Modifier.width(8.dp))
        Text(label, style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary)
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
                .clip(CircleShape)
                .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.14f))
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
            if (busy) {
                CircularProgressIndicator(strokeWidth = 2.dp, color = MaterialTheme.colorScheme.primary, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(10.dp))
            }
            Text(tr("Sign in with Google"), style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary)
        }
        error?.let {
            Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error, maxLines = 1)
        }
    }
}

// ---- the pictures ----

/** The mark in a disc of the accent's glass, breathing. */
@Composable
private fun WelcomePicture(accent: Color) {
    val t = rememberInfiniteTransition(label = "welcome")
    val breathe by t.animateFloat(0.96f, 1.04f, infiniteRepeatable(tween(2600, easing = FastOutSlowInEasing), RepeatMode.Reverse), label = "breathe")
    val turn by t.animateFloat(0f, 360f, infiniteRepeatable(tween(14000, easing = LinearEasing)), label = "turn")
    Box(contentAlignment = Alignment.Center) {
        Canvas(Modifier.size(250.dp).graphicsLayer { rotationZ = turn }) {
            // Three rings of light, broken, turning slowly round it.
            listOf(0.50f, 0.42f, 0.34f).forEachIndexed { i, r ->
                drawCircle(
                    color = accent.copy(alpha = 0.16f + i * 0.08f),
                    radius = size.minDimension * r,
                    style = androidx.compose.ui.graphics.drawscope.Stroke(
                        width = (2 + i).dp.toPx(),
                        pathEffect = PathEffect.dashPathEffect(floatArrayOf(40f + i * 30f, 18f + i * 10f))
                    )
                )
            }
        }
        Box(
            Modifier
                .size(132.dp)
                .graphicsLayer {
                    scaleX = breathe
                    scaleY = breathe
                }
                .clip(CircleShape)
                .background(Brush.verticalGradient(listOf(accent.copy(alpha = 0.30f), accent.copy(alpha = 0.12f)))),
            contentAlignment = Alignment.Center
        ) {
            Icon(painterResource(R.drawable.ic_mark), contentDescription = null, tint = accent, modifier = Modifier.size(64.dp))
        }
    }
}

/** A fan of covers in the accent's shades, coming together. */
@Composable
private fun ShowsPicture(accent: Color) {
    val t = rememberInfiniteTransition(label = "shows")
    val fan by t.animateFloat(0.6f, 1f, infiniteRepeatable(tween(2200, easing = FastOutSlowInEasing), RepeatMode.Reverse), label = "fan")
    Box(contentAlignment = Alignment.Center, modifier = Modifier.size(260.dp)) {
        val tones = listOf(0.34f, 0.55f, 0.8f, 1f)
        tones.forEachIndexed { i, a ->
            val k = i - 1.5f
            Box(
                Modifier
                    .size(120.dp)
                    .graphicsLayer {
                        rotationZ = k * 11f * fan
                        translationX = k * 34.dp.toPx() * fan
                        translationY = kotlin.math.abs(k) * 10.dp.toPx() * fan
                    }
                    .clip(RoundedCornerShape(26.dp))
                    .background(
                        Brush.linearGradient(
                            listOf(accent.copy(alpha = a), lerp(accent, Color.White, 0.35f).copy(alpha = a))
                        )
                    ),
                contentAlignment = Alignment.Center
            ) {
                if (i == tones.lastIndex) {
                    Icon(painterResource(R.drawable.ic_mark), contentDescription = null, tint = Color.White, modifier = Modifier.size(46.dp))
                }
            }
        }
    }
}

/**
 * An episode card swiping left to the Up Next tile, back, right to the
 * played check, back, and then its ⋯ lighting up: the three things the
 * page names, in the order it names them.
 */
@Composable
private fun SwipePicture(accent: Color, ink: Color) {
    val t = rememberInfiniteTransition(label = "swipe")
    val x by t.animateFloat(
        initialValue = 0f,
        targetValue = 0f,
        animationSpec = infiniteRepeatable(
            keyframes {
                durationMillis = 5200
                0f at 0
                0f at 400
                -1f at 1100 using FastOutSlowInEasing
                -1f at 1500
                0f at 2000 using FastOutSlowInEasing
                0f at 2300
                1f at 3000 using FastOutSlowInEasing
                1f at 3400
                0f at 3900 using FastOutSlowInEasing
                0f at 5200
            }
        ),
        label = "swipeX"
    )
    val more by t.animateFloat(
        initialValue = 0f,
        targetValue = 0f,
        animationSpec = infiniteRepeatable(
            keyframes {
                durationMillis = 5200
                0f at 4000
                1f at 4300
                1f at 4900
                0f at 5200
            }
        ),
        label = "more"
    )
    BoxWithConstraints(Modifier.fillMaxWidth().height(150.dp), contentAlignment = Alignment.Center) {
        val cardW: Dp = minOf(maxWidth, 330.dp)
        val travel = 92.dp
        // The tiles behind the card.
        Row(Modifier.width(cardW).height(96.dp)) {
            DemoTile(Icons.Filled.Done, accent, shown = (x).coerceIn(0f, 1f))
            Spacer(Modifier.weight(1f))
            DemoTile(Icons.AutoMirrored.Filled.PlaylistAdd, accent, shown = (-x).coerceIn(0f, 1f))
        }
        Row(
            Modifier
                .offset(x = travel * x)
                .width(cardW)
                .height(96.dp)
                .clip(RoundedCornerShape(22.dp))
                .background(lerp(MaterialTheme.colorScheme.background, ink, 0.08f))
                .padding(14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                Modifier
                    .size(64.dp)
                    .clip(RoundedCornerShape(13.dp))
                    .background(Brush.linearGradient(listOf(accent, lerp(accent, Color.White, 0.4f))))
            )
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Box(Modifier.width(70.dp).height(8.dp).clip(CircleShape).background(ink.copy(alpha = 0.18f)))
                Spacer(Modifier.height(8.dp))
                Box(Modifier.fillMaxWidth(0.9f).height(11.dp).clip(CircleShape).background(ink.copy(alpha = 0.55f)))
                Spacer(Modifier.height(6.dp))
                Box(Modifier.fillMaxWidth(0.6f).height(11.dp).clip(CircleShape).background(ink.copy(alpha = 0.55f)))
            }
            Box(
                Modifier
                    .size(34.dp)
                    .graphicsLayer {
                        val k = 1f + 0.18f * more
                        scaleX = k
                        scaleY = k
                    }
                    .clip(CircleShape)
                    .background(accent.copy(alpha = 0.22f * more)),
                contentAlignment = Alignment.Center
            ) {
                Icon(Icons.Filled.MoreHoriz, contentDescription = null, tint = lerp(ink.copy(alpha = 0.6f), accent, more), modifier = Modifier.size(22.dp))
            }
        }
    }
}

/**
 * An episode card with its ⋯, and the tray growing out of it: a shape the
 * size of the button travels down and widens into the tray, its buttons and
 * tiles coming in once it has some size, then, choices first, folding back
 * into the ⋯. The menus' own move, small.
 */
@Composable
private fun MenuPicture(accent: Color, ink: Color) {
    val t = rememberInfiniteTransition(label = "menu")
    val grow by t.animateFloat(
        initialValue = 0f,
        targetValue = 0f,
        animationSpec = infiniteRepeatable(
            keyframes {
                durationMillis = 4800
                0f at 0
                0f at 750
                1.03f at 1250 using FastOutSlowInEasing
                1f at 1450
                1f at 3450
                0f at 3950 using FastOutSlowInEasing
                0f at 4800
            }
        ),
        label = "menuGrow"
    )
    val tap by t.animateFloat(
        initialValue = 0f,
        targetValue = 0f,
        animationSpec = infiniteRepeatable(
            keyframes {
                durationMillis = 4800
                0f at 400
                1f at 600
                0f at 900
            }
        ),
        label = "menuTap"
    )
    val inside by t.animateFloat(
        initialValue = 0f,
        targetValue = 0f,
        animationSpec = infiniteRepeatable(
            keyframes {
                durationMillis = 4800
                0f at 1000
                1f at 1350
                1f at 3450
                0f at 3530
            }
        ),
        label = "menuInside"
    )
    val ground = MaterialTheme.colorScheme.background
    val card = lerp(ground, ink, 0.08f)
    val trayColor = lerp(ground, lerp(ink, accent, 0.35f), 0.10f)
    BoxWithConstraints(Modifier.fillMaxWidth().height(260.dp), contentAlignment = Alignment.TopCenter) {
        val cardW: Dp = minOf(maxWidth, 330.dp)
        Row(
            Modifier
                .padding(top = 8.dp)
                .width(cardW)
                .height(76.dp)
                .clip(RoundedCornerShape(22.dp))
                .background(card)
                .padding(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                Modifier
                    .size(52.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(Brush.linearGradient(listOf(accent, lerp(accent, Color.White, 0.4f))))
            )
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Box(Modifier.fillMaxWidth(0.85f).height(10.dp).clip(CircleShape).background(ink.copy(alpha = 0.55f)))
                Spacer(Modifier.height(7.dp))
                Box(Modifier.fillMaxWidth(0.5f).height(9.dp).clip(CircleShape).background(ink.copy(alpha = 0.2f)))
            }
            val lit = maxOf(tap, grow.coerceIn(0f, 1f))
            Box(
                Modifier
                    .size(34.dp)
                    .graphicsLayer {
                        val k = 1f + 0.15f * tap
                        scaleX = k
                        scaleY = k
                    }
                    .clip(CircleShape)
                    .background(accent.copy(alpha = 0.22f * lit)),
                contentAlignment = Alignment.Center
            ) {
                Icon(Icons.Filled.MoreHoriz, contentDescription = null, tint = lerp(ink.copy(alpha = 0.6f), accent, lit), modifier = Modifier.size(22.dp))
            }
        }
        Canvas(Modifier.width(cardW).fillMaxHeight()) {
            if (grow <= 0.001f) return@Canvas
            fun mixF(a: Float, b: Float, k: Float) = a + (b - a) * k
            // From the ⋯ (its disc, at the card's right end) to the tray under the card.
            val r0 = 17.dp.toPx()
            val ax = size.width - 12.dp.toPx() - r0
            val ay = 8.dp.toPx() + 38.dp.toPx()
            val tTop = 96.dp.toPx()
            val tBottom = tTop + 150.dp.toPx()
            val left = mixF(ax - r0, 0f, grow)
            val right = mixF(ax + r0, size.width, grow)
            val top = mixF(ay - r0, tTop, grow)
            val bottom = mixF(ay + r0, tBottom, grow)
            val corner = CornerRadius(mixF(r0, 26.dp.toPx(), grow.coerceIn(0f, 1f)))
            val shown = (grow * 5f).coerceIn(0f, 1f)
            drawRoundRect(
                Color.Black.copy(alpha = 0.10f * shown),
                topLeft = Offset(left, top + 5.dp.toPx()),
                size = Size(right - left, bottom - top),
                cornerRadius = corner
            )
            drawRoundRect(trayColor.copy(alpha = shown), topLeft = Offset(left, top), size = Size(right - left, bottom - top), cornerRadius = corner)
            if (inside > 0f) {
                clipRect(left, top, right, bottom) {
                    val pad = 14.dp.toPx()
                    val pillH = 40.dp.toPx()
                    val pillW = (size.width - pad * 2 - 10.dp.toPx()) / 2f
                    for (i in 0..1) {
                        val x = pad + i * (pillW + 10.dp.toPx())
                        drawRoundRect(
                            lerp(trayColor, ink, 0.10f).copy(alpha = inside),
                            topLeft = Offset(x, tTop + pad),
                            size = Size(pillW, pillH),
                            cornerRadius = CornerRadius(pillH / 2f)
                        )
                        drawCircle(accent.copy(alpha = inside), radius = 6.dp.toPx(), center = Offset(x + pillW / 2f - 22.dp.toPx(), tTop + pad + pillH / 2f))
                        drawRoundRect(
                            ink.copy(alpha = 0.45f * inside),
                            topLeft = Offset(x + pillW / 2f - 10.dp.toPx(), tTop + pad + pillH / 2f - 4.dp.toPx()),
                            size = Size(34.dp.toPx(), 8.dp.toPx()),
                            cornerRadius = CornerRadius(4.dp.toPx())
                        )
                    }
                    for (i in 0..1) {
                        val y = tTop + pad + pillH + 10.dp.toPx() + i * 44.dp.toPx()
                        drawRoundRect(
                            lerp(trayColor, ink, 0.06f).copy(alpha = inside),
                            topLeft = Offset(pad, y),
                            size = Size(size.width - pad * 2, 38.dp.toPx()),
                            cornerRadius = CornerRadius(12.dp.toPx())
                        )
                        drawRoundRect(
                            ink.copy(alpha = 0.35f * inside),
                            topLeft = Offset(pad + 16.dp.toPx(), y + 15.dp.toPx()),
                            size = Size(if (i == 0) 120.dp.toPx() else 86.dp.toPx(), 8.dp.toPx()),
                            cornerRadius = CornerRadius(4.dp.toPx())
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun DemoTile(icon: ImageVector, accent: Color, shown: Float) {
    Box(
        Modifier
            .width(84.dp)
            .height(96.dp)
            .graphicsLayer {
                val k = 0.55f + 0.45f * shown
                scaleX = k
                scaleY = k
                alpha = (shown * 2f).coerceIn(0f, 1f)
            }
            .clip(RoundedCornerShape(22.dp))
            .background(accent.copy(alpha = 0.30f)),
        contentAlignment = Alignment.Center
    ) {
        Icon(icon, contentDescription = null, tint = accent, modifier = Modifier.size(28.dp))
    }
}

/**
 * A progress line with an ad break marked on it: the playhead runs up to
 * the break, jumps over it with a "skipped" pill, and carries on.
 */
@Composable
private fun SkipAdsPicture(accent: Color, ink: Color) {
    val t = rememberInfiniteTransition(label = "skip")
    val head by t.animateFloat(
        initialValue = 0.08f,
        targetValue = 0.92f,
        animationSpec = infiniteRepeatable(
            keyframes {
                durationMillis = 4200
                0.08f at 0
                0.40f at 1500 using LinearEasing
                0.66f at 1650 using FastOutSlowInEasing
                0.92f at 3600 using LinearEasing
                0.92f at 4200
            }
        ),
        label = "head"
    )
    val skipped = head in 0.62f..0.80f
    val pill by animateFloatAsState(if (skipped) 1f else 0f, Motion.pop(), label = "skippedPill")
    Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.width(300.dp)) {
        Row(
            Modifier
                .graphicsLayer {
                    alpha = pill.coerceIn(0f, 1f)
                    scaleX = 0.8f + 0.2f * pill
                    scaleY = 0.8f + 0.2f * pill
                }
                .clip(CircleShape)
                .background(Color(0xFF2A292F))
                .padding(start = 6.dp, end = 14.dp, top = 6.dp, bottom = 6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(Modifier.size(24.dp).clip(CircleShape).background(Color.White.copy(alpha = 0.12f)), contentAlignment = Alignment.Center) {
                Icon(Icons.Filled.FastForward, contentDescription = null, tint = Color.White, modifier = Modifier.size(15.dp))
            }
            Spacer(Modifier.width(8.dp))
            Text(tr("Ad skipped"), style = MaterialTheme.typography.labelLarge, color = Color.White)
        }
        Spacer(Modifier.height(26.dp))
        Canvas(Modifier.fillMaxWidth().height(30.dp)) {
            val y = size.height / 2f
            val stroke = 6.dp.toPx()
            val r = CornerRadius(stroke / 2f)
            drawRoundRect(ink.copy(alpha = 0.14f), Offset(0f, y - stroke / 2f), Size(size.width, stroke), r)
            // The break, in its own color.
            drawRoundRect(Color(0xFFFFB020).copy(alpha = 0.85f), Offset(size.width * 0.40f, y - stroke / 2f), Size(size.width * 0.26f, stroke), r)
            drawRoundRect(accent, Offset(0f, y - stroke / 2f), Size(size.width * head, stroke), r)
            drawCircle(accent, radius = 9.dp.toPx(), center = Offset(size.width * head, y))
            drawCircle(Color.White, radius = 4.dp.toPx(), center = Offset(size.width * head, y))
        }
    }
}

/**
 * A few lines of a transcript reading along: the line being said lights word
 * by word, then the lines move up and the next one starts, as in the player.
 */
@Composable
private fun TranscriptPicture(accent: Color, ink: Color) {
    val lines = listOf(
        tr("Welcome back to the show."),
        tr("Today we're talking about"),
        tr("the best podcast app on Android."),
        tr("Let's get into it.")
    )
    val t = rememberInfiniteTransition(label = "readAlong")
    // Each line takes 2.4 s: 1.9 s lighting up, 0.5 s moving on.
    val run by t.animateFloat(0f, lines.size.toFloat(), infiniteRepeatable(tween(2400 * lines.size, easing = LinearEasing)), label = "run")
    val index = run.toInt().coerceIn(0, lines.size - 1)
    val within = run - index
    val lit = (within / 0.79f).coerceIn(0f, 1f)
    val move = ((within - 0.79f) / 0.21f).coerceIn(0f, 1f)
    val glide = FastOutSlowInEasing.transform(move)
    val rowHeight = 40.dp
    val style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Bold, fontSize = 21.sp, lineHeight = 26.sp)
    Box(
        Modifier
            .size(width = 312.dp, height = 190.dp)
            .clip(RoundedCornerShape(26.dp))
            .background(ink.copy(alpha = 0.06f))
            .graphicsLayer { compositingStrategy = androidx.compose.ui.graphics.CompositingStrategy.Offscreen }
            .drawWithContent {
                drawContent()
                drawRect(
                    Brush.verticalGradient(0f to Color.Transparent, 0.22f to Color.Black, 0.78f to Color.Black, 1f to Color.Transparent),
                    blendMode = androidx.compose.ui.graphics.BlendMode.DstIn
                )
            }
            .padding(horizontal = 22.dp)
    ) {
        Column(
            Modifier
                .fillMaxWidth()
                .graphicsLayer { translationY = (rowHeight * 1.6f - rowHeight * (index + glide)).toPx() + 12.dp.toPx() }
        ) {
            // The lines twice over, so the loop comes round without a jump.
            (lines + lines).forEachIndexed { i, line ->
                val current = i == index
                val said = i < index
                Box(Modifier.height(rowHeight), contentAlignment = Alignment.CenterStart) {
                    Text(line, style = style, color = ink.copy(alpha = if (said) 0.28f else 0.36f), maxLines = 1, softWrap = false)
                    if (current) {
                        Text(
                            line,
                            style = style,
                            color = ink,
                            maxLines = 1,
                            softWrap = false,
                            modifier = Modifier.drawWithContent {
                                clipRect(right = size.width * lit) { this@drawWithContent.drawContent() }
                            }
                        )
                    }
                }
            }
        }
        // The transcript mark, small, in the accent.
        Box(Modifier.align(Alignment.TopEnd).padding(top = 14.dp)) {
            TranscriptGlyph(tint = accent, size = 22.dp, contentDescription = null)
        }
    }
}

/** A phone and a TV, the library passing between them along a line of light. */
@Composable
private fun EverywherePicture(accent: Color, ink: Color) {
    val t = rememberInfiniteTransition(label = "everywhere")
    val run by t.animateFloat(0f, 1f, infiniteRepeatable(tween(1800, easing = LinearEasing)), label = "run")
    Box(Modifier.size(width = 300.dp, height = 170.dp), contentAlignment = Alignment.Center) {
        Canvas(Modifier.fillMaxSize()) {
            val a = Offset(size.width * 0.2f, size.height * 0.5f)
            val b = Offset(size.width * 0.8f, size.height * 0.5f)
            drawLine(
                color = accent.copy(alpha = 0.45f),
                start = a,
                end = b,
                strokeWidth = 3.dp.toPx(),
                pathEffect = PathEffect.dashPathEffect(floatArrayOf(10.dp.toPx(), 8.dp.toPx()), phase = -run * 18.dp.toPx())
            )
            listOf(run, (run + 0.5f) % 1f).forEach { p ->
                drawCircle(accent.copy(alpha = 0.9f * (1f - kotlin.math.abs(p - 0.5f) * 1.6f).coerceIn(0f, 1f)), radius = 6.dp.toPx(), center = Offset(a.x + (b.x - a.x) * p, a.y))
            }
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            DeviceDisc(Icons.Outlined.PhoneAndroid, accent, ink)
            DeviceDisc(Icons.Outlined.Tv, accent, ink)
        }
    }
}

@Composable
private fun DeviceDisc(icon: ImageVector, accent: Color, ink: Color) {
    Box(
        Modifier
            .size(96.dp)
            .clip(CircleShape)
            .background(Brush.verticalGradient(listOf(accent.copy(alpha = 0.28f), accent.copy(alpha = 0.10f)))),
        contentAlignment = Alignment.Center
    ) {
        Icon(icon, contentDescription = null, tint = lerp(ink, accent, 0.6f), modifier = Modifier.size(42.dp))
    }
}

/**
 * The look, as the foot of a page shows it: the mini player over the tab
 * bar, over a shelf of covers. Each look's drawn the way the app draws it,
 * from its own pieces (the tab strip itself, Sea Glass's paper and glass,
 * Glass's real glass refracting the shelf under it), so what's picked here
 * is what the app becomes. Picking one below changes it (and the app with
 * it), crossfading.
 */
@Composable
private fun LookPicture() {
    val app = LocalContext.current.applicationContext as GlassCastApp
    val look by app.settings.look.collectAsStateWithLifecycle()
    val dark = com.glasscast.app.ui.theme.LocalIsDark.current
    val brand = if (dark) com.glasscast.app.ui.theme.AccentPurple else com.glasscast.app.ui.theme.AccentPurpleLight
    Crossfade(targetState = look, animationSpec = tween(320), label = "tourLook") { shown ->
        Box(
            Modifier
                // Out past the words toward the screen's edges (12dp into
                // the page's margins), so the bar has about the room it has
                // in the app and the selected tab shows its whole name.
                .layout { measurable, constraints ->
                    val w = (constraints.maxWidth + 24.dp.roundToPx()).coerceAtMost(400.dp.roundToPx())
                    val p = measurable.measure(androidx.compose.ui.unit.Constraints.fixed(w, 260.dp.roundToPx()))
                    layout(constraints.maxWidth, p.height) { p.place((constraints.maxWidth - w) / 2, 0) }
                }
                .clip(RoundedCornerShape(30.dp))
        ) {
            when (shown) {
                Look.SEA_GLASS -> SeaLookPreview(dark, brand)
                Look.LIQUID_GLASS -> GlassLookPreview(dark, brand)
                else -> OriginalLookPreview(dark)
            }
        }
    }
}

/** What's playing in the previews: the rings on the water. */
private val TourPlaying get() = TourCovers[1]

/** Two rows of covers, the second passing under the chrome. */
@Composable
private fun TourShelf(corner: Dp, modifier: Modifier = Modifier) {
    val shelf = listOf(TourCovers[0], TourCovers[1], TourCovers[2], TourCovers[2], TourCovers[0], TourCovers[1])
    Column(modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        shelf.chunked(3).forEach { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                row.forEach { cover ->
                    TourCover(cover, Modifier.weight(1f).aspectRatio(1f), corner = corner)
                }
            }
        }
    }
}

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
    Box(Modifier.fillMaxSize().background(if (dark) com.glasscast.app.ui.theme.DarkGround0 else com.glasscast.app.ui.theme.LightGround0)) {
        TourShelf(corner = 14.dp)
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
    Box(Modifier.fillMaxSize().background(tokens.ground)) {
        TourShelf(corner = 18.dp)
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
 * Glass: the mini player a capsule of glass above a capsule of glass holding
 * every tab, both bending the shelf behind them (the app's own glass, over
 * the shelf as its backdrop), the selection a clearer drop with light on it.
 */
@Composable
private fun GlassLookPreview(dark: Boolean, brand: Color) {
    val tokens = remember(dark, brand) { com.glasscast.app.ui.liquid.liquidTokens(dark, brand) }
    val backdrop = remember { com.glasscast.app.ui.liquid.LiquidBackdrop() }
    backdrop.ground = tokens.ground
    val ink = if (dark) Color.White else Color.Black
    val accent = com.glasscast.app.ui.liquid.legibleAccent(brand, dark)
    val material = com.glasscast.app.ui.liquid.LiquidMaterial.regular(dark)
    var tab by remember { mutableIntStateOf(0) }
    Box(Modifier.fillMaxSize().background(tokens.ground)) {
        TourShelf(corner = 14.dp, modifier = Modifier.liquidBackdrop(backdrop))
        Column(
            Modifier
                .align(Alignment.BottomCenter)
                .padding(horizontal = 16.dp)
                .padding(bottom = 8.dp)
        ) {
            Box(
                Modifier
                    .fillMaxWidth()
                    .height(56.dp)
                    .liquidGlass(backdrop, material, dark = dark)
                    .clip(CircleShape)
            ) {
                Row(
                    Modifier.fillMaxSize().padding(start = 11.dp, end = 6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    TourCover(TourPlaying, Modifier.size(38.dp), corner = 9.dp)
                    Spacer(Modifier.width(11.dp))
                    Column(Modifier.weight(1f)) {
                        TourNowPlaying(
                            ink,
                            ink.copy(alpha = 0.58f),
                            MaterialTheme.typography.titleSmall,
                            MaterialTheme.typography.bodySmall.copy(fontSize = 12.5.sp, lineHeight = 15.sp)
                        )
                        Spacer(Modifier.height(4.dp))
                        Box(
                            Modifier
                                .fillMaxWidth()
                                .height(3.dp)
                                .drawBehind {
                                    val r = CornerRadius(size.height / 2f)
                                    drawRoundRect(ink.copy(alpha = 0.13f), cornerRadius = r)
                                    drawRoundRect(accent, size = Size(size.width * 0.38f, size.height), cornerRadius = r)
                                }
                        )
                    }
                    Spacer(Modifier.width(4.dp))
                    Box(Modifier.size(40.dp), contentAlignment = Alignment.Center) {
                        Icon(Icons.Filled.PlayArrow, contentDescription = null, tint = ink, modifier = Modifier.size(28.dp))
                    }
                    Box(Modifier.size(40.dp), contentAlignment = Alignment.Center) {
                        Icon(skipForwardIcon(30), contentDescription = null, tint = ink, modifier = Modifier.size(25.dp))
                    }
                }
            }
            Spacer(Modifier.height(10.dp))
            Box(
                Modifier
                    .fillMaxWidth()
                    .height(62.dp)
                    .liquidGlass(backdrop, material, dark = dark)
                    .clip(CircleShape)
                    .padding(7.dp)
            ) {
                val fill = if (dark) Color.White.copy(alpha = 0.15f) else Color.Black.copy(alpha = 0.075f)
                TabStrip(
                    tabs = tourTabs(),
                    selectedIndex = tab,
                    onTabSelected = { tab = it },
                    compact = false,
                    ink = { ink },
                    selectedInk = { accent },
                    restAlpha = 0.88f,
                    drawPill = { x, w -> drawGlassDrop(x, w, fill, dark) },
                    modifier = Modifier.fillMaxSize()
                )
            }
        }
    }
}

/** The Glass bar's selection, as LiquidChrome draws it: a clearer drop, light along its top and round its rim. */
private fun androidx.compose.ui.graphics.drawscope.DrawScope.drawGlassDrop(x: Float, w: Float, fill: Color, dark: Boolean) {
    val r = CornerRadius(size.height / 2f)
    val light = com.glasscast.app.ui.liquid.PaneFinish.light
    drawRoundRect(com.glasscast.app.ui.liquid.PaneFinish.fill(fill), Offset(x, 0f), Size(w, size.height), r)
    drawRoundRect(
        brush = Brush.verticalGradient(
            0f to Color.White.copy(alpha = ((if (dark) 0.10f else 0.45f) * light).coerceAtMost(1f)),
            0.5f to Color.White.copy(alpha = 0f)
        ),
        topLeft = Offset(x, 0f),
        size = Size(w, size.height),
        cornerRadius = r
    )
    drawRoundRect(
        brush = Brush.linearGradient(
            0f to Color.White.copy(alpha = ((if (dark) 0.30f else 0.9f) * light).coerceAtMost(1f)),
            0.5f to Color.White.copy(alpha = 0f),
            1f to Color.White.copy(alpha = ((if (dark) 0.16f else 0.5f) * light).coerceAtMost(1f)),
            start = Offset(x, 0f),
            end = Offset(x + w, size.height)
        ),
        topLeft = Offset(x, 0f),
        size = Size(w, size.height),
        cornerRadius = r,
        style = androidx.compose.ui.graphics.drawscope.Stroke(com.glasscast.app.ui.liquid.PaneFinish.rim.toPx())
    )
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

/** The three looks, to pick right here; the one on is filled. */
@Composable
private fun LookChoices(look: Look, ink: Color, onPick: (Look) -> Unit) {
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        listOf(
            Look.ORIGINAL to tr("Original"),
            Look.SEA_GLASS to tr("Sea Glass"),
            Look.LIQUID_GLASS to tr("Glass")
        ).forEach { (option, label) ->
            val on = option == look
            val press = remember { MutableInteractionSource() }
            Box(
                Modifier
                    .pressGive(press)
                    .clip(CircleShape)
                    .background(if (on) MaterialTheme.colorScheme.primary else ink.copy(alpha = 0.07f))
                    .clickable(interactionSource = press, indication = null) { if (!on) onPick(option) }
                    .padding(horizontal = 16.dp, vertical = 11.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    label,
                    style = MaterialTheme.typography.titleSmall,
                    color = if (on) MaterialTheme.colorScheme.onPrimary else ink,
                    maxLines = 1
                )
            }
        }
    }
}

/**
 * Three covers to try (made up here, like the rest of the tour's pictures),
 * the one picked being what's "playing", and under them a corner of the app
 * in its accent: the episode playing with its line, play, and the buttons
 * beside it. With Dynamic color on, the accent is the playing cover's color;
 * off, GlassCast's purple whatever's playing. [accent] is the tour's,
 * which does exactly that on this page.
 */
@Composable
private fun ColorPicture(playing: TourCoverArt, accent: Color, ink: Color, onTry: (TourCoverArt) -> Unit) {
    val onAccent = if (accent.luminance() > 0.6f) Color(0xFF16141A) else Color.White
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier.widthIn(max = 320.dp).fillMaxWidth()
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            TourCovers.forEach { cover ->
                val on = cover == playing
                val k by animateFloatAsState(if (on) 1.06f else 0.94f, Motion.pop(), label = "triedCover")
                val press = remember { MutableInteractionSource() }
                Box(
                    Modifier
                        .graphicsLayer {
                            scaleX = k
                            scaleY = k
                        }
                        .size(84.dp)
                        .clip(RoundedCornerShape(20.dp))
                        .clickable(interactionSource = press, indication = null) { onTry(cover) }
                ) {
                    TourCover(cover, Modifier.fillMaxSize(), corner = 20.dp)
                    if (on) {
                        Box(
                            Modifier
                                .fillMaxSize()
                                .border(3.dp, Color.White.copy(alpha = 0.85f), RoundedCornerShape(20.dp))
                        )
                    }
                }
            }
        }
        Spacer(Modifier.height(24.dp))
        // A corner of the app, everything in it that takes the accent.
        Column(
            Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(26.dp))
                .background(ink.copy(alpha = 0.05f))
                .border(0.75.dp, ink.copy(alpha = 0.08f), RoundedCornerShape(26.dp))
                .padding(16.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                TourCover(playing, Modifier.size(52.dp), corner = 13.dp)
                Spacer(Modifier.width(14.dp))
                Column(Modifier.weight(1f)) {
                    Box(Modifier.fillMaxWidth(0.78f).height(9.dp).clip(CircleShape).background(ink.copy(alpha = 0.78f)))
                    Spacer(Modifier.height(7.dp))
                    Box(Modifier.fillMaxWidth(0.46f).height(7.dp).clip(CircleShape).background(ink.copy(alpha = 0.32f)))
                }
            }
            Spacer(Modifier.height(16.dp))
            // How far in, its knob at the head.
            Box(
                Modifier
                    .fillMaxWidth()
                    .height(12.dp)
                    .drawBehind {
                        val y = size.height / 2f
                        val track = 4.dp.toPx()
                        val at = size.width * 0.42f
                        drawLine(ink.copy(alpha = 0.12f), Offset(track / 2f, y), Offset(size.width - track / 2f, y), strokeWidth = track, cap = androidx.compose.ui.graphics.StrokeCap.Round)
                        drawLine(accent, Offset(track / 2f, y), Offset(at, y), strokeWidth = track, cap = androidx.compose.ui.graphics.StrokeCap.Round)
                        drawCircle(accent, radius = size.height / 2f, center = Offset(at, y))
                    }
            )
            Spacer(Modifier.height(16.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Row(
                    Modifier
                        .weight(1f)
                        .height(44.dp)
                        .clip(CircleShape)
                        .background(accent),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(Icons.Filled.PlayArrow, contentDescription = null, tint = onAccent, modifier = Modifier.size(22.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(tr("Play"), style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold, color = onAccent)
                }
                listOf(Icons.AutoMirrored.Filled.PlaylistAdd, com.glasscast.app.ui.liquid.LiquidIcons.Downloads).forEach { icon ->
                    Spacer(Modifier.width(10.dp))
                    Box(
                        Modifier
                            .size(44.dp)
                            .clip(CircleShape)
                            .background(accent.copy(alpha = 0.16f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(icon, contentDescription = null, tint = accent, modifier = Modifier.size(22.dp))
                    }
                }
            }
        }
    }
}

/** A made-up cover: a ground, and a shape or two on it. [color] is the accent it gives. */
private class TourCoverArt(val color: Color, val top: Color, val bottom: Color, val kind: Int)

private val TourCovers = listOf(
    TourCoverArt(color = Color(0xFFE2574C), top = Color(0xFFFF9A6B), bottom = Color(0xFFC63A5E), kind = 0),
    TourCoverArt(color = Color(0xFF1A9BB0), top = Color(0xFF39D0D8), bottom = Color(0xFF15507F), kind = 1),
    TourCoverArt(color = Color(0xFFE39B1B), top = Color(0xFFFFD25A), bottom = Color(0xFFDA6B12), kind = 2)
)

@Composable
private fun TourCover(art: TourCoverArt, modifier: Modifier, corner: Dp) {
    Canvas(modifier.clip(RoundedCornerShape(corner))) {
        drawRect(Brush.verticalGradient(listOf(art.top, art.bottom)))
        val w = size.width
        val h = size.height
        when (art.kind) {
            // A sun going down over the sea.
            0 -> {
                drawCircle(Color(0xFFFFE0A3), radius = w * 0.22f, center = Offset(w * 0.5f, h * 0.56f))
                for (i in 0 until 3) {
                    val y = h * (0.70f + i * 0.08f)
                    drawLine(Color(0xFF9E2B4E).copy(alpha = 0.55f), Offset(w * 0.18f, y), Offset(w * 0.82f, y), strokeWidth = h * 0.035f)
                }
            }
            // Rings on the water.
            1 -> for (i in 1..3) {
                drawCircle(
                    Color.White.copy(alpha = 0.55f - i * 0.12f),
                    radius = w * 0.12f * i,
                    center = Offset(w * 0.5f, h * 0.55f),
                    style = androidx.compose.ui.graphics.drawscope.Stroke(width = w * 0.035f)
                )
            }
            // Stripes and a dot.
            else -> {
                for (i in 0 until 4) {
                    val x = w * (-0.2f + i * 0.34f)
                    drawLine(Color.White.copy(alpha = 0.22f), Offset(x, h), Offset(x + w * 0.6f, 0f), strokeWidth = w * 0.08f)
                }
                drawCircle(Color(0xFF5A2A0C).copy(alpha = 0.8f), radius = w * 0.14f, center = Offset(w * 0.66f, h * 0.36f))
            }
        }
    }
}
