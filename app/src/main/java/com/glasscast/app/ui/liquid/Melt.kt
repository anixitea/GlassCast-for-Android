package com.glasscast.app.ui.liquid

import android.graphics.RenderEffect
import android.graphics.RuntimeShader
import android.graphics.Shader
import android.os.Build
import androidx.annotation.RequiresApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.asComposeRenderEffect
import androidx.compose.ui.graphics.drawscope.ContentDrawScope
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.layer.CompositingStrategy
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.node.DrawModifierNode
import androidx.compose.ui.node.GlobalPositionAwareModifierNode
import androidx.compose.ui.node.ModifierNodeElement
import androidx.compose.ui.node.invalidateDraw
import androidx.compose.ui.node.requireGraphicsContext
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.pow

/*
 * Material Glass's material: glass that melts.
 *
 * A lens per button can't merge with the lens beside it, because neither
 * knows the other is there. So one shader draws a whole group: up to sixteen
 * rounded boxes joined into a single distance field with a smooth minimum.
 * [MeltScope.melt] is how far apart two pieces still pull on each other: at 0
 * they're separate buttons, and while they move it's raised, so they come
 * apart like drops, stretching, necking and letting go. (A row of them that's
 * watched coming apart needs more care than that: Parting.kt.)
 *
 * Inside the surface, per pixel: the page behind it blurred; pulled inward
 * at the edge, red, green and blue by slightly different amounts; each
 * piece's own Material color mixed in, running from one piece's to the
 * next's where they join; and light on two opposite edges.
 *
 * It's flat glass, not a raised button. The light is the same everywhere: the
 * upper left and the lower right, strongest at the corner and gone by the
 * next, and most of it where something under the glass is there to light it.
 * All the way round, on every piece, it was an outline, and with a shadow to
 * match everything looked embossed.
 *
 * Then the part that keeps it readable. At half strength the color can't
 * promise contrast on its own: a black cover under pale glass turns it gray
 * under a dark label. So each piece carries the darkest (or lightest) it may
 * get for its label to read, and everything the page can be behind it is
 * squeezed into the room that leaves. Squeezed, not cut off: cutting it off
 * turned everything bright behind dark glass into one flat color, and the
 * glass looked solid over a white page.
 *
 * Distances in the shader are in dp, so it looks the same at any density.
 * Android 13 and up. Below that, or on a GPU that won't build it, each piece
 * is a flat pane in its color with a drawn rim; nothing crashes.
 *
 * The backdrop rules are LiquidLens's: glass is never inside the page it
 * refracts.
 */
private const val MELT_AGSL = PIECE_LIGHT + """
uniform shader content;
uniform float density;
uniform float4 box[16];
uniform float4 rad[16];
uniform float4 tint[16];
uniform float4 keep[16];
uniform float4 cookie;
uniform float2 front;
uniform float count;
uniform float melt;
uniform float bevel;
uniform float bend;
uniform float fringe;
uniform float rim;
uniform float shade;
uniform float2 calm;
uniform float3 ground;
uniform float grain;
uniform float gloss;
uniform float roof;

// What's behind the glass there. Never from above the screen's own top edge
// (roof): there's nothing up there, and nothing reads as black.
float3 page(float2 p) {
    float4 s = float4(content.eval(float2(p.x, max(p.y, roof)) * density));
    return s.rgb + ground * (1.0 - s.a);
}

float speck(float2 p) {
    float3 q = fract(float3(p.x, p.y, p.x) * 0.1031);
    q += dot(q, q.yzx + 33.33);
    return fract((q.x + q.y) * q.z) - 0.5;
}

float sdBox(float2 p, float2 b, float4 r) {
    float2 s = p.x > 0.0 ? r.yz : r.xw;
    float c = min(p.y > 0.0 ? s.y : s.x, min(b.x, b.y));
    float2 q = abs(p) - b + float2(c, c);
    return length(max(q, float2(0.0, 0.0))) + min(max(q.x, q.y), 0.0) - c;
}

// Material's seven-sided cookie, exactly: arcs of one circle bulging out and
// of another curving in, meeting on the line between their middles.
float sdCookie(float2 p, float big, float turn) {
    float2 q = p / big;
    float lobe = 0.8975979;
    float a = atan(q.y, q.x) + 1.5707963 + turn;
    a = abs(a - lobe * floor(a / lobe + 0.5));
    float r = length(q);
    float2 v = float2(r * cos(a), r * sin(a));
    float2 out0 = float2(0.60223, 0.0);
    float2 in0 = float2(1.16583, 0.56139);
    float2 e = in0 - out0;
    float2 w = v - out0;
    float side = e.x * w.y - e.y * w.x;
    return (side > 0.0 ? 0.39777 - length(v - in0) : length(w) - 0.39777) * big;
}

float field(float2 p) {
    float d = 10000.0;
    for (int i = 0; i < 16; i++) {
        if (float(i) < count) {
            float e = 0.0;
            if (keep[i].w > 0.5) {
                // A thread, from one drop's middle to the other's.
                float2 s = box[i].zw - box[i].xy;
                float2 v = p - box[i].xy;
                e = length(v - s * clamp(dot(v, s) / max(dot(s, s), 0.001), 0.0, 1.0)) - rad[i].x;
            } else {
                e = sdBox(p - box[i].xy, box[i].zw, rad[i]);
                if (float(i) == cookie.x && cookie.y > 0.0) { e = mix(e, sdCookie(p - box[i].xy, box[i].z, cookie.z), cookie.y); }
            }
            // Its own pull at the ones before it, or the group's.
            float m = keep[i].z > 0.5 ? keep[i].z - 0.99 : melt;
            float h = max(m - abs(d - e), 0.0) / m;
            d = min(d, e) - h * h * m * 0.25;
        }
    }
    return d;
}

half4 main(float2 at) {
    float2 p = at / density;
    float d = field(p);
    if (d > 16.0) { return half4(0.0); }
    float cov = clamp(0.5 - d * density, 0.0, 1.0);
    float sh = 0.0;
    if (cov < 0.999) {
        float under = field(p - float2(0.0, 1.5));
        sh = shade * exp(-max(under, 0.0) / 5.0) * (1.0 - cov) * clamp((16.0 - d) / 6.0, 0.0, 1.0);
    }
    if (cov < 0.004) { return half4(0.0, 0.0, 0.0, half(sh)); }

    float2 g = float2(field(p + float2(0.5, 0.0)) - field(p - float2(0.5, 0.0)),
                      field(p + float2(0.0, 0.5)) - field(p - float2(0.0, 0.5)));
    float2 n = g / max(length(g), 0.0001);
    // A sheet against the screen's sides (cookie.w): only its top edge, round
    // to where the corners turn down, bends and catches the light.
    float up = mix(1.0, smoothstep(0.04, 0.55, -n.y), cookie.w);

    float t = clamp(-d / bevel, 0.0, 1.0);
    float slope = 1.0 - sqrt(max(1.0 - (1.0 - t) * (1.0 - t), 0.0));
    float2 o = n * (-slope * bend * up);
    float3 c = float3(page(p + o * (1.0 - fringe)).r, page(p + o).g, page(p + o * (1.0 + fringe)).b);
    float3 weigh = float3(0.213, 0.715, 0.072);
    // Is there anything under it here, or just the page?
    float3 apart = abs(c - ground);
    float busy = clamp(max(apart.r, max(apart.g, apart.b)) * 3.0 - 0.12, 0.0, 1.0);
    float l = dot(c, weigh);
    c = clamp(mix(float3(l, l, l), c, 1.25), 0.0, 1.0);

    float4 sum = float4(0.0);
    float2 lim = float2(0.0);
    float all = 0.0;
    float lean = 0.0;
    float size = 0.0;
    float soft = melt * 0.42 * front.y + 0.6;
    float fore = 0.0;
    float4 foreTint = float4(0.0);
    float2 foreLim = float2(0.0);
    for (int i = 0; i < 16; i++) {
        if (float(i) < count && keep[i].w < 0.5) {
            float e = sdBox(p - box[i].xy, box[i].zw, rad[i]);
            if (float(i) == cookie.x && cookie.y > 0.0) { e = mix(e, sdCookie(p - box[i].xy, box[i].z, cookie.z), cookie.y); }
            // Far out along a thread nothing is near, and it's still the color of what it hangs between.
            float w = exp(-max(e - d, 0.0) / soft) + 0.001 / (1.0 + max(e, 0.0) * max(e, 0.0));
            sum += tint[i] * w;
            lim += keep[i].xy * w;
            all += w;
            float2 q = clamp((p - box[i].xy) / max(box[i].zw, float2(1.0, 1.0)), -1.0, 1.0);
            lean += (q.x * n.y + q.y * n.x) * w;
            size += min(box[i].z, box[i].w) * w;
            if (float(i) == front.x) {
                fore = clamp(0.5 - e / 2.2, 0.0, 1.0);
                foreTint = tint[i];
                foreLim = keep[i].xy;
            }
        }
    }
    // The piece in front keeps its own color right up to its own edge.
    float4 k = mix(sum / max(all, 0.0000001), foreTint, fore);
    lim = mix(lim / max(all, 0.0000001), foreLim, fore);
    c = mix(c, k.rgb, k.a);

    float s = dot(c, weigh);
    float kl = dot(k.rgb, weigh);
    float dim = kl * k.a;
    float bright = dim + 1.0 - k.a;
    float lo = max(dim, lim.x);
    float hi = max(min(bright, lim.y), lo);
    float to = lo + clamp((s - dim) / max(bright - dim, 0.001), 0.0, 1.0) * (hi - lo);
    if (to < s) { c = c * (to / max(s, 0.001)); }
    else { c = float3(1.0, 1.0, 1.0) - (float3(1.0, 1.0, 1.0) - c) * ((1.0 - to) / max(1.0 - s, 0.001)); }
    // The glass's own color back at whatever light that left, or it goes gray.
    float3 own = to < kl ? k.rgb * (to / max(kl, 0.001))
        : float3(1.0, 1.0, 1.0) - (float3(1.0, 1.0, 1.0) - k.rgb) * ((1.0 - to) / max(1.0 - kl, 0.001));
    c = mix(c, own, 0.42 * k.a / 0.5);

    // How near this is to one of the two lit corners, going round the edge.
    float along = clamp(0.5 + 0.62 * lean / max(all, 0.0000001), 0.0, 1.0);
    float lit = along * along * (3.0 - 2.0 * along);
    // A button's light is the one a page's own pieces have: over nothing but
    // the page (calm.x 1), or always (2).
    float even = clamp(calm.x * (1.0 - busy) + calm.x - 1.0, 0.0, 1.0);
    float power = gloss * rim * mix(0.55, 1.0, kl) * up * mix(0.62, 1.0, busy) * (1.0 - even);
    float glow = clamp(1.0 + d / 8.0, 0.0, 1.0);
    float hair = clamp(1.0 - abs(d + 0.75) / 0.95, 0.0, 1.0);
    c += (float3(1.0, 1.0, 1.0) - c) * clamp(power * lit * (glow * glow * glow * 0.24 + hair * 0.62), 0.0, 1.0);
    if (even > 0.0) { c += (float3(1.0, 1.0, 1.0) - c) * (even * gloss * mix(1.0, 0.45, step(0.0001, grain)) * pieceLight(max(-d, 0.0), size / max(all, 0.0000001), kl, 1.0, dot(n, LIGHT), calm.y)); }
    // Frosted is ground glass: a tooth to it, too fine to see as specks.
    if (grain > 0.0) { c = clamp(c + speck(floor(p * 2.5)) * grain, 0.0, 1.0); }
    return half4(half3(c * cov), half(cov + sh));
}
"""

/** The pieces of one group, set down afresh each time it's drawn. In dp, from the element's top left. */
class MeltScope internal constructor() {
    internal var count = 0
    internal val box = FloatArray(MAX * 4)
    internal val rad = FloatArray(MAX * 4)
    internal val tint = FloatArray(MAX * 4)
    internal val keep = FloatArray(MAX * 4)

    /** Which pieces have nothing written on them ([piece]'s plain). */
    internal val plain = BooleanArray(MAX)

    /** Which piece is a cookie, how much of one, and how far it's turned; and [sheet]. */
    internal val cookie = FloatArray(4)

    /** How much of a sheet it is that runs to the screen's sides: 1, and its edge shows along the top alone. */
    var sheet: Float
        get() = cookie[3]
        set(value) { cookie[3] = value.coerceIn(0f, 1f) }

    /** How far apart two pieces still join, in dp. 0 (nearly) while they're at rest. */
    var melt = 0f

    /** Which piece the others go in behind, or -1; and how wide its color runs into theirs ([inFront]). */
    internal val front = floatArrayOf(-1f, 1f)

    /** How far its look has gone to the dark one, for glass on its way from one to the other; under 0, as the look is. */
    internal var dusk = -1f

    /**
     * Whose light it has. 0 is a bar's, from two corners. 1 is a button's:
     * a page's own pieces' light (PIECE_LIGHT) while there's nothing but the
     * page under it, and a bar's as something goes by. 2 is a button that
     * always has the first. A round or a short piece lit from two corners
     * looked as if it leaned.
     */
    var calm = 0f

    /**
     * How much it has of what sets Frosted and Liquid apart ([GlassFinish]): 0
     * for a bar, which is much the same in both but for the blur, and 1 for
     * everything else. Liquid's bends more and splits the light more at its
     * edge, a drop of water; Frosted's has a tooth to it, and no shine.
     */
    var finish = 0f

    /** How much of its light it catches at all. A card has next to none: with a lit edge to each, a list was a stack of trays. */
    var gloss = 1f

    /**
     * The piece just set down is in front: the others slip in behind it. Its
     * color stops at its own edge, and [mixing] is how much of the usual
     * width the colors run together over where glass joins them. (Two pieces
     * of one color can mix all they like; dark play and its pale neighbours
     * went to a gray smear.)
     */
    fun inFront(mixing: Float = 0.2f) {
        if (count == 0) return
        front[0] = (count - 1).toFloat()
        front[1] = mixing.coerceIn(0f, 1f)
    }

    /** Makes the piece just set down Material's seven-sided cookie: [k] of the way there from its box, turned by [turn]. */
    fun cookie(k: Float, turn: Float) {
        if (count == 0) return
        cookie[0] = (count - 1).toFloat()
        cookie[1] = k.coerceIn(0f, 1f)
        cookie[2] = turn
    }

    internal fun reset() {
        count = 0
        melt = 0f
        cookie[0] = -1f; cookie[1] = 0f; cookie[2] = 0f; cookie[3] = 0f
        front[0] = -1f; front[1] = 1f
        dusk = -1f
        calm = 0f
        finish = 0f
        gloss = 1f
        box.fill(0f); rad.fill(0f); tint.fill(0f); keep.fill(0f)
    }

    fun piece(
        x: Float, y: Float, w: Float, h: Float,
        color: Color,
        /** How much of the color is mixed over the page: 0.5 is half. */
        strength: Float,
        /** What's written on it, kept readable whatever is behind. */
        ink: Color,
        /** On its way to another ink, [turned] of the way there. */
        inkTo: Color = ink,
        turned: Float = 0f,
        corner: Float = 999f,
        topStart: Float = corner, topEnd: Float = corner, bottomEnd: Float = corner, bottomStart: Float = corner,
        /** There's nothing written on it, so nothing to keep readable: it's as light or dark as what it's over. */
        plain: Boolean = false,
        /** How far off it joins the pieces set down before it, in dp, where that isn't the group's [melt]. Under 0, it is. */
        pull: Float = -1f
    ) {
        if (count >= MAX || w < 1f || h < 1f) return
        this.plain[count] = plain
        val i = count++ * 4
        box[i] = x + w / 2f; box[i + 1] = y + h / 2f; box[i + 2] = w / 2f; box[i + 3] = h / 2f
        rad[i] = topStart; rad[i + 1] = topEnd; rad[i + 2] = bottomEnd; rad[i + 3] = bottomStart
        tint[i] = color.red; tint[i + 1] = color.green; tint[i + 2] = color.blue; tint[i + 3] = strength.coerceIn(0f, 1f)
        // The least (or most) light the glass may have for 4.5:1 with its ink.
        // Between two inks, between their two answers: an ink halfway from
        // white to black is a gray that only white or black would do for, and
        // the pull-up went through pure white on its way open.
        val from = roomFor(ink)
        val to = if (turned > 0f) roomFor(inkTo) else from
        val k = turned.coerceIn(0f, 1f)
        keep[i] = if (plain) 0f else from.first + (to.first - from.first) * k
        keep[i + 1] = if (plain) 1f else from.second + (to.second - from.second) * k
        // 0 is the group's, and 1 up its own.
        keep[i + 2] = if (pull < 0f) 0f else pull + 1f
    }

    /**
     * A thread of the same glass between two places, [half] as wide as it is
     * round, let into what's before it by [pull]. Under 0 it isn't there by
     * itself, but still draws the two it's between toward each other. It takes
     * their color. See Parting.kt, which is what it's for.
     */
    internal fun thread(fromX: Float, fromY: Float, toX: Float, toY: Float, half: Float, pull: Float) {
        if (count >= MAX) return
        plain[count] = true
        val i = count++ * 4
        box[i] = fromX; box[i + 1] = fromY; box[i + 2] = toX; box[i + 3] = toY
        rad[i] = half; rad[i + 1] = 0f; rad[i + 2] = 0f; rad[i + 3] = 0f
        tint[i] = 0f; tint[i + 1] = 0f; tint[i + 2] = 0f; tint[i + 3] = 0f
        keep[i] = 0f; keep[i + 1] = 1f; keep[i + 2] = pull + 1f; keep[i + 3] = 1f
    }

    /** Whether the piece at [i] is a [thread]: two ends, where the others have a middle and a size. */
    internal fun isThread(i: Int) = keep[i * 4 + 3] > 0.5f

    private fun roomFor(ink: Color): Pair<Float, Float> {
        val l = ink.luminance()
        return if (l < 0.4f) (4.7f * (l + 0.05f) - 0.05f).coerceIn(0f, 1f).pow(1f / 2.2f) to 1f
        else 0f to ((l + 0.05f) / 4.7f - 0.05f).coerceIn(0f, 1f).pow(1f / 2.2f)
    }

    internal companion object {
        const val MAX = 16
    }
}

/** 0 at both ends of a move and 1 through its middle: when a group should be melted. */
fun meltBell(v: Float): Float {
    if (v <= 0f || v >= 1f) return 0f
    return smooth(0f, 0.10f, v) * (1f - smooth(0.70f, 0.985f, v))
}

fun smooth(from: Float, to: Float, v: Float): Float {
    val t = ((v - from) / (to - from)).coerceIn(0f, 1f)
    return t * t * (3f - 2f * t)
}

/**
 * Draws [pieces] as one body of glass over [backdrop], under this element's
 * content. [pieces] runs while drawing, so what it reads (a spring, a press)
 * only redraws the glass; nothing recomposes for it.
 */
fun Modifier.meltGlass(
    backdrop: LiquidBackdrop?,
    dark: Boolean,
    /** Null for the finish's own, followed as it changes. */
    blur: Dp? = null,
    bend: Dp = GlassFinish.Bend,
    shadow: Boolean = true,
    /**
     * It's part of a page, and other glass looks at that page. The blur at the
     * foot of a list draws only its own strip of the list, and a card half in
     * that strip was bent from what wasn't there: it came out brown. So this is
     * drawn whole first, on a sheet of its own, and that's what's looked at.
     */
    inPage: Boolean = false,
    /** Where it is in the window, for one that a layer is carrying about. Otherwise it knows by itself. Read while drawing. */
    place: (() -> Offset)? = null,
    pieces: MeltScope.(DrawScope) -> Unit
): Modifier = this.then(MeltElement(backdrop, dark, blur, bend, shadow, inPage, place, pieces))

private data class MeltElement(
    val backdrop: LiquidBackdrop?,
    val dark: Boolean,
    val blur: Dp?,
    val bend: Dp,
    val shadow: Boolean,
    val inPage: Boolean,
    val place: (() -> Offset)?,
    val pieces: MeltScope.(DrawScope) -> Unit
) : ModifierNodeElement<MeltNode>() {
    override fun create() = MeltNode(backdrop, dark, blur, bend, shadow, inPage, place, pieces)
    override fun update(node: MeltNode) {
        node.backdrop = backdrop
        node.dark = dark
        node.blur = blur
        node.bend = bend
        node.shadow = shadow
        node.inPage = inPage
        node.place = place
        node.pieces = pieces
        node.invalidateDraw()
    }
}

private class MeltNode(
    var backdrop: LiquidBackdrop?,
    var dark: Boolean,
    var blur: Dp?,
    var bend: Dp,
    var shadow: Boolean,
    var inPage: Boolean,
    var place: (() -> Offset)?,
    var pieces: MeltScope.(DrawScope) -> Unit
) : Modifier.Node(), DrawModifierNode, GlobalPositionAwareModifierNode {

    private val scope = MeltScope()
    private val placed = FloatArray(MeltScope.MAX * 4)
    private val drawn = FloatArray(MeltScope.MAX * 16 + 23)
    private val next = FloatArray(MeltScope.MAX * 16 + 23)
    private var position = Offset.Zero
    private var layer: GraphicsLayer? = null
    private var sheet: GraphicsLayer? = null
    private val path = Path()

    override fun onGloballyPositioned(coordinates: LayoutCoordinates) {
        val now = coordinates.positionInRoot()
        if (now != position) {
            position = now
            invalidateDraw()
        }
    }

    override fun ContentDrawScope.draw() {
        scope.reset()
        pieces(scope, this)
        if (scope.count > 0) {
            val source = backdrop
            val melted = source != null && source.ready &&
                Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && !MeltShader.broken &&
                drawContext.canvas.nativeCanvas.isHardwareAccelerated &&
                runCatching { drawMelted(source) }.getOrElse { MeltShader.broken = true; false }
            if (!melted) drawFlat()
        }
        drawContent()
    }

    @RequiresApi(Build.VERSION_CODES.TIRAMISU)
    private fun ContentDrawScope.drawMelted(source: LiquidBackdrop): Boolean {
        val content = source.layer?.takeUnless { it.isReleased } ?: return false
        val runtime = MeltShader.make() as? RuntimeShader ?: return false
        val liquid = GlassFinish.liquid
        val blur = this@MeltNode.blur ?: GlassFinish.blur
        val n = scope.count
        val b = scope.box

        var l = Float.MAX_VALUE; var t = Float.MAX_VALUE; var r = -Float.MAX_VALUE; var f = -Float.MAX_VALUE
        var short = Float.MAX_VALUE
        for (i in 0 until n) {
            // Between two pieces, and never wider than they are.
            if (scope.isThread(i)) continue
            l = minOf(l, b[i * 4] - b[i * 4 + 2]); r = maxOf(r, b[i * 4] + b[i * 4 + 2])
            t = minOf(t, b[i * 4 + 1] - b[i * 4 + 3]); f = maxOf(f, b[i * 4 + 1] + b[i * 4 + 3])
            short = minOf(short, b[i * 4 + 2], b[i * 4 + 3])
        }
        // Room for the shadow, the blur's reach, and a joined pair's bulge.
        val room = maxOf(18f, blur.value * 2f) + scope.melt * 0.25f
        val left = floor((l - room) * density).toInt()
        val top = floor((t - room) * density).toInt()
        val w = ceil((r + room) * density).toInt() - left
        val h = ceil((f + room) * density).toInt() - top
        if (w <= 0 || h <= 0 || w > 8192 || h > 8192) return false

        for (i in 0 until n) {
            placed[i * 4] = b[i * 4] - left / density
            placed[i * 4 + 1] = b[i * 4 + 1] - top / density
            val ends = scope.isThread(i)
            placed[i * 4 + 2] = b[i * 4 + 2] - if (ends) left / density else 0f
            placed[i * 4 + 3] = b[i * 4 + 3] - if (ends) top / density else 0f
        }
        for (i in n * 4 until placed.size) placed[i] = 0f

        val target = layer?.takeUnless { it.isReleased }
            ?: requireGraphicsContext().createGraphicsLayer().also { layer = it; drawn.fill(Float.NaN) }

        val block = MeltScope.MAX * 4
        placed.copyInto(next, 0)
        scope.rad.copyInto(next, block)
        scope.tint.copyInto(next, block * 2)
        scope.keep.copyInto(next, block * 3)
        val o = block * 4
        next[o] = n.toFloat()
        next[o + 1] = scope.melt + 0.01f
        next[o + 2] = (short * 0.8f).coerceIn(5f, 22f)
        val own = scope.finish.coerceIn(0f, 1f)
        next[o + 3] = bend.value * minOf(1.15f, short / 28f) * (if (liquid) 1f + 0.35f * own else 1f)
        // Liquid's edge is a little brighter.
        val night = if (scope.dusk >= 0f) scope.dusk.coerceAtMost(1f) else if (dark) 1f else 0f
        next[o + 4] = if (liquid) 0.16f + 0.10f * own else 0.16f
        next[o + 5] = (0.95f - 0.33f * night) * (if (liquid) 1.15f else 1f - 0.45f * own)
        // By the page, not the glass: dark glass on a pale page had the dark
        // look's shadow round it, which there is a smudge.
        next[o + 6] = if (!shadow) 0f else if (source.ground.luminance() < 0.18f) 0.11f else if (scope.calm > 0f) 0.028f else 0.05f
        next[o + 7] = density
        next[o + 8] = blur.value
        next[o + 9] = w.toFloat()
        next[o + 10] = h.toFloat()
        next[o + 11] = scope.cookie[0]
        next[o + 12] = scope.cookie[1]
        next[o + 13] = scope.cookie[2]
        next[o + 14] = scope.cookie[3]
        next[o + 15] = scope.front[0]
        next[o + 16] = scope.front[1]
        next[o + 17] = source.ground.toArgb().toFloat()
        next[o + 18] = scope.calm
        next[o + 19] = night
        next[o + 20] = if (liquid) 0f else 0.022f * own
        next[o + 21] = scope.gloss
        // Only for what reaches up past the top of the screen: anything else would be set again as it moves.
        val position = place?.invoke() ?: position
        next[o + 22] = if (position.y + top < 0f) (0.5f - position.y - top) / density else -10_000f

        if (!next.contentEquals(drawn)) {
            runtime.setFloatUniform("density", density)
            runtime.setFloatUniform("box", placed)
            runtime.setFloatUniform("rad", scope.rad)
            runtime.setFloatUniform("tint", scope.tint)
            runtime.setFloatUniform("keep", scope.keep)
            runtime.setFloatUniform("cookie", scope.cookie)
            runtime.setFloatUniform("front", scope.front)
            runtime.setFloatUniform("count", next[o])
            runtime.setFloatUniform("melt", next[o + 1])
            runtime.setFloatUniform("bevel", next[o + 2])
            runtime.setFloatUniform("bend", next[o + 3])
            runtime.setFloatUniform("fringe", next[o + 4])
            runtime.setFloatUniform("rim", next[o + 5])
            runtime.setFloatUniform("shade", next[o + 6])
            runtime.setFloatUniform("calm", next[o + 18], next[o + 19])
            runtime.setFloatUniform("ground", source.ground.red, source.ground.green, source.ground.blue)
            runtime.setFloatUniform("grain", next[o + 20])
            runtime.setFloatUniform("gloss", next[o + 21])
            runtime.setFloatUniform("roof", next[o + 22])
            val lens = RenderEffect.createRuntimeShaderEffect(runtime, "content")
            // Android's radius isn't the blur's own spread: Skia turns it into
            // 0.577 of itself and a half. Turned back, so 7dp here is 7dp.
            val px = ((blur.toPx() - 0.5f) / 0.57735f).coerceAtLeast(0.6f)
            target.renderEffect = RenderEffect
                .createChainEffect(lens, RenderEffect.createBlurEffect(px, px, Shader.TileMode.CLAMP))
                .asComposeRenderEffect()
            next.copyInto(drawn)
        }
        target.topLeft = if (inPage) IntOffset.Zero else IntOffset(left, top)
        val shift = position - source.origin
        val ground = source.ground
        val under = source.under
        target.record(IntSize(w, h)) {
            drawRect(ground)
            under?.layer?.takeUnless { it.isReleased }?.let {
                translate(-left - (position.x - under.origin.x), -top - (position.y - under.origin.y)) { drawLayer(it) }
            }
            translate(-left - shift.x, -top - shift.y) { drawLayer(content) }
        }
        if (inPage) {
            val whole = sheet?.takeUnless { it.isReleased }
                ?: requireGraphicsContext().createGraphicsLayer().also { it.compositingStrategy = CompositingStrategy.Offscreen; sheet = it }
            whole.topLeft = IntOffset(left, top)
            whole.record(IntSize(w, h)) { drawLayer(target) }
            drawLayer(whole)
        } else drawLayer(target)
        return true
    }

    /** No shader: each piece a flat pane in its color, strong enough to read on its own. */
    private fun DrawScope.drawFlat() {
        val s = scope
        val fore = s.front[0].toInt()
        // The one in front last.
        for (n in 0 until s.count) {
            val i = if (fore < 0 || n < fore) n else if (n == s.count - 1) fore else n + 1
            if (s.isThread(i)) continue
            val j = i * 4
            val hw = s.box[j + 2]; val hh = s.box[j + 3]
            val cap = minOf(hw, hh)
            fun c(k: Int) = CornerRadius(minOf(s.rad[j + k], cap) * density)
            path.reset()
            if (s.cookie[0].toInt() == i && s.cookie[1] > 0.01f) {
                com.glasscast.app.ui.cookie7Path(
                    path, s.box[j] * density, s.box[j + 1] * density, hw * density, turn = s.cookie[2], k = s.cookie[1]
                )
            } else path.addRoundRect(
                RoundRect(
                    (s.box[j] - hw) * density, (s.box[j + 1] - hh) * density,
                    (s.box[j] + hw) * density, (s.box[j + 1] + hh) * density,
                    c(0), c(1), c(2), c(3)
                )
            )
            // Clear glass stays clear: what's under it is what it's there to show.
            drawPath(path, Color(s.tint[j], s.tint[j + 1], s.tint[j + 2], if (s.plain[i]) (s.tint[j + 3] * 1.6f).coerceAtMost(0.3f) else 0.96f))
            // The same two edges the shader lights.
            val line = Color.White.copy(alpha = if (dark) 0.16f else 0.42f)
            val topY = (s.box[j + 1] - hh) * density
            if (s.sheet < 0.5f) drawPath(
                path,
                androidx.compose.ui.graphics.Brush.linearGradient(
                    0f to line, 0.42f to line.copy(alpha = 0f), 0.58f to line.copy(alpha = 0f), 1f to line,
                    start = Offset((s.box[j] - cap) * density, topY),
                    end = Offset((s.box[j] + cap) * density, topY + hh * 2f * density)
                ),
                style = Stroke(1.dp.toPx())
            )
            else drawPath(
                path,
                androidx.compose.ui.graphics.Brush.verticalGradient(listOf(line, line.copy(alpha = 0f)), startY = topY, endY = topY + 30.dp.toPx()),
                style = Stroke(1.dp.toPx())
            )
        }
    }

    override fun onDetach() {
        layer?.let { runCatching { requireGraphicsContext().releaseGraphicsLayer(it) } }
        layer = null
        sheet?.let { runCatching { requireGraphicsContext().releaseGraphicsLayer(it) } }
        sheet = null
        drawn.fill(Float.NaN)
    }
}

internal object MeltShader {
    @Volatile
    var broken = false

    /**
     * One for every piece of glass there is: an effect takes its own copy of
     * the numbers as it's made, and it's all on one thread. (Each used to have
     * its own. With a card of glass to every row of a list, that was one more
     * to compile for each that scrolled in.)
     */
    private val made: Any? by lazy {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) null
        else runCatching { RuntimeShader(MELT_AGSL) }.onFailure { broken = true }.getOrNull()
    }

    fun make(): Any? = if (broken) null else made

    /** Builds one early, off the main thread, so the first bar doesn't wait on the compiler. */
    fun warm() {
        make()
    }
}

/** One piece of glass, over [backdrop], in the shape of this element. */
fun Modifier.liquidGlass(
    backdrop: LiquidBackdrop?,
    material: LiquidMaterial,
    corner: Dp = 999.dp,
    dark: Boolean,
    /** See [MeltScope.sheet]. */
    sheet: Float = 0f
): Modifier = meltGlass(backdrop, dark, material.blur, material.bend, material.shadow) { d ->
    val size: Size = d.size
    this.sheet = sheet
    dusk = material.dusk
    calm = material.calm
    finish = material.finish
    piece(
        0f, 0f, size.width / d.density, size.height / d.density, material.tint, material.strength,
        material.ink, material.inkTo, material.turned, corner.value
    )
}
