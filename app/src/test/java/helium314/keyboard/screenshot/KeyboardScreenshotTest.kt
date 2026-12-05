// SPDX-License-Identifier: GPL-3.0-only
package helium314.keyboard.screenshot

import android.view.MotionEvent
import android.view.View
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.viewinterop.AndroidView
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
import helium314.keyboard.latin.dictionary.Dictionary
import helium314.keyboard.latin.suggestions.SuggestionStripView
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.shadows.ShadowLooper

/**
 * The keyboard itself, as LatinIME makes it at each showing: the letters, the symbols, a long press panel and the
 * suggestion bar with words, in every variant of ScreenshotBase (with Glass effects off, the Material style). The input
 * service and the touches are HeliBoard's InputTest's (setupService with its shadows, onCreateInputView then
 * reloadMainKeyboard, a MotionEvent sent to the main keyboard view, the delayed tasks run for a long press):
 * https://github.com/HeliBorg/HeliBoard/blob/main/app/src/test/java/helium314/keyboard/InputTest.kt#InputTest
 * The input view is set in the picture's frame as a View in Compose (AndroidView, at the bottom of the window as the
 * input method's window lays it):
 * https://developer.android.com/develop/ui/compose/migrate/interoperability-apis/views-in-compose
 * Each picture takes the whole screen with its windows (the long press panel lies in the window's content, beside the
 * keyboard view). The suggestions are fixed words, laid as InputLogicTest lays its own (SuggestedWords of
 * SuggestedWordInfo): no dictionary is read on the JVM (no native library).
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

    // The input view at the bottom of the window, made again for each picture (its size, night and style).
    @Composable
    private fun Keyboard() {
        Box(Modifier.fillMaxSize()) {
            AndroidView(factory = { makeInputView() }, modifier = Modifier.fillMaxWidth().align(Alignment.BottomCenter))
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
