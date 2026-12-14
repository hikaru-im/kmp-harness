package im.hikaru.harness.client.page

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import im.hikaru.harness.client.settings.*
import im.hikaru.harness.ui.foundation.*

private val ModelRowActionButtonSize = 32.dp
private val ModelRowActionIconSize = 16.dp
private val ModelRowActionSpacing = 8.dp

private enum class PresetFilterCategory(val id: String, val label: String) {
    All("all", "全部"),
    Official("official", "官方"),
    Aggregator("aggregator", "聚合平台"),
}

private sealed interface ActiveModelModal {
    data class AddPreset(val plugin: ProviderPlugin) : ActiveModelModal
    data object AddCustom : ActiveModelModal
    data class EditProvider(val providerId: String, val isPreset: Boolean) : ActiveModelModal
    data class EditModelCapabilities(val providerId: String, val modelId: String) : ActiveModelModal
}

/**
 * Codex App-aligned Model Manager implementing the Stitch layout (`_1/code.html` & `_2/code.html`)
 * using Harness's measured Codex visual system:
 * - Natural `Canvas` surface with `HarnessTokens.Colors` across light & dark themes
 * - Full-pill `32dp` search input matching `ProjectToolbarSearchField`
 * - Measured `32×19dp` `HarnessSwitch`, `16dp` rounded `SurfaceElevated` popovers, `10dp` Codex buttons/chips
 * - Unified `SettingsContentMaxWidth` (`728dp`) across both main list and official preset directory sub-page
 */
@Composable
public fun SettingsModelsPage(
    state: ModelSettingsState,
    onRefresh: () -> Unit,
    onSave: (ProviderConfiguration, Long) -> Unit,
    onRemove: (String, Long) -> Unit,
    onSetCredential: (String, String) -> Unit,
    onRetryApplication: () -> Unit = {},
    onDiscoverModels: ((String, Long) -> Unit)? = null,
    onDiscoverDraft: (suspend (ProviderConfiguration, String) -> ModelDiscoveryResult)? = null,
    onConnect: ((ProviderConfiguration, String, Long) -> Unit)? = null,
    onModelEnabled: (String, String, Boolean, Long) -> Unit = { _, _, _, _ -> },
    onModelSelected: (String, String, Long) -> Unit = { _, _, _ -> },
    onProviderEnabled: (String, Boolean, Long) -> Unit = { _, _, _ -> },
    onModelCapabilitiesSave: (String, String, ModelCapabilityOverride?, Long) -> Unit = { _, _, _, _ -> },
) {
    val colors = HarnessTokens.Colors
    val snapshot = state.snapshot

    var showPresetDirectory by remember { mutableStateOf(false) }
    var searchQuery by remember { mutableStateOf("") }
    var presetQuery by remember { mutableStateOf("") }
    var presetCategory by remember { mutableStateOf(PresetFilterCategory.All) }
    var addMenuExpanded by remember { mutableStateOf(false) }
    var activeModal by remember { mutableStateOf<ActiveModelModal?>(null) }

    var expandedMap by remember { mutableStateOf<Map<String, Boolean>>(emptyMap()) }
    var initializedFirstExpand by remember { mutableStateOf(false) }
    LaunchedEffect(snapshot.providers) {
        if (!initializedFirstExpand && snapshot.providers.isNotEmpty()) {
            expandedMap = mapOf(snapshot.providers.first().id to true)
            initializedFirstExpand = true
        }
    }

    var modelTestStatus by remember { mutableStateOf<Map<String, Pair<Boolean, String>>>(emptyMap()) }

    fun isOfficialProvider(provider: ConfigurableProvider): Boolean {
        if (provider.id.startsWith("custom-")) return false
        val vendor = provider.configuration?.vendor ?: return false
        if (vendor == "ollama") return false
        val plugin = snapshot.plugins.firstOrNull { it.id == vendor } ?: return true
        return plugin.category == "official" || plugin.category == "aggregator"
    }

    Box(Modifier.fillMaxSize().background(colors.Canvas)) {
        if (showPresetDirectory) {
            PresetDirectorySubPage(
                plugins = snapshot.plugins,
                loading = state.loading,
                canAdd = state.loaded && snapshot.available && state.canEdit && snapshot.canAddProvider,
                query = presetQuery,
                onQueryChange = { presetQuery = it },
                category = presetCategory,
                onCategoryChange = { presetCategory = it },
                onRefresh = onRefresh,
                onBack = { showPresetDirectory = false },
                onSelectPreset = { plugin -> activeModal = ActiveModelModal.AddPreset(plugin) },
            )
        } else {
            SettingsFormFrame(
                title = "模型",
                testTag = "settings-models-title",
                subtitle = "管理供应商、模型与能力设置",
                headerAction = {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        CodexPillSearchField(
                            value = searchQuery,
                            onValueChange = { searchQuery = it },
                            placeholder = "搜索供应商或模型...",
                            testTag = "models-provider-search",
                        )
                        Box {
                            val canAdd = state.loaded && snapshot.available && state.canEdit && snapshot.canAddProvider
                            CodexHeaderAddButton(
                                enabled = canAdd,
                                expanded = addMenuExpanded,
                                testTag = "models-new-provider",
                                onClick = { addMenuExpanded = true },
                            )
                            CodexModelDropdownMenu(
                                expanded = addMenuExpanded,
                                onDismissRequest = { addMenuExpanded = false },
                                minWidth = 156.dp,
                            ) {
                                CodexModelDropdownItem(
                                    text = "添加官方预设",
                                    testTag = "models-add-route-preset",
                                    onClick = {
                                        addMenuExpanded = false
                                        presetQuery = ""
                                        presetCategory = PresetFilterCategory.All
                                        showPresetDirectory = true
                                    },
                                )
                                CodexModelDropdownItem(
                                    text = "添加自定义供应商",
                                    testTag = "models-add-route-custom",
                                    onClick = {
                                        addMenuExpanded = false
                                        activeModal = ActiveModelModal.AddCustom
                                    },
                                )
                            }
                        }
                    }
                },
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(24.dp)) {
                    if (state.loading) {
                        HarnessText(
                            "正在读取模型配置…",
                            color = colors.TextMuted,
                            style = MaterialTheme.typography.bodyMedium.copy(fontSize = 13.sp, lineHeight = 18.sp),
                        )
                    }
                    (state.loadError ?: state.saveError)?.let { err ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .background(colors.Danger.copy(alpha = 0.08f))
                                .border(1.dp, colors.Danger.copy(alpha = 0.25f), RoundedCornerShape(10.dp))
                                .padding(horizontal = 12.dp, vertical = 10.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            HarnessText(
                                err,
                                color = colors.Danger,
                                style = MaterialTheme.typography.bodyMedium.copy(fontSize = 13.sp, lineHeight = 18.sp),
                                modifier = Modifier.weight(1f).semantics { testTag = "models-error" },
                            )
                            if (state.refreshRequired) {
                                Spacer(Modifier.width(8.dp))
                                CodexModalButton("刷新", CodexModalButtonVariant.Outline, onRefresh, testTag = "models-refresh")
                            }
                        }
                    }

                    when {
                        state.loaded && !snapshot.available -> {
                            HarnessText(
                                "无法加载模型配置",
                                color = colors.TextMuted,
                                style = MaterialTheme.typography.bodyMedium.copy(fontSize = 13.sp, lineHeight = 18.sp),
                                modifier = Modifier.semantics { testTag = "models-unavailable" },
                            )
                        }
                        state.loaded && !state.loading -> {
                            val q = searchQuery.trim()
                            val matchingProviders = snapshot.providers.filter { provider ->
                                q.isEmpty() ||
                                    provider.displayName.contains(q, ignoreCase = true) ||
                                    provider.id.contains(q, ignoreCase = true) ||
                                    (provider.configuration?.vendor?.contains(q, ignoreCase = true) == true) ||
                                    provider.models.any { it.id.contains(q, ignoreCase = true) || it.name.contains(q, ignoreCase = true) }
                            }

                            when {
                                snapshot.providers.isEmpty() -> {
                                    Column(Modifier.fillMaxWidth()) {
                                        HorizontalDivider(thickness = 1.dp, color = colors.BorderSubtle)
                                        Column(
                                            modifier = Modifier.fillMaxWidth().padding(vertical = 36.dp),
                                            horizontalAlignment = Alignment.CenterHorizontally,
                                            verticalArrangement = Arrangement.spacedBy(12.dp),
                                        ) {
                                            HarnessText(
                                                "尚未配置供应商",
                                                color = colors.TextMuted,
                                                style = MaterialTheme.typography.bodyMedium.copy(fontSize = 14.sp, lineHeight = 20.sp),
                                                modifier = Modifier.semantics { testTag = "models-empty" },
                                            )
                                            if (snapshot.canAddProvider && state.canEdit) {
                                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                                    CodexModalButton(
                                                        text = "添加官方预设",
                                                        variant = CodexModalButtonVariant.Primary,
                                                        onClick = { showPresetDirectory = true },
                                                        testTag = "models-empty-add-preset",
                                                    )
                                                    CodexModalButton(
                                                        text = "添加自定义供应商",
                                                        variant = CodexModalButtonVariant.Outline,
                                                        onClick = { activeModal = ActiveModelModal.AddCustom },
                                                        testTag = "models-empty-add-custom",
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }
                                matchingProviders.isEmpty() -> {
                                    Column(Modifier.fillMaxWidth()) {
                                        HorizontalDivider(thickness = 1.dp, color = colors.BorderSubtle)
                                        Box(Modifier.fillMaxWidth().padding(vertical = 28.dp), contentAlignment = Alignment.Center) {
                                            HarnessText(
                                                "没有匹配的供应商或模型",
                                                color = colors.TextMuted,
                                                style = MaterialTheme.typography.bodyMedium.copy(fontSize = 13.sp, lineHeight = 18.sp),
                                                modifier = Modifier.semantics { testTag = "models-no-results" },
                                            )
                                        }
                                    }
                                }
                                else -> {
                                    val officialProviders = matchingProviders.filter { isOfficialProvider(it) }
                                    val customProviders = matchingProviders.filterNot { isOfficialProvider(it) }

                                    if (officialProviders.isNotEmpty()) {
                                        ProviderSection(
                                            title = "官方预设",
                                            providers = officialProviders,
                                            searchQuery = q,
                                            expandedMap = expandedMap,
                                            state = state,
                                            modelTestStatus = modelTestStatus,
                                            onToggleExpand = { id -> expandedMap = expandedMap + (id to !(expandedMap[id] ?: false)) },
                                            onOpenSettings = { p -> activeModal = ActiveModelModal.EditProvider(p.id, isPreset = true) },
                                            onToggleProvider = { p, next -> onProviderEnabled(p.id, next, snapshot.revision) },
                                            onOpenModelCapabilities = { p, m -> activeModal = ActiveModelModal.EditModelCapabilities(p.id, m.id) },
                                            onToggleModel = { p, m, next -> onModelEnabled(p.id, m.id, next, snapshot.revision) },
                                            onRetryApplication = onRetryApplication,
                                            onTestModel = { p, m ->
                                                val key = "${p.id}:${m.id}"
                                                if (onDiscoverModels != null) {
                                                    modelTestStatus = modelTestStatus + (key to (true to "测试中…"))
                                                    val started = System.nanoTime()
                                                    onDiscoverModels(p.id, snapshot.revision)
                                                    val ms = ((System.nanoTime() - started) / 1_000_000L).coerceAtLeast(1L)
                                                    modelTestStatus = modelTestStatus + (key to (true to "已刷新 · ${ms}ms"))
                                                }
                                            },
                                        )
                                    }

                                    if (customProviders.isNotEmpty()) {
                                        ProviderSection(
                                            title = "自定义供应商",
                                            providers = customProviders,
                                            searchQuery = q,
                                            expandedMap = expandedMap,
                                            state = state,
                                            modelTestStatus = modelTestStatus,
                                            onToggleExpand = { id -> expandedMap = expandedMap + (id to !(expandedMap[id] ?: false)) },
                                            onOpenSettings = { p -> activeModal = ActiveModelModal.EditProvider(p.id, isPreset = false) },
                                            onToggleProvider = { p, next -> onProviderEnabled(p.id, next, snapshot.revision) },
                                            onOpenModelCapabilities = { p, m -> activeModal = ActiveModelModal.EditModelCapabilities(p.id, m.id) },
                                            onToggleModel = { p, m, next -> onModelEnabled(p.id, m.id, next, snapshot.revision) },
                                            onRetryApplication = onRetryApplication,
                                            onTestModel = { p, m ->
                                                val key = "${p.id}:${m.id}"
                                                if (onDiscoverModels != null) {
                                                    modelTestStatus = modelTestStatus + (key to (true to "测试中…"))
                                                    val started = System.nanoTime()
                                                    onDiscoverModels(p.id, snapshot.revision)
                                                    val ms = ((System.nanoTime() - started) / 1_000_000L).coerceAtLeast(1L)
                                                    modelTestStatus = modelTestStatus + (key to (true to "已刷新 · ${ms}ms"))
                                                }
                                            },
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    // Active Modals
    when (val modal = activeModal) {
        is ActiveModelModal.AddPreset -> {
            QuickPresetSetupModal(
                plugin = modal.plugin,
                state = state,
                onDiscoverDraft = onDiscoverDraft,
                onConnect = onConnect,
                onSave = onSave,
                onDismiss = { activeModal = null },
            )
        }
        ActiveModelModal.AddCustom -> {
            ProviderConfigModal(
                provider = null,
                isPresetProvider = false,
                state = state,
                onRefresh = onRefresh,
                onSave = onSave,
                onRemove = onRemove,
                onConnect = onConnect,
                onDiscoverDraft = onDiscoverDraft,
                onDiscoverModels = onDiscoverModels,
                onDismiss = { activeModal = null },
            )
        }
        is ActiveModelModal.EditProvider -> {
            val currentProvider = snapshot.providers.firstOrNull { it.id == modal.providerId }
            if (currentProvider != null) {
                ProviderConfigModal(
                    provider = currentProvider,
                    isPresetProvider = modal.isPreset,
                    state = state,
                    onRefresh = onRefresh,
                    onSave = onSave,
                    onRemove = onRemove,
                    onConnect = onConnect,
                    onDiscoverDraft = onDiscoverDraft,
                    onDiscoverModels = onDiscoverModels,
                    onDismiss = { activeModal = null },
                )
            } else {
                LaunchedEffect(modal) { activeModal = null }
            }
        }
        is ActiveModelModal.EditModelCapabilities -> {
            val currentProvider = snapshot.providers.firstOrNull { it.id == modal.providerId }
            val currentModel = currentProvider?.models?.firstOrNull { it.id == modal.modelId }
            if (currentProvider != null && currentModel != null) {
                ModelCapabilityModal(
                    provider = currentProvider,
                    model = currentModel,
                    enabled = state.canEdit,
                    onSave = { override ->
                        onModelCapabilitiesSave(currentProvider.id, currentModel.id, override, snapshot.revision)
                    },
                    onDismiss = { activeModal = null },
                )
            } else {
                LaunchedEffect(modal) { activeModal = null }
            }
        }
        null -> Unit
    }
}

/** Codex `添加 ▾` pill button (`32dp` matching adjacent pill search, soft `colors.Text` / `colors.SurfaceCanvas`). */
@Composable
private fun CodexHeaderAddButton(
    enabled: Boolean,
    expanded: Boolean,
    testTag: String,
    onClick: () -> Unit,
) {
    val colors = HarnessTokens.Colors
    val interactions = remember { MutableInteractionSource() }
    val hovered by interactions.collectIsHoveredAsState()
    val focused by interactions.collectIsFocusedAsState()
    val shape = RoundedCornerShape(50)
    val background = when {
        !enabled -> colors.SurfaceSecondary
        hovered || expanded -> colors.TextSecondary
        else -> colors.Text
    }
    val foreground = if (enabled) colors.SurfaceCanvas else colors.TextDisabled
    Row(
        modifier = Modifier
            .height(32.dp)
            .harnessPointer(enabled)
            .clip(shape)
            .background(background)
            .border(1.dp, if (focused) colors.BorderFocused else Color.Transparent, shape)
            .hoverable(interactions, enabled = enabled)
            .clickable(
                interactionSource = interactions,
                indication = null,
                enabled = enabled,
                role = Role.Button,
                onClick = onClick,
            )
            .semantics(mergeDescendants = true) {
                this.testTag = testTag
                this.role = Role.Button
                contentDescription = "添加"
                if (!enabled) disabled()
            }
            .padding(start = 14.dp, end = 10.dp),
        horizontalArrangement = Arrangement.spacedBy(4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        HarnessText(
            text = "添加",
            color = foreground,
            style = MaterialTheme.typography.bodySmall.copy(
                fontSize = 13.sp,
                lineHeight = 18.sp,
                fontWeight = FontWeight.Medium,
            ),
            maxLines = 1,
        )
        HarnessIcon(HarnessIconName.ChevronDown, tint = foreground, size = 14.dp)
    }
}

@Composable
private fun ProviderSection(
    title: String,
    providers: List<ConfigurableProvider>,
    searchQuery: String,
    expandedMap: Map<String, Boolean>,
    state: ModelSettingsState,
    modelTestStatus: Map<String, Pair<Boolean, String>>,
    onToggleExpand: (String) -> Unit,
    onOpenSettings: (ConfigurableProvider) -> Unit,
    onToggleProvider: (ConfigurableProvider, Boolean) -> Unit,
    onOpenModelCapabilities: (ConfigurableProvider, ProviderModel) -> Unit,
    onToggleModel: (ConfigurableProvider, ProviderModel, Boolean) -> Unit,
    onRetryApplication: () -> Unit,
    onTestModel: (ConfigurableProvider, ProviderModel) -> Unit,
) {
    val colors = HarnessTokens.Colors
    Column(Modifier.fillMaxWidth()) {
        // Codex section heading (`14sp` Medium `colors.Text`, muted count on right, hairline divider below)
        Row(
            Modifier.fillMaxWidth().padding(bottom = 10.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            HarnessText(
                title,
                color = colors.Text,
                style = MaterialTheme.typography.titleSmall.copy(
                    fontSize = 14.sp,
                    lineHeight = 20.sp,
                    fontWeight = FontWeight.Medium,
                ),
            )
            HarnessText(
                "${providers.size} 个供应商",
                color = colors.TextMuted,
                style = MaterialTheme.typography.bodySmall.copy(fontSize = 13.sp, lineHeight = 18.sp),
            )
        }

        var activeRowIndex by remember { mutableStateOf<Int?>(null) }
        LaunchedEffect(providers.size) {
            if (activeRowIndex != null && activeRowIndex!! !in providers.indices) activeRowIndex = null
        }

        HorizontalDivider(
            thickness = 1.dp,
            color = if (activeRowIndex == 0) Color.Transparent else colors.BorderSubtle,
        )
        providers.forEachIndexed { index, provider ->
            key(provider.id) {
                val expanded = (expandedMap[provider.id] ?: false) || searchQuery.isNotEmpty()
                ProviderAccordionItem(
                    provider = provider,
                    searchQuery = searchQuery,
                    expanded = expanded,
                    canEdit = state.canEdit,
                    modelTestStatus = modelTestStatus,
                    onHighlightChange = { highlighted ->
                        if (highlighted) activeRowIndex = index
                        else if (activeRowIndex == index) activeRowIndex = null
                    },
                    onToggleExpand = { onToggleExpand(provider.id) },
                    onOpenSettings = { onOpenSettings(provider) },
                    onToggleProvider = { next -> onToggleProvider(provider, next) },
                    onOpenModelCapabilities = { m -> onOpenModelCapabilities(provider, m) },
                    onToggleModel = { m, next -> onToggleModel(provider, m, next) },
                    onRetryApplication = onRetryApplication,
                    onTestModel = { m -> onTestModel(provider, m) },
                )
                if (index < providers.lastIndex) {
                    val hideDivider = (!expanded && activeRowIndex == index) || activeRowIndex == index + 1
                    HorizontalDivider(
                        thickness = 1.dp,
                        color = if (hideDivider) Color.Transparent else colors.BorderSubtle,
                    )
                }
            }
        }
    }
}

/** Hover/focus/expanded chevron toggle matching `ProjectExpandToggle` in `LocalProjectsPage.kt`. */
@Composable
private fun ProviderExpandToggle(
    expanded: Boolean,
    visible: Boolean,
    testTag: String,
    onClick: () -> Unit,
) {
    val interactions = remember { MutableInteractionSource() }
    val hovered by interactions.collectIsHoveredAsState()
    val focused by interactions.collectIsFocusedAsState()
    val colors = HarnessTokens.Colors
    val shape = RoundedCornerShape(4.dp)
    Box(
        modifier = Modifier
            .size(16.dp)
            .alpha(if (visible || focused) 1f else 0f)
            .border(1.dp, if (focused) colors.BorderFocused else Color.Transparent, shape)
            .hoverable(interactions)
            .clickable(
                interactionSource = interactions,
                indication = null,
                role = Role.Button,
                onClick = onClick,
            )
            .semantics {
                contentDescription = "展开/折叠供应商"
                this.testTag = testTag
            },
        contentAlignment = Alignment.Center,
    ) {
        HarnessIcon(
            HarnessIconName.ChevronDown,
            size = 14.dp,
            tint = if (hovered || focused) colors.Text else colors.TextSecondary,
            modifier = Modifier.rotate(if (expanded) 0f else -90f),
        )
    }
}

@Composable
private fun ProviderAccordionItem(
    provider: ConfigurableProvider,
    searchQuery: String,
    expanded: Boolean,
    canEdit: Boolean,
    modelTestStatus: Map<String, Pair<Boolean, String>>,
    onHighlightChange: (Boolean) -> Unit = {},
    onToggleExpand: () -> Unit,
    onOpenSettings: () -> Unit,
    onToggleProvider: (Boolean) -> Unit,
    onOpenModelCapabilities: (ProviderModel) -> Unit,
    onToggleModel: (ProviderModel, Boolean) -> Unit,
    onRetryApplication: () -> Unit,
    onTestModel: (ProviderModel) -> Unit,
) {
    val colors = HarnessTokens.Colors
    val accent = codexAccentBlue()
    val headerInteraction = remember { MutableInteractionSource() }
    val headerHovered by headerInteraction.collectIsHoveredAsState()
    var focused by remember { mutableStateOf(false) }
    LaunchedEffect(headerHovered) { onHighlightChange(headerHovered) }
    DisposableEffect(Unit) { onDispose { onHighlightChange(false) } }
    val chevronVisible = headerHovered || focused || expanded

    Column(
        Modifier
            .fillMaxWidth()
            .semantics { testTag = "models-provider-${provider.id}" },
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 54.dp)
                .onFocusChanged { focused = it.hasFocus }
                .focusGroup()
                .clip(RoundedCornerShape(10.dp))
                .background(if (headerHovered) colors.HoverBackground else Color.Transparent)
                .hoverable(headerInteraction)
                .harnessPointer(true)
                .clickable(
                    interactionSource = headerInteraction,
                    indication = null,
                    role = Role.Button,
                    onClick = onToggleExpand,
                )
                .semantics {
                    testTag = "models-provider-header-${provider.id}"
                    stateDescription = if (expanded) "已展开" else "已折叠"
                }
                .padding(horizontal = 8.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.spacedBy(16.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Row(
                Modifier.weight(1f),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Box(Modifier.size(28.dp), contentAlignment = Alignment.Center) {
                    ProviderBrandIcon(
                        vendorId = provider.configuration?.vendor,
                        tint = colors.Text,
                        size = 18.dp,
                    )
                }
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        HarnessText(
                            provider.displayName,
                            color = if (provider.enabled) colors.Text else colors.TextMuted,
                            style = MaterialTheme.typography.bodyMedium.copy(
                                fontSize = 14.sp,
                                lineHeight = 20.sp,
                                fontWeight = FontWeight.Medium,
                            ),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false),
                        )
                        ProviderExpandToggle(
                            expanded = expanded,
                            visible = chevronVisible,
                            testTag = "models-expand-${provider.id}",
                            onClick = onToggleExpand,
                        )
                    }
                    if (provider.applying) {
                        HarnessText(
                            "正在应用配置…",
                            color = colors.TextMuted,
                            style = MaterialTheme.typography.bodySmall.copy(fontSize = 12.sp, lineHeight = 16.sp),
                        )
                    } else if (provider.applicationError != null) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            HarnessText(
                                provider.applicationError,
                                color = colors.Danger,
                                style = MaterialTheme.typography.bodySmall.copy(fontSize = 12.sp, lineHeight = 16.sp),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f, fill = false),
                            )
                            HarnessText(
                                "重试应用",
                                color = accent,
                                style = MaterialTheme.typography.labelMedium.copy(
                                    fontSize = 12.sp,
                                    lineHeight = 16.sp,
                                    fontWeight = FontWeight.Medium,
                                ),
                                modifier = Modifier
                                    .clickable(enabled = canEdit, onClick = onRetryApplication)
                                    .semantics { testTag = "models-retry-application" },
                            )
                        }
                    }
                }
            }

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(ModelRowActionSpacing),
            ) {
                CodexModelIconButton(
                    onClick = onOpenSettings,
                    contentDescription = "配置 ${provider.displayName}",
                    enabled = canEdit,
                    size = ModelRowActionButtonSize,
                    shape = RoundedCornerShape(8.dp),
                    testTag = "models-edit-${provider.id}",
                ) { tint -> HarnessIcon(HarnessIconName.Settings, tint = tint, size = ModelRowActionIconSize) }

                HarnessSwitch(
                    checked = provider.enabled,
                    onCheckedChange = onToggleProvider,
                    contentDescription = "启用 ${provider.displayName} 供应商",
                    enabled = canEdit,
                    testTag = "models-provider-enabled-${provider.id}",
                )
            }
        }

        if (expanded) {
            val filteredModels = provider.models.filter { m ->
                searchQuery.isEmpty() ||
                    provider.displayName.contains(searchQuery, ignoreCase = true) ||
                    m.id.contains(searchQuery, ignoreCase = true) ||
                    m.name.contains(searchQuery, ignoreCase = true)
            }
            Column(
                Modifier.fillMaxWidth().padding(bottom = 10.dp),
                verticalArrangement = Arrangement.spacedBy(1.dp),
            ) {
                if (filteredModels.isEmpty()) {
                    HarnessText(
                        if (provider.catalogError != null) provider.catalogError else "暂无模型，点击右侧设置图标获取或添加模型。",
                        color = colors.TextMuted,
                        style = MaterialTheme.typography.bodySmall.copy(fontSize = 12.sp, lineHeight = 16.sp),
                        modifier = Modifier.padding(start = 48.dp, end = 8.dp, top = 4.dp, bottom = 4.dp),
                    )
                } else {
                    filteredModels.forEach { model ->
                        val modelEnabled = model.id !in provider.disabledModelIds
                        val testResult = modelTestStatus["${provider.id}:${model.id}"]
                        ModelListRow(
                            provider = provider,
                            model = model,
                            modelEnabled = modelEnabled,
                            canEdit = canEdit,
                            testResult = testResult,
                            onOpenCapabilities = { onOpenModelCapabilities(model) },
                            onToggleEnabled = { next -> onToggleModel(model, next) },
                            onTestModel = { onTestModel(model) },
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ModelListRow(
    provider: ConfigurableProvider,
    model: ProviderModel,
    modelEnabled: Boolean,
    canEdit: Boolean,
    testResult: Pair<Boolean, String>?,
    onOpenCapabilities: () -> Unit,
    onToggleEnabled: (Boolean) -> Unit,
    onTestModel: () -> Unit,
) {
    val colors = HarnessTokens.Colors
    val interaction = remember { MutableInteractionSource() }
    val hovered by interaction.collectIsHoveredAsState()
    var focused by remember { mutableStateOf(false) }
    val actionsVisible = hovered || focused

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .onFocusChanged { focused = it.hasFocus }
            .focusGroup()
            .clip(RoundedCornerShape(10.dp))
            .background(if (hovered) colors.HoverBackground else Color.Transparent)
            .hoverable(interaction)
            .harnessPointer(true)
            .clickable(
                interactionSource = interaction,
                indication = null,
                role = Role.Button,
                onClick = onOpenCapabilities,
            )
            .semantics { testTag = "models-row-${provider.id}-${model.id}" }
            .padding(start = 48.dp, end = 8.dp, top = 4.dp, bottom = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Row(
            Modifier.weight(1f),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            HarnessText(
                model.id,
                color = if (modelEnabled) colors.Text else colors.TextMuted,
                style = MaterialTheme.typography.bodyMedium.copy(fontSize = 13.sp, lineHeight = 18.sp),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.alpha(if (modelEnabled) 1f else 0.55f),
            )
            testResult?.let { (ok, text) ->
                HarnessText(
                    text,
                    color = if (ok) colors.TextMuted else colors.Danger,
                    style = MaterialTheme.typography.bodySmall.copy(fontSize = 12.sp, lineHeight = 16.sp),
                    maxLines = 1,
                )
            }
        }

        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(ModelRowActionSpacing),
            modifier = Modifier.alpha(if (actionsVisible) 1f else 0f),
        ) {
            CodexModelIconButton(
                onClick = onTestModel,
                contentDescription = "测试 ${model.id} 连接",
                enabled = canEdit,
                size = ModelRowActionButtonSize,
                shape = RoundedCornerShape(8.dp),
                testTag = "models-test-${provider.id}-${model.id}",
            ) { tint -> ModelBoltIcon(tint = tint, size = ModelRowActionIconSize) }

            CodexModelIconButton(
                onClick = onOpenCapabilities,
                contentDescription = "配置 ${model.id} 高级能力",
                enabled = canEdit,
                size = ModelRowActionButtonSize,
                shape = RoundedCornerShape(8.dp),
                testTag = "models-cap-${provider.id}-${model.id}",
            ) { tint -> HarnessIcon(HarnessIconName.Settings, tint = tint, size = ModelRowActionIconSize) }

            HarnessSwitch(
                checked = modelEnabled,
                onCheckedChange = onToggleEnabled,
                contentDescription = "启用 ${model.id}",
                enabled = canEdit,
                testTag = "models-enabled-${provider.id}-${model.id}",
            )
        }
    }
}

/**
 * PAGE 2 (`_2/code.html`) aligned to Codex Settings column width (`SettingsContentMaxWidth` = 728dp),
 * Codex `28dp` `10dp`-radius segmented tabs, and `32dp` full-pill search matching Projects page.
 */
@Composable
private fun PresetDirectorySubPage(
    plugins: List<ProviderPlugin>,
    loading: Boolean,
    canAdd: Boolean,
    query: String,
    onQueryChange: (String) -> Unit,
    category: PresetFilterCategory,
    onCategoryChange: (PresetFilterCategory) -> Unit,
    onRefresh: () -> Unit,
    onBack: () -> Unit,
    onSelectPreset: (ProviderPlugin) -> Unit,
) {
    val colors = HarnessTokens.Colors
    val isDark = colors.Canvas.luminance() < 0.5f
    val q = query.trim()

    fun matchesQuery(p: ProviderPlugin): Boolean = q.isEmpty() ||
        p.name.contains(q, ignoreCase = true) ||
        p.id.contains(q, ignoreCase = true) ||
        (p.description?.contains(q, ignoreCase = true) == true) ||
        p.endpoints.any { it.label.contains(q, ignoreCase = true) || it.baseUrl.contains(q, ignoreCase = true) }

    val officialList = plugins.filter { (it.category == null || it.category == "official") && matchesQuery(it) }
    val aggregatorList = plugins.filter { it.category == "aggregator" && matchesQuery(it) }

    val showOfficial = (category == PresetFilterCategory.All || category == PresetFilterCategory.Official) && officialList.isNotEmpty()
    val showAggregator = (category == PresetFilterCategory.All || category == PresetFilterCategory.Aggregator) && aggregatorList.isNotEmpty()

    BoxWithConstraints(Modifier.fillMaxSize()) {
        val narrow = maxWidth < HarnessTokens.Control.SettingsContentMaxWidth
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(top = HarnessTokens.Control.SettingsPageTopPadding, bottom = HarnessTokens.Spacing.Seven),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Column(
                modifier = Modifier
                    .widthIn(max = HarnessTokens.Control.SettingsContentMaxWidth)
                    .fillMaxWidth()
                    .then(if (narrow) Modifier.padding(horizontal = 16.dp) else Modifier)
                    .semantics { testTag = "preset-directory-page" },
                verticalArrangement = Arrangement.spacedBy(24.dp),
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
                    // Breadcrumb (`模型 > 官方预设供应商`)
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        HarnessText(
                            "模型",
                            color = colors.TextMuted,
                            style = MaterialTheme.typography.bodySmall.copy(fontSize = 13.sp, lineHeight = 18.sp),
                            modifier = Modifier
                                .harnessPointer(true)
                                .clip(RoundedCornerShape(6.dp))
                                .clickable(onClick = onBack)
                                .semantics { testTag = "preset-directory-back" },
                        )
                        HarnessIcon(HarnessIconName.ChevronRight, tint = colors.TextMuted, size = 14.dp)
                        HarnessText(
                            "官方预设供应商",
                            color = colors.Text,
                            style = MaterialTheme.typography.bodySmall.copy(
                                fontSize = 13.sp,
                                lineHeight = 18.sp,
                                fontWeight = FontWeight.Medium,
                            ),
                            modifier = Modifier.semantics { testTag = "settings-models-title" },
                        )
                    }

                    // Codex segmented filter tabs + full-pill search & circular refresh
                    Row(
                        Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                            PresetFilterCategory.values().forEach { item ->
                                val selected = item == category
                                val tabInteraction = remember { MutableInteractionSource() }
                                val tabHovered by tabInteraction.collectIsHoveredAsState()
                                val tabBg = when {
                                    selected -> colors.Text.copy(alpha = if (isDark) 0.10f else 0.07f)
                                    tabHovered -> colors.HoverBackground
                                    else -> Color.Transparent
                                }
                                Box(
                                    modifier = Modifier
                                        .height(28.dp)
                                        .harnessPointer(true)
                                        .clip(RoundedCornerShape(10.dp))
                                        .background(tabBg)
                                        .hoverable(tabInteraction)
                                        .clickable(
                                            interactionSource = tabInteraction,
                                            indication = null,
                                            onClick = { onCategoryChange(item) },
                                        )
                                        .semantics(mergeDescendants = true) {
                                            this.testTag = "preset-category-${item.id}"
                                            this.selected = selected
                                        }
                                        .padding(horizontal = 12.dp),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    HarnessText(
                                        item.label,
                                        color = if (selected) colors.Text else colors.TextMuted,
                                        style = MaterialTheme.typography.bodySmall.copy(
                                            fontSize = 13.sp,
                                            lineHeight = 18.sp,
                                            fontWeight = FontWeight.Medium,
                                        ),
                                    )
                                }
                            }
                        }

                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            CodexPillSearchField(
                                value = query,
                                onValueChange = onQueryChange,
                                placeholder = "搜索预设供应商...",
                                testTag = "preset-directory-search",
                            )
                            CodexModelIconButton(
                                onClick = onRefresh,
                                contentDescription = "刷新预设供应商列表",
                                enabled = !loading,
                                size = ModelRowActionButtonSize,
                                shape = RoundedCornerShape(8.dp),
                                bordered = true,
                                testTag = "preset-directory-refresh",
                            ) { tint -> HarnessIcon(HarnessIconName.Refresh, tint = tint, size = ModelRowActionIconSize) }
                        }
                    }
                }

                when {
                    loading -> HarnessText(
                        "正在读取预设供应商目录…",
                        color = colors.TextMuted,
                        style = MaterialTheme.typography.bodyMedium.copy(fontSize = 13.sp, lineHeight = 18.sp),
                    )
                    !showOfficial && !showAggregator -> HarnessText(
                        "没有匹配的预设供应商",
                        color = colors.TextMuted,
                        style = MaterialTheme.typography.bodyMedium.copy(fontSize = 13.sp, lineHeight = 18.sp),
                        modifier = Modifier.semantics { testTag = "preset-directory-empty" },
                    )
                    else -> {
                        if (showOfficial) {
                            PresetCategoryGridSection(
                                title = "官方",
                                items = officialList,
                                twoColumns = !narrow,
                                canAdd = canAdd,
                                onSelect = onSelectPreset,
                            )
                        }
                        if (showAggregator) {
                            PresetCategoryGridSection(
                                title = "聚合平台",
                                items = aggregatorList,
                                twoColumns = !narrow,
                                canAdd = canAdd,
                                onSelect = onSelectPreset,
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun PresetCategoryGridSection(
    title: String,
    items: List<ProviderPlugin>,
    twoColumns: Boolean,
    canAdd: Boolean,
    onSelect: (ProviderPlugin) -> Unit,
) {
    val colors = HarnessTokens.Colors
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        HarnessText(
            title,
            color = colors.Text,
            style = MaterialTheme.typography.titleSmall.copy(
                fontSize = 14.sp,
                lineHeight = 20.sp,
                fontWeight = FontWeight.Medium,
            ),
        )
        HorizontalDivider(thickness = 1.dp, color = colors.BorderSubtle)
        if (twoColumns) {
            val rows = items.chunked(2)
            Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                rows.forEach { rowItems ->
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(24.dp)) {
                        PresetCardRow(rowItems[0], canAdd, onSelect, Modifier.weight(1f))
                        if (rowItems.size > 1) {
                            PresetCardRow(rowItems[1], canAdd, onSelect, Modifier.weight(1f))
                        } else {
                            Spacer(Modifier.weight(1f))
                        }
                    }
                }
            }
        } else {
            Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                items.forEach { item ->
                    PresetCardRow(item, canAdd, onSelect, Modifier.fillMaxWidth())
                }
            }
        }
    }
}

@Composable
private fun PresetCardRow(
    plugin: ProviderPlugin,
    canAdd: Boolean,
    onSelect: (ProviderPlugin) -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = HarnessTokens.Colors
    val interaction = remember { MutableInteractionSource() }
    val hovered by interaction.collectIsHoveredAsState()

    Row(
        modifier = modifier
            .clip(RoundedCornerShape(10.dp))
            .background(if (hovered) colors.HoverBackground else Color.Transparent)
            .hoverable(interaction)
            .harnessPointer(canAdd)
            .clickable(
                interactionSource = interaction,
                indication = null,
                enabled = canAdd,
                role = Role.Button,
                onClick = { onSelect(plugin) },
            )
            .semantics { testTag = "preset-card-${plugin.id}" }
            .padding(horizontal = 8.dp, vertical = 10.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Row(
            Modifier.weight(1f),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(36.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(colors.SurfaceSecondary)
                    .border(0.5.dp, colors.BorderSubtle, RoundedCornerShape(10.dp)),
                contentAlignment = Alignment.Center,
            ) {
                ProviderBrandIcon(vendorId = plugin.id, tint = colors.Text, size = 16.dp)
            }
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                HarnessText(
                    plugin.name,
                    color = colors.Text,
                    style = MaterialTheme.typography.bodyMedium.copy(
                        fontSize = 14.sp,
                        lineHeight = 20.sp,
                        fontWeight = FontWeight.Medium,
                    ),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                HarnessText(
                    plugin.description ?: plugin.endpoints.firstOrNull()?.label ?: plugin.id,
                    color = colors.TextMuted,
                    style = MaterialTheme.typography.bodySmall.copy(fontSize = 12.sp, lineHeight = 16.sp),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        Spacer(Modifier.width(8.dp))
        CodexModelIconButton(
            onClick = { onSelect(plugin) },
            contentDescription = "添加 ${plugin.name}",
            enabled = canAdd,
            size = 28.dp,
            testTag = "preset-add-${plugin.id}",
        ) { tint -> HarnessIcon(HarnessIconName.Plus, tint = tint, size = 16.dp) }
    }
}
