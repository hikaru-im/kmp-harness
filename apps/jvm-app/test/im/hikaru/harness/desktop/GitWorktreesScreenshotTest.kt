@file:OptIn(androidx.compose.ui.ExperimentalComposeUiApi::class)

package im.hikaru.harness.desktop

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asSkiaBitmap
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.*
import androidx.compose.ui.test.v2.runSkikoComposeUiTest
import im.hikaru.harness.client.git.*
import im.hikaru.harness.ui.foundation.HarnessColors
import im.hikaru.harness.ui.foundation.HarnessDarkColors
import im.hikaru.harness.ui.foundation.HarnessLightColors
import im.hikaru.harness.ui.foundation.HarnessTheme
import im.hikaru.harness.ui.foundation.HarnessThemeMode
import im.hikaru.harness.ui.foundation.HarnessTokens
import java.io.File
import javax.imageio.ImageIO
import kotlinx.coroutines.CompletableDeferred
import org.jetbrains.skia.EncodedImageFormat
import org.jetbrains.skia.Image
import kotlin.test.*

/**
 * Production pages + real controllers, staged through test adapter gates/calls only. No reflection,
 * state injection, real Git invocation, native title bar or shell. Density-1 viewport PNGs cover
 * light/dark x 1440x900/600x800; assertions check geometry and action availability, not pixel parity.
 * Tests intentionally require explicit parent execution; capture location can be overridden by env.
 */
@OptIn(ExperimentalTestApi::class)
class GitWorktreesScreenshotTest {
    @Test fun captureOrdinaryWorktreeReadStates() = capture(listOf(Case.WorktreesUnselected, Case.WorktreesLoading,
        Case.WorktreesEmpty, Case.WorktreesError, Case.WorktreesRemote, Case.WorktreesLongReady, Case.NoManagedService))

    @Test fun captureManagedReadStatesAndOwnershipVariants() = capture(listOf(Case.ManagedLoading, Case.ManagedEmpty,
        Case.ManagedError, Case.ManagedUnavailable, Case.ManagedVariants))

    @Test fun captureManagedStaleLoadingErrorAndUnavailable() = capture(listOf(Case.ManagedStaleLoading,
        Case.ManagedStaleError, Case.ManagedStaleUnavailable))

    @Test fun captureCreationBusyFailedUnknownAndCreatedReceipt() = capture(listOf(Case.CreateBusy, Case.CreatePathExists,
        Case.CreateNeedsRescan, Case.CreateSuccess))

    private fun capture(cases: List<Case>) {
        val directory = captureDirectory()
        for (case in cases) for ((width, height) in listOf(1440 to 900, 600 to 800)) {
            for ((themeSlug, theme) in listOf("light" to HarnessThemeMode.Light, "dark" to HarnessThemeMode.Dark)) {
                val f = GitWorktreesPageFixture(select = false)
                val gate = CompletableDeferred<Unit>()
                try {
                    configure(case, f, gate)
                    runSkikoComposeUiTest(size = Size(width.toFloat(), height.toFloat())) {
                        setContent {
                            HarnessTheme(themeMode = theme) {
                                Box(Modifier.fillMaxSize().background(HarnessTokens.Colors.Canvas).testTag(viewportTag)) {
                                    WorktreesPage(f.git, managedController = if (case == Case.NoManagedService) null else f.managed)
                                }
                            }
                        }
                        if (case !in listOf(Case.WorktreesUnselected, Case.WorktreesLoading,
                                Case.WorktreesRemote, Case.NoManagedService)) {
                            val expected = when (case) {
                                Case.ManagedLoading -> ManagedWorktreePhase.Loading
                                Case.ManagedError -> ManagedWorktreePhase.Error
                                Case.ManagedUnavailable -> ManagedWorktreePhase.Unavailable
                                else -> ManagedWorktreePhase.Ready
                            }
                            waitUntil { f.managed.state.value.phase == expected }
                        }
                        val prefix = "${case.slug}-$themeSlug-${width}x$height"
                        fun save(suffix: String, scrollTarget: String = "current offsets; see scrollContainers") {
                            settleGitLayout()
                            val file = File(directory, "$prefix-$suffix.png")
                            writeBitmap(file, onNodeWithTag(viewportTag).captureToImage(), width, height)
                            writeGitCaptureManifest(file, case.slug, themeSlug, width, height, width, height,
                                viewportTag, scrollTarget, f.git.state.value, f.managed.state.value,
                                managedServicePresent = case != Case.NoManagedService)
                        }
                        fun focus(tag: String, suffix: String = "focused-viewport", index: Int = 0) {
                            val listTag = when (tag) {
                                "git-worktree-path", "git-worktree-branch", "git-worktree-select" -> "git-worktrees-list"
                                "managed-ownership", "managed-worktree-path", "managed-branch", "managed-head",
                                "managed-registration", "managed-registration-warning",
                                "managed-sessions-availability", "managed-pins-availability",
                                "managed-archive-availability", "managed-other-protection-availability" -> "managed-inventory-list"
                                "git-branch" -> "git-branches-list"
                                "git-change" -> "git-changes-list"
                                else -> null
                            }
                            val target = if (tag.startsWith("harness-toast-")) {
                                onAllNodesWithTag(tag)[index].assertIsDisplayed()
                            } else scrollGitNodeIntoView(onAllNodesWithTag(tag)[index], listTag)
                            val node = target.fetchSemanticsNode()
                            val bounds = node.boundsInRoot
                            val viewport = onNodeWithTag(viewportTag).fetchSemanticsNode().boundsInRoot
                            assertTrue(bounds.width > 0f && bounds.height > 0f, "focused tag must have clipped visible area: $tag")
                            assertTrue(bounds.height >= node.size.height - 1f &&
                                bounds.width >= minOf(node.size.width.toFloat(), 24f) - 1f,
                                "focused target must show its full height and readable width, including list clipping: $tag $bounds")
                            assertTrue(bounds.left >= viewport.left - 1f && bounds.right <= viewport.right + 1f &&
                                bounds.top >= viewport.top - 1f && bounds.bottom <= viewport.bottom + 1f,
                                "focused clipped bounds must fit the captured viewport: $tag $bounds")
                            save(suffix, "$tag[$index]")
                        }
                        save("page-viewport")

                        when (case) {
                            Case.WorktreesRemote -> {
                                onNodeWithTag("git-unavailable").assertExists()
                                onNodeWithTag("git-refresh").assertIsNotEnabled()
                                revealRepositoryInput()
                                onNodeWithTag("git-repository-select").assertIsNotEnabled()
                            }
                            Case.WorktreesUnselected -> {
                                onNodeWithTag("managed-unbound").performScrollTo().assertIsDisplayed()
                                onNodeWithTag("managed-refresh").assertIsNotEnabled()
                                onNodeWithTag("git-worktree-create-submit").assertIsNotEnabled()
                                onNodeWithTag("git-worktrees-empty").assertDoesNotExist()
                            }
                            Case.WorktreesLoading -> {
                                onNodeWithTag("git-refresh").assertIsNotEnabled()
                                onNodeWithTag("git-worktree-create-path").assertIsNotEnabled()
                                onNodeWithTag("managed-unbound").performScrollTo().assertIsDisplayed()
                                onNodeWithTag("managed-refresh").assertIsNotEnabled()
                                onNodeWithTag("git-worktrees-empty").assertDoesNotExist()
                            }
                            Case.WorktreesEmpty -> {
                                onNodeWithTag("managed-empty").performScrollTo().assertIsDisplayed()
                                save("managed-empty")
                                onNodeWithTag("git-worktrees-empty").performScrollTo().assertIsDisplayed()
                                onNodeWithTag("git-worktree-select").assertDoesNotExist()
                            }
                            Case.WorktreesError -> {
                                onNodeWithText("工作树清单读取失败。").performScrollTo().assertIsDisplayed()
                                onNodeWithTag("git-worktrees-empty").assertDoesNotExist()
                                onNodeWithTag("git-refresh").assertIsEnabled()
                            }
                            Case.WorktreesLongReady -> {
                                scrollGitNodeIntoView(onAllNodesWithTag("git-worktree-select")[1], "git-worktrees-list").assertIsEnabled()
                                onAllNodesWithTag("git-worktree-path")[1].assertTextEquals(GitWorktreesPageFixture.longRoot)
                                focus("git-worktree-path", "ordinary-long-path", 1)
                                focus("git-worktree-select", "ordinary-long-path-action", 1)
                                scrollGitNodeIntoView(onAllNodesWithTag("git-worktree-select")[2], "git-worktrees-list").assertIsNotEnabled()
                                save("prunable-unavailable")
                            }
                            Case.NoManagedService -> {
                                onNodeWithTag("managed-unavailable").performScrollTo().assertIsDisplayed()
                                onNodeWithTag("managed-refresh").assertDoesNotExist()
                            }
                            Case.ManagedLoading -> {
                                onNodeWithTag("managed-loading").performScrollTo().assertIsDisplayed()
                                onNodeWithTag("managed-refresh").assertIsNotEnabled()
                                onNodeWithTag("managed-count").assertDoesNotExist()
                            }
                            Case.ManagedEmpty -> onNodeWithTag("managed-empty").performScrollTo().assertIsDisplayed()
                            Case.ManagedError -> {
                                onNodeWithTag("managed-error").performScrollTo().assertIsDisplayed()
                                onNodeWithTag("managed-empty").assertDoesNotExist()
                                onNodeWithTag("managed-refresh").assertIsEnabled()
                            }
                            Case.ManagedUnavailable -> {
                                onNodeWithTag("managed-unavailable").performScrollTo().assertIsDisplayed()
                                onNodeWithTag("managed-empty").assertDoesNotExist()
                                onNodeWithTag("managed-refresh").assertIsEnabled()
                            }
                            Case.ManagedVariants -> {
                                for ((index, label) in listOf("Managed 归属已核验", "归属未知", "登记与当前 Git 指纹不匹配", "当前 Git 列表未找到此登记路径").withIndex()) {
                                    scrollGitNodeIntoView(onNodeWithText(label), "managed-inventory-list").assertIsDisplayed()
                                    onAllNodesWithTag("managed-sessions-availability")[index].assertTextEquals("保护状态未知")
                                    onAllNodesWithTag("managed-pins-availability")[index].assertTextEquals("保护服务不可用")
                                    save("ownership-$index", "managed-ownership[$index]")
                                    focus("managed-sessions-availability", "ownership-$index-sessions", index)
                                    focus("managed-pins-availability", "ownership-$index-pins", index)
                                }
                                onNodeWithTag("managed-destructive-unavailable").assertDoesNotExist()
                                onNodeWithTag("managed-removal-status").assertDoesNotExist()
                                onNodeWithTag("managed-remove").assertDoesNotExist()
                            }
                            Case.ManagedStaleLoading, Case.ManagedStaleError, Case.ManagedStaleUnavailable -> {
                                runOnIdle {
                                    f.managedReads.gate = gate
                                    f.managedReads.failure = when (case) {
                                        Case.ManagedStaleError -> ManagedWorktreeRead.Failed("刷新失败；当前归属未核验。")
                                        Case.ManagedStaleUnavailable -> ManagedWorktreeRead.Failed("Managed 服务不可用；当前归属未核验。", unavailable = true)
                                        else -> null
                                    }
                                }
                                clickGitNode(scrollGitNodeIntoView(onNodeWithTag("managed-refresh")))
                                if (case != Case.ManagedStaleLoading) {
                                    runOnIdle { gate.complete(Unit) }
                                    waitUntil { f.managed.state.value.phase != ManagedWorktreePhase.Loading }
                                } else onNodeWithTag("managed-refresh").assertIsNotEnabled()
                                onNodeWithTag("managed-stale").performScrollTo().assertIsDisplayed()
                                onNodeWithTag("managed-count").assertTextContains("当前核验数量未知", substring = true)
                                onNodeWithText("Managed 归属已核验").assertDoesNotExist()
                                for ((index, label) in listOf("上次归属为 Managed · 当前未核验", "上次归属未知 · 当前未核验",
                                    "上次登记与 Git 指纹不匹配 · 当前未核验", "上次 Git 列表未找到此登记路径 · 当前未核验").withIndex()) {
                                    scrollGitNodeIntoView(onNodeWithText(label), "managed-inventory-list").assertIsDisplayed()
                                    save("stale-ownership-$index", "managed-ownership[$index]")
                                }
                            }
                            Case.CreateBusy, Case.CreatePathExists, Case.CreateNeedsRescan, Case.CreateSuccess -> {
                                onNodeWithTag("git-worktree-create-path").performScrollTo().performTextReplacement(GitWorktreesPageFixture.longRoot)
                                onNodeWithTag("git-worktree-create-branch").performScrollTo().performTextReplacement("codex/screenshot-receipt")
                                clickGitNode(scrollGitNodeIntoView(onNodeWithTag("git-worktree-create-submit")))
                                val target = when (case) {
                                    Case.CreateBusy -> "git-worktree-create-busy"
                                    Case.CreatePathExists -> "harness-toast-error"
                                    Case.CreateNeedsRescan -> "git-worktree-create-needs-rescan"
                                    else -> "harness-toast-info"
                                }
                                waitUntil { onAllNodesWithTag(target).fetchSemanticsNodes().isNotEmpty() }
                                if (target.startsWith("harness-toast-")) onNodeWithTag(target).assertIsDisplayed()
                                else onNodeWithTag(target).performScrollTo().assertIsDisplayed()
                                if (case == Case.CreateBusy || case == Case.CreateNeedsRescan) {
                                    onNodeWithTag("git-worktree-create-submit").assertIsNotEnabled()
                                    onNodeWithTag("git-worktree-create-path").assertIsNotEnabled()
                                }
                                if (case != Case.CreateSuccess) {
                                    onNodeWithTag("git-worktree-create-path").assertTextEquals(GitWorktreesPageFixture.longRoot)
                                    onNodeWithTag("git-worktree-create-success").assertDoesNotExist()
                                    onNodeWithText("环境设置与会话关联尚未确认", substring = true).assertDoesNotExist()
                                } else {
                                    assertEquals("refs/heads/codex/screenshot-receipt", assertIs<GitWorktreeCreation.Created>(f.git.state.value.creation).receipt.worktree.branch)
                                    onNodeWithText("Managed 归属已核验").assertDoesNotExist()
                                }
                                assertEquals(1, f.backend.creations.size)
                            }
                        }
                        // Each state gets a genuinely scrolled lower-section capture, not another top screenshot.
                        val focusedTag = when (case) {
                            Case.WorktreesUnselected, Case.WorktreesLoading -> "managed-unbound"
                            Case.WorktreesEmpty, Case.ManagedEmpty -> "managed-empty"
                            Case.WorktreesError -> "git-error"
                            Case.WorktreesRemote -> "managed-unbound"
                            Case.NoManagedService, Case.ManagedUnavailable -> "managed-unavailable"
                            Case.WorktreesLongReady -> "git-worktree-select"
                            Case.ManagedLoading -> "managed-loading"
                            Case.ManagedError -> "managed-error"
                            Case.ManagedVariants -> "managed-count"
                            Case.ManagedStaleLoading, Case.ManagedStaleError, Case.ManagedStaleUnavailable -> "managed-stale"
                            Case.CreateBusy -> "git-worktree-create-busy"
                            Case.CreatePathExists -> "harness-toast-error"
                            Case.CreateNeedsRescan -> "git-worktree-create-needs-rescan"
                            Case.CreateSuccess -> "git-worktree-create-submit"
                        }
                        // Error tags can repeat; focus the last error.
                        val focusedIndex = if (focusedTag == "git-error")
                            onAllNodesWithTag(focusedTag).fetchSemanticsNodes().lastIndex else 0
                        parkGitPointer()
                        focus(focusedTag, index = focusedIndex)
                    }
                } finally { gate.complete(Unit); f.close() }
            }
        }
    }

    private fun configure(case: Case, f: GitWorktreesPageFixture, gate: CompletableDeferred<Unit>) {
        when (case) {
            Case.WorktreesLoading -> f.backend.discoveryGate = gate
            Case.WorktreesEmpty -> {
                f.backend.emptyRefs = true; f.backend.emptyWorktrees = true; f.managedReads.ownerships = emptyList()
            }
            Case.WorktreesError -> f.backend.worktreesFailure = GitFailure(GitFailureKind.CommandFailed, "工作树清单读取失败。")
            Case.WorktreesLongReady -> f.backend.extraWorktrees = listOf(
                GitWorktree(GitWorktreesPageFixture.longRoot, GitWorktreesPageFixture.oid, GitWorktreesPageFixture.longRef),
                GitWorktree("/test-only/prunable", null, null, prunable = true, pruneReason = "目标目录缺失。"))
            Case.ManagedLoading -> f.managedReads.gate = gate
            Case.ManagedEmpty -> f.managedReads.ownerships = emptyList()
            Case.ManagedError -> f.managedReads.failure = ManagedWorktreeRead.Failed("Managed 登记读取失败；保护仍未知。")
            Case.ManagedUnavailable -> f.managedReads.failure = ManagedWorktreeRead.Failed("Managed 登记服务不可用。", unavailable = true)
            Case.ManagedVariants -> f.managedReads.ownerships = ManagedOwnership.entries.toList()
            Case.ManagedStaleLoading, Case.ManagedStaleError, Case.ManagedStaleUnavailable -> f.managedReads.ownerships = ManagedOwnership.entries.toList()
            Case.CreateBusy -> f.backend.creationGate = gate
            Case.CreatePathExists -> f.backend.creationFailure = GitCreateWorktreeFailure(GitFailure(GitFailureKind.InvalidRequest, "目标路径已存在；草稿保留。"))
            Case.CreateNeedsRescan -> f.backend.creationFailure = GitCreateWorktreeFailure(GitFailure(GitFailureKind.CommandFailed, "创建结果未知；必须重扫实际清单。"), needsRescan = true)
            else -> Unit
        }
        if (case == Case.WorktreesRemote) {
            f.git.bind(GitWorktreesPageFixture.binding.copy(access = GitAccess.RemoteUnavailable, generation = 2))
        }
        if (case != Case.WorktreesUnselected) {
            f.git.selectRepository(GitWorktreesPageFixture.root)
        }
    }

    private fun captureDirectory(): File {
        val configured = System.getenv("HARNESS_GIT_WORKTREES_CAPTURE_DIR")?.takeIf { it.isNotBlank() }
        val directory = if (configured != null) File(configured) else {
            val root = generateSequence(File(System.getProperty("user.dir") ?: ".").absoluteFile) { it.parentFile }
                .firstOrNull { File(it, "docs/desktop-ui").isDirectory } ?: error("Cannot locate docs/desktop-ui")
            File(root, "docs/desktop-ui/captures/git-worktrees")
        }
        check(directory.isDirectory || directory.mkdirs()) { "Cannot create capture directory: $directory" }
        return directory
    }

    private fun writeBitmap(file: File, bitmap: ImageBitmap, width: Int, height: Int) {
        assertEquals(width, bitmap.width, file.name)
        assertEquals(height, bitmap.height, file.name)
        Image.makeFromBitmap(bitmap.asSkiaBitmap()).use { image ->
            requireNotNull(image.encodeToData(EncodedImageFormat.PNG)).use { file.writeBytes(it.bytes) }
        }
        val decoded = requireNotNull(ImageIO.read(file)) { "Unreadable PNG: $file" }
        assertEquals(width, decoded.width, file.name)
        assertEquals(height, decoded.height, file.name)
        assertTrue(file.length() > 0, file.name)
        println("GIT WORKTREES SCREENSHOT: ${file.absolutePath} ($width x $height)")
    }

    /**
     * Parks the pointer in the page corner so a capture does not carry a hover highlight the reader
     * would otherwise have to discount when comparing two states.
     */
    private fun ComposeUiTest.parkGitPointer() {
        val viewport = onNodeWithTag(viewportTag).fetchSemanticsNode().boundsInRoot
        // The viewport fills the window, so its own origin is the window origin: the corner below the
        // centred settings column carries no hover target.
        onNodeWithTag(viewportTag).performMouseInput { moveTo(Offset(viewport.width - 2f, viewport.height - 2f)) }
        settleGitLayout()
    }

    private enum class Case(val slug: String) {
        WorktreesUnselected("worktrees-unselected"), WorktreesLoading("worktrees-loading"), WorktreesEmpty("worktrees-empty"),
        WorktreesError("worktrees-error"), WorktreesRemote("worktrees-remote-unavailable"), WorktreesLongReady("worktrees-long-ready"),
        NoManagedService("managed-service-absent"), ManagedLoading("managed-loading"), ManagedEmpty("managed-empty"),
        ManagedError("managed-error"), ManagedUnavailable("managed-unavailable"), ManagedVariants("managed-ownership-variants"),
        ManagedStaleLoading("managed-stale-loading"), ManagedStaleError("managed-stale-error"), ManagedStaleUnavailable("managed-stale-unavailable"),
        CreateBusy("creation-busy"), CreatePathExists("creation-path-exists"), CreateNeedsRescan("creation-needs-rescan"), CreateSuccess("creation-created"),
    }

    private companion object {
        const val viewportTag = "git-worktrees-page-viewport"

    }
}
