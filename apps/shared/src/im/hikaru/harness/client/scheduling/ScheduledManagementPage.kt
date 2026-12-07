package im.hikaru.harness.client.scheduling

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.disabled
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import im.hikaru.harness.client.connection.SessionId
import im.hikaru.harness.ui.foundation.*
import kotlinx.coroutines.launch

/** Prefills valid defaults from the live Host catalog so Create opens with `高级` collapsed like Codex. */
public fun ScheduledRepository.beginCreateWithDefaults(calendar: ScheduleCalendar?) {
    val current = state.value
    if (!current.canMutate || current.draft != null) return
    val defaultTarget = current.context.targets.firstOrNull { it is ScheduledTarget.Cron }
        ?: current.context.targets.firstOrNull()
    val defaultModel = if (defaultTarget is ScheduledTarget.Cron) current.context.models.firstOrNull() else null
    val defaultZoneId = calendar?.displayZoneId?.takeIf { it.isNotBlank() } ?: "UTC"
    beginCreate(target = defaultTarget, model = defaultModel, zoneId = defaultZoneId)
}

/** Real configuration surface. The page never owns an executor or fabricates service state. */
@Composable
public fun ScheduledManagementPage(
    repository: ScheduledRepository,
    modifier: Modifier = Modifier,
    query: String? = null,
    onQueryChange: ((String) -> Unit)? = null,
    onOpenRun: ((SessionId) -> Unit)? = null,
    onRecoverExecution: (() -> Unit)? = null,
    executionRecoveryBusy: Boolean = false,
    executionRecoveryError: String? = null,
    calendar: ScheduleCalendar? = null,
    nowEpochMillis: Long = 0,
    pendingDeleteTaskId: String? = null,
    onPendingDeleteDismiss: (() -> Unit)? = null,
    renderEditorInternally: Boolean = true,
) {
    require((query == null) == (onQueryChange == null)) { "Supply query and onQueryChange together" }
    // Each callback owns this render's snapshot, rather than reading a delegated latest state.
    val state = repository.state.collectAsState().value
    val coroutineScope = rememberCoroutineScope()
    var localDeleteId by remember(repository, state.scope) { mutableStateOf<String?>(null) }
    LaunchedEffect(repository, state.scope, state.context, state.connected) {
        if (state.connected && state.phase == ScheduledLoadPhase.NotLoaded) repository.load()
    }
    val editable = state.connected && state.phase == ScheduledLoadPhase.Ready
    val pageFence = remember(
        repository, state.scope, state.context, state.connected, state.phase,
        state.draft, state.mutation, state.selectedTaskId,
    ) { Any() }
    val latestFence by rememberUpdatedState(pageFence)
    val latestRepository by rememberUpdatedState(repository)
    fun current(): Boolean {
        val live = repository.state.value
        return latestRepository === repository && latestFence === pageFence && live.scope == state.scope &&
            live.context === state.context && live.connected == state.connected && live.phase == state.phase &&
            live.draft === state.draft && live.mutation == state.mutation && live.selectedTaskId == state.selectedTaskId
    }
    // Wrap in a fence-keyed lambda so Compose Strong Skipping never reuses a stale `::current` across recompositions.
    val isCurrentCheck = remember(pageFence) { { current() } }
    var showLedger by remember(repository, state.scope, state.context, state.connected, state.phase) { mutableStateOf(false) }
    var deleteFence by remember { mutableStateOf<Any?>(null) }
    // The delete confirmation stays open across the delete mutation so it can report progress and
    // failures; unlike `pageFence` it is not keyed on `mutation`, which fences asynchronous callbacks.
    val deleteDialogFence = remember(
        repository, state.scope, state.context, state.connected, state.phase, state.selectedTaskId,
    ) { Any() }
    val activeDeleteId = pendingDeleteTaskId ?: localDeleteId.takeIf { deleteFence === deleteDialogFence }
    val deleteTargetTask = state.tasks.firstOrNull { it.id == activeDeleteId }

    fun dismissDelete() {
        localDeleteId = null
        onPendingDeleteDismiss?.invoke()
    }

    val detailScroll = key(state.scope, state.selectedTaskId) { rememberScrollState() }

    Column(modifier.fillMaxSize().semantics { testTag = "scheduled-page" }) {
        ScheduledPageStatus(
            state = state,
            onRetry = { coroutineScope.launch { if (current()) repository.load() } },
            onRecoverExecution = onRecoverExecution?.let { action -> { if (current()) action() } },
            executionRecoveryBusy = executionRecoveryBusy,
            executionRecoveryError = executionRecoveryError,
        )
        Box(Modifier.weight(1f).fillMaxWidth()) {
            when {
                state.phase == ScheduledLoadPhase.Unbound || !state.connected || state.phase == ScheduledLoadPhase.Loading ||
                    state.phase == ScheduledLoadPhase.NotLoaded || state.phase == ScheduledLoadPhase.Error ->
                    ScheduledPageEmptyState(state)
                editable && state.selectedTask != null -> ScheduledPageDetail(
                    state = state,
                    task = state.selectedTask!!,
                    repository = repository,
                    onDeleteRequest = { if (current()) { localDeleteId = it; deleteFence = deleteDialogFence } },
                    onOpenRun = onOpenRun,
                    onTogglePause = { id, paused -> coroutineScope.launch { if (current()) repository.setPaused(id, paused) } },
                    onRunNow = { id -> coroutineScope.launch { if (current()) repository.runNow(id) } },
                    scroll = detailScroll,
                    isCurrent = isCurrentCheck,
                    calendar = calendar,
                    nowEpochMillis = nowEpochMillis,
                )
                editable && showLedger -> ScheduledPageLedger(state, repository, onOpenRun, isCurrentCheck, detailScroll)
                else -> ScheduledPageLanding(
                    state = state,
                    onNew = { if (current() && state.canMutate && state.draft == null) repository.beginCreateWithDefaults(calendar) },
                    onHistory = { if (current()) showLedger = true }.takeIf { state.effective?.runs?.isNotEmpty() == true },
                )
            }

            if (renderEditorInternally && editable && state.draft != null) {
                ScheduledPageEditorOverlay(
                    repository = repository,
                    calendar = calendar,
                )
            }
        }

        HarnessConfirmDialog(
            visible = editable && deleteTargetTask != null,
            onDismissRequest = { if (current()) dismissDelete() },
            title = deleteTargetTask?.let { "删除 ${it.name}？" }.orEmpty(),
            description = "这将永久删除定时任务，并停止日后的运行；已开始的任务不会被取消，会话历史也不会被清理。",
            cancelLabel = "取消",
            confirmLabel = "删除定时任务",
            submitState = when {
                state.mutation == ScheduledMutation.Delete -> HarnessConfirmSubmitState.Submitting
                state.mutationError != null -> HarnessConfirmSubmitState.Failed(state.mutationError!!)
                else -> HarnessConfirmSubmitState.Ready
            },
            onCancel = { if (current()) dismissDelete() },
            onConfirm = {
                val id = deleteTargetTask?.id ?: return@HarnessConfirmDialog
                coroutineScope.launch {
                    if (current() && repository.delete(id)) dismissDelete()
                }
            },
            intent = HarnessConfirmIntent.Destructive,
            testTag = "scheduled-delete-confirmation",
        )
    }
}

@Composable
private fun ScheduledPageStatus(
    state: ScheduledManagementState,
    onRetry: () -> Unit,
    onRecoverExecution: (() -> Unit)?,
    executionRecoveryBusy: Boolean,
    executionRecoveryError: String?,
) {
    if (state.phase == ScheduledLoadPhase.Ready && state.connected && state.durabilityWarning == null &&
        state.mutationError == null && state.mutation == null && onRecoverExecution == null &&
        !executionRecoveryBusy && executionRecoveryError == null
    ) return
    Column(Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        state.durabilityWarning?.let {
            HarnessText(it, Modifier.semantics { testTag = "scheduled-durability-warning" }, color = HarnessTokens.Colors.Danger)
        }
        val toast = LocalHarnessToastState.current
        LaunchedEffect(state.scope, state.mutationError) {
            state.mutationError?.let { toast?.show(it, isError = true) }
        }
        when {
            state.phase == ScheduledLoadPhase.Unbound ->
                HarnessText("尚未选择 Host。", Modifier.semantics { testTag = "scheduled-unbound" })
            !state.connected ->
                HarnessText("Host 已断开", Modifier.semantics { testTag = "scheduled-disconnected" })
            state.phase == ScheduledLoadPhase.NotLoaded || state.phase == ScheduledLoadPhase.Loading ->
                HarnessText("正在加载…", Modifier.semantics { testTag = "scheduled-loading" })
            state.phase == ScheduledLoadPhase.Error -> {
                HarnessText(
                    state.loadError ?: "读取任务配置失败。",
                    Modifier.semantics { testTag = "scheduled-load-error" },
                    color = HarnessTokens.Colors.Danger,
                )
                HarnessButton(
                    "重新读取",
                    onRetry,
                    enabled = state.connected && state.mutation == null,
                    variant = HarnessButtonVariant.Secondary,
                    testTag = "scheduled-page-retry",
                )
            }
            else -> Unit
        }
        if (onRecoverExecution != null || executionRecoveryBusy || executionRecoveryError != null) {
            HarnessButton(
                if (executionRecoveryBusy) "正在恢复执行服务…" else "恢复执行服务",
                { onRecoverExecution?.invoke() },
                enabled = onRecoverExecution != null && !executionRecoveryBusy && state.draft == null && state.mutation == null,
                variant = HarnessButtonVariant.Secondary,
                testTag = "scheduled-execution-recover",
            )
            executionRecoveryError?.let {
                HarnessText(
                    it,
                    Modifier.semantics { testTag = "scheduled-execution-recovery-error" },
                    color = HarnessTokens.Colors.Danger,
                )
            }
        }
    }
}

@Composable
private fun ScheduledPageEmptyState(state: ScheduledManagementState) {
    Box(Modifier.fillMaxSize().padding(28.dp), contentAlignment = Alignment.Center) {
        Column(
            Modifier.widthIn(max = 440.dp).fillMaxWidth(),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            val colors = HarnessTokens.Colors
            when {
                state.phase == ScheduledLoadPhase.Unbound ->
                    HarnessText("未连接 Host", Modifier.semantics { testTag = "scheduled-unbound-content" }, color = colors.TextMuted)
                !state.connected ->
                    HarnessText("Host 已断开", Modifier.semantics { testTag = "scheduled-disconnected-content" }, color = colors.TextMuted)
                state.phase == ScheduledLoadPhase.NotLoaded || state.phase == ScheduledLoadPhase.Loading ->
                    HarnessText("正在加载…", Modifier.semantics { testTag = "scheduled-loading-content" }, color = colors.TextMuted)
                state.phase == ScheduledLoadPhase.Error ->
                    HarnessText("无法加载已安排任务", Modifier.semantics { testTag = "scheduled-error-content" }, color = colors.TextMuted)
            }
        }
    }
}

@Composable
private fun ScheduledPageDetail(
    state: ScheduledManagementState,
    task: ScheduledTask,
    repository: ScheduledRepository,
    onDeleteRequest: (String) -> Unit,
    onOpenRun: ((SessionId) -> Unit)?,
    onTogglePause: (String, Boolean) -> Unit,
    onRunNow: (String) -> Unit,
    scroll: androidx.compose.foundation.ScrollState,
    isCurrent: () -> Boolean,
    calendar: ScheduleCalendar?,
    nowEpochMillis: Long,
) {
    val colors = HarnessTokens.Colors
    val catalogAvailable = task.target in state.context.targets && (task.model == null || task.model in state.context.models)
    val blocked = state.effective?.runs.orEmpty().any { it.task.id == task.id && it.blocksTask }
    val canPause = state.canMutate && (task.status == ScheduledTaskStatus.Active ||
        (state.canActivate && catalogAvailable && !blocked))
    val runs = state.effective?.runs.orEmpty().filter { it.task.id == task.id }.sortedByDescending { it.claimedAt }
    val lastRunLabel = scheduledLastRunLabel(lastRunInstant(runs), nowEpochMillis, calendar)
    val updatedLabel = scheduledLastUpdatedLabel(task.updatedAt, nowEpochMillis, calendar)

    Column(
        Modifier.fillMaxSize()
            .verticalScroll(scroll)
            .let { if (state.draft == null) it.semantics { testTag = "scheduled-content-scroll" } else it }
            .padding(horizontal = 28.dp, vertical = 24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Column(
            Modifier.widthIn(max = 760.dp).fillMaxWidth().semantics { testTag = "scheduled-detail" },
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            // Header: title + status badge + timestamps
            Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(
                    Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    HarnessText(
                        task.name,
                        Modifier.weight(1f, fill = false).semantics { testTag = "scheduled-detail-name" },
                        color = colors.Text,
                        style = MaterialTheme.typography.headlineSmall.copy(
                            fontSize = 20.sp,
                            lineHeight = 28.sp,
                            fontWeight = FontWeight.SemiBold,
                        ),
                    )
                    val active = task.status == ScheduledTaskStatus.Active
                    Box(
                        Modifier.clip(RoundedCornerShape(9999.dp))
                            .background(if (active) colors.Success.copy(alpha = 0.14f) else colors.Text.copy(alpha = 0.08f))
                            .padding(horizontal = 10.dp, vertical = 3.dp),
                    ) {
                        HarnessText(
                            if (active) "已开启" else "已暂停",
                            color = if (active) colors.Success else colors.TextMuted,
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontSize = 12.sp,
                                lineHeight = 16.sp,
                                fontWeight = FontWeight.Medium,
                            ),
                            maxLines = 1,
                        )
                    }
                }
                if (updatedLabel != null || lastRunLabel != null) {
                    Row(
                        Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        updatedLabel?.let {
                            HarnessText(
                                it,
                                Modifier.semantics { testTag = "scheduled-detail-updated" },
                                color = colors.TextMuted,
                                style = MaterialTheme.typography.bodySmall.copy(fontSize = 12.sp),
                            )
                        }
                        lastRunLabel?.let {
                            HarnessText(
                                it,
                                Modifier.semantics { testTag = "scheduled-detail-last-run" },
                                color = colors.TextMuted,
                                style = MaterialTheme.typography.bodySmall.copy(fontSize = 12.sp),
                            )
                        }
                    }
                }
            }

            // Action bar (Codex pill buttons)
            FlowRow(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                CodexSecondaryPillButton(
                    label = "编辑",
                    enabled = state.canMutate,
                    testTag = "scheduled-edit",
                    compact = true,
                    onClick = { if (isCurrent()) repository.beginEdit(task.id) },
                )
                CodexSecondaryPillButton(
                    label = if (task.status == ScheduledTaskStatus.Active) "暂停" else "继续",
                    enabled = canPause,
                    testTag = "scheduled-pause",
                    compact = true,
                    onClick = { onTogglePause(task.id, task.status == ScheduledTaskStatus.Active) },
                )
                CodexSecondaryPillButton(
                    label = "立即运行",
                    enabled = state.canRunNow && catalogAvailable,
                    testTag = "scheduled-run-now",
                    compact = true,
                    onClick = { onRunNow(task.id) },
                )
                CodexSecondaryPillButton(
                    label = "删除",
                    enabled = state.canMutate,
                    testTag = "scheduled-delete",
                    danger = true,
                    compact = true,
                    onClick = { onDeleteRequest(task.id) },
                )
            }

            // Prompt card
            Column(
                Modifier.fillMaxWidth()
                    .clip(RoundedCornerShape(16.dp))
                    .border(BorderStroke(1.dp, colors.Border), RoundedCornerShape(16.dp))
                    .background(colors.Surface)
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                HarnessText(
                    "说明",
                    color = colors.TextMuted,
                    style = MaterialTheme.typography.labelMedium.copy(fontSize = 12.sp, fontWeight = FontWeight.Medium),
                )
                HarnessText(
                    task.prompt,
                    Modifier.semantics { testTag = "scheduled-detail-prompt" },
                    color = colors.Text,
                    style = MaterialTheme.typography.bodyMedium.copy(fontSize = 14.sp, lineHeight = 21.sp),
                )
            }

            // Configuration summary card (Codex grouped card)
            Column(
                Modifier.fillMaxWidth()
                    .clip(RoundedCornerShape(16.dp))
                    .border(BorderStroke(1.dp, colors.Border), RoundedCornerShape(16.dp))
                    .background(colors.Surface),
            ) {
                DetailConfigRow("计划") {
                    ScheduledPageValue(task.schedule.label(), "scheduled-detail-schedule")
                }
                HorizontalDivider(Modifier.padding(horizontal = 16.dp), thickness = 1.dp, color = colors.BorderSubtle)
                DetailConfigRow("目标") {
                    ScheduledPageValue(task.target.label(), "scheduled-detail-target")
                }
                task.model?.let { model ->
                    HorizontalDivider(Modifier.padding(horizontal = 16.dp), thickness = 1.dp, color = colors.BorderSubtle)
                    DetailConfigRow("模型") {
                        ScheduledPageValue(model.label(), "scheduled-detail-model")
                    }
                }
                HorizontalDivider(Modifier.padding(horizontal = 16.dp), thickness = 1.dp, color = colors.BorderSubtle)
                DetailConfigRow("配置版本") {
                    HarnessText(
                        "v${task.revision}",
                        color = colors.TextMuted,
                        style = MaterialTheme.typography.bodySmall.copy(fontSize = 13.sp),
                    )
                }
            }

            if (blocked) {
                val blockingRuns = state.effective?.runs.orEmpty().filter { it.task.id == task.id && it.blocksTask }
                val unknownRuns = blockingRuns.count { it.phase == ScheduledRunPhase.Unknown }
                val inFlightRuns = blockingRuns.size - unknownRuns
                HarnessText(
                    "阻塞中的运行：进行中 $inFlightRuns 条，结果未知 $unknownRuns 条。",
                    Modifier.semantics { testTag = "scheduled-blocked-runs" },
                    color = colors.TextMuted,
                    style = MaterialTheme.typography.bodySmall.copy(fontSize = 13.sp),
                )
            }
            if (task.target is ScheduledTarget.Heartbeat) {
                HarnessText(
                    "会话跟进会投递到此任务指向的既有会话，并使用该会话自身的模型。",
                    Modifier.semantics { testTag = "scheduled-heartbeat-target" },
                    color = colors.TextMuted,
                    style = MaterialTheme.typography.bodySmall.copy(fontSize = 13.sp),
                )
            }

            HarnessText(
                "本机任务仅在应用运行期间执行；关闭应用后不再运行。",
                Modifier.semantics { testTag = "scheduled-execution-model" },
                color = colors.TextMuted,
                style = MaterialTheme.typography.bodySmall.copy(fontSize = 12.sp),
            )

            Spacer(Modifier.height(4.dp))
            ScheduledPageRunRows(state, repository, runs, onOpenRun, isCurrent)
        }
    }
}

@Composable
private fun DetailConfigRow(label: String, content: @Composable () -> Unit) {
    val colors = HarnessTokens.Colors
    Row(
        Modifier.fillMaxWidth()
            .defaultMinSize(minHeight = 46.dp)
            .padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        HarnessText(
            label,
            Modifier.widthIn(min = 64.dp),
            color = colors.Text,
            style = MaterialTheme.typography.bodyMedium.copy(fontSize = 14.sp),
            maxLines = 1,
        )
        Box(Modifier.weight(1f)) { content() }
    }
}

@Composable
private fun ScheduledPageLedger(
    state: ScheduledManagementState,
    repository: ScheduledRepository,
    onOpenRun: ((SessionId) -> Unit)?,
    isCurrent: () -> Boolean,
    scroll: androidx.compose.foundation.ScrollState,
) {
    Column(
        Modifier.fillMaxSize().verticalScroll(scroll).padding(24.dp)
            .semantics { testTag = "scheduled-content-scroll" },
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Column(Modifier.widthIn(max = 760.dp).fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            ScheduledPageRunRows(state, repository, state.effective?.runs.orEmpty().sortedByDescending { it.claimedAt }, onOpenRun, isCurrent)
        }
    }
}

@Composable
private fun ScheduledPageRunRows(
    state: ScheduledManagementState,
    repository: ScheduledRepository,
    runs: List<ScheduledRun>,
    onOpenRun: ((SessionId) -> Unit)?,
    isCurrent: () -> Boolean,
) {
    val colors = HarnessTokens.Colors
    HarnessText(
        "运行历史",
        Modifier.semantics { testTag = "scheduled-page-history" },
        color = colors.Text,
        style = MaterialTheme.typography.titleMedium.copy(fontSize = 15.sp, fontWeight = FontWeight.SemiBold),
    )
    if (runs.isEmpty()) {
        HarnessText(
            "没有运行记录",
            Modifier.semantics { testTag = "scheduled-page-history-empty" },
            color = colors.TextMuted,
            style = MaterialTheme.typography.bodySmall.copy(fontSize = 13.sp),
        )
    }
    runs.forEach { run ->
        Column(
            Modifier.fillMaxWidth()
                .clip(RoundedCornerShape(16.dp))
                .border(BorderStroke(1.dp, colors.Border), RoundedCornerShape(16.dp))
                .background(colors.Surface)
                .semantics { testTag = "scheduled-page-run:${run.id}" }
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            HarnessText(
                "${run.task.name} · ${run.phase.label()}",
                color = colors.Text,
                style = MaterialTheme.typography.bodyMedium.copy(fontSize = 14.sp, fontWeight = FontWeight.Medium),
            )
            HarnessText(
                "任务版本 ${run.task.revision} · ${kotlin.time.Instant.fromEpochMilliseconds(run.claimedAt)}",
                color = colors.TextMuted,
                style = MaterialTheme.typography.bodySmall.copy(fontSize = 12.sp),
            )
            run.detail?.let {
                HarnessText(it, color = colors.TextMuted, style = MaterialTheme.typography.bodySmall.copy(fontSize = 13.sp))
            }
            run.terminal?.let {
                HarnessText(it.reason, color = colors.TextSecondary, style = MaterialTheme.typography.bodySmall.copy(fontSize = 13.sp))
            }
            val session = repository.runSessionRef(run.id)
            CodexSecondaryPillButton(
                label = "打开运行会话",
                enabled = session != null && onOpenRun != null && state.connected,
                testTag = "scheduled-page-open-run:${run.id}",
                compact = true,
                onClick = { if (isCurrent()) repository.runSessionRef(run.id)?.let { onOpenRun?.invoke(it) } },
            )
        }
    }
}

/**
 * Window-level Codex Create / Edit Scheduled Task Modal (`04-create-dialog.png`, `09-create-advanced-settled.png`,
 * `18-edit-dialog-from-summary.png`, `22-edit-active-dialog.png`). Mount at the app window root so the dimmed
 * backdrop covers the icon rail, sidebar, titlebar, and content pane, with the `680dp` `24dp`-radius modal
 * centered horizontally in the full window and anchored near the top so expanding `高级` grows smoothly downward.
 */
@Composable
public fun ScheduledPageEditorOverlay(
    repository: ScheduledRepository,
    calendar: ScheduleCalendar? = null,
    modifier: Modifier = Modifier,
) {
    val state = repository.state.collectAsState().value
    val editable = state.connected && state.phase == ScheduledLoadPhase.Ready
    val draft = state.draft?.takeIf { editable } ?: return
    val coroutineScope = rememberCoroutineScope()
    val pageFence = remember(
        repository, state.scope, state.context, state.connected, state.phase,
        state.draft, state.mutation, state.selectedTaskId,
    ) { Any() }
    val latestFence by rememberUpdatedState(pageFence)
    val latestRepository by rememberUpdatedState(repository)
    fun current(): Boolean {
        val live = repository.state.value
        return latestRepository === repository && latestFence === pageFence && live.scope == state.scope &&
            live.context === state.context && live.connected == state.connected && live.phase == state.phase &&
            live.draft === state.draft && live.mutation == state.mutation && live.selectedTaskId == state.selectedTaskId
    }
    val isCurrentCheck = remember(pageFence) { { current() } }
    val editorScroll = key(state.scope, draft.taskId) { rememberScrollState() }

    ScheduledPageEditorDialog(
        state = state,
        draft = draft,
        repository = repository,
        fence = pageFence,
        scroll = editorScroll,
        isCurrent = isCurrentCheck,
        onCancel = { if (current()) repository.cancelDraft() },
        onSave = { coroutineScope.launch { if (current()) repository.save() } },
        onTogglePause = { taskId, pause ->
            coroutineScope.launch {
                if (current()) {
                    repository.cancelDraft()
                    repository.setPaused(taskId, pause)
                }
            }
        },
        calendar = calendar,
        modifier = modifier,
    )
}

@Composable
private fun ScheduledPageEditorDialog(
    state: ScheduledManagementState,
    draft: ScheduledDraft,
    repository: ScheduledRepository,
    fence: Any,
    scroll: androidx.compose.foundation.ScrollState,
    isCurrent: () -> Boolean,
    onCancel: () -> Unit,
    onSave: () -> Unit,
    onTogglePause: (String, Boolean) -> Unit,
    calendar: ScheduleCalendar?,
    modifier: Modifier = Modifier,
) {
    val colors = HarnessTokens.Colors
    val isDark = colors.Canvas.luminance() < 0.5f
    val isEditing = draft.expectedTaskRevision != null
    val originalTask = remember(state.tasks, draft.taskId, isEditing) {
        if (isEditing) state.tasks.firstOrNull { it.id == draft.taskId } else null
    }
    val errors = repository.draftErrors() + state.validationErrors
    val canEdit = state.connected && state.phase == ScheduledLoadPhase.Ready && state.mutation == null
    val saving = state.mutation == ScheduledMutation.Save
    val targets = state.context.targets
    val models = state.context.models

    val isDirty = if (!isEditing || originalTask == null) {
        true
    } else {
        draft.name.trim() != originalTask.name ||
            draft.prompt != originalTask.prompt ||
            draft.target != originalTask.target ||
            draft.model != originalTask.model ||
            draft.schedule.rule() != originalTask.schedule ||
            draft.notificationPolicy != originalTask.notificationPolicy ||
            draft.newChatPerRun != originalTask.newChatPerRun ||
            draft.reasoningEffort != originalTask.reasoningEffort
    }

    var advancedOpen by remember(draft.taskId, draft.expectedTaskRevision) {
        mutableStateOf(false)
    }
    // Only auto-open `高级` if the user hits a server/submit validation error on target or model.
    LaunchedEffect(state.validationErrors) {
        if (state.validationErrors["target"] != null || state.validationErrors["model"] != null) {
            advancedOpen = true
        }
    }

    val scrimColor = Color.Black.copy(alpha = if (isDark) 0.56f else 0.24f)

    Box(
        modifier.fillMaxSize()
            .onPreviewKeyEvent { event ->
                if (event.type == KeyEventType.KeyDown && event.key == Key.Escape && state.mutation == null) {
                    onCancel()
                    true
                } else false
            },
        contentAlignment = Alignment.TopCenter,
    ) {
        // Sibling backdrop absorbs outside clicks without merging semantics of the modal card.
        Box(
            Modifier.matchParentSize()
                .background(scrimColor)
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    enabled = state.mutation == null,
                    onClick = onCancel,
                ),
        )
        Column(
            Modifier.padding(top = 64.dp, bottom = 24.dp, start = 20.dp, end = 20.dp)
                .widthIn(max = 680.dp)
                .fillMaxWidth()
                .shadow(24.dp, RoundedCornerShape(24.dp))
                .clip(RoundedCornerShape(24.dp))
                .background(colors.SurfaceElevated)
                .border(BorderStroke(1.dp, colors.Border), RoundedCornerShape(24.dp))
                .pointerInput(Unit) {
                    awaitPointerEventScope {
                        while (true) {
                            awaitPointerEvent()
                        }
                    }
                }
                .padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            // Modal header: `设置定时任务` / `编辑任务` + `×` close button
            Row(
                Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                HarnessText(
                    text = if (isEditing) "编辑任务" else "设置定时任务",
                    modifier = Modifier.semantics { testTag = "scheduled-editor" },
                    color = colors.Text,
                    style = MaterialTheme.typography.titleMedium.copy(
                        fontSize = 16.sp,
                        lineHeight = 26.sp,
                        fontWeight = FontWeight.SemiBold,
                    ),
                )
                val closeInteraction = remember { MutableInteractionSource() }
                val closeHovered by closeInteraction.collectIsHoveredAsState()
                Box(
                    Modifier.size(32.dp)
                        .clip(CircleShape)
                        .background(if (closeHovered && state.mutation == null) colors.HoverBackground else Color.Transparent)
                        .hoverable(closeInteraction)
                        .clickable(
                            enabled = state.mutation == null,
                            interactionSource = closeInteraction,
                            indication = null,
                            role = Role.Button,
                            onClick = onCancel,
                        )
                        .semantics {
                            testTag = "scheduled-dialog-close"
                            contentDescription = "关闭对话框"
                            if (state.mutation != null) disabled()
                        },
                    contentAlignment = Alignment.Center,
                ) {
                    HarnessIcon(HarnessIconName.Close, tint = colors.ChromeIcon, size = 18.dp)
                }
            }

            // Scrollable form content
            Column(
                Modifier.weight(1f, fill = false)
                    .fillMaxWidth()
                    .verticalScroll(scroll)
                    .semantics { testTag = "scheduled-content-scroll" },
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                // Edit mode shows top `任务名称` single-line input (`18-edit-dialog-from-summary.png`);
                // Create mode starts directly with `说明…` (`04-create-dialog.png`) and derives the title from prompt.
                if (isEditing) {
                    CodexModalInputBox(
                        value = draft.name,
                        onValueChange = { value -> if (isCurrent()) repository.updateDraft { it.copy(name = value) } },
                        placeholder = "任务名称",
                        enabled = canEdit,
                        singleLine = true,
                        minHeight = 48.dp,
                        maxHeight = 48.dp,
                        isError = errors["name"] != null && (draft.name.isNotEmpty() || state.validationErrors["name"] != null),
                        supportingError = errors["name"]?.takeIf { state.validationErrors["name"] != null },
                        testTag = "scheduled-name",
                    )
                }

                // Instruction multiline box (`说明…`) — transparent fill + 1dp border
                CodexModalInputBox(
                    value = draft.prompt,
                    onValueChange = { value ->
                        if (isCurrent()) {
                            repository.updateDraft { current ->
                                if (isEditing) current.copy(prompt = value)
                                else current.copy(prompt = value, name = deriveScheduledTaskName(value))
                            }
                        }
                    },
                    placeholder = "说明…",
                    enabled = canEdit,
                    singleLine = false,
                    minHeight = 112.dp,
                    maxHeight = 190.dp,
                    isError = errors["prompt"] != null && (draft.prompt.isNotEmpty() || state.validationErrors["prompt"] != null),
                    supportingError = errors["prompt"]?.takeIf { state.validationErrors["prompt"] != null },
                    testTag = "scheduled-prompt",
                )

                // Grouped Schedule Card (`重复` / `每隔` / `开启` / `时间`) — transparent fill + edge-to-edge dividers
                Column(
                    Modifier.fillMaxWidth()
                        .clip(RoundedCornerShape(16.dp))
                        .border(BorderStroke(1.dp, colors.Border), RoundedCornerShape(16.dp)),
                ) {
                    CodexInlineRowPicker(
                        rowLabel = "重复",
                        value = draft.schedule.frequency,
                        options = ScheduledFrequency.entries.toList(),
                        label = { it.codexLabel() },
                        enabled = canEdit,
                        tag = "scheduled-frequency",
                        fence = fence,
                        popupWidth = 180.dp,
                    ) { frequency ->
                        if (isCurrent()) repository.updateDraft { it.copy(schedule = it.schedule.copy(frequency = frequency)) }
                    }

                    HorizontalDivider(thickness = 1.dp, color = colors.BorderSubtle)

                    when (draft.schedule.frequency) {
                        ScheduledFrequency.Hourly -> {
                            CodexInlineNumericRow(
                                rowLabel = "每隔",
                                value = draft.schedule.intervalHours,
                                unitLabel = "小时",
                                enabled = canEdit,
                                testTag = "scheduled-interval",
                                contentDescription = "运行频率数值",
                                onValueChange = { value ->
                                    if (isCurrent()) repository.updateDraft { it.copy(schedule = it.schedule.copy(intervalHours = value)) }
                                },
                            )
                        }

                        ScheduledFrequency.Custom -> {
                            CodexInlineRowPicker(
                                rowLabel = "重复",
                                value = draft.schedule.customUnit,
                                options = ScheduledCustomUnit.entries.toList(),
                                label = { it.codexRepeatLabel() },
                                enabled = canEdit,
                                tag = "scheduled-custom-unit",
                                fence = fence,
                                popupWidth = 160.dp,
                            ) { unit ->
                                if (isCurrent()) repository.updateDraft { it.copy(schedule = it.schedule.copy(customUnit = unit)) }
                            }
                            HorizontalDivider(thickness = 1.dp, color = colors.BorderSubtle)
                            CodexInlineNumericRow(
                                rowLabel = "每隔",
                                value = draft.schedule.customInterval,
                                unitLabel = draft.schedule.customUnit.codexUnitSuffix(),
                                enabled = canEdit,
                                testTag = "scheduled-custom-interval",
                                contentDescription = "重复间隔",
                                onValueChange = { value ->
                                    if (isCurrent()) repository.updateDraft { it.copy(schedule = it.schedule.copy(customInterval = value)) }
                                },
                            )
                            if (draft.schedule.customUnit == ScheduledCustomUnit.Hourly) {
                                HorizontalDivider(thickness = 1.dp, color = colors.BorderSubtle)
                                CodexInlineNumericRow(
                                    rowLabel = "整点后的分钟数",
                                    value = draft.schedule.minute,
                                    unitLabel = "分钟",
                                    enabled = canEdit,
                                    testTag = "scheduled-custom-minute",
                                    contentDescription = "整点后的分钟数",
                                    onValueChange = { value ->
                                        if (isCurrent()) repository.updateDraft { it.copy(schedule = it.schedule.copy(minute = value)) }
                                    },
                                )
                            } else {
                                if (draft.schedule.customUnit == ScheduledCustomUnit.Weekly) {
                                    HorizontalDivider(thickness = 1.dp, color = colors.BorderSubtle)
                                    CodexInlineRowPicker(
                                        rowLabel = "开启",
                                        value = draft.schedule.day,
                                        options = ScheduledWeekday.entries.toList(),
                                        label = { it.label() },
                                        enabled = canEdit,
                                        tag = "scheduled-weekday",
                                        fence = fence,
                                        popupWidth = 160.dp,
                                    ) { day ->
                                        if (isCurrent()) repository.updateDraft { it.copy(schedule = it.schedule.copy(day = day)) }
                                    }
                                }
                                HorizontalDivider(thickness = 1.dp, color = colors.BorderSubtle)
                                CodexTimeRowPicker(
                                    rowLabel = "开始时间",
                                    schedule = draft.schedule,
                                    calendar = calendar,
                                    enabled = canEdit,
                                    fence = fence,
                                ) { slot ->
                                    if (isCurrent()) {
                                        repository.updateDraft {
                                            it.copy(
                                                schedule = it.schedule.copy(
                                                    hour = slot.hour.toString(),
                                                    minute = slot.minute.toString(),
                                                ),
                                            )
                                        }
                                    }
                                }
                            }
                        }

                        ScheduledFrequency.Daily, ScheduledFrequency.Weekdays, ScheduledFrequency.Weekly -> {
                            if (draft.schedule.frequency == ScheduledFrequency.Weekly) {
                                CodexInlineRowPicker(
                                    rowLabel = "开启",
                                    value = draft.schedule.day,
                                    options = ScheduledWeekday.entries.toList(),
                                    label = { it.label() },
                                    enabled = canEdit,
                                    tag = "scheduled-weekday",
                                    fence = fence,
                                    popupWidth = 160.dp,
                                ) { day ->
                                    if (isCurrent()) repository.updateDraft { it.copy(schedule = it.schedule.copy(day = day)) }
                                }
                                HorizontalDivider(thickness = 1.dp, color = colors.BorderSubtle)
                            }
                            CodexTimeRowPicker(
                                rowLabel = "时间",
                                schedule = draft.schedule,
                                calendar = calendar,
                                enabled = canEdit,
                                fence = fence,
                            ) { slot ->
                                if (isCurrent()) {
                                    repository.updateDraft {
                                        it.copy(
                                            schedule = it.schedule.copy(
                                                hour = slot.hour.toString(),
                                                minute = slot.minute.toString(),
                                            ),
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                errors["schedule"]?.let {
                    HarnessText(
                        it,
                        Modifier.semantics { testTag = "scheduled-schedule-error" },
                        color = colors.Danger,
                        style = MaterialTheme.typography.bodySmall.copy(fontSize = 12.sp),
                    )
                }

                // Collapsible `高级 ⌄` / `高级 ⌃` section (ChevronDown rotates 180° when open)
                val advInteraction = remember { MutableInteractionSource() }
                val advHovered by advInteraction.collectIsHoveredAsState()
                Row(
                    Modifier.height(28.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .background(if (advHovered) colors.HoverBackground else Color.Transparent)
                        .hoverable(advInteraction)
                        .clickable(interactionSource = advInteraction, indication = null, role = Role.Button) {
                            advancedOpen = !advancedOpen
                        }
                        .semantics { testTag = "scheduled-advanced-toggle" }
                        .padding(horizontal = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    HarnessText(
                        "高级",
                        color = colors.TextSecondary,
                        style = MaterialTheme.typography.bodyMedium.copy(fontSize = 14.sp, lineHeight = 18.sp),
                    )
                    HarnessIcon(
                        HarnessIconName.ChevronDown,
                        modifier = Modifier.rotate(if (advancedOpen) 180f else 0f),
                        tint = colors.TextMuted,
                        size = 15.dp,
                    )
                }

                if (advancedOpen) {
                    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        // 1. 通知
                        CodexAdvancedCard {
                            CodexInlineRowPicker(
                                rowLabel = "通知",
                                value = draft.notificationPolicy,
                                options = ScheduledNotificationPolicy.entries.toList(),
                                label = { it.codexLabel() },
                                enabled = canEdit,
                                tag = "scheduled-notification",
                                fence = fence,
                                menuHeader = "通知",
                                popupWidth = 172.dp,
                            ) { policy ->
                                if (isCurrent()) repository.updateDraft { it.copy(notificationPolicy = policy) }
                            }
                        }

                        // 2. 每次运行时都开启新聊天
                        CodexAdvancedCard {
                            Row(
                                Modifier.fillMaxWidth()
                                    .defaultMinSize(minHeight = 48.dp)
                                    .padding(horizontal = 16.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                HarnessText(
                                    "每次运行时都开启新聊天",
                                    color = colors.Text,
                                    style = MaterialTheme.typography.bodyMedium.copy(fontSize = 14.sp, lineHeight = 20.sp),
                                )
                                HarnessSwitch(
                                    checked = draft.newChatPerRun,
                                    onCheckedChange = { checked ->
                                        if (isCurrent()) {
                                            repository.updateDraft { current ->
                                                val cronFallback = if (checked && current.target is ScheduledTarget.Heartbeat) {
                                                    targets.firstOrNull { it is ScheduledTarget.Cron }
                                                } else null
                                                val nextTarget = cronFallback ?: current.target
                                                val nextModel = if (nextTarget is ScheduledTarget.Cron && current.model == null) {
                                                    models.firstOrNull()
                                                } else current.model
                                                current.copy(
                                                    newChatPerRun = checked,
                                                    target = nextTarget,
                                                    model = nextModel,
                                                )
                                            }
                                        }
                                    },
                                    contentDescription = "每次运行时都开启新聊天",
                                    enabled = canEdit,
                                    testTag = "scheduled-new-chat",
                                )
                            }
                        }

                        // 3. 模型 (shown when Cron target or unset target)
                        if (draft.target !is ScheduledTarget.Heartbeat) {
                            CodexAdvancedCard {
                                CodexInlineRowPicker(
                                    rowLabel = "模型",
                                    value = draft.model,
                                    options = models,
                                    label = { it?.label() ?: "选择真实模型" },
                                    enabled = canEdit && models.isNotEmpty(),
                                    tag = "scheduled-model",
                                    fence = fence,
                                    popupWidth = 260.dp,
                                ) { model ->
                                    if (isCurrent()) repository.updateDraft { it.copy(model = model) }
                                }
                                errors["model"]?.takeIf { state.validationErrors["model"] != null }?.let {
                                    HarnessText(
                                        it,
                                        Modifier.padding(start = 16.dp, end = 16.dp, bottom = 10.dp)
                                            .semantics { testTag = "scheduled-model-error" },
                                        color = colors.Danger,
                                        style = MaterialTheme.typography.bodySmall.copy(fontSize = 12.sp),
                                    )
                                }
                            }
                        }

                        // 4. 强度
                        CodexAdvancedCard {
                            CodexInlineRowPicker(
                                rowLabel = "强度",
                                value = draft.reasoningEffort,
                                options = ScheduledReasoningEffort.entries.toList(),
                                label = { it.codexLabel() },
                                enabled = canEdit,
                                tag = "scheduled-reasoning-effort",
                                fence = fence,
                                popupWidth = 156.dp,
                            ) { effort ->
                                if (isCurrent()) repository.updateDraft { it.copy(reasoningEffort = effort) }
                            }
                        }

                        // 5. 目标 (shown only when multiple real Harness targets exist or target needs explicit selection)
                        if (targets.size > 1 || draft.target == null || errors["target"] != null) {
                            CodexAdvancedCard {
                                CodexInlineRowPicker(
                                    rowLabel = "目标",
                                    value = draft.target,
                                    options = targets,
                                    label = { it?.label() ?: "选择真实目标" },
                                    enabled = canEdit && targets.isNotEmpty(),
                                    tag = "scheduled-target",
                                    fence = fence,
                                    popupWidth = 280.dp,
                                ) { target ->
                                    if (isCurrent()) {
                                        repository.updateDraft { current ->
                                            current.copy(
                                                target = target,
                                                model = when (target) {
                                                    is ScheduledTarget.Heartbeat -> null
                                                    is ScheduledTarget.Cron -> current.model ?: models.firstOrNull()
                                                    null -> current.model
                                                },
                                            )
                                        }
                                    }
                                }
                                errors["target"]?.takeIf { state.validationErrors["target"] != null }?.let {
                                    HarnessText(
                                        it,
                                        Modifier.padding(start = 16.dp, end = 16.dp, bottom = 10.dp)
                                            .semantics { testTag = "scheduled-target-error" },
                                        color = colors.Danger,
                                        style = MaterialTheme.typography.bodySmall.copy(fontSize = 12.sp),
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // Modal Footer — right-aligned buttons only (no extra caption!)
            Row(
                Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp, Alignment.End),
            ) {
                if (isEditing && originalTask != null) {
                    val isActive = originalTask.status == ScheduledTaskStatus.Active
                    val catalogAvailable = originalTask.target in state.context.targets &&
                        (originalTask.model == null || originalTask.model in state.context.models)
                    val blocked = state.effective?.runs.orEmpty().any { it.task.id == originalTask.id && it.blocksTask }
                    val canTogglePause = state.canMutate && (isActive ||
                        (state.executionUnavailableReason == null && catalogAvailable && !blocked))
                    CodexSecondaryPillButton(
                        label = if (isActive) "暂停" else "继续",
                        enabled = canTogglePause,
                        testTag = "scheduled-editor-pause",
                        onClick = { onTogglePause(originalTask.id, isActive) },
                    )
                } else {
                    CodexSecondaryPillButton(
                        label = "取消",
                        enabled = state.mutation == null,
                        testTag = "scheduled-cancel",
                        onClick = onCancel,
                    )
                }
                HarnessTooltipTrigger(
                    text = if (state.canMutate && errors.isEmpty()) null else errors.values.firstOrNull(),
                    scope = state.scope,
                ) { triggerModifier ->
                    Box(triggerModifier) {
                        CodexPrimaryPillButton(
                            label = if (isEditing) "保存" else "创建",
                            enabled = state.canMutate && errors.isEmpty() && isDirty,
                            loading = saving,
                            testTag = "scheduled-save",
                            onClick = onSave,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun CodexTimeRowPicker(
    rowLabel: String,
    schedule: ScheduledRuleDraft,
    calendar: ScheduleCalendar?,
    enabled: Boolean,
    fence: Any,
    onSelect: (TimeSlot) -> Unit,
) {
    val currentHour = schedule.hour.toIntOrNull()?.coerceIn(0, 23) ?: 9
    val currentMin = schedule.minute.toIntOrNull()?.coerceIn(0, 59) ?: 0
    val currentSlot = TimeSlot(currentHour, currentMin)
    val rawZone = schedule.zoneId.trim().ifEmpty { calendar?.displayZoneId?.takeIf { it.isNotBlank() } ?: "UTC" }
    val zoneDisplay = calendar?.zoneDisplayName(rawZone)?.takeIf { it.isNotBlank() } ?: rawZone
    CodexInlineRowPicker(
        rowLabel = rowLabel,
        value = currentSlot,
        options = QUARTER_HOUR_SLOTS,
        label = { it.formatCompact() },
        triggerLabel = { "$zoneDisplay ${it.formatPadded()}" },
        enabled = enabled,
        tag = "scheduled-time-picker",
        fence = fence,
        popupWidth = 164.dp,
        popupMaxHeight = 280.dp,
        onSelect = onSelect,
    )
}

@Composable
private fun CodexInlineNumericRow(
    rowLabel: String,
    value: String,
    unitLabel: String,
    enabled: Boolean,
    testTag: String,
    contentDescription: String,
    onValueChange: (String) -> Unit,
) {
    val colors = HarnessTokens.Colors
    Row(
        Modifier.fillMaxWidth()
            .defaultMinSize(minHeight = 48.dp)
            .padding(horizontal = 16.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        HarnessText(
            rowLabel,
            color = colors.Text,
            style = MaterialTheme.typography.bodyMedium.copy(fontSize = 14.sp, lineHeight = 20.sp),
        )
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            BasicTextField(
                value = value,
                onValueChange = onValueChange,
                enabled = enabled,
                singleLine = true,
                textStyle = MaterialTheme.typography.bodyMedium.copy(
                    fontSize = 14.sp,
                    lineHeight = 20.sp,
                    color = if (enabled) colors.Text else colors.TextDisabled,
                    textAlign = TextAlign.End,
                ),
                cursorBrush = SolidColor(colors.Text),
                modifier = Modifier.width(48.dp).semantics {
                    this.testTag = testTag
                    this.contentDescription = contentDescription
                },
            )
            HarnessText(
                unitLabel,
                color = colors.TextSecondary,
                style = MaterialTheme.typography.bodyMedium.copy(fontSize = 14.sp, lineHeight = 20.sp),
            )
        }
    }
}

@Composable
private fun CodexAdvancedCard(content: @Composable ColumnScope.() -> Unit) {
    val colors = HarnessTokens.Colors
    Column(
        Modifier.fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .border(BorderStroke(1.dp, colors.Border), RoundedCornerShape(14.dp)),
        content = content,
    )
}

@Composable
private fun CodexModalInputBox(
    value: String,
    onValueChange: (String) -> Unit,
    placeholder: String,
    enabled: Boolean,
    singleLine: Boolean,
    isError: Boolean,
    supportingError: String?,
    testTag: String,
    minHeight: androidx.compose.ui.unit.Dp = 48.dp,
    maxHeight: androidx.compose.ui.unit.Dp = 48.dp,
) {
    val colors = HarnessTokens.Colors
    val shape = RoundedCornerShape(if (singleLine) 14.dp else 16.dp)
    val borderColor = if (isError) colors.Danger else colors.Border
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Box(
            Modifier.fillMaxWidth()
                .heightIn(min = minHeight, max = maxHeight)
                .clip(shape)
                .border(BorderStroke(1.dp, borderColor), shape)
                .padding(horizontal = 16.dp, vertical = if (singleLine) 12.dp else 14.dp),
            contentAlignment = if (singleLine) Alignment.CenterStart else Alignment.TopStart,
        ) {
            if (value.isEmpty()) {
                HarnessText(
                    placeholder,
                    color = colors.TextMuted,
                    style = MaterialTheme.typography.bodyMedium.copy(fontSize = 14.sp, lineHeight = 20.sp),
                )
            }
            BasicTextField(
                value = value,
                onValueChange = onValueChange,
                enabled = enabled,
                singleLine = singleLine,
                textStyle = MaterialTheme.typography.bodyMedium.copy(
                    fontSize = 14.sp,
                    lineHeight = 20.sp,
                    color = if (enabled) colors.Text else colors.TextDisabled,
                ),
                cursorBrush = SolidColor(colors.Text),
                modifier = Modifier.fillMaxWidth().semantics {
                    this.testTag = testTag
                    contentDescription = placeholder
                },
            )
        }
        if (supportingError != null) {
            HarnessText(
                supportingError,
                color = colors.Danger,
                style = MaterialTheme.typography.bodySmall.copy(fontSize = 12.sp),
            )
        }
    }
}

private fun deriveScheduledTaskName(prompt: String): String =
    prompt.lineSequence()
        .map { it.trim() }
        .firstOrNull { it.isNotEmpty() }
        ?.take(80)
        .orEmpty()

private data class TimeSlot(val hour: Int, val minute: Int) {
    fun formatPadded(): String = "${hour.toString().padStart(2, '0')}:${minute.toString().padStart(2, '0')}"
    fun formatCompact(): String = "$hour:${minute.toString().padStart(2, '0')}"
}

private val QUARTER_HOUR_SLOTS: List<TimeSlot> = buildList {
    for (h in 0..23) {
        for (m in listOf(0, 15, 30, 45)) {
            add(TimeSlot(h, m))
        }
    }
}

internal fun ScheduledNotificationPolicy.codexLabel(): String = when (this) {
    ScheduledNotificationPolicy.ImportantUpdates -> "重要更新"
    ScheduledNotificationPolicy.FailuresOnly -> "仅限未成功运行"
}

internal fun ScheduledReasoningEffort.codexLabel(): String = when (this) {
    ScheduledReasoningEffort.Light -> "轻度"
    ScheduledReasoningEffort.Medium -> "中"
    ScheduledReasoningEffort.High -> "高"
    ScheduledReasoningEffort.VeryHigh -> "极高"
    ScheduledReasoningEffort.Max -> "Max"
    ScheduledReasoningEffort.Ultra -> "Ultra"
}

internal fun ScheduledCustomUnit.codexRepeatLabel(): String = when (this) {
    ScheduledCustomUnit.Hourly -> "每小时"
    ScheduledCustomUnit.Daily -> "每天"
    ScheduledCustomUnit.Weekly -> "每周"
}

internal fun ScheduledCustomUnit.codexUnitSuffix(): String = when (this) {
    ScheduledCustomUnit.Hourly -> "小时"
    ScheduledCustomUnit.Daily -> "天"
    ScheduledCustomUnit.Weekly -> "周"
}

internal fun ScheduledTaskStatus.label(): String = when (this) {
    ScheduledTaskStatus.Paused -> "已暂停"
    ScheduledTaskStatus.Active -> "已开启"
}

internal fun ScheduledRunPhase.label(): String = when (this) {
    ScheduledRunPhase.Claimed -> "已认领"
    ScheduledRunPhase.CreatingSession -> "正在创建会话"
    ScheduledRunPhase.SessionCreated -> "会话已创建"
    ScheduledRunPhase.Dispatching -> "正在投递"
    ScheduledRunPhase.Accepted -> "已接收"
    ScheduledRunPhase.Succeeded -> "已成功"
    ScheduledRunPhase.Failed -> "已失败"
    ScheduledRunPhase.Blocked -> "受阻"
    ScheduledRunPhase.Incomplete -> "未完成"
    ScheduledRunPhase.Interrupted -> "已中断"
    ScheduledRunPhase.Aborted -> "已终止"
    ScheduledRunPhase.Rejected -> "已拒绝"
    ScheduledRunPhase.Unknown -> "结果未知"
    ScheduledRunPhase.Withdrawn -> "已安全撤回"
}

internal fun ScheduledModelRef.label(): String = "$providerId / $modelId"

internal fun ScheduledTarget.label(): String = when (this) {
    is ScheduledTarget.Heartbeat -> "跟进会话 ${sessionId.value}"
    is ScheduledTarget.Cron -> when (val d = destination) {
        ScheduledDestination.Projectless -> "独立任务 · 无项目"
        is ScheduledDestination.Cwd -> "独立任务 · ${d.path}"
    }
}

internal fun ScheduledFrequency.label(): String = when (this) {
    ScheduledFrequency.Hourly -> "每小时"
    ScheduledFrequency.Daily -> "每天"
    ScheduledFrequency.Weekdays -> "工作日"
    ScheduledFrequency.Weekly -> "每周"
    ScheduledFrequency.Custom -> "自定义"
}

internal fun ScheduledFrequency.codexLabel(): String = when (this) {
    ScheduledFrequency.Hourly -> "运行频率"
    ScheduledFrequency.Daily -> "每天"
    ScheduledFrequency.Weekdays -> "工作日"
    ScheduledFrequency.Weekly -> "每周"
    ScheduledFrequency.Custom -> "自定义"
}

internal fun ScheduledWeekday.label(): String =
    listOf("星期一", "星期二", "星期三", "星期四", "星期五", "星期六", "星期日")[ordinal]

internal fun ScheduledRule.label(): String = when (this) {
    is ScheduledRule.Hourly -> "每 $intervalHours 小时（固定时长）"
    is ScheduledRule.Daily -> "每天 $hour:${minute.toString().padStart(2, '0')} · $zoneId"
    is ScheduledRule.Weekdays -> "工作日 $hour:${minute.toString().padStart(2, '0')} · $zoneId"
    is ScheduledRule.Weekly -> "${day.label()} $hour:${minute.toString().padStart(2, '0')} · $zoneId"
    is ScheduledRule.Custom -> when (unit) {
        ScheduledCustomUnit.Hourly -> "每 $interval 小时（整点后 $minute 分）"
        ScheduledCustomUnit.Daily -> "每 $interval 天 $hour:${minute.toString().padStart(2, '0')} · $zoneId"
        ScheduledCustomUnit.Weekly -> "每 $interval 周 ${day.label()} $hour:${minute.toString().padStart(2, '0')} · $zoneId"
    }
}
