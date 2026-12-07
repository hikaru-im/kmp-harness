@file:OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)

package im.hikaru.harness.client.plugins

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.disabled
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import im.hikaru.harness.ui.foundation.HarnessIcon
import im.hikaru.harness.ui.foundation.HarnessIconName
import im.hikaru.harness.ui.foundation.HarnessText
import im.hikaru.harness.ui.foundation.HarnessTokens
import im.hikaru.harness.ui.foundation.LocalHarnessToastState

/** Parent owns routing, scope binding and controller lifetime. This page only emits typed actions. */
@Composable
public fun InstalledPluginsPage(
    state: InstalledPluginsState,
    onAction: (InstalledPluginsAction) -> Unit,
    modifier: Modifier = Modifier,
    onOpenSettings: (() -> Unit)? = null,
) {
    val catalogSnapshot = (state.catalog as? PluginLoadState.Success)?.value
    val marketplaces = catalogSnapshot?.marketplaces.orEmpty()
    var selectedMarketplaceId by remember(state.scope, marketplaces) {
        mutableStateOf(marketplaces.firstOrNull()?.id)
    }
    if (selectedMarketplaceId != null && marketplaces.none { it.id == selectedMarketplaceId }) {
        selectedMarketplaceId = marketplaces.firstOrNull()?.id
    }

    PluginPageFrame(modifier, "installed-plugins-page", maxContentWidth = 900.dp) { availableWidth ->
        val compact = availableWidth < 600.dp
        val twoColumn = availableWidth >= 680.dp
        val installedById = remember(state.list) {
            (state.list as? PluginLoadState.Success)?.value.orEmpty().associateBy { it.id }
        }
        val activeMarketplace = marketplaces.firstOrNull { it.id == selectedMarketplaceId } ?: marketplaces.firstOrNull()
        val filteredCatalogPlugins = remember(activeMarketplace, state.searchQuery) {
            val query = state.searchQuery.trim()
            activeMarketplace?.plugins.orEmpty().filter { item ->
                query.isEmpty() ||
                    item.displayTitle.contains(query, ignoreCase = true) ||
                    item.name.contains(query, ignoreCase = true) ||
                    item.summaryDescription?.contains(query, ignoreCase = true) == true ||
                    item.categoryLabel?.contains(query, ignoreCase = true) == true
            }
        }
        val catalogGroups = remember(filteredCatalogPlugins) {
            filteredCatalogPlugins
                .groupBy { it.categoryLabel ?: "发现" }
                .entries
                .sortedBy { it.key.lowercase() }
        }
        val showMarketplaceTabs = marketplaces.isNotEmpty() &&
            (state.searchQuery.isBlank() || filteredCatalogPlugins.isNotEmpty())

        Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(20.dp)) {
            PluginListHeader(
                state = state,
                onAction = onAction,
                compact = compact,
                marketplaces = if (showMarketplaceTabs) marketplaces else emptyList(),
                selectedMarketplaceId = activeMarketplace?.id,
                onSelectMarketplace = { selectedMarketplaceId = it },
                onOpenSettings = onOpenSettings,
            )
            PluginManagementReadFeedback(state)
            Box(Modifier.weight(1f).fillMaxWidth()) {
                when (state.list) {
                    is PluginLoadState.Success -> {
                        if (catalogGroups.isEmpty()) {
                            if (state.searchQuery.isNotBlank()) {
                                // Codex search no-match (`03-search-no-results.png`): top-center `py-6`.
                                PluginCenteredStatus(
                                    title = "未找到插件",
                                    containerTag = "plugins-empty-state",
                                )
                            } else {
                                // True empty state: centered in remaining pane height, matching Skills empty state.
                                Box(
                                    Modifier.fillMaxSize().padding(vertical = 32.dp),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    PluginCenteredStatus(
                                        title = "未找到插件",
                                        containerTag = "plugins-empty-state",
                                    )
                                }
                            }
                        } else {
                            LazyColumn(
                                modifier = Modifier.fillMaxSize().semantics { testTag = "plugin-inventory-list" },
                                verticalArrangement = Arrangement.spacedBy(if (twoColumn) 24.dp else 16.dp),
                            ) {
                                catalogGroups.forEachIndexed { groupIndex, (categoryName, groupPlugins) ->
                                    item(key = "catalog-header-$categoryName") {
                                        Row(
                                            Modifier
                                                .fillMaxWidth()
                                                .padding(top = if (groupIndex == 0) 0.dp else 8.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                                        ) {
                                            HarnessText(
                                                categoryName,
                                                style = MaterialTheme.typography.titleMedium.copy(
                                                    fontSize = 16.sp,
                                                    lineHeight = 24.sp,
                                                    fontWeight = FontWeight.Medium,
                                                ),
                                                color = HarnessTokens.Colors.Text,
                                            )
                                            HarnessText(
                                                "${groupPlugins.size}",
                                                style = MaterialTheme.typography.bodyMedium.copy(
                                                    fontSize = 14.sp,
                                                    lineHeight = 20.sp,
                                                ),
                                                color = HarnessTokens.Colors.TextMuted,
                                            )
                                        }
                                    }
                                    val rows = if (twoColumn) groupPlugins.chunked(2) else groupPlugins.map { listOf(it) }
                                    items(
                                        items = rows,
                                        key = { chunk -> "catalog|$categoryName|" + chunk.joinToString("|") { it.id.value } },
                                    ) { rowPlugins ->
                                        Row(
                                            Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.spacedBy(40.dp),
                                            verticalAlignment = Alignment.Top,
                                        ) {
                                            rowPlugins.forEach { catalogPlugin ->
                                                val installed = installedById[catalogPlugin.id]
                                                if (installed != null) {
                                                    InstalledPluginCard(
                                                        plugin = installed,
                                                        selected = state.selectedId == installed.id,
                                                        canManage = state.hasManagementAdapter,
                                                        actionsEnabled = state.canManage,
                                                        onClick = { onAction(InstalledPluginsAction.Select(installed.id)) },
                                                        onToggleEnabled = { enable ->
                                                            onAction(InstalledPluginsAction.SetEnabled(installed.id, enable))
                                                        },
                                                        onRequestRemove = {
                                                            onAction(InstalledPluginsAction.RequestRemove(installed.id))
                                                        },
                                                        modifier = Modifier.weight(1f),
                                                    )
                                                } else {
                                                    CatalogPluginCard(
                                                        plugin = catalogPlugin,
                                                        onClick = { onAction(InstalledPluginsAction.Select(catalogPlugin.id)) },
                                                        modifier = Modifier.weight(1f),
                                                    )
                                                }
                                            }
                                            if (twoColumn && rowPlugins.size == 1) {
                                                Spacer(Modifier.weight(1f))
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                    else -> PluginReadFeedback(
                        state = state.list,
                        onRetry = if (state.canRefresh) ({ onAction(InstalledPluginsAction.Refresh) }) else null,
                    )
                }
            }
        }
    }
    PluginManagementDialogs(state, onAction)
}

@Composable
public fun InstalledPluginDetailPage(
    state: InstalledPluginsState,
    onAction: (InstalledPluginsAction) -> Unit,
    modifier: Modifier = Modifier,
) {
    PluginPageFrame(modifier, "installed-plugin-detail-page", maxContentWidth = 720.dp) { availableWidth ->
        val compact = availableWidth < 540.dp
        LazyColumn(
            modifier = Modifier.fillMaxSize().semantics { testTag = "plugin-detail-list" },
            verticalArrangement = Arrangement.spacedBy(24.dp),
        ) {
            item(key = "detail-top") {
                val plugin = (state.detail as? PluginLoadState.Success)?.value?.plugin
                Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(20.dp)) {
                    // Breadcrumb navigation matching Codex Plugin Detail top bar.
                    Row(
                        Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        PluginBreadcrumbBack(
                            label = if (state.hasManagementAdapter) "返回已登记插件" else "返回已安装插件",
                            onClick = { onAction(InstalledPluginsAction.Back) },
                        )
                        if (plugin != null) {
                            HarnessIcon(HarnessIconName.ChevronRight, size = 12.dp, tint = HarnessTokens.Colors.TextMuted)
                            HarnessText(
                                plugin.displayTitle,
                                Modifier.clearAndSetSemantics {},
                                style = MaterialTheme.typography.bodySmall.copy(fontSize = 13.sp, lineHeight = 18.sp),
                                color = HarnessTokens.Colors.Text,
                                maxLines = 1,
                            )
                        }
                    }

                    // Hero header: 60dp icon tile + title/subtitle + Codex pill & overflow actions.
                    val heroIdentity: @Composable () -> Unit = {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(16.dp),
                        ) {
                            PluginIconTile(
                                size = 60.dp,
                                cornerRadius = 14.dp,
                                iconSize = 26.dp,
                                brandColorHex = plugin?.ui?.brandColorHex,
                            )
                            Column(
                                Modifier.weight(1f),
                                verticalArrangement = Arrangement.spacedBy(4.dp),
                            ) {
                                if (plugin != null) {
                                    PluginSelectableValue(plugin.displayTitle, "plugin-detail-name", title = true)
                                } else {
                                    HarnessText(
                                        "插件详情",
                                        style = MaterialTheme.typography.headlineSmall.copy(
                                            fontSize = 20.sp,
                                            lineHeight = 27.sp,
                                            fontWeight = FontWeight.Medium,
                                        ),
                                    )
                                }
                                if (plugin != null) {
                                    val subtitleParts = buildList {
                                        plugin.ui?.developerName?.takeIf { it.isNotBlank() }?.let { add("由 $it 发布") }
                                        val shortDesc = plugin.ui?.shortDescription?.takeIf { it.isNotBlank() }
                                        if (shortDesc != null) {
                                            add(shortDesc)
                                        } else {
                                            add(enabledLabel(plugin.enabled))
                                            plugin.version?.takeIf { it.isNotBlank() }?.let { add(it) }
                                        }
                                    }
                                    HarnessText(
                                        subtitleParts.joinToString(" · "),
                                        style = MaterialTheme.typography.bodySmall.copy(fontSize = 13.sp, lineHeight = 18.sp),
                                        color = HarnessTokens.Colors.TextMuted,
                                        maxLines = 2,
                                    )
                                }
                            }
                        }
                    }
                    val heroActions: @Composable () -> Unit = {
                        FlowRow(
                            Modifier.semantics { testTag = "plugin-detail-actions" },
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            PluginToolbarIconButton(
                                icon = HarnessIconName.Refresh,
                                accessibilityLabel = "刷新",
                                enabled = state.canRefresh,
                                testTag = "plugin-detail-refresh",
                                onClick = { onAction(InstalledPluginsAction.Refresh) },
                            )
                            if (state.hasManagementAdapter && plugin != null) {
                                PluginManagementControls(state, plugin, onAction)
                            }
                        }
                    }
                    if (compact) {
                        Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                            heroIdentity()
                            heroActions()
                        }
                    } else {
                        Row(
                            Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(16.dp),
                        ) {
                            Box(Modifier.weight(1f)) { heroIdentity() }
                            heroActions()
                        }
                    }
                }
            }
            item(key = "detail-mgmt-feedback") { PluginManagementReadFeedback(state) }
            when (val detail = state.detail) {
                is PluginLoadState.Success -> {
                    val plugin = detail.value.plugin
                    val prompts = plugin.ui?.defaultPrompts.orEmpty()
                    if (prompts.isNotEmpty()) {
                        item(key = "detail-default-prompts") {
                            PluginDefaultPromptsCard(
                                pluginTitle = plugin.displayTitle,
                                brandColorHex = plugin.ui?.brandColorHex,
                                prompts = prompts,
                            )
                        }
                    }
                    item(key = "detail-description") {
                        PluginSelectableValue(
                            value = plugin.ui?.longDescription?.takeIf { it.isNotBlank() }
                                ?: plugin.description
                                ?: "暂无说明",
                            tag = "plugin-detail-description",
                        )
                    }
                    // Skills section
                    val skills = detail.value.skills
                    item(key = "section-skills") {
                        PluginDetailSectionHeader(
                            title = "Skills",
                            count = (skills as? PluginSkillsState.Available)?.skills?.size,
                        )
                        when (skills) {
                            PluginSkillsState.NotLoaded -> PluginDetailMutedNote("Skills 尚未加载")
                            is PluginSkillsState.Unavailable -> PluginDetailMutedNote(skills.reason)
                            is PluginSkillsState.Available -> if (skills.skills.isEmpty()) PluginDetailMutedNote("没有 Skills")
                        }
                    }
                    if (skills is PluginSkillsState.Available) {
                        items(skills.skills.size, key = { "skill-$it" }) { index ->
                            val skill = skills.skills[index]
                            PluginResourceRow(
                                name = skill.name,
                                description = skill.description,
                                tag = "plugin-skill-$index",
                                scope = state.scope,
                                icon = HarnessIconName.Section,
                            )
                        }
                    }
                    // Apps section
                    val apps = detail.value.apps
                    item(key = "section-apps") {
                        PluginDetailSectionHeader(
                            title = "Apps",
                            count = (apps as? PluginAppsState.Available)?.names?.size,
                        )
                        when (apps) {
                            PluginAppsState.NotLoaded -> PluginDetailMutedNote("Apps 尚未加载")
                            is PluginAppsState.Unavailable -> PluginDetailMutedNote(apps.reason)
                            is PluginAppsState.Available -> if (apps.names.isEmpty()) PluginDetailMutedNote("没有 Apps")
                        }
                    }
                    if (apps is PluginAppsState.Available) {
                        items(apps.names.size, key = { "app-$it" }) { index ->
                            PluginResourceRow(
                                name = apps.names[index],
                                description = null,
                                tag = "plugin-app-$index",
                                scope = state.scope,
                                icon = HarnessIconName.Plug,
                            )
                        }
                    }
                    // Declared capabilities (MCP servers, hooks, scripts)
                    detail.value.capabilities.forEach { capability ->
                        item(key = "section-cap-${capability.kind.name}") {
                            PluginDetailSectionHeader(
                                title = capabilityLabel(capability.kind),
                                count = capability.names.size,
                            )
                        }
                        items(capability.names.size, key = { "cap-${capability.kind.name}-$it" }) { index ->
                            PluginResourceRow(
                                name = capability.names[index],
                                description = null,
                                tag = "plugin-capability-" + capability.kind.name.lowercase() + "-" + index,
                                scope = state.scope,
                                icon = when (capability.kind) {
                                    PluginCapabilityKind.McpServer -> HarnessIconName.Host
                                    PluginCapabilityKind.Hook -> HarnessIconName.Branch
                                    PluginCapabilityKind.Script -> HarnessIconName.Section
                                },
                            )
                        }
                    }
                    // Unsupported assets
                    val unsupported = detail.value.unsupportedAssets.filterNot { descriptor ->
                        descriptor == "apps (unsupported)" && detail.value.apps is PluginAppsState.Unavailable
                    }
                    if (unsupported.isNotEmpty()) {
                        item(key = "section-unsupported") {
                            Column(
                                Modifier.fillMaxWidth().semantics { testTag = "plugin-detail-unsupported" },
                                verticalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                PluginDetailSectionHeader(title = "未支持的资源", count = unsupported.size)
                                unsupported.forEachIndexed { index, descriptor ->
                                    HarnessText(
                                        unsupportedAssetLabel(descriptor),
                                        color = HarnessTokens.Colors.TextMuted,
                                        style = MaterialTheme.typography.bodyMedium.copy(fontSize = 14.sp, lineHeight = 20.sp),
                                        modifier = Modifier.semantics { testTag = "plugin-detail-unsupported-$index" },
                                    )
                                }
                            }
                        }
                    }
                    // Info key-value table matching Codex's 信息 section (132dp left label column).
                    item(key = "section-info") {
                        Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                            PluginDetailSectionHeader(title = "信息", count = null)
                            plugin.ui?.capabilities?.takeIf { it.isNotEmpty() }?.let { caps ->
                                PluginInfoTableRow("功能", caps.joinToString("、"), "plugin-detail-capabilities")
                            }
                            plugin.ui?.developerName?.takeIf { it.isNotBlank() }?.let { dev ->
                                PluginInfoTableRow("开发者", dev, "plugin-detail-developer")
                            }
                            plugin.ui?.category?.takeIf { it.isNotBlank() }?.let { cat ->
                                PluginInfoTableRow("类别", cat, "plugin-detail-category")
                            }
                            PluginInfoTableRow("版本", plugin.version ?: "版本未知", "plugin-detail-version")
                            PluginInfoTableRow("来源", plugin.source ?: "来源未知", "plugin-detail-source")
                            PluginInfoTableRow("状态", enabledLabel(plugin.enabled), "plugin-detail-status")
                            state.scope?.let {
                                PluginInfoTableRow("主机", it.hostId.value, "plugin-detail-host")
                            }
                            plugin.ui?.websiteUrl?.let { url ->
                                PluginInfoTableRow("网站", url, "plugin-detail-website")
                            }
                            plugin.ui?.privacyPolicyUrl?.let { url ->
                                PluginInfoTableRow("隐私政策", url, "plugin-detail-privacy")
                            }
                            plugin.ui?.termsOfServiceUrl?.let { url ->
                                PluginInfoTableRow("服务条款", url, "plugin-detail-terms")
                            }
                        }
                    }
                }
                else -> item(key = "detail-feedback") {
                    PluginReadFeedback(
                        state = detail,
                        errorTitle = "无法加载插件",
                        onRetry = if (state.canRetryDetail) ({ onAction(InstalledPluginsAction.RetryDetail) }) else null,
                    )
                }
            }
        }
    }
    PluginManagementDialogs(state, onAction)
}

@Composable
internal fun PluginPageFrame(
    modifier: Modifier,
    tag: String,
    maxContentWidth: Dp,
    content: @Composable (availableWidth: Dp) -> Unit,
) {
    BoxWithConstraints(
        modifier.fillMaxSize().semantics { testTag = tag },
        contentAlignment = Alignment.TopCenter,
    ) {
        val horizontalInset = when {
            maxWidth < 600.dp -> 16.dp
            maxWidth < 960.dp -> 30.dp
            else -> 48.dp
        }
        val contentWidth = (maxWidth - horizontalInset * 2).coerceAtMost(maxContentWidth).coerceAtLeast(0.dp)
        Box(
            Modifier
                .widthIn(max = maxContentWidth + horizontalInset * 2)
                .fillMaxSize()
                .padding(horizontal = horizontalInset, vertical = 16.dp)
                .semantics { testTag = "$tag-column" },
        ) {
            content(contentWidth)
        }
    }
}

@Composable
private fun PluginListHeader(
    state: InstalledPluginsState,
    onAction: (InstalledPluginsAction) -> Unit,
    compact: Boolean,
    marketplaces: List<PluginMarketplace>,
    selectedMarketplaceId: PluginMarketplaceId?,
    onSelectMarketplace: (PluginMarketplaceId) -> Unit,
    onOpenSettings: (() -> Unit)?,
) {
    var addMenuOpen by remember { mutableStateOf(false) }
    Column(
        Modifier.fillMaxWidth().semantics { testTag = "plugins-header" },
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        val titleBlock: @Composable () -> Unit = {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                HarnessText(
                    "插件",
                    style = MaterialTheme.typography.headlineSmall.copy(
                        fontSize = 24.sp,
                        lineHeight = 30.sp,
                        fontWeight = FontWeight.Medium,
                    ),
                    color = HarnessTokens.Colors.Text,
                    maxLines = 1,
                )
                HarnessText(
                    "连接插件，让 Harness 在你的各类工具中协同工作",
                    style = MaterialTheme.typography.bodyMedium.copy(fontSize = 14.sp, lineHeight = 20.sp),
                    color = HarnessTokens.Colors.TextMuted,
                )
            }
        }
        val toolbarBlock: @Composable () -> Unit = {
            FlowRow(
                Modifier.semantics { testTag = "plugins-search-actions" },
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
                itemVerticalAlignment = Alignment.CenterVertically,
            ) {
                PluginToolbarSearchField(
                    value = state.searchQuery,
                    onValueChange = { onAction(InstalledPluginsAction.Search(it)) },
                    placeholder = "搜索插件",
                    accessibilityLabel = "搜索插件",
                    enabled = state.canSearch,
                    testTag = "plugins-search",
                    modifier = if (compact) Modifier.widthIn(max = 440.dp).fillMaxWidth() else Modifier.width(240.dp),
                )
                PluginToolbarIconButton(
                    icon = HarnessIconName.Refresh,
                    accessibilityLabel = "刷新",
                    enabled = state.canRefresh,
                    testTag = "plugins-refresh",
                    onClick = { onAction(InstalledPluginsAction.Refresh) },
                )
                if (onOpenSettings != null) {
                    PluginToolbarIconButton(
                        icon = HarnessIconName.Settings,
                        accessibilityLabel = "插件设置",
                        enabled = true,
                        testTag = "plugins-open-settings",
                        onClick = onOpenSettings,
                    )
                }
                Box {
                    PluginAddDropdownButton(
                        height = 32.dp,
                        enabled = true,
                        expanded = addMenuOpen,
                        testTag = "plugins-add-menu",
                        onClick = { addMenuOpen = true },
                    )
                    PluginCodexOverflowMenu(
                        expanded = addMenuOpen,
                        onDismissRequest = { addMenuOpen = false },
                        minWidth = 152.dp,
                        offset = DpOffset(x = (-88).dp, y = 5.dp),
                    ) {
                        PluginOverflowMenuItem(
                            text = "创建插件",
                            icon = HarnessIconName.Plug,
                            enabled = false,
                            testTag = "plugins-add-create",
                            onClick = { addMenuOpen = false },
                        )
                        PluginOverflowMenuItem(
                            text = "添加插件市场",
                            icon = HarnessIconName.Plus,
                            enabled = state.hasMarketplaceAdapter,
                            testTag = "plugins-add-marketplace",
                            onClick = { addMenuOpen = false },
                        )
                    }
                }
            }
        }
        if (compact) {
            Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                titleBlock()
                toolbarBlock()
            }
        } else {
            Row(
                Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                Box(Modifier.weight(1f)) { titleBlock() }
                toolbarBlock()
            }
        }
        // Codex marketplace directory tabs (e.g. 公开); hidden when no marketplaces are configured.
        if (marketplaces.isNotEmpty()) {
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                marketplaces.forEach { marketplace ->
                    PluginFilterChip(
                        text = marketplace.title,
                        selected = marketplace.id == selectedMarketplaceId,
                        enabled = true,
                        testTag = "plugins-marketplace-tab-${marketplace.id.value}",
                        onClick = { onSelectMarketplace(marketplace.id) },
                    )
                }
            }
        }
    }
}

/** Codex exact `添加 ⌄` pill button (`64×32px` on catalog, `64×28px` in Settings → Plugins). */
@Composable
internal fun PluginAddDropdownButton(
    height: Dp,
    enabled: Boolean,
    expanded: Boolean,
    testTag: String,
    onClick: () -> Unit,
) {
    val interactions = remember { MutableInteractionSource() }
    val hovered by interactions.collectIsHoveredAsState()
    val focused by interactions.collectIsFocusedAsState()
    val colors = HarnessTokens.Colors
    val shape = RoundedCornerShape(50)
    val background = when {
        !enabled -> colors.SurfaceSecondary
        hovered || expanded -> colors.TextSecondary
        else -> colors.Text
    }
    val foreground = if (enabled) colors.SurfaceCanvas else colors.TextDisabled
    Row(
        modifier = Modifier
            .height(height)
            .clip(shape)
            .background(background)
            .border(1.dp, if (focused) colors.BorderFocused else Color.Transparent, shape)
            .hoverable(interactions)
            .clickable(
                interactionSource = interactions,
                indication = null,
                enabled = enabled,
                role = Role.Button,
                onClick = onClick,
            )
            .semantics {
                this.testTag = testTag
                contentDescription = "添加"
                if (!enabled) disabled()
            }
            .padding(start = 12.dp, end = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        HarnessText(
            text = "添加",
            color = foreground,
            style = MaterialTheme.typography.bodyMedium.copy(
                fontSize = 13.sp,
                lineHeight = 18.sp,
                fontWeight = FontWeight.Medium,
            ),
            maxLines = 1,
        )
        HarnessIcon(HarnessIconName.ChevronDown, size = 14.dp, tint = foreground)
    }
}

@Composable
private fun InstalledPluginCard(
    plugin: InstalledPlugin,
    selected: Boolean,
    canManage: Boolean,
    actionsEnabled: Boolean,
    onClick: () -> Unit,
    onToggleEnabled: (Boolean) -> Unit,
    onRequestRemove: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val interactions = remember { MutableInteractionSource() }
    val hovered by interactions.collectIsHoveredAsState()
    val focused by interactions.collectIsFocusedAsState()
    var menuOpen by remember(plugin.id) { mutableStateOf(false) }
    val colors = HarnessTokens.Colors
    val bleedColor = when {
        selected -> colors.SurfaceSelected
        hovered || menuOpen -> colors.HoverBackground
        else -> Color.Transparent
    }
    val focusStrokeColor = if (focused) colors.BorderFocused else Color.Transparent
    Row(
        modifier = modifier
            .fillMaxWidth()
            .drawBehind {
                val bleed = 8.dp.toPx()
                val radius = 16.dp.toPx()
                if (bleedColor != Color.Transparent) {
                    drawRoundRect(
                        color = bleedColor,
                        topLeft = Offset(-bleed, -bleed),
                        size = Size(size.width + bleed * 2f, size.height + bleed * 2f),
                        cornerRadius = CornerRadius(radius, radius),
                    )
                }
                if (focusStrokeColor != Color.Transparent) {
                    drawRoundRect(
                        color = focusStrokeColor,
                        topLeft = Offset(-bleed, -bleed),
                        size = Size(size.width + bleed * 2f, size.height + bleed * 2f),
                        cornerRadius = CornerRadius(radius, radius),
                        style = androidx.compose.ui.graphics.drawscope.Stroke(width = 1.dp.toPx()),
                    )
                }
            }
            .hoverable(interactions)
            .clickable(interactionSource = interactions, indication = null, role = Role.Button, onClick = onClick)
            .semantics {
                testTag = "installed-plugin-" + plugin.id.value
                this.selected = selected
            }
            .padding(vertical = 2.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        PluginIconTile(
            size = 40.dp,
            cornerRadius = 10.dp,
            iconSize = 18.dp,
            brandColorHex = plugin.ui?.brandColorHex,
        )
        Column(
            Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                HarnessText(
                    plugin.displayTitle,
                    Modifier.weight(1f, fill = false),
                    style = MaterialTheme.typography.bodyMedium.copy(
                        fontSize = 14.sp,
                        lineHeight = 21.sp,
                        fontWeight = FontWeight.Medium,
                    ),
                    color = colors.Text,
                    maxLines = 1,
                )
                if (plugin.source != null) {
                    HarnessIcon(HarnessIconName.Folder, size = 14.dp, tint = colors.TextMuted)
                }
            }
            HarnessText(
                plugin.summaryDescription?.takeIf { it.isNotBlank() } ?: plugin.source ?: "暂无说明",
                color = colors.TextMuted,
                style = MaterialTheme.typography.bodyMedium.copy(fontSize = 13.sp, lineHeight = 19.sp),
                maxLines = 1,
            )
        }
        if (canManage) {
            Box {
                PluginCardActionButton(
                    icon = HarnessIconName.More,
                    accessibilityLabel = "更多操作",
                    active = menuOpen,
                    enabled = true,
                    testTag = "installed-plugin-more-" + plugin.id.value,
                    onClick = { menuOpen = true },
                )
                PluginCodexOverflowMenu(
                    expanded = menuOpen,
                    onDismissRequest = { menuOpen = false },
                ) {
                    PluginOverflowMenuItem(
                        text = "查看详情",
                        icon = HarnessIconName.Eye,
                        enabled = true,
                        testTag = "installed-plugin-menu-detail-" + plugin.id.value,
                        onClick = {
                            menuOpen = false
                            onClick()
                        },
                    )
                    if (plugin.enabled != PluginEnabledState.Unknown) {
                        val enabling = plugin.enabled != PluginEnabledState.Enabled
                        PluginOverflowMenuItem(
                            text = if (enabling) "启用" else "停用",
                            icon = HarnessIconName.Check,
                            enabled = actionsEnabled,
                            testTag = "installed-plugin-menu-toggle-" + plugin.id.value,
                            onClick = {
                                menuOpen = false
                                onToggleEnabled(enabling)
                            },
                        )
                    }
                    HorizontalDivider(
                        modifier = Modifier.padding(vertical = 4.dp),
                        color = colors.BorderSubtle,
                    )
                    PluginOverflowMenuItem(
                        text = "移除登记",
                        icon = HarnessIconName.Trash,
                        enabled = actionsEnabled,
                        danger = true,
                        testTag = "installed-plugin-menu-remove-" + plugin.id.value,
                        onClick = {
                            menuOpen = false
                            onRequestRemove()
                        },
                    )
                }
            }
        } else {
            PluginStatusBadge(plugin.enabled)
        }
    }
}

@Composable
private fun CatalogPluginCard(
    plugin: CatalogPlugin,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val interactions = remember { MutableInteractionSource() }
    val hovered by interactions.collectIsHoveredAsState()
    val colors = HarnessTokens.Colors
    val bleedColor = if (hovered) colors.HoverBackground else Color.Transparent
    Row(
        modifier = modifier
            .fillMaxWidth()
            .drawBehind {
                if (bleedColor != Color.Transparent) {
                    val bleed = 8.dp.toPx()
                    val radius = 16.dp.toPx()
                    drawRoundRect(
                        color = bleedColor,
                        topLeft = Offset(-bleed, -bleed),
                        size = Size(size.width + bleed * 2f, size.height + bleed * 2f),
                        cornerRadius = CornerRadius(radius, radius),
                    )
                }
            }
            .hoverable(interactions)
            .clickable(interactionSource = interactions, indication = null, role = Role.Button, onClick = onClick)
            .semantics { testTag = "catalog-plugin-" + plugin.id.value }
            .padding(vertical = 2.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        PluginIconTile(
            size = 40.dp,
            cornerRadius = 10.dp,
            iconSize = 18.dp,
            brandColorHex = plugin.ui?.brandColorHex,
        )
        Column(
            Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            HarnessText(
                plugin.displayTitle,
                style = MaterialTheme.typography.bodyMedium.copy(
                    fontSize = 14.sp,
                    lineHeight = 21.sp,
                    fontWeight = FontWeight.Medium,
                ),
                color = colors.Text,
                maxLines = 1,
            )
            HarnessText(
                plugin.summaryDescription ?: "暂无说明",
                color = colors.TextMuted,
                style = MaterialTheme.typography.bodyMedium.copy(fontSize = 13.sp, lineHeight = 19.sp),
                maxLines = 1,
            )
        }
        PluginCardActionButton(
            icon = HarnessIconName.Plus,
            accessibilityLabel = "安装 ${plugin.displayTitle}",
            active = false,
            enabled = plugin.availability == PluginAvailability.Available,
            testTag = "catalog-plugin-install-" + plugin.id.value,
            onClick = onClick,
        )
    }
}

@Composable
internal fun PluginCardActionButton(
    icon: HarnessIconName,
    accessibilityLabel: String,
    active: Boolean,
    enabled: Boolean,
    testTag: String,
    onClick: () -> Unit,
) {
    val interactions = remember { MutableInteractionSource() }
    val hovered by interactions.collectIsHoveredAsState()
    val colors = HarnessTokens.Colors
    val bg = when {
        !enabled -> Color.Transparent
        active || hovered -> colors.Text.copy(alpha = 0.08f)
        else -> Color.Transparent
    }
    val tint = when {
        !enabled -> colors.TextDisabled
        active || hovered -> colors.Text
        else -> colors.TextSecondary
    }
    Box(
        Modifier
            .size(28.dp)
            .clip(CircleShape)
            .background(bg)
            .hoverable(interactions)
            .clickable(
                interactionSource = interactions,
                indication = null,
                enabled = enabled,
                role = Role.Button,
                onClick = onClick,
            )
            .semantics {
                this.testTag = testTag
                contentDescription = accessibilityLabel
                if (!enabled) disabled()
            },
        contentAlignment = Alignment.Center,
    ) {
        HarnessIcon(icon, size = 16.dp, tint = tint)
    }
}

@Composable
internal fun PluginCodexOverflowMenu(
    expanded: Boolean,
    onDismissRequest: () -> Unit,
    minWidth: Dp = 148.dp,
    offset: DpOffset = DpOffset(x = 0.dp, y = 5.dp),
    content: @Composable () -> Unit,
) {
    val colors = HarnessTokens.Colors
    DropdownMenu(
        expanded = expanded,
        onDismissRequest = onDismissRequest,
        offset = offset,
        shape = RoundedCornerShape(16.dp),
        containerColor = colors.SurfaceElevated,
        border = BorderStroke(0.5.dp, colors.BorderSubtle),
        shadowElevation = 8.dp,
    ) {
        Column(
            Modifier.widthIn(min = minWidth).padding(horizontal = 4.dp),
            verticalArrangement = Arrangement.spacedBy(1.dp),
        ) {
            content()
        }
    }
}

@Composable
internal fun PluginOverflowMenuItem(
    text: String,
    icon: HarnessIconName,
    enabled: Boolean,
    testTag: String,
    danger: Boolean = false,
    onClick: () -> Unit,
) {
    val interactions = remember { MutableInteractionSource() }
    val hovered by interactions.collectIsHoveredAsState()
    val colors = HarnessTokens.Colors
    val foreground = when {
        !enabled -> colors.TextDisabled
        danger -> colors.Danger
        else -> colors.Text
    }
    val background = when {
        !enabled -> Color.Transparent
        hovered && danger -> colors.Danger.copy(alpha = 0.08f)
        hovered -> colors.HoverBackground
        else -> Color.Transparent
    }
    Row(
        Modifier
            .fillMaxWidth()
            .height(29.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(background)
            .hoverable(interactions)
            .clickable(
                interactionSource = interactions,
                indication = null,
                enabled = enabled,
                role = Role.Button,
                onClick = onClick,
            )
            .semantics {
                this.testTag = testTag
                if (!enabled) disabled()
            }
            .padding(horizontal = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        HarnessIcon(icon, size = 16.dp, tint = foreground)
        HarnessText(
            text = text,
            color = foreground,
            style = MaterialTheme.typography.bodyMedium.copy(fontSize = 13.sp, lineHeight = 18.sp),
            maxLines = 1,
        )
    }
}

@Composable
private fun PluginDefaultPromptsCard(
    pluginTitle: String,
    brandColorHex: String?,
    prompts: List<String>,
) {
    val colors = HarnessTokens.Colors
    val accent = parseBrandColor(brandColorHex) ?: colors.Accent
    val shape = RoundedCornerShape(16.dp)
    Box(
        Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(colors.SurfaceSecondary.copy(alpha = 0.65f))
            .border(1.dp, colors.BorderSubtle, shape),
    ) {
        Box(
            Modifier
                .fillMaxWidth()
                .height(64.dp)
                .background(
                    Brush.horizontalGradient(
                        listOf(
                            accent.copy(alpha = 0.16f),
                            accent.copy(alpha = 0.07f),
                            accent.copy(alpha = 0.14f),
                        ),
                    ),
                ),
        )
        Column(
            Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 22.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            prompts.take(3).forEachIndexed { index, prompt ->
                Row(
                    Modifier
                        .clip(RoundedCornerShape(50))
                        .background(colors.Surface)
                        .border(1.dp, colors.BorderSubtle, RoundedCornerShape(50))
                        .padding(horizontal = 14.dp, vertical = 7.dp)
                        .semantics { testTag = "plugin-default-prompt-$index" },
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    HarnessIcon(HarnessIconName.Plug, size = 13.dp, tint = accent)
                    HarnessText(
                        pluginTitle,
                        color = accent,
                        style = MaterialTheme.typography.bodySmall.copy(
                            fontSize = 13.sp,
                            lineHeight = 18.sp,
                            fontWeight = FontWeight.Medium,
                        ),
                        maxLines = 1,
                    )
                    HarnessText(
                        prompt,
                        color = colors.Text,
                        style = MaterialTheme.typography.bodySmall.copy(fontSize = 13.sp, lineHeight = 18.sp),
                        maxLines = 1,
                    )
                    HarnessIcon(HarnessIconName.ArrowRight, size = 13.dp, tint = colors.TextMuted)
                }
            }
        }
    }
}

@Composable
internal fun PluginIconTile(
    size: Dp,
    cornerRadius: Dp,
    iconSize: Dp,
    brandColorHex: String? = null,
) {
    val colors = HarnessTokens.Colors
    val shape = RoundedCornerShape(cornerRadius)
    val brandAccent = parseBrandColor(brandColorHex)
    Box(
        Modifier
            .size(size)
            .clip(shape)
            .background(brandAccent?.copy(alpha = 0.14f) ?: colors.Surface)
            .border(1.dp, brandAccent?.copy(alpha = 0.25f) ?: colors.BorderSubtle, shape),
        contentAlignment = Alignment.Center,
    ) {
        HarnessIcon(
            HarnessIconName.Plug,
            size = iconSize,
            tint = brandAccent ?: colors.TextSecondary,
        )
    }
}

@Composable
private fun PluginStatusBadge(state: PluginEnabledState) {
    val colors = HarnessTokens.Colors
    val isEnabled = state == PluginEnabledState.Enabled
    val pillBg = if (isEnabled) colors.Text.copy(alpha = 0.06f) else Color.Transparent
    val textColor = if (isEnabled) colors.Text else colors.TextMuted
    Box(
        Modifier
            .clip(RoundedCornerShape(50))
            .background(pillBg)
            .padding(horizontal = 8.dp, vertical = 3.dp),
        contentAlignment = Alignment.Center,
    ) {
        HarnessText(
            enabledLabel(state),
            color = textColor,
            style = MaterialTheme.typography.labelSmall.copy(fontSize = 12.sp, lineHeight = 16.sp),
            maxLines = 1,
        )
    }
}

@Composable
private fun PluginBreadcrumbBack(label: String, onClick: () -> Unit) {
    val interactions = remember { MutableInteractionSource() }
    val hovered by interactions.collectIsHoveredAsState()
    val focused by interactions.collectIsFocusedAsState()
    val colors = HarnessTokens.Colors
    val tint = if (hovered || focused) colors.Text else colors.TextMuted
    Row(
        modifier = Modifier
            .hoverable(interactions)
            .clickable(interactionSource = interactions, indication = null, role = Role.Button, onClick = onClick)
            .semantics { testTag = "plugin-detail-back" },
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        HarnessText(
            label,
            color = tint,
            style = MaterialTheme.typography.bodySmall.copy(fontSize = 13.sp, lineHeight = 18.sp),
            maxLines = 1,
        )
    }
}

@Composable
private fun PluginDetailSectionHeader(title: String, count: Int?) {
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            HarnessText(
                title,
                style = MaterialTheme.typography.titleMedium.copy(
                    fontSize = 16.sp,
                    lineHeight = 24.sp,
                    fontWeight = FontWeight.Medium,
                ),
                color = HarnessTokens.Colors.Text,
            )
            if (count != null) {
                HarnessText(
                    "$count",
                    style = MaterialTheme.typography.bodyMedium.copy(fontSize = 14.sp, lineHeight = 20.sp),
                    color = HarnessTokens.Colors.TextMuted,
                )
            }
        }
        HorizontalDivider(color = HarnessTokens.Colors.BorderSubtle)
    }
}

@Composable
private fun PluginDetailMutedNote(text: String) {
    HarnessText(
        text,
        Modifier.padding(top = 8.dp),
        color = HarnessTokens.Colors.TextMuted,
        style = MaterialTheme.typography.bodyMedium.copy(fontSize = 14.sp, lineHeight = 20.sp),
    )
}

@Composable
private fun PluginInfoTableRow(label: String, value: String, tag: String) {
    Row(
        Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(16.dp),
        verticalAlignment = Alignment.Top,
    ) {
        HarnessText(
            label,
            Modifier.width(132.dp),
            color = HarnessTokens.Colors.TextMuted,
            style = MaterialTheme.typography.bodyMedium.copy(fontSize = 14.sp, lineHeight = 20.sp),
            maxLines = 1,
        )
        Box(Modifier.weight(1f)) {
            PluginSelectableValue(value, tag)
        }
    }
}

@Composable
private fun PluginField(label: String, value: String, tag: String) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        HarnessText(
            label,
            color = HarnessTokens.Colors.TextMuted,
            style = MaterialTheme.typography.bodySmall.copy(fontSize = 13.sp, lineHeight = 18.sp),
        )
        PluginSelectableValue(value, tag)
    }
}

/** Bounded readers keep arbitrarily long values selectable without growing a LazyColumn item forever. */
@Composable
private fun PluginSelectableValue(value: String, tag: String, title: Boolean = false) {
    SelectionContainer {
        Box(
            Modifier.fillMaxWidth().heightIn(max = if (title) 112.dp else 160.dp)
                .verticalScroll(rememberScrollState()).semantics { testTag = tag + "-reader" },
        ) {
            HarnessText(
                value,
                Modifier.fillMaxWidth().semantics { testTag = tag },
                style = if (title) {
                    MaterialTheme.typography.headlineSmall.copy(
                        fontSize = 20.sp,
                        lineHeight = 27.sp,
                        fontWeight = FontWeight.Medium,
                    )
                } else {
                    MaterialTheme.typography.bodyMedium.copy(fontSize = 14.sp, lineHeight = 20.sp)
                },
            )
        }
    }
}

@Composable
private fun PluginResourceRow(
    name: String,
    description: String?,
    tag: String,
    scope: PluginScope?,
    icon: HarnessIconName = HarnessIconName.Section,
) {
    var expanded by remember(scope, name, description) { mutableStateOf(false) }
    val colors = HarnessTokens.Colors
    Row(
        Modifier.fillMaxWidth().padding(vertical = 6.dp).semantics { testTag = tag },
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.Top,
    ) {
        Box(
            Modifier.padding(top = 2.dp).size(20.dp),
            contentAlignment = Alignment.Center,
        ) {
            HarnessIcon(icon, size = 16.dp, tint = colors.TextSecondary)
        }
        Column(
            Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            SelectionContainer {
                HarnessText(
                    name,
                    Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).semantics { testTag = tag + "-name" },
                    style = MaterialTheme.typography.bodyMedium.copy(
                        fontSize = 14.sp,
                        lineHeight = 20.sp,
                        fontWeight = FontWeight.Medium,
                    ),
                    color = colors.Text,
                    maxLines = 1,
                )
            }
            if (description != null) {
                Row(
                    Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    HarnessText(
                        if (expanded) "完整说明（可选择并复制）" else description,
                        Modifier.weight(1f),
                        color = colors.TextMuted,
                        style = MaterialTheme.typography.bodySmall.copy(fontSize = 13.sp, lineHeight = 19.sp),
                        maxLines = 1,
                    )
                    PluginInlineTextButton(
                        text = if (expanded) "收起说明" else "展开完整说明",
                        testTag = tag + "-expand",
                        onClick = { expanded = !expanded },
                    )
                }
                if (expanded) PluginSelectableValue(description, tag + "-description")
            }
        }
    }
}

private fun capabilityLabel(kind: PluginCapabilityKind): String = when (kind) {
    PluginCapabilityKind.McpServer -> "MCP 服务器"
    PluginCapabilityKind.Hook -> "钩子"
    PluginCapabilityKind.Script -> "脚本"
}

/**
 * Maps the parser's internal declaration descriptors (`"apps (unsupported)"`, …) to user-facing
 * Chinese. Any value the page does not recognise passes through unchanged so nothing is hidden.
 */
private fun unsupportedAssetLabel(descriptor: String): String = when (descriptor) {
    "apps (unsupported)" -> "Apps 不可用"
    "MCP (unsupported)" -> "MCP 不可用"
    "hooks (unsupported)" -> "Hooks 不可用"
    "scripts (unsupported)" -> "Scripts 不可用"
    "skill attachments (unsupported)" -> "技能附件不可用"
    "other capabilities (unsupported)" -> "其他能力不可用"
    else -> descriptor
}

@Composable
internal fun PluginCenteredStatus(
    title: String,
    description: String? = null,
    mutedTitle: Boolean = false,
    containerTag: String? = null,
    action: (@Composable () -> Unit)? = null,
) {
    val colors = HarnessTokens.Colors
    Box(
        Modifier.fillMaxWidth()
            .then(if (containerTag != null) Modifier.semantics { testTag = containerTag } else Modifier)
            .padding(horizontal = 12.dp, vertical = 24.dp),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            Modifier.widthIn(max = 576.dp).fillMaxWidth(),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                HarnessText(
                    title,
                    style = MaterialTheme.typography.titleMedium.copy(
                        fontSize = 16.sp,
                        lineHeight = 24.sp,
                        fontWeight = FontWeight.Medium,
                        textAlign = TextAlign.Center,
                    ),
                    color = if (mutedTitle) colors.TextMuted else colors.Text,
                )
                description?.let {
                    HarnessText(
                        it,
                        style = MaterialTheme.typography.bodyMedium.copy(
                            fontSize = 14.sp,
                            lineHeight = 20.sp,
                            textAlign = TextAlign.Center,
                        ),
                        color = colors.TextMuted,
                    )
                }
            }
            action?.invoke()
        }
    }
}

@Composable
private fun PluginReadFeedback(
    state: PluginLoadState<*>,
    onRetry: (() -> Unit)?,
    errorTitle: String = "无法加载插件",
) {
    when (state) {
        PluginLoadState.NotLoaded -> PluginCenteredStatus("插件尚未加载", mutedTitle = true)
        PluginLoadState.Loading -> PluginCenteredStatus("正在读取插件信息…", mutedTitle = true)
        is PluginLoadState.Error -> PluginCenteredStatus(
            title = errorTitle,
            description = state.error.message,
            containerTag = "error-state",
            action = onRetry?.let { retry ->
                {
                    PluginPillButton(
                        text = "重试",
                        onClick = retry,
                        style = PluginPillButtonStyle.Secondary,
                        testTag = "plugins-retry",
                    )
                }
            },
        )
        is PluginLoadState.Unavailable -> PluginCenteredStatus("插件服务不可用", description = state.reason.message)
        is PluginLoadState.AuthRequired -> PluginCenteredStatus("插件服务需要身份验证", description = state.message)
        is PluginLoadState.UnsupportedHost -> PluginCenteredStatus("当前主机不支持插件管理", description = state.message)
        is PluginLoadState.Success -> Unit
    }
}

@Composable
private fun PluginManagementControls(
    state: InstalledPluginsState,
    plugin: InstalledPlugin,
    onAction: (InstalledPluginsAction) -> Unit,
) {
    var menuOpen by remember(plugin.id) { mutableStateOf(false) }
    val enabling = plugin.enabled != PluginEnabledState.Enabled
    Box {
        PluginCardActionButton(
            icon = HarnessIconName.More,
            accessibilityLabel = "更多操作",
            active = menuOpen,
            enabled = state.canManageDetail,
            testTag = "plugin-detail-more",
            onClick = { menuOpen = true },
        )
        PluginCodexOverflowMenu(
            expanded = menuOpen,
            onDismissRequest = { menuOpen = false },
        ) {
            PluginOverflowMenuItem(
                text = "移除登记",
                icon = HarnessIconName.Trash,
                enabled = state.canManageDetail,
                danger = true,
                testTag = "plugin-remove-registration",
                onClick = {
                    menuOpen = false
                    onAction(InstalledPluginsAction.RequestRemove(plugin.id))
                },
            )
        }
    }
    if (state.hasLocalUpdateAdapter) {
        PluginPillButton(
            text = "从源目录更新",
            onClick = { onAction(InstalledPluginsAction.UpdateLocal(plugin.id)) },
            style = PluginPillButtonStyle.Secondary,
            enabled = state.canUpdateLocal,
            testTag = "plugin-update-local",
        )
    }
    PluginPillButton(
        text = if (enabling) "启用" else "停用",
        onClick = { onAction(InstalledPluginsAction.SetEnabled(plugin.id, enabling)) },
        style = if (enabling) PluginPillButtonStyle.Primary else PluginPillButtonStyle.Secondary,
        enabled = state.canManageDetail && plugin.enabled != PluginEnabledState.Unknown,
        testTag = "plugin-set-enabled",
    )
}

@Composable
public fun PluginManagementFeedback(state: InstalledPluginsState) {
    val toast = LocalHarnessToastState.current
    LaunchedEffect(state.scope, state.mutationReceipt, state.managementNotice, state.mutationError) {
        state.mutationError?.let { toast?.show(it, isError = true) }
        if (state.mutationReceipt != null) state.managementNotice?.let { toast?.show(it) }
    }
    val refreshFailed = state.mutationReceipt != null &&
        (state.list is PluginLoadState.Error || state.detail is PluginLoadState.Error || state.revision is PluginLoadState.Error)
    LaunchedEffect(state.scope, state.mutationReceipt, refreshFailed) {
        if (refreshFailed) toast?.show("保存已完成，但插件信息未能刷新。请刷新重试。", isError = true)
    }
}

@Composable
private fun PluginManagementReadFeedback(state: InstalledPluginsState) {
    if (state.hasManagementAdapter && state.list is PluginLoadState.Success && state.revision is PluginLoadState.Error) {
        PluginReadFeedback(state.revision, onRetry = null)
    }
}

@Composable
private fun PluginManagementDialogs(state: InstalledPluginsState, onAction: (InstalledPluginsAction) -> Unit) {
    val cancel = { onAction(InstalledPluginsAction.CancelManagementDialog) }
    if (state.removeConfirmation != null) {
        PluginCodexModal(
            title = "移除登记",
            width = 420.dp,
            onDismiss = cancel,
            closeEnabled = !state.mutationBusy,
        ) {
            Column(
                Modifier.fillMaxWidth().heightIn(max = 320.dp).verticalScroll(rememberScrollState())
                    .semantics { testTag = "plugin-remove-body" },
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                HarnessText(
                    "移除此插件的 Harness 登记？源目录和源文件都会保留。",
                    style = MaterialTheme.typography.bodyMedium.copy(fontSize = 14.sp, lineHeight = 20.sp),
                    color = HarnessTokens.Colors.TextMuted,
                )
                PluginField("插件", state.removeConfirmation.name, "plugin-remove-name")
                state.removeConfirmation.source?.let { PluginField("来源", it, "plugin-remove-source") }
                if (state.mutationRequiresRefresh) {
                    PluginPillButton(
                        text = "刷新插件信息",
                        onClick = { onAction(InstalledPluginsAction.Refresh) },
                        style = PluginPillButtonStyle.Secondary,
                        enabled = state.canRefresh,
                        testTag = "plugin-remove-refresh",
                    )
                }
            }
            FlowRow(
                Modifier.fillMaxWidth().semantics { testTag = "plugin-remove-actions" },
                horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                PluginDialogButton(
                    text = "取消",
                    style = PluginDialogButtonStyle.Ghost,
                    enabled = !state.mutationBusy,
                    testTag = "plugin-remove-cancel",
                    onClick = cancel,
                )
                PluginDialogButton(
                    text = "移除登记",
                    style = PluginDialogButtonStyle.DangerSoft,
                    enabled = state.canManage && (state.selectedId == null || state.canManageDetail),
                    testTag = "plugin-remove-confirm",
                    onClick = { onAction(InstalledPluginsAction.RemoveRegistration) },
                )
            }
        }
    }
}

@Composable
internal fun PluginToolbarSearchField(
    value: String,
    onValueChange: (String) -> Unit,
    placeholder: String,
    accessibilityLabel: String,
    enabled: Boolean,
    testTag: String,
    modifier: Modifier = Modifier,
) {
    val focusRequester = remember { FocusRequester() }
    var focused by remember { mutableStateOf(false) }
    val colors = HarnessTokens.Colors
    val shape = RoundedCornerShape(50)
    val borderColor = when {
        !enabled -> colors.BorderSubtle
        focused -> colors.BorderFocused
        else -> colors.Border
    }
    Row(
        modifier = modifier
            .height(32.dp)
            .clip(shape)
            .border(1.dp, borderColor, shape)
            .padding(horizontal = 12.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        HarnessIcon(
            name = HarnessIconName.Search,
            tint = if (enabled) colors.TextSecondary else colors.TextDisabled,
            size = 16.dp,
        )
        BasicTextField(
            value = value,
            onValueChange = onValueChange,
            modifier = Modifier
                .weight(1f)
                .focusRequester(focusRequester)
                .onFocusChanged { focused = it.isFocused }
                .semantics {
                    contentDescription = accessibilityLabel
                    this.testTag = testTag
                    if (!enabled) disabled()
                },
            enabled = enabled,
            singleLine = true,
            maxLines = 1,
            textStyle = MaterialTheme.typography.bodyMedium.copy(
                fontSize = 13.sp,
                lineHeight = 20.sp,
                color = if (enabled) colors.Text else colors.TextDisabled,
            ),
            cursorBrush = SolidColor(colors.Accent),
            decorationBox = { innerTextField ->
                Box(contentAlignment = Alignment.CenterStart) {
                    if (value.isEmpty()) {
                        HarnessText(
                            text = placeholder,
                            color = if (enabled) colors.TextMuted else colors.TextDisabled,
                            style = MaterialTheme.typography.bodyMedium.copy(fontSize = 13.sp, lineHeight = 20.sp),
                            maxLines = 1,
                            overflow = TextOverflow.Clip,
                        )
                    }
                    innerTextField()
                }
            },
        )
        if (value.isNotEmpty() && enabled) {
            val clearInteractions = remember { MutableInteractionSource() }
            val clearHovered by clearInteractions.collectIsHoveredAsState()
            Box(
                modifier = Modifier
                    .size(16.dp)
                    .hoverable(clearInteractions)
                    .clickable(
                        interactionSource = clearInteractions,
                        indication = null,
                        role = Role.Button,
                        onClick = {
                            onValueChange("")
                            focusRequester.requestFocus()
                        },
                    )
                    .semantics {
                        contentDescription = "清除搜索"
                        this.testTag = "$testTag:clear"
                    },
                contentAlignment = Alignment.Center,
            ) {
                HarnessIcon(
                    name = HarnessIconName.CloseCircleFilled,
                    tint = if (clearHovered) colors.Text else colors.TextSecondary,
                    size = 16.dp,
                )
            }
        }
    }
}

@Composable
internal fun PluginToolbarIconButton(
    icon: HarnessIconName,
    accessibilityLabel: String,
    enabled: Boolean,
    testTag: String,
    onClick: () -> Unit,
) {
    val interactions = remember { MutableInteractionSource() }
    val hovered by interactions.collectIsHoveredAsState()
    val focused by interactions.collectIsFocusedAsState()
    val colors = HarnessTokens.Colors
    val background = if (hovered && enabled) colors.HoverBackground else Color.Transparent
    val tint = when {
        !enabled -> colors.TextDisabled
        hovered || focused -> colors.Text
        else -> colors.TextMuted
    }
    Box(
        modifier = Modifier
            .size(32.dp)
            .clip(CircleShape)
            .background(background)
            .border(1.dp, if (focused) colors.BorderFocused else Color.Transparent, CircleShape)
            .hoverable(interactions)
            .clickable(interactionSource = interactions, indication = null, enabled = enabled, role = Role.Button, onClick = onClick)
            .semantics {
                contentDescription = accessibilityLabel
                this.testTag = testTag
                if (!enabled) disabled()
            },
        contentAlignment = Alignment.Center,
    ) {
        HarnessIcon(icon, size = 16.dp, tint = tint)
    }
}

@Composable
private fun PluginFilterChip(
    text: String,
    selected: Boolean,
    enabled: Boolean,
    testTag: String,
    onClick: () -> Unit,
) {
    val interactions = remember { MutableInteractionSource() }
    val hovered by interactions.collectIsHoveredAsState()
    val focused by interactions.collectIsFocusedAsState()
    val colors = HarnessTokens.Colors
    val shape = RoundedCornerShape(50)
    val background = when {
        !enabled -> colors.Text.copy(alpha = 0.03f)
        selected -> colors.Text.copy(alpha = 0.08f)
        hovered -> colors.Text.copy(alpha = 0.055f)
        else -> colors.Text.copy(alpha = 0.04f)
    }
    val foreground = when {
        !enabled -> colors.TextDisabled
        selected -> colors.Text
        else -> colors.TextSecondary
    }
    Row(
        modifier = Modifier
            .height(34.dp)
            .clip(shape)
            .background(background)
            .border(1.dp, if (focused) colors.BorderFocused else Color.Transparent, shape)
            .hoverable(interactions)
            .clickable(interactionSource = interactions, indication = null, enabled = enabled, role = Role.Button, onClick = onClick)
            .semantics {
                this.testTag = testTag
                this.selected = selected
                if (!enabled) disabled()
            }
            .padding(horizontal = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center,
    ) {
        HarnessText(
            text = text,
            color = foreground,
            style = MaterialTheme.typography.bodyMedium.copy(
                fontSize = 13.sp,
                lineHeight = 18.sp,
                fontWeight = FontWeight.Medium,
            ),
            maxLines = 1,
        )
    }
}

@Composable
private fun PluginInlineTextButton(text: String, testTag: String, onClick: () -> Unit) {
    val interactions = remember { MutableInteractionSource() }
    val hovered by interactions.collectIsHoveredAsState()
    val colors = HarnessTokens.Colors
    Box(
        modifier = Modifier
            .hoverable(interactions)
            .clickable(interactionSource = interactions, indication = null, role = Role.Button, onClick = onClick)
            .semantics { this.testTag = testTag },
        contentAlignment = Alignment.Center,
    ) {
        HarnessText(
            text = text,
            color = if (hovered) colors.Text else colors.TextMuted,
            style = MaterialTheme.typography.bodySmall.copy(fontSize = 12.sp, lineHeight = 18.sp),
            maxLines = 1,
        )
    }
}

internal enum class PluginPillButtonStyle { Primary, Secondary, DangerSoft }

@Composable
internal fun PluginPillButton(
    text: String,
    onClick: () -> Unit,
    style: PluginPillButtonStyle,
    enabled: Boolean = true,
    leadingIcon: HarnessIconName? = null,
    testTag: String,
) {
    val interactions = remember { MutableInteractionSource() }
    val hovered by interactions.collectIsHoveredAsState()
    val focused by interactions.collectIsFocusedAsState()
    val colors = HarnessTokens.Colors
    val shape = RoundedCornerShape(50)
    val background = when (style) {
        PluginPillButtonStyle.Primary -> when {
            !enabled -> colors.SurfaceSecondary
            hovered -> colors.TextSecondary
            else -> colors.Text
        }
        PluginPillButtonStyle.Secondary -> when {
            !enabled -> colors.Text.copy(alpha = 0.03f)
            hovered -> colors.Text.copy(alpha = 0.10f)
            else -> colors.Text.copy(alpha = 0.05f)
        }
        PluginPillButtonStyle.DangerSoft -> when {
            !enabled -> colors.Danger.copy(alpha = 0.08f)
            hovered -> colors.Danger.copy(alpha = 0.22f)
            else -> colors.Danger.copy(alpha = 0.14f)
        }
    }
    val foreground = when (style) {
        PluginPillButtonStyle.Primary -> if (enabled) colors.SurfaceCanvas else colors.TextDisabled
        PluginPillButtonStyle.Secondary -> if (enabled) colors.Text else colors.TextDisabled
        PluginPillButtonStyle.DangerSoft -> if (enabled) colors.Danger else colors.Danger.copy(alpha = 0.45f)
    }
    Row(
        modifier = Modifier
            .height(32.dp)
            .clip(shape)
            .background(background)
            .border(1.dp, if (focused) colors.BorderFocused else Color.Transparent, shape)
            .hoverable(interactions)
            .clickable(interactionSource = interactions, indication = null, enabled = enabled, role = Role.Button, onClick = onClick)
            .semantics {
                this.testTag = testTag
                if (!enabled) disabled()
            }
            .padding(horizontal = 14.dp),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (leadingIcon != null) {
            HarnessIcon(leadingIcon, size = 14.dp, tint = foreground)
        }
        HarnessText(
            text = text,
            color = foreground,
            style = MaterialTheme.typography.bodyMedium.copy(
                fontSize = 13.sp,
                lineHeight = 18.sp,
                fontWeight = FontWeight.Medium,
            ),
            maxLines = 1,
        )
    }
}

@Composable
internal fun PluginCodexModal(
    title: String,
    width: Dp,
    onDismiss: () -> Unit,
    closeEnabled: Boolean,
    content: @Composable () -> Unit,
) {
    val colors = HarnessTokens.Colors
    Dialog(
        onDismissRequest = { if (closeEnabled) onDismiss() },
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Surface(
            modifier = Modifier.widthIn(max = width).fillMaxWidth().padding(16.dp),
            shape = RoundedCornerShape(16.dp),
            color = colors.Surface,
            border = BorderStroke(1.dp, colors.Border),
            shadowElevation = 12.dp,
        ) {
            Column(
                Modifier.fillMaxWidth().padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                Row(
                    Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    HarnessText(
                        title,
                        Modifier.weight(1f),
                        style = MaterialTheme.typography.titleMedium.copy(
                            fontSize = 16.sp,
                            lineHeight = 24.sp,
                            fontWeight = FontWeight.Medium,
                        ),
                        color = colors.Text,
                    )
                    val closeInteractions = remember { MutableInteractionSource() }
                    val closeHovered by closeInteractions.collectIsHoveredAsState()
                    Box(
                        modifier = Modifier
                            .size(28.dp)
                            .clip(RoundedCornerShape(8.dp))
                            .background(if (closeHovered && closeEnabled) colors.HoverBackground else Color.Transparent)
                            .hoverable(closeInteractions)
                            .clickable(
                                interactionSource = closeInteractions,
                                indication = null,
                                enabled = closeEnabled,
                                role = Role.Button,
                                onClick = onDismiss,
                            )
                            .semantics { contentDescription = "关闭" },
                        contentAlignment = Alignment.Center,
                    ) {
                        HarnessIcon(HarnessIconName.Close, size = 14.dp, tint = colors.TextMuted)
                    }
                }
                content()
            }
        }
    }
}

@Composable
internal fun PluginDialogTextField(
    value: String,
    onValueChange: (String) -> Unit,
    placeholder: String,
    enabled: Boolean,
    isError: Boolean,
    testTag: String,
) {
    var focused by remember { mutableStateOf(false) }
    val colors = HarnessTokens.Colors
    val shape = RoundedCornerShape(10.dp)
    val borderColor = when {
        isError -> colors.Danger
        focused -> colors.BorderFocused
        else -> colors.Border
    }
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .defaultMinSize(minHeight = 36.dp)
            .clip(shape)
            .background(colors.SurfaceCanvas)
            .border(1.dp, borderColor, shape)
            .padding(horizontal = 12.dp, vertical = 8.dp),
        contentAlignment = Alignment.CenterStart,
    ) {
        BasicTextField(
            value = value,
            onValueChange = onValueChange,
            modifier = Modifier
                .fillMaxWidth()
                .onFocusChanged { focused = it.isFocused }
                .semantics {
                    this.testTag = testTag
                    if (!enabled) disabled()
                },
            enabled = enabled,
            singleLine = true,
            maxLines = 1,
            textStyle = MaterialTheme.typography.bodyMedium.copy(
                fontSize = 14.sp,
                lineHeight = 20.sp,
                color = if (enabled) colors.Text else colors.TextDisabled,
            ),
            cursorBrush = SolidColor(colors.Accent),
            decorationBox = { innerTextField ->
                Box(contentAlignment = Alignment.CenterStart) {
                    if (value.isEmpty()) {
                        HarnessText(
                            placeholder,
                            color = colors.TextMuted,
                            style = MaterialTheme.typography.bodyMedium.copy(fontSize = 14.sp, lineHeight = 20.sp),
                            maxLines = 1,
                        )
                    }
                    innerTextField()
                }
            },
        )
    }
}

internal enum class PluginDialogButtonStyle { Primary, Ghost, DangerSoft }

@Composable
internal fun PluginDialogButton(
    text: String,
    style: PluginDialogButtonStyle,
    enabled: Boolean,
    testTag: String,
    onClick: () -> Unit,
) {
    val interactions = remember { MutableInteractionSource() }
    val hovered by interactions.collectIsHoveredAsState()
    val focused by interactions.collectIsFocusedAsState()
    val colors = HarnessTokens.Colors
    val shape = RoundedCornerShape(10.dp)
    val background = when (style) {
        PluginDialogButtonStyle.Primary -> when {
            !enabled -> colors.SurfaceSecondary
            hovered -> colors.TextSecondary
            else -> colors.Text
        }
        PluginDialogButtonStyle.Ghost -> if (hovered && enabled) colors.HoverBackground else Color.Transparent
        PluginDialogButtonStyle.DangerSoft -> when {
            !enabled -> colors.Danger.copy(alpha = 0.08f)
            hovered -> colors.Danger.copy(alpha = 0.24f)
            else -> colors.Danger.copy(alpha = 0.16f)
        }
    }
    val foreground = when (style) {
        PluginDialogButtonStyle.Primary -> if (enabled) colors.SurfaceCanvas else colors.TextDisabled
        PluginDialogButtonStyle.Ghost -> if (enabled) colors.TextMuted else colors.TextDisabled
        PluginDialogButtonStyle.DangerSoft -> if (enabled) colors.Danger else colors.Danger.copy(alpha = 0.45f)
    }
    Row(
        modifier = Modifier
            .height(32.dp)
            .clip(shape)
            .background(background)
            .border(1.dp, if (focused) colors.BorderFocused else Color.Transparent, shape)
            .hoverable(interactions)
            .clickable(interactionSource = interactions, indication = null, enabled = enabled, role = Role.Button, onClick = onClick)
            .semantics {
                this.testTag = testTag
                if (!enabled) disabled()
            }
            .padding(horizontal = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center,
    ) {
        HarnessText(
            text = text,
            color = foreground,
            style = MaterialTheme.typography.bodyMedium.copy(
                fontSize = 14.sp,
                lineHeight = 18.sp,
                fontWeight = FontWeight.Medium,
            ),
            maxLines = 1,
        )
    }
}

private fun enabledLabel(state: PluginEnabledState): String = when (state) {
    PluginEnabledState.Enabled -> "已启用"
    PluginEnabledState.Disabled -> "已停用"
    PluginEnabledState.Unknown -> "状态未知"
}
