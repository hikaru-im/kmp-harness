package im.hikaru.harness.client.git

import androidx.compose.foundation.text.BasicTextField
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
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import im.hikaru.harness.client.shell.HarnessChangesPage
import im.hikaru.harness.client.shell.LocalHarnessPaneTab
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
    onSelectBaseBranch: (String) -> Unit = {},
    onRefresh: () -> Unit = {},
    onReviewDiffOptionsChange: (loadFullFiles: Boolean?, hideWhitespace: Boolean?) -> Unit = { _, _ -> },
    onRequestPreviews: (List<String>) -> Unit = {},
    onStageChange: (GitStageAction, String) -> Unit = { _, _ -> },
    onHunkStageChange: (GitStageAction, String, String) -> Unit = { _, _, _ -> },
    revealPath: String? = null,
    onRevealConsumed: () -> Unit = {},
    unavailableReason: String? = null,
    workspaceMode: Boolean? = null,
) {
    val filter = state.changeFilter
    val ready = (state.status as? GitRead.Ready<GitStatusSnapshot>)?.value
    val workspace = workspaceMode ?: (LocalHarnessPaneTab.current?.id == HarnessChangesPage.id)
    val panelState = if (workspace) state.copy(
        reviewDiff = state.workspaceReviewDiff,
        reviewDiffRequest = state.workspaceReviewDiffRequest,
    ) else state
    val reviewCanStage = state.canStage && !(workspace && panelState.reviewDiffRequest.source == GitDiffSource.BaseBranch)
    val readyDiff = (panelState.reviewDiff as? GitRead.Ready<GitDiffSnapshot>)?.value
        ?.takeIf { it.request.source == filter.diffSource ||
            (workspace && it.request.source == GitDiffSource.BaseBranch && !it.request.baseRef.isNullOrBlank()) }
    val document = if (readyDiff != null) remember(readyDiff.patch) { parseGitDiff(readyDiff.patch) } else null
    var selectedPath by remember(filter, readyDiff?.patch) { mutableStateOf<String?>(null) }
    var pendingRevealPath by remember(filter, readyDiff?.patch) { mutableStateOf<String?>(null) }
    fun selectPath(path: String) { selectedPath = path; pendingRevealPath = path }
    var fileQuery by remember { mutableStateOf("") }
    var filesVisible by remember { mutableStateOf(true) }
    // Wrap is a view preference, independent of the current source, patch and content state.
    val wrapState = remember { mutableStateOf(false) }
    Column(modifier.fillMaxSize().testTag("git-changes-panel")) {
        if (unavailableReason != null) {
            GitChangesError(unavailableReason, refresh = null)
            return@Column
        }
        @Composable fun Header(controls: (@Composable () -> Unit)? = null) {
            if (workspace) {
                GitChangesHeader(panelState, ready?.changes.orEmpty(), document, onSelectFilter, onSelectSource,
                    onSelectBaseBranch, onSelectPath = ::selectPath, onRefresh, wrapState.value, { wrapState.value = it },
                    controls, filesVisible, { filesVisible = !filesVisible })
            } else {
                GitChangesLegacyHeader(state, ready?.changes.orEmpty(), document, onSelectFilter, onSelectSource,
                    onSelectPath = ::selectPath, onRefresh, wrapState.value, { wrapState.value = it })
            }
        }
        val statusContent = gitChangesContent(state)
        val content = if (workspace && panelState.reviewDiffRequest.source == GitDiffSource.BaseBranch && document != null) {
            GitChangesContent.Changes(document.files.map { file ->
                val status = when (file.status) {
                    GitDiffFileStatus.Added -> 'A'
                    GitDiffFileStatus.Deleted -> 'D'
                    GitDiffFileStatus.Renamed -> 'R'
                    GitDiffFileStatus.Copied -> 'C'
                    GitDiffFileStatus.Modified -> 'M'
                }
                GitChange(file.path, indexStatus = ' ', worktreeStatus = status)
            })
        } else statusContent
        if (!workspace || content !is GitChangesContent.Changes || document == null) Header()
        when (content) {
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
                if (workspace) {
                val visibleFiles = content.visible.filter { it.path.contains(fileQuery, ignoreCase = true) }
                GitChangesDiff(panelState, document, onRefresh, onRequestPreviews,
                    onReviewDiffOptionsChange = onReviewDiffOptionsChange,
                    revealPath = revealPath ?: pendingRevealPath,
                    onRevealConsumed = {
                        pendingRevealPath = null
                        if (revealPath != null) onRevealConsumed()
                    },
                    onHunkStageChange = onHunkStageChange,
                    allowStage = reviewCanStage,
                    onSelectPath = ::selectPath,
                    wrapState = wrapState,
                    workspace = true,
                    workspaceHeader = { controls -> Header(controls) },
                    workspaceSidebar = if (!filesVisible) null else {{
                        Column(Modifier.width(249.dp).fillMaxHeight().testTag("git-changes-files")) {
                            Row(Modifier.padding(8.dp).fillMaxWidth().height(28.dp).clip(CircleShape)
                                .border(1.dp, HarnessTokens.Colors.Border, CircleShape).padding(horizontal = 12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                HarnessIcon(HarnessIconName.Search, Modifier.size(14.dp), tint = HarnessTokens.Colors.TextMuted)
                                Box(Modifier.weight(1f)) {
                                    if (fileQuery.isEmpty()) HarnessText("筛选文件...",
                                        color = HarnessTokens.Colors.TextMuted, style = MaterialTheme.typography.bodySmall)
                                    BasicTextField(value = fileQuery, onValueChange = { fileQuery = it },
                                        modifier = Modifier.fillMaxWidth().testTag("git-changes-file-filter"), singleLine = true,
                                        textStyle = MaterialTheme.typography.bodySmall.copy(color = HarnessTokens.Colors.Text))
                                }
                            }
                            Row(Modifier.fillMaxWidth().height(21.dp).padding(horizontal = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                HarnessIcon(HarnessIconName.ChevronDown, Modifier.size(12.dp), tint = HarnessTokens.Colors.TextMuted)
                                HarnessText("已更改的文件", style = MaterialTheme.typography.bodySmall)
                            }
                            Column(Modifier.fillMaxWidth().weight(1f).padding(horizontal = 4.dp)
                                .verticalScroll(rememberScrollState())) {
                                visibleFiles.forEach { change ->
                                    GitChangesFileRow(change, document, reviewCanStage,
                                        selected = change.path == (selectedPath ?: document?.files?.firstOrNull()?.path),
                                        onSelect = { selectPath(change.path) }, onStageChange)
                                }
                            }
                        }
                    }})
                } else {
                    GitChangesDiff(panelState, document, onRefresh, onRequestPreviews,
                        revealPath = revealPath ?: pendingRevealPath,
                        onRevealConsumed = { pendingRevealPath = null; if (revealPath != null) onRevealConsumed() },
                        onHunkStageChange = onHunkStageChange, wrapState = wrapState)
                    Column(Modifier.fillMaxWidth().heightIn(max = 220.dp).testTag("git-changes-files")
                        .verticalScroll(rememberScrollState()).padding(horizontal = 12.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        content.visible.forEach { change ->
                            GitChangesFileRow(change, document, reviewCanStage,
                                selected = change.path == (selectedPath ?: document?.files?.firstOrNull()?.path),
                                onSelect = { selectPath(change.path) }, onStageChange)
                        }
                    }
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
private fun GitChangesLegacyHeader(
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
        ReviewSourceDropdown(state, onSelectSource, onSelectBaseBranch = {})
        document?.let { GitChangesFileJumpDropdown(it, onSelectPath) }
        document?.let(::gitChangesLineStats)?.let { stats -> HarnessText(stats, Modifier.testTag("git-changes-stats"),
            style = MaterialTheme.typography.bodySmall, color = HarnessTokens.Colors.TextMuted) }
        val refreshing = state.reviewDiff is GitRead.Loading || state.status is GitRead.Loading
        if (refreshing) HarnessRefreshSpinner()
        Spacer(Modifier.weight(1f))
        AutoWrapButton(wrap, onWrapChange)
        ReviewOptionsMenu(state, onRefresh)
    }
}

@Composable
private fun GitChangesHeader(
    state: GitState,
    changes: List<GitChange>,
    document: GitDiffDocument?,
    onSelectFilter: (GitChangeFilter) -> Unit,
    onSelectSource: (GitDiffSource) -> Unit,
    onSelectBaseBranch: (String) -> Unit,
    onSelectPath: (String) -> Unit,
    onRefresh: () -> Unit,
    wrap: Boolean,
    onWrapChange: (Boolean) -> Unit,
    diffControls: (@Composable () -> Unit)?,
    filesVisible: Boolean,
    onToggleFiles: () -> Unit,
) {
    val refreshing = state.reviewDiff is GitRead.Loading || state.status is GitRead.Loading
    Row(Modifier.fillMaxWidth().height(48.dp).testTag("git-changes-header")
        .background(HarnessTokens.Colors.SurfaceElevated).padding(horizontal = 8.dp),
        verticalAlignment = Alignment.CenterVertically) {
        Row(Modifier.height(34.dp).clip(CircleShape).border(1.dp, HarnessTokens.Colors.BorderSubtle, CircleShape)
            .testTag("git-changes-source-group").padding(start = 3.dp), verticalAlignment = Alignment.CenterVertically) {
            ReviewSourceDropdown(state, onSelectSource, onSelectBaseBranch, showChevron = true)
            document?.let {
                Spacer(Modifier.width(2.dp))
                HarnessText("+${it.files.sumOf { file -> file.addedLines }}", Modifier.offset(y = 1.dp),
                    color = HarnessTokens.Colors.DiffAdded, style = MaterialTheme.typography.bodySmall)
                Spacer(Modifier.width(4.dp))
                HarnessText("-${it.files.sumOf { file -> file.deletedLines }}",
                    Modifier.offset(y = 1.dp).padding(end = 10.dp),
                    color = HarnessTokens.Colors.DiffRemoved, style = MaterialTheme.typography.bodySmall)
            }
        }
        Spacer(Modifier.weight(1f))
        Row(verticalAlignment = Alignment.CenterVertically) {
            if (diffControls == null) ReviewOptionsMenu(state, onRefresh)
            if (diffControls != null) {
                diffControls()
            } else {
                document?.let { GitChangesFileJumpDropdown(it, onSelectPath) }
                HarnessIconButton("刷新", onRefresh, testTag = "git-changes-refresh",
                    state = HarnessButtonState(enabled = state.canRefresh && !state.pageMutationBusy && !refreshing),
                    size = HarnessControlSize.Compact) {
                    if (refreshing) HarnessRefreshSpinner() else HarnessIcon(HarnessIconName.Refresh, Modifier.size(14.dp))
                }
                AutoWrapButton(wrap, onWrapChange)
            }
        }
        Spacer(Modifier.width(6.dp))
        HarnessIconButton(if (filesVisible) "隐藏文件" else "显示文件", onToggleFiles,
            state = HarnessButtonState(selected = filesVisible), testTag = "git-changes-file-visibility", size = HarnessControlSize.Compact) {
            HarnessIcon(HarnessIconName.Folder, Modifier.size(16.dp))
        }
    }
    Box(Modifier.fillMaxWidth().height(1.dp).background(HarnessTokens.Colors.BorderSubtle))
}

@Composable
internal fun AutoWrapButton(wrap: Boolean, onWrapChange: (Boolean) -> Unit, mutedIcon: Boolean = false) {
    val interactions = remember { MutableInteractionSource() }
    val focused by interactions.collectIsFocusedAsState()
    val keyboardFocus = androidx.compose.ui.platform.LocalInputModeManager.current.inputMode == androidx.compose.ui.input.InputMode.Keyboard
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
                .border(1.dp, if (focused && keyboardFocus) palette.BorderFocused else Color.Transparent, CircleShape)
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
            Canvas(Modifier.size(16.dp)) {
                drawWrapGlyph(if (mutedIcon) palette.TextMuted else palette.Text, compact = mutedIcon)
            }
        }
    }
}

private fun DrawScope.drawWrapGlyph(color: Color, compact: Boolean = false) {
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
    withTransform({ scale(if (compact) 0.78f else 1f, 1f, pivot = Offset(size.width / 2f, 0f)) }) {
        drawPath(path, color, style = Stroke(width = (if (compact) 1.2f else 1.35f) * unit,
            cap = StrokeCap.Round, join = StrokeJoin.Round))
    }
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
 * Codex's Review source control is separate from the stage filter. Workspace Changes also offers
 * comparisons against branches returned by the repository; cloud, last-turn, commit and PR sources
 * are not fabricated as empty data. The thread panel keeps its two local review sources.
 */
@Composable
private fun ReviewSourceDropdown(
    state: GitState,
    onSelect: (GitDiffSource) -> Unit,
    onSelectBaseBranch: (String) -> Unit,
    showChevron: Boolean = false,
) {
    val request = state.reviewDiffRequest
    val workspace = showChevron
    val selected = if (workspace) request.source else state.changeFilter.diffSource
    val branches = (state.branches as? GitRead.Ready<List<GitBranch>>)?.value.orEmpty()
    val selectedBranch = branches.firstOrNull { it.ref == request.baseRef }
    var expanded by remember(selected, request.baseRef) { mutableStateOf(false) }
    var branchesExpanded by remember(selected, request.baseRef, branches) { mutableStateOf(false) }
    var branchMenuOpen by remember(selected, request.baseRef, branches) { mutableStateOf(false) }
    val options = listOf(GitDiffSource.WorkingTree, GitDiffSource.Index)
    val branchEntry = when (state.branches) {
        GitRead.Unselected, GitRead.Loading -> "正在加载分支…"
        is GitRead.Failed -> "分支读取失败"
        is GitRead.Ready -> if (branches.isEmpty()) "没有可比较分支" else "分支"
    }
    val menuItems = buildList {
        options.forEach { source -> add(HarnessMenuEntry.Item(
            key = source.name,
            text = when (source) {
                GitDiffSource.WorkingTree -> "未提交"
                GitDiffSource.Index -> "暂存区"
                GitDiffSource.BaseBranch -> "基准分支"
            },
            selected = source == selected,
            testTag = "git-changes-source-" + source.name.lowercase(),
        )) }
        if (workspace) {
            add(HarnessMenuEntry.Separator)
            add(HarnessMenuEntry.Item(
                key = "base-branch",
                text = branchEntry,
                enabled = state.branches is GitRead.Ready && branches.isNotEmpty(),
                selected = selected == GitDiffSource.BaseBranch,
                testTag = "git-changes-source-branch",
            ))
        }
    }
    @Composable fun SourceAnchor(toggle: () -> Unit) {
        val text = when (selected) {
            GitDiffSource.WorkingTree -> "未提交"
            GitDiffSource.Index -> "暂存区"
            GitDiffSource.BaseBranch -> selectedBranch?.let { gitRefLabel(it.ref) }
                ?: request.baseRef?.let(::gitRefLabel) ?: "基准分支"
        }
        if (showChevron) {
            val interactions = remember { MutableInteractionSource() }
            val hovered by interactions.collectIsHoveredAsState()
            val focused by interactions.collectIsFocusedAsState()
            val keyboardFocus = androidx.compose.ui.platform.LocalInputModeManager.current.inputMode == androidx.compose.ui.input.InputMode.Keyboard
            Row(Modifier.height(28.dp).clip(CircleShape)
                .background(if (hovered) HarnessTokens.Colors.HoverBackground else Color.Transparent)
                .border(1.dp, if (focused && keyboardFocus) HarnessTokens.Colors.BorderFocused else Color.Transparent, CircleShape)
                .hoverable(interactions).harnessPointer()
                .clickable(interactionSource = interactions, indication = null, role = Role.Button, onClick = toggle)
                .testTag("git-changes-source").padding(start = 12.dp, end = 6.dp),
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                HarnessText(text, Modifier.offset(y = 1.dp), style = MaterialTheme.typography.bodySmall.copy(
                    fontSize = androidx.compose.ui.unit.TextUnit(13f, androidx.compose.ui.unit.TextUnitType.Sp),
                    lineHeight = androidx.compose.ui.unit.TextUnit(20f, androidx.compose.ui.unit.TextUnitType.Sp)))
                HarnessIcon(HarnessIconName.ChevronDown, Modifier.offset(y = 1.dp).size(12.dp))
            }
        } else HarnessButton(text, toggle, testTag = "git-changes-source",
            variant = HarnessButtonVariant.Ghost, size = HarnessControlSize.Compact)
    }
    if (branchesExpanded) HarnessMenu(
        expanded = branchMenuOpen,
        entries = listOf(HarnessMenuEntry.Item(
            key = "back",
            text = "返回来源",
            testTag = "git-changes-branch-back",
        )) + branches.map { branch -> HarnessMenuEntry.Item(
            key = branch.ref,
            text = gitRefLabel(branch.ref) + if (branch.current) "（当前）" else "",
            selected = request.source == GitDiffSource.BaseBranch && request.baseRef == branch.ref,
            testTag = "git-changes-branch-" + branch.ref.replace(Regex("[^A-Za-z0-9_-]"), "-"),
        ) },
        // Keep this menu composed when it closes: HarnessMenu dispatches selections after dismissal.
        onExpandedChange = { branchMenuOpen = it },
        onSelect = { ref ->
            branchesExpanded = false
            if (ref == "back") expanded = true
            else branches.firstOrNull { it.ref == ref }?.let { onSelectBaseBranch(it.ref) }
        },
        popupModifier = Modifier.testTag("git-changes-branch-menu"),
        popupWidth = 202.dp,
        itemHeight = 28.5.dp,
        anchor = { toggle ->
            SourceAnchor {
                if (branchMenuOpen) toggle()
                else {
                    branchesExpanded = false
                    expanded = true
                }
            }
        },
    ) else HarnessMenu(
        expanded = expanded,
        entries = menuItems,
        onExpandedChange = { expanded = it },
        onSelect = { key ->
            when {
                key == "base-branch" && branches.isNotEmpty() -> {
                    branchMenuOpen = true
                    branchesExpanded = true
                }
                else -> options.firstOrNull { it.name == key }?.let(onSelect)
            }
        },
        popupModifier = Modifier.testTag("git-changes-source-menu"),
        popupWidth = if (showChevron) 202.dp else null,
        itemHeight = if (showChevron) 28.5.dp else HarnessTokens.Control.Row,
        anchor = { toggle -> SourceAnchor(toggle) },
    )
}

@Composable
internal fun GitChangesFileJumpDropdown(
    document: GitDiffDocument,
    onSelect: (String) -> Unit,
    mutedIcon: Boolean = false,
    compact: Boolean = false,
) {
    var expanded by remember(document) { mutableStateOf(false) }
    var query by remember(document) { mutableStateOf("") }
    var searchFocused by remember(document) { mutableStateOf(false) }
    val files = document.files
    val visibleFiles = if (compact && query.isNotBlank()) {
        files.filter { it.path.contains(query.trim(), ignoreCase = true) }
    } else files
    if (files.isEmpty()) return
    HarnessMenu(
        expanded = expanded,
        entries = visibleFiles.map { file ->
            HarnessMenuEntry.Item(
                key = file.path,
                text = file.path,
                testTag = "git-changes-jump-" + file.path,
            )
        },
        onExpandedChange = { next ->
            if (next) query = ""
            expanded = next
        },
        onSelect = { key -> files.firstOrNull { it.path == key }?.let { onSelect(it.path) } },
        popupModifier = Modifier.testTag("git-changes-file-jump-menu"),
        popupWidth = if (compact) 360.dp else null,
        itemHeight = if (compact) 28.5.dp else HarnessTokens.Control.Row,
        headerContent = if (compact) {
            {
                val searchFocusRequester = remember { FocusRequester() }
                LaunchedEffect(searchFocusRequester) { searchFocusRequester.requestFocus() }
                Box(Modifier.fillMaxWidth().height(28.dp), contentAlignment = Alignment.CenterStart) {
                    HarnessIcon(HarnessIconName.Search, Modifier.padding(start = 12.dp).size(14.dp),
                        tint = HarnessTokens.Colors.TextMuted)
                    BasicTextField(
                        value = query,
                        onValueChange = { query = it },
                        modifier = Modifier.padding(start = 28.dp).width(316.dp).height(19.dp)
                            .focusRequester(searchFocusRequester)
                            .onFocusChanged { searchFocused = it.isFocused }
                            .testTag("git-changes-jump-search"),
                        singleLine = true,
                        textStyle = MaterialTheme.typography.bodySmall.copy(color = HarnessTokens.Colors.Text),
                        decorationBox = { innerTextField ->
                            Box {
                                if (query.isEmpty()) HarnessText("跳转到文件", color = HarnessTokens.Colors.TextMuted)
                                innerTextField()
                            }
                        },
                    )
                }
            }
        } else null,
        emptyContent = if (compact) {
            { HarnessText("没有匹配的文件", Modifier.fillMaxWidth().testTag("git-changes-jump-empty"),
                color = HarnessTokens.Colors.TextMuted) }
        } else null,
        isHeaderInputFocused = if (compact) ({ searchFocused }) else null,
        anchor = { toggle -> HarnessIconButton("跳转文件", toggle,
            state = HarnessButtonState(), testTag = "git-changes-file-jump", size = HarnessControlSize.Compact) {
            if (mutedIcon) GitWorkspaceToolbarIcon(GitWorkspaceToolbarGlyph.FileSearch)
            else HarnessIcon(HarnessIconName.Search, Modifier.size(14.dp), tint = HarnessTokens.Colors.Text)
        } },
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
internal fun GitChangeFileGlyph(modifier: Modifier = Modifier, untracked: Boolean = false) {
    val ink = if (untracked) HarnessTokens.Colors.DiffAdded else HarnessTokens.Colors.TextMuted
    Canvas(modifier) {
        val stroke = 1.dp.toPx()
        val left = 1.dp.toPx()
        val top = 1.dp.toPx()
        val fold = size.width * 0.62f
        drawRoundRect(ink, Offset(left, top), Size(size.width * 0.72f, size.height * 0.82f),
            androidx.compose.ui.geometry.CornerRadius(1.dp.toPx()), style = Stroke(stroke))
        drawLine(ink, Offset(fold, top), Offset(fold, size.height * 0.28f), stroke)
        drawLine(ink, Offset(fold, size.height * 0.28f), Offset(size.width * 0.73f, size.height * 0.28f), stroke)
        drawLine(ink, Offset(size.width * 0.22f, size.height * 0.52f), Offset(size.width * 0.52f, size.height * 0.52f), stroke)
        drawLine(ink, Offset(size.width * 0.22f, size.height * 0.68f), Offset(size.width * 0.52f, size.height * 0.68f), stroke)
    }
}

@Composable
private fun GitChangesFileRow(
    change: GitChange,
    document: GitDiffDocument?,
    canStage: Boolean,
    selected: Boolean,
    onSelect: () -> Unit,
    onStageChange: (GitStageAction, String) -> Unit,
) {
    val file = document?.files?.firstOrNull { it.path == change.path || it.originalPath == change.path }
    val action = when {
        GitStageAction.Stage.accepts(change) -> GitStageAction.Stage
        GitStageAction.Unstage.accepts(change) -> GitStageAction.Unstage
        else -> null
    }
    val workspace = LocalHarnessPaneTab.current?.id == HarnessChangesPage.id
    Row(Modifier.fillMaxWidth().height(28.dp).clip(androidx.compose.foundation.shape.RoundedCornerShape(6.dp))
        .background(if (workspace && selected) Color(0xFFE9F3FF) else Color.Transparent)
        .clickable(onClick = onSelect)
        .semantics { this.selected = selected }
        .testTag("git-changes-file-" + change.path).padding(horizontal = if (workspace) 8.dp else 12.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        GitChangeFileGlyph(Modifier.size(14.dp), change.untracked)
        HarnessText(change.path, Modifier.weight(1f),
            color = if (change.untracked) HarnessTokens.Colors.DiffAdded else if (selected) HarnessTokens.Colors.Accent else HarnessTokens.Colors.Text,
            style = MaterialTheme.typography.bodySmall)
        if (file != null) HarnessText("+${file.addedLines}", color = HarnessTokens.Colors.DiffAdded,
            style = MaterialTheme.typography.bodySmall)
        if (workspace) {
            if (action != null) {
                val ink = if (change.untracked) HarnessTokens.Colors.DiffAdded else HarnessTokens.Colors.TextMuted
                Canvas(Modifier.size(12.dp).semantics { stateDescription = if (action == GitStageAction.Stage) "未暂存" else "已暂存" }) {
                    val stroke = 1.dp.toPx()
                    drawRoundRect(ink, Offset(1.dp.toPx(), 1.dp.toPx()),
                        Size(size.width - 2.dp.toPx(), size.height - 2.dp.toPx()),
                        androidx.compose.ui.geometry.CornerRadius(2.dp.toPx()), style = Stroke(stroke))
                    if (action == GitStageAction.Stage) {
                        drawLine(ink, Offset(size.width / 2, 3.dp.toPx()), Offset(size.width / 2, size.height - 3.dp.toPx()), stroke)
                        drawLine(ink, Offset(3.dp.toPx(), size.height / 2), Offset(size.width - 3.dp.toPx(), size.height / 2), stroke)
                    } else {
                        drawLine(ink, Offset(3.dp.toPx(), size.height / 2), Offset(size.width - 3.dp.toPx(), size.height / 2), stroke)
                    }
                }
            }
        } else if (action != null) HarnessIconButton(if (action == GitStageAction.Stage) "暂存" else "取消暂存",
            { onStageChange(action, change.path) }, testTag = "git-changes-${action.name.lowercase()}-" + change.path,
            state = HarnessButtonState(enabled = canStage), size = HarnessControlSize.Compact) {
            HarnessIcon(if (change.untracked) HarnessIconName.Plus else HarnessIconName.Section, Modifier.size(12.dp))
        }
    }
}

@Composable
private fun GitChangesDiff(
    state: GitState,
    document: GitDiffDocument?,
    onRefresh: () -> Unit,
    onRequestPreviews: (List<String>) -> Unit,
    onReviewDiffOptionsChange: (loadFullFiles: Boolean?, hideWhitespace: Boolean?) -> Unit = { _, _ -> },
    revealPath: String? = null,
    onRevealConsumed: () -> Unit = {},
    onHunkStageChange: (GitStageAction, String, String) -> Unit = { _, _, _ -> },
    allowStage: Boolean = true,
    onSelectPath: (String) -> Unit = {},
    wrapState: MutableState<Boolean>,
    workspace: Boolean = false,
    workspaceHeader: (@Composable (@Composable () -> Unit) -> Unit)? = null,
    workspaceSidebar: (@Composable () -> Unit)? = null,
) {
    val diff = state.reviewDiff
    when {
        diff is GitRead.Failed -> HarnessText(diff.failure.message,
            Modifier.padding(12.dp).testTag("git-changes-diff-failed"),
            color = HarnessTokens.Colors.Danger, style = MaterialTheme.typography.bodySmall)
        document == null -> HarnessText("正在加载差异",
            Modifier.padding(12.dp).testTag("git-changes-diff-pending"),
            color = HarnessTokens.Colors.TextMuted, style = MaterialTheme.typography.bodySmall)
        document.files.isEmpty() && !workspace -> HarnessText("所选比较没有差异。",
            Modifier.padding(12.dp).testTag("git-changes-diff-empty"),
            color = HarnessTokens.Colors.TextMuted, style = MaterialTheme.typography.bodySmall)
        // GitPatch already owns a bounded viewport with its own scroll; wrapping it in another
        // verticalScroll would nest two scrollable axes and swallow the diff's own gestures.
        else -> Column((if (workspace) Modifier.fillMaxSize() else Modifier.fillMaxWidth())
            .testTag("git-changes-diff")) {
            GitPatch(patch = (diff as? GitRead.Ready<GitDiffSnapshot>)?.value?.patch.orEmpty(),
                previewFiles = state.previewFiles,
                hideWhitespace = state.reviewDiffRequest.hideWhitespace,
                onToggleHideWhitespace = { onReviewDiffOptionsChange(null, it) },
                loadFullFiles = state.reviewDiffRequest.loadFullFiles,
                onToggleLoadFullFiles = { onReviewDiffOptionsChange(it, null) },
                onRequestPreviews = onRequestPreviews,
                onSelectPath = onSelectPath,
                wrapState = wrapState,
                workspace = workspace, reviewOptionsEnabled = true,
                workspaceHeader = workspaceHeader, workspaceSidebar = workspaceSidebar,
                onRefresh = onRefresh,
                refreshDisabled = !state.canRefresh || state.pageMutationBusy,
                revealPath = revealPath,
                onRevealConsumed = onRevealConsumed,
                hunkAction = if (allowStage && state.canStage) {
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
