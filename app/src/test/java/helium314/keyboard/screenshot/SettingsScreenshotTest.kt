// SPDX-License-Identifier: GPL-3.0-only
package helium314.keyboard.screenshot

import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import helium314.keyboard.latin.ui.component.FloatingAction
import helium314.keyboard.latin.ui.component.FloatingPane
import helium314.keyboard.latin.ui.component.SearchPill
import helium314.keyboard.latin.ui.component.ZoneSurface
import helium314.keyboard.latin.ui.component.segmentedShape
import androidx.compose.foundation.layout.padding
import androidx.compose.ui.geometry.Offset
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.windowInsetsBottomHeight
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.PathParser
import helium314.keyboard.latin.settings.Defaults
import helium314.keyboard.latin.ui.component.FloatingFrame
import helium314.keyboard.latin.ui.component.FloatingTop
import helium314.keyboard.latin.ui.component.SettingsActionTile
import helium314.keyboard.latin.ui.component.SettingsFoldedSections
import helium314.keyboard.latin.ui.component.SettingsHeaderSpacer
import helium314.keyboard.latin.ui.component.SettingsListDetail
import helium314.keyboard.latin.ui.component.SettingsSection
import helium314.keyboard.latin.ui.component.SettingsSwitchTile
import helium314.keyboard.latin.ui.component.SettingsTile
import helium314.keyboard.latin.ui.component.SettingsTileGrid
import helium314.keyboard.settings.dialogs.ThreeButtonAlertDialog
import helium314.keyboard.settings.dialogs.ColorThemePickerDialog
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
import helium314.keyboard.settings.LocalFloatingPadding
import helium314.keyboard.settings.LocalPageScroll
import helium314.keyboard.settings.SearchSettingsScreen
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
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performTouchInput
import helium314.keyboard.latin.utils.GestureData
import helium314.keyboard.latin.utils.GestureDataDao
import helium314.keyboard.latin.utils.KeyboardInfo
import helium314.keyboard.latin.utils.PointerData
import helium314.keyboard.latin.utils.Suggestion
import org.junit.Before
import android.graphics.drawable.Drawable
import android.os.SystemClock
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onAllNodesWithContentDescription
import helium314.keyboard.latin.personalization.Learned
import helium314.keyboard.latin.personalization.LearnedWord
import helium314.keyboard.latin.personalization.LearnedWords
import helium314.keyboard.latin.personalization.Phrase
import helium314.keyboard.settings.screens.NeverLearnScreen
import kotlinx.coroutines.awaitCancellation
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.edit
import helium314.keyboard.keyboard.KeyboardSwitcher
import helium314.keyboard.latin.BuildConfig
import helium314.keyboard.latin.settings.DebugSettings
import helium314.keyboard.latin.utils.prefs
import helium314.keyboard.settings.Setting
import helium314.keyboard.settings.SettingsPage
import helium314.keyboard.settings.SettingsSections
import helium314.keyboard.settings.preferences.Preference
import helium314.keyboard.settings.preferences.SwitchPreference
import helium314.keyboard.keyboard.KeyboardActionListener
import helium314.keyboard.latin.core.net.KeyboardNetwork
import helium314.keyboard.latin.settings.Settings
import helium314.keyboard.latin.utils.UserLibrary
import helium314.keyboard.settings.SettingsActivity
import helium314.keyboard.settings.SettingsWithoutKey
import helium314.keyboard.settings.screens.createAdvancedSettings
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.shadows.ShadowSystemClock
import java.time.Duration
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

    // Point 26, step 1: the main settings as tiles, a draft drawn through the kit's pieces only, the tile of Android's
    // Quick Settings (AOSP SystemUI QSTileViewImpl):
    // https://android.googlesource.com/platform/frameworks/base/+/refs/heads/main/packages/SystemUI/src/com/android/systemui/qs/tileimpl/QSTileViewImpl.kt
    @Test
    fun draftSettingsTiles() = captureMultiDevice("settings_tiles_draft") { DraftSettingsTiles() }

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

    // Colors' picker alone, its Setting as AppearanceScreen builds it, one state per test as Now in Android's:
    // https://raw.githubusercontent.com/android/nowinandroid/main/feature/foryou/impl/src/test/kotlin/com/google/samples/apps/nowinandroid/feature/foryou/impl/ForYouScreenScreenshotTests.kt#ForYouScreenScreenshotTests
    @Test
    fun colorsPicker() = captureMultiDevice("settings_colors_picker", window = true) {
        ColorThemePickerDialog(
            onDismissRequest = {},
            setting = Setting(LocalContext.current, Settings.PREF_THEME_COLORS, R.string.theme_colors) {},
            isNight = false,
            default = Defaults.PREF_THEME_COLORS
        )
    }

    // Point 60: Colors' picker with its Load confirmation opened over it, one state per test as Now in Android's:
    // https://raw.githubusercontent.com/android/nowinandroid/main/feature/foryou/impl/src/test/kotlin/com/google/samples/apps/nowinandroid/feature/foryou/impl/ForYouScreenScreenshotTests.kt#ForYouScreenScreenshotTests
    @Test
    fun colorsLoadStack() = captureColorsLoadStack("settings_colors_load_stack")

    // The real ColorThemePickerDialog, its Setting as AppearanceScreen builds it, then Load tapped.
    private fun captureColorsLoadStack(screenshotName: String) {
        // held: the page does not rest once Load is open, the clock is moved by hand.
        captureMultiDevice(screenshotName, window = true, held = true, interact = {
            compose.onNodeWithText(compose.activity.getString(R.string.load)).performClick()
            settle(held = true)
            // Paused looper: idled so the Load window attaches and draws, https://robolectric.org/blog/2019/06/04/paused-looper/
            org.robolectric.Shadows.shadowOf(android.os.Looper.getMainLooper()).idle()
        }) {
            ColorThemePickerDialog(
                onDismissRequest = {},
                setting = Setting(LocalContext.current, Settings.PREF_THEME_COLORS, R.string.theme_colors) {},
                isNight = false,
                default = Defaults.PREF_THEME_COLORS
            )
        }
    }

    // Points 52 and 54: one test per state, as forYouScreenPopulatedFeed and forYouScreenTopicSelection:
    // https://raw.githubusercontent.com/android/nowinandroid/main/feature/foryou/impl/src/test/kotlin/com/google/samples/apps/nowinandroid/feature/foryou/impl/ForYouScreenScreenshotTests.kt#ForYouScreenScreenshotTests
    @Test
    fun draftTouchTilesKeyboard() = captureMultiDevice("settings_touch_draft_keyboard") { DraftTiles(open = "keyboard", touch = true) }

    // https://raw.githubusercontent.com/android/nowinandroid/main/feature/foryou/impl/src/test/kotlin/com/google/samples/apps/nowinandroid/feature/foryou/impl/ForYouScreenScreenshotTests.kt#ForYouScreenScreenshotTests
    @Test
    fun draftTouchTilesTyping() = captureMultiDevice("settings_touch_draft_typing") { DraftTiles(open = "typing", touch = true) }

    // The confirmation as DeleteLearnedWordsDialog draws it (ThreeButtonAlertDialog), no checkbox; a state as
    // forYouScreenLoading:
    // https://raw.githubusercontent.com/android/nowinandroid/main/feature/foryou/impl/src/test/kotlin/com/google/samples/apps/nowinandroid/feature/foryou/impl/ForYouScreenScreenshotTests.kt#ForYouScreenScreenshotTests
    @Test
    fun draftForgetTapZones() = captureMultiDevice("settings_touch_draft_forget") {
        ThreeButtonAlertDialog(
            onDismissRequest = {},
            onConfirmed = {},
            confirmButtonText = stringResource(R.string.forget),
            title = { Text(stringResource(R.string.forget_tap_zones)) },
            content = { Text(stringResource(R.string.forget_tap_zones_message)) }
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

    // The real ReviewScreen over six entries saved through the app's own GestureDataDao (as GestureDataGathering saves them),
    // the second one selected by a long press, as a finger selects it.
    // https://raw.githubusercontent.com/HeliBorg/HeliBoard/main/app/src/main/java/helium314/keyboard/settings/screens/gesturedata/ReviewScreen.kt#ReviewScreen
    @Test
    fun gestureDataReviewFull() {
        val dao = GestureDataDao.getInstance(compose.activity)!!
        val day = 86_400_000L
        val base = 1_764_547_200_000L // 1 Dec 2025
        listOf(
            Triple("Hello", base + 3 * day + 36_000_000, false),
            Triple("keyboard", base + 5 * day + 40_000_000, false),
            Triple("Internationalization", base + 8 * day + 50_000_000, false),
            Triple("مرحبا", base + 12 * day + 60_000_000, false),
            Triple("ⴰⵣⵓⵍ", base + 15 * day + 70_000_000, false),
            Triple("ok", base + 18 * day + 80_000_000, false)
        ).forEach { (word, time, active) ->
            dao.add(GestureData("com.example", null, word, emptyList(), listOf(Suggestion(word, 1)),
                listOf(PointerData(0, 10, 10, 0)), KeyboardInfo(1080, 600, emptyList()), active, null), word, time)
        }
        captureMultiDevice("settings_gesture_data_review_full", interact = {
            compose.onNodeWithText("keyboard").performTouchInput { longClick() }
        }) { ReviewScreen {} }
    }

    @Test
    fun advanced() = captureMultiDevice("settings_advanced") { AdvancedSettingsScreen {} }

    @Test
    fun debug() = captureMultiDevice("settings_debug") { DebugScreen {} }

    // https://raw.githubusercontent.com/HeliBorg/HeliBoard/f631650d7b12072ca9a9331e4d5c1e6b17155a67/app/src/main/java/helium314/keyboard/settings/screens/DebugScreen.kt#DebugScreen
    @Test
    fun draftDebugExport() = captureMultiDevice("settings_debug_export_draft") { DraftDebugExport() }

    // Point 53: Advanced with the new row "Sticky Backspace" after the delete swipe's words row, as the setting reads in
    // https://raw.githubusercontent.com/m-froehlich/adaptkey/main/app/src/main/kotlin/de/froehlichmedia/adaptkey/settings/SettingsStore.kt#KEY_BACKSPACE_STICKY_ENABLED
    // drawn as a screen per state in
    // https://raw.githubusercontent.com/android/nowinandroid/main/feature/foryou/impl/src/test/kotlin/com/google/samples/apps/nowinandroid/feature/foryou/impl/ForYouScreenScreenshotTests.kt#ForYouScreenScreenshotTests
    @Test
    fun draftStickyBackspace() = captureMultiDevice("settings_advanced_sticky_draft") { DraftAdvancedSticky() }

    @Test
    fun appearance() = captureMultiDevice("settings_appearance") { AppearanceScreen {} }

    @Test
    fun colors() = captureMultiDevice("settings_colors") { ColorsScreen(isNight = false, theme = "Mine") {} }

    @Test
    fun textReplacement() = captureMultiDevice("settings_text_replacement") { PersonalDictionariesScreen {} }

    @Test
    fun personalDictionary() = captureMultiDevice("settings_personal_dictionary", interact = { part(R.string.saved_part) }) {
        PersonalDictionaryScreen(onClickBack = {}, locale = Locale.ENGLISH, learnedWords = learnedWords(null))
    }

    // Points 72 and 73: what the keyboard learned, given to the page, since no native library reads a history on the JVM
    // https://raw.githubusercontent.com/213YaZ786/Frontr/main/app/src/main/java/com/frontr/app/feature/accounts/FoldersScreen.kt#FoldersContent
    private fun learnedWords(answer: Result<Learned>?) = object : LearnedWords {
        override suspend fun getLearned() = answer ?: awaitCancellation()
        override suspend fun removeWord(word: String) = Result.success(true)
        override suspend fun removePhrase(phrase: Phrase) = Result.success(true)
    }

    private val OCTOBER_2025 = 1760270400 // the 12th, noon: its text never changes
    // Robolectric's clock starts at 1970: three days on, so today and yesterday are both past it
    private val now by lazy {
        ShadowSystemClock.advanceBy(Duration.ofDays(3))
        (SystemClock.uptimeMillis() / 1000).toInt()
    }
    private val learned get() = Learned(
        listOf(LearnedWord("Tizi", now), LearnedWord("azul", now), LearnedWord("tanemmirt", now - 86400),
            LearnedWord("anticonstitutionnellement", now - 86400), LearnedWord("مرحبا", OCTOBER_2025), LearnedWord("inchallah", OCTOBER_2025)),
        listOf(Phrase(listOf("call"), listOf("you", "back", "tonight"), 3, now), Phrase(listOf("see"), listOf("you", "tomorrow"), 4, OCTOBER_2025))
    )
    private val nothing = Result.success(Learned(emptyList(), emptyList()))

    private fun part(title: Int) {
        compose.onNodeWithText(compose.activity.getString(title)).performClick()
        settle(false)
    }

    private fun page(answer: Result<Learned>?): @Composable () -> Unit = {
        PersonalDictionaryScreen(onClickBack = {}, locale = Locale.ENGLISH, learnedWords = remember { learnedWords(answer) })
    }

    @Test
    fun learnedWordsPart() = captureMultiDevice("settings_learned_words", body = page(Result.success(learned)))

    @Test
    fun learnedPhrasesPart() = captureMultiDevice("settings_learned_phrases", interact = { part(R.string.phrases_part) }, body = page(Result.success(learned)))

    @Test
    fun learnedWordsEmpty() = captureMultiDevice("settings_learned_words_empty", body = page(nothing))

    @Test
    fun learnedPhrasesEmpty() = captureMultiDevice("settings_learned_phrases_empty", interact = { part(R.string.phrases_part) }, body = page(nothing))

    @Test
    fun learnedWordsUnread() = captureMultiDevice("settings_learned_words_unread", body = page(Result.failure(IllegalStateException())))

    @Test
    fun learnedWordsLoading() = captureMultiDevice("settings_learned_words_loading", held = true, body = page(null))

    // The cross forgets the word at once, the phrases that hold it with it
    @Test
    fun forgetAWord() {
        draw(plain = false, dark = false, held = false, body = page(Result.success(learned)))
        compose.onNodeWithText("Tizi").assertExists()
        compose.onAllNodesWithContentDescription(compose.activity.getString(R.string.forget))[0].performClick()
        settle(false)
        compose.onNodeWithText("Tizi").assertDoesNotExist()
        compose.onNodeWithText("azul").assertExists()
    }

    private val apps = listOf(
        Triple("org.example.bank", "Bank", null), Triple("org.example.notes", "Notes", null),
        Triple("org.example.long", "An application with a very long name indeed", null), Triple("org.example.mail", "Mail", null),
    )

    private fun neverLearn(name: String, held: Boolean = false, getPackages: () -> List<Triple<String, String, Drawable?>>) {
        val prefs = compose.activity.prefs()
        prefs.edit(commit = true) { putStringSet(Settings.PREF_NEVER_LEARN_APPS, setOf("org.example.mail")) }
        try {
            captureMultiDevice(name, held = held, interact = { if (!held) waitForApps() }) { NeverLearnScreen({}) { getPackages() } }
        } finally {
            prefs.edit(commit = true) { remove(Settings.PREF_NEVER_LEARN_APPS) }
        }
    }

    // the list is read on the IO dispatcher, out of Compose's idle clock
    private fun waitForApps() = compose.waitUntil(5000) {
        compose.onAllNodes(hasText("Mail") or hasText(compose.activity.getString(R.string.never_learn_apps_empty))).fetchSemanticsNodes().isNotEmpty()
    }

    @Test
    fun neverLearnApps() = neverLearn("settings_never_learn") { apps }

    @Test
    fun neverLearnAppsEmpty() = neverLearn("settings_never_learn_empty") { emptyList() }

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
                        state = "Chosen", summary = "", done = true, required = true, onClick = {}),
                    SetupTile(id = "leftHanded", name = "Left-handed", title = "Left-handed", icon = AppIcons.FrontHand,
                        state = "Off", summary = "", done = true, required = false, onClick = {})
                ),
                reopened = true,
                onStart = { _: Offset -> }
            )
        }
    }
}

// Point 56: DebugScreen as it is after upstream's f631650, "Dump dictionary" and its per-dictionary rows replaced by one
// row "Export dictionary" where PREF_EXPORT_DICTIONARY sits in the item list:
// https://raw.githubusercontent.com/HeliBorg/HeliBoard/f631650d7b12072ca9a9331e4d5c1e6b17155a67/app/src/main/java/helium314/keyboard/settings/screens/DebugScreen.kt#DebugScreen
// Our page, sections of one SettingsPage:
// https://raw.githubusercontent.com/213YaZ786/Keyboard/main/app/src/main/java/helium314/keyboard/settings/screens/DebugScreen.kt#DebugScreen
// createDebugSettings is private to DebugScreen.kt: its rows are mirrored here with the same keys and string resources.
// not ported: the restart on back (needsRestart) (point 56, the draft shows the page only), the file picker and
// dictionary dialog of the export (point 56, the row only).
@Composable
private fun DraftDebugExport() {
    val ctx = LocalContext.current
    val settings = listOf(
        Setting(ctx, DebugSettings.PREF_SHOW_DEBUG_SETTINGS, R.string.prefs_show_debug_settings) { setting ->
            val prefs = LocalContext.current.prefs()
            SwitchPreference(setting, false)
            { if (!it) prefs.edit { putBoolean(DebugSettings.PREF_DEBUG_MODE, false) } }
        },
        Setting(ctx, DebugSettings.PREF_DEBUG_MODE, R.string.prefs_debug_mode) { setting ->
            val prefs = LocalContext.current.prefs()
            SwitchPreference(
                name = setting.title,
                key = setting.key,
                description = stringResource(R.string.version_text, BuildConfig.VERSION_NAME),
                default = Defaults.PREF_DEBUG_MODE,
            ) {
                if (!it) prefs.edit { putBoolean(DebugSettings.PREF_SHOW_SUGGESTION_INFOS, false) }
            }
        },
        Setting(ctx, DebugSettings.PREF_SHOW_SUGGESTION_INFOS, R.string.prefs_show_suggestion_infos) {
            SwitchPreference(it, Defaults.PREF_SHOW_SUGGESTION_INFOS) { KeyboardSwitcher.getInstance().setThemeNeedsReload() }
        },
        Setting(ctx, DebugSettings.PREF_FORCE_NON_DISTINCT_MULTITOUCH, R.string.prefs_force_non_distinct_multitouch) {
            SwitchPreference(it, Defaults.PREF_FORCE_NON_DISTINCT_MULTITOUCH)
        },
        Setting(ctx, DebugSettings.PREF_SLIDING_KEY_INPUT_PREVIEW, R.string.sliding_key_input_preview, R.string.sliding_key_input_preview_summary) { def ->
            SwitchPreference(def, Defaults.PREF_SLIDING_KEY_INPUT_PREVIEW)
        },
        Setting(ctx, DebugSettings.PREF_EXPORT_DICTIONARY, R.string.prefs_export_dynamic_dicts) { setting -> Preference(setting.title, {}) },
    )
    val items = listOfNotNull(
        if (!BuildConfig.DEBUG) DebugSettings.PREF_SHOW_DEBUG_SETTINGS else null,
        DebugSettings.PREF_DEBUG_MODE,
        DebugSettings.PREF_SHOW_SUGGESTION_INFOS,
        DebugSettings.PREF_FORCE_NON_DISTINCT_MULTITOUCH,
        DebugSettings.PREF_SLIDING_KEY_INPUT_PREVIEW,
        DebugSettings.PREF_EXPORT_DICTIONARY,
    )
    SearchSettingsScreen(onClickBack = {}, title = stringResource(R.string.debug_settings_title), settings = emptyList()) {
        SettingsPage {
            SettingsSections(items) { item -> settings.first { it.key == item }.Preference() }
        }
    }
}

// Point 53: AdvancedSettingsScreen's list as it is today (AdvancedScreen.kt), its rows from createAdvancedSettings, plus the
// row "backspace_sticky" (default true, as KEY_BACKSPACE_STICKY_ENABLED) right after PREF_DELETE_SWIPE_WORDS:
// https://raw.githubusercontent.com/m-froehlich/adaptkey/main/app/src/main/kotlin/de/froehlichmedia/adaptkey/settings/SettingsStore.kt#KEY_BACKSPACE_STICKY_ENABLED
// Our page:
// https://raw.githubusercontent.com/213YaZ786/Keyboard/main/app/src/main/java/helium314/keyboard/settings/screens/AdvancedScreen.kt#AdvancedSettingsScreen
// The strings are literal here (the row's resources do not exist yet); a Setting needs a string resource, so the row
// is a SwitchPreference with its text.
@Composable
private fun DraftAdvancedSticky() {
    val ctx = LocalContext.current
    val prefs = ctx.prefs()
    val settings = createAdvancedSettings(ctx)
    val items = listOf(
        Settings.PREF_ALWAYS_INCOGNITO_MODE,
        Settings.PREF_KEY_LONGPRESS_TIMEOUT,
        Settings.PREF_SPACE_HORIZONTAL_SWIPE,
        Settings.PREF_SPACE_VERTICAL_SWIPE,
        if (Settings.readHorizontalSpaceSwipe(prefs) == KeyboardActionListener.SwipeAction.SWITCH_LANGUAGE
            || Settings.readVerticalSpaceSwipe(prefs) == KeyboardActionListener.SwipeAction.SWITCH_LANGUAGE)
            Settings.PREF_LANGUAGE_SWIPE_DISTANCE else null,
        if (Settings.readVerticalSpaceSwipe(prefs) == KeyboardActionListener.SwipeAction.TOUCHPAD_MODE)
            Settings.PREF_TOUCHPAD_SENSITIVITY else null,
        if (Settings.readVerticalSpaceSwipe(prefs) == KeyboardActionListener.SwipeAction.TOUCHPAD_MODE)
            Settings.PREF_TOUCHPAD_EDGE_SCROLL else null,
        Settings.PREF_DELETE_SWIPE,
        if (prefs.getBoolean(Settings.PREF_DELETE_SWIPE, Defaults.PREF_DELETE_SWIPE)) Settings.PREF_DELETE_SWIPE_WORDS else null,
        "backspace_sticky",
        Settings.PREF_SPACE_TO_CHANGE_LANG,
        Settings.PREFS_LONG_PRESS_SYMBOLS_FOR_NUMPAD,
        Settings.PREF_ENABLE_EMOJI_ALT_PHYSICAL_KEY,
        Settings.PREF_SHOW_SETUP_WIZARD_ICON,
        Settings.PREF_ABC_AFTER_SYMBOL_SPACE,
        Settings.PREF_ABC_AFTER_NUMPAD_SPACE,
        Settings.PREF_ABC_AFTER_EMOJI,
        Settings.PREF_ABC_AFTER_CLIP,
        Settings.PREF_CUSTOM_CURRENCY_KEY,
        Settings.PREF_MORE_POPUP_KEYS,
        Settings.PREF_TIMESTAMP_FORMAT,
        if (KeyboardNetwork.enabled(ctx)) Settings.PREF_UPDATE_MODE else null,
        if (KeyboardNetwork.enabled(ctx)) SettingsWithoutKey.UPDATE_SOURCE else null,
        SettingsWithoutKey.BACKUP_RESTORE,
        if (BuildConfig.DEBUG || prefs.getBoolean(DebugSettings.PREF_SHOW_DEBUG_SETTINGS, Defaults.PREF_SHOW_DEBUG_SETTINGS))
            SettingsWithoutKey.DEBUG_SETTINGS else null,
        R.string.settings_category_experimental,
        Settings.PREF_EMOJI_MAX_SDK,
        Settings.PREF_URL_DETECTION,
        Settings.PREF_ENABLE_HARDWARE_KEYBOARD,
        if (UserLibrary.allowsUserLibrary(BuildConfig.BUILD_TYPE)) SettingsWithoutKey.LOAD_GESTURE_LIB else null
    )
    SearchSettingsScreen(onClickBack = {}, title = stringResource(R.string.settings_screen_advanced), settings = emptyList()) {
        SettingsPage {
            SettingsSections(items) { item ->
                if (item == "backspace_sticky")
                    SwitchPreference(
                        name = "Sticky Backspace",
                        key = "backspace_sticky",
                        description = "A quick re-tap right after Backspace stays Backspace, even on a neighbouring key",
                        default = true,
                    )
                else settings.firstOrNull { it.key == item }?.Preference() ?: SettingsActivity.settingsContainer[item]?.Preference()
            }
        }
    }
}

// The draft of point 26: each setting a tile, an icon, a short label and under it its state (QSTileViewImpl's label and
// secondaryLabel, https://android.googlesource.com/platform/frameworks/base/+/refs/heads/main/packages/SystemUI/src/com/android/systemui/qs/tileimpl/QSTileViewImpl.kt),
// the sections of the kit's SettingsTiles.kt in FloatingFrame as Dialer's Settings lays them out: folded on a phone, list
// and detail from 600 dp (Material's medium width class). The states are the app's defaults (Defaults.kt).
// Taken from QSTileViewImpl (a tile's label and secondaryLabel):
// https://android.googlesource.com/platform/frameworks/base/+/refs/heads/main/packages/SystemUI/src/com/android/systemui/qs/tileimpl/QSTileViewImpl.kt
@Composable
private fun DraftSettingsTiles() = DraftTiles(open = "keyboard", touch = false)

// Points 52 and 54: DraftSettingsTiles with the two new tiles, [open] the section shown first. A private composable
// per state as ForYouScreenTopicSelection and ForYouScreenPopulatedAndLoading:
// https://raw.githubusercontent.com/android/nowinandroid/main/feature/foryou/impl/src/test/kotlin/com/google/samples/apps/nowinandroid/feature/foryou/impl/ForYouScreenScreenshotTests.kt#ForYouScreenScreenshotTests
@Composable
private fun DraftTiles(open: String, touch: Boolean) {
    val sections = listOf(
        SettingsSection("keyboard", stringResource(R.string.section_keyboard), AppIcons.Keyboard),
        SettingsSection("typing", stringResource(R.string.section_typing), AppIcons.Spellcheck),
        SettingsSection("voice", stringResource(R.string.section_voice), AppIcons.Mic),
        SettingsSection("more", stringResource(R.string.section_more), AppIcons.Tune)
    )
    val tiles = mapOf(
        "keyboard" to listOf<SettingsTile>(
            SettingsActionTile("languages", stringResource(R.string.tile_languages), stringResource(R.string.language_and_layouts_title), AppIcons.Language,
                value = "English", summary = stringResource(R.string.tile_languages_summary), onClick = {}),
            SettingsActionTile("replacement", stringResource(R.string.tile_replacement), stringResource(R.string.main_text_replacement), AppIcons.FindReplace,
                value = "", summary = stringResource(R.string.tile_replacement_summary), onClick = {}),
            SettingsActionTile("appearance", stringResource(R.string.tile_appearance), stringResource(R.string.settings_screen_appearance), AppIcons.Palette,
                value = stringResource(R.string.style_name_Glass), summary = stringResource(R.string.tile_appearance_summary), onClick = {}),
            SettingsSwitchTile("left_handed", stringResource(R.string.tile_left_handed), stringResource(R.string.tile_left_handed), AppIcons.FrontHand,
                summary = stringResource(R.string.tile_left_handed_summary), checked = false, onChange = {})
        ) + (if (!touch) emptyList() else listOf(
            SettingsSwitchTile("sparkle", stringResource(R.string.tile_sparkle), stringResource(R.string.main_sparkle), AppIcons.AutoAwesome,
                summary = stringResource(R.string.tile_sparkle_summary), checked = Defaults.PREF_KEY_SPARKLE, onChange = {})
        )),
        "typing" to listOf<SettingsTile>(
            SettingsSwitchTile("auto_cap", stringResource(R.string.tile_capitals), stringResource(R.string.auto_cap), AppIcons.MatchCase,
                summary = stringResource(R.string.tile_capitals_summary), checked = Defaults.PREF_AUTO_CAP, onChange = {}),
            SettingsSwitchTile("autocorrect", stringResource(R.string.tile_autocorrect), stringResource(R.string.autocorrect), AppIcons.Spellcheck,
                summary = stringResource(R.string.tile_autocorrect_summary), checked = Defaults.PREF_AUTO_CORRECTION, onChange = {}),
            SettingsSwitchTile("spell_check", stringResource(R.string.tile_spell_check), stringResource(R.string.main_spell_check), AppIcons.FactCheck,
                summary = stringResource(R.string.tile_spell_check_summary), checked = Defaults.PREF_SPELLCHECK_SUGGEST, onChange = {}),
            SettingsSwitchTile("predictions", stringResource(R.string.tile_next_word), stringResource(R.string.main_predictions), AppIcons.Lightbulb,
                summary = stringResource(R.string.tile_next_word_summary), checked = Defaults.PREF_BIGRAM_PREDICTIONS, onChange = {}),
            SettingsSwitchTile("smart_punctuation", stringResource(R.string.tile_punctuation), stringResource(R.string.main_smart_punctuation), AppIcons.SpaceBar,
                summary = stringResource(R.string.tile_punctuation_summary), checked = Defaults.PREF_AUTOSPACE_AFTER_PUNCTUATION, onChange = {}),
            SettingsSwitchTile("period_shortcut", stringResource(R.string.tile_double_space), stringResource(R.string.main_period_shortcut), AppIcons.KeyboardDoubleArrowRight,
                summary = stringResource(R.string.tile_double_space_summary), checked = Defaults.PREF_KEY_USE_DOUBLE_SPACE_PERIOD, onChange = {}),
            SettingsSwitchTile("glide", stringResource(R.string.tile_glide), stringResource(R.string.main_glide_typing), AppIcons.Gesture,
                summary = stringResource(R.string.tile_glide_summary), checked = Defaults.PREF_GESTURE_INPUT, onChange = {}),
            *(if (!touch) emptyArray() else arrayOf<SettingsTile>(
                SettingsSwitchTile("touch_learning", stringResource(R.string.tile_tap_zones), stringResource(R.string.tile_tap_zones), AppIcons.TouchApp,
                    summary = stringResource(R.string.tile_tap_zones_summary), checked = Defaults.PREF_TOUCH_LEARNING, onChange = {})
            )),
            SettingsSwitchTile("key_preview", stringResource(R.string.tile_key_preview), stringResource(R.string.main_key_preview), AppIcons.Visibility,
                summary = stringResource(R.string.tile_key_preview_summary), checked = Defaults.PREF_POPUP_ON, onChange = {})
        ),
        "voice" to listOf<SettingsTile>(
            SettingsActionTile("dictation", stringResource(R.string.tile_dictation), stringResource(R.string.main_dictation), AppIcons.Mic,
                value = stringResource(R.string.tile_value_on), summary = stringResource(R.string.tile_dictation_summary), onClick = {}),
            SettingsSwitchTile("vibration", stringResource(R.string.tile_vibration), stringResource(R.string.main_vibration), AppIcons.Vibration,
                summary = stringResource(R.string.tile_vibration_summary), checked = Defaults.PREF_VIBRATE_ON, onChange = {}),
            SettingsSwitchTile("sound", stringResource(R.string.tile_sound), stringResource(R.string.main_sound), AppIcons.VolumeUp,
                summary = stringResource(R.string.tile_sound_summary), checked = Defaults.PREF_SOUND_ON, onChange = {})
        ),
        "more" to listOf<SettingsTile>(
            SettingsSwitchTile("network", stringResource(R.string.tile_network), stringResource(R.string.network_title), AppIcons.Public,
                summary = stringResource(R.string.tile_network_summary), checked = Defaults.PREF_NETWORK, onChange = {}),
            SettingsActionTile("more_settings", stringResource(R.string.tile_more_settings), stringResource(R.string.settings_screen_more), AppIcons.Tune,
                value = "", summary = stringResource(R.string.tile_more_settings_summary), onClick = {})
        )
    )
    var openId by remember { mutableStateOf<String?>(open) }
    var sectionId by remember { mutableStateOf(open) }
    // The page's own search shell (back, title, search over every setting) around the tiles
    SearchSettingsScreen(onClickBack = {}, title = stringResource(R.string.settings), settings = emptyList()) {
        val padding = LocalFloatingPadding.current
        val compactScroll = LocalPageScroll.current ?: rememberScrollState()
        val detailScroll = remember(sectionId) { ScrollState(0) }
        BoxWithConstraints(Modifier.fillMaxSize()) {
            val wide = maxWidth >= 600.dp
            if (wide) {
                val section = sections.first { it.id == sectionId }
                SettingsListDetail(
                    padding = PaddingValues(top = (padding.calculateTopPadding() - 8.dp).coerceAtLeast(0.dp)),
                    sections = sections,
                    section = section,
                    onSection = { sectionId = it.id },
                    detailScroll = detailScroll,
                    detail = { SettingsTileGrid(tiles.getValue(section.id)) }
                )
            } else {
                Column(Modifier.fillMaxSize().verticalScroll(compactScroll)) {
                    SettingsHeaderSpacer(padding)
                    Spacer(Modifier.height(16.dp))
                    SettingsFoldedSections(
                        sections,
                        open = sections.firstOrNull { it.id == openId },
                        onOpen = { openId = it?.id },
                        padding = padding
                    ) { which -> SettingsTileGrid(tiles.getValue(which.id)) }
                    Spacer(Modifier.height(24.dp))
                    Spacer(Modifier.windowInsetsBottomHeight(WindowInsets.navigationBars))
                }
            }
        }
    }
}

