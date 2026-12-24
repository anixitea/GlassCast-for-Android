package com.glasscast.app.ui

import com.glasscast.app.ui.liquid.pagePiece
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SwitchColors
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import kotlinx.coroutines.delay
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.glasscast.app.ui.liquid.cardOf
import com.glasscast.app.ui.liquid.clear
import com.glasscast.app.ui.liquid.filled
import com.glasscast.app.ui.liquid.tonePiece
import com.glasscast.app.ui.liquid.pale
import com.glasscast.app.ui.liquid.quiet
import com.glasscast.app.ui.scenery.cardOnPicture
import com.glasscast.app.ui.scenery.hasPicture
import com.glasscast.app.ui.scenery.solidOnPicture
import com.glasscast.app.ui.seaglass.rowCard
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.abs
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.layout.widthIn
import androidx.compose.ui.unit.Dp
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.Icons

/**
 * The one repeated container. Rounded 18dp, onBackground at 10%, accent-tinted
 * at 20% when active. Speed, timer, filters, secondary actions.
 */
/**
 * A field's ground (a search bar, the library filter): [fallback], or in
 * Material Glass a piece of its glass. While it's being typed in ([typing]) it
 * takes a little of the accent, and that's all that says so: it had a line
 * round it, which was the hardest edge on a page without any.
 */
@Composable
fun Modifier.glassField(fallback: Color, corner: androidx.compose.ui.unit.Dp, typing: Boolean = false): Modifier {
    val liquid = com.glasscast.app.ui.liquid.LocalLiquid.current
    val sea = com.glasscast.app.ui.seaglass.LocalSea.current
    val shape = RoundedCornerShape(corner)
    val own = liquid?.tones?.cardHigh ?: fallback
    val fill by androidx.compose.animation.animateColorAsState(
        if (typing) androidx.compose.ui.graphics.lerp(own, MaterialTheme.colorScheme.primary, TYPING) else own,
        androidx.compose.animation.core.tween(220), label = "field"
    )
    return if (liquid != null) this.pagePiece(fill, corner)
    // Sea Glass's fields have the hairline all its cards have.
    else this.clip(shape).background(fill).then(if (sea != null) Modifier.border(0.75.dp, sea.hairline, shape) else Modifier)
}

/** How far a field goes toward the accent while it's typed in. */
private const val TYPING = 0.13f

/** How much a button matters where it is: the one that's pressed, any other, a round one on a colored card, or a small one set into a card. */
enum class ButtonGlass { Filled, Quiet, Pale, Clear }

/**
 * What a button that's part of a page is made of: in Material Glass a piece of
 * glass in one of the look's own tones (tonePiece), in the other looks
 * [fallback] in [shape], as they were. What's written on it is [buttonInk].
 */
@Composable
fun Modifier.buttonGlass(
    fallback: Color,
    shape: androidx.compose.ui.graphics.Shape = RoundedCornerShape(percent = 50),
    kind: ButtonGlass = ButtonGlass.Quiet,
    /** Its corner in Material Glass, where nearly everything is a capsule. */
    corner: Dp = 999.dp,
    enabled: Boolean = true
): Modifier {
    val glass = com.glasscast.app.ui.liquid.LocalLiquid.current?.tones ?: return this.clip(shape).background(fallback)
    val fill = when (kind) {
        ButtonGlass.Filled -> glass.filled()
        ButtonGlass.Quiet -> glass.quiet()
        ButtonGlass.Pale -> glass.pale()
        ButtonGlass.Clear -> glass.clear()
    }
    return this
        .tonePiece(if (enabled) fill else fill.copy(alpha = fill.alpha * 0.45f), corner)
        .clip(if (corner >= 100.dp) RoundedCornerShape(percent = 50) else RoundedCornerShape(corner))
}

/** What's written on [buttonGlass]; [fallback] in the other looks. */
@Composable
fun buttonInk(fallback: Color, kind: ButtonGlass = ButtonGlass.Quiet): Color {
    val glass = com.glasscast.app.ui.liquid.LocalLiquid.current?.tones ?: return fallback
    return if (kind == ButtonGlass.Filled) glass.onPrimary else glass.onContainer
}

/** An episode's length (or time left) on a row: a quiet pill, or in Material Glass a capsule with a play symbol. */
@Composable
fun LengthPill(label: String, modifier: Modifier = Modifier) {
    val liquid = com.glasscast.app.ui.liquid.LocalLiquid.current
    if (liquid != null) {
        com.glasscast.app.ui.liquid.LiquidLengthCapsule(label, liquid, modifier)
        return
    }
    val sea = com.glasscast.app.ui.seaglass.LocalSea.current
    val ink = sea?.ink ?: MaterialTheme.colorScheme.onSurface
    androidx.compose.foundation.layout.Row(
        modifier
            .clip(RoundedCornerShape(percent = 50))
            .background(if (sea != null) com.glasscast.app.ui.seaglass.quietFill(sea) else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.10f))
            .then(if (sea != null) Modifier.border(0.75.dp, sea.hairline, RoundedCornerShape(percent = 50)) else Modifier)
            .padding(start = 9.dp, end = 13.dp, top = 6.dp, bottom = 6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(Icons.Filled.PlayArrow, contentDescription = null, tint = ink, modifier = Modifier.size(17.dp))
        androidx.compose.foundation.layout.Spacer(Modifier.size(4.dp))
        Text(label, style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold), color = ink, maxLines = 1)
    }
}

@Composable
fun Pill(
    label: String,
    active: Boolean = false,
    accent: Color = MaterialTheme.colorScheme.primary,
    contentPadding: PaddingValues = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
    modifier: Modifier = Modifier,
    /**
     * Tabs (2.5): the lit pill filled with the ink color and its label in the
     * ground's, so which one is chosen reads at a glance whatever the accent
     * (a grey cover's accent barely differs from the unlit fill).
     */
    solid: Boolean = false,
    icon: androidx.compose.ui.graphics.vector.ImageVector? = null,
    onClick: (() -> Unit)? = null
) {
    // Sea Glass: the lit pill is a capsule of glass in the accent's color, the
    // others a quiet groove with a hairline.
    val tokens = com.glasscast.app.ui.seaglass.LocalSea.current
    if (tokens != null) {
        SeaPill(label, active, accent, contentPadding, modifier, onClick, tokens, icon)
        return
    }
    val liquid = com.glasscast.app.ui.liquid.LocalLiquid.current
    if (liquid != null) {
        // The chosen one filled with the accent.
        Box(
            modifier
                .pagePiece(if (active) liquid.tones.filled() else liquid.tones.chip, solid = active)
                .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
                .padding(contentPadding),
            contentAlignment = Alignment.Center
        ) {
            PillLabel(label, icon, if (active) liquid.tones.onPrimary else liquid.tones.onContainer, active)
        }
        return
    }
    val ink = MaterialTheme.colorScheme.onSurface
    val bg = when {
        active && solid -> ink.copy(alpha = 0.92f)
        active -> accent.copy(alpha = 0.20f)
        else -> MaterialTheme.colorScheme.onBackground.copy(alpha = 0.10f)
    }

    Box(
        modifier
            .solidOnPicture(RoundedCornerShape(18.dp))
            .clip(RoundedCornerShape(18.dp))
            .background(bg)
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
            .padding(contentPadding),
        contentAlignment = Alignment.Center
    ) {
        PillLabel(
            label, icon,
            color = when {
                active && solid -> if (ink.luminance() > 0.5f) Color(0xFF111114) else Color.White
                active -> accent
                else -> ink.copy(alpha = if (solid) 0.78f else 1f)
            },
            active = active
        )
    }
}

/** What a [Pill] says, after its symbol if it has one. */
@Composable
private fun PillLabel(label: String, icon: androidx.compose.ui.graphics.vector.ImageVector?, color: Color, active: Boolean, modifier: Modifier = Modifier) {
    androidx.compose.foundation.layout.Row(modifier, verticalAlignment = Alignment.CenterVertically) {
        if (icon != null) {
            Icon(icon, contentDescription = null, tint = color, modifier = Modifier.size(18.dp))
            androidx.compose.foundation.layout.Spacer(Modifier.size(7.dp))
        }
        Text(
            text = label,
            style = MaterialTheme.typography.titleSmall,
            color = color,
            fontWeight = if (active) FontWeight.SemiBold else FontWeight.Medium,
            maxLines = 1,
            overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun SeaPill(
    label: String,
    active: Boolean,
    accent: Color,
    contentPadding: PaddingValues,
    modifier: Modifier,
    onClick: (() -> Unit)?,
    tokens: com.glasscast.app.ui.seaglass.SeaTokens,
    icon: androidx.compose.ui.graphics.vector.ImageVector? = null
) {
    val text: @Composable () -> Unit = {
        PillLabel(
            label, icon,
            color = if (active) com.glasscast.app.ui.seaglass.rememberPigment(accent, tokens.dark).ink else tokens.ink,
            active = active,
            modifier = Modifier.padding(contentPadding)
        )
    }
    if (active) {
        val pigment = com.glasscast.app.ui.seaglass.rememberPigment(accent, tokens.dark)
        if (onClick != null) {
            com.glasscast.app.ui.seaglass.GlassButton(
                onClick = onClick,
                pigment = pigment,
                dark = tokens.dark,
                recipe = com.glasscast.app.ui.seaglass.GlassRecipe.Quiet,
                seed = label.hashCode(),
                modifier = modifier
            ) { text() }
        } else {
            com.glasscast.app.ui.seaglass.GlassSurface(
                pigment = pigment,
                dark = tokens.dark,
                seed = label.hashCode(),
                modifier = modifier
            ) { text() }
        }
    } else {
        Box(
            modifier
                .solidOnPicture()
                .clip(RoundedCornerShape(percent = 50))
                .background(com.glasscast.app.ui.seaglass.quietFill(tokens))
                .border(0.75.dp, tokens.hairline, RoundedCornerShape(percent = 50))
                .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier),
            contentAlignment = Alignment.Center
        ) { text() }
    }
}

/**
 * The app's switch: Material's in the Original look, the same in glass in
 * Material Glass, a glass bead in a channel in Sea Glass. [accent] colors it where a screen has its own (the
 * player's panel, a show's sheet).
 */
@Composable
fun AppSwitch(
    checked: Boolean,
    onCheckedChange: ((Boolean) -> Unit)?,
    modifier: Modifier = Modifier,
    colors: SwitchColors = glassSwitchColors(),
    accent: Color? = null
) {
    val tokens = com.glasscast.app.ui.seaglass.LocalSea.current
    val haptics = rememberHaptics()
    val change = onCheckedChange
    @Suppress("NAME_SHADOWING")
    val onCheckedChange: ((Boolean) -> Unit)? = if (change == null) null else ({ to ->
        haptics.play(if (to) Haptic.ToggleOn else Haptic.ToggleOff)
        change(to)
    })
    if (tokens != null) {
        com.glasscast.app.ui.seaglass.SeaSwitch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            tokens = tokens,
            pigment = accent?.let { com.glasscast.app.ui.seaglass.rememberPigment(it, tokens.dark) } ?: tokens.brand,
            modifier = modifier
        )
    } else if (com.glasscast.app.ui.liquid.LocalLiquid.current != null) {
        com.glasscast.app.ui.liquid.GlassSwitch(checked, onCheckedChange, com.glasscast.app.ui.liquid.LocalLiquid.current!!.tones, modifier)
    } else {
        androidx.compose.material3.Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            colors = colors,
            modifier = modifier
        )
    }
}

/** Hairline rule. One physical-ish line, not Material's 1dp divider. */
@Composable
fun Hairline(modifier: Modifier = Modifier, alpha: Float = 1f) {
    Box(
        modifier
            .fillMaxWidth()
            .height(0.5.dp)
            .background(MaterialTheme.colorScheme.outline.copy(alpha = alpha))
    )
}

/** 1:02:03 or 12:34. Never -0:00 — that shape is what a zero duration looks like. */
fun formatTime(ms: Long): String {
    if (ms <= 0) return "0:00"
    val total = ms / 1000
    val h = total / 3600
    val m = (total % 3600) / 60
    val s = total % 60
    return if (h > 0) String.format(Locale.US, "%d:%02d:%02d", h, m, s)
    else String.format(Locale.US, "%d:%02d", m, s)
}

fun formatRemaining(positionMs: Long, durationMs: Long): String {
    if (durationMs <= 0) return "--:--"
    return "-" + formatTime((durationMs - positionMs).coerceAtLeast(0))
}

/** "3m26s" — the chapter-list shape, reused for episode length. */
fun formatCompact(ms: Long): String {
    if (ms <= 0) return ""
    val total = ms / 1000
    val h = total / 3600
    val m = (total % 3600) / 60
    return when {
        h > 0 && m > 0 -> "${h}h ${m}m"
        h > 0 -> "${h}h"
        m > 0 -> "${m}m"
        else -> "${total}s"
    }
}

private val dayFormat = SimpleDateFormat("d MMM", Locale.getDefault())
private val yearFormat = SimpleDateFormat("d MMM yyyy", Locale.getDefault())

fun formatDate(epochMs: Long): String {
    if (epochMs <= 0) return ""
    val now = System.currentTimeMillis()
    val days = abs(now - epochMs) / 86_400_000L
    return when {
        days < 1 -> tr("Today")
        days < 2 -> tr("Yesterday")
        days < 330 -> dayFormat.format(Date(epochMs))
        else -> yearFormat.format(Date(epochMs))
    }
}

/** Strips the HTML that feeds put in <description> so list rows stay one line. */
fun stripHtml(raw: String): String =
    raw.replace(Regex("<[^>]*>"), " ")
        .replace("&nbsp;", " ")
        .replace("&amp;", "&")
        .replace("&quot;", "\"")
        .replace("&#39;", "'")
        .replace("&lt;", "<")
        .replace("&gt;", ">")
        .replace(Regex("\\s+"), " ")
        .trim()

/**
 * Ask for focus once the node actually exists.
 *
 * `FocusRequester.requestFocus()` throws if the requester is not attached to a
 * composed node, and on this screen that is the normal case rather than the
 * exception: a rail tap changes the tab and asks the *new* screen for focus in
 * the same frame, before it has composed. Worse, most of these requesters live
 * on the first item of a lazy list, which does not exist until that list
 * measures — and stops existing again once it scrolls away.
 *
 * So: try, yield a frame, try again, and give up quietly. Focus landing a frame
 * late is invisible; an exception is not.
 */
suspend fun FocusRequester.requestWhenReady(attempts: Int = 6): Boolean {
    val clock = kotlin.coroutines.coroutineContext[androidx.compose.runtime.MonotonicFrameClock]
    repeat(attempts) {
        if (runCatching { requestFocus() }.isSuccess) return true
        // A frame, and not just a while: it's there once the page has been laid
        // out, and a big page can take longer over that than all six tries did.
        clock?.withFrameNanos { }
        delay(40)
    }
    // Nothing by that name turned up. Few callers mind.
    return false
}

/** Fire-and-forget version for callbacks, where there is no scope to suspend in. */
fun FocusRequester.requestSafely() {
    runCatching { requestFocus() }
}

/**
 * A list's reading width: at most [max] wide, centered. A phone is narrower
 * than that and sees no change; on a tablet a list stops stretching edge to
 * edge.
 */
fun Modifier.readableWidth(max: Dp = 720.dp): Modifier = this
    .fillMaxWidth()
    .wrapContentWidth(Alignment.CenterHorizontally)
    .widthIn(max = max)
    .fillMaxWidth()

/**
 * How far a page's big title has gone up under the top bar: 0 at rest, 1
 * after 100dp of scroll (or once the first item is gone). It used to be raw
 * pixels over 190, which on a dense phone is only about 70dp.
 */
@androidx.compose.runtime.Composable
fun rememberTitleCollapse(index: () -> Int, offset: () -> Int): androidx.compose.runtime.State<Float> {
    val travel = with(androidx.compose.ui.platform.LocalDensity.current) { 100.dp.toPx() }
    return androidx.compose.runtime.remember(travel) {
        androidx.compose.runtime.derivedStateOf {
            if (index() > 0) 1f else (offset() / travel).coerceIn(0f, 1f)
        }
    }
}

/**
 * The big title fades as it goes up, and is gone by 0.5, before the top bar's
 * small title starts arriving at 0.55, so the two never show at once. Read in
 * the layer, so scrolling doesn't recompose the page.
 */
fun Modifier.bigTitleFade(collapse: () -> Float): Modifier =
    this.graphicsLayer { alpha = (1f - collapse() / 0.5f).coerceIn(0f, 1f) }

/**
 * The app's switch colors. Material's defaults draw an off switch's thumb and
 * rim in the theme's outline color, and the light theme's outline is the same
 * gray as the switch's track, so an off switch was an empty oval. Off is now
 * a gray thumb inside a rimmed track, in light and dark alike; on is the
 * accent with a white thumb (dark on a pale custom accent).
 */
@Composable
internal fun glassSwitchColors(accent: Color = MaterialTheme.colorScheme.primary): SwitchColors {
    val ink = MaterialTheme.colorScheme.onSurface
    return SwitchDefaults.colors(
        checkedTrackColor = accent,
        checkedThumbColor = if (accent.luminance() > 0.6f) Color(0xFF16141A) else Color.White,
        checkedBorderColor = accent,
        uncheckedTrackColor = ink.copy(alpha = 0.06f),
        uncheckedThumbColor = ink.copy(alpha = 0.42f),
        uncheckedBorderColor = ink.copy(alpha = 0.26f)
    )
}

/**
 * The small heading over a group, in the accent, or in the page's ink where
 * there's a picture behind it. Sea Glass sets it in its serif, a size up.
 */
@Composable
internal fun Caption(
    text: String,
    modifier: Modifier = Modifier,
    color: Color = Color.Unspecified
) {
    val sea = com.glasscast.app.ui.seaglass.LocalSea.current
    Text(
        text = text,
        style = if (sea != null) MaterialTheme.typography.titleMedium.copy(fontFamily = com.glasscast.app.ui.theme.SeaSerif, fontWeight = FontWeight.Normal, fontSize = androidx.compose.ui.unit.TextUnit(18f, androidx.compose.ui.unit.TextUnitType.Sp))
        else MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
        color = if (color != Color.Unspecified) color else if (sea != null) sea.ink else if (hasPicture()) MaterialTheme.colorScheme.onBackground else MaterialTheme.colorScheme.primary,
        maxLines = 1,
        overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
        modifier = modifier
    )
}

/**
 * Whether this look's lists are Material's: groups of cards a hair apart.
 * Sea Glass's are separate cards of paper.
 */
@Composable
internal fun inGroups(): Boolean = com.glasscast.app.ui.seaglass.LocalSea.current == null

/** Half of what's between two rows of a list: a hair in a group, and a little more between Sea Glass's cards. */
@Composable
internal fun rowGap(): Dp = if (inGroups()) 1.5.dp else 3.dp

/** The color [groupedRow] and Sea Glass's cards are given for a show: Original fills with it as it is, the other two make their own of it. */
@Composable
internal fun rowColor(colors: ArtworkColors): Color {
    if (com.glasscast.app.ui.liquid.LocalLiquid.current != null || !inGroups()) return colors.meshAccent
    val dark = com.glasscast.app.ui.theme.LocalIsDark.current
    return androidx.compose.runtime.remember(colors, dark) {
        // A white cover's ground is gray, and so was its row, beside all the
        // others in color. Then it's what color there is on the cover.
        val own = FloatArray(3)
        androidx.core.graphics.ColorUtils.colorToHSL(colors.elevated.toArgb(), own)
        val accent = FloatArray(3)
        androidx.core.graphics.ColorUtils.colorToHSL(colors.meshAccent.toArgb(), accent)
        if (own[1] >= 0.10f || accent[1] < 0.16f) colors.elevated
        else Color(androidx.core.graphics.ColorUtils.HSLToColor(floatArrayOf(accent[0], accent[1].coerceAtMost(0.46f), if (dark) 0.24f else 0.83f)))
    }
}

/**
 * Material's lists (Material Glass, and since 2.7 Original): one group of flat
 * cards a hair apart, its ends round and its middles nearly square, the one
 * playing standing out of it round on every corner. [color] is whose row it
 * is ([rowColor]), or Unspecified for the page's own. Null in Sea Glass.
 */
@Composable
internal fun groupedRow(color: Color, playing: Boolean, first: Boolean, last: Boolean, anchor: MenuAnchor? = null): Modifier? {
    if (!inGroups()) return null
    val liquid = com.glasscast.app.ui.liquid.LocalLiquid.current
    val (t, f) = groupedCorners(playing, first, last)
    // Held for its menu it lifts out of the group, and is cut to its own corners there.
    if (anchor != null) {
        anchor.corner = maxOf(20.dp, t)
        anchor.foot = maxOf(20.dp, f)
    }
    val scheme = MaterialTheme.colorScheme
    val fill = if (liquid != null) {
        if (playing) liquid.tones.lit else if (color == Color.Unspecified) liquid.card else androidx.compose.runtime.remember(color, liquid.tones) { liquid.tones.cardOf(color) }
    } else {
        val own = if (color == Color.Unspecified) scheme.surfaceContainerHigh else color
        if (playing) livelier(own, scheme.primary, com.glasscast.app.ui.theme.LocalIsDark.current) else own
    }
    return Modifier.rowLook(RowLook(fill, t, f, onPicture = true))
}

/**
 * A row's color while its episode plays: more of its own. Mixing [accent] into
 * it made gray of the two when they were opposites, a red one and a teal row,
 * so only a row with next to no color takes from that.
 */
internal fun livelier(own: Color, accent: Color, dark: Boolean): Color {
    val hsv = FloatArray(3)
    android.graphics.Color.colorToHSV(own.toArgb(), hsv)
    if (hsv[1] < 0.05f) return androidx.compose.ui.graphics.lerp(own, accent, if (dark) 0.24f else 0.17f)
    if (dark) hsv[2] = (hsv[2] * 1.3f + 0.05f).coerceAtMost(0.5f)
    else {
        hsv[1] = (hsv[1] * 1.5f + 0.04f).coerceAtMost(0.55f)
        hsv[2] *= 0.96f
    }
    return Color(android.graphics.Color.HSVToColor(hsv)).copy(alpha = own.alpha)
}

/**
 * Sea Glass: the card of an episode or a show that's a plain line of its page
 * (Continue Listening, what Search finds) while there's a picture behind that
 * page, in its show's color as Latest and Downloads have theirs. Null without
 * a picture, and in the other looks, where it has one already ([groupedRow]).
 */
@Composable
internal fun lineCard(artUrl: String): Modifier? {
    if (inGroups() || !hasPicture()) return null
    val (colors, _) = rememberArtworkColors(artUrl)
    val wash by androidx.compose.animation.animateColorAsState(colors.meshAccent, androidx.compose.animation.core.tween(400), label = "lineCard")
    return Modifier.rowCard(wash)
}

/** What's on a row's card steps back once it's been played. */
@Composable
internal fun Modifier.playedFade(played: Boolean): Modifier {
    val k by androidx.compose.animation.core.animateFloatAsState(if (played) 0.55f else 1f, androidx.compose.animation.core.tween(340), label = "played")
    return graphicsLayer { alpha = k }
}

/** A row's upper and lower corners in a group, on their way to where they should be. */
@Composable
internal fun groupedCorners(playing: Boolean, first: Boolean, last: Boolean): Pair<Dp, Dp> {
    val top by androidx.compose.animation.core.animateDpAsState(if (playing) 30.dp else if (first) 26.dp else 7.dp, Motion.slowSpatial(), label = "rowTop")
    val foot by androidx.compose.animation.core.animateDpAsState(if (playing) 30.dp else if (last) 26.dp else 7.dp, Motion.slowSpatial(), label = "rowFoot")
    return top.coerceAtLeast(0.dp) to foot.coerceAtLeast(0.dp)
}
