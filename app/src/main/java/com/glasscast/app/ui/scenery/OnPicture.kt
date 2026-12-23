package com.glasscast.app.ui.scenery

import androidx.compose.foundation.background
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.drawscope.ContentDrawScope
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.node.DrawModifierNode
import androidx.compose.ui.node.GlobalPositionAwareModifierNode
import androidx.compose.ui.node.ModifierNodeElement
import androidx.compose.ui.node.invalidateDraw
import com.glasscast.app.ui.FeltTheme
import com.glasscast.app.ui.liquid.LocalLiquid

/*
 * A page with a picture behind it.
 *
 * Headings, covers and the names under them stand on the picture itself, and
 * nothing is drawn behind them: it's their ink that changes ([PictureInk]).
 * What is a card without a picture is one with it too (an episode, a folder, a
 * group of settings, a search field). Material Glass's let the picture
 * through, blurred ([cardOnPicture]). The other two looks' are solid.
 */

/** Whether there's a picture behind this page. */
@Composable
internal fun hasPicture(): Boolean = LocalScenery.current != null

/**
 * A page's own words for a picture: the quiet ones (a show's author, a date)
 * nearly as strong as the rest, or they sink into it. The same without one.
 */
@Composable
internal fun PictureInk(pictured: Boolean = hasPicture(), content: @Composable () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    FeltTheme(
        colorScheme = remember(scheme, pictured) {
            if (pictured) scheme.copy(onSurfaceVariant = lerp(scheme.onSurfaceVariant, scheme.onSurface, QUIET)) else scheme
        },
        content = content
    )
}

private const val QUIET = 0.62f

/**
 * A card's color, for what's already cut to its shape. With a picture behind
 * the page, Material Glass's cards are glass: the color is see-through, and
 * under it is the picture, blurred, moving as the picture does.
 */
@Composable
internal fun Modifier.cardOnPicture(
    fill: Color,
    /**
     * More of its own color, and a lighter one. Settings' groups are the page's
     * color, and the page's color is the sky's: a pale blue card on a blue sky,
     * and there was no telling where one ended. An episode's card is in its
     * show's color and needs neither.
     */
    solid: Boolean = false
): Modifier {
    val scenery = LocalScenery.current
    val glass = LocalLiquid.current
    if (scenery == null || glass == null) return background(fill)
    if (!solid) return this then FrostElement(scenery, fill.copy(alpha = fill.alpha * if (glass.dark) THROUGH_NIGHT else THROUGH_DAY))
    // By day the drawn ones stand on the page's own near-white, and there a paler card would be the one that's lost.
    val paler = if (glass.dark) 0.07f else if (scenery.stand?.wish?.sky != null) 0.55f else 0f
    return this then FrostElement(scenery, lerp(fill, Color.White, paler).copy(alpha = fill.alpha * ((if (glass.dark) THROUGH_NIGHT else THROUGH_DAY) + FIRMER)))
}

/** How much of a card is its color, where the rest is the picture. */
private const val THROUGH_DAY = 0.62f
private const val THROUGH_NIGHT = 0.58f
private const val FIRMER = 0.16f

/** The page's own color under a fill that isn't solid (a chip, a round button), or the picture comes through it. Material Glass's are solid. */
@Composable
internal fun Modifier.solidOnPicture(shape: Shape = CircleShape): Modifier =
    if (LocalScenery.current == null || LocalLiquid.current != null) this else background(MaterialTheme.colorScheme.background, shape)

private data class FrostElement(val scenery: SceneryState, val fill: Color) : ModifierNodeElement<FrostNode>() {
    override fun create() = FrostNode(scenery, fill)
    override fun update(node: FrostNode) {
        node.scenery = scenery
        node.fill = fill
        node.invalidateDraw()
    }
}

private class FrostNode(var scenery: SceneryState, var fill: Color) : Modifier.Node(), DrawModifierNode, GlobalPositionAwareModifierNode {
    private var at = Offset.Zero

    /** Where on the picture it is, all the way through a scroll or a swipe. */
    override fun onGloballyPositioned(coordinates: LayoutCoordinates) {
        val frame = scenery.frame?.takeIf { it.isAttached } ?: return
        val now = frame.localPositionOf(coordinates, Offset.Zero)
        if (now != at) {
            at = now
            invalidateDraw()
        }
    }

    override fun ContentDrawScope.draw() {
        frost(scenery, at)
        drawRect(fill)
        drawContent()
    }
}
