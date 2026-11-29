package com.glasscast.app.tv

import androidx.compose.foundation.background
import androidx.compose.foundation.focusable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.glasscast.app.data.Feed
import com.glasscast.app.ui.Artwork
import com.glasscast.app.ui.ArtworkColors
import com.glasscast.app.ui.FolderCovers
import com.glasscast.app.ui.UnplayedBadge
import com.glasscast.app.ui.chromeButton
import com.glasscast.app.ui.showCount
import com.glasscast.app.ui.tr

/*
 * Library folders on the TV (2.1). They're made and arranged on the phone
 * and arrive with the library's sync; the TV shows them the same way: a
 * tile of four covers in the grid, and a page of the folder's shows.
 */

/** A show in the TV's grid: its cover with its unplayed count, its name and who makes it. */
@Composable
internal fun TvShowTile(
    feed: Feed,
    unplayed: Int,
    colors: ArtworkColors,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    Column(modifier.tvFocusable(accent = colors.chromeButton, onClick = onClick)) {
        Box {
            // Decoded near the size it's shown: a tile on the Streamer's
            // 1080p interface is about 140dp wide. At 260dp every cover
            // cost four times the pixels to decode and keep in memory.
            Artwork(url = feed.imageUrl, sizeDp = 180.dp, corner = 16.dp, fill = true)
            UnplayedBadge(
                count = unplayed,
                small = false,
                art = feed.imageUrl,
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(8.dp)
            )
        }
        Spacer(Modifier.height(10.dp))
        Column(Modifier.padding(horizontal = 4.dp, vertical = 2.dp)) {
            Text(
                text = feed.title,
                style = MaterialTheme.typography.titleSmall,
                color = colors.content,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
            if (feed.author.isNotBlank()) {
                Text(
                    text = feed.author,
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.contentVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

/** A folder in the TV's grid: four covers in a pane, its name and how many shows. */
@Composable
internal fun TvFolderTile(
    name: String,
    feeds: List<Feed>,
    unplayed: Int,
    colors: ArtworkColors,
    modifier: Modifier = Modifier,
    coverUrl: String = "",
    onClick: () -> Unit
) {
    Column(modifier.tvFocusable(accent = colors.chromeButton, onClick = onClick)) {
        Box {
            FolderCovers(
                feeds = feeds,
                corner = 16.dp,
                coverUrl = coverUrl,
                fill = colors.content.copy(alpha = 0.10f),
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(1f)
            )
            UnplayedBadge(
                count = unplayed,
                small = false,
                art = com.glasscast.app.ui.folderBadgeArt(feeds, coverUrl),
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(8.dp)
            )
        }
        Spacer(Modifier.height(10.dp))
        Column(Modifier.padding(horizontal = 4.dp, vertical = 2.dp)) {
            Text(
                text = name,
                style = MaterialTheme.typography.titleSmall,
                color = colors.content,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = showCount(feeds.size),
                style = MaterialTheme.typography.bodySmall,
                color = colors.contentVariant,
                maxLines = 1
            )
        }
    }
}

/** Inside a folder: its name, and its shows in the Library's grid. Back returns to Library. */
@Composable
fun TvFolderScreen(
    name: String,
    feeds: List<Feed>,
    unplayed: (Feed) -> Int,
    colors: ArtworkColors,
    focusRequester: FocusRequester,
    onOpenFeed: (Feed) -> Unit
) {
    if (feeds.isEmpty()) {
        // Something has to hold focus while the folder closes itself.
        Box(
            Modifier
                .fillMaxSize()
                .focusRequester(focusRequester)
                .focusable()
        )
        return
    }
    LazyVerticalGrid(
        columns = GridCells.Fixed(5),
        contentPadding = PaddingValues(
            start = TvSpacing.overscanH,
            end = TvSpacing.overscanH,
            top = TvSpacing.overscanV,
            bottom = TvSpacing.overscanV + 16.dp
        ),
        horizontalArrangement = Arrangement.spacedBy(TvSpacing.tileGap),
        verticalArrangement = Arrangement.spacedBy(TvSpacing.tileGap),
        modifier = Modifier.fillMaxSize()
    ) {
        item(span = { GridItemSpan(maxLineSpan) }, key = "heading") {
            Column(Modifier.padding(bottom = 20.dp)) {
                Text(
                    text = name,
                    style = MaterialTheme.typography.displaySmall,
                    color = colors.content,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    text = showCount(feeds.size),
                    style = MaterialTheme.typography.bodyMedium,
                    color = colors.contentVariant
                )
            }
        }
        itemsIndexed(feeds, key = { _, feed -> feed.url }, contentType = { _, _ -> "show" }) { index, feed ->
            TvShowTile(
                feed = feed,
                unplayed = unplayed(feed),
                colors = colors,
                modifier = if (index == 0) Modifier.focusRequester(focusRequester) else Modifier,
                onClick = { onOpenFeed(feed) }
            )
        }
    }
}

/** "Heard before", on a TV episode row: a quiet label in the accent. */
@Composable
internal fun TvHeardBeforeTag(colors: ArtworkColors) {
    Box(
        Modifier
            .clip(RoundedCornerShape(percent = 50))
            .background(colors.chromeButton.copy(alpha = 0.18f))
            .padding(horizontal = 10.dp, vertical = 3.dp)
    ) {
        Text(
            text = tr("Heard before"),
            style = MaterialTheme.typography.labelMedium,
            color = colors.chromeButton
        )
    }
}
