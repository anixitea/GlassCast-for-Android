package com.glasscast.app.ui

import com.glasscast.app.data.art
import android.graphics.RenderEffect
import android.graphics.RuntimeShader
import android.os.Build
import androidx.annotation.RequiresApi
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.LinearOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asComposeRenderEffect
import com.glasscast.app.data.Feed
import com.glasscast.app.data.StatsPeriod
import com.glasscast.app.data.StatsSpan
import com.glasscast.app.ui.liquid.smooth
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.sin

/*
 * The chart on History's page as a body of liquid (2.7.5): what it's doing,
 * and the shader that gives it its edges. Listening.kt draws it.
 *
 * It's one row that never goes away. Another week, and what's in the tubes
 * runs up or down to what it was then, with a wave going through all seven the
 * way you turned. A month, and each tube parts into its days, the glass
 * sinking away under them; a year, and the days run together into months. (It
 * was a new row over the old one each time, both half there on the way.)
 */

/** One period as the chart stands in it. */
internal class Stand(val period: StatsPeriod, feeds: Map<String, Feed>) {
    val count = period.bars.size
    val span: StatsSpan get() = period.span

    /** A day of a month is a bar with a dot for its foot; a week's and a year's are tubes of glass, filled. */
    val tubes = count <= 12

    /** Between two, in dp. */
    val gap = if (count > 12) 3.5f else if (count > 7) 6f else 8f

    /** How full, by the fullest: 0 for nothing, and next to nothing is already a little ball with the cover in it. */
    val levels = period.bars.maxOf { it.listenedMs }.coerceAtLeast(1L).let { top ->
        FloatArray(count) { i -> period.bars[i].listenedMs.toFloat() / top }
    }

    /** What's in each, from the top down, the most first: it's that one's cover that floats there. */
    val parts: List<List<Pair<String, Float>>> = period.bars.map { bar ->
        val all = bar.byShow.values.sum().coerceAtLeast(1L)
        bar.byShow.entries.sortedByDescending { it.value }.map { it.key to it.value.toFloat() / all }.ifEmpty { listOf("" to 1f) }
    }
    val covers: List<String> = period.bars.map { bar -> bar.byShow.maxByOrNull { it.value }?.key?.let { feeds[it]?.art }.orEmpty() }
    val shows: List<String> = period.topShows(8).map { it.first }

    /** Today, or this month: the last that has happened. -1 in a period that's over. */
    val now = if (period.shift == 0) period.elapsed - 1 else -1

    /** One's width, in a row [across] wide. */
    fun wide(across: Float) = (across - gap * (count - 1)) / count

    /** The middle of the one at [i], which can be between two. */
    fun middle(i: Float, across: Float): Float = wide(across).let { w -> i * (w + gap) + w / 2f }

    /** How high one filled to [level] stands. */
    fun high(level: Float, across: Float, tall: Float): Float {
        if (level <= 0f) return 0f
        val ball = wide(across)
        return ball + (tall - ball) * level
    }

    fun samePlace(other: Stand) = period.span == other.period.span && period.shift == other.period.shift
}

/** The chart as it goes from one period to another. The page has it, so it's as it was when it comes back into view. */
@Stable
internal class Chart(private val scope: CoroutineScope) {
    var from by mutableStateOf<Stand?>(null)
        private set
    var to by mutableStateOf<Stand?>(null)
        private set

    /** How far it has gone from the one to the other. */
    val flow = Animatable(1f)

    /** How much it's been stirred: the wave that goes through it, and dies down. */
    val stir = Animatable(0f)

    /** Which end goes first: 1 the left, -1 the right, 0 all of it at once. */
    var way = 0f
        private set

    /** What each of [from]'s was at when it set off. */
    private var start = FloatArray(0)

    /** What the finger moves along it. */
    val drop = RailDrop(7, scope)

    fun show(next: Stand) {
        val was = to
        if (was != null && was.samePlace(next)) {
            // The same days, and a little more in one of them: it's playing.
            if (next.levels.contentEquals(was.levels)) {
                to = next
                return
            }
            start = now(was)
            from = was
            to = next
            way = 0f
            run(700)
            return
        }
        if (was == null) {
            // Empty to begin with, and filled as the page opens.
            start = FloatArray(next.count)
            from = null
            to = next
            way = 1f
            run(1050, after = 160)
        } else {
            start = now(was)
            from = was
            to = next
            val back = if (was.span == next.span) next.period.shift < was.period.shift else next.count < was.count
            way = if (back) -1f else 1f
            // What it's under is counted along another row now.
            val places = (next.count - 1f) / (was.count - 1f).coerceAtLeast(1f)
            drop.recount(next.count, places)
            run(if (was.count == next.count) 860 else 980)
        }
        scope.launch {
            stir.animateTo(1f, tween(220))
            stir.animateTo(0f, tween(1900, easing = LinearOutSlowInEasing))
        }
    }

    private fun run(ms: Int, after: Int = 0) {
        scope.launch {
            flow.snapTo(0f)
            flow.animateTo(1f, tween(ms, after, LinearEasing))
        }
    }

    /** How far along the part of it [u] of the way across is. */
    fun along(u: Float, t: Float = flow.value): Float {
        if (way == 0f) return t
        return (t * (1f + LAG) - LAG * (if (way > 0f) u else 1f - u)).coerceIn(0f, 1f)
    }

    /** What each of [stand]'s, the one it's going to, is at now. */
    private fun now(stand: Stand): FloatArray {
        val old = from
        if (flow.value >= 1f || (old != null && old.count != stand.count)) return stand.levels
        return FloatArray(stand.count) { i ->
            val a = start.getOrElse(i) { 0f }
            a + (stand.levels[i] - a) * Pour.transform(along((i + 0.5f) / stand.count))
        }
    }

    /**
     * How high each stands now, in dp: in [a] as the row it was, in [b] as the
     * row it will be. On the way from one row to another both are drawn, and
     * wherever you look they're as high as each other.
     */
    fun heights(across: Float, tall: Float, a: FloatArray, b: FloatArray) {
        val next = to ?: return
        val old = from
        val t = flow.value
        if (old == null || old.count == next.count) {
            for (i in 0 until next.count) {
                val rise = Pour.transform(along((i + 0.5f) / next.count, t))
                val low = next.high(start.getOrElse(i) { 0f }, across, tall)
                b[i] = low + (next.high(next.levels[i], across, tall) - low) * rise
                a[i] = b[i]
            }
            return
        }
        /*
         * Tubes that part do it at the height they're at, and then each day
         * goes to its own. Days that come together level out first. (Both at
         * once, what was higher than its neighbors came up as a spike.)
         */
        val parting = next.count > old.count
        for (i in 0 until old.count) {
            val own = old.high(start.getOrElse(i) { 0f }, across, tall)
            a[i] = if (parting) own else {
                val k = Pour.transform((along((i + 0.5f) / old.count, t) / 0.62f).coerceAtMost(1f))
                own + (next.near(i, old, across, tall) { next.levels[it] } - own) * k
            }
        }
        for (i in 0 until next.count) {
            val own = next.high(next.levels[i], across, tall)
            b[i] = if (!parting) own else {
                val k = Pour.transform(((along((i + 0.5f) / next.count, t) - 0.30f) / 0.70f).coerceAtLeast(0f))
                val other = old.near(i, next, across, tall) { start.getOrElse(it) { 0f } }
                other + (own - other) * k
            }
        }
    }

    /** How high this row is where [of]'s [i] stands: the mean of the ones over it, or the one that's nearest. */
    private inline fun Stand.near(i: Int, of: Stand, across: Float, tall: Float, level: (Int) -> Float): Float {
        val w = of.wide(across)
        val left = i * (w + of.gap) - of.gap / 2f
        val right = left + w + of.gap
        var sum = 0f
        var n = 0
        for (k in 0 until count) {
            val m = middle(k.toFloat(), across)
            if (m in left..right) {
                sum += high(level(k), across, tall)
                n++
            }
        }
        if (n > 0) return sum / n
        val k = ((left + right) / 2f / (wide(across) + gap)).toInt().coerceIn(0, count - 1)
        return high(level(k), across, tall)
    }

    companion object {
        /** How much later the far end sets off, in shares of how long each takes. */
        const val LAG = 0.55f

        /** How a level runs to its next: off at once, and slow to come to rest. */
        val Pour = CubicBezierEasing(0.32f, 0.02f, 0.10f, 1f)
    }
}

/** The swell on top of what's in the tubes, all of them on the one sea: [x] dp along, -1 to 1. */
internal fun swell(x: Float, phase: Float): Float =
    0.66f * sin(x * (2.0 * PI / 118.0).toFloat() - phase) + 0.34f * sin(x * (2.0 * PI / 61.0).toFloat() + phase * 1.31f + 1f)

/*
 * The edges of all of it, in one pass over a picture of the colors alone.
 *
 * Two rows, the one it was and the one it's going to be, each a distance to
 * the nearest edge; in between, the one distance runs into the other, and
 * where a tube becomes four days the gaps open from its ends and the last of
 * it lets go in the middle.
 */
private const val TUBES_AGSL = """
uniform shader content;
uniform float density;
uniform float2 area;
uniform float4 one;
uniform float4 two;
uniform float highOne[31];
uniform float highTwo[31];
uniform float4 going;
uniform float2 wave;
uniform float2 live;
uniform float2 pick;
uniform float4 glass;
uniform float4 line;
uniform float clear;

float swell(float x) {
    return 0.66 * sin(x * 0.0532473 - wave.y) + 0.34 * sin(x * 0.1030030 + wave.y * 1.31 + 1.0);
}

float box(float2 p, float2 c, float2 h) {
    float r = min(h.x, h.y);
    float2 d = abs(p - c) - h + float2(r, r);
    return length(max(d, float2(0.0, 0.0))) + min(max(d.x, d.y), 0.0) - r;
}

// Which one of a row is nearest, and how wide they are.
float2 nearest(float2 p, float4 row) {
    float w = (area.x - row.y * (row.x - 1.0)) / row.x;
    return float2(clamp(floor((p.x + row.y * 0.5) / (w + row.y)), 0.0, row.x - 1.0), w);
}

// The glass, [tall] high.
float glassAt(float2 p, float4 row, float2 at, float tall) {
    float x = at.x * (at.y + row.y) + at.y * 0.5;
    float h = max(tall, at.y);
    return box(p, float2(x, area.y - h * 0.5), float2(at.y * 0.5, h * 0.5));
}

// What's in it, [high] high: level on top in a tube, and round by itself.
float liquidAt(float2 p, float4 row, float2 at, float high, float amp) {
    if (high < 0.4) { return 9.0; }
    float x = at.x * (at.y + row.y) + at.y * 0.5;
    if (row.z > 0.5) {
        float tube = box(p, float2(x, area.y * 0.5), float2(at.y * 0.5, area.y * 0.5));
        return max(tube, area.y - high + amp * swell(p.x) - p.y);
    }
    return box(p, float2(x, area.y - high * 0.5), float2(at.y * 0.5, high * 0.5));
}

// How far what stands at [x] has gone: one end is off before the other.
float gone(float x) {
    float u = going.y > 0.0 ? x / area.x : 1.0 - x / area.x;
    return going.y == 0.0 ? going.x : clamp(going.x * (1.0 + going.z) - going.z * u, 0.0, 1.0);
}

half4 main(float2 at) {
    float2 p = at / density;
    float2 b = nearest(p, two);
    float amp = wave.x + (b.x == live.x ? live.y : 0.0);
    float highB = 0.0;
    for (int i = 0; i < 31; i++) { if (float(i) == b.x) { highB = highTwo[i]; } }

    float tall = area.y * two.z;
    float later = b.x < two.w ? 1.0 : 0.5;
    float g = 0.0;
    float l = 0.0;
    if (going.w == 0.0) {
        g = glassAt(p, two, b, tall);
        l = liquidAt(p, two, b, highB, amp);
    } else {
        float2 a = nearest(p, one);
        float highA = 0.0;
        for (int i = 0; i < 31; i++) { if (float(i) == a.x) { highA = highOne[i]; } }
        // How far each has gone, by where it stands: all of a tube goes at once.
        float ta = gone(a.x * (a.y + one.y) + a.y * 0.5);
        float tb = gone(b.x * (b.y + two.y) + b.y * 0.5);
        // Parting comes first, from the ends in, and then each goes to its own
        // height. Coming together, they're level first, and join from the middle out.
        float v = abs(2.0 * p.y / area.y - 1.0);
        float m = going.w > 0.0 ? (tb * 1.3 - 0.3 * (1.0 - v)) / 0.52 : (ta * 1.3 - 0.3 * v - 0.42) / 0.58;
        m = clamp(m, 0.0, 1.0);
        m = m * m * (3.0 - 2.0 * m);
        later = mix(a.x < one.w ? 1.0 : 0.5, later, m);
        float highA1 = area.y * mix(one.z, two.z, ta * ta * (3.0 - 2.0 * ta));
        float highB1 = area.y * mix(one.z, two.z, tb * tb * (3.0 - 2.0 * tb));
        g = mix(clamp(glassAt(p, one, a, highA1), -4.0, 4.0), clamp(glassAt(p, two, b, highB1), -4.0, 4.0), m);
        l = mix(clamp(liquidAt(p, one, a, highA, amp), -4.0, 4.0), clamp(liquidAt(p, two, b, highB, amp), -4.0, 4.0), m);
    }
    float inGlass = clamp(0.5 - g * density, 0.0, 1.0);
    float inLiquid = clamp(0.5 - l * density, 0.0, 1.0);
    // While one is picked, the others stand back.
    float quiet = 1.0 - 0.60 * pick.y * (1.0 - clamp(1.0 - abs(pick.x - b.x), 0.0, 1.0));
    float4 c = float4(content.eval(at)) * (inLiquid * clear * quiet);
    float4 under = float4(glass.rgb, 1.0) * (glass.a * inGlass * later);
    c += under * (1.0 - c.a);
    if (line.a > 0.0) {
        float edge = clamp(1.0 - abs(g + 0.45) / 0.6, 0.0, 1.0) * line.a * later;
        c = float4(line.rgb, 1.0) * edge + c * (1.0 - edge);
    }
    return half4(c);
}
"""

/** [TUBES_AGSL], or null where there's no such thing: before Android 13, and on a GPU that won't have it. */
internal object TubesShader {
    private val made: Any? by lazy {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) null else runCatching { RuntimeShader(TUBES_AGSL) }.getOrNull()
    }

    val there: Boolean get() = made != null

    private val one = FloatArray(MOST)
    private val two = FloatArray(MOST)

    /** The edges as [chart] is now, for a picture of its colors [across] by [tall] dp. */
    @RequiresApi(Build.VERSION_CODES.TIRAMISU)
    fun effect(
        chart: Chart, across: Float, tall: Float, density: Float,
        /** How high the swell is, and where. */
        amp: Float, phase: Float,
        /** How much higher it is in today's. */
        lively: Float,
        glass: Color, line: Color,
        /** How much there is to what's in them: 1, or it can be seen through. */
        clear: Float
    ): androidx.compose.ui.graphics.RenderEffect? {
        val shader = made as? RuntimeShader ?: return null
        val to = chart.to ?: return null
        val from = chart.from
        one.fill(0f)
        two.fill(0f)
        chart.heights(across, tall, one, two)
        val t = chart.flow.value
        val turning = from != null && from.count != to.count && t < 1f
        shader.setFloatUniform("density", density)
        shader.setFloatUniform("area", across, tall)
        fun row(name: String, s: Stand) = shader.setFloatUniform(name, s.count.toFloat(), s.gap, if (s.tubes) 1f else 0f, s.period.elapsed.toFloat())
        row("one", from ?: to)
        row("two", to)
        shader.setFloatUniform("highOne", one)
        shader.setFloatUniform("highTwo", two)
        shader.setFloatUniform("going", t, chart.way, Chart.LAG, if (!turning) 0f else if (to.count > from!!.count) 1f else -1f)
        shader.setFloatUniform("wave", amp, phase)
        shader.setFloatUniform("live", to.now.toFloat(), lively)
        shader.setFloatUniform("pick", chart.drop.at.value, chart.drop.there.value.coerceIn(0f, 1f))
        shader.setFloatUniform("glass", glass.red, glass.green, glass.blue, glass.alpha)
        shader.setFloatUniform("line", line.red, line.green, line.blue, line.alpha)
        shader.setFloatUniform("clear", clear)
        return RenderEffect.createRuntimeShaderEffect(shader, "content").asComposeRenderEffect()
    }

    /** A month's days are the most there are in a row. */
    const val MOST = 31
}

/** How much of the one at [i] there is while another is picked, as the shader has it. */
internal fun Chart.quiet(i: Int): Float {
    val on = drop.there.value.coerceIn(0f, 1f)
    return 1f - 0.60f * on * (1f - (1f - abs(drop.at.value - i)).coerceIn(0f, 1f))
}

/** A cover on its way in ([smooth], with a little too much and back), and out. */
internal fun popped(t: Float): Float {
    val k = t.coerceIn(0f, 1f)
    val c = 1.55f
    val u = k - 1f
    return 1f + (c + 1f) * u * u * u + c * u * u
}
