// SPDX-License-Identifier: GPL-3.0-only
package helium314.keyboard.latin.settings

import android.text.InputType
import android.view.inputmethod.EditorInfo
import androidx.core.content.edit
import androidx.test.core.app.ApplicationProvider
import helium314.keyboard.latin.App
import helium314.keyboard.latin.InputAttributes
import helium314.keyboard.latin.utils.prefs
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.util.Locale
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/**
 * A field of an app of the list is an incognito field, any other app's is not. The settings are read for a field as
 * LatinIME.loadSettings does.
 * https://raw.githubusercontent.com/HeliBorg/HeliBoard/0c60dff/app/src/main/java/helium314/keyboard/latin/LatinIME.java
 */
@RunWith(RobolectricTestRunner::class)
class NeverLearnTest {
    private val context = ApplicationProvider.getApplicationContext<App>()

    private fun valuesIn(app: String, type: Int = InputType.TYPE_CLASS_TEXT): SettingsValues {
        val editorInfo = EditorInfo().apply {
            packageName = app
            inputType = type
        }
        Settings.init(context)
        Settings.getInstance().loadSettings(context, Locale.ENGLISH, InputAttributes(editorInfo, false, context.packageName))
        return Settings.getValues()
    }

    @AfterTest fun reset() = context.prefs().edit(commit = true) { clear() }

    @Test fun aChosenAppIsIncognito() {
        assertFalse(valuesIn("org.example.bank").mIncognitoModeEnabled)
        context.prefs().edit(commit = true) { putStringSet(Settings.PREF_NEVER_LEARN_APPS, setOf("org.example.bank")) }
        valuesIn("org.example.bank").let {
            assertTrue(it.mIncognitoModeEnabled)
            assertTrue(it.mNeverLearnApp)
            assertFalse(it.mSuggestPhrases)
        }
        valuesIn("org.example.mail").let {
            assertFalse(it.mIncognitoModeEnabled)
            assertTrue(it.mSuggestPhrases)
        }
    }

    @Test fun noPhraseInAPasswordNorWithoutLearning() {
        assertFalse(valuesIn("org.example.mail", InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD).mSuggestPhrases)
        context.prefs().edit(commit = true) { putBoolean(Settings.PREF_KEY_USE_PERSONALIZED_DICTS, false) }
        assertEquals(false, valuesIn("org.example.mail").mSuggestPhrases)
        context.prefs().edit(commit = true) {
            putBoolean(Settings.PREF_KEY_USE_PERSONALIZED_DICTS, true)
            putBoolean(Settings.PREF_SUGGEST_PHRASES, false)
        }
        assertEquals(false, valuesIn("org.example.mail").mSuggestPhrases)
    }
}
