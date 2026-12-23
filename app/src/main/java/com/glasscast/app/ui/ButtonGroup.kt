package com.glasscast.app.ui

import com.glasscast.app.ui.liquid.tonePiece
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import com.glasscast.app.ui.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.glasscast.app.ui.liquid.filled
import com.glasscast.app.ui.liquid.quiet
import com.glasscast.app.ui.seaglass.clearGlass

/**
 * A connected button group, Material 3 Expressive's shape, for transport
 * and for a show's actions.
 *
 * The buttons share a row with only a hairline between them, and only the
 * group's outer ends get the large radius; the inner corners are tight. That
 * is what makes three buttons read as one control with three parts rather than
 * three separate buttons that happen to be adjacent — the grouping is carried
 * by the shape, so no container or divider is needed.
 */
enum class GroupPosition { Start, Middle, End, Only }

private fun groupShape(position: GroupPosition, outer: Dp, inner: Dp) = when (position) {
    GroupPosition.Start -> RoundedCornerShape(outer, inner, inner, outer)
    GroupPosition.Middle -> RoundedCornerShape(inner)
    GroupPosition.End -> RoundedCornerShape(inner, outer, outer, inner)
    GroupPosition.Only -> RoundedCornerShape(outer)
}

@Composable
fun ButtonGroup(
    modifier: Modifier = Modifier,
    height: Dp = 64.dp,
    content: @Composable RowScope.() -> Unit
) {
    Row(
        modifier
            .fillMaxWidth()
            .height(height),
        // Material Glass: separate pieces of glass, with air between them.
        horizontalArrangement = Arrangement.spacedBy(if (com.glasscast.app.ui.liquid.LocalLiquid.current != null) 7.dp else 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        content = content
    )
}

/**
 * One segment of a group. Pressing squashes it slightly toward its neighbours
 * rather than showing a ripple — the Expressive press response, and one that
 * survives on a glass or artwork background where a ripple would be invisible.
 */
@Composable
fun RowScope.GroupButton(
    position: GroupPosition,
    container: Color,
    content: Color,
    icon: ImageVector? = null,
    label: String? = null,
    description: String = label.orEmpty(),
    weight: Float = 1f,
    iconSize: Dp = 26.dp,
    outerRadius: Dp = 30.dp,
    innerRadius: Dp = 10.dp,
    /** Overrides every corner — for a button whose shape carries meaning, like play. */
    cornerOverride: Dp? = null,
    enabled: Boolean = true,
    /** Composed inside the button: a menu that should grow out of it (2.3). */
    overlay: @Composable () -> Unit = {},
    onClick: () -> Unit
) {
    // A menu in [overlay] grows out of this button.
    val anchor = rememberMenuAnchor()
    // Sea Glass: each part is its own piece of glass. A quiet part is clear
    // glass, a colored one (play, an accent) glass in that color; the wide
    // middle is the most worn piece, as play is in the player.
    val tokens = com.glasscast.app.ui.seaglass.LocalSea.current
    if (tokens != null) {
        val tint = com.glasscast.app.ui.seaglass.LocalSeaTint.current
        val pigment = remember(container, tokens, tint) {
            com.glasscast.app.ui.seaglass.pigmentFor(container, tokens).let { if (it == tokens.fog) tokens.clearGlass(tint) else it }
        }
        val ink = if (enabled) pigment.ink else pigment.ink.copy(alpha = 0.4f)
        com.glasscast.app.ui.seaglass.GlassButton(
            onClick = onClick,
            pigment = pigment,
            dark = tokens.dark,
            enabled = enabled,
            recipe = if (weight > 1.5f) com.glasscast.app.ui.seaglass.GlassRecipe.Tumbled else com.glasscast.app.ui.seaglass.GlassRecipe.Pebble,
            seed = 11 + position.ordinal * 7,
            description = if (label == null) description else null,
            modifier = Modifier
                .weight(weight)
                .fillMaxHeight()
                .padding(horizontal = 3.dp)
                .menuAnchor(anchor)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (icon != null) {
                    Icon(imageVector = icon, contentDescription = null, tint = ink, modifier = Modifier.size(iconSize))
                }
                if (icon != null && label != null) Spacer(Modifier.width(8.dp))
                if (label != null) {
                    Text(text = label, style = MaterialTheme.typography.titleSmall, color = ink)
                }
            }
            androidx.compose.runtime.CompositionLocalProvider(LocalMenuAnchor provides anchor) { overlay() }
        }
        return
    }
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    FeltTaps(interaction)
    // In quickly and flat, out with a bounce (Motion.hold, Motion.release).
    val squash by animateFloatAsState(
        targetValue = if (pressed) 0.94f else 1f,
        animationSpec = if (pressed) Motion.hold() else Motion.release(),
        label = "groupPress"
    )
    // Material Glass: ovals either side of a filled, squarer middle. Pressed,
    // a part swells into its neighbors and squares off, and springs back.
    val liquid = com.glasscast.app.ui.liquid.LocalLiquid.current
    if (liquid != null) {
        val tones = liquid.tones
        val filled = weight > 1.5f
        val swell by animateFloatAsState(
            targetValue = if (pressed) 1f else 0f,
            animationSpec = if (pressed) Motion.hold() else Motion.release(),
            label = "groupSwell"
        )
        val body = if (filled) tones.filled() else tones.quiet()
        val ink = if (filled) tones.onPrimary else tones.onContainer
        val corner = (if (filled) 26.dp - 10.dp * swell else 36.dp - 18.dp * swell).coerceAtLeast(4.dp)
        Box(
            Modifier
                .weight((weight * (1f + (if (filled) 0.09f else 0.24f) * swell)).coerceAtLeast(0.1f))
                .fillMaxHeight()
                .menuAnchor(anchor)
                .tonePiece(if (enabled) body else body.copy(alpha = 0.5f), corner)
                .clip(RoundedCornerShape(corner))
                .clickable(enabled = enabled, interactionSource = interaction, indication = null, onClick = onClick),
            contentAlignment = Alignment.Center
        ) {
            val tint = if (enabled) ink else ink.copy(alpha = 0.4f)
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (icon != null) Icon(imageVector = icon, contentDescription = description, tint = tint, modifier = Modifier.size(iconSize))
                if (icon != null && label != null) Spacer(Modifier.width(8.dp))
                if (label != null) Text(text = label, style = MaterialTheme.typography.titleMedium, color = tint)
            }
            androidx.compose.runtime.CompositionLocalProvider(LocalMenuAnchor provides anchor) { overlay() }
        }
        return
    }
    val shape = cornerOverride?.let { RoundedCornerShape(it) }
        ?: groupShape(position, outerRadius, innerRadius)

    Box(
        Modifier
            .weight(weight)
            .fillMaxHeight()
            .menuAnchor(anchor)
            .graphicsLayer {
                scaleX = squash
                scaleY = squash
            }
            .clip(shape)
            .background(if (enabled) container else container.copy(alpha = container.alpha * 0.5f))
            .clickable(
                enabled = enabled,
                interactionSource = interaction,
                indication = null,
                onClick = onClick
            ),
        contentAlignment = Alignment.Center
    ) {
        val tint = if (enabled) content else content.copy(alpha = 0.35f)
        Row(verticalAlignment = Alignment.CenterVertically) {
            if (icon != null) {
                Icon(
                    imageVector = icon,
                    contentDescription = description,
                    tint = tint,
                    modifier = Modifier.size(iconSize)
                )
            }
            if (icon != null && label != null) Spacer(Modifier.width(8.dp))
            if (label != null) {
                Text(
                    text = label,
                    style = MaterialTheme.typography.titleMedium,
                    color = tint
                )
            }
        }
        androidx.compose.runtime.CompositionLocalProvider(LocalMenuAnchor provides anchor) { overlay() }
    }
}
