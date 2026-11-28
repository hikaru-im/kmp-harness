package im.hikaru.harness.desktop

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.asSkiaBitmap
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.*
import androidx.compose.ui.test.v2.runSkikoComposeUiTest
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import im.hikaru.contracts.harness.identity.HostId
import im.hikaru.harness.client.connection.SessionId
import im.hikaru.harness.client.git.*
import im.hikaru.harness.client.panels.*
import im.hikaru.harness.ui.foundation.HarnessTheme
import im.hikaru.harness.ui.foundation.HarnessThemeMode
import java.io.File
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.StandardOpenOption.CREATE_NEW
import java.nio.file.StandardOpenOption.WRITE
import java.security.MessageDigest
import java.time.Instant
import javax.imageio.ImageIO
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.*
import org.jetbrains.skia.EncodedImageFormat
import org.jetbrains.skia.Image
import kotlin.math.roundToInt
import kotlin.test.*

/**
 * The thread side panel's Changes (审查) tab on the production panel and per-change page components.
 * The review pane renders an app-owned GitController snapshot; the backend here only answers reads
 * and records every request, so a write would show up as an unexpected call.
 */
@OptIn(ExperimentalTestApi::class)
class GitChangesPanelInteractionTest {
    @Test
    fun reviewDiffExposesValidatedHunkActionAndPassesSingleHunkPatch() {
        var captured: String? = null
        val binding = GitBinding(null, HostId("hunk-host"), 1, GitAccess.LocalReadOnly)
        val repository = GitRepository(binding, "/fixture/project", "/fixture/project/.git", "/fixture/project/.git")
        val state = GitState(
            binding = binding,
            selectedCwd = repository.root,
            repository = GitRead.Ready(repository),
            status = GitRead.Ready(GitStatusSnapshot(
                listOf(GitChange("edited.kt", indexStatus = ' ', worktreeStatus = 'M')),
                "refs/heads/main", "a".repeat(40))),
            reviewDiff = GitRead.Ready(GitDiffSnapshot(
                GitDiffRequest(source = GitDiffSource.WorkingTree), WORKTREE_PATCH, "a".repeat(40))),
            stageAvailable = true,
        )
        runSkikoComposeUiTest(size = Size(640f, 800f)) {
            setContent { HarnessTheme(themeMode = HarnessThemeMode.Light) {
                GitChangesPanel(state, onHunkStageChange = { action, _, patch ->
                    assertEquals(GitStageAction.Stage, action)
                    captured = patch
                })
            } }
            onNodeWithTag("git-diff-hunk-stage-1-edited.kt").performClick()
        }
        assertNotNull(captured)
        assertTrue(captured!!.contains("diff --git a/edited.kt b/edited.kt"))
        assertEquals(1, Regex("^@@ ", RegexOption.MULTILINE).findAll(captured!!).count())
    }

    @Test
    fun changesTabAppearsOnDemandClosesAndNeverWritesToTheRepository() {
        val fixture = GitChangesFixture()
        try {
            var state by mutableStateOf(ThreadPanelsState(fixture.scope))
            runSkikoComposeUiTest(size = Size(420f, 800f)) {
                setContent { HarnessTheme(themeMode = HarnessThemeMode.Light) {
                    val gitState by fixture.git.state.collectAsState()
                    ThreadPanels(state, { next -> state = state.reduce(next) },
                        changesContent = { ChangesFor(gitState, fixture.git) })
                } }
                // The review tab is not open by default; the panel still shows the two service tabs.
                onNodeWithText("审查").assertDoesNotExist()
                // Codex's `ThreadPanelOpenTabDropdown`: the strip's + is the user-reachable opener.
                onNodeWithTag("thread-panel-open-tab").performMouseInput { click() }
                onNodeWithTag("thread-panel-open-Changes").performMouseInput { click() }
                onNodeWithText("审查").assertIsDisplayed()
                waitUntil { fixture.backend.reviewReads.isNotEmpty() }
                onNodeWithTag("git-changes-panel").assertIsDisplayed()
                // Default filter is Codex's "unstaged" half, so only the worktree edit is listed.
                onNodeWithTag("git-changes-file-edited.kt").assertExists()
                onNodeWithTag("git-changes-stage-edited.kt").assertIsNotEnabled()
                onNodeWithTag("git-changes-source").performClick()
                onNodeWithTag("git-changes-source-workingtree").assertExists()
                onNodeWithTag("git-changes-source-index").assertExists()
                onNodeWithTag("git-changes-source-index").performMouseInput { click() }
                waitUntil(timeoutMillis = 10_000) { fixture.backend.reviewReads.last() == GitDiffSource.Index }
                onNodeWithTag("git-changes-file-added.kt").assertExists()
                onNodeWithTag("git-changes-file-jump").performClick()
                onNodeWithTag("git-changes-jump-added.kt").assertExists().performMouseInput { click() }
                onNodeWithTag("git-changes-file-edited.kt").assertDoesNotExist()
                onNodeWithTag("git-changes-empty").assertDoesNotExist()

                // Switch to the staged half: only the staged file remains, and the diff read follows.
                // `DiffFilterDropdown` keeps every source inside one menu, so the option is reached
                // through the anchor rather than sitting in the header as its own button.
                onNodeWithTag("git-changes-filter").performMouseInput { click() }
                onNodeWithTag("git-changes-filter-staged").performMouseInput { click() }
                waitUntil { fixture.backend.reviewReads.last() == GitDiffSource.Index }
                onNodeWithTag("git-changes-file-added.kt").assertExists()
                onNodeWithTag("git-changes-unstage-added.kt").assertIsNotEnabled()
                onNodeWithTag("git-changes-file-edited.kt").assertDoesNotExist()

                // `ReviewOptionsMenuCompact` owns 刷新, so the header exposes it behind 查看选项
                // rather than as a standalone button. Reading again is enough to prove the menu item
                // reaches the controller: no write may result from it either.
                onNodeWithTag("git-changes-refresh").assertDoesNotExist()
                onNodeWithTag("git-changes-options").performMouseInput { click() }
                onNodeWithTag("git-changes-options-menu").assertExists()
                val beforeRefresh = fixture.backend.statusReads
                onNodeWithTag("git-changes-refresh").performMouseInput { click() }
                waitUntil { fixture.backend.statusReads > beforeRefresh }

                // Closing through the tab strip's own close button leaves no review pane and starts
                // no further read (the tab owns no service read to fence).
                val reads = fixture.backend.reviewReads.size
                onNodeWithTag("关闭审查").performMouseInput { click() }
                onNodeWithTag("git-changes-panel").assertDoesNotExist()
                assertEquals(reads, fixture.backend.reviewReads.size)
                runOnIdle { assertFalse(ThreadPanelTab.Changes in state.openTabs) }
            }
            // Read-only boundary: no stage/unstage/commit/checkout/worktree call ever happened.
            assertTrue(fixture.backend.mutations.isEmpty(), "review tab performed ${fixture.backend.mutations}")
        } finally { fixture.close() }
    }

    @Test
    fun toolbarWrapStartsInCleanWorkingTreeAndSharesStateWithThePopulatedDiff() {
        val fixture = GitChangesFixture(ReadOnlyGitBackend(clean = true))
        try {
            runSkikoComposeUiTest(size = Size(800f, 720f)) {
                setContent {
                    HarnessTheme {
                        val state by fixture.git.state.collectAsState()
                        ChangesFor(state, fixture.git)
                    }
                }
                onNodeWithTag("git-changes-empty").assertIsDisplayed()
                val wrap = onNodeWithTag("git-changes-auto-wrap")
                    .assert(hasAnyAncestor(hasTestTag("git-changes-header")))
                    .assertContentDescriptionEquals("自动换行")
                    .assertIsEnabled().assertIsOff()
                    .assertWidthIsEqualTo(28.dp).assertHeightIsEqualTo(28.dp)
                val readsBeforeWrap = runOnIdle { fixture.backend.reviewReads.toList() }
                wrap.performMouseInput { click() }
                wrap.assertIsOn()
                runOnIdle {
                    assertEquals(readsBeforeWrap, fixture.backend.reviewReads, "Wrap must not request a patch")
                    fixture.backend.changes = listOf(GitChange("edited.kt", indexStatus = ' ', worktreeStatus = 'M'))
                    fixture.git.refresh()
                    fixture.git.refreshReviewDiff()
                }
                onNodeWithTag("git-diff-wrap").assertExists()
                onNodeWithTag("git-diff-file-patch").assertDoesNotExist()
                onNodeWithTag("git-changes-stage-edited.kt").assertIsNotEnabled()
                wrap.assertIsOn()

                val options = onNodeWithTag("git-diff-options")
                options.performMouseInput { click() }
                onNodeWithTag("menu:wrap").performMouseInput { click() }
                wrap.assertIsOff()
                onNodeWithTag("git-diff-wrap").assertDoesNotExist()
                onNodeWithTag("git-diff-file-patch").assertExists()

                wrap.performMouseInput { click() }
                wrap.assertIsOn()
                onNodeWithTag("git-diff-wrap").assertExists()
                runOnIdle {
                    assertTrue(fixture.backend.reviewReads.isNotEmpty())
                    assertTrue(fixture.backend.reviewReads.all { it == GitDiffSource.WorkingTree })
                    assertTrue(fixture.backend.mutations.isEmpty())
                }
            }
        } finally { fixture.close() }
    }

    @Test
    fun captureArchitectureBaselineWhenConfigured() {
        val output = System.getenv("HARNESS_GIT_CHANGES_BASELINE_DIR")?.takeIf { it.isNotBlank() } ?: return
        val directory = File(output)
        assertFalse(directory.exists(), "Refusing to overwrite existing baseline directory: $directory")
        assertTrue(directory.mkdirs(), "Could not create baseline directory: $directory")
        val fixture = GitChangesFixture()
        var state by mutableStateOf(ThreadPanelsState(fixture.scope))
        try {
            runSkikoComposeUiTest(size = Size(1738f, 1269f)) {
                setContent { HarnessTheme(themeMode = HarnessThemeMode.Light) {
                    val gitState by fixture.git.state.collectAsState()
                    ThreadPanels(state, { next -> state = state.reduce(next) },
                        changesContent = { ChangesFor(gitState, fixture.git) })
                } }
                onNodeWithTag("thread-panel-open-tab").performMouseInput { click() }
                onNodeWithTag("thread-panel-open-Changes").performMouseInput { click() }
                waitUntil { fixture.backend.reviewReads.isNotEmpty() }
                onNodeWithTag("git-changes-panel").assertIsDisplayed()
                val bitmap = onRoot().captureToImage()
                assertEquals(1738, bitmap.width)
                assertEquals(1269, bitmap.height)
                Image.makeFromBitmap(bitmap.asSkiaBitmap()).use { image ->
                    val bytes = image.encodeToData(EncodedImageFormat.PNG)?.use { it.bytes }
                        ?: error("PNG encoding failed")
                    File(directory, "changes-panel-light-1738x1269.png").writeBytes(bytes)
                }
            }
            assertTrue(fixture.backend.mutations.isEmpty(), "Changes baseline performed ${fixture.backend.mutations}")
        } finally { fixture.close() }
    }

    @Test
    fun exportEmptyChangesViewportProbeWhenConfigured() {
        val output = System.getenv("HARNESS_GIT_CHANGES_COMPONENT_DIR")?.takeIf(String::isNotBlank) ?: return
        val referenceDir = checkNotNull(System.getenv("HARNESS_GIT_CHANGES_REFERENCE_DIR")?.takeIf(String::isNotBlank)) {
            "HARNESS_GIT_CHANGES_REFERENCE_DIR is required for a Changes component export"
        }
        val referenceBytes = File(referenceDir, "component.json").readBytes()
        val reference = Json.parseToJsonElement(referenceBytes.decodeToString()).jsonObject
        val contract = reference.getValue("contract").jsonObject
        val referenceRoot = reference.getValue("states").jsonObject.getValue("default").jsonObject
            .getValue("root").jsonObject.getValue("rect").jsonObject
        val meta = buildJsonObject {
            put("theme", "light")
            put("width", 2554)
            put("height", 1317)
            put("density", 1)
        }
        assertEquals(JsonPrimitive("replica-component/v1"), reference["schema"])
        assertEquals(JsonPrimitive("reference"), reference["kind"])
        assertEquals(JsonPrimitive(true), reference["complete"])
        assertEquals(JsonPrimitive("sidebar-changes-panel"), reference["component"])
        assertEquals(meta, reference["meta"])
        assertEquals(buildJsonObject {
            putJsonArray("parts") { add("autoWrap") }
            put("target", "autoWrap")
            putJsonArray("states") { add("default"); add("hover"); add("focus") }
        }, contract)

        val directory = File(output).canonicalFile
        val referenceDirectory = File(referenceDir).canonicalFile
        require(!directory.toPath().startsWith(referenceDirectory.toPath()) &&
            !referenceDirectory.toPath().startsWith(directory.toPath())) { "Evidence must be separate from the reference" }
        val pngName = "sidebar-changes-panel.empty-working-tree.png"
        val referenceHash = changesExportSha256(referenceBytes)
        lateinit var pngBytes: ByteArray
        lateinit var manifestText: String
        val fixture = GitChangesFixture(ReadOnlyGitBackend(clean = true))
        var state by mutableStateOf(ThreadPanelsState(fixture.scope))
        try {
            runSkikoComposeUiTest(size = Size(2554f, 1317f), density = Density(1f)) {
                val panelWidth = referenceRoot.getValue("w").jsonPrimitive.double.roundToInt()
                val panelHeight = referenceRoot.getValue("h").jsonPrimitive.double.roundToInt()
                val panelLeft = referenceRoot.getValue("x0").jsonPrimitive.double.roundToInt()
                val panelTop = referenceRoot.getValue("y0").jsonPrimitive.double.roundToInt()
                setContent {
                    HarnessTheme(themeMode = HarnessThemeMode.Light) {
                        // Size the test slot like the reference aperture, not like the viewport.
                        Box(Modifier.fillMaxSize()) {
                            Box(Modifier.offset(panelLeft.dp, panelTop.dp).size(panelWidth.dp, panelHeight.dp)
                                .testTag("changes-capture-slot")) {
                                val gitState by fixture.git.state.collectAsState()
                                ThreadPanels(state, { next -> state = state.reduce(next) },
                                    changesContent = { ChangesFor(gitState, fixture.git) })
                            }
                        }
                    }
                }
                assertEquals(1f, density.density)
                onNodeWithTag("thread-panel-open-tab").performMouseInput { click() }
                onNodeWithTag("thread-panel-open-Changes").performMouseInput { click() }
                waitUntil {
                    (fixture.git.state.value.reviewDiff as? GitRead.Ready)?.value?.patch == ""
                }
                onNodeWithTag("git-changes-empty").assertIsDisplayed()
                onNodeWithText("尚无文件更改").assertIsDisplayed()
                // Only WorkingTree/Index are offered by production, and Wrap belongs to the diff document.
                onNodeWithTag("git-changes-source").performMouseInput { click() }
                onNodeWithTag("git-changes-source-workingtree").assertExists()
                onNodeWithTag("git-changes-source-index").assertExists()
                onNodeWithTag("git-changes-source-basebranch").assertDoesNotExist()
                onNodeWithTag("git-changes-source-workingtree").performMouseInput { click() }
                val options = onNodeWithTag("git-changes-options")
                options.performMouseInput { click() }
                onNodeWithTag("git-changes-refresh").assertIsDisplayed()
                options.performMouseInput { click() }
                onNodeWithTag("git-changes-options-menu").assertDoesNotExist()
                val wrapBounds = onNodeWithTag("git-changes-auto-wrap")
                    .assertIsDisplayed()
                    .assertIsOff()
                    .fetchSemanticsNode().boundsInRoot

                val viewport = onRoot().captureToImage()
                assertEquals(2554, viewport.width)
                assertEquals(1317, viewport.height)
                val panel = onNodeWithTag("git-changes-panel").assertIsDisplayed()
                val slot = onNodeWithTag("changes-capture-slot").assertIsDisplayed()
                val root = slot.fetchSemanticsNode().boundsInRoot
                val requested = Rect(panelLeft.toFloat(), panelTop.toFloat(),
                    (panelLeft + panelWidth).toFloat(), (panelTop + panelHeight).toFloat())
                assertEquals(requested, root, "Test slot must match the requested viewport-relative aperture")
                val body = panel.fetchSemanticsNode().boundsInRoot
                assertTrue(body.width > 0 && body.height > 0 &&
                    body.left >= root.left && body.top >= root.top &&
                    body.right <= root.right && body.bottom <= root.bottom,
                    "Measured Changes body $body must lie within the capture slot $root")

                val bitmap = slot.captureToImage()
                assertEquals(panelWidth, bitmap.width)
                assertEquals(panelHeight, bitmap.height)
                pngBytes = Image.makeFromBitmap(bitmap.asSkiaBitmap()).use { image ->
                    image.encodeToData(EncodedImageFormat.PNG)?.use { it.bytes } ?: error("PNG encoding failed")
                }
                val png = assertNotNull(ImageIO.read(pngBytes.inputStream()), "Capture must decode as an image")
                assertEquals(panelWidth, png.width)
                assertEquals(panelHeight, png.height)
                val pngHash = changesExportSha256(pngBytes)
                val manifest = buildJsonObject {
                    put("schema", "replica-component/v1")
                    put("kind", "actual")
                    put("complete", false)
                    put("component", "sidebar-changes-panel")
                    put("capturedAt", Instant.now().toString())
                    put("meta", meta)
                    put("referenceSha256", referenceHash)
                    put("contract", contract) // requested contract, not evidence of a mapping
                    putJsonObject("source") {
                        put("kind", "compose-jvm")
                        put("testClass", GitChangesPanelInteractionTest::class.java.name)
                        put("os", System.getProperty("os.name"))
                        put("javaVersion", System.getProperty("java.version"))
                    }
                    putJsonObject("diagnostic") {
                        put("classification", "unpaired-structural")
                        put("coordinateSpace", "viewport-relative CSS px (DPR 1 test root)")
                        put("referenceScenario", "branch-comparison-empty-no-base-selected")
                        put("actualScenario", "synthetic-clean-working-tree-empty")
                        put("requestedViewportRectPx", requested.toChangesExportJson())
                        put("captureSlotViewportRectPx", root.toChangesExportJson())
                        put("captureSlotSource", "offscreen ThreadPanels test slot (reference-sized)")
                        put("changesBodyViewportRectPx", body.toChangesExportJson())
                        put("autoWrapViewportRectPx", wrapBounds.toChangesExportJson())
                        put("reason", "Auto-wrap is present, but the clean working tree is not the reference branch-comparison scenario. This diagnostic does not capture paired interaction states.")
                        put("image", pngName)
                        put("imageSha256", pngHash)
                    }
                }
                manifestText = Json { prettyPrint = true }.encodeToString(manifest) + "\n"
                val exported = Json.parseToJsonElement(manifestText).jsonObject
                assertEquals(JsonPrimitive(false), exported["complete"])
                assertNull(exported["states"], "Unpaired evidence must not advertise contract states")
                assertEquals(meta, exported["meta"])
                assertEquals(contract, exported["contract"])
                assertEquals(JsonPrimitive(referenceHash), exported["referenceSha256"])
                val diagnostic = exported.getValue("diagnostic").jsonObject
                assertEquals(JsonPrimitive(pngName), diagnostic["image"])
                assertEquals(JsonPrimitive(pngHash), diagnostic["imageSha256"])
                assertEquals(wrapBounds.toChangesExportJson(), diagnostic["autoWrapViewportRectPx"])
            }
            assertEquals(setOf(GitDiffSource.WorkingTree), fixture.backend.reviewReads.toSet())
            assertTrue(fixture.backend.mutations.isEmpty(), "Changes export performed ${fixture.backend.mutations}")
        } finally { fixture.close() }
        publishChangesExport(directory.toPath(), pngName, pngBytes, manifestText)
    }

    @Test
    fun emptyReviewSaysSoPerFilterAndAfterAnUnreadableRepository() {
        val fixture = GitChangesFixture()
        try {
            runSkikoComposeUiTest(size = Size(420f, 800f)) {
                setContent { HarnessTheme(themeMode = HarnessThemeMode.Light) {
                    val gitState by fixture.git.state.collectAsState()
                    ThreadPanels(ThreadPanelsState(fixture.scope,
                        openTabs = listOf(ThreadPanelTab.Changes), selectedTab = ThreadPanelTab.Changes),
                        { }, changesContent = { ChangesFor(gitState, fixture.git) })
                } }
                waitUntil { fixture.backend.statusReads > 0 }
                // Only worktree work exists: the staged half states the filter's own empty message.
                runOnIdle { fixture.backend.changes = listOf(GitChange("edited.kt", indexStatus = ' ', worktreeStatus = 'M')) }
                fixture.git.refresh()
                waitUntil { (fixture.git.state.value.status as? GitRead.Ready)?.value?.changes?.size == 1 }
                runOnIdle { fixture.git.selectChangeFilter(GitChangeFilter.Staged) }
                onNodeWithText("无暂存更改").assertIsDisplayed()
                onNodeWithText("接受编辑内容并暂存").assertIsDisplayed()

                // A clean repository gets the generic message, not a per-filter one.
                runOnIdle { fixture.backend.changes = emptyList() }
                fixture.git.refresh()
                waitUntil { (fixture.git.state.value.status as? GitRead.Ready)?.value?.changes?.isEmpty() == true }
                runOnIdle { fixture.git.selectChangeFilter(GitChangeFilter.Unstaged) }
                onNodeWithText("尚无文件更改").assertIsDisplayed()
                onNodeWithText("此项目中的更改将显示在此处。").assertIsDisplayed()

                // A failed status read keeps its real failure and never pretends the tree is clean.
                runOnIdle { fixture.backend.statusFailure = GitFailure(GitFailureKind.CommandFailed, "git status 退出码 128") }
                fixture.git.refresh()
                waitUntil { (fixture.git.state.value.status as? GitRead.Failed) != null }
                onNodeWithTag("git-changes-error").assertExists()
                onNodeWithText("无法加载更改").assertIsDisplayed()
                onNodeWithText("git status 退出码 128").assertIsDisplayed()
                onNodeWithTag("git-changes-empty").assertDoesNotExist()
            }
            assertTrue(fixture.backend.mutations.isEmpty())
        } finally { fixture.close() }
    }

    @Test
    fun workspaceBranchReviewAndLegacyLocalReviewKeepIndependentRequests() {
        val fixture = GitChangesFixture()
        try {
            val baseRef = "refs/heads/main"
            fixture.git.selectReviewBaseBranch(baseRef)
            fixture.git.setWorkspaceReviewDiffOptions(loadFullFiles = true, hideWhitespace = true)
            assertEquals(GitDiffSource.BaseBranch, fixture.git.state.value.workspaceReviewDiffRequest.source)
            assertEquals(baseRef, fixture.git.state.value.workspaceReviewDiffRequest.baseRef)
            assertTrue(fixture.git.state.value.workspaceReviewDiffRequest.loadFullFiles)
            assertTrue(fixture.git.state.value.workspaceReviewDiffRequest.hideWhitespace)

            // Mounting the thread Changes read requests its local source without touching the workspace.
            fixture.git.selectReviewSource(GitDiffSource.WorkingTree)
            val state = fixture.git.state.value
            assertEquals(GitDiffSource.WorkingTree, state.reviewDiffRequest.source)
            assertEquals(GitDiffSource.BaseBranch, state.workspaceReviewDiffRequest.source)
            assertEquals(baseRef, state.workspaceReviewDiffRequest.baseRef)
            assertEquals(GitDiffSource.BaseBranch, (state.workspaceReviewDiff as GitRead.Ready).value.request.source)
            assertEquals(baseRef, (state.workspaceReviewDiff as GitRead.Ready).value.request.baseRef)
            assertTrue((state.workspaceReviewDiff as GitRead.Ready).value.request.loadFullFiles)
            assertTrue((state.workspaceReviewDiff as GitRead.Ready).value.request.hideWhitespace)
            assertTrue(fixture.backend.diffRequests.any {
                it.source == GitDiffSource.WorkingTree && it.baseRef == null
            }, fixture.backend.diffRequests.toString())
        } finally { fixture.close() }
    }

    @Test
    fun emptyChangesContentWithoutAnInjectedReviewSlotIsHonest() {
        runSkikoComposeUiTest(size = Size(420f, 800f)) {
            val scope = ThreadPanelScope(HostId("no-review-host"), SessionId("parent"))
            setContent { HarnessTheme(themeMode = HarnessThemeMode.Light) {
                ThreadPanels(ThreadPanelsState(scope, openTabs = listOf(ThreadPanelTab.Changes),
                    selectedTab = ThreadPanelTab.Changes), { })
            } }
            // No slot means no Git snapshot: say so instead of rendering an empty review.
            onNodeWithText("审查不可用").assertIsDisplayed()
            onNodeWithTag("git-changes-panel").assertDoesNotExist()
        }
    }
}

/** The same body the app injects: align the review read with the filter, then render the snapshot. */
@androidx.compose.runtime.Composable
private fun ChangesFor(state: GitState, controller: GitController) {
    LaunchedEffect(controller, state.selectedCwd, state.changeFilter) {
        if (state.repository !is GitRead.Ready) return@LaunchedEffect
        if ((state.reviewDiff as? GitRead.Ready<GitDiffSnapshot>)?.value?.request?.source == state.changeFilter.diffSource) return@LaunchedEffect
        controller.refreshReviewDiff()
    }
    GitChangesPanel(state, onSelectFilter = { filter ->
        controller.selectChangeFilter(filter)
        controller.refreshReviewDiff()
    }, onSelectSource = { source ->
        controller.selectChangeFilter(if (source == GitDiffSource.Index) GitChangeFilter.Staged else GitChangeFilter.Unstaged)
        controller.refreshReviewDiff()
    }, onRefresh = { controller.refresh() })
}

private class GitChangesFixture(val backend: ReadOnlyGitBackend = ReadOnlyGitBackend()) : AutoCloseable {
    val scope = ThreadPanelScope(HostId("changes-panel-host"), SessionId("parent"))
    private val coroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined)
    val git = GitController(coroutineScope, backend)

    init { runBlocking {
        git.bind(backend.binding)
        git.selectRepository("/fixture/project")
    } }

    override fun close() { git.close(); coroutineScope.cancel() }
}

/**
 * Answers reads only. Mutating capabilities are deliberately absent from the type, so the review
 * pane cannot stage, commit, check out or create a worktree even by accident; [mutations] stays
 * empty unless something bypasses the interfaces.
 */
private class ReadOnlyGitBackend(private val clean: Boolean = false) : GitBackend {
    val binding = GitBinding(null, HostId("changes-panel-host"), 1, GitAccess.LocalReadOnly)
    var changes = if (clean) emptyList() else listOf(
        GitChange("edited.kt", indexStatus = ' ', worktreeStatus = 'M'),
        GitChange("added.kt", indexStatus = 'A', worktreeStatus = ' '),
    )
    var statusFailure: GitFailure? = null
    var statusReads = 0
    val reviewReads = mutableListOf<GitDiffSource>()
    val diffRequests = mutableListOf<GitDiffRequest>()
    val mutations = mutableListOf<String>()
    private val repository = GitRepository(binding, "/fixture/project", "/fixture/project/.git", "/fixture/project/.git")

    override suspend fun discover(binding: GitBinding, cwd: String) = repository.copy(root = cwd, commonDir = "$cwd/.git", gitDir = "$cwd/.git")
    override suspend fun status(repository: GitRepository): GitStatusSnapshot {
        statusReads++
        statusFailure?.let { throw GitReadException(it) }
        return GitStatusSnapshot(changes, "refs/heads/main", "a".repeat(40))
    }
    override suspend fun branches(repository: GitRepository) = listOf(GitBranch("refs/heads/main", "a".repeat(40), true, false))
    override suspend fun worktrees(repository: GitRepository) = listOf(GitWorktree(repository.root, "a".repeat(40), "refs/heads/main"))
    override suspend fun diff(repository: GitRepository, request: GitDiffRequest): GitDiffSnapshot {
        reviewReads += request.source
        diffRequests += request
        return GitDiffSnapshot(request, if (changes.isEmpty()) "" else when (request.source) {
            GitDiffSource.Index -> STAGED_PATCH
            else -> WORKTREE_PATCH
        }, "a".repeat(40))
    }
}

private const val WORKTREE_PATCH =
    "diff --git a/edited.kt b/edited.kt\n--- a/edited.kt\n+++ b/edited.kt\n@@ -1,2 +1,3 @@\n one\n+two\n three\n"

private const val STAGED_PATCH =
    "diff --git a/added.kt b/added.kt\nnew file mode 100644\n--- /dev/null\n+++ b/added.kt\n@@ -0,0 +1 @@\n+new\n"

private fun publishChangesExport(directory: Path, pngName: String, png: ByteArray, manifest: String) {
    // Do not enter the cleanup block unless we created this directory ourselves.
    val created = mutableListOf(Files.createDirectory(directory))
    fun writeNew(name: String, bytes: ByteArray) {
        val file = directory.resolve(name)
        Files.newOutputStream(file, CREATE_NEW, WRITE).use { stream ->
            created.add(file)
            stream.write(bytes)
        }
    }
    try {
        writeNew(pngName, png)
        writeNew("component.json", manifest.encodeToByteArray())
    } catch (failure: Throwable) {
        for (path in created.asReversed()) {
            // No recursive cleanup: files we did not create must survive a collision.
            runCatching { Files.deleteIfExists(path) }.exceptionOrNull()?.let(failure::addSuppressed)
        }
        throw failure
    }
}

private fun changesExportSha256(bytes: ByteArray): String =
    MessageDigest.getInstance("SHA-256").digest(bytes).joinToString("") { "%02x".format(it) }

private fun Rect.toChangesExportJson() = buildJsonObject {
    put("x0", left)
    put("y0", top)
    put("w", width)
    put("h", height)
}
