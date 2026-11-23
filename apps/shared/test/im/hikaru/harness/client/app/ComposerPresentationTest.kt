package im.hikaru.harness.client.app

import im.hikaru.contracts.harness.identity.HostId
import im.hikaru.harness.client.connection.SessionId
import im.hikaru.harness.client.conversation.*
import im.hikaru.harness.client.connection.ReasoningEffortId
import im.hikaru.harness.client.connection.ReasoningOptions
import im.hikaru.harness.client.settings.EnterBehavior
import im.hikaru.harness.client.settings.ModelReasoningCapabilities
import im.hikaru.harness.client.settings.ModelReasoningConstraint
import im.hikaru.harness.client.settings.ShortcutPlatform
import kotlin.test.*

class ComposerPresentationTest {
    @Test
    fun singleActionTracksActualCancellationCapability() {
        val idle = ConversationState(host = ConversationHostScope(HostId("host"), 1, null), connected = true,
            selectedSessionId = SessionId("session"), runState = ConversationRunState.Idle)
        assertEquals(ComposerPrimaryAction.Send, idle.composerPrimaryAction())
        assertEquals(ComposerPrimaryAction.Busy, idle.copy(action = ConversationAction.Sending).composerPrimaryAction())
        val running = idle.copy(action = ConversationAction.WaitingForLocalIdle, runState = ConversationRunState.Running)
        assertEquals(ComposerPrimaryAction.Stop, running.composerPrimaryAction())
        assertEquals(ComposerPrimaryAction.Stopping, running.copy(cancelling = true).composerPrimaryAction())
        assertEquals(ComposerPrimaryAction.Busy, running.copy(connected = false).composerPrimaryAction())
        // Stop follows the Host's authoritative running flag; an unknown status never offers Stop.
        assertEquals(ComposerPrimaryAction.Send, idle.copy(runState = ConversationRunState.Unknown).composerPrimaryAction())
    }

    @Test
    fun createdSessionConfigurationSurvivesEmptyHistoryWithoutBorrowingAnotherModel() {
        val model = ConversationModelChoice("provider", "actual", "Actual", listOf("low", "high"))
        val preferences = ComposerSessionPreferences(model = model, effort = "high", modelConfigurationKnown = true)
        assertEquals(model, composerModel(ConversationState(), emptyList(), preferences))
        assertNull(composerModel(ConversationState(), listOf(model), null))
    }

    @Test
    fun staleCapabilitiesShouldResetTheWholeDisplayedAndSubmittedIntent() {
        val previous = ConversationModelChoice("p", "m", "Model", listOf("high"), ModelReasoningCapabilities(
            modes = listOf("enabled"), efforts = listOf("high"), budgetSupported = true,
            executionModes = listOf("pro"), ruleVersion = "1",
        ))
        val requested = ReasoningOptions("enabled", ReasoningEffortId("high"), 1024, "pro")
        assertEquals(requested, resolveComposerReasoning(previous, requested))
        val refreshed = previous.copy(reasoningEfforts = listOf("low"), reasoningCapabilities =
            previous.reasoningCapabilities!!.copy(efforts = listOf("low"), ruleVersion = "2"))
        val effective = resolveComposerReasoning(refreshed, requested)
        assertEquals(ReasoningOptions(), effective)
        assertNull(effective.effort)
        assertNull(effective.budgetTokens)
        assertNull(effective.executionModeId)
        assertEquals(ReasoningOptions(), resolveComposerReasoning(null, requested))
    }

    @Test
    fun effortShortcutShouldHonorCombinationConstraintsWithoutClearingOtherControls() {
        val model = ConversationModelChoice("p", "m", "Model", listOf("low", "high"), ModelReasoningCapabilities(
            efforts = listOf("low", "high"), budgetSupported = true,
            constraints = listOf(ModelReasoningConstraint.EffortBudgetExclusive),
        ))
        assertTrue(model.allowedReasoningEfforts(ReasoningOptions(budgetTokens = 0)).isEmpty())
        assertEquals(listOf("low", "high"), model.allowedReasoningEfforts(ReasoningOptions()))
    }

    @Test
    fun legacyEffortOnlyCatalogShouldContinueToProduceUnifiedIntent() {
        val model = ConversationModelChoice("p", "m", "Model", listOf("low", "high"))
        val requested = ReasoningOptions(effort = ReasoningEffortId("high"))
        assertEquals(requested, resolveComposerReasoning(model, requested))
        assertEquals(listOf("low", "high"), model.allowedReasoningEfforts(requested))
    }

    @Test
    fun emptyModelDisplayFallbackBecomesIntentOnlyOnASupportedSwitch() {
        val supported = ConversationModelChoice("p", "supported", "Supported", listOf("low", "medium", "high"))
        val empty = ConversationModelChoice("p", "empty", "Empty")
        val high = ReasoningOptions(effort = ReasoningEffortId("high"))
        val emptyIntent = selectComposerReasoning(supported, empty, high)
        assertNull(emptyIntent.effort)
        assertEquals("medium", composerDisplayEffort(empty, emptyIntent.effort?.value))
        assertEquals(emptyIntent, resolveComposerReasoning(empty, emptyIntent))
        assertEquals(emptyIntent, selectComposerReasoning(empty, empty, emptyIntent))
        assertEquals(emptyIntent, selectComposerReasoning(empty, empty.copy(modelId = "other-empty"), emptyIntent))
        assertEquals(ReasoningEffortId("medium"), selectComposerReasoning(empty, supported, emptyIntent).effort)
        assertNull(selectComposerReasoning(empty, supported.copy(reasoningEfforts = listOf("high")), emptyIntent).effort)
    }

    @Test
    fun providerDefaultAndMissingModelDoNotImplyMedium() {
        val supported = ConversationModelChoice("p", "a", "Supported", listOf("medium", "high"))
        val defaults = ReasoningOptions()
        assertNull(composerDisplayEffort(supported, null))
        assertNull(composerDisplayEffort(null, null))
        assertEquals(defaults, selectComposerReasoning(supported, supported.copy(modelId = "b"), defaults))
        assertEquals(defaults, selectComposerReasoning(null, supported, defaults))
        assertEquals(defaults, selectComposerReasoning(supported, supported, defaults))
    }

    @Test
    fun mediumFallbackRespectsOtherReasoningControls() {
        val empty = ConversationModelChoice("p", "empty", "Empty")
        val target = ConversationModelChoice("p", "target", "Target", listOf("medium"), ModelReasoningCapabilities(
            efforts = listOf("medium"), budgetSupported = true,
            constraints = listOf(ModelReasoningConstraint.EffortBudgetExclusive),
        ))
        val budget = ReasoningOptions(budgetTokens = 1024)
        assertEquals(budget, selectComposerReasoning(empty, target, budget))
        val combined = target.copy(reasoningCapabilities = target.reasoningCapabilities!!.copy(constraints = emptyList()))
        assertEquals(budget.copy(effort = ReasoningEffortId("medium")), selectComposerReasoning(empty, combined, budget))
        // An effort hidden only by a combination constraint is not an empty model capability.
        assertNull(composerDisplayEffort(target, null))
    }

    @Test
    fun submitHintIsDerivedFromTheSameShortcutModelTheHandlerUses() {
        assertEquals("发送 · Enter；换行 · Shift+Enter", ComposerSubmitShortcut.Enter.hint)
        assertTrue(ComposerSubmitShortcut.Enter.plainEnterSubmits)

        val macAlways = ComposerSubmitShortcut(EnterBehavior.CmdAlways, ShortcutPlatform.Mac)
        assertFalse(macAlways.plainEnterSubmits)
        assertEquals("发送 · ⌘ + Enter；换行 · Enter", macAlways.hint)

        val windowsAlways = ComposerSubmitShortcut(EnterBehavior.CmdAlways, ShortcutPlatform.Windows)
        assertEquals("发送 · Ctrl + Enter；换行 · Enter", windowsAlways.hint)

        // `cmdIfMultiline` follows the draft's real newline, not its visual wrapping.
        val singleLine = ComposerSubmitShortcut(EnterBehavior.CmdIfMultiline, ShortcutPlatform.Mac,
            multilineDraft = false)
        assertTrue(singleLine.plainEnterSubmits)
        assertEquals("发送 · Enter；换行 · Shift+Enter", singleLine.hint)
        val multiline = ComposerSubmitShortcut(EnterBehavior.CmdIfMultiline, ShortcutPlatform.Mac,
            multilineDraft = true)
        assertFalse(multiline.plainEnterSubmits)
        assertEquals("发送 · ⌘ + Enter；换行 · Enter", multiline.hint)
    }
}
