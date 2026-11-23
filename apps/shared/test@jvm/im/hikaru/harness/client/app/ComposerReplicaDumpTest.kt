package im.hikaru.harness.client.app

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.asSkiaBitmap
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performMouseInput
import androidx.compose.ui.test.v2.runSkikoComposeUiTest
import androidx.compose.ui.unit.dp
import im.hikaru.harness.client.conversation.ConversationState
import im.hikaru.harness.ui.foundation.HarnessTheme
import im.hikaru.harness.ui.foundation.HarnessThemeMode
import im.hikaru.harness.ui.foundation.HarnessTokens
import java.io.File
import java.security.MessageDigest
import kotlinx.serialization.json.*
import org.jetbrains.skia.Image
import kotlin.test.Test
import kotlin.test.assertEquals

@OptIn(ExperimentalTestApi::class)
class ComposerReplicaDumpTest {
    @Test
    fun dumpComposerMenus() {
        val baseline = System.getenv("REPLICA_BASELINE") ?: return
        val input = File(baseline, "composer.json").canonicalFile
        val output = File(requireNotNull(System.getenv("REPLICA_ACTUAL"))).canonicalFile
        require(!output.toPath().startsWith(input.parentFile.toPath())) { "Actual evidence must be outside the baseline" }
        val bytes = input.readBytes()
        val reference = Json.parseToJsonElement(bytes.decodeToString()).jsonObject
        require(reference.number("version") == 1)
        val meta = reference.obj("meta")
        val theme = meta.text("theme")
        val mode = when (theme) {
            "light" -> HarnessThemeMode.Light
            "dark" -> HarnessThemeMode.Dark
            else -> error("Unsupported theme: $theme")
        }
        val menus = reference.obj("menus")
        val reasoning = menus.obj("composer-reasoning-menu").obj("default").obj("effort")
        val selectedIndex = reasoning.number("index")
        val maxIndex = reasoning.number("max")
        require(maxIndex > 0 && selectedIndex in 0..maxIndex)
        val effortId = reasoning["id"]?.jsonPrimitive?.contentOrNull?.takeIf { it.isNotBlank() && selectedIndex > 0 }
        require(effortId != null || selectedIndex == 0) { "No effort ID for the selected slider stop" }
        val efforts = (1..maxIndex).map { if (it == selectedIndex) requireNotNull(effortId) else "fixture-stop-$it" }
        val catalogue = menus.obj("composer-model-menu").obj("default").getValue("models").jsonArray.map { it.jsonObject }
        val selectedIndexInList = catalogue.indices.single { catalogue[it].getValue("selected").jsonPrimitive.boolean }
        val models = catalogue.mapIndexed { index, row ->
            ConversationModelChoice("replica", "row-$index", row.text("label"),
                if (index == selectedIndexInList) efforts else emptyList())
        }
        val model = models[selectedIndexInList]

        output.parentFile.mkdirs()
        require(output.mkdir()) { "Choose a new actual evidence directory: $output" }
        var density = 1f
        val captures = linkedMapOf<String, JsonObject>()
        runSkikoComposeUiTest(size = Size(meta.number("width").toFloat(), meta.number("height").toFloat())) {
            setContent {
                HarnessTheme(mode) {
                    val currentDensity = LocalDensity.current.density
                    SideEffect { density = currentDensity }
                    Box(Modifier.fillMaxSize().padding(bottom = 28.dp), contentAlignment = Alignment.BottomCenter) {
                        Box(Modifier.width(736.dp)) {
                            LiveConversationComposer(
                                ConversationState(), {}, { error("Unexpected submit") }, { error("Unexpected cancel") },
                                models = models, selectedModel = model, onModelSelect = { error("Unexpected model selection") },
                                submitUnavailableReason = null, selectedReasoningEffort = effortId,
                                onReasoningEffortSelect = { error("Unexpected effort change") },
                                permission = ComposerPermission.Ask, onPermissionSelect = {},
                            )
                        }
                    }
                }
            }
            fun node(tag: String) = onNodeWithTag(tag, useUnmergedTree = true)
            val menu = node("live-composer-model-popup")
            fun capture(name: String, state: String, parts: Map<String, String>): JsonObject {
                waitForIdle()
                val root = menu.fetchSemanticsNode().boundsInRoot
                Image.makeFromBitmap(menu.captureToImage().asSkiaBitmap()).use { image ->
                    requireNotNull(image.encodeToData()).use { data ->
                        File(output, "$name.$state.png").writeBytes(data.bytes)
                    }
                }
                return buildJsonObject {
                    put("root", root.toJson())
                    putJsonObject("parts") {
                        parts.forEach { (part, tag) ->
                            put(part, node(tag).fetchSemanticsNode().boundsInRoot.translate(-root.topLeft).toJson())
                        }
                    }
                }
            }
            fun parkPointer() {
                menu.performMouseInput { moveTo(Offset(center.x, 1f)) }
            }

            node("live-composer-model").performClick()
            val reasoningMenu = "composer-reasoning-menu"
            val reasoningParts = mapOf("modelChip" to "live-composer-model-select", "slider" to "live-composer-effort-slider")
            val slider = node(reasoningParts.getValue("slider"))
            val range = slider.fetchSemanticsNode().config[SemanticsProperties.ProgressBarRangeInfo]
            assertEquals(selectedIndex.toFloat(), range.current)
            assertEquals(maxIndex.toFloat(), range.range.endInclusive)
            parkPointer()
            val reasoningDefault = capture(reasoningMenu, "default", reasoningParts)
            slider.performMouseInput {
                val inset = (HarnessTokens.Composer.EffortTrackInset + HarnessTokens.Composer.EffortKnobSize / 2) * density
                moveTo(Offset(inset.value + (width - 2 * inset.value) * selectedIndex / maxIndex, center.y))
            }
            val reasoningHover = capture(reasoningMenu, "hover", reasoningParts)
            captures[reasoningMenu] = buildJsonObject { put("default", reasoningDefault); put("hover", reasoningHover) }

            node(reasoningParts.getValue("modelChip")).performClick()
            val modelMenu = "composer-model-menu"
            val modelParts = mapOf("firstRow" to "menu:${models.first().menuKey()}", "selectedRow" to "menu:${model.menuKey()}")
            parkPointer()
            val modelDefault = capture(modelMenu, "default", modelParts)
            node(modelParts.getValue("firstRow")).performMouseInput { moveTo(center) }
            val modelHover = capture(modelMenu, "hover", modelParts)
            captures[modelMenu] = buildJsonObject { put("default", modelDefault); put("hover", modelHover) }
        }
        val digest = MessageDigest.getInstance("SHA-256").digest(bytes).toHexString()
        File(output, "composer.json").writeText(buildJsonObject {
            put("version", 1)
            put("referenceSha256", digest)
            put("theme", theme)
            put("density", density)
            put("menus", JsonObject(captures))
        }.toString() + "\n")
        println("Compose composer evidence → $output")
    }

    private fun Rect.toJson() = buildJsonObject {
        put("x", left)
        put("y", top)
        put("w", width)
        put("h", height)
    }

    private fun JsonObject.obj(key: String) = getValue(key).jsonObject
    private fun JsonObject.text(key: String) = getValue(key).jsonPrimitive.content
    private fun JsonObject.number(key: String) = getValue(key).jsonPrimitive.int
}
