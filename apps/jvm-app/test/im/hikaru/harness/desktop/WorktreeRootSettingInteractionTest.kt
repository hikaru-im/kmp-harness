package im.hikaru.harness.desktop

import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.test.*
import androidx.compose.ui.test.v2.runSkikoComposeUiTest
import im.hikaru.harness.client.git.*
import im.hikaru.harness.client.settings.*
import im.hikaru.harness.ui.foundation.HarnessTheme
import kotlinx.coroutines.*
import kotlin.test.*

/** Production Worktrees page wired to the real settings repository; only the store is controlled. */
@OptIn(ExperimentalTestApi::class)
class WorktreeRootSettingInteractionTest {
    private class RecordingStore(var value: WorktreeSettings? = null) : WorktreeSettingsStore {
        override val durable: Boolean = true
        override suspend fun read(): WorktreeSettings? = value
        override suspend fun write(settings: WorktreeSettings) { value = settings }
    }

    @Test
    fun rootValidatesAndAutoSavesOnEnter() {
        val fixture = GitWorktreesPageFixture()
        val store = RecordingStore()
        val repository = WorktreeSettingsRepository(store)
        runBlocking { repository.load() }
        val scope = CoroutineScope(Dispatchers.Unconfined)
        try {
            fixture.git.refresh()
            runSkikoComposeUiTest(size = Size(720f, 1000f)) {
                setContent {
                    HarnessTheme {
                        val state by repository.state.collectAsState()
                        WorktreesPage(
                            fixture.git,
                            worktreeSettings = state,
                            onSaveWorktreeSettings = { next -> scope.launch { repository.save(next) } },
                        )
                    }
                }
                waitUntil(timeoutMillis = 10_000) { fixture.ready() }
                onNodeWithTag("worktree-root-input").performTextReplacement("relative/dir")
                onNodeWithText("请输入绝对路径，或留空使用默认位置。").assertExists()
                onNodeWithTag("worktree-root-input").performKeyInput { pressKey(Key.Enter) }
                assertNull(store.value)

                onNodeWithTag("worktree-root-input").performTextReplacement("/tmp/managed-worktrees")
                onNodeWithTag("worktree-root-input").performKeyInput { pressKey(Key.Enter) }
                waitUntil(timeoutMillis = 5_000) { repository.state.value.saveRevision > 0 }
                onNode(
                    hasText("已保存工作树根目录。") and hasAnyAncestor(hasTestTag("harness-toast-info")),
                    useUnmergedTree = true,
                ).assertExists()
                assertEquals("/tmp/managed-worktrees", store.value?.root)
                // Manual local creation form is removed from Codex-aligned Settings > Worktrees.
                onNodeWithTag("git-worktree-create-submit").assertDoesNotExist()
            }
        } finally { scope.cancel(); fixture.close() }
    }

    @Test
    fun readOnlyStoreKeepsTheFieldDisabled() {
        val fixture = GitWorktreesPageFixture()
        val repository = WorktreeSettingsRepository(MemoryWorktreeSettingsStore())
        runBlocking { repository.load() }
        try {
            fixture.git.refresh()
            runSkikoComposeUiTest(size = Size(720f, 1000f)) {
                setContent {
                    HarnessTheme {
                        val state by repository.state.collectAsState()
                        WorktreesPage(fixture.git, worktreeSettings = state)
                    }
                }
                waitUntil(timeoutMillis = 10_000) { fixture.ready() }
                onNodeWithTag("worktree-root-input").assertIsNotEnabled()
            }
        } finally { fixture.close() }
    }

    @Test
    fun environmentControlsPersistStoredPreferences() {
        val fixture = GitWorktreesPageFixture()
        val store = RecordingStore()
        val repository = WorktreeSettingsRepository(store)
        runBlocking { repository.load() }
        val scope = CoroutineScope(Dispatchers.Unconfined)
        try {
            fixture.git.refresh()
            runSkikoComposeUiTest(size = Size(720f, 1200f)) {
                setContent {
                    HarnessTheme {
                        val state by repository.state.collectAsState()
                        WorktreesPage(
                            fixture.git,
                            worktreeSettings = state,
                            onSaveWorktreeSettings = { next -> scope.launch { repository.save(next) } },
                        )
                    }
                }
                waitUntil(timeoutMillis = 10_000) { fixture.ready() }

                onNodeWithTag("worktree-keep-count-input").performScrollTo()
                    .assertTextContains("15", substring = true)

                // A value below min(1) is rejected inline.
                onNodeWithTag("worktree-keep-count-input").performTextReplacement("0")
                onNodeWithText("请输入不小于 1 的整数。").assertExists()

                // A valid limit auto-saves on Enter.
                onNodeWithTag("worktree-keep-count-input").performTextReplacement("20")
                onNodeWithTag("worktree-keep-count-input").performKeyInput { pressKey(Key.Enter) }
                waitUntil(timeoutMillis = 5_000) { store.value?.keepCount == 20 }
                onNode(
                    hasText("已保存自动删除限制", substring = true) and hasAnyAncestor(hasTestTag("harness-toast-info")),
                    useUnmergedTree = true,
                ).assertExists()

                // The upstream-refresh toggle persists the `best-effort` mode.
                onNodeWithTag("worktree-upstream-refresh-switch").performScrollTo().performClick()
                waitUntil(timeoutMillis = 5_000) {
                    store.value?.upstreamRefreshMode == WorktreeUpstreamRefreshMode.BestEffort
                }

                // Disabling auto-cleanup must be confirmed first.
                onNodeWithTag("worktree-auto-cleanup-switch").performScrollTo().performClick()
                waitUntil(timeoutMillis = 5_000) {
                    onAllNodesWithTag("worktree-auto-cleanup-confirm:confirm").fetchSemanticsNodes().isNotEmpty()
                }
                assertTrue(store.value?.autoCleanupEnabled == true)
                onNodeWithTag("worktree-auto-cleanup-confirm:confirm").performClick()
                waitUntil(timeoutMillis = 5_000) { store.value?.autoCleanupEnabled == false }
                onNodeWithText("自动清理较旧工作树前保留的工作树数量。", substring = true).assertExists()
            }
        } finally { scope.cancel(); fixture.close() }
    }
}
