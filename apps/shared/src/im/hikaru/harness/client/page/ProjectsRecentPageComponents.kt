package im.hikaru.harness.client.page

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import im.hikaru.harness.ui.foundation.*

/** Harness compact layout fallback. Original Projects narrow-window behavior is tracked separately. */
internal val ActionsBesideFrom: Dp = 640.dp

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun ProjectsRecentHeader(
    rowTag: String,
    title: String,
    description: String?,
    actions: @Composable FlowRowScope.() -> Unit,
) {
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val stacked = maxWidth < ActionsBesideFrom
        FlowRow(
            Modifier.fillMaxWidth().semantics { testTag = rowTag },
            horizontalArrangement = if (stacked) Arrangement.spacedBy(HarnessTokens.Spacing.Three) else Arrangement.SpaceBetween,
            verticalArrangement = Arrangement.spacedBy(HarnessTokens.Spacing.Two),
            itemVerticalAlignment = Alignment.CenterVertically,
            maxItemsInEachRow = if (stacked) 1 else Int.MAX_VALUE,
        ) {
            // `fill = false` keeps the text column at its content width so the actions stay beside it,
            // while still letting a long title shrink instead of pushing the actions off the line.
            Column(Modifier.weight(1f, fill = false), verticalArrangement = Arrangement.spacedBy(HarnessTokens.Spacing.One)) {
                HarnessText(title, style = MaterialTheme.typography.headlineSmall.copy(
                    fontSize = 24.sp, lineHeight = 36.sp, fontWeight = FontWeight.Medium,
                ), maxLines = 1)
                description?.let {
                    HarnessText(it, color = HarnessTokens.Colors.TextMuted, style = MaterialTheme.typography.bodyMedium)
                }
            }
            HeaderActions("$rowTag-actions", actions)
        }
    }
}

/** Keeps the header's trailing actions in one row and on the same flow line as the title. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun HeaderActions(tag: String, content: @Composable FlowRowScope.() -> Unit) {
    FlowRow(
        Modifier.semantics { testTag = tag },
        horizontalArrangement = Arrangement.spacedBy(HarnessTokens.Spacing.Two),
        verticalArrangement = Arrangement.spacedBy(HarnessTokens.Spacing.Two),
        content = content,
    )
}

/** Page-private layout: the available content width, including the shell, controls wrapping. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun ProjectsRecentActions(tag: String, stackBelow: Dp = 0.dp, content: @Composable FlowRowScope.() -> Unit) {
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        FlowRow(Modifier.fillMaxWidth().semantics { testTag = tag },
            maxItemsInEachRow = if (maxWidth < stackBelow) 1 else Int.MAX_VALUE,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp), content = content)
    }
}

/** Full value in semantics, selection and clipboard; independent horizontal scroll avoids clipping. */
@Composable
internal fun ProjectsRecentValue(label: String, value: String, tag: String) {
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Row(
            Modifier.fillMaxWidth().semantics { testTag = "$tag-actions" },
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            HarnessText(label, style = MaterialTheme.typography.bodySmall, color = HarnessTokens.Colors.TextMuted)
            ProjectsRecentCopy(value, "复制$label", "$tag-copy")
        }
        SelectionContainer {
            HarnessText(value, Modifier.fillMaxWidth().horizontalScroll(rememberScrollState())
                .semantics { testTag = tag; contentDescription = "$label：$value" },
                style = MaterialTheme.typography.bodyMedium,
                color = HarnessTokens.Colors.Text, maxLines = 1, overflow = TextOverflow.Clip)
        }
    }
}

@Composable
internal fun ProjectsRecentCopy(value: String, label: String, tag: String) {
    val clipboard = LocalClipboardManager.current
    HarnessIconButton(label, { clipboard.setText(AnnotatedString(value)) },
        state = HarnessButtonState(), testTag = tag, size = HarnessControlSize.Compact) { HarnessIcon(HarnessIconName.Copy, size = 14.dp) }
}
