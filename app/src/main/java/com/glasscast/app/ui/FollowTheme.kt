package com.glasscast.app.ui

import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.Measurable
import androidx.compose.ui.layout.MeasureResult
import androidx.compose.ui.layout.MeasureScope
import androidx.compose.ui.node.LayoutModifierNode
import androidx.compose.ui.node.ModifierNodeElement
import androidx.compose.ui.unit.Constraints
import com.glasscast.app.ui.liquid.LocalLiquid
import com.glasscast.app.ui.seaglass.LocalSea

/**
 * For every lazy list on a page. Without it, the app going dark while a list
 * is up can leave its rows in the light colors until it's scrolled.
 *
 * A lazy list composes its rows while it's measured. When the theme changes it
 * asks to be measured again for that, but inside a shared layout (which every
 * page is in, for the covers that fly between them) Compose 1.7 only asks for
 * the second of its two passes, and that one reuses the rows as they are.
 * Something else usually changed size too and saved it. Search has nothing
 * that does, and showed it: dark words on a dark page.
 *
 * A modifier that changes with the theme asks for both passes. (Compose 1.8
 * has it fixed, and this can go then.)
 */
@Composable
internal fun Modifier.followTheme(): Modifier {
    val scheme = MaterialTheme.colorScheme
    val look = if (LocalLiquid.current != null) 2 else if (LocalSea.current != null) 1 else 0
    return this then FollowElement(scheme.background, scheme.onBackground, scheme.primary, look)
}

private data class FollowElement(val ground: Color, val ink: Color, val accent: Color, val look: Int) : ModifierNodeElement<FollowNode>() {
    override fun create() = FollowNode()

    // Nothing to set: that it changed is the message, and a layout node is measured again when it does.
    override fun update(node: FollowNode) = Unit
}

private class FollowNode : Modifier.Node(), LayoutModifierNode {
    override fun MeasureScope.measure(measurable: Measurable, constraints: Constraints): MeasureResult {
        val it = measurable.measure(constraints)
        return layout(it.width, it.height) { it.place(0, 0) }
    }
}
