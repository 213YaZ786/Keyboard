// SPDX-License-Identifier: GPL-3.0-only
package helium314.keyboard.settings

import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import helium314.keyboard.latin.AudioAndHapticFeedbackManager
import helium314.keyboard.latin.R
import helium314.keyboard.latin.settings.Defaults
import helium314.keyboard.latin.settings.Settings
import helium314.keyboard.latin.utils.Theme
import helium314.keyboard.settings.dialogs.ColorThemePickerDialog
import helium314.keyboard.settings.screens.TextCorrectionScreen
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import kotlin.test.assertEquals

// No back arrow on a settings page, and Colors' Load confirmation is its title and buttons alone.
// https://raw.githubusercontent.com/android/nowinandroid/main/feature/foryou/impl/src/test/kotlin/com/google/samples/apps/nowinandroid/feature/foryou/impl/ForYouScreenScreenshotTests.kt#ForYouScreenScreenshotTests
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [36])
class NoBackArrowTest {
    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    @Before
    fun state() {
        initPreview(compose.activity)
        AudioAndHapticFeedbackManager.init(compose.activity)
    }

    private fun draw(content: @Composable () -> Unit) {
        compose.activity.setContent { Theme(dark = false) { content() } }
        compose.waitForIdle()
    }

    private fun string(id: Int) = compose.activity.getString(id)

    @Test
    fun settingsPageHasNoBackButton() {
        draw { TextCorrectionScreen {} }
        val back = string(R.string.spoken_description_action_previous)
        assertEquals(0, compose.onAllNodesWithContentDescription(back).fetchSemanticsNodes().size)
    }

    @Test
    fun loadColorsHasNoSentence() {
        draw {
            ColorThemePickerDialog(
                onDismissRequest = {},
                setting = Setting(LocalContext.current, Settings.PREF_THEME_COLORS, R.string.theme_colors) {},
                isNight = false,
                default = Defaults.PREF_THEME_COLORS
            )
        }
        // the clock moved by hand: the page does not rest once Load is open (SettingsScreenshotTest's colorsLoadStack)
        compose.mainClock.autoAdvance = false
        compose.onNodeWithText(string(R.string.load)).performClick()
        compose.mainClock.advanceTimeBy(500L)
        // Paused looper: idled so the Load window attaches, https://robolectric.org/blog/2019/06/04/paused-looper/
        org.robolectric.Shadows.shadowOf(android.os.Looper.getMainLooper()).idle()
        compose.mainClock.advanceTimeBy(500L)
        assertEquals(1, compose.onAllNodesWithText(string(R.string.button_load_custom)).fetchSemanticsNodes().size)
        val link = string(R.string.discussion_section_link)
        assertEquals(0, compose.onAllNodesWithText(link, substring = true).fetchSemanticsNodes().size)
    }
}
