package im.hikaru.harness.client.plugins

import kotlin.jvm.JvmInline

/**
 * Identifier for a plugin marketplace source (aligned with Codex `marketplace.json` / `plugin/list`).
 */
@JvmInline
public value class PluginMarketplaceId(public val value: String) {
    init { require(value.isNotBlank()) }
}

/**
 * Where a plugin marketplace catalog originates from (`marketplace/add` supports local folders,
 * GitHub/Git URLs, and future remote catalog endpoints).
 */
public sealed interface PluginMarketplaceSource {
    public data class Local(val path: String) : PluginMarketplaceSource
    public data class Git(
        val url: String,
        val ref: String? = null,
        val sparsePath: String? = null,
    ) : PluginMarketplaceSource
    public data class Remote(val endpoint: String) : PluginMarketplaceSource
}

/**
 * UI & metadata surface declared under `.codex-plugin/plugin.json -> "interface"`.
 * All fields are optional so legacy or minimal manifests stay fully compatible.
 */
public data class PluginInterface(
    val displayName: String? = null,
    val shortDescription: String? = null,
    val longDescription: String? = null,
    val developerName: String? = null,
    val category: String? = null,
    val capabilities: List<String> = emptyList(),
    val defaultPrompts: List<String> = emptyList(),
    val brandColorHex: String? = null,
    val brandColorDarkHex: String? = null,
    val logoPath: String? = null,
    val composerIconPath: String? = null,
    val websiteUrl: String? = null,
    val privacyPolicyUrl: String? = null,
    val termsOfServiceUrl: String? = null,
    val screenshotPaths: List<String> = emptyList(),
)

/**
 * Policy declared in `marketplace.json -> plugins[].policy.installation`.
 */
public enum class PluginInstallPolicy { NotAvailable, Available, InstalledByDefault }

/**
 * Policy declared in `marketplace.json -> plugins[].policy.authentication`.
 */
public enum class PluginAuthPolicy { OnInstall, OnUse }

/**
 * Computed installation / readiness status of a catalog entry.
 */
public enum class PluginAvailability { Available, Installed, RequiresAuth, Unavailable }

/**
 * Origin of an individual plugin entry (local directory or a marketplace-backed entry).
 */
public sealed interface PluginSource {
    public data class Local(val path: String) : PluginSource
    public data class Marketplace(
        val marketplaceId: PluginMarketplaceId,
        val sourcePath: String,
    ) : PluginSource
}

/**
 * Single plugin entry returned by a marketplace catalog (`plugin/list`).
 */
public data class CatalogPlugin(
    val id: PluginId,
    val name: String,
    val marketplaceId: PluginMarketplaceId,
    val source: PluginSource,
    val installed: Boolean = false,
    val enabled: PluginEnabledState = PluginEnabledState.Unknown,
    val availability: PluginAvailability = PluginAvailability.Available,
    val installPolicy: PluginInstallPolicy = PluginInstallPolicy.Available,
    val authPolicy: PluginAuthPolicy = PluginAuthPolicy.OnUse,
    val ui: PluginInterface? = null,
) {
    public val displayTitle: String
        get() = ui?.displayName?.takeIf { it.isNotBlank() } ?: name

    public val summaryDescription: String?
        get() = ui?.shortDescription?.takeIf { it.isNotBlank() }

    public val categoryLabel: String?
        get() = ui?.category?.takeIf { it.isNotBlank() }
}

/**
 * One marketplace feed containing zero or more [CatalogPlugin] items.
 */
public data class PluginMarketplace(
    val id: PluginMarketplaceId,
    val name: String,
    val displayName: String? = null,
    val source: PluginMarketplaceSource,
    val plugins: List<CatalogPlugin> = emptyList(),
) {
    public val title: String
        get() = displayName?.takeIf { it.isNotBlank() } ?: name
}

/**
 * Partial load error reported for a specific marketplace without blocking other marketplaces.
 */
public data class PluginMarketplaceLoadError(
    val marketplaceId: PluginMarketplaceId? = null,
    val marketplacePath: String,
    val message: String,
)

/**
 * Aggregated snapshot returned by [PluginMarketplaceRepository.listCatalog].
 */
public data class PluginCatalogSnapshot(
    val marketplaces: List<PluginMarketplace> = emptyList(),
    val loadErrors: List<PluginMarketplaceLoadError> = emptyList(),
    val remoteSyncError: String? = null,
    val featuredPluginIds: List<PluginId> = emptyList(),
)

/**
 * Request payload aligned with Codex `marketplace/add`.
 */
public data class AddPluginMarketplaceRequest(
    val source: String,
    val ref: String? = null,
    val sparsePath: String? = null,
)

/**
 * Request payload aligned with Codex `plugin/install`.
 */
public data class InstallPluginRequest(
    val marketplacePath: String,
    val pluginName: String,
    val forceRemoteSync: Boolean = false,
)

/**
 * Repository contract for future Marketplace / Catalog APIs (Codex `plugin/list`,
 * `marketplace/add`, `plugin/install`, `plugin/uninstall`).
 */
public interface PluginMarketplaceRepository {
    public val canReadCatalog: Boolean get() = false
    public val canManageMarketplaces: Boolean get() = false

    public suspend fun listCatalog(
        scope: PluginScope,
        forceRemoteSync: Boolean = false,
    ): PluginResult<PluginCatalogSnapshot> =
        PluginResult.Unavailable(PluginUnavailableReason.PluginServiceNotExposed)

    public suspend fun addMarketplace(
        scope: PluginScope,
        request: AddPluginMarketplaceRequest,
    ): PluginResult<PluginMarketplace> =
        PluginResult.Unavailable(PluginUnavailableReason.PluginServiceNotExposed)

    public suspend fun installPlugin(
        scope: PluginScope,
        request: InstallPluginRequest,
    ): PluginResult<PluginMutationReceipt> =
        PluginResult.Unavailable(PluginUnavailableReason.PluginServiceNotExposed)

    public suspend fun uninstallPlugin(
        scope: PluginScope,
        pluginId: PluginId,
    ): PluginResult<PluginMutationReceipt> =
        PluginResult.Unavailable(PluginUnavailableReason.PluginServiceNotExposed)
}

public data object UnavailablePluginMarketplaceRepository : PluginMarketplaceRepository
