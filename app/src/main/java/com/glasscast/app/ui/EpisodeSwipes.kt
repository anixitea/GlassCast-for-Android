package com.glasscast.app.ui

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Done
import androidx.compose.material.icons.filled.DoneAll
import androidx.compose.material.icons.filled.RemoveDone
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import com.glasscast.app.data.DownloadEntry
import com.glasscast.app.data.DownloadState
import com.glasscast.app.ui.liquid.LiquidIcons
import com.glasscast.app.ui.liquid.LocalLiquid

/**
 * The two swipes on an episode row: **left downloads it**, **right marks it
 * played**, or unplayed if it already is. On a show's own page right takes the
 * earlier ones with it ([onMarkEarlier]). Swiped left again, one that's on its
 * way is canceled and one that's here is taken off the phone; the drop that
 * comes out of the row says which (see [MeltSwipe]).
 *
 * Left was Up Next until Material Glass. Queueing is in the row's ⋯, at the
 * top, and downloading is what people want from a row in one move. Since 2.7.5
 * the menu has Download and Mark as played too: a swipe nobody told you about
 * is not a place to keep the only way to do something.
 */
@Composable
fun EpisodeSwipes(
    accent: Color,
    /** Its download, if it has one: what the left swipe does goes by it. */
    download: DownloadEntry?,
    onDownload: () -> Unit,
    modifier: Modifier = Modifier,
    /** Off for shows that aren't in the library. */
    enabled: Boolean = true,
    /** Whether the episode is played now — decides which way the right swipe flips it. */
    played: Boolean = false,
    onTogglePlayed: () -> Unit,
    /**
     * This one and every earlier episode, played. Only from an unplayed one:
     * swiped right, a played one is unplayed again and no other is touched.
     */
    onMarkEarlier: (() -> Unit)? = null,
    content: @Composable () -> Unit
) {
    val color = LocalLiquid.current?.tones?.primary ?: accent
    val earlier = if (played) null else onMarkEarlier
    val mark = SwipeAction(
        icon = if (played) Icons.Filled.RemoveDone else if (earlier != null) Icons.Filled.DoneAll else Icons.Filled.Done,
        label = if (played) tr("Mark as unplayed") else if (earlier != null) tr("Mark this and earlier as played") else tr("Mark as played"),
        color = color,
        haptic = if (played) Haptic.ToggleOff else Haptic.ToggleOn,
        run = earlier ?: onTogglePlayed
    )
    val here = download?.state == DownloadState.DONE
    val coming = download?.state == DownloadState.QUEUED || download?.state == DownloadState.RUNNING
    val keep = SwipeAction(
        icon = if (here) Icons.Outlined.DeleteOutline else if (coming) Icons.Filled.Close else LiquidIcons.Downloads,
        label = if (here) tr("Remove download") else if (coming) tr("Cancel download") else tr("Download"),
        color = if (here) MaterialTheme.colorScheme.error else color,
        haptic = if (here || coming) Haptic.ToggleOff else Haptic.ToggleOn,
        run = onDownload
    )
    MeltSwipe(
        right = mark,
        left = keep,
        enabled = enabled,
        // Offered to a screen reader too, which has no swipes to spare.
        modifier = modifier.semantics { if (enabled) customActions = listOf(keep, mark).map { a -> CustomAccessibilityAction(a.label) { a.run(); true } } },
        content = content
    )
}

/**
 * Swipe left to take a row out of its list (Downloads, Up Next, bookmarks),
 * in the error color with a bin. The row comes back and is then removed.
 *
 * [onDownload] adds a right swipe that downloads (Up Next, 2.6), in the accent
 * with the Downloads tab's glyph. Null leaves it off, as it is once a download
 * has started.
 */
@Composable
fun SwipeToDelete(
    onDelete: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    /** What taking it out is called here. */
    description: String? = null,
    onDownload: (() -> Unit)? = null,
    content: @Composable () -> Unit
) {
    MeltSwipe(
        right = onDownload?.let {
            SwipeAction(LiquidIcons.Downloads, tr("Download"), LocalLiquid.current?.tones?.primary ?: MaterialTheme.colorScheme.primary, run = it)
        },
        left = SwipeAction(Icons.Outlined.DeleteOutline, description ?: tr("Delete download"), MaterialTheme.colorScheme.error, run = onDelete),
        enabled = enabled,
        modifier = modifier,
        content = content
    )
}
