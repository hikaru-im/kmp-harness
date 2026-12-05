package im.hikaru.harness.desktop

import androidx.compose.runtime.*
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.asSkiaBitmap
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.ClipboardManager
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.*
import androidx.compose.ui.test.v2.runSkikoComposeUiTest
import androidx.compose.ui.unit.Density
import im.hikaru.contracts.common.ApiResult
import im.hikaru.contracts.harness.identity.HostDescription
import im.hikaru.contracts.harness.protocol.ProtocolVersion
import im.hikaru.harness.api.gateway.ApiGateway
import im.hikaru.harness.api.gateway.host.HostDescribeEndpoint
import im.hikaru.harness.client.app.HarnessApp
import im.hikaru.harness.client.app.HarnessDestination
import im.hikaru.harness.client.connection.*
import im.hikaru.harness.client.git.*
import im.hikaru.harness.client.settings.GitPreferencesRepository
import im.hikaru.harness.client.settings.LocalShortcutsRepository
import im.hikaru.harness.client.settings.MemoryGitPreferencesStore
import im.hikaru.harness.client.settings.MemoryShortcutsStore
import im.hikaru.harness.client.settings.ShortcutPlatform
import im.hikaru.harness.client.settings.ShortcutsRepository
import im.hikaru.harness.client.shell.HarnessChangesPage
import im.hikaru.harness.client.shell.HarnessNewTabPage
import im.hikaru.harness.client.shell.LocalHarnessPaneTab
import im.hikaru.harness.client.shell.HarnessTabStripState
import im.hikaru.harness.client.shell.LocalHarnessMainRegion
import im.hikaru.harness.client.shell.LocalHarnessTabStrip
import im.hikaru.harness.client.shell.PageId
import im.hikaru.harness.client.shell.SettingsSection
import im.hikaru.harness.desktop.connection.LocalConnection
import im.hikaru.harness.desktop.window.HarnessTabDragState
import im.hikaru.harness.desktop.window.rememberHarnessTabMainRegion
import im.hikaru.harness.ui.foundation.HarnessThemeMode
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.*
import java.io.File
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.StandardOpenOption.CREATE_NEW
import java.nio.file.StandardOpenOption.WRITE
import java.security.MessageDigest
import java.time.Instant
import java.util.concurrent.atomic.AtomicReference
import org.jetbrains.skia.Image
import org.jetbrains.skia.EncodedImageFormat
import kotlin.test.*

/** Complete production route and app-owned GitController; only existing service seams are adapters. */
@OptIn(ExperimentalTestApi::class)
class GitSettingsRouteInteractionTest {
    @Test
    fun settingsGitOpensEditablePreferencesWithoutHostOrRepository() =
        runSkikoComposeUiTest(size = Size(1440f, 900f)) {
            setContent {
                val preferences = remember { GitPreferencesRepository(MemoryGitPreferencesStore()) }
                HarnessApp(connection = null, initialDestination = HarnessDestination.Settings,
                    gitPreferencesRepository = preferences)
            }
            enterGitPreferences()
            onNodeWithTag("settings-row-git").assertIsSelected()
            onNodeWithTag("settings:git:preferences:branch-prefix").assertIsEnabled()
            onNodeWithTag("git-page").assertDoesNotExist()
            onNodeWithTag("git-unavailable").assertDoesNotExist()
            onNodeWithTag("settings:git:repository-operations").assertDoesNotExist()
            onNodeWithTag("settings:git:preferences").assertExists()
        }

    @Test
    fun changesToolIsRemovedWhenTheProductionAppHasNoBoundThreadPanel() =
        runSkikoComposeUiTest(size = Size(1440f, 900f)) {
            setContent {
                CompositionLocalProvider(LocalHarnessPaneTab provides HarnessNewTabPage) {
                    HarnessApp(connection = null)
                }
            }
            onNodeWithTag("new-tab-tool-changes").assertDoesNotExist()
        }

    @Test
    fun sessionPickerRejectsMouseAndRetainedOptionDuringDiscoveryAndDataReads() {
        val f = GitRouteFixture()
        val discovery = CompletableDeferred<Unit>()
        val reads = CompletableDeferred<Unit>()
        try {
            runSkikoComposeUiTest(size = Size(600f, 800f)) {
                setGitRouteContent(f) { HarnessApp(f.connection, initialDestination = HarnessDestination.Settings,
                    connectionTransport = ConnectionTransport.Local, gitBackend = f.backend,
                    gitInitialCwd = GitWorktreesPageFixture.root) }
                enterWorktrees()
                onNodeWithText("会话目录 / 本机初始目录").assertDoesNotExist()
                onNodeWithTag("git-repository-path").assertDoesNotExist()
                onNodeWithTag("git-repository-root").assertTextContains(GitWorktreesPageFixture.root)
                val oldOption = retainClearOption(f)
                runOnIdle { f.reads.discoveryGate = discovery; f.reads.readGate = reads }
                openDirectoryMenu(f)
                clickGitNode(scrollGitNodeIntoView(directoryOption(GitWorktreesPageFixture.longRoot)))
                awaitDisabledPicker()
                val before = f.reads.discoveries.size
                assertDisabledPickerRejectsMouse()
                invokeRetainedSemanticsAction(oldOption)
                assertEquals(before, f.reads.discoveries.size)
                runOnIdle { discovery.complete(Unit) }
                waitUntil { onAllNodesWithTag("git-repository-root").fetchSemanticsNodes().isNotEmpty() }
                // Repository ready, but status/refs/worktrees/diff/index reads still gated.
                assertDisabledPickerRejectsMouse()
                invokeRetainedSemanticsAction(oldOption)
                assertEquals(before, f.reads.discoveries.size)
                assertSelectedDirectory(GitWorktreesPageFixture.longRoot)
                runOnIdle { reads.complete(Unit) }
                awaitEnabledPicker()
                // Refresh a ready repository separately: retained current-selection callbacks must
                // also be rejected while only its data reads (not discovery) are pending.
                val currentOption = retainClearOption(f)
                val refreshReads = CompletableDeferred<Unit>()
                runOnIdle { f.reads.readGate = refreshReads }
                try {
                    clickGitNode(scrollGitNodeIntoView(onNodeWithTag("git-refresh")))
                    awaitDisabledPicker()
                    assertDisabledPickerRejectsMouse()
                    invokeRetainedSemanticsAction(currentOption)
                    assertSelectedDirectory(GitWorktreesPageFixture.longRoot)
                    assertEquals(before, f.reads.discoveries.size)
                    runOnIdle { refreshReads.complete(Unit) }
                    awaitEnabledPicker()
                } finally { refreshReads.complete(Unit) }
            }
        } finally { discovery.complete(Unit); reads.complete(Unit) }
    }

    @Test
    fun worktreeNewChatBindsDirectoryReturnsHomeWithoutCreatingASession() {
        val f = GitRouteFixture()
        runSkikoComposeUiTest(size = Size(1440f, 900f)) {
            setGitRouteContent(f) { HarnessApp(f.connection, initialDestination = HarnessDestination.Settings,
                connectionTransport = ConnectionTransport.Local, gitBackend = f.backend,
                gitInitialCwd = GitWorktreesPageFixture.root, themeMode = HarnessThemeMode.Light) }
            enterWorktrees()
            awaitRepository(GitWorktreesPageFixture.root)
            clickGitNode(scrollGitNodeIntoView(onNodeWithTag("git-worktree-new-chat"),
                "git-worktrees-list").assertIsEnabled())
            // The row action only records the pending directory and routes Home; nothing is created here.
            waitUntil { onAllNodesWithTag("local-worktree-chat-pending").fetchSemanticsNodes().isNotEmpty() }
            onNodeWithTag("local-worktree-chat-pending")
                .assertTextContains(GitWorktreesPageFixture.root, substring = true)
            assertTrue(f.reads.creations.isEmpty())
            assertTrue(f.reads.switches.isEmpty())
            clickGitNode(onNodeWithTag("local-worktree-chat-cancel"))
            onNodeWithTag("local-worktree-chat-pending").assertDoesNotExist()
        }
    }

    @Test
    fun retainedDirectoryOptionCannotClearANewerCwdSelection() {
        val f = GitRouteFixture()
        runSkikoComposeUiTest(size = Size(600f, 800f)) {
            setGitRouteContent(f) { HarnessApp(f.connection, initialDestination = HarnessDestination.Settings,
                connectionTransport = ConnectionTransport.Local, gitBackend = f.backend,
                gitInitialCwd = GitWorktreesPageFixture.root) }
            enterWorktrees()
            openDirectoryMenu(f)
            val oldClear = requireNotNull(onNodeWithTag("menu:0").fetchSemanticsNode().config[SemanticsActions.OnClick].action)
            clickGitNode(scrollGitNodeIntoView(directoryOption(GitWorktreesPageFixture.longRoot)))
            awaitRepository(GitWorktreesPageFixture.longRoot)
            val before = f.reads.discoveries.size
            invokeRetainedSemanticsAction(oldClear)
            awaitRepository(GitWorktreesPageFixture.longRoot)
            assertEquals(before, f.reads.discoveries.size)
            // A -> B -> A invalidates the original callback's selection lifetime as well.
            awaitEnabledPicker()
            openDirectoryMenu(f)
            clickGitNode(scrollGitNodeIntoView(directoryOption(GitWorktreesPageFixture.root)))
            awaitRepository(GitWorktreesPageFixture.root)
            invokeRetainedSemanticsAction(oldClear)
            awaitRepository(GitWorktreesPageFixture.root)
            awaitEnabledPicker()
        }
    }

    @Test
    fun retainedMenuCallbackIsFencedAcrossConnectionGenerationAndUnavailableScope() {
        val f = GitRouteFixture()
        var connection by mutableStateOf<Connection?>(f.connection)
        var transport by mutableStateOf(ConnectionTransport.Local)
        runSkikoComposeUiTest(size = Size(600f, 800f)) {
            setGitRouteContent(f) { HarnessApp(connection, initialDestination = HarnessDestination.Settings,
                connectionTransport = transport, gitBackend = f.backend, gitInitialCwd = GitWorktreesPageFixture.root) }
            enterWorktrees()
            val oldClear = retainClearOption(f)
            val oldBinding = f.reads.discoveries.last().first
            runOnIdle { connection = f.newConnection() }
            waitUntil { f.reads.discoveries.last().first.generation != oldBinding.generation }
            awaitRepository(GitWorktreesPageFixture.root)
            awaitEnabledPicker()
            val before = f.reads.discoveries.size
            invokeRetainedSemanticsAction(oldClear)
            awaitRepository(GitWorktreesPageFixture.root)
            assertEquals(before, f.reads.discoveries.size)
            val localClear = retainClearOption(f)
            runOnIdle { transport = ConnectionTransport.Relay }
            waitUntil { onAllNodesWithTag("git-unavailable").fetchSemanticsNodes().isNotEmpty() }
            invokeRetainedSemanticsAction(localClear)
            invokeRetainedSemanticsAction(oldClear)
            onNodeWithTag("git-session-cwd").assertDoesNotExist()
            onNodeWithTag("git-repository-root").assertDoesNotExist()
            assertEquals(before, f.reads.discoveries.size)
        }
    }

    @Test
    fun newTabChangesCreatesAndReusesWorkspaceTabWhileConversationStaysSelected() {
        val f = GitRouteFixture()
        f.reads.changes = listOf(GitChange("src/owned.kt", indexStatus = ' ', worktreeStatus = 'M'))
        val tabs = HarnessTabStripState(listOf(HarnessNewTabPage), HarnessNewTabPage.id,
            initialConversation = PageId.Thread("source")).apply { toggleTabsHidden() }
        runSkikoComposeUiTest(size = Size(1600f, 1000f)) {
            setGitRouteContent(f, tabs) {
                HarnessApp(f.connection, connectionTransport = ConnectionTransport.Local, gitBackend = f.backend)
            }
            waitUntil { onAllNodesWithTag("new-tab-tool-changes").fetchSemanticsNodes().isNotEmpty() }
            clickGitNode(onNodeWithTag("new-tab-tool-changes"))
            onNodeWithTag("harness-tab-changes").assertIsDisplayed().assertIsSelected()
            waitUntil { onAllNodesWithTag("git-changes-file-src/owned.kt").fetchSemanticsNodes().isNotEmpty() }
            onNodeWithTag("git-changes-panel").assertIsDisplayed()
            System.getenv("HARNESS_WORKSPACE_CHANGES_CAPTURE")?.let { path ->
                val output = File(path)
                check(!output.exists()) { "Choose a fresh workspace Changes capture path" }
                output.parentFile.mkdirs()
                Image.makeFromBitmap(onRoot().captureToImage().asSkiaBitmap()).use { image ->
                    output.writeBytes(requireNotNull(image.encodeToData(EncodedImageFormat.PNG)).bytes)
                }
            }
            assertEquals(PageId.Thread("source"), tabs.conversationPage)
            assertEquals(PageId.Changes, tabs.activeTab?.page)
            clickGitNode(onNodeWithTag("harness-tab-new-tab"))
            onNodeWithTag("harness-tab-new-tab").assertIsSelected()
            onNodeWithTag("git-changes-panel").assertDoesNotExist()
            onNodeWithTag("harness-tab-changes").assertIsDisplayed().assertIsNotSelected()
            clickGitNode(onNodeWithTag("new-tab-tool-changes"))
            onNodeWithTag("harness-tab-changes").assertIsSelected()
            onNodeWithTag("git-changes-file-src/owned.kt").assertIsDisplayed()
            assertEquals(1, tabs.tabs.count { it.page == PageId.Changes }, "reopening selects the same tool")
            clickGitNode(onNodeWithTag("harness-tab-close-changes"))
            onNodeWithTag("harness-tab-changes").assertDoesNotExist()
            onNodeWithTag("git-changes-panel").assertDoesNotExist()
            onNodeWithTag("new-tab-tool-changes").assertIsDisplayed()
            assertEquals(PageId.Thread("source"), tabs.conversationPage)

            // Reopen Changes to exercise real renderer options on a second synthetic document after the baseline capture.
            clickGitNode(onNodeWithTag("new-tab-tool-changes"))
            onNodeWithTag("harness-tab-changes").assertIsDisplayed().assertIsSelected()
            waitUntil { onAllNodesWithTag("git-changes-refresh").fetchSemanticsNodes().isNotEmpty() }
            f.reads.changes = listOf(GitChange("README.md", indexStatus = ' ', worktreeStatus = 'M'))
            f.reads.patch = """
                diff --git a/README.md b/README.md
                index 1111111..2222222 100644
                --- a/README.md
                +++ b/README.md
                @@ -1 +1,3 @@
                -oldValue
                +newValue
                +import sample.package
            """.trimIndent()
            f.reads.previewFiles = mapOf("README.md" to "# Preview heading\n\nPreview body")
            onNodeWithTag("git-changes-refresh").performClick()
            waitUntil { onAllNodesWithTag("git-changes-file-README.md").fetchSemanticsNodes().isNotEmpty() }
            onNodeWithTag("git-diff-options").performClick()
            onNodeWithTag("menu:rich-preview").performClick()
            waitUntil { onAllNodesWithTag("git-diff-rich-preview-README.md").fetchSemanticsNodes().isNotEmpty() }
            onNodeWithText("Preview heading").assertExists()
            onNodeWithTag("git-diff-options").performClick()
            onNodeWithTag("menu:rich-preview").performClick()
            waitUntil { onAllNodesWithText("newValue", substring = true, useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty() }
            val styledWord = onNodeWithText("newValue", useUnmergedTree = true).fetchSemanticsNode()
                .config[SemanticsProperties.Text].single().spanStyles
            onNodeWithTag("git-diff-options").performClick()
            onNodeWithTag("menu:word-diffs").performClick()
            val plainWord = onNodeWithText("newValue", useUnmergedTree = true).fetchSemanticsNode()
                .config[SemanticsProperties.Text].single().spanStyles
            assertNotEquals(styledWord, plainWord, "word-diff setting must change the rendered text spans")
            onNodeWithText("import sample.package", substring = true, useUnmergedTree = true).assertExists()
            onNodeWithTag("git-diff-options").performClick()
            onNodeWithTag("menu:hide-imports").performClick()
            onNodeWithText("import sample.package", substring = true, useUnmergedTree = true).assertDoesNotExist()
        }
    }

    @Test
    fun workspaceChangesKeepsControlsWhenTheReadyPatchHasNoFiles() {
        val f = GitRouteFixture()
        f.reads.changes = listOf(GitChange("README.txt", indexStatus = ' ', worktreeStatus = 'M'))
        f.reads.patch = ""
        val tabs = HarnessTabStripState(listOf(HarnessChangesPage), HarnessChangesPage.id,
            initialConversation = PageId.Thread("source")).apply { toggleTabsHidden() }
        runSkikoComposeUiTest(size = Size(1800f, 1000f)) {
            setGitRouteContent(f, tabs) {
                HarnessApp(f.connection, connectionTransport = ConnectionTransport.Local, gitBackend = f.backend,
                    themeMode = HarnessThemeMode.Light)
            }
            waitUntil { onAllNodesWithTag("git-changes-file-README.txt").fetchSemanticsNodes().isNotEmpty() }
            onNodeWithTag("git-changes-source").assertIsDisplayed()
            onNodeWithTag("git-changes-refresh").assertIsDisplayed()
            onNodeWithTag("git-diff-search-toggle").assertIsDisplayed()
            onNodeWithTag("git-changes-file-visibility").assertIsDisplayed()
            onNodeWithTag("git-diff-search-toggle").performClick()
            onNodeWithTag("git-diff-search").assertIsDisplayed()
            onNodeWithTag("git-diff-search-close").performClick()
            onNodeWithTag("git-diff-search").assertDoesNotExist()
            onNodeWithTag("git-changes-file-visibility").performClick()
            onNodeWithTag("git-changes-files").assertDoesNotExist()
            onNodeWithTag("git-changes-file-visibility").performClick()
            onNodeWithTag("git-changes-file-README.txt").assertIsDisplayed()
        }
    }

    @Test
    fun workspaceFileActionsCopyPathsCollapseFilesAndDoNotExposeUnsafeActions() {
        val f = GitRouteFixture()
        f.reads.changes = listOf(
            GitChange("README.txt", indexStatus = ' ', worktreeStatus = 'M'),
            GitChange("untracked.txt", indexStatus = '?', worktreeStatus = '?'),
        )
        f.reads.patch = """
            diff --git a/README.txt b/README.txt
            index 1111111..2222222 100644
            --- a/README.txt
            +++ b/README.txt
            @@ -1 +1,2 @@
             Synthetic baseline
            +Synthetic changed line
            diff --git a/untracked.txt b/untracked.txt
            new file mode 100644
            --- /dev/null
            +++ b/untracked.txt
            @@ -0,0 +1 @@
            +Synthetic untracked fixture file
        """.trimIndent()
        val tabs = HarnessTabStripState(listOf(HarnessChangesPage), HarnessChangesPage.id,
            initialConversation = PageId.Thread("source")).apply { toggleTabsHidden() }
        val copiedText = AtomicReference<String?>(null)
        val clipboard = object : ClipboardManager {
            override fun getText(): AnnotatedString? = copiedText.get()?.let(::AnnotatedString)
            override fun setText(annotatedString: AnnotatedString) { copiedText.set(annotatedString.text) }
        }
        runSkikoComposeUiTest(size = Size(1600f, 1000f)) {
            setGitRouteContent(f, tabs) {
                CompositionLocalProvider(LocalClipboardManager provides clipboard) {
                    HarnessApp(f.connection, connectionTransport = ConnectionTransport.Local, gitBackend = f.backend)
                }
            }
            waitUntil { onAllNodesWithTag("git-changes-file-README.txt").fetchSemanticsNodes().isNotEmpty() }
            waitUntil { onAllNodesWithTag("git-diff-file-patch").fetchSemanticsNodes().size == 2 }

            for (path in listOf("README.txt", "untracked.txt")) {
                onNodeWithTag("git-diff-file-actions-$path").assertExists().performClick()
                val popupBounds = onNodeWithTag("git-diff-file-actions-menu-$path").fetchSemanticsNode().boundsInRoot
                assertEquals(212f, popupBounds.width, 1f)
                val copyBounds = onNodeWithTag("git-diff-file-action-copy-$path").fetchSemanticsNode().boundsInRoot
                assertEquals(28.5f, copyBounds.height, 0.5f)
                onNodeWithText("复制路径").assertExists()
                onNodeWithText("折叠文件").assertExists()
                onNodeWithText("在编辑器中打开").assertDoesNotExist()
                onNodeWithText("删除文件").assertDoesNotExist()
                // Opening this nested trigger must not fire the header's full-row collapse click.
                onAllNodesWithTag("git-diff-file-patch").assertCountEquals(2)
                onNodeWithTag("git-diff-file-action-copy-$path").performClick()
                waitUntil { copiedText.get() == path }
                assertEquals(path, clipboard.getText()?.text)
            }

            onNodeWithTag("git-diff-file-actions-untracked.txt").performClick()
            onNodeWithTag("git-diff-file-action-collapse-untracked.txt").performClick()
            waitUntil { onAllNodesWithTag("git-diff-file-patch").fetchSemanticsNodes().size == 1 }
            onAllNodesWithTag("git-diff-file").get(0).performClick()
            waitUntil { onAllNodesWithTag("git-diff-file-patch").fetchSemanticsNodes().isEmpty() }
            onAllNodesWithTag("git-diff-file").get(0).performClick()
            waitUntil { onAllNodesWithTag("git-diff-file-patch").fetchSemanticsNodes().size == 1 }
        }
    }

    @Test
    fun workspaceReviewOptionsRefreshOnlyTheSelectedReviewSource() {
        val f = GitRouteFixture()
        f.reads.changes = listOf(GitChange("README.txt", indexStatus = 'M', worktreeStatus = 'M'))
        f.reads.patch = """
            diff --git a/README.txt b/README.txt
            index 1111111..2222222 100644
            --- a/README.txt
            +++ b/README.txt
            @@ -1 +1,2 @@
             Before
            +After
        """.trimIndent()
        val tabs = HarnessTabStripState(listOf(HarnessChangesPage), HarnessChangesPage.id,
            initialConversation = PageId.Thread("source")).apply { toggleTabsHidden() }
        runSkikoComposeUiTest(size = Size(1800f, 1100f)) {
            setGitRouteContent(f, tabs) {
                HarnessApp(f.connection, connectionTransport = ConnectionTransport.Local, gitBackend = f.backend,
                    themeMode = HarnessThemeMode.Light)
            }
            waitUntil(timeoutMillis = 10_000) {
                onAllNodesWithTag("git-changes-file-README.txt").fetchSemanticsNodes().isNotEmpty() &&
                    f.reads.diffReads.isNotEmpty()
            }
            onNodeWithTag("git-diff-options").performClick()
            onNodeWithTag("menu:rich-preview").assertIsEnabled().performClick()
            onNodeWithTag("git-diff-options").performClick()
            onNodeWithTag("menu:rich-preview").assertIsSelected()
            onNodeWithTag("menu:word-diffs").assertIsSelected().performClick()
            onNodeWithTag("git-diff-options").performClick()
            onNodeWithTag("menu:word-diffs").assertIsNotSelected()
            onNodeWithTag("git-diff-options").performClick()

            waitUntil(timeoutMillis = 10_000) {
                onAllNodesWithTag("git-diff-options").fetchSemanticsNodes().isNotEmpty()
            }
            fun toggleOption(tag: String, check: (GitDiffRequest) -> Boolean) {
                val readsBefore = f.reads.diffReads.size
                onNodeWithTag("git-diff-options").performClick()
                onNodeWithTag("menu:$tag").assertExists().assertIsEnabled().performClick()
                waitUntil(timeoutMillis = 10_000) {
                    f.reads.diffReads.size > readsBefore && check(f.reads.diffReads.last().second)
                }
            }
            toggleOption("load-full-files") { it.source == GitDiffSource.WorkingTree && it.loadFullFiles }
            toggleOption("hide-whitespace") {
                it.source == GitDiffSource.WorkingTree && it.loadFullFiles && it.hideWhitespace
            }
            onNodeWithTag("git-changes-source").performClick()
            onNodeWithTag("git-changes-source-index").performClick()
            waitUntil(timeoutMillis = 10_000) {
                f.reads.diffReads.lastOrNull()?.second?.source == GitDiffSource.Index
            }
            toggleOption("load-full-files") { it.source == GitDiffSource.Index && !it.loadFullFiles && it.hideWhitespace }
            toggleOption("hide-whitespace") { it.source == GitDiffSource.Index && !it.loadFullFiles && !it.hideWhitespace }
            assertEquals(GitDiffSource.Index, f.reads.diffReads.last().second.source)
            assertTrue(f.reads.diffReads.any { it.second.source == GitDiffSource.WorkingTree &&
                it.second.loadFullFiles && !it.second.hideWhitespace })
            assertTrue(f.reads.diffReads.any { it.second.source == GitDiffSource.WorkingTree &&
                it.second.loadFullFiles && it.second.hideWhitespace })
            assertTrue(f.reads.diffReads.any { it.second.source == GitDiffSource.Index &&
                !it.second.loadFullFiles && it.second.hideWhitespace })
            assertTrue(f.reads.diffReads.any { it.second.source == GitDiffSource.Index &&
                !it.second.loadFullFiles && !it.second.hideWhitespace })
        }
    }

    @Test
    fun workspaceReviewCanCompareAgainstAnExistingBranch() {
        val f = GitRouteFixture()
        val branchRef = "refs/heads/feature-test"
        f.reads.extraRefs = listOf(GitBranch(branchRef, GitWorktreesPageFixture.featureOid, false, false))
        f.reads.changes = listOf(GitChange("README.txt", indexStatus = 'M', worktreeStatus = 'M'))
        f.reads.patch = """
            diff --git a/README.txt b/README.txt
            index 1111111..2222222 100644
            --- a/README.txt
            +++ b/README.txt
            @@ -1 +1,2 @@
             Before
            +After
        """.trimIndent()
        val tabs = HarnessTabStripState(listOf(HarnessChangesPage), HarnessChangesPage.id,
            initialConversation = PageId.Thread("source")).apply { toggleTabsHidden() }
        runSkikoComposeUiTest(size = Size(1800f, 1100f)) {
            setGitRouteContent(f, tabs) {
                HarnessApp(f.connection, connectionTransport = ConnectionTransport.Local, gitBackend = f.backend,
                    themeMode = HarnessThemeMode.Light)
            }
            waitUntil(timeoutMillis = 10_000) {
                onAllNodesWithTag("git-changes-file-README.txt").fetchSemanticsNodes().isNotEmpty() &&
                    f.reads.diffReads.isNotEmpty()
            }
            fun toggleOption(tag: String, check: (GitDiffRequest) -> Boolean) {
                val readsBefore = f.reads.diffReads.size
                onNodeWithTag("git-diff-options").performClick()
                onNodeWithTag("menu:$tag").assertIsEnabled().performClick()
                waitUntil(timeoutMillis = 10_000) {
                    f.reads.diffReads.size > readsBefore && check(f.reads.diffReads.last().second)
                }
            }
            toggleOption("load-full-files") { it.loadFullFiles }
            toggleOption("hide-whitespace") { it.loadFullFiles && it.hideWhitespace }

            val source = onNodeWithTag("git-changes-source")
            val sourceMenu = onNodeWithTag("git-changes-source-menu")
            val workingTreeEntry = onNodeWithTag("git-changes-source-workingtree")
            val branchEntry = onNodeWithTag("git-changes-source-branch")
            val branchMenu = onNodeWithTag("git-changes-branch-menu")
            val branch = onNodeWithTag("git-changes-branch-refs-heads-feature-test")

            source.performClick()
            branchEntry.assertIsEnabled().assertTextContains("分支")
                .performMouseInput { moveTo(center) }
            waitUntil(timeoutMillis = 5_000) {
                onAllNodesWithTag("git-changes-branch-menu").fetchSemanticsNodes(atLeastOneRootRequired = false).isNotEmpty() &&
                    onAllNodesWithTag("git-changes-source-menu").fetchSemanticsNodes(atLeastOneRootRequired = false).isNotEmpty()
            }
            branchMenu.assertExists()
            sourceMenu.assertExists()

            // Hovering a sibling entry closes the cascading branch submenu while keeping the parent menu open.
            workingTreeEntry.performMouseInput { moveTo(center) }
            waitUntil(timeoutMillis = 5_000) {
                onAllNodesWithTag("git-changes-branch-menu").fetchSemanticsNodes(atLeastOneRootRequired = false).isEmpty()
            }
            sourceMenu.assertExists()

            // Hovering and clicking the branch row keeps the cascading submenu open.
            branchEntry.performMouseInput { moveTo(center) }
            waitUntil(timeoutMillis = 5_000) {
                onAllNodesWithTag("git-changes-branch-menu").fetchSemanticsNodes(atLeastOneRootRequired = false).isNotEmpty()
            }
            branchEntry.performClick()
            branchMenu.assertExists()
            sourceMenu.assertExists()

            branchMenu.performKeyInput { keyDown(Key.Escape); keyUp(Key.Escape) }
            branchMenu.assertDoesNotExist()
            sourceMenu.assertDoesNotExist()
            assertTrue(f.reads.diffReads.none { it.second.source == GitDiffSource.BaseBranch })

            // Reopening starts cleanly at the top-level menu; keyboard enters, exits with Left, re-enters with Right,
            // and selects the full Git ref without clicking.
            source.performClick()
            sourceMenu.performKeyInput {
                repeat(2) { keyDown(Key.DirectionDown); keyUp(Key.DirectionDown) }
                keyDown(Key.Enter); keyUp(Key.Enter)
            }
            branchMenu.assertExists()
            sourceMenu.assertExists()
            sourceMenu.performKeyInput { keyDown(Key.DirectionLeft); keyUp(Key.DirectionLeft) }
            branchMenu.assertDoesNotExist()
            sourceMenu.assertExists()
            sourceMenu.performKeyInput {
                keyDown(Key.DirectionRight); keyUp(Key.DirectionRight)
                repeat(3) { keyDown(Key.DirectionDown); keyUp(Key.DirectionDown) }
                keyDown(Key.Enter); keyUp(Key.Enter)
            }
            waitUntil(timeoutMillis = 10_000) {
                f.reads.diffReads.any { (_, request) ->
                    request.source == GitDiffSource.BaseBranch && request.baseRef == branchRef
                }
            }
            assertTrue(f.reads.diffReads.last().second.loadFullFiles, f.reads.diffReads.toString())
            assertTrue(f.reads.diffReads.last().second.hideWhitespace, f.reads.diffReads.toString())
            onNodeWithTag("git-changes-source").assertTextContains("feature-test")
            assertTrue(f.reads.diffReads.none { it.second.source == GitDiffSource.BaseBranch && it.second.baseRef != branchRef })

            // Switching back to WorkingTree clears baseRef and preserves review options.
            val readsBeforeReturn = f.reads.diffReads.size
            source.performClick()
            branchEntry.performMouseInput { moveTo(center) }
            waitUntil(timeoutMillis = 5_000) {
                onAllNodesWithTag("git-changes-branch-menu").fetchSemanticsNodes(atLeastOneRootRequired = false).isNotEmpty()
            }
            branch.assertExists().assert(SemanticsMatcher.expectValue(SemanticsProperties.StateDescription, "已选择"))
            workingTreeEntry.performClick()
            waitUntil(timeoutMillis = 10_000) {
                f.reads.diffReads.size > readsBeforeReturn &&
                    f.reads.diffReads.last().second.source == GitDiffSource.WorkingTree &&
                    f.reads.diffReads.last().second.baseRef == null
            }
            assertTrue(f.reads.diffReads.last().second.loadFullFiles, f.reads.diffReads.toString())
            assertTrue(f.reads.diffReads.last().second.hideWhitespace, f.reads.diffReads.toString())
            onNodeWithTag("git-changes-source").assertTextContains("未提交")

        }
    }

    @Test
    fun workspaceReviewDoesNotOfferABaseBranchWhenNoBranchesExist() {
        val f = GitRouteFixture()
        f.reads.emptyRefs = true
        f.reads.changes = listOf(GitChange("README.txt", indexStatus = ' ', worktreeStatus = 'M'))
        f.reads.patch = """
            diff --git a/README.txt b/README.txt
            index 1111111..2222222 100644
            --- a/README.txt
            +++ b/README.txt
            @@ -1 +1,2 @@
             Before
            +After
        """.trimIndent()
        val tabs = HarnessTabStripState(listOf(HarnessChangesPage), HarnessChangesPage.id,
            initialConversation = PageId.Thread("source")).apply { toggleTabsHidden() }
        runSkikoComposeUiTest(size = Size(1800f, 1100f)) {
            setGitRouteContent(f, tabs) {
                HarnessApp(f.connection, connectionTransport = ConnectionTransport.Local, gitBackend = f.backend,
                    themeMode = HarnessThemeMode.Light)
            }
            waitUntil(timeoutMillis = 10_000) {
                onAllNodesWithTag("git-changes-file-README.txt").fetchSemanticsNodes().isNotEmpty() &&
                    f.reads.diffReads.isNotEmpty()
            }
            onNodeWithTag("git-changes-source").performClick()
            onNodeWithTag("git-changes-source-branch").assertIsNotEnabled().assertTextContains("没有可比较分支")
            assertTrue(f.reads.diffReads.none { it.second.source == GitDiffSource.BaseBranch })
        }
    }

    /** The fresh uncommitted baseline is a workspace tab, not a branch-empty thread-panel slot. */
    @Test
    fun populatedWorkspaceChangesUsesContinuousDiffAndRightFileLane() {
        val f = GitRouteFixture()
        f.reads.changes = listOf(
            GitChange("README.txt", indexStatus = ' ', worktreeStatus = 'M'),
            GitChange("untracked.txt", indexStatus = '?', worktreeStatus = '?'),
        )
        f.reads.patch = """
            diff --git a/README.txt b/README.txt
            index 1111111..2222222 100644
            --- a/README.txt
            +++ b/README.txt
            @@ -1 +1,2 @@
             Synthetic baseline
            +Synthetic changed line
            diff --git a/untracked.txt b/untracked.txt
            new file mode 100644
            --- /dev/null
            +++ b/untracked.txt
            @@ -0,0 +1 @@
            +Synthetic untracked fixture file
        """.trimIndent()
        val tabs = HarnessTabStripState(listOf(HarnessChangesPage), HarnessChangesPage.id,
            initialConversation = PageId.Thread("source")).apply { toggleTabsHidden() }
        runSkikoComposeUiTest(size = Size(2200f, 1321f)) {
            setGitRouteContent(f, tabs) {
                HarnessApp(f.connection, connectionTransport = ConnectionTransport.Local, gitBackend = f.backend,
                    themeMode = HarnessThemeMode.Light)
            }
            waitUntil { onAllNodesWithTag("git-changes-file-README.txt").fetchSemanticsNodes().isNotEmpty() }
            val region = onNodeWithTag("harness-tab-main-region").fetchSemanticsNode().boundsInRoot
            val initialPane = onNodeWithTag("harness-split-right").fetchSemanticsNode().boundsInRoot
            runOnIdle { tabs.resizeSplit(tabs.splitFraction + (initialPane.width - 903f) / (region.width - 16f)) }
            settleGitLayout()
            onNodeWithTag("harness-tab-changes").assertIsSelected()
            val bounds = onNodeWithTag("harness-split-right").fetchSemanticsNode().boundsInRoot
            val header = onNodeWithTag("git-changes-header").fetchSemanticsNode().boundsInRoot
            val lane = onNodeWithTag("git-changes-files").fetchSemanticsNode().boundsInRoot
            val viewport = onNodeWithTag("git-diff-viewport").fetchSemanticsNode().boundsInRoot
            assertEquals(903f, bounds.width, 1f)
            assertEquals(48f, header.height, 1f)
            assertEquals(249f, lane.width, 1f)
            assertEquals(viewport.right + 1f, lane.left, 1f)
            assertEquals(bounds.bottom, viewport.bottom, 1f)
            onNodeWithText("未提交").assertExists()
            onNodeWithText("Synthetic baseline", substring = true, useUnmergedTree = true).assertExists()
            onNodeWithText("Synthetic changed line", substring = true, useUnmergedTree = true).assertExists()
            onNodeWithText("Synthetic untracked fixture file", substring = true, useUnmergedTree = true).assertExists()
            onNodeWithTag("git-diff-toolbar").assertDoesNotExist()
            System.getenv("HARNESS_CHANGES_POPULATED_PNG")?.let { path ->
                val output = File(path)
                check(!output.exists()) { "Choose a fresh workspace Changes capture path" }
                output.parentFile?.mkdirs()
                Image.makeFromBitmap(onNodeWithTag("harness-split-right").captureToImage().asSkiaBitmap()).use { image ->
                    output.writeBytes(requireNotNull(image.encodeToData(EncodedImageFormat.PNG)).bytes)
                }
            }
            onNodeWithTag("git-changes-source").assertExists()
            fun captureMenu(pathVariable: String, tag: String, parent: Boolean = false, expectedWidth: Int? = null) {
                val path = System.getenv(pathVariable) ?: return
                val popupItem = onNodeWithTag(tag).assertExists().assertIsDisplayed()
                val bitmap = (if (parent) popupItem.onParent() else popupItem).captureToImage()
                expectedWidth?.let { assertEquals(it, bitmap.width) }
                check(bitmap.width > 100 && bitmap.height > 50) {
                    "Captured popup $tag is unexpectedly small: ${bitmap.width}x${bitmap.height}"
                }
                val output = File(path)
                check(!output.exists()) { "Choose a fresh menu capture path for $pathVariable" }
                output.parentFile?.mkdirs()
                Image.makeFromBitmap(bitmap.asSkiaBitmap()).use { image ->
                    output.writeBytes(requireNotNull(image.encodeToData(EncodedImageFormat.PNG)).bytes)
                }
            }
            if (System.getenv("HARNESS_CHANGES_MENU_SOURCE_PNG") != null ||
                System.getenv("HARNESS_CHANGES_MENU_BRANCH_PNG") != null) {
                onNodeWithTag("git-changes-source").performClick()
                onNodeWithTag("git-changes-source-workingtree").assertIsSelected()
                assertEquals(28.5f, onNodeWithTag("git-changes-source-workingtree").fetchSemanticsNode().boundsInRoot.height, 0.5f)
                captureMenu("HARNESS_CHANGES_MENU_SOURCE_PNG", "git-changes-source-menu", expectedWidth = 202)
                if (System.getenv("HARNESS_CHANGES_MENU_BRANCH_PNG") != null) {
                    onNodeWithTag("git-changes-source-branch").performMouseInput { moveTo(center) }
                    waitUntil(timeoutMillis = 5_000) {
                        onAllNodesWithTag("git-changes-branch-menu").fetchSemanticsNodes(atLeastOneRootRequired = false).isNotEmpty()
                    }
                    captureMenu("HARNESS_CHANGES_MENU_BRANCH_PNG", "git-changes-branch-menu")
                }
                onNodeWithTag("git-changes-source").performClick()
            }
            onNodeWithTag("git-diff-options").performClick()
            onNodeWithTag("menu:load-full-files").assertExists().assertIsEnabled()
            onNodeWithTag("menu:rich-preview").assertExists().assertIsEnabled()
            onNodeWithTag("menu:word-diffs").assertExists().assertIsSelected()
            onNodeWithTag("menu:hide-whitespace").assertExists().assertIsEnabled()
            onNodeWithTag("menu:hide-imports").assertExists().assertIsEnabled()
            assertEquals(28.5f, onNodeWithTag("menu:word-diffs").fetchSemanticsNode().boundsInRoot.height, 0.5f)
            captureMenu("HARNESS_CHANGES_MENU_OPTIONS_PNG", "menu:rich-preview", parent = true)
            onNodeWithTag("menu:copy-git-apply").performClick()
            onNodeWithText("已将 git apply 命令复制到剪贴板").assertExists()
            onNodeWithTag("git-changes-file-jump").performClick()
            onNodeWithTag("git-changes-jump-search").assertIsFocused()
            assertEquals(28.5f, onNodeWithTag("git-changes-jump-README.txt").fetchSemanticsNode().boundsInRoot.height, 0.5f)
            captureMenu("HARNESS_CHANGES_MENU_JUMP_PNG", "git-changes-file-jump-menu", expectedWidth = 360)
            val jumpSearchBounds = onNodeWithTag("git-changes-jump-search").fetchSemanticsNode().boundsInRoot
            assertEquals(316f, jumpSearchBounds.width, 1f)
            assertEquals(19f, jumpSearchBounds.height, 1f)
            onNodeWithTag("git-changes-jump-search").performTextInput("README")
            onNodeWithTag("git-changes-jump-README.txt").assertExists()
            onNodeWithTag("git-changes-jump-untracked.txt").assertDoesNotExist()
            onNodeWithTag("git-changes-jump-search").performTextClearance()
            onNodeWithTag("git-changes-jump-search").performTextInput("no-such-file")
            onNodeWithTag("git-changes-jump-empty").assertExists()
            onNodeWithTag("git-changes-jump-README.txt").assertDoesNotExist()
            onNodeWithTag("git-changes-jump-search").performTextClearance()
            onNodeWithTag("git-changes-jump-README.txt").assertExists()
            onNodeWithTag("git-changes-jump-untracked.txt").assertExists()
            onNodeWithTag("git-changes-jump-search").performKeyInput {
                keyDown(Key.DirectionDown); keyUp(Key.DirectionDown)
            }
            onNodeWithTag("git-changes-jump-untracked.txt").assertIsFocused()
            onNodeWithTag("git-changes-jump-untracked.txt").performKeyInput {
                keyDown(Key.DirectionUp); keyUp(Key.DirectionUp)
            }
            onNodeWithTag("git-changes-jump-README.txt").assertIsFocused()
            onNodeWithTag("git-changes-jump-search").performClick().assertIsFocused()
            onNodeWithTag("git-changes-jump-search").performTextInput("untracked")
            onNodeWithTag("git-changes-jump-search").assertIsFocused()
            onNodeWithTag("git-changes-jump-untracked.txt").assertExists()
            onNodeWithTag("git-changes-jump-README.txt").assertDoesNotExist()
            onNodeWithTag("git-changes-jump-search").performKeyInput {
                keyDown(Key.Spacebar); keyUp(Key.Spacebar)
            }
            onNodeWithTag("git-changes-file-jump-menu").assertExists()
            onNodeWithTag("git-changes-jump-search").assertIsFocused()
            onNodeWithTag("git-changes-jump-untracked.txt").assertExists()
            onNodeWithTag("git-changes-jump-search").performTextInput(" ")
            onNodeWithTag("git-changes-jump-search").assertTextEquals("untracked ")
            onNodeWithTag("git-changes-jump-search").performTextClearance()
            onNodeWithTag("git-changes-jump-search").performTextInput("untracked")
            onNodeWithTag("git-changes-jump-search").performKeyInput {
                keyDown(Key.MoveHome); keyUp(Key.MoveHome)
            }
            onNodeWithTag("git-changes-jump-search").performTextInput("prefix-")
            onNodeWithTag("git-changes-jump-search").assertTextEquals("prefix-untracked")
            onNodeWithTag("git-changes-jump-search").performKeyInput {
                keyDown(Key.MoveEnd); keyUp(Key.MoveEnd)
            }
            onNodeWithTag("git-changes-jump-search").performTextInput("-suffix")
            onNodeWithTag("git-changes-jump-search").assertTextEquals("prefix-untracked-suffix")
            onNodeWithTag("git-changes-jump-search").performTextClearance()
            onNodeWithTag("git-changes-jump-search").performTextInput("untracked")
            onNodeWithTag("git-changes-jump-search").assertIsFocused()
            onNodeWithTag("git-changes-jump-README.txt").assertDoesNotExist()
            onNodeWithTag("git-changes-jump-search").performKeyInput {
                keyDown(Key.DirectionDown); keyUp(Key.DirectionDown)
            }
            onNodeWithTag("git-changes-jump-untracked.txt").assertIsFocused()
            onNodeWithTag("git-changes-jump-untracked.txt").performKeyInput {
                keyDown(Key.Enter); keyUp(Key.Enter)
            }
            onNodeWithTag("git-changes-file-untracked.txt").assertIsSelected()
            onNodeWithTag("git-changes-file-jump").performClick()
            onNodeWithTag("git-changes-jump-search").assertIsFocused()
            onNodeWithTag("git-changes-jump-README.txt").assertExists()
            onNodeWithTag("git-changes-jump-untracked.txt").assertExists()
            onNodeWithTag("git-changes-jump-search").performKeyInput {
                keyDown(Key.Escape); keyUp(Key.Escape)
            }
            onNodeWithTag("git-changes-file-jump-menu").assertDoesNotExist()
            onNodeWithTag("git-changes-file-jump").performClick()
            onNodeWithTag("git-changes-jump-search").assertIsFocused()
            onNodeWithTag("git-changes-jump-README.txt").assertExists()
            onNodeWithTag("git-changes-jump-untracked.txt").assertExists()
            onNodeWithTag("git-changes-jump-untracked.txt").performClick()
            onNodeWithTag("git-changes-file-untracked.txt").assertIsSelected()
            onNodeWithTag("git-changes-file-untracked.txt").performClick().assertIsSelected()
            settleGitLayout()
            onNodeWithTag("git-changes-file-untracked.txt").assertIsSelected()
            onNodeWithTag("git-changes-file-README.txt").assertIsNotSelected()
            onNodeWithTag("git-diff-search-toggle").performClick()
            onNodeWithTag("git-diff-search").assertExists()
            onNodeWithTag("git-diff-search-close").performClick()
            onNodeWithTag("git-diff-search").assertDoesNotExist()
            onNodeWithTag("git-diff-search-toggle").performClick()
            onNodeWithTag("git-diff-search").assertExists()
            onNodeWithTag("git-diff-search-toggle").performClick()
            onNodeWithTag("git-changes-file-filter").performTextInput("untracked")
            onNodeWithTag("git-changes-file-README.txt").assertDoesNotExist()
            onNodeWithTag("git-changes-file-untracked.txt").assertExists()
            // File-tree filtering must not remove files or replace the patch document.
            onNodeWithText("Synthetic changed line", substring = true, useUnmergedTree = true).assertExists()
            onNodeWithTag("git-changes-file-filter").performTextClearance()
            onNodeWithTag("git-changes-file-README.txt").assertExists()
            onNodeWithTag("git-changes-file-visibility").performClick()
            onNodeWithTag("git-changes-files").assertDoesNotExist()
            onNodeWithTag("git-changes-file-visibility").performClick()
            onNodeWithTag("git-changes-files").assertExists()
            onNodeWithTag("git-diff-collapse-all").performClick()
            onAllNodesWithTag("git-diff-file-patch").assertCountEquals(0)
            onNodeWithTag("git-changes-file-untracked.txt").performClick().assertIsSelected()
            onAllNodesWithTag("git-diff-file-patch").assertCountEquals(1)
            onAllNodesWithTag("git-diff-file").get(1).performClick()
            onAllNodesWithTag("git-diff-file-patch").assertCountEquals(0)
            onNodeWithTag("git-changes-file-untracked.txt").performClick().assertIsSelected()
            onAllNodesWithTag("git-diff-file-patch").assertCountEquals(1)
            onNodeWithTag("git-changes-file-untracked.txt").performClick().assertIsSelected()
            settleGitLayout()
            onNodeWithTag("git-changes-file-untracked.txt").assertIsSelected()
            onAllNodesWithTag("git-diff-file-patch").assertCountEquals(1)
            assertEquals(PageId.Thread("source"), tabs.conversationPage)
        }
    }

    @Test
    fun workspaceChangesToolbarWorksInNarrowDarkPaneAtDoubleDensity() {
        val f = GitRouteFixture()
        f.reads.changes = listOf(GitChange("README.txt", indexStatus = ' ', worktreeStatus = 'M'))
        f.reads.patch = """
            diff --git a/README.txt b/README.txt
            --- a/README.txt
            +++ b/README.txt
            @@ -1 +1 @@
            -Synthetic baseline
            +Synthetic changed line
        """.trimIndent()
        val tabs = HarnessTabStripState(listOf(HarnessChangesPage), HarnessChangesPage.id,
            initialConversation = PageId.Thread("source")).apply { toggleTabsHidden() }
        runSkikoComposeUiTest(size = Size(3200f, 1600f), density = Density(2f)) {
            setGitRouteContent(f, tabs) {
                HarnessApp(f.connection, connectionTransport = ConnectionTransport.Local, gitBackend = f.backend,
                    themeMode = HarnessThemeMode.Dark)
            }
            waitUntil { onAllNodesWithTag("git-changes-file-README.txt").fetchSemanticsNodes().isNotEmpty() }
            val region = onNodeWithTag("harness-tab-main-region").fetchSemanticsNode().boundsInRoot
            val pane = onNodeWithTag("harness-split-right")
            val initialWidth = pane.fetchSemanticsNode().boundsInRoot.width
            runOnIdle { tabs.resizeSplit(tabs.splitFraction + (initialWidth - 800f) / (region.width - 32f)) }
            settleGitLayout()
            val header = onNodeWithTag("git-changes-header").fetchSemanticsNode().boundsInRoot
            assertEquals(800f, header.width, 2f)
            assertEquals(96f, header.height, 1f)
            var previousRight = header.left
            for ((tag, width) in listOf("git-changes-source" to null, "git-diff-search-toggle" to 56f,
                "git-diff-options" to 56f, "git-changes-file-jump" to 56f, "git-changes-refresh" to 56f,
                "git-changes-auto-wrap" to 56f, "git-diff-collapse-all" to 56f, "git-diff-layout-toggle" to null,
                "git-changes-file-visibility" to null)) {
                val button = onNodeWithTag(tag).assertIsDisplayed().fetchSemanticsNode().boundsInRoot
                if (width != null) assertEquals(width, button.width, 1f, "$tag clipped")
                assertTrue(button.left >= previousRight && button.right <= header.right, "$tag out of order or clipped")
                previousRight = button.right
            }
            val capsule = onNodeWithTag("git-changes-toolbar-capsule").assertIsDisplayed()
                .fetchSemanticsNode().boundsInRoot
            for (tag in listOf("git-diff-options", "git-changes-file-jump", "git-changes-refresh",
                "git-changes-auto-wrap", "git-diff-collapse-all", "git-diff-layout-toggle")) {
                val button = onNodeWithTag(tag).fetchSemanticsNode().boundsInRoot
                assertTrue(button.left >= capsule.left && button.right <= capsule.right &&
                    button.top >= capsule.top && button.bottom <= capsule.bottom,
                    "$tag click bounds $button outside capsule $capsule")
            }
            System.getenv("HARNESS_CHANGES_DARK_NARROW_PNG")?.let { path ->
                val output = File(path)
                check(!output.exists()) { "Choose a fresh narrow workspace Changes capture path" }
                Image.makeFromBitmap(pane.captureToImage().asSkiaBitmap()).use { image ->
                    output.writeBytes(requireNotNull(image.encodeToData(EncodedImageFormat.PNG)).bytes)
                }
            }
            val layout = onNodeWithTag("git-diff-layout-toggle")
            onNodeWithTag("git-diff-split").assertDoesNotExist()
            clickGitNode(layout)
            onNodeWithTag("git-diff-split").assertIsDisplayed()
            clickGitNode(layout)
            onNodeWithTag("git-diff-split").assertDoesNotExist()
            onNodeWithText("Synthetic changed line", substring = true, useUnmergedTree = true).assertExists()
        }
    }

    @Test
    fun workspaceChangesWithoutThreadDoesNotBorrowInitialRepository() {
        val f = GitRouteFixture()
        f.reads.changes = listOf(GitChange("src/should-not-appear.kt", indexStatus = ' ', worktreeStatus = 'M'))
        val tabs = HarnessTabStripState(listOf(HarnessNewTabPage), HarnessNewTabPage.id,
            initialConversation = PageId.Home).apply { toggleTabsHidden() }
        runSkikoComposeUiTest(size = Size(1600f, 1000f)) {
            setGitRouteContent(f, tabs) {
                HarnessApp(f.connection, connectionTransport = ConnectionTransport.Local, gitBackend = f.backend,
                    gitInitialCwd = GitWorktreesPageFixture.root)
            }
            waitUntil { onAllNodesWithTag("new-tab-tool-changes").fetchSemanticsNodes().isNotEmpty() }
            clickGitNode(onNodeWithTag("new-tab-tool-changes"))
            onNodeWithTag("harness-tab-changes").assertIsSelected()
            onNodeWithTag("git-changes-panel").assertIsDisplayed()
            onNodeWithTag("git-changes-error").assertIsDisplayed()
            onNodeWithTag("git-changes-file-src/should-not-appear.kt").assertDoesNotExist()
            onNodeWithTag("git-changes-filter").assertDoesNotExist()
        }
    }

    @Test
    fun workspaceChangesFollowsThreadCwdAndClearsImmediatelyAcrossOwnerAndHostFences() {
        val f = GitRouteFixture()
        f.reads.changes = listOf(GitChange("src/first.kt", indexStatus = ' ', worktreeStatus = 'M'))
        val tabs = HarnessTabStripState(listOf(HarnessChangesPage), HarnessChangesPage.id,
            initialConversation = PageId.Thread("source")).apply { toggleTabsHidden() }
        var connection: Connection? by mutableStateOf(f.connection)
        runSkikoComposeUiTest(size = Size(1600f, 1000f)) {
            setGitRouteContent(f, tabs) {
                HarnessApp(connection, connectionTransport = ConnectionTransport.Local, gitBackend = f.backend)
            }
            waitUntil { onAllNodesWithTag("git-changes-file-src/first.kt").fetchSemanticsNodes().isNotEmpty() }
            clickGitNode(onNodeWithTag("git-diff-options"))
            val refresh = requireNotNull(onNodeWithTag("git-changes-refresh").fetchSemanticsNode()
                .config[SemanticsActions.OnClick].action)
            clickGitNode(onNodeWithTag("git-diff-options"))
            val gate = CompletableDeferred<Unit>()
            runOnIdle {
                f.reads.discoveryGate = gate
                f.reads.changes = listOf(GitChange("src/second.kt", indexStatus = ' ', worktreeStatus = 'M'))
                tabs.selectConversation(PageId.Thread("long-directory"))
            }
            waitUntil { f.reads.discoveries.any { it.second == GitWorktreesPageFixture.longRoot } }
            onNodeWithTag("harness-tab-changes").assertIsSelected()
            onNodeWithTag("git-changes-file-src/first.kt").assertDoesNotExist()
            onNodeWithTag("git-changes-file-src/second.kt").assertDoesNotExist()
            invokeRetainedSemanticsAction(refresh)
            runOnIdle { f.reads.discoveryGate = null; gate.complete(Unit) }
            waitUntil { onAllNodesWithTag("git-changes-file-src/second.kt").fetchSemanticsNodes().isNotEmpty() }
            onNodeWithTag("git-changes-file-src/first.kt").assertDoesNotExist()
            runOnIdle { tabs.selectConversation(PageId.Home) }
            waitUntil { onAllNodesWithTag("git-changes-error").fetchSemanticsNodes().isNotEmpty() }
            onNodeWithTag("git-changes-file-src/second.kt").assertDoesNotExist()
            assertEquals(1, tabs.tabs.size)
            runOnIdle { connection = null }
            waitUntil { onAllNodesWithTag("git-changes-error").fetchSemanticsNodes().isNotEmpty() }
            val discoveries = f.reads.discoveries.size
            invokeRetainedSemanticsAction(refresh)
            onNodeWithTag("git-changes-file-src/first.kt").assertDoesNotExist()
            onNodeWithTag("git-changes-file-src/second.kt").assertDoesNotExist()
            assertEquals(discoveries, f.reads.discoveries.size)
        }
    }

    @Test
    fun transcriptRevealOpensOwnedChangesAndRetainedActionCannotCrossThreadOwner() {
        val f = GitRouteFixture()
        val root = GitWorktreesPageFixture.root
        val allowed = "$root/src/allowed.kt"
        val relative = "src/relative.kt"
        val traversal = "$root/../outside.kt"
        val outside = "${GitWorktreesPageFixture.longRoot}/outside.kt"
        val patch = """
            diff --git a/src/allowed.kt b/src/allowed.kt
            --- a/src/allowed.kt
            +++ b/src/allowed.kt
            @@ -1 +1 @@
            -old
            +new
        """.trimIndent()
        f.sessionHistory["source"] = listOf(Message(
            id = "assistant-source", role = MessageRole.ASSISTANT,
            content = listOf(
                FileChangeContent(allowed, FileChangeKind.MODIFIED, 1, 1, patch),
                FileChangeContent(relative, FileChangeKind.MODIFIED, 1, 1, patch),
                FileChangeContent(traversal, FileChangeKind.MODIFIED, 1, 1, patch),
                FileChangeContent(outside, FileChangeKind.MODIFIED, 1, 1, patch),
            ), source = ModelMessageSource("fixture", "synthetic"),
        ))
        f.sessionHistory["second"] = listOf(Message(
            id = "assistant-second", role = MessageRole.ASSISTANT,
            content = listOf(FileChangeContent("${GitWorktreesPageFixture.longRoot}/src/other.kt",
                FileChangeKind.MODIFIED, 1, 0, patch)), source = ModelMessageSource("fixture", "synthetic"),
        ))
        f.reads.changes = listOf(GitChange("src/allowed.kt", indexStatus = 'M', worktreeStatus = ' '))
        f.reads.patch = patch
        val tabs = HarnessTabStripState(emptyList(), initialActive = "", initialConversation = PageId.Thread("source"))
        runSkikoComposeUiTest(size = Size(1200f, 900f)) {
            setGitRouteContent(f, tabs) {
                HarnessApp(f.connection, initialDestination = HarnessDestination.Harness,
                    connectionTransport = ConnectionTransport.Local, gitBackend = f.backend,
                    gitInitialCwd = root)
            }
            waitUntil { onAllNodesWithTag("message:assistant-source:content:0:file:$allowed").fetchSemanticsNodes().isNotEmpty() }
            listOf(relative, traversal, outside).forEachIndexed { index, path ->
                clickGitNode(onNodeWithTag("message:assistant-source:content:0:file:$path"))
                onNodeWithTag("message:assistant-source:content:0:open:$path").assertDoesNotExist()
            }
            clickGitNode(onNodeWithTag("message:assistant-source:content:0:file:$allowed"))
            val oldAction = requireNotNull(onNodeWithTag("message:assistant-source:content:0:open:$allowed")
                .fetchSemanticsNode().config[SemanticsActions.OnClick].action)
            clickGitNode(onNodeWithTag("message:assistant-source:content:0:open:$allowed"))
            waitUntil { onAllNodesWithTag("git-changes-panel").fetchSemanticsNodes().isNotEmpty() }
            onNodeWithTag("harness-tab-changes").assertIsDisplayed().assertIsSelected()
            assertEquals(HarnessChangesPage.id, tabs.activeId)
            assertEquals(PageId.Changes, tabs.activeTab?.page)
            waitUntil { onAllNodesWithTag("git-diff-file-title", useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty() }
            val revealedTitle = onNodeWithTag("git-diff-file-title", useUnmergedTree = true)
                .fetchSemanticsNode().config[SemanticsProperties.Text].joinToString { it.text }
            assertTrue(revealedTitle.contains("src/allowed.kt"), "the workspace Changes tab must reveal the authorized file: $revealedTitle")
            assertTrue(f.reads.diffReads.any { it.first.root == root && it.second.source == GitDiffSource.Index },
                "the authorized reveal must read the selected staged file through this thread's repository")

            runOnIdle { tabs.selectConversation(PageId.Thread("second")) }
            waitUntil { f.reads.discoveries.any { it.second == GitWorktreesPageFixture.longRoot } }
            waitUntil { onAllNodesWithTag("message:assistant-second:content:0:file:${GitWorktreesPageFixture.longRoot}/src/other.kt")
                .fetchSemanticsNodes().isNotEmpty() }
            val readsBeforeStaleClick = f.reads.diffReads.size
            invokeRetainedSemanticsAction(oldAction)
            onNodeWithTag("git-changes-panel").assertIsDisplayed()
            onNodeWithTag("git-diff-file-title", useUnmergedTree = true).assertDoesNotExist()
            assertEquals("changes", tabs.activeId, "the existing workspace Changes tab remains selected")
            assertEquals(readsBeforeStaleClick, f.reads.diffReads.size,
                "a retained callback from the old panel owner must not read or reveal into the next thread")
        }
    }

    private fun ComposeUiTest.setGitRouteContent(
        f: GitRouteFixture,
        tabStrip: HarnessTabStripState? = null,
        content: @Composable () -> Unit,
    ) {
        setContent {
            val shortcuts = remember { ShortcutsRepository(MemoryShortcutsStore(), ShortcutPlatform.Windows) }
            val mainRegion = tabStrip?.let {
                rememberHarnessTabMainRegion(it, remember { HarnessTabDragState() }, paneHeaders = true)
            }
            CompositionLocalProvider(LocalGitSelectEventObserver provides f.selectObserver,
                LocalShortcutsRepository provides shortcuts, LocalHarnessTabStrip provides tabStrip,
                LocalHarnessMainRegion provides mainRegion) {
                // Observe the complete app hit path without consuming or replacing any input.
                Box(Modifier.fillMaxSize().pointerInput(f) {
                    f.events.add("app-probe-start")
                    try {
                        awaitPointerEventScope {
                            while (true) {
                                val initial = awaitPointerEvent(PointerEventPass.Initial)
                                if (initial.type == PointerEventType.Press || initial.type == PointerEventType.Release ||
                                    initial.type == PointerEventType.Scroll) {
                                    f.events.add("app-initial type=${initial.type}, changes=${initial.changes.map {
                                        "${it.id}:position=${it.position}, pressed=${it.pressed}, previous=${it.previousPressed}, consumed=${it.isConsumed}"
                                    }}")
                                    val final = awaitPointerEvent(PointerEventPass.Final)
                                    f.events.add("app-final type=${final.type}, changes=${final.changes.map {
                                        "${it.id}:position=${it.position}, pressed=${it.pressed}, previous=${it.previousPressed}, consumed=${it.isConsumed}"
                                    }}")
                                }
                            }
                        }
                    } finally { f.events.add("app-probe-stop") }
                }) { content() }
            }
        }
    }
    private fun ComposeUiTest.enterGitPreferences() {
        clickGitNode(onNodeWithTag("settings-row-git").assertIsDisplayed())
        // The scrollable Settings frame can retain its last position after visiting repository operations.
        onNodeWithTag("settings:git:preferences").performScrollTo().assertIsDisplayed()
    }
    private fun ComposeUiTest.enterWorktrees() {
        clickGitNode(onNodeWithTag("settings-row-worktrees").assertIsDisplayed())
        awaitRepository(GitWorktreesPageFixture.root)
        awaitEnabledPicker()
        onNodeWithTag("settings-content-worktrees").assertIsDisplayed()
        onNodeWithTag("navigator-scrim").assertDoesNotExist()
        onNodeWithTag("navigator-overlay").assertDoesNotExist()
    }
    private fun ComposeUiTest.awaitRepository(root: String) {
        waitUntil(timeoutMillis = 10_000) {
            onAllNodes(hasTestTag("git-repository-root") and hasText(root)).fetchSemanticsNodes().isNotEmpty()
        }
        onNodeWithTag("git-repository-root").assertTextEquals(root)
    }
    private fun ComposeUiTest.retainClearOption(f: GitRouteFixture): () -> Boolean {
        openDirectoryMenu(f)
        val clear = requireNotNull(onNodeWithTag("menu:0").fetchSemanticsNode().config[SemanticsActions.OnClick].action)
        // Dismiss with a real option click, retaining only the platform callback for the fence check.
        val selected = onNodeWithTag("git-session-cwd").fetchSemanticsNode().config[androidx.compose.ui.semantics.SemanticsProperties.StateDescription]
        clickGitNode(scrollGitNodeIntoView(directoryOption(selected)))
        return clear
    }
    private fun ComposeUiTest.openDirectoryMenu(f: GitRouteFixture) {
        // Distinguish service completion from popup/matcher failure without changing the deadline.
        try {
            waitUntil(conditionDescription = "fixture session list returned or failed", timeoutMillis = 10_000) {
                val result = f.sessionListResult.get()
                result.cwds != null || result.failure != null
            }
        } catch (timeout: ComposeTimeoutException) {
            throw AssertionError("Session list precondition: ${f.sessionListResult.get()}").apply { initCause(timeout) }
        }
        val listed = f.sessionListResult.get()
        listed.failure?.let { failure ->
            throw AssertionError("Fixture session list failed after ${listed.attempts} attempt(s)").apply { initCause(failure) }
        }
        assertEquals(listOf(GitWorktreesPageFixture.root, GitWorktreesPageFixture.longRoot), listed.cwds,
            "The production binding must consume the fixture session list")
        settleGitLayout()
        awaitEnabledPicker()
        val shellBefore = directoryMenuEvidence()
        f.events.add("menu-click-begin shell={$shellBefore}")
        val pointerEvidence = clickGitNode(scrollGitNodeIntoView(onNodeWithTag("git-session-cwd")))
        f.events.add("menu-click-end")
        try {
            waitUntil(conditionDescription = "mouse-opened directory menu contains the long cwd option", timeoutMillis = 10_000) {
                onAllNodes(directoryOptionMatcher(GitWorktreesPageFixture.longRoot))
                    .fetchSemanticsNodes().isNotEmpty()
            }
        } catch (timeout: ComposeTimeoutException) {
            throw AssertionError("Directory menu precondition after real mouse click; list=${f.sessionListResult.get()}; " +
                "pointer=$pointerEvidence; " +
                "events=${f.events.snapshot()}; " +
                runCatching { directoryMenuEvidence() }.getOrElse { "Menu evidence unavailable: $it" })
                .apply { initCause(timeout) }
        }
    }
    private fun ComposeUiTest.directoryMenuEvidence(): String {
        // Only this anchor, popup, options, and potential shell interceptors; no whole-tree dump.
        val tags = listOf("git-session-cwd", "git-session-cwd-menu", "menu:0", "menu:1", "menu:2", "menu:3",
            "navigator-overlay", "navigator-scrim", "thread-panel-overlay", "thread-panel-scrim",
            "account-menu", "account-menu-scrim", "explore-menu", "explore-menu-scrim")
        val targeted = tags.map(::hasTestTag).reduce { a, b -> a or b } or hasText(GitWorktreesPageFixture.longRoot)
        return listOf(false, true).joinToString("; ") { unmerged ->
            val nodes = onAllNodes(targeted, useUnmergedTree = unmerged).fetchSemanticsNodes()
            "unmerged=$unmerged " + nodes.joinToString { node ->
                val config = node.config
                val root = generateSequence(node) { it.parent }.last()
                "node=${node.id}, root=${root.id}, tag=${config.getOrNull(androidx.compose.ui.semantics.SemanticsProperties.TestTag)}, " +
                    "text=${config.getOrNull(androidx.compose.ui.semantics.SemanticsProperties.Text)}, " +
                    "click=${config.contains(SemanticsActions.OnClick)}, " +
                    "disabled=${config.contains(androidx.compose.ui.semantics.SemanticsProperties.Disabled)}, " +
                    "bounds=${node.boundsInRoot}"
            }
        }
    }
    private fun directoryOptionMatcher(cwd: String) = hasText(cwd) and hasClickAction() and !hasTestTag("git-session-cwd") and
        hasAnyAncestor(hasTestTag("git-session-cwd-menu"))
    private fun ComposeUiTest.directoryOption(cwd: String) = onNode(directoryOptionMatcher(cwd))
    private fun ComposeUiTest.assertSelectedDirectory(cwd: String) {
        onNodeWithTag("git-session-cwd").assert(SemanticsMatcher.expectValue(
            androidx.compose.ui.semantics.SemanticsProperties.StateDescription, cwd))
    }
    /**
     * A retained Compose OnClick action belongs to a disposed popup node. Current Compose Desktop
     * tries to play the click sound before running that action and throws while the node is detached;
     * accept only that framework-level failure, then let the state assertions below verify the callback
     * did not reach the Git controller.
     */
    private fun ComposeUiTest.invokeRetainedSemanticsAction(action: () -> Boolean) {
        runOnIdle {
            val failure = runCatching { action() }.exceptionOrNull()
            if (failure != null) {
                assertTrue(
                    failure is IllegalStateException &&
                        failure.message?.contains("Modifier node is not currently attached") == true,
                    "Unexpected retained semantics callback failure: ${failure::class.simpleName}: ${failure.message}",
                )
            }
        }
        waitForIdle()
    }

    private fun ComposeUiTest.awaitDisabledPicker() = waitUntil {
        onAllNodes(hasTestTag("git-session-cwd") and isNotEnabled()).fetchSemanticsNodes().isNotEmpty()
    }
    private fun ComposeUiTest.awaitEnabledPicker() = waitUntil(timeoutMillis = 10_000) {
        onAllNodes(hasTestTag("git-session-cwd") and isEnabled()).fetchSemanticsNodes().isNotEmpty()
    }
    private fun ComposeUiTest.assertDisabledPickerRejectsMouse() {
        clickGitNode(scrollGitNodeIntoView(onNodeWithTag("git-session-cwd")).assertIsNotEnabled())
        onNodeWithTag("git-session-cwd-menu").assertDoesNotExist()
    }
    private enum class Mutation { Checkout, Create, Commit }
}

/** Bounded, ordered evidence only; never observable Compose state or an input/controller mutation. */
private class GitRouteEvents {
    private val entries = ArrayDeque<String>()
    private var sequence = 0L
    @Synchronized fun add(detail: String) {
        if (entries.size == 256) entries.removeFirst()
        entries.addLast("${++sequence}: $detail")
    }
    @Synchronized fun snapshot(): String = entries.joinToString(" | ")
}

private data class SessionListResult(
    val attempts: Int = 0,
    val cwds: List<String?>? = null,
    val failure: Throwable? = null,
)

private class GitRouteFixture {
    val events = GitRouteEvents()
    val selectObserver: (GitSelectEvent) -> Unit = { event ->
        events.add("tag=${event.tag}, instance=${System.identityHashCode(event.instance)}, kind=${event.kind}, " +
            "enabled=${event.enabled}, expanded=${event.expanded}, ${event.detail}")
    }
    val reads = GitWorktreesPageAdapter()
    val backend = GitRouteCommitAdapter(reads)
    private val gateway = ApiGateway()
    val connection: Connection
    val sessionHistory = mutableMapOf<String, List<Message>>()
    var sessionListResult = AtomicReference(SessionListResult())
        private set
    init {
        runBlocking {
            gateway.register(HostDescribeEndpoint) {
                ApiResult(ApiResult.SUCCESS_CODE, data = HostDescription(ProtocolVersion.Current,
                    GitWorktreesPageFixture.binding.hostId, "Git route fixture"))
            }
        }
        connection = newConnection()
    }
    fun newConnection(): Connection {
        val result = AtomicReference(SessionListResult())
        sessionListResult = result
        val local = LocalConnection(gateway)
        return object : Connection by local {
            override val session: SessionApi = object : SessionApi by local.session {
                override suspend fun list(): List<SessionSummary> {
                    result.updateAndGet { SessionListResult(attempts = it.attempts + 1) }
                    return try {
                        buildList {
                            add(SessionSummary(SessionId("source"), 1L, GitWorktreesPageFixture.root))
                            add(SessionSummary(SessionId("long-directory"), 2L, GitWorktreesPageFixture.longRoot))
                            if (sessionHistory.containsKey("second")) {
                                add(SessionSummary(SessionId("second"), 3L, GitWorktreesPageFixture.longRoot))
                            }
                        }.also { sessions -> result.updateAndGet { it.copy(cwds = sessions.map { session -> session.cwd }) } }
                    } catch (failure: Throwable) {
                        result.updateAndGet { it.copy(failure = failure) }
                        throw failure
                    }
                }
                override suspend fun history(id: SessionId): List<Message> = sessionHistory[id.value].orEmpty()
            }
        }
    }
}

private class GitRouteCommitAdapter(private val reads: GitWorktreesPageAdapter) :
    GitBackend by reads, GitBranchSwitcher by reads, GitWorktreeCreator by reads, GitCommitter {
    var commitGate: CompletableDeferred<Unit>? = null
    val commits = mutableListOf<GitCommitRequest>()
    override fun canCommit(binding: GitBinding) = binding.access == GitAccess.LocalReadOnly
    override suspend fun readCommitSnapshot(repository: GitRepository): GitCommitSnapshot {
        val status = reads.status(repository)
        return GitCommitSnapshot(repository, status, "c".repeat(64), status.stagedCount)
    }
    override suspend fun commit(repository: GitRepository, request: GitCommitRequest): GitCommitResult {
        commits += request
        commitGate?.await()
        return GitCommitResult.Rejected(GitFailure(GitFailureKind.CommandFailed, "Controlled commit rejection"))
    }
}
