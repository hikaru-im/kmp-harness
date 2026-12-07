package im.hikaru.harness.client.page

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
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
import androidx.compose.ui.input.key.*
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import im.hikaru.harness.client.settings.*
import im.hikaru.harness.ui.foundation.*

@Composable
public fun SettingsAppearancePage(
    state: AppearanceState,
    onChange: (AppearanceSettings) -> Unit,
    onRetry: () -> Unit,
    defaultAdvancedExpanded: Boolean = false,
) {
    val settings = state.settings
    val enabled = state.canEdit
    val systemDark = harnessSystemInDarkTheme()
    val currentMode = if (settings.mode == AppearanceMode.System) {
        if (systemDark) AppearanceMode.Dark else AppearanceMode.Light
    } else settings.mode
    var advanced by remember { mutableStateOf(defaultAdvancedExpanded) }
    var separateModes by remember { mutableStateOf(false) }
    var importOpen by remember { mutableStateOf(false) }
    var importDraft by remember { mutableStateOf("") }
    var pendingImport by remember { mutableStateOf<Pair<AppearanceSettings, AppearanceMode>?>(null) }
    var importOutcome by remember { mutableStateOf(0L) }
    val toasts = LocalHarnessToastState.current
    val clipboard = LocalClipboardManager.current
    var lastReported by remember { mutableStateOf(0L) }

    LaunchedEffect(state.outcomeRevision, state.settings, state.saveError, pendingImport) {
        val (candidate, importedMode) = pendingImport ?: return@LaunchedEffect
        if (state.outcomeRevision <= importOutcome || state.outcomeRevision == lastReported) return@LaunchedEffect
        lastReported = state.outcomeRevision
        if (state.saveError != null) {
            toasts?.show(themeOutcome("无法导入", importedMode), isError = true)
        } else if (state.settings == candidate) {
            importOpen = false; pendingImport = null
            toasts?.show(themeOutcome("已导入", importedMode))
        }
    }
    LaunchedEffect(state.outcomeRevision, state.saveError, pendingImport) {
        if (pendingImport == null && state.outcomeRevision > 0 && state.outcomeRevision != lastReported) {
            lastReported = state.outcomeRevision
            state.saveError?.let { toasts?.show(it, isError = true) }
        }
    }
    fun changeVariant(mode: AppearanceMode, transform: (AppearanceVariant) -> AppearanceVariant) {
        onChange(settings.withVariant(mode, transform(settings.variant(mode))))
    }

    val colors = HarnessTokens.Colors

    SettingsFormFrame(
        title = "外观",
        testTag = "settings-appearance-title",
        subtitle = "选择应用中显示的颜色和字体",
    ) {
        if (state.loading) HarnessText("正在读取外观设置…", color = colors.TextMuted)
        if (!state.loaded && !state.loading && state.loadError == null) {
            CodexSettingsPillButton("重新读取外观设置", onRetry, testTag = "appearance-reload")
        }
        val error = state.loadError
        if (error != null) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                HarnessText(error, Modifier.semantics { testTag = "appearance-load-error" }, color = colors.Danger)
                CodexSettingsPillButton("重试", onRetry, enabled = !state.loading && !state.saving, testTag = "appearance-retry")
            }
        }
        if (state.saving) HarnessText("正在保存…", color = colors.TextMuted)

        // Codex `视觉风格` section (`sec-外观.png`): frameless flat rows with hairline separators
        SettingsFormSection("视觉风格") {
            SettingsFormCard {
                SettingsFormRow(
                    label = "颜色模式",
                    description = "使用浅色或深色模式，或跟随系统设置",
                    showDivider = true,
                ) {
                    ModePreviews(settings.mode, enabled) { onChange(settings.copy(mode = it)) }
                }

                // `主题` row with inline Import & Copy icon buttons + Preset pill dropdown (`sec-外观.png`)
                SettingsFormRow(
                    label = "主题",
                    description = "先选择一个预设，再调整其颜色和字体",
                    showDivider = true,
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        AppearanceToolbarIconButton(
                            icon = HarnessIconName.Download,
                            contentDescription = "导入主题",
                            enabled = enabled,
                            testTag = "appearance-import",
                            onClick = { importOpen = true; importDraft = ""; pendingImport = null },
                        )
                        AppearanceToolbarIconButton(
                            icon = HarnessIconName.Copy,
                            contentDescription = "复制主题",
                            enabled = enabled,
                            testTag = "appearance-copy",
                            onClick = {
                                try {
                                    clipboard.setText(AnnotatedString(AppearanceThemeCodec.encode(currentMode, settings.variant(currentMode))))
                                    toasts?.show(themeOutcome("已复制", currentMode))
                                } catch (_: Exception) {
                                    toasts?.show(themeOutcome("无法复制", currentMode), isError = true)
                                }
                            },
                        )
                        val currentPreset = AppearancePreset.matching(settings.variant(currentMode))
                        SettingsFormSelect(
                            value = currentPreset,
                            options = AppearancePreset.entries,
                            label = { it.label },
                            enabled = enabled,
                            testTag = "appearance-theme-preset",
                            menuWidth = 180.dp,
                            leading = {
                                Box(
                                    Modifier.size(18.dp)
                                        .clip(CircleShape)
                                        .background(Color(0xFF0285FF).copy(alpha = 0.16f)),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    HarnessText(
                                        "Aa",
                                        color = Color(0xFF0285FF),
                                        style = MaterialTheme.typography.labelSmall.copy(
                                            fontSize = 10.sp,
                                            lineHeight = 12.sp,
                                            fontWeight = FontWeight.SemiBold,
                                        ),
                                        maxLines = 1,
                                    )
                                }
                            },
                            onSelect = { preset ->
                                preset.applyTo?.let { apply -> changeVariant(currentMode, apply) }
                            },
                        )
                    }
                }

                key(currentMode) {
                    VisualThemeFields(currentMode, settings.variant(currentMode), enabled) { transform ->
                        changeVariant(currentMode, transform)
                    }
                }
            }
        }

        // Collapsible `高级 >` / `高级 ⌄` section (`sec-外观.png`)
        Column(Modifier.fillMaxWidth()) {
            val advInteraction = remember { MutableInteractionSource() }
            val advHovered by advInteraction.collectIsHoveredAsState()
            Row(
                Modifier.fillMaxWidth().padding(bottom = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Row(
                    Modifier.height(30.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .background(if (advHovered) colors.HoverBackground else Color.Transparent)
                        .hoverable(advInteraction)
                        .clickable(interactionSource = advInteraction, indication = null, role = Role.Button) {
                            advanced = !advanced
                        }
                        .semantics {
                            testTag = "appearance-advanced-toggle"
                            stateDescription = if (advanced) "已展开" else "已折叠"
                        }
                        .padding(horizontal = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    HarnessText(
                        "高级",
                        color = colors.TextSecondary,
                        style = MaterialTheme.typography.bodyMedium.copy(fontSize = 14.sp, lineHeight = 20.sp),
                    )
                    HarnessIcon(
                        if (advanced) HarnessIconName.ChevronDown else HarnessIconName.ChevronRight,
                        tint = colors.TextMuted,
                        size = 14.dp,
                    )
                }
                if (advanced && (settings != settings.resetAdvanced() || separateModes)) {
                    CodexSettingsPillButton(
                        text = "重置",
                        onClick = { onChange(settings.resetAdvanced()) },
                        enabled = enabled,
                        testTag = "appearance-reset",
                    )
                }
            }
            HorizontalDivider(thickness = 1.dp, color = colors.BorderSubtle)

            if (advanced) {
                SettingsFormCard {
                    NumberRow(
                        label = "界面字号",
                        value = settings.uiFontSize,
                        range = 11..16,
                        enabled = enabled,
                        tag = "appearance-ui-size",
                        description = "调整 Harness 的基础字号",
                        suffix = "px",
                        showDivider = true,
                    ) { onChange(settings.copy(uiFontSize = it)) }
                    NumberRow(
                        label = "代码字体大小",
                        value = settings.codeFontSize,
                        range = 8..24,
                        enabled = enabled,
                        tag = "appearance-code-size",
                        description = "调整聊天和差异视图中代码使用的基础字号",
                        suffix = "px",
                        showDivider = true,
                    ) { onChange(settings.copy(codeFontSize = it)) }
                    SettingsFormRow("减少动态效果", "减少动画效果或匹配系统设置", showDivider = true) {
                        CodexSegmentedControl(
                            value = settings.reducedMotion,
                            options = AppearanceMotion.entries,
                            label = {
                                when (it) {
                                    AppearanceMotion.System -> "系统"
                                    AppearanceMotion.On -> "开启"
                                    AppearanceMotion.Off -> "关闭"
                                }
                            },
                            enabled = enabled,
                            testTag = "appearance-motion",
                            onSelect = { onChange(settings.copy(reducedMotion = it)) },
                        )
                    }
                    SettingsFormRow("分别设置浅色和深色模式", "分别选择各自的主题、颜色和字体", showDivider = true) {
                        HarnessSwitch(
                            separateModes,
                            { separateModes = it },
                            "分别设置浅色和深色模式",
                            enabled = enabled,
                            testTag = "appearance-separate-modes",
                        )
                    }
                }
                val modes = if (separateModes) listOf(AppearanceMode.Light, AppearanceMode.Dark) else listOf(currentMode)
                modes.forEach { mode ->
                    key(mode) {
                        Spacer(Modifier.height(16.dp))
                        if (separateModes) {
                            SettingsFormSection(mode.label() + "主题") {
                                SettingsFormCard {
                                    AdvancedThemeFields(mode, settings.variant(mode), enabled) { transform ->
                                        changeVariant(mode, transform)
                                    }
                                }
                            }
                        } else {
                            SettingsFormCard {
                                AdvancedThemeFields(mode, settings.variant(mode), enabled) { transform ->
                                    changeVariant(mode, transform)
                                }
                            }
                        }
                    }
                }
                SettingsFormCard {
                    SettingsFormRow("半透明侧边栏", "让背景透过侧边栏显示", showDivider = true) {
                        HarnessSwitch(false, {}, "半透明侧边栏", enabled = false, testTag = "appearance-translucent-sidebar")
                    }
                    SettingsFormRow("差异标记", "使用颜色或 +/− 标记显示更改", showDivider = true) {
                        CodexSegmentedControl(
                            value = settings.diffStyle,
                            options = AppearanceDiffStyle.entries,
                            label = { if (it == AppearanceDiffStyle.Color) "颜色" else "+/-" },
                            enabled = enabled,
                            testTag = "appearance-diff-style",
                            onSelect = { onChange(settings.copy(diffStyle = it)) },
                        )
                    }
                    SettingsFormRow("使用指针光标", "悬停交互元素时切换为指针光标", showDivider = true) {
                        HarnessSwitch(
                            settings.usePointerCursors,
                            { onChange(settings.copy(usePointerCursors = it)) },
                            "使用指针光标",
                            enabled = enabled,
                            testTag = "appearance-pointer",
                        )
                    }
                    SettingsFormRow("Dock 图标", "选择应用在 Dock 中使用的图标", showDivider = true) {
                        HarnessSelectTrigger("默认", {}, enabled = false, testTag = "appearance-dock-icon")
                    }
                    SettingsFormRow("字体平滑", "使用 macOS 原生字体抗锯齿", showDivider = true) {
                        HarnessSwitch(
                            settings.fontSmoothing,
                            {},
                            "字体平滑",
                            enabled = false,
                            testTag = "appearance-smoothing",
                        )
                    }
                }
            }
        }
    }

    HarnessDialog(importOpen, { if (!state.saving) { importOpen = false; pendingImport = null } }, "导入主题") {
        val decoded = runCatching { AppearanceThemeCodec.decode(importDraft) }.getOrNull()
        Box(
            Modifier.fillMaxWidth()
                .heightIn(min = 112.dp, max = 180.dp)
                .clip(RoundedCornerShape(16.dp))
                .border(BorderStroke(1.dp, colors.Border), RoundedCornerShape(16.dp))
                .padding(horizontal = 14.dp, vertical = 12.dp),
        ) {
            if (importDraft.isEmpty()) {
                HarnessText(
                    "粘贴主题配置字符串…",
                    color = colors.TextMuted,
                    style = MaterialTheme.typography.bodyMedium.copy(fontSize = 14.sp, lineHeight = 20.sp),
                )
            }
            BasicTextField(
                value = importDraft,
                onValueChange = { importDraft = it; pendingImport = null },
                enabled = enabled,
                textStyle = MaterialTheme.typography.bodyMedium.copy(
                    fontSize = 14.sp,
                    lineHeight = 20.sp,
                    color = if (enabled) colors.Text else colors.TextDisabled,
                ),
                cursorBrush = SolidColor(colors.Text),
                modifier = Modifier.fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .semantics { testTag = "appearance-import-input" },
            )
        }
        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp, Alignment.End),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (state.saveError != null && pendingImport != null) {
                CodexSettingsPillButton("重试保存", onRetry, enabled = enabled, height = 36.dp, testTag = "appearance-import-retry")
            }
            CodexSettingsPillButton("取消", { importOpen = false; pendingImport = null }, enabled = !state.saving, height = 36.dp)
            CodexSettingsPillButton(
                text = "导入主题",
                onClick = {
                    val share = decoded ?: return@CodexSettingsPillButton
                    val candidate = settings.withVariant(share.mode, share.theme)
                    importOutcome = state.outcomeRevision; pendingImport = candidate to share.mode
                    onChange(candidate)
                },
                enabled = enabled && decoded != null,
                primary = true,
                height = 36.dp,
                testTag = "appearance-import-confirm",
            )
        }
    }
}

private enum class AppearancePreset(
    val label: String,
    val applyTo: ((AppearanceVariant) -> AppearanceVariant)?,
) {
    Default("Harness", { it.copy(accent = null, background = null, foreground = null) }),
    Custom("自定义", null);

    companion object {
        fun matching(variant: AppearanceVariant): AppearancePreset =
            if (variant.accent == null && variant.background == null && variant.foreground == null) Default else Custom
    }
}

@Composable
private fun AppearanceToolbarIconButton(
    icon: HarnessIconName,
    contentDescription: String,
    enabled: Boolean,
    testTag: String,
    onClick: () -> Unit,
) {
    val colors = HarnessTokens.Colors
    val interaction = remember { MutableInteractionSource() }
    val hovered by interaction.collectIsHoveredAsState()
    Box(
        Modifier.size(32.dp)
            .clip(CircleShape)
            .background(if (hovered && enabled) colors.HoverBackground else Color.Transparent)
            .hoverable(interaction, enabled = enabled)
            .clickable(enabled = enabled, interactionSource = interaction, indication = null, role = Role.Button, onClick = onClick)
            .semantics {
                this.testTag = testTag
                this.contentDescription = contentDescription
                if (!enabled) disabled()
            },
        contentAlignment = Alignment.Center,
    ) {
        HarnessIcon(icon, tint = if (enabled) colors.TextSecondary else colors.TextDisabled, size = 16.dp)
    }
}

private fun themeOutcome(prefix: String, mode: AppearanceMode): String =
    prefix + " " + (if (mode == AppearanceMode.Dark) "深色" else "浅色") + " 主题"

private fun AppearanceMode.label(): String = when (this) {
    AppearanceMode.System -> "系统"
    AppearanceMode.Light -> "浅色"
    AppearanceMode.Dark -> "深色"
}

private fun AppearanceMode.slug(): String = name.lowercase()

private fun AppearanceFont.label(): String = when (this) {
    AppearanceFont.System -> "系统"
    AppearanceFont.Sans -> "无衬线"
    AppearanceFont.Serif -> "衬线"
    AppearanceFont.Monospace -> "等宽"
}

private fun AppearanceFontStyle.label(): String = when (this) {
    AppearanceFontStyle.Regular -> "常规"
    AppearanceFontStyle.Medium -> "中等"
    AppearanceFontStyle.Bold -> "粗体"
    AppearanceFontStyle.Italic -> "斜体"
}

@Composable
private fun ModePreviews(value: AppearanceMode, enabled: Boolean, onSelect: (AppearanceMode) -> Unit) {
    val colors = HarnessTokens.Colors
    val selectedBorder = if (colors.Accent == Color(0xFF8AB4F8)) Color(0xFF0285FF) else colors.Accent
    Row(Modifier.selectableGroup(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        AppearanceMode.entries.forEach { mode ->
            val interaction = remember { MutableInteractionSource() }
            val focused by interaction.collectIsFocusedAsState()
            val isSelected = mode == value
            val borderColor = when {
                focused -> colors.BorderFocused
                isSelected -> selectedBorder
                else -> colors.Border
            }
            Box(
                Modifier.size(width = 80.dp, height = 56.dp)
                    .harnessPointer(enabled)
                    .clip(RoundedCornerShape(12.dp))
                    .border(if (isSelected || focused) 2.dp else 1.dp, borderColor, RoundedCornerShape(12.dp))
                    .selectable(
                        selected = isSelected,
                        interactionSource = interaction,
                        indication = null,
                        enabled = enabled,
                        role = Role.RadioButton,
                        onClick = { onSelect(mode) },
                    )
                    .onPreviewKeyEvent { event ->
                        if (enabled && event.type == KeyEventType.KeyDown && event.key in listOf(Key.DirectionLeft, Key.DirectionRight, Key.MoveHome, Key.MoveEnd)) {
                            val options = AppearanceMode.entries
                            val index = when (event.key) {
                                Key.MoveHome -> 0
                                Key.MoveEnd -> 2
                                Key.DirectionLeft -> (value.ordinal + 2) % 3
                                else -> (value.ordinal + 1) % 3
                            }
                            onSelect(options[index]); true
                        } else false
                    }
                    .semantics {
                        testTag = "appearance-mode-" + mode.slug()
                        contentDescription = mode.label()
                    }
                    .padding(3.dp)
                    .clip(RoundedCornerShape(9.dp)),
            ) {
                Row(Modifier.fillMaxSize()) {
                    if (mode == AppearanceMode.System) {
                        Box(Modifier.weight(1f)) { MiniThemePreview(false, selectedBorder) }
                        Box(Modifier.weight(1f)) { MiniThemePreview(true, selectedBorder) }
                    } else {
                        MiniThemePreview(mode == AppearanceMode.Dark, selectedBorder)
                    }
                }
            }
        }
    }
}

@Composable
private fun MiniThemePreview(dark: Boolean, accent: Color) {
    Row(Modifier.fillMaxSize()) {
        Box(Modifier.weight(1f).fillMaxHeight().background(if (dark) Color(0xFF1F1F1F) else Color(0xFFF3F3F3)))
        Column(
            Modifier.weight(2.6f).fillMaxHeight().background(if (dark) Color(0xFF2B2B2B) else Color.White).padding(6.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Box(Modifier.fillMaxWidth(0.75f).height(3.dp).background(if (dark) Color(0xFF707070) else Color(0xFFCCCCCC), CircleShape))
            Box(Modifier.fillMaxWidth(0.95f).height(3.dp).background(accent.copy(alpha = 0.75f), CircleShape))
            Box(Modifier.fillMaxWidth(0.55f).height(3.dp).background(if (dark) Color(0xFF555555) else Color(0xFFDDDDDD), CircleShape))
        }
    }
}

private fun parseHexOrFallback(hex: String?, fallback: Color): Color {
    val clean = hex?.trim()?.removePrefix("#") ?: return fallback
    if (clean.length != 6) return fallback
    return runCatching { Color((0xFF000000L or clean.toLong(16)).toInt()) }.getOrDefault(fallback)
}

@Composable
private fun VisualThemeFields(
    mode: AppearanceMode,
    theme: AppearanceVariant,
    enabled: Boolean,
    onChange: ((AppearanceVariant) -> AppearanceVariant) -> Unit,
) {
    val suffix = mode.slug()
    val dark = mode == AppearanceMode.Dark
    val colors = HarnessTokens.Colors

    data class ColorRowSpec(
        val key: String,
        val label: String,
        val description: String,
        val value: String?,
        val placeholder: String,
        val defaultSwatch: Color,
    )

    val specs = listOf(
        ColorRowSpec("accent", "强调色", "设置高亮显示和选中控件的颜色", theme.accent, "默认", if (dark) Color.White else Color(0xFF0169CC)),
        ColorRowSpec("background", "背景", "设置应用内容的背景颜色", theme.background, if (dark) "#181818" else "#FFFFFF", if (dark) Color(0xFF181818) else Color.White),
        ColorRowSpec("foreground", "前景", "选择主要文本颜色", theme.foreground, if (dark) "#FFFFFF" else "#0D0D0D", if (dark) Color.White else Color(0xFF0D0D0D)),
    )

    specs.forEachIndexed { index, spec ->
        val swatchColor = parseHexOrFallback(spec.value, spec.defaultSwatch)
        SettingsFormRow(spec.label, spec.description, showDivider = true) {
            SettingsFormInput(
                value = spec.value.orEmpty(),
                enabled = enabled,
                testTag = "appearance-color-${spec.key}-$suffix",
                placeholder = spec.placeholder,
                leading = {
                    Box(
                        Modifier.size(10.dp)
                            .clip(CircleShape)
                            .background(swatchColor)
                            .border(0.75.dp, colors.BorderStrong, CircleShape),
                    )
                },
                minWidth = 104.dp,
                maxWidth = 128.dp,
                validate = { if (it.isBlank() || Regex("#[0-9a-fA-F]{6}").matches(it.trim())) null else "请输入 #RRGGBB" },
                onCommit = { raw ->
                    val parsed = raw.trim().ifEmpty { null }
                    onChange {
                        when (index) {
                            0 -> it.copy(accent = parsed)
                            1 -> it.copy(background = parsed)
                            else -> it.copy(foreground = parsed)
                        }
                    }
                },
            )
        }
    }

    SettingsFormRow("字体", "设置菜单和控件的字体", showDivider = true) {
        SettingsFormSelect(
            value = theme.uiFont,
            options = AppearanceFont.entries,
            label = { it.label() },
            enabled = enabled,
            testTag = "appearance-ui-font-$suffix",
            menuWidth = 160.dp,
        ) { font -> onChange { it.copy(uiFont = font) } }
    }
}

@Composable
private fun AdvancedThemeFields(
    mode: AppearanceMode,
    theme: AppearanceVariant,
    enabled: Boolean,
    onChange: ((AppearanceVariant) -> AppearanceVariant) -> Unit,
) {
    val suffix = mode.slug()
    SettingsFormRow("界面字体样式", "调整界面文字的粗细和样式", showDivider = true) {
        SettingsFormSelect(theme.uiFontStyle, AppearanceFontStyle.entries, { it.label() }, enabled, "appearance-ui-style-$suffix", menuWidth = 160.dp) { style ->
            onChange { it.copy(uiFontStyle = style) }
        }
    }
    SettingsFormRow("内容字体", "设置聊天消息和页面的字体", showDivider = true) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            SettingsFormSelect(theme.contentFont, AppearanceFont.entries, { it.label() }, enabled, "appearance-content-font-$suffix", menuWidth = 160.dp) { font ->
                onChange { it.copy(contentFont = font) }
            }
            SettingsFormSelect(theme.contentFontStyle, AppearanceFontStyle.entries, { it.label() }, enabled, "appearance-content-style-$suffix", menuWidth = 120.dp) { style ->
                onChange { it.copy(contentFontStyle = style) }
            }
        }
    }
    SettingsFormRow("代码字体", "设置代码字体", showDivider = true) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            SettingsFormSelect(theme.codeFont, AppearanceFont.entries, { it.label() }, enabled, "appearance-code-font-$suffix", menuWidth = 160.dp) { font ->
                onChange { it.copy(codeFont = font) }
            }
            SettingsFormSelect(theme.codeFontStyle, AppearanceFontStyle.entries, { it.label() }, enabled, "appearance-code-style-$suffix", menuWidth = 120.dp) { style ->
                onChange { it.copy(codeFontStyle = style) }
            }
        }
    }
    NumberRow("对比度", theme.contrast, 0..100, enabled, "appearance-contrast-$suffix", description = "调整文字和控件与背景的对比度", showDivider = true) { value ->
        onChange { it.copy(contrast = value) }
    }
}

@Composable
private fun NumberRow(
    label: String,
    value: Int,
    range: IntRange,
    enabled: Boolean,
    tag: String,
    description: String? = null,
    suffix: String? = null,
    showDivider: Boolean = false,
    onChange: (Int) -> Unit,
) {
    var draft by remember(value) { mutableStateOf(value.toString()) }
    var attempted by remember(value) { mutableStateOf(false) }
    val errorMessage = if (attempted && draft.toIntOrNull()?.let { it in range } != true) {
        "请输入 ${range.first}–${range.last} 的整数"
    } else null
    val commit = {
        if (enabled) {
            attempted = true
            draft.toIntOrNull()?.takeIf { it in range && it != value }?.let(onChange)
        }
    }
    SettingsFormRow(label, description, showDivider = showDivider) {
        Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                CodexSettingsTextField(
                    value = draft,
                    onValueChange = { draft = it },
                    placeholder = value.toString(),
                    enabled = enabled,
                    testTag = tag,
                    isError = errorMessage != null,
                    modifier = Modifier.width(72.dp).semantics { if (errorMessage != null) error(errorMessage) },
                    onCommit = commit,
                )
                suffix?.let {
                    HarnessText(
                        it,
                        color = HarnessTokens.Colors.TextMuted,
                        style = MaterialTheme.typography.bodySmall.copy(fontSize = 13.sp),
                    )
                }
            }
            errorMessage?.let {
                HarnessText(
                    it,
                    color = HarnessTokens.Colors.Danger,
                    style = MaterialTheme.typography.bodySmall.copy(fontSize = 12.sp),
                )
            }
        }
    }
}
