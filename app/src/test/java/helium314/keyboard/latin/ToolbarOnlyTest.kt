// SPDX-License-Identifier: GPL-3.0-only
package helium314.keyboard.latin

import android.app.Activity
import android.content.res.Configuration
import android.inputmethodservice.InputMethodService
import android.os.Binder
import android.os.IBinder
import android.view.View
import android.view.ViewGroup
import android.view.inputmethod.EditorInfo
import androidx.core.content.edit
import androidx.core.view.allViews
import androidx.test.ext.junit.runners.AndroidJUnit4
import helium314.keyboard.ShadowBinaryDictionaryUtils
import helium314.keyboard.ShadowInputMethodService
import helium314.keyboard.keyboard.KeyboardSwitcher
import helium314.keyboard.keyboard.KeyboardSwitcher.KeyboardSwitchState
import helium314.keyboard.keyboard.clipboard.ClipboardHistoryView
import helium314.keyboard.keyboard.emoji.EmojiPalettesView
import helium314.keyboard.latin.settings.Settings
import helium314.keyboard.latin.utils.prefs
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowLog
import org.robolectric.shadows.ShadowLooper

// Point 51: a hardware keyboard with only the toolbar shown, the emoji and clipboard pages show and a second ask goes back to the letters
// https://raw.githubusercontent.com/HeliBorg/HeliBoard/e926aeba539da088a065a5741d65b29bcd4784cd/app/src/main/java/helium314/keyboard/keyboard/KeyboardSwitcher.kt#onToggleKeyboard
// the setup of ClipboardOffPageTest, the hardware keyboard as Settings.readHasHardwareKeyboard reads it (keyboard type, not hidden)
@RunWith(AndroidJUnit4::class)
@Config(sdk = [36], shadows = [ShadowInputMethodService::class, ShadowLooper::class, ShadowBinaryDictionaryUtils::class])
class ToolbarOnlyTest {
    private lateinit var latinIME: LatinIME
    private val keyboardSwitcher get() = KeyboardSwitcher.getInstance()
    private lateinit var inputView: View

    @Before
    fun setUp() {
        latinIME = Robolectric.setupService(LatinIME::class.java)
        ShadowInputMethodService.reset()
        latinIME.resources.configuration.keyboard = Configuration.KEYBOARD_QWERTY
        latinIME.resources.configuration.hardKeyboardHidden = Configuration.HARDKEYBOARDHIDDEN_NO
        latinIME.prefs().edit(commit = true) { putBoolean(Settings.PREF_SHOW_ONLY_TOOLBAR_WITH_HARDWARE_KEYBOARD, true) }
        Settings.getInstance().loadSettings(latinIME)
        inputView = keyboardSwitcher.onCreateInputView(latinIME, true)
        // the views in a window, as isShown (the state the switcher reads) needs
        Robolectric.buildActivity(Activity::class.java).setup().get().setContentView(inputView)
        latinIME.updateSuggestionStripView(inputView)
        keyboardSwitcher.reloadMainKeyboard()
        val editorInfo = EditorInfo().apply { inputType = android.text.InputType.TYPE_CLASS_TEXT }
        latinIME.mHandler.onStartInput(editorInfo, false)
        latinIME.mHandler.onStartInputView(editorInfo, false)
        ShadowLooper.runUiThreadTasksIncludingDelayedTasks()
        // the window the service shows, given the token Android gives it when it binds
        val window = InputMethodService::class.java.getDeclaredField("mWindow").apply { isAccessible = true }.get(latinIME)
        window.javaClass.getDeclaredMethod("setToken", IBinder::class.java).apply { isAccessible = true }.invoke(window, Binder())
        ShadowLog.clear()
    }

    @After
    fun tearDown() {
        keyboardSwitcher.mainKeyboardView?.closing()
        emojiView().let { it.stopEmojiPalettes(); it.visibility = View.GONE }
        clipboardView().let { it.stopClipboardHistory(); it.visibility = View.GONE }
        latinIME.prefs().edit(commit = true) { remove(Settings.PREF_SHOW_ONLY_TOOLBAR_WITH_HARDWARE_KEYBOARD) }
        Settings.getValues().let { Settings.getInstance().loadSettings(latinIME, it.mLocale, it.mInputAttributes) }
        ShadowLog.clear()
        ShadowInputMethodService.reset()
    }

    private fun emojiView() = (inputView as ViewGroup).allViews.filterIsInstance<EmojiPalettesView>().first()
    private fun clipboardView() = (inputView as ViewGroup).allViews.filterIsInstance<ClipboardHistoryView>().first()
    private fun wrapper() = (inputView as ViewGroup).findViewById<View>(R.id.keyboard_view_wrapper)
    private fun windowHidden() = ShadowLog.getLogsForTag("LatinIME").any { it.msg == "hideWindow" }

    private fun toggle(state: KeyboardSwitchState) {
        keyboardSwitcher.onToggleKeyboard(state)
        ShadowLooper.runUiThreadTasksIncludingDelayedTasks()
    }

    @Test
    fun hardwareKeyboardAndToolbarOnlyAreSeen() {
        assertTrue(Settings.getValues().mHasHardwareKeyboard)
        assertTrue(Settings.getInstance().readShowToolbarOnly())
    }

    @Test
    fun emojiPageShows() {
        toggle(KeyboardSwitchState.EMOJI)
        assertEquals(View.VISIBLE, emojiView().visibility)
        assertEquals(View.VISIBLE, wrapper().visibility)
    }

    @Test
    fun clipboardPageShows() {
        toggle(KeyboardSwitchState.CLIPBOARD)
        assertEquals(View.VISIBLE, clipboardView().visibility)
        assertEquals(View.VISIBLE, wrapper().visibility)
    }

    @Test
    fun askingEmojiAgainGoesBackWithTheWindowShown() {
        toggle(KeyboardSwitchState.EMOJI)
        toggle(KeyboardSwitchState.EMOJI)
        assertFalse(emojiView().visibility == View.VISIBLE)
        assertFalse(windowHidden())
    }

    @Test
    fun askingClipboardAgainGoesBackWithTheWindowShown() {
        toggle(KeyboardSwitchState.CLIPBOARD)
        toggle(KeyboardSwitchState.CLIPBOARD)
        assertFalse(clipboardView().visibility == View.VISIBLE)
        assertFalse(windowHidden())
    }

    @Test
    fun settingOffKeepsTheOldBehaviour() {
        latinIME.prefs().edit(commit = true) { putBoolean(Settings.PREF_SHOW_ONLY_TOOLBAR_WITH_HARDWARE_KEYBOARD, false) }
        assertFalse(Settings.getInstance().readShowToolbarOnly())
        toggle(KeyboardSwitchState.EMOJI)
        toggle(KeyboardSwitchState.EMOJI)
        assertTrue(windowHidden())
    }
}
