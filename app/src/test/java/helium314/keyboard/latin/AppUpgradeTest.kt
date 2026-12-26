// SPDX-License-Identifier: GPL-3.0-only
package helium314.keyboard.latin

import android.content.Context
import android.content.SharedPreferences
import androidx.test.core.app.ApplicationProvider
import helium314.keyboard.latin.common.Constants.Separators
import helium314.keyboard.latin.settings.Defaults
import helium314.keyboard.latin.settings.Settings
import helium314.keyboard.latin.settings.SettingsSubtype.Companion.toSettingsSubtype
import helium314.keyboard.latin.settings.createPrefKeyForBooleanSettings
import helium314.keyboard.latin.utils.ToolbarKey
import helium314.keyboard.latin.utils.defaultPinnedToolbarPref
import helium314.keyboard.latin.utils.defaultToolbarPref
import helium314.keyboard.latin.utils.getEnabledClipboardToolbarKeys
import helium314.keyboard.latin.utils.getEnabledToolbarKeys
import helium314.keyboard.latin.utils.getPinnedToolbarKeys
import helium314.keyboard.latin.utils.getResourceSubtypes
import helium314.keyboard.latin.utils.locale
import helium314.keyboard.latin.utils.prefs
import helium314.keyboard.latin.utils.upgradeToolbarPrefs
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

// Source: the pattern of this app's own Robolectric tests (VersionTapsTest: ApplicationProvider, one prefs file per test);
// the ladder under test is HeliBoard's
// https://github.com/HeliBorg/HeliBoard/blob/main/app/src/main/java/helium314/keyboard/latin/AppUpgrade.kt
// Keyboard: our versionCode restarted at 1, so the ladder ran again at each update of ours; these tests keep it from
// rewriting current-format prefs and check the one-time repair of what it wrote
@RunWith(RobolectricTestRunner::class)
class AppUpgradeTest {
    private val context: Context = ApplicationProvider.getApplicationContext()
    private val prefs = context.prefs()
    private val enSubtype = getResourceSubtypes(context.resources).first { it.locale().language == "en" }.toSettingsSubtype().toPref()
    private val validAdditional = "de${Separators.SET}KeyboardLayoutSet=MAIN${Separators.KV}qwerty"
    private fun gapKey(i: Int) = createPrefKeyForBooleanSettings(Settings.PREF_KEY_GAP_SCALE_PREFIX, i, 2)

    @BeforeTest fun clearPrefs() {
        prefs.edit().clear().commit()
    }

    private fun seedCurrentFormat() {
        prefs.edit()
            .putInt(Settings.PREF_VERSION_CODE, 2) // a 0.1.2 install
            .putString(Settings.PREF_ENABLED_SUBTYPES, enSubtype)
            .putString(Settings.PREF_SELECTED_SUBTYPE, enSubtype)
            .putString(Settings.PREF_ADDITIONAL_SUBTYPES, Defaults.PREF_ADDITIONAL_SUBTYPES)
            .putString(Settings.PREF_PINNED_TOOLBAR_KEYS, defaultPinnedToolbarPref)
            .putString(Settings.PREF_TOOLBAR_KEYS, defaultToolbarPref)
            .putString(Settings.PREF_TOOLBAR_CUSTOM_KEY_CODES, "UNDO,-10006,null")
            .putFloat(gapKey(0), 1.5f)
            .commit()
    }

    private val seededKeys = listOf(
        Settings.PREF_ENABLED_SUBTYPES, Settings.PREF_SELECTED_SUBTYPE, Settings.PREF_ADDITIONAL_SUBTYPES,
        Settings.PREF_PINNED_TOOLBAR_KEYS, Settings.PREF_TOOLBAR_KEYS, Settings.PREF_TOOLBAR_CUSTOM_KEY_CODES, gapKey(0),
    )
    private val codeKeys = setOf(Settings.PREF_VERSION_CODE, Settings.PREF_UPSTREAM_VERSION_CODE)

    // the values of the seeded keys, read one by one: other writers on the shared store cannot change this
    private fun seededValues() = seededKeys.associateWith { prefs.all[it] }

    // Ported from https://android.googlesource.com/platform/frameworks/base/+/refs/heads/main/core/java/android/app/SharedPreferencesImpl.java#notifyListeners
    // notifyListeners calls a listener at once for a write made on the main thread and posts the others to the main
    // looper, which the test never runs: the keys collected here are exactly those checkVersionUpgrade wrote
    private fun keysWrittenBy(block: () -> Unit): Set<String> {
        val keysModified = mutableSetOf<String>()
        val listener = SharedPreferences.OnSharedPreferenceChangeListener { _, key -> if (key != null) keysModified.add(key) }
        prefs.registerOnSharedPreferenceChangeListener(listener)
        try {
            block()
        } finally {
            prefs.unregisterOnSharedPreferenceChangeListener(listener)
        }
        return keysModified
    }

    @Test fun `a fresh install stores both codes and nothing else`() {
        val written = keysWrittenBy { checkVersionUpgrade(context) }
        assertEquals(codeKeys, written)
        assertEquals(BuildConfig.VERSION_CODE, prefs.getInt(Settings.PREF_VERSION_CODE, 0))
        assertEquals(UPSTREAM_VERSION_CODE, prefs.getInt(Settings.PREF_UPSTREAM_VERSION_CODE, 0))
    }

    // https://raw.githubusercontent.com/florisboard/florisboard/d92cf48825ef2d751c751b7f1838af9f87603ffb/app/src/main/kotlin/dev/patrickgold/florisboard/app/AppPrefs.kt#historyEnabled
    @Test fun `a fresh install has the clipboard history off and writes only the codes`() {
        assertFalse(Defaults.PREF_ENABLE_CLIPBOARD_HISTORY)
        val written = keysWrittenBy { checkVersionUpgrade(context) }
        assertEquals(codeKeys, written)
        assertFalse(prefs.getBoolean(Settings.PREF_ENABLE_CLIPBOARD_HISTORY, Defaults.PREF_ENABLE_CLIPBOARD_HISTORY))
    }

    @Test fun `an older install gets the clipboard history switched off once`() {
        prefs.edit().putInt(Settings.PREF_VERSION_CODE, 110).putInt(Settings.PREF_UPSTREAM_VERSION_CODE, UPSTREAM_VERSION_CODE)
            .putBoolean(Settings.PREF_ENABLE_CLIPBOARD_HISTORY, true).commit()
        checkVersionUpgrade(context)
        assertFalse(prefs.getBoolean(Settings.PREF_ENABLE_CLIPBOARD_HISTORY, true))
        // the user turns it on again: the next update leaves it
        prefs.edit().putBoolean(Settings.PREF_ENABLE_CLIPBOARD_HISTORY, true).commit()
        checkVersionUpgrade(context)
        assertTrue(prefs.getBoolean(Settings.PREF_ENABLE_CLIPBOARD_HISTORY, false))
    }

    @Test fun `an install at 20261201 or later keeps its clipboard history switch`() {
        prefs.edit().putInt(Settings.PREF_VERSION_CODE, 20261201).putInt(Settings.PREF_UPSTREAM_VERSION_CODE, UPSTREAM_VERSION_CODE)
            .putBoolean(Settings.PREF_ENABLE_CLIPBOARD_HISTORY, true).commit()
        checkVersionUpgrade(context)
        assertTrue(prefs.getBoolean(Settings.PREF_ENABLE_CLIPBOARD_HISTORY, false))
    }

    @Test fun `an install of ours with prefs in the current format keeps every pref`() {
        seedCurrentFormat()
        val before = seededValues()
        val written = keysWrittenBy { checkVersionUpgrade(context) }
        assertEquals(emptySet(), written - codeKeys - Settings.PREF_ENABLE_CLIPBOARD_HISTORY) // the one switch of 20261201
        assertEquals(before, seededValues())
        assertEquals(BuildConfig.VERSION_CODE, prefs.getInt(Settings.PREF_VERSION_CODE, 0))
        assertEquals(UPSTREAM_VERSION_CODE, prefs.getInt(Settings.PREF_UPSTREAM_VERSION_CODE, 0))
    }

    @Test fun `once the upstream code is stored an update of ours rewrites nothing, not even what the repair removes`() {
        seedCurrentFormat()
        prefs.edit()
            .putInt(Settings.PREF_UPSTREAM_VERSION_CODE, UPSTREAM_VERSION_CODE)
            .putBoolean(Settings.PREF_SHOW_LANGUAGE_SWITCH_KEY, true)
            .putBoolean(Settings.PREF_SUGGEST_PUNCTUATION, true)
            .putFloat(gapKey(1), 1.1f)
            .commit()
        val extraKeys = listOf(Settings.PREF_SHOW_LANGUAGE_SWITCH_KEY, Settings.PREF_SUGGEST_PUNCTUATION, gapKey(1))
        val before = (seededKeys + extraKeys).associateWith { prefs.all[it] }
        val written = keysWrittenBy { checkVersionUpgrade(context) }
        assertEquals(emptySet(), written - Settings.PREF_VERSION_CODE - Settings.PREF_ENABLE_CLIPBOARD_HISTORY)
        assertEquals(before, (seededKeys + extraKeys).associateWith { prefs.all[it] })
        assertEquals(BuildConfig.VERSION_CODE, prefs.getInt(Settings.PREF_VERSION_CODE, 0))
    }

    @Test fun `the repair undoes what the ladder wrote and keeps what is valid`() {
        seedCurrentFormat()
        prefs.edit()
            .putFloat(gapKey(0), 1.75f) // 3901
            .putFloat(gapKey(1), 1.1f)
            .putFloat(gapKey(2), 1.5f) // not what 3901 writes: the user's own
            .putBoolean(Settings.PREF_SHOW_LANGUAGE_SWITCH_KEY, true) // 2000
            .putBoolean(Settings.PREF_SUGGEST_PUNCTUATION, true) // 3201
            .putString(Settings.PREF_PINNED_TOOLBAR_KEYS, "VOICE,true;CLIPBOARD,false") // old separators
            .putString(Settings.PREF_TOOLBAR_CUSTOM_KEY_CODES, "NOTAKEY,1,2") // 2302
            .putString(
                Settings.PREF_ADDITIONAL_SUBTYPES, // 2305 and 2306
                listOf(
                    validAdditional,
                    "fr${Separators.SET}KeyboardLayoutSet=MAIN${Separators.SET}qwertz",
                    "hu${Separators.SET}KeyboardLayoutSet=MAIN${Separators.KV}KeyboardLayoutSet=MAIN,qwerty",
                ).joinToString(Separators.SETS)
            )
            .putString(Settings.PREF_ENABLED_SUBTYPES, enSubtype + Separators.SETS + "en${Separators.SET}qwerty")
            .putString(Settings.PREF_SELECTED_SUBTYPE, "en${Separators.SET}qwerty")
            .commit()
        checkVersionUpgrade(context)

        assertFalse(prefs.contains(gapKey(0)))
        assertFalse(prefs.contains(gapKey(1)))
        assertEquals(1.5f, prefs.getFloat(gapKey(2), 0f))
        assertFalse(prefs.contains(Settings.PREF_SHOW_LANGUAGE_SWITCH_KEY))
        assertFalse(prefs.contains(Settings.PREF_SUGGEST_PUNCTUATION))
        assertFalse(prefs.contains(Settings.PREF_PINNED_TOOLBAR_KEYS))
        assertEquals(defaultToolbarPref, prefs.getString(Settings.PREF_TOOLBAR_KEYS, ""))
        assertFalse(prefs.contains(Settings.PREF_TOOLBAR_CUSTOM_KEY_CODES))
        assertEquals(validAdditional, prefs.getString(Settings.PREF_ADDITIONAL_SUBTYPES, ""))
        assertEquals(enSubtype, prefs.getString(Settings.PREF_ENABLED_SUBTYPES, ""))
        assertFalse(prefs.contains(Settings.PREF_SELECTED_SUBTYPE))
        assertEquals(UPSTREAM_VERSION_CODE, prefs.getInt(Settings.PREF_UPSTREAM_VERSION_CODE, 0))
    }

    @Test fun `the repair removes a subtype pref left with nothing valid`() {
        seedCurrentFormat()
        prefs.edit()
            .putString(Settings.PREF_ADDITIONAL_SUBTYPES, "de${Separators.SET}KeyboardLayoutSet=MAIN${Separators.SET}qwerty")
            .putString(Settings.PREF_ENABLED_SUBTYPES, "zz9${Separators.SET}foo")
            .commit()
        checkVersionUpgrade(context)
        assertFalse(prefs.contains(Settings.PREF_ADDITIONAL_SUBTYPES))
        assertFalse(prefs.contains(Settings.PREF_ENABLED_SUBTYPES))
    }

    @Test fun `custom toolbar codes with no code left are removed, kept codes stay`() {
        seedCurrentFormat()
        prefs.edit().putString(Settings.PREF_TOOLBAR_CUSTOM_KEY_CODES, "UNDO,null,null;REDO,null,null").commit()
        checkVersionUpgrade(context)
        assertFalse(prefs.contains(Settings.PREF_TOOLBAR_CUSTOM_KEY_CODES))
        clearPrefs()
        seedCurrentFormat()
        checkVersionUpgrade(context)
        assertEquals("UNDO,-10006,null", prefs.getString(Settings.PREF_TOOLBAR_CUSTOM_KEY_CODES, ""))
    }

    // Point 69: the clipboard and clear keys always in the bar, a choice of pinned keys saved before they were on by default
    // https://raw.githubusercontent.com/HeliBorg/HeliBoard/main/app/src/main/java/helium314/keyboard/latin/AppUpgrade.kt#checkVersionUpgrade
    private fun pinned(vararg keys: Pair<ToolbarKey, Boolean>) =
        keys.joinToString(Separators.ENTRY) { (key, on) -> key.name + Separators.KV + on }

    private fun seedPinned(versionCode: Int, choice: String) {
        prefs.edit().putInt(Settings.PREF_VERSION_CODE, versionCode).putInt(Settings.PREF_UPSTREAM_VERSION_CODE, UPSTREAM_VERSION_CODE)
            .putString(Settings.PREF_PINNED_TOOLBAR_KEYS, choice).commit()
    }

    @Test fun `an old choice of pinned keys gets the clipboard and clear keys, first, the others kept`() {
        seedPinned(20261206, pinned(ToolbarKey.UNDO to true, ToolbarKey.CLIPBOARD to false, ToolbarKey.REDO to false,
            ToolbarKey.CLEAR_CLIPBOARD to false, ToolbarKey.TRANSLATE to false, ToolbarKey.EMOJI to true))
        checkVersionUpgrade(context)
        assertEquals(listOf(ToolbarKey.CLIPBOARD, ToolbarKey.CLEAR_CLIPBOARD, ToolbarKey.UNDO, ToolbarKey.EMOJI), getPinnedToolbarKeys(prefs))
        // each key once, the switched off ones still off
        val keys = prefs.getString(Settings.PREF_PINNED_TOOLBAR_KEYS, "")!!.split(Separators.ENTRY).map { it.substringBefore(Separators.KV) }
        assertEquals(keys.distinct(), keys)
        assertTrue(ToolbarKey.REDO.name in keys)
    }

    @Test fun `with one of the two on, both come first`() {
        seedPinned(20261206, pinned(ToolbarKey.UNDO to true, ToolbarKey.CLIPBOARD to true, ToolbarKey.CLEAR_CLIPBOARD to false, ToolbarKey.TRANSLATE to false))
        checkVersionUpgrade(context)
        assertEquals(listOf(ToolbarKey.CLIPBOARD, ToolbarKey.CLEAR_CLIPBOARD, ToolbarKey.UNDO), getPinnedToolbarKeys(prefs))
    }

    @Test fun `with both on already the order stays the user's`() {
        val choice = pinned(ToolbarKey.CLEAR_CLIPBOARD to true, ToolbarKey.UNDO to true, ToolbarKey.CLIPBOARD to true, ToolbarKey.TRANSLATE to false)
        seedPinned(20261206, choice)
        checkVersionUpgrade(context)
        assertEquals(listOf(ToolbarKey.CLEAR_CLIPBOARD, ToolbarKey.UNDO, ToolbarKey.CLIPBOARD), getPinnedToolbarKeys(prefs))
    }

    @Test fun `a choice made after it stays`() {
        seedPinned(20261208, pinned(ToolbarKey.CLIPBOARD to false, ToolbarKey.CLEAR_CLIPBOARD to false, ToolbarKey.UNDO to true, ToolbarKey.TRANSLATE to false))
        checkVersionUpgrade(context)
        assertEquals(listOf(ToolbarKey.UNDO), getPinnedToolbarKeys(prefs))
    }

    @Test fun `without a saved choice nothing is written, the default has both`() {
        prefs.edit().putInt(Settings.PREF_VERSION_CODE, 20261206).putInt(Settings.PREF_UPSTREAM_VERSION_CODE, UPSTREAM_VERSION_CODE).commit()
        checkVersionUpgrade(context)
        assertFalse(prefs.contains(Settings.PREF_PINNED_TOOLBAR_KEYS))
        assertEquals(listOf(ToolbarKey.CLIPBOARD, ToolbarKey.CLEAR_CLIPBOARD, ToolbarKey.TRANSLATE), getPinnedToolbarKeys(prefs))
    }

    // https://raw.githubusercontent.com/HeliBorg/HeliBoard/main/app/src/main/java/helium314/keyboard/latin/utils/ToolbarUtils.kt#upgradeToolbarPrefs
    @Test fun `a key a saved list does not know comes in as that list's own default has it`() {
        prefs.edit()
            .putString(Settings.PREF_TOOLBAR_KEYS, pinned(ToolbarKey.UNDO to true, ToolbarKey.VOICE to true))
            .putString(Settings.PREF_PINNED_TOOLBAR_KEYS, pinned(ToolbarKey.CLIPBOARD to false, ToolbarKey.UNDO to true))
            .putString(Settings.PREF_CLIPBOARD_TOOLBAR_KEYS, pinned(ToolbarKey.COPY to true))
            .commit()
        upgradeToolbarPrefs(prefs)
        assertEquals(listOf(ToolbarKey.UNDO, ToolbarKey.CLEAR_CLIPBOARD, ToolbarKey.TRANSLATE), getPinnedToolbarKeys(prefs))
        assertEquals(listOf(ToolbarKey.COPY, ToolbarKey.CLEAR_CLIPBOARD), getEnabledClipboardToolbarKeys(prefs))
        // the toolbar: Translate on, before the mic; the clipboard keys off, they are pinned
        assertEquals(listOf(ToolbarKey.UNDO, ToolbarKey.TRANSLATE, ToolbarKey.VOICE), getEnabledToolbarKeys(prefs))
    }

    @Test fun `a HeliBoard code stored without ours runs the ladder from it`() {
        // restored HeliBoard backup: its versionCode, in HeliBoard's numbering, below the first block that touches this pref
        prefs.edit().putInt(Settings.PREF_VERSION_CODE, 3200).putBoolean(Settings.PREF_BIGRAM_PREDICTIONS, false).commit()
        checkVersionUpgrade(context)
        assertTrue(prefs.getBoolean(Settings.PREF_SUGGEST_PUNCTUATION, false)) // 3201 ran
        assertEquals(UPSTREAM_VERSION_CODE, prefs.getInt(Settings.PREF_UPSTREAM_VERSION_CODE, 0))
    }
}
