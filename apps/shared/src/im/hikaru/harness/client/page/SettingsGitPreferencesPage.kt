package im.hikaru.harness.client.page

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import im.hikaru.harness.client.settings.GitPreferencesRepository
import im.hikaru.harness.client.settings.GitPreferencesState
import im.hikaru.harness.client.settings.GitReviewDelivery
import im.hikaru.harness.ui.foundation.HarnessSwitch
import im.hikaru.harness.ui.foundation.HarnessText
import im.hikaru.harness.ui.foundation.HarnessTokens
import kotlinx.coroutines.launch

private const val Tag = "settings:git:preferences"

/** Bind once per application root, outside the settings route, so page navigation cannot cancel saves. */
@Composable
public fun GitPreferencesAutosave(repository: GitPreferencesRepository?) {
    LaunchedEffect(repository) { repository?.autosave() }
}

/** Edits remembered preferences only; this page never runs Git or creates a pull request. */
@Composable
public fun SettingsGitPreferencesPage(
    repository: GitPreferencesRepository?,
    modifier: Modifier = Modifier,
) {
    val state = if (repository != null) repository.state.collectAsState().value else GitPreferencesState(loading = false)
    val scope = rememberCoroutineScope()
    LaunchedEffect(repository) { repository?.load() }

    Box(modifier) {
        SettingsFormFrame(
            title = "Git",
            testTag = Tag,
            subtitle = "选择应用与你的 Git 代码仓库的交互方式",
        ) {
            SettingsFormCard {
                SettingsFormRow("分支前缀", "Harness 创建新分支时使用的前缀", showDivider = true) {
                    CodexSettingsTextField(
                        value = state.draft.branchPrefix,
                        onValueChange = { repository?.setBranchPrefix(it) },
                        placeholder = "codex/",
                        enabled = state.canEdit,
                        testTag = "$Tag:branch-prefix",
                        contentDescription = "分支前缀",
                        modifier = Modifier.width(224.dp),
                        singleLine = true,
                    )
                }
                SettingsFormRow("Pull Request 合并方法", "选择 Harness 合并 Pull Request 的方式", showDivider = true) {
                    CodexSegmentedControl(
                        value = "合并",
                        options = listOf("合并", "压缩合并"),
                        label = { it },
                        enabled = false,
                        testTag = "$Tag:merge-strategy",
                        onSelect = {},
                    )
                }
                SettingsFormRow("始终强制推送", "从 Harness 推送时使用 --force-with-lease", showDivider = true) {
                    HarnessSwitch(
                        checked = false,
                        onCheckedChange = {},
                        contentDescription = "始终强制推送",
                        enabled = false,
                        testTag = "$Tag:force-push",
                    )
                }
                SettingsFormRow("创建草稿 Pull Request", "从 Harness 创建 PR 时默认使用草稿 Pull Request", showDivider = true) {
                    HarnessSwitch(
                        checked = false,
                        onCheckedChange = {},
                        contentDescription = "创建草稿 Pull Request",
                        enabled = false,
                        testTag = "$Tag:draft-pr",
                    )
                }
                SettingsFormRow("审查结果呈现方式", "尽可能在当前聊天中启动 /review，或启动单独的审查聊天", showDivider = false) {
                    CodexSegmentedControl(
                        value = state.draft.reviewDelivery,
                        options = GitReviewDelivery.entries,
                        label = { if (it == GitReviewDelivery.Inline) "内联" else "单独" },
                        enabled = state.canEdit,
                        testTag = "$Tag:review-delivery",
                        optionTag = { "$Tag:review-delivery:${it.name.lowercase()}" },
                        onSelect = { repository?.setReviewDelivery(it) },
                    )
                }
            }

            GitInstructionsField(
                label = "提交指令",
                description = "将添加到提交信息生成提示中",
                placeholder = "添加提交信息指引…",
                tag = "$Tag:commit-instructions",
                value = state.draft.commitInstructions,
                enabled = state.canEdit,
                onChange = { repository?.setCommitInstructions(it) },
            )
            GitInstructionsField(
                label = "Pull Request 指令",
                description = "将添加到 PR 标题/描述生成提示中",
                placeholder = "添加 Pull Request 指引…",
                tag = "$Tag:pr-instructions",
                value = "",
                enabled = false,
                onChange = {},
            )

            if (repository != null) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    when {
                        state.loadFailed -> PreferenceError("读取 Git 偏好失败")
                        state.saveFailed -> PreferenceError("保存 Git 偏好失败，修改已保留")
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth().heightIn(min = 36.dp),
                        horizontalArrangement = Arrangement.End,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        when {
                            state.loadFailed -> CodexSettingsPillButton("重试", { scope.launch { repository.load() } }, testTag = "$Tag:retry-load")
                            state.saveFailed -> CodexSettingsPillButton("重试保存", { repository.retrySave() }, testTag = "$Tag:retry-save")
                            state.saving -> HarnessText(
                                "正在保存…",
                                Modifier.semantics {
                                    liveRegion = LiveRegionMode.Polite
                                    testTag = "$Tag:saving"
                                },
                                color = HarnessTokens.Colors.TextMuted,
                                style = MaterialTheme.typography.bodySmall,
                            )
                            state.canSave -> HarnessText(
                                "等待自动保存…",
                                Modifier.semantics {
                                    liveRegion = LiveRegionMode.Polite
                                    testTag = "$Tag:autosave-pending"
                                },
                                color = HarnessTokens.Colors.TextMuted,
                                style = MaterialTheme.typography.bodySmall,
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun GitInstructionsField(
    label: String,
    description: String,
    placeholder: String,
    tag: String,
    value: String,
    enabled: Boolean,
    onChange: (String) -> Unit,
) {
    Column(Modifier.fillMaxWidth()) {
        Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
            HarnessText(
                label,
                color = HarnessTokens.Colors.Text,
                style = MaterialTheme.typography.titleSmall.copy(
                    fontSize = 14.sp,
                    lineHeight = 20.sp,
                    fontWeight = FontWeight.Medium,
                ),
            )
            HarnessText(
                description,
                color = HarnessTokens.Colors.TextMuted,
                style = MaterialTheme.typography.bodySmall.copy(fontSize = 13.sp, lineHeight = 18.sp),
            )
        }
        Spacer(Modifier.height(10.dp))
        CodexSettingsTextField(
            value = value,
            onValueChange = onChange,
            placeholder = placeholder,
            enabled = enabled,
            testTag = tag,
            contentDescription = label,
            modifier = Modifier.fillMaxWidth(),
            singleLine = false,
        )
    }
}

@Composable
private fun PreferenceError(message: String) {
    HarnessText(
        message,
        Modifier.semantics { liveRegion = LiveRegionMode.Polite },
        color = HarnessTokens.Colors.Danger,
        style = MaterialTheme.typography.bodySmall,
    )
}
