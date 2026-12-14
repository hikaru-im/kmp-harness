package im.hikaru.harness.desktop

import androidx.compose.runtime.*
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.asSkiaBitmap
import androidx.compose.ui.test.*
import androidx.compose.ui.test.v2.runComposeUiTest
import androidx.compose.ui.test.v2.runSkikoComposeUiTest
import im.hikaru.harness.client.app.HarnessApp
import im.hikaru.harness.client.app.HarnessDestination
import im.hikaru.harness.client.page.SettingsModelsPage
import im.hikaru.harness.client.settings.*
import im.hikaru.harness.llm.koog.openai.providers.BuiltinProviderContributions
import im.hikaru.harness.ui.foundation.*
import java.io.File
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import org.jetbrains.skia.EncodedImageFormat
import org.jetbrains.skia.Image
import kotlin.test.*

/** Explicit test backend; production HarnessApp defaults to an unavailable backend. */
internal class ModelUiBackend : ModelSettingsBackend {
    var failWrite = false
    val keys = mutableMapOf<String, String>()
    var writes = 0
    var retries = 0
    var discoveries = 0
    var draftDiscoveries = 0
    var draftDiscoveryFailure: String? = null
    val savedCapabilities = mutableMapOf<Pair<String, String>, ModelCapabilityOverride?>()
    var draftDiscoveryResult = ModelDiscoveryResult(
        listOf(ProviderModel("remote-chat", "Discovered Chat")),
        "fixture-catalog",
        true,
    )
    var snapshot = ModelSettingsSnapshot(
        providers = listOf(
            ConfigurableProvider(
                id = "openai",
                displayName = "OpenAI",
                configuration = ProviderConfiguration(
                    id = "openai",
                    displayName = "OpenAI",
                    vendor = "openai",
                    api = "openai-responses",
                    baseUrl = "https://api.openai.com/v1",
                    credentialName = "MODEL_UI_TEST_KEY",
                    modelIds = listOf("gpt-5.2-codex", "gpt-5.2", "o3-mini"),
                ),
                active = true,
                credentialConfigured = true,
                credentialWritable = true,
                canRemove = true,
                enabled = true,
                models = listOf(
                    ProviderModel(
                        id = "gpt-5.2-codex",
                        name = "GPT-5.2 Codex",
                        contextWindow = 200_000,
                        maxTokens = 32_768,
                        reasoningEfforts = listOf("low", "medium", "high"),
                        capabilities = ModelCapabilityOverride(
                            contextWindow = 200_000,
                            maxOutputTokens = 32_768,
                            reasoningEfforts = listOf("low", "medium", "high"),
                            serviceTiers = listOf("standard", "fast"),
                            toolCall = true,
                            structuredOutput = true,
                            temperatureSupported = true,
                            inputModalities = listOf("text", "image"),
                            outputModalities = listOf("text"),
                            defaultTemperature = 0.2,
                            costInput = 2.5,
                            costOutput = 10.0,
                            costCacheWrite = 3.125,
                            costCacheRead = 0.25,
                        ),
                    ),
                    ProviderModel("gpt-5.2", "GPT-5.2"),
                    ProviderModel("o3-mini", "o3-mini"),
                ),
            ),
        ),
        protocols = listOf(
            ModelProtocol("openai-chat-completions", "Chat Completions"),
            ModelProtocol("openai-responses", "Responses"),
        ),
        available = true,
        writable = true,
        canAddProvider = true,
        unavailableReason = null,
        plugins = BuiltinProviderContributions.descriptors().map { d ->
            ProviderPlugin(
                id = d.id,
                name = d.displayName,
                protocols = d.protocols,
                endpoints = d.endpointProfiles.map { ep ->
                    ProviderEndpointProfile(ep.id, ep.label, ep.baseUrl, ep.api, ep.region, ep.serviceVariant, ep.requiresWorkspace)
                },
                connectionFields = d.connectionFields.filterNot { it.secret }.map { f ->
                    ProviderConnectionField(f.id, f.label, f.required)
                },
                supportsDiscovery = d.supportsDiscovery,
                inferenceSupported = d.id in BuiltinProviderContributions.compatibleVendors,
                discoveryStatus = d.discoveryStatus,
                apiKeyRequired = d.connectionFields.firstOrNull { it.id == "apiKey" }?.required ?: true,
                category = d.category,
                description = d.description,
            )
        },
    )

    override suspend fun setModelEnabled(providerId: String, modelId: String, enabled: Boolean, expectedRevision: Long) {
        check(expectedRevision == snapshot.revision)
        snapshot = snapshot.copy(
            revision = snapshot.revision + 1,
            providers = snapshot.providers.map {
                if (it.id != providerId) it
                else it.copy(
                    disabledModelIds = if (enabled) it.disabledModelIds - modelId else it.disabledModelIds + modelId,
                    selectedModelId = if (!enabled && it.selectedModelId == modelId) null else it.selectedModelId,
                )
            },
        )
    }

    override suspend fun setProviderEnabled(providerId: String, enabled: Boolean, expectedRevision: Long) {
        check(expectedRevision == snapshot.revision)
        snapshot = snapshot.copy(
            revision = snapshot.revision + 1,
            providers = snapshot.providers.map {
                if (it.id != providerId) it else it.copy(enabled = enabled, active = enabled)
            },
        )
    }

    override suspend fun saveModelCapabilities(
        providerId: String,
        modelId: String,
        override: ModelCapabilityOverride?,
        expectedRevision: Long,
    ) {
        check(expectedRevision == snapshot.revision)
        savedCapabilities[providerId to modelId] = override
        snapshot = snapshot.copy(
            revision = snapshot.revision + 1,
            providers = snapshot.providers.map { provider ->
                if (provider.id != providerId) provider
                else provider.copy(
                    models = provider.models.map { model ->
                        if (model.id != modelId) model
                        else model.copy(
                            contextWindow = override?.contextWindow,
                            maxTokens = override?.maxOutputTokens,
                            reasoningEfforts = override?.reasoningEfforts.orEmpty(),
                            capabilities = override,
                        )
                    },
                )
            },
        )
    }

    override suspend fun selectModel(providerId: String, modelId: String, expectedRevision: Long) {
        check(expectedRevision == snapshot.revision)
        snapshot = snapshot.copy(
            revision = snapshot.revision + 1,
            providers = snapshot.providers.map {
                it.copy(selectedModelId = modelId.takeIf { _ -> it.id == providerId })
            },
        )
    }

    override suspend fun read(): ModelSettingsSnapshot = snapshot

    override suspend fun save(configuration: ProviderConfiguration, expectedRevision: Long) {
        if (expectedRevision != snapshot.revision) throw ProviderRevisionConflict()
        if (failWrite) error("write failed")
        writes++
        val old = snapshot.providers.firstOrNull { it.id == configuration.id }
            ?: ConfigurableProvider(configuration.id, configuration.displayName, credentialWritable = true)
        val models = configuration.modelIds?.map { id ->
            old.models.firstOrNull { it.id == id } ?: ProviderModel(id, id)
        } ?: old.models
        snapshot = snapshot.copy(
            revision = snapshot.revision + 1,
            providers = snapshot.providers.filterNot { it.id == configuration.id } +
                old.copy(
                    displayName = configuration.displayName,
                    configuration = configuration,
                    canRemove = true,
                    active = true,
                    models = models,
                ),
        )
    }

    override suspend fun remove(providerId: String, expectedRevision: Long) {
        if (expectedRevision != snapshot.revision) throw ProviderRevisionConflict()
        if (failWrite) error("write failed")
        writes++
        snapshot = snapshot.copy(
            revision = snapshot.revision + 1,
            providers = snapshot.providers.filterNot { it.id == providerId },
        )
    }

    override suspend fun setCredential(name: String, value: String) {
        if (failWrite) error("invalid value $value")
        keys[name] = value
        snapshot = snapshot.copy(
            providers = snapshot.providers.map {
                if (it.configuration?.credentialName == name) it.copy(credentialConfigured = true) else it
            },
        )
    }

    override suspend fun retryApplication() {
        retries++
        snapshot = snapshot.copy(
            providers = snapshot.providers.map { it.copy(applicationError = null, active = true) },
        )
    }

    override suspend fun discoverModels(providerId: String, expectedRevision: Long) {
        discoveries++
        snapshot = snapshot.copy(
            providers = snapshot.providers.map {
                if (it.id == providerId) it.copy(models = listOf(ProviderModel("remote-model", "Remote Model"))) else it
            },
        )
    }

    override suspend fun discoverDraft(configuration: ProviderConfiguration, apiKey: String): ModelDiscoveryResult {
        draftDiscoveries++
        draftDiscoveryFailure?.let { error(it) }
        return draftDiscoveryResult
    }
}

@OptIn(ExperimentalTestApi::class)
class ModelSettingsInteractionTest {
    @Test
    fun mainListTogglesProviderAndModelSwitchesAndExpandCollapse() = runComposeUiTest {
        val backend = ModelUiBackend()
        val repository = loaded(backend)
        setContent { OwnedModels(repository) }

        onNodeWithTag("settings-models-title").assertIsDisplayed()
        onNodeWithTag("models-provider-openai").assertExists()
        // First provider expands by default, revealing its models.
        onNodeWithTag("models-row-openai-gpt-5.2-codex").assertExists()
        onNodeWithTag("models-enabled-openai-gpt-5.2-codex").assertIsOn().performClick()
        onNodeWithTag("models-enabled-openai-gpt-5.2-codex").assertIsOff()
        runOnIdle { assertTrue("gpt-5.2-codex" in backend.snapshot.providers.single().disabledModelIds) }

        // Toggle provider-level switch OFF then ON.
        onNodeWithTag("models-provider-enabled-openai").assertIsOn().performClick()
        onNodeWithTag("models-provider-enabled-openai").assertIsOff()
        runOnIdle { assertFalse(backend.snapshot.providers.single().enabled) }

        // Collapse and re-expand provider models.
        onNodeWithTag("models-expand-openai").performClick()
        onNodeWithTag("models-row-openai-gpt-5.2-codex").assertDoesNotExist()
        onNodeWithTag("models-expand-openai").performClick()
        onNodeWithTag("models-row-openai-gpt-5.2-codex").assertExists()
    }

    @Test
    fun headerSearchFiltersProvidersAndModels() = runComposeUiTest {
        val backend = ModelUiBackend()
        backend.snapshot = backend.snapshot.copy(
            providers = backend.snapshot.providers + ConfigurableProvider(
                id = "custom-ollama",
                displayName = "Ollama",
                configuration = ProviderConfiguration("custom-ollama", "Ollama", vendor = "ollama", api = "openai-chat-completions", baseUrl = "http://localhost:11434/v1"),
                models = listOf(ProviderModel("qwen3-coder", "qwen3-coder")),
            ),
        )
        val repository = loaded(backend)
        setContent { OwnedModels(repository) }

        onNodeWithTag("models-provider-search").performTextReplacement("qwen3-coder")
        onNodeWithTag("models-provider-custom-ollama").assertExists()
        onNodeWithTag("models-provider-openai").assertDoesNotExist()

        onNodeWithTag("models-provider-search").performTextReplacement("missing-xyz")
        onNodeWithTag("models-no-results").assertIsDisplayed()
    }

    @Test
    fun officialPresetDirectorySubPageFiltersAndQuickSetupSavesWithoutLeakingKey() = runComposeUiTest {
        val backend = ModelUiBackend()
        backend.snapshot = backend.snapshot.copy(providers = emptyList())
        val repository = loaded(backend)
        setContent { OwnedModels(repository) }

        onNodeWithTag("models-empty").assertIsDisplayed()
        onNodeWithTag("models-new-provider").performClick()
        onNodeWithTag("models-add-route-preset", useUnmergedTree = true).performClick()

        // In-place sub-page with category filter pills (`全部` / `官方` / `聚合平台`)
        onNodeWithTag("preset-directory-page").assertExists()
        onNodeWithTag("preset-category-aggregator").performClick()
        onNodeWithTag("preset-add-openrouter").assertExists()
        onNodeWithTag("preset-add-openai").assertDoesNotExist()

        onNodeWithTag("preset-category-all").performClick()
        onNodeWithTag("preset-directory-search").performTextReplacement("DeepSeek")
        onNodeWithTag("preset-add-deepseek").performClick()

        // Modal 3: Quick Preset Setup
        onNodeWithTag("preset-setup-modal").assertExists()
        onNodeWithTag("provider-editor-api-key").performTextReplacement("synthetic-deepseek-key")
        onNodeWithTag("provider-editor-discover").performClick()
        onNodeWithText("remote-chat").assertExists()
        onNodeWithTag("provider-editor-save").performClick()

        runOnIdle {
            val saved = requireNotNull(repository.state.value.confirmedProviderConfiguration)
            assertEquals("deepseek", saved.vendor)
            assertEquals("synthetic-deepseek-key", backend.keys[saved.credentialName])
            assertFalse(repository.state.value.toString().contains("synthetic-deepseek-key"))
            assertEquals(1, backend.writes)
        }
        onNodeWithTag("preset-setup-modal").assertDoesNotExist()
        onNodeWithTag("preset-directory-back").performClick()
        onNodeWithTag("preset-directory-page").assertDoesNotExist()
        onNodeWithText("DeepSeek").assertExists()
    }

    @Test
    fun ollamaPresetCanDiscoverAndSaveWithoutApiKey() = runComposeUiTest {
        val backend = ModelUiBackend()
        backend.snapshot = backend.snapshot.copy(providers = emptyList())
        val repository = loaded(backend)
        setContent { OwnedModels(repository) }

        onNodeWithTag("models-new-provider").performClick()
        onNodeWithTag("models-add-route-preset", useUnmergedTree = true).performClick()
        onNodeWithTag("preset-directory-search").performTextReplacement("Ollama")
        onNodeWithTag("preset-add-ollama").performClick()

        onNodeWithTag("preset-setup-modal").assertExists()
        // Discover enabled without typing API key
        onNodeWithTag("provider-editor-discover").assertIsEnabled().performClick()
        onNodeWithText("remote-chat").assertExists()
        onNodeWithTag("provider-editor-save").performClick()

        runOnIdle {
            val saved = requireNotNull(repository.state.value.confirmedProviderConfiguration)
            assertEquals("ollama", saved.vendor)
            assertNull(saved.credentialName)
            assertTrue(backend.keys.isEmpty())
            assertEquals(1, backend.writes)
        }
    }

    @Test
    fun customProviderModalTestsConnectionAddsManualModelAndSaves() = runComposeUiTest {
        val backend = ModelUiBackend()
        backend.snapshot = backend.snapshot.copy(providers = emptyList())
        val repository = loaded(backend)
        setContent { OwnedModels(repository) }

        onNodeWithTag("models-new-provider").performClick()
        onNodeWithTag("models-add-route-custom", useUnmergedTree = true).performClick()
        onNodeWithTag("provider-config-modal").assertExists()

        onNodeWithTag("provider-editor-name").performTextReplacement("Self Hosted Gateway")
        onNodeWithTag("provider-editor-base-url").performTextReplacement("https://gateway.example.test/v1")
        onNodeWithTag("provider-editor-api-key").performTextReplacement("synthetic-custom-key")
        onNodeWithTag("provider-editor-test-conn").performClick()
        onNodeWithTag("provider-conn-status").assertTextContains("200 OK", substring = true)

        onNodeWithTag("provider-editor-manual-model").performTextReplacement("qwen3-coder")
        onNodeWithTag("provider-editor-add-model").performClick()
        onNodeWithText("qwen3-coder").assertExists()

        onNodeWithTag("provider-editor-save").performClick()
        runOnIdle {
            val saved = requireNotNull(repository.state.value.confirmedProviderConfiguration)
            assertTrue(saved.id.startsWith("custom-"))
            assertEquals("Self Hosted Gateway", saved.displayName)
            assertEquals("https://gateway.example.test/v1", saved.baseUrl)
            assertEquals(listOf("qwen3-coder"), saved.modelIds)
            assertEquals("synthetic-custom-key", backend.keys[saved.credentialName])
        }
    }

    @Test
    fun modelCapabilityModalPersistsModelsDevOverridesAndResets() = runComposeUiTest {
        val backend = ModelUiBackend()
        val repository = loaded(backend)
        setContent { OwnedModels(repository) }

        onNodeWithTag("models-cap-openai-gpt-5.2-codex").performClick()
        onNodeWithTag("capability-modal").assertExists()
        onNodeWithTag("cap-context-window").performScrollTo().performTextReplacement("128000")
        onNodeWithTag("cap-max-output").performScrollTo().performTextReplacement("16384")
        onNodeWithTag("cap-effort-xhigh").performScrollTo().performClick()
        onNodeWithTag("cap-interleaved").performScrollTo().performClick()
        onNodeWithTag("cap-cost-input").performScrollTo().performTextReplacement("1.5")
        onNodeWithTag("cap-save").performClick()

        runOnIdle {
            val saved = requireNotNull(backend.savedCapabilities["openai" to "gpt-5.2-codex"])
            assertEquals(128_000L, saved.contextWindow)
            assertEquals(16_384L, saved.maxOutputTokens)
            assertTrue("xhigh" in saved.reasoningEfforts.orEmpty())
            assertEquals(true, saved.interleaved)
            assertEquals(1.5, saved.costInput)
        }
        onNodeWithTag("capability-modal").assertDoesNotExist()

        // Reopen and reset default
        onNodeWithTag("models-cap-openai-gpt-5.2-codex").performClick()
        onNodeWithTag("cap-reset").performClick()
        runOnIdle {
            assertTrue(("openai" to "gpt-5.2-codex") in backend.savedCapabilities)
            assertNull(backend.savedCapabilities["openai" to "gpt-5.2-codex"])
        }
    }

    @Test
    fun editProviderSupportsRemovalAndHandlesWriteFailureWithoutClosing() = runComposeUiTest {
        val backend = ModelUiBackend()
        val repository = loaded(backend)
        setContent { OwnedModels(repository) }

        onNodeWithTag("models-edit-openai").performClick()
        onNodeWithTag("provider-config-modal").assertExists()

        runOnIdle { backend.failWrite = true }
        onNodeWithTag("provider-editor-save").performClick()
        onNodeWithTag("provider-editor-error").assertExists()
        onNodeWithTag("provider-config-modal").assertExists()

        runOnIdle { backend.failWrite = false }
        onNodeWithTag("models-remove-openai").performClick()
        onNodeWithTag("provider-remove-confirm").performClick()
        runOnIdle { assertTrue(backend.snapshot.providers.isEmpty()) }
        onNodeWithTag("provider-config-modal").assertDoesNotExist()
    }

    @Test
    fun failedApplicationShowsRetryDistinctFromRefresh() = runComposeUiTest {
        val backend = ModelUiBackend()
        backend.snapshot = backend.snapshot.copy(
            providers = backend.snapshot.providers.map {
                it.copy(applicationError = "配置应用失败，请重试应用。")
            },
        )
        val repository = loaded(backend)
        setContent { OwnedModels(repository) }

        onNodeWithTag("models-retry-application").assertExists().performClick()
        runOnIdle { assertEquals(1, backend.retries) }
    }

    @Test
    fun unavailableHostShowsUnavailableStateAndDisablesAdd() = runComposeUiTest {
        val repository = ModelSettingsRepository()
        runBlocking { repository.load() }
        setContent { OwnedModels(repository) }

        onNodeWithTag("models-unavailable").assertIsDisplayed().assertTextEquals("无法加载模型配置")
        onNodeWithTag("models-new-provider").assertIsNotEnabled()
        onNodeWithTag("models-provider-openai").assertDoesNotExist()
    }

    @Test
    fun providerConfigurationSurvivesLeavingSettingsAndReturning() = runComposeUiTest {
        val backend = ModelUiBackend()
        backend.snapshot = backend.snapshot.copy(
            providers = listOf(
                ConfigurableProvider(
                    id = "custom-gateway",
                    displayName = "Gateway",
                    configuration = ProviderConfiguration(
                        id = "custom-gateway",
                        displayName = "Gateway",
                        vendor = "openai",
                        api = "openai-chat-completions",
                        baseUrl = "https://gateway.example.test/v1",
                        credentialName = "MODEL_UI_TEST_KEY",
                    ),
                    active = true,
                    credentialConfigured = true,
                    credentialWritable = true,
                    canRemove = true,
                ),
            ),
        )
        val repository = loaded(backend)
        setContent {
            HarnessApp(
                null,
                initialDestination = HarnessDestination.Settings,
                modelSettingsRepository = repository,
                themeMode = HarnessThemeMode.Light,
            )
        }
        onNodeWithTag("settings-row-models").performClick()
        onNodeWithTag("models-edit-custom-gateway").performClick()
        onNodeWithTag("provider-editor-name").performTextReplacement("Renamed Gateway")
        onNodeWithTag("provider-editor-save").performClick()
        onNodeWithTag("provider-config-modal").assertDoesNotExist()

        onNodeWithTag("rail-home").performClick()
        onNodeWithTag("rail-account").performClick()
        onNodeWithTag("account-menu-settings").performClick()
        onNodeWithTag("settings-row-models").performClick()
        onNodeWithText("Renamed Gateway").assertExists()
    }

    @Test
    fun captureStitchModelManagerViewsInLightAndDark() {
        val modes = listOf("light" to HarnessThemeMode.Light, "dark" to HarnessThemeMode.Dark)
        for ((slug, mode) in modes) {
            val backend = ModelUiBackend().apply {
                snapshot = snapshot.copy(
                    providers = listOf(
                        snapshot.providers.single(),
                        ConfigurableProvider(
                            id = "anthropic",
                            displayName = "Anthropic",
                            configuration = ProviderConfiguration("anthropic", "Anthropic", vendor = "anthropic", api = "anthropic-messages", baseUrl = "https://api.anthropic.com", credentialName = "ANTHROPIC_KEY"),
                            active = true, credentialConfigured = true, credentialWritable = true, canRemove = true, enabled = true,
                            models = listOf(ProviderModel("claude-4.5-sonnet", "claude-4.5-sonnet"), ProviderModel("claude-4-opus", "claude-4-opus")),
                        ),
                        ConfigurableProvider(
                            id = "deepseek",
                            displayName = "DeepSeek",
                            configuration = ProviderConfiguration("deepseek", "DeepSeek", vendor = "deepseek", api = "openai-chat-completions", baseUrl = "https://api.deepseek.com", credentialName = "DEEPSEEK_KEY"),
                            active = true, credentialConfigured = true, credentialWritable = true, canRemove = true, enabled = true,
                            models = listOf(ProviderModel("deepseek-reasoner", "deepseek-reasoner"), ProviderModel("deepseek-chat", "deepseek-chat")),
                        ),
                        ConfigurableProvider(
                            id = "custom-ollama",
                            displayName = "Ollama",
                            configuration = ProviderConfiguration("custom-ollama", "Ollama", vendor = "ollama", api = "openai-chat-completions", baseUrl = "http://localhost:11434/v1", credentialName = null, modelIds = listOf("qwen3-coder", "deepseek-r1:14b")),
                            active = false, credentialConfigured = false, credentialWritable = true, canRemove = true, enabled = false,
                            models = listOf(ProviderModel("qwen3-coder", "qwen3-coder"), ProviderModel("deepseek-r1:14b", "deepseek-r1:14b")),
                        ),
                    ),
                )
            }
            val repository = loaded(backend)
            runSkikoComposeUiTest(Size(1100f, 860f)) {
                setContent { OwnedModels(repository, mode) }
                captureDialog(onRoot().captureToImage(), "stitch-main-$slug.png")

                // Hover collapsed provider row (verifies outward -12dp bleed, hidden adjacent dividers, revealed chevron)
                onNodeWithTag("models-provider-header-anthropic").performMouseInput { moveTo(center) }
                waitForIdle()
                captureDialog(onRoot().captureToImage(), "stitch-main-hover-provider-$slug.png")

                // Hover expanded child model row (verifies 40dp alignment, outward bleed, revealed actions)
                onNodeWithTag("models-row-openai-gpt-5.2-codex").performMouseInput { moveTo(center) }
                waitForIdle()
                captureDialog(onRoot().captureToImage(), "stitch-main-hover-model-$slug.png")

                // Open Modal 2: Model Capabilities
                onNodeWithTag("models-cap-openai-gpt-5.2-codex").performClick()
                captureDialog(onAllNodes(isRoot()).onLast().captureToImage(), "stitch-capability-modal-$slug.png")
                onNodeWithTag("cap-cancel").performClick()

                // Open Modal 1: Custom Provider Edit
                onNodeWithTag("models-edit-custom-ollama").performClick()
                captureDialog(onAllNodes(isRoot()).onLast().captureToImage(), "stitch-provider-modal-$slug.png")
                onNodeWithTag("provider-editor-cancel").performClick()

                // Navigate to Page 2: Official Preset Directory (capture icon-less Add menu first)
                onNodeWithTag("models-new-provider").performClick()
                waitForIdle()
                captureDialog(onAllNodes(isRoot()).onLast().captureToImage(), "stitch-add-menu-$slug.png")
                onNodeWithTag("models-add-route-preset", useUnmergedTree = true).performClick()
                captureDialog(onRoot().captureToImage(), "stitch-preset-directory-$slug.png")

                // Hover preset card (verifies flush alignment + -10dp outward bleed)
                onNodeWithTag("preset-card-google").performMouseInput { moveTo(center) }
                waitForIdle()
                captureDialog(onRoot().captureToImage(), "stitch-preset-directory-hover-$slug.png")

                // Open Modal 3: Quick Preset Setup
                onNodeWithTag("preset-add-google").performClick()
                captureDialog(onAllNodes(isRoot()).onLast().captureToImage(), "stitch-preset-modal-$slug.png")
                onNodeWithTag("provider-editor-cancel").performClick()
            }
        }
    }

    private fun loaded(backend: ModelSettingsBackend): ModelSettingsRepository =
        ModelSettingsRepository(backend).also { runBlocking { it.load() } }

    @Composable
    private fun OwnedModels(repository: ModelSettingsRepository, mode: HarnessThemeMode = HarnessThemeMode.Light) {
        val state by repository.state.collectAsState()
        val scope = rememberCoroutineScope()
        HarnessTheme(mode) {
            SettingsModelsPage(
                state = state,
                onRefresh = { scope.launch { repository.load() } },
                onSave = { config, revision -> scope.launch { repository.save(config, revision) } },
                onRemove = { id, revision -> scope.launch { repository.remove(id, revision) } },
                onSetCredential = { name, value -> scope.launch { repository.setCredential(name, value) } },
                onRetryApplication = { scope.launch { repository.retryApplication() } },
                onDiscoverModels = { id, revision -> scope.launch { repository.discoverModels(id, revision) } },
                onDiscoverDraft = { config, key -> repository.discoverDraft(config, key) },
                onConnect = { config, key, revision -> scope.launch { repository.saveWithCredential(config, key, revision) } },
                onModelEnabled = { provider, model, enabled, revision ->
                    scope.launch { repository.setModelEnabled(provider, model, enabled, revision) }
                },
                onModelSelected = { provider, model, revision ->
                    scope.launch { repository.selectModel(provider, model, revision) }
                },
                onProviderEnabled = { provider, enabled, revision ->
                    scope.launch { repository.setProviderEnabled(provider, enabled, revision) }
                },
                onModelCapabilitiesSave = { provider, model, override, revision ->
                    scope.launch { repository.saveModelCapabilities(provider, model, override, revision) }
                },
            )
        }
    }

    private fun captureDialog(image: androidx.compose.ui.graphics.ImageBitmap, name: String) {
        val dir = File("build/test-captures/models").apply { mkdirs() }
        val bytes = Image.makeFromBitmap(image.asSkiaBitmap()).encodeToData(EncodedImageFormat.PNG)!!.bytes
        File(dir, name).writeBytes(bytes)
    }
}
