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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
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
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import im.hikaru.harness.ui.foundation.HarnessIcon
import im.hikaru.harness.ui.foundation.HarnessIconName
import im.hikaru.harness.ui.foundation.HarnessSwitch
import im.hikaru.harness.ui.foundation.HarnessText
import im.hikaru.harness.ui.foundation.HarnessTokens

/**
 * Codex-aligned `技能` (`自定义 → 技能`) page:
 * - Header: `技能` + `通过任务专用技能扩展 Harness`, toolbar `搜索技能` + `↻` + `⚙` + `添加`.
 * - Section 1: `已安装` + hairline divider + 2-column skill cards (`40dp` icon, title, 1-line description, trailing `✓`).
 * - Section 2: Scope filter pills (`系统` / `个人` / `项目` / `插件`) + 2-column skill cards.
 * - Clicking a card opens [SkillDetailDialog].
 */
@Composable
public fun SkillsPage(
    state: SkillsState,
    onSearchChange: (String) -> Unit,
    onRefresh: () -> Unit,
    onOpenSettings: (() -> Unit)? = null,
    onAddSkill: (() -> Unit)? = null,
    onSelectScope: (SkillScope) -> Unit,
    onOpenDetail: (SkillId) -> Unit,
    onCloseDetail: () -> Unit,
    onToggleEnabled: (SkillId, Boolean) -> Unit,
    onRemoveSkill: (SkillId) -> Unit,
    onTrySkill: ((SkillEntry) -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
    val colors = HarnessTokens.Colors
    val scroll = rememberScrollState()

    PluginPageFrame(
        modifier = modifier.background(colors.Canvas),
        tag = "skills-page",
        maxContentWidth = 900.dp,
    ) { availableWidth ->
        val narrow = availableWidth < 600.dp
        val twoColumn = availableWidth >= 680.dp

        Column(
            Modifier.fillMaxSize(),
            verticalArrangement = Arrangement.spacedBy(20.dp),
        ) {
            SkillsPageHeader(
                query = state.searchQuery,
                narrow = narrow,
                refreshEnabled = !state.loading,
                onSearchChange = onSearchChange,
                onRefresh = onRefresh,
                onOpenSettings = onOpenSettings,
                onAddSkill = onAddSkill,
            )

            val error = state.error
            if (error != null) {
                HarnessText(
                    error,
                    Modifier.semantics { testTag = "skills-error" },
                    color = colors.Danger,
                    style = MaterialTheme.typography.bodySmall,
                )
            }

            Box(Modifier.weight(1f).fillMaxWidth()) {
                val installed = state.installedSkills
                if (state.loading && state.skills.isEmpty()) {
                    HarnessText(
                        "正在读取技能…",
                        Modifier.semantics { testTag = "skills-loading" },
                        style = MaterialTheme.typography.bodyMedium.copy(fontSize = 14.sp),
                        color = colors.TextMuted,
                    )
                } else if (installed.isEmpty()) {
                    if (state.searchQuery.isNotBlank()) {
                        // Codex search no-match (`ee`): left-aligned `text-base text-secondary`.
                        HarnessText(
                            "找不到技能",
                            Modifier.semantics { testTag = "skills-empty-state" },
                            style = MaterialTheme.typography.bodyMedium.copy(fontSize = 14.sp),
                            color = colors.TextMuted,
                        )
                    } else {
                        // Codex true empty state (`X.Z`): centered `EmptyState` inside remaining pane height (`flex-1 items-center justify-center py-8`).
                        Box(
                            Modifier.fillMaxSize().padding(vertical = 32.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            PluginCenteredStatus(
                                title = "找不到技能",
                                containerTag = "skills-empty-state",
                            )
                        }
                    }
                } else {
                    Column(
                        Modifier
                            .fillMaxSize()
                            .verticalScroll(scroll)
                            .padding(bottom = 24.dp),
                        verticalArrangement = Arrangement.spacedBy(24.dp),
                    ) {
                        // Section 1: 已安装
                        Column(
                            Modifier.fillMaxWidth().semantics { testTag = "skills-installed-section" },
                            verticalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            HarnessText(
                                "已安装",
                                style = MaterialTheme.typography.titleMedium.copy(
                                    fontSize = 16.sp,
                                    lineHeight = 24.sp,
                                    fontWeight = FontWeight.Medium,
                                ),
                                color = colors.Text,
                                maxLines = 1,
                            )
                            HorizontalDivider(color = colors.BorderSubtle)
                            SkillCardGrid(
                                skills = installed,
                                twoColumn = twoColumn,
                                testTagPrefix = "skill-card",
                                onClick = onOpenDetail,
                            )
                        }

                        // Section 2: Scope filter tabs (系统 / 个人 / 项目 / 插件)
                        val scopes = state.availableScopes
                        if (state.searchQuery.isBlank() && scopes.isNotEmpty()) {
                            val activeScope = state.effectiveBrowseScope
                            Column(
                                Modifier.fillMaxWidth().padding(top = 8.dp).semantics { testTag = "skills-scope-section" },
                                verticalArrangement = Arrangement.spacedBy(16.dp),
                            ) {
                                Row(
                                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    scopes.forEach { scope ->
                                        SkillScopePill(
                                            label = scope.label,
                                            selected = scope == activeScope,
                                            testTag = "skills-scope-tab-${scope.name.lowercase()}",
                                            onClick = { onSelectScope(scope) },
                                        )
                                    }
                                }
                                SkillCardGrid(
                                    skills = state.scopedSkills,
                                    twoColumn = twoColumn,
                                    testTagPrefix = "skill-scoped-card",
                                    onClick = onOpenDetail,
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    state.selectedSkill?.let { skill ->
        SkillDetailDialog(
            skill = skill,
            canManage = state.hasSkillsAdapter && state.mutatingSkillId != skill.id,
            onDismiss = onCloseDetail,
            onToggleEnabled = { enabled -> onToggleEnabled(skill.id, enabled) },
            onRemove = { onRemoveSkill(skill.id) },
            onTrySkill = onTrySkill?.let { handler -> { handler(skill) } },
        )
    }
}

@Composable
private fun SkillsPageHeader(
    query: String,
    narrow: Boolean,
    refreshEnabled: Boolean,
    onSearchChange: (String) -> Unit,
    onRefresh: () -> Unit,
    onOpenSettings: (() -> Unit)?,
    onAddSkill: (() -> Unit)?,
) {
    val colors = HarnessTokens.Colors
    val titleBlock: @Composable () -> Unit = {
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            HarnessText(
                "技能",
                Modifier.semantics { testTag = "skills-page-title" },
                style = MaterialTheme.typography.headlineSmall.copy(
                    fontSize = 24.sp,
                    lineHeight = 29.sp,
                    fontWeight = FontWeight.Medium,
                ),
                color = colors.Text,
                maxLines = 1,
            )
            HarnessText(
                "通过任务专用技能扩展 Harness",
                style = MaterialTheme.typography.bodyMedium.copy(fontSize = 14.sp, lineHeight = 20.sp),
                color = colors.TextMuted,
            )
        }
    }
    val toolbarBlock: @Composable () -> Unit = {
        Row(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            SkillsSearchPill(
                value = query,
                onValueChange = onSearchChange,
                placeholder = "搜索技能",
                testTag = "skills-search-input",
                modifier = Modifier.width(if (narrow) 180.dp else 240.dp),
            )
            SkillToolbarIconButton(
                icon = HarnessIconName.Refresh,
                description = "刷新技能",
                testTag = "skills-refresh",
                enabled = refreshEnabled,
                onClick = onRefresh,
            )
            if (onOpenSettings != null) {
                SkillToolbarIconButton(
                    icon = HarnessIconName.Settings,
                    description = "技能设置",
                    testTag = "skills-open-settings",
                    enabled = true,
                    onClick = onOpenSettings,
                )
            }
            SkillAddButton(
                enabled = onAddSkill != null,
                onClick = { onAddSkill?.invoke() },
            )
        }
    }
    if (narrow) {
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
}

@Composable
private fun SkillCardGrid(
    skills: List<SkillEntry>,
    twoColumn: Boolean,
    testTagPrefix: String,
    onClick: (SkillId) -> Unit,
) {
    val rows = remember(skills, twoColumn) {
        if (twoColumn) skills.chunked(2) else skills.map(::listOf)
    }
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(16.dp)) {
        rows.forEach { pair ->
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(16.dp),
                verticalAlignment = Alignment.Top,
            ) {
                pair.forEach { skill ->
                    SkillCard(
                        skill = skill,
                        testTag = "$testTagPrefix-${skill.id.value}",
                        onClick = { onClick(skill.id) },
                        modifier = Modifier.weight(1f),
                    )
                }
                if (twoColumn && pair.size == 1) {
                    Spacer(Modifier.weight(1f))
                }
            }
        }
    }
}

@Composable
private fun SkillCard(
    skill: SkillEntry,
    testTag: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = HarnessTokens.Colors
    val interactions = remember { MutableInteractionSource() }
    val hovered by interactions.collectIsHoveredAsState()
    Row(
        modifier
            .heightIn(min = 60.dp)
            .clip(RoundedCornerShape(16.dp))
            .background(if (hovered) colors.HoverBackground else Color.Transparent)
            .hoverable(interactions)
            .clickable(interactionSource = interactions, indication = null, role = Role.Button, onClick = onClick)
            .semantics { this.testTag = testTag }
            .padding(8.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        SkillIconTile(size = 40.dp, cornerRadius = 10.dp, iconSize = 18.dp, brandColorHex = skill.ui?.brandColorHex)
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
        if (skill.enabled) {
            HarnessIcon(
                HarnessIconName.Check,
                size = 16.dp,
                tint = colors.TextMuted.copy(alpha = 0.65f),
            )
        }
    }
}

@Composable
internal fun SkillIconTile(
    size: Dp,
    cornerRadius: Dp,
    iconSize: Dp,
    brandColorHex: String? = null,
    circular: Boolean = false,
) {
    val colors = HarnessTokens.Colors
    val shape = if (circular) CircleShape else RoundedCornerShape(cornerRadius)
    val accentTint = remember(brandColorHex) { parseSkillHexColor(brandColorHex) }
    val bg = accentTint?.copy(alpha = 0.14f) ?: if (circular) Color.Transparent else colors.SurfaceSecondary
    val borderColor = accentTint?.copy(alpha = 0.25f) ?: colors.BorderSubtle
    Box(
        Modifier
            .size(size)
            .clip(shape)
            .background(bg)
            .border(1.dp, borderColor, shape),
        contentAlignment = Alignment.Center,
    ) {
        HarnessIcon(
            HarnessIconName.Skill,
            size = iconSize,
            tint = accentTint ?: colors.TextSecondary,
        )
    }
}

@Composable
private fun SkillScopePill(
    label: String,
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
            .height(36.dp)
            .clip(RoundedCornerShape(999.dp))
            .background(bg)
            .hoverable(interactions)
            .clickable(interactionSource = interactions, indication = null, role = Role.Tab, onClick = onClick)
            .semantics {
                this.testTag = testTag
                this.selected = selected
            }
            .padding(horizontal = 16.dp),
        contentAlignment = Alignment.Center,
    ) {
        HarnessText(
            label,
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
private fun SkillAddButton(
    enabled: Boolean,
    onClick: () -> Unit,
) {
    val colors = HarnessTokens.Colors
    val interactions = remember { MutableInteractionSource() }
    val hovered by interactions.collectIsHoveredAsState()
    val bg = when {
        !enabled -> colors.InverseSurface.copy(alpha = 0.45f)
        hovered -> colors.InverseSurface.copy(alpha = 0.88f)
        else -> colors.InverseSurface
    }
    Box(
        Modifier
            .widthIn(min = 44.dp)
            .height(32.dp)
            .clip(RoundedCornerShape(999.dp))
            .background(bg)
            .hoverable(interactions, enabled = enabled)
            .clickable(
                interactionSource = interactions,
                indication = null,
                enabled = enabled,
                role = Role.Button,
                onClick = onClick,
            )
            .semantics {
                testTag = "skills-add-button"
                contentDescription = "添加"
                if (!enabled) disabled()
            }
            .padding(horizontal = 12.dp),
        contentAlignment = Alignment.Center,
    ) {
        HarnessText(
            "添加",
            style = MaterialTheme.typography.bodySmall.copy(
                fontSize = 13.sp,
                lineHeight = 18.sp,
                fontWeight = FontWeight.Medium,
            ),
            color = colors.OnInverse,
            maxLines = 1,
        )
    }
}

@Composable
private fun SkillToolbarIconButton(
    icon: HarnessIconName,
    description: String,
    testTag: String,
    enabled: Boolean,
    onClick: () -> Unit,
) {
    val colors = HarnessTokens.Colors
    val interactions = remember { MutableInteractionSource() }
    val hovered by interactions.collectIsHoveredAsState()
    Box(
        Modifier
            .size(32.dp)
            .clip(CircleShape)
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
                contentDescription = description
                if (!enabled) disabled()
            },
        contentAlignment = Alignment.Center,
    ) {
        HarnessIcon(
            icon,
            size = 16.dp,
            tint = if (enabled) colors.TextSecondary else colors.TextMuted.copy(alpha = 0.45f),
        )
    }
}

@Composable
private fun SkillsSearchPill(
    value: String,
    onValueChange: (String) -> Unit,
    placeholder: String,
    testTag: String,
    modifier: Modifier = Modifier,
) {
    val colors = HarnessTokens.Colors
    val interactions = remember { MutableInteractionSource() }
    val focused by interactions.collectIsFocusedAsState()
    val borderColor = if (focused) colors.Accent else colors.BorderSubtle
    Row(
        modifier
            .height(32.dp)
            .clip(RoundedCornerShape(999.dp))
            .background(colors.Canvas)
            .border(1.dp, borderColor, RoundedCornerShape(999.dp))
            .padding(horizontal = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        HarnessIcon(HarnessIconName.Search, size = 14.dp, tint = colors.TextMuted)
        Box(Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
            if (value.isEmpty()) {
                HarnessText(
                    placeholder,
                    style = MaterialTheme.typography.bodySmall.copy(fontSize = 13.sp, lineHeight = 18.sp),
                    color = colors.TextMuted,
                    maxLines = 1,
                )
            }
            BasicTextField(
                value = value,
                onValueChange = onValueChange,
                singleLine = true,
                textStyle = MaterialTheme.typography.bodySmall.copy(
                    fontSize = 13.sp,
                    lineHeight = 18.sp,
                    color = colors.Text,
                ),
                cursorBrush = SolidColor(colors.Accent),
                interactionSource = interactions,
                modifier = Modifier.fillMaxWidth().semantics { this.testTag = testTag },
            )
        }
        if (value.isNotEmpty()) {
            Box(
                Modifier
                    .size(18.dp)
                    .clip(CircleShape)
                    .clickable(role = Role.Button) { onValueChange("") }
                    .semantics {
                        this.testTag = "$testTag-clear"
                        contentDescription = "清除搜索"
                    },
                contentAlignment = Alignment.Center,
            ) {
                HarnessIcon(HarnessIconName.CloseCircleFilled, size = 14.dp, tint = colors.TextMuted)
            }
        }
    }
}

/**
 * Codex-aligned Skill Detail Modal (`04-skill-card-clicked.png` & `08-skill-modal-more-menu.png`):
 * - Top bar: `40dp` skill icon, blue enable switch, `···` overflow menu (`打开`, `在 Finder 中显示`, `复制 Markdown`), `×` close.
 * - Header: `<name> Skill` + description.
 * - Scrollable Markdown instructions card.
 * - Footer: soft-red `卸载` (when removable) and dark `立即试用` pill.
 */
@Composable
public fun SkillDetailDialog(
    skill: SkillEntry,
    canManage: Boolean,
    onDismiss: () -> Unit,
    onToggleEnabled: (Boolean) -> Unit,
    onRemove: () -> Unit,
    onTrySkill: (() -> Unit)? = null,
) {
    val colors = HarnessTokens.Colors
    val clipboard = LocalClipboardManager.current
    var moreMenuOpen by remember(skill.id) { mutableStateOf(false) }
    val markdown = remember(skill) {
        skill.markdownBody?.takeIf { it.isNotBlank() }
            ?: skill.summaryDescription.ifBlank { "暂无技能说明。" }
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Column(
            Modifier
                .widthIn(min = 360.dp, max = 580.dp)
                .heightIn(max = 640.dp)
                .padding(16.dp)
                .clip(RoundedCornerShape(20.dp))
                .background(colors.SurfaceElevated)
                .border(1.dp, colors.BorderSubtle, RoundedCornerShape(20.dp))
                .semantics { testTag = "skill-detail-dialog" }
                .padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            // Top bar: icon left, switch + `···` + `×` right
            Row(
                Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                SkillIconTile(size = 40.dp, cornerRadius = 10.dp, iconSize = 18.dp, brandColorHex = skill.ui?.brandColorHex)
                Spacer(Modifier.weight(1f))
                HarnessSwitch(
                    checked = skill.enabled,
                    onCheckedChange = onToggleEnabled,
                    contentDescription = if (skill.enabled) "禁用技能" else "启用技能",
                    enabled = canManage,
                    testTag = "skill-detail-switch",
                )
                Box {
                    SkillDialogIconButton(
                        icon = HarnessIconName.More,
                        description = "更多操作",
                        testTag = "skill-detail-more",
                        onClick = { moreMenuOpen = !moreMenuOpen },
                    )
                    androidx.compose.material3.DropdownMenu(
                        expanded = moreMenuOpen,
                        onDismissRequest = { moreMenuOpen = false },
                        shape = RoundedCornerShape(14.dp),
                        containerColor = colors.SurfaceElevated,
                        modifier = Modifier.semantics { testTag = "skill-detail-more-menu" },
                    ) {
                        androidx.compose.material3.DropdownMenuItem(
                            text = { HarnessText("复制 Markdown", style = MaterialTheme.typography.bodySmall) },
                            onClick = {
                                moreMenuOpen = false
                                clipboard.setText(AnnotatedString(markdown))
                            },
                            modifier = Modifier.semantics { testTag = "skill-detail-copy-markdown" },
                        )
                    }
                }
                SkillDialogIconButton(
                    icon = HarnessIconName.Close,
                    description = "关闭对话框",
                    testTag = "skill-detail-close",
                    onClick = onDismiss,
                )
            }

            // Title + Skill suffix + description
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    HarnessText(
                        skill.displayTitle,
                        Modifier.semantics { testTag = "skill-detail-title" },
                        style = MaterialTheme.typography.titleLarge.copy(
                            fontSize = 20.sp,
                            lineHeight = 26.sp,
                            fontWeight = FontWeight.SemiBold,
                        ),
                        color = colors.Text,
                        maxLines = 1,
                    )
                    HarnessText(
                        "Skill",
                        style = MaterialTheme.typography.titleLarge.copy(
                            fontSize = 20.sp,
                            lineHeight = 26.sp,
                            fontWeight = FontWeight.Normal,
                        ),
                        color = colors.TextMuted,
                        maxLines = 1,
                    )
                }
                if (skill.summaryDescription.isNotBlank()) {
                    HarnessText(
                        skill.summaryDescription,
                        style = MaterialTheme.typography.bodyMedium.copy(fontSize = 14.sp, lineHeight = 20.sp),
                        color = colors.TextMuted,
                    )
                }
            }

            // Scrollable Markdown instructions body
            Box(
                Modifier
                    .fillMaxWidth()
                    .weight(1f, fill = false)
                    .heightIn(min = 120.dp, max = 380.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(colors.SurfaceSecondary)
                    .border(1.dp, colors.BorderSubtle, RoundedCornerShape(14.dp))
                    .verticalScroll(rememberScrollState())
                    .padding(16.dp)
                    .semantics { testTag = "skill-detail-body" },
            ) {
                HarnessText(
                    markdown,
                    style = MaterialTheme.typography.bodySmall.copy(fontSize = 13.sp, lineHeight = 20.sp),
                    color = colors.Text,
                )
            }

            // Footer: soft-red 卸载 (left) + dark 立即试用 (right)
            Row(
                Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                if (skill.removable && canManage) {
                    val removeInteractions = remember { MutableInteractionSource() }
                    val removeHovered by removeInteractions.collectIsHoveredAsState()
                    Box(
                        Modifier
                            .height(28.dp)
                            .clip(RoundedCornerShape(999.dp))
                            .background(colors.Danger.copy(alpha = if (removeHovered) 0.16f else 0.10f))
                            .hoverable(removeInteractions)
                            .clickable(
                                interactionSource = removeInteractions,
                                indication = null,
                                role = Role.Button,
                                onClick = onRemove,
                            )
                            .semantics { testTag = "skill-detail-uninstall" }
                            .padding(horizontal = 12.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        HarnessText(
                            "卸载",
                            style = MaterialTheme.typography.bodySmall.copy(
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Medium,
                            ),
                            color = colors.Danger,
                            maxLines = 1,
                        )
                    }
                }
                Spacer(Modifier.weight(1f))
                if (onTrySkill != null) {
                    val tryInteractions = remember { MutableInteractionSource() }
                    val tryHovered by tryInteractions.collectIsHoveredAsState()
                    Box(
                        Modifier
                            .height(28.dp)
                            .clip(RoundedCornerShape(999.dp))
                            .background(colors.InverseSurface.copy(alpha = if (tryHovered) 0.88f else 1f))
                            .hoverable(tryInteractions)
                            .clickable(
                                interactionSource = tryInteractions,
                                indication = null,
                                role = Role.Button,
                                onClick = onTrySkill,
                            )
                            .semantics { testTag = "skill-detail-try" }
                            .padding(horizontal = 14.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        HarnessText(
                            "立即试用",
                            style = MaterialTheme.typography.bodySmall.copy(
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Medium,
                            ),
                            color = colors.OnInverse,
                            maxLines = 1,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun SkillDialogIconButton(
    icon: HarnessIconName,
    description: String,
    testTag: String,
    onClick: () -> Unit,
) {
    val colors = HarnessTokens.Colors
    val interactions = remember { MutableInteractionSource() }
    val hovered by interactions.collectIsHoveredAsState()
    Box(
        Modifier
            .size(28.dp)
            .clip(CircleShape)
            .background(if (hovered) colors.HoverBackground else Color.Transparent)
            .hoverable(interactions)
            .clickable(interactionSource = interactions, indication = null, role = Role.Button, onClick = onClick)
            .semantics {
                this.testTag = testTag
                contentDescription = description
            },
        contentAlignment = Alignment.Center,
    ) {
        HarnessIcon(icon, size = 15.dp, tint = colors.TextSecondary)
    }
}

private fun parseSkillHexColor(hex: String?): Color? {
    val cleaned = hex?.trim()?.removePrefix("#") ?: return null
    val rgb = cleaned.toLongOrNull(16) ?: return null
    return when (cleaned.length) {
        6 -> Color((0xFF000000L or rgb).toInt())
        8 -> Color(rgb.toInt())
        else -> null
    }
}
