package com.glasscast.app.ui

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Forward30
import androidx.compose.material.icons.filled.Replay30
import androidx.compose.ui.graphics.vector.ImageVector

/*
 * The back and forward icons for the skip setting (Settings.skipSeconds),
 * from the app's own set (MaterialGlyphs), which has every length. The
 * widget can't draw those, and has drawables of its own.
 */

fun skipBackIcon(seconds: Int): ImageVector = MaterialGlyphs.skipBack(seconds) ?: Icons.Filled.Replay30

fun skipForwardIcon(seconds: Int): ImageVector = MaterialGlyphs.skipForward(seconds) ?: Icons.Filled.Forward30

/*
 * Material Glass's skip in two halves (MaterialGlyphs draws both): the arrow,
 * which goes round when it's pressed, and the number, which stays the right
 * way up inside it.
 */
internal fun skipArrow(forward: Boolean): ImageVector =
    MaterialGlyphs.part(if (forward) "Forward30" else "Back30", 0) ?: if (forward) Icons.Filled.Forward30 else Icons.Filled.Replay30

internal fun skipNumber(seconds: Int): ImageVector? = MaterialGlyphs.part("Forward$seconds", 1)

/** How far down the symbol the arrow's own middle is. */
internal const val SkipArrowMiddle = 0.544f
