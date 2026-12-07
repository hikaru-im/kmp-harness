package im.hikaru.harness.client.scheduling

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.disabled
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import im.hikaru.harness.ui.foundation.*

/**
 * Codex-aligned empty landing page (`01-initial-view.png`):
 * Vertically & horizontally centered 48dp CalendarCheck icon, `安排任务` title, subtitle,
 * and a primary pill `新建任务` CTA button. No legacy dashed template grid.
 */
@Composable
internal fun ScheduledPageLanding(
    state: ScheduledManagementState,
    onNew: () -> Unit,
    onHistory: (() -> Unit)?,
) {
    val colors = HarnessTokens.Colors
    val canCreate = state.canMutate && state.draft == null && state.context.targets.isNotEmpty()
    BoxWithConstraints(Modifier.fillMaxSize().semantics { testTag = "scheduled-landing" }) {
        val viewportHeight = maxHeight
        Column(
            Modifier.fillMaxSize()
                .verticalScroll(rememberScrollState())
                .semantics { testTag = "scheduled-landing-scroll" },
        ) {
            Column(
                Modifier.fillMaxWidth()
                    .heightIn(min = viewportHeight)
                    .padding(horizontal = 24.dp, vertical = 32.dp),
                verticalArrangement = Arrangement.Center,
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Column(
                    Modifier.widthIn(max = 440.dp).fillMaxWidth(),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    HarnessIcon(
                        name = HarnessIconName.CalendarCheck,
                        modifier = Modifier.semantics { testTag = "scheduled-landing-icon" },
                        tint = colors.TextMuted,
                        size = 48.dp,
                    )
                    Spacer(Modifier.height(12.dp))
                    HarnessText(
                        "安排任务",
                        Modifier.semantics { testTag = "scheduled-management-title" },
                        color = colors.Text,
                        style = MaterialTheme.typography.titleLarge.copy(
                            fontSize = 18.sp,
                            lineHeight = 26.sp,
                            fontWeight = FontWeight.Normal,
                            textAlign = TextAlign.Center,
                        ),
                    )
                    Spacer(Modifier.height(4.dp))
                    HarnessText(
                        "Harness 可以帮你处理持续性任务，让你不必亲自动手。",
                        Modifier.semantics { testTag = "scheduled-empty" },
                        color = colors.TextMuted,
                        style = MaterialTheme.typography.bodyMedium.copy(
                            fontSize = 14.sp,
                            lineHeight = 20.sp,
                            textAlign = TextAlign.Center,
                        ),
                    )
                    Spacer(Modifier.height(36.dp))
                    CodexPrimaryPillButton(
                        label = "新建任务",
                        enabled = canCreate,
                        testTag = "scheduled-landing-new-task",
                        onClick = onNew,
                    )
                    if (onHistory != null) {
                        Spacer(Modifier.height(16.dp))
                        HarnessButton(
                            "查看已保存的运行记录",
                            onHistory,
                            variant = HarnessButtonVariant.Ghost,
                            size = HarnessControlSize.Compact,
                            testTag = "scheduled-show-history",
                        )
                    }
                }
            }
        }
    }
}

/** Codex primary inverse pill button (`h=36dp`, `radius=9999dp`, `padding=0 16dp`, `13sp/14sp` Medium). */
@Composable
internal fun CodexPrimaryPillButton(
    label: String,
    enabled: Boolean,
    testTag: String,
    modifier: Modifier = Modifier,
    loading: Boolean = false,
    onClick: () -> Unit,
) {
    val colors = HarnessTokens.Colors
    val interaction = remember { MutableInteractionSource() }
    val hovered by interaction.collectIsHoveredAsState()
    val bg = when {
        !enabled -> colors.InverseSurface.copy(alpha = 0.38f)
        hovered -> colors.InverseSurface.copy(alpha = 0.88f)
        else -> colors.InverseSurface
    }
    val fg = if (enabled) colors.OnInverse else colors.OnInverse.copy(alpha = 0.65f)
    Row(
        modifier = modifier
            .height(36.dp)
            .clip(RoundedCornerShape(9999.dp))
            .background(bg)
            .hoverable(interaction)
            .clickable(enabled = enabled && !loading, interactionSource = interaction, indication = null, role = Role.Button, onClick = onClick)
            .semantics {
                this.testTag = testTag
                if (!enabled || loading) disabled()
            }
            .padding(horizontal = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally),
    ) {
        if (loading) {
            HarnessIcon(HarnessIconName.Refresh, tint = fg, size = 14.dp)
        }
        HarnessText(
            label,
            color = fg,
            style = MaterialTheme.typography.labelLarge.copy(
                fontSize = 13.sp,
                lineHeight = 18.sp,
                fontWeight = FontWeight.Medium,
            ),
            maxLines = 1,
        )
    }
}

/** Codex secondary subtle pill button (`h=36dp`, `radius=9999dp`, `padding=0 16dp`). */
@Composable
internal fun CodexSecondaryPillButton(
    label: String,
    enabled: Boolean,
    testTag: String,
    modifier: Modifier = Modifier,
    danger: Boolean = false,
    compact: Boolean = false,
    onClick: () -> Unit,
) {
    val colors = HarnessTokens.Colors
    val interaction = remember { MutableInteractionSource() }
    val hovered by interaction.collectIsHoveredAsState()
    val bg = when {
        danger && !enabled -> colors.Danger.copy(alpha = 0.06f)
        danger && hovered -> colors.Danger.copy(alpha = 0.22f)
        danger -> colors.Danger.copy(alpha = 0.14f)
        !enabled -> colors.Text.copy(alpha = 0.04f)
        hovered -> colors.Text.copy(alpha = 0.11f)
        else -> colors.Text.copy(alpha = 0.06f)
    }
    val fg = when {
        !enabled -> colors.TextDisabled
        danger -> colors.Danger
        else -> colors.Text
    }
    val height = if (compact) 32.dp else 36.dp
    Row(
        modifier = modifier
            .height(height)
            .clip(RoundedCornerShape(9999.dp))
            .background(bg)
            .hoverable(interaction)
            .clickable(enabled = enabled, interactionSource = interaction, indication = null, role = Role.Button, onClick = onClick)
            .semantics {
                this.testTag = testTag
                if (!enabled) disabled()
            }
            .padding(horizontal = if (compact) 14.dp else 16.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally),
    ) {
        HarnessText(
            label,
            color = fg,
            style = MaterialTheme.typography.labelLarge.copy(
                fontSize = if (compact) 13.sp else 14.sp,
                lineHeight = 18.sp,
                fontWeight = FontWeight.Medium,
            ),
            maxLines = 1,
        )
    }
}

/** The displayed value stays complete and selectable without growing the page horizontally. */
@Composable
internal fun ScheduledPageValue(value: String, tag: String) {
    val clipboard = LocalClipboardManager.current
    val colors = HarnessTokens.Colors
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        SelectionContainer(Modifier.weight(1f)) {
            HarnessText(
                value,
                Modifier.fillMaxWidth().horizontalScroll(rememberScrollState())
                    .semantics { testTag = tag },
                color = colors.TextSecondary,
                style = MaterialTheme.typography.bodySmall.copy(fontSize = 13.sp, lineHeight = 18.sp),
                maxLines = 1,
                overflow = TextOverflow.Clip,
            )
        }
        HarnessButton(
            "复制",
            { clipboard.setText(AnnotatedString(value)) },
            variant = HarnessButtonVariant.Ghost,
            size = HarnessControlSize.Compact,
            testTag = tag + "-copy",
        )
    }
}

/**
 * Codex inline right-aligned dropdown trigger row (`label` on left, `<value> ⌄` trigger on right),
 * styled to match Codex's measured dropdown menu (`16dp` radius, `4dp` padding, `30dp` `12dp`-radius
 * items, soft highlight fill, trailing right-aligned `✓`, optional muted header, right-aligned to
 * the trigger, no blue focus border) with synchronous stale-popup fencing.
 */
@Composable
internal fun <T> CodexInlineRowPicker(
    rowLabel: String,
    value: T,
    options: List<T>,
    label: (T) -> String,
    enabled: Boolean,
    tag: String,
    fence: Any,
    triggerLabel: (T) -> String = label,
    menuHeader: String? = null,
    popupWidth: Dp = 180.dp,
    popupMaxHeight: Dp = 280.dp,
    horizontalPadding: Dp = 16.dp,
    onSelect: (T) -> Unit,
) {
    val colors = HarnessTokens.Colors
    val isDark = colors.Canvas.luminance() < 0.5f
    val snapshot = options.toList()
    val token = remember(fence, enabled, value, snapshot) { Any() }
    val activeToken = remember { mutableStateOf<Any?>(null) }
    activeToken.value = token
    val latestOptions by rememberUpdatedState(snapshot)
    val latestEnabled by rememberUpdatedState(enabled)
    val latestSelect by rememberUpdatedState(onSelect)

    key(token) {
        var expanded by remember { mutableStateOf(false) }
        DisposableEffect(token) {
            onDispose {
                expanded = false
                if (activeToken.value === token) activeToken.value = null
            }
        }
        Row(
            Modifier.fillMaxWidth()
                .defaultMinSize(minHeight = 48.dp)
                .padding(start = horizontalPadding, end = (horizontalPadding - 8.dp).coerceAtLeast(8.dp), top = 6.dp, bottom = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            HarnessText(
                rowLabel,
                color = colors.Text,
                style = MaterialTheme.typography.bodyMedium.copy(fontSize = 14.sp, lineHeight = 20.sp),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Box(Modifier.weight(1f), contentAlignment = Alignment.CenterEnd) {
                HarnessPopover(
                    expanded = expanded && enabled,
                    onDismissRequest = { if (activeToken.value === token) expanded = false },
                    onExpandedChange = { open ->
                        if (activeToken.value === token) expanded = open && latestEnabled
                    },
                    side = HarnessPopoverSide.Bottom,
                    align = HarnessPopoverAlign.End,
                    sideOffset = 4.dp,
                    popupShape = 16.dp,
                    popupColor = colors.SurfaceElevated,
                    popupBorder = colors.Border,
                    popupBorderWidth = 1.dp,
                    popupShadow = 12.dp,
                    popupWidth = popupWidth,
                    popupMaxHeight = popupMaxHeight,
                    popupScrollable = false,
                    popupModifier = Modifier.semantics { testTag = "$tag-menu" },
                    anchor = { toggle ->
                        val interaction = remember { MutableInteractionSource() }
                        val hovered by interaction.collectIsHoveredAsState()
                        val triggerBg = when {
                            expanded && enabled -> colors.Text.copy(alpha = if (isDark) 0.10f else 0.07f)
                            hovered && enabled -> colors.HoverBackground
                            else -> Color.Transparent
                        }
                        Row(
                            Modifier.height(32.dp)
                                .widthIn(max = 360.dp)
                                .clip(RoundedCornerShape(9999.dp))
                                .background(triggerBg)
                                .hoverable(interaction)
                                .clickable(
                                    enabled = enabled,
                                    interactionSource = interaction,
                                    indication = null,
                                    role = Role.DropdownList,
                                    onClick = toggle,
                                )
                                .semantics {
                                    testTag = tag
                                    if (!enabled) disabled()
                                }
                                .padding(horizontal = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            HarnessText(
                                triggerLabel(value),
                                Modifier.weight(1f, fill = false),
                                color = when {
                                    !enabled -> colors.TextDisabled
                                    expanded -> colors.Text
                                    else -> colors.TextSecondary
                                },
                                style = MaterialTheme.typography.bodyMedium.copy(fontSize = 14.sp, lineHeight = 20.sp),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            HarnessIcon(
                                HarnessIconName.ChevronDown,
                                tint = if (enabled) colors.TextMuted else colors.TextDisabled,
                                size = 15.dp,
                            )
                        }
                    },
                ) {
                    val menuScroll = rememberScrollState()
                    val density = LocalDensity.current
                    val selectedIndex = snapshot.indexOf(value)
                    LaunchedEffect(expanded) {
                        if (expanded && selectedIndex > 3) {
                            val rowPx = with(density) { 30.dp.roundToPx() }
                            menuScroll.scrollTo(((selectedIndex - 3) * rowPx).coerceAtLeast(0))
                        }
                    }
                    Column(
                        Modifier.fillMaxWidth()
                            .verticalScroll(menuScroll)
                            .padding(4.dp),
                        verticalArrangement = Arrangement.spacedBy(1.dp),
                    ) {
                        if (menuHeader != null) {
                            HarnessText(
                                menuHeader,
                                Modifier.padding(horizontal = 8.dp, vertical = 5.dp),
                                color = colors.TextMuted,
                                style = MaterialTheme.typography.labelSmall.copy(fontSize = 12.sp, lineHeight = 16.sp),
                                maxLines = 1,
                            )
                        }
                        snapshot.forEachIndexed { index, option ->
                            val isSelected = option == value
                            val itemInteraction = remember { MutableInteractionSource() }
                            val itemHovered by itemInteraction.collectIsHoveredAsState()
                            val itemBg = when {
                                itemHovered && enabled -> colors.Text.copy(alpha = if (isDark) 0.10f else 0.07f)
                                isSelected -> colors.Text.copy(alpha = if (isDark) 0.08f else 0.06f)
                                else -> Color.Transparent
                            }
                            Row(
                                Modifier.fillMaxWidth()
                                    .height(30.dp)
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(itemBg)
                                    .hoverable(itemInteraction)
                                    .clickable(
                                        enabled = enabled,
                                        interactionSource = itemInteraction,
                                        indication = null,
                                        role = Role.DropdownList,
                                    ) {
                                        if (activeToken.value === token && latestEnabled && latestOptions == snapshot &&
                                            index in snapshot.indices && snapshot[index] in latestOptions
                                        ) {
                                            expanded = false
                                            latestSelect(snapshot[index])
                                        }
                                    }
                                    .semantics {
                                        testTag = "$tag-option:$index"
                                        selected = isSelected
                                        if (!enabled) disabled()
                                    }
                                    .padding(horizontal = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                HarnessText(
                                    label(option),
                                    Modifier.weight(1f),
                                    color = if (enabled) colors.Text else colors.TextDisabled,
                                    style = MaterialTheme.typography.bodySmall.copy(fontSize = 13.sp, lineHeight = 18.sp),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                if (isSelected) {
                                    HarnessIcon(
                                        HarnessIconName.Check,
                                        tint = if (enabled) colors.TextSecondary else colors.TextDisabled,
                                        size = 14.dp,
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

/** Keying expansion with the full page fence closes every stale popup synchronously. */
@Composable
internal fun <T> ScheduledPagePicker(
    value: T,
    options: List<T>,
    label: (T) -> String,
    enabled: Boolean,
    tag: String,
    fence: Any,
    rowLabel: String? = null,
    onSelect: (T) -> Unit,
) {
    val colors = HarnessTokens.Colors
    // Index keys refer only to this ordered value snapshot, never to a later catalog.
    val snapshot = options.toList()
    val token = remember(fence, enabled, value, snapshot) { Any() }
    val activeToken = remember { mutableStateOf<Any?>(null) }
    activeToken.value = token
    val latestOptions by rememberUpdatedState(snapshot)
    val latestEnabled by rememberUpdatedState(enabled)
    val latestSelect by rememberUpdatedState(onSelect)
    // A retained semantic action must keep its original callback and popup lifetime.
    key(token) {
        var expanded by remember { mutableStateOf(false) }
        DisposableEffect(token) {
            onDispose {
                expanded = false
                if (activeToken.value === token) activeToken.value = null
            }
        }
        BoxWithConstraints(Modifier.fillMaxWidth()) {
            val popupWidth = minOf(maxWidth, 520.dp)
            Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Row(
                    Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    if (rowLabel != null) {
                        HarnessText(
                            rowLabel,
                            color = colors.Text,
                            style = MaterialTheme.typography.bodyMedium.copy(fontSize = 14.sp, lineHeight = 20.sp),
                            maxLines = 1,
                        )
                    }
                    Box(Modifier.weight(1f), contentAlignment = if (rowLabel != null) Alignment.CenterEnd else Alignment.CenterStart) {
                        HarnessMenu(
                            expanded = expanded,
                            entries = snapshot.mapIndexed { index, option ->
                                HarnessMenuEntry.Item(
                                    key = index.toString(),
                                    text = label(option),
                                    enabled = enabled,
                                    selected = option == value,
                                    testTag = tag + "-option:" + index,
                                )
                            },
                            onExpandedChange = { open ->
                                if (activeToken.value === token) expanded = open && latestEnabled
                            },
                            onSelect = { optionKey ->
                                val index = optionKey.toIntOrNull()
                                if (activeToken.value === token && latestEnabled && latestOptions == snapshot &&
                                    index != null && index in snapshot.indices && snapshot[index] in latestOptions
                                ) {
                                    latestSelect(snapshot[index])
                                }
                            },
                            anchor = { toggle ->
                                val interaction = remember { MutableInteractionSource() }
                                val hovered by interaction.collectIsHoveredAsState()
                                Row(
                                    Modifier
                                        .let { if (rowLabel == null) it.fillMaxWidth() else it.widthIn(max = popupWidth) }
                                        .height(36.dp)
                                        .clip(RoundedCornerShape(8.dp))
                                        .background(if (hovered && enabled) colors.HoverBackground else Color.Transparent)
                                        .let {
                                            if (rowLabel == null) it.border(BorderStroke(1.dp, colors.Border), RoundedCornerShape(8.dp))
                                            else it
                                        }
                                        .hoverable(interaction)
                                        .clickable(enabled = enabled, interactionSource = interaction, indication = null, role = Role.DropdownList, onClick = toggle)
                                        .semantics {
                                            testTag = tag
                                            if (!enabled) disabled()
                                        }
                                        .padding(horizontal = 8.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                ) {
                                    HarnessText(
                                        label(value),
                                        Modifier.weight(1f, fill = rowLabel == null),
                                        color = if (enabled) colors.TextSecondary else colors.TextDisabled,
                                        style = MaterialTheme.typography.bodyMedium.copy(fontSize = 14.sp, lineHeight = 20.sp),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    HarnessIcon(
                                        HarnessIconName.ChevronDown,
                                        tint = if (enabled) colors.TextMuted else colors.TextDisabled,
                                        size = 16.dp,
                                    )
                                }
                            },
                            modifier = if (rowLabel == null) Modifier.fillMaxWidth() else Modifier,
                            popupModifier = Modifier.semantics { testTag = tag + "-menu" },
                            popupWidth = popupWidth,
                            popupMaxHeight = 280.dp,
                            wrapLabels = true,
                            enabled = enabled,
                            selectionScope = token,
                        )
                    }
                }
                ScheduledPageValue(label(value), tag + "-value")
            }
        }
    }
}
