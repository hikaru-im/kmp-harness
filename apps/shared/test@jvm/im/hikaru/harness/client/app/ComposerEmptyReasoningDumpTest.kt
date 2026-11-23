package im.hikaru.harness.client.app

import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.asSkiaBitmap
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.*
import androidx.compose.ui.test.v2.runSkikoComposeUiTest
import androidx.compose.ui.unit.dp
import im.hikaru.harness.client.connection.ReasoningEffortId
import im.hikaru.harness.client.connection.ReasoningOptions
import im.hikaru.harness.client.conversation.ConversationState
import im.hikaru.harness.ui.foundation.HarnessTheme
import im.hikaru.harness.ui.foundation.HarnessThemeMode
import java.io.File
import java.security.MessageDigest
import kotlinx.serialization.json.*
import org.jetbrains.skia.Image
import kotlin.test.Test

/** Independent evidence export; the reference is a labelled synthetic CDP scenario, not a real model. */
@OptIn(ExperimentalTestApi::class)
class ComposerEmptyReasoningDumpTest {
    @Test
    fun dumpSyntheticEmptyReasoning() {
        val baseline = System.getenv("REPLICA_EMPTY_BASELINE") ?: return
        val input = File(baseline, "scenario.json").canonicalFile
        val output = File(requireNotNull(System.getenv("REPLICA_EMPTY_ACTUAL"))).canonicalFile
        require(!output.toPath().startsWith(input.parentFile.toPath()))
        val bytes = input.readBytes()
        val ref = Json.parseToJsonElement(bytes.decodeToString()).jsonObject
        require(ref.getValue("synthetic").jsonPrimitive.boolean)
        val meta = ref.getValue("meta").jsonObject
        require(meta.getValue("theme").jsonPrimitive.content == "light")
        val models = ref.getValue("models").jsonArray.map { row ->
            val m = row.jsonObject
            ConversationModelChoice("synthetic", m.getValue("id").jsonPrimitive.content,
                m.getValue("label").jsonPrimitive.content,
                m.getValue("efforts").jsonArray.map { it.jsonPrimitive.content })
        }
        val first = models.single { it.modelId == ref.getValue("initialModelId").jsonPrimitive.content }
        val empty = models.single { it.modelId == ref.getValue("injection").jsonObject.getValue("modelId").jsonPrimitive.content }
        require(first.reasoningEfforts.isNotEmpty() && empty.reasoningEfforts.isEmpty())
        output.parentFile.mkdirs()
        require(output.mkdir()) { "Use a new export directory" }
        val states = linkedMapOf<String, JsonObject>()
        var density = 1f
        var capturedIntent = ReasoningOptions()
        runSkikoComposeUiTest(size = Size(meta.getValue("width").jsonPrimitive.float, meta.getValue("height").jsonPrimitive.float)) {
            setContent {
                var selected by remember { mutableStateOf(first) }
                var requested by remember { mutableStateOf(ReasoningOptions(effort = ReasoningEffortId(ref.getValue("initialEffort").jsonPrimitive.content))) }
                val reasoning = resolveComposerReasoning(selected, requested)
                SideEffect { capturedIntent = reasoning }
                HarnessTheme(HarnessThemeMode.Light) {
                    val currentDensity = LocalDensity.current.density
                    SideEffect { density = currentDensity }
                    Box(Modifier.fillMaxSize().padding(bottom = 28.dp), contentAlignment = Alignment.BottomCenter) {
                        Box(Modifier.width(736.dp)) {
                            LiveConversationComposer(ConversationState(), {}, { error("Unexpected submit") }, { error("Unexpected cancel") },
                                models = models, selectedModel = selected,
                                onModelSelect = {
                                    requested = selectComposerReasoning(selected, it, reasoning)
                                    selected = it
                                },
                                submitUnavailableReason = null, selectedReasoning = reasoning,
                                selectedReasoningEffort = reasoning.effort?.value,
                                onReasoningEffortSelect = { requested = requested.copy(effort = it?.let(::ReasoningEffortId)) },
                                permission = ComposerPermission.Ask, onPermissionSelect = {})
                        }
                    }
                }
            }
            fun node(tag: String) = onNodeWithTag(tag, useUnmergedTree = true)
            fun exists(tag: String) = onAllNodesWithTag(tag, useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty()
            val trigger = "live-composer-model"
            val popup = "live-composer-model-popup"
            val chip = "live-composer-model-select"
            val slider = "live-composer-effort-slider"
            fun png(tag: String, name: String) {
                Image.makeFromBitmap(node(tag).captureToImage().asSkiaBitmap()).use { image ->
                    requireNotNull(image.encodeToData()).use { File(output, name).writeBytes(it.bytes) }
                }
            }
            fun capture(name: String, hovered: Boolean = false) {
                waitForIdle()
                val open = exists(popup)
                if (hovered) node(trigger).performMouseInput { moveTo(center) }
                else if (open) node(popup).performMouseInput { moveTo(androidx.compose.ui.geometry.Offset(center.x, 1f)) }
                else onRoot().performMouseInput { moveTo(androidx.compose.ui.geometry.Offset(1f, 1f)) }
                waitForIdle()
                val entry = node(trigger).fetchSemanticsNode()
                val range = if (exists(slider)) node(slider).fetchSemanticsNode().config[SemanticsProperties.ProgressBarRangeInfo] else null
                val modelList = exists("menu:${first.menuKey()}")
                png(trigger, "$name-entry.png")
                if (open) png(popup, "$name-menu.png")
                states[name] = buildJsonObject {
                    put("entryText", onNodeWithTag(trigger).fetchSemanticsNode().config.getOrNull(SemanticsProperties.Text)?.joinToString(" ") { it.text } ?: "")
                    put("entryRect", entry.boundsInRoot.toJson(density))
                    put("requestEffort", capturedIntent.effort?.value?.let(::JsonPrimitive) ?: JsonNull)
                    put("menuKind", if (modelList) "models" else if (open) "reasoning" else "closed")
                    put("menuRect", if (open) node(popup).fetchSemanticsNode().boundsInRoot.toJson(density) else JsonNull)
                    put("sliderCount", if (range == null) 0 else 1)
                    putJsonArray("sliders") { if (range != null) add(buildJsonObject {
                        put("min", range.range.start); put("max", range.range.endInclusive); put("value", range.current)
                        put("text", node(slider).fetchSemanticsNode().config.getOrNull(SemanticsProperties.StateDescription) ?: "")
                    }) }
                    put("entryImage", "$name-entry.png")
                    put("menuImage", if (open) JsonPrimitive("$name-menu.png") else JsonNull)
                }
                if (!hovered && ref.getValue("states").jsonObject.containsKey("$name-hover")) capture("$name-hover", true)
            }
            capture("supported-before-closed")
            node(trigger).performClick()
            capture("supported-before-open")
            node(chip).performClick()
            node("menu:${empty.menuKey()}").performClick()
            capture("empty-selected")
            node("menu:${empty.menuKey()}").performKeyInput { pressKey(Key.Escape) }
            capture("empty-closed")
            node(trigger).performClick()
            capture("empty-open")
            // Capture the selection transition directly, with no extra trigger click.
            node("menu:${first.menuKey()}").performClick()
            capture("supported-restored-open")
            states["supported-restored-open"] = JsonObject(states.getValue("supported-restored-open") +
                ("reopenedAfterSelection" to JsonPrimitive(false)))
            node(chip).performKeyInput { pressKey(Key.Escape) }
            capture("supported-restored-closed")
        }
        File(output, "scenario.json").writeText(buildJsonObject {
            put("version", 1); put("synthetic", true)
            put("referenceSha256", MessageDigest.getInstance("SHA-256").digest(bytes).toHexString())
            put("density", density)
            put("visibleEntrySemantics", true)
            put("fixtureScope", "LiveConversationComposer with resolveComposerReasoning and selectComposerReasoning; local selection state, no backend")
            put("states", JsonObject(states))
        }.toString() + "\n")
        println("Synthetic empty-reasoning Compose evidence → $output")
    }

    private fun Rect.toJson(density: Float) = buildJsonObject {
        put("x", left / density); put("y", top / density)
        put("w", width / density); put("h", height / density)
    }
}
