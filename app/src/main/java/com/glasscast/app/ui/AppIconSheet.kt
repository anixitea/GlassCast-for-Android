package com.glasscast.app.ui

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import com.glasscast.app.ui.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.glasscast.app.data.AppIcon
import com.glasscast.app.data.AppIcons
import com.glasscast.app.data.IconFamily
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** An icon's name, in the phone's language. */
fun appIconName(icon: AppIcon): String = when (icon) {
    AppIcon.ORIGINAL -> tr("Original")
    AppIcon.MIDNIGHT -> tr("Midnight")
    AppIcon.PAPER -> tr("Paper")
    AppIcon.SEA_GLASS -> tr("Sea Glass")
    AppIcon.PEBBLE -> tr("Pebble")
    AppIcon.SHORE -> tr("Shore")
    AppIcon.TIDE -> tr("Tide")
    AppIcon.LAGOON -> tr("Lagoon")
    AppIcon.ROSE -> tr("Rose")
    AppIcon.AMBER -> tr("Amber")
    AppIcon.MINT -> tr("Mint")
    AppIcon.LIQUID_GLASS -> tr("Material")
    AppIcon.PRISM -> tr("Bloom")
    AppIcon.CLEAR -> tr("Lilac")
    AppIcon.DARK -> tr("Night")
    AppIcon.OCEAN -> tr("Ocean")
    AppIcon.EMBER -> tr("Ember")
    AppIcon.EMERALD -> tr("Emerald")
    AppIcon.GRAPHITE -> tr("Graphite")
}

private fun familyName(family: IconFamily): String = when (family) {
    IconFamily.ORIGINAL -> tr("Original")
    IconFamily.SEA_GLASS -> tr("Sea Glass")
    IconFamily.LIQUID_GLASS -> tr("Material Glass")
}

/**
 * The icon as a launcher shows it: the middle 72 of its 108dp, in [shape]
 * (AppIconShape in the picker; the launcher's own mask decides on the home
 * screen).
 */
@Composable
fun AppIconImage(icon: AppIcon, size: Dp, shape: Shape, modifier: Modifier = Modifier) {
    Box(
        modifier
            .size(size)
            .clip(shape)
    ) {
        Image(
            painter = painterResource(icon.preview),
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer {
                    scaleX = 1.5f
                    scaleY = 1.5f
                }
        )
    }
}

/**
 * The shape the icons are previewed in: a phone's rounded square, whose
 * corners ease into its sides instead of starting where a circle's arc does.
 */
val AppIconShape: Shape = object : Shape {
    override fun createOutline(
        size: androidx.compose.ui.geometry.Size,
        layoutDirection: androidx.compose.ui.unit.LayoutDirection,
        density: androidx.compose.ui.unit.Density
    ): androidx.compose.ui.graphics.Outline {
        val w = size.width
        val h = size.height
        val r = minOf(w, h) * 0.2237f
        val path = androidx.compose.ui.graphics.Path()
        // One corner, as points from it along its two sides, in radii.
        fun corner(x: Float, y: Float, ax: Float, ay: Float, bx: Float, by: Float) {
            // (ax, ay) is the way in along the first side, (bx, by) the way out along the second.
            fun px(i: Float, o: Float) = x - ax * i * r + bx * o * r
            fun py(i: Float, o: Float) = y - ay * i * r + by * o * r
            path.lineTo(px(1.52866f, 0f), py(1.52866f, 0f))
            path.cubicTo(px(1.08849f, 0f), py(1.08849f, 0f), px(0.86841f, 0f), py(0.86841f, 0f), px(0.63149f, 0.07491f), py(0.63149f, 0.07491f))
            path.cubicTo(px(0.37282f, 0.16906f), py(0.37282f, 0.16906f), px(0.16906f, 0.37282f), py(0.16906f, 0.37282f), px(0.07491f, 0.63149f), py(0.07491f, 0.63149f))
            path.cubicTo(px(0f, 0.86841f), py(0f, 0.86841f), px(0f, 1.08849f), py(0f, 1.08849f), px(0f, 1.52866f), py(0f, 1.52866f))
        }
        path.moveTo(w / 2f, 0f)
        corner(w, 0f, 1f, 0f, 0f, 1f)
        corner(w, h, 0f, 1f, -1f, 0f)
        corner(0f, h, -1f, 0f, 0f, -1f)
        corner(0f, 0f, 0f, -1f, 1f, 0f)
        path.close()
        return androidx.compose.ui.graphics.Outline.Generic(path)
    }
}

/**
 * Settings > Appearance > App icon: the row, with the icon that's on, and
 * the picker it opens. Which icon is on is read from the package manager
 * (data/AppIcons), off the main thread.
 */
@Composable
internal fun AppIconRow() {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var current by remember { mutableStateOf<AppIcon?>(null) }
    var open by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        current = withContext(Dispatchers.IO) { AppIcons.current(context.applicationContext) }
    }
    val shown = current ?: AppIcon.ORIGINAL
    Row(
        Modifier
            .fillMaxWidth()
            .clickable { open = true }
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        // Round here, among the round badges of the rows beside it.
        AppIconImage(shown, size = 32.dp, shape = CircleShape)
        Spacer(Modifier.width(14.dp))
        Text(
            text = tr("App Icon"),
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.Medium,
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f)
        )
        Spacer(Modifier.width(10.dp))
        Text(
            text = appIconName(shown),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1
        )
        Spacer(Modifier.width(4.dp))
        Chevron()
    }
    if (open) {
        AppIconSheet(
            current = shown,
            onPick = { icon ->
                current = icon
                val app = context.applicationContext
                scope.launch(Dispatchers.IO) {
                    if (AppIcons.set(app, icon)) com.glasscast.app.Shortcuts.publish(app)
                }
            },
            onDismiss = { open = false }
        )
    }
}

/**
 * The icons, in the three families: a grid, the chosen one ringed in the accent.
 */
@Composable
fun AppIconSheet(current: AppIcon, onPick: (AppIcon) -> Unit, onDismiss: () -> Unit) {
    val haptics = rememberHaptics()
    val liquid = com.glasscast.app.ui.liquid.LocalLiquid.current
    val sea = com.glasscast.app.ui.seaglass.LocalSea.current
    val accent = MaterialTheme.colorScheme.primary
    fun pick(icon: AppIcon) {
        if (icon != current) haptics.play(Haptic.Select)
        onPick(icon)
    }
    SheetPanel(onDismiss = onDismiss, title = tr("App Icon"), tall = true) { _, _ ->
        Column(Modifier.fillMaxWidth()) {
            IconFamily.entries.forEach { family ->
                val icons = AppIcon.entries.filter { it.family == family }
                Caption(
                    familyName(family),
                    Modifier.padding(start = 14.dp, top = if (family.ordinal == 0) 2.dp else 16.dp, bottom = 8.dp)
                )
                // Four to a row, in a card like Settings' groups.
                Column(
                    Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(24.dp))
                        .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                        .then(if (sea != null) Modifier.border(0.75.dp, sea.hairline, RoundedCornerShape(24.dp)) else Modifier)
                        .padding(vertical = 10.dp, horizontal = 6.dp)
                ) {
                    icons.chunked(4).forEach { row ->
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Start) {
                            row.forEach { icon ->
                                val on = icon == current
                                Column(
                                    Modifier
                                        .weight(1f)
                                        .clip(RoundedCornerShape(16.dp))
                                        .clickable { pick(icon) }
                                        .semantics {
                                            role = Role.RadioButton
                                            selected = on
                                        }
                                        .padding(vertical = 8.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        if (on) {
                                            Box(
                                                Modifier
                                                    .size(70.dp)
                                                    .border(2.5.dp, accent, AppIconShape)
                                            )
                                        }
                                        AppIconImage(icon, 58.dp, AppIconShape)
                                        if (on) {
                                            Box(
                                                Modifier
                                                    .align(Alignment.TopEnd)
                                                    .size(20.dp)
                                                    .clip(CircleShape)
                                                    .background(accent),
                                                contentAlignment = Alignment.Center
                                            ) {
                                                Icon(
                                                    Icons.Filled.Check,
                                                    contentDescription = null,
                                                    tint = MaterialTheme.colorScheme.onPrimary,
                                                    modifier = Modifier.size(13.dp)
                                                )
                                            }
                                        }
                                    }
                                    Spacer(Modifier.height(8.dp))
                                    Text(
                                        text = appIconName(icon),
                                        style = if (sea != null && on) com.glasscast.app.ui.seaglass.rowTitleStyle().copy(fontSize = 14.sp)
                                        else MaterialTheme.typography.labelLarge,
                                        fontWeight = if (sea == null && on) FontWeight.SemiBold else null,
                                        color = if (on) accent else MaterialTheme.colorScheme.onSurface,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                            repeat(4 - row.size) { Spacer(Modifier.weight(1f)) }
                        }
                    }
                }
            }
        }
    }
}
