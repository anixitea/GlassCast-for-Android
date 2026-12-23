package com.glasscast.app.ui

import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.BottomSheetDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.unit.dp

/**
 * Every bottom sheet in the app goes through here.
 *
 * The one thing it adds: a sheet is never taller than the screen below the
 * status bar, less some air. A tall ModalBottomSheet otherwise slides all the
 * way to the top, and its drag handle lands under the camera cutout, which
 * looks broken (GlassBook 0.6). With the cap in one place, no sheet can do it.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun GlassSheet(
    onDismiss: () -> Unit,
    containerColor: Color = MaterialTheme.colorScheme.surfaceContainer,
    contentColor: Color = MaterialTheme.colorScheme.onSurface,
    dragHandle: (@Composable () -> Unit)? = { BottomSheetDefaults.DragHandle() },
    /**
     * Shaped like the ⋯ menus' tray (2.3, History): in from the sides, the
     * tray's corners, and its content running under the gesture bar (the
     * sheet blurs it there itself) rather than stopping short of it.
     */
    tray: Boolean = false,
    /**
     * A tray across the whole width (2.5, History): its colors and its
     * content under the gesture bar, but no air at the sides, and in Glass
     * not floating either. Tall as other sheets.
     */
    edgeToEdge: Boolean = false,
    content: @Composable ColumnScope.() -> Unit
) {
    val statusTop = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    // Material Glass: larger corners, a pane of glass over the app, and a
    // slim grabber.
    val liquid = com.glasscast.app.ui.liquid.LocalLiquid.current
    // A tray in Glass floats: in from the foot of the screen as well as the
    // sides, round at the foot as at the top, as the ⋯ trays are.
    val floating = tray && liquid != null && !edgeToEdge
    val navBottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    val footGap = if (floating) navBottom + 10.dp else 0.dp
    // A tray stops well short of the top: it opened tall enough to meet the
    // buttons at the top of the page (Library's), and read as crowding them.
    val tallest = (LocalConfiguration.current.screenHeightDp.dp - statusTop - (if (tray && !edgeToEdge) 136.dp else 96.dp) - footGap).coerceAtLeast(240.dp)
    // Frosted Glass: the sheet is frosted glass over the app. Its window
    // blurs what's behind it (Android 12+, where the phone allows blurring
    // across windows), and the sheet itself is translucent over that blur.
    // Without the blur it stays solid: translucent over a sharp page reads
    // as a mistake, not glass.
    val context = androidx.compose.ui.platform.LocalContext.current
    val frosted = liquid != null && androidx.compose.runtime.remember(context) { crossWindowBlur(context) }
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        modifier = if (tray && !edgeToEdge) Modifier.padding(start = 12.dp, end = 12.dp, bottom = footGap) else Modifier,
        contentWindowInsets = if (tray) ({ androidx.compose.foundation.layout.WindowInsets(0, 0, 0, 0) }) else ({ BottomSheetDefaults.windowInsets }),
        shape = when {
            floating -> RoundedCornerShape(32.dp)
            tray -> RoundedCornerShape(topStart = 32.dp, topEnd = 32.dp)
            liquid != null -> RoundedCornerShape(topStart = 34.dp, topEnd = 34.dp)
            else -> BottomSheetDefaults.ExpandedShape
        },
        containerColor = if (liquid != null && containerColor == MaterialTheme.colorScheme.surfaceContainer) {
            // The liquid finish: clearer glass over a lighter blur.
            val clear = com.glasscast.app.ui.liquid.GlassFinish.liquid
            // A page in a sheet: the page's own surface with some of the glass's color in it.
            androidx.compose.ui.graphics.lerp(liquid.tones.surface, liquid.tones.container, if (liquid.dark) 0.45f else 0.40f)
                .copy(alpha = if (frosted) (if (clear) 0.68f else 0.80f) else 1f)
        } else {
            containerColor
        },
        contentColor = contentColor,
        dragHandle = if (liquid != null) {
            {
                androidx.compose.foundation.layout.Box(
                    Modifier
                        .fillMaxWidth(),
                    contentAlignment = Alignment.Center
                ) {
                    if (dragHandle != null) {
                        androidx.compose.foundation.layout.Box(
                            Modifier
                                .padding(top = 7.dp, bottom = 10.dp)
                                .size(width = 36.dp, height = 5.dp)
                                .clip(RoundedCornerShape(50))
                                .background(liquid.tones.onContainer.copy(alpha = 0.34f))
                        )
                    }
                }
            }
        } else {
            dragHandle
        }
    ) {
        if (frosted) BlurBehindWindow(radius = if (com.glasscast.app.ui.liquid.GlassFinish.liquid) 18.dp else 28.dp)
        // The picture behind the page (ui/scenery) is behind the page, not in here.
        androidx.compose.runtime.CompositionLocalProvider(com.glasscast.app.ui.scenery.LocalScenery provides null) {
            Column(
                Modifier
                    .fillMaxWidth()
                    .heightIn(max = tallest),
                content = content
            )
        }
    }
}

/** Whether this phone blurs across windows right now (Android 12+; battery saver and some phones turn it off). */
private fun crossWindowBlur(context: android.content.Context): Boolean =
    android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.S &&
        runCatching {
            context.getSystemService(android.view.WindowManager::class.java)?.isCrossWindowBlurEnabled == true
        }.getOrDefault(false)

/**
 * Blurs everything behind the window this is composed in: the sheet's own
 * dialog window, found by walking up from the composition's view.
 */
@Composable
private fun BlurBehindWindow(radius: androidx.compose.ui.unit.Dp) {
    val view = androidx.compose.ui.platform.LocalView.current
    val px = with(androidx.compose.ui.platform.LocalDensity.current) { radius.roundToPx() }
    androidx.compose.runtime.DisposableEffect(view, px) {
        if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.S) {
            var v: android.view.ViewParent? = view as? android.view.ViewParent
            var window: android.view.Window? = null
            while (v != null && window == null) {
                window = (v as? androidx.compose.ui.window.DialogWindowProvider)?.window
                v = v.parent
            }
            window?.let { w ->
                runCatching {
                    w.addFlags(android.view.WindowManager.LayoutParams.FLAG_BLUR_BEHIND)
                    val attributes = w.attributes
                    attributes.blurBehindRadius = px
                    w.attributes = attributes
                }
            }
        }
        onDispose { }
    }
}

/**
 * "Are you sure?" as a panel, like the other menus, instead of a
 * stock dialog: the thing itself at the top (its cover, its name, whose it
 * is), so it's clear which one, then the action in red and Cancel.
 */
@Composable
fun ConfirmSheet(
    artUrl: String,
    title: String,
    subtitle: String?,
    meta: String?,
    action: String,
    icon: ImageVector,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
    /** Red for something that removes; the accent for one that adds (restoring a backup). */
    destructive: Boolean = true
) {
    val haptics = rememberHaptics()
    SheetPanel(onDismiss = onDismiss, title = title, subtitle = subtitle.orEmpty(), artUrl = artUrl) { c, close ->
        if (!meta.isNullOrBlank()) {
            Text(text = meta, style = MaterialTheme.typography.labelMedium, color = c.muted, modifier = Modifier.padding(horizontal = 4.dp))
            Spacer(Modifier.height(14.dp))
        }
        PanelButton(action, c, fill = if (destructive) null else c.accent, icon = icon, destructive = destructive) {
            haptics.play(if (destructive) Haptic.ToggleOff else Haptic.ToggleOn)
            onConfirm()
            close()
        }
        Spacer(Modifier.height(8.dp))
        PanelButton(tr("Cancel"), c, onClick = close)
        Spacer(Modifier.height(4.dp))
    }
}
