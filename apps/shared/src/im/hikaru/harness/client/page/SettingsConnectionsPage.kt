package im.hikaru.harness.client.page

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.semantics.testTag
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import im.hikaru.contracts.harness.identity.HostDescription
import im.hikaru.contracts.harness.identity.HostId
import im.hikaru.contracts.harness.protocol.ProtocolVersion
import im.hikaru.harness.client.connection.ConnectionTransport
import im.hikaru.harness.client.connection.ConnectionsPhase
import im.hikaru.harness.client.connection.ConnectionsState
import im.hikaru.harness.ui.foundation.HarnessDialog
import im.hikaru.harness.ui.foundation.HarnessErrorState
import im.hikaru.harness.ui.foundation.HarnessIconName
import im.hikaru.harness.ui.foundation.HarnessLoadingState
import im.hikaru.harness.ui.foundation.HarnessText
import im.hikaru.harness.ui.foundation.HarnessTokens

/** Controlled page: describe/discovery, lifecycle and actions belong to the connection owner. */
@Composable
public fun SettingsConnectionsPage(
    state: ConnectionsState,
    onRefresh: () -> Unit,
    onSelectHost: (HostDescription) -> Unit,
) {
    // Keep an identity, never a DTO snapshot. The exposed connection scope resets the dialog.
    var detailsTarget by remember(state.scope, state.transport, state.currentHost?.hostId) {
        mutableStateOf<ConnectionsDetailsTarget?>(null)
    }
    val detailsHost = detailsTarget?.let { target ->
        if (target.fromDiscovery) state.hosts.firstOrNull { it.hostId == target.hostId }
        else state.currentHost?.takeIf { it.hostId == target.hostId }
    }
    LaunchedEffect(detailsTarget, detailsHost?.hostId) {
        if (detailsHost == null) detailsTarget = null
    }
    val refresh: () -> Unit = { if (state.canRefresh) onRefresh() }

    Box(Modifier.fillMaxSize().semantics { testTag = "settings-connections-page" }) {
        SettingsFormFrame(
            title = "连接",
            testTag = "settings-connections-title",
        ) {
            SettingsFormSection(
                title = "当前连接",
                trailing = {
                    CodexSettingsIconButton(
                        icon = HarnessIconName.Refresh,
                        contentDescription = if (state.refreshing) "刷新中" else "刷新",
                        onClick = refresh,
                        enabled = state.canRefresh,
                        testTag = "connections-refresh",
                    )
                },
            ) {
                SettingsFormCard {
                    val currentHost = state.currentHost
                    SettingsFormRow(
                        label = state.transport.label,
                        description = currentHost?.let {
                            "${it.displayName} · ${state.phase.label}\n${connectionsHostMetadata(it)}"
                        } ?: "尚无当前 Host 信息。 · ${state.phase.label}",
                        showDivider = false,
                    ) {
                        if (currentHost != null && state.hosts.none { it.hostId == currentHost.hostId }) {
                            ConnectionsDetailsButton(currentHost) {
                                detailsTarget = ConnectionsDetailsTarget(currentHost.hostId, fromDiscovery = false)
                            }
                        }
                    }
                }
            }

            SettingsFormSection("已发现的编程 Host") {
                state.error?.let { message ->
                    Column(Modifier.fillMaxWidth().padding(vertical = 12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        HarnessErrorState(message = message)
                        CodexSettingsPillButton(
                            text = "重试",
                            onClick = refresh,
                            enabled = state.canRefresh,
                            testTag = "connections-retry",
                        )
                    }
                }
                if (state.busy) {
                    Box(Modifier.fillMaxWidth().padding(vertical = 12.dp)) {
                        HarnessLoadingState(
                            message = when {
                                state.refreshing -> if (state.transport == ConnectionTransport.Local)
                                    "正在读取本机 Host 信息…" else "正在刷新 Host 列表…"
                                else -> state.phase.label + "…"
                            },
                        )
                    }
                }
                if (state.hosts.isEmpty()) {
                    if (!state.busy) {
                        Box(Modifier.fillMaxWidth().padding(vertical = 16.dp)) {
                            HarnessText(
                                "未找到设备连接。",
                                color = HarnessTokens.Colors.TextMuted,
                                style = MaterialTheme.typography.bodySmall.copy(fontSize = 13.sp, lineHeight = 18.sp),
                            )
                        }
                    }
                } else {
                    SettingsFormCard {
                        state.hosts.forEachIndexed { index, host ->
                            key(host.hostId) {
                                val isCurrent = host.hostId == state.currentHost?.hostId
                                val isOnline = isCurrent && state.phase == ConnectionsPhase.Online
                                val compatible = host.protocolVersion.major == ProtocolVersion.Current.major
                                val hostStatus = if (!compatible) "协议不兼容，无法连接"
                                else if (isCurrent) "当前 Host · ${state.phase.label}"
                                else "已发现 · 不代表在线"
                                Column(
                                    Modifier.fillMaxWidth().semantics {
                                        testTag = "connections-host-${host.hostId.value}"
                                        stateDescription = hostStatus
                                    },
                                ) {
                                    SettingsFormRow(
                                        label = host.displayName,
                                        description = "${connectionsHostMetadata(host)}\n$hostStatus",
                                        showDivider = index < state.hosts.lastIndex,
                                    ) {
                                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                            if (state.transport == ConnectionTransport.Relay) {
                                                val canSelect = state.canSelect && !isOnline && compatible
                                                CodexSettingsPillButton(
                                                    text = if (isOnline) "已连接" else if (isCurrent) "重新连接" else "连接",
                                                    onClick = { if (canSelect) onSelectHost(host) },
                                                    enabled = canSelect,
                                                    primary = canSelect && !isCurrent,
                                                    testTag = "connections-select-${host.hostId.value}",
                                                )
                                            }
                                            ConnectionsDetailsButton(host) {
                                                detailsTarget = ConnectionsDetailsTarget(host.hostId, fromDiscovery = true)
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
    }

    detailsHost?.let { host ->
        ConnectionsDetailsDialog(host = host, onDismiss = { detailsTarget = null })
    }
}

private data class ConnectionsDetailsTarget(val hostId: HostId, val fromDiscovery: Boolean)

private fun connectionsHostMetadata(host: HostDescription): String =
    "Host ID：${host.hostId.value} · 协议 ${host.protocolVersion.major}.${host.protocolVersion.minor}"

@Composable
private fun ConnectionsNote(text: String) {
    HarnessText(text, color = HarnessTokens.Colors.TextMuted, style = MaterialTheme.typography.bodySmall)
}

@Composable
private fun ConnectionsDetailsButton(host: HostDescription, onClick: () -> Unit) {
    CodexSettingsPillButton(
        text = "详情",
        onClick = onClick,
        testTag = "connections-details-${host.hostId.value}",
    )
}

@Composable
private fun ConnectionsDetailsDialog(host: HostDescription, onDismiss: () -> Unit) {
    HarnessDialog(visible = true, onDismissRequest = onDismiss, title = "Host 详情") {
        Column(
            Modifier.fillMaxWidth().semantics { testTag = "connections-details-dialog" },
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Column(
                Modifier.fillMaxWidth().heightIn(max = 400.dp).verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                ConnectionsDetailField("名称", host.displayName)
                ConnectionsDetailField("Host ID", host.hostId.value)
                ConnectionsDetailField("协议", "${host.protocolVersion.major}.${host.protocolVersion.minor}")
                ConnectionsDetailField(
                    "协议能力",
                    host.capabilities.joinToString("\n") { "${it.id.value} · v${it.version}" }
                        .ifEmpty { "未声明协议能力" },
                )
            }
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                CodexSettingsPillButton(
                    text = "关闭",
                    onClick = onDismiss,
                    height = 36.dp,
                    testTag = "connections-details-close",
                )
            }
        }
    }
}

@Composable
private fun ConnectionsDetailField(label: String, value: String) {
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        ConnectionsNote(label)
        HarnessText(value, style = MaterialTheme.typography.bodyMedium)
    }
}
