package im.hikaru.harness.client.git

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import im.hikaru.harness.ui.foundation.*

/**
 * Read-only projection of the thread side panel's Changes (审查) tab — Codex `ReviewTabBody`
 * (`review-side-panel-tab-content.tsx` + `review-content.tsx`): a stage-filter header with per-filter
 * counts, the changed-file list (`review-file-tree.tsx`) and the diff area.
 *
 * The panel only exposes the app-owned stage/unstage capability for the visible file; it never
 * commits, checks out or creates a worktree. The patch and file list are the controller's reads, and
 * [onSelectFilter]/[onRefresh]/[onStageChange] are supplied by the host so this composable owns no IO.
 */
@Composable
public fun GitChangesPanel(
    state: GitState,
    modifier: Modifier = Modifier,
    onSelectFilter: (GitChangeFilter) -> Unit = {},
    onSelectSource: (GitDiffSource) -> Unit = {},
    onRefresh: () -> Unit = {},
    onRequestPreviews: (List<String>) -> Unit = {},
    onStageChange: (GitStageAction, String) -> Unit = { _, _ -> },
    onHunkStageChange: (GitStageAction, String, String) -> Unit = { _, _, _ -> },
    revealPath: String? = null,
    onRevealConsumed: () -> Unit = {},
    unavailableReason: String? = null,
) {
    val filter = state.changeFilter
    val ready = (state.status as? GitRead.Ready<GitStatusSnapshot>)?.value
    val readyDiff = (state.reviewDiff as? GitRead.Ready<GitDiffSnapshot>)?.value
        ?.takeIf { it.request.source == filter.diffSource }
    val document = if (readyDiff != null) remember(readyDiff.patch) { parseGitDiff(readyDiff.patch) } else null
    var selectedPath by remember(filter, readyDiff?.patch) { mutableStateOf<String?>(null) }
    // Wrap is a view preference, independent of the current source, patch and content state.
    val wrapState = remember { mutableStateOf(false) }
    Column(modifier.fillMaxSize().testTag("git-changes-panel")) {
        if (unavailableReason != null) {
            GitChangesError(unavailableReason, refresh = null)
            return@Column
        }
        GitChangesHeader(state, ready?.changes.orEmpty(), document, onSelectFilter, onSelectSource,
            onSelectPath = { selectedPath = it }, onRefresh, wrapState.value, { wrapState.value = it })
        when (val content = gitChangesContent(state)) {
            is GitChangesContent.Unavailable -> GitChangesError(content.reason, refresh = null)
            // `ReviewLoadingState` is a spinner *and* its label; Harness's loading state is that pair.
            GitChangesContent.Loading -> HarnessLoadingState("正在加载更改", Modifier.testTag("git-changes-loading"))
            is GitChangesContent.Failed -> GitChangesError(content.message, onRefresh.takeIf { state.canRefresh })
            is GitChangesContent.Empty -> HarnessEmptyState(
                when (content.state) {
                    GitChangesEmpty.NoChanges -> "尚无文件更改"
                    GitChangesEmpty.NoUnstaged -> "无未暂存更改"
                    GitChangesEmpty.NoStaged -> "无暂存更改"
                },
                Modifier.fillMaxWidth().testTag("git-changes-empty"),
                description = when (content.state) {
                    GitChangesEmpty.NoChanges -> "此项目中的更改将显示在此处。"
                    GitChangesEmpty.NoUnstaged -> "代码更改将在此处显示"
                    GitChangesEmpty.NoStaged -> "接受编辑内容并暂存"
                },
            )
            is GitChangesContent.Changes -> {
                Column(Modifier.fillMaxWidth().heightIn(max = 220.dp).testTag("git-changes-files")
                    .verticalScroll(rememberScrollState()).padding(horizontal = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    content.visible.forEach { change ->
                        GitChangesFileRow(change, document, state.canStage,
                            onSelect = { selectedPath = change.path }, onStageChange)
                    }
                }
                Box(Modifier.fillMaxWidth().weight(1f)) {
                    GitChangesDiff(state, document, onRefresh, onRequestPreviews,
                        revealPath = revealPath ?: selectedPath,
                        onRevealConsumed = {
                            selectedPath = null
                            if (revealPath != null) onRevealConsumed()
                        },
                        onHunkStageChange = onHunkStageChange,
                        wrapState = wrapState)
                }
            }
        }
    }
}

/**
 * `ReviewSourceControls` + `ReviewOptionsMenuCompact`: the source dropdown, the line statistics and
 * the refreshing indicator stay in the left cluster; the right cluster holds auto-wrap and the
 * 查看选项 menu (`.header.moreOptions`) that owns 刷新.
 */
@Composable
private fun GitChangesHeader(
    state: GitState,
    changes: List<GitChange>,
    document: GitDiffDocument?,
    onSelectFilter: (GitChangeFilter) -> Unit,
    onSelectSource: (GitDiffSource) -> Unit,
    onSelectPath: (String) -> Unit,
    onRefresh: () -> Unit,
    wrap: Boolean,
    onWrapChange: (Boolean) -> Unit,
) {
    val counts = gitChangesCounts(changes)
    Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 4.dp).testTag("git-changes-header"),
        horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
        DiffFilterDropdown(state.changeFilter, counts, onSelectFilter)
        ReviewSourceDropdown(state.changeFilter.diffSource, onSelectSource)
        document?.let { GitChangesFileJumpDropdown(it, onSelectPath) }
        val stats = document?.let { gitChangesLineStats(it) }
        if (stats != null) HarnessText(stats, Modifier.testTag("git-changes-stats"),
            style = MaterialTheme.typography.bodySmall, color = HarnessTokens.Colors.TextMuted)
        val refreshing = state.reviewDiff is GitRead.Loading || state.status is GitRead.Loading
        // `review-source-controls.tsx` `ReviewRefreshingIndicator`: a spinner whose label
        // (`codex.review.refreshGitQueries.inProgress` = 正在刷新更改) lives in the accessible name, not
        // as a sentence beside the stats.
        if (refreshing) HarnessRefreshSpinner()
        Spacer(Modifier.weight(1f))
        AutoWrapButton(wrap, onWrapChange)
        ReviewOptionsMenu(state, onRefresh)
    }
}

@Composable
private fun AutoWrapButton(wrap: Boolean, onWrapChange: (Boolean) -> Unit) {
    val interactions = remember { MutableInteractionSource() }
    val focused by interactions.collectIsFocusedAsState()
    val hovered by interactions.collectIsHoveredAsState()
    val pressed by interactions.collectIsPressedAsState()
    val palette = HarnessTokens.Colors
    val background = when {
        pressed -> palette.PressedBackground
        wrap -> palette.SurfaceSelected
        hovered -> palette.HoverBackground
        else -> Color.Transparent
    }
    val label = "自动换行"
    HarnessTooltipTrigger(text = label, side = HarnessPopoverSide.Bottom) { triggerModifier ->
        Box(
            triggerModifier.size(HarnessTokens.Control.IconButton)
                .harnessPointer()
                .clip(CircleShape)
                .background(background)
                .border(1.dp, if (focused) palette.BorderFocused else Color.Transparent, CircleShape)
                .hoverable(interactions)
                .toggleable(
                    value = wrap,
                    interactionSource = interactions,
                    indication = null,
                    role = Role.Button,
                    onValueChange = onWrapChange,
                )
                .testTag("git-changes-auto-wrap")
                .semantics { contentDescription = label },
            contentAlignment = Alignment.Center,
        ) {
            Canvas(Modifier.size(16.dp)) { drawWrapGlyph(palette.Text) }
        }
    }
}

private fun DrawScope.drawWrapGlyph(color: Color) {
    val unit = size.width / 16f
    val path = Path().apply {
        moveTo(2 * unit, 3 * unit)
        lineTo(14 * unit, 3 * unit)
        moveTo(2 * unit, 7 * unit)
        lineTo(11 * unit, 7 * unit)
        cubicTo(15 * unit, 7 * unit, 15 * unit, 12 * unit, 11 * unit, 12 * unit)
        lineTo(7 * unit, 12 * unit)
        moveTo(9 * unit, 10 * unit)
        lineTo(7 * unit, 12 * unit)
        lineTo(9 * unit, 14 * unit)
        moveTo(2 * unit, 12 * unit)
        lineTo(4 * unit, 12 * unit)
    }
    drawPath(path, color, style = Stroke(width = 1.35.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
}

/**
 * `DiffFilterDropdown`: one ghost button that shows the selected option with its count badge and a
 * chevron, opening the menu of every source the panel can actually read. Codex filters its option
 * list with `availableDiffFilters`, so an option the host cannot serve is never listed.
 */
@Composable
private fun DiffFilterDropdown(
    selected: GitChangeFilter,
    counts: GitChangesCounts,
    onSelectFilter: (GitChangeFilter) -> Unit,
) {
    var expanded by remember(selected) { mutableStateOf(false) }
    HarnessMenu(
        expanded = expanded,
        entries = GitChangeFilter.entries.map { entry ->
            HarnessMenuEntry.Item(
                key = entry.name,
                text = gitChangeFilterLabel(entry, counts),
                selected = entry == selected,
                testTag = "git-changes-filter-" + entry.name.lowercase(),
            )
        },
        onExpandedChange = { expanded = it },
        onSelect = { key -> GitChangeFilter.entries.firstOrNull { it.name == key }?.let(onSelectFilter) },
        popupModifier = Modifier.testTag("git-changes-filter-menu"),
        anchor = { toggle ->
            HarnessButton(gitChangeFilterLabel(selected, counts), toggle,
                testTag = "git-changes-filter",
                variant = HarnessButtonVariant.Ghost, size = HarnessControlSize.Compact)
        },
    )
}

/**
 * Codex's Review source control is separate from the stage filter. Only the two local sources are
 * offered here because those are the sources backed by the current verified Git contract; cloud,
 * last-turn, commit and PR sources are not fabricated as empty data.
 */
@Composable
private fun ReviewSourceDropdown(selected: GitDiffSource, onSelect: (GitDiffSource) -> Unit) {
    var expanded by remember(selected) { mutableStateOf(false) }
    val options = listOf(GitDiffSource.WorkingTree, GitDiffSource.Index)
    HarnessMenu(
        expanded = expanded,
        entries = options.map { source ->
            HarnessMenuEntry.Item(
                key = source.name,
                text = when (source) {
                    GitDiffSource.WorkingTree -> "工作树"
                    GitDiffSource.Index -> "暂存区"
                    GitDiffSource.BaseBranch -> "基准分支"
                },
                selected = source == selected,
                testTag = "git-changes-source-" + source.name.lowercase(),
            )
        },
        onExpandedChange = { expanded = it },
        onSelect = { key -> options.firstOrNull { it.name == key }?.let(onSelect) },
        popupModifier = Modifier.testTag("git-changes-source-menu"),
        anchor = { toggle -> HarnessButton(
            text = when (selected) {
                GitDiffSource.WorkingTree -> "工作树"
                GitDiffSource.Index -> "暂存区"
                GitDiffSource.BaseBranch -> "基准分支"
            },
            onClick = toggle,
            testTag = "git-changes-source",
            variant = HarnessButtonVariant.Ghost,
            size = HarnessControlSize.Compact,
        ) },
    )
}

@Composable
private fun GitChangesFileJumpDropdown(document: GitDiffDocument, onSelect: (String) -> Unit) {
    var expanded by remember(document) { mutableStateOf(false) }
    val files = document.files
    if (files.isEmpty()) return
    HarnessMenu(
        expanded = expanded,
        entries = files.map { file ->
            HarnessMenuEntry.Item(
                key = file.path,
                text = file.path,
                testTag = "git-changes-jump-" + file.path,
            )
        },
        onExpandedChange = { expanded = it },
        onSelect = { key -> files.firstOrNull { it.path == key }?.let { onSelect(it.path) } },
        popupModifier = Modifier.testTag("git-changes-file-jump-menu"),
        anchor = { toggle -> HarnessButton(
            text = "跳转文件",
            onClick = toggle,
            testTag = "git-changes-file-jump",
            variant = HarnessButtonVariant.Ghost,
            size = HarnessControlSize.Compact,
        ) },
    )
}

/**
 * `ReviewOptionsMenuCompact`: 查看选项 (`.header.moreOptions`) with the 刷新 item
 * (`.refreshGitQueries` / `.inProgress`). The diff-wide options (换行 / 展开全部差异 / 加载完整文件)
 * belong to the patch view itself, which already renders them for the document it holds.
 */
@Composable
private fun ReviewOptionsMenu(
    state: GitState,
    onRefresh: () -> Unit,
) {
    var expanded by remember(state.selectedCwd) { mutableStateOf(false) }
    val refreshing = state.reviewDiff is GitRead.Loading || state.status is GitRead.Loading
    HarnessMenu(
        expanded = expanded,
        entries = listOf(
            HarnessMenuEntry.Item("refresh", if (refreshing) "正在刷新更改" else "刷新",
                enabled = state.canRefresh && !state.pageMutationBusy && !refreshing,
                state = if (refreshing) HarnessControlState.Loading else HarnessControlState.Normal,
                testTag = "git-changes-refresh"),
        ),
        onExpandedChange = { expanded = it },
        onSelect = { if (it == "refresh") onRefresh() },
        align = HarnessPopoverAlign.End,
        popupModifier = Modifier.testTag("git-changes-options-menu"),
        anchor = { toggle ->
            HarnessIconButton("查看选项", toggle,
                state = HarnessButtonState(), testTag = "git-changes-options") {
                HarnessIcon(HarnessIconName.More, size = HarnessTokens.Control.NavigatorIcon)
            }
        },
    )
}

/** `renderDiffFilterLabelWithCount`: the count only appears when there is something to count. */
public fun gitChangeFilterLabel(filter: GitChangeFilter, counts: GitChangesCounts): String =
    if (filter.count(counts) > 0) "${filter.label} ${filter.count(counts)}" else filter.label

/** Which count the chip for this filter shows, so the label and the list can never disagree. */
public fun GitChangeFilter.count(counts: GitChangesCounts): Int = when (this) {
    GitChangeFilter.Unstaged -> counts.unstaged
    GitChangeFilter.Staged -> counts.staged
}

@Composable
private fun GitChangesFileRow(
    change: GitChange,
    document: GitDiffDocument?,
    canStage: Boolean,
    onSelect: () -> Unit,
    onStageChange: (GitStageAction, String) -> Unit,
) {
    val file = document?.files?.firstOrNull { it.path == change.path || it.originalPath == change.path }
    val action = when {
        GitStageAction.Stage.accepts(change) -> GitStageAction.Stage
        GitStageAction.Unstage.accepts(change) -> GitStageAction.Unstage
        else -> null
    }
    Row(Modifier.fillMaxWidth()
        .clickable(onClick = onSelect)
        .testTag("git-changes-file-" + change.path),
        verticalAlignment = Alignment.Top, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Box(Modifier.width(56.dp)) {
            GitStatusLabel(when {
                change.conflicted -> "冲突"
                change.untracked -> "未跟踪"
                'D' in "${change.indexStatus}${change.worktreeStatus}" -> "删除"
                'R' in "${change.indexStatus}${change.worktreeStatus}" -> "重命名"
                'A' in "${change.indexStatus}${change.worktreeStatus}" -> "新增"
                else -> "修改"
            })
        }
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            HarnessText((change.originalPath?.let { "$it → " } ?: "") + change.path,
                color = HarnessTokens.Colors.Text, style = MaterialTheme.typography.bodySmall.copy(
                    fontFamily = androidx.compose.ui.text.font.FontFamily.Monospace))
            if (file != null && (file.addedLines > 0 || file.deletedLines > 0)) HarnessText(
                "+${file.addedLines} −${file.deletedLines}", style = MaterialTheme.typography.bodySmall,
                color = HarnessTokens.Colors.TextMuted)
        }
        if (action != null) HarnessButton(
            text = if (action == GitStageAction.Stage) "暂存" else "取消暂存",
            onClick = { onStageChange(action, change.path) },
            enabled = canStage,
            testTag = "git-changes-${action.name.lowercase()}-${change.path}",
            variant = HarnessButtonVariant.Ghost,
            size = HarnessControlSize.Compact,
        )
    }
}

@Composable
private fun GitChangesDiff(
    state: GitState,
    document: GitDiffDocument?,
    onRefresh: () -> Unit,
    onRequestPreviews: (List<String>) -> Unit,
    revealPath: String? = null,
    onRevealConsumed: () -> Unit = {},
    onHunkStageChange: (GitStageAction, String, String) -> Unit = { _, _, _ -> },
    wrapState: MutableState<Boolean>,
) {
    val diff = state.reviewDiff
    when {
        diff is GitRead.Failed -> HarnessText(diff.failure.message,
            Modifier.padding(12.dp).testTag("git-changes-diff-failed"),
            color = HarnessTokens.Colors.Danger, style = MaterialTheme.typography.bodySmall)
        document == null -> HarnessText("正在加载差异",
            Modifier.padding(12.dp).testTag("git-changes-diff-pending"),
            color = HarnessTokens.Colors.TextMuted, style = MaterialTheme.typography.bodySmall)
        document.files.isEmpty() -> HarnessText("所选比较没有差异。",
            Modifier.padding(12.dp).testTag("git-changes-diff-empty"),
            color = HarnessTokens.Colors.TextMuted, style = MaterialTheme.typography.bodySmall)
        // GitPatch already owns a bounded viewport with its own scroll; wrapping it in another
        // verticalScroll would nest two scrollable axes and swallow the diff's own gestures.
        else -> Box(Modifier.fillMaxSize().testTag("git-changes-diff")) {
            GitPatch(patch = (diff as? GitRead.Ready<GitDiffSnapshot>)?.value?.patch.orEmpty(),
                previewFiles = state.previewFiles,
                onRequestPreviews = onRequestPreviews,
                wrapState = wrapState,
                onRefresh = onRefresh,
                refreshDisabled = !state.canRefresh || state.pageMutationBusy,
                revealPath = revealPath,
                onRevealConsumed = onRevealConsumed,
                hunkAction = if (state.canStage) {
                    if (state.changeFilter == GitChangeFilter.Unstaged) GitStageAction.Stage else GitStageAction.Unstage
                } else null,
                onHunkAction = { file, _, patch, action -> onHunkStageChange(action, file.path, patch) },
                // Expansion/context widening is a diff-source feature; review keeps the patch it read.
                contextExpansionAllowed = false)
        }
    }
}

@Composable
private fun GitChangesError(message: String, refresh: (() -> Unit)?) {
    Column(Modifier.fillMaxWidth().padding(12.dp).testTag("git-changes-error"),
        verticalArrangement = Arrangement.spacedBy(6.dp)) {
        HarnessText("无法加载更改", style = MaterialTheme.typography.titleSmall)
        HarnessText(message, color = HarnessTokens.Colors.TextMuted, style = MaterialTheme.typography.bodySmall)
        if (refresh != null) HarnessButton("刷新", refresh, testTag = "git-changes-error-refresh",
            variant = HarnessButtonVariant.Secondary, size = HarnessControlSize.Compact)
    }
}

/** Which of the review header's counts a change list produces. Pure: no repository access. */
public data class GitChangesCounts(val unstaged: Int, val staged: Int)

public fun gitChangesCounts(changes: List<GitChange>): GitChangesCounts = GitChangesCounts(
    unstaged = GitChangeFilter.Unstaged.count(changes),
    staged = GitChangeFilter.Staged.count(changes),
)

/**
 * `ReviewRefreshingIndicator`: the spinner Codex draws while review git data refreshes. The sentence
 * 「正在刷新更改」 (`codex.review.refreshGitQueries.inProgress`) is its accessible name — Codex sets it as
 * `aria-label` on a status span holding only a spinner — so it is never printed as text.
 */
@Composable
private fun HarnessRefreshSpinner() {
    CircularProgressIndicator(
        Modifier.size(HarnessTokens.Control.Icon).testTag("git-changes-refreshing").semantics {
            contentDescription = "正在刷新更改"
            liveRegion = LiveRegionMode.Polite
        },
        color = HarnessTokens.Colors.TextMuted, strokeWidth = 2.dp,
    )
}

/** `codex.review.stageFilter.empty.*`: which empty message the current half of the list needs. */
public enum class GitChangesEmpty { NoChanges, NoUnstaged, NoStaged }

/**
 * Empty hint for the selected half, or null when the filtered list has entries. A repository with
 * no changes at all reads 「尚无文件更改」; a filter that hides every existing change gets the
 * matching `codex.review.stageFilter.empty.*` message instead of pretending the tree is clean.
 */
public fun gitChangesEmpty(changes: List<GitChange>, filter: GitChangeFilter): GitChangesEmpty? = when {
    changes.isEmpty() -> GitChangesEmpty.NoChanges
    filter.filter(changes).isEmpty() -> when (filter) {
        GitChangeFilter.Unstaged -> GitChangesEmpty.NoUnstaged
        GitChangeFilter.Staged -> GitChangesEmpty.NoStaged
    }
    else -> null
}

/** The panel's single content decision: unavailable, loading, failed, an empty hint, or the list. */
public sealed interface GitChangesContent {
    public data class Unavailable(val reason: String) : GitChangesContent
    public data object Loading : GitChangesContent
    public data class Failed(val message: String) : GitChangesContent
    public data class Empty(val state: GitChangesEmpty) : GitChangesContent
    public data class Changes(val visible: List<GitChange>) : GitChangesContent
}

/**
 * Review reads happen through the app-owned controller, so the panel never invents a state: an
 * unread status is [GitChangesContent.Loading], a failed read keeps the real failure message, and
 * the change list is always the controller's own snapshot filtered by the selected stage filter.
 */
public fun gitChangesContent(state: GitState): GitChangesContent {
    state.unavailableReason?.let { return GitChangesContent.Unavailable(it) }
    val status = state.status
    return when (status) {
        GitRead.Unselected -> GitChangesContent.Loading
        GitRead.Loading -> GitChangesContent.Loading
        is GitRead.Failed -> GitChangesContent.Failed(status.failure.message)
        is GitRead.Ready -> {
            val changes = status.value.changes
            val empty = gitChangesEmpty(changes, state.changeFilter)
            if (empty != null) GitChangesContent.Empty(empty) else GitChangesContent.Changes(state.changeFilter.filter(changes))
        }
    }
}

/** 「+N −M」 for the header, counted from the patch the backend returned; null when it is all zero. */
public fun gitChangesLineStats(document: GitDiffDocument): String? =
    if (document.addedLines == 0 && document.deletedLines == 0) null
    else "+${document.addedLines} −${document.deletedLines}"
