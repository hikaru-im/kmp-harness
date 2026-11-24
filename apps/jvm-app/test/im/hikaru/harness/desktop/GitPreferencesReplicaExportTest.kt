package im.hikaru.harness.desktop

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.awt.ComposeWindow
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.focus.FocusManager
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.asSkiaBitmap
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.graphics.toAwtImage
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.onPointerEvent
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.*
import androidx.compose.ui.test.v2.runSkikoComposeUiTest
import androidx.compose.ui.unit.Density
import im.hikaru.harness.client.app.HarnessApp
import im.hikaru.harness.client.app.HarnessDestination
import im.hikaru.harness.client.settings.GitPreferencesRepository
import im.hikaru.harness.client.settings.MemoryGitPreferencesStore
import im.hikaru.harness.ui.foundation.HarnessThemeMode
import java.awt.EventQueue
import java.awt.KeyboardFocusManager
import java.awt.Point
import java.awt.Rectangle
import java.awt.Robot
import java.awt.Window
import java.awt.event.InputEvent
import java.io.ByteArrayOutputStream
import java.io.File
import java.nio.file.Files
import javax.imageio.ImageIO
import java.nio.file.LinkOption.NOFOLLOW_LINKS
import java.security.MessageDigest
import java.nio.file.attribute.PosixFilePermissions
import java.time.Instant
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicReference
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.swing.Swing
import kotlinx.serialization.json.*
import org.jetbrains.skia.Image
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** Opt-in paired evidence from the production HarnessApp route, using in-memory preferences. */
@OptIn(ExperimentalTestApi::class, ExperimentalComposeUiApi::class)
class GitPreferencesReplicaExportTest {
    @Test
    fun exportGitPreferencesStates() {
        val baseline = System.getenv("REPLICA_GIT_PREFERENCES_BASELINE")
        val actual = System.getenv("REPLICA_GIT_PREFERENCES_ACTUAL")
        if (baseline == null && actual == null) return
        val baselineDir = File(requireNotNull(baseline)).toPath().toRealPath()
        val referenceFile = baselineDir.resolve("component.json").toFile()
        require(referenceFile.toPath().toRealPath().parent == baselineDir) { "Reference manifest must be inside baseline" }
        val output = File(requireNotNull(actual)).absoluteFile
        val outputPath = output.toPath().normalize()
        require(!outputPath.startsWith(baselineDir) && !baselineDir.startsWith(outputPath)) { "Actual must be separate from baseline" }
        require(!Files.exists(outputPath, NOFOLLOW_LINKS)) { "Choose a new actual evidence directory" }

        val component = "settings-git-page"
        val schema = "replica-component/v1"
        val stateNames = listOf("default", "hover", "focus")
        val frameTag = "settings:git:preferences"
        val partTags = linkedMapOf(
            "branchPrefix" to "branch-prefix",
            "forcePush" to "force-push",
            "draftPullRequest" to "draft-pr",
            "commitInstructions" to "commit-instructions",
            "pullRequestInstructions" to "pr-instructions",
        )
        val disabled = listOf("forcePush", "draftPullRequest", "pullRequestInstructions")
        val contract = buildJsonObject {
            putJsonArray("parts") { partTags.keys.forEach { add(it) } }
            put("target", "branchPrefix")
            putJsonArray("states") { stateNames.forEach { add(it) } }
        }
        val meta = buildJsonObject {
            put("theme", "light"); put("width", 2554); put("height", 1317); put("density", 1)
        }
        val referenceBytes = referenceFile.readBytes() // Only the manifest; image integrity is checked by the offline verifier.
        val reference = Json.parseToJsonElement(referenceBytes.decodeToString()).jsonObject
        require(reference["schema"] == JsonPrimitive(schema) && reference["kind"] == JsonPrimitive("reference") &&
            reference["complete"] == JsonPrimitive(true) && reference["component"] == JsonPrimitive(component) &&
            reference["contract"] == contract && reference["meta"] == meta) { "Incompatible Git Preferences reference" }

        Files.createDirectories(output.parentFile.toPath())
        val staging = Files.createTempDirectory(output.parentFile.toPath(), ".git-preferences-export-").toFile()
        val captures = linkedMapOf<String, JsonObject>()
        try {
            runSkikoComposeUiTest(size = Size(2554f, 1317f)) {
                lateinit var focusManager: FocusManager
                var density = 0f
                // Observe actual events without installing hover behavior in the product control.
                var pointer: Offset? = null
                setContent {
                    CompositionLocalProvider(LocalDensity provides Density(1f, 1f)) {
                        val focus = LocalFocusManager.current
                        val composedDensity = LocalDensity.current.density
                        SideEffect { focusManager = focus; density = composedDensity }
                        Box(Modifier.fillMaxSize().testTag("git-preferences-export-viewport")
                            .onPointerEvent(PointerEventType.Enter) { pointer = it.changes.first().position }
                            .onPointerEvent(PointerEventType.Move) { pointer = it.changes.first().position }
                            .onPointerEvent(PointerEventType.Exit) { pointer = null }) {
                            HarnessApp(
                                connection = null,
                                initialDestination = HarnessDestination.Settings,
                                themeMode = HarnessThemeMode.Light,
                                gitPreferencesRepository = remember { GitPreferencesRepository(MemoryGitPreferencesStore()) },
                            )
                        }
                    }
                }
                fun node(tag: String) = onNodeWithTag(tag, useUnmergedTree = true)
                val viewport = node("git-preferences-export-viewport")
                val root = node("main-surface")
                val frame = node(frameTag)
                val parts = partTags.mapValues { (_, tag) -> node("$frameTag:$tag") }
                val branchPrefix = parts.getValue("branchPrefix")
                fun settle() {
                    mainClock.advanceTimeBy(500)
                    waitForIdle()
                }
                val gitRow = onNodeWithTag("settings-row-git").assertIsDisplayed()
                gitRow.performMouseInput { click() }
                waitUntil(timeoutMillis = 5_000) {
                    onAllNodes(hasTestTag("$frameTag:branch-prefix") and isEnabled(), useUnmergedTree = true)
                        .fetchSemanticsNodes().size == 1
                }
                settle()
                assertEquals(1f, density)
                assertEquals(Rect(0f, 0f, 2554f, 1317f), viewport.fetchSemanticsNode().boundsInRoot)
                onNode(hasTestTag(frameTag) and hasAnyAncestor(hasTestTag("main-surface")), useUnmergedTree = true)
                    .assertIsDisplayed()

                fun reset() {
                    runOnIdle { focusManager.clearFocus(force = true) }
                    // Park inside the measured viewport but outside the branch-prefix field.
                    viewport.performMouseInput { moveTo(Offset(1f, 1f)) }
                    settle()
                }
                fun screenshot(): ByteArray = Image.makeFromBitmap(root.captureToImage().asSkiaBitmap()).use { image ->
                    requireNotNull(image.encodeToData()).use { it.bytes }
                }
                for (state in stateNames) {
                    reset()
                    when (state) {
                        "hover" -> branchPrefix.performMouseInput { moveTo(center) }
                        "focus" -> branchPrefix.performSemanticsAction(SemanticsActions.RequestFocus) { assertTrue(it()) }
                    }
                    // Focus has a blinking real caret. Sample a fixed test-clock instant instead of
                    // treating different blink phases as unsettled layout or hiding the caret.
                    if (state == "focus") {
                        mainClock.advanceTimeBy(160)
                        waitForIdle()
                    } else {
                        settle()
                    }
                    val bounds = root.assertIsDisplayed().fetchSemanticsNode().boundsInRoot
                    frame.assertIsDisplayed()
                    val partBounds = parts.mapValues { (name, part) ->
                        if (name in disabled) part.assertIsNotEnabled() else part.assertIsEnabled()
                        part.assertIsDisplayed().fetchSemanticsNode().boundsInRoot
                    }
                    val target = partBounds.getValue("branchPrefix")
                    val observed = runOnIdle { requireNotNull(pointer) }
                    val hovered = target.contains(observed)
                    val focused = state == "focus"
                    assertEquals(state == "hover", hovered)
                    if (focused) branchPrefix.assertIsFocused() else branchPrefix.assertIsNotFocused()
                    if (focused) mainClock.autoAdvance = false
                    val imageBytes = try {
                        screenshot().also { first ->
                            if (!focused) settle()
                            assertEquals(first.sha256(), screenshot().sha256(), "Unsettled screenshot for $state")
                        }
                    } finally {
                        mainClock.autoAdvance = true
                    }
                    val imageSha = imageBytes.sha256()
                    val file = "$component.$state.png"
                    File(staging, file).writeBytes(imageBytes)
                    captures[state] = buildJsonObject {
                        putJsonObject("root") { put("rect", bounds.toJson()) }
                        putJsonObject("parts") {
                            partBounds.forEach { (name, box) -> putJsonObject(name) { put("rect", box.toJson()) } }
                        }
                        putJsonObject("interaction") {
                            put("hovered", hovered); put("focused", focused); put("focusVisible", JsonNull)
                            put("driver", if (focused) "Compose.SemanticsActions.RequestFocus" else "Compose.performMouseInput")
                            putJsonObject("observedPointerInRoot") { put("x", observed.x); put("y", observed.y) }
                        }
                        put("image", file); put("imageSha256", imageSha)
                    }
                }
                reset()
                branchPrefix.assertIsNotFocused()
                assertEquals(captures.getValue("default")["imageSha256"], JsonPrimitive(screenshot().sha256()))
            }
            val manifest = buildJsonObject {
                put("schema", schema); put("kind", "actual"); put("component", component)
                put("complete", true); put("capturedAt", Instant.now().toString())
                put("referenceSha256", referenceBytes.sha256())
                put("contract", contract); put("meta", meta); put("states", JsonObject(captures))
                putJsonObject("source") {
                    put("kind", "compose-jvm"); put("testClass", GitPreferencesReplicaExportTest::class.java.name)
                    put("os", System.getProperty("os.name")); put("javaVersion", System.getProperty("java.version"))
                    put("scope", "Headless HarnessApp Settings → Git route, main-surface, memory repository; no native window chrome")
                    put("hoverEvidence", "Real Compose mouse movement observed within the branch-prefix bounds; no CSS hover or focus-visible claim")
                    putJsonArray("disabledParts") { disabled.forEach { add(it) } }
                }
            }
            File(staging, "component.json").writeText(manifest.toString() + "\n")
            // Reserve a never-existing destination without rename-overwrite semantics, then publish
            // only into our newly created directory. Clean it on failure; never touch pre-existing paths.
            Files.createDirectory(outputPath)
            try {
                staging.listFiles()!!.forEach { staged ->
                    Files.move(staged.toPath(), outputPath.resolve(staged.name))
                }
            } catch (failure: Throwable) {
                output.deleteRecursively()
                throw failure
            }
        } finally {
            staging.deleteRecursively()
        }
    }

    /** Native route; use REPLICA_GIT_PREFERENCES_NATIVE=true only in an unobscured GUI session. */
    @Test
    @OptIn(ExperimentalComposeUiApi::class, androidx.compose.runtime.tooling.ComposeToolingApi::class)
    fun exportNativeGitPreferencesStates() {
        if (System.getenv("REPLICA_GIT_PREFERENCES_NATIVE") != "true") return
        val component = "settings-git-page"
        val baseline = File(requireNotNull(System.getenv("REPLICA_GIT_PREFERENCES_BASELINE"))).toPath().toRealPath()
        val referenceFile = baseline.resolve("component.json").toRealPath()
        require(referenceFile.parent == baseline)
        val referenceBytes = Files.readAllBytes(referenceFile)
        val reference = Json.parseToJsonElement(referenceBytes.decodeToString()).jsonObject
        val actual = File(requireNotNull(System.getenv("REPLICA_GIT_PREFERENCES_ACTUAL"))).canonicalFile
        val actualPath = actual.toPath()
        require(!actualPath.startsWith(baseline) && !baseline.startsWith(actualPath)) { "Actual must be separate from reference" }
        require(!Files.exists(actualPath, NOFOLLOW_LINKS)) { "Choose a new actual evidence directory" }

        val states = listOf("default", "hover", "focus")
        val frameTag = "settings:git:preferences"
        val partTags = linkedMapOf(
            "branchPrefix" to "$frameTag:branch-prefix",
            "forcePush" to "$frameTag:force-push",
            "draftPullRequest" to "$frameTag:draft-pr",
            "commitInstructions" to "$frameTag:commit-instructions",
            "pullRequestInstructions" to "$frameTag:pr-instructions",
        )
        val disabledParts = setOf("forcePush", "draftPullRequest", "pullRequestInstructions")
        val contract = buildJsonObject {
            putJsonArray("parts") { partTags.keys.forEach { add(it) } }
            put("target", "branchPrefix")
            putJsonArray("states") { states.forEach { add(it) } }
        }
        val expectedMeta = reference.getValue("meta").jsonObject
        val requestedWidth = expectedMeta.getValue("width").jsonPrimitive.int
        val requestedHeight = expectedMeta.getValue("height").jsonPrimitive.int
        require(reference["schema"] == JsonPrimitive("replica-component/v1") && reference["kind"] == JsonPrimitive("reference") &&
            reference["complete"] == JsonPrimitive(true) && reference["component"] == JsonPrimitive(component) &&
            reference["contract"] == contract && expectedMeta["theme"] == JsonPrimitive("light")) { "Incompatible Git Settings reference" }

        fun <T> edt(block: () -> T): T {
            if (EventQueue.isDispatchThread()) return block()
            val task = java.util.concurrent.FutureTask(block)
            EventQueue.invokeAndWait(task)
            return try { task.get() } catch (e: java.util.concurrent.ExecutionException) { throw requireNotNull(e.cause) }
        }
        data class Node(val tag: String, val bounds: Rect, val ancestors: Set<String>, val focused: Boolean,
                        val disabled: Boolean, val selected: Boolean)

        val exit = AtomicReference<(() -> Unit)?>(null)
        val failure = AtomicReference<Throwable?>(null)
        val existingWindows = edt { Window.getWindows().toSet() }
        // These values are written and read only on EDT, including the in-window draw callback.
        lateinit var appLayer: GraphicsLayer
        var layerBounds = Rect.Zero
        var composedDensity = 0f
        var pointerInLayer: Offset? = null
        var recordedFrame = 0
        val redraw = mutableIntStateOf(0)
        val app = Thread({
            try {
                androidx.compose.ui.window.application(exitProcessOnExit = false) {
                    SideEffect { exit.set { exitApplication() } }
                    im.hikaru.harness.desktop.window.DesktopHarnessWindow(
                        width = requestedWidth,
                        height = requestedHeight,
                        themeMode = HarnessThemeMode.Light,
                        onCloseRequest = { exitApplication() },
                    ) {
                        val layer = rememberGraphicsLayer()
                        val density = LocalDensity.current.density
                        SideEffect { appLayer = layer; composedDensity = density }
                        Box(Modifier.fillMaxSize()
                            .onGloballyPositioned { layerBounds = it.boundsInRoot() }
                            .onPointerEvent(PointerEventType.Enter) { pointerInLayer = it.changes.first().position }
                            .onPointerEvent(PointerEventType.Move) { pointerInLayer = it.changes.first().position }
                            .onPointerEvent(PointerEventType.Exit) { pointerInLayer = null }
                            .drawWithContent {
                                redraw.intValue
                                layer.record(size = androidx.compose.ui.unit.IntSize(size.width.toInt(), size.height.toInt())) {
                                    this@drawWithContent.drawContent()
                                }
                                drawLayer(layer)
                                recordedFrame++
                            }) {
                            HarnessApp(
                                connection = null,
                                initialDestination = HarnessDestination.Harness,
                                themeMode = HarnessThemeMode.Light,
                                gitPreferencesRepository = remember { GitPreferencesRepository(MemoryGitPreferencesStore()) },
                                shellLayoutRepository = remember {
                                    im.hikaru.harness.client.shell.ShellLayoutRepository(
                                        im.hikaru.harness.client.shell.MemoryShellLayoutStore(
                                            im.hikaru.harness.client.shell.ShellLayoutSettings(navigatorWidth = 288f)
                                        )
                                    )
                                },
                            )
                        }
                    }
                }
            } catch (t: Throwable) {
                failure.set(t)
            }
        }, "git-preferences-native-export").apply { isDaemon = true }

        fun <T : Any> await(description: String, seconds: Long = 15, probe: () -> T?): T {
            val deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(seconds)
            do {
                failure.get()?.let { throw AssertionError("Native Compose application failed", it) }
                edt(probe)?.let { return it }
                Thread.sleep(40)
            } while (System.nanoTime() < deadline)
            error("Timed out waiting for $description; run in an unobscured GUI session without other input")
        }

        val privateDirectory = PosixFilePermissions.asFileAttribute(PosixFilePermissions.fromString("rwx------"))
        val outputParent = requireNotNull(actualPath.parent)
        Files.createDirectories(outputParent)
        val staging = Files.createTempDirectory(outputParent, ".git-preferences-native-", privateDirectory).toFile()
        var actualReserved = false
        try {
            app.start()
            fun newVisibleWindows() = Window.getWindows().filter { it !in existingWindows && it.isShowing }
            val window = await("the single owned ComposeWindow", seconds = 45) {
                newVisibleWindows().singleOrNull()?.let { it as? ComposeWindow }?.takeIf { it.title == "KMP Harness" }
            }
            edt { window.toFront(); window.requestFocus() }
            fun activeOwnedWindow() = newVisibleWindows().singleOrNull() === window && window.isDisplayable &&
                window.isShowing && window.isActive && KeyboardFocusManager.getCurrentKeyboardFocusManager().activeWindow === window
            val graphics = await("the active owned ComposeWindow") { window.graphicsConfiguration.takeIf { activeOwnedWindow() } }
            val displayBounds = Rectangle(graphics.bounds)
            val displayTransform = graphics.defaultTransform
            val robot = Robot(graphics.device)
            fun requireOwnedDisplay() {
                check(activeOwnedWindow()) { "Refusing native input/capture: the single owned test window is no longer active/showing" }
                val current = window.graphicsConfiguration
                check(current.device == graphics.device && current.bounds == displayBounds && current.defaultTransform == displayTransform &&
                    displayBounds.contains(window.bounds)) { "Refusing input/capture: the owned window moved off its original display or its display scaling changed" }
            }

            // Snapshot mutable semantics on EDT. The sole fixture marker is drawn by the same owner.
            fun nodes(): List<Node> {
                val found = mutableListOf<Node>()
                fun visit(node: SemanticsNode, ancestors: Set<String>) {
                    val config = node.config
                    val tag = if (config.contains(SemanticsProperties.TestTag)) config[SemanticsProperties.TestTag] else null
                    if (tag != null) found += Node(tag, node.boundsInRoot, ancestors,
                        config.contains(SemanticsProperties.Focused) && config[SemanticsProperties.Focused],
                        config.contains(SemanticsProperties.Disabled), config.contains(SemanticsProperties.Selected) && config[SemanticsProperties.Selected])
                    node.children.forEach { visit(it, if (tag == null) ancestors else ancestors + tag) }
                }
                window.semanticsOwners.forEach { visit(it.unmergedRootSemanticsNode, emptySet()) }
                return found
            }
            fun List<Node>.findTag(tag: String) = single { it.tag == tag }
            fun awaitTag(tag: String) = await("visible semantics tag '$tag'") {
                nodes().singleOrNull { it.tag == tag && it.bounds.width > 0f && it.bounds.height > 0f }
            }
            fun toScreen(rect: Rect): Point = edt {
                requireOwnedDisplay()
                val pane = window.contentPane
                val origin = pane.locationOnScreen
                val p = Point(origin.x + rect.center.x.toInt(), origin.y + rect.center.y.toInt())
                check(Rectangle(origin, pane.size).contains(p) && displayBounds.contains(p)) { "Input target is outside the owned viewport" }
                p
            }
            fun checkInput(point: Point) = edt {
                requireOwnedDisplay()
                val pane = window.contentPane
                check(Rectangle(pane.locationOnScreen, pane.size).contains(point) && displayBounds.contains(point)) {
                    "Refusing input outside the owned window viewport"
                }
            }
            fun move(point: Point) { checkInput(point); robot.mouseMove(point.x, point.y); robot.waitForIdle() }
            fun click(node: Node) {
                val point = toScreen(node.bounds)
                move(point)
                checkInput(point)
                robot.mousePress(InputEvent.BUTTON1_DOWN_MASK)
                try { robot.delay(70) } finally { robot.mouseRelease(InputEvent.BUTTON1_DOWN_MASK) }
                robot.waitForIdle()
            }
            click(awaitTag("rail-account"))
            click(awaitTag("account-menu-settings"))
            click(awaitTag("settings-row-git"))
            awaitTag(partTags.getValue("branchPrefix"))

            val initialNodes = edt { nodes() }
            val selectedRow = initialNodes.findTag("settings-row-git")
            assertTrue(selectedRow.selected, "The production Settings navigator must select Git")
            assertTrue("main-surface" in initialNodes.findTag(frameTag).ancestors)
            val titleStrip = initialNodes.findTag("harness-tab-strip").bounds
            val navigator = initialNodes.findTag("settings-navigator").bounds
            val initialRoot = initialNodes.findTag("main-surface").bounds
            println("Git settings geometry column=${initialNodes.findTag("${frameTag}-column").bounds}, commit=${initialNodes.findTag(partTags.getValue("commitInstructions")).bounds}, pr=${initialNodes.findTag(partTags.getValue("pullRequestInstructions")).bounds}")
            val measuredMeta = edt {
                requireOwnedDisplay()
                val view = window.contentPane.size
                val scene = window.semanticsOwners.map { it.unmergedRootSemanticsNode.boundsInRoot }
                    .single { it.width == view.width * composedDensity && it.height == view.height * composedDensity }
                assertEquals(Rect(0f, 0f, view.width * composedDensity, view.height * composedDensity), scene)
                assertEquals(composedDensity.toDouble(), displayTransform.scaleX)
                assertEquals(composedDensity.toDouble(), displayTransform.scaleY)
                // This exporter deliberately fails on other densities rather than scaling input or images.
                assertEquals(1f, composedDensity, "Native evidence requires a 1× display; no capture scaling is performed")
                buildJsonObject {
                    put("theme", "light"); put("width", view.width); put("height", view.height); put("density", composedDensity.toInt())
                }
            }
            assertEquals(expectedMeta, measuredMeta, "Measured native viewport/density differ from the reference capture environment")
            assertEquals(44f, titleStrip.height, "Measured production title strip")
            assertEquals(288f, navigator.width, "Measured production Settings navigator")
            assertTrue(initialRoot.left >= navigator.right && initialRoot.top >= titleStrip.bottom)

            fun drawFreshFrame() {
                val previous = edt { requireOwnedDisplay(); recordedFrame.also { redraw.intValue++ } }
                await("the next live app-rendering frame") { true.takeIf { recordedFrame > previous } }
            }
            fun snapshot(componentBounds: Rect): ByteArray {
                val image = runBlocking(Dispatchers.Swing) {
                    requireOwnedDisplay()
                    val origin = layerBounds.topLeft
                    val left = (componentBounds.left - origin.x).toInt()
                    val top = (componentBounds.top - origin.y).toInt()
                    val width = componentBounds.width.toInt()
                    val height = componentBounds.height.toInt()
                    assertEquals(Rect(left.toFloat(), top.toFloat(), (left + width).toFloat(), (top + height).toFloat()),
                        componentBounds.translate(-origin), "Capture crop must map exactly to recorded pixels")
                    val bitmap = appLayer.toImageBitmap()
                    val pixels = org.jetbrains.skia.Image.makeFromBitmap(bitmap.asSkiaBitmap()).use {
                        requireNotNull(it.encodeToData(org.jetbrains.skia.EncodedImageFormat.PNG)).bytes
                    }.let { ImageIO.read(it.inputStream()) }
                    assertEquals(layerBounds.width.toInt(), pixels.width)
                    assertEquals(layerBounds.height.toInt(), pixels.height)
                    check(Rectangle(0, 0, pixels.width, pixels.height).contains(Rectangle(left, top, width, height))) {
                        "The live main-surface is not wholly inside the recorded app layer"
                    }
                    pixels.getSubimage(left, top, width, height)
                }
                val center = image.getRGB(image.width / 4, image.height / 2)
                check(center ushr 24 == 255 && (center and 0xff) >= 240) { "Expected an opaque light main-surface background" }
                val pixels = image.getRGB(0, 0, image.width, image.height, null, 0, image.width)
                check(pixels.count { it ushr 24 == 255 } >= pixels.size * 0.99 &&
                    pixels.count { it ushr 24 == 255 && (it and 0xffffff) < 0x808080 } >= 100) {
                    "Recorded component crop is blank, transparent or missing its content"
                }
                return ByteArrayOutputStream().use { out ->
                    check(ImageIO.write(image, "png", out))
                    out.toByteArray()
                }.also { encoded ->
                    val decoded = requireNotNull(ImageIO.read(encoded.inputStream()))
                    assertEquals(componentBounds.width.toInt(), decoded.width)
                    assertEquals(componentBounds.height.toInt(), decoded.height)
                }
            }
            fun observedPointer() = pointerInLayer?.let { it + layerBounds.topLeft }
            val targetTag = partTags.getValue("branchPrefix")
            val park = toScreen(selectedRow.bounds)
            val captures = linkedMapOf<String, JsonObject>()
            for (state in states) {
                val target = awaitTag(targetTag)
                move(park)
                when (state) {
                    "hover" -> move(toScreen(target.bounds))
                    "focus" -> { click(target); move(park) }
                }
                fun stateIsolated(target: Node, pointer: Offset?) = pointer != null &&
                    target.bounds.contains(pointer) == (state == "hover") && target.focused == (state == "focus")
                await("isolated '$state' Compose pointer/focus state") {
                    true.takeIf { stateIsolated(nodes().findTag(targetTag), observedPointer()) }
                }
                drawFreshFrame()
                val (snapshot, pointer) = edt { requireOwnedDisplay(); nodes() to requireNotNull(observedPointer()) }
                val currentTarget = snapshot.findTag(targetTag)
                assertTrue(stateIsolated(currentTarget, pointer))
                val root = snapshot.findTag("main-surface").bounds
                assertEquals(initialRoot, root, "Main-surface geometry changed during capture")
                val parts = partTags.mapValues { (name, tag) ->
                    snapshot.findTag(tag).also {
                        assertEquals(name in disabledParts, it.disabled)
                        check(it.bounds.width > 0 && it.bounds.height > 0 && it.bounds.left >= root.left &&
                            it.bounds.top >= root.top && it.bounds.right <= root.right && it.bounds.bottom <= root.bottom)
                    }
                }
                val imageName = "$state.png"
                val image = snapshot(root)
                assertTrue(edt { stateIsolated(nodes().findTag(targetTag), observedPointer()) })
                File(staging, imageName).writeBytes(image)
                captures[state] = buildJsonObject {
                    putJsonObject("root") { put("rect", root.toJson()) }
                    putJsonObject("parts") { parts.forEach { (name, node) -> putJsonObject(name) { put("rect", node.bounds.toJson()) } } }
                    put("image", imageName); put("imageSha256", image.sha256())
                    putJsonObject("interaction") {
                        put("driver", "AWT Robot in the active test-owned native ComposeWindow")
                        put("hovered", currentTarget.bounds.contains(pointer)); put("focused", currentTarget.focused); put("focusVisible", JsonNull)
                        putJsonObject("observedPointerInRoot") { put("x", pointer.x); put("y", pointer.y) }
                    }
                }
            }
            val output = buildJsonObject {
                put("schema", "replica-component/v1"); put("kind", "actual"); put("component", component)
                put("complete", true); put("capturedAt", Instant.now().toString())
                put("referenceSha256", referenceBytes.sha256())
                put("contract", contract); put("meta", measuredMeta)
                put("states", JsonObject(captures))
                putJsonObject("source") {
                    put("kind", "compose-jvm"); put("testClass", GitPreferencesReplicaExportTest::class.java.name)
                    put("os", System.getProperty("os.name")); put("javaVersion", System.getProperty("java.version"))
                    put("scope", "Crop of a GraphicsLayer recorded and drawn in the live production DesktopHarnessWindow app subtree; not an OS compositor capture")
                    put("hoverEvidence", "Compose Enter/Move/Exit observed in the recorded app subtree; tested against the live branch-prefix bounds")
                    put("buildProvenance", "Host build and source checkout are not bound by this exporter")
                    put("titleStripHeightDp", titleStrip.height / composedDensity)
                    put("navigatorWidthDp", navigator.width / composedDensity)
                    put("recordedAppLayerInRoot", edt { layerBounds }.toJson())
                    putJsonArray("disabledParts") { disabledParts.forEach { add(it) } }
                }
            }
            edt { requireNotNull(exit.get()).invoke() }
            app.join(10_000)
            assertTrue(!app.isAlive, "Native test application did not close")
            failure.get()?.let { throw AssertionError("Native Compose application failed", it) }
            assertTrue(edt { !window.isDisplayable }, "The owned window must be disposed before publication")
            File(staging, "component.json").writeText(output.toString() + "\n")
            Files.createDirectory(actualPath, privateDirectory)
            actualReserved = true
            staging.listFiles()!!.forEach { Files.move(it.toPath(), actualPath.resolve(it.name)) }
        } catch (t: Throwable) {
            if (actualReserved) actual.deleteRecursively()
            throw t
        } finally {
            try {
                if (app.isAlive) {
                    edt { exit.get()?.invoke() }
                    app.join(5_000)
                    if (app.isAlive) app.interrupt()
                }
            } finally {
                staging.deleteRecursively()
            }
        }
    }

    private fun Rect.toJson() = buildJsonObject {
        put("x0", left); put("y0", top); put("w", width); put("h", height)
    }

    private fun ByteArray.sha256() = MessageDigest.getInstance("SHA-256").digest(this).toHexString()
}
