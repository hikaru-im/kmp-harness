package im.hikaru.harness.ui.foundation

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathFillType
import androidx.compose.ui.graphics.drawscope.DrawStyle
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Fill
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/** Semantic icon names used by the shared UI. Icons are vector drawn, never text glyphs or emoji. */
public enum class HarnessIconName {
    Menu,
    ChevronLeft,
    ChevronRight,
    ChevronDown,
    Rename,
    Eye,
    Branch,
    Trash,
    Section,
    Plus,
    Search,
    Settings,
    User,
    Host,
    Send,
    Stop,
    Attach,
    More,
    Refresh,
    Share,
    Copy,
    Download,
    Warning,
    Check,
    Close,
    Home,
    /** Solid house drawn when Home is the selected rail destination. */
    HomeFilled,
    Clock,
    /** Solid clock drawn when Recent is the selected rail destination. */
    ClockFilled,
    Folder,
    /** Solid folder drawn when Projects is the selected rail destination. */
    FolderFilled,
    /** Folder outline with an add-plus sign for picking/adding source directories. */
    FolderAdd,
    /** Plug and cable, the artwork Codex uses for its Plugins rail destination. */
    Plug,
    /** Solid plug drawn when Plugins is the selected rail destination. */
    PlugFilled,
    /** Isometric 3D cube, the exact 16-unit artwork Codex uses for Skills (`技能`). */
    Skill,
    /** Model Context Protocol diagonal waves/plug logo, transcribed from Codex's `添加 MCP 服务器` menu item. */
    Mcp,
    /** Calendar outline with two top binding posts and a centered checkmark (`scheduled-landing-calendar-cutout`). */
    CalendarCheck,
    /** Pause bars inside a circle, transcribed from Codex's scheduled task overflow menu `暂停` item. */
    PauseCircle,
    /** Play triangle inside a circle, transcribed from Codex's scheduled task overflow menu `继续` item. */
    PlayCircle,
    /** Chain link glyph, transcribed from Codex's scheduled task overflow menu `复制任务链接` item. */
    Link,
    /**
     * Three vertical bars, the artwork Codex uses for its Library rail destination
     * ([sidebar-library-icon]). Codex ships no separate solid variant, so selection keeps this outline.
     */
    Library,
    /**
     * Two overlapping photo frames, the artwork Codex uses for its Images rail destination
     * ([sidebar-images-icon]). Codex ships no separate solid variant, so selection keeps this outline.
     */
    Images,
    Pin,
    Archive,
    /** Notification bell header action of the workspace navigator. */
    Bell,
    /**
     * Pencil in a rounded square, the artwork Codex uses for its New Chat row
     * (`CGPT_Icon_NewChatPencil`, `sidebar-new-chat-icon`).
     */
    NewChat,
    /**
     * The speech bubble the live strip gives its 聊天 tab in 完整视图 — Codex's `chat-bubble-light-16`
     * (`M13.4746 8.00037…`, viewBox `0 0 16 16`, one filled path, ink 1.475..14.525). The pinned
     * conversation tab carries it in place of a tab-kind icon, before the 聊天 label.
     */
    ChatBubble,
    /** Sign-out glyph for the profile-dropdown log-out item (bracket plus an arrow leaving it). */
    SignOut,
    /** Arrow leaving its box at the top right; the Settings capture's external-link row marker. */
    ExternalLink,
    PanelRight,
    /**
     * Long-shafted return arrow, the artwork the live Codex tab bar draws for 返回
     * (`M6.96231 2.96214…` on its 16-unit grid). [ArrowRight] is the same artwork mirrored, which is
     * what Codex does for 前进 — it ships one path and flips the transform.
     */
    ArrowLeft,
    ArrowRight,
    /** Upward sort arrow (`arrow-up-md-light-16` on Codex's 16-unit grid); rotate 180° for descending. */
    ArrowUp,
    /** Filled circle with cut-out × (`xmark-circle-fill-regular-16`), used for Codex search clear buttons. */
    CloseCircleFilled,
    /**
     * Rounded rectangle with a flush left panel divider, the live Codex 隐藏侧边栏 control
     * (16-unit grid, `fill-rule: evenodd`).
     */
    SidebarToggle,
    /**
     * Rounded rectangle cut by a centred vertical divider, the live Codex 隐藏标签页 control — the same
     * artwork the tab-strip toggle draws (16-unit grid, `fill-rule: evenodd`).
     */
    SplitView,
    /**
     * Two opposing corner brackets, the live Codex 进入完整视图 control: the bottom-left and top-right
     * arrowheads of a 16-unit grid, drawn as two closed subpaths.
     */
    FullView,
    /**
     * Rounded square with a plus inside, the live Codex 新建标签页 control — the tab strip's plus while
     * the side panel is closed, and the strip's own trailing plus while it is open. Not [Plus]: the live
     * glyph is the plus *inside a panel outline*, and the outline is what tells it apart from a plain
     * 添加 at a glance.
     */
    PanelAdd,
    /** Three stacked, shortening bars (`filter_list`), the task-filter control's glyph. */
    Filter,
    /**
     * Three flat dots in a row, the glyph the rail 探索 slot uses. Measured from the live Codex rail
     * (`svg[viewBox="0 0 20 20"]` on the 探索 button): three filled circles of radius ~1.5 at y=10,
     * centred on x = 4.17 / 10 / 15.83.
     */
    Explore,
    /**
     * The Codex 项目 glyph: a rounded box with a tab slot at the top-left and a horizontal shelf.
     * Transcribed from the live 探索 menu row's 16x16 leading icon path.
     */
    Projects,
    /**
     * Pushpin (thumbtack), the 探索 menu row's trailing pin control. Transcribed from the live 16x16
     * pin button path; the outline is the un-pinned state.
     */
    Pushpin,
    /** Solid pushpin, the pinned state of [Pushpin]. */
    PushpinFilled,
    /** Solid three-bar library glyph, the selected state of [Library]. */
    LibraryFilled,
    /** Solid project box, the selected state of [Projects]. */
    ProjectsFilled,
}

@Composable
public fun HarnessIcon(
    name: HarnessIconName,
    modifier: Modifier = Modifier,
    tint: Color = HarnessTokens.Colors.Text,
    size: Dp = HarnessTokens.Control.Icon,
    glyphScale: Float = 1f,
    strokeRatio: Float = DEFAULT_ICON_STROKE_RATIO,
) {
    Canvas(modifier = modifier.size(size)) {
        val box = this.size.minDimension
        val artwork = box * glyphScale
        val stroke =
            Stroke(
                width = artwork * strokeRatio,
                cap = StrokeCap.Round,
                join = StrokeJoin.Round,
            )
        // The shared artwork fills 0.64 of its reference square; translating + scaling lets a caller
        // render the same glyph at a wider extent (the Codex rail glyphs fill 16 of 20px).
        translate((box - artwork) / 2f, (box - artwork) / 2f) {
            drawHarnessIcon(name, tint, artwork, stroke)
        }
    }
}

/**
 * Pairs an outline destination glyph with the solid variant Codex draws when that destination is
 * selected (`railIcons.selected` in app.asar). Names without a solid variant return themselves.
 */
public fun HarnessIconName.filledVariant(): HarnessIconName =
    when (this) {
        HarnessIconName.Home -> HarnessIconName.HomeFilled
        HarnessIconName.Clock -> HarnessIconName.ClockFilled
        HarnessIconName.Folder -> HarnessIconName.FolderFilled
        HarnessIconName.Plug -> HarnessIconName.PlugFilled
        HarnessIconName.Library -> HarnessIconName.LibraryFilled
        HarnessIconName.Projects -> HarnessIconName.ProjectsFilled
        HarnessIconName.Pushpin -> HarnessIconName.PushpinFilled
        else -> this
    }

private const val DEFAULT_ICON_STROKE_RATIO: Float = 0.095f
/**
 * Home artwork bounds on the Codex 20-unit icon grid, shared by [HarnessIconName.Home] and
 * [HarnessIconName.HomeFilled].
 *
 * Home has no `app.asar` icon chunk (see docs/desktop-ui/reference/codex-rail-icons.md), so these
 * bounds are matched to the user's Codex rail screenshot and the rail component sheet: every rail
 * glyph fills the 2.5..17.5 grid extent, and a stroked glyph then reaches the 16-of-20px rail extent.
 * The outline and the solid variant share one silhouette so selection does not change the shape.
 */
public object HomeGlyphGrid {
    public const val LEFT: Float = 2.5f
    public const val RIGHT: Float = 17.5f
    public const val TOP: Float = 2.5f
    public const val BOTTOM: Float = 17.5f
    /** Grid span of the artwork on both axes. */
    public const val SPAN: Float = RIGHT - LEFT
    /** Roof eave line: where the roof meets the walls. */
    public const val EAVE: Float = 8.1f
    public const val DOOR_LEFT: Float = 8.6f
    public const val DOOR_RIGHT: Float = 11.4f
    public const val DOOR_TOP: Float = 10.6f
    /** Bottom-corner radius of the body. */
    public const val CORNER: Float = 1.4f
}

/**
 * Rail glyphs are authored on the Codex 20x20 icon grid so their proportions survive a redraw.
 * The coordinates come from the icon bundles in `app.asar` (`sidebar-projects-icon`,
 * `sidebar-tasks-icon`, `sidebar-plugins-icon`); the extraction and the per-glyph comparison are in
 * docs/desktop-ui/reference/codex-rail-icons.md.
 *
 * [HarnessIcon] draws into an artwork box of `box * glyphScale`, not into the 20-unit grid, so every
 * grid value is mapped through this helper. The rail renders at 23 units (the 20-unit grid plus a
 * 1.5-unit bleed on each side), and at that scale [at] reproduces the grid coordinate exactly.
 */
private class CodexGrid(min: Float) : CodexUnit {
    private val unit = min / (CODEX_ICON_GRID + CODEX_ICON_BLEED * 2f)

    /** Grid coordinate, including the bleed that keeps a full-bleed glyph inside the artwork box. */
    override fun at(coordinate: Float): Float = (coordinate + CODEX_ICON_BLEED) * unit

    /** Grid length; unlike [at] it is not shifted by the bleed. */
    fun len(length: Float): Float = length * unit
}

/** One Codex icon grid, mapping a path coordinate onto the artwork box. */
private interface CodexUnit {
    fun at(coordinate: Float): Float
}

/**
 * The Codex controls whose `<svg>` carries `viewBox="0 0 16 16"` (the title-bar arrows, the panel and
 * split-view boxes, the plus) have no bleed: the artwork is drawn straight onto the 16-unit box, so a
 * path coordinate maps by a plain `min / 16` scale. Transcribing those paths through [CodexGrid]
 * would inset them by the 1.5-unit bleed and render them ~15% small.
 */
private class CodexGrid16(min: Float) : CodexUnit {
    private val unit = min / 16f

    override fun at(coordinate: Float): Float = coordinate * unit
}

/**
 * Writes a transcribed `<path d="…">` onto an icon box. The coordinate overloads take the numbers
 * exactly as they appear in the live SVG, so the glyph can be diffed against its source by eye
 * instead of against a wall of `grid.at(…)` calls.
 */
private class CodexArtwork(private val grid: CodexUnit) {
    val path: Path = Path()

    fun moveTo(x: Float, y: Float): CodexArtwork = apply { path.moveTo(grid.at(x), grid.at(y)) }
    fun lineTo(x: Float, y: Float): CodexArtwork = apply { path.lineTo(grid.at(x), grid.at(y)) }
    fun cubicTo(x1: Float, y1: Float, x2: Float, y2: Float, x3: Float, y3: Float): CodexArtwork =
        apply { path.cubicTo(grid.at(x1), grid.at(y1), grid.at(x2), grid.at(y2), grid.at(x3), grid.at(y3)) }
    fun close(): CodexArtwork = apply { path.close() }

    /** `fill-rule: evenodd`, which the Codex panel and split-view boxes use to cut their dividers out. */
    fun evenOdd(): CodexArtwork = apply { path.fillType = PathFillType.EvenOdd }
}

private fun artwork16(min: Float): CodexArtwork = CodexArtwork(CodexGrid16(min))
private fun artwork20(min: Float): CodexArtwork = CodexArtwork(CodexGrid(min))

/**
 * The live tab bar's 返回 glyph, transcribed from the 16-unit path it ships. 前进 is the same artwork
 * mirrored onto the vertical centre line rather than a second path, which is what Codex does too.
 */
private fun returnArrow(min: Float): Path = artwork16(min).apply {
    moveTo(6.96231f, 2.96214f)
    cubicTo(7.16727f, 2.7574f, 7.49953f, 2.75742f, 7.7045f, 2.96214f)
    cubicTo(7.90913f, 3.16712f, 7.9092f, 3.49939f, 7.7045f, 3.70433f)
    lineTo(3.93301f, 7.47483f)
    lineTo(13.3334f, 7.47483f)
    cubicTo(13.6232f, 7.47501f, 13.8578f, 7.71038f, 13.8578f, 8.00022f)
    cubicTo(13.8577f, 8.28999f, 13.6232f, 8.52544f, 13.3334f, 8.52562f)
    lineTo(3.93301f, 8.52562f)
    lineTo(7.7045f, 12.2951f)
    cubicTo(7.90924f, 12.5001f, 7.90909f, 12.8323f, 7.7045f, 13.0373f)
    cubicTo(7.49953f, 13.2423f, 7.16735f, 13.2422f, 6.96231f, 13.0373f)
    lineTo(2.53067f, 8.60667f)
    lineTo(2.47208f, 8.54124f)
    cubicTo(2.21571f, 8.22666f, 2.21566f, 7.77279f, 2.47208f, 7.45823f)
    lineTo(2.53067f, 7.3928f)
    close()
}.path

private const val CODEX_ICON_GRID: Float = 20f
private const val CODEX_ICON_BLEED: Float = 1.5f

private fun DrawScope.drawHarnessIcon(
    name: HarnessIconName,
    color: Color,
    min: Float,
    stroke: Stroke,
) {
    val left = min * 0.18f
    val right = min * 0.82f
    val center = min * 0.5f

    when (name) {
        HarnessIconName.Menu -> {
            listOf(0.28f, 0.5f, 0.72f).forEach { y ->
                drawLine(color, Offset(left, min * y), Offset(right, min * y), stroke.width, StrokeCap.Round)
            }
        }
        HarnessIconName.Filter -> {
            drawLine(color, Offset(left, min * 0.33f), Offset(right, min * 0.33f), stroke.width, StrokeCap.Round)
            drawLine(color, Offset(min * 0.32f, min * 0.5f), Offset(min * 0.68f, min * 0.5f), stroke.width, StrokeCap.Round)
            drawLine(color, Offset(min * 0.44f, min * 0.67f), Offset(min * 0.56f, min * 0.67f), stroke.width, StrokeCap.Round)
        }
        HarnessIconName.ChevronLeft -> drawPath(pathOf(min, 0.60f, 0.27f, 0.40f, 0.50f, 0.60f, 0.73f), color, style = stroke)
        HarnessIconName.ChevronRight -> drawPath(pathOf(min, 0.40f, 0.27f, 0.60f, 0.50f, 0.40f, 0.73f), color, style = stroke)
        HarnessIconName.ChevronDown -> drawPath(pathOf(min, 0.27f, 0.40f, 0.50f, 0.60f, 0.73f, 0.40f), color, style = stroke)
        HarnessIconName.Rename -> {
            drawPath(pathOf(min, .20f, .79f, .25f, .57f, .66f, .16f, .83f, .33f, .42f, .74f, .20f, .79f), color, style = stroke)
            drawPath(pathOf(min, .58f, .24f, .75f, .41f), color, style = stroke)
        }
        HarnessIconName.Eye -> {
            drawPath(Path().apply {
                moveTo(min * .08f, min * .5f)
                cubicTo(min * .30f, min * .12f, min * .70f, min * .12f, min * .92f, min * .5f)
                cubicTo(min * .70f, min * .88f, min * .30f, min * .88f, min * .08f, min * .5f)
                close()
            }, color, style = stroke)
            drawCircle(color, min * .13f, Offset(center, center), style = stroke)
        }
        HarnessIconName.Branch -> {
            listOf(Offset(min * .28f, min * .19f), Offset(min * .28f, min * .81f), Offset(min * .76f, min * .19f)).forEach {
                drawCircle(color, min * .10f, it, style = stroke)
            }
            drawLine(color, Offset(min * .28f, min * .29f), Offset(min * .28f, min * .71f), stroke.width)
            drawPath(Path().apply {
                moveTo(min * .28f, min * .60f)
                cubicTo(min * .28f, min * .40f, min * .76f, min * .60f, min * .76f, min * .29f)
            }, color, style = stroke)
        }
        HarnessIconName.Trash -> {
            drawPath(pathOf(min, .17f, .28f, .83f, .28f), color, style = stroke)
            drawPath(pathOf(min, .38f, .26f, .38f, .13f, .62f, .13f, .62f, .26f), color, style = stroke)
            drawPath(pathOf(min, .25f, .29f, .30f, .86f, .70f, .86f, .75f, .29f), color, style = stroke)
            drawPath(pathOf(min, .42f, .41f, .44f, .73f), color, style = stroke)
            drawPath(pathOf(min, .58f, .41f, .56f, .73f), color, style = stroke)
        }
        HarnessIconName.Section -> listOf(.25f, .50f, .75f).forEach { y ->
            drawCircle(color, min * .045f, Offset(min * .18f, min * y))
            drawLine(color, Offset(min * .36f, min * y), Offset(min * .84f, min * y), stroke.width, StrokeCap.Round)
        }
        HarnessIconName.Plus -> {
            // Codex's own plus: a filled outline of four 1.05-unit arms with round joins, spanning
            // 2.14..13.86 of the 16-unit grid. A fill, not two strokes, so the measured arm width
            // (1.05 of 16 — about 1px at the 16px display size) is not lost to the stroke ratio.
            drawPath(
                artwork16(min).apply {
                    moveTo(8.00049f, 2.14111f)
                    cubicTo(8.29021f, 2.14138f, 8.52588f, 2.37672f, 8.52588f, 2.6665f)
                    lineTo(8.52588f, 7.4751f)
                    lineTo(13.3335f, 7.4751f)
                    cubicTo(13.6233f, 7.47527f, 13.8579f, 7.71065f, 13.8579f, 8.00049f)
                    cubicTo(13.8576f, 8.29011f, 13.6231f, 8.5257f, 13.3335f, 8.52588f)
                    lineTo(8.52588f, 8.52588f)
                    lineTo(8.52588f, 13.3335f)
                    cubicTo(8.5257f, 13.6231f, 8.29011f, 13.8576f, 8.00049f, 13.8579f)
                    cubicTo(7.71065f, 13.8579f, 7.47527f, 13.6233f, 7.4751f, 13.3335f)
                    lineTo(7.4751f, 8.52588f)
                    lineTo(2.6665f, 8.52588f)
                    cubicTo(2.37672f, 8.52588f, 2.14138f, 8.29021f, 2.14111f, 8.00049f)
                    cubicTo(2.14111f, 7.71054f, 2.37655f, 7.4751f, 2.6665f, 7.4751f)
                    lineTo(7.4751f, 7.4751f)
                    lineTo(7.4751f, 2.6665f)
                    cubicTo(7.4751f, 2.37655f, 7.71054f, 2.14111f, 8.00049f, 2.14111f)
                    close()
                }.path,
                color,
            )
        }
        HarnessIconName.Search -> {
            drawCircle(color, radius = min * 0.28f, center = Offset(min * 0.43f, min * 0.43f), style = stroke)
            drawLine(color, Offset(min * 0.63f, min * 0.63f), Offset(min * 0.80f, min * 0.80f), stroke.width, StrokeCap.Round)
        }
        HarnessIconName.Settings -> {
            val gear = Path().apply {
                repeat(48) { index ->
                    val angle = (index * 7.5f - 90f) * kotlin.math.PI.toFloat() / 180f
                    val radius = min * if (index % 6 in 1..3) 0.44f else 0.33f
                    val x = center + kotlin.math.cos(angle) * radius
                    val y = center + kotlin.math.sin(angle) * radius
                    if (index == 0) moveTo(x, y) else lineTo(x, y)
                }
                close()
            }
            drawPath(gear, color, style = Stroke(stroke.width, join = StrokeJoin.Round))
            drawCircle(color, radius = min * 0.14f, center = Offset(center, center), style = stroke)
        }
        HarnessIconName.User -> {
            drawCircle(color, radius = min * 0.15f, center = Offset(center, min * 0.29f), style = stroke)
            drawArc(
                color,
                180f,
                180f,
                false,
                topLeft = Offset(min * 0.20f, min * 0.52f),
                size = Size(min * 0.60f, min * 0.60f),
                style = stroke,
            )
        }
        HarnessIconName.Host -> {
            drawRoundRect(color, Offset(min * 0.16f, min * 0.18f), Size(min * 0.68f, min * 0.48f), cornerRadius = CornerRadius(min * 0.05f), style = stroke)
            drawLine(color, Offset(min * 0.36f, min * 0.79f), Offset(min * 0.64f, min * 0.79f), stroke.width, StrokeCap.Round)
            drawLine(color, Offset(center, min * 0.66f), Offset(center, min * 0.79f), stroke.width, StrokeCap.Round)
        }
        HarnessIconName.Send -> {
            val path = Path().apply {
                moveTo(min * 0.18f, min * 0.22f)
                lineTo(min * 0.82f, center)
                lineTo(min * 0.18f, min * 0.78f)
                lineTo(min * 0.36f, center)
                close()
            }
            drawPath(path, color, style = stroke)
            drawLine(color, Offset(min * 0.36f, center), Offset(min * 0.82f, center), stroke.width, StrokeCap.Round)
        }
        HarnessIconName.Stop -> drawRoundRect(color, Offset(min * 0.26f, min * 0.26f), Size(min * 0.48f, min * 0.48f), cornerRadius = CornerRadius(min * 0.05f), style = Fill)
        HarnessIconName.Attach -> {
            val path = Path().apply {
                moveTo(min * 0.62f, min * 0.30f)
                lineTo(min * 0.38f, min * 0.54f)
                cubicTo(min * 0.22f, min * 0.70f, min * 0.47f, min * 0.92f, min * 0.64f, min * 0.75f)
                lineTo(min * 0.78f, min * 0.61f)
            }
            drawPath(path, color, style = stroke)
            drawPath(pathOf(min, 0.54f, 0.36f, 0.38f, 0.52f, 0.68f, 0.48f, 0.74f), color, style = stroke)
        }
        HarnessIconName.More -> listOf(0.28f, 0.5f, 0.72f).forEach { x -> drawCircle(color, min * 0.065f, Offset(min * x, center)) }
        // Codex `arrows-rotate` / refresh icon (16-unit grid, two opposing curved arrows).
        HarnessIconName.Refresh -> drawPath(
            artwork16(min).apply {
                moveTo(14.0250f, 8.2250f)
                cubicTo(14.3125f, 8.2625f, 14.5125f, 8.5250f, 14.4750f, 8.8125f)
                cubicTo(14.0750f, 12.0375f, 11.3125f, 14.5250f, 7.9625f, 14.5250f)
                cubicTo(6.1125f, 14.5250f, 4.4000f, 13.7500f, 3.1875f, 12.5125f)
                lineTo(3.1875f, 14.0000f)
                cubicTo(3.1875f, 14.2875f, 2.9625f, 14.5250f, 2.6625f, 14.5250f)
                cubicTo(2.3750f, 14.5250f, 2.1375f, 14.2875f, 2.1375f, 14.0000f)
                lineTo(2.1375f, 11.5000f)
                cubicTo(2.1375f, 10.9250f, 2.6000f, 10.4750f, 3.1625f, 10.4750f)
                lineTo(5.6625f, 10.4750f)
                cubicTo(5.9625f, 10.4750f, 6.1875f, 10.7125f, 6.1875f, 11.0000f)
                cubicTo(6.1875f, 11.2875f, 5.9625f, 11.5250f, 5.6625f, 11.5250f)
                lineTo(3.7000f, 11.5250f)
                cubicTo(4.7250f, 12.7125f, 6.2750f, 13.4750f, 7.9625f, 13.4750f)
                cubicTo(10.7750f, 13.4750f, 13.1000f, 11.3750f, 13.4375f, 8.6750f)
                cubicTo(13.4750f, 8.3875f, 13.7375f, 8.1875f, 14.0250f, 8.2250f)
                close()
                moveTo(13.3375f, 1.4750f)
                cubicTo(13.6250f, 1.4750f, 13.8625f, 1.7125f, 13.8625f, 2.0000f)
                lineTo(13.8625f, 4.5000f)
                cubicTo(13.8625f, 5.0625f, 13.4000f, 5.5250f, 12.8375f, 5.5250f)
                lineTo(10.3375f, 5.5250f)
                cubicTo(10.0375f, 5.5250f, 9.8125f, 5.2875f, 9.8125f, 5.0000f)
                cubicTo(9.8125f, 4.7125f, 10.0375f, 4.4750f, 10.3375f, 4.4750f)
                lineTo(12.2875f, 4.4750f)
                cubicTo(11.2750f, 3.2875f, 9.7250f, 2.5250f, 8.0375f, 2.5250f)
                cubicTo(5.2250f, 2.5250f, 2.9000f, 4.6250f, 2.5625f, 7.3125f)
                cubicTo(2.5250f, 7.6000f, 2.2625f, 7.8125f, 1.9750f, 7.7750f)
                cubicTo(1.6875f, 7.7375f, 1.4875f, 7.4750f, 1.5250f, 7.1875f)
                cubicTo(1.9250f, 3.9625f, 4.6875f, 1.4750f, 8.0375f, 1.4750f)
                cubicTo(9.8875f, 1.4750f, 11.6000f, 2.2500f, 12.8125f, 3.4875f)
                lineTo(12.8125f, 2.0000f)
                cubicTo(12.8125f, 1.7125f, 13.0375f, 1.4750f, 13.3375f, 1.4750f)
                close()
            }.path,
            color,
        )
        HarnessIconName.Share -> {
            drawLine(color, Offset(min * 0.34f, min * 0.48f), Offset(min * 0.66f, min * 0.30f), stroke.width, StrokeCap.Round)
            drawLine(color, Offset(min * 0.34f, min * 0.52f), Offset(min * 0.66f, min * 0.70f), stroke.width, StrokeCap.Round)
            listOf(Offset(min * 0.27f, center), Offset(min * 0.73f, min * 0.24f), Offset(min * 0.73f, min * 0.76f)).forEach { drawCircle(color, min * 0.10f, it, style = stroke) }
        }
        HarnessIconName.Copy -> {
            drawRoundRect(color, Offset(min * 0.29f, min * 0.18f), Size(min * 0.47f, min * 0.53f), cornerRadius = CornerRadius(min * 0.05f), style = stroke)
            drawRoundRect(color, Offset(min * 0.18f, min * 0.30f), Size(min * 0.47f, min * 0.53f), cornerRadius = CornerRadius(min * 0.05f), style = stroke)
        }
        HarnessIconName.Warning -> {
            val path = Path().apply {
                moveTo(center, min * 0.16f)
                lineTo(min * 0.84f, min * 0.80f)
                lineTo(min * 0.16f, min * 0.80f)
                close()
            }
            drawPath(path, color, style = stroke)
            drawLine(color, Offset(center, min * 0.38f), Offset(center, min * 0.59f), stroke.width, StrokeCap.Round)
            drawCircle(color, min * 0.035f, Offset(center, min * 0.70f))
        }
        HarnessIconName.Check -> {
            // Exact 16-unit checkmark glyph captured from live Codex dropdowns (`viewBox="0 0 16 16"`).
            drawPath(
                artwork16(min).apply {
                    moveTo(12.725f, 3f)
                    cubicTo(12.8875f, 2.7625f, 13.2125f, 2.7f, 13.45f, 2.8625f)
                    cubicTo(13.6875f, 3.025f, 13.75f, 3.35f, 13.5875f, 3.5875f)
                    lineTo(7.2f, 12.85f)
                    cubicTo(6.975f, 13.1625f, 6.525f, 13.2125f, 6.25f, 12.9375f)
                    lineTo(2.4625f, 9.175f)
                    cubicTo(2.25f, 8.975f, 2.25f, 8.65f, 2.4625f, 8.4375f)
                    cubicTo(2.6625f, 8.2375f, 3f, 8.2375f, 3.2f, 8.4375f)
                    lineTo(6.625f, 11.8375f)
                    lineTo(12.725f, 3f)
                    close()
                }.path,
                color,
            )
        }
        HarnessIconName.Close -> {
            // The tab-close cross from the live tab bar: a filled outline on the 20-unit grid,
            // spanning 4.88..15.92 with ~1.2-unit arms (0.84px at the 14px display size).
            drawPath(
                artwork20(min).apply {
                    moveTo(14.6549f, 5.57307f)
                    cubicTo(14.9283f, 5.2997f, 15.3718f, 5.2997f, 15.6451f, 5.57307f)
                    cubicTo(15.9185f, 5.84643f, 15.9185f, 6.28993f, 15.6451f, 6.5633f)
                    lineTo(11.3903f, 10.8182f)
                    lineTo(15.6451f, 15.0731f)
                    lineTo(15.735f, 15.1834f)
                    cubicTo(15.9141f, 15.4551f, 15.8842f, 15.8242f, 15.6451f, 16.0633f)
                    cubicTo(15.4061f, 16.3024f, 15.0369f, 16.3322f, 14.7653f, 16.1531f)
                    lineTo(14.6549f, 16.0633f)
                    lineTo(10.4f, 11.8084f)
                    lineTo(6.14515f, 16.0633f)
                    cubicTo(5.87178f, 16.3367f, 5.42828f, 16.3367f, 5.15492f, 16.0633f)
                    cubicTo(4.88155f, 15.7899f, 4.88155f, 15.3464f, 5.15492f, 15.0731f)
                    lineTo(9.4098f, 10.8182f)
                    lineTo(5.15492f, 6.5633f)
                    lineTo(5.06507f, 6.45295f)
                    cubicTo(4.88597f, 6.18128f, 4.91584f, 5.81214f, 5.15492f, 5.57307f)
                    cubicTo(5.39399f, 5.33399f, 5.76313f, 5.30413f, 6.0348f, 5.48322f)
                    lineTo(6.14515f, 5.57307f)
                    lineTo(10.4f, 9.82795f)
                    lineTo(14.6549f, 5.57307f)
                    close()
                }.path,
                color,
            )
        }
        HarnessIconName.Home -> {
            // Home has no app.asar icon chunk; the silhouette follows the Codex rail screenshot and
            // the rail component sheet, on the same 2.5..17.5 grid extent as the other rail glyphs.
            val g = CodexGrid(min)
            val left = HomeGlyphGrid.LEFT
            val right = HomeGlyphGrid.RIGHT
            val top = HomeGlyphGrid.TOP
            val bottom = HomeGlyphGrid.BOTTOM
            val eave = HomeGlyphGrid.EAVE
            val corner = HomeGlyphGrid.CORNER
            drawPath(
                Path().apply {
                    moveTo(g.at(left), g.at(eave))
                    lineTo(g.at(10f), g.at(top))
                    lineTo(g.at(right), g.at(eave))
                },
                color,
                style = stroke,
            )
            drawPath(
                Path().apply {
                    moveTo(g.at(left), g.at(eave))
                    lineTo(g.at(left), g.at(bottom - corner))
                    cubicTo(
                        g.at(left),
                        g.at(bottom - corner * 0.45f),
                        g.at(left + corner * 0.45f),
                        g.at(bottom),
                        g.at(left + corner),
                        g.at(bottom),
                    )
                    lineTo(g.at(HomeGlyphGrid.DOOR_LEFT), g.at(bottom))
                    lineTo(g.at(HomeGlyphGrid.DOOR_LEFT), g.at(HomeGlyphGrid.DOOR_TOP))
                    lineTo(g.at(HomeGlyphGrid.DOOR_RIGHT), g.at(HomeGlyphGrid.DOOR_TOP))
                    lineTo(g.at(HomeGlyphGrid.DOOR_RIGHT), g.at(bottom))
                    lineTo(g.at(right - corner), g.at(bottom))
                    cubicTo(
                        g.at(right - corner * 0.45f),
                        g.at(bottom),
                        g.at(right),
                        g.at(bottom - corner * 0.45f),
                        g.at(right),
                        g.at(bottom - corner),
                    )
                    lineTo(g.at(right), g.at(eave))
                },
                color,
                style = stroke,
            )
        }
        HarnessIconName.HomeFilled -> {
            val g = CodexGrid(min)
            val left = HomeGlyphGrid.LEFT
            val right = HomeGlyphGrid.RIGHT
            val top = HomeGlyphGrid.TOP
            val bottom = HomeGlyphGrid.BOTTOM
            val eave = HomeGlyphGrid.EAVE
            val corner = HomeGlyphGrid.CORNER
            val doorLeft = HomeGlyphGrid.DOOR_LEFT
            val doorRight = HomeGlyphGrid.DOOR_RIGHT
            val doorTop = HomeGlyphGrid.DOOR_TOP
            val path =
                Path().apply {
                    moveTo(g.at(10f), g.at(top))
                    lineTo(g.at(right), g.at(eave))
                    lineTo(g.at(right), g.at(bottom - corner))
                    cubicTo(
                        g.at(right),
                        g.at(bottom - corner * 0.45f),
                        g.at(right - corner * 0.45f),
                        g.at(bottom),
                        g.at(right - corner),
                        g.at(bottom),
                    )
                    lineTo(g.at(doorRight), g.at(bottom))
                    lineTo(g.at(doorRight), g.at(doorTop))
                    lineTo(g.at(doorLeft), g.at(doorTop))
                    lineTo(g.at(doorLeft), g.at(bottom))
                    lineTo(g.at(left + corner), g.at(bottom))
                    cubicTo(
                        g.at(left + corner * 0.45f),
                        g.at(bottom),
                        g.at(left),
                        g.at(bottom - corner * 0.45f),
                        g.at(left),
                        g.at(bottom - corner),
                    )
                    lineTo(g.at(left), g.at(eave))
                    close()
                }
            drawPath(path, color, style = Fill)
        }
        HarnessIconName.Clock -> {
            // Codex's Tasks glyph: a 7.5-radius face with hands at 12 and about 7:30.
            val g = CodexGrid(min)
            val pivot = Offset(g.at(11.05f), g.at(11.05f))
            drawCircle(color, radius = g.len(7.5f), center = Offset(g.at(10f), g.at(10f)), style = stroke)
            drawLine(color, pivot, Offset(g.at(11.05f), g.at(6.9f)), stroke.width, StrokeCap.Round)
            drawLine(color, pivot, Offset(g.at(8.95f), g.at(13.15f)), stroke.width, StrokeCap.Round)
        }
        HarnessIconName.ClockFilled -> {
            // Solid disc with the two hands punched out through an even-odd fill.
            val g = CodexGrid(min)
            val pivot = Offset(g.at(11.05f), g.at(11.05f))
            val hand = g.len(0.72f)
            val face =
                Path().apply {
                    fillType = PathFillType.EvenOdd
                    addOval(
                        Rect(
                            Offset(g.at(10f) - g.len(7.5f), g.at(10f) - g.len(7.5f)),
                            Size(g.len(15f), g.len(15f)),
                        ),
                    )
                    addRect(Rect(Offset(pivot.x - hand / 2f, g.at(6.9f)), Size(hand, pivot.y - g.at(6.9f))))
                    slot(pivot, Offset(g.at(8.95f), g.at(13.15f)), hand)
                }
            drawPath(face, color, style = Fill)
        }
        HarnessIconName.Folder -> {
            // Codex draws the Projects folder as two paths: the body and the tabbed top edge.
            val g = CodexGrid(min)
            drawPath(folderBodyPath(g), color, style = stroke)
            drawPath(folderTopPath(g), color, style = stroke)
        }
        HarnessIconName.FolderFilled -> {
            val g = CodexGrid(min)
            drawPath(folderBodyPath(g), color, style = Fill)
            drawPath(folderTopPath(g), color, style = stroke)
        }
        HarnessIconName.FolderAdd -> {
            val g = CodexGrid(min)
            val outline = Path().apply {
                moveTo(g.at(9.8f), g.at(16.2f))
                lineTo(g.at(4.4f), g.at(16.2f))
                cubicTo(g.at(3.1f), g.at(16.2f), g.at(2.4f), g.at(15.5f), g.at(2.4f), g.at(14.2f))
                lineTo(g.at(2.4f), g.at(5.8f))
                cubicTo(g.at(2.4f), g.at(4.5f), g.at(3.1f), g.at(3.8f), g.at(4.4f), g.at(3.8f))
                lineTo(g.at(7.6f), g.at(3.8f))
                lineTo(g.at(9.4f), g.at(5.6f))
                lineTo(g.at(15.6f), g.at(5.6f))
                cubicTo(g.at(16.9f), g.at(5.6f), g.at(17.6f), g.at(6.3f), g.at(17.6f), g.at(7.6f))
                lineTo(g.at(17.6f), g.at(10.2f))
            }
            drawPath(outline, color, style = stroke)
            drawLine(color, Offset(g.at(14.5f), g.at(11.6f)), Offset(g.at(14.5f), g.at(17.0f)), strokeWidth = stroke.width, cap = StrokeCap.Round)
            drawLine(color, Offset(g.at(11.8f), g.at(14.3f)), Offset(g.at(17.2f), g.at(14.3f)), strokeWidth = stroke.width, cap = StrokeCap.Round)
        }
        HarnessIconName.Plug -> {
            // Codex's Plugins glyph is a plug body with two pins inside a cable loop.
            val g = CodexGrid(min)
            drawPath(plugCablePath(g), color, style = stroke)
            drawPath(plugBodyPath(g), color, style = stroke)
            drawPath(plugPinPath(g), color, style = stroke)
        }
        HarnessIconName.PlugFilled -> {
            val g = CodexGrid(min)
            drawPath(plugCablePath(g), color, style = stroke)
            drawPath(plugBodyPath(g), color, style = Fill)
            drawPath(plugPinPath(g), color, style = stroke)
        }
        HarnessIconName.Library -> {
            // Codex sidebar-library-icon: three vertical bars. The first two share the x=6.8 edge,
            // so their inner corners meet at a pinched waist; the third is the same bar rotated -10
            // degrees about its centre (14.93, 10) on the 20-unit grid.
            val g = CodexGrid(min)
            drawCodexBar(g, stroke, color, left = 2.22f, top = 3.33f, width = 4.58f, height = 13.34f)
            drawCodexBar(g, stroke, color, left = 6.8f, top = 3.33f, width = 4.59f, height = 13.34f)
            rotate(degrees = -10f, pivot = Offset(g.at(14.93f), g.at(10f))) {
                drawCodexBar(g, stroke, color, left = 12.64f, top = 3.33f, width = 4.58f, height = 13.34f)
            }
        }
        HarnessIconName.LibraryFilled -> {
            // Selected state keeps the same three-bar silhouette and fills the bars.
            val g = CodexGrid(min)
            drawCodexBar(g, stroke, color, left = 2.22f, top = 3.33f, width = 4.58f, height = 13.34f, style = Fill)
            drawCodexBar(g, stroke, color, left = 6.8f, top = 3.33f, width = 4.59f, height = 13.34f, style = Fill)
            rotate(degrees = -10f, pivot = Offset(g.at(14.93f), g.at(10f))) {
                drawCodexBar(g, stroke, color, left = 12.64f, top = 3.33f, width = 4.58f, height = 13.34f, style = Fill)
            }
        }
        HarnessIconName.Images -> {
            // Codex sidebar-images-icon: a back frame, a front frame tilted -8 degrees about its
            // centre (7.368, 12.159), and the mountain line inside the front frame.
            val g = CodexGrid(min)
            drawCodexBar(g, stroke, color, left = 7.14f, top = 2.37f, width = 10.83f, height = 10.84f, radius = 2.36f)
            rotate(degrees = -8f, pivot = Offset(g.at(7.368f), g.at(12.159f))) {
                drawCodexBar(g, stroke, color, left = 1.988f, top = 6.779f, width = 10.76f, height = 10.76f, radius = 2.3f)
            }
            drawPath(mountainPath(g), color, style = stroke)
        }
        HarnessIconName.Pin -> {
            drawCircle(color, radius = min * 0.15f, center = Offset(min * 0.36f, min * 0.34f), style = stroke)
            drawLine(color, Offset(min * 0.46f, min * 0.44f), Offset(min * 0.78f, min * 0.76f), stroke.width, StrokeCap.Round)
        }
        HarnessIconName.Explore ->
            // Three flat dots, the measured 探索 glyph: radius ~1.5 of the 20-unit grid, on the
            // horizontal centre line, at x = 4.17 / 10 / 15.83.
            listOf(0.2085f, 0.5f, 0.7915f).forEach { x ->
                drawCircle(color, radius = min * 0.075f, center = Offset(min * x, center))
            }
        HarnessIconName.Projects ->
            drawPath(
                projectsBoxPath(min).apply { fillType = PathFillType.EvenOdd },
                color,
            )
        HarnessIconName.ProjectsFilled ->
            drawPath(projectsBoxPath(min), color)

        HarnessIconName.Download -> {
            val s = Stroke(width = min * 0.088f, cap = StrokeCap.Round, join = StrokeJoin.Round)
            drawLine(color, Offset(min * 0.50f, min * 0.18f), Offset(min * 0.50f, min * 0.64f), strokeWidth = s.width, cap = StrokeCap.Round)
            drawPath(
                Path().apply {
                    moveTo(min * 0.32f, min * 0.48f)
                    lineTo(min * 0.50f, min * 0.66f)
                    lineTo(min * 0.68f, min * 0.48f)
                },
                color,
                style = s,
            )
            drawPath(
                Path().apply {
                    moveTo(min * 0.22f, min * 0.68f)
                    lineTo(min * 0.22f, min * 0.78f)
                    cubicTo(min * 0.22f, min * 0.82f, min * 0.25f, min * 0.84f, min * 0.29f, min * 0.84f)
                    lineTo(min * 0.71f, min * 0.84f)
                    cubicTo(min * 0.75f, min * 0.84f, min * 0.78f, min * 0.82f, min * 0.78f, min * 0.78f)
                    lineTo(min * 0.78f, min * 0.68f)
                },
                color,
                style = s,
            )
        }
        HarnessIconName.Pushpin ->
            drawPath(pushpinPath(min), color, style = stroke)
        HarnessIconName.PushpinFilled ->
            drawPath(pushpinPath(min), color)
        HarnessIconName.Skill -> {
            // Exact Codex 16-unit Skills cube (`技能` sidebar & Settings → Plugins → 技能 rows).
            drawPath(
                artwork16(min).apply {
                    evenOdd()
                    moveTo(7.6375f, 1.5f)
                    cubicTo(8.475f, 1.0f, 9.525f, 1.0375f, 10.3375f, 1.575f)
                    lineTo(12.075f, 2.7625f)
                    cubicTo(12.775f, 3.225f, 13.1875f, 4.0125f, 13.1875f, 4.85f)
                    lineTo(13.1875f, 10.1625f)
                    cubicTo(13.1875f, 11.0625f, 12.7125f, 11.8875f, 11.95f, 12.35f)
                    lineTo(8.2625f, 14.5f)
                    cubicTo(7.425f, 15.0f, 6.3875f, 14.9625f, 5.575f, 14.425f)
                    lineTo(3.925f, 13.3f)
                    cubicTo(3.225f, 12.8375f, 2.8125f, 12.05f, 2.8125f, 11.2125f)
                    lineTo(2.8125f, 5.7875f)
                    cubicTo(2.8125f, 4.8875f, 3.2875f, 4.0625f, 4.05f, 3.6f)
                    lineTo(7.6375f, 1.5f)
                    close()

                    moveTo(7.5375f, 11.1875f)
                    cubicTo(7.5f, 11.2125f, 7.4625f, 11.225f, 7.425f, 11.2375f)
                    lineTo(7.425f, 13.7375f)
                    cubicTo(7.5375f, 13.7f, 7.6375f, 13.6625f, 7.7375f, 13.6f)
                    lineTo(11.4125f, 11.4375f)
                    cubicTo(11.8625f, 11.175f, 12.1375f, 10.6875f, 12.1375f, 10.1625f)
                    lineTo(12.1375f, 8.475f)
                    lineTo(7.5375f, 11.1875f)
                    close()

                    moveTo(3.8625f, 11.2125f)
                    cubicTo(3.8625f, 11.7f, 4.1f, 12.1625f, 4.5125f, 12.4375f)
                    lineTo(6.1625f, 13.55f)
                    cubicTo(6.225f, 13.6f, 6.3f, 13.6375f, 6.375f, 13.6625f)
                    lineTo(6.375f, 11.2f)
                    cubicTo(6.3375f, 11.1875f, 6.3f, 11.1625f, 6.275f, 11.15f)
                    lineTo(3.8625f, 9.5125f)
                    lineTo(3.8625f, 11.2125f)
                    close()

                    moveTo(7.5375f, 7.4f)
                    cubicTo(7.5f, 7.425f, 7.4625f, 7.4375f, 7.425f, 7.4625f)
                    lineTo(7.425f, 10.0375f)
                    lineTo(12.0f, 7.35f)
                    cubicTo(12.05f, 7.3125f, 12.1f, 7.3f, 12.1375f, 7.2875f)
                    lineTo(12.1375f, 4.85f)
                    cubicTo(12.1375f, 4.8f, 12.1375f, 4.75f, 12.1375f, 4.7f)
                    lineTo(7.5375f, 7.4f)
                    close()

                    moveTo(3.8625f, 5.7875f)
                    lineTo(3.8625f, 8.25f)
                    lineTo(6.375f, 9.95f)
                    lineTo(6.375f, 7.425f)
                    cubicTo(6.3375f, 7.4f, 6.3f, 7.3875f, 6.275f, 7.3625f)
                    lineTo(3.8625f, 5.7375f)
                    cubicTo(3.8625f, 5.75f, 3.8625f, 5.7625f, 3.8625f, 5.7875f)
                    close()

                    moveTo(9.75f, 2.45f)
                    cubicTo(9.275f, 2.1375f, 8.6625f, 2.1125f, 8.175f, 2.4f)
                    lineTo(4.5875f, 4.5125f)
                    cubicTo(4.475f, 4.575f, 4.375f, 4.6625f, 4.275f, 4.75f)
                    lineTo(6.8625f, 6.4875f)
                    cubicTo(6.9f, 6.525f, 6.9625f, 6.525f, 7.0125f, 6.5f)
                    lineTo(11.6625f, 3.7625f)
                    cubicTo(11.6125f, 3.7125f, 11.55f, 3.6625f, 11.4875f, 3.625f)
                    lineTo(9.75f, 2.45f)
                    close()
                }.path,
                color,
            )
        }
        HarnessIconName.Mcp -> {
            // Exact Codex MCP logo (24-unit SVG scaled to 16-unit grid, from `添加 MCP 服务器`).
            drawPath(
                artwork16(min).apply {
                    moveTo(7.3676f, 1.8623f)
                    cubicTo(8.2954f, 0.9345f, 9.7999f, 0.9346f, 10.7277f, 1.8623f)
                    lineTo(10.8117f, 1.9509f)
                    cubicTo(11.3001f, 2.4913f, 11.4953f, 3.2021f, 11.3989f, 3.8792f)
                    cubicTo(12.0769f, 3.7818f, 12.7887f, 3.9773f, 13.3299f, 4.4665f)
                    lineTo(13.4184f, 4.5505f)
                    lineTo(13.4464f, 4.5785f)
                    lineTo(13.5304f, 4.667f)
                    cubicTo(14.3731f, 5.5996f, 14.3452f, 7.0397f, 13.4464f, 7.9385f)
                    lineTo(8.5844f, 12.8005f)
                    cubicTo(8.5228f, 12.8623f, 8.5227f, 12.9627f, 8.5844f, 13.0244f)
                    lineTo(9.5825f, 14.0225f)
                    cubicTo(9.768f, 14.208f, 9.7679f, 14.5088f, 9.5825f, 14.6943f)
                    cubicTo(9.3969f, 14.8797f, 9.0961f, 14.8799f, 8.9106f, 14.6943f)
                    lineTo(7.9125f, 13.6963f)
                    cubicTo(7.4796f, 13.2634f, 7.4797f, 12.5615f, 7.9125f, 12.1286f)
                    lineTo(12.7739f, 7.2666f)
                    cubicTo(13.2958f, 6.7447f, 13.3289f, 5.9183f, 12.8722f, 5.3584f)
                    lineTo(12.7739f, 5.2503f)
                    lineTo(12.7459f, 5.2223f)
                    cubicTo(12.1891f, 4.6662f, 11.2868f, 4.6659f, 10.7303f, 5.2223f)
                    lineTo(6.7263f, 9.2263f)
                    cubicTo(6.7221f, 9.2305f, 6.7164f, 9.2333f, 6.712f, 9.2373f)
                    lineTo(6.6677f, 9.2823f)
                    cubicTo(6.4822f, 9.4676f, 6.1814f, 9.4676f, 5.9959f, 9.2823f)
                    cubicTo(5.8105f, 9.0967f, 5.8105f, 8.7959f, 5.9959f, 8.6103f)
                    lineTo(10.0558f, 4.5505f)
                    cubicTo(10.6125f, 3.9938f, 10.6125f, 3.0909f, 10.0558f, 2.5342f)
                    cubicTo(9.4991f, 1.9776f, 8.5962f, 1.9775f, 8.0395f, 2.5342f)
                    lineTo(2.6639f, 7.9099f)
                    cubicTo(2.4783f, 8.0953f, 2.1775f, 8.0954f, 1.992f, 7.9099f)
                    cubicTo(1.8066f, 7.7243f, 1.8066f, 7.4235f, 1.992f, 7.2379f)
                    lineTo(7.3676f, 1.8623f)
                    close()

                    moveTo(8.7173f, 3.2061f)
                    cubicTo(8.9027f, 3.0206f, 9.2035f, 3.0207f, 9.3891f, 3.2061f)
                    cubicTo(9.5747f, 3.3916f, 9.5746f, 3.6924f, 9.3891f, 3.8779f)
                    lineTo(5.4132f, 7.8539f)
                    cubicTo(4.8567f, 8.4104f, 4.8569f, 9.3127f, 5.4132f, 9.8695f)
                    cubicTo(5.9699f, 10.4261f, 6.8728f, 10.4261f, 7.4295f, 9.8695f)
                    lineTo(11.4054f, 5.8942f)
                    cubicTo(11.5909f, 5.7088f, 11.8917f, 5.7088f, 12.0773f, 5.8942f)
                    cubicTo(12.2625f, 6.0798f, 12.2627f, 6.3806f, 12.0773f, 6.5661f)
                    lineTo(8.1013f, 10.542f)
                    cubicTo(7.1736f, 11.4697f, 5.6691f, 11.4696f, 4.7413f, 10.542f)
                    cubicTo(3.8137f, 9.6142f, 3.8136f, 8.1097f, 4.7413f, 7.182f)
                    lineTo(8.7173f, 3.2061f)
                    close()
                }.path,
                color,
            )
        }
        HarnessIconName.CalendarCheck -> {
            // Exact Codex 48-unit scheduled-landing calendar outline + binding posts + centered checkmark.
            val u = min / 48f
            val calStroke = Stroke(width = 3.15f * u, cap = StrokeCap.Round, join = StrokeJoin.Round)
            drawRoundRect(
                color = color,
                topLeft = Offset(7.02f * u, 9.0f * u),
                size = Size(33.96f * u, 32.0f * u),
                cornerRadius = CornerRadius(6.0f * u),
                style = calStroke,
            )
            // Two top binding posts (y=6..13)
            drawLine(color, Offset(16.0f * u, 6.0f * u), Offset(16.0f * u, 13.0f * u), calStroke.width, StrokeCap.Round)
            drawLine(color, Offset(32.0f * u, 6.0f * u), Offset(32.0f * u, 13.0f * u), calStroke.width, StrokeCap.Round)
            // Centered checkmark inside calendar body
            val check = Path().apply {
                moveTo(18.12f * u, 27.0f * u)
                lineTo(22.1f * u, 31.35f * u)
                lineTo(29.88f * u, 20.32f * u)
            }
            drawPath(check, color, style = calStroke)
        }
        HarnessIconName.PauseCircle -> {
            // Exact Codex 16-unit pause-in-circle from scheduled task overflow menu `暂停`.
            val u = min / 16f
            val ringStroke = Stroke(width = 1.05f * u, cap = StrokeCap.Round, join = StrokeJoin.Round)
            drawCircle(color, radius = 6.0f * u, center = Offset(8f * u, 8f * u), style = ringStroke)
            drawRoundRect(
                color = color,
                topLeft = Offset(5.8f * u, 5.84f * u),
                size = Size(1.48f * u, 4.32f * u),
                cornerRadius = CornerRadius(0.4f * u),
            )
            drawRoundRect(
                color = color,
                topLeft = Offset(8.72f * u, 5.84f * u),
                size = Size(1.48f * u, 4.32f * u),
                cornerRadius = CornerRadius(0.4f * u),
            )
        }
        HarnessIconName.PlayCircle -> {
            // Exact Codex 16-unit play-in-circle from scheduled task overflow menu `继续`.
            val u = min / 16f
            val ringStroke = Stroke(width = 1.05f * u, cap = StrokeCap.Round, join = StrokeJoin.Round)
            drawCircle(color, radius = 6.0f * u, center = Offset(8f * u, 8f * u), style = ringStroke)
            drawPath(
                artwork16(min).apply {
                    moveTo(6.2125f, 5.975f)
                    cubicTo(6.2125f, 5.5125f, 6.7f, 5.2125f, 7.1125f, 5.3875f)
                    lineTo(7.2f, 5.4375f)
                    lineTo(10.4875f, 7.5f)
                    cubicTo(10.8875f, 7.75f, 10.8875f, 8.3375f, 10.4875f, 8.5875f)
                    lineTo(7.2f, 10.6375f)
                    cubicTo(6.775f, 10.9125f, 6.2125f, 10.6f, 6.2125f, 10.1f)
                    close()
                }.path,
                color,
            )
        }
        HarnessIconName.Link -> {
            // Exact Codex chain-link icon (20-unit SVG scaled to 16-unit grid).
            val u = min / 20f
            val linkStroke = Stroke(width = 1.35f * u, cap = StrokeCap.Round, join = StrokeJoin.Round)
            drawLine(color, Offset(7.5f * u, 12.5f * u), Offset(12.5f * u, 7.5f * u), linkStroke.width, StrokeCap.Round)
            val leftLoop = Path().apply {
                moveTo(5.15f * u, 8.23f * u)
                lineTo(4.05f * u, 9.33f * u)
                cubicTo(2.3f * u, 11.08f * u, 2.3f * u, 13.92f * u, 4.05f * u, 15.67f * u)
                cubicTo(5.8f * u, 17.42f * u, 8.64f * u, 17.42f * u, 10.39f * u, 15.67f * u)
                lineTo(11.49f * u, 14.57f * u)
            }
            val rightLoop = Path().apply {
                moveTo(8.51f * u, 5.43f * u)
                lineTo(9.61f * u, 4.33f * u)
                cubicTo(11.36f * u, 2.58f * u, 14.2f * u, 2.58f * u, 15.95f * u, 4.33f * u)
                cubicTo(17.7f * u, 6.08f * u, 17.7f * u, 8.92f * u, 15.95f * u, 10.67f * u)
                lineTo(14.85f * u, 11.77f * u)
            }
            drawPath(leftLoop, color, style = linkStroke)
            drawPath(rightLoop, color, style = linkStroke)
        }

        HarnessIconName.Archive -> {
            drawRoundRect(
                color,
                Offset(min * 0.16f, min * 0.24f),
                Size(min * 0.68f, min * 0.14f),
                cornerRadius = CornerRadius(min * 0.03f),
                style = stroke,
            )
            drawPath(pathOf(min, 0.22f, 0.42f, 0.22f, 0.80f, 0.78f, 0.80f, 0.78f, 0.42f), color, style = stroke)
            drawLine(color, Offset(min * 0.42f, min * 0.56f), Offset(min * 0.58f, min * 0.56f), stroke.width, StrokeCap.Round)
        }
        HarnessIconName.Bell -> {
            // Notification bell transcribed from the live header's 16-unit filled path. Codex draws the
            // outline as one even-odd fill (outer silhouette + inner cutout) plus a clapper, so a stroked
            // narrow bell reads too small and sits visually off-centre beside the search glyph.
            drawPath(
                artwork16(min).apply {
                    moveTo(7.99947f, 1.30786f)
                    cubicTo(9.44698f, 1.30787f, 10.6392f, 1.80576f, 11.4848f, 2.65259f)
                    cubicTo(12.3263f, 3.49545f, 12.7915f, 4.65072f, 12.8549f, 5.91235f)
                    lineTo(12.978f, 8.35278f)
                    cubicTo(12.9838f, 8.46755f, 13.0142f, 8.5798f, 13.0668f, 8.68188f)
                    lineTo(13.892f, 10.2815f)
                    cubicTo(14.0622f, 10.6116f, 14.1127f, 11.0345f, 13.9292f, 11.4055f)
                    cubicTo(13.7294f, 11.8089f, 13.3178f, 12.0245f, 12.8295f, 12.0247f)
                    lineTo(11.1479f, 12.0247f)
                    cubicTo(10.8976f, 13.5375f, 9.58325f, 14.6915f, 7.99947f, 14.6917f)
                    cubicTo(6.41567f, 14.6915f, 5.10145f, 13.5375f, 4.85103f, 12.0247f)
                    lineTo(3.17037f, 12.0247f)
                    cubicTo(2.68191f, 12.0246f, 2.27056f, 11.809f, 2.07076f, 11.4055f)
                    cubicTo(1.88713f, 11.0344f, 1.93759f, 10.6117f, 2.10787f, 10.2815f)
                    lineTo(2.93208f, 8.68188f)
                    cubicTo(2.98475f, 8.57975f, 3.0151f, 8.46763f, 3.02095f, 8.35278f)
                    lineTo(3.14497f, 5.91333f)
                    cubicTo(3.20828f, 4.65152f, 3.67254f, 3.49557f, 4.51412f, 2.65259f)
                    cubicTo(5.35966f, 1.8057f, 6.55196f, 1.30793f, 7.99947f, 1.30786f)
                    close()

                    moveTo(5.92525f, 12.0247f)
                    cubicTo(6.15942f, 12.9534f, 6.99805f, 13.6417f, 7.99947f, 13.6418f)
                    cubicTo(9.0009f, 13.6417f, 9.84044f, 12.9534f, 10.0747f, 12.0247f)
                    lineTo(5.92525f, 12.0247f)
                    close()

                    moveTo(7.99947f, 2.35864f)
                    cubicTo(6.80319f, 2.35871f, 5.88722f, 2.76384f, 5.25728f, 3.39478f)
                    cubicTo(4.62353f, 4.02965f, 4.24499f, 4.92715f, 4.19283f, 5.96509f)
                    lineTo(4.06978f, 8.40552f)
                    cubicTo(4.05641f, 8.66978f, 3.98693f, 8.92819f, 3.86568f, 9.16333f)
                    lineTo(3.04146f, 10.7629f)
                    cubicTo(2.98937f, 10.8642f, 3.00732f, 10.9299f, 3.01216f, 10.9397f)
                    cubicTo(3.01267f, 10.9408f, 3.01289f, 10.9439f, 3.0229f, 10.9495f)
                    cubicTo(3.03597f, 10.9566f, 3.07868f, 10.9748f, 3.17037f, 10.9749f)
                    lineTo(12.8295f, 10.9749f)
                    cubicTo(12.9216f, 10.9748f, 12.9643f, 10.9565f, 12.977f, 10.9495f)
                    cubicTo(12.987f, 10.9439f, 12.9872f, 10.9407f, 12.9877f, 10.9397f)
                    cubicTo(12.9927f, 10.9294f, 13.0104f, 10.8638f, 12.9585f, 10.7629f)
                    lineTo(12.1342f, 9.16333f)
                    cubicTo(12.013f, 8.9282f, 11.9435f, 8.66978f, 11.9301f, 8.40552f)
                    lineTo(11.8061f, 5.96606f)
                    cubicTo(11.7539f, 4.92804f, 11.3755f, 4.02965f, 10.7417f, 3.39478f)
                    cubicTo(10.1117f, 2.76384f, 9.19582f, 2.35865f, 7.99947f, 2.35864f)
                    close()
                }.evenOdd().path,
                color,
            )
        }
        HarnessIconName.NewChat -> {
            // CGPT_Icon_NewChatPencil, transcribed from the 16-unit `<svg>` the live sidebar rows and
            // the navigator header ship. Two filled paths, not strokes: the square is a ring whose
            // top-right corner is cut away *parallel to the pencil*, so the pencil's shaft leaves
            // through the gap, and the pencil itself is an outline with its own inner contour.
            drawPath(
                artwork16(min).apply {
                    moveTo(6.33325f, 1.80763f)
                    cubicTo(6.62314f, 1.80763f, 6.85855f, 2.04315f, 6.85864f, 2.33302f)
                    cubicTo(6.85864f, 2.62297f, 6.6232f, 2.85841f, 6.33325f, 2.85841f)
                    lineTo(4.66626f, 2.85841f)
                    cubicTo(3.66786f, 2.85859f, 2.85891f, 3.66765f, 2.85864f, 4.66603f)
                    lineTo(2.85864f, 11.333f)
                    cubicTo(2.85864f, 12.3316f, 3.66769f, 13.1414f, 4.66626f, 13.1416f)
                    lineTo(11.3333f, 13.1416f)
                    cubicTo(12.332f, 13.1416f, 13.1418f, 12.3317f, 13.1418f, 11.333f)
                    lineTo(13.1418f, 9.66603f)
                    cubicTo(13.1421f, 9.37642f, 13.3766f, 9.14179f, 13.6663f, 9.14161f)
                    cubicTo(13.956f, 9.14161f, 14.1914f, 9.37631f, 14.1917f, 9.66603f)
                    lineTo(14.1917f, 11.333f)
                    cubicTo(14.1917f, 12.9116f, 12.9119f, 14.1914f, 11.3333f, 14.1914f)
                    lineTo(4.66626f, 14.1914f)
                    cubicTo(3.0878f, 14.1912f, 1.80786f, 12.9115f, 1.80786f, 11.333f)
                    lineTo(1.80786f, 4.66603f)
                    cubicTo(1.80813f, 3.08775f, 3.08796f, 1.80781f, 4.66626f, 1.80763f)
                    lineTo(6.33325f, 1.80763f)
                    close()
                }.path,
                color,
            )
            drawPath(
                artwork16(min).apply {
                    evenOdd()
                    moveTo(10.842f, 2.32228f)
                    cubicTo(11.6259f, 1.55049f, 12.8863f, 1.55435f, 13.6643f, 2.33204f)
                    cubicTo(14.4442f, 3.11205f, 14.4469f, 4.37706f, 13.6702f, 5.16017f)
                    lineTo(9.41626f, 9.4463f)
                    cubicTo(9.05652f, 9.80879f, 8.59956f, 10.0601f, 8.10083f, 10.1699f)
                    lineTo(6.19263f, 10.5899f)
                    cubicTo(5.7111f, 10.6958f, 5.28165f, 10.2666f, 5.38794f, 9.78517f)
                    lineTo(5.80884f, 7.88185f)
                    cubicTo(5.9196f, 7.38036f, 6.17342f, 6.92096f, 6.53931f, 6.56056f)
                    lineTo(10.842f, 2.32228f)
                    close()
                    moveTo(12.9221f, 3.07521f)
                    cubicTo(12.552f, 2.7051f, 11.9524f, 2.70322f, 11.5793f, 3.07033f)
                    lineTo(7.27563f, 7.30861f)
                    cubicTo(7.05429f, 7.52663f, 6.90125f, 7.80504f, 6.83423f, 8.10841f)
                    lineTo(6.54028f, 9.43849f)
                    lineTo(7.87524f, 9.14454f)
                    cubicTo(8.17687f, 9.07807f, 8.45355f, 8.92625f, 8.67114f, 8.70704f)
                    lineTo(12.9241f, 4.41993f)
                    cubicTo(13.2934f, 4.04741f, 13.2928f, 3.44631f, 12.9221f, 3.07521f)
                    close()
                }.path,
                color,
            )
        }
        HarnessIconName.ArrowLeft -> drawPath(returnArrow(min), color)
        HarnessIconName.ArrowRight ->
            // Codex ships one return-arrow path and mirrors the transform for 前进.
            scale(scaleX = -1f, scaleY = 1f, pivot = Offset(center, center)) { drawPath(returnArrow(min), color) }
        // Codex `arrow-up-md-light-16` (16-unit grid) used for Projects table column sort direction.
        HarnessIconName.ArrowUp -> drawPath(
            artwork16(min).apply {
                moveTo(7.3875f, 3.8625f)
                cubicTo(7.7250f, 3.5250f, 8.2750f, 3.5250f, 8.6125f, 3.8625f)
                lineTo(11.7000f, 6.9625f)
                cubicTo(11.9125f, 7.1625f, 11.9125f, 7.5000f, 11.7000f, 7.7000f)
                cubicTo(11.5000f, 7.9125f, 11.1625f, 7.9125f, 10.9625f, 7.7000f)
                lineTo(8.5250f, 5.2625f)
                lineTo(8.5250f, 12.0000f)
                cubicTo(8.5250f, 12.2875f, 8.2875f, 12.5250f, 8.0000f, 12.5250f)
                cubicTo(7.7125f, 12.5250f, 7.4750f, 12.2875f, 7.4750f, 12.0000f)
                lineTo(7.4750f, 5.2625f)
                lineTo(5.0375f, 7.7000f)
                cubicTo(4.8375f, 7.9125f, 4.5000f, 7.9125f, 4.3000f, 7.7000f)
                cubicTo(4.0875f, 7.5000f, 4.0875f, 7.1625f, 4.3000f, 6.9625f)
                lineTo(7.3875f, 3.8625f)
                close()
            }.path,
            color,
        )
        // Codex `xmark-circle-fill-regular-16` (16-unit grid, evenodd) used for search input clear button.
        HarnessIconName.CloseCircleFilled -> drawPath(
            artwork16(min).evenOdd().apply {
                moveTo(8.0f, 1.25f)
                cubicTo(11.7250f, 1.2500f, 14.7500f, 4.2750f, 14.7500f, 8.0000f)
                cubicTo(14.7500f, 11.7250f, 11.7250f, 14.7500f, 8.0000f, 14.7500f)
                cubicTo(4.2750f, 14.7500f, 1.2500f, 11.7250f, 1.2500f, 8.0000f)
                cubicTo(1.2500f, 4.2750f, 4.2750f, 1.2500f, 8.0000f, 1.2500f)
                close()
                moveTo(10.5375f, 5.4625f)
                cubicTo(10.2375f, 5.1750f, 9.7625f, 5.1750f, 9.4750f, 5.4625f)
                lineTo(8.0000f, 6.9375f)
                lineTo(6.5250f, 5.4625f)
                cubicTo(6.2375f, 5.1750f, 5.7625f, 5.1750f, 5.4625f, 5.4625f)
                cubicTo(5.1750f, 5.7625f, 5.1750f, 6.2375f, 5.4625f, 6.5250f)
                lineTo(6.9375f, 8.0000f)
                lineTo(5.4625f, 9.4750f)
                cubicTo(5.1750f, 9.7625f, 5.1750f, 10.2375f, 5.4625f, 10.5375f)
                cubicTo(5.7625f, 10.8250f, 6.2375f, 10.8250f, 6.5250f, 10.5375f)
                lineTo(8.0000f, 9.0625f)
                lineTo(9.4750f, 10.5375f)
                cubicTo(9.7625f, 10.8250f, 10.2375f, 10.8250f, 10.5375f, 10.5375f)
                cubicTo(10.8250f, 10.2375f, 10.8250f, 9.7625f, 10.5375f, 9.4750f)
                lineTo(9.0625f, 8.0000f)
                lineTo(10.5375f, 6.5250f)
                cubicTo(10.8250f, 6.2375f, 10.8250f, 5.7625f, 10.5375f, 5.4625f)
                close()
            }.path,
            color,
        )
        // The 聊天 tab's speech bubble. One filled path on the 16-unit grid holding two contours —
        // the bubble with its tail, then the ring that outlines it — and the live `<svg>` sets no
        // `fill-rule`, so the pair is left on the default non-zero rule the SVG uses.
        HarnessIconName.ChatBubble -> drawPath(
            artwork16(min).apply {
                moveTo(13.4746f, 8.00037f)
                cubicTo(13.4746f, 5.18857f, 11.0524f, 2.85876f, 8f, 2.85876f)
                cubicTo(4.94756f, 2.85876f, 2.52539f, 5.18857f, 2.52539f, 8.00037f)
                cubicTo(2.52548f, 9.13377f, 2.98018f, 9.8833f, 3.55176f, 11.015f)
                cubicTo(3.62017f, 11.1505f, 3.63938f, 11.306f, 3.60645f, 11.4545f)
                lineTo(3.34277f, 12.641f)
                lineTo(4.62598f, 12.309f)
                lineTo(4.74023f, 12.2894f)
                cubicTo(4.81669f, 12.2835f, 4.89333f, 12.2915f, 4.9668f, 12.3119f)
                lineTo(5.0752f, 12.3519f)
                lineTo(5.44238f, 12.5219f)
                cubicTo(6.29248f, 12.8996f, 7.09158f, 13.142f, 8f, 13.142f)
                cubicTo(11.0523f, 13.142f, 13.4744f, 10.812f, 13.4746f, 8.00037f)
                close()
                moveTo(14.5254f, 8.00037f)
                cubicTo(14.5252f, 11.4476f, 11.5749f, 14.1918f, 8f, 14.1918f)
                cubicTo(6.78477f, 14.1918f, 5.75932f, 13.8293f, 4.75488f, 13.3597f)
                lineTo(2.9873f, 13.8187f)
                cubicTo(2.5113f, 13.942f, 2.07317f, 13.5185f, 2.17969f, 13.0385f)
                lineTo(2.5498f, 11.3636f)
                cubicTo(2.03641f, 10.3601f, 1.4747f, 9.38207f, 1.47461f, 8.00037f)
                cubicTo(1.47461f, 4.55293f, 4.42502f, 1.80798f, 8f, 1.80798f)
                cubicTo(11.575f, 1.80798f, 14.5254f, 4.55293f, 14.5254f, 8.00037f)
                close()
            }.path,
            color,
        )
        HarnessIconName.SidebarToggle -> drawPath(
            artwork16(min).apply {
                evenOdd()
                moveTo(11.5f, 2.30762f)
                cubicTo(13.1707f, 2.30762f, 14.5254f, 3.66235f, 14.5254f, 5.33301f)
                lineTo(14.5254f, 10.666f)
                cubicTo(14.5254f, 12.3367f, 13.1707f, 13.6914f, 11.5f, 13.6914f)
                lineTo(4.5f, 13.6914f)
                cubicTo(2.82934f, 13.6914f, 1.47461f, 12.3367f, 1.47461f, 10.666f)
                lineTo(1.47461f, 5.33301f)
                cubicTo(1.47461f, 3.66235f, 2.82934f, 2.30762f, 4.5f, 2.30762f)
                close()
                moveTo(6.52539f, 12.6416f)
                lineTo(11.5f, 12.6416f)
                cubicTo(12.5908f, 12.6416f, 13.4746f, 11.7568f, 13.4746f, 10.666f)
                lineTo(13.4746f, 5.33301f)
                cubicTo(13.4746f, 4.24225f, 12.5908f, 3.3584f, 11.5f, 3.3584f)
                lineTo(6.52539f, 3.3584f)
                close()
                moveTo(4.5f, 3.3584f)
                cubicTo(3.40924f, 3.3584f, 2.52539f, 4.24225f, 2.52539f, 5.33301f)
                lineTo(2.52539f, 10.666f)
                cubicTo(2.52539f, 11.7568f, 3.40924f, 12.6416f, 4.5f, 12.6416f)
                lineTo(5.47461f, 12.6416f)
                lineTo(5.47461f, 3.3584f)
                close()
            }.path,
            color,
        )
        HarnessIconName.SplitView -> drawPath(
            artwork16(min).apply {
                evenOdd()
                moveTo(12.1338f, 2.14111f)
                cubicTo(13.4543f, 2.14136f, 14.5251f, 3.21219f, 14.5254f, 4.53271f)
                lineTo(14.5254f, 10.8003f)
                cubicTo(14.5251f, 12.1208f, 13.4543f, 13.1916f, 12.1338f, 13.1919f)
                lineTo(3.86621f, 13.1919f)
                cubicTo(2.54569f, 13.1916f, 1.47486f, 12.1208f, 1.47461f, 10.8003f)
                lineTo(1.47461f, 4.53271f)
                cubicTo(1.47486f, 3.2122f, 2.54569f, 2.14136f, 3.86621f, 2.14111f)
                close()
                moveTo(8.52539f, 12.1411f)
                lineTo(12.1338f, 12.1411f)
                cubicTo(12.8744f, 12.1409f, 13.4744f, 11.5409f, 13.4746f, 10.8003f)
                lineTo(13.4746f, 4.53271f)
                cubicTo(13.4744f, 3.79209f, 12.8744f, 3.19214f, 12.1338f, 3.19189f)
                lineTo(8.52539f, 3.19189f)
                close()
                moveTo(3.86621f, 3.19189f)
                cubicTo(3.12559f, 3.19214f, 2.52564f, 3.79209f, 2.52539f, 4.53271f)
                lineTo(2.52539f, 10.8003f)
                cubicTo(2.52564f, 11.5409f, 3.12559f, 12.1409f, 3.86621f, 12.1411f)
                lineTo(7.47461f, 12.1411f)
                lineTo(7.47461f, 3.19189f)
                close()
            }.path,
            color,
        )
        HarnessIconName.FullView -> drawPath(
            artwork16(min).apply {
                moveTo(4.6582f, 7.83984f)
                cubicTo(4.94815f, 7.83984f, 5.18359f, 8.07528f, 5.18359f, 8.36523f)
                lineTo(5.18359f, 10.7998f)
                lineTo(7.67676f, 10.7998f)
                cubicTo(7.96671f, 10.7998f, 8.20215f, 11.0352f, 8.20215f, 11.3252f)
                cubicTo(8.20215f, 11.6151f, 7.96671f, 11.8506f, 7.67676f, 11.8506f)
                lineTo(4.9082f, 11.8506f)
                cubicTo(4.48018f, 11.8506f, 4.13281f, 11.5032f, 4.13281f, 11.0752f)
                lineTo(4.13281f, 8.36523f)
                cubicTo(4.13281f, 8.07528f, 4.36825f, 7.83984f, 4.6582f, 7.83984f)
                close()
                moveTo(11.0918f, 4.14941f)
                cubicTo(11.5197f, 4.14955f, 11.8672f, 4.49687f, 11.8672f, 4.9248f)
                lineTo(11.8672f, 7.63477f)
                cubicTo(11.8672f, 7.92463f, 11.6316f, 8.16002f, 11.3418f, 8.16016f)
                cubicTo(11.0518f, 8.16016f, 10.8164f, 7.92472f, 10.8164f, 7.63477f)
                lineTo(10.8164f, 5.2002f)
                lineTo(8.32324f, 5.2002f)
                cubicTo(8.03329f, 5.2002f, 7.79785f, 4.96475f, 7.79785f, 4.6748f)
                cubicTo(7.79785f, 4.38486f, 8.03329f, 4.14941f, 8.32324f, 4.14941f)
                close()
            }.path,
            color,
        )
        HarnessIconName.PanelAdd -> drawPath(
            artwork16(min).apply {
                evenOdd()
                // The plus, spanning 4.64..11.36 of the 16-unit grid — a 6.72-unit cross, so it sits
                // well inside the panel outline rather than touching it.
                moveTo(8.00037f, 4.64087f)
                cubicTo(8.29007f, 4.64107f, 8.52562f, 4.87654f, 8.52576f, 5.16626f)
                lineTo(8.52576f, 7.47485f)
                lineTo(10.8334f, 7.47485f)
                cubicTo(11.1232f, 7.47503f, 11.3578f, 7.7104f, 11.3578f, 8.00024f)
                cubicTo(11.3577f, 8.28997f, 11.1231f, 8.52546f, 10.8334f, 8.52563f)
                lineTo(8.52576f, 8.52563f)
                lineTo(8.52576f, 10.8333f)
                cubicTo(8.52558f, 11.1229f, 8.29004f, 11.3575f, 8.00037f, 11.3577f)
                cubicTo(7.71053f, 11.3577f, 7.47515f, 11.1231f, 7.47498f, 10.8333f)
                lineTo(7.47498f, 8.52563f)
                lineTo(5.16638f, 8.52563f)
                cubicTo(4.87668f, 8.52544f, 4.64112f, 8.28996f, 4.64099f, 8.00024f)
                cubicTo(4.64099f, 7.71042f, 4.8766f, 7.47505f, 5.16638f, 7.47485f)
                lineTo(7.47498f, 7.47485f)
                lineTo(7.47498f, 5.16626f)
                cubicTo(7.47511f, 4.87642f, 7.7105f, 4.64087f, 8.00037f, 4.64087f)
                close()
                // The panel outline: a 2.51-radius rounded square spanning 1.81..14.19, 1.05 units
                // thick, as a ring (outer contour then inner, which is what the odd-even rule needs).
                moveTo(11.683f, 1.80786f)
                cubicTo(13.0683f, 1.80786f, 14.1918f, 2.93134f, 14.1918f, 4.31665f)
                lineTo(14.1918f, 11.6829f)
                cubicTo(14.1918f, 13.0682f, 13.0683f, 14.1917f, 11.683f, 14.1917f)
                lineTo(4.31677f, 14.1917f)
                cubicTo(2.93146f, 14.1917f, 1.80798f, 13.0682f, 1.80798f, 11.6829f)
                lineTo(1.80798f, 4.31665f)
                cubicTo(1.80798f, 2.93134f, 2.93146f, 1.80786f, 4.31677f, 1.80786f)
                close()
                moveTo(4.31677f, 2.85864f)
                cubicTo(3.51136f, 2.85864f, 2.85876f, 3.51124f, 2.85876f, 4.31665f)
                lineTo(2.85876f, 11.6829f)
                cubicTo(2.85876f, 12.4883f, 3.51136f, 13.1418f, 4.31677f, 13.1418f)
                lineTo(11.683f, 13.1418f)
                cubicTo(12.4884f, 13.1418f, 13.142f, 12.4883f, 13.142f, 11.6829f)
                lineTo(13.142f, 4.31665f)
                cubicTo(13.142f, 3.51124f, 12.4884f, 2.85864f, 11.683f, 2.85864f)
                close()
            }.path,
            color,
        )
        HarnessIconName.PanelRight -> {
            drawRoundRect(
                color,
                Offset(min * 0.16f, min * 0.20f),
                Size(min * 0.68f, min * 0.60f),
                cornerRadius = CornerRadius(min * 0.05f),
                style = stroke,
            )
            drawLine(color, Offset(min * 0.60f, min * 0.20f), Offset(min * 0.60f, min * 0.80f), stroke.width, StrokeCap.Round)
        }
        HarnessIconName.SignOut -> {
            val g = CodexGrid(min)
            drawPath(
                Path().apply {
                    moveTo(g.at(10.6f), g.at(4.2f))
                    lineTo(g.at(6.2f), g.at(4.2f))
                    cubicTo(g.at(4.9f), g.at(4.2f), g.at(4f), g.at(5.2f), g.at(4f), g.at(6.4f))
                    lineTo(g.at(4f), g.at(13.6f))
                    cubicTo(g.at(4f), g.at(14.8f), g.at(4.9f), g.at(15.8f), g.at(6.2f), g.at(15.8f))
                    lineTo(g.at(10.6f), g.at(15.8f))
                },
                color,
                style = stroke,
            )
            drawLine(color, Offset(g.at(9.2f), g.at(10f)), Offset(g.at(16f), g.at(10f)), stroke.width, StrokeCap.Round)
            drawPath(
                Path().apply {
                    moveTo(g.at(13.4f), g.at(7.4f))
                    lineTo(g.at(16f), g.at(10f))
                    lineTo(g.at(13.4f), g.at(12.6f))
                },
                color,
                style = stroke,
            )
        }
        HarnessIconName.ExternalLink -> {
            drawLine(color, Offset(min * 0.30f, min * 0.70f), Offset(min * 0.72f, min * 0.28f), stroke.width, StrokeCap.Round)
            drawLine(color, Offset(min * 0.46f, min * 0.28f), Offset(min * 0.72f, min * 0.28f), stroke.width, StrokeCap.Round)
            drawLine(color, Offset(min * 0.72f, min * 0.28f), Offset(min * 0.72f, min * 0.54f), stroke.width, StrokeCap.Round)
        }
    }
}

private fun pathOf(size: Float, vararg points: Float): Path = Path().apply {
    if (points.size < 2) return@apply
    moveTo(size * points[0], size * points[1])
    var index = 2
    while (index + 1 < points.size) {
        lineTo(size * points[index], size * points[index + 1])
        index += 2
    }
}

/** Adds a rectangular slot between two points, so an even-odd fill can punch out a diagonal hand. */
private fun Path.slot(from: Offset, to: Offset, width: Float) {
    val dx = to.x - from.x
    val dy = to.y - from.y
    val length = kotlin.math.sqrt(dx * dx + dy * dy)
    if (length <= 0f) return
    val nx = -dy / length * width / 2f
    val ny = dx / length * width / 2f
    moveTo(from.x + nx, from.y + ny)
    lineTo(to.x + nx, to.y + ny)
    lineTo(to.x - nx, to.y - ny)
    lineTo(from.x - nx, from.y - ny)
    close()
}

// Codex ProjectsFolder (`sidebar-projects-icon`): body 2.5..17.5 x 9.2..16.7, tabbed top above it.
private fun folderBodyPath(g: CodexGrid): Path =
    Path().apply {
        moveTo(g.at(2.5f), g.at(9.2f))
        lineTo(g.at(17.5f), g.at(9.2f))
        lineTo(g.at(17.5f), g.at(14.3f))
        cubicTo(g.at(17.5f), g.at(15.7f), g.at(16.2f), g.at(16.7f), g.at(14.9f), g.at(16.7f))
        lineTo(g.at(5.1f), g.at(16.7f))
        cubicTo(g.at(3.8f), g.at(16.7f), g.at(2.5f), g.at(15.7f), g.at(2.5f), g.at(14.3f))
        close()
    }

private fun folderTopPath(g: CodexGrid): Path =
    Path().apply {
        moveTo(g.at(17.5f), g.at(9.3f))
        lineTo(g.at(17.5f), g.at(7.5f))
        cubicTo(g.at(17.5f), g.at(6.2f), g.at(16.5f), g.at(5.2f), g.at(15.2f), g.at(5.2f))
        lineTo(g.at(10.75f), g.at(5.2f))
        lineTo(g.at(9.35f), g.at(4.7f))
        lineTo(g.at(8.3f), g.at(3.9f))
        lineTo(g.at(6.9f), g.at(3.4f))
        lineTo(g.at(4.9f), g.at(3.4f))
        cubicTo(g.at(3.6f), g.at(3.4f), g.at(2.5f), g.at(4.4f), g.at(2.5f), g.at(5.7f))
        lineTo(g.at(2.5f), g.at(14.3f))
    }

// Codex Plugins (`sidebar-plugins-icon`): a cable loop around a two-pin plug body.
private fun plugCablePath(g: CodexGrid): Path =
    Path().apply {
        moveTo(g.at(14.4f), g.at(16.2f))
        cubicTo(g.at(13.2f), g.at(17.05f), g.at(11.6f), g.at(17.4f), g.at(10f), g.at(17.4f))
        cubicTo(g.at(5.35f), g.at(17.4f), g.at(2.6f), g.at(13.8f), g.at(2.6f), g.at(9.5f))
        cubicTo(g.at(2.6f), g.at(5.6f), g.at(6.3f), g.at(2.5f), g.at(10.3f), g.at(2.5f))
        cubicTo(g.at(14.9f), g.at(2.5f), g.at(17.7f), g.at(6.05f), g.at(17.4f), g.at(10.1f))
        cubicTo(g.at(17.2f), g.at(13f), g.at(14.3f), g.at(14.1f), g.at(12.5f), g.at(12.2f))
    }

private fun plugBodyPath(g: CodexGrid): Path =
    Path().apply {
        moveTo(g.at(6.9f), g.at(10.9f))
        lineTo(g.at(11.05f), g.at(6.9f))
        lineTo(g.at(12.6f), g.at(8.3f))
        lineTo(g.at(12.25f), g.at(12.3f))
        lineTo(g.at(8.2f), g.at(12.55f))
        lineTo(g.at(6.88f), g.at(11.17f))
        close()
    }

private fun plugPinPath(g: CodexGrid): Path =
    Path().apply {
        moveTo(g.at(10.2f), g.at(7.45f))
        lineTo(g.at(9.1f), g.at(6.3f))
        moveTo(g.at(7.5f), g.at(10.1f))
        lineTo(g.at(6.4f), g.at(9f))
    }

/**
 * One rounded bar of the Codex rail artwork, in 20-unit grid coordinates. The Library bars and the
 * Images frames are the same rounded-rectangle geometry; the default 1.54 radius is the bar corner
 * measured from sidebar-library-icon, and the Images frames pass their own 2.3 / 2.36 radius.
 */
/** The Codex 项目 box. [HarnessIconName.Projects] fills it even-odd; the solid variant fills it. */
private fun projectsBoxPath(min: Float): Path =
    Path().apply {
                    moveTo(min*0.347458f, min*0.133835f)
                    cubicTo(min*0.379049f, min*0.133835f, min*0.409861f, min*0.143879f, min*0.435409f, min*0.162461f)
                    lineTo(min*0.488633f, min*0.201157f)
                    cubicTo(min*0.502963f, min*0.211577f, min*0.52023f, min*0.217209f, min*0.537949f, min*0.217209f)
                    lineTo(min*0.747912f, min*0.217209f)
                    cubicTo(min*0.830462f, min*0.217209f, min*0.897388f, min*0.284129f, min*0.897388f, min*0.366684f)
                    lineTo(min*0.897388f, min*0.716662f)
                    cubicTo(min*0.897388f, min*0.799212f, min*0.830462f, min*0.866138f, min*0.747912f, min*0.866138f)
                    lineTo(min*0.25206f, min*0.866138f)
                    cubicTo(min*0.169518f, min*0.866119f, min*0.102585f, min*0.799206f, min*0.102585f, min*0.716662f)
                    lineTo(min*0.102585f, min*0.28331f)
                    cubicTo(min*0.1026f, min*0.200777f, min*0.169527f, min*0.13385f, min*0.25206f, min*0.133835f)
                    lineTo(min*0.347458f, min*0.133835f)
                    close()
                    moveTo(min*0.168259f, min*0.491196f)
                    lineTo(min*0.168259f, min*0.716662f)
                    cubicTo(min*0.168259f, min*0.762962f, min*0.205762f, min*0.800506f, min*0.25206f, min*0.800519f)
                    lineTo(min*0.747912f, min*0.800519f)
                    cubicTo(min*0.794219f, min*0.800519f, min*0.831769f, min*0.762969f, min*0.831769f, min*0.716662f)
                    lineTo(min*0.831769f, min*0.491196f)
                    lineTo(min*0.168259f, min*0.491196f)
                    close()
                    moveTo(min*0.25206f, min*0.199509f)
                    cubicTo(min*0.205771f, min*0.199524f, min*0.168274f, min*0.237021f, min*0.168259f, min*0.28331f)
                    lineTo(min*0.168259f, min*0.425522f)
                    lineTo(min*0.831769f, min*0.425522f)
                    lineTo(min*0.831769f, min*0.366684f)
                    cubicTo(min*0.831769f, min*0.320373f, min*0.794219f, min*0.282822f, min*0.747912f, min*0.282822f)
                    lineTo(min*0.537949f, min*0.282822f)
                    cubicTo(min*0.506358f, min*0.282822f, min*0.475546f, min*0.272838f, min*0.449997f, min*0.254258f)
                    lineTo(min*0.396774f, min*0.2155f)
                    cubicTo(min*0.382448f, min*0.205091f, min*0.365167f, min*0.199509f, min*0.347458f, min*0.199509f)
                    lineTo(min*0.25206f, min*0.199509f)
                    close()
                    }

/** The 探索 pin glyph; the outline state strokes it and the pinned state fills it. */
private fun pushpinPath(min: Float): Path =
    Path().apply {
                    moveTo(min*0.54364f, min*0.142094f)
                    cubicTo(min*0.581941f, min*0.085041f, min*0.659438f, min*0.076738f, min*0.710756f, min*0.116703f)
                    lineTo(min*0.720644f, min*0.12537f)
                    lineTo(min*0.720825f, min*0.125493f)
                    lineTo(min*0.873537f, min*0.276433f)
                    lineTo(min*0.873656f, min*0.276554f)
                    cubicTo(min*0.900331f, min*0.303228f, min*0.908531f, min*0.338866f, min*0.904844f, min*0.370671f)
                    cubicTo(min*0.901206f, min*0.402032f, min*0.885656f, min*0.433236f, min*0.859925f, min*0.453068f)
                    lineTo(min*0.8595f, min*0.453434f)
                    lineTo(min*0.859006f, min*0.453801f)
                    lineTo(min*0.708069f, min*0.561589f)
                    cubicTo(min*0.6977f, min*0.569005f, min*0.690481f, min*0.580105f, min*0.687925f, min*0.592594f)
                    lineTo(min*0.654844f, min*0.754519f)
                    lineTo(min*0.654663f, min*0.755556f)
                    lineTo(min*0.654419f, min*0.756537f)
                    cubicTo(min*0.642344f, min*0.801212f, min*0.610366f, min*0.837675f, min*0.569092f, min*0.851869f)
                    cubicTo(min*0.526398f, min*0.866544f, min*0.478631f, min*0.855675f, min*0.44104f, min*0.815312f)
                    lineTo(min*0.335205f, min*0.711125f)
                    lineTo(min*0.148193f, min*0.8982f)
                    lineTo(min*0.101807f, min*0.851812f)
                    lineTo(min*0.288452f, min*0.665106f)
                    lineTo(min*0.188721f, min*0.566837f)
                    cubicTo(min*0.151966f, min*0.531135f, min*0.139501f, min*0.482551f, min*0.151733f, min*0.439213f)
                    cubicTo(min*0.16401f, min*0.395761f, min*0.200091f, min*0.361075f, min*0.252136f, min*0.350895f)
                    lineTo(min*0.407166f, min*0.315129f)
                    cubicTo(min*0.419363f, min*0.31231f, min*0.430098f, min*0.305075f, min*0.437256f, min*0.294804f)
                    lineTo(min*0.54364f, min*0.142094f)
                    close()
                    }

private fun DrawScope.drawCodexBar(
    g: CodexGrid,
    stroke: Stroke,
    color: Color,
    left: Float,
    top: Float,
    width: Float,
    height: Float,
    radius: Float = 1.54f,
    style: DrawStyle = stroke,
) {
    drawRoundRect(
        color = color,
        topLeft = Offset(g.at(left), g.at(top)),
        size = Size(g.len(width), g.len(height)),
        cornerRadius = CornerRadius(g.len(radius)),
        style = style,
    )
}

/**
 * Codex sidebar-images-icon mountain. The extracted path is straight to the peak, one curved segment
 * over the summit, then straight down to the frame corner; the control points are the measured
 * tangents (out (0.67,-0.88) at the peak, in (-0.88,-0.67) at the summit end).
 */
private fun mountainPath(g: CodexGrid): Path =
    Path().apply {
        moveTo(g.at(2.33f), g.at(15.63f))
        lineTo(g.at(4.06f), g.at(13.34f))
        cubicTo(g.at(4.73f), g.at(12.46f), g.at(5.98f), g.at(12.28f), g.at(6.86f), g.at(12.95f))
        lineTo(g.at(12.08f), g.at(16.89f))
    }
