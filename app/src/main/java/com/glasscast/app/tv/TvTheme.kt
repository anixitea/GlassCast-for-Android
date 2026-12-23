package com.glasscast.app.tv

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/**
 * Overscan margin.
 *
 * Television panels still crop the edges of the picture — 5% horizontally and
 * vertically is the long-standing safe area, and on a 1080p surface that is
 * 48dp by 27dp. Anything outside it may simply not exist on someone's set.
 * Content scrolls under this margin; it never starts inside it.
 */
object TvSpacing {
    val overscanH = 48.dp
    val overscanV = 27.dp

    /** The nav rail's resting and expanded widths. */
    val railCollapsed = 92.dp
    val railExpanded = 248.dp

    /** Gap between focusable tiles — wider than touch, because focus needs room to read. */
    val tileGap = 24.dp
}

/**
 * What's the TV's in every look: its type. One call for all three, so that
 * choosing a look in Settings changes how the page is drawn and not which page
 * it is, and the remote stays where it was.
 */
@Composable
fun ProvideTv(content: @Composable () -> Unit) {
    val type = MaterialTheme.typography
    MaterialTheme(typography = remember(type) { type.forTheSofa() }, content = content)
}

/**
 * The phone's type a step up, for across a room: nothing under 13sp, the
 * names in rows and tiles at 17 to 19, and the headings over shelves with
 * some weight to them (they weren't set at all, and came out thin).
 *
 * It's a step and no more. A TV is a bigger screen from further off, and the
 * two nearly cancel: what it wants is fewer things on it, not giant ones.
 */
private fun Typography.forTheSofa(): Typography = copy(
    displaySmall = displaySmall.copy(fontSize = 37.sp, lineHeight = 43.sp),
    headlineSmall = headlineSmall.copy(fontSize = 23.sp, lineHeight = 29.sp, fontWeight = FontWeight.SemiBold),
    titleLarge = titleLarge.copy(fontSize = 23.sp, lineHeight = 29.sp, fontWeight = FontWeight.SemiBold),
    titleMedium = titleMedium.copy(fontSize = 19.sp, lineHeight = 25.sp),
    titleSmall = titleSmall.copy(fontSize = 17.sp, lineHeight = 22.sp),
    bodyLarge = bodyLarge.copy(fontSize = 18.sp, lineHeight = 26.sp),
    bodyMedium = bodyMedium.copy(fontSize = 17.sp, lineHeight = 24.sp),
    bodySmall = bodySmall.copy(fontSize = 15.sp, lineHeight = 20.sp),
    labelLarge = labelLarge.copy(fontSize = 15.sp, lineHeight = 20.sp),
    labelMedium = labelMedium.copy(fontSize = 13.5.sp, lineHeight = 18.sp),
    labelSmall = labelSmall.copy(fontSize = 13.sp, lineHeight = 17.sp)
)
