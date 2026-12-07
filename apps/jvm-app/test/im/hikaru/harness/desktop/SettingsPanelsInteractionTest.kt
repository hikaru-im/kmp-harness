package im.hikaru.harness.desktop

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.test.*
import androidx.compose.ui.test.v2.runSkikoComposeUiTest
import im.hikaru.harness.client.app.HarnessApp
import im.hikaru.harness.client.app.HarnessDestination
import kotlin.test.Test

/**
 * M0 structure baseline for the Settings surface (SET-01/SET-02/SET-04).
 *
 * These assertions always run; the matching same-viewport captures live in
 * [SettingsPanelsScreenshotTest] and are written only when its capture directory is configured.
 */
@OptIn(ExperimentalTestApi::class)
class SettingsPanelsInteractionTest {
    @Test
    fun everySettingsRowExposesItsStablePanelTag() = runSkikoComposeUiTest(size = Size(1440f, 900f)) {
        setContent {
            Box(Modifier.fillMaxSize()) {
                HarnessApp(null, initialDestination = HarnessDestination.Settings)
            }
        }

        onNodeWithTag("settings-navigator").assertExists()
        onNodeWithTag("settings-row-general").assertIsSelected()
        onNodeWithTag("settings-panel-general-settings").assertExists()
        // The M0 tag is additive: current tests keep using the row-slug content tag.
        onNodeWithTag("settings-content-general").assertExists()

        val panels = listOf(
            "appearance" to "settings-panel-appearance",
            "models" to "settings-panel-models",
            "keyboard-shortcuts" to "settings-panel-keyboard-shortcuts",
            "connections" to "settings-panel-connections",
            "git" to "settings-panel-git-settings",
            "worktrees" to "settings-panel-worktrees",
        )
        panels.forEach { (row, panelTag) ->
            onNodeWithTag("settings-row-$row").performClick()
            onNodeWithTag("settings-row-$row").assertIsSelected()
            onNodeWithTag(panelTag).assertExists()
            onNodeWithTag("settings-content-$row").assertExists()
        }

        // The plugins row renders SettingsPluginsPage inside Settings (SET-20), with a button to browse catalog.
        onNodeWithTag("settings-row-plugins").performClick()
        onNodeWithTag("settings-row-plugins").assertIsSelected()
        onNodeWithTag("settings-panel-plugins-settings").assertExists()
        onNodeWithTag("settings-content-plugins").assertExists()
        onNodeWithTag("settings-plugins-page").assertExists()
        onNodeWithTag("settings-plugins-browse").performClick()
        onNodeWithTag("installed-plugins-page").assertExists()
    }

    @Test
    fun settingsSearchFiltersRowsAndKeepsTheHarnessPlaceholderUntilSet04() = runSkikoComposeUiTest(size = Size(1440f, 900f)) {
        setContent {
            Box(Modifier.fillMaxSize()) {
                HarnessApp(null, initialDestination = HarnessDestination.Settings)
            }
        }

        onNodeWithTag("settings-navigator-search").assertExists()
        onNodeWithText("搜索").assertExists()
        onNodeWithTag("settings-navigator-search").assertContentDescriptionEquals("搜索")

        onNodeWithTag("settings-navigator-search").performTextInput("Git")
        onNodeWithTag("settings-row-git").assertExists()
        onNodeWithTag("settings-row-appearance").assertDoesNotExist()
        onNodeWithTag("settings-row-models").assertDoesNotExist()

        onNodeWithTag("settings-navigator-search").performTextClearance()
        onNodeWithTag("settings-row-appearance").assertExists()
        onNodeWithTag("settings-row-models").assertExists()
    }
}
