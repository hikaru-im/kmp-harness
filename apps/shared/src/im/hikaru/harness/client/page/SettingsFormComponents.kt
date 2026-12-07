package im.hikaru.harness.client.page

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
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.input.key.*
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import im.hikaru.harness.ui.foundation.*

/**
 * Shared Codex Settings page frame (`00-settings-landing.png`, `sec-外观.png`):
 * centered 728dp column with 28sp title at the top-left of the column (preserving Shell geometry
 * invariants), optional muted subtitle directly beneath the title, and optional trailing header action.
 */
@Composable
public fun SettingsFormFrame(
    title: String,
    testTag: String,
    pageTopPadding: Dp = HarnessTokens.Control.SettingsPageTopPadding,
    pageTrailingGutter: Dp = 0.dp,
    subtitle: String? = null,
    headerAction: (@Composable () -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    BoxWithConstraints(Modifier.fillMaxSize()) {
        // The shell owns centering; pages only add an inset when the content column is narrow.
        val narrowContent = maxWidth < HarnessTokens.Control.SettingsContentMaxWidth
        Column(
            Modifier.fillMaxSize().verticalScroll(rememberScrollState())
                .padding(top = pageTopPadding, bottom = HarnessTokens.Spacing.Seven),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            val columnModifier = when {
                narrowContent -> Modifier.widthIn(max = HarnessTokens.Control.SettingsContentMaxWidth).fillMaxWidth()
                    .padding(horizontal = 16.dp)
                pageTrailingGutter > 0.dp -> Modifier.requiredWidth(HarnessTokens.Control.SettingsContentMaxWidth)
                    .offset(x = -(pageTrailingGutter / 2))
                else -> Modifier.widthIn(max = HarnessTokens.Control.SettingsContentMaxWidth).fillMaxWidth()
            }
            Column(
                columnModifier
                    .semantics { this.testTag = testTag + "-column" },
                verticalArrangement = Arrangement.spacedBy(28.dp),
            ) {
                Row(
                    Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.Top,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        HarnessText(
                            title,
                            Modifier.height(34.dp).semantics { this.testTag = testTag },
                            color = HarnessTokens.Colors.Text,
                            style = MaterialTheme.typography.headlineSmall.copy(
                                fontSize = 28.sp,
                                lineHeight = 32.sp,
                                fontWeight = FontWeight.Medium,
                            ),
                        )
                        subtitle?.takeIf { it.isNotBlank() }?.let {
                            HarnessText(
                                it,
                                color = HarnessTokens.Colors.TextMuted,
                                style = MaterialTheme.typography.bodyMedium.copy(fontSize = 14.sp, lineHeight = 20.sp),
                            )
                        }
                    }
                    headerAction?.let { action ->
                        Box(Modifier.padding(start = 16.dp, top = 2.dp)) { action() }
                    }
                }
                content()
            }
        }
    }
}

/**
 * Codex frameless Settings section (`00-settings-landing.png`, `sec-外观.png`):
 * crisp section heading + subtle hairline bottom rule, followed directly by flat divider-separated rows.
 */
@Composable
public fun SettingsFormSection(
    title: String,
    titleTag: String? = null,
    trailing: (@Composable () -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    Column(Modifier.fillMaxWidth()) {
        Row(
            Modifier.fillMaxWidth().padding(bottom = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            HarnessText(
                title,
                Modifier.semantics { titleTag?.let { testTag = it } },
                color = HarnessTokens.Colors.Text,
                style = MaterialTheme.typography.titleSmall.copy(
                    fontSize = 14.sp,
                    lineHeight = 20.sp,
                    fontWeight = FontWeight.Medium,
                ),
            )
            trailing?.invoke()
        }
        HorizontalDivider(thickness = 1.dp, color = HarnessTokens.Colors.BorderSubtle)
        content()
    }
}

/**
 * Codex flat Settings row group container (no outer bordered card box; rows sit directly on the
 * canvas separated by subtle hairline dividers).
 */
@Composable
public fun SettingsFormCard(modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    Column(modifier.fillMaxWidth(), content = content)
}

/** Secondary technical information stays available without competing with everyday settings. */
@Composable
public fun SettingsFormDetails(title: String, testTag: String, content: @Composable ColumnScope.() -> Unit) {
    var expanded by remember { mutableStateOf(false) }
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        HarnessButton(if (expanded) "收起$title" else title, { expanded = !expanded },
            variant = HarnessButtonVariant.Ghost, size = HarnessControlSize.Compact, testTag = testTag)
        if (expanded) content()
    }
}

/**
 * A settings row is exactly a label (+ optional description) and a right-aligned control.
 * Set [showDivider] = true to draw Codex's subtle hairline separator below the row.
 */
@Composable
public fun SettingsFormRow(
    label: String,
    description: String? = null,
    modifier: Modifier = Modifier,
    showDivider: Boolean = false,
    control: @Composable () -> Unit,
) {
    Column(Modifier.fillMaxWidth()) {
        BoxWithConstraints(modifier.fillMaxWidth().heightIn(min = 58.dp).padding(vertical = 14.dp)) {
            val labelContent: @Composable () -> Unit = {
                Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    HarnessText(
                        label,
                        color = HarnessTokens.Colors.Text,
                        style = MaterialTheme.typography.bodyMedium.copy(
                            fontSize = 14.sp,
                            lineHeight = 20.sp,
                            fontWeight = FontWeight.Medium,
                        ),
                    )
                    description?.takeIf { it.isNotBlank() }?.let {
                        HarnessText(
                            it,
                            color = HarnessTokens.Colors.TextMuted,
                            style = MaterialTheme.typography.bodySmall.copy(fontSize = 13.sp, lineHeight = 18.sp),
                        )
                    }
                }
            }
            if (maxWidth < 520.dp) {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) { labelContent(); control() }
            } else {
                Row(
                    Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(16.dp),
                ) {
                    Box(Modifier.weight(1f)) { labelContent() }
                    Box(Modifier.widthIn(max = 320.dp), contentAlignment = Alignment.CenterEnd) { control() }
                }
            }
        }
        if (showDivider) {
            HorizontalDivider(thickness = 1.dp, color = HarnessTokens.Colors.BorderSubtle)
        }
    }
}

/**
 * Codex Settings dropdown selector: full-pill outlined trigger + right-aligned `16dp`-radius popup
 * with `30dp` `12dp`-radius rows, subtle selected highlight, and trailing right-aligned `✓` checkmark.
 */
@Composable
public fun <T> SettingsFormSelect(
    value: T,
    options: List<T>,
    label: (T) -> String,
    enabled: Boolean,
    testTag: String,
    leading: (@Composable () -> Unit)? = null,
    menuWidth: Dp = 200.dp,
    optionTag: ((T) -> String)? = null,
    onSelect: (T) -> Unit,
) {
    val colors = HarnessTokens.Colors
    val isDark = colors.Canvas.luminance() < 0.5f
    var expanded by remember { mutableStateOf(false) }
    LaunchedEffect(enabled) { if (!enabled) expanded = false }

    HarnessPopover(
        expanded = expanded && enabled,
        onDismissRequest = { expanded = false },
        onExpandedChange = { expanded = it && enabled },
        side = HarnessPopoverSide.Bottom,
        align = HarnessPopoverAlign.End,
        sideOffset = 5.dp,
        popupShape = 16.dp,
        popupColor = colors.SurfaceElevated,
        popupBorder = colors.BorderSubtle,
        popupBorderWidth = 0.5.dp,
        popupShadow = 10.dp,
        popupWidth = menuWidth,
        popupMaxHeight = 280.dp,
        popupScrollable = false,
        popupModifier = Modifier.semantics { this.testTag = "$testTag-menu" },
        anchor = { toggle ->
            HarnessSelectTrigger(
                text = label(value),
                onClick = toggle,
                enabled = enabled,
                testTag = testTag,
                leading = leading,
            )
        },
    ) {
        Column(
            Modifier.fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(4.dp),
        ) {
            options.forEachIndexed { index, option ->
                val isSelected = option == value
                val itemInteraction = remember { MutableInteractionSource() }
                val itemHovered by itemInteraction.collectIsHoveredAsState()
                val itemBg = if (itemHovered && enabled) {
                    colors.Text.copy(alpha = if (isDark) 0.08f else 0.055f)
                } else {
                    Color.Transparent
                }
                Row(
                    Modifier.fillMaxWidth()
                        .height(29.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(itemBg)
                        .hoverable(itemInteraction)
                        .clickable(
                            enabled = enabled,
                            interactionSource = itemInteraction,
                            indication = null,
                            role = Role.DropdownList,
                        ) {
                            expanded = false
                            onSelect(option)
                        }
                        .semantics {
                            this.testTag = optionTag?.invoke(option) ?: "$testTag-option:$index"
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
                            tint = if (enabled) colors.Text.copy(alpha = 0.78f) else colors.TextDisabled,
                            size = 16.dp,
                        )
                    }
                }
            }
        }
    }
}

/** Codex Settings secondary/primary pill button (`32dp` or `36dp` height, full pill). */
@Composable
public fun CodexSettingsPillButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    primary: Boolean = false,
    danger: Boolean = false,
    height: Dp = 32.dp,
    testTag: String = text,
) {
    val colors = HarnessTokens.Colors
    val isDark = colors.Canvas.luminance() < 0.5f
    val interaction = remember { MutableInteractionSource() }
    val hovered by interaction.collectIsHoveredAsState()
    val bg = when {
        primary && !enabled -> colors.InverseSurface.copy(alpha = 0.38f)
        primary && hovered -> colors.InverseSurface.copy(alpha = 0.88f)
        primary -> colors.InverseSurface
        danger && !enabled -> colors.Danger.copy(alpha = 0.06f)
        danger && hovered -> colors.Danger.copy(alpha = 0.22f)
        danger -> colors.Danger.copy(alpha = 0.14f)
        !enabled -> colors.Text.copy(alpha = if (isDark) 0.05f else 0.04f)
        hovered -> colors.Text.copy(alpha = if (isDark) 0.12f else 0.09f)
        else -> colors.Text.copy(alpha = if (isDark) 0.08f else 0.06f)
    }
    val fg = when {
        primary -> if (enabled) colors.OnInverse else colors.OnInverse.copy(alpha = 0.65f)
        !enabled -> colors.TextDisabled
        danger -> colors.Danger
        else -> colors.Text
    }
    Box(
        modifier = modifier
            .height(height)
            .harnessPointer(enabled)
            .clip(CircleShape)
            .background(bg)
            .hoverable(interaction, enabled = enabled)
            .clickable(enabled = enabled, interactionSource = interaction, indication = null, role = Role.Button, onClick = onClick)
            .semantics {
                this.testTag = testTag
                if (!enabled) disabled()
            }
            .padding(horizontal = 14.dp),
        contentAlignment = Alignment.Center,
    ) {
        HarnessText(
            text,
            color = fg,
            style = MaterialTheme.typography.labelMedium.copy(
                fontSize = 13.sp,
                lineHeight = 18.sp,
                fontWeight = FontWeight.Medium,
            ),
            maxLines = 1,
        )
    }
}

/**
 * Codex pill input (`32dp` height, `CircleShape`, transparent fill + `1dp` border, optional leading swatch)
 * used for Appearance hex colors (`○ #181818`, `● #FFFFFF`) and compact numeric inputs.
 */
@Composable
public fun SettingsFormInput(
    value: String,
    enabled: Boolean,
    testTag: String,
    placeholder: String = "",
    validate: (String) -> String?,
    leading: (@Composable () -> Unit)? = null,
    pill: Boolean = true,
    minWidth: Dp = 104.dp,
    maxWidth: Dp = 160.dp,
    onCommit: (String) -> Unit,
) {
    var draft by remember(value) { mutableStateOf(value) }
    var wasFocused by remember { mutableStateOf(false) }
    var attempted by remember(value) { mutableStateOf(false) }
    val currentCommit by rememberUpdatedState(onCommit)
    val currentValidate by rememberUpdatedState(validate)
    val currentEnabled by rememberUpdatedState(enabled)
    val errorMessage = if (attempted) validate(draft) else null
    fun commit() {
        if (!currentEnabled) return
        attempted = true
        if (currentValidate(draft) == null && draft != value) currentCommit(draft)
    }
    val colors = HarnessTokens.Colors
    val shape = if (pill) CircleShape else RoundedCornerShape(12.dp)
    val borderColor = if (errorMessage != null) colors.Danger else colors.Border
    Column(Modifier.widthIn(min = minWidth, max = maxWidth), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Row(
            Modifier.fillMaxWidth()
                .height(32.dp)
                .clip(shape)
                .border(1.dp, borderColor, shape)
                .padding(horizontal = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            leading?.invoke()
            BasicTextField(
                value = draft,
                onValueChange = { draft = it },
                enabled = enabled,
                singleLine = true,
                textStyle = MaterialTheme.typography.bodySmall.copy(
                    fontSize = 13.sp,
                    lineHeight = 18.sp,
                    color = if (enabled) colors.Text else colors.TextDisabled,
                ),
                cursorBrush = SolidColor(colors.Text),
                modifier = Modifier.weight(1f)
                    .onFocusChanged { state -> if (wasFocused && !state.isFocused) commit(); wasFocused = state.isFocused }
                    .onPreviewKeyEvent { event ->
                        if (event.type == KeyEventType.KeyDown && (event.key == Key.Enter || event.key == Key.NumPadEnter)) { commit(); true } else false
                    }
                    .semantics { this.testTag = testTag; if (errorMessage != null) error(errorMessage) },
                decorationBox = { field ->
                    Box(contentAlignment = Alignment.CenterStart) {
                        if (draft.isEmpty()) {
                            HarnessText(
                                placeholder,
                                color = colors.TextMuted,
                                style = MaterialTheme.typography.bodySmall.copy(fontSize = 13.sp, lineHeight = 18.sp),
                                maxLines = 1,
                            )
                        }
                        field()
                    }
                },
            )
        }
        errorMessage?.let {
            HarnessText(it, color = colors.Danger, style = MaterialTheme.typography.bodySmall.copy(fontSize = 12.sp))
        }
    }
}

/**
 * Codex Settings form text/number/multiline input measured from live `Git`, `Worktrees`, and
 * `Appearance > Advanced`: `8dp` rounded dark-filled box (`#2B2B2B` dark / `SurfaceSecondary` light)
 * with `1dp` subtle border, `36dp` single-line height or `128dp` multiline height.
 */
@Composable
public fun CodexSettingsTextField(
    value: String,
    onValueChange: (String) -> Unit,
    placeholder: String,
    enabled: Boolean,
    testTag: String,
    modifier: Modifier = Modifier,
    singleLine: Boolean = true,
    isError: Boolean = false,
    contentDescription: String? = null,
    onCommit: (() -> Unit)? = null,
) {
    val colors = HarnessTokens.Colors
    val isDark = colors.Canvas.luminance() < 0.5f
    val shape = RoundedCornerShape(8.dp)
    var focused by remember { mutableStateOf(false) }
    var wasFocused by remember { mutableStateOf(false) }
    val fill = when {
        !enabled -> if (isDark) Color(0xFF232323) else colors.SurfaceSecondary.copy(alpha = 0.6f)
        isDark -> Color(0xFF2B2B2B)
        else -> colors.SurfaceSecondary
    }
    val borderColor = when {
        isError -> colors.Danger
        enabled && focused -> colors.BorderFocused
        !enabled -> colors.BorderSubtle
        else -> colors.Border
    }
    val heightModifier = if (singleLine) Modifier.height(36.dp) else Modifier.heightIn(min = 128.dp, max = 148.dp)
    BasicTextField(
        value = value,
        onValueChange = onValueChange,
        enabled = enabled,
        singleLine = singleLine,
        textStyle = MaterialTheme.typography.bodySmall.copy(
            fontSize = 13.sp,
            lineHeight = 19.sp,
            color = if (enabled) colors.Text else colors.TextDisabled,
        ),
        cursorBrush = SolidColor(colors.Text),
        modifier = modifier
            .then(heightModifier)
            .onFocusChanged { state ->
                focused = state.isFocused
                if (wasFocused && !state.isFocused) onCommit?.invoke()
                wasFocused = state.isFocused
            }
            .then(
                if (singleLine && onCommit != null) {
                    Modifier.onPreviewKeyEvent { event ->
                        if (event.type == KeyEventType.KeyDown && (event.key == Key.Enter || event.key == Key.NumPadEnter)) {
                            onCommit()
                            true
                        } else false
                    }
                } else Modifier,
            )
            .semantics {
                this.testTag = testTag
                contentDescription?.let { this.contentDescription = it }
                if (!enabled) disabled()
            },
        decorationBox = { inner ->
            Box(
                Modifier.fillMaxSize()
                    .clip(shape)
                    .background(fill)
                    .border(1.dp, borderColor, shape)
                    .padding(
                        horizontal = if (singleLine) 10.dp else 12.dp,
                        vertical = if (singleLine) 0.dp else 10.dp,
                    ),
                contentAlignment = if (singleLine) Alignment.CenterStart else Alignment.TopStart,
            ) {
                if (value.isEmpty() && placeholder.isNotEmpty()) {
                    HarnessText(
                        placeholder,
                        color = colors.TextMuted,
                        style = MaterialTheme.typography.bodySmall.copy(fontSize = 13.sp, lineHeight = 19.sp),
                        maxLines = if (singleLine) 1 else 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                inner()
            }
        },
    )
}

/**
 * Codex borderless inline segmented toggle measured from live `Git` (`合并`/`压缩合并`, `内联`/`单独`)
 * and `Appearance > Advanced` (`系统`/`开启`/`关闭`, `颜色`/`+/-`): `28dp` height, `10dp` rounded
 * active chip, no outer box border.
 */
@Composable
public fun <T> CodexSegmentedControl(
    value: T,
    options: List<T>,
    label: (T) -> String,
    enabled: Boolean,
    testTag: String,
    optionTag: ((T) -> String)? = null,
    onSelect: (T) -> Unit,
) {
    val colors = HarnessTokens.Colors
    val isDark = colors.Canvas.luminance() < 0.5f
    Row(
        Modifier.semantics {
            this.testTag = testTag
            if (!enabled) disabled()
        },
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        options.forEachIndexed { index, option ->
            val isSelected = option == value
            val interaction = remember { MutableInteractionSource() }
            val hovered by interaction.collectIsHoveredAsState()
            val bg = when {
                isSelected -> colors.Text.copy(alpha = if (isDark) 0.11f else 0.08f)
                hovered && enabled -> colors.Text.copy(alpha = if (isDark) 0.05f else 0.04f)
                else -> Color.Transparent
            }
            val fg = when {
                !enabled -> colors.TextDisabled
                isSelected -> colors.Text
                else -> colors.TextMuted
            }
            Box(
                Modifier
                    .height(28.dp)
                    .harnessPointer(enabled)
                    .clip(RoundedCornerShape(10.dp))
                    .background(bg)
                    .hoverable(interaction, enabled = enabled)
                    .clickable(
                        enabled = enabled,
                        interactionSource = interaction,
                        indication = null,
                        role = Role.Tab,
                    ) { onSelect(option) }
                    .semantics {
                        this.testTag = optionTag?.invoke(option) ?: "$testTag-option:$index"
                        selected = isSelected
                        if (!enabled) disabled()
                    }
                    .padding(horizontal = 10.dp),
                contentAlignment = Alignment.Center,
            ) {
                HarnessText(
                    label(option),
                    color = fg,
                    style = MaterialTheme.typography.labelMedium.copy(
                        fontSize = 13.sp,
                        lineHeight = 18.sp,
                        fontWeight = if (isSelected) FontWeight.Medium else FontWeight.Normal,
                    ),
                    maxLines = 1,
                )
            }
        }
    }
}

/** Codex Settings ghost icon button (`28dp` circular hit target, e.g. `↻` refresh / `✎` edit / `🗑` delete). */
@Composable
public fun CodexSettingsIconButton(
    icon: HarnessIconName,
    contentDescription: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    active: Boolean = false,
    danger: Boolean = false,
    size: Dp = 28.dp,
    iconSize: Dp = 15.dp,
    testTag: String = contentDescription,
) {
    val colors = HarnessTokens.Colors
    val isDark = colors.Canvas.luminance() < 0.5f
    val interaction = remember { MutableInteractionSource() }
    val hovered by interaction.collectIsHoveredAsState()
    val bg = when {
        active -> colors.Text.copy(alpha = if (isDark) 0.14f else 0.10f)
        hovered && enabled -> colors.Text.copy(alpha = if (isDark) 0.09f else 0.06f)
        else -> Color.Transparent
    }
    val tint = when {
        !enabled -> colors.TextDisabled
        danger && hovered -> colors.Danger
        active || hovered -> colors.Text
        else -> colors.TextMuted
    }
    Box(
        modifier
            .size(size)
            .harnessPointer(enabled)
            .clip(CircleShape)
            .background(bg)
            .hoverable(interaction, enabled = enabled)
            .clickable(
                enabled = enabled,
                interactionSource = interaction,
                indication = null,
                role = Role.Button,
                onClick = onClick,
            )
            .semantics {
                this.testTag = testTag
                this.contentDescription = contentDescription
                if (!enabled) disabled()
            },
        contentAlignment = Alignment.Center,
    ) {
        HarnessIcon(icon, tint = tint, size = iconSize)
    }
}
