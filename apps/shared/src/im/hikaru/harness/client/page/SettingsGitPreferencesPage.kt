package im.hikaru.harness.client.page

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredWidth
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.disabled
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.testTag
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import im.hikaru.harness.client.settings.GitPreferencesRepository
import im.hikaru.harness.client.settings.GitPreferencesState
import im.hikaru.harness.client.settings.GitReviewDelivery
import im.hikaru.harness.ui.foundation.HarnessButton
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
        SettingsFormFrame("Git", Tag, pageTopPadding = 32.dp, pageTrailingGutter = 10.dp) {
            // CDP geometry leaves 736px before and 746px after the 728px column: a measured 10px trailing gutter.
            // The native Git page begins at the observed 32dp page inset; shared settings retain their default.
            // Its two instruction blocks are spaced to the native reference's measured vertical positions.
            Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(48.dp)) {
                val cardShape = RoundedCornerShape(HarnessTokens.Control.SettingsCardRadius)
                Column(Modifier.fillMaxWidth().border(1.dp, HarnessTokens.Colors.BorderSubtle, cardShape)
                    .padding(horizontal = HarnessTokens.Control.SettingsRowInsetX)) {
                    GitPreferenceRow("分支前缀", description = "新分支的名称前缀") {
                        GitPreferenceField(
                            value = state.draft.branchPrefix,
                            onValueChange = { repository?.setBranchPrefix(it) },
                            label = "分支前缀",
                            tag = "$Tag:branch-prefix",
                            enabled = state.canEdit,
                            modifier = Modifier.width(224.dp),
                            singleLine = true,
                        )
                    }
                    HorizontalDivider(color = HarnessTokens.Colors.BorderSubtle)
                    GitPreferenceRow(
                        "Pull Request 合并策略",
                        description = "Pull Request 的合并方式",
                    ) {
                        // A display-only choice; no PR setting or operation is saved by this editor.
                        SettingsFormSelect(
                            value = "合并", options = listOf("合并", "压缩合并"), label = { it }, enabled = false,
                            testTag = "$Tag:merge-strategy", onSelect = {},
                        )
                    }
                    HorizontalDivider(color = HarnessTokens.Colors.BorderSubtle)
                    GitPreferenceRow(
                        "始终强制推送",
                        description = "推送方式：--force-with-lease",
                    ) {
                        // Semantic bounds are 1.6–2.0dp below the CDP positions; keep row rhythm and align only these controls.
                        HarnessSwitch(
                            checked = false, onCheckedChange = {}, contentDescription = "始终强制推送", enabled = false,
                            modifier = Modifier.offset(y = (-2).dp), testTag = "$Tag:force-push",
                        )
                    }
                    HorizontalDivider(color = HarnessTokens.Colors.BorderSubtle)
                    GitPreferenceRow(
                        "创建草稿 Pull Request",
                        description = "Pull Request 的默认创建类型",
                    ) {
                        HarnessSwitch(
                            checked = false, onCheckedChange = {}, contentDescription = "创建草稿 Pull Request",
                            enabled = false, modifier = Modifier.offset(y = (-2).dp), testTag = "$Tag:draft-pr",
                        )
                    }
                    HorizontalDivider(color = HarnessTokens.Colors.BorderSubtle)
                    GitPreferenceRow(
                        "审查结果呈现方式",
                        description = "内联审查或单独审查的偏好",
                    ) {
                        SettingsFormSelect(
                            value = state.draft.reviewDelivery,
                            options = GitReviewDelivery.entries,
                            label = { if (it == GitReviewDelivery.Inline) "内联" else "单独" },
                            enabled = state.canEdit, testTag = "$Tag:review-delivery",
                            onSelect = { repository?.setReviewDelivery(it) },
                        )
                    }
                }
                GitInstructionsField(
                    label = "提交指令", description = "提交信息生成指令", tag = "$Tag:commit-instructions",
                    value = state.draft.commitInstructions, enabled = state.canEdit,
                    onChange = { repository?.setCommitInstructions(it) },
                )
                GitInstructionsField(
                    label = "Pull Request 指令", description = "Pull Request 标题和描述指令", tag = "$Tag:pr-instructions",
                    value = "", enabled = false, onChange = {},
                )
            }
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
                            state.loadFailed -> HarnessButton("重试", { scope.launch { repository.load() } }, testTag = "$Tag:retry-load")
                            state.saveFailed -> HarnessButton(
                                "重试保存", { repository.retrySave() }, testTag = "$Tag:retry-save",
                            )
                            state.saving -> HarnessText("正在保存…", Modifier.semantics {
                                liveRegion = LiveRegionMode.Polite
                                testTag = "$Tag:saving"
                            }, color = HarnessTokens.Colors.TextMuted)
                            state.canSave -> HarnessText("等待自动保存…", Modifier.semantics {
                                liveRegion = LiveRegionMode.Polite
                                testTag = "$Tag:autosave-pending"
                            }, color = HarnessTokens.Colors.TextMuted)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun GitPreferenceTextStyle() = MaterialTheme.typography.bodyMedium.copy(fontSize = 13.sp, lineHeight = 19.sp)

@Composable
private fun GitPreferenceRow(label: String, description: String, control: @Composable () -> Unit) {
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val labels: @Composable () -> Unit = {
            Column {
                HarnessText(label, style = GitPreferenceTextStyle())
                HarnessText(description, color = HarnessTokens.Colors.TextMuted, style = GitPreferenceTextStyle())
            }
        }
        if (maxWidth < 600.dp) {
            Column(Modifier.padding(vertical = 12.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                labels()
                control()
            }
        } else {
            // A two-line label and 12dp of padding on each edge give the card its row rhythm.
            Row(Modifier.fillMaxWidth().heightIn(min = 60.dp).padding(vertical = 12.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.weight(1f)) { labels() }
                Box(Modifier.widthIn(max = 272.dp)) { control() }
            }
        }
    }
}

@Composable
private fun GitInstructionsField(
    label: String,
    description: String,
    tag: String,
    value: String,
    enabled: Boolean,
    onChange: (String) -> Unit,
) {
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val referenceWidth = HarnessTokens.Control.SettingsContentMaxWidth
        val trailingWidthLoss = referenceWidth - maxWidth
        val restoreReferenceWidth = trailingWidthLoss > 0.dp && trailingWidthLoss <= 10.dp
        val sectionModifier = if (restoreReferenceWidth) {
            Modifier.requiredWidth(referenceWidth).offset(x = -trailingWidthLoss)
        } else {
            Modifier.fillMaxWidth()
        }
        Column(sectionModifier) {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                HarnessText(label, style = MaterialTheme.typography.titleMedium.copy(fontSize = 16.sp, lineHeight = 22.sp))
                HarnessText(description, color = HarnessTokens.Colors.TextMuted, style = GitPreferenceTextStyle())
            }
            Spacer(Modifier.height(10.dp))
            GitPreferenceField(value, onChange, label, tag, enabled, Modifier.fillMaxWidth(), singleLine = false)
        }
    }
}

@Composable
private fun GitPreferenceField(
    value: String,
    onValueChange: (String) -> Unit,
    label: String,
    tag: String,
    enabled: Boolean,
    modifier: Modifier,
    singleLine: Boolean,
) {
    val colors = HarnessTokens.Colors
    val shape = RoundedCornerShape(10.dp)
    val height = if (singleLine) 36.dp else 130.dp
    var focused by remember { mutableStateOf(false) }
    BasicTextField(
        value = value, onValueChange = onValueChange, enabled = enabled, singleLine = singleLine,
        modifier = modifier.heightIn(min = height, max = height)
            .alpha(if (enabled) 1f else 0.5f)
            .onFocusChanged { focused = it.isFocused }
            .semantics {
                contentDescription = label
                testTag = tag
                if (!enabled) disabled()
            },
        textStyle = MaterialTheme.typography.bodyMedium.copy(
            color = if (enabled) colors.Text else colors.TextDisabled, fontSize = 13.sp, lineHeight = 19.sp,
        ),
        cursorBrush = SolidColor(colors.Accent),
        decorationBox = { inner ->
            Box(
                Modifier.fillMaxWidth()
                    .background(colors.SurfaceElevated, shape)
                    .border(1.dp, if (enabled && focused) colors.BorderFocused else colors.Border, shape)
                    .padding(horizontal = 10.dp, vertical = if (singleLine) 0.dp else 8.dp),
                contentAlignment = if (singleLine) Alignment.CenterStart else Alignment.TopStart,
            ) { inner() }
        },
    )
}

@Composable
private fun PreferenceError(message: String) {
    HarnessText(
        message, Modifier.semantics { liveRegion = LiveRegionMode.Polite },
        color = HarnessTokens.Colors.Danger, style = MaterialTheme.typography.bodySmall,
    )
}
