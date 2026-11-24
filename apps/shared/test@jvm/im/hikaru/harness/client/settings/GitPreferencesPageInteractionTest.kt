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
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.test.v2.runSkikoComposeUiTest
import androidx.compose.ui.unit.dp
import im.hikaru.harness.client.page.SettingsGitPreferencesPage
import im.hikaru.harness.ui.foundation.HarnessTheme
import kotlin.test.Test
import kotlin.test.assertEquals

@OptIn(ExperimentalTestApi::class)
class GitPreferencesPageInteractionTest {
    @Test
    fun rendersSevenControlsAndRetriesSavingTheEditedPreferences() = runSkikoComposeUiTest(size = Size(2210f, 1268f)) {
        val store = TestStore()
        val repository = GitPreferencesRepository(store)
        var repositoryOpens = 0
        setContent { HarnessTheme { SettingsGitPreferencesPage(repository, onOpenRepositoryOperations = { repositoryOpens++ }) } }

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
        val save = onNodeWithTag("$Tag:save").assertIsNotEnabled()
        prefix.performTextReplacement("topic/")
        onNodeWithTag("$Tag:review-delivery").performClick()
        onNodeWithText("单独").performClick()
        onNodeWithTag("$Tag:commit-instructions").assertIsEnabled().performTextReplacement("Explain why.\nList tests.")
        save.performScrollTo().assertIsEnabled().performClick()
        waitForIdle()
        onNodeWithText("保存 Git 偏好失败").performScrollTo().assertExists()
        onNodeWithText("重试保存").performScrollTo().assertExists()
        runOnIdle {
            assertEquals(GitPreferences(), store.value)
            store.failWrite = false
        }
        save.performClick()
        save.assertIsNotEnabled()
        runOnIdle { assertEquals(GitPreferences("topic/", GitReviewDelivery.Separate, "Explain why.\nList tests."), store.value) }

        onNodeWithTag("settings:git:repository-operations").performScrollTo().performClick()
        runOnIdle { assertEquals(1, repositoryOpens) }
    }

    @Test
    fun rendersLoadFailureAndEnablesEditingOnlyAfterRetry() = runSkikoComposeUiTest(size = Size(1000f, 900f)) {
        val store = TestStore().apply { failRead = true }
        val repository = GitPreferencesRepository(store)
        setContent { HarnessTheme { SettingsGitPreferencesPage(repository) } }

        onNodeWithTag("$Tag:branch-prefix").assertIsNotEnabled()
        onNodeWithText("读取 Git 偏好失败").assertExists()
        runOnIdle { store.failRead = false }
        onNodeWithTag("$Tag:retry-load").performScrollTo().performClick()
        mainClock.advanceTimeUntil(timeoutMillis = 5_000) { repository.state.value.loaded }
        onNodeWithTag("$Tag:branch-prefix").assertIsEnabled()
        onNodeWithTag("$Tag:save").assertIsNotEnabled()
    }

    @Test
    fun prefixShrinksToFitAConstrainedSettingsColumn() = runSkikoComposeUiTest(size = Size(240f, 900f)) {
        val repository = GitPreferencesRepository(MemoryGitPreferencesStore())
        setContent { HarnessTheme { SettingsGitPreferencesPage(repository) } }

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

        override suspend fun read(): GitPreferences {
            check(!failRead)
            return value
        }

        override suspend fun write(preferences: GitPreferences) {
            check(!failWrite)
            value = preferences
        }
    }
}

private const val Tag = "settings:git:preferences"
