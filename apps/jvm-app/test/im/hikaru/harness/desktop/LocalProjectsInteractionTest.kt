package im.hikaru.harness.desktop

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.*
import androidx.compose.ui.test.v2.runSkikoComposeUiTest
import androidx.compose.ui.unit.Density
import im.hikaru.contracts.common.ApiResult
import im.hikaru.contracts.harness.identity.HostDescription
import im.hikaru.contracts.harness.identity.HostId
import im.hikaru.contracts.harness.protocol.ProtocolVersion
import im.hikaru.harness.api.gateway.ApiGateway
import im.hikaru.harness.api.gateway.host.HostDescribeEndpoint
import im.hikaru.harness.api.gateway.session.*
import im.hikaru.harness.client.app.HarnessApp
import im.hikaru.harness.client.connection.Connection
import im.hikaru.harness.client.connection.ConnectionTransport
import im.hikaru.harness.client.connection.SessionSummary as ClientSessionSummary
import im.hikaru.harness.client.projects.*
import im.hikaru.harness.client.settings.*
import im.hikaru.harness.desktop.connection.LocalConnection
import im.hikaru.harness.desktop.projects.DesktopLocalProjectReadResult
import im.hikaru.harness.desktop.projects.DesktopLocalProjectRepository
import im.hikaru.harness.desktop.projects.DesktopLocalProjectStore
import im.hikaru.harness.llm.Message
import im.hikaru.harness.session.SessionId
import im.hikaru.harness.session.api.SessionPrompt
import im.hikaru.harness.session.api.SessionPromptReceipt
import im.hikaru.harness.session.api.SessionSummary
import im.hikaru.harness.ui.foundation.HarnessThemeMode
import java.nio.file.Files
import java.nio.file.Path
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.CopyOnWriteArrayList
import kotlinx.coroutines.runBlocking
import kotlin.test.*

/** Real app, local transport, directory validation and durable store; only Session endpoints/model catalog are fixtures. */
@OptIn(ExperimentalTestApi::class)
class LocalProjectsInteractionTest {
    @Test
    fun commandMenuSearchReadsOnlyTheCurrentRegisteredProject() {
        val fixture = ProjectInteractionFixture()
        try {
            Files.writeString(fixture.root.resolve("search-target.kt"), "current project preview")
            Files.writeString(fixture.directory.resolve("outside.kt"), "outside project")
            runSkikoComposeUiTest(size = Size(1440f, 900f)) {
                setContent {
                    HarnessApp(
                        fixture.connection,
                        connectionTransport = ConnectionTransport.Local,
                        localProjectRepository = fixture.repository,
                        localProjectDirectoryPicker = { listOf(fixture.root.toString()) },
                        modelSettingsRepository = fixture.models,
                        projectFileSearch = im.hikaru.harness.desktop.projects.DesktopProjectFileSearch(fixture.repository),
                        themeMode = HarnessThemeMode.Light,
                    )
                }
                waitUntil(timeoutMillis = 10_000) {
                    onAllNodes(hasTestTag("local-project-picker-open") and isEnabled()).fetchSemanticsNodes().isNotEmpty()
                }
                onNodeWithTag("local-project-picker-open").performClick()
                onNodeWithTag("local-project-manage").performClick()
                waitUntil(timeoutMillis = 10_000) { onAllNodesWithTag("local-projects-empty").fetchSemanticsNodes().isNotEmpty() }
                onNodeWithTag("local-project-create").performClick()
                pickAndCreateProject("Search project")
                waitUntil(timeoutMillis = 10_000) { onAllNodesWithTag("local-project-editor-save").fetchSemanticsNodes().isEmpty() }
                onNodeWithTag("rail-home").performClick()
                waitUntil(timeoutMillis = 10_000) {
                    onAllNodes(hasTestTag("local-project-picker-open") and isEnabled()).fetchSemanticsNodes().isNotEmpty()
                }
                onNodeWithTag("new-task").performClick()
                onNodeWithTag("local-project-picker-open").assertTextEquals("Search project")
                onNodeWithTag("workspace-search-toggle").performClick()
                onNodeWithTag("workspace-command-input").performTextInput("搜索文件")
                onNodeWithTag("command-action-0").performClick()
                onNodeWithTag("workspace-command-menu").assertDoesNotExist()
                waitUntil(timeoutMillis = 10_000) {
                    onAllNodesWithTag("project-file-result-search-target.kt").fetchSemanticsNodes().isNotEmpty()
                }
                onNodeWithTag("project-file-result-outside.kt").assertDoesNotExist()
                onNodeWithTag("project-file-result-search-target.kt").performClick()
                waitUntil(timeoutMillis = 10_000) { onAllNodesWithTag("project-file-preview").fetchSemanticsNodes().isNotEmpty() }
                onNodeWithTag("project-file-preview").assertTextEquals("current project preview")
                assertTrue(fixture.creates.isEmpty())
                assertTrue(fixture.prompts.isEmpty())
            }
        } finally { fixture.close() }
    }

    @Test
    fun registerExistingDirectorySelectHomeProjectAndPersistConfirmedMembershipBeforePrompt() {
        val fixture = ProjectInteractionFixture()
        try {
            // A real alias proves that registration and session creation use the canonical root.
            val alias = Files.createSymbolicLink(fixture.directory.resolve("root-alias"), fixture.root)
            runSkikoComposeUiTest(size = Size(1440f, 900f)) {
                setContent {
                    HarnessApp(
                        fixture.connection,
                        connectionTransport = ConnectionTransport.Local,
                        localProjectRepository = fixture.repository,
                        localProjectDirectoryPicker = { listOf(alias.toString()) },
                        modelSettingsRepository = fixture.models,
                        themeMode = HarnessThemeMode.Light,
                    )
                }
                // Project management moved into the composer rail above the home editor.
                waitUntil(timeoutMillis = 10_000) {
                    onAllNodes(hasTestTag("local-project-picker-open") and isEnabled()).fetchSemanticsNodes().isNotEmpty()
                }
                onNodeWithTag("local-project-picker-open").performClick()
                onNodeWithTag("local-project-manage").performClick()
                waitUntil(timeoutMillis = 10_000) { onAllNodesWithTag("local-projects-empty").fetchSemanticsNodes().isNotEmpty() }
                onNodeWithTag("local-project-create").assertIsEnabled().performClick()
                pickAndCreateProject("Interaction project")
                waitUntil(timeoutMillis = 10_000) { onAllNodesWithTag("local-project-editor-save").fetchSemanticsNodes().isEmpty() }

                val registered = fixture.snapshot()
                val project = registered.projects.single()
                assertEquals(fixture.root.toRealPath().toString(), project.roots.single().path)
                assertEquals("Interaction project", project.name)
                assertEquals(alias.toString(), registered.createReceipts.single().request.directory)
                assertTrue(registered.memberships.isEmpty())
                assertTrue(fixture.creates.isEmpty())
                assertTrue(fixture.prompts.isEmpty())
                onNodeWithTag("local-project-row-${project.id.value}").assertExists()

                // Saving moved the shell to 项目, which owns no workspace navigator; return to the
                // home workspace before using its new-task entry.
                onNodeWithTag("rail-home").performClick()
                waitUntil(timeoutMillis = 10_000) {
                    onAllNodes(hasTestTag("local-project-picker-open") and isEnabled()).fetchSemanticsNodes().isNotEmpty()
                }
                onNodeWithTag("new-task").performClick()
                // Exercise both picker paths, rather than relying on create auto-selection.
                onNodeWithTag("local-project-picker-open").performClick()
                onNodeWithTag("local-project-picker-item-none").performClick()
                onNodeWithTag("local-project-picker-open").assertTextEquals("选择项目").performClick()
                // Picker entries are keyed by project id, not by display name.
                onNodeWithTag("local-project-picker-item-${project.id.value}").performClick()
                onNodeWithTag("local-project-picker-open").assertTextEquals(project.name)
                onNodeWithTag("live-composer-editor").performTextReplacement("Run in the selected real directory")
                chooseProjectInteractionModel()
                onNodeWithTag("live-composer-send").assertIsEnabled().performClick()
                waitUntil(timeoutMillis = 10_000) { fixture.prompts.size == 1 }
                waitUntil(timeoutMillis = 10_000) { onAllNodesWithTag("live-thread").fetchSemanticsNodes().isNotEmpty() }

                assertEquals(1, fixture.creates.size)
                assertEquals(fixture.root.toRealPath().toString(), fixture.creates.single().options.cwd)
                assertEquals(PROJECT_PROVIDER, fixture.creates.single().agentOptions.provider)
                assertEquals(PROJECT_MODEL, fixture.creates.single().agentOptions.model)
                assertEquals(fixture.sessions.single().id, fixture.prompts.single().id)
                assertTrue(fixture.membershipWasDurableAtPrompt, "Membership must commit before prompt is delivered")
                // A fresh store instance must recover the full typed summary, not just an in-memory flag.
                val persisted = fixture.snapshot()
                val membership = persisted.memberships.single()
                assertEquals(project.id, membership.projectId)
                assertEquals(fixture.sessions.single().id.value, membership.session.id.value)
                assertEquals(fixture.sessions.single().createdAt, membership.session.createdAt)
                assertEquals(fixture.sessions.single().cwd, membership.session.cwd)
                assertEquals(fixture.sessions.single().agentPreset, membership.session.agentPreset)
                assertEquals(1, persisted.projects.size)
                assertEquals(1, persisted.createReceipts.size)
                assertTrue(persisted.revision > registered.revision)
                assertTrue(Files.readString(fixture.storeFile).contains("\"schemaVersion\":1"))
            }
        } finally { fixture.close() }
    }

    @Test
    fun failedSessionAttachSurvivesSameConnectionReconnectAndRequiresExplicitRetryThenSend() {
        val fixture = ProjectInteractionFixture()
        val repository = FailFirstProjectAttachRepository(fixture.repository)
        val draft = "Keep this draft until explicit association retry and send"
        var connection by mutableStateOf<Connection?>(fixture.connection)
        try {
            runSkikoComposeUiTest(size = Size(1440f, 900f)) {
                setContent {
                    HarnessApp(
                        connection,
                        connectionTransport = ConnectionTransport.Local,
                        localProjectRepository = repository,
                        localProjectDirectoryPicker = { listOf(fixture.root.toString()) },
                        modelSettingsRepository = fixture.models,
                        themeMode = HarnessThemeMode.Light,
                    )
                }
                // Project management moved into the composer rail above the home editor.
                waitUntil(timeoutMillis = 10_000) {
                    onAllNodes(hasTestTag("local-project-picker-open") and isEnabled()).fetchSemanticsNodes().isNotEmpty()
                }
                onNodeWithTag("local-project-picker-open").performClick()
                onNodeWithTag("local-project-manage").performClick()
                waitUntil(timeoutMillis = 10_000) { onAllNodesWithTag("local-projects-empty").fetchSemanticsNodes().isNotEmpty() }
                onNodeWithTag("local-project-create").performClick()
                pickAndCreateProject("Retry association project")
                waitUntil(timeoutMillis = 10_000) { onAllNodesWithTag("local-project-editor-save").fetchSemanticsNodes().isEmpty() }
                val registered = fixture.snapshot()
                val project = registered.projects.single()
                val beforeAttach = Files.readAllBytes(fixture.storeFile)
                onNodeWithTag("rail-home").performClick()
                waitUntil(timeoutMillis = 10_000) {
                    onAllNodes(hasTestTag("local-project-picker-open") and isEnabled()).fetchSemanticsNodes().isNotEmpty()
                }
                onNodeWithTag("new-task").performClick()
                onNodeWithTag("local-project-picker-open").assertTextEquals(project.name)
                chooseProjectInteractionModel()
                onNodeWithTag("live-composer-editor").performTextReplacement(draft)
                onNodeWithTag("live-composer-send").assertIsEnabled().performClick()
                waitUntil(timeoutMillis = 10_000) {
                    onAllNodes(hasTestTag("local-project-attach-retry") and isEnabled()).fetchSemanticsNodes().isNotEmpty()
                }
                onNodeWithTag("live-thread").assertExists()
                onNodeWithTag("local-project-attach-pending").assertTextContains("关联未能确认", substring = true)
                onNodeWithTag("live-composer-send").assertIsEnabled()
                onNodeWithTag("live-composer-editor").assertTextContains(draft)
                val session = runBlocking { fixture.connection.session.list().single() }
                val originalTarget = repository.attachTargets.single()
                assertEquals(1, fixture.creates.size)
                assertEquals(fixture.root.toRealPath().toString(), session.cwd)
                assertEquals(session, repository.attachSessions.single())
                assertEquals(project.id, originalTarget.projectId)
                assertEquals(project.roots.single(), originalTarget.root)
                assertEquals(1, repository.validatedTargets.size)
                assertTrue(fixture.prompts.isEmpty())
                assertTrue(fixture.snapshot().memberships.isEmpty())
                assertContentEquals(beforeAttach, Files.readAllBytes(fixture.storeFile))

                // Recompose the same app through a temporary disconnect, retaining its Host.
                runOnIdle { connection = null }
                waitUntil(timeoutMillis = 10_000) {
                    onAllNodes(hasTestTag("local-project-attach-retry") and isNotEnabled()).fetchSemanticsNodes().isNotEmpty()
                }
                onNodeWithTag("local-project-attach-pending").assertExists()
                onNodeWithTag("local-project-attach-retry").assertIsNotEnabled()
                onNodeWithTag("live-composer-send").assertIsEnabled()
                onNodeWithTag("live-composer-editor").assertTextContains(draft)
                assertEquals(listOf(session.id.value), fixture.sessions.map { it.id.value })
                assertEquals(1, repository.attachTargets.size)
                assertEquals(1, repository.validatedTargets.size)
                assertTrue(fixture.prompts.isEmpty())

                runOnIdle { connection = fixture.connection }
                waitUntil(timeoutMillis = 10_000) {
                    repository.loadedBindings.any { it.scope.generation != originalTarget.binding.scope.generation } &&
                        onAllNodes(hasTestTag("local-project-attach-retry") and isEnabled()).fetchSemanticsNodes().isNotEmpty()
                }
                val restoredBinding = repository.loadedBindings.last()
                assertSame(fixture.connection, restoredBinding.connection)
                assertEquals(originalTarget.binding.scope.hostId, restoredBinding.scope.hostId)
                assertEquals(fixture.host, restoredBinding.scope.hostId)
                assertEquals(ConnectionTransport.Local, restoredBinding.transport)
                assertTrue(restoredBinding.scope.generation > originalTarget.binding.scope.generation)
                onNodeWithTag("local-project-attach-pending").assertTextContains("关联未能确认", substring = true)
                onNodeWithTag("live-composer-send").assertIsEnabled()
                onNodeWithTag("live-composer-editor").assertTextContains(draft)
                assertEquals(1, repository.attachTargets.size, "Reconnect must not automatically attach")
                assertEquals(1, repository.validatedTargets.size, "Reconnect must not automatically revalidate")
                assertEquals(1, fixture.creates.size)
                assertEquals(listOf(session.id.value), fixture.sessions.map { it.id.value })
                assertTrue(fixture.prompts.isEmpty())
                assertContentEquals(beforeAttach, Files.readAllBytes(fixture.storeFile))

                onNodeWithTag("local-project-attach-retry").assertIsEnabled().performClick()
                waitUntil(timeoutMillis = 10_000) {
                    onAllNodesWithTag("local-project-attach-pending").fetchSemanticsNodes().isEmpty() &&
                        onAllNodes(hasTestTag("live-composer-send") and isEnabled()).fetchSemanticsNodes().isNotEmpty()
                }
                assertEquals(2, repository.validatedTargets.size)
                assertEquals(2, repository.attachTargets.size)
                val revalidated = repository.validatedTargets.last()
                val retriedTarget = repository.attachTargets.last()
                assertTrue(revalidated.binding.sameOwner(restoredBinding))
                assertTrue(retriedTarget.binding.sameOwner(restoredBinding))
                assertEquals(project.id, revalidated.projectId)
                assertEquals(originalTarget.root, revalidated.root)
                assertEquals(revalidated.projectId, retriedTarget.projectId)
                assertEquals(revalidated.root, retriedTarget.root)
                assertNotNull(retriedTarget.controllerEpoch)
                assertNotEquals(originalTarget.controllerEpoch, retriedTarget.controllerEpoch)
                assertEquals(listOf(session, session), repository.attachSessions.toList())
                val persisted = fixture.snapshot()
                val membership = persisted.memberships.single()
                assertEquals(project.id, membership.projectId)
                assertEquals(session, membership.session)
                assertEquals(registered.projects.map { it.copy(updatedAtEpochMillis = 0L) }, persisted.projects.map { it.copy(updatedAtEpochMillis = 0L) })
                assertTrue(persisted.projects.single().updatedAtEpochMillis >= registered.projects.single().updatedAtEpochMillis)
                assertEquals(registered.createReceipts, persisted.createReceipts)
                assertTrue(persisted.revision > registered.revision)
                onNodeWithTag("local-project-attach-pending").assertDoesNotExist()
                onNodeWithTag("local-project-attach-retry").assertDoesNotExist()
                onNodeWithTag("live-composer-editor").assertTextContains(draft)
                onNodeWithTag("live-composer-send").assertIsEnabled()
                assertTrue(fixture.prompts.isEmpty(), "Association retry must only unlock explicit send")
                assertEquals(1, fixture.creates.size)
                assertEquals(listOf(session.id.value), fixture.sessions.map { it.id.value })

                onNodeWithTag("live-composer-send").performClick()
                waitUntil(timeoutMillis = 10_000) { fixture.prompts.size == 1 }
                waitForIdle()
                assertEquals(session.id.value, fixture.prompts.single().id.value)
                assertEquals(1, fixture.creates.size, "Explicit send must reuse the original session")
                assertEquals(listOf(session.id.value), fixture.sessions.map { it.id.value })
                assertEquals(2, repository.attachTargets.size)
                assertEquals(2, repository.validatedTargets.size)
                assertTrue(fixture.membershipWasDurableAtPrompt)
                assertEquals(listOf(membership), fixture.snapshot().memberships)
            }
        } finally { fixture.close() }
    }

    @Test
    fun missingDirectoryRegistrationShowsFailureAndDoesNotCreateDirectorySessionOrPrompt() {
        val fixture = ProjectInteractionFixture()
        try {
            val missing = fixture.directory.resolve("does-not-exist")
            runSkikoComposeUiTest(size = Size(1440f, 900f)) {
                setContent {
                    HarnessApp(
                        fixture.connection,
                        connectionTransport = ConnectionTransport.Local,
                        localProjectRepository = fixture.repository,
                        localProjectDirectoryPicker = { listOf(missing.toString()) },
                        modelSettingsRepository = fixture.models,
                    )
                }
                // Project management moved into the composer rail above the home editor.
                waitUntil(timeoutMillis = 10_000) {
                    onAllNodes(hasTestTag("local-project-picker-open") and isEnabled()).fetchSemanticsNodes().isNotEmpty()
                }
                onNodeWithTag("local-project-picker-open").performClick()
                onNodeWithTag("local-project-manage").performClick()
                waitUntil(timeoutMillis = 10_000) { onAllNodesWithTag("local-projects-empty").fetchSemanticsNodes().isNotEmpty() }
                onNodeWithTag("local-project-create").performClick()
                onNodeWithTag("local-project-directory-input").assertDoesNotExist()
                onNodeWithTag("local-project-editor-save").assertIsNotEnabled()
                pickAndCreateProject("Invalid project")
                waitUntil(timeoutMillis = 10_000) { onAllNodesWithTag("local-project-editor-error").fetchSemanticsNodes().isNotEmpty() }
                onNodeWithTag("local-project-editor-error").assertTextContains("目录不存在", substring = true)
                onNodeWithTag("local-project-name-input").assertTextEquals("Invalid project")
                onNodeWithTag("local-project-source-row-0").assertTextContains("does-not-exist")
                onNodeWithTag("local-project-editor-save").assertIsEnabled()
                onNodeWithTag("local-project-editor-close").performClick()
                onNodeWithTag("local-projects-empty").assertExists()
                assertTrue(fixture.snapshot().projects.isEmpty())
                assertTrue(fixture.snapshot().createReceipts.isEmpty())
                assertTrue(fixture.creates.isEmpty())
                assertTrue(fixture.prompts.isEmpty())
                assertFalse(Files.exists(missing))
                assertFalse(Files.exists(fixture.storeFile), "Rejected registration must not commit a success document")
            }
        } finally { fixture.close() }
    }

    @Test
    fun selectedDirectoryDeletedBeforeSendPreservesDraftAndHasZeroCreateAndPromptCalls() {
        val fixture = ProjectInteractionFixture()
        try {
            runSkikoComposeUiTest(size = Size(1440f, 900f)) {
                setContent {
                    HarnessApp(
                        fixture.connection,
                        connectionTransport = ConnectionTransport.Local,
                        localProjectRepository = fixture.repository,
                        localProjectDirectoryPicker = { listOf(fixture.root.toString()) },
                        modelSettingsRepository = fixture.models,
                    )
                }
                // Project management moved into the composer rail above the home editor.
                waitUntil(timeoutMillis = 10_000) {
                    onAllNodes(hasTestTag("local-project-picker-open") and isEnabled()).fetchSemanticsNodes().isNotEmpty()
                }
                onNodeWithTag("local-project-picker-open").performClick()
                onNodeWithTag("local-project-manage").performClick()
                waitUntil(timeoutMillis = 10_000) { onAllNodesWithTag("local-projects-empty").fetchSemanticsNodes().isNotEmpty() }
                onNodeWithTag("local-project-create").performClick()
                pickAndCreateProject("Removed root")
                waitUntil(timeoutMillis = 10_000) { onAllNodesWithTag("local-project-editor-save").fetchSemanticsNodes().isEmpty() }
                val before = Files.readAllBytes(fixture.storeFile)
                onNodeWithTag("rail-home").performClick()
                waitUntil(timeoutMillis = 10_000) {
                    onAllNodes(hasTestTag("local-project-picker-open") and isEnabled()).fetchSemanticsNodes().isNotEmpty()
                }
                onNodeWithTag("new-task").performClick()
                onNodeWithTag("local-project-picker-open").assertTextEquals("Removed root")
                chooseProjectInteractionModel()
                onNodeWithTag("live-composer-editor").performTextReplacement("Keep this draft when cwd is invalid")
                Files.delete(fixture.root)
                onNodeWithTag("live-composer-send").assertIsEnabled().performClick()
                waitUntil(timeoutMillis = 10_000) { onAllNodesWithTag("local-project-prepare-error").fetchSemanticsNodes().isNotEmpty() }
                onNodeWithTag("local-project-prepare-error").assertTextContains("目录不存在", substring = true)
                onNodeWithTag("live-home").assertExists()
                onNodeWithTag("live-thread").assertDoesNotExist()
                onNodeWithTag("live-composer-editor").assertTextContains("Keep this draft when cwd is invalid")
                assertTrue(fixture.creates.isEmpty())
                assertTrue(fixture.prompts.isEmpty())
                assertTrue(fixture.sessions.isEmpty())
                assertTrue(fixture.snapshot().memberships.isEmpty())
                assertContentEquals(before, Files.readAllBytes(fixture.storeFile))
                assertFalse(Files.exists(fixture.root))
            }
        } finally { fixture.close() }
    }

    @Test
    fun productionShellProjectsListUsesFull1344WidthAt2560AndStaysUsableWhenNarrow() {
        val fixture = ProjectInteractionFixture()
        try {
            runSkikoComposeUiTest(size = Size(2560f, 1214f)) {
                setContent {
                    CompositionLocalProvider(LocalDensity provides Density(1f)) {
                        HarnessApp(
                            fixture.connection,
                            connectionTransport = ConnectionTransport.Local,
                            localProjectRepository = fixture.repository,
                            localProjectDirectoryPicker = { listOf(fixture.root.toString()) },
                            modelSettingsRepository = fixture.models,
                            themeMode = HarnessThemeMode.Dark,
                        )
                    }
                }
                waitUntil(timeoutMillis = 10_000) {
                    onAllNodes(hasTestTag("local-project-picker-open") and isEnabled()).fetchSemanticsNodes().isNotEmpty()
                }
                onNodeWithTag("local-project-picker-open").performClick()
                onNodeWithTag("local-project-manage").performClick()
                waitUntil(timeoutMillis = 10_000) { onAllNodesWithTag("local-projects-empty").fetchSemanticsNodes().isNotEmpty() }
                assertEquals(1344f, onNodeWithTag("local-project-header").fetchSemanticsNode().boundsInRoot.width, 1f)
                onNodeWithTag("local-project-create").performClick()
                pickAndCreateProject("Wide Shell Project")
                waitUntil(timeoutMillis = 10_000) { onAllNodesWithTag("local-project-editor-save").fetchSemanticsNodes().isEmpty() }
                val project = fixture.snapshot().projects.single()
                val header = onNodeWithTag("local-project-header").fetchSemanticsNode().boundsInRoot
                val columns = onNodeWithTag("local-projects-column-header").fetchSemanticsNode().boundsInRoot
                val row = onNodeWithTag("local-project-row-${project.id.value}").fetchSemanticsNode().boundsInRoot
                val nameGroup = onNodeWithTag("local-project-name-group-${project.id.value}", useUnmergedTree = true).fetchSemanticsNode().boundsInRoot
                val updated = onNodeWithTag("local-project-updated-${project.id.value}", useUnmergedTree = true).fetchSemanticsNode().boundsInRoot
                val menu = onNodeWithTag("local-project-menu-${project.id.value}").fetchSemanticsNode().boundsInRoot
                assertEquals(1344f, header.width, 1f)
                assertEquals(1344f, columns.width, 1f)
                assertEquals(1344f, row.width, 1f)
                assertEquals(70f, row.height, 1f)
                assertEquals(1120f, nameGroup.width, 2f)
                assertEquals(64f, updated.width, 2f)
                assertTrue(menu.right <= row.right + 1f && menu.left > row.left + 1200f,
                    "Trailing menu anchor should sit at the right edge of the 1344px row: row=$row, menu=$menu")
                onNodeWithTag("local-project-refresh").assertDoesNotExist()
                onNodeWithTag("local-project-pin-${project.id.value}").assertIsDisplayed().assertIsEnabled()
            }
            runSkikoComposeUiTest(size = Size(600f, 800f)) {
                setContent {
                    CompositionLocalProvider(LocalDensity provides Density(1f)) {
                        HarnessApp(fixture.connection, connectionTransport = ConnectionTransport.Local,
                            localProjectRepository = fixture.repository, modelSettingsRepository = fixture.models,
                            themeMode = HarnessThemeMode.Dark)
                    }
                }
                waitUntil(timeoutMillis = 10_000) {
                    onAllNodes(hasTestTag("local-project-picker-open") and isEnabled()).fetchSemanticsNodes().isNotEmpty()
                }
                if (onAllNodesWithTag("navigator-scrim", useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty()) {
                    onNodeWithTag("navigator-scrim", useUnmergedTree = true).performMouseInput {
                        click(androidx.compose.ui.geometry.Offset(width - 12f, centerY))
                    }
                    waitUntil(timeoutMillis = 10_000) {
                        onAllNodesWithTag("navigator-overlay", useUnmergedTree = true).fetchSemanticsNodes().isEmpty()
                    }
                }
                onNodeWithTag("local-project-picker-open").performClick()
                onNodeWithTag("local-project-manage").performClick()
                val project = fixture.snapshot().projects.single()
                waitUntil(timeoutMillis = 10_000) {
                    onAllNodesWithTag("local-project-row-${project.id.value}").fetchSemanticsNodes().isNotEmpty()
                }
                val header = onNodeWithTag("local-project-header").fetchSemanticsNode().boundsInRoot
                val search = onNodeWithTag("local-project-search").fetchSemanticsNode().boundsInRoot
                val row = onNodeWithTag("local-project-row-${project.id.value}").fetchSemanticsNode().boundsInRoot
                assertTrue(header.right <= 600f && search.right <= 600f && row.right <= 600f)
                onNodeWithTag("local-project-create").assertIsDisplayed().assertIsEnabled()
                onNodeWithTag("local-project-menu-${project.id.value}").assertIsDisplayed().assertIsEnabled()
            }
        } finally { fixture.close() }
    }

    @Test
    fun createValidationFailurePreservesDraftAllowsCorrectionCancelClearsAndEditPersists() {
        val fixture = ProjectInteractionFixture()
        val secondRoot = Files.createDirectory(fixture.directory.resolve("second-source-root"))
        val missing = fixture.directory.resolve("missing-root")
        var nextPicked = listOf(missing.toString())
        try {
            runSkikoComposeUiTest(size = Size(1440f, 900f)) {
                setContent {
                    CompositionLocalProvider(LocalDensity provides Density(1f)) {
                        HarnessApp(
                            fixture.connection,
                            connectionTransport = ConnectionTransport.Local,
                            localProjectRepository = fixture.repository,
                            localProjectDirectoryPicker = { nextPicked },
                            modelSettingsRepository = fixture.models,
                            themeMode = HarnessThemeMode.Dark,
                        )
                    }
                }
                waitUntil(timeoutMillis = 10_000) {
                    onAllNodes(hasTestTag("local-project-picker-open") and isEnabled()).fetchSemanticsNodes().isNotEmpty()
                }
                onNodeWithTag("local-project-picker-open").performClick()
                onNodeWithTag("local-project-manage").performClick()
                waitUntil(timeoutMillis = 10_000) { onAllNodesWithTag("local-projects-empty").fetchSemanticsNodes().isNotEmpty() }

                onNodeWithTag("local-project-create").performClick()
                val dialogBounds = onNodeWithTag("local-project-editor-dialog").fetchSemanticsNode().boundsInRoot
                assertEquals(520f, dialogBounds.width, 1f)
                onNodeWithTag("local-project-editor-dismiss").assertIsDisplayed().assertIsEnabled()
                onNodeWithTag("local-project-name-input").assertIsFocused()
                onNodeWithTag("local-project-directory-input").assertDoesNotExist()
                onNodeWithTag("local-project-sources-empty").assertIsDisplayed()
                onNodeWithTag("local-project-device-selector").assertIsDisplayed().performClick()
                onNodeWithTag("local-project-device-menu").assertIsDisplayed()
                onNodeWithTag("local-project-device-local").assertIsDisplayed().assertTextContains("此电脑")
                onNodeWithTag("local-project-device-remote-section").assertIsDisplayed().assertTextEquals("远程设备")
                onNodeWithTag("local-project-device-remote-empty").assertIsDisplayed().assertTextEquals("未连接任何远程主机")
                onNodeWithTag("local-project-device-add-remote").assertIsDisplayed().assertIsEnabled().assertTextContains("添加远程主机")
                onNodeWithTag("local-project-device-local").performClick()
                onNodeWithTag("local-project-device-menu").assertDoesNotExist()
                onNodeWithTag("local-project-editor-save").assertIsNotEnabled()
                val cancelBounds = onNodeWithTag("local-project-editor-close").fetchSemanticsNode().boundsInRoot
                val saveBounds = onNodeWithTag("local-project-editor-save").fetchSemanticsNode().boundsInRoot
                assertTrue(saveBounds.left >= cancelBounds.right, "Primary button should appear to the right of cancel")

                // Even with a name entered, create stays disabled until at least one source folder is added.
                onNodeWithTag("local-project-name-input").performTextReplacement("Recoverable Project")
                onNodeWithTag("local-project-editor-save").assertIsNotEnabled()

                // Pick a missing folder, trust dialog opens; cancel keeps draft, confirm triggers validation error & preserves draft.
                nextPicked = listOf(missing.toString())
                onNodeWithTag("local-project-add-folder").performClick()
                onNodeWithTag("local-project-source-row-0").assertTextContains("missing-root")
                onNodeWithTag("local-project-editor-save").assertIsEnabled().performClick()
                onNodeWithTag("local-project-trust-dialog").assertIsDisplayed()
                onNodeWithTag("local-project-trust-paths").assertTextContains(missing.toString(), substring = true)
                onNodeWithTag("local-project-trust-cancel").performClick()
                onNodeWithTag("local-project-trust-dialog").assertDoesNotExist()
                onNodeWithTag("local-project-name-input").assertTextEquals("Recoverable Project")
                onNodeWithTag("local-project-source-row-0").assertTextContains("missing-root")

                onNodeWithTag("local-project-editor-save").performClick()
                onNodeWithTag("local-project-trust-confirm").performClick()
                waitUntil(timeoutMillis = 10_000) { onAllNodesWithTag("local-project-editor-error").fetchSemanticsNodes().isNotEmpty() }
                onNodeWithTag("local-project-editor-error").assertTextContains("目录不存在", substring = true)
                onNodeWithTag("local-project-name-input").assertTextEquals("Recoverable Project")
                onNodeWithTag("local-project-source-row-0").assertTextContains("missing-root")

                // Cancel and reopen clears unsaved create draft and previous validation error.
                onNodeWithTag("local-project-editor-close").performClick()
                onNodeWithTag("local-project-editor-dialog").assertDoesNotExist()
                onNodeWithTag("local-project-create").performClick()
                onNodeWithTag("local-project-name-input").assertIsFocused().assertTextEquals("")
                onNodeWithTag("local-project-sources-empty").assertIsDisplayed()
                onNodeWithTag("local-project-editor-error").assertDoesNotExist()

                // Reproduce failure, replace invalid source via remove + add valid folder, then trust & create.
                onNodeWithTag("local-project-name-input").performTextReplacement("Recoverable Project")
                nextPicked = listOf(missing.toString())
                onNodeWithTag("local-project-add-folder").performClick()
                onNodeWithTag("local-project-editor-save").performClick()
                onNodeWithTag("local-project-trust-confirm").performClick()
                waitUntil(timeoutMillis = 10_000) { onAllNodesWithTag("local-project-editor-error").fetchSemanticsNodes().isNotEmpty() }
                onNodeWithTag("local-project-source-remove-0").performClick()
                onNodeWithTag("local-project-sources-empty").assertIsDisplayed()
                nextPicked = listOf(fixture.root.toString())
                onNodeWithTag("local-project-add-folder").performClick()
                onNodeWithTag("local-project-editor-save").assertIsEnabled().performClick()
                onNodeWithTag("local-project-trust-confirm").performClick()
                waitUntil(timeoutMillis = 10_000) { onAllNodesWithTag("local-project-editor-dialog").fetchSemanticsNodes().isEmpty() }

                val created = fixture.snapshot().projects.single()
                assertEquals("Recoverable Project", created.name)
                assertEquals(fixture.root.toRealPath().toString(), created.primaryRoot.path)

                // Edit project: rename, add second source folder, promote second to primary, verify trust lists only new folder.
                onNodeWithTag("local-project-menu-${created.id.value}").performClick()
                onNodeWithTag("local-project-menu-edit-${created.id.value}").performClick()
                onNodeWithTag("local-project-editor-dialog").assertIsDisplayed()
                onNodeWithTag("local-project-name-input").assertTextEquals("Recoverable Project")
                    .performTextReplacement("Renamed Multi-Source Project")
                nextPicked = listOf(secondRoot.toString())
                onNodeWithTag("local-project-add-folder").performClick()
                onNodeWithTag("local-project-source-row-0").assertTextContains("existing-root")
                onNodeWithTag("local-project-source-row-1").assertTextContains("second-source-root")
                onNodeWithTag("local-project-source-primary", useUnmergedTree = true).assertIsDisplayed()
                onNodeWithTag("local-project-source-set-primary-1").performClick()
                onNodeWithTag("local-project-source-row-0").assertTextContains("second-source-root")
                onNodeWithTag("local-project-source-row-1").assertTextContains("existing-root")

                onNodeWithTag("local-project-editor-save").performClick()
                onNodeWithTag("local-project-trust-dialog").assertIsDisplayed()
                onNodeWithTag("local-project-trust-paths").assertTextContains(secondRoot.toString(), substring = true)
                onNodeWithTag("local-project-trust-cancel").performClick()
                onNodeWithTag("local-project-trust-dialog").assertDoesNotExist()
                onNodeWithTag("local-project-name-input").assertTextEquals("Renamed Multi-Source Project")

                onNodeWithTag("local-project-editor-save").performClick()
                onNodeWithTag("local-project-trust-confirm").performClick()
                waitUntil(timeoutMillis = 10_000) { onAllNodesWithTag("local-project-editor-dialog").fetchSemanticsNodes().isEmpty() }

                val edited = fixture.snapshot().projects.single()
                assertEquals("Renamed Multi-Source Project", edited.name)
                assertEquals(
                    listOf(LocalProjectRoot(secondRoot.toRealPath().toString()), LocalProjectRoot(fixture.root.toRealPath().toString())),
                    edited.roots,
                )

                // Reopen edit verifies persisted rename & dual-source primary order; test pin & remove confirmation too.
                onNodeWithTag("local-project-menu-${edited.id.value}").performClick()
                onNodeWithTag("local-project-menu-edit-${edited.id.value}").performClick()
                onNodeWithTag("local-project-name-input").assertTextEquals("Renamed Multi-Source Project")
                onNodeWithTag("local-project-source-row-0").assertTextContains("second-source-root")
                onNodeWithTag("local-project-source-row-1").assertTextContains("existing-root")
                onNodeWithTag("local-project-editor-remove").performClick()
                onNodeWithTag("local-project-remove-dialog").assertIsDisplayed()
                onNodeWithTag("local-project-remove-cancel").performClick()
                onNodeWithTag("local-project-remove-dialog").assertDoesNotExist()
                onNodeWithTag("local-project-editor-close").performClick()

                // Pin & unpin persist, then remove from row menu removes project without deleting files on disk.
                onNodeWithTag("local-project-pin-${edited.id.value}").performClick()
                waitUntil(timeoutMillis = 10_000) { fixture.snapshot().projects.single().pinned }
                onNodeWithTag("local-project-menu-${edited.id.value}").performClick()
                onNodeWithTag("local-project-menu-remove-${edited.id.value}").performClick()
                onNodeWithTag("local-project-remove-confirm").performClick()
                waitUntil(timeoutMillis = 10_000) { onAllNodesWithTag("local-projects-empty").fetchSemanticsNodes().isNotEmpty() }
                assertTrue(fixture.snapshot().projects.isEmpty())
                assertTrue(Files.exists(fixture.root) && Files.exists(secondRoot))

                // Clicking 添加远程主机 in the device menu dismisses the editor and opens Settings > Connections.
                onNodeWithTag("local-project-create").performClick()
                onNodeWithTag("local-project-device-selector").performClick()
                onNodeWithTag("local-project-device-add-remote").performClick()
                waitUntil(timeoutMillis = 10_000) { onAllNodesWithTag("settings-panel-connections").fetchSemanticsNodes().isNotEmpty() }
                onNodeWithTag("local-project-editor-dialog").assertDoesNotExist()
            }
        } finally { fixture.close() }
    }

    @Test
    fun searchQueryUpdatesListWithoutChangingPageIdentityOrLosingFocusSortAndExpansion() {
        val fixture = ProjectInteractionFixture()
        val dirZ = Files.createDirectory(fixture.directory.resolve("zebra-source-dir"))
        val dirA = Files.createDirectory(fixture.directory.resolve("alpha-source-dir"))
        var nextPicked = listOf(dirZ.toString())
        try {
            runSkikoComposeUiTest(size = Size(1440f, 900f)) {
                setContent {
                    CompositionLocalProvider(LocalDensity provides Density(1f)) {
                        HarnessApp(
                            fixture.connection,
                            connectionTransport = ConnectionTransport.Local,
                            localProjectRepository = fixture.repository,
                            localProjectDirectoryPicker = { nextPicked },
                            modelSettingsRepository = fixture.models,
                            themeMode = HarnessThemeMode.Dark,
                        )
                    }
                }
                waitUntil(timeoutMillis = 10_000) {
                    onAllNodes(hasTestTag("local-project-picker-open") and isEnabled()).fetchSemanticsNodes().isNotEmpty()
                }
                onNodeWithTag("local-project-picker-open").performClick()
                onNodeWithTag("local-project-manage").performClick()
                waitUntil(timeoutMillis = 10_000) { onAllNodesWithTag("local-projects-empty").fetchSemanticsNodes().isNotEmpty() }

                nextPicked = listOf(dirZ.toString())
                onNodeWithTag("local-project-create").performClick()
                pickAndCreateProject("Zebra Project")
                waitUntil(timeoutMillis = 10_000) { onAllNodesWithTag("local-project-editor-dialog").fetchSemanticsNodes().isEmpty() }

                nextPicked = listOf(dirA.toString())
                onNodeWithTag("local-project-create").performClick()
                pickAndCreateProject("Alpha Project")
                waitUntil(timeoutMillis = 10_000) { onAllNodesWithTag("local-project-editor-dialog").fetchSemanticsNodes().isEmpty() }

                val projects = fixture.snapshot().projects
                val zebra = projects.first { it.name == "Zebra Project" }
                val alpha = projects.first { it.name == "Alpha Project" }
                fun rowTop(id: LocalProjectId) = onNodeWithTag("local-project-row-${id.value}").fetchSemanticsNode().boundsInRoot.top

                onNodeWithTag("local-projects-sort-name").performClick()
                assertTrue(rowTop(alpha.id) < rowTop(zebra.id))
                onNodeWithTag("local-project-row-${alpha.id.value}").performClick()
                onNodeWithTag("local-project-chats-${alpha.id.value}").assertIsDisplayed()

                onNodeWithTag("local-project-search").performClick().assertIsFocused().performTextInput("Alpha")
                onNodeWithTag("local-project-search").assertIsFocused()
                onNodeWithTag("local-project-row-${alpha.id.value}").assertIsDisplayed()
                onNodeWithTag("local-project-chats-${alpha.id.value}").assertIsDisplayed()
                onNodeWithTag("local-project-row-${zebra.id.value}").assertDoesNotExist()

                onNodeWithTag("local-project-search").performTextReplacement("zebra-source-dir")
                onNodeWithTag("local-project-search").assertIsFocused()
                onNodeWithTag("local-project-row-${zebra.id.value}").assertIsDisplayed()
                onNodeWithTag("local-project-row-${alpha.id.value}").assertDoesNotExist()

                onNodeWithTag("local-project-search").performTextReplacement("no-match")
                onNodeWithTag("local-project-search").assertIsFocused()
                onNodeWithTag("local-projects-column-header").assertIsDisplayed()
                onNodeWithTag("local-projects-no-results").assertIsDisplayed()
                onNodeWithTag("local-project-row-${alpha.id.value}").assertDoesNotExist()
                onNodeWithTag("local-project-row-${zebra.id.value}").assertDoesNotExist()

                onNodeWithTag("local-project-search:clear").performClick()
                onNodeWithTag("local-project-row-${alpha.id.value}").assertIsDisplayed()
                onNodeWithTag("local-project-row-${zebra.id.value}").assertIsDisplayed()
                assertTrue(rowTop(alpha.id) < rowTop(zebra.id), "Search must keep sort order without remounting Projects page")
                onNodeWithTag("local-project-chats-${alpha.id.value}").assertIsDisplayed()

                // Pinning Zebra floats it above Alpha even under ascending name sort.
                onNodeWithTag("local-project-pin-${zebra.id.value}").performClick()
                waitUntil(timeoutMillis = 10_000) { fixture.snapshot().project(zebra.id)?.pinned == true }
                assertTrue(rowTop(zebra.id) < rowTop(alpha.id), "Pinned project must float above unpinned projects")
            }
        } finally { fixture.close() }
    }
}

private fun SemanticsNodeInteractionsProvider.pickAndCreateProject(name: String) {
    onNodeWithTag("local-project-name-input").performTextReplacement(name)
    onNodeWithTag("local-project-add-folder").performClick()
    onNodeWithTag("local-project-editor-save").performClick()
    if (onAllNodesWithTag("local-project-trust-confirm").fetchSemanticsNodes().isNotEmpty()) {
        onNodeWithTag("local-project-trust-confirm").performClick()
    }
}

private fun SemanticsNodeInteractionsProvider.chooseProjectInteractionModel() {
    onNodeWithTag("live-composer-model").assertIsEnabled().performClick()
    onAllNodesWithTag("live-composer-model-select").fetchSemanticsNodes().singleOrNull()?.let {
        onNodeWithTag("live-composer-model-select").performClick()
    }
    onNodeWithTag("menu:conversation-model:${PROJECT_PROVIDER.length}:$PROJECT_PROVIDER:${PROJECT_MODEL.length}:$PROJECT_MODEL")
        .performClick().assertIsSelected()
    onNodeWithTag("live-composer-model-popup", useUnmergedTree = true)
        .performKeyInput { pressKey(androidx.compose.ui.input.key.Key.Escape) }
}

private const val PROJECT_PROVIDER = "projects-test-provider"
private const val PROJECT_MODEL = "projects-test-model"

private class ProjectInteractionFixture {
    val directory: Path = Files.createTempDirectory("local-projects-ui-").toRealPath()
    val root: Path = Files.createDirectory(directory.resolve("existing-root"))
    val storeFile: Path = directory.resolve("projects.json")
    val host = HostId("projects-ui-local-host")
    val gateway = ApiGateway()
    val connection = LocalConnection(gateway)
    val repository = DesktopLocalProjectRepository(host, DesktopLocalProjectStore(storeFile), expectedConnection = connection)
    val sessions = CopyOnWriteArrayList<SessionSummary>()
    val creates = CopyOnWriteArrayList<SessionCreateRequest>()
    val prompts = CopyOnWriteArrayList<SessionPromptRequest>()
    private val histories = ConcurrentHashMap<SessionId, List<Message>>()
    @Volatile var membershipWasDurableAtPrompt = false
        private set
    val models = ModelSettingsRepository(ProjectInteractionModels()).also { runBlocking { it.load() } }

    init {
        runBlocking {
            gateway.register(HostDescribeEndpoint) {
                ApiResult(ApiResult.SUCCESS_CODE, data = HostDescription(ProtocolVersion.Current, host, "Projects local fixture"))
            }
            gateway.register(SessionListEndpoint) { ApiResult(ApiResult.SUCCESS_CODE, data = sessions.toList()) }
            gateway.register(SessionCreateEndpoint) { request ->
                creates += request
                val summary = SessionSummary(request.id ?: SessionId("created-project-session"), 123L, request.options.cwd, "fixture-preset")
                sessions += summary
                ApiResult(ApiResult.SUCCESS_CODE, data = summary)
            }
            gateway.register(SessionHistoryEndpoint) { id ->
                ApiResult(ApiResult.SUCCESS_CODE, data = histories[id].orEmpty())
            }
            gateway.register(SessionPromptEndpoint) { request ->
                val summary = sessions.single { it.id == request.id }
                val saved = assertIs<DesktopLocalProjectReadResult.Ready>(
                    DesktopLocalProjectStore(storeFile).read(LocalProjectOwner(host))).snapshot
                membershipWasDurableAtPrompt = saved.memberships.any {
                    it.session.id.value == summary.id.value && it.session.createdAt == summary.createdAt &&
                        it.session.cwd == summary.cwd && it.session.agentPreset == summary.agentPreset
                }
                histories[request.id] = listOf(request.message)
                val prompt: SessionPrompt = object : SessionPrompt {
                    override val receipt = SessionPromptReceipt(request.id, request.message.id.value)
                    override suspend fun awaitIdle() = Unit
                }
                prompts += request
                ApiResult(ApiResult.SUCCESS_CODE, data = prompt)
            }
            gateway.register(SessionCancelEndpoint) { ApiResult(ApiResult.SUCCESS_CODE, data = Unit) }
        }
    }

    fun snapshot(): LocalProjectSnapshot = runBlocking {
        assertIs<DesktopLocalProjectReadResult.Ready>(DesktopLocalProjectStore(storeFile).read(LocalProjectOwner(host))).snapshot
    }

    // Called after runSkikoComposeUiTest returns, so composition and controller jobs are disposed first.
    fun close() { directory.toFile().deleteRecursively() }
}

/** Real directory/store behavior, with one deliberate failure before durable attach. */
private class FailFirstProjectAttachRepository(
    private val delegate: LocalProjectRepository,
) : LocalProjectRepository by delegate {
    val loadedBindings = CopyOnWriteArrayList<LocalProjectBinding>()
    val validatedTargets = CopyOnWriteArrayList<ValidatedLocalProjectTarget>()
    val attachTargets = CopyOnWriteArrayList<ValidatedLocalProjectTarget>()
    val attachSessions = CopyOnWriteArrayList<ClientSessionSummary>()

    override suspend fun list(binding: LocalProjectBinding, isCurrent: () -> Boolean): LocalProjectsResult {
        val result = delegate.list(binding, isCurrent)
        if (result is LocalProjectsResult.Ready) loadedBindings += binding
        return result
    }

    override suspend fun validateRoot(
        binding: LocalProjectBinding, id: LocalProjectId, root: LocalProjectRoot, isCurrent: () -> Boolean,
    ): LocalProjectRootResult {
        val result = delegate.validateRoot(binding, id, root, isCurrent)
        if (result is LocalProjectRootResult.Ready) validatedTargets += result.target
        return result
    }

    override suspend fun attachSession(
        target: ValidatedLocalProjectTarget, session: ClientSessionSummary, isCurrent: () -> Boolean,
    ): LocalProjectWriteResult {
        attachTargets += target
        attachSessions += session
        return if (attachTargets.size == 1) {
            LocalProjectWriteResult.Failed(LocalProjectFailure.Error("Deliberate first project association failure"))
        } else delegate.attachSession(target, session, isCurrent)
    }
}

private class ProjectInteractionModels : ModelSettingsBackend {
    override suspend fun read() = ModelSettingsSnapshot(
        providers = listOf(ConfigurableProvider(
            id = PROJECT_PROVIDER, displayName = "Projects test catalog", active = true,
            configuration = ProviderConfiguration(PROJECT_PROVIDER, modelIds = listOf(PROJECT_MODEL)),
            models = listOf(ProviderModel(PROJECT_MODEL, "Projects test model")),
        )), available = true, unavailableReason = null,
    )
    override suspend fun save(configuration: ProviderConfiguration, expectedRevision: Long): Unit = error("Read-only test catalog")
    override suspend fun remove(providerId: String, expectedRevision: Long): Unit = error("Read-only test catalog")
    override suspend fun setCredential(name: String, value: String): Unit = error("Read-only test catalog")
}
