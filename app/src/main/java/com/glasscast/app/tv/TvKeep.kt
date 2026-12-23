package com.glasscast.app.tv

import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.runtime.Composable
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusEventModifierNode
import androidx.compose.ui.focus.FocusRequesterModifierNode
import androidx.compose.ui.focus.FocusState
import androidx.compose.ui.focus.requestFocus
import androidx.compose.ui.node.CompositionLocalConsumerModifierNode
import androidx.compose.ui.node.ModifierNodeElement
import androidx.compose.ui.node.currentValueOf
import com.glasscast.app.data.DirectoryResult
import com.glasscast.app.data.PodcastGenres
import com.glasscast.app.ui.Shelf

/*
 * Where the remote is, and where it goes: which control it was on when a menu
 * or the player opened over a page, how a page was left when another took its
 * place, and what the arrows may leave. Without the first, closing a menu
 * dropped the remote on the rail; without the second, Back from the thirtieth
 * show went to the first; without the third, an arrow at a menu's edge went to
 * something on the page behind it.
 */

// ------------------------------------------------------- the control it was on

/** Which of a page's controls the remote was last on. */
internal class TvFocusKeeper {
    internal var last: KeepsFocusNode? = null

    /** Puts the remote back there. False if it's gone, and the page has to say where instead. */
    fun back(): Boolean {
        val node = last ?: return false
        if (!node.isAttached) return false
        return runCatching { node.requestFocus() }.getOrDefault(false)
    }
}

/** The page's keeper, or the player's. Null in the rail and the menus: nothing goes back to those. */
internal val LocalTvFocusKeeper = staticCompositionLocalOf<TvFocusKeeper?> { null }

/** Tells the page's [TvFocusKeeper] when the remote lands on this. Goes before the control's own focusable. */
internal fun Modifier.tvKeepsFocus(): Modifier = this then KeepsFocusElement

private object KeepsFocusElement : ModifierNodeElement<KeepsFocusNode>() {
    override fun create() = KeepsFocusNode()
    override fun update(node: KeepsFocusNode) = Unit
    override fun hashCode() = 7
    override fun equals(other: Any?) = other === this
}

internal class KeepsFocusNode : Modifier.Node(), FocusEventModifierNode, FocusRequesterModifierNode, CompositionLocalConsumerModifierNode {
    override fun onFocusEvent(focusState: FocusState) {
        if (focusState.isFocused) currentValueOf(LocalTvFocusKeeper)?.last = this
    }
}

// ------------------------------------------------------------- where it may go

/** Keeps the arrows in what's on top. Closing it, or asking for focus outright, still leaves. */
@OptIn(ExperimentalComposeUiApi::class)
internal fun Modifier.tvKeepsIn(): Modifier = this
    .focusProperties { exit = { way -> if (way.isArrow()) FocusRequester.Cancel else FocusRequester.Default } }
    .focusGroup()

internal fun FocusDirection.isArrow(): Boolean =
    this == FocusDirection.Left || this == FocusDirection.Right || this == FocusDirection.Up || this == FocusDirection.Down

/** The rail's stop for the page that's up, for [tvLeftIsRail]. */
internal val LocalTvRail = staticCompositionLocalOf<FocusRequester?> { null }

/**
 * Left from here is the rail, whatever else there is that way. For what stands
 * at the page's left edge: a list looks in itself first, and something a
 * little further out above or below (a show's notes, over its episodes) took it.
 */
@Composable
internal fun Modifier.tvLeftIsRail(): Modifier {
    val rail = LocalTvRail.current ?: return this
    return this.focusProperties { left = rail }
}

/**
 * For a page with nothing on it yet, or nothing at all: it holds the remote,
 * and Left is the only arrow that leaves it. Any arrow pressed while a show
 * was loading went to the rail, being the one other thing there was, and the
 * show came up with the remote off to the side of it.
 */
@OptIn(ExperimentalComposeUiApi::class)
@Composable
internal fun Modifier.tvHoldsRemote(): Modifier {
    val rail = LocalTvRail.current
    return this.focusProperties {
        up = FocusRequester.Cancel
        down = FocusRequester.Cancel
        right = FocusRequester.Cancel
        if (rail != null) left = rail
    }
}

// ------------------------------------------------------------ how it was left

/**
 * How each page was left: how far it was scrolled, what was opened from it, and
 * what Discover and Search had found (they used to go and find it again on
 * every Back). Picking a page in the rail starts it over ([startOver]).
 */
internal class TvKept {
    private val lists = HashMap<String, LazyListState>()
    private val grids = HashMap<String, LazyGridState>()
    private val opened = HashMap<String, String>()

    fun list(page: String): LazyListState = lists.getOrPut(page) { LazyListState() }
    fun grid(page: String): LazyGridState = grids.getOrPut(page) { LazyGridState() }

    /** What was last opened from [page], where the remote goes when it comes back; null for the page's first. */
    fun opened(page: String): String? = opened[page]
    fun open(page: String, item: String) { opened[page] = item }

    /** Discover's shelves, and what they were made for: the library, and the country. */
    var shelves: Pair<String, List<Shelf>>? = null

    val search = TvSearchKept()

    fun startOver(page: String) {
        lists.keys.removeAll { it.startsWith(page) }
        grids.keys.removeAll { it.startsWith(page) }
        opened.keys.removeAll { it.startsWith(page) }
        if (page == SEARCH) search.clear()
    }

    companion object {
        /** A folder's page is [LIBRARY] and its name: it starts over with the library. */
        const val LIBRARY = "library"
        const val LATEST = "latest"
        const val DISCOVER = "discover"
        const val SEARCH = "search"
        const val SETTINGS = "settings"
    }
}

/** What Search was showing. */
internal class TvSearchKept {
    var query by mutableStateOf("")
    var results by mutableStateOf<List<DirectoryResult>>(emptyList())
    var genre by mutableStateOf(PodcastGenres.first())
    var charts by mutableStateOf<List<DirectoryResult>>(emptyList())
    /** What [results] and [charts] are of, so they aren't fetched twice. */
    var resultsFor = ""
    var chartsFor = ""

    fun clear() {
        query = ""
        results = emptyList()
        resultsFor = ""
        genre = PodcastGenres.first()
    }
}

/** Every page's, for the whole shell. */
internal val LocalTvKept = staticCompositionLocalOf { TvKept() }
