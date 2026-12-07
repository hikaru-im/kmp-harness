package im.hikaru.harness.client.scheduling

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.disabled
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.DpOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import im.hikaru.harness.ui.foundation.*

/**
 * Codex-aligned Scheduled Tasks sidebar navigator.
 * Header (`定时任务` + filter dropdown + search toggle) stays fixed while the task list scrolls independently.
 */
@Composable
public fun ScheduledManagementNavigator(
    state: ScheduledManagementState,
    query: String,
    onQueryChange: (String) -> Unit,
    onNew: () -> Unit,
    onSelect: (String) -> Unit,
    onRetry: () -> Unit,
    calendar: ScheduleCalendar? = null,
    nowEpochMillis: Long = 0,
    statusFilter: ScheduledTaskStatus? = null,
    onStatusFilterChange: ((ScheduledTaskStatus?) -> Unit)? = null,
    sort: ScheduledTaskSort = ScheduledTaskSort.Automatic,
    onSortChange: ((ScheduledTaskSort) -> Unit)? = null,
    onTogglePause: ((String, Boolean) -> Unit)? = null,
    onRunNow: ((String) -> Unit)? = null,
    onEdit: ((String) -> Unit)? = null,
    onDeleteRequest: ((String) -> Unit)? = null,
) {
    val colors = HarnessTokens.Colors
    val latestState by rememberUpdatedState(state)
    fun current(): Boolean = latestState.scope == state.scope && latestState.context == state.context &&
        latestState.connected == state.connected && latestState.phase == state.phase &&
        latestState.draft == state.draft && latestState.mutation == state.mutation

    var searchOpen by remember(state.scope) { mutableStateOf(query.isNotBlank()) }
    var filterOpen by remember(state.scope) { mutableStateOf(false) }
    var hideAllStatuses by remember(state.scope) { mutableStateOf(false) }
    var activeExpanded by remember(state.scope) { mutableStateOf(true) }
    var pausedExpanded by remember(state.scope) { mutableStateOf(true) }

    LaunchedEffect(statusFilter) {
        if (statusFilter != null) hideAllStatuses = false
    }

    val showActive = !hideAllStatuses && (statusFilter == null || statusFilter == ScheduledTaskStatus.Active)
    val showPaused = !hideAllStatuses && (statusFilter == null || statusFilter == ScheduledTaskStatus.Paused)
    val filterActive = hideAllStatuses || statusFilter != null || sort != ScheduledTaskSort.Automatic

    val ready = state.connected && state.phase == ScheduledLoadPhase.Ready
    val selectable = ready && state.draft == null && state.mutation == null

    Column(
        Modifier.fillMaxSize()
            .padding(horizontal = HarnessTokens.Spacing.Two, vertical = HarnessTokens.Spacing.Three)
            .semantics { testTag = "scheduled-management-navigator" },
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Column(
            Modifier.fillMaxWidth().semantics { testTag = "scheduled-navigator-header" },
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(
                Modifier.fillMaxWidth().padding(horizontal = HarnessTokens.Spacing.Two),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                HarnessText(
                    "定时任务",
                    Modifier.weight(1f),
                    style = MaterialTheme.typography.titleMedium.copy(
                        fontSize = 18.sp,
                        lineHeight = 24.sp,
                        fontWeight = FontWeight.SemiBold,
                    ),
                    maxLines = 1,
                )
                if (onStatusFilterChange != null || onSortChange != null) {
                    Box {
                        CodexHeaderIconButton(
                            icon = HarnessIconName.Filter,
                            description = "筛选任务",
                            active = filterActive,
                            testTag = "scheduled-toggle-filter",
                            onClick = { if (current()) filterOpen = !filterOpen },
                        )
                        DropdownMenu(
                            expanded = filterOpen,
                            onDismissRequest = { filterOpen = false },
                            offset = DpOffset(0.dp, 4.dp),
                            shape = RoundedCornerShape(16.dp),
                            containerColor = colors.SurfaceElevated,
                            border = BorderStroke(1.dp, colors.Border),
                            shadowElevation = 10.dp,
                            modifier = Modifier.width(220.dp),
                        ) {
                            Column(
                                Modifier.fillMaxWidth().padding(horizontal = 4.dp, vertical = 2.dp),
                                verticalArrangement = Arrangement.spacedBy(1.dp),
                            ) {
                                if (onStatusFilterChange != null) {
                                    Column(
                                        Modifier.fillMaxWidth().semantics { testTag = "scheduled-status-filter" },
                                        verticalArrangement = Arrangement.spacedBy(1.dp),
                                    ) {
                                        HarnessText(
                                            "状态",
                                            Modifier.padding(horizontal = 8.dp, vertical = 5.dp),
                                            color = colors.TextMuted,
                                            style = MaterialTheme.typography.labelMedium.copy(fontSize = 12.sp),
                                            maxLines = 1,
                                        )
                                        CodexFilterCheckItem(
                                            label = "已开启",
                                            checked = showActive,
                                            testTag = "scheduled-filter-active",
                                            onClick = {
                                                if (!current()) return@CodexFilterCheckItem
                                                val nextActive = !showActive
                                                when {
                                                    nextActive && showPaused -> {
                                                        hideAllStatuses = false
                                                        onStatusFilterChange(null)
                                                    }
                                                    nextActive && !showPaused -> {
                                                        hideAllStatuses = false
                                                        onStatusFilterChange(ScheduledTaskStatus.Active)
                                                    }
                                                    !nextActive && showPaused -> {
                                                        hideAllStatuses = false
                                                        onStatusFilterChange(ScheduledTaskStatus.Paused)
                                                    }
                                                    else -> {
                                                        hideAllStatuses = true
                                                        onStatusFilterChange(null)
                                                    }
                                                }
                                            },
                                        )
                                        CodexFilterCheckItem(
                                            label = "已暂停",
                                            checked = showPaused,
                                            testTag = "scheduled-filter-paused",
                                            onClick = {
                                                if (!current()) return@CodexFilterCheckItem
                                                val nextPaused = !showPaused
                                                when {
                                                    showActive && nextPaused -> {
                                                        hideAllStatuses = false
                                                        onStatusFilterChange(null)
                                                    }
                                                    showActive && !nextPaused -> {
                                                        hideAllStatuses = false
                                                        onStatusFilterChange(ScheduledTaskStatus.Active)
                                                    }
                                                    !showActive && nextPaused -> {
                                                        hideAllStatuses = false
                                                        onStatusFilterChange(ScheduledTaskStatus.Paused)
                                                    }
                                                    else -> {
                                                        hideAllStatuses = true
                                                        onStatusFilterChange(null)
                                                    }
                                                }
                                            },
                                        )
                                    }
                                }
                                if (onSortChange != null) {
                                    if (onStatusFilterChange != null) {
                                        HorizontalDivider(
                                            Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                            thickness = 1.dp,
                                            color = colors.BorderSubtle,
                                        )
                                    }
                                    Column(
                                        Modifier.fillMaxWidth().semantics { testTag = "scheduled-sort" },
                                        verticalArrangement = Arrangement.spacedBy(1.dp),
                                    ) {
                                        HarnessText(
                                            "排序方式",
                                            Modifier.padding(horizontal = 8.dp, vertical = 5.dp),
                                            color = colors.TextMuted,
                                            style = MaterialTheme.typography.labelMedium.copy(fontSize = 12.sp),
                                            maxLines = 1,
                                        )
                                        CodexFilterCheckItem("默认", sort == ScheduledTaskSort.Automatic, "scheduled-sort-auto") {
                                            if (current()) { onSortChange(ScheduledTaskSort.Automatic); filterOpen = false }
                                        }
                                        CodexFilterCheckItem("下次运行", sort == ScheduledTaskSort.NextRun, "scheduled-sort-next") {
                                            if (current()) { onSortChange(ScheduledTaskSort.NextRun); filterOpen = false }
                                        }
                                        CodexFilterCheckItem("最近更新", sort == ScheduledTaskSort.Updated, "scheduled-sort-updated") {
                                            if (current()) { onSortChange(ScheduledTaskSort.Updated); filterOpen = false }
                                        }
                                        CodexFilterCheckItem("名称", sort == ScheduledTaskSort.Title, "scheduled-sort-title") {
                                            if (current()) { onSortChange(ScheduledTaskSort.Title); filterOpen = false }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
                CodexHeaderIconButton(
                    icon = HarnessIconName.Search,
                    description = "搜索定时任务",
                    active = searchOpen || query.isNotBlank(),
                    testTag = "scheduled-toggle-search",
                    onClick = {
                        if (!current()) return@CodexHeaderIconButton
                        if (searchOpen && query.isNotEmpty()) onQueryChange("")
                        searchOpen = !searchOpen
                    },
                )
            }

            if (searchOpen) {
                CodexPillSearchField(
                    value = query,
                    onValueChange = { if (current()) onQueryChange(it) },
                    placeholder = "搜索定时任务",
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 2.dp),
                    testTag = "scheduled-search",
                )
            }

            NavigatorNewTaskRow(
                enabled = state.canMutate && state.draft == null && state.context.targets.isNotEmpty(),
            ) { if (current() && selectable) onNew() }
        }

        val scroll = key(state.scope) { rememberScrollState() }
        Column(
            Modifier.weight(1f).fillMaxWidth().verticalScroll(scroll)
                .semantics { testTag = "scheduled-navigator-list" },
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            when {
                state.scope == null || state.phase == ScheduledLoadPhase.Unbound ->
                    HarnessText(
                        "尚未选择 Host。",
                        Modifier.padding(horizontal = HarnessTokens.Spacing.Two, vertical = 4.dp),
                        color = colors.TextMuted,
                        style = MaterialTheme.typography.bodySmall.copy(fontSize = 13.sp),
                    )
                !state.connected ->
                    HarnessText(
                        "Host 未连接",
                        Modifier.padding(horizontal = HarnessTokens.Spacing.Two, vertical = 4.dp),
                        color = colors.TextMuted,
                        style = MaterialTheme.typography.bodySmall.copy(fontSize = 13.sp),
                    )
                state.phase == ScheduledLoadPhase.Loading || state.phase == ScheduledLoadPhase.NotLoaded ->
                    HarnessText(
                        "正在读取…",
                        Modifier.padding(horizontal = HarnessTokens.Spacing.Two, vertical = 4.dp),
                        color = colors.TextMuted,
                        style = MaterialTheme.typography.bodySmall.copy(fontSize = 13.sp),
                    )
                state.phase == ScheduledLoadPhase.Error -> {
                    HarnessText(
                        state.loadError ?: "读取任务失败。",
                        Modifier.padding(horizontal = HarnessTokens.Spacing.Two, vertical = 4.dp),
                        color = colors.Danger,
                        style = MaterialTheme.typography.bodySmall.copy(fontSize = 13.sp),
                    )
                    HarnessButton(
                        "重试",
                        { if (current()) onRetry() },
                        enabled = state.connected && state.mutation == null,
                        variant = HarnessButtonVariant.Secondary,
                        testTag = "scheduled-retry",
                    )
                }
                ready -> {
                    val filtered = state.tasks
                        .filter { query.isBlank() || it.name.contains(query, ignoreCase = true) || it.prompt.contains(query, ignoreCase = true) }
                        .filter { task ->
                            when (task.status) {
                                ScheduledTaskStatus.Active -> showActive
                                ScheduledTaskStatus.Paused -> showPaused
                            }
                        }

                    if (filtered.isEmpty()) {
                        HarnessText(
                            text = if (state.tasks.isEmpty()) "暂无任何定时任务" else "没有匹配的任务",
                            modifier = Modifier.padding(horizontal = HarnessTokens.Spacing.Two, vertical = 4.dp)
                                .semantics { testTag = "scheduled-navigator-empty" },
                            color = colors.TextMuted,
                            style = MaterialTheme.typography.bodySmall.copy(fontSize = 13.sp, lineHeight = 19.sp),
                        )
                    } else if (sort == ScheduledTaskSort.Automatic) {
                        val activeTasks = filtered.filter { it.status == ScheduledTaskStatus.Active }
                        val pausedTasks = filtered.filter { it.status == ScheduledTaskStatus.Paused }
                        if (activeTasks.isNotEmpty()) {
                            CodexSectionHeader(
                                title = "已开启",
                                expanded = activeExpanded,
                                testTag = "scheduled-section-active",
                                onClick = { activeExpanded = !activeExpanded },
                            )
                            if (activeExpanded) {
                                activeTasks.forEach { task ->
                                    ScheduledNavigatorTaskRow(
                                        state = state,
                                        task = task,
                                        selectable = selectable,
                                        calendar = calendar,
                                        nowEpochMillis = nowEpochMillis,
                                        isCurrent = ::current,
                                        onSelect = onSelect,
                                        onTogglePause = onTogglePause,
                                        onRunNow = onRunNow,
                                        onEdit = onEdit,
                                        onDeleteRequest = onDeleteRequest,
                                    )
                                }
                            }
                        }
                        if (pausedTasks.isNotEmpty()) {
                            if (activeTasks.isNotEmpty()) Spacer(Modifier.height(6.dp))
                            CodexSectionHeader(
                                title = "已暂停",
                                expanded = pausedExpanded,
                                testTag = "scheduled-section-paused",
                                onClick = { pausedExpanded = !pausedExpanded },
                            )
                            if (pausedExpanded) {
                                pausedTasks.forEach { task ->
                                    ScheduledNavigatorTaskRow(
                                        state = state,
                                        task = task,
                                        selectable = selectable,
                                        calendar = calendar,
                                        nowEpochMillis = nowEpochMillis,
                                        isCurrent = ::current,
                                        onSelect = onSelect,
                                        onTogglePause = onTogglePause,
                                        onRunNow = onRunNow,
                                        onEdit = onEdit,
                                        onDeleteRequest = onDeleteRequest,
                                    )
                                }
                            }
                        }
                    } else {
                        val ordered = when (sort) {
                            ScheduledTaskSort.Automatic -> filtered
                            ScheduledTaskSort.NextRun -> {
                                val cursors = state.effective?.cursors.orEmpty()
                                filtered.sortedWith(Comparator { a, b ->
                                    val x = cursors.firstOrNull { it.taskId == a.id }?.nextNominalAt
                                    val y = cursors.firstOrNull { it.taskId == b.id }?.nextNominalAt
                                    when {
                                        x == null && y == null -> 0
                                        x == null -> 1
                                        y == null -> -1
                                        else -> x.compareTo(y)
                                    }
                                })
                            }
                            ScheduledTaskSort.Title -> filtered.sortedBy { it.name }
                            ScheduledTaskSort.Updated -> filtered.sortedWith(Comparator { a, b ->
                                val x = a.updatedAt
                                val y = b.updatedAt
                                when {
                                    x == null && y == null -> 0
                                    x == null -> 1
                                    y == null -> -1
                                    else -> y.compareTo(x)
                                }
                            })
                        }
                        ordered.forEach { task ->
                            ScheduledNavigatorTaskRow(
                                state = state,
                                task = task,
                                selectable = selectable,
                                calendar = calendar,
                                nowEpochMillis = nowEpochMillis,
                                isCurrent = ::current,
                                onSelect = onSelect,
                                onTogglePause = onTogglePause,
                                onRunNow = onRunNow,
                                onEdit = onEdit,
                                onDeleteRequest = onDeleteRequest,
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun CodexHeaderIconButton(
    icon: HarnessIconName,
    description: String,
    active: Boolean,
    testTag: String,
    onClick: () -> Unit,
) {
    val colors = HarnessTokens.Colors
    val interaction = remember { MutableInteractionSource() }
    val hovered by interaction.collectIsHoveredAsState()
    val bg = when {
        active -> colors.Accent.copy(alpha = 0.16f)
        hovered -> colors.HoverBackground
        else -> Color.Transparent
    }
    val tint = if (active) colors.Accent else colors.ChromeIcon
    Box(
        Modifier.size(28.dp)
            .clip(CircleShape)
            .background(bg)
            .hoverable(interaction)
            .clickable(interactionSource = interaction, indication = null, role = Role.Button, onClick = onClick)
            .semantics {
                this.testTag = testTag
                contentDescription = description
                if (active) selected = true
            },
        contentAlignment = Alignment.Center,
    ) {
        HarnessIcon(icon, tint = tint, size = 16.dp)
    }
}

@Composable
private fun CodexFilterCheckItem(
    label: String,
    checked: Boolean,
    testTag: String,
    onClick: () -> Unit,
) {
    val colors = HarnessTokens.Colors
    val interaction = remember { MutableInteractionSource() }
    val hovered by interaction.collectIsHoveredAsState()
    Row(
        Modifier.fillMaxWidth()
            .height(29.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(if (hovered) colors.HoverBackground else Color.Transparent)
            .hoverable(interaction)
            .clickable(interactionSource = interaction, indication = null, role = Role.Checkbox, onClick = onClick)
            .semantics {
                this.testTag = testTag
                selected = checked
            }
            .padding(horizontal = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        HarnessText(
            label,
            color = colors.Text,
            style = MaterialTheme.typography.bodySmall.copy(fontSize = 13.sp, lineHeight = 18.sp),
            maxLines = 1,
        )
        if (checked) {
            HarnessIcon(HarnessIconName.Check, tint = colors.Text, size = 15.dp)
        }
    }
}

@Composable
private fun CodexPillSearchField(
    value: String,
    onValueChange: (String) -> Unit,
    placeholder: String,
    modifier: Modifier = Modifier,
    testTag: String,
) {
    val colors = HarnessTokens.Colors
    Row(
        modifier = modifier
            .height(34.dp)
            .clip(RoundedCornerShape(9999.dp))
            .background(colors.Text.copy(alpha = 0.06f))
            .padding(horizontal = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        HarnessIcon(HarnessIconName.Search, tint = colors.TextMuted, size = 15.dp)
        Box(Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
            if (value.isEmpty()) {
                HarnessText(
                    placeholder,
                    color = colors.TextMuted,
                    style = MaterialTheme.typography.bodySmall.copy(fontSize = 13.sp, lineHeight = 18.sp),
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
                cursorBrush = SolidColor(colors.Text),
                modifier = Modifier.fillMaxWidth().semantics {
                    this.testTag = testTag
                    contentDescription = placeholder
                },
            )
        }
        if (value.isNotEmpty()) {
            Box(
                Modifier.size(18.dp)
                    .clip(CircleShape)
                    .clickable(role = Role.Button) { onValueChange("") }
                    .semantics {
                        this.testTag = "$testTag-clear"
                        contentDescription = "清除搜索"
                    },
                contentAlignment = Alignment.Center,
            ) {
                HarnessIcon(HarnessIconName.CloseCircleFilled, tint = colors.TextMuted, size = 15.dp)
            }
        }
    }
}

@Composable
private fun CodexSectionHeader(
    title: String,
    expanded: Boolean,
    testTag: String,
    onClick: () -> Unit,
) {
    val colors = HarnessTokens.Colors
    val interaction = remember { MutableInteractionSource() }
    val hovered by interaction.collectIsHoveredAsState()
    Row(
        Modifier.fillMaxWidth()
            .height(26.dp)
            .clip(RoundedCornerShape(8.dp))
            .hoverable(interaction)
            .clickable(interactionSource = interaction, indication = null, role = Role.Button, onClick = onClick)
            .semantics { this.testTag = testTag }
            .padding(horizontal = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        HarnessText(
            title,
            color = colors.TextMuted,
            style = MaterialTheme.typography.labelMedium.copy(
                fontSize = 13.sp,
                lineHeight = 19.sp,
                fontWeight = FontWeight.Medium,
            ),
            maxLines = 1,
        )
        HarnessIcon(
            name = if (expanded) HarnessIconName.ChevronDown else HarnessIconName.ChevronRight,
            modifier = Modifier.alpha(if (hovered || !expanded) 0.8f else 0f),
            tint = colors.TextMuted,
            size = 13.dp,
        )
    }
}

@Composable
private fun ScheduledNavigatorTaskRow(
    state: ScheduledManagementState,
    task: ScheduledTask,
    selectable: Boolean,
    calendar: ScheduleCalendar?,
    nowEpochMillis: Long,
    isCurrent: () -> Boolean,
    onSelect: (String) -> Unit,
    onTogglePause: ((String, Boolean) -> Unit)?,
    onRunNow: ((String) -> Unit)?,
    onEdit: ((String) -> Unit)?,
    onDeleteRequest: ((String) -> Unit)?,
) {
    val colors = HarnessTokens.Colors
    val selected = state.selectedTaskId == task.id
    val cursor = state.effective?.cursors?.firstOrNull { it.taskId == task.id }
    val running = state.effective?.runs.orEmpty().any { it.task.id == task.id && it.blocksTask }
    val subtitle = if (task.status == ScheduledTaskStatus.Paused) {
        "$ScheduledPausedLabel · ${task.schedule.cadenceLabel()}"
    } else {
        scheduledTaskSummary(task, cursor, running, nowEpochMillis, calendar)
    }
    val hasMenu = onTogglePause != null || onRunNow != null || onEdit != null || onDeleteRequest != null
    var menuOpen by remember(state.scope, task.id) { mutableStateOf(false) }
    val interaction = remember { MutableInteractionSource() }
    val hovered by interaction.collectIsHoveredAsState()

    val catalogAvailable = task.target in state.context.targets && (task.model == null || task.model in state.context.models)
    val canActivateTask = state.canMutate && state.draft == null && state.executionUnavailableReason == null &&
        (task.target is ScheduledTarget.Cron || task.target is ScheduledTarget.Heartbeat)
    val canTogglePause = state.canMutate && state.draft == null &&
        (task.status == ScheduledTaskStatus.Active || (canActivateTask && catalogAvailable && !running))
    val canRunNowTask = canActivateTask && catalogAvailable && !running

    val rowBg = when {
        selected -> colors.SurfaceSelected
        hovered || menuOpen -> colors.HoverBackground
        else -> Color.Transparent
    }

    Row(
        Modifier.fillMaxWidth()
            .defaultMinSize(minHeight = 48.dp)
            .clip(RoundedCornerShape(10.dp))
            .background(rowBg)
            .hoverable(interaction)
            .clickable(enabled = selectable, role = Role.Button) {
                if (isCurrent() && selectable) onSelect(task.id)
            }
            .semantics {
                testTag = "scheduled-task:${task.id}"
                this.selected = selected
                if (!selectable) disabled()
            }
            .padding(horizontal = 8.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Column(
            Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            HarnessText(
                task.name,
                color = if (selectable) colors.Text else colors.TextDisabled,
                style = MaterialTheme.typography.bodySmall.copy(
                    fontSize = 13.sp,
                    lineHeight = 18.sp,
                    fontWeight = if (selected) FontWeight.Medium else FontWeight.Normal,
                ),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            HarnessText(
                subtitle,
                color = colors.TextMuted,
                style = MaterialTheme.typography.labelSmall.copy(
                    fontSize = 12.sp,
                    lineHeight = 16.sp,
                ),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }

        if (hasMenu) {
            Box {
                val showTrigger = hovered || selected || menuOpen
                Box(
                    Modifier.size(22.dp)
                        .alpha(if (showTrigger) 1f else 0f)
                        .clip(RoundedCornerShape(6.dp))
                        .background(if (menuOpen) colors.HoverBackground else Color.Transparent)
                        .clickable(enabled = selectable, role = Role.Button) {
                            if (isCurrent() && selectable) menuOpen = true
                        }
                        .semantics {
                            testTag = "scheduled-task-more:${task.id}"
                            contentDescription = "已安排任务操作"
                            if (!selectable) disabled()
                        },
                    contentAlignment = Alignment.Center,
                ) {
                    HarnessIcon(HarnessIconName.More, tint = colors.TextMuted, size = 15.dp)
                }

                DropdownMenu(
                    expanded = menuOpen,
                    onDismissRequest = { menuOpen = false },
                    offset = DpOffset(0.dp, 4.dp),
                    shape = RoundedCornerShape(16.dp),
                    containerColor = colors.SurfaceElevated,
                    border = BorderStroke(1.dp, colors.Border),
                    shadowElevation = 10.dp,
                    modifier = Modifier.width(212.dp),
                ) {
                    Column(
                        Modifier.fillMaxWidth().padding(horizontal = 4.dp, vertical = 2.dp),
                        verticalArrangement = Arrangement.spacedBy(1.dp),
                    ) {
                        if (onTogglePause != null) {
                            val isActive = task.status == ScheduledTaskStatus.Active
                            CodexTaskOverflowItem(
                                icon = if (isActive) HarnessIconName.PauseCircle else HarnessIconName.PlayCircle,
                                label = if (isActive) "暂停" else "继续",
                                enabled = canTogglePause,
                                testTag = "scheduled-menu-pause:${task.id}",
                                onClick = {
                                    menuOpen = false
                                    if (isCurrent()) onTogglePause(task.id, isActive)
                                },
                            )
                        }
                        if (onRunNow != null) {
                            CodexTaskOverflowItem(
                                icon = HarnessIconName.Refresh,
                                label = "立即运行",
                                enabled = canRunNowTask,
                                testTag = "scheduled-menu-run:${task.id}",
                                onClick = {
                                    menuOpen = false
                                    if (isCurrent()) onRunNow(task.id)
                                },
                            )
                        }
                        if (onEdit != null) {
                            CodexTaskOverflowItem(
                                icon = HarnessIconName.Rename,
                                label = "编辑",
                                enabled = state.canMutate && state.draft == null,
                                testTag = "scheduled-menu-edit:${task.id}",
                                onClick = {
                                    menuOpen = false
                                    if (isCurrent()) onEdit(task.id)
                                },
                            )
                        }
                        if (onDeleteRequest != null) {
                            CodexTaskOverflowItem(
                                icon = HarnessIconName.Trash,
                                label = "删除",
                                enabled = state.canMutate && state.draft == null,
                                danger = true,
                                testTag = "scheduled-menu-delete:${task.id}",
                                onClick = {
                                    menuOpen = false
                                    if (isCurrent()) onDeleteRequest(task.id)
                                },
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun CodexTaskOverflowItem(
    icon: HarnessIconName,
    label: String,
    enabled: Boolean,
    danger: Boolean = false,
    testTag: String,
    onClick: () -> Unit,
) {
    val colors = HarnessTokens.Colors
    val interaction = remember { MutableInteractionSource() }
    val hovered by interaction.collectIsHoveredAsState()
    val tint = when {
        !enabled -> colors.TextDisabled
        danger -> colors.Danger
        else -> colors.Text
    }
    Row(
        Modifier.fillMaxWidth()
            .height(29.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(if (hovered && enabled) colors.HoverBackground else Color.Transparent)
            .hoverable(interaction)
            .clickable(enabled = enabled, interactionSource = interaction, indication = null, role = Role.Button, onClick = onClick)
            .semantics {
                this.testTag = testTag
                if (!enabled) disabled()
            }
            .padding(horizontal = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        HarnessIcon(icon, tint = tint.copy(alpha = if (danger || hovered) 1f else 0.78f), size = 15.dp)
        HarnessText(
            label,
            color = tint,
            style = MaterialTheme.typography.bodySmall.copy(fontSize = 13.sp, lineHeight = 18.sp),
            maxLines = 1,
        )
    }
}

/**
 * Codex draws the scheduled navigator's new-task affordance as a left-aligned leading-plus row
 * ("+ 新建任务", height 30dp, radius 10dp, 13sp).
 */
@Composable
private fun NavigatorNewTaskRow(enabled: Boolean, onClick: () -> Unit) {
    val colors = HarnessTokens.Colors
    val interaction = remember { MutableInteractionSource() }
    val hovered by interaction.collectIsHoveredAsState()
    val content = if (enabled) colors.Text.copy(alpha = 0.85f) else colors.TextDisabled
    Row(
        Modifier.fillMaxWidth()
            .height(30.dp)
            .clip(RoundedCornerShape(10.dp))
            .background(if (hovered && enabled) colors.HoverBackground else Color.Transparent)
            .hoverable(interaction)
            .clickable(enabled = enabled, interactionSource = interaction, indication = null, role = Role.Button, onClick = onClick)
            .semantics {
                testTag = "scheduled-new-task"
                if (!enabled) disabled()
            }
            .padding(horizontal = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        HarnessIcon(HarnessIconName.Plus, tint = content, size = 16.dp)
        HarnessText(
            "新建任务",
            color = content,
            style = MaterialTheme.typography.bodySmall.copy(fontSize = 13.sp, lineHeight = 18.sp),
            maxLines = 1,
        )
    }
}
