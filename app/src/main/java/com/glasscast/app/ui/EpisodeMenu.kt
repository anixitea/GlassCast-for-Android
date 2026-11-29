package com.glasscast.app.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.glasscast.app.data.Episode

/**
 * What an episode's ⋯ menu offers (2.3). Built once by the root, which is
 * what can play, queue, mark and download, and read by every row through
 * [LocalEpisodeMenu], so a row only has to say which episode it is.
 */
class EpisodeMenuSource(
    /**
     * [onShowPage]: the menu is open on the episode's own show page, so it
     * leaves out Go to show and has Mark this and older (which belongs among
     * the show's episodes, not in the player or a list of everything).
     */
    val content: (episode: Episode, onShowPage: Boolean) -> MenuContent
)

/** Null where episodes can't be acted on (a show you're only previewing). */
val LocalEpisodeMenu = compositionLocalOf<EpisodeMenuSource?> { null }

/**
 * An episode's ⋯: the button, and the episode's tray when it's open. The row
 * holds [expanded], so a long-press on the row opens the same tray. Nothing
 * at all where there's no [LocalEpisodeMenu].
 */
@Composable
fun EpisodeMoreButton(
    episode: Episode,
    expanded: Boolean,
    onExpandedChange: (Boolean) -> Unit,
    tint: Color,
    modifier: Modifier = Modifier,
    onShowPage: Boolean = false,
    size: Dp = 34.dp,
    /** Where the tray grows from, if not the button: the row, when it was held for it (2.4). */
    anchor: MenuAnchor? = null
) {
    val source = LocalEpisodeMenu.current ?: return
    // Built only while open (a long show has hundreds of rows, each with its
    // ⋯), and kept as it was for the tray to fold away with.
    val last = remember { arrayOfNulls<MenuContent>(1) }
    val content = if (expanded) source.content(episode, onShowPage).also { last[0] = it } else last[0] ?: Closed
    MoreButton(
        expanded = expanded,
        onClick = { onExpandedChange(!expanded) },
        tint = tint,
        modifier = modifier,
        size = size
    ) {
        GlassMenu(
            expanded = expanded,
            onDismiss = { onExpandedChange(false) },
            content = content,
            anchor = anchor ?: LocalMenuAnchor.current
        )
    }
}

private val Closed = MenuContent()

/** Whether rows here can open an episode menu at all. */
@Composable
fun episodeMenuAvailable(): Boolean = LocalEpisodeMenu.current != null
