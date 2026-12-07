package im.hikaru.harness.client.page

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.ripple
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.error
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.semantics.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupPositionProvider
import androidx.compose.ui.window.PopupProperties
import im.hikaru.harness.client.connection.SessionId
import im.hikaru.harness.client.connection.SessionSummary
import im.hikaru.harness.client.projects.*
import im.hikaru.harness.ui.foundation.*
import kotlinx.coroutines.launch
import kotlin.time.Clock
import kotlin.uuid.ExperimentalUuidApi
import kotlin.uuid.Uuid

private enum class LocalProjectsSort {
    UpdatedDescending,
    UpdatedAscending,
    NameAscending,
    NameDescending,
}

public fun LocalProjectFailure.message(): String = when (this) {
    is LocalProjectFailure.Unavailable -> message
    is LocalProjectFailure.Error -> message
    is LocalProjectFailure.AccessDenied -> message
    is LocalProjectFailure.UnsupportedVersion -> "项目文件版本 $version 暂不支持。"
    is LocalProjectFailure.Conflict -> message
    is LocalProjectFailure.Rejected -> message
    LocalProjectFailure.StaleBinding -> "项目绑定已变化，请重新选择当前 Host 的项目。"
}

/** Compare the observed state's binding before the caller's asynchronous bind effect runs. */
public fun localProjectsForBinding(state: LocalProjectsState, currentBinding: LocalProjectBinding?): LocalProjectsState =
    if (currentBinding != null && state.binding?.sameOwner(currentBinding) == true) state
    else LocalProjectsState(binding = currentBinding)

internal fun folderDisplayName(path: String): String =
    path.trimEnd('/', '\\').substringAfterLast('/').substringAfterLast('\\').ifEmpty { path }

internal fun formatProjectUpdatedAt(updatedAtEpochMillis: Long, nowEpochMillis: Long): String {
    if (updatedAtEpochMillis <= 0L) return "—"
    val deltaSeconds = ((nowEpochMillis - updatedAtEpochMillis).coerceAtLeast(0L)) / 1000L
    return when {
        deltaSeconds < 60L -> "刚刚"
        deltaSeconds < 3600L -> "${deltaSeconds / 60L} 分钟前"
        deltaSeconds < 86_400L -> "${deltaSeconds / 3600L} 小时前"
        deltaSeconds < 2_592_000L -> "${deltaSeconds / 86_400L} 天前"
        deltaSeconds < 31_536_000L -> "${deltaSeconds / 2_592_000L} 个月前"
        else -> "${deltaSeconds / 31_536_000L} 年前"
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
public fun LocalProjectsPage(
    state: LocalProjectsState,
    query: String,
    onQueryChange: (String) -> Unit,
    onCreate: () -> Unit,
    onRefresh: () -> Unit,
    onOpen: (LocalProjectId) -> Unit,
    liveSessions: List<SessionSummary> = emptyList(),
    onStart: ((LocalProjectId) -> Unit)? = null,
    onOpenSession: ((SessionSummary) -> Unit)? = null,
    onBindDirectory: ((LocalProject) -> Unit)? = null,
    onEdit: ((LocalProject) -> Unit)? = onBindDirectory,
    onTogglePin: ((LocalProject) -> Unit)? = null,
    onRemove: ((LocalProject) -> Unit)? = null,
    onArchiveChats: ((List<SessionId>) -> Unit)? = null,
    nowEpochMillis: Long = Clock.System.now().toEpochMilliseconds(),
) {
    val capturedBinding = state.binding
    val latestState by rememberUpdatedState(state)
    val latestCreate by rememberUpdatedState(onCreate)
    val latestEdit by rememberUpdatedState(onEdit)
    val latestStart by rememberUpdatedState(onStart)
    val latestOpenSession by rememberUpdatedState(onOpenSession)
    val latestTogglePin by rememberUpdatedState(onTogglePin)
    val latestRemove by rememberUpdatedState(onRemove)
    val latestArchiveChats by rememberUpdatedState(onArchiveChats)
    val latestSessions by rememberUpdatedState(liveSessions)
    val active = remember(capturedBinding) { booleanArrayOf(true) }
    DisposableEffect(active) { onDispose { active[0] = false } }
    fun canEdit() = active[0] && latestState.binding == capturedBinding && latestState.canRefresh &&
        latestState.mutation == null &&
        (latestState.phase == LocalProjectsPhase.Ready || latestState.phase == LocalProjectsPhase.Empty)
    fun canEdit(project: LocalProject) = canEdit() && latestState.snapshot?.project(project.id) == project
    var sort by remember(capturedBinding) { mutableStateOf(LocalProjectsSort.UpdatedDescending) }
    val expanded = remember(capturedBinding) { mutableStateMapOf<LocalProjectId, Unit>() }
    val membershipsByProject = remember(state.snapshot?.memberships) {
        state.snapshot?.memberships.orEmpty().groupBy { it.projectId }
    }
    val sessionsById = remember(liveSessions) { liveSessions.associateBy { it.id } }
    val ready = state.phase == LocalProjectsPhase.Ready
    val empty = state.phase == LocalProjectsPhase.Empty
    val enabled = canEdit()
    val create = { if (canEdit()) latestCreate() }
    BoxWithConstraints(Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        val compact = maxWidth < 680.dp
        val viewportHeight = maxHeight
        Column(
            Modifier.widthIn(max = 1440.dp).fillMaxWidth().verticalScroll(rememberScrollState())
                .heightIn(min = viewportHeight).semantics { testTag = "local-projects-page" }
                .padding(horizontal = if (compact) 16.dp else 48.dp, vertical = 16.dp),
        ) {
            ProjectsRecentHeader(
                "local-project-header", "项目",
                description = if (empty) "创建项目以整理聊天，并授予 Harness 访问权限，以访问你电脑上的文件夹。" else null,
            ) {
                if (ready) {
                    ProjectToolbarSearchField(
                        value = query,
                        onValueChange = onQueryChange,
                        placeholder = "搜索项目",
                        accessibilityLabel = "搜索项目",
                        clearLabel = "清空搜索",
                        testTag = "local-project-search",
                        modifier = Modifier.width(if (compact) 200.dp else 240.dp),
                    )
                    ProjectCreateButton("创建", create, enabled, 16.dp)
                }
            }
            if (empty) {
                LocalProjectStatus(state, onRefresh = onRefresh)
                Box(
                    Modifier.fillMaxWidth().weight(1f).semantics { testTag = "local-projects-empty" },
                    contentAlignment = Alignment.Center,
                ) {
                    ProjectCreateButton("新建项目", create, enabled, 20.dp)
                }
            } else {
                var activeRowIndex by remember(capturedBinding) { mutableStateOf<Int?>(null) }
                Spacer(Modifier.height(9.dp))
                ProjectsColumnHeader(
                    sort = sort,
                    compact = compact,
                    hideBottomDivider = ready && activeRowIndex == 0,
                    onSortName = {
                        sort = if (sort == LocalProjectsSort.NameAscending) LocalProjectsSort.NameDescending
                        else LocalProjectsSort.NameAscending
                    },
                    onSortUpdated = {
                        sort = if (sort == LocalProjectsSort.UpdatedDescending) LocalProjectsSort.UpdatedAscending
                        else LocalProjectsSort.UpdatedDescending
                    },
                )
                if (ready) {
                val filtered = state.projects.filter { project ->
                    query.isBlank() || project.name.contains(query, ignoreCase = true) ||
                        project.roots.any { root -> root.path.contains(query, ignoreCase = true) }
                }
                val visible = filtered.sortedWith(
                    compareByDescending<LocalProject> { it.pinned }.then(
                        when (sort) {
                            LocalProjectsSort.UpdatedDescending -> compareByDescending { it.updatedAtEpochMillis }
                            LocalProjectsSort.UpdatedAscending -> compareBy { it.updatedAtEpochMillis }
                            LocalProjectsSort.NameAscending -> compareBy { it.name.lowercase() }
                            LocalProjectsSort.NameDescending -> compareByDescending { it.name.lowercase() }
                        },
                    ),
                )
                LaunchedEffect(visible.size) {
                    if (activeRowIndex != null && activeRowIndex!! !in visible.indices) activeRowIndex = null
                }
                if (visible.isEmpty()) {
                    Box(
                        Modifier.fillMaxWidth().padding(vertical = 40.dp)
                            .semantics { testTag = "local-projects-no-results" },
                        contentAlignment = Alignment.Center,
                    ) {
                        HarnessText("没有项目", color = HarnessTokens.Colors.TextMuted, style = MaterialTheme.typography.bodyMedium)
                    }
                }
                visible.forEachIndexed { rowIndex, project -> key(capturedBinding, project.id) {
                    val memberships = membershipsByProject[project.id].orEmpty()
                    val archivableIds = memberships.mapNotNull { membership ->
                        sessionsById[membership.session.id]?.takeIf { !it.archived && it.archiveAvailable }?.id
                    }
                    Column(Modifier.fillMaxWidth().semantics { testTag = "local-project-row-wrapper-${project.id.value}" }) {
                        val editAction = onEdit?.let {
                            { if (canEdit(project)) latestEdit?.invoke(project); Unit }
                        }
                        val startAction = onStart?.let {
                            { if (canEdit(project)) latestStart?.invoke(project.id); Unit }
                        }
                        val pinAction = onTogglePin?.let {
                            { if (canEdit(project)) latestTogglePin?.invoke(project); Unit }
                        }
                        val removeAction = onRemove?.let {
                            { if (canEdit(project)) latestRemove?.invoke(project); Unit }
                        }
                        val archiveAction = if (onArchiveChats != null && archivableIds.isNotEmpty()) {
                            { if (canEdit(project)) latestArchiveChats?.invoke(archivableIds); Unit }
                        } else null
                        val isExpanded = project.id in expanded
                        LocalProjectListRow(
                            project = project,
                            updatedLabel = formatProjectUpdatedAt(project.updatedAtEpochMillis, nowEpochMillis),
                            expanded = isExpanded,
                            compact = compact,
                            enabled = enabled,
                            onHighlightChange = { highlighted ->
                                if (highlighted) activeRowIndex = rowIndex
                                else if (activeRowIndex == rowIndex) activeRowIndex = null
                            },
                            onToggle = {
                                if (canEdit(project)) {
                                    if (project.id in expanded) expanded.remove(project.id) else expanded[project.id] = Unit
                                }
                            },
                            onEdit = editAction,
                            onStart = startAction,
                            onTogglePin = pinAction,
                            onArchiveChats = archiveAction,
                            onRemove = removeAction,
                        )
                        if (isExpanded) {
                            Column(
                                Modifier.fillMaxWidth().padding(start = 40.dp)
                                    .semantics { testTag = "local-project-chats-${project.id.value}" },
                            ) {
                                if (memberships.isEmpty()) {
                                    Box(Modifier.height(41.dp), contentAlignment = Alignment.CenterStart) {
                                        HarnessText("暂无聊天", color = HarnessTokens.Colors.TextMuted, style = MaterialTheme.typography.bodyMedium)
                                    }
                                }
                                memberships.forEach { membership -> key(membership.session.id) {
                                    val session = sessionsById[membership.session.id]
                                    HarnessRow(
                                        title = session?.title?.takeIf { it.isNotBlank() } ?: membership.session.id.value,
                                        description = if (session == null) "未载入" else null,
                                        leading = { HarnessIcon(HarnessIconName.ChatBubble, size = 16.dp) },
                                        onClick = if (session != null && onOpenSession != null && enabled) {
                                            {
                                                if (canEdit(project) &&
                                                    latestState.snapshot?.memberships?.contains(membership) == true &&
                                                    latestSessions.any { it == session }
                                                ) {
                                                    latestOpenSession?.invoke(session)
                                                }
                                            }
                                        } else null,
                                        testTag = "local-project-list-session-${membership.session.id.value}",
                                    )
                                } }
                            }
                        }
                        val hideDivider = (!isExpanded && activeRowIndex == rowIndex) || activeRowIndex == rowIndex + 1
                        HorizontalDivider(color = if (hideDivider) Color.Transparent else HarnessTokens.Colors.BorderSubtle)
                    }
                } }
                    LocalProjectStatus(state, onRefresh = onRefresh)
                } else if (state.phase == LocalProjectsPhase.Loading) {
                    ProjectsLoadingSkeleton(compact = compact)
                } else {
                    LocalProjectStatus(state, onRefresh = onRefresh)
                }
            }
        }
    }
}

@Composable
private fun ProjectToolbarSearchField(
    value: String,
    onValueChange: (String) -> Unit,
    placeholder: String,
    accessibilityLabel: String,
    clearLabel: String,
    testTag: String,
    modifier: Modifier = Modifier,
) {
    val focusRequester = remember { FocusRequester() }
    var focused by remember { mutableStateOf(false) }
    val colors = HarnessTokens.Colors
    val shape = RoundedCornerShape(50)
    val borderColor = if (focused) colors.BorderFocused else colors.Border
    Row(
        modifier = modifier
            .height(32.dp)
            .clip(shape)
            .border(1.dp, borderColor, shape)
            .padding(horizontal = 12.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        HarnessIcon(
            name = HarnessIconName.Search,
            tint = colors.TextSecondary,
            size = 16.dp,
        )
        BasicTextField(
            value = value,
            onValueChange = onValueChange,
            modifier = Modifier
                .weight(1f)
                .focusRequester(focusRequester)
                .onFocusChanged { focused = it.isFocused }
                .semantics {
                    contentDescription = accessibilityLabel
                    this.testTag = testTag
                },
            singleLine = true,
            maxLines = 1,
            textStyle = MaterialTheme.typography.bodyMedium.copy(
                fontSize = 13.sp,
                lineHeight = 20.sp,
                color = colors.Text,
            ),
            cursorBrush = SolidColor(colors.Accent),
            decorationBox = { innerTextField ->
                Box(contentAlignment = Alignment.CenterStart) {
                    if (value.isEmpty()) {
                        HarnessText(
                            text = placeholder,
                            color = colors.TextMuted,
                            style = MaterialTheme.typography.bodyMedium.copy(fontSize = 13.sp, lineHeight = 20.sp),
                            maxLines = 1,
                        )
                    }
                    innerTextField()
                }
            },
        )
        if (value.isNotEmpty()) {
            val clearInteractions = remember { MutableInteractionSource() }
            val clearHovered by clearInteractions.collectIsHoveredAsState()
            Box(
                modifier = Modifier
                    .size(16.dp)
                    .hoverable(clearInteractions)
                    .clickable(
                        interactionSource = clearInteractions,
                        indication = null,
                        role = Role.Button,
                        onClick = {
                            onValueChange("")
                            focusRequester.requestFocus()
                        },
                    )
                    .semantics {
                        contentDescription = clearLabel
                        this.testTag = "$testTag:clear"
                    },
                contentAlignment = Alignment.Center,
            ) {
                HarnessIcon(
                    name = HarnessIconName.CloseCircleFilled,
                    tint = if (clearHovered) colors.Text else colors.TextSecondary,
                    size = 16.dp,
                )
            }
        }
    }
}

@Composable
private fun ProjectCreateButton(text: String, onClick: () -> Unit, enabled: Boolean, iconSize: Dp) {
    val interactions = remember { MutableInteractionSource() }
    val hovered by interactions.collectIsHoveredAsState()
    val focused by interactions.collectIsFocusedAsState()
    val colors = HarnessTokens.Colors
    val shape = RoundedCornerShape(50)
    val background = when {
        !enabled -> colors.SurfaceSecondary
        hovered -> colors.TextSecondary
        else -> colors.Text
    }
    val foreground = if (enabled) colors.SurfaceCanvas else colors.TextDisabled
    Row(
        Modifier.height(32.dp).clip(shape).background(background)
            .border(1.dp, if (focused) colors.BorderFocused else Color.Transparent, shape)
            .clickable(interactionSource = interactions, indication = null, enabled = enabled, role = Role.Button, onClick = onClick)
            .semantics { testTag = "local-project-create" }
            .padding(horizontal = 16.dp),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        HarnessIcon(HarnessIconName.Plus, tint = foreground, size = iconSize)
        HarnessText(text, color = foreground, style = MaterialTheme.typography.bodyMedium, maxLines = 1)
    }
}

@Composable
private fun ProjectSortHeaderButton(
    label: String,
    active: Boolean,
    descending: Boolean,
    stateLabel: String,
    testTag: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val interactions = remember { MutableInteractionSource() }
    val hovered by interactions.collectIsHoveredAsState()
    val focused by interactions.collectIsFocusedAsState()
    val colors = HarnessTokens.Colors
    val contentColor = if (hovered || focused) colors.Text else colors.TextMuted
    Row(
        modifier = modifier
            .hoverable(interactions)
            .clickable(
                interactionSource = interactions,
                indication = null,
                role = Role.Button,
                onClick = onClick,
            )
            .semantics {
                this.testTag = testTag
                stateDescription = stateLabel
            },
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        HarnessText(
            label,
            style = MaterialTheme.typography.bodySmall.copy(fontSize = 12.sp, lineHeight = 18.sp),
            color = contentColor,
            maxLines = 1,
        )
        if (active) {
            HarnessIcon(
                HarnessIconName.ArrowUp,
                size = 16.dp,
                tint = contentColor,
                modifier = Modifier.rotate(if (descending) 180f else 0f),
            )
        }
    }
}

@Composable
private fun ProjectsColumnHeader(
    sort: LocalProjectsSort,
    compact: Boolean,
    hideBottomDivider: Boolean = false,
    onSortName: () -> Unit,
    onSortUpdated: () -> Unit,
) {
    val nameActive = sort == LocalProjectsSort.NameAscending || sort == LocalProjectsSort.NameDescending
    val updatedActive = sort == LocalProjectsSort.UpdatedDescending || sort == LocalProjectsSort.UpdatedAscending
    Box(
        Modifier.fillMaxWidth().height(40.dp).semantics { testTag = "local-projects-column-header" },
        contentAlignment = Alignment.CenterStart,
    ) {
        Row(
            Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Box(Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
                ProjectSortHeaderButton(
                    label = "名称",
                    active = nameActive,
                    descending = sort == LocalProjectsSort.NameDescending,
                    stateLabel = when (sort) {
                        LocalProjectsSort.NameAscending -> "升序"
                        LocalProjectsSort.NameDescending -> "降序"
                        else -> "未按名称排序"
                    },
                    testTag = "local-projects-sort-name",
                    onClick = onSortName,
                )
            }
            if (!compact) {
                Box(Modifier.width(64.dp), contentAlignment = Alignment.CenterStart) {
                    ProjectSortHeaderButton(
                        label = "更新时间",
                        active = updatedActive,
                        descending = sort == LocalProjectsSort.UpdatedDescending,
                        stateLabel = when (sort) {
                            LocalProjectsSort.UpdatedDescending -> "降序"
                            LocalProjectsSort.UpdatedAscending -> "升序"
                            else -> "未按更新时间排序"
                        },
                        testTag = "local-projects-sort-updated",
                        onClick = onSortUpdated,
                        modifier = Modifier.wrapContentWidth(Alignment.Start, unbounded = true),
                    )
                }
                Spacer(Modifier.width(128.dp))
            }
        }
        HorizontalDivider(
            Modifier.align(Alignment.BottomCenter),
            thickness = 1.dp,
            color = if (hideBottomDivider) Color.Transparent else HarnessTokens.Colors.BorderSubtle,
        )
    }
}

@Composable
private fun ProjectExpandToggle(
    expanded: Boolean,
    visible: Boolean,
    enabled: Boolean,
    testTag: String,
    onClick: () -> Unit,
) {
    val interactions = remember { MutableInteractionSource() }
    val hovered by interactions.collectIsHoveredAsState()
    val focused by interactions.collectIsFocusedAsState()
    val colors = HarnessTokens.Colors
    val shape = RoundedCornerShape(4.dp)
    Box(
        modifier = Modifier
            .size(16.dp)
            .alpha(if (visible || focused) 1f else 0f)
            .border(1.dp, if (focused) colors.BorderFocused else Color.Transparent, shape)
            .hoverable(interactions)
            .clickable(
                interactionSource = interactions,
                indication = null,
                enabled = enabled,
                role = Role.Button,
                onClick = onClick,
            )
            .semantics {
                contentDescription = "展开/折叠项目"
                this.testTag = testTag
            },
        contentAlignment = Alignment.Center,
    ) {
        HarnessIcon(
            HarnessIconName.ChevronDown,
            size = 14.dp,
            tint = if (hovered || focused) colors.Text else colors.TextSecondary,
            modifier = Modifier.rotate(if (expanded) 0f else -90f),
        )
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun LocalProjectListRow(
    project: LocalProject,
    updatedLabel: String,
    expanded: Boolean,
    compact: Boolean,
    enabled: Boolean,
    onHighlightChange: (Boolean) -> Unit = {},
    onToggle: () -> Unit,
    onEdit: (() -> Unit)?,
    onStart: (() -> Unit)?,
    onTogglePin: (() -> Unit)?,
    onArchiveChats: (() -> Unit)?,
    onRemove: (() -> Unit)?,
) {
    val source = remember { MutableInteractionSource() }
    val clickSource = remember { MutableInteractionSource() }
    val hovered by source.collectIsHoveredAsState()
    var focused by remember { mutableStateOf(false) }
    var menuOpen by remember { mutableStateOf(false) }
    val highlighted = hovered || menuOpen
    val hoverColor = HarnessTokens.Colors.HoverBackground
    LaunchedEffect(highlighted) { onHighlightChange(highlighted) }
    DisposableEffect(Unit) { onDispose { onHighlightChange(false) } }
    val chevronVisible = compact || hovered || focused || menuOpen || expanded
    Row(
        Modifier.fillMaxWidth().height(70.dp)
            .onFocusChanged { focused = it.hasFocus }.focusGroup().hoverable(source)
            .drawBehind {
                if (highlighted) {
                    val bleed = 12.dp.toPx()
                    val radius = 10.dp.toPx()
                    drawRoundRect(
                        color = hoverColor,
                        topLeft = Offset(-bleed, 0f),
                        size = Size(size.width + bleed * 2f, size.height),
                        cornerRadius = CornerRadius(radius, radius),
                    )
                }
            }
            .combinedClickable(
                interactionSource = clickSource,
                indication = ripple(color = Color.Transparent),
                enabled = enabled,
                role = Role.Button,
                onClick = onToggle,
                onDoubleClick = onStart,
            )
            .semantics {
                testTag = "local-project-row-${project.id.value}"
                stateDescription = buildString {
                    append(if (expanded) "已展开" else "已折叠")
                    if (project.pinned) append("，已置顶")
                }
            },
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Row(
            Modifier.weight(1f).semantics { testTag = "local-project-name-group-${project.id.value}" },
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Box(Modifier.size(28.dp), contentAlignment = Alignment.Center) {
                HarnessIcon(HarnessIconName.Folder, size = 16.dp, tint = HarnessTokens.Colors.TextMuted)
            }
            HarnessText(
                project.name,
                Modifier.weight(1f, fill = false),
                maxLines = 1,
                style = MaterialTheme.typography.bodyMedium.copy(fontSize = 14.sp, lineHeight = 21.sp),
            )
            ProjectExpandToggle(
                expanded = expanded,
                visible = chevronVisible,
                enabled = enabled,
                testTag = "local-project-expand-${project.id.value}",
                onClick = onToggle,
            )
        }
        if (!compact) {
            HarnessText(
                text = updatedLabel,
                modifier = Modifier.width(64.dp).semantics { testTag = "local-project-updated-${project.id.value}" },
                color = HarnessTokens.Colors.TextMuted,
                style = MaterialTheme.typography.bodySmall.copy(fontSize = 13.sp, lineHeight = 19.sp),
                maxLines = 1,
            )
        }
        val pinLabel = if (project.pinned) "取消置顶" else "置顶项目"
        val entries = listOf(
            ProjectRowMenuItemSpec(
                key = "start",
                text = "新聊天",
                enabled = onStart != null,
                icon = HarnessIconName.NewChat,
                testTag = "local-project-menu-new-chat-${project.id.value}",
                onClick = { onStart?.invoke() },
            ),
            ProjectRowMenuItemSpec(
                key = "pin",
                text = pinLabel,
                enabled = onTogglePin != null,
                icon = if (project.pinned) HarnessIconName.PushpinFilled else HarnessIconName.Pushpin,
                testTag = "local-project-menu-pin-${project.id.value}",
                onClick = { onTogglePin?.invoke() },
            ),
            ProjectRowMenuItemSpec(
                key = "edit",
                text = "编辑项目",
                enabled = onEdit != null,
                icon = HarnessIconName.Settings,
                testTag = "local-project-menu-edit-${project.id.value}",
                onClick = { onEdit?.invoke() },
            ),
            ProjectRowMenuItemSpec(
                key = "archive",
                text = "归档聊天",
                enabled = onArchiveChats != null,
                icon = HarnessIconName.Archive,
                testTag = "local-project-menu-archive-${project.id.value}",
                onClick = { onArchiveChats?.invoke() },
            ),
            ProjectRowMenuItemSpec(
                key = "remove",
                text = "移除项目",
                enabled = onRemove != null,
                icon = HarnessIconName.Close,
                testTag = "local-project-menu-remove-${project.id.value}",
                onClick = { onRemove?.invoke() },
            ),
        )
        Row(
            modifier = if (compact) Modifier else Modifier.width(128.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp, Alignment.End),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            ProjectRowActionMenu(
                expanded = menuOpen && enabled,
                enabled = enabled,
                entries = entries,
                anchorTestTag = "local-project-menu-${project.id.value}",
                menuTestTag = "local-project-menu-popup-${project.id.value}",
                onExpandedChange = { menuOpen = it },
            )
            if (!compact) {
                HarnessIconButton(
                    pinLabel,
                    { onTogglePin?.invoke() },
                    modifier = Modifier.size(32.dp),
                    state = HarnessButtonState(enabled = enabled && onTogglePin != null),
                    testTag = "local-project-pin-${project.id.value}",
                ) {
                    HarnessIcon(
                        if (project.pinned) HarnessIconName.PushpinFilled else HarnessIconName.Pushpin,
                        size = 16.dp,
                        tint = if (project.pinned) HarnessTokens.Colors.Text else HarnessTokens.Colors.TextSecondary,
                    )
                }
                HarnessIconButton(
                    "在项目中开始新聊天",
                    { onStart?.invoke() },
                    modifier = Modifier.size(32.dp),
                    state = HarnessButtonState(enabled = enabled && onStart != null),
                    testTag = "local-project-new-chat-${project.id.value}",
                ) {
                    HarnessIcon(HarnessIconName.NewChat, size = 16.dp)
                }
            }
        }
    }
}

private data class ProjectRowMenuItemSpec(
    val key: String,
    val text: String,
    val enabled: Boolean,
    val icon: HarnessIconName,
    val testTag: String,
    val onClick: () -> Unit,
)

@Composable
private fun ProjectRowActionMenu(
    expanded: Boolean,
    enabled: Boolean,
    entries: List<ProjectRowMenuItemSpec>,
    anchorTestTag: String,
    menuTestTag: String,
    onExpandedChange: (Boolean) -> Unit,
) {
    val colors = HarnessTokens.Colors
    val anchorInteractions = remember { MutableInteractionSource() }
    val anchorHovered by anchorInteractions.collectIsHoveredAsState()
    Box {
        Box(
            modifier = Modifier.size(32.dp).clip(RoundedCornerShape(8.dp))
                .background(if ((expanded || anchorHovered) && enabled) colors.HoverBackground else Color.Transparent)
                .clickable(
                    interactionSource = anchorInteractions,
                    indication = null,
                    enabled = enabled,
                    role = Role.Button,
                    onClick = { onExpandedChange(!expanded) },
                )
                .semantics {
                    testTag = anchorTestTag
                    contentDescription = "项目操作"
                },
            contentAlignment = Alignment.Center,
        ) {
            HarnessIcon(
                HarnessIconName.More,
                size = 16.dp,
                tint = when {
                    !enabled -> colors.TextDisabled
                    expanded || anchorHovered -> colors.Text
                    else -> colors.TextSecondary
                },
            )
        }
        if (expanded) {
            val positionProvider = remember {
                object : PopupPositionProvider {
                    override fun calculatePosition(
                        anchorBounds: IntRect,
                        windowSize: IntSize,
                        layoutDirection: LayoutDirection,
                        popupContentSize: IntSize,
                    ): IntOffset {
                        val margin = 8
                        val gap = 6
                        val maxX = (windowSize.width - popupContentSize.width - margin).coerceAtLeast(margin)
                        val x = (anchorBounds.right - popupContentSize.width).coerceIn(margin, maxX)
                        val belowY = anchorBounds.bottom + gap
                        val aboveY = anchorBounds.top - popupContentSize.height - gap
                        val y = if (belowY + popupContentSize.height + margin <= windowSize.height || aboveY < margin) {
                            belowY.coerceAtMost((windowSize.height - popupContentSize.height - margin).coerceAtLeast(margin))
                        } else {
                            aboveY
                        }
                        return IntOffset(x, y)
                    }
                }
            }
            Popup(
                popupPositionProvider = positionProvider,
                onDismissRequest = { onExpandedChange(false) },
                properties = PopupProperties(focusable = true),
            ) {
                Surface(
                    modifier = Modifier.width(160.dp)
                        .semantics { testTag = menuTestTag }
                        .onPreviewKeyEvent { event ->
                            if (event.key == Key.Escape && event.type == KeyEventType.KeyDown) {
                                onExpandedChange(false)
                                true
                            } else false
                        },
                    shape = RoundedCornerShape(16.dp),
                    color = colors.SurfaceElevated,
                    contentColor = colors.Text,
                    border = BorderStroke(0.5.dp, colors.Border),
                    shadowElevation = 12.dp,
                ) {
                    Column(Modifier.fillMaxWidth().padding(4.dp)) {
                        entries.forEach { entry ->
                            key(entry.key) {
                                val rowInteractions = remember { MutableInteractionSource() }
                                val rowHovered by rowInteractions.collectIsHoveredAsState()
                                Row(
                                    modifier = Modifier.fillMaxWidth().height(29.dp)
                                        .clip(RoundedCornerShape(12.dp))
                                        .background(if (rowHovered && entry.enabled) colors.HoverBackground else Color.Transparent)
                                        .alpha(if (entry.enabled) 1f else 0.48f)
                                        .clickable(
                                            interactionSource = rowInteractions,
                                            indication = null,
                                            enabled = entry.enabled,
                                            role = Role.Button,
                                            onClick = {
                                                onExpandedChange(false)
                                                entry.onClick()
                                            },
                                        )
                                        .semantics { testTag = entry.testTag }
                                        .padding(horizontal = 8.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    HarnessIcon(
                                        entry.icon,
                                        size = 16.dp,
                                        tint = colors.Text,
                                    )
                                    HarnessText(
                                        text = entry.text,
                                        modifier = Modifier.weight(1f),
                                        color = colors.Text,
                                        style = MaterialTheme.typography.bodySmall.copy(fontSize = 13.sp, lineHeight = 18.sp),
                                        maxLines = 1,
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
public fun LocalProjectDetailPage(
    state: LocalProjectsState,
    id: LocalProjectId,
    liveSessions: List<SessionSummary>,
    onBindDirectory: (LocalProject) -> Unit,
    onStart: (LocalProjectId) -> Unit,
    onOpenSession: (SessionSummary) -> Unit,
    onRefresh: () -> Unit,
    onBack: (() -> Unit)? = null,
) {
    val latestState by rememberUpdatedState(state)
    val latestSessions by rememberUpdatedState(liveSessions)
    val latestStart by rememberUpdatedState(onStart)
    val latestBind by rememberUpdatedState(onBindDirectory)
    val latestOpen by rememberUpdatedState(onOpenSession)
    val capturedBinding = state.binding
    val active = remember(state.binding, id) { booleanArrayOf(true) }
    DisposableEffect(active) { onDispose { active[0] = false } }
    fun current(project: LocalProject): Boolean = active[0] && latestState.binding == capturedBinding &&
        latestState.phase in listOf(LocalProjectsPhase.Ready, LocalProjectsPhase.Empty) &&
        latestState.canRefresh && latestState.mutation == null && latestState.projects.firstOrNull { it.id == id } == project
    BoxWithConstraints(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState())
            .semantics { testTag = "local-project-detail" },
        contentAlignment = Alignment.TopCenter,
    ) {
        val compact = maxWidth < ActionsBesideFrom
        val contentPadding = if (compact) PaddingValues(HarnessTokens.Spacing.Four)
        else PaddingValues(horizontal = 24.dp, vertical = 20.dp)
        Column(
            Modifier.widthIn(max = 960.dp).fillMaxWidth().padding(contentPadding),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            if (onBack != null) {
                Row(
                    Modifier.clip(RoundedCornerShape(6.dp))
                        .clickable(role = Role.Button, onClick = onBack)
                        .semantics { testTag = "local-project-back" }
                        .padding(horizontal = 4.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    HarnessIcon(HarnessIconName.ChevronLeft, size = 14.dp, tint = HarnessTokens.Colors.TextMuted)
                    HarnessText("本机项目", style = MaterialTheme.typography.bodySmall, color = HarnessTokens.Colors.TextMuted)
                }
            }
            LocalProjectStatus(state, onRefresh = onRefresh)
            val project = state.projects.firstOrNull { it.id == id }
            if (project == null) {
                Surface(
                    Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(10.dp),
                    color = HarnessTokens.Colors.Surface,
                    border = BorderStroke(0.5.dp, HarnessTokens.Colors.Border),
                ) {
                    Column(
                        Modifier.fillMaxWidth().padding(20.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        HarnessText(
                            if (state.phase == LocalProjectsPhase.Loading) "正在读取项目…" else "此项目在当前 Host 中不可用。",
                            testModifier("local-project-detail-unavailable"),
                            style = MaterialTheme.typography.bodyMedium,
                            color = HarnessTokens.Colors.TextMuted,
                        )
                        HarnessButton("刷新", onRefresh, enabled = state.canRefresh, variant = HarnessButtonVariant.Secondary)
                    }
                }
            } else {
                Row(
                    Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Box(
                        Modifier.size(36.dp).clip(RoundedCornerShape(8.dp))
                            .background(HarnessTokens.Colors.SurfaceElevated),
                        contentAlignment = Alignment.Center,
                    ) {
                        HarnessIcon(HarnessIconName.Folder, size = 18.dp, tint = HarnessTokens.Colors.TextMuted)
                    }
                    HarnessText(
                        project.name,
                        Modifier.weight(1f),
                        style = MaterialTheme.typography.headlineSmall,
                        maxLines = 2,
                    )
                    HarnessIconButton(
                        "刷新项目",
                        onRefresh,
                        state = HarnessButtonState(enabled = state.canRefresh && state.phase != LocalProjectsPhase.Loading),
                        testTag = "local-project-detail-refresh",
                        size = HarnessControlSize.Compact,
                    ) { HarnessIcon(HarnessIconName.Refresh, size = 15.dp) }
                }
                ProjectsRecentActions("local-project-detail-actions", stackBelow = 320.dp) {
                    HarnessButton(
                        "在此项目开始会话",
                        { if (current(project)) latestStart(id) },
                        enabled = current(project),
                        testTag = "local-project-start",
                    )
                    HarnessButton(
                        "编辑项目",
                        { if (current(project)) latestBind(project) },
                        enabled = current(project),
                        variant = HarnessButtonVariant.Secondary,
                        testTag = "local-project-bind",
                    )
                }
                HorizontalDivider(color = HarnessTokens.Colors.BorderSubtle)
                ProjectsRecentValue("项目名称", project.name, "local-project-name")
                ProjectsRecentValue(
                    if (project.roots.size > 1) "主要源文件夹" else "源文件夹",
                    project.primaryRoot.path,
                    "local-project-root",
                )
                project.roots.drop(1).forEachIndexed { extraIndex, root ->
                    ProjectsRecentValue("源文件夹 ${extraIndex + 2}", root.path, "local-project-root-${extraIndex + 1}")
                }
                val memberships = state.snapshot?.memberships.orEmpty().filter { it.projectId == id }
                Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(
                        Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        HarnessText("关联会话", style = MaterialTheme.typography.titleMedium)
                        if (memberships.isNotEmpty()) {
                            Surface(
                                shape = RoundedCornerShape(999.dp),
                                color = HarnessTokens.Colors.SurfaceElevated,
                            ) {
                                HarnessText(
                                    memberships.size.toString(),
                                    Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = HarnessTokens.Colors.TextMuted,
                                )
                            }
                        }
                    }
                    if (memberships.isEmpty()) {
                        Surface(
                            Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(10.dp),
                            color = HarnessTokens.Colors.Surface,
                            border = BorderStroke(0.5.dp, HarnessTokens.Colors.Border),
                        ) {
                            Column(
                                Modifier.fillMaxWidth().padding(16.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp),
                            ) {
                                HarnessText(
                                    "暂无关联会话。",
                                    testModifier("local-project-memberships-empty"),
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = HarnessTokens.Colors.TextMuted,
                                )
                                HarnessText(
                                    "点击上方「在此项目开始会话」以创建绑定当前目录的新会话。",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = HarnessTokens.Colors.TextMuted,
                                )
                            }
                        }
                    } else {
                        if (memberships.any { membership -> liveSessions.none { it.id == membership.session.id } }) {
                            Surface(
                                Modifier.fillMaxWidth(),
                                shape = RoundedCornerShape(8.dp),
                                color = HarnessTokens.Colors.SurfaceElevated,
                                border = BorderStroke(0.5.dp, HarnessTokens.Colors.BorderSubtle),
                            ) {
                                HarnessText(
                                    "部分关联会话未载入",
                                    Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                                        .semantics { testTag = "local-project-memberships-not-live" },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = HarnessTokens.Colors.TextMuted,
                                )
                            }
                        }
                        Surface(
                            Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(10.dp),
                            color = HarnessTokens.Colors.Surface,
                            border = BorderStroke(0.5.dp, HarnessTokens.Colors.Border),
                        ) {
                            Column(Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
                                memberships.forEachIndexed { index, membership ->
                                    val live = liveSessions.firstOrNull { it.id == membership.session.id }
                                    val rowInteraction = remember { MutableInteractionSource() }
                                    val hovered by rowInteraction.collectIsHoveredAsState()
                                    HarnessRow(
                                        title = membership.session.id.value,
                                        modifier = Modifier.fillMaxWidth()
                                            .padding(horizontal = 4.dp)
                                            .hoverable(rowInteraction)
                                            .clip(RoundedCornerShape(HarnessTokens.Corners.Medium))
                                            .background(if (live != null && hovered) HarnessTokens.Colors.SurfaceElevated else Color.Transparent),
                                        description = if (live == null) "未载入 · ${membership.session.cwd.orEmpty()}" else live.cwd,
                                        leading = {
                                            HarnessIcon(
                                                HarnessIconName.ChatBubble,
                                                size = 15.dp,
                                                tint = if (live != null) HarnessTokens.Colors.Text else HarnessTokens.Colors.TextMuted,
                                            )
                                        },
                                        onClick = live?.let { session ->
                                            {
                                                if (current(project) && latestState.snapshot?.memberships?.contains(membership) == true &&
                                                    latestSessions.any { it == session }
                                                ) {
                                                    latestOpen(session)
                                                }
                                            }
                                        },
                                        testTag = "local-project-session-${membership.session.id.value}",
                                        trailing = {
                                            Row(
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                            ) {
                                                Surface(
                                                    shape = RoundedCornerShape(999.dp),
                                                    color = if (live != null) HarnessTokens.Colors.SurfaceSelected else HarnessTokens.Colors.SurfaceElevated,
                                                ) {
                                                    HarnessText(
                                                        if (live != null) "活跃" else "未载入",
                                                        Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                                                        style = MaterialTheme.typography.labelSmall,
                                                        color = if (live != null) HarnessTokens.Colors.Text else HarnessTokens.Colors.TextMuted,
                                                    )
                                                }
                                                ProjectsRecentCopy(
                                                    membership.session.id.value,
                                                    "复制会话 ID",
                                                    "local-project-session-copy-${membership.session.id.value}",
                                                )
                                                if (live != null) {
                                                    HarnessIcon(HarnessIconName.ChevronRight, size = 14.dp, tint = HarnessTokens.Colors.TextMuted)
                                                }
                                            }
                                        },
                                    )
                                    if (index < memberships.lastIndex) {
                                        HorizontalDivider(
                                            Modifier.padding(horizontal = 12.dp),
                                            thickness = 0.5.dp,
                                            color = HarnessTokens.Colors.BorderSubtle,
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
public fun LocalProjectPicker(
    state: LocalProjectsState,
    onSelect: (LocalProjectId?) -> Unit,
    onManage: () -> Unit,
    enabled: Boolean,
    currentBinding: LocalProjectBinding? = state.binding,
) {
    val visibleState = localProjectsForBinding(state, currentBinding)
    val latestState by rememberUpdatedState(visibleState)
    val latestBinding by rememberUpdatedState(currentBinding)
    val latestEnabled by rememberUpdatedState(enabled)
    val latestSelect by rememberUpdatedState(onSelect)
    val latestManage by rememberUpdatedState(onManage)
    // Each binding owns its popup and callbacks, including a selection queued before recomposition.
    key(currentBinding) {
        var expanded by remember { mutableStateOf(false) }
        val active = remember { booleanArrayOf(true) }
        DisposableEffect(active) { onDispose { active[0] = false } }
        val capturedBinding = currentBinding
        fun current(): Boolean = active[0] && capturedBinding != null && latestBinding?.sameOwner(capturedBinding) == true &&
            latestState.binding?.sameOwner(capturedBinding) == true && latestEnabled && latestState.mutation == null &&
            latestState.phase in listOf(LocalProjectsPhase.Ready, LocalProjectsPhase.Empty)
        val loaded = visibleState.phase in listOf(LocalProjectsPhase.Ready, LocalProjectsPhase.Empty)
        Column(Modifier.fillMaxWidth().semantics { testTag = "local-project-picker" }) {
            ProjectsRecentActions("local-project-picker-actions") {
                val projectsByKey = visibleState.projects.associateBy { "project:${it.id.value}" }
                val entries = listOf(
                    HarnessMenuEntry.Item(
                        "default-directory",
                        "默认工作目录",
                        selected = visibleState.selectedProjectId == null,
                        testTag = "默认工作目录",
                    ),
                ) + projectsByKey.map { (key, project) ->
                    HarnessMenuEntry.Item(
                        key,
                        project.name,
                        selected = visibleState.selectedProjectId == project.id,
                        testTag = "local-project-picker-item-${project.id.value}",
                    )
                }
                HarnessMenu(
                    expanded = expanded && current(),
                    entries = entries,
                    enabled = current(),
                    selectionScope = capturedBinding,
                    onExpandedChange = { if (!it || current()) expanded = it },
                    onSelect = { key ->
                        if (current()) {
                            if (key == "default-directory") latestSelect(null)
                            else projectsByKey[key]?.let { project ->
                                if (latestState.projects.any { it.id == project.id }) latestSelect(project.id)
                            }
                        }
                    },
                    modifier = Modifier.widthIn(max = 280.dp),
                    popupModifier = Modifier.semantics { testTag = "local-project-picker-menu" },
                    popupMaxHeight = 320.dp,
                    wrapLabels = true,
                    anchor = { toggle ->
                        HarnessButton(
                            visibleState.selectedProject?.name ?: "默认工作目录",
                            { if (current()) toggle() },
                            modifier = Modifier.widthIn(max = 280.dp),
                            enabled = current(),
                            variant = HarnessButtonVariant.Secondary,
                            testTag = "local-project-picker-open",
                        )
                    },
                )
                HarnessButton(
                    "管理项目",
                    { if (active[0] && latestBinding == capturedBinding) latestManage() },
                    variant = HarnessButtonVariant.Ghost,
                    testTag = "local-project-manage",
                )
            }
            if (!loaded) LocalProjectStatus(visibleState)
            visibleState.selectedProject?.let {
                ProjectsRecentValue("工作目录", it.primaryRoot.path, "local-project-picker-root")
            }
        }
    }
}

private data class PendingTrustSubmission(
    val untrustedPaths: List<String>,
    val onConfirm: () -> Unit,
)

@OptIn(ExperimentalUuidApi::class, ExperimentalLayoutApi::class)
@Composable
public fun LocalProjectEditorDialog(
    state: LocalProjectsState,
    project: LocalProject?,
    onDismiss: () -> Unit,
    onCreate: (CreateLocalProject) -> Unit,
    onUpdate: (UpdateLocalProject) -> Unit,
    onRetryCreate: () -> Unit,
    onPickDirectories: (suspend () -> List<String>)? = null,
    onRequestRemove: ((LocalProject) -> Unit)? = null,
    remoteHostNames: List<String> = emptyList(),
    onAddRemoteHost: (() -> Unit)? = null,
) {
    val pending = state.pendingCreate.takeIf { project == null }
    // Key drafts on binding and target project only: a definitive create validation failure clears
    // pendingCreate back to null and must preserve the user's name and folder selections for editing.
    var name by remember(state.binding, project?.id) {
        mutableStateOf(pending?.name ?: project?.name.orEmpty())
    }
    var directories by remember(state.binding, project?.id) {
        mutableStateOf(pending?.normalizedDirectories ?: project?.roots?.map { it.path }.orEmpty())
    }
    var pickerError by remember(state.binding, project?.id) { mutableStateOf<String?>(null) }
    var picking by remember(state.binding, project?.id) { mutableStateOf(false) }
    var deviceMenuOpen by remember(state.binding, project?.id) { mutableStateOf(false) }
    var trustSubmission by remember(state.binding, project?.id) { mutableStateOf<PendingTrustSubmission?>(null) }
    LaunchedEffect(state.binding, project?.id, pending?.requestId) {
        if (pending != null) {
            name = pending.name
            directories = pending.normalizedDirectories
        }
    }
    val busy = state.mutation != null
    val editable = !busy && pending == null
    val latestState by rememberUpdatedState(state)
    val capturedBinding = state.binding
    val active = remember(state.binding, project?.id) { booleanArrayOf(true) }
    DisposableEffect(active) { onDispose { active[0] = false } }
    val latestDismiss by rememberUpdatedState(onDismiss)
    val latestCreate by rememberUpdatedState(onCreate)
    val latestUpdate by rememberUpdatedState(onUpdate)
    val latestRetry by rememberUpdatedState(onRetryCreate)
    val latestPicker by rememberUpdatedState(onPickDirectories)
    val latestRemove by rememberUpdatedState(onRequestRemove)
    val latestAddRemoteHost by rememberUpdatedState(onAddRemoteHost)
    val pickerScope = rememberCoroutineScope()
    fun current(): Boolean = active[0] && latestState.binding == capturedBinding && latestState.canRefresh && latestState.mutation == null &&
        (project == null || latestState.projects.firstOrNull { it.id == project.id } == project)
    val dismiss = { if (active[0] && latestState.binding == capturedBinding) latestDismiss() }
    val addFolders: () -> Unit = {
        if (editable && !picking && current()) {
            val picker = latestPicker
            if (picker == null) {
                pickerError = "当前平台未提供本机文件夹选择器。"
            } else {
                pickerError = null
                picking = true
                pickerScope.launch {
                    try {
                        val picked = picker().map { it.trim() }.filter { it.isNotEmpty() }
                        if (active[0] && latestState.binding == capturedBinding && picked.isNotEmpty()) {
                            val merged = (directories + picked).distinct()
                            directories = merged
                            if (project == null && name.isBlank()) {
                                name = folderDisplayName(picked.first())
                            }
                        }
                    } catch (_: Exception) {
                        if (active[0] && latestState.binding == capturedBinding) {
                            pickerError = "无法打开本机文件夹选择器。"
                        }
                    } finally {
                        if (active[0] && latestState.binding == capturedBinding) {
                            picking = false
                        }
                    }
                }
            }
        }
    }
    val commitNow: () -> Unit = {
        if (current() && latestState.pendingCreate == state.pendingCreate) when {
            pending != null -> latestRetry()
            project != null -> latestUpdate(UpdateLocalProject(project.id, name.trim(), directories))
            else -> latestCreate(CreateLocalProject(Uuid.random().toString(), name.trim(), directories))
        }
    }
    val submit: () -> Unit = {
        if (current() && latestState.pendingCreate == state.pendingCreate) {
            if (pending != null) {
                latestRetry()
            } else {
                val snapshot = latestState.snapshot
                val untrusted = directories.filter { path -> snapshot?.isDirectoryTrusted(path) != true }
                if (untrusted.isNotEmpty()) {
                    trustSubmission = PendingTrustSubmission(
                        untrustedPaths = untrusted,
                        onConfirm = {
                            trustSubmission = null
                            commitNow()
                        },
                    )
                } else {
                    commitNow()
                }
            }
        }
    }
    val colors = HarnessTokens.Colors
    val dialogShape = RoundedCornerShape(20.dp)
    val errorText = state.mutationFailure?.message() ?: pickerError
    val hasError = errorText != null
    val nameFocus = remember { FocusRequester() }
    LaunchedEffect(state.binding, project?.id) {
        if (pending == null && !busy) nameFocus.requestFocus()
    }
    Dialog(
        onDismissRequest = { if (trustSubmission == null) dismiss() },
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Surface(
            modifier = Modifier.padding(16.dp).widthIn(max = 520.dp).fillMaxWidth()
                .semantics { testTag = "local-project-editor-dialog" }
                .onPreviewKeyEvent { event ->
                    if (event.key == Key.Escape && event.type == KeyEventType.KeyDown) {
                        when {
                            trustSubmission != null -> trustSubmission = null
                            deviceMenuOpen -> deviceMenuOpen = false
                            else -> dismiss()
                        }
                        true
                    } else false
                },
            shape = dialogShape,
            color = colors.SurfaceElevated,
            contentColor = colors.Text,
            border = BorderStroke(0.5.dp, colors.Border),
            shadowElevation = 16.dp,
        ) {
            Box(Modifier.fillMaxWidth()) {
                Column(
                    Modifier.fillMaxWidth().heightIn(max = 560.dp).verticalScroll(rememberScrollState()).padding(20.dp),
                    verticalArrangement = Arrangement.spacedBy(16.dp),
                ) {
                    HarnessText(
                        text = if (project == null) "创建项目" else "编辑项目",
                        modifier = Modifier.fillMaxWidth().padding(end = 32.dp),
                        color = colors.Text,
                        style = MaterialTheme.typography.titleLarge.copy(
                            fontSize = 18.sp,
                            lineHeight = 24.sp,
                            fontWeight = FontWeight.Medium,
                        ),
                        maxLines = 1,
                    )
                    ProjectDialogField(
                        value = name,
                        onValueChange = { name = it },
                        placeholder = "项目名称",
                        contentDescription = "项目名称",
                        testTag = "local-project-name-input",
                        enabled = editable,
                        focusRequester = nameFocus,
                        leadingIcon = HarnessIconName.Folder,
                    )
                    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        HarnessText(
                            text = "源文件夹",
                            color = colors.Text,
                            style = MaterialTheme.typography.labelLarge.copy(
                                fontSize = 13.sp,
                                lineHeight = 18.sp,
                                fontWeight = FontWeight.Medium,
                            ),
                        )
                        Surface(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(12.dp),
                            color = colors.Surface,
                            border = BorderStroke(1.dp, if (hasError) colors.Danger else colors.BorderSubtle),
                        ) {
                            if (directories.isEmpty()) {
                                Column(
                                    modifier = Modifier.fillMaxWidth()
                                        .defaultMinSize(minHeight = 112.dp)
                                        .padding(horizontal = 16.dp, vertical = 24.dp)
                                        .semantics { testTag = "local-project-sources-empty" },
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.spacedBy(12.dp, Alignment.CenterVertically),
                                ) {
                                    ProjectDeviceSelector(
                                        expanded = deviceMenuOpen && editable,
                                        enabled = editable,
                                        remoteHostNames = remoteHostNames,
                                        onExpandedChange = { deviceMenuOpen = it },
                                        onAddRemoteHost = latestAddRemoteHost?.let { addRemote ->
                                            {
                                                deviceMenuOpen = false
                                                addRemote()
                                            }
                                        },
                                    )
                                    ProjectSourceAddPillButton(
                                        enabled = editable && !picking,
                                        onClick = addFolders,
                                    )
                                }
                            } else {
                                Column(
                                    modifier = Modifier.fillMaxWidth()
                                        .semantics { testTag = "local-project-sources-list" },
                                ) {
                                    directories.forEachIndexed { index, path ->
                                        key(path) {
                                            ProjectSourceFolderRow(
                                                path = path,
                                                index = index,
                                                isPrimary = index == 0,
                                                showPrimaryControls = directories.size > 1,
                                                enabled = editable,
                                                onSetPrimary = {
                                                    if (editable && index > 0 && index < directories.size) {
                                                        val target = directories[index]
                                                        directories = listOf(target) + directories.filterIndexed { i, _ -> i != index }
                                                    }
                                                },
                                                onRemove = {
                                                    if (editable && index < directories.size) {
                                                        directories = directories.filterIndexed { i, _ -> i != index }
                                                    }
                                                },
                                            )
                                            HorizontalDivider(thickness = 0.5.dp, color = colors.BorderSubtle)
                                        }
                                    }
                                    ProjectSourceAddRow(
                                        enabled = editable && !picking,
                                        onClick = addFolders,
                                    )
                                }
                            }
                        }
                        if (errorText != null) {
                            HarnessText(
                                errorText,
                                testModifier("local-project-editor-error"),
                                color = colors.Danger,
                                style = MaterialTheme.typography.bodySmall.copy(fontSize = 13.sp, lineHeight = 18.sp),
                            )
                        }
                        pending?.let {
                            HarnessText(
                                "有待确认的创建请求，重试会使用原请求。",
                                color = colors.TextMuted,
                                style = MaterialTheme.typography.bodySmall.copy(fontSize = 13.sp, lineHeight = 18.sp),
                            )
                        }
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(top = 4.dp)
                            .semantics { testTag = "local-project-editor-actions" },
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        if (project != null && onRequestRemove != null) {
                            ProjectDialogActionButton(
                                text = "移除本地项目",
                                onClick = { if (current()) latestRemove?.invoke(project) },
                                enabled = current(),
                                style = ProjectDialogButtonStyle.DangerSoft,
                                testTag = "local-project-editor-remove",
                            )
                        }
                        Spacer(Modifier.weight(1f))
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            ProjectDialogActionButton(
                                text = "取消",
                                onClick = dismiss,
                                enabled = true,
                                style = ProjectDialogButtonStyle.Ghost,
                                testTag = "local-project-editor-close",
                            )
                            val saveEnabled = current() && (pending != null || (directories.isNotEmpty() && name.isNotBlank()))
                            ProjectDialogActionButton(
                                text = when {
                                    pending != null -> "重试确认"
                                    project == null -> "创建项目"
                                    else -> "保存"
                                },
                                onClick = submit,
                                enabled = saveEnabled,
                                style = ProjectDialogButtonStyle.Primary,
                                testTag = "local-project-editor-save",
                            )
                        }
                    }
                }
                HarnessIconButton(
                    contentDescription = "关闭对话框",
                    onClick = dismiss,
                    state = HarnessButtonState(),
                    modifier = Modifier.align(Alignment.TopEnd).padding(top = 16.dp, end = 16.dp).size(24.dp),
                    testTag = "local-project-editor-dismiss",
                    size = HarnessControlSize.Compact,
                ) {
                    HarnessIcon(HarnessIconName.Close, size = 14.dp, tint = colors.TextSecondary)
                }
            }
        }
    }
    trustSubmission?.let { pendingTrust ->
        LocalProjectTrustDialog(
            paths = pendingTrust.untrustedPaths,
            onDismiss = { trustSubmission = null },
            onConfirm = pendingTrust.onConfirm,
        )
    }
}

@Composable
public fun LocalProjectTrustDialog(
    paths: List<String>,
    onDismiss: () -> Unit,
    onConfirm: () -> Unit,
) {
    val colors = HarnessTokens.Colors
    val confirmFocus = remember { FocusRequester() }
    LaunchedEffect(Unit) { confirmFocus.requestFocus() }
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Surface(
            modifier = Modifier.padding(16.dp).widthIn(max = 400.dp).fillMaxWidth()
                .semantics { testTag = "local-project-trust-dialog" }
                .onPreviewKeyEvent { event ->
                    if (event.key == Key.Escape && event.type == KeyEventType.KeyDown) {
                        onDismiss()
                        true
                    } else false
                },
            shape = RoundedCornerShape(16.dp),
            color = colors.SurfaceElevated,
            contentColor = colors.Text,
            border = BorderStroke(0.5.dp, colors.Border),
            shadowElevation = 20.dp,
        ) {
            Box(Modifier.fillMaxWidth()) {
                Column(
                    modifier = Modifier.fillMaxWidth().padding(20.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    HarnessText(
                        text = "信任此文件夹吗？",
                        modifier = Modifier.fillMaxWidth(),
                        color = colors.Text,
                        style = MaterialTheme.typography.titleLarge.copy(
                            fontSize = 18.sp,
                            lineHeight = 24.sp,
                            fontWeight = FontWeight.Medium,
                            textAlign = TextAlign.Center,
                        ),
                    )
                    Column(
                        modifier = Modifier.fillMaxWidth().semantics(mergeDescendants = true) { testTag = "local-project-trust-paths" },
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        paths.forEach { path ->
                            HarnessText(
                                text = path,
                                modifier = Modifier.fillMaxWidth(),
                                color = colors.TextSecondary,
                                style = MaterialTheme.typography.bodySmall.copy(
                                    fontSize = 13.sp,
                                    lineHeight = 18.sp,
                                    textAlign = TextAlign.Center,
                                ),
                            )
                        }
                    }
                    HarnessText(
                        text = "Harness 可以读取、编辑和运行这些文件夹中的文件。即使模型未发出请求，文件夹设置也可能触发代码自动运行。请仅在你信任列出的每个文件夹时继续。",
                        modifier = Modifier.fillMaxWidth(),
                        color = colors.TextSecondary,
                        style = MaterialTheme.typography.bodySmall.copy(
                            fontSize = 13.sp,
                            lineHeight = 20.sp,
                            textAlign = TextAlign.Center,
                        ),
                    )
                    Spacer(Modifier.height(4.dp))
                    TrustPillButton(
                        text = "信任文件夹",
                        primary = true,
                        onClick = onConfirm,
                        modifier = Modifier.fillMaxWidth().focusRequester(confirmFocus),
                        testTag = "local-project-trust-confirm",
                    )
                    TrustPillButton(
                        text = "取消",
                        primary = false,
                        onClick = onDismiss,
                        modifier = Modifier.fillMaxWidth(),
                        testTag = "local-project-trust-cancel",
                    )
                }
                HarnessIconButton(
                    contentDescription = "关闭对话框",
                    onClick = onDismiss,
                    state = HarnessButtonState(),
                    modifier = Modifier.align(Alignment.TopEnd).padding(top = 12.dp, end = 12.dp).size(32.dp),
                    testTag = "local-project-trust-dismiss",
                    size = HarnessControlSize.Compact,
                ) {
                    HarnessIcon(HarnessIconName.Close, size = 14.dp, tint = colors.TextSecondary)
                }
            }
        }
    }
}

@Composable
public fun LocalProjectRemoveDialog(
    project: LocalProject,
    busy: Boolean = false,
    onDismiss: () -> Unit,
    onConfirm: () -> Unit,
) {
    val colors = HarnessTokens.Colors
    val cancelFocus = remember { FocusRequester() }
    LaunchedEffect(project.id) { cancelFocus.requestFocus() }
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Surface(
            modifier = Modifier.padding(16.dp).widthIn(max = 420.dp).fillMaxWidth()
                .semantics { testTag = "local-project-remove-dialog" }
                .onPreviewKeyEvent { event ->
                    if (event.key == Key.Escape && event.type == KeyEventType.KeyDown) {
                        onDismiss()
                        true
                    } else false
                },
            shape = RoundedCornerShape(20.dp),
            color = colors.SurfaceElevated,
            contentColor = colors.Text,
            border = BorderStroke(0.5.dp, colors.Border),
            shadowElevation = 20.dp,
        ) {
            Box(Modifier.fillMaxWidth()) {
                Column(
                    modifier = Modifier.fillMaxWidth().padding(20.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    HarnessText(
                        text = "移除 ${project.name}？",
                        modifier = Modifier.fillMaxWidth().padding(end = 32.dp),
                        color = colors.Text,
                        style = MaterialTheme.typography.titleLarge.copy(
                            fontSize = 18.sp,
                            lineHeight = 24.sp,
                            fontWeight = FontWeight.Medium,
                        ),
                    )
                    HarnessText(
                        text = "这只会从应用中移除该项目。你电脑上的文件和现有聊天不会被删除。",
                        color = colors.TextSecondary,
                        style = MaterialTheme.typography.bodySmall.copy(fontSize = 13.sp, lineHeight = 20.sp),
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp, Alignment.End),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        ProjectDialogActionButton(
                            text = "取消",
                            onClick = onDismiss,
                            enabled = !busy,
                            style = ProjectDialogButtonStyle.Ghost,
                            testTag = "local-project-remove-cancel",
                            modifier = Modifier.focusRequester(cancelFocus),
                        )
                        ProjectDialogActionButton(
                            text = "移除项目",
                            onClick = onConfirm,
                            enabled = !busy,
                            style = ProjectDialogButtonStyle.DangerSoft,
                            testTag = "local-project-remove-confirm",
                        )
                    }
                }
                HarnessIconButton(
                    contentDescription = "关闭对话框",
                    onClick = onDismiss,
                    state = HarnessButtonState(enabled = !busy),
                    modifier = Modifier.align(Alignment.TopEnd).padding(top = 16.dp, end = 16.dp).size(24.dp),
                    testTag = "local-project-remove-dismiss",
                    size = HarnessControlSize.Compact,
                ) {
                    HarnessIcon(HarnessIconName.Close, size = 14.dp, tint = colors.TextSecondary)
                }
            }
        }
    }
}

@Composable
private fun ProjectDeviceSelector(
    expanded: Boolean,
    enabled: Boolean,
    remoteHostNames: List<String>,
    onExpandedChange: (Boolean) -> Unit,
    onAddRemoteHost: (() -> Unit)?,
) {
    val colors = HarnessTokens.Colors
    Box {
        Row(
            modifier = Modifier.clip(RoundedCornerShape(6.dp))
                .clickable(enabled = enabled, role = Role.Button, onClick = { onExpandedChange(!expanded) })
                .semantics {
                    testTag = "local-project-device-selector"
                    contentDescription = "项目所在设备"
                }
                .padding(horizontal = 4.dp, vertical = 2.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            HarnessText(
                "在",
                color = colors.TextSecondary,
                style = MaterialTheme.typography.bodySmall.copy(fontSize = 13.sp, lineHeight = 19.sp),
            )
            HarnessText(
                "此电脑",
                color = colors.Text,
                style = MaterialTheme.typography.bodySmall.copy(
                    fontSize = 13.sp,
                    lineHeight = 19.sp,
                    fontWeight = FontWeight.Medium,
                ),
            )
            HarnessText(
                "上添加文件夹",
                color = colors.TextSecondary,
                style = MaterialTheme.typography.bodySmall.copy(fontSize = 13.sp, lineHeight = 19.sp),
            )
            Spacer(Modifier.width(4.dp))
            HarnessIcon(HarnessIconName.ChevronDown, size = 13.dp, tint = colors.TextSecondary)
        }
        if (expanded) {
            val positionProvider = remember {
                object : PopupPositionProvider {
                    override fun calculatePosition(
                        anchorBounds: IntRect,
                        windowSize: IntSize,
                        layoutDirection: LayoutDirection,
                        popupContentSize: IntSize,
                    ): IntOffset = harnessPopoverPosition(
                        anchor = anchorBounds,
                        window = windowSize,
                        popup = popupContentSize,
                        side = HarnessPopoverSide.Bottom,
                        sideOffset = 6,
                        layoutDirection = layoutDirection,
                    )
                }
            }
            Popup(
                popupPositionProvider = positionProvider,
                onDismissRequest = { onExpandedChange(false) },
                properties = PopupProperties(focusable = true),
            ) {
                Surface(
                    modifier = Modifier.width(200.dp)
                        .semantics { testTag = "local-project-device-menu" }
                        .onPreviewKeyEvent { event ->
                            if (event.key == Key.Escape && event.type == KeyEventType.KeyDown) {
                                onExpandedChange(false)
                                true
                            } else false
                        },
                    shape = RoundedCornerShape(16.dp),
                    color = colors.SurfaceElevated,
                    contentColor = colors.Text,
                    border = BorderStroke(0.5.dp, colors.Border),
                    shadowElevation = 12.dp,
                ) {
                    Column(Modifier.fillMaxWidth().padding(4.dp)) {
                        ProjectDeviceMenuItem(
                            text = "此电脑",
                            leadingIcon = HarnessIconName.Host,
                            selected = true,
                            enabled = true,
                            testTag = "local-project-device-local",
                            onClick = { onExpandedChange(false) },
                        )
                        Box(
                            modifier = Modifier.fillMaxWidth().height(27.dp).padding(horizontal = 8.dp),
                            contentAlignment = Alignment.CenterStart,
                        ) {
                            HarnessText(
                                text = "远程设备",
                                modifier = Modifier.semantics { testTag = "local-project-device-remote-section" },
                                color = colors.TextMuted,
                                style = MaterialTheme.typography.bodySmall.copy(fontSize = 13.sp, lineHeight = 18.sp),
                                maxLines = 1,
                            )
                        }
                        if (remoteHostNames.isEmpty()) {
                            Box(
                                modifier = Modifier.fillMaxWidth().height(28.dp).padding(horizontal = 8.dp),
                                contentAlignment = Alignment.CenterStart,
                            ) {
                                HarnessText(
                                    text = "未连接任何远程主机",
                                    modifier = Modifier.semantics { testTag = "local-project-device-remote-empty" },
                                    color = colors.TextMuted,
                                    style = MaterialTheme.typography.bodySmall.copy(fontSize = 13.sp, lineHeight = 18.sp),
                                    maxLines = 1,
                                )
                            }
                        } else {
                            remoteHostNames.forEachIndexed { index, hostName ->
                                ProjectDeviceMenuItem(
                                    text = hostName,
                                    leadingIcon = HarnessIconName.Host,
                                    selected = false,
                                    enabled = false,
                                    testTag = "local-project-device-remote-$index",
                                    onClick = {},
                                )
                            }
                        }
                        ProjectDeviceMenuItem(
                            text = "添加远程主机",
                            leadingIcon = HarnessIconName.Plus,
                            selected = false,
                            enabled = onAddRemoteHost != null,
                            testTag = "local-project-device-add-remote",
                            onClick = { onAddRemoteHost?.invoke() },
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ProjectDeviceMenuItem(
    text: String,
    leadingIcon: HarnessIconName,
    selected: Boolean,
    enabled: Boolean,
    testTag: String,
    onClick: () -> Unit,
) {
    val interactions = remember { MutableInteractionSource() }
    val hovered by interactions.collectIsHoveredAsState()
    val colors = HarnessTokens.Colors
    val shape = RoundedCornerShape(12.dp)
    Row(
        modifier = Modifier.fillMaxWidth().height(29.dp).clip(shape)
            .background(if (hovered && enabled) colors.HoverBackground else Color.Transparent)
            .clickable(interactionSource = interactions, indication = null, enabled = enabled, role = Role.Button, onClick = onClick)
            .semantics { this.testTag = testTag }
            .padding(horizontal = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        HarnessIcon(
            leadingIcon,
            size = 16.dp,
            tint = if (enabled) colors.TextSecondary else colors.TextDisabled,
        )
        HarnessText(
            text = text,
            modifier = Modifier.weight(1f),
            color = if (enabled) colors.Text else colors.TextMuted,
            style = MaterialTheme.typography.bodySmall.copy(fontSize = 13.sp, lineHeight = 18.sp),
            maxLines = 1,
        )
        if (selected) {
            HarnessIcon(HarnessIconName.Check, size = 16.dp, tint = colors.Text)
        }
    }
}

@Composable
private fun ProjectSourceAddPillButton(enabled: Boolean, onClick: () -> Unit) {
    val interactions = remember { MutableInteractionSource() }
    val hovered by interactions.collectIsHoveredAsState()
    val focused by interactions.collectIsFocusedAsState()
    val colors = HarnessTokens.Colors
    val shape = RoundedCornerShape(50)
    val bg = when {
        !enabled -> colors.Text.copy(alpha = 0.04f)
        hovered -> colors.Text.copy(alpha = 0.12f)
        else -> colors.Text.copy(alpha = 0.06f)
    }
    Row(
        modifier = Modifier.height(26.dp).clip(shape).background(bg)
            .border(1.dp, if (focused) colors.BorderFocused else Color.Transparent, shape)
            .clickable(interactionSource = interactions, indication = null, enabled = enabled, role = Role.Button, onClick = onClick)
            .semantics { testTag = "local-project-add-folder" }
            .padding(horizontal = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        HarnessIcon(
            HarnessIconName.FolderAdd,
            size = 14.dp,
            tint = if (enabled) colors.Text else colors.TextDisabled,
        )
        HarnessText(
            text = "添加",
            color = if (enabled) colors.Text else colors.TextDisabled,
            style = MaterialTheme.typography.bodySmall.copy(fontSize = 13.sp, lineHeight = 18.sp),
            maxLines = 1,
        )
    }
}

@Composable
private fun ProjectSourceAddRow(enabled: Boolean, onClick: () -> Unit) {
    val interactions = remember { MutableInteractionSource() }
    val hovered by interactions.collectIsHoveredAsState()
    val colors = HarnessTokens.Colors
    Row(
        modifier = Modifier.fillMaxWidth().height(48.dp)
            .background(if (hovered && enabled) colors.HoverBackground else Color.Transparent)
            .clickable(interactionSource = interactions, indication = null, enabled = enabled, role = Role.Button, onClick = onClick)
            .semantics { testTag = "local-project-add-folder" }
            .padding(horizontal = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        HarnessIcon(
            HarnessIconName.FolderAdd,
            size = 16.dp,
            tint = if (enabled) colors.TextSecondary else colors.TextDisabled,
        )
        HarnessText(
            text = "添加文件夹",
            color = if (enabled) colors.Text else colors.TextDisabled,
            style = MaterialTheme.typography.bodySmall.copy(fontSize = 13.sp, lineHeight = 18.sp),
            maxLines = 1,
        )
    }
}

@Composable
private fun ProjectSourceFolderRow(
    path: String,
    index: Int,
    isPrimary: Boolean,
    showPrimaryControls: Boolean,
    enabled: Boolean,
    onSetPrimary: () -> Unit,
    onRemove: () -> Unit,
) {
    val colors = HarnessTokens.Colors
    val interaction = remember { MutableInteractionSource() }
    val hovered by interaction.collectIsHoveredAsState()
    var focused by remember { mutableStateOf(false) }
    val displayName = folderDisplayName(path)
    Row(
        modifier = Modifier.fillMaxWidth().height(48.dp)
            .onFocusChanged { focused = it.hasFocus }.focusGroup().hoverable(interaction)
            .background(if (hovered) colors.HoverBackground else Color.Transparent)
            .semantics(mergeDescendants = true) {
                testTag = "local-project-source-row-$index"
                stateDescription = path
            }
            .padding(horizontal = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        HarnessIcon(HarnessIconName.Folder, size = 16.dp, tint = colors.TextMuted)
        HarnessText(
            text = displayName,
            modifier = Modifier.weight(1f),
            color = if (enabled) colors.Text else colors.TextDisabled,
            style = MaterialTheme.typography.bodySmall.copy(fontSize = 13.sp, lineHeight = 19.sp),
            maxLines = 1,
        )
        if (showPrimaryControls) {
            if (isPrimary) {
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = colors.Text.copy(alpha = 0.08f),
                    modifier = Modifier.semantics { testTag = "local-project-source-primary" },
                ) {
                    HarnessText(
                        text = "主要",
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                        color = colors.TextSecondary,
                        style = MaterialTheme.typography.labelSmall.copy(fontSize = 12.sp, lineHeight = 16.sp),
                        maxLines = 1,
                    )
                }
            } else {
                val btnInteractions = remember { MutableInteractionSource() }
                val btnHovered by btnInteractions.collectIsHoveredAsState()
                val visible = hovered || focused || btnHovered
                Box(
                    modifier = Modifier.height(28.dp).alpha(if (visible) 1f else 0f)
                        .clip(RoundedCornerShape(10.dp))
                        .background(colors.Text.copy(alpha = if (btnHovered) 0.14f else 0.08f))
                        .clickable(
                            interactionSource = btnInteractions,
                            indication = null,
                            enabled = enabled,
                            role = Role.Button,
                            onClick = onSetPrimary,
                        )
                        .semantics {
                            testTag = "local-project-source-set-primary-$index"
                            contentDescription = "将 $displayName 设为主要"
                        }
                        .padding(horizontal = 8.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    HarnessText(
                        text = "设为主要",
                        color = colors.Text,
                        style = MaterialTheme.typography.bodySmall.copy(fontSize = 13.sp, lineHeight = 18.sp),
                        maxLines = 1,
                    )
                }
            }
        }
        HarnessIconButton(
            contentDescription = "移除 $displayName",
            onClick = onRemove,
            state = HarnessButtonState(enabled = enabled),
            modifier = Modifier.size(24.dp),
            testTag = "local-project-source-remove-$index",
            size = HarnessControlSize.Compact,
        ) {
            HarnessIcon(HarnessIconName.Close, size = 13.dp, tint = colors.TextMuted)
        }
    }
}

@Composable
private fun TrustPillButton(
    text: String,
    primary: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    testTag: String,
) {
    val interactions = remember { MutableInteractionSource() }
    val hovered by interactions.collectIsHoveredAsState()
    val focused by interactions.collectIsFocusedAsState()
    val colors = HarnessTokens.Colors
    val shape = RoundedCornerShape(50)
    val bg = if (primary) {
        if (hovered) colors.TextSecondary else colors.Text
    } else {
        if (hovered) colors.HoverBackground else Color.Transparent
    }
    val fg = if (primary) colors.SurfaceCanvas else colors.Text
    val borderColor = when {
        focused -> colors.BorderFocused
        primary -> Color.Transparent
        else -> colors.Border
    }
    Box(
        modifier = modifier.height(36.dp).clip(shape).background(bg)
            .border(1.dp, borderColor, shape)
            .clickable(interactionSource = interactions, indication = null, role = Role.Button, onClick = onClick)
            .semantics { this.testTag = testTag }
            .padding(horizontal = 20.dp),
        contentAlignment = Alignment.Center,
    ) {
        HarnessText(
            text = text,
            color = fg,
            style = MaterialTheme.typography.bodyMedium.copy(
                fontSize = 14.sp,
                lineHeight = 18.sp,
                fontWeight = FontWeight.Medium,
            ),
            maxLines = 1,
        )
    }
}

@Composable
private fun ProjectDialogField(
    value: String,
    onValueChange: (String) -> Unit,
    placeholder: String,
    contentDescription: String,
    testTag: String,
    enabled: Boolean,
    isError: Boolean = false,
    errorMessage: String? = null,
    focusRequester: FocusRequester? = null,
    leadingIcon: HarnessIconName? = null,
) {
    val colors = HarnessTokens.Colors
    val interactionSource = remember { MutableInteractionSource() }
    val focused by interactionSource.collectIsFocusedAsState()
    val shape = RoundedCornerShape(10.dp)
    val borderColor = when {
        !enabled -> colors.Border
        isError -> colors.Danger
        focused -> colors.BorderFocused
        else -> colors.Border
    }
    Row(
        modifier = Modifier.fillMaxWidth().height(40.dp).clip(shape)
            .background(colors.Surface)
            .border(1.dp, borderColor, shape),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (leadingIcon != null) {
            Box(Modifier.width(40.dp).fillMaxHeight(), contentAlignment = Alignment.Center) {
                HarnessIcon(leadingIcon, size = 16.dp, tint = if (enabled) colors.TextMuted else colors.TextDisabled)
            }
            Box(Modifier.width(1.dp).fillMaxHeight().background(colors.BorderSubtle))
        }
        val fieldModifier = Modifier.weight(1f).fillMaxHeight()
            .then(if (focusRequester != null) Modifier.focusRequester(focusRequester) else Modifier)
            .semantics {
                this.testTag = testTag
                this.contentDescription = contentDescription
                if (isError) error(errorMessage ?: contentDescription)
            }
            .padding(horizontal = 10.dp)
        BasicTextField(
            value = value,
            onValueChange = onValueChange,
            enabled = enabled,
            singleLine = true,
            maxLines = 1,
            interactionSource = interactionSource,
            textStyle = MaterialTheme.typography.bodyMedium.copy(
                fontSize = 13.sp,
                lineHeight = 19.sp,
                color = if (enabled) colors.Text else colors.TextDisabled,
            ),
            cursorBrush = SolidColor(if (isError) colors.Danger else colors.Accent),
            modifier = fieldModifier,
            decorationBox = { innerTextField ->
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.CenterStart) {
                    if (value.isEmpty()) {
                        HarnessText(
                            text = placeholder,
                            modifier = Modifier.clearAndSetSemantics {},
                            color = colors.TextMuted,
                            style = MaterialTheme.typography.bodyMedium.copy(fontSize = 13.sp, lineHeight = 19.sp),
                            maxLines = 1,
                        )
                    }
                    innerTextField()
                }
            },
        )
    }
}

private enum class ProjectDialogButtonStyle { Primary, Ghost, DangerSoft }

@Composable
private fun ProjectDialogActionButton(
    text: String,
    onClick: () -> Unit,
    enabled: Boolean,
    style: ProjectDialogButtonStyle,
    testTag: String,
    modifier: Modifier = Modifier,
) {
    val interactions = remember { MutableInteractionSource() }
    val hovered by interactions.collectIsHoveredAsState()
    val focused by interactions.collectIsFocusedAsState()
    val colors = HarnessTokens.Colors
    val shape = RoundedCornerShape(10.dp)
    val background = when (style) {
        ProjectDialogButtonStyle.Primary -> when {
            !enabled -> colors.SurfaceSecondary
            hovered -> colors.TextSecondary
            else -> colors.Text
        }
        ProjectDialogButtonStyle.Ghost -> if (hovered && enabled) colors.HoverBackground else Color.Transparent
        ProjectDialogButtonStyle.DangerSoft -> when {
            !enabled -> colors.Danger.copy(alpha = 0.08f)
            hovered -> colors.Danger.copy(alpha = 0.24f)
            else -> colors.Danger.copy(alpha = 0.16f)
        }
    }
    val foreground = when (style) {
        ProjectDialogButtonStyle.Primary -> if (enabled) colors.SurfaceCanvas else colors.TextDisabled
        ProjectDialogButtonStyle.Ghost -> if (enabled) colors.TextMuted else colors.TextDisabled
        ProjectDialogButtonStyle.DangerSoft -> if (enabled) colors.Danger else colors.Danger.copy(alpha = 0.45f)
    }
    Row(
        modifier = modifier.height(32.dp).clip(shape).background(background)
            .border(1.dp, if (focused) colors.BorderFocused else Color.Transparent, shape)
            .clickable(interactionSource = interactions, indication = null, enabled = enabled, role = Role.Button, onClick = onClick)
            .semantics { this.testTag = testTag }
            .padding(horizontal = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center,
    ) {
        HarnessText(
            text = text,
            color = foreground,
            style = MaterialTheme.typography.bodyMedium.copy(
                fontSize = 14.sp,
                lineHeight = 18.sp,
                fontWeight = FontWeight.Medium,
            ),
            maxLines = 1,
        )
    }
}

@Composable
private fun ProjectsLoadingSkeleton(compact: Boolean) {
    val shimmerColor = HarnessTokens.Colors.TextMuted.copy(alpha = 0.10f)
    val rowWidths = remember {
        listOf(
            0.76f to 0.80f,
            0.58f to 0.68f,
            0.86f to 0.90f,
            0.64f to 0.74f,
        )
    }
    Column(
        Modifier.fillMaxWidth().semantics {
            testTag = "local-project-status-loading"
            stateDescription = LocalProjectsPhase.Loading.name
            contentDescription = "正在加载项目"
        },
    ) {
        rowWidths.forEach { (nameFraction, updatedFraction) ->
            Row(
                Modifier.fillMaxWidth().height(70.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                Box(Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
                    Box(
                        Modifier.widthIn(max = 256.dp).fillMaxWidth(nameFraction)
                            .height(14.dp)
                            .clip(RoundedCornerShape(6.dp))
                            .background(shimmerColor),
                    )
                }
                if (!compact) {
                    Box(Modifier.width(64.dp), contentAlignment = Alignment.CenterStart) {
                        Box(
                            Modifier.fillMaxWidth(updatedFraction)
                                .height(12.dp)
                                .clip(RoundedCornerShape(6.dp))
                                .background(shimmerColor),
                        )
                    }
                }
                Spacer(Modifier.width(if (compact) 36.dp else 128.dp))
            }
            HorizontalDivider(color = HarnessTokens.Colors.BorderSubtle)
        }
    }
}

@Composable
private fun ProjectStatusRetryButton(text: String, onClick: () -> Unit) {
    val interactions = remember { MutableInteractionSource() }
    val hovered by interactions.collectIsHoveredAsState()
    val focused by interactions.collectIsFocusedAsState()
    val colors = HarnessTokens.Colors
    val shape = RoundedCornerShape(50)
    val background = if (hovered) colors.Text.copy(alpha = 0.10f) else colors.Text.copy(alpha = 0.05f)
    Row(
        modifier = Modifier
            .defaultMinSize(minHeight = 30.dp)
            .clip(shape)
            .background(background)
            .border(1.dp, if (focused) colors.BorderFocused else Color.Transparent, shape)
            .clickable(interactionSource = interactions, indication = null, role = Role.Button, onClick = onClick)
            .semantics { testTag = "local-project-status-retry" }
            .padding(horizontal = 12.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center,
    ) {
        HarnessText(
            text = text,
            color = colors.Text,
            style = MaterialTheme.typography.bodyMedium.copy(
                fontSize = 14.sp,
                lineHeight = 18.sp,
                fontWeight = FontWeight.Medium,
            ),
            maxLines = 1,
        )
    }
}

@Composable
public fun LocalProjectStatus(state: LocalProjectsState, onRefresh: (() -> Unit)? = null) {
    val label = when (state.phase) {
        LocalProjectsPhase.Empty, LocalProjectsPhase.Ready -> null
        LocalProjectsPhase.Unbound -> "Host 未连接"
        LocalProjectsPhase.Loading -> "正在加载项目"
        LocalProjectsPhase.Error -> "无法加载项目"
        LocalProjectsPhase.Unavailable -> "本机项目服务不可用"
        LocalProjectsPhase.Unsupported -> "本机项目文件版本不支持"
        LocalProjectsPhase.AccessDenied -> "没有权限读取本机项目"
    }
    val hasError = state.failure != null || state.mutationFailure != null || state.durabilityWarning != null ||
        state.phase in listOf(
            LocalProjectsPhase.Error,
            LocalProjectsPhase.Unavailable,
            LocalProjectsPhase.Unsupported,
            LocalProjectsPhase.AccessDenied,
        )
    if (label == null && !hasError) return
    val showRetry = onRefresh != null && state.canRefresh && state.phase in listOf(
        LocalProjectsPhase.Error,
        LocalProjectsPhase.Unavailable,
        LocalProjectsPhase.Unsupported,
        LocalProjectsPhase.AccessDenied,
    )
    val colors = HarnessTokens.Colors
    Box(
        Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 24.dp),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            Modifier.widthIn(max = 576.dp).fillMaxWidth(),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                if (label != null) {
                    HarnessText(
                        label,
                        Modifier.semantics {
                            testTag = "local-project-status-${state.phase.name.lowercase()}"
                            stateDescription = state.phase.name
                        },
                        style = MaterialTheme.typography.titleMedium.copy(
                            fontSize = 18.sp,
                            lineHeight = 24.sp,
                            fontWeight = FontWeight.Medium,
                            textAlign = TextAlign.Center,
                        ),
                        color = if (state.phase == LocalProjectsPhase.Loading) colors.TextMuted else colors.Text,
                    )
                }
                state.failure?.let {
                    HarnessText(
                        it.message(),
                        testModifier("local-project-load-error"),
                        style = MaterialTheme.typography.bodyMedium.copy(
                            fontSize = 14.sp,
                            lineHeight = 20.sp,
                            textAlign = TextAlign.Center,
                        ),
                        color = colors.TextMuted,
                    )
                }
                state.mutationFailure?.let {
                    HarnessText(
                        it.message(),
                        testModifier("local-project-mutation-error"),
                        style = MaterialTheme.typography.bodyMedium.copy(
                            fontSize = 14.sp,
                            lineHeight = 20.sp,
                            textAlign = TextAlign.Center,
                        ),
                        color = colors.TextMuted,
                    )
                }
                state.durabilityWarning?.let {
                    HarnessText(
                        it,
                        style = MaterialTheme.typography.bodyMedium.copy(
                            fontSize = 14.sp,
                            lineHeight = 20.sp,
                            textAlign = TextAlign.Center,
                        ),
                        color = colors.TextMuted,
                    )
                }
            }
            if (showRetry) {
                ProjectStatusRetryButton("重试", onRefresh)
            }
        }
    }
}

private fun testModifier(tag: String): Modifier = Modifier.semantics { testTag = tag }
