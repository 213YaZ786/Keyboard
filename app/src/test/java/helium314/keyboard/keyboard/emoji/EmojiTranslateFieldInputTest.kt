// SPDX-License-Identifier: GPL-3.0-only
package helium314.keyboard.keyboard.emoji

import android.app.Activity
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.text.InputType
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputConnection
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import helium314.keyboard.ShadowBinaryDictionaryUtils
import helium314.keyboard.ShadowInputMethodService
import helium314.keyboard.keyboard.KeyboardSwitcher
import helium314.keyboard.keyboard.internal.KeyboardIconsSet
import helium314.keyboard.keyboard.translate.TranslateActivity
import helium314.keyboard.latin.LatinIME
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.shadows.ShadowLooper

/**
 * The text fields of the emoji search and of Translate, each holding its text in a TextFieldState, typed into
 * through the InputConnection the keyboard uses: commit, select all then commit, cut, paste, delete. The calls are
 * those of StatelessInputConnection (commitText, performContextMenuAction, deleteSurroundingText):
 * https://raw.githubusercontent.com/androidx/androidx/androidx-main/compose/foundation/foundation/src/androidMain/kotlin/androidx/compose/foundation/text/input/internal/StatelessInputConnection.android.kt#performContextMenuAction
 * The set-up of LatinIME is TranslateScreenshotTest's.
 */
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [36], shadows = [
    ShadowInputMethodService::class,
    ShadowLooper::class,
    ShadowBinaryDictionaryUtils::class,
])
class EmojiTranslateFieldInputTest {
    @get:Rule val compose = createEmptyComposeRule()

    @Before
    fun ime() {
        val latinIME = Robolectric.setupService(LatinIME::class.java)
        ShadowInputMethodService.reset()
        KeyboardIconsSet.needsReload = true
        KeyboardIconsSet.instance.loadIcons(latinIME)
        val switcher = KeyboardSwitcher.getInstance()
        switcher.setThemeNeedsReload()
        val view = switcher.onCreateInputView(latinIME, true)
        latinIME.updateSuggestionStripView(view)
        switcher.reloadMainKeyboard()
        switcher.setBackgroundGatheringIndicator(false, false, false)
        ShadowInputMethodService.currentInputType = InputType.TYPE_CLASS_TEXT
        ShadowInputMethodService.currentImeOptions = 0
        val ei = EditorInfo()
        ei.inputType = InputType.TYPE_CLASS_TEXT
        latinIME.mHandler.onStartInput(ei, false)
        latinIME.mHandler.onStartInputView(ei, false)
        ShadowLooper.runUiThreadTasksIncludingDelayedTasks()
    }

    @After
    fun reset() = ShadowInputMethodService.reset()

    @Test
    fun translateField() = everyCase(TranslateActivity::class.java)

    @Test
    fun emojiSearchField() = everyCase(EmojiSearchActivity::class.java)

    private fun <T : Activity> everyCase(kind: Class<T>) {
        ActivityScenario.launch(kind).use { scenario ->
            compose.waitForIdle()
            var connection: InputConnection? = null
            scenario.onActivity {
                connection = it.window.decorView.findFocus()?.onCreateInputConnection(EditorInfo())
            }
            val ic = connection ?: error("no InputConnection from the focused view")
            val field = { compose.onNode(hasSetTextAction()).fetchSemanticsNode().config[SemanticsProperties.EditableText].text }
            // commitText of StatelessInputConnection
            // https://raw.githubusercontent.com/androidx/androidx/androidx-main/compose/foundation/foundation/src/androidMain/kotlin/androidx/compose/foundation/text/input/internal/StatelessInputConnection.android.kt#commitText
            val typeText = { text: String -> ic.commitText(text, 1); compose.waitForIdle() }
            val clipboard = scenario.let {
                var manager: ClipboardManager? = null
                it.onActivity { a -> manager = a.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager }
                manager!!
            }

            // empty field
            assertEquals("", field())
            typeText("abc")
            assertEquals("abc", field())
            ic.deleteSurroundingText(1, 0); compose.waitForIdle()
            assertEquals("ab", field())

            // field with text: select all then commit replaces
            ic.performContextMenuAction(android.R.id.selectAll); compose.waitForIdle()
            typeText("xyz")
            assertEquals("xyz", field())

            // cut: the field empty, the clipboard holds it (a synthesized key event, as StatelessInputConnection)
            ic.performContextMenuAction(android.R.id.selectAll); compose.waitForIdle()
            ic.performContextMenuAction(android.R.id.cut); compose.waitForIdle()
            assertEquals("", field())
            assertEquals("xyz", clipboard.primaryClip?.getItemAt(0)?.text?.toString())

            // paste into whatever the field now holds
            clipboard.setPrimaryClip(ClipData.newPlainText("t", "pasted"))
            val before = field()
            ic.performContextMenuAction(android.R.id.paste); compose.waitForIdle()
            assertEquals(before + "pasted", field())
        }
    }
}
