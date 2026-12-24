package com.glasscast.app.ui.scenery

import androidx.compose.foundation.background
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.drawscope.ContentDrawScope
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.node.DrawModifierNode
import androidx.compose.ui.node.GlobalPositionAwareModifierNode
import androidx.compose.ui.node.ModifierNodeElement
import androidx.compose.ui.node.invalidateDraw
import com.glasscast.app.ui.FeltTheme
import com.glasscast.app.ui.liquid.GlassFinish
import com.glasscast.app.ui.liquid.LiquidTokens
import com.glasscast.app.ui.liquid.LocalLiquid
import com.glasscast.app.ui.liquid.MeltScope
import com.glasscast.app.ui.liquid.MeltShader
import com.glasscast.app.ui.liquid.meltGlass
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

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
    solid: Boolean = false,
    /** Its corners, which Liquid bends the picture round. */
    corner: Dp = 0.dp
): Modifier {
    val scenery = LocalScenery.current
    val glass = LocalLiquid.current
    if (scenery == null || glass == null) return background(fill)
    if (clearCards()) return clearOnPicture(scenery, glass, fill, corner, strength = if (solid) CLEAR_FIRM else CLEAR)
    if (!solid) return this then FrostElement(scenery, fill.copy(alpha = fill.alpha * if (glass.dark) THROUGH_NIGHT else THROUGH_DAY))
    // By day the drawn ones stand on the page's own near-white, and there a paler card would be the one that's lost.
    val paler = if (glass.dark) 0.07f else if (scenery.stand?.wish?.sky != null) 0.55f else 0f
    return this then FrostElement(scenery, lerp(fill, Color.White, paler).copy(alpha = fill.alpha * ((if (glass.dark) THROUGH_NIGHT else THROUGH_DAY) + FIRMER)))
}

/** Whether the page this is on has cards of clear glass, in the Liquid finish. A phone's do; a TV's box has enough to draw. */
internal val LocalClearCards = staticCompositionLocalOf { false }

/** Whether a card over a picture is a drop of water here (Liquid), or ground glass (Frosted, and phones that can't bend light). */
@Composable
internal fun clearCards(): Boolean =
    LocalClearCards.current && LocalLiquid.current != null && LocalScenery.current != null && GlassFinish.liquid && MeltShader.make() != null

/**
 * A card in the Liquid finish: the picture as it is, bent round the card's
 * edges, with as much of [fill] in it as it takes to tell whose it is, and
 * never so light or dark that what's written on it can't be read.
 */
internal fun Modifier.clearOnPicture(
    scenery: SceneryState, glass: LiquidTokens, fill: Color, corner: Dp, foot: Dp = corner,
    strength: Float = CLEAR,
    light: Float = 0.30f,
    shown: () -> Boolean = Always
): Modifier = meltGlass(scenery.backdrop, glass.dark, blur = CardBlur, bend = CardBend, shadow = false, inPage = true) { d ->
    if (!shown()) return@meltGlass
    clearCard(light)
    piece(
        0f, 0f, d.size.width / d.density, d.size.height / d.density, fill, strength, cardInk(glass),
        topStart = corner.value, topEnd = corner.value, bottomEnd = foot.value, bottomStart = foot.value
    )
}

/** What a [MeltScope] is set to for a card ([clearOnPicture]). */
internal fun MeltScope.clearCard(light: Float = 0.30f) {
    calm = 2f
    finish = 1f
    gloss = light
}

/** What's written on a card, for it to be read on: between its title's ink and its quieter lines'. */
internal fun cardInk(glass: LiquidTokens): Color = lerp(glass.tones.onSurface, glass.tones.onSurfaceVariant, 0.5f)

internal const val CLEAR = 0.36f
private const val CLEAR_FIRM = 0.46f
internal val CardBlur = 0.8.dp
internal val CardBend = 24.dp

/**
 * The same for a card that isn't a box ([path]; null is all of it), and only
 * while it's [shown]. A row is drawn by itself while it lies in its list, and
 * in one piece with what's coming out of it while it's being swiped (MeltSwipe).
 */
@Composable
internal fun Modifier.pathOnPicture(fill: Color, shown: () -> Boolean, path: (DrawScope.() -> Path)?): Modifier {
    val scenery = LocalScenery.current
    val glass = LocalLiquid.current
    if (scenery == null || glass == null) return drawBehind { if (shown()) path?.let { drawPath(it(), fill) } ?: drawRect(fill) }
    return this then FrostElement(scenery, fill.copy(alpha = fill.alpha * if (glass.dark) THROUGH_NIGHT else THROUGH_DAY), shown, path)
}

/** How much of a card is its color, where the rest is the picture. */
private const val THROUGH_DAY = 0.62f
private const val THROUGH_NIGHT = 0.58f
private const val FIRMER = 0.16f

/** The page's own color under a fill that isn't solid (a chip, a round button), or the picture comes through it. Material Glass's are solid. */
@Composable
internal fun Modifier.solidOnPicture(shape: Shape = CircleShape): Modifier =
    if (LocalScenery.current == null || LocalLiquid.current != null) this else background(MaterialTheme.colorScheme.background, shape)

private val Always = { true }

private data class FrostElement(
    val scenery: SceneryState,
    val fill: Color,
    val shown: () -> Boolean = Always,
    val path: (DrawScope.() -> Path)? = null
) : ModifierNodeElement<FrostNode>() {
    override fun create() = FrostNode(scenery, fill, shown, path)
    override fun update(node: FrostNode) {
        node.scenery = scenery
        node.fill = fill
        node.shown = shown
        node.path = path
        node.invalidateDraw()
    }
}

private class FrostNode(var scenery: SceneryState, var fill: Color, var shown: () -> Boolean, var path: (DrawScope.() -> Path)?) :
    Modifier.Node(), DrawModifierNode, GlobalPositionAwareModifierNode {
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
        if (shown()) {
            val cut = path?.invoke(this)
            if (cut == null) {
                frost(scenery, at)
                drawRect(fill)
            } else clipPath(cut) {
                frost(scenery, at)
                val all = cut.getBounds()
                drawRect(fill, all.topLeft, all.size)
            }
        }
        drawContent()
    }
}
