package com.glasscast.app.ui

import android.content.Intent
import android.net.Uri
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import com.glasscast.app.R
import kotlinx.coroutines.delay
import kotlin.math.abs
import kotlin.random.Random

/** Settings.newsTold's number for this piece of news. The next one is 2. */
internal const val GLASSTV_NEWS = 1

private const val GLASSTV_PAGE = "https://theglassmaker.github.io/glasstv/"

/**
 * GlassTV is out (2.7.5). It comes up by itself over the app the first time
 * it's opened after an update to this version, and never again, whatever is
 * tapped: GlassCastRoot marks it as told before it shows it. Phones only.
 */
@Composable
internal fun GlassTvNews(onDismiss: () -> Unit) {
    val context = LocalContext.current
    SheetPanel(
        onDismiss = onDismiss,
        title = tr("GlassTV 1.0 is here"),
        subtitle = tr("For Android TV and Google TV"),
        lead = {
            Image(
                painter = painterResource(R.drawable.news_glasstv_icon),
                contentDescription = null,
                modifier = Modifier.size(48.dp).clip(RoundedCornerShape(13.dp))
            )
        },
        tall = true,
        anchor = null
    ) { c, close ->
        CatOnTheTv(Modifier.fillMaxWidth().aspectRatio(PICTURE.width / PICTURE.height).clip(RoundedCornerShape(24.dp)))
        Spacer(Modifier.height(16.dp))
        PanelNote(tr("A new home screen for your TV, from the maker of GlassCast. It's free, with no ads and no account."), c)
        Spacer(Modifier.height(18.dp))
        PanelButtons {
            PanelButton(tr("Not Now"), c, Modifier.weight(1f)) { close() }
            PanelButton(tr("Take a Look"), c, Modifier.weight(1f), fill = c.accent) {
                close()
                runCatching {
                    context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(GLASSTV_PAGE)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                }
            }
        }
        Spacer(Modifier.height(4.dp))
    }
}

/** The picture's own measure, and where the cat's feet are in it. */
private val PICTURE = Size(620f, 400f)
private val CAT = Offset(396f, 121f)
private const val CAT_SIZE = 0.92f
private val FUR = Color(0xFF1C1726)

/**
 * GlassTV's home screen on a TV, and a cat on the TV. The picture has all of
 * it but the cat's tail, which hangs over the screen and swings, and its
 * eyelids: it blinks now and then.
 */
@Composable
private fun CatOnTheTv(modifier: Modifier) {
    val swing by rememberInfiniteTransition(label = "tail").animateFloat(
        initialValue = -1f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(1_500, easing = FastOutSlowInEasing), RepeatMode.Reverse),
        label = "swing"
    )
    val lids = remember { Animatable(0f) }
    LaunchedEffect(Unit) {
        val chance = Random(7)
        delay(1_400)
        while (true) {
            // Twice in a row, sometimes.
            repeat(if (chance.nextInt(3) == 0) 2 else 1) {
                lids.animateTo(1f, tween(70))
                delay(60)
                lids.animateTo(0f, tween(110))
                delay(90)
            }
            delay(1_900L + chance.nextInt(2_600))
        }
    }
    val tail = remember { Path() }
    Box(modifier) {
        Image(painterResource(R.drawable.news_glasstv), contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
        Canvas(Modifier.fillMaxSize()) {
            val k = size.width / PICTURE.width
            withTransform({
                scale(k, k, Offset.Zero)
                translate(CAT.x, CAT.y)
                scale(CAT_SIZE, CAT_SIZE, Offset.Zero)
            }) {
                val s = swing
                tail.rewind()
                tail.moveTo(25f, -7f)
                tail.cubicTo(52f, -10f, 58f + 3f * s, 8f, 54f + 7f * s, 30f)
                tail.cubicTo(51f + 10f * s, 48f, 58f + 15f * s, 60f - 3f * abs(s), 72f + 15f * s, 56f - 5f * s)
                drawPath(tail, FUR, style = Stroke(width = 9.6f, cap = StrokeCap.Round))
                if (lids.value > 0f) for (side in floatArrayOf(-1f, 1f)) {
                    // Down over the eye: fur on fur, all round it.
                    drawRect(FUR, Offset(side * 11.5f - 8.4f, -78.2f), Size(16.8f, 18.8f * lids.value))
                    if (lids.value > 0.7f) drawArc(
                        Color(0xFF8C7AA8), 20f, 140f, useCenter = false,
                        topLeft = Offset(side * 11.5f - 6f, -72.5f), size = Size(12f, 8f),
                        style = Stroke(width = 1.8f, cap = StrokeCap.Round)
                    )
                }
            }
        }
    }
}
