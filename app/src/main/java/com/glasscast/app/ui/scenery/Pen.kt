package com.glasscast.app.ui.scenery

import android.graphics.BlendMode
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import android.os.Build
import kotlin.math.cos
import kotlin.math.sin

/*
 * What the backgrounds are drawn with (Scenes.kt): a canvas in the few words
 * they need, in the same units and the same order as the drawings were made
 * in. Angles are radians, colors are "#rrggbb" or "#rrggbbaa", and nothing
 * here knows about Compose: a scene is drawn once, off the main thread, into
 * a bitmap (Scenery.kt).
 */

internal const val TURN = 6.2831855f

/** The same numbers every time for the same seed, so a picture is always the same picture. */
internal class Rng(private var s: Int) {
    private fun next(): Double {
        s += 0x6D2B79F5
        var t = (s xor (s ushr 15)) * (1 or s)
        t = (t + (t xor (t ushr 7)) * (61 or t)) xor t
        return ((t xor (t ushr 14)).toLong() and 0xffffffffL) / 4294967296.0
    }

    /** 0 to [a]. */
    fun to(a: Float = 1f): Float = (next() * a).toFloat()
    fun of(a: Float, b: Float): Float = (a + next() * (b - a)).toFloat()
}

internal fun inkOf(hex: String): Int = synchronized(inks) {
    inks.getOrPut(hex) {
        val v = hex.substring(1).toLong(16)
        if (hex.length == 9) (((v and 0xff) shl 24) or (v shr 8)).toInt() else (v or 0xff000000L).toInt()
    }
}

private val inks = HashMap<String, Int>()

/** One color on its way to another; both "#rrggbb". */
internal fun blend(a: String, b: String, t: Float): String {
    fun at(s: String, i: Int) = s.substring(i, i + 2).toInt(16)
    return "#" + listOf(1, 3, 5).joinToString("") { i -> Math.round(at(a, i) * (1 - t) + at(b, i) * t).toString(16).padStart(2, '0') }
}

/** [Canvas]'s own scale, under another name: the checks before a release take every one by that name for Compose's modifier. */
internal fun Canvas.sized(x: Float, y: Float) = concat(Matrix().apply { setScale(x, y) })

internal class Pen(val c: Canvas) {
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val oval = RectF()

    /** How strongly everything is drawn, until it's set back. */
    var alpha = 1f

    /** How what's drawn next mixes with what's there. Null for over it (and always, before Android 10). */
    var mode: Mode? = null

    enum class Mode { MULTIPLY, SCREEN, CUT }

    inline fun at(x: Float, y: Float, a: Float = 0f, s: Float = 1f, sy: Float = s, draw: Pen.() -> Unit) {
        c.save()
        c.translate(x, y)
        c.rotate(a * 57.29578f)
        c.sized(s, sy)
        draw()
        c.restore()
    }

    private fun ready(color: Int, shader: Shader? = null) = paint.apply {
        reset()
        isAntiAlias = true
        this.color = color
        this.shader = shader
        alpha = ((if (shader == null) color ushr 24 else 255) * this@Pen.alpha + 0.5f).toInt()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) blendMode = when (mode) {
            Mode.MULTIPLY -> BlendMode.MULTIPLY
            Mode.SCREEN -> BlendMode.SCREEN
            Mode.CUT -> BlendMode.DST_OUT
            null -> null
        }
    }

    fun fill(col: String, shape: Path.() -> Unit) {
        c.drawPath(Path().apply(shape), ready(inkOf(col)))
    }

    /** Filled with a gradient, and lifted by a soft shadow when it's given one: its color, spread and drop. */
    fun fill(shader: Shader, shadow: String? = null, spread: Float = 0f, drop: Float = 0f, shape: Path.() -> Unit) {
        val p = ready(0xff000000.toInt(), shader)
        if (shadow != null) p.setShadowLayer((((spread / 2f) - 0.5f) / 0.57735f).coerceAtLeast(0.1f), 0f, drop, inkOf(shadow))
        c.drawPath(Path().apply(shape), p)
        p.clearShadowLayer()
    }

    fun fill(col: String, shadow: String, spread: Float, drop: Float, shape: Path.() -> Unit) {
        val p = ready(inkOf(col))
        p.setShadowLayer((((spread / 2f) - 0.5f) / 0.57735f).coerceAtLeast(0.1f), 0f, drop, inkOf(shadow))
        c.drawPath(Path().apply(shape), p)
        p.clearShadowLayer()
    }

    fun line(col: String, w: Float, shape: Path.() -> Unit) = stroke(ready(inkOf(col)), w, shape)
    fun line(shader: Shader, w: Float, shape: Path.() -> Unit) = stroke(ready(0xff000000.toInt(), shader), w, shape)

    private fun stroke(p: Paint, w: Float, shape: Path.() -> Unit) {
        p.style = Paint.Style.STROKE
        p.strokeWidth = w
        p.strokeCap = Paint.Cap.ROUND
        p.strokeJoin = Paint.Join.ROUND
        c.drawPath(Path().apply(shape), p)
    }

    fun ell(col: String, x: Float, y: Float, a: Float, b: Float, t: Float = 0f) {
        val p = ready(inkOf(col))
        oval.set(x - a, y - b, x + a, y + b)
        if (t == 0f) c.drawOval(oval, p) else {
            c.save()
            c.rotate(t * 57.29578f, x, y)
            c.drawOval(oval, p)
            c.restore()
        }
    }

    fun box(col: String, x: Float, y: Float, w: Float, h: Float, r: Float) {
        c.drawRoundRect(x, y, x + w, y + h, r, r, ready(inkOf(col)))
    }

    /** [draw], only where [shape] is. */
    inline fun clip(shape: Path.() -> Unit, draw: Pen.() -> Unit) {
        c.save()
        c.clipPath(Path().apply(shape))
        draw()
        c.restore()
    }

    fun picture(b: android.graphics.Bitmap, x: Float, y: Float, w: Float, h: Float, strength: Float = 1f, flip: Boolean = false) {
        val p = ready(0xff000000.toInt())
        p.isFilterBitmap = true
        p.alpha = (255 * strength * alpha + 0.5f).toInt()
        oval.set(0f, 0f, w, h)
        c.save()
        c.translate(if (flip) x + w else x, y)
        if (flip) c.sized(-1f, 1f)
        c.drawBitmap(b, null, oval, p)
        c.restore()
    }
}

internal fun rampOf(x0: Float, y0: Float, x1: Float, y1: Float, vararg stops: Pair<Float, String>): Shader =
    LinearGradient(x0, y0, x1, y1, IntArray(stops.size) { inkOf(stops[it].second) }, FloatArray(stops.size) { stops[it].first }, Shader.TileMode.CLAMP)

internal fun glowOf(x: Float, y: Float, r: Float, vararg stops: Pair<Float, String>): Shader =
    RadialGradient(x, y, r, IntArray(stops.size) { inkOf(stops[it].second) }, FloatArray(stops.size) { stops[it].first }, Shader.TileMode.CLAMP)

/** A closed shape from a radius for every angle. */
internal inline fun Path.round(r: Float, n: Int = 90, f: (Float) -> Float) {
    for (i in 0..n) {
        val a = i / n.toFloat() * TURN
        val q = f(a) * r
        if (i == 0) moveTo(cos(a) * q, sin(a) * q) else lineTo(cos(a) * q, sin(a) * q)
    }
    close()
}

/** An arc on its own, from one angle to another, as a line that's then drawn. */
internal fun Path.arc(x: Float, y: Float, r: Float, from: Float, to: Float) {
    addArc(RectF(x - r, y - r, x + r, y + r), from * 57.29578f, (to - from) * 57.29578f)
}
