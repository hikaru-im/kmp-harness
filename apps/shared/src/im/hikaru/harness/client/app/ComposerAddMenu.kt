package im.hikaru.harness.client.app

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.foundation.focusable
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.*
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.*
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupPositionProvider
import androidx.compose.ui.window.PopupProperties
import im.hikaru.harness.ui.foundation.HarnessOverlayScrollbar
import im.hikaru.harness.ui.foundation.HarnessText
import im.hikaru.harness.ui.foundation.HarnessTooltipTrigger
import im.hikaru.harness.ui.foundation.harnessScrollbarMetrics
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

/** The current home composer variant; menu actions keep Harness's existing availability. */
@Composable
internal fun ComposerAddControl(
    menuWidth: Dp, composerTopPx: Float?, attachmentError: String?,
    canAddFiles: Boolean, onAddFiles: () -> Unit, onEscape: () -> Unit,
) {
    var expanded by remember { mutableStateOf(false) }
    var restoreEditorFocus by remember { mutableStateOf(false) }
    LaunchedEffect(expanded) {
        if (!expanded && restoreEditorFocus) {
            restoreEditorFocus = false
            onEscape()
        }
    }
    val density = LocalDensity.current
    Box {
        HarnessTooltipTrigger(attachmentError) { tip ->
            ComposerAddButton(expanded, { expanded = !expanded }, tip)
        }
        if (expanded) {
            val position = remember(composerTopPx, density) {
                object : PopupPositionProvider {
                    override fun calculatePosition(anchorBounds: IntRect, windowSize: IntSize,
                        layoutDirection: LayoutDirection, popupContentSize: IntSize): IntOffset {
                        val margin = with(density) { 8.dp.roundToPx() }
                        val gap = with(density) { 10.dp.roundToPx() }
                        val top = composerTopPx?.roundToInt() ?: anchorBounds.top
                        return IntOffset((anchorBounds.left - margin).coerceIn(margin,
                            (windowSize.width - popupContentSize.width - margin).coerceAtLeast(margin)),
                            (top - popupContentSize.height - gap).coerceAtLeast(margin))
                    }
                }
            }
            Popup(popupPositionProvider = position, onDismissRequest = { expanded = false },
                properties = PopupProperties(focusable = true)) {
                ComposerAddMenu(menuWidth, canAddFiles, onAddFiles = { expanded = false; onAddFiles() },
                    onDismiss = { restoreEditorFocus = true; expanded = false })
            }
        }
    }
}

private data class AddMenuRow(val key: String, val label: String, val detail: String = "")
private val addMenuRows = listOf(
    AddMenuRow("AddFiles", "文件和文件夹"),
    AddMenuRow("AttachClaude", "附加 Claude"),
    AddMenuRow("UseWorkInProject", "在项目中使用 Work", "为新聊天选择项目"),
    AddMenuRow("SetTarget", "目标", "设置要持续追求的目标"),
    AddMenuRow("PlanMode", "计划模式", "开启计划模式"),
    AddMenuRow("Draw", "绘图", "绘制草图"),
    AddMenuRow("Documents", "Documents", "Create and edit documents"),
    AddMenuRow("Pdf", "PDF", "Read, create, and verify PDFs"),
    AddMenuRow("Spreadsheets", "Spreadsheets", "Create and edit spreadsheets"),
    AddMenuRow("Presentations", "Presentations", "Create and edit presentations"),
    AddMenuRow("TemplateCreator", "Template Creator", "Create or update reusable templates from reference content"),
    AddMenuRow("Browser", "浏览器", "Control the in-app browser"),
    AddMenuRow("Computer", "电脑", "Control Mac apps from ChatGPT"),
    AddMenuRow("Visualize", "Visualize", "Create interactive visuals"),
)

@Composable
private fun ComposerAddMenu(width: Dp, canAddFiles: Boolean, onAddFiles: () -> Unit, onDismiss: () -> Unit) {
    var active by remember { mutableIntStateOf(0) }
    val scroll = rememberScrollState()
    val scope = rememberCoroutineScope()
    val focus = remember { FocusRequester() }
    val density = LocalDensity.current
    val ink = ConversationAppearance.ink
    val shape = RoundedCornerShape(20.dp)
    val textStyle = MaterialTheme.typography.bodyMedium.copy(fontSize = 13.sp, lineHeight = (130f / 7f).sp,
        fontWeight = FontWeight(430), letterSpacing = 0.sp)
    fun select(delta: Int) {
        active = (active + delta + addMenuRows.size) % addMenuRows.size
        val top = 26.5625f + active * 28.5625f + if (active >= 6) 30.5625f else 0f
        val topPx = with(density) { top.dp.roundToPx() }
        val bottomPx = with(density) { (top + 28.5625f).dp.roundToPx() }
        scope.launch {
            if (topPx < scroll.value) scroll.scrollTo(topPx)
            else if (bottomPx > scroll.value + scroll.viewportSize) scroll.scrollTo(bottomPx - scroll.viewportSize)
        }
    }
    Box(Modifier.width(width).height(320.dp).testTag("live-composer-add-menu")
        .clip(shape).background(ConversationAppearance.popup).border(1.dp, ink.copy(alpha = .08f), shape)
        .focusRequester(focus).onPreviewKeyEvent { event ->
            if (event.type != KeyEventType.KeyDown) false else when (event.key) {
                Key.DirectionDown -> { select(1); true }
                Key.DirectionUp -> { select(-1); true }
                Key.Escape -> { onDismiss(); true }
                Key.Enter, Key.NumPadEnter -> { if (active == 0 && canAddFiles) onAddFiles(); true }
                else -> false
            }
        }.focusable().padding(5.dp)) {
        Box(Modifier.fillMaxSize()) {
            // Reserve Chromium's measured 11px thin-scrollbar gutter; rows remain 715px at width 736.
            Layout(modifier = Modifier.fillMaxSize().padding(end = 11.dp)
                .testTag("live-composer-add-scroll").verticalScroll(scroll), content = {
                HarnessText("添加", Modifier.fillMaxWidth().testTag("live-composer-add-AddHeading")
                    .padding(horizontal = 8.dp, vertical = 4.dp), color = ink.copy(alpha = .494f), style = textStyle)
                addMenuRows.forEachIndexed { index, row ->
                    if (index == 6) HarnessText("插件", Modifier.fillMaxWidth()
                        .testTag("live-composer-add-PluginsHeading").padding(start = 8.dp, end = 8.dp, top = 8.dp, bottom = 4.dp),
                        color = ink.copy(alpha = .494f), style = textStyle)
                    val interactions = remember { MutableInteractionSource() }
                    val hovered by interactions.collectIsHoveredAsState()
                    LaunchedEffect(hovered) { if (hovered) active = index }
                    val selected = active == index
                    Row(Modifier.fillMaxWidth().testTag("live-composer-add-${row.key}")
                        .semantics(mergeDescendants = true) {
                            role = Role.Button
                            if (index != 0 || !canAddFiles) disabled()
                            this[ComposerAddHovered] = hovered
                            this.selected = selected
                        }
                        .background(if (selected) ink.copy(alpha = .055f) else Color.Transparent, RoundedCornerShape(16.dp))
                        .hoverable(interactions)
                        .clickable(enabled = index == 0 && canAddFiles, interactionSource = interactions, indication = null,
                            onClick = onAddFiles)
                        .padding(horizontal = 8.dp).alpha(if (selected) 1f else .75f),
                        verticalAlignment = Alignment.CenterVertically) {
                        ComposerAddArtwork(index)
                        Spacer(Modifier.width(6.dp))
                        HarnessText(row.label, color = ink, style = textStyle, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        if (row.detail.isNotEmpty()) {
                            Spacer(Modifier.width(8.dp))
                            HarnessText(row.detail, color = ink.copy(alpha = .494f), style = textStyle,
                                maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }
                }
                HarnessText("文件和聊天", Modifier.fillMaxWidth().testTag("live-composer-add-ReferencesHeading")
                    .padding(start = 8.dp, end = 8.dp, top = 8.dp, bottom = 4.dp),
                    color = ink.copy(alpha = .494f), style = textStyle)
                HarnessText("输入内容以搜索文件或聊天", Modifier.fillMaxWidth().testTag("live-composer-add-ReferencesHint")
                    .padding(horizontal = 8.dp, vertical = 5.dp), color = ink.copy(alpha = .494f), style = textStyle)
            }) { measurables, constraints ->
                // Chromium retains fractional line boxes. Round cumulative positions, not each row,
                // so 28.5625px rows don't accumulate a multi-pixel vertical drift in Compose.
                val heights = listOf(26.5625f) + List(6) { 28.5625f } + listOf(30.5625f) + List(8) { 28.5625f } +
                    listOf(30.5625f, 28.5625f)
                var cursor = 0f
                val positioned = measurables.mapIndexed { i, measurable ->
                    val start = (cursor * density.density).roundToInt()
                    cursor += heights[i]
                    val end = (cursor * density.density).roundToInt()
                    measurable.measure(Constraints.fixed(constraints.maxWidth, end - start)) to start
                }
                layout(constraints.maxWidth, (cursor * density.density).roundToInt()) {
                    positioned.forEach { (placeable, y) -> placeable.placeRelative(0, y) }
                }
            }
            // Original: a scroll(self y) mask with a 16px edge fade, not a timed open animation.
            if (scroll.value > 0) Box(Modifier.fillMaxWidth().height(16.dp).align(Alignment.TopCenter)
                .background(Brush.verticalGradient(listOf(ConversationAppearance.popup, Color.Transparent))))
            if (scroll.value < scroll.maxValue) Box(Modifier.fillMaxWidth().height(16.dp).align(Alignment.BottomCenter)
                .background(Brush.verticalGradient(listOf(Color.Transparent, ConversationAppearance.popup))))
            HarnessOverlayScrollbar(metrics = harnessScrollbarMetrics(scroll.value, scroll.maxValue, scroll.viewportSize),
                modifier = Modifier.align(Alignment.CenterEnd).width(11.dp).fillMaxHeight(),
                onScrollToFraction = { fraction -> scope.launch { scroll.scrollTo((fraction * scroll.maxValue).roundToInt()) } },
                onScrollBy = { delta -> scope.launch { scroll.scrollTo((scroll.value + delta).roundToInt()) } },
                testTag = "live-composer-add-scrollbar")
        }
    }
    LaunchedEffect(Unit) { focus.requestFocus() }
}
