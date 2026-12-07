@file:OptIn(androidx.compose.ui.test.ExperimentalTestApi::class, androidx.compose.ui.ExperimentalComposeUiApi::class)

package im.hikaru.harness.desktop

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.asSkiaBitmap
import androidx.compose.ui.test.*
import androidx.compose.ui.test.v2.runSkikoComposeUiTest
import androidx.compose.ui.unit.dp
import org.jetbrains.skia.EncodedImageFormat
import org.jetbrains.skia.Image
import im.hikaru.contracts.common.ApiResult
import im.hikaru.contracts.harness.mcp.McpAuthStatus
import im.hikaru.contracts.harness.mcp.McpAuthenticateRequest
import im.hikaru.contracts.harness.mcp.McpAuthenticateResponse
import im.hikaru.contracts.harness.mcp.McpEnabledRequest
import im.hikaru.contracts.harness.mcp.McpListResponse
import im.hikaru.contracts.harness.mcp.McpMutationResponse
import im.hikaru.contracts.harness.mcp.McpRemoveRequest
import im.hikaru.contracts.harness.mcp.McpServerInfo
import im.hikaru.contracts.harness.mcp.McpUpsertRequest
import im.hikaru.harness.client.app.HarnessApp
import im.hikaru.harness.client.app.HarnessDestination
import im.hikaru.harness.client.app.HarnessTitleStripState
import im.hikaru.harness.client.app.LocalHarnessTitleStrip
import im.hikaru.harness.client.connection.ConnectionTransport
import im.hikaru.harness.client.connection.McpApi
import im.hikaru.harness.client.plugins.McpExternalUrlOpener
import im.hikaru.harness.client.connection.Connection
import im.hikaru.harness.ui.foundation.HarnessButton
import im.hikaru.harness.ui.foundation.HarnessThemeMode
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

@OptIn(ExperimentalTestApi::class)
class McpManagementPageInteractionTest {
    @Test
    fun mcpCategoryAndOAuthRowsAtBothWidths() {
        listOf(Size(1440f, 900f), Size(600f, 800f)).forEach { size ->
            val api = FakeMcpApi()
            val connection = PluginsPageTestConnection("mcp-${size.width}").withMcp(api)
            val opened = mutableListOf<String>()
            runSkikoComposeUiTest(size = size) {
                val app = @Composable {
                    HarnessApp(
                        connection,
                        initialDestination = if (size.width == 600f) HarnessDestination.Account
                        else HarnessDestination.PluginInventory,
                        connectionTransport = ConnectionTransport.Local,
                        onOpenExternalUrl = McpExternalUrlOpener { opened += it; true },
                        themeMode = HarnessThemeMode.Light,
                    )
                }
                setContent { if (size.width == 600f) McpTestWindow(content = app) else app() }
                if (size.width == 600f) {
                    awaitTag("app-rail")
                    pluginsPageMouseClick("rail-plugins")
                    pluginsPageSettle()
                    // Dismiss the compact hover-peek/drawer opened by rail click before clicking the page toolbar.
                    onRoot().performMouseInput {
                        moveTo(androidx.compose.ui.geometry.Offset(500f, 500f))
                        click(androidx.compose.ui.geometry.Offset(500f, 500f))
                    }
                    mainClock.advanceTimeBy(500)
                    pluginsPageSettle()
                }
                awaitTag("plugins-open-settings")
                onAllNodesWithTag("plugins-management-tab-mcps").assertCountEquals(0)
                pluginsPageMouseClick("plugins-open-settings")
                pluginsPageSettle()
                awaitTag("settings-plugins-page")
                awaitTag("mcp-management-page")
                onNodeWithTag("settings-plugins-tab-mcp").assertIsSelected()
                onNodeWithTag("settings-plugins-tab-plugins").assertDoesNotExist()
                onNodeWithTag("mcp-server-alpha").assertExists()
                onNodeWithTag("mcp-server-authenticate-alpha").assertExists()
                onNodeWithTag("mcp-server-beta").assertExists()
                onNodeWithTag("mcp-server-authenticate-beta").assertDoesNotExist()
                onNodeWithTag("mcp-server-tools-alpha").assertDoesNotExist()
                onNodeWithTag("mcp-server-enabled-alpha").assertIsEnabled()
                onNodeWithText("暂不可用").assertDoesNotExist()
                System.getenv("HARNESS_PLUGINS_NAVIGATOR_CAPTURE_DIR")?.takeIf { it.isNotBlank() }?.let { dir ->
                    if (size.width == 1440f) {
                        pluginsShellCapture(java.io.File(dir), "settings-plugins-mcp-1440x900-light", 1440, 900)
                    }
                }
                pluginsPageMouseClick("mcp-server-authenticate-alpha")
                awaitTag("mcp-management-page")
                waitUntil(timeoutMillis = 5_000) { opened.isNotEmpty() }
                assertEquals(listOf(AUTHORIZATION_URL), opened)
                assertTrue(api.listCalls >= 2)
                onNodeWithText(AUTHORIZATION_URL).assertDoesNotExist()
                pluginsPageMouseClick("mcp-server-settings-alpha")
                awaitTag("mcp-editor-command")
                pluginsPageMouseClick("mcp-editor-cancel")
                awaitTag("mcp-server-alpha")
                // Verify Settings → Plugins 添加 ⌄ dropdown exposes 添加 MCP 服务器 (right-aligned to trigger)
                pluginsPageMouseClick("settings-plugins-add-menu")
                awaitTag("settings-plugins-add-mcp")
                onNodeWithTag("settings-plugins-add-create").assertIsNotEnabled()
                if (size.width == 1440f) {
                    val triggerBounds = onNodeWithTag("settings-plugins-add-menu").getUnclippedBoundsInRoot()
                    val itemBounds = onNodeWithTag("settings-plugins-add-mcp").getUnclippedBoundsInRoot()
                    assertTrue(
                        itemBounds.right <= triggerBounds.right + 4.dp,
                        "Add menu should right-align to trigger (item right=${itemBounds.right}, trigger right=${triggerBounds.right})",
                    )
                    captureAddMcpScreen("01-settings-add-menu-light.png")
                }
                pluginsPageMouseClick("settings-plugins-add-mcp")
                awaitTag("mcp-editor-name")
                onNodeWithTag("mcp-editor-title").assertTextContains("连接至自定义 MCP")
                onNodeWithTag("mcp-editor-add-arg").assertExists()
                onNodeWithTag("mcp-editor-add-env").assertExists()
                if (size.width == 1440f) {
                    captureAddMcpScreen("02-add-mcp-stdio-light.png")
                }
                pluginsPageMouseClick("mcp-editor-add-arg")
                awaitTag("mcp-editor-args-1")
                pluginsPageMouseClick("mcp-editor-transport-http")
                awaitTag("mcp-editor-url")
                onNodeWithTag("mcp-editor-bearer-env").assertExists()
                onNodeWithTag("mcp-editor-add-header").assertExists()
                if (size.width == 1440f) {
                    captureAddMcpScreen("03-add-mcp-http-light.png")
                }
                pluginsPageMouseClick("mcp-editor-cancel")
            }
        }
    }

    private fun ComposeUiTest.captureAddMcpScreen(filename: String) {
        val dir = System.getenv("HARNESS_ADD_MCP_CAPTURE_DIR")?.takeIf { it.isNotBlank() }?.let { java.io.File(it) } ?: return
        dir.mkdirs()
        val roots = onAllNodes(isRoot(), useUnmergedTree = true).fetchSemanticsNodes()
        if (roots.size == 1) {
            pluginsShellCapture(dir, filename.removeSuffix(".png"), 1440, 900)
        } else {
            val bitmap = onAllNodes(isRoot(), useUnmergedTree = true).onLast().captureToImage()
            val png = Image.makeFromBitmap(bitmap.asSkiaBitmap()).use { image ->
                image.encodeToData(EncodedImageFormat.PNG)?.use { it.bytes } ?: error("PNG encoding failed")
            }
            java.io.File(dir, filename).writeBytes(png)
        }
    }

    private fun ComposeUiTest.awaitTag(tag: String) {
        waitUntil(timeoutMillis = 5_000) { onAllNodesWithTag(tag).fetchSemanticsNodes().isNotEmpty() }
        pluginsPageSettle()
    }

    private fun ComposeUiTest.toggleNavigator() {
        pluginsPageMouseClick("mcp-test-toggle")
        pluginsPageSettle()
    }

    private companion object {
        const val AUTHORIZATION_URL = "https://example.test/authorize?state=fixture"
    }

    private fun Connection.withMcp(api: McpApi): Connection = object : Connection by this {
        override val mcp: McpApi = api
    }

    @Composable
    private fun McpTestWindow(content: @Composable () -> Unit) {
        val strip = remember { HarnessTitleStripState() }
        CompositionLocalProvider(LocalHarnessTitleStrip provides strip) {
            Box(Modifier.fillMaxSize()) {
                content()
                HarnessButton(
                    "侧栏",
                    { strip.navigatorToggle?.invoke() },
                    Modifier.align(Alignment.BottomEnd),
                    enabled = strip.navigatorToggle != null,
                    testTag = "mcp-test-toggle",
                )
            }
        }
    }

    private class FakeMcpApi : McpApi {
        private var revision = 1
        var listCalls = 0
            private set

        private fun servers(): List<McpServerInfo> = listOf(
            McpServerInfo(
                entryId = "mcp-client:alpha", serverName = "alpha", config = config("alpha"),
                enabled = true, editable = true, connectionPhase = "connected",
                authStatus = McpAuthStatus.NotLoggedIn, toolCount = null,
            ),
            McpServerInfo(
                entryId = "mcp-client:beta", serverName = "beta", config = config("beta"),
                enabled = true, editable = true, connectionPhase = "configured",
                authStatus = McpAuthStatus.Unsupported, toolCount = 0,
            ),
        )

        override suspend fun list(): ApiResult<McpListResponse> {
            listCalls++
            return ApiResult(ApiResult.SUCCESS_CODE, data = McpListResponse("rev-$revision", servers()))
        }
        override suspend fun upsert(request: McpUpsertRequest): ApiResult<McpMutationResponse> = success()
        override suspend fun setEnabled(request: McpEnabledRequest): ApiResult<McpMutationResponse> = success()
        override suspend fun remove(request: McpRemoveRequest): ApiResult<McpMutationResponse> = success()
        override suspend fun authenticate(request: McpAuthenticateRequest): ApiResult<McpAuthenticateResponse> =
            ApiResult(ApiResult.SUCCESS_CODE, data = McpAuthenticateResponse(AUTHORIZATION_URL))

        private fun success(): ApiResult<McpMutationResponse> =
            ApiResult(ApiResult.SUCCESS_CODE, data = McpMutationResponse("rev-${++revision}", true, true))

        private fun config(name: String) = buildJsonObject {
            put("serverName", name)
            put("transport", buildJsonObject { put("type", "stdio"); put("command", "fixture") })
        }
    }
}
