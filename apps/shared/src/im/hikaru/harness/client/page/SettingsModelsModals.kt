package im.hikaru.harness.client.page

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import im.hikaru.harness.client.settings.*
import im.hikaru.harness.ui.foundation.*
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

/** Codex system blue used for active toggles/sliders across both themes. */
@Composable
internal fun codexAccentBlue(): Color {
    val colors = HarnessTokens.Colors
    return if (colors.Accent == Color(0xFF8AB4F8)) Color(0xFF0285FF) else colors.Accent
}

/**
 * Full-pill search field matching `ProjectToolbarSearchField` in `LocalProjectsPage.kt`:
 * `32dp` height, `RoundedCornerShape(50)`, transparent fill, `1dp` `Border` / `BorderFocused`,
 * `16dp` search icon, `13sp` text, and trailing clear `×` button when non-empty.
 */
@Composable
internal fun CodexPillSearchField(
    value: String,
    onValueChange: (String) -> Unit,
    placeholder: String,
    testTag: String,
    modifier: Modifier = Modifier,
    width: Dp = 208.dp,
) {
    val colors = HarnessTokens.Colors
    val focusRequester = remember { FocusRequester() }
    var focused by remember { mutableStateOf(false) }
    val shape = RoundedCornerShape(50)
    val borderColor = if (focused) colors.BorderFocused else colors.Border
    Row(
        modifier = modifier
            .width(width)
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
                    contentDescription = placeholder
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
                            overflow = TextOverflow.Ellipsis,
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
                        contentDescription = "清除搜索"
                        this.testTag = "$testTag-clear"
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

/** Codex App `16dp` rounded `SurfaceElevated` overflow/select menu matching `PluginCodexOverflowMenu`. */
@Composable
internal fun CodexModelDropdownMenu(
    expanded: Boolean,
    onDismissRequest: () -> Unit,
    minWidth: Dp = 184.dp,
    offset: DpOffset = DpOffset(x = 0.dp, y = 5.dp),
    content: @Composable ColumnScope.() -> Unit,
) {
    val colors = HarnessTokens.Colors
    DropdownMenu(
        expanded = expanded,
        onDismissRequest = onDismissRequest,
        offset = offset,
        shape = RoundedCornerShape(16.dp),
        containerColor = colors.SurfaceElevated,
        border = BorderStroke(0.5.dp, colors.BorderSubtle),
        shadowElevation = 8.dp,
    ) {
        Column(
            Modifier.widthIn(min = minWidth).padding(horizontal = 4.dp),
            verticalArrangement = Arrangement.spacedBy(1.dp),
            content = content,
        )
    }
}

/** Codex `12dp` rounded inset hover row inside `CodexModelDropdownMenu`. */
@Composable
internal fun CodexModelDropdownItem(
    text: String,
    enabled: Boolean = true,
    selected: Boolean = false,
    testTag: String,
    leading: (@Composable (Color) -> Unit)? = null,
    onClick: () -> Unit,
) {
    val colors = HarnessTokens.Colors
    val interactions = remember { MutableInteractionSource() }
    val hovered by interactions.collectIsHoveredAsState()
    val foreground = if (enabled) colors.Text else colors.TextDisabled
    val background = when {
        !enabled -> Color.Transparent
        hovered -> colors.HoverBackground
        selected -> colors.SurfaceSelected
        else -> Color.Transparent
    }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 30.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(background)
            .hoverable(interactions, enabled = enabled)
            .clickable(
                interactionSource = interactions,
                indication = null,
                enabled = enabled,
                role = Role.Button,
                onClick = onClick,
            )
            .semantics(mergeDescendants = true) {
                this.testTag = testTag
                if (!enabled) disabled()
            }
            .padding(horizontal = 10.dp, vertical = 5.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        leading?.invoke(if (enabled) colors.TextSecondary else colors.TextDisabled)
        HarnessText(
            text = text,
            color = foreground,
            style = MaterialTheme.typography.bodySmall.copy(fontSize = 13.sp, lineHeight = 18.sp),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        if (selected) {
            HarnessIcon(HarnessIconName.Check, tint = colors.Text, size = 13.dp)
        }
    }
}

/** Codex `32×32dp` (or `28×28dp`) `8dp`-radius rounded-rectangle icon button matching Projects page. */
@Composable
internal fun CodexModelIconButton(
    onClick: () -> Unit,
    contentDescription: String,
    enabled: Boolean = true,
    size: Dp = 32.dp,
    shape: RoundedCornerShape = RoundedCornerShape(8.dp),
    bordered: Boolean = false,
    testTag: String? = null,
    modifier: Modifier = Modifier,
    content: @Composable (Color) -> Unit,
) {
    val colors = HarnessTokens.Colors
    val interaction = remember { MutableInteractionSource() }
    val hovered by interaction.collectIsHoveredAsState()
    val focused by interaction.collectIsFocusedAsState()
    val bg = when {
        hovered && enabled -> colors.HoverBackground
        else -> Color.Transparent
    }
    val tint = when {
        !enabled -> colors.TextDisabled
        hovered -> colors.Text
        else -> colors.TextSecondary
    }
    Box(
        modifier = modifier
            .size(size)
            .harnessPointer(enabled)
            .clip(shape)
            .background(bg)
            .then(
                when {
                    focused -> Modifier.border(1.dp, colors.BorderFocused, shape)
                    bordered -> Modifier.border(1.dp, colors.Border, shape)
                    else -> Modifier
                },
            )
            .hoverable(interaction, enabled = enabled)
            .clickable(
                interactionSource = interaction,
                indication = null,
                enabled = enabled,
                role = Role.Button,
                onClick = onClick,
            )
            .semantics(mergeDescendants = true) {
                this.contentDescription = contentDescription
                this.role = Role.Button
                testTag?.let { this.testTag = it }
                if (!enabled) disabled()
            },
        contentAlignment = Alignment.Center,
    ) {
        content(tint)
    }
}

internal enum class CodexModalButtonVariant { Primary, Outline, Ghost, DangerSoft }

/** Codex `32dp`-high, `10dp`-radius dialog button matching `PluginDialogButton`. */
@Composable
internal fun CodexModalButton(
    text: String,
    variant: CodexModalButtonVariant,
    onClick: () -> Unit,
    enabled: Boolean = true,
    testTag: String,
    modifier: Modifier = Modifier,
) {
    val colors = HarnessTokens.Colors
    val interactions = remember { MutableInteractionSource() }
    val hovered by interactions.collectIsHoveredAsState()
    val focused by interactions.collectIsFocusedAsState()
    val shape = RoundedCornerShape(10.dp)
    val background = when (variant) {
        CodexModalButtonVariant.Primary -> when {
            !enabled -> colors.SurfaceSecondary
            hovered -> colors.TextSecondary
            else -> colors.Text
        }
        CodexModalButtonVariant.Outline -> if (hovered && enabled) colors.HoverBackground else Color.Transparent
        CodexModalButtonVariant.Ghost -> if (hovered && enabled) colors.HoverBackground else Color.Transparent
        CodexModalButtonVariant.DangerSoft -> when {
            !enabled -> colors.Danger.copy(alpha = 0.08f)
            hovered -> colors.Danger.copy(alpha = 0.24f)
            else -> colors.Danger.copy(alpha = 0.16f)
        }
    }
    val foreground = when (variant) {
        CodexModalButtonVariant.Primary -> if (enabled) colors.SurfaceCanvas else colors.TextDisabled
        CodexModalButtonVariant.Outline -> if (enabled) colors.Text else colors.TextDisabled
        CodexModalButtonVariant.Ghost -> if (enabled) colors.TextMuted else colors.TextDisabled
        CodexModalButtonVariant.DangerSoft -> if (enabled) colors.Danger else colors.Danger.copy(alpha = 0.45f)
    }
    val borderColor = when {
        focused -> colors.BorderFocused
        variant == CodexModalButtonVariant.Outline -> colors.Border
        else -> Color.Transparent
    }
    Row(
        modifier = modifier
            .height(32.dp)
            .harnessPointer(enabled)
            .clip(shape)
            .background(background)
            .border(1.dp, borderColor, shape)
            .hoverable(interactions, enabled = enabled)
            .clickable(
                interactionSource = interactions,
                indication = null,
                enabled = enabled,
                role = Role.Button,
                onClick = onClick,
            )
            .semantics(mergeDescendants = true) {
                this.testTag = testTag
                this.role = Role.Button
                if (!enabled) disabled()
            }
            .padding(horizontal = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center,
    ) {
        HarnessText(
            text = text,
            color = foreground,
            style = MaterialTheme.typography.bodyMedium.copy(
                fontSize = 13.sp,
                lineHeight = 18.sp,
                fontWeight = FontWeight.Medium,
            ),
            maxLines = 1,
        )
    }
}

/** Codex `36dp` height, `10dp` radius dialog text input with `SurfaceCanvas` fill and `BorderFocused` focus ring. */
@Composable
internal fun CodexModalTextField(
    label: String,
    value: String,
    onValueChange: (String) -> Unit,
    placeholder: String = "",
    password: Boolean = false,
    showPasswordToggle: Boolean = false,
    enabled: Boolean = true,
    testTag: String,
    modifier: Modifier = Modifier,
) {
    val colors = HarnessTokens.Colors
    var revealed by remember { mutableStateOf(false) }
    var focused by remember { mutableStateOf(false) }
    val shape = RoundedCornerShape(10.dp)
    val borderColor = if (focused) colors.BorderFocused else colors.Border
    val inputStyle = MaterialTheme.typography.bodyMedium.copy(fontSize = 13.sp, lineHeight = 19.sp)
    Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        HarnessText(
            label,
            color = colors.Text,
            style = MaterialTheme.typography.labelLarge.copy(fontSize = 13.sp, lineHeight = 18.sp, fontWeight = FontWeight.Medium),
        )
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(36.dp)
                .clip(shape)
                .background(colors.SurfaceCanvas)
                .border(1.dp, borderColor, shape)
                .padding(horizontal = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Box(Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
                if (value.isEmpty() && placeholder.isNotEmpty()) {
                    HarnessText(
                        placeholder,
                        color = colors.TextMuted,
                        style = inputStyle,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                BasicTextField(
                    value = value,
                    onValueChange = onValueChange,
                    enabled = enabled,
                    singleLine = true,
                    visualTransformation = if (password && !revealed) PasswordVisualTransformation() else VisualTransformation.None,
                    textStyle = inputStyle.copy(color = if (enabled) colors.Text else colors.TextDisabled),
                    cursorBrush = SolidColor(colors.Accent),
                    modifier = Modifier
                        .fillMaxWidth()
                        .onFocusChanged { focused = it.isFocused }
                        .semantics {
                            this.testTag = testTag
                            this.contentDescription = label
                        },
                )
            }
            if (showPasswordToggle) {
                CodexModelIconButton(
                    onClick = { revealed = !revealed },
                    contentDescription = if (revealed) "隐藏密钥" else "显示密钥",
                    size = 24.dp,
                    shape = RoundedCornerShape(6.dp),
                    testTag = "$testTag-toggle-visibility",
                ) { tint ->
                    HarnessIcon(HarnessIconName.Eye, tint = tint, size = 15.dp)
                }
            }
        }
    }
}

/** Shared Codex modal chrome (`16dp` radius, `colors.Surface`, `1dp colors.Border`, `12dp` shadow, `20dp` padding). */
@Composable
private fun CodexModelDialogFrame(
    title: String,
    subtitle: String,
    maxWidth: Dp,
    modalTag: String,
    titleTag: String,
    closeTag: String,
    onDismiss: () -> Unit,
    scrollableBody: Boolean = false,
    footer: @Composable () -> Unit,
    body: @Composable ColumnScope.() -> Unit,
) {
    val colors = HarnessTokens.Colors
    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Surface(
            modifier = Modifier
                .widthIn(min = 380.dp, max = maxWidth)
                .fillMaxWidth(0.92f)
                .heightIn(max = 740.dp)
                .padding(12.dp)
                .semantics { testTag = modalTag },
            shape = RoundedCornerShape(16.dp),
            color = colors.Surface,
            border = BorderStroke(1.dp, colors.Border),
            shadowElevation = 12.dp,
        ) {
            Column(Modifier.fillMaxWidth()) {
                // Header
                Row(
                    Modifier
                        .fillMaxWidth()
                        .padding(start = 20.dp, end = 20.dp, top = 20.dp, bottom = 12.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.Top,
                ) {
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                        HarnessText(
                            title,
                            color = colors.Text,
                            style = MaterialTheme.typography.titleLarge.copy(
                                fontSize = 18.sp,
                                lineHeight = 24.sp,
                                fontWeight = FontWeight.Medium,
                            ),
                            modifier = Modifier.semantics { testTag = titleTag },
                        )
                        HarnessText(
                            subtitle,
                            color = colors.TextMuted,
                            style = MaterialTheme.typography.bodySmall.copy(fontSize = 13.sp, lineHeight = 18.sp),
                        )
                    }
                    Spacer(Modifier.width(12.dp))
                    CodexModelIconButton(
                        onClick = onDismiss,
                        contentDescription = "关闭弹窗",
                        size = 28.dp,
                        shape = RoundedCornerShape(8.dp),
                        testTag = closeTag,
                    ) { tint -> HarnessIcon(HarnessIconName.Close, tint = tint, size = 16.dp) }
                }

                // Body
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .then(if (scrollableBody) Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState()) else Modifier)
                        .padding(horizontal = 20.dp, vertical = 4.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp),
                    content = body,
                )

                // Footer
                Box(
                    Modifier
                        .fillMaxWidth()
                        .padding(start = 20.dp, end = 20.dp, top = 16.dp, bottom = 20.dp),
                ) {
                    footer()
                }
            }
        }
    }
}

/**
 * MODAL 3 (`_2/code.html`: `#preset-setup-modal`):
 * Quick setup modal when clicking `+` on any official preset card.
 */
@Composable
internal fun QuickPresetSetupModal(
    plugin: ProviderPlugin,
    state: ModelSettingsState,
    onDiscoverDraft: (suspend (ProviderConfiguration, String) -> ModelDiscoveryResult)?,
    onConnect: ((ProviderConfiguration, String, Long) -> Unit)?,
    onSave: (ProviderConfiguration, Long) -> Unit,
    onDismiss: () -> Unit,
) {
    val colors = HarnessTokens.Colors
    val accent = codexAccentBlue()
    val scope = rememberCoroutineScope()
    val endpoints = plugin.endpoints
    var selectedEndpointId by remember(plugin.id) { mutableStateOf(endpoints.firstOrNull()?.id.orEmpty()) }
    val selectedEndpoint = endpoints.firstOrNull { it.id == selectedEndpointId } ?: endpoints.firstOrNull()
    var workspace by remember(plugin.id) { mutableStateOf("") }
    var apiKey by remember(plugin.id) { mutableStateOf("") }
    var discovering by remember(plugin.id) { mutableStateOf(false) }
    var discovered by remember(plugin.id) { mutableStateOf<ModelDiscoveryResult?>(null) }
    var selectedModels by remember(plugin.id) { mutableStateOf<Set<String>>(emptySet()) }
    var error by remember(plugin.id) { mutableStateOf<String?>(null) }
    var submittedId by remember(plugin.id) { mutableStateOf<String?>(null) }
    var baseline by remember(plugin.id) { mutableStateOf(state.saveRevision) }
    var endpointMenuOpen by remember { mutableStateOf(false) }
    val generatedId = remember(plugin.id) { plugin.id + "-" + kotlin.random.Random.nextInt(100000, 999999) }

    DisposableEffect(Unit) { onDispose { apiKey = "" } }

    LaunchedEffect(state.saveRevision, state.saving, state.refreshRequired, submittedId) {
        val target = submittedId ?: return@LaunchedEffect
        if (!state.saving && !state.refreshRequired && state.saveRevision > baseline &&
            state.completedOperation == "provider:$target"
        ) {
            onDismiss()
        }
    }

    fun buildConfig(modelIds: List<String>? = null): ProviderConfiguration {
        val api = selectedEndpoint?.api ?: plugin.protocols.firstOrNull() ?: "openai-chat-completions"
        val credName = if (!plugin.apiKeyRequired && apiKey.isBlank()) null else "PROVIDER_" + generatedId.replace('-', '_')
        return ProviderConfiguration(
            id = generatedId,
            displayName = plugin.name,
            api = api,
            baseUrl = selectedEndpoint?.baseUrl,
            credentialName = credName,
            modelIds = modelIds,
            vendor = plugin.id,
            serviceVariant = selectedEndpoint?.serviceVariant,
            region = selectedEndpoint?.region,
            workspace = workspace.trim().ifBlank { null },
        )
    }

    val enabled = state.canEdit && !discovering

    CodexModelDialogFrame(
        title = "添加官方预设 · ${plugin.name}",
        subtitle = if (plugin.apiKeyRequired) "协议与端点已自动配置，填写 API 密钥即可启用。" else "本地服务无需 API 密钥，确认端点后即可启用。",
        maxWidth = 448.dp,
        modalTag = "preset-setup-modal",
        titleTag = "preset-modal-title",
        closeTag = "close-preset-modal",
        onDismiss = onDismiss,
        scrollableBody = true,
        footer = {
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                CodexModalButton(
                    text = "取消",
                    variant = CodexModalButtonVariant.Ghost,
                    onClick = onDismiss,
                    enabled = !state.saving,
                    testTag = "provider-editor-cancel",
                )
                CodexModalButton(
                    text = "保存并启用",
                    variant = CodexModalButtonVariant.Primary,
                    onClick = {
                        try {
                            if (plugin.apiKeyRequired && apiKey.isBlank()) {
                                error = "请填写 API 密钥"
                                return@CodexModalButton
                            }
                            val explicitIds = discovered?.models?.takeIf { selectedModels.size < it.size && selectedModels.isNotEmpty() }
                                ?.map { it.id }?.filter { it in selectedModels }
                            val config = buildConfig(modelIds = explicitIds)
                            config.validate()
                            baseline = state.saveRevision
                            submittedId = config.id
                            error = null
                            if (onConnect != null && apiKey.isNotBlank()) onConnect(config, apiKey, state.snapshot.revision)
                            else onSave(config, state.snapshot.revision)
                        } catch (e: Exception) {
                            error = e.message ?: "配置无效"
                        }
                    },
                    enabled = enabled,
                    testTag = "provider-editor-save",
                )
            }
        },
    ) {
        // Protocol & URL Preview Bar
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(10.dp))
                .background(colors.SurfaceSecondary)
                .border(0.5.dp, colors.BorderSubtle, RoundedCornerShape(10.dp))
                .padding(horizontal = 12.dp, vertical = 9.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                ProviderBrandIcon(plugin.id, tint = colors.Text, size = 15.dp)
                HarnessText(
                    plugin.name,
                    color = colors.Text,
                    style = MaterialTheme.typography.labelLarge.copy(fontSize = 13.sp, lineHeight = 18.sp, fontWeight = FontWeight.Medium),
                )
            }
            Spacer(Modifier.width(12.dp))
            HarnessText(
                selectedEndpoint?.baseUrl ?: plugin.protocols.firstOrNull().orEmpty(),
                color = colors.TextMuted,
                style = MaterialTheme.typography.bodySmall.copy(fontSize = 12.sp, lineHeight = 16.sp),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }

        if (endpoints.size > 1) {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                HarnessText(
                    "服务入口",
                    color = colors.Text,
                    style = MaterialTheme.typography.labelLarge.copy(fontSize = 13.sp, lineHeight = 18.sp, fontWeight = FontWeight.Medium),
                )
                Box {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(36.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .background(colors.SurfaceCanvas)
                            .border(1.dp, colors.Border, RoundedCornerShape(10.dp))
                            .clickable(enabled = enabled) { endpointMenuOpen = true }
                            .semantics { testTag = "provider-editor-endpoint" }
                            .padding(horizontal = 12.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        HarnessText(
                            selectedEndpoint?.label ?: "",
                            color = colors.Text,
                            style = MaterialTheme.typography.bodyMedium.copy(fontSize = 13.sp, lineHeight = 18.sp),
                        )
                        HarnessIcon(HarnessIconName.ChevronDown, tint = colors.TextSecondary, size = 14.dp)
                    }
                    CodexModelDropdownMenu(expanded = endpointMenuOpen, onDismissRequest = { endpointMenuOpen = false }) {
                        endpoints.forEachIndexed { idx, ep ->
                            CodexModelDropdownItem(
                                text = ep.label,
                                selected = ep.id == selectedEndpointId,
                                testTag = "provider-editor-endpoint-option:$idx",
                                onClick = {
                                    selectedEndpointId = ep.id
                                    discovered = null
                                    selectedModels = emptySet()
                                    endpointMenuOpen = false
                                },
                            )
                        }
                    }
                }
            }
        }

        if (selectedEndpoint?.requiresWorkspace == true || plugin.connectionFields.any { it.id == "workspace" }) {
            CodexModalTextField(
                label = plugin.connectionFields.firstOrNull { it.id == "workspace" }?.label ?: "Workspace ID",
                value = workspace,
                onValueChange = { workspace = it; discovered = null },
                placeholder = "输入 Workspace ID...",
                enabled = enabled,
                testTag = "provider-editor-workspace",
            )
        }

        CodexModalTextField(
            label = if (plugin.apiKeyRequired) "API Key" else "API Key（可选）",
            value = apiKey,
            onValueChange = { apiKey = it; discovered = null },
            placeholder = if (plugin.apiKeyRequired) "输入官方 API 密钥..." else "本地服务可留空...",
            password = true,
            showPasswordToggle = true,
            enabled = enabled,
            testTag = "provider-editor-api-key",
        )

        // Default models checklist
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                HarnessText(
                    "默认拉取模型",
                    color = colors.Text,
                    style = MaterialTheme.typography.labelLarge.copy(fontSize = 13.sp, lineHeight = 18.sp, fontWeight = FontWeight.Medium),
                )
                if (onDiscoverDraft != null) {
                    val canFetch = enabled && (!plugin.apiKeyRequired || apiKey.isNotBlank())
                    Row(
                        modifier = Modifier
                            .clip(RoundedCornerShape(6.dp))
                            .clickable(enabled = canFetch) {
                                error = null
                                discovering = true
                                val key = apiKey
                                scope.launch {
                                    try {
                                        val result = onDiscoverDraft(buildConfig(), key)
                                        discovered = result
                                        selectedModels = result.models.map { it.id }.toSet()
                                    } catch (c: CancellationException) {
                                        throw c
                                    } catch (e: Exception) {
                                        error = e.message ?: "无法获取模型列表"
                                    } finally {
                                        discovering = false
                                    }
                                }
                            }
                            .semantics(mergeDescendants = true) { testTag = "provider-editor-discover" }
                            .padding(horizontal = 4.dp, vertical = 2.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        HarnessIcon(
                            HarnessIconName.Refresh,
                            tint = if (canFetch) accent else colors.TextDisabled,
                            size = 13.dp,
                        )
                        HarnessText(
                            if (discovering) "刷新中…" else if (!plugin.supportsDiscovery) "载入预置列表" else "刷新列表",
                            color = if (canFetch) accent else colors.TextDisabled,
                            style = MaterialTheme.typography.labelMedium.copy(fontSize = 12.sp, lineHeight = 16.sp, fontWeight = FontWeight.Medium),
                        )
                    }
                }
            }
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 52.dp, max = 132.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(colors.SurfaceCanvas)
                    .border(0.5.dp, colors.BorderSubtle, RoundedCornerShape(10.dp))
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 10.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                val currentResult = discovered
                when {
                    discovering -> HarnessText(
                        "正在拉取模型列表…",
                        color = colors.TextMuted,
                        style = MaterialTheme.typography.bodySmall.copy(fontSize = 12.sp, lineHeight = 16.sp),
                    )
                    currentResult == null -> HarnessText(
                        if (plugin.apiKeyRequired) "填写 API 密钥后点击「刷新列表」预览可用模型，或直接保存并启用。"
                        else "点击「刷新列表」获取本地可用模型，或直接保存并启用。",
                        color = colors.TextMuted,
                        style = MaterialTheme.typography.bodySmall.copy(fontSize = 12.sp, lineHeight = 16.sp),
                    )
                    currentResult.models.isEmpty() -> HarnessText(
                        "目录未返回模型。",
                        color = colors.TextMuted,
                        style = MaterialTheme.typography.bodySmall.copy(fontSize = 12.sp, lineHeight = 16.sp),
                    )
                    else -> currentResult.models.forEach { model ->
                        val checked = model.id in selectedModels
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(6.dp))
                                .clickable {
                                    selectedModels = if (checked) selectedModels - model.id else selectedModels + model.id
                                }
                                .padding(vertical = 2.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Checkbox(
                                checked = checked,
                                onCheckedChange = null,
                                modifier = Modifier.size(18.dp),
                                colors = CheckboxDefaults.colors(checkedColor = accent),
                            )
                            HarnessText(
                                model.id,
                                color = colors.Text,
                                style = MaterialTheme.typography.bodyMedium.copy(fontSize = 13.sp, lineHeight = 18.sp),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }
            }
        }

        (error ?: state.saveError)?.let { msg ->
            HarnessText(
                msg,
                color = colors.Danger,
                style = MaterialTheme.typography.bodySmall.copy(fontSize = 12.sp, lineHeight = 16.sp),
                modifier = Modifier.semantics { testTag = "provider-editor-error" },
            )
        }
    }
}

/**
 * MODAL 1 (`_1/code.html`: `#provider-modal`):
 * Add custom provider OR configure existing official/custom provider.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun ProviderConfigModal(
    provider: ConfigurableProvider?,
    isPresetProvider: Boolean,
    state: ModelSettingsState,
    onRefresh: () -> Unit,
    onSave: (ProviderConfiguration, Long) -> Unit,
    onRemove: (String, Long) -> Unit,
    onConnect: ((ProviderConfiguration, String, Long) -> Unit)?,
    onDiscoverDraft: (suspend (ProviderConfiguration, String) -> ModelDiscoveryResult)?,
    onDiscoverModels: ((String, Long) -> Unit)?,
    onDismiss: () -> Unit,
) {
    val colors = HarnessTokens.Colors
    val accent = codexAccentBlue()
    val snapshot = state.snapshot
    val scope = rememberCoroutineScope()
    val creating = provider == null
    val initialConfig = provider?.configuration

    data class ProtocolChoice(val label: String, val vendorId: String, val api: String, val defaultUrl: String)
    val protocolChoices = remember(snapshot.plugins, snapshot.protocols) {
        val list = mutableListOf<ProtocolChoice>()
        val openAiVendor = snapshot.plugins.firstOrNull { it.id == "openai" }?.id
            ?: snapshot.plugins.firstOrNull { it.inferenceSupported }?.id
            ?: snapshot.plugins.firstOrNull()?.id
            ?: "openai"
        list += ProtocolChoice("OpenAI Compatible", openAiVendor, "openai-chat-completions", "https://api.openai.com/v1")
        if (snapshot.plugins.any { it.id == "anthropic" }) {
            list += ProtocolChoice("Anthropic (Messages API)", "anthropic", "anthropic-messages", "https://api.anthropic.com")
        }
        if (snapshot.plugins.any { it.id == "google" }) {
            list += ProtocolChoice("Google Gemini", "google", "gemini-generate-content", "https://generativelanguage.googleapis.com/v1beta")
        }
        if (snapshot.plugins.any { it.id == "ollama" }) {
            list += ProtocolChoice("Ollama (本地服务)", "ollama", "openai-chat-completions", "http://localhost:11434/v1")
        }
        snapshot.plugins.filter { p -> list.none { it.vendorId == p.id } && p.category == null }.forEach { p ->
            val ep = p.endpoints.firstOrNull()
            list += ProtocolChoice(p.name, p.id, ep?.api ?: p.protocols.firstOrNull() ?: "openai-chat-completions", ep?.baseUrl.orEmpty())
        }
        list
    }

    val generatedCustomId = remember(provider?.id) {
        provider?.id ?: ("custom-" + kotlin.random.Random.nextInt(100000, 999999))
    }
    var displayName by remember(provider?.id) { mutableStateOf(initialConfig?.displayName ?: provider?.displayName.orEmpty()) }
    var selectedVendor by remember(provider?.id) {
        mutableStateOf(initialConfig?.vendor ?: protocolChoices.firstOrNull()?.vendorId ?: "openai")
    }
    var selectedApi by remember(provider?.id) {
        mutableStateOf(initialConfig?.api ?: protocolChoices.firstOrNull()?.api ?: "openai-chat-completions")
    }
    var baseUrl by remember(provider?.id) { mutableStateOf(initialConfig?.baseUrl.orEmpty()) }
    var region by remember(provider?.id) { mutableStateOf(initialConfig?.region.orEmpty()) }
    var serviceVariant by remember(provider?.id) { mutableStateOf(initialConfig?.serviceVariant.orEmpty()) }
    var workspace by remember(provider?.id) { mutableStateOf(initialConfig?.workspace.orEmpty()) }
    var apiKey by remember(provider?.id) { mutableStateOf("") }
    var modelList by remember(provider?.id) {
        mutableStateOf(initialConfig?.modelIds ?: provider?.models?.map { it.id }.orEmpty())
    }
    var modelsTouched by remember(provider?.id) { mutableStateOf(initialConfig?.modelIds != null) }
    var manualModelInput by remember(provider?.id) { mutableStateOf("") }
    var manualInputFocused by remember { mutableStateOf(false) }
    var protocolMenuOpen by remember { mutableStateOf(false) }
    var endpointMenuOpen by remember { mutableStateOf(false) }
    var testingConn by remember { mutableStateOf(false) }
    var connStatus by remember { mutableStateOf<String?>(null) }
    var connStatusOk by remember { mutableStateOf(true) }
    var fetchingModels by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var confirmRemove by remember { mutableStateOf(false) }
    var submittedOp by remember { mutableStateOf<String?>(null) }
    var baseline by remember { mutableStateOf(state.saveRevision) }

    val plugin = snapshot.plugins.firstOrNull { it.id == selectedVendor }
    val apiKeyRequired = plugin?.apiKeyRequired ?: (selectedVendor != "ollama")
    val endpoints = plugin?.endpoints.orEmpty()
    val selectedEndpoint = endpoints.firstOrNull { it.baseUrl == baseUrl && (it.region.orEmpty() == region) }

    DisposableEffect(Unit) { onDispose { apiKey = "" } }

    LaunchedEffect(state.saveRevision, state.saving, state.refreshRequired, submittedOp) {
        val op = submittedOp ?: return@LaunchedEffect
        if (!state.saving && !state.refreshRequired && state.saveRevision > baseline &&
            state.completedOperation == op
        ) {
            onDismiss()
        }
    }

    fun buildCandidate(): ProviderConfiguration {
        val existingCred = initialConfig?.credentialName
        val credName = when {
            !apiKeyRequired && apiKey.isBlank() && existingCred.isNullOrBlank() -> null
            !existingCred.isNullOrBlank() -> existingCred
            else -> "PROVIDER_" + generatedCustomId.replace('-', '_')
        }
        return ProviderConfiguration(
            id = generatedCustomId,
            displayName = displayName.trim().ifBlank { plugin?.name ?: generatedCustomId },
            api = selectedApi.ifBlank { plugin?.protocols?.firstOrNull() ?: "openai-chat-completions" },
            baseUrl = baseUrl.trim().ifBlank { null },
            credentialName = credName,
            requestTimeoutMillis = initialConfig?.requestTimeoutMillis,
            connectTimeoutMillis = initialConfig?.connectTimeoutMillis,
            socketTimeoutMillis = initialConfig?.socketTimeoutMillis,
            modelIds = if (modelsTouched && modelList.isNotEmpty()) modelList else initialConfig?.modelIds,
            defaultContextWindow = initialConfig?.defaultContextWindow,
            defaultMaxTokens = initialConfig?.defaultMaxTokens,
            vendor = selectedVendor,
            serviceVariant = serviceVariant.trim().ifBlank { null },
            region = region.trim().ifBlank { null },
            workspace = workspace.trim().ifBlank { null },
            apiVersion = initialConfig?.apiVersion,
        )
    }

    val enabled = state.canEdit && !fetchingModels && !testingConn

    CodexModelDialogFrame(
        title = when {
            creating -> "添加自定义供应商"
            isPresetProvider -> "配置官方预设 · ${provider.displayName}"
            else -> "配置自定义供应商 · ${provider.displayName}"
        },
        subtitle = if (isPresetProvider && !creating) "协议与官方端点已预设，仅需填写 API 密钥或获取模型。" else "配置兼容协议端点与 API 密钥。",
        maxWidth = 460.dp,
        modalTag = "provider-config-modal",
        titleTag = "provider-modal-title",
        closeTag = "provider-editor-cancel",
        onDismiss = onDismiss,
        scrollableBody = true,
        footer = {
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(
                    Modifier.weight(1f),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    val canTest = enabled && onDiscoverDraft != null && (!apiKeyRequired || apiKey.isNotBlank())
                    CodexModalButton(
                        text = if (testingConn) "测试中…" else "测试连接",
                        variant = CodexModalButtonVariant.Outline,
                        onClick = {
                            if (onDiscoverDraft == null) return@CodexModalButton
                            testingConn = true
                            connStatus = null
                            error = null
                            val key = apiKey
                            val started = System.nanoTime()
                            scope.launch {
                                try {
                                    val result = onDiscoverDraft(buildCandidate(), key)
                                    val elapsedMs = ((System.nanoTime() - started) / 1_000_000L).coerceAtLeast(1L)
                                    connStatusOk = true
                                    connStatus = "200 OK · ${elapsedMs}ms (${result.models.size})"
                                } catch (c: CancellationException) {
                                    throw c
                                } catch (e: Exception) {
                                    connStatusOk = false
                                    connStatus = e.message ?: "连接失败"
                                } finally {
                                    testingConn = false
                                }
                            }
                        },
                        enabled = canTest,
                        testTag = "provider-editor-test-conn",
                    )
                    connStatus?.let { status ->
                        HarnessText(
                            status,
                            color = if (connStatusOk) colors.TextMuted else colors.Danger,
                            style = MaterialTheme.typography.bodySmall.copy(fontSize = 12.sp, lineHeight = 16.sp),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.semantics { testTag = "provider-conn-status" },
                        )
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    if (!creating && provider.canRemove && !confirmRemove) {
                        CodexModalButton(
                            text = "删除",
                            variant = CodexModalButtonVariant.DangerSoft,
                            onClick = { confirmRemove = true },
                            enabled = enabled,
                            testTag = "models-remove-${provider.id}",
                        )
                    }
                    CodexModalButton(
                        text = "保存",
                        variant = CodexModalButtonVariant.Primary,
                        onClick = {
                            try {
                                val next = buildCandidate()
                                next.validate()
                                baseline = state.saveRevision
                                submittedOp = "provider:${next.id}"
                                error = null
                                if (onConnect != null && apiKey.isNotBlank()) onConnect(next, apiKey, snapshot.revision)
                                else onSave(next, snapshot.revision)
                            } catch (e: Exception) {
                                error = e.message ?: "配置无效"
                            }
                        },
                        enabled = enabled,
                        testTag = "provider-editor-save",
                    )
                }
            }
        },
    ) {
        if (!isPresetProvider || creating) {
            CodexModalTextField(
                label = "显示名称",
                value = displayName,
                onValueChange = { displayName = it },
                placeholder = "例如 OpenRouter / 本地 Ollama",
                enabled = enabled,
                testTag = "provider-editor-name",
            )

            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                HarnessText(
                    "API 协议类型",
                    color = colors.Text,
                    style = MaterialTheme.typography.labelLarge.copy(fontSize = 13.sp, lineHeight = 18.sp, fontWeight = FontWeight.Medium),
                )
                val activeChoice = protocolChoices.firstOrNull { it.vendorId == selectedVendor && it.api == selectedApi }
                    ?: protocolChoices.firstOrNull { it.vendorId == selectedVendor }
                    ?: protocolChoices.firstOrNull()
                Box {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(36.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .background(colors.SurfaceCanvas)
                            .border(1.dp, colors.Border, RoundedCornerShape(10.dp))
                            .clickable(enabled = enabled && creating) { protocolMenuOpen = true }
                            .semantics { testTag = "provider-editor-protocol" }
                            .padding(horizontal = 12.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        HarnessText(
                            activeChoice?.label ?: selectedApi,
                            color = colors.Text,
                            style = MaterialTheme.typography.bodyMedium.copy(fontSize = 13.sp, lineHeight = 18.sp),
                        )
                        if (creating) HarnessIcon(HarnessIconName.ChevronDown, tint = colors.TextSecondary, size = 14.dp)
                    }
                    CodexModelDropdownMenu(expanded = protocolMenuOpen, onDismissRequest = { protocolMenuOpen = false }) {
                        protocolChoices.forEachIndexed { idx, choice ->
                            CodexModelDropdownItem(
                                text = choice.label,
                                selected = choice.vendorId == selectedVendor && choice.api == selectedApi,
                                testTag = "provider-editor-protocol-option:$idx",
                                onClick = {
                                    selectedVendor = choice.vendorId
                                    selectedApi = choice.api
                                    if (baseUrl.isBlank()) baseUrl = choice.defaultUrl
                                    protocolMenuOpen = false
                                },
                            )
                        }
                    }
                }
            }

            CodexModalTextField(
                label = "Base URL",
                value = baseUrl,
                onValueChange = { baseUrl = it; connStatus = null },
                placeholder = if (selectedVendor == "ollama") "http://localhost:11434/v1" else "https://api.example.com/v1",
                enabled = enabled,
                testTag = "provider-editor-base-url",
            )
        } else if (endpoints.size > 1) {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                HarnessText(
                    "服务入口",
                    color = colors.Text,
                    style = MaterialTheme.typography.labelLarge.copy(fontSize = 13.sp, lineHeight = 18.sp, fontWeight = FontWeight.Medium),
                )
                Box {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(36.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .background(colors.SurfaceCanvas)
                            .border(1.dp, colors.Border, RoundedCornerShape(10.dp))
                            .clickable(enabled = enabled) { endpointMenuOpen = true }
                            .semantics { testTag = "provider-editor-endpoint" }
                            .padding(horizontal = 12.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        HarnessText(
                            selectedEndpoint?.label ?: endpoints.first().label,
                            color = colors.Text,
                            style = MaterialTheme.typography.bodyMedium.copy(fontSize = 13.sp, lineHeight = 18.sp),
                        )
                        HarnessIcon(HarnessIconName.ChevronDown, tint = colors.TextSecondary, size = 14.dp)
                    }
                    CodexModelDropdownMenu(expanded = endpointMenuOpen, onDismissRequest = { endpointMenuOpen = false }) {
                        endpoints.forEachIndexed { idx, ep ->
                            CodexModelDropdownItem(
                                text = ep.label,
                                selected = ep.baseUrl == baseUrl && ep.region.orEmpty() == region,
                                testTag = "provider-editor-endpoint-option:$idx",
                                onClick = {
                                    baseUrl = ep.baseUrl
                                    selectedApi = ep.api
                                    region = ep.region.orEmpty()
                                    serviceVariant = ep.serviceVariant.orEmpty()
                                    endpointMenuOpen = false
                                },
                            )
                        }
                    }
                }
            }
        }

        if (selectedEndpoint?.requiresWorkspace == true || workspace.isNotBlank()) {
            CodexModalTextField(
                label = "Workspace ID",
                value = workspace,
                onValueChange = { workspace = it },
                placeholder = "输入 Workspace ID...",
                enabled = enabled,
                testTag = "provider-editor-workspace",
            )
        }

        val credentialWritable = creating || provider.credentialWritable
        if (credentialWritable) {
            CodexModalTextField(
                label = "API Key" + when {
                    !apiKeyRequired -> "（可选）"
                    !creating && provider.credentialConfigured -> "（已配置，留空保持不变）"
                    else -> ""
                },
                value = apiKey,
                onValueChange = { apiKey = it; connStatus = null },
                placeholder = if (!apiKeyRequired) "本地服务可留空..." else if (!creating && provider.credentialConfigured) "••••••••••••" else "输入 API Key...",
                password = true,
                showPasswordToggle = true,
                enabled = enabled,
                testTag = "provider-editor-api-key",
            )
        } else {
            HarnessText(
                "凭据由 Host 管理；如需修改请在宿主环境中配置。",
                color = colors.TextMuted,
                style = MaterialTheme.typography.bodySmall.copy(fontSize = 12.sp, lineHeight = 16.sp),
            )
        }

        // Model List (`模型列表` + `获取模型` + removable chips + manual input)
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                HarnessText(
                    "模型列表",
                    color = colors.Text,
                    style = MaterialTheme.typography.labelLarge.copy(fontSize = 13.sp, lineHeight = 18.sp, fontWeight = FontWeight.Medium),
                )
                val canDiscover = enabled && (
                    (onDiscoverDraft != null && (!apiKeyRequired || apiKey.isNotBlank())) ||
                        (!creating && onDiscoverModels != null && (!apiKeyRequired || provider.credentialConfigured))
                    )
                Row(
                    modifier = Modifier
                        .clip(RoundedCornerShape(6.dp))
                        .clickable(enabled = canDiscover) {
                            error = null
                            if (onDiscoverDraft != null && (creating || apiKey.isNotBlank())) {
                                fetchingModels = true
                                val key = apiKey
                                scope.launch {
                                    try {
                                        val result = onDiscoverDraft(buildCandidate(), key)
                                        modelList = result.models.map { it.id }
                                        modelsTouched = true
                                    } catch (c: CancellationException) {
                                        throw c
                                    } catch (e: Exception) {
                                        error = e.message ?: "无法获取模型列表"
                                    } finally {
                                        fetchingModels = false
                                    }
                                }
                            } else if (!creating && onDiscoverModels != null) {
                                onDiscoverModels(provider.id, snapshot.revision)
                            }
                        }
                        .semantics(mergeDescendants = true) { testTag = "provider-editor-discover" }
                        .padding(horizontal = 4.dp, vertical = 2.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    HarnessIcon(HarnessIconName.Refresh, tint = if (canDiscover) accent else colors.TextDisabled, size = 13.dp)
                    HarnessText(
                        if (fetchingModels) "获取中…" else "获取模型",
                        color = if (canDiscover) accent else colors.TextDisabled,
                        style = MaterialTheme.typography.labelMedium.copy(fontSize = 12.sp, lineHeight = 16.sp, fontWeight = FontWeight.Medium),
                    )
                }
            }

            if (modelList.isNotEmpty()) {
                FlowRow(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    modelList.forEach { modelId ->
                        Row(
                            modifier = Modifier
                                .clip(RoundedCornerShape(8.dp))
                                .background(colors.SurfaceSecondary)
                                .border(0.5.dp, colors.BorderSubtle, RoundedCornerShape(8.dp))
                                .padding(start = 8.dp, end = 4.dp, top = 4.dp, bottom = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            HarnessText(
                                modelId,
                                color = colors.Text,
                                style = MaterialTheme.typography.bodySmall.copy(fontSize = 12.sp, lineHeight = 16.sp),
                            )
                            Box(
                                modifier = Modifier
                                    .size(16.dp)
                                    .clip(CircleShape)
                                    .clickable(enabled = enabled) {
                                        modelList = modelList - modelId
                                        modelsTouched = true
                                    }
                                    .semantics {
                                        testTag = "provider-model-chip-remove-$modelId"
                                        contentDescription = "移除 $modelId"
                                    },
                                contentAlignment = Alignment.Center,
                            ) {
                                HarnessIcon(HarnessIconName.Close, tint = colors.TextMuted, size = 11.dp)
                            }
                        }
                    }
                }
            }

            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .height(34.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(colors.SurfaceCanvas)
                        .border(1.dp, if (manualInputFocused) colors.BorderFocused else colors.Border, RoundedCornerShape(10.dp))
                        .padding(horizontal = 10.dp),
                    contentAlignment = Alignment.CenterStart,
                ) {
                    if (manualModelInput.isEmpty()) {
                        HarnessText(
                            "手动输入模型 ID，例如 qwen3-coder...",
                            color = colors.TextMuted,
                            style = MaterialTheme.typography.bodyMedium.copy(fontSize = 13.sp, lineHeight = 18.sp),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    BasicTextField(
                        value = manualModelInput,
                        onValueChange = { manualModelInput = it },
                        singleLine = true,
                        enabled = enabled,
                        textStyle = MaterialTheme.typography.bodyMedium.copy(
                            fontSize = 13.sp,
                            lineHeight = 18.sp,
                            color = if (enabled) colors.Text else colors.TextDisabled,
                        ),
                        cursorBrush = SolidColor(colors.Accent),
                        modifier = Modifier
                            .fillMaxWidth()
                            .onFocusChanged { manualInputFocused = it.isFocused }
                            .semantics { testTag = "provider-editor-manual-model" },
                    )
                }
                CodexModelIconButton(
                    onClick = {
                        val next = manualModelInput.trim()
                        if (next.isNotBlank() && next !in modelList) {
                            modelList = modelList + next
                            modelsTouched = true
                        }
                        manualModelInput = ""
                    },
                    contentDescription = "添加模型",
                    enabled = enabled && manualModelInput.isNotBlank(),
                    size = 34.dp,
                    shape = RoundedCornerShape(10.dp),
                    bordered = true,
                    testTag = "provider-editor-add-model",
                ) { tint -> HarnessIcon(HarnessIconName.Plus, tint = tint, size = 16.dp) }
            }
        }

        (error ?: state.saveError ?: state.loadError)?.let { msg ->
            HarnessText(
                msg,
                color = colors.Danger,
                style = MaterialTheme.typography.bodySmall.copy(fontSize = 12.sp, lineHeight = 16.sp),
                modifier = Modifier.semantics { testTag = "provider-editor-error" },
            )
        }
        if (state.refreshRequired) {
            CodexModalButton(
                text = "刷新配置",
                variant = CodexModalButtonVariant.Outline,
                onClick = onRefresh,
                enabled = !state.loading && !state.saving,
                testTag = "provider-editor-refresh",
            )
        }
        if (confirmRemove && provider != null) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(10.dp))
                    .background(colors.Danger.copy(alpha = 0.08f))
                    .border(1.dp, colors.Danger.copy(alpha = 0.25f), RoundedCornerShape(10.dp))
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                HarnessText(
                    "确定删除「${provider.displayName}」？",
                    color = colors.Danger,
                    style = MaterialTheme.typography.labelLarge.copy(
                        fontSize = 13.sp,
                        lineHeight = 18.sp,
                        fontWeight = FontWeight.Medium,
                    ),
                )
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    CodexModalButton("取消", CodexModalButtonVariant.Ghost, { confirmRemove = false }, testTag = "provider-remove-cancel")
                    CodexModalButton(
                        text = "确认删除",
                        variant = CodexModalButtonVariant.DangerSoft,
                        onClick = {
                            baseline = state.saveRevision
                            submittedOp = "remove:${provider.id}"
                            onRemove(provider.id, snapshot.revision)
                        },
                        testTag = "provider-remove-confirm",
                    )
                }
            }
        }
    }
}

/**
 * MODAL 2 (`_1/code.html`: `#capability-modal`):
 * Advanced model capabilities modal styled with Codex dialog chrome and a slim custom Codex slider.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun ModelCapabilityModal(
    provider: ConfigurableProvider,
    model: ProviderModel,
    enabled: Boolean,
    onSave: (ModelCapabilityOverride?) -> Unit,
    onDismiss: () -> Unit,
) {
    val colors = HarnessTokens.Colors
    val caps = model.capabilities

    var contextWindow by remember(model.id) {
        mutableStateOf((caps?.contextWindow ?: model.contextWindow)?.toString().orEmpty())
    }
    var maxOutput by remember(model.id) {
        mutableStateOf((caps?.maxOutputTokens ?: model.maxTokens)?.toString().orEmpty())
    }
    var selectedEfforts by remember(model.id) {
        mutableStateOf((caps?.reasoningEfforts ?: model.reasoningEfforts).toSet())
    }
    var reasoningBudget by remember(model.id) {
        mutableStateOf(caps?.reasoningBudgetCap?.toString().orEmpty())
    }
    var budgetFocused by remember { mutableStateOf(false) }
    var selectedTiers by remember(model.id) {
        mutableStateOf((caps?.serviceTiers ?: listOf("standard")).toSet())
    }
    var toolCall by remember(model.id) { mutableStateOf(caps?.toolCall ?: true) }
    var structuredOutput by remember(model.id) { mutableStateOf(caps?.structuredOutput ?: false) }
    var temperatureSupported by remember(model.id) { mutableStateOf(caps?.temperatureSupported ?: true) }
    var interleaved by remember(model.id) { mutableStateOf(caps?.interleaved ?: false) }
    var inputModalities by remember(model.id) {
        mutableStateOf((caps?.inputModalities ?: listOf("text")).toSet())
    }
    var outputModalities by remember(model.id) {
        mutableStateOf((caps?.outputModalities ?: listOf("text")).toSet())
    }
    var temperature by remember(model.id) {
        mutableStateOf((caps?.defaultTemperature ?: 0.2).toFloat().coerceIn(0f, 1f))
    }
    var costInput by remember(model.id) { mutableStateOf(caps?.costInput?.toString().orEmpty()) }
    var costOutput by remember(model.id) { mutableStateOf(caps?.costOutput?.toString().orEmpty()) }
    var costCacheWrite by remember(model.id) { mutableStateOf(caps?.costCacheWrite?.toString().orEmpty()) }
    var costCacheRead by remember(model.id) { mutableStateOf(caps?.costCacheRead?.toString().orEmpty()) }
    var error by remember(model.id) { mutableStateOf<String?>(null) }

    val effortOptions = listOf(
        "none" to "关闭",
        "minimal" to "极低",
        "low" to "低",
        "medium" to "中",
        "high" to "高",
        "xhigh" to "极高",
        "max" to "最大",
    )
    val speedOptions = listOf(
        "batch" to "批处理",
        "standard" to "标准",
        "fast" to "快速",
        "priority" to "极速",
    )
    val inputModalityOptions = listOf(
        "text" to "文本",
        "image" to "图片",
        "pdf" to "PDF",
        "audio" to "音频",
        "video" to "视频",
    )
    val outputModalityOptions = listOf(
        "text" to "文本",
        "image" to "图片",
        "audio" to "音频",
        "video" to "视频",
    )

    CodexModelDialogFrame(
        title = "配置 ${provider.displayName} · ${model.id}",
        subtitle = "调整模型的思考深度、模态支持、限制与单价。",
        maxWidth = 512.dp,
        modalTag = "capability-modal",
        titleTag = "capability-modal-title",
        closeTag = "close-capability-modal",
        onDismiss = onDismiss,
        scrollableBody = true,
        footer = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                HorizontalDivider(thickness = 1.dp, color = colors.BorderSubtle)
                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    CodexModalButton(
                        text = "重置默认",
                        variant = CodexModalButtonVariant.Ghost,
                        onClick = { onSave(null); onDismiss() },
                        enabled = enabled,
                        testTag = "cap-reset",
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        CodexModalButton(
                            text = "取消",
                            variant = CodexModalButtonVariant.Ghost,
                            onClick = onDismiss,
                            testTag = "cap-cancel",
                        )
                        CodexModalButton(
                            text = "保存",
                            variant = CodexModalButtonVariant.Primary,
                            onClick = {
                                try {
                                    fun parsePosLong(raw: String, field: String): Long? {
                                        val clean = raw.replace(",", "").trim()
                                        if (clean.isEmpty()) return null
                                        return clean.toLongOrNull()?.takeIf { it > 0 }
                                            ?: error("$field 必须为正整数")
                                    }
                                    fun parseNonNegDouble(raw: String, field: String): Double? {
                                        val clean = raw.trim()
                                        if (clean.isEmpty()) return null
                                        return clean.toDoubleOrNull()?.takeIf { it >= 0.0 }
                                            ?: error("$field 必须为非负数字")
                                    }
                                    val next = ModelCapabilityOverride(
                                        contextWindow = parsePosLong(contextWindow, "上下文窗口"),
                                        maxOutputTokens = parsePosLong(maxOutput, "最大输出"),
                                        reasoningEfforts = effortOptions.map { it.first }.filter { it in selectedEfforts },
                                        reasoningBudgetCap = parsePosLong(reasoningBudget, "思考预算上限"),
                                        serviceTiers = speedOptions.map { it.first }.filter { it in selectedTiers },
                                        toolCall = toolCall,
                                        structuredOutput = structuredOutput,
                                        temperatureSupported = temperatureSupported,
                                        interleaved = interleaved,
                                        inputModalities = inputModalityOptions.map { it.first }.filter { it in inputModalities },
                                        outputModalities = outputModalityOptions.map { it.first }.filter { it in outputModalities },
                                        defaultTemperature = ((temperature * 10f).roundToInt() / 10.0),
                                        costInput = parseNonNegDouble(costInput, "输入价格"),
                                        costOutput = parseNonNegDouble(costOutput, "输出价格"),
                                        costCacheWrite = parseNonNegDouble(costCacheWrite, "缓存写入价格"),
                                        costCacheRead = parseNonNegDouble(costCacheRead, "缓存读取价格"),
                                    )
                                    error = null
                                    onSave(next)
                                    onDismiss()
                                } catch (e: Exception) {
                                    error = e.message ?: "参数格式无效"
                                }
                            },
                            enabled = enabled,
                            testTag = "cap-save",
                        )
                    }
                }
            }
        },
    ) {
        // Section 1: Context & Output Limits
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            CodexModalTextField(
                label = "上下文窗口",
                value = contextWindow,
                onValueChange = { contextWindow = it },
                placeholder = "例如 200000",
                enabled = enabled,
                testTag = "cap-context-window",
                modifier = Modifier.weight(1f),
            )
            CodexModalTextField(
                label = "最大输出",
                value = maxOutput,
                onValueChange = { maxOutput = it },
                placeholder = "例如 32768",
                enabled = enabled,
                testTag = "cap-max-output",
                modifier = Modifier.weight(1f),
            )
        }

        // Section 2: Reasoning & Service Tiers
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                HarnessText(
                    "支持的思考等级",
                    color = colors.Text,
                    style = MaterialTheme.typography.labelLarge.copy(fontSize = 13.sp, lineHeight = 18.sp, fontWeight = FontWeight.Medium),
                )
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    effortOptions.forEach { (id, label) ->
                        val pressed = id in selectedEfforts
                        CodexCheckChip(label, pressed, enabled, "cap-effort-$id") {
                            selectedEfforts = if (pressed) selectedEfforts - id else selectedEfforts + id
                        }
                    }
                }
            }

            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    HarnessText(
                        "思考预算上限",
                        color = colors.Text,
                        style = MaterialTheme.typography.labelLarge.copy(fontSize = 13.sp, lineHeight = 18.sp, fontWeight = FontWeight.Medium),
                    )
                    HarnessText(
                        "留空则随所选思考等级自动分配 Token 上限",
                        color = colors.TextMuted,
                        style = MaterialTheme.typography.bodySmall.copy(fontSize = 12.sp, lineHeight = 16.sp),
                    )
                }
                Spacer(Modifier.width(12.dp))
                Box(
                    modifier = Modifier
                        .width(116.dp)
                        .height(34.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(colors.SurfaceCanvas)
                        .border(1.dp, if (budgetFocused) colors.BorderFocused else colors.Border, RoundedCornerShape(10.dp))
                        .padding(horizontal = 10.dp),
                    contentAlignment = Alignment.CenterStart,
                ) {
                    if (reasoningBudget.isEmpty()) {
                        HarnessText(
                            "自动",
                            color = colors.TextMuted,
                            style = MaterialTheme.typography.bodyMedium.copy(fontSize = 13.sp, lineHeight = 18.sp),
                        )
                    }
                    BasicTextField(
                        value = reasoningBudget,
                        onValueChange = { reasoningBudget = it },
                        singleLine = true,
                        enabled = enabled,
                        textStyle = MaterialTheme.typography.bodyMedium.copy(
                            fontSize = 13.sp,
                            lineHeight = 18.sp,
                            color = if (enabled) colors.Text else colors.TextDisabled,
                        ),
                        cursorBrush = SolidColor(colors.Accent),
                        modifier = Modifier
                            .fillMaxWidth()
                            .onFocusChanged { budgetFocused = it.isFocused }
                            .semantics { testTag = "cap-reasoning-budget" },
                    )
                }
            }

            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                HarnessText(
                    "支持的速度模式",
                    color = colors.Text,
                    style = MaterialTheme.typography.labelLarge.copy(fontSize = 13.sp, lineHeight = 18.sp, fontWeight = FontWeight.Medium),
                )
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    speedOptions.forEach { (id, label) ->
                        val pressed = id in selectedTiers
                        CodexCheckChip(label, pressed, enabled, "cap-speed-$id") {
                            selectedTiers = if (pressed) selectedTiers - id else selectedTiers + id
                        }
                    }
                }
            }
        }

        // Section 3: Capabilities & Modalities
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                HarnessText(
                    "能力支持",
                    color = colors.Text,
                    style = MaterialTheme.typography.labelLarge.copy(fontSize = 13.sp, lineHeight = 18.sp, fontWeight = FontWeight.Medium),
                )
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    CodexCheckChip("工具调用", toolCall, enabled, "cap-tool-call") { toolCall = !toolCall }
                    CodexCheckChip("结构化输出", structuredOutput, enabled, "cap-structured-output") { structuredOutput = !structuredOutput }
                    CodexCheckChip("温度调节", temperatureSupported, enabled, "cap-temp-support") { temperatureSupported = !temperatureSupported }
                    CodexCheckChip("交错思考", interleaved, enabled, "cap-interleaved") { interleaved = !interleaved }
                }
            }

            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                HarnessText(
                    "输入模态",
                    color = colors.Text,
                    style = MaterialTheme.typography.labelLarge.copy(fontSize = 13.sp, lineHeight = 18.sp, fontWeight = FontWeight.Medium),
                )
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    inputModalityOptions.forEach { (id, label) ->
                        val pressed = id in inputModalities
                        CodexCheckChip(label, pressed, enabled, "cap-in-$id") {
                            inputModalities = if (pressed) inputModalities - id else inputModalities + id
                        }
                    }
                }
            }

            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                HarnessText(
                    "输出模态",
                    color = colors.Text,
                    style = MaterialTheme.typography.labelLarge.copy(fontSize = 13.sp, lineHeight = 18.sp, fontWeight = FontWeight.Medium),
                )
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    outputModalityOptions.forEach { (id, label) ->
                        val pressed = id in outputModalities
                        CodexCheckChip(label, pressed, enabled, "cap-out-$id") {
                            outputModalities = if (pressed) outputModalities - id else outputModalities + id
                        }
                    }
                }
            }
        }

        // Section 4: Slim Codex Sampling Temperature Slider
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                HarnessText(
                    "采样温度",
                    color = colors.Text,
                    style = MaterialTheme.typography.labelLarge.copy(fontSize = 13.sp, lineHeight = 18.sp, fontWeight = FontWeight.Medium),
                )
                val formattedTemp = ((temperature * 10f).roundToInt() / 10.0).toString()
                HarnessText(
                    formattedTemp,
                    color = colors.TextMuted,
                    style = MaterialTheme.typography.bodySmall.copy(fontSize = 12.sp, lineHeight = 16.sp),
                    modifier = Modifier.semantics { testTag = "cap-temperature-value" },
                )
            }
            CodexSlimSlider(
                value = temperature,
                onValueChange = { temperature = (it * 10f).roundToInt() / 10f },
                enabled = enabled && temperatureSupported,
                testTag = "cap-temperature-slider",
            )
        }

        // Section 5: Pricing (models.dev: cost)
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            HarnessText(
                "价格设置",
                color = colors.Text,
                style = MaterialTheme.typography.labelLarge.copy(fontSize = 13.sp, lineHeight = 18.sp, fontWeight = FontWeight.Medium),
            )
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                CodexCostInput("输入", costInput, { costInput = it }, enabled, "cap-cost-input", Modifier.weight(1f))
                CodexCostInput("输出", costOutput, { costOutput = it }, enabled, "cap-cost-output", Modifier.weight(1f))
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                CodexCostInput("缓存写入", costCacheWrite, { costCacheWrite = it }, enabled, "cap-cost-cache-write", Modifier.weight(1f))
                CodexCostInput("缓存读取", costCacheRead, { costCacheRead = it }, enabled, "cap-cost-cache-read", Modifier.weight(1f))
            }
        }

        error?.let { msg ->
            HarnessText(
                msg,
                color = colors.Danger,
                style = MaterialTheme.typography.bodySmall.copy(fontSize = 12.sp, lineHeight = 16.sp),
            )
        }
    }
}

/** Custom slim Codex-style slider (`4dp` track + `14dp` crisp thumb, no Material ticks). */
@Composable
private fun CodexSlimSlider(
    value: Float,
    onValueChange: (Float) -> Unit,
    enabled: Boolean,
    testTag: String,
) {
    val colors = HarnessTokens.Colors
    val accent = codexAccentBlue()
    var widthPx by remember { mutableStateOf(1f) }
    val clamped = value.coerceIn(0f, 1f)
    val trackInactive = colors.BorderStrong
    val trackActive = if (enabled) accent else accent.copy(alpha = 0.4f)
    val thumbFill = if (colors.Canvas.luminance() < 0.5f) Color(0xFFF5F5F7) else Color(0xFFFFFFFF)
    val thumbStroke = if (enabled) accent else colors.BorderStrong

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(22.dp)
            .harnessPointer(enabled)
            .onSizeChanged { widthPx = it.width.coerceAtLeast(1).toFloat() }
            .then(
                if (enabled) {
                    Modifier
                        .pointerInput(Unit) {
                            detectTapGestures { offset ->
                                onValueChange((offset.x / widthPx).coerceIn(0f, 1f))
                            }
                        }
                        .pointerInput(Unit) {
                            detectHorizontalDragGestures { change, _ ->
                                change.consume()
                                onValueChange((change.position.x / widthPx).coerceIn(0f, 1f))
                            }
                        }
                } else Modifier,
            )
            .semantics {
                this.testTag = testTag
                if (!enabled) disabled()
            },
        contentAlignment = Alignment.Center,
    ) {
        Canvas(Modifier.fillMaxWidth().height(16.dp)) {
            val thumbR = 7.dp.toPx()
            val trackH = 4.dp.toPx()
            val centerY = size.height / 2f
            val usableW = (size.width - thumbR * 2f).coerceAtLeast(1f)
            val thumbX = thumbR + usableW * clamped

            drawRoundRect(
                color = trackInactive,
                topLeft = Offset(thumbR, centerY - trackH / 2f),
                size = Size(usableW, trackH),
                cornerRadius = CornerRadius(trackH / 2f, trackH / 2f),
            )
            drawRoundRect(
                color = trackActive,
                topLeft = Offset(thumbR, centerY - trackH / 2f),
                size = Size((thumbX - thumbR).coerceAtLeast(0f), trackH),
                cornerRadius = CornerRadius(trackH / 2f, trackH / 2f),
            )
            drawCircle(color = thumbStroke, radius = thumbR, center = Offset(thumbX, centerY))
            drawCircle(color = thumbFill, radius = thumbR - 1.5.dp.toPx(), center = Offset(thumbX, centerY))
        }
    }
}

/** Codex `8dp`-rounded multi-select capability chip. */
@Composable
private fun CodexCheckChip(
    label: String,
    selected: Boolean,
    enabled: Boolean,
    testTag: String,
    onClick: () -> Unit,
) {
    val colors = HarnessTokens.Colors
    val isDark = colors.Canvas.luminance() < 0.5f
    val interactions = remember { MutableInteractionSource() }
    val hovered by interactions.collectIsHoveredAsState()
    val shape = RoundedCornerShape(8.dp)
    val bg = when {
        selected -> colors.Text.copy(alpha = if (isDark) 0.12f else 0.08f)
        hovered && enabled -> colors.HoverBackground
        else -> Color.Transparent
    }
    val border = if (selected) colors.BorderStrong else colors.BorderSubtle
    val textColor = if (selected) colors.Text else colors.TextMuted
    Row(
        modifier = Modifier
            .harnessPointer(enabled)
            .clip(shape)
            .background(bg)
            .border(1.dp, border, shape)
            .hoverable(interactions, enabled = enabled)
            .clickable(
                interactionSource = interactions,
                indication = null,
                enabled = enabled,
                onClick = onClick,
            )
            .semantics(mergeDescendants = true) {
                this.testTag = testTag
                this.selected = selected
            }
            .padding(horizontal = 10.dp, vertical = 5.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        if (selected) {
            HarnessIcon(HarnessIconName.Check, tint = colors.Text, size = 12.dp)
        }
        HarnessText(
            label,
            color = textColor,
            style = MaterialTheme.typography.labelMedium.copy(fontSize = 12.sp, lineHeight = 16.sp, fontWeight = FontWeight.Medium),
        )
    }
}

@Composable
private fun CodexCostInput(
    label: String,
    value: String,
    onValueChange: (String) -> Unit,
    enabled: Boolean,
    testTag: String,
    modifier: Modifier = Modifier,
) {
    val colors = HarnessTokens.Colors
    var focused by remember { mutableStateOf(false) }
    val shape = RoundedCornerShape(10.dp)
    Column(modifier, verticalArrangement = Arrangement.spacedBy(4.dp)) {
        HarnessText(
            label,
            color = colors.TextMuted,
            style = MaterialTheme.typography.bodySmall.copy(fontSize = 12.sp, lineHeight = 16.sp),
        )
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(34.dp)
                .clip(shape)
                .background(colors.SurfaceCanvas)
                .border(1.dp, if (focused) colors.BorderFocused else colors.Border, shape)
                .padding(horizontal = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            HarnessText(
                "$",
                color = colors.TextMuted,
                style = MaterialTheme.typography.bodySmall.copy(fontSize = 12.sp, lineHeight = 16.sp),
            )
            BasicTextField(
                value = value,
                onValueChange = onValueChange,
                singleLine = true,
                enabled = enabled,
                textStyle = MaterialTheme.typography.bodyMedium.copy(
                    fontSize = 13.sp,
                    lineHeight = 18.sp,
                    color = if (enabled) colors.Text else colors.TextDisabled,
                ),
                cursorBrush = SolidColor(colors.Accent),
                modifier = Modifier
                    .weight(1f)
                    .onFocusChanged { focused = it.isFocused }
                    .semantics { this.testTag = testTag },
            )
            HarnessText(
                "/1M",
                color = colors.TextMuted,
                style = MaterialTheme.typography.bodySmall.copy(fontSize = 11.sp, lineHeight = 16.sp),
            )
        }
    }
}
