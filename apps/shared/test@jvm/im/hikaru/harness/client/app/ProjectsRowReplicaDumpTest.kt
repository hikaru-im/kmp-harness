package im.hikaru.harness.client.app

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.asSkiaBitmap
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.onPointerEvent
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performMouseInput
import androidx.compose.ui.test.v2.runSkikoComposeUiTest
import androidx.compose.ui.unit.Density
import im.hikaru.contracts.harness.identity.HostId
import im.hikaru.harness.client.connection.Connection
import im.hikaru.harness.client.connection.ConnectionTransport
import im.hikaru.harness.client.projects.*
import im.hikaru.harness.client.page.LocalProjectsPage
import im.hikaru.harness.ui.foundation.HarnessTheme
import im.hikaru.harness.ui.foundation.HarnessThemeMode
import im.hikaru.harness.ui.foundation.HarnessTokens
import kotlinx.serialization.json.*
import org.jetbrains.skia.Image
import java.nio.file.Files
import java.nio.file.Path
import java.security.MessageDigest
import java.time.Instant
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse

/** Exports the production Projects row for the single-project CDP fixture. */
@OptIn(ExperimentalTestApi::class, ExperimentalComposeUiApi::class)
class ProjectsRowReplicaDumpTest {
    @Test
    fun dumpProjectsRow() {
        val baselineArg = System.getenv("REPLICA_PROJECTS_ROW_BASELINE") ?: return
        val baseline = Path.of(baselineArg).toRealPath()
        val referenceFile = baseline.resolve("component.json").toRealPath()
        require(referenceFile.parent == baseline)
        val outputArg = Path.of(requireNotNull(System.getenv("REPLICA_PROJECTS_ROW_ACTUAL"))).toAbsolutePath().normalize()
        val output = outputArg.parent.toRealPath().resolve(outputArg.fileName)
        require(!output.startsWith(baseline) && !baseline.startsWith(output) && Files.notExists(output))
        val referenceBytes = Files.readAllBytes(referenceFile)
        val reference = Json.parseToJsonElement(referenceBytes.decodeToString()).jsonObject
        require(reference["schema"]?.jsonPrimitive?.content == "replica-component/v1")
        require(reference["kind"]?.jsonPrimitive?.content == "reference" && reference["complete"]?.jsonPrimitive?.boolean == true)
        require(reference["source"]?.jsonObject?.get("kind")?.jsonPrimitive?.content == "cdp")
        val component = "projects-list-row"
        require(reference["component"]?.jsonPrimitive?.content == component)
        val contract = buildJsonObject {
            putJsonArray("parts") { add("row"); add("nameGroup") }
            put("target", "row")
            putJsonArray("states") { add("default"); add("hover") }
        }
        require(reference["contract"] == contract)
        val meta = reference.getValue("meta").jsonObject
        val width = meta.getValue("width").jsonPrimitive.int
        val height = meta.getValue("height").jsonPrimitive.int
        require(width in 800..4096 && height in 400..2160 && meta.getValue("density").jsonPrimitive.float == 1f)
        require(meta.getValue("theme").jsonPrimitive.content == "dark")
        val owner = LocalProjectOwner(HostId("replica-projects"))
        val now = 1_765_000_000_000L
        val project = LocalProject(
            LocalProjectId("fixture"),
            "Harness E1 Synthetic Project",
            owner,
            listOf(LocalProjectRoot("/tmp/harness-projects-fixture")),
            pinned = false,
            updatedAtEpochMillis = now - 3_600_000L,
        )
        val binding = LocalProjectBinding(object : Connection {
            override val host get() = error("Renderer fixture has no host service")
            override val session get() = error("Renderer fixture has no session service")
        }, LocalProjectScope(owner.hostId, 0), ConnectionTransport.Local)
        val state = LocalProjectsState(binding, LocalProjectsPhase.Ready,
            snapshot = LocalProjectSnapshot(owner, projects = listOf(project)), canRefresh = true)
        val images = linkedMapOf<String, ByteArray>()
        val samples = linkedMapOf<String, JsonObject>()
        runSkikoComposeUiTest(size = Size(width.toFloat(), height.toFloat())) {
            var pointer: androidx.compose.ui.geometry.Offset? = null
            setContent {
                CompositionLocalProvider(LocalDensity provides Density(1f)) {
                    HarnessTheme(HarnessThemeMode.Dark) {
                        Box(Modifier.fillMaxSize().background(HarnessTokens.Colors.Surface).testTag("projects-fixture")) {
                            Box(Modifier.fillMaxSize().onPointerEvent(PointerEventType.Move) { event ->
                                // The production row and its test semantics use the same root coordinate space.
                                pointer = event.changes.singleOrNull()?.position
                            }) {
                                LocalProjectsPage(
                                    state = state,
                                    query = "",
                                    onQueryChange = {},
                                    onCreate = {},
                                    onRefresh = {},
                                    onOpen = {},
                                    onStart = {},
                                    onEdit = {},
                                    onTogglePin = {},
                                    onRemove = {},
                                    nowEpochMillis = now,
                                )
                            }
                        }
                    }
                }
            }
            val viewport = onNodeWithTag("projects-fixture")
            val wrapper = onNodeWithTag("local-project-row-wrapper-fixture", useUnmergedTree = true)
            val row = onNodeWithTag("local-project-row-fixture", useUnmergedTree = true)
            val nameGroup = onNodeWithTag("local-project-name-group-fixture", useUnmergedTree = true)
            for (sample in listOf("default", "hover")) {
                if (sample == "hover") row.performMouseInput { moveTo(center) }
                else viewport.performMouseInput { moveTo(topLeft) }
                waitForIdle()
                val rowNode = row.fetchSemanticsNode()
                val pointerOnRow = pointer?.let { rowNode.boundsInRoot.contains(it) } == true
                assertEquals(sample == "hover", pointerOnRow)
                assertFalse(rowNode.config.getOrNull(SemanticsProperties.Focused) ?: false)
                val png = Image.makeFromBitmap(wrapper.captureToImage().asSkiaBitmap()).use { image ->
                    requireNotNull(image.encodeToData()).use { it.bytes }
                }
                val file = "$component.$sample.png"
                images[file] = png
                samples[sample] = buildJsonObject {
                    put("root", wrapper.fetchSemanticsNode().boundsInRoot.geometry())
                    putJsonObject("parts") {
                        put("row", rowNode.boundsInRoot.geometry())
                        put("nameGroup", nameGroup.fetchSemanticsNode().boundsInRoot.geometry())
                    }
                    putJsonObject("interaction") {
                        put("hovered", pointerOnRow); put("focused", false); put("focusVisible", JsonNull)
                        put("driver", "Compose.performMouseInput")
                    }
                    put("image", file); put("imageSha256", png.sha256())
                }
            }
        }
        val manifest = buildJsonObject {
            put("schema", "replica-component/v1"); put("kind", "actual"); put("component", component)
            put("capturedAt", Instant.now().toString()); put("complete", true)
            put("contract", contract); put("meta", meta); put("referenceSha256", referenceBytes.sha256())
            put("states", JsonObject(samples))
            putJsonObject("source") {
                put("kind", "compose-jvm"); put("testClass", ProjectsRowReplicaDumpTest::class.qualifiedName)
                put("os", System.getProperty("os.name")); put("javaVersion", System.getProperty("java.version"))
                put("fixture", "One synthetic local project using the production Projects page")
            }
        }
        Files.createDirectory(output)
        for ((name, png) in images) Files.write(output.resolve(name), png)
        Files.writeString(output.resolve("component.json"), manifest.toString() + "\n")
    }

    private fun Rect.geometry() = buildJsonObject {
        putJsonObject("rect") {
            put("x0", left); put("y0", top); put("w", width); put("h", height)
        }
    }

    private fun ByteArray.sha256() = MessageDigest.getInstance("SHA-256").digest(this).toHexString()
}
