package im.hikaru.harness.desktop

import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.asSkiaBitmap
import androidx.compose.ui.test.*
import androidx.compose.ui.test.v2.runSkikoComposeUiTest
import im.hikaru.contracts.common.ApiResult
import im.hikaru.contracts.harness.identity.HostDescription
import im.hikaru.contracts.harness.identity.HostId
import im.hikaru.contracts.harness.protocol.ProtocolVersion
import im.hikaru.harness.client.app.HarnessApp
import im.hikaru.harness.client.app.HarnessDestination
import im.hikaru.harness.client.connection.*
import im.hikaru.harness.client.plugins.*
import im.hikaru.harness.ui.foundation.HarnessThemeMode
import org.jetbrains.skia.EncodedImageFormat
import org.jetbrains.skia.Image
import java.io.File
import kotlin.test.*

@OptIn(ExperimentalTestApi::class)
class SkillsPageInteractionTest {
    @Test
    fun sidebarSkillsTabOpensSkillsPageDetailModalAndSettingsSkillsTab() =
        runSkikoComposeUiTest(size = Size(1440f, 900f)) {
            val skillsRepo = FakeSkillsRepository(
                listOf(
                    SkillEntry(
                        id = SkillId("create-statusline"),
                        name = "Create Statusline",
                        description = "Build and enable a custom MCP statusline for the CLI.",
                        scope = SkillScope.System,
                        enabled = true,
                        removable = false,
                        ui = SkillInterface(brandColorHex = "#F59E0B"),
                        markdownBody = "# Create Statusline\n\nConfigure a custom statusline provider.",
                    ),
                    SkillEntry(
                        id = SkillId("ego-browser"),
                        name = "ego-browser",
                        description = "Automate logged-in web tasks",
                        scope = SkillScope.Personal,
                        enabled = true,
                        removable = true,
                        ui = SkillInterface(brandColorHex = "#111827"),
                        markdownBody = "Before any browser task, run:\n\n```bash\nego-browser skill\n```\n\nand follow its output.",
                    ),
                    SkillEntry(
                        id = SkillId("review-agent"),
                        name = "Review Agent",
                        description = "Find actionable bugs in code changes",
                        scope = SkillScope.System,
                        enabled = true,
                        removable = false,
                        markdownBody = "# Review Agent\n\nInspect diffs for bugs and regressions.",
                    ),
                    SkillEntry(
                        id = SkillId("skill-creator"),
                        name = "Skill Creator",
                        description = "Create or update a skill",
                        scope = SkillScope.System,
                        enabled = true,
                        removable = false,
                        ui = SkillInterface(brandColorHex = "#EAB308"),
                        markdownBody = "# Skill Creator\n\nGuide the user through writing SKILL.md.",
                    ),
                )
            )
            val connection = SkillsTestConnection()
            setContent {
                HarnessApp(
                    connection = connection,
                    initialDestination = HarnessDestination.PluginInventory,
                    skillsRepository = skillsRepo,
                    themeMode = HarnessThemeMode.Light,
                )
            }

            // Left sidebar has both 插件 and 技能; switching keeps exact same header inset & column alignment
            onNodeWithTag("plugins-management-tab-plugins").assertExists()
            val pluginsHeaderBounds = onNodeWithTag("plugins-header").getUnclippedBoundsInRoot()
            onNodeWithTag("plugins-management-tab-skills").assertExists().performClick()

            // Skills page renders 已安装 + 系统/个人 scope tabs aligned to the same 900dp column
            onNodeWithTag("skills-page").assertExists()
            val skillsTitleBounds = onNodeWithTag("skills-page-title").getUnclippedBoundsInRoot()
            assertEquals(pluginsHeaderBounds.left, skillsTitleBounds.left, "Skills H1 left should match Plugins H1 left")
            assertEquals(pluginsHeaderBounds.top, skillsTitleBounds.top, "Skills H1 top should match Plugins H1 top")
            onNodeWithTag("skills-installed-section").assertExists()
            onNodeWithTag("skill-card-ego-browser").assertExists()
            onNodeWithTag("skills-scope-tab-system").assertExists()
            onNodeWithTag("skills-scope-tab-personal").assertExists()
            captureSkillScreen("01-skills-page-light.png")

            // Switch lower scope tab to 个人
            onNodeWithTag("skills-scope-tab-personal").performClick()
            onNodeWithTag("skill-scoped-card-ego-browser").assertExists()
            onNodeWithTag("skill-scoped-card-review-agent").assertDoesNotExist()

            // Search no-match shows 找不到技能
            onNodeWithTag("skills-search-input").performTextReplacement("zzznomatch")
            onNodeWithTag("skills-empty-state").assertExists()
            onNodeWithText("找不到技能").assertExists()
            onNodeWithTag("skills-search-input-clear").performClick()
            onNodeWithTag("skill-card-ego-browser").assertExists()

            // Click skill card -> opens SkillDetailDialog
            onNodeWithTag("skill-card-ego-browser").performClick()
            onNodeWithTag("skill-detail-dialog").assertExists()
            onNodeWithTag("skill-detail-title").assertTextContains("ego-browser")
            onNodeWithTag("skill-detail-uninstall").assertExists()
            onNodeWithTag("skill-detail-try").assertExists()
            captureSkillScreen("02-skill-detail-dialog-light.png")

            // Toggle enabled inside modal
            onNodeWithTag("skill-detail-switch").performClick()
            waitUntil(timeoutMillis = 3_000) { skillsRepo.current.first { it.id == SkillId("ego-browser") }.enabled.not() }
            onNodeWithTag("skill-detail-switch").performClick()
            waitUntil(timeoutMillis = 3_000) { skillsRepo.current.first { it.id == SkillId("ego-browser") }.enabled }

            // Close modal and click ⚙ gear -> opens Settings → Plugins directly on 技能 tab
            onNodeWithTag("skill-detail-close").performClick()
            onNodeWithTag("skill-detail-dialog").assertDoesNotExist()
            onNodeWithTag("skills-open-settings").performClick()

            onNodeWithTag("settings-plugins-page").assertExists()
            onNodeWithTag("settings-plugins-tab-skills").assertExists()
            onNodeWithTag("settings-plugins-skills-list").assertExists()
            onNodeWithTag("settings-skill-row-ego-browser").assertExists()
            captureSkillScreen("03-settings-plugins-skills-tab-light.png")

            // Uninstall personal skill from Settings row menu
            onNodeWithTag("settings-skill-more-ego-browser").performClick()
            onNodeWithTag("settings-skill-remove-ego-browser").performClick()
            waitUntil(timeoutMillis = 3_000) { skillsRepo.current.none { it.id == SkillId("ego-browser") } }
            onNodeWithTag("settings-skill-row-ego-browser").assertDoesNotExist()
        }

    @Test
    fun emptySkillsStateRendersCleanlyWithoutRepository() =
        runSkikoComposeUiTest(size = Size(1440f, 900f)) {
            val emptyPluginsRepo = object : InstalledPluginRepository {
                override val canRead: Boolean = true
                override suspend fun listInstalled(scope: PluginScope): PluginResult<List<InstalledPlugin>> =
                    PluginResult.Success(emptyList())
                override suspend fun readDetail(scope: PluginScope, id: PluginId): PluginResult<InstalledPluginDetail> =
                    error("empty repository has no details")
            }
            setContent {
                HarnessApp(
                    connection = SkillsTestConnection(),
                    initialDestination = HarnessDestination.PluginInventory,
                    installedPluginRepository = emptyPluginsRepo,
                    themeMode = HarnessThemeMode.Light,
                )
            }
            onNodeWithTag("plugins-empty-state").assertExists()
            val pluginsEmptyBounds = onNodeWithTag("plugins-empty-state").getUnclippedBoundsInRoot()
            onNodeWithTag("plugins-management-tab-skills").performClick()
            onNodeWithTag("skills-page").assertExists()
            onNodeWithTag("skills-empty-state").assertExists()
            onNodeWithText("找不到技能").assertExists()
            val skillsEmptyBounds = onNodeWithTag("skills-empty-state").getUnclippedBoundsInRoot()
            assertEquals(pluginsEmptyBounds.left, skillsEmptyBounds.left, "Plugins and Skills empty state left should match")
            assertEquals(pluginsEmptyBounds.top, skillsEmptyBounds.top, "Plugins and Skills empty state top should match")
            captureSkillScreen("04-skills-empty-light.png")
        }

    private fun ComposeUiTest.captureSkillScreen(filename: String) {
        val dir = System.getenv("HARNESS_SKILLS_CAPTURE_DIR")?.takeIf { it.isNotBlank() }?.let(::File) ?: return
        dir.mkdirs()
        val roots = onAllNodes(isRoot(), useUnmergedTree = true).fetchSemanticsNodes()
        if (roots.size == 1) {
            pluginsShellCapture(dir, filename.removeSuffix(".png"), 1440, 900)
        } else {
            val bitmap = onAllNodes(isRoot(), useUnmergedTree = true).onLast().captureToImage()
            val png = Image.makeFromBitmap(bitmap.asSkiaBitmap()).use { image ->
                image.encodeToData(EncodedImageFormat.PNG)?.use { it.bytes } ?: error("PNG encoding failed")
            }
            File(dir, filename).writeBytes(png)
        }
    }
}

private class FakeSkillsRepository(initial: List<SkillEntry>) : SkillsRepository {
    var current: List<SkillEntry> = initial
        private set

    override suspend fun listSkills(): SkillsSnapshot = SkillsSnapshot(current)

    override suspend fun setSkillEnabled(id: SkillId, enabled: Boolean): SkillsSnapshot {
        current = current.map { if (it.id == id) it.copy(enabled = enabled) else it }
        return SkillsSnapshot(current)
    }

    override suspend fun removeSkill(id: SkillId): SkillsSnapshot {
        current = current.filterNot { it.id == id }
        return SkillsSnapshot(current)
    }
}

private class SkillsTestConnection : Connection {
    private val description = HostDescription(ProtocolVersion.Current, HostId("skills-host"), "Skills Test Host")
    override val host = object : HostApi {
        override suspend fun describe() = ApiResult(ApiResult.SUCCESS_CODE, "", description)
    }
    override val session = object : SessionApi {
        override suspend fun list(): List<SessionSummary> = emptyList()
        override suspend fun create(id: SessionId?, options: CreateSessionOptions, agentOptions: AgentOptions): SessionSummary =
            error("Skills test must not create sessions")
        override suspend fun history(id: SessionId): List<Message> = error("Skills test must not read history")
        override suspend fun prompt(id: SessionId, message: Message): SessionPrompt = error("Skills test must not prompt")
        override suspend fun cancel(id: SessionId, keepInbox: Boolean) = error("Skills test must not cancel sessions")
    }
}
