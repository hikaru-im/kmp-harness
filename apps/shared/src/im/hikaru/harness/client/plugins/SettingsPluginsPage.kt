@file:OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)

package im.hikaru.harness.client.plugins

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.disabled
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.DpOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import im.hikaru.contracts.harness.mcp.McpAuthStatus
import im.hikaru.contracts.harness.mcp.McpServerInfo
import im.hikaru.harness.ui.foundation.HarnessIcon
import im.hikaru.harness.ui.foundation.HarnessIconName
import im.hikaru.harness.ui.foundation.HarnessSwitch
import im.hikaru.harness.ui.foundation.HarnessText
import im.hikaru.harness.ui.foundation.HarnessTokens

private enum class SettingsPluginsTab { Plugins, Mcp, Skills }

/**
 * Codex-aligned `设置 → 插件` (`/settings/plugins-settings`) management surface:
 * - Header: `插件` + `管理插件、技能和 MCP`, trailing `浏览目录` + `添加 ⌄` dropdown.
 * - Segmented tabs: `插件 N` (auto-hidden when 0 installed plugins, matching Codex) | `MCP N` | `技能 N`,
 *   paired with a right-aligned tab-aware search bar (`搜索插件` / `搜索 MCP 服务器` / `搜索技能`).
 * - `插件` tab: installed plugin rows with `40dp` icon, toggle switch, and chevron to detail.
 * - `MCP` tab: hairline-divided server rows (`⚙` + switch + OAuth auth) and Codex inline edit sub-view.
 * - `技能` tab: installed skill rows (`40dp` circular cube icon, title, description, scope label, `···`, toggle switch).
 */
@Composable
public fun SettingsPluginsPage(
    pluginsState: InstalledPluginsState,
    onPluginAction: (InstalledPluginsAction) -> Unit,
    mcpState: McpManagementState,
    mcpController: McpManagementController,
    onBrowseDirectory: () -> Unit,
    externalUrlAvailable: Boolean = false,
    skillsState: SkillsState = SkillsState(),
    onSkillToggleEnabled: (SkillId, Boolean) -> Unit = { _, _ -> },
    onSkillOpenDetail: (SkillId) -> Unit = {},
    onSkillCloseDetail: () -> Unit = {},
    onSkillRemove: (SkillId) -> Unit = {},
    onTrySkill: ((SkillEntry) -> Unit)? = null,
    initialTab: String? = null,
    modifier: Modifier = Modifier,
) {
    val installedPlugins = (pluginsState.list as? PluginLoadState.Success)?.value.orEmpty()
    val hasInstalledPlugins = installedPlugins.isNotEmpty()
    var activeTab by remember(pluginsState.scope, initialTab) {
        mutableStateOf(
            when (initialTab?.lowercase()) {
                "skills" -> SettingsPluginsTab.Skills
                "mcp" -> SettingsPluginsTab.Mcp
                "plugins" -> if (hasInstalledPlugins) SettingsPluginsTab.Plugins else SettingsPluginsTab.Mcp
                else -> if (hasInstalledPlugins) SettingsPluginsTab.Plugins else SettingsPluginsTab.Mcp
            }
        )
    }
    LaunchedEffect(hasInstalledPlugins) {
        if (!hasInstalledPlugins && activeTab == SettingsPluginsTab.Plugins) {
            activeTab = SettingsPluginsTab.Mcp
        } else if (
            initialTab == null &&
            hasInstalledPlugins &&
            !mcpState.editorVisible &&
            activeTab == SettingsPluginsTab.Mcp &&
            mcpState.servers.isEmpty()
        ) {
            activeTab = SettingsPluginsTab.Plugins
        }
    }
    var searchQuery by remember(activeTab, pluginsState.scope) { mutableStateOf("") }
    var addMenuOpen by remember { mutableStateOf(false) }

    BoxWithConstraints(
        modifier = modifier
            .fillMaxSize()
            .semantics { testTag = "settings-plugins-page" },
    ) {
        val narrowContent = maxWidth < HarnessTokens.Control.SettingsContentMaxWidth
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(
                    top = HarnessTokens.Control.SettingsPageTopPadding,
                    bottom = HarnessTokens.Spacing.Seven,
                )
                .then(if (narrowContent) Modifier.padding(horizontal = 16.dp) else Modifier),
            verticalArrangement = Arrangement.spacedBy(20.dp),
        ) {
        // Header row matching Codex `/settings/plugins-settings`
        Row(
            Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                HarnessText(
                    "插件",
                    style = MaterialTheme.typography.headlineSmall.copy(
                        fontSize = 28.sp,
                        lineHeight = 32.sp,
                        fontWeight = FontWeight.Medium,
                    ),
                    color = HarnessTokens.Colors.Text,
                    maxLines = 1,
                )
                HarnessText(
                    "管理插件、技能和 MCP",
                    style = MaterialTheme.typography.bodyMedium.copy(fontSize = 14.sp, lineHeight = 20.sp),
                    color = HarnessTokens.Colors.TextMuted,
                )
            }
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                SettingsOutlinePillButton(
                    text = "浏览目录",
                    testTag = "settings-plugins-browse",
                    onClick = onBrowseDirectory,
                )
                Box {
                    PluginAddDropdownButton(
                        height = 28.dp,
                        enabled = true,
                        expanded = addMenuOpen,
                        testTag = "settings-plugins-add-menu",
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
                            testTag = "settings-plugins-add-create",
                            onClick = { addMenuOpen = false },
                        )
                        PluginOverflowMenuItem(
                            text = "添加插件市场",
                            icon = HarnessIconName.Plus,
                            enabled = pluginsState.hasMarketplaceAdapter,
                            testTag = "settings-plugins-add-marketplace",
                            onClick = { addMenuOpen = false },
                        )
                        PluginOverflowMenuItem(
                            text = "添加 MCP 服务器",
                            icon = HarnessIconName.Mcp,
                            enabled = mcpState.canAdd,
                            testTag = "settings-plugins-add-mcp",
                            onClick = {
                                addMenuOpen = false
                                activeTab = SettingsPluginsTab.Mcp
                                mcpController.dispatch(McpManagementAction.BeginAdd)
                            },
                        )
                    }
                }
            }
        }

        // Segmented tabs + right-aligned dynamic search box
        Row(
            Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(
                Modifier.weight(1f),
                horizontalArrangement = Arrangement.spacedBy(4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (hasInstalledPlugins) {
                    SettingsSegmentedTab(
                        label = "插件",
                        count = installedPlugins.size,
                        selected = activeTab == SettingsPluginsTab.Plugins,
                        testTag = "settings-plugins-tab-plugins",
                        onClick = {
                            if (mcpState.editorVisible) mcpController.dispatch(McpManagementAction.DismissEditor)
                            activeTab = SettingsPluginsTab.Plugins
                        },
                    )
                }
                SettingsSegmentedTab(
                    label = "MCP",
                    count = mcpState.servers.size,
                    selected = activeTab == SettingsPluginsTab.Mcp,
                    testTag = "settings-plugins-tab-mcp",
                    onClick = { activeTab = SettingsPluginsTab.Mcp },
                )
                SettingsSegmentedTab(
                    label = "技能",
                    count = skillsState.skills.size,
                    selected = activeTab == SettingsPluginsTab.Skills,
                    testTag = "settings-plugins-tab-skills",
                    onClick = {
                        if (mcpState.editorVisible) mcpController.dispatch(McpManagementAction.DismissEditor)
                        activeTab = SettingsPluginsTab.Skills
                    },
                )
            }
            SettingsTabSearchField(
                value = searchQuery,
                onValueChange = { searchQuery = it },
                placeholder = when (activeTab) {
                    SettingsPluginsTab.Plugins -> "搜索插件"
                    SettingsPluginsTab.Mcp -> "搜索 MCP 服务器"
                    SettingsPluginsTab.Skills -> "搜索技能"
                },
                testTag = "settings-plugins-search",
                modifier = Modifier.width(220.dp),
            )
        }

        // Active tab body
        when (activeTab) {
            SettingsPluginsTab.Plugins -> SettingsInstalledPluginsTab(
                state = pluginsState,
                installedPlugins = installedPlugins,
                query = searchQuery,
                onAction = onPluginAction,
            )
            SettingsPluginsTab.Mcp -> SettingsMcpTab(
                state = mcpState,
                controller = mcpController,
                query = searchQuery,
                externalUrlAvailable = externalUrlAvailable,
            )
            SettingsPluginsTab.Skills -> SettingsSkillsTab(
                state = skillsState,
                query = searchQuery,
                onOpenDetail = onSkillOpenDetail,
                onToggleEnabled = onSkillToggleEnabled,
                onRemove = onSkillRemove,
            )
        }
        }
    }

    SettingsMcpRemoveDialog(mcpState, mcpController)
    skillsState.selectedSkill?.let { skill ->
        SkillDetailDialog(
            skill = skill,
            canManage = skillsState.hasSkillsAdapter && skillsState.mutatingSkillId != skill.id,
            onDismiss = onSkillCloseDetail,
            onToggleEnabled = { enabled -> onSkillToggleEnabled(skill.id, enabled) },
            onRemove = { onSkillRemove(skill.id) },
            onTrySkill = onTrySkill?.let { handler -> { handler(skill) } },
        )
    }
}

@Composable
private fun SettingsSkillsTab(
    state: SkillsState,
    query: String,
    onOpenDetail: (SkillId) -> Unit,
    onToggleEnabled: (SkillId, Boolean) -> Unit,
    onRemove: (SkillId) -> Unit,
) {
    val filtered = remember(state.skills, query) { state.filteredSkills(query) }
    Column(
        Modifier.fillMaxWidth().semantics { testTag = "settings-plugins-skills-list" },
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        if (filtered.isEmpty()) {
            PluginCenteredStatus(title = if (query.isNotBlank()) "未找到技能" else "未安装任何技能")
        } else {
            filtered.forEach { skill ->
                SettingsSkillRow(
                    skill = skill,
                    canManage = state.hasSkillsAdapter && state.mutatingSkillId != skill.id,
                    onClick = { onOpenDetail(skill.id) },
                    onToggleEnabled = { enabled -> onToggleEnabled(skill.id, enabled) },
                    onRemove = { onRemove(skill.id) },
                )
            }
        }
    }
}

@Composable
private fun SettingsSkillRow(
    skill: SkillEntry,
    canManage: Boolean,
    onClick: () -> Unit,
    onToggleEnabled: (Boolean) -> Unit,
    onRemove: () -> Unit,
) {
    val colors = HarnessTokens.Colors
    val clipboard = LocalClipboardManager.current
    val interactions = remember { MutableInteractionSource() }
    val hovered by interactions.collectIsHoveredAsState()
    var menuOpen by remember(skill.id) { mutableStateOf(false) }

    Row(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(if (hovered) colors.HoverBackground else Color.Transparent)
            .hoverable(interactions)
            .clickable(interactionSource = interactions, indication = null, role = Role.Button, onClick = onClick)
            .semantics { testTag = "settings-skill-row-${skill.id.value}" }
            .padding(horizontal = 8.dp, vertical = 10.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        SkillIconTile(
            size = 40.dp,
            cornerRadius = 20.dp,
            iconSize = 18.dp,
            brandColorHex = skill.ui?.brandColorHex,
            circular = true,
        )
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            HarnessText(
                skill.displayTitle,
                style = MaterialTheme.typography.bodyMedium.copy(
                    fontSize = 14.sp,
                    lineHeight = 20.sp,
                    fontWeight = FontWeight.Medium,
                ),
                color = colors.Text,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            HarnessText(
                skill.summaryDescription.ifBlank { skill.scope.label },
                style = MaterialTheme.typography.bodySmall.copy(fontSize = 13.sp, lineHeight = 18.sp),
                color = colors.TextMuted,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        HarnessText(
            skill.scope.label,
            style = MaterialTheme.typography.bodySmall.copy(fontSize = 13.sp, lineHeight = 18.sp),
            color = colors.TextMuted,
            maxLines = 1,
        )
        Box {
            Box(
                Modifier
                    .size(28.dp)
                    .clip(CircleShape)
                    .clickable(role = Role.Button) { menuOpen = !menuOpen }
                    .semantics {
                        testTag = "settings-skill-more-${skill.id.value}"
                        contentDescription = "更多操作"
                    },
                contentAlignment = Alignment.Center,
            ) {
                HarnessIcon(HarnessIconName.More, size = 15.dp, tint = colors.TextMuted)
            }
            PluginCodexOverflowMenu(
                expanded = menuOpen,
                onDismissRequest = { menuOpen = false },
            ) {
                PluginOverflowMenuItem(
                    text = "查看详情",
                    icon = HarnessIconName.Skill,
                    enabled = true,
                    testTag = "settings-skill-detail-${skill.id.value}",
                    onClick = {
                        menuOpen = false
                        onClick()
                    },
                )
                PluginOverflowMenuItem(
                    text = "复制 Markdown",
                    icon = HarnessIconName.Copy,
                    enabled = true,
                    testTag = "settings-skill-copy-${skill.id.value}",
                    onClick = {
                        menuOpen = false
                        clipboard.setText(
                            AnnotatedString(skill.markdownBody?.takeIf { it.isNotBlank() } ?: skill.summaryDescription)
                        )
                    },
                )
                if (skill.removable && canManage) {
                    PluginOverflowMenuItem(
                        text = "卸载",
                        icon = HarnessIconName.Trash,
                        enabled = true,
                        danger = true,
                        testTag = "settings-skill-remove-${skill.id.value}",
                        onClick = {
                            menuOpen = false
                            onRemove()
                        },
                    )
                }
            }
        }
        HarnessSwitch(
            checked = skill.enabled,
            onCheckedChange = onToggleEnabled,
            contentDescription = if (skill.enabled) "禁用技能" else "启用技能",
            enabled = canManage,
            testTag = "settings-skill-switch-${skill.id.value}",
        )
    }
}

@Composable
private fun SettingsInstalledPluginsTab(
    state: InstalledPluginsState,
    installedPlugins: List<InstalledPlugin>,
    query: String,
    onAction: (InstalledPluginsAction) -> Unit,
) {
    val trimmed = query.trim()
    val filtered = remember(installedPlugins, trimmed) {
        if (trimmed.isEmpty()) installedPlugins
        else installedPlugins.filter { plugin ->
            plugin.displayTitle.contains(trimmed, ignoreCase = true) ||
                plugin.name.contains(trimmed, ignoreCase = true) ||
                plugin.summaryDescription?.contains(trimmed, ignoreCase = true) == true
        }
    }
    Column(
        Modifier.fillMaxWidth().semantics { testTag = "settings-plugins-installed-list" },
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        if (filtered.isEmpty()) {
            PluginCenteredStatus(title = "未找到插件")
        } else {
            filtered.forEach { plugin ->
                SettingsInstalledPluginRow(
                    plugin = plugin,
                    canManage = state.hasManagementAdapter && state.canManage && plugin.enabled != PluginEnabledState.Unknown,
                    onClick = { onAction(InstalledPluginsAction.Select(plugin.id)) },
                    onToggleEnabled = { enabled -> onAction(InstalledPluginsAction.SetEnabled(plugin.id, enabled)) },
                )
            }
        }
    }
}

@Composable
private fun SettingsInstalledPluginRow(
    plugin: InstalledPlugin,
    canManage: Boolean,
    onClick: () -> Unit,
    onToggleEnabled: (Boolean) -> Unit,
) {
    val interactions = remember { MutableInteractionSource() }
    val hovered by interactions.collectIsHoveredAsState()
    val colors = HarnessTokens.Colors
    Row(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(if (hovered) colors.HoverBackground else Color.Transparent)
            .hoverable(interactions)
            .clickable(interactionSource = interactions, indication = null, role = Role.Button, onClick = onClick)
            .semantics { testTag = "settings-plugin-row-${plugin.id.value}" }
            .padding(horizontal = 8.dp, vertical = 10.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        PluginIconTile(
            size = 40.dp,
            cornerRadius = 10.dp,
            iconSize = 18.dp,
            brandColorHex = plugin.ui?.brandColorHex,
        )
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            HarnessText(
                plugin.displayTitle,
                style = MaterialTheme.typography.bodyMedium.copy(
                    fontSize = 14.sp,
                    lineHeight = 20.sp,
                    fontWeight = FontWeight.Medium,
                ),
                color = colors.Text,
                maxLines = 1,
            )
            HarnessText(
                plugin.summaryDescription?.takeIf { it.isNotBlank() } ?: plugin.source ?: "暂无说明",
                style = MaterialTheme.typography.bodySmall.copy(fontSize = 13.sp, lineHeight = 18.sp),
                color = colors.TextMuted,
                maxLines = 1,
            )
        }
        if (plugin.enabled != PluginEnabledState.Unknown) {
            HarnessSwitch(
                checked = plugin.enabled == PluginEnabledState.Enabled,
                onCheckedChange = onToggleEnabled,
                contentDescription = "切换 ${plugin.displayTitle} 启用状态",
                enabled = canManage,
                testTag = "settings-plugin-switch-${plugin.id.value}",
            )
        }
        HarnessIcon(HarnessIconName.ChevronRight, size = 14.dp, tint = colors.TextMuted)
    }
}

@Composable
private fun SettingsMcpTab(
    state: McpManagementState,
    controller: McpManagementController,
    query: String,
    externalUrlAvailable: Boolean,
) {
    Column(
        Modifier.fillMaxWidth().semantics { testTag = "mcp-management-page" },
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        if (state.editorVisible) {
            SettingsMcpInlineEditor(state, controller)
            return
        }
        when (val load = state.load) {
            McpManagementLoadState.Unbound -> PluginCenteredStatus(title = "尚未连接 Host", mutedTitle = true)
            McpManagementLoadState.Loading -> PluginCenteredStatus(title = "正在读取 MCP 服务器…", mutedTitle = true)
            is McpManagementLoadState.Error -> PluginCenteredStatus(
                title = "无法加载 MCP 服务器",
                description = load.message,
                containerTag = "error-state",
                action = {
                    PluginPillButton(
                        text = "重试",
                        onClick = { controller.dispatch(McpManagementAction.Refresh) },
                        style = PluginPillButtonStyle.Secondary,
                        enabled = state.canRefresh,
                        testTag = "mcp-refresh",
                    )
                },
            )
            is McpManagementLoadState.Success -> {
                val trimmed = query.trim()
                val filtered = remember(load.response.servers, trimmed) {
                    if (trimmed.isEmpty()) load.response.servers
                    else load.response.servers.filter { it.serverName.contains(trimmed, ignoreCase = true) }
                }
                Column(Modifier.fillMaxWidth()) {
                    HarnessText(
                        "服务器",
                        Modifier.padding(bottom = 10.dp),
                        style = MaterialTheme.typography.titleSmall.copy(
                            fontSize = 14.sp,
                            lineHeight = 20.sp,
                            fontWeight = FontWeight.Medium,
                        ),
                        color = HarnessTokens.Colors.Text,
                    )
                    HorizontalDivider(color = HarnessTokens.Colors.BorderSubtle)
                    if (filtered.isEmpty()) {
                        PluginCenteredStatus(
                            title = if (trimmed.isNotEmpty()) "未找到 MCP 服务器" else "尚无 MCP 服务器",
                            mutedTitle = true,
                        )
                    } else {
                        filtered.forEach { server ->
                            SettingsMcpServerRow(
                                state = state,
                                controller = controller,
                                server = server,
                                externalUrlAvailable = externalUrlAvailable,
                            )
                            HorizontalDivider(color = HarnessTokens.Colors.BorderSubtle)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SettingsMcpServerRow(
    state: McpManagementState,
    controller: McpManagementController,
    server: McpServerInfo,
    externalUrlAvailable: Boolean,
) {
    val colors = HarnessTokens.Colors
    Row(
        Modifier
            .fillMaxWidth()
            .semantics { testTag = "mcp-server-${server.serverName}" }
            .padding(vertical = 12.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            HarnessText(
                server.serverName,
                Modifier.semantics { testTag = "mcp-server-name-${server.serverName}" },
                style = MaterialTheme.typography.bodyMedium.copy(
                    fontSize = 14.sp,
                    lineHeight = 20.sp,
                    fontWeight = FontWeight.Medium,
                ),
                color = colors.Text,
                maxLines = 1,
            )
            val secondaryNote = mcpSecondaryNote(server)
            if (secondaryNote != null) {
                HarnessText(
                    secondaryNote,
                    style = MaterialTheme.typography.bodySmall.copy(fontSize = 12.sp, lineHeight = 16.sp),
                    color = if (server.connectionPhase == "failed") colors.Danger else colors.TextMuted,
                    maxLines = 1,
                )
            }
        }
        if (server.authStatus == McpAuthStatus.NotLoggedIn) {
            PluginPillButton(
                text = "认证",
                onClick = { controller.dispatch(McpManagementAction.Authenticate(server)) },
                style = PluginPillButtonStyle.Secondary,
                enabled = externalUrlAvailable && !state.mutationBusy,
                testTag = "mcp-server-authenticate-${server.serverName}",
            )
        }
        PluginCardActionButton(
            icon = HarnessIconName.Settings,
            accessibilityLabel = "设置",
            active = false,
            enabled = server.editable && !state.mutationBusy,
            testTag = "mcp-server-settings-${server.serverName}",
            onClick = { controller.dispatch(McpManagementAction.BeginEdit(server)) },
        )
        HarnessSwitch(
            checked = server.enabled,
            onCheckedChange = { controller.dispatch(McpManagementAction.SetEnabled(server, it)) },
            contentDescription = "启用 ${server.serverName}",
            enabled = server.editable && !state.mutationBusy,
            testTag = "mcp-server-enabled-${server.serverName}",
        )
    }
}

/**
 * Codex inline MCP add/edit sub-view (`02-add-mcp-default.png`, `03-add-mcp-stdio-bottom.png`,
 * `05-settings-mcp-edit-modal.png`):
 * - `← 返回`
 * - `连接至自定义 MCP` (add) / `更新 <Name> MCP` + soft-red `🗑 卸载` (edit)
 * - Rounded cards (`名称`, `启动命令`, `参数` with `+ 添加参数`, `环境变量` with `+ 添加环境变量`, `工作目录`
 *   for STDIO; `URL`, `Bearer 令牌环境变量`, `来自环境变量的标头` with `+ 添加变量` for 流式 HTTP)
 * - `类型` row with `应用连接到此 MCP 服务器的方式` + `STDIO` / `流式 HTTP` segmented pills
 * - Right-aligned `保存` pill.
 */
@Composable
private fun SettingsMcpInlineEditor(
    state: McpManagementState,
    controller: McpManagementController,
) {
    val draftVersion by controller.draftChanges.collectAsState()
    @Suppress("UNUSED_VARIABLE")
    val observedDraftVersion = draftVersion
    val editingServer = state.editorServer
    val serverName = editingServer?.serverName.orEmpty()
    val draft = controller.draft(serverName)
    val colors = HarnessTokens.Colors

    var argsRows by remember(serverName, editingServer?.serverName) {
        mutableStateOf(parseArgsRows(draft.args))
    }
    var envRows by remember(serverName, editingServer?.serverName) {
        mutableStateOf(parseKeyValueRows(draft.envFrom))
    }
    var headerRows by remember(serverName, editingServer?.serverName) {
        mutableStateOf(parseKeyValueRows(draft.headersFrom))
    }

    fun pushArgs(next: List<String>) {
        argsRows = next
        val serialized = next.map { it.trim() }.filter { it.isNotEmpty() }.joinToString("\n")
        controller.dispatch(McpManagementAction.UpdateDraft(serverName) { cur -> cur.copy(args = serialized) })
    }

    fun pushEnv(next: List<Pair<String, String>>) {
        envRows = next
        val serialized = serializeKeyValueRows(next)
        controller.dispatch(McpManagementAction.UpdateDraft(serverName) { cur -> cur.copy(envFrom = serialized) })
    }

    fun pushHeaders(next: List<Pair<String, String>>) {
        headerRows = next
        val serialized = serializeKeyValueRows(next)
        controller.dispatch(McpManagementAction.UpdateDraft(serverName) { cur -> cur.copy(headersFrom = serialized) })
    }

    Column(
        Modifier.fillMaxWidth().semantics { testTag = "mcp-inline-editor" },
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        val backInteractions = remember { MutableInteractionSource() }
        val backHovered by backInteractions.collectIsHoveredAsState()
        Row(
            Modifier
                .hoverable(backInteractions)
                .clickable(
                    interactionSource = backInteractions,
                    indication = null,
                    role = Role.Button,
                    onClick = { controller.dispatch(McpManagementAction.DismissEditor) },
                )
                .semantics { testTag = "mcp-editor-cancel" },
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            HarnessIcon(
                HarnessIconName.ArrowLeft,
                size = 14.dp,
                tint = if (backHovered) colors.Text else colors.TextMuted,
            )
            HarnessText(
                "返回",
                style = MaterialTheme.typography.bodySmall.copy(fontSize = 13.sp, lineHeight = 18.sp),
                color = if (backHovered) colors.Text else colors.TextMuted,
            )
        }

        Row(
            Modifier.fillMaxWidth().padding(top = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            HarnessText(
                if (editingServer == null) "连接至自定义 MCP" else "更新 ${editingServer.serverName} MCP",
                Modifier.weight(1f).semantics { testTag = "mcp-editor-title" },
                style = MaterialTheme.typography.titleMedium.copy(
                    fontSize = 20.sp,
                    lineHeight = 26.sp,
                    fontWeight = FontWeight.Medium,
                ),
                color = colors.Text,
            )
            if (editingServer != null && editingServer.editable) {
                PluginPillButton(
                    text = "卸载",
                    onClick = { controller.dispatch(McpManagementAction.ConfirmRemove(editingServer)) },
                    style = PluginPillButtonStyle.DangerSoft,
                    enabled = !state.mutationBusy,
                    leadingIcon = HarnessIconName.Trash,
                    testTag = "mcp-server-remove-${editingServer.serverName}",
                )
            }
        }

        if (editingServer != null) {
            HarnessText(
                "如需切换 MCP 服务器类型，请先卸载当前配置。",
                style = MaterialTheme.typography.bodySmall.copy(fontSize = 13.sp, lineHeight = 18.sp),
                color = colors.TextMuted,
            )
        }

        if (editingServer == null) {
            SettingsMcpFormCard(label = "名称") {
                PluginDialogTextField(
                    value = draft.serverName,
                    onValueChange = {
                        controller.dispatch(McpManagementAction.UpdateDraft(serverName) { cur -> cur.copy(serverName = it) })
                    },
                    placeholder = "MCP server name",
                    enabled = !state.mutationBusy,
                    isError = false,
                    testTag = "mcp-editor-name",
                )
            }

            // Codex `类型` row sits cleanly outside cards between `名称` and transport-specific cards
            Row(
                Modifier.fillMaxWidth().padding(vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    HarnessText(
                        "类型",
                        style = MaterialTheme.typography.bodyMedium.copy(
                            fontSize = 14.sp,
                            lineHeight = 20.sp,
                            fontWeight = FontWeight.Medium,
                        ),
                        color = colors.Text,
                    )
                    HarnessText(
                        "应用连接到此 MCP 服务器的方式",
                        style = MaterialTheme.typography.bodySmall.copy(fontSize = 13.sp, lineHeight = 18.sp),
                        color = colors.TextMuted,
                    )
                }
                Row(
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    SettingsMcpTransportTab(
                        text = "STDIO",
                        selected = draft.transport == "stdio",
                        testTag = "mcp-editor-transport-stdio",
                        onClick = { controller.dispatch(McpManagementAction.SwitchTransport("stdio", serverName)) },
                    )
                    SettingsMcpTransportTab(
                        text = "流式 HTTP",
                        selected = draft.transport == "http",
                        testTag = "mcp-editor-transport-http",
                        onClick = { controller.dispatch(McpManagementAction.SwitchTransport("http", serverName)) },
                    )
                }
            }
        }

        if (draft.transport == "stdio") {
            SettingsMcpFormCard(label = "启动命令") {
                PluginDialogTextField(
                    value = draft.command,
                    onValueChange = {
                        controller.dispatch(McpManagementAction.UpdateDraft(serverName) { cur -> cur.copy(command = it) })
                    },
                    placeholder = "openai-dev-mcp serve-sqlite",
                    enabled = !state.mutationBusy,
                    isError = false,
                    testTag = "mcp-editor-command",
                )
            }

            SettingsMcpFormCard(label = "参数") {
                argsRows.forEachIndexed { index, arg ->
                    Row(
                        Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Box(Modifier.weight(1f)) {
                            PluginDialogTextField(
                                value = arg,
                                onValueChange = { next ->
                                    val updated = argsRows.toMutableList().apply { this[index] = next }
                                    pushArgs(updated)
                                },
                                placeholder = "",
                                enabled = !state.mutationBusy,
                                isError = false,
                                testTag = if (index == 0) "mcp-editor-args" else "mcp-editor-args-$index",
                            )
                        }
                        SettingsMcpRowDeleteButton(
                            enabled = !state.mutationBusy,
                            testTag = "mcp-editor-args-remove-$index",
                            onClick = {
                                val updated = if (argsRows.size <= 1) listOf("")
                                else argsRows.toMutableList().apply { removeAt(index) }
                                pushArgs(updated)
                            },
                        )
                    }
                }
                SettingsMcpAddRowButton(
                    text = "添加参数",
                    enabled = !state.mutationBusy,
                    testTag = "mcp-editor-add-arg",
                    onClick = { pushArgs(argsRows + "") },
                )
            }

            SettingsMcpFormCard(label = "环境变量") {
                envRows.forEachIndexed { index, (key, value) ->
                    Row(
                        Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Box(Modifier.weight(1f)) {
                            PluginDialogTextField(
                                value = key,
                                onValueChange = { next ->
                                    val updated = envRows.toMutableList().apply { this[index] = next to value }
                                    pushEnv(updated)
                                },
                                placeholder = "键",
                                enabled = !state.mutationBusy,
                                isError = false,
                                testTag = if (index == 0) "mcp-editor-env" else "mcp-editor-env-key-$index",
                            )
                        }
                        Box(Modifier.weight(1f)) {
                            PluginDialogTextField(
                                value = value,
                                onValueChange = { next ->
                                    val updated = envRows.toMutableList().apply { this[index] = key to next }
                                    pushEnv(updated)
                                },
                                placeholder = "值",
                                enabled = !state.mutationBusy,
                                isError = false,
                                testTag = "mcp-editor-env-value-$index",
                            )
                        }
                        SettingsMcpRowDeleteButton(
                            enabled = !state.mutationBusy,
                            testTag = "mcp-editor-env-remove-$index",
                            onClick = {
                                val updated = if (envRows.size <= 1) listOf("" to "")
                                else envRows.toMutableList().apply { removeAt(index) }
                                pushEnv(updated)
                            },
                        )
                    }
                }
                SettingsMcpAddRowButton(
                    text = "添加环境变量",
                    enabled = !state.mutationBusy,
                    testTag = "mcp-editor-add-env",
                    onClick = { pushEnv(envRows + ("" to "")) },
                )
            }

            SettingsMcpFormCard(label = "工作目录") {
                PluginDialogTextField(
                    value = draft.cwd,
                    onValueChange = {
                        controller.dispatch(McpManagementAction.UpdateDraft(serverName) { cur -> cur.copy(cwd = it) })
                    },
                    placeholder = "~/code",
                    enabled = !state.mutationBusy,
                    isError = false,
                    testTag = "mcp-editor-cwd",
                )
            }
        } else {
            SettingsMcpFormCard(label = "URL") {
                PluginDialogTextField(
                    value = draft.url,
                    onValueChange = {
                        controller.dispatch(McpManagementAction.UpdateDraft(serverName) { cur -> cur.copy(url = it) })
                    },
                    placeholder = "https://mcp.example.com/mcp",
                    enabled = !state.mutationBusy,
                    isError = false,
                    testTag = "mcp-editor-url",
                )
            }

            SettingsMcpFormCard(label = "Bearer 令牌环境变量") {
                PluginDialogTextField(
                    value = draft.bearerTokenEnvVar,
                    onValueChange = {
                        controller.dispatch(McpManagementAction.UpdateDraft(serverName) { cur -> cur.copy(bearerTokenEnvVar = it) })
                    },
                    placeholder = "MCP_BEARER_TOKEN",
                    enabled = !state.mutationBusy,
                    isError = false,
                    testTag = "mcp-editor-bearer-env",
                )
            }

            SettingsMcpFormCard(label = "来自环境变量的标头") {
                headerRows.forEachIndexed { index, (key, value) ->
                    Row(
                        Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Box(Modifier.weight(1f)) {
                            PluginDialogTextField(
                                value = key,
                                onValueChange = { next ->
                                    val updated = headerRows.toMutableList().apply { this[index] = next to value }
                                    pushHeaders(updated)
                                },
                                placeholder = "键",
                                enabled = !state.mutationBusy,
                                isError = false,
                                testTag = if (index == 0) "mcp-editor-headers" else "mcp-editor-headers-key-$index",
                            )
                        }
                        Box(Modifier.weight(1f)) {
                            PluginDialogTextField(
                                value = value,
                                onValueChange = { next ->
                                    val updated = headerRows.toMutableList().apply { this[index] = key to next }
                                    pushHeaders(updated)
                                },
                                placeholder = "值",
                                enabled = !state.mutationBusy,
                                isError = false,
                                testTag = "mcp-editor-headers-value-$index",
                            )
                        }
                        SettingsMcpRowDeleteButton(
                            enabled = !state.mutationBusy,
                            testTag = "mcp-editor-headers-remove-$index",
                            onClick = {
                                val updated = if (headerRows.size <= 1) listOf("" to "")
                                else headerRows.toMutableList().apply { removeAt(index) }
                                pushHeaders(updated)
                            },
                        )
                    }
                }
                SettingsMcpAddRowButton(
                    text = "添加变量",
                    enabled = !state.mutationBusy,
                    testTag = "mcp-editor-add-header",
                    onClick = { pushHeaders(headerRows + ("" to "")) },
                )
            }
        }

        Row(
            Modifier.fillMaxWidth().padding(top = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End),
        ) {
            PluginDialogButton(
                text = "保存",
                style = PluginDialogButtonStyle.Primary,
                enabled = !state.mutationBusy,
                testTag = "mcp-editor-save",
                onClick = { controller.dispatch(McpManagementAction.SaveEditor) },
            )
        }
    }
}

@Composable
private fun SettingsMcpFormCard(
    label: String,
    content: @Composable ColumnScope.() -> Unit,
) {
    val colors = HarnessTokens.Colors
    val shape = RoundedCornerShape(14.dp)
    Column(
        Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(colors.SurfaceSecondary)
            .border(1.dp, colors.BorderSubtle, shape)
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        HarnessText(
            label,
            style = MaterialTheme.typography.bodySmall.copy(
                fontSize = 13.sp,
                lineHeight = 18.sp,
                fontWeight = FontWeight.Medium,
            ),
            color = colors.Text,
        )
        content()
    }
}

@Composable
private fun SettingsMcpTransportTab(
    text: String,
    selected: Boolean,
    testTag: String,
    onClick: () -> Unit,
) {
    val colors = HarnessTokens.Colors
    val interactions = remember { MutableInteractionSource() }
    val hovered by interactions.collectIsHoveredAsState()
    val bg = when {
        selected -> colors.HoverBackground
        hovered -> colors.HoverBackground.copy(alpha = colors.HoverBackground.alpha * 0.6f)
        else -> Color.Transparent
    }
    Box(
        Modifier
            .height(28.dp)
            .clip(RoundedCornerShape(999.dp))
            .background(bg)
            .hoverable(interactions)
            .clickable(interactionSource = interactions, indication = null, role = Role.Tab, onClick = onClick)
            .semantics {
                this.testTag = testTag
                this.selected = selected
            }
            .padding(horizontal = 12.dp),
        contentAlignment = Alignment.Center,
    ) {
        HarnessText(
            text,
            style = MaterialTheme.typography.bodySmall.copy(
                fontSize = 13.sp,
                lineHeight = 18.sp,
                fontWeight = FontWeight.Medium,
            ),
            color = if (selected) colors.Text else colors.TextMuted,
            maxLines = 1,
        )
    }
}

@Composable
private fun SettingsMcpAddRowButton(
    text: String,
    enabled: Boolean,
    testTag: String,
    onClick: () -> Unit,
) {
    val colors = HarnessTokens.Colors
    val interactions = remember { MutableInteractionSource() }
    val hovered by interactions.collectIsHoveredAsState()
    val shape = RoundedCornerShape(10.dp)
    Row(
        Modifier
            .fillMaxWidth()
            .height(34.dp)
            .clip(shape)
            .background(colors.Text.copy(alpha = if (hovered && enabled) 0.08f else 0.04f))
            .hoverable(interactions, enabled = enabled)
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
            },
        horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        HarnessIcon(HarnessIconName.Plus, size = 14.dp, tint = colors.TextSecondary)
        HarnessText(
            text,
            style = MaterialTheme.typography.bodySmall.copy(fontSize = 13.sp, lineHeight = 18.sp),
            color = colors.TextSecondary,
            maxLines = 1,
        )
    }
}

@Composable
private fun SettingsMcpRowDeleteButton(
    enabled: Boolean,
    testTag: String,
    onClick: () -> Unit,
) {
    val colors = HarnessTokens.Colors
    val interactions = remember { MutableInteractionSource() }
    val hovered by interactions.collectIsHoveredAsState()
    Box(
        Modifier
            .size(32.dp)
            .clip(RoundedCornerShape(8.dp))
            .background(if (hovered && enabled) colors.HoverBackground else Color.Transparent)
            .hoverable(interactions, enabled = enabled)
            .clickable(
                interactionSource = interactions,
                indication = null,
                enabled = enabled,
                role = Role.Button,
                onClick = onClick,
            )
            .semantics {
                this.testTag = testTag
                contentDescription = "删除行"
                if (!enabled) disabled()
            },
        contentAlignment = Alignment.Center,
    ) {
        HarnessIcon(
            HarnessIconName.Trash,
            size = 15.dp,
            tint = if (hovered && enabled) colors.Danger else colors.TextMuted,
        )
    }
}

private fun parseArgsRows(raw: String): List<String> {
    val parsed = raw.lines()
        .flatMap { it.split(',') }
        .map(String::trim)
        .filter { it.isNotEmpty() }
    return if (parsed.isEmpty()) listOf("") else parsed
}

private fun parseKeyValueRows(raw: String): List<Pair<String, String>> {
    val parsed = raw.lines()
        .map(String::trim)
        .filter { it.isNotEmpty() }
        .map { line ->
            val sep = line.indexOf('=')
            if (sep >= 0) line.substring(0, sep).trim() to line.substring(sep + 1).trim()
            else line to ""
        }
    return if (parsed.isEmpty()) listOf("" to "") else parsed
}

private fun serializeKeyValueRows(rows: List<Pair<String, String>>): String =
    rows.mapNotNull { (k, v) ->
        val key = k.trim()
        val value = v.trim()
        if (key.isEmpty() && value.isEmpty()) null else "$key=$value"
    }.joinToString("\n")

@Composable
private fun SettingsMcpRemoveDialog(state: McpManagementState, controller: McpManagementController) {
    val target = state.removeServer ?: return
    PluginCodexModal(
        title = "卸载 ${target.serverName}？",
        width = 400.dp,
        onDismiss = { controller.dispatch(McpManagementAction.ConfirmRemove(null)) },
        closeEnabled = !state.mutationBusy,
    ) {
        HarnessText(
            "卸载后将从当前主机配置中移除该 MCP 服务器。",
            style = MaterialTheme.typography.bodyMedium.copy(fontSize = 14.sp, lineHeight = 20.sp),
            color = HarnessTokens.Colors.TextMuted,
        )
        FlowRow(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            PluginDialogButton(
                text = "取消",
                style = PluginDialogButtonStyle.Ghost,
                enabled = !state.mutationBusy,
                testTag = "mcp-remove-cancel",
                onClick = { controller.dispatch(McpManagementAction.ConfirmRemove(null)) },
            )
            PluginDialogButton(
                text = "卸载",
                style = PluginDialogButtonStyle.DangerSoft,
                enabled = !state.mutationBusy,
                testTag = "mcp-remove-confirm",
                onClick = { controller.dispatch(McpManagementAction.Remove) },
            )
        }
    }
}

@Composable
private fun SettingsOutlinePillButton(
    text: String,
    testTag: String,
    onClick: () -> Unit,
) {
    val interactions = remember { MutableInteractionSource() }
    val hovered by interactions.collectIsHoveredAsState()
    val focused by interactions.collectIsFocusedAsState()
    val colors = HarnessTokens.Colors
    val shape = RoundedCornerShape(50)
    Row(
        Modifier
            .height(28.dp)
            .clip(shape)
            .background(if (hovered) colors.HoverBackground else Color.Transparent)
            .border(1.dp, if (focused) colors.BorderFocused else colors.Border, shape)
            .hoverable(interactions)
            .clickable(interactionSource = interactions, indication = null, role = Role.Button, onClick = onClick)
            .semantics { this.testTag = testTag }
            .padding(horizontal = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center,
    ) {
        HarnessText(
            text,
            style = MaterialTheme.typography.bodySmall.copy(
                fontSize = 13.sp,
                lineHeight = 18.sp,
                fontWeight = FontWeight.Medium,
            ),
            color = colors.Text,
            maxLines = 1,
        )
    }
}

@Composable
private fun SettingsSegmentedTab(
    label: String,
    count: Int,
    selected: Boolean,
    testTag: String,
    onClick: () -> Unit,
) {
    val interactions = remember { MutableInteractionSource() }
    val hovered by interactions.collectIsHoveredAsState()
    val colors = HarnessTokens.Colors
    val shape = RoundedCornerShape(8.dp)
    val bg = when {
        selected -> colors.HoverBackground
        hovered -> colors.HoverBackground.copy(alpha = colors.HoverBackground.alpha * 0.6f)
        else -> Color.Transparent
    }
    Row(
        Modifier
            .height(28.dp)
            .clip(shape)
            .background(bg)
            .hoverable(interactions)
            .clickable(interactionSource = interactions, indication = null, role = Role.Button, onClick = onClick)
            .semantics {
                this.testTag = testTag
                this.selected = selected
            }
            .padding(horizontal = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp),
    ) {
        HarnessText(
            label,
            style = MaterialTheme.typography.bodySmall.copy(
                fontSize = 13.sp,
                lineHeight = 18.sp,
                fontWeight = if (selected) FontWeight.Medium else FontWeight.Normal,
            ),
            color = if (selected) colors.Text else colors.TextMuted,
            maxLines = 1,
        )
        HarnessText(
            count.toString(),
            style = MaterialTheme.typography.bodySmall.copy(fontSize = 12.sp, lineHeight = 16.sp),
            color = colors.TextMuted,
            maxLines = 1,
        )
    }
}

@Composable
private fun SettingsTabSearchField(
    value: String,
    onValueChange: (String) -> Unit,
    placeholder: String,
    testTag: String,
    modifier: Modifier = Modifier,
) {
    val focusRequester = remember { FocusRequester() }
    var focused by remember { mutableStateOf(false) }
    val colors = HarnessTokens.Colors
    val isDark = colors.Canvas.luminance() < 0.5f
    val shape = RoundedCornerShape(10.dp)
    Row(
        modifier = modifier
            .height(34.dp)
            .clip(shape)
            .background(if (isDark) Color(0xFF262626) else colors.SurfaceSecondary)
            .border(1.dp, if (focused) colors.BorderFocused else colors.Border, shape)
            .clickable(indication = null, interactionSource = remember { MutableInteractionSource() }) {
                focusRequester.requestFocus()
            }
            .padding(horizontal = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        HarnessIcon(HarnessIconName.Search, size = 14.dp, tint = colors.TextMuted)
        Box(Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
            if (value.isEmpty()) {
                HarnessText(
                    placeholder,
                    color = colors.TextMuted,
                    style = MaterialTheme.typography.bodySmall.copy(fontSize = 13.sp, lineHeight = 18.sp),
                    maxLines = 1,
                )
            }
            BasicTextField(
                value = value,
                onValueChange = onValueChange,
                singleLine = true,
                textStyle = MaterialTheme.typography.bodySmall.copy(
                    color = colors.Text,
                    fontSize = 13.sp,
                    lineHeight = 18.sp,
                ),
                cursorBrush = SolidColor(colors.Accent),
                modifier = Modifier
                    .fillMaxWidth()
                    .focusRequester(focusRequester)
                    .onFocusChanged { focused = it.isFocused }
                    .semantics {
                        this.testTag = testTag
                        contentDescription = placeholder
                    },
            )
        }
        if (value.isNotEmpty()) {
            Box(
                Modifier
                    .size(16.dp)
                    .clip(CircleShape)
                    .clickable(indication = null, interactionSource = remember { MutableInteractionSource() }) {
                        onValueChange("")
                    }
                    .semantics { contentDescription = "清除搜索" },
                contentAlignment = Alignment.Center,
            ) {
                HarnessIcon(HarnessIconName.CloseCircleFilled, size = 15.dp, tint = colors.TextMuted)
            }
        }
    }
}

private fun mcpSecondaryNote(server: McpServerInfo): String? = when {
    server.connectionPhase == "failed" -> "连接失败"
    server.connectionPhase == "connecting" -> "连接中"
    server.connectionPhase == "reconnecting" -> "重新连接中"
    server.authStatus == McpAuthStatus.NotLoggedIn -> "未登录"
    else -> null
}
