package im.hikaru.harness.client.git

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import im.hikaru.harness.client.connection.SessionSummary
import im.hikaru.harness.client.page.*
import im.hikaru.harness.client.settings.*
import im.hikaru.harness.ui.foundation.*

/**
 * Codex-aligned `设置 -> 工作树` page (`worktrees-top.png`):
 * - Section 1: `创建与清理` (worktree root, pre-create fetch, auto-cleanup + confirm dialog, retain count)
 * - Section 2: `托管的工作树` with right-aligned `↻` ghost icon refresh, clean repo header,
 *   worktree rows (path, branch, known conversations, new chat, pin/archive when available, delete).
 */
@Composable
public fun WorktreesPage(
    controller: GitController,
    modifier: Modifier = Modifier,
    managedController: ManagedWorktreeController? = null,
    worktreeSettings: WorktreeSettingsState? = null,
    onSaveWorktreeSettings: (WorktreeSettings) -> Unit = {},
    sessions: List<SessionSummary> = emptyList(),
    onOpenSession: (SessionSummary) -> Unit = {},
    onNewChatInWorktree: (String) -> Unit = {},
    directoryPicker: (@Composable () -> Unit)? = null,
) {
    val state by controller.state.collectAsState()
    val currentRepository = (state.repository as? GitRead.Ready<GitRepository>)?.value
    // Render fence precedes the asynchronous bind: never paint a previous owner's inventory.
    val managedState = managedController?.let { managed ->
        val observed by managed.state.collectAsState()
        if (observed.repository == currentRepository) observed else ManagedWorktreeState(repository = currentRepository)
    }
    LaunchedEffect(managedController, currentRepository) { managedController?.bind(currentRepository) }
    GitPageToasts(modifier) {
        SettingsFormFrame("工作树", "worktrees-page", subtitle = "管理项目的独立工作副本") {
            WorktreeCreationAndCleanupSection(worktreeSettings, onSaveWorktreeSettings)
            ManagedWorktreeInventorySection(
                gitController = controller,
                gitState = state,
                managedController = managedController,
                managedState = managedState,
                sessions = sessions,
                onOpenSession = onOpenSession,
                onNewChatInWorktree = onNewChatInWorktree,
                directoryPicker = directoryPicker,
            )
        }
    }
}

/**
 * Codex `settings.worktrees.preferences.title` ("创建与清理"):
 * unified flat frameless settings section matching live Codex `worktrees-top.png`
 * (`8dp` filled inputs with blur/Enter auto-save, no standing save-button clutter).
 */
@Composable
internal fun WorktreeCreationAndCleanupSection(
    state: WorktreeSettingsState?,
    onSave: (WorktreeSettings) -> Unit,
) {
    SettingsFormSection("创建与清理") {
        if (state == null) {
            Box(Modifier.fillMaxWidth().padding(vertical = 14.dp)) {
                HarnessText(
                    "工作树设置服务不可用。",
                    Modifier.testTag("worktree-root-unavailable"),
                    color = HarnessTokens.Colors.TextMuted,
                    style = MaterialTheme.typography.bodySmall.copy(fontSize = 13.sp, lineHeight = 18.sp),
                )
            }
            return@SettingsFormSection
        }

        val settings = state.settings
        val toasts = LocalHarnessToastState.current
        var pendingSave by remember { mutableStateOf<Triple<Long, WorktreeSettings, String>?>(null) }
        val saveSettings: (WorktreeSettings, String) -> Unit = { next, message ->
            pendingSave = Triple(state.saveRevision, next, message)
            onSave(next)
        }
        LaunchedEffect(state.saveRevision, state.saving, state.saveError, pendingSave, toasts) {
            val pending = pendingSave ?: return@LaunchedEffect
            if (!state.saving) {
                if (state.saveError != null) {
                    toasts?.show(state.saveError, isError = true)
                    pendingSave = null
                } else if (state.saveRevision > pending.first && settings == pending.second) {
                    toasts?.show(pending.third)
                    pendingSave = null
                }
            }
        }

        // Row 1: Worktree root (`settings.git.worktreeRoot.label`)
        val savedRoot = settings.root
        var rootDraft by remember(state.loaded, savedRoot) { mutableStateOf(savedRoot) }
        val rootError = worktreeRootError(rootDraft)
        val rootChanged = worktreeRootValue(rootDraft) != worktreeRootValue(savedRoot)
        val commitRoot = {
            if (state.canEdit && rootChanged && rootError == null) {
                saveSettings(settings.copy(root = worktreeRootValue(rootDraft)), "已保存工作树根目录。")
            }
        }
        SettingsFormRow("工作树根目录", "留空以使用默认位置", showDivider = true) {
            Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(4.dp)) {
                CodexSettingsTextField(
                    value = rootDraft,
                    onValueChange = { rootDraft = it },
                    placeholder = "留空以使用默认位置",
                    enabled = state.canEdit,
                    isError = rootError != null,
                    testTag = "worktree-root-input",
                    contentDescription = "工作树根目录",
                    modifier = Modifier.width(264.dp),
                    onCommit = commitRoot,
                )
                rootError?.let {
                    HarnessText(
                        it,
                        color = HarnessTokens.Colors.Danger,
                        style = MaterialTheme.typography.bodySmall.copy(fontSize = 12.sp, lineHeight = 16.sp),
                    )
                }
            }
        }

        // Row 2: Fetch before creating worktrees
        SettingsFormRow(
            "创建工作树前获取远程更新",
            "创建工作树前，检查远程仓库是否有更新的提交",
            modifier = Modifier.testTag("worktree-upstream-refresh-label"),
            showDivider = true,
        ) {
            HarnessSwitch(
                checked = settings.upstreamRefreshMode == WorktreeUpstreamRefreshMode.BestEffort,
                onCheckedChange = { next ->
                    saveSettings(
                        settings.copy(
                            upstreamRefreshMode = if (next) WorktreeUpstreamRefreshMode.BestEffort
                            else WorktreeUpstreamRefreshMode.Never,
                        ),
                        if (next) "上游刷新已启用" else "上游刷新已禁用",
                    )
                },
                contentDescription = "创建工作树前获取远程更新",
                enabled = state.canEdit,
                testTag = "worktree-upstream-refresh-switch",
            )
        }

        // Row 3: Automatically delete old worktrees
        var confirmDisable by remember(settings.autoCleanupEnabled) { mutableStateOf(false) }
        SettingsFormRow(
            "自动删除旧工作树",
            "先保存一份恢复快照",
            modifier = Modifier.testTag("worktree-auto-cleanup-label"),
            showDivider = true,
        ) {
            HarnessSwitch(
                checked = settings.autoCleanupEnabled,
                onCheckedChange = { next ->
                    if (next) saveSettings(settings.copy(autoCleanupEnabled = true), "自动删除功能已启用")
                    else confirmDisable = true
                },
                contentDescription = "自动删除旧工作树",
                enabled = state.canEdit,
                testTag = "worktree-auto-cleanup-switch",
            )
        }

        // Row 4: Worktrees to keep (`settings.worktrees.keepCount.retainLabel`)
        val savedKeep = settings.keepCount.toString()
        var keepDraft by remember(state.loaded, savedKeep) { mutableStateOf(savedKeep) }
        val keepError = keepCountError(keepDraft)
        val keepChanged = keepCountValue(keepDraft) != settings.keepCount
        val commitKeep = {
            if (state.canEdit && keepChanged && keepError == null) {
                keepCountValue(keepDraft)?.let {
                    saveSettings(settings.copy(keepCount = it), "已保存自动删除限制")
                }
            }
        }
        SettingsFormRow(
            "保留的工作树数量",
            "自动清理较旧工作树前保留的工作树数量。",
            modifier = Modifier.testTag("worktree-keep-count-label"),
            showDivider = false,
        ) {
            Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(4.dp)) {
                CodexSettingsTextField(
                    value = keepDraft,
                    onValueChange = { keepDraft = it },
                    placeholder = "15",
                    enabled = state.canEdit,
                    isError = keepError != null,
                    testTag = "worktree-keep-count-input",
                    contentDescription = "保留的工作树数量",
                    modifier = Modifier.width(96.dp),
                    onCommit = commitKeep,
                )
                keepError?.let {
                    HarnessText(
                        it,
                        color = HarnessTokens.Colors.Danger,
                        style = MaterialTheme.typography.bodySmall.copy(fontSize = 12.sp, lineHeight = 16.sp),
                    )
                }
            }
        }

        state.loadError?.let {
            Box(Modifier.fillMaxWidth().padding(bottom = 12.dp)) {
                HarnessText(
                    it,
                    Modifier.testTag("worktree-root-load-error"),
                    color = HarnessTokens.Colors.Danger,
                    style = MaterialTheme.typography.bodySmall.copy(fontSize = 12.sp),
                )
            }
        }

        HarnessConfirmDialog(
            visible = confirmDisable,
            onDismissRequest = { confirmDisable = false },
            title = "关闭工作树自动删除功能？",
            description = "旧工作树会一直保留在磁盘上，直至你将其删除",
            cancelLabel = "取消",
            confirmLabel = "关闭",
            submitState = HarnessConfirmSubmitState.Ready,
            onCancel = { confirmDisable = false },
            onConfirm = {
                confirmDisable = false
                saveSettings(settings.copy(autoCleanupEnabled = false), "自动删除功能已禁用")
            },
            testTag = "worktree-auto-cleanup-confirm",
        )
    }
}

@Composable
private fun ManagedWorktreeInventorySection(
    gitController: GitController,
    gitState: GitState,
    managedController: ManagedWorktreeController?,
    managedState: ManagedWorktreeState?,
    sessions: List<SessionSummary>,
    onOpenSession: (SessionSummary) -> Unit,
    onNewChatInWorktree: (String) -> Unit,
    directoryPicker: (@Composable () -> Unit)?,
) {
    var pendingRemoval by remember(managedController) { mutableStateOf<ManagedWorktreeRemovalPlan?>(null) }
    val colors = HarnessTokens.Colors
    val refreshEnabled = if (managedController != null && managedState != null) {
        gitState.pageReady && managedState.canRefresh && managedState.phase != ManagedWorktreePhase.Loading
    } else {
        gitState.canRefresh && gitState.pageCanRead
    }
    val onRefresh: () -> Unit = {
        if (managedController != null && managedState != null) managedController.refresh()
        else gitController.refresh()
    }

    SettingsFormSection(
        title = "托管的工作树",
        trailing = {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (directoryPicker != null) directoryPicker()
                CodexSettingsIconButton(
                    icon = HarnessIconName.Refresh,
                    contentDescription = "刷新",
                    onClick = onRefresh,
                    enabled = refreshEnabled,
                    testTag = if (managedController != null) "managed-refresh" else "git-refresh",
                )
            }
        },
    ) {
        Column(Modifier.fillMaxWidth().padding(vertical = 12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            gitState.unavailableReason?.let {
                HarnessText(
                    it,
                    Modifier.testTag("git-unavailable"),
                    color = colors.TextMuted,
                    style = MaterialTheme.typography.bodySmall.copy(fontSize = 13.sp, lineHeight = 18.sp),
                )
                return@Column
            }

            if (managedController != null && managedState != null) {
                when (managedState.phase) {
                    ManagedWorktreePhase.Unbound -> HarnessText(
                        "尚无工作树",
                        Modifier.testTag("managed-unbound"),
                        color = colors.TextMuted,
                        style = MaterialTheme.typography.bodySmall.copy(fontSize = 13.sp, lineHeight = 18.sp),
                    )
                    ManagedWorktreePhase.Loading -> HarnessText(
                        "正在获取工作树详细信息…",
                        Modifier.testTag("managed-loading"),
                        color = colors.TextMuted,
                        style = MaterialTheme.typography.bodySmall.copy(fontSize = 13.sp, lineHeight = 18.sp),
                    )
                    ManagedWorktreePhase.Error -> HarnessText(
                        managedState.message ?: "无法加载工作树",
                        Modifier.testTag("managed-error"),
                        color = colors.Danger,
                        style = MaterialTheme.typography.bodySmall.copy(fontSize = 13.sp, lineHeight = 18.sp),
                    )
                    ManagedWorktreePhase.Unavailable -> HarnessText(
                        managedState.message ?: "无法加载工作树",
                        Modifier.testTag("managed-unavailable"),
                        color = colors.TextMuted,
                        style = MaterialTheme.typography.bodySmall.copy(fontSize = 13.sp, lineHeight = 18.sp),
                    )
                    ManagedWorktreePhase.Ready -> Unit
                }
                if (managedState.stale) {
                    HarnessText(
                        "上次观察已过期。",
                        Modifier.testTag("managed-stale"),
                        color = colors.TextMuted,
                        style = MaterialTheme.typography.bodySmall.copy(fontSize = 12.sp, lineHeight = 16.sp),
                    )
                }
                managedState.inventory?.let { inventory ->
                    val verified = managedState.phase == ManagedWorktreePhase.Ready && !managedState.stale
                    if (verified && inventory.entries.isEmpty()) {
                        HarnessText(
                            "尚无工作树",
                            Modifier.testTag("managed-empty"),
                            color = colors.TextMuted,
                            style = MaterialTheme.typography.bodySmall.copy(fontSize = 13.sp, lineHeight = 18.sp),
                        )
                    } else if (inventory.entries.isNotEmpty()) {
                        RepoGroupHeader(
                            repoRoot = inventory.repository.root,
                            count = inventory.entries.size,
                        )
                        GitPageList("managed-inventory-list") {
                            inventory.entries.forEachIndexed { index, entry ->
                                if (index > 0) HorizontalDivider(thickness = 1.dp, color = colors.BorderSubtle)
                                ManagedWorktreeRow(
                                    entry = entry,
                                    verified = verified,
                                    pageReady = gitState.pageReady,
                                    state = managedState,
                                    controller = managedController,
                                    sessions = sessions,
                                    onOpenSession = onOpenSession,
                                    onNewChatInWorktree = onNewChatInWorktree,
                                    onRequestDelete = { pendingRemoval = it },
                                )
                            }
                        }
                    }
                    managedState.removalReceipt?.let { receipt ->
                        HarnessText(
                            when (receipt) {
                                is ManagedWorktreeRemovalReceipt.Removed -> "工作树已删除。"
                                is ManagedWorktreeRemovalReceipt.Blocked -> receipt.reason
                                is ManagedWorktreeRemovalReceipt.Unsupported -> receipt.reason
                                is ManagedWorktreeRemovalReceipt.Failed -> receipt.reason
                                is ManagedWorktreeRemovalReceipt.UnknownOutcome -> receipt.reason
                            },
                            Modifier.testTag("managed-removal-receipt"),
                            color = colors.TextMuted,
                            style = MaterialTheme.typography.bodySmall.copy(fontSize = 12.sp),
                        )
                    }
                }
            } else {
                // Render confirmed repository header immediately once repository discovery succeeds,
                // even while worktree listing is still loading.
                val readyRepo = (gitState.repository as? GitRead.Ready<GitRepository>)?.value
                val readyWorktrees = (gitState.worktrees as? GitRead.Ready<List<GitWorktree>>)?.value
                if (readyRepo != null) {
                    RepoGroupHeader(repoRoot = readyRepo.root, count = readyWorktrees?.size ?: 0)
                }
                // Fallback when managedController is absent: render clean read-only local worktrees list
                when (val read = gitState.worktrees) {
                    GitRead.Unselected -> HarnessText(
                        "尚无工作树",
                        Modifier.testTag("git-worktrees-empty"),
                        color = colors.TextMuted,
                        style = MaterialTheme.typography.bodySmall.copy(fontSize = 13.sp, lineHeight = 18.sp),
                    )
                    GitRead.Loading -> HarnessText(
                        "正在获取工作树详细信息…",
                        Modifier.testTag("git-loading"),
                        color = colors.TextMuted,
                        style = MaterialTheme.typography.bodySmall.copy(fontSize = 13.sp, lineHeight = 18.sp),
                    )
                    is GitRead.Failed -> HarnessText(
                        read.failure.message.ifBlank { "无法加载工作树" },
                        Modifier.testTag("git-error"),
                        color = colors.Danger,
                        style = MaterialTheme.typography.bodySmall.copy(fontSize = 13.sp, lineHeight = 18.sp),
                    )
                    is GitRead.Ready -> {
                        val worktrees = read.value
                        if (worktrees.isEmpty()) {
                            HarnessText(
                                "尚无工作树",
                                Modifier.testTag("git-worktrees-empty"),
                                color = colors.TextMuted,
                                style = MaterialTheme.typography.bodySmall.copy(fontSize = 13.sp, lineHeight = 18.sp),
                            )
                        } else {
                            GitPageList("git-worktrees-list") {
                                worktrees.forEachIndexed { index, worktree ->
                                    if (index > 0) HorizontalDivider(thickness = 1.dp, color = colors.BorderSubtle)
                                    LocalWorktreeRow(
                                        worktree = worktree,
                                        pageReady = gitState.pageReady,
                                        sessions = sessions,
                                        onOpenSession = onOpenSession,
                                        onNewChatInWorktree = onNewChatInWorktree,
                                        onSelectWorktree = { gitController.selectWorktree(worktree.path) },
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    pendingRemoval?.let { plan ->
        HarnessConfirmDialog(
            visible = true,
            onDismissRequest = { pendingRemoval = null },
            title = "要删除此工作树吗？",
            description = "此操作将删除 ${plan.root} 中的工作树文件，并归档以该工作树为工作空间的聊天。未提交的更改可能会丢失。",
            cancelLabel = "取消",
            confirmLabel = "删除工作树",
            submitState = if (managedState?.removalBusy == true) HarnessConfirmSubmitState.Submitting else HarnessConfirmSubmitState.Ready,
            onCancel = { pendingRemoval = null },
            onConfirm = { pendingRemoval = null; managedController?.remove(plan, gitState.pageReady) },
            intent = HarnessConfirmIntent.Destructive,
            testTag = "managed-remove-dialog",
        )
    }
}

@Composable
private fun RepoGroupHeader(repoRoot: String, count: Int) {
    val repoName = repoRoot.trimEnd('/').substringAfterLast('/').ifBlank { repoRoot }
    Row(
        Modifier.fillMaxWidth().padding(top = 4.dp, bottom = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(1.dp)) {
            HarnessText(
                repoName,
                color = HarnessTokens.Colors.Text,
                style = MaterialTheme.typography.bodyMedium.copy(fontSize = 13.sp, fontWeight = FontWeight.Medium),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            HarnessText(
                repoRoot,
                Modifier.testTag("git-repository-root"),
                color = HarnessTokens.Colors.TextMuted,
                style = MaterialTheme.typography.bodySmall.copy(fontSize = 11.5.sp, lineHeight = 15.sp),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        HarnessText(
            "$count 个工作树",
            color = HarnessTokens.Colors.TextMuted,
            style = MaterialTheme.typography.bodySmall.copy(fontSize = 12.sp),
        )
    }
}

@Composable
private fun ManagedWorktreeRow(
    entry: ManagedWorktreeEntry,
    verified: Boolean,
    pageReady: Boolean,
    state: ManagedWorktreeState,
    controller: ManagedWorktreeController,
    sessions: List<SessionSummary>,
    onOpenSession: (SessionSummary) -> Unit,
    onNewChatInWorktree: (String) -> Unit,
    onRequestDelete: (ManagedWorktreeRemovalPlan) -> Unit,
) {
    val colors = HarnessTokens.Colors
    val branchLabel = entry.worktree?.let { actual ->
        actual.branch?.let(::gitRefLabel) ?: if (actual.detached) "Detached HEAD" else entry.root.substringAfterLast('/')
    } ?: entry.root.substringAfterLast('/')
    val canNewChat = verified && pageReady && entry.worktree?.let { !it.bare && !it.prunable } == true
    val removalPlan = (entry.removal as? ManagedWorktreeRemovalRead.Available)?.plan
    val canDelete = removalPlan != null && verified && state.canRemove(entry.root) && pageReady

    Column(
        Modifier.fillMaxWidth().semantics {}.padding(vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Row(
            Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                HarnessText(
                    branchLabel,
                    Modifier.testTag("managed-branch"),
                    color = colors.Text,
                    style = MaterialTheme.typography.bodyMedium.copy(
                        fontSize = 14.sp,
                        lineHeight = 20.sp,
                        fontWeight = FontWeight.Medium,
                    ),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                GitPageValue(entry.root, "managed-worktree-path", muted = true)
            }
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                CodexSettingsIconButton(
                    icon = HarnessIconName.NewChat,
                    contentDescription = "在此工作树中新建聊天",
                    onClick = { onNewChatInWorktree(entry.root) },
                    enabled = canNewChat,
                    testTag = "managed-worktree-new-chat",
                )
                if (removalPlan != null) {
                    CodexSettingsIconButton(
                        icon = HarnessIconName.Trash,
                        contentDescription = "删除工作树",
                        onClick = { onRequestDelete(removalPlan) },
                        enabled = canDelete,
                        danger = true,
                        testTag = "managed-remove",
                    )
                }
            }
        }

        WorktreeConversations(entry.root, sessions, onOpenSession)

        // Show compact pin/archive toggles only for real observed sessions when those services are available
        val observation = entry.sessionObservation
        val inventory = state.inventory
        if (observation != null && observation.sessions.isNotEmpty() && verified && inventory != null) {
            val pinRead = inventory.pinRead as? ManagedWorktreePinRead.Available
            val archiveRead = inventory.archiveRead as? ManagedWorktreeChatArchiveRead.Available
            if (pinRead != null || archiveRead != null) {
                observation.sessions.forEach { observed ->
                    val key = observed.pinKey ?: return@forEach
                    val pinAvailable = pinRead != null && inventory.owner == observation.owner &&
                        pinRead.owner == observation.owner && key.id == observed.id &&
                        observation.status == ManagedSessionObservationStatus.Observed
                    val pinned = pinAvailable && key in pinRead!!.snapshot.pins
                    val archiveAvailable = archiveRead != null && inventory.owner == observation.owner &&
                        archiveRead.owner == observation.owner && key.id == observed.id &&
                        observation.status == ManagedSessionObservationStatus.Observed
                    val archiveKey = ChatArchiveKey(key.id, key.headerFingerprint)
                    val archived = archiveAvailable && archiveKey in archiveRead!!.snapshot.archived
                    Row(
                        Modifier.fillMaxWidth().padding(start = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        HarnessText(
                            observed.id,
                            Modifier.weight(1f).testTag("managed-session-id"),
                            color = colors.TextMuted,
                            style = MaterialTheme.typography.bodySmall.copy(fontSize = 12.sp),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        if (pinRead != null) {
                            CodexSettingsPillButton(
                                text = if (pinned) "取消固定聊天" else "固定聊天",
                                onClick = { controller.setPinned(entry.root, key, !pinned, pageReady) },
                                enabled = pageReady && pinAvailable && state.canPin(entry.root, key),
                                height = 26.dp,
                                testTag = "managed-session-pin-toggle",
                            )
                        }
                        if (archiveRead != null) {
                            CodexSettingsPillButton(
                                text = if (archived) "取消归档聊天" else "归档聊天",
                                onClick = { controller.setArchived(entry.root, archiveKey, !archived, pageReady) },
                                enabled = pageReady && archiveAvailable && state.canArchive(entry.root, archiveKey),
                                height = 26.dp,
                                testTag = "managed-session-archive-toggle",
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun LocalWorktreeRow(
    worktree: GitWorktree,
    pageReady: Boolean,
    sessions: List<SessionSummary>,
    onOpenSession: (SessionSummary) -> Unit,
    onNewChatInWorktree: (String) -> Unit,
    onSelectWorktree: () -> Unit,
) {
    val colors = HarnessTokens.Colors
    val branchLabel = when {
        worktree.bare -> "Bare repository"
        worktree.detached -> "Detached HEAD"
        else -> worktree.branch?.let(::gitRefLabel) ?: worktree.path.substringAfterLast('/')
    }
    val usable = pageReady && !worktree.bare && !worktree.prunable

    Column(
        Modifier.fillMaxWidth().semantics {}.padding(vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Row(
            Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                HarnessText(
                    branchLabel,
                    Modifier.testTag("git-worktree-branch"),
                    color = colors.Text,
                    style = MaterialTheme.typography.bodyMedium.copy(
                        fontSize = 14.sp,
                        lineHeight = 20.sp,
                        fontWeight = FontWeight.Medium,
                    ),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                GitPageValue(worktree.path, "git-worktree-path", muted = true)
            }
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                CodexSettingsIconButton(
                    icon = HarnessIconName.NewChat,
                    contentDescription = "在此工作树中新建聊天",
                    onClick = { onNewChatInWorktree(worktree.path) },
                    enabled = usable,
                    testTag = "git-worktree-new-chat",
                )
                CodexSettingsPillButton(
                    text = "切换",
                    onClick = onSelectWorktree,
                    enabled = usable,
                    height = 28.dp,
                    testTag = "git-worktree-select",
                )
            }
        }
        WorktreeConversations(worktree.path, sessions, onOpenSession)
    }
}

/**
 * Codex `settings.worktrees.row.conversations` (已知对话): the current Host's already-loaded sessions
 * whose cwd matches this worktree directory.
 */
@Composable
private fun WorktreeConversations(root: String, sessions: List<SessionSummary>, onOpenSession: (SessionSummary) -> Unit) {
    val dir = root.trimEnd('/')
    val matching = remember(root, sessions) { worktreeConversations(root, sessions) }
    if (matching.isEmpty()) return
    val colors = HarnessTokens.Colors
    val isDark = colors.Canvas.luminance() < 0.5f
    Column(
        Modifier.fillMaxWidth().testTag("worktree-conversations-$dir"),
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        matching.forEach { session ->
            key(session.id) {
                val interaction = remember { MutableInteractionSource() }
                val hovered by interaction.collectIsHoveredAsState()
                val rowBg = if (hovered) colors.Text.copy(alpha = if (isDark) 0.08f else 0.05f) else Color.Transparent
                Row(
                    Modifier.fillMaxWidth()
                        .clip(RoundedCornerShape(8.dp))
                        .background(rowBg)
                        .hoverable(interaction)
                        .clickable(interactionSource = interaction, indication = null, role = Role.Button) {
                            onOpenSession(session)
                        }
                        .testTag("worktree-conversation-${session.id.value}")
                        .padding(horizontal = 8.dp, vertical = 5.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    HarnessText(
                        session.id.value,
                        Modifier.weight(1f),
                        color = colors.TextSecondary,
                        style = MaterialTheme.typography.bodySmall.copy(fontSize = 13.sp, lineHeight = 18.sp),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    HarnessIcon(HarnessIconName.ChevronRight, size = 12.dp, tint = colors.TextMuted)
                }
            }
        }
    }
}

/** Standalone Git pages share the application's toast host when available. */
@Composable
private fun GitPageToasts(modifier: Modifier, content: @Composable () -> Unit) {
    val applicationToasts = LocalHarnessToastState.current
    val localToasts = rememberHarnessToastState()
    CompositionLocalProvider(LocalHarnessToastState provides (applicationToasts ?: localToasts)) {
        Box(modifier) {
            content()
            if (applicationToasts == null) HarnessToastHost(localToasts, Modifier.align(Alignment.TopCenter))
        }
    }
}
