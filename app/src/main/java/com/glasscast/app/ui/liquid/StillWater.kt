package com.glasscast.app.ui.liquid

import android.graphics.BitmapShader
import android.graphics.Paint
import android.graphics.RuntimeShader
import android.graphics.Shader
import android.os.Build
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.unit.IntSize
import com.glasscast.app.player.VoiceLevel
import com.glasscast.app.ui.rememberFrameClock

/*
 * The player's page in the Liquid finish (2.7.5): under the cover, the cover
 * in water. In Frosted what's down there is only the cover's colors, which is
 * all that would come through ground glass anyway. Clear glass wants something
 * to bend, so here the reflection is one you can make out.
 *
 * It's still while nothing plays. While something does, the voice is what
 * moves it: slow ripples, longer and lower toward the foot of the screen,
 * which is the near side of the water, and next to none along the line where
 * it meets the cover.
 */
private const val WATER_AGSL = """
uniform shader img;
uniform float2 size;
uniform float2 src;
uniform float seam;
uniform float t;
uniform float amp;

half4 main(float2 p) {
    float2 at = p / size;
    float deep = max(at.y - seam, 0.0) / max(1.0 - seam, 0.001);
    // Ripples crowd together with distance, up toward the cover.
    float row = pow(deep, 0.62) * 34.0;
    float k = smoothstep(0.0, 0.42, deep);
    float a = sin(row - t * 1.25 + at.x * 1.7) * 0.62 + sin(row * 1.73 + t * 0.83 - at.x * 3.1) * 0.38;
    float b = cos(row * 0.91 - t * 1.05 - at.x * 2.3);
    float2 q = p + float2(a, b * 0.75) * amp * k;
    return img.eval(clamp(q / size, 0.001, 0.999) * src);
}
"""

private class Water {
    private val shader = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) runCatching { RuntimeShader(WATER_AGSL) }.getOrNull() else null
    private val paint = Paint()
    private var held: ImageBitmap? = null

    fun draw(canvas: android.graphics.Canvas, image: ImageBitmap, w: Float, h: Float, seam: Float, t: Float, amp: Float): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU || !canvas.isHardwareAccelerated) return false
        val s = shader as? RuntimeShader ?: return false
        return runCatching {
            if (held !== image) {
                held = image
                s.setInputShader("img", BitmapShader(image.asAndroidBitmap(), Shader.TileMode.CLAMP, Shader.TileMode.CLAMP).apply { filterMode = BitmapShader.FILTER_MODE_LINEAR })
            }
            s.setFloatUniform("size", w, h)
            s.setFloatUniform("src", image.width.toFloat(), image.height.toFloat())
            s.setFloatUniform("seam", seam)
            s.setFloatUniform("t", t)
            s.setFloatUniform("amp", amp)
            paint.shader = s
            canvas.drawRect(0f, 0f, w, h, paint)
            true
        }.getOrDefault(false)
    }
}

/** [image], a cover over its own reflection, with the reflection in water. The cover ends [seam] of the way down. */
@Composable
internal fun StillWater(image: ImageBitmap, seam: Float, playing: Boolean, modifier: Modifier = Modifier) {
    val water = remember { Water() }
    val clock = rememberFrameClock(running = playing, fps = 30)
    val stirred by animateFloatAsState(if (playing) 1f else 0f, tween(1400), label = "stirred")
    val level = remember { FloatArray(1) { 0.4f } }
    Canvas(modifier) {
        val t = clock.value
        if (playing) level[0] += (VoiceLevel.current() - level[0]) * 0.12f
        val amp = (1.6f + stirred * (1.2f + 5.2f * level[0])) * density
        if (!water.draw(drawContext.canvas.nativeCanvas, image, size.width, size.height, seam, t, amp)) drawImage(
            image, dstSize = IntSize(size.width.toInt(), size.height.toInt()), filterQuality = FilterQuality.Low
        )
    }
}
