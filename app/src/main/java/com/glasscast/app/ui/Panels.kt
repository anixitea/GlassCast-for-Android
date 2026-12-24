package com.glasscast.app.ui

import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.layout.size

/*
 * The one way the app asks for something to be filled in, picked or said yes
 * to: a panel that grows out of what was tapped, the same tray as the ⋯ menus
 * and Add by RSS. The key for transcripts, gPodder, OPML, a color, the app
 * icon, a folder's name, "are you sure" and the rest were bottom sheets with
 * a page title and boxed text fields, next to menus that were nothing like it.
 */

/** Where the last finger landed in the app's own window: what a panel with no button of its own grows out of. */
internal val TouchedAnchor = MenuAnchor()

/** Keeps [TouchedAnchor], from the app's root. It only watches. */
internal fun Modifier.noteTouches(): Modifier = pointerInput(Unit) {
    awaitPointerEventScope {
        while (true) {
            val e = awaitPointerEvent(PointerEventPass.Initial)
            e.changes.firstOrNull { it.pressed && !it.previousPressed }?.let { TouchedAnchor.spot = it.position }
        }
    }
}

/**
 * A panel for as long as it's composed: [content] under a head that says what
 * it is, over the page, dimmed. A tap outside it, back, or `close` folds it
 * away to where it came from, and [onDismiss] is called once it has.
 */
@Composable
internal fun SheetPanel(
    onDismiss: () -> Unit,
    title: String,
    subtitle: String = "",
    artUrl: String = "",
    /** False closes it from outside, as `close` does from within. */
    expanded: Boolean = true,
    /** The player's own light or dark, where that isn't the app's. */
    dark: Boolean? = null,
    /** In the head, in place of a cover (the color being mixed). */
    lead: (@Composable () -> Unit)? = null,
    /** Has something to type in it: at the top of the screen, clear of the keyboard, wherever it was opened from. */
    typing: Boolean = false,
    /** May take most of the screen (a grid of icons). */
    tall: Boolean = false,
    /** What it grows out of. Null for one that comes by itself, from the foot of the screen. */
    anchor: MenuAnchor? = TouchedAnchor,
    content: @Composable ColumnScope.(c: TrayColors, close: () -> Unit) -> Unit
) {
    var open by remember { mutableStateOf(true) }
    TrayPanel(
        expanded = open && expanded,
        onDismiss = { open = false },
        onGone = onDismiss,
        anchor = anchor,
        dark = dark,
        atTop = typing,
        tall = tall
    ) { colors, head ->
        Column {
            if (title.isNotBlank()) {
                head(MenuHeader(title, subtitle, artUrl), lead)
                Spacer(Modifier.height(14.dp))
            }
            val scroll = rememberScrollState()
            Column(
                Modifier
                    .weight(1f, fill = false)
                    .softEnds(scroll)
                    .verticalScroll(scroll)
                    .padding(horizontal = 4.dp)
            ) {
                content(colors) { open = false }
            }
        }
    }
}

/**
 * Fades what scrolls out at the two ends, instead of cutting it off in a
 * line under the title. Only as far as there's something past that end, so
 * a panel that isn't scrolled is drawn as it is.
 */
private fun Modifier.softEnds(scroll: ScrollState, reach: Dp = 18.dp): Modifier = drawWithContent {
    val px = reach.toPx().coerceAtMost(size.height / 3f)
    val above = (scroll.value / px).coerceIn(0f, 1f)
    val below = if (scroll.maxValue == Int.MAX_VALUE) 0f else ((scroll.maxValue - scroll.value) / px).coerceIn(0f, 1f)
    if (above == 0f && below == 0f) {
        drawContent()
        return@drawWithContent
    }
    // A little wider than the list, for what its cards draw past their sides.
    val side = 24.dp.toPx()
    val wide = size.width + side * 2f
    val canvas = drawContext.canvas
    canvas.saveLayer(Rect(-side, 0f, size.width + side, size.height), Paint())
    drawContent()
    if (above > 0f) drawRect(
        Brush.verticalGradient(listOf(Color.Black.copy(alpha = 1f - above), Color.Black), 0f, px),
        topLeft = Offset(-side, 0f), size = Size(wide, px), blendMode = BlendMode.DstIn
    )
    if (below > 0f) drawRect(
        Brush.verticalGradient(listOf(Color.Black, Color.Black.copy(alpha = 1f - below)), size.height - px, size.height),
        topLeft = Offset(-side, size.height - px), size = Size(wide, px), blendMode = BlendMode.DstIn
    )
    canvas.restore()
}

/** What a panel says under its title, before anything to do. */
@Composable
internal fun PanelNote(text: String, c: TrayColors, modifier: Modifier = Modifier) {
    Text(text = text, style = MaterialTheme.typography.bodyMedium, color = c.muted, modifier = modifier.padding(horizontal = 4.dp))
}

/** What went wrong, under the field it went wrong in. */
@Composable
internal fun PanelError(text: String?) {
    if (text == null) return
    Spacer(Modifier.height(8.dp))
    Text(text = text, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error, modifier = Modifier.padding(horizontal = 4.dp))
}

/** A line to type on: one of the panel's own tiles, with what goes in it said inside until there's something there. */
@Composable
internal fun PanelField(
    value: String,
    onChange: (String) -> Unit,
    hint: String,
    c: TrayColors,
    modifier: Modifier = Modifier,
    keyboard: KeyboardOptions = KeyboardOptions.Default,
    actions: KeyboardActions = KeyboardActions.Default,
    secret: Boolean = false,
    focus: FocusRequester? = null
) = BasicTextField(
    value = value,
    onValueChange = onChange,
    singleLine = true,
    textStyle = MaterialTheme.typography.bodyLarge.copy(color = c.ink),
    cursorBrush = SolidColor(c.accent),
    keyboardOptions = keyboard,
    keyboardActions = actions,
    visualTransformation = if (secret) PasswordVisualTransformation() else VisualTransformation.None,
    modifier = modifier
        .fillMaxWidth()
        .then(if (focus != null) Modifier.focusRequester(focus) else Modifier),
    decorationBox = { field -> PanelFieldTile(value.isEmpty(), hint, c, field) }
)

/** [PanelField], for one that opens with its words selected. */
@Composable
internal fun PanelField(
    value: TextFieldValue,
    onChange: (TextFieldValue) -> Unit,
    hint: String,
    c: TrayColors,
    modifier: Modifier = Modifier,
    keyboard: KeyboardOptions = KeyboardOptions.Default,
    actions: KeyboardActions = KeyboardActions.Default,
    focus: FocusRequester? = null
) = BasicTextField(
    value = value,
    onValueChange = onChange,
    singleLine = true,
    textStyle = MaterialTheme.typography.bodyLarge.copy(color = c.ink),
    cursorBrush = SolidColor(c.accent),
    keyboardOptions = keyboard,
    keyboardActions = actions,
    modifier = modifier
        .fillMaxWidth()
        .then(if (focus != null) Modifier.focusRequester(focus) else Modifier),
    decorationBox = { field -> PanelFieldTile(value.text.isEmpty(), hint, c, field) }
)

@Composable
private fun PanelFieldTile(empty: Boolean, hint: String, c: TrayColors, field: @Composable () -> Unit) {
    Box(
        Modifier
            .fillMaxWidth()
            .buttonGlass(c.tile, RoundedCornerShape(14.dp), ButtonGlass.Clear, corner = 27.dp)
            .padding(horizontal = 18.dp, vertical = 16.dp)
    ) {
        if (empty) Text(hint, style = MaterialTheme.typography.bodyLarge, color = c.muted, maxLines = 1, overflow = TextOverflow.Ellipsis)
        field()
    }
}

/**
 * A panel's button, the whole width of it, or its share of a [PanelButtons]
 * row. [fill] is the accent for the one it's for, and null for the others,
 * which are a tile.
 */
@Composable
internal fun PanelButton(
    label: String,
    c: TrayColors,
    modifier: Modifier = Modifier,
    fill: Color? = null,
    icon: ImageVector? = null,
    busy: Boolean = false,
    enabled: Boolean = true,
    destructive: Boolean = false,
    onClick: () -> Unit
) {
    val glass = com.glasscast.app.ui.liquid.LocalLiquid.current?.tones
    val on = fill != null && enabled
    val body = if (on) fill!! else if (glass != null) c.tile.copy(alpha = (c.tile.alpha * 1.5f).coerceAtMost(1f)) else c.tile
    val ink = when {
        !enabled -> c.muted
        on -> if (glass != null && fill == glass.primary) glass.onPrimary else if (fill!!.luminance() > 0.5f) Color(0xFF111114) else Color.White
        destructive -> MaterialTheme.colorScheme.error
        else -> c.ink
    }
    Row(
        modifier
            .fillMaxWidth()
            .height(54.dp)
            .clip(RoundedCornerShape(percent = 50))
            .background(body)
            .clickable(enabled = enabled && !busy, onClick = onClick)
            .padding(horizontal = 16.dp),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (busy) {
            Spinner(18.dp, ink)
            Spacer(Modifier.width(10.dp))
        } else if (icon != null) {
            Icon(icon, contentDescription = null, tint = ink, modifier = Modifier.size(20.dp))
            Spacer(Modifier.width(8.dp))
        }
        Text(label, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold, color = ink, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

/** Two or three [PanelButton]s side by side, each given [RowScope.weight]. */
@Composable
internal fun PanelButtons(content: @Composable RowScope.() -> Unit) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp), content = content)
}
