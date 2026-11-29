package com.glasscast.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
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
            .clip(RoundedCornerShape(18.dp))
            .background(
                if (tokens != null) com.glasscast.app.ui.seaglass.quietFill(tokens)
                else MaterialTheme.colorScheme.onBackground.copy(alpha = 0.10f)
            )
            .then(if (tokens != null) Modifier.border(0.75.dp, tokens.hairline, RoundedCornerShape(18.dp)) else Modifier)
            .clickable(onClick = onToggle)
            .padding(horizontal = 12.dp, vertical = 8.dp)
    ) {
        Icon(
            imageVector = if (newest) NewestFirstIcon else OldestFirstIcon,
            contentDescription = if (newest) tr("Newest first") else tr("Oldest first"),
            tint = MaterialTheme.colorScheme.onBackground,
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
