// SPDX-License-Identifier: GPL-3.0-only
package helium314.keyboard.keyboard

import android.app.Activity
import android.text.InputType
import android.view.View
import android.view.ViewGroup
import android.view.inputmethod.EditorInfo
import android.widget.FrameLayout
import android.widget.TextView
import androidx.core.view.allViews
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.viewpager2.widget.ViewPager2
import helium314.keyboard.ShadowBinaryDictionaryUtils
import helium314.keyboard.ShadowInputMethodService
import helium314.keyboard.keyboard.clipboard.ClipboardHistoryView
import helium314.keyboard.keyboard.emoji.EmojiPalettesView
import helium314.keyboard.latin.LatinIME
import helium314.keyboard.latin.R
import helium314.keyboard.latin.database.ClipboardDao
import helium314.keyboard.latin.settings.Settings
import helium314.keyboard.latin.utils.prefs
import androidx.core.content.edit
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowLooper

/**
 * Point 57: the clipboard page and the emoji page follow the system's direction (Arabic: right to left), the key grids stay
 * left to right, as FlorisBoard gives each page the system's direction back inside a window forced left to right:
 * https://raw.githubusercontent.com/florisboard/florisboard/v0.5.2/app/src/main/kotlin/dev/patrickgold/florisboard/FlorisImeService.kt#ImeUi
 * https://raw.githubusercontent.com/florisboard/florisboard/v0.5.2/app/src/main/kotlin/dev/patrickgold/florisboard/ime/media/emoji/EmojiPaletteView.kt#EmojiPaletteView
 * The input service and the input view are HeliBoard's InputTest's (setupService with its shadows, onCreateInputView, then
 * reloadMainKeyboard):
 * https://raw.githubusercontent.com/HeliBorg/HeliBoard/106386356f0ff5b13ab6617bca4d1cea4d9513e6/app/src/test/java/helium314/keyboard/InputTest.kt#InputTest
 */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [36], shadows = [ShadowInputMethodService::class, ShadowLooper::class, ShadowBinaryDictionaryUtils::class])
class PageDirectionTest {
    private lateinit var latinIME: LatinIME
    private val switcher get() = KeyboardSwitcher.getInstance()
    private lateinit var inputView: View

    @After
    fun tearDown() {
        switcher.mainKeyboardView?.closing()
        inputView.allViews.filterIsInstance<ClipboardHistoryView>().forEach { it.stopClipboardHistory(); it.visibility = View.GONE }
        latinIME.prefs().edit(commit = true) { remove(Settings.PREF_ENABLE_CLIPBOARD_HISTORY) }
        ClipboardDao.getInstance(latinIME)?.clear()
        Settings.getInstance().loadSettings(latinIME)
        ShadowInputMethodService.reset()
        RuntimeEnvironment.setQualifiers("")
    }

    // The input view set in a window, so every direction is resolved, and laid out at a phone's width
    private fun open(qualifiers: String) {
        RuntimeEnvironment.setQualifiers(qualifiers)
        latinIME = Robolectric.setupService(LatinIME::class.java)
        ShadowInputMethodService.reset()
        latinIME.prefs().edit(commit = true) { putBoolean(Settings.PREF_ENABLE_CLIPBOARD_HISTORY, true) }
        Settings.getInstance().loadSettings(latinIME)
        val dao = ClipboardDao.getInstance(latinIME)!!
        dao.clear()
        val now = System.currentTimeMillis()
        dao.addClip(now - 2, false, "First clip")
        dao.addClip(now - 1, false, "Second clip")
        inputView = switcher.onCreateInputView(latinIME, true)
        latinIME.updateSuggestionStripView(inputView)
        switcher.reloadMainKeyboard()
        val ei = EditorInfo().apply { inputType = InputType.TYPE_CLASS_TEXT }
        ShadowInputMethodService.currentInputType = InputType.TYPE_CLASS_TEXT
        latinIME.mHandler.onStartInput(ei, false)
        latinIME.mHandler.onStartInputView(ei, false)
        ShadowLooper.runUiThreadTasksIncludingDelayedTasks()
        val activity = Robolectric.buildActivity(Activity::class.java).create().start().resume().visible().get()
        activity.setContentView(inputView, FrameLayout.LayoutParams(1080, ViewGroup.LayoutParams.WRAP_CONTENT))
    }

    private fun layOut() {
        ShadowLooper.runUiThreadTasksIncludingDelayedTasks()
        inputView.measure(View.MeasureSpec.makeMeasureSpec(1080, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(2000, View.MeasureSpec.AT_MOST))
        inputView.layout(0, 0, inputView.measuredWidth, inputView.measuredHeight)
        ShadowLooper.runUiThreadTasksIncludingDelayedTasks()
    }

    private fun check(rtl: Boolean) {
        val page = if (rtl) View.LAYOUT_DIRECTION_RTL else View.LAYOUT_DIRECTION_LTR
        val ltr = View.LAYOUT_DIRECTION_LTR

        switcher.setClipboardKeyboard()
        layOut()
        val clipboard = inputView.findViewById<ClipboardHistoryView>(R.id.clipboard_history_view)
        assertEquals(page, clipboard.layoutDirection)
        assertEquals(ltr, clipboard.findViewById<View>(R.id.bottom_row_keyboard).layoutDirection)
        assertEquals(ltr, inputView.findViewById<View>(R.id.keyboard_view).layoutDirection)
        val list = clipboard.findViewById<ViewGroup>(R.id.clipboard_list)
        val texts = list.allViews.filterIsInstance<TextView>().toList()
        val header = texts.first { it.id == View.NO_ID }
        assertEquals(View.TEXT_ALIGNMENT_VIEW_START, header.textAlignment)
        val cards = list.children().filter { it.id == R.id.clipboard_entry_text_content || it.findViewById<View>(R.id.clipboard_entry_text_content) != null }.toList()
        assertEquals(2, cards.size)
        // the first card of the list is on the reading side's start: right of the second under Arabic
        if (rtl) assertTrue(cards[0].left > cards[1].left) else assertTrue(cards[0].left < cards[1].left)

        switcher.setEmojiKeyboard()
        layOut()
        val emoji = inputView.findViewById<EmojiPalettesView>(R.id.emoji_palettes_view)
        assertEquals(page, emoji.layoutDirection)
        assertEquals(ltr, emoji.findViewById<View>(R.id.bottom_row_keyboard).layoutDirection)
        assertEquals(page, emoji.findViewById<ViewPager2>(R.id.emoji_pager).layoutDirection)
        emoji.allViews.filter { it.id == R.id.emoji_keyboard_page }.forEach { assertEquals(ltr, it.layoutDirection) }
    }

    private fun ViewGroup.children() = (0 until childCount).asSequence().map { getChildAt(it) }

    @Test
    fun arabicFollowsTheSystem() {
        open("ar-ldrtl")
        check(rtl = true)
    }

    @Test
    fun englishStaysLeftToRight() {
        open("en")
        check(rtl = false)
    }
}
