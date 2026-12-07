package im.hikaru.harness.client.page

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.material3.HorizontalDivider
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.testTag
import androidx.compose.ui.unit.dp
import im.hikaru.harness.client.settings.CloseConfirmationPolicy
import im.hikaru.harness.client.settings.ENTER_BEHAVIOR_DESCRIPTION
import im.hikaru.harness.client.settings.EnterBehavior
import im.hikaru.harness.client.settings.GeneralSettingsState
import im.hikaru.harness.client.settings.ShortcutPlatform
import im.hikaru.harness.client.settings.label
import im.hikaru.harness.ui.foundation.HarnessSelectTrigger
import im.hikaru.harness.ui.foundation.HarnessSwitch
import im.hikaru.harness.ui.foundation.HarnessText
import im.hikaru.harness.ui.foundation.HarnessTokens

/** The stable control kind used by one General preference row. */
public enum class SettingsGeneralControl {
    Toggle,
    Dropdown,
    Button,
}

/** A static General-page row model, kept separate from the Compose layout for direct testing. */
public data class SettingsGeneralRow(
    val id: String,
    val title: String,
    val description: String,
    val control: SettingsGeneralControl,
    val initiallyChecked: Boolean? = null,
)

/** Evidence-backed content model aligned to live Codex `常规` (`general-top/mid/bottom.png`). */
public object SettingsGeneralModel {
    public val permissions: List<SettingsGeneralRow> =
        listOf(
            SettingsGeneralRow(
                id = "default-permission",
                title = "默认权限",
                description = "默认情况下，Harness 可以读取并编辑其工作空间中的文件。需要时，它可以请求额外访问权限",
                control = SettingsGeneralControl.Toggle,
                initiallyChecked = true,
            ),
            SettingsGeneralRow(
                id = "full-disk-access",
                title = "完整访问权限",
                description = "当 Harness 以完整访问权限运行时，它无需你的批准即可编辑你电脑上的任何文件，并运行可访问网络的命令。这会显著增加数据丢失、泄露或意外行为的风险。",
                control = SettingsGeneralControl.Toggle,
                initiallyChecked = true,
            ),
        )

    public val preferences: List<SettingsGeneralRow> =
        listOf(
            SettingsGeneralRow("task-folder", "项目外聊天文件夹", "选择项目外新建聊天的文件存储位置", SettingsGeneralControl.Button),
            SettingsGeneralRow("default-file-app", "默认文件打开位置", "默认打开文件和文件夹的位置", SettingsGeneralControl.Dropdown),
            SettingsGeneralRow("language", "应用语言", "选择菜单和控件的显示语言", SettingsGeneralControl.Dropdown),
            SettingsGeneralRow("menu-bar", "在菜单栏中显示", "关闭主窗口后，仍在 macOS 菜单栏中保留 Harness", SettingsGeneralControl.Toggle, true),
            SettingsGeneralRow("confirm-close", "关闭窗口前确认", "当按下关闭标签页快捷键会关闭窗口时显示警告", SettingsGeneralControl.Dropdown),
            SettingsGeneralRow("full-view", "默认使用完整视图", "在新聊天中以完整视图打开内容标签页", SettingsGeneralControl.Toggle, false),
            SettingsGeneralRow("prevent-sleep", "运行时防止系统休眠", "在 Harness 运行任务时，让电脑保持唤醒状态", SettingsGeneralControl.Toggle, false),
            SettingsGeneralRow("compress-history", "压缩本地保存的聊天历史记录", "压缩较早的本地聊天历史记录，以节省磁盘空间。重启 Harness 后更改生效。", SettingsGeneralControl.Toggle, false),
            SettingsGeneralRow("licenses", "打开源许可证", "捆绑依赖项的第三方声明", SettingsGeneralControl.Button),
            SettingsGeneralRow("plugins", "插件", "允许 Harness 使用已安装的插件", SettingsGeneralControl.Button),
        )

    public val editor: List<SettingsGeneralRow> =
        listOf(
            SettingsGeneralRow("enter-behavior", "发送消息", ENTER_BEHAVIOR_DESCRIPTION, SettingsGeneralControl.Dropdown),
        )
}

/** The default Settings > General content surface. */
@Composable
public fun SettingsGeneralPage(
    state: GeneralSettingsState = GeneralSettingsState(),
    onClosePolicyChange: (CloseConfirmationPolicy) -> Unit = {},
    onRetry: () -> Unit = {},
    onOpenPlugins: (() -> Unit)? = null,
    onEnterBehaviorChange: (EnterBehavior) -> Unit = {},
    shortcutPlatform: ShortcutPlatform = ShortcutPlatform.Mac,
) {
    SettingsFormFrame(
        title = "常规",
        testTag = "settings-general-title",
        subtitle = "设置应用语言和其他偏好",
    ) {
        if (state.loading || state.saving || state.loadError != null || state.saveError != null) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (state.loading) GeneralStatus("正在读取常规设置…", "general-loading")
                if (state.saving) GeneralStatus("正在保存常规设置…", "general-saving")
                state.loadError?.let { GeneralStatus(it, "general-load-error") }
                state.saveError?.let { GeneralStatus(it, "general-save-error") }
                if (state.loadError != null || state.saveError != null) {
                    CodexSettingsPillButton("重试", onRetry, enabled = !state.loading && !state.saving, testTag = "general-retry")
                }
            }
        }
        GeneralSection(
            title = "权限",
            tag = "settings-permissions",
            rows = SettingsGeneralModel.permissions,
            state = state,
            onClosePolicyChange = onClosePolicyChange,
            onOpenPlugins = onOpenPlugins,
            onEnterBehaviorChange = onEnterBehaviorChange,
            shortcutPlatform = shortcutPlatform,
        )
        GeneralSection(
            title = "常规",
            tag = "settings-preferences",
            rows = SettingsGeneralModel.preferences,
            state = state,
            onClosePolicyChange = onClosePolicyChange,
            onOpenPlugins = onOpenPlugins,
            onEnterBehaviorChange = onEnterBehaviorChange,
            shortcutPlatform = shortcutPlatform,
        )
        GeneralSection(
            title = "编辑器",
            tag = "settings-editor",
            rows = SettingsGeneralModel.editor,
            state = state,
            onClosePolicyChange = onClosePolicyChange,
            onOpenPlugins = onOpenPlugins,
            onEnterBehaviorChange = onEnterBehaviorChange,
            shortcutPlatform = shortcutPlatform,
        )
    }
}

@Composable
private fun GeneralSection(
    title: String,
    tag: String,
    rows: List<SettingsGeneralRow>,
    state: GeneralSettingsState,
    onClosePolicyChange: (CloseConfirmationPolicy) -> Unit,
    onOpenPlugins: (() -> Unit)?,
    onEnterBehaviorChange: (EnterBehavior) -> Unit,
    shortcutPlatform: ShortcutPlatform,
) {
    SettingsFormSection(title, titleTag = "$tag-title") {
        SettingsFormCard(Modifier.semantics { testTag = "$tag-card" }) {
            rows.forEachIndexed { index, row ->
                SettingsRow(
                    row = row,
                    showDivider = index > 0,
                    state = state,
                    onClosePolicyChange = onClosePolicyChange,
                    onOpenPlugins = onOpenPlugins,
                    onEnterBehaviorChange = onEnterBehaviorChange,
                    shortcutPlatform = shortcutPlatform,
                )
            }
            HorizontalDivider(thickness = 1.dp, color = HarnessTokens.Colors.BorderSubtle)
        }
    }
}

@Composable
private fun GeneralStatus(text: String, tag: String) {
    HarnessText(
        text,
        color = HarnessTokens.Colors.TextMuted,
        modifier = Modifier.semantics { testTag = tag },
    )
}

@Composable
private fun SettingsRow(
    row: SettingsGeneralRow,
    showDivider: Boolean,
    state: GeneralSettingsState,
    onClosePolicyChange: (CloseConfirmationPolicy) -> Unit,
    onOpenPlugins: (() -> Unit)?,
    onEnterBehaviorChange: (EnterBehavior) -> Unit,
    shortcutPlatform: ShortcutPlatform,
) {
    if (showDivider) {
        HorizontalDivider(thickness = 1.dp, color = HarnessTokens.Colors.BorderSubtle)
    }
    val control: @Composable () -> Unit = {
        val tag = "settings-general-control-" + row.id
        when (row.control) {
            SettingsGeneralControl.Toggle -> HarnessSwitch(
                checked = false,
                onCheckedChange = {},
                enabled = false,
                contentDescription = row.title,
                testTag = tag,
            )
            SettingsGeneralControl.Dropdown -> when (row.id) {
                "confirm-close" -> SettingsFormSelect(
                    value = state.settings.closeConfirmation,
                    options = CloseConfirmationPolicy.entries,
                    label = { it.label },
                    enabled = state.closePolicyCanEdit,
                    testTag = tag,
                    menuWidth = 220.dp,
                    optionTag = { "menu:${it.name}" },
                    onSelect = onClosePolicyChange,
                )
                "enter-behavior" -> SettingsFormSelect(
                    value = state.settings.enterBehavior,
                    options = EnterBehavior.entries,
                    label = { it.label(shortcutPlatform) },
                    enabled = state.canEdit,
                    testTag = tag,
                    menuWidth = 240.dp,
                    optionTag = { "menu:${it.name}" },
                    onSelect = onEnterBehaviorChange,
                )
                else -> HarnessSelectTrigger(
                    text = if (row.id == "language") "自动检测" else "Default app",
                    onClick = {},
                    enabled = false,
                    testTag = tag,
                )
            }
            SettingsGeneralControl.Button -> CodexSettingsPillButton(
                text = when (row.id) {
                    "plugins" -> "管理插件"
                    "task-folder" -> "更改"
                    else -> "查看"
                },
                onClick = { if (row.id == "plugins") onOpenPlugins?.invoke() },
                enabled = row.id == "plugins" && onOpenPlugins != null,
                testTag = tag,
            )
        }
    }
    SettingsFormRow(
        label = row.title,
        description = row.description.takeIf { it.isNotBlank() },
        modifier = Modifier.semantics { testTag = "settings-general-row-" + row.id },
        control = control,
    )
}
