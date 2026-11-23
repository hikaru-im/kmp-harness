package im.hikaru.harness.client.app

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.width
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertHeightIsEqualTo
import androidx.compose.ui.test.assertWidthIsEqualTo
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.v2.runSkikoComposeUiTest
import androidx.compose.runtime.*
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import im.hikaru.harness.client.conversation.ConversationState
import im.hikaru.harness.ui.foundation.HarnessTheme
import im.hikaru.harness.ui.foundation.HarnessThemeMode
import kotlin.test.Test
import kotlin.test.assertEquals

@OptIn(ExperimentalTestApi::class)
class ComposerPermissionPopupGeometryTest {
    @Test
    fun permissionPopupUsesMeasuredWidthHeaderAndRows() = runSkikoComposeUiTest(size = Size(800f, 600f)) {
        setContent {
            CompositionLocalProvider(LocalDensity provides Density(1f)) {
                HarnessTheme(themeMode = HarnessThemeMode.Light) {
                    Box(Modifier.width(600.dp)) {
                    LiveConversationComposer(
                        state = ConversationState(), onDraftChange = {}, onSubmit = {}, onCancel = {},
                        models = emptyList(), selectedModel = null, onModelSelect = {},
                        submitUnavailableReason = null, permission = ComposerPermission.Ask,
                        onPermissionSelect = {},
                    )
                    }
                }
            }
        }

        onNodeWithTag("live-composer-permissions").performClick()
        val popup = onNodeWithTag("live-composer-permission-popup").assertWidthIsEqualTo(298.dp)
        val popupHeight = popup.fetchSemanticsNode().boundsInRoot.height
        // Row boundaries are rounded cumulatively at DPR 1; total geometry stays within 1 CSS px.
        assertEquals(204.25f, popupHeight, 1f, "permission popup height")
        onNodeWithTag("live-composer-permission-header").assertWidthIsEqualTo(290.dp).assertHeightIsEqualTo(26.dp)
        ComposerPermission.entries.forEach { permission ->
            onNodeWithTag("live-composer-permission-${permission.name}")
                .assertWidthIsEqualTo(290.dp).assertHeightIsEqualTo(42.5.dp)
        }
    }
}
