package com.glasscast.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import com.glasscast.app.ui.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.path
import androidx.compose.ui.unit.dp
import com.glasscast.app.data.EpisodeSort

/**
 * Episode order, as two drawn icons: three bars beside an arrow. Newest first
 * is a descending list — bars shortening, arrow down; oldest first is the
 * reverse. Stroked with round ends to sit with the rest of the icon set.
 */
private fun sortIcon(name: String, newestFirst: Boolean): ImageVector =
    ImageVector.Builder(name, 24.dp, 24.dp, 24f, 24f).apply {
        val bars = if (newestFirst) listOf(10f, 7f, 4f) else listOf(4f, 7f, 10f)
        bars.forEachIndexed { i, length ->
            val y = 7f + 5f * i
            path(
                stroke = SolidColor(Color.Black),
                strokeLineWidth = 2f,
                strokeLineCap = StrokeCap.Round
            ) {
                moveTo(3.5f, y)
                lineTo(3.5f + length, y)
            }
        }
        path(
            stroke = SolidColor(Color.Black),
            strokeLineWidth = 2f,
            strokeLineCap = StrokeCap.Round,
            strokeLineJoin = StrokeJoin.Round
        ) {
            if (newestFirst) {
                moveTo(18.5f, 5f); lineTo(18.5f, 19f)
                moveTo(15.5f, 16f); lineTo(18.5f, 19f); lineTo(21.5f, 16f)
            } else {
                moveTo(18.5f, 19f); lineTo(18.5f, 5f)
                moveTo(15.5f, 8f); lineTo(18.5f, 5f); lineTo(21.5f, 8f)
            }
        }
    }.build()

val NewestFirstIcon: ImageVector by lazy { sortIcon("NewestFirst", newestFirst = true) }
val OldestFirstIcon: ImageVector by lazy { sortIcon("OldestFirst", newestFirst = false) }

/** The order toggle for a show's episodes, sized and styled as a [Pill]. */
@Composable
fun SortPill(sort: EpisodeSort, onToggle: () -> Unit) {
    val newest = sort == EpisodeSort.NEWEST_FIRST
    // Sea Glass: the same quiet groove as the pills beside it.
    val tokens = com.glasscast.app.ui.seaglass.LocalSea.current
    Box(
        Modifier
            .buttonGlass(
                if (tokens != null) com.glasscast.app.ui.seaglass.quietFill(tokens)
                else MaterialTheme.colorScheme.onBackground.copy(alpha = 0.10f),
                RoundedCornerShape(18.dp)
            )
            .then(if (tokens != null) Modifier.border(0.75.dp, tokens.hairline, RoundedCornerShape(18.dp)) else Modifier)
            .clickable(onClick = onToggle)
            .padding(horizontal = 12.dp, vertical = 8.dp)
    ) {
        Icon(
            imageVector = if (newest) NewestFirstIcon else OldestFirstIcon,
            contentDescription = if (newest) tr("Newest first") else tr("Oldest first"),
            tint = buttonInk(MaterialTheme.colorScheme.onBackground),
            modifier = Modifier.size(20.dp)
        )
    }
}

/**
 * Shuffle (2.4), drawn after Jonathan's pick: two strands crossing, one
 * passing over the other (the one under it broken either side), each ending
 * in an open arrowhead. Stroked at 2, round ends and joins, the same weight
 * as the infinity it sits beside in Up Next and the player's ⋯.
 */
val ShuffleIcon: ImageVector by lazy {
    ImageVector.Builder("Shuffle", 24.dp, 24.dp, 24f, 24f).apply {
        listOf<androidx.compose.ui.graphics.vector.PathBuilder.() -> Unit>(
            // Over: top left to bottom right.
            {
                moveTo(2.5f, 7.5f); lineTo(6.6f, 7.5f)
                curveTo(11.4f, 7.5f, 12.6f, 16.5f, 17.4f, 16.5f)
                lineTo(21f, 16.5f)
            },
            // Under: bottom left up to the crossing, then on from it to the top right.
            {
                moveTo(2.5f, 16.5f); lineTo(6.6f, 16.5f)
                curveTo(8.14f, 16.5f, 9.3f, 15.58f, 10.34f, 14.33f)
                moveTo(13.66f, 9.67f)
                curveTo(14.7f, 8.42f, 15.86f, 7.5f, 17.4f, 7.5f)
                lineTo(21f, 7.5f)
            },
            // The arrowheads.
            {
                moveTo(18.2f, 4.7f); lineTo(21f, 7.5f); lineTo(18.2f, 10.3f)
                moveTo(18.2f, 13.7f); lineTo(21f, 16.5f); lineTo(18.2f, 19.3f)
            }
        ).forEach { draw ->
            path(
                stroke = SolidColor(Color.Black),
                strokeLineWidth = 2f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round,
                pathBuilder = draw
            )
        }
    }.build()
}

/** One of Jonathan's own drawings, as its outlines on the 24dp grid. */
private fun drawnIcon(name: String, vararg outlines: String): ImageVector =
    ImageVector.Builder(name, 24.dp, 24.dp, 24f, 24f).apply {
        outlines.forEach { addPath(androidx.compose.ui.graphics.vector.addPathNodes(it), fill = SolidColor(Color.Black)) }
    }.build()

/**
 * Play next and Play later, after his drawings: the queue as three bars, the
 * short one where the episode goes in (the top, or the foot) with a plus
 * beside it.
 */
val PlayNextIcon: ImageVector by lazy {
    drawnIcon(
        "PlayNext",
        "M3.33,16.71H20.68A1.33,1.33 0 0 1 20.68,19.36H3.33A1.33,1.33 0 0 1 3.33,16.71Z",
        "M3.33,11.88H20.68A1.33,1.33 0 0 1 20.68,14.52H3.33A1.33,1.33 0 0 1 3.33,11.88Z",
        "M3.33,7.04H12.98A1.33,1.33 0 0 1 12.98,9.69H3.33A1.33,1.33 0 0 1 3.33,7.04Z",
        "M18.35,5.46A0.83,0.83 0 0 1 20.00,5.46V6.64H21.18A0.83,0.83 0 0 1 21.18,8.29H20.00V9.46A0.83,0.83 0 0 1 18.35,9.46V8.29H17.18A0.83,0.83 0 0 1 17.18,6.64H18.35Z"
    )
}
val PlayLaterIcon: ImageVector by lazy {
    drawnIcon(
        "PlayLater",
        "M3.33,4.64H20.68A1.33,1.33 0 0 1 20.68,7.29H3.33A1.33,1.33 0 0 1 3.33,4.64Z",
        "M3.33,9.48H20.68A1.33,1.33 0 0 1 20.68,12.12H3.33A1.33,1.33 0 0 1 3.33,9.48Z",
        "M3.33,14.31H12.98A1.33,1.33 0 0 1 12.98,16.96H3.33A1.33,1.33 0 0 1 3.33,14.31Z",
        "M18.35,14.54A0.83,0.83 0 0 1 20.00,14.54V15.71H21.18A0.83,0.83 0 0 1 21.18,17.36H20.00V18.54A0.83,0.83 0 0 1 18.35,18.54V17.36H17.18A0.83,0.83 0 0 1 17.18,15.71H18.35Z"
    )
}

/**
 * A show's new-episode notifications, on and off: a bell with a check or a
 * cross cut out of it, after his drawings.
 */
val BellOnIcon: ImageVector by lazy {
    drawnIcon(
        "BellOn",
        "M12,1.8C12.92,1.8 13.66,2.54 13.66,3.46C13.66,3.62 13.64,3.77 13.6,3.92C16.62,4.63 18.88,7.3 18.88,10.5L18.88,11.85C18.88,13.85 19.51,14.74 20.45,15.63C20.93,16.08 21.08,16.77 20.84,17.38C20.6,17.99 20.01,18.39 19.35,18.39L4.65,18.39C3.99,18.39 3.4,17.99 3.16,17.38C2.92,16.77 3.07,16.08 3.55,15.63C4.49,14.74 5.12,13.85 5.12,11.85L5.12,10.5C5.12,7.3 7.38,4.63 10.4,3.92C10.36,3.77 10.34,3.62 10.34,3.46C10.34,2.54 11.08,1.8 12,1.8ZM9.66,11.23Q9.61,11.18 9.54,11.13Q9.47,11.09 9.4,11.06Q9.33,11.03 9.25,11.01Q9.17,11 9.09,11Q9.01,11 8.93,11.02Q8.85,11.03 8.78,11.06Q8.71,11.09 8.64,11.14Q8.58,11.18 8.52,11.24Q8.46,11.3 8.42,11.36Q8.38,11.43 8.35,11.5Q8.32,11.58 8.3,11.66Q8.29,11.73 8.29,11.81Q8.29,11.89 8.3,11.97Q8.32,12.05 8.35,12.12Q8.38,12.2 8.43,12.26Q8.47,12.33 8.53,12.38L10.61,14.44Q10.67,14.5 10.74,14.54Q10.8,14.59 10.88,14.62Q10.95,14.65 11.03,14.66Q11.11,14.68 11.19,14.67Q11.27,14.67 11.35,14.66Q11.42,14.64 11.5,14.61Q11.57,14.58 11.64,14.53Q11.7,14.49 11.76,14.43Q11.77,14.42 11.79,14.4L15.81,9.87Q15.86,9.81 15.9,9.74Q15.94,9.67 15.97,9.59Q15.99,9.52 16,9.44Q16.02,9.36 16.01,9.28Q16.01,9.2 15.99,9.12Q15.97,9.05 15.93,8.98Q15.9,8.9 15.85,8.84Q15.8,8.78 15.74,8.72Q15.68,8.67 15.61,8.63Q15.54,8.59 15.47,8.56Q15.39,8.54 15.31,8.53Q15.23,8.52 15.15,8.52Q15.07,8.53 15,8.55Q14.92,8.57 14.85,8.6Q14.78,8.64 14.71,8.69Q14.65,8.73 14.6,8.79L11.14,12.69Z",
        "M9.38,19.33L14.62,19.33C14.62,20.91 13.45,22.2 12,22.2C10.55,22.2 9.38,20.91 9.38,19.33Z"
    )
}
val BellOffIcon: ImageVector by lazy {
    drawnIcon(
        "BellOff",
        "M12,1.8C12.92,1.8 13.66,2.54 13.66,3.46C13.66,3.62 13.64,3.77 13.6,3.92C16.62,4.63 18.88,7.3 18.88,10.5L18.88,11.85C18.88,13.85 19.51,14.74 20.45,15.63C20.93,16.08 21.08,16.77 20.84,17.38C20.6,17.99 20.01,18.39 19.35,18.39L4.65,18.39C3.99,18.39 3.4,17.99 3.16,17.38C2.92,16.77 3.07,16.08 3.55,15.63C4.49,14.74 5.12,13.85 5.12,11.85L5.12,10.5C5.12,7.3 7.38,4.63 10.4,3.92C10.36,3.77 10.34,3.62 10.34,3.46C10.34,2.54 11.08,1.8 12,1.8ZM10.03,8.46Q9.97,8.4 9.91,8.36Q9.84,8.31 9.77,8.28Q9.7,8.25 9.62,8.24Q9.54,8.22 9.47,8.22Q9.39,8.22 9.31,8.24Q9.23,8.25 9.16,8.28Q9.09,8.31 9.02,8.36Q8.96,8.4 8.9,8.46Q8.85,8.51 8.8,8.58Q8.76,8.64 8.73,8.71Q8.7,8.79 8.68,8.86Q8.67,8.94 8.67,9.02Q8.67,9.1 8.68,9.17Q8.7,9.25 8.73,9.32Q8.76,9.4 8.8,9.46Q8.85,9.53 8.9,9.58L10.87,11.55L8.9,13.52Q8.85,13.58 8.8,13.64Q8.76,13.71 8.73,13.78Q8.7,13.85 8.68,13.93Q8.67,14.01 8.67,14.09Q8.67,14.17 8.68,14.24Q8.7,14.32 8.73,14.39Q8.76,14.46 8.8,14.53Q8.85,14.59 8.9,14.65Q8.96,14.71 9.02,14.75Q9.09,14.79 9.16,14.82Q9.23,14.85 9.31,14.87Q9.39,14.88 9.47,14.88Q9.54,14.88 9.62,14.87Q9.7,14.85 9.77,14.82Q9.84,14.79 9.91,14.75Q9.97,14.71 10.03,14.65L12,12.68L13.97,14.65Q14.03,14.71 14.09,14.75Q14.16,14.79 14.23,14.82Q14.3,14.85 14.38,14.87Q14.46,14.88 14.53,14.88Q14.61,14.88 14.69,14.87Q14.77,14.85 14.84,14.82Q14.91,14.79 14.98,14.75Q15.04,14.71 15.1,14.65Q15.15,14.59 15.2,14.53Q15.24,14.46 15.27,14.39Q15.3,14.32 15.32,14.24Q15.33,14.17 15.33,14.09Q15.33,14.01 15.32,13.93Q15.3,13.85 15.27,13.78Q15.24,13.71 15.2,13.64Q15.15,13.58 15.1,13.52L13.13,11.55L15.1,9.58Q15.15,9.53 15.2,9.46Q15.24,9.4 15.27,9.32Q15.3,9.25 15.32,9.17Q15.33,9.1 15.33,9.02Q15.33,8.94 15.32,8.86Q15.3,8.79 15.27,8.71Q15.24,8.64 15.2,8.58Q15.15,8.51 15.1,8.46Q15.04,8.4 14.98,8.36Q14.91,8.31 14.84,8.28Q14.77,8.25 14.69,8.24Q14.61,8.22 14.53,8.22Q14.46,8.22 14.38,8.24Q14.3,8.25 14.23,8.28Q14.16,8.31 14.09,8.36Q14.03,8.4 13.97,8.46L12,10.43Z",
        "M9.38,19.33L14.62,19.33C14.62,20.91 13.45,22.2 12,22.2C10.55,22.2 9.38,20.91 9.38,19.33Z"
    )
}
