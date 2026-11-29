package com.glasscast.app.ui

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import android.os.Build
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.SystemUpdate
import androidx.compose.material.icons.automirrored.outlined.Notes
import androidx.compose.material.icons.automirrored.outlined.OpenInNew
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.glasscast.app.update.AppRelease
import com.glasscast.app.update.AppUpdater
import com.glasscast.app.update.UpdateState

/**
 * "GlassCast 1.2 is out" — dropped in from the top, where the toast lives.
 * [anchor]: the update's tray grows out of it (2.4).
 * Dismissing it retires that version: it won't come back on its own, though
 * Settings › Check for updates always shows what's there.
 */
@Composable
fun UpdateBanner(
    release: AppRelease?,
    visible: Boolean,
    onOpen: () -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
    anchor: MenuAnchor? = null
) {
    AnimatedVisibility(
        visible = visible && release != null,
        enter = slideInVertically(spring(dampingRatio = 0.7f, stiffness = 400f)) { -it } + fadeIn(tween(160)),
        exit = slideOutVertically(tween(200)) { -it / 2 } + fadeOut(tween(160)),
        modifier = modifier
    ) {
        val shape = RoundedCornerShape(24.dp)
        Row(
            Modifier
                .padding(horizontal = 16.dp)
                .then(if (anchor != null) Modifier.menuAnchor(anchor, 24.dp) else Modifier)
                .shadow(14.dp, shape, clip = false)
                .clip(shape)
                .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                .clickable(onClick = onOpen)
                .padding(start = 14.dp, end = 6.dp, top = 8.dp, bottom = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                Modifier
                    .size(34.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.16f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    Icons.Filled.SystemUpdate,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(18.dp)
                )
            }
            Spacer(Modifier.width(12.dp))
            Column {
                Text(
                    text = tr("GlassCast {0} is out", release?.version.orEmpty()),
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = tr("See what's new"),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.primary
                )
            }
            Spacer(Modifier.width(8.dp))
            Box(
                Modifier
                    .size(36.dp)
                    .clip(CircleShape)
                    .clickable(onClick = onDismiss),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    Icons.Filled.Close,
                    contentDescription = tr("Not now"),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(18.dp)
                )
            }
        }
    }
}

/**
 * The update itself (2.4: a tray like the menus, growing out of what opened
 * it): what's new, how big, and one button that walks the whole way —
 * download (with progress), verify, then Android's installer. The notes
 * scroll in the tray's body, with the status and the buttons held under
 * them; they were a small box of their own inside a sheet that also took the
 * drag, and hard to scroll. Up to date, View changelog shows this version's.
 */
@Composable
fun UpdateTray(updater: AppUpdater, expanded: Boolean, anchor: MenuAnchor?, onDismiss: () -> Unit) {
    val state by updater.state.collectAsStateWithLifecycle()
    val context = LocalContext.current

    // Coming back from "Allow from this source": carry on with the install
    // rather than making the user find the button again.
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    DisposableEffect(lifecycle, state, expanded) {
        val observer = LifecycleEventObserver { _, event ->
            val waiting = state
            if (expanded && event == Lifecycle.Event.ON_RESUME && waiting is UpdateState.NeedsPermission &&
                (Build.VERSION.SDK_INT < Build.VERSION_CODES.O || context.packageManager.canRequestPackageInstalls())
            ) {
                updater.install(waiting.release, waiting.file)
            }
        }
        lifecycle.addObserver(observer)
        onDispose { lifecycle.removeObserver(observer) }
    }

    // Up to date: this version's notes, once asked for.
    var changelog by remember { mutableStateOf(false) }
    LaunchedEffect(expanded) { if (expanded) changelog = false }

    val release = when (val s = state) {
        is UpdateState.Available -> s.release
        is UpdateState.Downloading -> s.release
        is UpdateState.ReadyToInstall -> s.release
        is UpdateState.NeedsPermission -> s.release
        is UpdateState.Failed -> s.release
        is UpdateState.UpToDate -> s.release
        else -> null
    }
    val upToDate = state is UpdateState.UpToDate
    val notesShown = release != null && (!upToDate || changelog)

    val action: MenuItem? = when (val s = state) {
        is UpdateState.Available -> MenuItem(tr("Update"), Icons.Filled.SystemUpdate, keepOpen = true) { updater.download(s.release) }
        is UpdateState.ReadyToInstall -> MenuItem(tr("Install"), Icons.Filled.SystemUpdate, keepOpen = true) { updater.install(s.release, s.file) }
        is UpdateState.NeedsPermission -> MenuItem(tr("Allow"), keepOpen = true) { updater.openInstallPermission() }
        is UpdateState.Failed -> MenuItem(tr("Try again"), keepOpen = true) {
            val r = s.release
            if (r != null) updater.download(r) else updater.check(manual = true)
        }
        is UpdateState.UpToDate -> when {
            s.release == null -> null
            changelog -> null
            else -> MenuItem(tr("View changelog"), Icons.AutoMirrored.Outlined.Notes, keepOpen = true) { changelog = true }
        }
        UpdateState.Idle -> MenuItem(tr("Check for updates"), keepOpen = true) { updater.check(manual = true) }
        else -> null
    }
    val github = if (release != null && release.pageUrl.isNotBlank()) {
        listOf(MenuItem(tr("View on GitHub"), Icons.AutoMirrored.Outlined.OpenInNew) { updater.openReleasePage(release) })
    } else {
        emptyList()
    }

    GlassPanel(
        expanded = expanded,
        onDismiss = onDismiss,
        anchor = anchor,
        header = MenuHeader(
            title = if (release != null && !upToDate) "GlassCast ${release.version}" else "GlassCast ${updater.currentVersion}",
            subtitle = buildString {
                if (!upToDate) append(tr("You have {0}", updater.currentVersion))
                if (!upToDate && release != null && release.sizeBytes > 0) append(" · ${formatSize(release.sizeBytes)} download")
            }
        ),
        foot = { c ->
            when (val s = state) {
                is UpdateState.Checking -> StatusLine(tr("Checking GitHub…"), c)
                is UpdateState.UpToDate -> StatusLine(tr("You're on the latest version."), c)
                is UpdateState.Downloading -> {
                    LinearProgressIndicator(
                        progress = { s.progress },
                        color = c.accent,
                        trackColor = c.tile,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(6.dp)
                            .clip(CircleShape)
                    )
                    Spacer(Modifier.height(10.dp))
                    StatusLine(tr("Downloading… {0}%", (s.progress * 100).toInt()), c)
                }
                is UpdateState.ReadyToInstall -> StatusLine(tr("Downloaded and verified. Confirm in Android's installer."), c)
                is UpdateState.NeedsPermission -> StatusLine(
                    "Android needs your OK for GlassCast to install its own updates. " +
                        tr("It asks once — switch it on, then come back."),
                    c
                )
                is UpdateState.Failed -> StatusLine(s.message, c, error = true)
                else -> Unit
            }
        },
        wide = action,
        tiles = github
    ) { c ->
        if (notesShown && release != null) {
            val blocks = remember(release.notes) { noteBlocks(release.notes) }
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                blocks.forEach { block ->
                    when (block) {
                        is NoteBlock.Words -> Text(
                            text = block.text,
                            style = MaterialTheme.typography.bodyMedium,
                            color = c.ink
                        )
                        is NoteBlock.Picture -> NotePicture(block, c)
                    }
                }
            }
        }
    }
}

@Composable
private fun StatusLine(text: String, c: TrayColors, error: Boolean = false) {
    Text(
        text = text,
        style = MaterialTheme.typography.bodyMedium,
        color = if (error) MaterialTheme.colorScheme.error else c.muted
    )
}

private fun formatSize(bytes: Long): String =
    if (bytes >= 1_000_000) String.format("%.1f MB", bytes / 1_000_000.0) else "${bytes / 1000} KB"

/**
 * An image attached to the release, at its own shape, rounded like the box.
 * Loaded through the artwork pipeline (so it's cached and downsampled to the
 * sheet's width); a placeholder holds its place meanwhile, and one that won't
 * load leaves nothing behind.
 */
@Composable
private fun NotePicture(picture: NoteBlock.Picture, c: TrayColors) {
    val store = LocalImageStore.current
    val widthPx = with(LocalDensity.current) { LocalConfiguration.current.screenWidthDp.dp.roundToPx() }
        .coerceIn(320, 1080)
    var bitmap by remember(picture.url) { mutableStateOf(store.peek(picture.url, widthPx)) }
    var failed by remember(picture.url) { mutableStateOf(false) }
    LaunchedEffect(picture.url) {
        if (bitmap == null) {
            bitmap = store.load(picture.url, widthPx)
            failed = bitmap == null
        }
    }
    val image = bitmap
    when {
        image != null -> Image(
            bitmap = image.asImageBitmap(),
            contentDescription = picture.alt.ifBlank { null },
            contentScale = ContentScale.FillWidth,
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio((image.width.toFloat() / image.height).coerceIn(0.3f, 4f))
                .clip(RoundedCornerShape(12.dp))
        )
        !failed -> Box(
            Modifier
                .fillMaxWidth()
                .height(160.dp)
                .clip(RoundedCornerShape(12.dp))
                .background(c.tile)
        )
    }
}

/** The release notes, as text and the images between it. */
internal sealed interface NoteBlock {
    data class Words(val text: String) : NoteBlock
    data class Picture(val url: String, val alt: String) : NoteBlock
}

/*
 * How GitHub puts an image in a release: dragging one into the editor writes
 * an HTML tag (<img width=… alt=… src="https://github.com/user-attachments/
 * assets/…">), older ones Markdown (![alt](https://…)), sometimes wrapped in
 * a link. These used to show up in the notes as code. Only https addresses
 * are loaded.
 */
private val LinkedImage = Regex("""\[\s*!\[([^\]]*)]\(\s*<?(https://[^)\s>]+)>?[^)]*\)\s*]\([^)]*\)""")
private val MarkdownImage = Regex("""!\[([^\]]*)]\(\s*<?(https://[^)\s>]+)>?[^)]*\)""")
private val HtmlImage = Regex("""<img\b[^>]*?\bsrc\s*=\s*["'](https://[^"']+)["'][^>]*>""", RegexOption.IGNORE_CASE)
private val HtmlAlt = Regex("""\balt\s*=\s*["']([^"']*)["']""", RegexOption.IGNORE_CASE)

internal fun noteBlocks(markdown: String): List<NoteBlock> {
    data class Found(val range: IntRange, val url: String, val alt: String)
    val found = (
        LinkedImage.findAll(markdown).map { Found(it.range, it.groupValues[2], it.groupValues[1]) } +
            MarkdownImage.findAll(markdown).map { Found(it.range, it.groupValues[2], it.groupValues[1]) } +
            HtmlImage.findAll(markdown).map {
                Found(it.range, it.groupValues[1], HtmlAlt.find(it.value)?.groupValues?.get(1).orEmpty())
            }
        ).sortedWith(compareBy<Found> { it.range.first }.thenByDescending { it.range.last })
    val out = mutableListOf<NoteBlock>()
    var at = 0
    for (f in found) {
        if (f.range.first < at) continue // inside one already taken (a linked image's inner image)
        plainNotes(markdown.substring(at, f.range.first)).takeIf { it.isNotBlank() }?.let { out += NoteBlock.Words(it) }
        out += NoteBlock.Picture(f.url, f.alt)
        at = f.range.last + 1
    }
    plainNotes(markdown.substring(at)).takeIf { it.isNotBlank() }?.let { out += NoteBlock.Words(it) }
    return out
}

/** Release notes are Markdown, with some HTML; this is enough to read them as text. */
internal fun plainNotes(markdown: String): String =
    markdown.lines().joinToString("\n") { line ->
        line.trim()
            .removePrefix("### ").removePrefix("## ").removePrefix("# ")
            .replace(Regex("^[-*] "), "• ")
            .replace("**", "")
            .replace("`", "")
            // [text](address) reads as its text; leftover tags (<p>, <br>) go.
            .replace(Regex("""\[([^\]]+)]\([^)]*\)"""), "$1")
            .replace(Regex("""</?[a-zA-Z][^>]*>"""), "")
            .replace("&nbsp;", " ").replace("&amp;", "&").replace("&lt;", "<")
            .replace("&gt;", ">").replace("&quot;", "\"").replace("&#39;", "'")
    }.replace(Regex("""\n{3,}"""), "\n\n").trim()
