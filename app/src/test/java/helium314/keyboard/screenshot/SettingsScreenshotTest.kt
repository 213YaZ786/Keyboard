// SPDX-License-Identifier: GPL-3.0-only
package helium314.keyboard.screenshot

import androidx.compose.material3.Text
import helium314.keyboard.settings.dialogs.ThreeButtonAlertDialog
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.test.ext.junit.runners.AndroidJUnit4
import helium314.keyboard.latin.AudioAndHapticFeedbackManager
import helium314.keyboard.latin.R
import helium314.keyboard.latin.settings.SettingsSubtype
import helium314.keyboard.latin.ui.component.SetupTile
import helium314.keyboard.latin.ui.icon.AppIcons
import helium314.keyboard.settings.SpellCheckerSettingsScreen
import helium314.keyboard.settings.WelcomeContent
import helium314.keyboard.settings.WelcomeFrame
import helium314.keyboard.settings.WelcomeWizard
import helium314.keyboard.settings.initPreview
import helium314.keyboard.settings.screens.AboutScreen
import helium314.keyboard.settings.screens.AdvancedSettingsScreen
import helium314.keyboard.settings.screens.AppearanceScreen
import helium314.keyboard.settings.screens.ColorsScreen
import helium314.keyboard.settings.screens.DebugScreen
import helium314.keyboard.settings.screens.DictionaryScreen
import helium314.keyboard.settings.screens.GestureTypingScreen
import helium314.keyboard.settings.screens.LanguageScreen
import helium314.keyboard.settings.screens.MainSettingsScreen
import helium314.keyboard.settings.screens.MoreSettingsScreen
import helium314.keyboard.settings.screens.PersonalDictionariesScreen
import helium314.keyboard.settings.screens.PersonalDictionaryScreen
import helium314.keyboard.settings.screens.PreferencesScreen
import helium314.keyboard.settings.screens.SecondaryLayoutScreen
import helium314.keyboard.settings.screens.SubtypeScreen
import helium314.keyboard.settings.screens.TextCorrectionScreen
import helium314.keyboard.settings.screens.ToolbarScreen
import helium314.keyboard.settings.screens.gesturedata.GestureDataScreen
import helium314.keyboard.settings.screens.gesturedata.ReviewScreen
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.util.Locale

/**
 * Every page of Keyboard's settings, as SettingsNavHost opens them, and the guide: the real composables over the app's
 * own state at first start (the system's language, no word of the user's, no download), in every variant of
 * ScreenshotBase. Written as Now in Android's screenshot tests of a screen, one test per state, each calling
 * captureMultiDevice with the screen's composable:
 * https://github.com/android/nowinandroid/blob/main/feature/foryou/impl/src/test/kotlin/com/google/samples/apps/nowinandroid/feature/foryou/impl/ForYouScreenScreenshotTests.kt#ForYouScreenScreenshotTests
 * The state is set as the settings' previews set it (initPreview), the vibrator as LatinIME's onCreate.
 * not ported: setTimeZone (no page shows a time), HiltTestApplication (Keyboard's own App runs), the accessibility
 * suppressions (no accessibility checks, see ScreenshotBase), NiaTheme around each screen (ScreenshotBase's frame).
 */
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [36])
class SettingsScreenshotTest : ScreenshotBase() {

    @Before
    fun state() {
        initPreview(compose.activity)
        AudioAndHapticFeedbackManager.init(compose.activity)
    }

    @Test
    fun main() = captureMultiDevice("settings") { MainSettingsScreen({}, {}, {}, {}, {}) }

    // The search field opened from the top's round button (its label in the picture's language), a word typed: the
    // matching settings as one list.
    @Test
    fun search() = captureMultiDevice("settings_search", interact = {
        compose.onNodeWithContentDescription(compose.activity.getString(R.string.label_search_key)).performClick()
        compose.waitForIdle()
        compose.onNode(hasSetTextAction()).performTextInput("key")
    }) { MainSettingsScreen({}, {}, {}, {}, {}) }

    // The same search with a word that matches nothing: "No results" in the results area
    // https://github.com/android/nowinandroid/blob/main/feature/foryou/impl/src/test/kotlin/com/google/samples/apps/nowinandroid/feature/foryou/impl/ForYouScreenScreenshotTests.kt#ForYouScreenScreenshotTests
    @Test
    fun searchEmpty() = captureMultiDevice("settings_search_empty", interact = {
        compose.onNodeWithContentDescription(compose.activity.getString(R.string.label_search_key)).performClick()
        compose.waitForIdle()
        compose.onNode(hasSetTextAction()).performTextInput("zzqxj")
    }) { MainSettingsScreen({}, {}, {}, {}, {}) }

    @Test
    fun advancedList() = captureMultiDevice("settings_advanced_list") {
        MoreSettingsScreen({}, {}, {}, {}, {}, {}, {}, {}, {}, {})
    }

    // Each as a test of Now in Android's ForYouScreenScreenshotTests, one state per test:
    // https://github.com/android/nowinandroid/blob/main/feature/foryou/impl/src/test/kotlin/com/google/samples/apps/nowinandroid/feature/foryou/impl/ForYouScreenScreenshotTests.kt#ForYouScreenScreenshotTests
    // ThreeButtonAlertDialog without a confirm button: Neutral and Cancel share the width, each in its half.
    @Test
    fun dialogThreeButtons() = captureMultiDevice("settings_dialog_three_buttons") {
        ThreeButtonAlertDialog(
            onDismissRequest = {},
            onConfirmed = {},
            title = { Text("Title") },
            content = { Text("One line of text") },
            confirmButtonText = null,
            neutralButtonText = "Default"
        )
    }

    @Test
    fun dialogOkCancel() = captureMultiDevice("settings_dialog_ok_cancel") {
        ThreeButtonAlertDialog(
            onDismissRequest = {},
            onConfirmed = {},
            title = { Text("Title") },
            content = { Text("One line of text") }
        )
    }

    @Test
    fun about() = captureMultiDevice("settings_about") { AboutScreen {} }

    @Test
    fun textCorrection() = captureMultiDevice("settings_text_correction") { TextCorrectionScreen {} }

    // Written as Now in Android's screenshot tests of a screen, one test per state:
    // https://github.com/android/nowinandroid/blob/main/core/screenshot-testing/src/main/kotlin/com/google/samples/apps/nowinandroid/core/testing/util/DefaultRoborazziOptions.kt
    // the page the system's spell checker settings open, as every other page (same as textCorrection above)
    @Test
    fun spellChecker() = captureMultiDevice("settings_spell_checker") { SpellCheckerSettingsScreen {} }

    @Test
    fun preferences() = captureMultiDevice("settings_preferences") { PreferencesScreen {} }

    @Test
    fun toolbar() = captureMultiDevice("settings_toolbar") { ToolbarScreen {} }

    @Test
    fun gestureTyping() = captureMultiDevice("settings_gesture_typing") { GestureTypingScreen {} }

    @Test
    fun gestureData() = captureMultiDevice("settings_gesture_data") { GestureDataScreen {} }

    @Test
    fun gestureDataReview() = captureMultiDevice("settings_gesture_data_review") { ReviewScreen {} }

    @Test
    fun advanced() = captureMultiDevice("settings_advanced") { AdvancedSettingsScreen {} }

    @Test
    fun debug() = captureMultiDevice("settings_debug") { DebugScreen {} }

    @Test
    fun appearance() = captureMultiDevice("settings_appearance") { AppearanceScreen {} }

    @Test
    fun colors() = captureMultiDevice("settings_colors") { ColorsScreen(isNight = false, theme = "Mine") {} }

    @Test
    fun textReplacement() = captureMultiDevice("settings_text_replacement") { PersonalDictionariesScreen {} }

    @Test
    fun personalDictionary() = captureMultiDevice("settings_personal_dictionary") {
        PersonalDictionaryScreen(onClickBack = {}, locale = Locale.ENGLISH)
    }

    @Test
    fun languages() = captureMultiDevice("settings_languages") { LanguageScreen {} }

    // A language's page, on the subtype SubtypeScreen's own preview opens (English, no extra value): on the JVM no
    // subtype is enabled yet (the system's input method list is empty).
    @Test
    fun language() = captureMultiDevice("settings_language") {
        SubtypeScreen(initialSubtype = SettingsSubtype(Locale.ENGLISH, ""), onClickBack = {})
    }

    @Test
    fun dictionaries() = captureMultiDevice("settings_dictionaries") { DictionaryScreen {} }

    @Test
    fun layouts() = captureMultiDevice("settings_layouts") { SecondaryLayoutScreen {} }

    // The guide as it opens on a phone where Keyboard is neither on nor chosen (Robolectric's input methods), its mark running.
    @Test
    fun guide() = captureMultiDevice("guide", held = true) { WelcomeWizard(reopened = false, close = {}) }

    // The guide once both steps are done, reopened from About: the same tiles, checked, and Done.
    @Test
    fun guideDone() = captureMultiDevice("guide_done", held = true) {
        WelcomeFrame {
            WelcomeContent(
                tiles = listOf(
                    SetupTile(id = "enable", name = "Turn on", title = "Turn on", icon = AppIcons.Keyboard, state = "On",
                        summary = "", done = true, required = true, onClick = {}),
                    SetupTile(id = "select", name = "Use Keyboard", title = "Use Keyboard", icon = AppIcons.CheckCircle,
                        state = "Chosen", summary = "", done = true, required = true, onClick = {})
                ),
                reopened = true,
                onStart = {}
            )
        }
    }
}
