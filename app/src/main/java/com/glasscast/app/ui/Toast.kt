package com.glasscast.app.ui

import com.glasscast.app.ui.liquid.meltGlass
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.runtime.derivedStateOf
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.graphicsLayer
import kotlinx.coroutines.launch
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import com.glasscast.app.ui.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import com.glasscast.app.ui.seaglass.seaGlass
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay

/**
 * A small confirmation that floats up above the chrome and leaves on its own —
 * the "Added to Up Next" that a swipe should always answer with.
 *
 * Deliberately not a Snackbar. A Snackbar is a bar anchored to the screen edge
 * with room for an action; this is a pill that says one thing and goes, which
 * is what an action that already succeeded needs. It carries the cover so you
 * can see *which* episode went where without reading the title.
 */
data class ToastMessage(
    val text: String,
    val artUrl: String = "",
    val icon: ImageVector = PlayLaterIcon,
    /** A word to tap (2.2: Undo after an ad is skipped), and what it does. */
    val action: String? = null,
    val onAction: (() -> Unit)? = null,
    val id: Long = System.nanoTime()
)

@Stable
class ToastState {
    var current by mutableStateOf<ToastMessage?>(null)
        private set

    fun show(
        text: String,
        artUrl: String = "",
        icon: ImageVector = PlayLaterIcon,
        action: String? = null,
        onAction: (() -> Unit)? = null
    ) {
        // A new id each time, so two quick swipes re-trigger the timer and the
        // second confirmation isn't swallowed by the first one's exit.
        current = ToastMessage(text, artUrl, icon, action, onAction)
    }

    fun dismiss(id: Long) {
        if (current?.id == id) current = null
    }
}

val LocalToast = staticCompositionLocalOf { ToastState() }

@Composable
fun ToastHost(
    state: ToastState,
    modifier: Modifier = Modifier,
    /** Frosted Glass: the page, for the pill to be real glass over it. */
    backdrop: com.glasscast.app.ui.liquid.LiquidBackdrop? = null
) {
    val message = state.current
    // Held separately so the pill keeps its content while it animates out.
    var shown by remember { mutableStateOf<ToastMessage?>(null) }
    if (message != null) shown = message

    LaunchedEffect(message?.id) {
        val id = message?.id ?: return@LaunchedEffect
        // Longer when there's something to tap.
        delay(if (message.action != null) 3_800 else 2_200)
        state.dismiss(id)
    }

    // Sea Glass: a sliver of clear glass with ink on it, not a dark pill. It
    // slides down, as things do there.
    val tokens = com.glasscast.app.ui.seaglass.LocalSea.current
    if (tokens != null) {
        AnimatedVisibility(
            visible = message != null,
            modifier = modifier.statusBarsPadding().padding(top = ToastTop.dp),
            enter = slideInVertically(spring(dampingRatio = 0.62f, stiffness = 420f)) { -it } +
                scaleIn(initialScale = 0.85f) + fadeIn(tween(140)),
            exit = slideOutVertically(tween(200)) { -it / 2 } + fadeOut(tween(180))
        ) {
            val m = shown ?: return@AnimatedVisibility
            ToastWords(
                m, tokens.ink, tokens.ink,
                Modifier.seaGlass(pigment = tokens.fog, recipe = com.glasscast.app.ui.seaglass.GlassRecipe.Quiet, seed = 61, dark = tokens.dark)
            ) { state.dismiss(m.id) }
        }
        return
    }

    /*
     * The other two: a drop out of the top of the screen (TopDrop). It falls
     * from the edge, lets go, and opens out sideways into the message; done,
     * it closes up and goes back in.
     */
    val fall = remember { Animatable(0f) }
    val open = remember { Animatable(0f) }
    val apart = remember { Animatable(0f) }
    val shake = remember { Animatable(0f) }
    LaunchedEffect(message?.id == null) {
        if (message != null) {
            shake.snapTo(0f)
            if (fall.value < 0.9f) {
                apart.snapTo(0f)
                fall.animateTo(1f, tween(210, easing = CubicBezierEasing(0.35f, 0.1f, 0.55f, 1f)))
            }
            launch { apart.animateTo(1f, tween(220, easing = CubicBezierEasing(0.16f, 0.55f, 0.35f, 1f))) }
            launch { shake.animateTo(0f, spring(0.42f, 520f, 0.001f), initialVelocity = 4f * (0.35f + 0.65f * Motion.bounce)) }
            open.animateTo(1f, spring(dampingRatio = 0.86f - 0.18f * Motion.bounce, stiffness = 340f, visibilityThreshold = 0.0005f))
        } else if (fall.value > 0f) {
            launch { open.animateTo(0f, tween(170, easing = FastOutSlowInEasing)) }
            delay(90)
            apart.snapTo(1f)
            fall.animateTo(0f, tween(210, easing = CubicBezierEasing(0.4f, 0f, 0.8f, 0.6f)))
            apart.snapTo(0f)
        }
    }
    val there by remember { derivedStateOf { fall.value > 0.001f } }
    val m = shown ?: return
    if (!there) return
    val liquid = com.glasscast.app.ui.liquid.LocalLiquid.current
    val ink = liquid?.tones?.onContainer ?: Color.White
    val fill = liquid?.tones?.container ?: Color(0xF02A292F)
    val clock = WindowInsets.statusBars.asPaddingValues().calculateTopPadding().value
    val drop = remember { TopDrop() }
    val path = remember { Path() }
    /** Where it is now, for the message at rest [w] by [h], in dp from the message's own top. */
    fun pose(w: Float, h: Float) {
        drop.edge = -(clock + ToastTop)
        val rest = clock + ToastTop + h / 2f
        val going = message == null
        if (apart.value <= 0f && !going) drop.hang(fall.value, rest, h / 2f)
        else drop.loose(
            if (going) -h / 2f - 4f + (rest + h / 2f + 4f) * fall.value else rest,
            h / 2f, h / 2f + (w / 2f - h / 2f) * open.value.coerceAtLeast(0f), if (going) 1f else apart.value, shake.value * (1f - open.value.coerceIn(0f, 1f))
        )
    }
    Box(modifier.statusBarsPadding().padding(top = ToastTop.dp)) {
        ToastWords(
            m, ink, if (liquid != null) ink else Color(0xFFD7B4F8),
            Modifier
                .then(
                    if (liquid != null) Modifier.meltGlass(backdrop, liquid.dark, blur = com.glasscast.app.ui.liquid.GlassFinish.buttonBlur) { d ->
                        val w = d.size.width / d.density
                        pose(w, d.size.height / d.density)
                        calm = 1f
                        finish = 1f
                        drop.glass(this, w / 2f, fill, if (backdrop != null) com.glasscast.app.ui.liquid.GlassFinish.Button else 0.96f, ink)
                    } else Modifier.drawBehind {
                        pose(size.width / density, size.height / density)
                        drop.trace(path, size.width / 2f, density)
                        drawPath(path, fill)
                    }
                )
                // The words are inside it, and come up as it opens.
                .drawWithContent {
                    val k = open.value.coerceIn(0f, 1f)
                    if (k < 0.35f) return@drawWithContent
                    val half = size.height / 2f + (size.width / 2f - size.height / 2f) * k
                    path.rewind()
                    path.addRoundRect(RoundRect(size.width / 2f - half, 0f, size.width / 2f + half, size.height, CornerRadius(size.height / 2f)))
                    clipPath(path) { this@drawWithContent.drawContent() }
                }
                .graphicsLayer { alpha = com.glasscast.app.ui.liquid.smooth(0.45f, 0.92f, open.value) }
        ) { state.dismiss(m.id) }
    }
}

/** How far under the clock a message rests. */
private const val ToastTop = 10f

/** What a message says, on whatever [body] it's on. */
@Composable
private fun ToastWords(m: ToastMessage, ink: Color, press: Color, body: Modifier, onDone: () -> Unit) {
        Row(
            Modifier
                .widthIn(max = 340.dp)
                .then(body)
                .padding(start = 6.dp, end = 18.dp, top = 6.dp, bottom = 6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            // With no cover to show, the icon stands in its place.
            val art = m.artUrl.isNotBlank()
            if (art) {
                Artwork(url = m.artUrl, sizeDp = 34.dp, corner = 17.dp)
                Spacer(Modifier.width(12.dp))
            }
            Icon(
                m.icon,
                contentDescription = null,
                tint = ink.copy(alpha = if (art) 0.8f else 1f),
                modifier = if (art) Modifier.size(18.dp) else Modifier.padding(start = 10.dp, top = 6.dp, bottom = 6.dp).size(22.dp)
            )
            Spacer(Modifier.width(if (art) 8.dp else 10.dp))
            Text(
                text = m.text,
                style = MaterialTheme.typography.titleSmall,
                color = ink,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f, fill = false)
            )
            val action = m.action
            if (action != null) {
                Spacer(Modifier.width(8.dp))
                Text(
                    text = action,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    // On the dark pill, the accent lightened; on glass, the ink.
                    color = press,
                    maxLines = 1,
                    modifier = Modifier
                        .clip(RoundedCornerShape(percent = 50))
                        .clickable {
                            m.onAction?.invoke()
                            onDone()
                        }
                        .padding(horizontal = 10.dp, vertical = 6.dp)
                )
            }
        }
}
