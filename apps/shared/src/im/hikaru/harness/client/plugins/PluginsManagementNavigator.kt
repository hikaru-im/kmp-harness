package im.hikaru.harness.client.plugins

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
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
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.disabled
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import im.hikaru.harness.ui.foundation.*

/**
 * Page-owned navigator of the plugins page, aligned to Codex's `自定义` sidebar:
 * - Header `自定义` + collapsible circular `🔍` search toggle (revealing `搜索已安装的插件`).
 * - `插件` and `技能` navigation items (MCP lives in Settings → Plugins per Codex structure).
 * - `已安装` section listing Host-reported plugins with `16dp` icons, or truthful empty/error states.
 */
public enum class PluginsManagementCategory { Plugins, Skills }

@Composable
public fun PluginsManagementNavigator(
    state: InstalledPluginsState,
    onQueryChange: (String) -> Unit,
    onSetEnabledOnly: (Boolean) -> Unit,
    onSelect: (PluginId) -> Unit,
    onRetry: () -> Unit,
    selectedCategory: PluginsManagementCategory = PluginsManagementCategory.Plugins,
    onSelectCategory: (PluginsManagementCategory) -> Unit = {},
) {
    // Kept in signature for caller compatibility; enabled-only filtering lives in the main header.
    @Suppress("UNUSED_EXPRESSION")
    onSetEnabledOnly

    val list = state.list
    var searchExpanded by remember(state.scope) { mutableStateOf(false) }
    val showSearchInput = searchExpanded || state.searchQuery.isNotEmpty()

    Column(
        Modifier.fillMaxSize()
            .padding(horizontal = HarnessTokens.Spacing.Two, vertical = HarnessTokens.Spacing.Three)
            .semantics { testTag = "plugins-management-navigator" },
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Column(
            Modifier.fillMaxWidth().semantics { testTag = "plugins-navigator-header" },
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(
                Modifier.fillMaxWidth().padding(horizontal = HarnessTokens.Spacing.Two),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                HarnessText(
                    "自定义",
                    Modifier.weight(1f),
                    style = MaterialTheme.typography.titleMedium.copy(
                        fontSize = 18.sp,
                        lineHeight = 24.sp,
                        fontWeight = FontWeight.SemiBold,
                    ),
                    color = HarnessTokens.Colors.Text,
                    maxLines = 1,
                )
                PluginsNavigatorSearchToggle(
                    active = showSearchInput,
                    enabled = state.canSearch,
                    onClick = {
                        if (showSearchInput) {
                            searchExpanded = false
                            if (state.searchQuery.isNotEmpty()) onQueryChange("")
                        } else {
                            searchExpanded = true
                        }
                    },
                )
            }
            if (showSearchInput) {
                PluginsNavigatorSearchField(
                    value = state.searchQuery,
                    onValueChange = onQueryChange,
                    enabled = state.canSearch,
                    autoFocus = searchExpanded,
                    modifier = Modifier.fillMaxWidth().padding(horizontal = HarnessTokens.Spacing.Two),
                )
            }
            Column(
                Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(HarnessTokens.Control.NavigatorRowGap),
            ) {
                PluginsManagementCategoryRow(
                    label = "插件",
                    icon = HarnessIconName.Plug,
                    selected = selectedCategory == PluginsManagementCategory.Plugins && state.selectedId == null,
                    enabled = true,
                    testTag = "plugins-management-tab-plugins",
                    onClick = { onSelectCategory(PluginsManagementCategory.Plugins) },
                )
                PluginsManagementCategoryRow(
                    label = "技能",
                    icon = HarnessIconName.Skill,
                    selected = selectedCategory == PluginsManagementCategory.Skills && state.selectedId == null,
                    enabled = true,
                    testTag = "plugins-management-tab-skills",
                    onClick = { onSelectCategory(PluginsManagementCategory.Skills) },
                )
            }
            HarnessText(
                "已安装",
                Modifier.padding(
                    start = HarnessTokens.Spacing.Two,
                    end = HarnessTokens.Spacing.Two,
                    top = 6.dp,
                ),
                color = HarnessTokens.Colors.TextMuted,
                style = MaterialTheme.typography.bodySmall.copy(
                    fontSize = 13.sp,
                    lineHeight = 18.sp,
                    fontWeight = FontWeight.Medium,
                ),
                maxLines = 1,
            )
        }
        Column(
            Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState())
                .semantics { testTag = "plugins-navigator-list" },
            verticalArrangement = Arrangement.spacedBy(HarnessTokens.Control.NavigatorRowGap),
        ) {
            when (list) {
                is PluginLoadState.Success -> {
                    val plugins = state.visiblePlugins.orEmpty()
                    if (plugins.isEmpty()) {
                        HarnessNavigatorHint(if (state.visibleFilterIsEmpty()) "未找到插件" else "未安装任何插件")
                    }
                    plugins.forEach { plugin ->
                        PluginsInstalledRow(
                            plugin = plugin,
                            selected = selectedCategory == PluginsManagementCategory.Plugins && state.selectedId == plugin.id,
                        ) { onSelect(plugin.id) }
                    }
                }
                PluginLoadState.NotLoaded, PluginLoadState.Loading -> HarnessNavigatorHint("正在读取插件…")
                is PluginLoadState.Unavailable -> Unit
                is PluginLoadState.AuthRequired -> HarnessNavigatorHint(list.message)
                is PluginLoadState.UnsupportedHost -> HarnessNavigatorHint(list.message)
                is PluginLoadState.Error -> {
                    Column(
                        Modifier.fillMaxWidth().padding(horizontal = HarnessTokens.Spacing.Two),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        HarnessText(
                            list.error.message,
                            color = HarnessTokens.Colors.TextMuted,
                            style = MaterialTheme.typography.bodySmall.copy(fontSize = 13.sp, lineHeight = 18.sp),
                            maxLines = 3,
                        )
                        PluginPillButton(
                            text = "重试",
                            onClick = onRetry,
                            style = PluginPillButtonStyle.Secondary,
                            enabled = state.canRefresh,
                            testTag = "plugins-navigator-retry",
                        )
                    }
                }
            }
        }
    }
}

/** True when the empty list is the result of a filter rather than an empty inventory. */
private fun InstalledPluginsState.visibleFilterIsEmpty(): Boolean =
    enabledOnly || searchQuery.isNotBlank()

@Composable
private fun PluginsNavigatorSearchToggle(
    active: Boolean,
    enabled: Boolean,
    onClick: () -> Unit,
) {
    val interactions = remember { MutableInteractionSource() }
    val hovered by interactions.collectIsHoveredAsState()
    val colors = HarnessTokens.Colors
    val background = when {
        !enabled -> Color.Transparent
        active -> colors.Accent.copy(alpha = 0.14f)
        hovered -> colors.HoverBackground
        else -> Color.Transparent
    }
    val tint = when {
        !enabled -> colors.TextDisabled
        active -> colors.Accent
        hovered -> colors.Text
        else -> colors.TextMuted
    }
    Box(
        Modifier
            .size(28.dp)
            .clip(CircleShape)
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
                testTag = "plugins-navigator-search-toggle"
                contentDescription = "搜索已安装的插件"
                selected = active
                if (!enabled) disabled()
            },
        contentAlignment = Alignment.Center,
    ) {
        HarnessIcon(HarnessIconName.Search, size = 15.dp, tint = tint)
    }
}

@Composable
private fun PluginsNavigatorSearchField(
    value: String,
    onValueChange: (String) -> Unit,
    enabled: Boolean,
    autoFocus: Boolean,
    modifier: Modifier = Modifier,
) {
    val focusRequester = remember { FocusRequester() }
    var focused by remember { mutableStateOf(false) }
    val colors = HarnessTokens.Colors
    val shape = RoundedCornerShape(50)
    LaunchedEffect(autoFocus) {
        if (autoFocus) runCatching { focusRequester.requestFocus() }
    }
    Row(
        modifier = modifier
            .height(32.dp)
            .clip(shape)
            .background(colors.HoverBackground)
            .border(1.dp, if (focused) colors.BorderFocused else Color.Transparent, shape)
            .clickable(enabled = enabled, indication = null, interactionSource = remember { MutableInteractionSource() }) {
                focusRequester.requestFocus()
            }
            .padding(start = 10.dp, end = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        HarnessIcon(
            HarnessIconName.Search,
            size = 14.dp,
            tint = if (enabled) colors.TextMuted else colors.TextDisabled,
        )
        Box(Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
            if (value.isEmpty()) {
                HarnessText(
                    "搜索已安装的插件",
                    color = if (enabled) colors.TextMuted else colors.TextDisabled,
                    style = MaterialTheme.typography.bodyMedium.copy(fontSize = 13.sp, lineHeight = 18.sp),
                    maxLines = 1,
                )
            }
            BasicTextField(
                value = value,
                onValueChange = onValueChange,
                enabled = enabled,
                singleLine = true,
                textStyle = MaterialTheme.typography.bodyMedium.copy(
                    color = if (enabled) colors.Text else colors.TextDisabled,
                    fontSize = 13.sp,
                    lineHeight = 18.sp,
                ),
                cursorBrush = SolidColor(colors.Text),
                modifier = Modifier
                    .fillMaxWidth()
                    .focusRequester(focusRequester)
                    .onFocusChanged { focused = it.isFocused }
                    .semantics {
                        testTag = "plugins-navigator-search"
                        contentDescription = "搜索已安装的插件"
                    },
            )
        }
        if (value.isNotEmpty() && enabled) {
            val clearInteractions = remember { MutableInteractionSource() }
            val clearHovered by clearInteractions.collectIsHoveredAsState()
            Box(
                Modifier
                    .size(20.dp)
                    .clip(CircleShape)
                    .hoverable(clearInteractions)
                    .clickable(
                        interactionSource = clearInteractions,
                        indication = null,
                        role = Role.Button,
                        onClick = { onValueChange("") },
                    )
                    .semantics {
                        testTag = "plugins-navigator-search-clear"
                        contentDescription = "清除搜索"
                    },
                contentAlignment = Alignment.Center,
            ) {
                HarnessIcon(
                    HarnessIconName.CloseCircleFilled,
                    size = 15.dp,
                    tint = if (clearHovered) colors.TextSecondary else colors.TextMuted,
                )
            }
        }
    }
}

/** Adds the navigator inset so the hint and the rows share one left edge (16px from the pane edge). */
@Composable
private fun HarnessNavigatorHint(text: String) {
    HarnessText(
        text,
        Modifier.padding(horizontal = HarnessTokens.Spacing.Two, vertical = 4.dp),
        color = HarnessTokens.Colors.TextMuted,
        style = MaterialTheme.typography.bodySmall.copy(fontSize = 13.sp, lineHeight = 18.sp),
        maxLines = 3,
    )
}

@Composable
private fun PluginsManagementCategoryRow(
    label: String,
    icon: HarnessIconName,
    selected: Boolean,
    enabled: Boolean,
    testTag: String,
    onClick: () -> Unit = {},
) {
    val interactions = remember { MutableInteractionSource() }
    val hovered by interactions.collectIsHoveredAsState()
    val colors = HarnessTokens.Colors
    val tint = if (enabled) colors.Text else colors.TextDisabled
    val background = when {
        selected -> colors.SurfaceSelected
        hovered && enabled -> colors.HoverBackground
        else -> Color.Transparent
    }
    Row(
        Modifier.fillMaxWidth()
            .height(HarnessTokens.Control.NavRow)
            .clip(RoundedCornerShape(HarnessTokens.Control.NavigatorRowRadius))
            .background(background)
            .hoverable(interactions)
            .clickable(interactionSource = interactions, indication = null, enabled = enabled, role = Role.Button, onClick = onClick)
            .semantics {
                this.testTag = testTag
                this.selected = selected
                if (!enabled) disabled()
            }
            .padding(horizontal = HarnessTokens.Spacing.Two),
        horizontalArrangement = Arrangement.spacedBy(HarnessTokens.Spacing.Two),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        HarnessIcon(icon, tint = tint, size = HarnessTokens.Control.NavigatorIcon)
        HarnessText(label, color = tint, maxLines = 1)
    }
}

/**
 * Installed item row matching Codex's `30px` single-line `已安装` row with `16px` leading icon
 * and `40px` label inset from the pane edge.
 */
@Composable
private fun PluginsInstalledRow(plugin: InstalledPlugin, selected: Boolean, onClick: () -> Unit) {
    val interactions = remember { MutableInteractionSource() }
    val hovered by interactions.collectIsHoveredAsState()
    val colors = HarnessTokens.Colors
    val background = when {
        selected -> colors.SurfaceSelected
        hovered -> colors.HoverBackground
        else -> Color.Transparent
    }
    val brandAccent = parseBrandColor(plugin.ui?.brandColorHex)
    Row(
        Modifier.fillMaxWidth()
            .height(HarnessTokens.Control.NavRow)
            .clip(RoundedCornerShape(HarnessTokens.Control.NavigatorRowRadius))
            .background(background)
            .hoverable(interactions)
            .clickable(interactionSource = interactions, indication = null, role = Role.Button, onClick = onClick)
            .semantics {
                testTag = "plugins-installed:" + plugin.id.value
                contentDescription = plugin.displayTitle + "，" + pluginStatusLabel(plugin.enabled)
                this.selected = selected
            }
            .padding(horizontal = HarnessTokens.Spacing.Two),
        horizontalArrangement = Arrangement.spacedBy(HarnessTokens.Spacing.Two),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (brandAccent != null) {
            Box(
                Modifier
                    .size(HarnessTokens.Control.NavigatorIcon)
                    .clip(RoundedCornerShape(4.dp))
                    .background(brandAccent.copy(alpha = 0.16f)),
                contentAlignment = Alignment.Center,
            ) {
                HarnessIcon(HarnessIconName.Plug, tint = brandAccent, size = 11.dp)
            }
        } else {
            HarnessIcon(HarnessIconName.Plug, tint = colors.TextMuted, size = HarnessTokens.Control.NavigatorIcon)
        }
        HarnessText(plugin.displayTitle, color = colors.Text, maxLines = 1)
    }
}

internal fun parseBrandColor(hex: String?): Color? {
    val trimmed = hex?.trim()?.removePrefix("#") ?: return null
    if (trimmed.length != 6 && trimmed.length != 8) return null
    val parsed = trimmed.toLongOrNull(16) ?: return null
    return if (trimmed.length == 6) Color(0xFF000000L or parsed) else Color(parsed)
}

/** Short enabled-state label; the page uses the longer service-report wording on the detail field. */
private fun pluginStatusLabel(state: PluginEnabledState): String =
    when (state) {
        PluginEnabledState.Enabled -> "已启用"
        PluginEnabledState.Disabled -> "已停用"
        PluginEnabledState.Unknown -> "状态未知"
    }
