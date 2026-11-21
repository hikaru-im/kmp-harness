package im.hikaru.harness.client.app

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusManager
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.asSkiaBitmap
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.onPointerEvent
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.test.click
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.pressKey
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.assertIsNotFocused
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.performMouseInput
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.v2.runSkikoComposeUiTest
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import im.hikaru.harness.client.conversation.ConversationState
import im.hikaru.harness.ui.foundation.HarnessTheme
import im.hikaru.harness.ui.foundation.HarnessThemeMode
import java.io.File
import java.nio.file.Files
import java.security.MessageDigest
import java.time.Instant
import kotlinx.serialization.json.*
import org.jetbrains.skia.Image
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse

/** A real registered fixture, not a reference: composer root + its existing add-attachment semantics. */
@OptIn(ExperimentalTestApi::class, ExperimentalComposeUiApi::class)
class ComposerComponentDumpTest {
    @Test
    fun dumpComposerAddStates() {
        val referenceFile = System.getenv("REPLICA_COMPONENT_BASELINE")?.let { File(it, "component.json").canonicalFile }
        val referenceBytes = referenceFile?.readBytes()
        val reference = referenceBytes?.let { Json.parseToJsonElement(it.decodeToString()).jsonObject }
        if (reference?.text("component") in setOf("composer-add-button", "composer-add-menu")) return
        val contract = buildJsonObject {
            putJsonArray("parts") { add("addButton") }
            put("target", "addButton")
            putJsonArray("states") { add("default"); add("hover"); add("focus") }
        }
        if (reference != null) {
            require(reference.text("schema") == "replica-component/v1" && reference.text("kind") == "reference")
            require(reference.getValue("complete").jsonPrimitive.boolean)
            require(reference.text("component") == "composer-add" && reference.getValue("contract") == contract) {
                "This registered fixture supports only composer-add / addButton / default,hover,focus"
            }
            require(reference.getValue("source").jsonObject.text("kind") == "cdp")
        }
        val meta = reference?.getValue("meta")?.jsonObject
        val theme = meta?.text("theme") ?: "light"
        val mode = when (theme) { "light" -> HarnessThemeMode.Light; "dark" -> HarnessThemeMode.Dark; else -> error("Invalid theme") }
        val width = meta?.number("width") ?: 1000f
        val height = meta?.number("height") ?: 700f
        val requestedDensity = meta?.number("density") ?: 1f
        require(width.isFinite() && width in 800f..4096f && height.isFinite() && height in 300f..4096f)
        require(requestedDensity.isFinite() && requestedDensity in 0.5f..4f)
        val configuredOutput = System.getenv("REPLICA_COMPONENT_ACTUAL")?.let { File(it).canonicalFile }
        require(reference == null || configuredOutput != null) { "Paired export requires a NEW REPLICA_COMPONENT_ACTUAL directory" }
        val output = configuredOutput ?: Files.createTempDirectory("composer-component-probe-").toFile().resolve("actual")
        if (referenceFile != null) {
            require(!output.toPath().startsWith(referenceFile.parentFile.toPath()) &&
                !referenceFile.parentFile.toPath().startsWith(output.toPath())) { "Actual must be separate from baseline" }
        }
        output.parentFile.mkdirs()
        require(!output.exists()) { "Choose a NEW output directory: $output" }
        val staging = Files.createTempDirectory(output.parentFile.toPath(), ".composer-component-").toFile()
        var density = 0f
        val captures = linkedMapOf<String, JsonObject>()
        try {
            runSkikoComposeUiTest(size = Size(width * requestedDensity, height * requestedDensity)) {
                lateinit var focus: FocusManager
                // Observed real pointer events in a test-only wrapper; never sets product hover state.
                var pointer: Offset? = null
                setContent {
                    CompositionLocalProvider(LocalDensity provides Density(requestedDensity)) {
                        HarnessTheme(mode) {
                            val currentDensity = LocalDensity.current.density
                            val currentFocus = LocalFocusManager.current
                            SideEffect { density = currentDensity; focus = currentFocus }
                            Box(Modifier.fillMaxSize().testTag("replica-add-window").padding(bottom = 40.dp), contentAlignment = Alignment.BottomCenter) {
                                Box(Modifier.width(736.dp).testTag("replica-component-root")
                                    .onPointerEvent(PointerEventType.Enter) { pointer = it.changes.first().position }
                                    .onPointerEvent(PointerEventType.Move) { pointer = it.changes.first().position }
                                    .onPointerEvent(PointerEventType.Exit) { pointer = null }) {
                                    LiveConversationComposer(
                                        state = ConversationState(),
                                        onDraftChange = {}, onSubmit = { error("Must not submit") }, onCancel = {},
                                        models = emptyList(), selectedModel = null, onModelSelect = {}, submitUnavailableReason = null,
                                        permission = ComposerPermission.Ask, onPermissionSelect = {},
                                        onAddAttachment = { error("Must not open attachment picker") },
                                    )
                                }
                            }
                        }
                    }
                }
                fun node(tag: String) = onNodeWithTag(tag, useUnmergedTree = true)
                val root = node("replica-component-root")
                val button = node("live-composer-attachment")
                fun settle() {
                    // A fixture clock budget, NOT a claim about the original app's animation duration.
                    mainClock.advanceTimeBy(500)
                    waitForIdle()
                }
                fun screenshot(): ByteArray = Image.makeFromBitmap(root.captureToImage().asSkiaBitmap()).use { image ->
                    requireNotNull(image.encodeToData()).use { it.bytes }
                }
                fun reset() {
                    runOnIdle { focus.clearFocus(force = true) }
                    root.performMouseInput { moveTo(Offset(-10f, -10f)) }
                    settle()
                    button.assertIsNotFocused()
                    val bounds = root.fetchSemanticsNode().boundsInRoot
                    val target = button.fetchSemanticsNode().boundsInRoot.translate(-bounds.topLeft)
                    assertFalse(pointer?.let { target.contains(it) } ?: false)
                }
                fun capture(state: String): JsonObject {
                    settle()
                    val bounds = root.fetchSemanticsNode().boundsInRoot
                    val buttonBounds = button.fetchSemanticsNode().boundsInRoot
                    val focused = button.fetchSemanticsNode().config.getOrElse(SemanticsProperties.Focused) { false }
                    val hovered = pointer?.let { buttonBounds.translate(-bounds.topLeft).contains(it) } ?: false
                    assertEquals(state == "hover", hovered, "Observed pointer must match state")
                    assertEquals(state == "focus", focused, "Semantics must report actual focus")
                    if (state == "focus") button.assertIsFocused() else button.assertIsNotFocused()
                    node("live-composer-add-menu").assertDoesNotExist()
                    val file = "composer-add.$state.png"
                    val imageBytes = screenshot()
                    settle()
                    assertEquals(imageBytes.sha256(), screenshot().sha256(), "State pixels must be settled before publication")
                    File(staging, file).writeBytes(imageBytes)
                    return buildJsonObject {
                        putJsonObject("root") { put("rect", bounds.toJson(density)) }
                        putJsonObject("parts") { putJsonObject("addButton") { put("rect", buttonBounds.toJson(density)) } }
                        putJsonObject("interaction") {
                            put("hovered", hovered); put("focused", focused); put("focusVisible", JsonNull)
                            put("driver", if (state == "focus") "Compose.SemanticsActions.RequestFocus" else "Compose.performMouseInput")
                            pointer?.let { p -> putJsonObject("observedPointerInRoot") { put("x", p.x / density); put("y", p.y / density) } }
                        }
                        put("image", file); put("imageSha256", imageBytes.sha256())
                    }
                }
                for (state in listOf("default", "hover", "focus")) {
                    reset()
                    when (state) {
                        "hover" -> button.performMouseInput { moveTo(center) }
                        "focus" -> button.performSemanticsAction(SemanticsActions.RequestFocus) { it() }
                    }
                    captures[state] = capture(state)
                }
                reset()
                assertFalse(button.fetchSemanticsNode().config.getOrElse(SemanticsProperties.Focused) { false })
                assertEquals(captures.getValue("default").text("imageSha256"), screenshot().sha256(),
                    "Exiting hover/focus must restore the original default pixels")
            }
            assertEquals(requestedDensity, density)
            File(staging, "component.json").writeText(buildJsonObject {
                put("schema", "replica-component/v1"); put("kind", if (reference == null) "probe" else "actual")
                put("component", "composer-add"); put("complete", true); put("capturedAt", Instant.now().toString())
                put("contract", contract); put("states", JsonObject(captures))
                referenceBytes?.let { put("referenceSha256", it.sha256()) }
                putJsonObject("meta") { put("theme", theme); put("width", width); put("height", height); put("density", density) }
                putJsonObject("source") {
                    put("kind", "compose-jvm"); put("testClass", this@ComposerComponentDumpTest.javaClass.name)
                    put("os", System.getProperty("os.name")); put("javaVersion", System.getProperty("java.version"))
                    put("fixture", "736dp composer; no models/backend; existing live-composer-attachment tag")
                }
            }.toString() + "\n")
            // CREATE_DIRECTORY rejects old output; only publish a manifest after all assertions/cleanup.
            Files.createDirectory(output.toPath())
            for (file in requireNotNull(staging.listFiles()).sortedBy { it.name == "component.json" }) {
                Files.move(file.toPath(), output.resolve(file.name).toPath())
            }
            println("Compose component ${if (reference == null) "PROBE (not original acceptance)" else "actual"} → $output")
        } finally { staging.deleteRecursively() }
    }

    @Test
    fun paneWithoutActiveSessionUsesLegacyAddMenu() = runSkikoComposeUiTest(size = Size(900f, 600f)) {
        setContent {
            HarnessTheme(HarnessThemeMode.Light) {
                Box(Modifier.fillMaxSize().padding(bottom = 40.dp), contentAlignment = Alignment.BottomCenter) {
                    LiveConversationComposer(state = ConversationState(), isHomeComposer = false,
                        onDraftChange = {}, onSubmit = {}, onCancel = {}, models = emptyList(),
                        selectedModel = null, onModelSelect = {}, submitUnavailableReason = null,
                        permission = ComposerPermission.Ask, onPermissionSelect = {})
                }
            }
        }
        onNodeWithTag("live-composer-attachment").performMouseInput { click() }
        onNodeWithTag("live-composer-add-menu").assertExists()
        onNodeWithTag("live-composer-add-AddFiles").assertExists()
        onNodeWithTag("live-composer-add-scroll").assertDoesNotExist()
    }

    /** Paired tight-root exports, opened by the real product trigger rather than injected state. */
    @Test
    fun dumpComposerAddButtonAndMenu() {
        val baseline = System.getenv("REPLICA_COMPONENT_BASELINE") ?: return
        val referenceFile = File(baseline, "component.json").canonicalFile
        val referenceBytes = referenceFile.readBytes()
        val reference = Json.parseToJsonElement(referenceBytes.decodeToString()).jsonObject
        val component = reference.text("component")
        if (component !in setOf("composer-add-button", "composer-add-menu")) return
        val menu = component == "composer-add-menu"
        val partTags = if (menu) listOf("AddFiles", "AttachClaude", "UseWorkInProject", "SetTarget",
            "PlanMode", "Draw", "Documents", "Pdf", "AddHeading", "PluginsHeading").associateWith { "live-composer-add-$it" }
            else mapOf("icon" to "live-composer-add-icon")
        val target = if (menu) "AttachClaude" else "icon"
        val contract = buildJsonObject {
            putJsonArray("parts") { partTags.keys.forEach { add(it) } }; put("target", target)
            putJsonArray("states") { add("default"); add("hover") }
        }
        require(reference.text("schema") == "replica-component/v1" && reference.text("kind") == "reference")
        require(reference.getValue("complete").jsonPrimitive.boolean && reference.getValue("contract") == contract)
        val meta = reference.getValue("meta").jsonObject
        require(meta.text("theme") == "light")
        val width = meta.number("width"); val height = meta.number("height"); val density = meta.number("density")
        val output = File(requireNotNull(System.getenv("REPLICA_COMPONENT_ACTUAL"))).canonicalFile
        require(!output.exists() && !output.toPath().startsWith(referenceFile.parentFile.toPath()) &&
            !referenceFile.parentFile.toPath().startsWith(output.toPath()))
        output.parentFile.mkdirs()
        val staging = Files.createTempDirectory(output.parentFile.toPath(), ".composer-add-pair-").toFile()
        val captures = linkedMapOf<String, JsonObject>()
        val interactionEvents = mutableListOf<JsonObject>()
        try {
            runSkikoComposeUiTest(size = Size(width * density, height * density)) {
                setContent {
                    CompositionLocalProvider(LocalDensity provides Density(density)) {
                        HarnessTheme(HarnessThemeMode.Light) {
                            check(LocalDensity.current.density == density)
                            Box(Modifier.fillMaxSize().testTag("replica-add-window").padding(bottom = 40.dp), contentAlignment = Alignment.BottomCenter) {
                                Box(Modifier.width(736.dp)) {
                                    LiveConversationComposer(state = ConversationState(), isHomeComposer = true,
                                        onDraftChange = {}, onSubmit = { error("No submission") }, onCancel = {}, models = emptyList(),
                                        selectedModel = null, onModelSelect = {}, submitUnavailableReason = null,
                                        permission = ComposerPermission.Ask, onPermissionSelect = {},
                                        onAddAttachment = { error("No menu action may execute") })
                                }
                            }
                        }
                    }
                }
                fun n(tag: String) = onNodeWithTag(tag, useUnmergedTree = true)
                fun settle() { mainClock.advanceTimeBy(500); waitForIdle() }
                val button = n("live-composer-attachment")
                if (menu) { button.performMouseInput { click() }; settle() }
                val root = if (menu) n("live-composer-add-menu") else button
                for (state in listOf("default", "hover")) {
                    if (state == "hover") n(partTags.getValue(target)).performMouseInput { moveTo(center) }
                    else button.performMouseInput { moveTo(Offset(-60f, -30f)) }
                    settle()
                    val rootBounds = root.fetchSemanticsNode().boundsInRoot
                    val hoverNode = if (menu) n(partTags.getValue(target)) else button
                    val hovered = hoverNode.fetchSemanticsNode().config.getOrElse(ComposerAddHovered) { false }
                    assertEquals(state == "hover", hovered)
                    val focused = n(partTags.getValue(target)).fetchSemanticsNode().config
                        .getOrElse(SemanticsProperties.Focused) { false }
                    assertFalse(focused)
                    val image = "$component.$state.png"
                    val bytes = Image.makeFromBitmap(root.captureToImage().asSkiaBitmap()).use { im ->
                        requireNotNull(im.encodeToData()).use { it.bytes }
                    }
                    File(staging, image).writeBytes(bytes)
                    captures[state] = buildJsonObject {
                        putJsonObject("root") { put("rect", rootBounds.toJson(density)) }
                        putJsonObject("parts") { partTags.forEach { (part, tag) ->
                            putJsonObject(part) { put("rect", n(tag).fetchSemanticsNode().boundsInRoot.toJson(density)) }
                        } }
                        putJsonObject("interaction") {
                            put("driver", "Compose performMouseInput; observed MutableInteractionSource hover")
                            put("hovered", hovered); put("focused", focused); put("focusVisible", JsonNull)
                        }
                        put("image", image); put("imageSha256", bytes.sha256())
                    }
                }
                if (menu) {
                    fun selected(key: String) = n("live-composer-add-$key").fetchSemanticsNode().config
                        .getOrElse(SemanticsProperties.Selected) { false }
                    val menuDescendants = hasAnyAncestor(hasTestTag("live-composer-add-menu"))
                    fun markedRows(matcher: SemanticsMatcher) = onAllNodes(menuDescendants and matcher, useUnmergedTree = true)
                        .fetchSemanticsNodes().map { it.config[SemanticsProperties.TestTag].removePrefix("live-composer-add-") }
                    fun selectedRows() = markedRows(SemanticsMatcher.expectValue(SemanticsProperties.Selected, true))
                    fun hoveredRows() = markedRows(SemanticsMatcher.expectValue(ComposerAddHovered, true))
                    fun record(label: String) {
                        val open = onAllNodesWithTag("live-composer-add-menu", useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty()
                        interactionEvents += buildJsonObject {
                            put("label", label); put("menuOpen", open)
                            put("editorFocused", n("live-composer-editor").fetchSemanticsNode().config
                                .getOrElse(SemanticsProperties.Focused) { false })
                            put("buttonFocused", button.fetchSemanticsNode().config.getOrElse(SemanticsProperties.Focused) { false })
                            if (open) {
                                putJsonArray("selected") { selectedRows().forEach { add(it) } }
                                putJsonArray("hovered") { hoveredRows().forEach { add(it) } }
                            }
                        }
                    }
                    fun saveImage(name: String, tag: String) {
                        val bytes = Image.makeFromBitmap(n(tag).captureToImage().asSkiaBitmap()).use { im ->
                            requireNotNull(im.encodeToData()).use { it.bytes }
                        }
                        File(staging, name).writeBytes(bytes)
                    }
                    assertEquals(true, selected("AttachClaude")); assertFalse(selected("AddFiles")); record("hover-second-no-action")
                    root.performKeyInput { pressKey(Key.DirectionDown) }; settle()
                    assertEquals(true, selected("UseWorkInProject")); record("keyboard-down")
                    root.performKeyInput { pressKey(Key.DirectionUp) }; settle()
                    assertEquals(true, selected("AttachClaude")); record("keyboard-up")
                    root.performKeyInput { pressKey(Key.Escape) }; settle()
                    n("live-composer-add-menu").assertDoesNotExist(); record("escape-close")
                    button.performMouseInput { click() }; settle()
                    assertEquals(true, selected("AddFiles")); record("reopen-default")
                    button.performMouseInput { click() }; settle()
                    n("live-composer-add-menu").assertDoesNotExist(); record("second-trigger-click-close")
                    button.performMouseInput { click() }; settle()
                    n("live-composer-add-menu").performMouseInput { click(Offset(-10f, -10f)) }; settle()
                    n("live-composer-add-menu").assertDoesNotExist(); record("outside-blank-close")
                    button.performMouseInput { click() }; settle()
                    n("live-composer-add-scroll").performMouseInput { moveTo(center); scroll(240f) }; settle()
                    var axis = n("live-composer-add-scroll").fetchSemanticsNode().config[SemanticsProperties.VerticalScrollAxisRange]
                    check(axis.value() > 0f)
                    interactionEvents += buildJsonObject { put("label", "wheel-down"); put("scroll", axis.value()); put("max", axis.maxValue()) }
                    saveImage("compose-menu-scrolled.png", "live-composer-add-menu")
                    n("live-composer-add-scroll").performMouseInput { moveTo(center); scroll(-1000f) }; settle()
                    axis = n("live-composer-add-scroll").fetchSemanticsNode().config[SemanticsProperties.VerticalScrollAxisRange]
                    assertEquals(0f, axis.value()); record("wheel-return-top")
                    n("live-composer-add-menu").performKeyInput { pressKey(Key.Escape) }; settle()
                    val editor = n("live-composer-editor")
                    editor.assertIsFocused()
                    editor.performKeyInput { pressKey(Key.Tab) }; settle(); button.assertIsFocused()
                    record("tab-to-add"); saveImage("compose-keyboard-focus-window.png", "replica-add-window")
                    fun openWithKey(key: Key, label: String) {
                        // Put the pointer outside the popup before each keyboard open.
                        n("replica-add-window").performMouseInput { moveTo(Offset(12f, 12f)) }; settle()
                        button.performKeyInput { pressKey(key) }; settle()
                        root.assertExists()
                        assertEquals(emptyList(), hoveredRows(), "$label: hover must not drive selection")
                        assertEquals(listOf("AddFiles"), selectedRows(), "$label: default selected row")
                        record(label)
                    }
                    openWithKey(Key.Enter, "keyboard-enter-open")
                    n("live-composer-add-menu").performKeyInput { pressKey(Key.Escape) }; settle(); record("keyboard-escape-close")
                    editor.assertIsFocused()
                    editor.performKeyInput { pressKey(Key.Tab) }; settle(); button.assertIsFocused()
                    openWithKey(Key.Spacebar, "keyboard-space-open")
                    n("live-composer-add-menu").performKeyInput { pressKey(Key.Escape) }; settle()
                    n("live-composer-add-menu").assertDoesNotExist(); record("restored-closed-no-action")
                }
            }
            File(staging, "interaction-checks.json").writeText(buildJsonObject {
                put("source", "actual Compose input events and semantic state; no backend or action callback invoked")
                put("complete", true); put("events", JsonArray(interactionEvents))
            }.toString())
            File(staging, "component.json").writeText(buildJsonObject {
                put("schema", "replica-component/v1"); put("kind", "actual"); put("component", component)
                put("complete", true); put("contract", contract); put("meta", meta); put("capturedAt", Instant.now().toString())
                put("referenceSha256", referenceBytes.sha256())
                putJsonObject("source") {
                    put("kind", "compose-jvm"); put("testClass", "im.hikaru.harness.client.app.ComposerComponentDumpTest")
                    put("os", System.getProperty("os.name")); put("javaVersion", System.getProperty("java.version"))
                    put("fixture", "736dp live composer; real trigger click; tight button/menu semantic roots")
                }
                put("states", JsonObject(captures))
            }.toString())
            Files.createDirectory(output.toPath())
            for (file in requireNotNull(staging.listFiles()).sortedBy { it.name == "component.json" })
                Files.move(file.toPath(), output.resolve(file.name).toPath())
        } finally { staging.deleteRecursively() }
    }

    private fun Rect.toJson(density: Float) = buildJsonObject {
        put("x0", left / density); put("y0", top / density); put("w", width / density); put("h", height / density)
    }
    private fun ByteArray.sha256() = MessageDigest.getInstance("SHA-256").digest(this).toHexString()
    private fun JsonObject.text(key: String) = getValue(key).jsonPrimitive.content
    private fun JsonObject.number(key: String) = getValue(key).jsonPrimitive.float
}
