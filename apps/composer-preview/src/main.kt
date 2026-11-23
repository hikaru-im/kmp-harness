package im.hikaru.harness.preview

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Window
import androidx.compose.ui.window.application
import androidx.compose.ui.window.rememberWindowState
import im.hikaru.harness.client.app.ComposerPermission
import im.hikaru.harness.client.app.ConversationModelChoice
import im.hikaru.harness.client.app.LiveConversationComposer
import im.hikaru.harness.client.conversation.ConversationState
import im.hikaru.harness.ui.foundation.HarnessText
import im.hikaru.harness.ui.foundation.HarnessTheme

fun main() = application {
    Window(onCloseRequest = ::exitApplication, title = "Harness Composer Preview",
        state = rememberWindowState(width = 800.dp, height = 620.dp)) {
        HarnessTheme { ComposerPreview() }
    }
}

@Composable
private fun ComposerPreview() {
    val models = remember {
        listOf(
            ConversationModelChoice("preview", "balanced", "Preview Balanced", listOf("low", "medium", "high")),
            ConversationModelChoice("preview", "fast", "Preview Fast"),
        )
    }
    var model by remember { mutableStateOf(models.first()) }
    var effort by remember { mutableStateOf<String?>("medium") }
    var draft by remember { mutableStateOf("") }
    var permission by remember { mutableStateOf(ComposerPermission.Ask) }
    Column(Modifier.fillMaxSize().padding(24.dp), verticalArrangement = Arrangement.spacedBy(20.dp, Alignment.Bottom)) {
        HarnessText("Composer preview")
        LiveConversationComposer(
            ConversationState(draft = draft), onDraftChange = { draft = it }, onSubmit = {}, onCancel = {},
            models = models, selectedModel = model, onModelSelect = { model = it; effort = null },
            submitUnavailableReason = null, submitBlocked = true,
            selectedReasoningEffort = effort, onReasoningEffortSelect = { effort = it },
            permission = permission, onPermissionSelect = { permission = it },
            isHomeComposer = true,
        )
    }
}
