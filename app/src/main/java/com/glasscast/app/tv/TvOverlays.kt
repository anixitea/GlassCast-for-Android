package com.glasscast.app.tv

import com.glasscast.app.data.art
import com.glasscast.app.ui.tr
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DoneAll
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.RemoveDone
import com.glasscast.app.ui.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.glasscast.app.data.Episode
import com.glasscast.app.data.Feed
import com.glasscast.app.ui.Artwork
import com.glasscast.app.ui.ArtworkColors
import com.glasscast.app.ui.chromeButton
import com.glasscast.app.ui.chromeSurface
import com.glasscast.app.ui.formatCompact
import com.glasscast.app.ui.formatDate
import com.glasscast.app.ui.requestWhenReady
import com.glasscast.app.ui.stripHtml
import kotlinx.coroutines.delay
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.outlined.Block
import com.glasscast.app.data.DirectoryResult
import com.glasscast.app.ui.rememberArtworkColors
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.text.input.ImeAction
import com.glasscast.app.ui.requestSafely

// ------------------------------------------------------------------ toast

/**
 * A confirmation that something happened — "Added to Up Next" — as a pill
 * with the cover, low on the screen, gone after two seconds. Nothing on the TV
 * said an episode had been queued; this is how it says so now.
 */
@Stable
class TvToastState {
    internal var current by mutableStateOf<Pair<Long, Pair<String, String>>?>(null)
    fun show(text: String, artUrl: String = "") {
        current = System.nanoTime() to (text to artUrl)
    }
}

@Composable
fun TvToastHost(state: TvToastState, accent: Color, modifier: Modifier = Modifier) {
    var visible by remember { mutableStateOf(false) }
    var shown by remember { mutableStateOf("" to "") }
    val current = state.current
    LaunchedEffect(current?.first) {
        val c = current ?: return@LaunchedEffect
        shown = c.second
        visible = true
        delay(2_200)
        visible = false
    }
    Box(modifier.fillMaxSize(), contentAlignment = Alignment.BottomCenter) {
        AnimatedVisibility(
            visible = visible,
            enter = slideInVertically { it / 2 } + fadeIn(),
            exit = slideOutVertically { it / 2 } + fadeOut()
        ) {
            Row(
                Modifier
                    .padding(bottom = TvSpacing.overscanV + 12.dp)
                    .tvPanel(30.dp, Color(0xF01C1A22))
                    .padding(start = 10.dp, end = 26.dp, top = 10.dp, bottom = 10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (shown.second.isNotBlank()) {
                    Artwork(url = shown.second, sizeDp = 40.dp, corner = 10.dp)
                    Spacer(Modifier.width(14.dp))
                }
                Text(shown.first, style = MaterialTheme.typography.titleMedium, color = Color.White)
            }
        }
    }
}

// ------------------------------------------------------------ episode menu

/**
 * What holding select on an episode opens: its cover, title and notes (the
 * "info"), and the actions — play now, play next, add to Up Next, mark
 * played. Back closes it.
 */
@Composable
fun TvEpisodeMenu(
    episode: Episode,
    feed: Feed?,
    colors: ArtworkColors,
    onDismiss: () -> Unit,
    onPlay: () -> Unit,
    onPlayNext: () -> Unit,
    onAddToQueue: () -> Unit,
    onTogglePlayed: () -> Unit,
    /** Unplayed episodes Mark this and earlier would mark, this one included (2.1). */
    olderCount: Int = 0,
    onMarkOlder: () -> Unit = {},
    /** Tagged Heard before (2.1): offers to take the tag off. */
    heardBefore: Boolean = false,
    onNotHeardBefore: () -> Unit = {}
) {
    val first = remember { FocusRequester() }
    val markOlder = olderCount >= 2 || (episode.effectivelyPlayed && olderCount >= 1)
    // The panel has to fit a 540dp screen: each extra row costs the notes lines.
    val extras = (if (markOlder) 1 else 0) + (if (heardBefore) 1 else 0)
    LaunchedEffect(Unit) { first.requestWhenReady() }
    BackHandler { onDismiss() }
    val accent = colors.chromeButton
    val played = episode.effectivelyPlayed
    val notes = remember(episode.description) { stripHtml(episode.description) }
    val detail = remember(episode.guid) {
        listOfNotNull(
            feed?.title,
            episode.pubDate.takeIf { it > 0 }?.let { formatDate(it) },
            episode.durationMs.takeIf { it > 0 }?.let { formatCompact(it) }
        ).joinToString(" · ")
    }

    Box(
        Modifier
            .fillMaxSize()
            // Opened by holding select: ignore that press's repeats and release.
            .ignoreHeldSelect()
            .tvKeepsIn()
            .background(tvScrim()),
        contentAlignment = Alignment.Center
    ) {
        Row(
            Modifier
                .width(900.dp)
                .tvPanel(34.dp, container = tvPanelColor(colors).copy(alpha = 0.98f))
                .padding(32.dp)
        ) {
            Artwork(url = episode.art(feed), sizeDp = 200.dp, corner = 22.dp)
            Spacer(Modifier.width(32.dp))
            Column(Modifier.weight(1f)) {
                Text(episode.title, style = MaterialTheme.typography.headlineSmall, color = Color.White, maxLines = 2, overflow = TextOverflow.Ellipsis)
                if (detail.isNotBlank()) {
                    Spacer(Modifier.height(4.dp))
                    Text(detail, style = MaterialTheme.typography.labelLarge, color = accent, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                if (notes.isNotBlank() && extras < 2) {
                    Spacer(Modifier.height(12.dp))
                    Text(notes, style = MaterialTheme.typography.bodyMedium, color = Color.White.copy(alpha = 0.75f), maxLines = if (extras == 0) 4 else 2, overflow = TextOverflow.Ellipsis)
                }
                Spacer(Modifier.height(22.dp))
                // Two to a line, as the phone's menus are.
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    TvMenuPiece(Icons.Filled.PlayArrow, tr("Play now"), Modifier.fillMaxWidth().focusRequester(first)) { onPlay(); onDismiss() }
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        TvMenuPiece(com.glasscast.app.ui.PlayNextIcon, tr("Play next"), Modifier.weight(1f)) { onPlayNext(); onDismiss() }
                        TvMenuPiece(com.glasscast.app.ui.PlayLaterIcon, tr("Play later"), Modifier.weight(1f)) { onAddToQueue(); onDismiss() }
                    }
                    TvMenuPiece(
                        if (played) Icons.Filled.RemoveDone else Icons.Filled.CheckCircle,
                        if (played) tr("Mark as unplayed") else tr("Mark as played"),
                        Modifier.fillMaxWidth()
                    ) { onTogglePlayed(); onDismiss() }
                    if (markOlder) TvMenuPiece(Icons.Filled.DoneAll, tr("Mark this and earlier as played"), Modifier.fillMaxWidth()) { onMarkOlder(); onDismiss() }
                    if (heardBefore) TvMenuPiece(Icons.Filled.Close, tr("Not heard before"), Modifier.fillMaxWidth()) { onNotHeardBefore(); onDismiss() }
                }
            }
        }
    }
}

/** A choice in a menu: a piece of its own, filled while the remote is on it. */
@Composable
private fun TvMenuPiece(icon: ImageVector, label: String, modifier: Modifier = Modifier, onClick: () -> Unit) {
    TvGlass(
        accent = LocalTvColors.current?.chromeButton ?: Color.White,
        modifier = modifier.height(54.dp),
        recipe = com.glasscast.app.ui.seaglass.GlassRecipe.Quiet,
        seed = glassSeed(label),
        grow = 1.03f,
        onClick = onClick
    ) { ink ->
        Row(Modifier.fillMaxWidth().padding(horizontal = 20.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(icon, contentDescription = null, tint = ink, modifier = Modifier.size(24.dp))
            Spacer(Modifier.width(14.dp))
            Text(label, style = MaterialTheme.typography.titleSmall, color = ink, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

// -------------------------------------------------------------- show menu

/**
 * What holding select on a Discover card opens: the show, and the two things
 * you'd want from here without opening it — Follow, or Not interested.
 *
 * In the show's own hue rather than the now-playing one, since it's about
 * this show. It opens while select is still held, so it ignores that press
 * (see [ignoreHeldSelect]); Back closes it.
 */
@Composable
fun TvShowMenu(
    result: DirectoryResult,
    onDismiss: () -> Unit,
    onFollow: () -> Unit,
    onNotInterested: () -> Unit
) {
    val first = remember { FocusRequester() }
    LaunchedEffect(Unit) { first.requestWhenReady() }
    BackHandler { onDismiss() }
    val showColors = rememberTvColors(result.artworkUrl)
    val container by animateColorAsState(tvPanelColor(showColors), tween(300), label = "showMenuSurface")
    val accent by animateColorAsState(showColors.chromeButton, tween(300), label = "showMenuAccent")

    TvCoverTones(showColors) {
    Box(
        Modifier
            .fillMaxSize()
            .ignoreHeldSelect()
            .tvKeepsIn()
            .background(tvScrim()),
        contentAlignment = Alignment.Center
    ) {
        Row(
            Modifier
                .width(780.dp)
                .tvPanel(34.dp, container = container.copy(alpha = 0.98f))
                .padding(32.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Artwork(url = result.artworkUrl, sizeDp = 200.dp, corner = 22.dp)
            Spacer(Modifier.width(32.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    result.title,
                    style = MaterialTheme.typography.headlineSmall,
                    color = Color.White,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                if (result.author.isNotBlank()) {
                    Spacer(Modifier.height(4.dp))
                    Text(
                        result.author,
                        style = MaterialTheme.typography.labelLarge,
                        color = accent,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                if (result.episodeCount > 0) {
                    Spacer(Modifier.height(6.dp))
                    Text(
                        tr("{0} EPISODES", result.episodeCount),
                        style = MaterialTheme.typography.labelMedium,
                        color = Color.White.copy(alpha = 0.6f)
                    )
                }
                Spacer(Modifier.height(22.dp))
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    TvMenuPiece(Icons.Filled.Add, tr("Follow"), Modifier.fillMaxWidth().focusRequester(first)) { onFollow() }
                    TvMenuPiece(Icons.Outlined.Block, tr("Not interested"), Modifier.fillMaxWidth()) { onNotInterested() }
                }
            }
        }
    }
    }
}

// ---------------------------------------------------------------- confirm

/** The TV's confirmation, worded as the phone's. Focus starts on Cancel. */
@Composable
fun TvConfirmDialog(
    title: String,
    message: String,
    confirmLabel: String,
    colors: ArtworkColors,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit
) {
    val cancel = remember { FocusRequester() }
    LaunchedEffect(Unit) { cancel.requestWhenReady() }
    BackHandler { onDismiss() }
    val accent = colors.chromeButton
    Box(
        Modifier
            .fillMaxSize()
            // Opened by holding select: ignore that press's repeats and
            // release, or letting go would choose the first option.
            .ignoreHeldSelect()
            .tvKeepsIn()
            .background(tvScrim()),
        contentAlignment = Alignment.Center
    ) {
        Column(
            Modifier
                .width(620.dp)
                .tvPanel(30.dp, container = tvPanelColor(colors).copy(alpha = 0.98f))
                .padding(32.dp)
        ) {
            Text(title, style = MaterialTheme.typography.headlineSmall, color = Color.White)
            Spacer(Modifier.height(10.dp))
            Text(message, style = MaterialTheme.typography.bodyLarge, color = Color.White.copy(alpha = 0.75f))
            Spacer(Modifier.height(26.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                TvDialogButton(tr("Cancel"), accent, filled = false, modifier = Modifier.focusRequester(cancel), onClick = onDismiss)
                TvDialogButton(confirmLabel, Color(0xFFFF6B6B), filled = true) { onConfirm(); onDismiss() }
            }
        }
    }
}

@Composable
internal fun TvDialogButton(label: String, accent: Color, filled: Boolean, modifier: Modifier = Modifier, onClick: () -> Unit) {
    TvGlass(
        accent = accent,
        modifier = modifier.height(54.dp),
        filled = filled,
        seed = glassSeed(label),
        onClick = onClick
    ) { ink ->
        Text(label, style = MaterialTheme.typography.titleMedium, color = ink, modifier = Modifier.padding(horizontal = 28.dp))
    }
}

// ------------------------------------------------------------- text field

/**
 * A text field for the remote. Moving through it does nothing; select opens
 * the keyboard.
 *
 * The field used to be the focus stop itself, and a text field that gains
 * focus raises the keyboard — so scrolling down the gPodder settings popped
 * the keyboard at every field on the way past. Now the stop is the box around
 * it, and the text field can't take focus until the box is selected; then it
 * takes focus and the keyboard opens. Done on the keyboard, or moving off
 * the field, hands focus back and puts it out of reach again.
 */
@Composable
fun TvTextField(
    value: String,
    onValueChange: (String) -> Unit,
    label: String,
    accent: Color,
    modifier: Modifier = Modifier,
    secret: Boolean = false,
    keyboard: KeyboardType = KeyboardType.Text
) {
    var editing by remember { mutableStateOf(false) }
    val focusManager = androidx.compose.ui.platform.LocalFocusManager.current
    val box = remember { FocusRequester() }
    val field = remember { FocusRequester() }
    val boxInteraction = remember { MutableInteractionSource() }
    val boxFocused by boxInteraction.collectIsFocusedAsState()
    var fieldFocused by remember { mutableStateOf(false) }
    val lit = boxFocused || fieldFocused
    val shape = RoundedCornerShape(20.dp)
    val ground by animateColorAsState(if (lit) tvLift(accent).fill else Color.White.copy(alpha = 0.09f), tween(160), label = "field")
    LaunchedEffect(editing) { if (editing) field.requestWhenReady() }

    Column(modifier) {
        Text(label, style = MaterialTheme.typography.labelLarge, color = Color.White.copy(alpha = 0.65f))
        Spacer(Modifier.height(6.dp))
        Box(
            Modifier
                .fillMaxWidth()
                .focusRequester(box)
                .clip(shape)
                .background(ground)
                .tvPress(boxInteraction) { editing = true }
                .padding(horizontal = 18.dp, vertical = 14.dp)
        ) {
            BasicTextField(
                value = value,
                onValueChange = onValueChange,
                singleLine = true,
                textStyle = MaterialTheme.typography.titleMedium.copy(color = Color.White),
                cursorBrush = SolidColor(accent),
                visualTransformation = if (secret) PasswordVisualTransformation() else VisualTransformation.None,
                keyboardOptions = KeyboardOptions(keyboardType = keyboard, imeAction = ImeAction.Done),
                keyboardActions = KeyboardActions(onDone = {
                    // Focus back to the box first: switching the field off
                    // while it still held focus would leave focus nowhere.
                    box.requestSafely()
                    editing = false
                }),
                modifier = Modifier
                    .fillMaxWidth()
                    // A remote with no keyboard of its own has only the arrows
                    // to leave by, and the field kept those for its cursor.
                    .onPreviewKeyEvent { e ->
                        val way = when (e.key) {
                            Key.DirectionDown -> FocusDirection.Down
                            Key.DirectionUp -> FocusDirection.Up
                            else -> return@onPreviewKeyEvent false
                        }
                        if (e.type == KeyEventType.KeyDown) {
                            box.requestSafely()
                            editing = false
                            focusManager.moveFocus(way)
                        }
                        true
                    }
                    .focusRequester(field)
                    .focusProperties { canFocus = editing }
                    .onFocusChanged { state ->
                        if (fieldFocused && !state.isFocused) editing = false
                        fieldFocused = state.isFocused
                    }
            )
        }
    }
}
