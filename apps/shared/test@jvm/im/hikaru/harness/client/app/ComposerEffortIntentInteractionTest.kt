package im.hikaru.harness.client.app

import androidx.compose.runtime.*
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.*
import androidx.compose.ui.test.v2.runSkikoComposeUiTest
import im.hikaru.harness.client.connection.ReasoningEffortId
import im.hikaru.harness.client.connection.ReasoningOptions
import im.hikaru.harness.client.conversation.ConversationState
import im.hikaru.harness.ui.foundation.HarnessTheme
import kotlin.test.*

@OptIn(ExperimentalTestApi::class)
class ComposerEffortIntentInteractionTest {
    @Test
    fun emptyLabelDoesNotSetRequestEffortAndRestoredSliderRetainsDefaultSlot() = runSkikoComposeUiTest(size = Size(1000f, 680f)) {
        val supported = ConversationModelChoice("p", "supported", "6.2 Sol · Codex", listOf("low", "medium", "high"))
        val empty = ConversationModelChoice("p", "empty", "6.2 Astra · Codex")
        var intent = ReasoningOptions(effort = ReasoningEffortId("high"))
        setContent {
            var model by remember { mutableStateOf(supported) }
            var requested by remember { mutableStateOf(intent) }
            val effective = resolveComposerReasoning(model, requested)
            SideEffect { intent = effective }
            HarnessTheme {
                LiveConversationComposer(ConversationState(), {}, {}, {},
                    models = listOf(supported, empty), selectedModel = model,
                    onModelSelect = { requested = selectComposerReasoning(model, it, effective); model = it },
                    selectedReasoning = effective, selectedReasoningEffort = effective.effort?.value,
                    onReasoningEffortSelect = { requested = effective.copy(effort = it?.let(::ReasoningEffortId)) },
                    submitUnavailableReason = null, permission = ComposerPermission.Ask, onPermissionSelect = {})
            }
        }
        val entry = onNodeWithTag("live-composer-model")
        val closedWidth = entry.fetchSemanticsNode().boundsInRoot.width
        entry.performMouseInput { moveTo(center) }
        onNodeWithTag("live-composer-model-popup").assertDoesNotExist()
        entry.performClick()
        entry.assertTextEquals("选择推理强度")
        assertEquals(closedWidth, entry.fetchSemanticsNode().boundsInRoot.width)
        entry.performMouseInput { moveTo(center) }
        entry.assertTextEquals("选择推理强度")
        onNodeWithTag("live-composer-model-select").performClick()
        onNodeWithTag("menu:${empty.menuKey()}").performClick()
        onNodeWithTag("live-composer-model").assertTextContains("中", substring = true)
        val emptyWidth = entry.fetchSemanticsNode().boundsInRoot.width
        onNodeWithTag("live-composer-effort-slider").assertDoesNotExist()
        runOnIdle { assertNull(intent.effort) }
        onNodeWithTag("live-composer-model").performClick()
        onNodeWithTag("live-composer-model").assertTextContains("中", substring = true)
        onNodeWithTag("live-composer-model").performClick()
        onNodeWithTag("menu:${supported.menuKey()}").performClick()
        val slider = onNodeWithTag("live-composer-effort-slider")
        slider.assertExists()
        entry.assertTextEquals("选择推理强度")
        assertEquals(emptyWidth, entry.fetchSemanticsNode().boundsInRoot.width)
        runOnIdle { assertEquals(ReasoningEffortId("medium"), intent.effort) }
        val range = slider.fetchSemanticsNode().config[SemanticsProperties.ProgressBarRangeInfo]
        assertEquals(0f..3f, range.range)
        assertEquals(2f, range.current)
        slider.performSemanticsAction(SemanticsActions.SetProgress) { it(0f) }
        runOnIdle { assertNull(intent.effort) }
        onNodeWithTag("live-composer-model-select").assertTextContains("默认", substring = true)
        // Re-selecting a supported model must not turn an explicitly chosen default into medium.
        onNodeWithTag("live-composer-model-select").performClick()
        onNodeWithTag("menu:${supported.menuKey()}").performClick()
        runOnIdle { assertNull(intent.effort) }
    }
}
