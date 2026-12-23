package com.glasscast.app.ui.liquid

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import com.glasscast.app.ui.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp

/**
 * Material's switch in the look's own tones: the track fills with the accent,
 * and the knob slides along it, larger when it's on and larger again under a
 * finger, with a check on it when it's on.
 */
@Composable
fun GlassSwitch(
    checked: Boolean,
    onCheckedChange: ((Boolean) -> Unit)?,
    tones: GlassTones,
    modifier: Modifier = Modifier,
    enabled: Boolean = true
) {
    val travel by animateFloatAsState(
        targetValue = if (checked) 1f else 0f,
        animationSpec = spring(dampingRatio = 0.72f, stiffness = 520f),
        label = "glassSwitch"
    )
    val soft = softPieces
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val held by animateFloatAsState(
        targetValue = if (pressed) 1f else 0f,
        animationSpec = spring(dampingRatio = 0.7f, stiffness = 700f),
        label = "glassSwitchHeld"
    )
    Box(
        modifier
            .size(width = 52.dp, height = 32.dp)
            .graphicsLayer { alpha = if (enabled) 1f else 0.4f }
            .then(
                if (onCheckedChange != null) Modifier.toggleable(
                    value = checked,
                    enabled = enabled,
                    role = Role.Switch,
                    interactionSource = interaction,
                    indication = null,
                    onValueChange = onCheckedChange
                ) else Modifier
            )
            .drawBehind {
                val on = travel.coerceIn(0f, 1f)
                fun round(l: Float, t: Float, r: Float, b: Float) =
                    androidx.compose.ui.geometry.RoundRect(l, t, r, b, CornerRadius((b - t) / 2f))
                drawTonePiece(round(0f, 0f, size.width, size.height), androidx.compose.ui.graphics.lerp(tones.onContainer.copy(alpha = 0.14f), tones.filled(), on), soft)
                val r = (9.dp + 3.dp * on + 2.dp * held).toPx()
                val x = size.height / 2f + (size.width - size.height) * travel
                val y = size.height / 2f
                drawTonePiece(round(x - r, y - r, x + r, y + r), androidx.compose.ui.graphics.lerp(tones.onContainer.copy(alpha = 0.72f), tones.onPrimary, on), soft)
            }
    ) {
        Icon(
            Icons.Filled.Check,
            contentDescription = null,
            tint = tones.primary,
            modifier = Modifier
                .align(Alignment.CenterEnd)
                .padding(end = 8.dp)
                .size(16.dp)
                .graphicsLayer { alpha = ((travel - 0.6f) / 0.4f).coerceIn(0f, 1f) }
        )
    }
}

/**
 * An episode's length, as the button that plays it: a play symbol and the
 * time, on a clear piece of glass set into the card.
 */
@androidx.compose.runtime.Composable
fun LiquidLengthCapsule(label: String, t: LiquidTokens, modifier: Modifier = Modifier) {
    val ink = t.tones.onContainer
    androidx.compose.foundation.layout.Row(
        modifier
            .tonePiece(t.tones.clear(), light = 0.7f)
            .padding(start = 9.dp, end = 13.dp, top = 6.dp, bottom = 6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(Icons.Filled.PlayArrow, contentDescription = null, tint = ink, modifier = Modifier.size(17.dp))
        androidx.compose.foundation.layout.Spacer(Modifier.size(4.dp))
        androidx.compose.material3.Text(
            text = label,
            style = androidx.compose.material3.MaterialTheme.typography.labelLarge.copy(
                fontWeight = androidx.compose.ui.text.font.FontWeight.SemiBold
            ),
            color = ink,
            maxLines = 1
        )
    }
}

/**
 * A round button of real glass floating over a page, refracting the page's
 * own backdrop (rememberPageBackdrop): Apple's toolbar buttons. It gives a
 * little under the finger.
 */
@androidx.compose.runtime.Composable
fun LiquidGlassButton(
    backdrop: LiquidBackdrop?,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    description: String,
    dark: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    val look = LocalLiquid.current ?: return
    val tones = look.tones(dark)
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    com.glasscast.app.ui.FeltTaps(interaction)
    val squash by animateFloatAsState(
        targetValue = if (pressed) 0.9f else 1f,
        animationSpec = spring(dampingRatio = 0.6f, stiffness = 600f),
        label = "glassButton"
    )
    Box(
        modifier
            .size(44.dp)
            .graphicsLayer {
                scaleX = squash
                scaleY = squash
            }
            .liquidGlass(backdrop, LiquidMaterial.regular(tones), dark = dark)
            .clip(CircleShape)
            .clickable(interactionSource = interaction, indication = null, onClick = onClick)
            .semantics {
                contentDescription = description
                role = Role.Button
            },
        contentAlignment = Alignment.Center
    ) {
        Icon(icon, contentDescription = null, tint = tones.onContainer, modifier = Modifier.size(22.dp))
    }
}
