// SPDX-License-Identifier: GPL-3.0-only
package helium314.keyboard.keyboard.clipboard

import android.app.KeyguardManager
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.view.View
import android.view.ViewGroup
import android.view.inputmethod.EditorInfo
import androidx.core.content.edit
import androidx.core.view.allViews
import androidx.recyclerview.widget.RecyclerView
import androidx.test.ext.junit.runners.AndroidJUnit4
import helium314.keyboard.ShadowBinaryDictionaryUtils
import helium314.keyboard.ShadowInputMethodService
import helium314.keyboard.keyboard.KeyboardSwitcher
import helium314.keyboard.keyboard.internal.keyboard_parser.floris.KeyCode
import helium314.keyboard.latin.LatinIME
import helium314.keyboard.latin.R
import helium314.keyboard.latin.common.Constants
import helium314.keyboard.latin.database.ClipboardDao
import helium314.keyboard.latin.settings.Settings
import helium314.keyboard.latin.utils.prefs
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowLooper

// Point 49: the clipboard page with the history off, FlorisBoard's HistoryDisabledView: the CLIPBOARD key opens the page whatever
// the history, the card of the primary clip pastes it, the button turns the history on, a locked phone is offered no page; the
// real path, the setup of InputTest
// https://raw.githubusercontent.com/florisboard/florisboard/d92cf48825ef2d751c751b7f1838af9f87603ffb/app/src/main/kotlin/dev/patrickgold/florisboard/ime/clipboard/ClipboardInputLayout.kt#HistoryDisabledView
// https://raw.githubusercontent.com/HeliBorg/HeliBoard/106386356f0ff5b13ab6617bca4d1cea4d9513e6/app/src/test/java/helium314/keyboard/InputTest.kt#InputTest
@RunWith(AndroidJUnit4::class)
@Config(sdk = [36], shadows = [ShadowInputMethodService::class, ShadowLooper::class, ShadowBinaryDictionaryUtils::class])
class ClipboardOffPageTest {
    private lateinit var latinIME: LatinIME
    private val keyboardSwitcher get() = KeyboardSwitcher.getInstance()
    private lateinit var inputView: View
    private val clipboard get() = latinIME.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager

    @Before
    fun setUp() {
        latinIME = Robolectric.setupService(LatinIME::class.java)
        ShadowInputMethodService.reset()
        latinIME.prefs().edit(commit = true) { remove(Settings.PREF_ENABLE_CLIPBOARD_HISTORY) } // off, its default
        Settings.getInstance().loadSettings(latinIME)
        ClipboardDao.getInstance(latinIME)!!.clear()
        clipboard.setPrimaryClip(ClipData.newPlainText("", "See you at 8"))
        inputView = keyboardSwitcher.onCreateInputView(latinIME, true)
        latinIME.updateSuggestionStripView(inputView)
        keyboardSwitcher.reloadMainKeyboard()
        val editorInfo = EditorInfo().apply { inputType = android.text.InputType.TYPE_CLASS_TEXT }
        latinIME.mHandler.onStartInput(editorInfo, false)
        latinIME.mHandler.onStartInputView(editorInfo, false)
        ShadowLooper.runUiThreadTasksIncludingDelayedTasks()
    }

    @After
    fun tearDown() {
        keyboardSwitcher.mainKeyboardView?.closing()
        pageView().let { it.stopClipboardHistory(); it.visibility = View.GONE }
        clipboard.clearPrimaryClip()
        latinIME.prefs().edit(commit = true) { remove(Settings.PREF_ENABLE_CLIPBOARD_HISTORY) }
        ClipboardDao.getInstance(latinIME)?.clear()
        shadowOf(latinIME.getSystemService(Context.KEYGUARD_SERVICE) as KeyguardManager).setIsDeviceLocked(false)
        shadowOf(latinIME.applicationContext.getSystemService(Context.KEYGUARD_SERVICE) as KeyguardManager).setIsDeviceLocked(false)
        Settings.getValues().let { Settings.getInstance().loadSettings(latinIME, it.mLocale, it.mInputAttributes) }
        ShadowInputMethodService.reset()
    }

    private fun pageView() = (inputView as ViewGroup).allViews.filterIsInstance<ClipboardHistoryView>().first()

    private fun pressClipboardKey() {
        latinIME.mKeyboardActionListener.onCodeInput(KeyCode.CLIPBOARD, Constants.NOT_A_COORDINATE, Constants.NOT_A_COORDINATE, false)
        ShadowLooper.runUiThreadTasksIncludingDelayedTasks()
    }

    private fun list() = pageView().findViewById<ClipboardHistoryRecyclerView>(R.id.clipboard_list)

    // the holder of the list's position, made and bound as the list does when it draws
    // https://developer.android.com/reference/androidx/recyclerview/widget/RecyclerView.Adapter#bindViewHolder(VH,int)
    private fun holderAt(position: Int): RecyclerView.ViewHolder {
        val adapter = list().adapter!!
        return adapter.createViewHolder(list(), adapter.getItemViewType(position)).also { adapter.bindViewHolder(it, position) }
    }

    @Test
    fun clipboardKeyOpensThePageNotAPaste() {
        pressClipboardKey()
        assertEquals(View.VISIBLE, pageView().visibility)
        assertEquals("", ShadowInputMethodService.text)
    }

    @Test
    fun cardPastesTheClip() {
        pressClipboardKey()
        val adapter = list().adapter!!
        assertEquals(2, adapter.itemCount) // the card, then the block
        holderAt(0).itemView.performClick()
        ShadowLooper.runUiThreadTasksIncludingDelayedTasks()
        assertEquals("See you at 8", ShadowInputMethodService.text)
    }

    @Test
    fun buttonTurnsTheHistoryOn() {
        pressClipboardKey()
        assertFalse(latinIME.prefs().getBoolean(Settings.PREF_ENABLE_CLIPBOARD_HISTORY, false))
        val block = holderAt(1).itemView
        block.findViewById<View>(R.id.clipboard_history_off_button).performClick()
        ShadowLooper.runUiThreadTasksIncludingDelayedTasks()
        assertTrue(latinIME.prefs().getBoolean(Settings.PREF_ENABLE_CLIPBOARD_HISTORY, false))
        assertTrue(Settings.getValues().mClipboardHistoryEnabled)
        assertEquals(1, ClipboardDao.getInstance(latinIME)!!.count()) // the current clip entered the history
    }

    @Test
    fun noClipShowsTheBlockAlone() {
        clipboard.clearPrimaryClip()
        pressClipboardKey()
        assertEquals(0, list().adapter!!.itemCount)
        assertNotNull(pageView().findViewById<View>(R.id.clipboard_history_off_button))
    }

    @Test
    fun lockedPhoneIsOfferedNoPage() {
        // the manager SettingsValues reads (IsLockedCompat: context.getSystemService), the application's too
        shadowOf(latinIME.getSystemService(Context.KEYGUARD_SERVICE) as KeyguardManager).setIsDeviceLocked(true)
        shadowOf(latinIME.applicationContext.getSystemService(Context.KEYGUARD_SERVICE) as KeyguardManager).setIsDeviceLocked(true)
        // the overload that always reloads (the one-argument one returns when the values exist)
        Settings.getValues().let { Settings.getInstance().loadSettings(latinIME, it.mLocale, it.mInputAttributes) }
        assertTrue("locked not seen", Settings.getValues().mIsLocked)
        pressClipboardKey()
        assertFalse("clipboard layout opened", keyboardSwitcher.isShowingClipboardHistory)
        assertTrue("page visible: " + pageView().visibility, pageView().visibility != View.VISIBLE)
        assertEquals("", ShadowInputMethodService.text)
    }
}
