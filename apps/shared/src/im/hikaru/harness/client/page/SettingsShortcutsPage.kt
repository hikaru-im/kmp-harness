package im.hikaru.harness.client.page

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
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
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import im.hikaru.harness.client.settings.*
import im.hikaru.harness.ui.foundation.*
import kotlinx.coroutines.launch

private enum class ShortcutCategory(val label: String) {
    All("全部"),
    Chat("聊天"),
    Navigation("导航"),
    Window("窗口"),
}

private fun ShortcutCommand.category(): ShortcutCategory = when (this) {
    ShortcutCommand.FindInConversation, ShortcutCommand.OpenQuickChat, ShortcutCommand.SearchFiles -> ShortcutCategory.Chat
    ShortcutCommand.CloseWindow -> ShortcutCategory.Window
    ShortcutCommand.Settings, ShortcutCommand.ShowKeyboardShortcuts, ShortcutCommand.ToggleSidebar,
    ShortcutCommand.NavigateBack, ShortcutCommand.ManageTasks -> ShortcutCategory.Navigation
}

/** Only executable commands from the static registry appear here. */
@Composable
public fun SettingsShortcutsPage(
    repository: ShortcutsRepository,
    globalHotkeyState: GlobalHotkeyState = GlobalHotkeyState(),
) {
    val state by repository.state.collectAsState()
    val scope = rememberCoroutineScope()
    var query by remember { mutableStateOf("") }
    var selectedCategory by remember { mutableStateOf(ShortcutCategory.All) }
    val pageFocus = remember { FocusRequester() }
    val searchFocus = remember { FocusRequester() }
    val saveFocus = remember { FocusRequester() }
    var restoreFocus by remember { mutableStateOf(searchFocus) }
    var captureWasActive by remember { mutableStateOf(false) }
    var editorWasActive by remember { mutableStateOf(false) }
    val standalone = LocalShortcutsEventRoot.current !== repository.input
    DisposableEffect(repository) {
        onDispose {
            repository.cancelCapture()
            repository.stopKeySearch()
            repository.cancelReset()
            if (standalone) repository.input.releaseAll()
        }
    }
    LaunchedEffect(state.capture, state.editor) {
        if (state.editor != null) editorWasActive = true
        if (state.capture != ShortcutCaptureMode.None) {
            captureWasActive = true
            pageFocus.requestFocus()
        } else if (captureWasActive) {
            captureWasActive = false
            if (state.editor != null) saveFocus.requestFocus() else {
                editorWasActive = false
                restoreFocus.requestFocus()
            }
        } else if (state.editor == null && editorWasActive) {
            editorWasActive = false
            restoreFocus.requestFocus()
        }
    }
    val visible = ShortcutRegistry.commands.filter { command ->
        val categoryMatches = selectedCategory == ShortcutCategory.All || command.category() == selectedCategory
        val textMatches = query.isBlank() || (command.label + " " + command.description + " " + command.name).contains(query, ignoreCase = true)
        val keyMatches = state.keyQuery?.let { it in state.settings.bindings(command, state.platform) } ?: true
        categoryMatches && textMatches && keyMatches
    }
    val colors = HarnessTokens.Colors
    val isDark = colors.Canvas.luminance() < 0.5f
    val showGlobalHotkeyStrip = globalHotkeyState.chord != null || globalHotkeyState.message != null ||
        globalHotkeyState.status != GlobalHotkeyStatus.Disabled

    Column(
        Modifier.fillMaxSize().focusRequester(pageFocus)
            .onFocusChanged { if (standalone && !it.hasFocus) repository.input.releaseAll() }
            .onPreviewKeyEvent { standalone && repository.input.preview(it.toShortcutInput()) }
            .onKeyEvent { standalone && repository.input.dispatch(it.toShortcutInput()) }
            .focusable().semantics { testTag = "shortcuts-key-target" },
    ) {
        SettingsFormFrame(
            title = "键盘快捷键",
            testTag = "settings-shortcuts-title",
            subtitle = "查看并更改键盘快捷键",
            headerAction = if (state.settings.overrides.isNotEmpty()) {
                {
                    CodexSettingsPillButton(
                        text = "全部重置为默认值",
                        onClick = repository::requestReset,
                        enabled = state.canEdit && state.editor == null,
                        testTag = "shortcuts-reset-all",
                    )
                }
            } else null,
        ) {
            // Codex search bar with embedded trailing key-search icon + category pills
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                val searchEnabled = !state.saving && state.editor == null && !state.resetConfirmation && state.capture == ShortcutCaptureMode.None
                val keySearchEnabled = state.platform != ShortcutPlatform.Unavailable && !state.saving && state.editor == null && !state.resetConfirmation
                val keySearchActive = state.capture == ShortcutCaptureMode.Search
                Row(
                    Modifier.fillMaxWidth()
                        .height(40.dp)
                        .clip(CircleShape)
                        .background(if (isDark) Color(0xFF262626) else colors.SurfaceSecondary)
                        .border(BorderStroke(1.dp, if (keySearchActive) colors.BorderFocused else colors.Border), CircleShape)
                        .padding(start = 14.dp, end = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    HarnessIcon(HarnessIconName.Search, tint = colors.TextMuted, size = 15.dp)
                    BasicTextField(
                        value = query,
                        onValueChange = { query = it },
                        enabled = searchEnabled,
                        singleLine = true,
                        textStyle = MaterialTheme.typography.bodyMedium.copy(
                            fontSize = 13.sp,
                            lineHeight = 18.sp,
                            color = if (searchEnabled) colors.Text else colors.TextDisabled,
                        ),
                        cursorBrush = SolidColor(colors.Text),
                        modifier = Modifier.weight(1f).semantics {
                            testTag = "shortcuts-search"
                            contentDescription = "搜索快捷键"
                        },
                        decorationBox = { inner ->
                            Box(contentAlignment = Alignment.CenterStart) {
                                if (query.isEmpty()) {
                                    HarnessText(
                                        "搜索快捷键",
                                        color = colors.TextMuted,
                                        style = MaterialTheme.typography.bodyMedium.copy(fontSize = 13.sp, lineHeight = 18.sp),
                                        maxLines = 1,
                                    )
                                }
                                inner()
                            }
                        },
                    )
                    if (query.isNotEmpty() && searchEnabled) {
                        CodexSettingsIconButton(
                            icon = HarnessIconName.Close,
                            contentDescription = "清空搜索",
                            onClick = { query = "" },
                            size = 24.dp,
                            iconSize = 12.dp,
                            testTag = "shortcuts-search-clear",
                        )
                    }
                    CodexSettingsIconButton(
                        icon = HarnessIconName.PanelAdd,
                        contentDescription = if (keySearchActive) "结束按键搜索" else "按键搜索",
                        onClick = {
                            restoreFocus = searchFocus
                            if (keySearchActive) repository.stopKeySearch() else repository.startKeySearch()
                        },
                        modifier = Modifier.focusRequester(searchFocus),
                        enabled = keySearchEnabled,
                        active = keySearchActive,
                        size = 28.dp,
                        iconSize = 14.dp,
                        testTag = "shortcuts-key-search",
                    )
                }

                // Category filter pills (`全部` / `聊天` / `导航` / `窗口`) matching Codex
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    ShortcutCategory.entries.forEach { category ->
                        val active = selectedCategory == category
                        val chipInteraction = remember { MutableInteractionSource() }
                        val chipHovered by chipInteraction.collectIsHoveredAsState()
                        val chipBg = when {
                            active -> colors.InverseSurface
                            chipHovered -> colors.Text.copy(alpha = if (isDark) 0.14f else 0.10f)
                            else -> colors.Text.copy(alpha = if (isDark) 0.08f else 0.06f)
                        }
                        val chipFg = if (active) colors.OnInverse else colors.TextSecondary
                        Box(
                            Modifier
                                .height(28.dp)
                                .harnessPointer(true)
                                .clip(CircleShape)
                                .background(chipBg)
                                .hoverable(chipInteraction)
                                .clickable(interactionSource = chipInteraction, indication = null, role = Role.Tab) {
                                    selectedCategory = category
                                }
                                .semantics {
                                    testTag = "shortcuts-category-${category.name.lowercase()}"
                                    selected = active
                                }
                                .padding(horizontal = 12.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            HarnessText(
                                category.label,
                                color = chipFg,
                                style = MaterialTheme.typography.labelMedium.copy(
                                    fontSize = 13.sp,
                                    lineHeight = 18.sp,
                                    fontWeight = if (active) FontWeight.Medium else FontWeight.Normal,
                                ),
                                maxLines = 1,
                            )
                        }
                    }
                }

                if (keySearchActive) {
                    HarnessText(
                        state.keyQuery?.label(state.platform) ?: "按下搜索快捷键",
                        Modifier.semantics { testTag = "shortcuts-key-query" },
                        color = colors.TextMuted,
                        style = MaterialTheme.typography.bodySmall.copy(fontSize = 12.sp),
                    )
                }
            }

            // Only show global hotkey strip when active/configured or carrying a platform diagnostic
            if (showGlobalHotkeyStrip) {
                Column(
                    Modifier.fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .border(BorderStroke(1.dp, colors.BorderSubtle), RoundedCornerShape(10.dp))
                        .padding(horizontal = 14.dp, vertical = 10.dp)
                        .semantics { testTag = "shortcuts-global-hotkey-status" },
                    verticalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    HarnessText(
                        "系统级快捷键：${globalHotkeyState.label}",
                        color = colors.Text,
                        style = MaterialTheme.typography.bodySmall.copy(fontSize = 13.sp, fontWeight = FontWeight.Medium),
                    )
                    globalHotkeyState.chord?.let { chord ->
                        HarnessText(
                            "快捷聊天：${chord.label(state.platform)}",
                            color = colors.TextMuted,
                            style = MaterialTheme.typography.bodySmall.copy(fontSize = 12.sp),
                        )
                    }
                    globalHotkeyState.message?.let { message ->
                        HarnessText(
                            message,
                            color = colors.TextMuted,
                            style = MaterialTheme.typography.bodySmall.copy(fontSize = 12.sp),
                        )
                    }
                }
            }

            if (state.loading) HarnessText("正在加载快捷键…", Modifier.semantics { testTag = "shortcuts-loading" }, color = colors.TextMuted)
            (state.loadError ?: state.saveError ?: state.captureError)?.let { message ->
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    ShortcutError(message, "shortcuts-error")
                    if (state.loadError != null || state.saveError != null) {
                        CodexSettingsPillButton(
                            "重试",
                            { scope.launch { repository.retry() } },
                            enabled = !state.loading && !state.saving,
                            testTag = "shortcuts-retry",
                        )
                    }
                }
            }

            val grouped = if (selectedCategory == ShortcutCategory.All) {
                listOf(ShortcutCategory.Chat, ShortcutCategory.Navigation, ShortcutCategory.Window)
                    .mapNotNull { cat ->
                        val items = visible.filter { it.category() == cat }
                        if (items.isEmpty()) null else cat.label to items
                    }
            } else {
                listOf(selectedCategory.label to visible)
            }

            if (visible.isEmpty()) {
                HarnessText(
                    "没有匹配的快捷键",
                    Modifier.padding(vertical = 16.dp).semantics { testTag = "shortcuts-no-match" },
                    color = colors.TextMuted,
                )
            } else {
                grouped.forEach { (sectionTitle, commands) ->
                    SettingsFormSection(sectionTitle) {
                        SettingsFormCard {
                            commands.forEachIndexed { cmdIdx, command ->
                                key(command) {
                                    val bindings = state.settings.bindings(command, state.platform)
                                    val editor = state.editor?.takeIf { it.command == command }
                                    val addFocus = remember(command) { FocusRequester() }
                                    val isOverride = command in state.settings.overrides
                                    ShortcutCommandRow(
                                        command = command,
                                        bindings = bindings,
                                        platform = state.platform,
                                        canEdit = state.canEdit && state.editor == null,
                                        isOverride = isOverride,
                                        addFocus = addFocus,
                                        editor = editor,
                                        saving = state.saving,
                                        saveFocus = saveFocus,
                                        showDivider = cmdIdx < commands.lastIndex,
                                        onBeginRecord = { index, focus ->
                                            restoreFocus = focus
                                            repository.beginRecording(command, index)
                                        },
                                        onRemove = { index -> scope.launch { repository.remove(command, index) } },
                                        onReset = { scope.launch { repository.reset(command) } },
                                        onCancelRecord = repository::cancelCapture,
                                        onSaveRecord = { scope.launch { repository.saveEditor() } },
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    HarnessConfirmDialog(
        visible = state.resetConfirmation,
        onDismissRequest = repository::cancelReset,
        title = "重置所有键盘快捷键？",
        description = "这将丢弃所有自定义快捷键并恢复默认设置",
        cancelLabel = "取消",
        confirmLabel = "全部重置",
        submitState = when {
            state.saving -> HarnessConfirmSubmitState.Submitting
            state.saveError != null -> HarnessConfirmSubmitState.Failed(state.saveError!!)
            else -> HarnessConfirmSubmitState.Ready
        },
        onCancel = repository::cancelReset,
        onConfirm = { scope.launch { repository.resetAll() } },
        intent = HarnessConfirmIntent.Destructive,
        testTag = "shortcuts-reset-dialog",
    )
}

@Composable
private fun ShortcutCommandRow(
    command: ShortcutCommand,
    bindings: List<ShortcutChord>,
    platform: ShortcutPlatform,
    canEdit: Boolean,
    isOverride: Boolean,
    addFocus: FocusRequester,
    editor: ShortcutEditor?,
    saving: Boolean,
    saveFocus: FocusRequester,
    showDivider: Boolean,
    onBeginRecord: (Int?, FocusRequester) -> Unit,
    onRemove: (Int) -> Unit,
    onReset: () -> Unit,
    onCancelRecord: () -> Unit,
    onSaveRecord: () -> Unit,
) {
    val colors = HarnessTokens.Colors
    val isDark = colors.Canvas.luminance() < 0.5f

    Column(Modifier.fillMaxWidth()) {
        BoxWithConstraints(Modifier.fillMaxWidth().padding(vertical = 12.dp)) {
            val narrow = maxWidth < 460.dp
            val titleBlock: @Composable () -> Unit = {
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    HarnessText(
                        command.label,
                        color = colors.Text,
                        style = MaterialTheme.typography.bodyMedium.copy(
                            fontSize = 14.sp,
                            lineHeight = 20.sp,
                            fontWeight = FontWeight.Medium,
                        ),
                    )
                    HarnessText(
                        command.description,
                        color = colors.TextMuted,
                        style = MaterialTheme.typography.bodySmall.copy(fontSize = 13.sp, lineHeight = 18.sp),
                    )
                }
            }
            val keyBindingsBlock: @Composable () -> Unit = {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    if (bindings.isEmpty()) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            HarnessText(
                                "未分配",
                                Modifier.semantics { testTag = "shortcut-empty-${command.name}" },
                                color = colors.TextMuted,
                                style = MaterialTheme.typography.bodySmall.copy(fontSize = 13.sp, lineHeight = 18.sp),
                            )
                            CodexSettingsIconButton(
                                icon = HarnessIconName.Rename,
                                contentDescription = "添加快捷键",
                                onClick = { onBeginRecord(null, addFocus) },
                                modifier = Modifier.focusRequester(addFocus),
                                enabled = canEdit,
                                size = 24.dp,
                                iconSize = 13.dp,
                                testTag = "shortcut-add-${command.name}",
                            )
                        }
                    } else {
                        bindings.forEachIndexed { index, chord ->
                            val bindingFocus = remember(command, index) { FocusRequester() }
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                // Codex kbd keycap pill
                                val capInteraction = remember { MutableInteractionSource() }
                                val capHovered by capInteraction.collectIsHoveredAsState()
                                val capBg = when {
                                    capHovered && canEdit -> colors.Text.copy(alpha = if (isDark) 0.16f else 0.11f)
                                    else -> colors.Text.copy(alpha = if (isDark) 0.10f else 0.07f)
                                }
                                Box(
                                    Modifier
                                        .height(24.dp)
                                        .harnessPointer(canEdit)
                                        .focusRequester(bindingFocus)
                                        .clip(RoundedCornerShape(6.dp))
                                        .background(capBg)
                                        .hoverable(capInteraction, enabled = canEdit)
                                        .clickable(
                                            enabled = canEdit,
                                            interactionSource = capInteraction,
                                            indication = null,
                                            role = Role.Button,
                                        ) { onBeginRecord(index, bindingFocus) }
                                        .semantics {
                                            testTag = "shortcut-binding-${command.name}-$index"
                                            if (!canEdit) disabled()
                                        }
                                        .padding(horizontal = 8.dp),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    HarnessText(
                                        chord.label(platform),
                                        color = if (canEdit) colors.Text else colors.TextDisabled,
                                        style = MaterialTheme.typography.labelSmall.copy(
                                            fontSize = 12.sp,
                                            lineHeight = 16.sp,
                                            fontWeight = FontWeight.Medium,
                                        ),
                                        maxLines = 1,
                                    )
                                }
                                if (index == bindings.lastIndex) {
                                    CodexSettingsIconButton(
                                        icon = HarnessIconName.Rename,
                                        contentDescription = "编辑快捷键",
                                        onClick = { onBeginRecord(null, addFocus) },
                                        modifier = Modifier.focusRequester(addFocus),
                                        enabled = canEdit,
                                        size = 24.dp,
                                        iconSize = 13.dp,
                                        testTag = "shortcut-add-${command.name}",
                                    )
                                }
                            }
                        }
                    }
                }
            }
            val trailingActions: @Composable () -> Unit = {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    if (isOverride) {
                        CodexSettingsIconButton(
                            icon = HarnessIconName.Refresh,
                            contentDescription = "恢复默认",
                            onClick = onReset,
                            enabled = canEdit,
                            size = 26.dp,
                            iconSize = 13.dp,
                            testTag = "shortcut-reset-${command.name}",
                        )
                    }
                    bindings.forEachIndexed { index, _ ->
                        CodexSettingsIconButton(
                            icon = HarnessIconName.Trash,
                            contentDescription = "移除快捷键",
                            onClick = { onRemove(index) },
                            enabled = canEdit,
                            danger = true,
                            size = 26.dp,
                            iconSize = 14.dp,
                            testTag = "shortcut-remove-${command.name}-$index",
                        )
                    }
                }
            }

            if (narrow) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    titleBlock()
                    Row(
                        Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        keyBindingsBlock()
                        trailingActions()
                    }
                }
            } else {
                Row(
                    Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(16.dp),
                ) {
                    Box(Modifier.weight(1.3f)) { titleBlock() }
                    Box(Modifier.weight(1f), contentAlignment = Alignment.CenterStart) { keyBindingsBlock() }
                    Box(Modifier.widthIn(min = 56.dp), contentAlignment = Alignment.CenterEnd) { trailingActions() }
                }
            }
        }

        if (editor != null) {
            Column(
                Modifier.fillMaxWidth().padding(bottom = 12.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Box(
                        Modifier.clip(RoundedCornerShape(6.dp))
                            .background(colors.Text.copy(alpha = if (isDark) 0.12f else 0.08f))
                            .padding(horizontal = 10.dp, vertical = 4.dp),
                    ) {
                        HarnessText(
                            editor.chord?.label(platform) ?: "按下快捷键",
                            Modifier.semantics { testTag = "shortcut-recording-${command.name}" },
                            color = colors.Text,
                            style = MaterialTheme.typography.bodySmall.copy(fontSize = 12.sp, fontWeight = FontWeight.Medium),
                        )
                    }
                    CodexSettingsPillButton(
                        "重新录制",
                        { onBeginRecord(editor.replaceIndex, addFocus) },
                        enabled = !saving,
                        height = 28.dp,
                        testTag = "shortcut-rerecord",
                    )
                    CodexSettingsPillButton(
                        "取消",
                        onCancelRecord,
                        enabled = !saving,
                        height = 28.dp,
                        testTag = "shortcut-cancel",
                    )
                    CodexSettingsPillButton(
                        "保存",
                        onSaveRecord,
                        modifier = Modifier.focusRequester(saveFocus),
                        enabled = !saving && editor.chord != null && editor.error == null,
                        primary = true,
                        height = 28.dp,
                        testTag = "shortcut-save",
                    )
                }
                editor.error?.let { ShortcutError(it, "shortcut-record-error-${command.name}") }
            }
        }

        if (showDivider) {
            HorizontalDivider(thickness = 1.dp, color = colors.BorderSubtle)
        }
    }
}

@Composable
private fun ShortcutError(message: String, tag: String) {
    HarnessText(
        message,
        Modifier.semantics { testTag = tag; liveRegion = LiveRegionMode.Polite },
        color = HarnessTokens.Colors.Danger,
        style = MaterialTheme.typography.bodySmall,
    )
}
