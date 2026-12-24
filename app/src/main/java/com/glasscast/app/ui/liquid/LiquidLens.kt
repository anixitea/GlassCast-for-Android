package com.glasscast.app.ui.liquid

import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.draw.drawBehind
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.ContentDrawScope
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.node.DrawModifierNode
import androidx.compose.ui.node.GlobalPositionAwareModifierNode
import androidx.compose.ui.node.ModifierNodeElement
import androidx.compose.ui.node.requireGraphicsContext
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp

/*
 * What Material Glass is laid over, and what it's made of. The glass itself,
 * its shader and the way pieces of it join, is Melt.kt.
 *
 * The page is recorded into a graphics layer once per frame (liquidBackdrop,
 * the way Haze records its source), and every piece of glass draws the part
 * of that layer behind it through its effect.
 *
 * Glass must never be inside the page it refracts: a piece that recorded
 * itself would draw itself forever. So the backdrop is only handed to the
 * chrome that floats over the page (LocalLiquidBackdrop), and glass drawn in
 * a page uses liquidPane instead, which is tint and rim without the lens.
 */

/**
 * The look's finish (Settings > Appearance > Glass): Frosted, the default, or
 * Liquid. The bars' numbers were settled on in the prototype. Both mix in half
 * of the Material color and bend the page the same way; Frosted blurs it, and
 * Liquid all but leaves it sharp and has a little less color in it.
 *
 * Everything else was so near the same in both that only the bars told you
 * which was on. Since 2.7.5 they're two kinds of glass all through the app:
 *
 *  - Frosted is ground glass. What's behind it is only its colors. It's
 *    milky, it has no shine, and a menu puts the page behind it out of focus.
 *  - Liquid is water. What's behind it is there, bent at the edges, and it has
 *    just the color it takes to be read on. Cards over a picture are drops of
 *    it, the player's page is the cover in still water, and what you slide
 *    along a row of symbols is a lens over them.
 *
 * A snapshot state, read while drawing. Set from Settings.glassLiquid by
 * GlassCastApp.followGlassFinish.
 */
object GlassFinish {
    var liquid by androidx.compose.runtime.mutableStateOf(false)

    /** How much of the Material color is mixed over the page, on a bar. */
    val Color: Float get() = if (liquid) 0.42f else 0.50f

    /** And on a button, or a choice in a menu: a word or a symbol, where a bar has a row of them. */
    val Button: Float get() = if (liquid) 0.26f else 0.60f
    val Filled: Float get() = if (liquid) 0.52f else 0.72f
    val Bend = 35.dp
    val FrostedBlur = 5.dp
    val LiquidBlur = 0.5.dp

    /** Read while drawing, so changing the finish redraws every piece of glass. */
    val blur: Dp get() = if (liquid) LiquidBlur else FrostedBlur

    /** Liquid is so clear that the page's own words showed through the bar's and the mini player's. A little more for each. */
    val barBlur: Dp get() = if (liquid) 1.dp else FrostedBlur
    val miniBlur: Dp get() = if (liquid) 3.dp else FrostedBlur

    val buttonBlur: Dp get() = if (liquid) LiquidBlur else 11.dp

    /** A menu's choices: a little more than the bars, and not so much that there's nothing left to see through them. */
    val menuBlur: Dp get() = if (liquid) 2.dp else 13.dp

    /** A panel of words or fields, over more of the page. */
    val trayBlur: Dp get() = if (liquid) 8.dp else 20.dp

    /** The page under a menu: Frosted's goes out of focus with it. */
    val pageBlur: Dp get() = if (liquid) 0.dp else 9.dp
}

/**
 * How a piece of glass is made: [tint] mixed over the page at [strength],
 * and [ink], what's written on it, which it stays readable under.
 */
@androidx.compose.runtime.Immutable
data class LiquidMaterial(
    val tint: Color,
    val strength: Float,
    val ink: Color,
    /** Null for the finish's own (GlassFinish.blur). */
    val blur: Dp? = null,
    val bend: Dp = GlassFinish.Bend,
    val shadow: Boolean = true,
    /** For glass on its way to other colors: the ink it's going to, how far along it is, and see [MeltScope.dusk]. */
    val inkTo: Color = ink,
    val turned: Float = 0f,
    val dusk: Float = -1f,
    /** See [MeltScope.calm] and [MeltScope.finish]. */
    val calm: Float = 0f,
    val finish: Float = 0f
) {
    companion object {
        /** The quiet glass nearly everything is that floats over a page by itself: a button, a title, a message. */
        fun regular(t: GlassTones) = LiquidMaterial(t.container, GlassFinish.Button, t.onContainer, blur = GlassFinish.buttonBlur, calm = 1f, finish = 1f)

        /** A bar, along the foot of a page. */
        fun bar(t: GlassTones) = LiquidMaterial(t.container, GlassFinish.Color, t.onContainer, blur = GlassFinish.barBlur, calm = 1f)

        /**
         * A slab with lists or a lot of text on it (the player's panel pulled
         * up, menus): more blur and more body, so no shape behind it competes
         * with the words.
         */
        fun slab(t: GlassTones) = LiquidMaterial(
            androidx.compose.ui.graphics.lerp(t.container, t.surface, 0.30f),
            if (GlassFinish.liquid) 0.34f else 0.58f, t.onContainer, blur = if (GlassFinish.liquid) 9.dp else 30.dp, finish = 1f
        )
    }
}

/** The page the chrome refracts, recorded every frame (see [liquidBackdrop]). */
@Stable
class LiquidBackdrop {
    /**
     * The page's ground color. Glass lays it down before the page, so where
     * a page leaves its ground to the window (most do), the lens sees the
     * ground rather than transparent black.
     */
    var ground: Color = Color.White

    /**
     * The colors of the glass over this page: the app's, or on the player the
     * cover's. State, so a new cover redraws the glass that reads it.
     */
    var tones: GlassTones by androidx.compose.runtime.mutableStateOf(glassTones(Color(0xFF9B4ED0), false))
    /** What's behind the page itself, where it has a picture there instead of a ground (ui/scenery). */
    internal var under: LiquidBackdrop? = null
    internal var layer: GraphicsLayer? = null
    internal var origin: Offset = Offset.Zero
    internal var size: IntSize = IntSize.Zero
    /** False until the page has drawn into the layer at least once. */
    internal var ready: Boolean = false
}

/** Handed only to chrome that floats over the page; see the note at the top. */
val LocalLiquidBackdrop = staticCompositionLocalOf<LiquidBackdrop?> { null }

/** A pill of real glass over a page's own backdrop (for SeaControls' chromePill). */
object GlassPill {
    fun Modifier.lens(backdrop: LiquidBackdrop, dark: Boolean): Modifier =
        liquidGlass(backdrop, LiquidMaterial.regular(backdrop.tones), dark = dark)
}

/**
 * A page's own backdrop, so the buttons floating over it (a show's back and
 * info, Library's bar buttons) can be real glass too. The page's scrolling
 * content records into it ([liquidBackdrop] on the list), and the buttons,
 * drawn beside the list rather than in it, refract it: the same rule as the
 * tab bar's, one level down. [ground] is what the glass sees where the list
 * leaves the page bare. Null outside Frosted Glass.
 */
@androidx.compose.runtime.Composable
fun rememberPageBackdrop(ground: Color): LiquidBackdrop? {
    val look = LocalLiquid.current
    val backdrop = androidx.compose.runtime.remember { LiquidBackdrop() }
    backdrop.ground = ground
    backdrop.under = com.glasscast.app.ui.scenery.LocalScenery.current?.backdrop
    if (look != null) androidx.compose.runtime.SideEffect { backdrop.tones = look.tones }
    return if (look != null) backdrop else null
}

/** Records what this draws, for glass over it to refract. Draws it as usual too. [wanted] is read while drawing: without it, it's only drawn. */
fun Modifier.liquidBackdrop(backdrop: LiquidBackdrop?, wanted: (() -> Boolean)? = null): Modifier =
    if (backdrop == null) this else this.then(LiquidBackdropElement(backdrop, wanted))

private data class LiquidBackdropElement(val backdrop: LiquidBackdrop, val wanted: (() -> Boolean)?) : ModifierNodeElement<LiquidBackdropNode>() {
    override fun create() = LiquidBackdropNode(backdrop, wanted)
    override fun update(node: LiquidBackdropNode) {
        node.backdrop = backdrop
        node.wanted = wanted
    }
}

private class LiquidBackdropNode(var backdrop: LiquidBackdrop, var wanted: (() -> Boolean)?) :
    Modifier.Node(), DrawModifierNode, GlobalPositionAwareModifierNode {

    override fun ContentDrawScope.draw() {
        if (!drawContext.canvas.nativeCanvas.isHardwareAccelerated || wanted?.invoke() == false) {
            backdrop.ready = false
            drawContent()
            return
        }
        val layer = backdrop.layer?.takeUnless { it.isReleased }
            ?: requireGraphicsContext().createGraphicsLayer().also { backdrop.layer = it }
        layer.record { this@draw.drawContent() }
        drawLayer(layer)
        backdrop.ready = true
    }

    override fun onGloballyPositioned(coordinates: LayoutCoordinates) {
        backdrop.origin = coordinates.positionInRoot()
        backdrop.size = coordinates.size
    }

    override fun onDetach() {
        backdrop.layer?.let { runCatching { requireGraphicsContext().releaseGraphicsLayer(it) } }
        backdrop.layer = null
        backdrop.ready = false
    }
}
