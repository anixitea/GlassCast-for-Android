package com.glasscast.app.ui.liquid

import android.graphics.RuntimeShader
import android.os.Build
import androidx.annotation.RequiresApi
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.ContentDrawScope
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.node.CompositionLocalConsumerModifierNode
import androidx.compose.ui.node.DrawModifierNode
import androidx.compose.ui.node.GlobalPositionAwareModifierNode
import androidx.compose.ui.node.ModifierNodeElement
import androidx.compose.ui.node.currentValueOf
import androidx.compose.ui.node.invalidateDraw
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.glasscast.app.ui.scenery.LocalScenery
import com.glasscast.app.ui.scenery.SceneryState
import com.glasscast.app.ui.scenery.frost

/*
 * Material Glass's smaller pieces: the buttons, chips, fields and switches
 * that are part of a page, not over it. What's under them is the page, so
 * there's nothing to bend; over a picture, it comes through blurred
 * ([pagePiece]).
 *
 * They catch a little light at the edge, soft and with no line in it. By day
 * it's on the side that faces the light, up and to the left, thinning out as
 * it goes round until the far side has only a trace. At night it's a glow
 * coming in from all of the edge, a dark page having nothing to set a dark
 * edge against. And under a piece is the least of a shadow, close in, so that
 * a pale one can be told from a pale page.
 *
 * It isn't the bars' light (Melt.kt), which is a line at two corners. That
 * suits one long piece of glass over a page. On a button the line caught the
 * upper left and the lower right and passed over the rest, and the button
 * looked as if it leaned. Nor is it lit from above and dark below, with a
 * shadow to match: that's a raised button, and glass is flat.
 *
 * It's worked out for each pixel from how far that is from the edge, because
 * it has to be smooth. The first time round it was drawn as rings of color,
 * one inside the other: on a sharp screen every ring showed, and a search
 * field looked like a bevelled button.
 */
internal const val PIECE_LIGHT = """
// How much lighter a piece is [deep] dp in from its edge: [small] is half its
// shorter side, [seen] how light it looks, [body] how solid it is, and [from]
// how much that edge faces the light, 1 toward it and -1 away.
float pieceLight(float deep, float small, float seen, float body, float from, float night) {
    // At night, a glow coming in from all of the edge. A small one is lit less far in, or there'd be nothing left of its color.
    float glow = clamp(1.0 - deep / (clamp(small * 0.42, 3.5, 9.5) * 1.7), 0.0, 1.0);
    float dark = mix(0.58, 1.0, seen) * 0.19 * glow * glow * glow;
    // By day, from the edge that faces the light, spread wide enough round it
    // that no corner has it to itself, and a little of it out the other side.
    float pale = smoothstep(0.25, 0.80, seen);
    float reach = clamp(small * 0.62, 5.0, 14.0);
    float lit = pow(clamp(1.0 - deep / reach, 0.0, 1.0), 1.8) * (smoothstep(-0.15, 1.0, from) + 0.38 * smoothstep(-0.15, 1.0, -from));
    // A pale one has a hair of its own color left at the very edge, or on a white page the light would take the edge with it.
    lit *= mix(1.0, smoothstep(-0.35, 1.2, deep), pale);
    float day = mix(0.5, 1.0, body) * (mix(0.20, 0.56, pale) * lit + mix(0.14, 1.0, pale) * 0.08 * smoothstep(0.0, reach, deep));
    return mix(day, dark, night);
}

// The way to the light: up, and a little to the left.
const float2 LIGHT = float2(-0.419, -0.908);
"""

private const val PIECE_AGSL = PIECE_LIGHT + """
uniform float density;
uniform float4 box;
uniform float4 rad;
uniform float4 fill;
uniform float light;
uniform float lift;
uniform float strength;
uniform float soft;

float sdBox(float2 p, float2 b, float4 r) {
    float2 s = p.x > 0.0 ? r.yz : r.xw;
    float c = min(p.y > 0.0 ? s.y : s.x, min(b.x, b.y));
    float2 q = abs(p) - b + float2(c, c);
    return length(max(q, float2(0.0, 0.0))) + min(max(q.x, q.y), 0.0) - c;
}

half4 main(float2 at) {
    float2 p = at / density - box.xy;
    float d = sdBox(p, box.zw, rad);
    if (d > 12.0) { return half4(0.0); }
    float cov = clamp(0.5 - d * density, 0.0, 1.0);
    float sh = 0.0;
    if (cov < 0.999 && lift > 0.0) {
        // A dusting. By day any more than this and it's a button on a cushion.
        float under = sdBox(p - float2(0.0, mix(0.6, 1.6, soft)), box.zw, rad);
        sh = lift * mix(0.70, 1.0, soft) * exp(-max(under, 0.0) / mix(2.6, 4.2, soft)) * (1.0 - cov) * clamp((12.0 - d) / 5.0, 0.0, 1.0);
    }
    if (cov < 0.004) { return half4(half3(fill.rgb * 0.22 * sh * strength), half(sh * strength)); }

    // How light it looks: a clear one is a little ink on something of the other kind.
    float own = dot(fill.rgb, float3(0.213, 0.715, 0.072));
    float from = 0.0;
    if (soft < 0.5 && d > -14.0) {
        float2 n = float2(sdBox(p + float2(0.4, 0.0), box.zw, rad) - sdBox(p - float2(0.4, 0.0), box.zw, rad),
                          sdBox(p + float2(0.0, 0.4), box.zw, rad) - sdBox(p - float2(0.0, 0.4), box.zw, rad));
        from = dot(n, LIGHT) / max(length(n), 0.0001);
    }
    float li = light * pieceLight(max(-d, 0.0), min(box.z, box.w), clamp(mix(1.0 - own, own, fill.a), 0.0, 1.0), fill.a, from, soft);

    float3 c = fill.rgb * fill.a * (1.0 - li) + float3(li, li, li);
    float a = fill.a * (1.0 - li) + li;
    return half4(half3((c * cov + fill.rgb * 0.22 * sh) * strength), half((a * cov + sh) * strength));
}
"""

/** How far a piece's shadow reaches, in dp. */
private const val ROOM = 12f

/** The shader, and what it's drawn with. One of each does for every piece: a draw takes its own copy of them with it. */
private object PieceShader {
    @Volatile
    private var broken = false
    private val made: Pair<RuntimeShader, android.graphics.Paint>? by lazy {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) null
        else runCatching { RuntimeShader(PIECE_AGSL).let { it to android.graphics.Paint().apply { shader = it } } }.getOrNull()
    }

    @RequiresApi(Build.VERSION_CODES.TIRAMISU)
    private fun DrawScope.shaded(at: RoundRect, fill: Color, soft: Boolean, strength: Float, light: Float, lift: Float): Boolean {
        val (shader, paint) = made ?: return false
        val k = density
        shader.setFloatUniform("density", k)
        shader.setFloatUniform("box", at.center().x / k, at.center().y / k, at.width / 2f / k, at.height / 2f / k)
        shader.setFloatUniform("rad", at.topLeftCornerRadius.x / k, at.topRightCornerRadius.x / k, at.bottomRightCornerRadius.x / k, at.bottomLeftCornerRadius.x / k)
        shader.setFloatUniform("fill", fill.red, fill.green, fill.blue, fill.alpha)
        shader.setFloatUniform("light", light)
        shader.setFloatUniform("lift", lift)
        shader.setFloatUniform("strength", strength)
        shader.setFloatUniform("soft", if (soft) 1f else 0f)
        val room = (if (lift > 0f) ROOM else 1f) * k
        drawContext.canvas.nativeCanvas.drawRect(at.left - room, at.top - room, at.right + room, at.bottom + room, paint)
        return true
    }

    fun draw(scope: DrawScope, at: RoundRect, fill: Color, soft: Boolean, strength: Float, light: Float, lift: Float): Boolean {
        if (broken || Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU || !scope.drawContext.canvas.nativeCanvas.isHardwareAccelerated) return false
        return runCatching { scope.shaded(at, fill, soft, strength, light, lift) }.getOrElse { broken = true; false }
    }

    private fun RoundRect.center() = Offset((left + right) / 2f, (top + bottom) / 2f)
}

/**
 * A piece of a page in Material Glass, in [fill]: a button, a chip, a field.
 * [light] is how much of the light it catches. Little of it for something
 * small that there are many of, and none makes it a flat shape.
 */
fun Modifier.tonePiece(
    fill: Color,
    corner: Dp = 999.dp,
    topStart: Dp = corner, topEnd: Dp = corner, bottomEnd: Dp = corner, bottomStart: Dp = corner,
    light: Float = 1f
): Modifier = this.then(TonePieceElement(fill, topStart, topEnd, bottomEnd, bottomStart, light))

private data class TonePieceElement(
    val fill: Color, val topStart: Dp, val topEnd: Dp, val bottomEnd: Dp, val bottomStart: Dp, val light: Float
) : ModifierNodeElement<TonePieceNode>() {
    override fun create() = TonePieceNode(this)
    override fun update(node: TonePieceNode) {
        node.piece = this
        node.invalidateDraw()
    }
}

private class TonePieceNode(var piece: TonePieceElement) : Modifier.Node(), DrawModifierNode, CompositionLocalConsumerModifierNode {
    override fun ContentDrawScope.draw() {
        roundedTo(piece.topStart, piece.topEnd, piece.bottomEnd, piece.bottomStart)
            ?.let { drawTonePiece(it, piece.fill, softNow(), light = piece.light) }
        drawContent()
    }
}

private fun CompositionLocalConsumerModifierNode.softNow() = currentValueOf(LocalLiquid)?.dark == true

/** Whether this look's pieces have dark mode's soft glow now, for what draws its own ([drawTonePiece]). */
internal val softPieces: Boolean
    @Composable @ReadOnlyComposable get() = LocalLiquid.current?.dark == true

private fun DrawScope.roundedTo(topStart: Dp, topEnd: Dp, bottomEnd: Dp, bottomStart: Dp): RoundRect? {
    val cap = size.minDimension / 2f
    if (cap <= 0f) return null
    fun r(c: Dp) = CornerRadius(c.toPx().coerceIn(0f, cap))
    return RoundRect(0f, 0f, size.width, size.height, r(topStart), r(topEnd), r(bottomEnd), r(bottomStart))
}

/** [tonePiece] in [at], for what draws several (a row of choices). [soft] is for a dark page ([softPieces]), and [strength] fades it. */
fun DrawScope.drawTonePiece(at: RoundRect, fill: Color, soft: Boolean, strength: Float = 1f, light: Float = 1f) {
    if (minOf(at.width, at.height) <= 0f || strength <= 0f) return
    val shown = strength.coerceAtMost(1f)
    // Something see-through casts next to no shadow.
    if (light > 0f && PieceShader.draw(this, at, fill, soft, shown, light, lift = 0.075f * light * fill.alpha)) return
    val color = fill.copy(alpha = fill.alpha * shown)
    val r = at.topLeftCornerRadius
    if (r == at.topRightCornerRadius && r == at.bottomRightCornerRadius && r == at.bottomLeftCornerRadius) {
        drawRoundRect(color, Offset(at.left, at.top), Size(at.width, at.height), r)
    } else {
        drawPath(Path().apply { addRoundRect(at) }, color)
    }
}

/**
 * [tonePiece] for what's right on the page, and cut to its shape. With a
 * picture behind the page it's see-through, and the picture comes through it
 * blurred, as it does through the cards. [solid] keeps it from that: the one
 * of a row that's chosen.
 */
@Composable
internal fun Modifier.pagePiece(fill: Color, corner: Dp = 999.dp, light: Float = 1f, solid: Boolean = false): Modifier {
    val scenery = LocalScenery.current
    val shape = if (corner >= 100.dp) RoundedCornerShape(percent = 50) else RoundedCornerShape(corner)
    if (scenery == null || solid) return tonePiece(fill, corner, light = light).clip(shape)
    val look = LocalLiquid.current
    if (look != null && com.glasscast.app.ui.scenery.clearCards()) return meltGlass(scenery.backdrop, look.dark, blur = GlassFinish.buttonBlur, shadow = false, inPage = true) { d ->
        calm = 1f
        finish = 1f
        piece(0f, 0f, d.size.width / d.density, d.size.height / d.density, fill.copy(alpha = 1f), 0.30f * fill.alpha, look.tones.onContainer, corner = corner.value)
    }.clip(shape)
    val through = if (LocalLiquid.current?.dark == true) 0.58f else 0.62f
    return then(PagePieceElement(scenery, fill.copy(alpha = fill.alpha * through), corner, light)).clip(shape)
}

private data class PagePieceElement(val scenery: SceneryState, val fill: Color, val corner: Dp, val light: Float) : ModifierNodeElement<PagePieceNode>() {
    override fun create() = PagePieceNode(scenery, fill, corner, light)
    override fun update(node: PagePieceNode) {
        node.scenery = scenery
        node.fill = fill
        node.corner = corner
        node.light = light
        node.invalidateDraw()
    }
}

private class PagePieceNode(var scenery: SceneryState, var fill: Color, var corner: Dp, var light: Float) :
    Modifier.Node(), DrawModifierNode, GlobalPositionAwareModifierNode, CompositionLocalConsumerModifierNode {
    private var at = Offset.Zero
    private val shape = Path()

    override fun onGloballyPositioned(coordinates: LayoutCoordinates) {
        val frame = scenery.frame?.takeIf { it.isAttached } ?: return
        val now = frame.localPositionOf(coordinates, Offset.Zero)
        if (now != at) {
            at = now
            invalidateDraw()
        }
    }

    override fun ContentDrawScope.draw() {
        roundedTo(corner, corner, corner, corner)?.let { cut ->
            shape.reset()
            shape.addRoundRect(cut)
            clipPath(shape) { frost(scenery, at) }
            drawTonePiece(cut, fill, softNow(), light = light)
        }
        drawContent()
    }
}

/** What a [tonePiece] is filled with: the quiet tone nearly every button is, and the one filled piece of a group. */
fun GlassTones.quiet(): Color = button
fun GlassTones.filled(): Color = primary
/** A small round button on a card that has a color already: by day, lighter than the card and than every other button. */
fun GlassTones.pale(): Color = if (dark) button else androidx.compose.ui.graphics.lerp(button, Color.White, 0.55f)
/** A row on a sheet of glass (Up Next in the player): lighter than the sheet, whichever the theme. */
fun GlassTones.tile(): Color = if (dark) androidx.compose.ui.graphics.lerp(container, Color.White, 0.11f).copy(alpha = 0.50f) else androidx.compose.ui.graphics.lerp(surface, Color.White, 0.35f).copy(alpha = 0.52f)
/** Quieter still: a chip or a small button on a card, in the card's own color a step on. */
fun GlassTones.clear(): Color = onContainer.copy(alpha = if (dark) 0.13f else 0.085f)
/** What a row of tabs sits in, on a sheet of glass (the player's panel): lighter than the sheet. By day a little ink was the sheet's own color again. */
fun GlassTones.tray(): Color = if (dark) clear() else androidx.compose.ui.graphics.lerp(container, Color.White, 0.55f).copy(alpha = 0.46f)
