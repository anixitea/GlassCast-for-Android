package com.glasscast.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.graphics.ClipOp
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.layout.positionInParent
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.glasscast.app.ui.liquid.LocalLiquid
import com.glasscast.app.ui.liquid.drawTonePiece
import com.glasscast.app.ui.liquid.filled
import com.glasscast.app.ui.liquid.smooth
import com.glasscast.app.ui.liquid.softPieces
import com.glasscast.app.ui.seaglass.GlassPainter
import com.glasscast.app.ui.seaglass.GlassRecipe
import com.glasscast.app.ui.seaglass.LocalSea
import com.glasscast.app.ui.seaglass.quietFill
import kotlin.math.abs

/** One of the choices in a [Segmented] row. */
internal data class SegmentOption(val label: String, val icon: ImageVector? = null)

/** Where each choice is along the row, in px: its middle, and how wide it is. */
private class Spots(val count: Int) {
    private val at = FloatArray(count * 2)
    var moved by mutableIntStateOf(0)

    fun set(i: Int, left: Float, wide: Float) {
        if (at[i * 2] == left + wide / 2f && at[i * 2 + 1] == wide) return
        at[i * 2] = left + wide / 2f
        at[i * 2 + 1] = wide
        moved++
    }

    private fun between(i: Float, which: Int): Float {
        val a = i.toInt().coerceIn(0, count - 1)
        val b = (a + 1).coerceAtMost(count - 1)
        return at[a * 2 + which] + (at[b * 2 + which] - at[a * 2 + which]) * (i - a)
    }

    fun middle(i: Float) = between(i, 0)
    fun wide(i: Float) = between(i.coerceIn(0f, count - 1f), 1).coerceAtLeast(0f)

    /** Where [x] is along them: 1.4 is forty percent of the way from the second to the third. */
    fun along(x: Float): Float {
        for (i in 0 until count - 1) {
            val a = at[i * 2]
            val b = at[i * 2 + 2]
            if (x < b) return if (i == 0 && x < a) 0f else i + ((x - a) / (b - a)).coerceIn(0f, 1f)
        }
        return count - 1f
    }
}

/**
 * A few choices in one row. The chosen one has a drop under it, the player's
 * bar's (RailDrop): pick another and it runs over there, drawn out behind as
 * it goes, and the words change color where its edge is. Or put a finger on it
 * and slide. In Sea Glass it's a capsule of the accent's glass in a groove, and
 * keeps its shape. (2.7.5. It was simply somewhere else.)
 */
@Composable
internal fun Segmented(options: List<SegmentOption>, selected: Int, onSelect: (Int) -> Unit) {
    val haptics = rememberHaptics()
    val sea = LocalSea.current
    val tones = LocalLiquid.current?.tones
    val drop = rememberRailDrop(options.size, selected)
    val spots = remember(options.size) { Spots(options.size) }
    val shape = remember { RailShape() }
    val path = remember { Path() }
    val painter = remember { GlassPainter(GlassRecipe.Quiet, seed = 4) }
    val soft = softPieces
    val fill = tones?.filled() ?: MaterialTheme.colorScheme.primary
    val onFill = sea?.brand?.ink ?: tones?.onPrimary ?: MaterialTheme.colorScheme.onPrimary
    val ink = MaterialTheme.colorScheme.onSurface
    val chosen by rememberUpdatedState(selected)
    val select by rememberUpdatedState(onSelect)

    /** The drop as it is now, into [shape] and [path]; false before the row has been laid out. */
    fun androidx.compose.ui.graphics.drawscope.DrawScope.traced(): Boolean {
        if (spots.moved == 0 || drop.there.value <= 0.01f) return false
        val high = size.height / density
        shape.pose(drop, wide = spots.wide(drop.at.value) / density, high = high, grown = 0.8f) { spots.middle(it) / density }
        if (sea != null) {
            // One piece, and never thinner: a pebble doesn't stretch.
            shape.firm()
            shape.hy = high / 2f
        }
        shape.trace(path, size.height / 2f, density)
        return true
    }

    @Composable
    fun Choices(live: Boolean, color: Color) {
        options.forEachIndexed { index, option ->
            Row(
                Modifier
                    .then(
                        if (!live) Modifier else Modifier
                            .onPlaced { spots.set(index, it.positionInParent().x, it.size.width.toFloat()) }
                            .clip(CircleShape)
                            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) {
                                if (index != selected) {
                                    haptics.play(Haptic.Select)
                                    onSelect(index)
                                }
                            }
                            .semantics {
                                role = Role.RadioButton
                                this.selected = index == selected
                            }
                    )
                    .padding(horizontal = 12.dp, vertical = 7.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (option.icon != null) {
                    Icon(option.icon, contentDescription = null, tint = color, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(5.dp))
                }
                Text(option.label, style = MaterialTheme.typography.labelLarge, color = color, maxLines = 1)
            }
        }
    }

    Box(
        Modifier
            .buttonGlass(if (sea != null) quietFill(sea) else ink.copy(alpha = 0.08f), CircleShape, ButtonGlass.Clear)
            .then(if (sea != null) Modifier.border(0.75.dp, sea.hairline, CircleShape) else Modifier)
            .padding(3.dp)
            .pointerInput(drop, spots) {
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    var sliding = false
                    var over = chosen
                    try {
                        while (true) {
                            val change = awaitPointerEvent().changes.firstOrNull { it.id == down.id } ?: break
                            if (!change.pressed) {
                                if (sliding) {
                                    change.consume()
                                    if (over != chosen) {
                                        haptics.play(Haptic.Select)
                                        select(over)
                                    }
                                }
                                break
                            }
                            if (change.isConsumed && !sliding) break
                            val gone = change.position - down.position
                            if (!sliding) {
                                if (abs(gone.y) > viewConfiguration.touchSlop && abs(gone.y) > abs(gone.x)) break
                                if (abs(gone.x) > viewConfiguration.touchSlop) sliding = true
                            }
                            if (sliding) {
                                change.consume()
                                val at = spots.along(change.position.x)
                                drop.slide(at)
                                val i = (at + 0.5f).toInt().coerceIn(0, options.lastIndex)
                                if (i != over) {
                                    over = i
                                    haptics.play(Haptic.Tick)
                                }
                            }
                        }
                    } finally {
                        if (sliding) drop.release()
                    }
                }
            }
            .drawBehind {
                if (!traced()) return@drawBehind
                val w = shape.hx * 2f * density
                val h = shape.hy * 2f * density
                val left = shape.x * density - w / 2f
                val top = (size.height - h) / 2f
                if (sea != null) {
                    translate(left, top) { painter.draw(this, w, h, sea.brand) }
                    return@drawBehind
                }
                drawPath(path, fill)
                // At rest it's a piece of the page's glass, as every filled button is, and has their light.
                if (tones != null) {
                    val still = 1f - smooth(0.004f, 0.12f, abs(drop.at.value - drop.tail.value) + abs(drop.lift.value))
                    if (still > 0f) drawTonePiece(RoundRect(left, top, left + w, top + h, CornerRadius(h / 2f)), fill, soft, strength = still)
                }
            }
    ) {
        Row(Modifier.drawWithContent {
            if (!traced()) drawContent() else clipPath(path, ClipOp.Difference) { this@drawWithContent.drawContent() }
        }) { Choices(live = true, ink) }
        // The same again in the drop's ink, and only where the drop is.
        Row(
            Modifier
                .matchParentSize()
                .drawWithContent { if (traced()) clipPath(path) { this@drawWithContent.drawContent() } }
                .clearAndSetSemantics { }
        ) { Choices(live = false, onFill) }
    }
}
