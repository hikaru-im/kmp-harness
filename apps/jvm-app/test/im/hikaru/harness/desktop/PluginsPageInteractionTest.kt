@file:OptIn(androidx.compose.ui.test.ExperimentalTestApi::class, androidx.compose.ui.ExperimentalComposeUiApi::class)

package im.hikaru.harness.desktop

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Size
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import im.hikaru.harness.client.app.HarnessTitleStripState
import im.hikaru.harness.client.app.LocalHarnessTitleStrip
import im.hikaru.harness.ui.foundation.HarnessButton
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.*
import androidx.compose.ui.test.v2.runSkikoComposeUiTest
import im.hikaru.harness.client.account.AppSession
import im.hikaru.harness.client.account.AppSessionStore
import im.hikaru.harness.client.account.BackendTenant
import im.hikaru.harness.client.account.MemberAccount
import im.hikaru.harness.client.account.MemberIdentity
import im.hikaru.harness.client.account.MemberTransport
import im.hikaru.harness.client.app.HarnessApp
import im.hikaru.harness.client.app.HarnessDestination
import im.hikaru.harness.client.connection.Connection
import im.hikaru.harness.client.connection.ConnectionTransport
import im.hikaru.harness.client.plugins.*
import im.hikaru.harness.ui.foundation.HarnessThemeMode
import java.nio.file.Files
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.runBlocking
import kotlin.test.*

/** Complete app routes and controller; navigation/confirm/cancel always use mouse input. */
class PluginsPageInteractionTest {
    @Test fun mouseSearchDetailAndBackAtBothWidths() {
        listOf(Size(1440f, 900f), Size(600f, 800f)).forEach { size ->
            runSkikoComposeUiTest(size = size) {
                val repository = PluginsPageFixtureRepository()
                val connection = PluginsPageTestConnection("search-host")
                setContent {
                    val app = @Composable {
                        HarnessApp(connection,
                            initialDestination = HarnessDestination.PluginInventory, installedPluginRepository = repository,
                            connectionTransport = ConnectionTransport.Local, themeMode = HarnessThemeMode.Light)
                    }
                    if (size.width == 600f) PluginsPageWindow(content = app) else app()
                }
                pluginsPageAwaitEnabled("plugins-search")
                pluginsPageAssertNavigator(pushed = size.width == 1440f)
                onNodeWithTag("plugins-enabled-only").assertDoesNotExist()
                onNodeWithTag("plugins-add-local").assertDoesNotExist()
                onNodeWithTag("plugins-empty-state").assertExists()
                pluginsPageMouseClick("plugins-search")
                onNodeWithTag("plugins-search").performTextInput("Plugin 1")
                pluginsPageSettle()
                onNodeWithTag("plugins-search").assertTextContains("Plugin 1")
                if (size.width == 600f) {
                    pluginsPageToggleNavigator()
                    pluginsPageSettle()
                }
                onAllNodesWithTag("plugins-installed:search-host-1").onFirst().assertIsDisplayed()
                onAllNodesWithTag("plugins-installed:search-host-0").assertCountEquals(0)
                onAllNodesWithTag("plugins-installed:search-host-1").onFirst().performClick()
                pluginsPageAwaitEnabled("plugin-set-enabled")
                pluginsPageAssertNavigator(pushed = size.width == 1440f)
                onNodeWithTag("plugin-detail-name").assertTextEquals("Plugin 1")
                pluginsPageMouseClick("plugin-detail-back")
                pluginsPageAssertNavigator(pushed = size.width == 1440f)
                onNodeWithTag("plugins-search").assertTextContains("Plugin 1")
            }
        }
    }

    @Test fun managementCategoriesStayHonestAtBothWidths() {
        listOf(Size(1440f, 900f), Size(600f, 800f)).forEach { size ->
            runSkikoComposeUiTest(size = size) {
                val repository = PluginsPageFixtureRepository()
                val connection = PluginsPageTestConnection("categories-${size.width}")
                setContent {
                    val app = @Composable {
                        HarnessApp(connection,
                            initialDestination = if (size.width == 600f) HarnessDestination.Account
                            else HarnessDestination.PluginInventory,
                            installedPluginRepository = repository,
                            connectionTransport = ConnectionTransport.Local, themeMode = HarnessThemeMode.Light)
                    }
                    if (size.width == 600f) PluginsPageWindow(content = app) else app()
                }
                if (size.width == 600f) {
                    pluginsPageAwaitTag("app-rail")
                    pluginsPageMouseClick("rail-plugins")
                    pluginsPageAwaitEnabled("plugins-search")
                    pluginsPageToggleNavigator()
                    pluginsPageSettle()
                } else {
                    pluginsPageAwaitEnabled("plugins-search")
                }
                pluginsPageAwaitTag("plugins-management-tab-plugins")
                onAllNodesWithTag("plugins-management-tab-plugins")
                    .assertAll(isSelected()).assertAll(isEnabled())
                listOf("apps", "skills", "marketplace", "mcps").forEach { category ->
                    onAllNodesWithTag("plugins-management-tab-$category").assertCountEquals(0)
                }
                onAllNodesWithTag("plugins-installed:categories-${size.width}-0")
                    .onFirst()
                    .assertIsDisplayed()
                if (size.width == 600f) pluginsPageToggleNavigator()
            }
        }
    }

    @Test fun compactPluginsRouteFloatsItsNavigatorAndKeepsTheRail() =
        runSkikoComposeUiTest(size = Size(600f, 800f)) {
            val repository = PluginsPageFixtureRepository()
            val connection = PluginsPageTestConnection("compact")
            setContent { PluginsPageWindow { HarnessApp(connection, initialDestination = HarnessDestination.Account,
                installedPluginRepository = repository, connectionTransport = ConnectionTransport.Local) } }
            pluginsPageAwaitTag("app-rail")
            pluginsPageMouseClick("rail-plugins")
            pluginsPageAwaitEnabled("plugins-search")
            pluginsPageAssertNavigator(pushed = false)

            pluginsPageToggleNavigator()
            pluginsPageSettle()
            onNodeWithTag("navigator-scrim").assertIsDisplayed()
            onNodeWithTag("plugins-navigator").assertIsDisplayed()
            pluginsPageToggleNavigator()
            pluginsPageSettle()
            pluginsPageAssertNavigator(pushed = false)

            val gate = CompletableDeferred<Unit>()
            val readsBefore = repository.listReads.size
            runOnIdle { repository.readGate = gate }
            pluginsPageMouseClick("plugins-refresh")
            waitUntil(timeoutMillis = 5_000) { repository.listReads.size > readsBefore }
            pluginsPageToggleNavigator()
            onNodeWithTag("navigator-scrim").assertIsDisplayed()
            runOnIdle { repository.readGate = null; gate.complete(Unit) }
            pluginsPageAwaitEnabled("plugins-search")
            onNodeWithTag("navigator-scrim").assertIsDisplayed()
            onNodeWithTag("navigator-overlay").assertIsDisplayed()

            onAllNodesWithTag("plugins-installed:compact-1").onFirst().performClick()
            pluginsPageAwaitEnabled("plugin-set-enabled")
            pluginsPageAssertNavigator(pushed = false)
        }


    @Test fun pushedNavigatorSelectionsAndRoutesPreserveUserMode() =
        runSkikoComposeUiTest(size = Size(1440f, 900f)) {
            val repository = PluginsPageFixtureRepository()
            val connection = PluginsPageTestConnection("pushed")
            setContent { PluginsPageWindow { HarnessApp(connection, initialDestination = HarnessDestination.PluginInventory,
                installedPluginRepository = repository, connectionTransport = ConnectionTransport.Local) } }
            pluginsPageAwaitEnabled("plugins-search")
            pluginsPageAssertNavigator(pushed = true)

            pluginsPageToggleNavigator()
            pluginsPageSettle()
            pluginsPageAssertNavigator(pushed = false)
            pluginsPageMouseClick("plugins-open-settings")
            pluginsPageAwaitTag("settings-plugins-page")
            pluginsPageMouseClick("settings-plugin-row-pushed-1")
            pluginsPageAwaitEnabled("plugin-set-enabled")
            pluginsPageAssertNavigator(pushed = false)
            pluginsPageMouseClick("plugin-detail-back")
            pluginsPageAssertNavigator(pushed = false)
            pluginsPageToggleNavigator()
            pluginsPageSettle()
            pluginsPageAssertNavigator(pushed = true)
        }

    @Test fun realDiskPluginStartsDisabledEnablesAndRemovalKeepsSource() {
        PluginsPageTestSupport().use { fixture ->
            val manifestBytes = Files.readAllBytes(fixture.manifest)
            val skillBytes = Files.readAllBytes(fixture.skill)
            val registered = runBlocking {
                val empty = fixture.service.read()
                fixture.service.registerLocal(fixture.source.toString(), empty.revision)
            }.plugins.single()
            assertFalse(registered.enabled)
            assertEquals(fixture.source.toString(), registered.source)
            assertEquals("Review the temporary workspace", registered.skills.single().description)
            runSkikoComposeUiTest(size = Size(600f, 800f)) {
                setContent { PluginsPageWindow { HarnessApp(fixture.connection, initialDestination = HarnessDestination.PluginInventory,
                    installedPluginRepository = fixture.repository, connectionTransport = ConnectionTransport.Local,
                    themeMode = HarnessThemeMode.Dark) } }
                pluginsPageAwaitEnabled("plugins-search")
                onNodeWithTag("plugins-add-local").assertDoesNotExist()
                pluginsPageMouseClick("plugins-open-settings")
                pluginsPageAwaitTag("settings-plugins-page")
                pluginsPageMouseClick("settings-plugin-row-" + registered.id)
                pluginsPageAwaitEnabled("plugin-set-enabled")
                onNodeWithTag("plugin-set-enabled").assertTextEquals("启用")
                pluginsPageMouseClick("plugin-set-enabled")
                waitUntil(timeoutMillis = 5_000) { onAllNodes(hasTestTag("plugin-set-enabled") and hasText("停用") and isEnabled())
                    .fetchSemanticsNodes().isNotEmpty() }
                assertTrue(runBlocking { fixture.service.read() }.plugins.single().enabled)
                pluginsPageMouseClick("plugin-detail-more")
                pluginsPageAwaitTag("plugin-remove-registration")
                pluginsPageMouseClick("plugin-remove-registration")
                onNodeWithText("源目录和源文件都会保留", substring = true).assertIsDisplayed()
                pluginsPageMouseClick("plugin-remove-cancel")
                onNodeWithTag("plugin-remove-confirm").assertDoesNotExist()
                assertEquals(1, runBlocking { fixture.service.read() }.plugins.size)
                pluginsPageMouseClick("plugin-detail-more")
                pluginsPageAwaitTag("plugin-remove-registration")
                pluginsPageMouseClick("plugin-remove-registration")
                pluginsPageMouseClick("plugin-remove-confirm")
                waitUntil(timeoutMillis = 5_000) { onAllNodesWithTag("plugin-remove-confirm").fetchSemanticsNodes().isEmpty() }
                if (onAllNodesWithTag("plugin-detail-back").fetchSemanticsNodes().isNotEmpty()) {
                    pluginsPageWheelTo("plugin-detail-list", "plugin-detail-back", -300f)
                    pluginsPageMouseClick("plugin-detail-back")
                }
                onNodeWithTag("plugins-empty-state").assertExists()
                onAllNodes(hasTestTag("harness-toast-info") and
                    hasAnyDescendant(hasText("已移除登记；源目录和源文件均已保留。")), useUnmergedTree = true)
                    .assertCountEquals(1)
                assertTrue(runBlocking { fixture.service.read() }.plugins.isEmpty())
            }
            assertTrue(Files.isRegularFile(fixture.inventoryFile))
            assertContentEquals(manifestBytes, Files.readAllBytes(fixture.manifest))
            assertContentEquals(skillBytes, Files.readAllBytes(fixture.skill))
        }
    }

    @Test fun hostReplacementAndDisconnectHideDataAndDialogs() =
        runSkikoComposeUiTest(size = Size(1440f, 900f)) {
            val repository = PluginsPageFixtureRepository()
            var connection: Connection? by mutableStateOf(PluginsPageTestConnection("scope-first"))
            setContent { HarnessApp(connection, initialDestination = HarnessDestination.PluginInventory,
                installedPluginRepository = repository, connectionTransport = ConnectionTransport.Local) }
            pluginsPageAwaitEnabled("plugins-search")
            onNodeWithTag("plugins-installed:scope-first-0").assertExists()
            val gate = CompletableDeferred<Unit>()
            runOnIdle { repository.readGate = gate; connection = PluginsPageTestConnection("scope-second") }
            onNodeWithTag("plugins-installed:scope-first-0").assertDoesNotExist()
            onNodeWithText("正在读取插件信息…").assertExists()
            runOnIdle { repository.readGate = null; gate.complete(Unit) }
            pluginsPageAwaitEnabled("plugins-search")
            pluginsPageMouseClick("plugins-installed:scope-second-0")
            pluginsPageAwaitEnabled("plugin-detail-more")
            pluginsPageMouseClick("plugin-detail-more")
            pluginsPageAwaitEnabled("plugin-remove-registration")
            pluginsPageMouseClick("plugin-remove-registration")
            runOnIdle { connection = PluginsPageTestConnection("scope-third") }
            waitUntil(timeoutMillis = 5_000) { onAllNodesWithTag("plugin-remove-confirm").fetchSemanticsNodes().isEmpty() }
            onNodeWithText("主机：scope-second").assertDoesNotExist()
            onNodeWithTag("plugins-installed:scope-second-0").assertDoesNotExist()
            runOnIdle { connection = null }
            onNodeWithTag("plugin-detail-name").assertDoesNotExist()
            onNodeWithTag("plugin-remove-confirm").assertDoesNotExist()
            if (onAllNodesWithTag("plugin-detail-back").fetchSemanticsNodes().isNotEmpty()) {
                pluginsPageMouseClick("plugin-detail-back")
            }
            onNodeWithTag("plugins-search").assertIsNotEnabled()
            onNodeWithTag("plugins-refresh").assertIsNotEnabled()
        }

    @Test fun failedReadIsErrorAndExplicitRefreshRecovers() {
        PluginsPageTestSupport().use { fixture ->
            val repository = PluginsPageReadFaults(fixture.repository).apply { failReads = true }
            runSkikoComposeUiTest(size = Size(1440f, 900f)) {
                setContent { HarnessApp(fixture.connection, initialDestination = HarnessDestination.PluginInventory,
                    installedPluginRepository = repository, connectionTransport = ConnectionTransport.Local) }
                waitUntil(timeoutMillis = 5_000) { onAllNodesWithText("Test plugin read failed").fetchSemanticsNodes().isNotEmpty() }
                onNodeWithTag("plugins-empty-state").assertDoesNotExist()
                onNode(hasText("重试") and hasAnyAncestor(hasTestTag("error-state"))).assertExists()
                onAllNodesWithText("Retry").assertCountEquals(0)
                onNodeWithTag("plugins-search").assertIsNotEnabled()
                runOnIdle { repository.failReads = false }
                pluginsPageMouseClick("plugins-refresh")
                pluginsPageAwaitEnabled("plugins-search")
                onNodeWithTag("plugins-empty-state").assertExists()
                onNodeWithText("未安装任何插件").assertExists()
            }
        }
    }

    @Test fun unavailableAndReadOnlyConnectionsDisableManagement() {
        runSkikoComposeUiTest(size = Size(1440f, 900f)) {
            val connection = PluginsPageTestConnection("unavailable")
            setContent { HarnessApp(connection,
                initialDestination = HarnessDestination.PluginInventory) }
            waitUntil(timeoutMillis = 5_000) { onAllNodesWithText("插件服务不可用").fetchSemanticsNodes().isNotEmpty() }
            onNodeWithText("插件服务不可用").assertExists()
            onNodeWithTag("plugins-search").assertIsNotEnabled()
            onNodeWithTag("plugins-refresh").assertIsNotEnabled()
            onNodeWithTag("plugins-add-local").assertDoesNotExist()
        }
        listOf(ConnectionTransport.Local, ConnectionTransport.Relay).forEach { transport ->
            val account = if (transport == ConnectionTransport.Relay) pluginsPageRelayAccount() else null
            try {
                val relayIdentity = account?.state?.value?.session?.identity
                if (transport == ConnectionTransport.Relay) assertNotNull(relayIdentity)
                runSkikoComposeUiTest(size = Size(1440f, 900f)) {
                    val delegate = PluginsPageFixtureRepository()
                    val repository: InstalledPluginRepository = if (transport == ConnectionTransport.Local)
                        object : InstalledPluginRepository {
                            override val canRead = true
                            override suspend fun listInstalled(scope: PluginScope) = delegate.listInstalled(scope)
                            override suspend fun readDetail(scope: PluginScope, id: PluginId) = delegate.readDetail(scope, id)
                        } else delegate
                    val connection = PluginsPageTestConnection("readonly")
                    setContent { HarnessApp(connection, account = account,
                        initialDestination = HarnessDestination.PluginInventory, installedPluginRepository = repository,
                        connectionTransport = transport) }
                    waitUntil(timeoutMillis = 5_000) { delegate.listReads.isNotEmpty() }
                    assertEquals("readonly", delegate.listReads.last().hostId.value)
                    assertEquals(relayIdentity, account?.state?.value?.session?.identity)
                    assertEquals(relayIdentity?.let { PluginAccountId(it.toString()) }, delegate.listReads.last().accountId)
                    pluginsPageAwaitEnabled("plugins-search")
                    onNodeWithTag("plugins-add-local").assertDoesNotExist()
                    pluginsPageMouseClick("plugins-installed:readonly-0")
                    waitUntil(timeoutMillis = 5_000) { onAllNodesWithTag("plugin-detail-name").fetchSemanticsNodes().isNotEmpty() }
                    onNodeWithTag("plugin-set-enabled").assertDoesNotExist()
                    onNodeWithTag("plugin-detail-more").assertDoesNotExist()
                    onNodeWithTag("plugin-remove-registration").assertDoesNotExist()
                }
            } finally {
                account?.let { runBlocking { it.shutdown() } }
            }
        }
    }

    @Test fun mouseWheelReachesDetailCompleteSkillAndAppValues() =
        runSkikoComposeUiTest(size = Size(1440f, 900f)) {
            val repository = PluginsPageFixtureRepository(24)
            val connection = PluginsPageTestConnection("scroll")
            setContent { HarnessApp(connection,
                initialDestination = HarnessDestination.PluginInventory, installedPluginRepository = repository,
                connectionTransport = ConnectionTransport.Local) }
            pluginsPageAwaitEnabled("plugins-search")
            onNodeWithTag("plugins-installed:scroll-23").performScrollTo().performClick()
            pluginsPageAwaitEnabled("plugin-set-enabled")
            pluginsPageWheelTo("plugin-detail-list", "plugin-skill-0-expand")
            pluginsPageMouseClick("plugin-skill-0-expand")
            pluginsPageWheelTo("plugin-detail-list", "plugin-skill-0-description-reader")
            val description = onNodeWithTag("plugin-skill-0-description-reader", useUnmergedTree = true)
            description.performMouseInput { moveTo(center); scroll(240f) }
            waitForIdle()
            assertTrue(description.fetchSemanticsNode().config[SemanticsProperties.VerticalScrollAxisRange].value() > 0f)
            onNodeWithTag("plugin-skill-0-description", useUnmergedTree = true)
                .assertTextEquals(PluginsPageDisplayData.longDescription)
            pluginsPageWheelTo("plugin-detail-list", "plugin-skill-0-name", -200f)
            val skill = onNodeWithTag("plugin-skill-0-name", useUnmergedTree = true)
            skill.performMouseInput { moveTo(center); scroll(500f, ScrollWheel.Horizontal) }
            waitForIdle()
            assertTrue(skill.fetchSemanticsNode().config[SemanticsProperties.HorizontalScrollAxisRange].value() > 0f)
            skill.assertTextEquals(PluginsPageDisplayData.longSkillName)
            pluginsPageWheelTo("plugin-detail-list", "plugin-app-0-name")
            val app = onNodeWithTag("plugin-app-0-name", useUnmergedTree = true)
            app.performMouseInput { moveTo(center); scroll(500f, ScrollWheel.Horizontal) }
            waitForIdle()
            assertTrue(app.fetchSemanticsNode().config[SemanticsProperties.HorizontalScrollAxisRange].value() > 0f)
            app.assertTextEquals(PluginsPageDisplayData.longAppName)
        }

    @Test fun settingsPluginsTabTogglesEnabledAndBrowsesBackToDirectory() {
        PluginsPageTestSupport().use { fixture ->
            runSkikoComposeUiTest(size = Size(1440f, 900f)) {
                val seeded = runBlocking {
                    val empty = fixture.service.read()
                    fixture.service.registerLocal(fixture.source.toString(), empty.revision)
                }.plugins.single()
                setContent {
                    HarnessApp(
                        fixture.connection,
                        initialDestination = HarnessDestination.PluginInventory,
                        installedPluginRepository = fixture.repository,
                        connectionTransport = ConnectionTransport.Local,
                        themeMode = HarnessThemeMode.Light,
                    )
                }
                pluginsPageAwaitEnabled("plugins-open-settings")
                pluginsPageMouseClick("plugins-open-settings")
                pluginsPageAwaitTag("settings-plugins-page")
                onNodeWithTag("settings-plugins-tab-plugins").assertIsSelected()
                val switchTag = "settings-plugin-switch-" + seeded.id
                pluginsPageAwaitEnabled(switchTag)
                onNodeWithTag(switchTag).performClick()
                waitUntil(timeoutMillis = 5_000) {
                    runBlocking { fixture.service.read() }.plugins.single().enabled
                }
                pluginsPageMouseClick("settings-plugins-browse")
                pluginsPageAwaitTag("installed-plugins-page")
                onNodeWithTag("plugins-empty-state").assertExists()
            }
        }
    }
}

private fun ComposeUiTest.pluginsPageAwaitEnabled(tag: String) {
    waitUntil(timeoutMillis = 5_000) { onAllNodes(hasTestTag(tag) and isEnabled()).fetchSemanticsNodes().isNotEmpty() }
    pluginsPageSettle()
}

/** Restores a Relay identity without network calls or a platform secure store. */
private fun pluginsPageRelayAccount(): MemberAccount {
    val session = AppSession(
        MemberIdentity(BackendTenant("https://plugins.example.invalid", 1), 1),
        "plugins-test-access-token", null, null,
    )
    return MemberAccount(object : MemberTransport {
        override suspend fun login(target: BackendTenant, mobile: String, password: String) = error("Unexpected account IO")
        override suspend fun refresh(session: AppSession) = error("Unexpected account IO")
        override suspend fun logout(session: AppSession) = error("Unexpected account IO")
        override suspend fun profile(session: AppSession) = error("Unexpected account IO")
        override suspend fun updateProfile(session: AppSession, request: im.hikaru.contracts.app.member.MemberProfileUpdateRequest) =
            error("Unexpected account IO")
        override suspend fun tenant(target: BackendTenant, website: String) = error("Unexpected account IO")
        override fun close() = Unit
    }, object : AppSessionStore {
        override val durable = false
        override fun read() = session
        override fun write(session: AppSession) = error("Unexpected account write")
        override fun clear() = error("Unexpected account clear")
    })
}

private fun ComposeUiTest.pluginsPageAwaitTag(tag: String) {
    waitUntil(timeoutMillis = 5_000) { onAllNodesWithTag(tag).fetchSemanticsNodes().isNotEmpty() }
    pluginsPageSettle()
}

private fun ComposeUiTest.pluginsPageAssertNavigator(pushed: Boolean) {
    onNodeWithTag("main-surface").performMouseInput { moveTo(center) }
    mainClock.advanceTimeBy(400)
    waitForIdle()
    waitUntil(timeoutMillis = 5_000) { onAllNodesWithTag("navigator-peek").fetchSemanticsNodes().isEmpty() }
    onNodeWithTag("navigator-scrim").assertDoesNotExist()
    onNodeWithTag("navigator-overlay").assertDoesNotExist()
    if (pushed) onNodeWithTag("plugins-navigator").assertIsDisplayed()
    else onNodeWithTag("plugins-navigator").assertDoesNotExist()
}

private fun ComposeUiTest.pluginsPageToggleNavigator() {
    onNodeWithTag("plugins-test-toggle").performMouseInput { click() }
}

/** Desktop supplies this affordance in its native title strip, outside the shared shell. */
@Composable
private fun PluginsPageWindow(content: @Composable () -> Unit) {
    val strip = remember { HarnessTitleStripState() }
    CompositionLocalProvider(LocalHarnessTitleStrip provides strip) {
        Box(Modifier.fillMaxSize()) {
            content()
            HarnessButton("侧栏", { strip.navigatorToggle?.invoke() }, Modifier.align(Alignment.TopEnd),
                enabled = strip.navigatorToggle != null, testTag = "plugins-test-toggle")
        }
    }
}
