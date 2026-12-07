package im.hikaru.harness.ui.foundation

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.testTag
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupPositionProvider
import androidx.compose.ui.window.PopupProperties
import kotlin.math.roundToInt

public enum class HarnessPopoverSide { Top, Bottom, Start, End }
public enum class HarnessPopoverAlign { Start, Center, End }

/** Logical start/end obey RTL; flip to the opposite side when it fits, then clamp to the window. */
public fun harnessPopoverPosition(
    anchor: IntRect,
    window: IntSize,
    popup: IntSize,
    side: HarnessPopoverSide = HarnessPopoverSide.Bottom,
    align: HarnessPopoverAlign = HarnessPopoverAlign.Start,
    sideOffset: Int = 6,
    margin: Int = 8,
    layoutDirection: LayoutDirection = LayoutDirection.Ltr,
): IntOffset {
    require(sideOffset >= 0 && margin >= 0) { "Popover offsets must be non-negative" }
    val rtl = layoutDirection == LayoutDirection.Rtl
    val vertical = side == HarnessPopoverSide.Top || side == HarnessPopoverSide.Bottom
    val after = side == HarnessPopoverSide.Bottom || (side == HarnessPopoverSide.End && !rtl) || (side == HarnessPopoverSide.Start && rtl)
    val start = if (vertical) anchor.top else anchor.left
    val end = if (vertical) anchor.bottom else anchor.right
    val length = if (vertical) popup.height else popup.width
    val limit = if (vertical) window.height else window.width
    val preferred = if (after) end + sideOffset else start - sideOffset - length
    val opposite = if (after) start - sideOffset - length else end + sideOffset
    fun fits(position: Int): Boolean = position >= margin && position + length <= limit - margin
    val main = if (!fits(preferred) && fits(opposite)) opposite else preferred
    val logicalAlign = if (vertical && rtl) when (align) {
        HarnessPopoverAlign.Start -> HarnessPopoverAlign.End
        HarnessPopoverAlign.End -> HarnessPopoverAlign.Start
        HarnessPopoverAlign.Center -> align
    } else align
    val crossStart = if (vertical) anchor.left else anchor.top
    val crossEnd = if (vertical) anchor.right else anchor.bottom
    val crossLength = if (vertical) popup.width else popup.height
    val cross = when (logicalAlign) {
        HarnessPopoverAlign.Start -> crossStart
        HarnessPopoverAlign.Center -> crossStart + (crossEnd - crossStart - crossLength) / 2
        HarnessPopoverAlign.End -> crossEnd - crossLength
    }
    fun clamp(position: Int, extent: Int, available: Int): Int {
        val lower = margin.coerceAtMost(((available - extent) / 2).coerceAtLeast(0))
        return position.coerceIn(lower, (available - extent - lower).coerceAtLeast(lower))
    }
    return if (vertical) IntOffset(clamp(cross, popup.width, window.width), clamp(main, popup.height, window.height))
    else IntOffset(clamp(main, popup.width, window.width), clamp(cross, popup.height, window.height))
}

/**
 * [anchor] owns the trigger and receives a toggle callback. Keep this composable mounted when
 * closed; only popup content is mounted conditionally. Escape/outside clicks request owner dismissal.
 * Set [popupScrollable] to false when content owns its scroll area. [constrainToAnchorSpace] limits
 * a vertical popup to the larger free area above/below its trigger, preserving its gap on small windows.
 */
@Composable
public fun HarnessPopover(
    expanded: Boolean,
    onDismissRequest: () -> Unit,
    onExpandedChange: (Boolean) -> Unit,
    anchor: @Composable (() -> Unit) -> Unit,
    modifier: Modifier = Modifier,
    side: HarnessPopoverSide = HarnessPopoverSide.Bottom,
    align: HarnessPopoverAlign = HarnessPopoverAlign.Start,
    sideOffset: Dp = 6.dp,
    focusable: Boolean = true,
    popupModifier: Modifier = Modifier,
    popupWidth: Dp? = null,
    popupMaxHeight: Dp = Dp.Unspecified,
    popupShape: Dp = HarnessTokens.Corners.Medium,
    popupColor: Color = HarnessTokens.Colors.SurfaceElevated,
    popupBorder: Color = HarnessTokens.Colors.BorderSubtle,
    popupBorderWidth: Dp = 1.dp,
    popupShadow: Dp = HarnessTokens.Spacing.Two,
    popupScrollable: Boolean = true,
    constrainToAnchorSpace: Boolean = false,
    content: @Composable ColumnScope.() -> Unit,
) {
    require(sideOffset >= 0.dp) { "Popover sideOffset must be non-negative" }
    val density = LocalDensity.current
    val offset = with(density) { sideOffset.roundToPx() }
    val margin = with(density) { HarnessTokens.Spacing.Two.roundToPx() }
    val window = LocalWindowInfo.current.containerSize
    val maxWidth = with(density) { (window.width - margin * 2).coerceAtLeast(0).toDp() }
    val windowHeight = with(density) { (window.height - margin * 2).coerceAtLeast(0).toDp() }
    require(popupWidth == null || popupWidth >= 0.dp) { "Popover width must be non-negative" }
    require(popupMaxHeight == Dp.Unspecified || popupMaxHeight >= 0.dp) { "Popover height must be non-negative" }
    var anchorBounds by remember { mutableStateOf<IntRect?>(null) }
    val anchorHeight = anchorBounds?.takeIf {
        constrainToAnchorSpace && (side == HarnessPopoverSide.Top || side == HarnessPopoverSide.Bottom)
    }?.let {
        // Keep the trigger gap when neither side can hold the full menu. The position provider
        // still prefers the requested side and flips only when the opposite side fits.
        val above = (it.top - offset - margin).coerceAtLeast(0)
        val below = (window.height - it.bottom - offset - margin).coerceAtLeast(0)
        with(density) { maxOf(above, below).toDp() }
    } ?: windowHeight
    val availableHeight = windowHeight.coerceAtMost(anchorHeight)
    val maxHeight = if (popupMaxHeight == Dp.Unspecified) availableHeight else popupMaxHeight.coerceAtMost(availableHeight)
    val provider = remember(side, align, offset, margin) {
        object : PopupPositionProvider {
            override fun calculatePosition(anchorBounds: IntRect, windowSize: IntSize, layoutDirection: LayoutDirection, popupContentSize: IntSize): IntOffset =
                harnessPopoverPosition(anchorBounds, windowSize, popupContentSize, side, align, offset, margin, layoutDirection)
        }
    }
    Box(modifier.then(if (constrainToAnchorSpace) Modifier.onGloballyPositioned { coordinates ->
        val bounds = coordinates.boundsInWindow()
        anchorBounds = IntRect(bounds.left.roundToInt(), bounds.top.roundToInt(), bounds.right.roundToInt(), bounds.bottom.roundToInt())
    } else Modifier)) {
        anchor { onExpandedChange(!expanded) }
        if (expanded) {
            Popup(
                popupPositionProvider = provider,
                onDismissRequest = onDismissRequest,
                properties = PopupProperties(focusable = focusable),
            ) {
                Surface(
                    modifier = Modifier.widthIn(max = maxWidth).heightIn(max = maxHeight),
                    color = popupColor,
                    contentColor = HarnessTokens.Colors.Text,
                    shape = androidx.compose.foundation.shape.RoundedCornerShape(popupShape),
                    border = BorderStroke(popupBorderWidth, popupBorder),
                    shadowElevation = popupShadow,
                ) {
                    val width = if (popupWidth == null) Modifier else Modifier.width(popupWidth.coerceAtMost(maxWidth))
                    val scroll = if (popupScrollable) Modifier.verticalScroll(rememberScrollState()) else Modifier
                    Column(Modifier.then(width).then(popupModifier).widthIn(max = maxWidth)
                        .heightIn(max = maxHeight).then(scroll), content = content)
                }
            }
        }
    }
}

/** Typed menu with keyboard navigation and dispatch after the owner closes the popup. */
@Composable
public fun HarnessMenu(
    expanded: Boolean,
    entries: List<HarnessMenuEntry>,
    onExpandedChange: (Boolean) -> Unit,
    onSelect: (String) -> Unit,
    anchor: @Composable (() -> Unit) -> Unit,
    modifier: Modifier = Modifier,
    side: HarnessPopoverSide = HarnessPopoverSide.Bottom,
    align: HarnessPopoverAlign = HarnessPopoverAlign.Start,
    sideOffset: Dp = 6.dp,
    popupModifier: Modifier = Modifier,
    popupWidth: Dp? = null,
    popupMaxHeight: Dp = Dp.Unspecified,
    wrapLabels: Boolean = false,
    enabled: Boolean = true,
    selectionScope: Any? = Unit,
    onContentMountChange: ((Boolean) -> Unit)? = null,
    onContentApplied: (() -> Unit)? = null,
    itemHeight: Dp = HarnessTokens.Control.Row,
    headerContent: (@Composable ColumnScope.() -> Unit)? = null,
    emptyContent: (@Composable ColumnScope.() -> Unit)? = null,
    isHeaderInputFocused: (() -> Boolean)? = null,
    onItemHover: ((String) -> Unit)? = null,
) {
    val snapshot = entries.toList()
    val model = remember(snapshot) { HarnessMenuModel(snapshot) }
    var activeKey by remember { mutableStateOf<String?>(null) }
    var submenuKey by remember(snapshot) { mutableStateOf<String?>(null) }
    var selection by remember { mutableStateOf(HarnessMenuSelection()) }
    // Scope changes invalidate both queued selections and retained platform callbacks, including A -> B -> A.
    val lifetime = remember(snapshot, selectionScope, enabled) { booleanArrayOf(true) }
    val latestLifetime by rememberUpdatedState(lifetime)
    val latestModel by rememberUpdatedState(model)
    val latestEnabled by rememberUpdatedState(enabled)
    val latestExpanded by rememberUpdatedState(expanded)
    var pendingLifetime by remember { mutableStateOf<BooleanArray?>(null) }
    var pendingPopup by remember { mutableStateOf<MutableState<Boolean>?>(null) }
    val latestSelect by rememberUpdatedState(onSelect)
    val latestMountChange by rememberUpdatedState(onContentMountChange)
    val density = LocalDensity.current
    val menuMaxWidth = with(density) {
        (LocalWindowInfo.current.containerSize.width - HarnessTokens.Spacing.Two.roundToPx() * 2).coerceAtLeast(0).toDp()
    }.coerceAtMost(popupWidth ?: 320.dp)
    DisposableEffect(lifetime) { onDispose { lifetime[0] = false } }
    // Executed after the closed composition has removed the popup, before opening a new dialog/route.
    LaunchedEffect(expanded, enabled, selection, model, lifetime, pendingPopup?.value) {
        if ((!expanded || !enabled) && selection.pendingKey != null && pendingPopup?.value == false) {
            val key = selection.readyKey(false, latestModel)
            val current = latestEnabled && pendingLifetime === latestLifetime && pendingLifetime?.get(0) == true
            selection = HarnessMenuSelection()
            pendingLifetime = null
            pendingPopup = null
            if (current && key != null) latestSelect(key)
        }
    }
    fun select(key: String, popupAlive: MutableState<Boolean>) {
        if (!popupAlive.value || !lifetime[0] || latestLifetime !== lifetime || !latestExpanded || !latestEnabled ||
            latestModel.entries != model.entries || latestModel.selectable(key) == null) return
        val next = selection.request(model, key)
        if (next != selection) {
            activeKey = key
            pendingLifetime = lifetime
            pendingPopup = popupAlive
            selection = next
            onExpandedChange(false)
        }
    }
    HarnessPopover(
        expanded = expanded && enabled, onDismissRequest = { onExpandedChange(false) }, onExpandedChange = onExpandedChange,
        anchor = anchor, modifier = modifier, side = side, align = align, sideOffset = sideOffset,
        popupModifier = popupModifier, popupWidth = popupWidth, popupMaxHeight = popupMaxHeight,
        popupShape = 16.dp, popupBorder = HarnessTokens.Colors.BorderSubtle, popupBorderWidth = 0.5.dp, popupShadow = 10.dp,
    ) {
        val popupAlive = remember { mutableStateOf(true) }
        DisposableEffect(popupAlive) {
            latestMountChange?.invoke(true)
            onDispose { popupAlive.value = false; latestMountChange?.invoke(false) }
        }
        if (onContentApplied != null) SideEffect { onContentApplied() }
        val focus = remember { FocusRequester() }
        val rowFocusRequesters = remember { mutableMapOf<String, FocusRequester>() }
        val hasSubmenus = remember(model) { model.entries.any { it is HarnessMenuEntry.Item && it.children.isNotEmpty() } }
        var hoveredKey by remember { mutableStateOf<String?>(null) }
        var keyboardNavActive by remember { mutableStateOf(false) }
        LaunchedEffect(expanded, model) {
            submenuKey = null
            hoveredKey = null
            keyboardNavActive = false
            activeKey = model.topLevelSelectable(activeKey)?.takeIf { it.children.isEmpty() }?.key
                ?: model.navigate(null, HarnessNavigation.First)
            if (activeKey == null && isHeaderInputFocused == null) focus.requestFocus()
        }
        Column(
            Modifier.widthIn(min = 180.dp.coerceAtMost(menuMaxWidth), max = menuMaxWidth)
                .focusRequester(focus)
                .onPreviewKeyEvent { event ->
                    val editingHeader = isHeaderInputFocused?.invoke() == true
                    val direction = when (event.key) {
                        Key.DirectionDown -> HarnessNavigation.Next
                        Key.DirectionUp -> HarnessNavigation.Previous
                        Key.MoveHome -> if (editingHeader) null else HarnessNavigation.First
                        Key.MoveEnd -> if (editingHeader) null else HarnessNavigation.Last
                        else -> null
                    }
                    val activate = event.key == Key.Enter || event.key == Key.NumPadEnter ||
                        (event.key == Key.Spacebar && !editingHeader)
                    val openChild = event.key == Key.DirectionRight
                    val closeChild = event.key == Key.DirectionLeft && submenuKey != null
                    val dismiss = event.key == Key.Escape || event.key == Key.Tab
                    if (direction == null && !activate && !dismiss && !openChild && !closeChild) false
                    else {
                        if (event.type == KeyEventType.KeyDown) {
                            if (direction != null) {
                                hoveredKey = null
                                keyboardNavActive = true
                                activeKey = if (submenuKey != null) {
                                    val children = model.selectable(submenuKey)?.children.orEmpty()
                                    navigateHarnessKeys(children.filter { it.interactive }.map { it.key }, activeKey, direction)
                                } else model.navigate(activeKey, direction)
                                // A searchable menu focuses rows only on explicit navigation, not on filtering.
                                if (isHeaderInputFocused != null) activeKey?.let { rowFocusRequesters[it]?.requestFocus() }
                            }
                            if (activate || openChild) activeKey?.let { key ->
                                val item = model.selectable(key)
                                if (item?.children?.isNotEmpty() == true) {
                                    hoveredKey = null
                                    keyboardNavActive = true
                                    submenuKey = key
                                    activeKey = item.children.firstOrNull { it.interactive }?.key ?: key
                                } else if (activate) select(key, popupAlive)
                            }
                            if (closeChild) {
                                hoveredKey = null
                                keyboardNavActive = true
                                activeKey = submenuKey
                                submenuKey = null
                            }
                            if (dismiss) {
                                submenuKey = null
                                onExpandedChange(false)
                            }
                        }
                        true
                    }
                }
                .focusable().padding(HarnessTokens.Spacing.One),
        ) {
            headerContent?.invoke(this)
            if (snapshot.isEmpty() && emptyContent != null) {
                emptyContent(this)
            }
            snapshot.forEach { entry ->
                when (entry) {
                    HarnessMenuEntry.Separator -> HarnessMenuSeparator()
                    is HarnessMenuEntry.Item -> key(entry.key) {
                        val key = entry.key
                        val itemFocus = remember(key) { FocusRequester() }
                        if (isHeaderInputFocused == null) {
                            LaunchedEffect(activeKey, entry.interactive) {
                                if (activeKey == key && entry.interactive) itemFocus.requestFocus()
                            }
                        } else if (entry.interactive) {
                            DisposableEffect(key, itemFocus) {
                                rowFocusRequesters[key] = itemFocus
                                onDispose { rowFocusRequesters.remove(key) }
                            }
                        }
                        Box {
                        HarnessActionSurface(
                            label = entry.text, onClick = {
                                if (entry.children.isNotEmpty()) {
                                    activeKey = key
                                    submenuKey = key
                                } else select(key, popupAlive)
                            },
                            modifier = Modifier.fillMaxWidth()
                                .then(if (wrapLabels) Modifier.heightIn(min = itemHeight) else Modifier.height(itemHeight))
                                .then(if (onItemHover == null && !hasSubmenus) Modifier else Modifier.pointerInput(key, entry.interactive, onItemHover, entry.children) {
                                    awaitPointerEventScope {
                                        while (true) {
                                            if (awaitPointerEvent().type == PointerEventType.Enter) {
                                                keyboardNavActive = false
                                                if (entry.interactive) {
                                                    hoveredKey = key
                                                    onItemHover?.invoke(key)
                                                    submenuKey = key.takeIf { entry.children.isNotEmpty() }
                                                } else {
                                                    hoveredKey = null
                                                    submenuKey = null
                                                }
                                            }
                                        }
                                    }
                                })
                                .focusRequester(itemFocus),
                            state = HarnessButtonState(entry.enabled, entry.selected, entry.state),
                            variant = HarnessButtonVariant.Ghost, tag = entry.testTag,
                            radius = 12.dp,
                            showFocusBorder = false,
                            showSelectedBackground = false,
                            highlighted = (keyboardNavActive && activeKey == key) || hoveredKey == key || submenuKey == key,
                        ) { color ->
                            Row(
                                Modifier.fillMaxWidth().padding(horizontal = HarnessTokens.Spacing.Two,
                                    vertical = if (wrapLabels) 5.dp else 0.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(HarnessTokens.Spacing.Two),
                            ) {
                                if (entry.state == HarnessControlState.Loading) HarnessProgress(color)
                                entry.icon?.let { icon ->
                                    HarnessIcon(
                                        icon,
                                        size = 15.dp,
                                        tint = if (entry.destructive && entry.enabled) HarnessTokens.Colors.Danger else color,
                                    )
                                }
                                if (entry.secondaryText != null) {
                                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(1.dp)) {
                                        HarnessText(
                                            entry.text,
                                            color = if (entry.destructive && entry.enabled) HarnessTokens.Colors.Danger else color,
                                            style = MaterialTheme.typography.bodySmall.copy(fontSize = 13.sp, lineHeight = 18.sp),
                                            maxLines = 1,
                                            overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                                        )
                                        HarnessText(
                                            entry.secondaryText,
                                            color = HarnessTokens.Colors.TextMuted,
                                            style = MaterialTheme.typography.bodySmall.copy(fontSize = 11.5.sp, lineHeight = 15.sp),
                                            maxLines = 1,
                                            overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                                        )
                                    }
                                } else {
                                    HarnessText(
                                        entry.text,
                                        Modifier.weight(1f),
                                        color = if (entry.destructive && entry.enabled) HarnessTokens.Colors.Danger else color,
                                        style = MaterialTheme.typography.bodySmall.copy(fontSize = 13.sp, lineHeight = 18.sp),
                                        maxLines = if (wrapLabels) Int.MAX_VALUE else 1,
                                    )
                                }
                                entry.shortcut?.let { HarnessText(it, color = HarnessTokens.Colors.TextMuted, style = MaterialTheme.typography.labelSmall, maxLines = 1) }
                                if (entry.selected) {
                                    HarnessIcon(HarnessIconName.Check, size = 16.dp, tint = HarnessTokens.Colors.Text.copy(alpha = 0.78f))
                                }
                                if (entry.children.isNotEmpty()) HarnessText("›", color = color)
                            }
                        }
                        if (submenuKey == key && entry.children.isNotEmpty()) {
                            val provider = remember { object : PopupPositionProvider {
                                override fun calculatePosition(anchorBounds: IntRect, windowSize: IntSize,
                                    layoutDirection: LayoutDirection, popupContentSize: IntSize): IntOffset =
                                    harnessPopoverPosition(anchorBounds, windowSize, popupContentSize,
                                        side = HarnessPopoverSide.End, sideOffset = 0, layoutDirection = layoutDirection)
                            } }
                            val childEntries = entry.children.map { child ->
                                HarnessContextMenuEntry.Item(id = child.key, label = child.text, enabled = child.interactive,
                                    children = child.children.map { HarnessContextMenuEntry.Item(
                                        id = it.key, label = it.text, enabled = it.interactive, selected = it.selected,
                                        testTag = it.testTag, back = it.back,
                                    ) }, selected = child.selected, testTag = child.testTag, back = child.back)
                            }
                            Popup(provider, onDismissRequest = { submenuKey = null }, properties = PopupProperties(focusable = false)) {
                                HarnessMenuCard(
                                    childEntries,
                                    onAction = { childKey ->
                                        submenuKey = null
                                        select(childKey, popupAlive)
                                    },
                                    onDismissRequest = {
                                        submenuKey = null
                                        onExpandedChange(false)
                                    },
                                    compact = true,
                                    menuTestTag = entry.childrenTestTag ?: "context-menu-card",
                                    activeId = activeKey?.takeIf { id -> entry.children.any { it.key == id } },
                                    onHoverItem = { childKey -> activeKey = childKey },
                                    requestInitialFocus = false,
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
public fun HarnessMenuSeparator(modifier: Modifier = Modifier) {
    HorizontalDivider(modifier.padding(vertical = HarnessTokens.Spacing.One).semantics { testTag = "menu-separator" }, color = HarnessTokens.Colors.BorderSubtle)
}
