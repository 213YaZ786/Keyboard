// SPDX-License-Identifier: GPL-3.0-only
package helium314.keyboard.keyboard

import android.app.Activity
import android.view.View
import androidx.core.content.edit
import androidx.test.ext.junit.runners.AndroidJUnit4
import helium314.keyboard.ShadowBinaryDictionaryUtils
import helium314.keyboard.ShadowInputMethodService
import helium314.keyboard.latin.LatinIME
import helium314.keyboard.latin.settings.Settings
import helium314.keyboard.latin.utils.prefs
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowLooper

/**
 * Point 54: the main keyboard view has a key sparkle only with the preference on and the Glass style. The view is built
 * as ToolbarOnlyTest builds it (KeyboardSwitcher.onCreateInputView on a service from Robolectric):
 * https://raw.githubusercontent.com/213YaZ786/Keyboard/main/app/src/test/java/helium314/keyboard/latin/ToolbarOnlyTest.kt
 */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [36], shadows = [ShadowInputMethodService::class, ShadowLooper::class, ShadowBinaryDictionaryUtils::class])
class KeySparkleSettingTest {
    private val latinIME: LatinIME = Robolectric.setupService(LatinIME::class.java)

    @After
    fun tearDown() {
        latinIME.prefs().edit(commit = true) { remove(Settings.PREF_KEY_SPARKLE); remove(Settings.PREF_THEME_STYLE) }
        Settings.getInstance().loadSettings(latinIME)
        ShadowInputMethodService.reset()
    }

    private fun mainView(sparkle: Boolean?, style: String?): MainKeyboardView {
        latinIME.prefs().edit(commit = true) {
            if (sparkle == null) remove(Settings.PREF_KEY_SPARKLE) else putBoolean(Settings.PREF_KEY_SPARKLE, sparkle)
            if (style == null) remove(Settings.PREF_THEME_STYLE) else putString(Settings.PREF_THEME_STYLE, style)
        }
        Settings.getInstance().loadSettings(latinIME)
        val inputView: View = KeyboardSwitcher.getInstance().onCreateInputView(latinIME, true)
        Robolectric.buildActivity(Activity::class.java).setup().get().setContentView(inputView)
        return KeyboardSwitcher.getInstance().mainKeyboardView
    }

    @Test
    fun offByDefault() {
        assertFalse(mainView(null, KeyboardTheme.STYLE_GLASS).hasKeySparkle())
    }

    @Test
    fun offWhenTheSettingIsOff() {
        assertFalse(mainView(false, KeyboardTheme.STYLE_GLASS).hasKeySparkle())
    }

    @Test
    fun onWithTheSettingAndGlass() {
        assertTrue(mainView(true, KeyboardTheme.STYLE_GLASS).hasKeySparkle())
    }

    @Test
    fun offWithTheSettingButNotGlass() {
        assertFalse(mainView(true, KeyboardTheme.STYLE_ROUNDED).hasKeySparkle())
    }

    @Test
    fun theDefaultIsOff() {
        assertEquals(false, helium314.keyboard.latin.settings.Defaults.PREF_KEY_SPARKLE)
    }
}
