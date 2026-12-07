@file:OptIn(androidx.compose.ui.ExperimentalComposeUiApi::class)

package im.hikaru.harness.desktop

import androidx.compose.runtime.*
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.*
import androidx.compose.ui.test.v2.runSkikoComposeUiTest
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import im.hikaru.contracts.harness.identity.HostId
import im.hikaru.harness.client.app.HarnessApp
import im.hikaru.harness.client.connection.ConnectionTransport
import im.hikaru.harness.client.connection.SessionSummary
import im.hikaru.harness.client.conversation.*
import im.hikaru.harness.client.page.*
import im.hikaru.harness.client.projects.*
import im.hikaru.harness.ui.foundation.HarnessTheme
import im.hikaru.harness.ui.foundation.HarnessThemeMode
import java.io.File
import kotlin.test.*

@OptIn(ExperimentalTestApi::class)
class ProjectsRecentInteractionTest {
    @Test fun pointerRegisterDetailStartPickerCwdMembershipRecentAndThread() =
        pointerRegisterDetailStartPickerCwdMembershipRecentAndThread(1440, 900, HarnessThemeMode.Light)

    @Test fun pointerRegisterDetailStartPickerCwdMembershipRecentAndThread1440x900Dark() =
        pointerRegisterDetailStartPickerCwdMembershipRecentAndThread(1440, 900, HarnessThemeMode.Dark)

    @Test fun pointerRegisterDetailStartPickerCwdMembershipRecentAndThread600x800Light() =
        pointerRegisterDetailStartPickerCwdMembershipRecentAndThread(600, 800, HarnessThemeMode.Light)

    @Test fun pointerRegisterDetailStartPickerCwdMembershipRecentAndThread600x800Dark() =
        pointerRegisterDetailStartPickerCwdMembershipRecentAndThread(600, 800, HarnessThemeMode.Dark)

    private fun pointerRegisterDetailStartPickerCwdMembershipRecentAndThread(
        width: Int, height: Int, theme: HarnessThemeMode,
    ) {
        val f = ProjectsRecentFixture()
        try {
            runSkikoComposeUiTest(size = Size(width.toFloat(), height.toFloat())) {
                val captureDirectory = File(System.getenv("HARNESS_PROJECTS_MAIN_PATH_CAPTURE_DIR")
                    ?.takeIf { it.isNotBlank() } ?: "/tmp/harness-projects-main-path-captures-20261008")
                val viewportTag = "projects-recent-main-path-viewport"
                val caseName = "${width}x$height-${theme.name.lowercase()}"
                val modelItemTag = "menu:conversation-model:${PROJECTS_RECENT_PROVIDER.length}:$PROJECTS_RECENT_PROVIDER:${PROJECTS_RECENT_MODEL.length}:$PROJECTS_RECENT_MODEL"

                fun dismissNavigatorIfOpen() {
                    if (onAllNodesWithTag("navigator-overlay", useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty()) {
                        // A compact window floats the navigator; the titlebar toggle dismisses it.
                        assertEquals(600, width, "Unexpected floating navigator")
                        toggleSidebarByShortcut()
                        waitUntil(timeoutMillis = 10_000) {
                            onAllNodesWithTag("navigator-overlay", useUnmergedTree = true).fetchSemanticsNodes().isEmpty()
                        }
                    }
                }

                fun pointer(tag: String) {
                    onNodeWithTag(tag).assertIsDisplayed().assertIsEnabled().projectsRecentPointerClick()
                }

                fun capture(checkpoint: String, modelState: String) {
                    dismissNavigatorIfOpen()
                    waitForIdle()
                    onNodeWithTag("navigator-overlay", useUnmergedTree = true).assertDoesNotExist()
                    onNodeWithTag("local-project-editor-save").assertDoesNotExist()
                    onNodeWithTag("local-project-picker-menu").assertDoesNotExist()
                    onNodeWithTag(modelItemTag).assertDoesNotExist()
                    projectsRecentCapture(
                        directory = captureDirectory, name = "$caseName-$checkpoint", state = checkpoint,
                        theme = theme, width = width, height = height,
                        target = viewportTag, viewport = true, modelState = modelState,
                    )
                }

                // Matrix-only offscreen wrapper: capture the complete app at density 1.
                setContent {
                    CompositionLocalProvider(LocalDensity provides Density(1f)) {
                        Box(Modifier.fillMaxSize().testTag(viewportTag)) {
                            HarnessApp(
                                f.connection,
                                connectionTransport = ConnectionTransport.Local,
                                localProjectRepository = f.repository,
                                localProjectDirectoryPicker = { listOf(f.root.toString()) },
                                modelSettingsRepository = f.models,
                                themeMode = theme,
                                shortcutsRepository = remember { loadedMacShortcuts() },
                            )
                        }
                    }
                }
                // The home rail owns project selection; "manage" is its 新建项目 row.
                waitUntil(timeoutMillis = 10_000) {
                    onAllNodes(hasTestTag("local-project-picker-open") and isEnabled()).fetchSemanticsNodes().isNotEmpty()
                }
                dismissNavigatorIfOpen()
                pointer("local-project-picker-open")
                pointer("local-project-manage")
                waitUntil(timeoutMillis = 10_000) { projectsRecentHasTag("local-projects-empty") }
                pointer("local-project-create")
                onNodeWithTag("local-project-name-input").assertIsDisplayed().assertIsEnabled().assertIsFocused()
                    .performTextReplacement("Pointer route project")
                pointer("local-project-add-folder")
                pointer("local-project-editor-save")
                pointer("local-project-trust-confirm")
                waitUntil(timeoutMillis = 10_000) { onAllNodesWithTag("local-project-editor-save").fetchSemanticsNodes().isEmpty() }
                val project = f.snapshot().projects.single()
                pointer("local-project-row-${project.id.value}")
                onNodeWithTag("local-project-chats-${project.id.value}").assertIsDisplayed()
                onNodeWithText("暂无聊天").assertIsDisplayed()
                pointer("local-project-menu-${project.id.value}")
                pointer("local-project-menu-new-chat-${project.id.value}")
                waitUntil(timeoutMillis = 10_000) { projectsRecentHasTag("local-project-picker-open") }
                dismissNavigatorIfOpen()
                pointer("local-project-picker-open")
                pointer("local-project-picker-item-none")
                onNodeWithTag("local-project-picker-menu").assertDoesNotExist()
                pointer("local-project-picker-open")
                pointer("local-project-picker-item-${project.id.value}")
                onNodeWithTag("local-project-picker-open").assertTextEquals(project.name)
                pointer("live-composer-model")
                if (projectsRecentHasTag("live-composer-model-select")) {
                    pointer("live-composer-model-select")
                }
                pointer(modelItemTag)
                onNodeWithTag(modelItemTag).assertIsSelected()
                onNodeWithTag("live-composer-model-popup", useUnmergedTree = true)
                    .performKeyInput { pressKey(androidx.compose.ui.input.key.Key.Escape) }
                capture("home-selected", "project=${project.id.value}; provider=$PROJECTS_RECENT_PROVIDER; model=$PROJECTS_RECENT_MODEL; creates=${f.creates.size}; prompts=${f.prompts.size}")
                onNodeWithTag("live-composer-editor").assertIsDisplayed().assertIsEnabled()
                    .performTextReplacement("Run in the registered directory")
                pointer("live-composer-send")
                waitUntil(timeoutMillis = 10_000) { f.prompts.size == 1 }
                waitUntil(timeoutMillis = 10_000) { projectsRecentHasTag("live-thread") }
                assertEquals(f.root.toRealPath().toString(), f.creates.single().options.cwd)
                assertTrue(f.membershipWasDurableAtPrompt)
                val membership = f.snapshot().memberships.single()
                assertEquals(project.id, membership.projectId)
                assertEquals(f.sessions.single().id.value, membership.session.id.value)
                capture("thread-after-send", "project=${project.id.value}; session=${membership.session.id.value}; creates=${f.creates.size}; prompts=${f.prompts.size}; membershipWasDurableAtPrompt=${f.membershipWasDurableAtPrompt}")
                pointer("rail-library")
                waitUntil(timeoutMillis = 10_000) { projectsRecentHasTag("library-page") }
                dismissNavigatorIfOpen()
                onNodeWithTag("library-unavailable").assertDoesNotExist()
                onNodeWithTag("library-title").assertIsDisplayed()
                capture("library-placeholder", "sessions=${f.sessions.size}; memberships=${f.snapshot().memberships.size}")
                // 主页 is the new-chat page, not "back to the last thread"; the created session
                // stays in the navigator's recent list instead of staying open.
                pointer("rail-home")
                waitUntil(timeoutMillis = 10_000) { projectsRecentHasTag("live-home") }
                assertEquals(1, f.creates.size)
                assertEquals(1, f.prompts.size)
            }
        } finally { f.close() }
    }

    @Test fun distinctProjectPhasesDoNotSearchFailedSnapshots() {
        for (phase in LocalProjectsPhase.entries) runSkikoComposeUiTest(size = Size(600f, 800f)) {
            var query by mutableStateOf("")
            setContent { HarnessTheme(HarnessThemeMode.Light) {
                LocalProjectsPage(ProjectsRecentDisplayData.projects(null, phase), query, { query = it }, {}, {}, {})
            } }
            when (phase) {
                LocalProjectsPhase.Ready -> {
                    onNodeWithTag("local-project-search").assertIsEnabled().performTextReplacement("no-match")
                    onNodeWithTag("local-projects-column-header").assertExists()
                    onNodeWithTag("local-projects-no-results").assertExists()
                }
                LocalProjectsPhase.Empty -> {
                    onNodeWithTag("local-projects-empty").assertExists()
                    onNodeWithTag("local-project-search").assertDoesNotExist()
                    onNodeWithTag("local-projects-column-header").assertDoesNotExist()
                }
                else -> {
                    onNodeWithTag("local-project-status-${phase.name.lowercase()}").assertExists()
                    onNodeWithTag("local-project-search").assertDoesNotExist()
                    onNodeWithTag("local-project-row-project-0").assertDoesNotExist()
                }
            }
        }
    }


    @Test fun headerBandKeepsActionsBesideTheTitleUntilTheNarrowStackThreshold() {
        val state = ProjectsRecentDisplayData.projects(null)
        for (width in listOf(1440, 600)) runSkikoComposeUiTest(size = Size(width.toFloat(), 800f)) {
            setContent { CompositionLocalProvider(LocalDensity provides Density(1f)) {
                HarnessTheme(HarnessThemeMode.Light) { LocalProjectsPage(state, "", {}, {}, {}, {}) }
            } }
            val header = onNodeWithTag("local-project-header").fetchSemanticsNode().boundsInRoot
            val title = onNodeWithText("项目").fetchSemanticsNode().boundsInRoot
            val search = onNodeWithTag("local-project-search").fetchSemanticsNode().boundsInRoot
            val create = onNodeWithTag("local-project-create").fetchSemanticsNode().boundsInRoot
            onNodeWithTag("local-project-refresh").assertDoesNotExist()
            assertEquals(32f, create.height, 1f)
            assertTrue(search.top >= create.top && search.bottom <= create.bottom)
            assertTrue(search.left >= header.left && create.right <= header.right)
            if (width == 1440) {
                assertTrue(search.left >= title.right)
                assertTrue(create.top <= title.bottom && create.bottom >= title.top)
            } else {
                assertTrue(search.top >= title.bottom)
            }
        }
    }

    @Test fun listRowBandsStaySingleLineForLongNamesAndPaths() {
        runSkikoComposeUiTest(size = Size(1440f, 900f)) {
            setContent { CompositionLocalProvider(LocalDensity provides Density(1f)) {
                HarnessTheme(HarnessThemeMode.Dark) {
                    Box(Modifier.fillMaxSize().padding(start = 336.dp)) {
                        LocalProjectsPage(ProjectsRecentDisplayData.projects(null), "", {}, {}, {}, {})
                    }
                }
            } }
            waitForIdle()
            val first = onNodeWithTag("local-project-row-project-0").fetchSemanticsNode().boundsInRoot
            val second = onNodeWithTag("local-project-row-project-1").fetchSemanticsNode().boundsInRoot
            assertEquals(70f, first.height, 1f)
            assertEquals(first.height, second.height, 1f)
        }
    }

    @Test fun projectsLongNameRootSearchAndPointerWheelReachLastOfTwentyFour() {
        runSkikoComposeUiTest(size = Size(600f, 800f)) {
            var query by mutableStateOf("")
            val state = ProjectsRecentDisplayData.projects(null)
            setContent { HarnessTheme(HarnessThemeMode.Light) {
                LocalProjectsPage(state, query, { query = it }, {}, {}, {})
            } }
            onNodeWithTag("local-project-row-project-0").assertTextContains(ProjectsRecentDisplayData.longName)
            projectsRecentWheelTo("local-projects-page", "local-project-row-project-23")
            onNodeWithTag("local-project-row-project-23").assertIsDisplayed()
            projectsRecentWheelTo("local-projects-page", "local-project-search", delta = -600f)
            onNodeWithTag("local-project-search").performTextReplacement("超长项目名称")
            onNodeWithTag("local-project-row-project-0").assertExists()
            onNodeWithTag("local-project-row-project-23").assertDoesNotExist()
            onNodeWithTag("local-project-search").performTextReplacement("${ProjectsRecentDisplayData.longRoot}/23")
            onNodeWithTag("local-project-row-project-23").assertExists()
            onNodeWithTag("local-project-row-project-0").assertDoesNotExist()
        }
    }

    @Test fun narrowDetailActionsWrapAndPointerStartUsesRealSelectedId() {
        val f = ProjectsRecentFixture()
        try {
            runSkikoComposeUiTest(size = Size(600f, 800f)) {
                val base = ProjectsRecentDisplayData.projects(ProjectsRecentDisplayData.binding(f.connection))
                val project = base.projects.first()
                val state = base.copy(snapshot = base.snapshot!!.copy(projects = listOf(project)))
                val starts = mutableListOf<LocalProjectId>()
                var pageDensity: Density? = null
                setContent { CompositionLocalProvider(LocalDensity provides Density(1f)) {
                    HarnessTheme(HarnessThemeMode.Light) {
                        pageDensity = LocalDensity.current
                        Box(Modifier.fillMaxSize().padding(start = 336.dp)) {
                            LocalProjectDetailPage(state, project.id, emptyList(), {}, { starts += it }, {}, {})
                        }
                    }
                } }
                projectsRecentWheelTo("local-project-detail", "local-project-bind")
                waitForIdle()
                mainClock.advanceTimeByFrame()
                waitForIdle()
                onNodeWithTag("local-project-name").assertTextEquals(project.name)
                onNodeWithTag("local-project-root").assertTextEquals(project.roots.single().path)
                val density = assertNotNull(pageDensity)
                assertEquals(1f, density.density)
                val startNode = onNodeWithTag("local-project-start").assertIsDisplayed().assertIsEnabled().fetchSemanticsNode()
                val bindNode = onNodeWithTag("local-project-bind").assertIsDisplayed().assertIsEnabled().fetchSemanticsNode()
                val start = startNode.boundsInRoot
                val bind = bindNode.boundsInRoot
                assertTrue(bind.top >= start.bottom,
                    "Compact content wraps action buttons: density=${density.density}, fontScale=${density.fontScale}, start=$start, bind=$bind")
                assertTrue(start.left >= 336f && start.right <= 600f && bind.right <= 600f)
                assertEquals(startNode.size.height.toFloat(), start.height, 1f)
                assertEquals(bindNode.size.height.toFloat(), bind.height, 1f)
                onNodeWithTag("local-project-start").projectsRecentPointerClick()
                assertEquals(listOf(project.id), starts)
            }
        } finally { f.close() }
    }


    @Test fun pickerLongNameScrollSelectionDismissAndOldCallbackAreFenced() {
        val f = ProjectsRecentFixture()
        try {
            runSkikoComposeUiTest(size = Size(600f, 800f)) {
                var state by mutableStateOf(ProjectsRecentDisplayData.projects(ProjectsRecentDisplayData.binding(f.connection)))
                var currentBinding by mutableStateOf(state.binding)
                val selected = mutableListOf<LocalProjectId?>()
                setContent { HarnessTheme(HarnessThemeMode.Light) { LocalProjectPicker(state, {
                    selected += it; state = state.copy(selectedProjectId = it)
                }, {}, true, currentBinding = currentBinding) } }
                val anchor = onNodeWithTag("local-project-picker-open").fetchSemanticsNode().boundsInRoot
                assertTrue(anchor.width <= 280f)
                onNodeWithTag("local-project-picker-open").projectsRecentPointerClick()
                onNodeWithTag("local-project-picker-item-project-0").assertIsSelected()
                val staleClick = onNodeWithTag("local-project-picker-item-project-0").fetchSemanticsNode().config[SemanticsActions.OnClick].action!!
                repeat(8) { onNodeWithTag("local-project-picker-menu").performMouseInput { moveTo(center); scroll(500f) } }
                onNodeWithTag("local-project-picker-item-project-23").assertIsDisplayed().projectsRecentPointerClick()
                onNodeWithTag("local-project-picker-menu").assertDoesNotExist()
                assertEquals(LocalProjectId("project-23"), selected.single())
                val retainedState = state
                onNodeWithTag("local-project-picker-open").projectsRecentPointerClick()
                // Change only the caller binding: the controller still owns its old binding/snapshot.
                runOnIdle { currentBinding = ProjectsRecentDisplayData.binding(f.connection, 2) }
                onNodeWithTag("local-project-picker-menu").assertDoesNotExist()
                onNodeWithTag("local-project-picker-open").assertTextEquals("默认工作目录").assertIsNotEnabled()
                onNodeWithTag("local-project-picker-root").assertDoesNotExist()
                onNodeWithTag("local-project-picker-item-project-0").assertDoesNotExist()
                onNodeWithTag("local-project-picker-item-project-23").assertDoesNotExist()
                onNodeWithText(ProjectsRecentDisplayData.longName).assertDoesNotExist()
                onNodeWithText(retainedState.selectedProject!!.roots.single().path).assertDoesNotExist()
                runOnIdle { invokeRetainedProjectsSemanticsAction(staleClick) }
                assertEquals(1, selected.size)
                assertEquals(retainedState, state)
                runOnIdle { currentBinding = currentBinding!!.copy(scope = LocalProjectScope(HostId("another-project-host"), 2)) }
                onNodeWithTag("local-project-picker-open").assertTextEquals("默认工作目录").assertIsNotEnabled()
                onNodeWithTag("local-project-picker-root").assertDoesNotExist()
                runOnIdle { invokeRetainedProjectsSemanticsAction(staleClick) }
                assertEquals(1, selected.size)
                assertEquals(retainedState, state)
            }
        } finally { f.close() }
    }

    @Test fun pickerFailedReadsAndRemovedOptionsRejectCapturedSelection() {
        val f = ProjectsRecentFixture()
        try {
            runSkikoComposeUiTest(size = Size(600f, 800f)) {
                val ready = ProjectsRecentDisplayData.projects(ProjectsRecentDisplayData.binding(f.connection))
                var state by mutableStateOf(ready)
                val selected = mutableListOf<LocalProjectId?>()
                setContent { HarnessTheme(HarnessThemeMode.Light) {
                    LocalProjectPicker(state, { selected += it }, {}, true, currentBinding = ready.binding)
                } }
                onNodeWithTag("local-project-picker-open").projectsRecentPointerClick()
                val staleClick = onNodeWithTag("local-project-picker-item-project-0").fetchSemanticsNode().config[SemanticsActions.OnClick].action!!
                for (phase in LocalProjectsPhase.entries.filter { it !in listOf(LocalProjectsPhase.Ready, LocalProjectsPhase.Empty) }) {
                    runOnIdle { state = ProjectsRecentDisplayData.projects(ready.binding, phase) }
                    assertEquals(ready.snapshot, state.snapshot, "The failed read keeps the controller snapshot")
                    onNodeWithTag("local-project-status-${phase.name.lowercase()}").assertExists()
                    onNodeWithTag("local-project-picker-open").assertTextEquals("默认工作目录").assertIsNotEnabled()
                    onNodeWithTag("local-project-picker-root").assertDoesNotExist()
                    onNodeWithTag("local-project-picker-item-project-0").assertDoesNotExist()
                    onNodeWithTag("local-project-picker-menu").assertDoesNotExist()
                    runOnIdle { invokeRetainedProjectsSemanticsAction(staleClick) }
                    assertTrue(selected.isEmpty())
                }
                runOnIdle { state = ready.copy(snapshot = ready.snapshot!!.copy(projects = ready.snapshot!!.projects.drop(1))) }
                onNodeWithTag("local-project-picker-open").assertIsEnabled()
                runOnIdle { invokeRetainedProjectsSemanticsAction(staleClick) }
                assertTrue(selected.isEmpty(), "A removed project cannot be selected by an old callback")
            }
        } finally { f.close() }
    }

    @Test fun detailFailedReadsHideRetainedSnapshotAndRejectStartBindAndOpen() {
        val f = ProjectsRecentFixture()
        try {
            runSkikoComposeUiTest(size = Size(600f, 800f)) {
                val ready = ProjectsRecentDisplayData.projects(ProjectsRecentDisplayData.binding(f.connection), memberships = true)
                val project = ready.projects.first()
                var state by mutableStateOf(ready)
                var starts = 0
                var binds = 0
                var opens = 0
                setContent { HarnessTheme(HarnessThemeMode.Light) {
                    LocalProjectDetailPage(state, project.id, ProjectsRecentDisplayData.sessions,
                        { binds++ }, { starts++ }, { opens++ }, {})
                } }
                val staleStart = onNodeWithTag("local-project-start").fetchSemanticsNode().config[SemanticsActions.OnClick].action!!
                val staleBind = onNodeWithTag("local-project-bind").fetchSemanticsNode().config[SemanticsActions.OnClick].action!!
                val sessionTag = "local-project-session-${ready.snapshot!!.memberships.first().session.id.value}"
                val staleOpen = onNodeWithTag(sessionTag).fetchSemanticsNode().config[SemanticsActions.OnClick].action!!
                for (phase in LocalProjectsPhase.entries.filter { it !in listOf(LocalProjectsPhase.Ready, LocalProjectsPhase.Empty) }) {
                    runOnIdle { state = ProjectsRecentDisplayData.projects(ready.binding, phase, memberships = true) }
                    assertEquals(ready.snapshot, state.snapshot)
                    onNodeWithTag("local-project-status-${phase.name.lowercase()}").assertExists()
                    onNodeWithTag("local-project-detail-unavailable").assertExists()
                    onNodeWithTag("local-project-name").assertDoesNotExist()
                    onNodeWithTag("local-project-root").assertDoesNotExist()
                    onNodeWithTag("local-project-start").assertDoesNotExist()
                    onNodeWithTag("local-project-bind").assertDoesNotExist()
                    onNodeWithTag(sessionTag).assertDoesNotExist()
                    runOnIdle {
                        invokeRetainedProjectsSemanticsAction(staleStart)
                        invokeRetainedProjectsSemanticsAction(staleBind)
                        invokeRetainedProjectsSemanticsAction(staleOpen)
                    }
                    assertEquals(0, starts)
                    assertEquals(0, binds)
                    assertEquals(0, opens)
                }
            }
        } finally { f.close() }
    }

    @Test fun editorBusyClosePreservesPendingThenExactRetryConfirmsOneDurableProject() {
        val f = ProjectsRecentFixture()
        val repository = ProjectsRecentUnknownCreate(f.repository)
        try {
            runSkikoComposeUiTest(size = Size(600f, 800f)) {
                var controller: LocalProjectsController? = null
                var open by mutableStateOf(true)
                setContent {
                    val scope = rememberCoroutineScope()
                    val c = remember { LocalProjectsController(scope, repository).also { controller = it } }
                    DisposableEffect(c) { onDispose { c.close() } }
                    LaunchedEffect(c) { c.bind(LocalProjectBinding(f.connection, LocalProjectScope(f.host, 1), ConnectionTransport.Local)) }
                    val state by c.state.collectAsState()
                    HarnessTheme(HarnessThemeMode.Light) {
                        if (open) LocalProjectEditorDialog(
                            state = state,
                            project = null,
                            onDismiss = { open = false },
                            onCreate = { c.create(it) },
                            onUpdate = { c.update(it) },
                            onRetryCreate = { c.retryCreate() },
                            onPickDirectories = { listOf(f.root.toString()) },
                        )
                    }
                }
                waitUntil(timeoutMillis = 10_000) { controller?.state?.value?.phase == LocalProjectsPhase.Empty }
                onNodeWithTag("local-project-name-input").performTextReplacement("Unknown result")
                onNodeWithTag("local-project-add-folder").projectsRecentPointerClick()
                val staleSave = onNodeWithTag("local-project-editor-save").fetchSemanticsNode().config[SemanticsActions.OnClick].action!!
                val staleClose = onNodeWithTag("local-project-editor-close").fetchSemanticsNode().config[SemanticsActions.OnClick].action!!
                onNodeWithTag("local-project-editor-save").projectsRecentPointerClick()
                onNodeWithTag("local-project-trust-confirm").projectsRecentPointerClick()
                waitUntil(timeoutMillis = 10_000) { repository.entered.isCompleted }
                onNodeWithTag("local-project-editor-save").assertIsNotEnabled().projectsRecentPointerClick()
                val pending = assertNotNull(controller!!.state.value.pendingCreate)
                onNodeWithTag("local-project-editor-close").projectsRecentPointerClick()
                assertEquals(pending, controller!!.state.value.pendingCreate)
                repository.release.complete(Unit)
                waitUntil(timeoutMillis = 10_000) { controller!!.state.value.mutation == null }
                assertEquals(1, f.snapshot().projects.size)
                runOnIdle { open = true }
                onNodeWithTag("local-project-editor-save").assertTextEquals("重试确认")
                onNodeWithTag("local-project-name-input").assertIsNotEnabled()
                onNodeWithTag("local-project-editor-save").projectsRecentPointerClick()
                waitUntil(timeoutMillis = 10_000) { controller!!.state.value.pendingCreate == null }
                assertEquals(listOf(pending, pending), repository.requests.toList())
                assertEquals(1, f.snapshot().projects.size)
                assertEquals(pending.requestId, f.snapshot().createReceipts.single().request.requestId)
                runOnIdle { controller!!.bind(LocalProjectBinding(f.connection, LocalProjectScope(f.host, 2), ConnectionTransport.Local)) }
                waitUntil(timeoutMillis = 10_000) { controller!!.state.value.phase == LocalProjectsPhase.Ready }
                runOnIdle {
                    invokeRetainedProjectsSemanticsAction(staleSave)
                    invokeRetainedProjectsSemanticsAction(staleClose)
                }
                assertEquals(2, repository.requests.size)
                assertTrue(open, "Old editor dismissal must not close the new binding's dialog")
            }
        } finally { repository.release.complete(Unit); f.close() }
    }

    @Test fun detailFullRootWrappedActionsAndUnavailableMembershipNeverRestore() {
        val f = ProjectsRecentFixture()
        try {
            runSkikoComposeUiTest(size = Size(600f, 800f)) {
                val state = ProjectsRecentDisplayData.projects(ProjectsRecentDisplayData.binding(f.connection), memberships = true)
                var opens = 0
                var clipboardText: (() -> String?)? = null
                setContent {
                    val clipboard = LocalClipboardManager.current
                    SideEffect { clipboardText = { clipboard.getText()?.text } }
                    HarnessTheme(HarnessThemeMode.Dark) { LocalProjectDetailPage(state, state.projects.first().id,
                        emptyList(), {}, {}, { opens++ }, {}) }
                }
                onNodeWithTag("local-project-name").assertTextEquals(state.projects.first().name)
                projectsRecentWheelTo("local-project-detail", "local-project-name")
                val nameScroll = onNodeWithTag("local-project-name").fetchSemanticsNode()
                    .config[androidx.compose.ui.semantics.SemanticsProperties.HorizontalScrollAxisRange].value()
                onNodeWithTag("local-project-name").performMouseInput { moveTo(center); scroll(800f, ScrollWheel.Horizontal) }
                assertTrue(onNodeWithTag("local-project-name").fetchSemanticsNode()
                    .config[androidx.compose.ui.semantics.SemanticsProperties.HorizontalScrollAxisRange].value() > nameScroll)
                onNodeWithTag("local-project-root").assertTextEquals(state.projects.first().roots.single().path)
                projectsRecentWheelTo("local-project-detail", "local-project-root-copy")
                onNodeWithTag("local-project-root-copy").projectsRecentPointerClick()
                runOnIdle { assertEquals(state.projects.first().roots.single().path, clipboardText!!()) }
                onNodeWithTag("local-project-memberships-not-live").assertExists()
                projectsRecentWheelTo("local-project-detail", "local-project-start")
                val start = onNodeWithTag("local-project-start").fetchSemanticsNode().boundsInRoot
                val bind = onNodeWithTag("local-project-bind").fetchSemanticsNode().boundsInRoot
                assertTrue(start.left >= 0f && start.right <= 600f && bind.left >= 0f && bind.right <= 600f)
                val nonLiveTag = "local-project-session-${state.snapshot!!.memberships.first().session.id.value}"
                projectsRecentWheelTo("local-project-detail", nonLiveTag)
                onNodeWithTag(nonLiveTag).projectsRecentPointerClick()
                assertEquals(0, opens)
            }
        } finally { f.close() }
    }

    @Test fun projectsListSortsByNameAndNoResultsOffersClearSearch() {
        val f = ProjectsRecentFixture()
        try {
            runSkikoComposeUiTest(size = Size(1440f, 900f)) {
                val base = ProjectsRecentDisplayData.projects(ProjectsRecentDisplayData.binding(f.connection), memberships = true)
                val zebra = base.projects[0].copy(id = LocalProjectId("z-proj"), name = "Zebra Project")
                val alpha = base.projects[1].copy(id = LocalProjectId("a-proj"), name = "Alpha Project")
                val state = base.copy(snapshot = base.snapshot!!.copy(projects = listOf(zebra, alpha)))
                var query by mutableStateOf("")
                setContent { HarnessTheme(HarnessThemeMode.Light) {
                    LocalProjectsPage(state, query, { query = it }, {}, {}, {})
                } }
                fun rowTop(id: String) = onNodeWithTag("local-project-row-$id").fetchSemanticsNode().boundsInRoot.top
                assertTrue(rowTop("z-proj") < rowTop("a-proj"), "Default order preserves snapshot order")
                onNodeWithTag("local-projects-sort-name").projectsRecentPointerClick()
                assertTrue(rowTop("a-proj") < rowTop("z-proj"), "First click sorts ascending by name")
                onNodeWithTag("local-projects-sort-name").projectsRecentPointerClick()
                assertTrue(rowTop("z-proj") < rowTop("a-proj"), "Second click sorts descending by name")
                onNodeWithTag("local-project-search").performTextReplacement("definitely-missing-project")
                onNodeWithTag("local-projects-no-results").assertExists()
                onNodeWithTag("local-project-search:clear").projectsRecentPointerClick()
                assertEquals("", query)
                onNodeWithTag("local-project-row-a-proj").assertExists()
            }
        } finally { f.close() }
    }

    @Test fun projectRowExpandsCurrentChatsAndDoubleClickStartsProject() {
        val fixture = ProjectsRecentFixture()
        try {
            runSkikoComposeUiTest(size = Size(1440f, 900f)) {
                val binding = ProjectsRecentDisplayData.binding(fixture.connection)
                var state by mutableStateOf(ProjectsRecentDisplayData.projects(binding, memberships = true))
                val project = state.projects.first()
                val session = ProjectsRecentDisplayData.sessions.first()
                val opened = mutableListOf<SessionSummary>()
                val started = mutableListOf<LocalProjectId>()
                setContent { HarnessTheme(HarnessThemeMode.Dark) {
                    LocalProjectsPage(state, "", {}, {}, {}, {},
                        liveSessions = listOf(session), onStart = { started += it }, onOpenSession = { opened += it })
                } }
                val row = onNodeWithTag("local-project-row-${project.id.value}")
                val chats = onNodeWithTag("local-project-chats-${project.id.value}")
                chats.assertDoesNotExist()
                row.projectsRecentPointerClick()
                chats.assertIsDisplayed()
                onNodeWithTag("local-project-list-session-${session.id.value}").projectsRecentPointerClick()
                val unloaded = ProjectsRecentDisplayData.sessions[1]
                onNodeWithTag("local-project-list-session-${unloaded.id.value}").assertHasNoClickAction()
                assertEquals(listOf(session), opened)
                onNodeWithTag("local-project-expand-${project.id.value}").projectsRecentPointerClick()
                chats.assertDoesNotExist()
                row.performMouseInput { doubleClick() }
                assertEquals(listOf(project.id), started)
                chats.assertDoesNotExist()
                row.projectsRecentPointerClick()
                chats.assertIsDisplayed()
                runOnIdle { state = state.copy(binding = binding.copy(scope = binding.scope.copy(generation = binding.scope.generation + 1))) }
                chats.assertDoesNotExist()
            }
        } finally { fixture.close() }
    }

    @Test fun projectDetailBackActionAndStatusRetryOnFailurePhase() {
        val f = ProjectsRecentFixture()
        try {
            runSkikoComposeUiTest(size = Size(1440f, 900f)) {
                val binding = ProjectsRecentDisplayData.binding(f.connection)
                var state by mutableStateOf(ProjectsRecentDisplayData.projects(binding, memberships = true))
                val project = state.projects.first()
                var backClicks = 0
                var refreshClicks = 0
                setContent { HarnessTheme(HarnessThemeMode.Light) {
                    LocalProjectDetailPage(
                        state = state,
                        id = project.id,
                        liveSessions = ProjectsRecentDisplayData.sessions,
                        onBindDirectory = {},
                        onStart = {},
                        onOpenSession = {},
                        onRefresh = { refreshClicks++ },
                        onBack = { backClicks++ },
                    )
                } }
                onNodeWithTag("local-project-back").projectsRecentPointerClick()
                assertEquals(1, backClicks)
                onNodeWithTag("local-project-detail-refresh").projectsRecentPointerClick()
                assertEquals(1, refreshClicks)
                runOnIdle { state = ProjectsRecentDisplayData.projects(binding, LocalProjectsPhase.Error, memberships = true) }
                onNodeWithTag("local-project-status-error").assertExists()
                onNodeWithTag("local-project-status-retry").projectsRecentPointerClick()
                assertEquals(2, refreshClicks)
            }
        } finally { f.close() }
    }

    @Test fun editorResetsDraftWhenBindingOrTargetProjectChangesAndPreservesOnDefinitiveFailure() {
        val f = ProjectsRecentFixture()
        try {
            runSkikoComposeUiTest(size = Size(800f, 700f)) {
                val binding1 = ProjectsRecentDisplayData.binding(f.connection, generation = 1)
                val binding2 = ProjectsRecentDisplayData.binding(f.connection, generation = 2)
                var state by mutableStateOf(ProjectsRecentDisplayData.projects(binding1))
                var target by mutableStateOf<LocalProject?>(null)
                var nextPicked = listOf("/missing/dir")
                setContent {
                    HarnessTheme(HarnessThemeMode.Dark) {
                        LocalProjectEditorDialog(
                            state = state,
                            project = target,
                            onDismiss = {},
                            onCreate = { req ->
                                state = state.copy(pendingCreate = req, mutation = LocalProjectMutation.Create)
                            },
                            onUpdate = { },
                            onRetryCreate = {},
                            onPickDirectories = { nextPicked },
                        )
                    }
                }
                onNodeWithTag("local-project-name-input").assertIsFocused().performTextReplacement("Draft Name")
                onNodeWithTag("local-project-add-folder").projectsRecentPointerClick()
                onNodeWithTag("local-project-editor-save").projectsRecentPointerClick()
                onNodeWithTag("local-project-trust-confirm").projectsRecentPointerClick()
                runOnIdle {
                    state = state.copy(
                        mutation = null,
                        pendingCreate = null,
                        mutationFailure = LocalProjectFailure.Rejected("目录不存在；请重新选择已有目录。"),
                    )
                }
                onNodeWithTag("local-project-name-input").assertTextEquals("Draft Name")
                onNodeWithTag("local-project-source-row-0").assertTextContains("dir")
                onNodeWithTag("local-project-editor-error").assertTextContains("目录不存在", substring = true)

                val projectA = state.projects[0]
                val projectB = state.projects[1]
                runOnIdle { target = projectA; state = state.copy(mutationFailure = null) }
                onNodeWithTag("local-project-name-input").assertTextEquals(projectA.name)
                nextPicked = listOf("/unsaved/edit")
                onNodeWithTag("local-project-add-folder").projectsRecentPointerClick()
                onNodeWithTag("local-project-source-row-1").assertTextContains("edit")
                runOnIdle { target = projectB }
                onNodeWithTag("local-project-name-input").assertTextEquals(projectB.name)
                onNodeWithTag("local-project-source-row-1").assertDoesNotExist()

                runOnIdle { target = null }
                onNodeWithTag("local-project-name-input").assertTextEquals("")
                    .performTextReplacement("Another Draft")
                runOnIdle { state = ProjectsRecentDisplayData.projects(binding2) }
                onNodeWithTag("local-project-name-input").assertTextEquals("")
                onNodeWithTag("local-project-sources-empty").assertIsDisplayed()
            }
        } finally { f.close() }
    }

    @Test fun loadingSkeletonAndErrorStatusFollowCodexLayoutUnderColumnHeader() {
        val f = ProjectsRecentFixture()
        try {
            runSkikoComposeUiTest(size = Size(1440f, 800f)) {
                val binding = ProjectsRecentDisplayData.binding(f.connection)
                var state by mutableStateOf(ProjectsRecentDisplayData.projects(binding, LocalProjectsPhase.Loading))
                var retries = 0
                setContent {
                    CompositionLocalProvider(LocalDensity provides Density(1f)) {
                        HarnessTheme(HarnessThemeMode.Light) {
                            LocalProjectsPage(
                                state = state,
                                query = "",
                                onQueryChange = {},
                                onCreate = {},
                                onRefresh = { retries++ },
                                onOpen = {},
                            )
                        }
                    }
                }
                val columnHeader = onNodeWithTag("local-projects-column-header").fetchSemanticsNode().boundsInRoot
                val skeleton = onNodeWithTag("local-project-status-loading").fetchSemanticsNode().boundsInRoot
                assertTrue(skeleton.top >= columnHeader.bottom - 1f)
                assertTrue(skeleton.height >= 280f && skeleton.height <= 290f, "Expected 4x70dp skeleton rows, got ${skeleton.height}")
                onNodeWithTag("local-project-status-retry").assertDoesNotExist()

                runOnIdle { state = ProjectsRecentDisplayData.projects(binding, LocalProjectsPhase.Error) }
                val errorTitle = onNodeWithTag("local-project-status-error").fetchSemanticsNode().boundsInRoot
                val retryButton = onNodeWithTag("local-project-status-retry").fetchSemanticsNode().boundsInRoot
                onNodeWithTag("local-project-status-error").assertTextEquals("无法加载项目")
                assertTrue(errorTitle.top >= columnHeader.bottom)
                assertTrue(retryButton.top >= errorTitle.bottom)
                assertTrue(kotlin.math.abs(errorTitle.center.x - columnHeader.center.x) <= 2f)
                assertTrue(kotlin.math.abs(retryButton.center.x - columnHeader.center.x) <= 2f)
                onNodeWithTag("local-project-status-retry").projectsRecentPointerClick()
                assertEquals(1, retries)
            }
        } finally { f.close() }
    }
}

private fun invokeRetainedProjectsSemanticsAction(action: () -> Boolean) {
    try {
        action()
    } catch (error: IllegalStateException) {
        if (error.message?.contains("Modifier node is not currently attached") != true) throw error
    }
}

@OptIn(ExperimentalTestApi::class)
private fun SemanticsNodeInteractionsProvider.projectsRecentHasTag(tag: String) = onAllNodesWithTag(tag).fetchSemanticsNodes().isNotEmpty()
