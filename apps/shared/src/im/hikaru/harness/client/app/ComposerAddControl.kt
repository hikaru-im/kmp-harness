package im.hikaru.harness.client.app

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.InputMode
import androidx.compose.ui.platform.LocalInputModeManager
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.SemanticsPropertyKey
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp

internal val ComposerAddHovered = SemanticsPropertyKey<Boolean>("ComposerAddHovered")

/** The measured 28px add-context control. No tween: the source computes transition-duration: 0s. */
@Composable
internal fun ComposerAddButton(expanded: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val interactions = remember { MutableInteractionSource() }
    val hovered by interactions.collectIsHoveredAsState()
    val focused by interactions.collectIsFocusedAsState()
    val keyboard = LocalInputModeManager.current.inputMode == InputMode.Keyboard
    val ring = if (ConversationAppearance.dark) androidx.compose.ui.graphics.Color(0xff0285ff)
        else androidx.compose.ui.graphics.Color(0xff0169cc)
    Box(modifier.size(28.dp).drawBehind {
        // The original keyboard focus-visible ring is a 2px spread outside the 28px disc.
        if (focused && keyboard) drawCircle(ring, radius = size.minDimension / 2 + 1.dp.toPx(),
            style = Stroke(2.dp.toPx()))
    }
        .background(if (hovered || expanded) ConversationAppearance.ink.copy(alpha = .055f)
            else androidx.compose.ui.graphics.Color.Transparent, CircleShape)
        .clickable(interactionSource = interactions, indication = null, role = Role.Button, onClick = onClick)
        .semantics { contentDescription = "添加文件等内容"; this[ComposerAddHovered] = hovered }
        .testTag("live-composer-attachment"), contentAlignment = Alignment.Center) {
        Box(Modifier.size(16.dp).testTag("live-composer-add-icon")) {
            ConversationIcon(ConversationGlyph.Plus, ConversationAppearance.ink, 16.dp)
        }
    }
}
