// SPDX-License-Identifier: GPL-3.0-only
package helium314.keyboard.screenshot

import android.text.InputType
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import androidx.core.view.allViews
import androidx.core.view.children
import android.widget.TextView
import helium314.keyboard.keyboard.clipboard.ClipPopup
import helium314.keyboard.keyboard.clipboard.ClipboardAdapter
import helium314.keyboard.keyboard.clipboard.ClipboardHistoryRecyclerView
import helium314.keyboard.keyboard.clipboard.ClipboardHistoryView
import helium314.keyboard.latin.settings.createPrefKeyForBooleanSettings
import helium314.keyboard.latin.settings.findIndexOfDefaultSetting
import android.view.inputmethod.EditorInfo
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.edit
import androidx.test.ext.junit.runners.AndroidJUnit4
import helium314.keyboard.ShadowBinaryDictionaryUtils
import helium314.keyboard.ShadowInputMethodService
import helium314.keyboard.keyboard.KeyboardSwitcher
import helium314.keyboard.keyboard.internal.KeyboardIconsSet
import helium314.keyboard.keyboard.internal.keyboard_parser.floris.KeyCode
import helium314.keyboard.latin.LatinIME
import helium314.keyboard.latin.R
import helium314.keyboard.latin.SuggestedWords
import helium314.keyboard.latin.SuggestedWords.SuggestedWordInfo
import helium314.keyboard.latin.database.ClipboardDao
import helium314.keyboard.latin.dictation.DictationErrorView
import helium314.keyboard.latin.dictation.SensorUse
import helium314.keyboard.latin.dictation.SensorUseDialog
import helium314.keyboard.latin.dictionary.Dictionary
import helium314.keyboard.latin.settings.Settings
import helium314.keyboard.latin.personalization.Phrase
import helium314.keyboard.latin.suggestions.SuggestionStripView
import helium314.keyboard.latin.utils.ResourceUtils
import helium314.keyboard.latin.utils.ToolbarKey
import helium314.keyboard.latin.utils.prefs
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.After
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.shadows.ShadowLooper

/**
 * The keyboard itself, as LatinIME makes it at each showing: the letters, the symbols, a long press panel, the
 * suggestion bar with words, a number, a phone, a password and a URL field, the emoji page, the clipboard page (empty and
 * with three clips), the toolbar expanded and the pop-ups about the microphone, in every variant of ScreenshotBase (with Glass effects off, the Material style). The input
 * service and the touches are HeliBoard's InputTest's (setupService with its shadows, onCreateInputView then
 * reloadMainKeyboard, a MotionEvent sent to the main keyboard view, the delayed tasks run for a long press):
 * https://github.com/HeliBorg/HeliBoard/blob/main/app/src/test/java/helium314/keyboard/InputTest.kt#InputTest
 * The input view is set in the picture's frame as a View in Compose (AndroidView, at the bottom of the window as the
 * input method's window lays it):
 * https://developer.android.com/develop/ui/compose/migrate/interoperability-apis/views-in-compose
 * Each picture takes the whole screen with its windows (the long press panel lies in the window's content, beside the
 * keyboard view). The suggestions are fixed words, laid as InputLogicTest lays its own (SuggestedWords of
 * SuggestedWordInfo): no dictionary is read on the JVM (no native library). A field's type is set as InputLogicTest's
 * setText does (an EditorInfo, then onStartInput and onStartInputView on the service's handler):
 * https://github.com/HeliBorg/HeliBoard/blob/106386356f0ff5b13ab6617bca4d1cea4d9513e6/app/src/test/java/helium314/keyboard/latin/InputLogicTest.kt
 * not ported: InputTest's tests of typing (pressShift, keyInput, holdShift, slidingInput, endCapsLockWithShift,
 * slidingInputFromCapsLock: InputTest keeps them) and its logging set up (ShadowLog: no log is read here).
 */
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [36], shadows = [
    ShadowInputMethodService::class,
    ShadowLooper::class,
    ShadowBinaryDictionaryUtils::class,
])
class KeyboardScreenshotTest : ScreenshotBase() {

    private lateinit var latinIME: LatinIME
    private val keyboardSwitcher get() = KeyboardSwitcher.getInstance()
    private var inputView: View? = null

    @Before
    fun ime() {
        latinIME = Robolectric.setupService(LatinIME::class.java)
        ShadowInputMethodService.reset()
    }

    // Settings is a singleton: a plain field again, so no test inherits another's field flags (no-learning, password);
    // InputTest's setup, the field started as its setInputType does
    // https://raw.githubusercontent.com/HeliBorg/HeliBoard/106386356f0ff5b13ab6617bca4d1cea4d9513e6/app/src/test/java/helium314/keyboard/InputTest.kt#InputTest
    @After
    fun plainField() {
        closeInputView()
        leaveClipboardPage()
        latinIME.prefs().edit(commit = true) { written.forEach { remove(it) } }
        written.clear()
        Settings.getInstance().loadSettings(latinIME)
        startField(InputType.TYPE_CLASS_TEXT)
    }

    // A clip's menu left open keeps the list's blur (View.setRenderEffect) on views the sandbox keeps, and every later picture's
    // configuration change draws it again (SettingsScreenshotTest hung for an hour): the menus closed, the blur off and the
    // clipboard page left, as the switcher leaves it for the letters (KeyboardSwitcher's stopClipboardHistory calls)
    // https://raw.githubusercontent.com/LineageOS/android_frameworks_base/lineage-23.0/core/java/android/view/View.java#setRenderEffect
    // Before it, LatinIME's own close path, so no later picture's redraw runs forever: dictation ended (the mic's pulsing stop),
    // the strip's more-suggestions panel shut, the main keyboard view closing (held key, its timers, previews and panels)
    // https://raw.githubusercontent.com/HeliBorg/HeliBoard/106386356f0ff5b13ab6617bca4d1cea4d9513e6/app/src/main/java/helium314/keyboard/latin/LatinIME.java#onFinishInputViewInternal
    // https://raw.githubusercontent.com/HeliBorg/HeliBoard/106386356f0ff5b13ab6617bca4d1cea4d9513e6/app/src/main/java/helium314/keyboard/latin/suggestions/SuggestionStripView.kt#dismissMoreSuggestionsPanel
    // https://raw.githubusercontent.com/HeliBorg/HeliBoard/106386356f0ff5b13ab6617bca4d1cea4d9513e6/app/src/main/java/helium314/keyboard/keyboard/MainKeyboardView.java#closing
    private fun closeInputView() {
        latinIME.setDictating(false)
        inputView?.findViewById<SuggestionStripView>(R.id.suggestion_strip_view)?.dismissMoreSuggestionsPanel()
        keyboardSwitcher.mainKeyboardView?.closing()
    }

    private fun leaveClipboardPage() {
        val root = inputView as? ViewGroup ?: return
        root.allViews.filterIsInstance<ClipPopup>().toList().forEach { it.close() }
        root.allViews.filterIsInstance<ClipboardHistoryRecyclerView>().forEach { it.setRenderEffect(null) }
        root.allViews.filterIsInstance<ClipboardHistoryView>().toList().forEach { it.stopClipboardHistory(); it.visibility = View.GONE }
        inputView = null
    }

    // The switches a test turned on, put back after it, the settings read again so the view made next sees them; the
    // setting written and loaded as InputTest's setup does
    // https://raw.githubusercontent.com/HeliBorg/HeliBoard/106386356f0ff5b13ab6617bca4d1cea4d9513e6/app/src/test/java/helium314/keyboard/InputTest.kt#InputTest
    private val written = mutableListOf<String>()
    // https://raw.githubusercontent.com/HeliBorg/HeliBoard/106386356f0ff5b13ab6617bca4d1cea4d9513e6/app/src/test/java/helium314/keyboard/InputTest.kt#InputTest
    private fun setIntPref(key: String, value: Int) {
        written.add(key)
        latinIME.prefs().edit(commit = true) { putInt(key, value) }
        Settings.getInstance().loadSettings(latinIME)
    }

    private fun setPref(key: String) {
        written.add(key)
        latinIME.prefs().edit(commit = true) { putBoolean(key, true) }
        Settings.getInstance().loadSettings(latinIME)
    }

    @Test
    fun letters() = captureMultiDevice("keyboard_letters", window = true) { Keyboard() }

    @Test
    fun symbols() = captureMultiDevice("keyboard_symbols", window = true, interact = {
        touchKey(KeyCode.SYMBOL_ALPHA, MotionEvent.ACTION_DOWN)
        touchKey(KeyCode.SYMBOL_ALPHA, MotionEvent.ACTION_UP)
    }) { Keyboard() }

    // The long press on "e": its accented letters in the panel over the rows.
    @Test
    fun longPress() = captureMultiDevice("keyboard_long_press", window = true, interact = {
        touchKey('e'.code, MotionEvent.ACTION_DOWN)
        ShadowLooper.runUiThreadTasksIncludingDelayedTasks() // as InputTest's holdShift: the long press timer fires
    }) { Keyboard() }

    // A word being typed: the typed word, the correction and a completion in the bar's three slots. The typed word as
    // Suggest.kt makes it when no dictionary knows it (DICTIONARY_USER_TYPED: Keyboard's word in quotes), the others from
    // the main dictionary as SaveGestureDataTest's suggestion (a PhonyDictionary of its type).
    @Test
    fun suggestions() = captureMultiDevice("keyboard_suggestions", window = true, interact = {
        val typed = SuggestedWordInfo("helo", "", SuggestedWordInfo.MAX_SCORE, SuggestedWordInfo.KIND_TYPED,
            Dictionary.DICTIONARY_USER_TYPED, SuggestedWordInfo.NOT_AN_INDEX, SuggestedWordInfo.NOT_A_CONFIDENCE)
        val main = Dictionary.PhonyDictionary(Dictionary.TYPE_MAIN)
        val words = SuggestedWords(
            arrayListOf(typed, SuggestedWordInfo("hello", "", 0, SuggestedWordInfo.KIND_CORRECTION, main, 0, 0),
                SuggestedWordInfo("help", "", 0, SuggestedWordInfo.KIND_COMPLETION, main, 0, 0)),
            null, typed, false, true, false, SuggestedWords.INPUT_STYLE_TYPING, 0
        )
        inputView!!.findViewById<SuggestionStripView>(R.id.suggestion_strip_view).setSuggestions(words, false)
    }) { Keyboard() }

    // Point 73: the next word, then the user's usual phrase over the two other places, as HeliBoard's strip lays its words
    // https://raw.githubusercontent.com/HeliBorg/HeliBoard/0c60dff/app/src/main/java/helium314/keyboard/latin/suggestions/SuggestionStripLayoutHelper.java
    private fun phraseWords(phrase: String?): SuggestedWords {
        val main = Dictionary.PhonyDictionary(Dictionary.TYPE_MAIN)
        val infos = (listOf("you", "the", "a") + listOfNotNull(phrase)).map { SuggestedWordInfo(it, "", 0, SuggestedWordInfo.KIND_PREDICTION, main, 0, 0) }
        val words = SuggestedWords(ArrayList(infos.take(3)), null, null, false, false, false, SuggestedWords.INPUT_STYLE_PREDICTION, 0)
        if (phrase != null) words.mPhraseInfo = infos.last().apply { mPhrase = Phrase(listOf("call"), phrase.split(" "), 3, 1) }
        return words
    }

    private val strip get() = inputView!!.findViewById<SuggestionStripView>(R.id.suggestion_strip_view)

    // https://github.com/HeliBorg/HeliBoard/blob/main/app/src/test/java/helium314/keyboard/InputTest.kt#InputTest
    @Test
    fun phrase() = captureMultiDevice("keyboard_phrase", window = true, interact = {
        strip.setSuggestions(phraseWords("you back tonight"), false)
    }) { Keyboard() }

    // The words shown, each with its width, from the bar laid out in the window
    // https://raw.githubusercontent.com/HeliBorg/HeliBoard/0c60dff/app/src/main/java/helium314/keyboard/latin/suggestions/SuggestionStripLayoutHelper.java
    private fun shownWords(phrase: String?): List<Pair<String, Int>> {
        strip.setSuggestions(phraseWords(phrase), false)
        settle(false)
        return strip.allViews.filterIsInstance<TextView>()
            .filter { it.isShown && it.width > 0 && it.tag != null && it.text.isNotEmpty() }.map { it.text.toString() to it.width }.toList()
    }

    // https://raw.githubusercontent.com/HeliBorg/HeliBoard/0c60dff/app/src/main/java/helium314/keyboard/latin/suggestions/SuggestionStripLayoutHelper.java
    @Test
    fun phraseTakesTwoPlacesAndDropsItsLastWords() {
        RuntimeEnvironment.setQualifiers("w411dp-h914dp-420dpi")
        draw(plain = false, dark = false, held = false) { Keyboard() }
        val plain = shownWords(null)
        assertEquals(listOf("the", "you", "a"), plain.map { it.first }) // the best word in the middle, as before the phrases
        val short = shownWords("you back")
        assertEquals(listOf("you", "you back"), short.map { it.first })
        assertEquals(2f, short[1].second.toFloat() / short[0].second, 0.1f)
        assertEquals(plain[0].second.toFloat(), short[0].second.toFloat(), 2f)
        // too long for two places: its last words go, never its size
        val long = shownWords("wonderful evening everyone tomorrow afternoon").last().first
        assertTrue(long, "wonderful evening everyone tomorrow afternoon".startsWith(long) && long.split(" ").size in 2..4)
        // two words that do not fit: the bar as without a phrase
        assertEquals(plain, shownWords("internationalisation counterrevolutionaries"))
    }

    // A number, a phone, a password and a URL field: the layout and the bar LatinIME makes for each type, the field started
    // as InputLogicTest's setInputType does
    // https://raw.githubusercontent.com/HeliBorg/HeliBoard/106386356f0ff5b13ab6617bca4d1cea4d9513e6/app/src/test/java/helium314/keyboard/InputTest.kt#InputTest
    @Test
    fun number() = captureMultiDevice("keyboard_number", window = true,
        interact = { startField(InputType.TYPE_CLASS_NUMBER) }) { Keyboard() }

    // https://raw.githubusercontent.com/HeliBorg/HeliBoard/106386356f0ff5b13ab6617bca4d1cea4d9513e6/app/src/test/java/helium314/keyboard/InputTest.kt#InputTest
    @Test
    fun phone() = captureMultiDevice("keyboard_phone", window = true,
        interact = { startField(InputType.TYPE_CLASS_PHONE) }) { Keyboard() }

    // https://raw.githubusercontent.com/HeliBorg/HeliBoard/106386356f0ff5b13ab6617bca4d1cea4d9513e6/app/src/test/java/helium314/keyboard/InputTest.kt#InputTest
    @Test
    fun password() = captureMultiDevice("keyboard_password", window = true, interact = {
        startField(InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD)
    }) { Keyboard() }

    // Keyboard: a field asking for no personalised learning (FlorisBoard's incognito: the field's flagNoPersonalizedLearning):
    // the bar as the letters page's, the incognito mark behind the keys
    // https://github.com/florisboard/florisboard/blob/d92cf48825ef2d751c751b7f1838af9f87603ffb/app/src/main/kotlin/dev/patrickgold/florisboard/ime/text/TextInputLayout.kt#TextInputLayout
    @Test
    fun incognito() = captureMultiDevice("keyboard_incognito", window = true, interact = {
        startField(InputType.TYPE_CLASS_TEXT, EditorInfo.IME_FLAG_NO_PERSONALIZED_LEARNING)
    }) { Keyboard() }

    // The mark behind the keys: hidden in a password field, shown with the no-learning flag, hidden again on the emoji page
    // https://github.com/florisboard/florisboard/blob/d92cf48825ef2d751c751b7f1838af9f87603ffb/app/src/main/kotlin/dev/patrickgold/florisboard/ime/text/TextInputLayout.kt#TextInputLayout
    @Test
    fun incognitoMarkByField() {
        val view = makeInputView()
        val mark = view.findViewById<View>(R.id.incognito_mark)
        startField(InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD)
        assertEquals(View.GONE, mark.visibility)
        startField(InputType.TYPE_CLASS_TEXT, EditorInfo.IME_FLAG_NO_PERSONALIZED_LEARNING)
        assertEquals(View.VISIBLE, mark.visibility)
        keyboardSwitcher.setEmojiKeyboard()
        assertEquals(View.GONE, mark.visibility)
    }

    // https://raw.githubusercontent.com/HeliBorg/HeliBoard/106386356f0ff5b13ab6617bca4d1cea4d9513e6/app/src/test/java/helium314/keyboard/InputTest.kt#InputTest
    @Test
    fun url() = captureMultiDevice("keyboard_url", window = true, interact = {
        startField(InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_URI)
    }) { Keyboard() }

    // The emoji page, opened by the emoji key of the bottom row as InputTest's touchKey opens the symbols page
    // https://raw.githubusercontent.com/HeliBorg/HeliBoard/106386356f0ff5b13ab6617bca4d1cea4d9513e6/app/src/test/java/helium314/keyboard/InputTest.kt#InputTest
    @Test
    fun emoji() = captureMultiDevice("keyboard_emoji", window = true, interact = {
        touchKey(KeyCode.EMOJI, MotionEvent.ACTION_DOWN)
        touchKey(KeyCode.EMOJI, MotionEvent.ACTION_UP)
    }) { Keyboard() }

    // The clipboard page, history switched on for the test (off by default) and put back after it
    // https://raw.githubusercontent.com/HeliBorg/HeliBoard/106386356f0ff5b13ab6617bca4d1cea4d9513e6/app/src/test/java/helium314/keyboard/InputTest.kt#InputTest
    @Test
    fun clipboardEmpty() = withClipboardHistory {
        captureMultiDevice("keyboard_clipboard_empty", window = true, interact = {
            ClipboardDao.getInstance(latinIME)!!.clear()
            startField(InputType.TYPE_CLASS_TEXT)
            keyboardSwitcher.setClipboardKeyboard()
        }) { Keyboard() }
    }

    // A short text (pinned), a long one and a sensitive one; the sensitive clip goes after 20 s, so the clips are added
    // again before each picture
    // https://raw.githubusercontent.com/HeliBorg/HeliBoard/106386356f0ff5b13ab6617bca4d1cea4d9513e6/app/src/test/java/helium314/keyboard/InputTest.kt#InputTest
    @Test
    fun clipboard() = withClipboardHistory {
        captureMultiDevice("keyboard_clipboard", window = true, interact = {
            val dao = ClipboardDao.getInstance(latinIME)!!
            dao.clear()
            val now = System.currentTimeMillis()
            dao.addClip(now - 3, true, "See you at 8")
            dao.addClip(now - 2, false, "The meeting is moved to Thursday afternoon, in the large room on the second floor, " +
                "with the whole team and the people from the other office.")
            dao.addClip(now - 1, false, "4417 1234 5678 9113", sensitive = true)
            startField(InputType.TYPE_CLASS_TEXT)
            keyboardSwitcher.setClipboardKeyboard()
        }) { Keyboard() }
    }

    // Point 49: the page with the history off, as FlorisBoard's HistoryDisabledView: the primary clip as one card, a line and a
    // button under it; the real path, the clip set as the system's primary clip, the history off (its default)
    // https://raw.githubusercontent.com/florisboard/florisboard/d92cf48825ef2d751c751b7f1838af9f87603ffb/app/src/main/kotlin/dev/patrickgold/florisboard/ime/clipboard/ClipboardInputLayout.kt#HistoryDisabledView
    @Test
    fun clipboardHistoryOff() = withPrimaryClip {
        captureMultiDevice("keyboard_clipboard_off", window = true, interact = {
            openHistoryOffPage(withClip = true)
        }) { Keyboard() }
    }

    @Test
    fun clipboardHistoryOffEmpty() = withPrimaryClip {
        captureMultiDevice("keyboard_clipboard_off_empty", window = true, interact = {
            openHistoryOffPage(withClip = false)
        }) { Keyboard() }
    }

    // Point 57, draft: the page given back the system's direction as FlorisBoard's ImeUi does (the window forced LTR, each
    // page set to the system's), its bottom row left to right; only the Arabic variant, the same data as the tests above
    // https://raw.githubusercontent.com/florisboard/florisboard/v0.5.2/app/src/main/kotlin/dev/patrickgold/florisboard/FlorisImeService.kt#ImeUi
    // https://raw.githubusercontent.com/florisboard/florisboard/v0.5.2/app/src/main/kotlin/dev/patrickgold/florisboard/ime/media/emoji/EmojiPaletteView.kt#EmojiPaletteView
    // https://raw.githubusercontent.com/HeliBorg/HeliBoard/106386356f0ff5b13ab6617bca4d1cea4d9513e6/app/src/test/java/helium314/keyboard/InputTest.kt#InputTest
    private fun pageFollowsSystem(pageId: Int) {
        val page = inputView!!.findViewById<View>(pageId)
        page.layoutDirection = View.LAYOUT_DIRECTION_LOCALE
        page.findViewById<View>(R.id.bottom_row_keyboard).layoutDirection = View.LAYOUT_DIRECTION_LTR
    }

    private fun captureArabicDraft(name: String, interact: () -> Unit) {
        val phone = DefaultTestDevices.PHONE
        captureForDevice(phone.description, phone.spec, name, qualifiers = "ar-ldrtl", interact = interact, window = true) { Keyboard() }
    }

    @Test
    fun emojiRtlDraft() = captureArabicDraft("keyboard_emoji_rtl_draft") {
        touchKey(KeyCode.EMOJI, MotionEvent.ACTION_DOWN)
        touchKey(KeyCode.EMOJI, MotionEvent.ACTION_UP)
        pageFollowsSystem(R.id.emoji_palettes_view)
    }

    @Test
    fun clipboardRtlDraft() = withClipboardHistory {
        captureArabicDraft("keyboard_clipboard_rtl_draft") {
            val dao = ClipboardDao.getInstance(latinIME)!!
            dao.clear()
            val now = System.currentTimeMillis()
            dao.addClip(now - 3, true, "See you at 8")
            dao.addClip(now - 2, false, "The meeting is moved to Thursday afternoon, in the large room on the second floor, " +
                "with the whole team and the people from the other office.")
            dao.addClip(now - 1, false, "4417 1234 5678 9113", sensitive = true)
            startField(InputType.TYPE_CLASS_TEXT)
            keyboardSwitcher.setClipboardKeyboard()
            pageFollowsSystem(R.id.clipboard_history_view)
        }
    }

    @Test
    fun clipboardHistoryOffRtlDraft() = withPrimaryClip {
        captureArabicDraft("keyboard_clipboard_off_rtl_draft") {
            openHistoryOffPage(withClip = true)
            pageFollowsSystem(R.id.clipboard_history_view)
        }
    }

    private fun withPrimaryClip(body: () -> Unit) {
        try {
            body()
        } finally {
            (latinIME.getSystemService(android.content.Context.CLIPBOARD_SERVICE) as android.content.ClipboardManager).clearPrimaryClip()
            ClipboardDao.getInstance(latinIME)?.clear()
            ShadowInputMethodService.reset()
        }
    }

    private fun openHistoryOffPage(withClip: Boolean) {
        val clipboard = latinIME.getSystemService(android.content.Context.CLIPBOARD_SERVICE) as android.content.ClipboardManager
        ClipboardDao.getInstance(latinIME)!!.clear()
        if (withClip) clipboard.setPrimaryClip(android.content.ClipData.newPlainText("", "See you at 8"))
        else clipboard.clearPrimaryClip()
        startField(InputType.TYPE_CLASS_TEXT)
        keyboardSwitcher.setClipboardKeyboard()
        ShadowLooper.runUiThreadTasksIncludingDelayedTasks()
        compose.waitForIdle()
        compose.waitForIdle()
    }

    // Point 32: a long press on a clip opens its menu (the pinned clip), a click on "Show as QR code" its code (the long
    // text); both by the real path, the card's performLongClick then the row's performClick
    // https://raw.githubusercontent.com/HeliBorg/HeliBoard/106386356f0ff5b13ab6617bca4d1cea4d9513e6/app/src/test/java/helium314/keyboard/InputTest.kt#InputTest
    @Test
    fun clipMenu() = withClipboardHistory {
        captureMultiDevice("keyboard_clip_menu", window = true, interact = { longPressClip("See you at 8") }) { Keyboard() }
    }

    @Test
    fun clipQr() = withClipboardHistory {
        captureMultiDevice("keyboard_clip_qr", window = true, interact = {
            longPressClip("The meeting is moved")
            clickView(latinIME.getString(R.string.clip_popup_qr))
        }) { Keyboard() }
    }

    // A long press opens the menu and pins nothing: the clip's pin is what it was (before point 32 it toggled the pin)
    @Test
    fun longPressDoesNotPin() = withClipboardHistory {
        draw(plain = false, dark = false, held = false) { Keyboard() }
        longPressClip("The meeting is moved")
        val manager = (inputView!!.findViewById<ClipboardHistoryRecyclerView>(R.id.clipboard_list).adapter as ClipboardAdapter).clipboardHistoryManager!!
        val entries = (0 until manager.getHistorySize()).map { manager.getHistoryEntry(it)!! }
        assertEquals(false, entries.first { it.text?.startsWith("The meeting") == true }.isPinned)
        assertEquals(true, entries.first { it.text == "See you at 8" }.isPinned)
        assertEquals(1, allViews().count { it is ClipPopup })
    }

    private fun allViews() = (inputView as ViewGroup).allViews

    // the view of the tree that reads [label] to TalkBack, clicked
    private fun clickView(label: String) {
        allViews().first { it.contentDescription == label }.performClick()
        compose.waitForIdle()
    }

    private fun longPressClip(startsWith: String) {
        val dao = ClipboardDao.getInstance(latinIME)!!
        dao.clear()
        val now = System.currentTimeMillis()
        dao.addClip(now - 3, true, "See you at 8")
        dao.addClip(now - 2, false, "The meeting is moved to Thursday afternoon, in the large room on the second floor, " +
            "with the whole team and the people from the other office.")
        dao.addClip(now - 1, false, "4417 1234 5678 9113", sensitive = true)
        startField(InputType.TYPE_CLASS_TEXT)
        keyboardSwitcher.setClipboardKeyboard()
        ShadowLooper.runUiThreadTasksIncludingDelayedTasks()
        compose.waitForIdle() // the clipboard page laid out first: the overlay covers the panel as it shows
        val list = inputView!!.findViewById<ClipboardHistoryRecyclerView>(R.id.clipboard_list)
        val adapter = list.adapter as ClipboardAdapter
        val manager = adapter.clipboardHistoryManager!!
        val entry = (0 until manager.getHistorySize()).map { manager.getHistoryEntry(it)!! }.first { it.text?.startsWith(startsWith) == true }
        entry.timeStamp = 1_766_131_200_000L // a fixed time: the menu shows it, and the picture must not move with the clock
        list.children.first { it.tag == entry.id }.performLongClick()
        compose.waitForIdle()
    }

    // The toolbar expanded, as the bar's expand key sets it (SuggestionStripView.setToolbarVisibility)
    // https://raw.githubusercontent.com/HeliBorg/HeliBoard/106386356f0ff5b13ab6617bca4d1cea4d9513e6/app/src/test/java/helium314/keyboard/InputTest.kt#InputTest
    @Test
    fun toolbar() = captureMultiDevice("keyboard_toolbar", window = true, interact = {
        inputView!!.findViewById<SuggestionStripView>(R.id.suggestion_strip_view).setToolbarVisibility(true)
    }) { Keyboard() }

    // Point 70: the five pop-ups about the microphone (DictationPermissionActivity), each drawn alone as the settings'
    // dialogs are, one state per test as Now in Android's
    // https://raw.githubusercontent.com/android/nowinandroid/main/feature/foryou/impl/src/test/kotlin/com/google/samples/apps/nowinandroid/feature/foryou/impl/ForYouScreenScreenshotTests.kt#ForYouScreenScreenshotTests
    @Test
    fun microphoneOff() = captureMultiDevice("microphone_off") { SensorUseDialog(SensorUse.OFF, {}, {}) }

    @Test
    fun microphoneCall() = captureMultiDevice("microphone_call") { SensorUseDialog(SensorUse.CALL, {}, {}) }

    @Test
    fun microphoneRefused() = captureMultiDevice("microphone_refused") { SensorUseDialog(SensorUse.REFUSED, {}, {}) }

    @Test
    fun microphoneLanguage() = captureMultiDevice("microphone_language") { SensorUseDialog(SensorUse.LANGUAGE, {}, {}) }

    @Test
    fun languageMissing() = captureMultiDevice("language_missing") { SensorUseDialog(SensorUse.INSTALL, {}, {}) }

    // Every line a failed dictation leaves in the bar, whole, from the bar of a 360 dp phone with its two pinned keys to the
    // same with Translate and 200 % text: no word split, nothing cut, never under 14 dp
    // https://raw.githubusercontent.com/LineageOS/android_frameworks_base/lineage-23.0/core/java/android/widget/TextView.java#suggestedSizeFitsInSpace
    @Test
    fun messagesFitTheBar() {
        makeInputView()
        val messages = listOf(
            R.string.dictation_error_audio, R.string.dictation_error_busy, R.string.dictation_error_server,
            R.string.dictation_error_network, R.string.dictation_error_network_timeout, R.string.dictation_error_too_many,
            R.string.dictation_error_client, R.string.dictation_error_permissions, R.string.dictation_error_no_match,
            R.string.dictation_error_speech_timeout,
        )
        val savedFontScale = RuntimeEnvironment.getFontScale()
        try {
            for (fontScale in listOf(1f, 2f)) for (width in listOf(148, 188)) for (message in messages) {
                RuntimeEnvironment.setFontScale(fontScale)
                val density = latinIME.resources.displayMetrics.density
                val view = DictationErrorView(latinIME, message)
                view.measure(
                    View.MeasureSpec.makeMeasureSpec((width * density).toInt(), View.MeasureSpec.EXACTLY),
                    View.MeasureSpec.makeMeasureSpec(ResourceUtils.getSuggestionStripHeight(latinIME.resources), View.MeasureSpec.EXACTLY)
                )
                view.layout(0, 0, view.measuredWidth, view.measuredHeight)
                val text = view.allViews.filterIsInstance<TextView>().single()
                val where = "${text.text} at $width dp, font $fontScale, ${text.textSize / density} dp"
                assertTrue(where, text.width <= view.width)
                assertTrue(where, text.textSize >= 14 * density - 1)
                assertTrue(where, text.layout.height <= view.height)
                assertEquals(where, text.text.toString(), text.layout.text.toString())
                for (line in 0 until text.layout.lineCount) {
                    assertEquals(where, 0, text.layout.getEllipsisCount(line))
                    val end = text.layout.getLineEnd(line)
                    assertTrue(where, end == text.text.length || text.text[end - 1] == ' ')
                }
            }
        } finally {
            RuntimeEnvironment.setFontScale(savedFontScale)
        }
    }

    // A letter held down, the long press timer not run: the key's preview callout over it (MainKeyboardView.java:409
    // showKeyPreview, KeyPreviewChoreographer.placeAndShowKeyPreview)
    // https://raw.githubusercontent.com/HeliBorg/HeliBoard/106386356f0ff5b13ab6617bca4d1cea4d9513e6/app/src/test/java/helium314/keyboard/InputTest.kt#InputTest
    @Test
    fun keyPreview() = captureMultiDevice("keyboard_key_preview", window = true, interact = {
        touchKey('g'.code, MotionEvent.ACTION_DOWN)
    }) {
        // the long press delay raised (Settings.java:136 PREF_KEY_LONGPRESS_TIMEOUT, read at SettingsValues.java:259), so the
        // looper's idling before the picture never reaches the timer and g's popup panel stays shut; the preview switched on
        // (Settings.PREF_POPUP_ON, SettingsValues.java:203: Defaults reads it false from the JVM's small display)
        Keyboard(before = {
            setIntPref(Settings.PREF_KEY_LONGPRESS_TIMEOUT, 600_000)
            setPref(Settings.PREF_POPUP_ON)
        })
    }

    // One-handed mode on: the keys narrowed to one side (Settings.java:151-153 the prefix, SettingsKt.createPrefKeyForBooleanSettings
    // builds the key as Settings.java:400 readOneHandedModeEnabled reads it), written before the input view is made
    // https://raw.githubusercontent.com/HeliBorg/HeliBoard/106386356f0ff5b13ab6617bca4d1cea4d9513e6/app/src/test/java/helium314/keyboard/InputTest.kt#InputTest
    @Test
    fun oneHanded() = captureMultiDevice("keyboard_one_handed", window = true) {
        Keyboard(before = {
            val index = findIndexOfDefaultSetting(false, false, false) // portrait, not split, not folded
            setPref(createPrefKeyForBooleanSettings(Settings.PREF_ONE_HANDED_MODE_PREFIX, index, 3))
        })
    }

    // The split keyboard on (Settings.java:99 PREF_ENABLE_SPLIT_KEYBOARD, the portrait key), written before the view is made
    // https://raw.githubusercontent.com/HeliBorg/HeliBoard/106386356f0ff5b13ab6617bca4d1cea4d9513e6/app/src/test/java/helium314/keyboard/InputTest.kt#InputTest
    @Test
    fun split() = captureMultiDevice("keyboard_split", window = true) {
        Keyboard(before = { setPref(Settings.PREF_ENABLE_SPLIT_KEYBOARD) })
    }

    // Nine words, not the bar's three (as the suggestions test lays them), then a long press on the first word, the way
    // a user opens the panel (SuggestionStripView.kt:640 showMoreSuggestions, from onLongClick at :560)
    // https://raw.githubusercontent.com/HeliBorg/HeliBoard/106386356f0ff5b13ab6617bca4d1cea4d9513e6/app/src/test/java/helium314/keyboard/InputTest.kt#InputTest
    @Test
    fun moreSuggestions() = captureMultiDevice("keyboard_more_suggestions", window = true, interact = {
        val typed = SuggestedWordInfo("he", "", SuggestedWordInfo.MAX_SCORE, SuggestedWordInfo.KIND_TYPED,
            Dictionary.DICTIONARY_USER_TYPED, SuggestedWordInfo.NOT_AN_INDEX, SuggestedWordInfo.NOT_A_CONFIDENCE)
        val main = Dictionary.PhonyDictionary(Dictionary.TYPE_MAIN)
        val others = listOf("hello", "help", "here", "head", "heart", "heavy", "heat", "hero")
            .map { SuggestedWordInfo(it, "", 0, SuggestedWordInfo.KIND_COMPLETION, main, 0, 0) }
        val words = SuggestedWords(ArrayList(listOf(typed) + others), null, typed, false, true, false,
            SuggestedWords.INPUT_STYLE_TYPING, 0)
        val strip = inputView!!.findViewById<SuggestionStripView>(R.id.suggestion_strip_view)
        strip.setSuggestions(words, false)
        settle(false)
        val first = strip.findViewById<ViewGroup>(R.id.suggestions_strip).getChildAt(0) as TextView
        first.performLongClick()
    }) { Keyboard() }

    // Dictation listening: the mic as the stop button on its disc (DictationController.begin calls ime.setDictating(true),
    // which SuggestionStripView.setDictating draws). The strip's call alone is made; the controller's whole path is in
    // DictationMicrophoneTest.
    // https://raw.githubusercontent.com/HeliBorg/HeliBoard/106386356f0ff5b13ab6617bca4d1cea4d9513e6/app/src/test/java/helium314/keyboard/InputTest.kt#InputTest
    @Test
    fun dictation() = captureMultiDevice("keyboard_dictation", window = true, interact = {
        latinIME.setDictating(true)
    }) { Keyboard() }

    // The letters page on a phone on its side, light and dark: captureForDevice with a landscape spec (width above
    // height: Robolectric's configuration reads orientation 2 from the sizes), as Now in Android's captureForDevice sets its
    // qualifiers from the spec
    // https://raw.githubusercontent.com/android/nowinandroid/main/core/screenshot-testing/src/main/kotlin/com/google/samples/apps/nowinandroid/core/testing/util/ScreenshotHelper.kt#captureForDevice
    @Test
    fun landscape() {
        val spec = "spec:shape=Normal,width=914,height=411,unit=dp,dpi=420"
        listOf(false, true).forEach { dark ->
            captureForDevice("phone", spec, "keyboard_landscape", dark = dark, window = true) {
                Keyboard(before = { Settings.getInstance().loadSettings(latinIME) })
            }
        }
    }

    // The mic's slot is the bar's height (ResourceUtils.getStripButtonSlot), its circle staying getStripButtonSize
    // https://raw.githubusercontent.com/HeliBorg/HeliBoard/106386356f0ff5b13ab6617bca4d1cea4d9513e6/app/src/test/java/helium314/keyboard/InputTest.kt#InputTest
    @Test
    fun micSlotIsAsHighAsTheBar() {
        val wrapper = makeInputView().findViewById<android.widget.LinearLayout>(R.id.suggestions_strip_wrapper)
        val mic = (0 until wrapper.childCount).map { wrapper.getChildAt(it) }.first { it.tag == ToolbarKey.VOICE }
        val height = ResourceUtils.getSuggestionStripHeight(latinIME.resources)
        assertEquals(height, mic.layoutParams.width)
        assertEquals(height, ResourceUtils.getStripButtonSlot(latinIME.resources))
    }

    // InputLogicTest's setText: a new field of the given type, the service told as Android tells it
    // https://raw.githubusercontent.com/HeliBorg/HeliBoard/106386356f0ff5b13ab6617bca4d1cea4d9513e6/app/src/test/java/helium314/keyboard/InputTest.kt#InputTest
    private fun startField(inputType: Int, imeOptions: Int = 0) {
        ShadowInputMethodService.currentInputType = inputType
        ShadowInputMethodService.currentImeOptions = imeOptions // the editor info the service reads comes from the shadow
        val ei = EditorInfo()
        ei.inputType = inputType
        ei.imeOptions = imeOptions
        latinIME.mHandler.onStartInput(ei, false)
        latinIME.mHandler.onStartInputView(ei, false)
        ShadowLooper.runUiThreadTasksIncludingDelayedTasks()
    }

    // The history switch on while body runs; the preference, the clips and the shadow's field put back after it
    // https://raw.githubusercontent.com/HeliBorg/HeliBoard/106386356f0ff5b13ab6617bca4d1cea4d9513e6/app/src/test/java/helium314/keyboard/InputTest.kt#InputTest
    private fun withClipboardHistory(body: () -> Unit) {
        val prefs = latinIME.prefs()
        prefs.edit(commit = true) { putBoolean(Settings.PREF_ENABLE_CLIPBOARD_HISTORY, true) }
        try {
            body()
        } finally {
            prefs.edit(commit = true) { remove(Settings.PREF_ENABLE_CLIPBOARD_HISTORY) }
            ClipboardDao.getInstance(latinIME)?.clear()
            ShadowInputMethodService.reset()
        }
    }

    // The input view at the bottom of the window, made again for each picture (its size, night and style).
    @Composable
    private fun Keyboard(before: () -> Unit = {}) {
        Box(Modifier.fillMaxSize()) {
            AndroidView(factory = { before(); makeInputView() }, modifier = Modifier.fillMaxWidth().align(Alignment.BottomCenter))
        }
    }

    // InputTest's init: onCreateInputView, then reloadMainKeyboard; the theme and the icons reloaded first, as Appearance's
    // style list asks (KeyboardIconsSet.needsReload, setThemeNeedsReload), and the bar wired as LatinIME.setInputView does.
    private fun makeInputView(): View {
        KeyboardIconsSet.needsReload = true
        KeyboardIconsSet.instance.loadIcons(latinIME)
        keyboardSwitcher.setThemeNeedsReload()
        // create keyboardView
        val view = keyboardSwitcher.onCreateInputView(latinIME, true)
        latinIME.updateSuggestionStripView(view)
        // create and set keyboard
        keyboardSwitcher.reloadMainKeyboard()
        // onStartInputView's setGestureDataGatheringMode in a field gathering no gesture data: its red dot hidden
        keyboardSwitcher.setBackgroundGatheringIndicator(false, false, false)
        inputView = view
        return view
    }

    // InputTest's touchKey: the key's centre in the main keyboard view, one MotionEvent.
    private fun touchKey(code: Int, action: Int, eventTime: Long = 0L) {
        val kb = keyboardSwitcher.keyboard!!
        val key = kb.getKey(code)!!
        val x = key.x + key.width / 2
        val y = key.y + key.height / 2
        val me = MotionEvent.obtain( // todo: there are many more parameters, also related to pointers
            0L,
            eventTime,
            action,
            x.toFloat(),
            y.toFloat(),
            0
        )
        keyboardSwitcher.mainKeyboardView.onTouchEvent(me)
        settle(false)
    }
}
