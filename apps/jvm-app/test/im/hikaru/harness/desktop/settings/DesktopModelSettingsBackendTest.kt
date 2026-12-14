package im.hikaru.harness.desktop.settings

import im.hikaru.harness.client.settings.*
import im.hikaru.harness.credentials.*
import im.hikaru.harness.llm.LlmPlugin
import im.hikaru.harness.llm.llm
import im.hikaru.harness.llm.koog.openai.OpenAiKoogPlugin
import im.hikaru.harness.llm.koog.openai.catalog.OpenAiKoogCatalog
import im.hikaru.harness.runtime.Runtime
import im.hikaru.harness.settings.*
import im.hikaru.harness.settings.file.*
import java.nio.file.Files
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.*
import kotlin.test.*

class DesktopModelSettingsBackendTest {
    @Test
    fun modelPreferencesSurviveRestartAndDoNotRestrictRuntimeRoutes() = runBlocking {
        val store = InMemorySettingsDocumentStore()
        val original = host(store)
        try {
            val backend = DesktopModelSettingsBackend(original.context)
            backend.save(ProviderConfiguration("custom", credentialName = "MODEL_TEST_KEY",
                modelIds = listOf("a", "b")), backend.read().revision)
            backend.selectModel("custom", "b", backend.read().revision)
            backend.setModelEnabled("custom", "a", false, backend.read().revision)
        } finally { original.context.dispose() }
        val restarted = host(store)
        try {
            val provider = DesktopModelSettingsBackend(restarted.context).read().providers.single { it.id == "custom" }
            assertEquals(setOf("a"), provider.disabledModelIds)
            assertEquals("b", provider.selectedModelId)
            assertEquals(setOf("a", "b"), restarted.context.llm.listModels("custom").map { it.id }.toSet())
        } finally { restarted.context.dispose() }
    }

    @Test
    fun discoveryPersistsRemoteCatalogAndDoesNotOverwriteOnFailureOrConcurrentEdit() = runBlocking {
        val server = com.sun.net.httpserver.HttpServer.create(java.net.InetSocketAddress("127.0.0.1", 0), 0)
        val runtime = host(InMemorySettingsDocumentStore())
        val backend = DesktopModelSettingsBackend(runtime.context)
        val code = java.util.concurrent.atomic.AtomicInteger(200)
        val editDuringFetch = java.util.concurrent.atomic.AtomicBoolean(false)
        server.createContext("/") { exchange ->
            if (editDuringFetch.getAndSet(false)) runBlocking {
                val latest = backend.read()
                backend.save(latest.providers.single { it.id == "custom" }.configuration!!.copy(displayName = "Concurrent edit"), latest.revision)
            }
            val bytes = """{"data":[{"id":"remote-model","name":"Remote Model","context_window":32000}]}""".toByteArray()
            exchange.sendResponseHeaders(code.get(), bytes.size.toLong())
            exchange.responseBody.use { it.write(bytes) }
        }
        server.start()
        try {
            val original = ProviderConfiguration("custom", baseUrl = "http://127.0.0.1:${server.address.port}",
                credentialName = "MODEL_TEST_KEY", modelIds = listOf("old-model"))
            backend.save(original, backend.read().revision)
            backend.discoverModels("custom", backend.read().revision)
            val imported = backend.read().providers.single { it.id == "custom" }
            assertEquals(listOf("old-model"), imported.configuration!!.modelIds)
            assertEquals(setOf("old-model", "remote-model"), imported.models.map { it.id }.toSet())
            assertEquals("Remote Model", runtime.context.llm.resolveModelInfo("custom", "remote-model").name)
            assertNotNull(imported.catalogSource)
            // Both discovered and manual entries are callable; editing manual entries does not limit discovery.
            backend.save(imported.configuration!!.copy(modelIds = listOf("remote-model")), backend.read().revision)
            val selected = backend.read().providers.single { it.id == "custom" }
            assertEquals("Remote Model", selected.models.single().name)
            assertEquals(32000, selected.models.single().contextWindow)
            code.set(401)
            assertFailsWith<IllegalStateException> { backend.discoverModels("custom", backend.read().revision) }
            assertEquals(selected.configuration, backend.read().providers.single { it.id == "custom" }.configuration)
            code.set(200)
            editDuringFetch.set(true)
            assertFailsWith<ProviderRevisionConflict> { backend.discoverModels("custom", backend.read().revision) }
            assertEquals("Concurrent edit", backend.read().providers.single { it.id == "custom" }.displayName)
        } finally { server.stop(0); runtime.context.dispose() }
    }

    @Test
    fun configuredProviderMissingReferenceIsNotReportedAsConfiguredAndCanBeRepairedAfterRestart() = runBlocking {
        val store = InMemorySettingsDocumentStore()
        store.write(buildJsonObject {
            putJsonObject("llm-koog") {
                putJsonObject("providers") {
                    putJsonObject("openai") { put("api", "openai-chat-completions"); put("vendor", "openai") }
                }
            }
        })
        val secrets = InMemoryCredentialProvider(mapOf(CredentialRef("OPENAI_API_KEY") to "synthetic-default-value"))
        val runtime = host(store, secrets)
        try {
            val backend = DesktopModelSettingsBackend(runtime.context)
            val before = backend.read()
            val broken = before.providers.single()
            assertFalse(broken.active)
            assertFalse(broken.credentialConfigured)
            assertFalse(broken.credentialWritable)
            assertTrue(broken.applicationError!!.contains("未绑定凭据"))
            assertFailsWith<IllegalArgumentException> {
                backend.save(broken.configuration!!, before.revision)
            }
            backend.save(broken.configuration!!.copy(credentialName = "MODEL_TEST_KEY", modelIds = listOf("custom-model")), before.revision)
            assertTrue(backend.read().providers.single().applicationError!!.contains("凭据不存在"))
            backend.setCredential("MODEL_TEST_KEY", "synthetic-repaired-value")
            backend.retryApplication()
            val repaired = backend.read().providers.single()
            assertTrue(repaired.active)
            assertTrue(repaired.credentialConfigured)
            assertNull(repaired.applicationError)
            assertEquals(listOf("custom-model"), repaired.models.map { it.id })
            assertFalse(backend.read().toString().contains("synthetic-repaired-value"))
        } finally { runtime.context.dispose() }
    }

    @Test
    fun failedUpdateRetainsOldRouteAndReportsFailureUntilCredentialRepair() = runBlocking {
        val runtime = host(InMemorySettingsDocumentStore())
        try {
            val backend = DesktopModelSettingsBackend(runtime.context)
            val original = ProviderConfiguration("custom", credentialName = "MODEL_TEST_KEY", modelIds = listOf("old-model"))
            backend.save(original, backend.read().revision)
            backend.save(original.copy(credentialName = "MISSING_KEY", modelIds = listOf("new-model")), backend.read().revision)
            val failed = backend.read().providers.single { it.id == "custom" }
            assertTrue(failed.active)
            assertNotNull(failed.applicationError)
            assertEquals(listOf("old-model"), failed.models.map { it.id })
            backend.setCredential("MISSING_KEY", "synthetic-new-value")
            val recovered = backend.read().providers.single { it.id == "custom" }
            assertTrue(recovered.active)
            assertNull(recovered.applicationError)
            assertEquals(listOf("new-model"), recovered.models.map { it.id })
        } finally { runtime.context.dispose() }
    }

    private fun credentials() = InMemoryCredentialProvider(mapOf(CredentialRef("MODEL_TEST_KEY") to "synthetic-test-value"))
    private suspend fun host(store: SettingsDocumentStore, credentials: CredentialProvider = credentials()): Runtime {
        val runtime = Runtime()
        try {
            runtime.install(SettingsPlugin(store))
            runtime.install(CredentialsPlugin(credentials))
            runtime.install(LlmPlugin())
            runtime.install(OpenAiKoogPlugin())
            return runtime
        } catch (error: Throwable) { runtime.context.dispose(); throw error }
    }

    @Test
    fun realFileAndHostCatalogRoundTripWithoutPuttingCredentialValuesInSettings() = runBlocking {
        val path = Files.createTempDirectory("harness-model-settings-").resolve("settings.json")
        val store = FileSettingsDocumentStore(SettingsFileConfig(path, watch = false))
        store.write(buildJsonObject { putJsonObject("unrelated") { put("keep", "yes") } })
        val runtime = host(store)
        val configured = ProviderConfiguration("custom", "Custom endpoint", baseUrl = "https://example.test/v1", credentialName = "MODEL_TEST_KEY")
        try {
            val backend = DesktopModelSettingsBackend(runtime.context)
            val before = backend.read()
            assertTrue(before.providers.isEmpty())
            backend.save(configured.copy(vendor = "openai", api = "openai-chat-completions"), before.revision)
            val after = backend.read()
            val provider = after.providers.single { it.id == "custom" }
            assertEquals(configured.copy(vendor = "openai", api = "openai-chat-completions"), provider.configuration)
            // A newly saved connection without discovery/manual entries remains pending.
            assertFalse(provider.active)
            assertTrue(provider.models.isEmpty())
            val text = Files.readString(path)
            assertFalse(text.contains("synthetic-test-value"))
            backend.save(configured.copy(id = "custom-two", displayName = "Custom endpoint 2", vendor = "openai", api = "openai-responses"), after.revision)
            assertEquals(setOf("custom", "custom-two"), backend.read().providers.map { it.id }.toSet())
            assertFalse(backend.read().providers.any { it.id == "openai" })
        } finally { runtime.context.dispose() }
        val reopened = host(FileSettingsDocumentStore(SettingsFileConfig(path, watch = false)))
        try {
            val backend = DesktopModelSettingsBackend(reopened.context)
            val loaded = backend.read()
            assertEquals(configured.copy(vendor = "openai", api = "openai-chat-completions"), loaded.providers.single { it.id == "custom" }.configuration)
            assertEquals(setOf("custom", "custom-two"), loaded.providers.map { it.id }.toSet())
            backend.remove("custom", loaded.revision)
            assertEquals(listOf("custom-two"), backend.read().providers.map { it.id })
        } finally { reopened.context.dispose() }
    }

    @Test
    fun editingKeepsOtherProvidersAndUnexposedModelCapabilities() = runBlocking {
        val runtime = host(InMemorySettingsDocumentStore())
        try {
            val modelId = OpenAiKoogCatalog.installedRoutes().first().models.first().model.id
            val section = buildJsonObject {
                putJsonObject("providers") {
                    putJsonObject("openai") {
                        put("api", "openai-chat-completions")
                        put("vendor", "openai")
                        putJsonObject("credential") { put("name", "MODEL_TEST_KEY") }
                        put("models", buildJsonArray { add(buildJsonObject { put("id", modelId); put("name", "User model name"); put("maxTokens", 64); put("input", buildJsonArray { add("text") }) }) })
                        put("defaultInput", buildJsonArray { add("text") })
                    }
                    putJsonObject("other") { put("api", "openai-responses"); put("vendor", "openai"); putJsonObject("credential") { put("name", "MODEL_TEST_KEY") } }
                }
            }
            val scope = runtime.context.require(SettingsKey).scope(settingsNamespace("llm-koog"))
            scope.replace(section)
            val backend = DesktopModelSettingsBackend(runtime.context)
            val loaded = backend.read()
            val original = loaded.providers.single { it.id == "openai" }.configuration!!
            backend.save(original.copy(displayName = "Edited name", baseUrl = "https://other.example.test/v1"), loaded.revision)
            val stored = scope.describe().user!!["providers"]!!.jsonObject
            assertEquals(section["providers"]!!.jsonObject["other"], stored["other"])
            val before = section["providers"]!!.jsonObject["openai"]!!.jsonObject
            val after = stored["openai"]!!.jsonObject
            listOf("models", "defaultInput").forEach { key -> assertEquals(before[key], after[key]) }
            val actualModel = backend.read().providers.single { it.id == "openai" }.models.single()
            assertEquals("User model name", actualModel.name)
            assertEquals(64, actualModel.maxTokens)
        } finally { runtime.context.dispose() }
    }

    @Test
    fun editingInstalledCatalogPreservesOverridesAndRejectsConflictingCustomModels() = runBlocking {
        val runtime = host(InMemorySettingsDocumentStore())
        try {
            val modelId = OpenAiKoogCatalog.installedRoutes().first().models.first().model.id
            val section = buildJsonObject {
                putJsonObject("providers") {
                    putJsonObject("openai") {
                        put("api", "openai-chat-completions")
                        put("vendor", "openai")
                        putJsonObject("credential") { put("name", "MODEL_TEST_KEY") }
                        putJsonObject("modelOverrides") {
                            putJsonObject(modelId) {
                                put("description", "Keep this capability description")
                                put("maxTokens", 32)
                            }
                        }
                    }
                }
            }
            val scope = runtime.context.require(SettingsKey).scope(settingsNamespace("llm-koog"))
            scope.replace(section)
            val backend = DesktopModelSettingsBackend(runtime.context)
            val loaded = backend.read()
            val original = loaded.providers.single { it.id == "openai" }.configuration!!
            assertNull(original.modelIds)
            backend.save(original.copy(displayName = "Edited name"), loaded.revision)
            val stored = scope.describe().user!!
            assertEquals(section["providers"]!!.jsonObject["openai"]!!.jsonObject["modelOverrides"],
                stored["providers"]!!.jsonObject["openai"]!!.jsonObject["modelOverrides"])
            val edited = backend.read()
            val actualModel = edited.providers.single { it.id == "openai" }.models.single { it.id == modelId }
            assertEquals("Keep this capability description", actualModel.description)
            assertEquals(32, actualModel.maxTokens)
            assertFailsWith<IllegalArgumentException> {
                backend.save(original.copy(modelIds = listOf(modelId)), edited.revision)
            }
            assertEquals(stored, scope.describe().user)
        } finally { runtime.context.dispose() }
    }

    @Test
    fun staleRevisionCannotReplaceExternalEdits() = runBlocking {
        val runtime = host(InMemorySettingsDocumentStore())
        try {
            val backend = DesktopModelSettingsBackend(runtime.context)
            val first = backend.read()
            val newer = ProviderConfiguration("openai", "External edit", vendor = "openai", api = "openai-chat-completions", credentialName = "MODEL_TEST_KEY")
            backend.save(newer, first.revision)
            assertFailsWith<ProviderRevisionConflict> { backend.save(newer.copy(displayName = "Stale UI"), first.revision) }
            assertEquals("External edit", backend.read().providers.single { it.id == "openai" }.displayName)
        } finally { runtime.context.dispose() }
    }

    @Test
    fun settingAndUpdatingAnUnreferencedCredentialUsesTheActualCredentialService() = runBlocking {
        val credentialProvider = credentials()
        val runtime = host(InMemorySettingsDocumentStore(), credentialProvider)
        try {
            val backend = DesktopModelSettingsBackend(runtime.context)
            backend.setCredential("NEW_MODEL_KEY", "synthetic-new-value")
            assertTrue(credentialProvider.describe(CredentialRef("NEW_MODEL_KEY")).configured)
            assertEquals("synthetic-new-value", credentialProvider.resolve(CredentialRef("NEW_MODEL_KEY"))?.value)
            assertFalse(backend.read().toString().contains("synthetic-new-value"))
            assertFalse(runtime.context.require(SettingsKey).scope(settingsNamespace("llm-koog")).get().toString().contains("synthetic-new-value"))
        } finally { runtime.context.dispose() }
    }

    @Test
    fun readOnlyCredentialSourcesAndInvalidProtocolsDoNotWrite() = runBlocking {
        var writes = 0
        val readOnly = object : CredentialProvider by credentials() {
            override suspend fun describe(reference: CredentialRef) = CredentialInfo(false, writable = false)
            override suspend fun set(reference: CredentialRef, value: String) { writes++ }
        }
        val runtime = host(InMemorySettingsDocumentStore(), readOnly)
        try {
            val backend = DesktopModelSettingsBackend(runtime.context)
            assertTrue(backend.read().providers.isEmpty())
            assertFailsWith<IllegalStateException> { backend.setCredential("MODEL_TEST_KEY", "synthetic-test-value") }
            assertEquals(0, writes)
            assertFailsWith<IllegalArgumentException> { backend.save(ProviderConfiguration("custom", api = "missing-protocol"), backend.read().revision) }
            assertTrue(backend.read().providers.isEmpty())
        } finally { runtime.context.dispose() }
    }

    @Test
    fun ollamaSavesDiscoversAndActivatesWithoutCredential() = runBlocking {
        val server = com.sun.net.httpserver.HttpServer.create(java.net.InetSocketAddress("127.0.0.1", 0), 0)
        val runtime = host(InMemorySettingsDocumentStore())
        server.createContext("/") { exchange ->
            assertNull(exchange.requestHeaders.getFirst("Authorization"))
            val body = """{"object":"list","data":[{"id":"qwen2.5-coder","name":"Qwen 2.5 Coder"}]}""".toByteArray()
            exchange.responseHeaders.add("Content-Type", "application/json")
            exchange.sendResponseHeaders(200, body.size.toLong())
            exchange.responseBody.use { it.write(body) }
        }
        server.start()
        try {
            val backend = DesktopModelSettingsBackend(runtime.context)
            val before = backend.read()
            val config = ProviderConfiguration(
                id = "ollama-local",
                displayName = "Ollama (Local)",
                api = "openai-chat-completions",
                baseUrl = "http://127.0.0.1:${server.address.port}/v1",
                credentialName = null,
                vendor = "ollama",
            )
            val discovered = backend.discoverDraft(config, "")
            assertEquals(listOf("qwen2.5-coder"), discovered.models.map { it.id })
            backend.save(config, before.revision)
            val after = backend.read()
            val provider = after.providers.single { it.id == "ollama-local" }
            assertTrue(provider.active)
            assertNull(provider.applicationError)
            assertEquals(listOf("qwen2.5-coder"), provider.models.map { it.id })
        } finally {
            server.stop(0)
            runtime.context.dispose()
        }
    }

    @Test
    fun providerEnableToggleAndModelCapabilityOverridesPersistCleanly() = runBlocking {
        val store = InMemorySettingsDocumentStore()
        val runtime = host(store)
        try {
            val backend = DesktopModelSettingsBackend(runtime.context)
            backend.save(
                ProviderConfiguration(
                    id = "custom-cap",
                    displayName = "Cap Test",
                    api = "openai-chat-completions",
                    baseUrl = "https://api.openai.com/v1",
                    credentialName = "MODEL_TEST_KEY",
                    vendor = "openai",
                    modelIds = listOf("gpt-5.2-codex"),
                ),
                backend.read().revision,
            )
            // Save models.dev capabilities override
            backend.saveModelCapabilities(
                "custom-cap",
                "gpt-5.2-codex",
                ModelCapabilityOverride(
                    contextWindow = 200_000L,
                    maxOutputTokens = 32_768L,
                    reasoningEfforts = listOf("low", "medium", "high"),
                    serviceTiers = listOf("standard", "fast"),
                    toolCall = true,
                    structuredOutput = true,
                    temperatureSupported = true,
                    interleaved = false,
                    inputModalities = listOf("text", "image"),
                    outputModalities = listOf("text"),
                    defaultTemperature = 0.2,
                    costInput = 2.5,
                    costOutput = 10.0,
                ),
                backend.read().revision,
            )
            val afterCap = backend.read().providers.single { it.id == "custom-cap" }
            val modelCap = requireNotNull(afterCap.models.single { it.id == "gpt-5.2-codex" }.capabilities)
            assertEquals(200_000L, modelCap.contextWindow)
            assertEquals(32_768L, modelCap.maxOutputTokens)
            assertEquals(listOf("low", "medium", "high"), modelCap.reasoningEfforts)
            assertEquals(listOf("standard", "fast"), modelCap.serviceTiers)
            assertEquals(2.5, modelCap.costInput)

            // Disable provider without deleting config
            backend.setProviderEnabled("custom-cap", false, backend.read().revision)
            val disabled = backend.read().providers.single { it.id == "custom-cap" }
            assertFalse(disabled.enabled)
            assertFalse(disabled.active)
            assertNull(disabled.applicationError)

            // Re-enable provider and reset capability overrides
            backend.setProviderEnabled("custom-cap", true, backend.read().revision)
            assertTrue(backend.read().providers.single { it.id == "custom-cap" }.active)
            backend.saveModelCapabilities("custom-cap", "gpt-5.2-codex", null, backend.read().revision)
            val resetCap = backend.read().providers.single { it.id == "custom-cap" }.models.single().capabilities
            assertNull(resetCap?.costInput)
        } finally {
            runtime.context.dispose()
        }
    }
}
