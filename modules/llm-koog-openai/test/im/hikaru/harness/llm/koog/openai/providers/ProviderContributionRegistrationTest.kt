package im.hikaru.harness.llm.koog.openai.providers

import im.hikaru.harness.credentials.CredentialsPlugin
import im.hikaru.harness.credentials.InMemoryCredentialProvider
import im.hikaru.harness.llm.*
import im.hikaru.harness.llm.koog.KoogLlmSettings
import im.hikaru.harness.llm.koog.KoogModelProfile
import im.hikaru.harness.llm.koog.KoogProviderSettings
import im.hikaru.harness.llm.koog.resolveRoutes
import im.hikaru.harness.llm.koog.openai.OpenAiKoogPlugin
import im.hikaru.harness.llm.koog.openai.catalog.OpenAiKoogCatalog
import im.hikaru.harness.llm.koog.openai.client.OpenAiPromptExecutorFactory
import im.hikaru.harness.runtime.Runtime
import im.hikaru.harness.settings.InMemorySettingsDocumentStore
import im.hikaru.harness.settings.SettingsPlugin
import kotlinx.coroutines.test.runTest
import kotlin.test.*

class ProviderContributionRegistrationTest {
    @Test
    fun installingPluginExposesContributionsAndDraftDiscoveryWithoutAnActiveModelRoute() = runTest {
        val runtime = Runtime()
        runtime.install(SettingsPlugin(InMemorySettingsDocumentStore()))
        runtime.install(CredentialsPlugin(InMemoryCredentialProvider()))
        runtime.install(LlmPlugin())
        runtime.install(OpenAiKoogPlugin())
        try {
            val llm = runtime.context.llm
            assertEquals(setOf("openai", "anthropic", "google", "deepseek", "alibaba", "moonshot", "zhipu", "xai", "mistral", "openrouter", "siliconflow", "groq", "together", "ollama"), llm.listProviderDescriptors().map { it.id }.toSet())
            val profiles = BuiltinProviderContributions.descriptors().associateBy { it.id }
            val expectedEndpoints = mapOf(
                "xai" to "https://api.x.ai/v1",
                "mistral" to "https://api.mistral.ai/v1",
                "openrouter" to "https://openrouter.ai/api/v1",
                "siliconflow" to "https://api.siliconflow.com/v1",
                "groq" to "https://api.groq.com/openai/v1",
                "together" to "https://api.together.xyz/v1",
                "ollama" to "http://localhost:11434/v1",
            )
            expectedEndpoints.forEach { (id, endpoint) ->
                val descriptor = assertNotNull(profiles[id])
                assertEquals(listOf(BuiltinProviderContributions.CHAT), descriptor.protocols)
                assertEquals(endpoint, descriptor.defaultEndpoints.values.single())
                assertTrue(descriptor.supportsDiscovery)
                assertEquals(id != "ollama", descriptor.connectionFields.single { it.id == "apiKey" }.required)
                val contribution = BuiltinProviderContributions.all().single { it.descriptor.id == id }
                assertNotNull(contribution.discovery)
                assertTrue(id in BuiltinProviderContributions.compatibleVendors)
            }
            val result = llm.discoverModels("zhipu", LlmProviderAccess(LlmProviderConnection(
                provider = "unsaved-glm-draft", vendor = "zhipu", api = BuiltinProviderContributions.CHAT,
                baseUrl = "https://open.bigmodel.cn/api/paas/v4", region = "china", serviceVariant = "standard",
            )))
            assertEquals("bundled:zhipu:2026-10-21", result.source)
            assertEquals(LlmCatalogCompleteness.UNKNOWN, result.completeness)
            assertTrue(result.models.isNotEmpty())
            assertTrue(llm.listProviders().isEmpty())
        } finally { runtime.context.dispose() }
    }

    @Test
    fun ollamaCreatesExecutableAdapterWithoutCredentialAndRemotePresetsRequireKeyAndChatOnly() = runTest {
        val runtime = Runtime()
        runtime.install(SettingsPlugin(InMemorySettingsDocumentStore()))
        runtime.install(CredentialsPlugin(InMemoryCredentialProvider()))
        runtime.install(LlmPlugin())
        runtime.install(OpenAiKoogPlugin())
        try {
            val llm = runtime.context.llm
            val ollamaAdapter = llm.createProviderAdapter(
                "ollama",
                LlmProviderAccess(
                    connection = LlmProviderConnection(
                        provider = "local-ollama",
                        vendor = "ollama",
                        api = BuiltinProviderContributions.CHAT,
                        baseUrl = "http://localhost:11434/v1",
                    ),
                    apiKey = null,
                    models = listOf(LlmResolvedModelInfo("local-ollama", "llama3.2", "Llama 3.2")),
                ),
            )
            try {
                assertEquals(listOf("llama3.2"), ollamaAdapter.adapter.listModels("local-ollama").map { it.id })
            } finally {
                ollamaAdapter.dispose()
            }

            val remoteChatOnly = mapOf(
                "xai" to "https://api.x.ai/v1",
                "mistral" to "https://api.mistral.ai/v1",
                "openrouter" to "https://openrouter.ai/api/v1",
                "siliconflow" to "https://api.siliconflow.com/v1",
                "groq" to "https://api.groq.com/openai/v1",
                "together" to "https://api.together.xyz/v1",
            )
            remoteChatOnly.forEach { (vendor, endpoint) ->
                val adapter = llm.createProviderAdapter(
                    vendor,
                    LlmProviderAccess(
                        connection = LlmProviderConnection(
                            provider = "$vendor-test",
                            vendor = vendor,
                            api = BuiltinProviderContributions.CHAT,
                            baseUrl = endpoint,
                            credentialRef = "TEST_KEY",
                        ),
                        apiKey = "synthetic-test-key",
                        models = listOf(LlmResolvedModelInfo("$vendor-test", "test-model", "Test Model")),
                    ),
                )
                try {
                    assertEquals(listOf("test-model"), adapter.adapter.listModels("$vendor-test").map { it.id })
                } finally {
                    adapter.dispose()
                }

                assertFailsWith<LlmException> {
                    llm.createProviderAdapter(
                        vendor,
                        LlmProviderAccess(
                            connection = LlmProviderConnection(
                                provider = "$vendor-responses",
                                vendor = vendor,
                                api = BuiltinProviderContributions.RESPONSES,
                                baseUrl = endpoint,
                                credentialRef = "TEST_KEY",
                            ),
                            apiKey = "synthetic-test-key",
                            models = listOf(LlmResolvedModelInfo("$vendor-responses", "test-model", "Test Model")),
                        ),
                    )
                }
            }

            // Executor directly rejects missing credential for remote presets, while allowing null for local Ollama.
            val remoteSettings = KoogProviderSettings(
                provider = "xai-missing-key",
                displayName = "xAI",
                vendor = "xai",
                api = BuiltinProviderContributions.CHAT,
                baseUrl = "https://api.x.ai/v1",
                credential = null,
                models = listOf(KoogModelProfile(id = "grok-3", name = "Grok 3")),
            )
            val remoteRoute = KoogLlmSettings(mapOf(remoteSettings.provider to remoteSettings))
                .resolveRoutes(OpenAiKoogCatalog.installedRoutes()).single()
            val error = assertFailsWith<LlmException> {
                OpenAiPromptExecutorFactory().create(listOf(remoteRoute), listOf(remoteSettings)) { null }
            }
            assertEquals(LlmErrorCode.INVALID_CREDENTIAL, error.code)
        } finally {
            runtime.context.dispose()
        }
    }
}
