package im.hikaru.harness.client.settings

import androidx.compose.ui.geometry.Size
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertHeightIsEqualTo
import androidx.compose.ui.test.assertLeftPositionInRootIsEqualTo
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertTopPositionInRootIsEqualTo
import androidx.compose.ui.test.assertWidthIsEqualTo
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.test.v2.runSkikoComposeUiTest
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.unit.dp
import im.hikaru.harness.client.page.GitPreferencesAutosave
import im.hikaru.harness.client.page.SettingsGitPreferencesPage
import im.hikaru.harness.ui.foundation.HarnessTheme
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlinx.coroutines.CompletableDeferred

@OptIn(ExperimentalTestApi::class)
class GitPreferencesPageInteractionTest {
    @Test
    fun rendersSevenControlsAndRetriesSavingTheEditedPreferences() = runSkikoComposeUiTest(size = Size(2210f, 1268f)) {
        val store = TestStore()
        val repository = GitPreferencesRepository(store)
        setContent { HarnessTheme { GitPreferencesAutosave(repository); SettingsGitPreferencesPage(repository) } }

        onNodeWithTag(Tag).assertExists()
        onNodeWithText("新分支的名称前缀").assertExists()
        onNodeWithText("推送方式：--force-with-lease").assertExists()
        onNodeWithText("提交信息生成指令").assertExists()
        onNodeWithTag("$Tag-column").assertWidthIsEqualTo(728.dp).assertLeftPositionInRootIsEqualTo(736.dp)
        val prefix = onNodeWithTag("$Tag:branch-prefix")
        prefix.assertIsEnabled().assertWidthIsEqualTo(224.dp).assertHeightIsEqualTo(36.dp)
            .assertLeftPositionInRootIsEqualTo(1223.dp)
        onNodeWithTag("$Tag:force-push")
            .assertLeftPositionInRootIsEqualTo(1415.dp).assertTopPositionInRootIsEqualTo(239.dp)
        onNodeWithTag("$Tag:draft-pr")
            .assertLeftPositionInRootIsEqualTo(1415.dp).assertTopPositionInRootIsEqualTo(300.dp)
        onNodeWithTag("$Tag:commit-instructions").assertLeftPositionInRootIsEqualTo(736.dp).assertWidthIsEqualTo(728.dp)
        onNodeWithTag("$Tag:pr-instructions").assertLeftPositionInRootIsEqualTo(736.dp).assertWidthIsEqualTo(728.dp)
        for (unsupported in listOf("merge-strategy", "force-push", "draft-pr", "pr-instructions")) {
            onNodeWithTag("$Tag:$unsupported").assertIsNotEnabled()
        }
        assertEquals(0, onAllNodesWithTag("$Tag:save").fetchSemanticsNodes().size)
        prefix.performTextReplacement("topic/")
        onNodeWithTag("$Tag:review-delivery").performClick()
        onNodeWithText("单独").performClick()
        onNodeWithTag("$Tag:commit-instructions").assertIsEnabled().performTextReplacement("Explain why.\nList tests.")
        waitUntil(timeoutMillis = 5_000) { repository.state.value.saveFailed }
        onNodeWithText("保存 Git 偏好失败，修改已保留").performScrollTo().assertExists()
        onNodeWithTag("$Tag:retry-save").performScrollTo().assertIsEnabled()
        runOnIdle {
            assertEquals(GitPreferences(), store.value)
            assertEquals(GitPreferences("topic/", GitReviewDelivery.Separate, "Explain why.\nList tests."), repository.state.value.draft)
            store.failWrite = false
        }
        onNodeWithTag("$Tag:retry-save").performClick()
        waitUntil(timeoutMillis = 5_000) { !repository.state.value.saving && !repository.state.value.canSave }
        runOnIdle { assertEquals(GitPreferences("topic/", GitReviewDelivery.Separate, "Explain why.\nList tests."), store.value) }

        assertEquals(0, onAllNodesWithTag("settings:git:repository-operations").fetchSemanticsNodes().size)
    }

    @Test
    fun rendersLoadFailureAndEnablesEditingOnlyAfterRetry() = runSkikoComposeUiTest(size = Size(1000f, 900f)) {
        val store = TestStore().apply { failRead = true }
        val repository = GitPreferencesRepository(store)
        setContent { HarnessTheme { GitPreferencesAutosave(repository); SettingsGitPreferencesPage(repository) } }

        onNodeWithTag("$Tag:branch-prefix").assertIsNotEnabled()
        onNodeWithText("读取 Git 偏好失败").assertExists()
        runOnIdle { store.failRead = false }
        onNodeWithTag("$Tag:retry-load").performScrollTo().performClick()
        waitUntil(timeoutMillis = 5_000) { repository.state.value.loaded }
        onNodeWithTag("$Tag:branch-prefix").assertIsEnabled()
        assertEquals(0, onAllNodesWithTag("$Tag:save").fetchSemanticsNodes().size)
    }

    @Test
    fun supportedEditsPersistAutomaticallyWithoutSaveControl() = runSkikoComposeUiTest(size = Size(1200f, 900f)) {
        val store = TestStore().apply { failWrite = false }
        val repository = GitPreferencesRepository(store)
        setContent { HarnessTheme { GitPreferencesAutosave(repository); SettingsGitPreferencesPage(repository) } }

        assertEquals(0, onAllNodesWithTag("$Tag:save").fetchSemanticsNodes().size)
        onNodeWithTag("$Tag:branch-prefix").performTextReplacement("auto/")
        waitUntil(timeoutMillis = 5_000) { store.value.branchPrefix == "auto/" }
        onNodeWithTag("$Tag:review-delivery").performClick()
        onNodeWithText("单独").performClick()
        waitUntil(timeoutMillis = 5_000) { store.value.reviewDelivery == GitReviewDelivery.Separate }
        onNodeWithTag("$Tag:commit-instructions").performScrollTo().performTextReplacement("Use the saved instruction.")
        waitUntil(timeoutMillis = 5_000) { store.value.commitInstructions == "Use the saved instruction." }
        assertEquals(GitPreferences("auto/", GitReviewDelivery.Separate, "Use the saved instruction."), store.value)
    }

    @Test
    fun suspendingAutosaveSurvivesRecompositionAndPersistsEditsMadeDuringTheWrite() = runSkikoComposeUiTest(size = Size(1200f, 900f)) {
        val store = TestStore().apply { failWrite = false; gate = CompletableDeferred() }
        val repository = GitPreferencesRepository(store)
        setContent { HarnessTheme { GitPreferencesAutosave(repository); SettingsGitPreferencesPage(repository) } }

        onNodeWithTag("$Tag:branch-prefix").performTextReplacement("in-flight/")
        waitUntil(timeoutMillis = 5_000) { repository.state.value.saving }
        onNodeWithTag("$Tag:branch-prefix").assertIsEnabled().performTextReplacement("latest/")
        runOnIdle { store.gate!!.complete(Unit) }
        waitUntil(timeoutMillis = 5_000) { !repository.state.value.saving && repository.state.value.saved.branchPrefix == "latest/" }
        assertEquals(listOf("in-flight/", "latest/"), store.writes.map { it.branchPrefix })
    }

    @Test
    fun pendingDebounceSurvivesLeavingTheSettingsPage() = runSkikoComposeUiTest(size = Size(1200f, 900f)) {
        val store = TestStore().apply { failWrite = false }
        val repository = GitPreferencesRepository(store)
        val showSettings = mutableStateOf(true)
        setContent {
            HarnessTheme {
                GitPreferencesAutosave(repository)
                if (showSettings.value) SettingsGitPreferencesPage(repository)
            }
        }

        onNodeWithTag("$Tag:branch-prefix").performTextReplacement("left-page/")
        runOnIdle {
            assertEquals(GitPreferences(), store.value)
            showSettings.value = false
        }
        waitUntil(timeoutMillis = 5_000) { store.value.branchPrefix == "left-page/" }
        assertEquals("left-page/", repository.state.value.saved.branchPrefix)
    }

    @Test
    fun prefixShrinksToFitAConstrainedSettingsColumn() = runSkikoComposeUiTest(size = Size(240f, 900f)) {
        val repository = GitPreferencesRepository(MemoryGitPreferencesStore())
        setContent { HarnessTheme { GitPreferencesAutosave(repository); SettingsGitPreferencesPage(repository) } }

        onNodeWithTag("$Tag:branch-prefix")
            .assertIsEnabled()
            .assertWidthIsEqualTo(174.dp) // 240dp minus the frame's 32dp and row's 34dp horizontal insets.
            .assertHeightIsEqualTo(36.dp)
    }

    private class TestStore : GitPreferencesStore {
        override val durable: Boolean = true
        var value = GitPreferences()
        var failRead = false
        var failWrite = true
        var gate: CompletableDeferred<Unit>? = null
        val writes = mutableListOf<GitPreferences>()

        override suspend fun read(): GitPreferences {
            check(!failRead)
            return value
        }

        override suspend fun write(preferences: GitPreferences) {
            gate?.await()
            check(!failWrite)
            writes.add(preferences)
            value = preferences
        }
    }
}

private const val Tag = "settings:git:preferences"
