package im.hikaru.harness.client.app

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.test.*
import androidx.compose.ui.test.v2.runSkikoComposeUiTest
import androidx.compose.ui.unit.dp
import im.hikaru.harness.client.conversation.ComposerAttachment
import im.hikaru.harness.client.conversation.ConversationState
import im.hikaru.harness.ui.foundation.HarnessTheme
import im.hikaru.harness.ui.foundation.HarnessThemeMode
import kotlin.test.*

@OptIn(ExperimentalTestApi::class)
class ComposerAttachmentReplicaInteractionTest {
    @Test
    fun attachmentCardsMatchMeasuredGeometryAndAdd130DpToComposer() =
        verifyAttachmentStrip(Size(375f, 480f), composerWidth = 287)

    @Test
    fun attachmentCardsRemainFullyReachableIn232DpComposer() =
        verifyAttachmentStrip(Size(320f, 640f), composerWidth = 232)

    private fun verifyAttachmentStrip(viewport: Size, composerWidth: Int) = runSkikoComposeUiTest(size = viewport) {
        val attachments = (1..3).map { index ->
            ComposerAttachment("file-$index", "/tmp/file-$index.txt", "sample-$index.txt", 12)
        }
        var selected by mutableStateOf(emptyList<ComposerAttachment>())
        setContent {
            HarnessTheme(themeMode = HarnessThemeMode.Light) {
                Box(Modifier.width(composerWidth.dp)) {
                    LiveConversationComposer(
                        state = ConversationState(), onDraftChange = {}, onSubmit = {}, onCancel = {},
                        models = emptyList(), selectedModel = null, onModelSelect = {},
                        submitUnavailableReason = null, permission = ComposerPermission.Ask,
                        onPermissionSelect = {}, attachments = selected,
                    )
                }
            }
        }

        val composer = onNodeWithTag("live-composer").assertWidthIsEqualTo(composerWidth.dp)
        val withoutAttachments = composer.fetchSemanticsNode().boundsInRoot.height
        selected = attachments
        waitForIdle()
        val withAttachments = composer.fetchSemanticsNode().boundsInRoot.height
        assertEquals(130f, withAttachments - withoutAttachments, 0.5f)

        val strip = onNodeWithTag("live-composer-attachments")
        val first = onNodeWithTag("live-composer-attachment-file-1")
        first.assertWidthIsEqualTo(160.dp).assertHeightIsEqualTo(122.dp)
        onNodeWithTag("live-composer-attachment-name-file-1").assertWidthIsEqualTo(124.dp)
        first.performMouseInput { moveTo(Offset(-10f, -10f)) }
        waitForIdle()
        val defaultPixels = first.captureToImage().toPixelMap()
        assertEquals(Color.White, defaultPixels[80, 60])
        assertEquals(Color(0xFFEDEDED), defaultPixels[0, 60])
        assertEquals(Color.White, defaultPixels[144, 8], "unhovered remove control must not be painted")

        first.performMouseInput { moveTo(center) }
        val hoveredPixels = first.captureToImage().toPixelMap()
        assertEquals(Color(0xFFF4F4F4), hoveredPixels[80, 60])
        assertNotEquals(hoveredPixels[80, 60], hoveredPixels[144, 8], "hovered remove control must be painted")
        onNodeWithTag("live-composer-attachment-remove-file-1").assertExists()

        first.performMouseInput { moveTo(Offset(-10f, -10f)) }
        val initialLeft = first.fetchSemanticsNode().boundsInRoot.left
        first.performTouchInput { swipe(center, Offset(12f, center.y), durationMillis = 600) }
        waitForIdle()
        assertTrue(first.fetchSemanticsNode().boundsInRoot.width < 160f ||
            first.fetchSemanticsNode().boundsInRoot.left < initialLeft,
            "a horizontal swipe starting on the card body must scroll")
        strip.performTouchInput { swipeRight() }
        assertEquals(initialLeft, first.fetchSemanticsNode().boundsInRoot.left, 0.5f)
        assertEquals(Color.White, first.captureToImage().toPixelMap()[144, 8],
            "swiping the card body must not reveal its remove control")
        strip.performTouchInput { swipeLeft() }
        waitForIdle()
        val stripBounds = strip.fetchSemanticsNode().boundsInRoot
        val lastBounds = onNodeWithTag("live-composer-attachment-file-3").fetchSemanticsNode().boundsInRoot
        assertEquals(160f, lastBounds.width, 0.5f, "the full last card must be visible after scrolling")
        assertTrue(lastBounds.left >= stripBounds.left && lastBounds.right <= stripBounds.right,
            "last attachment must be within the strip")
    }

    @Test
    fun touchRevealsRemoveButtonBeforeItCanRemoveItsAttachment() = verifyRemoveButton { card, remove ->
        card.performMouseInput { moveTo(Offset(-10f, -10f)) }
        assertEquals(Color.White, card.captureToImage().toPixelMap()[144, 8])

        card.performTouchInput { click(center) }

        card.assertExists()
        val revealedPixels = card.captureToImage().toPixelMap()
        assertNotEquals(revealedPixels[80, 60], revealedPixels[144, 8], "the first touch must paint the button")
        remove.performTouchInput { click() }
    }

    @Test
    fun focusedRemoveButtonIsVisibleAndRemovesItsAttachment() = verifyRemoveButton { _, remove ->
        onNodeWithTag("live-composer-editor").performClick().assertIsFocused()
        var reachedRemove = false
        repeat(20) {
            if (!reachedRemove) {
                onRoot().performKeyInput { keyDown(Key.Tab); keyUp(Key.Tab) }
                waitForIdle()
                reachedRemove = runCatching { remove.assertIsFocused() }.isSuccess
            }
        }
        assertTrue(reachedRemove, "Tab traversal from the editor must reach the remove control")
        val focusPixels = remove.captureToImage().toPixelMap()
        assertEquals(Color(0xFF147EFC), focusPixels[1, 12])
        remove.performKeyInput { pressKey(Key.Enter) }
    }

    private fun verifyRemoveButton(
        interact: ComposeUiTest.(card: SemanticsNodeInteraction, remove: SemanticsNodeInteraction) -> Unit,
    ) = runSkikoComposeUiTest(size = Size(600f, 480f)) {
        val attachment = ComposerAttachment("focus-file", "/tmp/focus.txt", "focus.txt", 4)
        var removed by mutableStateOf(false)
        setContent {
            HarnessTheme(themeMode = HarnessThemeMode.Light) {
                Box(Modifier.width(400.dp)) {
                    LiveConversationComposer(
                        state = ConversationState(), onDraftChange = {}, onSubmit = {}, onCancel = {},
                        models = emptyList(), selectedModel = null, onModelSelect = {},
                        submitUnavailableReason = null, permission = ComposerPermission.Ask,
                        onPermissionSelect = {}, attachments = if (removed) emptyList() else listOf(attachment),
                        onRemoveAttachment = { removed = true }, isHomeComposer = true,
                    )
                }
            }
        }

        val card = onNodeWithTag("live-composer-attachment-focus-file")
        val remove = onNodeWithTag("live-composer-attachment-remove-focus-file")
        interact(card, remove)
        waitForIdle()
        assertTrue(removed)
        card.assertDoesNotExist()
    }
}
