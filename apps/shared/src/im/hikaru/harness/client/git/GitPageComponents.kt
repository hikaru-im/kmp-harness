package im.hikaru.harness.client.git

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.LocalTextStyle
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.layout.positionInParent
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import im.hikaru.harness.client.page.SettingsFormCard
import im.hikaru.harness.ui.foundation.*
import kotlin.math.roundToInt
import kotlinx.coroutines.launch

/** Optional read-only event observation; absent in normal app composition and adds no UI. */
public data class GitSelectEvent(
    val tag: String, val instance: Any, val kind: String, val enabled: Boolean?, val expanded: Boolean?,
    val detail: String = "",
)
public val LocalGitSelectEventObserver = staticCompositionLocalOf<((GitSelectEvent) -> Unit)?> { null }

// UI readiness is deliberately stricter than GitState.canRefresh. Failed reads remain retryable.
internal val GitState.pageMutationBusy: Boolean get() = creationBusy || checkoutBusy || commitBusy
internal val GitState.pageReading: Boolean get() = repository is GitRead.Loading || status is GitRead.Loading ||
    branches is GitRead.Loading || worktrees is GitRead.Loading || diff is GitRead.Loading || commitSnapshot is GitRead.Loading
internal val GitState.pageCanRead: Boolean get() = unavailableReason == null && !pageMutationBusy && !pageReading
internal val GitState.pageReady: Boolean get() = pageCanRead &&
    (repository as? GitRead.Ready<GitRepository>)?.value?.binding == binding && binding != null

@Composable
internal fun GitPageCard(content: @Composable ColumnScope.() -> Unit) {
    SettingsFormCard {
        Column(Modifier.fillMaxWidth().padding(vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(12.dp), content = content)
    }
}

/** Full paths/refs can be selected or horizontally scrolled without widening the page. */
@Composable
internal fun GitPageValue(value: String, tag: String, muted: Boolean = false) {
    SelectionContainer {
        Box(Modifier.fillMaxWidth()) {
            HarnessText(value, Modifier.testTag(tag).horizontalScroll(rememberScrollState()),
                color = if (muted) HarnessTokens.Colors.TextMuted else HarnessTokens.Colors.Text,
                style = MaterialTheme.typography.bodySmall.copy(
                    fontFamily = FontFamily.Monospace,
                    fontSize = 12.5.sp,
                    lineHeight = 18.sp,
                ))
        }
    }
}

/** Session picker stays above the page scroll area; retained popup callbacks cannot redirect a new selection. */
@Composable
internal fun GitSessionDirectoryPicker(
    controller: GitController, state: GitState, bindingReady: Boolean, choices: List<String>, compact: Boolean = false,
) {
    val options = (listOf<String?>(null) + choices + listOfNotNull(state.selectedCwd)).distinct()
    val selection = remember(controller, state.binding, state.selectedCwd) { booleanArrayOf(true) }
    val latestSelection by rememberUpdatedState(selection)
    val latestReady by rememberUpdatedState(bindingReady)
    val latestOptions by rememberUpdatedState(options)
    val observer = LocalGitSelectEventObserver.current
    DisposableEffect(selection) {
        observer?.invoke(GitSelectEvent("git-session-cwd", selection, "selection-attach", null, null,
            "binding=${state.binding}, cwd=${state.selectedCwd}, bindingReady=$bindingReady"))
        onDispose {
            selection[0] = false
            observer?.invoke(GitSelectEvent("git-session-cwd", selection, "selection-dispose", null, null,
                "binding=${state.binding}, cwd=${state.selectedCwd}"))
        }
    }
    val current = controller.state.value
    val enabled = bindingReady && state.binding?.access == GitAccess.LocalReadOnly && state.pageCanRead &&
        current.binding == state.binding && current.selectedCwd == state.selectedCwd && current.pageCanRead
    SideEffect {
        observer?.invoke(GitSelectEvent("git-session-cwd", selection, "picker-applied", enabled, null,
            "binding=${state.binding}, cwd=${state.selectedCwd}, bindingReady=$bindingReady, " +
                "stateCanRead=${state.pageCanRead}, liveBinding=${current.binding}, liveCwd=${current.selectedCwd}, " +
                "liveCanRead=${current.pageCanRead}, selectionAlive=${selection[0]}"))
    }
    val compactLabel = remember(state.selectedCwd) {
        state.selectedCwd?.trimEnd('/')?.substringAfterLast('/')?.takeIf { it.isNotBlank() } ?: "选择目录"
    }
    key(selection) {
        GitPageSelect(
            value = state.selectedCwd,
            options = options,
            label = { it ?: "选择目录" },
            enabled = enabled,
            testTag = "git-session-cwd",
            triggerLabel = if (compact) compactLabel else null,
            leadingIcon = if (compact) HarnessIconName.Folder else null,
            align = if (compact) HarnessPopoverAlign.End else HarnessPopoverAlign.Start,
            compactMenu = compact,
            directoryEntries = compact,
        ) { cwd ->
            val live = controller.state.value
            if (selection[0] && latestSelection === selection && latestReady && cwd in latestOptions &&
                live.binding == state.binding && live.selectedCwd == state.selectedCwd && live.pageCanRead) {
                controller.selectRepository(cwd)
            }
        }
    }
}

/** Bounded anchor and scrollable menu, with complete wrapping option labels. */
@Composable
internal fun <T> GitPageSelect(
    value: T, options: List<T>, label: (T) -> String, enabled: Boolean, testTag: String,
    triggerLabel: String? = null,
    leadingIcon: HarnessIconName? = null,
    align: HarnessPopoverAlign = HarnessPopoverAlign.Start,
    compactMenu: Boolean = false,
    directoryEntries: Boolean = false,
    onSelect: (T) -> Unit,
) {
    var expanded by remember { mutableStateOf(false) }
    val observer = LocalGitSelectEventObserver.current
    val instance = remember { Any() }
    val active = remember { booleanArrayOf(true) }
    val latestEnabled by rememberUpdatedState(enabled)
    val latestSelect by rememberUpdatedState(onSelect)
    // Value equality and ordered option equality preserve a lifetime. Removal/reordering or A -> B -> A
    // creates a fresh lifetime, so an old index is never interpreted using a new options list.
    val snapshot = options.toList()
    val optionsLifetime = remember(snapshot, value) { Any() }
    val latestOptionsLifetime by rememberUpdatedState(optionsLifetime)
    fun record(kind: String, detail: String = "") {
        observer?.invoke(GitSelectEvent(testTag, instance, kind, enabled, expanded, detail))
    }
    val latestRecord by rememberUpdatedState(::record)
    DisposableEffect(instance) {
        record("select-attach")
        onDispose { active[0] = false; latestRecord("select-dispose", "") }
    }
    SideEffect { record("applied", "options=${options.size}") }
    LaunchedEffect(enabled) {
        record("enabled-effect")
        if (!enabled) { expanded = false; record("disabled-close") }
    }
    val observation = if (observer == null) Modifier else Modifier.pointerInput(observer, instance) {
        latestRecord("pointer-probe-start", "")
        try {
            awaitPointerEventScope {
                while (true) {
                    val initial = awaitPointerEvent(PointerEventPass.Initial)
                    if (initial.type == PointerEventType.Press || initial.type == PointerEventType.Release ||
                        initial.type == PointerEventType.Scroll) {
                        latestRecord("pointer-initial", "type=${initial.type}, changes=${initial.changes.map {
                            "${it.id}:position=${it.position}, pressed=${it.pressed}, previous=${it.previousPressed}, consumed=${it.isConsumed}"
                        }}")
                        val final = awaitPointerEvent(PointerEventPass.Final)
                        latestRecord("pointer-final", "type=${final.type}, changes=${final.changes.map {
                            "${it.id}:position=${it.position}, pressed=${it.pressed}, previous=${it.previousPressed}, consumed=${it.isConsumed}"
                        }}")
                    }
                }
            }
        } finally { latestRecord("pointer-probe-stop", "") }
    }
    BoxWithConstraints(
        Modifier.then(if (compactMenu) Modifier else Modifier.fillMaxWidth()).then(observation),
    ) {
        val menuWidth = if (compactMenu) 360.dp else maxWidth.coerceAtMost(560.dp)
        val menuEntries = remember(snapshot, value, enabled, directoryEntries) {
            if (!directoryEntries) {
                snapshot.mapIndexed { index, option ->
                    HarnessMenuEntry.Item(index.toString(), label(option), enabled = enabled, selected = option == value)
                }
            } else {
                // Codex directory/project picker rule: real directories first with Folder icon + basename
                // (+ muted full path), followed by a hairline separator and the explicit clear-selection row.
                val indexed = snapshot.mapIndexed { index, option -> index to option }
                val directories = indexed.filter { it.second != null }.map { (index, option) ->
                    val rawPath = label(option)
                    val basename = rawPath.trimEnd('/').substringAfterLast('/').takeIf { it.isNotBlank() } ?: rawPath
                    HarnessMenuEntry.Item(
                        key = index.toString(),
                        text = basename,
                        secondaryText = rawPath,
                        icon = HarnessIconName.Folder,
                        enabled = enabled,
                        selected = option == value,
                    )
                }
                val clearItem = indexed.firstOrNull { it.second == null }?.let { (index, option) ->
                    HarnessMenuEntry.Item(
                        key = index.toString(),
                        text = "不指定目录",
                        icon = HarnessIconName.Close,
                        enabled = enabled,
                        selected = option == value,
                    )
                }
                buildList<HarnessMenuEntry> {
                    addAll(directories)
                    if (clearItem != null) {
                        if (directories.isNotEmpty()) add(HarnessMenuEntry.Separator)
                        add(clearItem)
                    }
                }
            }
        }
        // A retained semantics action belongs to its option lifetime, even when index keys and labels match.
        key(optionsLifetime) {
            HarnessMenu(
                expanded = expanded && enabled, enabled = enabled,
                entries = menuEntries,
                selectionScope = optionsLifetime,
                align = align,
                sideOffset = 5.dp,
                itemHeight = 29.dp,
                onExpandedChange = {
                    record("dismiss-before")
                    if (!it || active[0] && latestEnabled) expanded = it
                    record("dismiss-after")
                },
                onSelect = { key ->
                    val index = key.toIntOrNull()
                    if (active[0] && latestEnabled && latestOptionsLifetime === optionsLifetime && index != null && index in snapshot.indices) {
                        record("option", "index=$index")
                        latestSelect(snapshot[index])
                    }
                },
                modifier = if (compactMenu) Modifier else Modifier.fillMaxWidth(),
                popupModifier = Modifier.testTag("$testTag-menu"), popupWidth = menuWidth,
                popupMaxHeight = 320.dp, wrapLabels = true,
                onContentMountChange = if (observer == null) null else { mounted ->
                    latestRecord(if (mounted) "menu-content-attach" else "menu-content-dispose", "")
                },
                onContentApplied = if (observer == null) null else { -> record("menu-content-applied") },
                anchor = { toggle ->
                    val colors = HarnessTokens.Colors
                    val isDark = colors.Canvas.luminance() < 0.5f
                    val interaction = remember { MutableInteractionSource() }
                    val hovered by interaction.collectIsHoveredAsState()
                    val triggerShape = RoundedCornerShape(10.dp)
                    val triggerBg = when {
                        !enabled -> Color.Transparent
                        expanded || hovered -> colors.Text.copy(alpha = if (isDark) 0.08f else 0.055f)
                        else -> colors.SurfaceElevated
                    }
                    val borderColor = if (enabled) colors.Border else colors.BorderSubtle
                    Row(
                        Modifier
                            .then(if (compactMenu) Modifier.widthIn(min = 108.dp, max = 220.dp) else Modifier.fillMaxWidth())
                            .height(28.dp)
                            .harnessPointer(enabled)
                            .clip(triggerShape)
                            .background(triggerBg)
                            .border(1.dp, borderColor, triggerShape)
                            .hoverable(interaction, enabled = enabled)
                            .testTag(testTag)
                            .semantics { stateDescription = label(value) }
                            .clickable(
                                enabled = enabled,
                                interactionSource = interaction,
                                indication = null,
                                role = Role.Button,
                            ) {
                                if (active[0] && latestEnabled) { record("click-before"); toggle(); record("click-after") }
                            }
                            .padding(horizontal = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        leadingIcon?.let { icon ->
                            HarnessIcon(
                                icon,
                                size = 14.dp,
                                tint = if (enabled) colors.TextMuted else colors.TextDisabled,
                            )
                        }
                        HarnessText(
                            triggerLabel ?: label(value),
                            if (compactMenu) Modifier.weight(1f, fill = false) else Modifier.weight(1f),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            color = if (enabled) colors.Text else colors.TextDisabled,
                            style = MaterialTheme.typography.bodySmall.copy(
                                fontSize = 13.sp,
                                lineHeight = 18.sp,
                                fontWeight = FontWeight.Normal,
                            ),
                        )
                        HarnessIcon(
                            HarnessIconName.ChevronDown,
                            size = 14.dp,
                            tint = if (enabled) colors.TextMuted else colors.TextDisabled,
                        )
                    }
                },
            )
        }
    }
    if (triggerLabel == null && label(value).length > 64) GitPageValue(label(value), "$testTag-value", muted = true)
}

@Composable
internal fun GitPageList(tag: String, content: @Composable ColumnScope.() -> Unit) {
    Column(Modifier.fillMaxWidth().heightIn(max = 320.dp).testTag(tag).verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(12.dp), content = content)
}

@Composable
internal fun GitPatch(
    patch: String,
    previewFiles: Map<String, GitPreviewFile> = emptyMap(),
    onRequestPreviews: (List<String>) -> Unit = {},
    hideWhitespace: Boolean = false,
    onToggleHideWhitespace: (Boolean) -> Unit = {},
    loadFullFiles: Boolean = false,
    onToggleLoadFullFiles: (Boolean) -> Unit = {},
    onRefresh: () -> Unit = {},
    onSelectPath: (String) -> Unit = {},
    refreshDisabled: Boolean = false,
    copyGitApplyCommandDisabled: Boolean = false,
    contextExpansionAllowed: Boolean = true,
    /** A path a transcript card asked to reveal; the view opens and scrolls to it once. */
    revealPath: String? = null,
    onRevealConsumed: () -> Unit = {},
    hunkAction: GitStageAction? = null,
    onHunkAction: (GitDiffFile, Int, String, GitStageAction) -> Unit = { _, _, _, _ -> },
    wrapState: MutableState<Boolean> = remember { mutableStateOf(false) },
    workspace: Boolean = false,
    reviewOptionsEnabled: Boolean = false,
    workspaceHeader: (@Composable (@Composable () -> Unit) -> Unit)? = null,
    workspaceSidebar: (@Composable () -> Unit)? = null,
) {
    val document = remember(patch) { parseGitDiff(patch) }
    val clipboard = LocalClipboardManager.current
    val command = remember(patch) { gitApplyCommand(patch) }
    // Feedback only ever follows a click: an unparseable patch keeps the menu item enabled so the
    // 「未能生成 git apply 命令」 message is the result of the action, never a page-load warning.
    var copyFeedback by remember(patch) { mutableStateOf<String?>(null) }
    // The feedback line is emitted from inside GitDiffView so this composable keeps contributing the
    // exact same children to the caller's layout scope as before the copy action existed. Wrapping the
    // diff in an extra Column would re-parent its hint/toolbar/viewport and change their spacing.
    GitDiffView(document, wrapState.value, { wrapState.value = it }, previewFiles, onRequestPreviews,
        hideWhitespace, onToggleHideWhitespace, loadFullFiles, onToggleLoadFullFiles, onRefresh,
        refreshDisabled = refreshDisabled, onSelectPath = onSelectPath,
        onCopyGitApplyCommand = {
            if (command == null) copyFeedback = "未能生成 git apply 命令"
            else {
                clipboard.setText(AnnotatedString(command))
                copyFeedback = "已将 git apply 命令复制到剪贴板"
            }
        },
        copyGitApplyCommandDisabled = copyGitApplyCommandDisabled,
        copyFeedback = copyFeedback,
        contextExpansionAllowed = contextExpansionAllowed,
        initialRevealPath = revealPath,
        onInitialRevealConsumed = onRevealConsumed,
        hunkAction = hunkAction,
        onHunkAction = onHunkAction, workspace = workspace, reviewOptionsEnabled = reviewOptionsEnabled,
        workspaceHeader = workspaceHeader, workspaceSidebar = workspaceSidebar)
}

internal enum class GitWorkspaceToolbarGlyph { FileSearch, DiffLayout }

@Composable
internal fun GitWorkspaceToolbarIcon(glyph: GitWorkspaceToolbarGlyph) {
    // The reference toolbar's neutral icon ink is #7F8184 on white (49.4% black).
    val ink = HarnessTokens.Colors.Text.copy(alpha = 0.494118f)
    val added = HarnessTokens.Colors.DiffAdded.copy(alpha = 0.38f)
    val removed = HarnessTokens.Colors.DiffRemoved.copy(alpha = 0.38f)
    Canvas(Modifier.size(14.dp)) {
        val unit = size.minDimension / 14f
        val left = (size.width - 14f * unit) / 2f
        val top = (size.height - 14f * unit) / 2f
        withTransform({
            translate(left, top)
            scale(unit, unit, pivot = Offset.Zero)
        }) {
            val stroke = 1f
            when (glyph) {
                GitWorkspaceToolbarGlyph.FileSearch -> withTransform({
                    translate(-1f, 0f)
                    scale(1.08f, 1f, pivot = Offset(7f, 7f))
                }) {
                    val page = Path().apply {
                        moveTo(3f, 1.5f); lineTo(8f, 1.5f); lineTo(11f, 4.5f); lineTo(11f, 7f)
                        moveTo(8f, 1.7f); lineTo(8f, 4.7f); lineTo(11f, 4.7f)
                        moveTo(3f, 1.5f); lineTo(3f, 12.3f); lineTo(7f, 12.3f)
                    }
                    drawPath(page, ink, style = Stroke(stroke, cap = StrokeCap.Round))
                    drawCircle(ink, radius = 2.1f, center = Offset(9.6f, 9.3f), style = Stroke(stroke))
                    drawLine(ink, Offset(11.2f, 10.9f), Offset(13f, 12.7f), stroke, cap = StrokeCap.Round)
                }
                GitWorkspaceToolbarGlyph.DiffLayout -> withTransform({ scale(1f, 0.86f, pivot = Offset(7f, 7f)) }) {
                    val green = Path().apply { moveTo(1.7f, 2.2f); lineTo(11.8f, 2.2f); lineTo(1.7f, 11.2f); close() }
                    val red = Path().apply { moveTo(12.3f, 2.8f); lineTo(12.3f, 11.8f); lineTo(2.2f, 11.8f); close() }
                    drawPath(green, added)
                    drawPath(red, removed)
                    drawRoundRect(ink, topLeft = Offset(0.6f, 0.8f), size = Size(12.8f, 12.4f),
                        cornerRadius = androidx.compose.ui.geometry.CornerRadius(1.1f), style = Stroke(stroke))
                }
            }
        }
    }
}

/**
 * ASAR D01/D03: the original renders a diff as one block per file with a status and +/- statistics,
 * collapsible with a sticky header, and opens small diffs by default. The restored page exports the
 * auto-open limits; a diff beyond either one switches to the banner's single-file mode.
 */
@Composable
internal fun GitDiffView(
    document: GitDiffDocument,
    wrap: Boolean,
    onWrapChange: (Boolean) -> Unit,
    previewFiles: Map<String, GitPreviewFile> = emptyMap(),
    onRequestPreviews: (List<String>) -> Unit = {},
    hideWhitespace: Boolean = false,
    onToggleHideWhitespace: (Boolean) -> Unit = {},
    loadFullFiles: Boolean = false,
    onToggleLoadFullFiles: (Boolean) -> Unit = {},
    onRefresh: () -> Unit = {},
    onSelectPath: (String) -> Unit = {},
    refreshDisabled: Boolean = false,
    onCopyGitApplyCommand: () -> Unit = {},
    copyGitApplyCommandDisabled: Boolean = false,
    copyFeedback: String? = null,
    contextExpansionAllowed: Boolean = true,
    autoOpenMaxFiles: Int = GitDiffAutoOpenMaxFiles,
    autoOpenMaxChangedLines: Int = GitDiffAutoOpenMaxChangedLines,
    /** A transcript card's one-shot request to open and scroll to [initialRevealPath]. */
    initialRevealPath: String? = null,
    onInitialRevealConsumed: () -> Unit = {},
    hunkAction: GitStageAction? = null,
    onHunkAction: (GitDiffFile, Int, String, GitStageAction) -> Unit = { _, _, _, _ -> },
    workspace: Boolean = false,
    reviewOptionsEnabled: Boolean = false,
    workspaceHeader: (@Composable (@Composable () -> Unit) -> Unit)? = null,
    workspaceSidebar: (@Composable () -> Unit)? = null,
) {
    var layout by remember { mutableStateOf(GitDiffLayout.Unified) }
    var richPreview by remember { mutableStateOf(false) }
    // `wordDiffsEnabled.2` defaults to true in the original, so the emphasis is on until toggled off.
    var wordDiffs by remember { mutableStateOf(true) }
    // `hideDiffImports` defaults to false in the original (`Fu(hideDiffImports, !1)`), so imports stay
    // visible until the menu item is checked.
    var hideImports by remember { mutableStateOf(false) }
    val opensByDefault = gitDiffOpensByDefault(document, autoOpenMaxFiles, autoOpenMaxChangedLines)
    val largeDiff = !opensByDefault
    // Open/closed state lives here rather than inside each card, so the expand/collapse-all action
    // (`codex.review.expandOrCollapseDiffMenu.*`) and its menu label always agree with what is on screen.
    var expandedHeaders by remember(document, opensByDefault) {
        mutableStateOf(
            document.files.filter { opensByDefault && it.status != GitDiffFileStatus.Deleted }
                .map { it.header }.toSet(),
        )
    }
    fun setExpanded(header: String, open: Boolean) {
        expandedHeaders = when {
            !open -> expandedHeaders - header
            // The banner promises one file at a time for a large diff.
            largeDiff -> setOf(header)
            else -> expandedHeaders + header
        }
    }
    val allExpanded = document.files.isNotEmpty() && document.files.all { it.header in expandedHeaders }
    var searchOpen by remember { mutableStateOf(false) }
    var searchQuery by remember { mutableStateOf("") }
    val searchResult = remember(document, searchQuery) { findGitDiffMatches(document, searchQuery) }
    var activeMatchIndex by remember(document, searchQuery) { mutableStateOf(0) }
    val activeMatch = searchResult.matches.getOrNull(activeMatchIndex)
    var reveal by remember(document) { mutableStateOf<GitDiffReveal?>(null) }
    var revealNonce by remember { mutableStateOf(0) }
    // Choosing a hit opens (or, in single-file mode, replaces) its file and asks the card to scroll
    // the exact line into view once its Text layout exists.
    LaunchedEffect(activeMatch, searchQuery, document) {
        val match = activeMatch ?: return@LaunchedEffect
        expandedHeaders = if (largeDiff) setOf(match.fileHeader) else expandedHeaders + match.fileHeader
        revealNonce++
        reveal = GitDiffReveal(revealNonce, match.fileHeader, match.bodyLineIndex)
    }
    // A transcript file-change card names a path, not a line: open its file and land at the top of
    // the body. Consuming unconditionally keeps a path absent from this diff from retrying forever.
    LaunchedEffect(initialRevealPath, document) {
        val path = initialRevealPath ?: return@LaunchedEffect
        onInitialRevealConsumed()
        val file = document.files.firstOrNull { it.path == path || it.originalPath == path } ?: return@LaunchedEffect
        expandedHeaders = if (largeDiff) setOf(file.header) else expandedHeaders + file.header
        revealNonce++
        reveal = GitDiffReveal(revealNonce, file.header, 0)
    }
    // `fOr`: markdown, image, SVG and PDF files, never a deletion, and only while the toggle is on.
    val previewPaths = remember(document, richPreview) {
        if (!richPreview) emptyList()
        else document.files
            .filter { gitDiffPreviewKind(it.path, it.status == GitDiffFileStatus.Deleted, true) != GitDiffPreviewKind.Diff }
            .map { it.path }
    }
    // Re-request when the diff itself changes: the controller drops its cache then, so the card
    // must ask again instead of showing text that belonged to the previous patch.
    LaunchedEffect(document, previewPaths) { if (previewPaths.isNotEmpty()) onRequestPreviews(previewPaths) }
    // The diff surface is its toolbar and its patch; Codex prints no note about scrolling axes or
    // text selection above the patch.
    if (workspace && workspaceHeader != null) {
        workspaceHeader {
            Row(verticalAlignment = Alignment.CenterVertically) {
                // Harness retains a separate content-search entry outside the reference capsule.
                HarnessIconButton("搜索差异", { searchOpen = !searchOpen },
                    state = HarnessButtonState(selected = searchOpen), testTag = "git-diff-search-toggle",
                    size = HarnessControlSize.Compact) {
                    HarnessIcon(HarnessIconName.Search, Modifier.size(14.dp), tint = HarnessTokens.Colors.TextMuted)
                }
                Spacer(Modifier.width(8.dp))
                Row(Modifier.height(34.dp).offset(x = (-4).dp, y = 2.dp)
                    .testTag("git-changes-toolbar-capsule")
                    .border(1.dp, HarnessTokens.Colors.BorderSubtle, RoundedCornerShape(17.dp))
                    .padding(horizontal = 2.dp), verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                    GitDiffOptionsMenu(
                        compact = true,
                        reviewOptionsEnabled = reviewOptionsEnabled,
                        wrap = wrap,
                        onWrapChange = onWrapChange,
                        expanded = allExpanded,
                        onToggleExpanded = { expandedHeaders = if (allExpanded) emptySet() else document.files.map { it.header }.toSet() },
                        hideWhitespace = hideWhitespace,
                        onToggleHideWhitespace = onToggleHideWhitespace,
                        loadFullFiles = loadFullFiles,
                        onToggleLoadFullFiles = onToggleLoadFullFiles,
                        richPreview = richPreview,
                        onToggleRichPreview = { richPreview = it },
                        wordDiffs = wordDiffs,
                        onToggleWordDiffs = { wordDiffs = it },
                        hideImports = hideImports,
                        onToggleHideImports = { hideImports = it },
                        onRefresh = onRefresh,
                        refreshDisabled = refreshDisabled,
                        onCopyGitApplyCommand = onCopyGitApplyCommand,
                        copyGitApplyCommandDisabled = copyGitApplyCommandDisabled,
                    )
                    GitChangesFileJumpDropdown(document, onSelectPath, mutedIcon = true, compact = true)
                    HarnessIconButton("刷新", onRefresh, testTag = "git-changes-refresh",
                        state = HarnessButtonState(enabled = !refreshDisabled), size = HarnessControlSize.Compact) {
                        HarnessIcon(HarnessIconName.Refresh, Modifier.size(16.dp), tint = HarnessTokens.Colors.TextMuted)
                    }
                    Spacer(Modifier.width(2.dp))
                    AutoWrapButton(wrap, onWrapChange, mutedIcon = true)
                    Spacer(Modifier.width(2.dp))
                    HarnessIconButton(if (allExpanded) "折叠全部差异" else "展开全部差异",
                        { expandedHeaders = if (allExpanded) emptySet() else document.files.map { it.header }.toSet() },
                        state = HarnessButtonState(), testTag = "git-diff-collapse-all", size = HarnessControlSize.Compact) {
                        HarnessIcon(HarnessIconName.ChevronDown, Modifier.size(14.dp), tint = HarnessTokens.Colors.TextMuted)
                    }
                    Spacer(Modifier.width(2.dp))
                    HarnessIconButton("差异视图", { layout = if (layout == GitDiffLayout.Split) GitDiffLayout.Unified else GitDiffLayout.Split },
                        state = HarnessButtonState(), testTag = "git-diff-layout-toggle", size = HarnessControlSize.Compact) {
                        GitWorkspaceToolbarIcon(GitWorkspaceToolbarGlyph.DiffLayout)
                    }
                }
            }
        }
    } else {
    Row(
        Modifier.fillMaxWidth().testTag("git-diff-toolbar"),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        HarnessText(diffSummary(document), Modifier.testTag("git-diff-summary"), style = MaterialTheme.typography.bodyMedium)
        Row(horizontalArrangement = Arrangement.spacedBy(HarnessTokens.Spacing.One), verticalAlignment = Alignment.CenterVertically) {
            HarnessButton(
                text = "搜索", onClick = { searchOpen = !searchOpen },
                testTag = "git-diff-search-toggle", variant = HarnessButtonVariant.Secondary,
                size = HarnessControlSize.Compact, selected = searchOpen,
            )
            GitDiffLayoutSelector(layout) { layout = it }
            GitDiffRichPreviewToggle(richPreview) { richPreview = it }
            GitDiffOptionsMenu(
                wrap = wrap,
                onWrapChange = onWrapChange,
                expanded = allExpanded,
                onToggleExpanded = { expandedHeaders = if (allExpanded) emptySet() else document.files.map { it.header }.toSet() },
                hideWhitespace = hideWhitespace,
                onToggleHideWhitespace = onToggleHideWhitespace,
                loadFullFiles = loadFullFiles,
                onToggleLoadFullFiles = onToggleLoadFullFiles,
                richPreview = richPreview,
                onToggleRichPreview = { richPreview = it },
                wordDiffs = wordDiffs,
                onToggleWordDiffs = { wordDiffs = it },
                hideImports = hideImports,
                onToggleHideImports = { hideImports = it },
                onRefresh = onRefresh,
                refreshDisabled = refreshDisabled,
                onCopyGitApplyCommand = onCopyGitApplyCommand,
                copyGitApplyCommandDisabled = copyGitApplyCommandDisabled,
            )
        }
    }
    }
    if (searchOpen) {
        GitDiffSearchBar(
            query = searchQuery,
            onQueryChange = { searchQuery = it },
            result = searchResult,
            activeIndex = activeMatchIndex,
            onPrevious = { activeMatchIndex = stepMatch(activeMatchIndex, -1, searchResult.matches.size) },
            onNext = { activeMatchIndex = stepMatch(activeMatchIndex, 1, searchResult.matches.size) },
            onClose = {
                searchOpen = false
                searchQuery = ""
                activeMatchIndex = 0
                reveal = null
            },
        )
    }
    if (largeDiff) {
        HarnessText(GitDiffLargeBannerCopy, Modifier.fillMaxWidth().testTag("git-diff-large-banner")
            .background(HarnessTokens.Colors.SurfaceElevated, RoundedCornerShape(6.dp))
            .padding(horizontal = 10.dp, vertical = 6.dp),
            style = MaterialTheme.typography.bodySmall, color = HarnessTokens.Colors.TextMuted)
    }
    // No viewport-wide SelectionContainer: the unified gutter must stay out of the selectable text.
    // Selectable regions (headers, previews, patch bodies) wrap themselves instead.
    val verticalScroll = rememberScrollState()
    val density = LocalDensity.current
    val revealScope = rememberCoroutineScope()
    var viewportTopInWindow by remember { mutableStateOf(0f) }
    val cardTops = remember(document) { mutableStateMapOf<String, Int>() }
    val headerHeights = remember(document) { mutableStateMapOf<String, Int>() }
    val matchCounts = remember(searchResult) { searchResult.matches.groupingBy { it.fileHeader }.eachCount() }
    Row((if (workspace) Modifier.fillMaxSize() else Modifier.fillMaxWidth().height(288.dp))
        .testTag("git-changes-workspace-layout")) {
    Box(Modifier.weight(1f).fillMaxHeight().testTag("git-changes-diff-lane")) {
    BoxWithConstraints((if (workspace) Modifier.fillMaxSize() else Modifier.fillMaxWidth().height(288.dp))
        .testTag("git-diff-viewport")
        .onGloballyPositioned { viewportTopInWindow = it.positionInWindow().y }
        .then(if (workspace) Modifier else Modifier.border(1.dp, HarnessTokens.Colors.Border, RoundedCornerShape(8.dp)))
        .background(HarnessTokens.Colors.SurfaceElevated)) {
        val narrowPane = maxWidth < 520.dp
        Column(Modifier.fillMaxSize().testTag("git-diff-vertical").verticalScroll(verticalScroll)
            .clipToBounds().padding(if (workspace) 0.dp else 12.dp),
            verticalArrangement = Arrangement.spacedBy(if (workspace) 17.dp else 8.dp)) {
            document.files.forEachIndexed { index, file ->
                key(file.path, file.originalPath, file.status, file.header) {
                    GitDiffFileCard(
                        file = file,
                        workspace = workspace,
                        firstWorkspaceFile = workspace && index == 0,
                        expanded = file.header in expandedHeaders,
                        onExpandedChange = { open -> setExpanded(file.header, open) },
                        layout = effectiveGitDiffLayout(layout, file, narrowPane),
                        preview = gitDiffPreviewKind(file.path, file.status == GitDiffFileStatus.Deleted, richPreview),
                        previewFile = previewFiles[file.path],
                        wrap = wrap,
                        wordDiffs = wordDiffs,
                        hideImports = hideImports,
                        scrollState = verticalScroll,
                        headerTop = cardTops[file.header],
                        nextHeaderTop = document.files.getOrNull(index + 1)?.let { cardTops[it.header] },
                        headerHeight = headerHeights[file.header] ?: 0,
                        onHeaderPositioned = { top -> cardTops[file.header] = top },
                        onHeaderSized = { height -> headerHeights[file.header] = height },
                        searchQuery = if (searchOpen) searchQuery else "",
                        activeSearchLine = activeMatch?.takeIf { it.fileHeader == file.header }?.bodyLineIndex,
                        matchCount = matchCounts[file.header] ?: 0,
                        reveal = reveal?.takeIf { it.fileHeader == file.header },
                        onRevealLine = { lineTopInWindow ->
                            val top = viewportTopInWindow
                            val padding = with(density) { 12.dp.toPx() }
                            val target = (verticalScroll.value + lineTopInWindow - top - padding).toInt()
                            revealScope.launch {
                                verticalScroll.animateScrollTo(target.coerceIn(0, verticalScroll.maxValue))
                            }
                        },
                        contextExpansionAllowed = contextExpansionAllowed,
                        onRequestContextText = { onRequestPreviews(listOf(file.path)) },
                        hunkAction = hunkAction,
                        onHunkAction = onHunkAction,
                    )
                }
            }
        }
    }
    // Rendered last so it is additive: with no feedback the diff emits exactly its original children.
    copyFeedback?.let { feedback ->
        HarnessText(feedback, Modifier.testTag("git-diff-copy-git-apply-feedback"),
            color = if (feedback == "未能生成 git apply 命令") HarnessTokens.Colors.Danger
            else HarnessTokens.Colors.TextMuted, style = MaterialTheme.typography.bodySmall)
    }
    }
    if (workspace) workspaceSidebar?.let { sidebar ->
        Box(Modifier.width(1.dp).fillMaxHeight().background(HarnessTokens.Colors.BorderSubtle))
        sidebar()
    }
    }

}

/** One reveal request: which file and which original body line the viewport should land on. */
internal data class GitDiffReveal(val nonce: Int, val fileHeader: String, val bodyLineIndex: Int)

private fun stepMatch(current: Int, delta: Int, size: Int): Int =
    if (size == 0) 0 else ((current + delta) % size + size) % size

@Composable
private fun GitDiffSearchBar(
    query: String,
    onQueryChange: (String) -> Unit,
    result: GitDiffSearchResult,
    activeIndex: Int,
    onPrevious: () -> Unit,
    onNext: () -> Unit,
    onClose: () -> Unit,
) {
    Row(
        Modifier.fillMaxWidth().testTag("git-diff-search"),
        horizontalArrangement = Arrangement.spacedBy(HarnessTokens.Spacing.One),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        HarnessSearchField(
            value = query, onValueChange = onQueryChange,
            placeholder = "在差异中搜索", accessibilityLabel = "在差异中搜索",
            modifier = Modifier.weight(1f), testTag = "git-diff-search-field",
        )
        val count = when {
            query.isBlank() -> "输入以搜索"
            result.matches.isEmpty() -> "无命中"
            else -> "${activeIndex + 1}/${result.matches.size}" + if (result.truncated) "+" else ""
        }
        HarnessText(count, Modifier.testTag("git-diff-search-count"),
            style = MaterialTheme.typography.bodySmall, color = HarnessTokens.Colors.TextMuted)
        HarnessButton("上一个", onPrevious, testTag = "git-diff-search-prev",
            enabled = result.matches.isNotEmpty(), variant = HarnessButtonVariant.Secondary,
            size = HarnessControlSize.Compact)
        HarnessButton("下一个", onNext, testTag = "git-diff-search-next",
            enabled = result.matches.isNotEmpty(), variant = HarnessButtonVariant.Secondary,
            size = HarnessControlSize.Compact)
        HarnessButton("关闭", onClose, testTag = "git-diff-search-close",
            variant = HarnessButtonVariant.Ghost, size = HarnessControlSize.Compact)
    }
}

/** D01 toolbar control: unified / split / auto. Labels stand in for the original's icon glyphs. */
@Composable
private fun GitDiffLayoutSelector(selected: GitDiffLayout, onSelect: (GitDiffLayout) -> Unit) {
    Row(
        Modifier.testTag("git-diff-layout"),
        horizontalArrangement = Arrangement.spacedBy(HarnessTokens.Spacing.One),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        GitDiffLayoutOption("统一", "git-diff-layout-unified", GitDiffLayout.Unified, selected, onSelect)
        GitDiffLayoutOption("分栏", "git-diff-layout-split", GitDiffLayout.Split, selected, onSelect)
        GitDiffLayoutOption("自动", "git-diff-layout-auto", GitDiffLayout.Auto, selected, onSelect)
    }
}

@Composable
private fun GitDiffLayoutOption(
    text: String,
    tag: String,
    value: GitDiffLayout,
    selected: GitDiffLayout,
    onSelect: (GitDiffLayout) -> Unit,
) {
    HarnessButton(
        text = text, onClick = { onSelect(value) }, selected = selected == value,
        variant = HarnessButtonVariant.Ghost, size = HarnessControlSize.Compact, testTag = tag,
    )
}

/**
 * D01 toolbar control: the original's rich-preview toggle (`codex.diffView.richPreviewToggle`),
 * a pressed icon button. This control and the options-menu item share the page-local state; the
 * label stands in for the icon glyphs.
 */
@Composable
private fun GitDiffRichPreviewToggle(enabled: Boolean, onToggle: (Boolean) -> Unit) {
    HarnessButton(
        text = "富文本预览",
        onClick = { onToggle(!enabled) },
        selected = enabled,
        variant = HarnessButtonVariant.Ghost,
        size = HarnessControlSize.Compact,
        testTag = "git-diff-rich-preview",
    )
}

/**
 * D01 menu: the original keeps word wrap and expand/collapse-all in the “变更”选项 menu
 * (`codex.review.header.moreOptions`), with labels from `codex.review.wrap.label` (自动换行) and
 * `codex.review.expandOrCollapseDiffMenu.*` (展开全部差异 / 折叠全部差异) and, for
 * `codex.review.whitespace.hide` (隐藏空白字符), a third item that re-reads the diff with whitespace
 * ignored, `codex.review.loadFullFiles.enable` (加载完整文件) which re-reads the patch with full file
 * context so a partial diff shows the whole file, `codex.review.wordDiffs.label` (词级差异) toggling
 * the intra-line emphasis, `codex.review.richPreview.label` (渲染预览) toggling rich preview, and
 * `codex.review.imports.hide` (隐藏导入内容) dropping top-level import-only changes. The menu item
 * and toolbar toggle share the same page-local state. This page does not implement the menu item's
 * `leftIcon`, `showRichPreview` gating, image/SVG/PDF previews, or persistence.
 */
@Composable
private fun GitDiffOptionsMenu(
    wrap: Boolean,
    onWrapChange: (Boolean) -> Unit,
    expanded: Boolean,
    onToggleExpanded: () -> Unit,
    hideWhitespace: Boolean,
    onToggleHideWhitespace: (Boolean) -> Unit,
    loadFullFiles: Boolean,
    onToggleLoadFullFiles: (Boolean) -> Unit,
    richPreview: Boolean,
    onToggleRichPreview: (Boolean) -> Unit,
    wordDiffs: Boolean,
    onToggleWordDiffs: (Boolean) -> Unit,
    hideImports: Boolean,
    onToggleHideImports: (Boolean) -> Unit,
    onRefresh: () -> Unit = {},
    refreshDisabled: Boolean = false,
    onCopyGitApplyCommand: () -> Unit = {},
    copyGitApplyCommandDisabled: Boolean = false,
    compact: Boolean = false,
    reviewOptionsEnabled: Boolean = false,
) {
    var open by remember { mutableStateOf(false) }
    val entries = buildList {
        if (!compact) {
            add(HarnessMenuEntry.Item(key = "wrap", text = "自动换行", selected = wrap))
            add(HarnessMenuEntry.Item(key = "expand", text = if (expanded) "折叠全部差异" else "展开全部差异"))
        }
        add(HarnessMenuEntry.Item(key = "load-full-files", text = "加载完整文件", selected = loadFullFiles, enabled = !compact || reviewOptionsEnabled))
        add(HarnessMenuEntry.Item(key = "rich-preview", text = "渲染预览", selected = richPreview))
        add(HarnessMenuEntry.Item(key = "word-diffs", text = "词级差异", selected = wordDiffs))
        add(HarnessMenuEntry.Item(key = "hide-whitespace", text = "隐藏空白字符", selected = hideWhitespace, enabled = !compact || reviewOptionsEnabled))
        add(HarnessMenuEntry.Item(key = "hide-imports", text = "隐藏导入内容", selected = hideImports))
        if (!compact) add(HarnessMenuEntry.Item(key = "refresh", text = "刷新", enabled = !refreshDisabled))
        add(HarnessMenuEntry.Item(key = "copy-git-apply", text = "复制 git apply 命令",
            enabled = !copyGitApplyCommandDisabled))
    }
    HarnessMenu(
        expanded = open,
        entries = entries,
        onExpandedChange = { open = it },
        itemHeight = if (compact) 28.5.dp else HarnessTokens.Control.Row,
        onSelect = { key ->
            when (key) {
                "wrap" -> onWrapChange(!wrap)
                "expand" -> onToggleExpanded()
                "load-full-files" -> onToggleLoadFullFiles(!loadFullFiles)
                "rich-preview" -> onToggleRichPreview(!richPreview)
                "hide-whitespace" -> onToggleHideWhitespace(!hideWhitespace)
                "word-diffs" -> onToggleWordDiffs(!wordDiffs)
                "hide-imports" -> onToggleHideImports(!hideImports)
                "refresh" -> onRefresh()
                "copy-git-apply" -> onCopyGitApplyCommand()
            }
        },
        anchor = { toggle ->
            if (compact) HarnessIconButton("变更选项", toggle, state = HarnessButtonState(), testTag = "git-diff-options", size = HarnessControlSize.Compact) {
                HarnessIcon(HarnessIconName.More, Modifier.size(18.dp).graphicsLayer(scaleX = 1.15f), tint = HarnessTokens.Colors.TextMuted)
            } else HarnessButton(
                text = "变更选项", onClick = toggle, testTag = "git-diff-options",
                variant = HarnessButtonVariant.Secondary, size = HarnessControlSize.Compact,
            )
        },
    )
}

/** D01 header: the file count plus the added/removed line badge. */
internal fun diffSummary(document: GitDiffDocument): String {
    if (document.files.isEmpty()) return "未解析出文件块。"
    val stats = if (document.addedLines > 0 || document.deletedLines > 0) " · +${document.addedLines} −${document.deletedLines}" else ""
    return "${document.files.size} 个文件变更$stats"
}

internal fun diffStatusLabel(status: GitDiffFileStatus): String = when (status) {
    GitDiffFileStatus.Added -> "新增"
    GitDiffFileStatus.Deleted -> "删除"
    GitDiffFileStatus.Renamed -> "重命名"
    GitDiffFileStatus.Copied -> "复制"
    GitDiffFileStatus.Modified -> "修改"
}

@Composable
private fun GitDiffFileCard(
    file: GitDiffFile,
    expanded: Boolean,
    onExpandedChange: (Boolean) -> Unit,
    layout: GitDiffLayout,
    preview: GitDiffPreviewKind = GitDiffPreviewKind.Diff,
    previewFile: GitPreviewFile? = null,
    wrap: Boolean = false,
    wordDiffs: Boolean = false,
    hideImports: Boolean = false,
    scrollState: ScrollState? = null,
    headerTop: Int? = null,
    nextHeaderTop: Int? = null,
    headerHeight: Int = 0,
    onHeaderPositioned: (Int) -> Unit = {},
    onHeaderSized: (Int) -> Unit = {},
    searchQuery: String = "",
    activeSearchLine: Int? = null,
    matchCount: Int = 0,
    reveal: GitDiffReveal? = null,
    onRevealLine: (Float) -> Unit = {},
    contextExpansionAllowed: Boolean = true,
    onRequestContextText: () -> Unit = {},
    hunkAction: GitStageAction? = null,
    onHunkAction: (GitDiffFile, Int, String, GitStageAction) -> Unit = { _, _, _, _ -> },
    workspace: Boolean = false,
    firstWorkspaceFile: Boolean = false,
) {
    // A header stays at the top of the viewport while its own body passes underneath it. The next
    // header pushes it out, which is the same behaviour LazyColumn's stickyHeader gives, without
    // turning a diff whose body must stay one selectable text into lazy items.
    val stickyOffset by remember(headerTop, nextHeaderTop, headerHeight, scrollState) {
        derivedStateOf {
            val top = headerTop
            if (top == null || scrollState == null) 0f
            else {
                val stick = (scrollState.value - top).coerceAtLeast(0)
                val limit = nextHeaderTop?.let { (it - top - headerHeight).coerceAtLeast(0) }
                    ?: Int.MAX_VALUE
                minOf(stick, limit).toFloat()
            }
        }
    }
    // Window position only feeds one-shot reveal scrolling, so it stays out of snapshot state: a
    // state write here would recompose every card on every scroll frame.
    val cardTopInWindow = remember { floatArrayOf(Float.NaN) }
    val clipboardManager = LocalClipboardManager.current
    var fileActionsExpanded by remember(file.path) { mutableStateOf(false) }
    Column(Modifier.fillMaxWidth()
        .onGloballyPositioned {
            onHeaderPositioned(it.positionInParent().y.roundToInt())
            cardTopInWindow[0] = it.positionInWindow().y
        }
        .then(if (workspace) Modifier else Modifier.border(1.dp, HarnessTokens.Colors.Border, RoundedCornerShape(8.dp)))) {
        // The header's zIndex must apply to the card's own child, otherwise the body drawn after it
        // paints over the translated header and sticky text would overlap with body text.
        if (workspace) {
            Row(Modifier.fillMaxWidth().height(38.dp).testTag("git-diff-file")
                .graphicsLayer { translationY = stickyOffset }
                .zIndex(if (stickyOffset > 0f) 1f else 0f)
                .background(HarnessTokens.Colors.SurfaceElevated)
                .onSizeChanged { onHeaderSized(it.height) }
                .clickable(role = Role.Button) { onExpandedChange(!expanded) }
                .padding(horizontal = 19.dp), verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                GitChangeFileGlyph(Modifier.size(14.dp), file.status == GitDiffFileStatus.Added)
                HarnessText(file.path, Modifier.weight(1f).testTag("git-diff-file-title"),
                    style = MaterialTheme.typography.bodyMedium)
                HarnessText("+${file.addedLines}", color = HarnessTokens.Colors.DiffAdded,
                    style = MaterialTheme.typography.bodySmall)
                HarnessText("-${file.deletedLines}", color = HarnessTokens.Colors.DiffRemoved,
                    style = MaterialTheme.typography.bodySmall)
                HarnessMenu(
                    expanded = fileActionsExpanded,
                    entries = listOf(
                        HarnessMenuEntry.Item("copy-path", "复制路径", testTag = "git-diff-file-action-copy-${file.path}"),
                        HarnessMenuEntry.Item("collapse-file", "折叠文件", testTag = "git-diff-file-action-collapse-${file.path}"),
                    ),
                    onExpandedChange = { fileActionsExpanded = it },
                    onSelect = { action ->
                        when (action) {
                            "copy-path" -> clipboardManager.setText(AnnotatedString(file.path))
                            "collapse-file" -> onExpandedChange(false)
                        }
                    },
                    popupModifier = Modifier.testTag("git-diff-file-actions-menu-${file.path}"),
                    anchor = { toggle ->
                        HarnessIconButton("文件操作", toggle, state = HarnessButtonState(),
                            testTag = "git-diff-file-actions-${file.path}", size = HarnessControlSize.Compact) {
                            HarnessIcon(HarnessIconName.More, Modifier.size(14.dp))
                        }
                    },
                    popupWidth = 212.dp,
                    itemHeight = 28.5.dp,
                )
            }
        } else {
        SelectionContainer(Modifier.zIndex(if (stickyOffset > 0f) 1f else 0f)) {
            Column(Modifier.fillMaxWidth().testTag("git-diff-file")
                .graphicsLayer { translationY = stickyOffset }
                .background(HarnessTokens.Colors.SurfaceElevated, RoundedCornerShape(8.dp))
                .onSizeChanged { onHeaderSized(it.height) }
                .clickable(role = Role.Button) { onExpandedChange(!expanded) }
                .padding(horizontal = 10.dp, vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                HarnessText(
                    (if (file.originalPath != null) "${file.originalPath} → ${file.path}" else file.path) + " · " + diffStatusLabel(file.status),
                    Modifier.testTag("git-diff-file-title"), style = MaterialTheme.typography.bodyMedium)
                val detail = buildString {
                    append(if (expanded) "收起" else "展开")
                    append(" · +").append(file.addedLines).append(" −").append(file.deletedLines)
                    if (matchCount > 0) append(" · ").append(matchCount).append(" 处命中")
                    if (file.binary) append(" · 二进制，无文本差异")
                }
                HarnessText(detail, Modifier.testTag("git-diff-file-detail"),
                    style = MaterialTheme.typography.bodySmall, color = HarnessTokens.Colors.TextMuted)
            }
        }
        }
        val hasPreviewKind = preview != GitDiffPreviewKind.Diff
        if (expanded && (file.body.isNotEmpty() || hasPreviewKind)) {
            val markdown = if (preview == GitDiffPreviewKind.Markdown) {
                (previewFile as? GitPreviewFile.Ready)?.text
            } else {
                null
            }
            val binary = if (hasPreviewKind && preview != GitDiffPreviewKind.Markdown) {
                previewFile as? GitPreviewFile.Binary
            } else {
                null
            }
            val hunks = remember(file.body) { parseGitDiffHunks(file.body) }
            if (hunkAction != null && file.status != GitDiffFileStatus.Deleted && hunks.isNotEmpty()) {
                Row(Modifier.fillMaxWidth().testTag("git-diff-hunk-actions-" + file.path),
                    horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    hunks.indices.forEach { index ->
                        val patch = gitHunkPatch(file, index)
                        if (patch != null) HarnessButton(
                            text = (if (hunkAction == GitStageAction.Stage) "暂存" else "取消暂存") + "区块 ${index + 1}",
                            onClick = { onHunkAction(file, index, patch, hunkAction) },
                            testTag = "git-diff-hunk-${hunkAction.name.lowercase()}-${index + 1}-" + file.path,
                            enabled = true,
                            variant = HarnessButtonVariant.Ghost,
                            size = HarnessControlSize.Compact,
                        )
                    }
                }
            }
            // Context comes from the working-tree file. The Index diff's new side lives in the index
            // instead, so the page disables expansion there rather than showing other content.
            val fullText = (previewFile as? GitPreviewFile.Ready)?.text
                ?.takeIf { contextExpansionAllowed && file.status != GitDiffFileStatus.Deleted }
            val gaps = remember(hunks, fullText) {
                if (fullText == null || hunks.isEmpty()) emptyList() else gitDiffContextGaps(hunks, fullText)
            }
            var contextAbove by remember(file.header, fullText) { mutableStateOf(emptyMap<Int, Int>()) }
            var contextBelow by remember(file.header, fullText) { mutableStateOf(emptyMap<Int, Int>()) }
            val expandedBody = remember(file.body, hunks, gaps, contextAbove, contextBelow) {
                if (hunks.isEmpty() || gaps.isEmpty()) file.body
                else gitDiffExpandedBody(hunks, gaps, contextAbove, contextBelow)
            }
            val renderedActiveLine = activeSearchLine?.let {
                gitDiffExpandedLineIndex(it, hunks, gaps, contextAbove, contextBelow)
            }
            val highlight = if (searchQuery.isBlank()) null else GitDiffTextHighlight(
                query = searchQuery,
                activeLine = renderedActiveLine,
                hitBackground = HarnessTokens.Colors.Warning.copy(alpha = HIT_ALPHA),
                activeHitBackground = HarnessTokens.Colors.Warning.copy(alpha = ACTIVE_HIT_ALPHA),
            )
            val bodyFile = if (expandedBody == file.body) file else file.copy(body = expandedBody)
            val lineLevelReveal = layout != GitDiffLayout.Split && !wrap
            LaunchedEffect(reveal?.nonce) {
                if (reveal == null || lineLevelReveal) return@LaunchedEffect
                var frames = 0
                while (cardTopInWindow[0].isNaN() && frames++ < 10) withFrameNanos { }
                withFrameNanos { }
                val top = cardTopInWindow[0]
                if (!top.isNaN()) onRevealLine(top)
            }
            if (workspace && markdown == null && binary == null && layout != GitDiffLayout.Split) {
                if (firstWorkspaceFile) Spacer(Modifier.height(3.dp))
                GitWorkspaceDiffRows(expandedBody, wrap, wordDiffs, hideImports, highlight,
                    renderedActiveLine, reveal?.nonce ?: 0, onRevealLine)
            } else if (markdown != null) {
                SelectionContainer { GitMarkdownPreview(file.path, markdown) }
            } else if (binary != null) {
                GitBinaryPreview(preview, file.path, binary.bytes) {
                    GitDiffFallbackBody(bodyFile, layout, wrap, wordDiffs, hideImports, highlight,
                        renderedActiveLine, reveal?.nonce ?: 0, onRevealLine)
                }
            } else {
                // The original silently falls back to the diff while a preview loads or fails;
                // this page names the reason instead of hiding it.
                val notice = when (previewFile) {
                    null -> if (hasPreviewKind) "尚未读取文件，先显示差异文本。" else null
                    is GitPreviewFile.Loading -> "正在加载预览…"
                    is GitPreviewFile.Unavailable -> previewFile.reason
                    is GitPreviewFile.Ready, is GitPreviewFile.Binary -> null
                }
                if (notice != null) {
                    SelectionContainer {
                        HarnessText(notice, Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                            .testTag("git-diff-rich-preview-notice-${file.path}"),
                            style = MaterialTheme.typography.bodySmall, color = HarnessTokens.Colors.TextMuted)
                    }
                }
                if (contextExpansionAllowed && file.status != GitDiffFileStatus.Deleted && hunks.isNotEmpty()) {
                    GitDiffContextControls(
                        path = file.path,
                        gaps = gaps,
                        above = contextAbove,
                        below = contextBelow,
                        previewFile = previewFile,
                        onRequestText = onRequestContextText,
                        onExpandAbove = { hunk ->
                            val gap = gaps.getOrNull(hunk) ?: return@GitDiffContextControls
                            val used = (contextAbove[hunk] ?: 0) + (contextBelow[hunk] ?: 0)
                            val add = minOf(GitDiffContextChunk, (gap.lines.size - used).coerceAtLeast(0))
                            if (add > 0) contextAbove = contextAbove + (hunk to (contextAbove[hunk] ?: 0) + add)
                        },
                        onExpandBelow = { hunk ->
                            val gap = gaps.getOrNull(hunk + 1) ?: return@GitDiffContextControls
                            val used = (contextAbove[hunk + 1] ?: 0) + (contextBelow[hunk + 1] ?: 0)
                            val add = minOf(GitDiffContextChunk, (gap.lines.size - used).coerceAtLeast(0))
                            if (add > 0) contextBelow = contextBelow + (hunk + 1 to (contextBelow[hunk + 1] ?: 0) + add)
                        },
                    )
                }
                GitDiffFallbackBody(bodyFile, layout, wrap, wordDiffs, hideImports, highlight,
                    renderedActiveLine, reveal?.nonce ?: 0, onRevealLine)
            }
        }
    }
}

/**
 * Per-hunk context expansion. Until the working-tree text is known the only action is to read it;
 * afterwards each hunk gets one action per hidden side, labelled with the exact line count.
 */
@Composable
private fun GitDiffContextControls(
    path: String,
    gaps: List<GitDiffContextGap>,
    above: Map<Int, Int>,
    below: Map<Int, Int>,
    previewFile: GitPreviewFile?,
    onRequestText: () -> Unit,
    onExpandAbove: (Int) -> Unit,
    onExpandBelow: (Int) -> Unit,
) {
    if (gaps.isEmpty()) {
        when (previewFile) {
            is GitPreviewFile.Loading -> HarnessText("正在读取完整文件…",
                Modifier.testTag("git-diff-context-loading-$path"),
                style = MaterialTheme.typography.bodySmall, color = HarnessTokens.Colors.TextMuted)
            is GitPreviewFile.Unavailable -> HarnessText(previewFile.reason,
                Modifier.testTag("git-diff-context-unavailable-$path"),
                style = MaterialTheme.typography.bodySmall, color = HarnessTokens.Colors.TextMuted)
            else -> HarnessButton(
                text = "展开上下文", onClick = onRequestText, testTag = "git-diff-context-load-$path",
                variant = HarnessButtonVariant.Ghost, size = HarnessControlSize.Compact,
            )
        }
        return
    }
    val hunkCount = (gaps.size - 1).coerceAtLeast(0)
    val actions = buildList {
        for (hunk in 0 until hunkCount) {
            val aboveGap = gaps[hunk]
            val aboveUsed = (above[hunk] ?: 0) + (below[hunk] ?: 0)
            val aboveRemaining = (aboveGap.lines.size - aboveUsed).coerceAtLeast(0)
            if (aboveRemaining > 0) add(Triple(hunk, true, minOf(GitDiffContextChunk, aboveRemaining)))
            val belowGap = gaps[hunk + 1]
            val belowUsed = (above[hunk + 1] ?: 0) + (below[hunk + 1] ?: 0)
            val belowRemaining = (belowGap.lines.size - belowUsed).coerceAtLeast(0)
            if (belowRemaining > 0) add(Triple(hunk, false, minOf(GitDiffContextChunk, belowRemaining)))
        }
    }
    if (actions.isEmpty()) return
    Column(Modifier.fillMaxWidth().testTag("git-diff-context-$path")
        .padding(horizontal = 10.dp, vertical = 4.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        actions.forEach { (hunk, isAbove, count) ->
            HarnessButton(
                text = "展开第 ${hunk + 1} 处${if (isAbove) "上方" else "下方"} $count 行",
                onClick = { if (isAbove) onExpandAbove(hunk) else onExpandBelow(hunk) },
                testTag = "git-diff-context-${if (isAbove) "above" else "below"}-$hunk-$path",
                variant = HarnessButtonVariant.Ghost, size = HarnessControlSize.Compact,
            )
        }
    }
}

/** Search text carried into one body: the query, the current hit line and its resolved palette. */
internal data class GitDiffTextHighlight(
    val query: String,
    val activeLine: Int?,
    val hitBackground: Color,
    val activeHitBackground: Color,
)

/** The diff body a rich preview falls back to when it cannot be decoded. */
@Composable
private fun GitDiffFallbackBody(
    file: GitDiffFile,
    layout: GitDiffLayout,
    wrap: Boolean,
    wordDiffs: Boolean,
    hideImports: Boolean,
    highlight: GitDiffTextHighlight? = null,
    revealLine: Int? = null,
    revealNonce: Int = 0,
    onRevealLine: (Float) -> Unit = {},
) {
    if (file.body.isEmpty()) return
    if (layout == GitDiffLayout.Split) {
        GitDiffSplitView(file, wordDiffs, hideImports)
    } else {
        GitUnifiedDiff(file.body, wrap, wordDiffs, hideImports, highlight, revealLine, revealNonce, onRevealLine)
    }
}

/**
 * Image, SVG and PDF previews read from the working tree. Decoding happens once per byte array; a
 * format the platform cannot decode keeps the diff text instead of drawing an empty frame.
 */
@Composable
private fun GitBinaryPreview(
    kind: GitDiffPreviewKind,
    path: String,
    bytes: ByteArray,
    fallback: @Composable () -> Unit,
) {
    val density = LocalDensity.current
    val bitmap = remember(kind, bytes) {
        when (kind) {
            GitDiffPreviewKind.Image -> decodeGitRasterPreview(bytes)
            GitDiffPreviewKind.Pdf -> renderGitPdfPreview(bytes)
            else -> null
        }
    }
    val painter = remember(kind, bytes, density) {
        if (kind == GitDiffPreviewKind.Svg) decodeGitSvgPreview(bytes, density) else null
    }
    val previewModifier = Modifier.fillMaxWidth().heightIn(max = 520.dp).padding(10.dp)
        .testTag("git-diff-rich-preview-${kind.name.lowercase()}")
    when {
        bitmap != null -> Image(
            bitmap = bitmap,
            contentDescription = path,
            modifier = previewModifier,
            contentScale = ContentScale.Fit,
        )
        painter != null -> Image(
            painter = painter,
            contentDescription = path,
            modifier = previewModifier,
            contentScale = ContentScale.Fit,
        )
        else -> {
            HarnessText(
                "无法解码该文件的预览，先显示差异文本。",
                Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                    .testTag("git-diff-rich-preview-notice-$path"),
                style = MaterialTheme.typography.bodySmall,
                color = HarnessTokens.Colors.TextMuted,
            )
            fallback()
        }
    }
}

/**
 * Unified diff body. The default scroll variant keeps the original's single horizontally scrollable
 * body; the word-wrap variant lays the same lines out one row per line so the gutter keeps its number
 * on the line it belongs to while the text wraps instead of scrolling.
 */
@Composable
private fun GitUnifiedDiff(
    body: String,
    wrap: Boolean,
    wordDiffs: Boolean,
    hideImports: Boolean,
    highlight: GitDiffTextHighlight? = null,
    revealLine: Int? = null,
    revealNonce: Int = 0,
    onRevealLine: (Float) -> Unit = {},
) {
    if (wrap) GitWrappedUnifiedDiff(body, wordDiffs, hideImports, highlight)
    else GitUnifiedDiffScroll(body, wordDiffs, hideImports, highlight, revealLine, revealNonce, onRevealLine)
}

/**
 * Unified diff body. Added/removed lines carry a tinted background and `@@` headers act as
 * `line-info` separators, matching the observed renderer's `[data-line-type='change-…']` and
 * `[data-separator='line-info']` rules. The original keeps a separate, unselectable line-number
 * gutter (`[data-column-number]` / `[data-gutter-buffer]`); the gutter text is drawn beside the body
 * and stays outside the SelectionContainer, so copying a range never picks up the numbers while the
 * patch text keeps every `+`/`-`/space marker.
 */
@Composable
private fun GitUnifiedDiffScroll(
    body: String,
    wordDiffs: Boolean,
    hideImports: Boolean,
    highlight: GitDiffTextHighlight? = null,
    revealLine: Int? = null,
    revealNonce: Int = 0,
    onRevealLine: (Float) -> Unit = {},
) {
    val added = HarnessTokens.Colors.DiffAddedBackground
    val removed = HarnessTokens.Colors.DiffRemovedBackground
    val separator = HarnessTokens.Colors.BorderSubtle
    val muted = HarnessTokens.Colors.TextMuted
    val wordAdded = HarnessTokens.Colors.DiffAdded.copy(alpha = WORD_DIFF_EMPHASIS_ALPHA)
    val wordRemoved = HarnessTokens.Colors.DiffRemoved.copy(alpha = WORD_DIFF_EMPHASIS_ALPHA)
    val allLines = remember(body) { parseGitDiffLines(body) }
    val lines = remember(allLines, hideImports) {
        if (hideImports) gitDiffHiddenImportLines(allLines) else allLines
    }
    val wordSpans = remember(lines, wordDiffs) { if (wordDiffs) gitUnifiedWordDiff(lines) else emptyMap() }
    val annotated = remember(body, added, removed, separator, muted, wordSpans, wordAdded, wordRemoved,
        hideImports, highlight) {
        gitUnifiedDiffAnnotatedString(body, added, removed, separator, muted, wordSpans, wordAdded, wordRemoved,
            hideImports, highlight)
    }
    val gutter = remember(lines, added, removed, separator) {
        gitDiffGutterAnnotatedString(lines, added, removed, separator)
    }
    val bodyStyle = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace)
    var textLayout by remember { mutableStateOf<TextLayoutResult?>(null) }
    var textTopInWindow by remember { mutableStateOf<Float?>(null) }
    LaunchedEffect(revealNonce, revealLine) {
        val line = revealLine ?: return@LaunchedEffect
        // The matched file may have just been expanded; wait (bounded) for its Text to be laid out.
        var frames = 0
        while ((textLayout == null || textTopInWindow == null) && frames++ < 10) withFrameNanos { }
        val layout = textLayout ?: return@LaunchedEffect
        val top = textTopInWindow ?: return@LaunchedEffect
        // Hiding imports removes rows before the hit, so the layout line is the count of visible
        // lines before it rather than its index in the expanded body.
        val rendered = if (hideImports) gitDiffHiddenImportLines(allLines.take(line)).size
        else line
        if (rendered !in 0 until layout.lineCount) return@LaunchedEffect
        withFrameNanos { }
        onRevealLine(top + layout.getLineTop(rendered))
    }
    Row(Modifier.fillMaxWidth().padding(vertical = 8.dp)) {
        // Non-selectable gutter: rendered outside the SelectionContainer so it is never copied. Its
        // per-line background tints added/removed cells and `@@` separators like the body, and the
        // trailing gap of spaces keeps the two bands adjacent without a layout seam.
        Text(
            gutter,
            Modifier.testTag("git-diff-gutter").padding(start = 10.dp),
            style = bodyStyle,
            color = muted,
        )
        SelectionContainer(Modifier.weight(1f)) {
            Text(
                annotated,
                Modifier.fillMaxWidth().testTag("git-diff-file-patch").horizontalScroll(rememberScrollState())
                    .onGloballyPositioned { textTopInWindow = it.positionInWindow().y }
                    .padding(end = 10.dp),
                style = bodyStyle,
                color = HarnessTokens.Colors.Text,
                onTextLayout = { textLayout = it },
            )
        }
    }
}

/**
 * Word-wrap variant of the unified body. The original's `[data-unified]` grid keeps one gutter cell
 * per line, so a wrapped line stays beside its own number; one wrapping text block cannot reproduce
 * that, so this variant renders a row per line exactly like [GitDiffSplitView]. The number cell sits
 * outside each line's [SelectionContainer], so copying the body still never picks up the numbers, and
 * the line text keeps every `+`/`-`/space marker and its per-line tint.
 */
@Composable
private fun GitWrappedUnifiedDiff(
    body: String,
    wordDiffs: Boolean,
    hideImports: Boolean,
    highlight: GitDiffTextHighlight? = null,
) {
    val added = HarnessTokens.Colors.DiffAddedBackground
    val removed = HarnessTokens.Colors.DiffRemovedBackground
    val separator = HarnessTokens.Colors.BorderSubtle
    val muted = HarnessTokens.Colors.TextMuted
    val wordAdded = HarnessTokens.Colors.DiffAdded.copy(alpha = WORD_DIFF_EMPHASIS_ALPHA)
    val wordRemoved = HarnessTokens.Colors.DiffRemoved.copy(alpha = WORD_DIFF_EMPHASIS_ALPHA)
    val lines = remember(body, hideImports) {
        parseGitDiffLines(body).let { if (hideImports) gitDiffHiddenImportLines(it) else it }
    }
    val width = remember(lines) { gitDiffGutterWidth(lines) }
    val wordSpans = remember(lines, wordDiffs) { if (wordDiffs) gitUnifiedWordDiff(lines) else emptyMap() }
    val bodyStyle = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace)
    Column(Modifier.fillMaxWidth().testTag("git-diff-wrap").padding(vertical = 8.dp)) {
        lines.forEachIndexed { index, line ->
            Row(Modifier.fillMaxWidth()) {
                Text(
                    gitDiffGutterLineAnnotatedString(line, width, added, removed, separator),
                    Modifier.testTag("git-diff-gutter").padding(start = 10.dp),
                    style = bodyStyle,
                    color = muted,
                )
                SelectionContainer(Modifier.weight(1f)) {
                    Text(
                        gitDiffUnifiedLineAnnotatedString(line, added, removed, separator, muted,
                            wordSpans[index], wordAdded, wordRemoved)
                            .withGitDiffSearchHighlight(highlight, index),
                        Modifier.testTag("git-diff-file-patch-line").padding(end = 10.dp),
                        style = bodyStyle,
                        color = HarnessTokens.Colors.Text,
                    )
                }
            }
        }
    }
}

/**
 * Paints each body line. Kept apart from the composable so the mapping is testable without Compose.
 * Every character of the input body appears exactly once, in order, including the `+`/`-`/space
 * markers, so the selectable text is unchanged from the raw patch.
 */
internal fun gitUnifiedDiffAnnotatedString(
    body: String,
    addedBackground: androidx.compose.ui.graphics.Color,
    removedBackground: androidx.compose.ui.graphics.Color,
    separatorBackground: androidx.compose.ui.graphics.Color,
    muted: androidx.compose.ui.graphics.Color,
    wordDiffs: Map<Int, GitWordDiff> = emptyMap(),
    wordAddedBackground: Color = Color.Unspecified,
    wordRemovedBackground: Color = Color.Unspecified,
    hideImports: Boolean = false,
    highlight: GitDiffTextHighlight? = null,
): AnnotatedString = buildAnnotatedString {
    val lines = parseGitDiffLines(body).let { if (hideImports) gitDiffHiddenImportLines(it) else it }
    lines.forEachIndexed { index, line ->
        if (index > 0) append('\n')
        val lineStart = length
        val span = gitDiffLineSpan(line, addedBackground, removedBackground, separatorBackground, muted)
        val wordBackground = if (line.kind == GitDiffLineKind.Removed) wordRemovedBackground else wordAddedBackground
        appendWordDiffLine(line, span, wordDiffs[index], wordBackground)
        val lineEnd = length
        if (highlight != null && highlight.query.isNotBlank()) {
            if (highlight.activeLine == index) {
                addStyle(SpanStyle(background = highlight.activeHitBackground), lineStart, lineEnd)
            }
            val raw = gitDiffLineText(line)
            var from = 0
            while (true) {
                val hit = raw.indexOf(highlight.query, from, ignoreCase = true)
                if (hit < 0) break
                addStyle(SpanStyle(background = highlight.hitBackground),
                    lineStart + hit, lineStart + hit + highlight.query.length)
                from = hit + highlight.query.length.coerceAtLeast(1)
            }
        }
    }
}

private const val HIT_ALPHA = 0.28f
private const val ACTIVE_HIT_ALPHA = 0.48f

/** Applies the search tint to one already-built wrapped line. */
private fun AnnotatedString.withGitDiffSearchHighlight(
    highlight: GitDiffTextHighlight?,
    lineIndex: Int,
): AnnotatedString {
    if (highlight == null || highlight.query.isBlank()) return this
    val active = highlight.activeLine == lineIndex
    if (!active && !text.contains(highlight.query, ignoreCase = true)) return this
    val builder = AnnotatedString.Builder(this)
    if (active) builder.addStyle(SpanStyle(background = highlight.activeHitBackground), 0, text.length)
    var from = 0
    while (true) {
        val hit = text.indexOf(highlight.query, from, ignoreCase = true)
        if (hit < 0) break
        builder.addStyle(SpanStyle(background = highlight.hitBackground), hit, hit + highlight.query.length)
        from = hit + highlight.query.length.coerceAtLeast(1)
    }
    return builder.toAnnotatedString()
}

/** One body line's full patch text, marker included, so the selectable body keeps every character. */
internal fun gitDiffLineText(line: GitDiffLine): String = when (line.kind) {
    GitDiffLineKind.Added -> "+" + line.text
    GitDiffLineKind.Removed -> "-" + line.text
    GitDiffLineKind.Context -> " " + line.text
    GitDiffLineKind.HunkHeader, GitDiffLineKind.NoNewline, GitDiffLineKind.Meta -> line.text
}

/** The leading marker one body line prints; `@@`/`\`/meta lines carry none. */
private fun gitDiffLineMarker(line: GitDiffLine): String = when (line.kind) {
    GitDiffLineKind.Added -> "+"
    GitDiffLineKind.Removed -> "-"
    GitDiffLineKind.Context -> " "
    GitDiffLineKind.HunkHeader, GitDiffLineKind.NoNewline, GitDiffLineKind.Meta -> ""
}

/**
 * Appends one body line: its marker, then its text with the changed words emphasised. Every character
 * appears exactly once and in order, so the selectable text is unchanged from the raw patch; the
 * optional [wordBackground] only adds a stronger tint over the ranges the word diff marked.
 */
private fun AnnotatedString.Builder.appendWordDiffLine(
    line: GitDiffLine,
    span: SpanStyle?,
    wordDiff: GitWordDiff?,
    wordBackground: Color,
) {
    val spans = when (line.kind) {
        GitDiffLineKind.Removed -> wordDiff?.removed
        GitDiffLineKind.Added -> wordDiff?.added
        else -> null
    }
    val content: AnnotatedString.Builder.() -> Unit = {
        append(gitDiffLineMarker(line))
        appendWordSpans(line.text, spans, wordBackground)
    }
    if (span == null) content() else withStyle(span) { content() }
}

/** The tint/colour one body line carries; context lines stay unstyled. */
private fun gitDiffLineSpan(
    line: GitDiffLine,
    addedBackground: Color,
    removedBackground: Color,
    separatorBackground: Color,
    muted: Color,
): SpanStyle? = when (line.kind) {
    GitDiffLineKind.Added -> SpanStyle(background = addedBackground)
    GitDiffLineKind.Removed -> SpanStyle(background = removedBackground)
    GitDiffLineKind.HunkHeader -> SpanStyle(background = separatorBackground, color = muted)
    GitDiffLineKind.NoNewline, GitDiffLineKind.Meta -> SpanStyle(color = muted)
    GitDiffLineKind.Context -> null
}

/**
 * One painted body line, for a body rendered line-by-line (the word-wrap variant). Same text and span
 * as the matching line inside [gitUnifiedDiffAnnotatedString], so the two renderings cannot drift.
 */
internal fun gitDiffUnifiedLineAnnotatedString(
    line: GitDiffLine,
    addedBackground: Color,
    removedBackground: Color,
    separatorBackground: Color,
    muted: Color,
    wordDiff: GitWordDiff? = null,
    wordAddedBackground: Color = Color.Unspecified,
    wordRemovedBackground: Color = Color.Unspecified,
): AnnotatedString = buildAnnotatedString {
    val span = gitDiffLineSpan(line, addedBackground, removedBackground, separatorBackground, muted)
    val wordBackground = if (line.kind == GitDiffLineKind.Removed) wordRemovedBackground else wordAddedBackground
    appendWordDiffLine(line, span, wordDiff, wordBackground)
}

/** The subset renderer behind the rich-preview toggle; see [parseMarkdownBlocks]. */
@Composable
private fun GitMarkdownPreview(path: String, text: String) {
    val blocks = remember(text) { parseMarkdownBlocks(text) }
    val accent = HarnessTokens.Colors.Accent
    Column(
        Modifier.fillMaxWidth().testTag("git-diff-rich-preview-$path").padding(horizontal = 10.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(HarnessTokens.Spacing.One),
    ) {
        if (blocks.isEmpty()) {
            HarnessText("文件没有可预览的文本。", Modifier.testTag("git-diff-rich-preview-empty-$path"),
                style = MaterialTheme.typography.bodySmall, color = HarnessTokens.Colors.TextMuted)
        }
        blocks.forEach { block ->
            when (block) {
                is GitMarkdownBlock.Heading -> MarkdownInline(
                    block.text, accent,
                    Modifier.testTag("git-diff-rich-preview-heading-$path"),
                    style = when (block.level) {
                        1 -> MaterialTheme.typography.headlineSmall
                        2 -> MaterialTheme.typography.titleLarge
                        3 -> MaterialTheme.typography.titleMedium
                        else -> MaterialTheme.typography.titleSmall
                    },
                )
                is GitMarkdownBlock.Paragraph -> MarkdownInline(block.text, accent, Modifier, MaterialTheme.typography.bodyMedium)
                is GitMarkdownBlock.Quote -> Row(Modifier.fillMaxWidth()) {
                    Box(Modifier.width(2.dp).height(IntrinsicSize.Max).background(HarnessTokens.Colors.BorderSubtle))
                    MarkdownInline(block.text, accent, Modifier.padding(start = 8.dp), MaterialTheme.typography.bodyMedium,
                        HarnessTokens.Colors.TextMuted)
                }
                is GitMarkdownBlock.Bullet -> MarkdownInline("• ${block.text}", accent, Modifier.padding(start = (block.depth * 12).dp),
                    MaterialTheme.typography.bodyMedium)
                is GitMarkdownBlock.Ordered -> MarkdownInline("${block.number}. ${block.text}", accent,
                    Modifier.padding(start = (block.depth * 12).dp), MaterialTheme.typography.bodyMedium)
                is GitMarkdownBlock.Code -> HarnessText(
                    block.text.ifEmpty { " " },
                    Modifier.fillMaxWidth().testTag("git-diff-rich-preview-code-$path")
                        .background(HarnessTokens.Colors.CodeBackground, RoundedCornerShape(6.dp))
                        .horizontalScroll(rememberScrollState()).padding(8.dp),
                    style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                )
                GitMarkdownBlock.Rule -> Box(Modifier.fillMaxWidth().height(1.dp).background(HarnessTokens.Colors.BorderSubtle))
            }
        }
    }
}

@Composable
private fun MarkdownInline(
    text: String,
    linkColor: androidx.compose.ui.graphics.Color,
    modifier: Modifier = Modifier,
    style: androidx.compose.ui.text.TextStyle = LocalTextStyle.current,
    color: androidx.compose.ui.graphics.Color = HarnessTokens.Colors.Text,
) {
    val rendered = remember(text, linkColor, color) { markdownAnnotatedString(text, linkColor) }
    Text(rendered, modifier, color = color, style = style)
}

/** Inline runs keep every character: an unmatched marker stays literal text. */
internal fun markdownAnnotatedString(text: String, linkColor: androidx.compose.ui.graphics.Color): AnnotatedString =
    buildAnnotatedString {
        parseMarkdownInline(text).forEach { token ->
            val span = when (token.style) {
                GitMarkdownInline.Bold -> SpanStyle(fontWeight = FontWeight.SemiBold)
                GitMarkdownInline.Italic -> SpanStyle(fontStyle = FontStyle.Italic)
                GitMarkdownInline.Code -> SpanStyle(fontFamily = FontFamily.Monospace)
                GitMarkdownInline.Link -> SpanStyle(color = linkColor, textDecoration = TextDecoration.Underline)
                GitMarkdownInline.Plain -> null
            }
            if (span == null) append(token.text) else withStyle(span) { append(token.text) }
        }
    }

/**
 * Split layout: one aligned row per change, old side on the left and new side on the right. Each pane
 * is preceded by its own line-number gutter (`[data-gutter]`); the gutters render outside the
 * SelectionContainer so copying a pane never picks up the numbers, and a wrapped line keeps its
 * number on the row it belongs to because the gutter and content share the row.
 */
@Composable
private fun GitDiffSplitView(file: GitDiffFile, wordDiffs: Boolean, hideImports: Boolean) {
    val hunks = remember(file.body, hideImports) {
        splitDiffBody(file.body).let { if (hideImports) gitDiffHiddenImportHunks(it) else it }
    }
    val added = HarnessTokens.Colors.DiffAddedBackground
    val removed = HarnessTokens.Colors.DiffRemovedBackground
    val wordAdded = HarnessTokens.Colors.DiffAdded.copy(alpha = WORD_DIFF_EMPHASIS_ALPHA)
    val wordRemoved = HarnessTokens.Colors.DiffRemoved.copy(alpha = WORD_DIFF_EMPHASIS_ALPHA)
    val gutterWidth = remember(hunks) { gitDiffSplitGutterWidth(hunks.flatMap { it.rows }) }
    val wordSpans = remember(hunks, wordDiffs) { hunks.map { if (wordDiffs) gitSplitWordDiff(it.rows) else emptyMap() } }
    val rowStyle = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace)
    Column(
        Modifier.fillMaxWidth().testTag("git-diff-split").padding(horizontal = 10.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        hunks.forEachIndexed { hunkIndex, hunk ->
            SelectionContainer {
                HarnessText(hunk.header, Modifier.testTag("git-diff-split-hunk"),
                    style = rowStyle, color = HarnessTokens.Colors.TextMuted)
            }
            hunk.rows.forEachIndexed { rowIndex, row ->
                val diff = wordSpans[hunkIndex][rowIndex]
                Row(Modifier.fillMaxWidth().testTag("git-diff-split-row")) {
                    GitDiffSplitGutter(row, gutterWidth, left = true, added, removed, rowStyle,
                        Modifier.testTag("git-diff-split-left-number"))
                    SelectionContainer(Modifier.weight(1f)) {
                        Text(
                            gitDiffSplitPaneText(row, left = true, addedBackground = added, removedBackground = removed,
                                wordDiff = diff, wordAddedBackground = wordAdded, wordRemovedBackground = wordRemoved),
                            Modifier.testTag("git-diff-split-left"),
                            style = rowStyle,
                            color = HarnessTokens.Colors.Text,
                        )
                    }
                    GitDiffSplitGutter(row, gutterWidth, left = false, added, removed, rowStyle,
                        Modifier.testTag("git-diff-split-right-number"))
                    SelectionContainer(Modifier.weight(1f)) {
                        Text(
                            gitDiffSplitPaneText(row, left = false, addedBackground = added, removedBackground = removed,
                                wordDiff = diff, wordAddedBackground = wordAdded, wordRemovedBackground = wordRemoved),
                            Modifier.testTag("git-diff-split-right"),
                            style = rowStyle,
                            color = HarnessTokens.Colors.Text,
                        )
                    }
                }
            }
        }
    }
}

/**
 * One split-pane gutter cell: the unselectable line number, tinted on the changed side of the row
 * like the pane body. Drawn outside the [SelectionContainer] so a copied pane never includes it.
 */
@Composable
private fun GitDiffSplitGutter(
    row: GitDiffSplitRow,
    width: Int,
    left: Boolean,
    addedBackground: Color,
    removedBackground: Color,
    style: TextStyle,
    modifier: Modifier,
) {
    Text(
        gitDiffSplitGutterAnnotatedString(row, width, left, addedBackground, removedBackground),
        modifier,
        style = style,
        color = HarnessTokens.Colors.TextMuted,
    )
}

/** Continuous review lane: hunk metadata is not a visible file row. */
@Composable
private fun GitWorkspaceDiffRows(
    body: String,
    wrap: Boolean,
    wordDiffs: Boolean,
    hideImports: Boolean,
    highlight: GitDiffTextHighlight?,
    revealLine: Int?,
    revealNonce: Int,
    onRevealLine: (Float) -> Unit,
) {
    val lines = remember(body, hideImports) {
        parseGitDiffLines(body).let { if (hideImports) gitDiffHiddenImportLines(it) else it }
    }
    val wordSpans = remember(lines, wordDiffs) { if (wordDiffs) gitUnifiedWordDiff(lines) else emptyMap() }
    val positions = remember(body) { mutableStateMapOf<Int, Float>() }
    LaunchedEffect(revealNonce, revealLine) {
        val line = revealLine ?: return@LaunchedEffect
        var frames = 0
        while (positions[line] == null && frames++ < 10) withFrameNanos { }
        positions[line]?.let(onRevealLine)
    }
    val style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace,
        fontSize = androidx.compose.ui.unit.TextUnit(12f, androidx.compose.ui.unit.TextUnitType.Sp),
        lineHeight = androidx.compose.ui.unit.TextUnit(22f, androidx.compose.ui.unit.TextUnitType.Sp))
    Box(Modifier.fillMaxWidth().then(if (wrap) Modifier.testTag("git-diff-wrap") else Modifier)) {
    Column(Modifier.fillMaxWidth().then(if (wrap) Modifier else Modifier.testTag("git-diff-file-patch"))) {
        lines.forEachIndexed { index, line ->
            if (line.kind == GitDiffLineKind.HunkHeader || line.kind == GitDiffLineKind.Meta) return@forEachIndexed
            val added = line.kind == GitDiffLineKind.Added
            val removed = line.kind == GitDiffLineKind.Removed
            val bodyBackground = when {
                added -> Color(0xFFE7F4E7)
                removed -> HarnessTokens.Colors.DiffRemovedBackground
                else -> HarnessTokens.Colors.SurfaceElevated
            }
            val rowBackground = if (added) Color(0xFFEDF7ED) else bodyBackground
            Row(Modifier.fillMaxWidth().heightIn(min = 22.dp).background(rowBackground)
                .drawBehind {
                    if (added) drawRect(bodyBackground, Offset(52.55.dp.toPx(), 0f),
                        Size(size.width - 52.55.dp.toPx(), size.height))
                }
                .onGloballyPositioned { positions[index] = it.positionInWindow().y },
                verticalAlignment = Alignment.Top) {
                Box(Modifier.width(4.dp).height(22.dp).background(when {
                    added -> HarnessTokens.Colors.DiffAdded
                    removed -> HarnessTokens.Colors.DiffRemoved
                    else -> Color.Transparent
                }))
                HarnessText(gitDiffGutterNumber(line)?.toString().orEmpty(),
                    Modifier.width(48.55.dp).padding(start = 19.dp).graphicsLayer { translationY = 3.dp.toPx() }
                        .testTag("git-diff-gutter"),
                    color = if (added) HarnessTokens.Colors.DiffAdded else HarnessTokens.Colors.TextMuted,
                    style = style)
                SelectionContainer(Modifier.weight(1f).background(bodyBackground)) {
                    val marked = gitDiffUnifiedLineAnnotatedString(line, bodyBackground, bodyBackground, bodyBackground,
                        HarnessTokens.Colors.TextMuted, wordSpans[index],
                        HarnessTokens.Colors.DiffAdded.copy(alpha = WORD_DIFF_EMPHASIS_ALPHA),
                        HarnessTokens.Colors.DiffRemoved.copy(alpha = WORD_DIFF_EMPHASIS_ALPHA))
                    val text = marked.subSequence(gitDiffLineMarker(line).length, marked.length)
                        .withGitDiffSearchHighlight(highlight, index)
                    Text(text, Modifier.fillMaxWidth().padding(start = 7.dp)
                        .graphicsLayer { translationY = 3.dp.toPx() }
                        .then(if (wrap) Modifier else Modifier.horizontalScroll(rememberScrollState())),
                        style = style, color = HarnessTokens.Colors.Text)
                }
            }
        }
    }
}
}
