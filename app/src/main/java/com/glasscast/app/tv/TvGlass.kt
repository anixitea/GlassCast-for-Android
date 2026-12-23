package com.glasscast.app.tv

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.glasscast.app.ui.liquid.LiquidMaterial
import com.glasscast.app.ui.liquid.liquidGlass
import androidx.compose.foundation.shape.RoundedCornerShape

/**
 * Panels on TV are solid (but Material Glass's; see below). The blur is gone,
 * and that is the single biggest performance decision in this build.
 *
 * Haze works by copying the content behind a panel into a layer and blurring
 * it. On a phone that layer is a few hundred thousand pixels. On a 4K
 * television it is eight million, recopied every frame the content moves — and
 * `hazeSource` was wrapped around the *entire* scrolling page, so every scroll
 * of every list paid for a full-screen readback whether a panel was visible or
 * not.
 *
 * What the glass bought on a phone was depth against content sliding
 * underneath. On a TV the content behind these panels barely moves, so a solid
 * surface with a hairline edge reads nearly the same and costs nothing.
 */
@Composable
fun Modifier.tvPanel(
    corner: Dp,
    container: Color,
    border: Boolean = true
): Modifier {
    val shape = RoundedCornerShape(corner)
    // Material Glass: the phone's own glass, over what it covers ([LocalTvBehind]).
    // Here that's held still while the panel's up, so it's worked out once.
    val tones = tvTones()
    if (tones != null) return this
        .liquidGlass(LocalTvBehind.current, LiquidMaterial.slab(tones).copy(shadow = true), corner, dark = true)
        .clip(shape)
    return this
        .clip(shape)
        .background(container)
        .then(
            if (border) Modifier.border(1.dp, Color.White.copy(alpha = 0.10f), shape) else Modifier
        )
}
